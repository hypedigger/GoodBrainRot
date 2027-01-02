package com.goodbrainrot.app.ui.run

import com.goodbrainrot.app.ui.broom.Kind
import com.goodbrainrot.app.ui.broom.PIF
import com.goodbrainrot.app.ui.broom.cs
import com.goodbrainrot.app.ui.broom.lerp
import com.goodbrainrot.app.ui.broom.rnd
import com.goodbrainrot.app.ui.broom.sn
import com.goodbrainrot.app.ui.broom.step01
import com.goodbrainrot.app.ui.mascot.Costume
import com.goodbrainrot.app.ui.mascot.Mascot
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.tan
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// La course — la mise en scène : habille la mine tronçon par tronçon, place la caméra, le héros et le dinosaure, allume les
// lanternes, et remplit l'image à dessiner. Ne connaît ni l'écran ni les doigts.
// ===========================================================================

/** Un tronçon habillé : sa roche et tout ce qui y est posé pour de bon. */
internal class RunSet(val index: Int, val slice: RunSlice, val n: Int, val kind: IntArray, val inst: FloatArray, val lamps: FloatArray, val glows: FloatArray)

/** Garnit un tronçon ; tourne hors du fil de dessin. */
internal class RunDresser(private val path: RunPath, private val pieces: List<Piece>, ranks: List<Rank>, private val seed: Int) {
    private val rock = RunRock(path).also { it.ranks = ranks }; private val ranks = ranks; private val shot = RunShot(); private val lamps = ArrayList<Float>(); private val glows = ArrayList<Float>(); private val p = FloatArray(3); private var salt = 0
    private fun r(): Float = rnd(salt++, seed); private fun r(a: Float, b: Float) = a + (b - a) * r()
    private fun piece(s: Float): Piece { var i = pieces.size - 1; while (i > 0 && pieces[i].at > s) i--; return pieces[i] }
    private fun put(k: Kind, s: Float, x: Float, y: Float, size: Float = 1f, turn: Float = 0f, stretch: Float = 1f, ax: Float = 0f, az: Float = 0f, glow: Float = 0f) {
        path.point(s, x, y, p); val h = (-path.angle(s) + turn) / 2f; val c = cs(h); val sn1 = sn(h)
        // tour autour de y, puis bascule autour de x ou de z
        val a = ax / 2f; val b = az / 2f; val ca = cs(a) * cs(b); val qx = sn(a) * cs(b); val qz = cs(a) * sn(b); val qy = -sn(a) * sn(b)
        shot.put(k, p[0], p[1], p[2], size, c * qx + sn1 * qz, c * qy + sn1 * ca, c * qz - sn1 * qx, c * ca - sn1 * qy, stretch = stretch, phase = r(), glow = glow)
    }
    private fun lamp(s: Float, x: Float, y: Float, reach: Float, cr: Float, cg: Float, cb: Float) { path.point(s, x, y, p); for (v in floatArrayOf(p[0], p[1], p[2], reach, cr, cg, cb)) lamps += v }
    private fun glow(kind: Int, s: Float, x: Float, y: Float, size: Float, rgb: Int, a: Float, wide: Float = 1f, angle: Float = 0f) { path.point(s, x, y, p); for (v in floatArrayOf(kind.toFloat(), p[0], p[1], p[2], size, rgb.toFloat(), a, wide, angle, r())) glows += v }
    /** Une lanterne allumée, son pied en ([x], [y]). */
    private fun lantern(s: Float, x: Float, y: Float, size: Float, force: Float = 1f) { put(RunProps.lantern, s, x, y, size, turn = r(-0.6f, 0.6f)); val f = y + 0.33f * size; lamp(s, x, f + 0.12f, 9.5f, 6.4f * force, 3.45f * force, 1.50f * force); glow(RunShot.FLAME, s, x, f, 0.105f * size, 0xFFFFFF, 1f); glow(RunShot.HALO, s, x, f, 1.05f * size, 0xFF9A40, 0.42f); glow(RunShot.HALO, s, x, f, 0.36f * size, 0xFFD690, 0.55f) }
    private fun crystals(s: Float, x: Float, y: Float, size: Float, lean: Float = 0f) { val v = (r() * 3f).toInt().coerceIn(0, 2); put(RunProps.gems[v], s, x, y, size, turn = r(0f, 6.2f), az = lean); lamp(s, x, y + 0.9f * size, 3.6f + 1.9f * size, 0.22f * size, 1.75f * size, 1.55f * size); glow(RunShot.HALO, s, x, y + 0.7f * size, 1.9f * size, 0x3FD6C6, 0.16f) }

