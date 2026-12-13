package app.daze.night.desktop

/** Never ask YouTube for Premium-only audio unless this preference and a live account are present. */
internal object DesktopPremiumAudioPolicy {
    fun shouldRequest(preferred: Boolean, signedIn: Boolean): Boolean = preferred && signedIn
}
