package com.goodbrainrot.app.ui.shmup

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.goodbrainrot.app.R
import kotlin.math.max

// Crimson Sky : sprites dessinés en texte (vaisseaux, ennemis) et thèmes de niveau.

/** Sprite du vaisseau choisi (BRAINROT est dessiné via le logo, fallback ici). */
private fun shipSprite(ship: ShShip): Sprite = when (ship) {
    ShShip.VULCAN -> SPR_SHIP
    ShShip.SPREAD -> SPR_SHIP_SPREAD
    ShShip.LASER -> SPR_SHIP_LASER
    ShShip.BEE -> SPR_SHIP_SPREAD
    ShShip.BRAINROT -> SPR_SHIP
}

internal fun shadeColor(ch: Char, base: Color): Color? = when (ch) {
    '#' -> base.darken(0.80f)   // contour quasi noir teinté
    'D' -> base.darken(0.45f)   // ombre
    'M' -> base                 // teinte
    'L' -> base.lighten(0.30f)  // clair
    'H' -> base.lighten(0.62f)  // reflet
    'C' -> CYAN                 // verrière
    'c' -> CYAN.darken(0.40f)
    'O' -> ORANGE               // réacteur
    'Y' -> GOLD
    'W' -> Color.White
    else -> null
}

internal class PSprite(val rows: List<String>) { val w = rows.maxOf { it.length }; val h = rows.size }

private fun DrawScope.drawShaded(sp: PSprite, cx: Float, cy: Float, pixel: Float, base: Color, flash: Boolean) {
    val ox = cx - sp.w * pixel / 2f
    val oy = cy - sp.h * pixel / 2f
    for (r in 0 until sp.h) {
        val row = sp.rows[r]
        for (c in 0 until sp.w) {
            val ch = if (c < row.length) row[c] else '.'
            if (ch == '.') continue
            val color = if (flash) Color.White else (shadeColor(ch, base) ?: continue)
            drawRect(color, topLeft = Offset(ox + c * pixel, oy + r * pixel), size = Size(pixel + 0.7f, pixel + 0.7f))
        }
    }
}

// --- Sprites détaillés (top-lit : reflets en haut-gauche, ombres en bas-droite) ---

private val PS_SHIP = PSprite(listOf(
    "       WW       ",
    "      #MM#      ",
    "      #HM#      ",
    "     #MLLM#     ",
    "     #MCCM#     ",
    "    #MHCCMM#    ",
    "    #MLCCLM#    ",
    "   #MHLCCLMD#   ",
    "   #MMLCCLMD#   ",
    "  #MHMLCCLMMD#  ",
    "  #MHMMCCMMMD#  ",
    " #MDMMMCCMMMDD# ",
    "#MDMMMMMMMMMMDD#",
    "##DMMMMMMMMMMD##",
    " ##DMMMMMMMMD## ",
    "  #DMMDMMDMMD#  ",
    "   #DOO..OOD#   ",
    "    YO....OY    "
))

private val PS_DRONE = PSprite(listOf(
    "..#MMMMM#..",
    ".#MHMMMDM#.",
    "#MHMMMMMDM#",
    "#MMMWWWMMM#",
    "#MMWCcCWMM#",
    "#DMMWWWMMD#",
    ".#DMMMMMD#.",
    "..#DMMMD#..",
    "...#MDM#...",
    "....#D#...."
))

private val PS_INTER = PSprite(listOf(
    "...#MMM#...",
    "..#MHMDM#..",
    ".#MMMMMMM#.",
    ".#MMWCWMM#.",
    "#MMMWWWMMM#",
    "#DM#MMM#MD#",
    "..#MMMMM#..",
    "...#MMM#...",
    "..#D#.#D#..",
    ".#D#...#D#."
))

internal class Sprite(val rows: List<String>, val palette: Map<Char, Color>) {
    val w = rows.maxOf { it.length }
    val h = rows.size
}

