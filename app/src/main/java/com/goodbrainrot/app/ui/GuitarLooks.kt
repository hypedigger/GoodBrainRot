package com.goodbrainrot.app.ui

import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------------------------
// Apparence des guitares : une « fiche » par style (forme de caisse, bois, vernis, micros, cordes,
// effets au toucher). Le dessin lui-même est dans GuitarSkin.kt ; ici, uniquement les choix.
// ---------------------------------------------------------------------------------------------

// formes de caisse
internal const val GB_ACOUSTIC = 0   // épaules rondes, rosace
internal const val GB_STRAT = 1      // deux cornes arrondies
internal const val GB_TELE = 2       // une petite corne
internal const val GB_LP = 3         // pan coupé pointu, table bombée
internal const val GB_V = 4          // pointes
internal const val GB_UKE = 5        // petite caisse en huit
internal const val GB_BASS = 6       // longue corne

// repères de touche
internal const val GI_DOT = 0
internal const val GI_STAR = 1
internal const val GI_BLOCK = 2
internal const val GI_FIN = 3
internal const val GI_DIAMOND = 4

// micros
internal const val GP_NONE = 0
internal const val GP_SINGLE3 = 1
internal const val GP_TELE = 2
internal const val GP_HUM = 3
internal const val GP_PBASS = 4

// effets au toucher
internal const val GF_MOTES = 0     // poussières dorées
internal const val GF_STARS = 1     // étoiles pastel
internal const val GF_SMOKE = 2     // volutes bleues
internal const val GF_SPARKS = 3    // étincelles chaudes
internal const val GF_BOLTS = 4     // éclairs le long de la corde
internal const val GF_RIPPLES = 5   // ondes de couleur
internal const val GF_PETALS = 6    // pétales
internal const val GF_THUMP = 7     // ondes graves

internal class GuitarLook(
    val body: Int,
    val top1: Color,            // centre de la table
    val top2: Color,            // milieu
    val top3: Color,            // bord
    val board: Color,           // touche
    val boardLight: Boolean,    // touche claire (érable) : repères et ombres adaptés
    val inlay: Int,
    val inlayColor: Color,      // Unspecified = nacre
    val binding: Color,         // filet de bord ; Transparent = aucun
    val head: Color,
    val pickups: Int,
    val pickupColor: Color,
    val guard: Color,           // plaque ; Transparent = aucune
    val hardware: Color,        // accastillage
    val knob: Color,
    val wound: Color,           // cordes filées
    val plain: Color,           // cordes lisses
    val thickMax: Float,        // dp, corde grave
    val thickMin: Float,        // dp, corde aiguë
    val allWound: Boolean,
    val nylon: Boolean,
    val fx: Int,
    val accent: Color,          // lumière des effets, pastille du style
    val bg1: Color,             // décor : haut
    val bg2: Color,             // décor : bas
    val glow: Color,            // halo du décor
    val ring: Float,            // durée de vibration visible (s) de la corde grave
    val nutW: Float = 0.62f,    // largeur du manche au sillet (part de la largeur)
    val jointW: Float = 0.70f   // … et à la caisse
)

private val CHROME = Color(0xFFD9DEE6)
private val GOLD = Color(0xFFE6C36A)
private val BLACKMETAL = Color(0xFF3A3D46)
private val NICKEL = Color(0xFFC9CDD6)
private val BRONZE = Color(0xFFD29A4C)
private val STEEL = Color(0xFFF0F1F6)
private val ROSEWOOD = Color(0xFF4A2A1C)
private val MAPLE = Color(0xFFE9C88C)
private val EBONY = Color(0xFF1B1A1E)

