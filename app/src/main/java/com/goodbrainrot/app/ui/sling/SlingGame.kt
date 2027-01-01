package com.goodbrainrot.app.ui.sling

import com.goodbrainrot.app.audio.Haptics
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// Le lance-pastèque — la partie vue par l'enfant : tirer, viser, lâcher, ralenti sur les beaux coups, caméra qui suit le
// fruit puis tourne autour de l'écroulement, comptage des cubes tombés. Avance sur le fil de rendu ([step]) ; l'écran
// Compose appelle les commandes et lit les champs @Volatile.
// ===========================================================================
internal class SlingGame {
    companion object {
        const val MENU = 0; const val BUILD = 1; const val AIM = 2; const val FLY = 3; const val CRASH = 4; const val PARTY = 6; const val WON = 7
        /** On compte à voix haute jusque-là, un par un ; au-delà, plus vite, puis le total. */
        /** Compter ne fait jamais attendre : tout ce qui vient de tomber défile en une demi-seconde, pendant qu'on revise. */
        private const val BEAT = 0.09f; private const val TALLY = 0.55f
        const val TIP_X = 0.86f; const val TIP_Y = 2.78f
        const val PATH = 46
        val JUICE = intArrayOf(0xFF3B4E, 0xFF9A3D, 0x9A3FD0, 0xFFC62E, 0xFFF6E6, 0xFFE04A)
        val RIND = intArrayOf(0x2E8B3A, 0xE8B25A, 0x7A2FB0, 0xD98A1E, 0x7A4A2A, 0xFFD530)
        val BRICK = intArrayOf(0xF0343C, 0xFF8420, 0xFFC81E, 0x2DB552, 0x1F7BF2, 0x8E45E6, 0xFF6BB0, 0xF7F4EC, 0x3A3A46, 0xA8683C)
    }

    val sim = SlingSim()
    val fx = SlingFx()
    var tower: Tower = Towers.ALL[0]; private set
    @Volatile var world = 0; private set
    @Volatile var state = MENU; private set
    /** Fruit choisi dans le panier. */
    @Volatile var basket = Fruit.WATERMELON
    @Volatile var throws = 0; private set
    @Volatile var fallen = 0; private set
    @Volatile var need = 1; private set
    @Volatile var total = 1; private set
    /** Cubes comptés jusqu'ici, et compteur d'annonces (l'écran dit le nombre à chaque changement). */
    @Volatile var counted = 0; private set
    @Volatile var countSeq = 0; private set
    /** Meilleur tir de la partie (cubes tombés d'un coup). */
    @Volatile var bestThrow = 0; private set
    @Volatile var wonSeq = 0; private set
    @Volatile var buildSeq = 0; private set
    /** Dernier cube compté, à l'écran (fractions ; hors de 0..1 : pas de place). */
    /** Fruit dans la fronde, à l'écran (fractions) : la main du mode d'emploi s'y pose. */
    @Volatile var heldSx = 0.5f; @Volatile var heldSy = 0.7f
    @Volatile var hint = 0f; private set
    @Volatile var pulling = false; private set
    /** Doigt posé pendant le vol : un pouvoir est-il encore disponible ? */
    @Volatile var powerReady = false; private set
    @Volatile var paused = false

    // ------------------------------------------------------------------ ce que le rendu dessine
    private val N = 128
    val rx = FloatArray(N); val ry = FloatArray(N); val rz = FloatArray(N)
    val rqx = FloatArray(N); val rqy = FloatArray(N); val rqz = FloatArray(N); val rqw = FloatArray(N)
    private val ox = FloatArray(N); private val oy = FloatArray(N); private val oz = FloatArray(N)
    private val oqx = FloatArray(N); private val oqy = FloatArray(N); private val oqz = FloatArray(N); private val oqw = FloatArray(N)
    private val had = BooleanArray(N)
    /** Gelée et ballons : écrasement vertical et penchés, sur ressort. [flash] : cube en train d'être compté. */
    val wobS = FloatArray(N); val wobX = FloatArray(N); val wobZ = FloatArray(N); val flash = FloatArray(N)
    private val wvS = FloatArray(N); private val wvX = FloatArray(N); private val wvZ = FloatArray(N)
    private val pvx = FloatArray(N); private val pvy = FloatArray(N); private val pvz = FloatArray(N)
    /** Échelle d'un corps (apparition, glace qui fond) et décalage vertical pendant la construction. */
    val size = FloatArray(N); val lift = FloatArray(N)
    /** Les supports mobiles se montent les premiers (0..1). */
    val stage: Float get() = if (state == BUILD) smooth(st / 0.28f) else 1f
    var time = 0f; private set

    // la fronde
    var held = -1; private set                 // fruit posé dans la poche (-1 : vide)
    var heldX = 0f; private set; var heldY = 0f; private set; var heldZ = 0f; private set
    var heldS = 0f; private set; var heldRoll = 0f; private set; var heldYaw = 0f; private set
    var pouchX = 0f; private set; var pouchY = SlingSim.SLING_Y; private set; var pouchZ = SlingSim.SLING_Z; private set
    private var pvX = 0f; private var pvY = 0f; private var pvZ = 0f
    private var pullX = 0f; private var pullY = 0f       // geste, en fractions de course (-1..1, 0..1)
    private var sPullX = 0f; private var sPullY = 0f     // adouci
    private var lastTick = 0f
    private var idle = 0f

