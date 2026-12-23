package com.goodbrainrot.app.ui

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.ui.garden.GTool
import com.goodbrainrot.app.ui.garden.SWORD_ID
import com.goodbrainrot.app.ui.garden.TOOLS
import com.goodbrainrot.app.ui.garden.toolById
import com.goodbrainrot.app.ui.garden.trackSize
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import com.goodbrainrot.app.ui.fx.Celebration
import com.goodbrainrot.app.ui.fx.Party
import com.goodbrainrot.app.ui.fx.partyKeep
import com.goodbrainrot.app.ui.fx.partyStage

// ===========================================================================
// Jardinier Zen — l'Atelier : la cabane à outils du jardin.
// Mur de planches de cèdre (peint une fois dans une image), lumière de fin de
// matinée, branche de cerisier en fleur et pétales qui tombent. En haut, la fiche
// de l'outil choisi épinglée au mur (grande illustration qui flotte sous un
// projecteur, nom, phrase, VRAIES caractéristiques : largeur de coupe et
// puissance, bouton Acheter / Prendre / En main). Dessous, les deux filières
// (à main / à moteur) : six cartes accrochées chacune à un clou, dans l'ordre
// de progression. Outil possédé = en couleur, en main = cadre doré qui luit +
// ruban « En main », prochain outil = étiquette de prix en bois (il se balance
// s'il est abordable), plus loin = silhouette + cadenas.
// Achat : les pièces s'envolent de la bourse vers la carte, la carte se
// retourne et révèle l'outil dans une gerbe d'étincelles ; prise en main : la
// carte saute, le cadre doré s'allume. Aucun émoji : tout est dessiné.
// Illustrations : res/drawable-nodpi/gz_tool_<id>.webp (générées en local).
// ===========================================================================

private val WS_FONT = FontFamily(Font(R.font.rubik_medium, FontWeight.Medium), Font(R.font.rubik_bold, FontWeight.Bold), Font(R.font.rubik_black, FontWeight.Black))
private val WS_INK = Color(0xFF2B1B10)
private val WS_PAPER = Color(0xFFFFF7E8); private val WS_PAPER2 = Color(0xFFF6E6CB)
private val WS_GOLD = Color(0xFFFFD23F)
private val WS_PILL = Color(0xD9261F3A)
private val WS_GREEN = Color(0xFF3DBA5A); private val WS_GREEN_D = Color(0xFF1E7A36)

/** Illustrations des outils, décodées une fois pour toute l'application. */
internal object GardenToolArt {
    private val cache = HashMap<Int, ImageBitmap>()
    @Synchronized fun get(ctx: Context, id: Int): ImageBitmap? {
        cache[id]?.let { return it }
        val rid = ctx.resources.getIdentifier("gz_tool_$id", "drawable", ctx.packageName)
        if (rid == 0) return null
        val bmp = try { BitmapFactory.decodeResource(ctx.resources, rid)?.asImageBitmap() } catch (_: Throwable) { null } ?: return null
        cache[id] = bmp
        return bmp
    }
}

/** Phrase de présentation de chaque outil. */
private fun descRes(id: Int): Int = when (id) {
    0 -> R.string.gz_ws_d0; 1 -> R.string.gz_ws_d1; 2 -> R.string.gz_ws_d2; 3 -> R.string.gz_ws_d3; 4 -> R.string.gz_ws_d4; 5 -> R.string.gz_ws_d5; 6 -> R.string.gz_ws_d6
    10 -> R.string.gz_ws_d10; 11 -> R.string.gz_ws_d11; 12 -> R.string.gz_ws_d12; 13 -> R.string.gz_ws_d13; 14 -> R.string.gz_ws_d14; else -> R.string.gz_ws_d15
}

/** Largeur de coupe (0..1) : bande réellement balayée par le geste. */
private fun statWidth(t: GTool): Float = (0.12f + 0.88f * ((t.band - 0.030f) / (0.170f - 0.030f))).coerceIn(0.08f, 1f)
/** Puissance (0..1, échelle log) : épaisseur de branche coupée d'un coup (moteur : ×1,6 comme dans le jeu) ; outils ultimes = 1. */
private fun statPower(t: GTool): Float {
    if (t.power >= 9f) return 1f
    val eff = t.power * (if (t.electric) 1.6f else 1f)
    return (0.10f + 0.80f * (ln(eff / 0.05f) / ln(2.4f / 0.05f))).coerceIn(0.08f, 0.92f)
}

private const val ST_LOCKED = 0; private const val ST_NEXT = 1; private const val ST_OWNED = 2; private const val ST_ACTIVE = 3

/** Horloge de l'écran (lue au dessin seulement) et effets en cours (achat, prise en main, refus). */
private class WsFx {
    val t = mutableFloatStateOf(0f)
    var buyId by mutableIntStateOf(-1)
    var buyT0 = -10f
    var equipId = -1; var equipT0 = -10f
    var shakeT0 = -10f
    // positions (pixels, repère de la racine) : bourse et centres des cartes
    var pill = Offset.Zero
    val cards = HashMap<Int, Rect>()
    var origin = Offset.Zero
    val p = Path(); val p2 = Path()
}

private const val FLY_N = 11
private const val FLY_DUR = 0.62f
private const val FLY_GAP = 0.045f
private const val FLIP_AT = 0.52f      // début du retournement (s après l'achat)
private const val FLIP_DUR = 0.56f

private fun easeOutBackW(x: Float): Float { val t = x.coerceIn(0f, 1f) - 1f; return 1f + 2.70158f * t * t * t + 1.70158f * t * t }
private fun bump(x: Float): Float = if (x <= 0f || x >= 1f) 0f else sin(x * PI.toFloat()) * (1f - x)

@Composable
internal fun WorkshopScreen(onBack: () -> Unit, show: Int = -1) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val coins by Settings.coins
    val manual by Settings.gardenManualTier
    val electric by Settings.gardenElectricTier
    val active by Settings.gardenActiveTool
    val fx = remember { WsFx() }
    var selected by remember { mutableIntStateOf(if (show >= 0) show else active) }
    val shownCoins = remember { Animatable(coins.toFloat()) }
    val scope = rememberCoroutineScope()
    val art = remember { TOOLS.associate { it.id to GardenToolArt.get(ctx, it.id) } }

    LaunchedEffect(Unit) {
        var t0 = -1L
        while (true) withFrameNanos { n -> if (t0 < 0L) t0 = n; fx.t.floatValue = (n - t0) / 1_000_000_000f }
    }
    // la bourse se vide pendant le vol des pièces
    LaunchedEffect(coins) { shownCoins.animateTo(coins.toFloat(), tween(if (fx.buyId >= 0) 900 else 400, delayMillis = if (fx.buyId >= 0) 120 else 0, easing = FastOutSlowInEasing)) }

    fun stateOf(t: GTool): Int {
        val owned = if (t.electric) electric else manual
        return when {
            t.id == active -> ST_ACTIVE
            t.tier <= owned -> ST_OWNED
            t.tier == owned + 1 -> ST_NEXT
            else -> ST_LOCKED
        }
    }
    val buy: (GTool) -> Unit = buy@{ t ->
        val owned = if (t.electric) electric else manual
        if (t.tier != owned + 1) return@buy
        if (!Settings.buyGardenTool(t.id, t.electric, t.tier, t.cost)) { fx.shakeT0 = fx.t.floatValue; Sfx.play("gz_error"); return@buy }
        selected = t.id
        fx.buyT0 = fx.t.floatValue; fx.buyId = t.id
        Haptics.tap(ctx)
        // pièces qui tintent en arrivant (de plus en plus aigu), puis la carte se retourne
        scope.launch {
            delay((FLY_DUR * 0.9f * 1000f).toLong())
            for (k in 0 until 3) { Sfx.play("gz_coin", 0.55f, 0.95f + k * 0.14f); delay(80) }
            Sfx.play("gz_buy"); Celebration.burst(Party.MEDIUM)
            delay(250); com.goodbrainrot.app.audio.GardenSfx.preview(t.id)
            delay(1500); if (fx.buyId == t.id) fx.buyId = -1
        }
    }
    val equip: (GTool) -> Unit = { t ->
        if (stateOf(t) == ST_OWNED) {
            Settings.setGardenActiveTool(t.id); selected = t.id
            fx.equipId = t.id; fx.equipT0 = fx.t.floatValue
            Sfx.play("gz_tick"); Haptics.tap(ctx)
            com.goodbrainrot.app.audio.GardenSfx.preview(t.id)   // on entend l'outil pris en main
        }
    }
    // toucher une carte : on la regarde ET on entend l'outil (même s'il n'est pas encore acheté) ; re-toucher = réécouter
    val select: (GTool) -> Unit = { t ->
        if (selected != t.id) { selected = t.id; Sfx.play("gz_tick", 0.45f, 1.15f) }
        com.goodbrainrot.app.audio.GardenSfx.preview(t.id)
    }

    Box(Modifier.bleed().fillMaxSize().shedBackdrop(fx))
    Box(Modifier.fillMaxSize().onGloballyPositioned { fx.origin = it.positionInRoot() }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val land = maxWidth > maxHeight
            val ph = (maxHeight * 0.30f).coerceIn(206.dp, 262.dp)
            val sel = toolById(selected)
            Column(Modifier.fillMaxSize()) {
                Header(onBack, { shownCoins.value.toInt() }, fx, Modifier.fillMaxWidth().height(if (land) 54.dp else 58.dp))
                if (land) {
                    Row(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Preview(sel, stateOf(sel), art[sel.id], coins, fx, true, Modifier.weight(0.40f).fillMaxHeight(), buy, equip)
                        Tracks(manual, electric, coins, selected, art, fx, true, Modifier.weight(0.60f).fillMaxHeight(), { stateOf(it) }, select)
                    }
                } else {
                    Preview(sel, stateOf(sel), art[sel.id], coins, fx, false, Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(ph), buy, equip)
                    Spacer(Modifier.height(10.dp))
                    Tracks(manual, electric, coins, selected, art, fx, false, Modifier.fillMaxWidth().weight(1f).padding(horizontal = 12.dp), { stateOf(it) }, select)
                }
            }
        }
        FlyLayer(fx, art)
    }
}

