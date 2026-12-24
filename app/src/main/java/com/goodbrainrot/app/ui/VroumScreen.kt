package com.goodbrainrot.app.ui

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.data.VehicleSounds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
// Vroum Vrouuuuuuum — jeu de voiture 2D/3D pour les 5-7 ans.
// Modèle de jeu en MÈTRES (z devant la caméra, x latéral, y hauteur), rendu VRAI 3D
// OpenGL ES dans VroumGl.kt, menus/HUD Compose au design « appli enfants » moderne.
// Flux : choix du bolide -> choix de la route -> décompte 3-2-1 -> partie.
// ===========================================================================


private enum class VPhase { INTRO, TITLE, MODE, SELECT, LEVEL, PLAYING, KART, DUEL, CLEAR, END, CUP_END, ALBUM }

/**
 * Images des écrans de Vroum, décodées hors du fil principal et à la demande (voir [ArtList]) : le jeu s'ouvre tout de
 * suite, et des vingt illustrations de circuits, seules celles qu'on voit et leurs voisines sont en mémoire.
 */
internal class VSprites(ctx: android.content.Context, scope: kotlinx.coroutines.CoroutineScope, hero: Int) {
    private val res = ctx.resources
    private val find: (String) -> Int = { ctx.drawableId(it) }
    private val screenW = minOf(res.displayMetrics.widthPixels, res.displayMetrics.heightPixels)
    /** bolides vus de dos (barres de points) */
    val vehicles = ArtList(res, scope, VEHICLES.map { v -> find("vr_${v.key}").let { if (it != 0) it else find("vv_${v.key}") } })
    /** bolides vus de FACE (garage, photo finish), de dos si l'image de face n'existe pas */
    val fronts = ArtList(res, scope, VEHICLES.map { v -> find("vf_${v.key}").let { if (it != 0) it else find("vr_${v.key}") } }, readable = true)
    /** couleur dominante de chaque bolide (base des pastilles de peinture du garage), connue dès que son image est là */
    val paintBase = androidx.compose.runtime.mutableStateListOf<Color>().apply { repeat(VEHICLES.size) { add(V_PINK) } }
    /** icônes des objets (case d'objet du HUD) */
    val items = ArtList(res, scope, VWeapon.values().map { if (it.tex.isEmpty()) 0 else find(it.tex) })
    private val wide = ArtList(res, scope, listOf(find("vv_title"), find("vv_village")), keep = 1)
    val title: ImageBitmap? get() = wide.getOrNull(0)
    val village: ImageBitmap? get() = wide.getOrNull(1)
    private val cardIds = THEMES.map { t -> find(t.card).let { if (it != 0) it else find("vv_title") } }
    /** illustrations des circuits en grand : celle au centre et ses voisines */
    val cards = ArtList(res, scope, cardIds, keep = 6)
    /** les mêmes en vignettes (coupes, album) */
    val thumbs = ArtList(res, scope, cardIds, keep = 20, wantPx = screenW * 33 / 100)
    /** trophées des coupes du Championnat */
    val cups = ArtList(res, scope, CUPS.map { find("vv_cup_${it.key}") })
    /** petits décors plantés sur la carte du monde */
    val mapMarks = ArtList(res, scope, vroumMapSprites().map(find), wantPx = screenW / 6)
    /** îles, nuages et mer de la carte du monde */
    val map = VMapArt(scope) { mapMarks.warmAll() }
    /** images de l'album d'autocollants */
    private val stickerNames = vroumStickerPool()
    private val stickers = ArtList(res, scope, stickerNames.map(find), wantPx = screenW / 6)
    fun sticker(name: String): ImageBitmap? = stickers.getOrNull(stickerNames.indexOf(name))

    init {
        // d'abord le bolide du joueur (écran titre), puis ce que montrent les premiers menus
        fronts.warm(hero)
        cups.warmAll(); wide.warm(0); fronts.warmAll()
        for (i in VEHICLES.indices) scope.launch {
            val img = androidx.compose.runtime.snapshotFlow { fronts.getOrNull(i) }.first { it != null }
            paintBase[i] = kotlinx.coroutines.withContext(ArtDecoder) { dominantColor(img) }
        }
        items.warmAll()
    }
}

// ---------------------------------------------------------------------------
// Écran
// ---------------------------------------------------------------------------

