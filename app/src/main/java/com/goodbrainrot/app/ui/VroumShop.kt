package com.goodbrainrot.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ---------------------------------------------------------------------------------------------------------------------
// GARAGE À DÉBLOQUER : les pièces ramassées en course achètent des bolides, des peintures et des traînées de boost.
// Le cumul de pièces gagnées (jamais dépensé) donne le RANG de pilote, affiché sur le permis.
// ---------------------------------------------------------------------------------------------------------------------

/** Prix des bolides (0 = offert dès le départ). */
internal val VROUM_VEHICLE_PRICE = mapOf("car" to 0, "monster" to 0, "firetruck" to 0, "tractor" to 0, "moto" to 150, "excavator" to 250,
    "tank" to 350, "bear" to 450, "lion" to 600, "trex" to 800, "dragon" to 1000, "rocket" to 1300)

/** Peinture = rotation de teinte du sprite ([hue] en degrés) ; la pastille montre le résultat sur la couleur du bolide. */
internal class VPaint(val key: String, val hue: Float, val price: Int)
internal val VPAINTS = listOf(VPaint("std", 0f, 0), VPaint("p40", 40f, 100), VPaint("p95", 95f, 100), VPaint("p150", 150f, 100),
    VPaint("p205", 205f, 100), VPaint("p260", 260f, 100), VPaint("p315", 315f, 100))

/** Traînée de boost : dégradé des flammes ([rainbow] = arc-en-ciel animé). */
internal class VTrail(val key: String, val price: Int, val a: Color, val b: Color, val rainbow: Boolean = false)
internal val VTRAILS = listOf(
    VTrail("std", 0, Color(0xFF5A8CFF), Color(0xFFFFFFFF)), VTrail("fire", 150, Color(0xFFFF5A1F), Color(0xFFFFE066)), VTrail("toxic", 150, Color(0xFF39D353), Color(0xFFD8FF5A)),
    VTrail("candy", 150, Color(0xFFFF5DA2), Color(0xFFFFD1E8)), VTrail("gold", 250, Color(0xFFE8A200), Color(0xFFFFF3B0)), VTrail("rainbow", 500, Color(0xFFFF5252), Color(0xFF4FC3F7), rainbow = true))

/** Rangs de pilote : pièces gagnées au total pour y accéder. */
internal val VROUM_RANKS = listOf(0, 250, 800, 2000, 4500, 9000)
internal val VROUM_RANK_NAMES = listOf(R.string.vroum_rank_0, R.string.vroum_rank_1, R.string.vroum_rank_2, R.string.vroum_rank_3, R.string.vroum_rank_4, R.string.vroum_rank_5)
internal val VROUM_RANK_COLORS = listOf(Color(0xFF8FA3B8), Color(0xFF4FC3F7), Color(0xFF66D97A), Color(0xFFFF9052), Color(0xFFFF6FA8), Color(0xFFFFC94D))
internal fun vroumRank(total: Int): Int = VROUM_RANKS.indexOfLast { total >= it }.coerceAtLeast(0)

/** Pièces d'une course : celles ramassées + une prime de place (Course) ou de distance (Arcade). */
internal val VROUM_PLACE_COINS = intArrayOf(40, 28, 20, 14, 12, 10, 8, 6)
internal fun vroumRaceCoins(picked: Int, place: Int, endless: Boolean, dist: Int): Int =
    picked + (if (endless) dist / 150 else if (place > 0) VROUM_PLACE_COINS[(place - 1).coerceIn(0, 7)] else 0)

internal fun vroumOwnsVehicle(v: Int, owned: Set<String>): Boolean = (VROUM_VEHICLE_PRICE[VEHICLES[v].key] ?: 0) == 0 || "v_${VEHICLES[v].key}" in owned
internal fun vroumPaintOf(v: Int, look: Map<String, String>): VPaint = VPAINTS.firstOrNull { it.key == look["paint_${VEHICLES[v].key}"] } ?: VPAINTS[0]
internal fun vroumTrailIdx(look: Map<String, String>): Int = VTRAILS.indexOfFirst { it.key == look["trail"] }.coerceAtLeast(0)

