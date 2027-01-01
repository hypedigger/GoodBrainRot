package com.goodbrainrot.app.ui.sling

import com.goodbrainrot.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

// ===========================================================================
// Le lance-pastèque — les tours : quatre décors de onze tours, dont deux où ça bouge (voir SlingRides). Bêtes, monstres et drôles d'engins se lisent de face, depuis
// le lance-pierre. Un dessin en lettres = un étage par ligne ; des lettres identiques côte à côte font un seul grand cube ;
// une majuscule est dans la matière du décor (gelée, glace, ballon), une minuscule en bois laqué.
// ===========================================================================

/** Un cube : centre, côtés, quart de tour éventuel ([yaw], radians), matière et couleur (indice de [BRICKS]). */
internal class Brick(
    val x: Float, val y: Float, val z: Float, val w: Float, val h: Float, val d: Float, val yaw: Float, val mat: Int, val color: Int
) {
    val qy = sin(yaw * 0.5f); val qw = cos(yaw * 0.5f)
}

/** Un œil collé sur le cube [block] : écart au centre de sa face avant, rayon, et de combien il louche vers le nez. */
internal class Eye(val block: Int, val dx: Float, val dy: Float, val r: Float, val squint: Float)

/** [id] est enregistré chez l'enfant (étoiles) : ne jamais le changer. [name] : ce qu'elle représente (0 : une simple tour). [stands] : tient debout sans aide. */
internal class Tower(val id: String, val world: Int, val name: Int, val stands: Boolean, val blocks: List<Brick>, val eyes: List<Eye>, val rides: List<Ride> = emptyList()) {
    /** Place prise, trajets des supports mobiles compris. */
    val width: Float = max(blocks.maxOf { it.x + it.w / 2 } - blocks.minOf { it.x - it.w / 2 }, 2f * (rides.maxOfOrNull { it.span } ?: 0f))
    val height: Float = max(blocks.maxOf { it.y + it.h / 2 }, rides.maxOfOrNull { it.top } ?: 0f)
}

internal object Worlds { const val MEADOW = 0; const val BEACH = 1; const val SNOW = 2; const val SKY = 3; const val COUNT = 4 }

/** Couleurs des cubes : rouge, orange, jaune, vert, bleu, violet, rose, blanc, noir, brun. */
internal const val BRICK_KEYS = "roygbpkwdn"

private class TowerBuilder(private val special: Int) {
    val out = ArrayList<Brick>(); val eyes = ArrayList<Eye>(); val rides = ArrayList<Ride>()

    /** Les cubes posés par [load] voyagent sur ce support (voir [Ride]) ; ils se construisent à partir de son dessus, [Ride.y]. */
    fun ride(kind: Int, x: Float, y: Float, z: Float, w: Float, d: Float, reach: Float, period: Float, dir: Float = 1f, start: Float = 0f, rope: Float = 0f, frame: Float = 0f, load: TowerBuilder.() -> Unit) {
        val a = out.size; load(); rides.add(Ride(kind, x, y, z, w, d, reach, period, dir, start, rope, frame, a, out.size - a))
    }

    /** Deux yeux sur le dernier cube posé. */
    fun look(apart: Float, up: Float, r: Float) { val i = out.size - 1; eyes.add(Eye(i, -apart / 2, up, r, 0f)); eyes.add(Eye(i, apart / 2, up, r, 0f)) }

    /** La grille du dernier dessin : coin haut gauche, case. */
    private var gx = 0f; private var gy = 0f; private var gw = 1f; private var gh = 1f

    /** Un œil au milieu de la case ([col], [row]) du dernier dessin (des fractions vont très bien), de rayon [r]. */
    fun eye(col: Float, row: Float, r: Float = 0.42f, squint: Float = 0f) {
        val x = gx + (col + 0.5f) * gw; val y = gy - (row + 0.5f) * gh
        val i = out.indexOfFirst { kotlin.math.abs(it.x - x) <= it.w / 2 + 1e-3f && kotlin.math.abs(it.y - y) <= it.h / 2 + 1e-3f }
        eyes.add(Eye(i, x - out[i].x, y - out[i].y, r, squint))
    }
    /** Deux yeux de part et d'autre de la colonne [col]. */
    fun eyes(col: Float, row: Float, apart: Float, r: Float = 0.42f, squint: Float = 0f) { eye(col - apart / 2, row, r, squint); eye(col + apart / 2, row, r, -squint) }

