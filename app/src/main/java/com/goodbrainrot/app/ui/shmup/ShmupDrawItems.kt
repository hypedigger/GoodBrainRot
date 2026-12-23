package com.goodbrainrot.app.ui.shmup

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

// Crimson Sky : dessin des pièces, gemmes, lingots, power-ups et obstacles.

// Pièce en pixel-art : rebord sombre, face en dégradé (lumière en haut-gauche),
// pip central embossé. Rendue avec une largeur qui oscille → effet « pièce qui tourne ».
private val PS_COIN = PSprite(listOf(
    "...#####...",
    ".##HHLLD##.",
    ".#HHLLMMD#.",
    "#HHLLMMMDD#",
    "#HLLMMMMDD#",
    "#HLLMDMMDD#",
    "#HLLMMMMDD#",
    "#HDLMMMMDD#",
    ".#DDLMMDD#.",
    ".##DDDDD##.",
    "...#####..."
))

// Gemme taillée « brillant » : couronne claire (table), ceinture large, pavillon en pointe.
// W = éclat blanc, H reflet, L clair, M teinte, D ombre, # contour.
private val PS_GEM = PSprite(listOf(
    "...#####...",
    "..#WLHLW#..",
    ".#HLLWLLH#.",
    "#HLLMWMLLD#",
    "#LLMMWMMLD#",
    ".#LMMWMMD#.",
    ".#DLMWMLD#.",
    "..#DLWLD#..",
    "..#DDMDD#..",
    "...#DLD#...",
    "....#D#...."
))

// Lingot d'or brillant (trapèze empilé).
private val PS_INGOT = PSprite(listOf(
    "...#####...",
    "..#HHHHH#..",
    ".#HLLLLLD#.",
    "#HLLMMMLLD#",
    "#LMMMMMMMD#",
    "#DDDDDDDDD#",
    ".#########."
))

internal fun DrawScope.drawCoin(x: Float, y: Float, u: Float, t: Float, value: Int,
                              coinImg: ImageBitmap? = null, gemImg: ImageBitmap? = null,
                              treImg: ImageBitmap? = null) {
    val base = coinColor(value)
    // Sprites IA validés : un design DÉDIÉ par valeur (treImg) sinon pièce/gemme générique, taille par tier.
    val img = treImg ?: if (value <= 5) coinImg else gemImg
    if (img != null) {
        val sz = u * (5.2f + when (value) { 1 -> 0f; 5 -> 0.6f; 10 -> 1.0f; 20 -> 1.4f; 50 -> 1.9f; else -> 2.5f })
        drawCircle(base.copy(alpha = 0.22f), radius = sz * 0.55f, center = Offset(x, y))
        drawSpriteImg(img, x, y + sin(t * 4f) * u * 0.4f, sz, rot180 = false, tint = null, flash = false)
        return
    }
    when (value) {
        1, 5 -> drawSpinCoin(x, y, u, t, base)                    // pièces (argent / or)
        10, 20 -> drawGem(x, y, u, t, base, big = false)          // rubis / saphir
        50 -> drawIngot(x, y, u, t)                               // lingot d'or
        else -> drawGem(x, y, u, t, base, big = true)             // diamant
    }
}

/** Pièce pixel-art qui tourne (largeur qui oscille). */
private fun DrawScope.drawSpinCoin(x: Float, y: Float, u: Float, t: Float, base: Color) {
    val flip = kotlin.math.abs(sin(t * 5f)).coerceAtLeast(0.14f)
    val sp = PS_COIN
    val py = u * 0.52f
    val pxu = py * flip
    drawCircle(base.copy(alpha = 0.24f), radius = sp.h * py * 0.62f, center = Offset(x, y))
    val ox = x - sp.w * pxu / 2f
    val oy = y - sp.h * py / 2f
    for (r in 0 until sp.h) {
        val row = sp.rows[r]
        for (c in 0 until sp.w) {
            val ch = if (c < row.length) row[c] else '.'
            if (ch == '.') continue
            val col = shadeColor(ch, base) ?: continue
            drawRect(col, topLeft = Offset(ox + c * pxu, oy + r * py), size = Size(pxu + 0.7f, py + 0.7f))
        }
    }
    if (flip > 0.62f) {
        drawRect(Color.White.copy(alpha = 0.85f),
            topLeft = Offset(x - pxu * 1.1f, y - py * 2.6f), size = Size(pxu * 1.0f, py * 5.2f))
    }
}

