package com.meirkids.tv

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {
    private val continueAdapter = TileAdapter(widthDp = 280)
    private val topAdapter = TileAdapter(widthDp = 268)
    private val ktanAdapter = TileAdapter(widthDp = 268)
    private val parashaAdapter = TileAdapter(widthDp = 268)
    private val holidaysAdapter = TileAdapter(widthDp = 268)
    private val allAdapter = TileAdapter()
    private lateinit var continueRow: RecyclerView
    private lateinit var continueLabel: TextView
    private var firstFocusDone = false
    private var bound = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!AuthManager.isLoggedIn(this)) {
            startActivity(Intent(this, LoginActivity::class.java)); finish(); return
        }
        setContentView(R.layout.activity_main)
        continueRow = findViewById(R.id.continueRow)
        continueLabel = findViewById(R.id.continueLabel)
        horizontal(continueRow, continueAdapter)
        horizontal(findViewById(R.id.topRow), topAdapter)
        horizontal(findViewById(R.id.ktanRow), ktanAdapter)
        horizontal(findViewById(R.id.parashaRow), parashaAdapter)
        horizontal(findViewById(R.id.holidaysRow), holidaysAdapter)
        findViewById<RecyclerView>(R.id.allGrid).apply { layoutManager = GridLayoutManager(this@MainActivity, 3); adapter = allAdapter }
        findViewById<View>(R.id.searchBtn).setOnClickListener { startActivity(Intent(this, SearchActivity::class.java)) }
        findViewById<View>(R.id.logoutBtn).setOnClickListener { confirmLogout() }

        val t0 = System.currentTimeMillis()
        lifecycleScope.launch {
            withContext(Dispatchers.Default) { Catalog.load(applicationContext) }
            Log.i("MeirKidsTV", "catalog loaded: " + Catalog.series.size + " series in " + (System.currentTimeMillis() - t0) + "ms")
            bind()
            if (withContext(Dispatchers.IO) { CatalogUpdater.update(applicationContext) }) bind()
        }
    }

    private fun horizontal(rv: RecyclerView, a: TileAdapter) {
        rv.layoutManager = LinearLayoutManager(this, RecyclerView.HORIZONTAL, false)
        rv.adapter = a
    }

    private fun bind() {
        topAdapter.items = Catalog.series.take(Catalog.topCount).map { seriesTile(it) }
        setRow(R.id.ktanLabel, R.id.ktanRow, ktanAdapter, Catalog.tagged("ktantanim"))
        setRow(R.id.parashaLabel, R.id.parashaRow, parashaAdapter, Catalog.tagged("parasha"))
        bindHolidays()
        allAdapter.items = Catalog.series.map { seriesTile(it) }
        bound = true
        refreshContinue()
    }

    private fun bindHolidays() {
        val list = Catalog.holidays
        holidaysAdapter.items = list.map { h ->
            val count = Catalog.holidayEpisodes(h).size
            Tile("h" + h.slug, h.poster, h.title, meta = "$count סרטונים", onClick = { Nav.holiday(this, h) })
        }
        val vis = if (list.isEmpty()) View.GONE else View.VISIBLE
        findViewById<View>(R.id.holidaysLabel).visibility = vis
        findViewById<View>(R.id.holidaysRow).visibility = vis
    }

    private fun setRow(label: Int, row: Int, adapter: TileAdapter, list: List<Series>) {
        adapter.items = list.map { seriesTile(it) }
        val vis = if (list.isEmpty()) View.GONE else View.VISIBLE
        findViewById<View>(label).visibility = vis; findViewById<View>(row).visibility = vis
    }

    private fun seriesTile(s: Series) = Tile("s" + s.id, s.poster, s.title, onClick = { Nav.series(this, s) })

    override fun onResume() {
        super.onResume()
        if (bound) refreshContinue()
    }

    private fun refreshContinue() {
        val items = ProgressStore.continueWatching(this).map { (ep, p) ->
            Tile("e" + ep.idx, ep.thumb, ep.series.title, badge = ep.badge, progress = p?.fraction, onClick = { Nav.play(this, ep) })
        }
        val changed = continueAdapter.items.map { it.key } != items.map { it.key }
        continueAdapter.items = items
        val vis = if (items.isEmpty()) View.GONE else View.VISIBLE
        continueRow.visibility = vis; continueLabel.visibility = vis
        if (firstFocusDone && changed && items.isNotEmpty()) {
            // Back from the player: put focus on the episode just watched (first card), not on the header.
            continueRow.scrollToPosition(0)
            continueRow.post { continueRow.getChildAt(0)?.requestFocus(); findViewById<View>(R.id.scroll).scrollTo(0, 0) }
        }
        if (!firstFocusDone) {
            firstFocusDone = true
            val target = if (items.isNotEmpty()) continueRow else findViewById<RecyclerView>(R.id.topRow)
            target.post { target.getChildAt(0)?.requestFocus() }
        }
    }

    private fun confirmLogout() {
        val d = AlertDialog.Builder(this)
            .setTitle("התנתקות")
            .setMessage("להתנתק מחשבון ערוץ מאיר בטלוויזיה הזאת?")
            .setNegativeButton("ביטול", null)
            .setPositiveButton("התנתקות") { _, _ ->
                AuthManager.logout(this)
                startActivity(Intent(this, LoginActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
                finish()
            }
            .show()
        d.getButton(AlertDialog.BUTTON_NEGATIVE)?.requestFocus() // safe default for little hands
    }
}