@Composable
fun VroumScreen(onBack: () -> Unit, garage: String? = null) {
    androidx.compose.runtime.LaunchedEffect(Unit) { com.goodbrainrot.app.audio.Sfx.prefer("vv_") }
    val ctx = LocalContext.current
    // à l'entrée : le générique (une tape le passe), puis l'écran titre, puis le menu des modes
    // ([garage] : on vient chercher ce bolide, le garage s'ouvre directement dessus)
    val wanted = remember { VEHICLES.indexOfFirst { it.key == garage } }
    var phase by remember { mutableStateOf(if (wanted >= 0) VPhase.SELECT else VPhase.INTRO) }
    // menu façon Mario Kart : mode de jeu, nombre de joueurs, bolide(s), puis coupe ou circuit
    var mode by remember { mutableStateOf(VMode.CUP) }
    var kartTrack by remember { mutableIntStateOf(0) }      // course en 3D : circuit choisi
    var players by remember { mutableIntStateOf(1) }
    var garageStep by remember { mutableIntStateOf(1) }      // 1 = bolide du joueur 1, 2 = bolide du joueur 2
    var vehicle2 by remember { mutableIntStateOf(1) }
    // championnat : coupe en cours, n° de course (0..3), étoiles et scores des courses déjà faites
    var cupIdx by remember { mutableIntStateOf(0) }
    var cupRace by remember { mutableIntStateOf(0) }
    val cupStars = remember { IntArray(4) }; val cupScores = remember { IntArray(4) }
    // peloton de la coupe : les mêmes 7 concurrents sur les 4 courses (du plus fort au plus faible), points par place
    var cupCast by remember { mutableStateOf(IntArray(0)) }
    val cupPts = remember { IntArray(8) }                     // 0..6 = concurrents, 7 = joueur
    var cupRows by remember { mutableStateOf<List<VStandRow>>(emptyList()) }
    // le dernier bolide choisi (s'il est toujours à nous) : vedette du générique et de l'écran titre
    var vehicle by remember { mutableIntStateOf(if (wanted >= 0) wanted else Settings.vroumVehicle.intValue.let { if (it in VEHICLES.indices && vroumOwnsVehicle(it, Settings.vroumOwned.value)) it else 0 }) }
    val artScope = rememberCoroutineScope()
    val spr = remember { VSprites(ctx, artScope, vehicle) }
    var endless by remember { mutableStateOf(false) }
    var duelMode by remember { mutableStateOf(false) }     // mode 2 joueurs sur écran partagé
    var diff by remember { mutableIntStateOf(Settings.vroumDifficulty()) }          // 0 facile, 1 moyen, 2 difficile
    // tutoriel de la première partie : 0 changer de voie, 1 sauter, 2 bonus/dangers, -1 fini
    var tutoStep by remember { mutableIntStateOf(if (Settings.vroumTutoSeen.value) -1 else 0) }
    var themeIdx by remember { mutableIntStateOf(0) }      // circuit : forêt, nuit, volcan, Tokyo, neige
    var runToken by remember { mutableIntStateOf(0) }
    var tick by remember { mutableIntStateOf(0) }
    var countdown by remember { mutableIntStateOf(-1) }    // 3,2,1 puis 0 = GO affiché brièvement, -1 = rien
    val synthRes = remember { ctx.resources.getIdentifier("vv_synth", "raw", ctx.packageName) }
    val introRes = remember { ctx.resources.getIdentifier("vv_intro", "raw", ctx.packageName) }
    // GÉNÉRIQUE 3D : même vue pour le générique, le fond vivant de l'écran titre et celui du menu des modes
    val cine = remember { VroumCineView(ctx, vehicle, vroumPaintOf(vehicle, Settings.vroumLook.value).hue, introRes) }
    if (wanted >= 0) LaunchedEffect(Unit) { cine.renderer.ambient = true }
    var logoSince by remember { mutableStateOf(0f) }
    fun toTitle(natural: Boolean) {
        if (phase != VPhase.INTRO) return
        cine.renderer.ambient = true
        logoSince = if (natural) VCine.END - VCine.SLAM else 0f
        phase = VPhase.TITLE
    }
    val frenzyRes = remember { ctx.resources.getIdentifier("vv_frenzy", "raw", ctx.packageName) }
    val boostRes = remember { ctx.resources.getIdentifier("vv_boost", "raw", ctx.packageName).let { if (it != 0) it else ctx.resources.getIdentifier("vv_frenzy", "raw", ctx.packageName) } }
    val gameKey = if (endless) HighScores.Games.VROUM_ENDLESS else HighScores.Games.VROUM
    val controller = remember(runToken, gameKey) { ArcadeController(gameKey, 0, withLevels = false, speedRamp = false) }
    val trickLabel = stringResource(R.string.vroum_trick); val cannonLabel = stringResource(R.string.vroum_cannons)
    val lanesLabel = stringResource(R.string.vroum_lanes); val superLabel = stringResource(R.string.vroum_superboost)
    val jumpedLabel = stringResource(R.string.vroum_jumped)
    val nearLabel = stringResource(R.string.vroum_near); val maxLabel = stringResource(R.string.vroum_flow_max)
    val vLabels = listOf(R.string.vroum_takedown, R.string.vroum_strike, R.string.vroum_revenge, R.string.vroum_stomp, R.string.vroum_crash, R.string.vroum_shove,
        R.string.vroum_ghost, R.string.vroum_wind, R.string.vroum_w_bomb, R.string.vroum_w_laser, R.string.vroum_w_flame, R.string.vroum_w_magnet, R.string.vroum_w_shield, R.string.vroum_rocket, R.string.vroum_finish, R.string.vroum_draft, R.string.vroum_final_stretch, R.string.vroum_flip).map { stringResource(it) }
    // tous les libellés traduits d'une partie (solo comme duel)
    val applyLabels: (VroumGame) -> Unit = { g ->
        g.lanesLabel = lanesLabel; g.superLabel = superLabel; g.jumpedLabel = jumpedLabel; g.nearLabel = nearLabel; g.maxLabel = maxLabel
        g.takedownLabel = vLabels[0]; g.strikeLabel = vLabels[1]; g.revengeLabel = vLabels[2]; g.stompLabel = vLabels[3]; g.crashLabel = vLabels[4]
        g.shoveLabel = vLabels[5]; g.ghostLabel = vLabels[6]; g.windLabel = vLabels[7]; g.weaponLabels = vLabels.subList(8, 13); g.rocketLabel = vLabels[13]
        g.finishLabel = vLabels[14]; g.draftLabel = vLabels[15]; g.stretchLabel = vLabels[16]; g.flipLabel = vLabels[17]
        g.setDef?.let { d -> g.setLabel = ctx.getString(d.labelRes) }
        g.bossLabel = ctx.getString(R.string.vroum_boss); g.forkBonus = ctx.getString(R.string.vroum_fork_bonus); g.forkCalm = ctx.getString(R.string.vroum_fork_calm)
    }
    val game = remember(runToken) {
        if (phase != VPhase.PLAYING) null
        else VroumGame(endless, vehicle, diff, THEMES[themeIdx], trickLabel, cannonLabel,
            cast = if (mode == VMode.CUP && cupCast.size == 7) cupCast else null,
            // le RIVAL de la coupe colle à notre score : il pousse si on le distance au classement, il lève le pied s'il s'envole
            rivalBoost = if (mode == VMode.CUP) 1f + ((cupPts[7] - cupPts[0]) / 8f).coerceIn(-1f, 1f) * 0.025f else 1f,
            trial = mode == VMode.RACE && VroumOpts.trial, mirror = VroumOpts.mirror, turbo = VroumOpts.turbo, boss = mode == VMode.CUP && cupRace == 3).also { g ->
            applyLabels(g)
            g.trail = vroumTrailIdx(Settings.vroumLook.value); g.paintHue = vroumPaintOf(vehicle, Settings.vroumLook.value).hue
            // charge le fantôme pour ce circuit / cette difficulté : meilleur temps en Course, distance max en Arcade
            Settings.vroumGhost((if (endless) "${THEMES[themeIdx].key}_a$diff" else "${THEMES[themeIdx].key}_$diff") + (if (VroumOpts.turbo) "t" else ""))?.let { s ->
                val p = s.split(";")
                if (p.size >= 3) {
                    g.ghostVeh = p[0].toIntOrNull() ?: -1
                    g.ghostTime = p[1].toFloatOrNull() ?: 0f
                    val pts = p[2].split(",")
                    val d = IntArray(pts.size); val l = IntArray(pts.size)
                    pts.forEachIndexed { i, t -> val q = t.split(":"); d[i] = q[0].toIntOrNull() ?: 0; l[i] = q.getOrNull(1)?.toIntOrNull() ?: 1 }
                    if (d.size > 8) { g.ghostD = d; g.ghostL = l }
                }
            }
        }
    }
    val glView = remember(game) { game?.let { VroumGlView(ctx, it) } }

    // le film et les courses se regardent aussi sans toucher : jamais de cadence réduite
    KeepFullFrameRate(phase == VPhase.INTRO || phase == VPhase.PLAYING || phase == VPhase.DUEL)
    DisposableEffect(Unit) { onDispose { GameMusic.stop(); VehicleSounds.stop(); AnimalSoundPlayer.stop() } }
    DisposableEffect(glView) { onDispose { glView?.onPause() } }
    // économie de batterie : met le thread GL en pause quand l'app passe en arrière-plan (écran éteint, home…)
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    // flux en boucle de la course en cours (moteur, hurlement du boost) : MainActivity.onPause les met en pause
    // (SoundEngine.stopAll -> SoundPool.autoPause) et rien ne les relançait — au retour dans l'app la course
    // reprenait sans moteur. On les reprend tels quels (même flux : pas de doublon).
    val raceLoops = remember { IntArray(2) }
    DisposableEffect(glView, lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> { glView?.onPause(); cine.onPause() }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> { glView?.onResume(); cine.onResume(); raceLoops.forEach { Sfx.resumeStream(it) } }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(phase) {
        if (mode == VMode.CUP && phase == VPhase.SELECT) spr.map.paint(cupIdx)      // la carte du monde se peint pendant qu'on choisit son bolide
        glView?.renderer?.paused = phase != VPhase.PLAYING
        if (phase != VPhase.PLAYING) GameMusic.setSpeed(1f)
        // menus : synthwave ; course à 2 joueurs : la musique du circuit, comme en solo
        val duelRes = if (phase == VPhase.DUEL) ctx.resources.getIdentifier(vroumMusicKey(THEMES[themeIdx].key), "raw", ctx.packageName) else 0
        // générique : sa bande-son montée (le film se cale dessus) ; ensuite la synthwave des menus
        if (phase == VPhase.INTRO) { /* lancée par le générique dès que la 3D est prête */ }
        else if (phase != VPhase.PLAYING) { val r = if (duelRes != 0) duelRes else synthRes; if (r != 0) GameMusic.playRes(ctx, r) }
        // le fond 3D ne tourne en continu que lorsqu'il se voit (générique, titre, menu des modes)
        // l'illustration que montrera l'écran de fin (et celle de la course suivante de la coupe) se prépare pendant la course
        if (phase == VPhase.PLAYING) {
            if (themeIdx == 0) spr.village
            if (mode == VMode.CUP) spr.vehicles.warmAll()
            if (mode == VMode.CUP && cupRace < 3) spr.cards.warm(cupThemeIdx(CUPS[cupIdx], cupRace + 1))
        }
        cine.renderMode = if (phase == VPhase.INTRO || phase == VPhase.TITLE || phase == VPhase.MODE) android.opengl.GLSurfaceView.RENDERMODE_CONTINUOUSLY else android.opengl.GLSurfaceView.RENDERMODE_WHEN_DIRTY
    }

    val cheers = listOf(R.string.vroum_cheer1, R.string.vroum_cheer2, R.string.vroum_cheer3)
    // Résultat de la partie (écran enfant : étoiles + confettis, pas de saisie de nom façon arcade)
    var resScore by remember { mutableIntStateOf(0) }
    var resDist by remember { mutableIntStateOf(0) }
    var resCleared by remember { mutableStateOf(false) }
    var resRecord by remember { mutableStateOf(false) }
    var resTimeUp by remember { mutableStateOf(false) }
    var resTakedowns by remember { mutableIntStateOf(0) }
    var resPlace by remember { mutableIntStateOf(0) }
    var resCoins by remember { mutableIntStateOf(0) }
    var resRankUp by remember { mutableIntStateOf(-1) }
    var resFresh by remember { mutableStateOf<List<Int>>(emptyList()) }       // missions réussies à l'instant
    var resMedal by remember { mutableIntStateOf(-1) }       // contre-la-montre : 0 rien, 1 bronze, 2 argent, 3 or (-1 = autre mode)
    var resTime by remember { mutableStateOf<String?>(null) }
    var resBoss by remember { mutableStateOf(false) }
    var cupChest by remember { mutableStateOf<VChest?>(null) }
    // retour Android : une étape en arrière, comme le bouton à l'écran (on ne quitte le jeu que depuis l'écran des modes)
    androidx.activity.compose.BackHandler(enabled = phase != VPhase.TITLE && phase != VPhase.PLAYING) {
        when (phase) {
            VPhase.INTRO -> toTitle(false)
            VPhase.MODE -> { SoundEngine.playVvUiBack(); phase = VPhase.TITLE }
            VPhase.ALBUM -> { SoundEngine.playVvUiBack(); phase = VPhase.MODE }
            VPhase.SELECT -> { SoundEngine.playVvUiBack(); if (garageStep == 2) garageStep = 1 else phase = VPhase.MODE }
            VPhase.LEVEL -> { SoundEngine.playVvUiBack(); garageStep = if (duelMode) 2 else 1; phase = VPhase.SELECT }
            VPhase.KART -> { SoundEngine.playVvUiBack(); GameMusic.stop(); phase = VPhase.LEVEL }
            else -> { SoundEngine.playVvUiBack(); phase = VPhase.LEVEL }
        }
    }
    val pause = rememberGamePause(phase == VPhase.PLAYING)
    LaunchedEffect(pause.open) { if (!pause.open) raceLoops.forEach { Sfx.resumeStream(it) } }   // (le moteur repart avec la course)
    var resResults by remember { mutableStateOf<List<VResult>>(emptyList()) }
    fun startCupField() {
        cupCast = VEHICLES.indices.filter { it != vehicle }.shuffled(Random(cupIdx * 131L + vehicle * 7L + diff)).take(7).toIntArray()
        cupPts.fill(0); cupRows = emptyList()
    }
    /** Fin d'une course en 3D : mêmes pièces, mêmes étoiles et même écran de fin que les autres courses. */
    fun finishKart(g: com.goodbrainrot.app.ui.kart.KartGame) {
        resPlace = g.place; resResults = g.results; resCleared = true; resTimeUp = false; resTakedowns = 0; resMedal = -1; resTime = null; resBoss = false; resFresh = emptyList()
        resDist = g.goal.toInt(); resScore = VROUM_PLACE_BONUS[(g.place - 1).coerceIn(0, 7)] * (diff + 1) + g.coins * 50 + g.tricks * 200
        resCoins = vroumRaceCoins(g.coins / 2, g.place, false, 0)   // les pièces en volume sont deux fois plus nombreuses que sur les autres circuits
        val rankBefore = vroumRank(Settings.vroumCoinsTotal.intValue); Settings.addVroumCoins(resCoins)
        resRankUp = vroumRank(Settings.vroumCoinsTotal.intValue).let { if (it > rankBefore) it else -1 }
        val key = com.goodbrainrot.app.ui.kart.kartKey(kartTrack, diff); resRecord = diff >= 1 && resScore > HighScores.best(key)
        if (diff >= 1) HighScores.record(key, resScore)
        Settings.setVroumStars(key, vroumStarCount(false, true, resScore, resDist, diff, resPlace))
        Settings.setVroumEndlessUnlocked(true)
        phase = VPhase.CLEAR
    }
    fun finishRun(g: VroumGame, cleared: Boolean) {
        // la distance affichée s'arrête à la ligne (le bolide roule encore jusqu'aux tribunes après l'avoir franchie)
        resScore = g.score; resDist = if (cleared) VroumGame.LEVEL_LEN.toInt() else g.dist.toInt(); resCleared = cleared; resTimeUp = g.timeUp; resTakedowns = g.takedowns
        val raced = cleared && g.racers.isNotEmpty()
        resPlace = if (raced) g.place else 0; resResults = if (raced) g.raceResults() else emptyList()
        // pièces de la course : ramassées + prime de place ; elles alimentent le garage et le rang de pilote
        resCoins = vroumRaceCoins(g.coins, resPlace, g.endless, g.dist.toInt())
        resMedal = if (g.trial && cleared) g.trialMedal() else -1; resTime = if (g.trial && cleared) vroumTime(g.finishTime) else null; resBoss = g.bossBeaten
        if (resMedal > 0) resCoins += 10 * resMedal
        if (resBoss) resCoins += 80
        // missions du circuit : celles réussies pour la première fois rapportent des pièces ; les trois = la carte postale du circuit
        resFresh = emptyList()
        if (raced) {
            val fresh = ArrayList<Int>()
            vroumMissions(themeIdx).forEachIndexed { i, m -> val key = "${g.theme.key}_$i"; if (key !in Settings.vroumMissions.value && missionDone(m, g, resPlace)) { Settings.addVroumMission(key); fresh.add(i) } }
            resFresh = fresh; resCoins += MISSION_COINS * fresh.size
            if (fresh.isNotEmpty() && (0..2).all { "${g.theme.key}_$it" in Settings.vroumMissions.value }) Settings.addVroumSticker("c_${g.theme.key}")
        }
        val rankBefore = vroumRank(Settings.vroumCoinsTotal.intValue)
        Settings.addVroumCoins(resCoins)
        resRankUp = vroumRank(Settings.vroumCoinsTotal.intValue).let { if (it > rankBefore) it else -1 }
        val best = HighScores.best(gameKey)
        // le mode Facile (invincible) n'entre pas au tableau des records
        resRecord = g.diff >= 1 && g.score > 0 && g.score > best
        if (g.diff >= 1) HighScores.record(gameKey, g.score)
        // étoiles mémorisées par circuit + mode + difficulté (affichées sur les cartes)
        Settings.setVroumStars("${g.theme.key}_${if (g.endless) "a" else if (g.trial) "t" else "c"}${g.diff}", if (g.trial) g.trialMedal() else vroumStarCount(g.endless, cleared, g.score, g.dist.toInt(), g.diff, resPlace))
        // fantôme : en Course ma trace remplace l'ancienne si je finis plus vite ; en Arcade si je vais plus loin
        if (!g.endless && cleared) {
            val key = "${g.theme.key}_${g.diff}" + (if (g.turbo) "t" else "")
            val (d, l, time) = g.ghostRecording()
            val prevTime = Settings.vroumGhost(key)?.split(";")?.getOrNull(1)?.toFloatOrNull()
            if (d.size > 8 && (prevTime == null || time < prevTime))
                Settings.setVroumGhost(key, "${g.vehicle};${"%.2f".format(java.util.Locale.US, time)};" + d.indices.joinToString(",") { "${d[it]}:${l[it]}" })
        } else if (g.endless) {
            val key = "${g.theme.key}_a${g.diff}" + (if (g.turbo) "t" else "")
            val (d, l, _) = g.ghostRecording()
            val prevDist = Settings.vroumGhost(key)?.split(";")?.getOrNull(1)?.toFloatOrNull()
            if (d.size > 8 && (prevDist == null || g.dist > prevDist))
                Settings.setVroumGhost(key, "${g.vehicle};${"%.1f".format(java.util.Locale.US, g.dist)};" + d.indices.joinToString(",") { "${d[it]}:${l[it]}" })
        }
        if (tutoStep >= 0) { tutoStep = -1; Settings.setVroumTutoSeen(true) }
        if (mode == VMode.CUP) {
            cupStars[cupRace] = vroumStarCount(false, cleared, g.score, g.dist.toInt(), g.diff, resPlace); cupScores[cupRace] = g.score
            cupRows = cupStandings(cupPts, cupCast, vehicle, resResults)
            // dernière course : étoiles, trophée et coffre sont acquis dès l'arrivée (quitter avant le bilan ne fait rien perdre)
            if (cupRace == 3) {
                val rank = cupRows.indexOfFirst { it.me } + 1
                Settings.setVroumStars("cup_${CUPS[cupIdx].key}_$diff", cupRankStars(rank))
                if (rank == 1) Settings.addVroumSticker("t_${CUPS[cupIdx].key}")
                cupChest = rollChest()
            }
        }
        phase = VPhase.END
    }
    fun hornFor(v: Int) {
        val fallback = { SoundEngine.playRealHorn(if (v == 1 || v == 4) 0.7f else 1f); Unit }
        when (v) {
            0 -> VehicleSounds.play(ctx, "car", 1500L, fallback)
            2 -> VehicleSounds.play(ctx, "fire_truck", 2200L, fallback)
            3 -> VehicleSounds.play(ctx, "motorcycle", 1600L, fallback)
            4, 9 -> VehicleSounds.play(ctx, "tractor", 1600L, fallback)
            10 -> if (!Sfx.play("vv_beep", 0.4f)) VehicleSounds.play(ctx, "tractor", 1600L, fallback)   // pelleteuse : bip-bip de recul
            11 -> if (!Sfx.play("vv_bear")) Animals.byKey("bear")?.let { AnimalSoundPlayer.play(ctx, it, sayNameAfter = false) } ?: fallback()
            8 -> VehicleSounds.play(ctx, "plane", 1800L, fallback)
            6 -> if (!SoundEngine.playRoar()) fallback()
            5, 7 -> if (!SoundEngine.playRoar()) Animals.byKey("elephant")?.let { AnimalSoundPlayer.play(ctx, it, sayNameAfter = false) } ?: fallback()
            else -> fallback()
        }
    }

    // dernière bulle du tutoriel (bonus / dangers) : disparaît toute seule après 4 s
    LaunchedEffect(tutoStep) {
        if (tutoStep == 2) { delay(7000); if (tutoStep == 2) { tutoStep = -1; Settings.setVroumTutoSeen(true) } }
    }
    LaunchedEffect(game) {
        val g = game ?: return@LaunchedEffect
        countdown = 3
        GameMusic.setSpeed(1f)
        // chaque famille de circuits a sa musique (repli sur la synthwave si le fichier manque)
        val raceRes = ctx.resources.getIdentifier(vroumMusicKey(g.theme.key), "raw", ctx.packageName).let { if (it != 0) it else synthRes }
        if (raceRes != 0) GameMusic.playRes(ctx, raceRes)
        SoundEngine.playVvTick(0.8f)
        var engine = 0; var engineOn = false      // [engineOn] sans flux : le son des jeux était coupé, il partira quand il reviendra
        var engineCd = 0f
        var fxCd = 0f
        var roar = 0
        var sndCd = 0f
        var pickCd = 0f; var pickRun = 0      // enchaînement de ramassages : fait monter la note
        try {
            while (true) {
                withFrameNanos { tick++ }   // (DANS l'image : l'affichage se redessine une fois par image, pas une de plus après)
                while (true) {
                    val e = g.events.poll() ?: break
                    when (e) {
                        "count" -> { countdown = kotlin.math.ceil(g.introT.toDouble()).toInt().coerceIn(1, 3); SoundEngine.playVvCount() }
                        // moteur en boucle seulement pour les engins à moteur (pas pour le dragon, le lion, le T-Rex)
                        "go" -> { countdown = 0; SoundEngine.playVvGo(); engineOn = VEHICLES[g.vehicle].key !in CREATURE_KEYS }
                        "lane" -> { if (tutoStep == 0) tutoStep = 1 }   // le tutoriel avance quand l'enfant a changé de voie
                        "widen" -> { SoundEngine.playVvSuccess(); Haptics.tap(ctx) }
                        "jump" -> { SoundEngine.playJump(); if (tutoStep == 1) tutoStep = 2 }
                        "land" -> SoundEngine.playLand()
                        "landBlast" -> { SoundEngine.playBoom(); SoundEngine.playVvYahoo(); Haptics.tap(ctx) }
                        "trick" -> SoundEngine.playVvCoin()
                        "flip" -> { SoundEngine.playVvYahoo(); SoundEngine.playVvSuccess(); Haptics.tap(ctx) }
                        // frôlement : petit « ding » aigu + vibration courte ; élan au maximum : fanfare brève
                        "near" -> { SoundEngine.playVvTick(1.5f); SoundEngine.playVvCoin(); Haptics.tap(ctx) }
                        "flowMax" -> SoundEngine.playVvSuccess()
                        // ---- Burnout : takedowns, boost, rivaux
                        // (pas plus d'un bruit de tôle toutes les 90 ms : le laser ou une bombe en déclenchent des rafales)
                        "takedown", "zap" -> if (sndCd <= 0f) { sndCd = 0.09f; SoundEngine.playCrush(); if (e == "takedown") Haptics.tap(ctx) }
                        "takedownBig" -> { SoundEngine.playCrush(); SoundEngine.playBoom(); Haptics.tap(ctx) }
                        "strike" -> { SoundEngine.playBoom(); SoundEngine.playVvCoin(); Haptics.tap(ctx) }
                        "stomp" -> SoundEngine.playCrush()
                        "bounce" -> { SoundEngine.playJump(); SoundEngine.playVvTick(1.0f + 0.12f * g.stompChain.coerceAtMost(8)); Haptics.tap(ctx) }
                        "revenge" -> { SoundEngine.playVvYahoo(); SoundEngine.playVvFanfare() }
                        "segUp" -> SoundEngine.playVvSuccess()
                        "rocketStart" -> { SoundEngine.playTurbo(); SoundEngine.playVvYahoo(); Haptics.success(ctx) }
                        "boostFull" -> SoundEngine.playVvTick(1.4f)
                        // le moteur HURLE tant qu'on tient le boost (vrai enregistrement de voiture de course, en boucle)
                        "boostOn" -> { SoundEngine.playTurbo(); Haptics.tap(ctx); Sfx.stopStream(roar); roar = Sfx.loop("vv_boostloop", 0.9f, 0.95f) }
                        "boostOff" -> { Sfx.stopStream(roar); roar = 0 }
                        "bumpSoft", "rivalHit" -> { SoundEngine.playBump(); Haptics.tap(ctx) }
                        "shove" -> { SoundEngine.playCrush(); Haptics.tap(ctx) }
                        "rivalIn" -> SoundEngine.playRealHorn(1.25f)
                        "rivalWarn" -> { SoundEngine.playVvTick(0.6f); SoundEngine.playRealHorn(0.8f) }
                        "ghost" -> SoundEngine.playVvCoin()
                        // ---- Positions : on double / on est doublé, aspiration, dernière ligne droite
                        "posUp" -> { SoundEngine.playVvTick(1.7f); SoundEngine.playVvCoin(); Haptics.tap(ctx) }
                        "posDown" -> SoundEngine.playVvTick(0.45f)
                        "fork" -> SoundEngine.playVvTick(1.2f)
                        "draft" -> { SoundEngine.playTurbo(); Haptics.tap(ctx) }
                        "finalStretch" -> { GameMusic.setSpeed(1.13f); Sfx.play("vv_applause", 0.75f, 1.05f); SoundEngine.playVvFanfare() }
                        // ---- Grand événement du circuit
                        "set0" -> { Sfx.play("vv_accel", 0.9f, 0.8f); SoundEngine.playVvFanfare(); Haptics.tap(ctx) }
                        "set1" -> { Sfx.play("vv_splash", 1f, 0.6f); Sfx.play("rumble", 0.8f, 1f); Haptics.success(ctx) }
                        "set2" -> { Sfx.play("vv_roar", 1f, 0.85f); Haptics.success(ctx) }
                        "set3" -> { Sfx.play("rumble", 1f, 0.9f); SoundEngine.playVvTick(0.5f); Haptics.success(ctx) }
                        "setStep" -> { Sfx.play("vv_thud", 0.9f, 0.7f); Haptics.tap(ctx) }
                        "bombFall" -> SoundEngine.playVvTick(0.45f)
                        "bombHit" -> Sfx.play("vv_boom", 0.6f, 1.1f)
                        // ---- Mario Kart : boîtes à objets et armes
                        "box" -> SoundEngine.playPick(3)
                        "ramp" -> SoundEngine.playJump()
                        "bombArm" -> SoundEngine.playJump()
                        "bomb" -> { SoundEngine.playBoom(); SoundEngine.playCrush(); SoundEngine.playVvYahoo(); Haptics.success(ctx) }
                        "laser", "flame" -> SoundEngine.playTurbo()
                        "magnet", "shield" -> SoundEngine.playVvSuccess()
                        "shieldPop" -> { SoundEngine.playSplash(); SoundEngine.playVvTick(0.7f) }
                        "windWarn" -> SoundEngine.playVvTick(0.7f)
                        "wind" -> SoundEngine.playSplash()
                        "horn" -> hornFor(g.vehicle)
                        "bump" -> { SoundEngine.playBump(); Haptics.tap(ctx) }
                        "crush" -> { SoundEngine.playCrush(); Haptics.tap(ctx) }
                        "shot" -> SoundEngine.playShot()
                        "shotHit" -> SoundEngine.playCrush()
                        "cannon" -> SoundEngine.playVvSuccess()
                        "splash" -> SoundEngine.playSplash()
                        "turbo" -> SoundEngine.playTurbo()
                        "superboost" -> { SoundEngine.playTurbo(); SoundEngine.playVvYahoo(); Haptics.tap(ctx); if (boostRes != 0) GameMusic.playRes(ctx, boostRes) }
                        "boostEnd" -> { if (g.giant > 0 && frenzyRes != 0) GameMusic.playRes(ctx, frenzyRes) else if (raceRes != 0) GameMusic.playRes(ctx, raceRes) }
                        "fuel" -> SoundEngine.playFuel()
                        // ramassages enchaînés : la note monte d'un degré de gamme pentatonique à chaque fois (retombe après 0,9 s)
                        "pick1", "pick2", "pick3" -> {
                            pickRun = if (pickCd > 0f) (pickRun + 1).coerceAtMost(PICK_SCALE.size - 1) else 0
                            pickCd = 0.9f
                            SoundEngine.playPick(e[4] - '0', PICK_SCALE[pickRun])
                        }
                        "passenger" -> SoundEngine.playVvSuccess()
                        "giant1", "giant2" -> { SoundEngine.playStarPick(); if (frenzyRes != 0) GameMusic.playRes(ctx, frenzyRes) }
                        "giantEnd" -> { SoundEngine.playBoom(); if (g.superT > 0f && boostRes != 0) GameMusic.playRes(ctx, boostRes) else if (raceRes != 0) GameMusic.playRes(ctx, raceRes) }
                        "flag" -> { SoundEngine.playVvFanfare(); Tts.speak(ctx.getString(cheers.random())) }
                        "cheer" -> Tts.speak(ctx.getString(cheers.random()))
                        "sputter" -> { SoundEngine.playStall(); Sfx.stopStream(engine); engine = 0; engineOn = false }
                        "finishLine" -> { GameMusic.setSpeed(1f); Sfx.play("vv_applause", 1f, 1f); Sfx.play("vv_fanfare2", 0.9f, 1f); Settings.setVroumEndlessUnlocked(true)
                                          Sfx.stopStream(engine); engine = 0; engineOn = false; Sfx.stopStream(roar); roar = 0; Haptics.success(ctx); Tts.speak(ctx.getString(cheers.random())) }
                        "firework" -> SoundEngine.playVvTick(0.55f + kotlin.random.Random.nextFloat() * 0.3f)
                        "clear" -> finishRun(g, true)
                        "over" -> { Sfx.play("vv_applause", 0.6f, 0.9f); finishRun(g, false) }
                        "timeup" -> { SoundEngine.playVvGameOver(); Sfx.play("vv_applause", 0.6f, 0.9f); Sfx.stopStream(engine); engine = 0; engineOn = false; finishRun(g, false) }
                    }
                }
                if (countdown == 0 && g.introT <= 0f && g.elapsed > VroumGame.INTRO_DUR + 1.1f) countdown = -1
                if (engineOn && engine == 0 && !pause.open) engine = SoundEngine.startEngine()
                engineCd -= 1f / 60f
                if (engine != 0 && engineCd <= 0f) { engineCd = 0.15f; Sfx.setStreamRate(engine, SoundEngine.engineRate(g.mps, g.turboT > 0f, g.boosting)) }
                // roulette de la boîte à objet : tic-tic-tic de plus en plus aigu ; laser : petit tir répété
                if (roar != 0) Sfx.setStreamRate(roar, (0.85f + g.mps / 110f + 0.08f * g.boostSeg).coerceIn(0.8f, 1.6f))
                fxCd -= 1f / 60f; sndCd -= 1f / 60f; pickCd -= 1f / 60f
                if (fxCd <= 0f) {
                    if (g.roulette > 0f) { fxCd = 0.085f; SoundEngine.playVvTick(1.0f + (1f - g.roulette) * 0.9f) }
                    else if (g.weapon == VWeapon.LASER) { fxCd = 0.2f; SoundEngine.playShot() }
                }   // le moteur monte dans les tours avec l'élan
                raceLoops[0] = engine; raceLoops[1] = roar
                if (phase != VPhase.PLAYING) break
            }
        } finally { Sfx.stopStream(engine); Sfx.stopStream(roar); raceLoops.fill(0) }
    }

    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalTextStyle provides androidx.compose.material3.LocalTextStyle.current.copy(fontFamily = VROUM_FONT)) {
    DarkEdges()
    Box(modifier = Modifier.fillMaxSize()) {
        Box(Modifier.bleed().fillMaxSize().background(if (phase == VPhase.INTRO || phase == VPhase.TITLE) Brush.verticalGradient(listOf(Color.Black, Color.Black)) else Brush.verticalGradient(listOf(Color(0xFF7FD4FF), Color(0xFFB39DFF)))))
        // fond 3D vivant (générique, titre, menu des modes) ; gardé sous les écrans de menu opaques, retiré en course
        if (phase == VPhase.INTRO || phase == VPhase.TITLE || phase == VPhase.MODE || phase == VPhase.ALBUM || phase == VPhase.SELECT || phase == VPhase.LEVEL)
            AndroidView(factory = { cine.also { it.onResume() } }, modifier = Modifier.bleed().fillMaxSize())
        when (phase) {
            VPhase.INTRO -> VroumIntroOverlay(cine, onReady = { if (introRes != 0) GameMusic.playRes(ctx, introRes) }, onSkip = { toTitle(false) }, onDone = { toTitle(true) })
            VPhase.TITLE -> VroumTitleScreen(spr, vehicle, logoSince, onPlay = { SoundEngine.playVvUiStart(); phase = VPhase.MODE }, onBack = { SoundEngine.playVvUiBack(); onBack() })
            VPhase.MODE -> ModeSelectScreen(spr, vehicle, mode, players,
                onMode = { SoundEngine.playVvUiSelect(); mode = it; if (it != VMode.RACE) players = 1 },
                onPlayers = { SoundEngine.playVvUiToggle(); players = it }, onBack = { SoundEngine.playVvUiBack(); phase = VPhase.TITLE }, onAlbum = { SoundEngine.playVvUiSelect(); phase = VPhase.ALBUM },
                onNext = { SoundEngine.playVvUiConfirm(); endless = mode == VMode.ARCADE; duelMode = mode == VMode.RACE && players == 2; garageStep = 1; phase = VPhase.SELECT })
            VPhase.SELECT -> androidx.compose.runtime.key(garageStep) {
                if (garageStep == 1) GarageScreen(spr, vehicle, VEHICLE_COLORS, onBack = { SoundEngine.playVvUiBack(); phase = VPhase.MODE }, onPick = { vehicle = it; hornFor(it) },
                    onNext = { SoundEngine.playVvUiConfirm(); Settings.setVroumVehicle(vehicle); if (duelMode) { if (vehicle2 == vehicle) vehicle2 = (vehicle + 1) % VEHICLES.size; garageStep = 2 } else phase = VPhase.LEVEL },
                    title = if (duelMode) stringResource(R.string.vroum_player_pick, 1) else null)
                else GarageScreen(spr, vehicle2, VEHICLE_COLORS, onBack = { SoundEngine.playVvUiBack(); garageStep = 1 }, onPick = { vehicle2 = it; hornFor(it) },
                    onNext = { SoundEngine.playVvUiConfirm(); phase = VPhase.LEVEL }, title = stringResource(R.string.vroum_player_pick, 2))
            }
            VPhase.LEVEL -> if (mode == VMode.KART) com.goodbrainrot.app.ui.kart.KartSetupScreen(spr, vehicle, kartTrack, diff, onDiff = { SoundEngine.playVvUiToggle(); diff = it; Settings.chooseVroumDifficulty(it) },
                onTrack = { if (it != kartTrack) { SoundEngine.playVvUiSelect(); kartTrack = it } }, onBack = { SoundEngine.playVvUiBack(); phase = VPhase.SELECT }, onPlay = { SoundEngine.playVvUiConfirm(); phase = VPhase.KART; runToken++ })
            else if (mode == VMode.CUP) CupSelectScreen(spr, vehicle, cupIdx, diff, onDiff = { SoundEngine.playVvUiToggle(); diff = it; Settings.chooseVroumDifficulty(it) }, onBack = { SoundEngine.playVvUiBack(); phase = VPhase.SELECT },
                onPlay = { c -> SoundEngine.playVvUiConfirm(); cupIdx = c; cupRace = 0; cupStars.fill(0); cupScores.fill(0); startCupField(); themeIdx = cupThemeIdx(CUPS[c], 0); phase = VPhase.PLAYING; runToken++ })
            else RaceSetupScreen(spr, vehicle, themeIdx, diff, endless, duelMode, onDiff = { SoundEngine.playVvUiToggle(); diff = it; Settings.chooseVroumDifficulty(it) },
                onEndless = { }, onDuel = { }, onBack = { SoundEngine.playVvUiBack(); garageStep = if (duelMode) 2 else 1; phase = VPhase.SELECT },
                onPlay = { t -> SoundEngine.playVvUiConfirm(); themeIdx = t; phase = if (duelMode) VPhase.DUEL else VPhase.PLAYING; runToken++ })
            VPhase.KART -> com.goodbrainrot.app.ui.kart.KartRaceScreen(spr, vehicle, kartTrack, diff, runToken, onBack = { SoundEngine.playVvUiBack(); GameMusic.stop(); phase = VPhase.LEVEL }, onHorn = { hornFor(vehicle) }, onRestart = { SoundEngine.playVvUiConfirm(); runToken++ }, onDone = { finishKart(it) })
            VPhase.DUEL -> DuelScreen(themeIdx, vehicle, vehicle2, spr, applyLabels, onBack = { phase = VPhase.LEVEL })
            VPhase.CUP_END -> VroumCupEnd(spr, cupIdx, cupStars, cupScores, cupRows.map { VStandRow(it.veh, it.me, 0, it.total, it.rival) },
                onAgain = { SoundEngine.playVvUiConfirm(); cupRace = 0; cupStars.fill(0); cupScores.fill(0); startCupField(); themeIdx = cupThemeIdx(CUPS[cupIdx], 0); phase = VPhase.PLAYING; runToken++ },
                onOther = { SoundEngine.playVvUiSelect(); phase = VPhase.LEVEL },
                chest = cupChest, onChestOpen = { SoundEngine.playVvFanfare(); SoundEngine.playVvYahoo(); Haptics.success(ctx) })
            VPhase.ALBUM -> AlbumScreen(spr, onBack = { SoundEngine.playVvUiBack(); phase = VPhase.MODE })
            VPhase.PLAYING -> {
                val g = game
                if (g != null && glView != null) {
                    // le temps que la 3D s'affiche (une fraction de seconde), on voit l'illustration du circuit plutôt qu'un fond vide
                    ArtImage(spr.cards.getOrNull(themeIdx), Modifier.bleed().fillMaxSize())
                    androidx.compose.runtime.key(glView) { AndroidView(factory = { glView.also { it.onResume() } }, modifier = Modifier.bleed().fillMaxSize()) }   // (« Recommencer » crée une nouvelle vue)
                    Box(
                        modifier = Modifier
                            .bleed()
                            .fillMaxSize()
                            .pointerInput(runToken) {
                                detectTapGestures(onTap = { pos ->
                                    val w = size.width; val h = size.height
                                    val onCar = pos.y > h * 0.62f && pos.y < h * 0.80f && abs(pos.x - w / 2f) < w * 0.10f
                                    if (onCar) glView.queueEvent { g.horn() }
                                    else if (pos.x < w / 2f) glView.queueEvent { g.moveLane(-1) } else glView.queueEvent { g.moveLane(1) }
                                })
                            }
                            .pointerInput(runToken) {
                                var acc = 0f; var fired = false
                                detectHorizontalDragGestures(
                                    onDragStart = { acc = 0f; fired = false },
                                    onHorizontalDrag = { change, dx ->
                                        change.consume(); acc += dx
                                        if (!fired && abs(acc) > size.width * 0.08f) { fired = true; val d = if (acc > 0) 1 else -1; glView.queueEvent { g.moveLane(d) } }
                                    }
                                )
                            }
                    )
                    @Suppress("UNUSED_EXPRESSION") tick
                    val speedPath = remember { androidx.compose.ui.graphics.Path() }
                    val fx = remember(g) { VroumFx(ctx) }
                    val edge = WindowInsets.safeDrawing
                    Canvas(Modifier.bleed().fillMaxSize()) {
                        @Suppress("UNUSED_EXPRESSION") tick
                        // LIGNES DE VITESSE : des pointes claires fuient du point de fuite vers les bords de l'écran. Discrètes à
                        // pleine vitesse, franches pendant un boost (bleutées), arc-en-ciel pendant le super boost.
                        run {
                            val lvl = g.boostLevel
                            val k = if (g.over || g.inIntro) 0f else if (lvl == 2) 1f else if (lvl == 1) 0.8f else ((g.mps - 25f) / 16f).coerceIn(0f, 0.4f)
                            if (k > 0.04f) {
                                val cx = size.width / 2f; val cy = size.height * (if (g.wide) 0.36f else 0.43f)
                                val rMax = kotlin.math.hypot(size.width / 2f, size.height - cy)
                                val n = (14 + 30 * k).toInt()
                                speedPath.rewind()
                                for (i in 0 until n) {
                                    val h1 = ((i * 7919 + 13) % 1000) / 1000f; val h2 = ((i * 104729 + 7) % 1000) / 1000f
                                    val ph = (g.elapsed * (1.6f + 1.8f * h1) * (0.7f + 0.6f * k) + h2) % 1f
                                    val ang = (i + h2 * 0.8f) / n * 6.2832f
                                    // rien au-dessus de la route devant nous (un cône vers le bas reste dégagé pour bien lire le trafic)
                                    val ca = cos(ang); val sa = sin(ang)
                                    if (sa > 0.80f) continue
                                    val r0 = rMax * (0.42f + 0.50f * ph); val len = rMax * (0.07f + 0.16f * k) * (0.5f + ph)
                                    val wd = size.height / 100f * (0.28f + 0.50f * h1) * (0.6f + ph)
                                    val x0 = cx + ca * r0; val y0 = cy + sa * r0; val x1 = cx + ca * (r0 + len); val y1 = cy + sa * (r0 + len)
                                    speedPath.moveTo(x0, y0); speedPath.lineTo(x1 - sa * wd, y1 + ca * wd); speedPath.lineTo(x1 + sa * wd, y1 - ca * wd); speedPath.close()
                                }
                                val col = if (lvl == 2) { val (r, gg, b) = g.rainbow(g.elapsed * 0.9f); Color(0.6f + 0.4f * r, 0.6f + 0.4f * gg, 0.6f + 0.4f * b) } else if (lvl == 1) Color(0xFFCFEBFF) else Color.White
                                clipRect { drawPath(speedPath, col.copy(alpha = 0.20f + 0.45f * k)) }   // (sinon les pointes débordent sur les barres système)
                            }
                        }
                        val u = size.height / 100f
                        // messages « arcade » + comètes vers la carte de score (en haut à droite)
                        fx.draw(this, g, Offset(size.width - edge.getRight(this, layoutDirection) - 58.dp.toPx(), edge.getTop(this) + 38.dp.toPx()), vroumCalloutLane(g, size.width - edge.getRight(this, layoutDirection), density, edge.getTop(this).toFloat()))
                        if (g.giant > 0) edgeGlow(V_GOLD, 0.34f + 0.12f * sin(g.elapsed * 7f))
                        // éclair blanc de la bombe ; voile de sable pendant la tempête ; rafale de vent annoncée
                        vroumFlash(g.flash)
            // ralenti : deux bandes de cinéma glissent en haut et en bas
            if (g.slowT > 0f) { val bh = size.height * 0.055f * (g.slowT / 0.12f).coerceIn(0f, 1f); drawRect(Color.Black, size = Size(size.width, bh)); drawRect(Color.Black, Offset(0f, size.height - bh), Size(size.width, bh)) }
                        if (g.storm > 0.05f) drawRect(Color(0xFFE8C98A).copy(alpha = 0.30f * g.storm), size = size)
                        if (g.windT > 0f) for (i in 0 until 9) { val yy = size.height * (0.2f + 0.07f * i); val ph = ((g.elapsed * 2.2f + i * 0.31f) % 1f)
                            val x0 = if (g.windDir > 0) size.width * (ph - 0.2f) else size.width * (1.2f - ph)
                            drawLine(Color.White.copy(alpha = 0.55f), Offset(x0, yy), Offset(x0 + g.windDir * size.width * 0.18f, yy), strokeWidth = u * 0.5f, cap = StrokeCap.Round) }
                        if (g.cannonT > 0f) edgeGlow(V_CYAN, 0.26f + 0.10f * sin(g.elapsed * 9f))
                    }
                    BoostOverlay(g, tick)
                    VroumHud(g, tick, fx)
                    LaneHints(Modifier.align(Alignment.BottomCenter))
                    // BOOST (une tape = un niveau) à gauche, SAUT à droite ; la jauge à 4 niveaux fait le tour du bouton BOOST
                    // (en paysage : dans le coin bas-droit, pour ne pas cacher le bolide au centre)
                    Column(Modifier.align(if (g.wide) Alignment.BottomEnd else Alignment.BottomCenter).padding(bottom = 18.dp, end = if (g.wide) 100.dp else 0.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
                            BoostButton(g, tick) { g.tapBoost() }
                            Box(contentAlignment = Alignment.Center) {
                                JumpButton(cooldown = (g.jumpCd / g.JUMP_CD).coerceIn(0f, 1f), frame = tick, airborne = g.jumping && !g.canTrick) { glView.queueEvent { g.jump() } }
                                // en l'air sur un ressort : l'anneau doré dit « retape pour faire une figure »
                                if (g.canTrick) Canvas(Modifier.size(104.dp)) { drawCircle(V_GOLD, size.minDimension / 2f * (0.88f + 0.1f * sin(g.elapsed * 22f)), style = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx())) }
                            }
                        }
                    }
                    ItemSlot(g, spr.items, tick, Modifier.align(Alignment.CenterStart).padding(start = 12.dp).offset(y = if (g.wide) 14.dp else (-40).dp))
                    if (countdown >= 0) CountdownOverlay(countdown, hint = !g.duel, rocket = g.rocketStart, goTop = if (g.wide) 14.dp else 84.dp)
                    // tutoriel de la toute première partie (3 bulles, avance avec les gestes de l'enfant)
                    if (tutoStep >= 0 && countdown < 0) VroumTutoOverlay(tutoStep, g.wide)
                }
                BackButton(onBack = pause::show, modifier = Modifier.align(Alignment.TopStart))
                GamePauseMenu(pause, Color(0xFF1F62C9), onRestart = { SoundEngine.playVvUiConfirm(); runToken++ }, onQuit = { SoundEngine.playVvUiBack(); GameMusic.stop(); phase = VPhase.LEVEL })
            }
            VPhase.CLEAR, VPhase.END -> {
                VroumRaceEnd(spr, vehicle = vehicle, cleared = resCleared, score = resScore, dist = resDist, record = resRecord, endless = endless, diff = diff, timeUp = resTimeUp, takedowns = resTakedowns,
                    place = resPlace, results = resResults, coins = resCoins, wallet = Settings.coins.intValue - (if (mode == VMode.CUP && cupRace == 3) cupChest?.coins ?: 0 else 0), rankUp = resRankUp, themeIdx = if (mode == VMode.KART) -1 else themeIdx, fresh = resFresh, medal = resMedal, timeText = resTime, bossBeaten = resBoss, standings = if (mode == VMode.CUP && cupRows.isNotEmpty()) cupRows else null,
                    gameKey = if (mode == VMode.KART) com.goodbrainrot.app.ui.kart.kartKey(kartTrack, diff) else gameKey, bg = if (mode == VMode.KART) spr.cards.getOrNull(THEMES.indexOfFirst { it.key == "sky" }) else if (themeIdx == 0) spr.village else spr.cards.getOrNull(themeIdx),
                    onReplay = {
                        SoundEngine.playVvUiConfirm()
                        if (mode == VMode.KART) { phase = VPhase.KART; runToken++ }
                        else if (mode != VMode.CUP) { phase = VPhase.PLAYING; runToken++ }
                        else if (cupRace < 3) { cupRace++; themeIdx = cupThemeIdx(CUPS[cupIdx], cupRace); phase = VPhase.PLAYING; runToken++ }
                        else phase = VPhase.CUP_END
                    },
                    onOther = { SoundEngine.playVvUiSelect(); phase = VPhase.LEVEL },
                    onVehicle = { SoundEngine.playVvUiSelect(); garageStep = 1; phase = VPhase.SELECT },
                    cupLine = if (mode == VMode.CUP) stringResource(CUPS[cupIdx].nameRes) + "  ·  " + stringResource(R.string.vroum_cup_race, cupRace + 1) else null,
                    nextLabel = if (mode != VMode.CUP) null else if (cupRace < 3) stringResource(R.string.vroum_next_race) else stringResource(R.string.vroum_cup_results))
            }
        }
    }
    }   // (police Rubik : CompositionLocalProvider)
}

