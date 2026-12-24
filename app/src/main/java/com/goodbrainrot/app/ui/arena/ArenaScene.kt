package com.goodbrainrot.app.ui.arena

import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.mat
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

private const val TAU = 6.2831853f

/** Ce que l'écran montre au-dessus de la scène. */
internal enum class Phase { PET, INTRO, FIGHT, PARTY }

/** Un mot à afficher un instant : le pouvoir lancé (et par qui), un saut réussi… */
internal class Shout(val side: Int, val power: Power? = null, val timing: Timing = Timing.OK, val dodge: Boolean = false)

/**
 * Le rond des copains : le compagnon de l'enfant (au repos dans les menus, puis en match), le rival, le stade et son public.
 * La scène fait avancer le match ([ArenaSim]) et en montre chaque instant ; l'écran lit les valeurs volatiles.
 */
internal class ArenaScene(first: Buddy, growth: Int) : ToyScene("Arena") {
    // ------------------------------------------------------------------ échanges avec l'écran
    @Volatile var phase = Phase.PET; private set
    @Volatile var sim: ArenaSim? = null; private set
    /** Rire de chacun, tel que montré (0..1), énergie, anneau, danger : lus à chaque image par l'écran. */
    @Volatile var laughMe = 0f; @Volatile var laughFoe = 0f; @Volatile var energy = 0f; @Volatile var ring = -1f; @Volatile var danger = -1f; @Volatile var foeEnergy = 0f
    val shouts = ConcurrentLinkedQueue<Shout>()
    /** Le match est fini et la fête a assez duré : l'écran peut montrer les récompenses. */
    @Volatile var over = false; private set
    /** Bruits : posé par l'écran. */
    @Volatile var sound: (String, Float, Float) -> Unit = { _, _, _ -> }
    @Volatile var buzz: (Boolean) -> Unit = {}
    /** Menus : place du compagnon dans l'écran (décalage vertical, -1..1, et horizontal) et recul. */
    @Volatile var petX = 0f; @Volatile var petY = 0f; @Volatile var petZoom = 1f
    /** Match : décalage vertical du sujet, pour laisser la place aux boutons. */
    @Volatile var fightY = 0f
    /** Pour les captures : fige le rythme. */
    @Volatile var tempo = 1f
    override val plush get() = true
    override val brisk get() = true
    override val shadowSize get() = 1024

    private enum class Cmd { HOP, POWER, ACT, POKE, PET, TWIRL }
    private val inbox = ConcurrentLinkedQueue<Cmd>()
    fun hop() { inbox.add(Cmd.HOP) }
    fun power() { inbox.add(Cmd.POWER) }
    fun act() { inbox.add(Cmd.ACT) }
    fun poke() { inbox.add(Cmd.POKE) }
    fun twirl() { inbox.add(Cmd.TWIRL) }
    fun toPet() { ticket.incrementAndGet(); inbox.add(Cmd.PET) }

