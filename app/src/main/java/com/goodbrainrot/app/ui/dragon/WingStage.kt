package com.goodbrainrot.app.ui.dragon

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// La scène : elle fait avancer le jeu, tient la caméra, anime le dragon et tout ce qui bouge autour de lui. Appelée par le moteur
// juste avant chaque image, sur le même fil.
// ===========================================================================
internal class WingStage {
    @Volatile var land: Land? = null; @Volatile var sim: WingSim? = null; @Volatile var broken = false
    val eye = Vec(); val look = Vec(); val up = Vec().set(0f, 1f, 0f); var fov = 55f
    @Volatile var title = false; private var titled = -1f        // l'écran-titre : le dragon laisse la place au logo, puis revient au milieu
    var clock = 0f; var fade = 0f; var fadeTone = 1f; var aspect = 1f
    /** Quatre foyers éclairent vraiment : x, y, z, portée, rouge, vert, bleu. */
    val fires = FloatArray(32); val flash = FloatArray(4); val sprites = Sprites(1600); val fx = WingFx()
    @Volatile var beast: Beast? = null; var dragon: Flight? = null; @Volatile var look1 = 0
    /** Le cavalier (nul tant que son fichier n'est pas lu). */
    @Volatile var riderBody: Beast? = null; var rider: Rider? = null; private set
    /** Le petit compagnon libéré vole à côté. */
    var pal: Flight? = null; var palLook = 4; var palOn = 0f; var palCage: Target? = null
    /** L'autre dragon et la grande créature de ce vol. */
    var rival: Flight? = null; private set
    var rivalLook = 0; private set; /** Le rival est noir de suie (0 à 1). */ var rivalSoot = 0f
    var rivalOn = false; private set
    var giant: Giant? = null; private set
    var giantOn = false; private set
    private val a = Vec(); /** La gueule de notre dragon. */ val mouth = Vec(); private val dir = Vec()

    // ------------------------------------------------------------------ chargement
    private class Want(val level: Int, val show: Boolean, val band: Int, val seed: Int, val token: Int, val rival: Int)
    @Volatile private var token = 0; @Volatile private var ready: WingSim? = null; @Volatile var opened = 0; private set
    private val kept = LinkedHashMap<Int, Land>(); private val building = Any()
    /** Prépare un pays sur un autre fil ; l'ancien continue de vivre jusque-là. */
    /** Feu à volonté, ou à recharger (se règle avant [open]). */
    @Volatile var easy = false
    fun open(level: Int, show: Boolean, band: Int, seed: Int, rival: Int = -1): Int {
        val w = Want(level, show, band, seed, ++token, rival)
        Thread({ try {
            // (un enfant qui fait défiler les pays n'en fait construire qu'un : le dernier)
            if (show && sim != null && synchronized(kept) { kept[level] } == null) Thread.sleep(140)
            val l = synchronized(building) { if (w.token != token) return@Thread; synchronized(kept) { kept[level] } ?: Land(WingPlans.of(level)).also { synchronized(kept) { if (kept.size >= 2) kept.remove(kept.keys.first()); kept[level] = it } } }; val s = WingSim(l.plan, l, w.band, w.show, w.seed, w.rival, easy).also { it.index = level }; if (!w.show) { l.plan.foe?.let { Herd.get(Giants.FILES[it.kind]) }; if (w.rival >= 0) Herd.get(Herd.RIVALS[w.rival]) }; if (w.token == token) { ready = s; opened = w.token } } catch (e: Throwable) { if (w.token == token) broken = true; android.util.Log.e("WingStage", "open", e) } }, "wing-open").apply { priority = Thread.NORM_PRIORITY - 1; start() }
        return token
    }
    /** Vrai quand la photo du pays choisi cache entièrement la scène : on peut changer de pays d'un coup. */
    @Volatile var covered = false
    /** La scène ne se voit pas en ce moment : c'est là que la qualité change. */
    val hidden: Boolean get() = covered || swap > 0.97f
    /** Le moteur prépare quelque chose : le fondu attend. */
    var hold = false
    val changing: Boolean get() = ready != null
    /** Pluie autour, cascade ou mer toute proche : pour le son. */
    @Volatile var wet = 0f; @Volatile var near = 0f
    /** Petit fondu entre deux pays. */
    private var swap = 0f; private var wasRing = 0; private var wasLight = 0
    private fun adopt(s: WingSim) { wet = 0f; near = 0f; for (h in s.land.set.hearths) { h.lit = h.lit0; h.glow = h.lit0 }; for (q in s.targets) q.row?.size(q.at, q.full); land = s.land; if (!s.show) s.hands = false; sim = s; fx.clear(); air = WingAir(s, this); foes = WingFoes(s, this); camSet = false; around = 0f; swing = 0f; slip.set(0f, 0f, 0f); slipL.set(0f, 0f, 0f);
        rival = s.rival?.let { q -> Herd.get(Herd.RIVALS[q.look])?.let { b -> rivalLook = q.look; Flight(b) } }; rivalOn = false; giantOn = false; giant = s.duel?.let { q -> Herd.get(Giants.FILES[q.foe.kind])?.let { b -> Giant(b, q.foe, q.ring) } }; lead = 0f; palOn = 0f; val d = dragon; if (d != null) { d.land = 0f; d.shake = 0f; d.joy = 0f; d.fire = 0f }; orbit = 0f; wasRing = 0; wasLight = 0; if (ready === s) ready = null }
    var air: WingAir? = null; private set
    private var foes: WingFoes? = null
    fun show(rivalOn: Boolean, giantOn: Boolean) { this.rivalOn = rivalOn; this.giantOn = giantOn }

