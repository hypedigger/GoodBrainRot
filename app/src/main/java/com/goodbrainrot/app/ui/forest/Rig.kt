package com.goodbrainrot.app.ui.forest

import com.goodbrainrot.app.ui.dino.M4
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** D'où l'on regarde : ce que tiennent les compagnons s'écarte de cette ligne. [top] : hauteur libre dans l'image (1 : le bord). */
internal class Sight { val eye = FloatArray(3); val vp = FloatArray(16); var top = 1f
    /** Ce que coûte de sortir par les côtés : peu en plein match, beaucoup dans un menu où l'on regarde ce qu'il tient. */
    var side = 0.8f }

/** Ressort amorti : la valeur court après [to], dépasse un peu, revient. */
internal class Spring(var k: Float, var damp: Float, var v: Float = 0f) {
    var d = 0f; var to = v
    fun step(dt: Float): Float { var left = dt; while (left > 0f) { val h = minOf(left, 0.008f); d += ((to - v) * k - d * damp) * h; v += d * h; left -= h }; return v }
    fun set(x: Float) { v = x; to = x; d = 0f }
}

/**
 * La posture d'un compagnon. Repère : il regarde +z, sa gauche est +x ; [hs] dit de quel côté est la main armée
 * (celle qu'on voit le mieux). Les « visées » (…To) sont suivies en souplesse à la vitesse [quick] ; la tête, les oreilles et la
 * queue traînent derrière d'elles-mêmes.
 */
internal class Rig(val hs: Int) {
    // ---- placement direct
    var x = 0f; var y = 0f; var z = 0f; var yaw = 0f
    var size = 1f; var headSize = 1f
    /** Pirouettes autour du ventre (degrés) : en avant, sur le côté, en toupie. */
    var flip = 0f; var wheel = 0f; var spin = 0f
    // ---- visées
    var leanTo = 0f; var twistTo = 0f; var rollTo = 0f; var squashTo = 1f
    var hx = 0.40f; var hy = 0.52f; var hz = 0.24f; var ha = 30f; var hout = 12f      // main armée ; angle de ce qu'elle tient (0 en l'air, 90 devant), écart
    var ox = 0.38f; var oy = 0.44f; var oz = 0.22f                                       // l'autre main
    var headTurn = 0f; var headNod = 0f; var headTilt = 0f
    var gazeX = 0f; var gazeY = 0f; var eyeWide = 1f; var talk = 0f
    var stepL = 0f; var stepR = 0f; var tuck = 0f; var spread = 0f
    /** Appuis : bassin déporté (vers sa gauche), genoux fléchis, un pied devant l'autre, talons levés, petit saut sur place. */
    var shift = 0f; var crouch = 0f; var stagger = 0f; var heels = 0f; var bob = 0f
    var mood = Mood.CALM; var quick = 14f
    var armed = true; var visible = true
    /** Ce qu'il tient s'écarte de son visage (1), ou suit la main sans détour (0 : l'instant du coup). */
    var polite = 1f
    /** L'œil de la scène ; null : personne ne regarde de près. */
    var sight: Sight? = null
    /** Pattes posées quelque part (instrument, siège) ; null : les bras suivent les visées ci-dessus. */
    var hold: Hold? = null
    /** Gonflement des joues et du corps (grand cri, géant). */
    var puff = 1f
    // ---- états souples
    private var lean = 0f; private var twist = 0f; private var roll = 0f; private val foot = FloatArray(6)
    val squash = Spring(420f, 15f, 1f)
    private val lagX = Spring(150f, 11f); private val lagZ = Spring(150f, 11f); private val lagY = Spring(230f, 12f); private val swing = Spring(110f, 8f); private val wag = Spring(70f, 6f)
    private val h = floatArrayOf(0.40f, 0.52f, 0.24f); private val o = floatArrayOf(0.38f, 0.44f, 0.22f); private var a = 30f; private var out = 12f
    private var turn = 0f; private var nod = 0f; private var tilt = 0f; private var gx = 0f; private var gy = 0f; private var wide = 1f; private var mouth = 0f
    private var blinkIn = 1.5f; private var blink = 1f; private var age = 0f
    private var px = 0f; private var py = 0f; private var pz = 0f; private var first = true
    val root = FloatArray(16)
    /** Repère de la tête dans le monde : l'origine est 0,36 sous le sommet du crâne (là où se posent les coiffes d'un numéro). */
    val head = FloatArray(16)
    /** Bout de ce qu'il tient, poitrine et sommet de la tête, dans le monde (traînée, éclats). */
    val tip = FloatArray(3); val chest = FloatArray(3); val top = FloatArray(3)
    /** Centre et rayon de la tête, rayon du tronc : l'ombre de contact qu'il jette autour de lui. */
    val skull = FloatArray(3); var skullR = 0.2f; private set; var trunkR = 0.25f; private set
    /** Les os, prêts pour le nuanceur : repos -> monde. Ceux de l'objet tenu : [grip]. */
    val bones = FloatArray(Bone.COUNT * 16); val grip = FloatArray(4 * 16)
    /** Le visage : regard, paupières, gueule, sourcils (voir ForestShaders.PELT_FS). */
    val gaze = FloatArray(4); val lids = FloatArray(4); val jaw = FloatArray(2); val brows = FloatArray(2)
    /** L'élan, vu du poil. */
    val drag = FloatArray(4)

