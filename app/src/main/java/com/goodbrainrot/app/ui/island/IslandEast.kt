package com.goodbrainrot.app.ui.island

import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.TAU
import com.goodbrainrot.app.ui.garden.mixf
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.island.IslandWorld.GRASS
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// L'île d'à côté : la place des nouveaux jeux, à l'est de l'île aux jeux, au bout
// d'un pont en bois à fanions. Six emplacements ([EastWorld.Slot]), chacun lié à
// la route d'un jeu. Un emplacement n'est construit que si son jeu existe (il a
// une entrée dans le menu des jeux) et convient à l'âge du profil ; sinon un
// bosquet ou un pré fleuri pousse à sa place, et aucun chemin n'y mène. Sans
// aucun jeu, il n'y a ni île ni pont.
// Tout est construit dans le repère de l'île (son centre à l'origine) ; le rendu
// la pose en ([EastWorld.X], [EastWorld.Z]).
// ===========================================================================

internal object EastWorld {
    /** Centre de l'île dans le monde. */
    const val X = 19f; const val Z = -0.75f
    /** Ligne (monde) où la mer passe du relief d'une île à celui de l'autre. */
    const val SEAM = X - 9.5f

    // ---- emplacements : route du jeu, centre (repère de l'île), hauteur de la pointe d'étiquette ----
    enum class Slot(val route: String, val x: Float, val z: Float, val r: Float, val tipY: Float, val tipZ: Float, val dotY: Float) {
        THROW("throw", -2.35f, -3.75f, 1.6f, 2.35f, -4.35f, 1.0f),
        JUMP("jump", 2.35f, -3.45f, 1.55f, 3.25f, -3.7f, 1.6f),
        ARENA("arena", -2.4f, -0.35f, 1.5f, 1.5f, -1.45f, 0.6f),
        BALL("ball", 2.4f, -0.2f, 1.55f, 1.55f, -1.3f, 0.6f),
        SLING("sling", -2.25f, 3.35f, 1.5f, 1.55f, 2.75f, 0.6f),
        CUBES("cubes", 2.3f, 3.55f, 1.5f, 3.2f, 3.2f, 1.65f),
        /** Le nid du dragon : un rocher dans la mer, devant l'île. */
        DRAGON("dragon", 0f, 6.75f, 1.25f, 2.75f, 6.5f, 1.1f),
        DUEL("duel", 0f, -3.85f, 0.8f, 0.95f, -3.7f, 0.5f),
        /** La vieille tour de travers, sur son rocher dans la mer ; le balai en fait le tour. */
        BROOM("broom", -2.85f, 6.75f, 1.05f, 2.85f, 6.55f, 1.1f);
        val bit get() = 1 shl ordinal
    }
    fun slotOf(route: String): Slot? = Slot.entries.firstOrNull { it.route == route }
    /** Étiquette, légende, zone de toucher et rebond de chaque emplacement (monde). */
    val PLACES = Array(Slot.entries.size) { i ->
        val s = Slot.entries[i]
        IslandWorld.Place(floatArrayOf(X + s.x, s.tipY, Z + s.tipZ), floatArrayOf(X + s.x * 1.06f, s.dotY, Z + s.z),
            floatArrayOf(X + s.x, GRASS, Z + s.z, s.r), floatArrayOf(s.x, GRASS, s.z))
    }

    // ---- pont (repère de l'île) : de la rive est de l'île aux jeux à la rive ouest de celle-ci ----
    const val BR_X0 = -14.75f; const val BR_X1 = -4.3f; const val BR_Z = 1.3f; const val BR_HW = 0.36f
    fun bridgeY(x: Float): Float { val u = ((x - BR_X0) / (BR_X1 - BR_X0)).coerceIn(0f, 1f); return GRASS + 0.03f + 0.85f * sin(PI.toFloat() * u).pow(1.2f) }

    /** Petite place ronde au milieu de l'île, où arrive le pont. */
    const val SQ_Z = 1.35f; const val SQ_R = 0.78f

    /** Boîtes à cadrer (monde), comme celles de l'île aux jeux. */
    val FIT_PORTRAIT = floatArrayOf(X - 3.7f, X + 3.7f, Z - 5.5f, Z + 8.6f)
    /** Paysage : l'île glisse d'autant vers la droite (unités du monde). */
    const val SLIDE = 0.65f
    val FIT_LANDSCAPE = floatArrayOf(X - 3.9f - 2f * SLIDE, X + 3.9f, Z - 5.5f, Z + 7.5f)

    // ---- contour : une fleur très douce, presque ronde ----
    private const val NA = 1024
    private val outR = FloatArray(NA + 1).also { o ->
        for (i in 0..NA) {
            val a = i.toFloat() / NA * TAU; val c = abs(cos(a)); val s = abs(sin(a))
            val se = ((c / 4.5f).pow(3f) + (s / 5.55f).pow(3f)).pow(-1f / 3f)
            o[i] = se + 0.1f * sin(a * 6f + 0.6f) + (SN.fbm(cos(a) * 2f + 9f, sin(a) * 2f + 3f, 3, 47) - 0.5f) * 0.3f
        }
        o[NA] = o[0]
    }
    fun outline(a: Float): Float {
        var t = a / TAU; t -= kotlin.math.floor(t)
        val f = t * NA; val i = f.toInt().coerceIn(0, NA - 1); val k = f - i
        return outR[i] + (outR[i + 1] - outR[i]) * k
    }
    fun sandWidth(a: Float): Float { val s = sin(a); return 0.32f + 0.62f * sstep(0.25f, 0.9f, s) }

    const val HILL_X = -2.45f; const val HILL_Z = -4.15f; const val HILL_R = 1.75f; const val HILL_H = 0.55f
    fun hill(x: Float, z: Float): Float {
        val dx = x - HILL_X; val dz = z - HILL_Z; val d2 = (dx * dx + dz * dz) / (HILL_R * HILL_R)
        if (d2 >= 1f) return 0f
        val k = 1f - d2; return HILL_H * k * k * (1.6f - 0.6f * k)
    }
    /** Hauteur du sol (repère de l'île) ; [mask] : emplacements présents (la butte de neige n'existe qu'avec le sien). */
    fun height(x: Float, z: Float, mask: Int): Float {
        val a = atan2(z, x); val e = sqrt(x * x + z * z) - outline(a)
        var h = IslandWorld.edgeHeight(e, sandWidth(a))
        if (e < -IslandWorld.EDGE && mask and Slot.THROW.bit != 0) h += hill(x, z)
        if (mask and Slot.DRAGON.bit != 0) { val d = sqrt((x - Slot.DRAGON.x).pow(2) + (z - Slot.DRAGON.z).pow(2)); if (d < 1.6f) h = maxOf(h, 0.25f - (d / 0.95f).pow(2) * 0.27f) }
        if (mask and Slot.BROOM.bit != 0) { val dx = x - Slot.BROOM.x; val dz = z - Slot.BROOM.z; val d2 = dx * dx + dz * dz; if (d2 < 2.4f) h = kotlin.math.max(h, 0.25f - d2 / 0.80f * 0.27f) }
        return h
    }
    /** Vrai si le point (monde) est en pleine mer près de cette île, loin du pont : le dauphin peut y sauter. */
    fun deepSea(wx: Float, wz: Float, mask: Int): Boolean {
        val x = wx - X; val z = wz - Z
        if (x !in -13f..14f || z !in -13f..17f || onBridge(wx, wz)) return false
        for (k in 0 until 4) if (height(x + (if (k == 0) 0.45f else if (k == 1) -0.45f else 0f), z + (if (k == 2) 0.45f else if (k == 3) -0.45f else 0f), mask) > -0.04f) return false
        return true
    }
    fun onBridge(wx: Float, wz: Float) = wx - X in BR_X0 - 0.3f..BR_X1 + 0.2f && abs(wz - Z - BR_Z) < 0.95f

    /** Contour pour cadrer l'île (monde), 32 points x, y, z. */
    val OUTLINE: FloatArray by lazy {
        FloatArray(32 * 3).also { o -> for (i in 0 until 32) {
            val a = -PI.toFloat() + i * TAU / 32f; val r = outline(a) + 0.5f * sandWidth(a)
            o[i * 3] = X + cos(a) * r; o[i * 3 + 1] = 0.3f; o[i * 3 + 2] = Z + sin(a) * r
        } }
    }

    // ---- constantes partagées par la construction et l'animation (repère de l'île) ----
    /** Tour des étoiles : pied, hauteur ; nuages où saute la grenouille (x, y, z). */
    const val TW_X = 2.75f; const val TW_Z = -3.95f; const val TW_H = 2.05f
    val CLOUDS = arrayOf(floatArrayOf(1.45f, 0.72f, -2.75f), floatArrayOf(2.45f, 1.12f, -2.65f), floatArrayOf(3.45f, 1.55f, -2.95f))
    const val ARENA_R = 0.92f
    const val RING_R = 0.88f; const val BALL_R = 0.4f
    /** Lance-pierre et tour de briques. */
    const val SL_X = -3.2f; const val SL_Z = 3.6f; const val SL_Y = 1.12f
    const val BK_X = -1.3f; const val BK_Z = 3.3f
    /** Îlot volant : hauteur de sa pelouse, moyeu du moulin (depuis le centre de l'îlot). */
    const val FL_Y = 1.7f
    val MILL = floatArrayOf(-0.1f, 0.86f, 0.0f)
    val YETI = floatArrayOf(-2.05f, -3.55f)
}

/** Géométrie de l'île d'à côté pour un ensemble de jeux présents (voir [EastWorld]) ; construite hors du fil GL. */
internal class EastModel private constructor(val mask: Int) {
    lateinit var ground: IMesh; lateinit var decor: IMesh; lateinit var bridge: IMesh
    val still = arrayOfNulls<IMesh>(EastWorld.Slot.entries.size)
    lateinit var seaW: IMesh; lateinit var seaE: IMesh
    lateinit var heights: ByteBuffer
    // pièces animées
    lateinit var bear: IMesh; lateinit var chick: IMesh; lateinit var bat: IMesh
    lateinit var crowdA: IMesh; lateinit var crowdB: IMesh
    lateinit var frog: IMesh; lateinit var star: IMesh; lateinit var cloud: IMesh
    lateinit var yeti: IMesh; lateinit var club: IMesh; lateinit var snow: IMesh
    lateinit var sticky: IMesh
    lateinit var melon: IMesh; lateinit var brick: IMesh; lateinit var stick: IMesh
    lateinit var sails: IMesh; lateinit var sheep: IMesh
    lateinit var wyrm: IMesh; lateinit var wingL: IMesh; lateinit var wingR: IMesh
    lateinit var flyer: IMesh

    private val kit = IslandModel(land = { x, z -> EastWorld.height(x, z, mask) })
    private val occ get() = kit.occ
    fun has(s: EastWorld.Slot) = mask and s.bit != 0