/** Gemme taillée (rubis/saphir/diamant) : vrai sprite pixel-art facetté brillant + scintillement. */
private fun DrawScope.drawGem(x: Float, y: Float, u: Float, t: Float, base: Color, big: Boolean) {
    val sp = PS_GEM
    val flip = 0.5f + 0.5f * kotlin.math.abs(sin(t * 3.2f))     // rotation = largeur qui oscille
    val pixY = u * (if (big) 0.62f else 0.52f)
    val pixX = pixY * (0.55f + 0.45f * flip)
    // halo
    drawCircle(base.copy(alpha = if (big) 0.40f else 0.28f), radius = sp.h * pixY * 0.62f, center = Offset(x, y))
    val ox = x - sp.w * pixX / 2f
    val oy = y - sp.h * pixY / 2f
    for (r in 0 until sp.h) {
        val row = sp.rows[r]
        for (c in 0 until sp.w) {
            val ch = if (c < row.length) row[c] else '.'
            if (ch == '.') continue
            val col = shadeColor(ch, base) ?: continue
            drawRect(col, topLeft = Offset(ox + c * pixX, oy + r * pixY), size = Size(pixX + 0.7f, pixY + 0.7f))
        }
    }
    // scintillement en croix (éclat) synchronisé
    val gl = 0.5f + 0.5f * kotlin.math.abs(sin(t * 3.2f + 1.1f))
    if (gl > 0.72f) {
        val s = sp.h * pixY * 0.55f * gl
        drawRect(Color.White.copy(alpha = gl), topLeft = Offset(x - s * 0.06f, y - s), size = Size(s * 0.12f, s * 2f))
        drawRect(Color.White.copy(alpha = gl), topLeft = Offset(x - s, y - s * 0.06f), size = Size(s * 2f, s * 0.12f))
    }
}

/** Lingot d'or : vrai sprite pixel-art brillant qui oscille doucement + reflet qui balaie. */
private fun DrawScope.drawIngot(x: Float, y: Float, u: Float, t: Float) {
    val sp = PS_INGOT
    val pix = u * 0.62f
    drawCircle(GOLD.copy(alpha = 0.36f), radius = sp.w * pix * 0.6f, center = Offset(x, y))
    rotate(degrees = sin(t * 3f) * 4f, pivot = Offset(x, y)) {
        val ox = x - sp.w * pix / 2f
        val oy = y - sp.h * pix / 2f
        for (r in 0 until sp.h) {
            val row = sp.rows[r]
            for (c in 0 until sp.w) {
                val ch = if (c < row.length) row[c] else '.'
                if (ch == '.') continue
                val col = shadeColor(ch, GOLD) ?: continue
                drawRect(col, topLeft = Offset(ox + c * pix, oy + r * pix), size = Size(pix + 0.7f, pix + 0.7f))
            }
        }
        // reflet vertical qui balaie la barre
        val sweep = ox + (0.2f + 0.6f * (0.5f + 0.5f * sin(t * 2.5f))) * sp.w * pix
        drawRect(Color.White.copy(alpha = 0.7f), topLeft = Offset(sweep, oy + pix), size = Size(pix * 0.9f, sp.h * pix - pix * 2f))
    }
}

private val PS_MEGA = PSprite(listOf(
    "...WWWW...",
    "..W#YY#W..",
    ".W#YWWY#W.",
    "W#YW##WY#W",
    "W#YW##WY#W",
    "W#YWWWWY#W",
    ".W#YYYY#W.",
    "..W#YY#W..",
    "...WWWW..."
))

