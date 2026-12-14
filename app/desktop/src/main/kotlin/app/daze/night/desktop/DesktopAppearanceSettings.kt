package app.daze.night.desktop

import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The desktop's chrome is monochrome; only the player and the artwork carry colour. */
internal val DazeAccent = Color.White

/**
 * The toggles read far from the Settings sheet that sets them.
 *
 * Mirrors Android's `AppSettings` for these few: a composable deep in the player or the lyrics
 * pane can collect one without it being threaded down through every caller.
 */
internal object DesktopAppearanceSettings {

    private fun flag(key: String, default: Boolean) =
        MutableStateFlow(DesktopPersistence().boolean(key, default))

    private val _reduceAnimation = flag(KEY_REDUCE_ANIMATION, false)
    private val _reduceDynamicBlur = flag(KEY_REDUCE_DYNAMIC_BLUR, false)
    private val _hideVolumeBar = flag(KEY_HIDE_VOLUME_BAR, false)
    // Windows-style caption buttons at the top right, instead of the traffic lights at the top left.
    private val _windowsCaption = flag("windows_window_controls", false)
    private val _ambientBackdrop = flag(KEY_AMBIENT_BACKDROP, false)
    private val _youtubeVideoCanvasFallback = flag(KEY_YOUTUBE_VIDEO_CANVAS_FALLBACK, true)
    private val _matchPopupBackdrop = flag(KEY_MATCH_POPUP_BACKDROP, true)
    private val _playerBarAtBottom = flag(KEY_PLAYER_BAR_AT_BOTTOM, false)
    private val _hideHomeVideos = flag(KEY_HIDE_HOME_VIDEOS, false)
    private val _hideRecents = flag(KEY_HIDE_RECENTS, false)
    private val _hideTopPicks = flag("hide_top_picks", false)
    private val _hideReportedAiMusic = flag(KEY_HIDE_REPORTED_AI_MUSIC, true)
    // The phone's preferMusicOnly: off, a music video plays as the video's own audio.
    private val _preferMusicOnly = flag("prefer_music_only", false)
    private val _signatureEnabled = flag("signature_api_enabled", true)
    private val _signatureUrl = MutableStateFlow(DesktopPersistence().string("signature_api_url", DEFAULT_SIGNATURE_URL))

    /** The phone's artist signatures: drawn in place of an artist's name, from this server. */
    val signatureEnabled: StateFlow<Boolean> = _signatureEnabled
    val signatureUrl: StateFlow<String> = _signatureUrl

    fun setSignatureEnabled(value: Boolean) = write("signature_api_enabled", value, _signatureEnabled)

    fun setSignatureUrl(value: String) {
        val normalized = app.daze.night.data.canvas.ArtistSignatureRepository.normalizeBaseUrl(value)
        DesktopPersistence().saveString("signature_api_url", normalized)
        _signatureUrl.value = normalized
        app.daze.night.data.canvas.ArtistSignatureRepository.clear()
    }

    const val DEFAULT_SIGNATURE_URL = "https://signature.coax.site"
    private val _hideHomeMoods = flag("hide_home_moods", false)

    val hideTopPicks: StateFlow<Boolean> = _hideTopPicks
    val hideReportedAiMusic: StateFlow<Boolean> = _hideReportedAiMusic
    val preferMusicOnly: StateFlow<Boolean> = _preferMusicOnly
    val hideHomeMoods: StateFlow<Boolean> = _hideHomeMoods

    fun setHideTopPicks(value: Boolean) = write("hide_top_picks", value, _hideTopPicks)
    fun setHideReportedAiMusic(value: Boolean) = write(KEY_HIDE_REPORTED_AI_MUSIC, value, _hideReportedAiMusic)
    fun setPreferMusicOnly(value: Boolean) = write("prefer_music_only", value, _preferMusicOnly)

    fun setHideHomeMoods(value: Boolean) = write("hide_home_moods", value, _hideHomeMoods)