    fun dress(index: Int): RunSet {
        salt = index * 7919; shot.clear(); lamps.clear(); glows.clear(); val from = index * RunRock.LEN; val to = from + RunRock.LEN; val slice = rock.slice(from); fun gap(s: Float, m: Float) = ranks.any { it.gap > 0f && s > it.at - m && s < it.end + m }
        // la voie
        var s = floor(from / 0.56f + 1f) * 0.56f; while (s < to) { if (!gap(s, 0.12f)) put(RunProps.sleepers[(r() * 3f).toInt().coerceIn(0, 2)], s, r(-0.07f, 0.07f), r(-0.012f, 0.006f), turn = r(-0.045f, 0.045f), az = r(-0.008f, 0.008f), glow = VOIE); s += 0.56f }
        for (k in ranks) if (k.gap > 0f) { if (k.at >= from && k.at < to) put(RunProps.broken, k.at, 0f, 0f, glow = 2f * VOIE); if (k.end >= from && k.end < to) put(RunProps.broken, k.end, 0f, 0f, turn = PIF, glow = 2f * VOIE) }
        s = from; while (s < to) { val f = piece(s); when (f.place) { Place.LEDGE -> ledge(s, f); Place.VIADUCT -> viaduct(s, f); Place.GALLERY -> gallery(s, f); Place.TURN -> Unit }; s += 1f }
        for (t in pieces) if (t.place == Place.TURN && t.at >= from && t.at < to) turn(t)
        val kinds = shot.kind.copyOf(shot.ni); val inst = shot.inst.copyOf(shot.ni * RunShot.INST); return RunSet(index, slice, shot.ni, kinds, inst, lamps.toFloatArray(), glows.toFloatArray())
    }
    private fun every(s: Float, step: Int, off: Int = 0) = Math.floorMod(s.toInt() + off, step) == 0
    private fun ledge(s: Float, f: Piece) {
        val sd = f.side.toFloat(); val land = path.form(s, if (sd > 0f) RunPath.L else RunPath.R); val lake = path.form(s, if (sd > 0f) RunPath.R else RunPath.L); val hi = path.form(s, RunPath.H); val calm = !gapNear(s)
        if (every(s, 7, 3) && calm && s !in 2f..15f) { put(RunProps.stump, s, sd * 2.34f, 0f); lantern(s, sd * 2.34f, 0.385f, 1.32f) }
        if (every(s, 5)) put(RunProps.trestle, s, 0f, 0f)
        if (every(s, 13, 8)) { crystals(s, -sd * (land - 2.2f), rock.floorAt(s, -sd * (land - 2.2f)) - 0.1f, r(1.1f, 1.7f), sd * -0.2f) }
        if (every(s, 23, 5) && lake > 18f) crystals(s, sd * (lake - 6.5f), RunPath.WATER - 0.2f, r(2.6f, 4.0f))
        if (every(s, 31, 13) && lake > 18f) { val x = sd * r(8f, 11f); put(RunProps.boulders[0], s, x, RunPath.WATER - 0.1f, 1.9f, turn = r(0f, 6f)); crystals(s, x, RunPath.WATER + 0.7f, 1.1f) }
        if (r() < 0.55f) { val x = -sd * r(3.3f, land - 1.6f); put(RunProps.boulders[(r() * 3f).toInt().coerceIn(0, 2)], s, x, rock.floorAt(s, x) + 0.02f, r(0.22f, 0.75f), turn = r(0f, 6f)) }
        for (k in 0..2) { val x = -sd * r(2.55f, land - 1f); put(RunProps.tuft, s + r(), x, rock.floorAt(s, x), r(0.7f, 1.5f), turn = r(0f, 6f)) }
        if (r() < 0.5f) { val x = sd * r(2.5f, 3.6f); put(RunProps.tuft, s, x, rock.floorAt(s, x), r(0.8f, 1.4f), turn = r(0f, 6f)) }
        if (r() < 0.45f) { val x = sd * r(3.9f, 6.5f); put(RunProps.boulders[(r() * 3f).toInt().coerceIn(0, 2)], s, x, RunPath.WATER - 0.05f, r(0.5f, 1.3f), turn = r(0f, 6f)) }
        if (every(s, 5, 2)) put(RunProps.root, s, -sd * (land - 1.3f), rock.floorAt(s, -sd * (land - 1.3f)), r(1.1f, 1.7f), turn = sd * PIF / 2f + r(-0.4f, 0.4f))
        fangs(s, hi, max(land, 9f)); if (every(s, 11, 4) && lake > 18f && s > f.at + 5f) { val x = sd * (lake - 4.6f); val y = r(2.4f, 6.5f); put(RunProps.huts[(r() * 2f).toInt().coerceIn(0, 1)], s, x, y, r(1.1f, 1.4f), turn = -sd * PIF / 2f + r(-0.3f, 0.3f)); lamp(s, x - sd * 2.4f, y + 1.0f, 8f, 4.6f, 2.1f, 0.6f); glow(RunShot.HALO, s, x - sd * 1.9f, y + 1.2f, 1.7f, 0xFF9A40, 0.30f) }
        if (abs(s - f.at - floor(f.len * 0.7f)) < 0.5f) sky(s, sd * 3f, hi)
    }
    private fun viaduct(s: Float, f: Piece) {
        val hi = path.form(s, RunPath.H); val l = path.form(s, RunPath.L); val r1 = path.form(s, RunPath.R); if (every(s, 5) && path.form(s, RunPath.UNDER) > 0.4f) put(RunProps.trestle, s, 0f, 0f)
        if (every(s, 7, 2) && !gapNear(s)) { val sd = if (every(s, 14, 2)) 1f else -1f; put(RunProps.stump, s, sd * 2.34f, 0f); lantern(s, sd * 2.34f, 0.385f, 1.32f) }
        if (every(s, 13, 6)) crystals(s, -(l - 5.5f), RunPath.WATER - 0.2f, r(2.2f, 3.4f)); if (every(s, 15, 2)) crystals(s, r1 - 5.5f, RunPath.WATER - 0.2f, r(2.2f, 3.4f)); if (r() < 0.6f) { val x = (if (r() < 0.5f) -1f else 1f) * r(4.4f, 12f); put(RunProps.boulders[(r() * 3f).toInt().coerceIn(0, 2)], s, x, RunPath.WATER - 0.1f, r(0.6f, 1.9f), turn = r(0f, 6f)) }
        fangs(s, hi, min(l, r1)); if (abs(s - f.at - floor(f.len * 0.6f)) < 0.5f) sky(s, -3f, hi)
    }
    private fun gallery(s: Float, f: Piece) {
        val i = (s - f.at); if (i < 1f || i > f.len - 0.5f) return
        if (every(s - floor(f.at), 4, 3)) { put(RunProps.frame, s, 0f, 0f); if (every(s - floor(f.at), 8, 3)) lantern(s, if (every(s - floor(f.at), 16, 3)) 1.72f else -1.72f, 2.62f, 1.1f, 1.25f) } else if (every(s - floor(f.at), 4, 1)) put(RunProps.lagging, s, 0f, 0f)
        if (r() < 0.3f) { val x = (if (r() < 0.5f) -1f else 1f) * r(2.7f, 3.0f); put(RunProps.tuft, s, x, -0.35f, r(0.6f, 1f), turn = r(0f, 6f)) }
    }
    private fun turn(t: Piece) {
        val d = if (t.bend > 0f) 1f else -1f; path.point(t.at, 0f, 0f, p); val a = path.angle(t.at); val fx = sn(a); val fz = -cs(a); val x = p[0] + fx * 9.4f; val z = p[2] + fz * 9.4f; shot.put(RunProps.arrows[if (d > 0f) 1 else 0], x, -0.1f, z, 1.12f, yaw = -a)
        for (e in intArrayOf(-1, 1)) { val rx = cs(a) * 2.6f * e; val rz = sn(a) * 2.6f * e; val lx = x + rx - fx * 0.5f; val lz = z + rz - fz * 0.5f; shot.put(RunProps.stump, lx, 0f, lz); shot.put(RunProps.lantern, lx, 0.385f, lz, 1.3f); for (v in floatArrayOf(lx, 0.95f, lz, 8f, 5.4f, 2.55f, 0.82f)) lamps += v; for (g in arrayOf(floatArrayOf(1f, lx, 0.81f, lz, 0.14f, 0xFFFFFF.toFloat(), 1f, 1f, 0f, r()), floatArrayOf(0f, lx, 0.81f, lz, 1.35f, 0xFF9A40.toFloat(), 0.42f, 1f, 0f, 0f))) for (v in g) glows += v }
        for (m in floatArrayOf(5.5f, 11f)) { put(RunProps.stump, t.at + m, -d * 2.34f, 0f); lantern(t.at + m, -d * 2.34f, 0.385f, 1.3f) }; crystals(t.at + 8f, -d * 3.4f, -0.3f, 0.8f)
    }
    private fun fangs(s: Float, hi: Float, w: Float) { if (r() < 0.8f) { val x = r(-0.75f, 0.75f) * w; val u = x / w; put(RunProps.fang, s, x, hi * sqrt(max(0f, 1f - u * u * 0.8f)) + 0.2f, r(1.6f, 4.2f), turn = r(0f, 6f), stretch = r(0.8f, 1.3f), ax = PIF) } }
    /** Le trou de la voûte, et la clarté qui en tombe. */
    private fun sky(s: Float, x: Float, hi: Float) { glow(RunShot.HOLE, s, x, hi - 1.6f, 3.1f, 0xC2E4E2, 0.95f, 1.35f); glow(RunShot.HALO, s, x, hi - 2f, 9f, 0x5FA8A8, 0.22f); glow(RunShot.SHAFT, s, x * 0.8f, hi * 0.5f - 2f, hi * 0.62f, 0x8FD0CC, 0.13f, 0.30f, -0.12f) }
    private fun gapNear(s: Float) = ranks.any { it.gap > 0f && s > it.at - 0.8f && s < it.end + 0.8f }
}

/** La clarté ajoutée à la voie et aux obstacles, pour les lire d'un coup d'œil même en plein jour. */
private const val VOIE = -0.34f
/** Quand la langue arrive (s après la fin), et le temps d'une deuxième. Où se pose le casque. La lueur de chaque pouvoir. */
internal const val WET = 1.45f; internal const val LAP = 0.86f; /** BrainRot, tel que la langue en fait le tour ; et où vient le bout du museau : devant, de côté. */ private const val GIRTH = 0.64f; private const val TALL = 0.56f; private const val BELLY = 0.60f; private val MUZZLE = floatArrayOf(0.2f, 1.02f); private const val HAT = 1.20f; private const val AXIS = 0.35f; private const val RUB = 26; private val GLOW = intArrayOf(0xFF6A4A, 0xFFB43C, 0xFFD25A, 0x9BE86A)
/** Sa taille, et les boules qui font son ombre douce : bassin, poitrail, tête, pieds. */
private const val SIZE = 0.86f; private val BONE = intArrayOf(RunDino.HIPS, RunDino.CHEST, RunDino.HEAD, RunDino.TOE_L, RunDino.TOE_R); private val BALL = floatArrayOf(0f, 2.7f, -0.6f, 0.95f, 0f, 2.7f, 0.9f, 1.05f, 0f, 4.1f, 3.3f, 0.85f, 0.76f, 0.2f, 0.3f, 0.36f, -0.76f, 0.2f, 0.3f, 0.36f)
private const val LISIBLE = -0.62f

