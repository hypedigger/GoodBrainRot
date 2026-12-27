package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.forest.*
import com.goodbrainrot.app.audio.Mixer
import com.goodbrainrot.app.audio.Voices
import com.goodbrainrot.app.ui.forest.*
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Ce qui se passe sur le rond à une image, pour l'oreille : le lieu, la pénombre d'un numéro, ce qui se tait. */
internal class ArenaAir { @Volatile var place = 0; @Volatile var dim = 0f; @Volatile var match = false }

/**
 * Qui sonne dans l'arène des copains. Trois plans : devant, les corps (pattes dans la terre, chatouilles de fougère, la voix de
 * chaque animal) ; derrière, les accessoires d'un pouvoir, posés sur l'image par [CUES] ; au fond, la clairière et une toute
 * petite assemblée qui ne se manifeste que pour ce qui le mérite. Sons : scripts/make_arena_sounds.py (« ar_… »).
 */
internal class ArenaMix(out: Voices, rnd: Random = Random.Default) : Mixer(PREFIX, out, rnd, 0.92f) {
    companion object {
        const val PREFIX = "ar_"
        const val MINE = -1; const val FOE = 1
        /** Le nôtre sonne un rien plus clair que l'autre : on les distingue sans regarder. */
        fun tone(side: Int) = if (side < 0) 1.05f else 0.94f
        fun light(k: Kind) = k == Kind.FLOP || k == Kind.CREST || k == Kind.PRANCE || k == Kind.ASTRO || k == Kind.DROP
        /** Le yéti pèse plus que tous : ses pas et ses chutes descendent encore. */
        fun deep(k: Kind) = if (k == Kind.YETI) 0.84f else 1f
        /** Niveau de chaque voix : les cris clairs percent plus que les grognements. */
        fun loud(k: Kind) = when (k) { Kind.TUFT -> 1.30f; Kind.CLOUD, Kind.PRANCE -> 0.91f; Kind.DROP, Kind.CREST, Kind.ASTRO -> 0.81f; else -> 1.10f }

        /** Un son d'un numéro : à [at] secondes, la famille [key] ([n] prises : tirée au sort ; [n] 0 : fichier unique). [when_] : toujours, s'il touche, s'il passe dessous. */
        class Cue(val at: Float, val key: String, val n: Int, val volume: Float, val rate: Float = 1f, val whom: Int = ALWAYS, val big: Boolean = false)
        const val ALWAYS = 0; const val TOUCHED = 1; const val MISSED = 2
        private fun one(at: Float, key: String, v: Float, r: Float = 1f, whom: Int = ALWAYS) = Cue(at, key, 0, v, r, whom)
        private fun any(at: Float, key: String, n: Int, v: Float, r: Float = 1f, whom: Int = ALWAYS) = Cue(at, key, n, v, r, whom)
        private fun boom(at: Float, v: Float = 1f) = Cue(at, "boom", 2, v, 1f, TOUCHED, true)
        private fun three(f: (Int) -> Cue) = Array(3, f)

        /** Les numéros, calés sur ceux d'[ArenaShow] : mêmes instants, attaque de chaque son déduite. */
        val CUES: Map<Power, List<Cue>> = Power.entries.associateWith { p ->
            val h = p.hit
            when (p) {
                Power.START -> listOf(one(0.30f, "spin_1", 0.85f), one(0.70f, "spin_2", 0.95f, 1.05f), any(h, "hit", 5, 0.95f, 0.92f, TOUCHED), any(h + 0.09f, "bounce", 3, 0.45f, 1f, TOUCHED))
                Power.LETTERS -> listOf(*three { one(0.49f + 0.21f * it, "pop_${it + 1}", 0.80f) }, *three { one(h - 0.42f + 0.21f * it, "block_${it + 1}", 0.85f, 1f, TOUCHED) }, any(h, "hit", 5, 0.75f, 1f, TOUCHED))
                Power.NUMBERS -> listOf(*three { one(h - 1.38f + 0.50f * it, "fall_${it + 1}", 0.75f) }, *three { one(h - 1.0f + 0.50f * it, "slab_${it + 1}", 0.78f + 0.08f * it) }, *three { any(h - 0.98f + 0.50f * it, "hit", 5, 0.42f, 1f, TOUCHED) })
                Power.RAINBOW -> listOf(one(0.10f, "rainbow", 0.85f), one(0.62f, "slide", 0.90f), boom(h, 0.95f), any(h + 0.62f, "land", 4, 0.80f))
                Power.SHAPES -> listOf(*three { one(0.08f + 0.08f * it, "hoop_${it + 1}", 0.55f, 1f + 0.08f * it) }, any(0.62f, "swing", 4, 0.45f), *three { one(h - 0.20f + 0.10f * it, "clack_${it + 1}", 0.85f, 1f, TOUCHED) }, any(h + 0.05f, "land", 4, 0.5f, 1.1f, MISSED))
                Power.TWINS -> listOf(any(0.30f, "poof", 2, 0.80f), any(0.48f, "poof", 2, 0.80f, 1.12f), any(0.66f, "poof", 2, 0.70f, 1.25f), any(h - 0.60f, "swing", 4, 0.5f), any(h - 0.42f, "hit", 5, 0.75f, 1.05f, TOUCHED), any(h - 0.21f, "hit", 5, 0.82f, 1f, TOUCHED), any(h, "hit", 5, 1f, 0.92f, TOUCHED), any(h, "bounce", 3, 0.6f, 1f, TOUCHED))
                Power.SHOUT -> listOf(one(0.12f, "inhale", 0.75f), Cue(0.90f, "shout", 0, 1f, 1f, ALWAYS, true), any(h, "miss", 3, 0.42f, 0.9f))
                Power.GIANT -> listOf(one(0.23f, "grow", 0.85f), any(1.20f, "thud", 3, 0.90f), boom(h, 1f), one(1.98f, "shrink", 0.75f), any(h + 0.95f, "land", 4, 0.75f, 1f, TOUCHED))
                Power.BUMPER -> listOf(one(0.02f, "fall_1", 0.65f), any(0.35f, "land", 4, 0.90f, 0.85f), one(0.54f, "honk", 0.80f), one(0.98f, "motor", 0.85f), any(h, "bump", 2, 0.95f, 1f, TOUCHED), any(h + 0.85f, "land", 4, 0.75f, 1f, TOUCHED))
                Power.DINO -> listOf(any(0.18f, "thud", 3, 0.75f, 0.92f), one(0.62f, "dino", 0.95f), one(1.27f, "lick", 0.95f, 1f, TOUCHED), any(1.32f, "miss", 3, 0.7f, 1f, MISSED))
                Power.FLOWER -> listOf(one(0.12f, "flower", 0.90f))
                Power.DANCE -> List(6) { one(0.15f + 0.27f * it, "dance_${it + 1}", 0.85f) }
                Power.GLOBE -> listOf(one(0.06f, "fall_2", 0.7f, 0.9f), any(0.42f, "thud", 3, 0.80f), one(0.70f, "bigroll", 0.72f), one(h, "squash", 0.85f, 1f, TOUCHED), one(h + 0.56f, "unsquash", 0.80f, 1f, TOUCHED))
                Power.FOAM -> listOf(one(0.06f, "helmet", 0.70f), one(0.46f, "hose", 0.95f), any(h, "poof", 2, 0.6f, 1f, TOUCHED))
                Power.HUG -> listOf(*Array(5) { any(0.32f + 0.12f * it, "light", 5, 0.75f) }, one(h - 0.01f, "hug", 0.95f, 1f, TOUCHED), any(h, "miss", 3, 0.7f, 1f, MISSED), *three { any(1.80f + 0.12f * it, "light", 5, 0.6f) })
                Power.SNOW -> listOf(*three { any(0.12f + 0.17f * it, "light", 5, 0.7f) }, one(0.76f, "snowroll", 0.90f), any(h, "snowpuff", 2, 0.95f, 0.85f, TOUCHED), any(h + 0.80f, "snowpuff", 2, 0.90f, 1.10f, TOUCHED))
                Power.LULLABY -> List(4) { one(0.09f + 0.36f * it, "lull_${it + 1}", 0.90f) }
            }.sortedBy { it.at }
        }
    }

