package app.daze.night.desktop

import app.daze.night.data.backup.DriveApi
import app.daze.night.desktop.DesktopDataTransfer.PrefValue
import app.daze.night.desktop.DesktopDataTransfer.StoredBucket
import app.daze.night.desktop.DesktopListeningStats.Bucket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** The phone's DeviceIdentity: who this computer backs up as. */
internal data class DesktopDeviceIdentity(
    val installId: String,
    val deviceId: String? = null,
    val deviceName: String = "",
    val adoptedManifestAt: String? = null,
)

/**
 * The phone's DeviceManifest, field for field, so either app reads the other's. `settings` is the
 * phone's; the desktop's own ride in `desktopSettings`, which the phone skips, since the two apps
 * name their settings differently.
 */
@Serializable
internal data class DesktopDeviceManifest(
    val schema: Int = 1,
    val deviceId: String,
    val name: String = "",
    val ownerInstall: String = "",
    val updatedAt: Long = 0L,
    val versionName: String = "",
    val months: Map<String, String> = emptyMap(),
    val settings: Map<String, PrefValue> = emptyMap(),
    val desktopSettings: Map<String, PrefValue> = emptyMap(),
)

internal data class DesktopRemoteDevice(
    val deviceId: String,
    val name: String,
    val updatedAt: Long,
    val months: Int,
    val sizeBytes: Long,
    val manifest: DesktopDeviceManifest,
)

/**
 * The phone's ReplaySync on the desktop's own listening store: each device keeps one gzipped file
 * per month plus a manifest in Drive's hidden app folder; a sync uploads this computer's changed
 * months and downloads everyone else's, which Replay then counts alongside.
 */
internal object DesktopDriveSync {
    private const val KIND = "kind"
    private const val KIND_DEVICE = "device"
    private const val KIND_REPLAY = "replay"
    private const val DEVICE_ID = "deviceId"
    private const val MONTH = "month"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    sealed interface Step {
        data object Preparing : Step
        data class Uploading(val done: Int, val total: Int) : Step
        data class Downloading(val device: String, val done: Int, val total: Int) : Step
        data object Restoring : Step
    }

    data class Report(
        val identity: DesktopDeviceIdentity,
        val uploaded: Int,
        val downloaded: Int,
        val devices: List<DesktopRemoteDevice>,
        val forkedTo: String? = null,
    )

    data class Restored(val identity: DesktopDeviceIdentity, val months: Int, val settingsApplied: Boolean)

    private class Listing(files: List<DriveApi.DriveFile>) {
        val manifests: Map<String, DriveApi.DriveFile> = files
            .filter { it.properties[KIND] == KIND_DEVICE }
            .mapNotNull { file -> file.properties[DEVICE_ID]?.let { it to file } }
            .toMap()

        val months: Map<String, Map<String, DriveApi.DriveFile>> = files
            .filter { it.properties[KIND] == KIND_REPLAY }
            .groupBy { it.properties[DEVICE_ID].orEmpty() }
            .filterKeys { it.isNotEmpty() }
            .mapValues { (_, list) -> list.mapNotNull { f -> f.properties[MONTH]?.let { it to f } }.toMap() }
    }

    private suspend fun readManifest(token: String, file: DriveApi.DriveFile): DesktopDeviceManifest =
        json.decodeFromString(DesktopDeviceManifest.serializer(), gunzip(DriveApi.download(token, file.id)).decodeToString())

    suspend fun devices(token: String): List<DesktopRemoteDevice> = devicesOf(token, Listing(DriveApi.listAll(token)))

    private suspend fun devicesOf(token: String, listing: Listing): List<DesktopRemoteDevice> =
        listing.manifests.mapNotNull { (id, file) ->
            val manifest = runCatching { readManifest(token, file) }.getOrNull() ?: return@mapNotNull null
            val files = listing.months[id].orEmpty()
            DesktopRemoteDevice(
                deviceId = id,
                name = manifest.name,
                updatedAt = manifest.updatedAt,
                months = manifest.months.keys.count { it in files },
                sizeBytes = files.values.sumOf { it.sizeBytes } + file.sizeBytes,
                manifest = manifest,
            )
        }.sortedByDescending { it.updatedAt }