internal class RunStage(val sim: RunSim, private val worker: Executor, private val drop: (RunSlice) -> Unit = {}) {
    val shot = RunShot(); val hero = RunHero(Mascot(7).also { it.costume = Costume.EXPLORER }); val dino = DinoPose()
    private val sets = ConcurrentHashMap<Int, RunSet>(); private val asked = HashSet<Int>(); private val path = sim.path; private val p = FloatArray(3); private val q = FloatArray(3); private var t = 0f
    private val rock = RunRock(path); private var envAt = -999f
    // la caméra
    private var cx = 0f; private var cy = 3f; private var cs1 = 0f; private var shake = 0f; private var intro = 0f; private var landed = 0f; private var titled = if (sim.pilot) 1f else 0f
    // le dinosaure : où il est par rapport au héros
    private var dAhead = -4.6f; private var dSide = -4.4f; private var dSplash = 0f; var dinoThere = true; private set
    /** Poussières, éclaboussures, éclats : place, vitesse, âge, durée, sorte, taille, couleur. */
    private val bits = FloatArray(BITS * 12); private var nb = 0; private var salt = 0
    private fun r() = rnd(salt++, 77); private fun r(a: Float, b: Float) = a + (b - a) * r()
    private fun bit(kind: Int, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float, size: Float, rgb: Int, grav: Float) { val o = (nb++ % BITS) * 12; bits[o] = x; bits[o + 1] = y; bits[o + 2] = z; bits[o + 3] = vx; bits[o + 4] = vy; bits[o + 5] = vz; bits[o + 6] = 0f; bits[o + 7] = life; bits[o + 8] = kind.toFloat(); bits[o + 9] = size; bits[o + 10] = rgb.toFloat(); bits[o + 11] = grav }

    /** Prépare les tronçons qui approchent ; [now] : tout de suite, sur ce fil. */
    fun prepare(now: Boolean = false, reach: Int = 9) { val c = floor(sim.s / RunRock.LEN).toInt(); for (i in c - 2..c + reach) if ((i + 1) * RunRock.LEN < path.end - 6f && asked.add(i)) { val d = RunDresser(path, ArrayList(sim.course.pieces), ArrayList(sim.course.ranks), sim.seed); val go = Runnable { sets[i] = d.dress(i) }; if (now) go.run() else worker.execute(go) }
        for (k in sets.keys) if (k < c - 3) sets.remove(k)?.let { drop(it.slice) } }
    /** Rend la mémoire de tout ce qui est taillé. */
    fun close() { for (k in sets.keys) sets.remove(k)?.let { drop(it.slice) } }
    /** Vrai l'image où le dinosaure pose une patte, assez près pour qu'on l'entende. */
    val step get() = dino.step != 0 && sim.running
    val ahead get() = dAhead
    fun ready(): Boolean { val c = floor(sim.s / RunRock.LEN).toInt(); return (c - 1..c + 5).all { sets.containsKey(it) } }

    /** Le héros est déjà à sa taille quand le rideau se lève. */
    init { repeat(60) { hero.update(1f / 60f, 0f, false, 0f, false, false, 0f, 0f) } }

    fun frame(dt: Float, aspect: Float) {
        t += dt; val f = shot; f.clear(); f.time = t; f.sway = t; prepare(); val s = sim.s + sim.ahead; val tall = step01(1.3f, 0.7f, aspect); if (sim.running) { if (intro < 0.5f && intro + dt >= 0.5f) extra += Cue.ROAR; intro += dt }
        // le héros
        path.point(s, lane, sim.y, p); val yaw = path.angle(s); fin = if (sim.over) fin + dt else 0f; slip = if (sim.over) (min(sim.side * flank, -0.35f) - sim.side * flank) * flank * step01(0.05f, 0.45f, fin) else 0f; if (!sim.over) shift = 0f; ride += ((if (sim.riding) 1f else 0f) - ride) * (1f - exp(-dt * 6f)); val run = (sim.speed / 5f).coerceIn(0f, 1f); val drift = ((sim.lane * RunCourse.LANE - lane) / RunCourse.LANE).coerceIn(-1f, 1f)
        hero.update(dt, sim.speed * dt * 1.72f / (1f + 0.055f * sim.speed), sim.jumping, sim.rise, sim.sliding, sim.stumbling, drift, run * (1f - ride), ride, step01(WET, WET + 0.25f, fin), step01(0.15f, 0.5f, fin) * step01(WET + 0.1f, WET, fin)); f.hero = hero.m; f.heroRoll = 0f; f.heroPitch = 0f; f.heroAt[0] = p[0]; f.heroAt[1] = p[1] + hero.bob + 0.01f; f.heroAt[2] = p[2]; f.heroYaw = yaw + drift * 0.30f; f.heroBlink = false
        val hx = p[0]; val hy = p[1]; val hz = p[2]
        for (c in sim.cues) cue(c, hx, hy, hz, yaw)
        companion(dt, s, yaw, tall); if (ride > 0.01f) mount(hx, hy, hz); if (sim.over) lick(dt, yaw); if (sim.power == Power.HELMET) helmet()
        if (sim.over) { path.point(s + lerp(5.0f, 6.6f, tall), lane - flank * lerp(1.1f, 0.6f, tall), 1.35f, q); way[0] = q[0]; way[1] = q[2] }
        scenery(f, s); camera(dt, s, yaw, tall, aspect); lights(f, s, yaw); particles(dt)
        // l'ombre des corps
        java.util.Arrays.fill(f.balls, 0f); ball(0, f.heroAt[0], f.heroAt[1] + 0.62f, f.heroAt[2], 0.60f); if (dinoThere) { for (i in 0..4) { dino.spot(BONE[i], BALL[i * 4], BALL[i * 4 + 1], BALL[i * 4 + 2], q); ball(i + 1, q[0], q[1], q[2], BALL[i * 4 + 3] * SIZE) } }
    }
    /** Le casque suit la tête : il s'étire, se penche et se couche avec elle. */
    private fun helmet() {
        val f = shot; val a = PIF - f.heroYaw; val n = hero.nod; val r = hero.tip; val h = HAT * hero.stretch.coerceIn(0.6f, 1.5f) + 0.05f - AXIS; val u = cs(n) * cs(r) * h; val w = sn(n) * cs(r) * h; val v = -sn(r) * h
        val c = cs(a / 2f); val s = sn(a / 2f); val cp = cs(n / 2f); val sp = sn(n / 2f); val cr = cs(r / 2f); val sr = sn(r / 2f); val x = c * sp; val y = s * cp; val z = -s * sp; val k = c * cp
        f.put(RunProps.gifts[1], f.heroAt[0] + v * cs(a) + w * sn(a), f.heroAt[1] + AXIS + u, f.heroAt[2] - v * sn(a) + w * cs(a), 1.70f, x * cr + y * sr, y * cr - x * sr, k * sr + z * cr, k * cr - z * sr, glow = 0.10f)
    }
    /** Le héros grimpe sur la tête, entre les cornes ; en descendant, il retombe sur la voie. */
    private fun mount(hx: Float, hy: Float, hz: Float) { val f = shot; dino.spot(RunDino.HEAD, 0f, 4.70f, 2.62f, q); val k = step01(0f, 1f, ride); f.heroAt[0] = lerp(hx, q[0], k); f.heroAt[1] = lerp(hy + hero.bob, q[1], k) + 1.1f * k * (1f - k) * 4f * 0.5f; f.heroAt[2] = lerp(hz, q[2], k); f.heroYaw = lerp(f.heroYaw, dino.yaw, k) }
    /** La fin : figée face à l'image, la gueule s'ouvre derrière elle… et c'est une grande léchouille. */
    private fun lick(dt: Float, yaw: Float) {
        val f = shot; val turn = step01(0f, 0.45f, fin); f.heroYaw = yaw + 0.22f * flank * turn; val x = f.heroAt[0]; val y = f.heroAt[1]; val z = f.heroAt[2]; for (n in 0..1) { val a = WET + n * LAP; if (fin in a..(a + 0.42f)) { f.heroRoll = -flank * 0.22f * sn((fin - a) / 0.42f * PIF); for (i in 0..1) bit(RunShot.DOT, x + r(-0.5f, 0.5f), y + r(0.4f, 1.5f), z + r(-0.5f, 0.5f), r(-1.6f, 1.6f), r(0.8f, 3.2f), r(-1.6f, 1.6f), r(0.4f, 0.8f), r(0.04f, 0.10f), 0xCFEFF2, 7f) } }
        path.point(sim.s + 2.3f, lane - flank * 1.0f, 2.2f, p); f.light(p[0], p[1], p[2], 8f, 4.6f * turn, 3.5f * turn, 2.5f * turn)
        if (fin >= WET && fin - dt < WET || fin >= WET + LAP && fin - dt < WET + LAP) extra += Cue.LICK; if (fin >= 0.55f && fin - dt < 0.55f) extra += Cue.GULP
    }
    /** Ce que l'image ajoute aux bruits du jeu. */
    val extra = ArrayDeque<Cue>()
    private var fin = 0f; private var ride = 0f; private var flank = -1f; private var nudge = 0f
    private fun ball(i: Int, x: Float, y: Float, z: Float, r: Float) { val b = shot.balls; b[i * 4] = x; b[i * 4 + 1] = y; b[i * 4 + 2] = z; b[i * 4 + 3] = r }

