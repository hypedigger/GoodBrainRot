package com.goodbrainrot.app.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

// =====================================================================================================================
// Vroum — CÉRÉMONIE DU PODIUM (fin de course à positions, championnat compris). Une vraie petite scène, dessinée d'un
// bloc : sol de scène brillant, trois marches en métal (or, argent, bronze) qui sortent du sol l'une après l'autre,
// projecteurs qui s'allument sur chacune, bolides qui tombent sur leur marche en s'écrasant un peu, soleil tournant et
// canons à confettis pour le vainqueur, qui saute de joie. Le bolide du joueur porte un chevron doré.
// Tout est calé sur [t] (secondes depuis l'ouverture de l'écran) : aucune mémoire, on peut redessiner n'importe quand.
// =====================================================================================================================

/** Un métal de marche : haut de la face, milieu, bas, encre (chiffre en relief), dessus clair, dessus foncé. */
private class Metal(val hi: Color, val mid: Color, val lo: Color, val ink: Color, val topHi: Color, val topLo: Color, val light: Color)

private val METALS = listOf(
    Metal(Color(0xFFFFF3B0), Color(0xFFFFC938), Color(0xFFE38F00), Color(0xFF9A5A00), Color(0xFFFFFBDD), Color(0xFFFFDC62), Color(0xFFFFE9A6)),
    Metal(Color(0xFFFFFFFF), Color(0xFFCBD5E4), Color(0xFF8793AB), Color(0xFF55607A), Color(0xFFFFFFFF), Color(0xFFD9E2EE), Color(0xFFDCEBFF)),
    Metal(Color(0xFFFFDCBB), Color(0xFFEE9656), Color(0xFFB65D22), Color(0xFF7A3610), Color(0xFFFFEAD6), Color(0xFFF6B384), Color(0xFFFFD2AE)),
)
private val CONFETTI = listOf(V_PINK, V_CYAN, V_GOLD, V_GREEN, V_ORANGE, Color.White)
private val STAGE_NIGHT = Color(0xFF0E0A24)

// place sur la scène (en centièmes de sa largeur) : rang, centre, largeur, hauteur de marche, instant où la marche sort,
// instant où le bolide tombe. Ordre de dessin : 3e, 2e, puis le vainqueur, devant.
private class PSlot(val rank: Int, val cx: Float, val bw: Float, val bh: Float, val riseAt: Float, val dropAt: Float)
private val SLOTS = listOf(PSlot(2, 81.5f, 30f, 12.5f, 0.15f, 0.42f), PSlot(1, 18.5f, 30f, 17.5f, 0.50f, 0.78f), PSlot(0, 50f, 36f, 24f, 0.90f, 1.28f))
private const val RISE_DUR = 0.34f
private const val DROP_DUR = 0.28f
/** instant où le vainqueur touche sa marche : le soleil, les confettis et les étincelles partent de là */
internal const val PODIUM_WIN_AT = 1.28f + DROP_DUR

private fun easeOutBack(k: Float): Float { val x = k.coerceIn(0f, 1f) - 1f; return 1f + 2.4f * x * x * x + 1.4f * x * x }
/** Nombre pseudo-aléatoire 0..1, stable, propre à ([i], [salt]) : deux [salt] différents donnent des suites sans rapport. */
private fun hash01(i: Int, salt: Int): Float {
    var h = i * 374761393 + salt * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFF) / 65535f
}

