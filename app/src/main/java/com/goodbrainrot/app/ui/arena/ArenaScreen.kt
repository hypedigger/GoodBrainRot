package com.goodbrainrot.app.ui.arena

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.ui.BackButton
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.rememberGamePause
import com.goodbrainrot.app.ui.EndButton
import com.goodbrainrot.app.ui.KeepFullFrameRate
import com.goodbrainrot.app.ui.PaperRain
import com.goodbrainrot.app.ui.PaperTitle
import com.goodbrainrot.app.ui.PurseChip
import com.goodbrainrot.app.ui.QuizText
import com.goodbrainrot.app.ui.RewardStrip
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.menuGlass
import com.goodbrainrot.app.ui.quizPaper
import com.goodbrainrot.app.ui.quizStar
import com.goodbrainrot.app.ui.shopGoals
import com.goodbrainrot.app.ui.toy.ToyView
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private enum class Page { HOME, DRESS, BOOK, MATCH, END }
/** Ce qu'on vient de fêter : un pouvoir tout neuf, un pouvoir plus fort, ou le compagnon qui grandit. */
private class Party(val power: Power?, val level: Int)
private class Done(val won: Boolean, val bravos: Int, val best: Boolean, val coins: Int, val gift: Boolean)

private val GREEN = Brush.verticalGradient(listOf(Color(0xFF86AC52), Color(0xFF55853A)))
private val TAPS get() = MutableInteractionSource()

/**
 * Les Copains Boing. Le compagnon de l'enfant vit au milieu du rond ; de là on l'habille, on regarde ses pouvoirs (chacun
 * montre le quiz qui l'apprend, et y mène) et on entre en piste.
 */
