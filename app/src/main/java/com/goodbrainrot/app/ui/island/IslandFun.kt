package com.goodbrainrot.app.ui.island

import com.goodbrainrot.app.ui.island.IslandWorld.wx
import com.goodbrainrot.app.ui.island.IslandWorld.wz
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// L'île aux jeux en 3D — le décor qui réagit au doigt (comme les plateaux de
// jeu de cartes où l'on tapote le décor) : palmiers, arbres ronds, longue-vue,
// manche à air, goéland perché sur la souche, crabe de la plage, buttes en
// gelée de l'îlot, galets, dauphin (toucher la mer). Ici : où sont ces objets
// et leurs zones de toucher (partagées par l'interface et le rendu), la durée
// de chaque animation (= délai avant de pouvoir la relancer), et le point de
// vue de la montgolfière gardé pour la session.
// ===========================================================================

/** Angle de vue choisi avec la montgolfière : gardé tant que l'appli vit (remis à zéro à chaque lancement). */
internal object IslandViewMemory {
    @Volatile var yaw = 0f
    @Volatile var pitch = IslandCam.PITCH
}

internal object IslandFun {
    const val K_PALM = 0; const val K_TREE = 1; const val K_SPY = 2; const val K_SOCK = 3; const val K_GULL = 4
    const val K_CRAB = 5; const val K_MOUND = 6; const val K_PEBBLE = 7

    /** Élément touchable : sa sorte, son numéro dans la sorte, la capsule de toucher (a -> b, rayon monde) et la durée de son animation. */
    class Tap(val kind: Int, val inst: Int, val a: FloatArray, val b: FloatArray, val r: Float, val durMs: Long)

    // ---- palmiers : x, z, hauteur, penchant x, penchant z, graine ----
    val PALMS = arrayOf(
        floatArrayOf(1.38f, -5.55f, 2.25f, -0.06f, 0.05f, 1f),
        floatArrayOf(3.78f, -4.15f, 2.0f, 0.1f, 0.06f, 2f),
        floatArrayOf(-3.95f, 0.35f, 2.15f, -0.06f, 0.08f, 3f),
        floatArrayOf(3.92f, -0.15f, 2.05f, 0.09f, 0.1f, 4f)
    )
    fun palmBaseY(i: Int) = IslandWorld.height(PALMS[i][0], PALMS[i][1]) - 0.02f
    fun palmTopX(i: Int) = PALMS[i][0] + PALMS[i][3] * PALMS[i][2]
    fun palmTopZ(i: Int) = PALMS[i][1] + PALMS[i][4] * PALMS[i][2]

    // ---- arbres ronds du nord : x, z, rayon, couleur, graine ----
    val TREES = arrayOf(floatArrayOf(-0.78f, -5.72f, 0.58f), floatArrayOf(2.55f, -5.62f, 0.32f))
    val TREE_COL = intArrayOf(0x8DCD5C, 0x5DAE44)
    val TREE_SEED = intArrayOf(41, 42)

    // ---- longue-vue et souche (perchoir du goéland) ----
    val SPY_X = wx(382f); val SPY_Z = wz(212f)
    val STUMP_X = wx(472f); val STUMP_Z = wz(188f)
    const val STUMP_H = 0.26f

    // ---- crabe : sur la grande plage du sud-est, face à la mer ----
    val CRAB_A: Float
    val CRAB_X: Float; val CRAB_Z: Float; val CRAB_Y: Float

    // ---- buttes vertes de l'îlot du sud-ouest (gelée) : x, z, rayon ----
    val MOUNDS: Array<FloatArray>

    // ---- galets de pâte à modeler (pixels de l'illustration, rayon) et ceux qu'on peut faire sauter ----
    val PEBBLES = arrayOf(
        floatArrayOf(432f, 236f, 0.11f), floatArrayOf(496f, 212f, 0.08f), floatArrayOf(205f, 205f, 0.07f), floatArrayOf(395f, 366f, 0.07f),
        floatArrayOf(300f, 412f, 0.09f), floatArrayOf(240f, 497f, 0.08f), floatArrayOf(215f, 503f, 0.07f), floatArrayOf(410f, 868f, 0.09f),
        floatArrayOf(372f, 826f, 0.09f), floatArrayOf(522f, 915f, 0.1f), floatArrayOf(588f, 560f, 0.08f), floatArrayOf(800f, 652f, 0.08f),
        floatArrayOf(745f, 866f, 0.08f), floatArrayOf(818f, 702f, 0.07f), floatArrayOf(52f, 305f, 0.09f), floatArrayOf(650f, 418f, 0.06f),
        floatArrayOf(388f, 655f, 0.07f), floatArrayOf(612f, 572f, 0.06f)
    )
    val PEBBLE_COL = intArrayOf(0xE8473E, 0xF29A4A, 0xE8473E, 0x4A90E2, 0xF29A4A, 0x5DB548, 0x4FA544, 0x4A90E2,
        0xE8574A, 0x6CC04F, 0x5DB548, 0x4A90E2, 0xF2C94A, 0x7CCB5A, 0x5DB548, 0x5DB548, 0x6B6E78, 0xF07E4A)
    /** Numéros (dans [PEBBLES]) des galets qui sautent au toucher : loin des lieux de jeu. */
    val TAP_PEBBLES: IntArray

