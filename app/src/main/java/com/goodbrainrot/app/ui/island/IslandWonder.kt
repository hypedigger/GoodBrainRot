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
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// L'île aux merveilles : la troisième île, à l'est de l'île aux surprises, au bout
// d'un gué de pierres qui flottent dans l'air. Mousse bleu-vert, bruyère mauve,
// falaises en colonnes de pierre, sable de perle, mer d'un bleu profond ; au
// milieu, une sphère d'anneaux d'or tourne autour d'une pierre de lune.
// Six emplacements ([WonderWorld.Slot]), liés chacun à la route d'un jeu, comme
// sur l'île d'à côté : un jeu absent laisse la place à un coin sauvage (cristaux,
// ronde de champignons, pierres levées…), sans chemin ni étiquette.
// Tout est construit dans le repère de l'île ; le rendu la pose en (X, Z).
// ===========================================================================

internal object WonderWorld {
    /** Centre de l'île dans le monde (les îles se suivent à pas égaux). */
    const val X = 2f * EastWorld.X; const val Z = -0.75f
    /** Ligne (monde) où la mer passe du relief de l'île d'à côté à celui de celle-ci. */
    const val SEAM = X - 9.5f

    // ---- emplacements : route du jeu, centre (repère de l'île), hauteur de la pointe d'étiquette ----
    enum class Slot(val route: String, val x: Float, val z: Float, val r: Float, val tipY: Float, val tipZ: Float, val dotY: Float) {
        /** Le nid du dragon : en haut de son piton. */
        DRAGON("dragon", -2.4f, -3.65f, 1.3f, 3.35f, -3.8f, 1.6f),
        /** La vieille tour de travers ; le balai en fait le tour. */
        BROOM("broom", 2.4f, -3.85f, 1.25f, 3.1f, -4.0f, 1.3f),
        /** La table du soleil et de la lune, sur sa presqu'île (à peine à gauche du milieu : couché, son étiquette va à gauche). */
        DUEL("duel", -0.05f, 4.75f, 1.15f, 2.15f, 4.6f, 1.05f),
        /** L'atelier : la tour à billes. */
        MARBLE("marble", -2.4f, 1.65f, 1.15f, 2.7f, 1.45f, 1.2f),
        /** Le trou sans fond. */
        HOLE("hole", 2.55f, 2.35f, 1.05f, 0.95f, 1.9f, 0.55f),
        /** L'entrée de la mine, dans son rocher, et son wagonnet. */
        MINE("mine", 2.3f, -0.85f, 0.95f, 1.75f, -0.95f, 0.75f);
        val bit get() = 1 shl ordinal
    }
    /** Bit de plus : la quatrième île existe, un chemin mène à son petit train. */
    const val LINK = 1 shl 20
    fun slotOf(route: String): Slot? = Slot.entries.firstOrNull { it.route == route }
    /** Étiquette, légende, zone de toucher et rebond de chaque emplacement (monde). */
    val PLACES = Array(Slot.entries.size) { i ->
        val s = Slot.entries[i]
        IslandWorld.Place(floatArrayOf(X + s.x - (if (s == Slot.MARBLE || s == Slot.DUEL) 0.22f else 0f), s.tipY, Z + s.tipZ),   // (leurs noms restent à l'écart de la sphère et du trou)
             floatArrayOf(X + s.x * 1.04f, s.dotY, Z + s.z),
            floatArrayOf(X + s.x, GRASS, Z + s.z, s.r), floatArrayOf(s.x, GRASS, s.z))
    }

    // ---- le gué de pierres volantes (repère de l'île) : de la rive est de l'île d'à côté à la rive ouest de celle-ci ----
    const val LK_X0 = -14.6f; const val LK_X1 = -4.35f; const val LK_Z0 = 2.0f; const val LK_Z1 = -0.6f; const val LK_N = 17
    private fun linkU(x: Float) = ((x - LK_X0) / (LK_X1 - LK_X0)).coerceIn(0f, 1f)
    fun linkZ(x: Float) = mixf(LK_Z0, LK_Z1, sstep(0.05f, 0.95f, linkU(x)))
    fun linkY(x: Float) = 0.40f + 0.95f * sin(PI.toFloat() * linkU(x)).pow(1.1f)
    fun onLink(wx: Float, wz: Float) = (wx - X).let { it in LK_X0 - 0.3f..LK_X1 + 0.2f && abs(wz - Z - linkZ(it)) < 0.95f }

    /** Sphère d'anneaux, au milieu de l'île : pied, hauteur du centre. */
    const val OR_X = 0f; const val OR_Z = -0.6f; const val OR_Y = GRASS + 1.42f

    /** Boîtes à cadrer (monde), comme celles des autres îles. */
    val FIT_PORTRAIT = floatArrayOf(X - 4.05f, X + 4.05f, Z - 7.0f, Z + 9.1f)
    val FIT_LANDSCAPE = floatArrayOf(X - 3.9f - 2f * EastWorld.SLIDE, X + 3.9f, Z - 6.0f, Z + 6.95f)

    // ---- contour : trois pointes au sud, séparées par deux criques ----
    private const val NA = 1024
    const val COVE_E = 1.03f; const val COVE_W = 2.11f
    private fun cove(a: Float, w: Float) = exp(-((a - COVE_E) / w).pow(2)) + exp(-((a - COVE_W) / w).pow(2))
    private val outR = FloatArray(NA + 1).also { o ->
        for (i in 0..NA) {
            val a = i.toFloat() / NA * TAU; val c = abs(cos(a)); val s = abs(sin(a))
            val se = ((c / 4.2f).pow(3f) + (s / 6.1f).pow(3f)).pow(-1f / 3f)
            o[i] = se + 0.1f * sin(a * 5f + 1.1f) * (1f - cove(a, 0.4f).coerceAtMost(1f)) + (SN.fbm(cos(a) * 2.4f + 19f, sin(a) * 2.4f + 5f, 3, 83) - 0.5f) * 0.36f - 1.5f * cove(a, 0.2f)
        }
        o[NA] = o[0]
    }
    fun outline(a: Float): Float {
        var t = a / TAU; t -= kotlin.math.floor(t)
        val f = t * NA; val i = f.toInt().coerceIn(0, NA - 1); val k = f - i
        return outR[i] + (outR[i + 1] - outR[i]) * k
    }
    /** Plage étroite partout (les colonnes de pierre bordent l'île), large au fond des criques. */
    fun sandWidth(a: Float): Float { val t = if (a < 0f) a + TAU else a; return 0.24f + 0.72f * cove(t, 0.27f).coerceAtMost(1f) }

    const val HILL_X = -2.5f; const val HILL_Z = -3.9f; const val HILL_R = 1.8f; const val HILL_H = 0.42f
    fun hill(x: Float, z: Float): Float {
        val dx = x - HILL_X; val dz = z - HILL_Z; val d2 = (dx * dx + dz * dz) / (HILL_R * HILL_R)
        if (d2 >= 1f) return 0f
        val k = 1f - d2; return HILL_H * k * k * (1.6f - 0.6f * k)
    }
    /** Hauteur du sol (repère de l'île). */
    fun height(x: Float, z: Float): Float {
        val a = atan2(z, x); val e = sqrt(x * x + z * z) - outline(a)
        return IslandWorld.edgeHeight(e, sandWidth(a)) + (if (e < -IslandWorld.EDGE) hill(x, z) else 0f)
    }
    /** Pied d'un emplacement : les modèles nés sur un rocher en mer s'enfoncent un peu dans la mousse. */
    fun foot(s: Slot): Float = when (s) { Slot.DRAGON -> height(s.x, s.z) - 0.14f; Slot.BROOM -> 0.2f; Slot.MARBLE -> 0.18f; else -> 0f }

    /** Vrai si le point (monde) est en pleine mer près de cette île, loin du gué : le dauphin peut y sauter. */
    fun deepSea(wx: Float, wz: Float): Boolean {
        val x = wx - X; val z = wz - Z
        if (x !in -13f..14f || z !in -13f..17f || onLink(wx, wz)) return false
        for (k in 0 until 4) if (height(x + (if (k == 0) 0.45f else if (k == 1) -0.45f else 0f), z + (if (k == 2) 0.45f else if (k == 3) -0.45f else 0f)) > -0.04f) return false
        return true
    }

    /** Contour pour cadrer l'île (monde), 32 points x, y, z. */
    val OUTLINE: FloatArray by lazy {
        FloatArray(32 * 3).also { o -> for (i in 0 until 32) {
            val a = -PI.toFloat() + i * TAU / 32f; val r = outline(a) + 0.5f * sandWidth(a)
            o[i * 3] = X + cos(a) * r; o[i * 3 + 1] = 0.3f; o[i * 3 + 2] = Z + sin(a) * r
        } }
    }