@Composable
fun ArenaScreen(onBack: () -> Unit, onOpenActivity: (String) -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val learning = remember(Stats()) { ArenaProgress.learning(context) }
    val help = remember { ArenaHelp.of(Profiles.current().age) }
    var page by remember { mutableStateOf(Page.HOME) }
    var buddy by remember { mutableStateOf(ArenaProgress.buddy) }
    var order by remember { mutableStateOf(ArenaProgress.order) }
    var games by remember { mutableIntStateOf(ArenaProgress.games) }
    var foe by remember { mutableStateOf(Buddy.FIRST) }
    var boss by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<Done?>(null) }
    var failed by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    // ce que l'enfant a appris depuis la dernière fois : on le fête en arrivant
    val parties = remember { ArrayDeque<Party>().apply {
        val seen = ArenaProgress.seen
        for (p in learning.known) if (p != Power.START && "${p.key}/${learning.level(p)}" !in seen) add(Party(p, learning.level(p)))
        if (learning.growth > ArenaProgress.grown) add(Party(null, learning.growth))
    } }
    var party by remember { mutableStateOf(parties.removeFirstOrNull()) }

    val scene = remember { ArenaScene(buddy, learning.growth) { n -> painted(context, n) } }
    val view = remember { ToyView(context, scene) }
    KeepFullFrameRate()
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        scene.sound = { k, v, r -> Sfx.play(k, v, r) }; scene.buzz = { big -> if (big) Haptics.success(context) else Haptics.tap(context) }
        if (ARENA_SOUNDS_NEW) ArenaSound.prepare() else Sfx.prefer("vv_", "gz_", "br_squeeze", "powerup", "mn_")
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) { ArenaSound.hush(); view.onPause() }; if (e == Lifecycle.Event.ON_RESUME) { ArenaSound.prepare(); view.onResume() } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs); view.onPause(); scene.sound = { _, _, _ -> }; ArenaSound.hush(); scene.close(); GameMusic.stop(); Tts.stop() }
    }
    LaunchedEffect(Unit) { var w = 0; while (!scene.failed && scene.frames < 3 && w < 15000) { delay(30); w += 30 }; failed = scene.failed; ready = true }
    LaunchedEffect(buddy, learning.growth) { scene.dress(buddy, learning.growth) }
    LaunchedEffect(page == Page.MATCH) { if (page == Page.MATCH) GameMusic.playRes(context, R.raw.vv_m_tropic) else GameMusic.playRes(context, R.raw.gz_lofi) }

    var match by remember { mutableStateOf<ArenaSim?>(null) }      // le match demandé : la scène garde l'ancien tant que le rival se fabrique
    var draw by remember { mutableIntStateOf(0) }          // le tirage du match : « recommencer » redonne le même adversaire
    fun start(again: Boolean = false) {
        if (failed) return
        val n = ArenaProgress.games; if (!again) draw = n * 31 + Random.nextInt(1_000_000); boss = ArenaProgress.boss; val losses = ArenaProgress.losses; val seed = draw
        val rival = ArenaRules.rival(learning, ArenaProgress.grade, losses, boss, help, seed); foe = Buddy.rival(seed, buddy, boss); done = null
        val sim = ArenaSim(ArenaRules.champion(learning, order), rival.boxer, seed.toLong(), help.window); match = sim
        Tts.stop(); scene.fight(sim, foe, rival.growth, if (boss || n % 3 == 2) ArenaScene.GARDEN else ArenaScene.CLEARING); page = Page.MATCH
    }
    fun home() { scene.toPet(); page = Page.HOME }
    // la fin du match
    LaunchedEffect(page, match) {
        if (page != Page.MATCH) return@LaunchedEffect
        val s = match ?: return@LaunchedEffect
        delay(500); while (!(scene.sim === s && scene.over)) { delay(50); if (scene.failed) { failed = true; return@LaunchedEffect } }
        val gifts = Hat.entries.count { it.after <= games } + Foam.entries.count { it.after <= games }
        ArenaProgress.finish(s.won, s.margin); games = ArenaProgress.games
        val coins = Rewards.arena(s.won, s.bravos); Settings.addCoins(coins)
        done = Done(s.won, s.bravos, HighScores.record(HighScores.Games.ARENA, s.bravos), coins, Hat.entries.count { it.after <= games } + Foam.entries.count { it.after <= games } > gifts)
        page = Page.END
    }
    val playing = page == Page.MATCH && !failed
    BackHandler(page != Page.HOME && !playing) { if (page == Page.MATCH || page == Page.END) home() else page = Page.HOME }
    val pause = rememberGamePause(playing)

    val title = stringResource(R.string.activity_arena)
    com.goodbrainrot.app.ui.DarkEdges()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth > maxHeight; val h = maxHeight; val w = maxWidth
        LaunchedEffect(page, wide) {
            // la place du compagnon : à gauche si l'écran est couché, au-dessus du panneau sinon
            scene.petX = if (wide) (if (page == Page.BOOK) -0.62f else if (page == Page.END && w < 700.dp) -0.56f else -0.46f) else 0f
            scene.petY = if (wide) -0.07f else when (page) { Page.DRESS -> 0.42f; Page.BOOK -> if (h < 700.dp) 0.46f else 0.62f; else -> 0.22f }
            scene.petZoom = if (wide) 1.26f else when (page) { Page.DRESS -> 1.42f; Page.BOOK -> if (h < 700.dp) 2.0f else 2.6f; else -> 1.12f }
            scene.fightY = if (wide) -0.14f else -0.02f; if (page != Page.END) scene.sill = 0f
        }
        Box(Modifier.bleed().fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF16343A), Color(0xFF3E5A48), Color(0xFF9A7A4E))))) {
            if (!failed) AndroidView(factory = { view.also { it.onResume() } }, modifier = Modifier.fillMaxSize())
            // la forêt peinte en attendant la 3D (et à sa place si elle est impossible)
            val veil by androidx.compose.animation.core.animateFloatAsState(if (ready && !failed) 0f else 1f, androidx.compose.animation.core.tween(420), label = "veil")
            if (veil > 0.01f) Image(painterResource(if (wide) R.drawable.arena_clairiere_l else R.drawable.arena_clairiere_p), null, Modifier.fillMaxSize().graphicsLayer { alpha = veil }, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            Box(Modifier.fillMaxSize().clickable(remember { TAPS }, null) { if (page == Page.MATCH) { if (help.oneButton) scene.act() } else if (page != Page.END) scene.poke() }.clearAndSetSemantics { })
        }
        if (!ready) Box(Modifier.fillMaxSize().padding(bottom = 80.dp), contentAlignment = Alignment.BottomCenter) { Bouncing() }

        val k = (minOf(w, h) / 480.dp).coerceIn(1f, 1.5f)      // tablette : cartes, noms et jauges grandissent avec l'écran
        when (page) {
            Page.MATCH -> Larger(k) { ArenaHud(scene, buddy, foe, help.oneButton, games < 2, wide, (if (wide) h else w) / k, k) }
            Page.HOME -> Home(wide, h, learning, boss = ArenaProgress.boss, onFight = { start() }, onDress = { page = Page.DRESS }, onBook = { page = Page.BOOK }, onQuiz = onOpenActivity)
            Page.DRESS -> Larger(k) { Dress(wide, h < 380.dp, buddy, games) { buddy = it; ArenaProgress.buddy = it } }
            Page.BOOK -> Book(wide, h, learning, ArenaRules.carried(learning, order), onPick = { p ->
                val now = ArenaRules.carried(learning, order); val next = if (p in now) listOf(p) + now.filter { it != p } else listOf(p) + now.dropLast(if (now.size >= ArenaRules.CARRIED) 1 else 0)
                order = next; ArenaProgress.order = next; if (ARENA_SOUNDS_NEW) ArenaSound.say { choose(it) } else Sfx.play("vv_pick3", 0.6f); scene.twirl()
            }, onQuiz = onOpenActivity)
            Page.END -> done?.let { End(it, learning, wide, { y -> scene.sill = y }, onAgain = { start() }, onHome = { home() }, onOpenReward = onOpenReward, onQuiz = onOpenActivity) }
        }
        val view = androidx.compose.ui.platform.LocalView.current
        Row(Modifier.fillMaxWidth().onGloballyPositioned { val all = view.height; if (all > 0) scene.bar = (it.boundsInWindow().bottom / all).coerceIn(0f, 0.4f) }.padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            BackButton(onBack = { if (playing) pause.show() else if (page == Page.HOME) onBack() else if (page == Page.MATCH || page == Page.END) home() else page = Page.HOME })
            if (page != Page.MATCH && page != Page.END) {
                Box(Modifier.weight(1f)) { Box(Modifier.menuGlass(14.dp).height(42.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) { QuizText(stringResource(when (page) { Page.DRESS -> R.string.arena_dress; Page.BOOK -> R.string.arena_powers; else -> R.string.activity_arena }), maxSp = 21f, color = ArenaInk) } }
                PurseChip(height = 42.dp) { onOpenActivity(Routes.album()) }
            }
        }
        GamePauseMenu(pause, Color(0xFFB02E72), onRestart = { start(again = true) }, onQuit = { home() })
        val p = party
        if (p != null && ready && page == Page.HOME) PartyCard(p, wide) { party = parties.removeFirstOrNull(); if (party == null) ArenaProgress.celebrated(learning); scene.poke() }
    }
    LaunchedEffect(ready) { if (ready && party == null) { ArenaProgress.celebrated(learning) } }
}