// ---------------------------------------------------------------------------- fond : mur de la cabane

private fun Modifier.shedBackdrop(fx: WsFx): Modifier = drawWithCache {
    val w = size.width; val h = size.height; val dp = density
    val bmp = ImageBitmap(max(1, w.toInt()), max(1, h.toInt()))
    CanvasDrawScope().draw(this, layoutDirection, androidx.compose.ui.graphics.Canvas(bmp), size) {
        // planches verticales de cèdre, teintes alternées, veinure ondulée, nœuds, joints, clous
        val pw = 64f * dp
        val tones = intArrayOf(0xFFC98E57.toInt(), 0xFFBE834E.toInt(), 0xFFD09A63.toInt(), 0xFFC4895A.toInt())
        var x = -pw * 0.3f; var k = 0
        val grain = Path()
        while (x < w) {
            val base = Color(tones[k % tones.size])
            drawRect(Brush.verticalGradient(listOf(base.copy(red = base.red * 1.04f, green = base.green * 1.03f), base, base.copy(red = base.red * 0.86f, green = base.green * 0.84f, blue = base.blue * 0.84f)), 0f, h), Offset(x, 0f), Size(pw, h))
            // veinure
            for (g in 0 until 6) {
                grain.rewind()
                val gx = x + pw * (0.12f + g * 0.15f) + ((k * 7 + g * 3) % 5) * dp
                grain.moveTo(gx, 0f)
                var y = 0f
                while (y < h) { y += 26f * dp; grain.lineTo(gx + sin(y / (90f * dp) + k + g) * 3.5f * dp, y) }
                drawPath(grain, Color(0x1A3B1D08), style = Stroke(width = (0.8f + (g % 3) * 0.5f) * dp))
            }
            // nœud du bois
            if (k % 3 != 1) {
                val ky = h * (0.18f + ((k * 37) % 61) / 100f); val kx = x + pw * (0.3f + ((k * 13) % 40) / 100f)
                for (r in 0 until 4) drawOval(Color(0x223B1D08), Offset(kx - (5f + r * 4f) * dp, ky - (9f + r * 6f) * dp), Size((10f + r * 8f) * dp, (18f + r * 12f) * dp), style = Stroke(1.1f * dp))
                drawOval(Color(0x553B1D08), Offset(kx - 4f * dp, ky - 7f * dp), Size(8f * dp, 14f * dp))
            }
            // joint : ombre + reflet
            drawRect(Color(0x66301506), Offset(x + pw - 2.2f * dp, 0f), Size(2.2f * dp, h))
            drawRect(Color(0x33FFE9C9), Offset(x + pw, 0f), Size(1.2f * dp, h))
            // clous
            for (ny in floatArrayOf(0.07f, 0.52f, 0.95f)) {
                val c = Offset(x + pw * 0.5f, h * ny)
                drawCircle(Color(0x55301506), 3.4f * dp, c + Offset(0.6f * dp, 1.2f * dp)); drawCircle(Color(0xFF8C7A66), 3.0f * dp, c); drawCircle(Color(0xFFD9CDBF), 1.3f * dp, c - Offset(0.8f * dp, 0.8f * dp))
            }
            x += pw; k++
        }
        // lumière de la fenêtre (haut gauche) et vignette chaude
        drawRect(Brush.radialGradient(listOf(Color(0x55FFF3D6), Color(0x00FFF3D6)), Offset(w * 0.18f, h * 0.05f), max(w, h) * 0.75f))
        drawRect(Brush.radialGradient(listOf(Color(0x00000000), Color(0x00000000), Color(0x59240E02)), Offset(w * 0.5f, h * 0.45f), max(w, h) * 0.78f))
        // branche de cerisier qui entre par le coin haut droit
        blossomBranch(w, h, dp, min(w, h))
    }
    onDrawBehind {
        drawImage(bmp)
        wsPetals(fx, fx.t.floatValue, w, h, dp)
    }
}

private fun DrawScope.blossomBranch(w: Float, h: Float, dp: Float, m: Float) {
    val s = m / 400f
    val bx = w + 6f * dp; val by = 36f * s * 10f / 10f
    val branch = Path()
    branch.moveTo(bx, by + 20f * s); branch.cubicTo(bx - 60f * s, by + 30f * s, bx - 110f * s, by + 70f * s, bx - 170f * s, by + 64f * s)
    val twig = Path()
    twig.moveTo(bx - 80f * s, by + 42f * s); twig.cubicTo(bx - 100f * s, by + 8f * s, bx - 130f * s, by - 4f * s, bx - 150f * s, by - 2f * s)
    twig.moveTo(bx - 128f * s, by + 66f * s); twig.cubicTo(bx - 140f * s, by + 96f * s, bx - 160f * s, by + 110f * s, bx - 182f * s, by + 112f * s)
    drawPath(branch, Color(0x33000000), style = Stroke(9f * s, cap = StrokeCap.Round));
    drawPath(branch, Color(0xFF5A3524), style = Stroke(7f * s, cap = StrokeCap.Round))
    drawPath(twig, Color(0xFF5A3524), style = Stroke(3.6f * s, cap = StrokeCap.Round))
    val flowers = floatArrayOf(-30f, 22f, 1f, -62f, 40f, 0.8f, -96f, 52f, 1.1f, -150f, -2f, 0.9f, -118f, 10f, 0.75f, -172f, 62f, 1f, -182f, 112f, 0.85f, -146f, 96f, 0.7f, -48f, 8f, 0.6f)
    for (i in 0 until flowers.size / 3) {
        val fx0 = bx + flowers[i * 3] * s; val fy0 = by + flowers[i * 3 + 1] * s; val r = 11f * s * flowers[i * 3 + 2]
        for (p in 0 until 5) {
            val a = (p * 72f + i * 17f) * PI.toFloat() / 180f
            drawCircle(Color(0xFFF7B9CB), r * 0.62f, Offset(fx0 + cos(a) * r * 0.62f, fy0 + sin(a) * r * 0.62f))
        }
        drawCircle(Color(0xFFFFD9E3), r * 0.42f, Offset(fx0 - r * 0.1f, fy0 - r * 0.1f))
        drawCircle(Color(0xFFE0668A), r * 0.20f, Offset(fx0, fy0))
    }
}

private fun DrawScope.wsPetals(fx: WsFx, t: Float, w: Float, h: Float, dp: Float) {
    for (k in 0 until 8) {
        val sx = 0.55f + 0.06f * k; val sy = 0.03f + 0.09f * ((k * 5) % 7)
        val vx = -(8f + 4f * (k % 3)) * dp; val vy = (20f + 6f * (k % 4)) * dp
        val span = w + 60f * dp; val spanY = h + 60f * dp
        val x = ((sx * w + t * vx + sin(t * 0.8f + k) * 16f * dp) % span + span) % span - 30f * dp
        val y = ((sy * h + t * vy) % spanY + spanY) % spanY - 30f * dp
        val s = (5f + (k % 3) * 1.5f) * dp
        rotate(t * (30f + k * 11f) + k * 50f, Offset(x, y)) {
            val p = fx.p2; p.rewind()
            p.moveTo(x, y - s); p.quadraticTo(x + s * 0.95f, y - s * 0.2f, x, y + s); p.quadraticTo(x - s * 0.95f, y - s * 0.2f, x, y - s)
            drawPath(p, Color(0xFFF6B8C8), alpha = 0.9f)
        }
    }
}

// ---------------------------------------------------------------------------- en-tête

