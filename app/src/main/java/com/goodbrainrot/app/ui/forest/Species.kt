package com.goodbrainrot.app.ui.forest

import com.goodbrainrot.app.ui.dino.Prim
import com.goodbrainrot.app.ui.dino.ball
import com.goodbrainrot.app.ui.dino.blend
import com.goodbrainrot.app.ui.dino.roll
import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.rgb
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Le squelette, le même pour tous ; les os doubles sont donnés à gauche (x positif). */
internal object Bone {
    const val HIPS = 0; const val CHEST = 1; const val HEAD = 2; const val JAW = 3
    const val EAR = 4            // gauche 4, 5 ; droite 6, 7
    const val ARM = 8            // bras, avant-bras, main : gauche 8-10, droite 11-13
    const val LEG = 14           // cuisse, jambe, pied : gauche 14-16, droite 17-19
    const val TAIL = 20          // 20 à 23
    const val SCARF = 24         // deux pans de quatre os
    const val COUNT = 32
    fun other(b: Int) = when (b) { 4, 5 -> b + 2; in 8..10, in 14..16 -> b + 3; else -> b }
}

/** Un point de la peau à peindre : sa place, sa normale, son os ; il reçoit une couleur et une longueur de poil. */
internal class Spot { var x = 0f; var y = 0f; var z = 0f; var nx = 0f; var ny = 0f; var nz = 0f; var bone = 0; var u = 0f; var v = 0f
    var r = 0f; var g = 0f; var b = 0f; var len = 0f
    val ax get() = abs(x)
    fun set(c: FloatArray) { r = c[0]; g = c[1]; b = c[2] }
    fun mix(c: FloatArray, t: Float) { val k = t.coerceIn(0f, 1f); r += (c[0] - r) * k; g += (c[1] - g) * k; b += (c[2] - b) * k }
    fun dark(t: Float) { r *= 1f - t; g *= 1f - t; b *= 1f - t }
    fun far(px: Float, py: Float, pz: Float, sx: Float = 1f, sy: Float = 1f, sz: Float = 1f): Float { val a = (ax - px) / sx; val b = (y - py) / sy; val c = (z - pz) / sz; return sqrt(a * a + b * b + c * c) }
}

/** Oreille en feuille creuse : base et milieu (os), bout, demi-largeur, creux, avancée de la face ; [lop] : retombe. */
internal class Ear(val base: FloatArray, val tip: FloatArray, val wide: Float, val cup: Float, val face: FloatArray, val round: Float = 0.5f)

/** L'anatomie d'une espèce, debout, bras écartés. Tout est décrit à gauche ; l'autre côté est le reflet. */
internal class Anatomy {
    val body = ArrayList<Prim>(); val comb = ArrayList<FloatArray>(); val head = ArrayList<Prim>(); val paw = ArrayList<Prim>(); val foot = ArrayList<Prim>()
    /** Agrandit les yeux de [eyes], puis toute la tête de [k] autour du cou : le visage porte le personnage. */
    fun grow(k: Float, eyes: Float) {
        eye[3] *= eyes; look[3] = look[0] * 0.86f; if (!beak) { iris = (iris * 1.20f).coerceAtMost(0.80f); pupil *= 1.16f }; val y0 = neck[1]; val z0 = neck[2]
        fun y(v: Float): Float = y0 + (v - y0) * k
        fun z(v: Float): Float = z0 + (v - z0) * k
        val eye0 = eye.copyOf(); val mouth0 = mouth.copyOf(); val gape0 = gape.copyOf(); val brow0 = brow.copyOf(); val inner = paint
        val h = head.map { p -> if (p.ball) Prim(p.bone, p.k * k, true, p.a * k, y(p.b), z(p.c), p.d * k, p.e * k, p.f * k) else Prim(p.bone, p.k * k, false, p.a * k, y(p.b), z(p.c), p.d * k, y(p.e), z(p.f), p.r0 * k, p.r1 * k) }; head.clear(); head.addAll(h)
        eye[0] *= k; eye[1] = y(eye[1]); eye[2] = z(eye[2]); eye[3] *= k
        nose[0] = y(nose[0]); nose[1] = z(nose[1]); for (i in 2..4) nose[i] *= k
        mouth[0] = y(mouth[0]); mouth[1] = z(mouth[1]); mouth[3] *= k; for (i in 0..1) gape[i] *= k
        brow[0] *= k; brow[1] = y(brow[1]); brow[2] *= k; brow[3] *= k
        val e = ears.map { q -> Ear(floatArrayOf(q.base[0] * k, y(q.base[1]), z(q.base[2])), floatArrayOf(q.tip[0] * k, y(q.tip[1]), z(q.tip[2])), q.wide * k, q.cup * k, q.face, q.round) }; ears.clear(); ears.addAll(e)
        for (t in teeth) { t[0] *= k; t[1] = y(t[1]); t[2] = z(t[2]); for (i in 3..5) t[i] *= k }
        // l'œil affleure : un peu plus de la moitié de son rayon dépasse de la peau, quelle que soit la tête
        val ll = sqrt(look[0] * look[0] + look[1] * look[1] + look[2] * look[2]); var q = -0.10f; while (q < 0.12f && blend(head, eye[0] + look[0] / ll * q, eye[1] + look[1] / ll * q, eye[2] + look[2] / ll * q) < 0f) q += 0.002f
        val sink = q - (if (beak) 0.40f else 0.50f) * eye[3]; for (i in 0..2) eye[i] += look[i] / ll * sink
        crown = y(crown); crownZ = z(crownZ); girth *= k
        // les taches sont écrites pour la tête d'origine : on y ramène le point le temps de le peindre
        val big = arrayOf(eye.copyOf(), mouth.copyOf(), gape.copyOf(), brow.copyOf()); val live = arrayOf(eye, mouth, gape, brow); val old = arrayOf(eye0, mouth0, gape0, brow0)
        paint = { if (bone in Bone.HEAD until Bone.ARM) { val px = x; val py = y; val pz = z; x /= k; y = y0 + (y - y0) / k; z = z0 + (z - z0) / k; for (i in 0..3) old[i].copyInto(live[i]); inner(this); for (i in 0..3) big[i].copyInto(live[i]); x = px; y = py; z = pz } else inner(this) }
    }
    /** Griffes : base, pointe, rayon, os. */
    val claws = ArrayList<FloatArray>()
    val shoulder = FloatArray(3); val elbow = FloatArray(3); val hand = FloatArray(3); val hip = FloatArray(3); val knee = FloatArray(3); val ankle = FloatArray(3)
    val grip = floatArrayOf(0.62f, 0.78f, 0f)                     // sens du manche dans le poing, au repos
    var waist = 0.5f; val neck = FloatArray(3); val tail = FloatArray(12)
    val eye = FloatArray(4); val look = floatArrayOf(0.45f, 0.05f, 1f, 0.10f); var iris = 0.60f; var pupil = 0.36f; var irisCol = rgb(0x5A3418)
    val nose = FloatArray(5); var noseCol = rgb(0x1D1614)
    /** Gueule : hauteur, axe z, demi-angle, courbure ; ouverture, trait. */
    val mouth = floatArrayOf(0f, 0f, 0.9f, 0.02f); val gape = floatArrayOf(0.07f, 0.0045f)
    val brow = floatArrayOf(0f, 0f, 0.05f, 0.012f)
    val ears = ArrayList<Ear>()
    /** Haut du crâne : là où se pose une coiffe ; largeur de la tête à cet endroit. */
    var crown = 1.4f; var crownZ = 0f; var girth = 0.2f; var scale = 1f; var fine = 4.6f
    /** Cou : hauteur de l'écharpe, rayon de départ. */
    var scarfY = 0f; var scarfDrop = 0.06f
    /** Hauteur de l'écharpe dans la direction [t] (0 : devant, où elle descend). */
    fun ringY(t: Float) = scarfY + 0.012f - scarfDrop * (0.5f + 0.5f * cos(t)).let { it * it }
    var paint: Spot.() -> Unit = {}
    var beak = false
    /** Dents : écart au milieu, haut, avancée, demi-largeur, hauteur, épaisseur. Feuilles prises dans les piquants. */
    val teeth = ArrayList<FloatArray>(); var leaves = 0

    fun b(bone: Int, k: Float, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, dx: Float = 0f, dy: Float = -1f, dz: Float = 0f) { body.add(ball(bone, k, x, y, z, rx, ry, rz)); comb.add(floatArrayOf(dx, dy, dz)) }
    fun r(bone: Int, k: Float, a: FloatArray, b: FloatArray, r0: Float, r1: Float) { body.add(roll(bone, k, a[0], a[1], a[2], b[0], b[1], b[2], r0, r1)); comb.add(floatArrayOf(b[0] - a[0], b[1] - a[1], b[2] - a[2])) }
    fun h(k: Float, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float) { head.add(ball(Bone.HEAD, k, x, y, z, rx, ry, rz)) }
    fun put(a: FloatArray, x: Float, y: Float, z: Float) { a[0] = x; a[1] = y; a[2] = z }

