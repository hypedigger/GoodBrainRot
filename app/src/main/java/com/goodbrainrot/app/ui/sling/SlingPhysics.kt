package com.goodbrainrot.app.ui.sling

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// Le lance-pastèque — moteur de corps rigides, écrit pour ce jeu (boîtes et boules, sol plat).
//
//  - contacts : axes séparateurs + découpe de faces pour les boîtes, point le plus proche pour les boules, avec une
//    marge spéculative (un fruit très rapide ne traverse jamais un cube) ;
//  - solveur : impulsions répétées sur [SUBSTEPS] petits pas, contacts légèrement élastiques puis relâchés (la méthode
//    « soft step »), impulsions gardées d'un pas à l'autre : les piles tiennent sans trembler ;
//  - sommeil par îlots : un tas immobile ne coûte plus rien et ne dérive pas d'un millimètre ;
//  - déterministe : pas fixe [DT], ordre fixe, aucune fonction trigonométrique, aucun hasard. Deux parties identiques
//    donnent le même écroulement au bit près, sur tous les téléphones : [SlingSim] s'en sert pour savoir à l'avance si
//    un tir sera beau (ralenti).
//
// Aucune allocation pendant [step]. Kotlin pur : vérifié par SlingPhysicsTest.
// ===========================================================================
internal class Phys(val maxB: Int = 128) {
    companion object {
        const val DT = 1f / 60f
        const val SUBSTEPS = 4
        private const val H = DT / SUBSTEPS
        const val BOX = 0
        const val BALL = 1
        private const val SLOP = 0.0015f
        private const val MARGIN = 0.03f
        private const val PUSH_MAX = 4f            // vitesse maximale à laquelle deux corps enfoncés se séparent
        private const val BOUNCE_MIN = 1.1f        // en dessous, un choc ne rebondit pas (sinon une pile frémit)
        private const val SLEEP_V2 = 0.0065f
        private const val SLEEP_W2 = 0.011f
        private const val SLEEP_TIME = 0.4f
        private const val SPEED_MAX = 60f
        private const val SPIN_MAX = 26f
    }

    // ------------------------------------------------------------------ corps (la case [maxB] est le sol)
    val ground = maxB
    var n = 0; private set
    private val cap = maxB + 1
    val alive = BooleanArray(cap)
    /** Ne touche plus rien (la banane qui contourne la tour). */
    val ghost = BooleanArray(cap)
    /** Les cases d'avant [base] ne resservent pas : un cube garde son numéro toute la partie. */
    var base = 0
    val awake = BooleanArray(cap)
    /**
     * Supports mobiles ([invM] nulle, vitesse imposée par [move]) : numéro du support qui emporte ce corps, -1 pour les autres.
     * Un support en marche porte son propre numéro. Ce qui dort dessus avance avec lui d'un bloc : la tour ne peut pas glisser.
     */
    val carrier = IntArray(cap) { -1 }
    val kind = IntArray(cap)
    val px = FloatArray(cap); val py = FloatArray(cap); val pz = FloatArray(cap)
    val qx = FloatArray(cap); val qy = FloatArray(cap); val qz = FloatArray(cap); val qw = FloatArray(cap)
    val vx = FloatArray(cap); val vy = FloatArray(cap); val vz = FloatArray(cap)
    val wx = FloatArray(cap); val wy = FloatArray(cap); val wz = FloatArray(cap)
    /** Demi-côtés d'une boîte ; pour une boule, son rayon dans [hx]. */
    val hx = FloatArray(cap); val hy = FloatArray(cap); val hz = FloatArray(cap)
    val invM = FloatArray(cap)
    private val iix = FloatArray(cap); private val iiy = FloatArray(cap); private val iiz = FloatArray(cap)
    val friction = FloatArray(cap); val bounce = FloatArray(cap)
    /** Souplesse du contact (Hz) : 30 = dur ; plus bas = la gelée s'écrase puis revient. */
    val hertz = FloatArray(cap)
    val gravity = FloatArray(cap); val linDamp = FloatArray(cap); val angDamp = FloatArray(cap)
    /** Rotation (matrice, par lignes) et inverse de l'inertie dans le monde (symétrique : xx xy xz yy yz zz). */
    val rot = FloatArray(cap * 9)
    private val iw = FloatArray(cap * 6)
    private val sleepT = FloatArray(cap)
    private val island = IntArray(cap)
    // déplacement depuis le début du pas (translation, petite rotation)
    private val dx = FloatArray(cap); private val dy = FloatArray(cap); private val dz = FloatArray(cap)
    private val ax = FloatArray(cap); private val ay = FloatArray(cap); private val az = FloatArray(cap)
    /** Plus forte impulsion reçue pendant le dernier pas, et le corps qui l'a donnée (-1 : aucun ; [ground] : le sol). */
    val hitJ = FloatArray(cap); val hitBy = IntArray(cap)
    /** Point du plus fort choc du dernier pas, dans le monde. */
    val hitX = FloatArray(cap); val hitY = FloatArray(cap); val hitZ = FloatArray(cap)
    /** Nombre de contacts serrés pendant le dernier pas. */
    val touch = IntArray(cap)

    var gx = 0f; var gy = -13f; var gz = 0f
    /** Le sol s'arrête à cette distance de l'origine (île volante) ; infini ailleurs. */
    var groundR2 = Float.MAX_VALUE
    var groundFriction = 0.8f; var groundBounce = 0.12f

    // ------------------------------------------------------------------ contacts : deux jeux (pas courant, pas précédent)
    private class Contacts(val max: Int) {
        var n = 0
        val a = IntArray(max); val b = IntArray(max); val cnt = IntArray(max)
        val nx = FloatArray(max); val ny = FloatArray(max); val nz = FloatArray(max)
        // par point (4 au plus par couple)
        val rax = FloatArray(max * 4); val ray = FloatArray(max * 4); val raz = FloatArray(max * 4)
        val rbx = FloatArray(max * 4); val rby = FloatArray(max * 4); val rbz = FloatArray(max * 4)
        val sep = FloatArray(max * 4)
        val jn = FloatArray(max * 4); val j1 = FloatArray(max * 4); val j2 = FloatArray(max * 4)
        fun copyFrom(o: Contacts) {
            n = o.n
            o.a.copyInto(a, 0, 0, n); o.b.copyInto(b, 0, 0, n); o.cnt.copyInto(cnt, 0, 0, n)
            o.nx.copyInto(nx, 0, 0, n); o.ny.copyInto(ny, 0, 0, n); o.nz.copyInto(nz, 0, 0, n)
            val k = n * 4
            o.rax.copyInto(rax, 0, 0, k); o.ray.copyInto(ray, 0, 0, k); o.raz.copyInto(raz, 0, 0, k)
            o.rbx.copyInto(rbx, 0, 0, k); o.rby.copyInto(rby, 0, 0, k); o.rbz.copyInto(rbz, 0, 0, k)
            o.sep.copyInto(sep, 0, 0, k); o.jn.copyInto(jn, 0, 0, k); o.j1.copyInto(j1, 0, 0, k); o.j2.copyInto(j2, 0, 0, k)
        }
    }
    private val maxC = maxB * 10
    private var cur = Contacts(maxC); private var old = Contacts(maxC)
    // préparés à chaque pas pour le solveur (couples dont un corps au moins est éveillé)
    private val act = IntArray(maxC); private var actN = 0
    private val t1x = FloatArray(maxC); private val t1y = FloatArray(maxC); private val t1z = FloatArray(maxC)
    private val t2x = FloatArray(maxC); private val t2y = FloatArray(maxC); private val t2z = FloatArray(maxC)
    private val mu = FloatArray(maxC); private val rest = FloatArray(maxC)
    private val biasR = FloatArray(maxC); private val massS = FloatArray(maxC); private val impS = FloatArray(maxC)
    private val mn = FloatArray(maxC * 4); private val m1 = FloatArray(maxC * 4); private val m2 = FloatArray(maxC * 4)
    private val vn0 = FloatArray(maxC * 4); private val total = FloatArray(maxC * 4); private val peak = FloatArray(maxC * 4)