    suspend fun sync(
        token: String,
        identity: DesktopDeviceIdentity,
        push: Boolean,
        onStep: (Step) -> Unit,
    ): Report = withContext(Dispatchers.IO) {
        onStep(Step.Preparing)
        var me = identity
        val deviceId = me.deviceId ?: error("Choose this computer's device first")
        var listing = Listing(DriveApi.listAll(token))
        var forkedTo: String? = null

        // Another install restored as this device: keep only what it hasn't got, under a new device.
        val ownManifestFile = listing.manifests[deviceId]
        val ownManifest = ownManifestFile?.let { runCatching { readManifest(token, it) }.getOrNull() }
        if (supersededBy(me, ownManifest, ownManifestFile?.modifiedAt)) {
            val unsynced = localMonths().mapNotNull { bucket ->
                val left = synced(bucket.month)?.let { DesktopBucketMath.minus(bucket, it) } ?: bucket
                left.takeUnless(DesktopBucketMath::isEmpty)
            }
            DesktopListeningStats.importBuckets(unsynced)
            clearSynced()
            val name = "${me.deviceName.ifBlank { DesktopDriveBackup.defaultDeviceName() }} (2)"
            me = me.copy(deviceId = UUID.randomUUID().toString(), deviceName = name, adoptedManifestAt = null)
            forkedTo = name
        }
        val myId = me.deviceId!!

        var uploaded = 0
        if (push) {
            val bytes = localMonths().associate { it.month to DesktopBucketMath.canonicalBytes(it) }
            val hashes = bytes.mapValues { hash(it.value) }
            val remoteOwn = listing.months[myId].orEmpty()
            val upload = hashes.filter { (month, h) -> syncedHash(month) != h || month !in remoteOwn }.keys.sorted()
            val delete = (remoteOwn.keys - hashes.keys).sorted()
            upload.forEachIndexed { index, month ->
                onStep(Step.Uploading(index, upload.size))
                DriveApi.put(
                    token = token,
                    name = "replay-$myId-$month.json.gz",
                    bytes = gzip(bytes.getValue(month)),
                    properties = mapOf(KIND to KIND_REPLAY, DEVICE_ID to myId, MONTH to month),
                    existingId = remoteOwn[month]?.id,
                )
                writeSynced(month, bytes.getValue(month))
                uploaded++
            }
            delete.forEach { month ->
                remoteOwn[month]?.let { DriveApi.delete(token, it.id) }
                File(syncedDir, "$month.json").delete()
            }
            onStep(Step.Uploading(upload.size, upload.size))
            val manifest = DesktopDeviceManifest(
                deviceId = myId,
                name = me.deviceName,
                ownerInstall = me.installId,
                updatedAt = System.currentTimeMillis(),
                versionName = DesktopUpdateChecker.currentVersion,
                months = hashes,
                desktopSettings = DesktopDataTransfer.snapshot().settings,
            )
            val written = DriveApi.put(
                token = token,
                name = "device-$myId.json.gz",
                bytes = gzip(json.encodeToString(DesktopDeviceManifest.serializer(), manifest).toByteArray()),
                properties = mapOf(KIND to KIND_DEVICE, DEVICE_ID to myId),
                existingId = listing.manifests[myId]?.id,
            )
            me = me.copy(adoptedManifestAt = written.modifiedAt)
            listing = Listing(DriveApi.listAll(token))
        }

        val devices = devicesOf(token, listing)
        val downloaded = pull(token, listing, devices, myId, onStep)
        Report(identity = me, uploaded = uploaded, downloaded = downloaded, devices = devices, forkedTo = forkedTo)
    }

    private suspend fun pull(
        token: String,
        listing: Listing,
        devices: List<DesktopRemoteDevice>,
        myId: String,
        onStep: (Step) -> Unit,
    ): Int {
        var downloaded = 0
        val held = DesktopPeerListening.peers().associateBy { it.deviceId }
        held.keys.filter { id -> id == myId || devices.none { it.deviceId == id } }.forEach(DesktopPeerListening::removeDevice)
        devices.filter { it.deviceId != myId }.forEach { device ->
            val files = listing.months[device.deviceId].orEmpty()
            val available = device.manifest.months.keys.filter { it in files }.toSet()
            val have = held[device.deviceId]?.months.orEmpty()
            val download = available.filter { have[it] == null || have[it] != files.getValue(it).md5 }.sorted()
            DesktopPeerListening.touch(device.deviceId, device.name, device.updatedAt)
            download.forEachIndexed { index, month ->
                onStep(Step.Downloading(device.name, index, download.size))
                val file = files.getValue(month)
                val bytes = gunzip(DriveApi.download(token, file.id, file.sizeBytes))
                if (runCatching { DesktopBucketMath.decode(bytes) }.isSuccess) {
                    DesktopPeerListening.putMonth(device.deviceId, month, bytes, file.md5.orEmpty())
                    downloaded++
                }
            }
            (have.keys - available).forEach { DesktopPeerListening.removeMonth(device.deviceId, it) }
        }
        return downloaded
    }