    // ------------------------------------------------------------------ une image
    fun update(dt: Float) {
        clock += dt; val r = ready
        if (r != null && covered) { swap = 0f; adopt(r) } else if (r != null) { swap = min(1f, swap + dt * (if (sim == null) 99f else 3.4f)); if (swap >= 1f) adopt(r) } else if (sim != null && !hold) swap = max(0f, swap - dt * 1.7f); fade = swap * swap * (3f - 2f * swap); val s = sim ?: return; val b = beast ?: return
        val d = dragon ?: Flight(b).also { dragon = it }
        var q = dt; while (q > 1e-5f) { val h = min(q, 0.02f); s.step(h); q -= h }
        if (s.show && s.t > s.plan.post[1] && r == null) ready = WingSim(s.plan, s.land, s.band, true, 1).also { it.index = s.index }
        d.pos.set(s.x, s.y, -s.t); val ya = s.yaw(); while (ya - d.yaw > PI_F) d.wrap(TAU_F); while (ya - d.yaw < -PI_F) d.wrap(-TAU_F); d.yaw = approach(d.yaw, ya, 6f, dt); d.pitch = approach(d.pitch, s.pitch(), 5f, dt); d.roll = approach(d.roll, s.roll(), 5f, dt); d.beat = s.beat; d.fold = if (s.state == WingSim.State.WAIT || s.state == WingSim.State.FEAST) 0.75f else s.fold; d.fire = if (s.fire > 0.3f) 1f else 0f; d.land = s.landing; d.shake = s.shake
        d.lookX = (-s.vx * -0.05f).coerceIn(-0.8f, 0.8f); d.lookY = (s.vy * 0.04f).coerceIn(-0.6f, 0.6f); d.joy = if (s.state == WingSim.State.FEAST) 1f else if (s.boost > 1f) 0.7f else 0f; val aim = s.aim; if (aim != null && s.fire > 0.3f) { val h = head(s); val ex = aim.x - s.x; val et = aim.t - s.t; val f = ex * sin(h) + et * cos(h); d.lookX = kotlin.math.atan2(ex * cos(h) - et * sin(h), max(f, 0f) + 4f).coerceIn(-1.2f, 1.2f) }
        val rings = s.ringN + s.hardN; if (rings > wasRing) d.cheer(); wasRing = rings; if (s.state == WingSim.State.WAIT && s.since < 1.2f) d.cheer(0.3f)
        if (s.lightN > wasLight) d.turnBack(if (s.targets.lastOrNull { it.kind == Target.TORCH && it.done }.let { (it?.x ?: s.x) >= s.x }) 1f else -1f); wasLight = s.lightN
        d.step(dt); val rb = riderBody; if (rb != null) { val k = rider?.takeIf { it.m === rb } ?: Rider(rb, Riders.CHOICE).also { rider = it }; k.step(d, s.speed, dt) }; if (d.stroke && !s.show) strokes++; foes?.move(dt)
        friend(s, b, dt); camera(s, d, dt)
        sprites.clear(); flame(s, d, dt); air?.update(dt); foes?.effects(dt); goods(s, dt); fx.step(dt, s.land); fx.draw(sprites); lamps(s, dt)
        flash[3] = max(0f, flash[3] - dt * 3.2f)
    }
    /** Le cap du tracé pendant le tour de la grande créature (0 ailleurs : le pays va tout droit). */
    private fun head(s: WingSim) = if (s.dueling) s.heading(s.r) else 0f
    /** Battements entendus depuis le début. */
    @Volatile var strokes = 0

