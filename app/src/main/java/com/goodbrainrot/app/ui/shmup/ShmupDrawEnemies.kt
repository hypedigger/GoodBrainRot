package com.goodbrainrot.app.ui.shmup

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Crimson Sky : dessin des canons, chasseurs, mini-boss et boss.

/** Gros canon fixe (destructible) qui tire vers le bas. */
internal fun DrawScope.drawCannon(e: Enemy, u: Float, spr: ShSprites) {
    val x = e.x; val y = e.y
    val flash = e.hitFlash > 0f
    // Destructible IA (validé) : dessine le sprite + barre de PV, sinon le canon procédural.
    val cimg = e.spriteImg
    if (cimg != null) {
        drawSpriteImg(cimg, x, y, u * 14f, rot180 = false, tint = null, flash = flash)
        val fr = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
        drawRect(Color(0xAA000000), topLeft = Offset(x - u * 6f, y - u * 8f), size = Size(u * 12f, u * 1.1f))
        drawRect(if (fr > 0.4f) ORANGE else CRIM, topLeft = Offset(x - u * 6f, y - u * 8f), size = Size(u * 12f * fr, u * 1.1f))
        return
    }
    val base = if (flash) Color.White else Color(0xFF3A3F4A)
    val baseL = if (flash) Color.White else Color(0xFF556070)
    drawCircle(base, radius = u * 6f, center = Offset(x, y - u * 1.5f))
    drawRect(baseL, topLeft = Offset(x - u * 6f, y - u * 3f), size = Size(u * 12f, u * 3f))
    drawRect(if (flash) Color.White else Color(0xFF23272F), topLeft = Offset(x - u * 2f, y - u * 1f), size = Size(u * 4f, u * 7f)) // tube
    drawRect(Color(0xFFFF7A2A), topLeft = Offset(x - u * 2f, y + u * 5.5f), size = Size(u * 4f, u * 1.3f)) // bouche
    drawCircle(Color(0xFF8A94A6), radius = u * 0.7f, center = Offset(x - u * 3.5f, y - u * 1.5f))
    drawCircle(Color(0xFF8A94A6), radius = u * 0.7f, center = Offset(x + u * 3.5f, y - u * 1.5f))
    val frac = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
    drawRect(Color(0xAA000000), topLeft = Offset(x - u * 6f, y - u * 7f), size = Size(u * 12f, u * 1.1f))
    drawRect(if (frac > 0.4f) ORANGE else CRIM, topLeft = Offset(x - u * 6f, y - u * 7f), size = Size(u * 12f * frac, u * 1.1f))
}

/** Plaque de blindage biseautée (contour sombre, face, reflet haut, ombre bas) — look pixel-art. */
private fun DrawScope.bevel(cx: Float, cy: Float, hw: Float, hh: Float, base: Color, b: Float) {
    drawRect(base.darken(0.72f), topLeft = Offset(cx - hw, cy - hh), size = Size(hw * 2, hh * 2))
    drawRect(base, topLeft = Offset(cx - hw + b, cy - hh + b), size = Size(hw * 2 - b * 2, hh * 2 - b * 2))
    drawRect(base.lighten(0.38f), topLeft = Offset(cx - hw + b, cy - hh + b), size = Size(hw * 2 - b * 2, b * 1.3f))
    drawRect(base.darken(0.42f), topLeft = Offset(cx - hw + b, cy + hh - b * 2.3f), size = Size(hw * 2 - b * 2, b * 1.3f))
}

// Silhouettes (nez en haut, y négatif). x,y alternés en unités.
private val CRAFT_WIDE = floatArrayOf(
    0f, -9f, 2.5f, -3f, 2.5f, 1f, 8.5f, 4f, 3f, 4.5f, 3f, 8f, 0f, 6f, -3f, 8f, -3f, 4.5f, -8.5f, 4f, -2.5f, 1f, -2.5f, -3f
)
private val CRAFT_SHARP = floatArrayOf(
    0f, -10f, 1.6f, -3f, 2f, 1f, 6.5f, 5f, 2.5f, 5.5f, 2.5f, 8f, 0f, 6.5f, -2.5f, 8f, -2.5f, 5.5f, -6.5f, 5f, -2f, 1f, -1.6f, -3f
)

