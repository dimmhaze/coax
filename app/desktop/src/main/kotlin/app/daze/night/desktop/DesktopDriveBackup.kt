package app.daze.night.desktop

import app.daze.night.data.backup.DriveApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.prefs.Preferences

internal enum class DesktopBackupFrequency(val days: Long) { OFF(0), DAILY(1), WEEKLY(7), MONTHLY(30) }

/**
 * The phone's DriveBackup: which Google account and device this computer backs up as, how often,
 * and the sync, restore and delete actions. Runs on a timer while daze is open instead of
 * WorkManager, and catches up when it starts.
 */
internal object DesktopDriveBackup {
    data class Settings(
        val account: String? = null,
        val accountName: String? = null,
        val frequency: DesktopBackupFrequency = DesktopBackupFrequency.DAILY,
        val lastSyncAt: Long = 0L,
        val lastError: String? = null,
        val needsSignIn: Boolean = false,
        val identity: DesktopDeviceIdentity = DesktopDeviceIdentity(installId = ""),
        val forkedTo: String? = null,
    ) {
        val needsDevice: Boolean get() = account != null && identity.deviceId == null
    }

    sealed interface Progress {
        data object Idle : Progress
        data class Running(val step: DesktopDriveSync.Step) : Progress
    }

    sealed interface Devices {
        data object Unknown : Devices
        data object Checking : Devices
        data class Loaded(val list: List<DesktopRemoteDevice>) : Devices
        data class Failed(val message: String) : Devices
    }

    sealed interface Result {
        data object Synced : Result
        data class Restored(val months: Int, val device: String) : Result
        data class Failed(val message: String, val restoring: Boolean) : Result
    }

    private class NeedsSignIn : Exception("Sign in to Google Drive again to continue")

    // Kept apart from the app's settings node, so an export or a restored device never carries
    // this computer's identity or its Google sign-in.
    private val prefs: Preferences = Preferences.userRoot().node("app.daze.night.desktop.drive")
    private const val KEY_ACCOUNT = "account"
    private const val KEY_ACCOUNT_NAME = "account_name"
    private const val KEY_REFRESH = "refresh_token"
    private const val KEY_FREQUENCY = "frequency"
    private const val KEY_LAST_SYNC = "last_sync_at"
    private const val KEY_LAST_PULL = "last_pull_at"
    private const val KEY_LAST_ERROR = "last_error"
    private const val KEY_NEEDS_SIGN_IN = "needs_sign_in"
    private const val KEY_INSTALL_ID = "install_id"
    private const val KEY_DEVICE_ID = "device_id"
    private const val KEY_DEVICE_NAME = "device_name"
    private const val KEY_ADOPTED_AT = "adopted_manifest_at"
    private const val KEY_FORKED_TO = "forked_to"

    private val CATCH_UP_MILLIS = TimeUnit.HOURS.toMillis(12)
    private val CHECK_EVERY_MILLIS = TimeUnit.MINUTES.toMillis(30)

    val directory: File by lazy {
        val state = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() }
            ?: "${System.getProperty("user.home")}/.local/state"
        File(state, "daze/drive").apply { mkdirs() }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val running = Mutex()

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    private val _progress = MutableStateFlow<Progress>(Progress.Idle)
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    private val _devices = MutableStateFlow<Devices>(Devices.Unknown)
    val devices: StateFlow<Devices> = _devices.asStateFlow()

    private val _result = MutableStateFlow<Result?>(null)
    val result: StateFlow<Result?> = _result.asStateFlow()

    /** Replay reads other devices' months from disk; this ticks when they change. */
    private val _peersVersion = MutableStateFlow(0)
    val peersVersion: StateFlow<Int> = _peersVersion.asStateFlow()

    val available: Boolean get() = DesktopGoogleAuth.available

    /** Once, at start: the catch-up pull, then the schedule. */
    fun start() {
        if (_settings.value.identity.installId.isEmpty()) {
            save { it.copy(identity = it.identity.copy(installId = UUID.randomUUID().toString())) }
        }
        scope.launch {
            val s = _settings.value
            if (s.account != null && !s.needsDevice && !s.needsSignIn &&
                System.currentTimeMillis() - prefs.getLong(KEY_LAST_PULL, 0L) >= CATCH_UP_MILLIS
            ) {
                runSync(push = scheduledRunDue())
            }
            while (true) {
                delay(CHECK_EVERY_MILLIS)
                if (scheduledRunDue() && !_settings.value.needsSignIn) runSync(push = true)
            }
        }
    }

    fun setFrequency(frequency: DesktopBackupFrequency) = save { it.copy(frequency = frequency) }

    fun rename(name: String) {
        val trimmed = name.trim().take(60)
        if (trimmed.isEmpty()) return
        save { it.copy(identity = it.identity.copy(deviceName = trimmed)) }
    }