@Composable
private fun Header(onBack: () -> Unit, coins: () -> Int, fx: WsFx, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        BackButton(onBack = onBack)
        WsTitle(stringResource(R.string.gz_workshop), 28.sp, Modifier.weight(1f).padding(start = 2.dp, end = 10.dp))
        Row(Modifier.height(40.dp).onGloballyPositioned { val b = it.boundsInRoot(); fx.pill = Offset(b.left + b.height / 2f, b.center.y) }
            .drawBehind {
                val r = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(Color(0x33000000), Offset(0f, 2.5f * density), size, r)
                drawRoundRect(WS_PILL, Offset.Zero, size, r)
                drawRoundRect(Color(0x1FFFFFFF), Offset(3f * density, 2f * density), Size(size.width - 6f * density, size.height * 0.42f), CornerRadius(r.x * 0.6f, r.y * 0.6f))
                drawRoundRect(Color(0x66FFFFFF), Offset.Zero, size, r, style = Stroke(1.2f * density))
            }.padding(start = 6.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).drawBehind {
                // la pièce de la bourse saute quand une pièce s'envole
                val e = fx.t.floatValue - fx.buyT0
                val hop = if (e in 0f..0.6f) abs(sin(e * 18f)) * 3f * density * (1f - e / 0.6f) else 0f
                wsCoin(fx, size.width / 2f, size.height / 2f - hop, size.width * 0.45f)
            })
            Spacer(Modifier.width(6.dp))
            Text("${coins()}", color = WS_GOLD, fontFamily = WS_FONT, fontWeight = FontWeight.Black, fontSize = 19.sp, maxLines = 1)
        }
        Spacer(Modifier.width(12.dp))
    }
}

@Composable
private fun WsTitle(text: String, size: TextUnit, modifier: Modifier = Modifier) {
    val dens = LocalDensity.current.density
    var fs by remember(text, size) { mutableFloatStateOf(1f) }
    val base = TextStyle(fontFamily = WS_FONT, fontWeight = FontWeight.Black, fontSize = size * fs, letterSpacing = 0.5.sp)
    Box(modifier) {
        Text(text, maxLines = 1, softWrap = false, style = base.copy(color = Color(0xFF3A1E0C), drawStyle = Stroke(width = 7f * dens * fs, join = StrokeJoin.Round),
            shadow = Shadow(Color(0x55000000), Offset(0f, 3.5f * dens), 0f)))
        Text(text, maxLines = 1, softWrap = false, style = base.copy(brush = Brush.verticalGradient(listOf(Color(0xFFFFF4D6), Color(0xFFFFD98A), Color(0xFFF2A94A)))),
            onTextLayout = { if (it.didOverflowWidth && fs > 0.6f) fs *= 0.93f })
    }
}

/** Texte sur une ligne qui rétrécit au lieu d'être coupé. */
@Composable
private fun FitText(text: String, size: TextUnit, color: Color, weight: FontWeight = FontWeight.Bold, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start,
                    outline: Color? = null) {
    val dens = LocalDensity.current.density
    var fs by remember(text, size) { mutableFloatStateOf(1f) }
    val st = TextStyle(fontFamily = WS_FONT, fontWeight = weight, fontSize = size * fs, textAlign = align)
    Box(modifier) {
        if (outline != null) Text(text, maxLines = 1, softWrap = false, style = st.copy(color = outline, drawStyle = Stroke(width = 3.4f * dens * fs, join = StrokeJoin.Round)))
        Text(text, maxLines = 1, softWrap = false, style = st.copy(color = color), onTextLayout = { if (it.didOverflowWidth && fs > 0.55f) fs *= 0.92f })
    }
}

/** Texte sur [lines] lignes au plus, sans jamais couper un mot : la police rétrécit. */
@Composable
private fun WrapFitText(text: String, size: TextUnit, color: Color, weight: FontWeight, lines: Int, modifier: Modifier = Modifier, lineK: Float = 1.15f) {
    var fs by remember(text, size) { mutableFloatStateOf(1f) }
    Text(text, color = color, fontFamily = WS_FONT, fontWeight = weight, fontSize = size * fs, lineHeight = size * fs * lineK, maxLines = lines, overflow = TextOverflow.Clip, modifier = modifier,
        onTextLayout = { l ->
            var cut = l.hasVisualOverflow
            for (k in 0 until l.lineCount - 1) {
                val e = l.getLineEnd(k)
                if (e in 1 until text.length && !text[e - 1].isWhitespace() && !text[e].isWhitespace() && text[e - 1] != '-') cut = true
            }
            if (cut && fs > 0.6f) fs *= 0.93f
        })
}

// ---------------------------------------------------------------------------- fiche de l'outil choisi

@Composable
private fun Preview(t: GTool, st: Int, img: ImageBitmap?, coins: Int, fx: WsFx, land: Boolean, modifier: Modifier, onBuy: (GTool) -> Unit, onEquip: (GTool) -> Unit) {
    val dens = LocalDensity.current.density
    // changement d'outil : l'illustration arrive avec un petit rebond
    val pop = remember { Animatable(1f) }
    LaunchedEffect(t.id) { pop.snapTo(0.6f); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f)) }
    BoxWithConstraints(modifier.partyStage().paperCard(fx, 24.dp)) {
        // paysage assez haut : illustration au-dessus de la fiche ; sinon côte à côte
        val stacked = land && maxHeight >= 280.dp
        val image: @Composable (Modifier) -> Unit = { m ->
            Box(m.drawBehind {
                val c = Offset(size.width / 2f, size.height * 0.5f); val r = min(size.width, size.height) * 0.56f
                // projecteur : halo chaud, rayons qui tournent lentement, ombre au sol
                val glowCol = when (st) { ST_ACTIVE -> Color(0xFFFFE08A); ST_LOCKED -> Color(0xFFD9C6A8); else -> Color(0xFFFFF1C9) }
                drawCircle(Brush.radialGradient(listOf(glowCol, glowCol.copy(alpha = 0f)), c, r), r, c)
                if (t.id == SWORD_ID) {
                    // Épée de feu : flammes et braises derrière l'illustration ; gerbe de feu à l'achat / à la prise en main
                    val tt = fx.t.floatValue
                    val eq = if (fx.equipId == t.id) (tt - fx.equipT0) / 0.8f else -1f
                    val by = if (fx.buyId == t.id) (tt - fx.buyT0 - FLIP_AT - FLIP_DUR * 0.5f) / 0.9f else -1f
                    swordAura(fx, c, r * 0.78f, st != ST_LOCKED, if (eq in 0f..1f) eq else by)
                }
                if (st != ST_LOCKED) rotate(fx.t.floatValue * 8f, c) {
                    for (k in 0 until 10) {
                        val a = k * 36f * PI.toFloat() / 180f; val a2 = a + 0.16f
                        val p = fx.p; p.rewind(); p.moveTo(c.x, c.y)
                        p.lineTo(c.x + cos(a) * r, c.y + sin(a) * r); p.lineTo(c.x + cos(a2) * r, c.y + sin(a2) * r); p.close()
                        drawPath(p, Brush.radialGradient(listOf(Color(0x40FFFFFF), Color(0x00FFFFFF)), c, r))
                    }
                }
                drawOval(Color(0x2E3B1D08), Offset(c.x - r * 0.55f, size.height * 0.86f - r * 0.07f), Size(r * 1.1f, r * 0.16f))
            }, contentAlignment = Alignment.Center) {
                if (img != null) {
                    Image(img, contentDescription = stringResource(t.nameRes), contentScale = ContentScale.Fit,
                        colorFilter = if (st == ST_LOCKED) ColorFilter.tint(Color(0xFF4A3220), BlendMode.SrcIn) else null,
                        modifier = Modifier.fillMaxSize().padding(6.dp).graphicsLayer {
                            val tt = fx.t.floatValue
                            val eq = if (fx.equipId == t.id) tt - fx.equipT0 else 9f
                            val by = if (fx.buyId == t.id) tt - fx.buyT0 - FLIP_AT - FLIP_DUR * 0.5f else 9f
                            translationY = sin(tt * 1.7f) * 5f * dens
                            // prise en main : l'outil fait un tour sur lui-même
                            rotationZ = sin(tt * 1.13f) * 3f + (if (eq in 0f..0.7f) 360f * easeOutBackW(eq / 0.7f) else 0f)
                            val s = pop.value * (1f + 0.22f * bump(by / 0.55f) + 0.12f * bump(eq / 0.45f))
                            scaleX = s; scaleY = s
                            alpha = if (st == ST_LOCKED) 0.55f else 1f
                        })
                }
                if (st == ST_LOCKED) Box(Modifier.size(38.dp).drawBehind { padlock(size.width / 2f, size.height / 2f, size.width * 0.9f) })
            }
        }
        val info: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                TrackChip(t, fx)
                Spacer(Modifier.height(2.dp))
                WrapFitText(stringResource(t.nameRes), if (land) 22.sp else 21.sp, WS_INK, FontWeight.Black, 2, lineK = 1.05f)
                Spacer(Modifier.height(3.dp))
                WrapFitText(stringResource(descRes(t.id)), 13.sp, WS_INK.copy(alpha = 0.72f), FontWeight.Medium, if (stacked) 2 else 3)
                // paysage : fiche compacte sous l'illustration ; portrait : stats calées en bas
                if (stacked) Spacer(Modifier.height(10.dp)) else Spacer(Modifier.weight(1f))
                StatBar(stringResource(R.string.gz_ws_width), statWidth(t), false, fx)
                Spacer(Modifier.height(5.dp))
                StatBar(stringResource(R.string.gz_ws_power), statPower(t), t.power >= 9f, fx)
                Spacer(Modifier.height(9.dp))
                ActionButton(t, st, coins, fx, onBuy, onEquip)
            }
        }
        if (stacked) Column(Modifier.fillMaxSize().padding(14.dp)) {
            image(Modifier.fillMaxWidth().weight(1f))
            info(Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxSize().padding(start = 8.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
            image(Modifier.weight(0.43f).fillMaxHeight())
            Spacer(Modifier.width(8.dp))
            info(Modifier.weight(0.57f).fillMaxHeight())
        }
    }
}

