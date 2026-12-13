package app.daze.night.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.daze.night.data.canvas.CanvasArtwork
import app.daze.night.data.canvas.CanvasProviderPolicy
import app.daze.night.data.artist.ArtistArtworkProviderPolicy
import app.daze.night.data.innertube.StreamResolver
import app.daze.night.data.lyrics.LyricLine
import app.daze.night.data.lyrics.LyricsSource
import app.daze.night.data.lyrics.LyricsTranslation
import app.daze.night.data.model.Song
import app.daze.night.ui.player.MusicVideoQualityUi
import app.daze.night.data.settings.AudioQuality
import app.daze.night.data.settings.LastPlayerScreen
import app.daze.night.data.settings.MixBlend
import app.daze.night.data.settings.MixTransitionView
import app.daze.night.data.settings.PlayerTheme
import app.daze.night.data.settings.SmartAnalysis
import app.daze.night.data.settings.TransitionWindow
import app.daze.night.ui.player.AudioOutputDevice
import app.daze.night.ui.player.AudioOutputKind
import app.daze.night.ui.player.CanvasVideoSpec
import app.daze.night.ui.player.LyricsRomanizationResult
import app.daze.night.ui.player.LyricsTranslationResult
import app.daze.night.ui.player.MAX_LYRICS_OFFSET_MS
import app.daze.night.ui.player.MIN_LYRICS_OFFSET_MS
import app.daze.night.ui.player.OutputFormatUi
import app.daze.night.ui.player.PartyUi
import app.daze.night.ui.player.PlayerHost
import app.daze.night.ui.player.PlayerSettingsSource
import app.daze.night.ui.player.SystemVolume
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * The desktop's answers to the shared player's [PlayerHost].
 *
 * The player itself is the phone's, line for line; this is only what sits
 * under it here — the desktop's settings, its FFmpeg Canvas decoder, its mixers
 * as outputs, its party, its translation client. The window keeps the few
 * pieces of live state it owns ([volumeLevel], [pipelineDialog]) up to date.
 */
internal object DesktopPlayerHost : PlayerHost {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val settings: DesktopPlayerSettings = DesktopPlayerSettings

    override fun cachedCanvas(song: Song): CanvasArtwork? = DesktopCanvasClient.cached(song)?.toShared()
        ?: DesktopYouTubeCanvasFallback.cached(song).takeIf {
            settings.youtubeVideoCanvasFallback.value && DesktopMusicVideoSelection.videoForAudio(song.videoId) == null
        }

    override suspend fun canvasFor(song: Song): CanvasArtwork? {
        val live = withContext(Dispatchers.IO) { DesktopCanvasClient.lookup(song) }?.toShared()
        if (live != null || !settings.youtubeVideoCanvasFallback.value ||
            DesktopMusicVideoSelection.videoForAudio(song.videoId) != null
        ) return live
        return DesktopYouTubeCanvasFallback.lookup(song)
    }

    override suspend fun refreshCanvas(song: Song): CanvasArtwork? {
        DesktopCanvasClient.invalidate(song)
        val live = withContext(Dispatchers.IO) { DesktopCanvasClient.lookup(song) }?.toShared()
        if (live != null || !settings.youtubeVideoCanvasFallback.value) return live
        return DesktopYouTubeCanvasFallback.lookup(song)
    }

    override val musicVideoOverride get() = DesktopMusicVideoSelection.current

    override suspend fun bestPartMs(song: Song): Long? =
        DesktopBestParts.startFor(song)
            .takeIf { it.source != app.daze.night.ui.replay.year.BestPartStart.Source.FALLBACK }
            ?.startMs

    @Composable
    override fun CanvasVideo(spec: CanvasVideoSpec, modifier: Modifier) = DesktopCanvasVideo(spec, modifier)

    override val musicVideoSupported: Boolean get() = true
    override val musicVideoAspect: StateFlow<Float> get() = DesktopMusicVideo.aspect
    override val musicVideoQuality: StateFlow<MusicVideoQualityUi> get() = DesktopMusicVideo.quality
    override fun setMusicVideoQuality(height: Int?) = DesktopMusicVideo.setQuality(height)

    @Composable
    override fun MusicVideo(videoId: String, fit: Boolean, onRenderedChanged: (Boolean) -> Unit, modifier: Modifier) =
        DesktopMusicVideo.Surface(videoId, fit, onRenderedChanged, modifier)

    val playbackState = MutableStateFlow(DesktopPlaybackState())