/** Tout ce que dessine [content], [k] fois plus grand. */
@Composable
private fun Larger(k: Float, content: @Composable () -> Unit) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density * k, d.fontScale), content = content)
}

/** Ce qui change quand l'enfant apprend : relu à chaque retour d'un quiz. */
@Composable
private fun Stats(): Int = com.goodbrainrot.app.data.Stats.version.intValue

// ---------------------------------------------------------------------------
// Accueil du jeu
// ---------------------------------------------------------------------------
@Composable
private fun Home(wide: Boolean, h: Dp, l: Learning, boss: Boolean, onFight: () -> Unit, onDress: () -> Unit, onBook: () -> Unit, onQuiz: (String) -> Unit) {
    val next = remember(l) { l.nearest { ArenaProgress.shown(it) } }
    val low = h < 420.dp
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = if (wide) Alignment.CenterEnd else Alignment.BottomCenter) {
        Column(if (wide) Modifier.fillMaxWidth(0.50f).widthIn(max = 460.dp).padding(top = 40.dp) else Modifier.fillMaxWidth().widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(if (low) 8.dp else 12.dp)) {
            if (next != null) NextPower(l, next, Modifier.fillMaxWidth()) { onQuiz(next.route) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile(stringResource(R.string.arena_dress), 61, Color(0xFFF3E2C4), Modifier.weight(1f), onDress) { hanger() }
                Tile(stringResource(R.string.arena_powers), 67, Color(0xFFE1E8CC), Modifier.weight(1f), onBook) { spark() }
            }
            Big(stringResource(if (boss) R.string.arena_big_match else R.string.arena_fight), if (boss) Hat.CROWN else null, Modifier.fillMaxWidth().height(if (low) 58.dp else 70.dp), onFight)
        }
    }
}

/** Le lien avec les quiz, en images : ce quiz → ce pouvoir, et combien de mots il manque (un point par mot). */
@Composable
private fun NextPower(l: Learning, p: Power, modifier: Modifier, onClick: () -> Unit) {
    val name = stringResource(p.label); val quiz = stringResource(p.lesson)
    Row(modifier.quizPaper(71, 22.dp, color = Color(0xFFFAEFD2), lift = 5.dp).clickable(remember { TAPS }, null, role = Role.Button, onClickLabel = quiz, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(p.icon), null, Modifier.size(50.dp))
        Column(Modifier.weight(1f)) {
            QuizText(stringResource(if (l.level(p) > 0) R.string.arena_stronger else R.string.arena_next_power), maxSp = 13f, color = ArenaInk.copy(alpha = 0.7f)); QuizText(name, maxSp = 19f, color = Color(0xFFA94E22)); Spacer(Modifier.height(3.dp)); Dots(l, p, 11.dp)
        }
        Box(Modifier.size(44.dp).shadow(3.dp, CircleShape).background(GREEN, CircleShape).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) { Canvas(Modifier.size(17.dp)) { play() } }
    }
}

