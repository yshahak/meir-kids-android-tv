package com.meirkids.tv

import android.content.Context
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Background catalog refresh: ETag-aware, at most every 6 hours, validated, atomic swap. */
object CatalogUpdater {
    private const val TAG = "MeirKidsTV"

    /** Blocking; call from Dispatchers.IO. Returns true when a new catalog was installed. */
    fun update(ctx: Context, force: Boolean = false): Boolean {
        val url = CatalogConfig.CATALOG_URL
        if (url.isBlank() || url.contains("/OWNER/")) { Log.i(TAG, "catalog updater: no CATALOG_URL configured"); return false }
        val prefs = ctx.getSharedPreferences("catalog", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong("lastCheck", 0) < CatalogConfig.CHECK_INTERVAL_MS) return false
        prefs.edit().putLong("lastCheck", now).apply()
        return try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15000; c.readTimeout = 30000
            c.setRequestProperty("User-Agent", StreamResolver.UA)
            if (Catalog.cacheFile(ctx).exists()) prefs.getString("etag", null)?.let { c.setRequestProperty("If-None-Match", it) }
            val code = c.responseCode
            if (code == HttpURLConnection.HTTP_NOT_MODIFIED) { c.disconnect(); Log.i(TAG, "catalog not modified"); return false }
            if (code != 200) { c.disconnect(); Log.w(TAG, "catalog fetch http=" + code); return false }
            val tmp = File(ctx.filesDir, Catalog.FILE + ".tmp")
            c.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            val etag = c.getHeaderField("ETag")
            c.disconnect()
            val data = tmp.bufferedReader(Charsets.UTF_8).use { Catalog.parse(it) }
            if (!data.valid()) { tmp.delete(); Log.w(TAG, "downloaded catalog failed validation"); return false }
            val current = Catalog.isLoaded && Catalog.series.size == data.series.size &&
                Catalog.series.sumOf { it.count } == data.series.sumOf { it.count } && Catalog.series.map { it.id } == data.series.map { it.id }
            val dest = Catalog.cacheFile(ctx)
            if (!tmp.renameTo(dest)) { tmp.delete(); return false }
            prefs.edit().putString("etag", etag).apply()
            if (current) { Log.i(TAG, "catalog unchanged"); return false }
            Catalog.replace(data)
            Log.i(TAG, "catalog updated: " + data.series.size + " series / " + data.episodeCount + " episodes")
            true
        } catch (e: Exception) { Log.w(TAG, "catalog update failed: " + e.javaClass.simpleName); false }
    }
}
