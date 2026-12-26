package com.goodbrainrot.app.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.ui.fx.PaperFold
import com.goodbrainrot.app.ui.fx.PaperFoldHost

object Routes {
    const val SPLASH = "splash"
    const val WARNING = "warning"
    const val FILM = "film"
    const val SETUP = "setup"
    const val HOME = "home"

    // Hubs
    const val HUB_MUSIC = "hub_music"
    const val HUB_GUESS = "hub_guess"
    const val HUB_DEVINE = "hub_devine"
    const val HUB_LISTEN = "hub_listen"
    const val HUB_GAMES = "hub_games"
    const val HUB_CREATE = "hub_create"
    const val HUB_LITTLE = "hub_little"

    // Musique
    const val PIANO = "piano"
    const val XYLOPHONE = "xylophone"
    const val GUITAR = "guitar"
    const val MPC_HIPHOP = "mpc_hiphop"
    const val MPC_ELECTRO = "mpc_electro"
    // Musique › Apprentissage : choix de l'instrument → liste des morceaux → leçon
    const val LEARN = "learn"
    const val LEARN_LIST = "learn_list/{inst}"
    const val LEARN_LESSON = "learn_lesson/{inst}/{song}"
    fun learnList(inst: String) = "learn_list/$inst"
    fun learnLesson(inst: String, song: String) = "learn_lesson/$inst/$song"
    // Deviner › L'aventure : le chemin d'îles qui relie les activités
    const val ADVENTURE = "adventure"
    const val LAB = "lab"
    const val TRAIL = "trail"
    const val SPACE = "space"
    const val BODY = "body"
    const val MUSEUM = "museum"
    // Musique › Le concert : les affiches → la scène
    const val CONCERT = "concert"
    const val CONCERT_PLAY = "concert/{inst}/{song}"
    fun concert(inst: String, song: String) = "concert/$inst/$song"

    // Écoute
    const val ANIMAL_SOUNDS = "animal_sounds"
    const val VEHICLES = "vehicles"
    const val QUIZ_SOUND = "quiz_sound"
    /** Le perroquet farceur : BrainRot répète ce que dit l'enfant, avec une drôle de voix. */
    const val PARROT = "parrot"
    const val MIRROR = "mirror"

    // Devine (abstrait)
    const val QUIZ_NUMBER = "quiz_number"
    const val QUIZ_LETTER = "quiz_letter"
    const val QUIZ_COLOR = "quiz_color"
    const val QUIZ_SHAPE = "quiz_shape"
    const val QUIZ_COUNT = "quiz_count"

    // Devine › Les lettres : tracer, entendre, écrire (ui/school)
    const val HUB_LETTERS = "hub_letters"
    const val TRACE = "trace"
    const val FIRST_SOUND = "first_sound"
    const val FIRST_WORDS = "first_words"
    // Devine › Les nombres (ui/school)
    const val HUB_MATHS = "hub_maths"
    const val COUNT_FAR = "count_far"
    const val COMPARE = "compare"
    const val SUMS = "sums"
    const val CLOCK = "clock"
    const val SHOP = "shop"

    // Reconnais (images)
    const val QUIZ_IMG_ANIMAL = "quiz_img_animal"
    const val QUIZ_IMG_VEHICLE = "quiz_img_vehicle"
    const val QUIZ_IMG_DINO = "quiz_img_dino"
    const val DINO = "dino"
    const val HUNT = "color_hunt"
    const val QUIZ_IMG_FLOWER = "quiz_img_flower"
    const val QUIZ_IMG_TREE = "quiz_img_tree"
    const val QUIZ_IMG_MIXED = "quiz_img_mixed"
    const val QUIZ_MAMA = "quiz_mama"
    const val QUIZ_FLAG = "quiz_flag"
    const val QUIZ_JOB = "quiz_job"
    const val QUIZ_INSTRUMENT = "quiz_instrument"

