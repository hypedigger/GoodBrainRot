package com.goodbrainrot.app.ui.dragon

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Le dragon : sa peau vient de scripts/make_dragon_model.py ; ici, ses os et la façon dont il vole. Rien n'est enregistré : les
// battements, le vol plané, les virages, la queue qui suit avec retard et le regard sont calculés à chaque image.
// ===========================================================================
internal class Beast(file: ByteBuffer) {
    val verts: Int; val count: Int; val bones: Int; val parts: IntArray; val scale: Float; val parent: IntArray; val joint: FloatArray; val data: ByteBuffer; val index: ByteBuffer; val wide: Boolean
    init {
        val b = file.order(ByteOrder.LITTLE_ENDIAN); b.position(0); verts = b.int; count = b.int; bones = b.int; val p = b.int; scale = b.float; parts = IntArray(p) { b.int }; parent = IntArray(bones) { b.int }; joint = FloatArray(bones * 3) { b.float }; wide = verts > 65535
        fun cut(n: Int): ByteBuffer { val s = b.duplicate(); s.limit(b.position() + n); val d = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder()); d.put(s).position(0); b.position(b.position() + n); return d }
        data = cut(verts * STRIDE); index = cut(count * (if (wide) 4 else 2))
    }
    companion object { const val STRIDE = 24 }
}

/** Les os, dans l'ordre du fichier ; ceux du côté gauche viennent [PER] plus loin. */
internal object B {
    const val CHEST = 0; const val HIPS = 1; const val NECK = 2; const val HEAD = 7; const val JAW = 8; const val TAIL = 9; const val SIDE = 18; const val PER = 18; const val COUNT = 61
    /** L'enfant : buste, tête, bras droit, bras gauche, et l'écharpe en trois morceaux. */
    const val KID = 54; const val K_HEAD = 55; const val K_ARM = 56; const val SCARF = 58
    const val ARM = 0; const val FORE = 1; const val HAND = 2; const val FING = 3; const val F_UP = 11; const val F_LOW = 12; const val F_PAW = 13; const val H_UP = 14; const val H_LOW = 15; const val H_PAW = 16; const val EAR = 17
}

/** Un squelette posé dans le monde : trois lignes de matrice par os, prêtes pour la carte graphique. */
internal class Bones(val m: Beast) {
    val n = m.bones; val q = FloatArray(n * 4); private val w = FloatArray(n * 4); private val at = FloatArray(n * 3); val out = FloatArray(n * 12); private val t = FloatArray(3); private val a = FloatArray(4)
    fun rest() { for (i in 0 until n) { q[i * 4] = 0f; q[i * 4 + 1] = 0f; q[i * 4 + 2] = 0f; q[i * 4 + 3] = 1f } }
    /** Tourne l'os [b] (après ce qui est déjà posé) autour d'un axe du corps. */
    fun turn(b: Int, x: Float, y: Float, z: Float, r: Float) { if (r == 0f) return; Q.axis(x, y, z, r, a); Q.mul(a, 0, q, b * 4, q, b * 4) }
    /** Pose tout, la racine en ([x], [y], [z]) tournée par [rq], à l'échelle [s]. */
    fun solve(x: Float, y: Float, z: Float, rq: FloatArray, s: Float) {
        val j = m.joint
        for (i in 0 until n) {
            val p = m.parent[i]; val pj = p * 3
            if (p < 0) { Q.mul(rq, 0, q, i * 4, w, i * 4); Q.rot(rq, 0, j[i * 3] * s, j[i * 3 + 1] * s, j[i * 3 + 2] * s, t, 0); at[i * 3] = x + t[0]; at[i * 3 + 1] = y + t[1]; at[i * 3 + 2] = z + t[2] }
            else { Q.mul(w, p * 4, q, i * 4, w, i * 4); Q.rot(w, p * 4, (j[i * 3] - j[pj]) * s, (j[i * 3 + 1] - j[pj + 1]) * s, (j[i * 3 + 2] - j[pj + 2]) * s, t, 0); for (k in 0..2) at[i * 3 + k] = at[pj + k] + t[k] }
            val o = i * 4; val qx = w[o]; val qy = w[o + 1]; val qz = w[o + 2]; val qw = w[o + 3]; val r = i * 12
            val m00 = (1f - 2f * (qy * qy + qz * qz)) * s; val m01 = 2f * (qx * qy - qz * qw) * s; val m02 = 2f * (qx * qz + qy * qw) * s; val m10 = 2f * (qx * qy + qz * qw) * s; val m11 = (1f - 2f * (qx * qx + qz * qz)) * s; val m12 = 2f * (qy * qz - qx * qw) * s; val m20 = 2f * (qx * qz - qy * qw) * s; val m21 = 2f * (qy * qz + qx * qw) * s; val m22 = (1f - 2f * (qx * qx + qy * qy)) * s
            val jx = j[i * 3]; val jy = j[i * 3 + 1]; val jz = j[i * 3 + 2]
            out[r] = m00; out[r + 1] = m01; out[r + 2] = m02; out[r + 3] = at[i * 3] - (m00 * jx + m01 * jy + m02 * jz); out[r + 4] = m10; out[r + 5] = m11; out[r + 6] = m12; out[r + 7] = at[i * 3 + 1] - (m10 * jx + m11 * jy + m12 * jz); out[r + 8] = m20; out[r + 9] = m21; out[r + 10] = m22; out[r + 11] = at[i * 3 + 2] - (m20 * jx + m21 * jy + m22 * jz)
        }
    }
    /** Où se trouve, dans le monde, le point (x, y, z) du modèle au repos porté par l'os [b]. */
    fun world(b: Int, x: Float, y: Float, z: Float, o: Vec): Vec { val r = b * 12; return o.set(out[r] * x + out[r + 1] * y + out[r + 2] * z + out[r + 3], out[r + 4] * x + out[r + 5] * y + out[r + 6] * z + out[r + 7], out[r + 8] * x + out[r + 9] * y + out[r + 10] * z + out[r + 11]) }
}