    private class Fight(val sim: ArenaSim, val foe: Toon, val ticket: Int)
    /** Change à chaque match demandé et à chaque retour au menu : un match fabriqué trop tard, dont plus personne ne veut, est jeté. */
    private val ticket = java.util.concurrent.atomic.AtomicInteger()
    @Volatile private var nextMe: Toon? = null
    @Volatile private var nextFight: Fight? = null
    @Volatile private var wanted: Pair<Buddy, Int> = first to growth
    private val maker = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "Arena-make").apply { isDaemon = true } }
    private val opened = java.util.concurrent.CountDownLatch(1); @Volatile private var built = false
    /** Les bruits partent d'un fil à eux : le système met parfois plusieurs millisecondes à les lancer. */
    private val ears = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "Arena-ears").apply { isDaemon = true } }
    fun close() { maker.shutdown(); ears.shutdown() }
    /** Change l'allure du compagnon (fabriquée en arrière-plan, la dernière demandée gagne). */
    fun dress(b: Buddy, growth: Int) { val w = b to growth; if (w == wanted) return; wanted = w; maker.execute { if (wanted == w) nextMe = Toon(b, growth) } }
    /** Prépare le match en arrière-plan, une fois le stade construit : « Jouer » se touche dès l'ouverture, les accessoires n'ont qu'un seul outil pour les deux. */
    fun fight(sim: ArenaSim, foe: Buddy, foeGrowth: Int) { val n = ticket.incrementAndGet(); maker.execute { val t = Toon(foe, foeGrowth); warm(t.all); opened.await(); if (!built) return@execute; show.prepare(sim.me.b.powers.map { it.first } + sim.foe.b.powers.map { it.first }); nextFight = Fight(sim, t, n) } }

    // ------------------------------------------------------------------ les personnages
    private lateinit var meToon: Toon; private var foeToon: Toon? = null
    val meRig = Rig(-1); val foeRig = Rig(1)
    fun toonOf(f: Fighter) = if (f.side < 0) meToon else foeToon!!
    val show = ArenaShow(this)

    // ------------------------------------------------------------------ le décor
    private lateinit var floorM: SMesh; private lateinit var standsM: List<SMesh>; private lateinit var wallM: SMesh; private lateinit var skyM: SMesh; private lateinit var cushM: SMesh; private lateinit var crowdM: List<SMesh>
    private lateinit var fanM: List<SMesh>; private lateinit var flagM: SMesh; private lateinit var starM: SMesh; private lateinit var heartM: SMesh; private lateinit var noteM: SMesh; private lateinit var zedM: SMesh; private lateinit var ballM: SMesh
    private val m = FloatArray(16)

    init { load() }

    private fun take(b: MB, block: () -> Unit): SMesh { b.clear(); block(); return b.build() }

    override fun build() { try { stadium(); built = true } finally { opened.countDown() } }
    private fun stadium() {
        val b = MB(); val w = wanted
        meToon = Toon(w.first, w.second)
        scenery(b)
        starM = take(b) { b.mat(0.9f, 0.12f) { b.paint(rgb(0xFFCB2E)); b.puffy(0.30f, 50, 6, starEdge(1f)) } }
        heartM = take(b) { b.mat(0.9f, 0.05f) { b.paint(rgb(0xFF4F7F)); b.puffy(0.34f, 48, 7, heartEdge(1f)) } }
        noteM = take(b) { b.mat(0.8f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.push(); b.translate(-0.25f, -0.62f, 0f); b.rotate(22f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.36f, 0.26f, 0.2f, 12, 16); b.pop(); b.rope(floatArrayOf(0.06f, -0.6f, 0f, 0.06f, 0.1f, 0f, 0.06f, 0.85f, 0f), 0.085f, 0.085f, 10, 2); b.rope(floatArrayOf(0.06f, 0.85f, 0f, 0.40f, 0.62f, 0f, 0.46f, 0.22f, 0f), 0.11f, 0.05f, 10, 4) } }
        zedM = take(b) { b.mat(0.6f) { b.paint(rgb(0xBFD2FF)); b.rope(floatArrayOf(-0.6f, 0.7f, 0f, 0.6f, 0.7f, 0f), 0.16f, 0.16f, 10, 2); b.rope(floatArrayOf(0.6f, 0.7f, 0f, -0.6f, -0.7f, 0f), 0.16f, 0.16f, 10, 2); b.rope(floatArrayOf(-0.6f, -0.7f, 0f, 0.6f, -0.7f, 0f), 0.16f, 0.16f, 10, 2) } }
        ballM = take(b) { b.mat(0.55f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.pebble(0f, 0f, 0f, 1f, 1f, 1f, 12, 16, 2f) } }
        show.build(b)
    }

    /** Bande cylindrique entre deux points de profil, de l'angle [a0] à [a1] (0 = vers la caméra, π = au fond). */
    private fun band(b: MB, r0: Float, y0: Float, r1: Float, y1: Float, a0: Float, a1: Float, n: Int, nr: Float, ny: Float, color: ((Float, Float) -> Unit)? = null) {
        val rows = 4; val cols = n + 1; val p = FloatArray(rows * cols * 3); val ref = FloatArray(p.size); val uv = FloatArray(rows * cols * 2); val cl = if (color != null) FloatArray(rows * cols * 4) else null
        for (i in 0 until rows) for (j in 0 until cols) { val t = floatArrayOf(0f, 0.12f, 0.88f, 1f)[i]; val u = j / n.toFloat(); val a = a0 + (a1 - a0) * u; val r = r0 + (r1 - r0) * t; val k = i * cols + j
            p[k * 3] = sin(a) * r; p[k * 3 + 1] = y0 + (y1 - y0) * t; p[k * 3 + 2] = cos(a) * r; ref[k * 3] = sin(a) * nr; ref[k * 3 + 1] = ny; ref[k * 3 + 2] = cos(a) * nr
            if (cl != null) { color!!(u, t); cl[k * 4] = b.cr; cl[k * 4 + 1] = b.cg; cl[k * 4 + 2] = b.cb; cl[k * 4 + 3] = b.ca } }
        b.grid(rows, cols, p, uv, ref, cl, false)
    }

    private fun scenery(b: MB) {
        val pi = PI.toFloat(); val white = floatArrayOf(1f, 1f, 1f); val cream = rgb(0xFBEFD9)
        // le rond : tapis de feutrine miel cousu de gros fil, ligne crème, étoile au centre, bourrelet brique
        floorM = take(b) {
            val rings = floatArrayOf(0f, 0.3f, 0.6f, 0.9f, 1.2f, 1.5f, 1.8f, 1.93f, 1.95f, 2.03f, 2.05f, 2.2f, 2.45f, 2.6f)
            val cols = 97; val p = FloatArray(rings.size * cols * 3); val ref = FloatArray(p.size) { if (it % 3 == 1) 1f else 0f }; val uv = FloatArray(rings.size * cols * 2) { if (it % 2 == 0) 0.45f else 0f }; val cl = FloatArray(rings.size * cols * 4)
            val y = rgb(0xE0A95C); val y2 = rgb(0xD79C4E)
            for (i in rings.indices) for (j in 0 until cols) { val a = j * TAU / 96f; val r = rings[i]; val k = i * cols + j; p[k * 3] = sin(a) * r; p[k * 3 + 2] = cos(a) * r
                val c = if (i == 8 || i == 9) cream else if ((j / 8) % 2 == 0 && r < 1.93f) y else y2; for (q in 0..2) cl[k * 4 + q] = c[q]; cl[k * 4 + 3] = 1f }
            b.grid(rings.size, cols, p, uv, ref, cl, true)
            b.mat(0.6f) { b.push(); b.translate(0f, 0.004f, 0f); b.rotate(-90f, 1f, 0f, 0f); b.paint(cream); b.puffy(0.006f, 60, 4, starEdge(0.62f, 0.55f)); b.pop() }
            b.mat(0.7f) { val n = 144; val seg = 12; val pp = FloatArray((n + 1) * (seg + 1) * 3); val rr = FloatArray(pp.size); val c2 = FloatArray((n + 1) * (seg + 1) * 4); val coral = rgb(0xCF5B45)
                for (i in 0..n) for (j in 0..seg) { val a = i * TAU / n; val e = j * TAU / seg; val k = i * (seg + 1) + j; val puff = 0.15f * (0.88f + 0.12f * abs(sin(i * pi / 9f)).coerceAtLeast(0.25f)); val r = 2.68f + cos(e) * puff
                    pp[k * 3] = sin(a) * r; pp[k * 3 + 1] = 0.03f + sin(e) * puff; pp[k * 3 + 2] = cos(a) * r; rr[k * 3] = sin(a) * cos(e); rr[k * 3 + 1] = sin(e); rr[k * 3 + 2] = cos(a) * cos(e)
                    val c = if ((i / 9) % 2 == 0) coral else cream; for (q in 0..2) c2[k * 4 + q] = c[q]; c2[k * 4 + 3] = 0.75f + 0.25f * max(0f, sin(e)) }
                b.grid(n + 1, seg + 1, pp, FloatArray((n + 1) * (seg + 1) * 2), rr, c2, true) }
            b.mat(0.2f) { b.paint(rgb(0x59619A), 0.9f, 0.75f); band(b, 2.6f, -0.12f, 13f, -0.12f, 0f, TAU, 48, 0f, 1f) }
        }
        // les coussins où l'on atterrit
        cushM = take(b) { val r = Random(4); val cs = listOf(0xCF8495, 0x74A6C4, 0xE2B763, 0x88B99A, 0x9E89C4, 0xD9966A).map { rgb(it.toLong()) }
            for (row in 0..1) for (i in 0 until 26) { val a = (i + row * 0.5f) * TAU / 26f; if (cos(a) > 0.55f) continue; val rr = 3.10f + row * 0.52f
                b.push(); b.translate(sin(a) * rr, 0.06f + 0.03f * r.nextFloat(), cos(a) * rr); b.rotate(Math.toDegrees(a.toDouble()).toFloat() + r.nextInt(40) - 20, 0f, 1f, 0f); b.rotate(r.nextInt(20) - 10f, 1f, 0f, 0f)
                b.mat(0.3f) { b.paint(cs[(i * 5 + row * 3) % 6]); b.pebble(0f, 0f, 0f, 0.42f, 0.17f, 0.31f, 12, 20, 3f) }; b.pop() } }
        // les gradins : cinq marches bleu nuit tout autour, ouverts du côté de la caméra
        val tiers = listOf(0x8F9BC9, 0x8391C1, 0x7787B8, 0x6B7CAF, 0x6071A6).map { rgb(it.toLong()) }
        val a0 = 1.02f; val a1 = TAU - 1.02f
        standsM = listOf(take(b) { b.mat(0.42f) {
            for (i in 0..4) { val r = R0 + i * DR; val y = Y0 + i * DY; b.paint(tiers[i]); band(b, r, y - DY - (if (i == 0) 0.4f else 0f), r, y, a0, a1, 96, -1f, 0f) { u, t -> val panel = if (((u * 96f).toInt() / 3) % 2 == 0) 1f else 0.93f; b.paint(tiers[i], panel, 0.55f + 0.45f * t) }
                b.paint(tiers[i], 1.05f); band(b, r, y, r + DR, y, a0, a1, 96, 0f, 1f) { _, t -> b.paint(tiers[i], 1.06f, 1f - 0.5f * sstep(0.5f, 1f, t)) } } } })
        wallM = take(b) {
            val rw = R0 + 5 * DR; val yw = Y0 + 4 * DY
            b.mat(0.42f) { band(b, rw, yw, rw, yw + 2.6f, a0, a1, 120, -1f, 0f) { _, t -> b.paintMix(rgb(0x55649C), rgb(0x7382B8), t) }; b.paint(rgb(0xF0DDBE))
                val n = 120; for (y in floatArrayOf(yw + 0.12f, yw + 2.6f)) { val seg = 8; val p = FloatArray((n + 1) * (seg + 1) * 3); val ref = FloatArray(p.size); for (i in 0..n) for (j in 0..seg) { val a = a0 + (a1 - a0) * i / n; val e = j * TAU / seg; val k = (i * (seg + 1) + j) * 3; val r = rw + cos(e) * 0.14f; p[k] = sin(a) * r; p[k + 1] = y + sin(e) * 0.14f; p[k + 2] = cos(a) * r; ref[k] = sin(a) * cos(e); ref[k + 1] = sin(e); ref[k + 2] = cos(a) * cos(e) }; b.grid(n + 1, seg + 1, p, FloatArray((n + 1) * (seg + 1) * 2), ref, null, true) } }
            for (i in 0 until 21) { val a = a0 + (a1 - a0) * (i + 0.5f) / 21f; b.push(); b.translate(sin(a) * (rw - 0.03f), yw + 1.15f, cos(a) * (rw - 0.03f)); b.rotate(Math.toDegrees(a.toDouble()).toFloat() + 180f, 0f, 1f, 0f)
                b.mat(0.3f) { b.paint(rgb(0xF0DDBE)); b.puffy(0.05f, 40, 4) { u -> arch(u, 0.52f, 0.86f) }; b.push(); b.translate(0f, -0.02f, 0.03f); b.paint(if (i % 2 == 0) rgb(0xFFD08C) else rgb(0xF9BE7C)); b.mat(0f, 0.30f) { b.puffy(0.04f, 40, 4) { u -> arch(u, 0.40f, 0.72f) } }; b.pop() }; b.pop() }
        }
        flagM = take(b) { b.mat(0.4f) { b.paint(rgb(0xFFF3E6)); b.rope(floatArrayOf(0f, 0f, 0f, 0f, 0.6f, 0f, 0f, 1.25f, 0f), 0.035f, 0.03f, 8, 2); b.paint(rgb(0xFFCB2E)); b.pebble(0f, 1.28f, 0f, 0.07f, 0.07f, 0.07f, 8, 10)
            b.paint(white); val rows = 5; val cols = 13; val p = FloatArray(rows * cols * 3); val ref = FloatArray(p.size) { if (it % 3 == 2) 1f else 0f }; val cl = FloatArray(rows * cols * 4) { 1f }; for (i in 0 until rows) for (j in 0 until cols) { val u = j / 12f; val v = i / 4f - 0.5f; val k = i * cols + j; p[k * 3] = 0.03f + u * 0.8f; p[k * 3 + 1] = 0.98f + v * 0.46f * (1f - 0.75f * u); cl[k * 4 + 3] = u }; b.grid(rows, cols, p, FloatArray(rows * cols * 2), ref, cl, false) } }
        // le ciel et ses nuages ronds (éclairé à plat)
        skyM = take(b) { val rows = 14; val cols = 40; val base = b.nv
            for (i in 0 until rows) for (j in 0 until cols) { val e = -0.15f + 1.5f * i / (rows - 1); val a = j * TAU / (cols - 1); val t = sstep(0f, 0.9f, e); val c0 = rgb(0xFFD9B4); val c1 = rgb(0x7C93CF); b.paintMix(c0, c1, t); b.vtx(sin(a) * cos(e) * 46f, sin(e) * 46f, cos(a) * cos(e) * 46f, 0f, 1f, 0f, 0f, 0f) }
            for (i in 0 until rows - 1) for (j in 0 until cols - 1) { val k = base + i * cols + j; b.tri(k, k + 1, k + cols + 1); b.tri(k, k + cols + 1, k + cols) }
            val r = Random(9); for (i in 0 until 13) { val a = pi + (i - 6) * 0.27f + r.nextFloat() * 0.1f; val h = 7f + (i * 5 % 7) * 1.9f; val d = 34f; val s = 0.8f + r.nextFloat() * 0.6f
                b.push(); b.translate(sin(a) * d, h, cos(a) * d); b.rotate(Math.toDegrees(a.toDouble()).toFloat(), 0f, 1f, 0f); b.mat(0f) { b.paint(rgb(0xFFEBDC)); for ((x, y, q) in listOf(Triple(-1.7f, -0.1f, 0.8f), Triple(-0.7f, 0.35f, 1.15f), Triple(0.6f, 0.5f, 1.3f), Triple(1.8f, 0f, 0.9f), Triple(0f, -0.25f, 1f))) b.pebble(x * s, y * s, 0f, q * s, q * s * 0.8f, q * s * 0.6f, 10, 14, 2f) }; b.pop() } }
        // le public : des haricots de toutes les couleurs, en quatre groupes qui sautent chacun à son tour
        val beans = listOf(0xD88A88, 0xE4B976, 0x86B9A2, 0x86A6D8, 0xAA95D2, 0xDCA0B8, 0xAFC287, 0xDC9E78).map { rgb(it.toLong()) }; val rnd = Random(21)
        class Seat(val a: Float, val r: Float, val y: Float); val seats = ArrayList<Seat>()
        for (i in 0..4) { val r = R0 + i * DR + 0.42f; val step = 0.60f / r; var a = pi - 1.42f + rnd.nextFloat() * step; while (a < pi + 1.42f) { if (rnd.nextFloat() > 0.08f) seats.add(Seat(a + (rnd.nextFloat() - 0.5f) * 0.12f / r, r, Y0 + i * DY)); a += step } }
        crowdM = List(4) { g -> take(b) { for ((k, s) in seats.withIndex()) if ((k * 7 + k / 5) % 4 == g) { b.push(); b.translate(sin(s.a) * s.r, s.y, cos(s.a) * s.r); b.rotate(Math.toDegrees(s.a.toDouble()).toFloat() + 180f, 0f, 1f, 0f); bean(b, beans[rnd.nextInt(8)], 0.85f + 0.3f * rnd.nextFloat(), rnd.nextInt(3), if (s.r < R0 + 1.5f * DR) 1.7f else if (s.r < R0 + 2.5f * DR) 1.3f else 1f); b.pop() } } }
        fanM = List(5) { g -> take(b) { bean(b, beans[(g * 3 + 1) % 8], 1f, g % 3, 2.2f) } }
    }
    private fun arch(u: Float, w: Float, h: Float): Pair<Float, Float> { val a = u * TAU; val x = cos(a); val y = sin(a); return if (y >= 0f) x * w to y * w + (h - w) else (x * 1.35f).coerceIn(-1f, 1f) * w to -h * min(1f, abs(y) * 1.6f) }

    /** Un spectateur : haricot, deux yeux, un sourire, parfois les bras en l'air. */
    private fun bean(b: MB, c: FloatArray, s: Float, arms: Int, fine: Float) {
        val ink = rgb(0x231A2A); fun n(k: Int) = (k * fine).toInt()
        b.mat(0.6f) { b.paint(c); b.pebble(0f, 0.30f * s, 0f, 0.20f * s, 0.31f * s, 0.18f * s, n(9), n(12), 2.3f, 0.12f)
            if (arms > 0) for (k in intArrayOf(-1, 1)) { if (arms == 1 && k == 1) continue; b.push(); b.translate(k * 0.19f * s, 0.40f * s, 0.02f); b.rotate(-k * 28f, 0f, 0f, 1f); b.pebble(0f, 0.09f * s, 0f, 0.045f * s, 0.12f * s, 0.045f * s, n(6), n(7)); b.pop() } }
        b.mat(1f) { b.paint(ink); for (k in intArrayOf(-1, 1)) b.pebble(k * 0.065f * s, 0.42f * s, 0.158f * s, 0.024f * s, 0.034f * s, 0.014f * s, n(5), n(6)); b.paint(rgb(0x8A2036)); b.pebble(0f, 0.325f * s, 0.170f * s, 0.045f * s, 0.030f * s, 0.012f * s, n(5), n(7)) }
    }

    // ================================================================== une image
    private var speed = 1f; private var slow = 1f; private var slowLeft = 0f; private var carry = 0f
    private var shake = 0f; private var cheer = 0f; private var intro = 0f; private var party = 0f; private var petT = 0f; private var mix = 0f
    private var trick = 0; private var trickT = 9f; private var idle = 0f
    private var focusX = 0f; private var focusY = 0.8f; private var zoom = 1f; private var landed = false; private var landedFoe = false; private var bounce = 0
    private val rnd = Random(77)
    private var camD = 6f; private var camA = 0f

    fun snd(k: String, v: Float = 1f, r: Float = 1f) { try { ears.execute { sound(k, v, r) } } catch (_: java.util.concurrent.RejectedExecutionException) {} }
    fun jolt(k: Float) { shake = max(shake, k) }
    fun slowmo(k: Float, s: Float) { slow = k; slowLeft = s }
    fun roar(k: Float) { cheer = min(1.6f, cheer + k) }

    override fun frame(dt: Float) {
        nextMe?.let { meToon = it; nextMe = null; warm(it.all); if (phase == Phase.PET) { meRig.bump(-7f); trick = 1; trickT = 0f; puffs(0f, 0.1f, 0.2f, 8, 0.5f) } }
        // ([over] tombe avant que [sim] change : qui voit le nouveau match ne voit jamais la fin de l'ancien)
        nextFight?.let { nextFight = null; if (it.ticket != ticket.get()) return@let; over = false; sim = it.sim; foeToon = it.foe; phase = Phase.INTRO; intro = 0f; party = 0f; bounce = 0; landed = false; landedFoe = false; shouts.clear(); carry = 0f; slowLeft = 0f; show.reset(); laughMe = 0f; laughFoe = 0f; energy = 0f; foeEnergy = 0f; ring = -1f; danger = -1f }
        while (true) command(inbox.poll() ?: break)
        val real = dt * tempo
        slowLeft = max(0f, slowLeft - real); speed += ((if (slowLeft > 0f) slow else 1f) - speed) * (1f - exp(-real * 26f)); val d = real * speed
        shake *= exp(-dt * 7f); cheer += ((if (phase == Phase.PARTY) 1f else if (phase == Phase.PET) 0.12f else 0.32f) - cheer) * (1f - exp(-dt * 1.6f))
        light.balls.fill(0f)
        meRig.rest(clock); foeRig.rest(clock + 1.7f)
        when (phase) {
            Phase.PET -> pet(real)
            Phase.INTRO -> { opening(real); if (intro > 2.9f) phase = Phase.FIGHT }
            Phase.FIGHT -> { fighting(d); if (sim!!.done && sim!!.after > 0.2f) { phase = Phase.PARTY; party = 0f } }
            Phase.PARTY -> { party += real; fighting(d); if (party > 3.6f) over = true }
        }
        view(dt); lighting()
        val s = sim
        if (phase != Phase.PET && s != null) { show.draw(d, s); foeRig.solve(foeToon!!, d); foeRig.draw(this, foeToon!!); ball(3, foeRig) }
        meRig.solve(meToon, if (phase == Phase.PET) real else d); meRig.draw(this, meToon); ball(0, meRig)
        particles(d)
        scenery(dt)      // du plus proche au plus lointain : ce que les compagnons cachent n'est pas calculé
    }
    private fun ball(i: Int, r: Rig) { val b = light.balls; var k = i; if (i == 3) k = 2
        b[k * 4] = r.chest[0]; b[k * 4 + 1] = r.chest[1]; b[k * 4 + 2] = r.chest[2]; b[k * 4 + 3] = 0.30f * r.size; b[k * 4 + 4] = r.head[12]; b[k * 4 + 5] = r.head[13]; b[k * 4 + 6] = r.head[14]; b[k * 4 + 7] = 0.40f * r.size
        if (i == 3 && b[3] <= 0f) { for (q in 0..1) { b[q * 4 + 1] = -9f; b[q * 4 + 3] = 0.01f } } }

    private fun command(c: Cmd) {
        val s = sim
        when (c) {
            Cmd.POKE -> if (phase == Phase.PET && trickT > 0.5f) { trick = 1 + (trick + rnd.nextInt(3)) % 4; trickT = 0f; idle = 0f; snd("br_squeeze", 0.5f, 1.2f + rnd.nextFloat() * 0.3f) }
            Cmd.TWIRL -> { trick = 3; trickT = 0f }
            Cmd.PET -> { phase = Phase.PET; sim = null; foeToon = null; over = false; show.reset(); for (p in parts) p.life = 0f; trick = 1; trickT = 0f }
            else -> if (phase == Phase.FIGHT && s != null) when (c) { Cmd.HOP -> s.hop(); Cmd.POWER -> s.power(); else -> s.act() }
        }
    }

    // ------------------------------------------------------------------ dans les menus : il vit sa vie et répond au doigt
    private fun pet(dt: Float) {
        petT += dt; trickT += dt; idle += dt; val r = meRig; r.x = 0f; r.y = 0f; r.z = 0f; r.yaw = 0f
        r.gazeX = sin(petT * 0.7f) * 0.8f; r.headTurn = sin(petT * 0.7f) * 9f; r.mood = if (sin(petT * 0.5f) > 0.2f) Mood.GLAD else Mood.CALM
        if (idle > 5.5f) { idle = 0f; trick = 1 + rnd.nextInt(4); trickT = 0f }
        val t = trickT
        when (trick) {
            1 -> if (t < 0.9f) { hopOn(r, t, 0.12f, 0.62f, 0.42f); r.mood = Mood.LAUGH }                                             // saut de joie
            2 -> if (t < 1.5f) { r.mood = Mood.LAUGH; r.leanTo = -8f; r.squashTo = 1f + 0.06f * sin(t * 34f); r.headNod = -10f; r.ox = 0.16f; r.oy = 0.42f; r.oz = 0.34f; r.stepL = max(0f, sin(t * 17f)) * 0.5f }   // il se tord de rire
            3 -> if (t < 1.0f) { val k = sstep(0.1f, 0.8f, t); r.spin = 360f * k; r.y = 0.25f * sin(PI.toFloat() * k); r.hout = 80f; r.ha = 80f; r.hx = 0.62f; r.ox = 0.62f; r.oy = 0.6f; r.mood = Mood.GLAD; r.squashTo = 1f + 0.12f * sin(PI.toFloat() * k); r.quick = 24f }
            4 -> if (t < 1.4f) { r.ox = 0.50f; r.oy = 1.02f + 0.05f * sin(t * 16f); r.oz = 0.18f; r.rollTo = 5f * sin(t * 16f); r.headTilt = 8f; r.mood = Mood.GLAD }         // coucou
        }
    }
    /** Saut avec élan et réception, de [t0] pendant [d] secondes, haut de [h]. */
    fun hopOn(r: Rig, t: Float, t0: Float, d: Float, h: Float) {
        if (t < t0) r.squashTo = 0.78f
        else if (t < t0 + d) { val u = (t - t0) / d; r.y = h * 4f * u * (1f - u); r.squashTo = 1.16f - 0.10f * sin(PI.toFloat() * u); r.tuck = 0.8f * sin(PI.toFloat() * u); r.hy = 0.85f; r.oy = 0.85f; r.hx = 0.5f; r.ox = 0.5f }
        else if (t < t0 + d + 0.16f) { r.squashTo = 0.80f }
        r.quick = 24f
    }

    // ------------------------------------------------------------------ l'entrée : ils tombent du ciel et rebondissent
    private fun opening(dt: Float) {
        val was = intro; intro += dt
        drop(meRig, sim!!.me, intro - 0.15f, was - 0.15f); drop(foeRig, sim!!.foe, intro - 0.75f, was - 0.75f)
        if (was < 0.02f) { roar(0.8f); snd("vv_fanfare2", 0.55f) }
        if (intro > 1.9f) for (r in arrayOf(meRig, foeRig)) { val t = intro - 1.9f; r.mood = if (t < 0.55f) Mood.FIERCE else Mood.GLAD; r.hy = 0.95f; r.ha = -10f; r.hz = 0.2f; if (t in 0.05f..0.5f) { r.hy = 1.02f + 0.06f * sin(t * 30f) } }
        if (was < 2.45f && intro >= 2.45f) snd("vv_go", 0.8f)
    }
    private fun drop(r: Rig, f: Fighter, t: Float, was: Float) {
        r.x = f.side * MARK; r.z = 0f; r.yaw = -f.side * FACE
        if (t < 0f) { r.y = 9f; r.visible = false; return }
        r.visible = true
        val fall = 0.42f
        if (t < fall) { r.y = 6f * (1f - (t / fall) * (t / fall)); r.squashTo = 1.28f; r.mood = Mood.WOW; r.hy = 1.1f; r.oy = 1.1f; r.quick = 30f; r.flip = -360f * (1f - t / fall) }
        else { val u = t - fall; if (was < fall) { r.squash.v = 0.52f; r.squash.d = 0f; puffs(r.x, 0.06f, 0f, 14, 1.5f); snd("vv_land", 0.8f, if (f.side < 0) 1.1f else 0.85f); jolt(0.09f) }
            if (u in 0.12f..0.55f) { val k = (u - 0.12f) / 0.43f; r.y = 0.42f * 4f * k * (1f - k); r.tuck = 0.5f }; r.mood = Mood.GLAD }
    }

    // ------------------------------------------------------------------ le match
    private fun fighting(d: Float) {
        val s = sim!!
        carry += d; var n = 0
        while (carry >= ArenaSim.STEP && n < 6) { s.step(ArenaSim.STEP); carry -= ArenaSim.STEP; n++; while (true) hear(s, s.events.removeFirstOrNull() ?: break) }
        if (n == 6) carry = 0f
        pose(s, s.me, meRig, foeRig); pose(s, s.foe, foeRig, meRig)
        val k = 1f - exp(-d * 9f); laughMe += (s.me.laugh.coerceAtMost(1f) - laughMe) * k; laughFoe += (s.foe.laugh.coerceAtMost(1f) - laughFoe) * k
        energy = s.me.energy; foeEnergy = s.foe.energy; ring = if (s.done || s.me.ready < 0f || s.me.asked != null) -1f else s.ring(); danger = s.threat(s.me)
    }

    private fun hear(s: ArenaSim, e: ArenaEvent) {
        val r = if (e.side < 0) meRig else foeRig; val o = if (e.side < 0) foeRig else meRig; val mine = e.side < 0; val pitch = if (mine) 1.08f else 0.90f
        when (e.type) {
            Ev.WINDUP -> { snd("gz_swish_3", 0.28f, 0.7f * pitch) }
            Ev.SWING -> { snd("gz_swish", 0.7f, pitch); puffs(r.x, 0.05f, r.z, 5, 0.7f) }
            Ev.BONK -> { val x = (r.x + o.x) / 2f; snd("vv_bump", 0.7f, (1.15f + rnd.nextFloat() * 0.25f) * pitch); snd("br_squeeze", 0.35f, 1.25f * pitch); r.squash.v = 0.60f; r.squash.d = -2f; jolt(0.07f); stars(r.top[0], r.top[1] - 0.25f, r.top[2] + 0.2f, 5, 1.5f); puffs(x, 0.95f, 0.25f, 6, 1.0f); roar(0.12f); if (mine) buzz(false) }
            Ev.DODGE -> { snd("vv_jump", 0.7f, 1.2f); roar(0.45f); if (e.value > 0.5f) snd("vv_star", 0.5f, 1.1f); if (mine) { shouts.add(Shout(e.side, dodge = true)); buzz(true) }; stars(r.x, 0.2f, 0.3f, 4, 1.4f) }
            Ev.HOP -> { snd("vv_jump", 0.45f, 1.05f * pitch); puffs(r.x, 0.04f, r.z, 7, 0.9f) }
            Ev.LAND -> { r.squash.v = 0.70f; puffs(r.x, 0.04f, r.z, 7, 0.9f); snd("vv_land", 0.35f, 1.2f * pitch) }
            Ev.READY -> { if (mine) snd("vv_pick2", 0.6f, 1.1f); for (k in 0 until 8) glow(r.x + (rnd.nextFloat() - 0.5f) * 0.8f, rnd.nextFloat() * 0.6f, 0.2f, 0.10f, 1f, 0.85f, 0.4f, 0f, 1.3f, 0f, 0.7f) }
            Ev.CAST -> { shouts.add(Shout(e.side, e.power, e.timing)); show.start(s, if (mine) s.me else s.foe); snd("powerup", 0.45f, pitch); if (e.timing == Timing.PERFECT) { snd("vv_star", 0.7f); if (mine) buzz(true); for (k in 0 until 14) star(r.x, 0.9f, 0.1f, 0.085f, (rnd.nextFloat() - 0.5f) * 4f, 1f + rnd.nextFloat() * 3f, (rnd.nextFloat() - 0.3f) * 2f, 1f) } }
            Ev.POWER -> { roar(0.5f + 1.5f * e.value); if (mine) buzz(false) }
            Ev.OUT -> { slowmo(0.30f, 0.65f); jolt(0.16f); snd("gz_slowmo", 0.6f); snd("vv_applause", 0.75f); roar(1.6f); stars(r.x, 1f, 0.2f, 16, 3f); bounce = 0 }
            Ev.WAKE -> { snd("br_squeeze", 0.3f, 1.4f); r.bump(5f) }
            else -> {}
        }
    }

    /** La posture de chacun suit ce qui lui arrive dans le match. */
    private fun pose(s: ArenaSim, f: Fighter, r: Rig, o: Rig) {
        val t = f.t; val sd = f.side; val pi = PI.toFloat(); val other = s.other(f)
        r.x = sd * MARK + f.x; r.y = f.y; r.z = 0f; r.yaw = -sd * FACE; r.visible = true
        r.gazeX = -sd * 0.6f; r.gazeY = (o.y * 0.4f).coerceIn(-0.4f, 0.8f)
        // plus il rit, plus il se tortille
        val giggle = sstep(0.55f, 0.95f, f.laugh)
        when (f.act) {
            Act.READY -> { r.stepL = max(0f, sin(clock * 7f + sd)) * 0.35f; r.stepR = max(0f, -sin(clock * 7f + sd)) * 0.35f; r.rollTo = 3f * sin(clock * 7f + sd); r.mood = if (giggle > 0.5f) Mood.LAUGH else if (f.ready >= 0f) Mood.GLAD else Mood.CALM
                if (f.side < 0) { r.ha = -34f + 5f * sin(clock * 3.1f); r.hz = 0.10f; r.hy = 0.56f; r.hout = 20f }      // la mousse sur l'épaule : on voit le visage
                if (giggle > 0f) { r.squashTo = 1f + 0.05f * giggle * sin(clock * 30f); r.headNod = -6f * giggle }
                if (other.act == Act.WINDUP && f.side < 0) r.mood = Mood.WOW }
            Act.WINDUP -> { val k = (t / f.b.windup).coerceIn(0f, 1f); r.leanTo = -14f - 8f * k; r.twistTo = sd * 26f; r.squashTo = 0.90f - 0.10f * k; r.hx = 0.38f; r.hy = 1.02f; r.hz = -0.16f; r.ha = -48f - 22f * k + 5f * k * sin(t * 44f); r.ox = 0.34f; r.oy = 0.62f; r.oz = 0.36f; r.mood = Mood.FIERCE; r.quick = 11f; r.rollTo = 2.5f * k * sin(t * 40f); r.stepR = 0.4f * k }
            Act.STRIKE -> { val k = sstep(0f, 0.17f, t); r.leanTo = -20f + 48f * k; r.twistTo = sd * (26f - 60f * k); r.squashTo = if (t < 0.15f) 1.16f else 0.96f; r.hx = 0.40f - 0.26f * k; r.hy = 1.02f - 0.40f * k; r.hz = -0.16f + 0.70f * k; r.ha = -70f + 180f * k - (if (t > 0.2f) 40f * sstep(0.2f, 0.4f, t) else 0f); r.oz = -0.1f; r.ox = 0.5f; r.mood = if (t < 0.2f) Mood.FIERCE else Mood.GLAD; r.quick = 55f; r.stepL = 0.6f * (1f - k); if (t < 0.2f) trail(r) }
            Act.BACK -> { r.leanTo = 6f; r.mood = Mood.GLAD; r.ha = 60f; r.quick = 12f; r.y += 0.10f * sin(pi * (t / 0.34f).coerceIn(0f, 1f)) }
            Act.HOP -> { val u = (t / ArenaSim.HOPT).coerceIn(0f, 1f); r.squashTo = 1.20f - 0.18f * sin(pi * u); r.tuck = sin(pi * u); r.hy = 0.95f; r.oy = 0.95f; r.hx = 0.55f; r.ox = 0.55f; r.ha = 60f; r.hout = 40f; r.mood = if (f.saved) Mood.LAUGH else Mood.GLAD; r.quick = 26f; if (f.saved) r.spin = -sd * 360f * sstep(0.25f, 1f, u) }
            Act.LAND -> { r.squashTo = 0.84f; r.mood = if (f.idle >= 2) Mood.OUCH else Mood.CALM; if (f.idle >= 2) { r.leanTo = 18f; r.headNod = 12f; r.hy = 0.34f; r.oy = 0.34f } }
            Act.HIT -> { val k = 1f - (t / 0.46f).coerceIn(0f, 1f); r.leanTo = -20f * k; r.headNod = -16f * k; r.hy = 0.80f; r.oy = 0.80f; r.hx = 0.58f; r.ox = 0.58f; r.mood = if (t < 0.16f) Mood.OUCH else Mood.LAUGH; r.quick = 30f; r.y += 0.16f * sin(pi * (t / 0.4f).coerceIn(0f, 1f)); r.rollTo = sd * -10f * k * sin(t * 26f) }
            Act.TUMBLE -> { // il a frappé dans le vide : roulade, puis assis, un peu sonné
                val k = sstep(0f, 0.55f, t); r.flip = 360f * k; r.y += 0.34f * sin(pi * k); r.tuck = 1f; r.squashTo = if (k < 1f) 0.90f else 0.82f; r.mood = if (t < 0.55f) Mood.WOW else Mood.DIZZY; r.ha = 80f; r.quick = 24f; if (t > 0.55f) { r.rollTo = 9f * sin(t * 11f); r.headTilt = 14f * sin(t * 9f); if (t < 0.58f) puffs(r.x, 0.05f, 0f, 3, 0.8f) } }
            Act.CAST, Act.TAKEN -> { r.mood = Mood.GLAD }
            Act.HELD -> show.held(f, r, t)
            Act.CHEER -> party(r, t, sd)
            Act.OUT -> outside(r, f, t)
        }
        if (f.act == Act.CAST && s.done && t > f.cast.dur * 0.85f) party(r, t - f.cast.dur * 0.85f, sd)
    }
    private fun party(r: Rig, t: Float, sd: Int) {
        r.yaw = -sd * FACE * (1f - sstep(0.1f, 0.6f, t)); val u = (t / 0.56f) % 1f; r.y = 0.46f * 4f * u * (1f - u); r.squashTo = if (u < 0.12f || u > 0.9f) 0.80f else 1.10f; r.tuck = 0.7f * sin(PI.toFloat() * u); r.mood = Mood.LAUGH
        r.hy = 1.05f; r.oy = 1.05f; r.hx = 0.46f; r.ox = 0.46f; r.ha = 12f * sin(t * 12f); r.hout = 26f; r.quick = 24f; if ((t / 0.56f).toInt() % 3 == 2) r.spin = 360f * sstep(0.05f, 0.95f, u); r.gazeX = 0f
        r.x += (0f - r.x) * sstep(0.2f, 1.4f, t) * 0.55f; r.z += 0.35f * sstep(0.2f, 1.4f, t)
    }
    /** Il s'envole en riant, rebondit deux fois et finit dans les coussins, au fond. */
    private fun outside(r: Rig, f: Fighter, t: Float) {
        val sd = f.side; val x0 = sd * MARK + f.x; val x1 = sd * 0.62f; val z1 = -3.15f
        val seg = floatArrayOf(0f, 0.62f, 1.08f, 1.42f); val hs = floatArrayOf(1.7f, 1.0f, 0.55f)
        r.mood = Mood.LAUGH; r.hy = 0.95f; r.oy = 0.95f; r.hx = 0.6f; r.ox = 0.6f; r.quick = 20f; r.armed = t < 0.25f; r.gazeX = 0f
        if (t < seg[3]) { val i = if (t < seg[1]) 0 else if (t < seg[2]) 1 else 2; val u = (t - seg[i]) / (seg[i + 1] - seg[i]); val k = t / seg[3]
            r.x = x0 + (x1 - x0) * k + sd * 0.55f * sin(PI.toFloat() * k); r.z = z1 * k; r.y = hs[i] * 4f * u * (1f - u) + 0.12f * k; r.flip = -(360f * (i + u)); r.squashTo = if (u < 0.12f) 0.62f else 1.14f; r.tuck = 1f; r.yaw = -sd * 30f
            if (i > bounce - 0 && i > 0) { bounce = i; snd("vv_jump", 0.6f, 0.9f + 0.2f * i); snd("br_squeeze", 0.35f, 1f + 0.2f * i); puffs(r.x, 0.1f, r.z, 10, 1.2f); r.squash.v = 0.55f }
        } else { if (bounce < 3) { bounce = 3; snd("vv_thud", 0.6f, 1.2f); puffs(x1, 0.3f, z1, 14, 1.4f); r.squash.v = 0.5f }
            val q = t - seg[3]; r.x = x1; r.z = z1; r.y = 0.12f + 0.10f * abs(sin(q * 6f)); r.yaw = 0f; r.tuck = 0.9f; r.spread = 0.06f; r.leanTo = -8f; r.rollTo = 9f * sin(q * 6f); r.squashTo = 0.92f + 0.06f * sin(q * 24f); if (q > 1.1f) { r.oy = 1.05f; r.ox = 0.52f + 0.08f * sin(q * 13f); r.mood = if (sin(q * 1.8f) > -0.2f) Mood.LAUGH else Mood.GLAD } }
    }

    // ------------------------------------------------------------------ caméra et lumière
    private fun view(dt: Float) {
        val asp = viewW.toFloat() / max(1, viewH); val target = if (phase == Phase.PET) 0f else 1f; mix += (target - mix) * (1f - exp(-dt * 3.2f)); val k = sstep(0f, 1f, mix)
        val fov = 36f; val th = tan(Math.toRadians(fov / 2.0)).toFloat()
        // match : les deux tiennent dans la largeur, on suit l'action de près
        val s = sim; var fx = 0f; var fy = 0.86f; var z = 1f
        if (s != null) { fx = (meRig.x + foeRig.x) * 0.5f * 0.6f; val hi = max(meRig.y, foeRig.y).coerceAtMost(2f); fy += hi * (if (asp > 1f) 0.62f else 0.16f); if (phase == Phase.PARTY) { val w = if (s.won) meRig else foeRig; val q = sstep(0.9f, 2.0f, party); val l = if (s.won) foeRig else meRig; fx = (w.x + (l.x - w.x) * 0.36f) * q; z = 1.02f; fy = 1.02f } else { val gap = abs(meRig.x - foeRig.x); z = 0.93f + 0.07f * sstep(0.9f, 1.4f, gap) + 0.22f * sstep(1.45f, 2.1f, max(meRig.size, foeRig.size)); if (phase == Phase.INTRO) z = 1.12f - 0.12f * sstep(0f, 2.2f, intro) } }
        z *= show.wide
        // un numéro très haut : on recule juste assez pour le contenir, sans lâcher le sol
        if (show.tall > 0f && k > 0.9f) { val h = max(1.70f / asp, 1.58f) * z; if (show.tall > fy + h * (1f - fightY)) { val low = 0.86f - 1.58f * (1f + fightY); val hh = (show.tall - low) / 2f; if (hh > h) z *= hh / h; fy = show.tall - max(hh, h) * (1f - fightY) } }
        focusX += (fx - focusX) * (1f - exp(-dt * 4f)); focusY += (fy - focusY) * (1f - exp(-dt * 4f)); zoom += (z - zoom) * (1f - exp(-dt * 5f))
        val dF = max(1.70f / (th * asp), 1.58f / th) * zoom
        val dP = max(0.98f / (th * asp), 1.05f / th) * petZoom
        val d = dP + (dF - dP) * k; camD = d
        val a = (0.05f * sin(clock * 0.23f)) * k - 0.16f * k + 0.10f * sin(clock * 0.31f) * (1f - k) + (if (phase == Phase.INTRO) -0.5f * (1f - sstep(0f, 2.4f, intro)) else 0f); camA = a
        val sx = shake * sin(clock * 71f); val sy = shake * sin(clock * 83f + 1f)
        val tx = focusX * k; val ty = 0.80f + (focusY - 0.80f) * k; val el = 0.13f + 0.05f * k
        val sh = (petY * (1f - k) + fightY * k); val hx = petX * (1f - k)
        val ca = cos(a); val sa = sin(a); val off = -hx * d * th * asp                      // le compagnon se range d'un côté quand le menu occupe l'autre
        camera(tx + off * ca + sa * cos(el) * d + sx * ca, ty + sin(el) * d + sy, ca * cos(el) * d - off * sa, tx + off * ca + sx * 0.5f, ty + sy * 0.5f, -off * sa, fov, 0.4f, 90f, -sh)
        light.focusNear = d - 1.7f; light.focusFar = d + 1.9f + 1.4f * k; light.blurNear = 0.55f; light.blurFar = 0.16f
    }
    private fun lighting() {
        // fin d'après-midi : le soleil, chaud et bas, tombe sur le rond ; le ciel, plus frais, remplit les ombres
        val l = light; l.set(l.keyDir, -0.55f, 0.74f, 0.56f); l.set(l.keyCol, 3.15f, 2.52f, 1.86f); l.set(l.sky, 0.56f, 0.62f, 0.84f); l.set(l.ground, 0.44f, 0.33f, 0.32f); l.set(l.rim, 0.20f, 0.18f, 0.18f); l.set(l.fog, 0.62f, 0.52f, 0.56f); l.fogK = 0.010f; l.fogStart = 11f; l.expo = 0.60f
        l.grade[0] = 0.45f; l.grade[1] = 0.30f; l.grade[2] = 1.04f; l.spotCol.fill(0f); l.set(l.fade, 0.99f, 0.86f, 0.74f); stageLight = 0.50f
        val dim = show.dim; if (dim > 0f) { val q = 1f - 0.62f * dim; for (i in 0..2) { l.keyCol[i] *= q; l.sky[i] *= q * (if (i == 2) 1.1f else 0.92f); l.ground[i] *= q } }
        show.lights(l)
        shadowBox(0f, 0.7f, -0.6f, 3.9f)
    }

    private fun fans() {
        // les spectateurs du premier rang, flous, tout en bas
        if (mix > 0.3f) { val hw = camD * 0.36f; val th = tan(Math.toRadians(18.0)).toFloat(); val asp = viewW.toFloat() / viewH; val dd = hw; val hh = dd * th
            for (i in 0..4) { val x = (i - 2) * hh * asp * 0.52f; val s = hh * 0.62f; val p = abs(sin(clock * (4.6f + 2f * cheer) + i * 1.3f)) * 0.22f * min(1.2f, cheer) * hh
                val fx = -view[2]; val fy = -view[6]; val fz = -view[10]; val y = -hh * 1.62f + p + (1f - sstep(0.3f, 1f, mix)) * -hh
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, eye[0] + fx * dd + right[0] * x + up[0] * (y - fightY * hh), eye[1] + fy * dd + right[1] * x + up[1] * (y - fightY * hh), eye[2] + fz * dd + right[2] * x + up[2] * (y - fightY * hh))
                Matrix.rotateM(m, 0, Math.toDegrees(camA.toDouble()).toFloat() + 180f, 0f, 1f, 0f); Matrix.scaleM(m, 0, s, s, s); put(fanM[i], m, 0.5f, false, false).let { it.kind = 5f; it.closed = true } } }
    }
    private fun scenery(dt: Float) {
        fans()
        put(floorM, IDENT, 0.2f, false, false).kind = 6f; put(cushM, IDENT, 0.4f, true, false).let { it.kind = 5f; it.closed = true }
        for ((g, c) in crowdM.withIndex()) { Matrix.setIdentityM(m, 0); val p = clock * (5.2f + 2.4f * cheer) + g * 1.7f; Matrix.translateM(m, 0, 0f, abs(sin(p)) * 0.17f * min(1.3f, cheer), 0f); put(c, m, 0.4f, false, false).let { it.kind = 5f; it.closed = true } }
        for (s in standsM) put(s, IDENT, 0.3f, false, false).kind = 5f; put(wallM, IDENT, 0.3f, false, false).kind = 5f
        val cs = FLAGS; for (i in 0 until 9) { val a = PI.toFloat() + (i - 4) * 0.33f; val r = R0 + 5 * DR; Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, sin(a) * r, Y0 + 4 * DY + 2.6f, cos(a) * r); val it = put(flagM, m, 0.4f, false, false); val c = cs[i % 5]; for (q in 0..2) it.tint[q] = c[q]; it.wave[0] = 0.09f; it.wave[1] = 7f; it.wave[2] = clock * -6f + i; it.wave[3] = 1f; it.twoSided = true }
        put(skyM, IDENT, 0f, false, false).kind = 7f
        if (phase == Phase.PARTY && party < 3f && rnd.nextFloat() < dt * 46f) confetti()
    }

    // ================================================================== particules
    internal class Part { var kind = 0; var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var life = 0f; var span = 1f; var s = 0f; var r = 1f; var g = 1f; var b = 1f; var rot = 0f; var spin = 0f; var fall = 0f; var drag = 0f; var grow = 0f; var floor = true }
    private val parts = Array(190) { Part() }; private var nextP = 0
    fun part(kind: Int, x: Float, y: Float, z: Float, s: Float, vx: Float, vy: Float, vz: Float, span: Float, fall: Float = 0f, drag: Float = 0f, r: Float = 1f, g: Float = 1f, b: Float = 1f): Part {
        val p = parts[nextP]; nextP = (nextP + 1) % parts.size; p.kind = kind; p.x = x; p.y = y; p.z = z; p.s = s; p.vx = vx; p.vy = vy; p.vz = vz; p.life = span; p.span = span; p.fall = fall; p.drag = drag; p.r = r; p.g = g; p.b = b; p.rot = rnd.nextFloat() * TAU; p.spin = (rnd.nextFloat() - 0.5f) * 9f; p.grow = 0f; p.floor = true; return p
    }
    fun rf(a: Float, b: Float) = a + (b - a) * rnd.nextFloat()
    fun puffs(x: Float, y: Float, z: Float, n: Int, v: Float) { for (i in 0 until n) { val a = i * TAU / n + rnd.nextFloat(); part(PUFF, x + cos(a) * 0.12f, y + 0.05f, z + sin(a) * 0.12f, rf(0.10f, 0.17f), cos(a) * v * rf(0.6f, 1.1f), rf(0.1f, 0.5f), sin(a) * v * 0.7f, rf(0.4f, 0.7f), 0f, 4f, 1f, 0.97f, 0.92f).grow = 0.35f } }
    fun star(x: Float, y: Float, z: Float, s: Float, vx: Float, vy: Float, vz: Float, span: Float) { part(STAR, x, y, z, s, vx, vy, vz, span, 7f, 0.6f) }
    fun stars(x: Float, y: Float, z: Float, n: Int, v: Float) { for (i in 0 until n) { val a = (i + rnd.nextFloat()) * TAU / n; star(x, y, z, rf(0.055f, 0.10f), cos(a) * v, 1.2f + rnd.nextFloat() * v, sin(a) * v * 0.5f + 0.3f, rf(0.6f, 1f)) } }
    fun hearts(x: Float, y: Float, z: Float, n: Int) { for (i in 0 until n) part(HEART, x + rf(-0.35f, 0.35f), y, z + rf(-0.1f, 0.3f), rf(0.06f, 0.12f), rf(-0.4f, 0.4f), rf(0.7f, 1.5f), 0.1f, rf(0.9f, 1.5f), 0f, 0.5f) }
    fun glow(x: Float, y: Float, z: Float, s: Float, r: Float, g: Float, b: Float, vx: Float, vy: Float, vz: Float, span: Float) { part(GLOW, x, y, z, s, vx, vy, vz, span, 0f, 0f, r, g, b).floor = false }
    private fun confetti() { val c = FLAGS[rnd.nextInt(5)]; part(PAPER, rf(-1.7f, 1.7f), 3.3f, rf(-1.4f, 1.2f), rf(0.035f, 0.055f), rf(-0.3f, 0.3f), -0.5f, 0f, 3.2f, 0.9f, 1.4f, c[0], c[1], c[2]) }
    private fun trail(r: Rig) { part(PUFF, r.tip[0], r.tip[1], r.tip[2], 0.13f, 0f, 0f, 0f, 0.22f) }

    private fun particles(d: Float) {
        for (p in parts) { if (p.life <= 0f) continue
            p.life -= d; if (p.life <= 0f) continue
            val q = exp(-p.drag * d); p.vx *= q; p.vz *= q; p.vy = p.vy * q - p.fall * d; p.x += p.vx * d; p.y += p.vy * d; p.z += p.vz * d; p.rot += p.spin * d
            if (p.floor && p.y < p.s * 0.6f && p.vy < 0f && p.x * p.x + p.z * p.z < 7f) { p.y = p.s * 0.6f; p.vy *= -0.55f; p.vx *= 0.7f; p.vz *= 0.7f; if (p.kind == PAPER) { p.vy = 0f; p.spin = 0f } }
            val mesh = when (p.kind) { STAR -> starM; HEART -> heartM; NOTE -> noteM; ZED -> zedM; FOAM -> ballM; else -> null } ?: continue
            val k = min(1f, p.life / p.span * 4f) * min(1f, (p.span - p.life) * 14f); val s = p.s * k
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p.x, p.y, p.z)
            if (p.kind == STAR) { Matrix.rotateM(m, 0, p.rot * 57f, 0f, 1f, 0f); Matrix.rotateM(m, 0, p.rot * 20f, 0f, 0f, 1f) } else Matrix.rotateM(m, 0, 14f * sin(p.rot), 0f, 0f, 1f)
            Matrix.scaleM(m, 0, s, s, s); val it = put(mesh, m, 0.4f, p.kind == FOAM, false); it.tint[0] = p.r; it.tint[1] = p.g; it.tint[2] = p.b }
    }

    override fun glow() {
        for (p in parts) { if (p.life <= 0f) continue; val u = p.life / p.span
            when (p.kind) {
                PUFF -> sprite(p.x, p.y, p.z, p.s * (1f + p.grow * (1f - u) * 4f), p.r, p.g, p.b, 0.62f * u, 1f)
                GLOW -> sprite(p.x, p.y, p.z, p.s, p.r, p.g, p.b, min(1f, u * 2f), 2f)
                PAPER, PETAL -> { val c = cos(p.rot); val n = sin(p.rot); val f = cos(p.rot * 1.7f); val s = p.s * min(1f, u * 6f); solid.quad(p.x, p.y, p.z, c * s, n * s * 0.4f, n * s, -n * s * f * 0.7f, c * s * 0.6f, s * f * 0.7f, -n * 0.4f, 0.8f, 0.4f, 0f, 0f, 1f, 1f, p.r, p.g, p.b, 1f, if (p.kind == PETAL) 4f else 0f) } } }
        drawFx()
    }
    /** Petite étoile qui tourne autour d'une tête étourdie. */
    fun halo(x: Float, y: Float, z: Float, s: Float, a: Float) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, y, z); Matrix.rotateM(m, 0, a * 80f, 0f, 1f, 0f); Matrix.scaleM(m, 0, s, s, s); put(starM, m, 0.4f, false, false) }
    fun time() = clock

    companion object {
        const val MARK = 0.78f; const val FACE = 56f
        const val R0 = 4.3f; const val DR = 0.80f; const val Y0 = 0.35f; const val DY = 0.52f
        const val PUFF = 1; const val STAR = 2; const val HEART = 3; const val NOTE = 4; const val PAPER = 5; const val PETAL = 6; const val GLOW = 7; const val FOAM = 8; const val ZED = 9
        val FLAGS = listOf(rgb(0xFF5F6D), rgb(0xFFC93C), rgb(0x3FBFA5), rgb(0x4C8BF5), rgb(0xB074F0))
    }
}
