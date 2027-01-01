package com.goodbrainrot.app.ui.pinball

import com.goodbrainrot.app.ui.toybox.Look
import com.goodbrainrot.app.ui.toybox.Sculpt
import com.goodbrainrot.app.ui.toybox.ToyMesh
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Flipper — les modèles. Repère du dessin : x comme sur le plan, y vers le haut (le plateau est à 0), z = - y du plan.
// Les pièces communes (cadre, batteur, bille, ressort) prennent les couleurs du thème ; chaque thème apporte les siennes.
// ===========================================================================

/** Les modèles d'une table, dans l'ordre où ils sont construits. */
internal enum class PinPart { BED, FRAME, FITTINGS, DECOR, FLIPPER, BALL, PEARL, BUMPER, BUMPER_BASE, BOWL, LID, TARGET, LANE, SLING, SLEEPER, TAIL, EYE, HAND, INLAY, GLOWER, PLUNGER, ROOM }

/** Les couleurs d'un thème. */
internal class PinLook(val frame: Int, val trim: Int, val bed: Int, val bedLight: Int, val flipper: Int, val rubber: Int, val metal: Int)

internal object PinArt {
    private const val P = PI.toFloat()
    val LAGOON = PinLook(frame = 0x3D3958, trim = 0x5B5279, bed = 0x1F6067, bedLight = 0x4FA39A, flipper = 0xEFDDB6, rubber = 0xE0796B, metal = 0x807D90)
    val GREENHOUSE = PinLook(frame = 0x3E3A57, trim = 0x65546B, bed = 0x4A6538, bedLight = 0x7A9555, flipper = 0xEFDFBC, rubber = 0xB97256, metal = 0x907C80)
    val WORKSHOP = PinLook(frame = 0x3C3751, trim = 0x5C3038, bed = 0x6E4230, bedLight = 0x9C6844, flipper = 0xEEDDB8, rubber = 0x7A2F3F, metal = 0x9C7A48)
    fun look(t: PinTheme) = when (t) { PinTheme.LAGOON -> LAGOON; PinTheme.GREENHOUSE -> GREENHOUSE; PinTheme.WORKSHOP -> WORKSHOP }

    fun jobs(table: PinTable): List<() -> ToyMesh> = PinPart.entries.map { p -> { make(p, table) } }

    private fun make(p: PinPart, t: PinTable): ToyMesh { val c = look(t.theme); return when (p) {
        PinPart.BED -> bed(c, t)
        PinPart.FRAME -> frame(c)
        PinPart.FITTINGS -> fittings(c, t)
        PinPart.FLIPPER -> flipper(c)
        PinPart.BALL -> steel()
        PinPart.SLING -> ToyMesh.sculpt(Sculpt().apply { limb(-0.5f, 0f, 0f, 0.5f, 0f, 0f, 0.13f, 0.13f, Look.of(c.rubber, 0.30f)) }, 0.035f)
        PinPart.PLUNGER -> plunger(c)
        PinPart.ROOM -> room()
        else -> when (t.theme) { PinTheme.LAGOON -> PinLagoon.make(p, t); PinTheme.GREENHOUSE -> PinGreenhouse.make(p, t); PinTheme.WORKSHOP -> PinWorkshop.make(p, t) }
    } }

    fun mix(a: Int, b: Int, k: Float, o: FloatArray) { val q = k.coerceIn(0f, 1f); for (i in 0..2) { val s = 16 - 8 * i; val u = ((a shr s) and 255) / 255f; val v = ((b shr s) and 255) / 255f; o[i] = u + (v - u) * q } }

