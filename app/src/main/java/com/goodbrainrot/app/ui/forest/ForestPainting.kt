package com.goodbrainrot.app.ui.forest

import android.content.Context
import android.graphics.BitmapFactory
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.garden.STex

/** Les forêts peintes derrière une scène (voir [Backdrop]) : ce que l'écran donne à [ForestScene] comme `picture`. */
internal fun forestPainting(context: Context, name: String): STex? {
    val id = when (name) { "arena_clairiere_p" -> R.drawable.arena_clairiere_p; "arena_clairiere_l" -> R.drawable.arena_clairiere_l; "arena_jardin_p" -> R.drawable.arena_jardin_p; "arena_jardin_l" -> R.drawable.arena_jardin_l; "sleuth_neige_p" -> R.drawable.sleuth_neige_p; "sleuth_neige_l" -> R.drawable.sleuth_neige_l; else -> return null }
    return try { val b = BitmapFactory.decodeResource(context.resources, id, BitmapFactory.Options().apply { inScaled = false }) ?: return null
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); val t = STex.of(b.width, b.height, px, false); b.recycle(); t } catch (_: OutOfMemoryError) { null }
}