    private fun cue(c: Cue, x: Float, y: Float, z: Float, yaw: Float) { when (c) {
        Cue.LAND -> { landed = 1f; for (i in 0..6) bit(RunShot.DUST, x + r(-0.4f, 0.4f), y + 0.08f, z + r(-0.3f, 0.3f), r(-1f, 1f), r(0.2f, 0.7f), r(-1f, 1f), r(0.35f, 0.6f), r(0.18f, 0.34f), 0x7A6550, 0f) }
        Cue.NUGGET -> for (i in 0..5) bit(RunShot.STAR, x + r(-0.2f, 0.2f), y + 0.6f + r(-0.2f, 0.3f), z, r(-1.6f, 1.6f), r(0.8f, 3f), r(-1f, 1f), r(0.25f, 0.5f), r(0.07f, 0.16f), 0xFFD36A, 5f)
        Cue.HIT, Cue.FALL, Cue.CLANG, Cue.SMASH -> { shake = max(shake, if (c == Cue.SMASH) 0.7f else 0.9f); if (c != Cue.FALL) burst(x, y, z, yaw); for (i in 0..9) bit(RunShot.DUST, x + r(-0.5f, 0.5f), y + r(0.1f, 0.8f), z + r(-0.4f, 0.4f), r(-1.6f, 1.6f), r(0.3f, 1.8f), r(-1.6f, 1.6f), r(0.4f, 0.8f), r(0.22f, 0.45f), 0x7A6550, 0.5f) }
        Cue.POWER -> for (i in 0..15) { val a = i / 16f * 2f * PIF; bit(RunShot.STAR, x, y + 0.8f, z, sn(a) * r(1.5f, 3f), r(0.5f, 3.2f), cs(a) * r(1.5f, 3f), r(0.4f, 0.8f), r(0.10f, 0.22f), 0xFFE08A, 4f) }
        else -> Unit } }
    /** Le bois et les cailloux volent vers l'avant et sur les côtés. */
    private fun burst(x: Float, y: Float, z: Float, yaw: Float) { for (i in 0..8) { val o = (nr++ % RUB) * 8; val out = r(-3.4f, 3.4f); val fw = sim.speed * r(0.5f, 1.3f); rubble[o] = x + r(-1.3f, 1.3f); rubble[o + 1] = r(0.3f, 1.5f); rubble[o + 2] = z + r(-0.4f, 0.4f); rubble[o + 3] = cs(yaw) * out + sn(yaw) * fw; rubble[o + 4] = r(2.5f, 7f); rubble[o + 5] = sn(yaw) * out - cs(yaw) * fw; rubble[o + 6] = if (i % 3 == 2) r(0.10f, 0.22f) else -r(0.6f, 1.25f); rubble[o + 7] = 1.7f } }