/** Matrice 4×5 de rotation de teinte (même tableau pour android.graphics.ColorMatrix et pour Compose). */
internal fun hueMatrix(deg: Float): FloatArray {
    val a = Math.toRadians(deg.toDouble()); val c = cos(a).toFloat(); val s = sin(a).toFloat()
    val lr = 0.213f; val lg = 0.715f; val lb = 0.072f
    return floatArrayOf(
        lr + c * (1 - lr) + s * (-lr), lg + c * (-lg) + s * (-lg), lb + c * (-lb) + s * (1 - lb), 0f, 0f,
        lr + c * (-lr) + s * 0.143f, lg + c * (1 - lg) + s * 0.140f, lb + c * (-lb) + s * (-0.283f), 0f, 0f,
        lr + c * (-lr) + s * (-(1 - lr)), lg + c * (-lg) + s * lg, lb + c * (1 - lb) + s * lb, 0f, 0f,
        0f, 0f, 0f, 1f, 0f)
}
internal fun hueShift(col: Color, deg: Float): Color {
    if (deg == 0f) return col
    val m = hueMatrix(deg)
    fun ch(i: Int) = (m[i * 5] * col.red + m[i * 5 + 1] * col.green + m[i * 5 + 2] * col.blue).coerceIn(0f, 1f)
    return Color(ch(0), ch(1), ch(2), col.alpha)
}
internal fun paintFilter(p: VPaint): ColorFilter? = if (p.hue == 0f) null else ColorFilter.colorMatrix(ColorMatrix(hueMatrix(p.hue)))

/**
 * Couleur dominante d'un sprite : base des billes de peinture. On prend la TEINTE la plus présente parmi les pixels saturés
 * (histogramme par tranches de 15°), pas la moyenne de tout : sinon un camion rouge à gyrophares bleus donne un rose terne
 * et la bille ne ressemble plus au bolide.
 */
internal fun dominantColor(img: androidx.compose.ui.graphics.ImageBitmap?): Color {
    val grey = Color(0xFFB0B0C0)
    if (img == null) return grey
    val b = img.asAndroidBitmap(); val hsv = FloatArray(3)
    val n = 24; val w = FloatArray(n); val r = FloatArray(n); val g = FloatArray(n); val bl = FloatArray(n)
    var y = 0
    while (y < b.height) {
        var x = 0
        while (x < b.width) {
            val p = b.getPixel(x, y)
            if ((p ushr 24) > 200) {
                android.graphics.Color.colorToHSV(p, hsv)
                if (hsv[1] > 0.4f && hsv[2] > 0.35f) {
                    val k = (hsv[0] / 15f).toInt().coerceIn(0, n - 1); val q = hsv[1] * hsv[2]
                    w[k] += q; r[k] += ((p shr 16) and 255) * q; g[k] += ((p shr 8) and 255) * q; bl[k] += (p and 255) * q
                }
            }
            x += 4
        }
        y += 4
    }
    // la tranche la plus chargée (avec ses deux voisines : une carrosserie ombrée déborde sur les teintes d'à côté)
    var best = 0; var top = 0f
    for (k in 0 until n) { val v = w[k] + 0.5f * (w[(k + 1) % n] + w[(k + n - 1) % n]); if (v > top) { top = v; best = k } }
    var sw = 0f; var sr = 0f; var sg = 0f; var sb = 0f
    for (d in -1..1) { val k = (best + d + n) % n; sw += w[k]; sr += r[k]; sg += g[k]; sb += bl[k] }
    return if (sw < 1f) grey else Color(sr / sw / 255f, sg / sw / 255f, sb / sw / 255f)
}

