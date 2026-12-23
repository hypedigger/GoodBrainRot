package com.goodbrainrot.app.ui.sling

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// Le lance-pastèque — les tours : quatre décors de huit tours. Chiffres, lettres et formes se lisent de face, depuis le
// lance-pierre. Un dessin en lettres = un étage par ligne ; des lettres identiques côte à côte font un seul grand cube ;
// une majuscule est dans la matière du décor (gelée, glace, ballon), une minuscule en bois laqué.
// ===========================================================================

/** Un cube : centre, côtés, quart de tour éventuel ([yaw], radians), matière et couleur (indice de [BRICKS]). */
internal class Brick(
    val x: Float, val y: Float, val z: Float, val w: Float, val h: Float, val d: Float, val yaw: Float, val mat: Int, val color: Int
) {
    val qy = sin(yaw * 0.5f); val qw = cos(yaw * 0.5f)
}

/** Ce que la tour apprend : un chiffre, une lettre, une forme (nom de ShapeKind), ou simplement à compter. */
internal enum class Learn { COUNT, DIGIT, LETTER, SHAPE }

/** [id] est enregistré chez l'enfant (étoiles) : ne jamais le changer. [stands] : tient debout sans aide. */
internal class Tower(val id: String, val world: Int, val learn: Learn, val say: String, val stands: Boolean, val blocks: List<Brick>) {
    val width: Float = blocks.maxOf { it.x + it.w / 2 } - blocks.minOf { it.x - it.w / 2 }
    val height: Float = blocks.maxOf { it.y + it.h / 2 }
}

internal object Worlds { const val MEADOW = 0; const val BEACH = 1; const val SNOW = 2; const val SKY = 3; const val COUNT = 4 }

/** Couleurs des cubes : r o y g b p k w. */
internal const val BRICK_KEYS = "roygbpkw"

private class TowerBuilder(private val special: Int) {
    val out = ArrayList<Brick>()

    fun brick(x: Float, bottom: Float, z: Float, w: Float, h: Float, d: Float, key: Char, yaw: Float = 0f) {
        out.add(Brick(x, bottom + h / 2, z, w, h, d, yaw, if (key.isUpperCase()) special else Mat.WOOD, BRICK_KEYS.indexOf(key.lowercaseChar())))
    }

    /** Dessin de face : [rows] de haut en bas, cases de [cw] × [ch], profondeur [d]. */
    fun art(vararg rows: String, cw: Float = 1.2f, ch: Float = 1.2f, d: Float = 1.4f, x: Float = 0f, z: Float = 0f, bottom: Float = 0f, maxRun: Int = 4) {
        val cols = rows.maxOf { it.length }
        for ((i, row) in rows.withIndex()) {
            val y = bottom + (rows.size - 1 - i) * ch
            var c = 0
            while (c < row.length) {
                val k = row[c]
                if (k == '.' || k == ' ') { c++; continue }
                var e = c
                while (e < row.length && row[e] == k && e - c < maxRun) e++
                brick(x + (c + (e - c) / 2f - cols / 2f) * cw, y, z, (e - c) * cw, ch, d, k)
                c = e
            }
        }
    }

    /** Pilier de cubes de côté [s], de bas en haut. */
    fun pillar(x: Float, z: Float, keys: String, s: Float = 1.2f, bottom: Float = 0f) { for ((i, k) in keys.withIndex()) brick(x, bottom + i * s, z, s, s, s, k) }

    /** Couronne de [n] cubes de rayon [r], [layers] étages décalés d'un demi-cube. */
    fun ring(n: Int, r: Float, layers: List<String>, w: Float, h: Float, d: Float, bottom: Float = 0f) {
        for ((l, keys) in layers.withIndex()) for (i in 0 until n) {
            val a = (i + (l % 2) * 0.5f) / n * 2f * PI.toFloat()
            brick(sin(a) * r, bottom + l * h, cos(a) * r, w, h, d, keys[i % keys.length], a)
        }
    }
}

internal object Towers {
    private fun make(id: String, world: Int, learn: Learn, say: String = "", stands: Boolean = false, build: TowerBuilder.() -> Unit): Tower {
        val b = TowerBuilder(when (world) { Worlds.BEACH -> Mat.JELLY; Worlds.SNOW -> Mat.ICE; Worlds.SKY -> Mat.BALLOON; else -> Mat.WOOD })
        b.build()
        return Tower(id, world, learn, say, stands, b.out)
    }