@Composable
internal fun Podium(spr: VSprites, results: List<VResult>, t: Float, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val num = remember {
        Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER; typeface = ResourcesCompat.getFont(ctx, R.font.rubik_black_italic) ?: Typeface.DEFAULT_BOLD }
    }
    val look = Settings.vroumLook.value
    val imgs = remember(results) { List(3) { i -> results.getOrNull(i)?.let { r -> spr.fronts.getOrNull(r.veh) ?: spr.vehicles.getOrNull(r.veh) } } }
    val filters = remember(results, look) { List(3) { i -> results.getOrNull(i)?.let { r -> if (r.me) paintFilter(vroumPaintOf(r.veh, look)) else null } } }
    val meRank = results.take(3).indexOfFirst { it.me }
    val path = remember { Path() }
    Canvas(modifier) {
        val u = min(size.width / 100f, size.height / 65f)                  // unité de la scène (elle fait 100 u de large)
        val ox = (size.width - 100f * u) / 2f
        val fy = size.height - 5.5f * u                                    // ligne du sol, au pied des marches
        val mid = ox + 50f * u
        val winK = ((t - PODIUM_WIN_AT) / 0.45f).coerceIn(0f, 1f)          // 0 → 1 quand le vainqueur vient de se poser

        // ---- géométrie animée de chaque marche (hauteur qui sort du sol, léger enfoncement à l'atterrissage du bolide)
        val top = FloatArray(3); val base = FloatArray(3); val rise = FloatArray(3)
        for (s in SLOTS) {
            val k = ((t - s.riseAt) / RISE_DUR).coerceIn(0f, 1f)
            val q = ((t - s.dropAt - DROP_DUR) / 0.30f).coerceIn(0f, 1f)
            val dip = if (q > 0f && q < 1f) sin(q * 3.1416f) * (1f - q) * 1.1f * u else 0f
            rise[s.rank] = k
            top[s.rank] = fy - s.bh * u * easeOutBack(k) + dip
            base[s.rank] = top[s.rank] - 1.5f * u                          // là où se posent les roues, sur le dessus
        }

        // ---- 1. LUMIÈRES DERRIÈRE : soleil tournant du vainqueur, faisceaux des projecteurs
        if (winK > 0f) {
            val c = Offset(mid, base[0] - 11f * u); val rr = 50f * u * (0.6f + 0.4f * winK)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = 0.34f * winK), Color(0xFFFFB02E).copy(alpha = 0.18f * winK), Color(0x00FFB02E)), c, rr * 0.62f), rr * 0.62f, c, blendMode = BlendMode.Plus)
            val rays = Brush.radialGradient(listOf(Color(0xFFFFE38A).copy(alpha = 0.34f * winK), Color(0x00FFE38A)), c, rr)
            rotate(t * 13f, c) {
                for (i in 0 until 12) {
                    val a = i * 0.5236f; val half = if (i % 2 == 0) 0.105f else 0.060f
                    path.rewind(); path.moveTo(c.x, c.y)
                    path.lineTo(c.x + cos(a - half) * rr, c.y + sin(a - half) * rr); path.lineTo(c.x + cos(a + half) * rr, c.y + sin(a + half) * rr); path.close()
                    drawPath(path, rays, blendMode = BlendMode.Plus)
                }
            }
        }
        for (s in SLOTS) {
            val k = ((t - s.dropAt + 0.12f) / 0.30f).coerceIn(0f, 1f)       // le projecteur s'allume juste avant que le bolide tombe
            if (k <= 0f) continue
            val m = METALS[s.rank]
            val cx = ox + s.cx * u; val tx = cx + sin(t * 0.9f + s.rank * 2.1f) * 0.9f * u
            val ax = mid + (s.cx - 50f) * 0.22f * u; val ay = -size.height * 1.05f                  // la rampe de projecteurs, très haut
            val hw = s.bw * u * 0.60f
            path.rewind(); path.moveTo(ax - 1.5f * u, ay); path.lineTo(ax + 1.5f * u, ay); path.lineTo(tx + hw, base[s.rank]); path.lineTo(tx - hw, base[s.rank]); path.close()
            val a = k * (if (s.rank == 0) 1f else 0.72f) * (0.92f + 0.08f * sin(t * 2.3f + s.rank))
            val beam = Brush.verticalGradient(0f to m.light.copy(alpha = 0f), 0.42f to m.light.copy(alpha = 0.04f * a), 0.80f to m.light.copy(alpha = 0.13f * a), 1f to m.light.copy(alpha = 0.20f * a),
                startY = ay, endY = base[s.rank])
            drawPath(path, beam, blendMode = BlendMode.Plus)
            // (un cœur plus étroit par-dessus : le cône est plus lumineux au centre, ses bords s'adoucissent)
            path.rewind(); path.moveTo(ax - 0.8f * u, ay); path.lineTo(ax + 0.8f * u, ay); path.lineTo(tx + hw * 0.62f, base[s.rank]); path.lineTo(tx - hw * 0.62f, base[s.rank]); path.close()
            drawPath(path, beam, blendMode = BlendMode.Plus)
        }

        // ---- 2. SOL DE SCÈNE : disque sombre brillant, liseré de lumière, reflet des marches
        run {
            val k = (t / 0.3f).coerceIn(0f, 1f)
            val sw = 106f * u; val sh = 9.5f * u; val tl = Offset(mid - sw / 2f, fy + 0.8f * u - sh / 2f)
            // (ombre du plateau, plateau, liseré de lumière sur son bord avant, lueur des projecteurs sur le sol)
            drawOval(Color.Black.copy(alpha = 0.35f * k), Offset(tl.x, tl.y + 1.1f * u), Size(sw, sh))
            drawOval(Brush.verticalGradient(listOf(Color(0xFF3A2E78), Color(0xFF1B1444)), tl.y, tl.y + sh), tl, Size(sw, sh), alpha = k)
            drawOval(Brush.verticalGradient(listOf(Color(0x00C9BBFF), Color(0xCCC9BBFF)), tl.y + sh * 0.35f, tl.y + sh), tl, Size(sw, sh), alpha = k, style = Stroke(0.45f * u))
            withTransform({ scale(1f, sh / sw, Offset(mid, fy + 0.8f * u)) }) {
                val c = Offset(mid, fy + 0.8f * u)
                drawCircle(Brush.radialGradient(0f to Color(0xFFD8CCFF).copy(alpha = 0.42f * k), 0.7f to Color(0xFF8E7BFF).copy(alpha = 0.10f * k), 1f to Color(0x008E7BFF), center = c, radius = sw * 0.47f), sw * 0.47f, c)
            }
        }
        for (s in SLOTS) {
            val m = METALS[s.rank]; val x0 = ox + (s.cx - s.bw / 2f) * u; val hgt = (fy - top[s.rank]).coerceAtLeast(0f)
            drawRect(Brush.verticalGradient(listOf(m.mid.copy(alpha = 0.32f), m.mid.copy(alpha = 0f)), fy, fy + min(hgt * 0.5f, 5f * u)), Offset(x0, fy), Size(s.bw * u, min(hgt * 0.5f, 5f * u)))
        }

        // ---- 3. LES MARCHES puis LES BOLIDES (le vainqueur en dernier, devant les deux autres)
        for (s in SLOTS) {
            if (rise[s.rank] <= 0f) continue
            drawStep(s, METALS[s.rank], ox, u, fy, top[s.rank], t, num, path)
            val img = imgs[s.rank] ?: continue
            drawRacer(s, img, filters[s.rank], ox, u, base[s.rank], t)
        }

        // ---- 4. chevron doré du joueur, au-dessus de son bolide (il rebondit doucement)
        if (meRank >= 0) SLOTS.first { it.rank == meRank }.let { s ->
            val k = ((t - s.dropAt - DROP_DUR) / 0.25f).coerceIn(0f, 1f)
            if (k > 0f) {
                val boxH = (if (s.rank == 0) 21f else 17.5f) * u
                val y = base[s.rank] - boxH - (if (s.rank == 0) 5.2f else 3.2f) * u - abs(sin(t * 4.2f)) * 1.3f * u - (1f - easeOutBack(k)) * 5f * u
                val cx = ox + s.cx * u; val hw = 2.9f * u; val hh = 3.3f * u
                path.rewind(); path.moveTo(cx - hw, y - hh); path.lineTo(cx + hw, y - hh); path.lineTo(cx, y); path.close()
                drawPath(path, Color(0xFF24103C).copy(alpha = k), style = Stroke(1.5f * u, join = StrokeJoin.Round))
                drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFF3B0), V_GOLD, Color(0xFFF29A00)), y - hh, y), alpha = k)
                drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFF3B0), V_GOLD, Color(0xFFF29A00)), y - hh, y), alpha = k, style = Stroke(0.5f * u, join = StrokeJoin.Round))
            }
        }

        // ---- 5. FÊTE DU VAINQUEUR : éclair, étincelles sur l'or, canons à confettis des deux côtés de la scène
        val since = t - PODIUM_WIN_AT
        if (since > 0f) {
            if (since < 0.4f) { val p = since / 0.4f; val c = Offset(mid, base[0] - 6f * u)
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.85f * (1f - p) * (1f - p)), Color(0x00FFFFFF)), c, (16f + 30f * p) * u), (16f + 30f * p) * u, c, blendMode = BlendMode.Plus) }
            for (i in 0 until 7) {
                val ph = ((since * (0.55f + 0.25f * hash01(i, 3)) + hash01(i, 5)) % 1f)
                val k = sin(ph * 3.1416f); if (k < 0.05f) continue
                val gx = mid + (hash01(i, 7) - 0.5f) * 44f * u; val gy = top[0] + (hash01(i, 11) - 0.72f) * 34f * u
                drawGlint(Offset(gx, gy), (1.3f + 1.6f * hash01(i, 13)) * u * k, k)
            }
            if (meRank >= 0) drawConfetti(since, ox, u, fy)
        }
    }
}

