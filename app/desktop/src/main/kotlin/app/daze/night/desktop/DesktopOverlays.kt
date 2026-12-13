package app.daze.night.desktop

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Which of the app's dialogs, sheets and full-page overlays are showing.
 *
 * One object rather than a score of loose booleans in the app composable. They were nineteen locals
 * that only ever appeared in pairs — a flag and the `if (flag) Dialog(...)` that reads it — and
 * collecting them names the thing they are collectively: what is on top of the page right now.
 */
@Stable
internal class DesktopOverlays {

    /** The signal-chain readout behind the player's quality badge. */
    var pipeline by mutableStateOf(false)

    /** Which device playback is sent to. */
    var audioOutput by mutableStateOf(false)

    /** The party this device is listening with. */
    var listenTogether by mutableStateOf(false)
    var songMenu by mutableStateOf(false)
    var downloadManager by mutableStateOf(false)
    var replay by mutableStateOf(false)
    var playlistDialog by mutableStateOf(false)
    var rename by mutableStateOf(false)
    var delete by mutableStateOf(false)
    var reorder by mutableStateOf(false)
    var nowPlaying by mutableStateOf(false)

    /**
     * Which page of Settings fills the page area, or none. A place like any other: it goes into
     * the back history, so back from a sub-page lands on Settings and back from Settings on
     * wherever it was opened from.
     */
    var settingsPage by mutableStateOf<DesktopSettingsPage?>(null)
    var settingsCategory by mutableStateOf<DesktopSettingsCategory?>(null)
    var lastfmLogin by mutableStateOf(false)
    var listenBrainzToken by mutableStateOf(false)
    var discordToken by mutableStateOf(false)
    var accounts by mutableStateOf(false)
    var signIn by mutableStateOf(false)

    /** The column beside the page with the lyrics or the queue in it, or none. */
    var sidePanel by mutableStateOf<DesktopSidePanel?>(null)

    /** Opens [panel] in the column, or puts the column away if [panel] is what it already shows. */
    fun toggleSidePanel(panel: DesktopSidePanel) {
        sidePanel = if (sidePanel == panel) null else panel
    }
}

/**
 * Settings and the pages its rows lead to. Only the screens are here; the short prompts behind them
 * — a sign-in, a token, a source's address — stay cards over the page, as Android's alerts do.
 */
internal enum class DesktopSettingsPage {
    MAIN,
    EQUALIZER,
    AUDIO_OUTPUT,
    LISTEN_TOGETHER,
    LYRICS_SOURCES,
    CANVAS_SOURCES,
    ARTIST_ARTWORK_SOURCES,
    TRANSLATION_LANGUAGE,
    SPOTIFY_CANVAS,
    INTEGRATIONS,
}

/** The phone's SettingsCategory list, in its order, then the desktop's accounts and About. */
internal enum class DesktopSettingsCategory(val key: String, val fallback: String) {
    DOWNLOADS("downloads", "Downloads"),
    PLAYBACK("playback", "Playback"),
    // The phone's AppRoute.Sources: a page of its own in Settings.
    SOURCES("source", "Sources"),
    CONTENT_PREFERENCES("content_preferences", "Content preferences"),
    APPEARANCE("appearance", "Appearance"),
    PERFORMANCE("performance", "Performance"),
    LOCAL_MUSIC("local_music", "Local music"),
    STORAGE("storage", "Storage"),
    YOUR_DATA("your_data", "Your data"),
    MISCELLANEOUS("miscellaneous", "Miscellaneous"),
    DRIVE_BACKUP("drive_backup_title", "Google Drive backup"),
    LANGUAGE("language", "Language"),
    ACCOUNT("account_integrations", "Account & integrations"),
    ABOUT("about", "About"),
    ;

    val title: String get() = DesktopStrings[key, fallback]

    val icon: androidx.compose.ui.graphics.vector.ImageVector
        get() = with(app.daze.night.ui.icons.SfIcons) {
            when (this@DesktopSettingsCategory) {
                DOWNLOADS -> Download
                PLAYBACK -> PlayCircle
                CONTENT_PREFERENCES -> Video
                APPEARANCE -> Appearance
                PERFORMANCE -> Performance
                LOCAL_MUSIC -> LibraryMusic
                STORAGE -> Storage
                YOUR_DATA -> YourData
                MISCELLANEOUS -> Miscellaneous
                DRIVE_BACKUP -> Cloud
                LANGUAGE -> Language
                ACCOUNT -> Person
                ABOUT -> Info
                SOURCES -> Extension
            }
        }
}
