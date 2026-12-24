package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

// ===========================================================================
// Vroum — éléments de jeu façon Burnout / Mario Kart : bouton BOOST (une tape = un segment) dont le pourtour
// EST la jauge à 4 niveaux, éclat « prêt ! » partagé avec le bouton SAUT, case d'objet (roulette puis minuterie),
// compteur de takedowns.
// ===========================================================================

private val BOOST_HOT = Color(0xFFFF7A1A)
private val HUD_NIGHT = Color(0xFF171233)
/** Couleur de chacun des 4 niveaux de la jauge (du plus froid au plus chaud : elle « monte en température »). */
private val BOOST_LEVELS = listOf(Color(0xFF5FE4FF), Color(0xFF63A8FF), Color(0xFFB085FF), Color(0xFFFF6DB6))

/** Horloge murale en secondes (les animations d'interface ne ralentissent pas avec les ralentis du jeu). */
internal class HudClock { private val t0 = FramePacer.playTime(); val now: Float get() = (FramePacer.playTime() - t0) / 1e9f }

/** Rebond amorti d'un bouton qui vient de se recharger : 1 → 1 + [amp] → 1 ([p] = 0..1). */
internal fun readyPunch(p: Float, amp: Float): Float = if (p <= 0f || p >= 1f) 1f else 1f + amp * exp(-5.5f * p) * cos(p * 10f) * (1f - p)

/**
 * Éclat « c'est prêt ! » autour d'un bouton rond : deux ondes qui s'élargissent et une couronne d'étincelles qui
 * fuient. [p] = avancement 0..1, [r] = rayon du bouton, [reach] = portée (en rayons). Rien n'est dessiné hors de 0..1.
 */
internal fun DrawScope.drawReadyBurst(p: Float, c: Offset, r: Float, main: Color, reach: Float = 0.9f, rays: Int = 12) {
    if (p <= 0f || p >= 1f) return
    val e = 1f - (1f - p) * (1f - p) * (1f - p)                    // part vite, finit en douceur
    val fade = (1f - p) * (1f - p)
    drawCircle(main.copy(alpha = 0.30f * fade), r * (1f + reach * 0.55f * e), c)
    drawCircle(Color.White.copy(alpha = fade), r * (1.02f + reach * e), c, style = Stroke(r * 0.20f * (1f - p) + 1f))
    val p2 = ((p - 0.16f) / 0.84f).coerceIn(0f, 1f); val e2 = 1f - (1f - p2) * (1f - p2)
    if (p2 > 0f) drawCircle(main.copy(alpha = 0.8f * (1f - p2)), r * (1.02f + reach * 0.62f * e2), c, style = Stroke(r * 0.10f * (1f - p2) + 1f))
    for (i in 0 until rays) {
        val a = (i + 0.5f) / rays * 6.2832f - 1.5708f
        val long = i % 2 == 0
        val r0 = r * (1.10f + reach * (if (long) 0.95f else 0.70f) * e)
        val len = r * (if (long) 0.34f else 0.20f) * (1f - p)
        val ca = cos(a); val sa = sin(a)
        drawLine(if (long) Color.White.copy(alpha = fade) else main.copy(alpha = fade), Offset(c.x + ca * r0, c.y + sa * r0), Offset(c.x + ca * (r0 + len), c.y + sa * (r0 + len)),
            strokeWidth = r * (if (long) 0.085f else 0.065f), cap = StrokeCap.Round)
    }
}

/** Mémoire des animations du bouton BOOST : instants (horloge murale) du dernier plein, de chaque niveau gagné, du dernier cran débloqué. */
/** Une jauge de boost à crans : le bouton BOOST la dessine sans savoir quel jeu la remplit. */
internal interface VGauge { val boost: Float; val boostSeg: Int; val boosting: Boolean }

private class BoostFx {
    val clock = HudClock()
    private var seen = false; private var full = false; private var lvl = 0; private var seg = 1
    var fullAt = -9f; var segAt = -9f; var segIdx = -1
    val lvlAt = FloatArray(VroumGame.MAX_SEG) { -9f }
    fun update(g: VGauge): Float {
        val now = clock.now
        val f = g.boost >= g.boostSeg - 0.01f
        val l = (g.boost + 0.01f).toInt().coerceIn(0, g.boostSeg)
        if (seen) {
            if (f && !full) fullAt = now
            if (l > lvl) for (i in lvl until l) lvlAt[i] = now
            if (g.boostSeg > seg) { segAt = now; segIdx = g.boostSeg - 1 }
        }
        seen = true; full = f; lvl = l; seg = g.boostSeg
        return now
    }
}