/** Une marche : face avant en métal brossé, dessus en perspective, plaque en creux, chiffre en relief, reflet qui glisse. */
private fun DrawScope.drawStep(s: PSlot, m: Metal, ox: Float, u: Float, fy: Float, yt: Float, t: Float, num: Paint, path: Path) {
    val x0 = ox + (s.cx - s.bw / 2f) * u; val x1 = x0 + s.bw * u; val cx = (x0 + x1) / 2f
    val hgt = fy - yt
    if (hgt <= 0.5f) return
    val td = 3.2f * u; val inset = 2.4f * u
    // ombre portée sur le sol et sur les marches voisines
    drawRect(Brush.horizontalGradient(listOf(Color(0x00000000), Color(0x55000000)), x0 - 2.2f * u, x0), Offset(x0 - 2.2f * u, yt + u), Size(2.2f * u, hgt - u))
    drawRect(Brush.horizontalGradient(listOf(Color(0x55000000), Color(0x00000000)), x1, x1 + 2.2f * u), Offset(x1, yt + u), Size(2.2f * u, hgt - u))
    // dessus (trapèze fuyant vers le fond)
    path.rewind(); path.moveTo(x0, yt); path.lineTo(x1, yt); path.lineTo(x1 - inset, yt - td); path.lineTo(x0 + inset, yt - td); path.close()
    drawPath(path, Brush.verticalGradient(listOf(m.topLo, m.topHi), yt - td, yt))
    drawPath(path, Color.White.copy(alpha = 0.55f), style = Stroke(0.28f * u, join = StrokeJoin.Round))
    // face avant : dégradé vertical du métal + ombrage « cylindre » sur les bords
    drawRect(Brush.verticalGradient(0f to m.hi, 0.30f to m.mid, 1f to m.lo, startY = yt, endY = fy), Offset(x0, yt), Size(x1 - x0, hgt))
    drawRect(Brush.horizontalGradient(0f to Color(0x47000000), 0.16f to Color(0x00000000), 0.62f to Color(0x00FFFFFF), 0.80f to Color(0x30FFFFFF), 0.90f to Color(0x00000000), 1f to Color(0x52000000), startX = x0, endX = x1),
        Offset(x0, yt), Size(x1 - x0, hgt))
    clipRect(x0, yt, x1, fy) {
        // plaque en creux : ombre intérieure en haut, filet clair en bas
        val px0 = x0 + 2.4f * u; val px1 = x1 - 2.4f * u; val py0 = yt + 2.2f * u; val py1 = fy - 3.0f * u
        if (py1 - py0 > 2f * u) {
            val r = androidx.compose.ui.geometry.CornerRadius(1.6f * u, 1.6f * u)
            drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(px0, py0 + 0.35f * u), Size(px1 - px0, py1 - py0), r)
            drawRoundRect(m.ink.copy(alpha = 0.55f), Offset(px0, py0 - 0.25f * u), Size(px1 - px0, py1 - py0), r)
            drawRoundRect(Brush.verticalGradient(listOf(lerpM(m.mid, m.lo, 0.55f), lerpM(m.mid, m.lo, 0.15f)), py0, py1), Offset(px0, py0), Size(px1 - px0, py1 - py0), r)
        }
        // socle : bandeau sombre au pied, filet de lumière au-dessus
        drawRect(m.ink.copy(alpha = 0.50f), Offset(x0, fy - 1.9f * u), Size(x1 - x0, 1.9f * u))
        drawRect(Color.White.copy(alpha = 0.35f), Offset(x0, fy - 2.2f * u), Size(x1 - x0, 0.3f * u))
        // le chiffre, en relief (lauriers pour le vainqueur)
        val ts = min((py1 - py0) * 0.86f, s.bw * u * 0.42f)
        val ty = (py0 + py1) / 2f + ts * 0.36f
        if (py1 - py0 > 3f * u) {
            if (s.rank == 0) for (side in intArrayOf(-1, 1)) for (k in 0 until 5) {
                val a = -0.95f + k * 0.46f; val rr = ts * 0.78f
                val lx = cx + side * (ts * 0.16f + cos(a) * rr); val ly = (py0 + py1) / 2f - sin(a) * rr * 0.80f
                rotate(side * (58f - k * 27f), Offset(lx, ly)) {
                    drawOval(m.ink.copy(alpha = 0.55f), Offset(lx - ts * 0.075f, ly - ts * 0.17f + 0.25f * u), Size(ts * 0.15f, ts * 0.34f))
                    drawOval(Brush.verticalGradient(listOf(m.topHi, m.mid), ly - ts * 0.17f, ly + ts * 0.17f), Offset(lx - ts * 0.075f, ly - ts * 0.17f), Size(ts * 0.15f, ts * 0.34f))
                }
            }
            drawIntoCanvas { c ->
                val nc = c.nativeCanvas; val label = "${s.rank + 1}"
                num.textSize = ts; num.style = Paint.Style.FILL; num.shader = null
                num.color = m.ink.toArgb()
                for (k in 4 downTo 1) nc.drawText(label, cx, ty + k * ts * 0.022f, num)                      // tranche du chiffre
                num.style = Paint.Style.STROKE; num.strokeWidth = ts * 0.085f; num.strokeJoin = Paint.Join.ROUND
                nc.drawText(label, cx, ty, num)
                num.style = Paint.Style.FILL; num.color = android.graphics.Color.WHITE
                nc.drawText(label, cx, ty, num)
            }
        }
        // reflet oblique qui traverse la face toutes les 3 s (décalé d'une marche à l'autre)
        val ph = ((t * 0.36f + s.rank * 0.23f) % 1f) * 2.6f - 0.8f
        if (ph > -0.4f && ph < 1.4f) {
            val bx = x0 + (x1 - x0) * ph; val bwd = 5.5f * u; val sl = hgt * 0.45f
            path.rewind(); path.moveTo(bx + sl, yt); path.lineTo(bx + sl + bwd, yt); path.lineTo(bx + bwd, fy); path.lineTo(bx, fy); path.close()
            drawPath(path, Brush.horizontalGradient(listOf(Color(0x00FFFFFF), Color(0x70FFFFFF), Color(0x00FFFFFF)), bx, bx + sl + bwd))
        }
    }
    // arête vive en haut de la face
    drawLine(Color.White.copy(alpha = 0.95f), Offset(x0, yt), Offset(x1, yt), 0.45f * u, StrokeCap.Round)
}

