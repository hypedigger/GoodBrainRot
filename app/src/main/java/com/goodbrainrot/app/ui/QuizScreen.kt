package com.goodbrainrot.app.ui

import android.os.SystemClock
import android.util.Log
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.Haptics
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.MamaPairs
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.QuizRules
import com.goodbrainrot.app.data.QuizSpeed
import com.goodbrainrot.app.data.Rewards
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.data.animalsWithSound
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max

// ===========================================================================
// L'écran des quiz, le même pour tous : la question en haut (à gauche en paysage), les réponses dessous (à droite).
//
// Les règles, sans rien de punitif :
//  - bonne réponse : la case bondit, l'appli redit le nom, question suivante ;
//  - erreur : l'appli dit doucement ce qui a été touché, la case pâlit, la question est reposée ;
//  - après deux erreurs, les autres mauvaises cases s'effacent une à une : un petit finit toujours par trouver.
// Pendant que le nom est dit, les touchers sont ignorés : taper partout au hasard n'est jamais le chemin le plus rapide.
// Le contenu est dans QuizModel, l'habillage dans QuizScenery, les images dans QuizPhotos, la fin dans QuizEnd.
// ===========================================================================

/** Les cases ignorent les touchers pendant qu'elles arrivent (le doigt de la question d'avant). */
private const val ENTER_MS = 350L
/** Pause minimale après une erreur, même quand rien ne peut être dit. */
private const val WRONG_MS = 1100L
/** Durée minimale de la fête d'une bonne réponse. */
private const val RIGHT_MS = 1600L
/** Après [MISTAKES_BEFORE_HELP] erreurs : une mauvaise case de moins à chaque fois. */
private const val FADE_EVERY_MS = 1500L
/** Les quiz dont la question dit déjà le nom : une fois la réponse trouvée, on ne le redit pas. */
private val NAMED_BY_QUESTION = setOf(QuizType.LETTER, QuizType.NUMBER, QuizType.COLOR, QuizType.IMG_VEHICLE, QuizType.IMG_DINO, QuizType.IMG_FLOWER, QuizType.IMG_MIXED, QuizType.FLAG, QuizType.JOB)
private const val MISTAKES_BEFORE_HELP = 2

/** Attend la fin de la phrase en cours : au moins [min] ms, au plus [max]. */
private suspend fun awaitVoice(min: Long, max: Long) {
    delay(min)
    var left = max - min
    while (left > 0 && Tts.isSpeaking) { delay(40); left -= 40 }
}