    // visée
    val pathX = FloatArray(PATH); val pathY = FloatArray(PATH); val pathZ = FloatArray(PATH); var pathN = 0; private set
    var aimHit = false; private set; var aimX = 0f; private set; var aimY = 0f; private set; var aimZ = 0f; private set

    // caméra
    var aspect = 0.5f
    /** Part de l'écran laissée à l'image par les panneaux (menu, fin). */
    @Volatile var roomW = 1f; @Volatile var roomH = 0.82f
    /** Le décor plus proche que cela de la caméra s'efface (0 : jamais, quand on vise). */
    var clearNear = 0f; private set
    private var spread = 4f
    var camX = 0f; private set; var camY = 5f; private set; var camZ = 24f; private set
    var tgtX = 0f; private set; var tgtY = 3f; private set; var tgtZ = 0f; private set
    var fov = 50f; private set
    private val cv = FloatArray(7)
    var shake = 0f; private set
    private var orbit = 0f; private var orbitV = 0f; private var orbitDir = 1f
    private var snap = true

    // déroulement
    private var acc = 0f; private var st = 0f; private var simT = 0f
    private var fallenBefore = 0
    private val done = BooleanArray(SlingSim.MAX_BLOCKS)
    private val order = IntArray(SlingSim.MAX_BLOCKS); private var orderN = 0; private var orderI = 0; private var beat = 0f
    private var fallAt = 0f; private var fallSeen = 0
    private var partied = false
    private var lastX = 0f; private var lastY = 0f; private var lastZ = 0f
    private var buildLen = 0f

    // ------------------------------------------------------------------ commandes (fil de l'écran)
    /** Vitrine du menu : une tour du décor, la caméra tourne autour. */
    @Synchronized fun showcase(w: Int, t: Tower) {
        world = w; load(t); state = MENU; held = basket; heldS = 1f
        snap = cut(); buildLen = -1f
    }

    @Synchronized fun play(t: Tower) {
        world = t.world; load(t); sim.go = false; state = BUILD; st = 0f; held = -1
        throws = 0; bestThrow = 0; counted = 0
        buildLen = 0.9f + 0.02f * t.blocks.size
        for (i in 0 until sim.blocks) size[i] = 0f
        buildSeq++
    }

    private var shownWorld = -1
    private fun cut(): Boolean { val c = shownWorld != world; shownWorld = world; return c }

    private fun load(t: Tower) {
        tower = t
        val r = if (t.world == Worlds.SKY) 9f else 0f
        sim.load(t, r)
        fx.clear(); fx.groundR = if (r > 0f) r else 1e9f
        for (i in 0 until N) { had[i] = false; wobS[i] = 0f; wobX[i] = 0f; wobZ[i] = 0f; wvS[i] = 0f; wvX[i] = 0f; wvZ[i] = 0f; flash[i] = 0f; size[i] = 1f; lift[i] = 0f }
        done.fill(false); fallen = 0; total = sim.blocks; need = sim.need; counted = 0
        acc = 0f; orbit = 0f; orbitV = 0f; pulling = false; pullX = 0f; pullY = 0f; orderI = 0; orderN = 0; partied = false; powerReady = false
        remember()
    }

    /** Le doigt se pose : début du geste (ou pouvoir du fruit en vol, ou comptage écourté). Renvoie vrai si on peut tirer. */
    @Synchronized fun touch(): Boolean {
        idle = 0f; hint = 0f
        when (state) {
            FLY -> { if (sim.trigger()) { events() } }
            CRASH -> if (sim.trigger()) events() else if (st > 0.7f) settle()
            AIM -> { pulling = true; lastTick = 0f; return true }
        }
        return false
    }

    /** Geste : [dx] vers la droite, [dy] vers le bas, en fractions de la course utile. */
    @Synchronized fun drag(dx: Float, dy: Float) { if (pulling) { pullX = dx.coerceIn(-1f, 1f); pullY = dy.coerceIn(0f, 1f) } }

    @Synchronized fun release() {
        if (!pulling) return
        pulling = false
        val p = pullY
        if (state == AIM && p > 0.09f && held >= 0) fire(p) else { pullX = 0f; pullY = 0f }
    }

    @Synchronized fun cancel() { pulling = false; pullX = 0f; pullY = 0f }

    /** Choisit un fruit (seulement entre deux tirs). */
    @Synchronized fun choose(k: Int) { basket = k; idle = 0f; if (state == AIM && held != k) { held = k; heldS = 0f } }

    // ------------------------------------------------------------------ viser et lancer
    private val vel = FloatArray(3)
    private fun yaw() = SlingSim.yaw(sPullX)

    /** Position du fruit tiré en arrière, et vitesse qu'il aurait en lâchant maintenant. */
    private fun aim(p: Float) { sim.near(); SlingSim.aim(sPullX, p, sim.height(), vel, sim.nearD, sim.nearY) }

    private fun fire(p: Float) {
        sPullX = pullX; sPullY = p; aim(p)
        val k = held
        fallenBefore = sim.fallenN
        // (le fruit part du repos de la fronde : la ligne de points dit exactement où il va)
        sim.launch(k, 0f, SlingSim.SLING_Y, SlingSim.SLING_Z, vel[0], vel[1], vel[2])
        for (i in sim.blocks until N) { had[i] = false; size[i] = 1f }
        throws++; need = sim.need
        held = -1; heldS = 0f
        pvX = vel[0] * 1.1f; pvY = vel[1] * 1.1f; pvZ = vel[2] * 1.1f
        pullX = 0f; pullY = 0f
        state = FLY; st = 0f; simT = 0f; fallAt = 0f; fallSeen = sim.fallenN
        powerReady = k == Fruit.MELON || k == Fruit.GRAPES || k == Fruit.PINEAPPLE || k == Fruit.BANANA
        orbitDir = if (vel[0] >= 0f) -1f else 1f
        thrown = p; SlingSound.launch(p, k); Haptics.medium()
    }