    suspend fun restoreAs(
        token: String,
        identity: DesktopDeviceIdentity,
        device: DesktopRemoteDevice,
        keepLocal: Boolean,
        onStep: (Step) -> Unit,
    ): Restored = withContext(Dispatchers.IO) {
        val listing = Listing(DriveApi.listAll(token))
        val manifestFile = listing.manifests[device.deviceId] ?: error("That device is no longer in Google Drive")
        val manifest = readManifest(token, manifestFile)
        val files = listing.months[device.deviceId].orEmpty()
        val months = manifest.months.keys.filter { it in files }.sorted()

        val remote = months.mapIndexedNotNull { index, month ->
            onStep(Step.Downloading(manifest.name, index, months.size))
            val stored = DesktopBucketMath.decode(gunzip(DriveApi.download(token, files.getValue(month).id)))
            DesktopDataTransfer.fromStored(stored)?.let { month to it }
        }.toMap()
        onStep(Step.Restoring)

        val local = if (keepLocal) localMonths().associateBy { it.month } else emptyMap()
        val combined = (remote.keys + local.keys).sorted().map { month ->
            val a = remote[month]
            val b = local[month]
            if (a != null && b != null) DesktopBucketMath.plus(a, DesktopBucketMath.minus(b, a)) else a ?: b!!
        }
        DesktopListeningStats.importBuckets(combined)
        // Settings only come from another computer: a phone's are named differently.
        val settings = manifest.desktopSettings
        if (settings.isNotEmpty()) DesktopDataTransfer.restoreSettings(settings)

        clearSynced()
        remote.forEach { (month, bucket) -> writeSynced(month, DesktopBucketMath.canonicalBytes(bucket)) }
        DesktopPeerListening.removeDevice(device.deviceId)

        Restored(
            identity = identity.copy(
                deviceId = device.deviceId,
                deviceName = manifest.name,
                adoptedManifestAt = manifestFile.modifiedAt,
            ),
            months = combined.size,
            settingsApplied = settings.isNotEmpty(),
        )
    }

    suspend fun remove(token: String, device: DesktopRemoteDevice) {
        val listing = Listing(DriveApi.listAll(token))
        listing.months[device.deviceId].orEmpty().values.forEach { DriveApi.delete(token, it.id) }
        listing.manifests[device.deviceId]?.let { DriveApi.delete(token, it.id) }
        DesktopPeerListening.removeDevice(device.deviceId)
    }

    internal fun supersededBy(identity: DesktopDeviceIdentity, manifest: DesktopDeviceManifest?, manifestAt: String?): Boolean =
        manifest != null &&
            manifest.ownerInstall.isNotEmpty() &&
            manifest.ownerInstall != identity.installId &&
            manifestAt != identity.adoptedManifestAt

    // ── This computer's last uploaded copy of each month ─────────────────

    private val syncedDir: File get() = File(DesktopDriveBackup.directory, "synced")

    fun clearSynced() {
        syncedDir.deleteRecursively()
    }

    fun hasSynced(): Boolean = syncedDir.listFiles()?.isNotEmpty() == true

    private fun localMonths(): List<Bucket> =
        DesktopListeningStats.exportBuckets().filter { it.month != DesktopListeningStats.LEGACY_MONTH }

    private fun synced(month: String): Bucket? = File(syncedDir, "$month.json").takeIf { it.exists() }
        ?.let { runCatching { DesktopDataTransfer.fromStored(DesktopBucketMath.decode(it.readBytes())) }.getOrNull() }

    private fun syncedHash(month: String): String? =
        File(syncedDir, "$month.json").takeIf { it.exists() }?.let { hash(it.readBytes()) }

    private fun writeSynced(month: String, bytes: ByteArray) {
        val dir = syncedDir.apply { mkdirs() }
        val temporary = File(dir, "$month.json.tmp")
        temporary.writeBytes(bytes)
        val file = File(dir, "$month.json")
        if (!temporary.renameTo(file)) {
            file.delete()
            temporary.renameTo(file)
        }
    }

    private fun hash(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun gzip(bytes: ByteArray): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(bytes) } }.toByteArray()

    private fun gunzip(bytes: ByteArray): ByteArray = GZIPInputStream(bytes.inputStream()).use { it.readBytes() }
}

/** The phone's BucketMath, on the desktop's month record. */
internal object DesktopBucketMath {
    private val canonical = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun canonicalBytes(bucket: Bucket): ByteArray =
        canonical.encodeToString(StoredBucket.serializer(), DesktopDataTransfer.toStored(bucket)).toByteArray()

    fun decode(bytes: ByteArray): StoredBucket = canonical.decodeFromString(StoredBucket.serializer(), bytes.decodeToString())