/** Un bolide (vu de face) : il tombe sur sa marche, s'écrase un peu, puis fête ça — le vainqueur saute de joie. */
private fun DrawScope.drawRacer(s: PSlot, img: ImageBitmap, filter: ColorFilter?, ox: Float, u: Float, baseY: Float, t: Float) {
    val k = ((t - s.dropAt) / DROP_DUR).coerceIn(0f, 1f)
    if (k <= 0f) return
    val win = s.rank == 0
    val maxW = (if (win) 28f else 23.5f) * u; val maxH = (if (win) 21f else 17.5f) * u
    val sc = min(maxW / img.width, maxH / img.height)
    val dw = img.width * sc; val dh = img.height * sc
    val cx = ox + s.cx * u
    var lift = (1f - k * k) * 26f * u                                   // chute qui accélère
    var sx = 1f; var sy = 1f; var tilt = 0f
    val since = t - s.dropAt - DROP_DUR
    if (since >= 0f) {
        val q = (since / 0.30f).coerceIn(0f, 1f)
        val squash = if (q < 1f) sin(q * 3.1416f) * (1f - q) else 0f
        sy = 1f - 0.24f * squash; sx = 1f + 0.16f * squash
        if (win && since > 0.42f) {
            // sauts de joie : 55 % du cycle en l'air, le reste à s'écraser puis se détendre
            val ph = ((since - 0.42f) % 0.92f) / 0.92f
            if (ph < 0.55f) { val a = ph / 0.55f; lift = sin(a * 3.1416f) * 3.6f * u; sy = 1f + 0.05f * sin(a * 3.1416f); sx = 1f - 0.03f * sin(a * 3.1416f); tilt = sin(a * 6.2832f) * 2.2f }
            else { val b = (ph - 0.55f) / 0.45f; val sq = sin(b * 3.1416f) * (1f - b); sy = 1f - 0.12f * sq; sx = 1f + 0.08f * sq }
        } else if (!win && since > 0.35f) {
            // les deux autres : petit balancement content
            val w = sin((since - 0.35f) * (if (s.rank == 1) 4.6f else 4.0f))
            sy = 1f + 0.028f * w; sx = 1f - 0.018f * w; tilt = w * 1.4f
        }
        // nuage de poussière à l'atterrissage
        if (q < 1f) for (side in intArrayOf(-1, 1)) for (j in 0 until 3) {
            val d = (0.30f + 0.12f * j) * dw + q * (4f + 2f * j) * u
            drawCircle(Color.White.copy(alpha = 0.55f * (1f - q)), (1.5f - 0.3f * j) * u * (0.5f + q), Offset(cx + side * d, baseY - (0.4f + 0.9f * j) * u * q))
        }
    }
    // ombre de contact sur la marche (elle rétrécit quand le bolide est en l'air)
    val air = (lift / (8f * u)).coerceIn(0f, 1f)
    drawOval(Color(0xFF1A0E00).copy(alpha = 0.40f * (1f - 0.7f * air) * k), Offset(cx - dw * 0.44f * (1f - 0.3f * air), baseY - 0.9f * u), Size(dw * 0.88f * (1f - 0.3f * air), 1.8f * u))
    withTransform({ translate(cx, baseY - lift); rotate(tilt, Offset.Zero); scale(sx, sy, Offset.Zero) }) {
        drawImage(img, dstOffset = IntOffset((-dw / 2f).toInt(), (-dh).toInt()), dstSize = IntSize(dw.toInt(), dh.toInt()), alpha = (k * 3f).coerceIn(0f, 1f), colorFilter = filter)
    }
}