    private fun preview(p: Float) {
        aim(p)
        var x = 0f; var y = SlingSim.SLING_Y; var z = SlingSim.SLING_Z
        val r = if (held >= 0) Fruit.RADIUS[held] else 0.6f
        pathN = 0; aimHit = false
        val h = 1f / 30f
        while (pathN < PATH) {
            pathX[pathN] = x; pathY[pathN] = y; pathZ[pathN] = z; pathN++
            for (sub in 0 until 2) {
                x += vel[0] * h / 2; y += vel[1] * h / 2; z += vel[2] * h / 2; vel[1] += SlingSim.GRAVITY * h / 2
                if (inBlock(x, y, z, r * 0.85f)) { aimHit = true; aimX = x; aimY = y; aimZ = z + r; return }
            }
            if (y < r) { if (world != Worlds.SKY || x * x + z * z < 81f) { aimX = x; aimY = 0.06f; aimZ = z; return }; if (y < -6f) return }
        }
    }

    private fun inBlock(x: Float, y: Float, z: Float, r: Float): Boolean {
        val p = sim.p
        if (z > 9f) return false
        for (i in 0 until sim.blocks) if (p.alive[i]) {
            val o = i * 9; val ux = x - p.px[i]; val uy = y - p.py[i]; val uz = z - p.pz[i]
            if (abs(p.rot[o] * ux + p.rot[o + 3] * uy + p.rot[o + 6] * uz) < p.hx[i] + r && abs(p.rot[o + 1] * ux + p.rot[o + 4] * uy + p.rot[o + 7] * uz) < p.hy[i] + r &&
                abs(p.rot[o + 2] * ux + p.rot[o + 5] * uy + p.rot[o + 8] * uz) < p.hz[i] + r) return true
        }
        return false
    }

    // ------------------------------------------------------------------ une image
    @Synchronized fun step(dt0: Float) {
        val dt = if (paused) 0f else dt0
        time += dt; st += dt
        // ralenti : il tombe net, puis le temps revient doucement
        acc += dt; simT += dt
        var k = 0
        while (acc >= Phys.DT) {
            acc -= Phys.DT
            if (++k > 4) { acc = 0f; break }          // téléphone à la peine : le jeu ralentit, il ne saute pas
            remember()
            sim.step()
            events(); wobble()
        }
        blend(acc / Phys.DT)
        flow(dt)
        sling(dt)
        fx.update(dt)
        extras(dt)
        for (i in 0 until N) if (flash[i] > 0f) flash[i] = max(0f, flash[i] - dt * 1.9f)
        camera(dt)
        fallen = sim.fallenN
        if (SLING_SOUNDS_NEW) listen()
    }

    // ------------------------------------------------------------------ ce que l'oreille suit d'une image à l'autre
    private val scene = SlingScene(); private var thrown = 0f
    private fun listen() {
        val c = scene; val p = sim.p
        c.pulling = pulling; c.pull = sPullY; c.world = world; c.quiet = paused || state == MENU
        c.speed = 0f; c.spin = 0f; c.stir.fill(0f); c.crowd = 0f; c.lean = 0; c.roll = 0f; for (k in 0 until sim.rides.n) c.roll = max(c.roll, sim.rides.rolling(k, p))
        val f = sim.fruit
        if (state == FLY || (state == CRASH && sim.kind == Fruit.BANANA && sim.used)) if (f >= 0 && p.alive[f]) {
            c.fruit = sim.kind; c.speed = len3(p.vx[f], p.vy[f], p.vz[f]); c.way = ((SlingSim.SLING_Z - p.pz[f]) / SlingSim.SLING_Z).coerceIn(0f, 1f); c.spin = abs(p.wy[f])
        }
        if (state == FLY || state == CRASH || state == PARTY || state == WON) {
            var big = 0f
            for (i in 0 until sim.blocks) if (p.alive[i] && p.awake[i]) {
                val v = len3(p.vx[i], p.vy[i], p.vz[i]); val b = bulk(i)
                if (v > 0.6f && p.py[i] > -3f) {
                    // ce qui glisse au loin ne gronde presque pas ; ce qui tombe ou culbute, oui
                    val g = if (abs(p.vy[i]) > 1f || abs(p.wx[i]) + abs(p.wz[i]) > 2f) 1f else 0.2f
                    c.stir[sim.mat[i]] += g * min(b, 2.4f) * min(v, 10f); c.crowd += g * min(1f, v / 3f)
                }
                if (state == CRASH && !sim.fallen[i] && p.py[i] > 1.2f && v < 1.6f) { val w = abs(p.wx[i]) + abs(p.wz[i]); if (w > 0.10f && w < 1.4f) { c.lean++; if (b > big) { big = b; c.leanMat = sim.mat[i] } } }
            }
        }
        c.beaten = (state == CRASH && sim.fallenN >= sim.need) || state == PARTY || state == WON
        SlingSound.frame(c)
    }

