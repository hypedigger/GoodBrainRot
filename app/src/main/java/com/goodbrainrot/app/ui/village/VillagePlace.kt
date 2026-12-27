package com.goodbrainrot.app.ui.village

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.goodbrainrot.app.R
import kotlin.math.max

/** La lumière d'un décor : où vont les ombres ([sunX] vers la droite, [sunY] vers nous) et leur force, puis la teinte que prennent les bêtes et les objets communs aux trois décors. */
internal class Light(val sunX: Float, val sunY: Float, val cast: Int, val contact: Int, val tint: Int)

/** Les parcelles sur ce sol : clarté des dalles, force de l'arête, du damier et du joint, et leurs deux couleurs. */
internal class Lots(val tile: Float, val edge: Float, val check: Float, val joint: Float, val light: Int, val dark: Int)

/** Une pièce dans un décor : son image, sa largeur en cases, de combien son bas descend sous le centre de la case, ce que le vent en fait, où est posé son milieu. */
internal class Shape(@DrawableRes val res: Int, val wide: Float, val foot: Float, val sway: Float = 0f, val sit: Float = 0.11f)

/**
 * Où se joue la partie, au choix de l'enfant. Les règles, les parties en cours et les records sont les mêmes partout : seuls changent le
 * terrain, les constructions, la lumière et les couleurs. [edgeTall] et [edgeWide] : à quelle hauteur le champ commence dans l'image du sol.
 */