    /** Bras : épaule, coude, main ; rayons à l'épaule, au coude, au poignet. */
    fun arm(k: Float, r0: Float, r1: Float, r2: Float) { r(Bone.ARM, k, shoulder, elbow, r0, r1); r(Bone.ARM + 1, 0.05f, elbow, hand, r1, r2) }
    fun leg(k: Float, r0: Float, r1: Float, r2: Float) { r(Bone.LEG, k, hip, knee, r0, r1); r(Bone.LEG + 1, 0.05f, knee, ankle, r1, r2) }

    /** Poing refermé sur un manche : paume, quatre doigts qui s'enroulent, un pouce ; griffes si [claw] > 0. */
    fun fist(size: Float, fingers: Int, claw: Float) {
        val fx = hand[0] - elbow[0]; val fy = hand[1] - elbow[1]; val fz = hand[2] - elbow[2]; val l = sqrt(fx * fx + fy * fy + fz * fz); val f = floatArrayOf(fx / l, fy / l, fz / l)
        val gl = sqrt(grip[0] * grip[0] + grip[1] * grip[1]); var gx = grip[0] / gl; var gy = grip[1] / gl; val k = gx * f[0] + gy * f[1]; gx -= k * f[0]; gy -= k * f[1]; var gz = -k * f[2]; val m = sqrt(gx * gx + gy * gy + gz * gz); gx /= m; gy /= m; gz /= m
        // vers la paume (devant)
        val px = f[1] * gz - f[2] * gy; val py = f[2] * gx - f[0] * gz; val pz = f[0] * gy - f[1] * gx; val s = if (pz < 0f) -1f else 1f
        fun at(a: Float, b: Float, c: Float) = floatArrayOf(hand[0] + (f[0] * a + gx * b + px * s * c) * size, hand[1] + (f[1] * a + gy * b + py * s * c) * size, hand[2] + (f[2] * a + gz * b + pz * s * c) * size)
        val c = at(-0.10f, 0f, -0.12f); paw.add(ball(Bone.ARM + 2, 0f, c[0], c[1], c[2], size * 0.92f, size * 0.92f, size * 0.86f))
        val w = at(-1.1f, 0f, -0.1f); paw.add(roll(Bone.ARM + 2, size * 0.5f, w[0], w[1], w[2], c[0], c[1], c[2], size * 0.72f, size * 0.74f))
        for (i in 0 until fingers) { val o = (i - (fingers - 1) / 2f) * 1.72f / fingers; val a = at(0.48f, o, 0.05f); val b = at(0.56f, o * 0.92f, 0.62f); val e = at(0.10f, o * 0.86f, 0.92f); val q = size * 0.86f / fingers
            paw.add(roll(Bone.ARM + 2, size * 0.13f, a[0], a[1], a[2], b[0], b[1], b[2], q, q)); paw.add(roll(Bone.ARM + 2, size * 0.10f, b[0], b[1], b[2], e[0], e[1], e[2], q, q * 0.86f))
            if (claw > 0f) { val t = at(-0.24f, o * 0.84f, 1.02f + claw); claws.add(floatArrayOf(e[0], e[1], e[2], t[0], t[1], t[2], q * 0.62f, Bone.ARM + 2f)) } }
        val a = at(0.05f, 0.62f, 0.25f); val b = at(0.36f, 0.72f, 0.72f); paw.add(roll(Bone.ARM + 2, size * 0.2f, a[0], a[1], a[2], b[0], b[1], b[2], size * 0.30f, size * 0.24f))
    }
    /** Pied : talon, plante, orteils. */
    fun sole(w: Float, h: Float, len: Float, toes: Int, claw: Float, turn: Float = 0.12f) {
        val x = ankle[0]; foot.add(ball(Bone.LEG + 2, 0f, x, h, 0.02f, w * 0.86f, h * 0.98f, w * 0.95f)); foot.add(ball(Bone.LEG + 2, w * 0.6f, x + turn * len * 0.5f, h * 0.86f, len * 0.48f, w, h * 0.84f, len * 0.52f))
        foot.add(roll(Bone.LEG + 2, w * 0.6f, x, h * 2.4f, 0f, x, h, 0.01f, w * 0.80f, w * 0.84f))
        for (i in 0 until toes) { val o = (i - (toes - 1) / 2f) / (toes / 2f); val q = w * 1.05f / toes; val tx = x + turn * len + o * w * 0.76f; val tz = len * (0.98f - 0.16f * o * o); foot.add(ball(Bone.LEG + 2, q * 0.5f, tx, h * 0.62f, tz, q, h * 0.60f, q * 1.25f)); if (claw > 0f) claws.add(floatArrayOf(tx, h * 0.62f, tz + q * 0.9f, tx + turn * 0.1f, h * 0.34f, tz + q * 0.9f + claw, q * 0.42f, Bone.LEG + 2f)) }
    }
}

/** Les onze espèces. Couleur, longueur du poil, taches : la fonction [Anatomy.paint] de chacune. */
internal object Zoo {
    private fun soft(a: Float, b: Float, x: Float) = sstep(a, b, x)
    private fun patch(s: Spot, f: Float) = SN.fbm3(s.x * f + 9f, s.y * f + 3f, s.z * f + 5f, 3, 17)
    /** Tout ce que les pelages ont en commun : nuances, dessous plus sombre, tour de l'œil ras. */
    private fun finish(a: Anatomy, s: Spot, inner: Float = 0.98f, outer: Float = 1.45f) {
        val v = patch(s, 3.4f); s.dark((if (s.bone == Bone.HEAD) 0.05f else 0.14f) * (0.62f - v).coerceIn(0f, 0.6f))
        // sous l'écharpe, le poil est couché
        if (s.bone <= Bone.CHEST) s.len *= 0.25f + 0.75f * soft(0.02f, 0.075f, abs(s.y - a.ringY(atan2(s.x, s.z + 0.01f))))
        if (s.bone == Bone.HEAD) { val d = s.far(a.eye[0], a.eye[1], a.eye[2]) / a.eye[3]; s.len *= soft(inner, outer, d)
            // le poil s'écarte des lèvres
            val m = a.mouth; if (!a.beak && s.z > m[1]) { val u = atan2(s.x, s.z - m[1]) / m[2]; if (abs(u) < 1.25f) { val y = s.y - m[0] - m[3] * min(u * u, 1.7f); s.len *= 0.06f + 0.94f * max(soft(0.004f, 0.018f, y), soft(-a.gape[0] * 0.75f, -a.gape[0] * 1.15f, y)) } } }
    }

    fun of(k: Kind, c: Coat): Anatomy { val a = Anatomy(); val main = rgb(c.main); val pale = rgb(c.pale); when (k) { Kind.TUFT -> bear(a, main, pale); Kind.FLOP -> rabbit(a, main, pale); Kind.SPROUT -> hedgehog(a, main, pale); Kind.CYCLO -> owl(a, main, pale); Kind.PLATES -> beaver(a, main, pale); Kind.CREST -> squirrel(a, main, pale); Kind.CLOUD -> lamb(a, main, pale); Kind.PRANCE -> cat(a, main, pale); Kind.DROP -> otter(a, main, pale); Kind.ASTRO -> fox(a, main, pale); Kind.YETI -> yeti(a, main, pale) }; val g = when (k) { Kind.TUFT -> 1.03f to 1.17f; Kind.FLOP -> 1.20f to 1.14f; Kind.SPROUT -> 1.04f to 1.22f; Kind.CYCLO -> 1.02f to 1.04f; Kind.PLATES -> 1.04f to 1.18f; Kind.CREST -> 1.12f to 1.08f; Kind.CLOUD -> 1.10f to 1.14f; Kind.PRANCE -> 1.08f to 1.08f; Kind.DROP -> 1.08f to 1.24f; Kind.ASTRO -> 1.06f to 1.08f; Kind.YETI -> 1f to 1.06f }; a.grow(g.first, g.second); return a }

    private fun Anatomy.tail(vararg p: Float) { for (i in 0 until 12) tail[i] = p[i] }
    /** Queue en fuseau : un rayon par articulation, plus le bout ([ex], [ey], [ez]). */
    private fun Anatomy.brush(r: FloatArray, ex: Float, ey: Float, ez: Float, k: Float = 0.06f) { val q = FloatArray(3); for (i in 0..3) { for (c in 0..2) q[c] = tail[i * 3 + c]; val e = if (i < 3) floatArrayOf(tail[i * 3 + 3], tail[i * 3 + 4], tail[i * 3 + 5]) else floatArrayOf(ex, ey, ez); r(Bone.TAIL + i, k, q.copyOf(), e, r[i], r[i + 1]) } }
    private fun Anatomy.limbs(arm: FloatArray, leg: FloatArray) { put(shoulder, arm[0], arm[1], arm[2]); put(elbow, arm[3], arm[4], arm[5]); put(hand, arm[6], arm[7], arm[8]); put(hip, leg[0], leg[1], leg[2]); put(knee, leg[3], leg[4], leg[5]); put(ankle, leg[6], leg[7], leg[8]) }
    private fun Anatomy.eyes(x: Float, y: Float, z: Float, r: Float, out: Float, toe: Float, i: Float, p: Float, c: Long) { eye[0] = x; eye[1] = y; eye[2] = z; eye[3] = r; look[0] = out; look[3] = toe; iris = i; pupil = p; irisCol = rgb(c) }
    private fun Anatomy.snout(y: Float, z: Float, rx: Float, ry: Float, rz: Float, c: Long) { nose[0] = y; nose[1] = z; nose[2] = rx; nose[3] = ry; nose[4] = rz; noseCol = rgb(c) }
    private fun Anatomy.lips(y: Float, z: Float, half: Float, bow: Float, open: Float, line: Float) { mouth[0] = y; mouth[1] = z; mouth[2] = half; mouth[3] = bow; gape[0] = open; gape[1] = line }
    private fun Anatomy.brows(x: Float, y: Float, l: Float, w: Float) { brow[0] = x; brow[1] = y; brow[2] = l; brow[3] = w }
    private fun face(s: Spot) = s.bone == Bone.HEAD || s.bone == Bone.JAW
    private fun ear(s: Spot) = s.bone >= Bone.EAR && s.bone < Bone.ARM
    private fun arms(s: Spot) = s.bone in Bone.ARM..Bone.ARM + 5
    private fun legs(s: Spot) = s.bone >= Bone.LEG && s.bone < Bone.TAIL