    // Local files carry their art on the row already; there is no remote store to ask.
    @Composable
    override fun rememberRemoteArtworkUrl(song: Song?): String? = song?.thumbnailUrl

    /** The player's volume, 0..1, as the window holds it. */
    val volumeLevel = MutableStateFlow(1f)

    /** Where a drag on the player's volume bar goes — set by the window. */
    @Volatile
    var onVolumeChange: (Float) -> Unit = { volumeLevel.value = it }

    override val volume: SystemVolume = object : SystemVolume {
        override val level: StateFlow<Float> = volumeLevel.asStateFlow()
        override fun set(level: Float) = onVolumeChange(level.coerceIn(0f, 1f))
        override fun refresh() = Unit
    }

    /** The last list handed to the drawer, for turning a row's id back into a mixer. */
    @Volatile
    private var listed: List<String> = emptyList()

    @Composable
    override fun rememberAudioOutputs(): List<AudioOutputDevice> {
        val selected by DesktopAudioDevices.selected.collectAsState()
        val preferUsbDac by DesktopPlayerSettings.preferUsbDac.collectAsState()
        val changes by DesktopAudioDevices.changes.collectAsState()
        val devices = remember(changes) { DesktopAudioDevices.available() }
        return remember(selected, devices, preferUsbDac) {
            val activeSelection = DesktopAudioDevices.playbackSelection(devices)
            val ids = listOf(DesktopAudioDevices.SYSTEM_DEFAULT) + devices.map { it.id }
            listed = ids
            ids.mapIndexed { index, id ->
                val name = if (id == DesktopAudioDevices.SYSTEM_DEFAULT) {
                    DesktopStrings["d_system_default", "System default"]
                } else {
                    devices.first { it.id == id }.name
                }
                AudioOutputDevice(
                    id = index,
                    name = name,
                    kind = kindOf(name),
                    isActive = id == activeSelection,
                )
            }
        }
    }

    @Composable
    override fun rememberOutputPicker(onOpen: () -> Unit): () -> Unit = onOpen

    override fun selectAudioOutput(id: Int?) {
        val device = id?.let { listed.getOrNull(it) } ?: DesktopAudioDevices.SYSTEM_DEFAULT
        DesktopAudioDevices.select(device)
    }

    /** The engine's output stage, kept current by the window. */
    val pipeline = MutableStateFlow(DesktopAudioPipeline())

    override val outputFormat: StateFlow<OutputFormatUi> = pipeline
        .map { it.toOutputFormat() }
        .stateIn(scope, SharingStarted.Eagerly, OutputFormatUi())

    override val party: StateFlow<PartyUi> = DesktopListenTogether.state
        .map {
            PartyUi(
                inParty = it.inParty,
                controlsLocked = it.controlsLocked,
                members = it.members,
                you = it.you,
                code = it.code,
            )
        }
        .stateIn(scope, SharingStarted.Eagerly, PartyUi())

    override suspend fun translateLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsTranslationResult =
        when (val result = LyricsTranslation.translate(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.Result.Translated -> LyricsTranslationResult.Translated(result.lines)
            is LyricsTranslation.Result.SameLanguage -> LyricsTranslationResult.SameLanguage(result.language)
            LyricsTranslation.Result.Unavailable -> LyricsTranslationResult.Unavailable
        }

    override suspend fun romanizeLyrics(
        trackId: String,
        lines: List<LyricLine>,
        targetLanguageTag: String,
    ): LyricsRomanizationResult =
        when (val result = LyricsTranslation.romanize(trackId, lines, targetLanguageTag)) {
            is LyricsTranslation.RomanizationResult.Romanized -> LyricsRomanizationResult.Romanized(result.lines)
            LyricsTranslation.RomanizationResult.AlreadyRomanized -> LyricsRomanizationResult.AlreadyRomanized
            LyricsTranslation.RomanizationResult.Unavailable -> LyricsRomanizationResult.Unavailable
        }

    /** The newest notice, for the window to show and clear. */
    val messages = MutableStateFlow<String?>(null)

    override fun showMessage(message: String) {
        messages.value = message
    }

    /** The desktop's signal-chain readout, supplied by the window that has the engine. */
    @Volatile
    var pipelineDialog: (@Composable (onDismiss: () -> Unit) -> Unit)? = null

    @Composable
    override fun AudioPipelineDialog(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit) {
        pipelineDialog?.invoke(onDismiss)
    }
}

/**
 * The shared player's settings, as flows the desktop window feeds from its own
 * state. What the desktop has no setting for keeps the phone's default.
 */
internal object DesktopPlayerSettings : PlayerSettingsSource {
    private val persistence by lazy { DesktopPersistence() }
    // Declared first: the stored toggles below register here as they are made.
    private val keys = java.util.IdentityHashMap<MutableStateFlow<Boolean>, String>()

