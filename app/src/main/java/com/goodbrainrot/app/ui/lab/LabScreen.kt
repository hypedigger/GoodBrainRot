package com.goodbrainrot.app.ui.lab

import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.CoinChip
import com.goodbrainrot.app.ui.DarkEdges
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.unbleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.toy.Speaker
import kotlinx.coroutines.delay
import kotlin.math.abs
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import androidx.compose.material3.Text
import kotlin.math.max
import com.goodbrainrot.app.ui.QuizFont
import com.goodbrainrot.app.ui.QuizInk
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Ce que le laboratoire garde, par enfant : les découvertes déjà faites. */
internal const val LAB_SEEN = "lab_seen"

/** Ce qu'on dit en arrivant devant une expérience ; ce qu'on dit et montre pour la refaire à la maison. */
private val Lab.intro: Int get() = when (this) { Lab.VOLCANO -> R.string.lab_say_volcano; Lab.MAGNET -> R.string.lab_say_magnet; Lab.RAINBOW -> R.string.lab_say_rainbow; Lab.TANK -> R.string.lab_say_tank }
private val Lab.home: Int get() = when (this) { Lab.VOLCANO -> R.string.lab_say_home_volcano; Lab.MAGNET -> R.string.lab_say_home_magnet; Lab.RAINBOW -> R.string.lab_say_home_rainbow; Lab.TANK -> R.string.lab_say_home_tank }
private val Lab.picture: Int get() = when (this) { Lab.VOLCANO -> R.drawable.lab_home_volcano; Lab.MAGNET -> R.drawable.lab_home_magnet; Lab.RAINBOW -> R.drawable.lab_home_rainbow; Lab.TANK -> R.drawable.lab_home_tank }
private val Find.say: Int get() = when (this) { Find.BURP -> R.string.lab_say_burp; Find.VOLCANO -> R.string.lab_say_full; Find.FLOOD -> R.string.lab_say_flood; Find.FIZZ -> R.string.lab_say_fizz
    Find.IRON -> R.string.lab_say_iron; Find.CHAIN -> R.string.lab_say_chain; Find.ALL_IRON -> R.string.lab_say_all_iron; Find.FIELD -> R.string.lab_say_field
    Find.RAINBOW -> R.string.lab_say_colours; Find.WATER -> R.string.lab_say_water; Find.MIX -> R.string.lab_say_mix; Find.WHITE -> R.string.lab_say_white
    Find.CLAY_BOAT -> R.string.lab_say_boat; Find.OVERLOAD -> R.string.lab_say_overload; Find.ALL_WET -> R.string.lab_say_all_wet }
private val Word.say: Int get() = when (this) { Word.CLIP -> R.string.lab_say_clip; Word.KEY -> R.string.lab_say_key; Word.NAIL -> R.string.lab_say_nail; Word.NUT -> R.string.lab_say_nut; Word.TOP -> R.string.lab_say_top; Word.CAP -> R.string.lab_say_cap; Word.FOIL -> R.string.lab_say_foil; Word.MARBLE -> R.string.lab_say_marble
    Word.NO_WOOD -> R.string.lab_say_no_wood; Word.NO_PLASTIC -> R.string.lab_say_no_plastic; Word.NO_FOIL -> R.string.lab_say_no_foil; Word.NO_GLASS -> R.string.lab_say_no_glass
    Word.CORK -> R.string.lab_say_cork; Word.APPLE -> R.string.lab_say_apple; Word.BLOCK -> R.string.lab_say_block; Word.PEBBLE -> R.string.lab_say_pebble; Word.IRON_KEY -> R.string.lab_say_iron_key; Word.BALL -> R.string.lab_say_ball; Word.LUMP -> R.string.lab_say_lump }
/** Les découvertes après lesquelles on propose de recommencer en vrai. */
private val Find.whole: Boolean get() = this != Find.BURP && this != Find.IRON && this != Find.MIX

/**
 * « Le petit laboratoire » : un établi, des expériences qu'on peut rater, recommencer et refaire à la maison. Ni score ni temps ;
 * chaque découverte rapporte quelques pièces, une seule fois.
 */