    /** Le hérisson : une boule de piquants couchés, un visage clair et pointu ; quelques feuilles s'y sont prises. */
    private fun hedgehog(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        limbs(floatArrayOf(0.175f, 0.690f, 0.03f, 0.340f, 0.560f, 0.04f, 0.480f, 0.430f, 0.09f), floatArrayOf(0.140f, 0.235f, 0.02f, 0.165f, 0.145f, 0.05f, 0.165f, 0.060f, 0.02f)); waist = 0.42f; put(neck, 0f, 0.800f, 0.0f)
        b(Bone.HIPS, 0f, 0f, 0.345f, -0.01f, 0.290f, 0.265f, 0.275f, 0f, -0.2f, -1f); b(Bone.CHEST, 0.16f, 0f, 0.600f, -0.02f, 0.265f, 0.235f, 0.245f, 0f, 0.1f, -1f); b(Bone.CHEST, 0.12f, 0f, 0.760f, -0.02f, 0.190f, 0.130f, 0.170f, 0f, 0.2f, -1f)
        arm(0.07f, 0.074f, 0.060f, 0.052f); leg(0.08f, 0.110f, 0.080f, 0.066f); fist(0.066f, 4, 0.12f); sole(0.076f, 0.045f, 0.135f, 4, 0.016f)
        tail(0f, .28f, -.25f, 0f, .28f, -.26f, 0f, .28f, -.27f, 0f, .28f, -.28f)
        h(0f, 0f, 0.985f, -0.015f, 0.225f, 0.205f, 0.215f); h(0.07f, 0.085f, 0.925f, 0.080f, 0.110f, 0.095f, 0.110f); h(0.07f, 0f, 0.930f, 0.200f, 0.070f, 0.060f, 0.120f); h(0.05f, 0f, 0.945f, 0.300f, 0.036f, 0.034f, 0.060f); h(0.05f, 0f, 0.890f, 0.170f, 0.060f, 0.036f, 0.080f)
        eyes(0.088f, 0.992f, 0.160f, 0.052f, 0.42f, 0.12f, 0.66f, 0.46f, 0x3C2616); snout(0.962f, 0.362f, 0.032f, 0.026f, 0.026f, 0x1D1614); lips(0.900f, 0.13f, 0.62f, 0.030f, 0.040f, 0.0030f); brows(0.088f, 1.066f, 0.030f, 0.008f)
        ears.add(Ear(floatArrayOf(0.165f, 1.070f, 0.055f), floatArrayOf(0.235f, 1.160f, 0.05f), 0.052f, 0.022f, floatArrayOf(0.3f, 0f, 1f), 0.42f))
        crown = 1.185f; crownZ = -0.02f; girth = 0.215f; scarfY = 0.795f; scale = 1.18f; fine = 8.5f; leaves = 7
        paint = { set(main); val q = patch(this, 6f)
            fun quills(k: Float) { dark(0.42f * k); mix(pale, 0.42f * k * soft(0.52f, 0.70f, SN.fbm3(x * 26f + 3f, y * 26f, z * 26f, 2, 5))); len = 0.030f + 0.085f * k * (0.8f + 0.4f * q) }
            when { face(this) -> { val m = soft(1.06f, 0.94f, far(0f, 0.945f, 0.185f, 0.185f, 0.135f, 0.20f)); mix(pale, m); len = 0.024f; quills(1f - m); len *= 1f - 0.75f * soft(0.22f, 0.32f, z); if (m > 0.5f) len = min(len, 0.022f) }
                ear(this) -> { dark(0.15f); len = 0.012f; if (u > 0f) mix(rgb(0xD9A08A), 0.6f * soft(0.95f, 0.6f, u)) }
                arms(this) || legs(this) -> { mix(pale, 0.55f); dark(0.25f * soft(0.55f, 0.42f, y)); len = 0.020f }
                else -> { val f = soft(0.02f, 0.13f, z - 0.45f * ax + 0.02f); mix(pale, 0.9f * f); len = 0.026f; quills(1f - f); if (f > 0.5f) len = 0.030f } }
            finish(a, this) } }

    /** La chouette : un œuf de plumes, deux grands disques autour des yeux, un petit bec. */
    private fun owl(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        limbs(floatArrayOf(0.215f, 0.780f, -0.02f, 0.400f, 0.610f, -0.01f, 0.540f, 0.450f, 0.06f), floatArrayOf(0.120f, 0.220f, 0.02f, 0.130f, 0.150f, 0.04f, 0.130f, 0.050f, 0.03f)); waist = 0.46f; put(neck, 0f, 0.850f, 0f); beak = true
        b(Bone.HIPS, 0f, 0f, 0.400f, 0f, 0.265f, 0.270f, 0.245f); b(Bone.CHEST, 0.18f, 0f, 0.660f, 0f, 0.260f, 0.230f, 0.230f); b(Bone.CHEST, 0.12f, 0f, 0.830f, 0f, 0.200f, 0.130f, 0.180f)
        arm(0.08f, 0.085f, 0.082f, 0.060f); b(Bone.ARM + 1, 0.05f, 0.440f, 0.480f, -0.05f, 0.100f, 0.150f, 0.045f, 0.4f, -1f, -0.1f); b(Bone.ARM, 0.05f, 0.330f, 0.600f, -0.05f, 0.100f, 0.130f, 0.050f, 0.4f, -1f, -0.1f)
        leg(0.06f, 0.095f, 0.062f, 0.040f); fist(0.062f, 3, 0f); sole(0.050f, 0.034f, 0.130f, 3, 0.035f, 0.05f)
        tail(0f, .26f, -.20f, 0f, .20f, -.26f, 0f, .15f, -.31f, 0f, .11f, -.35f); brush(floatArrayOf(0.10f, 0.095f, 0.08f, 0.065f, 0.045f), 0f, 0.08f, -0.39f)
        h(0f, 0f, 1.050f, -0.01f, 0.270f, 0.235f, 0.225f); h(0.06f, 0f, 1.180f, -0.01f, 0.180f, 0.120f, 0.165f); h(0.05f, 0.108f, 1.055f, 0.130f, 0.120f, 0.120f, 0.075f); h(0.06f, 0.150f, 1.180f, 0.03f, 0.085f, 0.050f, 0.075f)
        eyes(0.112f, 1.062f, 0.138f, 0.082f, 0.16f, 0.02f, 0.74f, 0.40f, 0xE0952A); snout(0.990f, 0.225f, 0f, 0f, 0f, 0xE0A23C); lips(0.95f, 0.12f, 0.5f, 0.02f, 0.03f, 0.003f); brows(0.118f, 1.178f, 0.052f, 0.012f)
        ears.add(Ear(floatArrayOf(0.180f, 1.200f, 0.01f), floatArrayOf(0.265f, 1.370f, -0.03f), 0.050f, 0.020f, floatArrayOf(0.4f, 0f, 1f), 0.25f))
        crown = 1.292f; crownZ = -0.01f; girth = 0.225f; scarfY = 0.838f; scale = 1.12f; fine = 8f
        paint = { set(main); val bars = SN.fbm3(x * 15f + 4f, y * 24f, z * 15f + 2f, 2, 9); len = 0.034f
            when { face(this) -> { val d = far(0.112f, 1.050f, 0.150f, 0.135f, 0.128f, 0.13f); mix(pale, soft(1.02f, 0.88f, d)); dark(0.45f * soft(0.16f, 0.02f, abs(d - 1.02f))); if (d > 1.05f) mix(pale, 0.45f * soft(0.55f, 0.68f, bars)); len = 0.026f; if (d < 1f) len = 0.017f }
                ear(this) -> { dark(0.25f); len = 0.022f }
                arms(this) -> { dark(0.12f + 0.35f * soft(0.50f, 0.60f, bars)); mix(pale, 0.35f * soft(0.60f, 0.70f, bars)); len = 0.040f }
                legs(this) -> { mix(rgb(0xD9A24A), soft(0.13f, 0.09f, y)); len = 0.030f * soft(0.08f, 0.13f, y) }
                s0(this) -> { dark(0.30f); mix(pale, 0.35f * soft(0.56f, 0.66f, bars)); len = 0.040f }
                else -> { val f = soft(1.08f, 0.86f, far(0f, 0.52f, 0.20f, 0.20f, 0.34f, 0.24f)); dark(0.10f); mix(pale, 0.92f * f); if (f > 0.3f) { r += (main[0] - r) * 0.55f * soft(0.58f, 0.68f, bars); g += (main[1] - g) * 0.55f * soft(0.58f, 0.68f, bars); b += (main[2] - b) * 0.55f * soft(0.58f, 0.68f, bars) } else mix(pale, 0.35f * soft(0.60f, 0.70f, bars)); len = 0.036f } }
            finish(a, this, 0.96f, 1.2f) } }
    private fun s0(s: Spot) = s.bone >= Bone.TAIL

