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
// L'île aux aventures : la quatrième, au bout d'un petit chemin de fer sur
// pilotis. Prairie dorée, arbres d'automne, rochers de grès, une crique abritée
// au sud-est, entre un cap rocheux et une longue pointe.
// Quatre lieux (la galerie du dinosaure, le jardin du boa, la boulangerie du
// Goulu, le village du cerbère) et deux coins gardés pour les jeux à venir,
// en attendant un champ de citrouilles et un carré de tournesols.
// ===========================================================================

internal object AmberWorld {
    const val X = 3f * EastWorld.X; const val Z = -0.75f
    /** Où la mer de l'île aux merveilles laisse la place à celle-ci. */
    const val SEAM = X - 9.5f

    /** Un emplacement : la route du jeu, le centre et le rayon de sa zone (repère de l'île), le haut de son étiquette, sa légende. */
    enum class Slot(val route: String, val x: Float, val z: Float, val r: Float, val tipY: Float, val tipZ: Float, val dotY: Float) {
        /** La sortie de galerie : le dinosaure guette, dans le noir, au bout des rails. */
        RUN("run", -2.2f, -3.6f, 1.4f, 2.75f, -3.9f, 1.4f),
        /** Le village miniature : chaumières, château, et la niche à trois portes devant laquelle dort le cerbère. */
        VILLAGE("village", 2.2f, -3.5f, 1.4f, 2.45f, -3.9f, 1.2f),
        /** La boulangerie du Goulu : des lettres en biscuit à l'étal. */
        WORDS("words", -2.4f, 1.0f, 1.2f, 2.35f, 0.75f, 1.1f),
        /** Le jardin de sable ratissé : le boa, enroulé autour de sa pierre. */
        BOA("boa", 2.35f, 1.05f, 1.25f, 1.75f, 0.75f, 0.9f),
        /** Le grand plateau de laiton : une bille y rebondit de perle en perle, et chacune s'allume à son passage. */
        PEGS("pegs", -1.85f, 4.4f, 0.95f, 2.25f, 4.05f, 1.1f);
        val bit get() = 1 shl ordinal
    }
    fun slotOf(route: String): Slot? = Slot.entries.firstOrNull { it.route == route }
    /** Coins gardés pour les jeux à venir : x, z, rayon. Un jeu qui s'y installe devient un [Slot], et son décor de saison s'en va. */
    val SPARES = arrayOf(floatArrayOf(0.30f, 4.35f, 0.9f))

    /** Le plateau de Mille ricochets, debout : le centre de sa face, et ses perles en quinconce (x, y depuis ce centre). */
    const val PEG_Y = 0.80f; const val PEG_TILT = -24f; const val PEG_FACE = 0.075f
    val PEG_DOTS: Array<FloatArray> = buildList { for (row in 0..5) { val n = if (row % 2 == 0) 6 else 5; for (k in 0 until n) add(floatArrayOf((k - (n - 1) / 2f) * 0.19f, 0.44f - row * 0.165f)) } }.toTypedArray()

    /** Étiquette, légende, zone de toucher et rebond de chaque emplacement (monde). */
    val PLACES = Array(Slot.entries.size) { i ->
        val s = Slot.entries[i]
        IslandWorld.Place(floatArrayOf(X + s.x, s.tipY, Z + s.tipZ), floatArrayOf(X + s.x * 1.04f, s.dotY, Z + s.z), floatArrayOf(X + s.x, GRASS, Z + s.z, s.r), floatArrayOf(s.x, GRASS, s.z))
    }

    // ---- le chemin de fer (repère de l'île) : un viaduc de bois depuis l'île aux merveilles, puis une courbe jusqu'à la galerie ----
    const val LK_X0 = -14.6f; const val LK_X1 = -4.35f; const val LK_Z0 = 0.75f; const val LK_Z1 = -1.25f
    private fun linkU(x: Float) = ((x - LK_X0) / (LK_X1 - LK_X0)).coerceIn(0f, 1f)
    fun linkZ(x: Float) = mixf(LK_Z0, LK_Z1, sstep(0.05f, 0.95f, linkU(x)))
    fun linkY(x: Float) = GRASS + 0.02f + 0.62f * sin(PI.toFloat() * linkU(x)).coerceAtLeast(0f).pow(1.2f)
    fun onLink(wx: Float, wz: Float) = (wx - X).let { it in LK_X0 - 0.3f..LK_X1 + 0.2f && abs(wz - Z - linkZ(it)) < 0.95f }
    /** Bout des rails, au bord du noir de la galerie. */
    const val END_Z = -2.95f
    /** La voie sur l'île, de la rive (u = 0) à la galerie (u = 1) : x ou z. */
    fun railX(u: Float) = (1f - u) * (1f - u) * LK_X1 + (2f * u * (1f - u) + u * u) * Slot.RUN.x
    fun railZ(u: Float) = ((1f - u) * (1f - u) + 2f * u * (1f - u)) * LK_Z1 + u * u * END_Z

    /** Le grand chêne, au milieu de l'île. */
    const val OAK_X = 0f; const val OAK_Z = -0.75f

    /** Boîtes à cadrer (monde), comme celles des autres îles. */
    val FIT_PORTRAIT = floatArrayOf(X - 4.05f, X + 4.05f, Z - 7.0f, Z + 9.1f)
    val FIT_LANDSCAPE = floatArrayOf(X - 3.9f - 2f * EastWorld.SLIDE, X + 3.9f, Z - 6.0f, Z + 6.95f)

    // ---- contour : une longue pointe au sud, un cap rocheux à l'est, et la crique du ponton entre les deux ----
    private const val NA = 1024
    const val COVE = 1.10f; const val CAPE = 0.70f
    private fun near(a: Float, at: Float, w: Float) = exp(-((a - at) / w).pow(2))
    private val outR = FloatArray(NA + 1).also { o ->
        for (i in 0..NA) {
            val a = i.toFloat() / NA * TAU; val c = abs(cos(a)); val s = abs(sin(a))
            val se = ((c / 4.25f).pow(3f) + (s / 6.1f).pow(3f)).pow(-1f / 3f)
            o[i] = se + (SN.fbm(cos(a) * 2.4f + 41f, sin(a) * 2.4f + 9f, 3, 83) - 0.5f) * 0.45f - 1.75f * near(a, COVE, 0.30f) + 0.42f * near(a, CAPE, 0.14f) + 0.40f * near(a, 1.80f, 0.30f) - 0.35f * near(a, 2.50f, 0.22f) + 0.30f * near(a, 5.20f, 0.30f) - 0.22f * near(a, 4.62f, 0.16f)
        }
        o[NA] = o[0]
    }
    fun outline(a: Float): Float {
        var t = a / TAU; t -= kotlin.math.floor(t)
        val f = t * NA; val i = f.toInt().coerceIn(0, NA - 1); val k = f - i
        return outR[i] + (outR[i + 1] - outR[i]) * k
    }
    fun sandWidth(a: Float): Float { val t = if (a < 0f) a + TAU else a; return 0.30f + 0.30f * sstep(0f, 0.9f, sin(t)) + 0.35f * near(t, COVE, 0.30f) }

    /** Le ponton de la crique : point à [d] du rivage, décalé de [side] vers la droite quand on regarde le large. */
    private const val PIER = 1.17f
    fun pierX(d: Float, side: Float = 0f) = cos(COVE) * (outline(COVE) + 0.10f) + cos(PIER) * d - sin(PIER) * side
    fun pierZ(d: Float, side: Float = 0f) = sin(COVE) * (outline(COVE) + 0.10f) + sin(PIER) * d + cos(PIER) * side
    const val PIER_YAW = 90f - PIER * 57.29578f; const val PIER_LAMP = 1.42f

    const val HILL_X = 0.05f; const val HILL_Z = -5.0f; const val HILL_R = 1.25f; const val HILL_H = 0.34f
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
    /** Vrai si le point (monde) est en pleine mer près de cette île, loin des rails : le dauphin peut y sauter. */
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

    // ---- décor qui réagit au doigt (repère de l'île ; [TAPS] : monde) ----
    const val K_OAK = 0; const val K_PUMPKIN = 1; const val K_SUNFLOWER = 2; const val K_DUCKS = 3
    /** Citrouilles et bouquets de tournesols : x, z, taille. */
    val PUMPKINS = arrayOf(floatArrayOf(1.80f, 2.95f, 1.1f), floatArrayOf(2.45f, 2.80f, 0.78f), floatArrayOf(1.75f, 3.60f, 0.72f))
    val SUNFLOWERS = arrayOf(floatArrayOf(-0.6f, 4.45f, 1.0f), floatArrayOf(0.2f, 4.75f, 0.9f), floatArrayOf(-0.75f, 5.35f, 0.8f))
    /** La cane et ses petits nagent en rond dans la crique. */
    const val DU_X = 2.75f; const val DU_Z = 6.15f; const val DU_RX = 0.85f; const val DU_RZ = 0.42f
    val TAPS: Array<IslandFun.Tap> = ArrayList<IslandFun.Tap>().apply {
        fun p(x: Float, y: Float, z: Float) = floatArrayOf(X + x, y, Z + z)
        add(IslandFun.Tap(K_OAK, 0, p(OAK_X, GRASS + 0.4f, OAK_Z), p(OAK_X, GRASS + 1.55f, OAK_Z), 0.75f, 2400L))
        for ((i, q) in PUMPKINS.withIndex()) add(IslandFun.Tap(K_PUMPKIN, i, p(q[0], GRASS, q[1]), p(q[0], GRASS + 0.45f * q[2], q[1]), 0.36f * q[2], 1300L))
        for ((i, q) in SUNFLOWERS.withIndex()) add(IslandFun.Tap(K_SUNFLOWER, i, p(q[0], GRASS, q[1]), p(q[0], GRASS + 0.95f * q[2], q[1]), 0.40f * q[2], 1600L))
        add(IslandFun.Tap(K_DUCKS, 0, p(DU_X - 0.8f, 0f, DU_Z), p(DU_X + 0.8f, 0f, DU_Z), 0.55f, 2200L))
    }.toTypedArray()

    /** Où le dinosaure passe la tête, et sa hauteur au-dessus de la voie. */
    const val DINO_Y = 0.50f
    /** Le boa : pied de la pierre, et base de la tête (repère de l'emplacement). */
    const val BOA_HX = 0.06f; const val BOA_HY = 0.60f; const val BOA_HZ = 0.43f
    /** Le cerbère couché devant sa niche, et le Goulu près de l'étal (repère de l'emplacement). */
    const val DOG_X = -0.30f; const val DOG_Z = 0.72f
    const val GOB_X = 0.82f; const val GOB_Z = 0.72f
}

/** Géométrie de l'île aux aventures pour un ensemble de jeux présents ; construite hors du fil GL. */
internal class AmberModel private constructor(override val mask: Int) : IsleModel {
    lateinit var ground: IMesh; lateinit var decor: IMesh; lateinit var link: IMesh; lateinit var oak: IMesh
    /** L'étal et l'enseigne de la boulangerie. */
    var treats: IMesh? = null; private set
    val still = arrayOfNulls<IMesh>(AmberWorld.Slot.entries.size)
    lateinit var pumpkins: Array<IMesh>; lateinit var sunflowers: Array<IMesh>
    override lateinit var heights: ByteBuffer
    // pièces animées
    lateinit var cart: IMesh; lateinit var duck: IMesh; lateinit var duckling: IMesh; lateinit var leaf: IMesh
    lateinit var dino: IMesh; lateinit var dinoJaw: IMesh
    lateinit var boaHead: IMesh; lateinit var tongue: IMesh
    lateinit var dog: IMesh; lateinit var dogHead: IMesh; lateinit var dogAwake: IMesh
    lateinit var gobbler: IMesh; lateinit var cookie: IMesh
    lateinit var spout: IMesh; lateinit var marble: IMesh; lateinit var scoop: IMesh

    private val kit = IslandModel(land = { x, z -> AmberWorld.height(x, z) })
    private val occ get() = kit.occ
    fun has(s: AmberWorld.Slot) = mask and s.bit != 0

    companion object {
        @Volatile private var cached: AmberModel? = null
        private val lock = Any()
        fun forget() { cached = null }
        fun ready(mask: Int): AmberModel? = cached?.takeIf { it.mask == mask }
        fun obtain(mask: Int): AmberModel {
            ready(mask)?.let { return it }
            synchronized(lock) {
                ready(mask)?.let { return it }
                return AmberModel(mask).also { it.build(); cached = it }
            }
        }
        private const val MEADOW = 0xCDC05C; private const val EARTH = 0xC79A6C
        private const val WOOD = 0x9A683E; private const val WOOD_DARK = 0x6E4A30
        private val FALL = intArrayOf(0xE58A35, 0xD8623A, 0xF0B23E, 0xC94F33)
        private val SCALE = floatArrayOf(0.80f, 0.325f, 0.115f); private val CREAM = floatArrayOf(0.97f, 0.89f, 0.71f)
    }