@Composable
fun LabScreen(onBack: () -> Unit) {
    val context = LocalContext.current; val conf = LocalConfiguration.current; val land = conf.orientation == Configuration.ORIENTATION_LANDSCAPE; val tablet = min(conf.screenWidthDp, conf.screenHeightDp) >= 600
    // une tablette se regarde de plus loin : la phrase, son haut-parleur et les pièces y sont plus grands (1,6 fois sur dix pouces)
    val big = if (tablet) (min(conf.screenWidthDp, conf.screenHeightDp) / 500f).coerceIn(1.2f, 1.6f) else 1f; val drawer = if (tablet) 98.dp * big else 112.dp
    var kept by rememberSaveable { mutableIntStateOf(0) }
    val stage = remember { LabStage(Lab.entries[kept]) }; val view = remember(stage) { LabGlView(context, LabRenderer(context, stage)) }
    var lab by remember { mutableStateOf(stage.lab) }; var shown by remember { mutableStateOf(false) }; var flat by remember { mutableStateOf(false) }
    var line by remember { mutableIntStateOf(stage.lab.intro) }; var open by remember { mutableStateOf(true) }; var told by remember { mutableIntStateOf(0) }
    var won by remember { mutableIntStateOf(0) }; var card by rememberSaveable { mutableStateOf(false) }; var call by remember { mutableFloatStateOf(-1f) }; var clock by remember { mutableFloatStateOf(0f) }
    var seen by remember { mutableStateOf(ChildData.set(LAB_SEEN)) }; var greeted by rememberSaveable { mutableStateOf("") }
    val noise = remember { LabNoise() }
    DarkEdges()

    fun tell(what: Int) { line = what; open = true; told++; Tts.speak(context.getString(what)) }
    LaunchedEffect(stage) {
        var last = withFrameNanos { it }
        while (true) withFrameNanos { now ->
            val dt = (now - last) / 1e9f; last = now; clock += dt; if (call >= 0f) { call += dt; if (call > 6f) call = -1f }
            flat = view.renderer.failed; shown = flat || view.renderer.shown; if (stage.lab != lab) { lab = stage.lab; kept = lab.ordinal; line = lab.intro; won = 0 }
            while (true) { val (c, v) = stage.takeCue() ?: break; noise.play(c, v); if (c == Cue.GRAB || c == Cue.SNAP) Haptics.tap(context) }
            val f = stage.takeFind()
            if (f != null) { val fresh = f.name !in seen; if (fresh) { seen = seen + f.name; ChildData.put(LAB_SEEN to seen); Settings.addCoins(Rewards.LAB_FIND); won = Rewards.LAB_FIND; SoundEngine.playChime() } else won = 0
                if (f.whole) call = 0f; tell(f.say) }
            stage.takeWord()?.let { won = 0; tell(it.say) }
        }
    }
    // la consigne se dit une seule fois par expérience ; le bandeau la redit
    LaunchedEffect(lab, shown) { if (shown && lab.name !in greeted.split("|")) { greeted = "$greeted|${lab.name}"; delay(500); tell(lab.intro) } }
    LaunchedEffect(told, line) { delay(8500); open = false; won = 0 }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner, view) {
        GameMusic.playRes(context, R.raw.gz_lofi)
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { view.onPause(); noise.water.stop() }; if (e == Lifecycle.Event.ON_RESUME) { view.onResume(); noise.water.start() } }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); noise.water.stop(); GameMusic.stop(); Tts.stop() }
    }
    BackHandler(card) { card = false }

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(ROOM))
        BoxWithConstraints(Modifier.bleed().fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat(); stage.dp = 1f / maxWidth.value; stage.top = (WindowInsets.safeDrawing.getTop(LocalDensity.current) + with(LocalDensity.current) { (if (w > h) (if (tablet) 66.dp * big else 54.dp) else if (tablet) 76.dp else 66.dp).toPx() }) / h; stage.bottom = if (w > h && !tablet) 0f else (WindowInsets.safeDrawing.getBottom(LocalDensity.current) + if (w > h) 0f else with(LocalDensity.current) { (drawer + 4.dp).toPx() }) / h
            if (!flat) AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize()) else Image(painterResource(lab.picture), null, Modifier.align(Alignment.Center).widthIn(max = 620.dp).fillMaxWidth(0.9f).aspectRatio(1.6f).clip(RoundedCornerShape(28.dp)), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().pointerInput(stage, w, h) {
                awaitEachGesture {
                    val d = awaitFirstDown(); stage.down(d.position.x / w, d.position.y / h)
                    while (true) { val c = awaitPointerEvent().changes.firstOrNull { it.id == d.id } ?: break; if (!c.pressed) break; stage.move(c.position.x / w, c.position.y / h); c.consume() }
                    stage.up()
                }
            })
        }
        val veil by animateFloatAsState(if (shown) 0f else 1f, tween(500), label = "veil")
        if (veil > 0.01f) Box(Modifier.bleed().fillMaxSize().graphicsLayer { alpha = veil }.background(ROOM), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.ic_lab), null, Modifier.size(120.dp).graphicsLayer { translationY = -abs(sin(clock * 4f)) * 14.dp.toPx(); rotationZ = 5f * sin(clock * 6f) }) }

        BackButton(onBack = onBack)
        if (shown) {
            val side = if (land) (if (tablet) 1000.dp else 470.dp) else if (tablet) 760.dp else 430.dp
            // couché, la phrase tient entre les boutons ; debout, elle cacherait l'étagère : elle se pose sur le tiroir, sous la scène
            Box(if (land) Modifier.align(Alignment.TopCenter).padding(horizontal = if (tablet) 96.dp else 82.dp).heightIn(min = 56.dp) else Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp).height(drawer), contentAlignment = Alignment.Center) {
                Box(Modifier.widthIn(max = side)) { val d = LocalDensity.current; CompositionLocalProvider(LocalDensity provides Density(d.density * big, d.fontScale)) { Banner(stringResource(line), open, won, tablet, land || tablet, if (land) 2 else 3) { tell(line) } } }
            }
            AnimatedVisibility(seen.any { s -> Find.entries.any { it.name == s && it.lab == lab && it.whole } }, Modifier.align(Alignment.TopEnd).padding(top = 4.dp, end = 10.dp), enter = scaleIn() + fadeIn(), exit = fadeOut()) { HomeButton(call, tablet) { call = -1f; card = true; Haptics.tap(context); Tts.speak(context.getString(lab.home)) } }
        }
        AnimatedVisibility(card, enter = fadeIn(), exit = fadeOut()) { HomeCard(lab, land, tablet) { card = false; Tts.stop() } }
    }
}
private val ROOM = Brush.verticalGradient(listOf(Color(0xFF3A1E12), Color(0xFF5E3318), Color(0xFF2C160C)))