    private fun remember() {
        val p = sim.p
        for (i in 0 until p.n) {
            had[i] = p.alive[i]
            if (!p.alive[i]) continue
            ox[i] = p.px[i]; oy[i] = p.py[i]; oz[i] = p.pz[i]; oqx[i] = p.qx[i]; oqy[i] = p.qy[i]; oqz[i] = p.qz[i]; oqw[i] = p.qw[i]
        }
        for (i in p.n until N) had[i] = false
    }

    /** Pose dessinée : entre les deux derniers pas du moteur (indispensable au ralenti). */
    private fun blend(a: Float) {
        val p = sim.p
        for (i in 0 until p.n) {
            if (!p.alive[i]) continue
            if (!had[i] || (!p.awake[i] && p.carrier[i] < 0) || abs(p.px[i] - ox[i]) + abs(p.py[i] - oy[i]) + abs(p.pz[i] - oz[i]) > 3f) {
                rx[i] = p.px[i]; ry[i] = p.py[i]; rz[i] = p.pz[i]; rqx[i] = p.qx[i]; rqy[i] = p.qy[i]; rqz[i] = p.qz[i]; rqw[i] = p.qw[i]
            } else {
                rx[i] = ox[i] + (p.px[i] - ox[i]) * a; ry[i] = oy[i] + (p.py[i] - oy[i]) * a; rz[i] = oz[i] + (p.pz[i] - oz[i]) * a
                val s = if (oqx[i] * p.qx[i] + oqy[i] * p.qy[i] + oqz[i] * p.qz[i] + oqw[i] * p.qw[i] < 0f) -a else a
                val b = 1f - a
                val x = oqx[i] * b + p.qx[i] * s; val y = oqy[i] * b + p.qy[i] * s; val z = oqz[i] * b + p.qz[i] * s; val w = oqw[i] * b + p.qw[i] * s
                val l = 1f / sqrt(x * x + y * y + z * z + w * w)
                rqx[i] = x * l; rqy[i] = y * l; rqz[i] = z * l; rqw[i] = w * l
            }
            if (sim.role[i] == SlingSim.R_SHARD) size[i] = min(1f, sim.life[i] / 26f) else if (i >= sim.blocks) size[i] = 1f
        }
    }

    /** La gelée s'écrase au choc puis tremblote : trois ressorts par cube, poussés par ses changements de vitesse. */
    private fun wobble() {
        val p = sim.p; val h = Phys.DT
        for (i in 0 until sim.blocks) {
            val m = sim.mat[i]
            if (!p.alive[i] || (m != Mat.JELLY && m != Mat.BALLOON)) continue
            if (!p.awake[i] && abs(wobS[i]) + abs(wobX[i]) + abs(wobZ[i]) < 0.002f) { wobS[i] = 0f; wobX[i] = 0f; wobZ[i] = 0f; continue }
            val g = if (m == Mat.JELLY) 1f else 0.45f
            wvS[i] += (p.vy[i] - pvy[i]).coerceIn(-8f, 8f) * -0.55f * g
            wvX[i] += (p.vx[i] - pvx[i]).coerceIn(-8f, 8f) * -0.5f * g
            wvZ[i] += (p.vz[i] - pvz[i]).coerceIn(-8f, 8f) * -0.5f * g
            pvx[i] = p.vx[i]; pvy[i] = p.vy[i]; pvz[i] = p.vz[i]
            val w2 = if (m == Mat.JELLY) 700f else 1500f; val c = if (m == Mat.JELLY) 5f else 14f
            wvS[i] += (-w2 * wobS[i] - c * wvS[i]) * h; wobS[i] = (wobS[i] + wvS[i] * h).coerceIn(-0.34f, 0.34f)
            wvX[i] += (-w2 * wobX[i] - c * wvX[i]) * h; wobX[i] = (wobX[i] + wvX[i] * h).coerceIn(-0.4f, 0.4f)
            wvZ[i] += (-w2 * wobZ[i] - c * wvZ[i]) * h; wobZ[i] = (wobZ[i] + wvZ[i] * h).coerceIn(-0.4f, 0.4f)
        }
    }

