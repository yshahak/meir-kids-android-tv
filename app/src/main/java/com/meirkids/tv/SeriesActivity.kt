package com.meirkids.tv

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load

class SeriesActivity : AppCompatActivity() {
    companion object {
        const val EXTRA_SERIES = "series"
        const val EXTRA_HOLIDAY = "holiday"
    }
    private var series: Series? = null
    private var holiday: Holiday? = null
    private val epAdapter = TileAdapter()
    private val pillAdapter = PillAdapter()
    private lateinit var episodes: RecyclerView
    private var current = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Catalog.load(this)
        val holidaySlug = intent.getStringExtra(EXTRA_HOLIDAY)
        if (holidaySlug != null) {
            holiday = Catalog.holiday(holidaySlug) ?: run { finish(); return }
        } else {
            series = Catalog.series(intent.getIntExtra(EXTRA_SERIES, -1)) ?: run { finish(); return }
        }
        setContentView(R.layout.activity_series)

        episodes = findViewById(R.id.episodes)
        episodes.layoutManager = GridLayoutManager(this, 3)
        episodes.adapter = epAdapter
        val seasons = findViewById<RecyclerView>(R.id.seasons)

        val h = holiday
        if (h != null) {
            val eps = Catalog.holidayEpisodes(h)
            findViewById<ImageView>(R.id.poster).apply { clipToOutline = true; load(h.poster) }
            findViewById<TextView>(R.id.title).text = h.title
            findViewById<TextView>(R.id.sub).text = "${eps.size} סרטונים"
            seasons.visibility = View.GONE
            bindHolidayEpisodes(focusFirst = true)
            return
        }

        val s = series!!
        findViewById<ImageView>(R.id.poster).apply { clipToOutline = true; load(s.poster) }
        findViewById<TextView>(R.id.title).text = s.title
        val ns = s.seasons.count { it.num > 0 }
        findViewById<TextView>(R.id.sub).text = (if (ns > 0) "$ns עונות · " else "") + listOfNotNull("${s.count} פרקים", formatViews(s.views)).joinToString(" · ")

        seasons.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        seasons.adapter = pillAdapter
        seasons.visibility = if (s.seasons.size > 1) View.VISIBLE else View.GONE

        current = initialSeason(s)
        pillAdapter.labels = s.seasons.map { it.label }
        pillAdapter.selected = current
        pillAdapter.onPick = { i -> if (i != current) selectSeason(i) }
        bindEpisodes(focusFirst = true)
        seasons.post { seasons.scrollToPosition(current) }
    }

    private fun prefs() = getSharedPreferences("ui", Context.MODE_PRIVATE)

    private fun initialSeason(s: Series): Int {
        val saved = prefs().getInt("season_${s.id}", -1)
        if (saved in s.seasons.indices) return saved
        return 0
    }

    private fun selectSeason(i: Int) {
        val s = series ?: return
        current = i
        pillAdapter.selected = i
        prefs().edit().putInt("season_${s.id}", i).apply()
        bindEpisodes(focusFirst = false)
        episodes.scrollToPosition(0)
    }

    private fun bindHolidayEpisodes(focusFirst: Boolean) {
        val h = holiday ?: return
        val eps = Catalog.holidayEpisodes(h)
        epAdapter.items = eps.map { ep ->
            val p = ProgressStore.get(this, ep.idx)
            val badge = if (ep.series.id >= 0) ep.series.title else h.title
            Tile("e${ep.idx}", ep.thumb, ep.title, badge = badge, meta = formatViews(ep.views), progress = p?.fraction, watched = p?.watched == true,
                onClick = { Nav.play(this, ep) })
        }
        if (focusFirst && eps.isNotEmpty()) {
            episodes.postDelayed({ episodes.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() ?: episodes.getChildAt(0)?.requestFocus() }, 80)
        }
    }

    private fun bindEpisodes(focusFirst: Boolean) {
        val s = series ?: return
        val season = s.seasons[current]
        epAdapter.items = season.eps.map { ep ->
            val p = ProgressStore.get(this, ep.idx)
            Tile("e${ep.idx}", ep.thumb, ep.title, badge = "פרק ${ep.num}", meta = formatViews(ep.views), progress = p?.fraction, watched = p?.watched == true,
                onClick = { Nav.play(this, ep) })
        }
        if (focusFirst) {
            // Focus the first unwatched episode of the season so one OK press continues the story.
            val target = season.eps.indexOfFirst { ProgressStore.get(this, it.idx)?.watched != true }.coerceAtLeast(0)
            episodes.scrollToPosition(target)
            episodes.postDelayed({ episodes.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus() ?: episodes.getChildAt(0)?.requestFocus() }, 80)
        }
    }

    override fun onRestart() {
        super.onRestart()
        if (holiday != null) bindHolidayEpisodes(focusFirst = false) else bindEpisodes(focusFirst = false)
    }
}

class PillAdapter : RecyclerView.Adapter<PillAdapter.VH>() {
    var labels: List<String> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }
    var selected = 0
        set(v) { val old = field; field = v; notifyItemChanged(old); notifyItemChanged(v) }
    var onPick: (Int) -> Unit = {}

    class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)
    override fun onCreateViewHolder(p: ViewGroup, t: Int) = VH(LayoutInflater.from(p.context).inflate(R.layout.item_pill, p, false) as TextView)
    override fun onBindViewHolder(h: VH, pos: Int) {
        h.tv.text = labels[pos]
        h.tv.isActivated = pos == selected
        h.tv.setOnClickListener { onPick(h.bindingAdapterPosition) }
        h.tv.setOnFocusChangeListener { v, has ->
            v.animate().scaleX(if (has) 1.1f else 1f).scaleY(if (has) 1.1f else 1f).setDuration(120).start()
        }
    }
    override fun getItemCount() = labels.size
}