/** Chasseur vectoriel ombré. pointUp=false pour un ennemi (nez vers le bas). */
private fun DrawScope.drawCraft(cx: Float, cy: Float, s: Float, base: Color, canopy: Color,
                                pointUp: Boolean, sharp: Boolean, flash: Boolean = false, engine: Boolean = true) {
    val pts = if (sharp) CRAFT_SHARP else CRAFT_WIDE
    val d = if (pointUp) 1f else -1f
    val path = Path()
    var i = 0
    while (i < pts.size) {
        val x = cx + pts[i] * s
        val y = cy + d * pts[i + 1] * s
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        i += 2
    }
    path.close()
    drawCircle(base.copy(alpha = 0.18f), radius = s * 9f, center = Offset(cx, cy))
    val body = if (flash) Color.White else base
    val topY = cy - d * s * 10f
    val botY = cy + d * s * 8f
    drawPath(path, Brush.linearGradient(
        listOf(body.lighten(0.4f), body, body.darken(0.5f)),
        start = Offset(cx, topY), end = Offset(cx, botY)
    ), style = Fill)
    drawPath(path, (if (flash) Color.White else base.darken(0.65f)).copy(alpha = 0.9f), style = Stroke(width = s * 0.55f))
    if (!flash) {
        val cyp = cy - d * s * 2.5f
        drawCircle(canopy.darken(0.15f), radius = s * 2.1f, center = Offset(cx, cyp))
        drawCircle(canopy.lighten(0.55f), radius = s * 1.0f, center = Offset(cx - s * 0.5f, cyp - s * 0.5f))
    }
    if (engine) {
        val ey = cy + d * s * 7.8f
        drawCircle(Color(0x66FF8A3D), radius = s * 2.4f + Random.nextFloat() * s, center = Offset(cx, ey))
        drawCircle(Color(0xFFFFF3B0), radius = s * 1.1f, center = Offset(cx, ey))
    }
}

/**
 * Boss/mini-boss dessiné à partir d'un vrai sprite pixel-art, avec 3 phases visibles :
 * teinte qui chauffe (intact → orange → rouge) + dégâts progressifs (brûlures, fissure,
 * cœur exposé, braises, flicker), point faible, halo, barre de vie.
 */