/** Les couleurs d'un dragon : dos, flancs, ventre, cornes, voile des ailes, iris, motif (force des taches, des rayures), éclat. */
internal class Hide(val back: FloatArray, val side: FloatArray, val belly: FloatArray, val horn: FloatArray, val skin: FloatArray, val iris: FloatArray, val cloak: FloatArray, val spots: Float, val bands: Float, val sheen: FloatArray, val glow: Float = 0f)
internal object Hides {
    val ALL: List<Hide> by lazy { listOf(
        Hide(lin(0x123A52), lin(0x1F7280), lin(0xE8C890), lin(0xC98F52), lin(0xF07A2C), lin(0xFFC23A), lin(0x9C2F24), 0.45f, 0.50f, lin(0x7FC8D8, 0.5f), 0f),
        Hide(lin(0x5E1C18), lin(0xA8402A), lin(0xF0C894), lin(0x4A3630), lin(0xF0A03A), lin(0xFFE05A), lin(0x2E5C86), 0.6f, 0.55f, lin(0xFFB070, 0.5f)),
        Hide(lin(0x5C86AE), lin(0xA9CBE2), lin(0xF4F6F4), lin(0x7E9CBC), lin(0x9AD0F0), lin(0x4FE0FF), lin(0x7A3E8C), 0.35f, 0.35f, lin(0xE8F6FF, 0.7f)),
        Hide(lin(0x16183A), lin(0x34386E), lin(0x9C94C8), lin(0xC8B8E0), lin(0x7C50C8), lin(0xC0F0FF), lin(0xC89034), 0.7f, 0.2f, lin(0x8890FF, 0.6f), 0.35f),
        Hide(lin(0x9A6A22), lin(0xE0B050), lin(0xFFF4DC), lin(0xF4EAD8), lin(0xFFD890), lin(0xFF8A3A), lin(0x3A6E5A), 0.30f, 0.40f, lin(0xFFF0C0, 0.8f))
    ) }
    /** Les deux rivaux : l'ivoire aux cornes d'or, le cuivre aux cornes de bélier. */
    val RIVALS: List<Hide> by lazy { listOf(
        Hide(lin(0xD9C9AE, 0.55f), lin(0xF4EBDD, 0.62f), lin(0xFFF6EA, 0.62f), lin(0xD09A40, 0.72f), lin(0xF2BDB6, 0.62f), lin(0x58B8F0), lin(0xF2BDB6, 0.62f), 0.25f, 0.25f, lin(0xFFF0E0, 0.5f)),
        Hide(lin(0x5A1C10), lin(0xA84A2E, 0.8f), lin(0xE0A070, 0.7f), lin(0x8A6A48, 0.8f), lin(0xBC4A30, 0.75f), lin(0xFFD040), lin(0xC4482A, 0.8f), 0.6f, 0.5f, lin(0xFFA070, 0.45f))
    ) }
    /** Le petit compagnon. */
    val PAL = Hide(lin(0x8C5A2A), lin(0xE0A860), lin(0xFFF2D8), lin(0xF0DCC0), lin(0xF6C878), lin(0x6FD0FF), lin(0x7A2622), 0.35f, 0.25f, lin(0xFFE8B0, 0.6f))
}