/** Fiche de papier épinglée au mur : ombre, papier crème, deux bouts de ruban adhésif rose. */
private fun Modifier.paperCard(fx: WsFx, radius: Dp): Modifier = drawBehind {
    val r = CornerRadius(radius.toPx(), radius.toPx()); val dp = density
    drawRoundRect(Color(0x55240E02), Offset(0f, 5f * dp), size, r)
    drawRoundRect(Brush.verticalGradient(listOf(WS_PAPER, WS_PAPER2)), Offset.Zero, size, r)
    drawRoundRect(Color(0x26A5733F), Offset(4f * dp, 4f * dp), Size(size.width - 8f * dp, size.height - 8f * dp), CornerRadius(r.x * 0.8f, r.y * 0.8f), style = Stroke(1.2f * dp))
    for (side in 0..1) {
        val cx = if (side == 0) 26f * dp else size.width - 26f * dp
        rotate(if (side == 0) -32f else 32f, Offset(cx, 2f * dp)) {
            drawRect(Color(0xB3F4A6BE), Offset(cx - 24f * dp, -6f * dp), Size(48f * dp, 15f * dp))
            drawRect(Color(0x33FFFFFF), Offset(cx - 24f * dp, -6f * dp), Size(48f * dp, 4f * dp))
        }
    }
}

@Composable
private fun TrackChip(t: GTool, fx: WsFx) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(16.dp).drawBehind {
            val c = size.width / 2f
            if (t.electric) wsBolt(fx, c, c, size.width, Color(0xFFF2A21B)) else { drawCircle(Color(0xFF3FA45B), c * 0.5f, Offset(c, c)); drawCircle(Color(0xFF3FA45B), c * 0.95f, Offset(c, c), style = Stroke(c * 0.22f)) }
        })
        Spacer(Modifier.width(4.dp))
        // le libellé rétrécit au besoin : les crans du palier restent toujours entiers (paysage, 360 dp)
        FitText(stringResource(if (t.electric) R.string.gz_electric else R.string.gz_manual).uppercase(), 11.sp, Color(0xFF8A5A2E), FontWeight.Bold,
            Modifier.weight(1f, fill = false))
        Spacer(Modifier.width(6.dp))
        // palier : un cran par outil de la filière (six, sept avec l'Épée de feu)
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (k in 0 until trackSize(t.electric)) Box(Modifier.size(width = 7.dp, height = 7.dp).drawBehind {
                drawCircle(if (k <= t.tier) (if (k == 6) Color(0xFFE2541B) else Color(0xFFE39A16)) else Color(0x33000000), size.width / 2f)
            })
        }
    }
}

@Composable
private fun StatBar(label: String, v: Float, isMax: Boolean, fx: WsFx) {
    val shown = remember { Animatable(v) }
    LaunchedEffect(v) { shown.animateTo(v, spring(dampingRatio = 0.6f, stiffness = 260f)) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        FitText(label, 11.5.sp, WS_INK.copy(alpha = 0.78f), FontWeight.Bold, Modifier.width(74.dp))
        Box(Modifier.weight(1f).height(12.dp).drawBehind {
            val n = 10; val gap = 2.2f * density; val sw = (size.width - gap * (n - 1)) / n
            val f = shown.value * n
            for (i in 0 until n) {
                val x = i * (sw + gap)
                val cr = CornerRadius(3f * density, 3f * density)
                drawRoundRect(Color(0x22000000), Offset(x, 0f), Size(sw, size.height), cr)
                val fill = (f - i).coerceIn(0f, 1f)
                if (fill > 0f) {
                    val c0 = if (isMax) Color(0xFFFF7A2B) else Color(0xFF7CD65A); val c1 = if (isMax) Color(0xFFFFD23F) else Color(0xFF3FA548)
                    drawRoundRect(Brush.verticalGradient(listOf(c1, c0), 0f, size.height), Offset(x, 0f), Size(sw * fill, size.height), cr)
                    drawRoundRect(Color(0x55FFFFFF), Offset(x + 1.5f * density, 1.5f * density), Size(max(0f, sw * fill - 3f * density), size.height * 0.3f), cr)
                }
            }
            if (isMax) {
                // outil ultime : une lueur passe sur la jauge
                val ph = (fx.t.floatValue * 0.8f) % 1.6f
                drawRect(Brush.horizontalGradient(listOf(Color(0x00FFFFFF), Color(0xAAFFFFFF), Color(0x00FFFFFF)), size.width * (ph - 0.3f), size.width * ph), Offset.Zero, size)
            }
        })
        if (isMax) { Spacer(Modifier.width(5.dp)); Text("MAX", color = Color(0xFFE2541B), fontFamily = WS_FONT, fontWeight = FontWeight.Black, fontSize = 11.sp, maxLines = 1) }
    }
}

@Composable
private fun ActionButton(t: GTool, st: Int, coins: Int, fx: WsFx, onBuy: (GTool) -> Unit, onEquip: (GTool) -> Unit) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val dens = LocalDensity.current.density
    val can = coins >= t.cost
    val (top, bot, lip) = when {
        st == ST_ACTIVE -> Triple(Color(0xFF6BDB7C), Color(0xFF2E9E4A), Color(0xFF1E6B33))
        st == ST_OWNED -> Triple(Color(0xFF6BDB7C), Color(0xFF2E9E4A), Color(0xFF1E6B33))
        st == ST_NEXT && can -> Triple(Color(0xFFFFD45A), Color(0xFFF08A12), Color(0xFF9C4E05))
        st == ST_NEXT -> Triple(Color(0xFFB9B2A6), Color(0xFF8F877B), Color(0xFF5E574D))
        else -> Triple(Color(0xFFB98552), Color(0xFF8A5528), Color(0xFF4E2C12))
    }
    val fill = remember(top, bot) { Brush.verticalGradient(listOf(top, bot)) }
    val prev = TOOLS.firstOrNull { it.electric == t.electric && it.tier == t.tier - 1 }
    Row(Modifier.fillMaxWidth().height(48.dp).partyKeep()
        .semantics { role = Role.Button }
        .graphicsLayer {
            val e = fx.t.floatValue - fx.shakeT0
            translationX = if (e in 0f..0.45f) sin(e * 55f) * 7f * dens * (1f - e / 0.45f) else 0f
            val s = press.value * (if (st == ST_NEXT && can) 1f + 0.025f * sin(fx.t.floatValue * 5f) else 1f)
            scaleX = s; scaleY = s
        }
        .drawBehind {
            val r = CornerRadius(size.height / 2f, size.height / 2f)
            drawRoundRect(lip, Offset(0f, 4f * density), size, r)
            drawRoundRect(fill, Offset.Zero, size, r)
            drawRoundRect(Color(0x40FFFFFF), Offset(6f * density, 3f * density), Size(size.width - 12f * density, size.height * 0.4f), CornerRadius(r.x * 0.7f, r.y * 0.7f))
            if (st == ST_ACTIVE) drawRoundRect(Color(0xFFFFE08A), Offset.Zero, size, r, style = Stroke(2.4f * density))
            else drawRoundRect(Color(0xBBFFFFFF), Offset.Zero, size, r, style = Stroke(1.5f * density))
            if (st == ST_NEXT && can) {
                // reflet qui balaie le bouton
                val ph = (fx.t.floatValue * 0.55f) % 1.4f
                drawRoundRect(Brush.horizontalGradient(listOf(Color(0x00FFFFFF), Color(0x88FFFFFF), Color(0x00FFFFFF)), size.width * (ph - 0.25f), size.width * ph), Offset.Zero, size, r)
            }
        }
        .pointerInput(st, t.id, can) {
            detectTapGestures(
                onPress = { if (st != ST_ACTIVE) { scope.launch { press.animateTo(0.93f, spring(stiffness = 1200f)) }; tryAwaitRelease(); scope.launch { press.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f)) } } },
                onTap = {
                    when (st) {
                        ST_OWNED -> onEquip(t)
                        ST_NEXT -> onBuy(t)
                        ST_LOCKED -> { fx.shakeT0 = fx.t.floatValue; Sfx.play("gz_error") }
                        else -> {}
                    }
                })
        }
        .padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        when (st) {
            ST_ACTIVE -> { Box(Modifier.size(22.dp).drawBehind { check(size.width / 2f, size.height / 2f, size.width * 0.5f, Color.White, WS_GREEN_D) }); Spacer(Modifier.width(7.dp))
                FitText(stringResource(R.string.gz_equipped), 17.sp, Color.White, FontWeight.Black, outline = Color(0x66000000)) }
            ST_OWNED -> FitText(stringResource(R.string.gz_equip), 17.sp, Color.White, FontWeight.Black, outline = Color(0x66000000))
            ST_NEXT -> {
                FitText(stringResource(if (can) R.string.gz_buy else R.string.gz_ws_missing), 16.sp, Color.White, FontWeight.Black, Modifier.weight(1f, fill = false), outline = Color(0x66000000))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.size(22.dp).drawBehind { wsCoin(fx, size.width / 2f, size.height / 2f, size.width * 0.46f) })
                Spacer(Modifier.width(4.dp))
                FitText("${if (can) t.cost else t.cost - coins}", 17.sp, Color.White, FontWeight.Black, outline = Color(0x66000000))
            }
            else -> {
                Box(Modifier.size(20.dp).drawBehind { padlock(size.width / 2f, size.height / 2f, size.width) })
                Spacer(Modifier.width(7.dp))
                WrapFitText(stringResource(R.string.gz_ws_first, prev?.let { stringResource(it.nameRes) } ?: ""), 14.sp, Color.White, FontWeight.Bold, 2, Modifier.weight(1f, fill = false))
            }
        }
    }
}

