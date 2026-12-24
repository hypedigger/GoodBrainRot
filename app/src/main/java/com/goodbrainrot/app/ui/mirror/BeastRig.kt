package com.goodbrainrot.app.ui.mirror

import com.goodbrainrot.app.ui.mascot.MascotDraw
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Comment dessiner une pièce : sa matière, d'où pousse son poil, et ce qui la plie. */
internal class BeastLook {
    /** Voir [Coat] ; genre 0 : lisse. */
    val coat = FloatArray(4)
    /** D'où partent les poils ou les plumes, dans le repère de la pièce ; dernier : 1, les plumes tournent autour du visage. */
    val grow = FloatArray(4)
    /** Ce qui penche : gauche-droite et avant-arrière en haut, à partir de quelle hauteur, sur quelle longueur. */
    val sway = floatArrayOf(0f, 0f, 0f, 1f)
    /** Une trompe : angle au départ, courbure, courbure du bout, longueur (0 : pas une trompe). */
    val curl = FloatArray(4)
    fun plain() { coat.fill(0f); grow.fill(0f); sway.fill(0f); sway[3] = 1f; curl.fill(0f) }
}

internal fun interface BeastSink { /** [face] : la pièce porte le visage. */ fun part(mesh: String, m: FloatArray, colors: FloatArray, look: BeastLook, face: Boolean) }

/** Pose toutes les pièces d'un animal pour un instant de sa vie. Kotlin pur : le téléphone les dessine, les essais aussi. */
internal class BeastRig {
    private val b = FloatArray(16); private val m = FloatArray(16); private val h = FloatArray(16); private val look = BeastLook()

    fun place(mo: BeastMotion): FloatArray {
        val c = mo.cur; val near = mo.presence
        MascotDraw.id(b); MascotDraw.translate(b, side(mo), mo.hop * 0.55f, ahead(mo)); MascotDraw.scale(b, near); MascotDraw.rotY(b, mo.spin + 0.22f * c[FaceMood.YAW]); MascotDraw.rotZ(b, 0.10f * c[FaceMood.ROLL] - 0.10f * side(mo)); return b
    }
    fun side(mo: BeastMotion) = 0.30f * mo.cur[FaceMood.X].coerceIn(-1f, 1f) * mo.live
    fun ahead(mo: BeastMotion) = ((mo.cur[FaceMood.SIZE] - 0.55f) * 1.0f).coerceIn(-0.35f, 0.45f) * mo.live