    val TAPS: Array<Tap>

    // ---- noix de coco : départ un peu sous la couronne, gravité, rebonds ----
    const val COCO_G = 7.5f
    const val COCO_R = 0.075f
    const val COCO_START = 0.18f
    const val COCO_BOUNCE = 0.42f

    /** Instant (secondes après la tape) du premier choc de la noix de coco du palmier [i] au sol. */
    fun cocoFirstHit(i: Int): Float {
        val y0 = palmBaseY(i) + PALMS[i][2] - 0.14f
        val gy = IslandWorld.height(palmTopX(i), palmTopZ(i)) + COCO_R
        return COCO_START + sqrt(2f * (y0 - gy).coerceAtLeast(0.05f) / COCO_G)
    }

    /** Le point (x, z) de la mer touché peut-il faire sauter le dauphin (eau assez profonde, loin des rivages) ? */
    fun deepSea(x: Float, z: Float): Boolean =
        x in -14f..14f && z in -14f..17f && IslandWorld.height(x, z) < -0.1f &&
            IslandWorld.height(x + 0.45f, z) < -0.04f && IslandWorld.height(x - 0.45f, z) < -0.04f &&
            IslandWorld.height(x, z + 0.45f) < -0.04f && IslandWorld.height(x, z - 0.45f) < -0.04f &&
            (x - IslandModel.BOAT_X) * (x - IslandModel.BOAT_X) + (z - IslandModel.BOAT_Z) * (z - IslandModel.BOAT_Z) > 0.8f