/** Porte-monnaie : pastille « pièce + montant ». */
@Composable
internal fun CoinChip(amount: Int, modifier: Modifier = Modifier, plus: Boolean = false, dark: Boolean = true) {
    Row(modifier.clip(RoundedCornerShape(16.dp)).background(if (dark) Color(0x99000000) else Color(0x22000000)).padding(start = 6.dp, end = 11.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        VIcon(VIc.COIN, 20.dp)
        Text((if (plus) " +" else " ") + amount, color = if (dark) V_GOLD else Color(0xFFB87900), fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 17.sp, maxLines = 1,
            style = TextStyle(fontFamily = VROUM_FONT))
    }
}

/**
 * PERMIS DE PILOTE : carte illustrée (bolide favori, rang, progression vers le rang suivant, pièces en poche).
 */
@Composable
internal fun LicenceCard(spr: VSprites, vehicle: Int, modifier: Modifier = Modifier, height: Dp = 74.dp, onClick: () -> Unit = {}) {
    val total by Settings.vroumCoinsTotal
    val coins by Settings.vroumCoins
    val look by Settings.vroumLook
    val rank = vroumRank(total)
    val col = VROUM_RANK_COLORS[rank]
    val next = VROUM_RANKS.getOrNull(rank + 1)
    val frac = if (next == null) 1f else ((total - VROUM_RANKS[rank]).toFloat() / (next - VROUM_RANKS[rank])).coerceIn(0f, 1f)
    val stickers by Settings.vroumStickers
    Row(modifier.height(height).shadow(8.dp, RoundedCornerShape(20.dp), clip = false).clip(RoundedCornerShape(20.dp)).clickableNoRipple(onClick)
        .background(Brush.horizontalGradient(listOf(Color(0xF2FFFFFF), Color(0xE6EDE8FF)))).border(2.5.dp, col, RoundedCornerShape(20.dp)).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically) {
        // photo d'identité : le bolide sur fond de la couleur du rang
        Box(Modifier.fillMaxHeight().width(height - 14.dp).clip(RoundedCornerShape(14.dp)).background(Brush.verticalGradient(listOf(col, col.copy(alpha = 0.55f)))), contentAlignment = Alignment.Center) {
            (spr.fronts.getOrNull(vehicle) ?: spr.vehicles.getOrNull(vehicle))?.let {
                Image(BitmapPainter(it), null, Modifier.padding(4.dp), contentScale = ContentScale.Fit, colorFilter = paintFilter(vroumPaintOf(vehicle, look)))
            }
        }
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(stringResource(R.string.vroum_licence).uppercase() + "  ·  " + stringResource(R.string.vroum_album_short).uppercase() + " ${stickers.size}/$VROUM_STICKER_TOTAL", color = V_INK.copy(alpha = 0.5f), fontWeight = FontWeight.Black, fontSize = 9.sp, letterSpacing = 1.5.sp, maxLines = 1, style = TextStyle(fontFamily = VROUM_FONT))
            FitText(stringResource(VROUM_RANK_NAMES[rank]), 19f, color = V_INK, weight = FontWeight.Black, italic = true)
            Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(7.dp).clip(CircleShape).background(Color(0x22000000))) {
                Box(Modifier.fillMaxWidth(frac.coerceAtLeast(0.03f)).fillMaxHeight().clip(CircleShape).background(Brush.horizontalGradient(listOf(col, V_GOLD))))
            }
        }
        // les cinq étoiles du rang
        Column(Modifier.padding(start = 10.dp), horizontalAlignment = Alignment.End) {
            Row { for (k in 1..5) VIcon(VIc.STAR, 11.dp, if (k <= rank) Color(0xFFE8A200) else Color(0x33000000)) }
            CoinChip(coins, Modifier.padding(top = 5.dp), dark = false)
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// COULEURS DU BOLIDE. Sur la fiche : UN bouton (la bille de la couleur portée + une bille par couleur, pleine si elle est
// débloquée, creuse à cadenas sinon, et « 3/7 » en petit). Il ouvre un volet « verre » par-dessus l'écran avec toutes
// les peintures du bolide et les traînées de boost : on choisit celles qu'on a, on achète les autres (mêmes prix).
// ---------------------------------------------------------------------------------------------------------------------

internal fun vroumOwnsPaint(p: VPaint, owned: Set<String>): Boolean = p.price == 0 || "paint_${p.key}" in owned
internal fun vroumOwnsTrail(t: VTrail, owned: Set<String>): Boolean = t.price == 0 || "trail_${t.key}" in owned
/** La vraie couleur d'une peinture sur un bolide : la dominante de son sprite, tournée de la teinte de la peinture. */
internal fun paintColor(base: Color, p: VPaint): Color = hueShift(base, p.hue)
/** Filtre de teinte pour un angle quelconque (sert à faire GLISSER la couleur du bolide d'une peinture à l'autre). */
internal fun hueFilter(deg: Float): ColorFilter? {
    val h = ((deg % 360f) + 360f) % 360f
    return if (h < 0.5f || h > 359.5f) null else ColorFilter.colorMatrix(ColorMatrix(hueMatrix(h)))
}

private fun shade(c: Color, k: Float) = Color((c.red * k).coerceIn(0f, 1f), (c.green * k).coerceIn(0f, 1f), (c.blue * k).coerceIn(0f, 1f), c.alpha)
private fun tintUp(c: Color, t: Float) = Color(c.red + (1f - c.red) * t, c.green + (1f - c.green) * t, c.blue + (1f - c.blue) * t, c.alpha)
private val RAINBOW = listOf(Color(0xFFFF5252), Color(0xFFFFC94D), Color(0xFF66D97A), Color(0xFF4FC3F7), Color(0xFFB07CFF))
private val SHEET_INK = Color(0xFF0A0620)

/** Bille de peinture brillante (la même partout : bouton de la fiche, compteur, volet), centrée, de rayon [r]. */
private fun DrawScope.paintBall(c: Color, r: Float = size.minDimension / 2f, ring: Float = 0f) {
    val o = center
    if (ring > 0f) drawCircle(Color.White, r, o)
    val ri = r - ring
    drawCircle(Brush.radialGradient(listOf(tintUp(c, 0.38f), c, shade(c, 0.58f)), center = Offset(o.x - ri * 0.32f, o.y - ri * 0.38f), radius = ri * 1.55f), ri, o)
    drawOval(Color.White.copy(alpha = 0.5f), topLeft = Offset(o.x - ri * 0.58f, o.y - ri * 0.72f), size = Size(ri * 0.62f, ri * 0.34f))
}

/** Flamme de boost (contour [k] = 1, cœur plus petit ancré en bas). */
private fun flamePath(s: Float, k: Float = 1f): Path {
    fun x(v: Float) = (0.5f + (v - 0.5f) * k) * s
    fun y(v: Float) = (0.97f + (v - 0.97f) * k) * s
    return Path().apply {
        moveTo(x(0.54f), y(0.03f))
        cubicTo(x(0.60f), y(0.26f), x(0.88f), y(0.38f), x(0.88f), y(0.64f))
        cubicTo(x(0.88f), y(0.84f), x(0.72f), y(0.97f), x(0.50f), y(0.97f))
        cubicTo(x(0.28f), y(0.97f), x(0.12f), y(0.84f), x(0.12f), y(0.64f))
        cubicTo(x(0.12f), y(0.50f), x(0.20f), y(0.40f), x(0.27f), y(0.28f))
        cubicTo(x(0.31f), y(0.38f), x(0.37f), y(0.43f), x(0.43f), y(0.42f))
        cubicTo(x(0.44f), y(0.28f), x(0.46f), y(0.14f), x(0.54f), y(0.03f))
        close()
    }
}
private fun DrawScope.flame(t: VTrail) {
    val s = size.minDimension
    drawPath(flamePath(s), if (t.rainbow) Brush.verticalGradient(RAINBOW) else Brush.verticalGradient(listOf(t.a, tintUp(t.a, 0.18f))))
    drawPath(flamePath(s, 0.56f), if (t.rainbow) Color.White else t.b)
}

/** Appui « qui s'enfonce » : l'élément rétrécit sous le doigt puis rebondit au relâchement. */
@Composable
private fun Modifier.squish(down: Float = 0.9f, onClick: () -> Unit): Modifier {
    val click by rememberUpdatedState(onClick)
    var pressed by remember { mutableStateOf(false) }
    val sc by animateFloatAsState(if (pressed) down else 1f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "squish")
    return graphicsLayer { scaleX = sc; scaleY = sc }
        .pointerInput(Unit) { detectTapGestures(onPress = { pressed = true; val ok = tryAwaitRelease(); pressed = false; if (ok) click() }) }
}

/** Une bille du compteur : pleine à sa vraie couleur si la peinture est débloquée (cerclée si c'est celle portée), creuse à cadenas sinon. */
@Composable
private fun PaintDot(col: Color, owned: Boolean, current: Boolean) {
    val fill by animateFloatAsState(if (owned) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 420f), label = "dot")
    val ring by animateFloatAsState(if (current) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 500f), label = "cur")
    Canvas(Modifier.size(19.dp)) {
        val r = size.minDimension / 2f; val ri = r - 2.dp.toPx()
        if (fill < 0.98f) {
            drawCircle(Color.Black.copy(alpha = 0.38f), ri); drawCircle(Color.White.copy(alpha = 0.32f), ri, style = Stroke(1.dp.toPx()))
            inset(r - ri * 0.62f) { drawVIcon(VIc.LOCK, Color.White.copy(alpha = 0.85f * (1f - fill).coerceIn(0f, 1f))) }
        }
        if (fill > 0.02f) scale(fill) {
            if (ring > 0.02f) drawCircle(Color.White, ri + 2.dp.toPx() * ring)
            paintBall(col, ri)
        }
    }
}