// ---------------------------------------------------------------------------
// Composants UI (design « appli enfants » : arrondis, dégradés doux, ombres)
// ---------------------------------------------------------------------------

/** Bouton SAUT moderne : disque dégradé bleu, flèche blanche arrondie, ombre, rebond à l'appui.
 *  En l'air ([airborne]) puis pendant la recharge ([cooldown] 1 → 0) il est gris, avec un arc qui se remplit ;
 *  à l'instant où le saut est de nouveau prêt : éclat, rebond du bouton, la flèche bondit. */
@Composable
internal fun JumpButton(modifier: Modifier = Modifier, cooldown: Float = 0f, frame: Int = 0, airborne: Boolean = false, onJump: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") frame
    // (« recommencer » change de partie sans refaire le bouton : toujours le dernier [onJump] reçu, jamais celui de la partie d'avant)
    val tap by rememberUpdatedState(onJump)
    val name = stringResource(R.string.arena_hop)
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val bob = rememberInfiniteTransition(label = "jumpBob").animateFloat(
        initialValue = 0f, targetValue = 1f, animationSpec = infiniteRepeatable(tween(650, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob"
    ).value
    val ready = cooldown <= 0f && !airborne
    // instant (horloge murale) où le saut est redevenu disponible
    val clock = remember { HudClock() }
    val mem = remember { floatArrayOf(1f, -9f) }                       // [prêt à l'image précédente, instant du retour]
    val now = clock.now
    if (ready && mem[0] == 0f) mem[1] = now
    mem[0] = if (ready) 1f else 0f
    val burst = (now - mem[1]) / 0.5f                                  // 0..1 pendant l'éclat « prêt ! »
    Box(modifier.size(92.dp).scale(press.value * readyPunch(burst, 0.20f)), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(if (ready) 14.dp else 4.dp, CircleShape, clip = false)
                .clip(CircleShape)
                .background(if (ready) Brush.verticalGradient(listOf(Color(0xFF6ED3FF), V_BLUE)) else Brush.verticalGradient(listOf(Color(0xAA8A93A8), Color(0xAA5C6478))))
                .border(4.dp, Color.White.copy(alpha = if (ready) 0.9f else 0.5f), CircleShape)
                .semantics { contentDescription = name; role = Role.Button; onClick { tap(); true } }
                .pointerInput(Unit) {
                    // (le jeu décide : saut, figure en l'air sur un ressort, ou rien pendant la recharge)
                    detectTapGestures(onPress = {
                        tap(); scope.launch { press.snapTo(0.84f); press.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 520f)) }
                        tryAwaitRelease()
                    })
                },
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                // la flèche flotte quand le saut est prêt, et bondit à l'instant où il le redevient
                val hop = if (burst in 0f..1f) sin(burst * 3.1416f) * (1f - burst) * h * 0.20f else 0f
                val oy = if (ready) -bob * h * 0.05f - hop else 0f
                val col = if (ready) Color.White else Color.White.copy(alpha = 0.55f)
                val p = Path()
                p.moveTo(w * 0.5f, h * 0.24f + oy); p.lineTo(w * 0.24f, h * 0.52f + oy); p.moveTo(w * 0.5f, h * 0.24f + oy); p.lineTo(w * 0.76f, h * 0.52f + oy)
                p.moveTo(w * 0.5f, h * 0.26f + oy); p.lineTo(w * 0.5f, h * 0.72f + oy)
                drawPath(p, col, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawRoundRect(col.copy(alpha = 0.55f), Offset(w * 0.32f, h * 0.80f), Size(w * 0.36f * (1f - 0.25f * bob), h * 0.05f), CornerRadius(w, w))
                // recharge : arc qui se remplit dans le sens horaire (vide tant qu'on est en l'air)
                if (!ready) {
                    drawArc(Color.White.copy(alpha = 0.22f), -90f, 360f, false, Offset(w * 0.06f, h * 0.06f), Size(w * 0.88f, h * 0.88f), style = Stroke(width = w * 0.06f))
                    if (!airborne) drawArc(Color.White, -90f, 360f * (1f - cooldown), false, Offset(w * 0.06f, h * 0.06f), Size(w * 0.88f, h * 0.88f), style = Stroke(width = w * 0.06f, cap = StrokeCap.Round))
                }
                // éclair blanc sur le disque à l'instant où il se rallume
                if (burst in 0f..0.5f) drawCircle(Color.White.copy(alpha = 0.55f * (1f - burst * 2f)), w / 2f)
            }
        }
        // l'éclat déborde du bouton : il est dessiné hors du disque rogné
        Canvas(Modifier.fillMaxSize()) { drawReadyBurst(burst, center, size.width / 2f, Color(0xFF8FE3FF), reach = 0.55f, rays = 10) }
    }
}

