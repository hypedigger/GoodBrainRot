package com.goodbrainrot.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.AmpEffect
import com.goodbrainrot.app.audio.GuitarAmp
import com.goodbrainrot.app.data.GuitarControls
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------
// Boutons et sélecteur dessinés sur la caisse : on les tourne (ou on tape dessus), et le son change
// tout de suite, même sur les notes qui sonnent déjà. Chaque guitare retrouve ses réglages.
// ---------------------------------------------------------------------------------------------

/** Position des boutons d'une guitare ; lue par leur seul calque de dessin. */
internal class GuitarPanel(private val typeId: String) {
    val controls = GuitarControls.of(typeId)
    private val turn = List(controls.knobs.size) { mutableFloatStateOf(Settings.guitarKnob(typeId, it, controls.knobs[it].start)) }
    /** -1, 0 ou 1 : micro rond, les deux, micro brillant. */
    var lever by mutableIntStateOf(if (controls.lever) Settings.guitarKnob(typeId, LEVER, 0f).roundToInt().coerceIn(-1, 1) else 0)
        private set

    fun value(k: Int): Float = turn[k].floatValue

    fun apply(amp: GuitarAmp) {
        amp.clearEffects()
        controls.knobs.forEachIndexed { k, knob -> amp.set(knob.effect, value(k)) }
        amp.pickup = lever.toFloat()
    }

    fun set(k: Int, v: Float, amp: GuitarAmp) {
        turn[k].floatValue = v.coerceIn(0f, 1f)
        amp.set(controls.knobs[k].effect, value(k))
    }
    /** Un simple appui : le cran suivant, puis retour à zéro. */
    fun next(k: Int, amp: GuitarAmp) = set(k, if (value(k) > 0.97f) 0f else ((value(k) * STEPS + 0.05f).toInt() + 1f) / STEPS, amp)
    fun flip(amp: GuitarAmp) { lever = if (lever == 1) -1 else lever + 1; amp.pickup = lever.toFloat(); save() }

    fun save() {
        for (k in controls.knobs.indices) Settings.setGuitarKnob(typeId, k, value(k))
        if (controls.lever) Settings.setGuitarKnob(typeId, LEVER, lever.toFloat())
    }

    companion object { const val STEPS = 4; private const val LEVER = 9 }
}

/** Où sont les boutons, dans le repère de l'instrument. Recalculé avec le reste de la géométrie. */
internal class GuitarPanelPlace {
    var count = 0; private set
    val u = FloatArray(2); val v = FloatArray(2)
    var r = 0f; private set
    var hasLever = false; private set
    var leverU = 0f; private set
    var leverV = 0f; private set

    fun set(g: GuitarGeom, controls: GuitarControls) {
        count = controls.knobs.size; hasLever = controls.lever
        val dp = g.dp; val b = g.bodyLen
        val n = g.n
        val inner = max(g.stringV(n - 1, g.uJoint), g.stringV(n - 1, g.uEnd)) + 20f * dp
        val outer = g.w - 7f * dp
        // les deux boutons tiennent entre le haut de la caisse et le bas de l'écran, sans se toucher
        r = min(min((outer - inner) / 2f, b * 0.205f), 40f * dp)
        val mid = if (outer - inner > 2.4f * r) min(outer - r, inner + (outer - inner) * 0.55f) else (inner + outer) / 2f
        if (count == 1) { u[0] = g.uJoint + b * 0.60f; v[0] = mid }
        else if (count == 2) {
            u[1] = g.l - r - 9f * dp; u[0] = max(g.uJoint + r * 0.9f, u[1] - max(2f * r + 13f * dp, b * 0.46f))
            v[0] = mid; v[1] = mid
        }
        val left = min(g.stringV(0, g.uJoint), g.stringV(0, g.uEnd)) - 18f * dp
        leverV = max(20f * dp, left * 0.5f); leverU = g.uJoint + b * 0.62f
    }

    /** Bouton sous le doigt : 0 ou 1, 2 pour le sélecteur, -1 si c'est une corde. */
    fun at(g: GuitarGeom, uu: Float, vv: Float): Int {
        val dp = g.dp
        if (hasLever && vv < g.stringV(0, uu.coerceIn(g.uNut, g.uBridge)) - 12f * dp && hypot(uu - leverU, vv - leverV) < 40f * dp) return LEVER
        if (count == 0 || vv < g.stringV(g.n - 1, uu.coerceIn(g.uNut, g.uBridge)) + 12f * dp) return -1
        var best = -1; var d = r + 12f * dp
        for (k in 0 until count) { val h = hypot(uu - u[k], vv - v[k]); if (h < d) { d = h; best = k } }
        return best
    }
    companion object { const val LEVER = 2 }
}