    fun brick(x: Float, bottom: Float, z: Float, w: Float, h: Float, d: Float, key: Char, yaw: Float = 0f) {
        out.add(Brick(x, bottom + h / 2, z, w, h, d, yaw, if (key.isUpperCase()) special else Mat.WOOD, BRICK_KEYS.indexOf(key.lowercaseChar())))
    }

    /** Dessin de face : [rows] de haut en bas, cases de [cw] × [ch], profondeur [d]. */
    fun art(vararg rows: String, cw: Float = 1.2f, ch: Float = 1.2f, d: Float = 1.4f, x: Float = 0f, z: Float = 0f, bottom: Float = 0f, maxRun: Int = 4) {
        val cols = rows.maxOf { it.length }; gx = x - cols / 2f * cw; gy = bottom + rows.size * ch; gw = cw; gh = ch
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
    private fun make(id: String, world: Int, name: Int = 0, stands: Boolean = false, build: TowerBuilder.() -> Unit): Tower {
        val b = TowerBuilder(when (world) { Worlds.BEACH -> Mat.JELLY; Worlds.SNOW -> Mat.ICE; Worlds.SKY -> Mat.BALLOON; else -> Mat.WOOD })
        b.build()
        return Tower(id, world, name, stands, b.out, b.eyes, b.rides)
    }

    /** Les tours de chaque décor, de la plus simple à la plus grande ; la dernière est une réaction en chaîne. */
    val ALL: List<Tower> by lazy {
        listOf(
            // ---- la prairie : cubes de bois laqué
            make("m_first", Worlds.MEADOW, stands = true) { art("rr", "yy", "gg", "bb", "oo", cw = 1.3f, ch = 1.15f, d = 1.6f) },
            make("m_giraffe", Worlds.MEADOW, R.string.sling_t_giraffe) {
                art("..n.n...",
                    ".yyyyy..",
                    "wwyyyn..",
                    "...yny..",
                    "...nyy..",
                    "...yynyy",
                    "...nyyyn",
                    "...yynyy",
                    "...nn.nn",
                    cw = 0.95f, ch = 0.98f)
                eyes(3f, 1f, 1.5f)
            },
            make("m_pyramid", Worlds.MEADOW, stands = true) {
                val rows = listOf("bgyo", "rbg", "yp", "k")
                for ((l, s) in rows.withIndex()) for ((i, k) in s.withIndex()) brick((i - (s.length - 1) / 2f) * 1.55f, l * 1.4f, 0f, 1.4f, 1.4f, 1.4f, k)
            },
            make("m_cart", Worlds.MEADOW, stands = true) {
                ride(Ride.ROLL, 0f, 1f, 0f, 5.2f, 2.1f, 1.5f, 8f) {
                    art(".yy.", "kkkk", "o..o", "gggg", "r..r", "byyb", cw = 1.12f, ch = 0.98f, d = 1.5f, bottom = 1f)
                }
            },
            make("m_robot", Worlds.MEADOW, R.string.sling_t_robot) {
                art("...r...",
                    ".bbbbb.",
                    ".bbbbb.",
                    ".bwdwb.",
                    "..ddd..",
                    "orrrrro",
                    "o.ryr.o",
                    "..rrr..",
                    "..d.d..",
                    cw = 1.05f, ch = 0.98f)
                eyes(3f, 1.6f, 2.2f, 0.62f)
            },
            make("m_gate", Worlds.MEADOW, stands = true) {
                for (s in -1..1 step 2) pillar(s * 2.4f, 0f, "bobo", 1.25f)
                brick(0f, 5f, 0f, 6.4f, 0.9f, 1.5f, 'r')
                brick(-1.25f, 5.9f, 0f, 2.3f, 0.9f, 1.4f, 'g'); brick(1.25f, 5.9f, 0f, 2.3f, 0.9f, 1.4f, 'g')
                brick(0f, 6.8f, 0f, 2.4f, 0.9f, 1.3f, 'y')
            },
            make("m_cow", Worlds.MEADOW, R.string.sling_t_cow) {
                art(".y.....y.",
                    "kwwwwdddk",
                    ".wwwwddd.",
                    ".wwwwwww.",
                    ".kkkkkkk.",
                    ".kdkkkdk.",
                    "..kkkkk..",
                    "wwddwwwdw",
                    ".ww...ww.",
                    cw = 0.95f, ch = 0.98f)
                eyes(4f, 1.9f, 2.6f, 0.66f, 0.8f)
            },
            make("m_hen", Worlds.MEADOW, R.string.sling_t_hen) {
                art("..rr.....",
                    ".wwww...r",
                    "oowww..ww",
                    ".rwwww.ww",
                    "..wwwwwww",
                    "..wwooww.",
                    "...wwwww.",
                    "....o.o..",
                    "...oo.oo.",
                    cw = 0.95f, ch = 0.98f)
                eyes(2.6f, 1.2f, 1.2f, 0.46f)
            },
            make("m_castle", Worlds.MEADOW, stands = true) {
                for (sx in -1..1 step 2) for (sz in -1..1 step 2) pillar(sx * 2.5f, sz * 1.9f, "bgby", 1.3f)
                for (l in 0 until 2) {
                    for (s in -1..1 step 2) { brick(0f, l * 1.3f, s * 1.9f, 3.6f, 1.3f, 1f, if (l == 0) 'r' else 'o'); brick(s * 2.5f, l * 1.3f, 0f, 1f, 1.3f, 2.4f, if (l == 0) 'o' else 'r') }
                }
                for (i in -1..1) brick(i * 1.25f, 2.6f, 1.9f, 0.8f, 0.8f, 0.9f, 'y')
                pillar(0f, 0f, "pkpkr", 1.4f)
            },
            make("m_peek", Worlds.MEADOW, stands = true) {
                // trois bêtes sortent de derrière le mur chacune à son tour
                art("g.oo.oo.g", "yyggyyggyy", cw = 0.92f, ch = 1.1f, d = 1.1f, z = 2f)
                for (i in 0 until 3) ride(Ride.LIFT, (i - 1) * 2.9f, 1.35f, -0.3f, 1.75f, 1.5f, 1.3f, 12f, start = floatArrayOf(-0.9f, 0.9f, -0.2f)[i], dir = if (i == 2) 1f else -1f) {
                    val x = (i - 1) * 2.9f; val c = "ngk"[i]
                    brick(x, 1.35f, -0.3f, 1.55f, 1.1f, 1.3f, c); brick(x, 2.45f, -0.3f, 1.65f, 1.15f, 1.3f, c); look(0.74f, 0.08f, 0.34f)
                    if (i == 1) brick(x, 3.6f, -0.3f, 1f, 0.55f, 1f, 'r') else for (s in -1..1 step 2) brick(x + s * 0.55f, 3.6f, -0.3f, 0.45f, 0.5f, 0.6f, c)
                }
            },
            make("m_giants", Worlds.MEADOW, R.string.sling_t_giants, stands = true) {
                // chaque domino en renverse un plus grand ; le géant s'abat sur la pyramide
                var z = 5.4f; var h = 1.3f; val keys = "roygbpkr"
                for (k in keys) { brick(0f, 0f, z, maxOf(1.2f, h * 0.62f), h, h * 0.17f, k); z -= h * 0.56f; h *= 1.22f }
                val back = z - 1.1f; for ((l, s) in listOf("ygy", "og", "r").withIndex()) for ((i, k) in s.withIndex()) brick((i - (s.length - 1) / 2f) * 1.35f, l * 1.25f, back, 1.25f, 1.25f, 1.25f, k)
            },

            // ---- la plage : la gelée rebondit et tremble
            make("b_octopus", Worlds.BEACH, R.string.sling_t_octopus) {
                art("...PPP...",
                    "..PpppP..",
                    ".ppppppp.",
                    ".ppppppp.",
                    ".pppdppp.",
                    "PpPpPpPpP",
                    "p.P.p.P.p",
                    "P.p.P.p.P",
                    cw = 0.95f, ch = 0.98f)
                eyes(4f, 2.6f, 2.4f, 0.70f)
            },
            make("b_wobble", Worlds.BEACH, stands = true) { art("rr", "GG", "yy", "BB", "oo", "KK", "bb", cw = 1.5f, ch = 0.95f, d = 2.2f) },
            make("b_ducks", Worlds.BEACH, stands = true) {
                // le stand de la fête : des canards glissent derrière les vagues, l'étage du fond dans l'autre sens
                art("B...B", cw = 1.7f, ch = 1.2f, d = 1.1f, z = 2f, maxRun = 1)
                fun duck(x: Float, y: Float, z: Float) { brick(x, y, z, 1.7f, 0.9f, 1.2f, 'y'); brick(x + 0.30f, y + 0.9f, z, 1.05f, 1f, 1.1f, 'y'); look(0.46f, 0.12f, 0.22f); brick(x - 0.54f, y + 0.9f, z, 0.56f, 0.42f, 0.7f, 'o') }
                ride(Ride.SLIDE, 0f, 1.3f, 0f, 6f, 1.5f, 1.0f, 8.5f) { for (i in -1..1) duck(i * 1.88f, 1.3f, 0f) }
                ride(Ride.SLIDE, 0f, 3.4f, -2.4f, 4f, 1.5f, 1.1f, 8.5f, dir = -1f) { for (s in -1..1 step 2) duck(s * 0.95f, 3.4f, -2.4f) }
            },
            make("b_icecream", Worlds.BEACH, R.string.sling_t_icecream) {
                art("...R...",
                    "..KKK..",
                    ".kkkkk.",
                    ".wwwww.",
                    "ooooooo",
                    ".nonon.",
                    "..ono..",
                    "..non..",
                    "...o...",
                    cw = 1.0f, ch = 0.98f)
                eyes(3f, 2.4f, 1.9f, 0.52f)
            },
            make("b_heart", Worlds.BEACH, R.string.shape_heart) { art(".RR.RR.", "rrrRRRR", "RRRRrrr", ".rrRRr.", "..RRr..", "...r...", cw = 1f, ch = 1.05f); eyes(3f, 1.4f, 2.4f, 0.55f) },
            make("b_sand", Worlds.BEACH, stands = true) {
                for (i in -2..2) brick(i * 1.45f, 0f, 0f, 1.35f, 1.35f, 2f, if (i % 2 == 0) 'y' else 'o')
                for (i in -1..1) brick(i * 1.6f, 1.35f, 0f, 1.45f, 1.35f, 1.7f, if (i == 0) 'O' else 'K')
                for (s in -1..1 step 2) { brick(s * 1.6f, 2.7f, 0f, 1.2f, 1.6f, 1.2f, 'y'); brick(s * 1.6f, 4.3f, 0f, 1f, 1f, 1f, 'R') }
                brick(0f, 2.7f, 0f, 1.3f, 1.3f, 1.3f, 'b'); brick(0f, 4f, 0f, 1.3f, 1.3f, 1.3f, 'B'); brick(0f, 5.3f, 0f, 1.1f, 1.1f, 1.1f, 'r')
            },
            make("b_crab", Worlds.BEACH, R.string.sling_t_crab) {
                art("r.r.....r.r",
                    "rrr.r.r.rrr",
                    ".r..r.r..r.",
                    ".rRRRRRRRr.",
                    "..rrrrrrr..",
                    "..rwwwwwr..",
                    ".r.r.r.r.r.",
                    cw = 1.0f, ch = 1.05f)
                eyes(5f, 1f, 2f, 0.60f)
            },
            make("b_duck", Worlds.BEACH, R.string.sling_t_duck) {
                art("...yyy...",
                    "..yyyyy..",
                    ".dddyddd.",
                    ".dddyddd.",
                    "..ooooo..",
                    "..yyyyy..",
                    "yYYYYYYYy",
                    "yYYYYYYYy",
                    ".yyyyyyy.",
                    cw = 0.95f, ch = 0.98f)
            },
            make("b_whale", Worlds.BEACH, R.string.sling_t_whale) {
                art("..B.B.....",
                    "...B......",
                    ".bbbbb...b",
                    "bbbbbbb.bb",
                    "bbbbbbbbb.",
                    "wwwwbbbbb.",
                    ".wwwwwbb..",
                    cw = 1.0f, ch = 1.05f)
                eyes(2.2f, 3f, 1.9f, 0.55f)
            },
            make("b_cart", Worlds.BEACH, stands = true) {
                ride(Ride.ROLL, 0f, 1f, 0f, 6.2f, 2.2f, 1.6f, 8f, dir = -1f) {
                    art("..rr..", "..KK..", ".bBBb.", "GGGGGG", "rr..rr", "oKKKKo", "yyYYyy", cw = 0.95f, ch = 0.95f, d = 1.6f, bottom = 1f, maxRun = 3)
                }
            },
            make("b_spiral", Worlds.BEACH, R.string.sling_t_spiral, stands = true) {
                // la vague de dominos s'enroule jusqu'à la tour de gelée
                var a = 0.35f; var i = 0; val keys = "roygbpk"; val end = 3.5f * PI.toFloat()
                while (a < end) { val r = 4.9f - 3.0f * a / end; brick(sin(a) * r, 0f, cos(a) * r, 0.40f, 2.2f, 1.10f, keys[i++ % keys.length], a); a += 1.15f / r }
                pillar(0f, 0f, "KyByR", 1.15f)
            },

            // ---- la neige : la glace glisse et vole en éclats
            make("s_snowman", Worlds.SNOW, R.string.sling_t_snowman) {
                art("..ddd..",
                    ".ddddd.",
                    "..www..",
                    "..wow..",
                    ".rrrrr.",
                    ".WwdwW.",
                    "WwwwwwW",
                    "WwwdwwW",
                    ".WwwwW.",
                    cw = 1.05f, ch = 0.98f)
                eyes(3f, 2f, 1.3f, 0.45f)
            },
            make("s_wall", Worlds.SNOW, stands = true) {
                art("bbBBbb", ".WWww.", "bbBBbb", cw = 1.1f, ch = 1.1f, d = 1.5f)
                art("wwWWww", cw = 0.95f, ch = 1.0f, d = 1.3f, bottom = 3.3f)
            },
            make("s_swing", Worlds.SNOW, stands = true) {
                ride(Ride.SWING, 0f, 1.9f, 0f, 5f, 1.8f, 1.3f, 6.5f, rope = 4.5f, frame = 4.2f) {
                    art(".rr.", ".WW.", "obbo", "bWWb", cw = 1.0f, ch = 0.95f, d = 1.5f, bottom = 1.9f)
                }
            },
            make("s_moon", Worlds.SNOW, R.string.shape_moon) { art("..yYY", ".yyy.", "YYy..", "yyY..", ".yyy.", "..YYy", cw = 1.1f, ch = 1.05f); eye(1.9f, 1.4f, 0.50f) },
            make("s_penguin", Worlds.SNOW, R.string.sling_t_penguin) {
                art("..ddd..",
                    ".ddddd.",
                    ".dwwwd.",
                    ".doood.",
                    "ddwwwdd",
                    "dwWWWwd",
                    "dwWWWwd",
                    ".dwwwd.",
                    ".oo.oo.",
                    cw = 1.05f, ch = 0.98f)
                eyes(3f, 1.8f, 1.5f, 0.60f)
            },
            make("s_domino", Worlds.SNOW, stands = true) {
                // un chemin de dominos en arc : le premier fait tomber tous les autres
                val n = 14; val r = 4.6f; val keys = "roygbp"
                for (i in 0 until n) {
                    val a = (0.5f - i / (n - 1f)) * 1.5f * PI.toFloat()
                    val k = keys[i % keys.length]
                    brick(sin(a) * r, 0f, cos(a) * r - 1.5f, 0.42f, 2.5f, 1.3f, if (i % 4 == 2) k.uppercaseChar() else k, a)
                }
                pillar(0f, -1.5f, "WbW", 1.3f)
            },
            make("s_cyclops", Worlds.SNOW, R.string.sling_t_cyclops) {
                art("y.......y",
                    ".y.bbb.y.",
                    ".ppbbbpp.",
                    ".ppbbbpp.",
                    ".bbbbbbb.",
                    "bbwdwdwbb",
                    "bBBBBBBBb",
                    ".bBBBBBb.",
                    ".pp...pp.",
                    cw = 0.95f, ch = 0.98f)
                eye(4f, 2.4f, 1.25f)
            },
            make("s_mammoth", Worlds.SNOW, R.string.sling_t_mammoth) {
                art("...nnn...",
                    "..nnnnn..",
                    "onnnnnnno",
                    "oonnnnnoo",
                    "nWnnnnnWn",
                    "nW.nnn.Wn",
                    "n.WnnnW.n",
                    "n..nnn..n",
                    "dd.nnn.dd",
                    cw = 0.95f, ch = 0.98f)
                eyes(4f, 2.3f, 2.6f, 0.52f)
            },
            make("s_palace", Worlds.SNOW, stands = true) {
                ring(8, 2.75f, listOf("bWbw", "wbWb", "bwbW"), 1.95f, 1.2f, 1f)
                pillar(0f, 0f, "pBpBk", 1.5f)
            },
            make("s_carts", Worlds.SNOW, stands = true) {
                // deux chariots se croisent : le petit devant, le grand derrière
                ride(Ride.ROLL, 0f, 1f, 1.7f, 4.4f, 1.8f, 1.7f, 8f) { art(".ww.", "bWWb", "WbbW", cw = 1.0f, ch = 0.95f, d = 1.4f, z = 1.7f, bottom = 1f) }
                ride(Ride.ROLL, 0f, 1f, -1.9f, 4.4f, 1.8f, 1.7f, 8f, dir = -1f) { art(".kk.", "pppp", "W..W", "bbbb", "w..w", "pWWp", cw = 1.0f, ch = 0.95f, d = 1.4f, z = -1.9f, bottom = 1f) }
            },
            make("s_fan", Worlds.SNOW, R.string.sling_t_fan, stands = true) {
                // un domino en renverse deux, qui en renversent trois…
                var z = 4.6f; val keys = "royg"
                for (r in 0 until 6) { val h = 1.7f + 0.5f * r; for (i in 0..r) brick((i - r / 2f) * 1.5f, 0f, z, 1.25f, h, 0.40f, if (r == 5) (if (i % 2 == 0) 'B' else 'W') else (keys + "p")[r]); z -= h * 0.56f }
            },

            // ---- le ciel : les ballons éclatent, ou s'envolent
            make("k_rocket", Worlds.SKY, R.string.sling_t_rocket) {
                art("...r...",
                    "..rrr..",
                    "..www..",
                    "..wbw..",
                    "..www..",
                    ".rwbwr.",
                    "rrwwwrr",
                    "r.ddd.r",
                    "..OYO..",
                    cw = 1.05f, ch = 0.98f)
            },
            make("k_bunch", Worlds.SKY, stands = true) {
                art("gggg", cw = 1.3f, ch = 0.8f, d = 2f)
                art("R.Y.B", cw = 1.15f, ch = 1.3f, d = 1.3f, bottom = 0.8f)
                art("oooo", cw = 1.25f, ch = 0.7f, d = 1.9f, bottom = 2.1f)
                art("K.G", cw = 1.4f, ch = 1.3f, d = 1.3f, bottom = 2.8f)
                art("bbb", cw = 1.3f, ch = 0.7f, d = 1.7f, bottom = 4.1f)
                brick(0f, 4.8f, 0f, 1.5f, 1.5f, 1.5f, 'P')
            },
            make("k_swing", Worlds.SKY, stands = true) {
                for (s in -1..1 step 2) ride(Ride.SWING, s * 1.55f, 1.7f, 0f, 2.5f, 1.6f, 0.9f, 6f, rope = 4.6f, frame = if (s < 0) 4.1f else 0f) {
                    val x = s * 1.55f          // (côte à côte et du même pas : un tir tout droit ne passe pas entre les deux)
                    brick(x, 1.7f, 0f, 2f, 0.75f, 1.4f, if (s < 0) 'o' else 'b'); brick(x, 2.45f, 0f, 1.35f, 1.3f, 1.3f, if (s < 0) 'Y' else 'K')
                    brick(x, 3.75f, 0f, 1.9f, 0.6f, 1.4f, if (s < 0) 'g' else 'p'); for (q in -1..1 step 2) brick(x + q * 0.5f, 4.35f, 0f, 0.9f, 0.9f, 0.9f, if (q < 0) 'R' else 'B')
                }
            },
            make("k_alien", Worlds.SKY, R.string.sling_t_alien) {
                art("...g...g...",
                    "...ggggg...",
                    "...ggggg...",
                    "....gdg....",
                    "....ggg....",
                    "..bbbbbbb..",
                    "ppYpYpYpYpp",
                    "..ddddddd..",
                    "...o...o...",
                    cw = 0.95f, ch = 0.98f)
                eyes(5f, 1.8f, 3.2f, 0.50f); eye(5f, 1.2f, 0.62f)
            },
            make("k_star", Worlds.SKY, R.string.shape_star) { art("...Y...", "..yyy..", "yyYYYoo", ".ooooY.", ".yYYoo.", "oo...yy", cw = 1f, ch = 1.05f); eyes(3f, 2.6f, 1.6f, 0.50f) },
            make("k_unicorn", Worlds.SKY, R.string.sling_t_unicorn) {
                art("..y.......",
                    "..y.rr....",
                    ".wwwwoo...",
                    "wwwwwyy...",
                    "kkwwwgg..R",
                    "...wwbbwwO",
                    "...wwwwwwY",
                    "...wwwwwwG",
                    "...ww..ww.",
                    cw = 0.95f, ch = 0.98f)
                eyes(2.3f, 2.4f, 1.7f, 0.48f)
            },
            make("k_planks", Worlds.SKY, stands = true) {
                // trois planches par étage, une fois en long, une fois en travers
                val keys = "rygbpo"
                for (l in 0 until 8) for (i in -1..1) {
                    val k = keys[(l + i + 1) % keys.length]
                    if (l % 2 == 0) brick(0f, l * 0.85f, i * 1.1f, 3.3f, 0.85f, 1.05f, k) else brick(i * 1.1f, l * 0.85f, 0f, 1.05f, 0.85f, 3.3f, k)
                }
            },
            make("k_rainbow", Worlds.SKY) {
                art("rrrrrrrrr", "roooooooR", "royyyyyOr", "Roy...yor", "rOy...Yor", "roY...yoR", cw = 0.98f, ch = 1f, d = 1.3f)
            },
            make("k_castle", Worlds.SKY, stands = true) {
                ring(6, 2.5f, listOf("pk", "kp", "pk"), 2.3f, 1.15f, 1.1f)
                for (i in 0 until 6) { val a = i / 6f * 2f * PI.toFloat(); brick(sin(a) * 2.5f, 3.45f, cos(a) * 2.5f, 1.25f, 1.25f, 1.25f, "RYGBOK"[i], a) }
                pillar(0f, 0f, "bgbgb", 1.4f)
                brick(0f, 7f, 0f, 1.6f, 1.6f, 1.6f, 'Y')
            },
            make("k_fair", Worlds.SKY, stands = true) {
                // toute la fête : un chariot devant, deux curieux qui sortent derrière lui
                ride(Ride.ROLL, 0f, 1f, 1.5f, 4.8f, 2f, 1.5f, 8f) { art("pppp", "R..B", "oooo", "g..g", "bYYb", cw = 1.08f, ch = 0.98f, d = 1.5f, z = 1.5f, bottom = 1f) }
                for (s in -1..1 step 2) ride(Ride.LIFT, s * 3.1f, 2.3f, -1.8f, 1.75f, 1.5f, 1.5f, 13f, start = s * 0.85f, dir = -s.toFloat()) {
                    val x = s * 3.1f; val c = if (s < 0) 'g' else 'k'
                    brick(x, 2.3f, -1.8f, 1.55f, 1.1f, 1.3f, c); brick(x, 3.4f, -1.8f, 1.65f, 1.2f, 1.3f, c); look(0.74f, 0.08f, 0.36f); brick(x, 4.6f, -1.8f, 0.9f, 0.9f, 0.9f, if (s < 0) 'p' else 'y')
                }
            },
            make("k_bridge", Worlds.SKY, R.string.sling_t_bridge, stands = true) {
                // un ballon éclate, le pont penche, et toute la file de dominos suit
                for (i in 0 until 6) brick((i - 2.5f) * 1.62f, 0f, 0f, 1.3f, 1.3f, 1.3f, "RYGBPK"[i])
                for (i in -1..1) brick(i * 3.24f, 1.3f, 0f, 3.16f, 0.5f, 2.2f, if (i == 0) 'w' else 'n')
                for (i in 0 until 8) brick((i - 3.5f) * 1.15f, 1.8f, 0f, 0.40f, 2.3f, 1.3f, "roygbpkr"[i])
            }
        )
    }

    fun of(world: Int): List<Tower> = ALL.filter { it.world == world }
    fun byId(id: String): Tower? = ALL.firstOrNull { it.id == id }
}