    /** Tour à billes : la bille descend [RUN_TURNS] tours de toboggan, de [RUN_Y1] à [RUN_Y0], à [RUN_R] du mât. */
    const val RUN_Y0 = 0.42f; const val RUN_Y1 = 1.72f; const val RUN_R = 0.5f; const val RUN_TURNS = 2.75f

    // ---- décor qui réagit au doigt (repère de l'île ; [TAPS] : monde) ----
    const val K_ORRERY = 0; const val K_SHROOM = 1; const val K_CRYSTAL = 2; const val K_TURTLE = 3
    /** Bouquets de champignons : x, z, taille ; bouquets de cristaux : x, z, taille. */
    val SHROOMS = arrayOf(floatArrayOf(3.5f, -0.8f, 1f), floatArrayOf(-1.5f, 3.5f, 0.85f), floatArrayOf(-3.6f, -1.6f, 0.72f))
    val CRYSTALS = arrayOf(floatArrayOf(0.05f, -5.0f, 1.15f), floatArrayOf(1.5f, 3.5f, 0.85f), floatArrayOf(3.35f, 3.35f, 0.7f))
    /** La tortue nage en rond devant la crique de droite. */
    const val TU_X = 3.05f; const val TU_Z = 6.3f; const val TU_RX = 0.46f; const val TU_RZ = 0.32f
    val TAPS: Array<IslandFun.Tap> = ArrayList<IslandFun.Tap>().apply {
        fun p(x: Float, y: Float, z: Float) = floatArrayOf(X + x, y, Z + z)
        add(IslandFun.Tap(K_ORRERY, 0, p(OR_X, GRASS + 0.2f, OR_Z), p(OR_X, OR_Y + 0.4f, OR_Z), 0.85f, 2600L))
        for ((i, q) in SHROOMS.withIndex()) add(IslandFun.Tap(K_SHROOM, i, p(q[0], GRASS, q[1]), p(q[0], GRASS + 0.75f * q[2], q[1]), 0.42f * q[2], 1300L))
        for ((i, q) in CRYSTALS.withIndex()) add(IslandFun.Tap(K_CRYSTAL, i, p(q[0], GRASS, q[1]), p(q[0], GRASS + 0.8f * q[2], q[1]), 0.4f * q[2], 1600L))
        add(IslandFun.Tap(K_TURTLE, 0, p(TU_X - 0.45f, 0f, TU_Z), p(TU_X + 0.45f, 0f, TU_Z), 0.5f, 2600L))
    }.toTypedArray()
}

/** Géométrie de l'île aux merveilles pour un ensemble de jeux présents ; construite hors du fil GL. */
internal class WonderModel private constructor(override val mask: Int) : IsleModel {
    lateinit var ground: IMesh; lateinit var decor: IMesh; lateinit var link: IMesh
    val still = arrayOfNulls<IMesh>(WonderWorld.Slot.entries.size)
    lateinit var shrooms: Array<IMesh>; lateinit var crystals: Array<IMesh>
    override lateinit var heights: ByteBuffer
    // pièces animées
    lateinit var rings: Array<IMesh>; lateinit var moon: IMesh; lateinit var ball: IMesh
    lateinit var turtle: IMesh; lateinit var flipper: IMesh
    lateinit var wyrm: IMesh; lateinit var wingL: IMesh; lateinit var wingR: IMesh
    lateinit var flyer: IMesh; lateinit var marble: IMesh

    private val kit = IslandModel(land = { x, z -> WonderWorld.height(x, z) })
    private val occ get() = kit.occ
    fun has(s: WonderWorld.Slot) = mask and s.bit != 0

    companion object {
        @Volatile private var cached: WonderModel? = null
        private val lock = Any()
        fun forget() { cached = null }
        fun ready(mask: Int): WonderModel? = cached?.takeIf { it.mask == mask }
        fun obtain(mask: Int): WonderModel {
            ready(mask)?.let { return it }
            synchronized(lock) {
                ready(mask)?.let { return it }
                return WonderModel(mask).also { it.build(); cached = it }
            }
        }
        private const val MOSS = 0x7DC49C; private const val STONE = 0x9B95B2
        private val HEATH = intArrayOf(0xB48BD8, 0xD694C6, 0x9A86DC, 0xE3A9C9)
        private val CAPS = intArrayOf(0xE4806C, 0xA986DA, 0x4FAFAA)
    }

    private fun build() {
        val t0 = System.nanoTime()
        val g = IB(); val d = IB(); val lk = IB(); val s = Array(still.size) { IB() }
        val mu = Array(WonderWorld.SHROOMS.size) { IB() }; val cr = Array(WonderWorld.CRYSTALS.size) { IB() }
        val hm = kit.job { heights = heightTex() }
        val mv = kit.job { movers() }
        ground(g); link(lk); dais(d); causeway(d); nature(d)
        for (k in WonderWorld.Slot.entries) if (!has(k)) wild(d, k)
        for ((i, q) in WonderWorld.SHROOMS.withIndex()) shroomPatch(mu[i], q[0], q[1], q[2], i)
        for ((i, q) in WonderWorld.CRYSTALS.withIndex()) crystalPatch(cr[i], q[0], q[1], q[2], i)
        if (has(WonderWorld.Slot.DRAGON)) nest(s[WonderWorld.Slot.DRAGON.ordinal])
        if (has(WonderWorld.Slot.BROOM)) oldTower(s[WonderWorld.Slot.BROOM.ordinal])
        if (has(WonderWorld.Slot.DUEL)) duel(s[WonderWorld.Slot.DUEL.ordinal])
        if (has(WonderWorld.Slot.MARBLE)) marbleRun(s[WonderWorld.Slot.MARBLE.ordinal])
        if (has(WonderWorld.Slot.HOLE)) pitfall(s[WonderWorld.Slot.HOLE.ordinal])
        if (has(WonderWorld.Slot.MINE)) adit(s[WonderWorld.Slot.MINE.ordinal])
        kit.bakeAll(listOf(g, d, lk) + s + mu + cr)
        hm.get(); mv.get(); kit.dismiss()
        ground = g.build(); decor = d.build(); link = lk.build()
        shrooms = Array(mu.size) { mu[it].build() }; crystals = Array(cr.size) { cr[it].build() }
        for (i in s.indices) still[i] = if (s[i].empty) null else s[i].build()
        val tris = ground.tris + decor.tris + link.tris + still.sumOf { it?.tris ?: 0 } + shrooms.sumOf { it.tris } + crystals.sumOf { it.tris } + rings.sumOf { it.tris }
        android.util.Log.i(IslandModel.TAG, "wonder built in ${(System.nanoTime() - t0) / 1_000_000} ms, $tris triangles, places $mask")
    }

