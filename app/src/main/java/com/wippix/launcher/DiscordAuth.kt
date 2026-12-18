package com.wippix.launcher

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

internal data class DiscordAuthState(
    val isSignedIn: Boolean = false,
    val isLoading: Boolean = false,
    val username: String = "",
    val displayName: String = "",
    val roleName: String = "Member",
    val roleColorArgb: Long = 0xFF5865F2,
    val statusMessage: String = "",
    val isError: Boolean = false
)

/**
 * Handles Discord OAuth2 (PKCE) sign-in and fetches the user's highest role
 * from the "Wippix Desktop" Discord server via your lightweight token-exchange worker.
 *
 * Fill in DISCORD_CLIENT_ID, WIPPIX_GUILD_ID, and TOKEN_EXCHANGE_URL using the
 * 30-second steps in Wippix_0_9_17_1_PatchGuide.md.
 */
internal object DiscordAuthManager {

    // TODO: Paste your Discord Application Client ID from https://discord.com/developers/applications
    private const val DISCORD_CLIENT_ID = "1582454959444590617"

    // TODO: Paste your "Wippix Desktop" Discord Server (Guild) ID
    private const val WIPPIX_GUILD_ID = "1577206296833298454"

    // TODO: Paste your free Cloudflare Worker URL (see Wippix_0_9_17_1_PatchGuide.md)
    private const val TOKEN_EXCHANGE_URL = "https://wippix-discord-auth.dnlchirosca25.workers.dev/exchange"

    private const val REDIRECT_URI = "wippix://discord-callback"
    private const val PREFS_NAME = "wippix_discord"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(DiscordAuthState())
    val state: StateFlow<DiscordAuthState> = _state.asStateFlow()

    fun loadCachedProfile(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val signedIn = prefs.getBoolean("signed_in", false)
        if (signedIn) {
            _state.value = DiscordAuthState(
                isSignedIn = true,
                username = prefs.getString("username", "") ?: "",
                displayName = prefs.getString("display_name", "Wippix Member") ?: "Wippix Member",
                roleName = prefs.getString("role_name", "Member") ?: "Member",
                roleColorArgb = prefs.getLong("role_color", 0xFF5865F2)
            )
        }
    }