    // ------------------------------------------------------------------ ce qui vient de se passer dans le moteur
    private fun events() {
        val s = sim; val kind = s.kind
        for (e in 0 until s.evN) {
            val x = s.evX[e]; val y = s.evY[e]; val z = s.evZ[e]; val k = s.evK[e]; val b = s.evB[e]
            when (s.evT[e]) {
                SlingSim.E_HIT -> {
                    val m = s.evM[e]
                    if (m >= 0) {
                        if (s.p.hitBy[b] == s.p.ground) { SlingSound.ground(k, m, bulk(b)); if (k > 0.12f) fx.puff(x, 0.1f, z, dust(), 2, 0.4f + 0.5f * k, 0.35f) } else SlingSound.hit(m, k, bulk(b))
                        if (k > 0.45f) fx.sparks(x, y, z, 0xFFF6D0, 3, 4f, 0.22f)
                    } else if (k > 0.2f) {
                        SlingSound.bump(k, kind)
                        if (k > 0.5f) fx.juice(x, y, z, JUICE[kind], 4, 4f)
                    }
                    if (k > 0.5f) { shake = max(shake, 0.05f + 0.10f * k) }
                }
                SlingSim.E_FIRST -> {
                    if (state == FLY) { state = CRASH; st = 0f; simT = 0f }
                    lastX = x; lastY = y; lastZ = z
                    fx.juice(x, y, z, JUICE[kind], 16, 6f); fx.ring(x, y, z, 0xFFFFFF, 2.6f); fx.sparks(x, y, z, 0xFFFFFF, 9, 7f, 0.34f)
                    for (q in 0 until 5) fx.chips(x, y, z, BRICK[(q * 3) % BRICK.size], 1, 6f, 0.09f)
                    SlingSound.first(k, thrown, kind, s.p.hitBy[b].let { if (it in 0 until s.blocks) s.mat[it] else Mat.WOOD }); Haptics.heavy(); shake = max(shake, 0.2f)
                }
                SlingSim.E_BURST -> {
                    if (state == FLY) { state = CRASH; st = 0f; simT = 0f }
                    lastX = x; lastY = y; lastZ = z; powerReady = false
                    fx.juice(x, y, z, JUICE[Fruit.MELON], 46, 11f); fx.juice(x, y, z, 0xFFD9A0, 14, 8f); fx.chips(x, y, z, RIND[Fruit.MELON], 22, 10f, 0.24f)
                    fx.ring(x, y, z, 0xFFE3B0, 5.5f, 0.5f, 0.9f); fx.puff(x, y, z, 0xFFC27A, 8, 1.6f, 0.45f)
                    SlingSound.burst(); Haptics.heavy(); shake = max(shake, 0.4f)
                }
                SlingSim.E_SPLIT -> { powerReady = false; fx.juice(x, y, z, JUICE[Fruit.GRAPES], 10, 4f); fx.ring(x, y, z, 0xE0B0FF, 2.2f); fx.chips(x, y, z, 0x4FA03A, 8, 4f, 0.16f); SlingSound.split(); Haptics.light() }
                SlingSim.E_CRACK -> { fx.juice(x, y, z, JUICE[0], 34, 7f); fx.chips(x, y, z, 0x1A1A1A, 12, 6f, 0.07f); fx.chips(x, y, z, RIND[0], 8, 5f, 0.18f); fx.splat(x, z, 0xFF5566, 1.5f); SlingSound.crack(kind); Haptics.medium(); lastX = x; lastY = y; lastZ = z }
                SlingSim.E_DRILL -> { powerReady = false; fx.sparks(x, y, z, 0xFFE680, 14, 8f, 0.34f); fx.ring(x, y, z, 0xFFE680, 2.4f); SlingSound.drill(); Haptics.medium() }
                SlingSim.E_TURN -> { powerReady = false; fx.sparks(x, y, z, 0xFFF3A0, 10, 6f, 0.3f); fx.ring(x, y, z, 0xFFF3A0, 2.2f); SlingSound.turn(); Haptics.light() }
                SlingSim.E_BOING -> { fx.ring(x, y - 0.4f, z, 0xFFFFFF, 1.8f, 0.35f); fx.puff(x, y - 0.3f, z, 0xE8D8C0, 3, 0.7f, 0.4f); SlingSound.boing(k); Haptics.light() }
                SlingSim.E_SHATTER -> { fx.chips(x, y, z, 0xD6F2FF, 14, 6f, 0.2f); fx.sparks(x, y, z, 0xE8FBFF, 8, 5f, 0.3f); fx.puff(x, y, z, 0xEAF8FF, 2, 1f, 0.4f); SlingSound.shatter(); Haptics.light() }
                SlingSim.E_POP -> { val c = BRICK[s.evM[e].coerceIn(0, BRICK.size - 1)]; fx.chips(x, y, z, c, 12, 7f, 0.2f); fx.ring(x, y, z, c, 2f, 0.3f); fx.confetti(x, y, z, 6, 4f); SlingSound.pop(); Haptics.light() }
            }
        }
    }

    /** Taille d'un corps, en cubes ordinaires (2,1 unités de volume). */
    private fun bulk(i: Int) = 3.8f * sim.p.hx[i] * sim.p.hy[i] * sim.p.hz[i]

    private fun dust() = when (world) { Worlds.BEACH -> 0xF2DDAE; Worlds.SNOW -> 0xFFFFFF; Worlds.SKY -> 0xE9E3C8; else -> 0xCFE6A0 }

    // ------------------------------------------------------------------ le déroulement
    private fun flow(dt: Float) {
        when (state) {
            MENU -> { lift.fill(0f) }
            BUILD -> build()
            AIM -> {
                idle += dt
                // un cube qui bascule après coup compte aussi
                if (!pulling && !partied && sim.fallenN >= sim.need) settle() else if (orderI >= orderN && sim.fallenN > counted) startCount()
                heldS += (1f - heldS) * min(1f, dt * 9f)
                // mode d'emploi : la fronde montre le geste tant que l'enfant n'a pas essayé
                hint = if (!pulling && ((throws == 0 && idle > 1.6f) || idle > 9f)) { val c = ((idle - 1.6f) % 3f) / 3f; if (c < 0.6f) smooth(c / 0.45f) else max(0f, 1f - (c - 0.6f) * 9f) } else 0f
            }
            FLY -> {
                val f = sim.fruit
                if (f >= 0) { lastX = rx[f]; lastY = ry[f]; lastZ = rz[f] }
                if (simT > 2.6f || (simT > 0.5f && (f < 0 || sim.calm())) || (f >= 0 && ry[f] < -5f)) settle()
            }
            CRASH -> {
                // plus rien ne tombe : on n'attend pas que le dernier cube ait fini de rouler
                if (sim.fallenN != fallSeen) { fallSeen = sim.fallenN; fallAt = simT }
                val still = simT - fallAt; val beaten = sim.fallenN >= sim.need
                if (simT > 0.8f && (sim.calm() || simT > 3.2f || still > (if (beaten) 0.45f else 1.1f) || sim.fallenN == sim.blocks)) settle()
            }
            PARTY -> if (st > 1.0f && orderI >= orderN) win()
        }
        if (orderI < orderN) { beat -= dt; while (beat <= 0f && orderI < orderN) { countOne(); beat += min(BEAT, TALLY / orderN) } }
        if (sim.used) powerReady = false
    }