    fun clearResult() {
        _result.value = null
    }

    fun dismissForkNotice() = save { it.copy(forkedTo = null) }

    /** Signs in through the browser; throws with the reason when it doesn't work out. */
    suspend fun signIn() {
        val grant = DesktopGoogleAuth.signIn()
        val profile = DriveApi.profile(grant.accessToken)
        val email = profile.email ?: error("Couldn't tell which Google account that was")
        prefs.put(KEY_REFRESH, grant.refreshToken)
        save {
            it.copy(
                account = email,
                accountName = profile.name,
                needsSignIn = false,
                lastError = if (it.needsSignIn) null else it.lastError,
            )
        }
        refreshDevices()
        val found = (_devices.value as? Devices.Loaded)?.list.orEmpty()
        if (_settings.value.needsDevice && found.isEmpty()) chooseNewDevice()
    }

    fun disconnect() {
        if (_settings.value.account == null) return
        val refresh = prefs.get(KEY_REFRESH, null)
        prefs.remove(KEY_REFRESH)
        save { Settings(frequency = it.frequency, identity = it.identity) }
        _devices.value = Devices.Unknown
        DesktopPeerListening.clear()
        _peersVersion.update { it + 1 }
        if (refresh != null) scope.launch { DesktopGoogleAuth.revoke(refresh) }
    }

