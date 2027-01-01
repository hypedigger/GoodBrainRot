package com.goodbrainrot.app.ui.hole

import android.util.Log
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.ui.ball.BallFx
import com.goodbrainrot.app.ui.ball.BallObjects
import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.TWO_PI
import com.goodbrainrot.app.ui.ball.ToyGround
import com.goodbrainrot.app.ui.ball.mul
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

// ===========================================================================
// « Le trou gourmand » — la mise en scène : caméra, démonstration derrière le menu, plongée du début (du monument jusqu'au
// petit trou), et la fin : la terre gronde, tout ressort en fontaine et se repose à sa place, puis le trou se referme.
// ===========================================================================
internal class HoleScene(val sim: HoleSim, val show: Boolean, val ticket: Int) : ToyGround(sim.town) { val town = sim.town }

internal class HoleStage {
    enum class Mode { SHOW, INTRO, PLAY, FINALE }

    @Volatile var pending: HoleScene? = null
    @Volatile var scene: HoleScene? = null; private set
    @Volatile var mode = Mode.SHOW; private set
    /** Temps dans le mode en cours (s). */
    @Volatile var t = 0f; private set
    @Volatile var paused = false
    @Volatile var broken = false; private set
    val fx = BallFx()
    /** Les anneaux de lumière posés à plat sur le sol. */
    val waves = BallFx()
    var clock = 0f; private set

    // ---- doigt (pixels de la vue ; < 0 : levé)
    @Volatile private var px = -1f; @Volatile private var py = -1f
    fun touch(x: Float, y: Float) { px = x; py = y; if (mode == Mode.INTRO && t > 0.4f) hurry = true }
    fun release() { px = -1f }
    @Volatile private var hurry = false
    /** Où est le trou à l'écran (pixels), pour le doigt et la main qui montre. */
    @Volatile var holeSX = 0f; @Volatile var holeSY = 0f

    // ---- ce que le rendu dessine
    val eye = FloatArray(3); val look = FloatArray(3); var fov = 45f; var w = 1f; var h = 1f
    var x = 0f; var z = 0f; var rad = 1f; var white = 0f; var focus = 1f
    /** Étendue vue autour du trou, pour les ombres. */
    var span = 10f; var spanX = 0f; var spanZ = 0f
    /** Secondes depuis le dernier palier : le trou s'ouvre d'un coup, la caméra recule, une vague part au loin. */
    var grown = 9f; private set
    @Volatile private var growing = false
    fun grow() { growing = true }
    /** Un rival vient d'être avalé : son rang, et s'il était le dernier. */
    @Volatile private var feast = -1; @Volatile private var feastLast = false
    fun gobble(slot: Int, last: Boolean) { feastLast = last; feast = slot }
    /** Temps depuis ce festin (s), et le rival avalé : ses pierres tournent, puis tombent ([Rival.TEAR]) et tout éclate. */
    private var feastT = 99f; private var prize: Rival? = null; private var landed = true; private var rain = 0f
    /** La couleur que le bord du trou prend un moment (0..1), et celle de quel rival. */
    var dye = 0f; private set
    var dyeSlot = 0; private set
    /** Ouverture des rivaux : ils s'ouvrent au départ et se referment à la fin, comme le trou de l'enfant. */
    var foes = 1f; private set
    /** Derrière le menu : montrer les rivaux, ou un trou tout seul. */
    @Volatile var company = false

    // ---- la fin : le retour de chaque objet
    private var goT = FloatArray(0); private var fromX = FloatArray(0); private var fromY = FloatArray(0); private var fromZ = FloatArray(0); private var flight = FloatArray(0); private var home = BooleanArray(0)
    /** Échelle de chaque objet pendant le retour (1 = la sienne). */
    var back = FloatArray(0); private set
    private var closeT = 5f; private var closed = false; private var fell = false; private var shake = 0f; private var geyser = 0f

