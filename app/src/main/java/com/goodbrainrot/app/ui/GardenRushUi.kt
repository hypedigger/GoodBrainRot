package com.goodbrainrot.app.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.garden.GardenGame
import com.goodbrainrot.app.ui.garden.RushScene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — interface du mode RUSH : le jardinier animé (personnage dessiné
// en vecteur, morceau par morceau, sur ressorts) qui réagit à tout ce que fait le
// joueur, et un HUD entièrement dessiné (icônes, chiffres en Rubik, pas d'emoji).
// Tout est peint dans UN Canvas, sans recomposition ni allocation par image.
// ===========================================================================

private val RUSH_FONT = FontFamily(Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black))

private val INK = Color(0xFF2B2440)
private val SKIN = Color(0xFFFFD9B8); private val SKIN_SH = Color(0xFFF0B48E)
private val STRAW = Color(0xFFF7D978); private val STRAW_LT = Color(0xFFFFEBA6); private val STRAW_SH = Color(0xFFDFAE4C)
private val BAND = Color(0xFFE4573D)
private val HAIR = Color(0xFF7A4A2B)
private val SHIRT = Color(0xFFFFF6E5); private val SHIRT_SH = Color(0xFFE6D8BE)
private val DENIM = Color(0xFF4E86C6); private val DENIM_SH = Color(0xFF3A6AA5); private val DENIM_LT = Color(0xFF78AEE4)
private val BOOT = Color(0xFF8A5A3A); private val SOLE = Color(0xFF54331F)
private val GLOVE = Color(0xFFF6BC45)
private val HANDLE = Color(0xFFE8452E); private val STEEL = Color(0xFFDCE6EE); private val STEEL_SH = Color(0xFF9FB0BF)
private val CHEEK = Color(0xFFFF8FA0)
private val MOUTH = Color(0xFF8E2633); private val TONGUE = Color(0xFFFF7D8A)
private val GOLD = Color(0xFFFFC94D)

/** Ressort amorti : [x] rejoint [t] avec un peu de rebond (raideur [k], frottement [d]). */
private class Sp(var x: Float, private val k: Float, private val d: Float) {
    var v = 0f; var t = x
    fun step(dt: Float) { v += (k * (t - x) - d * v) * dt; x += v * dt }
}

/**
 * Le jardinier : une vingtaine de paramètres de pose (corps, tête, visage, chapeau, mains, sécateur), chacun sur un
 * ressort. L'humeur fixe les CIBLES ; les ressorts font l'anticipation, le dépassement et le rebond.
 * Unités : la taille du personnage (pieds = 0, sommet du chapeau = 1), y vers le bas comme à l'écran.
 */
internal class GardenerAnim {
    private val bob = Sp(0f, 200f, 14f); private val squash = Sp(0f, 260f, 13f); private val lean = Sp(0f, 160f, 12f)
    private val headTilt = Sp(0f, 180f, 14f); private val headX = Sp(0f, 200f, 16f); private val headY = Sp(0f, 200f, 16f)
    private val lookX = Sp(0f, 170f, 20f); private val lookY = Sp(0f, 170f, 20f)
    private val eyeOpen = Sp(1f, 420f, 30f); private val eyeHappy = Sp(0f, 380f, 32f)
    private val browTilt = Sp(0.15f, 300f, 26f); private val browUp = Sp(0f, 300f, 24f)
    private val smile = Sp(0.45f, 260f, 24f); private val mouthOpen = Sp(0f, 340f, 24f); private val mouthO = Sp(0f, 300f, 28f)
    private val hatUp = Sp(0f, 170f, 9f); private val hatTilt = Sp(0f, 150f, 8f)
    private val rhx = Sp(0.30f, 240f, 17f); private val rhy = Sp(-0.33f, 240f, 17f)
    private val lhx = Sp(-0.27f, 240f, 17f); private val lhy = Sp(-0.30f, 240f, 17f)
    private val toolRot = Sp(58f, 220f, 15f); private val toolOpen = Sp(0.6f, 520f, 22f)
    private val tremble = Sp(0f, 200f, 22f); private val sweat = Sp(0f, 120f, 20f); private val gloom = Sp(0f, 120f, 20f)
    private val all = arrayOf(bob, squash, lean, headTilt, headX, headY, lookX, lookY, eyeOpen, eyeHappy, browTilt, browUp, smile, mouthOpen, mouthO,
        hatUp, hatTilt, rhx, rhy, lhx, lhy, toolRot, toolOpen, tremble, sweat, gloom)

    var time = 0f; private set
    private var jumpY = 0f; private var jumpV = 0f; private var antic = 0f
    private var tSnip = 0f; private var tJoy = 0f; private var tSad = 0f; private var tOuch = 0f; private var tIntro = 2.8f
    private var celebrate = false; private var celebCd = 0f; private var sulk = false
    private var snipX = 0f; private var snipY = 0f; private var snipFromX = 0f
    private var blinkT = 0f; private var nextBlink = 2f
    private var fidgetT = 0f; private var nextFidget = 5f

    // ---- déclencheurs
    /** Une coupe en (sx, sy) écran : le sécateur s'ouvre en grand, claque, rebondit ; le bras part vers la coupe. */
    fun snip(sx: Float, sy: Float) {
        if (celebrate || tOuch > 0.3f) return
        tSnip = 0.30f; snipX = sx; snipY = sy; tSad = min(tSad, 0.12f); tIntro = 0f; fidgetT = 0f
        toolOpen.x = 1.1f; toolOpen.v = -30f
        squash.v -= 1.3f; hatUp.v += 0.6f; headY.v += 0.25f
        // tout le corps part vers la coupe
        val dx = sx - snipFromX
        lean.v += (if (dx >= 0f) 1f else -1f) * 70f
    }
    /** Série de coupes (le multiplicateur monte) ou pousse dorée : petit accroupi d'élan puis saut de joie. */
    fun joy() { if (celebrate) return; tJoy = 0.95f; tSad = 0f; tOuch = 0f; if (antic <= 0f && jumpY <= 0f) antic = 0.09f }
    /** Une pousse est devenue trop longue : il s'affaisse, déçu. */
    fun sad() { if (celebrate) return; tSad = 1.35f; tJoy = 0f; squash.v += 1.2f; hatUp.v -= 0.4f }
    /** Nid d'abeilles coupé : il se protège la tête. */
    fun ouch() { if (celebrate) return; tOuch = 1.15f; tJoy = 0f; tSad = 0f; squash.v += 1.6f; hatUp.v += 0.9f }
    /** Fin de partie : [happy] = il saute de joie, sinon il boude (partie sans le moindre point). */
    fun finish(happy: Boolean) { celebrate = happy; sulk = !happy; tSad = 0f; tOuch = 0f; tSnip = 0f; tIntro = 0f }

    private fun to(s: Sp, v: Float, w: Float) { s.t += (v - s.t) * w }