@Composable
fun QuizScreen(type: QuizType, onBack: () -> Unit, onOpenReward: (String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pool = remember(type) { buildPool(context, type) }
    // Pas assez de contenu pour poser une question (assets absents…) : on ressort proprement
    // au lieu de planter sur un pool vide.
    if (pool.size < 2) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    // Nombre de propositions : palier Facile / Moyen / Difficile, choisi dans les options
    // ou (mode auto) déduit de l'âge et du niveau global de l'enfant ; jamais plus que le pool.
    val choiceCount = choicesFor(type).coerceAtMost(pool.size).coerceAtLeast(2)
    // « Maman et bébé » : uniquement les paires dont la photo du bébé est embarquée
    val mamaKeys = remember(type) { if (type == QuizType.MAMA) MamaPairs.playable(context) else emptyList() }
    val withCry = remember(type) { if (type == QuizType.MAMA || type == QuizType.IMG_ANIMAL || type == QuizType.IMG_MIXED) animalsWithSound(context) else emptySet() }
    val totalQuestions = Settings.quizQuestions.intValue
    val pointsCorrect = Settings.quizPointsCorrect.intValue
    val pointsWrong = Settings.quizPointsWrong.intValue

    var roundId by remember { mutableIntStateOf(0) }
    var questionNumber by remember { mutableIntStateOf(1) }
    var score by remember { mutableIntStateOf(0) }
    var sessionDone by remember { mutableStateOf(false) }
    var confettiTrigger by remember { mutableIntStateOf(0) }
    var flash by remember { mutableIntStateOf(0) }
    // Niveau atteint à afficher en grand quand l'enfant vient de monter (0 = rien)
    var levelUpTo by remember { mutableIntStateOf(0) }
    var newLevel by remember { mutableIntStateOf(0) }   // gagné pendant cette question, montré une fois le nom dit
    var sessionToken by remember { mutableIntStateOf(0) }
    // les pièces entrent dans la bourse à chaque réponse (quitter en route n'en fait perdre aucune), on les montre à la fin
    var earned by remember { mutableIntStateOf(0) }

    val catKey = remember(type) { categoryKey(type) }
    // Mode révision : la série ne porte que sur les items déjà vus mais encore fragiles
    var review by remember { mutableStateOf(false) }
    val reviewIds = remember(sessionToken) { Stats.reviewKeys(catKey).filter { id -> pool.any { it.id == id } }.toSet() }
    // Items déjà demandés dans la série en cours (remis à zéro à chaque nouvelle série)
    val usedTargets = remember(sessionToken) { mutableStateListOf<String>() }
    // Ce qu'a donné chaque question : les étoiles de l'en-tête, puis l'écran de fin
    val answers = remember(sessionToken) { mutableStateListOf<QuizAnswer>() }
    // ce qui a déjà sa médaille laisse sa place à du nouveau (jamais pendant une révision)
    val medals = remember(sessionToken) { mutableStateListOf<QuizItem>() }
    var medalsSeen by remember(sessionToken) { mutableStateOf(false) }
    val live = remember(sessionToken) {
        val won = QuizSpeed.medals()
        if (review || won.isEmpty() || type == QuizType.MAMA) pool else QuizSpeed.active(pool, max(totalQuestions, choiceCount)) { medalKey(type, it) in won }
    }
    val round = remember(roundId) {
        // Fenêtre qui s'élargit du classique vers l'exotique à mesure que l'enfant maîtrise des items (en révision :
        // tout le contenu). Largeur selon l'âge du profil, voir AgeRules (3-4 ans : compter jusqu'à 5, formes simples…).
        val window = if (review) live.size
            else AgeRules.poolSize(Profiles.current().age, type, Stats.learnedCount(catKey), choiceCount, live.size)
        val r = buildRound(
            type, live, window, choiceCount, usedTargets.toSet(), catKey,
            focus = if (review) reviewIds else emptySet(),
            mamaKeys = mamaKeys,
            previousId = usedTargets.lastOrNull(),
            known = if (live.size == pool.size) emptyList() else pool.filter { it !in live }
        )
        usedTargets.add(r.target.id)
        // la réponse dans le journal (tests automatisés) : adb shell setprop log.tag.QuizRound DEBUG
        if (Log.isLoggable("QuizRound", Log.DEBUG)) Log.d("QuizRound", "${r.target.id} of ${r.choices.map { it.id }}")
        r
    }

    // --- état de la question
    val tried = remember(roundId) { mutableStateListOf<String>() }      // mauvaises cases touchées, dans l'ordre
    val faded = remember(roundId) { mutableStateListOf<String>() }      // mauvaises cases effacées par l'appli
    var solved by remember(roundId) { mutableStateOf(false) }
    var busy by remember(roundId) { mutableStateOf(true) }              // l'appli parle : les touchers attendent
    val marks = remember(roundId) { mutableStateMapOf<Int, Int>() }     // « Compte » : objet touché → son numéro
    var together by remember(roundId) { mutableIntStateOf(0) }          // « Compte » : on recompte tous ensemble
    var hurry by remember(roundId) { mutableStateOf(false) }            // l'enfant a touché l'écran pour passer
    // la lumière dorée : partie avec la question, elle récompense celui qui trouve avant qu'elle s'éteigne
    var goldFrom by remember(roundId) { mutableLongStateOf(0L) }
    val goldMs = remember(roundId) { QuizSpeed.goldMs(type, round.choices.size, Profiles.current().age, if (round.count != null) round.target.spoken.toIntOrNull() ?: 0 else 0) }
    var asked by remember { mutableIntStateOf(0) }                      // fait partir les ondes du haut-parleur
    var resumed by remember { mutableIntStateOf(0) }
    val audible = remember(roundId, resumed) { quizAudible(context, type) }

    // bonne réponse : où se trouvent la case gagnante et le score (pixels, racine de la fenêtre)
    var targetRect by remember { mutableStateOf(Rect.Zero) }
    var scoreAt by remember { mutableStateOf(Offset.Zero) }
    // le score affiché monte quand les étoiles de la bonne réponse arrivent dessus, puis rebondit
    var shownScore by remember { mutableIntStateOf(score) }
    val scoreBump = remember { Animatable(1f) }
    LaunchedEffect(score) {
        if (score > shownScore) {
            delay(1000)
            shownScore = score
            scoreBump.snapTo(1.32f)
            scoreBump.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 420f))
        } else {
            shownScore = score
            scoreBump.snapTo(1f)
        }
    }

    // étoiles de la série finie : comptées une fois, car le dernier XP peut changer le nombre de réponses par question
    var seriesStars by remember { mutableIntStateOf(1) }

    fun ask() { asked++; askQuestion(context, type, round) }

    DisposableEffect(Unit) {
        if (type == QuizType.INSTRUMENT) EarInstrumentPlayer.preload(context)
        SoundEngine.warmJingles()
        // en quittant : plus aucun son ni consigne parlée du quiz
        onDispose { AnimalSoundPlayer.stop(); EarInstrumentPlayer.stop(); Tts.stop(); QuizPhotos.forget() }
    }
    // retour dans l'appli : la question s'est tue avec elle, on la repose
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        var away = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) away = true
            if (event == Lifecycle.Event.ON_RESUME && away) { away = false; resumed++ }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(roundId, sessionDone, resumed) {
        if (sessionDone || solved) return@LaunchedEffect
        delay(ENTER_MS)
        if (tried.isEmpty() && !solved) busy = false
        delay(150)
        if (!busy) { goldFrom = SystemClock.uptimeMillis(); ask() }
        delay(8000)
        if (!solved && !busy && !Tts.isSpeaking) ask()   // dernier rappel
    }
    // après deux erreurs : les mauvaises cases qui restent s'effacent une à une
    LaunchedEffect(roundId, tried.size >= MISTAKES_BEFORE_HELP) {
        if (tried.size < MISTAKES_BEFORE_HELP) return@LaunchedEffect
        while (true) {
            delay(FADE_EVERY_MS)
            if (solved) return@LaunchedEffect
            val left = round.choices.filter { it.id != round.target.id && it.id !in tried && it.id !in faded }
            faded.add((left.randomOrNull() ?: return@LaunchedEffect).id)
        }
    }

    fun restart(asReview: Boolean) {
        AnimalSoundPlayer.stop(); EarInstrumentPlayer.stop(); Tts.stop()
        review = asReview
        score = 0; earned = 0; questionNumber = 1; sessionDone = false; levelUpTo = 0; newLevel = 0
        QuizPhotos.forget()
        sessionToken++; roundId++
    }

    fun gainXp(amount: Int) {
        if (amount <= 0) return
        val before = Profiles.level(Profiles.current().xp)
        Profiles.addXp(amount)
        val after = Profiles.level(Profiles.current().xp)
        if (after > before) newLevel = after
    }

    fun onRight() {
        solved = true; busy = true
        val mistakes = tried.size
        val fast = mistakes == 0 && (goldFrom == 0L || SystemClock.uptimeMillis() - goldFrom < goldMs)
        val knewIt = round.target.id in Stats.learnedKeys(catKey)
        score += pointsCorrect * (if (fast) QuizSpeed.GOLD else 1)
        // La maîtrise ne compte que les réussites du premier coup : trouvée après une erreur, la question reste un
        // échec (enregistré à la première erreur). L'enfant, lui, continue normalement.
        if (mistakes == 0) Stats.recordAnswer(catKey, round.target.id, true)
        answers.add(QuizAnswer(round.target, mistakes == 0, newlyLearned = !knewIt && round.target.id in Stats.learnedKeys(catKey), fast = fast))
        val medal = type != QuizType.MAMA && QuizSpeed.record(medalKey(type, round.target), Stats.box(catKey, round.target.id), mistakes, fast)
        if (medal) medals.add(round.target)
        gainXp(QuizRules.xp(mistakes, pointsCorrect))
        val last = questionNumber >= totalQuestions
        val age = Profiles.current().age
        var coins = Rewards.answer(age, firstTry = mistakes == 0, newItem = answers.last().newlyLearned)
        if (fast) { coins += (QuizSpeed.GOLD - 1) * Rewards.answer(age, firstTry = true, newItem = false); flash++ }
        if (medal) coins += QuizSpeed.MEDAL_COINS
        if (last) {
            coins += Rewards.finish(age, totalQuestions)
            val stars = sessionStars(answers, choiceCount)
            seriesStars = stars
            gainXp(QuizRules.bonusXp(stars, pointsCorrect))
            Settings.setQuizStars(type, stars)
        }
        Settings.addCoins(coins)
        earned += coins
        confettiTrigger++
        Haptics.success(context)
        AnimalSoundPlayer.stop(); EarInstrumentPlayer.stop(); Tts.stop()
        // l'animal retrouvé pousse son cri s'il en a un ; ailleurs, l'arpège des bonnes réponses
        val crier = round.target.beast?.takeIf { it.key in withCry }
        if (crier != null) AnimalSoundPlayer.play(context, crier, sayNameAfter = false, speakIfMissing = false)
        else SoundEngine.playVictory()
        val token = sessionToken
        scope.launch {
            val start = System.currentTimeMillis()
            delay(if (crier != null) 1100 else 550)
            if (token != sessionToken) return@launch
            if (type == QuizType.COUNT) {
                // « un, deux, trois » : tous ensemble, un objet après l'autre
                delay(250)
                for (k in 1..(round.target.spoken.toIntOrNull() ?: 1)) {
                    if (token != sessionToken || hurry) break
                    together = k
                    Tts.speak("$k")
                    awaitVoice(380, 1200)
                }
            } else if (type in NAMED_BY_QUESTION && !round.target.isAnimal) {
                // la question vient de nommer la réponse : le son de réussite suffit
                delay(300)
            } else if (round.target.isAnimal && type != QuizType.MAMA && type != QuizType.SOUND) {
                // le nom vient d'être annoncé par la question : on ne le redit pas, on laisse l'animal finir son cri
                var left = 1500L
                while (left > 0 && AnimalSoundPlayer.isPlaying) { delay(40); left -= 40 }
            } else {
                sayItem(round.target)
                awaitVoice(300, 2600)
            }
            delay((RIGHT_MS - (System.currentTimeMillis() - start)).coerceAtLeast(250))
            // série relancée entre-temps (bouton Révision) : ne pas avancer la nouvelle série
            if (token != sessionToken) return@launch
            if (newLevel > 0) {
                levelUpTo = newLevel; newLevel = 0
                delay(2100)
                if (token != sessionToken) return@launch
                levelUpTo = 0
            }
            if (last) sessionDone = true else { questionNumber++; roundId++ }
        }
    }

    fun onWrong(item: QuizItem) {
        busy = true
        score = max(0, score - pointsWrong)
        // un seul échec enregistré par question, à la première erreur
        if (tried.isEmpty()) Stats.recordAnswer(catKey, round.target.id, false)
        tried.add(item.id)
        Haptics.tap(context)
        val asking = roundId
        scope.launch {
            delay(120)
            if (asking != roundId) return@launch
            sayItem(item)
            awaitVoice(WRONG_MS - 120, 2800)
            if (asking != roundId) return@launch
            busy = false
            delay(450)
            if (asking == roundId && !solved && !busy) ask()
        }
    }

    // ------------------------------------------------------------------------------------------------------------
    QuizScenery(type) {
        if (sessionDone && medals.isNotEmpty() && !medalsSeen) {
            MedalScreen(medals) { medalsSeen = true }
            BackButton(onBack = onBack)
            return@QuizScenery
        }
        if (sessionDone) {
            QuizEndScreen(
                type = type, answers = answers, stars = seriesStars, score = score, earned = earned,
                // série de révision : on continue à réviser tant qu'il reste des fragiles (un seul : la même question à chaque fois)
                onRestart = { restart(review && Stats.reviewKeys(catKey).count { id -> pool.any { it.id == id } } >= 2) }, onBack = onBack, onOpenReward = onOpenReward
            )
            return@QuizScenery
        }

        BoxWithConstraints(Modifier.fillMaxSize()) {
            val land = maxWidth > maxHeight
            // unité de mise en page : tout grandit sur une tablette, tout se resserre sur un petit téléphone
            val unit = (72.dp * (minOf(maxWidth, maxHeight) / 400.dp)).coerceIn(58.dp, 112.dp)
            val trail = List(totalQuestions) { i ->
                answers.getOrNull(i)?.let { if (it.fast) TRAIL_FAST else if (it.firstTry) TRAIL_FIRST else TRAIL_LATER } ?: TRAIL_TODO
            }
            val showReview = (reviewIds.size >= 2 || review) && type != QuizType.MAMA
            val text = questionText(context, type, round, audible)
            val counting = round.count != null

            val scorePill: @Composable () -> Unit = {
                QuizScorePill(shownScore, Modifier
                    .onGloballyPositioned {
                        val b = it.boundsInRoot()
                        scoreAt = Offset(b.left + b.height * 0.55f, b.center.y)   // sur l'étoile du score
                    }
                    .graphicsLayer { scaleX = scoreBump.value; scaleY = scoreBump.value })
            }
            val question: @Composable (Modifier, Boolean) -> Unit = { m, stacked ->
                // son coupé : la lettre ou le chiffre à trouver se voit
                val cue: (@Composable (Modifier) -> Unit)? =
                    if (!audible && (type == QuizType.LETTER || type == QuizType.NUMBER)) { cm -> QuizTileContent(round.target, cm) } else null
                QuizQuestionCard(
                    text = text, byEar = asksByEar(type), pulse = asked, unit = unit, stacked = stacked, tall = land && stacked, modifier = m, cue = cue,
                    onSpeak = { if (!solved && !busy) ask() }
                )
            }
            val gold: @Composable (Modifier) -> Unit = { m -> GoldLight(goldFrom, goldMs, stopped = solved, lost = tried.isNotEmpty(), modifier = m.height(unit * 0.34f)) }
            val stage: (@Composable (Modifier) -> Unit)? = when {
                round.count != null -> { m ->
                    CountStage(round.count, round.target.spoken.toIntOrNull() ?: 1, marks, together, m) { i ->
                        if (!solved && !busy) {
                            Haptics.tap(context)
                            Tts.speak("${marks.getOrPut(i) { marks.size + 1 }}")
                        }
                    }
                }
                type == QuizType.MAMA -> { m -> BabyPhoto(round, m) }
                else -> null
            }
            val grid: @Composable (Modifier) -> Unit = { m ->
                AnswerGrid(
                    type = type, round = round, roundId = roundId, tried = tried, faded = faded, solved = solved, modifier = m,
                    onTargetPlaced = { targetRect = it },
                    onTap = { item -> if (!busy && !solved) { if (item.id == round.target.id) onRight() else onWrong(item) } }
                )
            }

            if (land) {
                // Couché, c'est la hauteur qui manque : pas de barre en haut. Une colonne étroite (retour, question,
                // avancement), et les réponses prennent toute la hauteur de l'écran.
                val side = when {
                    counting -> maxWidth * 0.44f
                    stage != null -> maxWidth * 0.36f
                    else -> (maxWidth * 0.24f).coerceIn(156.dp, 320.dp)
                }
                Row(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.width(side).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BackButton(onBack = onBack)
                            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                                if (showReview && stage != null) QuizReviewChip(review, reviewIds.size) { restart(!review) }
                            }
                            scorePill()
                        }
                        Column(
                            Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            question(Modifier.fillMaxWidth(), stage == null)
                            gold(Modifier.fillMaxWidth())
                            stage?.invoke(Modifier.weight(1f).fillMaxWidth())
                            if (showReview && stage == null) QuizReviewChip(review, reviewIds.size) { restart(!review) }
                        }
                        QuizTrail(trail, questionNumber - 1, Modifier.fillMaxWidth().height(22.dp))
                    }
                    grid(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BackButton(onBack = onBack)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (showReview) QuizReviewChip(review, reviewIds.size) { restart(!review) }
                        }
                        scorePill()
                    }
                    QuizTrail(trail, questionNumber - 1, Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(horizontal = 16.dp).height(unit * 0.36f))
                    val side = Modifier.padding(horizontal = 14.dp).widthIn(max = 640.dp).fillMaxWidth()
                    question(Modifier.padding(top = 10.dp).then(side), true)
                    gold(Modifier.padding(top = 4.dp).then(side))
                    stage?.invoke(Modifier.weight(if (counting) 1.15f else if (round.choices.size > 4) 0.55f else 0.72f).padding(top = 12.dp).then(side))
                    grid(Modifier.fillMaxWidth().weight(1f).padding(start = 14.dp, end = 14.dp, top = if (stage == null) 2.dp else 12.dp, bottom = 18.dp))
                }
            }
        }

        CorrectCelebration(trigger = confettiTrigger, tile = targetRect, scoreAt = scoreAt, modifier = Modifier.fillMaxSize())
        FlashCheer(flash, targetRect, 64.dp, Modifier.fillMaxSize())
        // pendant qu'on recompte ensemble, toucher l'écran passe à la suite
        if (together > 1) Box(Modifier.fillMaxSize().padding(top = 60.dp).clickableNoRipple { hurry = true })
        if (levelUpTo > 0) LevelUpOverlay(level = levelUpTo)
    }
}