    private var camR = 0.3f; private var showYaw = 0f; private var hintT = 0f; private var dustT = 0f; private var goal = -1; private var goalT = 0f; private var reopen = false
    private val l0 = FloatArray(3); private val e0 = FloatArray(3)
    @Volatile private var ticket = 0
    val fresh: Boolean get() = scene?.ticket == ticket

    /** Prépare le lieu [town] sur un fil à part, puis le montre : un lieu neuf à chaque fois. */
    fun open(town: Int, show: Boolean, questMax: Int = 5, race: Boolean = false, rivals: AgeRules.Rivals? = null) {
        val token = ++ticket
        Thread({
            try {
                val t0 = System.nanoTime(); val seed = (t0 / 1000 and 0xFFFFFF).toInt(); val tw = HoleTown.of(town, seed); val sim = HoleSim(tw, questMax, seed, race, if (show) rivals ?: AgeRules.Rivals() else rivals, show)
                val s = HoleScene(sim, show, token); if (token == ticket) pending = s
                Log.i("Hole", "place $town seed $seed ready in ${(System.nanoTime() - t0) / 1_000_000} ms, ${sim.o.n} objects")
            } catch (e: Throwable) { Log.e("Hole", "place", e); broken = true }
        }, "hole-town").apply { priority = Thread.NORM_PRIORITY - 1; start() }
    }

    fun adopt(): Boolean {
        val s = pending ?: return false; pending = null; scene = s; mode = if (s.show) Mode.SHOW else Mode.INTRO; t = 0f; fx.clear(); waves.clear(); hurry = false; px = -1f; white = 0f; goal = -1; grown = 9f; growing = false; feast = -1; feastT = 99f; landed = true; rain = 0f; dye = 0f; foes = if (s.show && !company) 0f else 1f; reopen = false; shake = 0f
        camR = s.sim.rv; back = FloatArray(0); x = s.sim.x; z = s.sim.z
        return true
    }

    fun step(dt0: Float) {
        val s = scene ?: return; val sim = s.sim; val dt = if (paused) 0f else dt0
        clock += dt; t += dt; grown += dt; shake *= exp(-dt * 5f)
        if (growing) { growing = false; grown = 0f; white = 0.22f; shake = 0.5f; burst(sim) }
        val won = feast; if (won >= 0) { feast = -1; prize = sim.rivals?.all?.getOrNull(won); feastT = 0f; landed = false; dyeSlot = won; shake = 0.35f; prize?.let { rip(it) } }
        feast(sim, dt)
        if (mode != Mode.FINALE) white = max(0f, white - dt * 0.8f)
        when (mode) {
            Mode.SHOW -> { foes = (foes + (if (company) dt else -dt) * 3.2f).coerceIn(0f, 1f); sim.rivals?.away = foes <= 0f; pilot(sim, dt); run(sim, dt); if ((sim.done || sim.level > 6 || t > 60f) && pending == null && !reopen) { reopen = true; open(s.town.index, true) } }
            Mode.INTRO -> { sim.inX = 0f; sim.inY = 0f; if (hurry) t += dt * 3f; if (t >= INTRO_T) { mode = Mode.PLAY; t = 0f } }
            Mode.PLAY -> { steer(sim); run(sim, dt); if (sim.done) begin(sim) }
            Mode.FINALE -> finale(s, dt)
        }
        if (mode != Mode.FINALE) {
            x = sim.x; z = sim.z; rad = sim.rv * (1f + 0.05f * sim.gulp.coerceIn(-1f, 1f) + swell())
            if (mode != Mode.SHOW) foes = if (mode == Mode.INTRO) pop((t - INTRO_T + 0.75f) / 0.6f) else 1f; if (mode == Mode.INTRO) rad *= foes
            camera(sim, dt)
        }
        if (shake > 0.01f) { val a = shake * rad * 0.12f; look[0] += a * sin(clock * 61f); look[2] += a * sin(clock * 47f + 1f) }
        fx.step(dt); waves.step(dt)
    }