    companion object {
        @Volatile private var cached: EastModel? = null
        private val lock = Any()
        fun ready(mask: Int): EastModel? = cached?.takeIf { it.mask == mask }
        fun obtain(mask: Int): EastModel {
            ready(mask)?.let { return it }
            synchronized(lock) {
                ready(mask)?.let { return it }
                return EastModel(mask).also { it.build(); cached = it }
            }
        }
        private val BRICKS = intArrayOf(0xF0483E, 0x3E8EF0, 0xFFC531, 0x45C15A)
        private val PASTEL = intArrayOf(0xFF8FA8, 0x7FD6C8, 0xB79BF2, 0xFFD166, 0x7FB8F5, 0xFFA673)
    }

    private fun build() {
        val t0 = System.nanoTime()
        val g = IB(); val d = IB(); val br = IB(); val s = Array(still.size) { IB() }
        val all = EastWorld.Slot.entries
        val hm = kit.job { heights = heightTex() }
        val mv = kit.job { movers() }
        ground(g); bridge(br); middle(d); shore(d)
        for (k in all) if (!has(k) && k != EastWorld.Slot.DRAGON && k != EastWorld.Slot.BROOM) grove(d, k)
        if (has(EastWorld.Slot.THROW)) snowHill(s[0])
        if (has(EastWorld.Slot.JUMP)) starTower(s[1])
        if (has(EastWorld.Slot.ARENA)) arena(s[2])
        if (has(EastWorld.Slot.BALL)) village(s[3])
        if (has(EastWorld.Slot.SLING)) meadow(s[4])
        if (has(EastWorld.Slot.CUBES)) floating(s[5])
        if (has(EastWorld.Slot.DRAGON)) nest(s[6])
        if (has(EastWorld.Slot.DUEL)) duel(s[EastWorld.Slot.DUEL.ordinal])
        if (has(EastWorld.Slot.BROOM)) oldTower(s[EastWorld.Slot.BROOM.ordinal])
        kit.bakeAll(listOf(g, d, br) + s)
        hm.get(); mv.get(); kit.dismiss()
        ground = g.build(); decor = d.build(); bridge = br.build()
        for (i in s.indices) still[i] = if (s[i].empty) null else s[i].build()
        val e = EastWorld.SEAM
        seaW = IB().run { flatQuad((e - 70f) / 2f, 0f, 2f, (e + 70f) / 2f, 0f, 0f, 70f); build() }
        seaE = IB().run { flatQuad((e + 90f) / 2f, 0f, 2f, (90f - e) / 2f, 0f, 0f, 70f); build() }
        android.util.Log.i(IslandModel.TAG, "east built in ${(System.nanoTime() - t0) / 1_000_000} ms, ${ground.tris + decor.tris + bridge.tris + still.sumOf { it?.tris ?: 0 }} triangles, places $mask")
    }