    init {
        // crabe : au milieu de la plage dans la direction CRAB_A depuis le centre de l'île
        // (l'angle est choisi le plus loin possible des zones de toucher des lieux : le crabe ne doit pas les masquer)
        var bestA = 1.22f; var bestS = -1f
        // (sur la moitié sud de la plage, la plus visible dans la vue de départ)
        for (k in 0 until 120) {
            val ca = 0.25f + k * (2.7f / 120f)
            val rr = IslandWorld.outline(ca) + 0.5f * IslandWorld.sandWidth(ca)
            val x = IslandWorld.CX + cos(ca) * rr; val z = IslandWorld.CZ + sin(ca) * rr
            var sc = 1e9f
            for (p in IslandWorld.PLACES) {
                val dx = x - p.pick[0]; val dz = z - p.pick[2]
                sc = minOf(sc, kotlin.math.sqrt(dx * dx + dz * dz) / p.pick[3])
            }
            // ni sous une étiquette de la vue de départ : elle couvre l'écran au-dessus de sa pointe, soit au sol une
            // bande au nord de la pointe (sa hauteur ramenée au sol par la plongée de 57°)
            var under = false
            for (p in IslandWorld.PLACES) {
                val zt = p.tip[2] - p.tip[1] * 0.65f
                if (kotlin.math.abs(x - p.tip[0]) < 1.9f && z > zt - 1.4f && z < zt + 0.45f) under = true
            }
            // hors de toute zone (avec une marge) et de toute étiquette, le plus près possible du sud-est, sinon le plus dégagé
            // (et dans le cadre de la vue de départ, qui rogne les côtés de l'île)
            val seen = kotlin.math.abs(x - IslandWorld.CX) < 3.3f
            val score = if (sc > 1.2f && !under && seen) 100f - kotlin.math.abs(ca - 1.05f) else sc - (if (under) 5f else 0f) - (if (seen) 0f else 2f)
            if (score > bestS) { bestS = score; bestA = ca }
        }
        CRAB_A = bestA
        val a = CRAB_A
        val r = IslandWorld.outline(a) + 0.5f * IslandWorld.sandWidth(a)
        CRAB_X = IslandWorld.CX + cos(a) * r; CRAB_Z = IslandWorld.CZ + sin(a) * r
        CRAB_Y = IslandWorld.height(CRAB_X, CRAB_Z)

        val sw = IslandWorld.ISLETS[2]
        MOUNDS = arrayOf(
            floatArrayOf(sw.x + 0.35f, sw.z - 0.2f, 0.95f),
            floatArrayOf(sw.x + 1.35f, sw.z + 0.35f, 0.75f),
            floatArrayOf(sw.x - 0.6f, sw.z + 0.45f, 0.7f)
        )

        // galets touchables : sur l'île, hors des zones de toucher des lieux de jeu et du jardin zen
        val pick = ArrayList<Int>()
        for (k in PEBBLES.indices) {
            val x = wx(PEBBLES[k][0]); val z = wz(PEBBLES[k][1])
            var free = IslandWorld.height(x, z) > IslandWorld.GRASS - 0.05f
            for (p in IslandWorld.PLACES) {
                val pk = p.pick
                val dx = x - pk[0]; val dz = z - pk[2]
                if (dx * dx + dz * dz < (pk[3] + 0.35f) * (pk[3] + 0.35f)) free = false
            }
            if (free && pick.size < 6) pick.add(k)
        }
        TAP_PEBBLES = pick.toIntArray()

        val taps = ArrayList<Tap>()
        for (i in PALMS.indices) {
            val gy = palmBaseY(i)
            taps.add(Tap(K_PALM, i, floatArrayOf(PALMS[i][0], gy + 0.3f, PALMS[i][1]), floatArrayOf(palmTopX(i), gy + PALMS[i][2], palmTopZ(i)), 0.55f, 2600L))
        }
        for (i in TREES.indices) {
            val x = TREES[i][0]; val z = TREES[i][1]; val r = TREES[i][2]; val gy = IslandWorld.height(x, z)
            taps.add(Tap(K_TREE, i, floatArrayOf(x, gy + r * 0.4f, z), floatArrayOf(x, gy + r * 1.9f, z), r * 1.05f, 1500L))
        }
        run {
            val gy = IslandWorld.height(SPY_X, SPY_Z)
            taps.add(Tap(K_SPY, 0, floatArrayOf(SPY_X, gy + 0.15f, SPY_Z), floatArrayOf(SPY_X, gy + 0.45f, SPY_Z), 0.34f, 2300L))
        }
        run {
            val gy = IslandWorld.height(IslandModel.SOCK_X, IslandModel.SOCK_Z)
            taps.add(Tap(K_SOCK, 0, floatArrayOf(IslandModel.SOCK_X, gy + 0.3f, IslandModel.SOCK_Z), floatArrayOf(IslandModel.SOCK_X + 0.2f, gy + IslandModel.SOCK_H, IslandModel.SOCK_Z), 0.32f, 2500L))
        }
        run {
            val gy = IslandWorld.height(STUMP_X, STUMP_Z)
            taps.add(Tap(K_GULL, 0, floatArrayOf(STUMP_X, gy + 0.1f, STUMP_Z), floatArrayOf(STUMP_X, gy + STUMP_H + 0.2f, STUMP_Z), 0.38f, 3400L))
        }
        taps.add(Tap(K_CRAB, 0, floatArrayOf(CRAB_X, CRAB_Y + 0.05f, CRAB_Z), floatArrayOf(CRAB_X, CRAB_Y + 0.2f, CRAB_Z), 0.4f, 2700L))
        for (i in MOUNDS.indices) {
            val x = MOUNDS[i][0]; val z = MOUNDS[i][1]; val r = MOUNDS[i][2]; val gy = IslandWorld.height(x, z)
            taps.add(Tap(K_MOUND, i, floatArrayOf(x, gy + r * 0.3f, z), floatArrayOf(x, gy + r * 0.75f, z), r * 0.9f, 1300L))
        }
        for (i in TAP_PEBBLES.indices) {
            val k = TAP_PEBBLES[i]
            val x = wx(PEBBLES[k][0]); val z = wz(PEBBLES[k][1]); val gy = IslandWorld.height(x, z)
            taps.add(Tap(K_PEBBLE, i, floatArrayOf(x, gy + 0.05f, z), floatArrayOf(x, gy + 0.12f, z), 0.22f, 1200L))
        }
        TAPS = taps.toTypedArray()
    }

    /** Numéro dans [TAPS] du premier élément de la sorte [kind] (les instances suivent). */
    fun first(kind: Int): Int { for (i in TAPS.indices) if (TAPS[i].kind == kind) return i; return -1 }
    val FIRST_PALM by lazy { first(K_PALM) }
    val FIRST_TREE by lazy { first(K_TREE) }
    val I_SPY by lazy { first(K_SPY) }
    val I_SOCK by lazy { first(K_SOCK) }
    val I_GULL by lazy { first(K_GULL) }
    val I_CRAB by lazy { first(K_CRAB) }
    val FIRST_MOUND by lazy { first(K_MOUND) }
    val FIRST_PEBBLE by lazy { first(K_PEBBLE) }

    /** Durée d'un saut du dauphin (s) et instant où il replonge. */
    const val DOLPHIN_DUR = 1.25f
    const val DOLPHIN_MS = 1500L
}