    private val ambient = Follow(0.9f, 0.5f)
    fun frame(now: Long, s: ArenaAir) { val dt = tick(now); ambient.to(if (s.place == ArenaScene.GARDEN) "amb_dusk" else "amb_day", (if (s.match) 0.95f else 0.70f) * (1f - 0.4f * s.dim), 1f, dt) }

    private fun play(now: Long, family: String, n: Int, v: Float, r: Float = 1f, p: Int = P_LOW, over: Boolean = false) = shot(now, if (n > 0) pick(family, n) else family, v, r * near(0.03f), p, over)

    /** La voix de l'animal : [take] 1 et 2 courtes, 3 la plus joyeuse (0 : une des courtes). Jamais deux coups sur coup. */
    fun voice(now: Long, side: Int, k: Kind, take: Int, v: Float, ms: Long = 650) { if (gap("voice$side", now, ms)) shot(now, if (take == 0) pick(k.key, 2) else "${k.key}_$take", v * loud(k), tone(side) * near(0.03f), P_MID) }

    /** Une patte se pose. [k] : force (0..1). */
    fun step(now: Long, side: Int, k: Kind, v: Float = 1f) { if (gap("step$side", now, 90)) play(now, if (light(k)) "light" else "heavy", 5, (if (k == Kind.YETI) 0.80f else 0.62f) * v, tone(side) * deep(k), P_DUST) }
    fun hop(now: Long, side: Int, v: Float = 1f) { play(now, "hop", 4, 0.75f * v, tone(side)) }
    fun land(now: Long, side: Int, k: Kind, v: Float = 1f) { play(now, "land", 4, 0.72f * v, tone(side) * deep(k) * if (light(k)) 1.08f else 0.94f, P_MID); if (k == Kind.YETI) play(now, "heavy", 5, 0.60f * v, 0.80f, P_DUST) }
    /** Tombé du ciel, à l'entrée. */
    fun fall(now: Long, side: Int, k: Kind) { play(now, "thud", 3, 0.88f, tone(side) * deep(k) * if (light(k)) 1.10f else 0.95f, P_BIG); after(now, 430, pick("land", 4), 0.45f, tone(side)); voice(now + 1, side, k, 0, 0.5f) }
    fun call(now: Long) { shot(now, "call", 0.80f, 1f, P_BIG); crowd(now, 0.8f) }
    fun go(now: Long) { shot(now, "go", 0.88f, 1f, P_BIG) }