    fun isEmpty(bucket: Bucket): Boolean =
        bucket.tracks.isEmpty() && bucket.hours.all { it == 0L } && bucket.days.values.all { it == 0L }

    fun plus(a: Bucket, b: Bucket): Bucket {
        require(a.month == b.month) { "Can't add ${a.month} to ${b.month}" }
        val sum = Bucket(a.month)
        (a.tracks.values + b.tracks.values).forEach { entry ->
            sum.tracks.merge(entry.song.videoId, entry) { x, y ->
                DesktopReplayEntry(DesktopListeningStats.mergeSong(x.song, y.song), x.listenedMs + y.listenedMs, x.plays + y.plays)
            }
        }
        for (hour in 0 until 24) sum.hours[hour] = a.hours[hour] + b.hours[hour]
        (a.days.entries + b.days.entries).forEach { (day, ms) -> sum.days[day] = (sum.days[day] ?: 0L) + ms }
        return sum
    }

    fun minus(a: Bucket, b: Bucket): Bucket {
        require(a.month == b.month) { "Can't subtract ${b.month} from ${a.month}" }
        val left = Bucket(a.month)
        a.tracks.forEach { (id, entry) ->
            val old = b.tracks[id]
            val kept = if (old == null) entry else entry.copy(
                listenedMs = (entry.listenedMs - old.listenedMs).coerceAtLeast(0),
                plays = (entry.plays - old.plays).coerceAtLeast(0),
            )
            if (kept.listenedMs > 0 || kept.plays > 0) left.tracks[id] = kept
        }
        for (hour in 0 until 24) left.hours[hour] = (a.hours[hour] - b.hours[hour]).coerceAtLeast(0)
        a.days.forEach { (day, ms) ->
            val rest = ms - (b.days[day] ?: 0L)
            if (rest > 0) left.days[day] = rest
        }
        return left
    }
}

/**
 * Your other devices' months, as last downloaded (the phone's PeerListening): Replay adds them to
 * this computer's own, and they are dropped when Drive is disconnected.
 */
internal object DesktopPeerListening {
    @Serializable
    data class Peer(
        val deviceId: String,
        val name: String = "",
        val updatedAt: Long = 0L,
        val months: Map<String, String> = emptyMap(),
    )

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = Any()
    private val root: File get() = File(DesktopDriveBackup.directory, "peers")

    fun peers(): List<Peer> = synchronized(lock) {
        root.listFiles()?.filter { it.isDirectory }?.mapNotNull(::readIndex).orEmpty()
    }

    /** Every month of every other device, in the desktop's own shape, for Replay. */
    fun buckets(): List<Bucket> = synchronized(lock) {
        peers().flatMap { peer ->
            peer.months.keys.mapNotNull { month ->
                runCatching {
                    DesktopDataTransfer.fromStored(DesktopBucketMath.decode(File(dir(peer.deviceId), "$month.json").readBytes()))
                }.getOrNull()
            }
        }
    }

    fun putMonth(deviceId: String, month: String, bytes: ByteArray, md5: String) = synchronized(lock) {
        val dir = dir(deviceId).apply { mkdirs() }
        File(dir, "$month.json").writeBytes(bytes)
        val peer = readIndex(dir) ?: Peer(deviceId)
        writeIndex(dir, peer.copy(months = peer.months + (month to md5)))
    }

    fun touch(deviceId: String, name: String, updatedAt: Long) = synchronized(lock) {
        val dir = dir(deviceId).apply { mkdirs() }
        writeIndex(dir, (readIndex(dir) ?: Peer(deviceId)).copy(name = name, updatedAt = updatedAt))
    }

    fun removeMonth(deviceId: String, month: String) = synchronized(lock) {
        val dir = dir(deviceId)
        File(dir, "$month.json").delete()
        readIndex(dir)?.let { writeIndex(dir, it.copy(months = it.months - month)) }
    }

    fun removeDevice(deviceId: String) {
        synchronized(lock) { dir(deviceId).deleteRecursively() }
    }

    fun clear() {
        synchronized(lock) { root.deleteRecursively() }
    }

    // Device ids are UUIDs the sync wrote; anything else never becomes a path.
    private fun dir(deviceId: String): File {
        require(deviceId.matches(Regex("[A-Za-z0-9-]{1,64}"))) { "Bad device id" }
        return File(root, deviceId)
    }

    private fun readIndex(dir: File): Peer? = runCatching {
        json.decodeFromString(Peer.serializer(), File(dir, "index.json").readText())
    }.getOrNull()

    private fun writeIndex(dir: File, peer: Peer) {
        File(dir, "index.json").writeText(json.encodeToString(Peer.serializer(), peer))
    }
}