    // ------------------------------------------------------------------ caméra
    private var camSet = false; private val ce = Vec(); private val cl = Vec(); private var kick = 0f; private var orbit = 0f
    private companion object { const val LEAD = 3.6f; const val LOW = 0.54f; val FIREWORK = intArrayOf(WingFx.ROSE, WingFx.CYAN, WingFx.GOLD, WingFx.LIME) }
    /** Pour les images d'essai : la caméra est posée à la main. */
    var free = false
    /** En vol, ce qui passe entre l'œil et le dragon s'efface en deçà de cette distance. */
    var thin = 0f; private set
    private fun camera(s: WingSim, d: Flight, dt: Float) {
        if (free) return
        val tall = aspect < 1f; val p = s.plan; val slim = if (tall) sat((0.62f - aspect) / 0.16f) else 0f; val back = if (tall) mix(17.5f, 24f, slim) else 12.6f; val high = if (tall) mix(5.2f, 6.6f, slim) else 3.5f; /* couché, il y a moins de hauteur : l'œil descend avec le dragon */ val dip = if (tall) 0.78f else 0.90f; val near = if (tall) mix(0.86f, 0.98f, slim) else 0.80f; thin = if (s.state == WingSim.State.FLY && !s.show) back - 1.5f else 0f; kick = approach(kick, if (s.rush > 0.3f) 1.6f else if (s.boost > 0.3f) 1f else 0f, 3f, dt)
        when {
            s.show -> { // le menu : la caméra se balance doucement autour du dragon, du côté où ce pays est le plus beau
                orbit += dt; val m = p.post; val a0 = m[2] + m[3] * sin(orbit * 0.16f); val r = if (tall) 21f else 17f; val sx = sin(a0) * r; val sz = cos(a0) * r; a.set(s.x + sx, s.y + 2.9f + 1.5f * sin(orbit * 0.13f), -s.t + sz); ce.set(a); val to = if (title) 1f else 0f; titled = if (titled < 0f) to else approach(titled, to, 2.4f, dt); val sh = if (tall) mix(-3.4f, 2.8f, titled) else -0.9f; val off = if (tall) 0f else 5.2f * titled; cl.set(s.x - cos(a0) * off, s.y + sh, -s.t + sin(a0) * off); fov = if (tall) 62f else 50f
            }
            s.state == WingSim.State.FLY || s.state == WingSim.State.LAND -> {
                val k = if (s.state == WingSim.State.LAND) step01(2.2f, 5.4f, s.since) else 0f; val c = s.t - back - 2.5f * kick; if (s.dueling) { circle(s, dt, back + 2.5f * kick, high, near, dip, tall, slim); fov = (if (tall) 68f else 58f) + 9f * kick; s.hands = true } else {
                val x = mix(p.px(c), p.px(s.t), 0.5f * slim) + s.ox * near; val y = mix(p.py(c + 6f) + s.oy * dip, s.y, if (s.state == WingSim.State.LAND) 1f else 0f) + high; 
                val ex = mix(x, s.x + (if (tall) 5f else 13f), k); val ey = mix(y, s.perchY + (if (tall) 8.5f else 6.5f), k); val et = mix(c, s.perchT - 21f, k)
                val lt = s.t + 26f; val lx = mix(p.px(lt) + s.ox * (near - 0.17f), s.x, k); val ly = mix(p.py(lt) + s.oy * (dip - 0.23f) + (if (tall) -0.4f else -0.7f), s.y + 2.4f, k); val lz = mix(lt, s.perchT + 3f, k); val rate = if (s.state == WingSim.State.LAND) 3f else 7f
                if (!camSet) { ce.set(ex, ey, -et); cl.set(lx, ly, -lz); camSet = true } else { ce.x = approach(ce.x, ex, rate, dt); ce.y = approach(ce.y, ey, rate * 0.75f, dt); ce.z = -et; cl.x = approach(cl.x, lx, rate, dt); cl.y = approach(cl.y, ly, rate * 0.7f, dt); cl.z = -lz }
                if (s.state == WingSim.State.LAND) { // le regard reste sur le dragon jusqu'à ce qu'il soit posé
                    val g = step01(0f, 1.2f, s.since) * (1f - 0.55f * k); val dz = max(4f, ce.z + s.t); val far = max(4f, ce.z - cl.z); val qx = ce.x + (s.x - ce.x) * far / dz; val qy = ce.y + (s.y + (if (tall) 2.2f else 1.6f) - ce.y) * far / dz; cl.x = mix(cl.x, qx, g); cl.y = mix(cl.y, qy, g * 0.8f) }
                fov = (if (tall) 68f else 58f) + 9f * kick
                // le départ, vu de face : l'enfant sourit, puis la caméra passe derrière lui et lui laisse les rênes
                if (s.state == WingSim.State.FLY && lead < LEAD) {
                    lead += dt * (if (s.holding) 1.7f else 1f); val u = sat(lead / LEAD); val w = step01(0.38f, 0.90f, u); val a0 = 2.62f * (1f - w); val r = mix(if (tall) 10.8f else 8.4f, back, w); val q = step01(0.72f, 1f, u); val h = mix(1.5f + 1.2f * u, high, w)
                    ce.x = mix(s.x + sin(a0) * r, ce.x, q); ce.y = mix(s.y + h, ce.y, q); ce.z = mix(-s.t + cos(a0) * r, -c, q); val g = step01(0.78f, 1f, u); cl.x = mix(s.x, cl.x, g); cl.y = mix(s.y + (if (tall) 0.3f else 0.7f), cl.y, g); cl.z = mix(-s.t - 0.3f, cl.z, g); fov = mix(if (tall) 58f else 50f, fov, w); thin = if (u < 0.9f) 0f else thin
                }
                s.hands = lead >= LEAD * 0.86f
                // l'arrivée, vue de face : le dragon vient vers nous et se pose
                if (s.state == WingSim.State.LAND) { val w = step01(1.5f, 3.9f, s.since); front(s, tall, w) } }
            }
            s.state == WingSim.State.WAIT && s.since < 1.7f -> front(s, tall, 1f)
            else -> { // la fête : on s'éloigne en tournant, le pays entier apparaît
                orbit += dt * (if (s.state == WingSim.State.WAIT) 0.08f else 0.17f); val u = if (s.state == WingSim.State.FEAST) step01(0.6f, 7f, s.since) else 0f; val r = if (tall) mix(19f, 20.5f, u) else mix(12.5f, 17f, u); val a0 = if (tall) 0.26f + 0.30f * sin(orbit) else mix(0.58f, 0.10f, u) + mix(1.05f, 0.48f, u) * sin(orbit); val tx = s.x + sin(a0) * r; val ty = s.perchY + (if (tall) 8.5f else mix(5.6f, 7.6f, u)); val tz = -s.perchT + cos(a0) * r
                ce.x = approach(ce.x, tx, 2f, dt); ce.y = approach(ce.y, ty, 2f, dt); ce.z = approach(ce.z, tz, 2f, dt); val aside = if (tall) 0f else 3.9f * aspect.coerceAtMost(2.2f) * u; cl.x = approach(cl.x, s.x - (if (tall) 1.5f else 0f) + cos(a0) * aside, 2.5f, dt); // couché, le panneau tient la droite : le dragon passe à gauche
                 cl.y = approach(cl.y, s.perchY + mix(2.6f, 4.4f, u) - (if (tall) 3f * u else 0f), 2.5f, dt); cl.z = approach(cl.z, -s.perchT - 3f - sin(a0) * aside, 2.5f, dt); fov = approach(fov, if (tall) 64f else 58f, 2f, dt)
            }
        }
        // jamais dans le sol
        val gy = max(s.land.at(ce.x, -ce.z), p.water) + 2.4f; if (ce.y < gy) ce.y = gy
        val j = s.shake * 0.35f + kick * 0.03f + quake * 0.25f; quake = max(0f, quake - dt * 0.9f); eye.set(ce.x + sin(clock * 41f) * j, ce.y + sin(clock * 53f + 1f) * j, ce.z); look.set(cl); val r = if (s.show) 0f else d.roll * 0.16f; up.set(-sin(r), cos(r), 0f)
    }
    /** Autour de la grande créature : l'œil suit le tracé, et se décale pour la garder dans l'image sans jamais perdre le dragon. */
    private var around = 0f; private var swing = 0f; private var camX = 0f; private var camY = 0f; private val slip = Vec(); private val slipL = Vec(); private val at = FloatArray(3)
    private fun circle(s: WingSim, dt: Float, back: Float, high: Float, near: Float, dip: Float, tall: Boolean, slim: Float) {
        val q = s.duel!!; val thin = if (q.foe.kind == Foe.TORTOISE) 1f else 1.16f; val first = around == 0f; around += dt; val h0 = s.heading(s.r + 7f); val gx = q.ring.cx - s.x; val gt = q.foe.t - s.t; val far = sqrt(gx * gx + gt * gt); var w = kotlin.math.atan2(gx, gt) - h0; while (w > PI_F) w -= TAU_F; while (w < -PI_F) w += TAU_F
        // là où l'on va : la corde du tracé, vers le prochain anneau. Un anneau sur la même ligne que l'enfant est alors juste derrière son dragon, un anneau plus à droite est plus à droite
        val goal = s.goal; val gap = if (goal != null) goal.t - s.r else 75f; s.route(s.r, s.ox, 0f, at); val sx = at[0]; val st = at[2]; s.route(s.r + gap.coerceIn(16f, 75f), s.ox, 0f, at); var way = kotlin.math.atan2(at[0] - sx, at[2] - st) - h0; while (way > PI_F) way -= TAU_F; while (way < -PI_F) way += TAU_F
        // entre deux anneaux, le regard glisse un peu plus vers la créature
        val see = (w * (if (tall) 0.72f else 0.55f) * thin).coerceIn((if (tall) -1.05f else -0.80f) * thin, (if (tall) 1.05f else 0.80f) * thin) * step01(14f, 46f, far) * step01(300f, 190f, far); val more = if (tall) 0.42f else 0.30f; val on = if (goal != null) step01(82f, 60f, gap) else 0f; val free = way + (see - way).coerceIn(-more, more)
        swing = approach(swing, mix(free, way, on), mix(1.8f, 4.5f, on), dt)
        if (first) { camX = s.ox * near; camY = s.oy * dip } else { camX = approach(camX, s.ox * near, 7f, dt); camY = approach(camY, s.oy * dip, 5f, dt) }
        val h = h0 * step01(0f, 60f, s.r - s.stopAt) + swing; val fx = sin(h); val ft = cos(h); val big = 1f + 0.30f * step01(0f, 1f, abs(swing) * 1.25f)
        s.route(s.r, camX, camY, at); val bx = at[0]; val by = at[1]; val bt = at[2]; s.route(s.r + 24f, 0f, camY * 0.75f, at); val ahead = at[1]
        val ex = bx - fx * back * big; val ey = by + high * big; val et = bt - ft * back * big; val lx = bx + fx * 26f; val ly = mix(by, ahead, 0.7f) + (if (tall) 1.2f else -0.2f) + 5f * abs(swing) + (if (q.foe.kind == Foe.OWL) (if (tall) 8f else 12f) * step01(150f, 60f, far) else if (q.foe.kind == Foe.SERPENT && !tall) 5f * step01(130f, 60f, far) else 0f) - 9f * step01(48f, 74f, s.y - q.foe.y) * step01(120f, 70f, far); val lt = bt + ft * 26f
        if (first) { slip.set(ce.x - ex, ce.y - ey, ce.z + et); slipL.set(cl.x - lx, cl.y - ly, cl.z + lt) }; val k = 1f - step01(0f, 1.6f, around)
        ce.set(ex + slip.x * k, ey + slip.y * k, -et + slip.z * k); cl.set(lx + slipL.x * k, ly + slipL.y * k, -lt + slipL.z * k)
        // le regard monte vers la créature, mais le dragon de l'enfant reste toujours entier dans l'image
        val dx = s.x - ce.x; val dz = -s.t - ce.z; val lx2 = cl.x - ce.x; val lz2 = cl.z - ce.z; val most = kotlin.math.atan2(s.y - ce.y, sqrt(dx * dx + dz * dz)) + kotlin.math.atan(LOW * kotlin.math.tan((if (tall) 34f else 29f) * PI_F / 180f)); cl.y = min(cl.y, ce.y + sqrt(lx2 * lx2 + lz2 * lz2) * kotlin.math.tan(most))
    }
    var quake = 0f
    /** Vue de face de l'arrivée, au bord du perchoir. */
    private fun front(s: WingSim, tall: Boolean, w: Float) {
        val v = if (s.state == WingSim.State.LAND) step01(0.2f, 1.6f, s.since) else 1f; val ex = s.x + (if (tall) 6.6f else 7.2f); val ey = s.perchY + (if (tall) 4.4f else 3.6f); val ez = -s.perchT - (if (tall) 10.5f else 7.2f)
        ce.x = mix(ce.x, ex + 5f * sin(w * PI_F), w); ce.y = mix(ce.y, ey, w); ce.z = mix(ce.z, ez, w); cl.x = mix(cl.x, s.x, v); cl.y = mix(cl.y, s.y + (if (tall) 0.2f else 0.9f), v); cl.z = mix(cl.z, -s.t, v); fov = mix(fov, if (tall) 60f else 52f, w)
    }
    private var lead = 0f

