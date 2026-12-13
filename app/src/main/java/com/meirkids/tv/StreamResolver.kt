package com.meirkids.tv

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object StreamResolver {
    private const val TAG = "MeirKidsTV"
    const val UA = "Mozilla/5.0 (Linux; Android 14; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

    private fun http(url: String, post: String? = null, referer: Boolean = false, cookie: String? = null): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 25000
        c.setRequestProperty("User-Agent", UA)
        if (referer) { c.setRequestProperty("Referer", "https://meirkids.co.il/"); c.setRequestProperty("Origin", "https://meirkids.co.il") }
        if (cookie != null) c.setRequestProperty("Cookie", cookie)
        if (post != null) {
            c.requestMethod = "POST"; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            c.setRequestProperty("X-Requested-With", "XMLHttpRequest")
            c.outputStream.use { it.write(post.toByteArray()) }
        }
        val code = c.responseCode
        val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
        c.disconnect()
        if (code !in 200..299) throw RuntimeException("HTTP $code (${URL(url).host})")
        return body
    }

    fun resolve(ctx: Context, idx: Long): String {
        val cookie = AuthManager.cookie(ctx)
        val raw = (try { http("https://meirkids.co.il/asp/getVimeoId.asp", "idxNumber=$idx", cookie = cookie) }
            catch (e: Exception) {
                Log.w(TAG, "getVimeoId with cookie failed: ${e.message}; retrying without cookie")
                try { http("https://meirkids.co.il/asp/getVimeoId.asp", "idxNumber=$idx") } catch (e2: Exception) { Log.w(TAG, "getVimeoId failed: ${e2.message}"); "" }
            }).replace("\uFEFF", "").trim()
        Log.i(TAG, "getVimeoId($idx) -> '${raw.take(60)}'")
        val vimeoId = Regex("^\\d+").find(raw)?.value?.toLongOrNull() ?: 0L
        if (vimeoId > 10) {
            try { return vimeo(vimeoId) } catch (e: Exception) { Log.w(TAG, "vimeo $vimeoId failed (${e.message}), trying page") }
        }
        // Non-Vimeo episodes: the episode page (with subscriber cookie) carries a signed media102 MP4.
        val page = http("https://meirkids.co.il/x/x/$idx/v", cookie = cookie)
        pageMp4(page)?.let { Log.i(TAG, "page mp4 for $idx"); return it }
        throw RuntimeException(if (cookie == null) "צריך להתחבר כדי לצפות בפרק הזה" else "לא נמצא וידאו לפרק הזה (אולי צריך להתחבר מחדש)")
    }

    private fun unescape(s: String) = s.replace("\\u0026", "&").replace("&amp;", "&").replace("\\/", "/")

    private fun pageMp4(page: String): String? {
        Regex("media102WorkerPilotUrl\\s*=\\s*\"([^\"]+)\"").find(page)?.groupValues?.get(1)?.let { return unescape(it) }
        Regex("<source src=\"(https://media102\\.meirkids\\.co\\.il/[^\"]+)\"").find(page)?.groupValues?.get(1)?.let { return unescape(it) }
        return null
    }

    private fun vimeo(id: Long): String {
        val cfg = JSONObject(http("https://player.vimeo.com/video/$id/config", referer = true))
        val files = cfg.getJSONObject("request").getJSONObject("files")
        files.optJSONObject("hls")?.let { hls ->
            val cdns = hls.optJSONObject("cdns")
            if (cdns != null && cdns.length() > 0) {
                val cdn = cdns.optJSONObject(hls.optString("default_cdn")) ?: cdns.getJSONObject(cdns.keys().next())
                return cdn.getString("url")
            }
        }
        val prog = files.optJSONArray("progressive")
        if (prog != null && prog.length() > 0) {
            var best = prog.getJSONObject(0)
            for (i in 0 until prog.length()) { val p = prog.getJSONObject(i); if (p.optInt("height") in (best.optInt("height") + 1)..1080) best = p }
            return best.getString("url")
        }
        throw RuntimeException("no stream in vimeo config")
    }
}
