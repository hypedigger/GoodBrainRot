package com.goodbrainrot.app.ui.shmup

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R

// Crimson Sky : polices, couleurs et teintes communes.

// Typographie du jeu : Rubik (déjà la police de l'appli, lisible dans les 5 langues, cyrillique compris).
// Arcade = Black Italic pour les chiffres et les titres (élan « arcade moderne ») ;
// PixelHud = Bold pour les libellés, et Black Italic dès qu'un texte demande du gras.
internal val Arcade = FontFamily(Font(R.font.rubik_black_italic))

internal val PixelHud = FontFamily(
    Font(R.font.rubik_bold, FontWeight.Normal),
    Font(R.font.rubik_black_italic, FontWeight.Bold),
    Font(R.font.rubik_black_italic, FontWeight.ExtraBold)
)
// Typeface pour le Canvas natif (textes flottants « +100 ») — assigné une fois au lancement.
internal var shmupPixelTypeface: android.graphics.Typeface? = null

internal val CRIM = Color(0xFFE53A5A)
internal val CRIM_DARK = Color(0xFF8E1230)
internal val CYAN = Color(0xFF6CE8FF)
internal val CYAN_HOT = Color(0xFFCFFBFF)
internal val PINK = Color(0xFFFF5DA2)
internal val PURPLE = Color(0xFFB46BFF)
internal val ORANGE = Color(0xFFFF8A3D)
internal val GOLD = Color(0xFFFFE94A)
internal val GREEN = Color(0xFF6BFF8F)
internal val SPREAD_VIOLET = Color(0xFFB86CFF)   // boulettes du vaisseau SPREAD (violet)
// palettes d'ennemis par niveau
internal val E_GRN = Color(0xFF5FD36A); internal val E_LIME = Color(0xFFB6FF5C)
internal val E_ICE = Color(0xFF6CC8FF); internal val E_ICEW = Color(0xFFDDF6FF)
internal val E_LAVA = Color(0xFFFF6A3D); internal val E_LAVADK = Color(0xFF7A1E10); internal val E_LYEL = Color(0xFFFFD24A)
internal val E_VIO = Color(0xFFC05CFF); internal val E_MAG = Color(0xFFFF4FA0)
internal val FIRE_COLORS = listOf(Color.White, Color(0xFFFFE94A), Color(0xFFFF8A3D), Color(0xFFFF3B2A))

internal fun Color.lighten(f: Float) = Color(red + (1f - red) * f, green + (1f - green) * f, blue + (1f - blue) * f, alpha)
internal fun Color.darken(f: Float) = Color(red * (1f - f), green * (1f - f), blue * (1f - f), alpha)
internal fun Color.mix(o: Color, t: Float) =
    Color(red + (o.red - red) * t, green + (o.green - green) * t, blue + (o.blue - blue) * t, 1f)

/** 3 variantes de teinte pour les ennemis d'une même vague (variété visuelle). */
internal fun tintVariant(base: Color, shade: Int): Color = when (shade) {
    0 -> base
    1 -> base.lighten(0.30f)
    else -> base.mix(ORANGE, 0.38f)
}

/** Couleur du vaisseau joueur (teinte de base du sprite ombré). */
private fun shipColors(ship: ShShip): Color = when (ship) {
    ShShip.VULCAN -> CRIM
    ShShip.SPREAD -> GREEN
    ShShip.LASER -> CYAN
    ShShip.BEE -> GOLD
    ShShip.BRAINROT -> Color(0xFFF4AFC9)
}

// --- bosses procéduraux (blocs pixel) ---

// --- Palette phases : la carrosserie chauffe (bleu/froid -> orange -> rouge critique) ---
internal val PHASE_RED = Color(0xFFFF2A1E)
internal val EMBER = Color(0xFFFFD24A)
private val SCORCH = Color(0xCC120309)

internal val HUD_INK = Color(0xFF0A0612)

/**
 * Taille de texte donnée en dp. Ces deux écrans sont composés au dp près : le réglage « taille de police »
 * du téléphone ne doit ni couper un mot ni désaligner les colonnes.
 */
@Composable
internal fun dpText(dp: Float): androidx.compose.ui.unit.TextUnit =
    with(androidx.compose.ui.platform.LocalDensity.current) { dp.dp.toSp() }