    /** Nombre de points de contact actifs au dernier pas (mesures). */
    var points = 0; private set
    var awakeCount = 0; private set

    init { rot[ground * 9] = 1f; rot[ground * 9 + 4] = 1f; rot[ground * 9 + 8] = 1f; qw[ground] = 1f; hertz[ground] = 30f }

    fun clear() { n = 0; base = 0; cur.n = 0; old.n = 0; actN = 0; alive.fill(false); awake.fill(false); carrier.fill(-1) }

    fun copyFrom(o: Phys) {
        n = o.n
        val c = n
        o.alive.copyInto(alive, 0, 0, c); if (c < maxB) alive.fill(false, c, maxB)
        base = o.base
        o.awake.copyInto(awake, 0, 0, c); o.ghost.copyInto(ghost, 0, 0, c); o.kind.copyInto(kind, 0, 0, c); o.carrier.copyInto(carrier, 0, 0, c)
        fun f(s: FloatArray, d: FloatArray) { s.copyInto(d, 0, 0, c) }
        f(o.px, px); f(o.py, py); f(o.pz, pz); f(o.qx, qx); f(o.qy, qy); f(o.qz, qz); f(o.qw, qw)
        f(o.vx, vx); f(o.vy, vy); f(o.vz, vz); f(o.wx, wx); f(o.wy, wy); f(o.wz, wz)
        f(o.hx, hx); f(o.hy, hy); f(o.hz, hz); f(o.invM, invM); f(o.iix, iix); f(o.iiy, iiy); f(o.iiz, iiz)
        f(o.friction, friction); f(o.bounce, bounce); f(o.hertz, hertz); f(o.gravity, gravity); f(o.linDamp, linDamp); f(o.angDamp, angDamp)
        f(o.sleepT, sleepT); f(o.hitJ, hitJ); f(o.hitX, hitX); f(o.hitY, hitY); f(o.hitZ, hitZ)
        o.island.copyInto(island, 0, 0, c); o.hitBy.copyInto(hitBy, 0, 0, c); o.touch.copyInto(touch, 0, 0, c)
        o.rot.copyInto(rot, 0, 0, c * 9); o.iw.copyInto(iw, 0, 0, c * 6)
        gx = o.gx; gy = o.gy; gz = o.gz; groundR2 = o.groundR2; groundFriction = o.groundFriction; groundBounce = o.groundBounce
        cur.copyFrom(o.cur)
    }

    // ------------------------------------------------------------------ création
    private fun add(k: Int, x: Float, y: Float, z: Float, mass: Float): Int {
        // une case libérée (glaçon fondu, fruit rangé) resservira ; sinon à la suite
        var i = base
        while (i < n && alive[i]) i++
        if (i >= maxB) return -1
        if (i == n) n++ else forget(i)
        alive[i] = true; awake[i] = mass > 0f; kind[i] = k; ghost[i] = false; carrier[i] = -1
        px[i] = x; py[i] = y; pz[i] = z; qx[i] = 0f; qy[i] = 0f; qz[i] = 0f; qw[i] = 1f
        vx[i] = 0f; vy[i] = 0f; vz[i] = 0f; wx[i] = 0f; wy[i] = 0f; wz[i] = 0f
        invM[i] = if (mass > 0f) 1f / mass else 0f
        friction[i] = 0.6f; bounce[i] = 0.05f; hertz[i] = 30f; gravity[i] = 1f; linDamp[i] = 0.02f; angDamp[i] = 0.08f
        sleepT[i] = 0f; island[i] = i; hitJ[i] = 0f; hitBy[i] = -1; touch[i] = 0
        return i
    }

    fun box(x: Float, y: Float, z: Float, ex: Float, ey: Float, ez: Float, density: Float): Int {
        val m = 8f * ex * ey * ez * density
        val i = add(BOX, x, y, z, m); if (i < 0) return i
        hx[i] = ex; hy[i] = ey; hz[i] = ez
        if (m > 0f) {
            iix[i] = 3f / (m * (ey * ey + ez * ez)); iiy[i] = 3f / (m * (ex * ex + ez * ez)); iiz[i] = 3f / (m * (ex * ex + ey * ey))
        } else { iix[i] = 0f; iiy[i] = 0f; iiz[i] = 0f }
        frame(i)
        return i
    }

    fun ball(x: Float, y: Float, z: Float, r: Float, density: Float): Int {
        val m = 4.18879f * r * r * r * density
        val i = add(BALL, x, y, z, m); if (i < 0) return i
        hx[i] = r; hy[i] = r; hz[i] = r
        val k = if (m > 0f) 2.5f / (m * r * r) else 0f
        iix[i] = k; iiy[i] = k; iiz[i] = k
        frame(i)
        return i
    }

    /** Oriente un corps (quaternion, normalisé ici). */
    fun orient(i: Int, x: Float, y: Float, z: Float, w: Float) {
        val l = 1f / sqrt(x * x + y * y + z * z + w * w)
        qx[i] = x * l; qy[i] = y * l; qz[i] = z * l; qw[i] = w * l
        frame(i)
    }

    /** Retire un corps ; ce qui le touchait se réveille (un cube posé dessus doit tomber). */
    fun remove(i: Int) {
        if (i !in 0 until n || !alive[i]) return
        for (c in 0 until cur.n) if (cur.cnt[c] > 0) { if (cur.a[c] == i) wake(cur.b[c]) else if (cur.b[c] == i) wake(cur.a[c]) }
        wake(i)
        alive[i] = false; awake[i] = false
        forget(i)
        while (n > base && !alive[n - 1]) n--
    }

    private fun forget(i: Int) { for (c in 0 until cur.n) if (cur.a[c] == i || cur.b[c] == i) cur.cnt[c] = 0 }

    fun massScale(i: Int, k: Float) { invM[i] /= k; iix[i] /= k; iiy[i] /= k; iiz[i] /= k; frame(i) }

    /** Réveille un corps et tout l'îlot endormi avec lui. */
    fun wake(i: Int) {
        if (i !in 0 until n || !alive[i] || invM[i] == 0f) return
        sleepT[i] = 0f
        if (awake[i]) return
        val g = island[i]
        for (j in 0 until n) if (alive[j] && !awake[j] && invM[j] > 0f && island[j] == g) { awake[j] = true; sleepT[j] = 0f; carrier[j] = -1 }
    }

    /**
     * Endort tout ce qui est posé (la tour attend le tir sans bouger d'un cheveu), en gardant les contacts et les îlots :
     * le premier choc réveille d'un coup tout ce qui se touche.
     */
    fun sleepAll() {
        collide()
        islands(force = true)
    }

