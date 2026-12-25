package com.goodbrainrot.app.ui.island

import com.goodbrainrot.app.ui.garden.SN
import com.goodbrainrot.app.ui.garden.TAU
import com.goodbrainrot.app.ui.garden.mixf
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.island.IslandWorld.GRASS
import com.goodbrainrot.app.ui.island.IslandWorld.wx
import com.goodbrainrot.app.ui.island.IslandWorld.wz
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
import kotlin.random.Random

// ===========================================================================
// L'île aux jeux en 3D — construction de la scène (une fois par processus, hors
// thread GL) : sol (pelouse en dalle de pâte à modeler, plage, fond marin,
// colline), lagon, jardin zen, îlots, les sept lieux, le décor, les pièces
// animées (voitures, avion, hélice, manche à air, coupole, lunette, bateau,
// lanterne, bulle, oiseaux, papillons) et les textures (bruit, relief pour l'eau,
// lutins). Ombres et occlusion cuites sur les sommets.
// ===========================================================================

/** [land] : hauteur du sol sous les objets (l'île d'à côté, [EastModel], se sert de la même boîte à outils sur son propre sol). */
internal class IslandModel(private val land: (Float, Float) -> Float = IslandWorld::height) {
    lateinit var ground: IMesh
    lateinit var lagoonGround: IMesh
    lateinit var zen: IMesh
    lateinit var islets: IMesh
    lateinit var decor: IMesh
    /** Partie fixe de chaque lieu (rebondit quand on le touche). */
    val places = arrayOfNulls<IMesh>(7)
    lateinit var car: IMesh
    lateinit var plane: IMesh
    lateinit var prop: IMesh
    lateinit var sock: IMesh
    lateinit var dome: IMesh
    lateinit var scope: IMesh
    lateinit var boat: IMesh
    lateinit var lamp: IMesh
    lateinit var bubble: IMesh
    lateinit var gullBody: IMesh
    lateinit var gullWing: IMesh
    lateinit var flyWing: IMesh
    lateinit var sea: IMesh
    lateinit var lagoonWater: IMesh
    // décor touchable (voir IslandFun) : chaque élément a son maillage, animé par sa propre matrice
    lateinit var palms: Array<IMesh>
    lateinit var trees: Array<IMesh>
    lateinit var spyTube: IMesh
    lateinit var stump: IMesh
    lateinit var mounds: Array<IMesh>
    lateinit var pebbles: Array<IMesh>
    lateinit var coconut: IMesh
    lateinit var crab: IMesh
    lateinit var crabClaw: IMesh
    lateinit var dolphin: IMesh
    lateinit var leaf: IMesh
    /** Petites fêtes : citrouille et œuf (posés sur y = 0), ampoule de guirlande. */
    lateinit var pumpkin: IMesh; lateinit var egg: IMesh; lateinit var bead: IMesh
    /** Montgolfière (posée à l'écran, dessinée par-dessus la scène). */
    lateinit var balloon: IMesh
    lateinit var noise: ByteBuffer
    lateinit var heights: ByteBuffer
    lateinit var sprites: ByteBuffer
    var triangles = 0; private set
    var buildMs = 0L; private set