/**
 * Le bouton de la fiche : la bille de la couleur portée, le compteur de couleurs débloquées (une bille par peinture,
 * lisible sans savoir lire, + « 3/7 » pour les grands) et un chevron. Un appui ouvre le volet des couleurs.
 */
@Composable
internal fun PaintButton(vehicle: Int, baseColor: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val owned by Settings.vroumOwned
    val look by Settings.vroumLook
    val paint = vroumPaintOf(vehicle, look)
    val have = VPAINTS.count { vroumOwnsPaint(it, owned) }
    val ball by animateColorAsState(paintColor(baseColor, paint), tween(380), label = "ball")
    val desc = stringResource(R.string.activity_color) + " $have/${VPAINTS.size}"
    Row(modifier.squish(0.94f, onClick).clip(CircleShape)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.27f), Color.White.copy(alpha = 0.11f))))
        .border(1.5.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.7f), Color.White.copy(alpha = 0.28f))), CircleShape)
        .clearAndSetSemantics { contentDescription = desc; role = Role.Button }
        .padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(38.dp)) { paintBall(ball, ring = 3.dp.toPx()) }
        Row(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.CenterVertically) {
            for (p in VPAINTS) PaintDot(paintColor(baseColor, p), vroumOwnsPaint(p, owned), p.key == paint.key)
        }
        Text("$have/${VPAINTS.size}", color = Color.White, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 14.sp, maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = VROUM_FONT, shadow = Shadow(Color(0x88000000), Offset(0f, 1.5f), 3f)), modifier = Modifier.padding(start = 8.dp))
        Box(Modifier.padding(start = 8.dp).size(26.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.24f)), contentAlignment = Alignment.Center) { VIcon(VIc.RIGHT, 11.dp) }
    }
}

