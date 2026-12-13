package app.daze.night.desktop

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.daze.night.ui.icons.SfIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

@Composable
internal fun DesktopDriveBackupSettingsRow(onClick: () -> Unit) {
    val settings by DesktopDriveBackup.settings.collectAsState()
    val value = when {
        settings.account == null -> DesktopStrings["off", "Off"]
        settings.needsSignIn -> driveText("drive_sign_in_again", "Sign in")
        settings.needsDevice -> driveText("drive_device_not_set", "Choose device")
        settings.lastSyncAt > 0L -> driveTime(settings.lastSyncAt)
        else -> driveText("drive_backup_never", "Never")
    }
    SettingsRow(
        icon = SfIcons.Cloud,
        title = driveText("drive_backup_title", "Google Drive backup"),
        subtitle = driveText("drive_backup_row_subtitle", "Back up and sync Replay across your devices"),
        value = value,
        onClick = onClick,
    )
}

@Composable
internal fun DesktopDriveBackupUi() {
    val settings by DesktopDriveBackup.settings.collectAsState()
    val progress by DesktopDriveBackup.progress.collectAsState()
    val devices by DesktopDriveBackup.devices.collectAsState()
    val result by DesktopDriveBackup.result.collectAsState()
    val scope = rememberCoroutineScope()

    var connectError by remember { mutableStateOf<String?>(null) }
    var confirmDisconnect by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<DesktopRemoteDevice?>(null) }
    var restoreTarget by remember { mutableStateOf<DesktopRemoteDevice?>(null) }
    var showRestorePicker by remember { mutableStateOf(false) }
    var renameValue by remember { mutableStateOf<String?>(null) }

    val running = progress !is DesktopDriveBackup.Progress.Idle
    val ready = settings.account != null && settings.identity.deviceId != null

    androidx.compose.runtime.LaunchedEffect(settings.account, settings.needsSignIn) {
        if (DesktopDriveBackup.available && settings.account != null && !settings.needsSignIn) {
            DesktopDriveBackup.refreshDevices()
        }
    }

    fun signIn(after: () -> Unit = {}) {
        scope.launch {
            connectError = null
            try {
                DesktopDriveBackup.signIn()
                after()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                connectError = e.message ?: e.javaClass.simpleName
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        if (!DesktopDriveBackup.available) {
            SettingsGroup("") {
                SettingsRow(
                    icon = SfIcons.CloudOff,
                    title = driveText("d_drive_no_sign_in", "This build has no Google sign-in"),
                    subtitle = null,
                )
            }
        } else {
            SettingsGroup("") {
                SettingsRow(
                    icon = SfIcons.History,
                    title = driveText("drive_sync_last", "Last sync"),
                    subtitle = resultMessage(result, settings.lastError),
                    value = if (settings.lastSyncAt > 0L) driveTime(settings.lastSyncAt)
                    else driveText("drive_backup_never", "Never"),
                )
                if (running) DesktopDriveProgress(progress)
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 18.dp)) {
                    Button(
                        onClick = {
                            DesktopDriveBackup.clearResult()
                            if (settings.needsSignIn) {
                                val hadDevice = settings.identity.deviceId != null
                                signIn { if (hadDevice) DesktopDriveBackup.syncNow() }
                            } else {
                                DesktopDriveBackup.syncNow()
                            }
                        },
                        enabled = ready && !running,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(driveText("drive_sync_now", "Sync now"))
                    }
                }
            }

            SettingsGroup(
                title = driveText("drive_account_header", "Google account"),
                footer = connectError?.let { driveFormat("drive_connect_failed", "Couldn't connect: %1\$s", it) },
            ) {
                when {
                    settings.account == null -> SettingsRow(
                        icon = SfIcons.Person,
                        title = driveText("drive_connect", "Connect Google Drive"),
                        subtitle = driveText("d_drive_connect_subtitle", "Choose an account on this computer to back up to"),
                        onClick = { signIn() },
                    )
                    settings.needsSignIn -> SettingsRow(
                        icon = SfIcons.Person,
                        title = settings.account.orEmpty(),
                        subtitle = driveText("drive_sign_in_again_subtitle", "Google Drive access was removed. Sign in again to keep backing up."),
                        value = driveText("drive_sign_in_again", "Sign in"),
                        onClick = { signIn() },
                    )
                    else -> SettingsRow(
                        icon = SfIcons.Person,
                        title = settings.accountName ?: settings.account.orEmpty(),
                        subtitle = settings.account.takeIf { settings.accountName != null },
                        value = driveText("disconnect", "Disconnect"),
                        onClick = { if (!running) confirmDisconnect = true },
                    )
                }
            }

            if (settings.account != null) {
                SettingsGroup(
                    title = driveText("d_drive_this_computer_header", "This computer"),
                    footer = settings.forkedTo?.let {
                        driveFormat(
                            "d_drive_forked_notice",
                            "Another computer restored as this device, so this computer now syncs as %1\$s.",
                            it,
                        )
                    },
                ) {
                    if (settings.needsDevice) {
                        SettingsRow(
                            icon = SfIcons.CloudUpload,
                            title = driveText("d_drive_choose_device", "Choose this computer's device"),
                            subtitle = driveText("drive_choose_device_subtitle", "Back up as a new device, or restore as one already in Drive"),
                            onClick = { if (!running) showRestorePicker = true },
                        )
                    } else {
                        SettingsRow(
                            icon = SfIcons.Devices,
                            title = settings.identity.deviceName,
                            subtitle = driveText("d_drive_this_computer_subtitle", "The device this computer backs up as"),
                            value = driveText("drive_rename", "Rename"),
                            onClick = {
                                if (!running) {
                                    DesktopDriveBackup.dismissForkNotice()
                                    renameValue = settings.identity.deviceName
                                }
                            },
                        )
                    }
                }
            }

            SettingsGroup(
                title = driveText("drive_auto_sync_header", "Auto sync"),
                footer = driveText(
                    "d_drive_auto_sync_footer",
                    "This computer uploads its listening and downloads your other devices' in the background. A sync you start by hand counts toward the schedule.",
                ),
            ) {
                DesktopBackupFrequency.entries.forEach { frequency ->
                    SettingsRow(
                        icon = if (frequency == settings.frequency) SfIcons.Check else SfIcons.Cloud,
                        title = frequencyLabel(frequency),
                        subtitle = null,
                        onClick = if (ready && !settings.needsSignIn && !running) ({ DesktopDriveBackup.setFrequency(frequency) }) else null,
                    )
                }
            }

            if (settings.account != null && !settings.needsSignIn) {
                SettingsGroup(
                    title = driveText("drive_devices_header", "Devices"),
                    footer = driveText("drive_devices_footer", "Listening from every device adds up in Replay. Tap a device to delete its backup."),
                ) {
                    when (val state = devices) {
                        DesktopDriveBackup.Devices.Unknown, DesktopDriveBackup.Devices.Checking -> SettingsRow(
                            icon = SfIcons.Cloud,
                            title = driveText("drive_devices_checking", "Looking for devices…"),
                            subtitle = null,
                        )
                        is DesktopDriveBackup.Devices.Failed -> SettingsRow(
                            icon = SfIcons.ErrorOutline,
                            title = driveFormat("drive_devices_failed", "Couldn't load devices: %1\$s", state.message),
                            subtitle = null,
                            onClick = { scope.launch { DesktopDriveBackup.refreshDevices() } },
                        )
                        is DesktopDriveBackup.Devices.Loaded -> if (state.list.isEmpty()) {
                            SettingsRow(icon = SfIcons.Cloud, title = driveText("drive_devices_none", "No devices in this account yet"), subtitle = null)
                        } else {
                            state.list.forEach { device ->
                                val mine = device.deviceId == settings.identity.deviceId
                                SettingsRow(
                                    icon = SfIcons.Devices,
                                    title = device.name,
                                    subtitle = deviceDescription(device),
                                    value = if (mine) driveText("d_drive_this_computer", "This computer") else null,
                                    onClick = if (!running) ({ deleteTarget = device }) else null,
                                )
                            }
                        }
                    }
                }
            }

            SettingsGroup(
                title = driveText("drive_restore_header", "Restore"),
                footer = driveText("drive_backup_footer", "Backups are kept in a hidden app folder in your Google Drive and count toward your Drive storage. Passwords and sign-ins are never included. To delete it, open Drive → Settings → Manage apps."),
            ) {
                SettingsRow(
                    icon = SfIcons.Cloud,
                    title = driveText("drive_restore_as_title", "Restore as another device"),
                    subtitle = if (settings.account != null && !settings.needsSignIn) {
                        driveText("drive_restore_as_subtitle", "Pick a device in your Drive to continue as")
                    } else {
                        driveText("drive_restore_connect_first", "Connect a Google account first")
                    },
                    onClick = if (ready && !settings.needsSignIn && !running) ({ showRestorePicker = true }) else null,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (confirmDisconnect) {
        DriveConfirmationDialog(
            title = driveText("drive_disconnect_confirm_title", "Disconnect Google Drive?"),
            message = driveText(
                "d_drive_disconnect_confirm_body",
                "Syncing stops. Everything already in your Drive is kept, and your other devices' listening is removed from Replay on this computer until you connect again.",
            ),
            confirm = driveText("disconnect", "Disconnect"),
            onConfirm = {
                DesktopDriveBackup.clearResult()
                DesktopDriveBackup.disconnect()
                confirmDisconnect = false
            },
            onDismiss = { confirmDisconnect = false },
        )
    }

    deleteTarget?.let { device ->
        val mine = device.deviceId == settings.identity.deviceId
        DriveConfirmationDialog(
            title = driveFormat("drive_remove_confirm_title", "Delete the backup of %1\$s?", device.name),
            message = if (mine) {
                driveText(
                    "d_drive_delete_mine_body",
                    "This computer's backup is deleted from Google Drive and auto sync is turned off. Replay on this computer keeps everything, and Sync now starts a new backup.",
                )
            } else {
                driveText("drive_remove_confirm_body", "Its backup is deleted from Google Drive and its listening leaves Replay on all your devices. This can't be undone.")
            },
            confirm = driveText("delete", "Delete"),
            onConfirm = {
                DesktopDriveBackup.clearResult()
                DesktopDriveBackup.remove(device)
                deleteTarget = null
            },
            onDismiss = { deleteTarget = null },
        )
    }

    if (showRestorePicker) {
        DriveRestorePicker(
            settings = settings,
            devices = devices,
            onChooseNew = {
                DesktopDriveBackup.chooseNewDevice()
                showRestorePicker = false
            },
            onRestore = {
                restoreTarget = it
                showRestorePicker = false
            },
            onRetry = { scope.launch { DesktopDriveBackup.refreshDevices() } },
            onDismiss = { showRestorePicker = false },
        )
    }

    restoreTarget?.let { device ->
        DriveConfirmationDialog(
            title = driveFormat("drive_restore_confirm_title", "Restore as %1\$s?", device.name),
            message = driveFormat(
                "d_drive_restore_confirm_body",
                "This computer becomes %1\$s. Its listening history and settings replace this computer's, and from now on this computer syncs as %1\$s. Sign-ins aren't included.",
                device.name,
                device.name,
            ),
            confirm = driveText("drive_restore_action", "Restore"),
            onConfirm = {
                DesktopDriveBackup.clearResult()
                DesktopDriveBackup.restoreAs(device)
                restoreTarget = null
            },
            onDismiss = { restoreTarget = null },
        )
    }

    renameValue?.let { initial ->
        var value by remember(initial) { mutableStateOf(initial) }
        DriveRenameDialog(
            value = value,
            onValueChange = { value = it.take(60) },
            onSave = {
                DesktopDriveBackup.rename(value)
                renameValue = null
            },
            onDismiss = { renameValue = null },
        )
    }
}

@Composable
private fun DesktopDriveProgress(progress: DesktopDriveBackup.Progress) {
    val step = (progress as? DesktopDriveBackup.Progress.Running)?.step
    val (label, fraction) = when (step) {
        null, DesktopDriveSync.Step.Preparing -> driveText("drive_sync_preparing", "Preparing sync…") to null
        is DesktopDriveSync.Step.Uploading -> driveFormat(
            "drive_sync_uploading",
            "Uploading month %1\$d of %2\$d",
            (step.done + 1).coerceAtMost(step.total).coerceAtLeast(1),
            step.total.coerceAtLeast(1),
        ) to step.done.fractionOf(step.total)
        is DesktopDriveSync.Step.Downloading -> driveFormat(
            "drive_sync_downloading",
            "Downloading from %1\$s · %2\$d of %3\$d",
            step.device,
            (step.done + 1).coerceAtMost(step.total).coerceAtLeast(1),
            step.total.coerceAtLeast(1),
        ) to step.done.fractionOf(step.total)
        DesktopDriveSync.Step.Restoring -> driveText("drive_backup_restoring", "Restoring…") to null
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            fraction?.let { Text("${(it * 100).toInt()}%", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall) }
        }
        Spacer(Modifier.height(8.dp))
        if (fraction == null) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f),
            )
        } else {
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f),
            )
        }
    }
}