    /** Le castor : trapu, deux grandes dents, une large queue plate. */
    private fun beaver(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        limbs(floatArrayOf(0.195f, 0.770f, 0f, 0.375f, 0.600f, 0.01f, 0.525f, 0.445f, 0.07f), floatArrayOf(0.160f, 0.290f, 0f, 0.195f, 0.180f, 0.04f, 0.200f, 0.075f, 0.01f)); waist = 0.46f; put(neck, 0f, 0.880f, 0f)
        b(Bone.HIPS, 0f, 0f, 0.380f, -0.01f, 0.320f, 0.285f, 0.300f); b(Bone.CHEST, 0.18f, 0f, 0.650f, 0f, 0.265f, 0.240f, 0.240f); b(Bone.CHEST, 0.12f, 0f, 0.820f, 0f, 0.195f, 0.130f, 0.175f)
        arm(0.08f, 0.092f, 0.078f, 0.068f); leg(0.10f, 0.140f, 0.105f, 0.090f); fist(0.080f, 4, 0.16f); sole(0.105f, 0.050f, 0.185f, 5, 0.020f)
        tail(0f, .20f, -.27f, 0f, .15f, -.38f, 0f, .16f, -.50f, 0f, .22f, -.61f); b(Bone.TAIL, 0.08f, 0f, 0.180f, -0.310f, 0.090f, 0.065f, 0.100f, 0f, 0f, -1f); b(Bone.TAIL + 1, 0.05f, 0f, 0.150f, -0.430f, 0.140f, 0.036f, 0.100f, 0f, 0f, -1f); b(Bone.TAIL + 2, 0.06f, 0f, 0.170f, -0.540f, 0.165f, 0.034f, 0.120f, 0f, 0f, -1f); b(Bone.TAIL + 3, 0.06f, 0f, 0.225f, -0.650f, 0.140f, 0.034f, 0.100f, 0f, 0f, -1f)
        h(0f, 0f, 1.075f, 0f, 0.235f, 0.180f, 0.215f); h(0.07f, 0.165f, 1.000f, 0.055f, 0.140f, 0.112f, 0.125f); h(0.06f, 0f, 1.015f, 0.190f, 0.120f, 0.085f, 0.115f); h(0.04f, 0.050f, 1.000f, 0.250f, 0.064f, 0.052f, 0.052f); h(0.05f, 0f, 0.960f, 0.180f, 0.080f, 0.045f, 0.095f)
        eyes(0.105f, 1.115f, 0.160f, 0.054f, 0.42f, 0.12f, 0.62f, 0.42f, 0x3A2414); snout(1.062f, 0.300f, 0.048f, 0.032f, 0.030f, 0x1D1614); lips(0.970f, 0.15f, 0.80f, 0.030f, 0.046f, 0.0034f); brows(0.102f, 1.190f, 0.036f, 0.010f)
        ears.add(Ear(floatArrayOf(0.160f, 1.215f, -0.01f), floatArrayOf(0.215f, 1.290f, -0.02f), 0.044f, 0.020f, floatArrayOf(0.4f, 0f, 1f), 0.42f)); teeth.add(floatArrayOf(0.021f, 0.968f, 0.292f, 0.021f, 0.0320f, 0.030f, 0.011f))
        crown = 1.275f; girth = 0.215f; scarfY = 0.868f; scale = 1.10f; fine = 10f
        // dos et sommet du crâne plus sombres, larges nuances dans la fourrure
        paint = { set(main); mix(rgb(0x35241E), 0.50f * soft(0.40f, 0.62f, patch(this, 4.2f)) + 0.30f * soft(0.02f, -0.20f, z)); len = 0.046f
            when { face(this) -> { mix(pale, 0.92f * soft(1.12f, 0.88f, far(0.075f, 0.985f, 0.17f, 0.175f, 0.090f, 0.17f))); len = 0.034f * (1f - 0.86f * soft(1.4f, 0.85f, far(0f, 1.005f, 0.25f, 0.125f, 0.085f, 0.10f))) }
                ear(this) -> { len = 0.016f; dark(0.15f) }
                s0(this) -> { val f = soft(-0.33f, -0.39f, z); set(floatArrayOf(r + (0.30f - r) * f, g + (0.235f - g) * f, b + (0.205f - b) * f)); val c = abs(sin(x * 62f + z * 62f)) * abs(sin(x * 62f - z * 62f)); dark(0.45f * f * soft(0.30f, 0.05f, c)); len = 0.040f * (1f - f) }
                arms(this) -> { dark(0.25f * soft(0.58f, 0.45f, y)); len = 0.036f - 0.018f * soft(0.55f, 0.45f, y) }
                legs(this) -> { dark(0.30f * soft(0.22f, 0.08f, y)); len = 0.034f - 0.026f * soft(0.16f, 0.06f, y) }
                else -> { mix(pale, 0.55f * soft(1.05f, 0.60f, far(0f, 0.50f, 0.22f, 0.24f, 0.32f, 0.26f))) } }
            finish(a, this) } }

    /** L'écureuil : fin, vif, une queue plus haute que lui. */
    private fun squirrel(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        limbs(floatArrayOf(0.130f, 0.720f, 0f, 0.290f, 0.590f, 0f, 0.425f, 0.455f, 0.05f), floatArrayOf(0.125f, 0.310f, 0f, 0.165f, 0.180f, 0.05f, 0.160f, 0.062f, 0f)); waist = 0.45f; put(neck, 0f, 0.825f, 0f)
        b(Bone.HIPS, 0f, 0f, 0.340f, -0.01f, 0.200f, 0.200f, 0.195f); b(Bone.CHEST, 0.16f, 0f, 0.590f, 0f, 0.158f, 0.185f, 0.145f); b(Bone.CHEST, 0.10f, 0f, 0.760f, 0f, 0.105f, 0.100f, 0.100f)
        arm(0.06f, 0.062f, 0.052f, 0.046f); leg(0.09f, 0.125f, 0.082f, 0.055f); fist(0.058f, 4, 0.12f); sole(0.056f, 0.040f, 0.180f, 4, 0.014f)
        tail(0f, .27f, -.18f, 0f, .30f, -.34f, 0f, .64f, -.46f, 0f, 1.00f, -.40f); brush(floatArrayOf(0.080f, 0.135f, 0.180f, 0.195f, 0.105f), 0f, 1.24f, -0.56f, 0.09f)
        h(0f, 0f, 1.010f, -0.005f, 0.190f, 0.175f, 0.185f); h(0.07f, 0.100f, 0.945f, 0.055f, 0.110f, 0.085f, 0.105f); h(0.06f, 0f, 0.950f, 0.150f, 0.072f, 0.060f, 0.105f); h(0.04f, 0f, 0.950f, 0.220f, 0.046f, 0.040f, 0.050f); h(0.05f, 0f, 0.905f, 0.140f, 0.055f, 0.036f, 0.075f)
        eyes(0.098f, 1.025f, 0.122f, 0.064f, 0.62f, 0.16f, 0.66f, 0.46f, 0x3A2414); snout(0.975f, 0.268f, 0.024f, 0.018f, 0.018f, 0x2A1C18); lips(0.915f, 0.12f, 0.50f, 0.022f, 0.042f, 0.0028f); brows(0.098f, 1.114f, 0.032f, 0.008f)
        ears.add(Ear(floatArrayOf(0.100f, 1.140f, -0.02f), floatArrayOf(0.165f, 1.330f, -0.05f), 0.055f, 0.030f, floatArrayOf(0.4f, 0f, 1f), 0.38f)); teeth.add(floatArrayOf(0.007f, 0.924f, 0.236f, 0.007f, 0.0085f, 0.014f, 0.005f))
        crown = 1.178f; crownZ = -0.01f; girth = 0.175f; scarfY = 0.795f; scarfDrop = 0.045f; scale = 1.14f; fine = 12.5f
        paint = { set(main); len = 0.034f
            when { face(this) -> { mix(pale, 0.95f * soft(1.2f, 0.85f, far(0f, 0.915f, 0.16f, 0.105f, 0.060f, 0.15f))); mix(pale, 0.55f * soft(1.55f, 1.15f, far(eye[0], eye[1], eye[2]) / eye[3])); len = 0.026f * (1f - 0.84f * soft(1.4f, 0.8f, far(0f, 0.945f, 0.20f, 0.075f, 0.062f, 0.11f))) }
                ear(this) -> { len = 0.018f + 0.050f * soft(0.70f, 0.95f, v); if (u > 0f) { mix(pale, 0.6f * soft(0.95f, 0.6f, u)); len = 0.016f + 0.03f * soft(0.75f, 0.95f, v) } }
                s0(this) -> { len = 0.105f; mix(pale, 0.30f * soft(0.45f, 0.70f, patch(this, 5f))); dark(0.15f * soft(0.9f, 0.4f, y)) }
                arms(this) -> { dark(0.12f); len = 0.026f - 0.012f * soft(0.55f, 0.45f, y) }
                legs(this) -> { len = 0.032f - 0.020f * soft(0.18f, 0.06f, y) }
                else -> { mix(pale, soft(1.10f, 0.76f, far(0f, 0.52f, 0.16f, 0.140f, 0.32f, 0.17f))) } }
            finish(a, this) } }