    /** Le plateau : de grands courants clairs au lagon, de la mousse sur du bois dans la serre, du noyer marqueté à l'atelier. */
    private fun bed(c: PinLook, t: PinTable): ToyMesh {
        val bx = t.bowl.x1; val bz = -t.bowl.y1
        return sheet(0.34f) { x, z, o ->
            when (t.theme) { PinTheme.LAGOON -> {
                val d = hypot(x - bx, z - bz); val a = kotlin.math.atan2(z - bz, x - bx)
                val swirl = 0.5f + 0.5f * sin(d * 2.1f - a * 2f + 0.5f * sin(d * 0.9f)); val far = exp(-d * 0.16f)
                var k = 0.55f * swirl * swirl * swirl * far + 0.10f * (0.5f + 0.5f * sin(z * 0.8f + 1.4f * sin(x * 0.7f)))
                // sous les batteurs, le sable clair remonte
                k += 0.30f * ((z + 4.2f) / 4f).coerceIn(0f, 1f)
                mix(c.bed, c.bedLight, k + rings(t, x, z), o)
            }
                PinTheme.GREENHOUSE -> moss(c, t, x, z, hypot(x - bx, z - bz), o)
                PinTheme.WORKSHOP -> { planks(c.bed, c.bedLight, 0.95f, x, z, o); val k = rings(t, x, z).coerceIn(0f, 0.6f) * 0.55f; o[0] += (0.78f - o[0]) * k; o[1] += (0.60f - o[1]) * k; o[2] += (0.34f - o[2]) * k }
            }
        }
    }
    /** Une simple nappe peinte, arrondie en haut comme la voûte : on ne voit jamais que le dessus du plateau. */
    private fun sheet(gloss: Float, paint: (Float, Float, FloatArray) -> Unit): ToyMesh {
        val m = ToyMesh.field(-5.35f, 5.35f, -19.35f, 1.1f, 120, 230, 0, { _, _ -> 0f }); val o = FloatArray(3)
        for (i in 0 until m.vb.capacity() / ToyMesh.STRIDE) { val at = i * ToyMesh.STRIDE; val z = m.vb.getFloat(at + 8); val u = ((-14f - z) / 5.35f).coerceIn(0f, 1f)
            val w = 5.35f * sqrt(1f - u * u); val x = m.vb.getFloat(at).coerceIn(-w, w); m.vb.putFloat(at, x); paint(x, z, o)
            for (k in 0..2) m.vb.put(at + 24 + k, (o[k].coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()); m.vb.put(at + 28, (gloss * 255f).toInt().toByte()) }
        return m
    }
    /** Deux objets en un seul. */
    private fun join(a: ToyMesh, b: ToyMesh): ToyMesh {
        fun room(n: Int) = java.nio.ByteBuffer.allocateDirect(n).order(java.nio.ByteOrder.nativeOrder())
        val vb = room(a.vb.capacity() + b.vb.capacity()); for (m in arrayOf(a, b)) { val q = m.vb.duplicate(); q.clear(); vb.put(q) }
        val ib = room(a.ib.capacity() + b.ib.capacity()); val first = a.vb.capacity() / ToyMesh.STRIDE
        for (i in 0 until a.count) ib.putInt(a.ib.getInt(i * 4)); for (i in 0 until b.count) ib.putInt(b.ib.getInt(i * 4) + first)
        return ToyMesh(vb, ib, a.count + b.count)
    }
    /** Un anneau clair autour de chacun des trois passages du haut. */
    private fun rings(t: PinTable, x: Float, z: Float): Float { var k = 0f; for (q in t.lanes) { val e = hypot(x - q.x, z + q.y); k += 0.5f * exp(-(e - 0.52f) * (e - 0.52f) * 160f) }; return k }
    /** Des planches le long de la table, chacune sa teinte, avec un fil large et calme. */
    private fun planks(a: Int, b: Int, width: Float, x: Float, z: Float, o: FloatArray) {
        val u = x / width + 40f; val i = kotlin.math.floor(u); val f = u - i; val own = 0.5f + 0.5f * sin(i * 12.9f)
        val grain = 0.5f + 0.5f * sin(x * 11f + 1.6f * sin(z * 0.55f + i * 2f) + 0.7f * sin(z * 1.7f + i))
        val seam = exp(-minOf(f, 1f - f) * width * 26f); mix(a, b, 0.12f + 0.40f * own + 0.30f * grain, o); for (n in 0..2) o[n] *= 1f - 0.34f * seam
    }
    /** La serre : la mousse s'arrête en feston au-dessus des batteurs. */
    private fun moss(c: PinLook, t: PinTable, x: Float, z: Float, d: Float, o: FloatArray) {
        val edge = -6.0f + 0.9f * cos((x - t.center) * 0.72f) + 0.10f * sin(x * 3.1f)
        planks(0x80543C, 0xA87854, 1.15f, x, z, o); val sh = exp(-max(0f, z - edge) * 6f); for (n in 0..2) o[n] *= 1f - 0.42f * sh
        val over = ((edge - z) / 0.16f + 0.5f).coerceIn(0f, 1f); if (over <= 0f) return
        val p = o[0]; val q = o[1]; val r = o[2]
        val tuft = sin(x * 6.3f + 1.7f * sin(z * 4.1f)) * sin(z * 6.9f + 1.5f * sin(x * 5.2f)); val slow = sin(x * 1.1f + 0.6f) * sin(z * 0.8f)
        mix(c.bed, c.bedLight, 0.34f + 0.16f * tuft + 0.22f * slow + rings(t, x, z) - 0.25f * exp((z - edge) * 5f), o)
        val round = 1f - 0.30f * exp(-max(0f, d - 1.0f) * 1.6f); o[0] = p + (o[0] * round - p) * over; o[1] = q + (o[1] * round - q) * over; o[2] = r + (o[2] * round - r) * over
    }

    private fun frame(c: PinLook): ToyMesh {
        val l = Look.of(c.frame, gloss = 0.26f, sss = 0.1f); val e = Look.of(c.trim, gloss = 0.36f, sss = 0.1f)
        // le tablier : la bille perdue glisse dessous ; et le bord de devant
        val s = Sculpt(); s.box(0f, -0.10f, 1.75f, 6.0f, 1.0f, 0.45f, 0.14f, l); s.box(-0.45f, 0.80f, 0.35f, 4.62f, 0.09f, 1.25f, 0.08f, e, 0.05f)
        // (de si longues planches : leur boîte juste, sinon la grille de travail prend cent mégaoctets de vide)
        floatArrayOf(-6.05f, -1.15f, -0.95f).copyInto(s.lo); floatArrayOf(6.05f, 1.05f, 2.25f).copyInto(s.hi)
        // la cloison du couloir de lancement, son bout arrondi
        val z = -PinTable.LANE_TOP - 0.1f; val w = ArrayList<FloatArray>(); w.add(floatArrayOf(0.10f, -0.18f, 1f, 0f, 1f)); arc(w, 0.02f, 0.54f, 0.08f, 0f, 1f); arc(w, -0.02f, 0.54f, 0.08f, 90f, 1f); w.add(floatArrayOf(-0.10f, -0.18f, -1f, 0f, 1f))
        val wall = sweep(c, w, listOf(floatArrayOf(PinTable.LANE, z, -1f, 0f), floatArrayOf(PinTable.LANE, 0.9f, -1f, 0f)))
        val tip = Sculpt(); tip.limb(PinTable.LANE, -0.10f, z, PinTable.LANE, 0.53f, z, 0.10f, 0.095f, e)
        return join(rim(c), join(join(wall, ToyMesh.sculpt(tip, 0.04f)), ToyMesh.sculpt(s, 0.10f)))
    }
    /** Les deux bords et la voûte, d'un seul trait. */
    private fun rim(c: PinLook): ToyMesh {
        val q = ArrayList<FloatArray>()
        q.add(floatArrayOf(0.5f, -1.1f, 1f, 0f, 0f)); arc(q, 0.36f, 0.76f, 0.14f, 0f, 0f); q.add(floatArrayOf(0.34f, 0.90f, 1f, 0f, 1f)); arc(q, 0.27f, 0.92f, 0.07f, 0f, 1f)
        arc(q, -0.27f, 0.92f, 0.07f, 90f, 1f); q.add(floatArrayOf(-0.34f, 0.90f, -1f, 0f, 1f)); arc(q, -0.36f, 0.76f, 0.14f, 90f, 0f); q.add(floatArrayOf(-0.5f, 0.20f, -1f, 0f, 0f)); q.add(floatArrayOf(-0.5f, -0.30f, -1f, 0f, 0f))
        val n = 96; return sweep(c, q, List(n + 3) { j -> val a = P * (j - 1).coerceIn(0, n) / n; floatArrayOf(5.5f * cos(a), (if (j == 0 || j == n + 2) 1.7f else -14f) - 5.5f * sin(a), cos(a), -sin(a)) })
    }
    /** Un quart de rond du profil, à partir de l'angle [from]. */
    private fun arc(q: ArrayList<FloatArray>, x: Float, y: Float, r: Float, from: Float, trim: Float) { for (k in 0..5) { val a = (from + 18f * k) * P / 180f; q.add(floatArrayOf(x + r * cos(a), y + r * sin(a), cos(a), sin(a), trim)) } }
    /** Un profil [q] (écart, hauteur, sa pente, 1 : couleur de la moulure) promené le long de [path] (x, z, et la direction du dehors). */
    private fun sweep(c: PinLook, q: List<FloatArray>, path: List<FloatArray>): ToyMesh {
        val m = ToyMesh.field(0f, 1f, 0f, 1f, q.size - 1, path.size - 1, 0, { _, _ -> 0f }); val b = m.vb
        for ((j, t) in path.withIndex()) for ((i, v) in q.withIndex()) { val o = (j * q.size + i) * ToyMesh.STRIDE
            b.putFloat(o, t[0] + v[0] * t[2]); b.putFloat(o + 4, v[1]); b.putFloat(o + 8, t[1] + v[0] * t[3]); b.putFloat(o + 12, v[2] * t[2]); b.putFloat(o + 16, v[3]); b.putFloat(o + 20, v[2] * t[3])
            val rgb = if (v[4] > 0f) c.trim else c.frame; for (k in 0..2) b.put(o + 24 + k, (rgb shr (16 - 8 * k)).toByte())
            val dim = if (v[0] < -0.4f) 0.55f + 0.45f * ((v[1] + 0.1f) / 0.8f).coerceIn(0f, 1f) else 1f; b.put(o + 27, (dim * 255f).toInt().toByte()); b.put(o + 28, ((if (v[4] > 0f) 0.36f else 0.26f) * 255f).toInt().toByte()); b.put(o + 31, 26) }
        return m
    }

    /** Rails, élastiques, petits poteaux : tout ce que la bille longe. */
    private fun fittings(c: PinLook, t: PinTable): ToyMesh {
        val s = Sculpt(); val rail = Look.of(c.rubber, 0.30f); val post = Look.of(c.flipper, 0.35f); val pin = Look.of(c.metal, 0.6f)
        for (b in t.bars) when (b.role) {
            Role.RAIL -> { s.limb(b.x1, 0.30f, -b.y1, b.x2, 0.30f, -b.y2, b.r + 0.02f, b.r + 0.02f, rail, 0.02f); s.limb(b.x1, 0.02f, -b.y1, b.x1, 0.34f, -b.y1, 0.10f, 0.10f, post, 0.02f) }
            Role.POST -> { s.limb(b.x1, 0.28f, -b.y1, b.x2, 0.28f, -b.y2, b.r, b.r, rail, 0.02f); for (y in floatArrayOf(b.y1, b.y2)) s.limb(b.x1, 0f, -y, b.x1, 0.46f, -y, 0.085f, 0.085f, post, 0.02f) }
            Role.GATE -> { s.limb(b.x1, 0.62f, -b.y1, b.x2, 0.62f, -b.y2, 0.045f, 0.045f, pin, 0.02f); s.limb(b.x1, 0f, -b.y1, b.x1, 0.62f, -b.y1, 0.05f, 0.05f, pin, 0.02f) }
            else -> {}
        }
        // le petit coussin plein entre l'élastique et son rail
        for (k in intArrayOf(-1, 1)) { val x = t.center + k * 2.55f; s.limb(x, 0.16f, -6.05f, x - k * 0.10f, 0.16f, -5.05f, 0.13f, 0.20f, post, 0.06f) }
        return ToyMesh.sculpt(s, 0.045f)
    }

    /** Court, plat, une bague de caoutchouc tout autour ; l'axe est à l'origine, le bout vers x. */
    private fun flipper(c: PinLook): ToyMesh {
        val s = Sculpt(); val top = Look.of(c.flipper, 0.38f); val band = Look.of(c.rubber, 0.28f)
        for (y in floatArrayOf(0.20f, 0.36f)) s.limb(0f, y, 0f, Flipper.LEN, y, 0f, Flipper.BASE - 0.05f, Flipper.TIP - 0.05f, top, 0.05f)
        s.limb(0f, 0.28f, 0f, Flipper.LEN, 0.28f, 0f, Flipper.BASE, Flipper.TIP, band, 0.01f)
        s.carve(0f, 1.20f, 0f, 4f, 0.72f, 3f, 0.04f, top)
        s.ball(0f, 0.46f, 0f, 0.10f, Look.of(c.metal, 0.6f), 0.02f)
        return ToyMesh.sculpt(s, 0.035f)
    }

    /** L'acier : sombre, à peine nuagé, avec une ligne douce qui montre qu'elle roule. Rayon 1. */
    private fun steel(): ToyMesh {
        val s = Sculpt(); s.ball(0f, 0f, 0f, 1f, Look.of(0x70768A, gloss = 0.94f, sss = 0f))
        return ToyMesh.sculpt(s, 0.05f) { x, y, z, o ->
            val a = sin(x * 2.3f + 1.4f * sin(y * 1.9f)) * sin(z * 2.1f + 1.2f * sin(x * 1.7f)); val k = 1f - 0.20f * (a * 0.5f + 0.5f) - 0.16f * exp(-(y + 0.10f * sin(x * 3f)) * (y + 0.10f * sin(x * 3f)) * 160f)
            o[0] *= k; o[1] *= k; o[2] *= k * 1.02f
        }
    }

    private fun plunger(c: PinLook): ToyMesh {
        val s = Sculpt(); val m = Look.of(c.metal, 0.6f); val k = Look.of(c.rubber, 0.35f)
        s.limb(0f, 0.32f, 0.10f, 0f, 0.32f, 1.6f, 0.07f, 0.07f, m, 0.02f); s.limb(0f, 0.32f, 0.02f, 0f, 0.32f, 0.10f, 0.20f, 0.20f, k, 0.03f)
        for (i in 0 until 5) s.ring(0f, 0.32f, 0.35f + 0.16f * i, 0.15f, 0.035f, m, k = 0.01f, ax = 90f)
        return ToyMesh.sculpt(s, 0.035f)
    }

    /** La salle de jeux autour, très floue : un plancher, quelques masses chaudes. */
    private fun room(): ToyMesh {
        val s = Sculpt()
        s.box(-13f, -3f, -18f, 2.6f, 5f, 2.4f, 0.6f, Look.of(0x3F7A78, 0.2f)); s.box(12.5f, -3.6f, -15f, 2.8f, 4f, 2.4f, 0.6f, Look.of(0xA8605A, 0.2f))
        s.box(-11.5f, -5f, 0f, 2.2f, 1.4f, 2.2f, 0.7f, Look.of(0xC98A4E, 0.2f)); s.box(12f, -5f, -2f, 2f, 1.4f, 2f, 0.9f, Look.of(0x8A4C66, 0.2f))
        return join(ToyMesh.sculpt(s, 0.42f), ToyMesh.field(-34f, 34f, -40f, 20f, 12, 12, 0x3E2C30, { _, _ -> -6f }))
    }
}

/** Les modèles du « Fond du lagon ». */
internal object PinLagoon {
    private const val P = PI.toFloat()
    private const val CORAL = 0xE0705E; private const val SKIN = 0x4C5270; private const val BELLY = 0xEADFD2

