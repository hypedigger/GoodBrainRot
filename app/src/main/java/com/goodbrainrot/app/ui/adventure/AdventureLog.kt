package com.goodbrainrot.app.ui.adventure

import android.content.Context
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.DrawingStore
import com.goodbrainrot.app.ui.SCRIBBLED
import com.goodbrainrot.app.ui.buildPool
import com.goodbrainrot.app.ui.categoryKey
import com.goodbrainrot.app.ui.little.LittleKind
import com.goodbrainrot.app.ui.little.PUZZLES_KEY
import com.goodbrainrot.app.ui.little.seenKey

/** Le voyage de l'enfant actif, lu dans ses progrès de toute l'appli. */
internal class Journey(val legs: List<Leg>, val spots: List<Spot>, val known: Known, val at: Int, val done: BooleanArray, val gifts: Set<Int>) {
    val steps = legs.flatMap { it.steps }
    /** L'île où se tient l'enfant. */
    val here = AdventurePath.standing(legs, at, gifts)
    /** Traversé jusqu'au bout, dernier cadeau compris. */
    val over get() = at >= steps.size && legs.lastIndex in gifts
    fun crossed(w: Int) = AdventurePath.crossed(legs, w, at)
}

/** Ce que l'aventure garde en propre, par enfant : les étapes franchies, les cadeaux ouverts, l'île où on l'a laissé. */
internal object AdventureLog {
    private const val DONE = "adv_done"; private const val GIFTS = "adv_gifts"; private const val SEEN = "adv_seen"

    /** Lit les progrès et note ce qui vient d'être franchi. À appeler hors du fil principal (il compte les images). */
    suspend fun journey(context: Context): Journey {
        val child = Profiles.current()
        val legs = AdventurePath.of(child.age, child.allowed) { buildPool(context, it).size }
        val types = legs.flatMap { it.steps }.mapNotNull { it.type }.toSet()
        val learned = types.associate { t -> categoryKey(t) to Stats.learnedCount(categoryKey(t)) }
        val begun = types.associate { t: QuizType -> val k = categoryKey(t); val sure = Stats.learnedKeys(k); k to Stats.metKeys(k).count { it !in sure && Stats.box(k, it) > 0 } }
        val before = ChildData.set(DONE)
        val made = LittleKind.entries.filter { ChildData.flag(seenKey(it)) }.associate { it.key to 1 } + mapOf(LittleKind.PUZZLE.key to ChildData.set(PUZZLES_KEY).size, DRAWINGS to DrawingStore.list().size, SCRIBBLES to if (ChildData.flag(SCRIBBLED)) 1 else 0)
        val known = Known(learned, Settings.learnedSongs(), begun, before, made)
        val p = AdventurePath.progress(legs, known); val all = legs.flatMap { it.steps }
        val now = before + all.filterIndexed { i, _ -> p.open[i] }.map { it.id }
        if (now.size > before.size) ChildData.put(DONE to now)
        val names = ChildData.set(GIFTS)
        return Journey(legs, spotsOf(legs), known, p.at, p.open, legs.indices.filter { legs[it].world.name in names }.toSet())
    }

    /** La dernière île où l'enfant s'est vu, ou null à sa toute première visite. */
    fun seen(): Int? = ChildData.int(SEEN, -1).takeIf { it >= 0 }
    fun see(isle: Int) { if (seen() != isle) ChildData.put(SEEN to isle) }

    /** Ouvre le cadeau de [world] : ses pièces, une seule fois. */
    fun openGift(world: World): Int {
        val names = ChildData.set(GIFTS); if (world.name in names) return 0
        ChildData.put(GIFTS to names + world.name); Settings.addCoins(Rewards.ADVENTURE_GIFT); return Rewards.ADVENTURE_GIFT
    }
}