/** Un point par mot : plein s'il est su, creux s'il reste à apprendre pour le palier suivant. */
@Composable
private fun Dots(l: Learning, p: Power, s: Dp) {
    val n = l.words(p); val goal = p.steps.firstOrNull { it > n } ?: p.steps.last(); val have = n.coerceAtMost(goal)
    Canvas(Modifier.size(width = s * 1.35f * goal, height = s).semantics { contentDescription = "$have / $goal" }) { val r = size.height / 2f; for (i in 0 until goal) { val c = Offset(r + i * size.height * 1.35f, r); if (i < have) { drawCircle(Color(0xFF55853A), r, c); drawCircle(Color(0x99FFFFFF), r * 0.28f, c + Offset(-r * 0.3f, -r * 0.3f)) } else drawCircle(Color(0x663B2C20), r * 0.84f, c, style = Stroke(r * 0.3f)) } }
}

@Composable
private fun Tile(label: String, seed: Int, color: Color, modifier: Modifier, onClick: () -> Unit, art: DrawScope.() -> Unit) {
    Row(modifier.heightIn(min = 60.dp).quizPaper(seed, 20.dp, color = color, lift = 5.dp).clickable(remember { TAPS }, null, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally)) {
        Canvas(Modifier.size(36.dp)) { art() }; QuizText(label, maxSp = 18f, color = ArenaInk, modifier = Modifier.weight(1f, fill = false))
    }
}
@Composable
private fun Big(label: String, hat: Hat?, modifier: Modifier, onClick: () -> Unit) {
    val beat = remember { Animatable(1f) }; LaunchedEffect(Unit) { while (true) { delay(1500); beat.animateTo(1.04f, spring(stiffness = 700f)); beat.animateTo(1f, spring(dampingRatio = 0.3f, stiffness = 300f)) } }
    Row(modifier.graphicsLayer { scaleX = beat.value; scaleY = beat.value }.shadow(7.dp, RoundedCornerShape(50)).background(GREEN, RoundedCornerShape(50)).border(3.dp, Color.White, RoundedCornerShape(50)).clickable(remember { TAPS }, null, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)) {
        Canvas(Modifier.size(26.dp)) { if (hat == Hat.CROWN) crown() else play() }; QuizText(label, maxSp = 27f, color = Color.White, modifier = Modifier.weight(1f, fill = false))
    }
}