    fun event(now: Long, e: ArenaEvent, me: Kind, foe: Kind) {
        val s = e.side; val k = if (s < 0) me else foe; val q = tone(s)
        when (e.type) {
            Ev.WINDUP -> play(now, "windup", 3, 0.75f, q)
            Ev.SWING -> play(now, "swing", 4, 0.85f, q * 1.05f)
            // la fougère touche, et celui qu'elle chatouille répond, juste après
            Ev.BONK -> { val r = (if (light(k)) 1.06f else 0.94f) * q; play(now, "hit", 5, 0.95f, r, P_BIG); if (rnd.nextFloat() < 0.75f && gap("voice$s", now, 700)) after(now, 70, pick(k.key, 2), 0.62f * loud(k), q * near(0.04f), P_MID) }
            Ev.DODGE -> { play(now, "miss", 3, 0.90f, 1f, P_MID); if (e.value > 0.5f) shot(now, "perfect", 0.60f, 1f, P_MID); after(now, 160, "${k.key}_3", 0.50f * loud(k), q, P_MID); crowd(now, 0.5f) }
            Ev.HOP -> hop(now, s)
            Ev.LAND -> land(now, s, k)
            Ev.READY -> if (s < 0) shot(now, "ready", 0.72f, 1f, P_MID)
            Ev.CAST -> { play(now, "cast", 2, 0.72f, q, P_MID); if (gap("voice$s", now, 300)) after(now, 40, "${k.key}_3", 0.55f * loud(k), q, P_MID); if (e.timing == Timing.PERFECT) shot(now, "perfect", 0.72f, 1f, P_MID) }
            Ev.POWER -> { crowd(now, 0.4f + e.value); if (gap("voice$s", now, 500)) after(now, 180, pick(k.key, 2), 0.60f * loud(k), q, P_MID) }
            Ev.WAKE -> voice(now, s, k, 0, 0.45f)
            Ev.OUT -> { play(now, "bounce", 3, 0.66f, q, P_BIG); if (gap("voice$s", now, 200)) after(now, 120, "${k.key}_3", 0.70f * loud(k), q, P_MID); crowd(now, 1.6f) }
            else -> {}
        }
    }
    /** Il a frappé dans le vide : une roulade dans les feuilles. */
    fun tumble(now: Long, side: Int) { play(now, "roll", 2, 0.85f, tone(side), P_MID) }
    /** Sorti du rond : deux rebonds, puis les fougères du fond l'accueillent. */
    fun outside(now: Long, side: Int, i: Int, k: Kind) { if (i < 3) play(now, "bounce", 3, 0.90f - 0.12f * i, (0.96f + 0.08f * i) * tone(side), P_MID) else { play(now, "bush", 2, 0.95f, 1f, P_BIG); after(now, 420, "${k.key}_3", 0.45f * loud(k), tone(side), P_MID) } }

