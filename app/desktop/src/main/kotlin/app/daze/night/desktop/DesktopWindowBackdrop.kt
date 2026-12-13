package app.daze.night.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The system material behind the window. */
internal enum class DesktopBackdrop(
    /** What [DesktopWindowsFrame.setBackdrop] takes: DWM's DWMSBT_* value, or 0 for none. */
    val nativeKind: Int,
    val label: String,
) {
    OFF(0, "Off"),
    MICA(2, "Mica"),
    ACRYLIC(3, "Acrylic"),
}

/**
 * Windows 11's Mica and Acrylic, macOS vibrancy, and an in-app blur equivalent on Linux.
 *
 * The window itself is created transparent whenever the material is possible at all — transparency
 * is fixed when the window is made — so switching between the three here is live, with no restart.
 * Compose decides whether the material also reaches the app background via [appBackground].
 */
internal object DesktopWindowBackdrop {

    internal const val KEY = "window_backdrop"

    /**
     * Whether this system has a native material or the in-app equivalent. Settings offers the
     * choices on Windows 11, macOS and Linux.
     */
    val available: Boolean =
        (DesktopPlatform.isWindows && DesktopPlatform.drawsOwnWindowFrame &&
            System.getProperty("os.name").orEmpty().contains("11")) ||
        DesktopPlatform.isMac || DesktopPlatform.isLinux

    /**
     * Whether the window is created transparent for them, decided once at start. Only with the
     * native frame library in this build: a transparent window with no material shows nothing.
     */
    val transparentWindow: Boolean by lazy {
        available && (DesktopPlatform.isMac || DesktopWindowsFrame.available)
    }

    /** Why a chosen native material is not showing: this copy was built without the window library. */
    val missingFromBuild: Boolean get() = available && !DesktopPlatform.isLinux && !transparentWindow

    private val _selected = MutableStateFlow(
        runCatching { DesktopBackdrop.valueOf(DesktopPersistence().string(KEY, DesktopBackdrop.MICA.name)) }
            .getOrDefault(DesktopBackdrop.MICA),
    )

    /** What Settings shows and writes. */
    val selected: StateFlow<DesktopBackdrop> = _selected

    private val _appBackground = MutableStateFlow(
        DesktopPersistence().boolean(KEY_APP_BACKGROUND, true),
    )

    /** Whether the selected material replaces the app's solid gray page background too. */
    val appBackground: StateFlow<Boolean> = _appBackground

    private val _active = MutableStateFlow(DesktopBackdrop.OFF)

    /**
     * The material actually behind the window right now. Off until the native frame is installed,
     * and off if a native system turned the request down. Linux uses an in-app Haze equivalent.
     */
    val active: StateFlow<DesktopBackdrop> = _active

    fun set(value: DesktopBackdrop) {
        DesktopPersistence().saveString(KEY, value.name)
        _selected.value = value
        apply()
    }

    fun setAppBackground(value: Boolean) {
        DesktopPersistence().saveBoolean(KEY_APP_BACKGROUND, value)
        _appBackground.value = value
    }

    /** Asks the native frame for the selected material; called once in place, and on every change. */
    fun apply() {
        if (!available) return
        val wanted = _selected.value
        val applied = when {
            DesktopPlatform.isWindows -> DesktopWindowsFrame.setBackdrop(wanted.nativeKind)
            DesktopPlatform.isMac -> DesktopMacFrame.setBackdrop(wanted.nativeKind)
            DesktopPlatform.isLinux -> true
            else -> false
        }
        _active.value = if (applied) wanted else DesktopBackdrop.OFF
        if (!applied && wanted != DesktopBackdrop.OFF) {
            DesktopTrackLog.log("window backdrop: system declined ${wanted.label}")
        }
    }

    internal const val KEY_APP_BACKGROUND = "window_backdrop_app_background"
}