    private fun build() {
        val t0 = System.nanoTime()
        val g = IB(); val d = IB(); val lk = IB(); val o = IB(); val tr = IB(); val s = Array(still.size) { IB() }
        val pu = Array(AmberWorld.PUMPKINS.size) { IB() }; val su = Array(AmberWorld.SUNFLOWERS.size) { IB() }
        val hm = kit.job { heights = heightTex() }
        val mv = kit.job { movers() }
        ground(g); viaduct(lk); oakTree(o); crags(d); nature(d)
        for (k in AmberWorld.Slot.entries) if (!has(k)) wild(d, k)
        for ((i, q) in AmberWorld.PUMPKINS.withIndex()) pumpkin(pu[i], q[0], q[1], q[2], i)
        for ((i, q) in AmberWorld.SUNFLOWERS.withIndex()) sunflowers(su[i], q[0], q[1], q[2], i)
        if (has(AmberWorld.Slot.RUN)) gallery(s[AmberWorld.Slot.RUN.ordinal])
        if (has(AmberWorld.Slot.VILLAGE)) village(s[AmberWorld.Slot.VILLAGE.ordinal])
        if (has(AmberWorld.Slot.WORDS)) bakery(s[AmberWorld.Slot.WORDS.ordinal], tr)
        if (has(AmberWorld.Slot.BOA)) sandGarden(s[AmberWorld.Slot.BOA.ordinal])
        if (has(AmberWorld.Slot.PEGS)) pearlBoard(s[AmberWorld.Slot.PEGS.ordinal])
        kit.bakeAll(listOf(g, d, lk, o, tr) + s + pu + su)
        hm.get(); mv.get(); kit.dismiss()
        ground = g.build(); decor = d.build(); link = lk.build(); oak = o.build(); treats = if (tr.empty) null else tr.build()
        pumpkins = Array(pu.size) { pu[it].build() }; sunflowers = Array(su.size) { su[it].build() }
        for (i in s.indices) still[i] = if (s[i].empty) null else s[i].build()
        val tris = ground.tris + decor.tris + link.tris + oak.tris + (treats?.tris ?: 0) + still.sumOf { it?.tris ?: 0 } + pumpkins.sumOf { it.tris } + sunflowers.sumOf { it.tris }
        android.util.Log.i(IslandModel.TAG, "amber built in ${(System.nanoTime() - t0) / 1_000_000} ms, $tris triangles, places $mask")
    }