    override val animatedCanvas = MutableStateFlow(true)
    override val audioQualityCellular = MutableStateFlow(AudioQuality.LOSSLESS)
    override val audioQualityWifi = MutableStateFlow(AudioQuality.LOSSLESS)
    override val canvasOverCellular = MutableStateFlow(true)
    override val fullBleedArtwork = MutableStateFlow(false)
    override val hideSongStatus = stored("player_hide_song_status", false)
    override val showQueueHistory = stored("player_show_queue_history", false)
    override val hideVolumeBar = MutableStateFlow(false)
    // A desktop window has no status bar to hide.
    override val hideStatusBar = MutableStateFlow(false)
    override val lastPlayerScreen = MutableStateFlow(
        runCatching { LastPlayerScreen.valueOf(persistence.string(KEY_LAST_SCREEN, "MAIN")) }
            .getOrDefault(LastPlayerScreen.MAIN),
    )
    override val showTotalDuration = stored("player_show_total_duration", false)
    override val hideLyricsPreview = stored("player_hide_lyrics_preview", false)
    override val playerTheme = MutableStateFlow(
        runCatching { PlayerTheme.valueOf(persistence.string(KEY_PLAYER_THEME, PlayerTheme.DEFAULT.name)) }
            .getOrDefault(PlayerTheme.DEFAULT),
    )
    override val youtubeVideoCanvasFallback get() = DesktopAppearanceSettings.youtubeVideoCanvasFallback

    fun setPlayerTheme(value: PlayerTheme) {
        persistence.saveString(KEY_PLAYER_THEME, value.name)
        playerTheme.value = value
    }

    /** The phone's player toggles, kept between launches; Settings writes them through [set]. */
    private fun stored(key: String, default: Boolean) = MutableStateFlow(persistence.boolean(key, default)).also { keys[it] = key }

    fun set(flag: MutableStateFlow<Boolean>, value: Boolean) {
        keys[flag]?.let { persistence.saveBoolean(it, value) }
        flag.value = value
    }
    override val streamCeilingOverride = MutableStateFlow<AudioQuality?>(null)
    override val disableSpotifyCanvas = stored("disable_spotify_canvas", false)
    override val canvasProviderOrder = MutableStateFlow(readCanvasProviderOrder())
    override val disabledCanvasProviders = MutableStateFlow(readDisabledCanvasProviders())
    val artistArtworkProviderOrder = MutableStateFlow(readArtistArtworkProviderOrder())
    val disabledArtistArtworkProviders = MutableStateFlow(readDisabledArtistArtworkProviders())
    val directSourceStream = stored("direct_source_stream", false)
    val dolbyAtmos = stored("dolby_atmos", true)
    val loudnessNormalization = stored("loudness_normalization", true)
    val youtubePremiumAudio = stored("youtube_premium_audio", false)
    val sleepTimerFadeOut = stored("sleep_timer_fade_out", true)
    val exportDownloads = stored("export_downloads", false)
    val syncDownloadedPlaylists = stored("sync_downloaded_playlists", true)
    val downloadLikedSongs = stored("download_liked_songs", false)
    val downloadHistorySongs = stored("download_history_songs", false)

    init {
        StreamResolver.premiumAudio = {
            DesktopPremiumAudioPolicy.shouldRequest(
                preferred = youtubePremiumAudio.value,
                signedIn = DesktopYouTubeAuth.isSignedIn,
            )
        }
    }

    fun setYoutubePremiumAudio(value: Boolean) {
        if (youtubePremiumAudio.value == value) return
        set(youtubePremiumAudio, value)
        StreamResolver.forgetResolved()
    }

    fun setDolbyAtmos(value: Boolean) {
        if (dolbyAtmos.value == value) return
        set(dolbyAtmos, value)
        DesktopAddonSource.clearCompletedTrackCalls()
    }