// ---------------------------------------------------------------------------- filières et cartes

@Composable
private fun Tracks(manual: Int, electric: Int, coins: Int, selected: Int, art: Map<Int, ImageBitmap?>, fx: WsFx,
                   land: Boolean, modifier: Modifier, stateOf: (GTool) -> Int, onSelect: (GTool) -> Unit) {
    BoxWithConstraints(modifier) {
        val gap = 8.dp; val head = 34.dp
        // paysage : une rangée de six cartes par filière si elles restent assez grandes, sinon deux rangées de trois (on fait défiler)
        val w6 = (maxWidth - gap * 5) / 6
        val h6 = (maxHeight - head * 2 - 14.dp - 8.dp) / 2
        val cols = if (land && w6 >= 70.dp && h6 >= 70.dp) 6 else 3
        val cw = (maxWidth - gap * (cols - 1)) / cols
        val ch = if (cols == 6) min(h6.value, cw.value * 1.05f).dp else (cw * 0.92f).coerceAtMost(150.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            for (el in listOf(false, true)) {
                val owned = if (el) electric else manual
                TrackHeader(el, owned, art, Modifier.fillMaxWidth().height(head))
                val list = TOOLS.filter { it.electric == el }
                for (row in 0 until 6 / cols) {
                    Row(Modifier.fillMaxWidth().padding(top = gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (c in 0 until cols) {
                            val t = list[row * cols + c]
                            ToolCard(t, stateOf(t), selected == t.id, coins >= t.cost, art[t.id], fx, Modifier.width(cw).height(ch)) { onSelect(t) }
                        }
                    }
                }
                // au-delà du sixième palier : carte LÉGENDAIRE sur toute la largeur (Épée de feu)
                for (i in 6 until list.size) {
                    val t = list[i]
                    ToolCard(t, stateOf(t), selected == t.id, coins >= t.cost, art[t.id], fx,
                        Modifier.padding(top = gap + 4.dp).fillMaxWidth().height(if (cols == 6) ch else (ch * 0.92f).coerceAtLeast(104.dp)), legend = true) { onSelect(t) }
                }
                Spacer(Modifier.height(if (el) 12.dp else 14.dp))
            }
        }
    }
}

@Composable
private fun TrackHeader(electric: Boolean, owned: Int, art: Map<Int, ImageBitmap?>, modifier: Modifier) {
    Row(modifier.drawBehind {
        // planchette de bois sombre clouée
        val r = CornerRadius(10f * density, 10f * density)
        drawRoundRect(Color(0x55240E02), Offset(0f, 3f * density), size, r)
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8C5A30), Color(0xFF6B4020))), Offset.Zero, size, r)
        for (k in 1..2) drawLine(Color(0x22000000), Offset(12f * density, size.height * (0.33f * k)), Offset(size.width - 12f * density, size.height * (0.33f * k) + (k - 1.5f) * 2f * density), strokeWidth = 1.1f * density)
        drawRoundRect(Color(0x33FFE6C4), Offset.Zero, size, r, style = Stroke(1.2f * density))
        for (x in floatArrayOf(8f * density, size.width - 8f * density)) { drawCircle(Color(0xFF3A2414), 2.6f * density, Offset(x, size.height / 2f)); drawCircle(Color(0xFFC9B8A2), 1.1f * density, Offset(x - 0.6f * density, size.height / 2f - 0.6f * density)) }
    }.padding(start = 16.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        val icon = art[if (electric) 14 else 2]
        if (icon != null) Image(icon, null, Modifier.size(26.dp))
        Spacer(Modifier.width(6.dp))
        FitText(stringResource(if (electric) R.string.gz_electric else R.string.gz_manual), 16.sp, Color(0xFFFFF1D9), FontWeight.Black, Modifier.weight(1f), outline = Color(0x88000000))
        Spacer(Modifier.width(8.dp))
        Text("${owned + 1}/${trackSize(electric)}", color = WS_GOLD, fontFamily = WS_FONT, fontWeight = FontWeight.Black, fontSize = 15.sp, maxLines = 1)
    }
}

private val DESAT = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.35f) })
private val SILHOUETTE = ColorFilter.tint(Color(0xFF3B2414), BlendMode.SrcIn)

