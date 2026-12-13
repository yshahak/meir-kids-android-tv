package com.meirkids.tv

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Subscriber session. Only the site's UserSettings cookie is kept (private app prefs);
 * the username and password are used once for the login request and never stored or logged.
 */
object AuthManager {
    private const val TAG = "MeirKidsTV"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("auth", Context.MODE_PRIVATE)

    fun cookie(ctx: Context): String? = prefs(ctx).getString("cookie", null)
    fun isLoggedIn(ctx: Context) = cookie(ctx) != null
    fun logout(ctx: Context) { prefs(ctx).edit().remove("cookie").apply() }

    sealed class Result {
        object Ok : Result()
        class Failed(val message: String) : Result()
    }

    /** Blocking network call; run off the main thread. */
    fun login(ctx: Context, user: String, pass: String): Result {
        if (user.isBlank() || pass.isBlank()) return Result.Failed("נא למלא שם משתמש וסיסמה")
        return try {
            val c = URL("https://join.meirkids.co.il/server/login.php").openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 20000
            c.requestMethod = "POST"; c.doOutput = true; c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", StreamResolver.UA)
            c.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            val body = JSONObject().put("username", user.trim()).put("password", pass).toString()
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val cookie = c.headerFields.entries.filter { it.key != null && it.key.equals("Set-Cookie", true) }
                .flatMap { it.value }.firstOrNull { it.startsWith("UserSettings=") }?.substringBefore(';')
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            c.disconnect()
            val success = try { JSONObject(text).optString("success").equals("true", true) } catch (e: Exception) { false }
            Log.i(TAG, "login http=" + code + " success=" + success + " cookie=" + (cookie != null))
            if (success && cookie != null) {
                prefs(ctx).edit().putString("cookie", cookie).apply(); Result.Ok
            } else Result.Failed("שם המשתמש או הסיסמה שגויים")
        } catch (e: Exception) {
            Log.e(TAG, "login failed: " + e.javaClass.simpleName)
            Result.Failed("אין חיבור לאינטרנט, נסו שוב")
        }
    }
}