    /** [whole] faux : la tête seule, pour les images des boutons. */
    fun draw(k: Beast, mo: BeastMotion, whole: Boolean, out: BeastSink) {
        val p = k.plan; val c = mo.cur; val pal = p.colors; val sq = mo.squash; place(mo)
        val open = c[FaceMood.OPEN].coerceIn(0f, 1f); val up = c[FaceMood.BROW_UP].coerceIn(0f, 1f); val angry = c[FaceMood.BROW_DOWN].coerceIn(0f, 1f); val kiss = c[FaceMood.KISS].coerceIn(0f, 1f); val smile = c[FaceMood.SMILE].coerceIn(0f, 1f)
        // un long cou se balance, et suit la tête avec un peu de retard
        val lean = if (p.up > 0f) (-0.42f * mo.lag[2] + 0.035f * sin(mo.time * 0.9f)).coerceIn(-0.34f, 0.34f) else 0f; val nod = if (p.up > 0f) (0.16f * mo.lag[1] + 0.06f * open).coerceIn(-0.12f, 0.16f) else 0f
        fun coat(x: Float, y: Float, z: Float, ring: Float = 0f) { look.plain(); System.arraycopy(p.coat, 0, look.coat, 0, 4); look.grow[0] = x; look.grow[1] = y; look.grow[2] = z; look.grow[3] = ring }
        if (whole) {
            coat(0f, 1.95f, -0.05f); if (p.up > 0f) { look.sway[0] = lean; look.sway[1] = nod; look.sway[2] = BeastDinos.LONG_FROM; look.sway[3] = BeastGeo.NECK + p.up - BeastDinos.LONG_FROM }
            System.arraycopy(b, 0, m, 0, 16); squash(m, sq); out.part(p.body, m, pal, look, false)
            p.tail?.let { t -> coat(-0.6f, -0.1f, 0f); System.arraycopy(b, 0, m, 0, 16); MascotDraw.translate(m, t.x, t.y * sq, t.z); MascotDraw.rotY(m, 0.30f + mo.tail); MascotDraw.rotZ(m, 0.35f * mo.tail); MascotDraw.scale(m, t.k); out.part(t.mesh, m, t.colors ?: pal, look, false) }
            for (s in SIDES) {
                val a = p.arm; val lift = (if (s < 0f) mo.armL else mo.armR); if (p.coat[0] == Coat.FEATHERS) coat(0f, -0.60f, 0f, 2f) else coat(0f, -0.9f, 0f); System.arraycopy(b, 0, m, 0, 16); MascotDraw.translate(m, s * a.x, a.y * sq, a.z)
                for (i in 0..2) m[i] *= s                                // (le même bras, en miroir)
                MascotDraw.rotZ(m, -(2.74f - 1.87f * lift)); MascotDraw.rotX(m, 0.22f + 0.20f * lift); MascotDraw.scale(m, a.k); out.part(a.mesh, m, a.colors ?: pal, look, false)
            }
        }
        val x = if (whole) lean else 0f; val z = p.ahead + (if (whole) nod else 0f); val y = if (whole) p.up else 0f
        p.mane?.let { t ->
            val f = p.maneFollows; coat(0f, 0f, 0.1f)
            turnHead(m, x, y, z, mo.lag[0] * f, mo.lag[1] * f, mo.lag[2] * f, sq, p.size * (1f + 0.012f * sin(mo.time * 2.1f) + p.maneOpens * max(open, 0.8f * up) - 0.5f * p.maneOpens * kiss)); out.part(t.mesh, m, t.colors ?: pal, look, false)
        }
        turnHead(h, x, y, z, c[FaceMood.YAW], c[FaceMood.PITCH], c[FaceMood.ROLL], sq, p.size)
        p.ears?.let { e -> for (s in SIDES) {
            // elles se dressent de surprise, se couchent de colère, battent de joie, et frémissent toutes seules
            val twitch = max(0f, sin(mo.time * 1.15f + s * 0.9f)).pow(40) * sin(mo.time * 34f) * 0.16f
            System.arraycopy(h, 0, m, 0, 16); MascotDraw.translate(m, s * e.x, e.y, e.z); for (i in 0..2) m[i] *= s
            MascotDraw.rotZ(m, p.perk * (up + 0.45f * open - 1.15f * angry - 0.35f * smile) + 0.4f * p.perk * s * (c[FaceMood.ROLL] - mo.lag[2]) * 4f + twitch)
            MascotDraw.rotY(m, -p.flap * (0.12f * sin(mo.time * 1.7f) + (0.42f * open + 0.25f * smile) * sin(mo.time * 9f) - 0.30f * up) - 0.5f * s * (c[FaceMood.YAW] - mo.lag[0])); MascotDraw.scale(m, e.k)
            coat(-0.25f, 0f, 0f); out.part(e.mesh, m, e.colors ?: pal, look, false)
        } }
        val feathers = p.coat[0] == Coat.FEATHERS; coat(0f, if (feathers) -0.10f else p.face.noseY, if (p.coat[0] == Coat.FUR) 0.78f else 0.10f, if (feathers) 1f else 0f); out.part(k.head, h, pal, look, true)
        extra(k, mo, p, open, kiss, up, smile, out)
        val t = c[FaceMood.TONGUE]
        if (t > 0.03f) { look.plain(); System.arraycopy(h, 0, m, 0, 16); MascotDraw.translate(m, 0f, p.face.mouthY - 0.035f - p.face.jaw * open * 0.75f, p.face.mouthZ - 0.155f)
            MascotDraw.rotY(m, 0.10f * sin(mo.time * 9f) * t); MascotDraw.scale(m, 0.35f + 0.65f * t); val wide = if (k == Beast.OWL) 0.50f else 1f; for (i in 0..2) m[i] *= wide
            if (k == Beast.FROG) for (i in 4..6) m[i] *= 1.45f                          // (la grenouille a la langue bien pendue)
            for (i in 8..10) m[i] *= min(1f, t * 1.1f); out.part(BeastGeo.TONGUE, m, BeastGeo.TONGUE_COLORS, look, false) }
    }