    /**
     * [danger] 0..1 et sa position écran ; doigt du joueur ; [mult] multiplicateur courant ;
     * (headPxX, headPxY) position de la tête à l'écran et [unitPx] taille du personnage, pour orienter le regard.
     */
    fun step(dt0: Float, danger: Float, dangerSx: Float, dangerSy: Float, fingerDown: Boolean, fx: Float, fy: Float, mult: Int, headPxX: Float, headPxY: Float, unitPx: Float) {
        val dt = dt0.coerceIn(0f, 0.034f)
        time += dt
        snipFromX = headPxX
        tSnip = max(0f, tSnip - dt); tJoy = max(0f, tJoy - dt); tSad = max(0f, tSad - dt); tOuch = max(0f, tOuch - dt); tIntro = max(0f, tIntro - dt)
        val busy = celebrate || sulk || tSad > 0f || tOuch > 0f
        val panic = if (busy) 0f else ((danger - 0.28f) / 0.45f).coerceIn(0f, 1f)
        val groove = if (busy || mult < 2) 0f else (0.45f + (mult - 2) * 0.18f).coerceAtMost(1f)

        // ---- regard : la coupe qu'il vient de faire, sinon la pousse en danger, sinon le doigt, sinon il flâne
        var tx = 0f; var ty = 0f
        if (tSnip > 0f && snipX >= 0f) { tx = snipX - headPxX; ty = snipY - headPxY }
        else if (danger > 0.14f && !busy) { tx = dangerSx - headPxX; ty = dangerSy - headPxY }
        else if (fingerDown && fx >= 0f) { tx = fx - headPxX; ty = fy - headPxY }
        else { tx = (0.9f + sin(time * 0.53f) * 1.4f) * unitPx; ty = (-0.9f + sin(time * 0.37f + 1f) * 0.8f) * unitPx }
        val tl = sqrt(tx * tx + ty * ty) / max(1f, unitPx)
        val gz = if (tl > 0.001f) min(1f, tl / 0.8f) / (tl * max(1f, unitPx)) else 0f
        var gx = tx * gz; var gy = ty * gz

        // ---- pose de repos : il respire, se balance un peu, suit l'action des yeux
        val br = sin(time * 2.6f)
        bob.t = br * 0.006f; squash.t = br * 0.012f; headY.t = 0f
        eyeOpen.t = 1f; eyeHappy.t = 0f; browTilt.t = 0.15f; browUp.t = 0f; smile.t = 0.45f; mouthOpen.t = 0f; mouthO.t = 0f
        hatUp.t = 0f; tremble.t = 0f; sweat.t = 0f; gloom.t = 0f
        rhx.t = 0.30f + sin(time * 1.3f) * 0.006f; rhy.t = -0.33f + br * 0.006f
        lhx.t = -0.27f; lhy.t = -0.30f + br * 0.006f
        toolRot.t = 58f; toolOpen.t = 0.6f

        // petite manie quand tout est calme : deux « clic-clic » de sécateur en le regardant
        if (!busy && panic <= 0f && groove <= 0f && tSnip <= 0f && tIntro <= 0f) {
            nextFidget -= dt
            if (nextFidget <= 0f) { fidgetT = 0.9f; nextFidget = 4.5f + Random.nextFloat() * 4f }
        }
        if (fidgetT > 0f) {
            fidgetT -= dt
            val u = 0.9f - fidgetT
            rhx.t = 0.27f; rhy.t = -0.52f; toolRot.t = 82f
            toolOpen.t = if ((u > 0.2f && u < 0.33f) || (u > 0.5f && u < 0.63f)) 0f else 0.85f
            gx = 0.55f; gy = -0.1f
        }
        if (tIntro > 0f) {
            // bonjour : il salue le joueur de la main libre
            val w = (tIntro / 0.3f).coerceIn(0f, 1f)
            to(lhx, -0.34f + sin(time * 11f) * 0.05f, w); to(lhy, -0.84f, w); to(smile, 0.9f, w); to(mouthOpen, 0.45f, w); to(eyeHappy, 0.0f, w)
            gx *= 1f - w; gy = gy * (1f - w) + 0.1f * w
        }
        if (groove > 0f) {
            // série en cours : il danse sur place et fait claquer le sécateur en rythme
            val beat = abs(sin(time * 7f))
            to(bob, beat * 0.022f, groove); to(squash, sin(time * 14f) * 0.022f, groove); to(smile, 0.9f, groove); to(mouthOpen, 0.35f, groove * 0.8f)
            to(lhy, -0.38f - beat * 0.09f, groove); to(lhx, -0.29f, groove)
            if (tSnip <= 0f) to(toolOpen, 0.4f + 0.4f * sin(time * 14f), groove)
        }
        if (panic > 0f) {
            // panique : yeux écarquillés, bouche en O, gouttes de sueur, main sur la joue, sécateur agité, chapeau qui saute
            to(eyeOpen, 1.6f, panic); to(browUp, 1f, panic); to(browTilt, -1f, panic); to(mouthOpen, 0.8f, panic); to(mouthO, 1f, panic); to(smile, -0.3f, panic)
            tremble.t = 0.011f * panic; sweat.t = panic
            if (panic > 0.3f) { to(lhx, -0.20f, panic); to(lhy, -0.61f, panic) }
            if (tSnip <= 0f) { to(rhx, 0.33f, panic); to(rhy, -0.47f + sin(time * 22f) * 0.05f, panic); to(toolRot, 80f + sin(time * 22f) * 18f, panic) }
            to(hatUp, 0.035f + abs(sin(time * 11f)) * 0.025f, panic); to(squash, -0.035f, panic); to(headY, -0.012f, panic)
        }
        if (tSnip > 0f) {
            // coup de sécateur : le bras part vers la coupe, les lames claquent puis se rouvrent
            val u = 1f - tSnip / 0.30f
            val thrust = if (u < 0.3f) u / 0.3f else 1f - (u - 0.3f) / 0.7f
            rhx.t += gx * 0.24f * thrust; rhy.t += gy * 0.24f * thrust - 0.07f * thrust
            toolRot.t = Math.toDegrees(atan2(-gy.toDouble(), gx.toDouble())).toFloat().coerceIn(-20f, 150f)
            toolOpen.t = if (u < 0.38f) 0f else 0.75f
            if (panic <= 0f) { smile.t = max(smile.t, 0.7f); browTilt.t = 0.6f }
        }
        if (tJoy > 0f) {
            val w = (tJoy / 0.22f).coerceIn(0f, 1f)
            to(eyeHappy, 1f, w); to(smile, 1f, w); to(mouthOpen, 0.85f, w); to(mouthO, 0f, w); to(browUp, 0.6f, w); to(browTilt, 0f, w); to(eyeOpen, 1f, w)
            to(lhx, -0.30f, w); to(lhy, -0.90f, w); to(rhx, 0.31f, w); to(rhy, -0.92f, w); to(toolRot, 96f, w); to(toolOpen, 0.8f, w)
            to(tremble, 0f, w); to(sweat, 0f, w)
        }
        if (tSad > 0f || sulk) {
            val w = if (sulk) 1f else (tSad / 0.3f).coerceIn(0f, 1f)
            to(squash, 0.075f, w); to(headY, 0.035f, w); to(eyeOpen, 0.55f, w); to(browTilt, -1f, w); to(browUp, 0.25f, w); to(smile, -0.9f, w); to(mouthOpen, 0f, w)
            to(rhx, 0.25f, w); to(rhy, -0.20f, w); to(toolRot, -58f, w); to(toolOpen, 0.12f, w); to(lhx, -0.24f, w); to(lhy, -0.20f, w)
            to(hatUp, -0.012f, w); gloom.t = w
            gx = gx * (1f - w) - 0.25f * w; gy = gy * (1f - w) + 0.9f * w
        }
        if (tOuch > 0f) {
            val w = (tOuch / 0.25f).coerceIn(0f, 1f)
            to(eyeOpen, 0f, w); to(browTilt, -1f, w); to(mouthOpen, 0f, w); to(smile, -0.7f, w); to(squash, 0.09f, w); to(headY, 0.02f, w)
            to(lhx, -0.16f, w); to(lhy, -0.93f, w); to(rhx, 0.18f, w); to(rhy, -0.93f, w); to(toolRot, 118f, w); to(toolOpen, 0.2f, w)
            tremble.t = 0.012f * w
        }
        if (celebrate) {
            // victoire : il saute en boucle, bras levés, le sécateur fait clic-clic au-dessus de sa tête
            eyeHappy.t = 1f; smile.t = 1f; mouthOpen.t = 0.95f; mouthO.t = 0f; browUp.t = 0.7f; browTilt.t = 0f
            lhx.t = -0.31f; lhy.t = -0.90f + sin(time * 9f) * 0.06f; rhx.t = 0.31f; rhy.t = -0.92f - sin(time * 9f) * 0.06f
            toolRot.t = 96f + sin(time * 9f) * 10f; toolOpen.t = 0.45f + 0.45f * sin(time * 18f)
            celebCd -= dt
            if (celebCd <= 0f && jumpY <= 0f && antic <= 0f) { antic = 0.09f; celebCd = 0.66f }
        }
        // tête et corps accompagnent le regard
        lookX.t = gx; lookY.t = gy
        lean.t = gx * 1.6f + (if (panic > 0f) sin(time * 19f) * 2f * panic else 0f) + (if (tSad > 0f || sulk) -2f else 0f)
        headTilt.t = gx * 4.5f + sin(time * 0.8f) * 1.5f + (if (groove > 0f) sin(time * 7f) * 4f * groove else 0f) +
            (if (tJoy > 0f || celebrate) sin(time * 10f) * 6f else 0f) + (if (tSad > 0f || sulk) 9f else 0f) + (if (tIntro > 0f) -5f else 0f)
        headX.t = gx * 0.012f
        hatTilt.t = -gx * 2.5f + (if (tSad > 0f || sulk) 7f else 0f)

        // ---- saut : accroupi d'élan, détente, réception écrasée
        if (antic > 0f) {
            antic -= dt; squash.t = 0.11f
            if (antic <= 0f) { jumpV = 1.4f; squash.v = -2.2f; hatUp.v += 0.6f }
        }
        if (jumpY > 0f || jumpV > 0f) {
            jumpV -= 8.5f * dt; jumpY += jumpV * dt
            if (jumpY <= 0f) { jumpY = 0f; jumpV = 0f; squash.v += 1.9f; hatUp.v -= 0.7f; hatTilt.v += 30f }
        }
        // ---- clignement
        nextBlink -= dt
        if (nextBlink <= 0f) { blinkT = 0.13f; nextBlink = 1.8f + Random.nextFloat() * 3.2f }
        if (blinkT > 0f) blinkT -= dt
        // deux demi-pas : stable même si une image arrive en retard
        val h = dt / 2f
        for (i in all.indices) { all[i].step(h); all[i].step(h) }
    }

