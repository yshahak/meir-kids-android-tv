package com.meirkids.tv

import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load

data class Tile(
    val key: String,
    val image: String,
    val title: String,
    val badge: String? = null,
    val meta: String? = null,
    val progress: Double? = null,
    val watched: Boolean = false,
    val onFocus: (() -> Unit)? = null,
    val onClick: () -> Unit
)

class TileAdapter(private val widthDp: Int? = null) : RecyclerView.Adapter<TileAdapter.VH>() {
    var items: List<Tile> = emptyList()
        set(v) {
            val same = field.size == v.size && field.indices.all { field[it].key == v[it].key }
            field = v
            if (same) notifyItemRangeChanged(0, v.size) else notifyDataSetChanged()
        }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val img: ImageView = v.findViewById(R.id.img)
        val title: TextView = v.findViewById(R.id.title)
        val meta: TextView = v.findViewById(R.id.meta)
        val grad: View = v.findViewById(R.id.grad)
        val badge: TextView = v.findViewById(R.id.badge)
        val watched: TextView = v.findViewById(R.id.watched)
        val progress: ProgressBar = v.findViewById(R.id.progress)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_tile, parent, false)
        widthDp?.let { v.layoutParams = v.layoutParams.apply { width = Ui.dp(v, it) } }
        return VH(v)
    }

    override fun onBindViewHolder(h: VH, pos: Int) {
        val t = items[pos]
        h.img.load(t.image) {
            placeholder(ColorDrawable(0xFF232634.toInt()))
            error(ColorDrawable(0xFF2A2D3D.toInt()))
        }
        h.title.text = t.title
        h.meta.visibility = if (t.meta != null) View.VISIBLE else View.GONE
        h.meta.text = t.meta ?: ""
        Ui.dp(h.grad, if (t.meta != null) 108 else 88).let { px -> h.grad.layoutParams = h.grad.layoutParams.apply { height = px } }
        h.badge.visibility = if (t.badge != null) View.VISIBLE else View.GONE
        h.badge.text = t.badge ?: ""
        h.watched.visibility = if (t.watched) View.VISIBLE else View.GONE
        val p = t.progress
        if (p != null && p > 0.01 && !t.watched) {
            h.progress.visibility = View.VISIBLE; h.progress.progress = (p * 1000).toInt()
        } else h.progress.visibility = View.GONE
        h.itemView.setOnClickListener { t.onClick() }
        h.itemView.setOnFocusChangeListener { v, has -> Ui.focusAnim(v, has); if (has) t.onFocus?.invoke() }
    }

    override fun getItemCount() = items.size
}
