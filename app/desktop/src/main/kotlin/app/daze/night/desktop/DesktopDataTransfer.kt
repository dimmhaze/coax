package app.daze.night.desktop

import app.daze.night.data.model.Song
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import java.util.prefs.Preferences
import kotlin.system.exitProcess

/**
 * The phone's Export / Import data, in the phone's own `.daze` file (Backup.BackupFile): a JSON
 * object with the app's settings and every month of listening. A file from either device imports
 * on the other: the listening carries over both ways; settings carry over between desktops, since
 * the two apps name their settings differently. Sign-ins are never written out.
 */
internal object DesktopDataTransfer {
    private const val APP_TAG = "daze"
    private const val CONVX_APP_TAG = "convx"
    private const val METROLIST_APP_TAG = "metrolist"
    private const val SCHEMA_VERSION = 1
    private val compatibleAppTags = setOf(APP_TAG, "aveu", "bitchord", "nuvx", CONVX_APP_TAG, METROLIST_APP_TAG)

    /** Desktop settings ride in the shared file under this prefix, apart from the phone's own. */
    private const val DESKTOP_PREFIX = "desktop."

    private val SECRET_KEY = Regex("token|cookie|secret|session|sp_dc|auth|password|credential", RegexOption.IGNORE_CASE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private val node get() = Preferences.userRoot().node("app.daze.night.desktop")
    private val _importError = MutableStateFlow<String?>(null)
    val importError: StateFlow<String?> = _importError.asStateFlow()

    fun export() {
        val file = choose(FileDialog.SAVE, "daze-backup-${LocalDate.now()}.daze") ?: return
        runCatching { file.writeText(json.encodeToString(BackupFile.serializer(), snapshot())) }
            .onFailure { DesktopTrackLog.log("export failed: ${it.message}") }
    }

    fun import() {
        _importError.value = null
        val file = choose(FileDialog.LOAD, null) ?: return
        runCatching { restore(readBackup(file)) }
            .onSuccess { relaunch() }
            .onFailure {
                val message = it.message ?: "Couldn't import that backup"
                DesktopTrackLog.log("import failed: $message")
                _importError.value = message
            }
    }

    fun dismissImportError() {
        _importError.value = null
    }

    internal fun snapshot(): BackupFile = BackupFile(
        versionName = DesktopUpdateChecker.currentVersion,
        exportedAt = Instant.now().toString(),
        settings = node.keys()
            .filterNot { SECRET_KEY.containsMatchIn(it) }
            .mapNotNull { key -> node.get(key, null)?.let { DESKTOP_PREFIX + key to PrefValue("string", it) } }
            .toMap(),
        listening = DesktopListeningStats.exportBuckets()
            .filter { it.month != DesktopListeningStats.LEGACY_MONTH }
            .map(::toStored),
    )

    internal fun restore(file: BackupFile) {
        require(supportsBackupApp(file.app)) { "That backup is from another app" }
        require(file.version <= SCHEMA_VERSION) { "That backup was written by a newer version of daze" }
        DesktopListeningStats.importBuckets(file.listening.mapNotNull(::fromStored))
        restoreSettings(file.settings)
    }

    internal fun readBackup(file: File): BackupFile =
        if (DesktopArchiveBackupImporter.isSupportedArchive(file)) {
            BackupFile(
                app = DesktopArchiveBackupImporter.appTag(file),
                listening = DesktopArchiveBackupImporter.read(file).map(::toStored),
            )
        } else {
            json.decodeFromString(BackupFile.serializer(), file.readText())
        }

    internal fun supportsBackupApp(app: String): Boolean = app.lowercase(Locale.ROOT) in compatibleAppTags

    /** Desktop settings from a backup; anything else in it, and any sign-in, is left alone. */
    internal fun restoreSettings(settings: Map<String, PrefValue>) {
        settings.forEach { (key, value) ->
            if (key.startsWith(DESKTOP_PREFIX) && value.type == "string" && value.value != null &&
                !SECRET_KEY.containsMatchIn(key)
            ) {
                node.put(key.removePrefix(DESKTOP_PREFIX), value.value)
            }
        }
        node.flush()
    }

    internal fun toStored(bucket: DesktopListeningStats.Bucket): StoredBucket {
        val tracks = bucket.tracks.values.map { entry ->
            TrackEntry(
                id = entry.song.videoId,
                title = entry.song.title,
                artist = entry.song.artist,
                album = entry.song.albumName,
                albumId = entry.song.albumId,
                artistId = entry.song.artistId,
                art = entry.song.thumbnailUrl,
                ms = entry.listenedMs,
                plays = entry.plays,
            )
        }
        fun names(by: (TrackEntry) -> String?) = tracks.groupBy { by(it)?.takeIf(String::isNotBlank) }
            .filterKeys { it != null }
            .map { (name, rows) -> NameEntry(name = name!!, art = rows.first().art, ms = rows.sumOf { it.ms }, plays = rows.sumOf { it.plays }) }
            .sortedByDescending { it.ms }
        return StoredBucket(
            month = bucket.month,
            tracks = tracks,
            artists = names { DesktopListeningStats.primaryArtist(it.artist) },
            albums = names { it.album },
            hours = bucket.hours.toList(),
            // The phone files a month's days by day of the month.
            days = bucket.days.mapNotNull { (day, ms) ->
                runCatching { LocalDate.parse(day).dayOfMonth to ms }.getOrNull()
            }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() },
        )
    }