/**
 * Bandeau des messages en course (solo) : dans le ciel, au-dessus de l'horizon, jamais sur la route. En portrait il est
 * centré sous la place et le score ; en paysage il se glisse entre les deux.
 */
private fun vroumCalloutLane(g: VroumGame, w: Float, density: Float, top: Float): VCalloutLane {
    val dp = density
    return if (g.wide) { val x0 = 190f * dp; val x1 = w - 190f * dp; VCalloutLane(w / 2f, top + 12f * dp, x1 - x0) }
    else VCalloutLane(w / 2f, top + 84f * dp, w - 64f * dp)
}

/** Éclair de la bombe : il illumine les BORDS de l'écran, le centre (la route devant nous) reste lisible. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.vroumFlash(flash: Float) {
    if (flash <= 0f) return
    val a = (flash * 0.85f).coerceIn(0f, 1f)
    drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = a * 0.15f), Color.White.copy(alpha = a * 0.35f), Color.White.copy(alpha = a)),
        center = Offset(size.width / 2f, size.height * 0.55f), radius = kotlin.math.hypot(size.width, size.height) * 0.6f), size = size)
}

/** Effet « on va très vite » pendant un boost : traits de vitesse radiaux depuis le centre, vignette colorée,
 *  bandeau SUPER BOOST arc-en-ciel pour le super. (Aucun trait dans le cône de la route devant le bolide.) */