    // ------------------------------------------------------------------ supports mobiles
    private val hold = IntArray(cap)
    /** Impose la vitesse du support [b] pour le prochain pas, et retrouve ce qui dort dessus (et sur lui seul). */
    fun move(b: Int, x: Float, y: Float, z: Float) {
        for (i in 0 until n) { hold[i] = 0; if (carrier[i] == b) carrier[i] = -1 }
        val go = x != 0f || y != 0f || z != 0f
        vx[b] = x; vy[b] = y; vz[b] = z
        if (!go) { for (i in 0 until n) if (alive[i] && !awake[i] && carrier[i] < 0) { vx[i] = 0f; vy[i] = 0f; vz[i] = 0f }; return }
        rests(b)
        for (i in 0 until n) if (alive[i] && !awake[i] && invM[i] > 0f && hold[island[i]] == 1) carrier[i] = b
        carrier[b] = b
    }

    /** Regarde ce qui est posé sur [b] ; [stuck] dit ensuite si un corps endormi l'est à la fois là et ailleurs (sol, poteau) : [b] ne doit pas partir. */
    fun survey(b: Int) { for (i in 0 until n) hold[i] = 0; rests(b) }
    fun stuck(i: Int): Boolean = !awake[i] && (hold[island[i]] and 2) != 0

    /** Par îlot endormi : 1 = posé sur [b], 2 = tenu par autre chose d'immobile. */
    private fun rests(b: Int) {
        for (c in 0 until cur.n) if (cur.cnt[c] > 0) {
            val a = cur.a[c]; val d = cur.b[c]
            val fa = a == ground || invM[a] == 0f; if (fa == (invM[d] == 0f)) continue
            val s = if (fa) a else d; val m = if (fa) d else a
            if (awake[m]) continue
            val up = if (fa) cur.ny[c] else -cur.ny[c]
            hold[island[m]] = hold[island[m]] or (if (s == b && up > 0.5f) 1 else 2)
        }
    }

    fun push(i: Int, jx: Float, jy: Float, jz: Float) { wake(i); vx[i] += jx * invM[i]; vy[i] += jy * invM[i]; vz[i] += jz * invM[i] }

    // ------------------------------------------------------------------ un pas
    fun step() {
        collide()
        prepare()
        for (s in 0 until SUBSTEPS) {
            for (i in 0 until n) if (awake[i] && invM[i] > 0f) {
                val g = gravity[i]
                val ld = 1f / (1f + H * linDamp[i]); val ad = 1f / (1f + H * angDamp[i])
                vx[i] = (vx[i] + gx * g * H) * ld; vy[i] = (vy[i] + gy * g * H) * ld; vz[i] = (vz[i] + gz * g * H) * ld
                wx[i] *= ad; wy[i] *= ad; wz[i] *= ad
            }
            warm()
            solve(true)
            for (i in 0 until n) if (awake[i] && invM[i] > 0f) {
                dx[i] += vx[i] * H; dy[i] += vy[i] * H; dz[i] += vz[i] * H
                ax[i] += wx[i] * H; ay[i] += wy[i] * H; az[i] += wz[i] * H
                // q += (h/2) w q
                val ox = wx[i] * H * 0.5f; val oy = wy[i] * H * 0.5f; val oz = wz[i] * H * 0.5f
                val x = qx[i]; val y = qy[i]; val z = qz[i]; val w = qw[i]
                val nx = x + ox * w + oy * z - oz * y
                val ny = y + oy * w + oz * x - ox * z
                val nz = z + oz * w + ox * y - oy * x
                val nw = w - ox * x - oy * y - oz * z
                val l = 1f / sqrt(nx * nx + ny * ny + nz * nz + nw * nw)
                qx[i] = nx * l; qy[i] = ny * l; qz[i] = nz * l; qw[i] = nw * l
            } else if (carrier[i] == i) { dx[i] += vx[i] * H; dy[i] += vy[i] * H; dz[i] += vz[i] * H }
            solve(false)
        }
        restitution()
        finish()
        islands(force = false)
    }

    private fun frame(i: Int) {
        val x = qx[i]; val y = qy[i]; val z = qz[i]; val w = qw[i]
        val o = i * 9
        val r00 = 1f - 2f * (y * y + z * z); val r01 = 2f * (x * y - w * z); val r02 = 2f * (x * z + w * y)
        val r10 = 2f * (x * y + w * z); val r11 = 1f - 2f * (x * x + z * z); val r12 = 2f * (y * z - w * x)
        val r20 = 2f * (x * z - w * y); val r21 = 2f * (y * z + w * x); val r22 = 1f - 2f * (x * x + y * y)
        rot[o] = r00; rot[o + 1] = r01; rot[o + 2] = r02
        rot[o + 3] = r10; rot[o + 4] = r11; rot[o + 5] = r12
        rot[o + 6] = r20; rot[o + 7] = r21; rot[o + 8] = r22
        val a = iix[i]; val b = iiy[i]; val c = iiz[i]
        val k = i * 6
        iw[k] = r00 * r00 * a + r01 * r01 * b + r02 * r02 * c
        iw[k + 1] = r00 * r10 * a + r01 * r11 * b + r02 * r12 * c
        iw[k + 2] = r00 * r20 * a + r01 * r21 * b + r02 * r22 * c
        iw[k + 3] = r10 * r10 * a + r11 * r11 * b + r12 * r12 * c
        iw[k + 4] = r10 * r20 * a + r11 * r21 * b + r12 * r22 * c
        iw[k + 5] = r20 * r20 * a + r21 * r21 * b + r22 * r22 * c
    }

