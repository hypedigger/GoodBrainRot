package com.goodbrainrot.app.ui.pinball

import com.goodbrainrot.app.ui.toybox.Look
import com.goodbrainrot.app.ui.toybox.Sculpt
import com.goodbrainrot.app.ui.toybox.ToyMesh
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin

// ===========================================================================
// Flipper — les modèles. Repère du dessin : x comme sur le plan, y vers le haut (le plateau est à 0), z = - y du plan.
// Les pièces communes (cadre, batteur, bille, ressort) prennent les couleurs du thème ; chaque thème apporte les siennes.
// ===========================================================================

/** Les modèles d'une table, dans l'ordre où ils sont construits. */
internal enum class PinPart { BED, FRAME, FITTINGS, DECOR, FLIPPER, BALL, PEARL, BUMPER, BUMPER_BASE, BOWL, LID, TARGET, LANE, SLING, SLEEPER, TAIL, EYE, HAND, GLOWER, PLUNGER, ROOM }

/** Les couleurs d'un thème. */
internal class PinLook(val frame: Int, val trim: Int, val bed: Int, val bedLight: Int, val flipper: Int, val rubber: Int, val metal: Int)

internal object PinArt {
    private const val P = PI.toFloat()
    val LAGOON = PinLook(frame = 0x514B70, trim = 0x7A6F9C, bed = 0x2C7478, bedLight = 0x5FB8AC, flipper = 0xF2E0B8, rubber = 0xF0897A, metal = 0x8D8A9C)
    val GREENHOUSE = PinLook(frame = 0x4F4A6E, trim = 0x7D6A86, bed = 0x5B7640, bedLight = 0x8CA85F, flipper = 0xF2E4C2, rubber = 0xC98262, metal = 0xA08A8C)
    val WORKSHOP = PinLook(frame = 0x4C4664, trim = 0x7C4650, bed = 0x83523A, bedLight = 0xB07A50, flipper = 0xF1E2C0, rubber = 0x8A3A4A, metal = 0xC39A55)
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
        val s = Sculpt(); val l = Look.of(c.bed, gloss = 0.34f, sss = 0.1f)
        s.box(0f, -0.15f, -6.6f, 5.35f, 0.15f, 7.7f, 0.03f, l)
        for (k in 0 until 9) s.box(0f, -0.15f, -14f, 5.35f, 0.15f, 1.05f, 0.03f, l, 0.01f, ay = k * 20f)
        val bx = t.bowl.x1; val bz = -t.bowl.y1
        return ToyMesh.sculpt(s, 0.075f) { x, y, z, o ->
            if (y > -0.05f) when (t.theme) { PinTheme.LAGOON -> {
                val d = hypot(x - bx, z - bz); val a = kotlin.math.atan2(z - bz, x - bx)
                val swirl = 0.5f + 0.5f * sin(d * 2.1f - a * 2f + 0.5f * sin(d * 0.9f)); val far = exp(-d * 0.16f)
                var k = 0.55f * swirl * swirl * swirl * far + 0.10f * (0.5f + 0.5f * sin(z * 0.8f + 1.4f * sin(x * 0.7f)))
                // sous les batteurs, le sable clair remonte
                k += 0.30f * ((z + 4.2f) / 4f).coerceIn(0f, 1f)
                mix(c.bed, c.bedLight, k + rings(t, x, z), o)
            }
                PinTheme.GREENHOUSE -> moss(c, t, x, z, hypot(x - bx, z - bz), kotlin.math.atan2(z - bz, x - bx), o)
                PinTheme.WORKSHOP -> marquetry(c, t, x, z, hypot(x - bx, z - bz), kotlin.math.atan2(z - bz, x - bx), o)
            }
        }
    }
    /** Un anneau clair autour de chacun des trois passages du haut. */
    private fun rings(t: PinTable, x: Float, z: Float): Float { var k = 0f; for (q in t.lanes) { val e = hypot(x - q.x, z + q.y); k += 0.5f * exp(-(e - 0.52f) * (e - 0.52f) * 160f) }; return k }
    /** Des planches le long de la table, chacune sa teinte, avec un fil large et calme. */
    private fun planks(a: Int, b: Int, width: Float, x: Float, z: Float, o: FloatArray) {
        val u = x / width + 40f; val i = kotlin.math.floor(u); val f = u - i; val own = 0.5f + 0.5f * sin(i * 12.9f)
        val grain = 0.5f + 0.5f * sin(x * 11f + 1.6f * sin(z * 0.55f + i * 2f) + 0.7f * sin(z * 1.7f + i))
        val seam = exp(-minOf(f, 1f - f) * width * 26f); mix(a, b, 0.12f + 0.40f * own + 0.30f * grain, o); for (n in 0..2) o[n] *= 1f - 0.34f * seam
    }
    /** La serre : la mousse s'arrête en feston au-dessus des batteurs, de grandes feuilles rayonnent autour de la cloche. */
    private fun moss(c: PinLook, t: PinTable, x: Float, z: Float, d: Float, a: Float, o: FloatArray) {
        val edge = -6.0f + 0.9f * cos((x - t.center) * 0.72f) + 0.10f * sin(x * 3.1f)
        if (z > edge) { planks(0x9B6A4C, 0xC08B64, 1.15f, x, z, o); val sh = exp(-(z - edge) * 7f); for (n in 0..2) o[n] *= 1f - 0.38f * sh; return }
        val tuft = sin(x * 6.3f + 1.7f * sin(z * 4.1f)) * sin(z * 6.9f + 1.5f * sin(x * 5.2f)); val slow = sin(x * 1.1f + 0.6f) * sin(z * 0.8f)
        mix(c.bed, c.bedLight, 0.34f + 0.16f * tuft + 0.22f * slow + rings(t, x, z) - 0.25f * exp((z - edge) * 5f), o)
        // huit feuilles autour de la cloche, avec leur nervure
        val lobe = abs(cos(a * 4f)); val far = 1.02f + 0.78f * Math.pow(lobe.toDouble(), 0.55).toFloat()
        if (d < far) { mix(0x47683F, 0x7C9F63, 0.20f + 0.55f * lobe * lobe + (if (lobe > 0.985f) 0.30f else 0f), o); val rim = exp(-(far - d) * 16f); for (n in 0..2) o[n] *= 1f - 0.22f * rim }
    }
    /** L'atelier : un anneau denté de laiton autour de la montre, un cadran sans chiffre au milieu. */
    private fun marquetry(c: PinLook, t: PinTable, x: Float, z: Float, d: Float, a: Float, o: FloatArray) {
        planks(c.bed, c.bedLight, 0.95f, x, z, o)
        val e = hypot(x - t.center, z + 6.6f); val b = kotlin.math.atan2(z + 6.6f, x - t.center); val tick = abs(sin(b * 6f)) * e / 6f < 0.045f
        val gold = d in 1.26f..1.42f || d in 1.40f..1.62f && cos(a * 18f) > 0.1f || e in 1.18f..1.28f || e in 0.86f..1.06f && tick
        if (gold) mix(0xB98945, 0xD9B06A, 0.5f + 0.4f * sin(x * 2f + z), o) else { val k = rings(t, x, z).coerceIn(0f, 0.8f); if (k > 0.05f) { val p = o[0]; val q = o[1]; val r = o[2]; mix(0xB98945, 0xE0BC7C, 0.6f, o); o[0] = p + (o[0] - p) * k; o[1] = q + (o[1] - q) * k; o[2] = r + (o[2] - r) * k } }
    }

    private fun frame(c: PinLook): ToyMesh {
        val s = Sculpt(); val l = Look.of(c.frame, gloss = 0.26f, sss = 0.1f); val e = Look.of(c.trim, gloss = 0.36f, sss = 0.1f)
        for (k in intArrayOf(-1, 1)) { s.box(k * 5.5f, -0.10f, -6.2f, 0.5f, 1.0f, 7.9f, 0.14f, l); s.box(k * 5.5f, 0.93f, -6.2f, 0.34f, 0.06f, 7.9f, 0.05f, e, 0.03f) }
        val n = 22
        for (i in 0 until n) { val a = P * i / n; val b = P * (i + 1) / n; val r = 5.5f
            for (y in floatArrayOf(-0.55f, 0.0f, 0.42f)) s.limb(r * cos(a), y, -14f - r * sin(a), r * cos(b), y, -14f - r * sin(b), 0.5f, 0.5f, l, 0.10f)
            s.limb(r * cos(a), 0.86f, -14f - r * sin(a), r * cos(b), 0.86f, -14f - r * sin(b), 0.15f, 0.15f, e, 0.06f) }
        s.box(0f, -0.10f, 1.75f, 6.0f, 1.0f, 0.45f, 0.14f, l)
        // le tablier : la bille perdue glisse dessous
        s.box(-0.45f, 0.80f, 0.35f, 4.62f, 0.09f, 1.25f, 0.08f, e, 0.05f)
        // la cloison du couloir de lancement
        s.box(PinTable.LANE, 0.22f, -PinTable.LANE_TOP / 2f + 0.4f, 0.10f, 0.40f, PinTable.LANE_TOP / 2f + 0.5f, 0.09f, e, 0.05f)
        return ToyMesh.sculpt(s, 0.085f)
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

    /** L'acier : sombre, brossé de fines rayures qui montrent qu'elle roule. Rayon 1. */
    private fun steel(): ToyMesh {
        val s = Sculpt(); s.ball(0f, 0f, 0f, 1f, Look.of(0x9698A8, gloss = 0.90f, sss = 0f))
        return ToyMesh.sculpt(s, 0.05f) { x, y, z, o ->
            val a = sin(x * 9f + 3f * sin(y * 4f)) * sin(z * 7f + 2f * sin(x * 5f)); val k = 1f - 0.16f * abs(a) - (if (abs(y + 0.12f * sin(x * 3f)) < 0.05f) 0.14f else 0f)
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
        val s = Sculpt(); val wood = Look.of(0x6B4A3C, 0.15f)
        s.box(0f, -6.4f, -10f, 34f, 0.4f, 30f, 0.1f, wood)
        s.box(-13f, -3f, -18f, 2.6f, 5f, 2.4f, 0.6f, Look.of(0x3F7A78, 0.2f)); s.box(12.5f, -3.6f, -15f, 2.8f, 4f, 2.4f, 0.6f, Look.of(0xA8605A, 0.2f))
        s.box(-11.5f, -5f, 0f, 2.2f, 1.4f, 2.2f, 0.7f, Look.of(0xC98A4E, 0.2f)); s.box(12f, -5f, -2f, 2f, 1.4f, 2f, 0.9f, Look.of(0x8A4C66, 0.2f))
        return ToyMesh.sculpt(s, 0.42f)
    }
}

/** Les modèles du « Fond du lagon ». */
internal object PinLagoon {
    private const val P = PI.toFloat()
    private const val CORAL = 0xF0806E; private const val SKIN = 0x4C5270; private const val BELLY = 0xEADFD2

    fun make(p: PinPart, t: PinTable): ToyMesh = when (p) {
        PinPart.PEARL -> ToyMesh.globe(0xFBEDE6, 0.72f)
        PinPart.EYE -> ToyMesh.globe(0xFFFDF6, 0.9f)
        PinPart.HAND -> ToyMesh.sculpt(Sculpt().apply { ball(0f, 0f, 0f, 0.05f, Look.of(CORAL, 0.3f)) }, 0.03f)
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
            s.limb(x, 0.10f * size, z, x + cos(a) * lean * size, h, z + sin(a) * lean * size, 0.14f * size, 0.17f * size, l, 0.09f * size) }
        s.limb(x, 0.1f, z, x, 0.92f * size, z, 0.17f * size, 0.18f * size, l, 0.09f * size)
    }
    private fun coral(): ToyMesh { val s = Sculpt(); fingers(s, 0f, 0f, 0.98f, Look.of(CORAL, 0.28f, sss = 0.5f), 7, 1); return ToyMesh.sculpt(s, 0.045f) { _, y, _, o -> val k = (y - 0.55f).coerceIn(0f, 0.4f); for (i in 0..2) o[i] = (o[i] + k * 0.32f).coerceAtMost(1f) } }

    /** Une valve en éventail, large de 2 ; la charnière est à l'origine, au fond (z = 0), l'ouverture vers z. */
    private fun shell(lid: Boolean): ToyMesh {
        val s = Sculpt(); val out = Look.of(if (lid) 0xE9A6A0 else 0xC98A8C, 0.30f, sss = 0.4f); val rim = Look.of(0xF8E6DA, 0.45f, sss = 0.5f); val n = 9; val up = if (lid) 1f else 0.62f
        for (i in 0 until n) { val a = P * (0.10f + 0.80f * i / (n - 1)); val r = 1.62f + 0.12f * sin(P * i / (n - 1))
            s.limb(0f, 0.12f * up, 0.14f, cos(a) * r * 0.62f, 0.40f * up, 0.16f + sin(a) * r * 0.66f, 0.13f, 0.21f, out, 0.10f); s.limb(cos(a) * r * 0.62f, 0.40f * up, 0.16f + sin(a) * r * 0.66f, cos(a) * r * 0.60f, 0.12f, 0.14f + sin(a) * r * 1.10f, 0.21f, 0.17f, out, 0.10f) }
        s.box(0f, 0.10f, 0.05f, 0.34f, 0.12f, 0.14f, 0.09f, out, 0.08f)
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
            val chin = y < 0.60f - 0.10f * (x + 1.2f) && x < 0.55f && z > 0.1f; val k = if (chin) 1f else 0f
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