@Composable
private fun ToolCard(t: GTool, st: Int, selected: Boolean, can: Boolean, img: ImageBitmap?, fx: WsFx, modifier: Modifier, legend: Boolean = false, onTap: () -> Unit) {
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val dens = LocalDensity.current.density
    // carte retournée pendant l'achat : avant la moitié du retournement, elle montre encore la silhouette
    val hidden by remember(t.id) { derivedStateOf { fx.buyId == t.id && fx.t.floatValue < fx.buyT0 + FLIP_AT + FLIP_DUR * 0.5f } }
    val shownSt = if (hidden) ST_LOCKED else st
    val name = stringResource(t.nameRes)
    Box(modifier
        .onGloballyPositioned { fx.cards[t.id] = it.boundsInRoot() }
        .semantics { contentDescription = name; role = Role.Button }
        .graphicsLayer {
            val tt = fx.t.floatValue
            cameraDistance = 14f * dens
            // retournement (achat)
            if (fx.buyId == t.id) {
                val p = ((tt - fx.buyT0 - FLIP_AT) / FLIP_DUR).coerceIn(0f, 1f)
                rotationY = if (p <= 0f) 0f else if (p < 0.5f) p * 2f * 90f else -90f + (p - 0.5f) * 2f * 90f
            } else rotationY = 0f
            val eq = if (fx.equipId == t.id) tt - fx.equipT0 else 9f
            val by = if (fx.buyId == t.id) tt - fx.buyT0 - FLIP_AT - FLIP_DUR else 9f
            val bob = if (st == ST_NEXT && can) sin(tt * 3.2f + t.tier) * 2.5f else 0f
            rotationZ = bob
            val s = press.value * (if (selected) 1.04f else 1f) * (1f + 0.14f * bump(eq / 0.5f) + 0.12f * bump(by / 0.5f))
            scaleX = s; scaleY = s
        }
        .pointerInput(t.id) {
            detectTapGestures(
                onPress = { scope.launch { press.animateTo(0.92f, spring(stiffness = 1400f)) }; tryAwaitRelease(); scope.launch { press.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 600f)) } },
                onTap = { onTap() })
        }
        .drawBehind { if (legend) legendBack(fx, shownSt, selected, can, t) else cardBack(fx, shownSt, selected, can, t) }
    ) {
        if (img != null) {
            Image(img, contentDescription = null, contentScale = ContentScale.Fit,
                colorFilter = when (shownSt) { ST_LOCKED -> SILHOUETTE; ST_NEXT -> if (can) null else DESAT; else -> null },
                modifier = Modifier.fillMaxSize().padding(start = 9.dp, end = 9.dp, top = 13.dp, bottom = if (shownSt == ST_OWNED) 9.dp else 22.dp).graphicsLayer {
                    alpha = if (shownSt == ST_LOCKED) 0.42f else 1f
                    val tt = fx.t.floatValue
                    if (shownSt == ST_ACTIVE) { translationY = sin(tt * 2.2f + t.tier) * 2f * dens }
                })
        }
        // numéro du palier (carte légendaire : suivi de « LÉGENDAIRE »)
        if (legend) Row(Modifier.align(Alignment.TopStart).padding(start = 12.dp, top = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${t.tier + 1}", color = if (shownSt == ST_LOCKED) Color(0xAAFFE2B8) else Color(0xFFFFD27A), fontFamily = WS_FONT, fontWeight = FontWeight.Black, fontSize = 13.sp)
            Spacer(Modifier.width(6.dp))
            FitText(stringResource(R.string.gz_ws_legend), 11.sp, if (shownSt == ST_LOCKED) Color(0xFFFFD7A0) else Color(0xFFFFF3D6), FontWeight.Black,
                outline = if (shownSt == ST_LOCKED) Color(0x88000000) else Color(0xFFB2350F))
        } else Text("${t.tier + 1}", color = if (shownSt == ST_LOCKED) Color(0x88FFF1D9) else Color(0xFF8A5A2E), fontFamily = WS_FONT, fontWeight = FontWeight.Black, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 9.dp, top = 5.dp))
        when (shownSt) {
            ST_ACTIVE -> Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp, start = 6.dp, end = 6.dp).drawBehind {
                val r = CornerRadius(size.height / 2f, size.height / 2f)
                drawRoundRect(WS_GREEN_D, Offset(0f, 2f * density), size, r); drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF6BDB7C), WS_GREEN)), Offset.Zero, size, r)
            }.padding(horizontal = 8.dp, vertical = 2.dp)) {
                FitText(stringResource(R.string.gz_equipped), 11.sp, Color.White, FontWeight.Black, outline = Color(0x55000000))
            }
            ST_OWNED -> Box(Modifier.align(Alignment.BottomEnd).padding(6.dp).size(20.dp).drawBehind { check(size.width / 2f, size.height / 2f, size.width * 0.5f, Color.White, WS_GREEN) })
            else -> {
                PriceTag(t.cost, shownSt == ST_NEXT && can, fx, Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp))
                if (shownSt == ST_LOCKED) Box(Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 7.dp).size(18.dp).drawBehind { padlock(size.width / 2f, size.height / 2f, size.width) })
            }
        }
    }
}

/** Fond d'une carte : papier (ou carton sombre si verrouillée), clou doré, cadre en main qui luit, contour de sélection, halo « abordable ». */
private fun DrawScope.cardBack(fx: WsFx, st: Int, selected: Boolean, can: Boolean, t: GTool) {
    val dp = density; val r = CornerRadius(16f * dp, 16f * dp)
    val tt = fx.t.floatValue
    if (st == ST_ACTIVE) {
        // lueur dorée qui palpite autour de la carte en main
        val a = 0.55f + 0.25f * sin(tt * 3.4f)
        for (k in 3 downTo 1) drawRoundRect(Color(0xFFFFC93C).copy(alpha = a * 0.16f), Offset(-k * 3f * dp, -k * 3f * dp), Size(size.width + k * 6f * dp, size.height + k * 6f * dp), CornerRadius(r.x + k * 3f * dp, r.y + k * 3f * dp))
    } else if (st == ST_NEXT && can) {
        val a = 0.45f + 0.35f * sin(tt * 4f)
        drawRoundRect(Color(0xFFFFF1A8).copy(alpha = a * 0.5f), Offset(-4f * dp, -4f * dp), Size(size.width + 8f * dp, size.height + 8f * dp), CornerRadius(r.x + 4f * dp, r.y + 4f * dp))
    }
    drawRoundRect(Color(0x55240E02), Offset(0f, 3.5f * dp), size, r)
    when (st) {
        ST_LOCKED -> drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFB08559), Color(0xFF94683F))), Offset.Zero, size, r)
        ST_ACTIVE -> drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFF9E4), Color(0xFFFFE7A6))), Offset.Zero, size, r)
        else -> drawRoundRect(Brush.verticalGradient(listOf(WS_PAPER, WS_PAPER2)), Offset.Zero, size, r)
    }
    // reflet doux en haut
    drawRoundRect(Color(0x33FFFFFF), Offset(3f * dp, 3f * dp), Size(size.width - 6f * dp, size.height * 0.35f), CornerRadius(r.x * 0.8f, r.y * 0.8f))
    when {
        st == ST_ACTIVE -> {
            drawRoundRect(Brush.sweepGradient(listOf(Color(0xFFFFE27A), Color(0xFFE59A1E), Color(0xFFFFF4C2), Color(0xFFE59A1E), Color(0xFFFFE27A)), Offset(size.width / 2f, size.height / 2f)),
                Offset(1.5f * dp, 1.5f * dp), Size(size.width - 3f * dp, size.height - 3f * dp), r, style = Stroke(3.2f * dp))
        }
        selected -> drawRoundRect(Color.White, Offset(1.5f * dp, 1.5f * dp), Size(size.width - 3f * dp, size.height - 3f * dp), r, style = Stroke(3f * dp))
        st == ST_NEXT && can -> {
            // pointillés dorés qui tournent
            val ph = (tt * 26f * dp) % (14f * dp)
            drawRoundRect(Color(0xFFE59A1E), Offset(2f * dp, 2f * dp), Size(size.width - 4f * dp, size.height - 4f * dp), r,
                style = Stroke(2.2f * dp, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f * dp, 6f * dp), ph)))
        }
        else -> drawRoundRect(Color(0x33A5733F), Offset(1f * dp, 1f * dp), Size(size.width - 2f * dp, size.height - 2f * dp), r, style = Stroke(1.2f * dp))
    }
    // le clou qui tient la carte au mur
    val nc = Offset(size.width / 2f, 7f * dp)
    drawCircle(Color(0x55240E02), 4.4f * dp, nc + Offset(0.5f * dp, 1.2f * dp))
    drawCircle(Color(0xFFB8862E), 4f * dp, nc); drawCircle(Color(0xFFF2CF7A), 2.2f * dp, nc - Offset(0.8f * dp, 0.8f * dp))
    // éclat qui balaie la carte juste après l'achat
    if (fx.buyId == t.id) {
        val e = tt - fx.buyT0 - FLIP_AT - FLIP_DUR
        if (e in 0f..0.6f) {
            val x = -size.width * 0.4f + (size.width * 1.8f) * (e / 0.6f)
            drawRoundRect(Brush.linearGradient(listOf(Color(0x00FFFFFF), Color(0xCCFFFFFF), Color(0x00FFFFFF)), Offset(x - 30f * dp, 0f), Offset(x + 30f * dp, size.height)), Offset.Zero, size, r)
        }
    }
}

/** Langue de flamme dessinée (base en ([cx], [by]), hauteur [h], demi-largeur [w], pointe déportée de [sway]). */
private fun DrawScope.flameTongue(p: Path, cx: Float, by: Float, h: Float, w: Float, sway: Float, a: Float, hot: Boolean = true) {
    if (a <= 0.01f || h < 1f) return
    p.rewind()
    p.moveTo(cx, by)
    p.cubicTo(cx - w * 1.05f, by - h * 0.10f, cx - w * 0.85f, by - h * 0.55f, cx + sway, by - h)
    p.cubicTo(cx + w * 0.30f + sway * 0.4f, by - h * 0.62f, cx + w * 1.05f, by - h * 0.30f, cx, by)
    p.close()
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFFFF3D12).copy(alpha = 0f), Color(0xFFFF6A1A), if (hot) Color(0xFFFFC23A) else Color(0xFFFF9A2E)), by - h, by), alpha = a)
    if (hot) {
        p.rewind()
        val h2 = h * 0.52f; val w2 = w * 0.48f
        p.moveTo(cx, by); p.cubicTo(cx - w2, by - h2 * 0.2f, cx - w2 * 0.6f, by - h2 * 0.6f, cx + sway * 0.5f, by - h2)
        p.cubicTo(cx + w2 * 0.6f, by - h2 * 0.6f, cx + w2, by - h2 * 0.2f, cx, by); p.close()
        drawPath(p, Brush.verticalGradient(listOf(Color(0x00FFF2B0), Color(0xFFFFF4C8)), by - h2, by), alpha = a * 0.9f)
    }
}