    // ---------------------------------------------------------------- dessin
    private val pth = Path()
    private val inkS = Stroke(width = 0.015f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val thinS = Stroke(width = 0.010f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val browS = Stroke(width = 0.017f, cap = StrokeCap.Round)
    private val mouthS = Stroke(width = 0.013f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val armOut = Stroke(width = 0.098f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val armIn = Stroke(width = 0.070f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val torso = Path().apply { moveTo(-0.175f, -0.23f); cubicTo(-0.215f, -0.36f, -0.185f, -0.50f, -0.105f, -0.535f); quadraticTo(0f, -0.56f, 0.105f, -0.535f)
        cubicTo(0.185f, -0.50f, 0.215f, -0.36f, 0.175f, -0.23f); close() }
    private val hips = Path().apply { moveTo(-0.186f, -0.215f); lineTo(-0.198f, -0.345f); quadraticTo(0f, -0.385f, 0.198f, -0.345f); lineTo(0.186f, -0.215f); quadraticTo(0f, -0.185f, -0.186f, -0.215f); close() }
    private val bib = Path().apply { addRoundRect(RoundRect(Rect(-0.108f, -0.478f, 0.108f, -0.33f), CornerRadius(0.03f, 0.03f))) }
    private val pocket = Path().apply { addRoundRect(RoundRect(Rect(-0.058f, -0.44f, 0.058f, -0.368f), CornerRadius(0.018f, 0.018f))) }
    private val legL = Path().apply { addRoundRect(RoundRect(Rect(-0.170f, -0.26f, -0.030f, -0.055f), CornerRadius(0.035f, 0.035f))) }
    private val legR = Path().apply { addRoundRect(RoundRect(Rect(0.030f, -0.26f, 0.170f, -0.055f), CornerRadius(0.035f, 0.035f))) }
    private val crown = Path().apply { moveTo(-0.2f, -0.83f); cubicTo(-0.2f, -0.965f, -0.11f, -1.0f, 0f, -1.0f); cubicTo(0.11f, -1.0f, 0.2f, -0.965f, 0.2f, -0.83f); quadraticTo(0f, -0.795f, -0.2f, -0.83f); close() }
    private val band = Path().apply { moveTo(-0.2f, -0.83f); quadraticTo(0f, -0.795f, 0.2f, -0.83f); lineTo(0.197f, -0.878f); quadraticTo(0f, -0.845f, -0.197f, -0.878f); close() }
    private val tuftL = Path().apply { moveTo(-0.212f, -0.75f); quadraticTo(-0.262f, -0.70f, -0.214f, -0.64f); quadraticTo(-0.196f, -0.70f, -0.186f, -0.76f); close() }
    private val tuftR = Path().apply { moveTo(0.212f, -0.75f); quadraticTo(0.262f, -0.70f, 0.214f, -0.64f); quadraticTo(0.196f, -0.70f, 0.186f, -0.76f); close() }
    private val blade = Path().apply { moveTo(0.03f, 0.010f); lineTo(0.315f, 0.002f); quadraticTo(0.20f, -0.040f, 0.03f, -0.030f); close() }
    private val star = Path().apply { for (i in 0 until 8) { val a = i * PI.toFloat() / 4f; val r = if (i % 2 == 0) 1f else 0.34f
        if (i == 0) moveTo(cos(a) * r, sin(a) * r) else lineTo(cos(a) * r, sin(a) * r) }; close() }
    private val drop = Path().apply { moveTo(0f, -1.5f); cubicTo(1.1f, -0.2f, 0.9f, 1f, 0f, 1f); cubicTo(-0.9f, 1f, -1.1f, -0.2f, 0f, -1.5f); close() }

    private fun DrawScope.oval(c: Color, cx: Float, cy: Float, rx: Float, ry: Float, outline: Boolean = true, alpha: Float = 1f) {
        drawOval(c, Offset(cx - rx, cy - ry), Size(rx * 2f, ry * 2f), alpha = alpha)
        if (outline) drawOval(INK, Offset(cx - rx, cy - ry), Size(rx * 2f, ry * 2f), style = inkS)
    }
    private fun DrawScope.shape(p: Path, c: Color) { drawPath(p, c); drawPath(p, INK, style = inkS) }

    /** Tête du personnage à l'écran (pour le regard) : décalage vertical en unités depuis les pieds. */
    val headHeight: Float get() = 0.68f

    /** Dessine le jardinier, pieds posés en ([cx], [groundY]) ; [s] = sa hauteur en pixels. */
    fun draw(scope: DrawScope, cx: Float, groundY: Float, s: Float) = with(scope) {
        val shx = sin(time * 61f) * tremble.x; val shy = cos(time * 53f) * tremble.x
        val sq = squash.x.coerceIn(-0.25f, 0.3f)
        // ombre au sol : elle rétrécit quand il saute
        val shk = 1f - (jumpY / 0.25f).coerceIn(0f, 0.5f)
        drawOval(Color(0x50101820), Offset(cx - 0.30f * s * shk, groundY - 0.032f * s), Size(0.60f * s * shk, 0.075f * s))
        withTransform({
            translate(cx + shx * s, groundY - jumpY * s + shy * s); scale(s, s, Offset.Zero); rotate(lean.x, Offset.Zero)
            scale(1f + sq * 0.55f, 1f - sq, Offset.Zero)
        }) {
            // ---- bottes et jambes
            for (k in 0..1) {
                val sx = if (k == 0) -1f else 1f
                oval(SOLE, sx * 0.118f, -0.036f, 0.106f, 0.050f, outline = false)
                oval(BOOT, sx * 0.118f, -0.050f, 0.100f, 0.050f)
                drawOval(Color(0x40FFFFFF), Offset(sx * 0.118f - 0.06f + sx * 0.02f, -0.088f), Size(0.07f, 0.022f))
            }
            shape(legL, DENIM); shape(legR, DENIM)
            drawLine(DENIM_LT, Offset(-0.162f, -0.085f), Offset(-0.038f, -0.085f), strokeWidth = 0.022f); drawLine(DENIM_LT, Offset(0.038f, -0.085f), Offset(0.162f, -0.085f), strokeWidth = 0.022f)
            drawLine(INK, Offset(-0.168f, -0.098f), Offset(-0.032f, -0.098f), strokeWidth = 0.008f); drawLine(INK, Offset(0.032f, -0.098f), Offset(0.168f, -0.098f), strokeWidth = 0.008f)
            withTransform({ translate(0f, -bob.x) }) {
                // ---- torse : chemise, salopette, bavette, poche, bretelles, boutons
                shape(torso, SHIRT)
                drawLine(SHIRT_SH, Offset(-0.165f, -0.42f), Offset(-0.172f, -0.30f), strokeWidth = 0.02f, cap = StrokeCap.Round)
                shape(hips, DENIM)
                drawLine(INK, Offset(-0.118f, -0.535f), Offset(-0.095f, -0.46f), strokeWidth = 0.062f, cap = StrokeCap.Round); drawLine(INK, Offset(0.118f, -0.535f), Offset(0.095f, -0.46f), strokeWidth = 0.062f, cap = StrokeCap.Round)
                drawLine(DENIM, Offset(-0.118f, -0.535f), Offset(-0.095f, -0.46f), strokeWidth = 0.036f, cap = StrokeCap.Round); drawLine(DENIM, Offset(0.118f, -0.535f), Offset(0.095f, -0.46f), strokeWidth = 0.036f, cap = StrokeCap.Round)
                shape(bib, DENIM)
                drawPath(pocket, DENIM_LT); drawPath(pocket, DENIM_SH, style = thinS)
                drawLine(DENIM_SH, Offset(-0.058f, -0.418f), Offset(0.058f, -0.418f), strokeWidth = 0.008f)
                drawLine(DENIM_SH, Offset(0f, -0.335f), Offset(0f, -0.225f), strokeWidth = 0.008f)
                oval(GOLD, -0.086f, -0.455f, 0.016f, 0.016f); oval(GOLD, 0.086f, -0.455f, 0.016f, 0.016f)

                // ---- tête
                withTransform({ translate(headX.x, headY.x); rotate(headTilt.x, Offset(0f, -0.52f)) }) {
                    val fx = lookX.x * 0.020f; val fy = lookY.x * 0.012f
                    oval(SKIN, -0.212f, -0.672f, 0.036f, 0.04f); oval(SKIN, 0.212f, -0.672f, 0.036f, 0.04f)
                    shape(tuftL, HAIR); shape(tuftR, HAIR)
                    oval(SKIN, 0f, -0.685f, 0.218f, 0.2f)
                    drawOval(SKIN_SH, Offset(-0.15f, -0.535f), Size(0.30f, 0.045f), alpha = 0.5f)
                    oval(CHEEK, -0.146f + fx, -0.605f + fy, 0.038f, 0.025f, outline = false, alpha = 0.55f)
                    oval(CHEEK, 0.146f + fx, -0.605f + fy, 0.038f, 0.025f, outline = false, alpha = 0.55f)
                    drawFace(this, fx, fy)
                    // ---- chapeau de paille : il a sa propre inertie (il décolle, retombe, penche)
                    withTransform({ translate(0f, -hatUp.x); rotate(hatTilt.x, Offset(0f, -0.82f)) }) {
                        oval(STRAW_SH, 0f, -0.812f, 0.338f, 0.080f)
                        oval(STRAW, 0f, -0.822f, 0.318f, 0.066f, outline = false)
                        drawOval(STRAW_SH, Offset(-0.26f, -0.868f), Size(0.52f, 0.09f), style = thinS, alpha = 0.6f)
                        shape(crown, STRAW)
                        drawOval(STRAW_LT, Offset(-0.13f, -0.975f), Size(0.15f, 0.06f), alpha = 0.8f)
                        shape(band, BAND)
                    }
                }
                // ---- bras : la main libre puis la main au sécateur
                drawArm(this, -0.158f, -0.49f, lhx.x, lhy.x, -1f)
                oval(GLOVE, lhx.x, lhy.x, 0.054f, 0.054f)
                drawArm(this, 0.158f, -0.49f, rhx.x, rhy.x, 1f)
                drawShears(this, rhx.x, rhy.x)
                oval(GLOVE, rhx.x, rhy.x, 0.054f, 0.054f)
            }
            // ---- petits signes au-dessus de la tête (dans le repère du corps, sans le dandinement)
            drawSigns(this)
        }
    }

    private fun drawArm(d: DrawScope, sx: Float, sy: Float, hx: Float, hy: Float, side: Float) = with(d) {
        // bras souple : une courbe de l'épaule à la main, le coude part vers l'extérieur
        val mx = (sx + hx) / 2f; val my = (sy + hy) / 2f
        val up = hy < sy - 0.1f
        pth.rewind(); pth.moveTo(sx, sy); pth.quadraticTo(mx + side * (if (up) 0.10f else 0.055f), my + (if (up) 0.02f else 0.05f), hx, hy)
        drawPath(pth, INK, style = armOut); drawPath(pth, SHIRT, style = armIn)
    }

    private fun drawShears(d: DrawScope, hx: Float, hy: Float) = with(d) {
        val open = toolOpen.x.coerceIn(-0.08f, 1.25f) * 19f
        withTransform({ translate(hx, hy); rotate(-toolRot.x, Offset.Zero) }) {
            for (k in 0..1) {
                val sg = if (k == 0) 1f else -1f
                withTransform({ rotate(-sg * open, Offset(0.045f, 0f)); scale(1f, sg, Offset.Zero) }) {
                    // poignée (derrière la main) avec son anneau, puis lame
                    drawLine(INK, Offset(0.03f, 0.012f), Offset(-0.125f, 0.05f), strokeWidth = 0.050f, cap = StrokeCap.Round)
                    drawLine(HANDLE, Offset(0.03f, 0.012f), Offset(-0.125f, 0.05f), strokeWidth = 0.028f, cap = StrokeCap.Round)
                    drawCircle(INK, 0.036f, Offset(-0.15f, 0.056f), style = inkRing)
                    drawCircle(HANDLE, 0.036f, Offset(-0.15f, 0.056f), style = handleRing)
                    drawPath(blade, STEEL); drawPath(blade, INK, style = thinS)
                    drawLine(Color.White, Offset(0.07f, -0.016f), Offset(0.24f, -0.008f), strokeWidth = 0.008f, cap = StrokeCap.Round, alpha = 0.9f)
                }
            }
            drawCircle(STEEL_SH, 0.016f, Offset(0.045f, 0f)); drawCircle(INK, 0.016f, Offset(0.045f, 0f), style = thinS)
            // « clac » : étincelle au bout des lames à l'instant où elles se ferment
            val clack = if (tSnip > 0.12f) ((tSnip - 0.12f) / 0.18f).coerceIn(0f, 1f) else 0f
            if (clack > 0f) withTransform({ translate(0.33f, 0f); rotate(time * 200f, Offset.Zero); scale(0.085f * (1.3f - clack * 0.5f), 0.085f * (1.3f - clack * 0.5f), Offset.Zero) }) {
                drawPath(star, Color.White, alpha = clack); drawPath(star, GOLD, alpha = clack * 0.9f, style = starS)
            }
        }
    }
    private val inkRing = Stroke(width = 0.040f); private val handleRing = Stroke(width = 0.020f)

    private fun drawFace(d: DrawScope, fx: Float, fy: Float) = with(d) {
        val blink = if (blinkT > 0f) 0.12f else 1f
        val open = (eyeOpen.x * blink).coerceIn(0f, 1.8f)
        val happy = eyeHappy.x
        val wide = ((eyeOpen.x - 1.12f) / 0.3f).coerceIn(0f, 1f)
        val px = lookX.x * 0.013f; val py = lookY.x * 0.011f
        for (k in 0..1) {
            val sg = if (k == 0) -1f else 1f
            val ex = sg * 0.088f + fx; val ey = -0.665f + fy
            if (happy > 0.5f) {
                // yeux rieurs : deux arcs
                pth.rewind(); pth.moveTo(ex - 0.032f, ey + 0.010f); pth.quadraticTo(ex, ey - 0.040f, ex + 0.032f, ey + 0.010f)
                drawPath(pth, INK, style = browS)
            } else if (open < 0.2f && tOuch > 0f) {
                // yeux serrés très fort : > <
                pth.rewind(); pth.moveTo(ex - sg * 0.028f, ey - 0.022f); pth.lineTo(ex + sg * 0.018f, ey); pth.lineTo(ex - sg * 0.028f, ey + 0.022f)
                drawPath(pth, INK, style = browS)
            } else if (open < 0.2f) {
                drawLine(INK, Offset(ex - 0.028f, ey + 0.004f), Offset(ex + 0.028f, ey + 0.004f), strokeWidth = 0.014f, cap = StrokeCap.Round)
            } else {
                if (wide > 0f) {
                    drawOval(Color.White, Offset(ex - 0.044f, ey - 0.052f), Size(0.088f, 0.104f), alpha = wide)
                    drawOval(INK, Offset(ex - 0.044f, ey - 0.052f), Size(0.088f, 0.104f), alpha = wide, style = thinS)
                }
                val rx = 0.031f - 0.009f * wide; val ry = (0.042f - 0.016f * wide) * min(open, 1.15f)
                drawOval(INK, Offset(ex + px - rx, ey + py - ry), Size(rx * 2f, ry * 2f))
                if (open > 0.6f) { drawCircle(Color.White, 0.011f, Offset(ex + px - 0.009f, ey + py - 0.015f)); drawCircle(Color.White, 0.005f, Offset(ex + px + 0.011f, ey + py + 0.014f), alpha = 0.8f) }
            }
            // sourcils : inquiets (intérieur relevé), décidés (intérieur baissé), haussés
            val yb = -0.724f + fy - browUp.x * 0.024f; val tl = browTilt.x
            drawLine(HAIR, Offset(sg * 0.046f + fx, yb + tl * 0.015f), Offset(sg * 0.130f + fx, yb - tl * 0.011f), strokeWidth = 0.017f, cap = StrokeCap.Round)
        }
        drawCircle(SKIN_SH, 0.012f, Offset(fx * 1.4f, -0.622f + fy))
        // bouche
        val mx = fx * 1.25f; val my = -0.572f + fy
        val mo = mouthOpen.x.coerceIn(0f, 1.2f); val sm = smile.x.coerceIn(-1f, 1f)
        if (mo < 0.14f) {
            if (sm < -0.45f && tOuch > 0f) {
                pth.rewind(); pth.moveTo(mx - 0.05f, my); pth.quadraticTo(mx - 0.025f, my - 0.022f, mx, my); pth.quadraticTo(mx + 0.025f, my + 0.022f, mx + 0.05f, my)
                drawPath(pth, INK, style = mouthS)
            } else {
                val w = 0.048f + 0.022f * abs(sm)
                pth.rewind(); pth.moveTo(mx - w, my - sm * 0.010f); pth.quadraticTo(mx, my + sm * 0.050f, mx + w, my - sm * 0.010f)
                drawPath(pth, INK, style = mouthS)
            }
        } else if (mouthO.x > 0.5f) {
            val rx = 0.028f + 0.012f * mo; val ry = 0.052f * mo
            drawOval(MOUTH, Offset(mx - rx, my - ry * 0.6f), Size(rx * 2f, ry * 2f)); drawOval(INK, Offset(mx - rx, my - ry * 0.6f), Size(rx * 2f, ry * 2f), style = mouthS)
        } else {
            val w = 0.062f; val dp = 0.095f * mo
            pth.rewind(); pth.moveTo(mx - w, my - 0.016f); pth.quadraticTo(mx, my + 0.004f, mx + w, my - 0.016f)
            pth.cubicTo(mx + w * 0.95f, my + dp * 0.85f, mx + w * 0.4f, my + dp, mx, my + dp); pth.cubicTo(mx - w * 0.4f, my + dp, mx - w * 0.95f, my + dp * 0.85f, mx - w, my - 0.016f); pth.close()
            drawPath(pth, MOUTH)
            if (mo > 0.5f) drawOval(TONGUE, Offset(mx - 0.030f, my + dp - 0.034f), Size(0.060f, 0.030f))
            drawPath(pth, INK, style = mouthS)
        }
    }

    private fun drawSigns(d: DrawScope) = with(d) {
        // gouttes de sueur (panique) qui giclent de chaque côté du chapeau
        val sw = sweat.x
        if (sw > 0.05f) for (i in 0 until 4) {
            val ph = (time * 1.7f + i * 0.27f) % 1f
            val sg = if (i % 2 == 0) -1f else 1f
            val x = sg * (0.26f + ph * 0.14f); val y = -0.86f + ph * 0.14f - sin(ph * PI.toFloat()) * 0.07f
            withTransform({ translate(x, y); rotate(sg * 35f, Offset.Zero); scale(0.016f, 0.016f, Offset.Zero) }) {
                drawPath(drop, Color(0xFF8FD8FF), alpha = sw * (1f - ph)); drawPath(drop, INK, alpha = sw * (1f - ph) * 0.8f, style = dropS)
            }
        }
        // étincelles de joie autour de lui
        val jy = if (celebrate) 1f else (tJoy / 0.3f).coerceIn(0f, 1f)
        if (jy > 0.02f) for (i in 0 until 4) {
            val a = time * 2.2f + i * 1.571f
            val r = 0.40f + 0.05f * sin(time * 5f + i)
            val tw = 0.6f + 0.4f * sin(time * 9f + i * 2f)
            withTransform({ translate(cos(a) * r, -0.66f + sin(a) * r * 0.75f); rotate(time * 80f, Offset.Zero); scale(0.045f * tw * jy, 0.045f * tw * jy, Offset.Zero) }) {
                drawPath(star, GOLD); drawPath(star, INK, style = starS)
            }
        }
        // déception : traits de cafard au-dessus du chapeau
        val gl = gloom.x
        if (gl > 0.05f) for (i in 0 until 3) {
            val x = 0.10f + i * 0.07f; val y0 = -1.10f + i * 0.02f + ((time * 0.25f + i * 0.2f) % 0.08f)
            drawLine(Color(0xFF5566A0), Offset(x, y0), Offset(x - 0.006f, y0 + 0.07f + i * 0.012f), strokeWidth = 0.014f, cap = StrokeCap.Round, alpha = gl * 0.85f)
        }
        // abeilles qui lui tournent autour après un nid coupé
        val ou = (tOuch / 0.3f).coerceIn(0f, 1f)
        if (ou > 0.02f) for (i in 0 until 3) {
            val a = time * (7f + i) + i * 2.1f
            val x = cos(a) * (0.33f + 0.04f * i); val y = -0.86f + sin(a * 1.3f) * 0.12f
            oval(Color.White, x - 0.008f, y - 0.022f, 0.016f, 0.014f, outline = false, alpha = ou * 0.9f)
            oval(Color(0xFFFFCF33), x, y, 0.024f, 0.017f, outline = false, alpha = ou)
            drawLine(INK, Offset(x - 0.004f, y - 0.015f), Offset(x - 0.004f, y + 0.015f), strokeWidth = 0.007f, alpha = ou); drawLine(INK, Offset(x + 0.008f, y - 0.013f), Offset(x + 0.008f, y + 0.013f), strokeWidth = 0.007f, alpha = ou)
        }
    }
    private val dropS = Stroke(width = 0.18f); private val starS = Stroke(width = 0.16f, join = StrokeJoin.Round)
}

// ===========================================================================
// État de l'interface du Rush : comètes de points, mots qui surgissent, compteur qui roule
// (le jardinier vit maintenant dans la scène 3D : RushScene / RushGardener).
// ===========================================================================
private class RushUi(typeface: Typeface) {
    val frame = mutableIntStateOf(0)
    /** Voile de chargement : 1 tant que le jardin 3D se calcule, puis il s'efface. */
    var veil = 1f; var veilBrush: Brush? = null; var veilH = 0f
    // comètes : chaque coupe envoie ses points vers la carte de score
    val cN = 28
    val cT = FloatArray(cN) { -1f }; val cDur = FloatArray(cN); val cx0 = FloatArray(cN); val cy0 = FloatArray(cN); val cx1 = FloatArray(cN); val cy1 = FloatArray(cN)
    val cPts = IntArray(cN); val cGold = BooleanArray(cN)
    var inFlight = 0
    // mots : « Rapide ! », « Doré ! », « Raté ! », « Encore ! », « -25 »
    val wN = 6
    val wAge = FloatArray(wN) { -1f }; val wType = IntArray(wN); val wX = FloatArray(wN); val wY = FloatArray(wN)
    var shown = 0f; var lastScore = 0; var shownInt = 0; var scoreText = "0"
    val scoreBump = Sp(0f, 300f, 14f); val comboPop = Sp(0f, 320f, 13f); val hurt = Sp(0f, 260f, 18f)
    var lastMult = 1; var multText = "x1"
    var timeText = "3:00"; var lastSecs = -1
    var endT = -1f
    var vignette: Brush? = null; var vigW = 0f; var vigH = 0f
    var multUp = false
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textAlign = Paint.Align.CENTER }
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.typeface = typeface; textAlign = Paint.Align.CENTER; style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; color = 0xFF2B2440.toInt() }
    val pth = Path()
    // géométrie relevée au dessin (taille de l'écran) et relue par la boucle d'animation
    var unit = 1f; var scoreCx = 0f; var scoreCy = 0f
    private var strokeDp = 0f
    var edgeS = Stroke(width = 1f); var glowS = Stroke(width = 1f); var chevS = Stroke(width = 1f); var spinS = Stroke(width = 1f)
    /** Traits du HUD à la bonne épaisseur pour la densité de l'écran (créés une fois). */
    fun strokes(dp: Float) {
        if (strokeDp == dp) return
        strokeDp = dp; edgeS = Stroke(width = 1.2f * dp); glowS = Stroke(width = 3f * dp); chevS = Stroke(width = 2.4f * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
        spinS = Stroke(width = 4.5f * dp, cap = StrokeCap.Round)
    }

    fun word(type: Int, x: Float, y: Float) {
        var k = 0; var oldest = -1f
        for (i in 0 until wN) { if (wAge[i] < 0f) { k = i; oldest = 99f; break }; if (wAge[i] > oldest) { oldest = wAge[i]; k = i } }
        // deux mots au même endroit (« Encore ! » puis « Rapide ! ») : le nouveau se pose au-dessus
        var yy = y
        for (i in 0 until wN) if (i != k && wAge[i] in 0f..0.7f && abs(wX[i] - x) < 1.2f * unit && abs(wY[i] - yy) < 0.12f * unit) yy -= 0.16f * unit
        wAge[k] = 0f; wType[k] = type; wX[k] = x; wY[k] = yy
    }
    fun comets(x: Float, y: Float, pts: Int, gold: Boolean) {
        val n = (2 + pts / 25).coerceIn(2, 6)
        var left = pts
        for (j in 0 until n) {
            var k = -1
            for (i in 0 until cN) if (cT[i] <= -1f) { k = i; break }   // (-1 = libre ; entre -1 et 0 = départ différé)
            if (k < 0) break
            val share = if (j == n - 1) left else pts / n
            left -= share
            cT[k] = -0.001f - j * 0.045f          // départs échelonnés (temps négatif = en attente)
            cDur[k] = 0.42f + Random.nextFloat() * 0.16f
            cx0[k] = x; cy0[k] = y
            // point de contrôle : la comète part d'abord sur le côté puis file vers le score
            cx1[k] = x + (Random.nextFloat() - 0.5f) * 0.9f * unit; cy1[k] = min(y, scoreCy) + (Random.nextFloat() * 0.5f + 0.1f) * abs(y - scoreCy)
            cPts[k] = share; cGold[k] = gold; inFlight += share
        }
    }
}

private fun elasticOut(t: Float): Float = if (t <= 0f) 0f else if (t >= 1f) 1f else 1f - exp(-6f * t) * cos(t * 11f)

/** Couche du Rush posée sur la vue 3D : HUD, effets d'interface, voile de chargement. Ne capte aucun toucher. */
@Composable
internal fun RushOverlay(g: GardenGame, onMultUp: (Int) -> Unit) {
    val ctx = LocalContext.current
    val ui = remember(g) { RushUi(ResourcesCompat.getFont(ctx, R.font.rubik_black) ?: Typeface.DEFAULT_BOLD) }
    val words = arrayOf("", stringResource(R.string.gz_fast), stringResource(R.string.gz_gold), "-25", stringResource(R.string.gz_missed), stringResource(R.string.gz_again), stringResource(R.string.gz_time_up), "TCHAK !", stringResource(R.string.gz_nuke))
    LaunchedEffect(ui) {
        var last = 0L
        while (true) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
            last = now
            // évènements du jeu
            while (true) {
                val e = g.rushUi.poll() ?: break
                val type = e[0]; val x = e[1]; val y = e[2]; val pts = e[3].toInt()
                when (type) {
                    RushScene.UI_CUT, RushScene.UI_FAST, RushScene.UI_GOLD -> {
                        if (x >= 0f) ui.comets(x, y, pts, type == RushScene.UI_GOLD)
                        if (type == RushScene.UI_FAST) ui.word(1, x, y)
                        if (type == RushScene.UI_GOLD) ui.word(2, x, y)
                    }
                    RushScene.UI_NEST -> { ui.word(3, x, y); ui.hurt.v += 9f }
                    RushScene.UI_MISS -> ui.word(4, x, y)
                    RushScene.UI_AGAIN -> ui.word(5, x, y)
                    RushScene.UI_TCHAK -> ui.word(7, x, y)
                    RushScene.UI_NUKE -> ui.word(8, x, y)
                    // fin : les mots encore affichés s'effacent pour laisser le bandeau seul
                    RushScene.UI_END -> { ui.endT = 0f; for (i in 0 until ui.wN) if (ui.wAge[i] >= 0f) ui.wAge[i] = max(ui.wAge[i], 0.92f) }
                }
            }
            val m = g.mult
            if (m != ui.lastMult) {
                if (m > ui.lastMult) { ui.comboPop.v += 7f; ui.multUp = true } else ui.comboPop.v -= 4f
                ui.lastMult = m; ui.multText = "x$m"
            }
            if (ui.multUp) { ui.multUp = false; onMultUp(m) }
            if (ui.endT >= 0f) ui.endT += dt
            // voile de chargement : le temps que le jardin 3D soit calculé (~1-2 s), puis il s'efface
            if (g.rush?.ready == true) ui.veil = max(0f, ui.veil - dt / 0.45f)
            for (i in 0 until ui.wN) if (ui.wAge[i] >= 0f) { ui.wAge[i] += dt; if (ui.wAge[i] > 1.15f) ui.wAge[i] = -1f }
            // comètes
            for (i in 0 until ui.cN) {
                if (ui.cT[i] <= -1f) continue                                                  // case libre
                if (ui.cT[i] < 0f) { ui.cT[i] = min(0f, ui.cT[i] + dt); continue }             // départ différé
                ui.cT[i] += dt / ui.cDur[i]
                if (ui.cT[i] >= 1f) { ui.cT[i] = -1f; ui.inFlight -= ui.cPts[i]; ui.scoreBump.v += 5.5f }
            }
            // compteur : il ne monte que quand les comètes arrivent, et roule jusqu'à la valeur
            if (g.score < ui.lastScore) ui.shown = min(ui.shown, g.score.toFloat())
            ui.lastScore = g.score
            val target = if (ui.endT >= 0f) g.score.toFloat() else (g.score - ui.inFlight).coerceAtLeast(0).toFloat()
            ui.shown += (target - ui.shown) * min(1f, dt * 16f)
            if (abs(target - ui.shown) < 0.6f) ui.shown = target
            val si = ui.shown.roundToInt()
            if (si != ui.shownInt) { ui.shownInt = si; ui.scoreText = si.toString() }
            val secs = g.timeLeft.toInt().coerceAtLeast(0)
            if (secs != ui.lastSecs) { ui.lastSecs = secs; ui.timeText = "%d:%02d".format(secs / 60, secs % 60) }
            ui.scoreBump.step(dt); ui.comboPop.step(dt); ui.hurt.step(dt)
            ui.frame.intValue++
        }
    }
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE") val f = ui.frame.intValue      // lu ici : seul le dessin est refait à chaque image
            val w = size.width; val h = size.height
            val dp = density
            // (unité des effets d'interface : écart entre deux mots, détour des comètes)
            val s = if (w < h) min(0.262f * h, 0.50f * w) else min(0.50f * h, 0.26f * w)
            val scoreCx = w - 70f * dp; val scoreCy = 31f * dp
            ui.unit = s; ui.scoreCx = scoreCx; ui.scoreCy = scoreCy
            ui.strokes(dp)

            // ---- voile de chargement : ciel d'été, haie et pelouse, petit anneau qui tourne
            if (ui.veil > 0f) {
                if (ui.veilBrush == null || ui.veilH != h) {
                    ui.veilBrush = Brush.verticalGradient(0f to Color(0xFF4F8FE0), 0.13f to Color(0xFFBFE0F6), 0.135f to Color(0xFF4E9A3E), 0.76f to Color(0xFF2F7A34),
                        0.765f to Color(0xFF8A6A4A), 0.80f to Color(0xFF7FB64A), 1f to Color(0xFF5E9A3A))
                    ui.veilH = h
                }
                drawRect(ui.veilBrush!!, alpha = ui.veil)
                val a0 = (System.nanoTime() % 1_500_000_000L) / 1_500_000_000f * 360f
                drawArc(Color.White, a0, 250f, false, Offset(w / 2f - 22f * dp, h * 0.45f - 22f * dp), Size(44f * dp, 44f * dp), alpha = ui.veil * 0.9f, style = ui.spinS)
            }

            // ---- voile rouge sur les bords après une erreur
            val fl = g.rush?.flash ?: 0f
            if (fl > 0.01f) {
                if (ui.vignette == null || ui.vigW != w || ui.vigH != h) {
                    ui.vignette = Brush.radialGradient(0f to Color.Transparent, 0.72f to Color.Transparent, 1f to Color(0xFFFF3B30), center = Offset(w / 2f, h / 2f), radius = sqrt(w * w + h * h) / 2f)
                    ui.vigW = w; ui.vigH = h
                }
                drawRect(ui.vignette!!, alpha = (fl * 0.6f).coerceIn(0f, 1f))
            }

            drawRushHud(ui, g, w, h, dp, scoreCx, scoreCy)

            // ---- comètes vers le score
            for (i in 0 until ui.cN) {
                val t = ui.cT[i]
                if (t < 0f) continue
                val gold = ui.cGold[i]
                for (k in 3 downTo 0) {
                    val tt = (t - k * 0.06f).coerceIn(0f, 1f)
                    val e = tt * tt * (3f - 2f * tt); val u = 1f - e
                    val x = u * u * ui.cx0[i] + 2f * u * e * ui.cx1[i] + e * e * scoreCx
                    val y = u * u * ui.cy0[i] + 2f * u * e * ui.cy1[i] + e * e * scoreCy
                    val r = (7.5f - k * 1.5f) * dp
                    if (k == 0) { drawCircle(Color.White, r * 1.9f, Offset(x, y), alpha = 0.28f); drawCircle(if (gold) GOLD else Color(0xFFC7F06A), r, Offset(x, y)); drawCircle(Color.White, r * 0.45f, Offset(x - r * 0.2f, y - r * 0.25f)) }
                    else drawCircle(if (gold) GOLD else Color(0xFFA6E04A), r, Offset(x, y), alpha = 0.55f - k * 0.13f)
                }
            }

            // ---- mots qui surgissent
            drawIntoCanvas { c ->
                val nc = c.nativeCanvas
                for (i in 0 until ui.wN) {
                    val age = ui.wAge[i]
                    if (age < 0f) continue
                    val type = ui.wType[i]
                    val label = words[type]
                    var ts = (when (type) { 2 -> 30f; 7 -> 36f; 8 -> 44f; else -> 25f }) * dp
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(label)
                    if (tw > w - 24f * dp) { ts *= (w - 24f * dp) / tw; ui.fill.textSize = ts }
                    val half = ui.fill.measureText(label) / 2f + 8f * dp
                    val x = ui.wX[i].coerceIn(half, w - half)
                    val y = (ui.wY[i] - 34f * dp - age * 46f * dp).coerceIn(70f * dp, h - 20f * dp)
                    val pop = elasticOut(age / 0.28f)
                    val a = ((1.15f - age) / 0.25f).coerceIn(0f, 1f)
                    val color = when (type) { 1 -> 0xFFB8F04A.toInt(); 2 -> 0xFFFFD23F.toInt(); 3, 4 -> 0xFFFF6B5E.toInt(); 7 -> 0xFFFFB347.toInt(); 8 -> 0xFF9CFF6B.toInt(); else -> 0xFFFFFFFF.toInt() }
                    nc.save(); nc.translate(x, y); nc.scale(pop, pop); nc.rotate(if (type == 4 || type == 3) -5f else -3f + sin(age * 9f) * 2f)
                    ui.stroke.textSize = ts; ui.stroke.strokeWidth = ts * 0.24f; ui.stroke.alpha = (a * 255).toInt()
                    ui.fill.color = color; ui.fill.alpha = (a * 255).toInt()
                    nc.drawText(label, 0f, ts * 0.07f, ui.stroke); nc.drawText(label, 0f, 0f, ui.stroke); nc.drawText(label, 0f, 0f, ui.fill)
                    nc.restore()
                }
                // ---- fin de partie : bandeau « Temps écoulé ! »
                if (ui.endT >= 0f) {
                    val label = words[6]
                    var ts = 38f * dp
                    ui.fill.textSize = ts
                    val tw = ui.fill.measureText(label)
                    if (tw > w - 40f * dp) ts *= (w - 40f * dp) / tw
                    val pop = elasticOut(ui.endT / 0.45f)
                    nc.save(); nc.translate(w / 2f, h * 0.40f); nc.scale(pop, pop); nc.rotate(-3f)
                    ui.stroke.textSize = ts; ui.stroke.strokeWidth = ts * 0.26f; ui.stroke.alpha = 255
                    ui.fill.textSize = ts; ui.fill.color = 0xFFFFD23F.toInt(); ui.fill.alpha = 255
                    nc.drawText(label, 0f, ts * 0.08f, ui.stroke); nc.drawText(label, 0f, 0f, ui.stroke); nc.drawText(label, 0f, 0f, ui.fill)
                    nc.restore()
                }
            }
        }
        // ---- consignes du début (texte long : il passe à la ligne tout seul)
        val hintStyle = TextStyle(fontFamily = RUSH_FONT, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 21.sp, textAlign = TextAlign.Center, color = Color.White,
            shadow = Shadow(Color(0xD0201A30), Offset(0f, 2f), 8f))
        Text(stringResource(R.string.gz_rush_hint), style = hintStyle, modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 74.dp, start = 28.dp, end = 28.dp)
            .graphicsLayer { @Suppress("UNUSED_VARIABLE") val f = ui.frame.intValue; val e = g.elapsed; alpha = if (g.over) 0f else min((e / 0.4f).coerceIn(0f, 1f), ((4.6f - e) / 0.5f).coerceIn(0f, 1f)) })
        Text(stringResource(R.string.gz_bees_hint), style = hintStyle.copy(color = Color(0xFFFFE28A)), modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 74.dp, start = 28.dp, end = 28.dp)
            .graphicsLayer { @Suppress("UNUSED_VARIABLE") val f = ui.frame.intValue; val e = g.elapsed; alpha = if (g.over) 0f else min(((e - 5.2f) / 0.4f).coerceIn(0f, 1f), ((8.6f - e) / 0.5f).coerceIn(0f, 1f)) })
    }
}