private val knobPath = Path()

/** Un bouton : crans lumineux autour, jupe moletée, dessus mat, repère, et le dessin de son effet. */
internal fun DrawScope.drawGuitarKnob(c: Offset, r: Float, dp: Float, look: GuitarLook, effect: AmpEffect, value: Float) {
    val base = look.knob
    val pale = base.red + base.green + base.blue > 1.6f
    val ink = if (pale) Color(0xFF2A2A2E) else Color(0xFFF4F1EA)
    // socle : le même noir doux partout, pour que les crans se lisent sur toutes les caisses
    drawCircle(Color.Black, r * 1.04f, Offset(c.x + 2.5f * dp, c.y + 3.5f * dp), alpha = 0.34f)
    drawCircle(Brush.verticalGradient(listOf(Color(0xFF1B1A20), Color(0xFF2B2A32)), c.y - r, c.y + r), r, c)
    drawCircle(Color.White, r - 0.6f * dp, c, alpha = 0.14f, style = Stroke(1f * dp))
    val dots = 9
    for (k in 0 until dots) {
        val f = k / (dots - 1f)
        val a = angle(f)
        val p = Offset(c.x + sin(a) * r * 0.86f, c.y - cos(a) * r * 0.86f)
        val lit = ((value - (f - 0.5f / (dots - 1))) * (dots - 1)).coerceIn(0f, 1f) * (if (value < 0.02f) 0f else 1f)
        if (lit > 0f) drawCircle(look.accent, r * 0.13f, p, alpha = 0.28f * lit)
        drawCircle(lerp(Color(0xFF57555F), lerp(look.accent, Color.White, 0.25f), lit), r * 0.062f, p)
    }
    // jupe moletée
    val rs = r * 0.70f
    drawCircle(Color.Black, rs * 1.03f, Offset(c.x + 1.2f * dp, c.y + 2f * dp), alpha = 0.45f)
    drawCircle(Brush.linearGradient(listOf(lerp(base, Color.White, 0.10f), lerp(base, Color.Black, 0.48f)), Offset(c.x - rs, c.y - rs), Offset(c.x + rs, c.y + rs)), rs, c)
    val turn = angle(value)
    for (k in 0 until 26) {
        val a = turn + k * 2f * PI.toFloat() / 26f
        drawLine(Color.Black, Offset(c.x + sin(a) * rs * 0.86f, c.y - cos(a) * rs * 0.86f), Offset(c.x + sin(a) * rs, c.y - cos(a) * rs), 1.1f * dp, alpha = 0.32f)
    }
    val rt = rs * 0.84f
    drawCircle(Brush.linearGradient(listOf(lerp(base, Color.White, if (pale) 0.35f else 0.22f), base, lerp(base, Color.Black, 0.16f)), Offset(c.x - rt, c.y - rt), Offset(c.x + rt, c.y + rt)), rt, c)
    drawCircle(Color.White, rt - 0.5f * dp, c, alpha = if (pale) 0.45f else 0.16f, style = Stroke(1f * dp))
    // repère au bord, puis le dessin de l'effet, toujours droit
    drawLine(if (value > 0.02f) lerp(look.accent, Color.Black, if (pale) 0.35f else 0f) else ink, Offset(c.x + sin(turn) * rt * 0.66f, c.y - cos(turn) * rt * 0.66f), Offset(c.x + sin(turn) * rt * 0.95f, c.y - cos(turn) * rt * 0.95f), max(2.4f * dp, r * 0.09f), StrokeCap.Round)
    effectMark(effect, c, rt * 0.50f, ink)
}

/** -135° à +135° depuis le haut, comme sur un ampli. */
private fun angle(value: Float): Float = (-0.75f + 1.5f * value) * PI.toFloat()