private fun DrawScope.drawImageBoss(img: ImageBitmap, e: Enemy, u: Float, dstU: Float,
                                    rot180: Boolean, goldTint: Boolean, showBar: Boolean,
                                    tint: Color? = null, camX: Float = 0f,
                                    imgDamaged: ImageBitmap? = null, imgMonster: ImageBitmap? = null) {
    val x = e.x; val y = e.y
    val frac = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
    val phase = when { frac > 0.66f -> 0; frac > 0.33f -> 1; else -> 2 }
    val crit = phase == 2
    // Vague C : sprite IA de phase si disponible (intact -> abîmé -> monstrueux)
    val phaseImg = when (phase) { 2 -> imgMonster ?: imgDamaged; 1 -> imgDamaged; else -> null }
    val useImg = phaseImg ?: img
    // Flash d'impact en STROBE léger (sinon, sous le laser continu, le boss restait
    // tout blanc en permanence) : semi-transparent + clignotement.
    val flash = (e.hitFlash > 0f && ((e.t * 24).toInt() % 3 == 0)) || (crit && Random.nextFloat() < 0.10f)
    val dw = u * dstU
    val dh = dw * useImg.height / useImg.width
    // halo qui chauffe avec la phase
    val aura = if (goldTint) GOLD else when (phase) { 0 -> CYAN; 1 -> ORANGE; else -> PHASE_RED }
    drawCircle(aura.copy(alpha = 0.10f + phase * 0.05f), radius = dw * 0.6f, center = Offset(x, y))
    // teinte : intact → chauffe (seulement si PAS de sprite de phase dédié) ;
    // or pour le true last ; éclair BLANC DOUX à l'impact
    val filter = when {
        flash -> ColorFilter.tint(Color(0x9BFFFFFF), BlendMode.SrcAtop)
        goldTint -> ColorFilter.tint(Color(0xFFF2C64E), BlendMode.Modulate)
        phaseImg != null -> null   // le sprite de phase porte déjà les dégâts
        phase == 2 -> ColorFilter.tint(Color(0xFFFF8866), BlendMode.Modulate)
        phase == 1 -> ColorFilter.tint(Color(0xFFFFC8A8), BlendMode.Modulate)
        tint != null -> ColorFilter.tint(tint, BlendMode.Modulate)   // teinte de variante (mini-boss)
        else -> null
    }
    val body = {
        drawImage(
            image = useImg,
            srcOffset = IntOffset.Zero, srcSize = IntSize(useImg.width, useImg.height),
            dstOffset = IntOffset((x - dw / 2f).toInt(), (y - dh / 2f).toInt()),
            dstSize = IntSize(dw.toInt(), dh.toInt()),
            colorFilter = filter, filterQuality = FilterQuality.None
        )
    }
    if (rot180) rotate(180f, pivot = Offset(x, y)) { body() } else body()
    // Dégâts : plus de « carré noir » de brûlure plaqué sur le sprite (l'utilisateur le voyait comme un bug
    // d'affichage). En phase critique : seulement de petites braises qui scintillent + fumée douce.
    if (crit) {
        drawCircle(Color(0xFF444444).copy(alpha = 0.25f + 0.1f * sin(e.t * 6f)), radius = dw * 0.16f, center = Offset(x - dw * 0.12f, y - dh * 0.35f - (e.t * 9f % 1f) * dh * 0.2f))
        repeat(3) {
            val ex = x + (Random.nextFloat() - 0.5f) * dw * 0.7f
            val ey = y + (Random.nextFloat() - 0.5f) * dh * 0.6f
            drawRect(EMBER, topLeft = Offset(ex, ey), size = Size(dw * 0.025f, dw * 0.025f))
        }
    }
    // Barre de vie ancrée à l'ÉCRAN : on annule le décalage caméra (vague B).
    if (showBar) translate(camX, 0f) { drawBossBar(e, u) }
}

internal fun DrawScope.drawMiniBoss(e: Enemy, u: Float, spr: ShSprites, camX: Float = 0f) {
    // Echelle LIVE (option Taille mid-boss 100..1000%) : lue chaque frame -> le mid-boss a l'ecran
    // se redimensionne des qu'on change le reglage.
    // L'echelle est deja bakee dans e.radius au spawn -> le rendu suit le rayon (sprite recadre
    // qui remplit le cadre => la creature visible = la taille attendue).
    val img = e.spriteImg
    if (img != null) {
        drawImageBoss(img, e, u, dstU = e.radius * 2.2f / u, rot180 = false,
            goldTint = false, showBar = true, tint = null, camX = camX)
    } else {
        drawImageBoss(spr.mini, e, u, dstU = e.radius * 2.2f / u, rot180 = false,
            goldTint = false, showBar = true, tint = miniBossTintOf(e.variant), camX = camX)
    }
}