    /** Le palier : des éclats de terre et de lumière jaillissent tout autour du bord. */
    private fun burst(sim: HoleSim) {
        val r = sim.r; for (i in 0 until 26) { val a = i * TWO_PI / 26f; val c = cos(a); val s = sin(a); val v = r * (1.6f + 1.4f * fx.rnd.nextFloat())
            fx.add(BallFx.PUFF, sim.x + c * r, r * 0.08f, sim.z + s * r, c * v, r * 0.5f, s * v, 0.8f, r * 0.20f, r * 0.75f, 0xE9D6B4, 0.55f, 0f, 2.4f)
            fx.add(BallFx.SPARK, sim.x + c * r, r * 0.1f, sim.z + s * r, c * v * 1.2f, r * (2.2f + 2f * fx.rnd.nextFloat()), s * v * 1.2f, 0.9f, r * 0.16f, r * 0.03f, if (i % 2 == 0) 0xFFD66B else 0xFFF4D0, 1f, r * 5f, 0.6f) }
    }

    /** Le bord du rival s'arrache : de la terre et des éclats à sa couleur sautent là où il était. */
    private fun rip(v: Rival) {
        val r = v.rv; val c = RIMS[v.slot % RIMS.size]
        for (i in 0 until 24) { val a = i * TWO_PI / 24f; val p = r * (0.8f + 1.2f * fx.rnd.nextFloat()); val earth = i % 2 == 0; fx.add(if (earth) BallFx.PUFF else BallFx.FLAKE, v.x + cos(a) * r, r * 0.1f, v.z + sin(a) * r, cos(a) * p, r * (1.4f + 2f * fx.rnd.nextFloat()), sin(a) * p, 0.8f, r * (if (earth) 0.20f else 0.10f), r * (if (earth) 0.7f else 0.05f), if (earth) 0xD9C19A else c, if (earth) 0.5f else 1f, r * (if (earth) 0f else 6f), 1f) }
    }
    /** Le bord gonfle quand le rival y est tombé, rebondit deux fois et retrouve sa taille. */
    private fun swell(): Float { val u = feastT - Rival.TEAR * DIVE; return if (u <= 0f || u > 1.6f) 0f else 0.20f * exp(-u * 3.2f) * sin(u * 11f) }
    /** Le festin, d'instant en instant : une traînée à la couleur du rival tourne avec ses pierres, puis tout éclate quand elles plongent. */
    private fun feast(sim: HoleSim, dt: Float) {
        feastT += dt; val v = prize; val dive = Rival.TEAR * DIVE
        dye = if (v == null || feastT > 4f) 0f else s(0.25f, dive, feastT) * (1f - s(2.2f, 3.8f, feastT)); if (v == null || feastT > 6f) { prize = null; return }
        val r = sim.rv; val c = RIMS[v.slot % RIMS.size]
        if (feastT < dive) for (k in 0..2) { val u = (feastT / dive + 0.02f * k).coerceIn(0f, 1f); val a = atan2(v.z - sim.z, v.x - sim.x) + 5.6f * u * u * (3f - 2f * u) + k * 2.1f; val d = r * (1.55f - 1.15f * u + 0.5f * sin(u * PI_F)); fx.add(BallFx.GLOW, sim.x + cos(a) * d, r * 1.1f * sin(u * PI_F) + 0.1f * r, sim.z + sin(a) * d, 0f, r * 0.2f, 0f, 0.5f, r * 0.36f, r * 0.05f, if (k == 0) 0xFFE2A0 else c, 0.6f, 0f, 0f) }
        if (!landed && feastT >= dive) {
            landed = true; grown = 0f; white = if (feastLast) 0.26f else 0.16f; shake = if (feastLast) 1.3f else 0.9f; burst(sim); val many = if (feastLast) 72 else 44
            // la lumière monte du trou, deux anneaux s'ouvrent, puis une gerbe de pierreries à sa couleur et d'or
            for (i in 0 until 7) fx.add(BallFx.GLOW, sim.x, r * (0.1f + 0.42f * i), sim.z, 0f, r * (0.5f + 0.5f * i), 0f, 0.55f + 0.05f * i, r * (1.5f - 0.15f * i), r * 0.3f, if (i % 2 == 0) 0xFFE2A0 else c, 0.55f, 0f, 1f)
            waves.add(BallFx.RING, sim.x, r * 0.06f, sim.z, 0f, 0f, 0f, 0.8f, r * 1.1f, r * (if (feastLast) 7.5f else 5f), 0xFFE2A0, 0.7f, 0f, 0f); waves.add(BallFx.RING, sim.x, r * 0.05f, sim.z, 0f, 0f, 0f, 1.1f, r * 1.0f, r * (if (feastLast) 5.4f else 3.6f), c, 1f, 0f, 0f)
            for (i in 0 until many) { val a = fx.rnd.nextFloat() * TWO_PI; val p = r * (0.5f + 1.7f * fx.rnd.nextFloat()); fx.add(if (i % 4 == 3) BallFx.SPARK else BallFx.FLAKE, sim.x + cos(a) * r * 0.3f, 0f, sim.z + sin(a) * r * 0.3f, cos(a) * p, r * (3.6f + 3.4f * fx.rnd.nextFloat()), sin(a) * p, 1.6f, r * (if (i % 4 == 3) 0.34f else 0.12f + 0.10f * fx.rnd.nextFloat()), r * 0.08f, if (i % 3 == 0) 0xF2B944 else c, 1f, r * 6f, 0.5f) }
            if (feastLast) rain = 2.6f
        }
        // le dernier : la place entière fait la fête, de plus en plus large
        if (rain > 0f) { rain -= dt; if ((rain * 10f).toInt() != ((rain + dt) * 10f).toInt()) { val a = fx.rnd.nextFloat() * TWO_PI; val d = r * (1.6f + 2.6f * fx.rnd.nextFloat()); val px = sim.x + cos(a) * d; val pz = sim.z + sin(a) * d
            for (i in 0 until 9) { val b = fx.rnd.nextFloat() * TWO_PI; val p = r * (0.3f + 0.8f * fx.rnd.nextFloat()); fx.add(if (i < 2) BallFx.SPARK else BallFx.CONFETTI, px, 0.1f * r, pz, cos(b) * p, r * (3.4f + 2.2f * fx.rnd.nextFloat()), sin(b) * p, 1.9f, r * (if (i < 2) 0.18f else 0.06f), r * 0.05f, if (i < 2) 0xFFE2A0 else RIMS[i % 3].let { q -> if (i % 4 == 0) 0xF2B944 else q }, 1f, r * 4.2f, 0.7f) } } }
    }

