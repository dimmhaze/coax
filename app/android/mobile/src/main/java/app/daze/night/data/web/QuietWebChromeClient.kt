package app.daze.night.data.web

import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient

internal open class QuietWebChromeClient : WebChromeClient() {
    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean = true
}
