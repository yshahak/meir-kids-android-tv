package com.meirkids.tv

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import androidx.core.widget.NestedScrollView

/**
 * NestedScrollView tuned for Android TV D-pad focus: keeps generous top/bottom margin
 * around the focused child so 1.08x focus scale + 6dp yellow ring + TV overscan never clip.
 */
class TvScrollView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null, defStyle: Int = 0)
    : NestedScrollView(ctx, attrs, defStyle) {
    init {
        clipChildren = false
        clipToPadding = false
    }

    override fun computeScrollDeltaToGetChildRectOnScreen(rect: Rect): Int {
        val margin = (48 * resources.displayMetrics.density).toInt()
        val padded = Rect(rect.left, rect.top - margin, rect.right, rect.bottom + margin)
        return if (padded.height() < height) super.computeScrollDeltaToGetChildRectOnScreen(padded)
               else super.computeScrollDeltaToGetChildRectOnScreen(rect)
    }
}