    private fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    /** Les cubes tombent du ciel et s'empilent, du bas vers le haut. */
    private fun build() {
        val span = buildLen - 0.55f; var landed = 0
        for (i in 0 until sim.blocks) {
            val at = span * (sim.y0[i] / max(sim.top, 1f)) * 0.9f + 0.1f * SlingSim.rnd(i, 40) * span
            val t = ((st - at) / 0.5f)
            size[i] = if (t <= 0f) 0f else min(1f, t * 5f)
            val q = t.coerceIn(0f, 1f)
            // chute puis petit rebond
            val h = if (q < 0.6f) { val u = q / 0.6f; 1f - u * u } else { val u = (q - 0.6f) / 0.4f; 0.07f * 4f * u * (1f - u) }
            lift[i] = h * 9f
            if (t >= 0.6f) { landed++; if (!done[i]) { done[i] = true; SlingSound.place(sim.mat[i], bulk(i)); if (sim.mat[i] == Mat.JELLY) wvS[i] = -4f } }
        }
        if (st >= buildLen) {
            for (i in 0 until sim.blocks) { size[i] = 1f; lift[i] = 0f }
            done.fill(false); toAim()
        }
    }

    private fun toAim() { sim.go = !partied; state = AIM; st = 0f; idle = 0f; held = basket; heldS = 0f; orbitV = 0f }

    /** Le calme est revenu : on compte ce qui vient de tomber, on fait la fête si la tour est vaincue, sinon on recommence. */
    private fun settle() {
        val got = sim.fallenN - fallenBefore
        if (got > bestThrow) bestThrow = got
        powerReady = false
        if (sim.fallenN >= sim.need && !partied) {
            partied = true; state = PARTY; st = 0f
            sim.go = false; sim.party(); SlingSound.party(); Haptics.medium()
            for (q in 0 until 5) fx.confetti((q - 2) * 1.8f, 1f + sim.top * 0.5f, 1f, 22, 9f)
            startCount()
        } else { startCount(); toAim() }
    }

    private fun startCount() {
        orderN = 0
        for (i in 0 until sim.blocks) if ((sim.fallen[i] || partied) && !done[i]) order[orderN++] = i
        // de gauche à droite pour l'œil (tri simple : quelques dizaines de cubes) ; ceux qui ont disparu à la fin
        for (a in 1 until orderN) { val v = order[a]; val kv = key(v); var b = a - 1; while (b >= 0 && key(order[b]) > kv) { order[b + 1] = order[b]; b-- }; order[b + 1] = v }
        orderI = 0; beat = 0f
        spread = 3f; for (k in 0 until orderN) { val i = order[k]; if (sim.p.alive[i]) spread = max(spread, min(11f, len3(sim.p.px[i], 0f, sim.p.pz[i]))) }
    }

    private fun key(i: Int): Float { if (!sim.p.alive[i]) return 1000f + i; val a = orbit; return sim.p.px[i] * cos(a) - sim.p.pz[i] * sin(a) }

    private fun countOne() {
        val i = order[orderI++]
        done[i] = true; counted++
        if (sim.p.alive[i]) { flash[i] = 1f; fx.sparks(rx[i], ry[i] + 0.6f, rz[i], 0xFFF2A8, 4, 3f, 0.26f) }
        countSeq++
        SlingSound.count(counted)
    }

    private fun win() {
        state = WON; st = 0f; wonSeq++
        SlingSound.win(); for (q in 0 until 3) fx.confetti((q - 1) * 3f, 6f, 2f, 26, 7f)
    }

    // ------------------------------------------------------------------ la fronde
    private fun sling(dt: Float) {
        val q = min(1f, dt * 22f)
        val wantY = if (pulling) pullY else hint * 0.62f; val wantX = if (pulling) pullX else 0f
        sPullX += (wantX - sPullX) * q; sPullY += (wantY - sPullY) * q
        if (pulling && abs(sPullY - lastTick) > 0.11f) { lastTick = sPullY; SlingSound.stretch(sPullY); Haptics.tap(sPullY * 0.4f) }
        val y = yaw(); val back = 3.1f * sPullY
        val hx = -sin(y) * back; val hz = SlingSim.SLING_Z + cos(y) * back; val hy = SlingSim.SLING_Y - back * (0.16f + 0.2f * sPullY)
        if (held >= 0) {
            // élastique tendu à fond : le fruit tremble un peu
            val tr = if (sPullY > 0.85f) 0.018f * sin(time * 70f) else 0f
            heldX = hx + tr; heldY = hy; heldZ = hz; heldYaw = y; heldRoll = sin(time * 1.7f) * 0.05f * (1f - sPullY)
            pouchX = hx; pouchY = hy; pouchZ = hz; pvX = 0f; pvY = 0f; pvZ = 0f
        } else {
            // la corde lâchée vibre et revient au repos
            val h = min(dt, 0.02f)
            pvX += (-900f * pouchX - 9f * pvX) * h; pvY += (-900f * (pouchY - TIP_Y + 0.25f) - 9f * pvY) * h; pvZ += (-900f * (pouchZ - SlingSim.SLING_Z) - 9f * pvZ) * h
            pouchX += (pvX * h).coerceIn(-0.6f, 0.6f); pouchY += (pvY * h).coerceIn(-0.6f, 0.6f); pouchZ += (pvZ * h).coerceIn(-0.6f, 0.6f)
            pouchZ = pouchZ.coerceIn(SlingSim.SLING_Z - 1.6f, SlingSim.SLING_Z + 3.4f)
        }
        if (state == AIM && sPullY > 0.05f && (pulling || hint > 0f)) preview(sPullY) else pathN = 0
    }

