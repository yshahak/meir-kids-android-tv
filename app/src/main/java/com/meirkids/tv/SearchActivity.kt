package com.meirkids.tv

import android.os.Bundle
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
        q.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val text = norm(s?.toString() ?: "")
                adapter.items = if (text.isEmpty()) emptyList() else search(text)
                empty.visibility = if (text.isNotEmpty() && adapter.items.isEmpty()) View.VISIBLE else View.GONE
            }
        })
        q.requestFocus()
    }
    private fun norm(s: String) = s.trim().replace("-", " ").replace(Regex("\\s+"), " ")
    private fun search(t: String): List<Tile> {
        val out = ArrayList<Tile>()
        Catalog.series.filter { norm(it.title).contains(t) }.forEach { s ->
            out.add(Tile("s${s.id}", s.poster, s.title, onClick = { Nav.series(this, s) }))
        }
        for (s in Catalog.series) for (season in s.seasons) for (ep in season.eps) {
            if (out.size >= 90) return out
            if (norm(ep.title).contains(t)) out.add(Tile("e${ep.idx}", ep.thumb, ep.title, badge = s.title, onClick = { Nav.play(this, ep) }))
        }
        return out
    }
}