    fun make(p: PinPart, t: PinTable): ToyMesh = when (p) {
        PinPart.PEARL -> ToyMesh.globe(0xFBEDE6, 0.72f)
        PinPart.EYE -> ToyMesh.globe(0xFFFDF6, 0.9f)
        PinPart.HAND, PinPart.INLAY -> ToyMesh.sculpt(Sculpt().apply { ball(0f, 0f, 0f, 0.05f, Look.of(CORAL, 0.3f)) }, 0.03f)
        PinPart.BUMPER -> coral()
        PinPart.BUMPER_BASE -> ToyMesh.sculpt(Sculpt().apply { ring(0f, 0.06f, 0f, 0.62f, 0.07f, Look.of(0xFFE2C6, 0.35f), 0.7f); ring(0f, 0.30f, 0f, 0.62f, 0.09f, Look.of(0xF7B7A4, 0.30f), k = 0.02f) }, 0.04f)
        PinPart.BOWL -> shell(false); PinPart.LID -> shell(true)
        PinPart.TARGET -> starfish()
        PinPart.LANE -> ToyMesh.sculpt(Sculpt().apply { egg(0f, 0.01f, 0f, 0.30f, 0.05f, 0.30f, Look.of(0xBFEDE4, 0.5f, sss = 0.6f)) }, 0.035f)
        PinPart.SLEEPER -> whale(); PinPart.TAIL -> tail()
        PinPart.GLOWER -> jelly()
        else -> decor(t)
    }