    /** Leaves music videos out of Home, as the phone's setting does. */
    val hideHomeVideos: StateFlow<Boolean> = _hideHomeVideos

    /** Leaves the Recents shelf out of Home. */
    val hideRecents: StateFlow<Boolean> = _hideRecents

    fun setHideHomeVideos(value: Boolean) = write(KEY_HIDE_HOME_VIDEOS, value, _hideHomeVideos)

    fun setHideRecents(value: Boolean) = write(KEY_HIDE_RECENTS, value, _hideRecents)

    /** Freezes the main player's gradient instead of drifting. */
    val reduceAnimation: StateFlow<Boolean> = _reduceAnimation

    /** Swaps frosted glass for solid fills across the app. */
    val reduceDynamicBlur: StateFlow<Boolean> = _reduceDynamicBlur

    /** Removes the volume slider from the main player. */
    val hideVolumeBar: StateFlow<Boolean> = _hideVolumeBar
    val windowsCaption: StateFlow<Boolean> = _windowsCaption

    /** Diffuses current artwork colors under the window glass chrome like Apple Music. */
    val ambientBackdrop: StateFlow<Boolean> = _ambientBackdrop

    /** Uses a matched YouTube music video only after all animated Canvas providers have no result. */
    val youtubeVideoCanvasFallback: StateFlow<Boolean> = _youtubeVideoCanvasFallback

    /** Gives the sidebar, lyrics/queue, Settings and other app panels the popup's frosted surface. */
    val matchPopupBackdrop: StateFlow<Boolean> = _matchPopupBackdrop

    /** Moves the main player and window-controls strip below the page. */
    val playerBarAtBottom: StateFlow<Boolean> = _playerBarAtBottom

    fun setReduceAnimation(value: Boolean) = write(KEY_REDUCE_ANIMATION, value, _reduceAnimation)

    fun setReduceDynamicBlur(value: Boolean) = write(KEY_REDUCE_DYNAMIC_BLUR, value, _reduceDynamicBlur)

    fun setHideVolumeBar(value: Boolean) = write(KEY_HIDE_VOLUME_BAR, value, _hideVolumeBar)
    fun setWindowsCaption(value: Boolean) = write("windows_window_controls", value, _windowsCaption)

    fun setAmbientBackdrop(value: Boolean) = write(KEY_AMBIENT_BACKDROP, value, _ambientBackdrop)

    fun setYoutubeVideoCanvasFallback(value: Boolean) =
        write(KEY_YOUTUBE_VIDEO_CANVAS_FALLBACK, value, _youtubeVideoCanvasFallback)

    fun setMatchPopupBackdrop(value: Boolean) = write(KEY_MATCH_POPUP_BACKDROP, value, _matchPopupBackdrop)

    fun setPlayerBarAtBottom(value: Boolean) = write(KEY_PLAYER_BAR_AT_BOTTOM, value, _playerBarAtBottom)

    private fun write(key: String, value: Boolean, into: MutableStateFlow<Boolean>) {
        DesktopPersistence().saveBoolean(key, value)
        into.value = value
    }

    internal const val KEY_REDUCE_ANIMATION = "reduce_animation"
    internal const val KEY_REDUCE_DYNAMIC_BLUR = "reduce_dynamic_blur"
    internal const val KEY_HIDE_VOLUME_BAR = "hide_volume_bar"
    internal const val KEY_AMBIENT_BACKDROP = "ambient_backdrop"
    internal const val KEY_YOUTUBE_VIDEO_CANVAS_FALLBACK = "youtube_video_canvas_fallback"
    internal const val KEY_MATCH_POPUP_BACKDROP = "match_popup_backdrop"
    internal const val KEY_PLAYER_BAR_AT_BOTTOM = "player_bar_at_bottom"
    internal const val KEY_HIDE_HOME_VIDEOS = "hide_home_videos"
    internal const val KEY_HIDE_RECENTS = "hide_recents"
    internal const val KEY_HIDE_REPORTED_AI_MUSIC = "hide_reported_ai_music"
}