/** Étincelle à quatre branches (éclat sur le métal). */
private fun DrawScope.drawGlint(c: Offset, r: Float, a: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF2B8).copy(alpha = 0.6f * a), Color(0x00FFF2B8)), c, r * 1.6f), r * 1.6f, c, blendMode = BlendMode.Plus)
    val p = Path().apply {
        moveTo(c.x, c.y - r); quadraticBezierTo(c.x, c.y, c.x + r, c.y); quadraticBezierTo(c.x, c.y, c.x, c.y + r)
        quadraticBezierTo(c.x, c.y, c.x - r, c.y); quadraticBezierTo(c.x, c.y, c.x, c.y - r); close()
    }
    drawPath(p, Color.White.copy(alpha = a))
}

/**
 * Canons à confettis : deux gerbes partent des coins de la scène vers le haut, freinent, puis retombent en papillonnant
 * (les papiers tournent sur eux-mêmes : on les voit de face puis de profil). [since] = secondes depuis le tir.
 */
private fun DrawScope.drawConfetti(since: Float, ox: Float, u: Float, fy: Float) {
    if (since > 4.9f) return
    for (i in 0 until 72) {
        val tau = since - hash01(i, 17) * 0.22f
        if (tau <= 0f) continue
        val fade = 1f - ((tau - 3.4f) / 1.2f).coerceIn(0f, 1f)
        if (fade <= 0f) continue
        val left = i % 2 == 0
        // gerbe en éventail : de presque à plat (vers le centre de la scène) à presque verticale, vitesses très variées
        val ang = Math.toRadians((38f + 46f * hash01(i, 19)).toDouble()).toFloat()
        val v = (62f + 84f * hash01(i, 23)) * u
        val drag = 1f - exp(-2.3f * tau)
        val fall = (9f + 11f * hash01(i, 41)) * u                       // vitesse de chute, une fois le papier freiné
        val x = (if (left) ox + 2f * u else ox + 98f * u) + (if (left) 1f else -1f) * cos(ang) * v * drag / 2.3f + sin(tau * (2.4f + 2f * hash01(i, 43)) + i) * 1.6f * u
        val y = fy - 3f * u - sin(ang) * v * drag / 2.3f + fall * (tau - (1f - exp(-2f * tau)) / 2f)
        val w = (2.0f + 1.3f * hash01(i, 29)) * u; val h = w * 0.62f * abs(cos(tau * (5f + 4f * hash01(i, 31)) + i))
        rotate(tau * (140f + 220f * hash01(i, 37)) * (if (left) 1f else -1f) + i * 41f, Offset(x, y)) {
            drawRect(CONFETTI[i % CONFETTI.size].copy(alpha = fade), Offset(x - w / 2f, y - h / 2f), Size(w, h.coerceAtLeast(0.12f * u)))
        }
    }
}