/** Une question passée : ce qui était demandé, et comment ça s'est passé. */
internal class QuizAnswer(val item: QuizItem, val firstTry: Boolean, val newlyLearned: Boolean, val fast: Boolean = false)

private fun sessionStars(answers: List<QuizAnswer>, choices: Int): Int =
    QuizRules.stars(Profiles.current().age, answers.count { it.firstTry }, answers.size, choices)

// ---------------------------------------------------------------------------
// La photo du petit (« Maman et bébé »)
// ---------------------------------------------------------------------------

/** Un tirage photo sur papier, posé un peu de travers. */
@Composable
private fun BabyPhoto(round: QuizRound, modifier: Modifier) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val high = minOf(maxHeight, maxWidth, 400.dp)
        val appear = remember(round) { Animatable(0.7f) }
        LaunchedEffect(round) { appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 260f)) }
        Box(
            Modifier.size(minOf(maxWidth, high * 1.2f), high).padding(4.dp)
                .graphicsLayer { scaleX = appear.value; scaleY = appear.value; rotationZ = -1.6f }
                .quizPaper(3, 28.dp, lift = 7.dp).padding(9.dp).clip(RoundedCornerShape(20.dp))
        ) {
            val name = if (round.babyNameRes != 0) stringResource(round.babyNameRes) else ""
            key(round) { QuizPhotoView("babies", round.target.id, name, Modifier.fillMaxSize()) { QuizTileContent(round.target, Modifier.fillMaxSize()) } }
        }
    }
}