    /** Une touffe de doigts dodus. */
    private fun fingers(s: Sculpt, x: Float, z: Float, size: Float, l: Look, n: Int, seed: Int, lean: Float = 0.42f) {
        s.ball(x, 0.10f * size, z, 0.30f * size, l, 0.12f)
        for (i in 0 until n) { val a = 2f * P * i / n + seed; val h = (0.62f + 0.16f * sin(seed + i * 2.3f)) * size
            val u = x + cos(a) * lean * size; val v = z + sin(a) * lean * size; s.limb(x, 0.10f * size, z, u, h, v, 0.13f * size, 0.105f * size, l, 0.07f * size)
            // une petite fourche au bout
            val b = a + (if (i % 2 == 0) 1.1f else -1.1f); s.limb(x + (u - x) * 0.62f, h * 0.66f, z + (v - z) * 0.62f, x + (u - x) * 0.62f + cos(b) * 0.22f * size, h * 0.94f, z + (v - z) * 0.62f + sin(b) * 0.22f * size, 0.085f * size, 0.085f * size, l, 0.05f * size) }
        s.limb(x, 0.1f, z, x + 0.04f * size, 0.98f * size, z, 0.14f * size, 0.115f * size, l, 0.07f * size)
    }
    private fun coral(): ToyMesh { val s = Sculpt(); fingers(s, 0f, 0f, 1.0f, Look.of(CORAL, 0.24f, sss = 0.5f), 5, 1, 0.48f); return ToyMesh.sculpt(s, 0.045f) { _, y, _, o -> val k = (y - 0.55f).coerceIn(0f, 0.4f); for (i in 0..2) o[i] = (o[i] + k * 0.32f).coerceAtMost(1f) } }