private fun lerpM(a: Color, b: Color, k: Float): Color = androidx.compose.ui.graphics.lerp(a, b, k)

/**
 * Étoiles de la course, dessinées (pas un caractère de police) : or biseauté avec contour, celle du milieu plus grande.
 * Chacune claque à son tour, avec une petite gerbe d'éclats ; les étoiles non gagnées restent en creux.
 */
@Composable
internal fun ResultStars(stars: Int, t: Float, modifier: Modifier = Modifier) {
    val path = remember { Path() }
    Canvas(modifier) {
        val h = size.height
        for (i in 0 until 3) {
            val r = h * (if (i == 1) 0.50f else 0.40f)
            val c = Offset(size.width / 2f + (i - 1) * h * 1.02f, if (i == 1) h * 0.50f else h * 0.60f)
            val at = 0.4f + i * 0.35f
            val on = i < stars && t > at
            val p = ((t - at) / 0.32f).coerceIn(0f, 1f)
            val sc = if (on) easeOutBack(p) * (1f + 0.35f * (1f - p)) else 1f
            path.rewind()
            for (k in 0 until 10) {
                val a = -1.5708f + k * 0.62832f + (i - 1) * 0.10f; val rr = r * sc * (if (k % 2 == 0) 1f else 0.50f)
                if (k == 0) path.moveTo(c.x + cos(a) * rr, c.y + sin(a) * rr) else path.lineTo(c.x + cos(a) * rr, c.y + sin(a) * rr)
            }
            path.close()
            if (!on) {
                drawPath(path, Color(0x66120C2E)); drawPath(path, Color.White.copy(alpha = 0.30f), style = Stroke(r * 0.09f, join = StrokeJoin.Round))
                continue
            }
            drawPath(path, Color(0x55000000), style = Stroke(r * 0.30f, join = StrokeJoin.Round))
            withTransform({ translate(0f, -r * 0.05f) }) {
                drawPath(path, Color(0xFF8A4B00), style = Stroke(r * 0.26f, join = StrokeJoin.Round))
                drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFF6B8), Color(0xFFFFCB3D), Color(0xFFF59B00)), c.y - r, c.y + r))
                drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFF6B8), Color(0xFFFFCB3D), Color(0xFFF59B00)), c.y - r, c.y + r), style = Stroke(r * 0.10f, join = StrokeJoin.Round))
                // facette claire en haut à gauche
                clipRect(c.x - r * 1.2f, c.y - r * 1.2f, c.x + r * 0.05f, c.y - r * 0.05f) { drawPath(path, Color.White.copy(alpha = 0.38f)) }
            }
            // gerbe d'éclats à l'apparition
            if (p < 1f) for (k in 0 until 8) {
                val a = k * 0.7854f + 0.39f; val r0 = r * (1.15f + 0.9f * p); val r1 = r0 + r * 0.38f * (1f - p)
                drawLine((if (k % 2 == 0) Color.White else V_GOLD).copy(alpha = 1f - p), Offset(c.x + cos(a) * r0, c.y + sin(a) * r0), Offset(c.x + cos(a) * r1, c.y + sin(a) * r1), r * 0.11f, StrokeCap.Round)
            }
        }
    }
}