private fun DrawScope.drawSprite(sp: Sprite, cx: Float, cy: Float, pixel: Float, glow: Color, flash: Boolean) {
    drawCircle(glow.copy(alpha = 0.16f), radius = max(sp.w, sp.h) * pixel * 0.6f, center = Offset(cx, cy))
    val ox = cx - sp.w * pixel / 2f
    val oy = cy - sp.h * pixel / 2f
    for (r in 0 until sp.h) {
        val row = sp.rows[r]
        for (c in 0 until sp.w) {
            val ch = if (c < row.length) row[c] else '.'
            if (ch == '.') continue
            val color = if (flash) Color.White else (sp.palette[ch] ?: continue)
            drawRect(color, topLeft = Offset(ox + c * pixel, oy + r * pixel), size = Size(pixel + 0.6f, pixel + 0.6f))
        }
    }
}

/** Vaisseau « héros » détaillé (affiché en grand sur l'écran de félicitations). */
private val SPR_HERO = Sprite(
    listOf(
        "       WW       ",
        "      KRRK      ",
        "      KRRK      ",
        "     KRLLRK     ",
        "     KRCCRK     ",
        "    KRRCCRRK    ",
        "    KRLCCLRK    ",
        "   KRRLCCLRRK   ",
        "   KRRLCCLRRK   ",
        "  KRRRLCCLRRRK  ",
        "  KRRRRCCRRRRK  ",
        " KRrRRRCCRRRrRK ",
        "KRrRRRRRRRRRRrRK",
        "KKrRRRRRRRRRRrKK",
        " KKrRRRRRRRRrKK ",
        "  KGRRrRRrRRGK  ",
        "   KGOO  OOGK   ",
        "    YO    OY    "
    ),
    mapOf(
        'K' to Color(0xFF240610), 'R' to CRIM, 'r' to Color(0xFF9E2238),
        'L' to Color(0xFFFF89A2), 'C' to CYAN, 'W' to Color.White,
        'O' to ORANGE, 'Y' to GOLD, 'G' to Color(0xFF3A3550)
    )
)

private val SPR_SHIP = Sprite(
    listOf(
        "....A....",
        "...AAA...",
        "...BCB...",
        "..BBBBB..",
        ".BBBCBBB.",
        "BBBBBBBBB",
        "BB.BBB.BB",
        "D..BBB..D",
        "....D...."
    ),
    mapOf('A' to CYAN_HOT, 'B' to CRIM, 'C' to CYAN, 'D' to ORANGE)
)

// SPREAD : ailes larges, vert → couvre l'écran
private val SPR_SHIP_SPREAD = Sprite(
    listOf(
        "....A....",
        "...ACA...",
        "..GGCGG..",
        ".GGGGGGG.",
        "GGGGGGGGG",
        "GG.GGG.GG",
        "G.G.G.G.G",
        "...G.G...",
        "..E...E.."
    ),
    mapOf('A' to CYAN_HOT, 'G' to GREEN, 'C' to Color.White, 'E' to ORANGE)
)

// LASER : fuselage étroit et pointu, cyan → tir concentré
private val SPR_SHIP_LASER = Sprite(
    listOf(
        "....A....",
        "....A....",
        "...ACA...",
        "...BCB...",
        "..BBCBB..",
        "..BB.BB..",
        ".B.BBB.B.",
        "...B.B...",
        "....E...."
    ),
    mapOf('A' to CYAN_HOT, 'B' to CYAN, 'C' to Color.White, 'E' to ORANGE)
)

private val SPR_DRONE = Sprite(
    listOf(
        "PP...PP",
        "PPP.PPP",
        ".PPPPP.",
        ".PWWWP.",
        "..PPP..",
        "..P.P..",
        ".P...P."
    ),
    mapOf('P' to PURPLE, 'W' to PINK)
)

private val SPR_INTER = Sprite(
    listOf(
        "...R...",
        "..RRR..",
        ".RRYRR.",
        "RRRRRRR",
        "RR.R.RR",
        ".R.R.R.",
        ".R...R."
    ),
    mapOf('R' to ORANGE, 'Y' to GOLD)
)

// --- Ennemis uniques par niveau (2 à 5). Le niveau 1 réutilise SPR_DRONE/SPR_INTER. ---