    /** Une valve en éventail, large de 2 ; la charnière est à l'origine, au fond (z = 0), l'ouverture vers z. */
    private fun shell(lid: Boolean): ToyMesh {
        val s = Sculpt(); val out = Look.of(if (lid) 0xE9A6A0 else 0xC98A8C, 0.30f, sss = 0.4f); val rim = Look.of(0xF8E6DA, 0.45f, sss = 0.5f); val n = 11; val up = if (lid) 1f else 0.62f
        // les côtes partent de la charnière et finissent en feston sur un cercle de rayon 0,9
        for (i in 0 until n) { val a = P * (-0.20f + 1.40f * i / (n - 1)); val x = 0.90f * cos(a); val z = 0.95f + 0.90f * sin(a); val mx = x * 0.60f; val mz = 0.10f + (z - 0.10f) * 0.60f
            s.limb(0f, 0.12f * up, 0.12f, mx, 0.42f * up, mz, 0.07f, 0.125f, out, 0.035f); s.limb(mx, 0.42f * up, mz, x, 0.13f, z, 0.125f, 0.135f, out, 0.035f) }
        s.egg(0f, 0.16f * up, 0.92f, 0.80f, 0.26f * up, 0.78f, out, 0.05f); s.box(0f, 0.11f, 0.06f, 0.36f, 0.10f, 0.13f, 0.08f, out, 0.06f)
        if (!lid) s.carve(0f, 0.86f, 1.02f, 0.94f, 0.66f, 0.84f, 0.05f, rim)
        return ToyMesh.sculpt(s, 0.045f)
    }