@Composable
private fun BoostOverlay(g: VroumGame, frame: Int) {
    @Suppress("UNUSED_EXPRESSION") frame
    val lvl = g.boostLevel
    if (lvl == 0) return
    Canvas(Modifier.bleed().fillMaxSize()) {
        val w = size.width; val h = size.height; val cx = w / 2f; val cy = h * 0.42f
        val t = g.elapsed
        val n = if (lvl == 2) 34 else if (g.boosting) 32 else 20
        val boostCol = if (g.boosting) Color(0xFFBFE2FF) else V_CYAN
        for (i in 0 until n) {
            val a = (i / n.toFloat()) * 6.2832f + (i % 3) * 0.13f
            if (sin(a) > 0.55f) continue                       // la route qui vient vers nous reste dégagée
            val flick = ((t * 22f + i * 1.7f) % 1f)
            val r0 = (0.28f + 0.5f * flick) * h; val r1 = r0 + (0.10f + 0.12f * (1f - flick)) * h
            val col = if (lvl == 2) { val (r, gg, b) = g.rainbow(t * 2f + i * 0.07f); Color(r, gg, b) } else boostCol
            drawLine(col.copy(alpha = 0.50f * (1f - flick)), Offset(cx + cos(a) * r0, cy + sin(a) * r0), Offset(cx + cos(a) * r1, cy + sin(a) * r1), strokeWidth = if (lvl == 2) 7f else 5f, cap = StrokeCap.Round)
        }
        val vig = if (lvl == 2) { val (r, gg, b) = g.rainbow(t * 1.5f); Color(r, gg, b) } else if (g.boosting) Color(0xFF3F8CFF) else V_CYAN
        drawRect(Brush.radialGradient(listOf(Color.Transparent, vig.copy(alpha = if (lvl == 2) 0.35f else 0.22f)), center = Offset(cx, cy), radius = h * 0.75f), size = size)
    }
}