    // ------------------------------------------------------------------ feu
    private fun flame(s: WingSim, d: Flight, dt: Float) {
        d.bones.world(B.HEAD, 0f, 0.98f, -4.05f, mouth); val aim = s.aim
        if (d.fire > 0.5f && s.burn?.clashing != true) { // (au duel, les deux jets se dessinent ensemble)
            if (s.state == WingSim.State.FEAST) dir.set(s.x - mouth.x, s.perchY + 5.0f - mouth.y, -s.perchT - 9f - mouth.z).unit() else if (aim != null) dir.set(aim.x - mouth.x, aim.y - mouth.y, -aim.t - mouth.z).unit() else { val yw = d.yaw; dir.set(-sin(yw), sin(d.pitch) - 0.05f, -cos(yw)).unit() }
            val sup = s.strong; val huge = if (sup) 1.6f else 1f; val v = if (s.state == WingSim.State.FEAST) 26f else if (sup) 96f else if (s.dueling) 84f else 62f; val h = head(s); val fw = sin(h) * s.speed * 0.6f; val fz = cos(h) * s.speed * 0.6f; for (i in 0 until (if (sup) 5 else 3)) { val j = fx.rnd(); fx.add(mouth.x + dir.x * j, mouth.y + dir.y * j, mouth.z + dir.z * j, dir.x * v + (fx.rnd() - 0.5f) * 5f + fw, dir.y * v + (fx.rnd() - 0.5f) * 5f, dir.z * v + (fx.rnd() - 0.5f) * 5f - fz, 0.62f + 0.25f * fx.rnd(), 0.45f * huge, 2.6f * huge, if (sup) WingFx.SUPER else WingFx.FIRE) }
            fx.add(mouth.x, mouth.y, mouth.z, dir.x * v * 0.7f + (fx.rnd() - 0.5f) * 9f + fw, dir.y * v * 0.7f + fx.rnd() * 6f, dir.z * v * 0.7f - fz, 0.9f, 0.10f, 0.05f, if (sup) WingFx.VIOLET else WingFx.EMBER)
            if (sup) { // le cœur blanc, le halo violet et des éclairs qui courent le long du jet
                sprites.add(mouth.x + dir.x, mouth.y + dir.y, mouth.z + dir.z, 4.4f, 0.42f, 0.08f, 1f, 0.42f, 0f, Sprites.GLOW); sprites.add(mouth.x + dir.x * 0.6f, mouth.y + dir.y * 0.6f, mouth.z + dir.z * 0.6f, 1.3f, 1f, 0.90f, 1f, 0.75f, 0f, Sprites.GLOW)
                for (i in 0..2) { val a = 3f + 9f * i + 5f * chance((clock * 20f).toInt() + i * 7, 11); sprites.add(mouth.x + dir.x * a, mouth.y + dir.y * a + 0.5f * sin(clock * 31f + i), mouth.z + dir.z * a, 2.6f + 1.1f * i, 0.86f, 0.62f, 1f, 0.70f, 0f, Sprites.BOLT, clock * 9f + i * 2.1f, chance((clock * 16f).toInt() + i, 4)) }
            } else sprites.add(mouth.x + dir.x, mouth.y + dir.y, mouth.z + dir.z, 2.6f, 1f, 0.62f, 0.25f, 0.8f, 0f, Sprites.GLOW)
        }
    }
    /** Les quatre foyers les plus utiles éclairent la scène ; leurs flammes, elles, brûlent toutes. */
    private val pick = IntArray(4); private val pickV = FloatArray(4)
    private fun lamps(s: WingSim, dt: Float) {
        pickV.fill(0f); val hs = s.land.set.hearths; val e = eye
        for ((i, h) in hs.withIndex()) {
            h.glow = approach(h.glow, h.lit, 3f, dt); if (h.glow < 0.02f) continue; val dx = h.x - s.x; val dy = h.y - s.y; val dz = h.z + s.t; val d2 = dx * dx + dy * dy + dz * dz; val v = h.glow * h.reach * h.reach * h.size / (d2 + 60f); var k = i; var kv = v; for (j in 0..3) if (kv > pickV[j]) { val o = pick[j]; val ov = pickV[j]; pick[j] = k; pickV[j] = kv; k = o; kv = ov }
            val ex = h.x - e.x; val ez = h.z - e.z; val dd = ex * ex + ez * ez; if (dd > 620f * 620f || !front(h.x, h.y, h.z, 8f)) continue; val f = 0.92f + 0.08f * sin(clock * 11f + i * 2.1f); val c = h.color; val g = h.glow * f
            if (h.size > 0.35f) { sprites.add(h.x, h.y + h.size * 1.15f, h.z, h.size * 1.35f * (0.3f + 0.7f * h.glow), c[0], c[1], c[2], g, 1f, Sprites.FLAME, 0f, (i * 0.371f) % 1f); if (dd < 140f * 140f) sprites.add(h.x, h.y + h.size * 0.95f, h.z, h.size * 0.95f, c[0], c[1] * 1.1f, c[2], g, 1f, Sprites.FLAME, 0.12f, (i * 0.713f + 0.4f) % 1f) }
            sprites.add(h.x, h.y + h.size * 0.8f, h.z, h.size * 4.6f, c[0], c[1], c[2], 0.42f * g, 0f, Sprites.GLOW)
        }
        for (j in 0..3) { val o = j * 8; if (pickV[j] <= 0f) { fires[o + 3] = 0f; continue }; val h = hs[pick[j]]; val f = (0.9f + 0.1f * sin(clock * 13f + j * 1.7f)) * h.glow * 7.5f * h.size.coerceIn(0.6f, 2f); fires[o] = h.x; fires[o + 1] = h.y + h.size; fires[o + 2] = h.z; fires[o + 3] = h.reach; val c = h.color; fires[o + 4] = c[0] * f; fires[o + 5] = c[1] * c[1] * f; fires[o + 6] = c[2] * c[2] * f }
        // le souffle du dragon éclaire aussi
        val d = dragon; if (d != null && d.fire > 0.5f) { fires[24] = mouth.x + dir.x * 5f; fires[25] = mouth.y + dir.y * 5f; fires[26] = mouth.z + dir.z * 5f; fires[27] = 26f; val f = if (s.state == WingSim.State.FEAST) 0.35f else 1f; if (s.strong) { fires[27] = 38f; fires[28] = 3.4f * f; fires[29] = 0.5f * f; fires[30] = 8.5f * f } else { fires[28] = 9f * f; fires[29] = 3.6f * f; fires[30] = 0.8f * f } }
    }
    private fun front(x: Float, y: Float, z: Float, r: Float): Boolean { val fx = look.x - eye.x; val fy = look.y - eye.y; val fz = look.z - eye.z; return (x - eye.x) * fx + (y - eye.y) * fy + (z - eye.z) * fz > -r * 26f }