/** Braises qui montent en tournoyant dans la zone [w] x [h] (en boucle, sans état). */
private fun DrawScope.embersUp(t: Float, w: Float, h: Float, n: Int, dp: Float, a: Float, seed: Int = 0) {
    for (k in 0 until n) {
        val ph = ((t * (0.32f + 0.05f * ((k * 7 + seed) % 5)) + k * 0.6180339f) % 1f)
        val x = w * ((k * 0.3819660f + seed * 0.17f) % 1f) + sin(t * 2.3f + k) * 9f * dp
        val y = h * (1.02f - ph * 1.05f)
        val r = (1.4f + (k % 3) * 0.7f) * dp * (1f - ph * 0.6f)
        val c = if (k % 3 == 0) Color(0xFFFFE08A) else Color(0xFFFF8A2A)
        drawCircle(c.copy(alpha = 0.28f * a * (1f - ph)), r * 3.2f, Offset(x, y))
        drawCircle(c.copy(alpha = a * (1f - ph * ph)), r, Offset(x, y))
    }
}

/**
 * Fond de la carte LÉGENDAIRE (Épée de feu) : carton brûlé sombre et chaud, rideau de flammes en bas qui danse,
 * braises qui montent, liseré de feu qui palpite. Verrouillée : mêmes flammes, éteintes en braises rouges.
 */
private fun DrawScope.legendBack(fx: WsFx, st: Int, selected: Boolean, can: Boolean, t: GTool) {
    val dp = density; val r = CornerRadius(18f * dp, 18f * dp)
    val tt = fx.t.floatValue
    val lit = st != ST_LOCKED
    val beat = 0.55f + 0.25f * sin(tt * 3.1f) + 0.12f * sin(tt * 7.3f)
    // halo de feu autour de la carte
    for (k in 3 downTo 1) drawRoundRect((if (lit) Color(0xFFFF6A1A) else Color(0xFF9C2A0E)).copy(alpha = beat * (if (lit) 0.17f else 0.08f)),
        Offset(-k * 3.5f * dp, -k * 3.5f * dp), Size(size.width + k * 7f * dp, size.height + k * 7f * dp), CornerRadius(r.x + k * 3.5f * dp, r.y + k * 3.5f * dp))
    drawRoundRect(Color(0x66240E02), Offset(0f, 4f * dp), size, r)
    drawRoundRect(Brush.verticalGradient(if (lit) listOf(Color(0xFF5A1A0C), Color(0xFF8E2A10), Color(0xFFC2471A)) else listOf(Color(0xFF3A1E14), Color(0xFF4E2416), Color(0xFF642B16))), Offset.Zero, size, r)
    // lueur au centre (derrière l'épée)
    drawRoundRect(Brush.radialGradient(listOf(Color(0xFFFFB347).copy(alpha = if (lit) 0.55f * beat + 0.2f else 0.10f), Color(0x00FFB347)),
        Offset(size.width / 2f, size.height * 0.62f), size.height * 0.95f), Offset.Zero, size, r)
    // rideau de flammes en bas
    clipRoundRect(r) {
        val n = (size.width / (26f * dp)).toInt().coerceIn(6, 26)
        for (k in 0 until n) {
            val x = (k + 0.5f) * size.width / n + sin(tt * 1.7f + k) * 3f * dp
            val hh = size.height * (0.26f + 0.14f * ((k * 37) % 10) / 10f) * (0.82f + 0.18f * sin(tt * (6.5f + (k % 4)) + k * 1.9f))
            flameTongue(fx.p2, x, size.height + 4f * dp, hh, size.width / n * 0.62f, sin(tt * 4.1f + k * 2.3f) * 5f * dp, if (lit) 0.80f else 0.30f, hot = lit)
        }
        embersUp(tt, size.width, size.height, if (lit) 14 else 6, dp, if (lit) 0.95f else 0.5f, seed = 3)
    }
    // liseré : flamme qui court autour du bord (sélection = blanc, en main = or)
    val edge = when {
        st == ST_ACTIVE -> Brush.sweepGradient(listOf(Color(0xFFFFE27A), Color(0xFFE59A1E), Color(0xFFFFF4C2), Color(0xFFE59A1E), Color(0xFFFFE27A)), Offset(size.width / 2f, size.height / 2f))
        selected -> Brush.linearGradient(listOf(Color.White, Color.White))
        else -> Brush.sweepGradient(listOf(Color(0xFFFF7A1E), Color(0xFFFFD45A), Color(0xFFFF3D12), Color(0xFFFFB347), Color(0xFFFF7A1E)), Offset(size.width / 2f, size.height / 2f))
    }
    drawRoundRect(edge, Offset(1.5f * dp, 1.5f * dp), Size(size.width - 3f * dp, size.height - 3f * dp), r, style = Stroke((if (st == ST_ACTIVE || selected) 3.4f else 2.4f) * dp), alpha = if (lit) 1f else 0.45f)
    if (st == ST_NEXT && can) {
        val ph = (tt * 26f * dp) % (14f * dp)
        drawRoundRect(Color(0xFFFFE08A), Offset(4.5f * dp, 4.5f * dp), Size(size.width - 9f * dp, size.height - 9f * dp), CornerRadius(r.x * 0.8f, r.y * 0.8f),
            style = Stroke(1.8f * dp, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f * dp, 6f * dp), ph)))
    }
    // clou doré
    val nc = Offset(size.width / 2f, 7f * dp)
    drawCircle(Color(0x55240E02), 4.4f * dp, nc + Offset(0.5f * dp, 1.2f * dp))
    drawCircle(Color(0xFFB8862E), 4f * dp, nc); drawCircle(Color(0xFFF2CF7A), 2.2f * dp, nc - Offset(0.8f * dp, 0.8f * dp))
    if (fx.buyId == t.id) {
        val e = tt - fx.buyT0 - FLIP_AT - FLIP_DUR
        if (e in 0f..0.6f) {
            val x = -size.width * 0.4f + (size.width * 1.8f) * (e / 0.6f)
            drawRoundRect(Brush.linearGradient(listOf(Color(0x00FFFFFF), Color(0xCCFFF1C9), Color(0x00FFFFFF)), Offset(x - 30f * dp, 0f), Offset(x + 30f * dp, size.height)), Offset.Zero, size, r)
        }
    }
}

private inline fun DrawScope.clipRoundRect(r: CornerRadius, block: DrawScope.() -> Unit) {
    val p = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(0f, 0f, size.width, size.height, r)) }
    drawContext.canvas.save(); drawContext.canvas.clipPath(p); block(); drawContext.canvas.restore()
}

/**
 * Aura de l'Épée de feu derrière son illustration (fiche de l'atelier) : couronne de flammes qui dansent sous l'épée,
 * braises ; à l'achat ou à la prise en main ([flare] 0..1, sinon < 0), une gerbe : anneau de feu qui s'ouvre, éclat chaud.
 */
private fun DrawScope.swordAura(fx: WsFx, c: Offset, r: Float, lit: Boolean, flare: Float) {
    val tt = fx.t.floatValue; val dp = density
    if (!lit) return
    drawCircle(Brush.radialGradient(listOf(Color(0xAAFF8A2A), Color(0x55FF5A12), Color(0x00FF3D00)), c, r * 1.05f), r * 1.05f, c)
    val n = 9
    for (k in 0 until n) {
        val f = k / (n - 1f)
        val x = c.x + (f - 0.5f) * r * 1.35f
        val hh = r * (0.55f + 0.35f * sin(f * PI.toFloat())) * (0.80f + 0.2f * sin(tt * (7f + k % 3) + k * 2.1f))
        flameTongue(fx.p2, x, c.y + r * 0.62f, hh, r * 0.16f, sin(tt * 4f + k * 1.7f) * 5f * dp, 0.55f)
    }
    translate(c.x - r, c.y - r) { embersUp(tt, r * 2f, r * 1.7f, 12, dp, 0.9f, seed = 1) }
    if (flare in 0f..1f) {
        val e = flare
        val rr = r * (0.35f + 1.1f * e)
        drawCircle(Color(0xFFFFE08A).copy(alpha = (1f - e) * 0.55f), rr * 0.55f, c)
        drawCircle(Color(0xFFFF7A1E).copy(alpha = (1f - e) * 0.9f), rr, c, style = Stroke((10f - 7f * e) * dp))
        for (k in 0 until 16) {
            val a = k * TAU_W / 16f + 0.2f
            val d0 = rr * 0.75f; val d1 = rr * (1.05f + 0.15f * (k % 3))
            drawLine(Color(0xFFFFC23A).copy(alpha = (1f - e)), Offset(c.x + cos(a) * d0, c.y + sin(a) * d0), Offset(c.x + cos(a) * d1, c.y + sin(a) * d1), strokeWidth = 3f * dp, cap = StrokeCap.Round)
        }
    }
}
private const val TAU_W = 6.2831855f

