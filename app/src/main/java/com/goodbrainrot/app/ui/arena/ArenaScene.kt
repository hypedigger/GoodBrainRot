package com.goodbrainrot.app.ui.arena

import android.opengl.GLES20
import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.ToyProg
import com.goodbrainrot.app.ui.toy.ToyScene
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
/** Hauteur du plus grand objet tenu à bout de bras. */
private const val HELD = 2.14f

/** Ce que l'écran montre au-dessus de la scène. */
internal enum class Phase { PET, INTRO, FIGHT, PARTY }

/** Un mot à afficher un instant : le pouvoir lancé (et par qui), un saut réussi… */
internal class Shout(val side: Int, val power: Power? = null, val timing: Timing = Timing.OK, val dodge: Boolean = false)

/**
 * Le rond des copains : le compagnon de l'enfant (au repos dans les menus, puis en match), le rival, le stade et son public.
 * La scène fait avancer le match ([ArenaSim]) et en montre chaque instant ; l'écran lit les valeurs volatiles.
 */
internal class ArenaScene(first: Buddy, growth: Int, private val picture: (String) -> com.goodbrainrot.app.ui.garden.STex? = { null }) : ToyScene("Arena") {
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
    /** Part de l'écran prise en haut par les jauges : ce qui se joue reste dessous. */
    @Volatile var roof = 0f
    /** De même pour la barre du haut (retour, titre, bourse), hors des matchs. */
    @Volatile var bar = 0f
    /** Écran debout, à la fin : où commencent les récompenses (part de l'écran, depuis le haut) ; le vainqueur danse au-dessus. 0 : rien. */
    @Volatile var sill = 0f
    /** Pour les captures : fige le rythme. */
    @Volatile var tempo = 1f
    override val matter get() = ForestShaders.WILD_FS
    override val sources get() = Beasts.SOURCES + listOf(ForestShaders.FAR_VS to ForestShaders.FAR_FS, ForestShaders.peltVs(false) to ForestShaders.HIDE_FS)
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