    // ------------------------------------------------------------------ vignettes d'une seule image
    private var trailT = 0f; private var ambT = 0f
    private fun extras(dt: Float) {
        // ligne de visée : de petites perles qui avancent, et une cible là où le fruit arrivera
        if (pathN > 1) {
            val off = (time * 1.6f) % 1f; val a = min(1f, sPullY * 5f)
            for (i in 0 until pathN - 1) {
                if (i == 0) continue
                val x = pathX[i] + (pathX[i + 1] - pathX[i]) * off; val y = pathY[i] + (pathY[i + 1] - pathY[i]) * off; val z = pathZ[i] + (pathZ[i + 1] - pathZ[i]) * off
                fx.once(SlingFx.DOT, x, y, z, 0.13f + 0.05f * (i.toFloat() / pathN), 0f, 1f, 0f, 0f, 1f, 1f, 1f, a * min(1f, (i - 0.5f + off) * 0.5f))
            }
            val s = 0.75f + 0.07f * sin(time * 8f)
            if (aimHit) fx.once(SlingFx.TARGET, aimX, aimY, aimZ + 0.2f, s, 0f, 0f, 1f, time * 0.8f, 1f, 0.32f, 0.36f, a)
            else fx.once(SlingFx.TARGET, aimX, aimY, aimZ, s, 0f, 1f, 0f, time * 0.8f, 1f, 1f, 1f, a * 0.8f)
        }
        val p = sim.p
        // traînée du fruit
        trailT += dt
        val emit = trailT > 0.016f
        if (emit) trailT = 0f
        for (i in sim.blocks until p.n) if (p.alive[i] && (sim.role[i] == SlingSim.R_FRUIT || sim.role[i] == SlingSim.R_GRAPE)) {
            val v = len3(p.vx[i], p.vy[i], p.vz[i])
            if (v < 9f) continue
            val r = p.hx[i]
            for (q in 0 until (if (sim.role[i] == SlingSim.R_GRAPE) 1 else 3)) {
                val a = q * 2.1f + time * 5f; val o = r * 0.75f
                fx.once(SlingFx.STREAK, rx[i] + cos(a) * o - p.vx[i] * 0.045f, ry[i] + sin(a) * o - p.vy[i] * 0.045f, rz[i] - p.vz[i] * 0.045f, r * 0.10f,
                    p.vx[i] * 0.045f, p.vy[i] * 0.045f, p.vz[i] * 0.045f, 0f, 1f, 1f, 1f, 0.5f)
            }
            if (emit && fx.f() < 0.6f) fx.juice(rx[i], ry[i], rz[i], JUICE[sim.kind], 1, 1.2f, p.vx[i] * 0.2f, p.vy[i] * 0.2f, p.vz[i] * 0.2f)
            if (emit && sim.kind == Fruit.PINEAPPLE && sim.used) fx.sparks(rx[i], ry[i], rz[i], 0xFFE27A, 2, 6f, 0.24f)
            if (emit && sim.kind == Fruit.BANANA && sim.used) fx.sparks(rx[i], ry[i], rz[i], 0xFFF3A0, 1, 1f, 0.3f)
        }
        // l'air du décor : flocons, pollen, petites étoiles
        ambT += dt
        if (ambT > (if (world == Worlds.SNOW) 0.03f else 0.16f)) {
            ambT = 0f
            val x = fx.s() * 11f; val z = -6f + fx.f() * 24f
            when (world) {
                Worlds.SNOW -> fx.emit(SlingFx.FLAKE, x, 9f + fx.f() * 3f, z, 0.5f + fx.s() * 0.5f, -1.6f, fx.s() * 0.4f, 0.05f + 0.05f * fx.f(), 0.05f, 6f, 0xFFFFFF, 0.95f, 0f, 0f)
                Worlds.MEADOW -> fx.emit(SlingFx.FLAKE, x, 0.5f + fx.f() * 4f, z, 0.4f, 0.12f, fx.s() * 0.3f, 0.035f, 0.03f, 4f, 0xFFF7C8, 0.8f, 0f, 0f)
                Worlds.SKY -> fx.emit(SlingFx.SPARK, x, 1f + fx.f() * 7f, z, 0f, 0.2f, 0f, 0.14f, 0f, 1.6f, 0xFFF0C0, 0.5f, 0f, 0f)
            }
        }
    }

    // ------------------------------------------------------------------ la caméra
    /** Ressort amorti (sans à-coup au changement de plan) : rend la nouvelle valeur, garde la vitesse dans [cv]. */
    private fun damp(cur: Float, to: Float, i: Int, tm: Float, dt: Float): Float {
        val w = 2f / tm; val x = w * dt; val e = 1f / (1f + x + 0.48f * x * x + 0.235f * x * x * x)
        val d = cur - to; val t = (cv[i] + w * d) * dt
        cv[i] = (cv[i] - w * t) * e
        return to + (d + t) * e
    }

