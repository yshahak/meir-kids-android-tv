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
    companion object { const val EXTRA_SERIES = "series" }
    private lateinit var series: Series
    private val epAdapter = TileAdapter()
    private val pillAdapter = PillAdapter()
    private lateinit var episodes: RecyclerView
    private var current = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Catalog.load(this)
        series = Catalog.series(intent.getIntExtra(EXTRA_SERIES, -1)) ?: run { finish(); return }
        setContentView(R.layout.activity_series)
        findViewById<ImageView>(R.id.poster).apply { clipToOutline = true; load(series.poster) }
        findViewById<TextView>(R.id.title).text = series.title
        val ns = series.seasons.count { it.num > 0 }
        findViewById<TextView>(R.id.sub).text = (if (ns > 0) "$ns עונות · " else "") + listOfNotNull("${series.count} פרקים", formatViews(series.views)).joinToString(" · ")

        episodes = findViewById(R.id.episodes)
        episodes.layoutManager = GridLayoutManager(this, 3)
        episodes.adapter = epAdapter
        val seasons = findViewById<RecyclerView>(R.id.seasons)
        seasons.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        seasons.adapter = pillAdapter
        seasons.visibility = if (series.seasons.size > 1) View.VISIBLE else View.GONE

        current = initialSeason()
        pillAdapter.labels = series.seasons.map { it.label }
        pillAdapter.selected = current
        pillAdapter.onPick = { i -> if (i != current) selectSeason(i) }
        bindEpisodes(focusFirst = true)
        seasons.post { seasons.scrollToPosition(current) }
    }

    private fun prefs() = getSharedPreferences("ui", Context.MODE_PRIVATE)

    private fun initialSeason(): Int {
        val saved = prefs().getInt("season_${series.id}", -1)
        if (saved in series.seasons.indices) return saved
        return 0
    }

    private fun selectSeason(i: Int) {
        current = i
        pillAdapter.selected = i
        prefs().edit().putInt("season_${series.id}", i).apply()
        bindEpisodes(focusFirst = false)
        episodes.scrollToPosition(0)
    }

    private fun bindEpisodes(focusFirst: Boolean) {
        val season = series.seasons[current]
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

    override fun onRestart() { super.onRestart(); bindEpisodes(focusFirst = false) }
}

class PillAdapter : RecyclerView.Adapter<PillAdapter.VH>() {
    var labels: List<String> = emptyList()
        set(v) { field = v; notifyDataSetChanged() }
    var selected = 0
        set(v) { val old = field; field = v; notifyItemChanged(old); notifyItemChanged(v) }
    var onPick: (Int) -> Unit = {}
    class VH(val tv: TextView) : RecyclerView.ViewHolder(tv)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_pill, parent, false) as TextView)
    override fun onBindViewHolder(h: VH, pos: Int) {
        h.tv.text = labels[pos]
        h.tv.isActivated = pos == selected
        h.tv.setOnClickListener { onPick(h.bindingAdapterPosition) }
        // Effortless switching: just moving onto a season pill shows its episodes.
        h.tv.setOnFocusChangeListener { v, has -> if (has) { onPick(h.bindingAdapterPosition) }; v.animate().scaleX(if (has) 1.1f else 1f).scaleY(if (has) 1.1f else 1f).setDuration(120).start() }
    }
    override fun getItemCount() = labels.size
}