    // ------------------------------------------------------------------ perles, anneaux, cerfs-volants
    private var prizes: WingPrizeView? = null; private var wasOrb = 0; private var hoopSim: WingSim? = null; private var rRing: Row? = null; private val rKite = arrayOfNulls<Row>(KiteWay.HUES); private var kiteAt = IntArray(0)
    private fun goods(s: WingSim, dt: Float) {
        val p = s.plan; val set = s.land.set
        if (hoopSim !== s) { hoopSim = s; prizes = WingPrizeView(s, this); rRing = set.row(WingKit.ring(), 700f, false).also { it.n = 0; for (h in s.hoops) set.put(it, 0f, 0f, 0f); if (s.burn != null) for (i in 0 until Burn.SLOTS) set.put(it, 0f, 0f, 0f, 0f, 0f) }; for (h in rKite.indices) rKite[h] = set.row(WingKit.kite(h), 700f, true, WingKit.WIND).also { it.n = 0 }; kiteAt = IntArray(s.targets.size) { i -> val q = s.targets[i]; val w = q.way; if (w == null) -1 else set.put(rKite[w.hue]!!, q.x, q.y, -q.t, 0f, 0f) } }
        val ho = head(s)
        for (o in s.orbs) { val d = o.t - s.r; if (d < -30f) continue; if (d > 260f) break; if (o.taken) continue; s.route(o.at, o.ax, o.ay, at); if (o.drop > 0f) fall(1f - o.drop / o.fall, o.sx, o.sy, o.st); val x = at[0]; val y = at[1] + 0.16f * sin(clock * 2.2f + o.t * 0.4f); val k = step01(260f, 200f, d) * (if (s.show) 0.85f else 1f); sprites.add(x, y, -at[2], if (o.got > 0f) 1.5f else 1.95f, 1f, 0.80f, 0.36f, k, 1f, Sprites.PEARL, 0f, chance(o.t.toInt(), 3)) }
        if (s.orbN != wasOrb) { if (s.orbN > wasOrb) { val d = dragon!!; for (i in 0 until 4) fx.add(d.pos.x + (fx.rnd() - 0.5f) * 2f, d.pos.y + (fx.rnd() - 0.2f) * 2f, d.pos.z - 1f, sin(ho) * (s.speed - 6f) + (fx.rnd() - 0.5f) * 7f, fx.rnd() * 5f, -cos(ho) * (s.speed - 7f) + 4f * fx.rnd(), 0.6f, 0.16f, 0.02f, WingFx.GOLD) }; wasOrb = s.orbN }
        val rr = rRing!!
        for ((i, h) in s.hoops.withIndex()) {
            val d = h.t - s.r; if (d < -40f || d > 700f) { rr.size(i, 0f); continue }; s.route(h.t, h.x, h.y, at); val x = at[0]; val y = at[1]; val z = -at[2]; val yaw = -s.heading(h.t); val taken = h.state == 2; val on = h.state > 0
            rr.move(i, x, y, z); rr.size(i, h.r * (if (on) 1f + 0.8f * step01(0f, 0.5f, h.age) else 1f) * (if (on) 1f - step01(0.3f, 0.7f, h.age) else 1f)); rr.turn(i, yaw, 0f, clock * 0.4f); if (h.hard) rr.tint(i, 0.55f, 0.9f, 1.25f) else rr.tint(i, 1f, 1f, 1f)
            if (d in -2f..420f && !on) { if (h.hard) sprites.add(x, y, z, h.r * 1.15f, 0.45f, 0.85f, 1f, 0.5f, 0f, Sprites.HALO) else sprites.add(x, y, z, h.r * 1.15f, 1f, 0.78f, 0.38f, 0.42f, 0f, Sprites.HALO) }
            if (on && h.age < 0.05f) for (k in 0 until 18) { val a = k * TAU_F / 18f; fx.add(x + cos(a) * h.r * cos(yaw), y + sin(a) * h.r, z - cos(a) * h.r * sin(yaw), cos(a) * 5f * cos(yaw) + (if (taken) 0f else sin(ho) * s.speed * 0.8f), sin(a) * 5f, cos(a) * 5f * -sin(yaw) - (if (taken) 0f else cos(ho) * s.speed * 0.8f), 0.8f, 0.22f, 0.02f, WingFx.GOLD) }
        }
        if (s.burn != null) foes?.hoops(rr, s.hoops.size); kites(s, dt); prizes?.draw(dt)
        for (q in s.drafts) { val d = q.t - s.t; if (d in -10f..320f) { val x = p.px(q.t) + q.x; for (k in 0 until 7) { val u = ((clock * 0.35f + k / 7f) % 1f); val a = clock * 1.6f + k * 2.1f; sprites.add(x + cos(a) * 3.2f, p.py(q.t) - 9f + 22f * u, -q.t + sin(a) * 3.2f, 3.2f, 0.75f, 0.92f, 1f, 0.26f * sin(u * PI_F), 0.0f, Sprites.SMOKE, a, k * 0.13f) }; if (fx.rnd() < 0.5f) fx.add(x + (fx.rnd() - 0.5f) * 7f, p.py(q.t) - 8f, -q.t + (fx.rnd() - 0.5f) * 7f, 0f, 13f, 0f, 1.5f, 0.14f, 0.03f, WingFx.GOLD) } }
        for (q in s.targets) if (q.kind == Target.TORCH && !q.done) { val d = q.t - s.t; if (d in 0f..150f) sprites.add(q.x, q.y + 0.6f, -q.t, 2.6f + 0.35f * sin(clock * 5f), 1f, 0.72f, 0.32f, 0.55f * step01(150f, 90f, d), 0f, Sprites.HALO) } else if (q.done && q.age < 0.05f && q.kind == Target.TORCH) burst(q.x, q.y + 1f, -q.t, 22)
        for (q in s.targets) { val r = q.row ?: continue; if (!q.done) { if (q.heat > 0f && fx.rnd() < 0.5f) fx.add(q.x + (fx.rnd() - 0.5f) * q.r, q.y + (fx.rnd() - 0.5f) * q.r, -q.t + 2f, 0f, 3f, 0f, 0.8f, 0.8f, 1.8f, WingFx.PUFF); continue }
            if (q.age < 0.05f) { if (q.kind == Target.ICE) for (k in 0 until 60) fx.add(q.x + (fx.rnd() - 0.5f) * 2f * q.r, q.y + (fx.rnd() - 0.5f) * 1.6f * q.r, -q.t, (fx.rnd() - 0.5f) * 14f, 4f + 9f * fx.rnd(), -s.speed * (0.5f + 0.7f * fx.rnd()), 1.3f, 0.75f, 0.35f, WingFx.SHARD) else burst(q.x, q.y + 1f, -q.t, 60, WingFx.GOLD, 12f) }; r.size(q.at, q.full * (1f - step01(0f, 0.30f, q.age))) }
        if (s.state == WingSim.State.FEAST) feast(s, dt)
    }
    /** Les cerfs-volants de fête : ils se penchent dans leurs virages ; embrasés, ils filent vers le haut et éclatent en gerbe de couleur. */
    private fun kites(s: WingSim, dt: Float) {
        for ((i, q) in s.targets.withIndex()) {
            val w = q.way ?: continue; val r = rKite[w.hue]!!; val j = kiteAt[i]; val d = q.t - s.t; if (d < -30f || d > 430f || w.popped) { r.size(j, 0f); continue }
            val up = if (q.done) q.age * (7f + 34f * q.age) else 0f; val y = q.y + up; val z = -q.t; val lean = (w.lean * 0.045f).coerceIn(-0.55f, 0.55f); r.move(j, q.x, y, z); r.turn(j, lean * 0.5f + 0.12f * sin(clock * 0.9f + i), -0.20f + 0.06f * sin(clock * 1.7f + i), -lean + 0.05f * sin(clock * 2.3f + i * 2f)); r.size(j, step01(430f, 350f, d) * (if (q.done) 1f - 0.75f * step01(0.15f, 0.5f, q.age) else 1f))
            if (q.done) { val k = step01(0f, 0.10f, q.age); for (n in 0..2) sprites.add(q.x + (n - 1) * 1.3f, y - 1.2f + 0.5f * (n % 2), z + 0.6f, (2.9f - 0.5f * abs(n - 1)) * k, 1f, 0.55f, 0.20f, 0.9f, 1f, Sprites.FLAME, (n - 1) * -0.15f, chance(i * 3 + n, 7)); sprites.add(q.x, y, z, 7f * k, 1f, 0.6f, 0.25f, 0.5f, 0f, Sprites.GLOW); fx.add(q.x + (fx.rnd() - 0.5f) * 3f, y - 2f, z, (fx.rnd() - 0.5f) * 4f, -3f, 0f, 0.8f, 0.14f, 0.04f, WingFx.EMBER)
                if (q.age > 0.48f) { w.popped = true; r.size(j, 0f); burst(q.x, y + 1f, z, 70, FIREWORK[w.hue], 17f); burst(q.x, y + 1f, z, 26, WingFx.GOLD, 9f) }; continue }
            if (q === s.aim) sprites.add(q.x, q.y - 0.4f, z + 0.5f, 4.3f + 0.35f * sin(clock * 6f), 1f, 0.72f, 0.32f, 0.55f, 0f, Sprites.HALO)
            if (q.heat > 0f && fx.rnd() < 0.6f) fx.add(q.x + (fx.rnd() - 0.5f) * 3f, q.y - 1f, z + 0.5f, 0f, 4f, 0f, 0.7f, 0.2f, 0.04f, WingFx.EMBER)
        }
    }
    /** Ce que le rival lâche : de lui jusqu'à sa place ([at]), en retombant. */
    fun fall(u: Float, x: Float, y: Float, t: Float, o: FloatArray = at) { val k = u * (2f - u); o[0] = mix(x, o[0], k); o[1] = mix(y, o[1], k) + 5f * sin(u * PI_F); o[2] = mix(t, o[2], k) }
    fun burst(x: Float, y: Float, z: Float, n: Int, kind: Int = WingFx.GOLD, v: Float = 9f) { for (i in 0 until n) { val a = fx.rnd() * TAU_F; val u = fx.rnd() * 2f - 1f; val c = sqrt(1f - u * u); val q = v * (0.5f + 0.5f * fx.rnd()); fx.add(x, y, z, cos(a) * c * q, u * q + 2f, sin(a) * c * q, 0.7f + 0.8f * fx.rnd(), 0.24f, 0.02f, kind) } }