    /** Le dinosaure court à côté quand la mine s'ouvre ; aux passages étroits, il se laisse distancer et suit par derrière. */
    private fun companion(dt: Float, s: Float, yaw: Float, tall: Float) {
        val calm = if (sim.mode.id == 0) 1f else 0f; val v = max(3f, sim.speed); val from = s + min(0f, dAhead) - 1f; var free = 0f; while (free < 40f && open(max(0f, s + free))) free += 2f; val here = open(max(0f, s)); val piece = sim.course.pieceAt(max(0f, s + max(0f, dAhead)))
        val want = if (sim.heels > 0.15f && here) lerp(5f, 2.2f, sim.heels) else lerp(4.9f, 9.4f + 1.6f * calm, tall) * RunFear.away; val go = here && free > want + v * 1.15f && intro > 1.5f; val aim0 = if (go) want else if (intro <= 1.5f) -4.6f else -7.6f
        val up = sim.riding; if (up || ride > 0.25f || sim.over) Unit else if (abs(dSide) > 0.8f) flank = sign(dSide)
        val aim = if (sim.over) -4.3f else if (up) -3.2f else aim0; val rate = if (up || sim.over) 15f else if (go) 4.2f + (if (dAhead < 0f) 4.4f else 0f) else 9f; val d = aim - dAhead; dAhead += d.coerceIn(-rate * dt, rate * dt) * min(1f, abs(d) * 0.8f + 0.15f); if (dAhead < -6.6f && !here && !up) { dSide = sideOf(piece); flank = sign(dSide) }
        val sd = sideOf(sim.course.pieceAt(max(0f, s + max(0f, dAhead) + 6f))); if (sd != flank && dAhead < -6f) { dSide = sd * 4.2f; flank = sd }; val far0 = (lerp(4.5f, 4.15f + 0.55f * calm, tall) + lerp(0.9f, 2.1f, tall) * step01(6.5f, 3f, dAhead) + lerp(1.2f, 0.5f, tall) * max(0f, lane * flank / RunCourse.LANE) + min(1.6f, 5f * max(0f, (path.angle(max(0f, s + 14f)) - path.angle(max(0f, s))) * flank))) * flank; val far = if (up) 0f else if (sim.over) lane + flank * (if (piece.place == Place.GALLERY || piece.place == Place.TURN) 1.15f else lerp(2.15f, 1.55f, tall)) else far0; dSide += (far - dSide) * (1f - exp(-dt * (if (up || sim.over) 7f else if (abs(dSide) < 3f) 5f else 2.5f))); dinoThere = dAhead > -7.2f; if (sim.over && fin < dt * 1.5f && dAhead < -7f) dAhead = -7f
        if (!up && !sim.over) nudge *= exp(-dt * 4f); val ds = s + dAhead + nudge; val x0 = dSide + shift; path.point(ds, x0, 0f, p); val wet = step01(0.3f, 0.8f, path.form(max(0f, ds), if (dSide < 0f) RunPath.DL else RunPath.DR) * 0f + path.form(max(0f, ds), RunPath.UNDER)); val ground = lerp(lerp(rock.floorAt(max(0f, ds), dSide), -3.25f, wet), 0f, if (sim.over) step01(0f, 0.3f, fin) else step01(2.6f, 1.4f, abs(dSide)))
        dino.x = p[0]; dino.z = p[2]; dino.y += (ground - dino.y) * (1f - exp(-dt * (if (up || sim.over) 14f else 7f))); if (abs(ground - dino.y) > 4f) dino.y = ground; dino.scale = SIZE; dino.yaw = path.angle(max(0f, ds)) - (if (sim.over) flank * 0.20f else flank * lerp(0.06f, 0.16f, step01(0f, 3f, dAhead)) * step01(1f, 3f, abs(dSide))); dino.pace = (sim.speed / 6.5f).coerceIn(0.05f, 1.1f)
        if (up) path.point(s + 14f, 0f, 1.6f, q) else path.point(s, lane, sim.y + 1.0f, q); dino.at[0] = q[0]; dino.at[1] = q[1]; dino.at[2] = q[2]; bite(dt); dino.maw = maw; dino.low = 0.80f + 0.2f * snap; dino.lean = -flank * 0.05f * step01(1f, 3f, abs(dSide)); dino.tongue = 0f; if (up) { dino.stare = 0f; dino.low = 0.55f }; if (sim.over) feast(); dino.update(dt, sim.speed * dt * 0.62f); if (up || sim.over) aimHead(dt, s, ds); System.arraycopy(dino.world, 0, shot.bones, 0, RunShaders.BONES * 16); shot.dino = dinoThere; System.arraycopy(dino.gaze, 0, shot.gaze, 0, 4)
        if (dino.step != 0 && sim.running) { val near = max(0f, 1f - abs(dAhead) / 14f); shake = max(shake, 0.20f * near * RunFear.weight); shed(s, near * RunFear.weight); val b = if (dino.step > 0) RunDino.TOE_L else RunDino.TOE_R; dino.spot(b, dino.step * 0.76f, 0.1f, 0.4f, q); if (dinoThere) for (i in 0..(if (wet > 0.5f) 12 else 6)) if (wet > 0.5f) bit(RunShot.DOT, q[0] + r(-0.6f, 0.6f), RunPath.WATER + 0.1f, q[2] + r(-0.6f, 0.6f), r(-1.8f, 1.8f), r(1.8f, 4.2f), r(-1.8f, 1.8f), r(0.5f, 0.8f), r(0.05f, 0.13f), 0x9FEFE4, 9f) else bit(RunShot.DUST, q[0] + r(-0.6f, 0.6f), q[1] + 0.1f, q[2] + r(-0.5f, 0.5f), r(-1.4f, 1.4f), r(0.2f, 0.9f), r(-1.4f, 1.4f), r(0.5f, 0.9f), r(0.4f, 0.8f), 0x5E5044, 0f) }
        fall(dt); if (dinoThere) breath(dt)
    }
    /** La gueule grande ouverte au-dessus d'elle, un temps d'arrêt, puis la langue, deux fois, de bas en haut. */
    private fun feast() {
        dino.stare = 1f; dino.low = 1.02f; dino.reach = 1f; dino.lids = 0f; var g = step01(0.35f, 0.75f, fin) * RunFear.jaws
        for (n in 0..1) { val a = WET + n * LAP; val u = (fin - a + 0.14f) / (LAP - 0.02f); if (u > 0f && u < 1f) { dino.tongue = step01(0f, 0.28f, u) * step01(1f, 0.74f, u); wrap(u); g = 0.62f }; if (fin > a + LAP - 0.16f) g = 0.12f }
        dino.maw = g; if (fin > WET + 2f * LAP) { dino.lids = 0.45f }
    }
    /** Le chemin de la langue sur BrainRot : elle contourne la joue, le bout part du menton, remonte le visage, puis se décolle en s'enroulant. */
    private fun wrap(u: Float) {
        val f = shot; val y = f.heroYaw; val sw = step01(0.16f, 0.78f, u); val off = step01(0.70f, 1f, u); val near = step01(0.05f, 0.24f, u)
        for (i in 0..3) { val az = floatArrayOf(1.70f, 1.10f, 0.42f, lerp(-0.20f, -0.45f, sw))[i]; val el = lerp(floatArrayOf(-0.05f, -0.40f, -0.72f, -0.80f)[i], floatArrayOf(0.62f, 0.62f, 0.60f, 0.62f)[i], sw)
            val lift = 0.045f + floatArrayOf(0.34f, 0.05f, 0f, 0f)[i] + sw * floatArrayOf(0.10f, 0.20f, 0.08f, 0f)[i] + (1f - near) * 0.10f * i + off * floatArrayOf(0f, 0.05f, 0.22f, 0.50f)[i]
            val girth = GIRTH + 0.17f * sn(az) * sn(az); val dx = cs(el) * (cs(az) * sn(y) + sn(az) * cs(y) * flank); val dy = sn(el); val dz = cs(el) * (-cs(az) * cs(y) + sn(az) * sn(y) * flank)
            dino.way[i * 3] = f.heroAt[0] + dx * (girth + lift); dino.way[i * 3 + 1] = max(f.heroAt[1] + 0.16f, f.heroAt[1] + BELLY + dy * (TALL + lift) + off * 0.10f * i); dino.way[i * 3 + 2] = f.heroAt[2] + dz * (girth + lift)
            // c'est le dessus de la langue qui touche
            val v = floatArrayOf(1.3f, 0.45f, 0f, 0f)[i]; dino.face[i * 3] = -dx; dino.face[i * 3 + 1] = -dy + v; dino.face[i * 3 + 2] = -dz }
    }
    /** Le corps se place pour que la tête soit là où il faut : sous le héros quand il le porte, au-dessus de lui à la fin. */
    private fun aimHead(dt: Float, s: Float, ds: Float) {
        if (sim.over) dino.spot(RunDino.HEAD, 0f, 3.9f, 4.55f, q) else dino.spot(RunDino.HEAD, 0f, 4.7f, 2.62f, q); path.point(s, 0f, 0f, p); val a = path.angle(s); val along = (q[0] - p[0]) * sn(a) - (q[2] - p[2]) * cs(a); val k = 1f - exp(-dt * 5f)
        nudge = (nudge + ((if (sim.over) MUZZLE[0] else 0.15f) - along) * k).coerceIn(-3.5f, 3.5f); if (sim.over) shift = (shift + (lane + flank * MUZZLE[1] - (q[0] - p[0]) * cs(a) - (q[2] - p[2]) * sn(a)) * k).coerceIn(-2.6f, 2.6f)
    }
    /** À la fin BrainRot recule un peu du côté libre : la tête a la place de venir de profil. */
    private var slip = 0f; private var shift = 0f; private val lane: Float get() = sim.side + slip
    /** Il souffle par les naseaux ; la lueur des lanternes de la voie lui accroche le poitrail et la mâchoire. */
    private fun breath(dt: Float) {
        puff -= dt; if (puff < 0f) { puff = 0.9f; huff = 0.30f }; huff -= dt; val fx = sn(PIF - dino.yaw); val fz = cs(PIF - dino.yaw)
        if (huff > 0f) for (e in intArrayOf(-1, 1)) { dino.spot(RunDino.HEAD, e * RunDino.NOSTRIL[0], RunDino.NOSTRIL[1], RunDino.NOSTRIL[2], p); dino.spot(RunDino.HEAD, e * (RunDino.NOSTRIL[0] + 0.55f), RunDino.NOSTRIL[1] - 0.25f, RunDino.NOSTRIL[2] + 0.75f, q); bit(RunShot.DUST, p[0], p[1], p[2], (q[0] - p[0]) * 2.2f + fx * sim.speed * 0.8f, (q[1] - p[1]) * 2.2f + 0.25f, (q[2] - p[2]) * 2.2f + fz * sim.speed * 0.8f, r(0.55f, 0.95f), r(0.26f, 0.46f), 0x6E7876, -0.4f) }
        dino.spot(RunDino.HEAD, 0f, 2.9f, 6.1f, q); val fw = -flank * 0.8f; shot.light(q[0] + cs(dino.yaw) * fw, q[1], q[2] + sn(dino.yaw) * fw, 9f, 5.4f, 3.5f, 2.0f)
    }
    /** De temps en temps, ou quand il est tout près : il tend le cou, ouvre grand la gueule, et la claque dans le vide. */
    private fun bite(dt: Float) {
        if (!sim.running || sim.over) return; if (sim.riding && sim.cues.contains(Cue.SMASH)) jaws = 0.5f; wait -= dt * (if (sim.heels > 0.15f) 2.2f else 1f); if (wait < 0f && dAhead > -3f) { wait = RunFear.pause * r(1f, 1.67f); jaws = 1.05f; extra += if (sim.heels < 0.15f && nr % 3 == 0) Cue.ROAR else Cue.GROWL }; if (jaws > 0f) jaws -= dt
        snap = if (jaws > 0f) step01(1.05f, 0.75f, jaws) * step01(0f, 0.22f, jaws) else 0f; maw = if (jaws > 0.24f) RunFear.jaws * step01(1.05f, 0.62f, jaws) else 0f; dino.reach = snap
        // toutes les quelques secondes, et chaque fois qu'il mord, il se retourne vers BrainRot : on croise son regard
        val u = t % 3.8f; dino.stare = max(snap, step01(0f, 0.35f, u) * step01(2.2f, 1.8f, u))
    }
    /** Sur l'écran de lancement : il répond au doigt, d'un grand rugissement. */
    fun roar() { jaws = 1.05f; shake = 1.1f; wait = 4f }
    private var wait = 2.2f; private var jaws = 0f; private var snap = 0f; private var maw = 0f
    /** Les cailloux que ses pas décrochent de la voûte : place, vitesse, taille, âge. */
    private val rubble = FloatArray(RUB * 8); private var nr = 0
    private fun shed(s: Float, near: Float) { val n = if (near > 0.45f) 2 else if (near > 0.15f) 1 else 0
        for (i in 0 until n) { val a = s + r(3f, 15f); val u = (if (r() < 0.5f) -1f else 1f) * r(2.6f, 5.4f); val hi = min(9f, path.form(max(0f, a), RunPath.H) * 0.8f); path.point(max(0f, a), if (hi < 6f) u * 0.45f else u, hi, p); val o = (nr++ % RUB) * 8; rubble[o] = p[0]; rubble[o + 1] = p[1]; rubble[o + 2] = p[2]; rubble[o + 3] = r(-0.6f, 0.6f); rubble[o + 4] = -1f; rubble[o + 5] = r(-0.6f, 0.6f); rubble[o + 6] = r(0.05f, 0.15f); rubble[o + 7] = 1.7f
            for (k in 0..3) bit(RunShot.DUST, p[0] + r(-0.3f, 0.3f), p[1] - r(0f, 1f), p[2] + r(-0.3f, 0.3f), r(-0.2f, 0.2f), r(-2.2f, -0.8f), r(-0.2f, 0.2f), r(0.9f, 1.5f), r(0.25f, 0.6f), 0x6A5A4A, 1.2f) } }
    private fun fall(dt: Float) { for (i in 0 until RUB) { val o = i * 8; if (rubble[o + 7] <= 0f) continue; rubble[o + 7] -= dt; rubble[o + 4] -= 13f * dt; for (k in 0..2) rubble[o + k] += rubble[o + 3 + k] * dt; if (rubble[o + 1] < -4f) { rubble[o + 7] = 0f; continue }; val sz = rubble[o + 6]; val a = i + 5f * rubble[o + 7]; if (sz > 0f) shot.put(RunProps.boulders[i % 3], rubble[o], rubble[o + 1], rubble[o + 2], sz, a) else shot.put(RunProps.splinter, rubble[o], rubble[o + 1], rubble[o + 2], -sz, sn(a) * 0.7f, sn(i * 1.7f) * 0.5f, cs(a) * 0.5f, 0.12f) } }
    private var puff = 0.6f; private var huff = 0f
    private fun run() = (sim.speed / 8f).coerceIn(0f, 1f)
    private fun sign(a: Float) = if (a < 0f) -1f else 1f
    private fun sideOf(p: Piece) = -p.side.toFloat()
    private fun open(s: Float): Boolean = path.form(s, RunPath.H) > 10f && path.form(s, RunPath.WOOD) < 0.25f

