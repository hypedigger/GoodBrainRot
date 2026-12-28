package com.goodbrainrot.app.ui.mine

import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.TWO_PI
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Couleurs et lumière d'une galerie, en 0xRRGGBB. */
internal class MineLook(val rock: Int, val hard: Int, val wall: Int, val dirt0: Int, val dirt1: Int, val rub: Int, val vein: Int, val key: Int, val keyK: Float, val sky: Int, val skyK: Float, val fog: Int, val bed: Int) {
    companion object {
        /** Les profondeurs : roche brune et cristaux bleus, ardoise et ambre, grès rouge et turquoise, basalte et améthyste, calcaire et émeraude, roche noire et braise.
         *  Ce qui se casse est plus clair et plus chaud ; [bed], la roche mère des murs, est toujours sombre et froide. */
        val ALL = listOf(
            MineLook(0xA69C8E, 0x76757A, 0x8A7B6A, 0x523A2C, 0x725644, 0xA89C8A, 0x2FA8E8, 0xFFDDB4, 0.95f, 0x8E8A98, 0.32f, 0x201812, 0x474C55),
            MineLook(0xA3A29E, 0x807C7A, 0x6C7686, 0x3E4048, 0x5A5A60, 0xA4B0BC, 0xFFA024, 0xFFE0B8, 1.00f, 0x8494B4, 0.38f, 0x141A24, 0x363F4A),
            MineLook(0xB4866A, 0x86605A, 0x946A54, 0x5E3A2C, 0x7E5440, 0xCCA288, 0x18D0B0, 0xFFD8B0, 1.00f, 0xA08880, 0.34f, 0x2A120C, 0x46454F),
            MineLook(0x9C88A4, 0x7C6A84, 0x64547A, 0x352A44, 0x4E3E5C, 0xA898B8, 0xE850D0, 0xFFD8C0, 1.00f, 0x9484B8, 0.40f, 0x1A1226, 0x35384C),
            MineLook(0xD2C09A, 0x9C9078, 0xAE9A70, 0x6E5A3A, 0x8E764C, 0xE8DAB8, 0x2ED060, 0xFFE4B4, 1.00f, 0x98A08C, 0.34f, 0x221C0E, 0x47525A),
            MineLook(0x8C7C70, 0x6C5C54, 0x52484A, 0x2E2422, 0x46342E, 0x9A8C82, 0xFF5A20, 0xFFC890, 1.10f, 0x8C7C88, 0.40f, 0x180E0C, 0x30343C))
        fun of(depth: Int) = ALL[depth % ALL.size]
    }
}

/** Un objet posé pour toujours. */
internal class Prop(val kind: Int, val x: Float, val y: Float, val z: Float, val s: Float, val q: FloatArray, val tint: Int, val more: Float = 0f)
/** Une lumière : place, portée, couleur, force ; [flick] : elle vacille ; [of] : le bloc qui la porte, elle s'éteint avec lui ; [gate] : elle attend que la porte s'ouvre. */
internal class Glow(val x: Float, val y: Float, val z: Float, val r: Float, val color: Int, val k: Float, val flick: Float = 0f, val halo: Float = 0f, val of: Block? = null, val gate: Boolean = false)

internal fun quat(yaw: Float = 0f, rx: Float = 0f, rz: Float = 0f): FloatArray {
    val a = sin(yaw / 2f); val b = cos(yaw / 2f); val c = sin(rx / 2f); val d = cos(rx / 2f); val e = sin(rz / 2f); val f = cos(rz / 2f)
    // yaw * rx * rz
    val x0 = b * c; val y0 = a * d; val z0 = -a * c; val w0 = b * d; return floatArrayOf(x0 * f + y0 * e, y0 * f - x0 * e, w0 * e + z0 * f, w0 * f - z0 * e)
}

