package app.daze.night.desktop

import app.daze.night.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Google sign-in for Drive backup, the way an installed app does it: the browser signs in and hands
 * a code back to a one-off loopback port, and PKCE ties that code to this run. What the phone gets
 * from Play services. Only the appdata scope: daze sees its own hidden folder and nothing else.
 */
internal object DesktopGoogleAuth {
    private const val SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    private const val AUTH = "https://accounts.google.com/o/oauth2/v2/auth"
    private const val TOKEN = "https://oauth2.googleapis.com/token"
    private const val REVOKE = "https://oauth2.googleapis.com/revoke"
    private const val WAIT_MS = 5 * 60_000

    private val json = Json { ignoreUnknownKeys = true }
    private val random = SecureRandom()

    // A "Desktop app" OAuth client: its secret ships in every copy by design, so it is not one.
    private val clientId: String? get() = setting("daze.google.clientId", "DAZE_GOOGLE_CLIENT_ID")
    private val clientSecret: String? get() = setting("daze.google.clientSecret", "DAZE_GOOGLE_CLIENT_SECRET")

    /** False in a build made without the OAuth client, which then shows backup as unavailable. */
    val available: Boolean get() = clientId != null

    /** Google said the sign-in no longer holds: revoked, expired or the password changed. */
    class Revoked : IOException("Google Drive access was removed")

    data class Grant(val refreshToken: String, val accessToken: String, val expiresAt: Long)

    private var cached: Pair<String, Grant>? = null

    /** Opens the browser to sign in, waits for it to come back, and returns the grant. */
    suspend fun signIn(): Grant = withContext(Dispatchers.IO) {
        val id = clientId ?: error("This build of daze has no Google sign-in")
        ServerSocket(0, 4, InetAddress.getLoopbackAddress()).use { server ->
            server.soTimeout = WAIT_MS
            val redirect = "http://127.0.0.1:${server.localPort}"
            val verifier = token(48)
            val state = token(16)
            val challenge = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
            val url = AUTH.toHttpUrl().newBuilder()
                .addQueryParameter("client_id", id)
                .addQueryParameter("redirect_uri", redirect)
                .addQueryParameter("response_type", "code")
                .addQueryParameter("scope", SCOPE)
                .addQueryParameter("code_challenge", challenge)
                .addQueryParameter("code_challenge_method", "S256")
                .addQueryParameter("state", state)
                .addQueryParameter("access_type", "offline")
                .addQueryParameter("prompt", "consent")
                .build()
            DesktopExternalLinks.open(url.toString())
            val code = runInterruptible { awaitCode(server, state) }
            val body = post(
                FormBody.Builder()
                    .add("code", code)
                    .add("client_id", id)
                    .apply { clientSecret?.let { add("client_secret", it) } }
                    .add("redirect_uri", redirect)
                    .add("grant_type", "authorization_code")
                    .add("code_verifier", verifier)
                    .build(),
            )
            val refresh = body.string("refresh_token") ?: error("Google didn't return a lasting sign-in")
            grant(refresh, body).also { cached = refresh to it }
        }
    }

    /** A live access token for [refreshToken], minted again a minute before the last one expires. */
    suspend fun accessToken(refreshToken: String): String = withContext(Dispatchers.IO) {
        cached?.takeIf { it.first == refreshToken && it.second.expiresAt - 60_000 > System.currentTimeMillis() }
            ?.let { return@withContext it.second.accessToken }
        val id = clientId ?: error("This build of daze has no Google sign-in")
        val body = post(
            FormBody.Builder()
                .add("client_id", id)
                .apply { clientSecret?.let { add("client_secret", it) } }
                .add("refresh_token", refreshToken)
                .add("grant_type", "refresh_token")
                .build(),
        )
        grant(refreshToken, body).also { cached = refreshToken to it }.accessToken
    }

    fun forget() {
        cached = null
    }

    suspend fun revoke(refreshToken: String) = withContext(Dispatchers.IO) {
        cached = null
        runCatching {
            val request = Request.Builder().url(REVOKE).post(FormBody.Builder().add("token", refreshToken).build()).build()
            Http.client.newCall(request).execute().close()
        }
        Unit
    }

    /** The first request to the port that carries this sign-in's answer; anything else is turned away. */
    private fun awaitCode(server: ServerSocket, state: String): String {
        while (true) {
            server.accept().use { socket ->
                val line = socket.getInputStream().bufferedReader().readLine().orEmpty()
                val query = line.split(' ').getOrNull(1)?.substringAfter('?', "").orEmpty()
                val params = query.split('&').filter { '=' in it }.associate {
                    it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), Charsets.UTF_8)
                }
                val answered = params["state"] == state && ("code" in params || "error" in params)
                val page = if (answered && "code" in params) {
                    "You're signed in. You can close this tab and go back to daze."
                } else if (answered) {
                    "Sign-in was cancelled. You can close this tab."
                } else {
                    ""
                }
                val status = if (answered) "200 OK" else "404 Not Found"
                val html = "<!doctype html><meta charset=utf-8><title>daze</title>" +
                    "<body style=\"font:16px system-ui;background:#000;color:#fff;display:grid;place-items:center;height:90vh\">$page"
                val bytes = html.toByteArray()
                socket.getOutputStream().write(
                    ("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\n" +
                        "Connection: close\r\n\r\n").toByteArray() + bytes,
                )
                if (answered) {
                    params["code"]?.let { return it }
                    error(if (params["error"] == "access_denied") "Google Drive access wasn't granted" else "Google sign-in failed: ${params["error"]}")
                }
            }
        }
    }

    private fun post(form: FormBody): JsonObject {
        val request = Request.Builder().url(TOKEN).post(form).build()
        Http.client.newCall(request).execute().use { response ->
            val body = runCatching { json.parseToJsonElement(response.body.string()).jsonObject }.getOrNull()
            if (response.isSuccessful && body != null) return body
            if (body?.string("error") == "invalid_grant") throw Revoked()
            throw IOException(body?.string("error_description") ?: "Google sign-in failed (HTTP ${response.code})")
        }
    }

    private fun grant(refresh: String, body: JsonObject) = Grant(
        refreshToken = refresh,
        accessToken = body.string("access_token") ?: error("Google didn't return an access token"),
        expiresAt = System.currentTimeMillis() + (body["expires_in"]?.jsonPrimitive?.longOrNull ?: 3600L) * 1000,
    )

    private fun JsonObject.string(key: String) = get(key)?.jsonPrimitive?.contentOrNull

    private fun token(bytes: Int): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(bytes).also(random::nextBytes))

    private fun setting(property: String, env: String): String? =
        System.getProperty(property)?.takeIf(String::isNotBlank) ?: System.getenv(env)?.takeIf(String::isNotBlank)
}
