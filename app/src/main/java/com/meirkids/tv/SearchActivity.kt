package com.meirkids.tv

import android.os.Bundle
import android.os.LocaleList
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView

class SearchActivity : AppCompatActivity() {
    private val adapter = TileAdapter()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Catalog.load(this)
        setContentView(R.layout.activity_search)
        val rv = findViewById<RecyclerView>(R.id.results)
        rv.layoutManager = GridLayoutManager(this, 3)
        rv.adapter = adapter
        val empty = findViewById<TextView>(R.id.empty)
        val q = findViewById<EditText>(R.id.query)
        q.imeHintLocales = LocaleList.forLanguageTags("he")
        q.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val text = CatalogSearch.norm(s?.toString() ?: "")
                adapter.items = if (text.isEmpty()) emptyList() else search(text)
                empty.visibility = if (text.isNotEmpty() && adapter.items.isEmpty()) View.VISIBLE else View.GONE
            }
        })
        q.requestFocus()
    }

    private fun search(t: String): List<Tile> {
        val r = CatalogSearch.search(Catalog.current(), t)
        val out = ArrayList<Tile>(r.series.size + r.episodes.size)
        r.series.forEach { s ->
            out.add(Tile("s${s.id}", s.poster, s.title, onClick = { Nav.series(this, s) }))
        }
        r.episodes.forEach { ep ->
            val badge = if (ep.series.id >= 0) ep.series.title else "חגים"
            out.add(Tile("e${ep.idx}", ep.thumb, ep.title, badge = badge, onClick = { Nav.play(this, ep) }))
        }
        return out
    }
}