    private fun heightTex(): ByteBuffer {
        val n = IslandModel.HMAP_N; val bb = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder())
        for (j in 0 until n) for (i in 0 until n) {
            val x = AmberWorld.SEAM + (i + 0.5f) / n * IslandModel.HMAP_SX - AmberWorld.X; val z = IslandModel.HMAP_Z0 + (j + 0.5f) / n * IslandModel.HMAP_SZ - AmberWorld.Z
            val q = (((AmberWorld.height(x, z).coerceIn(-1f, 1f) + 1f) / 2f) * 65535f).toInt().coerceIn(0, 65535)
            bb.put((q shr 8).toByte()); bb.put((q and 255).toByte()); bb.put(0); bb.put(-1)
        }
        bb.position(0); return bb
    }

    private fun rgb(c: Int) = floatArrayOf(((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f)
    private fun gy(x: Float, z: Float) = AmberWorld.height(x, z)

    // ------------------------------------------------------------------ sol : prairie dorée, chemins de terre claire, ballast sous les rails
    private val paths: List<FloatArray> by lazy {
        val o = ArrayList<FloatArray>()
        fun p(x0: Float, z: Float, x1: Float, z1: Float) { o.add(floatArrayOf(x0, z, x1, z1)) }
        if (has(AmberWorld.Slot.RUN)) p(-0.75f, -1.5f, -1.45f, -2.5f)
        if (has(AmberWorld.Slot.VILLAGE)) p(0.75f, -1.5f, 1.55f, -2.5f)
        if (has(AmberWorld.Slot.WORDS)) p(-0.85f, 0.05f, -1.5f, 1.15f)
        if (has(AmberWorld.Slot.BOA)) p(0.85f, 0.0f, 1.5f, 0.6f)
        if (has(AmberWorld.Slot.PEGS)) { p(0.20f, 1.55f, -0.45f, 2.9f); p(-0.45f, 2.9f, -1.0f, 4.3f) }
        val px = AmberWorld.pierX(0.1f); val pz = AmberWorld.pierZ(0.1f); p(0.05f, 0.2f, 0.32f, 1.9f); p(0.32f, 1.9f, 0.75f, 2.85f); p(0.75f, 2.85f, px, pz)
        o
    }
    private fun seg(x: Float, z: Float, x0: Float, z0: Float, x1: Float, z1: Float): Float {
        val dx = x1 - x0; val dz = z1 - z0; val t = (((x - x0) * dx + (z - z0) * dz) / (dx * dx + dz * dz)).coerceIn(0f, 1f)
        val ex = x0 + dx * t - x; val ez = z0 + dz * t - z; return sqrt(ex * ex + ez * ez)
    }
    private fun onPath(x: Float, z: Float): Float {
        var m = abs(sqrt((x - AmberWorld.OAK_X).pow(2) + (z - AmberWorld.OAK_Z).pow(2)) - 1.12f) + 0.03f
        for (q in paths) m = min(m, seg(x, z, q[0], q[1], q[2], q[3]))
        return sstep(0.37f, 0.15f, m + (SN.fbm(x * 1.3f, z * 1.3f, 2, 163) - 0.5f) * 0.18f)
    }
    /** Le lit de cailloux sous la voie, de la rive à la galerie. */
    private fun onRails(x: Float, z: Float): Float {
        if (!has(AmberWorld.Slot.RUN) || x > -1.6f || z > -0.6f || z < -3.4f) return 0f
        var m = 9f
        for (k in 0 until 8) m = min(m, seg(x, z, AmberWorld.railX(k / 8f), AmberWorld.railZ(k / 8f), AmberWorld.railX((k + 1) / 8f), AmberWorld.railZ((k + 1) / 8f)))
        return sstep(0.36f, 0.26f, m + (SN.fbm(x * 2.3f, z * 2.3f, 2, 71) - 0.5f) * 0.14f)
    }

    private fun ground(b: IB) {
        b.owner = 0; b.contact = false
        val cg = rgb(MEADOW); val cs = rgb(0xAE9238); val sand = rgb(0xF7DDB2); val wetC = rgb(0xDDB588); val under = rgb(0xC9A67A)
        val lane = rgb(0xF0D9AC); val straw = rgb(0xEFC25A); val rust = rgb(0xDB9A48); val grit = rgb(0xB9A58E)
        val kinds = ArrayList<Int>(); val vals = ArrayList<Float>(); val inner = 38
        for (i in 0 until inner) { kinds.add(0); vals.add((i.toFloat() / inner).pow(0.92f)) }
        for (e in floatArrayOf(-0.32f, -0.25f, -0.2f, -0.165f, -0.143f, -0.13f, -0.118f, -0.103f, -0.086f, -0.067f, -0.047f, -0.028f, -0.012f, -0.003f, 0f)) { kinds.add(1); vals.add(e) }
        for (f in floatArrayOf(0.03f, 0.08f, 0.15f, 0.24f, 0.35f, 0.47f, 0.6f, 0.73f, 0.86f, 1f)) { kinds.add(2); vals.add(f) }
        for (q in floatArrayOf(0.12f, 0.3f, 0.55f, 0.85f, 1.25f, 1.8f)) { kinds.add(3); vals.add(q) }
        val nc = 240; val rows = kinds.size; val cols = nc + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        for (i in 0 until rows) for (j in 0 until cols) {
            val a = (j % nc).toFloat() / nc * TAU; val r0 = AmberWorld.outline(a); val w = AmberWorld.sandWidth(a)
            val e = when (kinds[i]) { 0 -> -0.32f - (r0 - 0.32f) * (1f - vals[i]); 1 -> vals[i]; 2 -> vals[i] * w; else -> w + vals[i] }
            val rad = (r0 + e).coerceAtLeast(0.002f); val x = cos(a) * rad; val z = sin(a) * rad
            val up = if (e < -IslandWorld.EDGE) AmberWorld.hill(x, z) else 0f
            val q = i * cols + j; p[q * 3] = x; p[q * 3 + 1] = IslandWorld.edgeHeight(e, w) + up; p[q * 3 + 2] = z; ref[q * 3 + 1] = 1f
            val o = q * 7; at[o + 3] = 1f
            if (e < -0.002f) {
                val n1 = SN.fbm(x * 0.42f + 31f, z * 0.42f, 3, 95); val n2 = SN.vn(x * 1.3f, z * 1.3f, 97); val n3 = SN.fbm(x * 0.8f, z * 0.8f + 7f, 3, 99)
                val side = sstep(-IslandWorld.EDGE - 0.02f, -0.02f, e); val k = 0.93f + 0.12f * n1 + 0.05f * n2
                val pa = onPath(x, z) * (1f - side); val rl = onRails(x, z) * (1f - side); val dry = sstep(0.50f, 0.66f, n1) * (1f - side); val hr = sstep(0.5f, 0.66f, n3)
                for (c in 0..2) {
                    var v = mixf(cg[c], cs[c], side); v = mixf(v, mixf(straw[c], rust[c], hr), dry * 0.8f) * k
                    v = mixf(v, lane[c] * (0.92f + 0.1f * n2), pa); at[o + c] = mixf(v, grit[c] * (0.86f + 0.2f * SN.vn(x * 9f, z * 9f, 12)), rl)
                }
                at[o + 4] = mixf(1.1f - 0.3f * side, 0.3f, max(pa, rl))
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

    // ------------------------------------------------------------------ outils : gaine souple, planche, rails, lanterne
    /** Gaine le long d'une courbe : [at] donne x, y, z, rayon pour u de 0 à 1 ; [color] (u, angle depuis le dessus, -π à π). */
    private fun sweep(b: IB, n: Int, seg: Int, at: (Float) -> FloatArray, color: (Float, Float) -> Unit) {
        val rows = n + 1; val cols = seg + 1; val p = FloatArray(rows * cols * 3); val ref = FloatArray(p.size); val c = FloatArray(rows * cols * 7)
        for (i in 0..n) {
            val u = i / n.toFloat(); val o = at(u); val a = at((u - 0.004f).coerceAtLeast(0f)); val e = at((u + 0.004f).coerceAtMost(1f))
            var tx = e[0] - a[0]; var ty = e[1] - a[1]; var tz = e[2] - a[2]; val l = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-6f); tx /= l; ty /= l; tz /= l
            var sx = tz; var sz = -tx; val sl = sqrt(sx * sx + sz * sz).coerceAtLeast(1e-6f); sx /= sl; sz /= sl
            val nx = ty * sz; val ny = tz * sx - tx * sz; val nz = -ty * sx; val sg = if (ny < 0f) -1f else 1f
            for (j in 0..seg) {
                val v = -PI.toFloat() + j * TAU / seg; val cv = cos(v) * sg; val sv = sin(v); val dx = nx * cv + sx * sv; val dy = ny * cv; val dz = nz * cv + sz * sv; val q = i * cols + j
                p[q * 3] = o[0] + dx * o[3]; p[q * 3 + 1] = o[1] + dy * o[3]; p[q * 3 + 2] = o[2] + dz * o[3]; ref[q * 3] = dx; ref[q * 3 + 1] = dy; ref[q * 3 + 2] = dz
                color(u, v); val w = q * 7; c[w] = b.cr; c[w + 1] = b.cg; c[w + 2] = b.cb; c[w + 3] = 1f; c[w + 4] = b.fuzz; c[w + 5] = b.sway; c[w + 6] = b.paint
            }
        }
        b.grid(rows, cols, p, ref, c, true); b.ao = 1f
    }
    private fun box(b: IB, x: Float, y: Float, z: Float, hx: Float, hy: Float, hz: Float, r: Float, n: Int = 1) { b.push(); b.translate(x, y, z); b.rbox(hx, hy, hz, r, n); b.pop() }
    /** Un tronçon de voie : traverse, et les deux rails jusqu'au point suivant. */
    private fun track(b: IB, x: Float, y: Float, z: Float, x1: Float, y1: Float, z1: Float, tie: Boolean) {
        val dx = x1 - x; val dz = z1 - z; val l = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-5f); val sx = -dz / l; val sz = dx / l
        if (tie) { b.hex(WOOD_DARK, 0.92f + 0.2f * hash01((x * 37f).toInt() + 500, 7)); b.push(); b.translate(x, y, z); b.rotate(-atan2(sz, sx) * 57.29578f, 0f, 1f, 0f); b.rbox(0.215f, 0.018f, 0.038f, 0.012f, 1); b.pop() }
        b.hex(0x8C857E); for (g in -1..1 step 2) b.tube(x + sx * 0.125f * g, y + 0.034f, z + sz * 0.125f * g, x1 + sx * 0.125f * g, y1 + 0.034f, z1 + sz * 0.125f * g, 0.016f, 0.016f, 6, false)
    }
    /** Lanterne pendue : anse, chapeau, verre allumé la nuit. */
    private fun lantern(b: IB, x: Float, y: Float, z: Float, k: Float = 1f) {
        b.push(); b.translate(x, y, z); b.scale(k); b.hex(0x3E3936); b.tube(0f, 0.10f, 0f, 0f, 0.15f, 0f, 0.008f, 0.008f, 5); b.lathe(floatArrayOf(0.055f, 0.06f, 0.10f, 0.115f), floatArrayOf(0.062f, 0.066f, 0.03f, 0f), 12)
        b.hex(0xFFD98A); b.paint = IslandModel.GLASS; b.blob(0f, 0.005f, 0f, 0.045f, 0.058f, 0.045f, 0, 0f, 7, 11); b.paint = 0f; b.hex(0x3E3936); b.lathe(floatArrayOf(-0.075f, -0.07f, -0.045f, -0.04f), floatArrayOf(0f, 0.05f, 0.054f, 0f), 12); b.pop()
    }

    // ------------------------------------------------------------------ le viaduc : deux rails sur un tablier de bois, des chevalets jusqu'à l'eau
    private fun viaduct(b: IB) {
        val w = AmberWorld; b.contact = false; val n = 32; val id = occ.newId(); b.owner = id; b.mat(fuzz = 0.18f)
        fun px(i: Int) = mixf(w.LK_X0, w.LK_X1, i / n.toFloat())
        for (i in 0 until n) { val x = px(i); val x1 = px(i + 1); track(b, x, w.linkY(x) + 0.02f, w.linkZ(x), x1, w.linkY(x1) + 0.02f, w.linkZ(x1), true)
            b.hex(if (i % 2 == 0) 0xB07D4E else 0xA57346); for (g in -1..1 step 2) b.tube(x, w.linkY(x) - 0.045f, w.linkZ(x) + 0.145f * g, x1, w.linkY(x1) - 0.045f, w.linkZ(x1) + 0.145f * g, 0.045f, 0.045f, 7, false) }
        for (k in 0..6) {
            val x = mixf(w.LK_X0 + 0.75f, w.LK_X1 - 0.75f, k / 6f); val y = w.linkY(x) - 0.08f; val z = w.linkZ(x)
            b.hex(WOOD); for (g in -1..1 step 2) { b.tube(x, y, z + 0.16f * g, x, -0.5f, z + 0.36f * g, 0.06f, 0.07f, 9, false); b.hex(0x8A5C38) }
            b.hex(0xB07D4E); b.tube(x, y - 0.02f, z - 0.27f, x, y - 0.02f, z + 0.27f, 0.05f, 0.05f, 8); if (y > 0.55f) { b.tube(x, y * 0.42f, z - 0.29f, x, y * 0.42f, z + 0.29f, 0.036f, 0.036f, 7); b.tube(x + 0.02f, y - 0.05f, z - 0.17f, x + 0.02f, y * 0.42f, z + 0.28f, 0.026f, 0.026f, 6) }
            occ.capsule(x, y, z - 0.2f, x, y, z + 0.2f, 0.1f, id, 0.5f)
            if (k % 2 == 0) { b.hex(WOOD_DARK); b.tube(x, y, z - 0.30f, x, y + 0.50f, z - 0.30f, 0.026f, 0.022f, 7); b.tube(x, y + 0.49f, z - 0.31f, x + 0.11f, y + 0.49f, z - 0.31f, 0.018f, 0.016f, 6); lantern(b, x + 0.10f, y + 0.36f, z - 0.31f, 0.95f) }
        }
        // sans la galerie, la voie finit sur un butoir, à la rive
        if (!has(AmberWorld.Slot.RUN)) { b.hex(0xC4553A); box(b, w.LK_X1 + 0.06f, w.linkY(w.LK_X1) + 0.16f, w.LK_Z1, 0.05f, 0.07f, 0.24f, 0.03f); b.hex(WOOD); for (g in -1..1 step 2) box(b, w.LK_X1 + 0.08f, w.linkY(w.LK_X1) + 0.06f, w.LK_Z1 + 0.15f * g, 0.035f, 0.16f, 0.035f, 0.015f) }
        b.mat()
    }

    // ------------------------------------------------------------------ le grand chêne et son banc rond
    private fun oakTree(b: IB) {
        val x = AmberWorld.OAK_X; val z = AmberWorld.OAK_Z; val id = occ.newId(); b.owner = id; b.contact = true; b.push(); b.translate(x, GRASS, z); b.mat(fuzz = 0.35f)
        b.hex(0x8E5E3C); b.lathe(floatArrayOf(-0.03f, 0.05f, 0.18f, 0.45f, 0.8f, 1.1f), floatArrayOf(0.34f, 0.25f, 0.185f, 0.15f, 0.15f, 0.12f), 18)
        for (k in 0 until 6) { val a = k / 6f * TAU + 0.4f; b.tube(cos(a) * 0.14f, 0.12f, sin(a) * 0.14f, cos(a) * 0.42f, -0.02f, sin(a) * 0.40f, 0.075f, 0.03f, 8) }
        for (k in 0 until 4) { val a = k / 4f * TAU + 0.7f; b.tube(0f, 0.72f, 0f, cos(a) * 0.42f, 1.18f, sin(a) * 0.38f, 0.075f, 0.045f, 8, false) }
        b.pop()
        // la ramure : des boules de feuillage, plus claires en haut
        val q = arrayOf(floatArrayOf(-0.40f, 1.32f, 0.18f, 0.46f), floatArrayOf(0.42f, 1.34f, 0.16f, 0.45f), floatArrayOf(0.02f, 1.28f, 0.42f, 0.42f), floatArrayOf(-0.24f, 1.46f, -0.34f, 0.46f), floatArrayOf(0.30f, 1.48f, -0.32f, 0.45f), floatArrayOf(0f, 1.76f, 0f, 0.50f))
        for ((k, c) in q.withIndex()) {
            val f = rgb(intArrayOf(0xD8713A, 0xE58A35, 0xE0803A, 0xC95A36, 0xD8713A, 0xF0A63C)[k]); b.mat(fuzz = 1.5f); b.contact = false
            b.blob(x + c[0], GRASS + c[1], z + c[2], c[3], c[3] * 0.84f, c[3], 300 + k, 0.07f, 13, 20, flatBottom = -0.8f) { _, ny, _, n -> val s = 0.84f + 0.2f * sstep(-0.7f, 0.9f, ny) + 0.16f * (n - 0.5f); b.cr = f[0] * s; b.cg = f[1] * s; b.cb = f[2] * s; b.ao = 1f; b.sway = 0.12f }
            occ.sphere(x + c[0], GRASS + c[1], z + c[2], c[3] * 0.86f, id)
        }
        // le banc
        b.mat(fuzz = 0.2f); b.owner = occ.newId(); b.push(); b.translate(x, GRASS, z)
        for (k in 0 until 12) { val a = k / 12f * TAU; b.hex(if (k % 2 == 0) 0xC08A56 else 0xB37D4B); b.push(); b.rotate(-a * 57.29578f, 0f, 1f, 0f); box(b, 0.60f, 0.20f, 0f, 0.095f, 0.022f, 0.145f, 0.015f, 1); b.pop(); if (k % 2 == 0) { b.hex(WOOD_DARK); b.tube(cos(a) * 0.60f, 0f, sin(a) * 0.60f, cos(a) * 0.60f, 0.19f, sin(a) * 0.60f, 0.024f, 0.024f, 6) } }
        b.pop(); b.mat()
    }

    // ------------------------------------------------------------------ la côte : des rochers de grès, en rang serré au nord
    private fun crags(b: IB) {
        val tone = intArrayOf(0xC08F63, 0xCB9D70, 0xB58258, 0xD3AA7E)
        for (row in 0..1) {
            var a = 0.12f * row
            while (a < TAU) {
                val r = AmberWorld.outline(a) + 0.02f + 0.36f * row; val h1 = hash01((a * 100f).toInt(), 60 + row); val step = (0.50f + 0.20f * h1) / r; a += step
                val s = sin(a); val north = sstep(0.15f, -0.8f, s)
                if (s > 0.25f || abs(a - PI.toFloat() - 0.29f) < 0.17f) continue                                       // (l'arrivée des rails)
                val n = SN.fbm(cos(a) * 3.1f + 7f, sin(a) * 3.1f, 3, 171); if (n < 0.47f - 0.16f * north + 0.05f * row) continue
                val x = cos(a) * r; val z = sin(a) * r; val rr = 0.27f + 0.12f * h1; val top = if (row == 0) GRASS - 0.02f + 0.14f * h1 + 0.30f * north * n else 0.10f + 0.16f * h1 + 0.14f * north
                boulder(b, x, z, rr, top, tone[(h1 * 3.99f).toInt()], 320 + (a * 100f).toInt())
            }
        }
        // le cap : un dos de rochers qui s'avance dans la mer ; deux autres au bout de la pointe
        for ((k, q) in arrayOf(floatArrayOf(0.70f, -0.12f, 0.42f, 0.86f), floatArrayOf(0.62f, 0.12f, 0.34f, 0.62f), floatArrayOf(0.79f, 0.10f, 0.32f, 0.56f), floatArrayOf(0.71f, 0.46f, 0.36f, 0.50f), floatArrayOf(0.66f, 0.86f, 0.26f, 0.26f), floatArrayOf(0.74f, 1.12f, 0.20f, 0.12f), floatArrayOf(1.93f, 0.42f, 0.30f, 0.34f), floatArrayOf(2.01f, 0.62f, 0.20f, 0.16f)).withIndex()) { val r = AmberWorld.outline(q[0]) + q[1]; boulder(b, cos(q[0]) * r, sin(q[0]) * r, q[2], q[3], tone[k % 4], 350 + k) }
    }
    /** Rocher couché, en strates : posé dans la mer ou le sable, son sommet à [top]. */
    private fun boulder(b: IB, x: Float, z: Float, r: Float, top: Float, c: Int, seed: Int) {
        val id = occ.newId(); b.owner = id; b.contact = false; val f = rgb(c); b.mat(fuzz = 0.25f); val y0 = -0.35f; val ry = (top - y0) / 2f
        b.blob(x, y0 + ry, z, r, ry, r * 0.92f, seed, 0.17f, 7, 11) { _, ny, _, n -> val band = sstep(0.25f, 0.75f, 0.5f + 0.5f * sin((y0 + ry + ny * ry) * 38f + n * 9f)); val k = 0.78f + 0.17f * band + 0.10f * sstep(0.3f, 1f, ny); b.cr = f[0] * k; b.cg = f[1] * k; b.cb = f[2] * k; b.ao = 1f }
        b.mat(); occ.sphere(x, top - r * 0.8f, z, r * 0.75f, id, 0.7f)
    }

    // ------------------------------------------------------------------ plantes : herbes sèches, épis, arbres d'automne, citrouilles, tournesols
    private fun tuft(b: IB, x: Float, z: Float, c: Int, s: Float) {
        val y = gy(x, z); b.owner = 0; b.contact = false
        for (k in 0 until 5) { val a = k * 1.26f + x * 3f; val h = (0.17f + 0.09f * hash01(k, 203)) * s; val dx = cos(a) * 0.05f * s; val dz = sin(a) * 0.05f * s; b.hex(c, 0.88f + 0.16f * hash01(k, 205)); b.mat(fuzz = 0.6f, sway = 0.15f); b.tube(x + dx * 0.4f, y - 0.01f, z + dz * 0.4f, x + dx, y + h * 0.6f, z + dz, 0.013f * s, 0.012f * s, 3, false)
            b.mat(fuzz = 0.9f, sway = 0.45f); b.hex(0xF2CF72, 0.94f + 0.12f * hash01(k, 206)); b.tube(x + dx, y + h * 0.58f, z + dz, x + dx * 1.9f, y + h * 1.05f, z + dz * 1.9f, 0.024f * s, 0.004f * s, 5, false) }
        b.mat()
    }
    /** Sapin : trois jupes de branches. */
    private fun fir(b: IB, x: Float, z: Float, h: Float, c: Int, y: Float = Float.NaN) {
        val id = occ.newId(); b.owner = id; b.contact = true; val g = if (y.isNaN()) gy(x, z) else y; b.push(); b.translate(x, g, z); b.scale(h); b.hex(0x8A5C38); b.tube(0f, -0.03f, 0f, 0f, 0.3f, 0f, 0.06f, 0.05f, 8, false); b.mat(fuzz = 1.0f, sway = 0.12f)
        for (k in 0..3) { val r = 0.36f - 0.075f * k; b.hex(c, 0.9f + 0.06f * k); b.push(); b.translate(0f, 0.2f + 0.19f * k, 0f); b.lathe(floatArrayOf(-0.01f, -0.02f, 0.03f, 0.27f), floatArrayOf(0f, r * 0.93f, r, 0.02f), 16); b.pop() }
        b.mat(); b.pop(); occ.capsule(x, g + 0.3f * h, z, x, g + 0.75f * h, z, 0.2f * h, id)
    }
    private fun pumpkin(b: IB, x: Float, z: Float, k: Float, seed: Int) {
        val id = occ.newId(); b.owner = id; b.contact = true; val g = gy(x, z); b.push(); b.translate(x, g, z); b.rotate(40f * seed, 0f, 1f, 0f); b.scale(k); gourd(b, 0f, 0f, 0.29f, seed)
        b.rotate(70f, 0f, 1f, 0f); gourd(b, 0.42f, 0.12f, 0.15f, seed + 1)
        // feuilles et vrille
        b.mat(fuzz = 0.7f); for (q in 0 until 4) { val a = 1.1f + q * 1.35f; b.hex(if (q % 2 == 0) 0x7F9A3C else 0x95A846); b.push(); b.translate(cos(a) * 0.36f, 0.05f, sin(a) * 0.36f); b.rotate(-a * 57.3f, 0f, 1f, 0f); b.rotate(-14f, 0f, 0f, 1f); b.blob(0f, 0f, 0f, 0.13f, 0.022f, 0.10f, q, 0.12f, 4, 9); b.pop() }
        b.mat(); b.pop(); occ.sphere(x, g + 0.2f * k, z, 0.25f * k, id)
    }
    /** Une citrouille à côtes, rayon [r]. */
    private fun gourd(b: IB, x: Float, z: Float, r: Float, seed: Int) {
        val rows = 11; val cols = 33; val p = FloatArray(rows * cols * 3); val ref = FloatArray(p.size); val at = FloatArray(rows * cols * 7); val c0 = rgb(if (seed % 3 == 2) 0xF3B04A else 0xEE8330); val c1 = rgb(if (seed % 3 == 2) 0xD98E34 else 0xCB5F22)
        for (i in 0 until rows) for (j in 0 until cols) {
            val ph = i / (rows - 1f) * PI.toFloat(); val th = j / (cols - 1f) * TAU; val rib = abs(cos(th * 4f)).pow(0.55f); val d = 0.90f + 0.10f * rib; val sp = sin(ph); val q = i * cols + j
            p[q * 3] = x + cos(th) * sp * r * d; p[q * 3 + 1] = r * 0.72f - cos(ph) * r * 0.76f * (0.96f + 0.04f * rib) - (if (i > rows / 2) r * 0.13f * exp(-(sp / 0.32f).pow(2)) else 0f); p[q * 3 + 2] = z + sin(th) * sp * r * d
            ref[q * 3] = cos(th) * sp; ref[q * 3 + 1] = -cos(ph); ref[q * 3 + 2] = sin(th) * sp; for (c in 0..2) at[q * 7 + c] = mixf(c1[c], c0[c], rib); at[q * 7 + 3] = 1f; at[q * 7 + 4] = 0.25f
        }
        b.grid(rows, cols, p, ref, at, true); b.mat(fuzz = 0.3f); b.hex(0x7C8A3A); b.tube(x, r * 1.28f, z, x + r * 0.12f, r * 1.62f, z + r * 0.05f, r * 0.13f, r * 0.09f, 8); b.mat()
    }
    private fun sunflowers(b: IB, x: Float, z: Float, k: Float, seed: Int) {
        val id = occ.newId(); b.owner = id; b.contact = true
        for (q in 0..3) {
            val dx = floatArrayOf(-0.03f, -0.27f, 0.26f, 0.05f)[q] * k; val dz = floatArrayOf(-0.10f, 0.08f, 0.05f, 0.26f)[q] * k; val h = floatArrayOf(0.98f, 0.78f, 0.84f, 0.58f)[q] * k; val g = gy(x + dx, z + dz); val s = floatArrayOf(1f, 0.86f, 0.92f, 0.74f)[q] * k
            b.hex(0x86984A); b.mat(fuzz = 0.5f, sway = 0.1f); b.tube(x + dx, g - 0.02f, z + dz, x + dx * 1.2f, g + h, z + dz - 0.02f, 0.026f * k, 0.02f * k, 7, false)
            for (e in 0..1) { b.push(); b.translate(x + dx * 1.1f, g + h * (0.32f + 0.22f * e), z + dz); b.rotate(150f * e + 60f * q, 0f, 1f, 0f); b.rotate(18f, 0f, 0f, 1f); b.hex(0x93A64C); b.blob(0.11f * k, 0f, 0f, 0.12f * k, 0.014f, 0.06f * k, 0, 0f, 4, 7); b.pop() }
            b.push(); b.translate(x + dx * 1.2f, g + h, z + dz); b.rotate(52f + 6f * q, 1f, 0f, 0f); b.scale(s); b.mat(fuzz = 0.5f, sway = 0.3f)
            for (row in 0..1) for (e in 0 until 9) { b.push(); b.rotate((e + 0.5f * row) * 40f, 0f, 1f, 0f); b.translate(0f, 0.012f * row, 0.165f - 0.018f * row); b.rotate(-12f - 10f * row, 1f, 0f, 0f); b.hex(if (row == 0) 0xF2A92E else 0xFBC63E); b.blob(0f, 0f, 0f, 0.052f, 0.011f, 0.085f, 0, 0f, 3, 6); b.pop() }
            b.hex(0x6B4326); b.blob(0f, 0.014f, 0f, 0.118f, 0.042f, 0.118f, 0, 0f, 4, 13); b.hex(0x8C5A30); b.blob(0f, 0.036f, 0f, 0.066f, 0.028f, 0.066f, 0, 0f, 4, 10); b.pop()
        }
        b.mat(); occ.sphere(x, gy(x, z) + 0.75f * k, z, 0.26f * k, id, 0.7f)
    }
    private fun hay(b: IB, x: Float, z: Float, yaw: Float, k: Float) {
        val id = occ.newId(); b.owner = id; b.contact = true; val g = gy(x, z); b.push(); b.translate(x, g + 0.19f * k, z); b.rotate(yaw, 0f, 1f, 0f); b.rotate(90f, 0f, 0f, 1f); b.scale(k); b.mat(fuzz = 1.1f)
        b.lathe(floatArrayOf(-0.24f, -0.235f, -0.2f, -0.08f, -0.07f, 0.07f, 0.08f, 0.2f, 0.235f, 0.24f), floatArrayOf(0f, 0.17f, 0.2f, 0.205f, 0.19f, 0.19f, 0.205f, 0.2f, 0.17f, 0f), 26) { _, v, _ -> b.hex(if (v in 0.42f..0.58f) 0xC98B3C else 0xEBC25E); b.ao = 1f }
        b.mat(); b.pop(); occ.sphere(x, g + 0.18f * k, z, 0.2f * k, id)
    }
    private fun nature(b: IB) {
        for ((k, q) in arrayOf(floatArrayOf(-0.35f, -5.25f, 0.44f), floatArrayOf(0.55f, -5.3f, 0.36f), floatArrayOf(3.72f, -1.75f, 0.36f), floatArrayOf(-3.65f, 2.5f, 0.36f), floatArrayOf(3.35f, 2.62f, 0.38f), floatArrayOf(0.85f, 1.55f, 0.22f), floatArrayOf(-3.7f, -0.25f, 0.24f)).withIndex())
            kit.roundTree(b, q[0], q[1], q[2], intArrayOf(FALL[0], FALL[2], FALL[3], FALL[2], FALL[1], FALL[2], FALL[0])[k], 330 + k)
        fir(b, 0.08f, -4.75f, 0.95f, 0x7E9A4C); fir(b, -0.72f, -4.55f, 0.7f, 0x8CA552); fir(b, 3.75f, -0.95f, 0.75f, 0x7E9A4C)
        kit.bush(b, -0.85f, 1.9f, 0.17f, 0xD9A03E, 340); kit.bush(b, -1.25f, 5.35f, 0.2f, 0xB4B850, 341); kit.bush(b, -0.15f, 3.35f, 0.19f, 0xD9803C, 342); kit.bush(b, 1.75f, 2.72f, 0.18f, 0xB4B850, 343)
        hay(b, -2.85f, 3.15f, 25f, 1.05f)
        // champignons et cailloux au pied des arbres
        for (q in arrayOf(floatArrayOf(-0.62f, 0.55f, 0.09f), floatArrayOf(1.05f, 2.3f, 0.10f), floatArrayOf(-0.62f, 2.95f, 0.1f), floatArrayOf(3.3f, -2.05f, 0.12f), floatArrayOf(-3.35f, 2.3f, 0.1f))) kit.rock(b, q[0], q[1], q[2], 0xCDA982, 350 + (q[0] * 10f).toInt())
        for (k in 0 until 60) {
            val x = (hash01(k, 21) - 0.5f) * 7.9f; val z = (hash01(k, 24) - 0.5f) * 11.6f; val a = atan2(z, x)
            if (sqrt(x * x + z * z) > AmberWorld.outline(a) - 0.3f || onPath(x, z) > 0.02f || onRails(x, z) > 0.02f || (x * x + (z - AmberWorld.OAK_Z).pow(2)) < 1.0f) continue
            if (AmberWorld.Slot.entries.any { has(it) && (x - it.x).pow(2) + (z - it.z).pow(2) < (it.r - 0.05f).pow(2) }) continue
            if ((AmberWorld.PUMPKINS + AmberWorld.SUNFLOWERS).any { (x - it[0]).pow(2) + (z - it[1]).pow(2) < 0.3f }) continue
            tuft(b, x, z, if (k % 3 == 0) 0xB9A948 else 0xD8B24C, 1f + 0.4f * hash01(k, 27))
        }
        // un poteau et deux planches au bord de la crique
        val w = AmberWorld; val id = occ.newId(); b.owner = id; b.contact = false; b.mat(fuzz = 0.2f); b.push(); b.translate(w.pierX(0f), 0f, w.pierZ(0f)); b.rotate(w.PIER_YAW, 0f, 1f, 0f)
        for (i in 0..8) { b.hex(if (i % 2 == 0) 0xC08A56 else 0xAF7A4A, 0.95f + 0.1f * hash01(i, 345)); box(b, 0.01f * (i % 3 - 1), 0.32f, 0.08f + 0.2f * i, 0.30f, 0.028f, 0.085f, 0.014f) }
        for (g in -1..1 step 2) for (i in 0..1) { b.hex(0x8A5C38); b.tube(0.27f * g, -0.5f, 0.55f + 1.0f * i, 0.27f * g, 0.50f, 0.55f + 1.0f * i, 0.045f, 0.042f, 8) }
        b.hex(WOOD_DARK); b.tube(-0.27f, 0.48f, w.PIER_LAMP, -0.27f, 0.86f, w.PIER_LAMP, 0.026f, 0.022f, 7); b.tube(-0.27f, 0.85f, w.PIER_LAMP, -0.16f, 0.85f, w.PIER_LAMP, 0.018f, 0.016f, 6); lantern(b, -0.17f, 0.72f, w.PIER_LAMP, 0.95f)
        b.pop(); b.mat(); occ.capsule(w.pierX(0.1f), 0.25f, w.pierZ(0.1f), w.pierX(1.5f), 0.25f, w.pierZ(1.5f), 0.2f, id, 0.5f)
    }
    /** À la place d'un jeu absent : un coin sauvage, comme s'il avait toujours été là. */
    private fun wild(b: IB, s: AmberWorld.Slot) {
        when (s) {
            AmberWorld.Slot.RUN -> { for ((k, q) in arrayOf(floatArrayOf(0f, -0.3f, 0.75f), floatArrayOf(-0.75f, 0f, 0.45f), floatArrayOf(0.7f, 0.05f, 0.42f)).withIndex()) kit.rock(b, s.x + q[0], s.z + q[1], q[2], intArrayOf(0xC08F63, 0xCB9D70, 0xB58258)[k], 360 + k, 1f); fir(b, s.x - 0.35f, s.z + 0.65f, 0.7f, 0x8CA552) }
            AmberWorld.Slot.VILLAGE -> { fir(b, s.x - 0.5f, s.z - 0.5f, 1.15f, 0x7E9A4C); fir(b, s.x + 0.45f, s.z - 0.3f, 0.95f, 0x8CA552); fir(b, s.x, s.z + 0.35f, 0.8f, 0x7E9A4C); kit.roundTree(b, s.x + 0.85f, s.z + 0.5f, 0.3f, FALL[1], 363) }
            AmberWorld.Slot.WORDS -> { hay(b, s.x - 0.3f, s.z, 20f, 1.7f); hay(b, s.x + 0.45f, s.z + 0.35f, -40f, 1.4f); kit.roundTree(b, s.x - 0.1f, s.z - 0.7f, 0.42f, FALL[2], 364) }
            AmberWorld.Slot.BOA -> { kit.roundTree(b, s.x, s.z - 0.1f, 0.55f, FALL[3], 365); kit.rock(b, s.x + 0.65f, s.z + 0.35f, 0.26f, 0xCDA982, 366); kit.bush(b, s.x - 0.6f, s.z + 0.45f, 0.2f, 0xD9A03E, 367) }
            AmberWorld.Slot.PEGS -> Unit
        }
        if (s == AmberWorld.Slot.PEGS) { hay(b, s.x - 0.2f, s.z, 15f, 1.5f); kit.rock(b, s.x + 0.5f, s.z + 0.3f, 0.24f, 0xCDA982, 368) }
        for (i in 0 until 14) { val a = i * 2.4f + s.ordinal; val d = s.r * sqrt((i + 1) / 14f); tuft(b, s.x + cos(a) * d, s.z + sin(a) * d * 0.95f, 0xD8B24C, 1.2f) }
    }

    // ------------------------------------------------------------------ Dino aux trousses : une colline de grès percée d'une galerie étayée, la voie qui en sort
    private fun gallery(b: IB) {
        val s = AmberWorld.Slot.RUN; val id = occ.newId(); b.owner = id; b.contact = true; b.push(); b.translate(s.x, GRASS, s.z)
        fun mass(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, c: Int, seed: Int) { val f = rgb(c); b.mat(fuzz = 0.25f)
            b.blob(x, y, z, rx, ry, rz, seed, 0.13f, 16, 24, flatBottom = -0.75f) { _, ny, _, n -> val h = y + ny * ry; val band = 0.5f + 0.5f * sin(h * 21f + n * 7f); val moss = sstep(0.62f, 0.86f, ny + 0.25f * (n - 0.5f)); val k = 0.84f + 0.12f * band + 0.08f * ny
                b.cr = mixf(f[0] * k, 0.72f, moss); b.cg = mixf(f[1] * k, 0.74f, moss); b.cb = mixf(f[2] * k, 0.34f, moss); b.fuzz = 0.25f + 0.8f * moss; b.ao = 1f }; b.mat(); occ.sphere(s.x + x, GRASS + y, s.z + z, min(rx, rz) * 0.8f, id, 0.6f) }
        mass(0f, 0.55f, -0.42f, 1.02f, 1.20f, 0.72f, 0xC08F63, 371); mass(-0.86f, 0.36f, -0.10f, 0.50f, 0.74f, 0.50f, 0xCB9D70, 372); mass(0.88f, 0.40f, -0.14f, 0.50f, 0.84f, 0.50f, 0xB98659, 373); mass(0f, 0.92f, 0.06f, 0.62f, 0.42f, 0.36f, 0xC6976A, 374)
        b.contact = false; b.mat(fuzz = 0.14f)
        // le noir de la galerie, puis deux cadres d'étais
        b.hex(0x140D0B); box(b, 0f, 0.46f, 0.32f, 0.43f, 0.47f, 0.12f, 0.03f)
        for (f in 0..1) { val z = 0.42f + 0.20f * f; val w = 0.47f + 0.045f * f
            for (g in -1..1 step 2) { b.hex(if (f == 0) 0x7E5433 else 0x97683F); b.push(); b.translate(g * w, 0.49f, z); b.rotate(g * 4f, 0f, 0f, 1f); b.rbox(0.065f, 0.52f, 0.07f, 0.025f, 2); b.pop() }
            b.hex(if (f == 0) 0x8A5C38 else 0xAE7A49); b.push(); b.translate(0f, 1.01f + 0.02f * f, z + 0.01f); b.rotate(if (f == 0) 1.5f else -2f, 0f, 0f, 1f); b.rbox(w + 0.17f, 0.07f, 0.08f, 0.03f, 2); b.pop() }
        for (g in -1..1 step 2) { b.hex(0x8A5C38); b.tube(g * 0.47f, 0.74f, 0.63f, g * 0.24f, 0.96f, 0.64f, 0.035f, 0.035f, 7) }
        for (g in -1..1 step 2) { b.hex(0x3E3936); b.tube(g * 0.60f, 1.0f, 0.62f, g * 0.60f, 1.0f, 0.78f, 0.016f, 0.016f, 6); lantern(b, g * 0.60f, 0.84f, 0.77f, 1.35f) }
        // sur la droite : une caisse, une pioche, des cristaux
        b.hex(0xB07D4E); b.push(); b.translate(0.80f, 0.12f, 0.62f); b.rotate(18f, 0f, 1f, 0f); b.rbox(0.15f, 0.12f, 0.13f, 0.02f, 2); b.hex(WOOD_DARK); for (k in -1..1 step 2) box(b, 0f, 0.07f * k, 0f, 0.158f, 0.018f, 0.138f, 0.008f, 1); b.pop()
        for (k in 0..4) { b.hex(if (k % 2 == 0) 0x58C9C4 else 0x7BDAD2); b.push(); b.translate(0.80f + 0.055f * (k % 3 - 1), 0.23f, 0.60f + 0.06f * (k / 3)); b.rotate(26f * (k - 2), 0.4f, 0.2f, 1f); b.lathe(floatArrayOf(0f, 0.01f, 0.13f, 0.20f), floatArrayOf(0f, 0.038f, 0.034f, 0f), 6); b.pop() }
        b.hex(WOOD); b.tube(-0.84f, 0f, 0.72f, -0.74f, 0.52f, 0.46f, 0.02f, 0.018f, 7); b.hex(0x7F8790); b.tube(-0.92f, 0.44f, 0.55f, -0.74f, 0.53f, 0.45f, 0.012f, 0.03f, 7); b.tube(-0.74f, 0.53f, 0.45f, -0.56f, 0.50f, 0.42f, 0.03f, 0.012f, 7)
        b.pop()
        // la voie, de la rive jusque dans le noir
        val w = AmberWorld; val n = 15; b.owner = id; b.mat(fuzz = 0.1f)
        for (i in 0 until n) { val u = i / n.toFloat(); val v = (i + 1f) / n; track(b, w.railX(u), GRASS + 0.02f, w.railZ(u), w.railX(v), GRASS + 0.02f, w.railZ(v), true) }
        track(b, s.x, GRASS + 0.02f, w.END_Z, s.x, GRASS + 0.02f, w.END_Z - 0.22f, true)
        // un petit sapin accroché là-haut
        fir(b, s.x - 0.52f, s.z - 0.52f, 0.62f, 0x7E9A4C, GRASS + 1.38f); fir(b, s.x + 0.78f, s.z - 0.42f, 0.5f, 0x8CA552, GRASS + 1.02f); b.mat()
    }

    // ------------------------------------------------------------------ Mille ricochets : un grand plateau bleu nuit cerclé de laiton, sur ses deux pieds de bois
    private fun pearlBoard(b: IB) {
        val s = AmberWorld.Slot.PEGS; val id = occ.newId(); b.owner = id; b.contact = true; b.push(); b.translate(s.x, GRASS, s.z)
        // l'estrade et ses deux marches
        b.mat(fuzz = 0.16f); for (k in 0..6) { b.hex(if (k % 2 == 0) 0x9A683E else 0xA9724A); box(b, -0.78f + 0.26f * k, 0.045f, 0.06f, 0.126f, 0.05f, 0.44f, 0.015f) }
        b.push(); b.translate(0f, AmberWorld.PEG_Y, 0f); b.rotate(AmberWorld.PEG_TILT, 1f, 0f, 0f)
        val top = 0.30f; val w = 0.62f; val n = 22
        // les pieds, derrière
        b.hex(0x6E4A30); for (g in -1..1 step 2) { b.push(); b.translate(g * 0.46f, -0.40f, -0.44f); b.rotate(38f, 1f, 0f, 0f); b.rbox(0.05f, 0.48f, 0.045f, 0.015f, 2); b.pop() }
        // le fond : un rectangle et son arche
        b.contact = false; b.mat(fuzz = 0.06f); b.hex(0x27376E); box(b, 0f, top / 2f - 0.33f, 0f, w, top / 2f + 0.33f, 0.05f, 0.01f); b.push(); b.translate(0f, top, 0f); b.rotate(90f, 1f, 0f, 0f); b.lathe(floatArrayOf(-0.05f, -0.0499f, 0.0499f, 0.05f), floatArrayOf(0f, w, w, 0f), 44); b.pop()
        // le cadre : un jonc de laiton, doublé d'un filet sombre
        fun rim(r: Float, off: Float, z: Float, c: Int, k: Float) { b.hex(c, k); val x = w + off; b.tube(-x, -0.66f - off, z, -x, top, z, r, r, 10); b.tube(x, -0.66f - off, z, x, top, z, r, r, 10); b.tube(-x, -0.66f - off, z, x, -0.66f - off, z, r, r, 10)
            for (i in 0 until n) { val a0 = PI.toFloat() * i / n; val a1 = PI.toFloat() * (i + 1) / n; b.tube(cos(a0) * x, top + sin(a0) * x, z, cos(a1) * x, top + sin(a1) * x, z, r, r, 10, false) } }
        rim(0.055f, 0.03f, 0f, 0xD9A441, 1f); rim(0.018f, -0.045f, 0.055f, 0xF2CB72, 1f)
        for (g in -1..1 step 2) { b.hex(0xE7B857); b.blob(g * (w + 0.03f), -0.69f, 0f, 0.085f, 0.085f, 0.085f, 0, 0f, 10, 14) }
        // quelques étoiles peintes, puis les perles sur leurs petits socles
        b.hex(0x4B62A6); for (k in 0 until 16) { val a = hash01(k, 391) * PI.toFloat(); val d = 0.30f + 0.26f * hash01(k, 392); b.blob(cos(a) * d, top + sin(a) * d * 0.95f, 0.052f, 0.010f, 0.010f, 0.004f, 0, 0f, 5, 8) }
        for ((k, q) in AmberWorld.PEG_DOTS.withIndex()) {
            b.hex(0xC08E37); b.tube(q[0], q[1], 0.045f, q[0], q[1], 0.064f, 0.040f, 0.036f, 12); b.hex(if (k % 7 == 3) 0xFF9A55 else 0xFFDFA2); b.paint = IslandModel.GLASS; b.blob(q[0], q[1], AmberWorld.PEG_FACE, 0.030f, 0.030f, 0.030f, 0, 0f, 8, 12); b.paint = 0f
        }
        b.pop()
        // un panier de billes posé sur l'estrade
        b.mat(fuzz = 0.2f); b.hex(0xB98A55); b.push(); b.translate(0.74f, 0.095f, 0.30f); b.lathe(floatArrayOf(0f, 0.01f, 0.10f, 0.14f, 0.13f, 0.09f), floatArrayOf(0.08f, 0.10f, 0.13f, 0.135f, 0.115f, 0f), 16); b.mat(fuzz = 0.05f)
        for (k in 0 until 6) { val a = k * 1.26f; val c = if (k == 5) 0f else 0.07f; b.hex(if (k % 3 == 0) 0xF7F2E6 else if (k % 3 == 1) 0xE8EEF7 else 0xF6DFAE); b.blob(cos(a) * c, if (k == 5) 0.19f else 0.145f, sin(a) * c, 0.046f, 0.046f, 0.046f, 0, 0f, 8, 12) }; b.pop()
        b.mat(); b.pop(); for (k in -1..1) occ.sphere(s.x + 0.42f * k, GRASS + 0.35f, s.z, 0.26f, id, 0.6f); for (k in -1..1) occ.sphere(s.x + 0.40f * k, GRASS + 0.95f, s.z - 0.1f, 0.24f, id, 0.5f)
    }

    // ------------------------------------------------------------------ Boa glouton : un carré de sable ratissé, sa pierre, le boa autour
    private fun sandGarden(b: IB) {
        val s = AmberWorld.Slot.BOA; val id = occ.newId(); b.owner = id; b.contact = false; b.push(); b.translate(s.x, GRASS, s.z)
        val hx = 1.08f; val hz = 0.96f; val nx = 50; val nz = 56; val p = FloatArray((nx + 1) * (nz + 1) * 3); val ref = FloatArray(p.size); val at = FloatArray((nx + 1) * (nz + 1) * 7); val lo = rgb(0xD8C39C); val hi = rgb(0xF6E8C9)
        for (i in 0..nz) for (j in 0..nx) {
            val x = mixf(-hx, hx, j / nx.toFloat()); val z = mixf(-hz, hz, i / nz.toFloat()); val q = i * (nx + 1) + j
            // sillons en rond autour de la pierre et du kaki, droits ailleurs
            val d = sqrt(x * x + z * z); val d2 = sqrt((x - 0.80f).pow(2) + (z - 0.66f).pow(2)); val f = if (d < 0.90f) d else if (d2 < 0.36f) d2 + 0.03f else z + 0.02f * sin(x * 3f)
            val g = 0.5f + 0.5f * cos(f * TAU / 0.15f); val rim = min(1f, min(abs(d - 0.90f), abs(d2 - 0.36f)) / 0.02f); val k = g * rim
            p[q * 3] = x; p[q * 3 + 1] = 0.045f + 0.030f * k; p[q * 3 + 2] = z; ref[q * 3 + 1] = 1f; for (c in 0..2) at[q * 7 + c] = mixf(lo[c], hi[c], k); at[q * 7 + 3] = 1f; at[q * 7 + 4] = 0.15f
        }
        b.grid(nz + 1, nx + 1, p, ref, at, false); b.ao = 1f; b.mat(fuzz = 0.2f)
        // cadre de bois sombre, palissade de bambou au fond
        b.hex(0x7A5236); box(b, 0f, 0.055f, hz + 0.05f, hx + 0.11f, 0.075f, 0.055f, 0.025f); box(b, 0f, 0.055f, -hz - 0.05f, hx + 0.11f, 0.075f, 0.055f, 0.025f); for (g in -1..1 step 2) box(b, g * (hx + 0.055f), 0.055f, 0f, 0.055f, 0.075f, hz + 0.02f, 0.025f)
        for (k in 0..16) { b.hex(if (k % 2 == 0) 0xC9B45E else 0xB9A552, 0.95f + 0.1f * hash01(k, 381)); val x = mixf(-hx, hx, k / 16f); b.tube(x, 0f, -hz - 0.13f, x, 0.50f + 0.035f * hash01(k, 382), -hz - 0.13f, 0.05f, 0.05f, 6); b.hex(0x9C8A42); b.tube(x, 0.265f, -hz - 0.13f, x, 0.275f, -hz - 0.13f, 0.055f, 0.055f, 9, false) }
        b.hex(0x5E4630); for (y in floatArrayOf(0.16f, 0.40f)) b.tube(-hx - 0.04f, y, -hz - 0.07f, hx + 0.04f, y, -hz - 0.07f, 0.022f, 0.022f, 7)
        // la pierre
        val st = rgb(0x8C8983); b.blob(0f, 0.20f, -0.02f, 0.36f, 0.36f, 0.33f, 383, 0.10f, 14, 22, flatBottom = -0.5f) { _, ny, _, n -> val m = 0.7f * sstep(0.5f, 0.75f, n) * sstep(0.1f, 0.6f, ny); val k = 0.82f + 0.2f * n + 0.06f * ny; b.cr = mixf(st[0] * k, 0.58f, m * 0.7f); b.cg = mixf(st[1] * k, 0.64f, m * 0.7f); b.cb = mixf(st[2] * k, 0.32f, m * 0.7f); b.ao = 1f }
        // le boa : un tour et trois quarts autour de la pierre, puis le cou qui passe devant
        b.mat(fuzz = 0.10f); b.owner = occ.newId(); val a0 = -0.55f - 1.75f * TAU; val a1 = -0.55f; val hxB = AmberWorld.BOA_HX; val hyB = AmberWorld.BOA_HY; val hzB = AmberWorld.BOA_HZ
        fun coil(a: Float): FloatArray { val u = (a - a0) / (a1 - a0); val r = 0.60f - 0.09f * sstep(0.35f, 0.8f, u) - 0.02f * u; return floatArrayOf(cos(a) * r, 0.135f + 0.235f * sstep(0.36f, 0.78f, u) + 0.06f * u, sin(a) * r * 0.94f) }
        val e = coil(a1); val cut = 0.87f
        fun body(u: Float): FloatArray {
            val r = 0.118f * (sstep(-0.02f, 0.20f, u) * 0.92f + 0.08f)
            if (u <= cut) { val c = coil(mixf(a0, a1, u / cut)); return floatArrayOf(c[0], c[1] - (0.105f - r) * (1f - sstep(0f, 0.2f, u)), c[2], r) }
            val t = (u - cut) / (1f - cut); val i = 1f - t; val c1x = e[0] + 0.10f; val c1y = e[1] + 0.10f; val c1z = e[2] + 0.34f; val c2x = hxB + 0.20f; val c2y = hyB + 0.03f; val c2z = hzB - 0.24f
            fun q(p0: Float, p1: Float, p2: Float, p3: Float) = i * i * i * p0 + 3f * i * i * t * p1 + 3f * i * t * t * p2 + t * t * t * p3
            return floatArrayOf(q(e[0], c1x, c2x, hxB), q(e[1], c1y, c2y, hyB), q(e[2], c1z, c2z, hzB), r)
        }
        sweep(b, 210, 20, { body(it) }) { u, v -> skin(b, u * 14f, v) }
        for (k in 0 until 14) { val a = k / 14f * TAU; occ.sphere(s.x + cos(a) * 0.56f, GRASS + 0.18f, s.z + sin(a) * 0.52f, 0.13f, b.owner, 0.6f) }
        occ.sphere(s.x + hxB, GRASS + hyB, s.z + hzB, 0.15f, b.owner, 0.6f)
        // un kaki, une lanterne de pierre, une feuille rouge ici et là
        b.owner = id; persimmon(b, 0.80f, 0.13f, 0.66f, 0.12f); persimmon(b, 0.60f, 0.10f, 0.80f, 0.085f)
        b.mat(fuzz = 0.2f); b.push(); b.translate(-0.84f, 0.05f, -0.68f); b.hex(0xB5AFA4); b.lathe(floatArrayOf(0f, 0.05f, 0.07f, 0.09f, 0.30f, 0.32f, 0.37f, 0.38f), floatArrayOf(0.13f, 0.13f, 0.08f, 0.06f, 0.055f, 0.12f, 0.13f, 0f), 8); b.hex(0xFFD98A); b.paint = IslandModel.GLASS; box(b, 0f, 0.45f, 0f, 0.075f, 0.075f, 0.075f, 0.02f, 1); b.paint = 0f
        b.hex(0xA7A196); for (gx in -1..1 step 2) for (gz in -1..1 step 2) b.tube(gx * 0.08f, 0.37f, gz * 0.08f, gx * 0.08f, 0.53f, gz * 0.08f, 0.02f, 0.02f, 5); b.lathe(floatArrayOf(0.52f, 0.54f, 0.64f, 0.70f, 0.74f), floatArrayOf(0.13f, 0.20f, 0.10f, 0.04f, 0f), 8); b.pop()
        for (k in 0 until 7) { b.hex(if (k % 2 == 0) 0xC9432E else 0xE0703A); val a = 2.0f + k * 1.9f; val d = 0.86f + 0.12f * hash01(k, 384); b.push(); b.translate((cos(a) * d).coerceIn(-1f, 1f), 0.085f, (sin(a) * d * 0.92f).coerceIn(-0.88f, 0.88f)); b.rotate(77f * k, 0f, 1f, 0f); b.rotate(12f, 1f, 0f, 0f); for (g in 0..2) { b.push(); b.rotate(-50f + 50f * g, 0f, 1f, 0f); b.blob(0f, 0f, 0.03f, 0.016f, 0.005f, 0.042f, 0, 0f, 4, 7); b.pop() }; b.pop() }
        b.mat(); b.pop(); occ.sphere(s.x, GRASS + 0.2f, s.z, 0.3f, id, 0.6f)
        // l'érable penché, derrière la palissade
        kit.roundTree(b, s.x + 0.98f, s.z - 1.22f, 0.33f, FALL[3], 385)
    }
    /** Robe du boa, celle du jeu : [l] longueur en motifs, [v] angle depuis le dos. Losanges crème à cœur orange, bien séparés. */
    private fun skin(b: IB, l: Float, v: Float) {
        val t = abs(l - kotlin.math.floor(l) - 0.5f) * 2f; val d = t * 1.20f + abs(v) / 1.20f; val ring = sstep(0.30f, 0.46f, d) * (1f - sstep(0.76f, 0.94f, d)); val low = 1f - 0.30f * sstep(1.3f, 2.4f, abs(v)); val edge = 1f - 0.28f * sstep(0.84f, 0.94f, d) * (1f - sstep(1.0f, 1.2f, d))
        fun m(k: Int) = mixf(SCALE[k] * edge, CREAM[k], ring) * low
        b.cr = m(0); b.cg = m(1); b.cb = m(2)
    }
    private fun persimmon(b: IB, x: Float, y: Float, z: Float, r: Float) {
        b.mat(fuzz = 0.08f); b.hex(0xF08A2C); b.blob(x, y, z, r, r * 0.84f, r, 0, 0f, 9, 14); b.hex(0x7E8F3E); for (k in 0 until 4) { b.push(); b.translate(x, y + r * 0.80f, z); b.rotate(k * 90f + 20f, 0f, 1f, 0f); b.rotate(12f, 1f, 0f, 0f); b.blob(0f, 0f, r * 0.42f, r * 0.24f, r * 0.05f, r * 0.42f, 0, 0f, 5, 8); b.pop() }; b.hex(0x6B4A2C); b.tube(x, y + r * 0.75f, z, x, y + r * 1.15f, z, r * 0.10f, r * 0.08f, 6); b.mat()
    }

    // ------------------------------------------------------------------ Le Goulu des mots : une boulangerie, des lettres en biscuit à l'étal
    private val glyphs = mapOf(
        'A' to arrayOf(floatArrayOf(-0.40f, -0.5f, 0f, 0.5f, 0.40f, -0.5f), floatArrayOf(-0.24f, -0.12f, 0.24f, -0.12f)),
        'B' to arrayOf(floatArrayOf(-0.30f, -0.5f, -0.30f, 0.5f, 0.02f, 0.5f, 0.22f, 0.40f, 0.24f, 0.22f, 0.12f, 0.06f, -0.28f, 0.03f), floatArrayOf(0.06f, 0.04f, 0.28f, -0.06f, 0.33f, -0.26f, 0.22f, -0.44f, 0.02f, -0.5f, -0.30f, -0.5f)),
        'C' to arrayOf(floatArrayOf(0.34f, 0.30f, 0.18f, 0.46f, -0.04f, 0.5f, -0.26f, 0.38f, -0.38f, 0.14f, -0.38f, -0.14f, -0.26f, -0.38f, -0.04f, -0.5f, 0.18f, -0.46f, 0.34f, -0.30f)))
    /** Une lettre en biscuit, debout dans le plan xy, haute de [k] : la pâte, puis un trait de glaçage. */
    private fun biscuit(b: IB, ch: Char, x: Float, y: Float, z: Float, k: Float, ice: Int, dough: Int = 0xDF9F55) {
        b.push(); b.translate(x, y, z); b.scale(k)
        for (pass in 0..1) for (st in glyphs.getValue(ch)) for (i in 0 until st.size / 2 - 1) {
            b.hex(if (pass == 0) dough else ice); b.mat(fuzz = if (pass == 0) 0.3f else 0.12f); val r = if (pass == 0) 0.150f else 0.055f
            b.push(); b.translate(0f, 0f, if (pass == 0) 0f else 0.10f); b.scale(1f, 1f, if (pass == 0) 0.8f else 0.7f); b.tube(st[i * 2], st[i * 2 + 1], 0f, st[i * 2 + 2], st[i * 2 + 3], 0f, r, r, if (pass == 0) 7 else 5); b.pop()
        }
        b.mat(); b.pop()
    }
    /** Gros biscuit rond aux bords festonnés, dans le plan xy. */
    private fun roundBiscuit(b: IB, r: Float, th: Float) {
        val n = 64; val rows = 9; val p = FloatArray(rows * (n + 1) * 3); val ref = FloatArray(p.size); val at = FloatArray(rows * (n + 1) * 7); val c0 = rgb(0xEBB46C); val c1 = rgb(0xC57F3C)
        for (i in 0 until rows) for (j in 0..n) { val a = j / n.toFloat() * TAU; val u = i / (rows - 1f); val q = i * (n + 1) + j; val f = floatArrayOf(0f, 0.55f, 0.80f, 0.86f, 0.93f, 0.99f, 1f, 0.97f, 0f)[i]; val zz = floatArrayOf(1f, 1f, 0.98f, 0.80f, 0.90f, 0.62f, 0.1f, -0.8f, -1f)[i]; val rr = r * f * (1f + 0.045f * cos(a * 16f) * sstep(0.7f, 1f, f))
            p[q * 3] = cos(a) * rr; p[q * 3 + 1] = sin(a) * rr; p[q * 3 + 2] = zz * th; ref[q * 3] = cos(a) * (if (u > 0.6f) 1f else 0.05f); ref[q * 3 + 1] = sin(a) * (if (u > 0.6f) 1f else 0.05f); ref[q * 3 + 2] = zz; for (c in 0..2) at[q * 7 + c] = mixf(c0[c], c1[c], sstep(0.78f, 1f, f)); at[q * 7 + 3] = 1f; at[q * 7 + 4] = 0.3f }
        b.grid(rows, n + 1, p, ref, at, true); b.ao = 1f
    }
    private fun bakery(b: IB, c: IB) {
        val s = AmberWorld.Slot.WORDS; val id = occ.newId(); b.owner = id; b.contact = true; b.push(); b.translate(s.x, GRASS, s.z); b.mat(fuzz = 0.2f)
        // soubassement, murs, toit à deux pentes en tuiles
        b.hex(0xB9836A); box(b, 0f, 0.07f, -0.30f, 0.83f, 0.10f, 0.50f, 0.03f); b.contact = false; b.hex(0xFBEBCB); box(b, 0f, 0.48f, -0.30f, 0.79f, 0.42f, 0.46f, 0.04f, 3)
        for (g in -1..1 step 2) { b.hex(0xFBEBCB); b.push(); b.translate(g * 0.745f, 0.88f, -0.30f); b.scale(0.045f, 0.46f, 0.46f); b.rotate(90f, 0f, 1f, 0f); b.lathe(floatArrayOf(-0.02f, 0f, 1.02f), floatArrayOf(1f, 1f, 0f), 4); b.pop() }
        for (g in -1..1 step 2) for (row in 0..3) for (c in 0..8) { if (g < 0 && c % 3 != 1) continue
            val u = (row + 0.5f) / 4f; val zz = -0.30f + g * (0.63f * (1f - u)); val yy = 0.84f + 0.47f * u; b.hex(intArrayOf(0xC9553A, 0xD5654A, 0xBE4C34, 0xD05E41)[(row * 5 + c * 3 + (if (g > 0) 1 else 0)) % 4])
            b.push(); b.translate((c - 4f) * 0.197f, yy, zz); b.rotate(g * 37f, 1f, 0f, 0f); b.rbox(if (g < 0) 0.298f else 0.101f, 0.028f, 0.112f, 0.026f, 1); b.pop() }
        b.hex(0xA8432E); b.tube(-0.90f, 1.33f, -0.30f, 0.90f, 1.33f, -0.30f, 0.05f, 0.05f, 9)
        // cheminée
        b.hex(0xB9836A); box(b, -0.52f, 1.32f, -0.50f, 0.105f, 0.26f, 0.105f, 0.02f); b.hex(0xE9D8BC); box(b, -0.52f, 1.60f, -0.50f, 0.135f, 0.035f, 0.135f, 0.015f); b.hex(0x3A2A24); box(b, -0.52f, 1.632f, -0.50f, 0.075f, 0.012f, 0.075f, 0.005f, 1)
        // porte et fenêtre rondes, allumées le soir
        b.hex(0x8A5336); box(b, 0.50f, 0.36f, 0.165f, 0.17f, 0.30f, 0.02f, 0.02f); b.hex(0xFFE0A0); b.paint = IslandModel.GLASS; box(b, 0.50f, 0.46f, 0.185f, 0.105f, 0.13f, 0.015f, 0.012f, 1); b.paint = 0f; b.hex(0xE0B04A); b.sphere(0.40f, 0.30f, 0.195f, 0.02f, 6, 8)
        b.hex(0xFFE0A0); b.paint = IslandModel.GLASS; box(b, -0.24f, 0.50f, 0.158f, 0.42f, 0.22f, 0.015f, 0.012f, 1); b.paint = 0f; b.hex(0x8A5336); box(b, -0.24f, 0.74f, 0.17f, 0.46f, 0.028f, 0.03f, 0.012f, 1); for (k in -1..1) box(b, -0.24f + 0.43f * k, 0.50f, 0.17f, 0.022f, 0.24f, 0.025f, 0.01f, 1)
        // l'auvent rayé
        for (k in 0 until 11) { val x = (k - 5f) * 0.152f; b.hex(if (k % 2 == 0) 0xFFF6E6 else 0x4FA39A); b.push(); b.translate(x, 0.80f, 0.29f); b.rotate(30f, 1f, 0f, 0f); b.rbox(0.0765f, 0.013f, 0.165f, 0.010f, 1); b.pop(); b.push(); b.translate(x, 0.695f, 0.438f); b.scale(1f, 1f, 0.35f); b.sphere(0f, 0f, 0f, 0.0765f, 5, 9); b.pop() }
        // à part, sans neige ni feuilles : les lettres se lisent en toute saison
        c.owner = id; c.contact = false; c.push(); c.translate(s.x, GRASS, s.z); c.mat(fuzz = 0.2f)
        // l'étal penché vers nous : trois lettres
        c.hex(WOOD); for (g in -1..1 step 2) { box(c, -0.22f + g * 0.56f, 0.16f, 0.94f, 0.035f, 0.17f, 0.035f, 0.012f, 1); box(c, -0.22f + g * 0.56f, 0.24f, 0.56f, 0.035f, 0.26f, 0.035f, 0.012f, 1) }
        c.push(); c.translate(-0.22f, 0.44f, 0.76f); c.rotate(-60f, 1f, 0f, 0f); c.hex(0x8A5336); c.rbox(0.68f, 0.29f, 0.035f, 0.025f, 2); c.hex(0xFFF4DE); box(c, 0f, 0f, 0.03f, 0.63f, 0.245f, 0.018f, 0.014f, 1)
        biscuit(c, 'A', -0.41f, 0f, 0.095f, 0.37f, 0xF2879B); biscuit(c, 'B', 0.02f, 0f, 0.095f, 0.37f, 0x57B8AC); biscuit(c, 'C', 0.42f, 0f, 0.095f, 0.37f, 0xF7C545); c.pop()
        // l'enseigne : un biscuit géant, mordu d'une lettre, posé sur le toit
        c.push(); c.translate(0.22f, 1.50f, 0.03f); c.rotate(-34f, 1f, 0f, 0f); roundBiscuit(c, 0.40f, 0.055f); c.pop()
        c.push(); c.translate(0.22f, 1.50f, 0.03f); c.rotate(-34f, 1f, 0f, 0f); biscuit(c, 'A', 0f, 0f, 0.07f, 0.44f, 0x7A4526, 0x5E321C); c.pop(); c.hex(WOOD_DARK); c.tube(0.22f, 1.12f, 0.06f, 0.22f, 1.35f, -0.02f, 0.03f, 0.03f, 7)
        c.mat(); c.pop()
        // deux sacs de farine et une corbeille de pains
        for (k in 0..1) { b.hex(0xF0E2C6); b.mat(fuzz = 0.5f); b.blob(0.72f - 0.12f * k, 0.13f, 0.30f + 0.06f * k, 0.13f, 0.17f, 0.11f, 390 + k, 0.06f, 9, 13, flatBottom = -0.7f); b.hex(0xC98B3C); b.tube(0.72f - 0.12f * k, 0.28f, 0.30f + 0.06f * k, 0.72f - 0.12f * k, 0.31f, 0.30f + 0.06f * k, 0.045f, 0.05f, 9) }
        b.mat(fuzz = 0.4f); b.hex(0xB9854C); b.push(); b.translate(-1.0f, 0f, 0.55f); b.lathe(floatArrayOf(0f, 0.01f, 0.17f, 0.19f, 0.15f), floatArrayOf(0.12f, 0.13f, 0.165f, 0.155f, 0f), 18); b.hex(0xDFA052); for (k in 0..3) { val a = k * 1.4f; b.tube(cos(a) * 0.05f, 0.12f, sin(a) * 0.05f, cos(a) * 0.15f, 0.42f, sin(a) * 0.12f, 0.038f, 0.034f, 9) }; b.pop()
        lantern(b, 0.88f, 0.70f, 0.24f, 1.1f); b.hex(0x3E3936); b.tube(0.77f, 0.865f, 0.18f, 0.88f, 0.865f, 0.24f, 0.014f, 0.014f, 6)
        b.mat(); b.pop(); occ.capsule(s.x - 0.45f, GRASS + 0.6f, s.z - 0.30f, s.x + 0.45f, GRASS + 0.6f, s.z - 0.30f, 0.46f, id); occ.capsule(s.x - 0.6f, GRASS + 0.35f, s.z + 0.76f, s.x + 0.2f, GRASS + 0.35f, s.z + 0.76f, 0.16f, id, 0.7f)
    }

    // ------------------------------------------------------------------ Pousse-toi, Cerbère ! : un village miniature sur sa butte ronde
    private fun village(b: IB) {
        val s = AmberWorld.Slot.VILLAGE; val id = occ.newId(); b.owner = id; b.contact = false; b.push(); b.translate(s.x, GRASS, s.z)
        b.mat(fuzz = 0.9f); b.lathe(floatArrayOf(-0.02f, 0.06f, 0.12f, 0.14f, 0.14f), floatArrayOf(1.27f, 1.25f, 1.19f, 1.10f, 0f), 60) { _, v, _ -> b.hex(if (v < 0.3f) 0x8FA343 else 0xA9BE55); b.ao = 1f }
        b.mat(fuzz = 0.2f); for (k in 0 until 34) { val a = k / 34f * TAU; if (abs(a - 1.75f) < 0.2f) continue; b.hex(intArrayOf(0xCDB392, 0xDCC5A6, 0xBFA382)[k % 3]); b.push(); b.translate(cos(a) * 1.24f, 0.055f, sin(a) * 1.24f); b.rotate(-a * 57.3f, 0f, 1f, 0f); b.blob(0f, 0f, 0f, 0.075f, 0.09f + 0.02f * hash01(k, 401), 0.122f, 401 + k, 0.10f, 5, 7); b.pop() }
        b.translate(0f, 0.14f, 0f)
        // ruelle de dalles, du bord au château
        for (k in 0 until 11) { val u = k / 10f; b.hex(if (k % 2 == 0) 0xEAD7B4 else 0xDDC7A2); b.push(); b.translate(-0.16f + 0.16f * sin(u * 4.4f) + 0.10f * u + 0.03f * (k % 2), 0.004f, 1.08f - 1.35f * u); b.rotate(33f * k, 0f, 1f, 0f); b.lathe(floatArrayOf(-0.02f, 0.012f, 0.016f), floatArrayOf(0.085f, 0.08f, 0f), 9); b.pop() }
        castle(b, 0.16f, -0.62f, 1.12f)
        cottage(b, -0.78f, 0.02f, 24f, 1.12f, 0xF8EAD0, 0xD9A94A, 402); cottage(b, -0.70f, -0.68f, 42f, 0.80f, 0xF3DCC0, 0xC98F3C, 403); cottage(b, 0.92f, -0.36f, -34f, 0.84f, 0xFBF0DA, 0xE0B456, 404)
        kennel(b, 0.52f, 0.36f)
        for ((k, q) in arrayOf(floatArrayOf(-1.0f, 0.46f), floatArrayOf(1.05f, 0.10f), floatArrayOf(-0.36f, -0.98f), floatArrayOf(0.72f, -0.92f)).withIndex()) { b.hex(if (k % 2 == 0) 0x7E9A4C else 0xE58A35); b.mat(fuzz = 1.2f, sway = 0.05f); b.blob(q[0], 0.13f, q[1], 0.12f, 0.15f, 0.12f, 405 + k, 0.08f, 9, 13, flatBottom = -0.8f) }
        b.mat(); b.pop(); occ.capsule(s.x + 0.16f, GRASS + 0.5f, s.z - 0.62f, s.x + 0.16f, GRASS + 0.9f, s.z - 0.62f, 0.32f, id); occ.sphere(s.x - 0.78f, GRASS + 0.35f, s.z + 0.02f, 0.27f, id); occ.sphere(s.x + 0.92f, GRASS + 0.3f, s.z - 0.36f, 0.2f, id); occ.capsule(s.x + 0.25f, GRASS + 0.3f, s.z + 0.3f, s.x + 0.8f, GRASS + 0.3f, s.z + 0.3f, 0.2f, id); occ.sphere(s.x + AmberWorld.DOG_X, GRASS + 0.26f, s.z + AmberWorld.DOG_Z, 0.24f, id, 0.7f)
    }
    private fun castle(b: IB, x: Float, z: Float, k: Float) {
        b.push(); b.translate(x, 0f, z); b.scale(k); b.mat(fuzz = 0.2f); val wall = 0xE9DCC6; val shade = 0xD6C5AA
        b.hex(wall); box(b, 0f, 0.27f, 0f, 0.34f, 0.29f, 0.26f, 0.02f); for (i in -3..3) { b.hex(shade); box(b, i * 0.10f, 0.585f, 0.245f, 0.032f, 0.036f, 0.025f, 0.01f, 1) }
        b.hex(wall); box(b, 0f, 0.62f, -0.06f, 0.17f, 0.30f, 0.15f, 0.02f); roof(b, 0f, 0.92f, -0.06f, 0.235f, 0.34f, 0x4F79B4)
        for (gx in -1..1 step 2) for (gz in -1..1 step 2) { val h = if (gz > 0) 0.66f else 0.80f; b.push(); b.translate(gx * 0.36f, 0f, gz * 0.25f); b.hex(wall); b.lathe(floatArrayOf(-0.02f, h - 0.08f, h - 0.05f, h), floatArrayOf(0.125f, 0.115f, 0.145f, 0.145f), 14); b.pop(); roof(b, gx * 0.36f, h, gz * 0.25f, 0.175f, 0.30f, if (gz > 0) 0x5B87C2 else 0x4F79B4); b.hex(0xFFDFA0); b.paint = IslandModel.GLASS; box(b, gx * 0.36f, h - 0.20f, gz * 0.25f + 0.115f, 0.026f, 0.05f, 0.012f, 0.01f, 1); b.paint = 0f }
        b.hex(0x5A3826); box(b, 0f, 0.13f, 0.262f, 0.095f, 0.13f, 0.012f, 0.01f, 1); b.push(); b.translate(0f, 0.25f, 0.262f); b.scale(1f, 1f, 0.13f); b.sphere(0f, 0f, 0f, 0.095f, 8, 14); b.pop(); b.hex(0xC9B08C); for (i in 0..6) { val a = i / 6f * PI.toFloat(); b.sphere(cos(a) * 0.118f, 0.25f + sin(a) * 0.118f, 0.268f, 0.024f, 5, 7) }
        b.hex(0xFFDFA0); b.paint = IslandModel.GLASS; for (g in -1..1 step 2) box(b, g * 0.20f, 0.40f, 0.262f, 0.032f, 0.055f, 0.012f, 0.01f, 1); box(b, 0f, 0.74f, 0.092f, 0.04f, 0.065f, 0.012f, 0.01f, 1); b.paint = 0f
        b.hex(0x6E4A30); b.tube(0f, 1.24f, -0.06f, 0f, 1.45f, -0.06f, 0.010f, 0.008f, 5); b.hex(0xE0533F); b.push(); b.translate(0.075f, 1.395f, -0.06f); b.rbox(0.075f, 0.042f, 0.008f, 0.006f, 1); b.pop(); b.mat(); b.pop()
    }
    private fun roof(b: IB, x: Float, y: Float, z: Float, r: Float, h: Float, c: Int) { b.push(); b.translate(x, y, z); b.lathe(floatArrayOf(-0.015f, 0f, h * 0.34f, h * 0.35f, h * 0.68f, h * 0.69f, h), floatArrayOf(r * 0.8f, r, r * 0.64f, r * 0.68f, r * 0.31f, r * 0.35f, 0f), 15) { _, v, _ -> b.hex(c, if (v < 0.4f) 0.94f else 1.02f); b.ao = 1f }; b.hex(0xE9BF55); b.sphere(0f, h, 0f, r * 0.12f, 6, 9); b.pop() }
    /** Chaumière : murs blanchis, gros toit de paille arrondi. */
    private fun cottage(b: IB, x: Float, z: Float, yaw: Float, k: Float, wall: Int, straw: Int, seed: Int) {
        b.push(); b.translate(x, 0f, z); b.rotate(yaw, 0f, 1f, 0f); b.scale(k); b.mat(fuzz = 0.2f); b.hex(wall); box(b, 0f, 0.15f, 0f, 0.25f, 0.17f, 0.18f, 0.03f)
        for (g in -1..1 step 2) { b.push(); b.translate(g * 0.21f, 0.31f, 0f); b.scale(0.04f, 0.22f, 0.18f); b.rotate(90f, 0f, 1f, 0f); b.lathe(floatArrayOf(-0.02f, 0f, 1f), floatArrayOf(1f, 1f, 0f), 4); b.pop() }
        b.hex(WOOD_DARK); for (g in -1..1 step 2) box(b, g * 0.232f, 0.16f, 0.175f, 0.020f, 0.155f, 0.014f, 0.006f, 1); box(b, 0f, 0.30f, 0.178f, 0.25f, 0.018f, 0.012f, 0.006f, 1)
        // deux pans de paille épais, un faîtage tressé
        val c = rgb(straw); for (g in -1..1 step 2) { b.push(); b.translate(0f, 0.415f, g * 0.118f); b.rotate(g * 47f, 1f, 0f, 0f); b.mat(fuzz = 1.0f); b.rbox(0.315f, 0.048f, 0.180f, 0.046f, 2) { px, _, pz -> val q = 0.92f + 0.09f * sin(px * 75f + seed) - 0.10f * sstep(0.06f, 0.17f, abs(pz)); b.cr = c[0] * q; b.cg = c[1] * q; b.cb = c[2] * q; b.ao = 1f }; b.pop() }
        b.mat(fuzz = 0.5f); b.hex(0xAE7A30); b.tube(-0.31f, 0.545f, 0f, 0.31f, 0.545f, 0f, 0.046f, 0.046f, 9); b.hex(0xB9836A); box(b, 0.15f, 0.58f, -0.09f, 0.048f, 0.12f, 0.048f, 0.01f, 1); b.mat(fuzz = 0.2f)
        b.hex(0x8A5336); box(b, 0.06f, 0.115f, 0.182f, 0.058f, 0.115f, 0.012f, 0.012f, 1); b.hex(0xFFDFA0); b.paint = IslandModel.GLASS; box(b, -0.115f, 0.165f, 0.182f, 0.048f, 0.048f, 0.012f, 0.01f, 1); b.paint = 0f; b.mat(); b.pop()
    }
    /** La niche à trois portes, un os sur le fronton, de la mousse sur les planches. */
    private fun kennel(b: IB, x: Float, z: Float) {
        b.push(); b.translate(x, 0f, z); b.rotate(-14f, 0f, 1f, 0f); b.mat(fuzz = 0.2f); b.hex(0xA86E4A); box(b, 0f, 0.19f, 0f, 0.44f, 0.20f, 0.19f, 0.02f); for (k in 0..4) { b.hex(0x8F5A3B); box(b, 0f, 0.04f + 0.08f * k, 0.188f, 0.442f, 0.005f, 0.006f, 0.003f, 1) }
        for (k in -1..1) { b.hex(0x7A4A30); b.push(); b.translate(k * 0.275f, 0.185f, 0.19f); b.scale(1f, 1f, 0.16f); b.sphere(0f, 0f, 0f, 0.122f, 6, 14); b.pop(); box(b, k * 0.275f, 0.095f, 0.19f, 0.122f, 0.095f, 0.016f, 0.008f, 1); b.hex(0x1E1412); b.push(); b.translate(k * 0.275f, 0.18f, 0.197f); b.scale(1f, 1f, 0.16f); b.sphere(0f, 0f, 0f, 0.098f, 6, 14); b.pop(); box(b, k * 0.275f, 0.09f, 0.199f, 0.098f, 0.092f, 0.014f, 0.006f, 1) }
        b.push(); b.translate(0f, 0.44f, -0.01f); b.rotate(13f, 1f, 0f, 0f); for (i in -4..4) { b.hex(if (i % 2 == 0) 0x6E4A34 else 0x7B543B); box(b, i * 0.112f, 0f, 0f, 0.054f, 0.026f, 0.27f, 0.012f, 1) }
        b.mat(fuzz = 1f); b.hex(0x8FA343); for (q in arrayOf(floatArrayOf(-0.34f, -0.12f, 0.13f), floatArrayOf(0.10f, -0.16f, 0.11f), floatArrayOf(0.40f, 0.06f, 0.10f))) b.blob(q[0], 0.03f, q[1], q[2], 0.024f, q[2] * 0.75f, 410, 0.12f, 6, 12); b.pop()
        b.mat(fuzz = 0.15f); b.hex(0xF6ECD8); b.push(); b.translate(0f, 0.385f, 0.285f); b.tube(-0.09f, 0f, 0f, 0.09f, 0f, 0f, 0.024f, 0.024f, 8); for (g in -1..1 step 2) for (e in -1..1 step 2) b.sphere(g * 0.105f, e * 0.024f, 0f, 0.032f, 7, 10); b.pop(); b.mat(); b.pop()
    }

    // ------------------------------------------------------------------ pièces animées
    private fun movers() {
        cart = IB().run {
            hex(0x35302E); for (k in -1..1 step 2) for (j in -1..1 step 2) { push(); translate(k * 0.125f, 0.05f, j * 0.12f); rotate(90f, 0f, 0f, 1f); lathe(floatArrayOf(-0.02f, -0.018f, 0.018f, 0.02f), floatArrayOf(0f, 0.052f, 0.052f, 0f), 14); pop() }
            mat(fuzz = 0.18f); for (k in 0..2) { hex(if (k % 2 == 0) 0xA9724A else 0x9A683E); push(); translate(0f, 0.115f + 0.066f * k, 0f); rbox(0.135f + 0.012f * k, 0.031f, 0.185f + 0.012f * k, 0.012f, 1); pop() }; hex(0x4A433F); for (g in -1..1 step 2) { push(); translate(0f, 0.18f, 0.13f * g); rbox(0.168f, 0.105f, 0.016f, 0.006f, 1); pop() }
            for (k in 0 until 5) { val a = k * 1.26f; val x = if (k == 4) 0f else cos(a) * 0.075f; val z = if (k == 4) 0f else sin(a) * 0.115f; hex(if (k % 2 == 0) 0xEE8330 else 0xF3B04A); blob(x, 0.29f + (if (k == 4) 0.05f else 0f), z, 0.075f, 0.062f, 0.075f, 0, 0f, 8, 12); hex(0x7C8A3A); tube(x, 0.34f + (if (k == 4) 0.05f else 0f), z, x + 0.01f, 0.375f + (if (k == 4) 0.05f else 0f), z, 0.010f, 0.007f, 5) }
            build() }
        fun bird(body: Int, wing: Int, k: Float) = IB().run {
            scale(k); mat(fuzz = 0.5f); hex(body); blob(0f, 0.05f, 0f, 0.13f, 0.10f, 0.20f, 0, 0f, 11, 16); tube(0f, 0.09f, -0.14f, 0f, 0.17f, -0.24f, 0.06f, 0.015f, 8); hex(wing); for (g in -1..1 step 2) { push(); translate(g * 0.115f, 0.085f, -0.02f); rotate(g * 14f, 0f, 0f, 1f); blob(0f, 0f, 0f, 0.035f, 0.07f, 0.145f, 0, 0f, 8, 12); pop() }
            hex(body); tube(0f, 0.08f, 0.12f, 0f, 0.20f, 0.16f, 0.055f, 0.045f, 9, false); blob(0f, 0.24f, 0.18f, 0.075f, 0.072f, 0.082f, 0, 0f, 10, 14); mat(); hex(0xF0963A); blob(0f, 0.225f, 0.275f, 0.042f, 0.016f, 0.055f, 0, 0f, 6, 10); hex(0x23252E); for (g in -1..1 step 2) sphere(g * 0.055f, 0.265f, 0.225f, 0.014f, 5, 7); build() }
        duck = bird(0xFFF8EC, 0xF1E3CB, 1.05f); duckling = bird(0xFFD75A, 0xF6C23E, 0.62f)
        leaf = IB().run { paint = 1f; hex(0xFFFFFF); blob(0f, 0f, 0f, 0.05f, 0.008f, 0.075f, 0, 0f, 5, 9); paint = 0f; build() }
        if (has(AmberWorld.Slot.PEGS)) {
            spout = IB().run { mat(fuzz = 0.06f); hex(0xE0AC4A); blob(0f, 0f, 0f, 0.085f, 0.085f, 0.07f, 0, 0f, 12, 16); tube(0f, 0f, 0f, 0f, -0.15f, 0f, 0.052f, 0.060f, 14); hex(0xF2CB72); tube(0f, -0.13f, 0f, 0f, -0.17f, 0f, 0.072f, 0.072f, 14); hex(0x2A1C14); tube(0f, -0.165f, 0f, 0f, -0.173f, 0f, 0.046f, 0.046f, 14); build() }
            marble = IB().run { mat(fuzz = 0.05f); hex(0xFFFDF6); sphere(0f, 0f, 0f, 0.040f, 10, 14); build() }
            scoop = IB().run { mat(fuzz = 0.06f); hex(0xE0AC4A); push(); scale(1f, 1f, 0.5f); lathe(floatArrayOf(-0.05f, -0.045f, 0.01f, 0.05f, 0.045f, 0f), floatArrayOf(0.05f, 0.085f, 0.115f, 0.13f, 0.112f, 0.02f), 20); pop(); build() }
        }
        if (has(AmberWorld.Slot.RUN)) { dino = IslandHeads.dino(false); dinoJaw = IslandHeads.dino(true) }
        if (has(AmberWorld.Slot.BOA)) {
            boaHead = IslandHeads.boa(SCALE)
            tongue = IB().run { mat(fuzz = 0.05f); hex(0xD5304A); tube(0f, 0f, 0f, 0f, 0.012f, 0.11f, 0.013f, 0.011f, 6); for (g in -1..1 step 2) tube(0f, 0.012f, 0.11f, g * 0.035f, 0.03f, 0.17f, 0.010f, 0.004f, 5); build() }
        }
        if (has(AmberWorld.Slot.VILLAGE)) hound()
        if (has(AmberWorld.Slot.WORDS)) {
            gobbler = IB().run {
                mat(fuzz = 0.12f); val sick = com.goodbrainrot.app.ui.ZombieState.active.value; val flesh = { pink: Int, green: Int -> if (sick) green else pink }
                val c = rgb(flesh(0xF28CAB, 0x9BBF6E))
                // BrainRot : deux hémisphères plissés, de grands yeux, la bouche ouverte
                blob(0f, 0.25f, 0f, 0.225f, 0.205f, 0.20f, 411, 0.03f, 30, 44) { dx, dy, dz, _ -> val q = sin(dx * 15f + 2.6f * sin(dy * 9f + dz * 4f)) * sin(dy * 12f + 2.2f * sin(dx * 8f + dz * 7f)); val split = sstep(0.02f, 0.10f, abs(dx) + (if (dy < 0.1f && dz > 0f) 1f else 0f)); val fold = sstep(0.0f, 0.30f, abs(q)) * split; val face = sstep(0.55f, 0.80f, dz - 0.35f * abs(dy)); val k = mixf(0.76f + 0.25f * fold, 1.02f, face); cr = c[0] * k; cg = c[1] * k; cb = c[2] * k; ao = 1f }
                for (g in -1..1 step 2) { hex(0xFFFDF8); sphere(g * 0.074f, 0.305f, 0.158f, 0.064f, 12, 18); hex(0x231A1C); sphere(g * 0.068f, 0.318f, 0.202f, 0.032f, 9, 12); hex(0xFFFFFF); sphere(g * 0.068f - 0.010f, 0.336f, 0.226f, 0.009f, 5, 6)
                    hex(flesh(0xE8789A, 0x7FA557)); blob(g * 0.095f, 0.030f, 0.055f, 0.062f, 0.036f, 0.080f, 0, 0f, 8, 12); hex(flesh(0xF9A5BC, 0x8C7F8C)); sphere(g * 0.080f, 0.172f, 0.235f, 0.036f, 8, 11); hex(flesh(0xE97C9C, 0x7FA557)); tube(g * 0.195f, 0.20f, 0.08f, g * 0.095f, 0.17f, 0.225f, 0.026f, 0.026f, 8) }
                hex(0x6B2036); blob(0f, 0.222f, 0.190f, 0.050f, 0.030f, 0.020f, 0, 0f, 7, 12); build() }
            cookie = IB().run { mat(fuzz = 0.3f); hex(0xDF9F55); push(); scale(0.17f); for (st in glyphs.getValue('C')) for (i in 0 until st.size / 2 - 1) tube(st[i * 2], st[i * 2 + 1], 0f, st[i * 2 + 2], st[i * 2 + 3], 0f, 0.15f, 0.15f, 8); pop(); build() }
        }
    }
    /** Le cerbère couché : le corps d'un côté, une tête (yeux clos ou ouverts) qu'on dessine trois fois. */
    private fun hound() {
        val coat = 0xD99B5E; val fur = 0xF6DFB8; val ear = 0x9A5530
        dog = IB().run {
            mat(fuzz = 0.9f); hex(coat); blob(0f, 0.115f, -0.10f, 0.27f, 0.155f, 0.21f, 430, 0.04f, 12, 20, flatBottom = -0.7f); hex(fur); blob(0f, 0.10f, 0.07f, 0.19f, 0.12f, 0.10f, 431, 0.07f, 10, 16, flatBottom = -0.8f)
            for (g in -1..1 step 2) { hex(coat); tube(g * 0.17f, 0.05f, 0.04f, g * 0.19f, 0.042f, 0.25f, 0.056f, 0.052f, 9); hex(fur); blob(g * 0.19f, 0.042f, 0.27f, 0.056f, 0.044f, 0.055f, 0, 0f, 7, 11); hex(coat); blob(g * 0.23f, 0.085f, -0.17f, 0.10f, 0.10f, 0.13f, 432, 0.04f, 8, 12, flatBottom = -0.7f) }
            for (k in 0..3) { hex(if (k == 3) fur else coat); val a = 0.3f + k * 0.42f; val e = a + 0.42f; tube(0.20f + 0.20f * sin(a), 0.065f, -0.38f + 0.16f * cos(a) - 0.05f, 0.20f + 0.20f * sin(e), 0.06f, -0.38f + 0.16f * cos(e) - 0.05f, 0.050f - 0.006f * k, 0.044f - 0.006f * k, 8) }
            build() }
        fun head(open: Boolean) = IB().run {
            mat(fuzz = 0.7f); hex(coat); blob(0f, 0.05f, 0.03f, 0.125f, 0.115f, 0.115f, 433, 0.03f, 12, 18); hex(fur); blob(0f, 0.018f, 0.125f, 0.075f, 0.058f, 0.072f, 0, 0f, 9, 14); for (k in -1..1) { hex(0xE7B06E); tube(k * 0.02f, 0.155f, 0.02f, k * 0.045f, 0.20f, 0.0f, 0.016f, 0.004f, 6) }
            hex(ear); for (g in -1..1 step 2) { push(); translate(g * 0.118f, 0.085f, 0.01f); rotate(g * 26f, 0f, 0f, 1f); blob(g * 0.012f, -0.05f, 0.005f, 0.040f, 0.090f, 0.058f, 0, 0f, 9, 12); pop() }
            mat(fuzz = 0.05f); hex(0x2A2226); blob(0f, 0.052f, 0.190f, 0.031f, 0.022f, 0.020f, 0, 0f, 7, 11)
            if (open) for (g in -1..1 step 2) { hex(0xFFFDF8); sphere(g * 0.048f, 0.098f, 0.120f, 0.030f, 9, 12); hex(0x2A1B12); sphere(g * 0.046f, 0.108f, 0.141f, 0.016f, 7, 9) }
            else { hex(0x5E3620); for (g in -1..1 step 2) for (k in 0 until 5) { val a0 = -1.1f + k * 0.44f; val a1 = a0 + 0.44f; tube(g * 0.052f + sin(a0) * 0.030f, 0.103f - cos(a0) * 0.012f, 0.137f - abs(a0) * 0.006f, g * 0.052f + sin(a1) * 0.030f, 0.103f - cos(a1) * 0.012f, 0.137f - abs(a1) * 0.006f, 0.0075f, 0.0075f, 5) } }
            build() }
        dogHead = head(false); dogAwake = head(true)
    }
}