@Composable
private fun DriveRestorePicker(
    settings: DesktopDriveBackup.Settings,
    devices: DesktopDriveBackup.Devices,
    onChooseNew: () -> Unit,
    onRestore: (DesktopRemoteDevice) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 480, popup = true) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp)) {
            Text(driveText("drive_devices_title", "Back up or restore as"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (settings.needsDevice) {
                Text(
                    driveText("drive_restore_as_footer", "This computer becomes the device you pick: its listening history and settings replace this computer's."),
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 5.dp),
                )
            }
        }
        if (settings.needsDevice) {
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            DriveDialogRow(
                icon = SfIcons.CloudUpload,
                title = driveText("drive_new_device", "Back up as a new device"),
                subtitle = driveText(
                    "d_drive_new_device_footer",
                    "Keeps this computer's listening as its own device. Your other devices' listening is added to Replay alongside it.",
                ),
                onClick = onChooseNew,
            )
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
        Text(
            driveText("drive_restore_as_header", "Restore as"),
            color = DesktopSecondary,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(start = 22.dp, top = 12.dp, bottom = 4.dp),
        )
        when (devices) {
            DesktopDriveBackup.Devices.Unknown, DesktopDriveBackup.Devices.Checking -> DriveDialogRow(
                icon = SfIcons.Cloud,
                title = driveText("drive_devices_checking", "Looking for devices…"),
                subtitle = null,
                onClick = null,
            )
            is DesktopDriveBackup.Devices.Failed -> DriveDialogRow(
                icon = SfIcons.ErrorOutline,
                title = driveFormat("drive_devices_failed", "Couldn't load devices: %1\$s", devices.message),
                subtitle = null,
                onClick = onRetry,
            )
            is DesktopDriveBackup.Devices.Loaded -> {
                val others = devices.list.filter { it.deviceId != settings.identity.deviceId }
                if (others.isEmpty()) {
                    DriveDialogRow(
                        icon = SfIcons.Cloud,
                        title = driveText("drive_devices_none_other", "No other devices in this account yet"),
                        subtitle = null,
                        onClick = null,
                    )
                } else {
                    others.forEach { device ->
                        DriveDialogRow(
                            icon = SfIcons.Devices,
                            title = device.name,
                            subtitle = deviceDescription(device),
                            value = driveText("drive_restore_action", "Restore"),
                            onClick = { onRestore(device) },
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text(driveText("cancel", "Cancel"), color = DesktopSecondary) }
        }
    }
}

@Composable
private fun DriveRenameDialog(
    value: String,
    onValueChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 420, popup = true) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp)) {
            Text(driveText("d_drive_rename_title", "Rename this computer"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                driveText("d_drive_rename_message", "Your other devices show this computer by this name."),
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 5.dp, bottom = 14.dp),
            )
        }
        DialogField(
            value = value,
            onValueChange = onValueChange,
            placeholder = driveText("d_drive_rename_title", "Rename this computer"),
            onSubmit = { if (value.isNotBlank()) onSave() },
        )
        DialogActions(
            confirm = driveText("save", "Save"),
            confirmEnabled = value.isNotBlank(),
            busy = false,
            onConfirm = onSave,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun DriveConfirmationDialog(
    title: String,
    message: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 460, popup = true) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(message, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 7.dp))
        }
        HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
        DialogActions(
            confirm = confirm,
            confirmEnabled = true,
            busy = false,
            onConfirm = onConfirm,
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun DriveDialogRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String?,
    value: String? = null,
    onClick: (() -> Unit)?,
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.material3.Icon(icon, contentDescription = null, tint = DesktopSecondary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        }
        if (value != null) Text(value, color = DesktopSecondary, style = MaterialTheme.typography.bodyMedium)
        if (onClick != null) {
            Spacer(Modifier.size(10.dp))
            androidx.compose.material3.Icon(SfIcons.ChevronRight, contentDescription = null, tint = DesktopSecondary, modifier = Modifier.size(18.dp))
        }
    }
}

