package com.goodbrainrot.app.ui.mine

import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Le bruit de l'outil, en boucle tant qu'il mord la roche : un seul flux à la fois. Il se tait à l'image même où l'on cesse de creuser
 * (volume à zéro, puis flux rendu à l'image suivante : pas de claquement), s'efface un peu quand on creuse longtemps et sa hauteur
 * bouge à peine, pour ne pas lasser. [start] rend 0 si le son ne peut pas jouer (pas encore chargé, son coupé) : on réessaie.
 */
internal class ToolLoop(private val start: (tool: Int, volume: Float) -> Int, private val set: (id: Int, volume: Float, rate: Float) -> Unit, private val stop: (Int) -> Unit) {
    private var id = 0; private var dying = 0; private var tool = -1; private var since = 0L
    /** Une image de jeu : [dig] = l'outil [gear] mord, et on a le droit de faire du bruit. */
    fun follow(now: Long, dig: Boolean, gear: Int) {
        if (dying != 0) { stop(dying); dying = 0 }
        if (id != 0 && (!dig || gear != tool)) { set(id, 0f, 1f); dying = id; id = 0; return }
        if (!dig) return
        if (id == 0) { tool = gear; since = now; id = start(gear, LEVEL[gear]); return }
        val t = (now - since) / 1000f; set(id, LEVEL[gear] * max(0.68f, 1f - 0.13f * max(0f, t - 0.6f)), 1f + 0.018f * sin(t * 2.1f) + 0.010f * sin(t * 5.3f))
    }
    /** Silence tout de suite : pause, sortie, appli en arrière-plan. */
    fun hush() { if (dying != 0) stop(dying); if (id != 0) stop(id); dying = 0; id = 0 }
    companion object { /** Niveau de chaque outil : les cinq s'entendent pareil, au niveau des moteurs du jardin. */ val LEVEL = floatArrayOf(0.46f, 0.43f, 0.50f, 0.23f, 0.25f) }
}

/**
 * Ce qu'on entend dans la mine : outils, roche, cristal, wagonnet, trouvailles (sons faits pour elle, scripts/make_mine_sounds.py).
 * Une suite de casses monte une gamme (matières de Roulacolle, posées sur des notes), si bien qu'en creusant on joue un air.
 */
internal object MineSounds {
    const val PREFIX = "mi_"
    private val RISE = intArrayOf(0, 2, 4, 7, 9, 12, 9, 7, 12, 4, 7, 9)
    private val SCALE = doubleArrayOf(523.25, 587.33, 659.26, 783.99, 880.0, 1046.5, 1174.66, 1318.51, 1567.98, 1760.0)
    private var lastLoad = 0L; private var lastBreak = 0L; private var loads = 0; private val last = HashMap<String, Int>(); private var wagon = 0
    private val tool = ToolLoop({ t, v -> Sfx.playEx("${PREFIX}tool_$t", v, 1f, 3, loop = true) }, { id, v, r -> Sfx.setStreamVolume(id, v); Sfx.setStreamRate(id, r) }, { Sfx.stopStream(it) })

    /** La porte s'ouvre : la dalle de pierre glisse, se cale, et la guitare s'ouvre vers le haut (scripts/make_mine_door_sounds.py, choisi à l'oreille par le propriétaire). */
    private const val OPEN = "way"

    /** L'affiche du départ : la pioche fend l'air, frappe, la paroi se fend puis s'écroule. */
    val DOWN: List<Pair<Float, () -> Unit>> = listOf(0.20f to { swish() }, MinePoster.HIT to { Sfx.play("mi_hard_1", 1f, 0.78f); Sfx.play("cu_stone_2", 0.9f, 0.72f) }, 0.56f to { Sfx.play("cu_stone_1", 0.8f, 0.66f) }, 0.70f to { Sfx.play("debris", 0.9f, 0.82f); Sfx.play("cu_stone_3", 0.8f, 0.6f) }, 0.98f to { Sfx.play("cu_stone_4", 0.6f, 0.56f) })
    private fun swish() { Sfx.play("sl_swoosh_2", 0.6f, 0.8f) }
    fun load() { Sfx.ready("sl_swoosh_2", "debris"); Sfx.prefer(PREFIX, "rl_wood", "rl_glass", "rl_metal", "rl_pearl", "vv_yahoo"); Sfx.ready("cu_stone_1", "cu_stone_2", "cu_stone_3", "cu_stone_4") }
    private fun rate(half: Int) = 2f.pow(half / 12f)
    private fun near() = 0.96f + 0.08f * Random.nextFloat()
    private fun play(key: String, volume: Float, rate: Float = 1f, priority: Int = 1) = Sfx.playEx(PREFIX + key, volume, rate, priority)
    /** Une prise parmi [takes], jamais deux fois de suite la même. */
    private fun take(family: String, takes: Int): Int { var n = 1 + Random.nextInt(takes); if (n == last[family]) n = n % takes + 1; last[family] = n; return n }
    private fun some(family: String, takes: Int, volume: Float, rate: Float, priority: Int = 1) = play("${family}_${take(family, takes)}", volume, rate, priority)
    private fun tone(family: String, volume: Float, rate: Float) = Sfx.playEx("rl_${family}_${take(family, 3)}", volume, rate.coerceIn(0.5f, 2f))
    fun note(k: Int, volume: Float = 0.4f, ms: Int = 260) = SoundEngine.playXylo(SCALE[k.coerceIn(0, SCALE.size - 1)], ms, volume)

    /** L'outil à cette image. */
    fun work(now: Long, dig: Boolean, gear: Int) = tool.follow(now, dig && !SoundEngine.muted && !SoundEngine.appPaused, gear)
    /** Plus rien ne tourne : pause, fin de partie, sortie. */
    fun hush() { tool.hush(); Sfx.stopStream(wagon); wagon = 0 }

    fun crack() { some("soft", 3, 0.20f, 1.45f + 0.20f * Random.nextFloat(), 0) }
    /** L'outil bute sur ce qui ne se casse pas : un choc sourd et bref, sans éclats ; sur la porte, le bois creux répond. */
    fun knock(door: Boolean) { if (door) some("cart", 3, 0.62f, 0.62f * near()) else if (Sfx.playEx("cu_stone_${take("dull", 4)}", 0.50f, 0.62f * near(), 1) == 0) some("cart", 3, 0.40f, 0.5f) }
    fun drop() { some("soft", 3, 0.42f, 0.74f * near()) }
    fun burst(now: Long, rock: Rock, streak: Int, times: Int) {
        val quick = now - lastBreak < 90; lastBreak = now; val up = RISE[streak % RISE.size]; val k = if (quick) 0.55f else 1f
        when (rock) {
            Rock.VEIN -> { val n = take("crystal", 2); play("crystal_$n", 0.36f * k, rate(up - 5 - 2 * (n - 1)), 2) }   // (la 2e prise est un ton plus haut)
            Rock.ORE -> play("nugget", 0.52f * k, rate(up - 5), 2)
            Rock.HARD -> if (!quick) some("hard", 2, 0.74f + 0.04f * times, near())
            else -> if (!quick) some("soft", 3, 0.56f + 0.04f * times, near())
        }
        tone(if (rock == Rock.VEIN) "glass" else if (rock == Rock.ORE) "metal" else "wood", (if (rock == Rock.VEIN || rock == Rock.ORE) 0.24f else 0.36f) * (if (quick) 0.7f else 1f), rate(up - if (rock == Rock.HARD) 12 else 5))
    }
    fun load(now: Long, kind: Int) {
        if (now - lastLoad < 55) return; if (now - lastLoad > 900) loads = 0; lastLoad = now; val r = rate(RISE[loads++ % RISE.size])
        some("cart", 3, 0.50f, 0.9f * r.coerceAtMost(1.5f), 0); if (kind == Piece.GOLD) tone("metal", 0.26f, r) else if (kind != Piece.STONE) tone("pearl", 0.30f, r)
    }
    fun streak(times: Int) { SoundEngine.playSweep(300.0 + 60 * times, 900.0 + 160 * times, 260, 0.24f); note(times + 2, 0.42f, 320); note(times + 4, 0.34f, 420) }

    /** Le wagonnet file vers la trémie, se vide, revient à vide (plus léger). */
    fun leave() { Sfx.stopStream(wagon); wagon = play("roll", 0.38f, 1f, 1) }
    fun tip() { Sfx.stopStream(wagon); wagon = 0; play("tip", 0.66f, near(), 2) }
    fun back() { Sfx.stopStream(wagon); wagon = play("roll", 0.20f, 1.14f, 0) }

    /** Un coffre s'ouvre (loquet, charnière, pluie de pierres), ou un os, un fossile sort de la roche. */
    fun found(chest: Boolean) { if ((if (chest) play("chest", 0.52f, 1f, 3) else play("found", 0.54f, 1f, 3)) == 0) SoundEngine.playTreasureBurst() }
    fun jewel(k: Int) { note(k % 10, 0.12f, 160) }
    /** Le [k]-ième morceau se pose dans la salle : un ton plus haut que le précédent. */
    fun lands(k: Int) { if (play("bone_${1 + k % 5}", 0.80f, 1f, 2) == 0) note(2 + k * 2, 0.45f, 420) }
    fun whole() { if (play("whole", 0.72f, 1f, 3) == 0) SoundEngine.playFanfare() }
    /** Tout est cassé : le cri de joie de Vroum, ramené au niveau de la mine. */
    fun clear() { if (!Sfx.play("vv_yahoo", 0.60f)) SoundEngine.playMagic() }
    fun opens() { if (play(OPEN, 0.92f, 1f, 3) == 0) SoundEngine.playExplosion(true) }
}