    /** Remet les visées au repos ; chaque image les règle à neuf. */
    fun rest(t: Float) {
        val b = sin(t * 2.3f + hs)
        leanTo = 4f; twistTo = 0f; rollTo = 0f; squashTo = 1f + 0.010f * b
        hx = 0.48f; hy = 0.50f + 0.02f * b; hz = 0.22f; ha = 22f + 5f * b; hout = 30f; ox = 0.40f; oy = 0.44f - 0.02f * b; oz = 0.20f
        headTurn = 0f; headNod = 0f; headTilt = 2f * b; gazeX = 0f; gazeY = 0f; eyeWide = 1f; talk = 0f
        stepL = 0f; stepR = 0f; tuck = 0f; spread = 0f; shift = 0f; crouch = 0f; stagger = 0f; heels = 0f; bob = 0f; mood = Mood.CALM; quick = 14f; armed = true; polite = 1f; puff = 1f; size = 1f; headSize = 1f; flip = 0f; wheel = 0f; spin = 0f
    }
    fun bump(v: Float) { squash.d += v }

    private fun go(c: Float, t: Float, dt: Float, k: Float = quick) = c + (t - c) * (1f - exp(-k * dt))
    fun point(mat: FloatArray, ax: Float, ay: Float, az: Float, r: FloatArray) = M4.point(mat, ax, ay, az, r)

    // ---- matrices de travail, dans le repère [root]
    private val mHips = FloatArray(16); private val mChest = FloatArray(16); private val mHead = FloatArray(16); private val m = FloatArray(16); private val m2 = FloatArray(16); private val mm = FloatArray(16)
    private val sh = FloatArray(3); private val el = FloatArray(3); private val od = FloatArray(3); private val v = FloatArray(3); private val w = FloatArray(3)
    private fun bone(b: Int, x: FloatArray, rx: Float, ry: Float, rz: Float) { M4.copy(x, mm); M4.move(mm, -rx, -ry, -rz); M4.mul(bones, b * 16, root, mm) }
    private fun about(m: FloatArray, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float) { M4.move(m, x, y, z); M4.ry(m, ry); M4.rx(m, rx); M4.rz(m, rz); M4.move(m, -x, -y, -z) }