private fun resultMessage(result: DesktopDriveBackup.Result?, lastError: String?): String? = when (result) {
    DesktopDriveBackup.Result.Synced -> driveText("drive_sync_done", "Synced just now")
    is DesktopDriveBackup.Result.Restored -> driveFormat(
        "drive_restore_as_done",
        "Now syncing as %1\$s · %2\$s",
        result.device,
        monthCount(result.months),
    )
    is DesktopDriveBackup.Result.Failed -> driveFormat(
        if (result.restoring) "drive_restore_failed" else "drive_sync_failed",
        if (result.restoring) "Restore failed: %1\$s" else "Sync failed: %1\$s",
        result.message,
    )
    null -> lastError?.let { driveFormat("drive_sync_failed", "Sync failed: %1\$s", it) }
}

private fun frequencyLabel(frequency: DesktopBackupFrequency): String = when (frequency) {
    DesktopBackupFrequency.OFF -> DesktopStrings["off", "Off"]
    DesktopBackupFrequency.DAILY -> driveText("drive_frequency_daily", "Daily")
    DesktopBackupFrequency.WEEKLY -> driveText("drive_frequency_weekly", "Weekly")
    DesktopBackupFrequency.MONTHLY -> driveText("drive_frequency_monthly", "Monthly")
}