    private fun heightTex(): ByteBuffer {
        val n = IslandModel.HMAP_N; val bb = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder())
        for (j in 0 until n) for (i in 0 until n) {
            val x = EastWorld.SEAM + (i + 0.5f) / n * IslandModel.HMAP_SX - EastWorld.X; val z = IslandModel.HMAP_Z0 + (j + 0.5f) / n * IslandModel.HMAP_SZ - EastWorld.Z
            val q = (((EastWorld.height(x, z, mask).coerceIn(-1f, 1f) + 1f) / 2f) * 65535f).toInt().coerceIn(0, 65535)
            bb.put((q shr 8).toByte()); bb.put((q and 255).toByte()); bb.put(0); bb.put(-1)
        }
        bb.position(0); return bb
    }

    private fun rgb(c: Int) = floatArrayOf(((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f)
    private fun gy(x: Float, z: Float) = EastWorld.height(x, z, mask)

    // ------------------------------------------------------------------ sol : pelouse, neige, chemins de sable
    private val paths: List<FloatArray> by lazy {
        val o = ArrayList<FloatArray>(); val z0 = EastWorld.SQ_Z
        fun p(x0: Float, z: Float, x1: Float, z1: Float) { o.add(floatArrayOf(x0, z, x1, z1)) }
        p(EastWorld.BR_X1 - 0.2f, EastWorld.BR_Z, 0f, z0)
        val far = has(EastWorld.Slot.THROW) || has(EastWorld.Slot.JUMP) || has(EastWorld.Slot.DUEL); val mid = has(EastWorld.Slot.ARENA) || has(EastWorld.Slot.BALL)
        if (far || mid) p(0f, z0, 0f, if (far) -2.5f else -0.2f)
        if (has(EastWorld.Slot.THROW)) p(0f, -2.5f, -1.3f, -3.0f)
        if (has(EastWorld.Slot.JUMP)) p(0f, -2.5f, 1.35f, -2.35f)
        if (has(EastWorld.Slot.DUEL)) p(0f, -2.5f, 0f, -3.1f)
        if (has(EastWorld.Slot.ARENA)) p(0f, -0.2f, -1.5f, -0.2f)
        if (has(EastWorld.Slot.BALL)) p(0f, -0.2f, 1.3f, -0.2f)
        if (has(EastWorld.Slot.SLING)) p(0f, z0, -1.5f, 2.75f)
        if (has(EastWorld.Slot.CUBES)) p(0f, z0, 1.5f, 2.75f)
        o
    }
    private fun onPath(x: Float, z: Float): Float {
        var m = 9f
        for (q in paths) {
            val dx = q[2] - q[0]; val dz = q[3] - q[1]; val t = (((x - q[0]) * dx + (z - q[1]) * dz) / (dx * dx + dz * dz)).coerceIn(0f, 1f)
            val ex = q[0] + dx * t - x; val ez = q[1] + dz * t - z; m = min(m, sqrt(ex * ex + ez * ez))
        }
        m += (SN.fbm(x * 1.1f, z * 1.1f, 2, 63) - 0.5f) * 0.16f
        return max(sstep(0.34f, 0.24f, m), sstep(EastWorld.SQ_R + 0.05f, EastWorld.SQ_R - 0.05f, sqrt(x * x + (z - EastWorld.SQ_Z) * (z - EastWorld.SQ_Z))))
    }

    private fun ground(b: IB) {
        b.owner = 0; b.contact = false
        val cg = rgb(0x9CD45A); val cs = rgb(0x7DBE48); val sand = rgb(0xF4D19C); val wetC = rgb(0xE6B880); val under = rgb(0xD9B47E)
        val snowC = rgb(0xF3F8FF); val lane = rgb(0xF6DDB0)
        val kinds = ArrayList<Int>(); val vals = ArrayList<Float>(); val inner = 58
        for (i in 0 until inner) { kinds.add(0); vals.add((i.toFloat() / inner).pow(0.92f)) }
        for (e in floatArrayOf(-0.32f, -0.25f, -0.2f, -0.165f, -0.143f, -0.13f, -0.118f, -0.103f, -0.086f, -0.067f, -0.047f, -0.028f, -0.012f, -0.003f, 0f)) { kinds.add(1); vals.add(e) }
        for (f in floatArrayOf(0.03f, 0.08f, 0.15f, 0.24f, 0.35f, 0.47f, 0.6f, 0.73f, 0.86f, 1f)) { kinds.add(2); vals.add(f) }
        for (q in floatArrayOf(0.12f, 0.3f, 0.55f, 0.85f, 1.25f, 1.8f)) { kinds.add(3); vals.add(q) }
        val nc = 300; val rows = kinds.size; val cols = nc + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        val frost = has(EastWorld.Slot.THROW)
        for (i in 0 until rows) for (j in 0 until cols) {
            val a = (j % nc).toFloat() / nc * TAU; val r0 = EastWorld.outline(a); val w = EastWorld.sandWidth(a)
            val e = when (kinds[i]) { 0 -> -0.32f - (r0 - 0.32f) * (1f - vals[i]); 1 -> vals[i]; 2 -> vals[i] * w; else -> w + vals[i] }
            // (jamais tout à fait au centre : des triangles sans surface y seraient retournés, et on verrait le dessous de l'île)
            val rad = (r0 + e).coerceAtLeast(0.002f); val x = cos(a) * rad; val z = sin(a) * rad
            var h = IslandWorld.edgeHeight(e, w); if (e < -IslandWorld.EDGE && frost) h += EastWorld.hill(x, z)
            val q = i * cols + j; p[q * 3] = x; p[q * 3 + 1] = h; p[q * 3 + 2] = z; ref[q * 3 + 1] = 1f
            val o = q * 7; at[o + 3] = 1f
            // neige autour de la butte (bord irrégulier), elle déborde un peu sur la plage
            val sd = sqrt((x - EastWorld.HILL_X).pow(2) + (z - EastWorld.HILL_Z).pow(2)) + (SN.fbm(x * 0.9f, z * 0.9f, 3, 71) - 0.5f) * 0.9f
            val sn = if (frost) sstep(2.15f, 1.85f, sd) else 0f
            if (e < -0.002f) {
                val n1 = SN.fbm(x * 0.35f + 4f, z * 0.35f, 3, 5); val n2 = SN.vn(x * 1.3f, z * 1.3f, 7)
                val side = sstep(-IslandWorld.EDGE - 0.02f, -0.02f, e); val k = 0.93f + 0.13f * n1 + 0.04f * n2; val yel = sstep(0.55f, 0.75f, n1) * 0.35f
                val pa = onPath(x, z) * (1f - side)
                val gr = floatArrayOf(mixf(mixf(cg[0], 0.72f, yel), cs[0], side) * k, mixf(mixf(cg[1], 0.86f, yel), cs[1], side) * k, mixf(mixf(cg[2], 0.36f, yel), cs[2], side) * k)
                for (c in 0..2) at[o + c] = mixf(mixf(gr[c], lane[c] * (0.95f + 0.07f * n2), pa), snowC[c] * (0.96f + 0.05f * n2), sn * (1f - 0.5f * pa))
                at[o + 4] = mixf(mixf(1f - 0.25f * side, 0.3f, pa), 0.35f, sn)
            } else if (e <= w) {
                val f = e / w; val wet = sstep(0.7f, 1f, f); val k = 0.96f + 0.07f * SN.fbm(x * 0.7f, z * 0.7f + 3f, 2, 9)
                for (c in 0..2) at[o + c] = mixf(mixf(sand[c], wetC[c], wet) * k, snowC[c], sn * (1f - wet))
                at[o + 4] = 0.3f
            } else { for (c in 0..2) at[o + c] = under[c] }
        }
        val first = b.nv
        b.grid(rows, cols, p, ref, at, true)
        // (au centre, tous les points se confondent : leur normale est donnée à la main)
        for (q in first until first + 2 * cols) { b.v[q * IV + 3] = 0f; b.v[q * IV + 4] = 1f; b.v[q * IV + 5] = 0f }
    }

    // ------------------------------------------------------------------ pont : planches en arche, cordes, fanions, lanternes
    private fun bridge(b: IB) {
        val id = occ.newId(); b.owner = id; b.contact = false
        val x0 = EastWorld.BR_X0; val x1 = EastWorld.BR_X1; val bz = EastWorld.BR_Z; val hw = EastWorld.BR_HW
        val n = 62
        for (i in 0 until n) {
            val x = mixf(x0, x1, (i + 0.5f) / n); val y = EastWorld.bridgeY(x); val sl = (EastWorld.bridgeY(x + 0.05f) - EastWorld.bridgeY(x - 0.05f)) / 0.1f
            val v = hash01(i, 31)
            b.hex(if (v < 0.33f) 0xD9A066 else if (v < 0.66f) 0xCC9057 else 0xE3AE74)
            b.push(); b.translate(x, y, bz); b.rotate(Math.toDegrees(atan2(sl, 1f).toDouble()).toFloat(), 0f, 0f, 1f); b.rotate((v - 0.5f) * 4f, 0f, 1f, 0f)
            b.rbox(0.074f, 0.02f, hw, 0.016f, 1); b.pop()
        }
        val np = 9
        for (side in -1..1 step 2) {
            val z = bz + side * (hw + 0.02f)
            for (i in 0 until np) {
                val x = mixf(x0 + 0.12f, x1 - 0.12f, i / (np - 1f)); val y = EastWorld.bridgeY(x)
                b.hex(0xA8693F); b.tube(x, -0.5f, z, x, y + 0.42f, z, 0.05f, 0.05f, 9, false)
                b.hex(0xF6F4EE); b.paint = IslandModel.GLASS; b.push(); b.translate(x, y + 0.42f, z); b.lathe(floatArrayOf(-0.01f, 0.03f, 0.07f, 0.09f), floatArrayOf(0.062f, 0.066f, 0.045f, 0f), 10); b.pop(); b.paint = 0f
                if (i == np - 1) break
                val xb = mixf(x0 + 0.12f, x1 - 0.12f, (i + 1) / (np - 1f)); val yb = EastWorld.bridgeY(xb)
                // corde qui pend entre deux poteaux, et ses fanions
                val m = 6; var px = x; var py = y + 0.36f
                for (k in 1..m) {
                    val u = k / m.toFloat(); val cx = mixf(x, xb, u); val cy = mixf(y, yb, u) + 0.36f - 0.14f * 4f * u * (1f - u)
                    b.hex(0xF1DDB2); b.tube(px, py, z, cx, cy, z, 0.013f, 0.013f, 5, false)
                    if (k < m) pennant(b, cx, cy, z, PASTEL[(i * 5 + k + (if (side > 0) 2 else 0)) % PASTEL.size])
                    px = cx; py = cy
                }
            }
        }
        for (k in 0 until 6) { val a = mixf(x0, x1, k / 6f); val c = mixf(x0, x1, (k + 1) / 6f); occ.capsule(a, EastWorld.bridgeY(a) - 0.1f, bz, c, EastWorld.bridgeY(c) - 0.1f, bz, 0.22f, id, 0.5f) }
    }

    /** Fanion : petit triangle bombé, qui flotte au vent. */
    private fun pennant(b: IB, x: Float, y: Float, z: Float, c: Int) {
        b.hex(c); b.mat(sway = 0f)
        val i0 = b.vtx(x - 0.075f, y, z, -0.3f, 0.2f, 1f); val i1 = b.vtx(x + 0.075f, y, z, 0.3f, 0.2f, 1f); b.mat(sway = 1.4f); val i2 = b.vtx(x, y - 0.17f, z + 0.02f, 0f, 0.3f, 1f)
        b.tri(i0, i1, i2); b.mat()
    }

    // ------------------------------------------------------------------ petite place et rivage
    private fun middle(b: IB) {
        // fontaine : vasque de pierre claire, eau brillante (les gouttes sont animées)
        val id = occ.newId(); b.owner = id; b.contact = true; val z = EastWorld.SQ_Z
        b.push(); b.translate(0f, GRASS, z)
        b.hex(0xF2EEE6); b.lathe(floatArrayOf(0f, 0.03f, 0.05f, 0.15f, 0.18f, 0.18f, 0.12f), floatArrayOf(0.44f, 0.46f, 0.4f, 0.42f, 0.4f, 0.34f, 0.32f), 30)
        b.hex(0x6FD3E8); b.push(); b.translate(0f, 0.14f, 0f); b.disc(0.34f, 26); b.pop()
        b.hex(0xF2EEE6); b.lathe(floatArrayOf(0.1f, 0.2f, 0.34f, 0.37f, 0.4f, 0.41f), floatArrayOf(0.1f, 0.055f, 0.06f, 0.19f, 0.2f, 0.17f), 22)
        b.hex(0x8FE3F0); b.push(); b.translate(0f, 0.395f, 0f); b.disc(0.175f, 18); b.pop()
        b.pop()
        occ.capsule(0f, GRASS + 0.05f, z, 0f, GRASS + 0.2f, z, 0.34f, id, 0.6f)
        for (k in 0 until 12) { val a = k / 12f * TAU + 0.26f; if (abs(sin(a)) > 0.9f || cos(a) < -0.9f) continue
            flower(b, cos(a) * 0.9f, z + sin(a) * 0.9f, PASTEL[k % PASTEL.size], 0.95f) }
    }

    private fun flower(b: IB, x: Float, z: Float, c: Int, s: Float = 1f) {
        val y = gy(x, z); b.owner = 0; b.contact = false
        b.hex(0x4FA53A); b.tube(x, y - 0.01f, z, x, y + 0.1f * s, z, 0.01f, 0.01f, 5, false)
        b.push(); b.translate(x, y + 0.11f * s, z); b.scale(s, s, s); b.rotate(14f, 1f, 0f, 0f)
        b.hex(c); for (k in 0 until 5) { val a = k / 5f * TAU; b.blob(cos(a) * 0.045f, 0f, sin(a) * 0.045f, 0.04f, 0.018f, 0.04f, 0, 0f, 4, 7) }
        b.hex(0xFFD54A); b.sphere(0f, 0.014f, 0f, 0.028f, 4, 7); b.pop()
    }

    private fun shore(b: IB) {
        kit.palm(b, -3.95f, 1.95f, 2.0f, -0.08f, 0.07f, 11); kit.palm(b, 4.05f, 1.45f, 2.05f, 0.09f, 0.05f, 12)
        kit.bush(b, -4.05f, -1.95f, 0.3f, 0x5DAE44, 101); kit.bush(b, -3.95f, 0.75f, 0.24f, 0x6BBA4C, 102)
        kit.bush(b, 4.1f, -1.75f, 0.3f, 0x58A845, 103); kit.bush(b, 3.95f, 0.75f, 0.2f, 0x6BBA4C, 104)
        kit.bush(b, 0.05f, -4.85f, 0.36f, 0x5DAE44, 105); kit.bush(b, 0.5f, -5.0f, 0.24f, 0x6BBA4C, 106)
        kit.rock(b, 0.35f, 5.75f, 0.24f, 0xF2C79A, 107); kit.rock(b, 0.68f, 5.9f, 0.16f, 0xEDB37E, 108); kit.rock(b, -4.35f, 4.2f, 0.22f, 0xF2C79A, 109)
        for ((k, q) in arrayOf(floatArrayOf(-0.55f, 4.3f), floatArrayOf(0.35f, 3.6f), floatArrayOf(-0.35f, -1.4f), floatArrayOf(0.5f, -3.6f), floatArrayOf(0.6f, 4.75f), floatArrayOf(-0.75f, -4.2f)).withIndex())
            if (!has(EastWorld.Slot.DUEL) || (k != 3 && k != 5)) kit.pebble(b, q[0], q[1], 0.09f, intArrayOf(0xE8463C, 0x3E7FD6, 0xF2C22E, 0x58B04A, 0xEE8A3E, 0x9A7BE0)[k])
        for (k in 0 until 26) {
            val x = (hash01(k, 21) - 0.5f) * 7.6f; val z = (hash01(k, 22) - 0.5f) * 9.6f
            if (onPath(x, z) > 0.02f || EastWorld.Slot.entries.any { (x - it.x).pow(2) + (z - it.z).pow(2) < (it.r + 0.1f).pow(2) }) continue
            flower(b, x, z, PASTEL[k % PASTEL.size], 0.8f)
        }
    }

    /** À la place d'un jeu absent : un bosquet (ou un pré fleuri autour d'un vieux rocher), comme s'il avait toujours été là. */
    private fun grove(b: IB, s: EastWorld.Slot) {
        val cols = intArrayOf(0x58A845, 0x6BBA4C, 0x4E9C3C, 0x86C957, 0xFFB0C4)
        val k0 = s.ordinal
        if (k0 % 2 == 0) for (i in 0 until 6) {
            val a = i / 6f * TAU + k0; val d = s.r * (0.45f + 0.4f * hash01(i, k0))
            kit.roundTree(b, s.x + cos(a) * d, s.z + sin(a) * d, 0.34f + 0.16f * hash01(i, k0 + 9), cols[(i + k0) % 5], 200 + k0 * 9 + i)
        } else {
            kit.rock(b, s.x, s.z - 0.15f, 0.5f, 0xE9E2D6, 260 + k0, 0.8f); kit.rock(b, s.x + 0.5f, s.z + 0.15f, 0.28f, 0xDDD4C6, 261 + k0)
            kit.roundTree(b, s.x - 0.75f, s.z - 0.6f, 0.5f, cols[4], 262 + k0); kit.roundTree(b, s.x + 0.85f, s.z - 0.75f, 0.42f, cols[0], 263 + k0)
        }
        for (i in 0 until 18) { val a = i * 2.4f; val d = s.r * sqrt((i + 1) / 18f)
            flower(b, s.x + cos(a) * d, s.z + sin(a) * d * 0.95f, PASTEL[(i + k0) % PASTEL.size], 0.95f) }
    }

    // ------------------------------------------------------------------ le grand lancer : butte de neige, sapins, blocs de glace
    private fun pine(b: IB, x: Float, z: Float, s: Float) {
        val id = occ.newId(); b.owner = id; b.contact = true; val y = gy(x, z) - 0.02f
        b.push(); b.translate(x, y, z); b.scale(s, s, s)
        b.hex(0x8A5A3A); b.tube(0f, 0f, 0f, 0f, 0.25f, 0f, 0.07f, 0.06f, 8, false)
        for (k in 0 until 3) {
            val y0 = 0.17f + 0.26f * k; val r = 0.4f - 0.1f * k
            b.lathe(floatArrayOf(y0 + 0.04f, y0, y0 + 0.03f, y0 + 0.13f, y0 + 0.28f, y0 + 0.4f), floatArrayOf(0f, r * 0.9f, r, r * 0.66f, r * 0.3f, 0.01f), 18) { u, v, _ ->
                val edge = 0.5f + 0.16f * sin(u * TAU * 5f + k); if (v > edge) b.hex(0xF6FAFF) else b.hex(0x3F9A6B); b.fuzz = 0.5f; b.ao = 1f }
            b.mat()
        }
        b.pop()
        occ.capsule(x, y + 0.25f * s, z, x, y + 0.75f * s, z, 0.27f * s, id)
    }
    private fun snowHill(b: IB) {
        pine(b, -3.55f, -3.75f, 1.05f); pine(b, -3.3f, -4.6f, 1.25f); pine(b, -2.45f, -5.0f, 1.1f); pine(b, -1.45f, -4.7f, 0.9f); pine(b, -3.75f, -2.95f, 0.75f)
        // petit mur de glace, cible de la boule
        for (k in 0 until 5) {
            val id = occ.newId(); b.owner = id; b.contact = true
            val x = -3.05f + (if (k < 3) k * 0.24f else 0.12f + (k - 3) * 0.24f) ; val z = -2.75f; val y = gy(x, z) + 0.1f + (if (k < 3) 0f else 0.2f)
            b.hex(if (k % 2 == 0) 0xA9DDF7 else 0xC4E9FB); b.push(); b.translate(x, y, z); b.rotate(4f * (hash01(k, 3) - 0.5f), 0f, 1f, 0f); b.rbox(0.112f, 0.094f, 0.1f, 0.03f, 2); b.pop()
            occ.sphere(x, y, z, 0.1f, id)
        }
        for (k in 0 until 3) kit.rock(b, -1.35f + 0.2f * k, -2.75f - 0.13f * k, 0.15f - 0.03f * k, 0xF3F8FF, 120 + k, 0.85f)
    }

    // ------------------------------------------------------------------ le saut vers les étoiles : tour lumineuse dans les nuages
    private fun puff(b: IB, x: Float, y: Float, z: Float, s: Float, seed: Int) {
        val top = rgb(0xFFFFFF); val low = rgb(0xE3D3F5)
        for (k in 0 until 6) {
            val a = k / 6f * TAU + seed; val q = if (k == 5) 0f else 1f; val r = s * (if (k == 5) 0.62f else 0.36f + 0.12f * hash01(k, seed))
            b.blob(x + cos(a) * s * 0.55f * q, y + (if (k == 5) 0.1f * s else 0f), z + sin(a) * s * 0.4f * q, r, r * 0.72f, r * 0.9f, 0, 0f, 9, 14) { _, ny, _, _ ->
                val u = sstep(-0.7f, 0.35f, ny); b.cr = mixf(low[0], top[0], u); b.cg = mixf(low[1], top[1], u); b.cb = mixf(low[2], top[2], u); b.fuzz = 0.25f; b.ao = 1f }
        }
        b.mat()
    }
    private fun starTower(b: IB) {
        val id = occ.newId(); b.owner = id; b.contact = true
        val tx = EastWorld.TW_X; val tz = EastWorld.TW_Z; val h = EastWorld.TW_H; val lv = 5
        b.push(); b.translate(tx, GRASS - 0.02f, tz); b.rotate(28f, 0f, 1f, 0f)
        b.hex(0x7E6AD8); b.lathe(floatArrayOf(0f, 0.08f, 0.13f, 0.15f), floatArrayOf(0.62f, 0.63f, 0.58f, 0f), 30)
        fun half(y: Float) = mixf(0.36f, 0.2f, y / h)
        for (i in 0 until lv) {
            val y0 = 0.1f + (h - 0.1f) * i / lv; val y1 = 0.1f + (h - 0.1f) * (i + 1) / lv; val w0 = half(y0); val w1 = half(y1)
            for (c in 0 until 4) {
                val sx = if (c == 0 || c == 3) -1f else 1f; val sz = if (c < 2) -1f else 1f; val nx = if (c < 2) (if (c == 0) 1f else 1f) else -1f; val nz = if (c == 1 || c == 2) 1f else -1f
                b.hex(0xFF8A6B); b.tube(sx * w0, y0, sz * w0, sx * w1, y1, sz * w1, 0.035f, 0.033f, 8, false)
                b.hex(0xFFB59B); b.tube(sx * w0, y0, sz * w0, nx * w1, y1, nz * w1, 0.018f, 0.018f, 6, false)
            }
            // anneau lumineux à chaque étage
            b.hex(0xFFE08A); b.paint = IslandModel.GLASS
            for (c in 0 until 4) { val sx = if (c == 0 || c == 3) -1f else 1f; val sz = if (c < 2) -1f else 1f; val c2 = (c + 1) % 4; val ex = if (c2 == 0 || c2 == 3) -1f else 1f; val ez = if (c2 < 2) -1f else 1f
                b.tube(sx * w1, y1, sz * w1, ex * w1, y1, ez * w1, 0.028f, 0.028f, 7) }
            b.paint = 0f
        }
        // plateau en soucoupe, hublots allumés, flèche
        b.push(); b.translate(0f, h, 0f)
        b.lathe(floatArrayOf(-0.04f, 0f, 0.07f, 0.12f, 0.2f, 0.25f, 0.34f, 0.42f, 0.46f), floatArrayOf(0.2f, 0.36f, 0.47f, 0.47f, 0.34f, 0.31f, 0.2f, 0.08f, 0f), 30) { _, _, y ->
            b.hex(if (y < 0.05f) 0xE5678E else if (y < 0.13f) 0xFFF1F6 else if (y < 0.22f) 0x8AD9F0 else 0xFF8FB0); b.paint = if (y in 0.13f..0.22f) IslandModel.GLASS else 0f; b.ao = 1f }
        b.paint = 0f; b.pop(); b.pop()
        occ.capsule(tx, GRASS, tz, tx, GRASS + h, tz, 0.24f, id, 0.6f); occ.sphere(tx, GRASS + h + 0.12f, tz, 0.42f, id)
        // nuages au pied
        val pid = occ.newId(); b.owner = pid; b.contact = true
        val q = arrayOf(floatArrayOf(1.75f, -4.15f, 0.5f), floatArrayOf(3.6f, -4.15f, 0.46f), floatArrayOf(2.5f, -4.75f, 0.52f), floatArrayOf(3.55f, -3.3f, 0.3f), floatArrayOf(2.1f, -3.45f, 0.3f))
        for ((k, c) in q.withIndex()) { puff(b, c[0], GRASS + c[2] * 0.33f, c[1], c[2], 7 + k); occ.sphere(c[0], GRASS + c[2] * 0.3f, c[1], c[2] * 0.62f, pid, 0.6f) }
    }

    // ------------------------------------------------------------------ l'arène : piste de mousse, gradins pastel
    private fun arena(b: IB) {
        val s = EastWorld.Slot.ARENA; val id = occ.newId(); b.owner = id; b.contact = true
        b.push(); b.translate(s.x, GRASS, s.z)
        val r = EastWorld.ARENA_R
        b.lathe(floatArrayOf(-0.02f, 0.04f, 0.1f, 0.13f, 0.13f, 0.125f), floatArrayOf(r + 0.1f, r + 0.12f, r + 0.1f, r + 0.02f, r - 0.05f, 0f), 44) { u, v, _ ->
            if (v > 0.7f) b.hex(0xFFD863) else if ((u * 22f).toInt() % 2 == 0) b.hex(0xFF8FA8) else b.hex(0xFFF4EC); b.fuzz = 0.2f; b.ao = 1f }
        b.mat(); b.hex(0xFFF0B8); ringFlat(b, 0.5f, 0.56f, 0.134f)
        // gradins en arc derrière la piste
        for (row in 0..1) {
            val rr = r + 0.3f + 0.26f * row; val hh = 0.15f + 0.17f * row; val seg = 11 + row * 2
            for (k in 0 until seg) {
                val a = PI.toFloat() * (1.06f + 0.88f * (k + 0.5f) / seg); val wd = PI.toFloat() * 0.88f / seg * rr / 2f * 0.98f
                b.hex(PASTEL[(k + row * 2) % 3 + (if (row == 0) 0 else 3)]); b.push(); b.rotate(Math.toDegrees(-a.toDouble()).toFloat(), 0f, 1f, 0f); b.translate(rr, hh / 2f, 0f); b.rbox(0.13f, hh / 2f, wd, 0.045f, 2); b.pop()
            }
        }
        // deux mâts à étoiles
        for (sg in -1..1 step 2) {
            b.hex(0xFFF4EC); b.tube(sg * 1.42f, 0f, 0.05f, sg * 1.42f, 0.85f, 0.05f, 0.04f, 0.035f, 10, false)
            b.push(); b.translate(sg * 1.42f, 0.98f, 0.05f); b.scale(0.17f, 0.17f, 0.17f); starShape(b, 0xFFD33D, IslandModel.GLASS); b.pop()
        }
        b.pop()
        for (k in 0 until 9) { val a = PI.toFloat() * (1.06f + 0.88f * k / 8f); val c = r + 0.45f; occ.sphere(s.x + cos(a) * c, GRASS + 0.08f, s.z + sin(a) * c, 0.24f, id, 0.7f) }
        for (sg in -1..1 step 2) occ.capsule(s.x + sg * 1.42f, GRASS, s.z + 0.05f, s.x + sg * 1.42f, GRASS + 0.9f, s.z + 0.05f, 0.05f, id)
    }
    // ------------------------------------------------------------------ Soleil contre Lune : une table basse, deux coussins face à face
    private fun duel(b: IB) {
        val s = EastWorld.Slot.DUEL; val id = occ.newId(); b.owner = id; b.contact = true
        val y = gy(s.x, s.z); b.push(); b.translate(s.x, y, s.z)
        // le tapis, moitié jour, moitié nuit
        b.lathe(floatArrayOf(-0.02f, 0.03f, 0.045f, 0.045f), floatArrayOf(0.74f, 0.75f, 0.70f, 0f), 40) { u, v, _ ->
            val day = u > 0.5f; b.hex(if (v < 0.6f) 0xFFF4EC else if (day) 0xFFC766 else 0x6C7FD8); b.fuzz = 0.5f; b.ao = 1f }
        b.mat(fuzz = 0.25f)
        b.hex(0xB98455); b.tube(0f, 0.03f, 0f, 0f, 0.24f, 0f, 0.10f, 0.08f, 14, false)
        b.push(); b.translate(0f, 0.27f, 0f); b.lathe(floatArrayOf(-0.035f, -0.03f, 0.02f, 0.035f, 0.035f), floatArrayOf(0f, 0.31f, 0.33f, 0.30f, 0f), 36) { _, v, _ -> b.hex(if (v > 0.8f) 0xFFF1DC else 0xE0AE78); b.ao = 1f }; b.pop()
        for (sg in -1..1 step 2) {
            b.mat(fuzz = 0.45f); b.hex(if (sg > 0) 0xF59A3C else 0x4F63C4)
            b.push(); b.translate(sg * 0.53f, 0.11f, 0f); b.rbox(0.15f, 0.07f, 0.17f, 0.065f, 3); b.pop()
        }
        // sur la table : un soleil et une lune qui se regardent
        b.mat(fuzz = 0.2f); b.hex(0xFFC52E); b.sphere(0.15f, 0.42f, 0f, 0.105f, 12, 18)
        for (k in 0 until 8) { val a = k / 8f * TAU; b.push(); b.translate(0.15f, 0.42f, 0f); b.hex(0xFF9A3A); b.tube(cos(a) * 0.10f, sin(a) * 0.10f, 0f, cos(a) * 0.175f, sin(a) * 0.175f, 0f, 0.035f, 0.010f, 8, true); b.pop() }
        b.hex(0xDCE2FF); b.sphere(-0.16f, 0.41f, 0f, 0.10f, 12, 18); b.hex(0x5B6FD0); b.tube(-0.17f, 0.47f, 0f, -0.25f, 0.63f, 0f, 0.085f, 0.012f, 14, true); b.hex(0xFFF4EC); b.sphere(-0.255f, 0.64f, 0f, 0.028f, 8, 10)
        b.mat(); b.pop()
        occ.sphere(s.x, y + 0.15f, s.z, 0.32f, id, 0.7f); for (sg in -1..1 step 2) occ.sphere(s.x + sg * 0.53f, y + 0.08f, s.z, 0.17f, id, 0.7f)
    }

    private fun ringFlat(b: IB, r0: Float, r1: Float, y: Float) {
        val n = 40; val f = b.nv
        for (j in 0..n) { val a = j / n.toFloat() * TAU; b.vtx(cos(a) * r0, y, sin(a) * r0, 0f, 1f, 0f); b.vtx(cos(a) * r1, y, sin(a) * r1, 0f, 1f, 0f) }
        for (j in 0 until n) { val q = f + j * 2; b.tri(q, q + 2, q + 1); b.tri(q + 1, q + 2, q + 3) }
    }
    /** Étoile à facettes, deux faces, rayon 1. */
    private fun starShape(b: IB, c: Int, paint: Float = 0f) {
        b.hex(c); b.paint = paint
        for (side in -1..1 step 2) for (k in 0 until 10) {
            val a0 = k / 10f * TAU + PI.toFloat() / 2f; val a1 = (k + 1) / 10f * TAU + PI.toFloat() / 2f; val r0 = if (k % 2 == 0) 1f else 0.52f; val r1 = if (k % 2 == 0) 0.52f else 1f
            val x0 = cos(a0) * r0; val y0 = sin(a0) * r0; val x1 = cos(a1) * r1; val y1 = sin(a1) * r1; val zc = 0.42f * side
            var nx = (y0 - 0f) * (0f - zc) - (0f - zc) * (y1 - 0f); var ny = (0f - zc) * (x1 - 0f) - (x0 - 0f) * (0f - zc); var nz = x0 * y1 - y0 * x1
            if (nz * side < 0f) { nx = -nx; ny = -ny; nz = -nz }
            // (normales adoucies vers la face : l'étoile paraît gonflée, pas coupée au couteau)
            nz += side * 0.25f
            b.tri(b.vtx(0f, 0f, zc, nx, ny, nz + side * 0.5f), b.vtx(x0, y0, 0f, nx + x0 * 0.3f, ny + y0 * 0.3f, nz), b.vtx(x1, y1, 0f, nx + x1 * 0.3f, ny + y1 * 0.3f, nz))
        }
        b.paint = 0f
    }

    // ------------------------------------------------------------------ la boule qui colle : place ronde et maisons de jouet
    private fun house(b: IB, x: Float, z: Float, y: Float, yaw: Float, s: Float, wall: Int, roof: Int, shade: Boolean = true) {
        val id = occ.newId(); b.owner = id; b.contact = shade
        b.push(); b.translate(x, y, z); b.rotate(yaw, 0f, 1f, 0f); b.scale(s, s, s)
        b.hex(wall); b.push(); b.translate(0f, 0.2f, 0f); b.rbox(0.24f, 0.21f, 0.2f, 0.035f, 2); b.pop()
        b.hex(roof)
        for (sd in -1..1 step 2) { b.push(); b.translate(sd * 0.135f, 0.5f, 0f); b.rotate(sd * -42f, 0f, 0f, 1f); b.rbox(0.22f, 0.035f, 0.265f, 0.03f, 2); b.pop() }
        // pignons (sous le toit) : deux petits coins de mur
        b.hex(wall); b.push(); b.translate(0f, 0.41f, 0f); b.rotate(45f, 0f, 0f, 1f); b.rbox(0.155f, 0.155f, 0.19f, 0.02f, 1); b.pop()
        b.hex(0xF7F1E6); b.push(); b.translate(0.14f, 0.66f, -0.08f); b.rbox(0.045f, 0.11f, 0.045f, 0.015f, 1); b.pop()
        b.hex(0x8A5530); b.push(); b.translate(-0.08f, 0.12f, 0.2f); b.rbox(0.06f, 0.115f, 0.02f, 0.018f, 2); b.pop()
        b.hex(0x9ED6EE); b.paint = IslandModel.GLASS; b.push(); b.translate(0.1f, 0.23f, 0.2f); b.rbox(0.062f, 0.062f, 0.014f, 0.012f, 1); b.pop()
        b.push(); b.translate(0f, 0.45f, 0.2f); b.scale(1f, 1f, 0.3f); b.sphere(0f, 0f, 0f, 0.05f, 6, 10); b.pop(); b.paint = 0f
        b.pop()
        if (shade) occ.capsule(x, y + 0.14f * s, z, x, y + 0.42f * s, z, 0.24f * s, id)
    }
    private fun village(b: IB) {
        val s = EastWorld.Slot.BALL; val id = occ.newId(); b.owner = id; b.contact = false
        // rue ronde
        b.push(); b.translate(s.x, GRASS, s.z)
        val rr = EastWorld.RING_R
        b.lathe(floatArrayOf(-0.01f, 0.02f, 0.03f, 0.03f, 0.02f, -0.01f), floatArrayOf(rr + 0.36f, rr + 0.35f, rr + 0.31f, rr - 0.31f, rr - 0.35f, rr - 0.36f), 56) { _, v, _ -> b.hex(if (v < 0.25f || v > 0.75f) 0xE9E4DA else 0x676C7A); b.fuzz = 0.2f; b.ao = 1f }
        b.mat(); b.hex(0xF6F4EE)
        for (k in 0 until 18) { val a = k / 18f * TAU; b.flatQuad(cos(a) * rr, 0.034f, sin(a) * rr, -sin(a) * 0.07f, cos(a) * 0.07f, cos(a) * 0.02f, sin(a) * 0.02f) }
        b.pop()
        val hs = arrayOf(floatArrayOf(-0.85f, -1.15f, 24f), floatArrayOf(0f, -1.45f, 0f), floatArrayOf(0.88f, -1.12f, -24f), floatArrayOf(1.42f, -0.3f, -65f))
        val walls = intArrayOf(0xFFE2B0, 0xBDE7DC, 0xFFC6CF, 0xCFE0FF); val roofs = intArrayOf(0xF0584A, 0x3E8EF0, 0xFF9A3D, 0x9A7BE0)
        for ((k, q) in hs.withIndex()) house(b, s.x + q[0], s.z + q[1], GRASS, q[2], 1.12f, walls[k], roofs[k])
        kit.roundTree(b, s.x, s.z, 0.27f, 0x5DB548, 141)
        // réverbères
        for (sg in -1..1 step 2) {
            val lx = s.x + sg * 0.95f; val lz = s.z + 1.02f; val lid = occ.newId(); b.owner = lid; b.contact = true
            b.hex(0x3F4654); b.tube(lx, GRASS, lz, lx, GRASS + 0.52f, lz, 0.025f, 0.02f, 8, false)
            b.hex(0xFFF1C9); b.paint = IslandModel.GLASS; b.sphere(lx, GRASS + 0.57f, lz, 0.07f, 8, 12); b.paint = 0f
            occ.capsule(lx, GRASS, lz, lx, GRASS + 0.55f, lz, 0.03f, lid)
        }
    }

    // ------------------------------------------------------------------ le lance-pierre : fourche en bois, socle de la tour
    private fun meadow(b: IB) {
        val id = occ.newId(); b.owner = id; b.contact = true
        val x = EastWorld.SL_X; val z = EastWorld.SL_Z; val y = GRASS - 0.03f
        b.hex(0xC98A4F); b.mat(fuzz = 0.25f)
        b.tube(x, y, z, x, y + 0.45f, z, 0.105f, 0.09f, 14, false)
        for (sg in -1..1 step 2) { b.tube(x, y + 0.4f, z, x, y + 0.66f, z + sg * 0.25f, 0.09f, 0.075f, 12); b.tube(x, y + 0.66f, z + sg * 0.25f, x, EastWorld.SL_Y + 0.08f, z + sg * 0.33f, 0.075f, 0.062f, 12) }
        b.mat(); b.hex(0xE9CDA0); for (sg in -1..1 step 2) b.tube(x, EastWorld.SL_Y - 0.03f, z + sg * 0.325f, x, EastWorld.SL_Y + 0.03f, z + sg * 0.33f, 0.078f, 0.077f, 12, false)
        occ.capsule(x, GRASS, z, x, GRASS + 0.45f, z, 0.1f, id); for (sg in -1..1 step 2) occ.capsule(x, GRASS + 0.42f, z, x, EastWorld.SL_Y, z + sg * 0.33f, 0.08f, id)
        val bid = occ.newId(); b.owner = bid
        b.hex(0xF7F1E6); b.push(); b.translate(EastWorld.BK_X, GRASS + 0.025f, EastWorld.BK_Z); b.rbox(0.46f, 0.04f, 0.27f, 0.035f, 2); b.pop()
        for ((k, q) in arrayOf(floatArrayOf(-2.35f, 2.55f), floatArrayOf(-2.6f, 4.45f), floatArrayOf(-1.75f, 4.3f), floatArrayOf(-3.75f, 2.95f)).withIndex()) {
            val c = occ.newId(); b.owner = c; b.contact = true; b.push(); b.translate(q[0], GRASS + 0.075f, q[1]); b.rotate(40f * k, 0f, 1f, 0f); brickShape(b, BRICKS[(k + 1) % 4]); b.pop(); occ.sphere(q[0], GRASS + 0.07f, q[1], 0.11f, c)
        }
        kit.bush(b, -2.35f, 4.85f, 0.26f, 0x6BBA4C, 151); kit.bush(b, -1.2f, 4.75f, 0.2f, 0x5DAE44, 152)
        for (k in 0 until 10) flower(b, -2.3f + 0.9f * cos(k * 2.4f), 3.5f + 0.75f * sin(k * 2.4f), PASTEL[k % PASTEL.size], 0.8f)
    }
    private fun brickShape(b: IB, c: Int) {
        if (c >= 0) b.hex(c) else { b.hex(0xFFFFFF); b.paint = 1f }
        b.rbox(0.17f, 0.075f, 0.11f, 0.022f, 2)
        for (sx in -1..1 step 2) for (sz in -1..1 step 2) { b.push(); b.translate(sx * 0.085f, 0.075f, sz * 0.052f); b.lathe(floatArrayOf(-0.01f, 0.022f, 0.03f, 0.031f), floatArrayOf(0.036f, 0.036f, 0.03f, 0f), 10); b.pop() }
        b.paint = 0f
    }

    // ------------------------------------------------------------------ le monde de cubes : îlot volant (repère : centre de sa pelouse)
    private fun floating(b: IB) {
        b.contact = false
        val s = EastWorld.Slot.CUBES; val id = occ.newId(); b.owner = id
        b.push(); b.translate(s.x, EastWorld.FL_Y, s.z)
        // pelouse en dalle festonnée, terre en gros lobes dessous
        val n = 48; val fr = floatArrayOf(0f, 0.35f, 0.7f, 0.9f, 0.97f, 1f, 0.98f, 0.9f); val ys = floatArrayOf(0f, 0f, 0f, -0.005f, -0.03f, -0.08f, -0.14f, -0.17f)
        val p = FloatArray(fr.size * (n + 1) * 3); val ref = FloatArray(p.size); val at = FloatArray(fr.size * (n + 1) * 7); val g0 = rgb(0x8FD452); val g1 = rgb(0x67B53C)
        for (i in fr.indices) for (j in 0..n) {
            val a = j / n.toFloat() * TAU; val r = (1.18f + 0.035f * abs(sin(a * 6f))) * fr[i]; val q = i * (n + 1) + j
            p[q * 3] = cos(a) * r; p[q * 3 + 1] = ys[i]; p[q * 3 + 2] = sin(a) * r * 0.92f; val up = if (i < 4) 1f else 0.3f - 0.25f * (i - 4); ref[q * 3] = cos(a) * (1f - abs(up)); ref[q * 3 + 1] = up; ref[q * 3 + 2] = sin(a) * (1f - abs(up))
            val k = sstep(3f, 6f, i.toFloat()); for (c in 0..2) at[q * 7 + c] = mixf(g0[c], g1[c], k); at[q * 7 + 3] = 1f; at[q * 7 + 4] = 0.7f
        }
        b.grid(fr.size, n + 1, p, ref, at, true)
        b.mat(fuzz = 0.3f)
        for (k in 0 until 11) { val a = k / 11f * TAU; val v = 0.92f + 0.12f * hash01(k, 8); b.hex(0xC98B5E, v); b.blob(cos(a) * 0.82f, -0.33f, sin(a) * 0.75f, 0.31f, 0.3f + 0.08f * hash01(k, 9), 0.31f, 0, 0f, 9, 12) }
        b.hex(0xB5784E); b.blob(0f, -0.42f, 0f, 0.72f, 0.45f, 0.66f, 5, 0.05f, 10, 16); b.mat()
        // moulin, maisons de cubes, arbre, cascade
        b.hex(0xE0824C); b.push(); b.translate(EastWorld.MILL[0], 0f, EastWorld.MILL[2] - 0.32f); b.lathe(floatArrayOf(-0.02f, 0.05f, 0.45f, 0.8f, 0.84f), floatArrayOf(0.3f, 0.29f, 0.23f, 0.18f, 0.16f), 22)
        b.hex(0xF7E3BE); b.lathe(floatArrayOf(0.82f, 0.85f, 0.95f, 1.05f, 1.1f), floatArrayOf(0.2f, 0.21f, 0.17f, 0.08f, 0f), 20)
        b.hex(0x7A4A2E); b.push(); b.translate(0f, 0.15f, 0.285f); b.rbox(0.07f, 0.13f, 0.02f, 0.02f, 2); b.pop()
        b.hex(0x9ED6EE); b.paint = IslandModel.GLASS; b.push(); b.translate(0f, 0.48f, 0.235f); b.rbox(0.05f, 0.06f, 0.015f, 0.015f, 1); b.pop(); b.paint = 0f
        b.hex(0xB5784E); b.tube(0f, 0.86f, 0.1f, 0f, 0.86f, 0.3f, 0.045f, 0.045f, 9); b.pop()
        house(b, -0.72f, -0.02f, 0f, 18f, 0.8f, 0x9FE3D0, 0xF0584A, false); house(b, 0.62f, -0.4f, 0f, -14f, 0.8f, 0xFFE08A, 0xFF9A3D, false); house(b, 0.72f, 0.28f, 0f, -32f, 0.72f, 0xC9B6F5, 0x4B7BEA, false)
        b.owner = id; b.contact = false
        b.hex(0x8A5A3A); b.tube(-0.62f, 0f, -0.62f, -0.62f, 0.3f, -0.62f, 0.05f, 0.04f, 8, false); b.hex(0x5DB548); b.mat(fuzz = 1f); b.blob(-0.62f, 0.45f, -0.62f, 0.25f, 0.25f, 0.25f, 3, 0.05f, 10, 14); b.mat()
        b.hex(0x5CC4EE); b.push(); b.translate(0.12f, 0.006f, 0.42f); b.scale(1f, 1f, 0.75f); b.disc(0.24f, 20); b.pop()
        b.hex(0x8ADAF7); b.push(); b.translate(0.14f, -0.24f, 1.09f); b.rbox(0.13f, 0.27f, 0.03f, 0.03f, 2); b.pop(); b.push(); b.translate(0.14f, 0.012f, 0.82f); b.rbox(0.13f, 0.012f, 0.28f, 0.012f, 1); b.pop()
        b.pop()
        for (k in 0 until 6) { val a = k / 6f * TAU; occ.sphere(s.x + cos(a) * 0.6f, EastWorld.FL_Y - 0.2f, s.z + sin(a) * 0.55f, 0.5f, id, 0.6f) }
        occ.sphere(s.x, EastWorld.FL_Y - 0.25f, s.z, 0.75f, id, 0.6f)
        for (k in 0 until 9) flower(b, s.x + 0.95f * cos(k * 0.7f), s.z + 0.95f * sin(k * 0.7f), PASTEL[k % PASTEL.size], 0.9f)
    }

    // ------------------------------------------------------------------ le nid du dragon : un rocher, une couronne de pierre, une vasque
    private fun nest(b: IB) {
        val s = EastWorld.Slot.DRAGON; val id = occ.newId(); b.owner = id; b.contact = false
        b.push(); b.translate(s.x, 0f, s.z)
        for (k in 0 until 9) { val a = k / 9f * TAU; b.hex(0x8E8A94, 0.9f + 0.16f * hash01(k, 31)); b.blob(cos(a) * 0.52f, 0.12f + 0.1f * hash01(k, 32), sin(a) * 0.46f, 0.32f, 0.42f + 0.2f * hash01(k, 33), 0.3f, 20 + k, 0.16f, 9, 12) }
        b.hex(0x9C97A0); b.blob(0f, 0.5f, 0f, 0.6f, 0.62f, 0.55f, 41, 0.10f, 12, 18); b.hex(0xB9B2B0); b.lathe(floatArrayOf(0.85f, 1.0f, 1.06f, 1.06f), floatArrayOf(0.52f, 0.62f, 0.6f, 0f), 22)
        for (k in 0 until 7) { val a = PI.toFloat() * (1f + (k + 0.5f) / 7f); var x = cos(a) * 0.55f; var y = 1.02f; var z = sin(a) * 0.52f; val h = 0.62f - 0.09f * abs(k - 3); b.hex(0xEFE7DA); for (j in 1..4) { val u = j / 4f; val r = 0.55f + 0.16f * sin(u * 2.4f); val x1 = cos(a) * r; val y1 = 1.02f + h * u; val z1 = sin(a) * r * 0.95f; b.tube(x, y, z, x1, y1, z1, 0.05f * (1.1f - (j - 1) / 4f), 0.05f * (1.1f - u) + 0.004f, 7); x = x1; y = y1; z = z1 } }
        b.hex(0xE0A848); b.lathe(floatArrayOf(1.05f, 1.12f, 1.16f, 1.26f, 1.25f, 1.18f), floatArrayOf(0.1f, 0.05f, 0.12f, 0.2f, 0.17f, 0f), 18); b.hex(0xFF9A3A); b.blob(0f, 1.24f, 0f, 0.13f, 0.06f, 0.13f, 3, 0.1f, 7, 10)
        b.hex(0x6FA84A); b.mat(fuzz = 0.8f); for (k in 0 until 5) { val a = 0.4f + k * 1.3f; b.blob(cos(a) * 0.66f, 0.42f + 0.1f * hash01(k, 35), sin(a) * 0.58f, 0.16f, 0.09f, 0.15f, k, 0.1f, 6, 9) }; b.mat()
        b.pop(); occ.sphere(s.x, 0.45f, s.z, 0.68f, id, 0.6f)
    }
    /** Le petit dragon qui tourne au-dessus : corps vers -z, ailes à part (elles battent). */
    private fun dragonlet() {
        wyrm = IB().run {
            hex(0x2F7F86); blob(0f, 0f, 0.05f, 0.105f, 0.10f, 0.26f, 0, 0f, 10, 14); hex(0xBFD8CF); blob(0f, -0.035f, 0.03f, 0.082f, 0.078f, 0.22f, 0, 0f, 8, 12)
            hex(0x2F7F86); tube(0f, 0.02f, -0.14f, 0f, 0.12f, -0.33f, 0.065f, 0.045f, 9); blob(0f, 0.15f, -0.40f, 0.062f, 0.055f, 0.09f, 0, 0f, 8, 12); blob(0f, 0.135f, -0.49f, 0.038f, 0.032f, 0.06f, 0, 0f, 7, 10)
            tube(0f, 0f, 0.26f, 0f, 0.03f, 0.50f, 0.055f, 0.032f, 8); tube(0f, 0.03f, 0.50f, 0f, 0.10f, 0.74f, 0.032f, 0.012f, 7); hex(0xF08A3C); blob(0f, 0.115f, 0.80f, 0.055f, 0.012f, 0.085f, 0, 0f, 6, 10)
            for (g in -1..1 step 2) { hex(0xF2D8A0); tube(g * 0.03f, 0.19f, -0.37f, g * 0.06f, 0.29f, -0.29f, 0.014f, 0.004f, 6); tube(g * 0.045f, 0.24f, -0.33f, g * 0.10f, 0.29f, -0.34f, 0.008f, 0.003f, 5); hex(0x23252E); sphere(g * 0.052f, 0.165f, -0.43f, 0.012f, 5, 7) }
            for (k in 0..5) { hex(0xF0B04A); blob(0f, 0.115f - 0.012f * k + (if (k == 0) 0.04f else 0f), -0.18f + k * 0.10f, 0.010f, 0.035f, 0.03f, 0, 0f, 5, 7) }
            hex(0xD8493C); blob(0f, 0.15f, -0.02f, 0.045f, 0.06f, 0.04f, 0, 0f, 7, 9); hex(0xE9B48E); sphere(0f, 0.245f, -0.025f, 0.042f, 7, 9); hex(0x4A2F28); blob(0f, 0.262f, -0.012f, 0.045f, 0.035f, 0.043f, 0, 0f, 6, 9)
            build() }
        fun wing(g: Float) = IB().run {
            hex(0x2F7F86); tube(0f, 0f, 0f, g * 0.26f, 0.05f, -0.09f, 0.026f, 0.018f, 7); tube(g * 0.26f, 0.05f, -0.09f, g * 0.66f, 0f, 0.05f, 0.018f, 0.005f, 6); tube(g * 0.26f, 0.05f, -0.09f, g * 0.47f, 0f, 0.20f, 0.011f, 0.004f, 5)
            hex(0xF08A3C); blob(g * 0.16f, 0.018f, 0.045f, 0.17f, 0.008f, 0.125f, 0, 0f, 6, 14); blob(g * 0.33f, 0.022f, 0.045f, 0.15f, 0.008f, 0.135f, 0, 0f, 6, 14); blob(g * 0.48f, 0.014f, 0.045f, 0.13f, 0.007f, 0.075f, 0, 0f, 6, 14); build() }
        wingL = wing(-1f); wingR = wing(1f)
    }

    // ------------------------------------------------------------------ pièces animées
    /** Petit animal en vinyle, debout sur l'origine, tourné vers +z, haut d'environ 1. [kind] : 0 ourson, 1 poussin, 2 grenouille. */
    private fun critter(b: IB, body: Int, belly: Int, head: Int, kind: Int) {
        b.hex(body); b.blob(0f, 0.3f, 0f, 0.235f, 0.27f, 0.2f, 0, 0f, 12, 18)
        b.hex(belly); b.blob(0f, 0.28f, 0.062f, 0.165f, 0.19f, 0.155f, 0, 0f, 9, 14)
        b.hex(head); b.blob(0f, 0.7f, 0f, 0.3f, 0.26f, 0.26f, 0, 0f, 14, 20)
        for (sg in -1..1 step 2) {
            b.hex(if (kind == 1) 0xFF9A3D else head); b.blob(sg * 0.12f, 0.045f, 0.05f, 0.095f, 0.055f, 0.13f, 0, 0f, 7, 10)
            b.hex(if (kind == 2) head else body); b.tube(sg * 0.2f, 0.42f, 0.02f, sg * 0.33f, 0.36f, 0.14f, 0.07f, 0.075f, 9)
            when (kind) {
                0 -> { b.hex(head); b.sphere(sg * 0.21f, 0.92f, 0f, 0.095f, 8, 12); b.hex(belly); b.sphere(sg * 0.21f, 0.92f, 0.045f, 0.06f, 7, 10) }
                2 -> { b.hex(head); b.sphere(sg * 0.15f, 0.93f, 0.05f, 0.115f, 9, 12) }
            }
            val ex = if (kind == 2) 0.155f else 0.115f; val ey = if (kind == 2) 0.95f else 0.73f; val ez = if (kind == 2) 0.12f else 0.232f
            if (kind == 2) { b.hex(0xFFFFFF); b.sphere(sg * ex, ey, ez, 0.07f, 8, 10) }
            b.hex(0x23252E); b.sphere(sg * ex, ey, ez + (if (kind == 2) 0.04f else 0f), 0.043f, 7, 9)
            b.hex(0xFFFFFF); b.sphere(sg * ex + 0.012f, ey + 0.018f, ez + (if (kind == 2) 0.078f else 0.036f), 0.014f, 4, 6)
            b.hex(0xFF9DB0); b.blob(sg * 0.19f, 0.645f, 0.185f, 0.045f, 0.03f, 0.03f, 0, 0f, 5, 8)
        }
        when (kind) {
            0 -> { b.hex(belly); b.blob(0f, 0.65f, 0.22f, 0.095f, 0.07f, 0.06f, 0, 0f, 7, 10); b.hex(0x4A2F28); b.sphere(0f, 0.68f, 0.275f, 0.028f, 6, 8) }
            1 -> { b.hex(0xFF9A3D); b.blob(0f, 0.665f, 0.27f, 0.06f, 0.035f, 0.07f, 0, 0f, 6, 9); b.hex(head); b.tube(0f, 0.93f, 0f, 0.05f, 1.04f, -0.03f, 0.035f, 0.015f, 6) }
            else -> { b.hex(0x3D7F3A); b.blob(0f, 0.62f, 0.245f, 0.1f, 0.01f, 0.02f, 0, 0f, 5, 10); b.hex(0xE8EDF4); b.push(); b.translate(0f, 0.36f, -0.24f); b.rbox(0.15f, 0.17f, 0.08f, 0.05f, 2); b.pop() }
        }
    }

    // ------------------------------------------------------------------ la vieille tour : un rocher, un mur de travers, un toit pointu qui penche
    private fun oldTower(b: IB) {
        val s = EastWorld.Slot.BROOM; val id = occ.newId(); b.owner = id; b.contact = false; b.push(); b.translate(s.x, 0f, s.z)
        for (k in 0 until 8) { val a = k / 8f * TAU + 0.3f; b.hex(0x8B8791, 0.88f + 0.18f * hash01(k, 41)); b.blob(cos(a) * 0.50f, 0.08f + 0.10f * hash01(k, 42), sin(a) * 0.48f, 0.30f, 0.30f + 0.16f * hash01(k, 43), 0.28f, 50 + k, 0.16f, 9, 12) }
        b.hex(0x74AA4E); b.mat(fuzz = 0.8f); b.blob(0f, 0.30f, 0f, 0.60f, 0.13f, 0.58f, 44, 0.06f, 8, 20); b.mat()
        // le mur, assise par assise : chaque anneau glisse un peu, la tour penche et se redresse
        fun ax(y: Float) = 0.09f * sin(y * 2.1f)
        for (k in 0 until 9) { val y = 0.36f + k * 0.125f; val r = 0.33f - 0.011f * k; b.hex(if (k % 2 == 0) 0xC9BFB0 else 0xBAAFA2); b.push(); b.translate(ax(y), y, 0f); b.lathe(floatArrayOf(-0.07f, -0.055f, 0.055f, 0.07f), floatArrayOf(r - 0.02f, r, r, r - 0.02f), 22); b.pop() }
        b.hex(0x8A5C38); b.push(); b.translate(ax(1.49f), 1.49f, 0f); b.lathe(floatArrayOf(-0.05f, 0.02f, 0.05f, 0.06f), floatArrayOf(0.24f, 0.38f, 0.38f, 0f), 22); b.hex(0xE9DDC8); b.lathe(floatArrayOf(0.05f, 0.06f, 0.30f, 0.31f), floatArrayOf(0.30f, 0.34f, 0.34f, 0f), 22); b.pop()
        // le toit : des rangs d'ardoises de plus en plus petits, dont la pointe se courbe
        for (k in 0 until 7) { val u = k / 7f; val r = 0.47f * (1f - u); b.hex(if (k % 2 == 0) 0x4F5C9E else 0x6A5CA2); b.push(); b.translate(ax(1.5f) + 0.20f * u * u, 1.80f + 0.125f * k, 0f); b.rotate(-26f * u, 0f, 0f, 1f); b.lathe(floatArrayOf(-0.03f, 0f, 0.15f), floatArrayOf(r * 0.94f, r, max(0.012f, r - 0.10f)), 20); b.pop() }
        b.hex(0xF2C22E); b.push(); b.translate(ax(1.5f) + 0.25f, 2.76f, 0f); b.scale(0.13f); starShape(b, 0xF2C22E); b.pop()
        // porte, fenêtres allumées, petite lanterne
        b.hex(0x7A4C2C); b.push(); b.translate(0.05f, 0.50f, 0.325f); b.rbox(0.085f, 0.135f, 0.02f, 0.02f, 2); b.pop()
        for (w in 0..2) { val y = floatArrayOf(0.95f, 1.24f, 1.68f)[w]; val x = ax(y) + floatArrayOf(-0.10f, 0.11f, 0f)[w]; val z = floatArrayOf(0.265f, 0.235f, 0.335f)[w]; b.hex(0x8A5C38); b.push(); b.translate(x, y, z); b.rbox(0.068f, 0.085f, 0.014f, 0.012f, 1); b.hex(0xFFD98A); b.paint = IslandModel.GLASS; b.translate(0f, 0f, 0.008f); b.rbox(0.048f, 0.065f, 0.014f, 0.010f, 1); b.paint = 0f; b.pop() }
        b.pop(); occ.sphere(s.x, 0.25f, s.z, 0.55f, id, 0.6f); occ.capsule(s.x, 0.5f, s.z, s.x, 1.7f, s.z, 0.30f, id)
    }

    /** Le petit sorcier sur son balai, tourné vers +z : chapeau à lune, cape à carreaux, lanterne. */
    private fun rider() = IB().run {
        hex(0x8A5630); tube(0f, 0f, -0.16f, 0f, -0.01f, 0.10f, 0.014f, 0.014f, 7); tube(0f, -0.01f, 0.10f, 0f, 0.035f, 0.24f, 0.014f, 0.011f, 7); mat(fuzz = 0.6f); hex(0xE3B45C); blob(0f, 0f, -0.25f, 0.052f, 0.048f, 0.125f, 3, 0.10f, 8, 12); mat(); hex(0x8E2F3C); blob(0f, 0f, -0.155f, 0.026f, 0.026f, 0.018f, 0, 0f, 6, 9)
        hex(0x5A463C); for (g in -1..1 step 2) { tube(g * 0.03f, 0.03f, 0.0f, g * 0.045f, -0.045f, 0.045f, 0.022f, 0.018f, 7); tube(g * 0.045f, -0.045f, 0.045f, g * 0.045f, -0.10f, -0.01f, 0.018f, 0.021f, 7) }
        hex(0xB9A77E); blob(0f, 0.085f, 0.0f, 0.055f, 0.075f, 0.05f, 0, 0f, 8, 11); for (g in -1..1 step 2) tube(g * 0.05f, 0.11f, 0.01f, g * 0.015f, 0.02f, 0.105f, 0.018f, 0.015f, 6)
        val patch = intArrayOf(0x3D7FB8, 0xA8438E, 0xE0A038, 0x55A06A); for (i in 0 until 4) for (j in 0 until 3) { hex(patch[(i + j * 3) % 4]); push(); translate((i - 1.5f) * 0.036f, 0.105f - 0.034f * j, -0.055f - 0.030f * j); rotate(-42f, 1f, 0f, 0f); rbox(0.0185f, 0.024f, 0.008f, 0.004f, 1); pop() }
        hex(0xE2A67E); sphere(0f, 0.200f, 0.015f, 0.062f, 10, 14); hex(0x3A251C); blob(0f, 0.215f, -0.012f, 0.066f, 0.058f, 0.060f, 5, 0.08f, 8, 12); hex(0x1E1A22); for (g in -1..1 step 2) sphere(g * 0.024f, 0.205f, 0.072f, 0.009f, 5, 7)
        hex(0x5F86C8); push(); translate(0f, 0.248f, 0.004f); rotate(-10f, 1f, 0f, 0f); lathe(floatArrayOf(-0.008f, 0f, 0.008f, 0.012f), floatArrayOf(0.098f, 0.106f, 0.10f, 0f), 18); hex(0xD8693A); lathe(floatArrayOf(0.008f, 0.012f, 0.026f, 0.03f), floatArrayOf(0.062f, 0.066f, 0.062f, 0f), 16); hex(0x2F3F86); lathe(floatArrayOf(0.02f, 0.07f, 0.12f), floatArrayOf(0.060f, 0.043f, 0.024f), 14); pop()
        tube(0f, 0.36f, -0.015f, 0f, 0.42f, -0.06f, 0.026f, 0.010f, 8); hex(0xF5CC55); for (i in 0 until 9) { val a = -2.0f + i * 0.46f; val e = -2.0f + (i + 1) * 0.46f; val r0 = 0.019f * sin((i + 0.6f) / 9.6f * PI.toFloat()); val r1 = 0.019f * sin((i + 1.6f) / 10.6f * PI.toFloat()); tube(0f, 0.455f + 0.042f * sin(a), -0.075f + 0.042f * cos(a), 0f, 0.455f + 0.042f * sin(e), -0.075f + 0.042f * cos(e), max(0.004f, r0), max(0.004f, r1), 7) }
        hex(0x4A3A30); tube(0f, 0.03f, 0.23f, 0f, -0.01f, 0.235f, 0.003f, 0.003f, 4); hex(0xFFCF6A); paint = IslandModel.GLASS; blob(0f, -0.035f, 0.235f, 0.019f, 0.026f, 0.019f, 0, 0f, 6, 9); paint = 0f; build()
    }

    private fun movers() {
        dragonlet()
        flyer = rider()
        bear = IB().run { critter(this, 0xF2705E, 0xFFE3D3, 0xF2705E, 0); build() }
        chick = IB().run { critter(this, 0xFFD34E, 0xFFF3CF, 0xFFD34E, 1); build() }
        frog = IB().run { critter(this, 0xF7F9FC, 0xDCE6F2, 0x63C653, 2); build() }
        bat = IB().run { hex(0x3A3D44); tube(0f, 0f, 0f, 0f, 0.12f, 0f, 0.03f, 0.03f, 8); paint = 1f; hex(0xFFFFFF); tube(0f, 0.12f, 0f, 0f, 0.55f, 0f, 0.07f, 0.08f, 12); build() }
        // public : bonshommes gommes en deux groupes qui sautent en décalé
        fun crowd(which: Int) = IB().run {
            val s = EastWorld.Slot.ARENA
            for (row in 0..1) { val n = 10 + row * 2; for (k in 0 until n) if ((k + row) % 2 == which) {
                val a = PI.toFloat() * (1.08f + 0.84f * (k + 0.5f) / n); val rr = EastWorld.ARENA_R + 0.3f + 0.26f * row; val y = GRASS + 0.15f + 0.17f * row; val x = s.x + cos(a) * rr; val z = s.z + sin(a) * rr
                hex(PASTEL[(k * 5 + row) % PASTEL.size]); blob(x, y + 0.1f, z, 0.085f, 0.125f, 0.08f, 0, 0f, 8, 12); hex(0x2B2D36)
                val fx = -cos(a); val fz = -sin(a)
                for (sg in -1..1 step 2) sphere(x + fx * 0.074f - fz * 0.028f * sg, y + 0.14f, z + fz * 0.074f + fx * 0.028f * sg, 0.012f, 4, 6)
            } }
            build()
        }
        crowdA = crowd(0); crowdB = crowd(1)
        star = IB().run { starShape(this, 0xFFD33D); build() }
        cloud = IB().run { puff(this, 0f, 0f, 0f, 0.42f, 3); build() }
        yeti = IB().run {
            mat(fuzz = 1.7f); hex(0xF4F8FD); blob(0f, 0.42f, 0f, 0.36f, 0.42f, 0.3f, 5, 0.05f, 14, 20); blob(0f, 0.9f, 0.02f, 0.29f, 0.27f, 0.27f, 6, 0.05f, 12, 18)
            for (sg in -1..1 step 2) { tube(sg * 0.27f, 0.68f, 0.02f, sg * 0.36f, 0.42f, 0.24f, 0.115f, 0.12f, 10); blob(sg * 0.17f, 0.08f, 0.06f, 0.15f, 0.1f, 0.18f, 7, 0.04f, 8, 12) }
            mat(); hex(0xB3C6DA); blob(0f, 0.92f, 0.18f, 0.2f, 0.16f, 0.12f, 0, 0f, 10, 14)
            for (sg in -1..1 step 2) { hex(0x20232C); sphere(sg * 0.085f, 0.95f, 0.285f, 0.036f, 7, 9); hex(0xFFFFFF); sphere(sg * 0.085f + 0.01f, 0.965f, 0.316f, 0.012f, 4, 6); hex(0x9FB4CB); sphere(sg * 0.29f, 0.92f, 0f, 0.06f, 7, 9) }
            hex(0x5C7088); blob(0f, 0.895f, 0.3f, 0.035f, 0.025f, 0.02f, 0, 0f, 5, 8); hex(0xFFFFFF); blob(0f, 0.8f, 0.24f, 0.12f, 0.06f, 0.06f, 3, 0.05f, 7, 10); build()
        }
        club = IB().run { hex(0xB9793F); mat(fuzz = 0.3f); push(); lathe(floatArrayOf(-0.06f, -0.04f, 0f, 0.25f, 0.5f, 0.72f, 0.8f, 0.83f), floatArrayOf(0f, 0.05f, 0.036f, 0.045f, 0.08f, 0.1f, 0.075f, 0f), 14); pop(); build() }
        snow = IB().run { hex(0xF8FBFF); mat(fuzz = 0.9f); blob(0f, 0f, 0f, 1f, 1f, 1f, 4, 0.03f, 10, 14); build() }
        sticky = stickyBall()
        melon = IB().run {
            blob(0f, 0f, 0f, 0.19f, 0.16f, 0.16f, 0, 0f, 16, 40) { dx, dy, dz, _ -> val a = atan2(dz, dy); val w = sin(a * 8f + 1.2f * sin(dx * 9f)); if (w > 0.15f) hex(0x2C7A38) else hex(0x7BC64F); ao = 1f }; build() }
        brick = IB().run { brickShape(this, -1); build() }
        stick = IB().run { hex(0xF3E3C0); tube(0f, 0f, 0f, 1f, 0f, 0f, 1f, 1f, 8, false); build() }
        sails = IB().run {
            for (k in 0 until 4) { push(); rotate(k * 90f, 0f, 0f, 1f); hex(0xB5784E); tube(0f, 0.03f, 0f, 0f, 0.6f, 0f, 0.022f, 0.018f, 7); hex(0xFFF8EA); push(); translate(0.075f, 0.37f, 0.005f); rbox(0.075f, 0.22f, 0.012f, 0.012f, 1); pop()
                hex(0xE0824C); for (q in 0 until 3) { push(); translate(0.075f, 0.22f + 0.15f * q, 0.02f); rbox(0.075f, 0.009f, 0.006f, 0.005f, 1); pop() }; pop() }
            hex(0xF2C22E); sphere(0f, 0f, 0.02f, 0.065f, 8, 12); build()
        }
        sheep = IB().run {
            mat(fuzz = 1.8f); hex(0xFDFBF5); blob(0f, 0.2f, 0f, 0.15f, 0.13f, 0.19f, 4, 0.08f, 10, 14); mat(); hex(0xE9C7A8); blob(0f, 0.25f, 0.2f, 0.075f, 0.085f, 0.075f, 0, 0f, 8, 10)
            for (sg in -1..1 step 2) { hex(0x23252E); sphere(sg * 0.035f, 0.27f, 0.265f, 0.013f, 4, 6); hex(0xE9C7A8); blob(sg * 0.09f, 0.28f, 0.17f, 0.04f, 0.02f, 0.025f, 0, 0f, 4, 7); hex(0x4A3B34); for (q in -1..1 step 2) tube(sg * 0.075f, 0.1f, q * 0.1f, sg * 0.075f, 0f, q * 0.1f, 0.025f, 0.025f, 6) }
            build()
        }
    }

    /** Boule rouge couverte de petits objets de la ville (spirale régulière). */
    private fun stickyBall(): IMesh = IB().run {
        val r = EastWorld.BALL_R; hex(0xF0503C); sphere(0f, 0f, 0f, r, 20, 30)
        val n = 24
        for (k in 0 until n) {
            val y = 1f - 2f * (k + 0.5f) / n; val q = sqrt(1f - y * y); val a = k * 2.39996f; val nx = cos(a) * q; val nz = sin(a) * q
            push(); translate(nx * r, y * r, nz * r)
            // l'axe y de l'objet sort de la boule
            val tilt = Math.toDegrees(kotlin.math.acos(y.toDouble())).toFloat(); if (tilt > 0.5f) rotate(tilt, nz, 0f, -nx)
            rotate(k * 50f, 0f, 1f, 0f)
            when (k % 6) {
                0 -> { hex(BRICKS[(k / 6) % 4]); push(); translate(0f, 0.05f, 0f); rbox(0.095f, 0.03f, 0.05f, 0.022f, 2); pop(); hex(0xDFF1FA); push(); translate(-0.01f, 0.09f, 0f); rbox(0.05f, 0.025f, 0.042f, 0.018f, 2); pop()
                    hex(0x2B2D33); for (sx in -1..1 step 2) for (sz in -1..1 step 2) sphere(sx * 0.055f, 0.022f, sz * 0.048f, 0.022f, 5, 7) }
                1 -> { hex(0x8A5A3A); tube(0f, 0f, 0f, 0f, 0.08f, 0f, 0.016f, 0.014f, 6, false); hex(0x5DB548); mat(fuzz = 0.6f); sphere(0f, 0.12f, 0f, 0.065f, 8, 11); mat() }
                2 -> { push(); translate(0f, 0.045f, 0f); scale(0.5f, 0.5f, 0.5f); brickShape(this, BRICKS[(k / 6 + 2) % 4]); pop() }
                3 -> { hex(0xFFF1DC); lathe(floatArrayOf(0f, 0.07f, 0.08f), floatArrayOf(0.028f, 0.024f, 0.02f), 9); hex(0xFFC531); lathe(floatArrayOf(0.065f, 0.075f, 0.105f, 0.125f), floatArrayOf(0.068f, 0.07f, 0.045f, 0f), 12) }
                4 -> { hex(0xFFE36B); push(); translate(0f, 0.012f, 0f); rbox(0.075f, 0.006f, 0.075f, 0.005f, 1); pop() }
                else -> { hex(PASTEL[(k / 6 + 2) % 6]); push(); translate(0f, 0.05f, 0f); rbox(0.05f, 0.045f, 0.05f, 0.01f, 1); pop(); hex(0xFFF8EA); push(); translate(0f, 0.052f, 0f); rbox(0.053f, 0.046f, 0.012f, 0.006f, 1); pop() }
            }
            pop()
        }
        build()
    }
}