/** Repères tactiles gauche/droite en bas d'écran (translucides) : « toute la moitié gauche = gauche ». */
@Composable
private fun LaneHints(modifier: Modifier = Modifier) {
    val pulse = rememberInfiniteTransition(label = "hint").animateFloat(
        initialValue = 0.45f, targetValue = 0.8f, animationSpec = infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "p"
    )
    Row(modifier = modifier.graphicsLayer { alpha = pulse.value }.fillMaxWidth().padding(horizontal = 22.dp, vertical = 34.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Chevron(left = true); Chevron(left = false)
    }
}

@Composable
private fun Chevron(left: Boolean) {
    // (fond sombre translucide : le repère se voit aussi sur les circuits très clairs — neige, nuages, plage)
    Box(Modifier.size(64.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF1B1630).copy(alpha = 0.42f)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(34.dp)) {
            val w = size.width; val h = size.height
            val p = Path()
            if (left) { p.moveTo(w * 0.68f, h * 0.15f); p.lineTo(w * 0.32f, h * 0.5f); p.lineTo(w * 0.68f, h * 0.85f) }
            else { p.moveTo(w * 0.32f, h * 0.15f); p.lineTo(w * 0.68f, h * 0.5f); p.lineTo(w * 0.32f, h * 0.85f) }
            drawPath(p, Color.White, style = Stroke(width = w * 0.16f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** 3 - 2 - 1 - GO ! : chiffre qui apparaît en grand et se dégonfle. */
@Composable
private fun CountdownOverlay(count: Int, hint: Boolean = false, rocket: Boolean = false, goTop: androidx.compose.ui.unit.Dp = 148.dp, goRight: Boolean = false) {
    // (un départ canon réussi remplace le « GO! » par son message, qui « saute » à son tour)
    val boosted = rocket && count == 0
    val scale = remember(count, boosted) { Animatable(if (count > 0) 1.6f else 0.85f) }     // (« C'EST PARTI ! » plus grand que nature sortirait de l'écran)
    LaunchedEffect(count, boosted) { scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 400f)) }
    val label = if (count > 0) "$count" else if (boosted) stringResource(R.string.vroum_rocket) else stringResource(R.string.vroum_go)
    // 3-2-1 au centre (rien ne bouge encore) ; le « GO! » / départ canon, lui, reste affiché alors que la course a
    // commencé : il monte dans le bandeau des messages, sous le HUD, pour laisser la route dégagée
    // (en paysage les jauges occupent la moitié gauche : il se pose sur la moitié droite, sous le score)
    Box(Modifier.fillMaxSize().padding(top = if (count > 0) 0.dp else goTop)) {
      Box(Modifier.align(if (count > 0) Alignment.Center else Alignment.TopEnd).then(if (count > 0) Modifier.fillMaxSize() else Modifier.fillMaxWidth(if (goRight) 0.53f else 1f)),
          contentAlignment = if (count > 0) Alignment.Center else Alignment.TopCenter) {
        Text(
            label, color = if (count > 0) Color.White else if (boosted) V_CYAN else V_GOLD, fontWeight = FontWeight.ExtraBold,
            fontStyle = if (boosted) FontStyle.Italic else FontStyle.Normal,
            fontSize = if (count > 0) 120.sp else if (boosted) 34.sp else 52.sp, textAlign = TextAlign.Center, maxLines = 1,
            style = androidx.compose.ui.text.TextStyle(fontFamily = VROUM_FONT, shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 5f), 12f)),
            modifier = Modifier.scale(scale.value)
        )
      }
        // l'astuce du départ canon, glissée sous le « 1 » (les grands la lisent, les petits tombent dessus par hasard)
        if (hint && count == 1) Text(stringResource(R.string.vroum_rocket_hint), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1,
            modifier = Modifier.align(Alignment.Center).offset(y = 92.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x77000000)).padding(horizontal = 12.dp, vertical = 5.dp))
    }
}

