package com.goodbrainrot.app.ui.village

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VillagePlaceTest {
    @Test fun theChoiceIsRememberedAndAnythingElseIsTheClearing() {
        for (p in Place.entries) assertEquals(p, Place.of(p.key))
        assertEquals(Place.entries.size, Place.entries.map { it.key }.distinct().size)
        for (k in listOf(null, "", "CAVE", "moon")) assertEquals(Place.CLEARING, Place.of(k))
    }

    /** Aucune pièce sans image, et rien d'un décor ne traîne dans un autre, sauf les cerbères, la graine et l'os. */
    @Test fun everyPieceHasItsOwnPictureInEveryPlace() {
        for (p in Place.entries) assertEquals((Piece.entries - Piece.NONE).toSet(), p.shapes.keys)
        for (q in Piece.entries - Piece.NONE) assertEquals(q.name, if (q in Place.SHARED) 1 else Place.entries.size, Place.entries.map { it.shapes.getValue(q).res }.distinct().size)
        assertEquals(2 * Place.entries.size, Place.entries.flatMap { listOf(it.ground(false), it.ground(true)) }.distinct().size)
        assertEquals(Place.entries.size, Place.entries.map { it.thumb }.distinct().size)
    }

    /** Sur tous les écrans, l'image couvre tout et le champ commence au-dessus du plateau. */
    @Test fun theFieldStartsAboveTheBoardAndNoScreenShowsAHole() {
        val screens = listOf(720f to 1280f, 1080f to 2400f, 1200f to 2000f, 1536f to 2048f, 1600f to 2560f)
        for (p in Place.entries) for ((a, b) in screens) for (land in listOf(false, true)) for (top in listOf(0.10f, 0.16f, 0.24f, 0.30f)) {
            val w = if (land) b else a; val h = if (land) a else b; val bw = if (land) 2340f else 1080f; val bh = if (land) 1080f else 2340f; val (k, y) = p.fit(land, bw, bh, w, h, top * h)
            assertTrue("$p $w $h", bw * k >= w - 0.5f && y <= 0f && y + bh * k >= h - 0.5f)
            val edge = when (p) { Place.CLEARING -> if (land) 0.215f else 0.24f; Place.TERRACE -> if (land) 0.20f else 0.33f; Place.CAVE -> if (land) 0.19f else 0.375f }
            assertTrue("$p $w $h $top", y + edge * bh * k <= top * h + 0.5f)
        }
    }
}