    suspend fun refreshDevices() {
        if (_settings.value.account == null) {
            _devices.value = Devices.Unknown
            return
        }
        _devices.value = Devices.Checking
        _devices.value = try {
            Devices.Loaded(withToken { DesktopDriveSync.devices(it) })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Devices.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    fun chooseNewDevice() {
        if (_settings.value.identity.deviceId != null) return
        save {
            it.copy(
                identity = it.identity.copy(
                    deviceId = UUID.randomUUID().toString(),
                    deviceName = it.identity.deviceName.ifBlank { defaultDeviceName() },
                    adoptedManifestAt = null,
                ),
            )
        }
        syncNow()
    }

    fun restoreAs(device: DesktopRemoteDevice) {
        scope.launch {
            if (!running.tryLock()) return@launch
            var restored: DesktopDriveSync.Restored? = null
            try {
                val keepLocal = _settings.value.identity.deviceId == null || !DesktopDriveSync.hasSynced()
                restored = withToken { token ->
                    DesktopDriveSync.restoreAs(token, _settings.value.identity, device, keepLocal) { step ->
                        _progress.value = Progress.Running(step)
                    }
                }
                save { it.copy(identity = restored.identity, forkedTo = null) }
                _peersVersion.update { it + 1 }
                _result.value = Result.Restored(restored.months, device.name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: NeedsSignIn) {
            } catch (e: Exception) {
                _result.value = Result.Failed(e.message ?: e.javaClass.simpleName, restoring = true)
            } finally {
                _progress.value = Progress.Idle
                running.unlock()
            }
            if (restored != null) {
                runSync(push = true)
                // Settings are read at start, as after Import data.
                if (restored.settingsApplied) DesktopDataTransfer.relaunch()
            }
        }
    }

    fun remove(device: DesktopRemoteDevice) {
        val mine = device.deviceId == _settings.value.identity.deviceId
        scope.launch {
            if (!running.tryLock()) return@launch
            try {
                withToken { DesktopDriveSync.remove(it, device) }
                _peersVersion.update { it + 1 }
                if (mine) {
                    DesktopDriveSync.clearSynced()
                    save {
                        it.copy(
                            frequency = DesktopBackupFrequency.OFF,
                            lastSyncAt = 0L,
                            lastError = null,
                            identity = it.identity.copy(adoptedManifestAt = null),
                        )
                    }
                }
                refreshDevices()
            } catch (e: CancellationException) {
                throw e
            } catch (_: NeedsSignIn) {
            } catch (e: Exception) {
                _result.value = Result.Failed(e.message ?: e.javaClass.simpleName, restoring = false)
            } finally {
                running.unlock()
            }
        }
    }

    fun syncNow() {
        scope.launch {
            _result.value = when (val outcome = runSync(push = true)) {
                is RunOutcome.Done -> Result.Synced
                is RunOutcome.Failed -> Result.Failed(outcome.message, restoring = false)
                RunOutcome.Busy, RunOutcome.NotReady -> null
            }
        }
    }

    private sealed interface RunOutcome {
        data object Done : RunOutcome
        data class Failed(val message: String) : RunOutcome
        data object NotReady : RunOutcome
        data object Busy : RunOutcome
    }

    private suspend fun runSync(push: Boolean): RunOutcome {
        val s = _settings.value
        if (s.account == null || s.needsDevice) return RunOutcome.NotReady
        if (!running.tryLock()) return RunOutcome.Busy
        return try {
            val report = withToken { token ->
                DesktopDriveSync.sync(token, _settings.value.identity, push) { step ->
                    _progress.value = Progress.Running(step)
                }
            }
            val now = System.currentTimeMillis()
            prefs.putLong(KEY_LAST_PULL, now)
            save {
                it.copy(
                    identity = report.identity,
                    lastSyncAt = if (push) now else it.lastSyncAt,
                    lastError = null,
                    forkedTo = report.forkedTo ?: it.forkedTo,
                )
            }
            _devices.value = Devices.Loaded(report.devices)
            _peersVersion.update { it + 1 }
            DesktopTrackLog.log("drive: synced, ${report.uploaded} up, ${report.downloaded} down")
            RunOutcome.Done
        } catch (e: CancellationException) {
            throw e
        } catch (_: NeedsSignIn) {
            RunOutcome.NotReady
        } catch (e: Exception) {
            val message = e.message ?: e.javaClass.simpleName
            DesktopTrackLog.log("drive: sync failed: $message")
            save { it.copy(lastError = message) }
            RunOutcome.Failed(message)
        } finally {
            _progress.value = Progress.Idle
            running.unlock()
        }
    }

    private fun scheduledRunDue(): Boolean {
        val s = _settings.value
        if (s.account == null || s.needsDevice || s.frequency == DesktopBackupFrequency.OFF) return false
        return System.currentTimeMillis() - s.lastSyncAt >= TimeUnit.DAYS.toMillis(s.frequency.days)
    }

    private suspend fun <T> withToken(block: suspend (String) -> T): T {
        val first = token()
        return try {
            block(first)
        } catch (e: DriveApi.Unauthorized) {
            DesktopGoogleAuth.forget()
            block(token())
        }
    }

    private suspend fun token(): String {
        val refresh = prefs.get(KEY_REFRESH, null)
        if (_settings.value.account == null || refresh == null) throw NeedsSignIn()
        return try {
            DesktopGoogleAuth.accessToken(refresh)
        } catch (e: DesktopGoogleAuth.Revoked) {
            save { it.copy(needsSignIn = true) }
            throw NeedsSignIn()
        }
    }

    fun defaultDeviceName(): String =
        (System.getenv("COMPUTERNAME") ?: System.getenv("HOSTNAME") ?: runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrNull())
            ?.takeIf { it.isNotBlank() && it != "localhost" }
            ?.let { it.lowercase().replaceFirstChar(Char::titlecase) }
            ?: "This computer"

    private fun read(): Settings = Settings(
        account = prefs.get(KEY_ACCOUNT, null),
        accountName = prefs.get(KEY_ACCOUNT_NAME, null),
        frequency = prefs.get(KEY_FREQUENCY, null)
            ?.let { name -> DesktopBackupFrequency.entries.firstOrNull { it.name == name } }
            ?: DesktopBackupFrequency.DAILY,
        lastSyncAt = prefs.getLong(KEY_LAST_SYNC, 0L),
        lastError = prefs.get(KEY_LAST_ERROR, null),
        needsSignIn = prefs.getBoolean(KEY_NEEDS_SIGN_IN, false),
        identity = DesktopDeviceIdentity(
            installId = prefs.get(KEY_INSTALL_ID, null).orEmpty(),
            deviceId = prefs.get(KEY_DEVICE_ID, null),
            deviceName = prefs.get(KEY_DEVICE_NAME, null).orEmpty(),
            adoptedManifestAt = prefs.get(KEY_ADOPTED_AT, null),
        ),
        forkedTo = prefs.get(KEY_FORKED_TO, null),
    )

    private fun save(change: (Settings) -> Settings) {
        _settings.update(change)
        val s = _settings.value
        fun put(key: String, value: String?) = if (value == null) prefs.remove(key) else prefs.put(key, value)
        put(KEY_ACCOUNT, s.account)
        put(KEY_ACCOUNT_NAME, s.accountName)
        put(KEY_FREQUENCY, s.frequency.name)
        prefs.putLong(KEY_LAST_SYNC, s.lastSyncAt)
        put(KEY_LAST_ERROR, s.lastError)
        prefs.putBoolean(KEY_NEEDS_SIGN_IN, s.needsSignIn)
        put(KEY_INSTALL_ID, s.identity.installId)
        put(KEY_DEVICE_ID, s.identity.deviceId)
        put(KEY_DEVICE_NAME, s.identity.deviceName)
        put(KEY_ADOPTED_AT, s.identity.adoptedManifestAt)
        put(KEY_FORKED_TO, s.forkedTo)
        runCatching { prefs.flush() }
    }
}