    /** Les huit tours de chaque décor, de la plus simple à la plus grande. */
    val ALL: List<Tower> by lazy {
        listOf(
            // ---- la prairie : cubes de bois laqué
            make("m_first", Worlds.MEADOW, Learn.COUNT, stands = true) { art("rr", "yy", "gg", "bb", "oo", cw = 1.3f, ch = 1.15f, d = 1.6f) },
            make("m_1", Worlds.MEADOW, Learn.DIGIT, "1") { art(".rr.", "orr.", ".oo.", ".rr.", "oooo") },
            make("m_pyramid", Worlds.MEADOW, Learn.COUNT, stands = true) {
                val rows = listOf("bgyo", "rbg", "yp", "k")
                for ((l, s) in rows.withIndex()) for ((i, k) in s.withIndex()) brick((i - (s.length - 1) / 2f) * 1.55f, l * 1.4f, 0f, 1.4f, 1.4f, 1.4f, k)
            },
            make("m_2", Worlds.MEADOW, Learn.DIGIT, "2") { art("rroo", "...r", "oorr", "r...", "rroo") },
            make("m_gate", Worlds.MEADOW, Learn.COUNT, stands = true) {
                for (s in -1..1 step 2) pillar(s * 2.4f, 0f, "bobo", 1.25f)
                brick(0f, 5f, 0f, 6.4f, 0.9f, 1.5f, 'r')
                brick(-1.25f, 5.9f, 0f, 2.3f, 0.9f, 1.4f, 'g'); brick(1.25f, 5.9f, 0f, 2.3f, 0.9f, 1.4f, 'g')
                brick(0f, 6.8f, 0f, 2.4f, 0.9f, 1.3f, 'y')
            },
            make("m_triangle", Worlds.MEADOW, Learn.SHAPE, "TRIANGLE", stands = true) {
                art("....rr....", "...oooo...", "..yyyggg..", ".bbbbpppp.", "kkkrrrrooo", cw = 0.86f, ch = 1.2f)
            },
            make("m_3", Worlds.MEADOW, Learn.DIGIT, "3") { art("yyoo", "...y", ".ooy", "...o", "yyoo") },
            make("m_castle", Worlds.MEADOW, Learn.COUNT, stands = true) {
                for (sx in -1..1 step 2) for (sz in -1..1 step 2) pillar(sx * 2.5f, sz * 1.9f, "bgby", 1.3f)
                for (l in 0 until 2) {
                    for (s in -1..1 step 2) { brick(0f, l * 1.3f, s * 1.9f, 3.6f, 1.3f, 1f, if (l == 0) 'r' else 'o'); brick(s * 2.5f, l * 1.3f, 0f, 1f, 1.3f, 2.4f, if (l == 0) 'o' else 'r') }
                }
                for (i in -1..1) brick(i * 1.25f, 2.6f, 1.9f, 0.8f, 0.8f, 0.9f, 'y')
                pillar(0f, 0f, "pkpkr", 1.4f)
            },

            // ---- la plage : la gelée rebondit et tremble
            make("b_a", Worlds.BEACH, Learn.LETTER, "A") { art(".RR.", "r..r", "rRRr", "R..R", "r..r") },
            make("b_wobble", Worlds.BEACH, Learn.COUNT, stands = true) { art("rr", "GG", "yy", "BB", "oo", "KK", "bb", cw = 1.5f, ch = 0.95f, d = 2.2f) },
            make("b_4", Worlds.BEACH, Learn.DIGIT, "4") { art("g..G", "G..g", "ggGG", "...g", "...G") },
            make("b_heart", Worlds.BEACH, Learn.SHAPE, "HEART") { art(".RR.RR.", "rrrRRRR", "RRRRrrr", ".rrRRr.", "..RRr..", "...r...", cw = 1f, ch = 1.05f) },
            make("b_sand", Worlds.BEACH, Learn.COUNT, stands = true) {
                for (i in -2..2) brick(i * 1.45f, 0f, 0f, 1.35f, 1.35f, 2f, if (i % 2 == 0) 'y' else 'o')
                for (i in -1..1) brick(i * 1.6f, 1.35f, 0f, 1.45f, 1.35f, 1.7f, if (i == 0) 'O' else 'K')
                for (s in -1..1 step 2) { brick(s * 1.6f, 2.7f, 0f, 1.2f, 1.6f, 1.2f, 'y'); brick(s * 1.6f, 4.3f, 0f, 1f, 1f, 1f, 'R') }
                brick(0f, 2.7f, 0f, 1.3f, 1.3f, 1.3f, 'b'); brick(0f, 4f, 0f, 1.3f, 1.3f, 1.3f, 'B'); brick(0f, 5.3f, 0f, 1.1f, 1.1f, 1.1f, 'r')
            },
            make("b_b", Worlds.BEACH, Learn.LETTER, "B") { art("bbB.", "b..G", "ggG.", "B..g", "bbg.") },
            make("b_circle", Worlds.BEACH, Learn.SHAPE, "CIRCLE") { art("..kKk..", ".PP.pp.", "pp...PP", "KK...kk", ".kk.KK.", "..pPp..", cw = 0.95f, ch = 1f) },
            make("b_5", Worlds.BEACH, Learn.DIGIT, "5") { art("BBgg", "b...", "ggBB", "...g", "bbGG") },

            // ---- la neige : la glace glisse et vole en éclats
            make("s_6", Worlds.SNOW, Learn.DIGIT, "6") { art("bbPP", "p...", "PPbb", "b..P", "ppBB") },
            make("s_wall", Worlds.SNOW, Learn.COUNT, stands = true) {
                art("bbBBbb", ".WWww.", "bbBBbb", cw = 1.1f, ch = 1.1f, d = 1.5f)
                art("wwWWww", cw = 0.95f, ch = 1.0f, d = 1.3f, bottom = 3.3f)
            },
            make("s_moon", Worlds.SNOW, Learn.SHAPE, "MOON") { art("..yYY", ".yyy.", "YYy..", "yyY..", ".yyy.", "..YYy", cw = 1.1f, ch = 1.05f) },
            make("s_c", Worlds.SNOW, Learn.LETTER, "C") { art(".ggG", "G...", "g...", "G...", ".ggb") },
            make("s_domino", Worlds.SNOW, Learn.COUNT, stands = true) {
                // un chemin de dominos en arc : le premier fait tomber tous les autres
                val n = 14; val r = 4.6f; val keys = "roygbp"
                for (i in 0 until n) {
                    val a = (0.5f - i / (n - 1f)) * 1.5f * PI.toFloat()
                    val k = keys[i % keys.length]
                    brick(sin(a) * r, 0f, cos(a) * r - 1.5f, 0.42f, 2.5f, 1.3f, if (i % 4 == 2) k.uppercaseChar() else k, a)
                }
                pillar(0f, -1.5f, "WbW", 1.3f)
            },
            make("s_7", Worlds.SNOW, Learn.DIGIT, "7") { art("kkPP", "...k", "..pp", "..K.", "..kk") },
            make("s_hexagon", Worlds.SNOW, Learn.SHAPE, "HEXAGON") { art("..ggGG..", ".gg..GG.", "gG....gg", "GG....gg", ".Gg..gg.", "..ggGG..", cw = 0.9f, ch = 1.05f) },
            make("s_palace", Worlds.SNOW, Learn.COUNT, stands = true) {
                ring(8, 2.75f, listOf("bWbw", "wbWb", "bwbW"), 1.95f, 1.2f, 1f)
                pillar(0f, 0f, "pBpBk", 1.5f)
            },

            // ---- le ciel : les ballons éclatent, ou s'envolent
            make("k_8", Worlds.SKY, Learn.DIGIT, "8") { art("rrOO", "o..r", "OOrr", "r..O", "rroo") },
            make("k_bunch", Worlds.SKY, Learn.COUNT, stands = true) {
                art("gggg", cw = 1.3f, ch = 0.8f, d = 2f)
                art("R.Y.B", cw = 1.15f, ch = 1.3f, d = 1.3f, bottom = 0.8f)
                art("oooo", cw = 1.25f, ch = 0.7f, d = 1.9f, bottom = 2.1f)
                art("K.G", cw = 1.4f, ch = 1.3f, d = 1.3f, bottom = 2.8f)
                art("bbb", cw = 1.3f, ch = 0.7f, d = 1.7f, bottom = 4.1f)
                brick(0f, 4.8f, 0f, 1.5f, 1.5f, 1.5f, 'P')
            },
            make("k_e", Worlds.SKY, Learn.LETTER, "E") { art("ooYY", "y...", "ooY.", "Y...", "ooyy") },
            make("k_star", Worlds.SKY, Learn.SHAPE, "STAR") { art("...Y...", "..yyy..", "yyYYYoo", ".ooooY.", ".yYYoo.", "oo...yy", cw = 1f, ch = 1.05f) },
            make("k_9", Worlds.SKY, Learn.DIGIT, "9") { art("ooYY", "y..o", "YYoo", "...Y", "ooyy") },
            make("k_planks", Worlds.SKY, Learn.COUNT, stands = true) {
                // trois planches par étage, une fois en long, une fois en travers
                val keys = "rygbpo"
                for (l in 0 until 8) for (i in -1..1) {
                    val k = keys[(l + i + 1) % keys.length]
                    if (l % 2 == 0) brick(0f, l * 0.85f, i * 1.1f, 3.3f, 0.85f, 1.05f, k) else brick(i * 1.1f, l * 0.85f, 0f, 1.05f, 0.85f, 3.3f, k)
                }
            },
            make("k_rainbow", Worlds.SKY, Learn.COUNT) {
                art("rrrrrrrrr", "roooooooR", "royyyyyOr", "Roy...yor", "rOy...Yor", "roY...yoR", cw = 0.98f, ch = 1f, d = 1.3f)
            },
            make("k_castle", Worlds.SKY, Learn.COUNT, stands = true) {
                ring(6, 2.5f, listOf("pk", "kp", "pk"), 2.3f, 1.15f, 1.1f)
                for (i in 0 until 6) { val a = i / 6f * 2f * PI.toFloat(); brick(sin(a) * 2.5f, 3.45f, cos(a) * 2.5f, 1.25f, 1.25f, 1.25f, "RYGBOK"[i], a) }
                pillar(0f, 0f, "bgbgb", 1.4f)
                brick(0f, 7f, 0f, 1.6f, 1.6f, 1.6f, 'Y')
            }
        )
    }

    fun of(world: Int): List<Tower> = ALL.filter { it.world == world }
    fun byId(id: String): Tower? = ALL.firstOrNull { it.id == id }
}