    private fun heightTex(): ByteBuffer {
        val n = IslandModel.HMAP_N; val bb = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder())
        for (j in 0 until n) for (i in 0 until n) {
            val x = WonderWorld.SEAM + (i + 0.5f) / n * IslandModel.HMAP_SX - WonderWorld.X; val z = IslandModel.HMAP_Z0 + (j + 0.5f) / n * IslandModel.HMAP_SZ - WonderWorld.Z
            val q = (((WonderWorld.height(x, z).coerceIn(-1f, 1f) + 1f) / 2f) * 65535f).toInt().coerceIn(0, 65535)
            bb.put((q shr 8).toByte()); bb.put((q and 255).toByte()); bb.put(0); bb.put(-1)
        }
        bb.position(0); return bb
    }

    private fun rgb(c: Int) = floatArrayOf(((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f)
    private fun gy(x: Float, z: Float) = WonderWorld.height(x, z)

    // ------------------------------------------------------------------ sol : mousse, bruyère, dalles claires, sable de perle
    private val paths: List<FloatArray> by lazy {
        val o = ArrayList<FloatArray>()
        fun p(x0: Float, z: Float, x1: Float, z1: Float) { o.add(floatArrayOf(x0, z, x1, z1)) }
        // (chaque chemin mène à un jeu ; celui du gué va à la tour à billes)
        if (has(WonderWorld.Slot.MARBLE)) p(WonderWorld.LK_X1 - 0.2f, WonderWorld.LK_Z1, -3.0f, 0.85f)
        if (has(WonderWorld.Slot.DRAGON)) p(-0.95f, -1.65f, -1.9f, -2.75f)
        if (has(WonderWorld.Slot.BROOM)) p(1.0f, -1.65f, 1.95f, -3.0f)
        if (has(WonderWorld.Slot.DUEL)) p(0f, 0.85f, -0.05f, 3.7f)
        if (has(WonderWorld.Slot.MARBLE)) p(-1.1f, 0.3f, -1.75f, 1.0f)
        if (has(WonderWorld.Slot.HOLE)) p(1.1f, 0.3f, 1.95f, 1.7f)
        if (has(WonderWorld.Slot.MINE)) p(1.35f, -0.55f, 1.95f, -0.45f)
        if (mask and WonderWorld.LINK != 0) { p(1.25f, 0.0f, 2.6f, 0.62f); p(2.6f, 0.62f, 4.4f, AmberWorld.LK_Z0) }
        o
    }
    private fun onPath(x: Float, z: Float): Float {
        var m = abs(sqrt((x - WonderWorld.OR_X).pow(2) + (z - WonderWorld.OR_Z).pow(2)) - 1.4f)
        for (q in paths) {
            val dx = q[2] - q[0]; val dz = q[3] - q[1]; val t = (((x - q[0]) * dx + (z - q[1]) * dz) / (dx * dx + dz * dz)).coerceIn(0f, 1f)
            val ex = q[0] + dx * t - x; val ez = q[1] + dz * t - z; m = min(m, sqrt(ex * ex + ez * ez))
        }
        return sstep(0.32f, 0.22f, m + (SN.fbm(x * 1.3f, z * 1.3f, 2, 163) - 0.5f) * 0.18f)
    }

    private fun ground(b: IB) {
        b.owner = 0; b.contact = false
        val cg = rgb(MOSS); val cs = rgb(0x5E9E86); val sand = rgb(0xEDE4EF); val wetC = rgb(0xB7AFCB); val under = rgb(0x8E88AA)
        val lane = rgb(0xEFE7EE); val lil = rgb(0xB18AD6); val rose = rgb(0xDB9CC6); val stone = rgb(STONE)
        val kinds = ArrayList<Int>(); val vals = ArrayList<Float>(); val inner = 58
        for (i in 0 until inner) { kinds.add(0); vals.add((i.toFloat() / inner).pow(0.92f)) }
        for (e in floatArrayOf(-0.32f, -0.25f, -0.2f, -0.165f, -0.143f, -0.13f, -0.118f, -0.103f, -0.086f, -0.067f, -0.047f, -0.028f, -0.012f, -0.003f, 0f)) { kinds.add(1); vals.add(e) }
        for (f in floatArrayOf(0.03f, 0.08f, 0.15f, 0.24f, 0.35f, 0.47f, 0.6f, 0.73f, 0.86f, 1f)) { kinds.add(2); vals.add(f) }
        for (q in floatArrayOf(0.12f, 0.3f, 0.55f, 0.85f, 1.25f, 1.8f)) { kinds.add(3); vals.add(q) }
        val nc = 300; val rows = kinds.size; val cols = nc + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        for (i in 0 until rows) for (j in 0 until cols) {
            val a = (j % nc).toFloat() / nc * TAU; val r0 = WonderWorld.outline(a); val w = WonderWorld.sandWidth(a)
            val e = when (kinds[i]) { 0 -> -0.32f - (r0 - 0.32f) * (1f - vals[i]); 1 -> vals[i]; 2 -> vals[i] * w; else -> w + vals[i] }
            val rad = (r0 + e).coerceAtLeast(0.002f); val x = cos(a) * rad; val z = sin(a) * rad
            val up = if (e < -IslandWorld.EDGE) WonderWorld.hill(x, z) else 0f
            val q = i * cols + j; p[q * 3] = x; p[q * 3 + 1] = IslandWorld.edgeHeight(e, w) + up; p[q * 3 + 2] = z; ref[q * 3 + 1] = 1f
            val o = q * 7; at[o + 3] = 1f
            if (e < -0.002f) {
                val n1 = SN.fbm(x * 0.42f + 14f, z * 0.42f, 3, 95); val n2 = SN.vn(x * 1.3f, z * 1.3f, 97); val n3 = SN.fbm(x * 0.8f, z * 0.8f + 7f, 3, 99)
                val side = sstep(-IslandWorld.EDGE - 0.02f, -0.02f, e); val k = 0.92f + 0.14f * n1 + 0.05f * n2
                val pa = onPath(x, z) * (1f - side); val he = sstep(0.55f, 0.66f, n1) * (1f - side); val hr = sstep(0.45f, 0.6f, n3); val st = sstep(0.24f, 0.4f, up + 0.1f * (n3 - 0.5f)) * 0.8f
                for (c in 0..2) {
                    var v = mixf(cg[c], cs[c], side); v = mixf(v, mixf(lil[c], rose[c], hr), he * 0.85f) * k; v = mixf(v, stone[c] * (0.94f + 0.12f * n3), st)
                    at[o + c] = mixf(v, lane[c] * (0.92f + 0.1f * n2), pa)
                }
                at[o + 4] = mixf(1.1f - 0.3f * side, 0.3f, max(pa, st))
            } else if (e <= w) {
                val f = e / w; val wet = sstep(0.7f, 1f, f); val k = 0.95f + 0.08f * SN.fbm(x * 0.7f, z * 0.7f + 3f, 2, 9)
                for (c in 0..2) at[o + c] = mixf(sand[c], wetC[c], wet) * k
                at[o + 4] = 0.3f
            } else for (c in 0..2) at[o + c] = under[c]
        }
        val first = b.nv
        b.grid(rows, cols, p, ref, at, true)
        for (q in first until first + 2 * cols) { b.v[q * IV + 3] = 0f; b.v[q * IV + 4] = 1f; b.v[q * IV + 5] = 0f }
    }

    // ------------------------------------------------------------------ pierre : prismes à facettes nettes, colonnes du rivage
    private fun facet(b: IB, p: FloatArray, nx: Float, ny: Float, nz: Float) {
        val n = p.size / 3; val ids = IntArray(n) { b.vtx(p[it * 3], p[it * 3 + 1], p[it * 3 + 2], nx, ny, nz) }
        val ax = p[3] - p[0]; val ay = p[4] - p[1]; val az = p[5] - p[2]; val bx = p[6] - p[0]; val by = p[7] - p[1]; val bz = p[8] - p[2]
        val same = (ay * bz - az * by) * nx + (az * bx - ax * bz) * ny + (ax * by - ay * bx) * nz >= 0f
        for (k in 1 until n - 1) if (same) b.tri(ids[0], ids[k], ids[k + 1]) else b.tri(ids[0], ids[k + 1], ids[k])
    }
    /** Colonne à [n] pans, de y0 à y1, arête du haut cassée ; [tip] > 0 : elle finit en pointe de cette hauteur. [top] : couleur du dessus. */
    private fun prism(b: IB, x: Float, z: Float, r: Float, y0: Float, y1: Float, turn: Float, n: Int, side: Int, top: Int, shade: Float = 1f, tip: Float = 0f, r0: Float = r) {
        val bev = if (tip > 0f) 0f else r * 0.16f; val ri = r - bev
        val cap = FloatArray(n * 3)
        for (k in 0 until n) {
            val a0 = turn + k * TAU / n; val a1 = turn + (k + 1) * TAU / n; val am = (a0 + a1) / 2f
            val c0 = cos(a0); val s0 = sin(a0); val c1 = cos(a1); val s1 = sin(a1); val cm = cos(am); val sm = sin(am)
            b.hex(side, shade * (0.96f + 0.08f * hash01(k, n)))
            facet(b, floatArrayOf(x + c0 * r0, y0, z + s0 * r0, x + c1 * r0, y0, z + s1 * r0, x + c1 * r, y1 - bev, z + s1 * r, x + c0 * r, y1 - bev, z + s0 * r), cm, 0.05f, sm)
            if (tip > 0f) { val l = sqrt(r * r * 0.75f + tip * tip); facet(b, floatArrayOf(x + c0 * r, y1, z + s0 * r, x + c1 * r, y1, z + s1 * r, x, y1 + tip, z), cm * tip / l, r * 0.87f / l, sm * tip / l) }
            else {
                b.hex(top, shade); facet(b, floatArrayOf(x + c0 * r, y1 - bev, z + s0 * r, x + c1 * r, y1 - bev, z + s1 * r, x + c1 * ri, y1, z + s1 * ri, x + c0 * ri, y1, z + s0 * ri), cm * 0.7f, 0.7f, sm * 0.7f)
                cap[k * 3] = x + c0 * ri; cap[k * 3 + 1] = y1; cap[k * 3 + 2] = z + s0 * ri
            }
        }
        if (tip <= 0f) facet(b, cap, 0f, 1f, 0f)
    }
    /** Les falaises : des colonnes de pierre serrées, plus hautes au nord, qui descendent en marches vers la mer. */
    private fun causeway(b: IB) {
        val cols = intArrayOf(0x8D87A8, 0x9C96B6, 0xA9A3BF, 0x938FB4)
        for (row in 0..2) {
            var a = 0.05f * row
            while (a < TAU) {
                val r = WonderWorld.outline(a) + 0.02f + 0.31f * row; val step = 0.345f / r; a += step
                val sea = WonderWorld.sandWidth(a); val s = sin(a)
                if (sea > 0.42f - 0.05f * row || s > 0.8f) continue
                val toWest = abs(a - PI.toFloat() - 0.1f); if (toWest < 0.2f) continue                          // (l'arrivée du gué)
                if (mask and WonderWorld.LINK != 0 && abs(r * s - AmberWorld.LK_Z0) < 0.42f && cos(a) > 0f) continue           // (le départ du petit train)
                val n = SN.fbm(cos(a) * 3.1f + 3f, sin(a) * 3.1f, 3, 171); val h1 = hash01((a * 100f).toInt(), 60 + row)
                if (n < 0.40f + 0.06f * row + 0.05f * h1 && s > -0.93f) continue                                       // (au nord, le rang est sans trou)
                val x = cos(a) * r + 0.03f * (h1 - 0.5f); val z = sin(a) * r; val north = sstep(0.1f, -0.8f, s)
                val top = when (row) { 0 -> GRASS + 0.03f + 0.16f * h1 + 0.30f * north * n; 1 -> 0.26f + 0.14f * h1 + 0.24f * north; else -> 0.08f + 0.12f * h1 + 0.1f * north }
                val id = occ.newId(); b.owner = id; b.contact = false; b.mat(fuzz = 0.25f)
                val c = cols[(h1 * 3.99f).toInt()]; val mossy = row == 0 && hash01((a * 100f).toInt(), 70) > 0.45f
                prism(b, x, z, 0.178f, -0.5f, top, a + 0.2f * h1, 6, c, if (mossy) MOSS else c, 0.95f + 0.1f * h1)
                occ.capsule(x, 0f, z, x, top - 0.14f, z, 0.15f, id, 0.7f)
            }
        }
        b.mat()
    }

    // ------------------------------------------------------------------ le gué : des pierres plates qui flottent, une pierre de lune toutes les quatre
    private fun link(b: IB) {
        b.contact = false
        for (i in 0 until WonderWorld.LK_N) {
            val id = occ.newId(); b.owner = id
            val x = mixf(WonderWorld.LK_X0, WonderWorld.LK_X1, i / (WonderWorld.LK_N - 1f)); val z = WonderWorld.linkZ(x); val y = WonderWorld.linkY(x); val h = hash01(i, 181)
            b.mat(fuzz = 0.3f, sway = 0.5f); b.hex(if (i % 3 == 0) 0xA7A1BD else 0xB4AEC7, 0.95f + 0.1f * h)
            b.blob(x, y - 0.075f, z, 0.275f + 0.02f * h, 0.075f, 0.40f, 180 + i, 0.09f, 9, 18)
            b.hex(0x8D87A8); b.blob(x + 0.04f * (h - 0.5f), y - 0.2f, z, 0.18f, 0.15f, 0.25f, 210 + i, 0.16f, 8, 12)
            b.hex(MOSS); b.mat(fuzz = 1f, sway = 0.5f); if (i % 2 == 0) b.blob(x + 0.1f * (h - 0.5f), y - 0.02f, z + (if (h > 0.5f) 0.24f else -0.24f), 0.13f, 0.035f, 0.1f, i, 0.1f, 6, 10)
            occ.capsule(x, y - 0.1f, z - 0.2f, x, y - 0.1f, z + 0.2f, 0.17f, id, 0.5f)
            if (i % 4 == 0) { b.mat(sway = 0.5f); crystal(b, x, y - 0.05f, z - 0.36f, 0.05f, 0.18f, -12f, 0f, 0xBFE3F2) }
        }
        b.mat()
    }

    // ------------------------------------------------------------------ au milieu : trois marches rondes, un berceau de bronze pour les anneaux
    private fun dais(b: IB) {
        val id = occ.newId(); b.owner = id; b.contact = false
        b.push(); b.translate(WonderWorld.OR_X, GRASS, WonderWorld.OR_Z); b.mat(fuzz = 0.22f)
        for (k in 0..2) { val r = 1.14f - 0.2f * k; val y = 0.075f * k; b.hex(intArrayOf(0xCFC8DC, 0xDDD6E6, 0xEAE4EF)[k]); b.lathe(floatArrayOf(y - 0.03f, y + 0.055f, y + 0.075f, y + 0.0752f), floatArrayOf(r, r, r - 0.025f, 0f), 56) }
        b.hex(0xD2A34C); ringFlat(b, 0.60f, 0.66f, 0.2275f); for (k in 0 until 12) { val a = k / 12f * TAU; b.blob(cos(a) * 1.035f, 0.08f, sin(a) * 1.035f, 0.035f, 0.022f, 0.035f, 0, 0f, 5, 9) }
        b.hex(0xBEB6D0); b.lathe(floatArrayOf(0.2f, 0.26f, 0.3f, 0.42f, 0.47f, 0.471f), floatArrayOf(0.34f, 0.33f, 0.2f, 0.15f, 0.2f, 0f), 28)
        // berceau : deux demi-cercles croisés
        val cy = WonderWorld.OR_Y - GRASS; val rr = 1.0f; b.hex(0xA8743F); b.mat(fuzz = 0.18f)
        for (q in 0..1) { b.push(); b.translate(0f, cy, 0f); b.rotate(45f + 90f * q, 0f, 1f, 0f)
            val n = 22; for (k in 0 until n) { val a0 = PI.toFloat() * (1.12f + 0.76f * k / n); val a1 = PI.toFloat() * (1.12f + 0.76f * (k + 1) / n); b.tube(cos(a0) * rr, sin(a0) * rr, 0f, cos(a1) * rr, sin(a1) * rr, 0f, 0.05f, 0.05f, 9, k == 0 || k == n - 1) }
            b.hex(0xE0B052); for (g in 0..1) { val a = PI.toFloat() * (1.12f + 0.76f * g); b.sphere(cos(a) * rr, sin(a) * rr, 0f, 0.085f, 9, 13) }; b.hex(0xA8743F); b.pop() }
        b.mat(); b.pop()
        occ.sphere(0f, GRASS + 0.05f, WonderWorld.OR_Z, 0.8f, id, 0.35f); occ.sphere(0f, WonderWorld.OR_Y, WonderWorld.OR_Z, 0.42f, id, 0.4f)
    }

    // ------------------------------------------------------------------ plantes : champignons, cristaux, bruyère, nénuphars
    private fun shroom(b: IB, x: Float, z: Float, h: Float, r: Float, c: Int, lx: Float, lz: Float, y: Float = Float.NaN) {
        val g = if (y.isNaN()) gy(x, z) else y; val tx = x + lx; val tz = z + lz
        b.hex(0xF1E6D6); b.mat(fuzz = 0.3f); b.tube(x, g - 0.03f, z, x + lx * 0.35f, g + h * 0.5f, z + lz * 0.35f, r * 0.3f, r * 0.2f, 12, false); b.tube(x + lx * 0.35f, g + h * 0.5f, z + lz * 0.35f, tx, g + h, tz, r * 0.2f, r * 0.19f, 12, false)
        b.push(); b.translate(tx, g + h, tz); b.rotate(lx / h * 40f, 0f, 0f, -1f); b.rotate(lz / h * 40f, 1f, 0f, 0f)
        b.hex(0xF6E7D4); b.lathe(floatArrayOf(0.02f, 0.0f, -0.03f), floatArrayOf(0f, r * 0.55f, r * 0.95f), 26)
        b.hex(c); b.mat(fuzz = 0.45f); b.lathe(floatArrayOf(-0.035f, -0.02f, 0.05f * r / 0.4f, 0.2f * r, 0.42f * r, 0.6f * r, 0.7f * r, 0.73f * r), floatArrayOf(r * 0.95f, r, r * 1.01f, r * 0.93f, r * 0.75f, r * 0.48f, r * 0.2f, 0f), 30)
        b.hex(0xFFF4E4); b.mat(fuzz = 0.3f)
        for (k in 0 until 8) { val a = k * 2.4f + h * 9f; val q = if (k == 0) 0.12f else 0.42f + 0.4f * hash01(k, 191); val u = sqrt(1f - q * q * 0.86f); b.blob(cos(a) * r * q, r * 0.735f * u, sin(a) * r * q, r * 0.105f, r * 0.05f, r * 0.105f, 0, 0f, 5, 9) }
        b.pop(); b.mat()
    }
    private fun shroomPatch(b: IB, x: Float, z: Float, k: Float, seed: Int) {
        val id = occ.newId(); b.owner = id; b.contact = true
        shroom(b, x, z, 0.62f * k, 0.36f * k, CAPS[seed % 3], 0.06f * k, 0.02f)
        shroom(b, x - 0.36f * k, z + 0.16f * k, 0.36f * k, 0.22f * k, CAPS[(seed + 1) % 3], -0.07f * k, 0.03f)
        shroom(b, x + 0.3f * k, z + 0.26f * k, 0.22f * k, 0.15f * k, CAPS[(seed + 2) % 3], 0.05f * k, 0.03f)
        val g = gy(x, z); occ.sphere(x + 0.06f * k, g + 0.7f * k, z, 0.3f * k, id); occ.sphere(x - 0.42f * k, g + 0.4f * k, z + 0.18f * k, 0.18f * k, id); occ.sphere(x + 0.34f * k, g + 0.25f * k, z + 0.28f * k, 0.12f * k, id)
    }
    /** Cristal : prisme à six pans, pointu, penché de [rx] et [rz] degrés. */
    private fun crystal(b: IB, x: Float, y: Float, z: Float, r: Float, h: Float, rx: Float, rz: Float, c: Int) {
        b.push(); b.translate(x, y, z); b.rotate(rx, 1f, 0f, 0f); b.rotate(rz, 0f, 0f, 1f); prism(b, 0f, 0f, r, 0f, h, x * 7f + z, 6, c, c, 1f, r * 1.5f, r * 0.8f); b.pop()
    }
    private fun crystalPatch(b: IB, x: Float, z: Float, k: Float, seed: Int) {
        val id = occ.newId(); b.owner = id; b.contact = true; val g = gy(x, z) - 0.05f
        val a = intArrayOf(0xA58CEB, 0x86CBE8, 0xE59AC6)[seed % 3]; val c = intArrayOf(0xC3AEF5, 0xB4E2F2, 0xF2BEDA)[seed % 3]
        b.mat(fuzz = 0.12f)
        crystal(b, x, g, z, 0.15f * k, 0.72f * k, 3f, -4f, a); crystal(b, x - 0.2f * k, g, z + 0.05f * k, 0.11f * k, 0.5f * k, 6f, 22f, c); crystal(b, x + 0.2f * k, g, z + 0.04f * k, 0.12f * k, 0.42f * k, 4f, -24f, c)
        crystal(b, x + 0.05f * k, g, z + 0.2f * k, 0.09f * k, 0.28f * k, 26f, -6f, a); crystal(b, x - 0.12f * k, g, z - 0.18f * k, 0.1f * k, 0.56f * k, -16f, 9f, a); crystal(b, x - 0.33f * k, g, z + 0.14f * k, 0.07f * k, 0.2f * k, 20f, 34f, a)
        b.mat(); for (q in 0 until 5) { val t = q * 1.26f + seed; kit.rock(b, x + cos(t) * 0.42f * k, z + sin(t) * 0.34f * k, 0.09f * k + 0.04f * hash01(q, seed), 0xA9A3BF, 220 + q + seed * 7) }
        occ.capsule(x, g, z, x, g + 0.7f * k, z, 0.17f * k, id)
    }
    private fun heather(b: IB, x: Float, z: Float, c: Int, s: Float) {
        val y = gy(x, z); b.owner = 0; b.contact = false
        for (k in 0 until 6) { val a = k * 1.05f + x; val d = 0.05f * s; val h = (0.13f + 0.07f * hash01(k, 203)) * s; b.hex(0x5E9E86); b.mat(fuzz = 0.5f, sway = 0.1f); b.tube(x + cos(a) * d, y - 0.01f, z + sin(a) * d, x + cos(a) * d * 1.6f, y + h * 0.5f, z + sin(a) * d * 1.6f, 0.014f, 0.014f, 5, false)
            b.hex(c, 0.92f + 0.14f * hash01(k, 205)); b.mat(fuzz = 0.9f, sway = 0.4f); b.tube(x + cos(a) * d * 1.5f, y + h * 0.45f, z + sin(a) * d * 1.5f, x + cos(a) * d * 2.1f, y + h * 1.25f, z + sin(a) * d * 2.1f, 0.03f * s, 0.012f * s, 6) }
        b.mat()
    }
    private fun nature(b: IB) {
        // arbres mauves et roses, au bord
        for ((k, q) in arrayOf(floatArrayOf(-0.95f, -5.2f, 0.46f), floatArrayOf(1.0f, -5.3f, 0.5f), floatArrayOf(3.65f, -2.1f, 0.38f), floatArrayOf(-3.5f, 3.2f, 0.4f), floatArrayOf(1.0f, 2.75f, 0.27f), floatArrayOf(-3.55f, 0.2f, 0.28f)).withIndex())
            kit.roundTree(b, q[0], q[1], q[2], intArrayOf(0xC79BE2, 0xE5A3C6, 0xB692E4, 0xE5A3C6, 0xC79BE2, 0xD9A0D2)[k], 230 + k)
        kit.bush(b, -2.1f, -1.5f, 0.2f, 0x6BB391, 240); if (mask and WonderWorld.LINK == 0) kit.bush(b, 3.4f, 0.4f, 0.24f, 0x6BB391, 241); kit.bush(b, 1.15f, 5.75f, 0.2f, 0x77BF9A, 242); kit.bush(b, -1.25f, 5.65f, 0.22f, 0x6BB391, 243)
        for (k in 0 until 64) {
            val x = (hash01(k, 21) - 0.5f) * 7.9f; val z = (hash01(k, 24) - 0.5f) * 11.6f; val a = atan2(z, x)
            if (sqrt(x * x + z * z) > WonderWorld.outline(a) - 0.3f || onPath(x, z) > 0.02f || (x * x + (z - WonderWorld.OR_Z).pow(2)) < 1.7f) continue
            if (WonderWorld.Slot.entries.any { has(it) && (x - it.x).pow(2) + (z - it.z).pow(2) < (it.r - 0.1f).pow(2) }) continue
            if ((WonderWorld.SHROOMS + WonderWorld.CRYSTALS).any { (x - it[0]).pow(2) + (z - it[1]).pow(2) < 0.3f }) continue
            heather(b, x, z, HEATH[k % HEATH.size], 1f + 0.35f * hash01(k, 27))
        }
        // nénuphars dans la crique de gauche, une fleur de lune sur deux
        for ((k, q) in arrayOf(floatArrayOf(-2.75f, 5.5f, 0.34f), floatArrayOf(-2.2f, 5.85f, 0.24f), floatArrayOf(-3.3f, 5.15f, 0.27f), floatArrayOf(-2.65f, 6.15f, 0.2f)).withIndex()) {
            b.owner = occ.newId(); b.contact = false; b.push(); b.translate(q[0], 0.012f, q[1]); b.rotate(70f * k, 0f, 1f, 0f)
            b.mat(fuzz = 0.35f); b.lathe(floatArrayOf(0f, 0.022f, 0.03f, 0.018f, 0.016f), floatArrayOf(q[2], q[2] * 1.02f, q[2] * 0.96f, q[2] * 0.88f, 0f), 30) { u, _, _ -> b.hex(if (u < 0.07f) 0x4F9C86 else 0x74BE98); b.ao = 1f }
            if (k % 2 == 0) { b.mat(fuzz = 0.15f); for (row in 0..1) for (g in 0 until 7) { b.push(); b.rotate(g * 51.4f + row * 25f, 0f, 1f, 0f); b.translate(0f, 0.05f + 0.03f * row, 0.075f - 0.02f * row); b.rotate(-34f - 22f * row, 1f, 0f, 0f); b.hex(if (row == 0) 0xF1C3DE else 0xFBE4EF); b.blob(0f, 0f, 0f, 0.035f, 0.014f, 0.075f, 0, 0f, 5, 8); b.pop() }
                b.hex(0xF6D27A); b.sphere(0f, 0.1f, 0f, 0.03f, 6, 9) }
            b.mat(); b.pop()
        }
    }

    /** À la place d'un jeu absent : un coin sauvage de l'île, comme s'il avait toujours été là. */
    private fun wild(b: IB, s: WonderWorld.Slot) {
        val k0 = s.ordinal
        when (s) {
            WonderWorld.Slot.MARBLE -> { crystalPatch(b, s.x - 0.1f, s.z - 0.35f, 1.5f, 0); crystalPatch(b, s.x + 0.6f, s.z + 0.3f, 0.8f, 2); crystalPatch(b, s.x - 0.7f, s.z + 0.35f, 0.75f, 1); kit.roundTree(b, s.x + 0.2f, s.z + 0.85f, 0.26f, 0xC79BE2, 260) }
            WonderWorld.Slot.HOLE -> { for (k in 0 until 8) { val a = k / 8f * TAU; val q = occ.newId(); b.owner = q; b.contact = true; val x = s.x + cos(a) * 0.78f; val z = s.z + sin(a) * 0.72f; val h = 0.3f + 0.2f * hash01(k, 263); shroom(b, x, z, h, h * 0.62f, CAPS[k % 3], cos(a) * 0.05f, sin(a) * 0.05f); occ.sphere(x, gy(x, z) + h, z, h * 0.5f, q) }
                kit.rock(b, s.x, s.z, 0.34f, 0xB4AEC7, 261, 0.75f); kit.rock(b, s.x + 0.3f, s.z + 0.12f, 0.17f, 0xA7A1BD, 262) }
            WonderWorld.Slot.BROOM -> for (k in 0 until 6) { val a = k / 6f * TAU + 0.3f; val q = occ.newId(); b.owner = q; b.contact = true; val x = s.x + cos(a) * 0.8f; val z = s.z + sin(a) * 0.75f; val h = 0.55f + 0.4f * hash01(k, 265)
                b.mat(fuzz = 0.3f); b.hex(if (k % 2 == 0) 0xB4AEC7 else 0xA7A1BD); b.push(); b.translate(x, gy(x, z) + h * 0.45f, z); b.rotate(-a * 57.3f, 0f, 1f, 0f); b.rotate(6f * (hash01(k, 266) - 0.5f), 0f, 0f, 1f); b.rbox(0.09f, h / 2f, 0.17f, 0.07f, 3); b.pop(); b.mat(); occ.capsule(x, GRASS, z, x, GRASS + h * 0.8f, z, 0.13f, q) }
            WonderWorld.Slot.DRAGON -> { crystalPatch(b, s.x, s.z, 1.3f, 1); kit.rock(b, s.x + 0.6f, s.z + 0.2f, 0.4f, 0xA7A1BD, 267, 0.9f); kit.rock(b, s.x - 0.6f, s.z - 0.1f, 0.5f, 0x9C96B6, 268, 1f) }
            WonderWorld.Slot.MINE -> { kit.rock(b, s.x, s.z, 0.42f, 0xA7A1BD, 271, 0.9f); crystalPatch(b, s.x - 0.45f, s.z + 0.35f, 0.7f, 1) }
            WonderWorld.Slot.DUEL -> { kit.roundTree(b, s.x, s.z, 0.5f, 0xE5A3C6, 269); val q = occ.newId(); b.owner = q; b.contact = true; shroom(b, s.x + 0.7f, s.z + 0.3f, 0.34f, 0.22f, CAPS[0], 0.04f, 0f); shroom(b, s.x - 0.65f, s.z + 0.4f, 0.28f, 0.18f, CAPS[2], -0.04f, 0f) }
        }
        for (i in 0 until 12) { val a = i * 2.4f + k0; val d = s.r * sqrt((i + 1) / 12f); heather(b, s.x + cos(a) * d, s.z + sin(a) * d * 0.95f, HEATH[(i + k0) % HEATH.size], 1.15f) }
    }

    // ------------------------------------------------------------------ Soleil contre Lune : une table basse, deux coussins face à face
    private fun duel(b: IB) {
        val s = WonderWorld.Slot.DUEL; val id = occ.newId(); b.owner = id; b.contact = true
        val y = gy(s.x, s.z); b.push(); b.translate(s.x, y, s.z); b.scale(1.3f)
        // une estrade de pierre, puis le tapis, moitié jour, moitié nuit
        b.mat(fuzz = 0.25f); b.lathe(floatArrayOf(-0.03f, 0.115f, 0.14f, 0.14f), floatArrayOf(0.84f, 0.83f, 0.80f, 0f), 44) { _, v, _ -> b.hex(if (v < 0.5f) 0xB9B1CC else 0xDDD6E6); b.ao = 1f }
        b.push(); b.translate(0f, 0.14f, 0f)
        b.lathe(floatArrayOf(-0.02f, 0.025f, 0.035f, 0.035f), floatArrayOf(0.74f, 0.75f, 0.70f, 0f), 40) { u, v, _ ->
            val day = u > 0.5f; b.hex(if (v < 0.6f) 0xFFF4EC else if (day) 0xFFC766 else 0x6C7FD8); b.fuzz = 0.5f; b.ao = 1f }
        b.mat(fuzz = 0.25f)
        b.hex(0xB98455); b.tube(0f, 0.03f, 0f, 0f, 0.36f, 0f, 0.13f, 0.09f, 16, false)
        b.push(); b.translate(0f, 0.38f, 0f); b.lathe(floatArrayOf(-0.04f, -0.035f, 0.02f, 0.04f, 0.04f), floatArrayOf(0f, 0.41f, 0.43f, 0.40f, 0f), 40) { _, v, _ -> b.hex(if (v > 0.8f) 0xFFF1DC else 0xE0AE78); b.ao = 1f }; b.pop()
        for (sg in -1..1 step 2) {
            b.mat(fuzz = 0.45f); b.hex(if (sg > 0) 0xF59A3C else 0x4F63C4)
            b.push(); b.translate(sg * 0.61f, 0.13f, 0f); b.rbox(0.13f, 0.10f, 0.17f, 0.07f, 3); b.pop()
        }
        // sur la table : un grand soleil et une grande lune en bonnet, tournés vers nous
        b.mat(fuzz = 0.2f); b.push(); b.translate(0.215f, 0.62f, 0.02f); b.rotate(-38f, 1f, 0f, 0f); b.hex(0xFFC52E); b.sphere(0f, 0f, 0f, 0.165f, 14, 22)
        for (k in 0 until 10) { val a = (k + 0.5f) / 10f * TAU; b.hex(0xFF9A3A); b.tube(cos(a) * 0.155f, sin(a) * 0.155f, 0f, cos(a) * 0.27f, sin(a) * 0.27f, 0f, 0.05f, 0.014f, 9, true) }
        b.pop()
        b.hex(0xDCE2FF); b.sphere(-0.22f, 0.60f, 0.02f, 0.17f, 14, 22); b.hex(0x5B6FD0); b.tube(-0.24f, 0.67f, -0.06f, -0.37f, 0.86f, -0.2f, 0.135f, 0.02f, 18, true); b.hex(0xFFF4EC); b.sphere(-0.38f, 0.875f, -0.21f, 0.045f, 9, 12)
        b.mat(); b.pop(); b.pop()
        occ.sphere(s.x, y + 0.25f, s.z, 0.55f, id, 0.6f); for (sg in -1..1 step 2) { occ.sphere(s.x + sg * 0.79f, y + 0.3f, s.z, 0.2f, id, 0.7f); occ.sphere(s.x + sg * 0.28f, y + 0.98f, s.z, 0.22f, id, 0.6f) }
    }

    // ------------------------------------------------------------------ le nid du dragon : un rocher, une couronne de pierre, une vasque
    private fun nest(b: IB) {
        val s = WonderWorld.Slot.DRAGON; val id = occ.newId(); b.owner = id; b.contact = false
        b.push(); b.translate(s.x, WonderWorld.foot(s), s.z)
        for (k in 0 until 9) { val a = k / 9f * TAU; b.hex(0x8E8A94, 0.9f + 0.16f * hash01(k, 31)); b.blob(cos(a) * 0.52f, 0.12f + 0.1f * hash01(k, 32), sin(a) * 0.46f, 0.32f, 0.42f + 0.2f * hash01(k, 33), 0.3f, 20 + k, 0.16f, 9, 12) }
        b.hex(0x9C97A0); b.blob(0f, 0.5f, 0f, 0.6f, 0.62f, 0.55f, 41, 0.10f, 12, 18); b.hex(0xB9B2B0); b.lathe(floatArrayOf(0.85f, 1.0f, 1.06f, 1.06f), floatArrayOf(0.52f, 0.62f, 0.6f, 0f), 22)
        for (k in 0 until 7) { val a = PI.toFloat() * (1f + (k + 0.5f) / 7f); var x = cos(a) * 0.55f; var y = 1.02f; var z = sin(a) * 0.52f; val h = 0.62f - 0.09f * abs(k - 3); b.hex(0xEFE7DA); for (j in 1..4) { val u = j / 4f; val r = 0.55f + 0.16f * sin(u * 2.4f); val x1 = cos(a) * r; val y1 = 1.02f + h * u; val z1 = sin(a) * r * 0.95f; b.tube(x, y, z, x1, y1, z1, 0.05f * (1.1f - (j - 1) / 4f), 0.05f * (1.1f - u) + 0.004f, 7); x = x1; y = y1; z = z1 } }
        b.hex(0xE0A848); b.lathe(floatArrayOf(1.05f, 1.12f, 1.16f, 1.26f, 1.25f, 1.18f), floatArrayOf(0.1f, 0.05f, 0.12f, 0.2f, 0.17f, 0f), 18); b.hex(0xFF9A3A); b.blob(0f, 1.24f, 0f, 0.13f, 0.06f, 0.13f, 3, 0.1f, 7, 10)
        b.hex(0x6FA84A); b.mat(fuzz = 0.8f); for (k in 0 until 5) { val a = 0.4f + k * 1.3f; b.blob(cos(a) * 0.66f, 0.42f + 0.1f * hash01(k, 35), sin(a) * 0.58f, 0.16f, 0.09f, 0.15f, k, 0.1f, 6, 9) }; b.mat()
        b.pop(); occ.sphere(s.x, WonderWorld.foot(s) + 0.45f, s.z, 0.68f, id, 0.6f)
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

    // ------------------------------------------------------------------ la vieille tour : un rocher, un mur de travers, un toit pointu qui penche
    private fun oldTower(b: IB) {
        val s = WonderWorld.Slot.BROOM; val id = occ.newId(); b.owner = id; b.contact = false; b.push(); b.translate(s.x, WonderWorld.foot(s), s.z)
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
        b.pop(); occ.sphere(s.x, 0.45f, s.z, 0.55f, id, 0.6f); occ.capsule(s.x, 0.7f, s.z, s.x, 1.9f, s.z, 0.30f, id)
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

    // ------------------------------------------------------------------ la tour à billes : un îlot de sable, un mât, un toboggan de bois en spirale
    private fun marbleRun(b: IB) {
        val s = WonderWorld.Slot.MARBLE; val id = occ.newId(); b.owner = id; b.contact = false; val w = WonderWorld
        b.push(); b.translate(s.x, WonderWorld.foot(s), s.z)
        // socle rond en planches, mât, chapeau, cloche
        b.hex(0xC58A52); b.lathe(floatArrayOf(-0.1f, 0.24f, 0.3f, 0.31f), floatArrayOf(0.8f, 0.8f, 0.76f, 0f), 36); b.hex(0xA86F3E); b.lathe(floatArrayOf(0.14f, 0.15f, 0.2f, 0.21f), floatArrayOf(0.8f, 0.815f, 0.815f, 0.8f), 36)
        b.hex(0xE9C48C); b.lathe(floatArrayOf(0.3f, 0.36f, 0.4f, 1.98f, 2.0f), floatArrayOf(0.2f, 0.19f, 0.115f, 0.1f, 0f), 18)
        b.hex(0x2F8F96); b.lathe(floatArrayOf(1.9f, 1.92f, 2.02f, 2.14f, 2.2f), floatArrayOf(0.2f, 0.26f, 0.2f, 0.08f, 0f), 24); b.hex(0xE0B04A); b.sphere(0f, 2.24f, 0f, 0.07f, 9, 13)
        // toboggan : le fond, puis les deux bords
        val n = 78
        fun at(k: Int, r: Float, dy: Float): FloatArray { val u = k / n.toFloat(); val a = u * w.RUN_TURNS * TAU; return floatArrayOf(cos(a) * r, mixf(w.RUN_Y1, w.RUN_Y0, u) + dy, sin(a) * r) }
        for (k in 0 until n) for (q in 0..4) { val r = w.RUN_R + (q - 2) * 0.062f; val dy = -0.075f + 0.02f * (q - 2) * (q - 2); val p = at(k, r, dy); val o = at(k + 1, r, dy); b.hex(if (q == 0 || q == 4) 0xD8492F else 0xE7B877, if (q in 1..3) 0.96f + 0.05f * (k % 2) else 1f); b.tube(p[0], p[1], p[2], o[0], o[1], o[2], 0.042f, 0.042f, 8, k == 0 || k == n - 1) }
        // consoles du mât vers le toboggan
        b.hex(0xB5784E); for (k in 4 until n step 9) { val p = at(k, w.RUN_R - 0.05f, -0.10f); b.tube(0f, p[1] - 0.10f, 0f, p[0], p[1], p[2], 0.035f, 0.03f, 7) }
        // la bille arrive dans un seau, une cloche au-dessus du dernier virage
        val e = at(n, w.RUN_R, 0f); val a = w.RUN_TURNS * TAU; val bx = e[0] - sin(a) * 0.17f; val bz = e[2] + cos(a) * 0.17f
        b.push(); b.translate(bx, 0.3f, bz); b.hex(0x3E7FC0); b.lathe(floatArrayOf(0f, 0.02f, 0.12f, 0.13f, 0.05f), floatArrayOf(0.1f, 0.115f, 0.145f, 0.12f, 0f), 20); b.pop()
        b.pop(); occ.sphere(s.x, 0.7f, s.z, 0.5f, id, 0.6f); occ.sphere(s.x, 1.4f, s.z, 0.45f, id, 0.5f)
    }

    /** Le trou gourmand : un puits de terre bordé de pierres, une voiture et un arbre qui y basculent. */
    private fun pitfall(b: IB) {
        val s = WonderWorld.Slot.HOLE; val id = occ.newId(); b.owner = id; b.contact = false
        b.push(); b.translate(s.x, GRASS, s.z)
        val ring = intArrayOf(0xCDBB9C, 0xDCCBAE, 0xE6D8BE, 0x6E4A2C, 0xA5683A, 0x6B3A26, 0x2A1719, 0x140C12, 0x0E080D)
        b.lathe(floatArrayOf(-0.02f, 0.045f, 0.075f, 0.066f, 0.052f, 0.040f, 0.030f, 0.022f, 0.018f), floatArrayOf(0.74f, 0.71f, 0.62f, 0.56f, 0.545f, 0.50f, 0.44f, 0.34f, 0.001f), 48) { _, v, _ -> b.hex(ring[(v * 8f + 0.5f).toInt().coerceIn(0, 8)]); b.fuzz = 0.2f; b.ao = 1f }
        b.mat(fuzz = 0.15f)
        for (k in 0 until 15) { val a = k / 15f * TAU; b.hex(if (k % 3 == 0) 0xD9CBB2 else if (k % 3 == 1) 0xEFE4CE else 0xE4D6BC); b.push(); b.translate(cos(a) * 0.635f, 0.07f, sin(a) * 0.635f); b.rotate(-a * 180f / PI.toFloat(), 0f, 1f, 0f); b.rbox(0.078f, 0.045f + 0.012f * hash01(k, 77), 0.118f, 0.04f, 2); b.pop() }
        b.mat()
        // la voiture pique du nez, l'arbre suit
        b.push(); b.translate(-0.47f, 0.25f, -0.10f); b.rotate(12f, 0f, 1f, 0f); b.rotate(-34f, 0f, 0f, 1f)
        b.hex(0xE0523F); b.rbox(0.30f, 0.075f, 0.155f, 0.06f, 3); b.push(); b.translate(-0.03f, 0.12f, 0f); b.hex(0xF6EFE2); b.rbox(0.165f, 0.075f, 0.13f, 0.055f, 3); b.hex(0x3A5F86); b.paint = IslandModel.GLASS; b.rbox(0.172f, 0.045f, 0.105f, 0.03f, 2); b.paint = 0f; b.pop()
        b.hex(0x33303B); for (sx in -1..1 step 2) for (sz in -1..1 step 2) b.sphere(sx * 0.18f, -0.075f, sz * 0.145f, 0.068f, 8, 12)
        b.pop()
        b.push(); b.translate(0.50f, 0.07f, -0.26f); b.rotate(26f, 0.35f, 0f, 1f); b.hex(0x9A6A3E); b.tube(0f, 0f, 0f, 0f, 0.30f, 0f, 0.045f, 0.035f, 8, false); b.hex(0x5BAA48); b.sphere(0f, 0.44f, 0f, 0.20f, 12, 16); b.hex(0x72BE58); b.sphere(-0.06f, 0.54f, 0.05f, 0.13f, 10, 14); b.pop()
        b.pop()
        occ.capsule(s.x - 0.55f, GRASS + 0.2f, s.z - 0.1f, s.x - 0.3f, GRASS + 0.2f, s.z - 0.1f, 0.16f, id)
    }

    /** Mine de rien : un rocher percé d'une entrée étayée, une lanterne, des rails et un wagonnet de cristaux. */
    private fun adit(b: IB) {
        val s = WonderWorld.Slot.MINE; val id = occ.newId(); b.owner = id; b.contact = true
        kit.rock(b, s.x + 0.05f, s.z - 0.38f, 0.62f, 0x9C8E80, 281, 1.05f); kit.rock(b, s.x - 0.50f, s.z - 0.16f, 0.34f, 0xAB9C8C, 282, 1.0f); kit.rock(b, s.x + 0.56f, s.z - 0.14f, 0.36f, 0x93867A, 283, 1.1f)
        b.push(); b.translate(s.x, GRASS, s.z); b.contact = false; b.mat(fuzz = 0.12f)
        // le noir de la galerie, puis les étais
        b.hex(0x1A1210); b.push(); b.translate(0f, 0.27f, 0.13f); b.rbox(0.21f, 0.27f, 0.06f, 0.03f, 2); b.pop()
        for (k in -1..1 step 2) { b.hex(0x8A5C38); b.push(); b.translate(k * 0.25f, 0.29f, 0.20f); b.rotate(k * 4f, 0f, 0f, 1f); b.rbox(0.050f, 0.30f, 0.055f, 0.02f, 2); b.pop() }
        b.hex(0x9C6B42); b.push(); b.translate(0f, 0.60f, 0.21f); b.rotate(-2f, 0f, 0f, 1f); b.rbox(0.37f, 0.055f, 0.065f, 0.025f, 2); b.pop()
        b.hex(0x3E3936); b.sphere(0.31f, 0.50f, 0.27f, 0.035f, 6, 10); b.hex(0xFFD98A); b.sphere(0.31f, 0.435f, 0.27f, 0.050f, 8, 12); b.hex(0x3E3936); b.sphere(0.31f, 0.385f, 0.27f, 0.032f, 6, 10)
        // les rails sortent vers nous
        for (k in 0..4) { b.hex(0x6E4A30); b.push(); b.translate(0f, 0.018f, 0.24f + k * 0.125f); b.rbox(0.17f, 0.014f, 0.028f, 0.008f, 1); b.pop() }
        for (k in -1..1 step 2) { b.hex(0x8C857E); b.push(); b.translate(k * 0.11f, 0.045f, 0.50f); b.rbox(0.013f, 0.013f, 0.31f, 0.006f, 1); b.pop() }
        // le wagonnet et son chargement
        b.push(); b.translate(0f, 0.06f, 0.55f); b.hex(0x35302E); for (k in -1..1 step 2) for (j in -1..1 step 2) b.sphere(k * 0.115f, 0.035f, j * 0.085f, 0.042f, 6, 10)
        b.hex(0x9A683E); b.push(); b.translate(0f, 0.135f, 0f); b.rbox(0.125f, 0.075f, 0.155f, 0.02f, 2); b.pop(); b.hex(0xB47C4C); b.push(); b.translate(0f, 0.205f, 0f); b.rbox(0.145f, 0.018f, 0.175f, 0.012f, 1); b.pop(); b.mat()
        val gems = intArrayOf(0x3FB4F0, 0xF0533E, 0xFFB52E, 0x4FC4F5, 0xE8452F, 0x57C97A); for (k in 0 until 6) { b.hex(gems[k]); b.push(); b.translate(((k % 2) - 0.5f) * 0.12f, 0.235f + 0.012f * (k % 3), (k / 2 - 1) * 0.095f); b.rotate(k * 37f, 0.4f, 1f, 0.2f); b.rbox(0.043f, 0.043f, 0.043f, 0.012f, 1); b.pop() }
        b.pop(); b.pop(); b.mat()
        crystalPatch(b, s.x - 0.62f, s.z + 0.30f, 0.55f, 1); occ.capsule(s.x - 0.1f, GRASS + 0.1f, s.z + 0.55f, s.x + 0.1f, GRASS + 0.1f, s.z + 0.55f, 0.15f, id)
    }

    // ------------------------------------------------------------------ pièces animées
    /** Anneau plat et large (axe y), le chant un peu plus sombre. */
    private fun band(r: Float, w: Float, th: Float, c: Int, mark: Int) = IB().run {
        val n = 96; val m = 10; val p = FloatArray((n + 1) * (m + 1) * 3); val ref = FloatArray(p.size); val at = FloatArray((n + 1) * (m + 1) * 7); val c0 = rgb(c); val c1 = rgb(mark)
        for (i in 0..n) for (j in 0..m) {
            val a = i / n.toFloat() * TAU; val q = j / m.toFloat() * TAU; val cq = cos(q); val sq = sin(q)
            val ex = kotlin.math.sign(cq) * abs(cq).pow(0.6f); val ey = kotlin.math.sign(sq) * abs(sq).pow(0.6f)
            val rr = r + ex * th; val o = i * (m + 1) + j
            p[o * 3] = cos(a) * rr; p[o * 3 + 1] = ey * w; p[o * 3 + 2] = sin(a) * rr; ref[o * 3] = cos(a) * cq * w; ref[o * 3 + 1] = sq * th * 2f; ref[o * 3 + 2] = sin(a) * cq * w
            for (k in 0..2) at[o * 7 + k] = mixf(c0[k], c1[k], 0.55f * sstep(0.72f, 0.98f, abs(sq))); at[o * 7 + 3] = 1f; at[o * 7 + 4] = 0.12f
        }
        grid(n + 1, m + 1, p, ref, at, false); build()
    }
    private fun movers() {
        rings = arrayOf(band(0.90f, 0.062f, 0.022f, 0xE2B455, 0x9C6A2C), band(0.73f, 0.054f, 0.02f, 0xD3875A, 0x8E4E30), band(0.57f, 0.046f, 0.018f, 0x86A0D8, 0x4E629E))
        moon = IB().run { mat(fuzz = 0.35f); blob(0f, 0f, 0f, 0.27f, 0.27f, 0.27f, 7, 0.03f, 18, 26) { dx, dy, dz, _ -> val n = SN.fbm3(dx * 2.6f + 5f, dy * 2.6f, dz * 2.6f, 3, 9); hex(if (n > 0.58f) 0xD9CBE6 else 0xFFF3DA); ao = 1f }; build() }
        ball = IB().run { paint = 1f; hex(0xFFFFFF); sphere(0f, 0f, 0f, 1f, 12, 18); build() }
        turtle = IB().run {
            mat(fuzz = 0.3f); hex(0xE6CFA0); blob(0f, 0f, 0f, 0.225f, 0.07f, 0.28f, 0, 0f, 9, 18); hex(0x4F9079); blob(0f, 0.025f, 0f, 0.235f, 0.15f, 0.29f, 0, 0f, 12, 22, flatBottom = -0.1f)
            hex(0x7FC4A0); for (k in 0 until 7) { val a = k * TAU / 6f; val q = if (k == 6) 0f else 0.62f; blob(cos(a) * 0.235f * q, 0.03f + 0.15f * sqrt(1f - q * q) + 0.004f, sin(a) * 0.29f * q, 0.066f, 0.02f, 0.076f, 0, 0f, 6, 7) }
            hex(0x8FC7A2); tube(0f, 0.01f, 0.24f, 0f, 0.05f, 0.34f, 0.055f, 0.055f, 9); blob(0f, 0.07f, 0.4f, 0.075f, 0.065f, 0.085f, 0, 0f, 9, 13); hex(0x23252E); for (g in -1..1 step 2) sphere(g * 0.055f, 0.095f, 0.44f, 0.014f, 5, 7)
            hex(0x8FC7A2); for (g in -1..1 step 2) blob(g * 0.17f, 0f, -0.25f, 0.06f, 0.02f, 0.1f, 0, 0f, 6, 9); build() }
        flipper = IB().run { mat(fuzz = 0.3f); hex(0x8FC7A2); push(); translate(0.13f, 0f, -0.03f); rotate(18f, 0f, 1f, 0f); blob(0f, 0f, 0f, 0.16f, 0.02f, 0.065f, 0, 0f, 7, 12); pop(); build() }
        if (has(WonderWorld.Slot.DRAGON)) dragonlet()
        if (has(WonderWorld.Slot.BROOM)) flyer = rider()
        if (has(WonderWorld.Slot.MARBLE)) marble = IB().run { hex(0x3FA9D8); sphere(0f, 0f, 0f, 0.075f, 12, 16); hex(0xFFC53D); for (g in -1..1 step 2) blob(g * 0.045f, 0f, 0f, 0.034f, 0.05f, 0.05f, 0, 0f, 7, 10); build() }
    }
}
