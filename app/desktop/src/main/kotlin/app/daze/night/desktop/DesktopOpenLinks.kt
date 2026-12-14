package app.daze.night.desktop

import com.sun.jna.platform.win32.Advapi32Util as Registry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.awt.Desktop
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.nio.file.Path
import kotlin.concurrent.thread

/**
 * `daze://` links — what a coax.site page hands to the app — and the one running copy that opens them.
 *
 * The first copy listens on a loopback port and writes it down; a later launch (the browser starting
 * daze for a link) finds that port, passes its link on, and quits, so the link opens in the window
 * already there.
 */
internal object DesktopOpenLinks {
    private val _pending = MutableStateFlow<DesktopDazeLinks.Target?>(null)

    /** The link waiting to be opened, until the app takes it with [consume]. */
    val pending: StateFlow<DesktopDazeLinks.Target?> = _pending

    fun consume() {
        _pending.value = null
    }

    private val portFile: Path by lazy {
        val state = System.getenv("XDG_STATE_HOME")?.takeIf { it.isNotBlank() }
            ?: "${System.getProperty("user.home")}/.local/state"
        Path.of(state, "daze", "instance.port")
    }

    /**
     * Called first thing in main. Returns false when another copy is running and took [args]'s link,
     * in which case this one should exit.
     */
    fun claim(args: Array<String>): Boolean {
        val link = args.firstOrNull { it.startsWith("${DesktopDazeLinks.SCHEME}:") || it.startsWith(DesktopDazeLinks.ORIGIN) }
        if (forward(link ?: SHOW)) return false
        listen()
        link?.let(::deliver)
        registerScheme()
        // macOS hands links to the running app through AppKit rather than a new launch.
        runCatching {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_OPEN_URI)) {
                Desktop.getDesktop().setOpenURIHandler { deliver(it.uri.toString()) }
            }
        }
        return true
    }

    fun deliver(raw: String) {
        if (raw != SHOW) {
            val target = DesktopDazeLinks.parse(raw)
            if (target == null) {
                DesktopTrackLog.log("links: ignored '$raw'")
            } else {
                DesktopTrackLog.log("links: opening ${target.kind} ${target.id}")
                _pending.value = target
            }
        }
        DesktopWindowVisibility.show()
    }

    private fun forward(message: String): Boolean {
        val port = runCatching { Files.readString(portFile).trim().toInt() }.getOrNull() ?: return false
        return runCatching {
            Socket(InetAddress.getLoopbackAddress(), port).use { socket ->
                socket.soTimeout = 2_000
                socket.getOutputStream().write((message + "\n").toByteArray())
                socket.getOutputStream().flush()
                // The running copy answers, so a port some other program now holds is not mistaken for it.
                socket.getInputStream().bufferedReader().readLine() == ACK
            }
        }.getOrDefault(false)
    }

    private fun listen() {
        val server = runCatching { ServerSocket(0, 8, InetAddress.getLoopbackAddress()) }.getOrNull() ?: return
        runCatching {
            Files.createDirectories(portFile.parent)
            Files.writeString(portFile, server.localPort.toString())
        }
        thread(isDaemon = true, name = "daze-links") {
            while (true) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                runCatching {
                    socket.use {
                        it.soTimeout = 2_000
                        // One line, and only ever a link this object would accept anyway.
                        val line = it.getInputStream().bufferedReader().readLine()?.take(512).orEmpty()
                        it.getOutputStream().write((ACK + "\n").toByteArray())
                        deliver(line)
                    }
                }
            }
        }
    }

    /**
     * Windows: points `daze://` at this executable, per user, so no installer step or admin rights
     * are needed. Only from the installed app — a development run is the JVM, not daze.
     */
    private fun registerScheme() {
        if (!DesktopPlatform.isWindows) return
        val exe = ProcessHandle.current().info().command().orElse(null) ?: return
        if (!exe.endsWith("Daze.exe", ignoreCase = true)) return
        // Through the registry API rather than reg.exe: the command value holds quotes, which do not
        // survive being passed through a command line.
        thread(isDaemon = true, name = "daze-scheme") {
            runCatching {
                val root = com.sun.jna.platform.win32.WinReg.HKEY_CURRENT_USER
                val key = "Software\\Classes\\${DesktopDazeLinks.SCHEME}"
                Registry.registryCreateKey(root, "$key\\shell\\open\\command")
                Registry.registryCreateKey(root, "$key\\DefaultIcon")
                Registry.registrySetStringValue(root, key, "", "URL:daze")
                Registry.registrySetStringValue(root, key, "URL Protocol", "")
                Registry.registrySetStringValue(root, "$key\\DefaultIcon", "", "\"$exe\",0")
                Registry.registrySetStringValue(root, "$key\\shell\\open\\command", "", "\"$exe\" \"%1\"")
            }.onFailure { DesktopTrackLog.log("links: could not register daze:// (${it.message})") }
        }
    }

    private const val SHOW = "show"
    private const val ACK = "daze"
}
