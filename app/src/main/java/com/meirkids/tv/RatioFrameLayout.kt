package com.meirkids.tv

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout

/** 16:9 rounded tile with a gentle focus scale-up. */
class RatioFrameLayout @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : FrameLayout(ctx, attrs) {
    init {
        outlineProvider = ViewOutlineProvider.BACKGROUND
        clipToOutline = true
        setOnFocusChangeListener { v, has -> Ui.focusAnim(v, has) }
    }
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = w * 9 / 16
        super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
    }
}

object Ui {
    fun focusAnim(v: View, has: Boolean) {
        v.animate().scaleX(if (has) 1.08f else 1f).scaleY(if (has) 1.08f else 1f)
            .translationZ(if (has) 18f else 0f).setDuration(140).start()
    }
    fun dp(v: View, d: Int) = (d * v.resources.displayMetrics.density).toInt()
}