/** Étiquette de prix sous une couleur verrouillée : dorée si on a assez de pièces, éteinte sinon. */
@Composable
private fun PriceTag(price: Int, canPay: Boolean) {
    Row(Modifier.padding(top = 5.dp).alpha(if (canPay) 1f else 0.6f).clip(CircleShape).background(SHEET_INK.copy(alpha = 0.6f))
        .border(1.dp, if (canPay) V_GOLD.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.18f), CircleShape)
        .padding(start = 3.dp, end = 6.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        VIcon(VIc.COIN, 12.dp)
        Text(" $price", color = V_GOLD, fontWeight = FontWeight.Black, fontSize = 11.sp, maxLines = 1, softWrap = false, style = TextStyle(fontFamily = VROUM_FONT))
    }
}

/**
 * Une couleur du volet (peinture ou traînée), ronde : [art] la dessine dans le rayon donné. Portée = anneau blanc + coche ;
 * verrouillée = un peu éteinte, cadenas en médaillon et prix dessous. Elle arrive en cascade, s'enfonce sous le doigt, éclate
 * quand on l'achète et fait « non » de la tête si les pièces manquent ([onTap] renvoie false).
 */
@Composable
private fun ShopTile(index: Int, size: Dp, selected: Boolean, owned: Boolean, price: Int, canPay: Boolean, glow: Color, label: String,
                     onTap: () -> Boolean, art: DrawScope.(Float) -> Unit) {
    val scope = rememberCoroutineScope()
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(60L + index * 30L); enter.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 420f)) }
    val sel by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 520f), label = "sel")
    val lock by animateFloatAsState(if (owned) 0f else 1f, tween(240), label = "lock")
    val shake = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) }                 // 0 → 1 : éclat à l'achat (1 = au repos)
    var wasOwned by remember { mutableStateOf(owned) }
    LaunchedEffect(owned) { if (owned && !wasOwned) { wasOwned = true; burst.snapTo(0f); burst.animateTo(1f, tween(640, easing = FastOutSlowInEasing)) } }
    Column(Modifier.width(size).graphicsLayer { val e = enter.value; alpha = e.coerceIn(0f, 1f); scaleX = 0.55f + 0.45f * e; scaleY = 0.55f + 0.45f * e; translationX = shake.value * density },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(size).squish(0.86f) {
            if (!onTap()) scope.launch { shake.snapTo(0f); shake.animateTo(0f, keyframes { durationMillis = 380; -7f at 50; 7f at 120; -5f at 190; 4f at 260; 0f at 380 }) }
        }.semantics { contentDescription = label; role = Role.Button; this.selected = selected }) {
            val r = this.size.minDimension / 2f; val ri = r - 4.dp.toPx()
            // anneau : blanc et épais sur la couleur portée, fin et discret sinon
            drawCircle(Color.White.copy(alpha = 0.22f), ri + 1.dp.toPx())
            if (sel > 0.02f) drawCircle(Color.White, ri + 4.dp.toPx() * sel.coerceAtMost(1.15f))
            art(ri)
            // médaillon en haut à droite : cadenas si la couleur est à débloquer (elle reste visible, juste un peu éteinte),
            // coche verte si c'est la couleur portée
            val b = r * 0.70f
            if (lock > 0.02f) {
                drawCircle(SHEET_INK.copy(alpha = 0.26f * lock), ri)
                inset(left = this.size.width - b, top = 0f, right = 0f, bottom = this.size.height - b) {
                    scale(lock) {
                        val m = this.size.minDimension
                        drawCircle(Color.White.copy(alpha = 0.9f), m * 0.55f); drawCircle(Color(0xFF2A1F63), m * 0.49f)
                        inset(m * 0.17f) { drawVIcon(VIc.LOCK, Color.White) }
                    }
                }
            }
            if (sel > 0.02f) inset(left = this.size.width - b, top = 0f, right = 0f, bottom = this.size.height - b) {
                scale(sel) { drawCircle(Color.White, this.size.minDimension * 0.56f); drawVIcon(VIc.CHECK, Color.White) }
            }
            // éclat d'achat : onde à la couleur achetée + étincelles
            val u = burst.value
            if (u < 1f) {
                drawCircle(glow.copy(alpha = (1f - u) * 0.9f), r * (0.9f + 0.65f * u), style = Stroke(5.dp.toPx() * (1f - u) + 1f))
                for (k in 0 until 8) { val a = k * 0.7854f + 0.39f; val d = r * (0.95f + 0.7f * u)
                    drawCircle(if (k % 2 == 0) Color.White.copy(alpha = 1f - u) else V_GOLD.copy(alpha = 1f - u), 3.dp.toPx() * (1f - u) + 0.5f, Offset(center.x + cos(a) * d, center.y + sin(a) * d)) }
            }
        }
        AnimatedVisibility(visible = !owned, exit = fadeOut(tween(180)) + shrinkVertically(tween(260))) {
            Box(Modifier.wrapContentWidth(unbounded = true)) { PriceTag(price, canPay) }
        }
    }
}