/** Ce que fait le corps : le jeu donne l'intention, le corps suit avec son poids. */
internal class Flight(val m: Beast) {
    val bones = Bones(m); val pos = Vec(); val rq = floatArrayOf(0f, 0f, 0f, 1f); var size = 1f
    // intentions
    /** Force du battement (0 : plané, 1 : montée), repli des ailes (0 à 1), souffle de feu, atterrissage. */
    var beat = 0f; var fold = 0f; var fire = 0f; var land = 0f
    var yaw = 0f; var pitch = 0f; var roll = 0f; var lookX = 0f; var lookY = 0f; var shake = 0f; var joy = 0f; /** Une culbute, un demi-tour sur place : tout le corps, d'un bloc. */ var spin = 0f; var about = 0f
    /** L'enfant lève les bras (un anneau), ou se retourne vers la gauche (-1) ou la droite (1) pour regarder ce qu'il vient d'allumer. */
    fun cheer(t: Float = 1.25f) { up = max(up, t) }
    fun turnBack(side: Float) { behind = 1.5f; behindSide = side }
    /** Un tour complet a été fait : le cap se compte à nouveau depuis zéro, sans que la queue le sente. */
    fun wrap(a: Float) { yaw += a; py += a }
    private var up = 0f; private var behind = 0f; private var behindSide = 1f; var arms = 0f; private set; var turn = 0f; private set; var lean = 0f; private set; private val sx = FloatArray(3); private val sy = FloatArray(3)
    // état
    var phase = 0f; private var amp = 0f; private var fo = 0f; private var jaw = 0f; private var la = 0f; var blink = 0f; private var blinkIn = 1.5f; private var clock = 0f; private var hx = 0f; private var hy = 0f
    private val tx = FloatArray(9); private val ty = FloatArray(9); private var py = 0f; private var pp = 0f; private var first = true
    /** Vrai une seule fois par battement, quand l'aile s'abat. */
    var stroke = false; private set
    /** Le regard suit la tête. */
    val gaze: Float get() = hx
    /** Pour le cavalier : force du battement en cours, et part du dragon déjà posée. */
    val push: Float get() = amp; val perch: Float get() = la
    var bob = 0f; private set