    override val disableBlendEffects = stored("player_disable_blend_effects", false)
    override val showBestPart = stored("player_show_best_part", true)
    override val showListenTogetherButton = stored("player_show_listen_together_button", true)
    override val showOutputCaption = false
    override val automixDetail = MutableStateFlow<String?>(null)
    override val smartMixView = MutableStateFlow<MixTransitionView?>(null)
    override val smartMixProgress = MutableStateFlow(0f)
    override val smartMixPreview = MutableStateFlow<MixTransitionView?>(null)
    // The desktop has no mix view to open; the phone uses this to pause its preview work.
    override fun setMixViewOpen(open: Boolean) = Unit
    override val lyricsBlur = MutableStateFlow(true)
    override val lyricsOffsetMs = MutableStateFlow(
        persistence.int(KEY_LYRICS_OFFSET, 0).coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS),
    )
    override val lyricsSourceOrder = MutableStateFlow<List<LyricsSource>>(LyricsSource.offered)

    // A desktop is never on a metered link as far as this app can tell.
    override val meteredConnection = MutableStateFlow<Boolean?>(false)
    override val preferUsbDac = stored("prefer_usb_dac", false)
    override val prioritizeSpotifyCanvas = stored("prioritize_spotify_canvas", true)
    override val reduceAnimation = MutableStateFlow(false)
    override val reduceDynamicBlur = MutableStateFlow(false)
    override val showNerdStats = MutableStateFlow(false)
    override val smartAnalysis = MutableStateFlow(SmartAnalysis())
    override val smartFadeEnabled = MutableStateFlow(false)
    override val smartMixInProgress = MutableStateFlow(false)
    override val smartMixBlend = MutableStateFlow<MixBlend?>(null)
    override val smartTransitionWindow = MutableStateFlow<TransitionWindow?>(null)
    override val spotifyCanvasAutoHide = stored("spotify_canvas_auto_hide", true)
    override val syncedLyrics = MutableStateFlow(true)
    override val translationLanguage = MutableStateFlow("")
    override val versionAlignmentInProgress = MutableStateFlow(false)

    override fun setLastPlayerScreen(value: LastPlayerScreen) {
        lastPlayerScreen.value = value
        persistence.saveString(KEY_LAST_SCREEN, value.name)
    }

    override fun setLyricsOffsetMs(value: Int) {
        val clamped = value.coerceIn(MIN_LYRICS_OFFSET_MS, MAX_LYRICS_OFFSET_MS)
        lyricsOffsetMs.value = clamped
        persistence.saveInt(KEY_LYRICS_OFFSET, clamped)
    }

    fun setCanvasProviderOrder(value: List<String>) {
        val normalized = app.daze.night.data.settings.ProviderOrderPolicy.normalize(
            savedOrder = value,
            availableIds = CanvasProviderPolicy.availableProviders,
            defaultOrder = CanvasProviderPolicy.spotifyPreferredDefault,
        )
        persistence.saveString(KEY_CANVAS_PROVIDER_ORDER, normalized.joinToString(","))
        canvasProviderOrder.value = normalized
        DesktopCanvasClient.clear()
    }

    fun setCanvasProviderEnabled(providerId: String, enabled: Boolean) {
        if (providerId !in CanvasProviderPolicy.availableProviders) return
        if (providerId == CanvasProviderPolicy.SPOTIFY) {
            set(disableSpotifyCanvas, !enabled)
        } else {
            disabledCanvasProviders.value = if (enabled) {
                disabledCanvasProviders.value - providerId
            } else {
                disabledCanvasProviders.value + providerId
            }
            persistence.saveString(
                KEY_DISABLED_CANVAS_PROVIDERS,
                disabledCanvasProviders.value.sorted().joinToString(","),
            )
        }
        DesktopCanvasClient.clear()
    }

    fun resetCanvasProviderSettings() {
        persistence.preferences.remove(KEY_CANVAS_PROVIDER_ORDER)
        persistence.preferences.remove(KEY_DISABLED_CANVAS_PROVIDERS)
        canvasProviderOrder.value = null
        disabledCanvasProviders.value = emptySet()
        set(disableSpotifyCanvas, false)
        DesktopCanvasClient.clear()
    }

    private fun readCanvasProviderOrder(): List<String>? =
        persistence.string(KEY_CANVAS_PROVIDER_ORDER, UNSET).takeUnless { it == UNSET }
            ?.split(',')
            ?.map(String::trim)
            ?.filter(String::isNotBlank)
            ?.let { saved ->
                app.daze.night.data.settings.ProviderOrderPolicy.normalize(
                    savedOrder = saved,
                    availableIds = CanvasProviderPolicy.availableProviders,
                    defaultOrder = CanvasProviderPolicy.spotifyPreferredDefault,
                )
            }