    private class Fight(val sim: ArenaSim, val foe: Beast, val ticket: Int, val place: Int)
    /** Change à chaque match demandé et à chaque retour au menu : un match fabriqué trop tard, dont plus personne ne veut, est jeté. */
    private val ticket = java.util.concurrent.atomic.AtomicInteger()
    @Volatile private var nextMe: Beast? = null
    @Volatile private var nextFight: Fight? = null
    @Volatile private var wanted: Pair<Buddy, Int> = first to growth
    private val maker = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "Arena-make").apply { isDaemon = true } }
    private val opened = java.util.concurrent.CountDownLatch(1); @Volatile private var built = false
    /** Les bruits partent d'un fil à eux : le système met parfois plusieurs millisecondes à les lancer. */
    private val ears = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "Arena-ears").apply { isDaemon = true } }
    fun close() { maker.shutdown(); ears.shutdown() }
    /** Change l'allure du compagnon (fabriquée en arrière-plan, la dernière demandée gagne). */
    fun dress(b: Buddy, growth: Int) { val w = b to growth; if (w == wanted) return; wanted = w; maker.execute { if (wanted == w) nextMe = Beast(b, growth) } }
    /** Prépare le match en arrière-plan, une fois le stade construit : « Jouer » se touche dès l'ouverture, les accessoires n'ont qu'un seul outil pour les deux. */
    fun fight(sim: ArenaSim, foe: Buddy, foeGrowth: Int, place: Int = CLEARING) { val n = ticket.incrementAndGet(); maker.execute { val t = Beast(foe, foeGrowth); warm(t.all); opened.await(); if (!built) return@execute; if (place == GARDEN && dusk == null) { dusk = Backdrop(picture, "arena_jardin", floatArrayOf(0.70f, 0.70f)); clearing.lanterns() }; show.prepare(sim.me.b.powers.map { it.first } + sim.foe.b.powers.map { it.first }); nextFight = Fight(sim, t, n, place) } }

    // ------------------------------------------------------------------ les personnages
    private lateinit var meBeast: Beast; private var foeBeast: Beast? = null
    val sight = Sight(); val meRig = Rig(-1).also { it.sight = sight }; val foeRig = Rig(1).also { it.sight = sight }
    fun toonOf(f: Fighter) = if (f.side < 0) meBeast else foeBeast!!
    val show = ArenaShow(this)

    // ------------------------------------------------------------------ le décor
    val beasts = Beasts(); private lateinit var clearing: Clearing; private lateinit var grain: Grain; private var far: Backdrop? = null; @Volatile private var dusk: Backdrop? = null
    /** Où l'on joue : la clairière dorée, ou le jardin aux lanternes à la nuit tombante. Un voile sombre d'un instant couvre le passage. */
    private var place = CLEARING; private var veil = 0f
    private fun go(p: Int) { if (p != place) { place = p; veil = 1f } }
    private lateinit var starM: SMesh; private lateinit var heartM: SMesh; private lateinit var noteM: SMesh; private lateinit var zedM: SMesh; private lateinit var ballM: SMesh
    private val m = FloatArray(16)

    init { load() }

    private fun take(b: MB, block: () -> Unit): SMesh { b.clear(); block(); return b.build() }

    override fun build() { try { forest(); built = true } finally { opened.countDown() }; try { maker.execute { gather() } } catch (_: java.util.concurrent.RejectedExecutionException) {} }
    private fun forest() {
        val aside = Thread({ grain = Grain(); far = Backdrop(picture, "arena_clairiere", floatArrayOf(0.74f, 0.70f)) }, "Arena-grain"); aside.start()
        val b = MB(); val w = wanted
        meBeast = Beast(w.first, w.second)
        clearing = Clearing(b)
        starM = take(b) { b.wild(LEAF, 0.35f, 0.10f) { b.paint(rgb(0xE6AE38)); b.puffy(0.30f, 50, 6, starEdge(1f)) } }
        heartM = take(b) { b.wild(LEAF, 0.15f, 0.05f) { b.paint(rgb(0xD4506A)); b.puffy(0.34f, 48, 7, heartEdge(1f)) } }
        noteM = take(b) { b.wild(SMOOTH, 0.10f, 0.06f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.push(); b.translate(-0.25f, -0.62f, 0f); b.rotate(22f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.36f, 0.26f, 0.2f, 12, 16); b.pop(); b.rope(floatArrayOf(0.06f, -0.6f, 0f, 0.06f, 0.1f, 0f, 0.06f, 0.85f, 0f), 0.085f, 0.085f, 10, 2); b.rope(floatArrayOf(0.06f, 0.85f, 0f, 0.40f, 0.62f, 0f, 0.46f, 0.22f, 0f), 0.11f, 0.05f, 10, 4) } }
        zedM = take(b) { b.wild(SMOOTH, 0.10f, 0.12f) { b.paint(rgb(0xBFD2FF)); b.rope(floatArrayOf(-0.6f, 0.7f, 0f, 0.6f, 0.7f, 0f), 0.16f, 0.16f, 10, 2); b.rope(floatArrayOf(0.6f, 0.7f, 0f, -0.6f, -0.7f, 0f), 0.16f, 0.16f, 10, 2); b.rope(floatArrayOf(-0.6f, -0.7f, 0f, 0.6f, -0.7f, 0f), 0.16f, 0.16f, 10, 2) } }
        ballM = take(b) { b.wild(SMOOTH, 0.30f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.pebble(0f, 0f, 0f, 1f, 1f, 1f, 12, 16, 2f) } }
        show.build(b); aside.join()
    }

    // ================================================================== une image
    private var carry = 0f
    private var shake = 0f; private var cheer = 0f; private var intro = 0f; private var party = 0f; private var petT = 0f; private var mix = 0f
    private var trick = 0; private var trickT = 9f; private var idle = 0f
    private var focusX = 0f; private var focusY = 0.8f; private var zoom = 1f; private var landed = false; private var landedFoe = false; private var bounce = 0
    private val rnd = Random(77)
    private var camD = 6f; private var camA = 0f

    fun snd(k: String, v: Float = 1f, r: Float = 1f) { if (!ARENA_SOUNDS_NEW) try { ears.execute { sound(k, v, r) } } catch (_: java.util.concurrent.RejectedExecutionException) {} }
    fun jolt(k: Float) { shake = max(shake, k) }
    fun kind(sd: Int) = (if (sd < 0) meBeast else foeBeast)?.look?.kind ?: Kind.TUFT
    /** Les pas entendus : où en était chaque patte à l'image d'avant (gauche, droite de chacun). */
    private val feet = BooleanArray(4); private val rolled = BooleanArray(2)
    private fun paw(sd: Int, i: Int, down: Boolean, v: Float = 1f) { val j = (if (sd < 0) 0 else 2) + i; if (down && !feet[j]) { val k = kind(sd); ArenaSound.say { step(it, sd, k, v) } }; feet[j] = down }
    fun roar(k: Float) { cheer = min(1.6f, cheer + k) }

    /** Les curieux : trois petits habitants de la forêt, à moitié cachés, suivent le match des yeux. Fabriqués après l'ouverture, ils sortent la tête un par un. */
    private class Onlooker(val b: Beast, val x: Float, val y: Float, val z: Float, val size: Float) { val r = Rig(-1); var up = 0f; var hop = 9f }
    private val crowd = java.util.concurrent.CopyOnWriteArrayList<Onlooker>()
    /** Montre les curieux ; ils s'en vont les premiers sur un téléphone qui peine. */
    @Volatile private var watched = true
    private fun gather() { for ((i, q) in listOf(floatArrayOf(-1.32f, -0.10f, -3.45f, 0.46f), floatArrayOf(1.42f, -0.12f, -3.55f, 0.50f), floatArrayOf(1.80f, 2.42f, -4.55f, 0.52f)).withIndex()) { if (maker.isShutdown) return; val kind = arrayOf(Kind.SPROUT, Kind.CREST, Kind.CYCLO)[i]; val b = Beast(Buddy(kind, arrayOf(1, 0, 1)[i], Hat.NONE, Foam.NOODLE), -1, 0.62f); warm(listOf(b.mesh)); crowd.add(Onlooker(b, q[0], q[1], q[2], q[3])) } }
    private fun onlookers(d: Float) {
        if (!watched) return
        for ((i, o) in crowd.withIndex()) { val r = o.r; if (i == 2 && place == GARDEN) continue; r.rest(clock * 0.8f + i * 2.1f); o.up = min(1f, o.up + d * 0.9f); o.hop += d
            if (o.hop > 0.5f && cheer > 0.6f && rnd.nextFloat() < d * 1.6f) o.hop = 0f
            val u = o.up - 1f; val rise = 1f + 2.0f * u * u * u + 1.0f * u * u; val perch = i == 2
            r.armed = false; r.size = o.size * (if (perch) rise.coerceAtLeast(0.02f) else 1f); r.x = o.x; r.z = o.z; r.y = o.y - (if (perch) 0f else (1f - rise) * 0.8f) + (if (o.hop < 0.35f) 0.16f * sin(PI.toFloat() * o.hop / 0.35f) else 0f)
            val tx = if (phase == Phase.PET) meRig.x else (meRig.x + foeRig.x) * 0.5f + 0.5f * sin(clock * 0.7f + i * 2f); r.yaw = Math.toDegrees(kotlin.math.atan2(tx - o.x, 0.3f - o.z).toDouble()).toFloat() * 0.7f; r.headTurn = 14f * sin(clock * 0.5f + i * 1.7f); r.headTilt = 9f * sin(clock * 0.37f + i); r.headNod = if (perch) 16f else 0f
            r.gazeY = if (perch) -0.5f else 0f; r.hx = 0.24f; r.ox = 0.24f; r.hy = 0.50f; r.oy = 0.50f; r.hz = 0.28f; r.oz = 0.28f; r.mood = if (cheer > 0.6f) Mood.LAUGH else if (shake > 0.05f) Mood.WOW else Mood.GLAD
            r.solve(o.b, max(1e-4f, d)); beasts.add(r, o.b, SHADE, 1f, 0.45f) }
    }
    private val SHADE = floatArrayOf(0.66f, 0.70f, 0.72f)
    override fun frame(dt: Float) {
        nextMe?.let { meBeast = it; nextMe = null; warm(it.all); if (phase == Phase.PET) { meRig.bump(-7f); trick = 1; trickT = 0f; puffs(0f, 0.1f, 0.2f, 8, 0.5f) } }
        // ([over] tombe avant que [sim] change : qui voit le nouveau match ne voit jamais la fin de l'ancien)
        nextFight?.let { nextFight = null; if (it.ticket != ticket.get()) return@let; over = false; sim = it.sim; foeBeast = it.foe; go(it.place); phase = Phase.INTRO; intro = 0f; party = 0f; bounce = 0; landed = false; landedFoe = false; shouts.clear(); carry = 0f; show.reset(); laughMe = 0f; laughFoe = 0f; energy = 0f; foeEnergy = 0f; ring = -1f; danger = -1f }
        while (true) command(inbox.poll() ?: break)
        val d = dt * tempo; ArenaSound.air.let { it.place = place; it.dim = show.dim; it.match = phase != Phase.PET }; ArenaSound.frame()
        shake *= exp(-dt * 7f); cheer += ((if (phase == Phase.PARTY) 1f else if (phase == Phase.PET) 0.12f else 0.32f) - cheer) * (1f - exp(-dt * 1.6f))
        light.balls.fill(0f); beasts.clear()
        meRig.rest(clock); foeRig.rest(clock + 1.7f)
        when (phase) {
            Phase.PET -> pet(d)
            Phase.INTRO -> { opening(d); if (intro > 2.9f) phase = Phase.FIGHT }
            Phase.FIGHT -> { fighting(d); if (sim!!.done && sim!!.after > 0.2f) { phase = Phase.PARTY; party = 0f } }
            Phase.PARTY -> { party += d; fighting(d); if (party > 3.6f) over = true }
        }
        veil = max(0f, veil - dt * 1.7f); view(dt); lighting()
        val s = sim
        if (phase != Phase.PET && s != null) { show.draw(d, s); foeRig.solve(foeBeast!!, d); foeRig.draw(this, foeBeast!!); ball(3, foeRig) }
        meRig.solve(meBeast, d); meRig.draw(this, meBeast); ball(0, meRig)
        particles(d)
        onlookers(d); scenery(dt)      // du plus proche au plus lointain : ce que les compagnons cachent n'est pas calculé
    }
    private fun ball(i: Int, r: Rig) { val b = light.balls; var k = i; if (i == 3) k = 2
        b[k * 4] = r.chest[0]; b[k * 4 + 1] = r.chest[1]; b[k * 4 + 2] = r.chest[2]; b[k * 4 + 3] = r.trunkR; b[k * 4 + 4] = r.skull[0]; b[k * 4 + 5] = r.skull[1]; b[k * 4 + 6] = r.skull[2]; b[k * 4 + 7] = r.skullR
        if (i == 3 && b[3] <= 0f) { for (q in 0..1) { b[q * 4 + 1] = -9f; b[q * 4 + 3] = 0.01f } } }

    private fun command(c: Cmd) {
        val s = sim
        when (c) {
            Cmd.POKE -> if (phase == Phase.PET && trickT > 0.5f) { trick = 1 + (trick + rnd.nextInt(3)) % 4; trickT = 0f; idle = 0f; snd("br_squeeze", 0.5f, 1.2f + rnd.nextFloat() * 0.3f); val k = kind(-1); ArenaSound.say { poke(it, k) } }
            Cmd.TWIRL -> { trick = 3; trickT = 0f; ArenaSound.say { twirl(it) } }
            Cmd.PET -> { go(CLEARING); phase = Phase.PET; sim = null; foeBeast = null; over = false; show.reset(); for (p in parts) p.life = 0f; trick = 1; trickT = 0f }
            else -> if (phase == Phase.FIGHT && s != null) when (c) { Cmd.HOP -> s.hop(); Cmd.POWER -> s.power(); else -> s.act() }
        }
    }

    // ------------------------------------------------------------------ dans les menus : il vit sa vie et répond au doigt
    private fun pet(dt: Float) {
        petT += dt; trickT += dt; idle += dt; val r = meRig; r.x = 0f; r.y = 0f; r.z = 0f; r.yaw = 0f
        r.gazeX = sin(petT * 0.7f) * 0.8f; r.headTurn = sin(petT * 0.7f) * 9f; r.mood = if (sin(petT * 0.5f) > 0.2f) Mood.GLAD else Mood.CALM
        if (meBeast?.look?.kind == Kind.CLOUD) { r.hy -= 0.15f; r.oy -= 0.17f; r.hx -= 0.05f; r.ox -= 0.06f; r.hz += 0.06f; r.oz += 0.06f }      // la laine écarte les bras : l'agneau les tient plus bas
        if (idle > 5.5f) { idle = 0f; trick = 1 + rnd.nextInt(4); trickT = 0f }
        val t = trickT; val was = t - dt
        if (trick == 1) { val k = kind(-1); if (was < 0.12f && t >= 0.12f) ArenaSound.say { hop(it, -1, 0.7f) }; if (was < 0.74f && t >= 0.74f) ArenaSound.say { land(it, -1, k, 0.7f) } }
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
        if (was < 0.02f) { roar(0.8f); snd("vv_fanfare2", 0.55f); ArenaSound.say { call(it) } }
        if (intro > 1.9f) for (r in arrayOf(meRig, foeRig)) { val t = intro - 1.9f; r.mood = if (t < 0.55f) Mood.FIERCE else Mood.GLAD; r.hy = 0.95f; r.ha = -10f; r.hz = 0.2f; if (t in 0.05f..0.5f) { r.hy = 1.02f + 0.06f * sin(t * 30f) } }
        if (was < 2.45f && intro >= 2.45f) { snd("vv_go", 0.8f); ArenaSound.say { go(it) } }
    }
    private fun drop(r: Rig, f: Fighter, t: Float, was: Float) {
        r.x = f.side * MARK; r.z = 0f; r.yaw = -f.side * FACE
        if (t < 0f) { r.y = 9f; r.visible = false; return }
        r.visible = true
        val fall = 0.42f
        if (t < fall) { r.y = 6f * (1f - (t / fall) * (t / fall)); r.squashTo = 1.28f; r.mood = Mood.WOW; r.hy = 1.1f; r.oy = 1.1f; r.quick = 30f; r.flip = -360f * (1f - t / fall) }
        else { val u = t - fall; if (was < fall) { r.squash.v = 0.52f; r.squash.d = 0f; puffs(r.x, 0.06f, 0f, 14, 1.5f); snd("vv_land", 0.8f, if (f.side < 0) 1.1f else 0.85f); jolt(0.09f); val k = kind(f.side); ArenaSound.say { fall(it, f.side, k) } }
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
        if (ARENA_SOUNDS_NEW) { val a = kind(-1); val b = kind(1); ArenaSound.say { event(it, e, a, b) } }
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
            Ev.OUT -> { jolt(0.16f); snd("vv_applause", 0.75f); roar(1.6f); stars(r.x, 1f, 0.2f, 16, 3f); bounce = 0 }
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
        if (ARENA_SOUNDS_NEW) { val i = if (sd < 0) 0 else 1; val down = f.act == Act.TUMBLE; if (down && !rolled[i]) ArenaSound.say { tumble(it, sd) }; rolled[i] = down }
        when (f.act) {
            Act.READY -> { stance(r, sd); r.mood = if (giggle > 0.5f) Mood.LAUGH else if (f.ready >= 0f) Mood.GLAD else Mood.CALM
                // ce qu'il tient reste levé, à l'écart des visages
                if (f.side < 0) { r.ha = -8f + 6f * sin(clock * 2.1f); r.hz = -0.06f; r.hx = 0.41f; r.hy = 0.76f + 0.02f * sin(clock * 3.1f); r.hout = 6f } else { r.ha = -8f + 6f * sin(clock * 1.9f); r.hz = -0.08f; r.hx = 0.39f; r.hy = 0.76f + 0.02f * sin(clock * 2.7f); r.hout = -6f }
                if (giggle > 0f) { r.squashTo = 1f + 0.05f * giggle * sin(clock * 30f); r.headNod = -6f * giggle }
                if (other.act == Act.WINDUP && f.side < 0) r.mood = Mood.WOW }
            Act.WINDUP -> { val k = (t / f.b.windup).coerceIn(0f, 1f); r.leanTo = -14f - 8f * k; r.twistTo = sd * 26f; r.squashTo = 0.90f - 0.10f * k; r.hx = 0.38f; r.hy = 1.02f; r.hz = -0.16f; r.ha = -48f - 22f * k + 5f * k * sin(t * 44f); r.ox = 0.34f; r.oy = 0.62f; r.oz = 0.36f; r.mood = Mood.FIERCE; r.quick = 11f; r.rollTo = 2.5f * k * sin(t * 40f); r.stepR = 0.4f * k }
            Act.STRIKE -> { val k = sstep(0f, 0.17f, t); r.leanTo = -20f + 48f * k; r.twistTo = sd * (26f - 60f * k); r.squashTo = if (t < 0.15f) 1.16f else 0.96f; r.hx = 0.40f - 0.26f * k; r.hy = 1.02f - 0.40f * k; r.hz = -0.16f + 0.70f * k; r.ha = -70f + 180f * k - (if (t > 0.2f) 40f * sstep(0.2f, 0.4f, t) else 0f); r.oz = -0.1f; r.ox = 0.5f; r.mood = if (t < 0.2f) Mood.FIERCE else Mood.GLAD; r.quick = 55f; r.stepL = 0.6f * (1f - k); if (t < 0.2f) { r.polite = 0f; trail(r) } }
            Act.BACK -> { r.leanTo = 6f; r.mood = Mood.GLAD; r.ha = 60f; r.quick = 12f; r.y += 0.10f * sin(pi * (t / 0.34f).coerceIn(0f, 1f)) }
            Act.HOP -> { val u = (t / ArenaSim.HOPT).coerceIn(0f, 1f); r.squashTo = 1.20f - 0.18f * sin(pi * u); r.tuck = sin(pi * u); r.hy = 0.80f; r.oy = 0.95f; r.hx = 0.55f; r.ox = 0.55f; r.ha = 20f; r.hout = 40f; r.mood = if (f.saved) Mood.LAUGH else Mood.GLAD; r.quick = 26f; if (f.saved) r.spin = -sd * 360f * sstep(0.25f, 1f, u) }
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
    /** En garde : les lourds, bas sur leurs pattes, passent d'un pied sur l'autre ; les légers sautillent sur la pointe. */
    private fun stance(r: Rig, sd: Int) {
        val kind = (if (r === meRig) meBeast else foeBeast)?.look?.kind; val light = kind == Kind.FLOP || kind == Kind.CREST || kind == Kind.PRANCE || kind == Kind.ASTRO || kind == Kind.DROP
        val b = sin(clock * (if (light) 2.6f else 2.9f) + sd * 1.3f)
        if (light) { val u = (clock * 1.55f + 0.3f * sd + 1f) % 1f; val w = sin(PI.toFloat() * min(1f, u / 0.68f)); val up = w * w; r.bob = 0.080f * up; r.tuck = 0.22f * up; r.heels = 0.9f; r.crouch = 0.045f * (1f - up); r.spread = 0.045f; r.stagger = 0.07f; r.shift = 0.02f * b; r.leanTo = 9f; r.squashTo = 1f + 0.05f * up - 0.05f * sstep(0.62f, 0.72f, u) * sstep(0.95f, 0.75f, u); r.rollTo = 3f * b; paw(sd, 0, u > 0.66f)
            r.ox = 0.56f + 0.02f * b; r.oy = 0.62f + 0.10f * up; r.oz = 0.10f }
        else { r.spread = 0.085f; r.stagger = 0.075f; r.crouch = 0.055f + 0.012f * abs(b); r.shift = 0.060f * b; r.leanTo = 7f; r.rollTo = -4f * b; r.twistTo = 5f * sin(clock * 1.45f); r.stepL = max(0f, -b - 0.55f) * 0.7f; r.stepR = max(0f, b - 0.55f) * 0.7f; paw(sd, 0, b > -0.55f); paw(sd, 1, b < 0.55f)
            r.ox = 0.58f; r.oy = 0.60f + 0.05f * b; r.oz = 0.14f }
        r.headTilt = 4f * sin(clock * 1.1f + sd)
    }
    private fun party(r: Rig, t: Float, sd: Int) {
        r.yaw = -sd * FACE * (1f - sstep(0.1f, 0.6f, t)); val u = (t / 0.56f) % 1f; r.y = 0.46f * 4f * u * (1f - u); r.squashTo = if (u < 0.12f || u > 0.9f) 0.80f else 1.10f; r.tuck = 0.7f * sin(PI.toFloat() * u); r.mood = Mood.LAUGH
        r.hy = 1.05f; r.oy = 1.05f; r.hx = 0.46f; r.ox = 0.46f; r.ha = 12f * sin(t * 12f); r.hout = 26f; r.quick = 24f; if ((t / 0.56f).toInt() % 3 == 2) r.spin = 360f * sstep(0.05f, 0.95f, u); r.gazeX = 0f; paw(sd, 0, u < 0.12f, 1.25f)
        r.x += (0f - r.x) * sstep(0.2f, 1.4f, t) * 0.55f; r.z += 0.35f * sstep(0.2f, 1.4f, t)
    }
    /** Il s'envole en riant, rebondit deux fois et finit dans les coussins, au fond. */
    private fun outside(r: Rig, f: Fighter, t: Float) {
        val sd = f.side; val x0 = sd * MARK + f.x; val x1 = sd * (if (viewW > viewH && sd < 0) 1.22f else 0.62f); val z1 = -3.15f      // couché, la caméra se décale : le nôtre reste à découvert
        val seg = floatArrayOf(0f, 0.62f, 1.08f, 1.42f); val hs = floatArrayOf(1.7f, 1.0f, 0.55f)
        r.mood = Mood.LAUGH; r.hy = 0.95f; r.oy = 0.95f; r.hx = 0.6f; r.ox = 0.6f; r.quick = 20f; r.armed = t < 0.25f; r.gazeX = 0f
        if (t < seg[3]) { val i = if (t < seg[1]) 0 else if (t < seg[2]) 1 else 2; val u = (t - seg[i]) / (seg[i + 1] - seg[i]); val k = t / seg[3]
            r.x = x0 + (x1 - x0) * k + sd * 0.55f * sin(PI.toFloat() * k); r.z = z1 * k; r.y = hs[i] * 4f * u * (1f - u) + 0.12f * k; r.flip = -(360f * (i + u)); r.squashTo = if (u < 0.12f) 0.62f else 1.14f; r.tuck = 1f; r.yaw = -sd * 30f
            if (i > bounce - 0 && i > 0) { bounce = i; snd("vv_jump", 0.6f, 0.9f + 0.2f * i); snd("br_squeeze", 0.35f, 1f + 0.2f * i); kind(sd).let { k -> ArenaSound.say { outside(it, sd, i, k) } }; puffs(r.x, 0.1f, r.z, 10, 1.2f); r.squash.v = 0.55f }
        } else { if (bounce < 3) { bounce = 3; snd("vv_thud", 0.6f, 1.2f); kind(sd).let { k -> ArenaSound.say { outside(it, sd, 3, k) } }; puffs(x1, 0.3f, z1, 14, 1.4f); r.squash.v = 0.5f }
            val q = t - seg[3]; r.x = x1; r.z = z1; r.y = 0.12f + 0.10f * abs(sin(q * 6f)); r.yaw = 0f; r.tuck = 0.9f; r.spread = 0.06f; r.leanTo = -8f; r.rollTo = 9f * sin(q * 6f); r.squashTo = 0.92f + 0.06f * sin(q * 24f); if (q > 1.1f) { r.oy = 1.05f; r.ox = 0.52f + 0.08f * sin(q * 13f); r.mood = if (sin(q * 1.8f) > -0.2f) Mood.LAUGH else Mood.GLAD } }
    }

    // ------------------------------------------------------------------ caméra et lumière
    private var lift = 0f
    private fun view(dt: Float) {
        val asp = viewW.toFloat() / max(1, viewH); val target = if (phase == Phase.PET) 0f else 1f; mix += (target - mix) * (1f - exp(-dt * 3.2f)); val k = sstep(0f, 1f, mix)
        val fov = 36f; val th = tan(Math.toRadians(fov / 2.0)).toFloat()
        // match : les deux tiennent dans la largeur, on suit l'action de près
        val s = sim; var fx = 0f; var fy = 0.86f; var z = 1f
        if (s != null) { fx = (meRig.x + foeRig.x) * 0.5f * 0.6f; val hi = max(meRig.y, foeRig.y).coerceAtMost(2f); fy += hi * (if (asp > 1f) 0.62f else 0.16f); if (phase == Phase.PARTY) { val w = if (s.won) meRig else foeRig; val q = sstep(0.9f, 2.0f, party); val l = if (s.won) foeRig else meRig; fx = (w.x + (l.x - w.x) * 0.36f) * q; z = if (asp > 1f) 1.02f + 0.16f * q else 1.02f; fy = 1.02f } else { val gap = abs(meRig.x - foeRig.x); z = 0.93f + 0.07f * sstep(0.9f, 1.4f, gap) + 0.22f * sstep(1.45f, 2.1f, max(meRig.size, foeRig.size)); if (phase == Phase.INTRO) z = 1.12f - 0.12f * sstep(0f, 2.2f, intro) } }
        z *= show.wide
        // un numéro très haut : on recule juste assez pour le contenir, sans lâcher le sol
        val held = if (phase == Phase.FIGHT || phase == Phase.INTRO) HELD * max(1f, max(meRig.size, foeRig.size)) + max(meRig.y, foeRig.y).coerceIn(0f, 2f) else 0f; val tall = max(show.tall, held)
        if (tall > 0f && k > 0.9f) { val h = max(1.70f / asp, 1.58f) * z; val up = 1f - lift - 2f * roof; if (tall > fy + h * up) { val low = 0.86f - 1.58f * (1f + lift); val hh = (tall - low) / (up + 1f + lift); if (hh > h) z *= hh / h; fy = tall - max(hh, h) * up } }
        // la fête, écran debout : des pieds aux mains levées, le vainqueur tient entre le haut de l'image et les récompenses
        var aim = fightY; if (phase == Phase.PARTY && asp <= 1f && sill > 0f) { val low = 1f - 2f * sill + 0.05f; val high = 0.84f; val base = max(1.35f / asp, 1.32f); val half = max(base * z, 2.30f / max(0.4f, high - low)); z = half / base; aim = low + (0.10f + fy) / half }
        lift = if (k < 0.05f) aim else lift + (aim - lift) * (1f - exp(-dt * 4f))
        focusX += (fx - focusX) * (1f - exp(-dt * 4f)); focusY += (fy - focusY) * (1f - exp(-dt * 4f)); zoom += (z - zoom) * (1f - exp(-dt * 5f))
        val dF = max(1.35f / (th * asp), 1.32f / th) * zoom
        val dP = max(0.98f / (th * asp), 1.05f / th) * petZoom
        val d = dP + (dF - dP) * k; camD = d
        val a = (0.05f * sin(clock * 0.23f)) * k - 0.16f * k + 0.10f * sin(clock * 0.31f) * (1f - k) + (if (phase == Phase.INTRO) -0.5f * (1f - sstep(0f, 2.4f, intro)) else 0f); camA = a
        val sx = shake * sin(clock * 71f); val sy = shake * sin(clock * 83f + 1f)
        val tx = focusX * k; val ty = 0.80f + (focusY - 0.80f) * k; val el = 0.075f
        val sh = (petY * (1f - k) + lift * k); val rest = if (phase == Phase.PARTY && asp > 1f) sstep(1.5f, 2.6f, party) else 0f; val hx = petX * (1f - k + k * rest)
        val ca = cos(a); val sa = sin(a); val off = -hx * d * th * asp                      // le compagnon se range d'un côté quand le menu occupe l'autre
        camera(tx + off * ca + sa * cos(el) * d + sx * ca, ty + sin(el) * d + sy, ca * cos(el) * d - off * sa, tx + off * ca + sx * 0.5f, ty + sy * 0.5f, -off * sa, fov, 0.4f, 90f, -sh)
        for (i in 0..2) sight.eye[i] = eye[i]; System.arraycopy(vp, 0, sight.vp, 0, 16); sight.top = 1f - 2f * (if (phase == Phase.PET) max(bar, 0.13f) else if (roof <= 0f) 0.18f else roof) - 0.07f
        light.focusNear = max(d - 2.9f, d * 0.45f); light.focusFar = d + 1.9f + 1.4f * k; light.blurNear = 1.45f / (light.focusNear - d * 0.17f); light.blurFar = 0.16f; light.blurMax = 0.50f      // au-delà, les grands troncs resteraient illisibles
    }
    private fun lighting() {
        // de loin, dix couches de poils se voient comme quatorze : les plus fines sont pour les gros plans du menu
        beasts.layers = (if (phase == Phase.PET) CLOSE else AFAR)[step]
        // fin d'après-midi en forêt : un soleil bas et doré passe entre les troncs ; l'ombre est fraîche, un peu verte
        val l = light; l.set(l.keyDir, -0.62f, 0.62f, 0.34f); l.set(l.keyCol, 3.30f, 2.42f, 1.50f); l.set(l.sky, 0.36f, 0.54f, 0.62f); l.set(l.ground, 0.26f, 0.19f, 0.12f); l.set(l.rim, 4.4f, 2.9f, 1.5f); l.set(l.fog, 0.040f, 0.090f, 0.095f); l.fogK = 0.15f; l.fogStart = camD + 2.2f; l.expo = 0.62f
        l.grade[0] = 0.55f; l.grade[1] = 0.34f; l.grade[2] = 1.06f; l.spotCol.fill(0f); l.set(l.fade, 0.16f, 0.22f, 0.17f)
        back[3] = 1f; haze[0] = 0.15f; haze[1] = 0.23f; haze[2] = 0.23f
        if (place == GARDEN) { // le jour s'en va : le ciel est violet, les lanternes éclairent le rond
            l.set(l.keyDir, -0.50f, 0.68f, 0.44f); l.set(l.keyCol, 2.35f, 1.44f, 0.80f); l.set(l.sky, 0.25f, 0.24f, 0.46f); l.set(l.ground, 0.17f, 0.11f, 0.17f); l.set(l.rim, 1.7f, 1.5f, 3.9f); l.set(l.fog, 0.050f, 0.040f, 0.115f); l.fogK = 0.17f; l.expo = 0.66f; back[3] = 0.30f; haze[0] = 0.13f; haze[1] = 0.10f; haze[2] = 0.22f
            l.spot(0, -1.5f, 2.9f, -1.6f, -0.2f, 0f, 0.1f, 0.75f, 3.0f, 1.45f, 0.48f); l.spot(1, 1.55f, 3.0f, -1.8f, 0.3f, 0f, 0.1f, 0.75f, 3.0f, 1.45f, 0.48f) }
        l.expo *= 1f - veil * veil
        val dim = show.dim; if (dim > 0f) { val q = 1f - 0.62f * dim; for (i in 0..2) { l.keyCol[i] *= q; l.sky[i] *= q * (if (i == 2) 1.1f else 0.92f); l.ground[i] *= q; l.rim[i] *= q; l.fog[i] *= q } }
        show.lights(l)
        shadowBox(0f, 0.7f, -0.4f, 3.7f)
    }

    private fun scenery(dt: Float) {
        clearing.draw(this, clock, place == GARDEN, viewW > viewH * 0.8f)
        if (phase == Phase.PARTY && party < 3f && rnd.nextFloat() < dt * 46f) confetti()
    }

    // ------------------------------------------------------------------ les programmes de la forêt
    override fun matters(p: ToyProg) { grain.noise.bind(gen, 1); grain.bindFur(gen, 2); GLES20.glUniform1i(p.u("uNoise"), 1); GLES20.glUniform4fv(p.u("uBack"), 1, back, 0) }
    private val back = floatArrayOf(0.55f, 0.42f, -0.72f, 1f)
    /** Le fond peint passe après le décor : seuls les pixels encore libres sont calculés. */
    private fun painted() {
        // l'horizon de la caméra, dans l'image : là où finit le sol
        val f = (if (place == GARDEN) dusk else far) ?: return; val hz = 12f; val x = eye[0] - view[2] * hz; val z = eye[2] - view[10] * hz; val w = vp[3] * x + vp[7] * eye[1] + vp[11] * z + vp[15]; val y = (vp[1] * x + vp[5] * eye[1] + vp[9] * z + vp[13]) / w
        val dim = (1f - 0.55f * show.dim) * (1f - veil * veil); for (i in 0..2) tone[i] = dim
        f.draw(extra[3], gen, viewW.toFloat() / viewH, 0.5f - y * 0.5f, camA * 0.10f + focusX * 0.012f, tone)
    }
    private val tone = FloatArray(3)
    override fun casts(sunVP: FloatArray) = beasts.shadows(extra[0], sunVP, gen)
    /** Les animaux d'abord : le décor qu'ils cachent n'est pas calculé. Ceux qui s'effacent (copies, apparitions) viennent après lui. */
    override fun ahead() = beasts.draw(extra[1], extra[4], extra[2], gen, true) { lights(it, vp, eye[1]) }
    override fun solids() { painted(); beasts.draw(extra[1], extra[4], extra[2], gen, false) { lights(it, vp, eye[1]) } }

    // ================================================================== particules
    internal class Part { var kind = 0; var x = 0f; var y = 0f; var z = 0f; var vx = 0f; var vy = 0f; var vz = 0f; var life = 0f; var span = 1f; var s = 0f; var r = 1f; var g = 1f; var b = 1f; var rot = 0f; var spin = 0f; var fall = 0f; var drag = 0f; var grow = 0f; var floor = true }
    private val parts = Array(190) { Part() }; private var nextP = 0
    fun part(kind: Int, x: Float, y: Float, z: Float, s: Float, vx: Float, vy: Float, vz: Float, span: Float, fall: Float = 0f, drag: Float = 0f, r: Float = 1f, g: Float = 1f, b: Float = 1f): Part {
        val p = parts[nextP]; nextP = (nextP + 1) % parts.size; p.kind = kind; p.x = x; p.y = y; p.z = z; p.s = s; p.vx = vx; p.vy = vy; p.vz = vz; p.life = span; p.span = span; p.fall = fall; p.drag = drag; p.r = r; p.g = g; p.b = b; p.rot = rnd.nextFloat() * TAU; p.spin = (rnd.nextFloat() - 0.5f) * 9f; p.grow = 0f; p.floor = true; return p
    }
    fun rf(a: Float, b: Float) = a + (b - a) * rnd.nextFloat()
    fun puffs(x: Float, y: Float, z: Float, n: Int, v: Float) { for (i in 0 until n) { val a = i * TAU / n + rnd.nextFloat(); part(PUFF, x + cos(a) * 0.12f, y + 0.05f, z + sin(a) * 0.12f, rf(0.10f, 0.17f), cos(a) * v * rf(0.6f, 1.1f), rf(0.1f, 0.5f), sin(a) * v * 0.7f, rf(0.4f, 0.7f), 0f, 4f, 0.74f, 0.58f, 0.42f).grow = 0.35f } }
    fun star(x: Float, y: Float, z: Float, s: Float, vx: Float, vy: Float, vz: Float, span: Float) { part(STAR, x, y, z, s, vx, vy, vz, span, 7f, 0.6f) }
    fun stars(x: Float, y: Float, z: Float, n: Int, v: Float) { for (i in 0 until n) { val a = (i + rnd.nextFloat()) * TAU / n; star(x, y, z, rf(0.055f, 0.10f), cos(a) * v, 1.2f + rnd.nextFloat() * v, sin(a) * v * 0.5f + 0.3f, rf(0.6f, 1f)) } }
    fun hearts(x: Float, y: Float, z: Float, n: Int) { for (i in 0 until n) part(HEART, x + rf(-0.35f, 0.35f), y, z + rf(-0.1f, 0.3f), rf(0.06f, 0.12f), rf(-0.4f, 0.4f), rf(0.7f, 1.5f), 0.1f, rf(0.9f, 1.5f), 0f, 0.5f) }
    fun glow(x: Float, y: Float, z: Float, s: Float, r: Float, g: Float, b: Float, vx: Float, vy: Float, vz: Float, span: Float) { part(GLOW, x, y, z, s, vx, vy, vz, span, 0f, 0f, r, g, b).floor = false }
    private fun confetti() { val c = FLAGS[rnd.nextInt(5)]; part(PAPER, rf(-1.7f, 1.7f), 3.3f, rf(-1.4f, 1.2f), rf(0.055f, 0.095f), rf(-0.3f, 0.3f), -0.5f, 0f, 3.2f, 0.9f, 1.4f, c[0], c[1], c[2]) }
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
                PUFF -> sprite(p.x, p.y, p.z, p.s * (1f + p.grow * (1f - u) * 4f), p.r, p.g, p.b, 0.42f * u, 1f)
                GLOW -> sprite(p.x, p.y, p.z, p.s, p.r, p.g, p.b, min(1f, u * 2f), 2f)
                PAPER, PETAL -> { val c = cos(p.rot); val n = sin(p.rot); val f = cos(p.rot * 1.7f); val s = p.s * min(1f, u * 6f); solid.quad(p.x, p.y, p.z, c * s, n * s * 0.4f, n * s, -n * s * f * 0.7f, c * s * 0.6f, s * f * 0.7f, -n * 0.4f, 0.8f, 0.4f, 0f, 0f, 1f, 1f, p.r, p.g, p.b, 1f, 5f) } } }
        air(); drawFx()
    }
    /** L'air de la forêt : des rais de lumière entre les troncs, et des graines qui flottent dedans. */
    private fun air() {
        val k = light.keyDir; val q = 1f - show.dim; if (q <= 0f) return
        if (place == CLEARING) for (i in 0..4) { val x = -3.4f + i * 1.75f; val z = -3.6f - 0.9f * (i % 3); val a = (0.055f + 0.030f * sin(clock * 0.35f + i * 2.1f)) * q; val w = 0.34f + 0.16f * (i % 2); val l = 4.6f
            // en travers du rai, face à l'œil
            val vx = eye[0] - x; val vy = eye[1] - 1.6f; val vz = eye[2] - z; var ax = k[1] * vz - k[2] * vy; var ay = k[2] * vx - k[0] * vz; var az = k[0] * vy - k[1] * vx; val n = kotlin.math.sqrt(ax * ax + ay * ay + az * az); ax *= w / n; ay *= w / n; az *= w / n
            soft.quad(x, 1.9f, z, ax, ay, az, k[0] * l, k[1] * l, k[2] * l, 0f, 0f, 1f, 0f, 0f, 1f, 1f, 1f * a, 0.82f * a, 0.50f * a, 1f, 2f) }
        // une brume basse entre les fougères, là où le sol rejoint la forêt peinte
        for (i in 0..6) { val x = -6f + i * 2f + 0.25f * sin(clock * 0.11f + i); sprite(x, 0.75f + 0.12f * (i % 2), -7.2f + 0.7f * (i % 2), 1.75f, haze[0], haze[1], haze[2], 0.62f, 1f) }
        if (place == GARDEN) { // des lucioles, qui s'allument et s'éteignent
            for (i in 0 until motes * 2 / 3) { val s = i * 1.618f; val x = -2.4f + 4.8f * ((s * 0.731f) % 1f) + 0.30f * sin(clock * 0.5f + s * 3f); val y = 0.35f + 2.4f * ((s * 0.377f) % 1f) + 0.22f * sin(clock * 0.7f + s * 5f); val z = -3.6f + 4.4f * ((s * 0.417f) % 1f) + 0.3f * sin(clock * 0.4f + s); val a = sstep(0.1f, 0.9f, sin(clock * (0.8f + 0.13f * (i % 5)) + s * 7f)) * q
                sprite(x, y, z, 0.050f, 1f, 0.62f, 0.14f, a * 0.45f, 2f); sprite(x, y, z, 0.014f, 1f, 0.92f, 0.55f, a, 2f) }
            return
        }
        for (i in 0 until motes) { val s = i * 1.618f; val u = (s * 0.37f + clock * (0.012f + 0.010f * (i % 5))) % 1f; val x = -2.6f + 5.2f * ((s * 0.731f + 0.03f * sin(clock * 0.4f + s)) % 1f); val y = 0.15f + 2.6f * u; val z = -2.6f + 4.2f * ((s * 0.417f) % 1f) + 0.2f * sin(clock * 0.3f + s * 3f); val a = sin(PI.toFloat() * u) * (0.45f + 0.45f * sin(clock * (0.9f + 0.1f * (i % 7)) + s * 5f)) * q
            sprite(x + 0.12f * sin(clock * 0.5f + s * 2f), y, z, 0.016f + 0.012f * (i % 3), 1f, 0.80f, 0.42f, a.coerceAtLeast(0f), 2f) }
    }
    private val haze = floatArrayOf(0.15f, 0.23f, 0.23f)
    /** Graines en suspension. */
    private var motes = 36
    /** Le téléphone peine : moins de couches de poils et de graines, puis plus de curieux. Retenu pour les visites suivantes. */
    private fun rung(k: Int) { step = k; motes = intArrayOf(36, 22, 12)[k]; watched = k < 2 }
    override fun lighten(): Boolean { if (step >= 2) return false; rung(step + 1); return true }
    override fun enrich(): Boolean { if (step <= 0) return false; rung(step - 1); return true }
    init { rung(step) }
    /** Petite étoile qui tourne autour d'une tête étourdie. */
    fun halo(x: Float, y: Float, z: Float, s: Float, a: Float) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, y, z); Matrix.rotateM(m, 0, a * 80f, 0f, 1f, 0f); Matrix.scaleM(m, 0, s, s, s); put(starM, m, 0.4f, false, false) }
    fun time() = clock

    companion object {
        private val CLOSE = intArrayOf(14, 10, 8); private val AFAR = intArrayOf(8, 8, 7)
        /** Cran d'allègement trouvé sur ce téléphone. */
        private var step = 0
        const val CLEARING = 0; const val GARDEN = 1; const val MARK = 0.78f; const val FACE = 51f
            const val PUFF = 1; const val STAR = 2; const val HEART = 3; const val NOTE = 4; const val PAPER = 5; const val PETAL = 6; const val GLOW = 7; const val FOAM = 8; const val ZED = 9
        /** Les feuilles d'automne qui pleuvent sur le vainqueur. */
        val FLAGS = listOf(rgb(0xD9862C), rgb(0xE8B23C), rgb(0xB4512A), rgb(0x9AA83C), rgb(0xC96A2E))
    }
}
