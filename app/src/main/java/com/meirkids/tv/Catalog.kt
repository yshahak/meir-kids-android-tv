package com.meirkids.tv

import android.content.Context
import android.util.Log
import java.io.BufferedReader
import java.io.File

class Episode(val idx: Long, val num: Int, val title: String, val season: Int, val seasonIndex: Int, val posInSeason: Int, val series: Series, val views: Long = 0L) {
    val thumb get() = "https://meirkids.co.il/uploadimages/${series.id}/vod_kids_${idx}_nvb.jpg"
    val badge get() = if (season > 0) "עונה $season · פרק $num" else "פרק $num"
}
class Season(val num: Int, val eps: MutableList<Episode> = mutableListOf()) {
    val label get() = if (num == 0) "ללא עונה" else "עונה $num"
}
class Series(val id: Int, val slug: String, val title: String, val poster: String, val count: Int, val tags: Set<String>, val views: Long = 0L) {
    val seasons = mutableListOf<Season>()
}

/** Short Hebrew view count for TV: null when unknown/zero, "840 צפיות", "1.2K צפיות", "12K צפיות", "1.4M צפיות". */
fun formatViews(views: Long): String? {
    if (views <= 0L) return null
    fun short(v: Long, unit: Long, suffix: String): String {
        val tenths = v * 10 / unit // truncate, never round up into the next unit
        return if (tenths >= 100) "${tenths / 10}$suffix" else if (tenths % 10 == 0L) "${tenths / 10}$suffix" else "${tenths / 10}.${tenths % 10}$suffix"
    }
    val s = when {
        views < 1_000L -> views.toString()
        views < 1_000_000L -> short(views, 1_000L, "K")
        else -> short(views, 1_000_000L, "M")
    }
    return "$s צפיות"
}

class CatalogData(val series: List<Series>, val topCount: Int) {
    val byId = series.associateBy { it.id }
    val byIdx = HashMap<Long, Episode>(4096).apply { series.forEach { s -> s.seasons.forEach { se -> se.eps.forEach { put(it.idx, it) } } } }
    val episodeCount get() = byIdx.size
    fun valid() = series.size >= CatalogConfig.MIN_SERIES && episodeCount >= CatalogConfig.MIN_EPISODES
}

object Catalog {
    private const val TAG = "MeirKidsTV"
    const val FILE = "catalog.tsv"
    @Volatile private var data: CatalogData? = null

    val isLoaded get() = data != null
    val series: List<Series> get() = data!!.series
    val topCount get() = data!!.topCount
    fun tagged(tag: String) = series.filter { tag in it.tags }

    /** Cached remote catalog (filesDir) when present and valid, otherwise the bundled asset. */
    @Synchronized fun load(ctx: Context) {
        if (data != null) return
        val cached = cacheFile(ctx)
        val prefs = ctx.getSharedPreferences("catalog", Context.MODE_PRIVATE)
        if (cached.exists() && prefs.getInt("appVersion", -1) != BuildConfig.VERSION_CODE) {
            cached.delete(); prefs.edit().remove("etag").apply() // new app ships a fresher bundled catalog
        }
        prefs.edit().putInt("appVersion", BuildConfig.VERSION_CODE).apply()
        if (cached.exists()) {
            try {
                val d = cached.bufferedReader(Charsets.UTF_8).use { parse(it) }
                if (d.valid()) { data = d; Log.i(TAG, "catalog from cache"); return }
            } catch (e: Exception) { Log.w(TAG, "bad cached catalog", e) }
            cached.delete()
        }
        data = ctx.assets.open(FILE).bufferedReader(Charsets.UTF_8).use { parse(it) }
    }

    fun replace(d: CatalogData) { data = d }
    fun cacheFile(ctx: Context) = File(ctx.filesDir, FILE)

    fun parse(reader: BufferedReader): CatalogData {
        val out = ArrayList<Series>(80)
        var top = 10
        var s: Series? = null
        var season: Season? = null
        reader.forEachLine { line ->
            if (line.length < 2) return@forEachLine
            val f = line.split('\t')
            when (f[0]) {
                "T" -> top = f[1].toInt()
                "S" -> {
                    val tags = if (f.size > 6 && f[6].isNotBlank()) f[6].split(',').toSet() else emptySet()
                    s = Series(f[1].toInt(), f[2], f[3], f[4], f[5].toInt(), tags, f.getOrNull(7)?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L).also { out.add(it) }
                    season = null
                }
                "N" -> season = Season(f[1].toInt()).also { s!!.seasons.add(it) }
                "E" -> {
                    val se = season!!; val sr = s!!
                    se.eps.add(Episode(f[1].toLong(), f[2].toInt(), f[3], se.num, sr.seasons.size - 1, se.eps.size, sr, f.getOrNull(4)?.trim()?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L))
                }
            }
        }
        return CatalogData(out, top)
    }

    fun series(id: Int) = data?.byId?.get(id)
    fun episode(idx: Long) = data?.byIdx?.get(idx)
    fun next(ep: Episode): Episode? = ep.series.seasons[ep.seasonIndex].eps.getOrNull(ep.posInSeason + 1)
}