internal fun DrawScope.drawBoss(e: Enemy, u0: Float, spr: ShSprites, level: Int, showBar: Boolean = true, camX: Float = 0f) {
    // Un sprite par niveau, assorti à l'illustration d'inter-stage (nez déjà vers le bas).
    val idx = level.coerceIn(1, 5) - 1
    val p2 = spr.bossP2.getOrNull(idx)
    val p3 = spr.bossP3.getOrNull(idx)
    if (e.trueLast) {
        drawImageBoss(spr.b5, e, u0 * 1.2f, 40f, rot180 = false, goldTint = true, showBar = showBar,
            camX = camX, imgDamaged = spr.bossP2.getOrNull(4), imgMonster = spr.bossP3.getOrNull(4))
        return
    }
    val img = when (level) { 1 -> spr.b1; 2 -> spr.b2; 3 -> spr.b3; 4 -> spr.b4; else -> spr.b5 }
    drawImageBoss(img, e, u0, 36f, rot180 = false, goldTint = false, showBar = showBar,
        camX = camX, imgDamaged = p2, imgMonster = p3)
}

private fun DrawScope.drawBossBar(e: Enemy, u: Float) {
    val frac = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
    val hit = e.barHit.coerceIn(0f, 1f)
    // à droite du bouton retour (elle passait dessous), fine et arrondie ; elle enfle un peu à chaque coup
    val left = 64.dp.toPx()
    val barW = size.width - left - 14.dp.toPx()
    val barH = 11.dp.toPx() * (1f + 0.22f * hit)
    val top = 19.dp.toPx() - (barH - 11.dp.toPx()) / 2f
    val r = CornerRadius(barH / 2f, barH / 2f)
    val pad = 2.5.dp.toPx()
    val frame = CornerRadius(barH / 2f + pad, barH / 2f + pad)
    // secousse : forte au moment du coup, amortie en un cinquième de seconde
    translate(sin(e.t * 95f) * hit * 3.4.dp.toPx(), cos(e.t * 71f) * hit * 2.2.dp.toPx()) {
        drawRoundRect(Color(0xE60A0612), Offset(left - pad, top - pad), Size(barW + pad * 2, barH + pad * 2), frame)
        drawRoundRect(Color(0xFF3A1020), Offset(left, top), Size(barW, barH), r)
        // vie « fantôme » : ce que le boss vient de perdre reste clair un instant, puis fond
        if (e.barLag > frac + 0.002f) {
            drawRoundRect(Color(0xFFFFF4D0), Offset(left, top), Size((barW * e.barLag).coerceAtLeast(barH), barH), r)
        }
        val base = if (frac > 0.5f) CRIM else if (frac > 0.25f) ORANGE else GOLD
        val c = lerp(base, Color.White, hit * 0.85f)       // la barre blanchit sous les coups
        if (frac > 0.01f) {
            val fw = (barW * frac).coerceAtLeast(barH)
            drawRoundRect(
                Brush.verticalGradient(listOf(lerp(c, Color.White, 0.55f), c, lerp(c, Color.Black, 0.35f * (1f - hit))), startY = top, endY = top + barH),
                Offset(left, top), Size(fw, barH), r
            )
            drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(left + barH * 0.4f, top + barH * 0.16f), Size((fw - barH * 0.8f).coerceAtLeast(0f), barH * 0.20f), r)
        }
        // repères de phase (50 % et 25 %)
        for (k in 1..2) {
            drawRect(Color(0xCC0A0612), Offset(left + barW * k * 0.25f - 1.dp.toPx(), top), Size(2.dp.toPx(), barH))
        }
        drawRoundRect(Color.White.copy(alpha = 0.55f + 0.45f * hit), Offset(left - pad, top - pad), Size(barW + pad * 2, barH + pad * 2), frame,
            style = Stroke(width = (1f + 1.2f * hit).dp.toPx()))
        if (hit > 0.02f) {
            drawRoundRect(Color.White.copy(alpha = 0.35f * hit), Offset(left - pad * 2.2f, top - pad * 2.2f), Size(barW + pad * 4.4f, barH + pad * 4.4f),
                CornerRadius(barH / 2f + pad * 2.2f, barH / 2f + pad * 2.2f), style = Stroke(width = 2.5.dp.toPx()), blendMode = BlendMode.Plus)
        }
    }
}