    private val way = FloatArray(2)
    /** À la fin, ce qui se dresserait entre la caméra et le héros. */
    private fun inWay(x: Float, z: Float): Boolean { val ax = shot.heroAt[0]; val az = shot.heroAt[2]; val dx = way[0] - ax; val dz = way[1] - az; val u = (((x - ax) * dx + (z - az) * dz) / max(0.01f, dx * dx + dz * dz)).coerceIn(0f, 1f); val ex = x - ax - dx * u; val ez = z - az - dz * u; return ex * ex + ez * ez < 1.5f }
    private fun near(x: Float, z: Float, reach: Float): Boolean { val dx = x - shot.heroAt[0]; val dz = z - shot.heroAt[2]; return dx * dx + dz * dz < reach * reach }
    private fun scenery(f: RunShot, s: Float) {
        for (e in sets.values) { val a = e.index * RunRock.LEN; if (a + RunRock.LEN < s - 22f || a > s + 100f) continue; if (f.ns < RunShot.SLICES) f.slices[f.ns++] = e.slice; if (!sim.over) f.lay(e.kind, e.inst, e.n) else f.lay(e.kind, e.inst, e.n) { k, x, z -> (k == RunProps.stump.index || k == RunProps.lantern.index) && inWay(x, z) || k == RunProps.lagging.index && near(x, z, 5.5f) }
            var o = 0; while (o < e.lamps.size) { val k = 0.94f + 0.06f * sn(t * 8f + e.lamps[o] * 3f); f.light(e.lamps[o], e.lamps[o + 1], e.lamps[o + 2], e.lamps[o + 3], e.lamps[o + 4] * k, e.lamps[o + 5] * k, e.lamps[o + 6] * k); o += 7 }
            o = 0; while (o < e.glows.size) { val g = e.glows; if (!sim.over || !inWay(g[o + 1], g[o + 3])) f.spark(g[o].toInt(), g[o + 1], g[o + 2], g[o + 3], g[o + 4], g[o + 5].toInt(), g[o + 6], g[o + 8], g[o + 7], g[o + 9]); o += 10 } }
        // ce qui barre la route
        for (k in sim.course.ranks) { if (k.at < s - 8f || k.at > s + 95f || k.gap > 0f || k.broken || (sim.over && abs(k.at - s) < 9f)) continue; val away = k.at - s; val at = k.at + if (k.rolls && away > 0f) min(away * 0.55f, max(0f, (sim.course.ranks.firstOrNull { it.at > k.at }?.at ?: 1e9f) - k.at - 3.2f)) else 0f; path.point(at, 0f, 0f, p); val yw = -path.angle(at); val x = p[0]; val z = p[2]
            if (k.high) { f.put(RunProps.barrier, x, 0f, z, 1f, yw, glow = LISIBLE); f.put(RunProps.lantern, x, 1.04f + 0.02f, z, 0.62f, yw + 0.3f); f.light(x, 1.4f, z, 6.5f, 4.0f, 1.9f, 0.6f); f.spark(RunShot.FLAME, x, 1.26f, z, 0.07f, 0xFFFFFF, 1f); f.spark(RunShot.HALO, x, 1.26f, z, 0.9f, 0xFF9A40, 0.42f) } else if (k.low) { if (k.seed % 5 < 2) for (e in -2..2) { path.point(k.at, e * 0.86f, 0f, p); f.put(RunProps.gems[(e + 2 + k.seed) % 3], p[0], -0.02f, p[2], 0.50f + 0.07f * ((e + k.seed) % 2), yw + e * 1.3f + k.seed); if (e % 2 == 0) f.spark(RunShot.HALO, p[0], 0.4f, p[2], 0.8f, 0x3FD9C8, 0.16f) } else f.put(RunProps.logs, x, 0f, z, 1f, yw, glow = 1.9f * LISIBLE) }
            else for (l in 0..2) when (k.lanes[l]) { Bar.FULL -> if (l == 1) { val jolt = if (k.rolls && away > 0f) 0.012f * sn(t * 31f) else 0f; f.put(RunProps.cart, x, jolt, z, 1f, yw, glow = LISIBLE); if (k.rolls) { f.put(RunProps.lantern, x, 1.42f + jolt, z, 0.75f, yw); f.light(x, 1.7f, z, 7f, 4.4f, 2.1f, 0.65f); f.spark(RunShot.FLAME, x, 1.68f, z, 0.08f, 0xFFFFFF, 1f); f.spark(RunShot.HALO, x, 1.68f, z, 1.0f, 0xFF9A40, 0.45f); if (away in 0f..40f) for (e in intArrayOf(-1, 1)) { path.point(at, e * RunRock.RAIL * 0.86f, 0.08f, p); if (sn(t * 53f + e) > 0.2f) bit(RunShot.STAR, p[0], p[1], p[2], r(-0.8f, 0.8f), r(0.3f, 1.4f), r(-0.8f, 0.8f), 0.22f, 0.06f, 0xFFB45A, 6f) } } }
                else if (k.falls && away > sim.speed * 0.62f) { val u = ((away / max(1f, sim.speed) - 0.62f) / 0.50f).coerceIn(0f, 1f); path.point(k.at, (l - 1) * 1.5f, 0f, p); val hi = min(9.5f, path.form(k.at, RunPath.H) * 0.86f); if (away < sim.speed * 3f && sn(t * 23f + k.at) > 0.3f) bit(RunShot.DUST, p[0] + r(-0.4f, 0.4f), hi - r(0f, 0.6f), p[2] + r(-0.4f, 0.4f), 0f, r(-3f, -1.5f), 0f, r(0.7f, 1.2f), r(0.16f, 0.36f), 0x8A7A68, 1.5f); f.put(RunProps.boulders[k.seed % 3], p[0], lerp(0.42f, hi, 1f - (1f - u) * (1f - u)), p[2], 0.92f, yw + k.seed + 3f * u, stretch = 1.35f, glow = LISIBLE) } else { path.point(k.at, (l - 1) * 1.5f, 0f, p); f.put(RunProps.boulders[k.seed % 3], p[0], 0.42f, p[2], 0.92f, yw + k.seed, stretch = 1.35f, glow = LISIBLE); path.point(k.at + 0.4f, (l - 1) * 1.95f, 0f, p); f.put(RunProps.boulders[(k.seed + 1) % 3], p[0], 0.15f, p[2], 0.45f, yw + 2f * k.seed, glow = LISIBLE) }
                Bar.LOW -> { path.point(k.at, (l - 1) * 1.4f, 0f, p); f.put(RunProps.boulders[(k.seed + 2) % 3], p[0], 0.12f, p[2], 0.55f, yw + k.seed, glow = LISIBLE) } } }
        for (n in sim.course.nuggets) { if (n.at < s - 2.2f || n.at > s + 70f) continue; if (n.got >= 0f) continue; if (sim.over && abs(n.at - s) < 9f) continue; path.point(n.at, n.lane * RunCourse.LANE, n.y, p); val gold = sim.power == Power.GOLD; if (sim.power == Power.MAGNET || sim.riding) { val w = step01(8f, 0.6f, n.at - s); for (e in 0..2) p[e] = lerp(p[e], f.heroAt[e] + (if (e == 1) 0.7f else 0f), w * w) }; val a = t * 2.4f + n.at * 0.5f; f.put(RunProps.nugget, p[0], p[1] + 0.05f * sn(t * 3f + n.at), p[2], if (gold) 1.45f else 1.05f, a); f.spark(RunShot.HALO, p[0], p[1], p[2], if (gold) 0.95f else 0.55f, if (gold) 0xFFC85A else 0xFFA63C, if (gold) 0.32f else 0.10f); val g = sn(t * 2.1f + n.at * 1.7f); if (g > 0.86f) f.spark(RunShot.STAR, p[0] + 0.08f, p[1] + 0.10f, p[2], 0.20f * (g - 0.86f) / 0.14f, 0xFFE6A8, 0.8f) }
        // les pouvoirs : ils flottent dans une colonne de lumière, qu'on voit de loin
        for (g in sim.course.gifts) { if (g.got >= 0f || g.at < s - 2f || g.at > s + 80f || sim.over) continue; path.point(g.at, g.lane * RunCourse.LANE, 0f, p); val y = 0.52f + 0.07f * sn(t * 2.6f + g.at); val c = GLOW[g.power.ordinal]; f.put(RunProps.gifts[g.power.ordinal], p[0], y, p[2], 1.55f, 0.6f * sn(t * 1.7f) - path.angle(g.at), glow = LISIBLE); f.light(p[0], 1.1f, p[2], 5f, ((c shr 16) and 255) / 70f, ((c shr 8) and 255) / 70f, (c and 255) / 70f); f.spark(RunShot.HALO, p[0], y + 0.45f, p[2], 1.35f, c, 0.42f); f.spark(RunShot.SHAFT, p[0], 2.2f, p[2], 2.4f, c, 0.22f, 0f, 0.26f); val h = (t * 0.9f + g.at) % 1f; f.spark(RunShot.STAR, p[0] + 0.45f * sn(t * 2f + g.at), y + 1.1f * h, p[2], 0.16f * (1f - h), 0xFFF2CC, 0.9f) }
        // lucioles et poussière dans l'air
        for (i in 0 until 46) { val u = rnd(i, 3) * 60f; val a = s - 4f + Math.floorMod((u * 10f - s * 10f).toInt(), 600) / 10f; path.point(max(0f, a), (rnd(i, 4) - 0.5f) * 13f + sn(t * 0.4f + i), 0.4f + 4.5f * rnd(i, 5) + 0.4f * sn(t * 0.7f + i * 2f), p); f.spark(RunShot.DOT, p[0], p[1], p[2], 0.022f + 0.018f * rnd(i, 6), if (i % 3 == 0) 0x8FF0E0 else 0xFFCB8A, (0.35f + 0.35f * sn(t * 1.7f + i * 1.3f)) * step01(a.let { 0f }, 1f, 1f)) }
        if (abs(s - envAt) > 5f) { envAt = s; envelope(f, s) }
    }
    /** Où est le lac, et ce qui est à ciel ouvert, sur le quadrillage autour du héros. */
    private fun envelope(f: RunShot, s: Float) {
        val g = RunShaders.GRID; val b = f.env; var a = max(0f, s - 26f); val end = min(path.end, s + 100f)
        while (a < end) { val dl = path.form(a, RunPath.DL); val dr = path.form(a, RunPath.DR); val un = path.form(a, RunPath.UNDER); val op = step01(6f, 13f, path.form(a, RunPath.H)); val l = path.form(a, RunPath.L) + 3f; val r = path.form(a, RunPath.R) + 3f
            var x = -28f; while (x <= 28f) { if (x > -l && x < r || abs(x) < 4f) { path.point(a, x, 0f, p); val i = (Math.floorMod(floor(p[2] / RunShaders.CELL).toInt(), g) * g + Math.floorMod(floor(p[0] / RunShaders.CELL).toInt(), g)) * 4; val lake = if (abs(x) < 2.5f) max(un, 0.35f * max(dl, dr)) else if (x < 0f) dl else dr; b.put(i, (lake * 255f).toInt().toByte()); b.put(i + 1, (op * 255f).toInt().toByte()) }; x += 3f }; a += 2f }
        f.envNew = true
    }