/** Écran 1 : choix du bolide — tout tient sur un écran (5 rangées de 2 cartes). */
/** Tutoriel de la toute première partie : 3 bulles qui avancent avec les gestes de l'enfant. */
@Composable
private fun VroumTutoOverlay(step: Int, wide: Boolean) {
    val txt = when (step) { 0 -> stringResource(R.string.vroum_tuto_lane); 1 -> stringResource(R.string.vroum_tuto_jump); else -> stringResource(R.string.vroum_tuto_boost) }
    val pulse by rememberInfiniteTransition(label = "tuto").animateFloat(0.96f, 1.05f, infiniteRepeatable(tween(500), RepeatMode.Reverse), label = "tutoP")
    Box(Modifier.fillMaxSize()) {
        Column(
            // (debout : toutes en haut, dans le bandeau des messages : elles ne cachent ni le bolide ni la frise)
            // (écran couché : entre les compteurs et le score, ou juste au-dessus du bouton SAUT)
            (if (wide) Modifier.align(if (step == 1) Alignment.BottomEnd else Alignment.TopEnd).padding(bottom = if (step == 1) 130.dp else 0.dp, top = if (step == 1) 0.dp else 8.dp, end = if (step == 1) 62.dp else 104.dp).widthIn(max = if (step == 1) 180.dp else 290.dp)
            else Modifier.align(Alignment.TopCenter).padding(start = 44.dp, end = 44.dp, top = 84.dp)).graphicsLayer { scaleX = pulse; scaleY = pulse },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(Modifier.clip(RoundedCornerShape(22.dp)).background(Color(0xDD241A45)).border(2.dp, V_GOLD, RoundedCornerShape(22.dp)).padding(horizontal = if (wide) 14.dp else 20.dp, vertical = if (wide) 7.dp else 12.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(txt, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (wide) 14.sp else 17.sp, lineHeight = if (wide) 17.sp else 21.sp, textAlign = TextAlign.Center)
                    Row(Modifier.padding(top = if (wide) 2.dp else 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        when (step) {
                            0 -> { VIcon(VIc.LEFT, 26.dp, V_GOLD); Spacer(Modifier.width(34.dp)); VIcon(VIc.RIGHT, 26.dp, V_GOLD) }
                            1 -> VIcon(VIc.DOWN, 24.dp, V_GOLD)
                            else -> { VIcon(VIc.COIN, 24.dp); VIcon(VIc.BOLT, 24.dp); VIcon(VIc.CHECK, 24.dp); Spacer(Modifier.width(22.dp)); VIcon(VIc.CROSS, 24.dp) }
                        }
                    }
                }
            }
            if (step == 1 && wide) VIcon(VIc.DOWN, 30.dp, V_GOLD)
        }
        // (debout, la flèche reste au-dessus du bouton SAUT, à droite de BOOST)
        if (step == 1 && !wide) VIcon(VIc.DOWN, 38.dp, V_GOLD, Modifier.align(Alignment.BottomCenter).padding(bottom = 122.dp).offset(x = 63.dp).graphicsLayer { translationY = (pulse - 1f) * 160f; scaleX = pulse; scaleY = pulse })
    }
}

// ---------------------------------------------------------------------------
// Mode 2 JOUEURS : écran partagé (gauche|droite en paysage, haut|bas en portrait).
// Deux parties invincibles, sans chrono ni fantôme : premier arrivé au village !
// ---------------------------------------------------------------------------
@Composable
private fun DuelScreen(themeIdx: Int, vehicle: Int, vehicle2: Int, spr: VSprites, labels: (VroumGame) -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var runToken by remember { mutableIntStateOf(0) }
    var winner by remember { mutableIntStateOf(0) }   // 0 = course en cours, sinon 1 ou 2
    var tick by remember { mutableIntStateOf(0) }
    val trickLabel = stringResource(R.string.vroum_trick); val cannonLabel = stringResource(R.string.vroum_cannons)
    val veh2 = vehicle2      // chacun a choisi son bolide au garage
    // même graine : les deux joueurs ont exactement la même route, c'est la conduite qui fait la différence
    val seed = remember(runToken) { Random.nextLong() }
    val g1 = remember(runToken) { VroumGame(false, vehicle, 0, THEMES[themeIdx], trickLabel, cannonLabel, duel = true, seed = seed).also(labels).also { it.paintHue = vroumPaintOf(it.vehicle, Settings.vroumLook.value).hue; it.trail = vroumTrailIdx(Settings.vroumLook.value) } }
    val g2 = remember(runToken) { VroumGame(false, veh2, 0, THEMES[themeIdx], trickLabel, cannonLabel, duel = true, seed = seed).also(labels).also { it.paintHue = vroumPaintOf(it.vehicle, Settings.vroumLook.value).hue; it.trail = vroumTrailIdx(Settings.vroumLook.value) } }
    val v1 = remember(g1) { VroumGlView(ctx, g1) }
    val v2 = remember(g2) { VroumGlView(ctx, g2) }
    DisposableEffect(v1, v2) { onDispose { v1.onPause(); v2.onPause() } }
    val pause = rememberGamePause(winner == 0)
    LaunchedEffect(g1, g2) {
        SoundEngine.playVvTick(0.8f)
        var sndCd = 0f
        while (winner == 0) {
            withFrameNanos { tick++ }
            // quelques sons partagés (une seule fois, pas un par moitié) + purge des files d'événements
            sndCd -= 1f / 60f
            for (gi in 0..1) { val gg = if (gi == 0) g1 else g2
                while (true) { val e = gg.events.poll() ?: break
                    when (e) {
                        "count" -> if (gi == 0) SoundEngine.playVvCount()
                        "go" -> if (gi == 0) SoundEngine.playVvGo()
                        "jump", "bounce", "ramp" -> SoundEngine.playJump()
                        "land" -> if (gi == 0) SoundEngine.playLand()
                        "turbo", "superboost", "boostOn", "rocketStart" -> SoundEngine.playTurbo()
                        "takedown", "takedownBig", "strike", "zap", "stomp", "shove" -> if (sndCd <= 0f) { sndCd = 0.1f; SoundEngine.playCrush() }
                        "bump", "bumpSoft", "rivalHit" -> SoundEngine.playBump()
                        "bomb" -> SoundEngine.playBoom()
                    }
                } }
            if (g1.cleared || g2.cleared) {
                winner = if (g1.cleared) 1 else 2
                Sfx.play("vv_fanfare2"); Sfx.play("vv_applause")
            }
        }
    }
    Box(Modifier.bleed().fillMaxSize().background(Color.Black))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        if (landscape) Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) { DuelHalf(1, g1, v1, tick, spr) }
            Box(Modifier.width(3.dp).fillMaxHeight().background(Color.White.copy(alpha = 0.6f)))
            Box(Modifier.weight(1f).fillMaxHeight()) { DuelHalf(2, g2, v2, tick, spr) }
        } else Column(Modifier.fillMaxSize()) {
            // portrait = téléphone posé à plat entre deux joueurs face à face : la moitié du HAUT est tournée de 180°
            Box(Modifier.weight(1f).fillMaxWidth()) { DuelHalf(2, g2, v2, tick, spr, flipped = true) }
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.6f)))
            Box(Modifier.weight(1f).fillMaxWidth()) { DuelHalf(1, g1, v1, tick, spr) }
        }
        // bouton retour unique : coin haut-gauche en paysage ; en portrait, au bord gauche de la ligne de partage,
        // à égale distance des deux joueurs (et loin des mains de chacun)
        BackButton(onBack = { if (winner == 0) pause.show() else { SoundEngine.playVvUiBack(); onBack() } }, modifier = Modifier.align(if (landscape) Alignment.TopStart else Alignment.CenterStart))
        GamePauseMenu(pause, Color(0xFF1F62C9), onRestart = { SoundEngine.playVvUiConfirm(); runToken++ }, onQuit = { SoundEngine.playVvUiBack(); onBack() }, faceToFace = !landscape)
        if (winner != 0) {
            val onReplay: () -> Unit = { SoundEngine.playVvUiConfirm(); winner = 0; runToken++ }
            val onRoute: () -> Unit = { SoundEngine.playVvUiSelect(); onBack() }
            if (landscape) Box(Modifier.fillMaxSize().background(Color(0xB3000000)), contentAlignment = Alignment.Center) {
                VroumDuelEnd(winner, onReplay, onRoute)
            } else Column(Modifier.fillMaxSize().background(Color(0xB3000000))) {
                // résultat en double, chaque joueur le lit à l'endroit de son côté
                Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { rotationZ = 180f }, contentAlignment = Alignment.Center) { VroumDuelEnd(winner, onReplay, onRoute) }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { VroumDuelEnd(winner, onReplay, onRoute) }
            }
        }
    }
}