    private fun finish() {
        awakeCount = 0
        for (i in 0 until n) if (awake[i] && invM[i] > 0f) {
            awakeCount++
            px[i] += dx[i]; py[i] += dy[i]; pz[i] += dz[i]
            var s = vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]
            if (s > SPEED_MAX * SPEED_MAX) { val k = SPEED_MAX / sqrt(s); vx[i] *= k; vy[i] *= k; vz[i] *= k }
            s = wx[i] * wx[i] + wy[i] * wy[i] + wz[i] * wz[i]
            if (s > SPIN_MAX * SPIN_MAX) { val k = SPIN_MAX / sqrt(s); wx[i] *= k; wy[i] *= k; wz[i] *= k }
            frame(i)
        } else if (carrier[i] >= 0) {
            val b = carrier[i]
            px[i] += dx[b]; py[i] += dy[b]; pz[i] += dz[b]; vx[i] = vx[b]; vy[i] = vy[b]; vz[i] = vz[b]
        }
    }

    // ------------------------------------------------------------------ détection des contacts
    private val bx = FloatArray(cap); private val by = FloatArray(cap); private val bz = FloatArray(cap)   // demi-côtés englobants

    private fun collide() {
        val t = old; old = cur; cur = t
        cur.n = 0
        for (i in 0 until n) if (alive[i]) {
            if (kind[i] == BALL) { bx[i] = hx[i]; by[i] = hx[i]; bz[i] = hx[i] } else {
                val o = i * 9
                bx[i] = abs(rot[o]) * hx[i] + abs(rot[o + 1]) * hy[i] + abs(rot[o + 2]) * hz[i]
                by[i] = abs(rot[o + 3]) * hx[i] + abs(rot[o + 4]) * hy[i] + abs(rot[o + 5]) * hz[i]
                bz[i] = abs(rot[o + 6]) * hx[i] + abs(rot[o + 7]) * hy[i] + abs(rot[o + 8]) * hz[i]
            }
        }
        var p = 0           // les deux listes sont rangées dans le même ordre : on avance dans l'ancienne en même temps
        for (i in 0 until n) if (alive[i]) for (j in i + 1 until n) if (alive[j]) {
            if ((invM[i] == 0f && invM[j] == 0f) || ghost[i] || ghost[j]) continue
            while (p < old.n && (old.a[p] < i || (old.a[p] == i && old.b[p] < j))) p++
            val prev = if (p < old.n && old.a[p] == i && old.b[p] == j) p else -1
            if (!awake[i] && !awake[j] && carrier[i] == carrier[j]) { if (prev >= 0 && old.cnt[prev] > 0) keep(prev); continue }
            var mg = MARGIN
            if (kind[i] == BALL || kind[j] == BALL) {
                // boule rapide : on regarde aussi loin qu'elle ira pendant ce pas
                val ux = vx[i] - vx[j]; val uy = vy[i] - vy[j]; val uz = vz[i] - vz[j]
                mg += sqrt(ux * ux + uy * uy + uz * uz) * DT
            }
            if (abs(px[i] - px[j]) > bx[i] + bx[j] + mg || abs(py[i] - py[j]) > by[i] + by[j] + mg || abs(pz[i] - pz[j]) > bz[i] + bz[j] + mg) continue
            if (cur.n >= maxC - maxB) continue
            val c = cur.n
            val cnt = if (kind[i] == BOX) { if (kind[j] == BOX) boxBox(i, j, c, mg) else boxBall(i, j, c, mg, false) }
            else if (kind[j] == BOX) boxBall(j, i, c, mg, true) else ballBall(i, j, c, mg)
            if (cnt == 0) continue
            cur.a[c] = i; cur.b[c] = j; cur.cnt[c] = cnt; cur.n++
            if (prev >= 0) match(prev, c) else fresh(c)
            if (!awake[i]) wake(i)
            if (!awake[j]) wake(j)
        }
        // le sol, toujours en dernier : c'est lui qui a le dernier mot dans une pile
        for (j in 0 until n) if (alive[j] && invM[j] > 0f && !ghost[j]) {
            while (p < old.n && (old.a[p] < ground || old.b[p] < j)) p++
            val prev = if (p < old.n && old.a[p] == ground && old.b[p] == j) p else -1
            if (!awake[j]) { if (prev >= 0 && old.cnt[prev] > 0) keep(prev); continue }
            val mg = MARGIN + abs(vy[j]) * DT
            if (py[j] - by[j] > mg || cur.n >= maxC) continue
            val c = cur.n
            val cnt = if (kind[j] == BOX) groundBox(j, c, mg) else groundBall(j, c, mg)
            if (cnt == 0) continue
            cur.a[c] = ground; cur.b[c] = j; cur.cnt[c] = cnt; cur.n++
            if (prev >= 0) match(prev, c) else fresh(c)
        }
    }

    private fun fresh(c: Int) { for (k in c * 4 until c * 4 + 4) { cur.jn[k] = 0f; cur.j1[k] = 0f; cur.j2[k] = 0f } }

    /** Deux corps endormis : leur contact est recopié tel quel. */
    private fun keep(s: Int) {
        val c = cur.n++
        cur.a[c] = old.a[s]; cur.b[c] = old.b[s]; cur.cnt[c] = old.cnt[s]
        cur.nx[c] = old.nx[s]; cur.ny[c] = old.ny[s]; cur.nz[c] = old.nz[s]
        for (k in 0 until 4) {
            val d = c * 4 + k; val e = s * 4 + k
            cur.rax[d] = old.rax[e]; cur.ray[d] = old.ray[e]; cur.raz[d] = old.raz[e]
            cur.rbx[d] = old.rbx[e]; cur.rby[d] = old.rby[e]; cur.rbz[d] = old.rbz[e]
            cur.sep[d] = old.sep[e]; cur.jn[d] = old.jn[e]; cur.j1[d] = old.j1[e]; cur.j2[d] = old.j2[e]
        }
    }

    /** Reprend les impulsions des points restés au même endroit (à [tol] près) : la pile repart déjà en équilibre. */
    private fun match(s: Int, c: Int) {
        val same = cur.nx[c] * old.nx[s] + cur.ny[c] * old.ny[s] + cur.nz[c] * old.nz[s] > 0.9f
        val m = old.cnt[s]
        var used = 0
        for (k in c * 4 until c * 4 + cur.cnt[c]) {
            cur.jn[k] = 0f; cur.j1[k] = 0f; cur.j2[k] = 0f
            if (!same) continue
            var best = -1; var bd = 0.02f
            for (q in 0 until m) if (used and (1 shl q) == 0) {
                val e = s * 4 + q
                val ux = cur.rbx[k] - old.rbx[e]; val uy = cur.rby[k] - old.rby[e]; val uz = cur.rbz[k] - old.rbz[e]
                val d = ux * ux + uy * uy + uz * uz
                if (d < bd) { bd = d; best = q }
            }
            if (best >= 0) { val e = s * 4 + best; used = used or (1 shl best); cur.jn[k] = old.jn[e]; cur.j1[k] = old.j1[e]; cur.j2[k] = old.j2[e] }
        }
    }

    private fun normal(c: Int, x: Float, y: Float, z: Float) { cur.nx[c] = x; cur.ny[c] = y; cur.nz[c] = z }
    private fun point(c: Int, k: Int, a: Int, b: Int, x: Float, y: Float, z: Float, s: Float) {
        val i = c * 4 + k
        cur.rax[i] = x - px[a]; cur.ray[i] = y - py[a]; cur.raz[i] = z - pz[a]
        cur.rbx[i] = x - px[b]; cur.rby[i] = y - py[b]; cur.rbz[i] = z - pz[b]
        cur.sep[i] = s
    }

    private fun groundBall(j: Int, c: Int, mg: Float): Int {
        val s = py[j] - hx[j]
        if (s > mg || s < -1.5f || px[j] * px[j] + pz[j] * pz[j] > groundR2) return 0
        normal(c, 0f, 1f, 0f)
        point(c, 0, ground, j, px[j], s * 0.5f, pz[j], s)
        return 1
    }

    private val cx8 = FloatArray(8); private val cy8 = FloatArray(8); private val cz8 = FloatArray(8)

    private fun groundBox(j: Int, c: Int, mg: Float): Int {
        val o = j * 9
        val ax0 = rot[o] * hx[j]; val ay0 = rot[o + 3] * hx[j]; val az0 = rot[o + 6] * hx[j]
        val bx0 = rot[o + 1] * hy[j]; val by0 = rot[o + 4] * hy[j]; val bz0 = rot[o + 7] * hy[j]
        val cx0 = rot[o + 2] * hz[j]; val cy0 = rot[o + 5] * hz[j]; val cz0 = rot[o + 8] * hz[j]
        for (k in 0 until 8) {
            val u = if (k and 1 == 0) -1f else 1f; val v = if (k and 2 == 0) -1f else 1f; val w = if (k and 4 == 0) -1f else 1f
            cx8[k] = px[j] + u * ax0 + v * bx0 + w * cx0
            cy8[k] = py[j] + u * ay0 + v * by0 + w * cy0
            cz8[k] = pz[j] + u * az0 + v * bz0 + w * cz0
        }
        normal(c, 0f, 1f, 0f)
        var used = 0; var m = 0
        // les quatre coins les plus bas (assez bas pour toucher)
        while (m < 4) {
            var best = -1; var by1 = mg
            for (k in 0 until 8) if (used and (1 shl k) == 0 && cy8[k] < by1 && cy8[k] > -1.5f) { by1 = cy8[k]; best = k }
            if (best < 0) break
            used = used or (1 shl best)
            if (cx8[best] * cx8[best] + cz8[best] * cz8[best] > groundR2) continue
            point(c, m, ground, j, cx8[best], cy8[best] * 0.5f, cz8[best], cy8[best])
            m++
        }
        return m
    }

    private fun ballBall(i: Int, j: Int, c: Int, mg: Float): Int {
        val ux = px[j] - px[i]; val uy = py[j] - py[i]; val uz = pz[j] - pz[i]
        val d = sqrt(ux * ux + uy * uy + uz * uz)
        val s = d - hx[i] - hx[j]
        if (s > mg) return 0
        val k = if (d > 1e-5f) 1f / d else 0f
        val nx = ux * k; val ny = if (d > 1e-5f) uy * k else 1f; val nz = uz * k
        normal(c, nx, ny, nz)
        val r = hx[i] + s * 0.5f
        point(c, 0, i, j, px[i] + nx * r, py[i] + ny * r, pz[i] + nz * r, s)
        return 1
    }

    /** Boîte [i] contre boule [j] ; [flip] : la boule est le premier corps du couple. */
    private fun boxBall(i: Int, j: Int, c: Int, mg: Float, flip: Boolean): Int {
        val o = i * 9
        val ux = px[j] - px[i]; val uy = py[j] - py[i]; val uz = pz[j] - pz[i]
        val lx = rot[o] * ux + rot[o + 3] * uy + rot[o + 6] * uz
        val ly = rot[o + 1] * ux + rot[o + 4] * uy + rot[o + 7] * uz
        val lz = rot[o + 2] * ux + rot[o + 5] * uy + rot[o + 8] * uz
        val qx0 = lx.coerceIn(-hx[i], hx[i]); val qy0 = ly.coerceIn(-hy[i], hy[i]); val qz0 = lz.coerceIn(-hz[i], hz[i])
        val ex = lx - qx0; val ey = ly - qy0; val ez = lz - qz0
        val d2 = ex * ex + ey * ey + ez * ez
        var nx: Float; var ny: Float; var nz: Float; val s: Float
        var sx = qx0; var sy = qy0; var sz = qz0
        if (d2 > 1e-8f) {
            val d = sqrt(d2)
            s = d - hx[j]
            if (s > mg) return 0
            nx = ex / d; ny = ey / d; nz = ez / d
        } else {
            // centre de la boule dans la boîte : elle ressort par la face la plus proche
            val fx = hx[i] - abs(lx); val fy = hy[i] - abs(ly); val fz = hz[i] - abs(lz)
            nx = 0f; ny = 0f; nz = 0f
            if (fx <= fy && fx <= fz) { nx = if (lx < 0f) -1f else 1f; sx = nx * hx[i]; s = -fx - hx[j] }
            else if (fy <= fz) { ny = if (ly < 0f) -1f else 1f; sy = ny * hy[i]; s = -fy - hx[j] }
            else { nz = if (lz < 0f) -1f else 1f; sz = nz * hz[i]; s = -fz - hx[j] }
        }
        val wnx = rot[o] * nx + rot[o + 1] * ny + rot[o + 2] * nz
        val wny = rot[o + 3] * nx + rot[o + 4] * ny + rot[o + 5] * nz
        val wnz = rot[o + 6] * nx + rot[o + 7] * ny + rot[o + 8] * nz
        val wx0 = px[i] + rot[o] * sx + rot[o + 1] * sy + rot[o + 2] * sz + wnx * s * 0.5f
        val wy0 = py[i] + rot[o + 3] * sx + rot[o + 4] * sy + rot[o + 5] * sz + wny * s * 0.5f
        val wz0 = pz[i] + rot[o + 6] * sx + rot[o + 7] * sy + rot[o + 8] * sz + wnz * s * 0.5f
        if (flip) { normal(c, -wnx, -wny, -wnz); point(c, 0, j, i, wx0, wy0, wz0, s) }
        else { normal(c, wnx, wny, wnz); point(c, 0, i, j, wx0, wy0, wz0, s) }
        return 1
    }

    // ---- boîte contre boîte : axes séparateurs, puis découpe de la face adverse (ou arête contre arête)
    private val cc = FloatArray(9); private val ac = FloatArray(9)
    private val eA = FloatArray(3); private val eB = FloatArray(3); private val tA = FloatArray(3); private val tB = FloatArray(3)
    private val pu = FloatArray(16); private val pv = FloatArray(16); private val pw = FloatArray(16)
    private val pu2 = FloatArray(16); private val pv2 = FloatArray(16); private val pw2 = FloatArray(16)
    private val sel = IntArray(4)

    private fun boxBox(a: Int, b: Int, c: Int, mg: Float): Int {
        val oa = a * 9; val ob = b * 9
        val dx0 = px[b] - px[a]; val dy0 = py[b] - py[a]; val dz0 = pz[b] - pz[a]
        eA[0] = hx[a]; eA[1] = hy[a]; eA[2] = hz[a]; eB[0] = hx[b]; eB[1] = hy[b]; eB[2] = hz[b]
        var parallel = false
        for (i in 0 until 3) {
            tA[i] = rot[oa + i] * dx0 + rot[oa + 3 + i] * dy0 + rot[oa + 6 + i] * dz0
            tB[i] = rot[ob + i] * dx0 + rot[ob + 3 + i] * dy0 + rot[ob + 6 + i] * dz0
            for (j in 0 until 3) {
                val v = rot[oa + i] * rot[ob + j] + rot[oa + 3 + i] * rot[ob + 3 + j] + rot[oa + 6 + i] * rot[ob + 6 + j]
                cc[i * 3 + j] = v; val q = abs(v); ac[i * 3 + j] = q
                if (q > 0.9995f) parallel = true
            }
        }
        var fa = -Float.MAX_VALUE; var ia = 0
        for (i in 0 until 3) {
            val s = abs(tA[i]) - (eA[i] + ac[i * 3] * eB[0] + ac[i * 3 + 1] * eB[1] + ac[i * 3 + 2] * eB[2])
            if (s > mg) return 0
            if (s > fa) { fa = s; ia = i }
        }
        var fb = -Float.MAX_VALUE; var ib = 0
        for (j in 0 until 3) {
            val s = abs(tB[j]) - (eB[j] + ac[j] * eA[0] + ac[3 + j] * eA[1] + ac[6 + j] * eA[2])
            if (s > mg) return 0
            if (s > fb) { fb = s; ib = j }
        }
        val faceMax = max(fa, fb)
        if (!parallel) {
            var fe = -Float.MAX_VALUE; var ei = 0; var ej = 0
            for (i in 0 until 3) for (j in 0 until 3) {
                val i1 = (i + 1) % 3; val i2 = (i + 2) % 3; val j1 = (j + 1) % 3; val j2 = (j + 2) % 3
                // longueur du produit vectoriel des deux arêtes
                val l2 = 1f - cc[i * 3 + j] * cc[i * 3 + j]
                if (l2 < 1e-3f) continue
                val l = 1f / sqrt(l2)
                val ra = eA[i1] * ac[i2 * 3 + j] + eA[i2] * ac[i1 * 3 + j]
                val rb = eB[j1] * ac[i * 3 + j2] + eB[j2] * ac[i * 3 + j1]
                val s = (abs(tA[i2] * cc[i1 * 3 + j] - tA[i1] * cc[i2 * 3 + j]) - ra - rb) * l
                if (s > mg) return 0
                if (s > fe) { fe = s; ei = i; ej = j }
            }
            if (fe > -Float.MAX_VALUE && 0.95f * fe > faceMax + 0.012f) return edge(a, b, c, ei, ej, fe)
        }
        return if (0.95f * fb > fa + 0.012f) face(b, a, c, ib, -tB[ib], fb, true, mg) else face(a, b, c, ia, tA[ia], fa, false, mg)
    }

    private fun edge(a: Int, b: Int, c: Int, i: Int, j: Int, s: Float): Int {
        val oa = a * 9; val ob = b * 9
        val ux = rot[oa + i]; val uy = rot[oa + 3 + i]; val uz = rot[oa + 6 + i]
        val wx0 = rot[ob + j]; val wy0 = rot[ob + 3 + j]; val wz0 = rot[ob + 6 + j]
        var nx = uy * wz0 - uz * wy0; var ny = uz * wx0 - ux * wz0; var nz = ux * wy0 - uy * wx0
        val l = 1f / sqrt(nx * nx + ny * ny + nz * nz); nx *= l; ny *= l; nz *= l
        val ex = px[b] - px[a]; val ey = py[b] - py[a]; val ez = pz[b] - pz[a]
        if (nx * ex + ny * ey + nz * ez < 0f) { nx = -nx; ny = -ny; nz = -nz }
        // milieu de l'arête de chaque boîte la plus avancée vers l'autre
        var qax = px[a]; var qay = py[a]; var qaz = pz[a]; var qbx = px[b]; var qby = py[b]; var qbz = pz[b]
        for (k in 0 until 3) {
            if (k != i) {
                val rx = rot[oa + k]; val ry = rot[oa + 3 + k]; val rz = rot[oa + 6 + k]
                val e = if (rx * nx + ry * ny + rz * nz > 0f) eA[k] else -eA[k]
                qax += rx * e; qay += ry * e; qaz += rz * e
            }
            if (k != j) {
                val rx = rot[ob + k]; val ry = rot[ob + 3 + k]; val rz = rot[ob + 6 + k]
                val e = if (rx * nx + ry * ny + rz * nz > 0f) -eB[k] else eB[k]
                qbx += rx * e; qby += ry * e; qbz += rz * e
            }
        }
        // points les plus proches des deux droites
        val rx = qax - qbx; val ry = qay - qby; val rz = qaz - qbz
        val d = ux * wx0 + uy * wy0 + uz * wz0
        val e1 = ux * rx + uy * ry + uz * rz; val e2 = wx0 * rx + wy0 * ry + wz0 * rz
        val den = 1f - d * d
        val ta = ((d * e2 - e1) / den).coerceIn(-eA[i], eA[i]); val tb = ((e2 - d * e1) / den).coerceIn(-eB[j], eB[j])
        normal(c, nx, ny, nz)
        point(c, 0, a, b, (qax + ux * ta + qbx + wx0 * tb) * 0.5f, (qay + uy * ta + qby + wy0 * tb) * 0.5f, (qaz + uz * ta + qbz + wz0 * tb) * 0.5f, s)
        return 1
    }

    /**
     * Face [ax0] de la boîte [r] (référence) contre la boîte [o] ; [side] : de quel côté se trouve l'autre ; [flip] : la
     * référence est le second corps du couple. Travaille dans le repère de la face : (u, v) dans son plan, w vers dehors.
     */
    private fun face(r: Int, o: Int, c: Int, ax0: Int, side: Float, faceSep: Float, flip: Boolean, mg: Float): Int {
        val or = r * 9; val oo = o * 9
        val er = if (flip) eB else eA; val ei = if (flip) eA else eB
        val sg = if (side < 0f) -1f else 1f
        val nx = rot[or + ax0] * sg; val ny = rot[or + 3 + ax0] * sg; val nz = rot[or + 6 + ax0] * sg
        val iu = (ax0 + 1) % 3; val iv = (ax0 + 2) % 3
        val ux = rot[or + iu]; val uy = rot[or + 3 + iu]; val uz = rot[or + 6 + iu]
        val vx0 = rot[or + iv]; val vy0 = rot[or + 3 + iv]; val vz0 = rot[or + 6 + iv]
        // face de l'autre boîte qui regarde le plus vers la référence
        var bi = 0; var bd = Float.MAX_VALUE; var bs = 1f
        for (k in 0 until 3) {
            val d = rot[oo + k] * nx + rot[oo + 3 + k] * ny + rot[oo + 6 + k] * nz
            if (-abs(d) < bd - 1e-4f) { bd = -abs(d); bi = k; bs = if (d > 0f) -1f else 1f }
        }
        val k1 = (bi + 1) % 3; val k2 = (bi + 2) % 3
        val fx = px[o] - px[r] + rot[oo + bi] * bs * ei[bi]; val fy = py[o] - py[r] + rot[oo + 3 + bi] * bs * ei[bi]; val fz = pz[o] - pz[r] + rot[oo + 6 + bi] * bs * ei[bi]
        val g1x = rot[oo + k1] * ei[k1]; val g1y = rot[oo + 3 + k1] * ei[k1]; val g1z = rot[oo + 6 + k1] * ei[k1]
        val g2x = rot[oo + k2] * ei[k2]; val g2y = rot[oo + 3 + k2] * ei[k2]; val g2z = rot[oo + 6 + k2] * ei[k2]
        for (k in 0 until 4) {
            val s1 = if (k == 0 || k == 3) -1f else 1f; val s2 = if (k < 2) -1f else 1f
            val x = fx + g1x * s1 + g2x * s2; val y = fy + g1y * s1 + g2y * s2; val z = fz + g1z * s1 + g2z * s2
            pu[k] = x * ux + y * uy + z * uz; pv[k] = x * vx0 + y * vy0 + z * vz0; pw[k] = x * nx + y * ny + z * nz - er[ax0]
        }
        var m = 4
        m = clip(m, er[iu], true, 1f); if (m == 0) return 0
        m = clip(m, er[iu], true, -1f); if (m == 0) return 0
        m = clip(m, er[iv], false, 1f); if (m == 0) return 0
        m = clip(m, er[iv], false, -1f); if (m == 0) return 0
        var q = 0
        for (k in 0 until m) if (pw[k] <= mg) { pu[q] = pu[k]; pv[q] = pv[k]; pw[q] = pw[k]; q++ }
        if (q == 0) return 0
        val cnt = pick(q)
        normal(c, if (flip) -nx else nx, if (flip) -ny else ny, if (flip) -nz else nz)
        for (k in 0 until cnt) {
            val i = sel[k]
            val w = er[ax0] + pw[i] * 0.5f
            val x = px[r] + ux * pu[i] + vx0 * pv[i] + nx * w; val y = py[r] + uy * pu[i] + vy0 * pv[i] + ny * w; val z = pz[r] + uz * pu[i] + vz0 * pv[i] + nz * w
            if (flip) point(c, k, o, r, x, y, z, pw[i]) else point(c, k, r, o, x, y, z, pw[i])
        }
        return cnt
    }

    /** Découpe le polygone (pu, pv, pw) par sg·coordonnée <= [e]. */
    private fun clip(m: Int, e: Float, onU: Boolean, sg: Float): Int {
        var q = 0
        val s = if (onU) pu else pv
        for (k in 0 until m) {
            val l = if (k + 1 == m) 0 else k + 1
            val d0 = sg * s[k] - e; val d1 = sg * s[l] - e
            if (d0 <= 0f) { pu2[q] = pu[k]; pv2[q] = pv[k]; pw2[q] = pw[k]; q++ }
            if ((d0 < 0f && d1 > 0f) || (d0 > 0f && d1 < 0f)) {
                val t = d0 / (d0 - d1)
                pu2[q] = pu[k] + (pu[l] - pu[k]) * t; pv2[q] = pv[k] + (pv[l] - pv[k]) * t; pw2[q] = pw[k] + (pw[l] - pw[k]) * t; q++
            }
        }
        for (k in 0 until q) { pu[k] = pu2[k]; pv[k] = pv2[k]; pw[k] = pw2[k] }
        return q
    }

    /** Garde quatre points bien étalés : le plus profond, le plus loin de lui, puis les deux qui élargissent le plus. */
    private fun pick(m: Int): Int {
        if (m <= 4) { for (k in 0 until m) sel[k] = k; return m }
        var a = 0
        for (k in 1 until m) if (pw[k] < pw[a] - 1e-4f) a = k
        var b = -1; var bd = -1f
        for (k in 0 until m) { val u = pu[k] - pu[a]; val v = pv[k] - pv[a]; val d = u * u + v * v; if (d > bd + 1e-5f) { bd = d; b = k } }
        var c = -1; var hi = 1e-6f; var d = -1; var lo = -1e-6f
        for (k in 0 until m) if (k != a && k != b) {
            val s = (pu[b] - pu[a]) * (pv[k] - pv[a]) - (pv[b] - pv[a]) * (pu[k] - pu[a])
            if (s > hi) { hi = s; c = k } else if (s < lo) { lo = s; d = k }
        }
        var q = 0
        sel[q++] = a; sel[q++] = b
        if (c >= 0) sel[q++] = c
        if (d >= 0) sel[q++] = d
        return q
    }

    // ------------------------------------------------------------------ solveur
    private fun prepare() {
        actN = 0; points = 0
        for (i in 0 until n) {
            dx[i] = 0f; dy[i] = 0f; dz[i] = 0f; ax[i] = 0f; ay[i] = 0f; az[i] = 0f
            hitJ[i] = 0f; hitBy[i] = -1; touch[i] = 0
        }
        friction[ground] = groundFriction; bounce[ground] = groundBounce
        for (c in 0 until cur.n) {
            if (cur.cnt[c] == 0) continue
            val a = cur.a[c]; val b = cur.b[c]
            if (!((a != ground && awake[a]) || awake[b])) continue
            act[actN++] = c
            val nx = cur.nx[c]; val ny = cur.ny[c]; val nz = cur.nz[c]
            // repère tangent stable, choisi d'après la normale
            var ux: Float; var uy: Float; var uz: Float
            if (abs(nx) < 0.57735f) { ux = 0f; uy = nz; uz = -ny } else { ux = -nz; uy = 0f; uz = nx }
            if (abs(ny) > 0.8f) { ux = ny; uy = -nx; uz = 0f }
            val l = 1f / sqrt(ux * ux + uy * uy + uz * uz); ux *= l; uy *= l; uz *= l
            t1x[c] = ux; t1y[c] = uy; t1z[c] = uz
            t2x[c] = ny * uz - nz * uy; t2y[c] = nz * ux - nx * uz; t2z[c] = nx * uy - ny * ux
            mu[c] = sqrt(friction[a] * friction[b]); rest[c] = max(bounce[a], bounce[b])
            // contact élastique : dur (30 Hz, très amorti), ou souple s'il y a de la gelée ou un ballon
            val hz0 = min(min(hertz[a], hertz[b]), 0.125f / H)
            val soft = hz0 < 29f
            val zeta = if (soft) 0.9f else 10f
            val om = 6.2831855f * (if (a == ground && !soft) min(hz0 * 1.6f, 0.2f / H) else hz0)
            val a1 = 2f * zeta + H * om; val a2 = H * om * a1; val a3 = 1f / (1f + a2)
            biasR[c] = om / a1; massS[c] = a2 * a3; impS[c] = a3
            val ma = invM[a]; val mb = invM[b]; val ka = a * 6; val kb = b * 6
            for (k in c * 4 until c * 4 + cur.cnt[c]) {
                points++
                mn[k] = eff(ma, mb, ka, kb, k, nx, ny, nz)
                m1[k] = eff(ma, mb, ka, kb, k, ux, uy, uz)
                m2[k] = eff(ma, mb, ka, kb, k, t2x[c], t2y[c], t2z[c])
                vn0[k] = rel(a, b, k, nx, ny, nz)
                total[k] = 0f; peak[k] = 0f
            }
        }
    }

    private fun eff(ma: Float, mb: Float, ka: Int, kb: Int, k: Int, x: Float, y: Float, z: Float): Float {
        var cx = cur.ray[k] * z - cur.raz[k] * y; var cy = cur.raz[k] * x - cur.rax[k] * z; var cz = cur.rax[k] * y - cur.ray[k] * x
        var s = ma + mb +
            cx * (iw[ka] * cx + iw[ka + 1] * cy + iw[ka + 2] * cz) + cy * (iw[ka + 1] * cx + iw[ka + 3] * cy + iw[ka + 4] * cz) + cz * (iw[ka + 2] * cx + iw[ka + 4] * cy + iw[ka + 5] * cz)
        cx = cur.rby[k] * z - cur.rbz[k] * y; cy = cur.rbz[k] * x - cur.rbx[k] * z; cz = cur.rbx[k] * y - cur.rby[k] * x
        s += cx * (iw[kb] * cx + iw[kb + 1] * cy + iw[kb + 2] * cz) + cy * (iw[kb + 1] * cx + iw[kb + 3] * cy + iw[kb + 4] * cz) + cz * (iw[kb + 2] * cx + iw[kb + 4] * cy + iw[kb + 5] * cz)
        return if (s > 0f) 1f / s else 0f
    }

    /** Vitesse relative de b par rapport à a au point [k], le long de (x, y, z). */
    private fun rel(a: Int, b: Int, k: Int, x: Float, y: Float, z: Float): Float {
        val ux = vx[b] + wy[b] * cur.rbz[k] - wz[b] * cur.rby[k] - vx[a] - wy[a] * cur.raz[k] + wz[a] * cur.ray[k]
        val uy = vy[b] + wz[b] * cur.rbx[k] - wx[b] * cur.rbz[k] - vy[a] - wz[a] * cur.rax[k] + wx[a] * cur.raz[k]
        val uz = vz[b] + wx[b] * cur.rby[k] - wy[b] * cur.rbx[k] - vz[a] - wx[a] * cur.ray[k] + wy[a] * cur.rax[k]
        return ux * x + uy * y + uz * z
    }

    private fun apply(a: Int, b: Int, k: Int, jx: Float, jy: Float, jz: Float) {
        val ma = invM[a]
        if (ma > 0f) {
            vx[a] -= jx * ma; vy[a] -= jy * ma; vz[a] -= jz * ma
            val cx = cur.ray[k] * jz - cur.raz[k] * jy; val cy = cur.raz[k] * jx - cur.rax[k] * jz; val cz = cur.rax[k] * jy - cur.ray[k] * jx
            val o = a * 6
            wx[a] -= iw[o] * cx + iw[o + 1] * cy + iw[o + 2] * cz
            wy[a] -= iw[o + 1] * cx + iw[o + 3] * cy + iw[o + 4] * cz
            wz[a] -= iw[o + 2] * cx + iw[o + 4] * cy + iw[o + 5] * cz
        }
        val mb = invM[b]
        if (mb > 0f) {
            vx[b] += jx * mb; vy[b] += jy * mb; vz[b] += jz * mb
            val cx = cur.rby[k] * jz - cur.rbz[k] * jy; val cy = cur.rbz[k] * jx - cur.rbx[k] * jz; val cz = cur.rbx[k] * jy - cur.rby[k] * jx
            val o = b * 6
            wx[b] += iw[o] * cx + iw[o + 1] * cy + iw[o + 2] * cz
            wy[b] += iw[o + 1] * cx + iw[o + 3] * cy + iw[o + 4] * cz
            wz[b] += iw[o + 2] * cx + iw[o + 4] * cy + iw[o + 5] * cz
        }
    }

    private fun warm() {
        for (q in 0 until actN) {
            val c = act[q]; val a = cur.a[c]; val b = cur.b[c]
            for (k in c * 4 until c * 4 + cur.cnt[c]) {
                val jn = cur.jn[k]; val j1 = cur.j1[k]; val j2 = cur.j2[k]
                apply(a, b, k, cur.nx[c] * jn + t1x[c] * j1 + t2x[c] * j2, cur.ny[c] * jn + t1y[c] * j1 + t2y[c] * j2, cur.nz[c] * jn + t1z[c] * j1 + t2z[c] * j2)
            }
        }
    }

    private fun solve(bias: Boolean) {
        for (q in 0 until actN) {
            val c = act[q]; val a = cur.a[c]; val b = cur.b[c]
            val nx = cur.nx[c]; val ny = cur.ny[c]; val nz = cur.nz[c]
            val end = c * 4 + cur.cnt[c]
            for (k in c * 4 until end) {
                // écart courant, d'après ce que les deux corps ont bougé depuis le début du pas
                val s = cur.sep[k] +
                    nx * (dx[b] + ay[b] * cur.rbz[k] - az[b] * cur.rby[k] - dx[a] - ay[a] * cur.raz[k] + az[a] * cur.ray[k]) +
                    ny * (dy[b] + az[b] * cur.rbx[k] - ax[b] * cur.rbz[k] - dy[a] - az[a] * cur.rax[k] + ax[a] * cur.raz[k]) +
                    nz * (dz[b] + ax[b] * cur.rby[k] - ay[b] * cur.rbx[k] - dz[a] - ax[a] * cur.ray[k] + ay[a] * cur.rax[k])
                var bi = 0f; var ms = 1f; var im = 0f
                if (s > 0f) bi = s / H
                else if (bias) { bi = max(biasR[c] * min(s + SLOP, 0f), -PUSH_MAX); ms = massS[c]; im = impS[c] }
                val vn = rel(a, b, k, nx, ny, nz)
                val old = cur.jn[k]
                val j = max(old - mn[k] * ms * (vn + bi) - im * old, 0f)
                cur.jn[k] = j
                val d = j - old
                if (d != 0f) apply(a, b, k, nx * d, ny * d, nz * d)
                if (bias) { total[k] += j; if (j > peak[k]) peak[k] = j }
            }
            val f = mu[c]
            val ux = t1x[c]; val uy = t1y[c]; val uz = t1z[c]; val wx0 = t2x[c]; val wy0 = t2y[c]; val wz0 = t2z[c]
            for (k in c * 4 until end) {
                val lim = f * cur.jn[k]
                val o1 = cur.j1[k]; val o2 = cur.j2[k]
                if (lim == 0f && o1 == 0f && o2 == 0f) continue
                var j1 = o1 - m1[k] * rel(a, b, k, ux, uy, uz)
                var j2 = o2 - m2[k] * rel(a, b, k, wx0, wy0, wz0)
                val l2 = j1 * j1 + j2 * j2
                if (l2 > lim * lim) { val s = lim / sqrt(l2); j1 *= s; j2 *= s }
                cur.j1[k] = j1; cur.j2[k] = j2
                val d1 = j1 - o1; val d2 = j2 - o2
                apply(a, b, k, ux * d1 + wx0 * d2, uy * d1 + wy0 * d2, uz * d1 + wz0 * d2)
            }
        }
    }

    private fun restitution() {
        for (q in 0 until actN) {
            val c = act[q]; val a = cur.a[c]; val b = cur.b[c]
            var sum = 0f; var bk = c * 4
            for (k in c * 4 until c * 4 + cur.cnt[c]) {
                if (peak[k] > 0f && vn0[k] < -BOUNCE_MIN && rest[c] > 0f) {
                    val vn = rel(a, b, k, cur.nx[c], cur.ny[c], cur.nz[c])
                    val old = cur.jn[k]
                    val j = max(old - mn[k] * (vn + rest[c] * vn0[k]), 0f)
                    cur.jn[k] = j
                    val d = j - old
                    apply(a, b, k, cur.nx[c] * d, cur.ny[c] * d, cur.nz[c] * d)
                    total[k] += max(d, 0f)
                }
                sum += total[k]
                if (total[k] > total[bk]) bk = k
            }
            if (sum <= 0f) continue
            touch[b]++
            if (sum > hitJ[b]) { hitJ[b] = sum; hitBy[b] = a; hitX[b] = px[b] + cur.rbx[bk]; hitY[b] = py[b] + cur.rby[bk]; hitZ[b] = pz[b] + cur.rbz[bk] }
            if (a != ground) {
                touch[a]++
                if (sum > hitJ[a]) { hitJ[a] = sum; hitBy[a] = b; hitX[a] = px[b] + cur.rbx[bk]; hitY[a] = py[b] + cur.rby[bk]; hitZ[a] = pz[b] + cur.rbz[bk] }
            }
        }
    }

    // ------------------------------------------------------------------ sommeil
    private val root = IntArray(cap); private val calm = FloatArray(cap)
    private fun find(i0: Int): Int { var i = i0; while (root[i] != i) { root[i] = root[root[i]]; i = root[i] }; return i }

    private fun islands(force: Boolean) {
        for (i in 0 until n) {
            root[i] = i; calm[i] = Float.MAX_VALUE
            if (!awake[i] || invM[i] == 0f) continue
            val still = vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i] < SLEEP_V2 && wx[i] * wx[i] + wy[i] * wy[i] + wz[i] * wz[i] < SLEEP_W2
            sleepT[i] = if (still) sleepT[i] + DT else 0f
        }
        for (c in 0 until cur.n) {
            val a = cur.a[c]; val b = cur.b[c]
            if (cur.cnt[c] == 0 || a == ground || invM[a] == 0f || invM[b] == 0f || !awake[a] || !awake[b]) continue
            val x = find(a); val y = find(b)
            if (x < y) root[y] = x else if (y < x) root[x] = y
        }
        for (i in 0 until n) if (awake[i] && invM[i] > 0f) { val r = find(i); if (sleepT[i] < calm[r]) calm[r] = sleepT[i] }
        for (i in 0 until n) if (awake[i] && invM[i] > 0f) {
            val r = find(i)
            if (force || calm[r] >= SLEEP_TIME) {
                awake[i] = false; island[i] = r
                vx[i] = 0f; vy[i] = 0f; vz[i] = 0f; wx[i] = 0f; wy[i] = 0f; wz[i] = 0f
            }
        }
    }
}
