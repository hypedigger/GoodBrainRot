package com.goodbrainrot.app.ui.shmup

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.applyImmersive
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import com.goodbrainrot.app.findActivity
import com.goodbrainrot.app.ui.ArtList
import com.goodbrainrot.app.ui.GamePauseMenu
import com.goodbrainrot.app.ui.rememberGamePause
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

// ===========================================================================
//  CRIMSON SKY — shmup vertical pixel-art néon (homage Crimzon Clover)
//  Niveau 1 : vagues -> mini-boss -> boss robot. 3 modes (Easy/Normal/Hard).
//  Ce fichier : l'écran principal (phases, boucle de jeu, directeur des vagues). Le reste est dans les autres Shmup*.kt.
// ===========================================================================

/** Taille figée de la partie en cours (voir [ShmupScreen]) : ce n'est PAS un état Compose, elle ne déclenche rien. */
internal class ShSizeLock { var size = IntSize.Zero; var token = -1 }

@Composable
fun ShmupScreen(onBack: () -> Unit) {
    androidx.compose.runtime.LaunchedEffect(Unit) { com.goodbrainrot.app.audio.Sfx.prefer("sh", "explosion", "hit", "powerup", "bomb", "rumble", "debris") }
    var phase by remember { mutableStateOf(ShPhase.CINEMA) }
    var mode by remember { mutableStateOf(ShMode.NORMAL) }
    var ship by remember { mutableStateOf(ShShip.VULCAN) }
    var runToken by remember { mutableIntStateOf(0) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var frameTick by remember { mutableIntStateOf(0) }
    var clearBanner by remember { mutableStateOf(false) }   // "STAGE CLEAR" pendant l'envol
    var clearPerfect by remember { mutableStateOf(false) }
    var pendingLevel by remember { mutableIntStateOf(1) }   // niveau à lancer après le récap de stage
    var finalToCongrats by remember { mutableStateOf(false) } // récap final -> écran de remerciements
    var outroLogo by remember { mutableStateOf(false) }        // écran logo GoodBrainRot (après l'image de fin)
    var showOptions by remember { mutableStateOf(false) }   // overlay réglages (volumes)
    var pendingMega by remember { mutableStateOf(false) }    // super power-up à lâcher après un continue

    // HUD mirroré depuis le jeu
    var hudScore by remember { mutableIntStateOf(0) }
    var hudLives by remember { mutableIntStateOf(3) }
    var hudMult by remember { mutableIntStateOf(1) }
    var hudPower by remember { mutableIntStateOf(1) }
    var hudBombs by remember { mutableIntStateOf(3) }
    var hudCoins by remember { mutableIntStateOf(0) }
    var bossFrac by remember { mutableFloatStateOf(-1f) }
    var hudBossWarn by remember { mutableStateOf(false) }
    var hudBossWarnBoss by remember { mutableStateOf(false) }

    // Progression multi-niveaux : état transmis d'un niveau au suivant
    var level by remember { mutableIntStateOf(1) }
    var carryLives by remember { mutableIntStateOf(3) }
    var carryPower by remember { mutableIntStateOf(1) }
    var carryBombs by remember { mutableIntStateOf(3) }
    var carryScore by remember { mutableIntStateOf(0) }
    var carryCoins by remember { mutableIntStateOf(0) }
    var carryPerfect by remember { mutableStateOf(true) }
    var trueEnd by remember { mutableStateOf(false) } // vrai si le boss final caché a été battu
    var credits by remember { mutableIntStateOf(3) }   // crédits d'arcade (continues restants)
    var newBest by remember { mutableStateOf(false) }  // le score qui vient d'être enregistré est-il le nouveau record du tableau ?
    var startLevel by remember { mutableIntStateOf(1) } // niveau de départ choisi (gain de temps)
    var scoreTimeLeft by remember { mutableFloatStateOf(SCORE_ATTACK_S) }   // chrono du mode SCORE ATTACK
    // la clé de tableau des scores dépend du mode (le score attack a le sien)
    // (NORMAL et DIFFICILE ont chacun leur tableau : ce ne sont pas les mêmes difficultés)
    val scoreKey = when (mode) { ShMode.SCORE -> HighScores.Games.SHMUP_TIMED; ShMode.BOSSRUSH -> HighScores.Games.SHMUP_BOSSRUSH
                                 ShMode.HARD -> SHMUP_HARD_KEY; else -> SHMUP_KEY }
    // BOSS RUSH : chrono total (temps de jeu effectif, continues compris) et bonus de vitesse final
    var rushTime by remember { mutableFloatStateOf(0f) }
    var rushBonus by remember { mutableIntStateOf(-1) }

    // Remet l'état de run à zéro. [keepLevel] = on rejoue le niveau courant (continue).
    fun resetRunState(keepLevel: Boolean = false) {
        if (!keepLevel) level = if (mode == ShMode.BOSSRUSH) 1 else startLevel
        carryLives = if (mode.scored) com.goodbrainrot.app.Settings.shmupLives.intValue else mode.lives
        // Boss Rush : on part déjà bien armé (il n'y a pas de vagues pour ramasser des power-ups)
        carryPower = if (mode == ShMode.BOSSRUSH) 6 else 1; carryBombs = 3
        carryScore = 0; carryCoins = 0            // le score repart TOUJOURS de zéro
        carryPerfect = if (keepLevel) false else true
        // Le HUD et le chrono repartent tout de suite avec le run : sinon l'ancien score restait affichable/enregistrable,
        // et un 2e SCORE ATTACK pouvait se terminer à la première frame (chrono resté à 0 jusqu'au réveil du directeur).
        hudScore = 0; hudCoins = 0; bossFrac = -1f; hudBossWarn = false; newBest = false
        scoreTimeLeft = SCORE_ATTACK_S
        runToken++; phase = ShPhase.INTRO
    }
    // Nouvelle partie (depuis le menu) : recharge les 3 crédits, repart au niveau 1.
    // (pendingMega remis à zéro : le super power-up d'un continue non consommé ne doit pas fuiter dans le run suivant)
    fun startRun() { credits = 3; rushTime = 0f; rushBonus = -1; pendingMega = false; resetRunState() }
    // Continuer après une mort : consomme un crédit, REPREND au niveau où on était.
    fun continueRun() { if (credits > 0) { credits--; pendingMega = true; resetRunState(keepLevel = true) } }

    // Logo de l'app rendu en bitmap (pour le vaisseau BRAINROT dans le Canvas)
    val ctx = LocalContext.current
    if (shmupPixelTypeface == null) {
        shmupPixelTypeface = try { androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.rubik_black_italic) } catch (_: Exception) { null }
    }
    val logo = remember {
        try {
            val d = androidx.appcompat.content.res.AppCompatResources.getDrawable(ctx, if (com.goodbrainrot.app.ui.ZombieState.active.value) R.drawable.zombie_brain else R.drawable.logo_brain)
            if (d == null) null else {
                val sz = 128
                val bmp = android.graphics.Bitmap.createBitmap(sz, sz, android.graphics.Bitmap.Config.ARGB_8888)
                val cv = android.graphics.Canvas(bmp)
                d.setBounds(0, 0, sz, sz)
                d.draw(cv)
                bmp.asImageBitmap()
            }
        } catch (_: Exception) { null }
    }

    // Toutes les images sont décodées hors du fil principal (voir ArtList.kt) : le jeu s'ouvre aussitôt, sur l'intro.
    val artScope = rememberCoroutineScope()
    // Fonds de stage pixel-art : celui qui défile, le suivant, et le précédent le temps de passer de l'un à l'autre.
    val stageBg = remember { ArtList(ctx.resources, artScope, SH_BGS, keep = 3) }
    val arts = remember { ArtList(ctx.resources, artScope, SH_ARTS, keep = 3, readable = true) }
    // Sprites communs à tous les stages, prêts bien avant la fin de l'intro.
    var sprites by remember { mutableStateOf<ShSprites?>(null) }
    LaunchedEffect(Unit) { sprites = loadShSprites(ctx, stageBg) }
    // Sprites IA propres à un stage (mid-boss, ennemis, destructibles) : le stage en cours, et le prochain préparé d'avance.
    val stageSets = remember { androidx.compose.runtime.mutableStateMapOf<Int, ShStageArt>() }
    val stagesLoading = remember { HashSet<Int>() }
    LaunchedEffect(phase, level, startLevel, pendingLevel, mode) {
        val next = when (phase) {
            ShPhase.CINEMA, ShPhase.MODE, ShPhase.SHIP, ShPhase.SCORES -> if (mode == ShMode.BOSSRUSH) 1 else startLevel
            ShPhase.STAGE_RESULT, ShPhase.SHIP_EXIT -> pendingLevel
            else -> if (mode == ShMode.BOSSRUSH && level < RUSH_BOSSES) level + 1 else level
        }
        stageSets.keys.toList().forEach { if (it != level && it != next) stageSets.remove(it) }
        // illustrations plein écran des écrans qui suivent
        when (phase) {
            ShPhase.CINEMA -> arts.warm(listOf(shArt(R.drawable.cs_mascot), shArt(R.drawable.cs_intro), shArt(R.drawable.cs_menu)))
            ShPhase.MODE, ShPhase.SHIP -> arts.warm(listOf(shStageArt(next), shArt(R.drawable.cs_menu)))
            ShPhase.PLAYING -> arts.warm(listOf(shArt(R.drawable.cs_gameover), shWinArt(level)))
            ShPhase.STAGE_RESULT -> arts.warm(listOf(if (finalToCongrats) shArt(R.drawable.cs_victory) else shStageArt(next), shWinArt(level)))
            ShPhase.CONGRATS, ShPhase.GAME_OVER -> arts.warm(shArt(R.drawable.cs_intro))
            else -> {}
        }
        for (lv in intArrayOf(level, next)) if (lv !in stageSets && stagesLoading.add(lv)) artScope.launch {
            try { stageSets[lv] = loadShStage(ctx, lv) } finally { stagesLoading.remove(lv) }
        }
        stageBg.warm(level - 1)
        stageBg.warm(next - 1)
    }

    // Taille d'écran pour laquelle la partie est construite. Une ROTATION en pleine partie ne doit PAS recréer le jeu :
    // avant, la partie était clé sur la taille du Canvas, et tourner l'écran relançait le stage depuis son début (score,
    // vies, bombes, puissance, pièces revenaient aux valeurs d'entrée du stage, ennemis et directeur repartaient à zéro).
    // La taille est donc FIGÉE pendant un run : le jeu garde son monde et il est affiché mis à l'échelle (bandes noires)
    // dans le nouvel écran ; la nouvelle orientation n'est adoptée qu'au prochain run/stage (runToken) ou dans les menus.
    val sizeLock = remember { ShSizeLock() }
    val menuPhase = phase == ShPhase.CINEMA || phase == ShPhase.MODE || phase == ShPhase.SHIP ||
        phase == ShPhase.SCORES || phase == ShPhase.NAME_ENTRY
    val gameSize = if (sizeLock.size == IntSize.Zero || sizeLock.token != runToken || menuPhase) canvasSize else sizeLock.size
    sizeLock.size = gameSize; sizeLock.token = runToken
    // (dans les menus, qui couvrent tout l'écran, aucune partie ne tourne dessous)
    val stageArt = stageSets[level]
    val artReady = sprites != null && stageArt != null
    val game = remember(runToken, gameSize, mode, ship, menuPhase, artReady) {
        if (gameSize == IntSize.Zero || menuPhase || stageArt == null || !artReady) null
        else ShmupGame(
            // Vague B : le monde fait 1.5 écran de large, la caméra suit le vaisseau.
            gameSize.width * 1.5f, gameSize.height.toFloat(), mode, ship,
            viewW = gameSize.width.toFloat(),
            level = level, initLives = carryLives, initPower = carryPower, initBombs = carryBombs,
            initScore = carryScore, initCoins = carryCoins, initPerfect = carryPerfect,
            midBossSprites = stageArt.midBoss, enemySprites = stageArt.enemies, cannonSprites = stageArt.cannons
        )
    }

    DisposableEffect(Unit) { onDispose { GameMusic.stop() } }

    // menu pause pendant tout un stage (intro, combat, mort du boss, envol, bilan) : gèle aussi le directeur et les minuteries
    val pause = rememberGamePause(when (phase) {
        ShPhase.INTRO, ShPhase.PLAYING, ShPhase.LEVEL_CLEAR, ShPhase.BOSS_DYING, ShPhase.SHIP_EXIT, ShPhase.DEATH, ShPhase.STAGE_RESULT -> true
        else -> false
    })
    LaunchedEffect(pause.open) { shmupAppPaused = pause.open }
    // PAUSE quand l'app passe en arrière-plan (ON_PAUSE précède toujours ON_STOP) : musique et SFX coupés, et le JEU
    // est gelé — boucle de simulation (voir plus bas) + directeur et minuteries (shDelay). Avant, le directeur
    // continuait d'empiler les vagues hors de l'app et on pouvait y mourir sans rien voir.
    DisposableEffect(Unit) {
        val owner = ctx.findActivity() as? androidx.lifecycle.LifecycleOwner
        shmupAppPaused = false
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> {
                    shmupAppPaused = true             // gèle la simulation et le directeur (le son : AudioGuard)
                }
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> {
                    shmupAppPaused = pause.open
                }
                else -> {}
            }
        }
        owner?.lifecycle?.addObserver(obs)
        onDispose { shmupAppPaused = false; owner?.lifecycle?.removeObserver(obs) }
    }

    // Plein écran immersif pendant Crimson Sky : les barres système sont masquées,
    // le fond sombre du jeu occupe donc tout l'écran (barre de notif + barre Android).
    DisposableEffect(Unit) {
        val act = ctx.findActivity()
        com.goodbrainrot.app.forceImmersive = true      // reste masqué même après un refocus
        act?.applyImmersive(true)
        onDispose {
            com.goodbrainrot.app.forceImmersive = false
            act?.applyImmersive(com.goodbrainrot.app.Settings.babyMode.value)
        }
    }

    // Boucle de rendu/physique
    LaunchedEffect(game, phase) {
        if (game == null) return@LaunchedEffect
        var last = 0L
        // (tout se fait DANS l'image : le geste et le tir se voient une image plus tôt)
        while (true) withFrameNanos { now ->
            // App en arrière-plan : rien ne bouge ; au retour, la 1re frame repart d'un dt nul (pas de saut de temps).
            if (shmupAppPaused) { last = 0L; return@withFrameNanos }
            if (last != 0L) {
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                game.updateAmbient(dt)
                if (phase == ShPhase.PLAYING) {
                    // SCORE ATTACK : chrono ; à 0 la partie s'arrête proprement sur le tableau des scores
                    var timeUp = false
                    if (mode == ShMode.SCORE) {
                        scoreTimeLeft -= dt
                        if (scoreTimeLeft <= 0f) {
                            scoreTimeLeft = 0f
                            timeUp = true
                            GameMusic.stop(); SoundEngine.playVictory()
                            // score RÉEL du jeu, figé ici : c'est le même nombre qui est enregistré puis affiché
                            hudScore = game.score; hudCoins = game.coinCount
                            newBest = HighScores.record(scoreKey, hudScore)
                            phase = ShPhase.SCORES
                        }
                    }
                    if (!timeUp) {
                        if (mode == ShMode.BOSSRUSH) rushTime += dt
                        // hit-stop : micro-gel du jeu à l'impact (le rendu continue)
                        if (game.hitStop > 0f) game.hitStop = max(0f, game.hitStop - dt)
                        else game.update(dt)
                        hudScore = game.score; hudLives = game.lives; hudMult = game.mult
                        hudPower = game.power; hudBombs = game.bombs; hudCoins = game.coinCount
                        hudBossWarn = game.bossWarn > 0f
                        hudBossWarnBoss = game.bossWarnBoss
                        bossFrac = game.boss?.let { it.hp.toFloat() / it.maxHp } ?: -1f
                        if (game.gameOver) {
                            GameMusic.stop()
                            game.explodePlayer()          // le vaisseau explose d'abord
                            phase = ShPhase.DEATH
                        }
                    }
                }
                frameTick++
            }
            last = now
        }
    }

    // Directeur : scénario du niveau courant (game.level), enchaînement des niveaux.
    LaunchedEffect(game, runToken) {
        if (game == null) return@LaunchedEffect
        val lvl = game.level
        while (phase != ShPhase.PLAYING) shDelay(60)
        // ---- SCORE ATTACK : 2 minutes de vagues continues (mini-boss à mi-course), pas de boss de fin
        if (mode == ShMode.SCORE) {
            scoreTimeLeft = SCORE_ATTACK_S
            shDelay(600)
            game.dropPowerUp(); game.dropPowerUp()
            var loop = 0
            while (phase == ShPhase.PLAYING && !game.gameOver) {
                // enchaînement d'escadrons variés (trajectoires, tenailles, canonnières) entrecoupé d'essaims à pulvériser
                val k = 7 + (loop / 2).coerceAtMost(5)
                val sh = 1 + loop % 4
                when (loop % 8) {
                    0 -> { game.spawnSquad(P_SWOOP, k, Kind.DRONE, shot = sh); game.spawnSquad(P_SWOOP, k, Kind.DRONE, mirror = true, shot = sh) }
                    1 -> game.spawnMixedSwarm(22 + (loop * 2).coerceAtMost(20))
                    2 -> { game.spawnSquad(P_PINCER, k, Kind.INTERCEPTOR, shot = sh, every = 2); game.spawnSquad(P_PINCER, k, Kind.INTERCEPTOR, mirror = true, shot = sh, every = 2) }
                    3 -> { game.spawnGunships(2, loop); game.spawnSquad(P_SNAKE, k + 2, Kind.DRONE, gap = 0.26f, shot = sh, every = 4) }
                    4 -> game.spawnSwarm(Kind.DRONE, 24 + (loop * 2).coerceAtMost(24))
                    5 -> { game.spawnSquad(P_CROSS, k, Kind.INTERCEPTOR, shot = sh, every = 2); game.spawnSquad(P_CROSS, k, Kind.INTERCEPTOR, mirror = true, shot = sh, every = 2); game.spawnDivers(4) }
                    6 -> { game.spawnFormation(8, Kind.INTERCEPTOR, loop / 8 % 3, shoot = true); game.spawnSquad(P_LOOP, k, Kind.DRONE, shot = sh, repeatShot = true) }
                    else -> { game.spawnSquad(P_CIRCLE, k + 2, Kind.DRONE, shot = sh, repeatShot = true); game.spawnGunships(1, loop + 1) }
                }
                if (loop % 3 == 1) game.dropPowerUp()
                if (loop == 6) { GameMusic.playBoss(ctx); game.spawnMiniBoss()
                    while (game.miniBossAlive() && !game.gameOver && phase == ShPhase.PLAYING) shDelay(80)
                    if (phase == ShPhase.PLAYING) GameMusic.playStage(ctx, lvl) }
                var acc = 0f
                shDelay(900)
                while (acc < 9000f && !game.gameOver && phase == ShPhase.PLAYING) {
                    if (game.gruntCount() <= 4 && game.flyingCount() == 0) break
                    shDelay(90); acc += 90f
                }
                shDelay(500)
                loop++
            }
            return@LaunchedEffect
        }
        // Après un continue : super power-up (met au niveau MAX) juste après l'entrée.
        if (pendingMega) { pendingMega = false; shDelay(500); game.dropMegaPowerUp() }
        suspend fun wait(s: Float) {
            val end = s * 1000; var acc = 0f
            while (acc < end) { if (game.gameOver) return; shDelay(50); acc += 50 }
        }
        suspend fun untilBossDead() { while (game.bossAlive() && !game.gameOver) shDelay(80) }
        // Attend que l'essaim soit presque nettoyé (ou expiration).
        suspend fun waitCleared(maxS: Float) {
            var acc = 0f
            while (acc < maxS * 1000 && !game.gameOver) {
                if (game.gruntCount() <= 4) break
                shDelay(90); acc += 90
            }
        }
        // Escadrons : on attend qu'ils aient fini leur vol (détruits ou repartis) ; formation : qu'il n'en reste presque plus.
        suspend fun waitSquads(maxS: Float) {
            var acc = 0f; shDelay(900)
            while (acc < maxS * 1000 && !game.gameOver) { if (game.flyingCount() == 0 && acc >= 2400f) break; shDelay(90); acc += 90 }
        }
        suspend fun waitFormation(maxS: Float) {
            var acc = 0f; shDelay(1500)
            while (acc < maxS * 1000 && !game.gameOver) { if (game.formationCount() <= 1) break; shDelay(90); acc += 90 }
        }
        // Gros essaim : déferle, on le laisse se faire pulvériser, puis une pause (plus d'air).
        suspend fun waveSwarm(kind: Kind, count: Int, maxWait: Float): Boolean {
            if (game.gameOver) return false
            game.spawnSwarm(kind, count)
            waitCleared(maxWait); wait(1.0f)
            return !game.gameOver
        }
        // Essaim mixte (drones + intercepteurs) — diversité.
        suspend fun waveMixed(count: Int, maxWait: Float): Boolean {
            if (game.gameOver) return false
            game.spawnMixedSwarm(count)
            waitCleared(maxWait); wait(1.0f)
            return !game.gameOver
        }
        // Formation en V/arc — diversité.
        suspend fun waveArc(kind: Kind, count: Int, maxWait: Float): Boolean {
            if (game.gameOver) return false
            game.spawnArc(kind, count)
            waitCleared(maxWait); wait(1.0f)
            return !game.gameOver
        }

        // Distribution des power-ups : juste assez pour atteindre le max AVANT le boss si
        // tout est ramassé. Les mini-boss en lâchent 1 chacun ; le reste est semé au fil du
        // niveau, et le dernier est forcé juste avant le boss.
        val miniDrops = when { lvl == 6 -> 0; lvl == 1 -> 1; else -> 2 }
        var pupBudget = (max(0, 8 - game.power - miniDrops) *
            com.goodbrainrot.app.Settings.shmupPowerupFreq.floatValue).roundToInt()
        fun tryPup() { if (pupBudget > 0) { game.dropPowerUp(); pupBudget-- } }
        suspend fun drainPupsBeforeBoss() {
            while (pupBudget > 0 && !game.gameOver) { game.dropPowerUp(); pupBudget--; wait(0.5f) }
        }

        // Tailles d'essaims qui grossissent avec le niveau (gros mais peu tirent).
        val small = 16 + lvl * 4                       // 20..36
        val big = (40 + lvl * 8).coerceAtMost(85)      // 48..85

        if (mode == ShMode.BOSSRUSH) {
            // BOSS RUSH : pas de vagues, le boss du niveau arrive directement (le 6e = boss final caché)
            wait(0.8f); if (game.gameOver) return@LaunchedEffect
            game.dropPowerUp()
            wait(1.0f); if (game.gameOver) return@LaunchedEffect
            GameMusic.playBoss(ctx)
            if (lvl >= RUSH_BOSSES) game.spawnTrueLastBoss() else game.spawnBoss()
            untilBossDead()
        } else if (lvl == 6) {
            // Niveau caché : gauntlet dense + mid-boss par PAIRES, puis TRUE LAST BOSS
            if (!waveArc(Kind.INTERCEPTOR, 40, 6f)) return@LaunchedEffect
            tryPup()
            // Mid-boss deux par deux (rush du niveau bonus)
            val pairRushes = ((game.midBossSpriteCount() + 1) / 2).coerceIn(2, 4)
            repeat(pairRushes) {
                GameMusic.playBoss(ctx)
                game.spawnMiniBossPair()
                while (game.miniBossAlive() && !game.gameOver) shDelay(80)
                if (game.gameOver) return@LaunchedEffect
                GameMusic.playStage(ctx, lvl); wait(1.0f)
            }
            if (!waveMixed(60, 7f)) return@LaunchedEffect
            tryPup()
            game.dropGiant()
            if (!waveSwarm(Kind.INTERCEPTOR, 85, 8f)) return@LaunchedEffect
            game.dropBlackhole()
            drainPupsBeforeBoss()
            GameMusic.playBoss(ctx)
            game.spawnTrueLastBoss(); untilBossDead()
        } else {
            // Chaque niveau a ses motifs de tir : visé simple -> double tir droit -> éventail -> rafale -> anneau
            val shotA = when (lvl) { 1 -> 1; 2 -> 5; 3 -> 2; 4 -> 4; else -> 2 }
            val shotB = when (lvl) { 1 -> 1; 2 -> 1; 3 -> 3; 4 -> 2; else -> 4 }
            val n = 5 + lvl                                   // taille d'un escadron : 6..10
            // ---- Acte 1 : on apprend à lire les trajectoires
            // deux plongeons en U, un de chaque côté (le second part quand le premier est au milieu)
            game.spawnSquad(P_SWOOP, n, Kind.DRONE, shot = shotA, every = 3)
            wait(2.0f); if (game.gameOver) return@LaunchedEffect
            game.spawnSquad(P_SWOOP, n, Kind.DRONE, mirror = true, shot = shotA, every = 3)
            waitSquads(9f); wait(0.8f); if (game.gameOver) return@LaunchedEffect
            // une formation en V vient se poster et tire par vague, de gauche à droite
            game.spawnFormation(5 + lvl / 2 * 2, Kind.INTERCEPTOR, 0, shoot = true)
            waitFormation(9f); wait(0.8f); if (game.gameOver) return@LaunchedEffect
            tryPup()
            // deux serpents qui se croisent sur toute la hauteur
            game.spawnSquad(P_SNAKE, n + 2, Kind.DRONE, gap = 0.26f, shot = shotB, every = 4)
            wait(1.6f); if (game.gameOver) return@LaunchedEffect
            game.spawnSquad(P_SNAKE, n + 2, Kind.DRONE, mirror = true, gap = 0.26f, shot = shotB, every = 4)
            waitSquads(11f); wait(0.8f); if (game.gameOver) return@LaunchedEffect
            tryPup()
            // Niveau 2 : champ de murs à franchir/détruire
            if (lvl == 2) { game.spawnWall(ObKind.WALL); wait(3.2f); if (game.gameOver) return@LaunchedEffect
                            game.spawnWall(ObKind.WALL); wait(3.2f); if (game.gameOver) return@LaunchedEffect }
            // bouquet final de l'acte : le gros essaim à pulvériser
            if (!waveSwarm(Kind.DRONE, big, 8f)) return@LaunchedEffect
            // 1er mini-boss
            GameMusic.playBoss(ctx)
            game.spawnMiniBoss(); untilBossDead(); if (game.gameOver) return@LaunchedEffect
            GameMusic.playStage(ctx, lvl); wait(1.2f)
            game.dropGiant()                     // item géant (un par stage)
            // ---- Acte 2 : attaques par les côtés, premières canonnières
            // tenaille : deux files arrivent des deux coins en même temps et se referment au centre
            game.spawnSquad(P_PINCER, n - 1, Kind.INTERCEPTOR, shot = shotA, every = 2)
            game.spawnSquad(P_PINCER, n - 1, Kind.INTERCEPTOR, mirror = true, shot = shotA, every = 2)
            waitSquads(9f); wait(0.8f); if (game.gameOver) return@LaunchedEffect
            tryPup()
            // canonnières (un motif de balles par niveau) escortées par un balayage latéral
            game.spawnGunships(1 + lvl / 3, lvl - 1)
            wait(2.4f); if (game.gameOver) return@LaunchedEffect
            game.spawnSquad(P_SIDE, n, Kind.DRONE, mirror = lvl % 2 == 0, shot = shotB, every = 3)
            waitSquads(14f); wait(0.8f); if (game.gameOver) return@LaunchedEffect
            // canons fixes + kamikazes qui piquent sur le vaisseau : il faut bouger
            game.spawnCannons(1 + lvl / 3)
            game.spawnDivers(3 + lvl / 2)
            wait(3.2f); if (game.gameOver) return@LaunchedEffect
            game.spawnSquad(P_LOOP, n + 1, Kind.DRONE, gap = 0.28f, shot = shotA, every = 3, repeatShot = lvl >= 3)
            waitSquads(11f); wait(0.8f); if (game.gameOver) return@LaunchedEffect
            // Niveau 4 : ligne de bâtiments à raser
            if (lvl == 4) { game.spawnWall(ObKind.BUILDING); wait(3.4f); if (game.gameOver) return@LaunchedEffect
                            game.spawnWall(ObKind.BUILDING); wait(3.4f); if (game.gameOver) return@LaunchedEffect }
            if (!waveSwarm(Kind.DRONE, big, 8f)) return@LaunchedEffect           // 2e gros essaim
            // 2e mini-boss à partir du niveau 2. Le stage 5 en enchaîne AUTANT que de sprites
            // de mid-boss IA disponibles (le 1er mini-boss ci-dessus compte déjà pour 1).
            // Autant de mid-boss que de sprites IA validés pour ce niveau (3), le 1er compte déjà.
            val extraMini = (game.midBossSpriteCount() - 1).coerceIn(0, 5)
            repeat(extraMini) {
                GameMusic.playBoss(ctx)
                game.spawnMiniBoss(); untilBossDead(); if (game.gameOver) return@LaunchedEffect
                GameMusic.playStage(ctx, lvl); wait(1.2f)
            }
            // ---- Acte 3 : tout s'enchaîne, la pression monte jusqu'au boss
            // deux diagonales qui se croisent au milieu de l'écran
            game.spawnSquad(P_CROSS, n, Kind.INTERCEPTOR, gap = 0.26f, shot = shotB, every = 2)
            game.spawnSquad(P_CROSS, n, Kind.INTERCEPTOR, mirror = true, gap = 0.26f, shot = shotB, every = 2)
            waitSquads(8f); wait(0.6f); if (game.gameOver) return@LaunchedEffect
            // Escadron LOURD : peu d'ennemis mais coriaces (diversité de rythme)
            game.spawnHeavies(2 + lvl / 2); waitCleared(9f); wait(1.0f)
            if (game.gameOver) return@LaunchedEffect
            game.dropBlackhole()                 // item trou noir (aspire tout + points)
            tryPup()
            // la ronde : un escadron tourne autour du centre pendant qu'une formation à deux rangs se poste
            game.spawnSquad(P_CIRCLE, n + 2, Kind.DRONE, gap = 0.30f, shot = shotA, every = 3, repeatShot = true)
            wait(2.5f); if (game.gameOver) return@LaunchedEffect
            game.spawnFormation(6 + lvl / 2 * 2, Kind.INTERCEPTOR, if (lvl >= 3) 2 else 1, shoot = true)
            waitSquads(11f); waitFormation(6f); wait(0.8f); if (game.gameOver) return@LaunchedEffect
            // canonnières au motif suivant + kamikazes, puis essaim mixte
            game.spawnGunships(1 + lvl / 2, lvl + 1)
            game.spawnDivers(2 + lvl / 2)
            waitSquads(15f); wait(0.8f); if (game.gameOver) return@LaunchedEffect
            if (!waveMixed(small + 10, 6f)) return@LaunchedEffect
            if (lvl >= 3 && !waveSwarm(Kind.DRONE, big, 8f)) return@LaunchedEffect
            // dernier(s) power-up(s) juste avant le boss (max atteignable si tout ramassé)
            drainPupsBeforeBoss()
            // Boss
            GameMusic.playBoss(ctx)
            game.spawnBoss(); untilBossDead()
        }
        if (game.gameOver) return@LaunchedEffect

        // Boss battu : mort spectaculaire (il explose et TOMBE), commune à tous les niveaux.
        val isFinal = if (mode == ShMode.BOSSRUSH) lvl >= RUSH_BOSSES else (lvl == 6) || (lvl == LAST_LEVEL && !game.perfect)
        game.eBullets.clear(); game.enemies.clear(); game.bullets.clear(); game.obstacles.clear()
        phase = ShPhase.BOSS_DYING
        game.beginBossFall()
        // explosion plus longue (retour utilisateur)
        val bursts = if (isFinal) 16 else 11
        repeat(bursts) { i ->
            if (i % 2 == 0) SoundEngine.playExplosion(true)
            shDelay(190)
        }
        game.endBossFall()               // explosion finale géante
        SoundEngine.playExplosion(true)
        shDelay(820)
        // attend que les pièces aspirées soient toutes ramassées avant l'envol
        run { var w = 0f; while (game.coins.isNotEmpty() && w < 2.0f) { shDelay(60); w += 0.06f } }

        if (!isFinal) {
            carryLives = game.lives; carryPower = game.power; carryBombs = game.bombs
            carryScore = game.score; carryCoins = game.coinCount; carryPerfect = game.perfect
            // « STAGE CLEAR » s'affiche EN MÊME TEMPS que l'envol du vaisseau, et reste
            // jusqu'à ce qu'il ait quitté l'écran.
            clearPerfect = game.stageHitless
            clearBanner = true
            phase = ShPhase.SHIP_EXIT
            game.beginShipExit()
            SoundEngine.playVictory()
            SoundEngine.playWhoosh()
            if (clearPerfect) {
                repeat(3) { Haptics.heavy(); shDelay(150) }  // 2-3 vibrations pour PERFECT
                shDelay(1250)
            } else {
                shDelay(1700)  // le temps que le vaisseau sorte de l'écran
            }
            clearBanner = false
            // Boss Rush : pas de récap entre deux boss, on enchaîne directement sur le suivant
            if (mode == ShMode.BOSSRUSH) { level = lvl + 1; runToken++; phase = ShPhase.INTRO; return@LaunchedEffect }
            // Récap du stage : le directeur s'arrête ici, le joueur reprend via onContinue.
            pendingLevel = if (lvl == LAST_LEVEL) 6 else lvl + 1
            phase = ShPhase.STAGE_RESULT
            return@LaunchedEffect
        } else {
            // Fin du jeu : le vaisseau s'envole vers le haut et sort de l'écran (façon intro).
            trueEnd = (lvl == 6)
            GameMusic.stop()
            phase = ShPhase.SHIP_EXIT
            game.beginShipExit()
            SoundEngine.playWhoosh()
            shDelay(1500)
            SoundEngine.playFanfare()
            if (mode == ShMode.BOSSRUSH) {
                // bonus de vitesse : 50 points par seconde gagnée sous les 10 minutes, puis tableau des scores
                rushBonus = ((600f - rushTime).coerceAtLeast(0f) * 50f).toInt()
                hudScore = game.score + rushBonus
                newBest = HighScores.record(scoreKey, hudScore)
                phase = ShPhase.SCORES
                return@LaunchedEffect
            }
            carryScore = game.score      // score final pour le tableau
            // score RÉEL de fin de run (le miroir du HUD s'arrêtait à la mort du boss : les trésors aspirés ensuite
            // manquaient) ; le bonus « aucun dégât » du dernier stage s'y ajoute à la sortie du récap.
            hudScore = game.score; hudCoins = game.coinCount
            // Récap de tout ce qui a été récupéré, PUIS l'écran de remerciements.
            finalToCongrats = true
            phase = ShPhase.STAGE_RESULT
        }
    }

    // Musique des menus / intro (hangar, sélection, écrans de fin)
    LaunchedEffect(phase) {
        when (phase) {
            ShPhase.CINEMA, ShPhase.MODE, ShPhase.SHIP,
            ShPhase.CONGRATS, ShPhase.NAME_ENTRY, ShPhase.SCORES -> GameMusic.playMenu(ctx)
            else -> {}
        }
    }

    // Transition fin d'intro -> jeu
    LaunchedEffect(phase, game) {
        if (phase == ShPhase.INTRO && game != null) {
            game.warp = 4.5f
            GameMusic.playStage(ctx, game.level)
            shDelay(if (game.level == 1 || game.level == 6) 2700L else 1700L)
            game.beginShipEnter()          // le vaisseau arrive vite depuis le bas
            phase = ShPhase.PLAYING
        }
        if (phase == ShPhase.DEATH) {
            // laisse l'explosion du vaisseau se jouer, puis l'écran GAME OVER illustré
            shDelay(1500)
            phase = ShPhase.GAME_OVER
        }
    }

    // Le jeu occupe TOUT l'écran (derrière la barre de notif + la barre Android) :
    // on annule le safeDrawingPadding du parent en étendant la mise en page des insets.
    val safeInsets = WindowInsets.safeDrawing
    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val t = safeInsets.getTop(this)
                val b = safeInsets.getBottom(this)
                val l = safeInsets.getLeft(this, layoutDirection)
                val r = safeInsets.getRight(this, layoutDirection)
                val placeable = measurable.measure(
                    Constraints.fixed(constraints.maxWidth + l + r, constraints.maxHeight + t + b)
                )
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-l, -t) }
            }
            .fillMaxSize()
            .background(Color(0xFF07060F))
            .onSizeChanged { canvasSize = it }
    ) {
        // --- Rendu du jeu ---
        if (game != null) {
            // (le compteur de frames est lu DANS le bloc de dessin, plus dans la composition : chaque frame ne
            //  redessine que le Canvas au lieu de recomposer tout l'écran)
            val tapTimes = remember { ArrayList<Long>() }
            // Écran tourné en pleine partie : le jeu (construit pour gameSize) est centré et réduit pour tenir dans le
            // Canvas actuel (fit = 1 dans le cas normal, où les deux tailles sont égales).
            val gw = gameSize.width; val gh = gameSize.height
            val cw = if (canvasSize.width > 0) canvasSize.width else gw
            val ch = if (canvasSize.height > 0) canvasSize.height else gh
            val fit = if (cw == gw && ch == gh) 1f else min(cw.toFloat() / gw, ch.toFloat() / gh)
            // point écran (Canvas plein écran) -> point du jeu
            fun toGame(p: Offset) = Offset((p.x - cw / 2f) / fit + gw / 2f, (p.y - ch / 2f) / fit + gh / 2f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // Clé sur runToken/la partie (pas sur la phase) : le geste survit à la transition
                    // intro -> jeu (sinon le déplacement se fige jusqu'à un nouveau toucher). Les gestes sont captés sur
                    // tout l'écran, même dans les bandes noires d'un écran tourné.
                    .pointerInput(runToken, game, fit, cw, ch) {
                        // Le vaisseau reste SOUS le doigt : on mémorise le décalage doigt->vaisseau au début
                        // du geste et on vise une position ABSOLUE écran (compensée par la caméra horizontale).
                        // Avant, on appliquait le delta du doigt en coordonnées monde : la caméra suivant le
                        // vaisseau, celui-ci « prenait du retard » sur le doigt et finissait à côté.
                        var offX = 0f; var offY = 0f
                        detectDragGestures(
                            onDragStart = { s -> val p = toGame(s); offX = game.px - (p.x + game.camX); offY = game.py - p.y },
                            onDrag = { change, _ ->
                                change.consume()
                                val p = toGame(change.position)
                                val tx = p.x + game.camX + offX
                                val ty = p.y + offY
                                game.movePlayer(tx - game.px, ty - game.py)
                            }
                        )
                    }
                    // Triple-tap rapide = lâcher une bombe.
                    .pointerInput(runToken, game) {
                        detectTapGestures(onTap = {
                            val now = System.currentTimeMillis()
                            tapTimes.add(now)
                            tapTimes.removeAll { now - it > 450 }
                            if (tapTimes.size >= 2) { tapTimes.clear(); game.tryBomb() }
                        })
                    }
            ) {
                Canvas(
                    modifier = Modifier
                        // le Canvas garde EXACTEMENT la taille du jeu (en px), centré, puis réduit de [fit]
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(Constraints.fixed(gw, gh))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                placeable.place((constraints.maxWidth - gw) / 2, (constraints.maxHeight - gh) / 2)
                            }
                        }
                        .then(if (fit != 1f) Modifier.graphicsLayer { scaleX = fit; scaleY = fit; clip = true } else Modifier)
                ) {
                    @Suppress("UNUSED_EXPRESSION") frameTick   // lecture d'état en phase de DESSIN : déclenche le redraw
                    sprites?.let { drawGame(game, phase, logo, it) }
                }
            }
        }

        // --- HUD ---
        if (phase == ShPhase.PLAYING || phase == ShPhase.GAME_OVER) {
            ShmupHud(hudScore, hudLives, hudMult, hudPower, hudBombs, hudCoins, level, mode, bossFrac)
        }

        // --- Overlays ---
        androidx.compose.runtime.CompositionLocalProvider(LocalShArts provides arts) { when (phase) {
            ShPhase.CINEMA -> CinematicIntro(onDone = { SoundEngine.playUi(); phase = ShPhase.MODE })
            ShPhase.MODE -> ModeSelect(
                onPick = { m -> SoundEngine.playUi(); mode = m; phase = ShPhase.SHIP },
                onBack = onBack,
                onOptions = { SoundEngine.playUi(); showOptions = true }
            )
            ShPhase.SHIP -> ShipSelect(
                startLevel = startLevel,
                onLevel = { lv -> SoundEngine.playUi(); startLevel = lv },
                sprites = sprites, logo = logo,
                onPick = { s -> SoundEngine.playUi(); ship = s; startRun() },
                onBack = { phase = ShPhase.MODE },
                showLevels = mode != ShMode.BOSSRUSH
            )
            ShPhase.INTRO -> IntroOverlay(level, if (level == 1 || level == 6) 2.7f else 1.7f)  // = délais de l'intro ci-dessus
            ShPhase.LEVEL_CLEAR -> CenterBanner(
                if (game?.stageHitless == true) "PERFECT" else "STAGE $level CLEAR",
                if (game?.stageHitless == true) GOLD else CYAN
            )
            ShPhase.STAGE_RESULT -> game?.let { g -> sprites?.let { sprites ->
                StageResult(
                    level = level.coerceIn(1, 6),   // niveau 6 -> écran de victoire du niveau 6
                    coinsByValue = g.coinsByValue,
                    timeSec = g.stageElapsed,
                    hitless = g.stageHitless,
                    score = g.score,
                    scored = mode.scored,
                    shipImg = if (ship == ShShip.BRAINROT && logo != null) logo else playerImg(sprites, ship),
                    onContinue = {
                        // (garde : un double appui dans la même frame ne doit ni doubler le bonus ni sauter un niveau)
                        if (phase == ShPhase.STAGE_RESULT) {
                            // bonus « aucun dégât » : exactement celui que le récap vient d'afficher
                            val bonus = if (g.stageHitless && mode.scored) 5000 else 0
                            if (finalToCongrats) {
                                // fin du jeu : après le récap, on passe aux remerciements. Le score final = score réel
                                // + bonus du dernier stage (il était affiché ici mais jamais ajouté au score enregistré).
                                finalToCongrats = false
                                hudScore = g.score + bonus
                                // enregistré (avec la date) dès maintenant : Retour pendant les remerciements perdait le score
                                newBest = mode.scored && HighScores.record(scoreKey, hudScore)
                                phase = ShPhase.CONGRATS
                            } else {
                                // le stage suivant repart du score réel de celui-ci (trésors de fin compris) + bonus
                                carryScore = g.score + bonus; carryCoins = g.coinCount
                                level = pendingLevel; runToken++; phase = ShPhase.INTRO
                            }
                        }
                    }
                )
            } }
            ShPhase.BOSS_DYING -> {}   // on laisse l'explosion à l'écran
            ShPhase.SHIP_EXIT -> if (clearBanner) CenterBanner(
                if (clearPerfect) "PERFECT" else "STAGE CLEAR",
                if (clearPerfect) GOLD else CYAN
            )
            ShPhase.CONGRATS -> sprites?.let { sprites ->
                if (outroLogo) {
                    // Étape 2 : logo « un jeu GoodBrainRot » plein écran ; un clic -> high-scores.
                    OutroLogoScreen(onDone = {
                        if (phase == ShPhase.CONGRATS) {
                            outroLogo = false
                            phase = ShPhase.SCORES
                        }
                    })
                } else {
                    // Étape 1 : image de fin + remerciements ; un clic (CONTINUER) -> logo.
                    CongratsOverlay(
                        score = hudScore, scored = mode.scored, trueEnd = trueEnd,
                        shipImg = if (ship == ShShip.BRAINROT && logo != null) logo else playerImg(sprites, ship),
                        onContinue = { outroLogo = true }
                    )
                }
            }
            ShPhase.DEATH -> {}   // le vaisseau explose à l'écran (rendu dans le Canvas)
            ShPhase.GAME_OVER -> {
                // (gardes : un double appui ne consomme pas deux crédits et n'enregistre pas le score deux fois)
                val quit = {
                    if (phase == ShPhase.GAME_OVER) {
                        newBest = mode.scored && HighScores.record(scoreKey, hudScore)
                        phase = ShPhase.SCORES
                    }
                }
                // Retour = « Quitter » : sans cela il sortait du jeu et le score de la partie était perdu
                androidx.activity.compose.BackHandler(onBack = quit)
                GameOverOverlay(
                    credits = credits, score = hudScore, scored = mode.scored,
                    onContinue = { if (phase == ShPhase.GAME_OVER) continueRun() },
                    onQuit = quit
                )
            }
            ShPhase.NAME_ENTRY -> { phase = ShPhase.SCORES }   // (plus de saisie de nom)
            ShPhase.SCORES -> sprites?.let { sprites -> ScoreBoard(
                score = hudScore, scored = mode.scored, newBest = newBest, gameKey = scoreKey,
                shipImg = if (ship == ShShip.BRAINROT && logo != null) logo else playerImg(sprites, ship),
                subtitle = when (mode) {   // chaque tableau annonce sa difficulté / son mode
                    ShMode.BOSSRUSH -> "BOSS RUSH"; ShMode.SCORE -> "SCORE ATTACK"
                    ShMode.HARD -> stringResource(R.string.shmup_mode_hard)
                    else -> stringResource(R.string.shmup_mode_normal)   // (FACILE, non classé, montre le tableau NORMAL)
                },
                // Boss Rush terminé : le temps total et le bonus de vitesse qu'il a rapporté
                extra = if (mode == ShMode.BOSSRUSH && rushBonus >= 0) "%d:%02d   BONUS +%d".format(rushTime.toInt() / 60, rushTime.toInt() % 60, rushBonus) else null,
                onReplay = { phase = ShPhase.SHIP },   // rejouer = re-choisir son vaisseau
                onBack = onBack
            ) }
            ShPhase.PLAYING -> {
                // chrono du SCORE ATTACK, en haut au centre
                if (mode == ShMode.SCORE) {
                    // (état dérivé : l'écran n'est recomposé qu'à chaque seconde, pas à chaque frame)
                    val s by remember { derivedStateOf { scoreTimeLeft.toInt().coerceAtLeast(0) } }
                    Text("⏱ %d:%02d".format(s / 60, s % 60), color = if (s <= 10) CRIM else GOLD, fontFamily = PixelHud,
                        fontWeight = FontWeight.ExtraBold, fontSize = 20.sp,
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 44.dp))
                }
                // Boss Rush : numéro du boss + chrono total, en bas au centre (le haut est pris par la barre de vie du boss)
                if (mode == ShMode.BOSSRUSH) {
                    val s by remember { derivedStateOf { rushTime.toInt() } }
                    Text("BOSS ${level.coerceAtMost(RUSH_BOSSES)}/$RUSH_BOSSES  %d:%02d".format(s / 60, s % 60), color = GOLD, fontFamily = PixelHud,
                        fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, maxLines = 1,
                        style = androidx.compose.ui.text.TextStyle(shadow = androidx.compose.ui.graphics.Shadow(Color(0xE6000000), Offset(0f, 3f), 6f)),
                        // (à droite : les cases de bombes occupent le bas à gauche)
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 28.dp))
                }
                // Retour EN JEU : la pause ; la quitter revient au menu du shmup (choix du mode), pas à l'île.
                ShBackButton(onBack = pause::show)
                if (game != null) BombButton(hudBombs) { game.tryBomb() }
                if (hudBossWarn) BossWarningBanner(hudBossWarnBoss)
            }
        } }
        GamePauseMenu(pause, CRIM_DARK, onRestart = { finalToCongrats = false; clearBanner = false; startRun() }, onQuit = { finalToCongrats = false; clearBanner = false; GameMusic.stop(); runToken++; phase = ShPhase.MODE })
        if (showOptions) OptionsOverlay(onClose = { SoundEngine.playUi(); showOptions = false })
    }
}