/**
 * Une moitié d'écran du duel : vue GL, contrôles tactiles, bandeau de progression et décompte.
 * [flipped] (duel en portrait, joueur du haut) : tout tourne de 180° — la 3D par la projection, le reste par un
 * calque Compose, qui convertit aussi les touchers dans le repère du joueur (sa gauche reste sa gauche).
 */
@Composable
private fun DuelHalf(player: Int, g: VroumGame, v: VroumGlView, tick: Int, spr: VSprites, flipped: Boolean = false) {
    @Suppress("UNUSED_EXPRESSION") tick
    val col = if (player == 1) V_CYAN else V_PINK
    val ctx = LocalContext.current
    val fx = remember(g) { VroumFx(ctx) }
    Box(Modifier.fillMaxSize()) {
        // (une SurfaceView ne suit pas les calques Compose : sa rotation passe par le rendu GL)
        androidx.compose.runtime.key(v) { AndroidView(factory = { v.also { it.onResume() } }, modifier = Modifier.fillMaxSize(), update = { it.renderer.flip = flipped }) }
        Box(Modifier.fillMaxSize().graphicsLayer { rotationZ = if (flipped) 180f else 0f }) {
            Box(Modifier.fillMaxSize().pointerInput(g) {
                detectTapGestures(onTap = { pos -> if (pos.x < size.width / 2f) v.queueEvent { g.moveLane(-1) } else v.queueEvent { g.moveLane(1) } })
            })
            // bandeau joueur + progression vers l'arrivée (retourné, le bouton retour, posé sur la ligne de partage, est à sa droite)
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top = 8.dp, start = if (flipped) 12.dp else 62.dp, end = if (flipped) 62.dp else 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clip(RoundedCornerShape(12.dp)).background(col).padding(horizontal = 10.dp, vertical = 3.dp)) {
                    Text(stringResource(R.string.vroum_player_n, player), color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f).height(10.dp)) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(5.dp)).background(Color(0x66000000)))
                    Box(Modifier.fillMaxWidth((g.dist / VroumGame.LEVEL_LEN).coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(col))
                }
                VIcon(VIc.FLAG, 15.dp, modifier = Modifier.padding(start = 4.dp))
            }
            // mêmes messages « arcade » qu'en solo (takedowns, rebonds…) et éclair de la bombe
            Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION") tick
                fx.draw(this, g, null, VCalloutLane(size.width / 2f, 40.dp.toPx(), size.width - 24.dp.toPx()))
                vroumFlash(g.flash)
                // ralenti : deux bandes de cinéma glissent en haut et en bas
                if (g.slowT > 0f) { val bh = size.height * 0.055f * (g.slowT / 0.12f).coerceIn(0f, 1f); drawRect(Color.Black, size = Size(size.width, bh)); drawRect(Color.Black, Offset(0f, size.height - bh), Size(size.width, bh)) }
            }
            // commandes : BOOST (une tape = un niveau, la jauge fait le tour du bouton) et SAUT ; objet à gauche, takedowns à droite
            Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    BoostButton(g, tick, Modifier.scale(0.82f)) { g.tapBoost() }
                    JumpButton(modifier = Modifier.scale(0.9f), cooldown = (g.jumpCd / g.JUMP_CD).coerceIn(0f, 1f), frame = tick, airborne = g.jumping && !g.canTrick) { v.queueEvent { g.jump() } }
                }
            }
            ItemSlot(g, spr.items, tick, Modifier.align(Alignment.CenterStart).padding(start = 8.dp).scale(0.8f))
            TakedownChip(g, tick, Modifier.align(Alignment.CenterEnd).padding(end = 8.dp))
            if (g.introT > 0f) Text("${kotlin.math.ceil(g.introT.toDouble()).toInt().coerceIn(1, 3)}", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 60.sp,
                modifier = Modifier.align(Alignment.Center), style = androidx.compose.ui.text.TextStyle(fontFamily = VROUM_FONT, shadow = androidx.compose.ui.graphics.Shadow(Color(0xAA000000), Offset(0f, 3f), 8f)))
        }
    }
}

/** L'affichage en course : la place (ou le chrono) à gauche, la série et le score à droite, la frise d'arrivée contre le bord droit. */
@Composable
private fun VroumHud(g: VroumGame, frame: Int, fx: VroumFx? = null) {
    @Suppress("UNUSED_EXPRESSION") frame   // force la recomposition à chaque image
    Box(Modifier.fillMaxSize()) {
        // frise d'arrivée : le repère descend vers le damier, à la hauteur du bolide (l'arcade n'a pas d'arrivée)
        if (!g.endless) Box(Modifier.fillMaxSize().padding(top = 78.dp)) { VroumRail(g, frame, floating = g.wide, modifier = Modifier.align(Alignment.TopEnd).fillMaxHeight(if (g.wide) 0.62f else 0.56f)) }
        Row(Modifier.fillMaxWidth().padding(start = 64.dp, end = 12.dp, top = 10.dp).height(56.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            if (g.racers.isNotEmpty()) PlaceBadge(g, frame, Modifier.height(48.dp))
            else if (g.trial) TrialClock(g, frame, Modifier.height(48.dp))
            else if (g.timeLimit > 0f) {
                val s = g.timeLeft.toInt().coerceAtLeast(0)
                Gauge(g.timeLeft / g.timeLimit, VIc.CLOCK, "%d:%02d".format(s / 60, s % 60), V_CYAN, blink = s <= 10 && (g.elapsed * 4f).toInt() % 2 == 0, modifier = Modifier.width(150.dp).height(44.dp))
            } else FuelGauge(g.fuel, g.elapsed, modifier = Modifier.width(150.dp).height(44.dp))
            // le score ENCAISSE les gros gains : il gonfle, s'illumine, et roule jusqu'au total
            val punch = fx?.punch ?: 0f; val glow = fx?.glow ?: 0f
            // (la médaille grossit avec lui : elle ne passe jamais sur le premier chiffre)
            Row(Modifier.graphicsLayer { val k = 1f + 0.20f * punch; scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f) },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((-7).dp)) {
                ComboMedal(g, frame, Modifier.zIndex(1f))
                val medal = g.combo > 0 && g.mult > 1
                Column(
                    Modifier.clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.lerp(Color(0x88150E30), Color(0xF2FFB300), (glow * 0.9f).coerceIn(0f, 1f)))
                        .padding(start = if (medal) 16.dp else 14.dp, end = 14.dp, top = if (g.endless) 3.dp else 6.dp, bottom = if (g.endless) 4.dp else 6.dp), horizontalAlignment = Alignment.End) {
                    Text("${(fx?.shown ?: g.score.toFloat()).toInt()}", color = androidx.compose.ui.graphics.lerp(V_GOLD, Color.White, (glow * 1.2f).coerceIn(0f, 1f)), fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 26.sp, lineHeight = 29.sp, maxLines = 1, softWrap = false)
                    if (g.endless) Text(stringResource(R.string.vroum_distance, g.dist.toInt()), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1)
                }
            }
        }
    }
}

/** Jauge d'essence explicite : pompe ⛽ + barre colorée (vert → orange → rouge) + pourcentage ; clignote quand c'est bas. */
@Composable
private fun FuelGauge(fuel: Float, t: Float, modifier: Modifier) {
    val f = (fuel / 100f).coerceIn(0f, 1f)
    val col = when { f > 0.5f -> V_GREEN; f > 0.25f -> V_ORANGE; else -> V_RED }
    Gauge(f, VIc.FUEL, "${(f * 100).toInt()}%", col, blink = f <= 0.25f && ((t * 4f).toInt() % 2 == 0), modifier = modifier)
}

/** Jauge générique (icône + barre + valeur) : essence, ou chrono en mode Facile. */
@Composable
private fun Gauge(frac: Float, icon: VIc, label: String, col: Color, blink: Boolean, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(22.dp)).background(Color(0x77000000)).padding(start = 8.dp, end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        VIcon(icon, 20.dp, modifier = Modifier.padding(end = 6.dp))
        Box(Modifier.weight(1f).height(16.dp).clip(RoundedCornerShape(8.dp)).background(Color(0x55FFFFFF))) {
            Box(Modifier.fillMaxWidth(frac.coerceIn(0f, 1f)).fillMaxHeight().background(if (blink) Color.White else col))
        }
        Text(label, color = if (blink) V_RED else Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
    }
}

/** Hauteurs (vitesse de lecture) des ramassages enchaînés : gamme pentatonique majeure sur une octave. */
private val PICK_SCALE = floatArrayOf(1f, 1.125f, 1.25f, 1.5f, 1.667f, 2f)
private val VEHICLE_COLORS = listOf(V_RED, Color(0xFF3A78C9), Color(0xFFE23A3A), V_GOLD, Color(0xFF4E944F), Color(0xFF9A5CFF), Color(0xFFFFB300), Color(0xFF6BBF3A), V_PINK, V_ORANGE, Color(0xFFF2C21B), Color(0xFF8D5A3C))