    /** L'agneau : un nuage de laine sur quatre sabots, le museau lisse. */
    private fun lamb(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        limbs(floatArrayOf(0.195f, 0.755f, 0f, 0.407f, 0.698f, 0f, 0.589f, 0.642f, 0.06f), floatArrayOf(0.130f, 0.300f, 0f, 0.145f, 0.190f, 0.03f, 0.145f, 0.075f, 0f)); waist = 0.48f; put(neck, 0f, 0.860f, 0.01f)
        b(Bone.HIPS, 0f, 0f, 0.455f, -0.01f, 0.240f, 0.185f, 0.225f); b(Bone.HIPS, 0.05f, 0f, 0.345f, -0.01f, 0.165f, 0.125f, 0.155f); b(Bone.CHEST, 0.12f, 0f, 0.650f, -0.01f, 0.225f, 0.190f, 0.205f); b(Bone.CHEST, 0.10f, 0f, 0.805f, -0.01f, 0.170f, 0.115f, 0.155f)
        // la laine bouffe par grosses boucles ; elle se tasse sous l'écharpe, sinon elle la perce
        for (i in 0 until 84) { val t = (i + 0.5f) / 84f; val y = 0.31f + 0.47f * t + 0.026f * (SN.hash(i, 3, 7) - 0.5f); val an = i * 2.39996f + 0.50f * (SN.hash(i, 5, 7) - 0.5f); val q = (0.205f + 0.045f * sin(3.14f * (0.10f + 0.85f * t))) * min(1f, 0.70f + 1.5f * t) * (1f - 0.34f * sstep(0.655f, 0.745f, y)); val x = sin(an) * q; if (x < -0.02f) continue; b(if (y < 0.50f) Bone.HIPS else Bone.CHEST, 0.018f, x, y, cos(an) * q * 0.93f - 0.01f, 0.066f, 0.062f, 0.066f) }
        arm(0.05f, 0.080f, 0.062f, 0.046f); leg(0.05f, 0.095f, 0.060f, 0.046f)
        grip[0] = 0.147f; grip[1] = 0.985f; paw.add(roll(Bone.ARM + 2, 0f, 0.540f, 0.657f, 0.045f, 0.610f, 0.6365f, 0.066f, 0.050f, 0.056f)); paw.add(ball(Bone.ARM + 2, 0.015f, 0.638f, 0.647f, 0.098f, 0.034f, 0.046f, 0.040f)); paw.add(ball(Bone.ARM + 2, 0.015f, 0.637f, 0.600f, 0.070f, 0.036f, 0.042f, 0.044f)); foot.add(roll(Bone.LEG + 2, 0f, 0.145f, 0.110f, 0f, 0.145f, 0.050f, 0.012f, 0.050f, 0.058f)); foot.add(ball(Bone.LEG + 2, 0.02f, 0.120f, 0.036f, 0.050f, 0.034f, 0.036f, 0.055f)); foot.add(ball(Bone.LEG + 2, 0.02f, 0.172f, 0.036f, 0.050f, 0.034f, 0.036f, 0.055f))
        tail(0f, .42f, -.24f, 0f, .41f, -.27f, 0f, .39f, -.30f, 0f, .37f, -.33f); b(Bone.TAIL + 1, 0.03f, 0f, 0.400f, -0.300f, 0.070f, 0.085f, 0.070f)
        h(0f, 0f, 1.050f, -0.01f, 0.180f, 0.180f, 0.185f); h(0.07f, 0f, 0.990f, 0.130f, 0.100f, 0.100f, 0.135f); h(0.05f, 0f, 0.955f, 0.205f, 0.074f, 0.064f, 0.075f); h(0.05f, 0f, 0.915f, 0.160f, 0.062f, 0.040f, 0.085f)
        for (i in 0 until 26) { val t = (i + 0.5f) / 26f; val an = i * 2.39996f; val el = 0.20f + 1.25f * t; val x = cos(an) * cos(el) * 0.165f; if (x < -0.02f) continue; h(0.014f, x, 1.080f + sin(el) * 0.150f, -0.045f + sin(an) * cos(el) * 0.155f, 0.060f, 0.056f, 0.060f) }
        eyes(0.104f, 1.030f, 0.128f, 0.056f, 0.62f, 0.18f, 0.66f, 0.42f, 0x7A5A2A); snout(0.975f, 0.272f, 0.028f, 0.018f, 0.016f, 0xB98078); lips(0.925f, 0.14f, 0.50f, 0.022f, 0.040f, 0.0028f); brows(0.100f, 1.108f, 0.028f, 0.007f)
        ears.add(Ear(floatArrayOf(0.170f, 1.070f, 0.0f), floatArrayOf(0.350f, 1.005f, 0.03f), 0.052f, 0.030f, floatArrayOf(0.1f, 0.25f, 1f), 0.45f))
        crown = 1.290f; crownZ = -0.03f; girth = 0.205f; scarfY = 0.845f; scale = 1.12f; fine = 7f
        paint = { val skin = FloatArray(3) { main[it] + (pale[it] * 0.85f - main[it]) * 0.18f }; val fleece = FloatArray(3) { 0.80f * floatArrayOf(0.955f, 0.915f, 0.835f)[it] + 0.20f * pale[it] }; set(fleece); val curl = SN.fbm3(x * 17f + 2f, y * 17f, z * 17f + 6f, 2, 23)
            fun wool() { set(fleece); mix(main, 0.10f); dark(0.16f * soft(0.55f, 0.36f, curl)); len = 0.010f + 0.006f * curl }
            when { face(this) -> { val m = soft(1.05f, 0.92f, far(0f, 0.985f, 0.17f, 0.150f, 0.150f, 0.135f)); wool(); if (m > 0f) { mix(skin, m); len += (0.007f - len) * m } }
                ear(this) -> { set(skin); len = 0.012f; if (u > 0f) mix(rgb(0xD99A88), 0.6f * soft(0.95f, 0.6f, u)) }
                arms(this) -> { val yo = 0.755f - 0.5f * (ax - 0.195f) + 0.866f * (y - 0.755f); val xo = 0.195f + 0.866f * (ax - 0.195f) + 0.5f * (y - 0.755f); val m = soft(0.60f, 0.54f, yo); wool(); mix(skin, m); len += (0.010f - len) * m; mix(rgb(0x4A3A32), soft(0.485f, 0.455f, yo - 0.45f * (xo - 0.50f))); if (yo < 0.47f) len = 0f }
                legs(this) -> { val m = soft(0.24f, 0.19f, y); wool(); mix(skin, m); len += (0.010f - len) * m; mix(rgb(0x4A3A32), soft(0.080f, 0.065f, y)); if (y < 0.075f) len = 0f }
                else -> wool() }
            finish(a, this) } }