    fun startSignIn(context: Context) {
        if (DISCORD_CLIENT_ID == "YOUR_DISCORD_CLIENT_ID" ||
            WIPPIX_GUILD_ID == "YOUR_WIPPIX_DESKTOP_SERVER_ID"
        ) {
            _state.value = _state.value.copy(
                isError = true,
                statusMessage = "Add your Discord Client ID & Wippix Desktop Server ID in DiscordAuth.kt first."
            )
            return
        }

        val verifier = generateCodeVerifier()
        val challenge = generateCodeChallenge(verifier)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString("pkce_verifier", verifier)
            .apply()

        val encodedRedirect = URLEncoder.encode(REDIRECT_URI, "UTF-8")
        val encodedScope = URLEncoder.encode("identify guilds.members.read", "UTF-8")
        val authUrl = "https://discord.com/oauth2/authorize" +
            "?client_id=$DISCORD_CLIENT_ID" +
            "&response_type=code" +
            "&redirect_uri=$encodedRedirect" +
            "&scope=$encodedScope" +
            "&code_challenge=$challenge" +
            "&code_challenge_method=S256"

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onSuccess {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isError = false,
                    statusMessage = "Complete sign-in in your browser to return to Wippix."
                )
            }
            .onFailure { error ->
                _state.value = _state.value.copy(
                    isLoading = false,
                    isError = true,
                    statusMessage = "Unable to open Discord sign-in: " + (error.message ?: "no browser available")
                )
            }
    }

    /**
     * Call this from MainActivity.onCreate(intent) and MainActivity.onNewIntent(intent).
     */
    fun handleCallbackIntent(context: Context, intent: Intent?): Boolean {
        val data = intent?.data ?: return false
        if (data.scheme != "wippix" || data.host != "discord-callback") return false

        val error = data.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            _state.value = _state.value.copy(
                isLoading = false,
                isError = true,
                statusMessage = "Discord sign-in cancelled ($error)."
            )
            return true
        }

        val code = data.getQueryParameter("code")
        if (code.isNullOrBlank()) {
            _state.value = _state.value.copy(
                isLoading = false,
                isError = true,
                statusMessage = "Discord returned without an authorization code. Try connecting again."
            )
            return true
        }
        exchangeCodeForRole(context.applicationContext, code)
        return true
    }

    fun refreshRole(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val accessToken = prefs.getString("access_token", null)
        if (accessToken.isNullOrBlank()) {
            startSignIn(context)
            return
        }
        scope.launch {
            _state.value = _state.value.copy(isLoading = true, isError = false, statusMessage = "")
            try {
                val payload = JSONObject().apply {
                    put("access_token", accessToken)
                    put("guild_id", WIPPIX_GUILD_ID)
                }
                val response = postJson(TOKEN_EXCHANGE_URL, payload)
                applyProfileResponse(context.applicationContext, response, accessToken)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isError = true,
                    statusMessage = "Could not refresh role: ${e.message ?: "network error"}"
                )
            }
        }
    }

    fun signOut(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
        _state.value = DiscordAuthState()
    }

    private fun exchangeCodeForRole(context: Context, code: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val verifier = prefs.getString("pkce_verifier", "").orEmpty()
        if (verifier.isBlank()) {
            _state.value = _state.value.copy(
                isLoading = false,
                isError = true,
                statusMessage = "The sign-in session expired. Please connect Discord again."
            )
            return
        }
        prefs.edit().remove("pkce_verifier").apply()

        scope.launch {
            _state.value = _state.value.copy(isLoading = true, isError = false, statusMessage = "")
            try {
                val payload = JSONObject().apply {
                    put("code", code)
                    put("code_verifier", verifier)
                    put("redirect_uri", REDIRECT_URI)
                    put("guild_id", WIPPIX_GUILD_ID)
                }
                val response = postJson(TOKEN_EXCHANGE_URL, payload)
                val token = response.optString("access_token", "")
                applyProfileResponse(context, response, token)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    isError = true,
                    statusMessage = "Discord sign-in failed: ${e.message ?: "check Worker URL"}"
                )
            }
        }
    }

    private fun applyProfileResponse(context: Context, json: JSONObject, accessToken: String) {
        val username = json.optString("username", "wippix_user")
        val displayName = json.optString("display_name", username).ifBlank { username }
        val roleName = json.optString("role_name", "Not in Wippix Desktop")
        val roleColorInt = json.optInt("role_color", 0x5865F2)
        val roleColorArgb = 0xFF000000L or (roleColorInt.toLong() and 0x00FFFFFFL)

        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("signed_in", true)
            .putString("username", username)
            .putString("display_name", displayName)
            .putString("role_name", roleName)
            .putLong("role_color", roleColorArgb)
            .apply {
                if (accessToken.isNotBlank()) putString("access_token", accessToken)
            }
            .apply()

        _state.value = DiscordAuthState(
            isSignedIn = true,
            isLoading = false,
            username = username,
            displayName = displayName,
            roleName = roleName,
            roleColorArgb = roleColorArgb,
            statusMessage = "Connected to Wippix Desktop!",
            isError = false
        )
    }

    private fun postJson(urlString: String, body: JSONObject): JSONObject {
        val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 15_000
            doOutput = true
            useCaches = false
            instanceFollowRedirects = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Wippix-Launcher/0.9")
        }
        try {
            conn.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val responseText = stream?.use { input ->
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { it.readText() }
            }.orEmpty()
            if (status !in 200..299) {
                val serverMessage = runCatching {
                    val errorJson = JSONObject(responseText)
                    errorJson.optString("error_description")
                        .ifBlank { errorJson.optString("error") }
                        .ifBlank { errorJson.optString("message") }
                }.getOrDefault("")
                val detail = serverMessage.ifBlank { responseText.take(240).ifBlank { "empty response" } }
                throw IllegalStateException("Discord service returned HTTP " + status + ": " + detail)
            }
            if (responseText.isBlank()) throw IllegalStateException("Discord service returned an empty response.")
            return JSONObject(responseText)
        } finally {
            conn.disconnect()
        }
    }
    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