    /** Étoile de mer debout contre le bord, tournée vers x. */
    private fun starfish(): ToyMesh {
        val s = Sculpt(); val l = Look.of(0xF3A066, 0.28f, sss = 0.4f); val dot = Look.of(0xFFD9A4, 0.35f)
        s.egg(0f, 0.44f, 0f, 0.15f, 0.20f, 0.20f, l, 0.06f)
        for (i in 0 until 5) { val a = P / 2f + i * 2f * P / 5f; s.limb(0f, 0.44f, 0f, 0f, 0.44f + 0.38f * sin(a), 0.38f * cos(a), 0.15f, 0.08f, l, 0.10f)
            for (k in 1..2) s.ball(0.13f - 0.025f * k, 0.44f + 0.14f * k * sin(a), 0.14f * k * cos(a), 0.034f, dot, 0.015f) }
        return ToyMesh.sculpt(s, 0.028f)
    }

    /** La baleine, couchée de gauche à droite, tête à gauche ; origine sur le plateau, au milieu du ventre. */
    private fun whale(): ToyMesh {
        val s = Sculpt(); val l = Look.of(SKIN, 0.24f, sss = 0.2f); val b = Look.of(BELLY, 0.26f, sss = 0.4f)
        s.egg(-0.35f, 0.66f, 0f, 1.62f, 0.74f, 0.86f, l, 0.2f); s.egg(-1.05f, 0.60f, 0.02f, 0.98f, 0.68f, 0.86f, l, 0.3f); s.limb(0.6f, 0.66f, 0f, 2.05f, 0.62f, -0.24f, 0.56f, 0.20f, l, 0.4f)
        s.limb(-0.20f, 0.36f, 0.72f, 0.42f, 0.10f, 1.16f, 0.17f, 0.10f, l, 0.12f)
        return ToyMesh.sculpt(s, 0.055f) { x, y, z, o ->
            // le menton rayé, clair
            val chin = y < 0.60f - 0.10f * (x + 1.2f) && x < 0.55f && z > 0.1f && !(x > -0.30f && z > 0.66f); val k = if (chin) 1f else 0f
            if (k > 0f) { val groove = 0.84f + 0.16f * abs(sin(y * 26f)); mix3(b, groove, o) }
        }
    }
    private fun mix3(b: Look, k: Float, o: FloatArray) { o[0] = b.r * k; o[1] = b.g * k; o[2] = b.b * k; o[3] = b.gloss; o[6] = b.sss }
    /** La queue : l'attache est à l'origine. */
    private fun tail(): ToyMesh { val s = Sculpt(); val l = Look.of(SKIN, 0.24f, sss = 0.2f)
        s.limb(-0.1f, 0f, 0f, 0.42f, 0.30f, 0f, 0.20f, 0.13f, l, 0.1f); for (k in intArrayOf(-1, 1)) s.egg(0.62f, 0.42f, k * 0.30f, 0.20f, 0.10f, 0.42f, l, 0.12f, ay = k * 28f, az = 24f); return ToyMesh.sculpt(s, 0.04f) }