    companion object {
        const val TAG = "Island3D"
        // lumière principale (vers la lumière) : en haut à gauche, un peu derrière — ombres vers le bas à droite
        val LX: Float; val LY: Float; val LZ: Float
        init { val l = sqrt(0.50f * 0.50f + 1f + 0.40f * 0.40f); LX = -0.50f / l; LY = 1f / l; LZ = -0.40f / l }
        const val NOISE_N = 256
        const val HMAP_N = 256
        const val HMAP_X0 = -9.5f; const val HMAP_Z0 = -11f; const val HMAP_SX = 19f; const val HMAP_SZ = 24f
        const val SPRITE_N = 256

        // positions animées partagées avec le rendu
        val TOWER_X = wx(140f); val TOWER_Z = wz(250f)
        const val TOWER_TOP = 2.02f
        val SOCK_X = wx(84f); val SOCK_Z = wz(268f)
        const val SOCK_H = 1.0f
        val DOME_Y = GRASS + IslandWorld.HILL_H - 0.04f
        const val DOME_BASE_H = 0.40f
        /** Échelle de l'observatoire (base et coupole), comme sur l'illustration où il domine l'île. */
        const val OBS_S = 1.3f
        /** Échelle des voitures et de l'avion (jouets bien lisibles). */
        const val CAR_S = 1.5f
        const val PLANE_S = 1.42f
        val BOAT_X = -2.32f; val BOAT_Z = 6.78f
        const val LH_TOP = 2.62f   // hauteur de la lanterne au-dessus de l'îlot
        const val COCO_R = IslandFun.COCO_R
        /** Montgolfière : hauteur totale (du fond de la nacelle au sommet), centre du maillage au milieu. */
        const val BALLOON_H = 1.42f
        /** Brûleur de la montgolfière (repère du maillage). */
        const val BURNER_Y = -0.4f

        /** Peinture d'une vitre : elle s'éclaire de l'intérieur à la nuit tombée (voir LIT_FS). */
        const val GLASS = -1f
        /** Lanternes du ponton (x, hauteur, z), et bout de chaque ponton (là où la lumière tombe). */
        val CAPS = arrayOf(
            floatArrayOf(-2.29f, 0.55f, 6.1f), floatArrayOf(-1.92f, 0.55f, 6.3f), floatArrayOf(-1.935f, 0.55f, 5.455f),
            floatArrayOf(0.43f, 0.55f, 6.42f), floatArrayOf(0.7f, 0.55f, 6.05f), floatArrayOf(-0.05f, 0.55f, 5.85f), floatArrayOf(-0.33f, 0.55f, 5.47f))
        val PIER_L = floatArrayOf(-2.05f, 6.1f, 0.42f, 6.1f)
        /** Fenêtres du phare : direction, distance à l'axe, hauteurs ; et leurs centres dans la scène. */
        private const val LH_WIN_DEG = -62f
        private val LH_WIN_R = floatArrayOf(0.35f, 0.305f); private val LH_WIN_Y = floatArrayOf(0.79f, 1.71f)
        val LH_WIN = Array(2) { k ->
            val a = Math.toRadians(LH_WIN_DEG.toDouble()); val r = LH_WIN_R[k] + 0.05f
            floatArrayOf(IslandWorld.LH_X + (cos(a) * r).toFloat(), IslandWorld.ISLETS[0].h - 0.02f + LH_WIN_Y[k], IslandWorld.LH_Z - (sin(a) * r).toFloat())
        }

        /** Netteté des ombres cuites. */
        private const val SHADOW_K = 3.4f
        /** Cuisson : sommets par tâche, et par groupe de voisins. */
        private const val BAKE_SLICE = 1536
        private const val BAKE_GROUP = 16

        @Volatile private var cached: IslandModel? = null
        private val lock = Any()
        @Volatile private var warming = false
        fun obtain(): IslandModel {
            cached?.let { return it }
            synchronized(lock) {
                cached?.let { return it }
                val m = IslandModel(); m.build(); cached = m; return m
            }
        }
        /** La mémoire manque : une île affichée garde son modèle, la prochaine le refera. */
        fun forget() { cached = null }
        /** Prépare la scène en arrière-plan (dès l'accueil) : l'île s'ouvre alors sans attente. */
        fun prewarm() {
            if (cached != null || warming) return
            warming = true
            Thread({ try { obtain() } catch (t: Throwable) { android.util.Log.e(TAG, "prewarm failed", t) } finally { warming = false } }, "island-prewarm")
                .apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true; start() }
        }
    }

    internal val occ = Occluders()

    /** Petite équipe de fils pour la construction (l'interface et le son gardent les autres cœurs). */
    private class Crew {
        private val n = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 5)
        private val pool = java.util.concurrent.Executors.newFixedThreadPool(n) { r -> Thread(r, "island-crew").apply { isDaemon = true } }
        fun go(job: () -> Unit): java.util.concurrent.Future<*> = pool.submit(job)
        fun wait(f: java.util.concurrent.Future<*>) { try { f.get() } catch (e: java.util.concurrent.ExecutionException) { throw e.cause ?: e } }
        fun all(vararg jobs: () -> Unit) { jobs.map { go(it) }.forEach { wait(it) } }
        fun close() { pool.shutdownNow() }
    }

    /** Boîte à outils prêtée à une autre île : ni colline ni lagon ici. */
    private var guest = false
    private var help: Crew? = null
    private fun helpers(): Crew { guest = true; return help ?: Crew().also { help = it } }
    /** Une tâche sur l'équipe de fils ; [bakeAll] renvoie l'équipe à la maison. */
    internal fun job(work: () -> Unit): java.util.concurrent.Future<*> = helpers().go(work)
    /** Cuit les ombres de tous ces maillages. */
    internal fun bakeAll(all: List<IB>) {
        val jobs = ArrayList<() -> Unit>()
        for (b in all) for (from in 0 until b.nv step BAKE_SLICE) jobs.add { bake(b, from, min(b.nv, from + BAKE_SLICE)) }
        helpers().all(*jobs.toTypedArray())
    }
    internal fun dismiss() { help?.close(); help = null }

    private fun build() {
        val t0 = System.nanoTime(); val tGeo: Long; val tBake: Long
        IslandWorld.outline(0f)   // (initialise le plan de l'île)
        val gB = IB(); val lB = IB(); val zB = IB(); val iB = IB(); val dB = IB()
        val pB = Array(7) { IB() }
        val palmB = Array(IslandFun.PALMS.size) { IB() }; val treeB = Array(IslandFun.TREES.size) { IB() }
        val moundB = Array(IslandFun.MOUNDS.size) { IB() }; val pebB = Array(IslandFun.TAP_PEBBLES.size) { IB() }
        val spyB = IB(); val stumpB = IB()
        // tout le travail est réparti sur quelques fils : les textures, les lieux, puis la cuisson des ombres par tranches
        val crew = Crew()
        try {
            val noiseH = FloatArray(NOISE_N * NOISE_N)
            val texH = crew.go { heights = heightTex() }; val texS = crew.go { sprites = spriteTex() }
            val movers = crew.go { buildMovers() }
            val (groundFill, groundJoin) = buildGround(gB)
            crew.all(
                *groundFill.toTypedArray(), { buildLagoon(lB); buildZen(zB); buildIslets(iB, moundB) },
                { buildAirport(pB[0]); buildCircuit(pB[1]); buildObservatory(pB[2]) }, { buildGarden(pB[3]); buildLagoonProps(pB[4]) },
                { buildPort(pB[5]); buildLighthouse(pB[6]) }, { buildDecor(dB, palmB, treeB, spyB, stumpB, pebB) },
                { noiseRelief(noiseH, 0, NOISE_N / 2) }, { noiseRelief(noiseH, NOISE_N / 2, NOISE_N) }
            )
            groundJoin()
            tGeo = System.nanoTime()
            val statics = listOf(gB, lB, zB, iB, dB, spyB, stumpB) + pB + palmB + treeB + moundB + pebB
            val jobs = ArrayList<() -> Unit>()
            for (b in statics) for (from in 0 until b.nv step BAKE_SLICE) jobs.add { bake(b, from, min(b.nv, from + BAKE_SLICE)) }
            val noisePx = ByteArray(NOISE_N * NOISE_N * 4)
            for (y in 0 until NOISE_N step 32) jobs.add { noiseRows(noiseH, noisePx, y, y + 32) }
            crew.all(*jobs.toTypedArray())
            noise = ByteBuffer.allocateDirect(noisePx.size).order(ByteOrder.nativeOrder()).put(noisePx).apply { position(0) }
            tBake = System.nanoTime()
            for (f in listOf(texH, texS, movers)) crew.wait(f)
        } finally { crew.close() }
        ground = gB.build(); lagoonGround = lB.build(); zen = zB.build(); islets = iB.build(); decor = dB.build()
        for (i in 0 until 7) places[i] = if (pB[i].empty) null else pB[i].build()
        palms = Array(palmB.size) { palmB[it].build() }; trees = Array(treeB.size) { treeB[it].build() }
        mounds = Array(moundB.size) { moundB[it].build() }; pebbles = Array(pebB.size) { pebB[it].build() }
        spyTube = spyB.build(); stump = stumpB.build()
        var tris = ground.tris + lagoonGround.tris + zen.tris + islets.tris + decor.tris
        for (p in places) tris += p?.tris ?: 0
        for (a in arrayOf(palms, trees, mounds, pebbles)) for (q in a) tris += q.tris
        tris += spyTube.tris + stump.tris + crab.tris + crabClaw.tris * 2 + balloon.tris
        tris += car.tris * 4 + plane.tris + prop.tris + sock.tris + dome.tris + scope.tris + boat.tris + bubble.tris * 5 + (gullBody.tris + gullWing.tris * 2) * 2
        triangles = tris
        buildMs = (System.nanoTime() - t0) / 1_000_000
        android.util.Log.i(TAG, "scene built in $buildMs ms (shapes ${(tGeo - t0) / 1_000_000}, shadows ${(tBake - tGeo) / 1_000_000}), $tris triangles, ${occ.n} occluders")
    }

    /** Pièces animées, eau : pas d'ombre cuite. */
    private fun buildMovers() {
        coconut = IB().run { hex(0x7A4A2E); mat(fuzz = 0.6f); blob(0f, 0f, 0f, COCO_R, COCO_R * 0.92f, COCO_R, 5, 0.06f, 8, 12); build() }
        leaf = IB().run { paint = 1f; hex(0xFFFFFF); blob(0f, 0f, 0f, 0.075f, 0.012f, 0.04f, 0, 0f, 4, 10); build() }
        pumpkin = IB().run {
            mat(fuzz = 0.12f)
            for (k in 0 until 9) { val a = k * TAU / 9f; push(); translate(cos(a) * 0.082f, 0.105f, sin(a) * 0.082f); hex(if (k % 2 == 0) 0xF28A2E else 0xF79A3C); blob(0f, 0f, 0f, 0.082f, 0.112f, 0.082f, 0, 0f, 10, 12); pop() }
            hex(0x6E8F3C); tube(0f, 0.19f, 0f, 0.025f, 0.275f, 0.01f, 0.03f, 0.02f, 8); build()
        }
        egg = IB().run {
            mat(paint = 1f)
            blob(0f, 0.125f, 0f, 0.092f, 0.125f, 0.092f, 0, 0f, 22, 18) { _, ny, _, _ -> val s = abs(ny) < 0.34f && abs(ny) > 0.2f; val k = if (s) 1.5f else if (abs(ny) <= 0.2f) 0.8f else 1f; cr = k; cg = k; cb = k; ao = 1f }
            build()
        }
        bead = IB().run { mat(paint = 1f); hex(0xFFFFFF); sphere(0f, 0f, 0f, 1f, 6, 8); build() }
        crab = buildCrab(); crabClaw = buildCrabClaw(); dolphin = buildDolphin(); balloon = buildBalloon()
        car = buildCar(); plane = buildPlane(); prop = buildProp(); sock = buildSock(); dome = buildDome(); scope = buildScope()
        boat = buildBoat(); lamp = IB().run { mat(); hex(0xFFE7A0); sphere(0f, 0f, 0f, 1f, 8, 12); build() }
        bubble = IB().run { sphere(0f, 0f, 0f, 1f, 14, 22); build() }
        gullBody = buildGullBody(); gullWing = buildGullWing(); flyWing = buildFlyWing()
        sea = IB().run { flatQuad(0f, 0f, 2f, 70f, 0f, 0f, 70f); build() }
        // eau du lagon : éventail qui suit le bord (dépasse un peu sous la margelle, jamais au-delà de l'île)
        lagoonWater = IB().run {
            val c = vtx(IslandWorld.LAG_X, IslandWorld.LAGOON_Y, IslandWorld.LAG_Z, 0f, 1f, 0f)
            val seg = 96
            for (j in 0..seg) {
                val a = j.toFloat() / seg * TAU; val dx = cos(a); val dz = sin(a)
                var lo = 0f; var hi = 3.5f
                repeat(22) { val m = (lo + hi) * 0.5f; if (IslandWorld.lagoonE(IslandWorld.LAG_X + dx * m, IslandWorld.LAG_Z + dz * m) < 0.25f) lo = m else hi = m }
                vtx(IslandWorld.LAG_X + dx * lo, IslandWorld.LAGOON_Y, IslandWorld.LAG_Z + dz * lo, 0f, 1f, 0f)
            }
            for (j in 0 until seg) tri(c, c + 1 + j, c + 2 + j)
            build()
        }
    }

    // ------------------------------------------------------------------ couleurs
    private fun rgb(c: Int) = floatArrayOf(((c shr 16) and 255) / 255f, ((c shr 8) and 255) / 255f, (c and 255) / 255f)
    private val cGrass = rgb(0x9CD45A); private val cGrassSide = rgb(0x7DBE48); private val cSand = rgb(0xF4D19C); private val cSandWet = rgb(0xE6B880)
    private val cUnder = rgb(0xD9B47E)

    // ------------------------------------------------------------------ cuisson des ombres et de l'occlusion
    private fun terrainShadow(px: Float, py: Float, pz: Float): Float {
        val dx = px - IslandWorld.HILL_X; val dz = pz - IslandWorld.HILL_Z
        if (dx * dx + dz * dz > (IslandWorld.HILL_R + 2.6f).pow(2)) return 1f
        var res = 1f
        var t = 0.06f
        while (t < 2.8f) {
            val qx = px + IslandModel.LX * t; val qy = py + IslandModel.LY * t; val qz = pz + IslandModel.LZ * t
            if (qy > GRASS + IslandWorld.HILL_H + 0.05f) break
            val hq = GRASS + IslandWorld.hill(qx, qz)
            res = min(res, 5f * (qy - hq) / t)
            if (res <= 0f) return 0f
            t += 0.08f
        }
        return sstep(0f, 1f, res)
    }

    /** Cuit les sommets [from] until [to], par petits groupes de voisins qui partagent les mêmes primitives proches. */
    private fun bake(b: IB, from: Int, to: Int) {
        val v = b.v
        val near = occ.Near()
        for (i in from until to) {
            if ((i - from) % BAKE_GROUP == 0) near.cull(v, i, min(to, i + BAKE_GROUP), LX, LY, LZ, SHADOW_K)
            val o = i * IV
            val px = v[o]; val py = v[o + 1]; val pz = v[o + 2]; val nx = v[o + 3]; val ny = v[o + 4]; val nz = v[o + 5]
            val own = b.own[i]
            var sh = 1f
            if (nx * LX + ny * LY + nz * LZ > -0.3f) {
                sh = occ.shadow(px + nx * 0.02f, py + ny * 0.02f, pz + nz * 0.02f, LX, LY, LZ, own, SHADOW_K, near)
                if (sh > 0f && !guest) sh = min(sh, terrainShadow(px, py + 0.012f, pz))
            }
            var ao = occ.ao(px, py, pz, nx, ny, nz, own, near)
            if (b.cont[i]) {
                val gh = land(px, pz)
                ao *= mixf(0.5f, 1f, sstep(-0.03f, 0.3f, py - gh))
            }
            v[o + 9] *= ao; v[o + 12] = sh
        }
    }

    private fun alignDeg(dx: Float, dz: Float) = Math.toDegrees(atan2(-dz.toDouble(), dx.toDouble())).toFloat()

    // ------------------------------------------------------------------ sol de l'île
    /** Rend les tâches qui calculent les points (par tranches, le gros du travail), puis l'assemblage à faire ensuite. */
    private fun buildGround(b: IB): Pair<List<() -> Unit>, () -> Unit> {
        b.owner = 0; b.contact = false
        val nc = 320
        // colonnes régulières le long du contour
        val fine = 4096
        val acc = FloatArray(fine + 1)
        var lx = 0f; var lz = 0f
        for (k in 0..fine) {
            val a = k.toFloat() / fine * TAU; val r = IslandWorld.outline(a)
            val x = cos(a) * r; val z = sin(a) * r
            if (k > 0) acc[k] = acc[k - 1] + sqrt((x - lx) * (x - lx) + (z - lz) * (z - lz))
            lx = x; lz = z
        }
        val angs = FloatArray(nc + 1)
        var k = 0
        for (j in 0..nc) {
            val target = j.toFloat() / nc * acc[fine]
            while (k < fine - 1 && acc[k + 1] < target) k++
            val f = ((target - acc[k]) / (acc[k + 1] - acc[k]).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
            angs[j] = (k + f) / fine * TAU
        }
        // rangées : intérieur (fraction du rayon), bord de la dalle, plage (fraction de largeur), fond
        val kinds = ArrayList<Int>(); val vals = ArrayList<Float>()
        val inner = 38
        for (i in 0 until inner) { kinds.add(0); vals.add((i.toFloat() / inner).pow(0.92f)) }
        for (e in floatArrayOf(-0.32f, -0.25f, -0.2f, -0.165f, -0.143f, -0.13f, -0.118f, -0.103f, -0.086f, -0.067f, -0.047f, -0.028f, -0.012f, -0.003f, 0f)) { kinds.add(1); vals.add(e) }
        for (f in floatArrayOf(0.03f, 0.08f, 0.15f, 0.24f, 0.35f, 0.47f, 0.6f, 0.73f, 0.86f, 1f)) { kinds.add(2); vals.add(f) }
        for (d in floatArrayOf(0.12f, 0.3f, 0.55f, 0.85f, 1.25f, 1.8f)) { kinds.add(3); vals.add(d) }
        val rows = kinds.size; val cols = nc + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        fun fill(from: Int, to: Int) { for (i in from until to) for (j in 0 until cols) {
            val a = angs[j]; val r0 = IslandWorld.outline(a); val w = IslandWorld.sandWidth(a)
            val e = when (kinds[i]) { 0 -> -0.32f - (r0 - 0.32f) * (1f - vals[i]); 1 -> vals[i]; 2 -> vals[i] * w; else -> w + vals[i] }
            val r = r0 + e
            val x = IslandWorld.CX + cos(a) * r; val z = IslandWorld.CZ + sin(a) * r
            var h = IslandWorld.edgeHeight(e, w)
            if (e < -IslandWorld.EDGE) h += IslandWorld.hill(x, z)
            val q = i * cols + j
            p[q * 3] = x; p[q * 3 + 1] = h; p[q * 3 + 2] = z
            ref[q * 3 + 1] = 1f
            val o = q * 7
            if (e < -0.002f) {
                val n1 = SN.fbm(x * 0.35f + 11f, z * 0.35f, 3, 5); val n2 = SN.vn(x * 1.3f, z * 1.3f, 7)
                val side = sstep(-IslandWorld.EDGE - 0.02f, -0.02f, e)
                val k1 = 0.93f + 0.13f * n1 + 0.04f * n2
                val yel = sstep(0.55f, 0.75f, n1) * 0.35f
                at[o] = mixf(mixf(cGrass[0], 0.72f, yel), cGrassSide[0], side) * k1
                at[o + 1] = mixf(mixf(cGrass[1], 0.86f, yel), cGrassSide[1], side) * k1
                at[o + 2] = mixf(mixf(cGrass[2], 0.36f, yel), cGrassSide[2], side) * k1
                at[o + 4] = 1f - 0.25f * side
            } else if (e <= w) {
                val f = e / w
                val wet = sstep(0.7f, 1f, f)
                val n1 = SN.fbm(x * 0.7f, z * 0.7f + 3f, 2, 9)
                val k1 = 0.96f + 0.07f * n1
                at[o] = mixf(cSand[0], cSandWet[0], wet) * k1; at[o + 1] = mixf(cSand[1], cSandWet[1], wet) * k1; at[o + 2] = mixf(cSand[2], cSandWet[2], wet) * k1
                at[o + 4] = 0.3f
            } else {
                at[o] = cUnder[0]; at[o + 1] = cUnder[1]; at[o + 2] = cUnder[2]; at[o + 4] = 0f
            }
            at[o + 3] = 1f
        } }
        val step = 8
        return Pair((0 until rows step step).map { r -> { fill(r, min(rows, r + step)) } }) {
            val start = b.ni
            b.grid(rows, cols, p, ref, at, true)
            // le lagon creuse la pelouse : ses triangles d'herbe disparaissent sous la margelle
            b.dropTris(start) { x, _, z -> IslandWorld.lagoonE(x, z) < 0.42f }
        }
    }

    // ------------------------------------------------------------------ lagon (margelle, fond)
    private fun buildLagoon(b: IB) {
        b.owner = 0; b.contact = false
        val nc = 160
        val es = floatArrayOf(0.68f, 0.63f, 0.58f, 0.54f, 0.5f, 0.47f, 0.44f, 0.4f, 0.34f, 0.27f, 0.21f, 0.16f, 0.11f, 0.07f, 0.035f, 0f, -0.06f, -0.14f, -0.26f, -0.42f)
        val inner = floatArrayOf(0.8f, 0.6f, 0.4f, 0.2f, 0f)
        val rows = es.size + inner.size; val cols = nc + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        val rE = FloatArray(cols)
        for (j in 0 until cols) {
            val a = j.toFloat() / nc * TAU; val dx = cos(a); val dz = sin(a)
            var lo = 0f; var hi = 3.5f
            repeat(26) { val m = (lo + hi) * 0.5f; if (IslandWorld.lagoonE(IslandWorld.LAG_X + dx * m, IslandWorld.LAG_Z + dz * m) < 0f) lo = m else hi = m }
            rE[j] = (lo + hi) * 0.5f
        }
        for (i in 0 until rows) for (j in 0 until cols) {
            val a = j.toFloat() / nc * TAU; val dx = cos(a); val dz = sin(a)
            val r: Float; val e: Float
            if (i < es.size) { e = es[i]; r = rE[j] + e } else { r = (rE[j] - 0.42f) * inner[i - es.size]; e = r - rE[j] }
            val x = IslandWorld.LAG_X + dx * r; val z = IslandWorld.LAG_Z + dz * r
            var h = IslandWorld.lagoonHeight(e)
            if (e > 0.12f) h = max(h, GRASS + 0.006f + 0.024f * sstep(0.62f, 0.44f, e) + IslandWorld.hill(x, z) * sstep(0.12f, 0.3f, e))
            val q = i * cols + j
            p[q * 3] = x; p[q * 3 + 1] = h; p[q * 3 + 2] = z; ref[q * 3 + 1] = 1f
            val o = q * 7
            val g = sstep(0.47f, 0.56f, e)
            val n1 = SN.fbm(x * 0.35f + 11f, z * 0.35f, 3, 5)
            val k1 = 0.93f + 0.13f * n1
            val sr = if (e < 0f) cUnder[0] else mixf(cSand[0], cSandWet[0], sstep(0.12f, 0f, e))
            val sg = if (e < 0f) cUnder[1] else mixf(cSand[1], cSandWet[1], sstep(0.12f, 0f, e))
            val sb = if (e < 0f) cUnder[2] else mixf(cSand[2], cSandWet[2], sstep(0.12f, 0f, e))
            at[o] = mixf(sr, cGrass[0] * k1, g); at[o + 1] = mixf(sg, cGrass[1] * k1, g); at[o + 2] = mixf(sb, cGrass[2] * k1, g)
            at[o + 3] = 1f; at[o + 4] = mixf(0.3f, 1f, g)
        }
        b.grid(rows, cols, p, ref, at, true)
    }

    // ------------------------------------------------------------------ jardin zen (disque de sable, ratissage dans le shader)
    private fun buildZen(b: IB) {
        b.owner = 0; b.contact = false
        val nc = 96
        val rs = floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 0.95f, 1.12f, 1.24f, 1.31f, 1.35f, 1.39f, 1.43f, 1.47f)
        val rows = rs.size; val cols = nc + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        val zs = rgb(0xF3EEE4)
        for (i in 0 until rows) for (j in 0 until cols) {
            val a = j.toFloat() / nc * TAU; val r = rs[i]
            val x = IslandWorld.ZEN_X + cos(a) * r; val z = IslandWorld.ZEN_Z + sin(a) * r
            val lip = sstep(IslandWorld.ZEN_R - 0.06f, IslandWorld.ZEN_R + 0.11f, r)
            val h = GRASS + 0.016f - 0.01f * lip + 0.006f * sin(lip * 3.1416f)
            val q = i * cols + j
            p[q * 3] = x; p[q * 3 + 1] = h; p[q * 3 + 2] = z; ref[q * 3 + 1] = 1f
            val o = q * 7
            val g = sstep(IslandWorld.ZEN_R + 0.02f, IslandWorld.ZEN_R + 0.1f, r)
            at[o] = mixf(zs[0], cGrass[0] * 0.95f, g); at[o + 1] = mixf(zs[1], cGrass[1] * 0.95f, g); at[o + 2] = mixf(zs[2], cGrass[2] * 0.95f, g)
            at[o + 3] = 1f; at[o + 4] = mixf(0.12f, 1f, g)
        }
        b.grid(rows, cols, p, ref, at, true)
    }

    // ------------------------------------------------------------------ îlots
    private fun mound(b: IB, il: IslandWorld.Islet, sandC: FloatArray) {
        val nc = 64
        val fr = floatArrayOf(0f, 0.25f, 0.45f, 0.6f, 0.72f, 0.82f, 0.9f, 0.96f, 1.0f, 1.08f, 1.2f, 1.45f, 1.9f, 2.3f)
        val rows = fr.size; val cols = nc + 1
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        for (i in 0 until rows) for (j in 0 until cols) {
            val a = j.toFloat() / nc * TAU
            val wob = 1f + 0.08f * sin(a * 3f + il.x) + 0.05f * sin(a * 5f + il.z)
            val r = fr[i] * il.r * wob
            val x = il.x + cos(a) * r; val z = il.z + sin(a) * r
            val d = fr[i]
            val h = if (d < 1f) il.h * (1f - d * d).pow(0.7f) else -0.55f * sstep(1f, 2.2f, d)
            val q = i * cols + j
            p[q * 3] = x; p[q * 3 + 1] = h; p[q * 3 + 2] = z; ref[q * 3 + 1] = 1f
            val o = q * 7
            val wet = sstep(0.85f, 1.02f, d)
            at[o] = mixf(sandC[0], cSandWet[0], wet); at[o + 1] = mixf(sandC[1], cSandWet[1], wet); at[o + 2] = mixf(sandC[2], cSandWet[2], wet)
            at[o + 3] = 1f; at[o + 4] = 0.3f
        }
        b.grid(rows, cols, p, ref, at, true)
    }

    internal fun bush(b: IB, x: Float, z: Float, r: Float, color: Int, seed: Int, squash: Float = 0.92f, fuzz: Float = 1.6f, y: Float = Float.NaN, sway: Float = 0.12f) {
        val id = occ.newId()
        b.owner = id; b.contact = true
        val gy = if (y.isNaN()) land(x, z) else y
        val cy = gy + r * squash * 0.86f
        b.mat(fuzz = fuzz)
        val base = rgb(color)
        b.blob(x, cy, z, r, r * squash, r, seed, 0.05f, 12, 18, flatBottom = -0.78f) { _, ny, _, nz ->
            val k = 0.86f + 0.2f * nz + 0.06f * ny
            b.cr = base[0] * k; b.cg = base[1] * k; b.cb = base[2] * k; b.ao = 1f
            b.sway = sway * sstep(-0.3f, 1f, ny)
        }
        b.mat()
        occ.sphere(x, cy, z, r * 0.92f, id)
    }

    private fun buildIslets(b: IB, moundB: Array<IB>) {
        b.owner = 0; b.contact = false
        val isl = IslandWorld.ISLETS
        for (k in isl.indices) mound(b, isl[k], if (k == 0) rgb(0xF2C99A) else cSand)
        // nord-est : dôme vert et galets de sable
        val ne = isl[1]
        bush(b, ne.x + 0.05f, ne.z - 0.1f, 0.62f, 0x8ACB59, 71, 0.75f, 1.1f)
        for (k in 0 until 4) {
            val a = 1.9f + k * 0.75f
            rock(b, ne.x + cos(a) * 0.72f, ne.z + sin(a) * 0.62f, 0.2f + 0.04f * k, 0xF2C79A, 80 + k)
        }
        // sud-ouest (premier plan) : l'îlot des Gommimaux, trois grosses gelées (chacune la sienne : elles tremblent au toucher)
        val mc = intArrayOf(0xFFA928, 0x4CCB57, 0x3F9DF0)
        for (k in IslandFun.MOUNDS.indices) {
            val q = IslandFun.MOUNDS[k]
            bush(moundB[k], q[0], q[1], q[2], mc[k], 73 + k, 0.95f, 0f, sway = 0f)
            jellyFace(moundB[k], q[0], q[1], q[2])
        }
        // nord-ouest
        val nw = isl[3]
        bush(b, nw.x + 0.2f, nw.z, 0.6f, 0x8ACB59, 76, 0.8f, 1.1f)
    }

    /** Yeux (et leur reflet) et joues roses d'une gelée, tournés vers la vue de départ (sud, d'en haut). */
    private fun jellyFace(b: IB, x: Float, z: Float, r: Float) {
        val cy = IslandWorld.height(x, z) + r * 0.95f * 0.86f
        fun dot(dx: Float, dy: Float, dz: Float, s: Float, flat: Float, c: Int) {
            val n = sqrt(dx * dx + dy * dy + dz * dz); val col = rgb(c)
            b.blob(x + dx / n * r, cy + dy / n * r * 0.95f, z + dz / n * r, r * s, r * s, r * s * flat, 5, 0f, 8, 12) { _, _, _, _ ->
                b.cr = col[0]; b.cg = col[1]; b.cb = col[2]; b.ao = 1f; b.sway = 0f
            }
        }
        b.mat()
        for (s in intArrayOf(-1, 1)) {
            dot(0.33f * s, 0.62f, 0.75f, 0.15f, 0.7f, 0x2B1E33)
            dot(0.33f * s - 0.06f, 0.80f, 0.80f, 0.05f, 0.9f, 0xFFFFFF)
            dot(0.60f * s, 0.36f, 0.80f, 0.13f, 0.4f, 0xFF8FA6)
        }
    }

    internal fun rock(b: IB, x: Float, z: Float, r: Float, color: Int, seed: Int, sy: Float = 0.7f, y: Float = Float.NaN) {
        val id = occ.newId()
        b.owner = id; b.contact = true; b.mat(fuzz = 0.15f)
        val gy = if (y.isNaN()) land(x, z) else y
        val c = rgb(color)
        b.blob(x, gy + r * sy * 0.55f, z, r, r * sy, r * 0.95f, seed, 0.07f, 9, 14, flatBottom = -0.6f) { _, ny, _, nz ->
            val k = 0.9f + 0.14f * nz + 0.06f * ny
            b.cr = c[0] * k; b.cg = c[1] * k; b.cb = c[2] * k; b.ao = 1f
        }
        b.mat()
        occ.sphere(x, gy + r * sy * 0.55f, z, r * 0.85f, id)
    }

    /** Galet de pâte à modeler brillant posé au sol (sphère un peu écrasée). */
    internal fun pebble(b: IB, x: Float, z: Float, r: Float, color: Int, flat: Float = 0.8f, y: Float = Float.NaN) {
        val id = occ.newId()
        b.owner = id; b.contact = true; b.mat()
        val gy = if (y.isNaN()) land(x, z) else y
        b.hex(color); b.ao = 1f
        b.blob(x, gy + r * flat * 0.8f, z, r, r * flat, r, 0, 0f, 8, 12)
        occ.sphere(x, gy + r * flat * 0.8f, z, r * 0.9f, id, 0.7f)
    }

    // ------------------------------------------------------------------ aéroport
    private fun buildAirport(b: IB) {
        // piste : dalle aux bords arrondis
        val id = occ.newId(); b.owner = id; b.contact = true
        val mid = IslandWorld.RW_LEN / 2f
        val cx = IslandWorld.rwX(mid, 0f); val cz = IslandWorld.rwZ(mid, 0f)
        val rot = alignDeg(IslandWorld.RW_DX, IslandWorld.RW_DZ)
        b.push(); b.translate(cx, GRASS + 0.02f, cz); b.rotate(rot, 0f, 1f, 0f)
        b.hex(0x5E626E); b.mat(fuzz = 0.18f)
        b.rbox(mid, 0.04f, IslandWorld.RW_HW, 0.035f, 3)
        b.mat()
        // marquages (dans le repère de la piste : x le long, z en travers)
        val y = 0.042f
        b.hex(0xF6F4EE)
        fun bar(x0: Float, x1: Float, z0: Float, z1: Float) = b.flatQuad((x0 + x1) / 2f, y, (z0 + z1) / 2f, (x1 - x0) / 2f, 0f, 0f, (z1 - z0) / 2f)
        val hw = IslandWorld.RW_HW
        bar(-mid + 0.1f, mid - 0.1f, -hw + 0.07f, -hw + 0.12f); bar(-mid + 0.1f, mid - 0.1f, hw - 0.12f, hw - 0.07f)
        bar(-mid + 0.1f, -mid + 0.15f, -hw + 0.07f, hw - 0.07f); bar(mid - 0.15f, mid - 0.1f, -hw + 0.07f, hw - 0.07f)
        for (end in 0..1) for (k in 0 until 6) {
            val zc = -hw + 0.26f + k * ((2f * hw - 0.52f) / 5f)
            val x0 = if (end == 0) -mid + 0.25f else mid - 0.75f
            bar(x0, x0 + 0.5f, zc - 0.045f, zc + 0.045f)
        }
        var xd = -mid + 0.95f
        while (xd < mid - 1.1f) {
            val along = xd + mid
            if (along < 1.2f || along > 2.35f) bar(xd, xd + 0.3f, -0.03f, 0.03f)
            xd += 0.52f
        }
        b.hex(0xF3C334)
        bar(-mid + 1.15f, -mid + 2.4f, -0.12f, -0.08f); bar(-mid + 1.15f, -mid + 2.4f, 0.08f, 0.12f)
        b.pop()

        // tour de contrôle (sans visage : verrière continue, montants fins)
        val tid = occ.newId(); b.owner = tid; b.contact = true
        val tx = TOWER_X; val tz = TOWER_Z; val gy = IslandWorld.height(tx, tz)
        b.push(); b.translate(tx, gy - 0.02f, tz)
        val ys = floatArrayOf(0f, 0.09f, 0.11f, 0.13f, 0.18f, 1.10f, 1.14f, 1.17f, 1.22f, 1.26f, 1.29f, 1.31f, 1.52f, 1.55f, 1.58f, 1.62f, 1.66f, 1.74f, 1.80f, 1.83f)
        val rs = floatArrayOf(0f, 0.40f, 0.40f, 0.35f, 0.22f, 0.20f, 0.25f, 0.27f, 0.27f, 0.32f, 0.35f, 0.35f, 0.35f, 0.41f, 0.43f, 0.41f, 0.33f, 0.24f, 0.10f, 0f)
        b.lathe(ys, rs, 24) { _, _, yy ->
            when {
                yy < 0.12f -> b.hex(0xC9CED6)
                yy in 1.12f..1.24f -> b.hex(0x9AA3AE)
                yy in 1.30f..1.53f -> b.hex(0x3A7896)
                else -> b.hex(0xF6F5F1)
            }
            b.paint = if (yy in 1.30f..1.53f) GLASS else 0f
            b.ao = 1f
        }
        b.paint = 0f
        b.hex(0xF6F5F1)
        for (k in 0 until 8) {
            val a = k / 8f * TAU
            b.push(); b.translate(cos(a) * 0.352f, 1.415f, sin(a) * 0.352f); b.rotate(alignDeg(cos(a), sin(a)), 0f, 1f, 0f)
            b.rbox(0.012f, 0.11f, 0.022f, 0.01f, 1); b.pop()
        }
        b.hex(0xB8BEC6); b.tube(0f, 1.8f, 0f, 0f, 2.0f, 0f, 0.022f, 0.018f, 8)
        b.pop()
        occ.capsule(tx, gy + 0.1f, tz, tx, gy + 1.7f, tz, 0.3f, tid)

        // mât de la manche à air
        val sid = occ.newId(); b.owner = sid
        val sy0 = IslandWorld.height(SOCK_X, SOCK_Z)
        b.hex(0xC9CED6); b.push(); b.translate(SOCK_X, sy0, SOCK_Z); b.disc(0.13f, 14, 0.015f); b.pop()
        b.hex(0xF6F5F1); b.tube(SOCK_X, sy0, SOCK_Z, SOCK_X, sy0 + SOCK_H, SOCK_Z, 0.03f, 0.024f, 8)
        b.hex(0xE8463C); b.sphere(SOCK_X, sy0 + SOCK_H + 0.02f, SOCK_Z, 0.04f, 6, 8)
        occ.capsule(SOCK_X, sy0, SOCK_Z, SOCK_X, sy0 + SOCK_H, SOCK_Z, 0.03f, sid)
    }

    // ------------------------------------------------------------------ circuit
    private fun buildCircuit(b: IB) {
        val id = occ.newId(); b.owner = id; b.contact = false
        val n = 256
        val c = IslandWorld.circuit; val step = IslandWorld.CIRCUIT_N / n
        val hw = IslandWorld.ROAD_HW
        val offs = floatArrayOf(-hw - 0.06f, -hw - 0.025f, -hw, -hw * 0.5f, 0f, hw * 0.5f, hw, hw + 0.025f, hw + 0.06f)
        val hs = floatArrayOf(GRASS - 0.004f, IslandWorld.ROAD_Y - 0.014f, IslandWorld.ROAD_Y, IslandWorld.ROAD_Y, IslandWorld.ROAD_Y, IslandWorld.ROAD_Y, IslandWorld.ROAD_Y, IslandWorld.ROAD_Y - 0.014f, GRASS - 0.004f)
        val rows = n + 1; val cols = offs.size
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        val asph = rgb(0x5B5F6B)
        for (i in 0 until rows) {
            val s = (i % n) * step
            val x = c[s * 4]; val z = c[s * 4 + 1]; val tx = c[s * 4 + 2]; val tz = c[s * 4 + 3]
            val nx = -tz; val nz = tx
            for (j in 0 until cols) {
                val q = i * cols + j
                p[q * 3] = x + nx * offs[j]; p[q * 3 + 1] = hs[j]; p[q * 3 + 2] = z + nz * offs[j]
                ref[q * 3 + 1] = 1f
                val o = q * 7
                at[o] = asph[0]; at[o + 1] = asph[1]; at[o + 2] = asph[2]; at[o + 3] = 1f; at[o + 4] = 0.2f
            }
        }
        b.grid(rows, cols, p, ref, at, false)
        // pointillés blancs le long des deux bords
        b.hex(0xF6F4EE); b.mat()
        val y = IslandWorld.ROAD_Y + 0.004f
        val tmp = FloatArray(4)
        var s = 0f
        while (s < IslandWorld.circuitLen - 0.1f) {
            IslandWorld.circuitAt(s + 0.07f, tmp)
            val tx = tmp[2]; val tz = tmp[3]; val nx = -tz; val nz = tx
            for (side in -1..1 step 2) {
                val o = side * (hw - 0.075f)
                b.flatQuad(tmp[0] + nx * o, y, tmp[1] + nz * o, tx * 0.075f, tz * 0.075f, nx * 0.028f, nz * 0.028f)
            }
            s += 0.3f
        }
        // ligne de départ en damier
        IslandWorld.circuitAt(START_S, tmp)
        run {
            val tx = tmp[2]; val tz = tmp[3]; val nx = -tz; val nz = tx
            val cell = (2f * hw) / 8f
            for (r in 0..1) for (k in 0 until 8) {
                if ((r + k) % 2 == 1) continue
                val o = -hw + cell * (k + 0.5f); val a = (r - 0.5f) * cell
                b.flatQuad(tmp[0] + nx * o + tx * a, y + 0.001f, tmp[1] + nz * o + tz * a, tx * cell * 0.5f, tz * cell * 0.5f, nx * cell * 0.5f, nz * cell * 0.5f)
            }
        }
        // aire rayée au milieu de la boucle
        val gx = wx(598f); val gz = wz(372f)
        val gid = occ.newId(); b.owner = gid; b.contact = true
        b.push(); b.translate(gx, GRASS + 0.012f, gz); b.rotate(-28f, 0f, 1f, 0f)
        b.hex(0x5B5F6B); b.mat(fuzz = 0.2f); b.rbox(0.5f, 0.022f, 0.3f, 0.02f, 2); b.mat()
        b.hex(0xF6F4EE)
        for (k in 0 until 5) b.flatQuad(-0.36f + k * 0.18f, 0.0235f, 0f, 0.045f, 0f, 0f, 0.22f)
        b.hex(0xE8553F); b.flatQuad(0.42f, 0.0235f, 0f, 0.03f, 0f, 0f, 0.22f)
        b.pop()
        // petites piles de pneus aux virages
        for ((px, pz) in arrayOf(wx(690f) to wz(410f), wx(505f) to wz(345f))) {
            val tid = occ.newId(); b.owner = tid; b.contact = true
            for (k in 0 until 3) { b.hex(if (k == 1) 0xE8463C else 0x3A3D44); b.push(); b.translate(px, GRASS + 0.03f + k * 0.055f, pz)
                b.lathe(floatArrayOf(-0.027f, -0.03f, 0.03f, 0.027f), floatArrayOf(0.07f, 0.1f, 0.1f, 0.07f), 14); b.pop() }
            occ.capsule(px, GRASS, pz, px, GRASS + 0.16f, pz, 0.1f, tid)
        }
    }

    // ------------------------------------------------------------------ observatoire (socle ; la coupole tourne)
    private fun buildObservatory(b: IB) {
        val id = occ.newId(); b.owner = id; b.contact = true
        val x = IslandWorld.HILL_X; val z = IslandWorld.HILL_Z; val y = DOME_Y
        b.push(); b.translate(x, y, z); b.scale(OBS_S, OBS_S, OBS_S)
        val ys = floatArrayOf(-0.08f, 0f, 0.02f, 0.05f, DOME_BASE_H - 0.03f, DOME_BASE_H, DOME_BASE_H + 0.02f)
        val rs = floatArrayOf(0.53f, 0.53f, 0.55f, 0.52f, 0.52f, 0.5f, 0f)
        b.lathe(ys, rs, 32) { _, _, yy -> if (yy < 0.03f) b.hex(0xDDE2E8) else b.hex(0xF7F7F4); b.ao = 1f }
        // hublots (six, régulièrement espacés : pas de paire de « yeux »)
        for (k in 0 until 6) {
            val a = (k / 6f) * TAU + 0.35f
            b.push(); b.rotate(alignDeg(cos(a), sin(a)), 0f, 1f, 0f); b.translate(0.515f, 0.2f, 0f)
            b.hex(0xE4E8EE); b.scale(0.35f, 1f, 1f); b.sphere(0f, 0f, 0f, 0.085f, 6, 12)
            b.pop()
            b.push(); b.rotate(alignDeg(cos(a), sin(a)), 0f, 1f, 0f); b.translate(0.53f, 0.2f, 0f)
            b.hex(0x3E93D6); b.scale(0.3f, 1f, 1f); b.paint = GLASS; b.sphere(0f, 0f, 0f, 0.06f, 6, 12); b.paint = 0f
            b.pop()
        }
        // porte arrondie côté caméra
        b.push(); b.rotate(alignDeg(0.5f, 0.86f), 0f, 1f, 0f); b.translate(0.5f, 0.15f, 0f)
        b.hex(0x8FA0B4); b.rbox(0.04f, 0.15f, 0.11f, 0.035f, 2); b.pop()
        b.pop()
        occ.capsule(x, y, z, x, y + (DOME_BASE_H + 0.35f) * OBS_S, z, 0.55f * OBS_S, id)
    }

    // ------------------------------------------------------------------ jardin zen (rochers, buissons taillés)
    private fun buildGarden(b: IB) {
        val zx = IslandWorld.ZEN_X; val zz = IslandWorld.ZEN_Z; val sy = GRASS + 0.016f
        rock(b, zx + 0.05f, zz - 0.12f, 0.24f, 0x5C524D, 11, 1.25f, sy)
        rock(b, zx - 0.45f, zz + 0.3f, 0.15f, 0x635852, 12, 0.85f, sy)
        val n = 13
        for (k in 0 until n) {
            val a = k.toFloat() / n * TAU + 0.15f
            val rr = IslandWorld.ZEN_R + 0.36f + 0.06f * sin(k * 2.3f)
            val r = 0.36f + 0.07f * hash01(k, 3)
            val col = if (k % 3 == 0) 0x4E9C3C else if (k % 3 == 1) 0x58A845 else 0x4A9538
            bush(b, zx + cos(a) * rr, zz + sin(a) * rr * 0.95f, r, col, 30 + k)
        }
    }

    private fun buildLagoonProps(b: IB) {
        // (le lagon n'a pas de décor fixe : ses bulles sont animées)
        b.owner = 0
    }

    // ------------------------------------------------------------------ port (ponton en L)
    private fun pierSeg(b: IB, x0: Float, z0: Float, x1: Float, z1: Float, hw: Float, y: Float, seed: Int) {
        val dx = x1 - x0; val dz = z1 - z0; val len = sqrt(dx * dx + dz * dz)
        val ux = dx / len; val uz = dz / len
        val rot = alignDeg(ux, uz)
        // longerons
        b.hex(0x9A6034)
        for (side in -1..1 step 2) {
            b.push(); b.translate((x0 + x1) / 2f + uz * -side * (hw - 0.06f), y - 0.045f, (z0 + z1) / 2f - ux * -side * (hw - 0.06f))
            b.rotate(rot, 0f, 1f, 0f); b.rbox(len / 2f, 0.03f, 0.035f, 0.015f, 1); b.pop()
        }
        // planches
        val cnt = (len / 0.15f).toInt()
        for (k in 0 until cnt) {
            val t = (k + 0.5f) / cnt * len
            val px = x0 + ux * t; val pz = z0 + uz * t
            val v = hash01(k, seed)
            b.hex(if (v < 0.33f) 0xD3965E else if (v < 0.66f) 0xC88A52 else 0xDCA169)
            b.push(); b.translate(px, y, pz); b.rotate(rot + (v - 0.5f) * 3f, 0f, 1f, 0f)
            b.rbox(0.062f, 0.018f, hw, 0.014f, 2); b.pop()
        }
    }

    private fun post(b: IB, x: Float, z: Float, top: Float) {
        b.hex(0xA8693F); b.tube(x, -0.45f, z, x, top, z, 0.055f, 0.055f, 10, false)
        // (le capuchon blanc est une petite lanterne : il s'allume le soir)
        b.hex(0xF6F4EE); b.paint = GLASS; b.push(); b.translate(x, top, z); b.lathe(floatArrayOf(-0.01f, 0.03f, 0.06f, 0.075f), floatArrayOf(0.06f, 0.062f, 0.045f, 0f), 10); b.pop(); b.paint = 0f
    }

    private fun buildPort(b: IB) {
        val id = occ.newId(); b.owner = id; b.contact = true
        val y = 0.42f
        val ax = -1.35f; val az = 4.95f; val bx = -2.12f; val bz = 6.2f
        val cx = -0.95f; val cz = 5.05f; val dx = 0.55f; val dz = 6.25f
        pierSeg(b, ax, az, bx, bz, 0.22f, y, 3)
        pierSeg(b, cx, cz, dx, dz, 0.24f, y, 5)
        b.mat()
        for ((px, _, pz) in CAPS) {
            post(b, px, pz, y + 0.1f)
            occ.capsule(px, 0f, pz, px, y + 0.15f, pz, 0.06f, id)
        }
        // planches : ombre portée (capsules le long des deux segments)
        occ.capsule(ax, y, az, bx, y, bz, 0.12f, id, 0.4f)
        occ.capsule(cx, y, cz, dx, y, dz, 0.13f, id, 0.4f)
    }

    // ------------------------------------------------------------------ phare (rayé, sans fenêtres en visage)
    private fun buildLighthouse(b: IB) {
        val id = occ.newId(); b.owner = id; b.contact = true
        val x = IslandWorld.LH_X; val z = IslandWorld.LH_Z
        val gy = IslandWorld.ISLETS[0].h - 0.02f
        b.push(); b.translate(x, gy, z)
        val h = 2.15f
        val ys0 = floatArrayOf(-0.05f, 0f, 0.05f, 0.12f, h * 0.25f, h * 0.5f, h * 0.75f, h - 0.04f, h)
        val rs0 = floatArrayOf(0.45f, 0.46f, 0.44f, 0.4f, 0.37f, 0.34f, 0.31f, 0.29f, 0.29f)
        // rayures nettes : deux anneaux très proches à chaque changement de couleur
        val yl = ArrayList<Float>(); for (y in ys0) yl.add(y)
        var bnd = 0.56f
        while (bnd < h - 0.1f) { yl.add(bnd - 0.004f); yl.add(bnd + 0.004f); bnd += 0.46f }
        yl.sort()
        val ys = yl.toFloatArray()
        val rs = FloatArray(ys.size) { i ->
            val y = ys[i]; var k = 0
            while (k < ys0.size - 2 && ys0[k + 1] < y) k++
            val f = ((y - ys0[k]) / (ys0[k + 1] - ys0[k])).coerceIn(0f, 1f)
            rs0[k] + (rs0[k + 1] - rs0[k]) * f
        }
        b.lathe(ys, rs, 28) { _, _, yy ->
            val band = ((yy - 0.1f) / 0.46f).toInt()
            if (yy < 0.1f) b.hex(0xE9EDF1) else if (band % 2 == 1) b.hex(0xE6413A) else b.hex(0xF7F6F2)
            b.ao = 1f
        }
        // porte
        b.push(); b.rotate(alignDeg(-0.3f, 0.95f), 0f, 1f, 0f); b.translate(0.405f, 0.24f, 0f); b.rotate(-4f, 0f, 0f, 1f)
        b.hex(0x5C3A2E); b.rbox(0.04f, 0.16f, 0.1f, 0.04f, 2); b.pop()
        // deux petites fenêtres au cadre blanc, l'une au-dessus de l'autre, dans les bandes rouges
        for (k in 0..1) {
            b.push(); b.rotate(LH_WIN_DEG, 0f, 1f, 0f); b.translate(LH_WIN_R[k], LH_WIN_Y[k], 0f); b.rotate(-3f, 0f, 0f, 1f)
            b.hex(0xDCE1E6); b.rbox(0.02f, 0.1f, 0.066f, 0.02f, 2)
            b.translate(0.012f, 0f, 0f); b.hex(0x4C7F9C); b.paint = GLASS; b.rbox(0.02f, 0.078f, 0.046f, 0.02f, 2); b.paint = 0f
            b.pop()
        }
        // balcon, garde-corps, lanterne, toit
        b.push(); b.translate(0f, h, 0f)
        b.hex(0xB83A33); b.lathe(floatArrayOf(-0.04f, 0f, 0.035f, 0.05f), floatArrayOf(0.3f, 0.46f, 0.46f, 0f), 28)
        b.hex(0xF7F6F2)
        for (k in 0 until 14) { val a = k / 14f * TAU; b.tube(cos(a) * 0.43f, 0.04f, sin(a) * 0.43f, cos(a) * 0.43f, 0.18f, sin(a) * 0.43f, 0.012f, 0.012f, 5, false) }
        b.lathe(floatArrayOf(0.17f, 0.18f, 0.2f, 0.21f), floatArrayOf(0.42f, 0.445f, 0.445f, 0.42f), 28)
        b.hex(0x2E3440)
        for (k in 0 until 6) { val a = k / 6f * TAU; b.tube(cos(a) * 0.205f, 0.04f, sin(a) * 0.205f, cos(a) * 0.205f, 0.38f, sin(a) * 0.205f, 0.016f, 0.016f, 5, false) }
        b.hex(0xE6413A)
        b.lathe(floatArrayOf(0.36f, 0.38f, 0.42f, 0.5f, 0.58f, 0.64f, 0.66f), floatArrayOf(0f, 0.29f, 0.3f, 0.25f, 0.14f, 0.05f, 0f), 24)
        b.hex(0xF7F6F2); b.sphere(0f, 0.7f, 0f, 0.05f, 6, 8)
        b.pop()
        b.pop()
        occ.capsule(x, gy, z, x, gy + h + 0.6f, z, 0.38f, id)
        // rochers et petites plantes de l'îlot
        val rr = floatArrayOf(0.38f, 0.3f, 0.34f, 0.26f, 0.3f)
        for (k in 0 until 5) {
            val a = 0.6f + k * 1.25f
            val d = 0.62f + 0.12f * hash01(k, 7)
            rock(b, x + cos(a) * d, z + sin(a) * d * 0.9f, rr[k], if (k % 2 == 0) 0xF2C08E else 0xEDB37E, 90 + k, 0.72f)
        }
        for (k in 0 until 3) {
            val a = 1.2f + k * 2.1f
            leafTuft(b, x + cos(a) * 0.55f, z + sin(a) * 0.5f, 0.22f, 0x5DB548, 3 + k)
        }
    }

    /** Petite touffe de feuilles rondes (plantes de l'îlot, trèfles du gazon). */
    private fun leafTuft(b: IB, x: Float, z: Float, s: Float, color: Int, seed: Int) {
        val id = occ.newId(); b.owner = id; b.contact = true
        val gy = IslandWorld.height(x, z)
        val c = rgb(color)
        for (k in 0 until 5) {
            val a = k / 5f * TAU + seed
            b.push(); b.translate(x, gy, z); b.rotate(Math.toDegrees(a.toDouble()).toFloat(), 0f, 1f, 0f); b.rotate(-35f - 15f * hash01(k, seed), 0f, 0f, 1f)
            val k2 = 0.9f + 0.2f * hash01(k + 5, seed)
            b.col(c[0] * k2, c[1] * k2, c[2] * k2); b.mat(sway = 0.4f)
            b.blob(s * 0.55f, 0f, 0f, s * 0.5f, s * 0.08f, s * 0.3f, 0, 0f, 5, 10)
            b.pop()
        }
        b.mat()
    }

    // ------------------------------------------------------------------ décor
    internal fun palm(b: IB, x: Float, z: Float, h: Float, leanX: Float, leanZ: Float, seed: Int) {
        val tid = occ.newId(); b.owner = tid; b.contact = true
        val gy = land(x, z) - 0.02f
        val segs = 8
        val rnd = Random(seed)
        fun cxAt(t: Float) = x + leanX * t * t * h
        fun czAt(t: Float) = z + leanZ * t * t * h
        for (sI in 0 until segs) {
            val t0 = sI.toFloat() / segs; val t1 = (sI + 1f) / segs
            val r0 = 0.15f - 0.05f * t0; val r1 = 0.15f - 0.05f * t1
            val k = if (sI % 2 == 0) 1f else 0.9f
            b.hex(0x9A6440, k)
            // segment renflé : anneaux le long de la courbe
            val rows = 5; val cols = 13
            val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
            for (i in 0 until rows) {
                val u = i / (rows - 1f); val t = t0 + (t1 - t0) * u
                val r = mixf(r0, r1, u) * (0.86f + 0.2f * sin(u * PI.toFloat()))
                val cx = cxAt(t); val cz = czAt(t); val cy = gy + t * h
                for (j in 0 until cols) {
                    val a = j / (cols - 1f) * TAU
                    val q = i * cols + j
                    p[q * 3] = cx + cos(a) * r; p[q * 3 + 1] = cy; p[q * 3 + 2] = cz + sin(a) * r
                    ref[q * 3] = cos(a); ref[q * 3 + 2] = sin(a)
                    val o = q * 7; val kk = k * (0.92f + 0.1f * u)
                    at[o] = 0.60f * kk; at[o + 1] = 0.39f * kk; at[o + 2] = 0.25f * kk; at[o + 3] = 1f; at[o + 4] = 0.25f; at[o + 5] = 0.25f * t * t
                }
            }
            b.grid(rows, cols, p, ref, at, true)
        }
        occ.capsule(x, gy, z, cxAt(0.95f), gy + h * 0.95f, czAt(0.95f), 0.13f, tid)
        // couronne
        val cid = occ.newId(); b.owner = cid
        val tx = cxAt(1f); val ty = gy + h; val tz = czAt(1f)
        b.hex(0x7A4A2E); b.mat(sway = 0.25f)
        for (k in 0 until 3) { val a = k * 2.1f + seed; b.sphere(tx + cos(a) * 0.09f, ty - 0.07f, tz + sin(a) * 0.09f, 0.075f, 6, 10) }
        val fronds = 8
        for (f in 0 until fronds) {
            val a = f.toFloat() / fronds * TAU + rnd.nextFloat() * 0.3f
            val len = 1.0f + rnd.nextFloat() * 0.25f
            val wid = 0.2f + rnd.nextFloat() * 0.04f
            val lift = 0.35f + rnd.nextFloat() * 0.25f
            frond(b, tx, ty, tz, a, len, wid, lift, 0.25f)
            val ex = tx + cos(a) * len * 0.8f; val ez = tz + sin(a) * len * 0.8f
            occ.capsule(tx, ty, tz, ex, ty + len * (lift * 0.8f - 0.55f), ez, 0.11f, cid, 0.5f)
        }
        b.mat()
    }

    /** Palme : feuille longue arquée puis retombante, pliée en V le long de la nervure, folioles suggérées par des crans. */
    private fun frond(b: IB, x: Float, y: Float, z: Float, a: Float, len: Float, wid: Float, lift: Float, swayBase: Float) {
        val rows = 11; val cols = 7
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        val dx = cos(a); val dz = sin(a); val px = -dz; val pz = dx
        val c0 = rgb(0x4FA53A); val c1 = rgb(0x8BD65A)
        for (i in 0 until rows) {
            val t = i / (rows - 1f)
            val dist = len * t
            val hy = len * (lift * t - 0.62f * t * t)
            val w = wid * sin(PI.toFloat() * t.pow(0.7f)).coerceAtLeast(0f) * (1f + 0.15f * sin(t * 40f))
            for (j in 0 until cols) {
                val s = j / (cols - 1f) * 2f - 1f
                val q = i * cols + j
                val fold = abs(s) * w * 0.55f
                p[q * 3] = x + dx * dist + px * s * w; p[q * 3 + 1] = y + hy + fold - abs(s) * abs(s) * w * 0.15f; p[q * 3 + 2] = z + dz * dist + pz * s * w
                ref[q * 3 + 1] = 1f
                val o = q * 7
                val k = mixf(0.85f, 1.05f, t) * (if (abs(s) < 0.2f) 1.08f else 1f)
                at[o] = mixf(c0[0], c1[0], t) * k; at[o + 1] = mixf(c0[1], c1[1], t) * k; at[o + 2] = mixf(c0[2], c1[2], t) * k
                at[o + 3] = 1f; at[o + 4] = 0.2f; at[o + 5] = swayBase + 0.9f * t
            }
        }
        b.grid(rows, cols, p, ref, at, false)
    }

    internal fun roundTree(b: IB, x: Float, z: Float, r: Float, color: Int, seed: Int) {
        val tid = occ.newId(); b.owner = tid; b.contact = true
        val gy = land(x, z)
        b.hex(0x9A6440); b.tube(x, gy - 0.02f, z, x, gy + r * 0.9f, z, 0.08f, 0.06f, 10, false)
        occ.capsule(x, gy, z, x, gy + r, z, 0.08f, tid)
        bush(b, x, z, r, color, seed, 0.95f, 1.3f, gy + r * 0.55f, 0.2f)
    }

    private fun buildDecor(b: IB, palmB: Array<IB>, treeB: Array<IB>, spyB: IB, stumpB: IB, pebB: Array<IB>) {
        for (k in IslandFun.PALMS.indices) { val q = IslandFun.PALMS[k]; palm(palmB[k], q[0], q[1], q[2], q[3], q[4], q[5].toInt()) }
        // gros arbres ronds du nord
        for (k in IslandFun.TREES.indices) { val q = IslandFun.TREES[k]; roundTree(treeB[k], q[0], q[1], q[2], IslandFun.TREE_COL[k], IslandFun.TREE_SEED[k]) }
        // rangée de petits buissons du nord-ouest
        for (k in 0 until 6) {
            val x = -2.45f + k * 0.27f + 0.05f * sin(k * 2f); val z = -5.72f + 0.16f * ((k % 2) - 0.5f) + 0.05f * k
            bush(b, x, z, 0.17f + 0.03f * hash01(k, 9), if (k % 2 == 0) 0x5DAE44 else 0x6BBA4C, 50 + k, 0.95f, 1.3f)
        }
        bush(b, 2.2f, -5.85f, 0.2f, 0x5DAE44, 61); bush(b, 2.45f, -5.95f, 0.17f, 0x6BBA4C, 62)
        // souche orange (perchoir du goéland) et longue-vue du nord
        run {
            val id = occ.newId(); stumpB.owner = id; stumpB.contact = true
            val x = IslandFun.STUMP_X; val z = IslandFun.STUMP_Z; val gy = IslandWorld.height(x, z)
            stumpB.push(); stumpB.translate(x, gy - 0.02f, z); stumpB.hex(0xEE9A5E); stumpB.mat(fuzz = 0.25f)
            stumpB.lathe(floatArrayOf(0f, 0.2f, 0.25f, 0.27f, 0.28f), floatArrayOf(0.3f, 0.3f, 0.28f, 0.22f, 0f), 24); stumpB.mat(); stumpB.pop()
            occ.capsule(x, gy, z, x, gy + 0.25f, z, 0.3f, id)
        }
        run {
            val id = occ.newId(); b.owner = id; b.contact = true
            val x = IslandFun.SPY_X; val z = IslandFun.SPY_Z; val gy = IslandWorld.height(x, z)
            b.hex(0x4A4F59); b.tube(x, gy, z, x, gy + 0.36f, z, 0.035f, 0.03f, 8, false)
            b.push(); b.translate(x, gy, z); b.disc(0.12f, 12, 0.01f); b.pop()
            // la lunette elle-même tourne sur son pied (maillage à part)
            spyB.owner = id; spyB.contact = true
            spyB.hex(0xF4F4F1); spyB.tube(x - 0.28f, gy + 0.32f, z - 0.05f, x + 0.22f, gy + 0.5f, z + 0.04f, 0.09f, 0.075f, 14)
            spyB.hex(0x3D4450); spyB.tube(x - 0.31f, gy + 0.31f, z - 0.055f, x - 0.27f, gy + 0.325f, z - 0.048f, 0.098f, 0.098f, 14, false)
            spyB.hex(0x6FB8E8); spyB.push(); spyB.translate(x + 0.238f, gy + 0.506f, z + 0.043f); spyB.rotate(-70f, 0f, 0f, 1f); spyB.disc(0.052f, 12, 0.002f); spyB.pop()
            occ.capsule(x - 0.28f, gy + 0.32f, z - 0.05f, x + 0.22f, gy + 0.5f, z + 0.04f, 0.09f, id)
            occ.capsule(x, gy, z, x, gy + 0.36f, z, 0.035f, id)
        }
        // galets de pâte à modeler (positions de l'illustration) ; certains sautent au toucher (maillage à part)
        val pebbles = IslandFun.PEBBLES
        val pcol = IslandFun.PEBBLE_COL
        for (k in pebbles.indices) {
            val ti = IslandFun.TAP_PEBBLES.indexOf(k)
            pebble(if (ti >= 0) pebB[ti] else b, wx(pebbles[k][0]), wz(pebbles[k][1]), pebbles[k][2] * 1.3f, pcol[k])
        }
        // galets plats orange et billes vertes incrustés dans la colline
        val hx = IslandWorld.HILL_X; val hz = IslandWorld.HILL_Z
        val hp = arrayOf(floatArrayOf(-2.4f, 1.05f, 0.17f, 0f), floatArrayOf(-1.75f, 1.25f, 0.14f, 0f), floatArrayOf(2.9f, 0.95f, 0.17f, 0f), floatArrayOf(-0.35f, 1.2f, 0.16f, 0f),
            floatArrayOf(2.05f, 1.05f, 0.15f, 0f), floatArrayOf(-0.75f, 1.32f, 0.13f, 0f), floatArrayOf(1.8f, 1.15f, 0.12f, 1f), floatArrayOf(-1.2f, 0.85f, 0.1f, 1f), floatArrayOf(1.45f, 0.75f, 0.09f, 2f))
        for (q in hp) {
            val a = q[0]; val d = q[1]
            val x = hx + cos(a) * d; val z = hz + sin(a) * d
            val gy = IslandWorld.height(x, z)
            val id = occ.newId(); b.owner = id; b.contact = false
            if (q[3] == 0f) {
                // galet plat posé sur la pente
                val eps = 0.05f
                val gx = (IslandWorld.height(x + eps, z) - IslandWorld.height(x - eps, z)) / (2 * eps)
                val gz = (IslandWorld.height(x, z + eps) - IslandWorld.height(x, z - eps)) / (2 * eps)
                b.push(); b.translate(x, gy, z)
                val tilt = Math.toDegrees(atan2(sqrt(gx * gx + gz * gz).toDouble(), 1.0)).toFloat()
                if (tilt > 0.5f) b.rotate(tilt, gz, 0f, -gx)
                b.rotate(Math.toDegrees(a.toDouble()).toFloat(), 0f, 1f, 0f)
                b.hex(0xE98A57); b.mat(fuzz = 0.2f)
                b.blob(0f, 0.01f, 0f, q[2] * 1.25f, q[2] * 0.42f, q[2], 0, 0f, 8, 14)
                b.mat(); b.pop()
            } else {
                b.hex(if (q[3] == 1f) 0x58B04A else 0x6B6E78); b.contact = true
                b.sphere(x, gy + q[2] * 0.7f, z, q[2], 8, 12)
            }
            occ.sphere(x, gy + 0.03f, z, q[2] * 0.6f, id, 0.5f)
        }
        // touffes de trèfles
        leafTuft(b, wx(242f), wz(530f), 0.13f, 0x58B04A, 1)
        leafTuft(b, wx(372f), wz(848f), 0.13f, 0x58B04A, 2)
        leafTuft(b, wx(600f), wz(925f), 0.12f, 0x58B04A, 3)
        leafTuft(b, wx(690f), wz(560f), 0.12f, 0x58B04A, 4)
        // buissons isolés
        bush(b, wx(30f), wz(840f), 0.26f, 0x5DAE44, 81)
        bush(b, wx(808f), wz(760f), 0.22f, 0x6BBA4C, 82)
        bush(b, wx(560f), wz(915f), 0.2f, 0x5DAE44, 83)
        bush(b, wx(255f), wz(985f) - 0.5f, 0.18f, 0x6BBA4C, 84)
    }

    // ------------------------------------------------------------------ pièces animées (repère local : x vers l'avant, y en haut)
    private fun buildCar(): IMesh {
        val b = IB()
        b.paint = 1f; b.hex(0xFFFFFF)
        b.push(); b.translate(0f, 0.105f, 0f); b.rbox(0.24f, 0.06f, 0.128f, 0.05f, 3); b.pop()
        b.push(); b.translate(-0.03f, 0.262f, 0f); b.rbox(0.105f, 0.018f, 0.098f, 0.016f, 2); b.pop()
        b.paint = 0f
        b.hex(0x2F3A48); b.push(); b.translate(-0.02f, 0.205f, 0f); b.rbox(0.135f, 0.05f, 0.112f, 0.04f, 2); b.pop()
        // bande blanche de course sur le capot (pas de phares : aucune « tête »)
        b.hex(0xF6F4EE); b.push(); b.translate(0.12f, 0.166f, 0f); b.rbox(0.1f, 0.003f, 0.03f, 0.003f, 1); b.pop()
        b.hex(0xDDE1E6)
        b.push(); b.translate(0.245f, 0.075f, 0f); b.rbox(0.02f, 0.025f, 0.115f, 0.018f, 2); b.pop()
        b.push(); b.translate(-0.245f, 0.075f, 0f); b.rbox(0.02f, 0.025f, 0.115f, 0.018f, 2); b.pop()
        for (wxs in floatArrayOf(-0.15f, 0.15f)) for (side in -1..1 step 2) {
            val z = side * 0.122f
            b.hex(0x2B2D33); b.tube(wxs, 0.065f, z - 0.028f * side, wxs, 0.065f, z + 0.028f * side, 0.066f, 0.066f, 14, false)
            b.push(); b.translate(wxs, 0.065f, z + 0.028f * side); b.rotate(if (side > 0) 90f else -90f, 1f, 0f, 0f)
            b.disc(0.066f, 14); b.hex(0xC8CDD4); b.disc(0.032f, 10, 0.002f); b.pop()
        }
        return b.build()
    }

    private fun buildPlane(): IMesh {
        val b = IB()
        // fuselage : révolution autour de y, couchée sur l'axe x
        b.push(); b.rotate(-90f, 0f, 0f, 1f)
        val ys = floatArrayOf(-0.6f, -0.56f, -0.42f, -0.34f, -0.33f, -0.25f, -0.24f, -0.05f, 0.15f, 0.3f, 0.4f, 0.45f, 0.47f)
        val rs = floatArrayOf(0f, 0.035f, 0.07f, 0.084f, 0.086f, 0.1f, 0.101f, 0.125f, 0.13f, 0.125f, 0.11f, 0.085f, 0f)
        b.lathe(ys, rs, 20) { _, _, y -> if (y in -0.335f..-0.245f) b.hex(0xF6F4EE) else b.hex(0xE53935) }
        b.pop()
        // ailes (bouts blancs), stabilisateurs, dérive
        b.hex(0xE53935)
        b.push(); b.translate(0.08f, -0.04f, 0f); b.rbox(0.13f, 0.022f, 0.5f, 0.02f, 2); b.pop()
        b.hex(0xF6F4EE)
        for (side in -1..1 step 2) { b.push(); b.translate(0.08f, -0.04f, side * 0.555f); b.rbox(0.128f, 0.021f, 0.065f, 0.02f, 2); b.pop() }
        b.hex(0xE53935)
        b.push(); b.translate(-0.5f, 0.02f, 0f); b.rbox(0.07f, 0.014f, 0.21f, 0.013f, 2); b.pop()
        b.push(); b.translate(-0.5f, 0.13f, 0f); b.rotate(-12f, 0f, 0f, 1f); b.rbox(0.085f, 0.12f, 0.016f, 0.015f, 2); b.pop()
        // verrière
        b.hex(0x9ED6EE); b.blob(0.1f, 0.1f, 0f, 0.15f, 0.085f, 0.085f, 0, 0f, 8, 14)
        // train d'atterrissage
        for (side in -1..1 step 2) {
            b.hex(0x9AA0AA); b.tube(0.12f, -0.06f, side * 0.16f, 0.13f, -0.15f, side * 0.17f, 0.012f, 0.012f, 6, false)
            b.hex(0x2B2D33); b.tube(0.13f, -0.16f, side * 0.17f - 0.02f, 0.13f, -0.16f, side * 0.17f + 0.02f, 0.045f, 0.045f, 12)
        }
        b.hex(0x2B2D33); b.sphere(-0.5f, -0.06f, 0f, 0.025f, 6, 8)
        // numéro remplacé par deux bandes blanches sur les ailes
        b.hex(0xF6F4EE)
        for (side in -1..1 step 2) b.flatQuad(0.08f, -0.017f, side * 0.33f, 0.09f, 0f, 0f, 0.02f)
        return b.build()
    }

    private fun buildProp(): IMesh {
        val b = IB()
        b.hex(0xF6F4EE)
        b.push(); b.rotate(-90f, 0f, 0f, 1f)
        b.lathe(floatArrayOf(0f, 0.02f, 0.06f, 0.09f), floatArrayOf(0.075f, 0.075f, 0.05f, 0f), 14)
        b.pop()
        for (k in 0..1) {
            b.push(); b.rotate(k * 180f, 1f, 0f, 0f); b.translate(0.02f, 0.13f, 0f); b.rotate(14f, 0f, 1f, 0f)
            b.rbox(0.008f, 0.12f, 0.03f, 0.007f, 1) { _, y, _ -> if (y > 0.09f) b.hex(0xF6F4EE) else b.hex(0x5A3A30) }
            b.pop()
        }
        return b.build()
    }

    private fun buildSock(): IMesh {
        val b = IB()
        b.push(); b.rotate(-90f, 0f, 0f, 1f)   // révolution couchée : la manche part vers +x
        val n = 9
        val ys = FloatArray(n) { it / (n - 1f) * 0.46f }
        val rs = FloatArray(n) { 0.075f - 0.03f * it / (n - 1f) }
        b.lathe(ys, rs, 14) { _, v, _ ->
            if (((v * 5f).toInt()) % 2 == 0) b.hex(0xE8463C) else b.hex(0xF6F4EE)
            b.sway = v * v; b.ao = 1f
        }
        b.sway = 0f
        b.pop()
        b.hex(0xB8BEC6); b.tube(0f, 0f, -0.08f, 0f, 0f, 0.08f, 0.012f, 0.012f, 6)
        return b.build()
    }

    /** Coupole (repère : centre de la base, y en haut) : demi-sphère blanche, nervures, fente sombre vers +x. */
    private fun buildDome(): IMesh {
        val b = IB()
        val r = 0.56f
        val n = 10
        val ys = FloatArray(n + 2); val rs = FloatArray(n + 2)
        ys[0] = 0f; rs[0] = r * 1.02f
        for (k in 0..n) { val a = PI.toFloat() / 2f * k / n; ys[k + 1] = 0.02f + sin(a) * r; rs[k + 1] = cos(a) * r }
        b.hex(0xF8F8F6)
        b.lathe(ys, rs, 36)
        // anneau de base
        b.hex(0xC5CBD3); b.lathe(floatArrayOf(-0.01f, 0.01f, 0.04f, 0.05f), floatArrayOf(r * 1.04f, r * 1.06f, r * 1.06f, r * 1.0f), 36)
        // nervures (méridiens)
        b.hex(0xE2E6EB)
        for (m in 0 until 8) {
            val az = m / 8f * TAU + PI.toFloat() / 8f
            var px = 0f; var py = 0f; var pz = 0f
            for (k in 0..8) {
                val el = PI.toFloat() / 2f * k / 8f * 0.96f
                val x = cos(az) * cos(el) * (r + 0.006f); val y = 0.02f + sin(el) * (r + 0.006f); val z = sin(az) * cos(el) * (r + 0.006f)
                if (k > 0) b.tube(px, py, pz, x, y, z, 0.012f, 0.012f, 5, false)
                px = x; py = y; pz = z
            }
        }
        // fente d'observation : bande sombre posée sur la coupole, du bord jusqu'au-delà du sommet
        val rows = 14; val cols = 2
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3)
        for (i in 0 until rows) {
            val el = (i / (rows - 1f)) * (PI.toFloat() * 0.62f)
            for (j in 0 until cols) {
                val w = if (j == 0) -0.085f else 0.085f
                val rr = r + 0.008f
                val q = i * cols + j
                p[q * 3] = cos(el) * rr; p[q * 3 + 1] = 0.02f + sin(el) * rr; p[q * 3 + 2] = w
                ref[q * 3] = cos(el); ref[q * 3 + 1] = sin(el)
            }
        }
        b.hex(0x38404E); b.paint = GLASS; b.grid(rows, cols, p, ref, null, false); b.paint = 0f
        b.hex(0xF8F8F6); b.sphere(0f, 0.02f + r + 0.01f, 0f, 0.05f, 6, 10)
        return b.build()
    }

    private fun buildScope(): IMesh {
        val b = IB()
        b.hex(0xDCE1E8); b.tube(-0.12f, 0f, 0f, 0.5f, 0f, 0f, 0.065f, 0.055f, 14)
        b.hex(0x3D4450); b.tube(0.47f, 0f, 0f, 0.53f, 0f, 0f, 0.064f, 0.064f, 14, false)
        b.hex(0x6FB8E8); b.push(); b.translate(0.53f, 0f, 0f); b.rotate(-90f, 0f, 0f, 1f); b.disc(0.05f, 12); b.pop()
        return b.build()
    }

    private fun buildBoat(): IMesh {
        val b = IB()
        val rows = 16; val cols = 15
        val p = FloatArray(rows * cols * 3); val ref = FloatArray(rows * cols * 3); val at = FloatArray(rows * cols * 7)
        val L0 = -0.44f; val L1 = 0.48f
        for (i in 0 until rows) {
            val t = i / (rows - 1f)
            val x = L0 + (L1 - L0) * t
            val w = 0.2f * (1f - ((t - 0.3f) / 0.7f).coerceAtLeast(0f).pow(1.8f)).coerceAtLeast(0.03f) * (0.92f + 0.08f * (1f - t))
            val depth = 0.17f * (1f - 0.3f * t * t)
            val keel = 0.1f * t.pow(3f)
            val top = 0.04f + 0.05f * t.pow(2.5f)
            for (j in 0 until cols) {
                val ph = -PI.toFloat() / 2f + PI.toFloat() * j / (cols - 1f)
                val sp = sin(ph); val cp = cos(ph)
                val z = w * (if (sp < 0f) -1f else 1f) * abs(sp).pow(0.55f)
                val y = top - (depth + top) * abs(cp).pow(0.75f) + keel * abs(cp)
                val q = i * cols + j
                p[q * 3] = x; p[q * 3 + 1] = y; p[q * 3 + 2] = z
                ref[q * 3 + 1] = -cp; ref[q * 3 + 2] = sp
                val o = q * 7
                val c = when {
                    y > top - 0.035f -> 0xE6453C
                    y > -0.02f -> 0xF7F6F2
                    y > -0.05f -> 0x2F6FD0
                    y > -0.075f -> 0xF7F6F2
                    y > -0.1f -> 0x2F6FD0
                    else -> 0xF7F6F2
                }
                val cc = rgb(c)
                at[o] = cc[0]; at[o + 1] = cc[1]; at[o + 2] = cc[2]; at[o + 3] = 1f
            }
        }
        b.grid(rows, cols, p, ref, at, false)
        // poupe (tableau arrière)
        b.hex(0xF7F6F2)
        val c0 = b.vtx(L0 - 0.005f, 0f, 0f, -1f, 0f, 0f)
        val first = b.nv
        for (j in 0 until cols) { val q = j; b.vtx(p[q * 3] - 0.002f, p[q * 3 + 1], p[q * 3 + 2], -1f, 0f, 0f) }
        for (j in 0 until cols - 1) b.tri(c0, first + j, first + j + 1)
        // pont et bancs colorés
        b.hex(0xF3D9A8)
        val d0 = b.vtx(0f, 0.035f, 0f, 0f, 1f, 0f)
        val dFirst = b.nv
        for (k in 0..32) {
            val a = k / 32f * TAU
            val xx = cos(a); val t = ((xx * 0.5f + 0.5f)).coerceIn(0f, 1f)
            val x = mixf(L0 + 0.02f, L1 - 0.08f, t)
            val tt = (x - L0) / (L1 - L0)
            val w = 0.2f * (1f - ((tt - 0.3f) / 0.7f).coerceAtLeast(0f).pow(1.8f)).coerceAtLeast(0.03f) * 0.86f
            b.vtx(x, 0.035f + 0.05f * tt.pow(2.5f) * 0.6f, sin(a) * w, 0f, 1f, 0f)
        }
        for (k in 0 until 32) b.tri(d0, dFirst + k, dFirst + k + 1)
        val seats = intArrayOf(0xE6453C, 0xF29A4A, 0xF2C94A, 0xF7F6F2)
        for (k in 0 until 4) {
            b.hex(seats[k]); b.push(); b.translate(-0.3f + k * 0.17f, 0.07f, 0f); b.rbox(0.05f, 0.03f, 0.15f - 0.015f * k, 0.022f, 2); b.pop()
        }
        return b.build()
    }

    private fun buildGullBody(): IMesh {
        val b = IB()
        b.hex(0xF8F8F6); b.blob(0f, 0f, 0f, 0.14f, 0.05f, 0.05f, 0, 0f, 6, 10)
        b.sphere(0.12f, 0.03f, 0f, 0.04f, 6, 8)
        b.hex(0xF2B23A); b.tube(0.15f, 0.03f, 0f, 0.2f, 0.025f, 0f, 0.012f, 0.004f, 5, false)
        b.hex(0xC9CED6); b.tube(-0.12f, 0f, 0f, -0.2f, 0.01f, 0f, 0.03f, 0.008f, 5, false)
        return b.build()
    }
    private fun buildGullWing(): IMesh {
        val b = IB()
        // aile effilée, légèrement en flèche, bout gris
        b.hex(0xF3F4F2)
        b.push(); b.translate(0f, 0f, 0.11f); b.rotate(-12f, 0f, 1f, 0f); b.scale(0.065f, 0.011f, 0.12f); b.sphere(0f, 0f, 0f, 1f, 6, 14); b.pop()
        b.hex(0x8A929C)
        b.push(); b.translate(-0.03f, 0f, 0.215f); b.rotate(-18f, 0f, 1f, 0f); b.scale(0.04f, 0.009f, 0.05f); b.sphere(0f, 0f, 0f, 1f, 6, 10); b.pop()
        return b.build()
    }
    private fun buildFlyWing(): IMesh {
        val b = IB()
        b.paint = 1f; b.hex(0xFFFFFF)
        b.push(); b.translate(0.0f, 0f, 0.06f); b.scale(1f, 0.15f, 1f); b.sphere(0.02f, 0f, 0f, 0.06f, 5, 10); b.pop()
        b.push(); b.translate(-0.045f, 0f, 0.045f); b.scale(1f, 0.15f, 1f); b.sphere(0f, 0f, 0f, 0.04f, 5, 10); b.pop()
        b.paint = 0f
        return b.build()
    }

    // ------------------------------------------------------------------ décor touchable (repères locaux)
    /** Crabe (repère : marche de côté selon x, regarde vers +z, posé sur y = 0) : carapace, six pattes ; pinces à part, sans yeux. */
    private fun buildCrab(): IMesh {
        val b = IB()
        val shell = rgb(0xF06A4E); val belly = rgb(0xF8B38E)
        b.mat(fuzz = 0.25f)
        b.blob(0f, 0.115f, 0f, 0.17f, 0.075f, 0.13f, 7, 0.035f, 9, 16) { _, ny, _, nz ->
            val k = 0.92f + 0.12f * nz
            val f = sstep(-0.1f, -0.55f, ny)
            b.cr = mixf(shell[0], belly[0], f) * k; b.cg = mixf(shell[1], belly[1], f) * k; b.cb = mixf(shell[2], belly[2], f) * k; b.ao = 1f
        }
        b.mat()
        // pattes : hanche, genou relevé, pointe au sol
        b.hex(0xE0583F)
        for (side in -1..1 step 2) for (k in 0 until 3) {
            val z = -0.075f + 0.075f * k
            val hx = side * 0.13f; val kx = side * 0.25f; val fx = side * 0.31f
            b.tube(hx, 0.1f, z, kx, 0.15f, z * 1.25f, 0.022f, 0.018f, 6)
            b.tube(kx, 0.15f, z * 1.25f, fx, 0.005f, z * 1.5f, 0.018f, 0.012f, 6)
        }
        return b.build()
    }

    /** Pince gauche (repère : épaule à l'origine, le bras part vers l'avant +z et vers le haut). */
    private fun buildCrabClaw(): IMesh {
        val b = IB()
        b.hex(0xE8603F); b.tube(0f, 0f, 0f, 0.03f, 0.04f, 0.09f, 0.028f, 0.024f, 8)
        b.hex(0xF06A4E); b.mat(fuzz = 0.25f)
        b.blob(0.035f, 0.07f, 0.15f, 0.06f, 0.045f, 0.075f, 3, 0.03f, 8, 12)
        b.hex(0xF27A58)
        b.blob(0.045f, 0.035f, 0.17f, 0.04f, 0.022f, 0.055f, 4, 0.02f, 6, 10)
        b.mat()
        return b.build()
    }

    /** Dauphin (repère : nage vers +x, dos vers +y) : corps fuselé, ventre clair, nageoires ; sans yeux. */
    private fun buildDolphin(): IMesh {
        val b = IB()
        val top = rgb(0x5E93C8); val bel = rgb(0xE6F0F6)
        b.push(); b.rotate(-90f, 0f, 0f, 1f)
        val ys = floatArrayOf(-0.46f, -0.43f, -0.36f, -0.25f, -0.1f, 0.05f, 0.18f, 0.27f, 0.32f, 0.35f, 0.39f, 0.43f, 0.46f)
        val rs = floatArrayOf(0f, 0.028f, 0.05f, 0.085f, 0.115f, 0.125f, 0.112f, 0.085f, 0.058f, 0.042f, 0.034f, 0.024f, 0f)
        b.lathe(ys, rs, 18) { u, _, _ ->
            // (révolution couchée : le cos de l'angle du tour pointe vers le bas du dauphin)
            val f = sstep(0.15f, 0.55f, cos(u * TAU))
            b.cr = mixf(top[0], bel[0], f); b.cg = mixf(top[1], bel[1], f); b.cb = mixf(top[2], bel[2], f); b.ao = 1f
        }
        b.pop()
        b.col(top[0], top[1], top[2])
        // aileron, nageoires, queue
        b.push(); b.translate(-0.04f, 0.1f, 0f); b.rotate(-28f, 0f, 0f, 1f); b.blob(0f, 0.05f, 0f, 0.07f, 0.065f, 0.016f, 0, 0f, 6, 10); b.pop()
        for (side in -1..1 step 2) { b.push(); b.translate(0.12f, -0.07f, side * 0.1f); b.rotate(side * 25f, 1f, 0f, 0f); b.blob(0f, 0f, 0f, 0.065f, 0.014f, 0.04f, 0, 0f, 5, 10); b.pop() }
        b.blob(-0.47f, 0f, 0f, 0.055f, 0.013f, 0.14f, 0, 0f, 5, 12)
        return b.build()
    }

    /**
     * Montgolfière (repère : centre de l'objet à l'origine, y en haut, hauteur [BALLOON_H]) : enveloppe en douze fuseaux
     * bombés aux couleurs de l'île, jupe, cordes, brûleur, nacelle tressée et deux sacs de lest.
     */
    private fun buildBalloon(): IMesh {
        val b = IB()
        // profil de l'enveloppe, de la bouche au sommet
        val ys = floatArrayOf(-0.27f, -0.23f, -0.17f, -0.09f, 0.01f, 0.13f, 0.25f, 0.36f, 0.46f, 0.55f, 0.62f, 0.67f, 0.70f, 0.71f)
        val rs = floatArrayOf(0.13f, 0.16f, 0.22f, 0.31f, 0.39f, 0.45f, 0.47f, 0.465f, 0.43f, 0.37f, 0.29f, 0.2f, 0.1f, 0f)
        val gores = 12; val gc = 5
        val cols = intArrayOf(0xF2705E, 0xFFF3DD, 0x3BB7AE, 0xFFF3DD, 0xF6C54A, 0xFFF3DD)
        val rows = ys.size
        for (g in 0 until gores) {
            val p = FloatArray(rows * gc * 3); val ref = FloatArray(rows * gc * 3)
            val c = rgb(cols[g % cols.size])
            for (i in 0 until rows) {
                val v = i / (rows - 1f)
                for (j in 0 until gc) {
                    val u = j / (gc - 1f)
                    val a = (g + u) / gores * TAU
                    // (sin(π) est un tout petit négatif en flottant : sans le plancher, la puissance donnerait NaN au sommet)
                    val puff = 1f + 0.05f * sin(PI.toFloat() * u) * sin(PI.toFloat() * v).coerceAtLeast(0f).pow(0.6f)
                    val r = rs[i] * puff
                    val q = i * gc + j
                    p[q * 3] = cos(a) * r; p[q * 3 + 1] = ys[i]; p[q * 3 + 2] = sin(a) * r
                    // normale de référence : pente du profil (vers le haut au sommet)
                    val dyp = ys[min(rows - 1, i + 1)] - ys[max(0, i - 1)]; val drp = rs[min(rows - 1, i + 1)] - rs[max(0, i - 1)]
                    var nr = dyp; var ny = -drp
                    if (rs[i] < 1e-5f) { nr = 0f; ny = 1f }
                    ref[q * 3] = cos(a) * nr; ref[q * 3 + 1] = ny; ref[q * 3 + 2] = sin(a) * nr
                }
            }
            b.col(c[0], c[1], c[2]); b.ao = 1f
            b.grid(rows, gc, p, ref, null, false)
        }
        // couronne, jupe, cordes, brûleur
        b.hex(0xFFF3DD); b.blob(0f, 0.705f, 0f, 0.07f, 0.025f, 0.07f, 0, 0f, 5, 12)
        b.hex(0xD9574A); b.lathe(floatArrayOf(-0.335f, -0.3f, -0.265f), floatArrayOf(0.115f, 0.125f, 0.135f), 16)
        b.hex(0x6B4A2E)
        for (k in 0 until 4) {
            val a = PI.toFloat() / 4f + k * PI.toFloat() / 2f
            b.tube(cos(a) * 0.115f, -0.33f, sin(a) * 0.115f, cos(a) * 0.11f, -0.5f, sin(a) * 0.11f, 0.008f, 0.008f, 5, false)
        }
        b.hex(0x5A5F69); b.lathe(floatArrayOf(BURNER_Y - 0.03f, BURNER_Y, BURNER_Y + 0.025f), floatArrayOf(0.03f, 0.04f, 0.028f), 12)
        // nacelle tressée et son rebord
        b.mat(fuzz = 0.6f)
        b.push(); b.translate(0f, -0.6f, 0f)
        b.rbox(0.12f, 0.09f, 0.12f, 0.03f, 3) { _, y, _ -> if (((y + 0.1f) * 55f).toInt() % 2 == 0) b.hex(0xCB8C4F) else b.hex(0xB67641); b.ao = 1f }
        b.pop()
        b.mat()
        b.hex(0x8A5530); b.push(); b.translate(0f, -0.505f, 0f); b.rbox(0.13f, 0.018f, 0.13f, 0.016f, 2); b.pop()
        b.hex(0xE8D5A6); b.mat(fuzz = 0.4f)
        for (side in -1..1 step 2) b.blob(side * 0.138f, -0.585f, 0.02f, 0.03f, 0.042f, 0.03f, 9, 0.05f, 6, 10)
        b.mat()
        return b.build()
    }

    // ------------------------------------------------------------------ textures
    /**
     * Bruit 256² raccordable : R, G = pente d'un relief fin (grain « éponge » de la pâte, vaguelettes), B = nuages
     * doux (ombres de nuages), A = toile de caustiques (frontières de cellules).
     */
    private fun noiseRelief(hgt: FloatArray, y0: Int, y1: Int) {
        val n = NOISE_N
        for (y in y0 until y1) for (x in 0 until n) {
            val u = x.toFloat() / n; val v = y.toFloat() / n
            hgt[y * n + x] = SN.fbm(u * 32f, v * 32f, 3, 201, 32, 32) * 0.7f + SN.vn(u * 64f, v * 64f, 203, 64, 64) * 0.3f
        }
    }

    /** Lignes [y0] until [y1] de la texture de bruit, d'après le relief fin [hgt]. */
    private fun noiseRows(hgt: FloatArray, out: ByteArray, y0: Int, y1: Int) {
        val n = NOISE_N
        val np = 40
        val rnd = Random(77)
        val qx = FloatArray(np) { rnd.nextFloat() }; val qy = FloatArray(np) { rnd.nextFloat() }
        var o = y0 * n * 4
        for (y in y0 until y1) for (x in 0 until n) {
            val xl = (x - 1 + n) % n; val xr = (x + 1) % n; val yu = (y - 1 + n) % n; val yd = (y + 1) % n
            val gx = (hgt[y * n + xr] - hgt[y * n + xl]) * 6f; val gy = (hgt[yd * n + x] - hgt[yu * n + x]) * 6f
            val u = x.toFloat() / n; val v = y.toFloat() / n
            val cl = SN.fbm(u * 4f, v * 4f, 4, 211, 4, 4)
            var d1 = 9f; var d2 = 9f
            for (k in 0 until np) {
                var dx = abs(u - qx[k]); if (dx > 0.5f) dx = 1f - dx
                var dy = abs(v - qy[k]); if (dy > 0.5f) dy = 1f - dy
                val d = dx * dx + dy * dy
                if (d < d1) { d2 = d1; d1 = d } else if (d < d2) d2 = d
            }
            val edge = sqrt(d2) - sqrt(d1)
            val caus = exp(-edge * 55f)
            out[o++] = ((0.5f + gx).coerceIn(0f, 1f) * 255f).toInt().toByte()
            out[o++] = ((0.5f + gy).coerceIn(0f, 1f) * 255f).toInt().toByte()
            out[o++] = (cl.coerceIn(0f, 1f) * 255f).toInt().toByte()
            out[o++] = (caus.coerceIn(0f, 1f) * 255f).toInt().toByte()
        }
    }

    /** Relief du sol vu de dessus (hauteur sur 16 bits en R, G ; B = 255 si terre émergée) pour la couleur de l'eau. */
    private fun heightTex(): ByteBuffer {
        val n = HMAP_N
        val bb = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder())
        for (j in 0 until n) for (i in 0 until n) {
            val x = HMAP_X0 + (i + 0.5f) / n * HMAP_SX; val z = HMAP_Z0 + (j + 0.5f) / n * HMAP_SZ
            val h = IslandWorld.height(x, z).coerceIn(-1f, 1f)
            val q = (((h + 1f) / 2f) * 65535f).toInt().coerceIn(0, 65535)
            bb.put((q shr 8).toByte()); bb.put((q and 255).toByte()); bb.put(0); bb.put(-1)
        }
        bb.position(0)
        return bb
    }

    /** Lutins 2 × 2 (128 px) : disque doux, étincelle, anneau, faisceau (dégradé en longueur, doux en largeur). */
    private fun spriteTex(): ByteBuffer {
        val n = SPRITE_N; val c = n / 2
        val bb = ByteBuffer.allocateDirect(n * n * 4).order(ByteOrder.nativeOrder())
        for (y in 0 until n) for (x in 0 until n) {
            val cell = (y / c) * 2 + (x / c)
            val u = ((x % c) + 0.5f) / c * 2f - 1f; val v = ((y % c) + 0.5f) / c * 2f - 1f
            val d = sqrt(u * u + v * v)
            val a = when (cell) {
                0 -> (exp(-d * d * 3.2f) * (1f - sstep(0.8f, 1f, d)))
                1 -> {
                    val rays = exp(-abs(u) * 22f) * exp(-abs(v) * 2.2f) + exp(-abs(v) * 22f) * exp(-abs(u) * 2.2f)
                    ((rays + exp(-d * d * 22f) + 0.3f * exp(-d * d * 5f)) * (1f - sstep(0.85f, 1f, d))).coerceIn(0f, 1f)
                }
                2 -> (exp(-(d - 0.8f) * (d - 0.8f) * 200f) * (1f - sstep(0.94f, 1f, d))).coerceIn(0f, 1f)
                else -> { val along = (u + 1f) / 2f; (exp(-v * v * 5f) * (1f - along).pow(1.3f) * sstep(0f, 0.08f, along)).coerceIn(0f, 1f) }
            }
            val ab = (a * 255f).toInt().coerceIn(0, 255).toByte()
            bb.put(ab); bb.put(ab); bb.put(ab); bb.put(ab)   // blanc pré-multiplié
        }
        bb.position(0)
        return bb
    }

}

/** Abscisse curviligne de la ligne de départ du circuit. */
internal const val START_S = 1.1f