private fun DrawScope.effectMark(effect: AmpEffect, c: Offset, s: Float, ink: Color) {
    val p = knobPath; p.reset()
    val line = Stroke(s * 0.24f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun x(f: Float) = c.x + f * s
    fun y(f: Float) = c.y + f * s
    when (effect) {
        AmpEffect.DRIVE -> {   // éclair
            p.moveTo(x(0.22f), y(-0.95f)); p.lineTo(x(-0.62f), y(0.16f)); p.lineTo(x(-0.06f), y(0.16f)); p.lineTo(x(-0.22f), y(0.95f)); p.lineTo(x(0.62f), y(-0.20f)); p.lineTo(x(0.06f), y(-0.20f)); p.close()
            drawPath(p, ink, alpha = 0.9f)
        }
        AmpEffect.TREMOLO -> {   // vague
            p.moveTo(x(-0.95f), y(0f))
            for (k in 0 until 4) { val a = -0.95f + k * 0.475f; val h = if (k % 2 == 0) -0.95f else 0.95f; p.quadraticTo(x(a + 0.2375f), y(h), x(a + 0.475f), y(0f)) }
            drawPath(p, ink, alpha = 0.9f, style = line)
        }
        AmpEffect.ECHO -> {   // le son qui s'éloigne
            drawCircle(ink, s * 0.20f, Offset(x(-0.72f), y(0f)), alpha = 0.95f)
            for (k in 0 until 3) { val q = 0.45f + k * 0.42f; val o = Offset(x(-0.72f - q), y(-q)); drawArc(ink, -42f, 84f, false, o, androidx.compose.ui.geometry.Size(2 * q * s, 2 * q * s), alpha = 0.95f - 0.24f * k, style = line) }
        }
        AmpEffect.SWIRL -> {   // spirale
            for (k in 0..40) { val t = k / 40f; val a = t * 4.6f * PI.toFloat() / 1.1f; val q = 0.08f + 0.86f * t; if (k == 0) p.moveTo(x(q * cos(a)), y(q * sin(a))) else p.lineTo(x(q * cos(a)), y(q * sin(a))) }
            drawPath(p, ink, alpha = 0.9f, style = Stroke(s * 0.20f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        AmpEffect.SHINE -> {   // éclat à quatre branches
            for (k in 0 until 8) { val a = k * PI.toFloat() / 4f; val q = if (k % 2 == 0) 1f else 0.30f; if (k == 0) p.moveTo(x(0f), y(-q)) else p.lineTo(x(q * sin(a)), y(-q * cos(a))) }
            p.close(); drawPath(p, ink, alpha = 0.9f)
        }
        AmpEffect.WAH -> {   // une bouche grande ouverte : ouah
            p.moveTo(x(-0.88f), y(-0.50f)); p.quadraticTo(x(0f), y(-0.72f), x(0.88f), y(-0.50f))
            p.cubicTo(x(0.92f), y(0.55f), x(0.42f), y(0.92f), x(0f), y(0.92f)); p.cubicTo(x(-0.42f), y(0.92f), x(-0.92f), y(0.55f), x(-0.88f), y(-0.50f)); p.close()
            drawPath(p, ink, alpha = 0.92f)
            drawLine(Color(0xFFFFFFFF), Offset(x(-0.56f), y(-0.38f)), Offset(x(0.56f), y(-0.38f)), s * 0.20f, StrokeCap.Round)
            drawOval(Color(0xFFE8737A), Offset(x(-0.42f), y(0.28f)), androidx.compose.ui.geometry.Size(0.84f * s, 0.50f * s))
        }
    }
}

/** Le sélecteur de micro : une petite tirette à trois crans ; en haut, plus brillant, en bas, plus rond. */
internal fun DrawScope.drawGuitarLever(c: Offset, dp: Float, look: GuitarLook, position: Int) {
    val k = 1.15f * dp
    val w = 13f * k; val h = 27f * k
    fun bar(x: Float, y: Float, hw: Float, hh: Float, brush: Brush, alpha: Float = 1f) = drawRoundRect(brush, Offset(x - hw, y - hh), androidx.compose.ui.geometry.Size(2 * hw, 2 * hh), androidx.compose.ui.geometry.CornerRadius(hw, hw), alpha)
    bar(c.x + 2f * dp, c.y + 3f * dp, w, h, Brush.verticalGradient(listOf(Color.Black, Color.Black)), 0.30f)
    bar(c.x, c.y, w, h, Brush.verticalGradient(listOf(Color(0xFF1B1A20), Color(0xFF2F2E37)), c.y - h, c.y + h))
    bar(c.x, c.y, 3.4f * k, h - 9f * k, Brush.verticalGradient(listOf(Color(0xFF08080A), Color(0xFF17161B)), c.y - h, c.y + h))
    for (s in -1..1) drawCircle(if (s == position) lerp(look.accent, Color.White, 0.25f) else Color(0xFF57555F), 1.7f * k, Offset(c.x + 9f * k, c.y - s * 14f * k))
    val t = Offset(c.x - 1f * k, c.y - position * 14f * k)
    drawCircle(Color.Black, 7.6f * k, Offset(t.x + 1.5f * dp, t.y + 2.5f * dp), alpha = 0.45f)
    drawCircle(Brush.linearGradient(listOf(Color(0xFFFFF8E8), Color(0xFFC4B28A)), Offset(t.x - 7f * k, t.y - 7f * k), Offset(t.x + 7f * k, t.y + 7f * k)), 7.4f * k, t)
    drawCircle(Color.Black, 4.2f * k, t, alpha = 0.10f, style = Stroke(1.4f * k))
}