    private var high1 = 0f
    private fun camera(dt: Float, s: Float, yaw: Float, tall: Float, aspect: Float) {
        val f = shot; val e = 1f - exp(-dt * 7f); cs1 += (lane * 0.62f - cs1) * e; cy += (sim.y * 0.42f - cy) * (1f - exp(-dt * 9f)); shake *= exp(-dt * 6.5f); landed *= exp(-dt * 9f); val narrow = 1f - step01(4.6f, 9f, path.form(max(0f, s - 4f), RunPath.H))
        val back = lerp(4.7f, 5.5f, tall); val high = lerp(2.30f, 3.35f, tall) - lerp(0.10f, 0.60f, tall) * narrow; val sd = sideOf(sim.course.pieceAt(max(0f, s))); val open = 1f - narrow
        // la caméra s'écarte un peu du côté du lac : le dinosaure et la voie tiennent ensemble
        val off = -sd * lerp(0.55f, 0.55f, tall) * open; path.point(s - back, cs1 + off, high + cy - 0.10f * landed, p); val jx = shake * 0.10f * sn(t * 61f); val jy = shake * 0.12f * sn(t * 47f + 1f); f.eye[0] = p[0] + jx; f.eye[1] = p[1] + jy; f.eye[2] = p[2]
        // dans un tournant serré, elle regarde moins loin : le héros reste dans l'image
        val far0 = lerp(9f, 8.5f, tall); val tight = step01(0.30f, 1.15f, abs(path.angle(s + far0) - path.angle(s - back))); val far = lerp(far0, lerp(3.4f, 2.0f, tall), tight); val dip = 1.35f + (high - 1.35f) * (1f - (back + far) / (back + far0)); path.point(s + far, cs1 * lerp(0.75f, 1f, tight) + sd * lerp(0.9f, 0.95f, tall) * open, dip + cy * 0.7f, q); f.look[0] = q[0] + jx * 0.4f; f.look[1] = q[1] + jy * 0.4f; f.look[2] = q[2]
        val bend = path.angle(s + 9f) - path.angle(s); cx += (bend.coerceIn(-0.8f, 0.8f) * 0.07f - cx) * (1f - exp(-dt * 4f)); f.roll = cx; f.fov = lerp(47f, 63f, tall) + 5f * (sim.speed / 14f).coerceIn(0f, 1f) + (if (aspect < 0.5f) 2f else 0f)
        // quoi qu'il arrive, le héros reste en entier dans l'image, même debout dans un virage
        val hx = f.heroAt[0] - f.eye[0]; val hz = f.heroAt[2] - f.eye[2]; val lx = f.look[0] - f.eye[0]; val lz = f.look[2] - f.eye[2]; val half = atan(tan(f.fov * PIF / 360f) * aspect); var aside = atan2(hx, -hz) - atan2(lx, -lz); if (aside > PIF) aside -= 2f * PIF else if (aside < -PIF) aside += 2f * PIF
        val room = max(0.02f, half - 0.80f / max(1f, sqrt(hx * hx + hz * hz))); val more = aside - aside.coerceIn(-room, room); if (more != 0f && !sim.over) { val c = cs(more); val n = sn(more); f.look[0] = f.eye[0] + lx * c - lz * n; f.look[2] = f.eye[2] + lx * n + lz * c }
        // sur le dinosaure, elle prend de la hauteur ; à la fin, elle passe devant
        high1 += ((if (sim.riding && sim.course.pieceAt(max(0f, s - 10.5f)).place.let { it == Place.LEDGE || it == Place.VIADUCT }) 1f else 0f) - high1) * (1f - exp(-dt * 2.6f)); if (high1 > 0.005f) { path.point(s - lerp(9.4f, 10.4f, tall), cs1 * 0.5f, lerp(5.9f, 7.2f, tall), p); path.point(s + 6f, cs1 * 0.5f, lerp(2.7f, 2.2f, tall), q); for (i in 0..2) { f.eye[i] = lerp(f.eye[i], p[i] + (if (i == 1) jy else 0f), high1); f.look[i] = lerp(f.look[i], q[i], high1) } }
        if (sim.over) {
            // elle tourne autour du héros, du côté libre, sans jamais lui passer au travers
            val k = step01(0f, 0.8f, fin); val cx0 = f.heroAt[0]; val cz0 = f.heroAt[2]; path.point(s + lerp(5.0f, 6.6f, tall), lane - flank * lerp(1.1f, 0.6f, tall), 1.35f, p); path.point(s - 0.6f, lane + flank * lerp(0.95f, 0.86f, tall), lerp(1.40f, 1.6f, tall), q)
            val a0 = atan2(f.eye[0] - cx0, -(f.eye[2] - cz0)); var turn = atan2(p[0] - cx0, -(p[2] - cz0)) - a0; while (turn * flank < 0f) turn += 2f * PIF * flank; while (turn * flank > 2f * PIF) turn -= 2f * PIF * flank
            val r0 = sqrt((f.eye[0] - cx0) * (f.eye[0] - cx0) + (f.eye[2] - cz0) * (f.eye[2] - cz0)); val r1 = sqrt((p[0] - cx0) * (p[0] - cx0) + (p[2] - cz0) * (p[2] - cz0)); val a = a0 + turn * k; val rad = lerp(r0, r1, k) - (if (sim.course.pieceAt(max(0f, s)).place.let { it == Place.GALLERY || it == Place.TURN }) max(1.2f, (r0 + r1) / 2f - 3.0f) else 1.2f) * 4f * k * (1f - k)
            f.eye[0] = cx0 + sn(a) * rad; f.eye[1] = lerp(f.eye[1], p[1], k); f.eye[2] = cz0 - cs(a) * rad; val w = step01(0f, 0.35f, fin); for (e in 0..2) f.look[e] = lerp(f.look[e], q[e], w); f.fov = lerp(f.fov, lerp(46f, 62f, tall), k); f.roll *= 1f - k; return }
        // au départ : face à eux deux, puis la caméra passe derrière
        val k = 1f - step01(1.3f, 3.1f, intro); if (k > 0f) { val turn = k * 2.75f; val rad = lerp(back, lerp(5.6f, 7.9f, tall), k); val a = yaw + turn * sign(sd); path.point(s, 0f, 0f, p); val ex = p[0] - sn(a) * rad; val ez = p[2] + cs(a) * rad; val h = lerp(high, 1.5f, k); f.eye[0] = lerp(f.eye[0], ex, step01(0f, 0.25f, k)); f.eye[1] = lerp(f.eye[1], h, k); f.eye[2] = lerp(f.eye[2], ez, step01(0f, 0.25f, k)); path.point(s - 2.6f * k, dSide * 0.40f * k * k, lerp(1.35f, 2.15f, k), q); path.point(s, 0f, 0f, p); val both = 0.47f * step01(0.10f, 0.40f, k); q[0] = lerp(q[0], lerp(p[0], dino.x, both), tall); q[2] = lerp(q[2], lerp(p[2], dino.z, both), tall); val w = step01(0f, lerp(0.5f, 0.26f, tall), k); for (i in 0..2) f.look[i] = lerp(f.look[i], q[i], w); f.fov = lerp(f.fov, lerp(48f, 66f, tall), k) }
        // couché, le titre tient la droite : ils restent à gauche, pendant que la caméra tourne puis tant qu'il est là
        titled += ((if (sim.pilot) 1f else 0f) - titled) * (1f - exp(-dt * 3f)); val m = (1f - tall) * max(0.20f * titled, 0.26f * step01(0f, 0.3f, k) * (1f - 0.45f * step01(0.75f, 1f, k))); if (m > 0.001f) { val fx = f.look[0] - f.eye[0]; val fz = f.look[2] - f.eye[2]; f.look[0] -= fz * m; f.look[2] += fx * m }
    }
    private fun lights(f: RunShot, s: Float, yaw: Float) {
        val op = step01(6f, 13f, path.form(max(0f, s), RunPath.H)); val a = path.angle(max(0f, s + 2f)); val rx = cs(a); val rz = sn(a); val bx = -sn(a); val bz = cs(a); val sd = -sideOf(sim.course.pieceAt(max(0f, s)))
        // la grande lumière vient de derrière la caméra, du côté du lac : chaude et douce, elle modèle les deux personnages
        f.key[0] = rx * 0.62f * sd + bx * 0.42f; f.key[1] = 0.80f; f.key[2] = rz * 0.62f * sd + bz * 0.42f; f.keyC[0] = 1.65f; f.keyC[1] = 1.38f; f.keyC[2] = 1.06f
        path.point(s + 1.5f, dSide * 0.42f, 0.6f, p); f.shAt[0] = p[0]; f.shAt[1] = 0.6f; f.shAt[2] = p[2]; f.shR = 9.5f
        val b = path.angle(s + 38f); f.glow[0] = sn(b); f.glow[1] = 0.32f; f.glow[2] = -cs(b); f.glow[3] = 0.55f + 0.45f * op; f.fogP[1] = lerp(0.026f, 0.0175f, op); f.heroSun[0] = lerp(1.0f, 0.86f, op); f.heroSun[1] = lerp(0.80f, 0.76f, op); f.heroSun[2] = lerp(0.60f, 0.68f, op)
    }
    private fun particles(dt: Float) { for (i in 0 until BITS) { val o = i * 12; if (bits[o + 7] <= 0f) continue; bits[o + 6] += dt; val u = bits[o + 6] / bits[o + 7]; if (u >= 1f) { bits[o + 7] = 0f; continue }; bits[o + 4] -= bits[o + 11] * dt; for (k in 0..2) bits[o + k] += bits[o + 3 + k] * dt; val dust = bits[o + 8].toInt() == RunShot.DUST; shot.spark(bits[o + 8].toInt(), bits[o], bits[o + 1], bits[o + 2], bits[o + 9] * (if (dust) 0.5f + 1.3f * u else 1f), bits[o + 10].toInt(), (1f - u) * (if (dust) 0.30f else 0.9f), seed = i * 0.37f) } }
    private companion object { const val BITS = 160 }
}