    /** La trompe, le bas du bec, la gorge qui gonfle. */
    private fun extra(k: Beast, mo: BeastMotion, p: BeastPlan, open: Float, kiss: Float, up: Float, smile: Float, out: BeastSink) {
        look.plain(); System.arraycopy(h, 0, m, 0, 16)
        when (k) {
            Beast.ELEPHANT -> {
                // au repos elle s'enroule vers l'avant ; elle se dresse quand il barrit, se tend pour un bisou
                val high = max(open, 0.55f * up) * (1f - kiss)
                System.arraycopy(p.coat, 0, look.coat, 0, 4); look.grow[1] = 0.6f
                look.curl[0] = 0.62f + 1.02f * high + 0.75f * kiss + 0.05f * sin(mo.time * 1.3f); look.curl[1] = 2.05f - 1.05f * high - 1.95f * kiss + 0.10f * sin(mo.time * 1.9f); look.curl[2] = 0.85f - 0.05f * high - 0.75f * kiss + 0.18f * smile; look.curl[3] = 0.80f
                MascotDraw.translate(m, 0f, -0.075f, 0.500f); MascotDraw.rotZ(m, 0.10f * sin(mo.time * 0.8f) + 0.35f * (mo.cur[FaceMood.ROLL] - mo.lag[2]) - 0.5f * (mo.cur[FaceMood.YAW] - mo.lag[0]) + 0.10f * high * sin(mo.time * 11f)); out.part(BeastZoo.TRUNK, m, p.colors, look, false)
            }
            Beast.OWL -> { MascotDraw.translate(m, 0f, -0.215f - 0.105f * open, 0.585f - 0.02f * open); MascotDraw.rotX(m, 0.22f + 0.16f * open - 0.10f * kiss); out.part(BeastZoo.BEAK, m, OWL_JAW, look, false) }
            Beast.FROG -> { val puff = max(0.22f * open, kiss).coerceIn(0f, 1f) * (1f + 0.05f * sin(mo.time * 21f))
                if (puff > 0.02f) { System.arraycopy(p.coat, 0, look.coat, 0, 4); look.coat[3] = 0f; MascotDraw.translate(m, 0f, -0.42f - 0.15f * puff - 0.10f * open, 0.16f + 0.08f * puff); MascotDraw.scale(m, 0.55f + 0.55f * puff); out.part(BeastZoo.SAC, m, SAC_COLORS, look, false) } }
            else -> Unit
        }
    }

    private fun squash(m: FloatArray, s: Float) { val o = 1f / sqrt(s); for (i in 0..2) { m[i] *= o; m[4 + i] *= s; m[8 + i] *= o } }
    private fun turnHead(o: FloatArray, x: Float, y: Float, z: Float, yaw: Float, pitch: Float, roll: Float, squash: Float, size: Float) {
        System.arraycopy(b, 0, o, 0, 16); MascotDraw.translate(o, x, (BeastGeo.NECK + y) * squash, z)
        MascotDraw.rotZ(o, roll * 0.95f); MascotDraw.rotY(o, yaw * 1.05f); MascotDraw.rotX(o, pitch); MascotDraw.translate(o, 0f, BeastGeo.HEAD, 0f); MascotDraw.scale(o, size)
    }

    private companion object {
        val SIDES = floatArrayOf(-1f, 1f)
        val OWL_JAW = BeastGeo.pal(0xE8901E to 1.4f); val SAC_COLORS = BeastGeo.pal(0xF7F3B0 to 0.9f)
    }
}