    fun step(dt: Float) {
        clock += dt; amp = approach(amp, beat, if (beat > amp) 7f else 2.6f, dt); fo = approach(fo, fold, 5f, dt); jaw = approach(jaw, fire, 12f, dt); la = approach(la, land, 2.5f, dt); hx = approach(hx, lookX, 5f, dt); hy = approach(hy, lookY, 5f, dt)
        val p0 = phase; phase += dt * TAU_F * mix(0.55f, 1.75f, amp); if (phase > TAU_F) phase -= TAU_F; stroke = p0 < 1.7f && phase >= 1.7f && amp > 0.25f
        blinkIn -= dt; if (blinkIn < 0f) blinkIn = 2.2f + 3f * chance((clock * 60f).toInt(), 9); blink = if (blinkIn < 0.16f) 1f - abs(blinkIn - 0.08f) / 0.08f else 0f
        if (first) { py = yaw; pp = pitch; first = false }
        // la queue : chaque anneau rattrape celui d'avant
        val vy = ((yaw - py) / max(dt, 1e-3f)).coerceIn(-2.5f, 2.5f); val vp = ((pitch - pp) / max(dt, 1e-3f)).coerceIn(-2.5f, 2.5f); py = yaw; pp = pitch
        for (i in 0 until 9) { val sx = if (i == 0) vy * 0.13f + roll * 0.05f else tx[i - 1]; val sy = if (i == 0) -vp * 0.11f - amp * 0.05f * cos(phase) else ty[i - 1]; tx[i] = approach(tx[i], sx, 9f, dt); ty[i] = approach(ty[i], sy, 9f, dt) }
        // l'enfant : bras levés, regard en arrière, et l'écharpe qui suit avec retard
        up = max(0f, up - dt); behind = max(0f, behind - dt); arms = approach(arms, if (up > 0f || joy > 0.9f) 1f else 0f, 9f, dt); turn = approach(turn, if (behind > 0f && up <= 0f) behindSide else 0f, 6f, dt); lean = approach(lean, fo * 0.8f + 0.5f * fire, 4f, dt)
        for (i in 0..2) { sx[i] = approach(sx[i], if (i == 0) vy * 0.30f + roll * 0.25f else sx[i - 1], 8f, dt); sy[i] = approach(sy[i], if (i == 0) -vp * 0.22f - amp * 0.10f * cos(phase) - la * 0.45f else sy[i - 1], 8f, dt) }
        pose()
    }