    // Petites mains
    const val LITTLE_PAIRS = "little_pairs"
    const val LITTLE_BASKETS = "little_baskets"
    const val LITTLE_SIZES = "little_sizes"
    const val LITTLE_PUZZLE = "little_puzzle"

    // Jeux & créer
    const val BUBBLES = "bubbles"
    const val BOAT = "boat"
    const val STARS = "stars"
    const val JUMP = "jump"
    const val TOSS = "throw"
    const val BROOM = "broom"
    const val RUN = "run"
    const val BOA = "boa"
    const val VILLAGE = "village"
    const val SLING = "sling"
    const val BALL = "ball"
    const val HOLE = "hole"
    const val MINE = "mine"
    const val WORDS = "words"
    const val DRAGON = "dragon"
    const val CUBES = "cubes"
    const val MARBLE = "marble"
    const val SHMUP = "shmup"
    const val VROUM = "vroum"
    const val GARDEN = "garden"
    const val ARENA = "arena"
    const val SLEUTH = "sleuth"
    const val DUEL = "duel"
    const val JELLY = "jelly"
    const val TROPHIES = "trophies"
    const val DRAWING = "drawing"
    /** Les livres animés, et l'histoire du soir. */
    const val STORIES = "stories"
    const val BEDTIME = "bedtime"
    const val SCRIBBLE = "scribble"
    const val MATTER = "matter"
    /** L'album d'autocollants, ouvert à la page [page] (« » : la première qui n'est pas vide). */
    const val ALBUM = "album?page={page}"
    fun album(page: String = "") = "album?page=$page"
    /** Le garage de Vroum devant un bolide, l'atelier du jardin devant un outil : on vient de pouvoir se l'offrir. */
    const val VROUM_GARAGE = "vroum?garage={garage}"
    fun garage(vehicle: String) = "vroum?garage=$vehicle"
    const val GARDEN_WORKSHOP = "garden?tool={tool}"
    fun workshop(tool: Int) = "garden?tool=$tool"

    /** Les costumes de la mascotte. */
    const val WARDROBE = "wardrobe"
    const val PARTY = "party"
    const val HOUSE = "house"
    /** Les deux machines de la salle de jeux : on y entre depuis la maison. */
    const val PINBALL = "house_pinball"
    const val PUFFER = "house_puffer"

    const val PARENTS = "parents"

    const val CREDITS = "credits"

    const val OPTIONS = "options?tab={tab}"
    fun options(tab: String = OptionsTab.GENERAL) = "options?tab=$tab"
}

object OptionsTab {
    const val GENERAL = "general"
    const val QUIZ = "quiz"
    const val ARCADE = "arcade"
}

/** Délai mini entre deux navigations déclenchées par des taps (anti double-tap). */
private const val NAV_DEBOUNCE_MS = 400L
/** Fondu entre deux écrans quand rien ne se plie. */
private const val FADE_MS = 160

/** Menus calmes : la cadence d'image y baisse vite quand on ne touche à rien (voir [FramePacer]). */
private val CALM_ROUTES = setOf(
    Routes.WARNING, Routes.SETUP, Routes.HOME, Routes.HUB_MUSIC, Routes.HUB_GUESS, Routes.HUB_DEVINE, Routes.HUB_LISTEN, Routes.HUB_CREATE, Routes.HUB_LITTLE, Routes.HUB_LETTERS, Routes.HUB_MATHS,
    Routes.LEARN, Routes.LEARN_LIST, Routes.CONCERT, Routes.ANIMAL_SOUNDS, Routes.VEHICLES, Routes.TROPHIES, Routes.ALBUM, Routes.WARDROBE, Routes.PARENTS, Routes.OPTIONS,
    Routes.STORIES, Routes.BEDTIME
)