    private fun camera(dt: Float) {
        val tall = ((1.15f - aspect) / 0.6f).coerceIn(0f, 1f)            // 1 : portrait
        val wantFov = 36f + 20f * tall
        val hw = tan(wantFov * PI.toFloat() / 360f) * aspect              // demi-largeur vue à une unité de distance
        val wide = if (state == WON) max(tower.width / 2f, spread * 0.8f) + 1.2f else max(tower.width, 4f) / 2f + 1.6f
        val top = max(if (sim.rides.n > 0) max(sim.top, tower.height) else sim.top, 4f)
        val hh = tan(wantFov * PI.toFloat() / 360f)
        /** Recul pour voir la tour entière, en largeur et en hauteur. */
        val fit = max(wide / (hw * roomW), (top * (if (roomH < 0.8f) 0.5f else 0.62f) + (if (roomH < 0.8f) 0.7f else 1.4f)) / (hh * roomH)).coerceIn(9f, if (roomH < 0.8f) 38f else 27f)
        var px: Float; var py: Float; var pz: Float; var tx: Float; var ty: Float; var tz: Float; var tm: Float
        var f = wantFov
        when (state) {
            MENU, WON -> {
                orbitV += ((if (state == MENU) 0.16f else 0.3f) - orbitV) * min(1f, dt * 1.5f)
                orbit += orbitV * dt
                val r = fit * (if (state == MENU) 1.1f else 1.05f)
                px = sin(orbit) * r; pz = cos(orbit) * r; py = 2.6f + r * 0.2f
                tx = 0f; ty = (if (state == MENU) top else sim.height()) * 0.5f; tz = 0f; tm = 0.9f
            }
            FLY -> {
                // derrière le fruit, un peu au-dessus et de côté : on voit la tour arriver
                val z = max(lastZ, 1f)
                px = lastX * 0.6f - orbitDir * (1.2f + 0.10f * (SlingSim.SLING_Z - z)); py = max(lastY + 1.3f, 3.2f) + 0.6f * tall; pz = z + 5.6f + 3.4f * tall
                tx = lastX * 0.45f; ty = (lastY + top * 0.45f) * 0.5f; tz = min(z - 6f, 0f) ; tm = 0.30f; f = wantFov + 5f
            }
            CRASH, PARTY -> {
                // on tourne autour de l'écroulement ; au ralenti la caméra, elle, garde son allure
                val goal = when (state) { CRASH -> 0.42f; PARTY -> 0.5f; else -> 0f }
                orbitV += (goal - orbitV) * min(1f, dt * 3f)
                orbit += orbitV * orbitDir * -1f * dt
                val r = fit
                px = sin(orbit) * r; pz = cos(orbit) * r; py = 2.4f + r * 0.14f
                val h = sim.height()
                tx = 0f; ty = max(h, top * 0.45f) * 0.42f; tz = 0f
                tm = if (state == CRASH) 0.42f else 0.6f
            }
            else -> {
                // viser : derrière la fronde. En paysage, un peu de côté : la fronde à gauche, la tour au milieu
                val side = 1f - tall
                orbit = atan2(sin(orbit), cos(orbit)) * (1f - min(1f, dt * 2.6f))
                val y = yaw()
                val back = 7.6f + 1.6f * tall + 1.1f * sPullY
                px = 2.9f * side - sin(y) * 3.4f; pz = SlingSim.SLING_Z + back; py = 4.0f + 1.4f * tall + 0.25f * sPullY
                tx = 0.75f * side + sin(y) * 4f; ty = 2.55f - 0.55f * tall + top * 0.10f; tz = 0f
                tm = if (pulling) 0.22f else 0.55f
                f = if (tall > 0.5f) wantFov else wantFov + 3f
                // on revient d'avoir compté : la caméra contourne la tour, elle ne la traverse pas
                val c = cos(orbit); val s = sin(orbit); val ax = px; val az = pz; px = ax * c + az * s; pz = az * c - ax * s
                val bx = tx; tx = bx * c + tz * s; tz = tz * c - bx * s
                if (abs(orbit) > 0.15f) tm = 0.32f
            }
        }
        if (snap) {
            snap = false; cv.fill(0f)
            camX = px; camY = py; camZ = pz; tgtX = tx; tgtY = ty; tgtZ = tz; fov = f
        } else {
            camX = damp(camX, px, 0, tm, dt); camY = damp(camY, py, 1, tm, dt); camZ = damp(camZ, pz, 2, tm, dt)
            tgtX = damp(tgtX, tx, 3, tm * 0.8f, dt); tgtY = damp(tgtY, ty, 4, tm * 0.8f, dt); tgtZ = damp(tgtZ, tz, 5, tm * 0.8f, dt)
            fov = damp(fov, f, 6, 0.5f, dt)
        }
        clearNear += ((if (state == AIM || state == BUILD || state == FLY) 0f else 12f) - clearNear) * min(1f, dt * 4f)
        shake *= exp(-dt * 7f)
    }

    /** Place à l'écran (fractions) ce que l'interface montre : le fruit de la fronde. [m] : vue-projection. */
    fun project(m: FloatArray) {
        val w = m[3] * heldX + m[7] * heldY + m[11] * heldZ + m[15]
        if (w > 0.1f) { heldSx = 0.5f + 0.5f * (m[0] * heldX + m[4] * heldY + m[8] * heldZ + m[12]) / w; heldSy = 0.5f - 0.5f * (m[1] * heldX + m[5] * heldY + m[9] * heldZ + m[13]) / w }
    }
}