    private fun pose() {
        val b = bones; b.rest(); val s1 = sin(phase); val lag1 = sin(phase - 0.75f); val lag2 = sin(phase - 1.55f); val a = amp; val up = max(0f, cos(phase)) * a; val calm = 1f - a; val br = sin(clock * 1.5f)
        bob = -cos(phase - 0.3f) * 0.16f * a
        // corps : la poitrine se soulève quand l'aile s'abat
        b.turn(B.CHEST, 1f, 0f, 0f, 0.05f * lag1 * a - 0.10f * la); b.turn(B.HIPS, 1f, 0f, 0f, -0.07f * lag2 * a - 0.35f * la)
        for (i in 0..4) { val u = (i + 1) / 5f; b.turn(B.NECK + i, 1f, 0f, 0f, 0.03f * sin(phase - 0.5f - u) * a + 0.012f * sin(clock * 1.1f + i) + hy * 0.16f * u - 0.05f * fo + 0.05f * la + (if (i < 2) 0.05f else -0.05f) * joy); b.turn(B.NECK + i, 0f, 1f, 0f, -hx * 0.17f + 0.02f * sin(clock * 0.7f + i * 0.6f)) }
        b.turn(B.HEAD, 1f, 0f, 0f, -0.05f * s1 * a - 0.10f - hy * 0.10f + 0.14f * jaw + 0.06f * fo); b.turn(B.HEAD, 0f, 0f, 1f, -roll * 0.55f + 0.03f * sin(clock * 0.9f)); b.turn(B.HEAD, 0f, 1f, 0f, -hx * 0.20f)
        b.turn(B.JAW, 1f, 0f, 0f, -0.52f * jaw - 0.02f - 0.02f * br - 0.12f * joy)
        for (i in 0 until 9) { val u = i / 8f; b.turn(B.TAIL + i, 0f, 1f, 0f, tx[i] * (0.8f + u) + 0.035f * (0.5f + u) * sin(clock * 1.3f - i * 0.55f)); b.turn(B.TAIL + i, 1f, 0f, 0f, ty[i] * (0.8f + u) + 0.03f * (0.4f + u) * sin(clock * 1.7f - i * 0.6f) + 0.05f * a * sin(phase - 1.1f - i * 0.45f) - 0.05f * la) }
        for (k in 0..1) {
            val g = if (k == 0) 1f else -1f; val o = B.SIDE + k * B.PER; val bank = roll * g * 0.12f
            // bras : grand battement ; l'aile se replie en remontant, s'étale en descendant
            val lift = 0.10f + 0.05f * br * calm + s1 * a * 0.78f - 0.22f * a * 0.4f + bank - fo * 0.10f + la * 0.45f; val f = fo * 0.95f + up * 0.42f
            b.turn(o + B.ARM, 0f, 0f, 1f, g * lift); b.turn(o + B.ARM, 0f, 1f, 0f, -g * (0.38f * f - 0.10f * a * lag1)); b.turn(o + B.ARM, 1f, 0f, 0f, -0.16f * cos(phase) * a - 0.05f)
            b.turn(o + B.FORE, 0f, 0f, 1f, g * (lag1 * a * 0.42f - 0.10f - 0.10f * up)); b.turn(o + B.FORE, 0f, 1f, 0f, g * (0.75f * f)); b.turn(o + B.HAND, 0f, 0f, 1f, g * (lag2 * a * 0.34f + 0.02f)); b.turn(o + B.HAND, 0f, 1f, 0f, -g * 1.05f * f)
            for (j in 0..3) {
                val flex = lag2 * a * (0.16f + 0.05f * j) + 0.02f * sin(clock * 3.1f + j * 1.3f + k) * (0.5f + fo); val shut = f * (0.10f + 0.16f * j)
                b.turn(o + B.FING + j * 2, 0f, 0f, 1f, g * flex * 0.5f); b.turn(o + B.FING + j * 2, 0f, 1f, 0f, g * shut); b.turn(o + B.FING + j * 2 + 1, 0f, 0f, 1f, g * (flex - 0.05f)); b.turn(o + B.FING + j * 2 + 1, 1f, 0f, 0f, -flex * 0.35f * (j / 3f))
            }
            val sw = 0.05f * sin(phase - 1.2f + k) * a + 0.03f * sin(clock * 1.2f + k)
            b.turn(o + B.F_UP, 1f, 0f, 0f, sw - 0.5f * la); b.turn(o + B.F_LOW, 1f, 0f, 0f, sw * 0.8f + 0.6f * la); b.turn(o + B.F_PAW, 1f, 0f, 0f, sw + 0.3f * la)
            b.turn(o + B.H_UP, 1f, 0f, 0f, -sw + 0.9f * la); b.turn(o + B.H_LOW, 1f, 0f, 0f, -sw * 0.7f - 0.9f * la); b.turn(o + B.H_PAW, 1f, 0f, 0f, sw + 0.8f * la)
            b.turn(o + B.EAR, 0f, 1f, 0f, -g * (0.10f + 0.35f * fo - 0.25f * joy + 0.05f * sin(clock * 2.3f + k * 2f) + 0.15f * a * lag1)); b.turn(o + B.EAR, 0f, 0f, 1f, g * (0.12f * joy + 0.06f * sin(clock * 1.7f + k)))
        }
        val wave = sin(clock * 9f); b.turn(B.KID, 1f, 0f, 0f, 0.05f * lag1 * a - 0.16f * lean + 0.10f * arms - 0.05f * a * s1); b.turn(B.KID, 0f, 0f, 1f, -roll * 0.30f + 0.05f * wave * arms); b.turn(B.KID, 0f, 1f, 0f, -turn * 0.75f)
        b.turn(B.K_HEAD, 1f, 0f, 0f, 0.10f * lean + 0.16f * arms + hy * 0.15f); b.turn(B.K_HEAD, 0f, 1f, 0f, -turn * 1.30f - hx * 0.45f * (1f - abs(turn))); b.turn(B.K_HEAD, 0f, 0f, 1f, -roll * 0.20f + 0.05f * sin(clock * 0.8f))
        for (k in 0..1) { val g = if (k == 0) 1f else -1f; b.turn(B.K_ARM + k, 1f, 0f, 0f, 2.0f * arms + 0.10f * arms * sin(clock * 11f + k * 1.7f)); b.turn(B.K_ARM + k, 0f, 0f, 1f, -g * 0.75f * arms) }
        for (i in 0..2) { b.turn(B.SCARF + i, 0f, 1f, 0f, sx[i] * 0.6f + 0.12f * sin(clock * 3.1f - i * 1.1f)); b.turn(B.SCARF + i, 1f, 0f, 0f, sy[i] * 0.7f + 0.13f * sin(clock * 4.3f - i * 1.3f)) }
        val z = if (shake > 0f) sin(clock * 46f) * shake else 0f
        Q.euler(yaw + about, pitch, roll + spin + z * 0.16f, rq); b.solve(pos.x, pos.y + bob * size, pos.z, rq, size)
    }
}