private const val GAUGE_START = 135f          // la jauge part d'en bas à gauche…
private const val GAUGE_SWEEP = 270f          // … et fait les trois quarts du tour (le nom du bouton occupe le bas)

/**
 * Bouton BOOST : UNE TAPE brûle un niveau de jauge (rien à tenir). Son pourtour est un compte-tours à QUATRE crans :
 * éteints tant qu'on ne les a pas gagnés (takedowns), ils se remplissent l'un après l'autre et claquent en blanc quand
 * ils sont pleins. Jauge pleine : éclat, rebond du bouton, puis un reflet qui court le long de la jauge.
 */
@Composable
internal fun BoostButton(g: VGauge, frame: Int, modifier: Modifier = Modifier, onTap: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") frame
    val fx = remember(g) { BoostFx() }
    val now = fx.update(g)
    val ready = g.boost > 0.12f
    val on = g.boosting
    val full = g.boost >= g.boostSeg - 0.01f
    val burst = (now - fx.fullAt) / 0.75f                                  // 0..1 pendant l'éclat « jauge pleine »
    val sc = (if (on) 0.93f else if (full) 1f + 0.035f * sin(now * 7f) else 1f) * readyPunch(burst, 0.26f)
    // (« recommencer » change de partie sans refaire le bouton : toujours le dernier [onTap] reçu, jamais celui de la partie d'avant)
    val tap by rememberUpdatedState(onTap)
    Box(modifier.size(100.dp).scale(sc).semantics(mergeDescendants = true) { role = Role.Button; onClick { tap(); true } }.pointerInput(Unit) { detectTapGestures(onPress = { tap() }) },   // (au contact du doigt : réponse immédiate)
        contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width; val c = center; val rad = w / 2f
            val ringW = w * 0.115f; val ringR = rad - w * 0.095f              // épaisseur et rayon moyen de la jauge
            val faceR = rad - w * 0.185f
            // ---- halo quand la jauge est pleine, ombre portée, lunette sombre
            if (full && !on) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF0B0).copy(alpha = 0.55f + 0.2f * sin(now * 7f)), Color(0x00FFF0B0)), c, rad * 1.45f), rad * 1.45f, c)
            if (on) drawCircle(Brush.radialGradient(listOf(BOOST_HOT.copy(alpha = 0.7f), Color(0x00FF7A1A)), c, rad * 1.4f), rad * 1.4f, c)
            drawCircle(Brush.radialGradient(listOf(Color(0x66000000), Color(0x00000000)), Offset(c.x, c.y + w * 0.06f), rad * 1.16f), rad * 1.16f, Offset(c.x, c.y + w * 0.06f))
            drawCircle(HUD_NIGHT.copy(alpha = 0.94f), rad)
            drawCircle(Color.White.copy(alpha = if (ready) 0.85f else 0.45f), rad - w * 0.012f, style = Stroke(w * 0.024f))
            // ---- LA JAUGE : 4 crans. Éteint = pas encore gagné ; rail clair = gagné mais vide ; couleur = plein.
            val n = VroumGame.MAX_SEG
            val capDeg = Math.toDegrees((ringW / 2f / ringR).toDouble()).toFloat()        // (les bouts arrondis débordent d'autant)
            val gap = 5.5f + capDeg * 2f
            val segSweep = (GAUGE_SWEEP - gap * (n - 1)) / n
            val tl = Offset(c.x - ringR, c.y - ringR); val sz = Size(ringR * 2f, ringR * 2f)
            for (i in 0 until n) {
                val a0 = GAUGE_START + i * (segSweep + gap)
                val owned = i < g.boostSeg
                val col = BOOST_LEVELS[i]
                val unlock = if (i == fx.segIdx) 1f - ((now - fx.segAt) / 0.7f).coerceIn(0f, 1f) else 0f      // cran tout juste débloqué
                if (!owned) {                                               // cran pas encore gagné : une alvéole vide, bien visible
                    drawArc(Color.White.copy(alpha = 0.34f), a0, segSweep, false, tl, sz, style = Stroke(ringW * 0.86f, cap = StrokeCap.Round))
                    drawArc(Color(0xFF0E0A22), a0, segSweep, false, tl, sz, style = Stroke(ringW * 0.56f, cap = StrokeCap.Round)); continue }
                drawArc(Color.White.copy(alpha = 0.30f + 0.5f * unlock), a0, segSweep, false, tl, sz, style = Stroke(ringW * (1f + 0.5f * unlock), cap = StrokeCap.Round))
                val f = (g.boost - i).coerceIn(0f, 1f)
                if (f > 0.02f) {
                    val burning = on && f < 0.999f
                    val body = if (burning) lerpC(col, Color(0xFFFFF3B0), 0.55f + 0.45f * sin(now * 38f)) else col
                    drawArc(body, a0, segSweep * f, false, tl, sz, style = Stroke(ringW, cap = StrokeCap.Round))
                    // reflet de « tube » sur le bord intérieur, et tête brillante tant que le cran n'est pas plein
                    drawArc(Color.White.copy(alpha = 0.55f), a0, segSweep * f, false, Offset(tl.x + ringW * 0.22f, tl.y + ringW * 0.22f), Size(sz.width - ringW * 0.44f, sz.height - ringW * 0.44f), style = Stroke(ringW * 0.20f, cap = StrokeCap.Round))
                    if (f < 0.999f) { val a = Math.toRadians((a0 + segSweep * f).toDouble()); drawCircle(Color.White, ringW * 0.42f, Offset(c.x + cos(a).toFloat() * ringR, c.y + sin(a).toFloat() * ringR)) }
                }
                // le cran claque en blanc à l'instant où il est plein
                val pop = 1f - ((now - fx.lvlAt[i]) / 0.45f).coerceIn(0f, 1f)
                if (pop > 0f) drawArc(Color.White.copy(alpha = pop), a0, segSweep, false, tl, sz, style = Stroke(ringW * (1f + 0.9f * pop * pop), cap = StrokeCap.Round))
                if (unlock > 0f) drawArc(V_GOLD.copy(alpha = unlock), a0, segSweep, false, tl, sz, style = Stroke(ringW * (1.1f + 0.5f * (1f - unlock)), cap = StrokeCap.Round))
            }
            // jauge pleine : un reflet blanc court d'un bout à l'autre des crans
            if (full && !on) { val k = (now * 0.85f) % 1f; val span = GAUGE_SWEEP * g.boostSeg / n
                drawArc(Color.White.copy(alpha = 0.9f * sin(k * 3.1416f)), GAUGE_START + (span - 22f).coerceAtLeast(0f) * k, minOf(22f, span), false, tl, sz, style = Stroke(ringW * 0.8f, cap = StrokeCap.Round)) }
            // ---- le bouton lui-même : disque orange bombé, reflet, flamme qui grandit avec les niveaux pleins
            val face = if (on) listOf(Color(0xFFFFE08A), BOOST_HOT, Color(0xFFE0301E)) else if (ready) listOf(Color(0xFFFFB851), Color(0xFFF7641F), Color(0xFFE23F14))
                       else listOf(Color(0xFF9AA2B6), Color(0xFF6F778C), Color(0xFF5C6478))
            drawCircle(Brush.verticalGradient(face, c.y - faceR, c.y + faceR), faceR, c)
            drawCircle(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.Transparent), c.y - faceR, c.y), faceR * 0.86f, Offset(c.x, c.y - faceR * 0.08f))
            drawCircle(Brush.verticalGradient(face.takeLast(2).map { lerpC(it, Color.Black, 0.25f) }, c.y - faceR, c.y + faceR), faceR, c, style = Stroke(w * 0.018f))
            val lvl = (g.boost + 0.01f).toInt().coerceIn(0, n)
            val fs = faceR * 2f * (0.92f + 0.07f * lvl) * (if (on) 1f + 0.06f * sin(now * 40f) else 1f)   // côté du carré où s'inscrit la flamme
            val fo = Offset(c.x - fs / 2f, c.y - fs * 0.445f)
            val ink = if (ready) Color.White else Color.White.copy(alpha = 0.55f)
            drawPath(flamePath(fo, fs, 1f), Color(0x55000000).copy(alpha = if (ready) 0.30f else 0.12f), style = Stroke(fs * 0.07f, join = StrokeJoin.Round))
            drawPath(flamePath(fo, fs, 1f), ink)
            // cœur de la flamme : il s'allume à partir de deux niveaux pleins
            if (lvl >= 2 && ready) drawPath(flamePath(Offset(c.x - fs * 0.21f, c.y - fs * 0.445f + fs * 0.245f), fs * 0.42f, 1f), if (on) Color(0xFFFF5A1F) else lerpC(Color(0xFFFFC24A), BOOST_HOT, (lvl - 2) / 2f))
            // ---- éclat « jauge pleine »
            drawReadyBurst(burst, c, rad, V_GOLD, reach = 0.95f, rays = 14)
        }
        // le nom du bouton, sur une plaque dans l'ouverture de la jauge
        Text(stringResource(R.string.vroum_boost), color = if (ready) Color.White else Color.White.copy(alpha = 0.7f), fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic,
            fontSize = 12.sp, lineHeight = 14.sp, maxLines = 1, softWrap = false, letterSpacing = 0.5.sp,
            modifier = Modifier.align(Alignment.BottomCenter).offset(y = 3.dp).clip(RoundedCornerShape(50)).background(HUD_NIGHT)
                .border(1.5.dp, Color.White.copy(alpha = if (ready) 0.85f else 0.45f), RoundedCornerShape(50)).padding(horizontal = 9.dp, vertical = 2.dp))
    }
}