@Composable
private fun PriceTag(cost: Int, hot: Boolean, fx: WsFx, modifier: Modifier) {
    Row(modifier.height(19.dp).drawBehind {
        // étiquette en bois : bout taillé en pointe à gauche avec son œillet
        val h = size.height; val w = size.width; val dp = density
        val p = Path(); p.moveTo(0f, h / 2f); p.lineTo(h * 0.45f, 0f); p.lineTo(w - 4f * dp, 0f); p.quadraticTo(w, 0f, w, 4f * dp); p.lineTo(w, h - 4f * dp); p.quadraticTo(w, h, w - 4f * dp, h); p.lineTo(h * 0.45f, h); p.close()
        translate(0f, 1.6f * dp) { drawPath(p, Color(0x66240E02)) }
        drawPath(p, Brush.verticalGradient(if (hot) listOf(Color(0xFFFFD98A), Color(0xFFE8A64A)) else listOf(Color(0xFFE2B37A), Color(0xFFC08A52))))
        drawPath(p, Color(0x66402008), style = Stroke(1f * dp))
        drawCircle(Color(0xFF5A3520), 2f * dp, Offset(h * 0.5f, h / 2f))
    }.padding(start = 13.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(13.dp).drawBehind { wsCoin(fx, size.width / 2f, size.height / 2f, size.width * 0.46f) })
        Spacer(Modifier.width(3.dp))
        Text("$cost", color = Color(0xFF3A1E0C), fontFamily = WS_FONT, fontWeight = FontWeight.Black, fontSize = 12.sp, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------- calque des effets (pièces qui volent, gerbe)

@Composable
private fun FlyLayer(fx: WsFx, art: Map<Int, ImageBitmap?>) {
    val id = fx.buyId
    if (id < 0) return
    Canvas(Modifier.fillMaxSize()) {
        val tt = fx.t.floatValue - fx.buyT0
        val o = fx.origin
        val start = fx.pill - o
        val card = fx.cards[id] ?: return@Canvas
        val end = card.center - o
        val dp = density
        // pièces : arc au-dessus de la trajectoire, légère rotation (écrasement horizontal), arrivée en rétrécissant
        for (k in 0 until FLY_N) {
            val p = (tt - k * FLY_GAP) / FLY_DUR
            if (p <= 0f || p >= 1f) continue
            val e = p * p * (3f - 2f * p)
            val lift = -min(size.height * 0.22f, 160f * dp) * 4f * e * (1f - e)
            val spread = ((k % 5) - 2f) * 14f * dp * sin(e * PI.toFloat())
            val x = start.x + (end.x - start.x) * e + spread; val y = start.y + (end.y - start.y) * e + lift
            val r = 11f * dp * (1f - 0.35f * e)
            val squash = abs(cos(tt * 14f + k))
            translate(x, y) { scale(0.35f + 0.65f * squash, 1f) { wsCoin(fx, 0f, 0f, r) } }
        }
        // retournement : éclair blanc, anneau, étoiles dorées et pétales qui jaillissent de la carte
        val b = tt - FLIP_AT - FLIP_DUR * 0.5f
        if (b > 0f && b < 1.0f) {
            val ring = b / 0.5f
            if (ring < 1f) {
                drawCircle(Color.White.copy(alpha = 0.55f * (1f - ring)), card.width * 0.5f * (0.6f + ring * 1.2f), end)
                drawCircle(WS_GOLD.copy(alpha = 1f - ring), card.width * (0.5f + ring * 0.9f), end, style = Stroke(5f * dp * (1f - ring) + 1f))
            }
            for (k in 0 until 18) {
                val a = k * 20f * PI.toFloat() / 180f + k * 0.37f
                val sp = (110f + (k * 37) % 90) * dp
                val d = sp * (1f - (1f - min(1f, b / 0.8f)).let { it * it * it })
                val px = end.x + cos(a) * d; val py = end.y + sin(a) * d + 60f * dp * b * b
                val al = (1f - b).coerceIn(0f, 1f)
                if (k % 3 == 0) {
                    val s = 5f * dp
                    rotate(b * 300f + k * 30f, Offset(px, py)) {
                        val p = fx.p2; p.rewind()
                        p.moveTo(px, py - s); p.quadraticTo(px + s * 0.95f, py - s * 0.2f, px, py + s); p.quadraticTo(px - s * 0.95f, py - s * 0.2f, px, py - s)
                        drawPath(p, Color(0xFFF6B8C8), alpha = al)
                    }
                } else star(fx, px, py, (6f + (k % 4) * 2f) * dp * (1f - b * 0.5f), if (k % 2 == 0) WS_GOLD else Color.White, al)
            }
        }
    }
}

private inline fun DrawScope.scale(sx: Float, sy: Float, block: DrawScope.() -> Unit) {
    drawContext.transform.scale(sx, sy, Offset.Zero); block(); drawContext.transform.scale(1f / sx, 1f / sy, Offset.Zero)
}

// ---------------------------------------------------------------------------- icônes dessinées

private fun DrawScope.wsCoin(fx: WsFx, cx: Float, cy: Float, r: Float) {
    drawCircle(Color(0xFF9C5B10), r, Offset(cx, cy + r * 0.12f))
    drawCircle(Color(0xFFE59A1E), r, Offset(cx, cy))
    drawCircle(Color(0xFFFFC93C), r * 0.8f, Offset(cx, cy))
    drawCircle(Color(0xFFFFDE73), r * 0.62f, Offset(cx - r * 0.05f, cy - r * 0.06f))
    val p = fx.p; p.rewind()
    p.moveTo(cx - r * 0.32f, cy + r * 0.34f); p.cubicTo(cx - r * 0.45f, cy - r * 0.2f, cx, cy - r * 0.5f, cx + r * 0.36f, cy - r * 0.38f)
    p.cubicTo(cx + r * 0.42f, cy + r * 0.08f, cx + r * 0.05f, cy + r * 0.4f, cx - r * 0.32f, cy + r * 0.34f); p.close()
    drawPath(p, Color(0xFFE39A16))
    drawLine(Color(0xFFFFE9A6), Offset(cx - r * 0.2f, cy + r * 0.22f), Offset(cx + r * 0.22f, cy - r * 0.24f), strokeWidth = r * 0.09f, cap = StrokeCap.Round)
}

private fun DrawScope.wsBolt(fx: WsFx, cx: Float, cy: Float, s: Float, col: Color) {
    val p = fx.p2; p.rewind()
    p.moveTo(cx + s * 0.1f, cy - s * 0.5f); p.lineTo(cx - s * 0.25f, cy + s * 0.06f); p.lineTo(cx, cy + s * 0.06f)
    p.lineTo(cx - s * 0.1f, cy + s * 0.5f); p.lineTo(cx + s * 0.25f, cy - s * 0.08f); p.lineTo(cx, cy - s * 0.08f); p.close()
    drawPath(p, col)
}

private fun DrawScope.check(cx: Float, cy: Float, r: Float, fg: Color, bg: Color) {
    drawCircle(Color(0x44000000), r, Offset(cx, cy + r * 0.12f))
    drawCircle(bg, r, Offset(cx, cy)); drawCircle(Color.White, r, Offset(cx, cy), style = Stroke(r * 0.14f))
    val p = Path(); p.moveTo(cx - r * 0.45f, cy + r * 0.02f); p.lineTo(cx - r * 0.12f, cy + r * 0.34f); p.lineTo(cx + r * 0.48f, cy - r * 0.3f)
    drawPath(p, fg, style = Stroke(r * 0.26f, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.padlock(cx: Float, cy: Float, s: Float) {
    val bw = s * 0.72f; val bh = s * 0.54f; val top = cy - s * 0.06f
    drawArc(Color(0xFF6E6A66), 180f, 180f, false, Offset(cx - s * 0.24f, top - s * 0.36f), Size(s * 0.48f, s * 0.6f), style = Stroke(s * 0.12f, cap = StrokeCap.Round))
    drawRoundRect(Color(0x55000000), Offset(cx - bw / 2f, top + s * 0.04f), Size(bw, bh), CornerRadius(s * 0.1f, s * 0.1f))
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFD45A), Color(0xFFE08A12)), top, top + bh), Offset(cx - bw / 2f, top), Size(bw, bh), CornerRadius(s * 0.1f, s * 0.1f))
    drawCircle(Color(0xFF5A3520), s * 0.07f, Offset(cx, top + bh * 0.42f))
    drawLine(Color(0xFF5A3520), Offset(cx, top + bh * 0.42f), Offset(cx, top + bh * 0.72f), strokeWidth = s * 0.06f, cap = StrokeCap.Round)
}

private fun DrawScope.star(fx: WsFx, cx: Float, cy: Float, r: Float, col: Color, a: Float) {
    val p = fx.p; p.rewind()
    for (i in 0 until 8) {
        val ang = i * PI.toFloat() / 4f - PI.toFloat() / 2f
        val rr = if (i % 2 == 0) r else r * 0.32f
        val x = cx + cos(ang) * rr; val y = cy + sin(ang) * rr
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(p, col, alpha = a)
}