internal fun DrawScope.drawPowerUp(x: Float, y: Float, u: Float, mega: Boolean = false, t: Float = 0f,
                                  giant: Boolean = false, blackhole: Boolean = false,
                                  puImg: ImageBitmap? = null, bhImg: ImageBitmap? = null,
                                  giantImg: ImageBitmap? = null, megaImg: ImageBitmap? = null) {
    if (blackhole) {
        // Tourbillon (trou noir) : sprite IA qui tourne, sinon spirale procédurale.
        if (bhImg != null) {
            val pl = 1f + 0.08f * sin(t * 6f)
            drawCircle(Color(0xFF7A3CE0).copy(alpha = 0.22f), radius = u * 7.5f * pl, center = Offset(x, y))
            rotate(t * 110f, pivot = Offset(x, y)) {
                drawSpriteImg(bhImg, x, y, u * 11f * pl, rot180 = false, tint = null, flash = false)
            }
            return
        }
        // Trou noir : disque noir cerné d'un anneau qui tourne (spirale d'accrétion violette/cyan).
        val pulse = 1f + 0.08f * sin(t * 6f)
        for (k in 5 downTo 1) {
            val rr = u * (2.2f + k * 1.4f) * pulse
            val a = 0.10f + 0.10f * k
            drawCircle(Color(0xFF7A3CE0).copy(alpha = a * 0.5f), radius = rr, center = Offset(x, y),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = u * 0.8f))
        }
        // bras de spirale
        for (k in 0..3) {
            val a = t * 4f + k * 1.57f
            val rr = u * 5.2f
            drawCircle(CYAN_HOT.copy(alpha = 0.7f), radius = u * 0.7f,
                center = Offset(x + cos(a) * rr, y + sin(a) * rr))
        }
        drawCircle(Color(0xFF120018), radius = u * 3.4f * pulse, center = Offset(x, y))
        drawCircle(Color(0xFF3A0A5A), radius = u * 3.4f * pulse, center = Offset(x, y),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = u * 0.7f))
        return
    }
    if (giant) {
        val pulse = 1f + 0.16f * sin(t * 8f)
        // Sprite IA validé (halo + flèches d'expansion conservés), sinon capsule procédurale.
        if (giantImg != null) {
            drawCircle(CYAN.copy(alpha = 0.28f), radius = u * 9f * pulse, center = Offset(x, y))
            drawCircle(Color.White.copy(alpha = 0.20f), radius = u * 6.5f * pulse, center = Offset(x, y))
            drawSpriteImg(giantImg, x, y, u * 11f * pulse, rot180 = false, tint = null, flash = false)
            for (k in 0..3) {
                val a = t * 2.4f + k * 1.57f
                val d = u * (6.5f + 1.2f * sin(t * 8f))
                drawRect(CYAN.copy(alpha = 0.85f),
                    topLeft = Offset(x + cos(a) * d - u * 0.5f, y + sin(a) * d - u * 0.5f), size = Size(u, u))
            }
            return
        }
        // Item géant : capsule cyan/blanche « + » qui pulse fort, halo large + flèches d'expansion.
        drawCircle(CYAN.copy(alpha = 0.28f), radius = u * 9f * pulse, center = Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.20f), radius = u * 6.5f * pulse, center = Offset(x, y))
        val s = u * 5.4f * pulse
        drawRect(CYAN_HOT, topLeft = Offset(x - s / 2, y - s / 2), size = Size(s, s))
        drawRect(Color.White, topLeft = Offset(x - s * 0.16f, y - s * 0.46f), size = Size(s * 0.32f, s * 0.92f))
        drawRect(Color.White, topLeft = Offset(x - s * 0.46f, y - s * 0.16f), size = Size(s * 0.92f, s * 0.32f))
        // flèches d'expansion aux 4 coins (indiquent « grandir »)
        for (k in 0..3) {
            val a = t * 2.4f + k * 1.57f
            val d = u * (6.5f + 1.2f * sin(t * 8f))
            drawRect(CYAN.copy(alpha = 0.85f),
                topLeft = Offset(x + cos(a) * d - u * 0.5f, y + sin(a) * d - u * 0.5f), size = Size(u, u))
        }
        return
    }
    if (mega) {
        // MÉGA power-up : capsule pixel-art dorée qui pulse, halo arc-en-ciel + étincelles.
        val pulse = 1f + 0.12f * sin(t * 7f)
        val rainbow = Color.hsv((t * 90f) % 360f, 0.7f, 1f)
        drawCircle(rainbow.copy(alpha = 0.30f), radius = u * 8.5f * pulse, center = Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.25f), radius = u * 6f * pulse, center = Offset(x, y))
        // Sprite IA valide (halo arc-en-ciel conserve), sinon capsule procedurale.
        if (megaImg != null) {
            drawSpriteImg(megaImg, x, y, u * 11f * pulse, rot180 = false, tint = null, flash = false)
            return
        }
        val sp = PS_MEGA
        val pix = u * 1.1f * pulse
        val ox = x - sp.w * pix / 2f; val oy = y - sp.h * pix / 2f
        for (r in 0 until sp.h) {
            val row = sp.rows[r]
            for (c in 0 until sp.w) {
                val ch = if (c < row.length) row[c] else '.'
                if (ch == '.') continue
                val col = when (ch) {
                    'W' -> rainbow                       // contour arc-en-ciel animé
                    '#' -> Color(0xFF5A3A00)
                    'Y' -> GOLD
                    else -> Color.White
                }
                drawRect(col, topLeft = Offset(ox + c * pix, oy + r * pix), size = Size(pix + 0.7f, pix + 0.7f))
            }
        }
        // étincelles qui tournent
        for (k in 0..3) {
            val a = t * 3f + k * 1.57f
            drawRect(Color.White, topLeft = Offset(x + cos(a) * u * 6f - u * 0.4f, y + sin(a) * u * 6f - u * 0.4f), size = Size(u * 0.8f, u * 0.8f))
        }
        return
    }
    // Power-up : sprite IA validé (halo cyan pulsé), sinon cube vert « + ».
    if (puImg != null) {
        val pl = 1f + 0.10f * sin(t * 5f)
        drawCircle(CYAN.copy(alpha = 0.22f), radius = u * 6.8f * pl, center = Offset(x, y))
        drawSpriteImg(puImg, x, y, u * 10f * pl, rot180 = false, tint = null, flash = false)
        return
    }
    val s = u * 4f
    drawCircle(GREEN.copy(alpha = 0.28f), radius = s * 1.4f, center = Offset(x, y))
    drawRect(GREEN, topLeft = Offset(x - s / 2, y - s / 2), size = Size(s, s))
    drawRect(Color(0xFF0A3015), topLeft = Offset(x - s * 0.18f, y - s * 0.42f), size = Size(s * 0.36f, s * 0.84f))
    drawRect(Color(0xFF0A3015), topLeft = Offset(x - s * 0.42f, y - s * 0.18f), size = Size(s * 0.84f, s * 0.36f))
}