    internal fun fromStored(stored: StoredBucket): DesktopListeningStats.Bucket? {
        val legacy = stored.month == DesktopListeningStats.LEGACY_MONTH
        val month = if (legacy) null else runCatching { YearMonth.parse(stored.month) }.getOrNull() ?: return null
        val bucket = DesktopListeningStats.Bucket(month?.toString() ?: DesktopListeningStats.LEGACY_MONTH)
        stored.tracks.filter { it.id.isNotBlank() }.forEach { track ->
            bucket.tracks[track.id] = DesktopReplayEntry(
                song = Song(
                    videoId = track.id,
                    title = track.title,
                    artist = track.artist,
                    thumbnailUrl = track.art,
                    artistId = track.artistId,
                    albumId = track.albumId,
                    albumName = track.album,
                ),
                listenedMs = track.ms,
                plays = track.plays,
            )
        }
        stored.hours.take(24).forEachIndexed { hour, ms -> bucket.hours[hour] = ms }
        if (month != null) stored.days.forEach { (day, ms) ->
            if (day in 1..month.lengthOfMonth()) bucket.days[month.atDay(day).toString()] = ms
        }
        return bucket
    }

    private fun choose(mode: Int, name: String?): File? {
        val dialog = FileDialog(null as Frame?, if (mode == FileDialog.SAVE) "Export data" else "Import data", mode)
        if (name != null) dialog.file = name
        dialog.isVisible = true
        return dialog.file?.let { File(dialog.directory, it) }
    }

    /** Every screen reads its state at start, so an import takes effect on a fresh start. */
    internal fun relaunch() {
        val command = ProcessHandle.current().info().command().orElse(null)
        // shortcut: a JVM started from Gradle has no single command to rerun; there it just quits.
        if (command != null && !command.endsWith("java") && !command.endsWith("java.exe")) {
            runCatching { ProcessBuilder(command).start() }
        }
        exitProcess(0)
    }

    // The phone's Backup.BackupFile and ListeningStats.StoredBucket, field for field.
    @Serializable
    internal data class BackupFile(
        val app: String = APP_TAG,
        val version: Int = SCHEMA_VERSION,
        val versionName: String = "",
        val exportedAt: String = "",
        val settings: Map<String, PrefValue> = emptyMap(),
        val listening: List<StoredBucket> = emptyList(),
    )

    @Serializable
    internal data class PrefValue(val type: String, val value: String? = null, val values: List<String> = emptyList())

    @Serializable
    internal data class StoredBucket(
        val version: Int = 1,
        val month: String,
        val tracks: List<TrackEntry> = emptyList(),
        val artists: List<NameEntry> = emptyList(),
        val albums: List<NameEntry> = emptyList(),
        val hours: List<Long> = List(24) { 0L },
        val days: Map<Int, Long> = emptyMap(),
    )

    @Serializable
    internal data class TrackEntry(
        val id: String,
        val title: String = "",
        val artist: String = "",
        val album: String? = null,
        val albumId: String? = null,
        val artistId: String? = null,
        val art: String? = null,
        val ms: Long = 0L,
        val plays: Int = 0,
        val last: Long = 0L,
    )

    @Serializable
    internal data class NameEntry(
        val name: String = "",
        val sub: String? = null,
        val art: String? = null,
        val id: String? = null,
        val ms: Long = 0L,
        val plays: Int = 0,
    )
}