    /** Le numéro avance de [was] à [t] secondes : tout ce qui tombe entre les deux part maintenant. [touched] : l'autre ne l'a pas évité. */
    fun power(now: Long, p: Power, was: Float, t: Float, touched: Boolean) {
        for (c in CUES.getValue(p)) {
            if (c.at <= was || c.at > t || c.whom == TOUCHED && !touched || c.whom == MISSED && touched) continue
            if (c.big) duck(now)
            play(now, c.key, c.n, c.volume, c.rate, if (c.big) P_BIG else P_MID, c.big)
        }
    }
    fun sneeze(now: Long, side: Int) { if (gap("sneeze$side", now, 400)) { play(now, "sneeze", 3, 0.80f, tone(side), P_MID); play(now, "poof", 2, 0.35f) } }
    /** Il dort : il inspire ([out] faux) puis souffle. */
    fun snore(now: Long, out: Boolean) { if (gap("snore$out", now, 900)) shot(now, if (out) "snore_2" else "snore_1", if (out) 0.60f else 0.55f, near(0.03f)) }

    /** La petite assemblée, [k] comme l'élan de la scène : rien pour une touche ordinaire, un « oh » ou un rire pour un beau geste, des bravos à la fin. */
    fun crowd(now: Long, k: Float) {
        if (k >= 1.5f) { if (gap("crowd", now, 2500, 2f)) { shot(now, "clap", 0.75f, 1f, P_MID); shot(now, pick("woah", 2), 0.69f, 1f, P_LOW) } }
        else if (k >= 0.45f && gap("crowd", now, 3200)) shot(now, if (k > 0.9f || rnd.nextBoolean()) pick("woah", 2) else pick("giggle", 2), min(0.78f, 0.38f + 0.35f * max(0f, k)), near(0.03f), P_LOW)
    }

    // ------------------------------------------------------------------ dans les menus
    fun poke(now: Long, k: Kind) { voice(now, MINE, k, 3, 0.75f, 250); play(now, "pick", 3, 0.30f) }
    fun twirl(now: Long) { play(now, "swing", 4, 0.40f); after(now, 700, pick("light", 5), 0.6f) }
    fun choose(now: Long) { play(now, "pick", 3, 0.70f) }
    fun end(now: Long, won: Boolean) { shot(now, if (won) "win" else "bravo", 0.90f, 1f, P_BIG, true) }
    fun gift(now: Long) { shot(now, "gift", 0.85f, 1f, P_BIG) }

    fun hush() { ambient.hush(); forget() }
}