internal enum class Place(
    val key: String, @StringRes val label: Int, @DrawableRes val thumb: Int, @DrawableRes private val tall: Int, @DrawableRes private val wide: Int, private val edgeTall: Float, private val edgeWide: Float,
    val light: Light, val lots: Lots, /** Voile et contour du titre. */ val deep: Int, /** Poussière, puis les deux couleurs des brins qui volent. */ val dust: Int, val blades: IntArray, /** Cases vides et cases prises, sur les cartes de l'accueil. */ val plain: Int, val built: Int
) {
    CLEARING("clearing", R.string.village_clearing, R.drawable.vl_place_clearing, R.drawable.vl_ground_tall, R.drawable.vl_ground_wide, 0.24f, 0.215f,
        Light(0.62f, 0.24f, 125, 150, 0xFFFFFF), Lots(0.07f, 0.13f, 0.075f, 0.46f, 0xFFF3D0, 0x1E160C), 0x2C3A1C, 0xE6D9B6, intArrayOf(0xC9B26A, 0x5F8A35), 0xBCD08C, 0x6E8F3C),
    TERRACE("terrace", R.string.village_terrace, R.drawable.vl_place_terrace, R.drawable.vl_t_ground_tall, R.drawable.vl_t_ground_wide, 0.33f, 0.20f,
        Light(0.62f, 0.24f, 125, 150, 0xFFFBF2), Lots(0.05f, 0.15f, 0.07f, 0.42f, 0xFFF0CD, 0x341E0C), 0x46301A, 0xEAD6AC, intArrayOf(0xE0C27C, 0xB4873C), 0xE9D3A2, 0xC08F48),
    CAVE("cave", R.string.village_cave, R.drawable.vl_place_cave, R.drawable.vl_c_ground_tall, R.drawable.vl_c_ground_wide, 0.375f, 0.19f,
        Light(0.25f, 0.14f, 95, 190, 0xEDE0E3), Lots(0.16f, 0.16f, 0.06f, 0.42f, 0xC4AABE, 0x0A060C), 0x2A2030, 0xB9A6B4, intArrayOf(0xE39A4C, 0x3F9C78), 0xBDB0C8, 0x75608F);

    fun ground(land: Boolean) = if (land) wide else tall
    val shapes: Map<Piece, Shape> get() = SHAPES.getValue(this)

    /**
     * Où poser l'image du sol, large de [bw] et haute de [bh], dans un écran [w] × [h] : elle le couvre toujours, et son champ commence au ras du
     * plateau ([top]), pour qu'aucune case ne tombe sur un mur, un rocher ou la rivière. Rend l'échelle et le haut de l'image.
     */
    fun fit(land: Boolean, bw: Float, bh: Float, w: Float, h: Float, top: Float): Pair<Float, Float> {
        val edge = if (land) edgeWide else edgeTall; val line = top - 0.02f * h; val k = max(max(w / bw, h / bh), (h - line) / (1f - edge) / bh)
        return k to (line - edge * bh * k).coerceIn(h - bh * k, 0f)
    }

    companion object {
        /** Le décor choisi la dernière fois ; un choix inconnu ramène à la clairière. */
        fun of(key: String?): Place = entries.firstOrNull { it.key == key } ?: CLEARING

        /** Les cerbères, la graine et l'os sont les mêmes partout. */
        val SHARED = mapOf(Piece.DOG to Shape(R.drawable.vl_dog, 1.02f, 0.36f), Piece.SLEEPER to Shape(R.drawable.vl_sleeper, 0.88f, 0.31f), Piece.SEED to Shape(R.drawable.vl_seed, 0.52f, 0.32f, 0.004f), Piece.BONE to Shape(R.drawable.vl_bone, 0.70f, 0.34f))
        private val SHAPES = mapOf(
            CLEARING to SHARED + mapOf(
                Piece.GRASS to Shape(R.drawable.vl_grass, 0.78f, 0.34f, 0.010f, 0.17f), Piece.BUSH to Shape(R.drawable.vl_bush, 0.82f, 0.36f, 0.006f, 0.17f), Piece.TREE to Shape(R.drawable.vl_tree, 1.12f, 0.30f, 0.010f),
                Piece.HOUSE to Shape(R.drawable.vl_house, 1.0f, 0.42f), Piece.MANOR to Shape(R.drawable.vl_manor, 1.04f, 0.44f), Piece.CASTLE to Shape(R.drawable.vl_castle, 0.94f, 0.46f), Piece.PALACE to Shape(R.drawable.vl_palace, 1.06f, 0.46f),
                Piece.KENNEL to Shape(R.drawable.vl_kennel, 0.94f, 0.38f), Piece.GUARDIAN to Shape(R.drawable.vl_guardian, 0.98f, 0.44f)),
            // blé et lavande, laurier-rose, olivier, maison blanche, maison à coupole, temple, cité dorée
            TERRACE to SHARED + mapOf(
                Piece.GRASS to Shape(R.drawable.vl_t_grass, 0.78f, 0.34f, 0.010f, 0.17f), Piece.BUSH to Shape(R.drawable.vl_t_bush, 0.82f, 0.36f, 0.006f, 0.17f), Piece.TREE to Shape(R.drawable.vl_t_tree, 1.12f, 0.30f, 0.010f, 0.09f),
                Piece.HOUSE to Shape(R.drawable.vl_t_house, 0.94f, 0.42f, sit = 0.12f), Piece.MANOR to Shape(R.drawable.vl_t_manor, 1.10f, 0.44f), Piece.CASTLE to Shape(R.drawable.vl_t_castle, 0.86f, 0.44f, sit = 0.13f), Piece.PALACE to Shape(R.drawable.vl_t_palace, 1.08f, 0.46f),
                Piece.KENNEL to Shape(R.drawable.vl_t_kennel, 0.98f, 0.38f), Piece.GUARDIAN to Shape(R.drawable.vl_t_guardian, 0.96f, 0.44f)),
            // fougère, champignons, arbre d'ambre, cabane à lanterne, manoir, château, haut château de cuivre
            CAVE to SHARED + mapOf(
                Piece.GRASS to Shape(R.drawable.vl_c_grass, 0.80f, 0.36f, 0.008f, 0.17f), Piece.BUSH to Shape(R.drawable.vl_c_bush, 0.84f, 0.36f, 0.002f, 0.14f), Piece.TREE to Shape(R.drawable.vl_c_tree, 1.06f, 0.30f, 0.006f, 0.09f),
                Piece.HOUSE to Shape(R.drawable.vl_c_house, 0.90f, 0.42f), Piece.MANOR to Shape(R.drawable.vl_c_manor, 0.92f, 0.44f), Piece.CASTLE to Shape(R.drawable.vl_c_castle, 0.84f, 0.45f), Piece.PALACE to Shape(R.drawable.vl_c_palace, 0.62f, 0.47f),
                Piece.KENNEL to Shape(R.drawable.vl_c_kennel, 0.98f, 0.38f), Piece.GUARDIAN to Shape(R.drawable.vl_c_guardian, 0.96f, 0.44f))
        )
    }
}