    private fun readDisabledCanvasProviders(): Set<String> =
        persistence.string(KEY_DISABLED_CANVAS_PROVIDERS, "")
            .split(',')
            .map(String::trim)
            .filter { it in CanvasProviderPolicy.availableProviders && it != CanvasProviderPolicy.SPOTIFY }
            .toSet()

    fun setArtistArtworkProviderOrder(value: List<String>) {
        val normalized = ArtistArtworkProviderPolicy.displayOrder(value)
        persistence.saveString(KEY_ARTIST_ART_PROVIDER_ORDER, normalized.joinToString(","))
        artistArtworkProviderOrder.value = normalized
    }

    fun setArtistArtworkProviderEnabled(providerId: String, enabled: Boolean) {
        if (providerId !in ArtistArtworkProviderPolicy.availableProviders) return
        disabledArtistArtworkProviders.value = if (enabled) {
            disabledArtistArtworkProviders.value - providerId
        } else {
            disabledArtistArtworkProviders.value + providerId
        }
        persistence.saveString(
            KEY_DISABLED_ARTIST_ART_PROVIDERS,
            disabledArtistArtworkProviders.value.sorted().joinToString(","),
        )
    }

    fun resetArtistArtworkProviderSettings() {
        persistence.preferences.remove(KEY_ARTIST_ART_PROVIDER_ORDER)
        persistence.preferences.remove(KEY_DISABLED_ARTIST_ART_PROVIDERS)
        artistArtworkProviderOrder.value = null
        disabledArtistArtworkProviders.value = emptySet()
    }

    private fun readArtistArtworkProviderOrder(): List<String>? =
        persistence.string(KEY_ARTIST_ART_PROVIDER_ORDER, UNSET).takeUnless { it == UNSET }
            ?.split(',')
            ?.map(String::trim)
            ?.filter(String::isNotBlank)
            ?.let(ArtistArtworkProviderPolicy::displayOrder)

    private fun readDisabledArtistArtworkProviders(): Set<String> =
        persistence.string(KEY_DISABLED_ARTIST_ART_PROVIDERS, "")
            .split(',')
            .map(String::trim)
            .filter { it in ArtistArtworkProviderPolicy.availableProviders }
            .toSet()

    private const val KEY_LAST_SCREEN = "last_player_screen"
    private const val KEY_PLAYER_THEME = "player_theme"
    private const val KEY_LYRICS_OFFSET = "lyrics_offset_ms"
    private const val KEY_CANVAS_PROVIDER_ORDER = "canvas_provider_order"
    private const val KEY_DISABLED_CANVAS_PROVIDERS = "disabled_canvas_providers"
    private const val KEY_ARTIST_ART_PROVIDER_ORDER = "artist_art_provider_order"
    private const val KEY_DISABLED_ARTIST_ART_PROVIDERS = "disabled_artist_art_providers"
    private const val UNSET = "\u0000unset"
}

/** Which glyph a mixer gets, from the only thing Java Sound says about it: its name. */
private fun kindOf(name: String): AudioOutputKind {
    val n = name.lowercase(Locale.ROOT)
    return when {
        "bluetooth" in n || "airpods" in n || "buds" in n -> AudioOutputKind.BLUETOOTH
        "usb" in n || "dac" in n -> AudioOutputKind.USB
        "hdmi" in n || "display" in n || "nvidia" in n -> AudioOutputKind.HDMI
        "headphone" in n || "headset" in n -> AudioOutputKind.WIRED
        else -> AudioOutputKind.OTHER
    }
}

private fun DesktopAudioPipeline.toOutputFormat(): OutputFormatUi {
    val depth = when {
        outputIsFloat == true -> "32-bit float"
        outputBytesPerSample != null -> "${outputBytesPerSample * 8}-bit PCM"
        else -> null
    }
    val rate = outputSampleRateHz?.takeIf { it > 0 }
        ?.let { "${"%.1f".format(Locale.ROOT, it / 1000f).removeSuffix(".0")} kHz" }
    return OutputFormatUi(
        summary = listOfNotNull(depth, rate).joinToString(" · "),
    )
}

/** The shared provider a desktop source name refers to, matched on its label. */
internal fun lyricsSourceNamed(name: String): LyricsSource? =
    LyricsSource.entries.firstOrNull { it.label.equals(name, ignoreCase = true) }
        ?: LyricsSource.entries.firstOrNull { it.name.equals(name.replace(' ', '_'), ignoreCase = true) }