    /** La grande vasque s'embrase, toutes les lumières du pays s'allument, des gerbes montent dans le ciel. */
    private var feastT = 0f
    private fun feast(s: WingSim, dt: Float) {
        val x = s.x; val y = s.perchY + 4.0f; val z = -s.perchT - 9f; val k = step01(0.5f, 1.3f, s.since); if (s.since < 0.1f) feastT = 0f
        if (k > 0f) { for (i in 0..2) sprites.add(x + (i - 1) * 0.7f, y + 2.35f * k, z + 0.1f * i, (3.5f - abs(i - 1) * 0.8f) * k, 1f, 0.52f, 0.17f, if (i == 1) 0.80f else 0.55f, 1f, Sprites.FLAME, (i - 1) * -0.10f, i * 0.31f); sprites.add(x, y + 3f, z, 14f * k, 1f, 0.55f, 0.20f, 0.30f, 0f, Sprites.GLOW); val f = k * (0.9f + 0.1f * sin(clock * 11f)); fires[0] = x; fires[1] = y + 3.5f; fires[2] = z; fires[3] = 30f; fires[4] = 3.2f * f; fires[5] = 1.25f * f; fires[6] = 0.28f * f
            for ((i, h) in s.land.set.hearths.withIndex()) if (h.lit < 1f && s.since > 0.9f + (abs(h.z + s.perchT) * 0.0016f) + (i % 5) * 0.05f) h.lit = 1f }
        if (s.since > 1f && s.since - dt <= 1f) { burst(x, y + 3f, z, 70, WingFx.GOLD, 24f); quake = 0.6f }
        feastT -= dt; if (s.since > 1.3f && feastT < 0f && s.since < 26f) { feastT = 0.42f + 0.4f * fx.rnd(); val a = fx.rnd() * TAU_F; val r = 22f + 46f * fx.rnd(); val bx = x + cos(a) * r; val by = y + 14f + 22f * fx.rnd(); val bz = z - 14f + sin(a) * r; val c = (fx.rnd() * 3.99f).toInt(); burst(bx, by, bz, 44, intArrayOf(WingFx.GOLD, WingFx.CYAN, WingFx.ROSE, WingFx.LIME)[c], 15f) }
        if (fx.rnd() < dt * 26f) { val a = fx.rnd() * TAU_F; val r = 6f + 30f * fx.rnd(); fx.add(x + cos(a) * r, y - 5f, z + sin(a) * r, 0f, 2.6f + 2f * fx.rnd(), 0f, 5f, 0.20f, 0.06f, WingFx.GOLD) }
    }

