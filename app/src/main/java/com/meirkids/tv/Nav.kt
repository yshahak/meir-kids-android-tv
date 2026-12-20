package com.meirkids.tv

import android.content.Context
import android.content.Intent

object Nav {
    fun series(ctx: Context, s: Series) = ctx.startActivity(Intent(ctx, SeriesActivity::class.java).putExtra(SeriesActivity.EXTRA_SERIES, s.id))
    fun holiday(ctx: Context, h: Holiday) = ctx.startActivity(Intent(ctx, SeriesActivity::class.java).putExtra(SeriesActivity.EXTRA_HOLIDAY, h.slug))
    fun play(ctx: Context, ep: Episode) = ctx.startActivity(Intent(ctx, PlayerActivity::class.java).putExtra(PlayerActivity.EXTRA_IDX, ep.idx))
}