/**
 * Range [count] tuiles en rangées centrées et équilibrées (7 → 4 + 3 plutôt que 6 + 1) selon la largeur disponible. Si tout
 * tient sur UNE rangée en rétrécissant les tuiles jusqu'à [minTile], on le fait (paysage, petits écrans) ; [content] reçoit la taille retenue.
 */
@Composable
private fun TileGrid(count: Int, maxTile: Dp, gap: Dp, minTile: Dp = maxTile, content: @Composable (Int, Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val oneRow = (maxWidth - gap * (count - 1)) / count
        val tile = if (oneRow >= minTile) minOf(maxTile, oneRow) else maxTile
        val cols = ((maxWidth + gap) / (tile + gap) + 0.01f).toInt().coerceIn(1, count)
        val rows = (count + cols - 1) / cols
        val perRow = (count + rows - 1) / rows
        Column(verticalArrangement = Arrangement.spacedBy(gap - 2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            for (r in 0 until rows) Row(horizontalArrangement = Arrangement.spacedBy(gap)) { for (i in r * perRow until min(count, (r + 1) * perRow)) content(i, tile) }
        }
    }
}

/**
 * VOLET DES COULEURS, à poser en dernier dans le Box racine du garage. Il monte du bas en portrait et glisse depuis la
 * droite en paysage : le bolide reste visible à côté et change de couleur en direct. On referme en touchant le voile,
 * la croix, le bouton Retour du téléphone, ou en repoussant le volet vers son bord.
 */
@Composable
internal fun BoxScope.PaintSheet(open: Boolean, vehicle: Int, baseColor: Color, landscape: Boolean, onPicked: (bought: Boolean) -> Unit, onRefused: () -> Unit, onClose: () -> Unit) {
    BackHandler(enabled = open, onBack = onClose)
    val p by animateFloatAsState(if (open) 1f else 0f, if (open) spring(dampingRatio = 0.8f, stiffness = 380f) else tween(200, easing = FastOutLinearInEasing), label = "sheet")
    if (!open && p <= 0.002f) return
    val owned by Settings.vroumOwned
    val look by Settings.vroumLook
    val coins by Settings.vroumCoins
    val paint = vroumPaintOf(vehicle, look)
    val trail = vroumTrailIdx(look)
    var nope by remember { mutableIntStateOf(0) }
    // même règle qu'avant : on porte ce qu'on a, on achète si on a assez de pièces, sinon refus
    // [onPicked] dit si on vient d'ACHETER (son « valider ») ou seulement de porter une couleur déjà à nous (son « sélection »)
    fun pick(key: String, price: Int, free: Boolean, apply: () -> Unit): Boolean =
        if (free || key in owned) { apply(); onPicked(false); true }
        else if (coins >= price && Settings.buyVroum(key, price)) { apply(); onPicked(true); true }
        else { nope++; onRefused(); false }
    var drag by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(open) { if (open && drag != 0f) animate(drag, 0f) { v, _ -> drag = v } }
    val closePx = with(LocalDensity.current) { 64.dp.toPx() }
    val extra = 30.dp            // le volet dépasse de son bord : le rebond d'ouverture ne découvre jamais le fond
    val colorLabel = stringResource(R.string.activity_color)
    val ink = SHEET_INK
    BoxWithConstraints(Modifier.matchParentSize().clipToBounds()) {
        // voile : léger du côté du bolide (on le regarde changer de couleur), plus sombre vers le volet
        val veil = arrayOf(0f to ink.copy(alpha = 0.05f), 0.38f to ink.copy(alpha = 0.16f), 0.52f to ink.copy(alpha = 0.5f), 1f to ink.copy(alpha = 0.72f))
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = p.coerceIn(0f, 1f) }
            .background(if (landscape) Brush.horizontalGradient(*veil) else Brush.verticalGradient(*veil)).clickableNoRipple(onClose))
        val shape = if (landscape) RoundedCornerShape(topStart = 30.dp, bottomStart = 30.dp) else RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        val sheetW = if (landscape) minOf(maxWidth * 0.525f, 440.dp) else maxWidth
        val grids: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // les peintures de CE bolide
                TileGrid(VPAINTS.size, if (landscape) 50.dp else 58.dp, if (landscape) 8.dp else 12.dp, minTile = if (landscape) 38.dp else 58.dp) { i, side ->
                    val q = VPAINTS[i]; val c = paintColor(baseColor, q); val mine = vroumOwnsPaint(q, owned)
                    ShopTile(i, side, q.key == paint.key, mine, q.price, coins >= q.price, c, "$colorLabel ${i + 1}" + if (mine) "" else " ${q.price}",
                        onTap = { pick("paint_${q.key}", q.price, q.price == 0) { Settings.setVroumLook("paint_${VEHICLES[vehicle].key}", q.key) } }) { ri -> paintBall(c, ri) }
                }
                // séparateur : l'éclair du boost annonce les traînées
                Row(Modifier.fillMaxWidth().padding(top = if (landscape) 6.dp else 10.dp, bottom = if (landscape) 8.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(1.5.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.28f)))))
                    VIcon(VIc.BOLT, 17.dp, modifier = Modifier.padding(horizontal = 10.dp))
                    Box(Modifier.weight(1f).height(1.5.dp).background(Brush.horizontalGradient(listOf(Color.White.copy(alpha = 0.28f), Color.Transparent))))
                }
                // les traînées de boost (communes à tous les bolides)
                TileGrid(VTRAILS.size, 44.dp, if (landscape) 8.dp else 10.dp, minTile = 36.dp) { i, side ->
                    val t = VTRAILS[i]; val mine = vroumOwnsTrail(t, owned)
                    ShopTile(VPAINTS.size + i, side, i == trail, mine, t.price, coins >= t.price, t.a, "$colorLabel ${VPAINTS.size + i + 1}" + if (mine) "" else " ${t.price}",
                        onTap = { pick("trail_${t.key}", t.price, t.price == 0) { Settings.setVroumLook("trail", t.key) } }) { ri ->
                        drawCircle(Brush.verticalGradient(listOf(Color(0xFF4A3A8C), Color(0xFF1E1548))), ri)
                        drawCircle(Brush.radialGradient(listOf(t.a.copy(alpha = 0.45f), Color.Transparent), radius = ri), ri)
                        inset(size.minDimension / 2f - ri * 0.68f) { flame(t) }
                    }
                }
            }
        }
        Column(Modifier.align(if (landscape) Alignment.CenterEnd else Alignment.BottomCenter)
            .then(if (landscape) Modifier.fillMaxHeight().width(sheetW + extra) else Modifier.fillMaxWidth())
            .graphicsLayer { val k = 1f - p; if (landscape) translationX = k * size.width + drag + extra.toPx() else translationY = k * size.height + drag + extra.toPx() }
            .clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF3B2B82), Color(0xFF251B5E), Color(0xFF170F3D))))
            .border(1.5.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0.10f))), shape)
            .draggable(rememberDraggableState { d -> drag = (drag + d).coerceAtLeast(0f) }, if (landscape) Orientation.Horizontal else Orientation.Vertical,
                onDragStopped = { v -> if (drag > closePx || v > 1400f) onClose() else animate(drag, 0f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f)) { x, _ -> drag = x } })
            .pointerInput(Unit) { detectTapGestures { } }          // un appui sur le volet ne le referme pas
            .padding(start = 16.dp, end = if (landscape) 16.dp + extra else 16.dp, top = if (landscape) 8.dp else 0.dp, bottom = if (landscape) 8.dp else 22.dp + extra),
            horizontalAlignment = Alignment.CenterHorizontally) {
            // en-tête : poignée au centre en portrait (on peut repousser le volet vers le bas), croix à droite ; en paysage le
            // volet recouvre le porte-monnaie de l'écran, on le remontre donc ici (il tremble si les pièces manquent)
            Box(Modifier.fillMaxWidth().padding(top = if (landscape) 4.dp else 10.dp, bottom = 8.dp)) {
                if (!landscape) Box(Modifier.align(Alignment.TopCenter).size(width = 42.dp, height = 5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.38f)))
                else {
                    val shake = remember { Animatable(0f) }
                    LaunchedEffect(nope) { if (nope > 0) { shake.snapTo(0f); shake.animateTo(0f, keyframes { durationMillis = 380; -6f at 50; 6f at 120; -4f at 190; 3f at 260; 0f at 380 }) } }
                    val shown by animateIntAsState(coins, tween(450), label = "coins")
                    CoinChip(shown, Modifier.align(Alignment.CenterStart).graphicsLayer { translationX = shake.value * density })
                }
                val closeLabel = stringResource(R.string.back)
                Box(Modifier.align(Alignment.CenterEnd).size(40.dp).squish(0.86f, onClose).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).border(1.5.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                    .semantics { contentDescription = closeLabel; role = Role.Button }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(13.dp)) {
                        val w = 2.6.dp.toPx()
                        drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), w, StrokeCap.Round)
                        drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
                    }
                }
            }
            if (landscape) Box(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), contentAlignment = Alignment.Center) { grids() }
            else grids()
        }
    }
}

/** Les trois statistiques du bolide (1 à 5) : vitesse, accélération, poids. */
@Composable
internal fun StatBars(v: VVehicle, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for ((res, n, col) in listOf(Triple(R.string.vroum_stat_speed, v.speed, Color(0xFFFF6FA8)), Triple(R.string.vroum_stat_accel, v.accel, Color(0xFFFFC94D)), Triple(R.string.vroum_stat_weight, v.weight, Color(0xFF4FC3F7)))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(96.dp), contentAlignment = Alignment.CenterEnd) { FitText(stringResource(res).uppercase(), 11f, color = Color.White.copy(alpha = 0.85f), weight = FontWeight.Black) }
                Row(Modifier.padding(start = 8.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    for (k in 1..5) Box(Modifier.size(width = 22.dp, height = 8.dp).clip(RoundedCornerShape(4.dp)).background(if (k <= n) col else Color.White.copy(alpha = 0.18f)))
                }
            }
        }
    }
}