    // ------------------------------------------------------------------ compagnon
    private fun friend(s: WingSim, b: Beast, dt: Float) {
        val cage = s.targets.firstOrNull { it.kind == Target.FRIEND }; palCage = cage; if (cage == null && !withPal) { pal = null; return }; val f = pal ?: Flight(b).also { pal = it }; f.size = 0.46f
        if (cage != null && !cage.done) { if (abs(cage.t - s.t) > 500f) { palOn = 0f; return }; palOn = 1f; f.pos.set(cage.x, cage.y - 0.4f, -cage.t); f.yaw = PI_F + 0.35f * sin(clock * 0.8f); f.pitch = 0f; f.roll = 0f; f.beat = 0f; f.fold = 0.9f; f.land = 1f; f.lookX = 0.5f * sin(clock * 0.9f); f.joy = 0f; f.fire = 0f; f.step(dt); return }
        // libre : il rejoint le grand dragon et danse autour
        palOn = 1f; val u = if (cage != null) step01(0f, 2.6f, s.friend) else 1f; val g = if (s.landing > 0.05f || s.state == WingSim.State.WAIT || s.state == WingSim.State.FEAST) -1f else if (s.ox > 3f) -1f else if (s.ox < -3f) 1f else palSide; palSide = g; side = approach(side, g, 1.2f, dt); val rest = s.landing; val hh = head(s); val la = side * (6.6f + 0.8f * sin(clock * 0.7f)); val fo = 3.5f + 2f * sin(clock * 0.5f) - 5f * rest; val tx = s.x + la * cos(hh) + fo * sin(hh); val ty = s.y + 1.4f + 1.1f * sin(clock * 0.9f); val tt = s.t + fo * cos(hh) - la * sin(hh)
        val x0 = f.pos.x; val y0 = f.pos.y; val hop = sin(u * PI_F) * 6f; val cx = cage?.x ?: tx; val cy = cage?.y ?: ty; val ct = cage?.t ?: tt; f.pos.set(mix(cx, tx, u), mix(cy, ty, u) + hop - rest * 1.4f * (if (s.state == WingSim.State.FLY) 0f else 1f), -mix(ct, tt, u)); val vx = if (s.dueling) s.vx else (f.pos.x - x0) / max(dt, 1e-3f); val vy = (f.pos.y - y0) / max(dt, 1e-3f)
        val spin = if (cage != null && s.friend < 2.6f) step01(0.6f, 2.2f, s.friend) * TAU_F else 0f; val fy = s.yaw() - (if (s.dueling) 0f else vx * 0.02f); while (fy - f.yaw > PI_F) f.wrap(TAU_F); while (fy - f.yaw < -PI_F) f.wrap(-TAU_F); f.yaw = approach(f.yaw, fy, 5f, dt); f.pitch = approach(f.pitch, (vy * 0.05f).coerceIn(-0.6f, 0.6f), 4f, dt); f.roll = (-vx * 0.04f).coerceIn(-0.7f, 0.7f) + spin; f.beat = if (rest > 0.5f) 0.75f else 0.55f + 0.45f * step01(-0.3f, 0.6f, sin(clock * 0.8f)); f.fold = 0f; f.land = 0f; f.lookX = -side * 0.7f * step01(0.2f, 0.9f, sin(clock * 0.45f)); f.joy = 0.6f; f.fire = 0f; f.step(dt)
    }
    private var palSide = 1f; private var side = 1f
    /** Un compagnon déjà libéré accompagne les vols suivants. */
    @Volatile var withPal = false
}