// ---------------------------------------------------------------------------
// Les réponses
// ---------------------------------------------------------------------------

internal class GridFit(val cols: Int, val w: Float, val h: Float)

/** La disposition qui donne les plus grandes cases dans la place disponible (jamais de défilement). */
internal fun fitGrid(n: Int, availW: Float, availH: Float, gap: Float, aspect: Float, maxW: Float, minCols: Int): GridFit {
    // à taille presque égale, on préfère une grille sans trou
    fun rank(g: GridFit) = g.w * (if (n % g.cols == 0) 1f else 0.93f)
    return (minCols..n.coerceIn(minCols, 8)).map { c ->
        val rows = (n + c - 1) / c
        val w = minOf((availW - gap * (c - 1)) / c, (availH - gap * (rows - 1)) / rows * aspect, maxW).coerceAtLeast(1f)
        GridFit(c, w, w / aspect)
    }.maxBy { rank(it) }
}

@Composable
private fun AnswerGrid(
    type: QuizType, round: QuizRound, roundId: Int, tried: List<String>, faded: List<String>, solved: Boolean,
    modifier: Modifier, onTargetPlaced: (Rect) -> Unit, onTap: (QuizItem) -> Unit
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val n = round.choices.size
        val gap = if (n > 8) 8.dp else 12.dp
        val aspect = if (type == QuizType.FLAG) 1.35f else 1f   // largeur / hauteur d'une case
        // au moins 2 colonnes : une seule ressemble à une liste, pas à un jeu ; drapeaux à 9+ réponses : 3 en portrait
        val minCols = if (type == QuizType.FLAG && n >= 9 && maxHeight > maxWidth) 3 else 2
        val fit = remember(n, maxWidth, maxHeight, type) { fitGrid(n, maxWidth.value, maxHeight.value, gap.value, aspect, if (maxWidth > maxHeight) 400f else 300f, minCols) }
        Column(verticalArrangement = Arrangement.spacedBy(gap), horizontalAlignment = Alignment.CenterHorizontally) {
            round.choices.chunked(fit.cols).forEachIndexed { r, rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(gap),
                    // la case gagnante grossit : sa rangée passe devant les autres
                    modifier = Modifier.zIndex(if (solved && rowItems.any { it.id == round.target.id }) 1f else 0f)
                ) {
                    rowItems.forEachIndexed { c, item ->
                        val target = item.id == round.target.id
                        key(roundId, item.id) {
                            AnswerTile(
                                type = type, item = item, index = r * fit.cols + c, target = target, solved = solved,
                                tried = item.id in tried, latest = tried.lastOrNull() == item.id, faded = item.id in faded,
                                // toutes les mauvaises sont écartées : la bonne se fait remarquer
                                hint = target && !solved && tried.isNotEmpty() && round.choices.all { it.id == item.id || it.id in tried || it.id in faded },
                                side = minOf(fit.w, fit.h).dp,
                                modifier = Modifier.size(fit.w.dp, fit.h.dp).zIndex(if (solved && target) 1f else 0f)
                                    .then(if (target) Modifier.onGloballyPositioned { onTargetPlaced(it.boundsInRoot()) } else Modifier),
                                onTap = { onTap(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** La photo trouvée bondit vers l'enfant : éteint tant que la vidéo n'est pas validée. */
private const val LEAP = false

/** La lettre, le chiffre ou le nombre se lit déjà sur la case : pas de nom à écrire dessous. */
internal fun named(type: QuizType) = type != QuizType.LETTER && type != QuizType.NUMBER && type != QuizType.COUNT

@Composable
private fun AnswerTile(
    type: QuizType, item: QuizItem, index: Int, target: Boolean, solved: Boolean, tried: Boolean, latest: Boolean, faded: Boolean, hint: Boolean,
    side: Dp, modifier: Modifier, onTap: () -> Unit
) {
    // coins et marge à l'échelle de la case (quinze petits drapeaux ou deux grandes photos)
    val corner = (side * 0.18f).coerceIn(12.dp, 24.dp)
    val edge = (side * 0.045f).coerceIn(3.5.dp, 6.dp)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scope = rememberCoroutineScope()
    var poke by remember { mutableIntStateOf(0) }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(35L * index); appear.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 340f)) }
    // Bonne réponse : la case bondit, les autres reculent. Déjà essayée : elle pâlit et rapetisse un peu.
    val scale by animateFloatAsState(
        targetValue = when { solved -> if (target) 1.10f else 0.93f; tried -> 0.90f; pressed -> 0.95f; else -> 1f },
        animationSpec = if (solved && target) spring(dampingRatio = 0.36f, stiffness = 380f) else spring(dampingRatio = 0.6f, stiffness = 380f),
        label = "tileScale"
    )
    val alpha by animateFloatAsState(
        targetValue = when { target -> 1f; faded -> 0.10f; solved -> 0.40f; tried -> if (latest) 0.62f else 0.38f; else -> 1f },
        animationSpec = tween(if (faded) 900 else 350), label = "tileAlpha"
    )
    // Erreur : la case fait « non » doucement, sans rouge ni bruit
    val shake = remember { Animatable(0f) }
    LaunchedEffect(tried) {
        if (tried) for (a in listOf(5f, -4f, 2.5f, 0f)) shake.animateTo(a, tween(95, easing = FastOutSlowInEasing))
    }
    val breathe = if (!hint) 1f else rememberInfiniteTransition(label = "hint").animateFloat(
        1f, 1.07f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "hint"
    ).value
    // La photo trouvée bondit vers l'enfant et prend le devant de l'écran ([LEAP] : à montrer en vidéo avant de l'ouvrir)
    val leap = remember { Animatable(0f) }; var away by remember { mutableStateOf(Offset.Zero) }; var grow by remember { mutableStateOf(1f) }
    val leaps = target && (item.display is QuizDisplay.AnimalImage || item.display is QuizDisplay.Content || item.display is QuizDisplay.AssetImage) && (LEAP || android.util.Log.isLoggable("QuizLeap", android.util.Log.DEBUG))
    if (leaps) LaunchedEffect(solved) { if (solved) leap.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 170f)) else leap.snapTo(0f) }
    // Lettres : la case tourne sur elle-même quand on trouve
    val spin = remember { Animatable(0f) }

    Box(
        modifier
            .then(if (!leaps) Modifier else Modifier.onGloballyPositioned {
                val all = it.findRootCoordinates().size; val me = it.boundsInRoot()
                away = Offset(all.width / 2f - me.center.x, all.height / 2f - me.center.y)
                grow = minOf(all.width * 0.84f / it.size.width.coerceAtLeast(1), all.height * 0.74f / it.size.height.coerceAtLeast(1)).coerceIn(1f, 3.2f)
            })
            .graphicsLayer {
                val k = leap.value; val s = scale * breathe * (0.6f + 0.4f * appear.value) * (1f + (grow / 1.10f - 1f).coerceAtLeast(0f) * k)
                scaleX = s; scaleY = s; translationX = away.x * k; translationY = away.y * k - 60f * density * 4f * k * (1f - k).coerceAtLeast(0f) * 0.35f
                rotationZ = shake.value
                rotationY = spin.value + (if (away.x > 0f) 26f else -26f) * 4f * k * (1f - k); cameraDistance = 14f * density
            }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, enabled = !faded && !tried) {
                poke++
                if (type == QuizType.LETTER && target) scope.launch { spin.snapTo(0f); spin.animateTo(360f, tween(450)) }
                onTap()
            }
            // une couleur, une forme, un drapeau, « 10 » : dessinés, sans aucun texte pour le lecteur d'écran
            .then(if (drawnOnly(item)) Modifier.semantics { contentDescription = item.spoken } else Modifier)
    ) {
        // une découpe de papier blanc, et l'image collée dessus
        // (seule l'image pâlit : le nom écrit dessous reste lisible)
        Box(Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha * (appear.value * 1.5f).coerceIn(0f, 1f) }.quizPaper(index * 7 + 3, corner).padding(edge).clip(RoundedCornerShape(corner - edge)).background(tileTint(item, index))) {
            QuizTileContent(item, Modifier.fillMaxSize(), pressed = pressed, poke = poke)
        }
        if (solved && target) WinFrame(Modifier.fillMaxSize(), corner = corner)
        // le nom de ce qu'on vient de toucher, écrit en même temps qu'il est dit
        if (named(type) && (if (solved) target else tried && latest)) {
            TileLabel(item.spoken, win = target, modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth())
        }
    }
}

private fun drawnOnly(item: QuizItem) =
    item.display is QuizDisplay.ColorTile || item.display is QuizDisplay.ShapeIcon || item.display is QuizDisplay.Flag || item.display is QuizDisplay.IconRow

@Composable
private fun TileLabel(text: String, win: Boolean, modifier: Modifier) {
    val pop = remember { Animatable(0.4f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 420f)) }
    Box(modifier.offset(y = 7.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value; rotationZ = -1.5f }
                .background(if (win) QuizGold else QuizInk, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 3.dp)
        ) { QuizText(text, maxSp = 17f, weight = FontWeight.Bold, color = if (win) QuizInk else Color.White, minSp = 8f) }
    }
}

// ---------------------------------------------------------------------------
// Niveau suivant
// ---------------------------------------------------------------------------

/** Montée de niveau : trois étoiles et « Niveau N ! » sur un carton de papier, le temps de la fête. */
@Composable
internal fun LevelUpOverlay(level: Int) {
    val scale = remember { Animatable(0f) }
    LaunchedEffect(level) {
        SoundEngine.playLevelUp()
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value; alpha = scale.value.coerceIn(0f, 1f) }
                .quizPaper(11, 34.dp, color = Color(0xFFFFF6D6), lift = 12.dp)
                .border(3.dp, QuizGold, remember { CutPaper(11, 34.dp) })
                .padding(horizontal = 34.dp, vertical = 20.dp)
        ) {
            Canvas(Modifier.size(170.dp, 84.dp)) {
                for (side in listOf(-1f, 1f)) quizStar(Offset(center.x + side * size.height * 0.72f, size.height * 0.62f), size.height * 0.26f, true)
                quizStar(Offset(center.x, size.height * 0.48f), size.height * 0.44f, true)
            }
            QuizText(stringResource(R.string.level_up_label, level), maxSp = 34f, color = Color(0xFF8A6100))
        }
    }
}