private val PILL = Color(0xB3261F3A); private val PILL_EDGE = Color(0x66FFFFFF)

private fun DrawScope.pill(ui: RushUi, x: Float, y: Float, w: Float, h: Float, dp: Float, glow: Color = Color.Transparent, glowA: Float = 0f) {
    val r = CornerRadius(h / 2f, h / 2f)
    drawRoundRect(Color(0x33000000), Offset(x, y + 2.5f * dp), Size(w, h), r)
    drawRoundRect(PILL, Offset(x, y), Size(w, h), r)
    drawRoundRect(Color(0x1FFFFFFF), Offset(x + 3f * dp, y + 2f * dp), Size(w - 6f * dp, h * 0.42f), CornerRadius(h * 0.3f, h * 0.3f))
    drawRoundRect(PILL_EDGE, Offset(x, y), Size(w, h), r, style = ui.edgeS)
    if (glowA > 0.01f) drawRoundRect(glow, Offset(x, y), Size(w, h), r, style = ui.glowS, alpha = glowA.coerceIn(0f, 1f))
}

private fun DrawScope.drawRushHud(ui: RushUi, g: GardenGame, w: Float, h: Float, dp: Float, scoreCx: Float, scoreCy: Float) {
    // ================= chrono (à droite du bouton retour) : cadran dessiné, aiguille qui tourne
    val secs = g.timeLeft.toInt().coerceAtLeast(0)
    val hurry = secs <= 10 && !g.over
    val beat = if (hurry) 0.5f + 0.5f * sin(g.elapsed * 12f) else 0f
    val tx = 62f * dp; val ty = 12f * dp; val th = 38f * dp; val tw = 104f * dp
    pill(ui, tx, ty, tw, th, dp, Color(0xFFFF5A4D), beat * 0.9f)
    val ccx = tx + 21f * dp; val ccy = ty + th / 2f + 1.5f * dp; val cr = 10.5f * dp
    drawRoundRect(Color.White, Offset(ccx - 2.6f * dp, ccy - cr - 5f * dp), Size(5.2f * dp, 5f * dp), CornerRadius(1.5f * dp, 1.5f * dp))
    drawCircle(Color.White, cr, Offset(ccx, ccy))
    drawCircle(if (hurry) Color(0xFFFF5A4D) else Color(0xFF3FA45B), cr - 2.4f * dp, Offset(ccx, ccy))
    // part de temps restante, en clair
    drawArc(Color(0x66FFFFFF), -90f, 360f * (g.timeLeft / g.DURATION).coerceIn(0f, 1f), true, Offset(ccx - cr + 2.4f * dp, ccy - cr + 2.4f * dp), Size((cr - 2.4f * dp) * 2f, (cr - 2.4f * dp) * 2f))
    val ha = (g.timeLeft % 60f) / 60f * 2f * PI.toFloat()
    drawLine(Color.White, Offset(ccx, ccy), Offset(ccx + sin(ha) * (cr - 4.2f * dp), ccy - cos(ha) * (cr - 4.2f * dp)), strokeWidth = 2.2f * dp, cap = StrokeCap.Round)
    drawCircle(Color.White, 1.6f * dp, Offset(ccx, ccy))
    drawIntoCanvas { c ->
        val nc = c.nativeCanvas
        ui.fill.textSize = 20f * dp; ui.fill.alpha = 255; ui.fill.color = if (hurry) 0xFFFF8A80.toInt() else 0xFFFFFFFF.toInt()
        nc.drawText(ui.timeText, tx + 66f * dp, ty + th / 2f + 7f * dp, ui.fill)

        // ================= score (en haut à droite) : gonfle à chaque comète, rougit sur une pénalité
        ui.fill.textSize = 25f * dp
        val sw = max(ui.fill.measureText(ui.scoreText), 22f * dp)
        val cw = sw + 58f * dp; val ch = 44f * dp
        val bump = 1f + ui.scoreBump.x.coerceIn(-0.4f, 1.5f) * 0.10f
        val hx = sin(g.elapsed * 60f) * ui.hurt.x.coerceIn(-1f, 1f) * 5f * dp
        nc.save(); nc.translate(w - 12f * dp - cw / 2f + hx, 11f * dp + ch / 2f); nc.scale(bump, bump)
        pill(ui, -cw / 2f, -ch / 2f, cw, ch, dp, if (ui.hurt.x > 0.05f) Color(0xFFFF5A4D) else GOLD, max(abs(ui.hurt.x), ui.scoreBump.x * 0.5f))
        // icône : feuille dans une pièce dorée
        val ix = -cw / 2f + 23f * dp
        drawCircle(Color(0xFFB87A14), 13f * dp, Offset(ix, 1f * dp)); drawCircle(GOLD, 13f * dp, Offset(ix, -0.5f * dp)); drawCircle(Color(0xFFFFE08A), 10f * dp, Offset(ix, -0.5f * dp))
        ui.pth.rewind(); ui.pth.moveTo(ix - 5.5f * dp, 5f * dp); ui.pth.cubicTo(ix - 7f * dp, -4f * dp, ix + 1f * dp, -8f * dp, ix + 6.5f * dp, -6.5f * dp)
        ui.pth.cubicTo(ix + 7f * dp, 1f * dp, ix + 1f * dp, 6f * dp, ix - 5.5f * dp, 5f * dp); ui.pth.close()
        drawPath(ui.pth, Color(0xFF3FA45B))
        drawLine(Color(0xFFD8F5A8), Offset(ix - 4.5f * dp, 4f * dp), Offset(ix + 4.5f * dp, -4.5f * dp), strokeWidth = 1.4f * dp, cap = StrokeCap.Round)
        ui.stroke.textSize = 25f * dp; ui.stroke.strokeWidth = 4.5f * dp; ui.stroke.alpha = 255
        ui.fill.color = if (ui.hurt.x > 0.15f) 0xFFFF8A80.toInt() else 0xFFFFD23F.toInt()
        val tcx = -cw / 2f + 42f * dp + sw / 2f
        nc.drawText(ui.scoreText, tcx, 9f * dp, ui.stroke); nc.drawText(ui.scoreText, tcx, 9f * dp, ui.fill)
        nc.restore()

        // ================= série (en bas à droite) : multiplicateur, 5 feuilles jusqu'au suivant, mèche de temps, tempo
        val pw = 166f * dp; val ph = 46f * dp
        val px = w - 12f * dp - pw; val py = h - 20f * dp - ph
        val pop = 1f + ui.comboPop.x.coerceIn(-0.5f, 1.5f) * 0.14f
        val active = g.combo > 0
        nc.save(); nc.translate(px + pw / 2f, py + ph / 2f); nc.scale(pop, pop); nc.translate(-pw / 2f, -ph / 2f)
        pill(ui, 0f, 0f, pw, ph, dp, GOLD, if (g.mult > 1) 0.35f + 0.25f * sin(g.elapsed * 6f) else 0f)
        ui.fill.textSize = 24f * dp; ui.stroke.textSize = 24f * dp; ui.stroke.strokeWidth = 4.5f * dp
        ui.fill.color = if (g.mult > 1) 0xFFFFD23F.toInt() else if (active) 0xFFFFFFFF.toInt() else 0x99FFFFFF.toInt()
        nc.drawText(ui.multText, 30f * dp, ph / 2f + 8.5f * dp, ui.stroke); nc.drawText(ui.multText, 30f * dp, ph / 2f + 8.5f * dp, ui.fill)
        // cinq feuilles : la série en cours vers le multiplicateur suivant
        val filled = if (g.mult >= 6) 5 else g.combo % 5
        for (i in 0 until 5) {
            val lx = 60f * dp + i * 14f * dp; val ly = ph / 2f - 5f * dp
            val on = i < filled
            ui.pth.rewind(); ui.pth.moveTo(lx - 4.5f * dp, ly + 5.5f * dp); ui.pth.cubicTo(lx - 6.5f * dp, ly - 3f * dp, lx, ly - 7.5f * dp, lx + 5.5f * dp, ly - 6f * dp)
            ui.pth.cubicTo(lx + 6.5f * dp, ly + 1f * dp, lx + 1f * dp, ly + 6f * dp, lx - 4.5f * dp, ly + 5.5f * dp); ui.pth.close()
            drawPath(ui.pth, if (on) Color(0xFFA6E04A) else Color(0x40FFFFFF))
            if (on) drawLine(Color(0xFFF0FFC8), Offset(lx - 3f * dp, ly + 4f * dp), Offset(lx + 3.5f * dp, ly - 4f * dp), strokeWidth = 1.1f * dp, cap = StrokeCap.Round)
        }
        // mèche : temps avant que la série retombe
        val bx = 54f * dp; val bw = 68f * dp; val by = ph / 2f + 8f * dp
        drawRoundRect(Color(0x40FFFFFF), Offset(bx, by), Size(bw, 5f * dp), CornerRadius(2.5f * dp, 2.5f * dp))
        val k = if (active) (g.comboTimer / 2.2f).coerceIn(0f, 1f) else 0f
        if (k > 0f) drawRoundRect(if (k < 0.3f) Color(0xFFFF8A65) else GOLD, Offset(bx, by), Size(max(5f * dp, bw * k), 5f * dp), CornerRadius(2.5f * dp, 2.5f * dp))
        // tempo : un à quatre chevrons selon la cadence des pousses
        val tier = when { g.speed >= 2.05f -> 4; g.speed >= 1.65f -> 3; g.speed >= 1.28f -> 2; else -> 1 }
        for (i in 0 until 4) {
            val cx = 139f * dp + (i % 2) * 9f * dp; val cy = ph / 2f + (if (i < 2) -6.5f else 6.5f) * dp
            ui.pth.rewind(); ui.pth.moveTo(cx - 2.5f * dp, cy - 4f * dp); ui.pth.lineTo(cx + 2.5f * dp, cy); ui.pth.lineTo(cx - 2.5f * dp, cy + 4f * dp)
            drawPath(ui.pth, if (i < tier) Color(0xFF8FD8FF) else Color(0x38FFFFFF), style = ui.chevS)
        }
        nc.restore()
    }
}

/** Le jardinier sur l'écran de fin du Rush : il saute de joie (ou boude si la partie n'a rien rapporté). */
@Composable
internal fun RushResultGardener(happy: Boolean, modifier: Modifier = Modifier) {
    val anim = remember { GardenerAnim().also { it.finish(happy) } }
    val frame = remember { mutableIntStateOf(0) }
    val dtHolder = remember { FloatArray(1) }
    LaunchedEffect(anim) {
        var last = 0L
        while (true) withFrameNanos { now -> dtHolder[0] = if (last == 0L) 0f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f); last = now; frame.intValue++ }
    }
    Canvas(modifier) {
        @Suppress("UNUSED_VARIABLE") val f = frame.intValue
        // (le saut et les bras levés montent à ~1,3 fois sa taille : on garde cette marge au-dessus)
        val s = min(size.height * 0.74f, size.width * 0.95f)
        anim.step(dtHolder[0], 0f, 0f, 0f, false, -1f, -1f, 1, size.width / 2f, size.height - 0.68f * s, s)
        anim.draw(this, size.width * 0.48f, size.height - 5f * density, s)
    }
}
