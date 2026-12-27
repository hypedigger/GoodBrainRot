package com.goodbrainrot.app.ui.house

import com.goodbrainrot.app.audio.Sfx
import kotlinx.coroutines.delay

/**
 * Les bruits de la maison, choisis à l'oreille avec le propriétaire : un souffle d'air doux d'une pièce à l'autre, un petit
 * coup de bois sous le doigt, et un vrai bruit pour chaque objet. Tous viennent d'autres jeux : ils se préparent à l'ouverture.
 */
internal object HouseSounds {
    /** [key] joué [at] ms après l'appui ; [cut] : coupé en douceur après tant de ms (0 : jusqu'au bout). */
    class Hit(val key: String, val volume: Float, val at: Long = 0L, val cut: Long = 0L)

    const val AIR = "sl_swoosh_1"
    val WOOD = arrayOf("ma_wood_1", "ma_wood_2", "ma_wood_3")
    val OBJECTS: Map<Piece, List<Hit>> = buildMap {
        fun of(vararg p: Piece, hits: List<Hit>) { for (q in p) put(q, hits) }
        of(Piece.FRIDGE, hits = listOf(Hit("fr_all_boxopen_1", 1f)))
        of(Piece.STOVE, hits = listOf(Hit("bv_cauldron", 0.6f, cut = 2600L)))
        of(Piece.TOASTER, hits = listOf(Hit("ma_latch_2", 0.9f), Hit("ma_spring_1", 0.5f, 750L), Hit("ma_bell_4a", 0.5f, 800L)))
        of(Piece.TABLE, Piece.TEATABLE, hits = List(3) { Hit("rl_glass_${it + 1}", 0.4f, 320L * it) })
        of(Piece.TANK, hits = listOf(Hit("eq_bubble", 0.5f)))
        of(Piece.PLANT, hits = listOf(Hit("fr_all_leaves_1", 1f)))
        of(Piece.ROCKET, hits = listOf(Hit("sp_liftoff", 0.6f, cut = 3200L)))
        of(Piece.WASHER, hits = listOf(Hit("bd_flow", 1f)))
        of(Piece.TUB, Piece.TOILET, hits = listOf(Hit("fr_all_splashbig_1", 1f)))
        of(Piece.SINK, Piece.BUBBLES, hits = listOf(Hit("fr_all_foam_1", 1f), Hit("fr_all_drip_1", 0.9f, 550L), Hit("fr_all_drip_2", 0.9f, 950L)))
        of(Piece.STAR, Piece.SCOPE, Piece.PODIUM, hits = List(4) { Hit("ma_bell_${it + 1}a", 0.6f, 160L * it) })
        of(Piece.CHIME, hits = listOf(Hit("ma_bell_3a", 0.5f), Hit("ma_bell_1b", 0.5f, 300L), Hit("ma_bell_4a", 0.5f, 750L), Hit("ma_bell_2b", 0.5f, 1000L), Hit("ma_bell_3b", 0.5f, 1500L)))
        of(Piece.RING, Piece.BALLOON, Piece.TYRES, hits = listOf(Hit("rl_bounce_1", 0.6f)))
        of(Piece.SLIDE, hits = listOf(Hit("fr_all_slide_1", 1f)))
    }
    private var turn = 0

    /** Prépare les gestes, et les objets que l'enfant possède. */
    fun load() { Sfx.ready(AIR, *WOOD); for (p in Piece.entries) if (House.hues()[p.ordinal] >= 0) own(p) }
    fun own(p: Piece) { OBJECTS[p]?.let { l -> Sfx.ready(*Array(l.size) { l[it].key }) }; if (p == Piece.SAUCER) Sfx.ready("jp_shimmer", "jp_glow_1") }
    fun move() { Sfx.play(AIR, 0.45f, 0.8f) }
    fun touch() { Sfx.play(WOOD[turn], 0.6f); turn = (turn + 1) % WOOD.size }
    /** Le bruit de l'objet [p] ; faux s'il n'en a pas ici. */
    suspend fun play(p: Piece): Boolean {
        var t = 0L
        for (h in OBJECTS[p] ?: return false) {
            if (h.at > t) { delay(h.at - t); t = h.at }
            if (h.cut == 0L) { Sfx.play(h.key, h.volume); continue }
            val id = Sfx.playEx(h.key, h.volume)
            try { delay(h.cut - FADE); for (k in 9 downTo 0) { Sfx.setStreamVolume(id, h.volume * k / 10f); delay(FADE / 10) } } finally { Sfx.stopStream(id) }
            t += h.cut
        }
        return true
    }
    private const val FADE = 350L
}