    /** Le chat sauvage : rayures, favoris, oreilles à pinceaux, longue queue annelée. */
    private fun cat(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        limbs(floatArrayOf(0.155f, 0.775f, 0f, 0.330f, 0.625f, 0f, 0.480f, 0.475f, 0.05f), floatArrayOf(0.130f, 0.360f, 0f, 0.170f, 0.215f, 0.04f, 0.168f, 0.075f, 0f)); waist = 0.49f; put(neck, 0f, 0.890f, 0f)
        b(Bone.HIPS, 0f, 0f, 0.385f, -0.01f, 0.205f, 0.200f, 0.195f); b(Bone.CHEST, 0.16f, 0f, 0.645f, 0f, 0.185f, 0.200f, 0.165f); b(Bone.CHEST, 0.10f, 0f, 0.830f, 0f, 0.130f, 0.105f, 0.120f)
        arm(0.07f, 0.078f, 0.064f, 0.058f); leg(0.09f, 0.125f, 0.088f, 0.070f); fist(0.072f, 4, 0f); sole(0.074f, 0.048f, 0.150f, 4, 0f)
        tail(0f, .36f, -.18f, 0f, .26f, -.40f, 0f, .32f, -.62f, 0f, .56f, -.74f); brush(floatArrayOf(0.052f, 0.056f, 0.060f, 0.062f, 0.046f), 0f, 0.82f, -0.72f, 0.05f)
        h(0f, 0f, 1.090f, 0f, 0.215f, 0.185f, 0.195f); h(0.07f, 0.125f, 1.015f, 0.040f, 0.120f, 0.095f, 0.110f); h(0.05f, 0f, 1.025f, 0.165f, 0.080f, 0.062f, 0.080f); h(0.03f, 0.038f, 1.008f, 0.205f, 0.050f, 0.042f, 0.044f); h(0.04f, 0f, 0.972f, 0.165f, 0.056f, 0.036f, 0.066f)
        eyes(0.100f, 1.105f, 0.130f, 0.066f, 0.42f, 0.10f, 0.68f, 0.34f, 0x8FA83A); snout(1.045f, 0.244f, 0.026f, 0.018f, 0.016f, 0xB9716A); lips(0.985f, 0.12f, 0.58f, 0.024f, 0.044f, 0.0030f); brows(0.100f, 1.195f, 0.036f, 0.008f)
        ears.add(Ear(floatArrayOf(0.130f, 1.225f, -0.01f), floatArrayOf(0.215f, 1.430f, -0.04f), 0.078f, 0.040f, floatArrayOf(0.35f, 0f, 1f), 0.22f))
        crown = 1.268f; girth = 0.200f; scarfY = 0.870f; scarfDrop = 0.05f; scale = 1.08f; fine = 12f
        paint = { set(main); len = 0.034f; val wob = SN.fbm3(x * 5f, y * 5f, z * 5f + 3f, 2, 31) * 5f; fun bar(q: Float, k: Float) { dark(k * soft(0.35f, 0.75f, sin(q + wob))) }
            when { face(this) -> { if (y > 1.10f) { if (z > -0.05f) dark(0.58f * soft(0.3f, 0.7f, cos(ax * 78f)) * soft(1.15f, 1.20f, y)) else bar(y * 46f, 0.5f) } else if (ax > 0.12f) bar(y * 62f - z * 14f, 0.5f)
                        mix(pale, soft(1.2f, 0.85f, far(0f, 0.990f, 0.19f, 0.105f, 0.066f, 0.12f))); mix(pale, 0.75f * soft(1.55f, 1.15f, far(eye[0], eye[1], eye[2]) / eye[3])); len = 0.028f + 0.040f * soft(0.13f, 0.20f, ax) * soft(1.09f, 1.00f, y); len *= 1f - 0.84f * soft(1.4f, 0.8f, far(0f, 1.015f, 0.21f, 0.090f, 0.062f, 0.09f)) }
                ear(this) -> { len = 0.018f + 0.050f * soft(0.80f, 0.98f, v); dark(0.55f * soft(0.72f, 0.92f, v)); if (u > 0f) { mix(pale, 0.7f * soft(0.95f, 0.6f, u) * soft(0.85f, 0.6f, v)) } }
                s0(this) -> { bar(y * 20f - z * 30f, 0.62f); len = 0.050f; dark(0.6f * soft(0.72f, 0.80f, y)) }
                arms(this) -> { bar(ax * 40f - y * 40f, 0.55f); mix(pale, 0.5f * soft(0.52f, 0.46f, y)); len = 0.030f - 0.012f * soft(0.56f, 0.46f, y) }
                legs(this) -> { bar(y * 58f, 0.55f); mix(pale, 0.5f * soft(0.11f, 0.05f, y)); len = 0.030f - 0.014f * soft(0.16f, 0.06f, y) }
                else -> { bar(y * 44f + ax * 10f, 0.55f); mix(pale, 0.95f * soft(1.10f, 0.78f, far(0f, 0.56f, 0.18f, 0.135f, 0.34f, 0.17f))) } }
            finish(a, this) } }

    /** La loutre : un long corps souple, le poil ras et serré, de grosses joues à moustaches. */
    private fun otter(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        limbs(floatArrayOf(0.165f, 0.880f, 0f, 0.320f, 0.740f, 0.01f, 0.450f, 0.600f, 0.06f), floatArrayOf(0.130f, 0.265f, 0f, 0.165f, 0.165f, 0.04f, 0.168f, 0.062f, 0.01f)); waist = 0.52f; put(neck, 0f, 0.985f, 0f)
        b(Bone.HIPS, 0f, 0f, 0.370f, -0.01f, 0.225f, 0.235f, 0.215f); b(Bone.CHEST, 0.20f, 0f, 0.680f, 0f, 0.200f, 0.240f, 0.185f); b(Bone.CHEST, 0.14f, 0f, 0.920f, 0f, 0.160f, 0.130f, 0.150f)
        arm(0.07f, 0.076f, 0.062f, 0.054f); leg(0.09f, 0.120f, 0.085f, 0.066f); fist(0.066f, 4, 0f); sole(0.088f, 0.040f, 0.165f, 5, 0f, 0.16f)
        tail(0f, .24f, -.18f, 0f, .13f, -.36f, 0f, .09f, -.56f, 0f, .10f, -.76f); brush(floatArrayOf(0.110f, 0.090f, 0.070f, 0.050f, 0.028f), 0f, 0.16f, -0.94f, 0.07f)
        h(0f, 0f, 1.170f, 0f, 0.205f, 0.170f, 0.195f); h(0.08f, 0.115f, 1.110f, 0.040f, 0.115f, 0.095f, 0.115f); h(0.06f, 0f, 1.115f, 0.155f, 0.105f, 0.075f, 0.095f); h(0.03f, 0.052f, 1.098f, 0.205f, 0.066f, 0.054f, 0.052f); h(0.05f, 0f, 1.055f, 0.150f, 0.070f, 0.040f, 0.085f)
        eyes(0.105f, 1.195f, 0.135f, 0.052f, 0.46f, 0.12f, 0.68f, 0.48f, 0x2E1E14); snout(1.142f, 0.250f, 0.040f, 0.028f, 0.024f, 0x231A18); lips(1.068f, 0.12f, 0.78f, 0.032f, 0.044f, 0.0032f); brows(0.102f, 1.268f, 0.032f, 0.008f)
        ears.add(Ear(floatArrayOf(0.170f, 1.235f, -0.02f), floatArrayOf(0.220f, 1.290f, -0.03f), 0.038f, 0.018f, floatArrayOf(0.5f, 0f, 1f), 0.42f))
        crown = 1.332f; girth = 0.195f; scarfY = 0.965f; scarfDrop = 0.05f; scale = 1.04f; fine = 14f
        paint = { set(main); len = 0.020f
            when { face(this) -> { mix(pale, 0.90f * soft(1.25f, 0.85f, far(0f, 1.065f, 0.16f, 0.160f, 0.080f, 0.16f))); len = 0.017f * (1f - 0.70f * soft(1.4f, 0.8f, far(0f, 1.095f, 0.21f, 0.115f, 0.062f, 0.08f))); val q = far(0.060f, 1.092f, 0.246f, 0.034f, 0.026f, 0.05f); if (q < 1f && patch(this, 90f) > 0.60f) dark(0.5f) }
                ear(this) -> { len = 0.010f; dark(0.15f) }
                s0(this) -> { dark(0.20f); len = 0.020f }
                arms(this) -> { dark(0.22f * soft(0.72f, 0.60f, y)); len = 0.016f - 0.006f * soft(0.68f, 0.58f, y) }
                legs(this) -> { dark(0.28f * soft(0.16f, 0.06f, y)); len = 0.016f - 0.008f * soft(0.14f, 0.05f, y) }
                else -> { mix(pale, 0.80f * soft(1.12f, 0.74f, far(0f, 0.68f, 0.16f, 0.150f, 0.42f, 0.18f))); len = 0.022f } }
            finish(a, this) } }