private val LOOKS: Map<String, GuitarLook> = mapOf(
    "folk" to GuitarLook(
        body = GB_ACOUSTIC, top1 = Color(0xFFF6BE58), top2 = Color(0xFFD9822C), top3 = Color(0xFF3A160A),
        board = ROSEWOOD, boardLight = false, inlay = GI_DIAMOND, inlayColor = Color.Unspecified,
        binding = Color(0xFFF3E6C8), head = Color(0xFF3B2116),
        pickups = GP_NONE, pickupColor = Color.Black, guard = Color(0xFF5A1E12),
        hardware = CHROME, knob = Color.Black,
        wound = BRONZE, plain = STEEL, thickMax = 3.7f, thickMin = 1.4f, allWound = false, nylon = false,
        fx = GF_MOTES, accent = Color(0xFFFFC35A),
        bg1 = Color(0xFF3A2414), bg2 = Color(0xFF120A05), glow = Color(0xFFFFB04A), ring = 1.5f
    ),
    "pop" to GuitarLook(
        body = GB_STRAT, top1 = Color(0xFFB8F0DD), top2 = Color(0xFF8FE0C8), top3 = Color(0xFF5FBFA6),
        board = MAPLE, boardLight = true, inlay = GI_STAR, inlayColor = Color(0xFFFF6FA5),
        binding = Color.Transparent, head = Color(0xFFEACB92),
        pickups = GP_SINGLE3, pickupColor = Color(0xFFFFFAF0), guard = Color(0xFFFFC4DA),
        hardware = CHROME, knob = Color(0xFFFFFAF0),
        wound = NICKEL, plain = STEEL, thickMax = 3.4f, thickMin = 1.3f, allWound = false, nylon = false,
        fx = GF_STARS, accent = Color(0xFFFF8FC2),
        bg1 = Color(0xFF3A2A5A), bg2 = Color(0xFF140E26), glow = Color(0xFFFF9BCB), ring = 1.3f
    ),
    "blues" to GuitarLook(
        body = GB_TELE, top1 = Color(0xFFF0C56A), top2 = Color(0xFFDDA443), top3 = Color(0xFFA9742A),
        board = MAPLE, boardLight = true, inlay = GI_DOT, inlayColor = Color(0xFF2A2320),
        binding = Color.Transparent, head = Color(0xFFE6C283),
        pickups = GP_TELE, pickupColor = Color(0xFF1B1B1E), guard = Color(0xFF17171A),
        hardware = CHROME, knob = CHROME,
        wound = NICKEL, plain = STEEL, thickMax = 3.5f, thickMin = 1.3f, allWound = false, nylon = false,
        fx = GF_SMOKE, accent = Color(0xFF6FB4FF),
        bg1 = Color(0xFF16264D), bg2 = Color(0xFF060A18), glow = Color(0xFF4F8CFF), ring = 1.5f
    ),
    "rock" to GuitarLook(
        body = GB_LP, top1 = Color(0xFFF7B544), top2 = Color(0xFFC9361E), top3 = Color(0xFF3E0A0C),
        board = ROSEWOOD, boardLight = false, inlay = GI_BLOCK, inlayColor = Color.Unspecified,
        binding = Color(0xFFF1E3C0), head = Color(0xFF141216),
        pickups = GP_HUM, pickupColor = CHROME, guard = Color.Transparent,
        hardware = CHROME, knob = Color(0xFFE9B64A),
        wound = NICKEL, plain = STEEL, thickMax = 3.6f, thickMin = 1.3f, allWound = false, nylon = false,
        fx = GF_SPARKS, accent = Color(0xFFFF8A3C),
        bg1 = Color(0xFF3A1422), bg2 = Color(0xFF0F0508), glow = Color(0xFFFF5A3C), ring = 1.6f
    ),
    "metal" to GuitarLook(
        body = GB_V, top1 = Color(0xFF2A2C34), top2 = Color(0xFF15161B), top3 = Color(0xFF050507),
        board = EBONY, boardLight = false, inlay = GI_FIN, inlayColor = Color(0xFFDDE3EC),
        binding = Color(0xFFE0252E), head = Color(0xFF0C0C10),
        pickups = GP_HUM, pickupColor = Color(0xFF111114), guard = Color.Transparent,
        hardware = BLACKMETAL, knob = Color(0xFF1A1A1E),
        wound = Color(0xFFB9BEC9), plain = STEEL, thickMax = 3.9f, thickMin = 1.3f, allWound = false, nylon = false,
        fx = GF_BOLTS, accent = Color(0xFF9FD4FF),
        bg1 = Color(0xFF1C1F27), bg2 = Color(0xFF040406), glow = Color(0xFFE0303A), ring = 1.7f
    ),
    "psyche" to GuitarLook(
        body = GB_STRAT, top1 = Color(0xFFFF5FD0), top2 = Color(0xFF7A5CFF), top3 = Color(0xFF2CD6C8),
        board = Color(0xFF2A1638), boardLight = false, inlay = GI_DOT, inlayColor = Color(0xFFFFE45C),
        binding = Color.Transparent, head = Color(0xFF7A3CC8),
        pickups = GP_SINGLE3, pickupColor = Color(0xFFFFFDF6), guard = Color.Transparent,
        hardware = CHROME, knob = Color(0xFFFFFDF6),
        wound = NICKEL, plain = STEEL, thickMax = 3.4f, thickMin = 1.3f, allWound = false, nylon = false,
        fx = GF_RIPPLES, accent = Color(0xFFFF7BE5),
        bg1 = Color(0xFF3A1250), bg2 = Color(0xFF0D0418), glow = Color(0xFFB45CFF), ring = 1.6f
    ),
    "ukulele" to GuitarLook(
        body = GB_UKE, top1 = Color(0xFFE9A654), top2 = Color(0xFFC77A2E), top3 = Color(0xFF7A3F14),
        board = Color(0xFF53301C), boardLight = false, inlay = GI_DOT, inlayColor = Color.Unspecified,
        binding = Color(0xFFF4E4BE), head = Color(0xFFB26A28),
        pickups = GP_NONE, pickupColor = Color.Black, guard = Color.Transparent,
        hardware = CHROME, knob = Color.Black,
        wound = Color(0xFFE6E1D6), plain = Color(0xFFFBF8F0), thickMax = 3.0f, thickMin = 2.1f, allWound = false, nylon = true,
        fx = GF_PETALS, accent = Color(0xFFFF7FA8),
        bg1 = Color(0xFF0F4648), bg2 = Color(0xFF05171B), glow = Color(0xFF3CE0C8), ring = 0.9f,
        nutW = 0.60f, jointW = 0.66f
    ),
    "bass" to GuitarLook(
        body = GB_BASS, top1 = Color(0xFF3F64D8), top2 = Color(0xFF1F3690), top3 = Color(0xFF0A1238),
        board = ROSEWOOD, boardLight = false, inlay = GI_DOT, inlayColor = Color.Unspecified,
        binding = Color.Transparent, head = Color(0xFF1F3690),
        pickups = GP_PBASS, pickupColor = Color(0xFF151518), guard = Color(0xFF5A1E12),
        hardware = CHROME, knob = CHROME,
        wound = Color(0xFFC4C8D2), plain = STEEL, thickMax = 5.6f, thickMin = 3.2f, allWound = true, nylon = false,
        fx = GF_THUMP, accent = Color(0xFF6FA0FF),
        bg1 = Color(0xFF1B1F4A), bg2 = Color(0xFF060614), glow = Color(0xFF4A6CFF), ring = 2.3f,
        nutW = 0.60f, jointW = 0.68f
    )
)

internal fun guitarLook(id: String): GuitarLook = LOOKS[id] ?: LOOKS.getValue("folk")

/** Couleur du doigt par corde (grave → aigu) : celle des lumières sur le manche. */
internal val GuitarStringColors = arrayOf(
    Color(0xFFFF6B6B), Color(0xFFFFB14E), Color(0xFFFFE066),
    Color(0xFF7BE0A0), Color(0xFF5BC8FF), Color(0xFFB18CFF)
)