/** Le film d'ouverture : à la première ouverture, puis à chaque lancement tant qu'aucun enfant n'est enregistré. */
private fun filmDue(): Boolean = com.goodbrainrot.app.Settings.filmDue() || com.goodbrainrot.app.data.Profiles.noChild()
private fun firstScreen(): String = if (filmDue()) Routes.FILM else afterFilm()
/** Après le film : l'âge et l'anniversaire de l'enfant, s'ils manquent, puis l'accueil. */
private fun afterFilm(): String = if (com.goodbrainrot.app.data.Profiles.needsSetup()) Routes.SETUP else Routes.HOME

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    // ESSAI SEULEMENT, a retirer : --es route <nom> ouvre un ecran apres le film de lancement
    val essai = (androidx.compose.ui.platform.LocalContext.current as? android.app.Activity)?.intent?.getStringExtra("route")
    androidx.compose.runtime.LaunchedEffect(Unit) { if (essai != null) { while (navController.currentDestination?.route.let { it == null || it == Routes.SPLASH }) kotlinx.coroutines.delay(100); kotlinx.coroutines.delay(400); navController.navigate(essai) } }
    // Anti double-tap : deux taps rapprochés (ou deux doigts posés ensemble) n'empilent pas deux écrans,
    // et un double tap sur la flèche retour ne dépile pas deux écrans d'un coup.
    val lastNavAt = remember { longArrayOf(0L) }
    fun navAllowed(): Boolean {
        val now = SystemClock.uptimeMillis()
        if (now - lastNavAt[0] < NAV_DEBOUNCE_MS) return false
        lastNavAt[0] = now
        return true
    }
    val openActivity: (String) -> Unit = { route ->
        if (navAllowed()) { PaperFold.turn(false); navController.navigate(route) { launchSingleTop = true } }
    }
    val back: () -> Unit = {
        // Jamais de dépilement de l'écran racine (il laisserait un écran vide).
        if (navController.previousBackStackEntry != null && navAllowed()) { PaperFold.turn(true); navController.popBackStack() }
    }

    // Récompense touchée à la fin d'un quiz ou d'une leçon : l'écran terminé laisse la place (le retour ramène au menu).
    val openReward: (String) -> Unit = { route ->
        if (navAllowed()) navController.navigate(route) {
            navController.currentDestination?.id?.let { popUpTo(it) { inclusive = true } }
            launchSingleTop = true
        }
    }

    // Baby mode : sur l'écran racine, le Retour système ne doit pas faire quitter l'app
    // (l'épinglage d'écran peut ne pas être actif). Ailleurs, le NavHost revient à l'écran précédent.
    val babyMode by Settings.babyMode
    val currentEntry by navController.currentBackStackEntryAsState()
    val route = currentEntry?.destination?.route
    androidx.compose.runtime.LaunchedEffect(route) { FramePacer.onScreen(menu = route in CALM_ROUTES); com.goodbrainrot.app.audio.Sfx.inGame = route != null && route != Routes.SPLASH && route !in CALM_ROUTES; PaperFold.open = route in CALM_ROUTES || route == Routes.HUB_GAMES }
    BackHandler(enabled = babyMode && currentEntry != null && navController.previousBackStackEntry == null) { }

    // l'écran suivant est là tout de suite ; par-dessus, l'ancien se replie comme du papier (voir PaperFold), sinon un fondu très court
    NavHost(
        navController = navController, startDestination = Routes.SPLASH,
        enterTransition = { if (PaperFold.now != null || PaperFold.calm || initialState.destination.route == Routes.HOME) EnterTransition.None else fadeIn(tween(FADE_MS)) },
        // (la mascotte de l'accueil a sa propre surface : elle ne sait pas s'effacer en fondu, l'accueil part donc d'un coup)
        exitTransition = { if (PaperFold.now != null || PaperFold.calm || initialState.destination.route == Routes.HOME) ExitTransition.None else fadeOut(tween(FADE_MS)) }
    ) {
        composable(Routes.SPLASH) {
            // le film d'ouverture se prépare dès maintenant, pendant l'accueil et l'avis de santé
            androidx.compose.runtime.LaunchedEffect(Unit) { if (filmDue()) com.goodbrainrot.app.ui.film.FilmScene.prewarm() }
            SplashScreen(onDone = {
                navController.navigate(if (com.goodbrainrot.app.Settings.healthNoticeDue()) Routes.WARNING else firstScreen()) {
                    popUpTo(Routes.SPLASH) { inclusive = true }
                    launchSingleTop = true
                }
            })
        }
        composable(Routes.WARNING) {
            // l'île aux jeux en 3D se prépare en arrière-plan pendant qu'on lit : elle s'ouvre sans attente ; si le film
            // vient d'abord, elle attend qu'il soit fini (les deux à la fois prenaient trop de mémoire au premier lancement)
            androidx.compose.runtime.LaunchedEffect(Unit) { if (!filmDue()) { com.goodbrainrot.app.ui.mascot.MascotMeshes.prewarm(); com.goodbrainrot.app.ui.island.IslandModel.prewarm() } }
            WarningScreen(onContinue = {
                com.goodbrainrot.app.Settings.healthNoticeSeen()
                // launchSingleTop : un double tap sur le bouton n'empile pas deux fois l'accueil
                navController.navigate(firstScreen()) {
                    popUpTo(Routes.WARNING) { inclusive = true }
                    launchSingleTop = true
                }
            })
        }
        composable(Routes.FILM) {
            // la première fois, il mène à l'accueil ; revu depuis l'espace parents, il y revient
            com.goodbrainrot.app.ui.film.FilmScreen(onDone = {
                if (navController.previousBackStackEntry != null) back()
                else navController.navigate(afterFilm()) { popUpTo(Routes.FILM) { inclusive = true }; launchSingleTop = true }
            })
        }
        composable(Routes.SETUP) {
            // le film est fini : l'île se prépare pendant que l'enfant donne son âge
            androidx.compose.runtime.LaunchedEffect(Unit) { com.goodbrainrot.app.ui.mascot.MascotMeshes.prewarm(); com.goodbrainrot.app.ui.island.IslandModel.prewarm() }
            SetupScreen(onDone = { navController.navigate(Routes.HOME) { popUpTo(Routes.SETUP) { inclusive = true }; launchSingleTop = true } })
        }
        composable(Routes.HOME) {
            // (déjà lancé depuis l'avertissement, sauf si l'appli rouvre directement sur l'accueil ; sans effet si c'est prêt)
            androidx.compose.runtime.LaunchedEffect(Unit) { com.goodbrainrot.app.ui.mascot.MascotMeshes.prewarm(); com.goodbrainrot.app.ui.island.IslandModel.prewarm() }
            HomeScreen(
                onOpenActivity = openActivity,
                onOpenOptions = { openActivity(Routes.options()) }
            )
        }

        // Hubs
        composable(Routes.HUB_MUSIC) { HubScreen(Routes.HUB_MUSIC, openActivity, back) }
        composable(Routes.HUB_GUESS) { HubScreen(Routes.HUB_GUESS, openActivity, back) }
        composable(Routes.HUB_DEVINE) { HubScreen(Routes.HUB_DEVINE, openActivity, back) }
        composable(Routes.HUB_LISTEN) { HubScreen(Routes.HUB_LISTEN, openActivity, back) }
        composable(Routes.HUB_GAMES) { GamesIslandScreen(openActivity, back) }
        composable(Routes.HUB_CREATE) { HubScreen(Routes.HUB_CREATE, openActivity, back) }
        composable(Routes.HUB_LITTLE) { HubScreen(Routes.HUB_LITTLE, openActivity, back) }
        for (k in com.goodbrainrot.app.ui.little.LittleKind.entries)
            composable(k.route) { com.goodbrainrot.app.ui.little.LittleScreen(k, onBack = back, onOpenReward = openReward) }

        // Musique
        composable(Routes.PIANO) {
            PianoScreen(onBack = back)
        }
        composable(Routes.XYLOPHONE) { XylophoneScreen(onBack = back) }
        composable(Routes.GUITAR) { GuitarScreen(onBack = back) }
        composable(Routes.MPC_HIPHOP) { MpcScreen(kit = "hiphop", onBack = back) }
        composable(Routes.MPC_ELECTRO) { MpcScreen(kit = "electro", onBack = back) }
        composable(Routes.LEARN) { HubScreen(Routes.LEARN, openActivity, back) }
        composable(Routes.LEARN_LIST, arguments = listOf(navArgument("inst") { type = NavType.StringType })) { e ->
            val inst = LearnInstrument.of(e.arguments?.getString("inst"))
            LearnListScreen(inst, onOpenLesson = { song -> openActivity(Routes.learnLesson(inst.key, song)) }, onBack = back)
        }
        composable(
            Routes.LEARN_LESSON,
            arguments = listOf(navArgument("inst") { type = NavType.StringType }, navArgument("song") { type = NavType.StringType })
        ) { e ->
            val inst = LearnInstrument.of(e.arguments?.getString("inst"))
            val song = learnSongs(inst).firstOrNull { it.id == e.arguments?.getString("song") } ?: learnSongs(inst).first()
            LearnLessonScreen(inst, song, onBack = back, onOpenReward = openReward, onStage = { openReward(Routes.concert(inst.key, song.id)) })
        }
        composable(Routes.ADVENTURE) { com.goodbrainrot.app.ui.adventure.AdventureScreen(openActivity, back) }
        composable(Routes.LAB) { com.goodbrainrot.app.ui.lab.LabScreen(back) }
        composable(Routes.TRAIL) { com.goodbrainrot.app.ui.trail.TrailScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.SPACE) { com.goodbrainrot.app.ui.space.SpaceScreen(openActivity, back) }
        composable(Routes.MUSEUM) { com.goodbrainrot.app.ui.museum.MuseumScreen(back) }
        composable(Routes.BODY) { com.goodbrainrot.app.ui.body.BodyScreen(openActivity, back) }
        composable(Routes.CONCERT) {
            com.goodbrainrot.app.ui.concert.ConcertListScreen(
                onPlay = { i, s -> openActivity(Routes.concert(i.key, s)) }, onBack = back
            )
        }
        composable(
            Routes.CONCERT_PLAY,
            arguments = listOf(navArgument("inst") { type = NavType.StringType }, navArgument("song") { type = NavType.StringType })
        ) { e ->
            val inst = LearnInstrument.of(e.arguments?.getString("inst"))
            val song = learnSongs(inst).firstOrNull { it.id == e.arguments?.getString("song") } ?: learnSongs(inst).first()
            // (« un autre morceau » : les affiches, déjà ouvertes juste derrière ou non)
            com.goodbrainrot.app.ui.concert.ConcertScreen(inst, song, onBack = back, onOtherSong = {
                if (navAllowed() && !navController.popBackStack(Routes.CONCERT, inclusive = false)) navController.navigate(Routes.CONCERT) { popUpTo(Routes.CONCERT_PLAY) { inclusive = true } }
            }, onOpenReward = openReward)
        }

        // Écoute
        composable(Routes.ANIMAL_SOUNDS) { AnimalSoundsScreen(onBack = back) }
        composable(Routes.VEHICLES) { VehiclesScreen(onBack = back) }
        composable(Routes.PARROT) { com.goodbrainrot.app.ui.parrot.ParrotScreen(onBack = back) }
        composable(Routes.MIRROR) { com.goodbrainrot.app.ui.mirror.MirrorScreen(onBack = back) }
        composable(Routes.QUIZ_SOUND) { QuizScreen(type = QuizType.SOUND, onBack = back, onOpenReward = openReward) }

        // Devine (abstrait)
        composable(Routes.QUIZ_NUMBER) { QuizScreen(type = QuizType.NUMBER, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_LETTER) { QuizScreen(type = QuizType.LETTER, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_COLOR) { QuizScreen(type = QuizType.COLOR, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_SHAPE) { QuizScreen(type = QuizType.SHAPE, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_COUNT) { QuizScreen(type = QuizType.COUNT, onBack = back, onOpenReward = openReward) }

        composable(Routes.HUB_LETTERS) { HubScreen(Routes.HUB_LETTERS, openActivity, back) }
        composable(Routes.TRACE) { com.goodbrainrot.app.ui.school.TraceScreen(onBack = back) }
        composable(Routes.FIRST_SOUND) { com.goodbrainrot.app.ui.school.FirstSoundScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.FIRST_WORDS) { com.goodbrainrot.app.ui.school.FirstWordsScreen(onBack = back, onOpenReward = openReward) }

        composable(Routes.HUB_MATHS) { HubScreen(Routes.HUB_MATHS, openActivity, back) }
        composable(Routes.COUNT_FAR) { com.goodbrainrot.app.ui.school.CountFarScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.COMPARE) { com.goodbrainrot.app.ui.school.CompareScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.SUMS) { com.goodbrainrot.app.ui.school.SumsScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.CLOCK) { com.goodbrainrot.app.ui.school.ClockScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.SHOP) { com.goodbrainrot.app.ui.school.ShopScreen(onBack = back, onOpenReward = openReward) }

        // Reconnais (images)
        composable(Routes.QUIZ_IMG_ANIMAL) { QuizScreen(type = QuizType.IMG_ANIMAL, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_IMG_VEHICLE) { QuizScreen(type = QuizType.IMG_VEHICLE, onBack = back, onOpenReward = openReward) }
        composable(Routes.DINO) { com.goodbrainrot.app.ui.dino.DinoScreen(onBack = back, onOpenActivity = openActivity) }
        composable(Routes.HUNT) { com.goodbrainrot.app.ui.hunt.HuntScreen(onBack = back, onOpenActivity = openActivity) }
        composable(Routes.QUIZ_IMG_DINO) { QuizScreen(type = QuizType.IMG_DINO, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_IMG_FLOWER) { QuizScreen(type = QuizType.IMG_FLOWER, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_IMG_TREE) { QuizScreen(type = QuizType.IMG_TREE, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_IMG_MIXED) { QuizScreen(type = QuizType.IMG_MIXED, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_MAMA) { QuizScreen(type = QuizType.MAMA, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_FLAG) { QuizScreen(type = QuizType.FLAG, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_JOB) { QuizScreen(type = QuizType.JOB, onBack = back, onOpenReward = openReward) }
        composable(Routes.QUIZ_INSTRUMENT) { QuizScreen(type = QuizType.INSTRUMENT, onBack = back, onOpenReward = openReward) }

        // Jeux & créer
        composable(Routes.BUBBLES) { BubblesScreen(onBack = back) }
        composable(Routes.BOAT) { com.goodbrainrot.app.ui.boat.BoatScreen(onBack = back) }
        composable(Routes.SLEUTH) { com.goodbrainrot.app.ui.sleuth.SleuthScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.ARENA) { com.goodbrainrot.app.ui.arena.ArenaScreen(onBack = back, onOpenActivity = openActivity, onOpenReward = openReward) }
        composable(Routes.DUEL) { com.goodbrainrot.app.ui.duel.DuelScreen(onBack = back) }
        composable(Routes.STARS) { StarsScreen(onBack = back) }
        composable(Routes.CUBES) { com.goodbrainrot.app.ui.cubes.CubeScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.MARBLE) { com.goodbrainrot.app.ui.marble.MarbleScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.JUMP) { com.goodbrainrot.app.ui.jump.JumpScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.TOSS) { com.goodbrainrot.app.ui.toss.TossScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.RUN) { com.goodbrainrot.app.ui.run.RunScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.BROOM) { com.goodbrainrot.app.ui.broom.BroomScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.BOA) { com.goodbrainrot.app.ui.boa.BoaScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.VILLAGE) { com.goodbrainrot.app.ui.village.VillageScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.BALL) { com.goodbrainrot.app.ui.ball.BallScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.HOLE) { com.goodbrainrot.app.ui.hole.HoleScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.MINE) { com.goodbrainrot.app.ui.mine.MineScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.WORDS) { com.goodbrainrot.app.ui.words.WordsScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.DRAGON) { com.goodbrainrot.app.ui.dragon.WingScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.JELLY) { com.goodbrainrot.app.ui.jelly.JellyScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.SLING) { com.goodbrainrot.app.ui.sling.SlingScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.SHMUP) { com.goodbrainrot.app.ui.shmup.ShmupScreen(onBack = back) }
        composable(Routes.VROUM_GARAGE, arguments = listOf(navArgument("garage") { type = NavType.StringType; defaultValue = "" })) { e ->
            VroumScreen(onBack = back, garage = e.arguments?.getString("garage"))
        }
        composable(Routes.GARDEN_WORKSHOP, arguments = listOf(navArgument("tool") { type = NavType.IntType; defaultValue = -1 })) { e ->
            GardenScreen(onBack = back, workshopTool = e.arguments?.getInt("tool") ?: -1)
        }
        composable(Routes.TROPHIES) { TrophiesScreen(onOpenActivity = openActivity, onBack = back) }
        composable(Routes.ALBUM, arguments = listOf(navArgument("page") { type = NavType.StringType; defaultValue = "" })) { e ->
            StickerAlbumScreen(page = e.arguments?.getString("page") ?: "", onOpenActivity = openActivity, onBack = back)
        }
        composable(Routes.STORIES) { com.goodbrainrot.app.ui.popup.StoriesScreen(onBack = back, onAlbum = { openActivity(Routes.album()) }, onGoal = openActivity) }
        composable(Routes.BEDTIME) { com.goodbrainrot.app.ui.popup.BedtimeScreen(onBack = back) }
        composable(Routes.WARDROBE) { com.goodbrainrot.app.ui.mascot.WardrobeScreen(onBack = back) }
        composable(Routes.HOUSE) { com.goodbrainrot.app.ui.house.HouseScreen(onBack = back, onPlay = openActivity) }
        composable(Routes.PINBALL) { com.goodbrainrot.app.ui.pinball.PinballScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.PUFFER) { com.goodbrainrot.app.ui.puffer.PufferScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.PARTY) { com.goodbrainrot.app.ui.party.PartyScreen(onBack = back) }
        composable(Routes.DRAWING) { DrawingScreen(onBack = back, onOpenReward = openReward) }
        composable(Routes.SCRIBBLE) { ScribbleScreen(onBack = back) }
        composable(Routes.MATTER) { com.goodbrainrot.app.ui.matter.MatterScreen(onBack = back) }
        composable(Routes.PARENTS) { ParentScreen(onBack = back, onOpenActivity = openActivity) }
        composable(Routes.CREDITS) { CreditsScreen(onBack = back) }

        composable(
            route = Routes.OPTIONS,
            arguments = listOf(navArgument("tab") {
                type = NavType.StringType
                defaultValue = OptionsTab.GENERAL
            })
        ) { backStackEntry ->
            OptionsScreen(
                initialTab = backStackEntry.arguments?.getString("tab") ?: OptionsTab.GENERAL,
                onOpenCredits = { openActivity(Routes.CREDITS) },
                onOpenParents = { openActivity(Routes.PARENTS) },
                onBack = back
            )
        }
    }
    PaperFoldHost(Modifier.bleed().fillMaxSize())
}