    /** Le renard : museau fin, grandes oreilles aux pointes sombres, bas noirs, une étoile claire au front. */
    private fun fox(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        limbs(floatArrayOf(0.150f, 0.800f, 0f, 0.325f, 0.645f, 0f, 0.480f, 0.490f, 0.05f), floatArrayOf(0.130f, 0.380f, 0f, 0.165f, 0.225f, 0.045f, 0.162f, 0.075f, 0f)); waist = 0.51f; put(neck, 0f, 0.915f, 0f)
        b(Bone.HIPS, 0f, 0f, 0.400f, -0.01f, 0.190f, 0.200f, 0.185f); b(Bone.CHEST, 0.16f, 0f, 0.665f, 0f, 0.180f, 0.205f, 0.165f); b(Bone.CHEST, 0.10f, 0f, 0.855f, 0f, 0.130f, 0.110f, 0.125f)
        arm(0.07f, 0.072f, 0.058f, 0.052f); leg(0.09f, 0.120f, 0.080f, 0.058f); fist(0.066f, 4, 0.10f); sole(0.066f, 0.046f, 0.160f, 4, 0.012f)
        tail(0f, .38f, -.17f, 0f, .29f, -.36f, 0f, .32f, -.58f, 0f, .52f, -.74f); brush(floatArrayOf(0.055f, 0.100f, 0.135f, 0.125f, 0.035f), 0f, 0.80f, -0.82f, 0.07f)
        h(0f, 0f, 1.110f, -0.01f, 0.205f, 0.180f, 0.190f); h(0.08f, 0.115f, 1.040f, 0.035f, 0.125f, 0.095f, 0.115f); h(0.07f, 0f, 1.040f, 0.175f, 0.068f, 0.058f, 0.130f); h(0.05f, 0f, 1.045f, 0.275f, 0.038f, 0.036f, 0.070f); h(0.05f, 0f, 0.998f, 0.170f, 0.052f, 0.034f, 0.105f)
        eyes(0.098f, 1.125f, 0.132f, 0.062f, 0.44f, 0.12f, 0.64f, 0.38f, 0xA8702A); snout(1.066f, 0.346f, 0.030f, 0.024f, 0.022f, 0x1D1614); lips(1.010f, 0.13f, 0.52f, 0.030f, 0.044f, 0.0030f); brows(0.098f, 1.210f, 0.034f, 0.008f)
        ears.add(Ear(floatArrayOf(0.120f, 1.245f, -0.02f), floatArrayOf(0.215f, 1.520f, -0.06f), 0.085f, 0.045f, floatArrayOf(0.35f, 0f, 1f), 0.24f))
        crown = 1.284f; crownZ = -0.01f; girth = 0.190f; scarfY = 0.892f; scarfDrop = 0.05f; scale = 1.06f; fine = 11.5f
        paint = { set(main); len = 0.036f; val sock = floatArrayOf(0.17f, 0.12f, 0.11f)
            when { face(this) -> { mix(pale, 0.96f * soft(1.12f, 0.88f, far(0.075f, 0.985f, 0.13f, 0.135f, 0.070f, 0.20f)))
                        // l'étoile, au milieu du front
                        if (z > 0.05f) { val sx = x / 0.050f; val sy = (y - 1.205f) / 0.055f; val rr = sqrt(sx * sx + sy * sy); val an = atan2(sx, sy); val e = 0.62f + 0.38f * cos(5f * an); if (rr < e) mix(pale, soft(1f, 0.8f, rr / e)) }
                        len = 0.028f + 0.036f * soft(0.13f, 0.20f, ax) * soft(1.10f, 1.00f, y); len *= 1f - 0.86f * soft(1.35f, 0.8f, far(0f, 1.030f, 0.26f, 0.070f, 0.066f, 0.14f)) }
                ear(this) -> { len = 0.022f; mix(sock, 0.9f * soft(0.62f, 0.78f, v)); if (u > 0f) mix(pale, 0.8f * soft(0.95f, 0.6f, u) * soft(0.80f, 0.60f, v)) }
                s0(this) -> { len = 0.080f; dark(0.12f * soft(0.6f, 0.35f, patch(this, 5f))); mix(pale, soft(0.70f, 0.78f, y + 0.02f * sin(ax * 60f))) }
                arms(this) -> { mix(sock, 0.92f * soft(0.66f, 0.58f, y)); len = 0.028f - 0.012f * soft(0.58f, 0.48f, y) }
                legs(this) -> { mix(sock, 0.92f * soft(0.22f, 0.15f, y)); len = 0.030f - 0.018f * soft(0.18f, 0.06f, y) }
                else -> { mix(pale, 0.96f * soft(1.12f, 0.80f, far(0f, 0.64f, 0.17f, 0.125f, 0.36f, 0.17f))); len = 0.036f + 0.016f * soft(0.70f, 0.85f, y) } }
            finish(a, this) } }


    /** Le yéti du lancer, descendu de sa montagne : une masse de neige, la tête posée sur les épaules, un masque gris-bleu tout lisse, des pieds énormes. */
    private fun yeti(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        val snow = rgb(0xF4F6FA); val mask = rgb(0x8496B6); val palm = rgb(0x7587A8); val shade = rgb(0xB4C3DC); for (i in 0..2) snow[i] += (main[i] - snow[i]) * 0.13f      // le pelage choisi ne fait que nuancer sa neige
        limbs(floatArrayOf(0.290f, 0.860f, -0.01f, 0.540f, 0.665f, 0f, 0.735f, 0.470f, 0.06f), floatArrayOf(0.195f, 0.340f, 0f, 0.215f, 0.205f, 0.03f, 0.225f, 0.090f, 0.01f)); waist = 0.56f; put(neck, 0f, 1.000f, 0f)
        b(Bone.HIPS, 0f, 0f, 0.490f, -0.01f, 0.435f, 0.360f, 0.385f); b(Bone.CHEST, 0.20f, 0f, 0.790f, 0f, 0.360f, 0.290f, 0.310f); b(Bone.CHEST, 0.14f, 0f, 0.950f, -0.01f, 0.270f, 0.150f, 0.230f)
        arm(0.12f, 0.150f, 0.138f, 0.108f); leg(0.12f, 0.195f, 0.165f, 0.145f); fist(0.112f, 3, 0f); sole(0.150f, 0.082f, 0.190f, 3, 0f)
        for (i in -1..1) claws.add(floatArrayOf(0.250f + i * 0.082f, 0.058f, 0.236f - abs(i) * 0.024f, 0.252f + i * 0.086f, 0.046f, 0.306f - abs(i) * 0.030f, 0.042f, Bone.LEG + 2f))
        tail(0f, .42f, -.28f, 0f, .41f, -.29f, 0f, .40f, -.30f, 0f, .39f, -.31f)
        // tête : une boule de fourrure et sa houppe, le masque bombé, la barbe dessous
        h(0f, 0f, 1.225f, 0f, 0.342f, 0.300f, 0.295f); h(0.07f, 0f, 1.500f, -0.02f, 0.070f, 0.056f, 0.070f); h(0.035f, 0f, 1.205f, 0.215f, 0.225f, 0.160f, 0.130f); h(0.06f, 0f, 1.050f, 0.170f, 0.200f, 0.100f, 0.150f)
        eyes(0.096f, 1.232f, 0.310f, 0.058f, 0.26f, 0.06f, 0.50f, 0.36f, 0x2C3346); snout(1.172f, 0.350f, 0.036f, 0.025f, 0.026f, 0x3A4256); lips(1.108f, 0.17f, 0.55f, 0.030f, 0.046f, 0.0036f); brows(0.100f, 1.318f, 0.038f, 0.011f)
        ears.add(Ear(floatArrayOf(0.300f, 1.225f, 0.02f), floatArrayOf(0.432f, 1.275f, 0.01f), 0.075f, 0.034f, floatArrayOf(0.30f, 0f, 1f), 0.45f))
        crown = 1.540f; crownZ = -0.01f; girth = 0.285f; scarfY = 0.985f; scarfDrop = 0.075f; scale = 1.08f; fine = 10.5f
        paint = { set(snow); val tuft = patch(this, 7f); mix(shade, 0.55f * soft(0.56f, 0.34f, tuft)); len = 0.070f + 0.050f * tuft; if (bone <= Bone.CHEST || arms(this) && y > 0.80f) len *= 0.18f + 0.82f * soft(0.06f, 0.17f, abs(y - ringY(atan2(x, z + 0.01f))))
            when { face(this) -> { val d = far(0f, 1.205f, 0.30f, 0.232f, 0.165f, 0.22f); val m = if (z > 0.12f) soft(1.03f, 0.95f, d) else 0f; mix(mask, m); mix(rgb(0xF2A9B8), 0.62f * m * soft(1f, 0.35f, far(0.158f, 1.150f, 0.300f, 0.050f, 0.036f, 0.08f)))
                        len = 0.066f + 0.020f * soft(1.12f, 1.02f, y); if (z > 0.12f) len *= soft(0.98f, 1.22f, d) }
                ear(this) -> { mix(mask, 0.85f); len = 0.012f; if (u > 0f) mix(rgb(0xD9A6B4), 0.9f * soft(0.95f, 0.55f, u)) }
                bone == Bone.ARM + 2 || bone == Bone.ARM + 5 -> { val k = soft(0.606f, 0.592f, y); mix(palm, k); len = if (k > 0.3f) 0f else 0.050f }
                arms(this) -> { len *= 0.30f + 0.62f * soft(0.55f, 0.70f, y) }
                legs(this) -> { len = (0.070f - 0.030f * soft(0.16f, 0.06f, y)) * soft(0.250f, 0.160f, z); dark(0.10f * soft(0.20f, 0.04f, y)) }
                else -> {} }
            finish(a, this) } }

