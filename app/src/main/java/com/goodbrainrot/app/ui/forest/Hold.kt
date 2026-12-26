package com.goodbrainrot.app.ui.forest

/**
 * Des pattes posées à un endroit précis du monde : sur des touches, des cordes, un soufflet, des baguettes, ou les pieds quand on est assis.
 * [place] est appelée par [Rig.solve] une fois le tronc et la tête en place (os CHEST et HEAD de [Rig.bones]), avant les bras : elle remplit les visées de l'image.
 * Sans [Rig.hold], rien ne change pour personne.
 */
internal class Hold(val place: (Rig, Hold) -> Unit) {
    /** Main gauche (son côté +x) puis droite : point visé, et part de la visée qui commande (0 : la posture ordinaire). */
    val hand = FloatArray(6); val on = FloatArray(2)
    /** Sens de ce que serre chaque main (manche, baguette), dans le monde ; non serrée, la main prolonge l'avant-bras. */
    val axis = FloatArray(6); val shut = BooleanArray(2)
    /** Pied gauche puis droit : la cheville, si [seated]. */
    val foot = FloatArray(6); var seated = false
    /** Un point du monde vu de [m], même un peu écrasé : chaque axe garde son échelle. */
    internal fun into(m: FloatArray, a: FloatArray, o: Int, out: FloatArray) { val x = a[o] - m[12]; val y = a[o + 1] - m[13]; val z = a[o + 2] - m[14]; for (c in 0..2) { val i = c * 4; out[c] = (m[i] * x + m[i + 1] * y + m[i + 2] * z) / (m[i] * m[i] + m[i + 1] * m[i + 1] + m[i + 2] * m[i + 2]) } }
    fun hand(k: Int, p: FloatArray, w: Float = 1f) { for (i in 0..2) hand[k * 3 + i] = p[i]; on[k] = w; shut[k] = false }
    fun grip(k: Int, x: Float, y: Float, z: Float) { axis[k * 3] = x; axis[k * 3 + 1] = y; axis[k * 3 + 2] = z; shut[k] = true }
    fun foot(k: Int, x: Float, y: Float, z: Float) { foot[k * 3] = x; foot[k * 3 + 1] = y; foot[k * 3 + 2] = z; seated = true }
}

/** Où se trouve vraiment la main [k] (0 gauche, 1 droite) après [Rig.solve] : au bout du bras si la visée était trop loin. */
internal fun Rig.paw(n: Beast, k: Int, out: FloatArray) { val o = (Bone.ARM + 2 + 3 * k) * 16; val h = n.a.hand; val x = if (k == 0) h[0] else -h[0]; for (i in 0..2) out[i] = bones[o + i] * x + bones[o + 4 + i] * h[1] + bones[o + 8 + i] * h[2] + bones[o + 12 + i] }