    private fun run(sim: HoleSim, dt: Float) {
        var left = dt; while (left > 1e-4f) { val d = min(left, 1f / 50f); sim.step(d); left -= d }
        // un peu de terre au bord quand quelque chose de lourd tombe
        dustT -= dt; if (sim.gulp > 0.10f && dustT <= 0f) { dustT = 0.09f; val r = sim.rv; for (i in 0..2) { val a = fx.rnd.nextFloat() * TWO_PI; fx.add(BallFx.PUFF, sim.x + cos(a) * r, r * 0.05f, sim.z + sin(a) * r, cos(a) * r * 0.5f, r * 0.35f, sin(a) * r * 0.5f, 0.6f, r * 0.10f, r * 0.34f, 0xE5D2B0, 0.42f, 0f, 1.5f) } }
        fx.twinkle(sim.o, sim.town, dt)
        // le chemin de lumière vers ce qu'on peut avaler
        hintT -= dt; val i = sim.hint
        if (i >= 0 && hintT <= 0f && !(scene?.show ?: true)) {
            hintT = 0.09f; val dx = sim.midX(i) - sim.x; val dz = sim.midZ(i) - sim.z; val d = sqrt(dx * dx + dz * dz); val k = (clock * 0.9f) % 1f; val a = sim.rv * 1.2f + (d - sim.rv * 1.2f) * k
            if (d > sim.rv) fx.add(BallFx.GLOW, sim.x + dx / d * a, sim.rv * (0.15f + 0.5f * sin(k * PI_F)), sim.z + dz / d * a, 0f, 0f, 0f, 0.8f, sim.rv * 0.17f, sim.rv * 0.04f, 0xFFD65A, 0.9f, 0f, 0f)
        }
    }