private val SPR_DRONE_2 = Sprite(listOf(
    ".G.G.G.", "GGGGGGG", ".GGWGG.", "GGWWWGG", ".GGWGG.", "G.GGG.G", ".G...G."
), mapOf('G' to E_GRN, 'W' to E_LIME))
private val SPR_INTER_2 = Sprite(listOf(
    "..W.W..", ".WGGGW.", "WGGGGGW", "WGGYGGW", ".WGGGW.", "..WGW..", "...W..."
), mapOf('G' to E_GRN, 'W' to E_LIME, 'Y' to GOLD))

private val SPR_DRONE_3 = Sprite(listOf(
    "...B...", "..BBB..", ".BBWBB.", "BBWWWBB", ".BBWBB.", "..BBB..", "...B..."
), mapOf('B' to E_ICE, 'W' to E_ICEW))
private val SPR_INTER_3 = Sprite(listOf(
    "...B...", "..BWB..", ".BWWWB.", "BBWBWBB", ".B.B.B.", ".B...B.", "B.....B"
), mapOf('B' to E_ICE, 'W' to E_ICEW))

private val SPR_DRONE_4 = Sprite(listOf(
    "R.RRR.R", ".RRRRR.", "RRWWWRR", "RWYYYWR", "RRWWWRR", ".RRRRR.", "R..R..R"
), mapOf('R' to E_LAVA, 'W' to E_LAVADK, 'Y' to E_LYEL))
private val SPR_INTER_4 = Sprite(listOf(
    "...Y...", "..YRY..", ".YRRRY.", "RRRYRRR", "R.RRR.R", ".R.R.R.", "R..R..R"
), mapOf('R' to E_LAVA, 'Y' to E_LYEL))

private val SPR_DRONE_5 = Sprite(listOf(
    ".V.V.V.", "VVVVVVV", "VVMWMVV", "VMWWWMV", "VVMWMVV", ".VVVVV.", "..V.V.."
), mapOf('V' to E_VIO, 'M' to E_MAG, 'W' to Color.White))
private val SPR_INTER_5 = Sprite(listOf(
    "M.....M", "MM...MM", "MVV.VVM", "MVVWVVM", "MVV.VVM", ".MVVVM.", "..M.M.."
), mapOf('V' to E_VIO, 'M' to E_MAG, 'W' to Color.White))

/** Thème visuel d'un niveau : fond, étoiles et ennemis propres. */
internal class LevelTheme(
    val bg: List<Color>, val star: Color,
    val drone: Sprite, val inter: Sprite,
    val droneColor: Color, val interColor: Color
)

private val LEVEL_THEMES = listOf(
    // 1 — Crépuscule cramoisi
    LevelTheme(listOf(Color(0xFF1A0716), Color(0xFF2A0A22), Color(0xFF090512)), Color.White,
        SPR_DRONE, SPR_INTER, PURPLE, ORANGE),
    // 2 — Jungle toxique
    LevelTheme(listOf(Color(0xFF07160C), Color(0xFF0C2A16), Color(0xFF04120A)), E_LIME,
        SPR_DRONE_2, SPR_INTER_2, E_GRN, E_LIME),
    // 3 — Glacier
    LevelTheme(listOf(Color(0xFF07101E), Color(0xFF0C1E3A), Color(0xFF040A16)), E_ICEW,
        SPR_DRONE_3, SPR_INTER_3, E_ICE, E_ICE),
    // 4 — Magma
    LevelTheme(listOf(Color(0xFF1E0A06), Color(0xFF320E08), Color(0xFF120503)), Color(0xFFFFC28A),
        SPR_DRONE_4, SPR_INTER_4, E_LAVA, E_LAVA),
    // 5 — Vide violet
    LevelTheme(listOf(Color(0xFF120620), Color(0xFF1E0A34), Color(0xFF08040F)), Color(0xFFE6B8FF),
        SPR_DRONE_5, SPR_INTER_5, E_VIO, E_MAG),
    // 6 — Doré (caché) : recycle les ennemis, thème or/noir
    LevelTheme(listOf(Color(0xFF141006), Color(0xFF241A06), Color(0xFF0A0803)), Color(0xFFFFE9A0),
        SPR_DRONE_5, SPR_INTER_4, GOLD, E_LYEL)
)

internal fun levelTheme(level: Int): LevelTheme = LEVEL_THEMES[(level - 1).coerceIn(0, LEVEL_THEMES.size - 1)]
