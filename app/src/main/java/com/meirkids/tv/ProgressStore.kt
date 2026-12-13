package com.meirkids.tv

import android.content.Context
import org.json.JSONObject

class Progress(val idx: Long, val positionMs: Long, val durationMs: Long, val seriesId: Int, val updatedAt: Long) {
    val fraction get() = if (durationMs > 0) (positionMs.toDouble() / durationMs).coerceIn(0.0, 1.0) else 0.0
    val watched get() = durationMs > 0 && fraction >= 0.9
}

object ProgressStore {
    private const val PREFS = "progress"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var cache: JSONObject? = null

    private fun map(ctx: Context): JSONObject {
        cache?.let { return it }
        val m = try { JSONObject(prefs(ctx).getString("map", "{}") ?: "{}") } catch (e: Exception) { JSONObject() }
        cache = m; return m
    }

    fun get(ctx: Context, idx: Long): Progress? {
        val o = map(ctx).optJSONObject(idx.toString()) ?: return null
        return Progress(idx, o.optLong("positionMs"), o.optLong("durationMs"), o.optInt("seriesId"), o.optLong("updatedAt"))
    }

    fun save(ctx: Context, ep: Episode, positionMs: Long, durationMs: Long) {
        if (durationMs <= 0 && positionMs <= 0) return
        val m = map(ctx)
        m.put(ep.idx.toString(), JSONObject()
            .put("positionMs", positionMs).put("durationMs", durationMs)
            .put("seriesSlug", ep.series.slug).put("seriesId", ep.series.id).put("seriesTitle", ep.series.title)
            .put("season", ep.season).put("episodeNum", ep.num).put("episodeTitle", ep.title)
            .put("updatedAt", System.currentTimeMillis()))
        if (m.length() > 400) {
            val oldest = m.keys().asSequence().minByOrNull { m.optJSONObject(it)?.optLong("updatedAt") ?: 0L }
            if (oldest != null) m.remove(oldest)
        }
        prefs(ctx).edit().putString("map", m.toString()).apply()
    }

    /** One card per series: the in-progress episode, or the next one after a finished episode. */
    fun continueWatching(ctx: Context): List<Pair<Episode, Progress?>> {
        val m = map(ctx)
        val all = m.keys().asSequence().mapNotNull { get(ctx, it.toLongOrNull() ?: return@mapNotNull null) }
            .sortedByDescending { it.updatedAt }.toList()
        val seen = HashSet<Int>()
        val out = ArrayList<Pair<Episode, Progress?>>()
        for (p in all) {
            val ep = Catalog.episode(p.idx) ?: continue
            if (!seen.add(ep.series.id)) continue
            if (p.watched) {
                val n = Catalog.next(ep) ?: continue
                val np = get(ctx, n.idx)
                out.add(n to if (np != null && !np.watched) np else null)
            } else out.add(ep to p)
            if (out.size >= 12) break
        }
        return out
    }
}