    /** Coude ou genou : place l'articulation de deux segments [l0], [l1] entre [s] et [t] (rapproché s'il est trop loin), pliée vers (px, py, pz). */
    private fun bend(s: FloatArray, t: FloatArray, l0: Float, l1: Float, px: Float, py: Float, pz: Float, out: FloatArray) {
        var dx = t[0] - s[0]; var dy = t[1] - s[1]; var dz = t[2] - s[2]; var d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f); val far = (l0 + l1) * 0.985f; val near = abs(l0 - l1) + 0.25f * min(l0, l1)
        dx /= d; dy /= d; dz /= d; if (d > far) d = far; if (d < near) d = near; t[0] = s[0] + dx * d; t[1] = s[1] + dy * d; t[2] = s[2] + dz * d
        val x = (l0 * l0 - l1 * l1 + d * d) / (2f * d); val y = sqrt(max(0f, l0 * l0 - x * x)); val k = px * dx + py * dy + pz * dz; var ax = px - k * dx; var ay = py - k * dy; var az = pz - k * dz; val l = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-4f); ax /= l; ay /= l; az /= l
        out[0] = s[0] + dx * x + ax * y; out[1] = s[1] + dy * x + ay * y; out[2] = s[2] + dz * x + az * y
    }
    private fun len(a: FloatArray, b: FloatArray): Float { val x = a[0] - b[0]; val y = a[1] - b[1]; val z = a[2] - b[2]; return sqrt(x * x + y * y + z * z) }
    /** Os tendu de [s] vers [t] : le repère [m], déjà orienté comme son parent, tourne par le plus court chemin depuis sa direction de repos. */
    private fun stretch(m: FloatArray, s: FloatArray, t: FloatArray, rx: Float, ry: Float, rz: Float) { m[12] = s[0]; m[13] = s[1]; m[14] = s[2]; M4.local(m, t[0], t[1], t[2], v); M4.aim(m, rx, ry, rz, v[0], v[1], v[2]) }

    fun solve(n: Beast, dt: Float) {
        val b = n.a; val s = scaleOf(n); age += dt
        // la tête, les oreilles et la queue accusent le mouvement avec un temps de retard
        val leap = abs(x - px) + abs(y - py) + abs(z - pz) > 1.2f; if (first || dt <= 0f || leap) { px = x; py = y; pz = z }
        val inv = if (dt > 0f) 1f / max(dt, 0.004f) else 0f
        val vx = ((x - px) * inv).coerceIn(-9f, 9f); val vy = ((y - py) * inv).coerceIn(-9f, 9f); val vz = ((z - pz) * inv).coerceIn(-9f, 9f); px = x; py = y; pz = z
        val cy = Math.toRadians(yaw.toDouble()); val c = cos(cy).toFloat(); val sn = sin(cy).toFloat()
        val fwd = vx * sn + vz * c; val sideV = vx * c - vz * sn
        lagZ.to = -fwd * 0.016f; lagX.to = -sideV * 0.016f; lagY.to = -vy * 0.008f; lagZ.step(dt); lagX.step(dt); lagY.step(dt)
        swing.to = (vy * 6f + fwd * 6f).coerceIn(-34f, 46f); swing.step(dt); wag.to = (sideV * 0.12f + 0.25f * sin(age * 1.7f + hs)).coerceIn(-0.8f, 0.8f) + (if (mood == Mood.GLAD || mood == Mood.LAUGH) 0.5f * sin(age * 13f) else 0f); wag.step(dt)
        squash.to = squashTo; squash.step(dt); val sq = 1f + (squash.v.coerceIn(0.40f, 1.8f) - 1f) * 0.72f; val wd = 1f / sqrt(sq)
        lean = go(lean, leanTo, dt); twist = go(twist, twistTo, dt); roll = go(roll, rollTo, dt)
        h[0] = go(h[0], hx, dt); h[1] = go(h[1], hy, dt); h[2] = go(h[2], hz, dt); a = go(a, ha, dt); out = go(out, hout, dt)
        o[0] = go(o[0], ox, dt); o[1] = go(o[1], oy, dt); o[2] = go(o[2], oz, dt)
        foot[0] = go(foot[0], shift, dt, 16f); foot[1] = go(foot[1], crouch, dt, 16f); foot[2] = go(foot[2], stagger, dt, 16f); foot[3] = go(foot[3], heels, dt, 16f); foot[4] = go(foot[4], bob, dt, 40f); foot[5] = go(foot[5], spread, dt, 16f)
        turn = go(turn, headTurn, dt); nod = go(nod, headNod, dt); tilt = go(tilt, headTilt, dt); gx = go(gx, gazeX, dt, 18f); gy = go(gy, gazeY, dt, 18f); wide = go(wide, eyeWide, dt, 22f); mouth = go(mouth, talk, dt, 24f)
        blinkIn -= dt; if (blinkIn < 0f) blinkIn = 1.8f + 2.8f * abs(sin(px * 31f + blinkIn * 17f + lean + age)); blink = if (blinkIn < 0.14f) abs(blinkIn - 0.07f) / 0.07f else 1f
        drag[0] = (-vx * 0.10f).coerceIn(-0.6f, 0.6f); drag[1] = (-0.20f - vy * 0.10f).coerceIn(-0.7f, 0.5f); drag[2] = (-vz * 0.10f).coerceIn(-0.6f, 0.6f); drag[3] = 1f

        M4.id(root); M4.move(root, x, y + foot[4], z); M4.ry(root, yaw + spin); M4.size(root, s)
        if (flip != 0f || wheel != 0f) { M4.move(root, 0f, 0.62f, 0f); M4.rz(root, wheel); M4.rx(root, flip); M4.move(root, 0f, -0.62f, 0f) }
        M4.size(root, wd, sq, wd)
        // ---- tronc : le bassin prend une part du mouvement, la poitrine l'autre
        val breath = 1f + 0.012f * sin(age * 2.3f + hs)
        M4.id(mHips); M4.move(mHips, foot[0], -foot[1], 0f); about(mHips, 0f, 0.10f, 0f, lean * 0.50f, twist * 0.42f, roll * 0.70f); if (tuck > 0f) M4.move(mHips, 0f, -0.02f * tuck, 0f)
        M4.copy(mHips, mChest); about(mChest, 0f, b.waist, 0f, lean * 0.50f, twist * 0.58f, roll * 0.30f)
        if (puff != 1f) { for (q in arrayOf(mHips, mChest)) { M4.move(q, 0f, b.waist, 0f); M4.size(q, puff, 1f + (puff - 1f) * 0.25f, puff); M4.move(q, 0f, -b.waist, 0f) } }
        bone(Bone.HIPS, mHips, 0f, 0f, 0f); M4.copy(mChest, m); M4.move(m, 0f, b.waist, 0f); M4.size(m, breath, 1f, breath); bone(Bone.CHEST, m, 0f, b.waist, 0f)
        // ---- tête : elle garde son cap quand le corps vrille
        M4.copy(mChest, mHead); M4.move(mHead, b.neck[0] + lagX.v, b.neck[1] + lagY.v, b.neck[2] + lagZ.v); val hq = sqrt(sq); M4.size(mHead, 1f / sqrt(hq) / wd, hq / sq, 1f / sqrt(hq) / wd); if (puff != 1f) M4.size(mHead, 1f / puff)
        M4.ry(mHead, turn - twist * 0.75f); M4.rx(mHead, nod - lean * 0.75f - lagZ.v * 190f); M4.rz(mHead, tilt - roll * 0.55f + lagX.v * 170f); M4.size(mHead, headSize)
        bone(Bone.HEAD, mHead, b.neck[0], b.neck[1], b.neck[2])
        M4.mul(head, 0, root, mHead); M4.move(head, -b.neck[0], b.crown - 0.36f - b.neck[1], b.crownZ - b.neck[2]); M4.point(head, 0f, 0.36f, 0f, top); M4.point(head, 0f, 0.36f - b.girth, 0f, skull); skullR = b.girth * 0.98f * s; trunkR = b.girth * 1.15f * s
        M4.mul(m, 0, root, mChest); M4.point(m, 0f, b.shoulder[1] * 0.78f, 0f, chest)
        face(n)
        M4.copy(mHead, m); M4.move(m, -b.neck[0], b.mouth[0] + 0.03f - b.neck[1], -b.neck[2]); M4.rx(m, jaw[0] * 15f); bone(Bone.JAW, m, 0f, b.mouth[0] + 0.03f, 0f)
        // ---- oreilles : la pointe suit la base avec du retard
        val back = if (armed && n.weapon.flat) 24f else 0f       // les longues se couchent derrière la grande feuille
        for (sd in intArrayOf(1, -1)) { val e = b.ears.firstOrNull(); val i = if (sd > 0) Bone.EAR else Bone.EAR + 2; if (e == null) { bone(i, mHead, b.neck[0], b.neck[1], b.neck[2]); continue }
            val l = sqrt((e.tip[1] - e.base[1]).let { it * it } + (e.tip[0] - e.base[0]).let { it * it }); val f = (l / 0.40f).coerceIn(0.25f, 1.2f); val fear = if (mood == Mood.OUCH || mood == Mood.WOW) 10f else if (mood == Mood.DIZZY || mood == Mood.SLEEP) -16f else 0f; val w0 = swing.v * 0.55f * f - fear * 0.3f; val long = ((f - 0.8f) * 3f).coerceIn(0f, 1f); val r0 = -sd * (6f * f * sin(age * 1.9f + sd) * 0.4f - fear * 0.5f + long * (if (sd == hs) 3f else 12f + 5f * sin(age * 0.8f))) + lagX.v * 320f * f
            M4.copy(mHead, m); M4.move(m, e.base[0] * sd - b.neck[0], e.base[1] - b.neck[1], e.base[2] - b.neck[2]); M4.rx(m, -w0 - lagZ.v * 160f * f - back * long); M4.rz(m, r0); bone(i, m, e.base[0] * sd, e.base[1], e.base[2])
            val q = 0.5f; val ax = (e.tip[0] - e.base[0]) * q * sd; val ay = (e.tip[1] - e.base[1]) * q; val az = (e.tip[2] - e.base[2]) * q; M4.move(m, ax, ay, az); M4.rx(m, -w0 * 1.1f); M4.rz(m, r0 * 1.1f); bone(i + 1, m, e.base[0] * sd + ax, e.base[1] + ay, e.base[2] + az) }
        // ---- bras
        val hd = hold; hd?.place?.invoke(this, hd)
        val l0 = len(b.shoulder, b.elbow); val l1 = len(b.elbow, b.hand); val reach = (l0 + l1) / 0.44f
        for (k in 0..1) { val sd = if (k == 0) hs.toFloat() else -hs.toFloat(); val t = if (k == 0) h else o; val i = if (sd > 0f) Bone.ARM else Bone.ARM + 3
            M4.point(mChest, sd * b.shoulder[0], b.shoulder[1], b.shoulder[2], sh); od[0] = sd * (b.shoulder[0] + (t[0] - 0.20f) * reach); od[1] = b.shoulder[1] + (t[1] - 0.64f) * reach; od[2] = b.shoulder[2] + (t[2] - 0.03f) * reach
            n.clear(mChest, od, b.paw[0].d * 0.9f)
            val hk = if (sd > 0f) 0 else 1; val held = if (hd != null) hd.on[hk] else 0f; if (hd != null && held > 0f) { hd.into(root, hd.hand, hk * 3, v); for (q in 0..2) od[q] += (v[q] - od[q]) * held }
            bend(sh, od, l0, l1, sd * 0.75f, -0.55f - 0.3f * (od[1] - sh[1]) / (l0 + l1), -0.55f, el)
            M4.copy(mChest, m); stretch(m, sh, el, sd * (b.elbow[0] - b.shoulder[0]), b.elbow[1] - b.shoulder[1], b.elbow[2] - b.shoulder[2]); bone(i, m, sd * b.shoulder[0], b.shoulder[1], b.shoulder[2])
            stretch(m, el, od, sd * (b.hand[0] - b.elbow[0]), b.hand[1] - b.elbow[1], b.hand[2] - b.elbow[2]); bone(i + 1, m, sd * b.elbow[0], b.elbow[1], b.elbow[2])
            if (k == 1 || !armed) { m[12] = od[0]; m[13] = od[1]; m[14] = od[2]; bone(i + 2, m, sd * b.hand[0], b.hand[1], b.hand[2]) }
            if (hd != null && held > 0.5f && hd.shut[hk]) { for (q in 0..2) w[q] = root[12 + q] + hd.axis[hk * 3 + q]; hd.into(root, w, 0, v); for (q in 0..2) m2[4 + q] = v[q]; fist(n, sd, i + 2) }
            if (k == 0) { // la main se referme autour du manche : axe du manche, puis avant-bras
                M4.id(m2); m2[12] = od[0]; m2[13] = od[1]; m2[14] = od[2]; M4.rz(m2, -sd * out); M4.rx(m2, a)
                M4.mul(wm, 0, root, m2); val si = sight; if (armed && si != null) { aside(n, n.weapon, s, dt, si); M4.local(root, wm[12] + wm[4], wm[13] + wm[5], wm[14] + wm[6], v); for (q in 0..2) m2[4 + q] = v[q] - od[q] }
                if (armed) fist(n, sd, i + 2)
                weapon(n, s, dt) } }
        // ---- jambes : pieds au sol tant qu'il ne saute pas
        val g0 = len(b.hip, b.knee); val g1 = len(b.knee, b.ankle)
        for (k in intArrayOf(-1, 1)) { val st = if (k < 0) stepL else stepR; val i = if (k > 0) Bone.LEG else Bone.LEG + 3
            M4.point(mHips, k * b.hip[0], b.hip[1], b.hip[2], sh); val lift = foot[3] * (if (k > 0) 1f else 0.6f); od[0] = k * (b.ankle[0] + foot[5]); od[1] = b.ankle[1] + max(0f, st) * 0.13f + tuck * 0.15f + lift * 0.055f; od[2] = b.ankle[2] + tuck * 0.12f + st * 0.10f + k * foot[2]
            if (hd != null && hd.seated) hd.into(root, hd.foot, if (k > 0) 0 else 3, od)
            bend(sh, od, g0, g1, k * 0.35f, 0.1f, 1f, el); M4.copy(mHips, m); stretch(m, sh, el, k * (b.knee[0] - b.hip[0]), b.knee[1] - b.hip[1], b.knee[2] - b.hip[2]); bone(i, m, k * b.hip[0], b.hip[1], b.hip[2])
            stretch(m, el, od, k * (b.ankle[0] - b.knee[0]), b.ankle[1] - b.knee[1], b.ankle[2] - b.knee[2]); bone(i + 1, m, k * b.knee[0], b.knee[1], b.knee[2])
            M4.id(m); M4.move(m, od[0], od[1], od[2]); M4.ry(m, k * 8f); M4.rx(m, tuck * 30f - st * 16f + lift * 30f); bone(i + 2, m, k * b.ankle[0], b.ankle[1], b.ankle[2]) }
        // ---- queue
        M4.copy(mHips, m); var tx = 0f; var ty = 0f; var tz = 0f
        for (k in 0..3) { val r = b.tail; M4.move(m, r[k * 3] - tx, r[k * 3 + 1] - ty, r[k * 3 + 2] - tz); tx = r[k * 3]; ty = r[k * 3 + 1]; tz = r[k * 3 + 2]; M4.ry(m, wag.v * 14f - lagX.v * 200f); M4.rx(m, swing.v * 0.18f + lagZ.v * 120f); M4.rz(m, wag.v * 5f); bone(Bone.TAIL + k, m, tx, ty, tz) }
        cloth(n, s, dt, leap || first); first = false
    }

    private val fr = FloatArray(9); private val ft = FloatArray(9)
    /** Repère droit bâti sur l'axe g, puis f au mieux. */
    private fun frame(fx: Float, fy: Float, fz: Float, gx: Float, gy: Float, gz: Float, r: FloatArray) { val gl = sqrt(gx * gx + gy * gy + gz * gz); val a = gx / gl; val b = gy / gl; val c = gz / gl; val k = fx * a + fy * b + fz * c; var x = fx - k * a; var y = fy - k * b; var z = fz - k * c; val l = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-4f); x /= l; y /= l; z /= l
        r[0] = x; r[1] = y; r[2] = z; r[3] = a; r[4] = b; r[5] = c; r[6] = y * c - z * b; r[7] = z * a - x * c; r[8] = x * b - y * a }
    private fun fist(n: Beast, sd: Float, i: Int) { val b = n.a
        frame(sd * (b.hand[0] - b.elbow[0]), b.hand[1] - b.elbow[1], b.hand[2] - b.elbow[2], sd * b.grip[0], b.grip[1], b.grip[2], fr); frame(od[0] - el[0], od[1] - el[1], od[2] - el[2], m2[4], m2[5], m2[6], ft)
        M4.id(m); for (c in 0..2) for (r in 0..2) m[c * 4 + r] = ft[r] * fr[c] + ft[3 + r] * fr[3 + c] + ft[6 + r] * fr[6 + c]; m[12] = od[0]; m[13] = od[1]; m[14] = od[2]; bone(i, m, sd * b.hand[0], b.hand[1], b.hand[2]) }

    // ---- ce qu'il tient ne passe ni devant son visage, ni derrière les panneaux du haut, ni hors de l'image
    private var veer = 0f; private val face3 = FloatArray(3); private val pr = FloatArray(3); private val pu = FloatArray(3); private val pn = FloatArray(3); private val wm = FloatArray(16)
    /** Tourne l'objet autour de l'axe du regard, juste assez ; [wm] est son repère dans le monde. */
    private fun aside(n: Beast, q: Weapon, s: Float, dt: Float, si: Sight) { val b = n.a
        run { val o = Bone.HEAD * 16; val y = (b.eye[1] + b.mouth[0]) * 0.5f; val z = b.eye[2] - b.girth * 0.35f; for (i in 0..2) face3[i] = bones[o + 4 + i] * y + bones[o + 8 + i] * z + bones[o + 12 + i] }
        var l = 0f; for (i in 0..2) { pn[i] = si.eye[i] - face3[i]; l += pn[i] * pn[i] }; l = sqrt(l).coerceAtLeast(1e-4f); for (i in 0..2) pn[i] /= l
        val rl = sqrt(pn[2] * pn[2] + pn[0] * pn[0]).coerceAtLeast(1e-4f); pr[0] = pn[2] / rl; pr[1] = 0f; pr[2] = -pn[0] / rl
        pu[0] = pn[1] * pr[2] - pn[2] * pr[1]; pu[1] = pn[2] * pr[0] - pn[0] * pr[2]; pu[2] = pn[0] * pr[1] - pn[1] * pr[0]
        fun on(a: FloatArray, x: Float, y: Float, z: Float) = a[0] * x + a[1] * y + a[2] * z
        val kx = wm[12] - face3[0]; val ky = wm[13] - face3[1]; val kz = wm[14] - face3[2]; val hx = on(pr, kx, ky, kz); val hy = on(pu, kx, ky, kz); val hz = on(pn, kx, ky, kz)
        val ax = on(pr, wm[4], wm[5], wm[6]); val ay = on(pu, wm[4], wm[5], wm[6]); val az = on(pn, wm[4], wm[5], wm[6])      // (l'axe porte déjà l'échelle)
        val room = b.girth * 1.02f * s + q.wide * s; var best = 9e9f; var to = 0f
        // le yéti est si large que son ventre aussi doit rester dégagé
        val belly = if (n.look.kind == Kind.YETI) b.body[0].d * 1.05f * s else 0f; val gx = on(pr, chest[0] - face3[0], chest[1] - face3[1], chest[2] - face3[2]); val gy = on(pu, chest[0] - face3[0], chest[1] - face3[1], chest[2] - face3[2]) - 0.20f * s
        for (i in -18..18) { val t = i * 9f; val e = t * 0.0174533f; val c = cos(e); val sn = sin(e); val dx = ax * c - ay * sn; val dy = ax * sn + ay * c; var cost = 0f
            // le point le plus proche du visage, parmi ce qui est devant lui
            for (k in 0..6) { val u = q.from + (q.len - q.from) * k / 6f; if (hz + az * u < -0.02f) continue; val x = hx + dx * u; val y = hy + dy * u; val r = sqrt(x * x + y * y); cost = max(cost, (room - r) / room) }; cost *= 3f
            if (belly > 0f) { var over = 0f; for (k in 2..6) { val u = q.len * k / 6f; val x = hx + dx * u - gx; val y = hy + dy * u - gy; over = max(over, 1f - sqrt(x * x + y * y) / belly) }; cost += 4f * over }
            for (k in 0..1) { val u = q.len * (1f - 0.35f * k); val x = wm[12] + (pr[0] * dx + pu[0] * dy + pn[0] * az) * u; val y = wm[13] + (pr[1] * dx + pu[1] * dy + pn[1] * az) * u; val z = wm[14] + (pr[2] * dx + pu[2] * dy + pn[2] * az) * u; val v = si.vp
                val w = v[3] * x + v[7] * y + v[11] * z + v[15]; if (w > 0.1f) { val px = (v[0] * x + v[4] * y + v[8] * z + v[12]) / w; val py = (v[1] * x + v[5] * y + v[9] * z + v[13]) / w; cost += 5f * max(0f, py - si.top) + si.side * max(0f, abs(px) - 1f) } }
            cost += 0.55f * max(0f, -dy) / s + abs(t) * 0.0022f + abs(t - veer) * 0.0022f      // tête en bas : seulement faute de mieux
            if (cost < best) { best = cost; to = t } }
        veer = if (first || dt <= 0f) to * polite else go(veer, to * polite, dt, if (polite < 0.5f) 40f else 13f)
        if (abs(veer) > 0.5f) { val e = veer * 0.0174533f; val c = cos(e); val sn = sin(e); val o = 1f - c
            for (k in 0..2) { val i = k * 4; val x = wm[i]; val y = wm[i + 1]; val z = wm[i + 2]; val d = on(pn, x, y, z) * o; wm[i] = x * c + (pn[1] * z - pn[2] * y) * sn + pn[0] * d; wm[i + 1] = y * c + (pn[2] * x - pn[0] * z) * sn + pn[1] * d; wm[i + 2] = z * c + (pn[0] * y - pn[1] * x) * sn + pn[2] * d } } }

    // ---- ce qu'il tient ploie : son bout suit avec du retard
    private val tp = FloatArray(3); private val tv = FloatArray(3); private var loose = true
    private fun weapon(n: Beast, s: Float, dt: Float) { val q = n.weapon
        M4.copy(wm, m); if (q.flat) M4.ry(m, -(yaw + spin) * 0.80f); M4.point(m, 0f, q.len, 0f, w); if (loose || dt <= 0f || len(w, tp) > 1.6f * s) { for (i in 0..2) { tp[i] = w[i]; tv[i] = 0f }; loose = false }
        var left = dt; while (left > 0f) { val e = min(left, 0.008f); for (i in 0..2) { tv[i] += ((w[i] - tp[i]) * 300f - tv[i] * 13f) * e; tp[i] += tv[i] * e }; left -= e }
        M4.local(m, tp[0], tp[1], tp[2], v); val lim = 0.62f * q.soft; val bx = (v[2] / q.len * q.soft).coerceIn(-lim, lim) * 57.3f; val bz = (-v[0] / q.len * q.soft).coerceIn(-lim, lim) * 57.3f; val st = q.len / 4f
        for (i in 0..3) { if (i > 0) { M4.move(m, 0f, st, 0f); M4.rx(m, bx * 0.42f); M4.rz(m, bz * 0.42f) }; M4.copy(m, mm); M4.move(mm, 0f, -i * st, 0f); System.arraycopy(mm, 0, grip, i * 16, 16) }
        M4.point(m, 0f, st * 0.6f, 0f, tip) }

    // ---- les pans de l'écharpe : deux chaînes de points qui tombent, volent et glissent sur le poitrail
    private val sp = FloatArray(30); private val sq0 = FloatArray(30)
    private val mLow = FloatArray(16)
    /** Le point (monde) sorti du ventre, dans [w] ; faux s'il est déjà dehors. Sous la taille, ce sont les hanches qui portent le ventre. */
    private fun off(n: Beast, x: Float, y: Float, z: Float): Boolean { M4.local(m2, x, y, z, v); val f = if (v[1] < n.a.waist) mLow else m2; if (f === mLow) M4.local(mLow, x, y, z, v); if (!n.drape(v, if (n.look.kind == Kind.CLOUD || n.look.kind == Kind.YETI) 0.085f else 0.045f)) return false; M4.point(f, v[0], v[1], v[2], w); return true }
    private fun cloth(n: Beast, s: Float, dt: Float, reset: Boolean) {
        M4.mul(m2, 0, root, mChest); M4.mul(mLow, 0, root, mHips); val r = n.scarf; val st = min(dt, 0.033f)
        for (c in 0..1) { val b = c * 15; for (i in 0..4) { val o = b + i * 3; if (i == 0 || reset) { M4.point(m2, r[o], r[o + 1], r[o + 2], v); for (q in 0..2) { sp[o + q] = v[q]; if (reset) sq0[o + q] = v[q] } } else if (dt > 0f) { val gust = (0.7f + 0.5f * sin(age * 2.1f + i * 0.9f + c)) * s
                    val a0 = -2.4f * gust * sin(age * 0.7f) ; val a1 = -7.5f * s; val a2 = 1.2f * gust * cos(age * 1.3f + i); val dp = exp(-3.2f * st); for (q in 0..2) { val p = sp[o + q]; sp[o + q] = p + (p - sq0[o + q]) * dp + (if (q == 0) a0 else if (q == 1) a1 else a2) * st * st; sq0[o + q] = p } } }
            val l = len3(r, b, b + 3) * s
            for (it in 0..5) for (i in 1..4) { val o = b + i * 3; val e = o - 3; var dx = sp[o] - sp[e]; var dy = sp[o + 1] - sp[e + 1]; var dz = sp[o + 2] - sp[e + 2]; val d = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f); val k = (d - l) / d; val a1 = if (i == 1) 1f else 0.5f; dx *= k; dy *= k; dz *= k
                sp[o] -= dx * a1; sp[o + 1] -= dy * a1; sp[o + 2] -= dz * a1; if (i > 1) { sp[e] += dx * 0.5f; sp[e + 1] += dy * 0.5f; sp[e + 2] += dz * 0.5f }
                // le tissu se soulève, mais ne passe jamais devant le visage
                val roof = sp[b + 1] - 0.45f * l * i; if (sp[o + 1] > roof) sp[o + 1] = roof
                if (off(n, sp[o], sp[o + 1], sp[o + 2])) for (q in 0..2) { sq0[o + q] += w[q] - sp[o + q]; sp[o + q] = w[q] }
                // entre deux points, le tissu est droit et le ventre rond : son milieu doit rester devant aussi
                val x = (sp[o] + sp[e]) * 0.5f; val y = (sp[o + 1] + sp[e + 1]) * 0.5f; val z = (sp[o + 2] + sp[e + 2]) * 0.5f; if (off(n, x, y, z)) { val a = if (i == 1) 2f else 1f; w[0] -= x; w[1] -= y; w[2] -= z; for (q in 0..2) { sp[o + q] += w[q] * a; sq0[o + q] += w[q] * a; if (i > 1) { sp[e + q] += w[q]; sq0[e + q] += w[q] } } } }
            // pour finir, du nœud vers le bout : un tissu ne s'allonge pas
            for (it in 0..2) for (i in 1..4) { val o = b + i * 3; val e = o - 3; val dx = sp[o] - sp[e]; val dy = sp[o + 1] - sp[e + 1]; val dz = sp[o + 2] - sp[e + 2]; val k = l / sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
                if (k < 1f) { val j = k - 1f; sp[o] += dx * j; sp[o + 1] += dy * j; sp[o + 2] += dz * j; sq0[o] += dx * j; sq0[o + 1] += dy * j; sq0[o + 2] += dz * j }      // sans lui donner d'élan
                if (off(n, sp[o], sp[o + 1], sp[o + 2])) for (q in 0..2) { sq0[o + q] += w[q] - sp[o + q]; sp[o + q] = w[q] } }
            M4.copy(m2, m); for (i in 0..3) { val o = b + i * 3; for (q in 0..2) { sh[q] = sp[o + q]; el[q] = sp[o + 3 + q] }; stretch(m, sh, el, r[b + 12] - r[b], r[b + 13] - r[b + 1], r[b + 14] - r[b + 2]); M4.copy(m, mm); M4.move(mm, -r[o], -r[o + 1], -r[o + 2]); System.arraycopy(mm, 0, bones, (Bone.SCARF + c * 4 + i) * 16, 16) } }
    }
    private fun len3(r: FloatArray, a: Int, b: Int): Float { val x = r[a] - r[b]; val y = r[a + 1] - r[b + 1]; val z = r[a + 2] - r[b + 2]; return sqrt(x * x + y * y + z * z) }

    // ---- le visage
    private var top0 = 0.6f; private var bot0 = -0.7f; private var slant = 0f; private var arc = 0f; private var raise = 0f; private var frown = 0f; private var open = 0f
    private fun face(n: Beast) { val b = n.a; var t = 0.82f; var u = -0.90f; var sl = 0.04f; var ar = 0f; var up = 0.004f; var fr = -0.12f; var op = 0f; var pup = 1f
        when (mood) { Mood.CALM -> {}
            Mood.GLAD -> { t = 0.88f; u = -0.64f; up = 0.010f; op = 0.17f }
            Mood.LAUGH -> { t = 0.34f; u = 0.34f; ar = 1f; up = 0.012f; op = 0.74f + 0.10f * sin(age * 32f) }
            Mood.FIERCE -> { t = 0.62f; u = -0.62f; sl = -0.40f; fr = 0.40f; up = -0.008f; op = 0.16f }
            Mood.WOW -> { t = 1.30f; u = -1.20f; up = 0.022f; fr = -0.06f; op = 0.62f; pup = 0.80f }
            Mood.OUCH -> { t = 0.02f; u = 0.02f; sl = -0.35f; fr = -0.35f; up = -0.008f; op = 0.45f }
            Mood.DIZZY -> { t = 0.22f; u = -0.45f; fr = -0.25f; up = 0.006f; op = 0.30f }
            Mood.SLEEP -> { t = -0.38f; u = -0.38f; fr = -0.10f; op = 0.10f + 0.10f * sin(age * 2f) } }
        op = max(op, mouth * 1.1f); val k = 0.42f; top0 += (t - top0) * k; bot0 += (u - bot0) * k; slant += (sl - slant) * k; arc += (ar - arc) * k; raise += (up - raise) * k; frown += (fr - frown) * k; open += (op - open) * 0.5f
        val shut = 1f - blink; lids[0] = top0 * wide.coerceAtLeast(0.6f) + (-0.42f - top0) * shut * (1f - arc); lids[1] = bot0 + (-0.42f - bot0) * shut * (1f - arc); lids[2] = slant; lids[3] = arc
        gaze[0] = gx * 0.42f; gaze[1] = gy * 0.36f; if (mood == Mood.DIZZY) { gaze[0] = 0.32f * cos(age * 9f); gaze[1] = 0.32f * sin(age * 9f) }; gaze[2] = b.iris * (0.6f + 0.4f * pup); gaze[3] = b.pupil * pup; jaw[0] = open; brows[0] = raise * (b.eye[3] / 0.05f); brows[1] = frown }

    /** Sa taille dans le monde, une fois dessiné. */
    fun scaleOf(n: Beast) = size * (0.90f + 0.055f * n.growth) * n.a.scale
    /** Ajoute le compagnon à l'image ; [tint] le teinte, [alpha] sous 1 le rend translucide. */
    fun draw(g: ForestScene, n: Beast, tint: FloatArray? = null, alpha: Float = 1f) { if (visible) g.beasts.add(this, n, tint, alpha) }
}
