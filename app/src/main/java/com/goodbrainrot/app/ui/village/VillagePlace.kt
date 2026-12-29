package com.goodbrainrot.app.ui.village

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.goodbrainrot.app.R
import kotlin.math.max

/** La lumière d'un décor : où vont les ombres ([sunX] vers la droite, [sunY] vers nous) et leur force, puis la teinte que prennent les bêtes et les objets communs aux trois décors. */
internal class Light(val sunX: Float, val sunY: Float, val cast: Int, val contact: Int, val tint: Int)

/** Les dalles du plateau : leurs deux tons ([light] et [check], en damier), leur tranche, leur ombre au sol et sa force. Toujours claires et mates : c'est sur elles que l'on reconnaît une pièce d'un coup d'œil. */
internal class Lots(val light: Int, val check: Int, val side: Int, val dark: Int, val shade: Float)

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
        Light(0.42f, 0.20f, 80, 130, 0xFFFFFF), Lots(0xF3EBDA, 0xE6DBC2, 0xB3A27F, 0x22300F, 0.50f), 0x2C3A1C, 0xE6D9B6, intArrayOf(0xC9B26A, 0x5F8A35), 0xBCD08C, 0x6E8F3C),
    TERRACE("terrace", R.string.village_terrace, R.drawable.vl_place_terrace, R.drawable.vl_t_ground_tall, R.drawable.vl_t_ground_wide, 0.33f, 0.20f,
        Light(0.42f, 0.20f, 80, 130, 0xFFFBF2), Lots(0xF6F0E4, 0xEADFCB, 0xB79C77, 0x3A2410, 0.50f), 0x46301A, 0xEAD6AC, intArrayOf(0xE0C27C, 0xB4873C), 0xE9D3A2, 0xC08F48),
    CAVE("cave", R.string.village_cave, R.drawable.vl_place_cave, R.drawable.vl_c_ground_tall, R.drawable.vl_c_ground_wide, 0.375f, 0.19f,
        Light(0.22f, 0.14f, 80, 160, 0xF6EEF2), Lots(0xDCD6E2, 0xCCC4D5, 0x857A93, 0x08040C, 0.62f), 0x2A2030, 0xB9A6B4, intArrayOf(0xE39A4C, 0x3F9C78), 0xBDB0C8, 0x75608F);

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

        /** Les cerbères, ce qu'ils deviennent (le feu à trois têtes, la gueule de roche, le mont en lave), la graine et l'os sont les mêmes partout. */
        val SHARED = mapOf(
            Piece.DOG to Shape(R.drawable.vl_dog, 0.80f, 0.35f, sit = 0.10f), Piece.SLEEPER to Shape(R.drawable.vl_fire, 0.90f, 0.37f, sit = 0.09f), Piece.KENNEL to Shape(R.drawable.vl_maw, 0.94f, 0.37f, sit = 0.09f), Piece.GUARDIAN to Shape(R.drawable.vl_mount, 0.99f, 0.39f, sit = 0.09f),
            Piece.SEED to Shape(R.drawable.vl_seed, 0.52f, 0.32f, 0.004f), Piece.BONE to Shape(R.drawable.vl_bone, 0.70f, 0.34f))
        // le même rang garde partout la même couleur : toit rouge, turquoise, violet, puis or
        private val SHAPES = mapOf(
            CLEARING to SHARED + mapOf(
                Piece.GRASS to Shape(R.drawable.vl_grass, 0.66f, 0.32f, 0.010f, 0.10f), Piece.BUSH to Shape(R.drawable.vl_bush, 0.76f, 0.34f, 0.005f, 0.12f), Piece.TREE to Shape(R.drawable.vl_tree, 0.88f, 0.35f, 0.008f, 0.06f),
                Piece.HOUSE to Shape(R.drawable.vl_house, 0.86f, 0.38f), Piece.MANOR to Shape(R.drawable.vl_manor, 0.99f, 0.38f), Piece.CASTLE to Shape(R.drawable.vl_castle, 0.72f, 0.39f), Piece.PALACE to Shape(R.drawable.vl_palace, 0.94f, 0.39f)),
            // blé, laurier-rose, olivier, puis les maisons grecques
            TERRACE to SHARED + mapOf(
                Piece.GRASS to Shape(R.drawable.vl_t_grass, 0.70f, 0.34f, 0.010f, 0.17f), Piece.BUSH to Shape(R.drawable.vl_t_bush, 0.74f, 0.36f, 0.006f, 0.17f), Piece.TREE to Shape(R.drawable.vl_t_tree, 0.92f, 0.34f, 0.010f, 0.09f),
                Piece.HOUSE to Shape(R.drawable.vl_t_house, 0.86f, 0.38f, sit = 0.12f), Piece.MANOR to Shape(R.drawable.vl_t_manor, 0.99f, 0.38f), Piece.CASTLE to Shape(R.drawable.vl_t_castle, 0.80f, 0.39f, sit = 0.13f), Piece.PALACE to Shape(R.drawable.vl_t_palace, 0.94f, 0.39f)),
            // fougère, champignons, arbre d'ambre, puis les maisons des nains
            CAVE to SHARED + mapOf(
                Piece.GRASS to Shape(R.drawable.vl_c_grass, 0.70f, 0.34f, 0.008f, 0.17f), Piece.BUSH to Shape(R.drawable.vl_c_bush, 0.76f, 0.35f, 0.002f, 0.14f), Piece.TREE to Shape(R.drawable.vl_c_tree, 0.88f, 0.35f, 0.006f, 0.09f),
                Piece.HOUSE to Shape(R.drawable.vl_c_house, 0.82f, 0.38f), Piece.MANOR to Shape(R.drawable.vl_c_manor, 0.88f, 0.38f), Piece.CASTLE to Shape(R.drawable.vl_c_castle, 0.80f, 0.39f), Piece.PALACE to Shape(R.drawable.vl_c_palace, 0.60f, 0.40f))
        )
    }
}