// ===========================================================================
// « Mine de rien » — un lieu prêt à dessiner : le sol et la masse de roche d'un seul tenant, les pierres des murs, les boiseries, les
// lanternes et les cristaux, et le plan des ombres douces au pied des blocs. Construit hors du fil de rendu.
// ===========================================================================
internal class MineScene(val sim: MineSim?, val look: MineLook, @Volatile var ticket: Int, val depth: Int = 0, seed: Int = 1) {
    companion object { const val MAP = 72; private const val C = MinePlan.C; private const val CELL = 0.32f
        const val HALL_W = 9; const val HALL_H = 8
        /** Les lanternes de la porte : hauteur, avance devant les montants. */
        const val LAMP_Y = 1.98f; const val LAMP_Z = 0.33f
        private fun ss(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    }
    val hall get() = sim == null
    private val plan = sim?.plan; val w = plan?.w ?: HALL_W; val h = plan?.h ?: HALL_H
    private val rnd = Random(seed * 7 + 3)
    private fun f() = rnd.nextFloat()
    fun cx(i: Int) = (i - (w - 1) / 2f) * C; fun cz(j: Int) = (j - (h - 1) / 2f) * C
    private fun inside(i: Int, j: Int): Boolean = if (plan != null) plan.inside(i, j) else { val u = (i - (w - 1) / 2f) / (w / 2f); val v = (j - (h - 1) / 2f) / (h / 2f); u * u + v * v < 0.92f || (j >= h - 3 && abs(u) < 0.86f && j < h) }
    private fun corridor(i: Int, j: Int) = plan != null && i == plan.exitI && j <= plan.exitJ && j > plan.exitJ - 5
    private fun open(i: Int, j: Int) = inside(i, j) || corridor(i, j)

    val x0 = cx(0) - 5.2f; val z0 = cz(0) - 6.4f; val sx = (w - 1) * C + 10.4f; val sz = (h - 1) * C + 11.4f
    val span = max(sx, sz)
    val props = ArrayList<Prop>(); val glows = ArrayList<Glow>()
    val land: FloatBuffer; val landIx: ShortBuffer; val landCount: Int
    /** Plan des ombres douces : hauteur des blocs, dehors, ballast, éboulis. */
    val map: ByteBuffer = ByteBuffer.allocateDirect(MAP * MAP * 4).order(ByteOrder.nativeOrder()); private val px = ByteArray(MAP * MAP * 4); private val base = FloatArray(MAP * MAP); private val rub = FloatArray(MAP * MAP); @Volatile var mapDirty = true

    /** Distance au bord de ce qui est ouvert : positive dans la roche. */
    private fun edge(x: Float, z: Float): Float {
        val i0 = Math.round(x / C + (w - 1) / 2f); val j0 = Math.round(z / C + (h - 1) / 2f); val hf = C * 0.5f
        if (open(i0, j0)) { var d = 9f; for (j in j0 - 1..j0 + 1) for (i in i0 - 1..i0 + 1) if (!open(i, j)) { val dx = max(0f, abs(x - cx(i)) - hf); val dz = max(0f, abs(z - cz(j)) - hf); d = min(d, sqrt(dx * dx + dz * dz)) }; return -d }
        var d = 6f; for (j in j0 - 5..j0 + 5) for (i in i0 - 5..i0 + 5) if (open(i, j)) { val dx = max(0f, abs(x - cx(i)) - hf); val dz = max(0f, abs(z - cz(j)) - hf); d = min(d, sqrt(dx * dx + dz * dz)) }; return d
    }
    /** Hauteur des murs : hauts au fond, bas devant (l'œil passe par-dessus). */
    private fun wallTop(x: Float, z: Float): Float {
        val v = (z - cz(0)) / ((h - 1) * C); if (hall || plan == null) return 5.6f - 5.5f * ss(0.45f, 0.95f, v)
        // (un simple talus devant la porte, sous les ressauts : rien ne la cache)
        val dx = abs(x - cx(plan.exitI)) / C; val dz = (z - cz(plan.exitJ)) / C; val low = ss(3.0f, 2.3f, dx) * ss(0.4f, 1.0f, dz) * ss(5.2f, 4.4f, dz); return (4.8f - 3.9f * ss(0.40f, 1.0f, v)) * (1f - low) + 0.45f * low
    }
    private fun height(x: Float, z: Float): Float {
        val d = edge(x, z); val bump = (noise3(x * 0.55f, 0f, z * 0.55f, 3) - 0.5f) * 0.13f + (noise3(x * 1.7f, 3f, z * 1.7f, 4) - 0.5f) * 0.05f; if (d <= 0f) return bump * ss(0f, -0.4f, d - 0.4f)
        val rough = (noise3(x * 0.8f, 1f, z * 0.8f, 5) - 0.5f) * 1.5f + (noise3(x * 2.1f, 2f, z * 2.1f, 6) - 0.5f) * 0.55f; return bump + wallTop(x, z) * ss(0.12f, 1.9f, d + rough * 0.35f) * (0.92f + 0.10f * rough) + rough * 0.5f * ss(0.8f, 2.5f, d)
    }

    // ------------------------------------------------------------------ ombres au pied des blocs
    private fun shadeAll() { for (j in 0 until MAP) for (i in 0 until MAP) texel(i, j); mapDirty = true }
    private fun texel(i: Int, j: Int) {
        val k = j * MAP + i; val x = x0 + (i + 0.5f) / MAP * span; val z = z0 + (j + 0.5f) / MAP * span; var a = base[k]; val s = sim
        if (s != null) { val ci = s.plan.col(x); val cj = s.plan.row(z); for (q in cj - 1..cj + 1) for (p in ci - 1..ci + 1) { val t = tops[(q + 1).coerceIn(0, h + 1) * (w + 2) + (p + 1).coerceIn(0, w + 1)]; if (t <= 0f) continue; val dx = x - cx(p); val dz = z - cz(q); a = max(a, t / 3f * ss(0.98f, 0.52f, sqrt(dx * dx + dz * dz))) } }
        px[k * 4] = (255f * a.coerceIn(0f, 1f)).toInt().toByte(); px[k * 4 + 3] = (255f * rub[k].coerceIn(0f, 1f)).toInt().toByte()
    }
    private val tops: FloatArray by lazy { FloatArray((w + 2) * (h + 2)).also { t -> sim?.blocks?.forEach { b -> val k = (b.spot.j + 1) * (w + 2) + b.spot.i + 1; t[k] = max(t[k], (b.spot.level + 1) * 1.08f) } } }
    /** Un bloc a sauté : son ombre s'en va, des éclats restent. */
    fun broke(b: Block) {
        val s = sim ?: return; val t = s.blocks.filter { it.alive && it.spot.i == b.spot.i && it.spot.j == b.spot.j }.size * 1.08f; tops[(b.spot.j + 1) * (w + 2) + b.spot.i + 1] = t; val r = (1.5f / span * MAP).toInt() + 1; val ci = ((b.x - x0) / span * MAP).toInt(); val cj = ((b.z - z0) / span * MAP).toInt()
        for (j in max(0, cj - r)..min(MAP - 1, cj + r)) for (i in max(0, ci - r)..min(MAP - 1, ci + r)) { val dx = x0 + (i + 0.5f) / MAP * span - b.x; val dz = z0 + (j + 0.5f) / MAP * span - b.z; if (t <= 0f) rub[j * MAP + i] = max(rub[j * MAP + i], ss(0.95f, 0.25f, sqrt(dx * dx + dz * dz))); texel(i, j) }; mapDirty = true
    }
    fun mapBytes(): ByteBuffer { map.position(0); map.put(px).position(0); return map }

    // ------------------------------------------------------------------ poser
    private val K = MineKinds
    private fun put(id: String, x: Float, y: Float, z: Float, s: Float = 1f, yaw: Float = 0f, rx: Float = 0f, rz: Float = 0f, tint: Int = 0xFFFFFF, more: Float = 0f) { props.add(Prop(K.ix(id), x, y, z, s, quat(yaw, rx, rz), tint, more)) }
    private fun shade(c: Int, k: Float): Int {
        val r = min(255, (((c shr 16) and 255) * k).toInt()); val g = min(255, (((c shr 8) and 255) * k).toInt()); val b = min(255, ((c and 255) * k).toInt()); return (r shl 16) or (g shl 8) or b
    }
    private fun wallRock(x: Float, y: Float, z: Float, s: Float) = put("rock${rnd.nextInt(MineKinds.ROCKS)}", x, y, z, s, f() * TWO_PI, (f() - 0.5f) * 0.5f, (f() - 0.5f) * 0.5f, shade(look.wall, 0.80f + 0.34f * f()))
    /** La roche mère : une masse ronde et lisse, qui se fond dans la suivante. [low] : un simple ressaut, devant. */
    private fun bed(x: Float, y: Float, z: Float, s: Float, low: Boolean = false) = put(if (low) "sill${rnd.nextInt(MineKinds.SILLS)}" else "bed${rnd.nextInt(MineKinds.BEDS)}", x, y, z, s, f() * TWO_PI, tint = shade(look.bed, 0.94f + 0.12f * f()))
    private fun lamp(x: Float, y: Float, z: Float, k: Float = 1f) { put("lantern", x, y, z, 1f, f() * 6f); glows.add(Glow(x, y - 0.38f, z, 6.6f, 0xFFB468, 3.1f * k, 0.06f, 0.95f)) }
    private fun crystals(x: Float, z: Float, s: Float, y: Float = 0f) { put("cluster${rnd.nextInt(3)}", x, y, z, s, f() * TWO_PI, tint = look.vein); glows.add(Glow(x, y + 0.75f * s, z, 3.4f * s, look.vein, 1.5f, 0.02f, 0.8f * s)) }
    /** Un portique contre un mur : deux montants, une poutre, des lanternes. */
    private fun frame(ax: Float, az: Float, bx: Float, bz: Float, top: Float) {
        val dx = bx - ax; val dz = bz - az; val l = sqrt(dx * dx + dz * dz); val yaw = atan2(-dz, dx); val s = top / 3.2f; for (e in 0..1) put("post", if (e == 0) ax else bx, -0.05f, if (e == 0) az else bz, s, yaw)
        // les poutres se touchent bout à bout (1,025 : demi-longueur du modèle) : si elles se recouvraient, leurs faces se disputeraient l'image
        val n = max(1, kotlin.math.ceil(l / 1.9f).toInt()); val step = (l + 0.14f) / n; for (k in 0 until n) { val t = ((k + 0.5f) * step - 0.07f) / l; put("beam", ax + dx * t, top + 0.12f, az + dz * t, step / 2f / 1.025f, yaw) }
        val m = max(1, (l / 2.9f).toInt()); for (k in 0 until m) { val t = (k + 0.5f) / m; val ox = sin(yaw); val oz = cos(yaw); lamp(ax + dx * t + ox * 0.05f, top - 0.03f, az + dz * t + oz * 0.05f, if (m > 1) 0.85f else 1f) }
    }

    private fun gallery(p: MinePlan) {
        // les rails, leurs butoirs, les trémies
        val o = FloatArray(4); val m = (p.railLen / 0.46f).toInt(); for (k in 0..m) { p.railAt(k * p.railLen / m, o); val yaw = atan2(o[2], o[3]); put("sleeper", o[0], 0.005f, o[1], 1f, yaw + (f() - 0.5f) * 0.07f, tint = 0xFFFFFF); put("rail", o[0], 0f, o[1], 1f, yaw) }
        for (e in 0..1) { p.railAt(if (e == 0) 0f else p.railLen, o); val yaw = atan2(o[2], o[3]); put("buffer", o[0], 0f, o[1], 1f, if (e == 0) yaw else yaw + PI_F); put("hopper", p.hopX[e], 0f, p.hopZ[e], 1f, yaw); for (k in 0..11) { val a = k * 2.4f; val r = 0.10f * sin(k * 1.7f) + 0.27f; put("chunk${k % 3}", p.hopX[e] + cos(a) * r, 0.34f + 0.06f * f(), p.hopZ[e] + sin(a) * r * 1.2f, 0.20f + 0.10f * f(), f() * 6f, tint = shade(look.rock, 0.8f + 0.3f * f())) } }
        fun busy(x: Float, z: Float, r: Float): Boolean { for (e in 0..1) if ((x - p.hopX[e]) * (x - p.hopX[e]) + (z - p.hopZ[e]) * (z - p.hopZ[e]) < r * r) return true; for (e in 0..1) { p.railAt(if (e == 0) 0f else p.railLen, o); if ((x - o[0]) * (x - o[0]) + (z - o[1]) * (z - o[1]) < 0.9f) return true }; return false }
        // les portiques : le long des bords droits, au fond et sur les côtés
        val taken = HashSet<Int>()
        for (j in 1 until h) { var i = 0; while (i < w) { if (inside(i, j) && !open(i, j - 1)) { var e = i; while (e + 1 < w && inside(e + 1, j) && !open(e + 1, j - 1)) e++; if (e - i >= 1) { val z = cz(j) - C * 0.5f - 0.06f; frame(cx(i) - 0.42f, z, cx(e) + 0.42f, z, 2.75f + 0.25f * f()); for (k in i..e) taken.add((j - 1) * w + k) }; i = e + 1 } else i++ } }
        for (s in intArrayOf(-1, 1)) for (i in 0 until w) { var j = 0; while (j < h * 0.50f) { if (inside(i, j) && !open(i + s, j)) { var e = j; while (e + 1 < h * 0.50f && inside(i, e + 1) && !open(i + s, e + 1)) e++; val x = cx(i) + s * (C * 0.5f + 0.06f); if (e - j >= 2 && !busy(x, cz(j), 1.2f) && !busy(x, cz(e), 1.2f)) { frame(x, cz(j) - 0.42f, x, cz(e) + 0.42f, 2.7f); for (k in j..e) taken.add(k * w + i + s) }; j = e + 1 } else j++ } }
        // le portail de la sortie
        run { val x = p.x(p.exitI); val z = p.z(p.exitJ) + C * 0.42f; for (s in intArrayOf(-1, 1)) { put("post", x + s * 0.80f, 0f, z, 0.80f, 0f); put("brace", x + s * 0.72f, 1.55f, z, 0.9f, -s * PI_F / 2f) }; put("beam", x, 2.56f, z + 0.02f, 1.06f)
            for (k in 1..3) { bed(x - 0.62f, 2.62f + 0.1f * k, z - k * 1.15f, 0.95f); bed(x + 0.66f, 2.70f + 0.1f * k, z - 0.4f - k * 1.15f, 0.92f) }
            // ses lanternes, éteintes tant qu'elle est fermée, et la clarté du tunnel derrière elle
            for (s in intArrayOf(-1, 1)) { put("bracket", x + s * 0.80f, LAMP_Y + 0.06f, z + 0.10f); glows.add(Glow(x + s * 0.80f, LAMP_Y - 0.38f, z + LAMP_Z + 0.10f, 5.6f, 0xFFB060, 3.0f, 0.05f, 1.5f, gate = true)) }
            glows.add(Glow(x, 1.35f, z - 1.35f, 7.5f, 0xFFB868, 6.0f, 0.03f, 1.2f, gate = true)) }
        // les murs : la roche mère, d'une seule coulée, basse devant, haute au fond ; rien d'autre au bord que du petit matériel de mineur
        var stuff = 0; val things = listOf("planks", "rope", "planks", "rope").shuffled(rnd)
        for (j in h + 1 downTo -2) for (i in -2..w + 1) {   // (de l'avant vers le fond : ce qui est caché n'est pas calculé)
            if (open(i, j)) continue; var near = 9; for (b in -2..2) for (a in -2..2) if (open(i + a, j + b)) near = min(near, max(abs(a), abs(b))); if (near > 2) continue; val x = cx(i); val z = cz(j); if (busy(x, z, 1.15f)) continue
            // (devant la porte aussi, la roche reste basse : rien ne la cache)
            val v = j / (h - 1f); val front = v > 0.62f || (j > p.exitJ && j <= p.exitJ + 4 && abs(i - p.exitI) <= 2); var gx = 0f; var gz = 0f; for (b in -1..1) for (a in -1..1) if (open(i + a, j + b)) { gx += a; gz += b }; val gl = sqrt(gx * gx + gz * gz).coerceAtLeast(1e-3f); gx /= gl; gz /= gl; val beam = (j * w + i) in taken; val gate = abs(i - p.exitI) == 1 && j <= p.exitJ
            if (near == 1) {
                val prop = !gate && !beam && !front && f() < 0.10f && stuff < things.size; if (prop) put(things[stuff++], x + gx * 0.30f, 0f, z + gz * 0.30f, 1f, f() * 6f)
                val back = if (beam) 0.60f else if (gate) 0.36f else if (prop) 0.62f else 0.26f; bed(x - gx * back, if (front) -0.10f else -0.16f, z - gz * back, if (front) 0.74f + 0.14f * f() else 0.98f + 0.16f * f(), front)
                if (!front) { bed(x - gx * (back + 0.50f), 1.45f, z - gz * (back + 0.50f), 1.02f + 0.16f * f()); if (v < 0.35f && !(j > p.exitJ && j <= p.exitJ + 5 && abs(i - p.exitI) <= 4)) bed(x - gx * (back + 0.95f), 2.70f, z - gz * (back + 0.95f), 1.15f + 0.2f * f()) }
            } else if (f() < 0.85f) { val g = wallTop(x, z); bed(x + (f() - 0.5f) * 0.4f, if (front) 0f else g * (0.40f + 0.25f * f()), z + (f() - 0.5f) * 0.4f, if (front) 1.25f + 0.35f * f() else 1.6f + 0.5f * f(), front) }
        }
        // la couleur de la galerie vient des filons, qui se cassent : jamais des murs
        val lit = ArrayList<Block>(); for (b in sim!!.blocks) if (b.spot.rock == Rock.VEIN && lit.size < 6 && lit.none { (it.x - b.x) * (it.x - b.x) + (it.z - b.z) * (it.z - b.z) < 7f }) { lit.add(b); glows.add(Glow(b.x, 1.05f, b.z, 3.2f, look.vein, 1.3f, 0.02f, of = b)) }
        // cailloux semés le long des murs, des rails, un peu partout
        for (k in 0 until 170) { val x = x0 + 4f + f() * (sx - 8f); val z = z0 + 5f + f() * (sz - 9f); val i = p.col(x); val j = p.row(z); if (!open(i, j)) continue; val d = -edge(x, z); if (d > 0.55f && f() > 0.30f) continue; put(if (f() < 0.6f) "pebble" else "chunk${rnd.nextInt(3)}", x, -0.01f, z, 0.07f + 0.17f * f() * f(), f() * TWO_PI, tint = shade(look.rock, 0.75f + 0.4f * f())) }
    }

    /** Où se tient le squelette dans la salle des trouvailles, et vers où il regarde. */
    val boneX = -0.55f; val boneZ = -0.75f; val boneYaw = 1.02f; val boneS = 0.92f
    /** Les places des fossiles : x, y, z et inclinaison. */
    val shelf = Array(MineKinds.FOSSILS) { val a = it * 0.95f; floatArrayOf(2.10f + 0.86f * (it % 3) - (if (it > 2) -0.42f else 0f), if (it > 2) 1.04f else 0.42f, -2.35f - (if (it > 2) 0.45f else 0f) + 0.02f * a) }
    /** Le mur du fond de la salle : ses pierres hautes restent derrière la poutre. */
    private fun v0(z: Float) = z < cz(1)
    private fun hall() {
        val top = 3.55f; frame(-3.9f, cz(0) - 0.1f, -0.2f, cz(0) - 0.50f, top); frame(0.2f, cz(0) - 0.50f, 3.9f, cz(0) - 0.1f, top)
        // les fossiles : deux planches posées sur des billots
        for (k in 0..2) put("stump", 2.10f + 0.86f * k, 0f, -2.35f, 1.0f, k * 2f); put("crate", 2.55f, 0f, -3.02f, 1.12f, 0.1f); put("crate", 3.40f, 0f, -3.02f, 1.12f, -0.08f); put("crate", 1.72f, 0f, -3.05f, 1.05f, 0.2f)
        put("planks", -3.7f, 0f, 0.9f, 1f, 1.2f); put("barrel", -4.0f, 0f, -1.0f, 1.1f); lamp(-4.0f, 1.48f, -1.0f, 0.9f); put("rope", 3.7f, 0f, 0.6f, 1f, 2f); put("shovel", -3.45f, 0f, -2.0f, 1f, 0.5f, -0.22f)
        crystals(-3.1f, -2.75f, 1.05f); crystals(4.35f, -0.75f, 0.95f); crystals(-4.3f, 2.3f, 0.9f); crystals(4.4f, 2.5f, 1.0f)
        // devant : le coffre ouvert et ses pierres, une lanterne sur un billot, un seau
        run { val x = -0.80f; val z = 1.62f; val yw = 0.30f; val g = 1.15f; put("chest", x, 0f, z, g, yw); props.add(Prop(K.ix("lid"), x - sin(yw) * 0.29f * g, 0.435f * g, z - cos(yw) * 0.29f * g, g, quat(yw, -1.85f), 0xFFFFFF))
            val c = intArrayOf(0xF0242C, 0xFF9A1C, 0x32B4F4, 0x38D070, 0xC060F0, 0xFFD23C); for (k in 0..13) { val u = ((k % 5) - 2) * 0.115f * g; val v = ((k / 5) - 1) * 0.13f * g; put("gem${k % 2}", x + u * cos(yw) + v * sin(yw), 0.36f * g + 0.05f * f(), z - u * sin(yw) + v * cos(yw), 0.20f + 0.05f * f(), f() * 6f, (f() - 0.5f) * 0.9f, tint = c[(k * 5 + k / 5) % 6]) }
            for (k in 0..4) put("gem${k % 2}", x - 0.55f + 0.33f * k, 0f, z + 0.52f + 0.16f * sin(k * 2.1f), 0.15f + 0.04f * f(), f() * 6f, tint = c[k]) }
        put("stump", -2.05f, 0f, 1.75f, 1.0f, 1f); lamp(-2.05f, 1.02f, 1.75f, 0.55f); put("bucket", 1.55f, 0f, 1.75f, 1f, 2f)
        // l'estrade de sable
        for (k in 0 until 26) { val a = k * TWO_PI / 26f; val r = 1f + 0.05f * sin(k * 2.3f); put(if (k % 3 == 0) "chunk1" else "pebble", boneX + cos(a) * 2.65f * r, -0.02f, boneZ + sin(a) * 1.75f * r, 0.22f + 0.14f * f(), f() * 6f, tint = shade(look.rock, 0.85f + 0.3f * f())) }
        for (j in -3..h + 1) for (i in -3..w + 2) { if (open(i, j)) continue; var near = 9; for (b in -3..3) for (a in -3..3) if (open(i + a, j + b)) near = min(near, max(abs(a), abs(b))); if (near > 3) continue; val x = cx(i); val z = cz(j); val front = j > h - 3; val g = wallTop(x, z); if (front && abs(x) < 4.4f) continue
            if (near == 1) { wallRock(x, -0.12f, z - (if (front) 0f else 0.35f), if (front) 0.8f + 0.3f * f() else 1.3f + 0.4f * f()); if (!front) { wallRock(x, 1.35f, z - 0.75f, 1.3f + 0.4f * f()); wallRock(x + 0.3f, 2.9f, z - (if (v0(z)) 1.75f else 0.9f), 1.4f + 0.4f * f()) } } else if (f() < 0.8f) wallRock(x + (f() - 0.5f) * 0.7f, if (front) 0f else g * (0.40f + 0.45f * f()), z + (f() - 0.5f) * 0.7f, if (front) 0.9f + 0.6f * f() else 1.7f + 0.9f * f()) }
        for (k in 0 until 90) { val x = x0 + 4f + f() * (sx - 8f); val z = z0 + 5f + f() * (sz - 9f); if (edge(x, z) < 0f && edge(x, z) > -0.8f) put(if (f() < 0.6f) "pebble" else "chunk${rnd.nextInt(3)}", x, -0.01f, z, 0.07f + 0.17f * f() * f(), f() * TWO_PI, tint = shade(look.rock, 0.75f + 0.4f * f())) }
    }

    // (en dernier : tout ce qui précède doit exister)
    init {
        val nx = (sx / CELL).toInt() + 1; val nz = (sz / CELL).toInt() + 1; val g = FloatArray(nx * nz)
        for (j in 0 until nz) for (i in 0 until nx) g[j * nx + i] = height(x0 + i * CELL, z0 + j * CELL)
        land = ByteBuffer.allocateDirect(nx * nz * 24).order(ByteOrder.nativeOrder()).asFloatBuffer()
        for (j in 0 until nz) for (i in 0 until nx) { val a = g[j * nx + min(nx - 1, i + 1)] - g[j * nx + max(0, i - 1)]; val b = g[min(nz - 1, j + 1) * nx + i] - g[max(0, j - 1) * nx + i]; val ax = -a / (2f * CELL); val az = -b / (2f * CELL); val l = 1f / sqrt(ax * ax + az * az + 1f); land.put(x0 + i * CELL).put(g[j * nx + i]).put(z0 + j * CELL).put(ax * l).put(l).put(az * l) }
        land.position(0); landCount = (nx - 1) * (nz - 1) * 6; landIx = ByteBuffer.allocateDirect(landCount * 2).order(ByteOrder.nativeOrder()).asShortBuffer()
        for (j in 0 until nz - 1) for (i in 0 until nx - 1) { val a = j * nx + i; for (k in intArrayOf(a, a + nx, a + nx + 1, a, a + nx + 1, a + 1)) landIx.put(k.toShort()) }; landIx.position(0)
        for (j in 0 until MAP) for (i in 0 until MAP) {
            val x = x0 + (i + 0.5f) / MAP * span; val z = z0 + (j + 0.5f) / MAP * span; val d = edge(x, z); val o = (j * MAP + i) * 4; base[j * MAP + i] = 0.30f * ss(-0.42f, 0.10f, d); px[o + 1] = (255f * ss(0.5f, 3.6f, d)).toInt().toByte()
            var rd = 9f; if (plan != null) { var k = 0; while (k < plan.rail.size / 2) { val dx = plan.rail[2 * k] - x; val dz = plan.rail[2 * k + 1] - z; rd = min(rd, dx * dx + dz * dz); k += 2 }; rd = sqrt(rd) }; px[o + 2] = (255f * ss(0.95f, 0.45f, rd)).toInt().toByte()
        }
        shadeAll(); if (plan != null) gallery(plan) else hall()
    }
}