/** Ce qui vient d'être dit, écrit ; replié en haut-parleur au bout d'un moment. Un toucher redit la phrase. */
@Composable
private fun Banner(text: String, open: Boolean, won: Int, tablet: Boolean, wide: Boolean, lines: Int, onClick: () -> Unit) {
    val again = stringResource(R.string.lab_replay)
    Row(Modifier.menuGlass(22.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "$again : $text" }.animateContentSize(tween(260)).padding(horizontal = if (open) 16.dp else 14.dp, vertical = if (open) 8.dp else 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Speaker()
        // debout sur un téléphone, les pièces passent sous la phrase : à côté, elles ne lui laissaient plus la place
        val under = won > 0 && open && !wide
        if (open) Column(Modifier.weight(1f, fill = false), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Said(text, if (tablet) 21f else 16f, lines); if (under) CoinChip(won, plus = true, dark = false)
        }
        if (won > 0 && !under) CoinChip(won, plus = true, dark = false)
    }
}

/** La phrase, à la plus grande taille qui tient en [lines] lignes, mesurée avant d'être montrée : [QuizText] la cherche d'image en image, et la bulle restait vide sur un appareil lent. */
@Composable
private fun Said(text: String, maxSp: Float, lines: Int) {
    val measurer = rememberTextMeasurer(); fun style(sp: Float) = TextStyle(fontSize = sp.sp, lineHeight = (sp * 1.12f).sp, fontWeight = FontWeight.Black, fontFamily = QuizFont, color = QuizInk, textAlign = TextAlign.Center)
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val room = constraints.maxWidth
        val sp = remember(text, maxSp, lines, room, LocalDensity.current) { var s = maxSp; while (s > 10f) { val r = measurer.measure(text, style(s), maxLines = lines, constraints = Constraints(maxWidth = room))
            val broken = (0 until r.lineCount - 1).any { val e = r.getLineEnd(it); e in 1 until text.length && text[e - 1].isLetterOrDigit() && text[e].isLetterOrDigit() }; if (!r.hasVisualOverflow && !broken) break; s = max(10f, s * 0.95f) }; s }
        Text(text, style = style(sp), maxLines = lines)
    }
}

/** Un grand et un petit : « refais-le pour de vrai, à deux ». Le bouton saute un peu quand une expérience vient de réussir. */
@Composable
private fun HomeButton(call: Float, tablet: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.lab_home)
    Box(Modifier.size(if (tablet) 66.dp else 56.dp).graphicsLayer { val k = if (call < 0f) 0f else abs(sin(call * 3.6f)) * min(1f, (6f - call) / 2f).coerceAtLeast(0f); scaleX = 1f + 0.16f * k; scaleY = scaleX; translationY = 5.dp.toPx() * k }.menuGlass(33.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Canvas(Modifier.size(if (tablet) 46.dp else 38.dp)) { pair() } }
}