/** Obstacle : mur de briques ou bâtiment (fenêtres) — pixel-art, s'assombrit en s'abîmant. */
internal fun DrawScope.drawObstacle(o: Obstacle, u: Float) {
    val x = o.x; val y = o.y
    val flash = o.hitFlash > 0f
    val dmg = 1f - (o.hp.toFloat() / o.maxHp).coerceIn(0f, 1f)   // 0 intact -> 1 en ruine
    // Sprite destructible IA (rôle « bloc ») : tuilé verticalement, teinte de dégâts. Sinon briques.
    val sImg = o.spriteImg
    if (sImg != null) {
        val left = x - o.halfW; val top = y - o.halfH
        val fw = o.halfW * 2f; val fh = o.halfH * 2f
        val n = max(1, (fh / fw).roundToInt())
        val cell = fh / n
        val filter = when {
            flash -> ColorFilter.tint(Color.White, BlendMode.SrcAtop)
            dmg > 0.05f -> ColorFilter.tint(Color(0xFF000000).copy(alpha = dmg * 0.5f), BlendMode.SrcAtop)
            else -> null
        }
        for (i in 0 until n) {
            drawImage(
                image = sImg,
                srcOffset = IntOffset.Zero, srcSize = IntSize(sImg.width, sImg.height),
                dstOffset = IntOffset(left.toInt(), (top + i * cell).toInt()),
                dstSize = IntSize(fw.toInt(), cell.toInt() + 1),
                colorFilter = filter, filterQuality = FilterQuality.None
            )
        }
        return
    }
    fun w(c: Color) = if (flash) Color.White else c
    val brick = o.kind == ObKind.WALL
    val base = if (brick) Color(0xFF9A5A34) else Color(0xFF5C6472)
    // fissuré = teinte qui fonce avec les dégâts
    val body = w(base.darken(dmg * 0.5f))
    val outline = w(base.darken(0.6f))
    val left = x - o.halfW; val top = y - o.halfH; val ww = o.halfW * 2; val hh = o.halfH * 2
    drawRect(outline, topLeft = Offset(left, top), size = Size(ww, hh))
    drawRect(body, topLeft = Offset(left + u * 0.5f, top + u * 0.5f), size = Size(ww - u, hh - u))
    // reflet haut
    drawRect(w(base.lighten(0.28f)), topLeft = Offset(left + u * 0.5f, top + u * 0.5f), size = Size(ww - u, u * 0.9f))
    if (brick) {
        // rangées de briques (joints sombres)
        var ry = top + u * 2f; var row = 0
        while (ry < top + hh - u) {
            drawRect(Color(0x55000000), topLeft = Offset(left + u * 0.5f, ry), size = Size(ww - u, u * 0.4f))
            val off = if (row % 2 == 0) 0f else o.halfW * 0.5f
            var rx = left + off
            while (rx < left + ww) {
                drawRect(Color(0x44000000), topLeft = Offset(rx, ry), size = Size(u * 0.4f, u * 2f))
                rx += o.halfW
            }
            ry += u * 2f; row++
        }
    } else {
        // fenêtres du bâtiment (allumées / éteintes)
        val cols = 2; val rows = 4
        val mw = ww * 0.7f; val mh = hh * 0.8f
        val gx = left + (ww - mw) / 2f; val gy = top + (hh - mh) / 2f
        val cw = mw / cols; val ch = mh / rows
        for (cc in 0 until cols) for (rr in 0 until rows) {
            val lit = ((cc + rr * 7 + o.x.toInt()) % 3) != 0
            val wc = if (lit) Color(0xFFFFE08A) else Color(0xFF20242E)
            drawRect(w(wc).copy(alpha = if (flash) 1f else 0.9f),
                topLeft = Offset(gx + cc * cw + cw * 0.18f, gy + rr * ch + ch * 0.18f),
                size = Size(cw * 0.64f, ch * 0.64f))
        }
    }
    // fissures quand bien abîmé
    if (dmg > 0.5f) {
        drawRect(Color(0xAA000000), topLeft = Offset(x - u * 0.3f, top + u), size = Size(u * 0.6f, hh - u * 2f))
        drawRect(Color(0xAA000000), topLeft = Offset(left + u * 2f, y), size = Size(ww - u * 4f, u * 0.5f))
    }
}