    private fun jelly(): ToyMesh {
        val s = Sculpt(); val l = Look.of(0xF7B4C0, 0.45f, emis = 0.22f, sss = 0.9f)
        s.egg(0f, 1.02f, 0f, 0.40f, 0.36f, 0.40f, l, 0.05f); s.carve(0f, 0.72f, 0f, 0.36f, 0.24f, 0.36f, 0.05f)
        for (i in 0 until 5) { val a = 2f * P * i / 5f; val x = 0.24f * cos(a); val z = 0.24f * sin(a); s.limb(x, 0.86f, z, x * 1.35f, 0.52f, z * 1.35f, 0.055f, 0.045f, l, 0.03f); s.limb(x * 1.35f, 0.52f, z * 1.35f, x * 0.9f, 0.16f, z * 0.9f, 0.045f, 0.035f, l, 0.02f) }
        return ToyMesh.sculpt(s, 0.035f)
    }

    /** Ce qui ne bouge pas et que la bille n'atteint jamais : coins du fond, tablier. */
    private fun decor(t: PinTable): ToyMesh {
        val s = Sculpt(); val a = Look.of(0xE0705F, 0.26f, sss = 0.5f); val b = Look.of(0xD9A860, 0.26f, sss = 0.4f); val c = Look.of(0xB56A8C, 0.26f, sss = 0.5f); val stone = Look.of(0x6FA39A, 0.2f)
        // sur le tablier, devant les batteurs
        s.egg(-3.5f, 0.92f, 0.30f, 0.60f, 0.20f, 0.42f, stone, 0.1f); s.egg(2.6f, 0.92f, 0.36f, 0.56f, 0.18f, 0.40f, stone, 0.1f)
        fun lift(x: Float, z: Float, size: Float, l: Look, n: Int, seed: Int) { for (i in 0 until n) { val q = 2f * P * i / n + seed; s.limb(x, 0.92f, z, x + cos(q) * 0.34f * size, 0.92f + (0.62f + 0.15f * sin(seed + i * 2f)) * size, z + sin(q) * 0.30f * size, 0.12f * size, 0.14f * size, l, 0.07f) } }
        lift(-3.6f, 0.30f, 0.95f, a, 6, 2); lift(2.75f, 0.35f, 0.85f, b, 5, 4); lift(-2.55f, 0.55f, 0.55f, c, 6, 1)
        s.egg(1.55f, 1.02f, 0.45f, 0.30f, 0.20f, 0.26f, Look.of(0xF1C6B4, 0.35f, sss = 0.4f), 0.05f)
        return ToyMesh.sculpt(s, 0.05f)
    }
}