private fun lerpC(a: Color, b: Color, t: Float): Color = androidx.compose.ui.graphics.lerp(a, b, t.coerceIn(0f, 1f))

/** Flamme stylisée inscrite dans un carré de côté [s] posé en [o]. */
private fun flamePath(o: Offset, s: Float, fl: Float): Path = Path().apply {
    val x = { v: Float -> o.x + s * v }
    val y = { v: Float -> o.y + s * v }
    moveTo(x(0.50f), y(0.16f / fl)); cubicTo(x(0.78f), y(0.36f), x(0.74f), y(0.60f), x(0.60f), y(0.70f))
    cubicTo(x(0.62f), y(0.60f), x(0.56f), y(0.52f), x(0.50f), y(0.48f))
    cubicTo(x(0.44f), y(0.56f), x(0.40f), y(0.62f), x(0.42f), y(0.70f))
    cubicTo(x(0.24f), y(0.60f), x(0.26f), y(0.38f), x(0.50f), y(0.16f / fl)); close()
}

/** Case d'objet : la roulette défile, puis l'objet actif reste affiché avec le temps qu'il lui reste. */
@Composable
internal fun ItemSlot(g: VroumGame, icons: ArtList, frame: Int, modifier: Modifier = Modifier) {
    @Suppress("UNUSED_EXPRESSION") frame
    val pool = listOf(VWeapon.BOMB, VWeapon.LASER, VWeapon.FLAME, VWeapon.MAGNET, VWeapon.SHIELD, VWeapon.CANNON, VWeapon.STAR, VWeapon.SUPER)
    val spinning = g.roulette > 0f
    val (shown, frac) = when {
        spinning -> pool[((g.elapsed * 16f).toInt()) % pool.size] to 1f
        g.weapon != VWeapon.NONE -> g.weapon to (g.weaponT / g.weapon.dur).coerceIn(0f, 1f)
        g.cannonT > 0f -> VWeapon.CANNON to (g.cannonT / 8f).coerceIn(0f, 1f)
        g.shieldT > 0f -> VWeapon.SHIELD to (g.shieldT / VWeapon.SHIELD.dur).coerceIn(0f, 1f)
        else -> VWeapon.NONE to 0f
    }
    if (shown == VWeapon.NONE) return
    Box(modifier.size(66.dp).shadow(10.dp, RoundedCornerShape(18.dp), clip = false).clip(RoundedCornerShape(18.dp))
        .background(Brush.verticalGradient(listOf(Color(0xF0FFFFFF), Color(0xE6E9E4FF))))
        .border(3.dp, if (spinning) V_GOLD else V_CYAN, RoundedCornerShape(18.dp)), contentAlignment = Alignment.Center) {
        icons.getOrNull(shown.ordinal)?.let { Image(BitmapPainter(it), null, Modifier.fillMaxSize().padding(9.dp), contentScale = ContentScale.Fit) }
        if (!spinning) Canvas(Modifier.fillMaxSize()) {
            drawRoundRect(Color(0x33000000), Offset(size.width * 0.1f, size.height * 0.86f), Size(size.width * 0.8f, size.height * 0.07f), CornerRadius(8f, 8f))
            drawRoundRect(V_CYAN, Offset(size.width * 0.1f, size.height * 0.86f), Size(size.width * 0.8f * frac, size.height * 0.07f), CornerRadius(8f, 8f))
        }
    }
}

/** Compteur de takedowns (il grossit un instant à chaque nouveau takedown). */
@Composable
internal fun TakedownChip(g: VroumGame, frame: Int, modifier: Modifier = Modifier) {
    @Suppress("UNUSED_EXPRESSION") frame
    if (g.takedowns <= 0) return
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(Color(0x88000000)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp)) {
            // éclat d'impact
            val c = Offset(size.width / 2f, size.height / 2f)
            for (i in 0 until 8) { val a = i * 0.7854f; val r = size.width * (if (i % 2 == 0) 0.5f else 0.3f)
                drawLine(V_GOLD, c, Offset(c.x + kotlin.math.cos(a) * r, c.y + sin(a) * r), strokeWidth = size.width * 0.14f, cap = StrokeCap.Round) }
        }
        Text(" ${g.takedowns}", color = Color.White, fontWeight = FontWeight.Black, fontSize = 17.sp)
    }
}