private fun deviceDescription(device: DesktopRemoteDevice): String = buildList {
    if (device.updatedAt > 0L) add(driveFormat("drive_device_synced", "Synced %1\$s", driveTime(device.updatedAt)))
    if (device.months > 0) add(monthCount(device.months))
    if (device.sizeBytes > 0L) add(formatBytes(device.sizeBytes))
}.joinToString(" · ")

private fun monthCount(count: Int): String = driveText(
    "d_drive_month_count",
    if (count == 1) "$count listening month" else "$count listening months",
)

private fun driveText(key: String, fallback: String): String = DesktopStrings[key, fallback]

private fun driveFormat(key: String, fallback: String, vararg arguments: Any?): String =
    DesktopStrings.format(key, *arguments, fallback = fallback)

private fun driveTime(millis: Long): String = runCatching {
    val locale = Locale.forLanguageTag(DesktopStrings.resolvedTag())
    val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withLocale(locale)
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(formatter)
}.getOrDefault(DesktopStrings["drive_backup_never", "Never"])

private fun formatBytes(bytes: Long): String {
    val locale = Locale.forLanguageTag(DesktopStrings.resolvedTag())
    if (bytes < 1024) return "$bytes B"
    val unit = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceIn(1, 5)
    val value = bytes / 1024.0.pow(unit.toDouble())
    val number = java.text.NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 1 }
    return "${number.format(value)} ${listOf("", "KB", "MB", "GB", "TB", "PB")[unit]}"
}

private fun Int.fractionOf(total: Int): Float? = if (total > 0) (toFloat() / total).coerceIn(0f, 1f) else null