    /** Boumbo, l'ours : une masse, un petit front, un museau clair, des bras lourds. */
    private fun bear(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        put(shoulder, 0.225f, 0.935f, -0.01f); put(elbow, 0.460f, 0.720f, 0.0f); put(hand, 0.660f, 0.515f, 0.06f); put(hip, 0.175f, 0.36f, 0f); put(knee, 0.215f, 0.215f, 0.03f); put(ankle, 0.225f, 0.085f, 0.01f)
        waist = 0.52f; put(neck, 0f, 1.06f, 0.0f)
        b(Bone.HIPS, 0f, 0f, 0.43f, -0.015f, 0.345f, 0.305f, 0.315f); b(Bone.HIPS, 0.16f, 0f, 0.50f, 0.09f, 0.285f, 0.275f, 0.265f); b(Bone.CHEST, 0.18f, 0f, 0.78f, -0.01f, 0.300f, 0.27f, 0.262f); b(Bone.CHEST, 0.14f, 0f, 0.97f, -0.02f, 0.225f, 0.165f, 0.195f)
        fine = 10.5f; arm(0.10f, 0.128f, 0.112f, 0.090f); leg(0.12f, 0.175f, 0.135f, 0.118f); fist(0.102f, 4, 0.20f); sole(0.118f, 0.068f, 0.175f, 5, 0.030f)
        for (i in 0..3) { tail[i * 3] = 0f; tail[i * 3 + 1] = 0.42f - i * 0.012f; tail[i * 3 + 2] = -0.29f - i * 0.028f }; b(Bone.TAIL + 1, 0.05f, 0f, 0.41f, -0.345f, 0.075f, 0.075f, 0.075f, 0f, -0.4f, -1f)
        // tête : crâne large, joues, front, museau long
        h(0f, 0f, 1.255f, 0.0f, 0.255f, 0.205f, 0.235f); h(0.09f, 0.140f, 1.180f, 0.050f, 0.140f, 0.125f, 0.145f); h(0.06f, 0f, 1.185f, 0.225f, 0.138f, 0.104f, 0.160f); h(0.05f, 0.050f, 1.160f, 0.270f, 0.080f, 0.066f, 0.090f); h(0.05f, 0f, 1.125f, 0.205f, 0.096f, 0.058f, 0.130f); h(0.07f, 0.092f, 1.340f, 0.150f, 0.075f, 0.038f, 0.060f); h(0.08f, 0f, 1.09f, -0.01f, 0.17f, 0.12f, 0.16f)
        eye.let { it[0] = 0.108f; it[1] = 1.292f; it[2] = 0.164f; it[3] = 0.060f }; look[0] = 0.36f; irisCol = rgb(0x5A3216); iris = 0.60f; pupil = 0.40f
        nose[0] = 1.232f; nose[1] = 0.378f; nose[2] = 0.050f; nose[3] = 0.036f; nose[4] = 0.034f
        mouth[0] = 1.128f; mouth[1] = 0.19f; mouth[2] = 1.02f; mouth[3] = 0.066f; gape[0] = 0.052f; gape[1] = 0.0036f
        brow.let { it[0] = 0.112f; it[1] = 1.400f; it[2] = 0.040f; it[3] = 0.013f }
        ears.add(Ear(floatArrayOf(0.170f, 1.385f, -0.01f), floatArrayOf(0.245f, 1.500f, -0.02f), 0.072f, 0.035f, floatArrayOf(0.35f, 0f, 1f), 0.42f))
        crown = 1.452f; girth = 0.230f; scarfY = 1.045f; scale = 1.02f
        paint = {
            set(main); val belly = soft(1.05f, 0.62f, far(0f, 0.60f, 0.24f, 0.30f, 0.38f, 0.30f)); len = 0.074f
            when {
                bone == Bone.HEAD || bone == Bone.JAW -> { val m = soft(1.20f, 0.88f, far(0f, 1.172f, 0.27f, 0.155f, 0.122f, 0.17f)); mix(pale, m); mix(pale, 0.30f * soft(1.75f, 1.15f, far(eye[0], eye[1], eye[2]) / eye[3])); len = 0.040f + 0.022f * soft(0.10f, 0.20f, ax) * soft(1.30f, 1.15f, y); len *= 1f - 0.86f * soft(1.45f, 0.85f, far(0f, 1.182f, 0.27f, 0.125f, 0.112f, 0.17f)); if (z > 0.33f) len *= 0.4f }
                bone >= Bone.EAR && bone < Bone.ARM -> { len = 0.030f; if (u > 0f) { mix(pale, 0.55f * soft(1f, 0.5f, u)); dark(0.25f * soft(0.9f, 0.3f, u)); len = 0.018f } }
                bone in Bone.ARM..Bone.ARM + 7 -> { dark(0.30f * soft(0.72f, 0.55f, y)); len = 0.052f - 0.026f * soft(0.60f, 0.52f, y) }
                bone >= Bone.LEG && bone < Bone.TAIL -> { dark(0.30f * soft(0.28f, 0.08f, y)); len = 0.046f - 0.026f * soft(0.16f, 0.07f, y) }
                else -> { mix(pale, 0.62f * belly); len = 0.074f - 0.016f * belly }
            }
            finish(a, this)
        }
    }

    /** Lilou, la lapine : fine, longues oreilles, gros yeux, ventre crème. */
    private fun rabbit(a: Anatomy, main: FloatArray, pale: FloatArray) = with(a) {
        val rose = rgb(0xD98F80)
        put(shoulder, 0.125f, 0.720f, 0f); put(elbow, 0.290f, 0.585f, 0.0f); put(hand, 0.425f, 0.445f, 0.05f); put(hip, 0.115f, 0.33f, 0f); put(knee, 0.150f, 0.185f, 0.045f); put(ankle, 0.150f, 0.065f, -0.005f)
        waist = 0.46f; put(neck, 0f, 0.835f, 0.0f)
        b(Bone.HIPS, 0f, 0f, 0.345f, -0.02f, 0.185f, 0.190f, 0.180f); b(Bone.CHEST, 0.16f, 0f, 0.585f, 0.0f, 0.148f, 0.180f, 0.135f); b(Bone.CHEST, 0.10f, 0f, 0.765f, 0f, 0.092f, 0.10f, 0.090f)
        arm(0.06f, 0.062f, 0.050f, 0.044f); leg(0.09f, 0.118f, 0.080f, 0.056f); fist(0.058f, 3, 0f); sole(0.060f, 0.042f, 0.205f, 3, 0f, 0.10f)
        for (i in 0..3) { tail[i * 3] = 0f; tail[i * 3 + 1] = 0.33f + i * 0.015f; tail[i * 3 + 2] = -0.18f - i * 0.03f }; b(Bone.TAIL + 1, 0.02f, 0f, 0.355f, -0.245f, 0.072f, 0.075f, 0.068f, 0f, 0.5f, -1f)
        h(0f, 0f, 1.025f, -0.010f, 0.182f, 0.165f, 0.180f); h(0.06f, 0.100f, 0.935f, 0.060f, 0.108f, 0.084f, 0.110f); h(0.05f, 0f, 0.950f, 0.170f, 0.082f, 0.066f, 0.096f); h(0.025f, 0.036f, 0.930f, 0.232f, 0.046f, 0.038f, 0.040f); h(0.05f, 0.108f, 1.098f, 0.078f, 0.060f, 0.034f, 0.052f)
        eye.let { it[0] = 0.106f; it[1] = 1.030f; it[2] = 0.106f; it[3] = 0.066f }; look[0] = 0.50f; look[3] = 0.12f; irisCol = rgb(0x4A3020); iris = 0.60f; pupil = 0.42f
        nose[0] = 0.978f; nose[1] = 0.262f; nose[2] = 0.026f; nose[3] = 0.018f; nose[4] = 0.017f; noseCol = rgb(0xC77F78)
        mouth[0] = 0.908f; mouth[1] = 0.13f; mouth[2] = 0.56f; mouth[3] = 0.030f; gape[0] = 0.046f; gape[1] = 0.0028f
        brow.let { it[0] = 0.110f; it[1] = 1.132f; it[2] = 0.028f; it[3] = 0.008f }
        ears.add(Ear(floatArrayOf(0.074f, 1.145f, -0.035f), floatArrayOf(0.270f, 1.560f, -0.17f), 0.078f, 0.055f, floatArrayOf(0.35f, 0.15f, 1f), 0.72f))
        crown = 1.190f; crownZ = -0.01f; girth = 0.170f; scarfY = 0.800f; scarfDrop = 0.045f; scale = 1.04f; fine = 13f
        paint = {
            set(main); val belly = soft(1.10f, 0.72f, far(0f, 0.52f, 0.16f, 0.140f, 0.30f, 0.17f)); len = 0.036f
            when {
                bone == Bone.HEAD || bone == Bone.JAW -> { mix(pale, 0.85f * soft(1.25f, 0.85f, far(0f, 0.935f, 0.18f, 0.10f, 0.066f, 0.13f))); mix(pale, 0.35f * soft(1.75f, 1.2f, far(eye[0], eye[1], eye[2]) / eye[3])); mix(rose, 0.18f * soft(1f, 0.3f, far(0.13f, 0.965f, 0.12f, 0.06f, 0.05f, 0.08f))); len = 0.028f * (1f - 0.55f * soft(1.75f, 1.15f, far(eye[0], eye[1], eye[2]) / eye[3])) * (1f - 0.84f * soft(1.45f, 0.8f, far(0f, 0.948f, 0.19f, 0.085f, 0.062f, 0.10f))) }
                bone >= Bone.EAR && bone < Bone.ARM -> { len = 0.018f; if (u > 0f) { mix(rose, 0.95f * soft(0.98f, 0.70f, u)); mix(rgb(0xF0B8A4), 0.35f * soft(0.55f, 0.1f, u)); len = 0.018f * soft(0.62f, 0.95f, u) } }
                bone in Bone.ARM..Bone.ARM + 7 -> { mix(pale, 0.35f * soft(0.50f, 0.42f, y)); len = 0.026f - 0.012f * soft(0.50f, 0.43f, y) }
                bone >= Bone.LEG && bone < Bone.TAIL -> { mix(pale, 0.30f * soft(0.12f, 0.04f, y)); len = 0.034f - 0.020f * soft(0.20f, 0.07f, y) }
                bone >= Bone.TAIL -> { set(floatArrayOf(0.97f, 0.95f, 0.92f)); len = 0.070f }
                else -> { mix(pale, belly); len = 0.036f + 0.010f * belly }
            }
            finish(a, this)
        }
    }
}