    /** Le doigt appelle le trou : il glisse vers lui, et s'arrête dessous. */
    private fun steer(sim: HoleSim) {
        val fx0 = px; val fy0 = py; if (fx0 < 0f) { sim.inX = 0f; sim.inY = 0f; return }
        val k = 1f / (0.22f * min(w, h)); var dx = (fx0 - holeSX) * k; var dy = (holeSY - fy0) * k; val l = sqrt(dx * dx + dy * dy)
        if (l < 0.06f) { sim.inX = 0f; sim.inY = 0f; return }
        val m = min(1f, l * 1.15f) / l; dx *= m; dy *= m; sim.inX = dx; sim.inY = dy
    }
    private fun pilot(sim: HoleSim, dt: Float) {
        goalT -= dt; if (goal < 0 || !sim.world(goal) || goalT <= 0f) { goal = sim.nearest(); goalT = 2.5f }
        if (goal < 0) { sim.inX = 0.2f; sim.inY = 0f; return }
        val dx = sim.o.x[goal] - sim.x; val dz = sim.o.z[goal] - sim.z; val d = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-3f); val k = 0.30f * min(1f, d / (0.6f * sim.r)); sim.inX = dx / d * k; sim.inY = -dz / d * k
    }

    private fun reach(k: Float): Float { val tv = tan(fov * PI_F / 360f); return k / min(tv, tv * w / h) }
    private fun s(a: Float, b: Float, v: Float = t): Float { val k = ((v - a) / (b - a)).coerceIn(0f, 1f); return k * k * (3f - 2f * k) }
    private fun pop(v: Float): Float { val u = v.coerceIn(0f, 1f) - 1f; return (1f + 2.7f * u * u * u + 1.7f * u * u).coerceAtLeast(0f) }
    private fun bell(a: Float, b: Float): Float { val k = (grown - a) / (b - a); return if (k <= 0f || k >= 1f) 0f else sin(k * PI_F).let { it * it } }

    private fun camera(sim: HoleSim, dt: Float) {
        val tall = h > w; fov = if (tall) 48f else 40f
        // (au palier, on voit d'abord le trou s'ouvrir, puis la caméra recule)
        camR += (sim.r - camR) * (1f - exp(-dt * (if (grown < 0.35f) 0.3f else 2.4f)))
        // (pendant le festin, elle s'approche pour qu'on n'en perde rien, puis reprend sa place)
        val close = if (prize == null) 0f else s(0f, 0.55f, feastT) * (1f - s(1.5f, 2.6f, feastT))
        val pitch: Float; val dist: Float; val yaw: Float
        if (mode == Mode.SHOW) { showYaw += dt * 0.05f; yaw = 0.35f * sin(showYaw); pitch = if (tall) 0.78f else 0.68f; dist = camR * reach(4.6f) } else { yaw = 0f; pitch = if (tall) 0.98f else 0.92f; dist = camR * reach(if (tall) 5.8f else 5.5f) * (1f - 0.07f * bell(0f, 0.4f)) * (1f - 0.24f * close) }
        val dx = sin(yaw); val dz = -cos(yaw); val half = dist * tan(fov * PI_F / 360f)      // (derrière le menu, le trou vit au milieu de ce que la feuille laisse libre : en haut, ou à gauche)
        val ahead = if (mode == Mode.SHOW) (if (tall) -0.50f * half / sin(pitch) else 0f) else camR * (if (tall) 1.2f else 0.5f); val left = if (mode == Mode.SHOW && !tall) -0.58f * half * w / h else 0f
        val up = 0f
        look[0] = sim.x + dx * ahead - cos(yaw) * left; look[1] = up; look[2] = sim.z + dz * ahead - sin(yaw) * left
        eye[0] = look[0] - dx * cos(pitch) * dist; eye[1] = look[1] + sin(pitch) * dist; eye[2] = look[2] - dz * cos(pitch) * dist
        focus = dist; span = camR * (if (tall) 15.5f else 18f); spanX = sim.x; spanZ = sim.z - camR * (if (tall) 3.5f else 2f)
        if (mode == Mode.INTRO) {
            val k0 = (t / (INTRO_T - 0.35f)).coerceIn(0f, 1f); val k = k0 * k0 * (3f - 2f * k0); val kk = 1f - (1f - k) * (1f - k); val i = sim.finalIndex; val tx = sim.homeX[i]; val tz = sim.homeZ[i]
            val far = reach(15f); val d = exp(ln(far) + (ln(dist) - ln(far)) * k); val a = yaw - 0.7f * (1f - k); val pp = pitch + (0.40f - pitch) * (1f - k); for (j in 0..2) l0[j] = look[j]
            look[0] = tx + (l0[0] - tx) * kk; look[1] = 6f + (l0[1] - 6f) * kk; look[2] = tz + (l0[2] - tz) * kk
            eye[0] = look[0] - sin(a) * cos(pp) * d; eye[1] = look[1] + sin(pp) * d; eye[2] = look[2] + cos(a) * cos(pp) * d; focus = d; span = max(span, min(60f, d * 0.7f)); spanX = look[0]; spanZ = look[2]
        }
    }

    // ------------------------------------------------------------------ la fin
    /** Vrai quand la fête est assez avancée pour montrer le bilan. */
    val settled: Boolean get() = mode == Mode.FINALE && t > closeT + 1.7f
    /** Nouvelles de la fin (sons) : grondement, retours, atterrissage du monument. */
    @Volatile var landings = 0; private set
    @Volatile var homecoming = false; private set

    private fun begin(sim: HoleSim) {
        mode = Mode.FINALE; t = 0f; closed = false; fell = false; landings = 0; homecoming = false; geyser = 0f; for (i in 0..2) { l0[i] = look[i]; e0[i] = eye[i] }
        val n = sim.o.n; goT = FloatArray(n) { -1f }; fromX = FloatArray(n); fromY = FloatArray(n); fromZ = FloatArray(n); flight = FloatArray(n); home = BooleanArray(n); back = FloatArray(n) { 1f }
        val o = sim.o; val away = (0 until n).filter { o.state[it] != BallObjects.DECO && (sim.mode[it] == HoleSim.EATEN || abs(o.x[it] - sim.homeX[it]) + abs(o.z[it] - sim.homeZ[it]) > 0.01f || abs(sim.q[it * 4]) + abs(sim.q[it * 4 + 2]) > 0.01f) }.sortedBy { sim.fit(it) }
        // (ce qu'un rival a encore dans le ventre ressort de son trou à lui)
        val owner = arrayOfNulls<Rival>(n); sim.rivals?.all?.forEach { v -> if (!v.out) for (i in v.belly) owner[i] = v }
        // du plus petit au plus grand ; le monument, tout à la fin
        for ((k, i) in away.withIndex()) {
            val inside = sim.mode[i] == HoleSim.EATEN; val last = i == sim.finalIndex; goT[i] = if (last) 4.5f else 1.3f + 2.7f * k / away.size + 0.25f * fx.rnd.nextFloat(); val v = owner[i]; fromX[i] = v?.x ?: if (inside) sim.x else o.x[i]; fromY[i] = if (inside) -(v?.r ?: sim.r) * 0.9f else o.y[i]; fromZ[i] = v?.z ?: if (inside) sim.z else o.z[i]
            val dx = sim.homeX[i] - fromX[i]; val dz = sim.homeZ[i] - fromZ[i]; flight[i] = if (last) 1.35f else 0.85f + 0.012f * sqrt(dx * dx + dz * dz) + 0.25f * fx.rnd.nextFloat(); if (inside) back[i] = 0f
        }
        closeT = 5.0f
    }

    private fun finale(sc: HoleScene, dt: Float) {
        val sim = sc.sim; val o = sim.o; val tall = h > w; x = sim.x; z = sim.z; fov = if (tall) 48f else 40f
        rad = sim.r * (1f + 0.05f * sin(t * 21f) * s(0.5f, 1.2f) * (1f - s(4.4f, 5f))) * (1f - s(closeT, closeT + 0.55f) * 1.001f); if (rad < 0.02f * sim.r) rad = 0f; foes = 1f - s(closeT, closeT + 0.55f)
        if (t < 1.4f) shake = max(shake, 0.7f * s(0.2f, 1.1f))
        val i1 = sim.finalIndex; geyser -= dt
        if (t > 1.2f && t < closeT && geyser <= 0f) { geyser = 0.05f; val r = sim.r; for (k in 0..3) { val a = fx.rnd.nextFloat() * TWO_PI; val v = r * (0.4f + 0.9f * fx.rnd.nextFloat()); fx.add(if (k == 0) BallFx.PUFF else if (k == 1) BallFx.SPARK else BallFx.CONFETTI, sim.x + cos(a) * r * 0.5f, 0f, sim.z + sin(a) * r * 0.5f, cos(a) * v, r * (3f + 2.4f * fx.rnd.nextFloat()), sin(a) * v, if (k > 1) 3f else 1f, r * (if (k > 1) 0.05f else 0.12f), r * (if (k > 1) 0.05f else if (k == 0) 0.5f else 0.02f), if (k == 0) 0xEBDCC0 else BallFx.PARTY[fx.rnd.nextInt(BallFx.PARTY.size)], if (k == 0) 0.35f else 1f, r * (if (k > 1) 2.6f else 4f), 0.7f) } }
        for (i in goT.indices) {
            if (goT[i] < 0f || home[i]) continue; val u = (t - goT[i]) / flight[i]; if (u <= 0f) continue
            homecoming = true; o.state[i] = BallObjects.WORLD; sim.mode[i] = HoleSim.REST; val q4 = i * 4; val hx = sim.homeX[i]; val hz = sim.homeZ[i]; val sz = sim.size(i)
            if (u >= 1f) {
                home[i] = true; back[i] = 1f; o.x[i] = hx; o.y[i] = 0f; o.z[i] = hz; o.yaw[i] = sim.homeYaw[i]; o.hop[i] = 0f; o.wobV[i] = -min(2.2f, 1.1f + 0.4f / max(0.3f, sz)); sim.q[q4] = 0f; sim.q[q4 + 2] = 0f; sim.q[q4 + 1] = sin(o.yaw[i] / 2f); sim.q[q4 + 3] = cos(o.yaw[i] / 2f); sim.leanX[i] = 0f; sim.leanZ[i] = 0f
                if (sz > 0.6f) landings++; if (sz > 1.2f) for (k in 0..4) { val a = k * TWO_PI / 5f; fx.add(BallFx.PUFF, hx + cos(a) * sz, 0.15f * sz, hz + sin(a) * sz, cos(a) * sz, sz * 0.4f, sin(a) * sz, 0.7f, sz * 0.25f, sz * 0.8f, 0xEADBBE, 0.4f, 0f, 1.6f) }
                if (i == i1) { fell = true; shake = 1f; white = 0.18f; fx.grow(hx, 2f, hz, 4f); for (k in 0..3) fx.confetti(hx + 12f * sin(k * 1.6f), 16f, hz + 12f * cos(k * 1.6f), 8f, 60) }
                continue
            }
            val dx = hx - fromX[i]; val dz = hz - fromZ[i]; val top = if (i == i1) 20f else 4f + 0.42f * sqrt(dx * dx + dz * dz) + 1.6f * sz
            o.x[i] = fromX[i] + dx * u; o.z[i] = fromZ[i] + dz * u; o.y[i] = fromY[i] * (1f - u) + 4f * top * u * (1f - u); back[i] = if (fromY[i] < 0f) s(0f, 0.38f, u) * 0.92f + 0.08f else 1f
            val a = (1f - u) * (1f - u) * (if (i == i1) 3.2f else 9f + i % 5) / 2f; val hy = sim.homeYaw[i] / 2f; val ax = sin(i * 1.7f); val az = cos(i * 1.7f); mul(ax * sin(a), 0f, az * sin(a), cos(a), 0f, sin(hy), 0f, cos(hy), sim.q, q4)
        }
        for (i in 0 until o.n) if (o.wob[i] != 0f || o.wobV[i] != 0f) { o.wobV[i] += (-o.wob[i] * 260f - o.wobV[i] * 7f) * dt; o.wob[i] += o.wobV[i] * dt }
        // (en course, le monument peut être resté debout : la fête a lieu quand même)
        if (!fell && goT[i1] < 0f && t > 4.7f) { fell = true; for (k in 0..3) fx.confetti(sim.homeX[i1] + 12f * sin(k * 1.6f), 16f, sim.homeZ[i1] + 12f * cos(k * 1.6f), 8f, 60) }
        if (t > closeT + 0.5f && !closed) { closed = true; for (k in 0..15) { val a = k * TWO_PI / 16f; fx.add(BallFx.PUFF, sim.x + cos(a), 0.3f, sim.z + sin(a), cos(a) * 5f, 1.5f, sin(a) * 5f, 0.8f, 0.6f, 2.4f, 0xEADBBE, 0.5f, 0f, 1.8f) } }
        if (fell) { geyser -= dt; if (geyser < -0.5f) { geyser = 0f; fx.confetti(sim.homeX[i1] + 20f * sin(clock * 3f), 18f, sim.homeZ[i1] + 14f * cos(clock * 2f), 7f, 16) } }
        // la caméra s'élève et tourne doucement autour du lieu ; le bilan se pose en bas (debout) ou à droite (couché)
        val k = s(0.1f, 2.0f); val yaw = 0.42f * s(0.4f, 7f) + 0.03f * max(0f, t - 7f); val pitch = 0.62f; val dist = reach(if (tall) 15f else 17f) + (if (tall) 8f else 0f); val halfH = dist * tan(fov * PI_F / 360f); val c = s(closeT, closeT + 1.4f)
        val mx = (sim.homeX[i1] * 0.75f + sim.x * 0.25f * (1f - c)); val mz = sim.homeZ[i1] * 0.75f + sim.z * 0.25f * (1f - c); val side = if (tall) 0f else 0.46f * halfH * w / h * c; val low = if (tall) -0.34f * halfH * c else 0f
        val tx = mx + cos(yaw) * side; val ty = 4f + low; val tz = mz + sin(yaw) * side
        look[0] = l0[0] + (tx - l0[0]) * k; look[1] = l0[1] + (ty - l0[1]) * k; look[2] = l0[2] + (tz - l0[2]) * k
        eye[0] = e0[0] + (tx - sin(yaw) * cos(pitch) * dist - e0[0]) * k; eye[1] = e0[1] + (ty + sin(pitch) * dist - e0[1]) * k; eye[2] = e0[2] + (tz + cos(yaw) * cos(pitch) * dist - e0[2]) * k
        focus = sqrt((look[0] - eye[0]) * (look[0] - eye[0]) + (look[1] - eye[1]) * (look[1] - eye[1]) + (look[2] - eye[2]) * (look[2] - eye[2])); span = 44f; spanX = mx; spanZ = mz
        white = max(0f, white - dt * 1.2f)
    }

    companion object { const val INTRO_T = 3.1f
        /** À quelle part de leur vol les pierres d'un rival plongent. */
        const val DIVE = 0.80f
        /** Couleur mate du bord de chaque rival : brique, bleu, prune. */
        val RIMS = intArrayOf(0xB8442F, 0x2F62A8, 0x7C3F92) }
}