/** Un grand et un petit, main dans la main : cela se fait à deux. */
private fun DrawScope.pair() {
    val h = size.height
    fun who(x: Float, k: Float, body: Color, skin: Color) { val r = h * 0.15f * k; val top = h - h * 0.96f * k; drawCircle(skin, r, Offset(x, top + r)); drawRoundRect(body, Offset(x - h * 0.17f * k, top + r * 2.1f), Size(h * 0.34f * k, h * 0.40f * k), CornerRadius(h * 0.12f * k)); for (s in intArrayOf(-1, 1)) drawLine(Color(0xFF46517A), Offset(x + s * h * 0.075f * k, top + h * 0.66f * k), Offset(x + s * h * 0.075f * k, h * 0.96f), h * 0.105f * k, StrokeCap.Round) }
    val a = Offset(size.width * 0.32f, h * 0.55f); val b = Offset(size.width * 0.76f, h * 0.66f); who(size.width * 0.30f, 1f, Color(0xFF3F8FA8), Color(0xFFE8B48C)); who(size.width * 0.78f, 0.66f, Color(0xFFF0803A), Color(0xFFC98A5E)); drawLine(Color(0xFF3F8FA8), Offset(a.x + h * 0.12f, h * 0.40f), Offset(size.width * 0.57f, h * 0.60f), h * 0.075f, StrokeCap.Round); drawLine(Color(0xFFF0803A), Offset(b.x - h * 0.08f, h * 0.62f), Offset(size.width * 0.57f, h * 0.60f), h * 0.065f, StrokeCap.Round)
}

/** « Pour de vrai, avec un grand » : ce qu'il faut, en image, et une seule phrase. */
@Composable
private fun BoxScope.HomeCard(lab: Lab, land: Boolean, tablet: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current; val text = stringResource(lab.home)
    Box(Modifier.bleed().fillMaxSize().background(Color(0xB3140A06)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose), contentAlignment = Alignment.Center) {
        val picture = @Composable { m: Modifier -> Image(painterResource(lab.picture), null, m.aspectRatio(1.6f).clip(RoundedCornerShape(20.dp)), contentScale = ContentScale.Crop) }
        val words = @Composable { m: Modifier -> Row(m.clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { Tts.speak(context.getString(lab.home)) }.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(if (tablet) 84.dp else 62.dp)) { pair() }; QuizText(text, maxSp = if (tablet) 26f else 19f, maxLines = 6, modifier = Modifier.weight(1f, fill = false)); Speaker() } }
        val paper = Modifier.unbleed().padding(horizontal = if (land) 62.dp else 16.dp, vertical = 16.dp).widthIn(max = if (tablet) 760.dp else if (land) 700.dp else 460.dp).quizPaper(17, 28.dp, lift = 8.dp).clickable(remember { MutableInteractionSource() }, null) {}.padding(14.dp)
        if (land && !tablet) Row(paper, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { picture(Modifier.weight(1.1f)); words(Modifier.weight(1f)) }
        else Column(paper, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) { picture(Modifier.fillMaxWidth()); words(Modifier.fillMaxWidth()) }
    }
    BackButton(onBack = onClose)
}

/** Les bruits de l'établi, avec des sons déjà dans l'appli. */
private class LabNoise {
    val water = LabSound(); private var last = 0
    private fun one(name: String, n: Int, v: Float, lo: Float = 0.94f, hi: Float = 1.08f) { var k = 1 + Random.nextInt(n); if (k == last && n > 1) k = k % n + 1; last = k; Sfx.play("${name}_$k", v, lo + (hi - lo) * Random.nextFloat()) }
    fun play(c: Cue, v: Float) { water.play(c, v); when (c) {
        Cue.GRAB -> one("rl_wood", 3, 0.18f, 1.2f, 1.35f); Cue.CLINK -> one("rl_glass", 3, 0.22f * v); Cue.CORK -> SoundEngine.playBubblePopRising(4); Cue.DROP -> one("rl_pearl", 3, 0.20f)
        Cue.POWDER -> one("rl_snow", 3, 0.22f * v, 1.1f, 1.3f); Cue.STREAM, Cue.FIZZ, Cue.GUSH -> {}   // sons nouveaux : à écouter d'abord ([LabTone])
        Cue.POP -> one("rl_pearl", 3, 0.10f, 1.2f, 1.5f); Cue.PLOP -> SoundEngine.playBubblePopRising(1); Cue.BURP -> SoundEngine.playBubblePopRising(0); Cue.SPLASH -> if (!LabTone.HEARD) Sfx.play("vv_splash", 0.25f)
        Cue.TICK -> one("rl_wood", 3, 0.20f); Cue.SNAP -> one("rl_metal", 3, 0.40f * v); Cue.SLIDE -> Sfx.play("gz_swish", 0.3f); Cue.SQUISH -> Sfx.play("br_squeeze", 0.35f * v); Cue.TINK -> one("rl_metal", 3, 0.20f * v, 1.25f, 1.45f)
    } }
}