// ---------------------------------------------------------------------------
// Habiller
// ---------------------------------------------------------------------------
@Composable
private fun Dress(wide: Boolean, low: Boolean, b: Buddy, games: Int, onChange: (Buddy) -> Unit) {
    fun <T> turn(list: List<T>, now: T, by: Int): T { val i = list.indexOf(now).coerceAtLeast(0); if (ARENA_SOUNDS_NEW) ArenaSound.say { choose(it) } else Sfx.play("vv_pick1", 0.5f, 1.1f); return list[(i + by + list.size) % list.size] }
    val hats = Hat.entries.filter { it.after <= games }; val foams = Foam.entries.filter { it.after <= games }
    val nextGift = (Hat.entries.map { it.after } + Foam.entries.map { it.after }).filter { it > games }.minOrNull()
    Box(Modifier.fillMaxSize().padding(12.dp), contentAlignment = if (wide) Alignment.CenterEnd else Alignment.BottomCenter) {
        Column((if (wide) Modifier.fillMaxWidth(0.50f).widthIn(max = 440.dp).padding(top = if (low) 40.dp else 38.dp) else Modifier.fillMaxWidth().widthIn(max = 540.dp)).quizPaper(81, 26.dp, color = Color(0xFFF6ECD6), lift = 7.dp).padding(horizontal = 12.dp, vertical = if (low && wide) 6.dp else 10.dp), verticalArrangement = Arrangement.spacedBy(if (low && wide) 1.dp else 6.dp)) {
            Choice(stringResource(R.string.arena_kind), stringResource(b.kind.label), { onChange(b.copy(kind = turn(Kind.entries, b.kind, -1))) }, { onChange(b.copy(kind = turn(Kind.entries, b.kind, 1))) })
            BoxWithConstraints(Modifier.fillMaxWidth().height(if (low && wide) 40.dp else 46.dp)) { val s = minOf(if (low && wide) 38.dp else 42.dp, maxWidth / 8 - 4.dp)
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { val name = stringResource(R.string.arena_colour)
                    for (i in COATS.indices) Canvas(Modifier.size(s).semantics { contentDescription = "$name ${i + 1}" }.clickable(remember { TAPS }, null, role = Role.Button) { if (i != b.coat) { if (ARENA_SOUNDS_NEW) ArenaSound.say { choose(it) } else Sfx.play("vv_pick2", 0.5f); onChange(b.copy(coat = i)) } }) {
                        val c = Color(COATS[i].main or 0xFF000000); val r = size.minDimension / 2f; val on = i == b.coat; if (on) drawCircle(ArenaInk, r); drawCircle(Color.White, r * 0.90f); drawCircle(c, r * (if (on) 0.78f else 0.72f)); drawArc(Color(COATS[i].pop or 0xFF000000), 20f, 140f, false, center - Offset(r * 0.5f, r * 0.5f), Size(r, r), style = Stroke(r * 0.2f, cap = StrokeCap.Round)) } } }
            Choice(stringResource(R.string.arena_hat), null, { onChange(b.copy(hat = turn(hats, b.hat, -1))) }, { onChange(b.copy(hat = turn(hats, b.hat, 1))) }, hats.indexOf(b.hat), hats.size)
            Choice(stringResource(R.string.arena_foam), null, { onChange(b.copy(foam = turn(foams, b.foam, -1))) }, { onChange(b.copy(foam = turn(foams, b.foam, 1))) }, foams.indexOf(b.foam), foams.size)
            if (nextGift != null) { val left = nextGift - games; val label = stringResource(R.string.arena_gift)
                Row(Modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = label }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    // un tour de piste par match à jouer avant le prochain cadeau
                    Canvas(Modifier.size(width = (left * 20).dp, height = 14.dp)) { val r = size.height / 2f; for (i in 0 until left) drawCircle(Color(0x803B2C20), r * 0.7f, Offset(10.dp.toPx() + i * 20.dp.toPx(), r), style = Stroke(r * 0.28f)) }
                    Canvas(Modifier.size(26.dp)) { gift() } } }
        }
    }
}
@Composable
private fun Choice(title: String, value: String?, onLeft: () -> Unit, onRight: () -> Unit, at: Int = 0, of: Int = 0) {
    Row(Modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
        for (k in 0..1) { if (k == 1) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { QuizText(title, maxSp = 14f, color = ArenaInk.copy(alpha = 0.70f)); if (value != null) QuizText(value, maxSp = 19f, color = ArenaInk)
                else Canvas(Modifier.padding(top = 6.dp).size(width = (of * 15).dp, height = 14.dp)) { val r = size.height / 2f; for (i in 0 until of) drawCircle(if (i == at) Color(0xFFD27A2A) else Color(0x403B2C20), r * (if (i == at) 0.92f else 0.55f), Offset(size.width * (i + 0.5f) / of, r)) } }
            Canvas(Modifier.size(48.dp).semantics { contentDescription = title + if (k == 0) " <" else " >" }.clickable(remember { TAPS }, null, role = Role.Button, onClick = if (k == 0) onLeft else onRight)) { val r = size.minDimension / 2f; drawCircle(Color(0xFF3F8A6B), r * 0.92f); val d = if (k == 0) -1f else 1f; drawPath(Path().apply { moveTo(center.x - d * r * 0.18f, center.y - r * 0.38f); lineTo(center.x + d * r * 0.22f, center.y); lineTo(center.x - d * r * 0.18f, center.y + r * 0.38f) }, Color.White, style = Stroke(r * 0.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
    }
}

// ---------------------------------------------------------------------------
// Le livre des pouvoirs
// ---------------------------------------------------------------------------
@Composable
private fun Book(wide: Boolean, h: Dp, l: Learning, mine: List<Power>, onPick: (Power) -> Unit, onQuiz: (String) -> Unit) {
    val all = remember(l) { (Power.entries.filter { l.level(it) > 0 } + Power.entries.filter { l.level(it) == 0 && ArenaProgress.shown(it) }.sortedBy { it.missing(l.words(it)) }) }
    Box(Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 58.dp), contentAlignment = if (wide) Alignment.TopEnd else Alignment.BottomCenter) {
        Column((if (wide) Modifier.fillMaxWidth(0.66f).fillMaxHeight() else Modifier.fillMaxWidth().widthIn(max = 720.dp).fillMaxHeight(if (h < 700.dp) 0.74f else 0.76f)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.menuGlass(16.dp).padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuizText(stringResource(R.string.arena_pick3), maxSp = 16f, color = ArenaInk, modifier = Modifier.weight(1f, fill = false))
                for (i in 0 until ArenaRules.CARRIED) Box(Modifier.size(38.dp).background(Color(0xFFFAEFD2), CircleShape).border(2.dp, if (i < mine.size) Color(0xFFD99A2B) else Color(0x553B2C20), CircleShape), contentAlignment = Alignment.Center) { mine.getOrNull(i)?.let { Image(painterResource(it.icon), null, Modifier.size(28.dp)) } }
            }
            LazyVerticalGrid(GridCells.Adaptive(152.dp), Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(bottom = 14.dp, top = 2.dp)) {
                items(all, key = { it.key }) { p -> PowerCard(l, p, p in mine) { if (l.level(p) > 0) onPick(p) else onQuiz(p.route) } }
            }
        }
    }
}
@Composable
private fun PowerCard(l: Learning, p: Power, on: Boolean, onClick: () -> Unit) {
    val lv = l.level(p); val known = lv > 0
    Column(Modifier.fillMaxWidth().quizPaper(90 + p.ordinal, 20.dp, color = if (on) Color(0xFFF6DF9E) else if (known) Color(0xFFFBF5E6) else Color(0xFFE3DED0), lift = if (known) 5.dp else 2.dp).then(if (on) Modifier.border(3.dp, Color(0xFFD99A2B), RoundedCornerShape(20.dp)) else Modifier)
        .clickable(remember { TAPS }, null, role = Role.Button, onClick = onClick).padding(horizontal = 9.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Image(painterResource(p.icon), null, Modifier.size(46.dp).alpha(if (known) 1f else 0.75f))
            if (known) Canvas(Modifier.size(58.dp, 20.dp)) { for (k in 0 until 3) quizStar(Offset(size.width * (k + 0.5f) / 3f, center.y), size.height * 0.44f, k < lv || p == Power.START) }
            else Box(Modifier.size(34.dp).background(GREEN, CircleShape).border(2.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) { Canvas(Modifier.size(13.dp)) { play() } }
        }
        QuizText(stringResource(p.label), maxSp = 16f, maxLines = 2, color = if (known) ArenaInk else ArenaInk.copy(alpha = 0.78f), modifier = Modifier.height(38.dp))
        if (p == Power.START) QuizText(stringResource(R.string.arena_since_ever), maxSp = 12f, color = ArenaInk.copy(alpha = 0.7f)) else { QuizText(stringResource(p.lesson), maxSp = 13f, color = Color(0xFF2F7560)); if (p.missing(l.words(p)) > 0) Dots(l, p, 9.dp) else Spacer(Modifier.height(9.dp)) }
    }
}

// ---------------------------------------------------------------------------
// Fin de match, cadeaux
// ---------------------------------------------------------------------------
@Composable
private fun End(d: Done, l: Learning, wide: Boolean, onTop: (Float) -> Unit, onAgain: () -> Unit, onHome: () -> Unit, onOpenReward: (String) -> Unit, onQuiz: (String) -> Unit) {
    val title = stringResource(if (d.won) R.string.arena_won else R.string.arena_lost); val next = remember(l) { l.nearest { ArenaProgress.shown(it) } }
    val goal = remember { Settings.coins.intValue.let { now -> Rewards.justWithinReach(shopGoals(), now - d.coins, now) } }
    val prize = remember(d) { com.goodbrainrot.app.ui.RewardParty(d.coins, goal, emptyList(), if (d.won) com.goodbrainrot.app.ui.fx.Party.MEDIUM else com.goodbrainrot.app.ui.fx.Party.SMALL) }
    com.goodbrainrot.app.ui.RunRewardParty(prize, 1100L)
    LaunchedEffect(Unit) { if (ARENA_SOUNDS_NEW) ArenaSound.say { end(it, d.won) } else Sfx.play(if (d.won) "vv_victory" else "vv_success", 0.8f); delay(500); Tts.speak(title) }
    if (d.won) PaperRain(Modifier.bleed().fillMaxSize())
    BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp), contentAlignment = if (wide) Alignment.CenterEnd else Alignment.BottomCenter) {
        val low = maxHeight < 400.dp; val view = androidx.compose.ui.platform.LocalView.current
        Column(Modifier.onGloballyPositioned { val all = view.height; if (all > 0) onTop(it.boundsInWindow().top / all) }.then(if (wide) Modifier.fillMaxWidth(if (maxWidth < 660.dp) 0.67f else 0.52f).widthIn(max = 480.dp) else Modifier.fillMaxWidth().widthIn(max = 560.dp)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (low) 6.dp else 11.dp)) {
            PaperTitle(title, Modifier.fillMaxWidth().height(if (low) 52.dp else 80.dp))
            Row(Modifier.quizPaper(101, 20.dp, lift = 5.dp).padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.size(30.dp)) { clap() }; QuizText(stringResource(R.string.arena_bravos), maxSp = 17f, color = ArenaInk, modifier = Modifier.weight(1f, fill = false)); QuizText("${d.bravos}", maxSp = 25f, color = Color(0xFFA94E22))
                if (d.best) Canvas(Modifier.size(28.dp)) { quizStar(center, size.width * 0.46f, true) }
            }
            if (d.gift) Row(Modifier.quizPaper(103, 18.dp, color = Color(0xFFF3E2C4), lift = 4.dp).clickable(remember { TAPS }, null, onClick = onHome).padding(horizontal = 14.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) { Canvas(Modifier.size(28.dp)) { gift() }; QuizText(stringResource(R.string.arena_new_gift), maxSp = 17f, color = ArenaInk) }
            else if (next != null && !low) NextPower(l, next, Modifier.fillMaxWidth()) { onQuiz(next.route) }
            RewardStrip(prize, Modifier.fillMaxWidth(), if (low) 50.dp else 58.dp, onGoal = { onOpenReward(it.route) }, onAlbum = { onOpenReward(Routes.album()) })
            Row(Modifier.fillMaxWidth().height(if (low) 52.dp else 62.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { EndButton(stringResource(R.string.back), false, 500, Modifier.weight(0.8f).fillMaxHeight(), onClick = onHome); EndButton(stringResource(R.string.arena_next_match), true, 300, Modifier.weight(1.3f).fillMaxHeight(), com.goodbrainrot.app.ui.EndIcon.NEXT, onAgain) }
        }
    }
}

@Composable
private fun PartyCard(p: Party, wide: Boolean, onOk: () -> Unit) = androidx.compose.runtime.key(p) {
    val pop = remember { Animatable(0f) }; val title = stringResource(if (p.power == null) R.string.arena_grown else if (p.level > 1) R.string.arena_stronger else R.string.arena_new_power); val name = p.power?.let { stringResource(it.label) } ?: ""
    LaunchedEffect(Unit) { if (ARENA_SOUNDS_NEW) ArenaSound.say { gift(it) } else Sfx.play("vv_fanfare2", 0.7f); Tts.speak(if (name.isEmpty()) title else "$title $name"); pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)) }
    Box(Modifier.bleed().fillMaxSize().background(Color(0x59203050)).clickable(remember { TAPS }, null, onClick = onOk), contentAlignment = Alignment.Center) {
        PaperRain(Modifier.fillMaxSize())
        Column(Modifier.padding(18.dp).widthIn(max = 420.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.quizPaper(111, 30.dp, color = Color(0xFFFBF5E6), lift = 10.dp).padding(horizontal = 20.dp, vertical = if (wide) 10.dp else 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (wide) 6.dp else 12.dp)) {
            QuizText(title, maxSp = 28f, color = Color(0xFFA94E22))
            if (p.power != null) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Image(painterResource(p.power.icon), null, Modifier.size(if (wide) 66.dp else 92.dp)); QuizText(name, maxSp = 24f, maxLines = 2, color = ArenaInk, modifier = Modifier.weight(1f, fill = false)) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { QuizText(stringResource(R.string.arena_learnt_with), maxSp = 15f, color = ArenaInk.copy(alpha = 0.72f), modifier = Modifier.weight(1f, fill = false)); QuizText(stringResource(p.power.lesson), maxSp = 17f, color = Color(0xFF2F7560), modifier = Modifier.weight(1f, fill = false)) } }
            else Canvas(Modifier.size(if (wide) 70.dp else 100.dp)) { grow() }
            Box(Modifier.size(64.dp).shadow(5.dp, CircleShape).background(GREEN, CircleShape).border(3.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) { Canvas(Modifier.size(28.dp)) { val w = size.width; drawPath(Path().apply { moveTo(w * 0.12f, w * 0.52f); lineTo(w * 0.40f, w * 0.80f); lineTo(w * 0.90f, w * 0.22f) }, Color.White, style = Stroke(w * 0.17f, cap = StrokeCap.Round, join = StrokeJoin.Round)) } }
        }
    }
}

/** Trois balles qui rebondissent le temps de gonfler le rond. */
@Composable
private fun Bouncing() {
    val t = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) { while (true) androidx.compose.runtime.withFrameNanos { t.floatValue = it / 1e9f % 1000f } }
    Canvas(Modifier.size(110.dp, 60.dp)) { val cs = listOf(Color(0xFFB4512A), Color(0xFFD99A2B), Color(0xFF86AC52)); for (k in 0..2) drawCircle(cs[k], 11.dp.toPx(), Offset(size.width * (k + 0.5f) / 3f, size.height - 12.dp.toPx() - kotlin.math.abs(sin(t.floatValue * 5f - k * 0.7f)) * 30.dp.toPx())) }
}

// ---------------------------------------------------------------------------
// Pictogrammes
// ---------------------------------------------------------------------------
private fun DrawScope.play() { val w = size.width; drawPath(Path().apply { moveTo(w * 0.24f, w * 0.10f); lineTo(w * 0.92f, w * 0.5f); lineTo(w * 0.24f, w * 0.90f); close() }, Color.White); drawPath(Path().apply { moveTo(w * 0.24f, w * 0.10f); lineTo(w * 0.92f, w * 0.5f); lineTo(w * 0.24f, w * 0.90f); close() }, Color.White, style = Stroke(w * 0.14f, join = StrokeJoin.Round)) }
private fun DrawScope.hanger() { val w = size.width; val c = Color(0xFFB4512A); val s = Stroke(w * 0.10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawPath(Path().apply { moveTo(w * 0.28f, w * 0.22f); lineTo(w * 0.06f, w * 0.40f); lineTo(w * 0.18f, w * 0.56f); lineTo(w * 0.28f, w * 0.50f); lineTo(w * 0.28f, w * 0.92f); lineTo(w * 0.72f, w * 0.92f); lineTo(w * 0.72f, w * 0.50f); lineTo(w * 0.82f, w * 0.56f); lineTo(w * 0.94f, w * 0.40f); lineTo(w * 0.72f, w * 0.22f); quadraticTo(w * 0.5f, w * 0.42f, w * 0.28f, w * 0.22f); close() }.also { drawPath(it, c); drawPath(it, Color(0xFF7E351A), style = Stroke(w * 0.05f, join = StrokeJoin.Round)) }, Color.Transparent, style = s); quizStar(Offset(w * 0.5f, w * 0.66f), w * 0.13f, true) }
private fun DrawScope.spark() { val w = size.width; Path().apply { moveTo(w * 0.60f, w * 0.04f); lineTo(w * 0.16f, w * 0.56f); lineTo(w * 0.46f, w * 0.56f); lineTo(w * 0.36f, w * 0.96f); lineTo(w * 0.84f, w * 0.40f); lineTo(w * 0.53f, w * 0.40f); close() }.let { drawPath(it, Color(0xFFE08A00), style = Stroke(w * 0.10f, join = StrokeJoin.Round)); drawPath(it, Color(0xFFFFCB2E)) } }
private fun DrawScope.crown() { val w = size.width; Path().apply { moveTo(w * 0.08f, w * 0.26f); lineTo(w * 0.30f, w * 0.54f); lineTo(w * 0.50f, w * 0.14f); lineTo(w * 0.70f, w * 0.54f); lineTo(w * 0.92f, w * 0.26f); lineTo(w * 0.82f, w * 0.86f); lineTo(w * 0.18f, w * 0.86f); close() }.let { drawPath(it, Color(0xFFFFD84A)); drawPath(it, Color.White, style = Stroke(w * 0.07f, join = StrokeJoin.Round)) } }
private fun DrawScope.gift() { val w = size.width; drawRoundRect(Color(0xFFB4512A), Offset(w * 0.12f, w * 0.42f), Size(w * 0.76f, w * 0.52f), CornerRadius(w * 0.08f)); drawRoundRect(Color(0xFFC9683C), Offset(w * 0.05f, w * 0.28f), Size(w * 0.90f, w * 0.20f), CornerRadius(w * 0.06f)); drawRect(Color(0xFFFFD84A), Offset(w * 0.43f, w * 0.28f), Size(w * 0.14f, w * 0.66f)); for (k in intArrayOf(-1, 1)) rotate(k * 28f, Offset(w * 0.5f, w * 0.26f)) { drawOval(Color(0xFFD99A2B), Offset(w * 0.5f + k * w * 0.16f - w * 0.16f, w * 0.10f), Size(w * 0.32f, w * 0.17f), style = Stroke(w * 0.075f)) } }
private fun DrawScope.clap() { val w = size.width; for (k in 0 until 8) { val a = k * PI.toFloat() / 4f; drawLine(Color(0xFFD99A2B), Offset(w * 0.5f + cos(a) * w * 0.34f, w * 0.5f + sin(a) * w * 0.34f), Offset(w * 0.5f + cos(a) * w * 0.47f, w * 0.5f + sin(a) * w * 0.47f), w * 0.07f, StrokeCap.Round) }; quizStar(center, w * 0.27f, true) }
private fun DrawScope.grow() { val w = size.width; for (k in 0..2) { val r = w * (0.09f + 0.06f * k); val x = w * (0.14f + 0.29f * k); drawRoundRect(listOf(Color(0xFFD99A2B), Color(0xFF86AC52), Color(0xFF8A5A38))[k], Offset(x - r, w * 0.92f - r * 3.6f), Size(r * 2f, r * 3.6f), CornerRadius(r)); drawCircle(Color.White, r * 0.26f, Offset(x - r * 0.36f, w * 0.92f - r * 2.7f)); drawCircle(Color.White, r * 0.26f, Offset(x + r * 0.36f, w * 0.92f - r * 2.7f)); drawCircle(ArenaInk, r * 0.15f, Offset(x - r * 0.36f, w * 0.92f - r * 2.7f)); drawCircle(ArenaInk, r * 0.15f, Offset(x + r * 0.36f, w * 0.92f - r * 2.7f)) } }

/** Forêts peintes derrière l'arène (voir Backdrop). */
private fun painted(context: android.content.Context, name: String): com.goodbrainrot.app.ui.garden.STex? {
    val id = when (name) { "arena_clairiere_p" -> R.drawable.arena_clairiere_p; "arena_clairiere_l" -> R.drawable.arena_clairiere_l; "arena_jardin_p" -> R.drawable.arena_jardin_p; "arena_jardin_l" -> R.drawable.arena_jardin_l; else -> return null }
    return try { val b = android.graphics.BitmapFactory.decodeResource(context.resources, id, android.graphics.BitmapFactory.Options().apply { inScaled = false }) ?: return null
        val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); val t = com.goodbrainrot.app.ui.garden.STex.of(b.width, b.height, px, false); b.recycle(); t } catch (_: OutOfMemoryError) { null }
}
