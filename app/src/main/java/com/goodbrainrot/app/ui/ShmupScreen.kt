package com.goodbrainrot.app.ui

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.foundation.Image
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import com.goodbrainrot.app.applyImmersive
import com.goodbrainrot.app.audio.Sfx
import com.goodbrainrot.app.findActivity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.GameMusic
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.data.HighScores
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// ===========================================================================
//  CRIMSON SKY — shmup vertical pixel-art néon (homage Crimzon Clover)
//  Niveau 1 : vagues -> mini-boss -> boss robot. 3 modes (Easy/Normal/Hard).
// ===========================================================================

private const val SHMUP_KEY = "shmup"
// Tableau des scores propre au mode DIFFICILE (la clé « shmup » reste celle du mode NORMAL : les scores existants restent lisibles).
private const val SHMUP_HARD_KEY = "shmup_hard"

// App en arrière-plan (ON_PAUSE) : simulation, directeur et minuteries du jeu sont gelés jusqu'au retour (voir ShmupScreen).
@Volatile private var shmupAppPaused = false

/** Attente du jeu, GELÉE tant que l'app est en arrière-plan : le temps passé hors de l'app ne compte pas. */
private suspend fun shDelay(ms: Long) {
    var left = ms
    while (left > 0L) {
        // par tranches de 100 ms au plus ; on retranche le temps RÉELLEMENT écoulé (pas de dérive sur les longues
        // attentes), et une tranche entamée pendant la pause ne compte pas
        val t0 = android.os.SystemClock.uptimeMillis()
        kotlinx.coroutines.delay(if (left < 100L) left else 100L)
        if (!shmupAppPaused) left -= (android.os.SystemClock.uptimeMillis() - t0).coerceAtLeast(1L)
    }
    while (shmupAppPaused) kotlinx.coroutines.delay(100L)
}

// Garde-fous : nombre maximal d'effets vivants (au-delà, les plus anciens disparaissent d'abord).
private const val MAX_PARTICLES = 1500
private const val MAX_SPARKS = 300
private const val MAX_BLASTS = 200
private const val MAX_BOOMS = 48
private const val MAX_TEXTS = 160
// Cadence de référence (60 images/s) des effets autrefois appliqués « une fois par frame ».
private const val FRAME_TICK = 1f / 60f

/*
 * VITESSE MAXIMALE D'UNE BALLE ENNEMIE, en hauteurs d'aire de jeu par seconde (h/s). Aucune balle, d'aucun ennemi ni
 * boss, dans aucun mode, ne va plus vite (plafond appliqué dans updateEnemyBullets).
 *
 * Il n'existe pas de norme chiffrée officielle ; les repères du genre convergent :
 *  - Règle d'usage des bullet hells : l'immense majorité des balles est PLUS LENTE que le vaisseau (« le joueur doit
 *    aller plus vite que les balles » ; ~70-90 % des balles de Touhou sont plus lentes que le joueur) ; les balles
 *    rapides restent rares et isolées (densité ↔ vitesse : Sparen, Danmaku Design Studio, guide A1 ; Boghog's bullet
 *    hell shmup 101, shmups.wiki).
 *  - Ordres de grandeur Touhou/Danmakufu (aire 384×448 px à 60 i/s) : balles courantes 1,5-3 px/image
 *    (0,2-0,4 h/s), « rapides » 4-5 px/image (0,55-0,67 h/s) ; au-delà, réservé aux tirs très lisibles et clairsemés.
 *  - Temps de réaction : ~0,25 s pour voir + ~0,3 s pour bouger d'une largeur de vaisseau ⇒ un tir visé doit mettre
 *    au moins ~0,6 s à arriver. Un intercepteur en vol stationnaire (0,20-0,34 h) vise le vaisseau (0,82 h) à ~0,5-0,6 h :
 *    à 0,62 h/s il lui faut 0,8-1 s ; même d'un ennemi à mi-écran (0,45 h), ~0,6 s.
 *  - Sur téléphone, le vaisseau suit le doigt 1:1 : il peut aller plus vite que n'importe quelle balle (un geste
 *    précis et confortable ≈ 1-1,5 h/s), c'est donc le temps de réaction qui borne, pas la vitesse du vaisseau ;
 *    0,62 h/s ≈ la moitié d'un déplacement confortable. Le doigt masque aussi une partie de l'écran : on reste en bas
 *    de la fourchette « rapide ».
 * ⇒ 0,62 h/s (≈ 4,6 px/image sur l'aire Touhou). Le mode NORMAL n'est quasiment pas touché (piétaille ≤ 0,60 h/s
 *   jusqu'au niveau 5) ; le mode DIFFICILE montait à 0,82-0,87 h/s pour la piétaille et ~1,05 h/s pour certains boss.
 */
private const val SH_EBULLET_MAX = 0.62f
// Pas de tir visé à bout portant : sous cette distance (en h) l'ennemi ne tire pas (réaction impossible).
private const val SH_AIM_MIN_DIST = 0.25f
// Télégraphe d'un tir visé de la piétaille : l'anneau de charge se resserre pendant ce délai avant le départ du tir.
private const val SH_AIM_TELEGRAPH = 0.25f

// Typographie du jeu : Rubik (déjà la police de l'appli, lisible dans les 5 langues, cyrillique compris).
// Arcade = Black Italic pour les chiffres et les titres (élan « arcade moderne ») ;
// PixelHud = Bold pour les libellés, et Black Italic dès qu'un texte demande du gras.
private val Arcade = FontFamily(Font(R.font.rubik_black_italic))
private val PixelHud = FontFamily(
    Font(R.font.rubik_bold, FontWeight.Normal),
    Font(R.font.rubik_black_italic, FontWeight.Bold),
    Font(R.font.rubik_black_italic, FontWeight.ExtraBold)
)
// Typeface pour le Canvas natif (textes flottants « +100 ») — assigné une fois au lancement.
private var shmupPixelTypeface: android.graphics.Typeface? = null

private val CRIM = Color(0xFFE53A5A)
private val CRIM_DARK = Color(0xFF8E1230)
private val CYAN = Color(0xFF6CE8FF)
private val CYAN_HOT = Color(0xFFCFFBFF)
private val PINK = Color(0xFFFF5DA2)
private val PURPLE = Color(0xFFB46BFF)
private val ORANGE = Color(0xFFFF8A3D)
private val GOLD = Color(0xFFFFE94A)
private val GREEN = Color(0xFF6BFF8F)
private val SPREAD_VIOLET = Color(0xFFB86CFF)   // boulettes du vaisseau SPREAD (violet)
// palettes d'ennemis par niveau
private val E_GRN = Color(0xFF5FD36A); private val E_LIME = Color(0xFFB6FF5C)
private val E_ICE = Color(0xFF6CC8FF); private val E_ICEW = Color(0xFFDDF6FF)
private val E_LAVA = Color(0xFFFF6A3D); private val E_LAVADK = Color(0xFF7A1E10); private val E_LYEL = Color(0xFFFFD24A)
private val E_VIO = Color(0xFFC05CFF); private val E_MAG = Color(0xFFFF4FA0)
private val FIRE_COLORS = listOf(Color.White, Color(0xFFFFE94A), Color(0xFFFF8A3D), Color(0xFFFF3B2A))

private enum class ShPhase { CINEMA, MODE, SHIP, INTRO, PLAYING, LEVEL_CLEAR, BOSS_DYING, SHIP_EXIT, STAGE_RESULT, CONGRATS, DEATH, GAME_OVER, NAME_ENTRY, SCORES }

private const val LAST_LEVEL = 5   // niveaux visibles ; le 6 est caché (run sans dégât)
private enum class ShMode(val label: String, val lives: Int, val bulletSpeed: Float,
                          val fireRate: Float, val hpMul: Float, val scored: Boolean) {
    // (label = identifiant interne, jamais affiché : les libellés visibles viennent de strings_shmup.xml)
    EASY("EASY", 99, 0.30f, 0.55f, 0.8f, false),
    NORMAL("NORMAL", 3, 0.44f, 1.0f, 1.0f, true),
    HARD("HARD", 3, 0.60f, 1.55f, 1.4f, true),
    SCORE("SCORE ATTACK", 3, 0.44f, 1.0f, 1.0f, true),  // 2 minutes chrono, vagues continues, pas de boss de fin
    BOSSRUSH("BOSS RUSH", 3, 0.44f, 1.0f, 1.0f, true)   // les 6 boss d'affilée, chrono total
}
private const val RUSH_BOSSES = 6
private const val SCORE_ATTACK_S = 120f

/** Les archétypes de vaisseau. BRAINROT = le logo de l'app (tir guidé mais faible). */
private enum class ShShip(val labelRes: Int, val subRes: Int, val accent: Color) {
    // nom + description : ressources (strings_shmup.xml), traduites dans les 5 langues
    VULCAN(R.string.shmup_ship_vulcan, R.string.shmup_ship_vulcan_sub, CRIM),
    SPREAD(R.string.shmup_ship_spread, R.string.shmup_ship_spread_sub, GREEN),
    LASER(R.string.shmup_ship_laser, R.string.shmup_ship_laser_sub, CYAN),
    BEE(R.string.shmup_ship_bee, R.string.shmup_ship_bee_sub, GOLD),
    BRAINROT(R.string.shmup_ship_brainrot, R.string.shmup_ship_brainrot_sub, Color(0xFFF4AFC9))
}

private enum class Kind { DRONE, INTERCEPTOR, MINIBOSS, BOSS }

// ---------------------------------------------------------------------------
// Entités (objets simples, mutés par la boucle de jeu)
// ---------------------------------------------------------------------------

private class Bullet(var x: Float, var y: Float, var vx: Float, var vy: Float,
                     val r: Float, val friendly: Boolean, val color: Color, val dmg: Int = 1,
                     val homing: Boolean = false, val pierce: Boolean = false, val dart: Boolean = false,
                     val fang: Boolean = false,    // fang = projectile en "dent de serpent" (boss 2)
                     val vortex: Boolean = false)  // vortex = projectile "trou noir/tourbillon" (gros, lent)
{
    var pierceCd = 0f   // tir perçant : délai avant de pouvoir refrapper (dégâts cadencés, pas « par frame »)
}

private class Enemy(
    var x: Float, var y: Float, var hp: Int, val maxHp: Int,
    val kind: Kind, val score: Int, val radius: Float
) {
    var t = 0f
    var vx = 0f
    var vy = 0f
    var baseX = x
    var fireCd = Random.nextFloat() * 1.2f + 0.4f
    var pattern = 0
    var patCd = 1.2f
    var hitFlash = 0f
    var barHit = 0f         // 1 à chaque coup reçu, retombe vite : la barre de vie blanchit et tremble
    var barLag = 1f         // part de vie « fantôme » : le morceau perdu reste clair un instant avant de fondre
    var entering = true
    var vulnerable = false  // VERROU : passe à true une fois assez visible, ne revient JAMAIS en arrière
    var visFrac = 0f        // part du sprite visible à l'écran (recalculée à chaque frame dans updateEnemies)
    var trueLast = false   // true = boss final caché
    var canShoot = true    // dans un essaim, seule une fraction tire (moins de balles)
    val shade = Random.nextInt(3)   // variante de couleur (variété dans une même vague)
    val phase = Random.nextFloat() * 6.2832f   // déphasage d'oscillation : un essaim ne bouge pas d'un bloc
    val hoverFrac = 0.20f + Random.nextFloat() * 0.14f   // hauteur de vol stationnaire (intercepteurs), étalée
    var volley = 0         // nb de salves déjà tirées (les 2 premières sont adoucies)
    var heavy = false      // ennemi « lourd » : gros, beaucoup de PV, rare, lent
    var variant = 0        // pour les mini-boss : archétype unique (look + pattern)
    var xOff = 0f          // décalage horizontal du centre (mid-boss en paire)
    var spriteImg: ImageBitmap? = null  // sprite IA (mid-boss) : remplace le rendu procédural
    var ascending = false  // (obsolète) arrivait par le bas
    var side = false       // entre par un côté (partie haute) et traverse
    var cannon = false     // gros canon fixe qui tire tout droit vers le bas (destructible)
    var anchorY = 0f       // position verticale d'arrêt (canon)
    var phaseSeen = 0      // vague C : dernière phase de boss annoncée (0/1/2)
    var atk = 0            // boss : attaque en cours dans sa rotation
    var atkT = 0f          // boss : temps écoulé dans l'attaque en cours
    var atkCycle = 0       // boss : nombre d'attaques déjà enchaînées (décale les couloirs, alterne les sens)
    // --- ESCADRONS : vol sur trajectoire (courbe passant par des points), en file derrière un meneur ---
    var path: FloatArray? = null   // points de passage (x0,y0,x1,y1…) en pixels monde ; null = comportement classique
    var pathDur = 1f       // secondes pour parcourir la trajectoire
    var pathT = 0f         // avancement 0..1
    var pathDelay = 0f     // retard au départ (les suiveurs partent l'un après l'autre)
    var pathHold = false   // en fin de trajectoire : reste en formation (sinon quitte l'écran)
    var formation = false  // tient sa place dans une formation (balancement d'ensemble)
    var squad = 0          // n° d'escadron (prime si tout l'escadron est détruit)
    var shot = 0           // motif de tir : 0 aucun, 1 visé, 2 éventail de 3, 3 anneau, 4 rafale de 3, 5 double tir droit
    var shotAt = 2f        // avancement auquel il tire
    var shotGap = 0f       // > 0 : tire de nouveau tous les shotGap d'avancement
    var charge = 0f        // TÉLÉGRAPHE : il « charge » (anneau lumineux) avant de tirer, on voit venir le tir
    var burstN = 0         // tirs restants d'une rafale en cours
    var burstCd = 0f
    var tilt = 0f          // orientation du sprite (degrés) : le nez suit la trajectoire
    var gunship = false    // canonnière : se poste puis déroule un motif de balles (éventail, double anneau, tourniquet, rideau)
    var leaveAt = 0f       // canonnière : repart vers le haut après ce délai (0 = jamais)
}

/** Escadron : la prime tombe si tous ses membres sont détruits (aucun échappé). */
private class ShSquad(val total: Int) { var killed = 0; var escaped = false }

/**
 * Trajectoire d'escadron : points de passage normalisés (x de 0 à 1 sur la largeur de l'écran, y de 0 à 1 sur la
 * hauteur ; hors de 0..1 = hors champ). [dur] secondes de vol, [shotAt] avancement où les tireurs font feu.
 */
private class ShPath(val dur: Float, val shotAt: Float, vararg val p: Float)
private const val P_SWOOP = 0; private const val P_SNAKE = 1; private const val P_LOOP = 2; private const val P_SIDE = 3
private const val P_PINCER = 4; private const val P_CROSS = 5; private const val P_CIRCLE = 6
private val SH_PATHS = listOf(
    // plongeon en U : entre en haut à gauche, passe au centre, ressort en haut à droite
    ShPath(4.6f, 0.45f, 0.08f, -0.10f, 0.16f, 0.22f, 0.50f, 0.40f, 0.84f, 0.22f, 0.92f, -0.12f),
    // serpent : zigzague sur toute la hauteur et sort par le bas
    ShPath(6.4f, 0.30f, 0.18f, -0.10f, 0.74f, 0.14f, 0.26f, 0.32f, 0.74f, 0.50f, 0.26f, 0.70f, 0.55f, 1.12f),
    // looping : descend, boucle, repart vers le haut
    ShPath(6.2f, 0.28f, 0.28f, -0.10f, 0.30f, 0.26f, 0.48f, 0.46f, 0.64f, 0.32f, 0.50f, 0.18f, 0.36f, 0.34f, 0.52f, 0.56f, 0.76f, 0.40f, 0.86f, -0.12f),
    // balayage : entre par le côté gauche, traverse, fait demi-tour et ressort du même côté
    ShPath(5.6f, 0.40f, -0.10f, 0.10f, 0.45f, 0.16f, 0.88f, 0.28f, 0.62f, 0.42f, -0.12f, 0.34f),
    // tenaille (à doubler en miroir) : arrive d'un coin, pique vers le centre, repart du même côté
    ShPath(5.0f, 0.42f, -0.08f, 0.02f, 0.26f, 0.18f, 0.44f, 0.38f, 0.28f, 0.54f, -0.14f, 0.46f),
    // diagonale (à doubler en miroir : les deux files se croisent)
    ShPath(4.2f, 0.45f, 0.02f, -0.10f, 0.30f, 0.20f, 0.62f, 0.44f, 1.10f, 0.62f),
    // ronde : un tour complet autour du centre, repart par le haut
    ShPath(7.0f, 0.22f, 0.50f, -0.12f, 0.50f, 0.12f, 0.74f, 0.24f, 0.78f, 0.42f, 0.50f, 0.54f, 0.22f, 0.42f, 0.26f, 0.24f, 0.50f, 0.12f, 0.50f, -0.14f),
)

// --- Mini-boss : chaque apparition est unique (couleur + motif de tir + mouvement) ---
private val MINIBOSS_TINT = listOf(
    Color(0xFFB8FFE0), Color(0xFFD8B0FF), Color(0xFFB0E8FF), Color(0xFFFFB8CE), Color(0xFFC4FFB0),
    Color(0xFFFFE2A0), Color(0xFFFFC0A0), Color(0xFFA0D0FF), Color(0xFFE0FF90), Color(0xFFF0B0FF)
)
private val MINIBOSS_BULLET = listOf(
    ORANGE, Color(0xFFB56CFF), Color(0xFF66E0FF), PINK, Color(0xFF7CFF7C),
    Color(0xFFFFD24E), Color(0xFFFF6A4E), Color(0xFF4E9BFF), Color(0xFFB6FF3D), Color(0xFFE05CFF)
)
private fun miniBossTintOf(v: Int): Color = MINIBOSS_TINT[v % MINIBOSS_TINT.size]
private fun miniBossBulletOf(v: Int): Color = MINIBOSS_BULLET[v % MINIBOSS_BULLET.size]

private class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float,
                       var life: Float, val maxLife: Float, val color: Color, val size: Float)

/** Éclat d'impact (étoile blanche brève au point de contact balle/ennemi). */
private class HitSpark(var x: Float, var y: Float, var life: Float = 0.14f)

/** Onde de choc / anneau de feu d'une explosion (grandit + s'estompe). */
private class Blast(var x: Float, var y: Float, val maxR: Float, val color: Color,
                    val dur: Float, var age: Float = 0f, val thick: Float = 1f)

private class FloatText(var x: Float, var y: Float, val text: String, var life: Float, val color: Color,
                        val powerup: Boolean = false,  // powerup = affiché via le sprite « POWER UP »
                        val coin: Boolean = false)     // coin = montant $ affiché via la police IA (glyphes)

private class PowerUp(var x: Float, var y: Float, var vy: Float) {
    var vx = 0f          // le tourbillon (blackhole) rebondit -> a une vitesse horizontale
    var magnet = false; var mega = false
    var giant = false      // item géant (×3 + invincible + rayons)
    var blackhole = false  // item trou noir (aspire tout + points)
}

// Obstacle destructible qui descend et bloque le passage (mur / bâtiment).
private enum class ObKind { WALL, BUILDING }
private class Obstacle(var x: Float, var y: Float, val halfW: Float, val halfH: Float,
                       var hp: Int, val maxHp: Int, val kind: ObKind) {
    var hitFlash = 0f
    var spriteImg: ImageBitmap? = null   // sprite destructible IA (rôle « bloc »), sinon briques procédurales
}

private class Coin(var x: Float, var y: Float, var vy: Float, var vx: Float, val value: Int, var t: Float = 0f) {
    var magnet = false   // aspirée vers le vaisseau (effet bombe)
    val forOption = Random.nextFloat() < 0.5f   // ~moitié des pièces ramassables par les ailiers
}

// Trésors : pièce d'argent 1 / pièce d'or 5 / rubis 10 / saphir 20 / lingot d'or 50 / diamant 100
private fun randomCoinValue(): Int {
    val r = Random.nextFloat()
    return when {
        r < 0.44f -> 1      // argent
        r < 0.72f -> 5      // or
        r < 0.87f -> 10     // rubis
        r < 0.955f -> 20    // saphir
        r < 0.99f -> 50     // lingot
        else -> 100         // diamant
    }
}
private fun coinColor(v: Int): Color = when (v) {
    1 -> Color(0xFFCBD2DE)      // pièce d'argent
    5 -> GOLD                   // pièce d'or
    10 -> Color(0xFFFF3B5C)     // rubis
    20 -> Color(0xFF3B7CFF)     // saphir
    50 -> Color(0xFFFFD24A)     // lingot d'or
    else -> Color(0xFF7BE6FF)   // diamant
}
private fun coinTier(v: Int): Int = when (v) { 1 -> 0; 5 -> 1; 10 -> 1; 20 -> 2; 50 -> 2; else -> 3 }

private class Star(var x: Float, var y: Float, val z: Float, val size: Float)

// ---------------------------------------------------------------------------
// État de jeu
// ---------------------------------------------------------------------------

private class ShmupGame(
    var w: Float, var h: Float, val mode: ShMode, val ship: ShShip,
    val level: Int = 1,
    // Vague B : largeur VISIBLE (écran). w est la largeur du MONDE (écran × 1.5 en jeu
    // normal) ; une caméra horizontale suit le vaisseau. viewW = w -> pas de caméra (démos).
    val viewW: Float = w,
    initLives: Int = -1, initPower: Int = 1, initBombs: Int = 3,
    initScore: Int = 0, initCoins: Int = 0, initPerfect: Boolean = true,
    val midBossSprites: List<ImageBitmap> = emptyList(),  // sprites IA de mid-boss pour ce stage
    val enemySprites: List<ImageBitmap> = emptyList(),    // sprites IA d'ennemis (piétaille) pour ce stage
    val cannonSprites: List<ImageBitmap> = emptyList()    // sprites IA de destructibles (canons fixes)
) {
    val booms = ArrayList<ShmupFx.Boom>()                 // explosions en couches (éclair, feu, fumée, onde, étincelles)
    /** Nombre de sprites de mid-boss disponibles pour ce stage. */
    fun midBossSpriteCount(): Int = midBossSprites.size

    /** Associe un sprite IA d'ennemi (si dispo) à un grunt. */
    private fun tagEnemy(e: Enemy) { if (enemySprites.isNotEmpty()) e.spriteImg = enemySprites.random() }
    val u: Float get() = h / 100f

    // Difficulté qui monte avec le niveau
    val diffHp: Float get() = mode.hpMul * (1f + (level - 1) * 0.16f)
    // Mode enfant (FACILE) : boss et mini-boss +25 % de vie pour un combat un peu plus long.
    val bossHpMul: Float get() = if (mode == ShMode.EASY) 1.25f else 1f
    // Modes NORMAL et DIFFICILE : vie DOUBLÉE pour tous les ennemis qui ne sont pas des boss (piétaille, escadrons,
    // lourds, canons, canonnières, renforts). Boss et mid-boss gardent leur vie ; Facile, Score Attack, Boss Rush
    // inchangés.
    val gruntHpMul: Int get() = if (mode == ShMode.NORMAL || mode == ShMode.HARD) 2 else 1
    /** PV d'un ennemi « non boss » : base × difficulté (arrondi comme avant), puis × [gruntHpMul] (doublement exact). */
    private fun eHp(base: Int): Int = max(1, (base * diffHp).toInt()) * gruntHpMul
    // Fraction des ennemis d'un essaim qui tirent (le reste ne fait que descendre) → moins de balles.
    val swarmShootFrac: Float get() = when (mode) { ShMode.EASY -> 0.16f; ShMode.NORMAL, ShMode.SCORE -> 0.24f; else -> 0.38f }
    // Délai avant qu'un ennemi commence à tirer après son apparition (laisse le temps d'attaquer).
    private val fireGrace = 1.8f
    val diffBullet: Float get() = mode.bulletSpeed * (1f + (level - 1) * 0.09f)
    val diffFire: Float get() = mode.fireRate * (1f + (level - 1) * 0.11f)

    // Thème visuel du niveau (fond + ennemis uniques)
    val theme = levelTheme(level)

    // joueur (état transmis d'un niveau au suivant)
    var px = w / 2f
    var py = h * 0.82f
    var lives = if (initLives >= 0) initLives else mode.lives
    var invuln = 1.4f
    var power = initPower
    var fireCd = 0f
    var shootSndCd = 0f
    var bombs = initBombs
    var perfect = initPerfect   // aucun dégât depuis le début du run
    var stageHitless = true     // aucun dégât sur CE stage (pour l'affichage PERFECT)
    var bombFlash = 0f
    var bombWave = -1f     // -1 = inactif, sinon 0..1 (onde de choc)
    var bombShield = 0f    // champ de force autour du vaisseau pendant l'explosion de bombe
    var giantT = 0f        // item géant : durée restante (s) de super-taille + rayons + invincibilité
    var giantRayCd = 0f    // cadence de dégâts des rayons du mode géant
    var giantSpawned = false // un seul item géant par stage
    var blackholeT = 0f    // effet visuel « trou noir » (secondes)
    // juice
    var hitStop = 0f       // micro-gel du jeu à l'impact
    var flash = 0f         // flash d'écran (couleur ci-dessous)
    var flashCol = Color.White
    var bossWarn = 0f      // bannière "WARNING" à l'arrivée d'un boss
    var bossWarnBoss = false // true = vrai boss (rouge + éclairs), false = mini-boss (orange)

    val bullets = ArrayList<Bullet>()
    val enemies = ArrayList<Enemy>()
    val eBullets = ArrayList<Bullet>()
    val particles = ArrayList<Particle>()
    val texts = ArrayList<FloatText>()
    val powerups = ArrayList<PowerUp>()
    val coins = ArrayList<Coin>()
    val obstacles = ArrayList<Obstacle>()
    val sparks = ArrayList<HitSpark>()  // éclats d'impact
    val blasts = ArrayList<Blast>()  // ondes de choc d'explosion
    var playerDead = false           // le vaisseau a explosé (game over)
    var smokeCd = 0f                 // émission de fumée quand il ne reste qu'un cœur
    val fullLife: Boolean get() = mode.scored && lives >= mode.lives
    val lowLife: Boolean get() = mode.scored && lives <= 1 && !playerDead
    val stars = ArrayList<Star>()   // champ d'étoiles (parallaxe)

    // Escorte : missile téléguidé (power 4) + vaisseaux-options (power 5 et 6) qui SUIVENT et tirent
    val trail = ArrayDeque<Offset>()      // historique de position du vaisseau (pour les ailiers)
    val optionPos = ArrayList<Offset>()   // positions actuelles des vaisseaux-options
    var optFireCd = 0f
    private var trailAcc = 0f             // temps écoulé depuis le dernier point de traînée (échantillonnée à 60 Hz)
    private var exhaustAcc = 0.5f         // cumul des particules de traînée à émettre (arrivée / envol du vaisseau)
    var missileCd = 0f
    var miniEscortCd = 3f   // renforts périodiques pendant un mini-boss
    var miniBossInLevel = 0 // n-ième mini-boss de CE niveau (variante dérivée du niveau)

    // compté dans tous les modes (en Facile aussi : l'enfant voit ses points) ; seuls les modes « scored » vont au tableau
    var score = initScore
    var coinCount = initCoins
    val coinsByValue = HashMap<Int, Int>()   // pièces ramassées CE stage, par valeur (pour le récap)
    var stageElapsed = 0f                     // durée du stage (secondes)
    var combo = 0
    var comboTimer = 0f
    var mult = 1
    var breakFlash = 0f

    var shake = 0f
    var warp = 1f          // facteur de vitesse des étoiles (boost à l'intro)
    var bgScroll = 0f      // défilement du décor parallax (silhouettes de relief)
    // Vague B : caméra horizontale (offset monde -> écran), lissée sur le vaisseau.
    // Initialisée déjà centrée sur lui (pas de panoramique parasite au lancement).
    var camX = (px - viewW / 2f).coerceIn(0f, (w - viewW).coerceAtLeast(0f))
    var gameOver = false
    var boss: Enemy? = null
    var bossDeathPos: Offset? = null
    var shipExiting = false
    var shipEntering = false   // vol d'arrivée (depuis le bas) en début de niveau
    var sweepItems = false     // aspiration/collecte des items pendant la mort du boss (hors PLAYING)

    // Séquence de mort du boss : il explose et « tombe » avant l'envol du vaisseau
    var deadBoss: Enemy? = null
    var bossFalling = false
    var deadBossVy = 0f
    var deadBossFireCd = 0f

    // Rayon laser continu (vaisseau LASER, façon DoDonPachi)
    var laserOn = false
    var laserT = 0f
    var laserHitY = 0f      // y où le rayon percute le 1er ennemi (0 = jusqu'en haut)
    var laserDmgCd = 0f
    // Demi-largeur du faisceau (statique, pas d'oscillation). Niveau MAX (8) : ~1/4 de l'écran.
    val laserHalf: Float get() = when {
        power >= 8 -> viewW * 0.12f
        power >= 6 -> u * 4.4f
        power >= 3 -> u * 2.9f
        power == 2 -> u * 2.1f
        else -> u * 1.5f
    }

    init {
        // Champ d'étoiles en 3 profondeurs (z) → parallaxe doux et constant
        repeat(150) {
            val z = Random.nextFloat() * 0.9f + 0.1f
            stars.add(Star(Random.nextFloat() * w, Random.nextFloat() * h, z, Random.nextFloat()))
        }
    }

    fun bossAlive(): Boolean = boss != null && boss!!.hp > 0

    fun movePlayer(dx: Float, dy: Float) {
        if (shipEntering) return           // contrôle bloqué pendant l'arrivée
        val m = u * 6f
        px = (px + dx).coerceIn(m, w - m)
        py = (py + dy).coerceIn(h * 0.18f, h - m)
    }

    /** Caméra : suit le vaisseau, clampée aux bords du monde, lissée.
     *  Pendant un (mini-)boss, elle est biaisée vers lui — sans jamais faire
     *  sortir le vaisseau de l'écran. */
    private fun updateCamera(dt: Float) {
        val maxCam = (w - viewW).coerceAtLeast(0f)
        if (maxCam <= 0f) { camX = 0f; return }
        var target = px - viewW / 2f
        val bossE = boss ?: enemies.firstOrNull { it.kind == Kind.MINIBOSS && it.hp > 0 }
        if (bossE != null) {
            target = (px + bossE.x) / 2f - viewW / 2f
            val m = u * 10f
            target = target.coerceIn(px + m - viewW, px - m)
        }
        target = target.coerceIn(0f, maxCam)
        camX += (target - camX) * (1f - kotlin.math.exp(-dt * 5f))
    }

    // --- mise à jour ambiance (toujours, même hors jeu) ---
    fun updateAmbient(dt: Float) {
        updateCamera(dt)
        val speed = h * (0.18f + 0.5f * (warp - 1f))
        for (s in stars) {
            s.y += (s.z * speed + s.z * 30f) * dt * warp
            if (s.y > h) { s.y = 0f; s.x = Random.nextFloat() * w }
        }
        if (warp > 1f) warp = max(1f, warp - dt * 3.5f)
        bgScroll += dt * warp
        // particules vivent aussi en overlay (explosions du boss final)
        updateParticles(dt)
        updateTexts(dt)
        if (shake > 0f) shake = max(0f, shake - dt * 60f)
        if (breakFlash > 0f) breakFlash = max(0f, breakFlash - dt)
        if (bombFlash > 0f) bombFlash = max(0f, bombFlash - dt)
        // onde de choc ralentie : l'animation dure ~1 s de plus (mais pas plus de dégâts)
        if (bombWave >= 0f) { bombWave += dt * 0.62f; if (bombWave > 1f) bombWave = -1f }
        if (bombShield > 0f) bombShield = max(0f, bombShield - dt)
        if (blackholeT > 0f) blackholeT = max(0f, blackholeT - dt)
        updateGiant(dt)
        if (flash > 0f) flash = max(0f, flash - dt * 3.2f)
        if (bossWarn > 0f) {
            bossWarn = max(0f, bossWarn - dt)
            // l'écran tremble tant que l'alerte est affichée (arrivée du boss)
            val intensity = if (bossWarnBoss) 13f else 8f
            shake = max(shake, intensity + intensity * 0.4f * sin(bossWarn * 34f).toFloat())
        }
        // boss en train d'exploser et de tomber (juste avant l'envol du vaisseau)
        if (bossFalling) {
            val e = deadBoss
            if (e != null) {
                deadBossVy += h * 0.14f * dt
                e.y += deadBossVy * dt
                e.x += sin(e.t * 2.5f) * u * 0.6f * (dt * 60f)   // par seconde (identique à 60 Hz), plus « par frame »
                e.t += dt
                deadBossFireCd -= dt
                if (deadBossFireCd <= 0f) {
                    deadBossFireCd = 0.06f + Random.nextFloat() * 0.05f
                    // la carcasse se disloque : petites explosions en chaîne + quelques braises
                    val fx = e.x + (Random.nextFloat() - 0.5f) * u * 24f
                    val fy = e.y + (Random.nextFloat() - 0.5f) * u * 20f
                    booms.add(ShmupFx.Boom(fx, fy, u * (3.5f + Random.nextFloat() * 3.5f), 0.5f, puffs = 5, sparks = 5))
                    spawnFireball(fx, fy, 4, u * 0.5f)
                    shake = max(shake, 18f)
                }
            }
        }

        // aspiration des items pendant la mort du boss (game.update ne tourne pas hors PLAYING)
        if (sweepItems) { updateCoins(dt); updatePowerups(dt) }

        // traînée du vaisseau (arrivée / envol) : 120 particules par seconde (= 2 par frame à 60 Hz), quel que soit
        // le taux de rafraîchissement
        var nExhaust = 0
        if (shipEntering || shipExiting) { exhaustAcc += dt * 120f; nExhaust = exhaustAcc.toInt(); exhaustAcc -= nExhaust }

        // arrivée du vaisseau (début de niveau) : remonte vite depuis le bas jusqu'à sa position.
        if (shipEntering) {
            warp = max(warp, 3.5f)
            val target = h * 0.82f
            py -= h * 1.5f * dt
            repeat(nExhaust) {
                particles.add(Particle(px + (Random.nextFloat() - 0.5f) * u * 4f, py + u * 6f,
                    (Random.nextFloat() - 0.5f) * u * 5f, h * 0.35f, 0.4f, 0.4f,
                    if (Random.nextFloat() < 0.5f) CYAN else Color.White, u * 1.5f))
            }
            if (py <= target) { py = target; shipEntering = false }
        }

        // envol du vaisseau (fin de jeu) : accélère vers le haut, sort de l'écran,
        // avec les étoiles qui filent (warp) comme à l'intro.
        if (shipExiting) {
            warp = max(warp, 5f)                 // maintient les traînées d'étoiles
            py -= h * 2.6f * dt
            // les ailiers suivent et sortent juste après, l'un après l'autre
            for (i in optionPos.indices) {
                optionPos[i] = Offset(px, optionPos[i].y - h * 2.6f * dt * (0.92f - i * 0.08f))
            }
            repeat(nExhaust) {
                particles.add(Particle(px + (Random.nextFloat() - 0.5f) * u * 4f, py + u * 6f,
                    (Random.nextFloat() - 0.5f) * u * 5f, h * 0.35f, 0.45f, 0.45f,
                    if (Random.nextFloat() < 0.5f) CYAN else Color.White, u * 1.5f))
            }
        }
    }

    private fun updateParticles(dt: Float) {
        // Amortissement exprimé PAR SECONDE (= 0,96 par frame à 60 Hz) : même rendu à 90/120 Hz.
        val damp = kotlin.math.exp(-2.4493f * dt)
        // Plafond de particules (les plus anciennes sautent d'abord) + parcours par indice avec compactage sur place :
        // ni itérateur ni décalage de liste à chaque particule morte (longs combats de boss, bombe sur un gros essaim).
        val n = particles.size
        var keep = 0
        for (i in max(0, n - MAX_PARTICLES) until n) {
            val p = particles[i]
            p.x += p.vx * dt; p.y += p.vy * dt
            p.vx *= damp; p.vy = p.vy * damp + 30f * dt
            p.life -= dt
            if (p.life > 0f) { particles[keep] = p; keep++ }
        }
        if (keep < n) particles.subList(keep, n).clear()
        if (sparks.size > MAX_SPARKS) sparks.subList(0, sparks.size - MAX_SPARKS).clear()
        if (blasts.size > MAX_BLASTS) blasts.subList(0, blasts.size - MAX_BLASTS).clear()
        val si = sparks.iterator()
        while (si.hasNext()) { val s = si.next(); s.life -= dt; if (s.life <= 0f) si.remove() }
        val bi = blasts.iterator()
        while (bi.hasNext()) { val b = bi.next(); b.age += dt; if (b.age >= b.dur) bi.remove() }
        if (booms.size > MAX_BOOMS) booms.subList(0, booms.size - MAX_BOOMS).clear()
        val bmi = booms.iterator()
        while (bmi.hasNext()) { val b = bmi.next(); b.age += dt; if (b.age >= b.dur) bmi.remove() }
    }

    private fun updateTexts(dt: Float) {
        if (texts.size > MAX_TEXTS) texts.subList(0, texts.size - MAX_TEXTS).clear()
        val it = texts.iterator()
        while (it.hasNext()) {
            val t = it.next()
            t.y -= 26f * u * dt
            t.life -= dt
            if (t.life <= 0f) it.remove()
        }
    }

    // --- mise à jour gameplay ---
    fun update(dt: Float) {
        stageElapsed += dt
        if (invuln > 0f) invuln = max(0f, invuln - dt)
        // fumée du vaisseau abîmé (design) quand il ne reste qu'un cœur
        if (lowLife) {
            smokeCd -= dt
            if (smokeCd <= 0f) {
                smokeCd = 0.07f
                particles.add(Particle(px + (Random.nextFloat() - 0.5f) * u * 4f, py + u * 3f,
                    (Random.nextFloat() - 0.5f) * u * 3f, -h * 0.12f, 0.7f, 0.7f, Color(0xFF9AA0A6), u * 1.7f))
            }
        }

        // tir : le vaisseau LASER émet un rayon continu, les autres tirent des perles
        laserOn = false
        if (ship == ShShip.LASER) {
            updateLaser(dt)
        } else {
            fireCd -= dt
            shootSndCd -= dt
            if (fireCd <= 0f) {
                fire()
                fireCd = fireInterval()
                if (shootSndCd <= 0f) { SoundEngine.playShoot(); shootSndCd = 0.085f }
            }
        }

        // combo
        if (comboTimer > 0f) {
            comboTimer -= dt
            if (comboTimer <= 0f) { combo = 0; mult = 1 }
        }

        updatePlayerBullets(dt)
        updateEnemies(dt)
        updateEnemyBullets(dt)
        updatePowerups(dt)
        updateCoins(dt)
        updateObstacles(dt)
        updateEscort(dt)
    }

    /** Missile téléguidé (power 4+) et vaisseaux-options qui suivent le vaisseau (power 5/6). */
    private fun updateEscort(dt: Float) {
        // Vaisseaux-options (power 5 = 1, power 6 = 2) : ils SUIVENT le vaisseau (traînée) et TIRENT.
        // La traînée est échantillonnée à 60 points/s (et non un point par frame : à 120 Hz les ailiers suivaient deux
        // fois plus près). À 60 Hz : un point par frame, exactement comme avant ; au-delà, on interpole entre deux points.
        trailAcc += dt
        if (trailAcc >= FRAME_TICK - 0.003f) {
            trail.addFirst(Offset(px, py))
            while (trail.size > 90) trail.removeLast()
            trailAcc -= FRAME_TICK
            if (trailAcc < 0.003f) trailAcc = 0f else if (trailAcc > FRAME_TICK) trailAcc = FRAME_TICK
        }
        val trailF = (trailAcc / FRAME_TICK).coerceIn(0f, 1f)
        val nOpt = when { power >= 6 -> 2; power >= 5 -> 1; else -> 0 }
        while (optionPos.size < nOpt) optionPos.add(Offset(px, py))
        while (optionPos.size > nOpt) optionPos.removeAt(optionPos.size - 1)
        for (i in optionPos.indices) {
            val idx = (18 * (i + 1)).coerceAtMost(trail.size - 1)
            if (idx >= 0) {
                val a = trail[idx]; val b = trail[(idx - 1).coerceAtLeast(0)]
                optionPos[i] = if (trailF <= 0f) a else Offset(a.x + (b.x - a.x) * trailF, a.y + (b.y - a.y) * trailF)
            }
        }
        if (nOpt > 0) {
            optFireCd -= dt
            if (optFireCd <= 0f) {
                optFireCd = 0.28f
                for (p in optionPos) bullets.add(Bullet(p.x, p.y - u * 3f, 0f, -h * 1.05f, u * 1.05f, true, Color(0xFF8CF2FF), 1))
            }
        }
        // missile téléguidé : tire même s'il n'y a pas d'ennemi (part tout droit, se guide s'il en apparaît)
        if (power >= 4) {
            missileCd -= dt
            if (missileCd <= 0f) {
                missileCd = 0.8f
                val dir = if (enemies.isEmpty()) 0f else if (Random.nextBoolean()) -1f else 1f
                bullets.add(Bullet(px, py - u * 4f, dir * h * 0.18f, -h * 0.55f, u * 1.7f, true, ORANGE, 3, homing = true))
            }
        }
    }

    /** Cadence de tir selon le vaisseau et le niveau d'arme. */
    private fun fireInterval(): Float = when (ship) {
        ShShip.BRAINROT -> if (power >= 2) 0.10f else 0.17f // le power-up accélère la cadence
        else -> 0.12f
    }

    private fun fire() {
        val cx = px
        val top = py - u * 5f
        when (ship) {
            // ------- VULCAN : tir droit ; niveau 8 = tire AUSSI vers l'arrière -------
            ShShip.VULCAN -> {
                val vy = -h * 1.15f
                val nFwd = when { power <= 1 -> 1; power == 2 -> 2; power <= 4 -> 3; else -> 5 }
                if (nFwd == 1) {
                    bullets.add(Bullet(cx, top, 0f, vy, u * 1.5f, true, CYAN))
                } else {
                    for (k in 0 until nFwd) {
                        val fx = cx + (k - (nFwd - 1) / 2f) * u * 2.4f
                        bullets.add(Bullet(fx, top, 0f, vy, u * 1.3f, true, CYAN))
                    }
                    if (power >= 3) bullets.add(Bullet(cx, top, 0f, vy, u * 1.7f, true, CYAN_HOT, 2)) // renfort central
                }
                if (power >= 8) {                                   // canons arrière
                    val by = h * 1.0f
                    bullets.add(Bullet(cx - u * 2.4f, py + u * 5f, 0f, by, u * 1.3f, true, CYAN))
                    bullets.add(Bullet(cx + u * 2.4f, py + u * 5f, 0f, by, u * 1.3f, true, CYAN))
                }
            }
            // ------- SPREAD : éventail ; niveau 8 = 180° complet -------
            ShShip.SPREAD -> {
                val sp = h * 1.05f
                if (power >= 8) {
                    val n = 15
                    for (k in 0 until n) {
                        val a = -Math.PI.toFloat() / 2f + (k / (n - 1f)) * Math.PI.toFloat() // -90°..+90°
                        bullets.add(Bullet(cx, py, sin(a) * sp, -cos(a) * sp, u * 1.1f, true, SPREAD_VIOLET))
                    }
                } else {
                    val wp = min(power, 6)
                    val n = 3 + (wp - 1) * 2                        // 3..13
                    val spread = 0.16f + 0.05f * min(wp, 3) + 0.035f * max(0, wp - 3)
                    for (k in 0 until n) {
                        val t = if (n == 1) 0f else (k / (n - 1f)) * 2f - 1f
                        val a = t * spread
                        bullets.add(Bullet(cx, top, sin(a) * sp, -cos(a) * sp, u * 1.15f, true, SPREAD_VIOLET))
                    }
                }
            }
            // ------- LASER : perforant ; niveau 8 = faisceau géant (~1/4 de l'écran) -------
            ShShip.LASER -> {
                val vy = -h * 1.4f
                when {
                    power >= 8 -> {
                        // faisceau GÉANT : bande pleine d'~1/4 de l'écran (traits qui se chevauchent)
                        val halfW = w * 0.125f
                        val nb = 11
                        for (k in 0 until nb) {
                            val fx = cx + (k / (nb - 1f) - 0.5f) * 2f * halfW
                            val edge = kotlin.math.abs(k / (nb - 1f) - 0.5f) * 2f     // 0 centre -> 1 bord
                            val col = if (edge < 0.5f) Color.White else CYAN_HOT
                            bullets.add(Bullet(fx, top, 0f, -h * 1.55f, u * 2.6f, true, col, if (edge < 0.4f) 5 else 3))
                        }
                    }
                    power >= 6 -> {
                        bullets.add(Bullet(cx, top, 0f, vy, u * 2.6f, true, Color.White, 5))
                        for (s in intArrayOf(-1, 1)) {
                            bullets.add(Bullet(cx + s * u * 2.4f, top, 0f, vy, u * 1.6f, true, CYAN_HOT, 3))
                            bullets.add(Bullet(cx + s * u * 4.6f, top, 0f, vy, u * 1.4f, true, CYAN_HOT, 2))
                        }
                    }
                    power >= 3 -> {
                        bullets.add(Bullet(cx, top, 0f, vy, u * 2.4f, true, Color.White, 4))
                        bullets.add(Bullet(cx - u * 2.6f, top, 0f, vy, u * 1.4f, true, CYAN_HOT, 2))
                        bullets.add(Bullet(cx + u * 2.6f, top, 0f, vy, u * 1.4f, true, CYAN_HOT, 2))
                    }
                    power == 2 -> {
                        bullets.add(Bullet(cx - u * 1.6f, top, 0f, vy, u * 1.6f, true, CYAN_HOT, 2))
                        bullets.add(Bullet(cx + u * 1.6f, top, 0f, vy, u * 1.6f, true, CYAN_HOT, 2))
                    }
                    else -> bullets.add(Bullet(cx, top, 0f, vy, u * 1.9f, true, CYAN_HOT, 2))
                }
            }
            // ------- ABEILLE : dards guidés qui TRANSPERCENT tout (mêmes dégâts que BRAINROT) -------
            ShShip.BEE -> {
                val sp = h * 1.55f
                val dmg = if (power >= 6) 3 else if (power >= 3) 2 else 1   // même barème que BRAINROT
                val n = if (power >= 8) 3 else if (power >= 5) 2 else 1
                for (k in 0 until n) {
                    val ox = if (n == 1) 0f else (k - (n - 1) / 2f) * u * 2.8f
                    bullets.add(Bullet(cx + ox, top, 0f, -sp, u * 1.5f, true, GOLD, dmg,
                        homing = true, pierce = true, dart = true))
                }
            }
            // ------- BRAINROT : boule guidée ; niveau 8 = RAFALE de 5 boules guidées -------
            ShShip.BRAINROT -> {
                val sp = h * (if (power >= 2) 1.35f else 0.95f)
                when {
                    power >= 8 -> for (k in -2..2)   // rafale de 5 boules guidées
                        bullets.add(Bullet(cx + k * u * 2f, top, k * h * 0.14f, -sp, u * 2.6f, true, PINK, 2, homing = true))
                    power >= 6 -> for (s in intArrayOf(-1, 1))
                        bullets.add(Bullet(cx + s * u * 2f, top, 0f, -sp, u * 3.0f, true, PINK, 3, homing = true))
                    power >= 3 -> bullets.add(Bullet(cx, top, 0f, -sp, u * 2.9f, true, PINK, 2, homing = true))
                    else -> bullets.add(Bullet(cx, top, 0f, -sp, u * 1.6f, true, PINK, 1, homing = true))
                }
            }
        }
    }

    /**
     * Part (0..1) de la SURFACE du sprite actuellement dans la zone VISIBLE (hauteur 0..h, largeur = fenêtre de la
     * caméra camX..camX+viewW : le monde est 1,5× plus large que l'écran). Demi-tailles = celles du sprite DESSINÉ.
     */
    private fun visibleFrac(e: Enemy): Float {
        val hw: Float; val hh: Float
        when (e.kind) {
            Kind.MINIBOSS -> { hw = e.radius * 1.1f; hh = hw * (e.spriteImg?.let { it.height.toFloat() / it.width } ?: 1f) }
            Kind.BOSS -> { hw = u * (if (e.trueLast) 24f else 18f); hh = e.radius }
            else -> { val s = when { e.cannon -> u * 7f; e.heavy -> u * 8.5f; else -> u * 4.5f }; hw = s; hh = s }
        }
        val fy = ((min(e.y + hh, h) - max(e.y - hh, 0f)) / (2f * hh)).coerceIn(0f, 1f)
        if (fy <= 0f) return 0f
        val fx = ((min(e.x + hw, camX + viewW) - max(e.x - hw, camX)) / (2f * hw)).coerceIn(0f, 1f)
        return fx * fy
    }

    /**
     * Peut-on lui faire des dégâts MAINTENANT ? Il faut qu'il ait été vu (verrou [Enemy.vulnerable], posé à 75 % de
     * surface visible) ET qu'il soit encore, au moins en partie, à l'écran : plus aucune explosion hors champ.
     */
    private fun hittable(e: Enemy): Boolean = e.vulnerable && e.visFrac > 0f

    /** Tir qui heurte un ennemi pas encore « entré » : la balle s'écrase sur son blindage (étincelle), sans dégâts. */
    private fun deflect(x: Float, y: Float) {
        sparks.add(HitSpark(x, y, 0.08f))
        val a = -PI.toFloat() / 2f + (Random.nextFloat() - 0.5f) * 2.0f
        val sp = h * (0.25f + Random.nextFloat() * 0.2f)
        particles.add(Particle(x, y, cos(a) * sp * 0.5f, sin(a) * sp * 0.4f, 0.12f, 0.16f, Color(0xFFB8C4D6), u * 0.6f))
    }

    /** Rayon laser continu (vaisseau LASER) : dégâts en continu à ce qu'il traverse. */
    private fun updateLaser(dt: Float) {
        laserOn = true
        laserT += dt
        val half = laserHalf
        // point d'impact = ennemi le plus proche au-dessus du vaisseau, dans l'axe
        var hitE: Enemy? = null
        for (e in enemies) {
            if (e.y < py && kotlin.math.abs(e.x - px) < half + e.radius * (if (e.kind == Kind.MINIBOSS || e.kind == Kind.BOSS) 1.05f else 0.6f)) {
                if (hitE == null || e.y > hitE!!.y) hitE = e
            }
        }
        // Point d'arret du rayon : pour un boss/mid-boss, on s'arrete a son BORD BAS (surface
        // face au vaisseau) et non a son centre, sinon le rayon "traverse" jusqu'au milieu.
        var hitY = hitE?.let { e ->
            if (e.kind == Kind.MINIBOSS || e.kind == Kind.BOSS) {
                val img = e.spriteImg
                val hw = e.radius * 1.1f
                e.y + (if (img != null) hw * img.height / img.width else hw)
            } else e.y
        } ?: 0f
        for (o in obstacles) {
            if (o.y < py && kotlin.math.abs(o.x - px) < half + o.halfW) {
                val edge = o.y + o.halfH
                if (edge > hitY) hitY = edge
            }
        }
        laserHitY = hitY
        // dégâts en continu (par petits paliers)
        laserDmgCd -= dt
        if (laserDmgCd <= 0f) {
            laserDmgCd = 0.045f
            val dmg = when (power) { 1 -> 1; 2 -> 2; else -> 3 }
            for (e in enemies.toList()) {
                if (e.y < py && hittable(e) && kotlin.math.abs(e.x - px) < half + e.radius * (if (e.kind == Kind.MINIBOSS || e.kind == Kind.BOSS) 1.05f else 0.6f))
                    damageEnemy(e, dmg, px, e.y + e.radius * 0.7f)   // impact bas de l'ennemi, dans l'axe du rayon
            }
            for (o in obstacles.toList()) {
                if (o.y < py && kotlin.math.abs(o.x - px) < half + o.halfW) damageObstacle(o, dmg)
            }
            // niveau MAX : rayon ARRIÈRE qui touche les ennemis sous le vaisseau (dont ceux du bas)
            if (power >= 8) {
                for (e in enemies.toList()) {
                    if (e.y > py && hittable(e) && kotlin.math.abs(e.x - px) < half + e.radius * (if (e.kind == Kind.MINIBOSS || e.kind == Kind.BOSS) 1.05f else 0.6f))
                        damageEnemy(e, dmg, px, e.y - e.radius * 0.7f)
                }
            }
            hitE?.let { spawnParticles(it.x, it.y, 4, Color.White, u * 1.4f) }
        }
        // bourdonnement doux et régulier
        shootSndCd -= dt
        if (shootSndCd <= 0f) { SoundEngine.playShoot(); shootSndCd = 0.13f }
    }

    /** Aspire tous les items (pièces + power-ups) vers le vaisseau — effet « bombe ». */
    fun magnetAllItems() {
        for (c in coins) c.magnet = true
        for (p in powerups) p.magnet = true
    }

    /** Démarre la mort spectaculaire du boss : il explose et tombe (voir updateAmbient). */
    fun beginBossFall() {
        bossFalling = true
        deadBossVy = h * 0.05f
        deadBossFireCd = 0f
        shake = 34f
        hitStop = 0f
        magnetAllItems()               // tous les items refluent vers le vaisseau
        sweepItems = true              // continue de les collecter même hors PLAYING
        Haptics.heavy()
        if (deadBoss == null) {
            val p = bossDeathPos ?: Offset(w / 2f, h * 0.22f)
            deadBoss = Enemy(p.x, p.y, 0, 1, Kind.BOSS, 0, u * 12f)
        }
    }

    /** Explosion finale géante, puis le boss disparaît. */
    fun endBossFall() {
        deadBoss?.let { bigExplosion(it.x, it.y, 2.2f) }
        bossFalling = false
        deadBoss = null
        shake = 60f
        flash = 0.85f; flashCol = Color.White
        Haptics.heavy()
    }

    /** Le vaisseau s'envole vers le haut de l'écran (façon intro). */
    fun beginShipExit() {
        shipExiting = true
        warp = 6f
    }

    /** Le vaisseau arrive rapidement depuis le bas de l'écran (début de niveau). */
    fun beginShipEnter() {
        shipEntering = true
        py = h + u * 12f     // hors écran, en bas
        px = w / 2f
        warp = 5f
    }

    /**
     * Bouton bombe. Si on a des bombes, on en consomme une. Sinon, en secours, si on a
     * les DEUX vaisseaux-options (power 6), on les fait exploser pour un effet de bombe.
     */
    fun tryBomb() {
        if (bombs > 0) { bombs--; doBombEffect(); return }
        if (power >= 6 && optionPos.size >= 2) {          // sacrifice des 2 vaisseaux-options
            for (p in optionPos) spawnFireball(p.x, p.y, 34, u * 1.5f)
            optionPos.clear()
            power = 4                                     // les deux vaisseaux disparaissent (missile conservé)
            doBombEffect()
        }
    }

    /** Effet visuel/gameplay d'une bombe : DÉTRUIT toutes les balles, gros dégâts, écran fou. */
    private fun doBombEffect() {
        bombFlash = 0.95f
        bombWave = 0f
        bombShield = 1.9f        // champ de force autour du vaisseau le temps de l'explosion
        shake = 58f              // gros tremblement
        flash = 0.7f; flashCol = CYAN_HOT
        Haptics.heavy()          // vibration forte (répétée pour l'effet "fou")
        hitStop = 0.10f
        SoundEngine.playBomb()
        SoundEngine.playExplosion(true)
        // DÉTRUIT toutes les balles ennemies (chacune éclate en étincelles)
        for (b in eBullets) spawnParticles(b.x, b.y, 2, CYAN, u * 0.5f)
        eBullets.clear()
        // anneaux de choc concentriques géants (spectacle)
        blasts.add(Blast(px, py, h * 0.7f, Color.White, 0.35f, thick = 2f))
        blasts.add(Blast(px, py, h * 1.0f, CYAN_HOT, 0.55f, thick = 2.5f))
        blasts.add(Blast(px, py, h * 1.35f, CYAN, 0.75f, thick = 1.8f))
        val snapshot = enemies.toList()
        for (e in snapshot) {
            if (!hittable(e)) continue   // pas encore vu à 75 % (ou hors champ) : la bombe l'épargne, il entrera ensuite
            if (e.kind == Kind.BOSS || e.kind == Kind.MINIBOSS) damageEnemy(e, max(1, e.maxHp / 5))
            else killEnemy(e)
        }
        for (o in obstacles.toList()) damageObstacle(o, max(1, o.maxHp / 2))
        magnetAllItems()          // aspire pièces + power-ups
        invuln = max(invuln, bombShield)
    }

    // ------------------------------------------------------------------
    // Obstacles (murs / bâtiments qui descendent et bloquent le passage)
    // ------------------------------------------------------------------

    /** Rangée d'obstacles avec un trou à franchir, arrivant par le haut. */
    fun spawnWall(kind: ObKind) {
        val cols = 7
        val cellW = w / cols
        val gap = Random.nextInt(0, cols - 1)   // trou de 2 cases consécutives
        val bw = cellW * 0.46f
        val bh = u * 6.5f
        val baseHp = when (kind) { ObKind.WALL -> 10; ObKind.BUILDING -> 16 }
        val hp = (baseHp * (0.7f + level * 0.15f)).toInt().coerceAtLeast(6)
        for (c in 0 until cols) {
            if (c == gap || c == gap + 1) continue
            val cx = cellW * (c + 0.5f)
            obstacles.add(Obstacle(cx, -bh, bw, bh, hp, hp, kind).also {
                // « Bons assets » : chaque bloc du mur prend un sprite destructible IA du niveau
                // (au lieu des briques procédurales moches).
                if (cannonSprites.isNotEmpty()) it.spriteImg = cannonSprites.random()
            })
        }
    }

    private fun damageObstacle(o: Obstacle, dmg: Int) {
        o.hp -= dmg
        o.hitFlash = 0.06f
        spawnParticles(o.x, o.y, 2, Color(0xFFB8B8C0), o.halfW * 0.4f)
        if (o.hp <= 0) {
            SoundEngine.playExplosion(false)
            spawnFireball(o.x, o.y, 22, o.halfW * 0.7f)
            shake = max(shake, 12f)
            // Taux de drop 0..1000% : partie entiere = pieces garanties, reste = probabilite.
            val dropRate = com.goodbrainrot.app.Settings.shmupCoinDrop.floatValue
            var drops = dropRate.toInt()
            if (Random.nextFloat() < (dropRate - drops)) drops++
            repeat(drops) {
                coins.add(Coin(o.x + (Random.nextFloat() - 0.5f) * o.halfW, o.y,
                    h * 0.14f, (Random.nextFloat() - 0.5f) * h * 0.09f, randomCoinValue()))
            }
            obstacles.remove(o)
        }
    }

    private fun updateObstacles(dt: Float) {
        if (obstacles.isEmpty()) return
        val playerR = u * 4.5f
        val it = obstacles.iterator()
        while (it.hasNext()) {
            val o = it.next()
            o.y += h * 0.15f * dt
            if (o.hitFlash > 0f) o.hitFlash = max(0f, o.hitFlash - dt)
            if (o.y - o.halfH > h) { it.remove(); continue }
            // collision joueur : perd une vie + rejeté vers le bas (les obstacles bloquent)
            if (invuln <= 0f &&
                kotlin.math.abs(px - o.x) < o.halfW + playerR &&
                kotlin.math.abs(py - o.y) < o.halfH + playerR) {
                py = o.y + o.halfH + playerR + u * 2f
                playerHit()
            }
        }
    }

    private val enemySnap = ArrayList<Enemy>()   // copie de travail des ennemis (évite une allocation par balle et par frame)

    private fun updatePlayerBullets(dt: Float) {
        enemySnap.clear(); enemySnap.addAll(enemies)
        val it = bullets.iterator()
        while (it.hasNext()) {
            val b = it.next()
            // tir guidé (BRAINROT) : oriente la vitesse vers l'ennemi le plus proche
            if (b.homing && enemies.isNotEmpty()) {
                // cible = l'ennemi TOUCHABLE le plus proche (vu à 75 % et à l'écran) : plus de tir guidé qui file
                // abattre un vaisseau hors champ ; s'il n'y en a aucun, la balle continue tout droit
                var tgt: Enemy? = null; var best = Float.MAX_VALUE
                for (e in enemySnap) {
                    if (e.hp <= 0 || !hittable(e)) continue
                    val d = (e.x - b.x) * (e.x - b.x) + (e.y - b.y) * (e.y - b.y)
                    if (d < best) { best = d; tgt = e }
                }
                if (tgt != null) {
                    val pi = PI.toFloat()
                    val desired = atan2(tgt.y - b.y, tgt.x - b.x)
                    val cur = atan2(b.vy, b.vx)
                    var diff = desired - cur
                    if (diff > pi) diff -= 2 * pi
                    if (diff < -pi) diff += 2 * pi
                    val maxTurn = 4.0f * dt
                    val na = cur + diff.coerceIn(-maxTurn, maxTurn)
                    val spd = hypot(b.vx, b.vy)
                    b.vx = cos(na) * spd; b.vy = sin(na) * spd
                }
            }
            b.x += b.vx * dt; b.y += b.vy * dt
            if (b.y < -u * 4f || b.y > h + u * 4f || b.x < -u * 4f || b.x > w + u * 4f) { it.remove(); continue }
            // Tir PERÇANT : il reste plusieurs frames dans sa cible et frappait à CHAQUE frame -> dégâts doublés à
            // 120 Hz. Il frappe désormais au plus 60 fois par seconde (à 60 Hz : une fois par frame, comme avant).
            if (b.pierce) {
                b.pierceCd -= dt
                if (b.pierceCd > 0.004f) continue              // entre deux coups : il traverse sans refrapper
                b.pierceCd = max(0f, b.pierceCd + FRAME_TICK)
            }
            var hit = false
            // copie : damageEnemy -> killEnemy peut retirer un ennemi (dards perçants qui
            // continuent d'itérer sinon -> ConcurrentModificationException / crash abeille).
            // (UNE copie par appel, réutilisée pour toutes les balles : les morts sont ignorés via hp <= 0)
            for (e in enemySnap) {
                if (e.hp <= 0) continue
                when (e.kind) {
                    Kind.DRONE, Kind.INTERCEPTOR -> {
                        // Hitbox élargie pour COÏNCIDER avec le sprite dessiné (le rayon seul était
                        // bien plus petit que le sprite -> impression d'invincibilité). Rectangle sur
                        // toute la largeur. Vulnérabilité d'entrée : touchable une fois assez visible
                        // (fraction réglable dans les options).
                        val hw = e.radius * 1.5f
                        if (abs(b.x - e.x) < hw + b.r && b.y > e.y - hw && b.y < e.y + hw + b.r) {
                            if (!hittable(e)) {
                                // pas encore « entré » (moins de 75 % visible) : la balle s'écrase sur son blindage si on
                                // en voit un bout, sinon (hors champ) elle passe ; les tirs perçants passent toujours
                                if (b.pierce || e.visFrac <= 0f) continue
                                deflect(b.x, b.y); hit = true; break
                            }
                            damageEnemy(e, b.dmg, b.x, b.y)
                            if (!b.pierce) { hit = true; break }
                        }
                    }
                    Kind.MINIBOSS -> {
                        // Hitbox RECTANGULAIRE calquee EXACTEMENT sur le sprite dessine (dw x dh) :
                        // un cercle debordait des mid-boss larges/courts -> tirs dans le vide.
                        val hw = e.radius * 1.1f                                   // = dw/2 (voir drawMiniBoss)
                        val img = e.spriteImg
                        val hh = if (img != null) hw * img.height / img.width else hw
                        // Invincibilite d'entree (meme option que la pietaille).
                        if (abs(b.x - e.x) < hw + b.r && abs(b.y - e.y) < hh + b.r) {
                            if (!hittable(e)) {
                                if (b.pierce || e.visFrac <= 0f) continue
                                deflect(b.x, b.y); hit = true; break
                            }
                            damageEnemy(e, b.dmg, b.x, b.y)
                            if (!b.pierce) { hit = true; break }
                        }
                    }
                    else -> {
                        if (hypot(b.x - e.x, b.y - e.y) < e.radius + b.r) {
                            if (!hittable(e)) {
                                if (b.pierce || e.visFrac <= 0f) continue
                                deflect(b.x, b.y); hit = true; break
                            }
                            damageEnemy(e, b.dmg, b.x, b.y)
                            if (!b.pierce) { hit = true; break }
                        }
                    }
                }
            }
            // obstacles (murs / bâtiments) : les balles les endommagent aussi
            if (!hit) for (o in obstacles.toList()) {
                if (kotlin.math.abs(b.x - o.x) < o.halfW + b.r && kotlin.math.abs(b.y - o.y) < o.halfH + b.r) {
                    damageObstacle(o, b.dmg)
                    if (!b.pierce) { hit = true; break }
                }
            }
            if (hit) it.remove()
        }
    }

    private fun enemyColor(e: Enemy): Color = when (e.kind) {
        Kind.DRONE -> theme.droneColor
        Kind.INTERCEPTOR -> theme.interColor
        else -> CRIM
    }

    private fun damageEnemy(e: Enemy, dmg: Int, hx: Float = e.x, hy: Float = e.y) {
        e.hp -= dmg
        e.hitFlash = 0.07f
        e.barHit = min(1f, e.barHit + 0.5f)     // un tir isolé fait frémir la barre, une rafale la blanchit franchement
        // joli impact : éclat-étoile blanc au point de contact + gerbe d'étincelles
        // dorées/blanches courtes qui repartent vers le bas (rebond de la balle)
        sparks.add(HitSpark(hx, hy))
        repeat(4) {
            val a = -PI.toFloat() / 2f + (Random.nextFloat() - 0.5f) * 2.4f
            val sp2 = (Random.nextFloat() * 0.35f + 0.25f) * h * 0.7f
            particles.add(Particle(hx, hy, cos(a) * sp2 * 0.4f, -sin(a) * sp2 * 0.35f,
                0.12f + Random.nextFloat() * 0.10f, 0.22f,
                if (Random.nextFloat() < 0.5f) Color.White else GOLD, u * 0.7f))
        }
        if (e.hp <= 0) killEnemy(e)
    }

    /** Explosion en couches (voir [ShmupFx.Boom]) ; [size] = diamètre visé, comme l'ancien sprite. */
    private fun spawnBurst(x: Float, y: Float, size: Float) {
        val big = size > u * 14f
        booms.add(ShmupFx.Boom(x, y, size * 0.40f, if (big) 0.85f else 0.55f, puffs = if (big) 10 else 6, sparks = if (big) 14 else 8))
    }

    private fun killEnemy(e: Enemy) {
        e.hp = 0
        val big = e.kind == Kind.BOSS || e.kind == Kind.MINIBOSS
        SoundEngine.playExplosion(big)
        // Explosion en sprite IA (remplace/complete le procedural). Taille selon l'ennemi.
        spawnBurst(e.x, e.y, e.radius * (if (big) 5.5f else 3.2f))
        if (big) {
            bigExplosion(e.x, e.y, if (e.trueLast) 1.9f else if (e.kind == Kind.BOSS) 1.6f else 1.1f)
            hitStop = if (e.trueLast) 0.18f else 0.12f
            flash = if (e.trueLast) 0.6f else 0.45f; flashCol = Color.White
            Haptics.heavy()
        } else {
            // « juice » : boule de feu + double anneau de choc + éclat + étincelles dorées
            spawnFireball(e.x, e.y, 22, e.radius * 0.6f)
            blasts.add(Blast(e.x, e.y, e.radius * 3.0f, Color.White, 0.22f, thick = 1.2f))
            blasts.add(Blast(e.x, e.y, e.radius * 4.8f, Color(0xFFFF8A3D), 0.42f, thick = 1.6f))
            sparks.add(HitSpark(e.x, e.y))
            spawnParticles(e.x, e.y, 10, GOLD, e.radius * 0.5f)
            if (!e.heavy) shake = max(shake, 5f)   // petit kick d'écran
        }
        // score + combo
        combo++
        comboTimer = 3f
        val newMult = min(8, 1 + combo / 5)
        if (newMult > mult && newMult >= 4 && mult < 4) { breakFlash = 0.6f; SoundEngine.playBreak() }
        mult = newMult
        val gain = e.score * mult
        score += gain
        texts.add(FloatText(e.x, e.y, "+$gain", 0.9f, if (mult >= 4) GOLD else CYAN_HOT))
        // Le mini-boss lâche TOUJOURS 1 power-up ; les autres sont distribués par le
        // directeur au fil du niveau (plus de drop aléatoire des ennemis normaux).
        if (e.kind == Kind.MINIBOSS) {
            powerups.add(PowerUp(e.x.coerceIn(u * 9f, w - u * 9f), e.y, h * 0.18f))
        }
        // pièces à récupérer
        val nCoins = when (e.kind) { Kind.BOSS -> 14; Kind.MINIBOSS -> 6; else -> Random.nextInt(1, 3) }
        repeat(nCoins) {
            coins.add(Coin(
                (e.x + (Random.nextFloat() - 0.5f) * e.radius).coerceIn(u * 6f, w - u * 6f),
                e.y + (Random.nextFloat() - 0.5f) * e.radius * 0.5f,
                h * (0.12f + Random.nextFloat() * 0.12f),
                (Random.nextFloat() - 0.5f) * h * 0.08f,
                randomCoinValue()
            ))
        }
        enemies.remove(e)
        if (e.squad != 0) squadKill(e)
        if (e.kind == Kind.BOSS) { boss = null; bossDeathPos = Offset(e.x, e.y); deadBoss = e }
        // Mort d'un mini-boss : on aspire toutes les PIÈCES (pas les power-ups), façon bombe.
        if (e.kind == Kind.MINIBOSS) {
            magnetCoins()
            // La référence « boss » ne doit pas survivre au mini-boss (sinon : HUD décalé comme s'il restait une barre
            // de vie, caméra biaisée vers un mort jusqu'à la fin du stage). En paire, elle passe au survivant.
            if (boss === e) boss = enemies.lastOrNull { it.kind == Kind.MINIBOSS && it.hp > 0 }
        }
    }

    /** Aspire toutes les pièces vers le vaisseau (les power-ups NON). */
    fun magnetCoins() { for (c in coins) c.magnet = true }

    /** Grosse explosion à une position (utilisé pour la mort du boss). */
    fun bigExplosionAt(x: Float, y: Float) {
        bigExplosion(x, y, 1.3f)
    }

    private fun updateEnemies(dt: Float) {
        // On itère sur une COPIE : un mini-boss/boss peut appeler des renforts (enemies.add) pendant
        // sa mise à jour, ce qui faisait planter l'itérateur (ConcurrentModificationException).
        val snapshot = ArrayList(enemies)
        val it = snapshot.iterator()
        while (it.hasNext()) {
            val e = it.next()
            if (!enemies.contains(e)) continue
            e.t += dt
            if (e.hitFlash > 0f) e.hitFlash = max(0f, e.hitFlash - dt)
            if (e.barHit > 0f) e.barHit = max(0f, e.barHit - dt * 5f)
            val hpFrac = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
            e.barLag = if (e.barLag > hpFrac) max(hpFrac, e.barLag - dt * 0.30f) else hpFrac
            // VERROU d'invincibilite d'entree : une fois assez visible, l'ennemi reste vulnerable
            // meme s'il repart vers un bord.
            // (un escadron sur trajectoire n'est vulnérable qu'après avoir parcouru un bout de sa courbe : on le voit arriver)
            // Seuil = option « ennemi vulnérable à » (75 % par défaut) en SURFACE visible, largeur de caméra comprise :
            // aucun vaisseau ne meurt avant qu'on en ait vu les trois quarts. Boss et mid-boss : vulnérables au plus
            // tard une fois arrivés à leur poste (un mid-boss agrandi par l'option taille ne tient pas à 75 % à l'écran).
            e.visFrac = visibleFrac(e)
            if (!e.vulnerable && (e.path == null || e.pathT > 0.09f) &&
                (e.visFrac >= com.goodbrainrot.app.Settings.enemyEntryVuln.floatValue.coerceIn(0f, 1f) ||
                 ((e.kind == Kind.BOSS || e.kind == Kind.MINIBOSS) && !e.entering))) e.vulnerable = true
            // escadrons : vol sur trajectoire, canonnière en poste, formation qui tient sa place
            if (e.path != null) { updatePathEnemy(e, dt); continue }
            if (e.gunship) { updateGunship(e, dt); continue }
            if (e.formation) {
                e.x = e.baseX + sin(stageElapsed * 1.1f) * u * 5f
                e.y = e.anchorY + sin(stageElapsed * 1.7f) * u * 1.5f
                e.tilt += (0f - e.tilt) * min(1f, dt * 6f)
                maybeFireAimed(e, dt, 3.4f, if (level >= 3 && mode != ShMode.EASY) 3 else 1)
                continue
            }
            if (e.side) {
                // ennemi entré par un côté (partie haute) : traverse en descendant un peu, tire
                e.entering = false
                e.x += e.vx * dt
                e.y += e.vy * dt + sin(e.t * 1.6f) * u * 2f * dt
                maybeFireAimed(e, dt, 2.6f, 1)
                if (e.x < -e.radius - u * 3f || e.x > w + e.radius + u * 3f || e.y > h + e.radius) enemies.remove(e)
                continue
            }
            if (e.cannon) {
                // gros canon : descend jusqu'à son ancrage puis reste fixe, tire droit vers le bas
                if (e.y < e.anchorY) e.y = min(e.anchorY, e.y + h * 0.12f * dt)
                else {
                    e.patCd -= dt * diffFire
                    if (e.patCd <= 0f) {
                        e.patCd = 1.4f + Random.nextFloat() * 0.6f
                        val sp = h * (diffBullet + 0.05f)
                        for (k in -1..1) eBullets.add(Bullet(e.x + k * u * 2f, e.y + u * 5f, 0f, sp, u * 1.9f, false, ORANGE))
                    }
                }
                continue
            }
            when (e.kind) {
                Kind.DRONE -> {
                    e.y += h * 0.20f * dt
                    e.x = e.baseX + sin(e.t * 2.2f + e.phase) * u * 10f
                    if (e.y > u * 8f) e.entering = false
                    maybeFireAimed(e, dt, 3.0f, 1)
                }
                Kind.INTERCEPTOR -> {
                    if (e.heavy) {
                        // lourd : descend lentement en oscillant à peine, tir lourd (3 balles)
                        e.y += h * 0.06f * dt
                        e.x = e.baseX + sin(e.t * 0.7f + e.phase) * u * 8f
                        if (e.y > u * 10f) e.entering = false
                        maybeFireAimed(e, dt, 2.0f, 3)
                    } else {
                        if (e.entering) {
                            e.y += h * 0.34f * dt
                            if (e.y > h * e.hoverFrac) { e.entering = false; e.vy = 0f; e.t = 0f }
                        } else {
                            e.x = e.baseX + sin(e.t * 1.6f + e.phase) * u * 16f
                            e.y += sin(e.t * 0.8f + e.phase) * u * 4f * dt
                        }
                        maybeFireAimed(e, dt, 2.4f, 1)
                    }
                }
                Kind.MINIBOSS -> updateMiniBoss(e, dt)
                Kind.BOSS -> updateBoss(e, dt)
            }
            if (e.y > h + e.radius + u * 2f && (e.kind == Kind.DRONE || e.heavy)) enemies.remove(e)
        }
    }

    private fun maybeFireAimed(e: Enemy, dt: Float, baseCd: Float, count: Int) {
        if (!e.canShoot) return                       // la majorité de l'essaim ne tire pas
        if (e.t < fireGrace) return                   // délai après apparition (laisse attaquer)
        // Vague B : un ennemi HORS CHAMP (caméra) ne tire pas — pas de balle surprise.
        if (e.x < camX - u * 4f || e.x > camX + viewW + u * 4f) { e.charge = 0f; return }
        // TÉLÉGRAPHE : l'anneau de charge se resserre (SH_AIM_TELEGRAPH) puis le tir part, visé à cet instant
        if (e.charge > 0f) {
            e.charge -= dt
            if (e.charge > 0f) return
            e.charge = 0f
            if (hypot(px - e.x, py - e.y) < h * SH_AIM_MIN_DIST) return   // trop près entre-temps : il renonce
        } else {
            e.fireCd -= dt * diffFire
            // garde-fou : sur un gros essaim, on ne noie pas l'écran de balles
            if (eBullets.size > 130) { if (e.fireCd <= 0f) e.fireCd = baseCd + Random.nextFloat(); return }
            if (e.fireCd <= 0f && e.y < h * 0.7f && e.y > 0f) {
                e.fireCd = baseCd + Random.nextFloat()
                // pas de tir visé à bout portant (impossible à esquiver) : il attend la salve suivante
                if (hypot(px - e.x, py - e.y) >= h * SH_AIM_MIN_DIST) e.charge = SH_AIM_TELEGRAPH
            }
            return
        }
        val ang = atan2(py - e.y, px - e.x)
        val sp = h * diffBullet
        if (count == 1) {
            eBullets.add(Bullet(e.x, e.y, cos(ang) * sp, sin(ang) * sp, u * 1.6f, false, PINK))
        } else {
            for (k in -1..1) {
                val a = ang + k * 0.22f
                eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.6f, false, PINK))
            }
        }
    }

    private fun updateMiniBoss(e: Enemy, dt: Float) {
        if (e.entering) {
            e.y += h * 0.18f * dt
            if (e.y >= h * 0.18f) { e.entering = false; e.t = 0f } // repart du centre, sans saut
            return
        }
        // renforts périodiques mais PEU nombreux (variété pendant le mini-boss)
        miniEscortCd -= dt
        if (miniEscortCd <= 0f) {
            miniEscortCd = 3.2f + Random.nextFloat() * 1.5f
            spawnEscort(if (Random.nextBoolean()) Kind.DRONE else Kind.INTERCEPTOR)
        }
        // Mouvement propre à l'archétype (variante unique). cx = centre (décalé pour les paires).
        val yBase = h * 0.18f
        val cx = w / 2f + e.xOff
        when (e.variant % 6) {
            0 -> e.x = cx + sin(e.t * 0.9f) * w * 0.32f                                   // balayage large
            1 -> e.x = cx + sin(e.t * 0.5f) * w * 0.20f                                   // lent et posé
            2 -> e.x = cx + sin(e.t * 0.6f) * w * 0.10f                                   // quasi centré
            3 -> { e.x = cx + sin(e.t * 1.25f) * w * 0.30f; e.y = yBase + sin(e.t * 2.5f) * h * 0.045f } // en 8
            4 -> { e.x = cx + sin(e.t * 1.1f) * w * 0.26f; e.y = yBase + (0.5f + 0.5f * sin(e.t * 0.8f)) * h * 0.06f } // plongeur
            else -> e.x = cx + sin(e.t * 0.75f) * w * 0.34f                               // ample
        }
        val col = miniBossBulletOf(e.variant)
        e.patCd -= dt * diffFire
        if (e.patCd <= 0f) {
            val warm = when (e.volley) { 0 -> 0.6f; 1 -> 0.8f; else -> 1f }
            val sp = h * (diffBullet + 0.05f) * warm
            // Motif de tir propre à l'archétype
            when (e.variant % 6) {
                0 -> { e.patCd = 1.05f; fireAimed(e, if (e.volley == 0) 2 else 4, 0.19f, sp, col) }   // éventail visé
                1 -> { e.patCd = 1.5f;  fireWall(e, sp, col) }                                        // mur à trou
                2 -> { e.patCd = 0.9f;  fireRing(e, if (e.volley == 0) 8 else 14, sp * 0.82f, col, spin = e.t) } // anneau tournant
                3 -> { e.patCd = 0.26f; fireSpiral(e, 2, sp, col) }                                   // spirale continue
                4 -> { e.patCd = 0.8f;  fireAimed(e, 5, 0.12f, sp * 1.1f, col) }                      // rafale serrée
                else -> { e.patCd = 1.0f; fireAimed(e, 3, 0.22f, sp, col)
                    if (e.volley % 3 == 2) fireVortex(e, sp, Color(0xFF9A5CFF)) } // mixte + tourbillon
            }
            e.volley++
        }
    }

    // --- Motifs de tir de boss réutilisables ---
    private fun fireRing(e: Enemy, n: Int, sp: Float, color: Color, spin: Float = 0f) {
        for (i in 0 until n) {
            val a = (i.toFloat() / n) * 2f * Math.PI.toFloat() + spin
            eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.6f, false, color))
        }
    }
    private fun fireSpiral(e: Enemy, arms: Int, sp: Float, color: Color) {
        val base = e.t * 4.5f
        for (k in 0 until arms) {
            val a = base + k * (2f * Math.PI.toFloat() / arms)
            eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.5f, false, color))
        }
    }
    private fun fireAimed(e: Enemy, count: Int, spread: Float, sp: Float, color: Color) {
        val ang = atan2(py - e.y, px - e.x)
        val half = count / 2
        for (k in -half..half) {
            val a = ang + k * spread
            eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.7f, false, color))
        }
    }
    /** Projectile « trou noir / tourbillon » : gros, lent, visé — un boss et un mid-boss l'utilisent. */
    private fun fireVortex(e: Enemy, sp: Float, color: Color) {
        val ang = atan2(py - e.y, px - e.x)
        eBullets.add(Bullet(e.x, e.y, cos(ang) * sp * 0.55f, sin(ang) * sp * 0.55f,
            u * 4.2f, false, color, dmg = 1, vortex = true))
    }
    /** Salve de « dents de serpent » (crochets), visée vers le joueur — boss du niveau 2. */
    private fun fireFangs(e: Enemy, count: Int, spread: Float, sp: Float, color: Color) {
        val ang = atan2(py - e.y, px - e.x)
        val half = count / 2
        for (k in -half..half) {
            val a = ang + k * spread
            eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 2.3f, false, color, dmg = 1, fang = true))
        }
    }
    /** Mur de balles descendant avec un trou à esquiver, aligné sur le joueur. */
    private fun fireWall(e: Enemy, sp: Float, color: Color) {
        val cols = 12
        val gap = ((px / w) * cols).toInt().coerceIn(1, cols - 3)
        for (c in 0 until cols) {
            if (c == gap || c == gap + 1) continue
            val bx = w * (c + 0.5f) / cols
            eBullets.add(Bullet(bx, e.y + u * 4f, 0f, sp * 0.85f, u * 1.6f, false, color))
        }
    }

    /** Anneau « fleur » : la vitesse ondule autour de l'anneau, les balles dessinent des pétales qui s'ouvrent. */
    private fun fireFlower(e: Enemy, n: Int, petals: Int, sp: Float, color: Color, spin: Float = 0f) {
        for (i in 0 until n) {
            val a = (i.toFloat() / n) * 6.2832f + spin
            val v = sp * (0.72f + 0.28f * cos((a - spin) * petals))
            eBullets.add(Bullet(e.x, e.y, cos(a) * v, sin(a) * v, u * 1.5f, false, color))
        }
    }
    /** Anneau à PORTE : un secteur vide par où se faufiler. `shift` = 0 : la porte s'ouvre sur le joueur (il suffit de
     *  ne pas paniquer) ; sinon elle est décalée de `shift` radians vers le centre de l'écran : il faut aller la chercher. */
    private fun fireGateRing(e: Enemy, n: Int, sp: Float, color: Color, gate: Float, shift: Float = 0f) {
        val to = atan2(py - e.y, px - e.x) + (if (px < w / 2f) -shift else shift)
        for (i in 0 until n) {
            val a = (i.toFloat() / n) * 6.2832f
            var d = a - to
            while (d > 3.1416f) d -= 6.2832f
            while (d < -3.1416f) d += 6.2832f
            if (kotlin.math.abs(d) < gate) continue
            eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.6f, false, color))
        }
    }
    /** Essuie-glace : un petit éventail dont l'axe balaie de gauche à droite (phase = où en est le balayage). */
    private fun fireSweep(e: Enemy, count: Int, spread: Float, sp: Float, color: Color, phase: Float, amp: Float) {
        val c = 1.5708f + sin(phase) * amp
        for (k in 0 until count) {
            val a = c + (k - (count - 1) / 2f) * spread
            eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.6f, false, color))
        }
    }
    /** Double hélice : deux spirales de couleurs différentes qui tournent en sens inverse. */
    private fun fireHelix(e: Enemy, arms: Int, sp: Float, c1: Color, c2: Color) {
        val base = e.atkT * 2.6f
        for (k in 0 until arms) {
            val a = base + k * (6.2832f / arms)
            eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.5f, false, c1))
            val b = -base + k * (6.2832f / arms) + 3.1416f / arms
            eBullets.add(Bullet(e.x, e.y, cos(b) * sp, sin(b) * sp, u * 1.5f, false, c2))
        }
    }
    /** Couloirs de pluie : des filets verticaux tombent du haut en laissant des couloirs libres (décalés par `shift`). */
    private fun fireLanes(sp: Float, color: Color, shift: Int) {
        val cols = 6
        for (c in 0 until cols) {
            if ((c + shift) % 3 == 0) continue
            eBullets.add(Bullet(w * (c + 0.5f) / cols, h * 0.10f, 0f, sp * 0.8f, u * 1.5f, false, color))
        }
    }

    private fun updateBoss(e: Enemy, dt: Float) {
        if (e.entering) {
            e.y += h * 0.12f * dt
            if (e.y >= h * 0.17f) { e.entering = false; e.t = 0f } // repart du centre, sans saut
            return
        }
        val frac = e.hp.toFloat() / e.maxHp
        // Vague C : transition de phase (intact -> abîmé -> monstrueux) bien marquée :
        // gros flash + secousse + purge des balles (respiration), puis le boss s'énerve.
        val phaseNow = when { frac > 0.66f -> 0; frac > 0.33f -> 1; else -> 2 }
        if (phaseNow > e.phaseSeen) {
            e.phaseSeen = phaseNow
            shake = max(shake, 16f)
            flash = max(flash, 0.5f); flashCol = if (phaseNow == 2) PHASE_RED else ORANGE
            spawnFireball(e.x, e.y, 26, u * 22f)
            blasts.add(Blast(e.x, e.y, u * 30f, if (phaseNow == 2) PHASE_RED else ORANGE, 0.6f, thick = 1.8f))
            SoundEngine.playExplosion(true)
            eBullets.clear()                     // l'écran se vide : lisible + gratifiant
            e.patCd = max(e.patCd, 1.0f)         // petite pause avant la phase suivante
        }
        // le boss balaie plus vite à chaque phase
        e.x = w / 2f + sin(e.t * (0.5f + e.phaseSeen * 0.18f)) * w * 0.26f
        val rage = frac < 0.4f
        // ROTATION D'ATTAQUES : une attaque dure quelques secondes, puis respiration + anneau d'annonce, puis la suivante.
        // (la 3e attaque n'apparaît qu'une fois le boss abîmé ; le boss final caché garde son tir « tout à la fois »)
        if (!e.trueLast) {
            e.atkT += dt
            if (e.atkT > (if (level == 1) 5.5f else 4.6f)) {
                e.atk = (e.atk + 1) % (if (e.phaseSeen >= 1) 3 else 2)
                e.atkT = 0f; e.atkCycle++
                e.patCd = max(e.patCd, 1.0f)
                blasts.add(Blast(e.x, e.y, u * 18f, Color.White, 0.45f, thick = 1.2f))
                blasts.add(Blast(e.x, e.y, u * 11f, GOLD, 0.35f))
            }
        }
        e.patCd -= dt * diffFire
        if (e.patCd > 0f) return
        if (eBullets.size > 420) { e.patCd = 0.25f; return } // garde-fou anti-surcharge
        // Montée en puissance : les 2 premières salves sont nettement adoucies
        // (balles plus lentes et moins nombreuses) → le boss « s'échauffe ».
        val warm = when (e.volley) { 0 -> 0.55f; 1 -> 0.78f; else -> 1f }
        fun wn(n: Int) = max(4, (n * warm).toInt())
        val sp = h * (diffBullet + 0.04f) * warm

        if (e.trueLast) { // boss final caché : tout à la fois
            e.patCd = if (rage) 0.55f else 0.8f
            fireRing(e, wn(if (rage) 30 else 22), sp, GOLD, spin = e.t)
            fireSpiral(e, 4, sp * 1.1f, CYAN_HOT)
            fireAimed(e, 3, 0.12f, sp * 1.15f, Color(0xFFFF3B3B))
            e.volley++
            return
        }

        // Chaque boss garde son attaque « signature » (0) et en enchaîne deux autres.
        val dir = if (e.atkCycle % 2 == 0) 1f else -1f
        when (level) {
            1 -> when (e.atk) { // 1er boss = apprentissage : tout est lent et espacé
                0 -> { e.patCd = if (rage) 1.0f else 1.4f      // salves visées
                    fireAimed(e, 3, 0.24f, sp * 0.9f, PINK)
                    if (rage) fireRing(e, wn(10), sp * 0.8f, CRIM) }
                1 -> { e.patCd = if (rage) 0.24f else 0.30f    // essuie-glace : on se glisse derrière le balayage
                    fireSweep(e, 2, 0.20f, sp * 0.8f, PINK, e.atkT * 1.5f * dir, 0.75f) }
                else -> { e.patCd = if (rage) 1.3f else 1.6f   // anneau à porte : passer par l'ouverture
                    fireGateRing(e, wn(16), sp * 0.7f, CRIM, 0.55f) }
            }
            2 -> when (e.atk) { // serpent toxique
                0 -> { e.patCd = if (e.volley < 2) 0.55f else if (rage) 0.16f else 0.24f   // spirale + crochets
                    fireSpiral(e, if (rage) 4 else 3, sp, E_GRN)
                    if (e.volley % 3 == 0) fireFangs(e, if (rage) 5 else 3, 0.16f, sp * 1.15f, Color(0xFFEAF3B0)) }
                1 -> { e.patCd = if (rage) 0.17f else 0.22f    // double hélice (deux serpents qui se croisent)
                    fireHelix(e, 2, sp * 0.85f, E_GRN, Color(0xFFEAF3B0)) }
                else -> { e.patCd = if (rage) 0.55f else 0.7f  // morsures en rafale + fleur de venin
                    fireFangs(e, 5, 0.15f, sp * 1.15f, Color(0xFFEAF3B0))
                    if (e.volley % 3 == 1) fireFlower(e, wn(16), 4, sp * 0.8f, E_GRN, e.t) }
            }
            3 -> when (e.atk) { // glace
                0 -> { e.patCd = if (rage) 0.9f else 1.3f      // murs troués
                    fireWall(e, sp * 0.9f, E_ICE)
                    if (rage) fireAimed(e, 3, 0.10f, sp, E_ICEW) }
                1 -> { e.patCd = if (rage) 0.20f else 0.26f    // stalactites : couloirs de pluie, qui changent à chaque fois
                    fireLanes(sp, E_ICEW, e.atkCycle) }
                else -> { e.patCd = if (rage) 0.8f else 1.05f  // flocons à six branches
                    fireFlower(e, wn(24), 6, sp * 0.85f, E_ICE, e.t * dir)
                    if (rage && e.volley % 2 == 0) fireAimed(e, 3, 0.10f, sp, E_ICEW) }
            }
            4 -> when (e.atk) { // lave
                0 -> { e.patCd = if (rage) 0.5f else 0.8f      // larges rafales + tourbillon
                    fireAimed(e, wn(7), 0.13f, sp * 1.1f, E_LAVA)
                    if (e.volley % 4 == 1) fireVortex(e, sp, Color(0xFF9A5CFF)) }
                1 -> { e.patCd = if (rage) 0.17f else 0.21f    // deux coulées qui se croisent
                    fireSweep(e, 1, 0f, sp * 0.95f, E_LAVA, e.atkT * 1.9f, 0.85f)
                    fireSweep(e, 1, 0f, sp * 0.95f, ORANGE, e.atkT * 1.9f + 3.1416f, 0.85f) }
                else -> { e.patCd = if (rage) 0.65f else 0.85f // éruption : anneaux à porte + tourbillon
                    fireGateRing(e, wn(22), sp * 0.85f, E_LAVA, 0.42f, shift = 0.26f)
                    if (e.volley % 4 == 1) fireVortex(e, sp, Color(0xFF9A5CFF)) }
            }
            else -> when (e.atk) { // niveau 5
                0 -> { e.patCd = if (rage) 0.55f else 0.85f    // anneaux tournants + visé
                    fireRing(e, wn(if (rage) 26 else 18), sp, E_VIO, spin = e.t * 1.5f)
                    fireAimed(e, 3, 0.12f, sp * 1.1f, E_MAG) }
                1 -> { e.patCd = if (rage) 0.15f else 0.19f    // triple hélice + tourbillons
                    fireHelix(e, 3, sp * 0.9f, E_VIO, E_MAG)
                    if (e.volley % 9 == 4) fireVortex(e, sp, Color(0xFF9A5CFF)) }
                else -> { e.patCd = if (rage) 0.75f else 0.95f // fleurs + murs troués
                    fireFlower(e, wn(if (rage) 26 else 20), 5, sp * 0.9f, E_MAG, e.t * dir)
                    if (e.volley % 3 == 2) fireWall(e, sp * 0.8f, E_VIO) }
            }
        }
        e.volley++
        // Phase critique (3e phase, < 25 % PV) : cadence accrue + anneau de rage supplémentaire.
        // Pas au niveau 1 (boss d'apprentissage) : il saturait l'écran, injouable.
        if (frac < 0.25f && level >= 2) {
            if (e.patCd >= 0.45f) { e.patCd *= 0.75f; fireRing(e, 9, sp * 0.8f, PHASE_RED, spin = -e.t) }
            else if (e.volley % 5 == 0) fireRing(e, 9, sp * 0.8f, PHASE_RED, spin = -e.t)
        }
    }

    private fun updateEnemyBullets(dt: Float) {
        var hit = false
        // PLAFOND DE VITESSE (voir SH_EBULLET_MAX) : appliqué ici, point de passage unique de TOUTES les balles ennemies
        // (piétaille, canons, canonnières, mid-boss, boss, et toute balle qui accélérerait), avant de les déplacer.
        val vMax = h * SH_EBULLET_MAX
        val vMax2 = vMax * vMax
        val it = eBullets.iterator()
        while (it.hasNext()) {
            val b = it.next()
            val s2 = b.vx * b.vx + b.vy * b.vy
            if (s2 > vMax2) { val k = vMax / kotlin.math.sqrt(s2); b.vx *= k; b.vy *= k }
            b.x += b.vx * dt; b.y += b.vy * dt
            if (b.y > h + u * 4f || b.y < -u * 6f || b.x < -u * 6f || b.x > w + u * 6f) { it.remove(); continue }
            if (invuln <= 0f && !hit && hypot(b.x - px, b.y - py) < b.r + u * 2.4f) {
                it.remove()
                hit = true // on gère l'impact APRÈS la boucle (playerHit modifie eBullets)
            }
        }
        if (hit) playerHit()
    }

    private fun updatePowerups(dt: Float) {
        val it = powerups.iterator()
        while (it.hasNext()) {
            val p = it.next()
            if (p.magnet) {
                val a = atan2(py - p.y, px - p.x)
                val sp = h * 1.5f
                p.x += cos(a) * sp * dt
                p.y += sin(a) * sp * dt
            } else if (p.blackhole) {
                // Le tourbillon REBONDIT sur les 4 bords (façon DVD) au lieu de tomber.
                p.x += p.vx * dt; p.y += p.vy * dt
                if (p.x < u * 4f) { p.x = u * 4f; p.vx = kotlin.math.abs(p.vx) }
                if (p.x > w - u * 4f) { p.x = w - u * 4f; p.vx = -kotlin.math.abs(p.vx) }
                if (p.y < u * 4f) { p.y = u * 4f; p.vy = kotlin.math.abs(p.vy) }
                if (p.y > h - u * 4f) { p.y = h - u * 4f; p.vy = -kotlin.math.abs(p.vy) }
            } else {
                p.y += p.vy * dt
            }
            if (!p.blackhole && p.y > h + u * 3f) { it.remove(); continue }
            val grab = (if (p.giant) u * 6f else u * 5f) * (if (giantT > 0f) 3f else 1f)
            if (hypot(p.x - px, p.y - py) < grab) {
                it.remove()
                when {
                    p.giant -> activateGiant()
                    p.blackhole -> activateBlackhole()
                    p.mega -> {
                        power = 8
                        SoundEngine.playPowerUp(); SoundEngine.playBreak()
                        texts.add(FloatText(px, py - u * 6f, "MAX POWER!", 1.3f, GOLD))
                        flash = 0.5f; flashCol = GOLD
                    }
                    else -> {
                        power = min(8, power + 1)
                        SoundEngine.playPowerUp()
                        texts.add(FloatText(px, py - u * 6f, "POWER UP!", 1.1f, GREEN, powerup = true))
                    }
                }
            }
        }
    }

    /** Item géant : le vaisseau triple de taille, devient invincible et tire des rayons (2 s). */
    private fun activateGiant() {
        giantT = 3.5f                       // 1,5 s de plus qu'avant
        giantRayCd = 0f
        invuln = max(invuln, 3.5f)
        SoundEngine.playPowerUp(); SoundEngine.playBreak()
        texts.add(FloatText(px, py - u * 7f, "GIANT!", 1.4f, CYAN_HOT))
        flash = 0.5f; flashCol = CYAN
        shake = max(shake, 18f)
    }

    /** Rayons + invincibilité pendant que l'item géant est actif (80 % de la largeur d'écran). */
    private fun updateGiant(dt: Float) {
        if (giantT <= 0f) return
        giantT = max(0f, giantT - dt)
        invuln = max(invuln, 0.12f)          // reste invincible tant que le mode est actif
        val bandHalf = w * 0.40f              // rayons couvrant 80 % de l'écran
        // efface les balles ennemies dans la bande
        eBullets.removeAll { abs(it.x - px) < bandHalf }
        giantRayCd -= dt
        if (giantRayCd <= 0f) {
            giantRayCd = 0.07f
            for (e in enemies.toList()) if (e.hp > 0 && hittable(e) && abs(e.x - px) < bandHalf) damageEnemy(e, 3, e.x, e.y)
            for (o in obstacles.toList()) if (abs(o.x - px) < bandHalf) damageObstacle(o, 3)
        }
    }

    /** Item trou noir : aspire toutes les pièces + power-ups et donne un bonus de points. */
    private fun activateBlackhole() {
        for (c in coins) c.magnet = true
        for (p in powerups) p.magnet = true
        magnetAllItems()
        blackholeT = 0.9f
        score += 800
        SoundEngine.playBreak()
        texts.add(FloatText(px, py - u * 7f, "+800", 1.3f, GOLD))
        shake = max(shake, 14f)
    }

    /** Lâche l'item géant (un par stage, tombe du haut au centre). */
    fun dropGiant() {
        if (giantSpawned) return
        giantSpawned = true
        powerups.add(PowerUp(w / 2f, -u * 4f, h * 0.15f).also { it.giant = true })
    }

    /** Lâche un item trou noir (tombe du haut, position aléatoire). */
    fun dropBlackhole() {
        val x = (u * 9f + Random.nextFloat() * (w - u * 18f)).coerceIn(u * 9f, w - u * 9f)
        powerups.add(PowerUp(x, u * 8f, h * 0.22f).also {
            it.blackhole = true
            it.vx = (if (Random.nextBoolean()) 1f else -1f) * h * 0.20f   // rebondit en diagonale
        })
    }

    /** Ramasse une pièce : compteur, score, son, texte flottant + suivi par type (récap). */
    private fun collectCoin(c: Coin) {
        // Valeur réglable dans le menu configuration (multiplicateur des trésors).
        val gain = (c.value * com.goodbrainrot.app.Settings.shmupTreasureMult.floatValue).roundToInt().coerceAtLeast(1)
        coinCount += gain
        coinsByValue[c.value] = (coinsByValue[c.value] ?: 0) + 1
        score += gain
        SoundEngine.playCoin(coinTier(c.value))
        texts.add(FloatText(c.x, c.y - u * 2f, "$gain$", 0.9f, coinColor(c.value), coin = true))
    }

    private fun updateCoins(dt: Float) {
        val it = coins.iterator()
        while (it.hasNext()) {
            val c = it.next()
            c.t += dt
            if (c.magnet) {
                // aspirée vers le vaisseau (bombe) : fonce droit sur le joueur
                val a = atan2(py - c.y, px - c.x)
                val sp = h * 1.6f
                c.x += cos(a) * sp * dt
                c.y += sin(a) * sp * dt
            } else {
                c.x = (c.x + c.vx * dt).coerceIn(u * 6f, w - u * 6f)
                c.y += c.vy * dt
            }
            if (c.y > h + u * 3f) { it.remove(); continue }
            // Zone de ramassage AGRANDIE quand le vaisseau est géant (×3, cohérent avec sa taille).
            if (hypot(c.x - px, c.y - py) < u * 6f * (if (giantT > 0f) 3f else 1f)) {
                it.remove()
                collectCoin(c)
            }
        }
    }

    private fun playerHit() {
        SoundEngine.playPlayerHit()
        Haptics.hit()                   // vibration DISTINCTE (double coup) = « touché »
        perfect = false                 // dégât encaissé → run plus « parfait » (bloque le niveau caché)
        stageHitless = false            // ce stage n'est plus « PERFECT »
        shake = max(shake, 26f)         // l'écran tremble quand on est touché
        spawnParticles(px, py, 30, CYAN, u * 0.7f)
        shake = 26f
        hitStop = 0.10f
        flash = 0.5f; flashCol = Color(0xFFFF3B3B)
        invuln = 1.6f
        combo = 0; mult = 1; comboTimer = 0f
        // nettoie les balles proches (répit)
        eBullets.removeAll { hypot(it.x - px, it.y - py) < u * 26f }
        if (mode.scored) {
            lives--
            if (lives <= 0) gameOver = true
        }
    }

    private fun spawnParticles(x: Float, y: Float, count: Int, color: Color, spread: Float) {
        repeat(count) {
            val a = Random.nextFloat() * 2f * Math.PI.toFloat()
            val sp = (Random.nextFloat() * 0.5f + 0.2f) * h * 0.6f
            particles.add(Particle(x, y, cos(a) * sp, sin(a) * sp,
                Random.nextFloat() * 0.4f + 0.3f, 0.7f,
                if (Random.nextFloat() < 0.4f) GOLD else color,
                (Random.nextFloat() * 1.4f + 0.8f) * spread + u))
        }
    }

    /** Explosion « boule de feu » (blanc → jaune → orange → rouge) façon CAVE. */
    private fun spawnFireball(x: Float, y: Float, count: Int, spread: Float) {
        repeat(count) {
            val a = Random.nextFloat() * 2f * Math.PI.toFloat()
            val sp = (Random.nextFloat() * 0.6f + 0.12f) * h * 0.55f
            particles.add(Particle(x, y, cos(a) * sp, sin(a) * sp,
                Random.nextFloat() * 0.45f + 0.3f, 0.78f,
                FIRE_COLORS[Random.nextInt(FIRE_COLORS.size)],
                (Random.nextFloat() * 1.8f + 1.0f) * spread + u))
        }
    }

    /**
     * Grosse explosion spectaculaire (boss / vaisseau) : flash blanc, anneaux de choc,
     * boule de feu dense, éclats brûlants qui fusent, débris avec gravité, fumée qui monte.
     * [scale] ~1 = mini-boss, ~1.6 = boss, ~2 = boss final.
     */
    fun bigExplosion(x: Float, y: Float, scale: Float) {
        val base = u * 3.5f * scale
        // boule de feu principale, puis explosions secondaires en chaîne tout autour
        booms.add(ShmupFx.Boom(x, y, base * 2.2f, 1.05f, puffs = 16, sparks = 18, heart = 0.6f, spread = 0.85f))
        repeat((5 * scale).toInt()) { k ->
            val a = Random.nextFloat() * 2f * PI.toFloat()
            val d = base * (0.8f + Random.nextFloat() * 1.9f)
            booms.add(ShmupFx.Boom(x + cos(a) * d, y + sin(a) * d, base * (0.7f + Random.nextFloat() * 0.8f),
                0.6f, delay = 0.08f + k * 0.09f, puffs = 6, sparks = 6))
        }
        // flash + anneaux de choc (blanc rapide, puis orange plus large)
        blasts.add(Blast(x, y, base * 3.6f, Color.White, 0.32f, thick = 0.9f))
        blasts.add(Blast(x, y, base * 5.4f, Color(0xFFFF8A3D), 0.55f, thick = 1.5f))
        blasts.add(Blast(x, y, base * 7.2f, Color(0xFFFF3B2A), 0.75f, thick = 1.0f))
        // cœur de feu dense
        spawnFireball(x, y, (34 * scale).toInt(), u * 1.2f * scale)
        // éclats brûlants qui fusent loin
        repeat((22 * scale).toInt()) {
            val a = Random.nextFloat() * 2f * Math.PI.toFloat()
            val sp = (Random.nextFloat() * 0.6f + 0.5f) * h * 0.9f
            particles.add(Particle(x, y, cos(a) * sp, sin(a) * sp,
                0.3f + Random.nextFloat() * 0.4f, 0.7f,
                if (Random.nextFloat() < 0.4f) Color.White else GOLD, u * (0.7f + Random.nextFloat())))
        }
        // débris sombres avec gravité
        repeat((10 * scale).toInt()) {
            val a = -PI.toFloat() / 2f + (Random.nextFloat() - 0.5f) * 3f
            val sp = (Random.nextFloat() * 0.5f + 0.4f) * h * 0.7f
            particles.add(Particle(x, y, cos(a) * sp, sin(a) * sp,
                0.7f + Random.nextFloat() * 0.5f, 1.2f,
                Color(0xFF2A1310), u * (1.4f + Random.nextFloat() * 1.6f) * scale))
        }
        // fumée qui monte lentement (gris, longue vie)
        repeat((8 * scale).toInt()) {
            particles.add(Particle(
                x + (Random.nextFloat() - 0.5f) * base * 2f,
                y + (Random.nextFloat() - 0.5f) * base,
                (Random.nextFloat() - 0.5f) * h * 0.08f, -h * (0.05f + Random.nextFloat() * 0.05f),
                1.0f + Random.nextFloat() * 0.8f, 1.8f,
                Color(0x66403A44), u * (3f + Random.nextFloat() * 3f) * scale))
        }
        shake = max(shake, 28f * scale)
    }

    /** Le vaisseau du joueur explose (game over) puis disparaît. */
    fun explodePlayer() {
        if (playerDead) return
        playerDead = true
        bigExplosion(px, py, 1.5f)
        SoundEngine.playExplosion(true)
        flash = 0.7f; flashCol = Color.White
        shake = 40f
        Haptics.heavy()
    }

    // --- spawns (appelés par le directeur) ---
    fun spawnLine(kind: Kind, count: Int) {
        val hp = (if (kind == Kind.INTERCEPTOR) 3 else 2)
        val score = if (kind == Kind.INTERCEPTOR) 150 else 100
        val r = u * 3.6f
        for (i in 0 until count) {
            val x = w * (i + 1f) / (count + 1f)
            val e = Enemy(x, -u * (6f + Random.nextFloat() * 10f),
                eHp(hp), eHp(hp), kind, score, r)
            e.baseX = x
            tagEnemy(e); enemies.add(e)
        }
    }

    /**
     * Gros essaim : [count] petits ennemis (jusqu'à ~100) répartis en grille au-dessus
     * de l'écran, qui déferlent en cascade. Satisfaisant à pulvériser.
     */
    fun spawnSwarm(kind: Kind, count: Int) {
        val hp = if (kind == Kind.INTERCEPTOR) 3 else 2
        val score = if (kind == Kind.INTERCEPTOR) 150 else 100
        val r = u * 3.6f
        val cols = when { count <= 10 -> count.coerceAtLeast(1); count <= 40 -> 8; else -> 10 }
        val spacing = w / (cols + 1f)
        val rowGap = u * 9.5f                       // plus d'écart vertical -> arrivée plus étalée
        val hpv = eHp(hp)
        for (i in 0 until count) {
            val col = i % cols
            val row = i / cols
            val jx = (Random.nextFloat() - 0.5f) * spacing * 0.45f
            val x = (spacing * (col + 1f) + jx).coerceIn(u * 5f, w - u * 5f)
            val y = -u * 8f - row * rowGap - Random.nextFloat() * u * 3f
            val e = Enemy(x, y, hpv, hpv, kind, score, r)
            e.baseX = x
            e.canShoot = Random.nextFloat() < swarmShootFrac   // seule une fraction tire
            tagEnemy(e); enemies.add(e)
        }
    }

    /** Essaim MIXTE (drones + intercepteurs mélangés) : plus de diversité visuelle. */
    fun spawnMixedSwarm(count: Int) {
        val cols = when { count <= 10 -> count.coerceAtLeast(1); count <= 40 -> 8; else -> 10 }
        val spacing = w / (cols + 1f)
        val rowGap = u * 9.5f
        for (i in 0 until count) {
            val kind = if (Random.nextFloat() < 0.68f) Kind.DRONE else Kind.INTERCEPTOR
            val hpv = gruntHp(kind)
            val score = if (kind == Kind.INTERCEPTOR) 150 else 100
            val col = i % cols; val row = i / cols
            val jx = (Random.nextFloat() - 0.5f) * spacing * 0.45f
            val x = (spacing * (col + 1f) + jx).coerceIn(u * 5f, w - u * 5f)
            val y = -u * 8f - row * rowGap - Random.nextFloat() * u * 3f
            val e = Enemy(x, y, hpv, hpv, kind, score, u * 3.6f)
            e.baseX = x
            e.canShoot = Random.nextFloat() < swarmShootFrac
            tagEnemy(e); enemies.add(e)
        }
    }

    /** Formation en V/arc : la pointe (centre) entre en premier. */
    fun spawnArc(kind: Kind, count: Int) {
        val hp = gruntHp(kind)
        val score = if (kind == Kind.INTERCEPTOR) 150 else 100
        for (i in 0 until count) {
            val frac = if (count <= 1) 0.5f else i.toFloat() / (count - 1)
            val x = w * (0.12f + 0.76f * frac)
            val dip = sin(frac * Math.PI.toFloat())          // 0 aux bords, 1 au centre
            val y = -u * 8f - (1f - dip) * u * 18f            // le centre plonge en premier (V)
            val e = Enemy(x, y, hp, hp, kind, score, u * 3.6f)
            e.baseX = x
            e.canShoot = Random.nextFloat() < swarmShootFrac
            tagEnemy(e); enemies.add(e)
        }
    }

    /** Nombre d'ennemis « piétaille » encore à l'écran (pour rythmer les vagues). */
    fun gruntCount(): Int = enemies.count { it.kind == Kind.DRONE || it.kind == Kind.INTERCEPTOR }

    /** Ennemis LOURDS : peu nombreux, gros, beaucoup de PV, descendent lentement en tirant. */
    fun spawnHeavies(count: Int) {
        val r = u * 6.5f
        val hp = eHp(16)
        for (i in 0 until count.coerceAtMost(4)) {
            val x = w * (i + 1f) / (count + 1f)
            val e = Enemy(x, -u * (10f + i * 9f), hp, hp, Kind.INTERCEPTOR, 600, r)
            e.baseX = x; e.heavy = true; e.canShoot = true
            tagEnemy(e); enemies.add(e)
        }
    }

    /** Gros canons FIXES qui descendent puis se figent en haut et tirent tout droit vers le bas. */
    fun spawnCannons(count: Int) {
        val hp = eHp(14)
        val n = count.coerceIn(1, 3)
        for (i in 0 until n) {
            val x = w * (i + 1f) / (n + 1f)
            val e = Enemy(x, -u * 8f, hp, hp, Kind.INTERCEPTOR, 500, u * 7f)
            e.baseX = x; e.cannon = true; e.canShoot = true
            e.anchorY = h * (0.12f + Random.nextFloat() * 0.14f)
            e.patCd = 1f + Random.nextFloat()
            if (cannonSprites.isNotEmpty()) e.spriteImg = cannonSprites.random()
            enemies.add(e)
        }
    }

    /** Petit groupe d'ennemis qui entrent par les CÔTÉS (moitié haute de l'écran).
     *  Vague B : monde élargi -> bande un peu plus profonde et jusqu'à 6 ennemis. */
    fun spawnFromSides(count: Int) {
        val hp = eHp(2)
        for (i in 0 until count.coerceAtMost(6)) {
            val fromLeft = Random.nextBoolean()
            val y = h * (0.06f + Random.nextFloat() * 0.32f)
            val x = if (fromLeft) -u * 6f else w + u * 6f
            val e = Enemy(x, y, hp, hp, Kind.INTERCEPTOR, 120, u * 3.6f)
            e.baseX = x
            e.side = true
            e.vx = if (fromLeft) h * 0.10f else -h * 0.10f
            e.vy = h * 0.03f
            e.canShoot = Random.nextFloat() < 0.5f
            tagEnemy(e); enemies.add(e)
        }
    }

    // -----------------------------------------------------------------------
    // ESCADRONS : files d'ennemis sur trajectoire, formations, canonnières
    // -----------------------------------------------------------------------
    private val squads = HashMap<Int, ShSquad>()
    private var squadSeq = 0
    private val tmpPos = FloatArray(2)

    /** Courbe lisse (Catmull-Rom) passant par les points de [p] ; [t] de 0 à 1. */
    private fun pathPos(p: FloatArray, t: Float, out: FloatArray) {
        val n = p.size / 2
        val f = t.coerceIn(0f, 1f) * (n - 1); val i = min(f.toInt(), n - 2); val s = f - i
        val s2 = s * s; val s3 = s2 * s
        for (c in 0..1) {
            val a = p[2 * (i - 1).coerceAtLeast(0) + c]; val b = p[2 * i + c]
            val d = p[2 * (i + 1) + c]; val e = p[2 * (i + 2).coerceAtMost(n - 1) + c]
            out[c] = 0.5f * (2f * b + (d - a) * s + (2f * a - 5f * b + 4f * d - e) * s2 + (3f * b - a - 3f * d + e) * s3)
        }
    }

    private fun gruntHp(kind: Kind) = eHp(if (kind == Kind.INTERCEPTOR) 3 else 2)

    /** Un tireur sur [every] dans un escadron (moins en Facile, plus en Difficile) ; 0 = personne ne tire. */
    private fun shooterStep(every: Int): Int = if (every <= 0) 0 else when (mode) { ShMode.EASY -> every * 2; ShMode.HARD -> max(1, every - 1); else -> every }

    /**
     * Escadron de [count] ennemis en FILE sur la trajectoire [pathId] (voir SH_PATHS), cadrée sur l'écran au moment
     * de l'appel ; [mirror] = symétrie gauche/droite ; [gap] secondes entre deux ennemis ; [shot] motif de tir des
     * tireurs (un sur [every]), annoncé par un anneau lumineux avant de partir.
     */
    fun spawnSquad(pathId: Int, count: Int, kind: Kind, mirror: Boolean = false, gap: Float = 0.30f, shot: Int = 0, every: Int = 3, repeatShot: Boolean = false) {
        val sp = SH_PATHS[pathId]
        val n = sp.p.size / 2
        val x0 = camX - viewW * 0.08f; val ww = viewW * 1.16f
        val pts = FloatArray(n * 2)
        for (k in 0 until n) { val nx = if (mirror) 1f - sp.p[2 * k] else sp.p[2 * k]; pts[2 * k] = x0 + nx * ww; pts[2 * k + 1] = sp.p[2 * k + 1] * h }
        val id = ++squadSeq; squads[id] = ShSquad(count)
        val step = shooterStep(every); val hp = gruntHp(kind)
        for (i in 0 until count) {
            val e = Enemy(pts[0], pts[1], hp, hp, kind, if (kind == Kind.INTERCEPTOR) 150 else 100, u * 3.6f)
            e.path = pts; e.pathDur = sp.dur; e.pathDelay = i * gap; e.squad = id; e.canShoot = false
            if (shot != 0 && step > 0 && i % step == step / 2) { e.shot = shot; e.shotAt = sp.shotAt; if (repeatShot) e.shotGap = 0.3f }
            tagEnemy(e); enemies.add(e)
        }
    }

    /** Kamikazes : ils piquent l'un après l'autre vers l'endroit où se trouve le vaisseau, puis filent par le bas. */
    fun spawnDivers(count: Int) {
        val id = ++squadSeq; squads[id] = ShSquad(count)
        val hp = gruntHp(Kind.DRONE)
        for (i in 0 until count) {
            val sx = camX + viewW * (0.12f + 0.76f * (if (count <= 1) 0.5f else i.toFloat() / (count - 1)))
            val tx = px + (Random.nextFloat() - 0.5f) * u * 10f
            val pts = floatArrayOf(sx, -h * 0.10f, sx, h * 0.16f, sx + (tx - sx) * 0.35f, h * 0.30f, tx, h * 0.62f, tx + (tx - sx) * 0.25f, h * 1.14f)
            val e = Enemy(pts[0], pts[1], hp, hp, Kind.DRONE, 120, u * 3.6f)
            e.path = pts; e.pathDur = 3.3f; e.pathDelay = i * 0.55f; e.squad = id; e.canShoot = false
            tagEnemy(e); enemies.add(e)
        }
    }

    /**
     * FORMATION qui se met en place puis tient sa position : [shape] 0 = V (pointe en bas), 1 = ligne, 2 = deux rangs.
     * Les tireurs font feu chacun leur tour, de gauche à droite (vague de tirs lisible).
     */
    fun spawnFormation(count: Int, kind: Kind, shape: Int, shoot: Boolean) {
        val id = ++squadSeq; squads[id] = ShSquad(count)
        val hp = gruntHp(kind)
        val cx = camX + viewW / 2f
        val step = shooterStep(2)
        for (i in 0 until count) {
            val f = if (count <= 1) 0.5f else i.toFloat() / (count - 1)
            val row = if (shape == 2) i % 2 else 0
            val sx = cx + (f - 0.5f) * viewW * 0.62f
            val sy = when (shape) { 0 -> h * (0.14f + 0.16f * (1f - abs(f - 0.5f) * 2f)); 2 -> h * (0.14f + 0.09f * row); else -> h * 0.17f }
            val side = if (f < 0.5f) -1f else 1f
            val pts = floatArrayOf(sx + side * viewW * 0.45f, -h * 0.10f, sx + side * viewW * 0.30f, sy * 0.55f, sx + side * viewW * 0.06f, sy * 1.12f, sx, sy)
            val e = Enemy(pts[0], pts[1], hp, hp, kind, if (kind == Kind.INTERCEPTOR) 150 else 100, u * 3.6f)
            e.path = pts; e.pathDur = 1.9f; e.pathDelay = abs(f - 0.5f) * 1.2f; e.pathHold = true; e.formation = true; e.squad = id
            e.canShoot = shoot && step > 0 && i % step == 0
            e.fireCd = 2.2f + f * 2.4f          // salve qui balaie la formation de gauche à droite
            tagEnemy(e); enemies.add(e)
        }
    }

    /**
     * CANONNIÈRES : gros vaisseaux qui viennent se poster en haut et déroulent un motif de balles propre à leur
     * [variant] (0 éventail visé, 1 double anneau décalé, 2 tourniquet, 3 rideau), puis repartent.
     */
    fun spawnGunships(count: Int, variant: Int) {
        val n = count.coerceIn(1, 3)
        val id = ++squadSeq; squads[id] = ShSquad(n)
        val hp = eHp(12)
        for (i in 0 until n) {
            val sx = camX + viewW * (i + 1f) / (n + 1f)
            val sy = h * (0.15f + 0.05f * (i % 2))
            val side = if (i % 2 == 0) -1f else 1f
            val pts = floatArrayOf(sx + side * viewW * 0.5f, -h * 0.12f, sx + side * viewW * 0.2f, sy * 0.4f, sx, sy)
            val e = Enemy(pts[0], pts[1], hp, hp, Kind.INTERCEPTOR, 500, u * 6f)
            e.path = pts; e.pathDur = 2.2f; e.pathDelay = i * 0.5f; e.pathHold = true; e.squad = id
            e.gunship = true; e.heavy = true; e.canShoot = false; e.variant = variant + i; e.patCd = 0.6f + i * 0.7f; e.leaveAt = 13f
            tagEnemy(e); enemies.add(e)
        }
    }

    /** Ennemis d'escadron encore en vol (ils finiront par quitter l'écran) + canonnières en poste. */
    fun flyingCount(): Int = enemies.count { it.path != null || it.gunship }
    /** Membres d'une formation encore en place. */
    fun formationCount(): Int = enemies.count { it.formation }

    private fun squadEscaped(e: Enemy) { squads[e.squad]?.escaped = true }

    /** Escadron entièrement détruit : prime, pluie de pièces, texte. */
    private fun squadKill(e: Enemy) {
        val s = squads[e.squad] ?: return
        s.killed++
        if (s.killed < s.total || s.escaped || s.total < 3) return
        squads.remove(e.squad)
        val gain = 100 * s.total * mult
        score += gain
        texts.add(FloatText(e.x, e.y - u * 5f, "SQUAD BONUS +$gain", 1.4f, GOLD))
        repeat(min(8, s.total)) {
            coins.add(Coin((e.x + (Random.nextFloat() - 0.5f) * u * 12f).coerceIn(u * 6f, w - u * 6f), e.y, h * (0.10f + Random.nextFloat() * 0.12f),
                (Random.nextFloat() - 0.5f) * h * 0.10f, randomCoinValue()))
        }
        blasts.add(Blast(e.x, e.y, u * 16f, GOLD, 0.5f, thick = 1.6f))
        SoundEngine.playBreak()
    }

    /** Vol sur trajectoire : position, orientation du sprite (le nez suit la courbe), tir annoncé, sortie ou mise en formation. */
    private fun updatePathEnemy(e: Enemy, dt: Float) {
        val p = e.path ?: return
        if (e.pathDelay > 0f) { e.pathDelay -= dt; return }
        val ox = e.x; val oy = e.y
        e.pathT += dt / e.pathDur
        pathPos(p, e.pathT, tmpPos); e.x = tmpPos[0]; e.y = tmpPos[1]
        e.entering = false
        val dx = e.x - ox; val dy = e.y - oy
        if (dx * dx + dy * dy > 1e-3f) {
            var d = atan2(dy, dx) * 180f / PI.toFloat() - 90f - e.tilt
            while (d > 180f) d -= 360f; while (d < -180f) d += 360f
            e.tilt += d * min(1f, dt * 10f)
        }
        updateShot(e, dt)
        if (e.pathT >= 1f) {
            if (e.pathHold) { e.path = null; e.baseX = e.x; e.anchorY = e.y; e.t = 0f }
            else { squadEscaped(e); enemies.remove(e) }
        }
    }

    private fun onScreen(e: Enemy) = e.x > camX - u * 2f && e.x < camX + viewW + u * 2f && e.y > u * 2f && e.y < h * 0.68f

    private fun updateShot(e: Enemy, dt: Float) {
        if (e.burstN > 0) {
            e.burstCd -= dt
            if (e.burstCd <= 0f) { e.burstCd = 0.14f; e.burstN--; fireAimed(e, 1, 0f, h * diffBullet * 1.05f, PINK) }
        }
        if (e.shot == 0) return
        if (e.charge > 0f) {
            e.charge -= dt
            if (e.charge <= 0f) {
                if (onScreen(e) && eBullets.size < 150) fireShot(e)
                if (e.shotGap > 0f) e.shotAt += e.shotGap else e.shot = 0
            }
            return
        }
        if (e.pathT >= e.shotAt) { if (onScreen(e)) e.charge = 0.40f else if (e.shotGap > 0f) e.shotAt += e.shotGap else e.shot = 0 }
    }

    private fun fireShot(e: Enemy) {
        val sp = h * diffBullet
        when (e.shot) {
            1 -> fireAimed(e, 1, 0f, sp, PINK)
            2 -> fireAimed(e, 3, 0.20f, sp, PINK)
            3 -> fireRing(e, if (mode == ShMode.EASY) 6 else 8, sp * 0.70f, ORANGE, spin = e.phase)
            4 -> { e.burstN = 3; e.burstCd = 0f }
            else -> for (k in listOf(-1f, 1f)) eBullets.add(Bullet(e.x + k * u * 1.6f, e.y + u * 2f, 0f, sp * 0.9f, u * 1.5f, false, ORANGE))
        }
    }

    /** Canonnière en poste : léger balancement, motif de balles en boucle (toujours annoncé), puis départ. */
    private fun updateGunship(e: Enemy, dt: Float) {
        e.x = e.baseX + sin(e.t * 0.9f + e.phase) * u * 5f
        e.tilt += (0f - e.tilt) * min(1f, dt * 6f)
        if (e.leaveAt > 0f && e.t > e.leaveAt) {
            e.y -= h * 0.28f * dt
            if (e.y < -e.radius * 2f) { squadEscaped(e); enemies.remove(e) }
            return
        }
        if (!onScreen(e)) return
        val easy = mode == ShMode.EASY
        val sp = h * diffBullet
        if (e.burstN > 0) {
            e.burstCd -= dt
            if (e.burstCd <= 0f) {
                e.burstN--
                when (e.variant % 4) {
                    1 -> { e.burstCd = 0.42f; fireRing(e, if (easy) 7 else 11, sp * 0.70f, ORANGE, spin = e.volley * 0.37f + (if (e.burstN % 2 == 0) 0.29f else 0f)) }
                    2 -> { e.burstCd = 0.11f; fireSpiral(e, 2, sp * 0.78f, Color(0xFFB56CFF)) }
                    else -> { e.burstCd = 0.5f; val off = if (e.burstN % 2 == 0) 0f else u * 3f
                        for (k in -2..2) eBullets.add(Bullet(e.x + k * u * 6f + off, e.y + u * 4f, 0f, sp * 0.75f, u * 1.5f, false, CYAN_HOT)) }
                }
            }
            return
        }
        if (e.charge > 0f) {
            e.charge -= dt
            if (e.charge <= 0f) {
                e.volley++
                when (e.variant % 4) {
                    0 -> { fireAimed(e, if (easy) 3 else 5, 0.17f, sp, PINK); e.patCd = 1.9f }
                    1 -> { e.burstN = 2; e.burstCd = 0f; e.patCd = 2.6f }
                    2 -> { e.burstN = if (easy) 7 else 12; e.burstCd = 0f; e.patCd = 2.4f }
                    else -> { e.burstN = 3; e.burstCd = 0f; e.patCd = 2.2f }
                }
            }
            return
        }
        e.patCd -= dt * diffFire
        if (e.patCd <= 0f && eBullets.size < 160) e.charge = 0.45f
    }

    /** Lâche un power-up qui descend depuis le haut (distribution pilotée par le directeur). */
    fun dropPowerUp() {
        val x = u * 9f + Random.nextFloat() * (w - u * 18f)
        powerups.add(PowerUp(x, -u * 4f, h * 0.2f))
    }

    /** Super power-up (après un continue) : met directement au niveau MAX quand ramassé. */
    fun dropMegaPowerUp() {
        powerups.add(PowerUp(w / 2f, -u * 4f, h * 0.16f).also { it.mega = true })
    }

    /** Renfort léger pendant un combat de mini-boss (peu nombreux). */
    fun spawnEscort(kind: Kind) {
        if (gruntCount() > 6) return
        val hp = gruntHp(kind)
        val x = u * 8f + Random.nextFloat() * (w - u * 16f)
        val e = Enemy(x, -u * 6f, hp, hp, kind, if (kind == Kind.INTERCEPTOR) 150 else 100, u * 3.6f)
        e.baseX = x; e.canShoot = Random.nextFloat() < 0.4f
        tagEnemy(e); enemies.add(e)
    }

    fun spawnMiniBoss() {
        // +25 % de vie (retour utilisateur) + il doit avoir le temps de faire >= 2 attaques
        val hp = (110 * diffHp * bossHpMul).toInt()
        val idx = miniBossInLevel
        val v = (level - 1) * 2 + miniBossInLevel   // variante UNIQUE sur tout le run
        miniBossInLevel++
        // Echelle (option Taille mid-boss) bakee dans le rayon : rendu ET hitbox derivent du meme
        // rayon -> impossible qu'ils divergent. Regle l'echelle AVANT que le mid-boss apparaisse.
        val mbSc = com.goodbrainrot.app.Settings.midBossScaleLive.coerceIn(1f, 10f)
        val r = u * (8.2f + (v % 3) * 1.1f) * mbSc
        val e = Enemy(w / 2f, -u * 14f, hp, hp, Kind.MINIBOSS, 3000 + v * 200, r)
        e.variant = v
        if (midBossSprites.isNotEmpty()) e.spriteImg = midBossSprites[idx % midBossSprites.size]
        e.patCd = 0.6f   // première attaque rapide après l'entrée
        miniEscortCd = 3.5f
        enemies.add(e); boss = e
        bossWarn = 1.3f; bossWarnBoss = false
        Haptics.heavy()
        SoundEngine.playCaution()       // mini-boss = alarme CAUTION (distincte du WARNING boss)
    }

    /** Niveau bonus : DEUX mid-boss simultanés (placés symétriquement, un peu moins de PV chacun). */
    fun spawnMiniBossPair() {
        val mbSc = com.goodbrainrot.app.Settings.midBossScaleLive.coerceIn(1f, 10f)
        for (s in intArrayOf(-1, 1)) {
            val hp = (85 * diffHp * bossHpMul).toInt()
            val idx = miniBossInLevel; miniBossInLevel++
            val e = Enemy(w * (0.5f + s * 0.25f), -u * 14f, hp, hp, Kind.MINIBOSS, 3000, u * 7.2f * mbSc)
            e.variant = 2                       // archétype « quasi centré » (petite amplitude)
            e.xOff = s * w * 0.25f              // centre décalé -> pas de chevauchement
            if (midBossSprites.isNotEmpty()) e.spriteImg = midBossSprites[idx % midBossSprites.size]
            e.patCd = 0.6f + (if (s < 0) 0f else 0.35f)
            e.entering = true
            enemies.add(e)
        }
        boss = enemies.lastOrNull { it.kind == Kind.MINIBOSS }
        bossWarn = 1.3f; bossWarnBoss = false
        Haptics.heavy(); SoundEngine.playCaution()
    }

    /** Y a-t-il encore un mid-boss vivant (pour attendre la fin d'une paire) ? */
    fun miniBossAlive(): Boolean = enemies.any { it.kind == Kind.MINIBOSS && it.hp > 0 }

    fun spawnBoss() {
        // assez de vie pour tenir au-delà des 2 salves d'échauffement, même au laser
        val hp = (420 * diffHp * bossHpMul).toInt()
        val e = Enemy(w / 2f, -u * 22f, hp, hp, Kind.BOSS, 12000, u * 15f)
        e.patCd = 1.2f
        enemies.add(e); boss = e
        bossWarn = 1.3f; bossWarnBoss = true
        Haptics.heavy()
        SoundEngine.playBossWarning()
    }

    /** Boss final caché (niveau 6) : très résistant, patterns renforcés, look doré. */
    fun spawnTrueLastBoss() {
        val hp = (900 * diffHp * bossHpMul).toInt()
        val e = Enemy(w / 2f, -u * 28f, hp, hp, Kind.BOSS, 30000, u * 18f)
        e.patCd = 2f; e.trueLast = true
        enemies.add(e); boss = e
        bossWarn = 1.3f; bossWarnBoss = true
        Haptics.heavy()
        SoundEngine.playBossWarning()
    }
}

// ---------------------------------------------------------------------------
// Écran principal
// ---------------------------------------------------------------------------

/** Taille figée de la partie en cours (voir [ShmupScreen]) : ce n'est PAS un état Compose, elle ne déclenche rien. */
private class ShSizeLock { var size = IntSize.Zero; var token = -1 }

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
            val d = androidx.appcompat.content.res.AppCompatResources.getDrawable(ctx, R.drawable.logo_brain)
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
                    shmupAppPaused = false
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
                        // (garde : un double appui n'enregistre pas le score deux fois)
                        if (phase == ShPhase.CONGRATS) {
                            outroLogo = false
                            newBest = mode.scored && HighScores.record(scoreKey, hudScore)   // enregistré avec la date, sans saisie de nom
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
            ShPhase.GAME_OVER -> GameOverOverlay(
                credits = credits, score = hudScore, scored = mode.scored,
                // (gardes : un double appui ne consomme pas deux crédits et n'enregistre pas le score deux fois)
                onContinue = { if (phase == ShPhase.GAME_OVER) continueRun() },
                onQuit = {
                    if (phase == ShPhase.GAME_OVER) {
                        newBest = mode.scored && HighScores.record(scoreKey, hudScore)
                        phase = ShPhase.SCORES
                    }
                }
            )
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
                // Retour EN JEU : revient au menu du shmup (choix du mode), ne quitte pas le jeu.
                ShBackButton(onBack = { GameMusic.stop(); runToken++; phase = ShPhase.MODE })
                if (game != null) BombButton(hudBombs) { game.tryBomb() }
                if (hudBossWarn) BossWarningBanner(hudBossWarnBoss)
            }
        } }
        if (showOptions) OptionsOverlay(onClose = { SoundEngine.playUi(); showOptions = false })
    }
}

/** Réglages du shmup : volumes musique / tirs / objets ramassés. */
@Composable
private fun OptionsOverlay(onClose: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xE6070610)).clickableNoRipple { },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.86f).fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(R.string.shmup_options), color = CYAN, fontFamily = Arcade, fontSize = 30.sp,
                modifier = Modifier.padding(top = 20.dp, bottom = 14.dp))
            // Onglets : MUSIQUE (volumes) / JEU (gameplay) — libellés traduits (strings_shmup.xml).
            var tab by remember { mutableStateOf(0) }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                OptTab(stringResource(R.string.shmup_opt_music), tab == 0) { tab = 0 }
                Spacer(Modifier.width(10.dp))
                OptTab(stringResource(R.string.shmup_opt_game), tab == 1) { tab = 1 }
            }
            Spacer(Modifier.height(14.dp))
            if (tab == 0) {
                VolumeSlider(stringResource(R.string.shmup_opt_music), com.goodbrainrot.app.Settings.musicVolume.floatValue, GOLD) {
                    com.goodbrainrot.app.Settings.setMusicVolume(it)
                }
                VolumeSlider(stringResource(R.string.shmup_opt_shots), com.goodbrainrot.app.Settings.shotVolume.floatValue, CYAN) {
                    com.goodbrainrot.app.Settings.setShotVolume(it)
                }
                VolumeSlider(stringResource(R.string.shmup_opt_explosions), com.goodbrainrot.app.Settings.explosionVolume.floatValue, CRIM) {
                    com.goodbrainrot.app.Settings.setExplosionVolume(it)
                }
                VolumeSlider(stringResource(R.string.shmup_opt_pickups), com.goodbrainrot.app.Settings.pickupVolume.floatValue, GREEN) {
                    com.goodbrainrot.app.Settings.setPickupVolume(it)
                }
            } else {
                VolumeSlider(stringResource(R.string.shmup_opt_bg), com.goodbrainrot.app.Settings.bgIntensity.floatValue, Color(0xFFB98CFF)) {
                    com.goodbrainrot.app.Settings.setBgIntensity(it)
                }
                // Taille des mini-boss : 100 % .. 200 %
                val mbs = com.goodbrainrot.app.Settings.midBossScale.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_midboss), "${(mbs * 100).toInt()}%", mbs, 1f..2f, 0, ORANGE) {
                    com.goodbrainrot.app.Settings.setMidBossScale(it)
                }
                // Starting lives (scored mode) : 1 .. 9
                val lv = com.goodbrainrot.app.Settings.shmupLives.intValue
                TuneSlider(stringResource(R.string.shmup_opt_lives), "$lv", lv.toFloat(), 1f..9f, 7, CRIM) {
                    com.goodbrainrot.app.Settings.setShmupLives(it.roundToInt().coerceIn(1, 9))
                }
                // Valeur des trésors : ×0,5 .. ×2
                val tm = com.goodbrainrot.app.Settings.shmupTreasureMult.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_treasure), "x${"%.2f".format(tm)}", tm, 0.5f..2f, 0, GOLD) {
                    com.goodbrainrot.app.Settings.setShmupTreasureMult((it * 20f).roundToInt() / 20f)
                }
                // Fréquence des power-ups : ×0,5 .. ×2
                val pf = com.goodbrainrot.app.Settings.shmupPowerupFreq.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_powerup), "x${"%.2f".format(pf)}", pf, 0.5f..2f, 0, CYAN) {
                    com.goodbrainrot.app.Settings.setShmupPowerupFreq((it * 20f).roundToInt() / 20f)
                }
                // Pièces : 0 .. 200 % (au-delà de 100 %, plusieurs pièces par destructible)
                val cd = com.goodbrainrot.app.Settings.shmupCoinDrop.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_coins), "${(cd * 100).roundToInt()}%", cd, 0f..2f, 0, GREEN) {
                    com.goodbrainrot.app.Settings.setShmupCoinDrop(it)
                }
                // Enemy vulnerable once this fraction of its sprite is on-screen (entry)
                val ev = com.goodbrainrot.app.Settings.enemyEntryVuln.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_vuln), "${(ev * 100).roundToInt()}%", ev, 0f..1f, 0, ORANGE) {
                    com.goodbrainrot.app.Settings.setEnemyEntryVuln(it)
                }
                Spacer(Modifier.height(10.dp))
                ModeSmallButton(stringResource(R.string.shmup_opt_reset), CYAN) { SoundEngine.playUi(); com.goodbrainrot.app.Settings.resetShmupTuning() }
            }

            Spacer(Modifier.height(18.dp))
            ModeSmallButton(stringResource(R.string.shmup_close), PINK, onClose)
        }
    }
}

/** Onglet du menu OPTIONS en jeu (MUSIC / GAME). */
@Composable
private fun OptTab(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (on) CYAN.copy(alpha = 0.22f) else Color(0x14FFFFFF))
            .border(2.dp, if (on) CYAN else Color(0x44FFFFFF), RoundedCornerShape(8.dp))
            .clickableNoRipple { SoundEngine.playUi(); onClick() }
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (on) CYAN else Color(0xCCFFFFFF), fontFamily = Arcade, fontSize = 18.sp)
    }
}

/** Slider générique du menu configuration : libellé + valeur formatée à droite. */
@Composable
private fun TuneSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>,
                       steps: Int, color: Color, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = color, fontFamily = PixelHud, fontSize = 16.sp)
            Text(valueText, color = Color.White, fontFamily = PixelHud, fontSize = 16.sp)
        }
        androidx.compose.material3.Slider(
            value = value, onValueChange = onChange, valueRange = range, steps = steps,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = color, activeTrackColor = color, inactiveTrackColor = color.copy(alpha = 0.25f)
            )
        )
    }
}

@Composable
private fun VolumeSlider(label: String, value: Float, color: Color, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = color, fontFamily = PixelHud, fontSize = 16.sp)
            Text("${(value * 100).toInt()}%", color = Color.White, fontFamily = PixelHud, fontSize = 16.sp)
        }
        androidx.compose.material3.Slider(
            value = value, onValueChange = onChange, valueRange = 0f..1f,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = color, activeTrackColor = color, inactiveTrackColor = color.copy(alpha = 0.25f)
            )
        )
    }
}

// ---------------------------------------------------------------------------
// Rendu Canvas
// ---------------------------------------------------------------------------

private fun DrawScope.drawGame(g: ShmupGame, phase: ShPhase, logo: ImageBitmap?, spr: ShSprites) {
    val w = size.width; val h = size.height
    // --- Fond du niveau : dégradé sombre + poussière d'étoiles NETTE (pixels) ---
    drawRect(Brush.verticalGradient(g.theme.bg), size = size)
    // décor pixel-art IA du stage (pâli/transparent pour la lisibilité), s'il existe
    val bgImg = spr.stageBg.getOrNull(g.level - 1)
    val hasBg = bgImg != null
    if (bgImg != null) {
        // Luminosité du décor réglable dans les options (0..1) : plus haut = fond plus lumineux.
        val bgI = com.goodbrainrot.app.Settings.bgIntensity.floatValue.coerceIn(0f, 1f)
        val bgA = (0.22f + bgI * 0.75f).coerceIn(0.1f, 1f)
        val veilA = (0.55f - bgI * 0.5f).coerceIn(0.03f, 0.6f)
        // Vague B : image légèrement plus large que l'écran + parallax horizontal doux
        // piloté par la caméra (impression de monde large sans découvrir de bord).
        val iw = w * 1.12f
        val ih = iw * bgImg.height / bgImg.width
        val maxCam = (g.w - g.viewW).coerceAtLeast(1f)
        val x0 = -(iw - w) * (g.camX / maxCam).coerceIn(0f, 1f)
        // Le niveau COMMENCE en BAS de l'image (bas de l'image collé au bas de l'écran), puis la carte
        // défile sans fin : l'image se raccorde à elle-même (son haut prolonge son bas), on la répète donc
        // vers le haut. Hauteur arrondie une fois pour toutes : aucune ligne vide entre deux copies.
        val tileH = ih.roundToInt().coerceAtLeast(1)
        val pan = (g.bgScroll * 0.05f * h) % tileH
        var y = (h - tileH + pan).roundToInt()      // pan=0 -> bas de l'image en bas de l'écran
        while (y > -tileH) {
            drawImage(
                image = bgImg,
                srcOffset = IntOffset.Zero, srcSize = IntSize(bgImg.width, bgImg.height),
                dstOffset = IntOffset(x0.toInt(), y), dstSize = IntSize(iw.toInt(), tileH),
                alpha = bgA, filterQuality = FilterQuality.None
            )
            y -= tileH
        }
        // voile sombre par-dessus pour garder les balles/ennemis lisibles (diminue si décor lumineux)
        drawRect(Color(0xFF070610).copy(alpha = veilA), size = size)
    }
    for (s in g.stars) {
        val sz = ((s.size * 1.3f + 0.5f) * g.u * 0.45f)
        val a = 0.16f + s.z * 0.45f
        // Vague B : parallax horizontal des étoiles selon la profondeur (caméra)
        val sx = s.x - g.camX * (0.15f + 0.25f * s.z)
        if (g.warp > 1.3f) {
            drawRect(g.theme.star.copy(alpha = a * 0.5f),
                topLeft = Offset(sx, s.y), size = Size(sz, sz * (2f + (g.warp - 1f) * 5f)))
        } else {
            drawRect(g.theme.star.copy(alpha = a), topLeft = Offset(sx, s.y), size = Size(sz, sz))
        }
    }
    // décor de relief en parallax (uniquement si pas de fond image IA) — faible contraste
    if (!hasBg) drawParallaxTerrain(g)
    // vague D : habillage 3D discret (flancs uniquement), par-dessus le fond IA
    draw3DRelief(g)

    val shx = if (g.shake > 0f) (Random.nextFloat() - 0.5f) * g.shake else 0f
    val shy = if (g.shake > 0f) (Random.nextFloat() - 0.5f) * g.shake else 0f

    // Vague B : tout l'espace MONDE est décalé par la caméra horizontale
    translate(shx - g.camX, shy) {
        // pièces à récupérer (dessous)
        for (c in g.coins) drawCoin(c.x, c.y, g.u, c.t, c.value, coinImg = spr.coin, gemImg = spr.gem,
            treImg = spr.treasures[c.value])

        // powerups (au-dessus des pièces)
        for (p in g.powerups) drawPowerUp(p.x, p.y, g.u, p.mega, g.stageElapsed, p.giant, p.blackhole,
            puImg = spr.itemPu, bhImg = spr.itemBh, giantImg = spr.itemGiant, megaImg = spr.itemMega)

        // obstacles (murs / bâtiments) à détruire ou esquiver
        for (o in g.obstacles) drawObstacle(o, g.u)

        // balles ennemies : sprites IA (projectiles validés) orientés vers la trajectoire ;
        // les projectiles « signature » des boss (dents de serpent / tourbillon) restent procéduraux.
        val ps = spr.projSprites
        for (b in g.eBullets) {
            when {
                b.vortex -> drawVortex(b.x, b.y, b.r, b.color, g.stageElapsed)
                b.fang && spr.fang != null -> {
                    val fimg = spr.fang
                    val fang = atan2(b.vy, b.vx) * 180f / PI.toFloat()   // sprite pointe est -> aligne sur la vitesse
                    val dw = b.r * 5.5f; val dh = dw * fimg.height / fimg.width
                    rotate(fang, pivot = Offset(b.x, b.y)) {
                        drawImage(image = fimg, srcOffset = IntOffset.Zero,
                            srcSize = IntSize(fimg.width, fimg.height),
                            dstOffset = IntOffset((b.x - dw / 2f).toInt(), (b.y - dh / 2f).toInt()),
                            dstSize = IntSize(dw.toInt(), dh.toInt()), filterQuality = FilterQuality.None)
                    }
                }
                b.fang -> drawFang(b.x, b.y, b.r, b.color, atan2(b.vy, b.vx))
                // signature du boss enragé : les crânes rouges gardent leur sprite
                b.color == PHASE_RED && ps.size > PROJ_SKULL -> {
                    val ang = atan2(b.vy, b.vx) * 180f / PI.toFloat() + 90f
                    rotate(ang, pivot = Offset(b.x, b.y)) {
                        drawSpriteImg(ps[PROJ_SKULL], b.x, b.y, b.r * 1.9f, rot180 = false, tint = null, flash = false)
                    }
                }
                // boulette lumineuse à la COULEUR de l'attaque (vert = venin, bleu = glace, orange = lave…) :
                // halo additif + perle au cœur blanc, étirée dans le sens de la course quand elle est rapide
                else -> with(ShmupFx) { drawOrbBullet(b.x, b.y, b.r, b.color, b.vx, b.vy, g.stageElapsed, h) }
            }
        }

        // ennemis (sprites PNG, retournés vers le bas, teintés par le niveau)
        for (e in g.enemies) {
            if (e.cannon) { drawCannon(e, g.u, spr); continue }
            // Sprite IA d'ennemi (validé) : orienté vers le bas, couleurs d'origine (pas de teinte).
            // IMPORTANT : ce raccourci ne concerne QUE la pietaille (DRONE/INTERCEPTOR). Les mid-boss
            // et boss ont AUSSI un spriteImg mais doivent passer par drawMiniBoss/drawBoss (echelle,
            // barre de vie, phases). Sinon ils etaient dessines a taille fixe (10.5u) = tout petits.
            // TÉLÉGRAPHE de tir : un anneau se resserre sur l'ennemi qui va tirer (on voit venir la salve)
            if (e.charge > 0f) {
                val k = 1f - (e.charge / 0.45f).coerceIn(0f, 1f)
                drawCircle(Color.White.copy(alpha = 0.25f + 0.55f * k), radius = e.radius * (2.6f - 1.4f * k), center = Offset(e.x, e.y), style = Stroke(g.u * 0.5f))
                drawCircle(PINK.copy(alpha = 0.40f * k), radius = e.radius * 1.25f, center = Offset(e.x, e.y))
            }
            // escadron en vol : le sprite pivote, le nez suit la trajectoire
            if (kotlin.math.abs(e.tilt) > 0.5f && (e.kind == Kind.DRONE || e.kind == Kind.INTERCEPTOR)) {
                val img = e.spriteImg
                rotate(e.tilt, pivot = Offset(e.x, e.y)) {
                    if (img != null) drawSpriteImg(img, e.x, e.y, g.u * (if (e.heavy) 17f else 8.8f), rot180 = false, tint = null, flash = e.hitFlash > 0f)
                    else drawSpriteImg(if (e.kind == Kind.DRONE) spr.enemyA else spr.enemyB, e.x, e.y, g.u * 9f, rot180 = true,
                        tint = tintVariant(if (e.kind == Kind.DRONE) g.theme.droneColor else g.theme.interColor, e.shade), flash = e.hitFlash > 0f)
                }
                continue
            }
            val eimg = e.spriteImg
            if (eimg != null && e.kind != Kind.MINIBOSS && e.kind != Kind.BOSS) {
                val szU = if (e.kind == Kind.INTERCEPTOR && e.heavy) 17f else 8.8f
                if (e.heavy) {
                    drawCircle(Color(0xFFFF3B2A).copy(alpha = 0.16f), radius = g.u * 9f, center = Offset(e.x, e.y))
                    val frac = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
                    drawRect(Color(0xAA000000), topLeft = Offset(e.x - g.u * 6f, e.y - g.u * 9.5f), size = Size(g.u * 12f, g.u * 1.2f))
                    drawRect(if (frac > 0.4f) ORANGE else CRIM,
                        topLeft = Offset(e.x - g.u * 6f, e.y - g.u * 9.5f), size = Size(g.u * 12f * frac, g.u * 1.2f))
                }
                drawSpriteImg(eimg, e.x, e.y, g.u * szU, rot180 = false, tint = null, flash = e.hitFlash > 0f)
                continue
            }
            when (e.kind) {
                Kind.DRONE -> drawSpriteImg(spr.enemyA, e.x, e.y, g.u * 9f, rot180 = true,
                    tint = tintVariant(g.theme.droneColor, e.shade), flash = e.hitFlash > 0f)
                Kind.INTERCEPTOR -> if (e.heavy) {
                    // ennemi lourd : gros, blindé sombre, halo d'avertissement + barre de PV
                    drawCircle(Color(0xFFFF3B2A).copy(alpha = 0.16f), radius = g.u * 9f, center = Offset(e.x, e.y))
                    drawSpriteImg(spr.enemyB, e.x, e.y, g.u * 16f, rot180 = true,
                        tint = Color(0xFF8A5030), flash = e.hitFlash > 0f)
                    val frac = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
                    drawRect(Color(0xAA000000), topLeft = Offset(e.x - g.u * 6f, e.y - g.u * 8.5f), size = Size(g.u * 12f, g.u * 1.2f))
                    drawRect(if (frac > 0.4f) ORANGE else CRIM,
                        topLeft = Offset(e.x - g.u * 6f, e.y - g.u * 8.5f), size = Size(g.u * 12f * frac, g.u * 1.2f))
                } else drawSpriteImg(spr.enemyB, e.x, e.y, g.u * 9f, rot180 = true,
                    tint = tintVariant(g.theme.interColor, e.shade), flash = e.hitFlash > 0f)
                Kind.MINIBOSS -> drawMiniBoss(e, g.u, spr, camX = g.camX)
                Kind.BOSS -> drawBoss(e, g.u, spr, g.level, camX = g.camX)
            }
        }

        // boss qui explose et tombe (séquence de fin), sans barre de vie
        if ((phase == ShPhase.BOSS_DYING) && g.bossFalling) {
            g.deadBoss?.let { drawBoss(it, g.u, spr, g.level, showBar = false) }
        }

        // rayon laser continu (vaisseau LASER) — façon DoDonPachi
        if (g.ship == ShShip.LASER && g.laserOn && phase == ShPhase.PLAYING) {
            drawLaserBeam(g)
            // les balles ennemies restent visibles PAR-DESSUS le laser (sinon on ne voit
            // plus d'où elles arrivent quand le faisceau est large)
            for (b in g.eBullets) when {
                b.vortex -> drawVortex(b.x, b.y, b.r, b.color, g.stageElapsed)
                b.fang && spr.fang != null -> {
                    val fimg = spr.fang
                    val fang = atan2(b.vy, b.vx) * 180f / PI.toFloat()   // sprite pointe est -> aligne sur la vitesse
                    val dw = b.r * 5.5f; val dh = dw * fimg.height / fimg.width
                    rotate(fang, pivot = Offset(b.x, b.y)) {
                        drawImage(image = fimg, srcOffset = IntOffset.Zero,
                            srcSize = IntSize(fimg.width, fimg.height),
                            dstOffset = IntOffset((b.x - dw / 2f).toInt(), (b.y - dh / 2f).toInt()),
                            dstSize = IntSize(dw.toInt(), dh.toInt()), filterQuality = FilterQuality.None)
                    }
                }
                b.fang -> drawFang(b.x, b.y, b.r, b.color, atan2(b.vy, b.vx))
                else -> with(ShmupFx) { drawOrbBullet(b.x, b.y, b.r, b.color, b.vx, b.vy, g.stageElapsed, h) }
            }
        }

        // balles joueur : petites perles/aiguilles nettes
        for (b in g.bullets) {
            if (b.dart) {
                // dard allongé, orienté dans le sens du déplacement (queue lumineuse)
                val ang = atan2(b.vy, b.vx)
                rotate(degrees = ang * 180f / PI.toFloat() + 90f, pivot = Offset(b.x, b.y)) {
                    drawRect(b.color.copy(alpha = 0.35f), topLeft = Offset(b.x - b.r * 0.9f, b.y - b.r * 0.5f), size = Size(b.r * 1.8f, b.r * 5f))
                    drawRect(b.color, topLeft = Offset(b.x - b.r * 0.55f, b.y - b.r * 3f), size = Size(b.r * 1.1f, b.r * 5f))
                    drawRect(Color.White, topLeft = Offset(b.x - b.r * 0.25f, b.y - b.r * 3f), size = Size(b.r * 0.5f, b.r * 4f))
                }
            } else {
                with(ShmupFx) { drawOrbShot(b.x, b.y, b.r * 0.85f, b.color, g.stageElapsed) }
            }
        }

        // joueur (clignote si invulnérable ; caché s'il a explosé ; reste visible pendant boss/envol)
        if (!g.playerDead && (phase == ShPhase.PLAYING || phase == ShPhase.INTRO ||
            phase == ShPhase.BOSS_DYING || phase == ShPhase.SHIP_EXIT || phase == ShPhase.DEATH)) {
            // DESIGN : bouclier de force quand le vaisseau est à pleine vie
            if (g.fullLife) {
                val tt = g.stageElapsed
                val rr = g.u * 8.6f
                drawCircle(CYAN.copy(alpha = 0.09f), radius = rr * 1.08f, center = Offset(g.px, g.py))
                drawCircle(CYAN_HOT.copy(alpha = 0.28f + 0.12f * sin(tt * 4f)), radius = rr,
                    center = Offset(g.px, g.py),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = g.u * 0.7f))
                for (k in 0..2) {
                    val a = tt * 1.6f + k * 2.094f
                    drawCircle(Color.White.copy(alpha = 0.5f), radius = g.u * 0.7f,
                        center = Offset(g.px + cos(a) * rr, g.py + sin(a) * rr))
                }
            }
            // MODE GÉANT : rayons sur 80 % de la largeur + vaisseau ×3, invincible
            if (g.giantT > 0f) {
                val ga = (g.giantT / 2f).coerceIn(0f, 1f)
                val bw = size.width * 0.8f
                drawRect(CYAN.copy(alpha = 0.10f * ga), topLeft = Offset(g.px - bw / 2f, 0f), size = Size(bw, size.height))
                // stries de rayon animées
                for (k in 0..5) {
                    val rx = g.px - bw / 2f + bw * ((k + (g.stageElapsed * 0.7f) % 1f) / 6f)
                    drawRect(CYAN_HOT.copy(alpha = 0.22f * ga), topLeft = Offset(rx, 0f), size = Size(g.u * 1.4f, size.height))
                }
                drawRect(Color.White.copy(alpha = 0.10f * ga), topLeft = Offset(g.px - bw * 0.18f, 0f), size = Size(bw * 0.36f, size.height))
            }
            val giantScale = if (g.giantT > 0f) 3f else 1f
            val blink = g.invuln <= 0f || g.giantT > 0f || ((g.invuln * 12f).toInt() % 2 == 0)
            // DESIGN : à 1 cœur, le vaisseau clignote en rouge
            val redBlink = g.lowLife && ((g.stageElapsed * 6f).toInt() % 2 == 0)
            if (blink) {
                if (g.ship == ShShip.BRAINROT && logo != null) {
                    val s = g.u * 15f * giantScale
                    drawImage(
                        image = logo,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(logo.width, logo.height),
                        dstOffset = IntOffset((g.px - s / 2f).toInt(), (g.py - s / 2f).toInt()),
                        dstSize = IntSize(s.toInt(), s.toInt())
                    )
                    if (redBlink) drawCircle(Color(0x66FF3030), radius = s * 0.42f, center = Offset(g.px, g.py))
                } else {
                    drawSpriteImg(playerImg(spr, g.ship), g.px, g.py, g.u * 13f * giantScale, rot180 = false,
                        tint = if (redBlink) Color(0xFFFF4040) else null, flash = false)
                }
            }
            // vaisseaux-options (power 5/6) : petits ailiers qui suivent, halo cyan
            for (p in g.optionPos) {
                drawCircle(CYAN.copy(alpha = 0.28f), radius = g.u * 4.2f, center = p)
                drawSpriteImg(playerImg(spr, g.ship), p.x, p.y, g.u * 7f, rot180 = false, tint = null, flash = false)
            }
        }

        // particules : braises lumineuses (halo additif), débris sombres mats
        with(ShmupFx) {
            for (p in g.particles) drawEmber(p.x, p.y, p.size, p.color, (p.life / p.maxLife).coerceIn(0f, 1f), g.u)
        }

        // éclats d'impact : étoile blanche à 4 branches qui rétrécit vite
        for (s in g.sparks) {
            val a = (s.life / 0.14f).coerceIn(0f, 1f)
            val r = g.u * (1.2f + 2.6f * a)
            drawRect(Color.White.copy(alpha = a), topLeft = Offset(s.x - r, s.y - g.u * 0.35f), size = Size(r * 2f, g.u * 0.7f))
            drawRect(Color.White.copy(alpha = a), topLeft = Offset(s.x - g.u * 0.35f, s.y - r), size = Size(g.u * 0.7f, r * 2f))
            drawCircle(GOLD.copy(alpha = a * 0.6f), radius = r * 0.5f, center = Offset(s.x, s.y))
        }

        // ondes de choc d'explosion (anneaux qui grandissent et s'estompent)
        for (b in g.blasts) {
            val p = (b.age / b.dur).coerceIn(0f, 1f)
            val r = b.maxR * (1f - (1f - p) * (1f - p))   // ease-out
            val a = (1f - p)
            with(ShmupFx) {
                drawShockRing(b.x, b.y, r, g.u * (0.5f + 0.9f * b.thick) * (1f - p * 0.6f), b.color, a * a)
            }
        }
        // explosions en couches : éclair, boules de feu, fumée, onde de choc, étincelles
        with(ShmupFx) { for (b in g.booms) drawBoom(b) }
    }

    // textes flottants (score, combos) et effets liés au vaisseau : coordonnées MONDE
    translate(-g.camX, 0f) {
    drawIntoCanvas2(g)
    // « POWER UP » : sprite IA flottant (au lieu du texte procédural)
    spr.putext?.let { pu ->
        for (t in g.texts) {
            if (!t.powerup) continue
            val a = (t.life / 1.1f).coerceIn(0f, 1f)
            val wsp = g.u * 28f
            val hsp = wsp * pu.height / pu.width
            drawImage(
                image = pu,
                srcOffset = IntOffset.Zero, srcSize = IntSize(pu.width, pu.height),
                dstOffset = IntOffset((t.x - wsp / 2f).toInt(), (t.y - hsp / 2f).toInt()),
                dstSize = IntSize(wsp.toInt(), hsp.toInt()),
                alpha = a, filterQuality = FilterQuality.None
            )
        }
    }
    // Montants de pieces (+N$) : rendus avec la POLICE IA validee (glyphes 0..9 + $), sinon texte.
    val cf = spr.coinFont
    if (cf.size >= 11) {
        val gh = g.u * 4.2f
        for (t in g.texts) {
            if (!t.coin) continue
            val a = (t.life / 0.9f).coerceIn(0f, 1f)
            // largeur totale
            val widths = t.text.map { ch ->
                val gi = if (ch == '$') 10 else ch - '0'
                if (gi in 0..10) { val im = cf[gi]; gh * im.width / im.height } else gh * 0.5f
            }
            val total = widths.sum()
            var gx = t.x - total / 2f
            for ((i, ch) in t.text.withIndex()) {
                val gi = if (ch == '$') 10 else ch - '0'
                if (gi in 0..10) {
                    val im = cf[gi]; val gw = widths[i]
                    drawImage(
                        image = im, srcOffset = IntOffset.Zero, srcSize = IntSize(im.width, im.height),
                        dstOffset = IntOffset(gx.toInt(), (t.y - gh / 2f).toInt()),
                        dstSize = IntSize(gw.toInt(), gh.toInt()),
                        alpha = a, filterQuality = FilterQuality.None
                    )
                }
                gx += widths[i]
            }
        }
    }

    // bombe : onde de choc (centrée sur le vaisseau, espace monde)
    if (g.bombWave >= 0f) {
        val maxR = hypot(w, h)
        val r = g.bombWave * maxR
        val a = (1f - g.bombWave)
        drawCircle(CYAN_HOT.copy(alpha = a * 0.5f), radius = r,
            center = Offset(g.px, g.py), style = androidx.compose.ui.graphics.drawscope.Stroke(width = g.u * 3f))
        drawCircle(Color.White.copy(alpha = a * 0.35f), radius = r * 0.82f,
            center = Offset(g.px, g.py), style = androidx.compose.ui.graphics.drawscope.Stroke(width = g.u * 1.6f))
    }
    // champ de force autour du vaisseau pendant l'explosion de la bombe
    if (g.bombShield > 0f) {
        val a = (g.bombShield / 1.7f).coerceIn(0f, 1f)
        val r = g.u * 9.5f * (1f + 0.06f * sin(g.bombShield * 22f))
        drawCircle(CYAN.copy(alpha = 0.14f * a), radius = r, center = Offset(g.px, g.py))
        drawCircle(CYAN_HOT.copy(alpha = 0.6f * a), radius = r,
            center = Offset(g.px, g.py), style = androidx.compose.ui.graphics.drawscope.Stroke(width = g.u * 1f))
        drawCircle(Color.White.copy(alpha = 0.45f * a), radius = r * 0.8f,
            center = Offset(g.px, g.py), style = androidx.compose.ui.graphics.drawscope.Stroke(width = g.u * 0.5f))
    }
    }   // fin espace monde (textes flottants + effets vaisseau)

    // flash blanc de bombe (plein écran)
    if (g.bombFlash > 0f) {
        drawRect(Color.White.copy(alpha = g.bombFlash * 0.55f), size = size)
    }
    // flash BREAK (plein écran)
    if (g.breakFlash > 0f) {
        drawRect(GOLD.copy(alpha = g.breakFlash * 0.25f), size = size)
    }
    // flash d'impact (boss détruit = blanc, joueur touché = rouge)
    if (g.flash > 0f) {
        drawRect(g.flashCol.copy(alpha = (g.flash * 0.55f).coerceAtMost(0.55f)), size = size)
    }
}

/** Sprite du vaisseau choisi (BRAINROT est dessiné via le logo, fallback ici). */
private fun shipSprite(ship: ShShip): Sprite = when (ship) {
    ShShip.VULCAN -> SPR_SHIP
    ShShip.SPREAD -> SPR_SHIP_SPREAD
    ShShip.LASER -> SPR_SHIP_LASER
    ShShip.BEE -> SPR_SHIP_SPREAD
    ShShip.BRAINROT -> SPR_SHIP
}

// Pinceau des textes flottants : créé une fois (il était réalloué à chaque frame).
private val shmupTextPaint by lazy {
    android.graphics.Paint().apply {
        isAntiAlias = true
        strokeJoin = android.graphics.Paint.Join.ROUND
        textAlign = android.graphics.Paint.Align.CENTER
    }
}

private fun DrawScope.drawIntoCanvas2(g: ShmupGame) {
    if (g.texts.isEmpty()) return
    drawIntoCanvas { c ->
        val paint = shmupTextPaint
        paint.typeface = shmupPixelTypeface
        for (t in g.texts) {
            if (t.powerup || t.coin) continue          // rendus via sprite/glyphes (voir drawGame)
            val a = (t.life / 0.9f).coerceIn(0f, 1f)
            paint.textSize = g.u * 4.4f
            // jamais coupé par le bord de l'écran (« SQUAD BONUS +1 » près d'un bord)
            val half = paint.measureText(t.text) / 2f + g.u
            val tx = if (half * 2f >= size.width) g.camX + size.width / 2f
                     else t.x.coerceIn(g.camX + half, g.camX + size.width - half)
            // contour sombre puis remplissage : le texte reste lisible sur tous les décors
            paint.style = android.graphics.Paint.Style.STROKE
            paint.strokeWidth = g.u * 0.95f
            paint.color = android.graphics.Color.argb((a * 215).toInt(), 10, 6, 18)
            c.nativeCanvas.drawText(t.text, tx, t.y, paint)
            paint.style = android.graphics.Paint.Style.FILL
            paint.color = android.graphics.Color.argb(
                (a * 255).toInt(),
                (t.color.red * 255).toInt(), (t.color.green * 255).toInt(), (t.color.blue * 255).toInt()
            )
            c.nativeCanvas.drawText(t.text, tx, t.y, paint)
        }
    }
}

private fun DrawScope.drawCircleGlow(x: Float, y: Float, r: Float, color: Color) {
    drawCircle(color.copy(alpha = 0.22f), radius = r * 2.4f, center = Offset(x, y))
    drawCircle(color, radius = r, center = Offset(x, y))
    drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.45f, center = Offset(x, y))
}

// Pièce en pixel-art : rebord sombre, face en dégradé (lumière en haut-gauche),
// pip central embossé. Rendue avec une largeur qui oscille → effet « pièce qui tourne ».
private val PS_COIN = PSprite(listOf(
    "...#####...",
    ".##HHLLD##.",
    ".#HHLLMMD#.",
    "#HHLLMMMDD#",
    "#HLLMMMMDD#",
    "#HLLMDMMDD#",
    "#HLLMMMMDD#",
    "#HDLMMMMDD#",
    ".#DDLMMDD#.",
    ".##DDDDD##.",
    "...#####..."
))

// Gemme taillée « brillant » : couronne claire (table), ceinture large, pavillon en pointe.
// W = éclat blanc, H reflet, L clair, M teinte, D ombre, # contour.
private val PS_GEM = PSprite(listOf(
    "...#####...",
    "..#WLHLW#..",
    ".#HLLWLLH#.",
    "#HLLMWMLLD#",
    "#LLMMWMMLD#",
    ".#LMMWMMD#.",
    ".#DLMWMLD#.",
    "..#DLWLD#..",
    "..#DDMDD#..",
    "...#DLD#...",
    "....#D#...."
))

// Lingot d'or brillant (trapèze empilé).
private val PS_INGOT = PSprite(listOf(
    "...#####...",
    "..#HHHHH#..",
    ".#HLLLLLD#.",
    "#HLLMMMLLD#",
    "#LMMMMMMMD#",
    "#DDDDDDDDD#",
    ".#########."
))

private fun DrawScope.drawCoin(x: Float, y: Float, u: Float, t: Float, value: Int,
                              coinImg: ImageBitmap? = null, gemImg: ImageBitmap? = null,
                              treImg: ImageBitmap? = null) {
    val base = coinColor(value)
    // Sprites IA validés : un design DÉDIÉ par valeur (treImg) sinon pièce/gemme générique, taille par tier.
    val img = treImg ?: if (value <= 5) coinImg else gemImg
    if (img != null) {
        val sz = u * (5.2f + when (value) { 1 -> 0f; 5 -> 0.6f; 10 -> 1.0f; 20 -> 1.4f; 50 -> 1.9f; else -> 2.5f })
        drawCircle(base.copy(alpha = 0.22f), radius = sz * 0.55f, center = Offset(x, y))
        drawSpriteImg(img, x, y + sin(t * 4f) * u * 0.4f, sz, rot180 = false, tint = null, flash = false)
        return
    }
    when (value) {
        1, 5 -> drawSpinCoin(x, y, u, t, base)                    // pièces (argent / or)
        10, 20 -> drawGem(x, y, u, t, base, big = false)          // rubis / saphir
        50 -> drawIngot(x, y, u, t)                               // lingot d'or
        else -> drawGem(x, y, u, t, base, big = true)             // diamant
    }
}

/** Pièce pixel-art qui tourne (largeur qui oscille). */
private fun DrawScope.drawSpinCoin(x: Float, y: Float, u: Float, t: Float, base: Color) {
    val flip = kotlin.math.abs(sin(t * 5f)).coerceAtLeast(0.14f)
    val sp = PS_COIN
    val py = u * 0.52f
    val pxu = py * flip
    drawCircle(base.copy(alpha = 0.24f), radius = sp.h * py * 0.62f, center = Offset(x, y))
    val ox = x - sp.w * pxu / 2f
    val oy = y - sp.h * py / 2f
    for (r in 0 until sp.h) {
        val row = sp.rows[r]
        for (c in 0 until sp.w) {
            val ch = if (c < row.length) row[c] else '.'
            if (ch == '.') continue
            val col = shadeColor(ch, base) ?: continue
            drawRect(col, topLeft = Offset(ox + c * pxu, oy + r * py), size = Size(pxu + 0.7f, py + 0.7f))
        }
    }
    if (flip > 0.62f) {
        drawRect(Color.White.copy(alpha = 0.85f),
            topLeft = Offset(x - pxu * 1.1f, y - py * 2.6f), size = Size(pxu * 1.0f, py * 5.2f))
    }
}

/** Gemme taillée (rubis/saphir/diamant) : vrai sprite pixel-art facetté brillant + scintillement. */
private fun DrawScope.drawGem(x: Float, y: Float, u: Float, t: Float, base: Color, big: Boolean) {
    val sp = PS_GEM
    val flip = 0.5f + 0.5f * kotlin.math.abs(sin(t * 3.2f))     // rotation = largeur qui oscille
    val pixY = u * (if (big) 0.62f else 0.52f)
    val pixX = pixY * (0.55f + 0.45f * flip)
    // halo
    drawCircle(base.copy(alpha = if (big) 0.40f else 0.28f), radius = sp.h * pixY * 0.62f, center = Offset(x, y))
    val ox = x - sp.w * pixX / 2f
    val oy = y - sp.h * pixY / 2f
    for (r in 0 until sp.h) {
        val row = sp.rows[r]
        for (c in 0 until sp.w) {
            val ch = if (c < row.length) row[c] else '.'
            if (ch == '.') continue
            val col = shadeColor(ch, base) ?: continue
            drawRect(col, topLeft = Offset(ox + c * pixX, oy + r * pixY), size = Size(pixX + 0.7f, pixY + 0.7f))
        }
    }
    // scintillement en croix (éclat) synchronisé
    val gl = 0.5f + 0.5f * kotlin.math.abs(sin(t * 3.2f + 1.1f))
    if (gl > 0.72f) {
        val s = sp.h * pixY * 0.55f * gl
        drawRect(Color.White.copy(alpha = gl), topLeft = Offset(x - s * 0.06f, y - s), size = Size(s * 0.12f, s * 2f))
        drawRect(Color.White.copy(alpha = gl), topLeft = Offset(x - s, y - s * 0.06f), size = Size(s * 2f, s * 0.12f))
    }
}

/** Lingot d'or : vrai sprite pixel-art brillant qui oscille doucement + reflet qui balaie. */
private fun DrawScope.drawIngot(x: Float, y: Float, u: Float, t: Float) {
    val sp = PS_INGOT
    val pix = u * 0.62f
    drawCircle(GOLD.copy(alpha = 0.36f), radius = sp.w * pix * 0.6f, center = Offset(x, y))
    rotate(degrees = sin(t * 3f) * 4f, pivot = Offset(x, y)) {
        val ox = x - sp.w * pix / 2f
        val oy = y - sp.h * pix / 2f
        for (r in 0 until sp.h) {
            val row = sp.rows[r]
            for (c in 0 until sp.w) {
                val ch = if (c < row.length) row[c] else '.'
                if (ch == '.') continue
                val col = shadeColor(ch, GOLD) ?: continue
                drawRect(col, topLeft = Offset(ox + c * pix, oy + r * pix), size = Size(pix + 0.7f, pix + 0.7f))
            }
        }
        // reflet vertical qui balaie la barre
        val sweep = ox + (0.2f + 0.6f * (0.5f + 0.5f * sin(t * 2.5f))) * sp.w * pix
        drawRect(Color.White.copy(alpha = 0.7f), topLeft = Offset(sweep, oy + pix), size = Size(pix * 0.9f, sp.h * pix - pix * 2f))
    }
}

/**
 * Vague D — habillage 3D discret : crags (stages impairs) ou tours (stages pairs) qui
 * « survolent » depuis l'horizon vers le bas avec grossissement en perspective.
 * Contraintes (DA Crimson Sky) : uniquement sur les FLANCS (jamais sous le vaisseau),
 * très faible contraste, compatible avec les fonds image IA. La face latérale plus
 * sombre donne le volume ; l'alpha suit le réglage de luminosité du décor.
 */
private fun DrawScope.draw3DRelief(g: ShmupGame) {
    val w = size.width; val h = size.height
    val stage = g.level
    val building = stage % 2 == 0
    val bgI = com.goodbrainrot.app.Settings.bgIntensity.floatValue.coerceIn(0f, 1f)
    val baseA = 0.05f + 0.07f * (1f - bgI * 0.5f)   // décor lumineux -> relief encore plus discret
    val horizonY = h * 0.30f
    val col = g.theme.star
    val n = 5
    for (side in 0..1) {
        val dir = if (side == 0) -1f else 1f
        for (i in 0 until n) {
            val r1 = (((i + 1) * 48271 + side * 9349 + stage * 7919) and 0xffff) / 65535f
            val r2 = (((i + 7) * 16807 + side * 4241 + stage * 3571) and 0xffff) / 65535f
            val speed = 0.05f + 0.05f * r1
            val t = ((g.bgScroll * speed + i.toFloat() / n + r1) % 1f + 1f) % 1f
            val prog = t * t * (0.4f + 0.6f * t)                 // lent à l'horizon, rapide en bas
            val s = 0.12f + 0.88f * prog                          // échelle perspective
            val cx = w / 2f
            val x = cx + dir * w * (0.20f + 0.30f * r2) * (0.35f + 0.65f * prog)
            val y = horizonY + (h * 1.18f - horizonY) * prog
            val bw = w * 0.11f * (0.7f + 0.6f * r1) * s
            val bh = h * 0.17f * (0.8f + 0.8f * r2) * s
            val a = (baseA * (0.35f + 0.65f * prog)).coerceAtMost(0.16f)
            val front = col.copy(alpha = a)
            val flank = col.copy(alpha = a * 0.45f)
            val sideW = bw * 0.30f * prog                         // face latérale visible côté centre
            if (building) {
                drawRect(front, topLeft = Offset(x - bw / 2f, y - bh), size = Size(bw, bh))
                val inner = x - dir * bw / 2f
                val p = Path()
                p.moveTo(inner, y - bh)
                p.lineTo(inner - dir * sideW, y - bh + bh * 0.06f)
                p.lineTo(inner - dir * sideW, y + bh * 0.06f)
                p.lineTo(inner, y)
                p.close()
                drawPath(p, flank)
                // arête de toit à peine plus claire pour accrocher la perspective
                drawRect(col.copy(alpha = a * 1.4f), topLeft = Offset(x - bw / 2f, y - bh), size = Size(bw, bh * 0.045f))
            } else {
                val p = Path()
                p.moveTo(x - bw / 2f, y)
                p.lineTo(x, y - bh)
                p.lineTo(x + bw / 2f, y)
                p.close()
                drawPath(p, front)
                val f = Path()                                    // versant côté centre, plus sombre
                f.moveTo(x, y - bh)
                f.lineTo(x - dir * bw / 2f, y)
                f.lineTo(x - dir * (bw / 2f + sideW), y + bh * 0.05f)
                f.close()
                drawPath(f, flank)
            }
        }
    }
}

/**
 * Décor de relief en parallax : 2-3 couches de silhouettes (montagnes ou bâtiments selon
 * le stage) qui défilent vers le bas, à TRÈS faible contraste pour ne jamais masquer
 * les balles/ennemis. Purement procédural (pas d'image).
 */
private fun DrawScope.drawParallaxTerrain(g: ShmupGame) {
    val w = size.width; val h = size.height
    val stage = g.level
    val building = stage % 2 == 0
    val cols = 9
    val cw = w / cols
    for (layer in 0..1) {
        val speed = if (layer == 0) 0.045f else 0.09f
        val period = h * 0.62f
        val baseOff = (g.bgScroll * speed * h) % period
        val col = g.theme.star.copy(alpha = if (layer == 0) 0.055f else 0.10f)
        for (rep in 0..2) {
            val topY = baseOff + (rep - 1) * period
            if (building) {
                for (c in 0 until cols) {
                    val rnd = (((c + 3) * 92837 + layer * 131 + stage * 71) and 0xffff) / 65535f
                    val bh = period * (0.22f + rnd * 0.5f)
                    drawRect(col, topLeft = Offset(c * cw + cw * 0.12f, topY - bh), size = Size(cw * 0.76f, bh))
                    // quelques "fenêtres" à peine visibles
                    drawRect(col.copy(alpha = col.alpha * 1.6f),
                        topLeft = Offset(c * cw + cw * 0.34f, topY - bh * 0.7f), size = Size(cw * 0.12f, bh * 0.5f))
                }
            } else {
                val path = Path()
                path.moveTo(0f, topY + period)
                path.lineTo(0f, topY)
                for (c in 0..cols) {
                    val rnd = (((c + 1) * 92837 + layer * 131 + stage * 71) and 0xffff) / 65535f
                    val peak = topY - period * (0.18f + rnd * 0.42f)
                    path.lineTo(c * cw, peak)
                    if (c < cols) path.lineTo((c + 0.5f) * cw, topY - period * 0.04f)
                }
                path.lineTo(w, topY); path.lineTo(w, topY + period); path.close()
                drawPath(path, col)
            }
        }
    }
}

private val PS_MEGA = PSprite(listOf(
    "...WWWW...",
    "..W#YY#W..",
    ".W#YWWY#W.",
    "W#YW##WY#W",
    "W#YW##WY#W",
    "W#YWWWWY#W",
    ".W#YYYY#W.",
    "..W#YY#W..",
    "...WWWW..."
))

/** Gros canon fixe (destructible) qui tire vers le bas. */
private fun DrawScope.drawCannon(e: Enemy, u: Float, spr: ShSprites) {
    val x = e.x; val y = e.y
    val flash = e.hitFlash > 0f
    // Destructible IA (validé) : dessine le sprite + barre de PV, sinon le canon procédural.
    val cimg = e.spriteImg
    if (cimg != null) {
        drawSpriteImg(cimg, x, y, u * 14f, rot180 = false, tint = null, flash = flash)
        val fr = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
        drawRect(Color(0xAA000000), topLeft = Offset(x - u * 6f, y - u * 8f), size = Size(u * 12f, u * 1.1f))
        drawRect(if (fr > 0.4f) ORANGE else CRIM, topLeft = Offset(x - u * 6f, y - u * 8f), size = Size(u * 12f * fr, u * 1.1f))
        return
    }
    val base = if (flash) Color.White else Color(0xFF3A3F4A)
    val baseL = if (flash) Color.White else Color(0xFF556070)
    drawCircle(base, radius = u * 6f, center = Offset(x, y - u * 1.5f))
    drawRect(baseL, topLeft = Offset(x - u * 6f, y - u * 3f), size = Size(u * 12f, u * 3f))
    drawRect(if (flash) Color.White else Color(0xFF23272F), topLeft = Offset(x - u * 2f, y - u * 1f), size = Size(u * 4f, u * 7f)) // tube
    drawRect(Color(0xFFFF7A2A), topLeft = Offset(x - u * 2f, y + u * 5.5f), size = Size(u * 4f, u * 1.3f)) // bouche
    drawCircle(Color(0xFF8A94A6), radius = u * 0.7f, center = Offset(x - u * 3.5f, y - u * 1.5f))
    drawCircle(Color(0xFF8A94A6), radius = u * 0.7f, center = Offset(x + u * 3.5f, y - u * 1.5f))
    val frac = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
    drawRect(Color(0xAA000000), topLeft = Offset(x - u * 6f, y - u * 7f), size = Size(u * 12f, u * 1.1f))
    drawRect(if (frac > 0.4f) ORANGE else CRIM, topLeft = Offset(x - u * 6f, y - u * 7f), size = Size(u * 12f * frac, u * 1.1f))
}

private fun DrawScope.drawPowerUp(x: Float, y: Float, u: Float, mega: Boolean = false, t: Float = 0f,
                                  giant: Boolean = false, blackhole: Boolean = false,
                                  puImg: ImageBitmap? = null, bhImg: ImageBitmap? = null,
                                  giantImg: ImageBitmap? = null, megaImg: ImageBitmap? = null) {
    if (blackhole) {
        // Tourbillon (trou noir) : sprite IA qui tourne, sinon spirale procédurale.
        if (bhImg != null) {
            val pl = 1f + 0.08f * sin(t * 6f)
            drawCircle(Color(0xFF7A3CE0).copy(alpha = 0.22f), radius = u * 7.5f * pl, center = Offset(x, y))
            rotate(t * 110f, pivot = Offset(x, y)) {
                drawSpriteImg(bhImg, x, y, u * 11f * pl, rot180 = false, tint = null, flash = false)
            }
            return
        }
        // Trou noir : disque noir cerné d'un anneau qui tourne (spirale d'accrétion violette/cyan).
        val pulse = 1f + 0.08f * sin(t * 6f)
        for (k in 5 downTo 1) {
            val rr = u * (2.2f + k * 1.4f) * pulse
            val a = 0.10f + 0.10f * k
            drawCircle(Color(0xFF7A3CE0).copy(alpha = a * 0.5f), radius = rr, center = Offset(x, y),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = u * 0.8f))
        }
        // bras de spirale
        for (k in 0..3) {
            val a = t * 4f + k * 1.57f
            val rr = u * 5.2f
            drawCircle(CYAN_HOT.copy(alpha = 0.7f), radius = u * 0.7f,
                center = Offset(x + cos(a) * rr, y + sin(a) * rr))
        }
        drawCircle(Color(0xFF120018), radius = u * 3.4f * pulse, center = Offset(x, y))
        drawCircle(Color(0xFF3A0A5A), radius = u * 3.4f * pulse, center = Offset(x, y),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = u * 0.7f))
        return
    }
    if (giant) {
        val pulse = 1f + 0.16f * sin(t * 8f)
        // Sprite IA validé (halo + flèches d'expansion conservés), sinon capsule procédurale.
        if (giantImg != null) {
            drawCircle(CYAN.copy(alpha = 0.28f), radius = u * 9f * pulse, center = Offset(x, y))
            drawCircle(Color.White.copy(alpha = 0.20f), radius = u * 6.5f * pulse, center = Offset(x, y))
            drawSpriteImg(giantImg, x, y, u * 11f * pulse, rot180 = false, tint = null, flash = false)
            for (k in 0..3) {
                val a = t * 2.4f + k * 1.57f
                val d = u * (6.5f + 1.2f * sin(t * 8f))
                drawRect(CYAN.copy(alpha = 0.85f),
                    topLeft = Offset(x + cos(a) * d - u * 0.5f, y + sin(a) * d - u * 0.5f), size = Size(u, u))
            }
            return
        }
        // Item géant : capsule cyan/blanche « + » qui pulse fort, halo large + flèches d'expansion.
        drawCircle(CYAN.copy(alpha = 0.28f), radius = u * 9f * pulse, center = Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.20f), radius = u * 6.5f * pulse, center = Offset(x, y))
        val s = u * 5.4f * pulse
        drawRect(CYAN_HOT, topLeft = Offset(x - s / 2, y - s / 2), size = Size(s, s))
        drawRect(Color.White, topLeft = Offset(x - s * 0.16f, y - s * 0.46f), size = Size(s * 0.32f, s * 0.92f))
        drawRect(Color.White, topLeft = Offset(x - s * 0.46f, y - s * 0.16f), size = Size(s * 0.92f, s * 0.32f))
        // flèches d'expansion aux 4 coins (indiquent « grandir »)
        for (k in 0..3) {
            val a = t * 2.4f + k * 1.57f
            val d = u * (6.5f + 1.2f * sin(t * 8f))
            drawRect(CYAN.copy(alpha = 0.85f),
                topLeft = Offset(x + cos(a) * d - u * 0.5f, y + sin(a) * d - u * 0.5f), size = Size(u, u))
        }
        return
    }
    if (mega) {
        // MÉGA power-up : capsule pixel-art dorée qui pulse, halo arc-en-ciel + étincelles.
        val pulse = 1f + 0.12f * sin(t * 7f)
        val rainbow = Color.hsv((t * 90f) % 360f, 0.7f, 1f)
        drawCircle(rainbow.copy(alpha = 0.30f), radius = u * 8.5f * pulse, center = Offset(x, y))
        drawCircle(Color.White.copy(alpha = 0.25f), radius = u * 6f * pulse, center = Offset(x, y))
        // Sprite IA valide (halo arc-en-ciel conserve), sinon capsule procedurale.
        if (megaImg != null) {
            drawSpriteImg(megaImg, x, y, u * 11f * pulse, rot180 = false, tint = null, flash = false)
            return
        }
        val sp = PS_MEGA
        val pix = u * 1.1f * pulse
        val ox = x - sp.w * pix / 2f; val oy = y - sp.h * pix / 2f
        for (r in 0 until sp.h) {
            val row = sp.rows[r]
            for (c in 0 until sp.w) {
                val ch = if (c < row.length) row[c] else '.'
                if (ch == '.') continue
                val col = when (ch) {
                    'W' -> rainbow                       // contour arc-en-ciel animé
                    '#' -> Color(0xFF5A3A00)
                    'Y' -> GOLD
                    else -> Color.White
                }
                drawRect(col, topLeft = Offset(ox + c * pix, oy + r * pix), size = Size(pix + 0.7f, pix + 0.7f))
            }
        }
        // étincelles qui tournent
        for (k in 0..3) {
            val a = t * 3f + k * 1.57f
            drawRect(Color.White, topLeft = Offset(x + cos(a) * u * 6f - u * 0.4f, y + sin(a) * u * 6f - u * 0.4f), size = Size(u * 0.8f, u * 0.8f))
        }
        return
    }
    // Power-up : sprite IA validé (halo cyan pulsé), sinon cube vert « + ».
    if (puImg != null) {
        val pl = 1f + 0.10f * sin(t * 5f)
        drawCircle(CYAN.copy(alpha = 0.22f), radius = u * 6.8f * pl, center = Offset(x, y))
        drawSpriteImg(puImg, x, y, u * 10f * pl, rot180 = false, tint = null, flash = false)
        return
    }
    val s = u * 4f
    drawCircle(GREEN.copy(alpha = 0.28f), radius = s * 1.4f, center = Offset(x, y))
    drawRect(GREEN, topLeft = Offset(x - s / 2, y - s / 2), size = Size(s, s))
    drawRect(Color(0xFF0A3015), topLeft = Offset(x - s * 0.18f, y - s * 0.42f), size = Size(s * 0.36f, s * 0.84f))
    drawRect(Color(0xFF0A3015), topLeft = Offset(x - s * 0.42f, y - s * 0.18f), size = Size(s * 0.84f, s * 0.36f))
}

/** Obstacle : mur de briques ou bâtiment (fenêtres) — pixel-art, s'assombrit en s'abîmant. */
private fun DrawScope.drawObstacle(o: Obstacle, u: Float) {
    val x = o.x; val y = o.y
    val flash = o.hitFlash > 0f
    val dmg = 1f - (o.hp.toFloat() / o.maxHp).coerceIn(0f, 1f)   // 0 intact -> 1 en ruine
    // Sprite destructible IA (rôle « bloc ») : tuilé verticalement, teinte de dégâts. Sinon briques.
    val sImg = o.spriteImg
    if (sImg != null) {
        val left = x - o.halfW; val top = y - o.halfH
        val fw = o.halfW * 2f; val fh = o.halfH * 2f
        val n = max(1, (fh / fw).roundToInt())
        val cell = fh / n
        val filter = when {
            flash -> ColorFilter.tint(Color.White, BlendMode.SrcAtop)
            dmg > 0.05f -> ColorFilter.tint(Color(0xFF000000).copy(alpha = dmg * 0.5f), BlendMode.SrcAtop)
            else -> null
        }
        for (i in 0 until n) {
            drawImage(
                image = sImg,
                srcOffset = IntOffset.Zero, srcSize = IntSize(sImg.width, sImg.height),
                dstOffset = IntOffset(left.toInt(), (top + i * cell).toInt()),
                dstSize = IntSize(fw.toInt(), cell.toInt() + 1),
                colorFilter = filter, filterQuality = FilterQuality.None
            )
        }
        return
    }
    fun w(c: Color) = if (flash) Color.White else c
    val brick = o.kind == ObKind.WALL
    val base = if (brick) Color(0xFF9A5A34) else Color(0xFF5C6472)
    // fissuré = teinte qui fonce avec les dégâts
    val body = w(base.darken(dmg * 0.5f))
    val outline = w(base.darken(0.6f))
    val left = x - o.halfW; val top = y - o.halfH; val ww = o.halfW * 2; val hh = o.halfH * 2
    drawRect(outline, topLeft = Offset(left, top), size = Size(ww, hh))
    drawRect(body, topLeft = Offset(left + u * 0.5f, top + u * 0.5f), size = Size(ww - u, hh - u))
    // reflet haut
    drawRect(w(base.lighten(0.28f)), topLeft = Offset(left + u * 0.5f, top + u * 0.5f), size = Size(ww - u, u * 0.9f))
    if (brick) {
        // rangées de briques (joints sombres)
        var ry = top + u * 2f; var row = 0
        while (ry < top + hh - u) {
            drawRect(Color(0x55000000), topLeft = Offset(left + u * 0.5f, ry), size = Size(ww - u, u * 0.4f))
            val off = if (row % 2 == 0) 0f else o.halfW * 0.5f
            var rx = left + off
            while (rx < left + ww) {
                drawRect(Color(0x44000000), topLeft = Offset(rx, ry), size = Size(u * 0.4f, u * 2f))
                rx += o.halfW
            }
            ry += u * 2f; row++
        }
    } else {
        // fenêtres du bâtiment (allumées / éteintes)
        val cols = 2; val rows = 4
        val mw = ww * 0.7f; val mh = hh * 0.8f
        val gx = left + (ww - mw) / 2f; val gy = top + (hh - mh) / 2f
        val cw = mw / cols; val ch = mh / rows
        for (cc in 0 until cols) for (rr in 0 until rows) {
            val lit = ((cc + rr * 7 + o.x.toInt()) % 3) != 0
            val wc = if (lit) Color(0xFFFFE08A) else Color(0xFF20242E)
            drawRect(w(wc).copy(alpha = if (flash) 1f else 0.9f),
                topLeft = Offset(gx + cc * cw + cw * 0.18f, gy + rr * ch + ch * 0.18f),
                size = Size(cw * 0.64f, ch * 0.64f))
        }
    }
    // fissures quand bien abîmé
    if (dmg > 0.5f) {
        drawRect(Color(0xAA000000), topLeft = Offset(x - u * 0.3f, top + u), size = Size(u * 0.6f, hh - u * 2f))
        drawRect(Color(0xAA000000), topLeft = Offset(left + u * 2f, y), size = Size(ww - u * 4f, u * 0.5f))
    }
}

private fun DrawScope.drawFlame(x: Float, y: Float, u: Float) {
    val flick = Random.nextFloat() * u * 2f
    // panache lissé (dégradé jaune -> orange -> transparent)
    drawCircle(Color(0x66FF8A3D), radius = u * 2f, center = Offset(x, y + u * 4.5f + flick))
    drawCircle(Color(0xEEFFE94A), radius = u * 1.1f, center = Offset(x, y + u * 4f))
    drawCircle(Color.White.copy(alpha = 0.8f), radius = u * 0.5f, center = Offset(x, y + u * 3.6f))
}

// ---------------------------------------------------------------------------
// Rendu lissé façon shmup CAVE (vaisseaux / ennemis vectoriels ombrés)
// ---------------------------------------------------------------------------

private fun Color.lighten(f: Float) = Color(red + (1f - red) * f, green + (1f - green) * f, blue + (1f - blue) * f, alpha)
private fun Color.darken(f: Float) = Color(red * (1f - f), green * (1f - f), blue * (1f - f), alpha)
private fun Color.mix(o: Color, t: Float) =
    Color(red + (o.red - red) * t, green + (o.green - green) * t, blue + (o.blue - blue) * t, 1f)

/** 3 variantes de teinte pour les ennemis d'une même vague (variété visuelle). */
private fun tintVariant(base: Color, shade: Int): Color = when (shade) {
    0 -> base
    1 -> base.lighten(0.30f)
    else -> base.mix(ORANGE, 0.38f)
}

/** Plaque de blindage biseautée (contour sombre, face, reflet haut, ombre bas) — look pixel-art. */
private fun DrawScope.bevel(cx: Float, cy: Float, hw: Float, hh: Float, base: Color, b: Float) {
    drawRect(base.darken(0.72f), topLeft = Offset(cx - hw, cy - hh), size = Size(hw * 2, hh * 2))
    drawRect(base, topLeft = Offset(cx - hw + b, cy - hh + b), size = Size(hw * 2 - b * 2, hh * 2 - b * 2))
    drawRect(base.lighten(0.38f), topLeft = Offset(cx - hw + b, cy - hh + b), size = Size(hw * 2 - b * 2, b * 1.3f))
    drawRect(base.darken(0.42f), topLeft = Offset(cx - hw + b, cy + hh - b * 2.3f), size = Size(hw * 2 - b * 2, b * 1.3f))
}

// Silhouettes (nez en haut, y négatif). x,y alternés en unités.
private val CRAFT_WIDE = floatArrayOf(
    0f, -9f, 2.5f, -3f, 2.5f, 1f, 8.5f, 4f, 3f, 4.5f, 3f, 8f, 0f, 6f, -3f, 8f, -3f, 4.5f, -8.5f, 4f, -2.5f, 1f, -2.5f, -3f
)
private val CRAFT_SHARP = floatArrayOf(
    0f, -10f, 1.6f, -3f, 2f, 1f, 6.5f, 5f, 2.5f, 5.5f, 2.5f, 8f, 0f, 6.5f, -2.5f, 8f, -2.5f, 5.5f, -6.5f, 5f, -2f, 1f, -1.6f, -3f
)

/** Chasseur vectoriel ombré. pointUp=false pour un ennemi (nez vers le bas). */
private fun DrawScope.drawCraft(cx: Float, cy: Float, s: Float, base: Color, canopy: Color,
                                pointUp: Boolean, sharp: Boolean, flash: Boolean = false, engine: Boolean = true) {
    val pts = if (sharp) CRAFT_SHARP else CRAFT_WIDE
    val d = if (pointUp) 1f else -1f
    val path = Path()
    var i = 0
    while (i < pts.size) {
        val x = cx + pts[i] * s
        val y = cy + d * pts[i + 1] * s
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        i += 2
    }
    path.close()
    drawCircle(base.copy(alpha = 0.18f), radius = s * 9f, center = Offset(cx, cy))
    val body = if (flash) Color.White else base
    val topY = cy - d * s * 10f
    val botY = cy + d * s * 8f
    drawPath(path, Brush.linearGradient(
        listOf(body.lighten(0.4f), body, body.darken(0.5f)),
        start = Offset(cx, topY), end = Offset(cx, botY)
    ), style = Fill)
    drawPath(path, (if (flash) Color.White else base.darken(0.65f)).copy(alpha = 0.9f), style = Stroke(width = s * 0.55f))
    if (!flash) {
        val cyp = cy - d * s * 2.5f
        drawCircle(canopy.darken(0.15f), radius = s * 2.1f, center = Offset(cx, cyp))
        drawCircle(canopy.lighten(0.55f), radius = s * 1.0f, center = Offset(cx - s * 0.5f, cyp - s * 0.5f))
    }
    if (engine) {
        val ey = cy + d * s * 7.8f
        drawCircle(Color(0x66FF8A3D), radius = s * 2.4f + Random.nextFloat() * s, center = Offset(cx, ey))
        drawCircle(Color(0xFFFFF3B0), radius = s * 1.1f, center = Offset(cx, ey))
    }
}

/** Couleur du vaisseau joueur (teinte de base du sprite ombré). */
private fun shipColors(ship: ShShip): Color = when (ship) {
    ShShip.VULCAN -> CRIM
    ShShip.SPREAD -> GREEN
    ShShip.LASER -> CYAN
    ShShip.BEE -> GOLD
    ShShip.BRAINROT -> Color(0xFFF4AFC9)
}

// ---------------------------------------------------------------------------
// Rendu pixel-art NET et détaillé (façon CAVE 97/98) : sprites ombrés à partir
// d'une couleur de base + balles « perles ». Aucun flou/bloom.
// ---------------------------------------------------------------------------

private fun shadeColor(ch: Char, base: Color): Color? = when (ch) {
    '#' -> base.darken(0.80f)   // contour quasi noir teinté
    'D' -> base.darken(0.45f)   // ombre
    'M' -> base                 // teinte
    'L' -> base.lighten(0.30f)  // clair
    'H' -> base.lighten(0.62f)  // reflet
    'C' -> CYAN                 // verrière
    'c' -> CYAN.darken(0.40f)
    'O' -> ORANGE               // réacteur
    'Y' -> GOLD
    'W' -> Color.White
    else -> null
}

private class PSprite(val rows: List<String>) { val w = rows.maxOf { it.length }; val h = rows.size }

private fun DrawScope.drawShaded(sp: PSprite, cx: Float, cy: Float, pixel: Float, base: Color, flash: Boolean) {
    val ox = cx - sp.w * pixel / 2f
    val oy = cy - sp.h * pixel / 2f
    for (r in 0 until sp.h) {
        val row = sp.rows[r]
        for (c in 0 until sp.w) {
            val ch = if (c < row.length) row[c] else '.'
            if (ch == '.') continue
            val color = if (flash) Color.White else (shadeColor(ch, base) ?: continue)
            drawRect(color, topLeft = Offset(ox + c * pixel, oy + r * pixel), size = Size(pixel + 0.7f, pixel + 0.7f))
        }
    }
}

// --- Sprites PNG (assets CC0 Kenney « Pixel Shmup ») ---
private class ShSprites(
    val red: ImageBitmap, val green: ImageBitmap, val blue: ImageBitmap, val bee: ImageBitmap,
    val enemyA: ImageBitmap, val enemyB: ImageBitmap,
    // Boss : sprites générés (assortis aux illustrations d'inter-stage)
    val mini: ImageBitmap,
    val b1: ImageBitmap, val b2: ImageBitmap, val b3: ImageBitmap,
    val b4: ImageBitmap, val b5: ImageBitmap,
    val stageBg: ArtList,
    // Items IA validés (nullable) : power-up, tourbillon (trou noir), pièce, gemme
    val itemPu: ImageBitmap? = null, val itemBh: ImageBitmap? = null,
    val coin: ImageBitmap? = null, val gem: ImageBitmap? = null,
    // Trésors par valeur (1/5/10/20/50/100) : sprite dédié si dispo
    val treasures: Map<Int, ImageBitmap> = emptyMap(),
    // Item géant (grossissement) et bombe : sprites IA validés (nullable)
    val itemGiant: ImageBitmap? = null, val itemBomb: ImageBitmap? = null,
    // Texte « POWER UP » (sprite IA flottant au ramassage d'un power-up)
    val putext: ImageBitmap? = null,
    // Croc de serpent (projectile du boss serpent) : sprite oriente vers la droite (est) par defaut,
    // pivote en jeu selon la direction de tir.
    val fang: ImageBitmap? = null,
    // Power-up MAX (full power) : sprite IA valide.
    val itemMega: ImageBitmap? = null,
    // Explosions IA (petites -> grosses) : tirees au sort a chaque explosion.
    // Police des montants de pieces : glyphes 0..9 puis $ (indices 0..10).
    val coinFont: List<ImageBitmap> = emptyList(),
    // Projectiles ennemis (sprites IA) : assignés aléatoirement aux ennemis pour la variété
    val projSprites: List<ImageBitmap> = emptyList(),
    // Vague C : variantes de phase des boss (index 0..4 = stage 1..5), nullables.
    // p2 = abîmé (33-66 % PV), p3 = monstrueux (< 33 % PV).
    val bossP2: List<ImageBitmap?> = emptyList(),
    val bossP3: List<ImageBitmap?> = emptyList()
)

/** Sprites propres à un stage. */
private class ShStageArt(val midBoss: List<ImageBitmap>, val enemies: List<ImageBitmap>, val cannons: List<ImageBitmap>)

/** Fonds de stage, dans l'ordre des niveaux. */
private val SH_BGS = listOf(R.drawable.cs_bg1, R.drawable.cs_bg2, R.drawable.cs_bg3, R.drawable.cs_bg4, R.drawable.cs_bg5, R.drawable.cs_bg6)

/** Illustrations plein écran (5 Mo chacune) : décodées un peu avant leur écran, puis libérées. */
private val SH_ARTS = listOf(
    R.drawable.cs_mascot, R.drawable.cs_intro, R.drawable.cs_menu, R.drawable.cs_gameover, R.drawable.cs_victory,
    R.drawable.cs_stage1, R.drawable.cs_stage2, R.drawable.cs_stage3, R.drawable.cs_stage4, R.drawable.cs_stage5, R.drawable.cs_stage6,
    R.drawable.cs_win1, R.drawable.cs_win2, R.drawable.cs_win3, R.drawable.cs_win4, R.drawable.cs_win5, R.drawable.cs_win6
)
private fun shArt(id: Int): Int = SH_ARTS.indexOf(id)
private fun shStageArt(level: Int): Int = shArt(R.drawable.cs_stage1) + level.coerceIn(1, 6) - 1
private fun shWinArt(level: Int): Int = shArt(R.drawable.cs_win1) + level.coerceIn(1, 6) - 1
private val LocalShArts = androidx.compose.runtime.staticCompositionLocalOf<ArtList?> { null }

/** L'illustration n° [i] si elle est prête (sinon null, et elle apparaîtra en fondu). */
@Composable
private fun shArtOrNull(i: Int): ImageBitmap? = LocalShArts.current?.getOrNull(i)

/** L'illustration n° [i], tout de suite : préparée d'avance, ou à défaut décodée sur place. */
@Composable
private fun shArtNow(i: Int): ImageBitmap {
    val arts = LocalShArts.current
    val res = LocalContext.current.resources
    return remember(i) { arts?.getOrNull(i) ?: ImageBitmap.imageResource(res, SH_ARTS[i]) }
}

/** Décode [ids] en parallèle, hors du fil principal. */
private suspend fun decodeAll(ctx: android.content.Context, ids: Collection<Int>): Map<Int, ImageBitmap> = kotlinx.coroutines.coroutineScope {
    val res = ctx.resources
    ids.distinct().map { id -> async(ArtDecoder) { id to (decodeArt(res, id) ?: ImageBitmap.imageResource(res, id)) } }.awaitAll().toMap()
}

private suspend fun loadShStage(ctx: android.content.Context, level: Int): ShStageArt {
    fun ids(prefix: String, maxN: Int) = (1..maxN).map { ctx.drawableId("$prefix${level}_$it") }.filter { it != 0 }
    val mid = ids("cs_mb_s", 8); val en = ids("cs_en_s", 16); val ds = ids("cs_ds_s", 6)
    val m = decodeAll(ctx, mid + en + ds)
    return ShStageArt(mid.map { m.getValue(it) }, en.map { m.getValue(it) }, ds.map { m.getValue(it) })
}

/** Sprites communs à tous les stages. */
private suspend fun loadShSprites(ctx: android.content.Context, stageBg: ArtList): ShSprites {
    // projectiles ennemis (cs_proj_1..24), police des pièces (cs_pf_0..10), phases des boss (boss_s{n}_p2 / _p3) : ceux qui existent
    val proj = (1..24).map { ctx.drawableId("cs_proj_$it") }.filter { it != 0 }
    val font = (0..10).map { ctx.drawableId("cs_pf_$it") }.filter { it != 0 }
    val p2 = (1..5).map { ctx.drawableId("boss_s${it}_p2") }
    val p3 = (1..5).map { ctx.drawableId("boss_s${it}_p3") }
    val treasures = mapOf(1 to R.drawable.cs_tres1, 5 to R.drawable.cs_tres5, 10 to R.drawable.cs_tres10,
        20 to R.drawable.cs_tres20, 50 to R.drawable.cs_tres50, 100 to R.drawable.cs_tres100)
    val single = listOf(
        R.drawable.ship_red, R.drawable.ship_green, R.drawable.ship_blue, R.drawable.ship_bee, R.drawable.enemy_a, R.drawable.enemy_b,
        R.drawable.miniboss_s, R.drawable.boss_s1, R.drawable.boss_s2, R.drawable.boss_s3, R.drawable.boss_s4, R.drawable.boss_s5,
        R.drawable.cs_item_pu, R.drawable.cs_item_bh, R.drawable.cs_coin, R.drawable.cs_gem, R.drawable.cs_geant, R.drawable.cs_bomb,
        R.drawable.cs_putext, R.drawable.cs_fang, R.drawable.cs_mpu
    )
    val m = decodeAll(ctx, single + treasures.values + (proj + font + p2 + p3).filter { it != 0 })
    fun img(id: Int) = m.getValue(id)
    return ShSprites(
        img(R.drawable.ship_red), img(R.drawable.ship_green), img(R.drawable.ship_blue), img(R.drawable.ship_bee),
        img(R.drawable.enemy_a), img(R.drawable.enemy_b), img(R.drawable.miniboss_s),
        img(R.drawable.boss_s1), img(R.drawable.boss_s2), img(R.drawable.boss_s3), img(R.drawable.boss_s4), img(R.drawable.boss_s5),
        stageBg,
        itemPu = img(R.drawable.cs_item_pu), itemBh = img(R.drawable.cs_item_bh), coin = img(R.drawable.cs_coin), gem = img(R.drawable.cs_gem),
        treasures = treasures.mapValues { img(it.value) },
        itemGiant = img(R.drawable.cs_geant), itemBomb = img(R.drawable.cs_bomb), putext = img(R.drawable.cs_putext),
        fang = img(R.drawable.cs_fang), itemMega = img(R.drawable.cs_mpu),
        coinFont = font.map { img(it) }, projSprites = proj.map { img(it) },
        bossP2 = p2.map { m[it] }, bossP3 = p3.map { m[it] }
    )
}

private fun playerDrawableRes(ship: ShShip): Int = when (ship) {
    ShShip.VULCAN -> R.drawable.ship_red
    ShShip.SPREAD -> R.drawable.ship_green
    ShShip.BEE -> R.drawable.ship_bee
    else -> R.drawable.ship_blue
}

private fun playerImg(s: ShSprites, ship: ShShip): ImageBitmap = when (ship) {
    ShShip.VULCAN -> s.red
    ShShip.SPREAD -> s.green
    ShShip.BEE -> s.bee
    else -> s.blue
}

private const val PROJ_SKULL = 18   // cs_proj_19 = crâne rouge (anneau de rage)

/** Dessine un sprite PNG (pixel net) centré, avec rotation 180° optionnelle et teinte. */
private fun DrawScope.drawSpriteImg(img: ImageBitmap, cx: Float, cy: Float, dst: Float,
                                    rot180: Boolean, tint: Color?, flash: Boolean) {
    val half = dst / 2f
    val filter = when {
        flash -> ColorFilter.tint(Color.White, BlendMode.SrcAtop)
        tint != null -> ColorFilter.tint(tint, BlendMode.Modulate)
        else -> null
    }
    val body = {
        drawImage(
            image = img,
            srcOffset = IntOffset.Zero, srcSize = IntSize(img.width, img.height),
            dstOffset = IntOffset((cx - half).toInt(), (cy - half).toInt()),
            dstSize = IntSize(dst.toInt(), dst.toInt()),
            colorFilter = filter, filterQuality = FilterQuality.None
        )
    }
    if (rot180) rotate(180f, pivot = Offset(cx, cy)) { body() } else body()
}

/** Projectile « trou noir / tourbillon » : spirale d'accrétion qui tourne (rappelle l'ancien item). */
private fun DrawScope.drawVortex(x: Float, y: Float, r: Float, color: Color, t: Float) {
    val pulse = 1f + 0.1f * sin(t * 8f)
    drawCircle(color.copy(alpha = 0.18f), radius = r * 1.7f * pulse, center = Offset(x, y))
    for (k in 0..2) {
        val a = t * 6f + k * 2.094f
        val rr = r * 0.95f
        drawCircle(color.lighten(0.25f), radius = r * 0.42f, center = Offset(x + cos(a) * rr, y + sin(a) * rr))
        drawCircle(Color.White.copy(alpha = 0.85f), radius = r * 0.2f, center = Offset(x + cos(a) * rr, y + sin(a) * rr))
    }
    drawCircle(Color(0xFF120018), radius = r * 0.66f * pulse, center = Offset(x, y))
    drawCircle(color.lighten(0.35f), radius = r * 0.66f * pulse, center = Offset(x, y),
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = r * 0.16f))
}

/** Projectile « dent de serpent » (crochet incurvé pointu), orienté dans le sens du déplacement. */
private fun DrawScope.drawFang(x: Float, y: Float, r: Float, color: Color, angle: Float) {
    rotate(degrees = angle * 180f / PI.toFloat() + 90f, pivot = Offset(x, y)) {
        val wdt = r * 1.15f; val hgt = r * 2.8f
        // corps du crochet (contour sombre)
        val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(x - wdt, y + hgt * 0.42f)
            quadraticBezierTo(x - wdt * 0.35f, y - hgt * 0.25f, x, y - hgt * 0.62f)   // flanc gauche -> pointe
            quadraticBezierTo(x + wdt * 0.55f, y - hgt * 0.1f, x + wdt, y + hgt * 0.42f) // flanc droit
            close()
        }
        drawPath(body, color.darken(0.45f))
        // émail (face claire) + reflet
        val face = androidx.compose.ui.graphics.Path().apply {
            moveTo(x - wdt * 0.62f, y + hgt * 0.34f)
            quadraticBezierTo(x - wdt * 0.2f, y - hgt * 0.18f, x - wdt * 0.02f, y - hgt * 0.5f)
            quadraticBezierTo(x + wdt * 0.3f, y - hgt * 0.05f, x + wdt * 0.5f, y + hgt * 0.34f)
            close()
        }
        drawPath(face, Color.White)
        drawPath(face, color.copy(alpha = 0.28f))
    }
}

// --- Sprites détaillés (top-lit : reflets en haut-gauche, ombres en bas-droite) ---

private val PS_SHIP = PSprite(listOf(
    "       WW       ",
    "      #MM#      ",
    "      #HM#      ",
    "     #MLLM#     ",
    "     #MCCM#     ",
    "    #MHCCMM#    ",
    "    #MLCCLM#    ",
    "   #MHLCCLMD#   ",
    "   #MMLCCLMD#   ",
    "  #MHMLCCLMMD#  ",
    "  #MHMMCCMMMD#  ",
    " #MDMMMCCMMMDD# ",
    "#MDMMMMMMMMMMDD#",
    "##DMMMMMMMMMMD##",
    " ##DMMMMMMMMD## ",
    "  #DMMDMMDMMD#  ",
    "   #DOO..OOD#   ",
    "    YO....OY    "
))

private val PS_DRONE = PSprite(listOf(
    "..#MMMMM#..",
    ".#MHMMMDM#.",
    "#MHMMMMMDM#",
    "#MMMWWWMMM#",
    "#MMWCcCWMM#",
    "#DMMWWWMMD#",
    ".#DMMMMMD#.",
    "..#DMMMD#..",
    "...#MDM#...",
    "....#D#...."
))

private val PS_INTER = PSprite(listOf(
    "...#MMM#...",
    "..#MHMDM#..",
    ".#MMMMMMM#.",
    ".#MMWCWMM#.",
    "#MMMWWWMMM#",
    "#DM#MMM#MD#",
    "..#MMMMM#..",
    "...#MMM#...",
    "..#D#.#D#..",
    ".#D#...#D#."
))

// --- bosses procéduraux (blocs pixel) ---

// --- Palette phases : la carrosserie chauffe (bleu/froid -> orange -> rouge critique) ---
private val PHASE_RED = Color(0xFFFF2A1E)
private val EMBER = Color(0xFFFFD24A)
private val SCORCH = Color(0xCC120309)

/**
 * Boss/mini-boss dessiné à partir d'un vrai sprite pixel-art, avec 3 phases visibles :
 * teinte qui chauffe (intact → orange → rouge) + dégâts progressifs (brûlures, fissure,
 * cœur exposé, braises, flicker), point faible, halo, barre de vie.
 */
private fun DrawScope.drawImageBoss(img: ImageBitmap, e: Enemy, u: Float, dstU: Float,
                                    rot180: Boolean, goldTint: Boolean, showBar: Boolean,
                                    tint: Color? = null, camX: Float = 0f,
                                    imgDamaged: ImageBitmap? = null, imgMonster: ImageBitmap? = null) {
    val x = e.x; val y = e.y
    val frac = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
    val phase = when { frac > 0.66f -> 0; frac > 0.33f -> 1; else -> 2 }
    val crit = phase == 2
    // Vague C : sprite IA de phase si disponible (intact -> abîmé -> monstrueux)
    val phaseImg = when (phase) { 2 -> imgMonster ?: imgDamaged; 1 -> imgDamaged; else -> null }
    val useImg = phaseImg ?: img
    // Flash d'impact en STROBE léger (sinon, sous le laser continu, le boss restait
    // tout blanc en permanence) : semi-transparent + clignotement.
    val flash = (e.hitFlash > 0f && ((e.t * 24).toInt() % 3 == 0)) || (crit && Random.nextFloat() < 0.10f)
    val dw = u * dstU
    val dh = dw * useImg.height / useImg.width
    // halo qui chauffe avec la phase
    val aura = if (goldTint) GOLD else when (phase) { 0 -> CYAN; 1 -> ORANGE; else -> PHASE_RED }
    drawCircle(aura.copy(alpha = 0.10f + phase * 0.05f), radius = dw * 0.6f, center = Offset(x, y))
    // teinte : intact → chauffe (seulement si PAS de sprite de phase dédié) ;
    // or pour le true last ; éclair BLANC DOUX à l'impact
    val filter = when {
        flash -> ColorFilter.tint(Color(0x9BFFFFFF), BlendMode.SrcAtop)
        goldTint -> ColorFilter.tint(Color(0xFFF2C64E), BlendMode.Modulate)
        phaseImg != null -> null   // le sprite de phase porte déjà les dégâts
        phase == 2 -> ColorFilter.tint(Color(0xFFFF8866), BlendMode.Modulate)
        phase == 1 -> ColorFilter.tint(Color(0xFFFFC8A8), BlendMode.Modulate)
        tint != null -> ColorFilter.tint(tint, BlendMode.Modulate)   // teinte de variante (mini-boss)
        else -> null
    }
    val body = {
        drawImage(
            image = useImg,
            srcOffset = IntOffset.Zero, srcSize = IntSize(useImg.width, useImg.height),
            dstOffset = IntOffset((x - dw / 2f).toInt(), (y - dh / 2f).toInt()),
            dstSize = IntSize(dw.toInt(), dh.toInt()),
            colorFilter = filter, filterQuality = FilterQuality.None
        )
    }
    if (rot180) rotate(180f, pivot = Offset(x, y)) { body() } else body()
    // Dégâts : plus de « carré noir » de brûlure plaqué sur le sprite (l'utilisateur le voyait comme un bug
    // d'affichage). En phase critique : seulement de petites braises qui scintillent + fumée douce.
    if (crit) {
        drawCircle(Color(0xFF444444).copy(alpha = 0.25f + 0.1f * sin(e.t * 6f)), radius = dw * 0.16f, center = Offset(x - dw * 0.12f, y - dh * 0.35f - (e.t * 9f % 1f) * dh * 0.2f))
        repeat(3) {
            val ex = x + (Random.nextFloat() - 0.5f) * dw * 0.7f
            val ey = y + (Random.nextFloat() - 0.5f) * dh * 0.6f
            drawRect(EMBER, topLeft = Offset(ex, ey), size = Size(dw * 0.025f, dw * 0.025f))
        }
    }
    // Barre de vie ancrée à l'ÉCRAN : on annule le décalage caméra (vague B).
    if (showBar) translate(camX, 0f) { drawBossBar(e, u) }
}

private fun DrawScope.drawMiniBoss(e: Enemy, u: Float, spr: ShSprites, camX: Float = 0f) {
    // Echelle LIVE (option Taille mid-boss 100..1000%) : lue chaque frame -> le mid-boss a l'ecran
    // se redimensionne des qu'on change le reglage.
    // L'echelle est deja bakee dans e.radius au spawn -> le rendu suit le rayon (sprite recadre
    // qui remplit le cadre => la creature visible = la taille attendue).
    val img = e.spriteImg
    if (img != null) {
        drawImageBoss(img, e, u, dstU = e.radius * 2.2f / u, rot180 = false,
            goldTint = false, showBar = true, tint = null, camX = camX)
    } else {
        drawImageBoss(spr.mini, e, u, dstU = e.radius * 2.2f / u, rot180 = false,
            goldTint = false, showBar = true, tint = miniBossTintOf(e.variant), camX = camX)
    }
}

private fun DrawScope.drawBoss(e: Enemy, u0: Float, spr: ShSprites, level: Int, showBar: Boolean = true, camX: Float = 0f) {
    // Un sprite par niveau, assorti à l'illustration d'inter-stage (nez déjà vers le bas).
    val idx = level.coerceIn(1, 5) - 1
    val p2 = spr.bossP2.getOrNull(idx)
    val p3 = spr.bossP3.getOrNull(idx)
    if (e.trueLast) {
        drawImageBoss(spr.b5, e, u0 * 1.2f, 40f, rot180 = false, goldTint = true, showBar = showBar,
            camX = camX, imgDamaged = spr.bossP2.getOrNull(4), imgMonster = spr.bossP3.getOrNull(4))
        return
    }
    val img = when (level) { 1 -> spr.b1; 2 -> spr.b2; 3 -> spr.b3; 4 -> spr.b4; else -> spr.b5 }
    drawImageBoss(img, e, u0, 36f, rot180 = false, goldTint = false, showBar = showBar,
        camX = camX, imgDamaged = p2, imgMonster = p3)
}

/** Rayon laser continu façon DoDonPachi : cœur blanc, corps cyan, halo, flare et impact. */
private fun DrawScope.drawLaserBeam(g: ShmupGame) {
    val px = g.px
    val u = g.u
    val noseY = g.py - u * 5f
    val topY = g.laserHitY                 // s'arrête sur l'ennemi touché (0 = haut de l'écran)
    // Faisceau LARGE, LISSE et légèrement ONDULANT (façon DoDonPachi) : glow translucide
    // (les balles ennemies restent visibles au travers) + cœur brillant.
    val half = g.laserHalf
    // Ondulation UNIQUEMENT au niveau max, SYMÉTRIQUE (le faisceau s'élargit/rétrécit au
    // même endroit, centre fixe) et légère (~25 % de l'amplitude précédente).
    val wave = g.power >= 8
    val wamp = 0.13f
    val freq = 0.010f
    val ph = g.laserT * 2.0f
    fun wf(yy: Float): Float = if (wave) (1f + wamp * sin(yy * freq + ph)) else 1f
    fun ribbon(y0: Float, y1: Float, baseHw: Float): androidx.compose.ui.graphics.Path {
        val p = androidx.compose.ui.graphics.Path()
        val n = 46
        for (i in 0..n) {
            val yy = y0 + (y1 - y0) * i / n
            if (i == 0) p.moveTo(px - baseHw * wf(yy), yy) else p.lineTo(px - baseHw * wf(yy), yy)
        }
        for (i in n downTo 0) {
            val yy = y0 + (y1 - y0) * i / n
            p.lineTo(px + baseHw * wf(yy), yy)
        }
        p.close(); return p
    }
    fun beam(y0: Float, y1: Float) {
        if (y1 <= y0) return
        drawPath(ribbon(y0, y1, half * 1.9f), CYAN.copy(alpha = 0.16f))    // halo externe translucide
        drawPath(ribbon(y0, y1, half * 1.15f), CYAN.copy(alpha = 0.42f))  // glow
        drawPath(ribbon(y0, y1, half * 0.68f), CYAN_HOT.copy(alpha = 0.9f)) // corps
        drawPath(ribbon(y0, y1, half * 0.30f), Color.White)               // cœur brillant
    }
    if (topY < noseY) beam(topY, noseY)                    // vers le HAUT
    if (g.power >= 8) beam(g.py + u * 4f, size.height)     // vers le BAS (niveau max)
    // gerbe d'impact douce
    if (g.laserHitY > 0f) {
        val pulse = 1f + 0.2f * sin(g.laserT * 18f)
        drawCircle(CYAN.copy(alpha = 0.45f), radius = half * 1.7f * pulse, center = Offset(px, topY))
        drawCircle(Color.White, radius = half * 0.85f * pulse, center = Offset(px, topY))
    }
    // muzzle flare au nez
    drawCircle(CYAN.copy(alpha = 0.4f), radius = half * 1.4f, center = Offset(px, noseY))
    drawCircle(Color.White, radius = half * 0.7f, center = Offset(px, noseY))
}

private fun DrawScope.drawBossBar(e: Enemy, u: Float) {
    val frac = (e.hp.toFloat() / e.maxHp).coerceIn(0f, 1f)
    val hit = e.barHit.coerceIn(0f, 1f)
    // à droite du bouton retour (elle passait dessous), fine et arrondie ; elle enfle un peu à chaque coup
    val left = 64.dp.toPx()
    val barW = size.width - left - 14.dp.toPx()
    val barH = 11.dp.toPx() * (1f + 0.22f * hit)
    val top = 19.dp.toPx() - (barH - 11.dp.toPx()) / 2f
    val r = CornerRadius(barH / 2f, barH / 2f)
    val pad = 2.5.dp.toPx()
    val frame = CornerRadius(barH / 2f + pad, barH / 2f + pad)
    // secousse : forte au moment du coup, amortie en un cinquième de seconde
    translate(sin(e.t * 95f) * hit * 3.4.dp.toPx(), cos(e.t * 71f) * hit * 2.2.dp.toPx()) {
        drawRoundRect(Color(0xE60A0612), Offset(left - pad, top - pad), Size(barW + pad * 2, barH + pad * 2), frame)
        drawRoundRect(Color(0xFF3A1020), Offset(left, top), Size(barW, barH), r)
        // vie « fantôme » : ce que le boss vient de perdre reste clair un instant, puis fond
        if (e.barLag > frac + 0.002f) {
            drawRoundRect(Color(0xFFFFF4D0), Offset(left, top), Size((barW * e.barLag).coerceAtLeast(barH), barH), r)
        }
        val base = if (frac > 0.5f) CRIM else if (frac > 0.25f) ORANGE else GOLD
        val c = lerp(base, Color.White, hit * 0.85f)       // la barre blanchit sous les coups
        if (frac > 0.01f) {
            val fw = (barW * frac).coerceAtLeast(barH)
            drawRoundRect(
                Brush.verticalGradient(listOf(lerp(c, Color.White, 0.55f), c, lerp(c, Color.Black, 0.35f * (1f - hit))), startY = top, endY = top + barH),
                Offset(left, top), Size(fw, barH), r
            )
            drawRoundRect(Color.White.copy(alpha = 0.35f), Offset(left + barH * 0.4f, top + barH * 0.16f), Size((fw - barH * 0.8f).coerceAtLeast(0f), barH * 0.20f), r)
        }
        // repères de phase (50 % et 25 %)
        for (k in 1..2) {
            drawRect(Color(0xCC0A0612), Offset(left + barW * k * 0.25f - 1.dp.toPx(), top), Size(2.dp.toPx(), barH))
        }
        drawRoundRect(Color.White.copy(alpha = 0.55f + 0.45f * hit), Offset(left - pad, top - pad), Size(barW + pad * 2, barH + pad * 2), frame,
            style = Stroke(width = (1f + 1.2f * hit).dp.toPx()))
        if (hit > 0.02f) {
            drawRoundRect(Color.White.copy(alpha = 0.35f * hit), Offset(left - pad * 2.2f, top - pad * 2.2f), Size(barW + pad * 4.4f, barH + pad * 4.4f),
                CornerRadius(barH / 2f + pad * 2.2f, barH / 2f + pad * 2.2f), style = Stroke(width = 2.5.dp.toPx()), blendMode = BlendMode.Plus)
        }
    }
}

// ---------------------------------------------------------------------------
// Sprites pixel (grille de caractères)
// ---------------------------------------------------------------------------

private class Sprite(val rows: List<String>, val palette: Map<Char, Color>) {
    val w = rows.maxOf { it.length }
    val h = rows.size
}

private fun DrawScope.drawSprite(sp: Sprite, cx: Float, cy: Float, pixel: Float, glow: Color, flash: Boolean) {
    drawCircle(glow.copy(alpha = 0.16f), radius = max(sp.w, sp.h) * pixel * 0.6f, center = Offset(cx, cy))
    val ox = cx - sp.w * pixel / 2f
    val oy = cy - sp.h * pixel / 2f
    for (r in 0 until sp.h) {
        val row = sp.rows[r]
        for (c in 0 until sp.w) {
            val ch = if (c < row.length) row[c] else '.'
            if (ch == '.') continue
            val color = if (flash) Color.White else (sp.palette[ch] ?: continue)
            drawRect(color, topLeft = Offset(ox + c * pixel, oy + r * pixel), size = Size(pixel + 0.6f, pixel + 0.6f))
        }
    }
}

/** Vaisseau « héros » détaillé (affiché en grand sur l'écran de félicitations). */
private val SPR_HERO = Sprite(
    listOf(
        "       WW       ",
        "      KRRK      ",
        "      KRRK      ",
        "     KRLLRK     ",
        "     KRCCRK     ",
        "    KRRCCRRK    ",
        "    KRLCCLRK    ",
        "   KRRLCCLRRK   ",
        "   KRRLCCLRRK   ",
        "  KRRRLCCLRRRK  ",
        "  KRRRRCCRRRRK  ",
        " KRrRRRCCRRRrRK ",
        "KRrRRRRRRRRRRrRK",
        "KKrRRRRRRRRRRrKK",
        " KKrRRRRRRRRrKK ",
        "  KGRRrRRrRRGK  ",
        "   KGOO  OOGK   ",
        "    YO    OY    "
    ),
    mapOf(
        'K' to Color(0xFF240610), 'R' to CRIM, 'r' to Color(0xFF9E2238),
        'L' to Color(0xFFFF89A2), 'C' to CYAN, 'W' to Color.White,
        'O' to ORANGE, 'Y' to GOLD, 'G' to Color(0xFF3A3550)
    )
)

private val SPR_SHIP = Sprite(
    listOf(
        "....A....",
        "...AAA...",
        "...BCB...",
        "..BBBBB..",
        ".BBBCBBB.",
        "BBBBBBBBB",
        "BB.BBB.BB",
        "D..BBB..D",
        "....D...."
    ),
    mapOf('A' to CYAN_HOT, 'B' to CRIM, 'C' to CYAN, 'D' to ORANGE)
)

// SPREAD : ailes larges, vert → couvre l'écran
private val SPR_SHIP_SPREAD = Sprite(
    listOf(
        "....A....",
        "...ACA...",
        "..GGCGG..",
        ".GGGGGGG.",
        "GGGGGGGGG",
        "GG.GGG.GG",
        "G.G.G.G.G",
        "...G.G...",
        "..E...E.."
    ),
    mapOf('A' to CYAN_HOT, 'G' to GREEN, 'C' to Color.White, 'E' to ORANGE)
)

// LASER : fuselage étroit et pointu, cyan → tir concentré
private val SPR_SHIP_LASER = Sprite(
    listOf(
        "....A....",
        "....A....",
        "...ACA...",
        "...BCB...",
        "..BBCBB..",
        "..BB.BB..",
        ".B.BBB.B.",
        "...B.B...",
        "....E...."
    ),
    mapOf('A' to CYAN_HOT, 'B' to CYAN, 'C' to Color.White, 'E' to ORANGE)
)

private val SPR_DRONE = Sprite(
    listOf(
        "PP...PP",
        "PPP.PPP",
        ".PPPPP.",
        ".PWWWP.",
        "..PPP..",
        "..P.P..",
        ".P...P."
    ),
    mapOf('P' to PURPLE, 'W' to PINK)
)

private val SPR_INTER = Sprite(
    listOf(
        "...R...",
        "..RRR..",
        ".RRYRR.",
        "RRRRRRR",
        "RR.R.RR",
        ".R.R.R.",
        ".R...R."
    ),
    mapOf('R' to ORANGE, 'Y' to GOLD)
)

// --- Ennemis uniques par niveau (2 à 5). Le niveau 1 réutilise SPR_DRONE/SPR_INTER. ---

private val SPR_DRONE_2 = Sprite(listOf(
    ".G.G.G.", "GGGGGGG", ".GGWGG.", "GGWWWGG", ".GGWGG.", "G.GGG.G", ".G...G."
), mapOf('G' to E_GRN, 'W' to E_LIME))
private val SPR_INTER_2 = Sprite(listOf(
    "..W.W..", ".WGGGW.", "WGGGGGW", "WGGYGGW", ".WGGGW.", "..WGW..", "...W..."
), mapOf('G' to E_GRN, 'W' to E_LIME, 'Y' to GOLD))

private val SPR_DRONE_3 = Sprite(listOf(
    "...B...", "..BBB..", ".BBWBB.", "BBWWWBB", ".BBWBB.", "..BBB..", "...B..."
), mapOf('B' to E_ICE, 'W' to E_ICEW))
private val SPR_INTER_3 = Sprite(listOf(
    "...B...", "..BWB..", ".BWWWB.", "BBWBWBB", ".B.B.B.", ".B...B.", "B.....B"
), mapOf('B' to E_ICE, 'W' to E_ICEW))

private val SPR_DRONE_4 = Sprite(listOf(
    "R.RRR.R", ".RRRRR.", "RRWWWRR", "RWYYYWR", "RRWWWRR", ".RRRRR.", "R..R..R"
), mapOf('R' to E_LAVA, 'W' to E_LAVADK, 'Y' to E_LYEL))
private val SPR_INTER_4 = Sprite(listOf(
    "...Y...", "..YRY..", ".YRRRY.", "RRRYRRR", "R.RRR.R", ".R.R.R.", "R..R..R"
), mapOf('R' to E_LAVA, 'Y' to E_LYEL))

private val SPR_DRONE_5 = Sprite(listOf(
    ".V.V.V.", "VVVVVVV", "VVMWMVV", "VMWWWMV", "VVMWMVV", ".VVVVV.", "..V.V.."
), mapOf('V' to E_VIO, 'M' to E_MAG, 'W' to Color.White))
private val SPR_INTER_5 = Sprite(listOf(
    "M.....M", "MM...MM", "MVV.VVM", "MVVWVVM", "MVV.VVM", ".MVVVM.", "..M.M.."
), mapOf('V' to E_VIO, 'M' to E_MAG, 'W' to Color.White))

/** Thème visuel d'un niveau : fond, étoiles et ennemis propres. */
private class LevelTheme(
    val bg: List<Color>, val star: Color,
    val drone: Sprite, val inter: Sprite,
    val droneColor: Color, val interColor: Color
)

private val LEVEL_THEMES = listOf(
    // 1 — Crépuscule cramoisi
    LevelTheme(listOf(Color(0xFF1A0716), Color(0xFF2A0A22), Color(0xFF090512)), Color.White,
        SPR_DRONE, SPR_INTER, PURPLE, ORANGE),
    // 2 — Jungle toxique
    LevelTheme(listOf(Color(0xFF07160C), Color(0xFF0C2A16), Color(0xFF04120A)), E_LIME,
        SPR_DRONE_2, SPR_INTER_2, E_GRN, E_LIME),
    // 3 — Glacier
    LevelTheme(listOf(Color(0xFF07101E), Color(0xFF0C1E3A), Color(0xFF040A16)), E_ICEW,
        SPR_DRONE_3, SPR_INTER_3, E_ICE, E_ICE),
    // 4 — Magma
    LevelTheme(listOf(Color(0xFF1E0A06), Color(0xFF320E08), Color(0xFF120503)), Color(0xFFFFC28A),
        SPR_DRONE_4, SPR_INTER_4, E_LAVA, E_LAVA),
    // 5 — Vide violet
    LevelTheme(listOf(Color(0xFF120620), Color(0xFF1E0A34), Color(0xFF08040F)), Color(0xFFE6B8FF),
        SPR_DRONE_5, SPR_INTER_5, E_VIO, E_MAG),
    // 6 — Doré (caché) : recycle les ennemis, thème or/noir
    LevelTheme(listOf(Color(0xFF141006), Color(0xFF241A06), Color(0xFF0A0803)), Color(0xFFFFE9A0),
        SPR_DRONE_5, SPR_INTER_4, GOLD, E_LYEL)
)

private fun levelTheme(level: Int): LevelTheme = LEVEL_THEMES[(level - 1).coerceIn(0, LEVEL_THEMES.size - 1)]

// ---------------------------------------------------------------------------
// HUD & overlays (Compose)
// ---------------------------------------------------------------------------

private val HUD_INK = Color(0xFF0A0612)

/**
 * Texte du HUD : dégradé vertical, contour sombre arrondi et ombre portée — lisible sur tous les décors.
 * (BasicText : le Text Material imposerait sa couleur par-dessus le dégradé.)
 */
@Composable
private fun HudText(
    text: String, size: androidx.compose.ui.unit.TextUnit, top: Color, bottom: Color,
    modifier: Modifier = Modifier, family: FontFamily = Arcade,
    spacing: androidx.compose.ui.unit.TextUnit = 0.sp, alpha: Float = 1f
) {
    val outline = with(androidx.compose.ui.platform.LocalDensity.current) { (size.value * 0.17f).dp.toPx() }
    Box(modifier) {
        androidx.compose.foundation.text.BasicText(
            text = text, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                color = HUD_INK.copy(alpha = 0.92f * alpha), fontFamily = family, fontSize = size, letterSpacing = spacing,
                drawStyle = Stroke(width = outline, join = androidx.compose.ui.graphics.StrokeJoin.Round)
            )
        )
        androidx.compose.foundation.text.BasicText(
            text = text, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.verticalGradient(listOf(top, bottom)), alpha = alpha,
                fontFamily = family, fontSize = size, letterSpacing = spacing,
                shadow = androidx.compose.ui.graphics.Shadow(Color(0x99000000), Offset(0f, outline * 0.9f), outline)
            )
        )
    }
}

/** Nombre à chiffres de largeur fixe (le score ne tremble pas quand il défile) ; zéros de tête estompés. */
@Composable
private fun HudNumber(value: Int, digits: Int, size: androidx.compose.ui.unit.TextUnit, top: Color, bottom: Color) {
    val text = value.coerceAtLeast(0).toString().padStart(digits, '0')
    val lead = text.indexOfFirst { it != '0' }.let { if (it < 0) text.length - 1 else it }
    Row {
        text.forEachIndexed { i, ch ->
            Box(modifier = Modifier.width((size.value * 0.66f).dp), contentAlignment = Alignment.Center) {
                HudText(ch.toString(), size, top, bottom, alpha = if (i < lead) 0.38f else 1f)
            }
        }
    }
}

@Composable
private fun ShmupHud(score: Int, lives: Int, mult: Int, power: Int, bombs: Int, coins: Int, level: Int, mode: ShMode, bossFrac: Float) {
    val boss = bossFrac >= 0f
    // Hors boss, le bloc de gauche se range à droite du bouton retour ; face au boss, la barre de vie
    // occupe la première ligne et tout le HUD descend dessous.
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = if (boss) 54.dp else 9.dp, start = if (boss) 14.dp else 62.dp, end = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            // étiquette de niveau
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0x99090613))
                    .border(1.dp, CYAN.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                androidx.compose.foundation.text.BasicText(
                    text = if (level >= 6) "STAGE ★" else "STAGE $level/$LAST_LEVEL",
                    style = androidx.compose.ui.text.TextStyle(color = CYAN, fontFamily = PixelHud, fontSize = 11.sp, letterSpacing = 1.4.sp)
                )
            }
            Box(modifier = Modifier.padding(top = 1.dp)) {
                HudNumber(score, 7, 27.sp, Color.White, Color(0xFFB9ECFF))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // pièce dessinée (pas de glyphe « $ »)
                Canvas(modifier = Modifier.size(15.dp)) {
                    val r = size.minDimension / 2f
                    drawCircle(HUD_INK, r)
                    drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFF3A0), GOLD, Color(0xFFC98A12))), r * 0.84f)
                    drawCircle(Color(0xFFB07A10), r * 0.50f, style = Stroke(width = r * 0.14f))
                    drawCircle(Color.White.copy(alpha = 0.75f), r * 0.16f, center = Offset(center.x - r * 0.34f, center.y - r * 0.36f))
                }
                HudText("$coins", 16.sp, Color(0xFFFFF3A0), GOLD, modifier = Modifier.padding(start = 5.dp))
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            if (mode.scored) {
                val hot = mult >= 4
                HudText("×$mult", 28.sp, if (hot) Color(0xFFFFF7B0) else Color(0xFFFFD0E4), if (hot) Color(0xFFFFB02E) else PINK)
            }
            // Un cœur dessiné par vie, jusqu'à 9 ; au-delà de 5 ils rétrécissent pour tenir sur une ligne à 360 dp.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                val n = if (mode.scored) lives.coerceIn(0, 9) else 1
                val hs = if (n > 5) 14.dp else 19.dp
                repeat(n) { HudHeart(Modifier.padding(start = 2.dp).size(hs)) }
                if (!mode.scored) HudText("∞", 20.sp, Color.White, Color(0xFFFFC2CE), modifier = Modifier.padding(start = 4.dp))
            }
            // Barre de POWER : 8 crans inclinés, dorés quand elle est pleine
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 5.dp)) {
                val full = power >= 8
                androidx.compose.foundation.text.BasicText(
                    text = if (full) "MAX" else "POWER",
                    style = androidx.compose.ui.text.TextStyle(
                        color = if (full) GOLD else GREEN, fontFamily = PixelHud, fontSize = 10.sp, letterSpacing = 1.2.sp,
                        shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
                    )
                )
                Canvas(modifier = Modifier.padding(start = 6.dp).size(width = 86.dp, height = 11.dp)) {
                    val seg = 8
                    val skew = size.height * 0.55f
                    val gap = size.width * 0.03f
                    val sw = (size.width - skew - gap * (seg - 1)) / seg
                    for (i in 0 until seg) {
                        val x0 = i * (sw + gap)
                        val path = Path().apply {
                            moveTo(x0 + skew, 0f); lineTo(x0 + skew + sw, 0f)
                            lineTo(x0 + sw, size.height); lineTo(x0, size.height); close()
                        }
                        if (i < power.coerceIn(0, seg)) {
                            val c = if (full) GOLD else GREEN
                            drawPath(path, Brush.verticalGradient(listOf(lerp(c, Color.White, 0.55f), c, lerp(c, Color.Black, 0.30f))))
                        } else {
                            drawPath(path, Color(0x66090613))
                        }
                        drawPath(path, if (i < power) HUD_INK.copy(alpha = 0.85f) else Color(0x55FFFFFF), style = Stroke(width = 1.dp.toPx()))
                    }
                }
            }
        }
    }
}

/** Cœur de vie dessiné : dégradé cramoisi, contour sombre, reflet. */
@Composable
private fun HudHeart(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.94f)
            cubicTo(w * -0.12f, h * 0.52f, w * 0.10f, h * -0.02f, w * 0.5f, h * 0.28f)
            cubicTo(w * 0.90f, h * -0.02f, w * 1.12f, h * 0.52f, w * 0.5f, h * 0.94f)
            close()
        }
        drawPath(path, HUD_INK, style = Stroke(width = w * 0.20f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFF8FA3), CRIM, CRIM_DARK)))
        drawCircle(Color.White.copy(alpha = 0.70f), w * 0.09f, center = Offset(w * 0.30f, h * 0.30f))
    }
}

/**
 * Bombes en bas à gauche : UNE icône (carré à bords arrondis, sans compteur) par bombe disponible.
 * Toucher une icône déclenche une bombe. À zéro bombe, un emplacement grisé reste tapotable
 * (secours : sacrifice des vaisseaux-options au power 6).
 */
@Composable
private fun BombButton(bombs: Int, onBomb: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 10.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val n = bombs.coerceIn(0, 6)
            if (n == 0) {
                BombTile(active = false, onBomb = onBomb)
            } else {
                repeat(n) { BombTile(active = true, onBomb = onBomb) }
            }
        }
    }
}

/** Une case bombe : carré à bords arrondis, icône bombe pixel-art, sans texte. */
@Composable
private fun BombTile(active: Boolean, onBomb: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(shape)
            .background(if (active) GOLD.copy(alpha = 0.20f) else Color(0x16FFFFFF))
            .border(2.dp, if (active) GOLD else Color(0x44FFFFFF), shape)
            .clickableNoRipple { onBomb() },
        contentAlignment = Alignment.Center
    ) {
        // Sprite IA validé de la bombe (grisé/estompé si inactif).
        Image(
            painter = painterResource(R.drawable.cs_bomb),
            contentDescription = null,
            modifier = Modifier.size(34.dp),
            alpha = if (active) 1f else 0.4f,
            colorFilter = if (active) null else ColorFilter.tint(Color(0xFF8A8A8A), BlendMode.Modulate)
        )
    }
}

/** Bombe d'avion (aerial bomb) dessinée : ailettes en haut, corps + nez pointu, bande jaune. */
private fun DrawScope.drawAircraftBomb(active: Boolean) {
    val s = size.minDimension
    val body = if (active) Color(0xFF6E7A42) else Color(0xFF5A5A5A)
    val bodyD = if (active) Color(0xFF3E4622) else Color(0xFF3A3A3A)
    val fin = if (active) Color(0xFF8B995A) else Color(0xFF6A6A6A)
    // ailettes (haut)
    val finPath = Path().apply {
        moveTo(s * 0.22f, s * 0.05f); lineTo(s * 0.78f, s * 0.05f)
        lineTo(s * 0.63f, s * 0.32f); lineTo(s * 0.37f, s * 0.32f); close()
    }
    drawPath(finPath, fin)
    drawRect(bodyD, topLeft = Offset(s * 0.42f, s * 0.06f), size = Size(s * 0.035f, s * 0.26f))
    drawRect(bodyD, topLeft = Offset(s * 0.55f, s * 0.06f), size = Size(s * 0.035f, s * 0.26f))
    // corps + nez pointu
    val bodyPath = Path().apply {
        moveTo(s * 0.36f, s * 0.28f); lineTo(s * 0.64f, s * 0.28f)
        lineTo(s * 0.64f, s * 0.66f)
        quadraticBezierTo(s * 0.64f, s * 0.90f, s * 0.50f, s * 0.95f)
        quadraticBezierTo(s * 0.36f, s * 0.90f, s * 0.36f, s * 0.66f)
        close()
    }
    drawPath(bodyPath, body)
    drawRect(GOLD, topLeft = Offset(s * 0.36f, s * 0.42f), size = Size(s * 0.28f, s * 0.07f))     // bande jaune
    drawRect(Color.White.copy(alpha = 0.5f), topLeft = Offset(s * 0.40f, s * 0.30f), size = Size(s * 0.035f, s * 0.34f)) // reflet
}

/**
 * Séquence d'intro cinématique : mascotte (« un jeu GoodBrainRot ») → key visual
 * « Soleil rouge » en zoom lent → titre CRIMSON SKY qui claque avec flash + boom.
 * Toucher l'écran : passe à l'étape suivante / entre dans le menu.
 */
@Composable
private fun CinematicIntro(onDone: () -> Unit) {
    // Démarre au KEY VISUAL (l'écran « un jeu GoodBrainRot » est désormais montré à la FIN,
    // sur l'écran de remerciements, plutôt qu'au lancement).
    var step by remember { mutableIntStateOf(1) }   // 1 visuel, 2 titre
    var flash by remember { mutableFloatStateOf(0f) }

    // avancement automatique + impact sonore au titre
    LaunchedEffect(step) {
        when (step) {
            0 -> { shDelay(2100); step = 1 }
            1 -> { shDelay(2400); step = 2 }
            2 -> {
                Sfx.play("explosion_big", 1f, 0.85f)
                Haptics.heavy()
                flash = 1f
                while (flash > 0f) { shDelay(16); flash -= 0.06f }
            }
        }
    }

    // zoom lent « Ken Burns » du key visual
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "kb")
    val zoom by inf.animateFloat(
        1.03f, 1.16f,
        androidx.compose.animation.core.InfiniteRepeatableSpec(
            androidx.compose.animation.core.tween(7000, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "z"
    )
    // slam du titre (gros -> taille normale avec rebond)
    val titleScale by animateFloatAsState(
        targetValue = if (step >= 2) 1f else 3.4f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.38f, stiffness = 380f),
        label = "ts"
    )
    // clignotement du « touche pour commencer »
    val blink by inf.animateFloat(
        0.25f, 1f,
        androidx.compose.animation.core.InfiniteRepeatableSpec(
            androidx.compose.animation.core.tween(600, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "bl"
    )
    // fondu d'apparition de la mascotte
    val mascotIn by animateFloatAsState(if (step == 0) 1f else 0f,
        androidx.compose.animation.core.tween(500), label = "mi")

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black)
            .clickableNoRipple { if (step < 2) step = 2 else onDone() }
    ) {
        if (step >= 1) {
            ArtImage(shArtOrNull(shArt(R.drawable.cs_intro)), Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom })
            // vignettage léger pour asseoir le titre
            Box(modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color(0x66000000), Color.Transparent, Color(0x88000000)))))
        }
        if (step == 0 && mascotIn > 0.01f) {
            Column(
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = mascotIn },
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                ArtImage(shArtOrNull(shArt(R.drawable.cs_mascot)), Modifier.fillMaxWidth(0.55f).aspectRatio(1f).clip(RoundedCornerShape(24.dp)), contentScale = ContentScale.Fit)
                Text(stringResource(R.string.shmup_a_game_by), color = Color(0xFF9E8FB0), fontFamily = PixelHud,
                    fontSize = 15.sp, modifier = Modifier.padding(top = 20.dp))
                Text("GOODBRAINROT", color = Color(0xFFF4AFC9), fontFamily = PixelHud,
                    fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = 3.sp)
            }
        }
        if (step >= 2) {
            Column(
                modifier = Modifier.fillMaxSize().padding(bottom = 70.dp),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.graphicsLayer { scaleX = titleScale; scaleY = titleScale }
                ) {
                    // logo pixel-art 3D : dégradé métal chaud
                    ChromeText("CRIMSON",
                        listOf(Color(0xFFFFE9B0), Color(0xFFFF5A7A), CRIM, Color(0xFF64040F)),
                        34.sp, 2.sp)
                    Spacer(Modifier.height(8.dp))
                    ChromeText("SKY",
                        listOf(Color.White, Color(0xFFFFE08A), GOLD, Color(0xFF8A5400)),
                        34.sp, 8.sp)
                }
                // Numéro de version en gris, discret, sous le titre
                Text("v${com.goodbrainrot.app.BuildConfig.VERSION_NAME}", color = Color(0xFF8A8494),
                    fontFamily = PixelHud, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                Text(stringResource(R.string.shmup_tap_to_start), color = CYAN,
                    fontFamily = PixelHud, fontSize = 18.sp, modifier = Modifier.padding(top = 30.dp).graphicsLayer { alpha = blink })
            }
        }
        if (flash > 0f) {
            Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.coerceIn(0f, 1f))))
        }
    }
}

/**
 * Titre pixel-art 90s en fausse 3D : police d'arcade (Press Start 2P), extrudée
 * vers le bas-droite (empilement de copies sombres) + face en dégradé métallique.
 */
@Composable
private fun ChromeText(text: String, grad: List<Color>, fs: androidx.compose.ui.unit.TextUnit,
                       ls: androidx.compose.ui.unit.TextUnit) {
    Box(contentAlignment = Alignment.Center) {
        // profondeur 3D : copies décalées, de la plus lointaine (foncée) à la plus proche
        val depth = 7
        for (k in depth downTo 1) {
            val d = k.toFloat()
            val shade = 0.28f + (depth - k) * 0.045f   // les couches proches un peu plus claires
            Text(text, color = Color(0f, 0f, 0f, 1f).copy(red = 0.16f * shade, green = 0.02f * shade, blue = 0.06f * shade),
                fontFamily = Arcade, fontSize = fs * 1.5f, letterSpacing = ls, maxLines = 1, softWrap = false,
                modifier = Modifier.offset(x = (d * 0.7f).dp, y = (d * 1.0f).dp))
        }
        // face métallique en dégradé
        Text(text, fontFamily = Arcade, fontSize = fs * 1.5f, letterSpacing = ls, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.verticalGradient(grad)))
    }
}

/** Fond de menu : le hangar illustré + voile sombre pour la lisibilité de l'UI. */
@Composable
private fun MenuBackdrop() {
    ArtImage(shArtOrNull(shArt(R.drawable.cs_menu)), Modifier.fillMaxSize())
    Box(modifier = Modifier.fillMaxSize().background(
        Brush.verticalGradient(listOf(Color(0xB007060F), Color(0x7007060F), Color(0xC907060F)))))
}

// ---------------------------------------------------------------------------
// Écrans de fin (GAME OVER, HI-SCORES) : pièces communes
// ---------------------------------------------------------------------------

/**
 * Taille de texte donnée en dp. Ces deux écrans sont composés au dp près : le réglage « taille de police »
 * du téléphone ne doit ni couper un mot ni désaligner les colonnes.
 */
@Composable
private fun dpText(dp: Float): androidx.compose.ui.unit.TextUnit =
    with(androidx.compose.ui.platform.LocalDensity.current) { dp.dp.toSp() }

/** Horloge des effets, en secondes. Elle n'est lue qu'en phase de dessin : aucune recomposition par image. */
@Composable
private fun rememberFxClock(): androidx.compose.runtime.FloatState {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) withFrameNanos { now ->
            if (last != 0L && !shmupAppPaused) t.floatValue += ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
            last = now
        }
    }
    return t
}

/** Entrée en scène : passe de 0 à 1 après [delayMs] (en dépassant un peu si [bounce]), puis y reste. */
@Composable
private fun rememberEntrance(delayMs: Int, durMs: Int = 380, bounce: Boolean = false): androidx.compose.runtime.State<Float> {
    val a = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(delayMs.toLong())
        if (bounce) a.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.52f, stiffness = 420f))
        else a.animateTo(1f, androidx.compose.animation.core.tween(durMs, easing = androidx.compose.animation.core.FastOutSlowInEasing))
    }
    return a.asState()
}

/** L'élément monte à sa place en apparaissant, au fil de son entrée [p] (0 → 1). */
private fun Modifier.riseIn(p: () -> Float, from: androidx.compose.ui.unit.Dp = 28.dp): Modifier = graphicsLayer {
    val v = p()
    alpha = v.coerceIn(0f, 1f)
    translationY = (1f - v) * from.toPx()
}

/** Placement d'une illustration plein écran : coin haut-gauche et taille affichée, en pixels. */
private class ArtFrame(val left: Float, val top: Float, val w: Float, val h: Float) {
    fun x(fx: Float) = left + fx * w
    fun y(fy: Float) = top + fy * h
}

/**
 * Dessine [art] en couvrant tout l'écran, grossie de [zoom] (≥ 1), et amène le point ([focusX], [focusY])
 * de l'image au point ([atX], [atY]) de l'écran (en fractions) : on choisit ce que le texte laisse voir.
 * [gapBottom] = part de la hauteur qu'on accepte de laisser sans image en bas (sous un dégradé opaque).
 */
private fun DrawScope.drawArtCover(
    art: ImageBitmap, zoom: Float, focusX: Float, focusY: Float, atX: Float, atY: Float,
    gapBottom: Float = 0f, driftX: Float = 0f
): ArtFrame {
    val s = max(size.width / art.width, size.height / art.height) * zoom
    val iw = art.width * s
    val ih = art.height * s
    val left = (atX * size.width - focusX * iw + driftX).coerceIn(size.width - iw, 0f)
    val top = (atY * size.height - focusY * ih).coerceIn(size.height * (1f - gapBottom) - ih, 0f)
    translate(left, top) {
        scale(s, s, pivot = Offset.Zero) {
            drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset.Zero, IntSize(art.width, art.height),
                filterQuality = FilterQuality.Medium)
        }
    }
    return ArtFrame(left, top, iw, ih)
}

/**
 * Titre qui s'écrase à l'écran : il arrive de devant ([slam] 0 → 1), frappe ([impact] saute à 1 puis
 * retombe à 0 : éclair blanc, trait de lumière), puis sa lueur respire sans fin.
 */
@Composable
private fun ImpactTitle(
    text: String, width: androidx.compose.ui.unit.Dp, maxSize: Float,
    slam: () -> Float, impact: () -> Float, clock: androidx.compose.runtime.FloatState,
    top: Color, bottom: Color, glow: Color, glowGain: Float = 1f
) {
    // la taille s'ajuste à la largeur disponible : jamais de lettre coupée
    val fs = min(maxSize, (width.value - 12f) / (text.length * 0.74f))
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.width(width).height((fs * 1.72f).dp).drawBehind {
            val on = slam().coerceIn(0f, 1f)
            if (on <= 0.01f) return@drawBehind
            val k = impact()
            val t = clock.floatValue
            val c = Offset(size.width / 2f, size.height * 0.50f)
            // lueur : un ovale doux derrière les lettres
            val r = size.width * 0.60f
            scale(1f, size.height * 0.95f / r, pivot = c) {
                drawCircle(Brush.radialGradient(
                    listOf(glow.copy(alpha = on * glowGain * (0.30f + 0.07f * sin(t * 2.1f) + 0.40f * k)), Color.Transparent), c, r), r, c)
            }
            // onde de choc : un trait de lumière file de part et d'autre du titre
            if (k > 0.01f) {
                val half = size.width * (0.18f + 0.80f * (1f - k))
                val th = 3.dp.toPx()
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = k), Color.Transparent), c.x - half, c.x + half),
                    Offset(c.x - half, c.y - th / 2f), Size(half * 2f, th))
            }
            // filet sous le titre : il s'ouvre depuis le centre à l'impact, et reste
            val open = on * (1f - k)
            val y = size.height * 0.955f
            val half = size.width * 0.40f * open
            if (half > 1f) {
                drawRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, bottom.copy(alpha = 0.95f), Color.Transparent), c.x - half, c.x + half),
                    Offset(c.x - half, y - 1.dp.toPx()), Size(half * 2f, 2.dp.toPx()))
                val d = 4.5f.dp.toPx() * open
                val gem = Path().apply { moveTo(c.x - d, y); lineTo(c.x, y - d); lineTo(c.x + d, y); lineTo(c.x, y + d); close() }
                drawPath(gem, HUD_INK, style = Stroke(3.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round))
                drawPath(gem, lerp(bottom, Color.White, 0.55f))
            }
        }
    ) {
        Box(modifier = Modifier.graphicsLayer {
            val on = slam()
            val s = 3.4f - 2.4f * on + 0.06f * impact()
            scaleX = s; scaleY = s
            alpha = (on * 2.5f).coerceIn(0f, 1f)
        }) {
            HudText(text, dpText(fs), top, bottom, spacing = dpText(2f))
            // éclair : à l'impact, le titre est blanc
            Box(modifier = Modifier.graphicsLayer { val k = impact(); alpha = k * k }) {
                HudText(text, dpText(fs), Color.White, Color.White, spacing = dpText(2f))
            }
        }
    }
}

/** Petit libellé centré entre deux filets qui s'estompent vers l'extérieur. */
@Composable
private fun RuledLabel(text: String, color: Color, sizeDp: Float = 13f) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        for (side in 0..1) {
            if (side == 1) {
                androidx.compose.foundation.text.BasicText(
                    text = text, maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp),
                    style = androidx.compose.ui.text.TextStyle(
                        color = color, fontFamily = PixelHud, fontSize = dpText(sizeDp), letterSpacing = dpText(3f),
                        shadow = androidx.compose.ui.graphics.Shadow(Color(0xE6000000), Offset(0f, 2f), 5f)
                    )
                )
            }
            Canvas(modifier = Modifier.size(width = 34.dp, height = 8.dp)) {
                val y = size.height / 2f
                val inner = if (side == 0) size.width else 0f       // bout tourné vers le libellé
                val outer = size.width - inner
                drawLine(Brush.horizontalGradient(listOf(color.copy(alpha = 0.85f), Color.Transparent), inner, outer),
                    Offset(inner, y), Offset(outer, y), strokeWidth = 1.5f.dp.toPx(), cap = StrokeCap.Round)
                drawCircle(color, 2.dp.toPx(), Offset(if (side == 0) inner - 2.dp.toPx() else inner + 2.dp.toPx(), y))
            }
        }
    }
}

/** Étoile à cinq branches centrée en [c], de rayon [r]. */
private fun starPath(c: Offset, r: Float, inner: Float = 0.42f): Path = Path().apply {
    for (k in 0 until 10) {
        val a = -PI.toFloat() / 2f + k * PI.toFloat() / 5f
        val rr = if (k % 2 == 0) r else r * inner
        val x = c.x + cos(a) * rr
        val y = c.y + sin(a) * rr
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Jeton de crédit d'arcade : pièce dorée frappée d'une étoile, ou logement vide si le crédit est dépensé.
 * [hot] = le jeton que « Continuer » va dépenser : il bat, se retourne une fois par cycle et rayonne.
 */
private fun DrawScope.drawCreditToken(c: Offset, r: Float, filled: Boolean, hot: Boolean, t: Float) {
    if (r <= 0.5f) return
    if (!filled) {
        // logement vide : un creux sombre, cerclé d'un bord qui accroche la lumière par le bas
        drawCircle(HUD_INK.copy(alpha = 0.78f), r * 0.92f, c)
        drawCircle(Brush.verticalGradient(listOf(Color(0x10FFFFFF), Color(0x5CFFFFFF)), c.y - r, c.y + r),
            r * 0.84f, c, style = Stroke(r * 0.10f))
        drawCircle(Color(0x24FFFFFF), r * 0.52f, c, style = Stroke(r * 0.05f))
        return
    }
    var flip = 1f
    var beat = 1f
    if (hot) {
        val q = (t / 2.4f) % 1f
        if (q < 0.22f) flip = abs(cos(q / 0.22f * PI.toFloat()))
        beat = 1f + 0.08f * max(0f, sin(t * 5.2f))
        // rayonnement, puis une onde qui s'élargit en s'effaçant
        val halo = r * 2.1f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC233).copy(alpha = 0.50f + 0.14f * sin(t * 5.2f)), Color.Transparent), c, halo), halo, c)
        val ping = (t / 1.3f) % 1f
        drawCircle(Color(0xFFFFF3A0).copy(alpha = (1f - ping) * 0.60f), r * (1.05f + 0.80f * ping), c, style = Stroke(r * 0.07f))
    }
    val rr = r * beat
    // tranche du jeton, visible quand il se retourne
    val edge = rr * 0.16f * (1f - flip)
    if (edge > 0.5f) {
        scale(max(0.12f, flip), 1f, pivot = c) {
            drawCircle(HUD_INK, rr, Offset(c.x + edge / max(0.12f, flip), c.y))
            drawCircle(Color(0xFFB06A08), rr * 0.86f, Offset(c.x + edge / max(0.12f, flip), c.y))
        }
    }
    scale(max(0.12f, flip), 1f, pivot = c) {
        drawCircle(HUD_INK, rr, c)
        drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFF8C8), Color(0xFFFFD43A), Color(0xFFE0870E)), c.y - rr, c.y + rr), rr * 0.86f, c)
        drawCircle(Color(0xFFB06A08), rr * 0.63f, c, style = Stroke(rr * 0.085f))
        val star = starPath(c, rr * 0.42f)
        drawPath(star, Color(0xFFB06A08), style = Stroke(rr * 0.13f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(star, Color(0xFFFFF7CC))
        drawArc(Color.White.copy(alpha = 0.80f), 198f, 58f, false, Offset(c.x - rr * 0.74f, c.y - rr * 0.74f),
            Size(rr * 1.48f, rr * 1.48f), style = Stroke(rr * 0.085f, cap = StrokeCap.Round))
    }
}

/**
 * Crédits restants, montrés comme des jetons : pleins pour ceux qui restent, logements vides pour ceux déjà
 * dépensés. Ils arrivent l'un après l'autre ([appear] 0 → 1).
 */
@Composable
private fun CreditTokens(credits: Int, clock: androidx.compose.runtime.FloatState, appear: () -> Float) {
    val total = max(3, credits)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.graphicsLayer { alpha = (appear() * 1.6f).coerceIn(0f, 1f) }
    ) {
        if (credits > 0) RuledLabel(stringResource(R.string.shmup_credit), Color(0xFFFFF3A0))
        else RuledLabel(stringResource(R.string.shmup_no_credit), Color(0xFFFFA3B2))
        Canvas(modifier = Modifier.padding(top = 6.dp).size(width = (total * 54).dp, height = 50.dp)) {
            val t = clock.floatValue
            val p = appear()
            for (i in 0 until total) {
                // chaque jeton « saute » à sa place, avec un petit dépassement
                val q = (p * 1.7f - i * 0.35f).coerceIn(0f, 1f) - 1f
                val pop = 1f + 2.70f * q * q * q + 1.70f * q * q
                drawCreditToken(Offset(size.width * (i + 0.5f) / total, size.height / 2f), size.height * 0.40f * pop,
                    filled = i < credits, hot = i == credits - 1, t = t)
            }
        }
    }
}

private enum class ArcIcon { NONE, NEXT, REPLAY, MENU }

/** Icône dessinée d'un bouton : doubles chevrons (qui avancent), flèche circulaire, ou trois barres. */
private fun DrawScope.drawArcIcon(icon: ArcIcon, color: Color, t: Float) {
    val w = size.width
    val h = size.height
    when (icon) {
        ArcIcon.NEXT -> {
            val nudge = w * 0.06f * sin(t * 5.2f)
            for (k in 0..1) {
                val x = k * w * 0.42f + nudge
                val p = Path().apply {
                    moveTo(x, h * 0.14f); lineTo(x + w * 0.24f, h * 0.14f); lineTo(x + w * 0.56f, h * 0.50f)
                    lineTo(x + w * 0.24f, h * 0.86f); lineTo(x, h * 0.86f); lineTo(x + w * 0.32f, h * 0.50f); close()
                }
                drawPath(p, color.copy(alpha = color.alpha * (if (k == 0) 0.50f else 1f)))
            }
        }
        ArcIcon.REPLAY -> {
            val r = w * 0.33f
            val end = 232f                               // l'arc part d'en haut à droite et s'arrête en haut à gauche
            drawArc(color, -48f, end + 48f - 14f, false, Offset(center.x - r, center.y - r), Size(r * 2f, r * 2f),
                style = Stroke(w * 0.15f, cap = StrokeCap.Round))
            val a = end * PI.toFloat() / 180f
            val px = center.x + cos(a) * r
            val py = center.y + sin(a) * r
            val tx = -sin(a); val ty = cos(a)            // sens de rotation (horaire)
            val head = Path().apply {
                moveTo(px + tx * w * 0.30f, py + ty * w * 0.30f)
                lineTo(px + cos(a) * w * 0.24f - tx * w * 0.06f, py + sin(a) * w * 0.24f - ty * w * 0.06f)
                lineTo(px - cos(a) * w * 0.24f - tx * w * 0.06f, py - sin(a) * w * 0.24f - ty * w * 0.06f)
                close()
            }
            drawPath(head, color)
        }
        ArcIcon.MENU -> {
            for (k in 0..2) {
                val y = h * (0.24f + 0.26f * k)
                drawLine(color, Offset(w * 0.12f, y), Offset(w * 0.88f, y), strokeWidth = h * 0.13f, cap = StrokeCap.Round)
            }
        }
        ArcIcon.NONE -> {}
    }
}

/**
 * Plaque d'un bouton de fin : parallélogramme incliné comme les crans du HUD, posé sur un socle (la tranche
 * de la plaque). [press] 0 → 1 : la plaque s'enfonce dans son socle et s'assombrit.
 */
private fun DrawScope.drawArcadePlate(primary: Boolean, depth: Float, press: Float, t: Float) {
    val w = size.width
    val fh = size.height - depth
    val skew = fh * 0.24f
    val inset = 2.dp.toPx()
    fun plate(dy: Float) = Path().apply {
        moveTo(skew + inset, dy + inset); lineTo(w - inset, dy + inset)
        lineTo(w - skew - inset, dy + fh - inset); lineTo(inset, dy + fh - inset); close()
    }
    val down = depth * 0.8f * press
    val face = plate(down)
    val base = plate(depth)
    val round = androidx.compose.ui.graphics.StrokeJoin.Round
    val top = down + inset
    val bot = down + fh - inset
    if (primary) {
        // la plaque rayonne : halo doré qui respire, et se tasse quand on appuie
        val g = (0.78f + 0.22f * sin(t * 3.1f)) * (1f - 0.55f * press)
        val c = Offset(w / 2f, down + fh / 2f)
        val r = w * 0.60f
        scale(1f, fh * 1.25f / r, pivot = c) {
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB52E).copy(alpha = 0.46f * g), Color.Transparent), c, r), r, c)
        }
    }
    // contour sombre commun à la plaque et à son socle
    val out = (if (primary) 3.5f else 2.5f).dp.toPx()
    drawPath(base, HUD_INK, style = Stroke(out * 2f, join = round))
    drawPath(base, HUD_INK)
    drawPath(face, HUD_INK, style = Stroke(out * 2f, join = round))
    // socle
    val side = if (primary) Brush.verticalGradient(listOf(Color(0xFFC06A0A), Color(0xFF6E3503)), depth, depth + fh)
               else Brush.verticalGradient(listOf(Color(0xFF2A1630), Color(0xFF0D0714)), depth, depth + fh)
    drawPath(base, side)
    drawPath(base, side, style = Stroke(1.5f.dp.toPx(), join = round))
    // face
    val faceBrush = if (primary) Brush.verticalGradient(0f to Color(0xFFFFFAD2), 0.40f to Color(0xFFFFDD48), 1f to Color(0xFFFF9A1A), startY = top, endY = bot)
                    else Brush.verticalGradient(listOf(Color(0xF5452648), Color(0xF51C0E26)), top, bot)
    drawPath(face, faceBrush)
    drawPath(face, faceBrush, style = Stroke(2.dp.toPx(), join = round))
    clipPath(face) {
        if (primary) {
            // reflet du haut
            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.02f)), top, top + fh * 0.48f),
                Offset(0f, top), Size(w, fh * 0.48f))
            // un éclat balaie la plaque, une fois par cycle
            val q = (t / 2.6f) % 1f
            if (q < 0.30f) {
                val k = q / 0.30f
                val x = -w * 0.25f + k * w * 1.45f
                val bw = w * 0.12f
                val lean = skew * 1.7f
                val band = Path().apply { moveTo(x + lean, top); lineTo(x + lean + bw, top); lineTo(x + bw, bot); lineTo(x, bot); close() }
                drawPath(band, Color.White.copy(alpha = 0.55f * sin(k * PI.toFloat())))
            }
        }
        // liseré intérieur : vif en haut, il s'éteint vers le bas
        val rim = if (primary) Color.White else Color(0xFFFF9DB4)
        drawPath(face, Brush.verticalGradient(
            listOf(rim.copy(alpha = if (primary) 0.92f else 0.85f), rim.copy(alpha = if (primary) 0.08f else 0.28f)), top, bot),
            style = Stroke(3.dp.toPx()))
        // enfoncée, la plaque s'assombrit dans sa propre teinte (un voile noir la ternirait en olive)
        if (press > 0.01f) drawRect((if (primary) Color(0xFF8A3A00) else Color.Black).copy(alpha = 0.26f * press))
    }
}

/**
 * Bouton des écrans de fin. [primary] : grande plaque dorée qui rayonne, balayée par un éclat, pour l'action
 * attendue ; sinon petite plaque sombre à liseré, discrète. Sous le doigt la plaque s'enfonce, puis remonte.
 * Le libellé rétrécit s'il le faut pour tenir dans la largeur donnée.
 */
@Composable
private fun ArcadeButton(
    label: String, primary: Boolean, icon: ArcIcon, clock: androidx.compose.runtime.FloatState,
    modifier: Modifier = Modifier, enabled: () -> Boolean = { true }, onClick: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val press = animateFloatAsState(
        if (pressed) 1f else 0f, androidx.compose.animation.core.tween(if (pressed) 50 else 220), label = "press")
    val click = androidx.compose.runtime.rememberUpdatedState(onClick)
    val ok = androidx.compose.runtime.rememberUpdatedState(enabled)
    val faceH = if (primary) 58f else 42f
    val depth = if (primary) 7f else 4f
    val base = if (primary) 23f else 15f
    val iconDp = if (icon == ArcIcon.NONE) 0f else if (primary) 22f else 14f
    val gap = if (icon == ArcIcon.NONE) 0f else if (primary) 11f else 8f
    val padH = if (primary) 22f else 16f
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = modifier
            .height((faceH + depth).dp)
            .semantics(mergeDescendants = true) {
                role = androidx.compose.ui.semantics.Role.Button
                this.onClick(action = { if (ok.value()) { click.value(); true } else false })
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { if (ok.value()) { pressed = true; tryAwaitRelease(); pressed = false } },
                    onTap = { if (ok.value()) { SoundEngine.playUi(); click.value() } }
                )
            }
            .graphicsLayer { val s = 1f - 0.035f * press.value; scaleX = s; scaleY = s }
            .drawBehind { drawArcadePlate(primary, depth.dp.toPx(), press.value, clock.floatValue) },
        contentAlignment = Alignment.TopCenter
    ) {
        val room = if (constraints.hasBoundedWidth) maxWidth.value - padH * 2f - iconDp - gap else Float.MAX_VALUE
        val fs = min(base, room / (label.length * 0.74f)).coerceAtLeast(11f)
        val ink = if (primary) HUD_INK else Color(0xFFFFE6EC)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.height(faceH.dp).padding(horizontal = padH.dp)
                .graphicsLayer { translationY = depth.dp.toPx() * 0.8f * press.value }
        ) {
            androidx.compose.foundation.text.BasicText(
                text = label, maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(
                    color = ink, fontFamily = if (primary) Arcade else PixelHud, fontSize = dpText(fs),
                    letterSpacing = dpText(if (primary) 1.2f else 1.6f),
                    // texte « frappé » dans la plaque dorée ; simple ombre portée sur la plaque sombre
                    shadow = if (primary) androidx.compose.ui.graphics.Shadow(Color(0x8CFFFFFF), Offset(0f, 2.5f), 0.5f)
                             else androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
                )
            )
            if (icon != ArcIcon.NONE) {
                Canvas(modifier = Modifier.padding(start = gap.dp).size(iconDp.dp)) { drawArcIcon(icon, ink, clock.floatValue) }
            }
        }
    }
}

/** Décor du GAME OVER : l'épave en feu sous la pluie, cadrée pour rester visible, et les dégradés de lisibilité. */
private fun DrawScope.drawWreckScene(art: ImageBitmap, blurred: ImageBitmap, wide: Boolean, settle: Float, t: Float) {
    val w = size.width
    val h = size.height
    // l'image arrive grossie et se pose ; ensuite elle respire à peine et dérive de quelques pixels
    val zoom = 1.05f + 0.12f * (1f - settle) + 0.012f * sin(t * 0.31f)
    val drift = sin(t * 0.23f) * w * 0.004f
    // portrait : l'avion entre le titre (haut) et les boutons (bas).
    // paysage : l'illustration (verticale) recouvrant l'écran ne montrerait qu'un gros plan flou de la dérive ;
    // on pose donc l'avion entier, net, à gauche du texte, sur un fond fait de la même image floutée.
    val f = if (wide) {
        drawArtCover(blurred, 1.1f, 0.40f, 0.55f, 0.30f, 0.50f)
        drawRect(HUD_INK.copy(alpha = 0.50f))
        val s = h / (art.height * 0.66f) * (zoom / 1.05f)
        val iw = art.width * s
        val ih = art.height * s
        val left = w * 0.29f - iw * 0.5f + drift
        val top = (h * 0.5f - 0.645f * ih).coerceIn(h - ih, 0f)
        // bords gauche et droit fondus dans le fond (calque masqué par un dégradé)
        drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(left, 0f, left + iw, h), androidx.compose.ui.graphics.Paint())
        translate(left, top) {
            scale(s, s, pivot = Offset.Zero) {
                drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset.Zero, IntSize(art.width, art.height),
                    filterQuality = FilterQuality.Medium)
            }
        }
        drawRect(Brush.horizontalGradient(
            0f to Color.Transparent, 0.20f to Color.Black, 0.80f to Color.Black, 1f to Color.Transparent,
            startX = left, endX = left + iw), Offset(left, 0f), Size(iw, h), blendMode = BlendMode.DstIn)
        drawContext.canvas.restore()
        ArtFrame(left, top, iw, ih)
    } else drawArtCover(art, zoom, 0.50f, 0.55f, 0.50f, 0.47f, gapBottom = 0.07f, driftX = drift)
    val u = f.w / 100f
    with(ShmupFx) {
        // les deux foyers de l'illustration (queue et fuselage)
        drawWreckFire(t, f.x(0.494f), f.y(0.468f), u)
        drawWreckFire(t + 1.9f, f.x(0.408f), f.y(0.396f), u * 0.78f)
        drawRain(t, 1f)
    }
    if (wide) {
        drawRect(Brush.horizontalGradient(
            0f to Color.Transparent, 0.45f to HUD_INK.copy(alpha = 0.62f), 1f to HUD_INK.copy(alpha = 0.86f),
            startX = w * 0.44f, endX = w * 0.80f), Offset(w * 0.44f, 0f), Size(w * 0.56f, h))
    } else {
        drawRect(Brush.verticalGradient(
            0f to HUD_INK.copy(alpha = 0.92f), 0.52f to HUD_INK.copy(alpha = 0.50f), 1f to Color.Transparent,
            startY = 0f, endY = h * 0.30f), Offset.Zero, Size(w, h * 0.30f))
        drawRect(Brush.verticalGradient(
            0f to Color.Transparent, 0.36f to HUD_INK.copy(alpha = 0.55f), 0.70f to HUD_INK.copy(alpha = 0.92f), 1f to HUD_INK,
            startY = h * 0.58f, endY = h), Offset(0f, h * 0.58f), Size(w, h * 0.42f))
    }
    // coins assombris : le regard reste sur l'avion
    drawRect(Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0x73000000), center = center, radius = hypot(w, h) / 2f))
    // orage : de loin en loin, un éclair silencieux blanchit le ciel en deux temps
    val bolt = (t / 6.4f) % 1f
    if (settle > 0.99f && bolt < 0.045f) {
        val q = bolt / 0.045f
        val a = if (q < 0.25f) 1f - q / 0.25f else if (q < 0.40f) 0f else (1f - (q - 0.40f) / 0.60f) * 0.7f
        drawRect(Color(0xFFDCE6FF).copy(alpha = 0.26f * a))
    }
    // révélation : un éclat chaud qui retombe (on sort de l'explosion du vaisseau)
    val k = 1f - settle
    if (k > 0.004f) drawRect(Color(0xFFFFD9B0).copy(alpha = (0.80f * k * k).coerceIn(0f, 1f)))
}

/**
 * Écran GAME OVER : l'illustration de l'épave occupe tout l'écran et reste vivante (feu, fumée, braises,
 * pluie, éclairs). Le titre s'écrase en haut, suivi d'un mot gentil et du score de la partie ; les crédits et
 * les deux boutons se rangent en bas — à droite en paysage.
 */
@Composable
private fun GameOverOverlay(credits: Int, score: Int, scored: Boolean, onContinue: () -> Unit, onQuit: () -> Unit) {
    val art = shArtNow(shArt(R.drawable.cs_gameover))
    // version floutée (fond du paysage) : réduite par paliers jusqu'à quelques pixels, puis étirée au dessin
    val blurred = remember(art) {
        var b = art.asAndroidBitmap()
        for (k in 0 until 3) b = android.graphics.Bitmap.createScaledBitmap(b, max(1, b.width / 4), max(1, b.height / 4), true)
        b.asImageBitmap()
    }
    val clock = rememberFxClock()
    val scene = rememberEntrance(0, 900)
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }      // titre : 0 = devant l'écran, 1 = posé
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }    // 1 à l'impact, puis retombe à 0
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(320)
        slam.animateTo(1f, androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        Haptics.heavy()
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(720, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    val wordsIn = rememberEntrance(640)
    val creditsIn = rememberEntrance(820, 520)
    val mainIn = rememberEntrance(1000, bounce = true)
    val subIn = rememberEntrance(1160)
    androidx.compose.foundation.layout.BoxWithConstraints(
        // (le fond capte les touchers : rien ne traverse vers le jeu resté dessous)
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { }
    ) {
        val wide = maxWidth > maxHeight
        val screenH = maxHeight
        val shake = with(androidx.compose.ui.platform.LocalDensity.current) { 5.dp.toPx() }
        Canvas(modifier = Modifier.fillMaxSize().graphicsLayer {
            // tremblement à l'impact du titre : il s'amortit jusqu'à zéro (léger grossissement : aucun bord découvert)
            val k = impact.value
            translationX = sin(k * 43f) * k * shake
            translationY = sin(k * 31f + 1f) * k * shake * 0.7f
            scaleX = 1.035f; scaleY = 1.035f
        }) {
            drawWreckScene(art, blurred, wide, scene.value, clock.floatValue)
        }
        val colW = if (wide) 300.dp else (maxWidth - 40.dp).coerceAtMost(420.dp)
        val title: @Composable () -> Unit = {
            ImpactTitle("GAME OVER", colW, if (wide) 42f else 48f, { slam.value }, { impact.value }, clock,
                top = Color(0xFFFFC9B8), bottom = Color(0xFFE2102E), glow = CRIM)
            // jamais de reproche : un mot gentil, et le score de la partie bien en vue
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.riseIn({ wordsIn.value }, from = 14.dp)) {
                val words = stringResource(R.string.shmup_nice_try)
                HudText(words, dpText(min(if (wide) 16f else 19f, (colW.value - 12f) / (words.length * 0.60f))), Color.White, Color(0xFFFFB9C8))
                if (scored) {
                    Spacer(Modifier.height(if (wide) 2.dp else 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        HudText("SCORE", dpText(if (wide) 13f else 15f), CYAN_HOT, CYAN, family = PixelHud, spacing = dpText(2f))
                        Spacer(Modifier.width(10.dp))
                        ScoreDigits(score, if (wide) 22f else 26f, Color.White, Color(0xFFB9ECFF))
                    }
                }
            }
        }
        val actions: @Composable () -> Unit = {
            CreditTokens(credits, clock) { creditsIn.value }
            Spacer(Modifier.height(if (wide) 12.dp else 18.dp))
            if (credits > 0) {
                ArcadeButton(stringResource(R.string.shmup_continue), primary = true, icon = ArcIcon.NEXT, clock = clock,
                    modifier = Modifier.width(colW.coerceAtMost(330.dp)).riseIn({ mainIn.value }),
                    enabled = { mainIn.value > 0.6f }, onClick = onContinue)
                Spacer(Modifier.height(10.dp))
                ArcadeButton(stringResource(R.string.shmup_give_up), primary = false, icon = ArcIcon.NONE, clock = clock,
                    modifier = Modifier.widthIn(min = 176.dp, max = colW).riseIn({ subIn.value }),
                    enabled = { subIn.value > 0.6f }, onClick = onQuit)
            } else {
                ArcadeButton(stringResource(R.string.shmup_finish), primary = true, icon = ArcIcon.NEXT, clock = clock,
                    modifier = Modifier.width(colW.coerceAtMost(330.dp)).riseIn({ mainIn.value }),
                    enabled = { mainIn.value > 0.6f }, onClick = onQuit)
            }
        }
        val safe = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        if (wide) {
            Row(modifier = safe.padding(end = 30.dp), horizontalArrangement = Arrangement.End) {
                Column(
                    modifier = Modifier.width(colW).fillMaxHeight(),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    title()
                    Spacer(Modifier.height(8.dp))
                    actions()
                }
            }
        } else {
            Column(modifier = safe.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(screenH * 0.055f))
                title()
                Spacer(Modifier.weight(1f))
                actions()
                Spacer(Modifier.height(26.dp))
            }
        }
    }
}

@Composable
private fun ShipSelect(startLevel: Int, onLevel: (Int) -> Unit, sprites: ShSprites?, logo: ImageBitmap?,
                       onPick: (ShShip) -> Unit, onBack: () -> Unit, showLevels: Boolean = true) {
    // le premier vaisseau est choisi d'emblée : sa démo est visible dès l'arrivée sur l'écran
    var selected by remember { mutableStateOf(ShShip.values().first()) }
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07060F))) {
        MenuBackdrop()
        val conf = LocalConfiguration.current
        val wide = conf.screenWidthDp > conf.screenHeightDp
        val head: @Composable ColumnScope.() -> Unit = {
            Spacer(Modifier.height(if (wide) 14.dp else 30.dp))
            Text(stringResource(R.string.shmup_choose_ship), color = CRIM, fontFamily = PixelHud,
                fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, textAlign = TextAlign.Center, maxLines = 1,
                // (décalé : le bouton retour occupe le coin gauche)
                modifier = Modifier.padding(start = 40.dp, bottom = 8.dp))
            // Sélecteur de niveau de départ (compact, une seule rangée) — inutile en Boss Rush
            if (showLevels) Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Text(stringResource(R.string.shmup_level_short), color = CYAN, fontFamily = PixelHud, fontSize = 12.sp,
                    modifier = Modifier.padding(end = 2.dp))
                for (lv in 1..LAST_LEVEL) {
                    val on = lv == startLevel
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (on) GOLD.copy(alpha = 0.28f) else Color(0x1AFFFFFF))
                            .border(2.dp, if (on) GOLD else Color(0x55FFFFFF), RoundedCornerShape(8.dp))
                            .clickableNoRipple { onLevel(lv) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("$lv", color = if (on) GOLD else Color(0xCCFFFFFF),
                            fontFamily = PixelHud, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
                // Niveau secret (le 6 caché : boss final véritable)
                val secOn = startLevel == 6
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (secOn) CRIM.copy(alpha = 0.34f) else Color(0x1AFFFFFF))
                        .border(2.dp, if (secOn) CRIM else Color(0x55FF6A8A), RoundedCornerShape(8.dp))
                        .clickableNoRipple { onLevel(6) },
                    contentAlignment = Alignment.Center
                ) {
                    Text("★", color = if (secOn) Color(0xFFFF6A8A) else Color(0x99FF6A8A), fontSize = 17.sp)
                }
            }
        }
        // Vaisseaux : liste verticale compacte (en portrait, elle tient sans défiler)
        val ships: @Composable ColumnScope.() -> Unit = {
            ShShip.values().forEach { sh ->
                ShipButton(sh, selected == sh) { SoundEngine.playUi(); selected = sh }
            }
        }
        val demoAndGo: @Composable ColumnScope.() -> Unit = {
            val s = selected
            Spacer(Modifier.height(10.dp))
            // Vraie démo du jeu avec le vaisseau choisi (vrais projectiles), remplit le bas de l'écran.
            // Au changement de vaisseau : le cadre passe à sa couleur et un éclair balaie la fenêtre.
            val frame by androidx.compose.animation.animateColorAsState(
                s.accent, androidx.compose.animation.core.tween(260), label = "demoFrame")
            val flash = remember { androidx.compose.animation.core.Animatable(0f) }
            LaunchedEffect(s) {
                flash.snapTo(1f)
                flash.animateTo(0f, androidx.compose.animation.core.tween(480))
            }
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(2.5.dp, frame, RoundedCornerShape(10.dp))
            ) {
                if (sprites != null) AttractDemo(sprites, logo, forcedShip = s, forcedLevel = 1, initPower = 3,
                    muteAudio = true, shipYFrac = 0.66f)
                Text(stringResource(R.string.shmup_demo) + " · " + stringResource(s.labelRes), color = s.accent,
                    fontFamily = PixelHud, fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp))
                if (flash.value > 0.01f) Box(
                    Modifier.fillMaxSize().background(lerp(s.accent, Color.White, 0.35f).copy(alpha = 0.60f * flash.value))
                )
            }
            Spacer(Modifier.height(12.dp))
            ModeSmallButton(stringResource(R.string.shmup_select) + "  ▶", s.accent) { onPick(s) }
            Spacer(Modifier.height(16.dp))
        }
        // écran couché : les vaisseaux à gauche (ils défilent au besoin), la démo et le départ toujours visibles à droite
        if (wide) Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            head()
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally, content = ships)
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, content = demoAndGo)
            }
        } else Column(Modifier.fillMaxSize().padding(horizontal = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            head(); ships(); demoAndGo()
        }
        ShBackButton(onBack = onBack)
    }
}

/** Aperçu « déploiement » : le vaisseau monte et tire, du power-up de base au maximum. */
@Composable
private fun ShipDeployPreview(ship: ShShip) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "dep")
    val t by inf.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(5200, easing = androidx.compose.animation.core.LinearEasing),
        androidx.compose.animation.core.RepeatMode.Restart), label = "t")
    val stream by inf.animateFloat(0f, 1f, androidx.compose.animation.core.infiniteRepeatable(
        androidx.compose.animation.core.tween(650, easing = androidx.compose.animation.core.LinearEasing),
        androidx.compose.animation.core.RepeatMode.Restart), label = "s")
    val power = (1 + (t * 8).toInt()).coerceIn(1, 8)
    // BRAINROT : le logo est un vecteur (non chargeable en ImageBitmap) → proxy dessiné.
    val img = if (ship == ShShip.BRAINROT) null else ImageBitmap.imageResource(playerDrawableRes(ship))
    Box(
        modifier = Modifier
            .fillMaxSize()
            .heightIn(min = 150.dp)
            .clip(RoundedCornerShape(10.dp))
            .border(2.dp, ship.accent.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .background(Color(0xCC04070E))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val u = size.minDimension / 20f
            // le vaisseau « déploie » : monte depuis le bas puis flotte
            val rise = (t * 3f).coerceIn(0f, 1f)
            val shipY = size.height * (1.05f - 0.32f * rise) + sin(t * 12f) * size.height * 0.012f
            drawPreviewWeapon(ship, power, cx, shipY, u, stream, size.height)
            val s = size.minDimension * 0.30f
            if (img != null) drawSpriteImg(img, cx, shipY, s, false, null, false)
            else {
                // proxy « cerveau » rose pour BRAINROT
                drawCircle(PINK, radius = s * 0.42f, center = Offset(cx, shipY))
                drawCircle(PINK.copy(alpha = 0.6f), radius = s * 0.30f, center = Offset(cx - s * 0.16f, shipY - s * 0.08f))
                drawCircle(Color.White.copy(alpha = 0.5f), radius = s * 0.12f, center = Offset(cx - s * 0.14f, shipY - s * 0.12f))
            }
        }
        Text("PWR " + "I".repeat(power), color = ship.accent, fontFamily = PixelHud, fontSize = 15.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp))
        Text(stringResource(ship.subRes), color = Color(0xCCFFFFFF), fontFamily = PixelHud, fontSize = 13.sp,
            modifier = Modifier.align(Alignment.TopEnd).padding(10.dp))
    }
}

/** Dessine un tir représentatif du vaisseau au niveau [power] (pour l'aperçu). */
private fun DrawScope.drawPreviewWeapon(ship: ShShip, power: Int, cx: Float, shipY: Float, u: Float, stream: Float, hgt: Float) {
    val top = shipY - u * 4f
    fun shot(x: Float, y0: Float, col: Color, r: Float) {
        // colonne de projectiles qui défile vers le haut
        var y = y0 - stream * u * 6f
        while (y > 0f) { drawCircle(col, radius = r, center = Offset(x, y)); y -= u * 6f }
    }
    when (ship) {
        ShShip.VULCAN -> {
            val n = when { power <= 1 -> 1; power == 2 -> 2; power <= 4 -> 3; else -> 5 }
            for (k in 0 until n) shot(cx + (k - (n - 1) / 2f) * u * 2.6f, top, CYAN, u * 1.2f)
            if (power >= 8) { shot(cx - u * 2.4f, shipY + u * 5f, CYAN, u * 1.1f); shot(cx + u * 2.4f, shipY + u * 5f, CYAN, u * 1.1f) }
        }
        ShShip.SPREAD -> {
            val n = if (power >= 8) 13 else 3 + (min(power, 6) - 1) * 2
            val spanDeg = if (power >= 8) 180f else 30f + power * 8f
            for (k in 0 until n) {
                val frac = if (n == 1) 0.5f else k / (n - 1f)
                val ang = Math.toRadians(((frac - 0.5f) * spanDeg).toDouble()).toFloat()
                val dist = u * 6f + stream * u * 5f
                for (m in 0..3) {
                    val d = dist + m * u * 6f
                    drawCircle(GREEN, radius = u * 1.0f, center = Offset(cx + sin(ang) * d, top - cos(ang) * d))
                }
            }
        }
        ShShip.LASER -> {
            val half = if (power >= 8) (hgt * 0.11f + hgt * 0.03f * sin(stream * 20f)) else u * (1.4f + power * 0.4f)
            drawRect(CYAN.copy(alpha = 0.22f), topLeft = Offset(cx - half * 2.2f, 0f), size = Size(half * 4.4f, top))
            drawRect(CYAN.copy(alpha = 0.75f), topLeft = Offset(cx - half, 0f), size = Size(half * 2f, top))
            drawRect(Color.White, topLeft = Offset(cx - half * 0.4f, 0f), size = Size(half * 0.8f, top))
            if (power >= 8) drawRect(CYAN.copy(alpha = 0.6f), topLeft = Offset(cx - half * 0.6f, shipY + u * 4f), size = Size(half * 1.2f, hgt - (shipY + u * 4f)))
        }
        ShShip.BEE -> {
            val n = if (power >= 8) 3 else if (power >= 5) 2 else 1
            for (k in 0 until n) {
                val x = cx + (if (n == 1) 0f else (k - (n - 1) / 2f) * u * 2.8f)
                var y = top - stream * u * 8f
                while (y > 0f) {
                    drawRect(GOLD, topLeft = Offset(x - u * 0.5f, y - u * 2.5f), size = Size(u, u * 3.2f))
                    drawRect(Color.White, topLeft = Offset(x - u * 0.2f, y - u * 2.5f), size = Size(u * 0.4f, u * 3.2f))
                    y -= u * 8f
                }
            }
        }
        ShShip.BRAINROT -> {
            val balls = if (power >= 8) 2 else if (power >= 6) 2 else 1
            val r = if (power >= 8) u * 4.2f else if (power >= 3) u * 2.6f else u * 1.6f
            for (k in 0 until balls) {
                val x = cx + (if (balls == 1) 0f else (k - 0.5f) * u * 3f)
                var y = top - stream * u * 8f
                while (y > 0f) { drawCircle(PINK.copy(alpha = 0.85f), radius = r, center = Offset(x, y)); drawCircle(Color.White.copy(alpha = 0.5f), radius = r * 0.4f, center = Offset(x, y)); y -= u * 12f }
            }
        }
    }
    // muzzle flash (discret)
    drawCircle(Color.White.copy(alpha = 0.35f), radius = u * 0.9f, center = Offset(cx, top))
}

/** Tuile de vaisseau compacte (rangée horizontale sans scroll) : icône + nom court. */
@Composable
private fun ShipTile(ship: ShShip, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(if (selected) 3.dp else 2.dp, ship.accent, RoundedCornerShape(8.dp))
            .background(ship.accent.copy(alpha = if (selected) 0.26f else 0.10f))
            .clickableNoRipple(onClick)
            .padding(vertical = 8.dp, horizontal = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0B1A12))
        ) {
            if (ship == ShShip.BRAINROT) {
                Image(
                    painter = painterResource(R.drawable.logo_brain),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(6.dp)
                )
            } else {
                val img = ImageBitmap.imageResource(playerDrawableRes(ship))
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawSpriteImg(img, size.width / 2f, size.height / 2f, size.minDimension * 0.82f, false, null, false)
                }
            }
        }
        Text(stringResource(ship.labelRes), color = ship.accent, fontFamily = PixelHud, fontWeight = FontWeight.ExtraBold,
            fontSize = 11.sp, maxLines = 1, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp))
    }
}

/**
 * Option de vaisseau (liste verticale) : icône + nom + description, version COMPACTE (sans scroll).
 * Le vaisseau choisi se détache nettement : cadre épais et clair, fond lumineux, pastille cochée ;
 * les autres sont en retrait. Le passage de l'un à l'autre est animé (rebond + fondu).
 */
@Composable
private fun ShipButton(ship: ShShip, selected: Boolean, onClick: () -> Unit) {
    val sel by animateFloatAsState(if (selected) 1f else 0f, androidx.compose.animation.core.tween(240), label = "shipSel")
    val pop = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected) {
            pop.snapTo(0.93f)
            pop.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.42f, stiffness = 520f))
        }
    }
    val shape = RoundedCornerShape(8.dp)
    Row(
        modifier = Modifier
            .padding(vertical = 4.dp)
            .fillMaxWidth()
            .graphicsLayer {
                val k = pop.value * (0.965f + 0.035f * sel)
                scaleX = k; scaleY = k
                alpha = 0.58f + 0.42f * sel
            }
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(ship.accent.copy(alpha = 0.08f + 0.36f * sel), ship.accent.copy(alpha = 0.08f + 0.10f * sel))
                )
            )
            .border((1.5f + 1.7f * sel).dp, lerp(ship.accent.copy(alpha = 0.55f), lerp(ship.accent, Color.White, 0.45f), sel), shape)
            .clickableNoRipple(onClick)
            .padding(vertical = 8.dp, horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0xFF0B1A12))
        ) {
            if (ship == ShShip.BRAINROT) {
                Image(
                    painter = painterResource(R.drawable.logo_brain),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(7.dp)
                )
            } else {
                val img = ImageBitmap.imageResource(playerDrawableRes(ship))
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawSpriteImg(img, size.width / 2f, size.height / 2f, size.minDimension * 0.82f, false, null, false)
                }
            }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(stringResource(ship.labelRes), color = ship.accent, fontFamily = PixelHud,
                fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, maxLines = 1)
            Text(stringResource(ship.subRes), color = ship.accent.copy(alpha = 0.72f), fontFamily = PixelHud,
                fontSize = 11.sp, maxLines = 1)
        }
        // pastille de sélection : anneau vide, ou disque plein avec une coche pour le vaisseau choisi
        Canvas(modifier = Modifier.size(26.dp)) {
            val r = size.minDimension / 2f
            drawCircle(ship.accent.copy(alpha = 0.55f), r - 1.5.dp.toPx(), style = Stroke(width = 2.dp.toPx()))
            if (sel > 0.01f) {
                drawCircle(lerp(ship.accent, Color.White, 0.25f), r * sel)
                val w = 3.dp.toPx()
                val ink = Color(0xFF07060F).copy(alpha = sel)
                val a = Offset(r * 0.52f, r * 1.02f); val m = Offset(r * 0.88f, r * 1.36f); val e = Offset(r * 1.50f, r * 0.66f)
                drawLine(ink, a, m, w, StrokeCap.Round)
                drawLine(ink, m, e, w, StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun ModeSelect(onPick: (ShMode) -> Unit, onBack: () -> Unit, onOptions: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07060F))) {
        MenuBackdrop()
        ShmupFireShaderWarmup()   // pré-compile le feu du « GET READY » (invisible)
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
            val title = @Composable { size: androidx.compose.ui.unit.TextUnit ->
                ChromeText("CRIMSON SKY",
                    listOf(Color(0xFFFFE9B0), Color(0xFFFF5A7A), CRIM, Color(0xFF64040F)),
                    size, 1.sp)
            }
            val hiScore = @Composable { top: androidx.compose.ui.unit.Dp ->
                Text("HI-SCORE  ${"%07d".format(HighScores.best(SHMUP_KEY))}",
                    color = GOLD, fontFamily = PixelHud, fontSize = 16.sp,
                    modifier = Modifier.padding(top = top, bottom = 14.dp))
            }
            if (maxWidth > maxHeight) {
                // (le titre garde sa place entière sur un petit téléphone : ~11,8 dp de large par sp)
                val titleSp = minOf(20f, (maxWidth.value - 120f) * 0.42f / 11.8f)
                // PAYSAGE : titre, record et options à gauche ; les 5 modes en grille à droite (tout tient sans défiler)
                Row(
                    Modifier.fillMaxSize().padding(start = 76.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(0.42f), horizontalAlignment = Alignment.CenterHorizontally) {
                        title(titleSp.sp)
                        Text(stringResource(R.string.shmup_menu_tagline), color = CYAN, fontFamily = PixelHud, fontSize = 14.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
                        hiScore(18.dp)
                        ModeSmallButton(stringResource(R.string.shmup_options), CYAN, onOptions)
                    }
                    Spacer(Modifier.width(20.dp))
                    Column(Modifier.weight(0.58f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                        Row { 
                            Box(Modifier.weight(1f).padding(end = 6.dp)) { ModeButton(stringResource(R.string.shmup_mode_easy), stringResource(R.string.shmup_mode_easy_sub), GREEN, compact = true) { onPick(ShMode.EASY) } }
                            Box(Modifier.weight(1f).padding(start = 6.dp)) { ModeButton(stringResource(R.string.shmup_mode_normal), stringResource(R.string.shmup_mode_normal_sub), CYAN, compact = true) { onPick(ShMode.NORMAL) } }
                        }
                        Row {
                            Box(Modifier.weight(1f).padding(end = 6.dp)) { ModeButton(stringResource(R.string.shmup_mode_hard), stringResource(R.string.shmup_mode_hard_sub), PINK, compact = true) { onPick(ShMode.HARD) } }
                            Box(Modifier.weight(1f).padding(start = 6.dp)) { ModeButton("SCORE ATTACK", stringResource(R.string.shmup_mode_score_sub), GOLD, compact = true) { onPick(ShMode.SCORE) } }
                        }
                        ModeButton("BOSS RUSH", stringResource(R.string.shmup_mode_rush_sub), CRIM, compact = true) { onPick(ShMode.BOSSRUSH) }
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    title(22.sp)
                    Text(stringResource(R.string.shmup_menu_tagline), color = CYAN, fontFamily = PixelHud, fontSize = 16.sp,
                        modifier = Modifier.padding(top = 12.dp, bottom = 30.dp))
                    ModeButton(stringResource(R.string.shmup_mode_easy), stringResource(R.string.shmup_mode_easy_sub), GREEN) { onPick(ShMode.EASY) }
                    ModeButton(stringResource(R.string.shmup_mode_normal), stringResource(R.string.shmup_mode_normal_sub), CYAN) { onPick(ShMode.NORMAL) }
                    ModeButton(stringResource(R.string.shmup_mode_hard), stringResource(R.string.shmup_mode_hard_sub), PINK) { onPick(ShMode.HARD) }
                    ModeButton("SCORE ATTACK", stringResource(R.string.shmup_mode_score_sub), GOLD) { onPick(ShMode.SCORE) }
                    ModeButton("BOSS RUSH", stringResource(R.string.shmup_mode_rush_sub), CRIM) { onPick(ShMode.BOSSRUSH) }
                    hiScore(22.dp)
                    ModeSmallButton(stringResource(R.string.shmup_options), CYAN, onOptions)
                }
            }
        }
        ShBackButton(onBack = onBack)
    }
}

@Composable
private fun ModeButton(title: String, sub: String, color: Color, compact: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(vertical = if (compact) 5.dp else 7.dp)
            .fillMaxWidth()
            .border(2.dp, color, RoundedCornerShape(6.dp))
            .background(color.copy(alpha = 0.10f))
            .clickableNoRipple(onClick)
            .padding(vertical = if (compact) 9.dp else 14.dp, horizontal = if (compact) 16.dp else 22.dp)
    ) {
        Column {
            // rétrécit si le nom du mode ne tient pas (petit téléphone couché, russe)
            var fs by remember(title, compact) { mutableStateOf(if (compact) 18f else 22f) }
            Text(title, color = color, fontFamily = PixelHud,
                fontWeight = FontWeight.ExtraBold, fontSize = fs.sp, maxLines = 1, softWrap = false,
                onTextLayout = { if (it.hasVisualOverflow && fs > 10f) fs *= 0.92f })
            Text(sub, color = color.copy(alpha = 0.65f), fontFamily = PixelHud, fontSize = 12.sp, maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun IntroOverlay(level: Int, durationS: Float) {
    val hidden = level >= 6
    // horloge du « GET READY » en feu (secousse de la carte et flash au moment du choc)
    val clock = if (hidden) null else rememberGetReadyClock(durationS)
    val shakeAmp = with(androidx.compose.ui.platform.LocalDensity.current) { 9.dp.toPx() }
    // Illustrations désormais au format portrait du téléphone → plein écran (Crop).
    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07060F)), contentAlignment = Alignment.Center) {
        // illustration cinématique du stage + voile pour le texte
        ArtImage(shArtOrNull(shStageArt(level)), Modifier.fillMaxSize())
        Box(modifier = Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0x99000000), Color(0x22000000), Color(0x99000000)))))
        Column(horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                if (clock != null) { translationX = clock.shakeX(shakeAmp); translationY = clock.shakeY(shakeAmp) }
            }) {
            Text(if (hidden) "STAGE *" else "STAGE $level", color = Color.White, fontFamily = Arcade,
                fontSize = 20.sp,
                style = androidx.compose.ui.text.TextStyle(
                    shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 12f)))
            Spacer(Modifier.height(12.dp))
            ChromeText(if (hidden) "TRUE LAST BOSS" else "CRIMSON SKY",
                if (hidden) listOf(Color.White, GOLD, Color(0xFF8A5400))
                else listOf(Color(0xFFFFE9B0), Color(0xFFFF5A7A), CRIM, Color(0xFF64040F)),
                if (hidden) 15.sp else 22.sp, 1.sp)
            if (hidden) {
                Text(stringResource(R.string.shmup_no_damage_so_far), color = CYAN, fontFamily = PixelHud,
                    fontSize = 18.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 20.dp, start = 16.dp, end = 16.dp),
                    style = androidx.compose.ui.text.TextStyle(
                        shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 10f)))
            } else {
                // GET READY : lettres 3D extrudées, remplies de feu animé (voir ShmupGetReady.kt)
                if (clock != null) ShmupGetReadyFire(clock, Modifier.padding(top = 6.dp, start = 10.dp, end = 10.dp))
            }
        }
        // flash blanc plein écran au moment du choc
        if (clock != null) Canvas(Modifier.fillMaxSize()) {
            val f = clock.flash()
            if (f > 0.004f) drawRect(Color(0xFFFFF1D8).copy(alpha = f))
        }
    }
}

/**
 * Annonce d'un boss : un bandeau sombre barre l'écran, bordé de deux rubans de chantier qui défilent en
 * sens opposés, avec le mot (WARNING pour un mini-boss, DANGER pour un boss) entre deux triangles
 * d'alerte. Il s'ouvre d'un coup, clignote, et un vrai boss fait rougir les bords de l'écran.
 */
@Composable
private fun BossWarningBanner(isBoss: Boolean) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "warn")
    val blink by inf.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.InfiniteRepeatableSpec(
            androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Reverse
        ), label = "b"
    )
    val slide by inf.animateFloat(
        0f, 1f,
        androidx.compose.animation.core.InfiniteRepeatableSpec(
            androidx.compose.animation.core.tween(520, easing = androidx.compose.animation.core.LinearEasing)
        ), label = "s"
    )
    val open = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { open.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.55f, stiffness = 700f)) }
    val main = if (isBoss) Color(0xFFFF2E4A) else Color(0xFFFFC61A)
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isBoss) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(Brush.radialGradient(
                    0.55f to Color.Transparent, 1f to main.copy(alpha = 0.20f + 0.22f * blink),
                    center = center, radius = size.maxDimension * 0.62f))
            }
        }
        Box(
            modifier = Modifier.fillMaxWidth().height(124.dp).graphicsLayer { scaleY = open.value.coerceAtLeast(0f); alpha = open.value.coerceIn(0f, 1f) },
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val tape = 17.dp.toPx()
                drawRect(Color(0xEB0A0612))
                // lueur de la couleur d'alerte au centre du bandeau
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, main.copy(alpha = 0.16f + 0.14f * blink), Color.Transparent)))
                // deux rubans de chantier : hachures obliques qui défilent, en sens opposés
                val period = tape * 1.7f
                for (band in 0..1) {
                    val y = if (band == 0) 0f else size.height - tape
                    val shift = (if (band == 0) slide else 1f - slide) * period
                    clipRect(0f, y, size.width, y + tape) {
                        drawRect(main, Offset(0f, y), Size(size.width, tape))
                        var x = -period * 2f + shift
                        while (x < size.width + period) {
                            val path = Path().apply {
                                moveTo(x, y + tape); lineTo(x + tape * 0.85f, y)
                                lineTo(x + tape * 0.85f + period * 0.5f, y); lineTo(x + period * 0.5f, y + tape); close()
                            }
                            drawPath(path, HUD_INK)
                            x += period
                        }
                        drawRect(Color.White.copy(alpha = 0.22f), Offset(0f, y), Size(size.width, tape * 0.22f))
                    }
                }
                drawRect(Color.White.copy(alpha = 0.75f), Offset(0f, tape), Size(size.width, 1.5.dp.toPx()))
                drawRect(Color.White.copy(alpha = 0.75f), Offset(0f, size.height - tape - 1.5.dp.toPx()), Size(size.width, 1.5.dp.toPx()))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                AlertTriangle(main, Modifier.size(34.dp))
                HudText(
                    if (isBoss) "DANGER" else "WARNING", 40.sp, Color.White, main,
                    modifier = Modifier.padding(horizontal = 12.dp), spacing = 4.sp, alpha = 0.60f + 0.40f * blink
                )
                AlertTriangle(main, Modifier.size(34.dp))
            }
        }
    }
}

/** Triangle d'alerte dessiné (point d'exclamation compris). */
@Composable
private fun AlertTriangle(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width; val h = size.height
        val tri = Path().apply { moveTo(w * 0.5f, h * 0.08f); lineTo(w * 0.96f, h * 0.90f); lineTo(w * 0.04f, h * 0.90f); close() }
        drawPath(tri, HUD_INK, style = Stroke(width = w * 0.22f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(tri, color, style = Stroke(width = w * 0.10f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawPath(tri, color)
        drawRoundRect(HUD_INK, Offset(w * 0.445f, h * 0.36f), Size(w * 0.11f, h * 0.28f), CornerRadius(w * 0.05f, w * 0.05f))
        drawCircle(HUD_INK, w * 0.065f, Offset(w * 0.5f, h * 0.76f))
    }
}

/** Petite icône de trésor (pièce/gemme/lingot) qui tourne, pour le récap. */
@Composable
private fun SpinningTreasure(value: Int) {
    val inf = androidx.compose.animation.core.rememberInfiniteTransition(label = "tr")
    val t by inf.animateFloat(
        0f, 6.2832f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.LinearEasing),
            androidx.compose.animation.core.RepeatMode.Restart
        ), label = "t"
    )
    Canvas(modifier = Modifier.size(22.dp)) {
        drawCoin(size.width / 2f, size.height / 2f, size.minDimension / 7.5f, t, value)
    }
}

/**
 * Vaisseau du joueur en vol de parade dans sa zone : il louvoie, penche dans les virages, sème une traîne
 * d'étincelles, et fait un tonneau une fois par cycle — ou tout de suite quand [kick] saute à 1 (il retombe
 * ensuite à 0 : c'est l'avancement du tonneau commandé).
 */
private fun DrawScope.drawParadeShip(img: ImageBitmap, t: Float, kick: Float, shipPx: Float) {
    val w = size.width
    val h = size.height
    val cx = w * (0.5f + 0.34f * sin(t * 0.9f))
    val cy = h * (0.5f + 0.16f * sin(t * 1.8f + 0.6f))
    with(ShmupFx) {
        // traîne : des étincelles restent un instant le long du chemin déjà parcouru, et retombent un peu
        for (k in 9 downTo 1) {
            val tt = t - k * 0.07f
            val life = 1f - k / 10f
            val tw = 0.6f + 0.4f * sin(t * 19f + k * 2.3f)
            drawGlow(w * (0.5f + 0.34f * sin(tt * 0.9f)) + sin(k * 5.1f) * shipPx * 0.16f,
                h * (0.5f + 0.16f * sin(tt * 1.8f + 0.6f)) + shipPx * (0.30f + 0.045f * k), shipPx * (0.07f + 0.10f * life) * tw, 0.75f * life)
        }
        drawGlow(cx, cy, shipPx * 0.95f, 0.30f + 0.06f * sin(t * 3f))
    }
    val q = (t / 5.5f) % 1f
    val auto = if (q > 0.84f) (q - 0.84f) / 0.16f else 0f
    val roll = if (kick > 0.001f) 1f - kick else auto
    val sx = cos(roll * 2f * PI.toFloat())
    val c = Offset(cx, cy)
    rotate(cos(t * 0.9f) * 13f, pivot = c) {
        // (vu de dessus, le tonneau écrase le vaisseau sur son axe ; jamais tout à fait plat : il resterait un trait)
        scale(if (abs(sx) < 0.10f) (if (sx < 0f) -0.10f else 0.10f) else sx, 1f, pivot = c) {
            drawImage(img, IntOffset.Zero, IntSize(img.width, img.height),
                IntOffset((cx - shipPx / 2f).toInt(), (cy - shipPx / 2f).toInt()), IntSize(shipPx.toInt(), shipPx.toInt()),
                filterQuality = FilterQuality.Low)
        }
    }
}

/**
 * Médaille de fin de stage, frappée à la fin du récap : rosace dorée à festons, émail cramoisi, étoile, deux
 * rubans. [perfect] (aucun dégât) : des ailes, trois petites étoiles et un reflet qui la balaie. Elle arrive de
 * devant l'écran ([slam] 0 → 1) et claque ([impact] saute à 1 puis retombe : éclair et éclats).
 */
@Composable
private fun StageMedal(perfect: Boolean, sizeDp: Float, slam: () -> Float, impact: () -> Float,
                       clock: androidx.compose.runtime.FloatState, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(sizeDp.dp)) {
        Canvas(modifier = Modifier.matchParentSize()) {
            with(ShmupFx) {
                drawStampBurst(size.width / 2f, size.height * 0.40f, size.minDimension * 0.36f,
                    if (perfect) Color(0xFFFFE94A) else Color(0xFFFF9DB4), impact())
            }
        }
        Box(modifier = Modifier.matchParentSize().graphicsLayer {
            val on = slam().coerceIn(0f, 1f)
            val s = 3.6f - 2.6f * on + 0.10f * impact()
            scaleX = s; scaleY = s
            alpha = (on * 3f).coerceIn(0f, 1f)
            rotationZ = -34f + 24f * on
        }.drawWithCache {
            val s = size.minDimension
            val c = Offset(size.width / 2f, s * 0.40f)
            val r = s * 0.265f
            val round = androidx.compose.ui.graphics.StrokeJoin.Round
            val rosette = Path().apply {
                for (k in 0 until 32) {
                    val a = k * PI.toFloat() / 16f
                    val rr = if (k % 2 == 0) r * 1.14f else r * 0.99f
                    if (k == 0) moveTo(c.x + cos(a) * rr, c.y + sin(a) * rr) else lineTo(c.x + cos(a) * rr, c.y + sin(a) * rr)
                }
                close()
            }
            val star = starPath(c, r * 0.58f)
            fun tail(dir: Float) = Path().apply {
                moveTo(c.x + dir * r * 0.10f, c.y + r * 0.60f); lineTo(c.x + dir * r * 0.78f, c.y + r * 0.60f)
                lineTo(c.x + dir * r * 1.02f, c.y + r * 2.02f); lineTo(c.x + dir * r * 0.58f, c.y + r * 1.72f)
                lineTo(c.x + dir * r * 0.20f, c.y + r * 2.02f); close()
            }
            val tails = listOf(tail(-1f), tail(1f))
            // aile : trois plumes qui s'ouvrent vers l'extérieur et le haut
            fun feather(dir: Float, k: Int) = Path().apply {
                val a0 = (-0.34f - 0.33f * k)
                val len = r * (1.28f - 0.17f * k)
                val bx = c.x + dir * r * 0.86f
                val by = c.y + r * (0.22f - 0.20f * k)
                val tx = c.x + dir * (r * 0.86f + cos(a0) * len)
                val ty = by + sin(a0) * len
                moveTo(bx, by - r * 0.16f); quadraticBezierTo((bx + tx) / 2f, by - r * 0.52f + sin(a0) * len * 0.5f, tx, ty)
                quadraticBezierTo((bx + tx) / 2f, by + r * 0.20f + sin(a0) * len * 0.5f, bx, by + r * 0.22f); close()
            }
            val feathers = if (perfect) listOf(feather(-1f, 2), feather(1f, 2), feather(-1f, 1), feather(1f, 1), feather(-1f, 0), feather(1f, 0)) else emptyList()
            val minis = if (perfect) listOf(starPath(Offset(c.x, c.y - r * 1.50f), r * 0.24f),
                starPath(Offset(c.x - r * 0.64f, c.y - r * 1.34f), r * 0.18f), starPath(Offset(c.x + r * 0.64f, c.y - r * 1.34f), r * 0.18f)) else emptyList()
            val gold = Brush.verticalGradient(listOf(Color(0xFFFFF8C8), Color(0xFFFFD43A), Color(0xFFE0870E)), c.y - r * 1.2f, c.y + r * 1.2f)
            val wing = Brush.verticalGradient(listOf(Color.White, Color(0xFFFFE9A0), Color(0xFFF0A020)), c.y - r * 1.4f, c.y + r * 0.6f)
            val ribbon = Brush.verticalGradient(listOf(Color(0xFFFF5A7A), Color(0xFFE2102E), Color(0xFF8E1230)), c.y + r * 0.6f, c.y + r * 2f)
            val enamel = Brush.radialGradient(listOf(Color(0xFFFF7A8C), Color(0xFFE2102E), Color(0xFF8E1230)), Offset(c.x - r * 0.2f, c.y - r * 0.3f), r * 0.95f)
            val ink = Stroke(s * 0.035f, join = round)
            onDrawBehind {
                val t = clock.floatValue
                for (p in tails) { drawPath(p, HUD_INK, style = ink); drawPath(p, ribbon) }
                for (p in feathers) { drawPath(p, HUD_INK, style = ink); drawPath(p, wing) }
                drawPath(rosette, HUD_INK, style = ink)
                drawPath(rosette, gold)
                drawCircle(Color(0xFFB06A08), r * 0.84f, c)
                drawCircle(enamel, r * 0.78f, c)
                drawPath(star, Color(0xFF8A3A00), style = Stroke(s * 0.03f, join = round))
                drawPath(star, gold)
                drawArc(Color.White.copy(alpha = 0.75f), 200f, 62f, false, Offset(c.x - r * 0.68f, c.y - r * 0.68f),
                    Size(r * 1.36f, r * 1.36f), style = Stroke(r * 0.07f, cap = StrokeCap.Round))
                for (p in minis) { drawPath(p, HUD_INK, style = Stroke(s * 0.028f, join = round)); drawPath(p, gold) }
                if (perfect) {
                    // un reflet traverse la médaille, une fois par cycle
                    val q = (t / 2.2f) % 1f
                    if (q < 0.34f) {
                        val k = q / 0.34f
                        val x = c.x - r * 1.5f + k * r * 3f
                        clipPath(rosette) {
                            drawLine(Color.White.copy(alpha = 0.60f * sin(k * PI.toFloat())), Offset(x + r * 0.5f, c.y - r * 1.3f),
                                Offset(x - r * 0.5f, c.y + r * 1.3f), strokeWidth = r * 0.34f)
                        }
                    }
                }
            }
        }) {}
    }
}

/** Une ligne de trésor du récap : icône, nom, quantité qui monte, valeur. Elle glisse en place ([enter] 0 → 1),
 *  est surlignée pendant son comptage ([active]) et sa valeur « claque » à la fin ([pop] 1 → 0). */
@Composable
private fun TallyRow(value: Int, name: String, count: Int, rowH: Float, active: Boolean,
                     enter: () -> Float, pop: () -> Float, clock: androidx.compose.runtime.FloatState) {
    val fs = (rowH * 0.56f).coerceIn(12.5f, 17f)
    val slide = with(androidx.compose.ui.platform.LocalDensity.current) { 44.dp.toPx() }
    val shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
    Row(
        modifier = Modifier.fillMaxWidth().height(rowH.dp).graphicsLayer {
            val e = enter().coerceIn(0f, 1f)
            alpha = e
            translationX = (1f - e) * (1f - e) * slide
        }.drawWithCache {
            val w = size.width
            val h = size.height
            val sk = h * 0.24f
            val band = Path().apply { moveTo(sk, 1f); lineTo(w, 1f); lineTo(w - sk, h - 1f); lineTo(0f, h - 1f); close() }
            val fill = Brush.horizontalGradient(listOf(coinColor(value).copy(alpha = 0.25f), coinColor(value)))
            onDrawBehind {
                val k = pop()
                if (active || k > 0.01f) drawPath(band, fill, alpha = if (active) 0.30f + 0.10f * sin(clock.floatValue * 14f) else 0.55f * k)
                else drawRect(Color(0x14FFFFFF), Offset(h * 0.3f, h - 1f), Size(w - h * 0.6f, 1f))
            }
        }.padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(modifier = Modifier.size((rowH * 0.84f).dp)) {
            drawCoin(size.width / 2f, size.height / 2f, size.minDimension / 7.2f, clock.floatValue * 0.9f + value, value)
        }
        Spacer(Modifier.width(8.dp))
        androidx.compose.foundation.text.BasicText(
            text = name, maxLines = 1, softWrap = false, overflow = androidx.compose.ui.text.style.TextOverflow.Clip,
            modifier = Modifier.weight(1f),
            style = androidx.compose.ui.text.TextStyle(color = coinColor(value), fontFamily = PixelHud, fontSize = dpText(fs),
                letterSpacing = dpText(0.6f), shadow = shadow))
        androidx.compose.foundation.text.BasicText(
            text = "×$count", maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(color = Color.White, fontFamily = Arcade, fontSize = dpText(fs), shadow = shadow))
        Box(modifier = Modifier.width((fs * 4.6f).dp).graphicsLayer {
            val s = 1f + 0.30f * pop()
            scaleX = s; scaleY = s
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0.5f)
        }, contentAlignment = Alignment.CenterEnd) {
            androidx.compose.foundation.text.BasicText(
                text = "$${value * count}", maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(
                    brush = Brush.verticalGradient(listOf(Color.White, coinColor(value))), fontFamily = Arcade, fontSize = dpText(fs), shadow = shadow))
        }
    }
}

/** Ligne de synthèse du récap (trésors, temps, bonus) : elle apparaît d'un coup, avec un éclat ([show] 0 → 1). */
@Composable
private fun SummaryRow(label: String, value: String, color: Color, rowH: Float, show: () -> Float, shine: Boolean,
                       clock: androidx.compose.runtime.FloatState) {
    val fs = (rowH * 0.60f).coerceIn(12.5f, 17f)
    val shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
    Row(
        modifier = Modifier.fillMaxWidth().height(rowH.dp).graphicsLayer {
            val e = show()
            alpha = e.coerceIn(0f, 1f)
            val s = 1f + 0.16f * (1f - e).coerceIn(0f, 1f)
            scaleX = s; scaleY = s
        }.drawWithCache {
            // bonus « aucun dégât » : une bande dorée, balayée par un reflet
            val w = size.width
            val h = size.height
            val sk = h * 0.24f
            val band = Path().apply { moveTo(sk, 1f); lineTo(w, 1f); lineTo(w - sk, h - 1f); lineTo(0f, h - 1f); close() }
            val fill = Brush.horizontalGradient(listOf(Color(0x59FFC233), Color(0x1FFFC233)))
            val edge = Stroke(1.5f.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round)
            onDrawBehind {
                if (!shine) return@onDrawBehind
                drawPath(band, fill)
                drawPath(band, Color(0xD9FFE08A), style = edge)
                val q = (clock.floatValue / 1.9f) % 1f
                if (q < 0.40f) clipPath(band) {
                    val x = -w * 0.1f + q / 0.40f * w * 1.2f
                    drawLine(Color.White.copy(alpha = 0.50f * sin(q / 0.40f * PI.toFloat())), Offset(x + sk, 0f), Offset(x - sk, h), strokeWidth = h * 0.55f)
                }
            }
        }.padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        androidx.compose.foundation.text.BasicText(
            text = label, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).padding(start = 4.dp),
            style = androidx.compose.ui.text.TextStyle(color = color, fontFamily = PixelHud, fontSize = dpText(fs),
                letterSpacing = dpText(1.2f), shadow = shadow))
        androidx.compose.foundation.text.BasicText(
            text = value, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.verticalGradient(listOf(Color.White, color)), fontFamily = Arcade, fontSize = dpText(fs * 1.08f), shadow = shadow))
    }
}

/**
 * Récap de fin de stage, monté comme une séquence « RESULT » de borne d'arcade : le titre s'écrase sur le décor
 * de fête (feux d'artifice sans fin), le panneau se déplie, chaque trésor se compte à son tour, puis le total,
 * le temps, le bonus « aucun dégât » ; le score défile jusqu'à sa valeur, la médaille est frappée (dorée et
 * ailée, sous une pluie de confettis, si le stage est PERFECT), et le bouton arrive. Le vaisseau du joueur
 * parade pendant tout ce temps. Un toucher pendant le comptage va droit à la médaille.
 */
@Composable
private fun StageResult(
    level: Int, coinsByValue: Map<Int, Int>, timeSec: Float, hitless: Boolean,
    score: Int, scored: Boolean, shipImg: ImageBitmap, onContinue: () -> Unit
) {
    val names = listOf(1 to stringResource(R.string.shmup_tr_silver), 5 to stringResource(R.string.shmup_tr_gold), 10 to stringResource(R.string.shmup_tr_ruby),
        20 to stringResource(R.string.shmup_tr_sapphire), 50 to stringResource(R.string.shmup_tr_ingot), 100 to stringResource(R.string.shmup_tr_diamond))
    // (figé à l'entrée : le récap ne change pas sous les yeux du joueur)
    val rows = remember { names.mapNotNull { (v, _) -> val c = coinsByValue[v] ?: 0; if (c > 0) v to c else null } }
    val mm = (timeSec / 60f).toInt(); val ss = (timeSec % 60f).toInt()
    val bonus = if (hitless && scored) 5000 else 0
    val total = rows.sumOf { it.first * it.second }
    val art = shArtNow(shWinArt(level))
    val clock = rememberFxClock()
    val scene = rememberEntrance(0, 700)
    val chipIn = rememberEntrance(120)
    val panelIn = rememberEntrance(520, 420)
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }
    // comptage : quantités affichées, entrée et « claque » de chaque ligne
    val shown = remember { androidx.compose.runtime.mutableStateListOf<Int>().apply { repeat(rows.size) { add(0) } } }
    val rowIn = remember { List(rows.size) { androidx.compose.animation.core.Animatable(0f) } }
    val rowPop = remember { List(rows.size) { androidx.compose.animation.core.Animatable(0f) } }
    var active by remember { mutableIntStateOf(-1) }
    val sumIn = remember { List(3) { androidx.compose.animation.core.Animatable(0f) } }   // trésors, temps, bonus
    val heroIn = remember { androidx.compose.animation.core.Animatable(0f) }
    val heroPop = remember { androidx.compose.animation.core.Animatable(0f) }
    val count = remember { androidx.compose.animation.core.Animatable(score.toFloat()) }
    val medal = remember { androidx.compose.animation.core.Animatable(0f) }
    val medalHit = remember { androidx.compose.animation.core.Animatable(0f) }
    val party = remember { androidx.compose.animation.core.Animatable(0f) }     // confettis du PERFECT
    val buttonIn = remember { androidx.compose.animation.core.Animatable(0f) }
    var skip by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val tw = androidx.compose.animation.core.tween<Float>(240, easing = androidx.compose.animation.core.FastOutSlowInEasing)
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(300)
        slam.animateTo(1f, androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        Haptics.heavy()
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(650, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    LaunchedEffect(Unit) {
        // la médaille est frappée, puis le bouton arrive : la fin commune du comptage et du raccourci
        suspend fun finale() {
            medal.animateTo(1f, androidx.compose.animation.core.tween(230, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            Haptics.heavy()
            if (hitless) SoundEngine.playLevelUp() else SoundEngine.playPowerUp()
            launch { medalHit.snapTo(1f); medalHit.animateTo(0f, androidx.compose.animation.core.tween(750, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
            if (hitless) launch { party.animateTo(1f, androidx.compose.animation.core.tween(500)) }
            shDelay(260)
            done = true
            buttonIn.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.52f, stiffness = 420f))
        }
        val seq = launch {
            shDelay(950)                                   // le titre et le panneau d'abord
            for (i in rows.indices) {
                active = i
                launch { rowIn[i].animateTo(1f, tw) }
                val target = rows[i].second
                val steps = target.coerceIn(1, 12)
                for (s in 1..steps) {
                    shown[i] = target * s / steps
                    SoundEngine.playTick()                 // un « tic » à chaque incrément du compteur
                    shDelay(46)
                }
                SoundEngine.playCoin(coinTier(rows[i].first))
                launch { rowPop[i].snapTo(1f); rowPop[i].animateTo(0f, androidx.compose.animation.core.tween(380)) }
                shDelay(150)
            }
            active = -1
            if (scored) { SoundEngine.playCoin(1); sumIn[0].animateTo(1f, tw) }
            SoundEngine.playTick(); sumIn[1].animateTo(1f, tw)
            if (bonus > 0) { shDelay(120); SoundEngine.playCoin(3); Haptics.heavy(); sumIn[2].animateTo(1f, tw); shDelay(260) }
            heroIn.animateTo(1f, tw)
            if (bonus > 0) {
                val ticks = launch { while (true) { SoundEngine.playTick(); kotlinx.coroutines.delay(70) } }
                count.animateTo((score + bonus).toFloat(), androidx.compose.animation.core.tween(800, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                ticks.cancel()
            }
            launch { heroPop.snapTo(1f); heroPop.animateTo(0f, androidx.compose.animation.core.tween(420)) }
            shDelay(300)
            finale()
        }
        // un toucher pendant le comptage : tout est révélé d'un coup, et la médaille tombe
        androidx.compose.runtime.snapshotFlow { skip }.first { it }
        if (!done && seq.isActive) {
            seq.cancel()
            active = -1
            for (i in rows.indices) { shown[i] = rows[i].second; rowIn[i].snapTo(1f); rowPop[i].snapTo(0f) }
            for (a in sumIn) a.snapTo(1f)
            heroIn.snapTo(1f); heroPop.snapTo(0f)
            count.snapTo((score + bonus).toFloat())
            SoundEngine.playCoin(2)
            finale()
        }
    }
    val heroLabel = if (scored) "SCORE" else stringResource(R.string.shmup_treasures)
    androidx.compose.foundation.layout.BoxWithConstraints(
        // (le fond capte les touchers : rien ne traverse vers le jeu resté dessous)
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { if (!done) skip = true }
    ) {
        val wide = maxWidth > maxHeight
        val screenH = maxHeight
        val screenW = maxWidth
        val shake = with(androidx.compose.ui.platform.LocalDensity.current) { 5.dp.toPx() }
        Box(modifier = Modifier.fillMaxSize().graphicsLayer {
            // tremblement aux deux impacts (titre, médaille), amorti jusqu'à zéro ; léger grossissement : aucun bord découvert
            val k = max(impact.value, medalHit.value * 0.8f)
            translationX = sin(k * 43f) * k * shake
            translationY = sin(k * 31f + 1f) * k * shake * 0.7f
            scaleX = 1.035f; scaleY = 1.035f
        }.drawWithCache {
            val w = size.width
            val h = size.height
            // voiles de lisibilité : le haut (titre) et le bas (bouton) ; en paysage, les deux côtés
            val sides = Brush.horizontalGradient(0f to HUD_INK.copy(alpha = 0.55f), 0.45f to HUD_INK.copy(alpha = 0.25f), 1f to HUD_INK.copy(alpha = 0.60f))
            val top = Brush.verticalGradient(0f to HUD_INK.copy(alpha = 0.78f), 1f to Color.Transparent, startY = 0f, endY = h * 0.30f)
            val bottom = Brush.verticalGradient(0f to Color.Transparent, 1f to HUD_INK.copy(alpha = 0.80f), startY = h * 0.80f, endY = h)
            onDrawBehind {
                val t = clock.floatValue
                val f = drawArtCover(art, 1.04f + 0.10f * (1f - scene.value) + 0.02f * sin(t * 0.23f), 0.5f, 0.5f, 0.5f, 0.5f)
                if (wide) drawRect(sides)
                else {
                    drawRect(top, Offset.Zero, Size(w, h * 0.30f))
                    drawRect(bottom, Offset(0f, h * 0.80f), Size(w, h * 0.20f))
                }
                with(ShmupFx) {
                    // feux d'artifice en gros pixels, à l'échelle de ceux de l'illustration ; plus nourris pour un PERFECT
                    drawFireworks(t, if (hitless) 7 else 4, h * 0.04f, h * (if (wide) 0.60f else 0.40f), scene.value, pixel = f.w / art.width * 4f)
                    drawConfetti(t, party.value)
                    drawScanlines(t, 0.10f)
                }
                // révélation : on sort de l'éclat blanc de la victoire
                val k = 1f - scene.value
                if (k > 0.004f) drawRect(Color.White.copy(alpha = (0.85f * k * k).coerceIn(0f, 1f)))
            }
        }) {}
        val title: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { width ->
            HudText("STAGE $level", dpText(if (wide) 19f else 23f), CYAN_HOT, CYAN, spacing = dpText(3f),
                modifier = Modifier.riseIn({ chipIn.value }, from = 14.dp))
            if (hitless) ImpactTitle("PERFECT!", width, if (wide) 44f else 56f, { slam.value }, { impact.value }, clock,
                top = Color.White, bottom = Color(0xFFFFC21A), glow = Color(0xFFFFB02E), glowGain = 1.2f)
            else ImpactTitle("CLEAR!", width, if (wide) 46f else 60f, { slam.value }, { impact.value }, clock,
                top = Color.White, bottom = Color(0xFFFFC21A), glow = Color(0xFFFF7A1E), glowGain = 0.9f)
        }
        val hero: @Composable (Float) -> Unit = { sz ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.graphicsLayer {
                alpha = heroIn.value.coerceIn(0f, 1f)
                val s = 1f + 0.13f * heroPop.value
                scaleX = s; scaleY = s
            }) {
                RuledLabel(heroLabel, Color(0xFFB9ECFF), 12f)
                if (scored) ScoreDigits(if (count.value >= score + bonus) score + bonus else count.value.toInt(), sz, Color.White, Color(0xFF8FE3FF), big = true)
                else HudText("$$total", dpText(sz), Color(0xFFFFF7B0), Color(0xFFFFB02E))
            }
        }
        val medalView: @Composable (Float) -> Unit = { sz ->
            StageMedal(hitless, sz, { medal.value }, { medalHit.value }, clock)
        }
        // panneau du comptage ; [rowH] = hauteur d'une ligne de trésor, [inside] = score et médaille dans le panneau
        val panel: @Composable (Modifier, Float, Boolean) -> Unit = { m, rowH, inside ->
            Column(
                modifier = m.graphicsLayer {
                    val p = panelIn.value
                    alpha = p.coerceIn(0f, 1f)
                    scaleY = 0.86f + 0.14f * p
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }.drawBehind { drawScorePanel() }.padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                rows.forEachIndexed { i, (value, _) ->
                    TallyRow(value, names.first { it.first == value }.second, shown[i], rowH, active == i,
                        { rowIn[i].value }, { rowPop[i].value }, clock)
                }
                if (rows.isNotEmpty()) Spacer(Modifier.height(5.dp))
                val sumH = (rowH * 0.92f).coerceAtLeast(21f)
                if (scored) SummaryRow(stringResource(R.string.shmup_treasures), "$$total", GOLD, sumH, { sumIn[0].value }, false, clock)
                SummaryRow(stringResource(R.string.shmup_time), "%d:%02d".format(mm, ss), CYAN, sumH, { sumIn[1].value }, false, clock)
                if (bonus > 0) SummaryRow(stringResource(R.string.shmup_no_damage), "+$bonus", Color(0xFFFFE08A), sumH, { sumIn[2].value }, true, clock)
                if (inside) {
                    Spacer(Modifier.height(if (hitless) 14.dp else 6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { hero(36f) }
                        medalView(108f)
                    }
                }
            }
        }
        val button: @Composable (Modifier) -> Unit = { m ->
            ArcadeButton(stringResource(R.string.shmup_continue), primary = true, icon = ArcIcon.NEXT, clock = clock,
                modifier = m.riseIn({ buttonIn.value }), enabled = { done && buttonIn.value > 0.6f }, onClick = onContinue)
        }
        // zone de parade du vaisseau : la place laissée libre, au-dessus de la foule en liesse
        val parade: @Composable (Modifier) -> Unit = { m ->
            Canvas(modifier = m.graphicsLayer { alpha = (scene.value * 1.5f).coerceIn(0f, 1f) }) {
                val px = min(size.height * 0.80f, 100.dp.toPx())
                if (px > 30.dp.toPx()) drawParadeShip(shipImg, clock.floatValue, medalHit.value, px)
            }
        }
        val safe = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        if (wide) {
            Row(modifier = safe.padding(horizontal = 26.dp, vertical = 12.dp)) {
                val colW = ((screenW - 52.dp - 22.dp) * 0.44f).coerceAtMost(360.dp)
                Column(modifier = Modifier.width(colW).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    title(colW)
                    Row(modifier = Modifier.weight(1f).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { hero(30f) }
                        medalView(min(96f, (screenH.value - 215f).coerceAtLeast(60f)))
                    }
                    button(Modifier.fillMaxWidth())
                }
                Spacer(Modifier.width(22.dp))
                androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                    val lines = rows.size + (if (scored) 2 else 1) + (if (bonus > 0) 1 else 0)
                    val rowH = ((maxHeight.value - 34f) / max(1, lines)).coerceIn(20f, 32f)
                    panel(Modifier.fillMaxWidth(), rowH, false)
                }
            }
            // (en paysage, le vaisseau parade en haut du panneau, au-dessus du décor)
        } else {
            val colW = (screenW - 28.dp).coerceAtMost(420.dp)
            Column(modifier = safe, horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(screenH * 0.035f))
                title(colW)
                Spacer(Modifier.height(8.dp))
                panel(Modifier.width(colW), if (screenH < 700.dp) 26f else 30f, true)
                parade(Modifier.weight(1f).fillMaxWidth())
                button(Modifier.width(colW.coerceAtMost(330.dp)))
                Spacer(Modifier.height(22.dp))
            }
        }
    }
}

/** Bouton retour : le même bouton « verre » que dans toute l'app (en haut à gauche). */
@Composable
private fun ShBackButton(onBack: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        BackButton(onBack = { SoundEngine.playUi(); onBack() }, modifier = Modifier.align(Alignment.TopStart))
    }
}

/**
 * Bandeau « STAGE CLEAR » / « PERFECT » pendant l'envol du vaisseau : il s'écrase à l'écran (éclair, éclats),
 * puis respire. PERFECT : des rayons dorés tournent derrière lui.
 */
@Composable
private fun CenterBanner(text: String, color: Color) {
    // Sprite IA valide pour PERFECT et STAGE CLEAR (sinon texte).
    val perfect = text == "PERFECT"
    val sprite = when {
        perfect -> R.drawable.cs_perfect
        text.contains("CLEAR") -> R.drawable.cs_stgclr
        else -> 0
    }
    val clock = rememberFxClock()
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        slam.animateTo(1f, androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    Box(modifier = Modifier.fillMaxSize().drawBehind {
        val t = clock.floatValue
        val on = slam.value.coerceIn(0f, 1f)
        with(ShmupFx) {
            if (perfect) drawSunRays(t, center.x, center.y, size.minDimension * 0.95f, Color(0xFFFFE08A), 0.30f * on, 14, 10f)
            drawGlow(center.x, center.y, size.minDimension * 0.62f, 0.26f * on)
            drawStampBurst(center.x, center.y, size.minDimension * 0.30f, if (perfect) Color(0xFFFFE94A) else Color(0xFF6CE8FF), impact.value)
        }
    }, contentAlignment = Alignment.Center) {
        val layer = Modifier.graphicsLayer {
            val on = slam.value
            val s = (3.2f - 2.2f * on + 0.08f * impact.value) * (1f + 0.015f * sin(clock.floatValue * 3f))
            scaleX = s; scaleY = s
            alpha = (on * 2.5f).coerceIn(0f, 1f)
        }
        if (sprite != 0) {
            Image(painter = painterResource(sprite), contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(0.9f).fillMaxHeight(0.6f).then(layer))
        } else {
            Text(text, color = color, fontFamily = PixelHud,
                fontWeight = FontWeight.ExtraBold, fontSize = 44.sp, textAlign = TextAlign.Center, modifier = layer)
        }
    }
}

/** Une entrée datée (jj/mm/aa) ? Les anciennes entrées portent encore un nom de trois lettres. */
private val SCORE_DATE = Regex("""\d{2}/\d{2}/\d{2}""")

/**
 * Passage de victoire du vaisseau du joueur : il traverse l'écran de bas en haut en serpentant, enchaîne
 * deux tonneaux et sème des étincelles. [p] = avancement du passage (0 → 1) ; rien n'est dessiné hors de là.
 */
private fun DrawScope.drawVictoryPass(img: ImageBitmap, p: Float, t: Float, shipPx: Float) {
    if (p <= 0.001f || p >= 0.999f) return
    val w = size.width
    val h = size.height
    val cx = w * (0.5f + 0.34f * sin(p * 5.2f + 0.8f))
    val cy = h * 1.10f - (h * 1.28f) * p
    with(ShmupFx) {
        for (k in 12 downTo 1) {
            val pp = p - k * 0.011f
            val life = 1f - k / 13f
            drawGlow(w * (0.5f + 0.34f * sin(pp * 5.2f + 0.8f)) + sin(k * 5.1f) * shipPx * 0.20f, h * 1.10f - (h * 1.28f) * pp + shipPx * 0.30f,
                shipPx * (0.08f + 0.14f * life) * (0.6f + 0.4f * sin(t * 19f + k * 2.3f)), 0.80f * life)
        }
        drawGlow(cx, cy, shipPx * 1.05f, 0.36f)
    }
    val sx = cos(p * 4f * PI.toFloat())
    val c = Offset(cx, cy)
    rotate(cos(p * 5.2f + 0.8f) * 20f, pivot = c) {
        scale(if (abs(sx) < 0.10f) (if (sx < 0f) -0.10f else 0.10f) else sx, 1f, pivot = c) {
            drawImage(img, IntOffset.Zero, IntSize(img.width, img.height),
                IntOffset((cx - shipPx / 2f).toInt(), (cy - shipPx / 2f).toInt()), IntSize(shipPx.toInt(), shipPx.toInt()),
                filterQuality = FilterQuality.Low)
        }
    }
}

/** Étiquette discrète (mode de jeu), dans le style de l'étiquette de niveau du HUD. */
@Composable
private fun ModeChip(text: String) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xB3090613))
            .border(1.dp, CYAN.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        androidx.compose.foundation.text.BasicText(
            text = text, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(color = CYAN, fontFamily = PixelHud, fontSize = dpText(11f), letterSpacing = dpText(1.4f))
        )
    }
}

/** Score en chiffres de largeur fixe (colonnes alignées d'une ligne à l'autre), zéros de tête estompés. */
@Composable
private fun ScoreDigits(value: Int, sizeDp: Float, top: Color, bottom: Color, big: Boolean = false) {
    val text = value.coerceAtLeast(0).toString().padStart(7, '0')
    val lead = text.indexOfFirst { it != '0' }.let { if (it < 0) text.length - 1 else it }
    Row {
        text.forEachIndexed { i, ch ->
            Box(modifier = Modifier.width((sizeDp * 0.66f).dp), contentAlignment = Alignment.Center) {
                val a = if (i < lead) 0.32f else 1f
                if (big) BigDigit(ch.toString(), sizeDp, if (i < lead) Color(0xFF5C5076) else top, if (i < lead) Color(0xFF342A49) else bottom)
                else androidx.compose.foundation.text.BasicText(
                    text = ch.toString(), maxLines = 1, softWrap = false,
                    style = androidx.compose.ui.text.TextStyle(
                        brush = Brush.verticalGradient(listOf(top, bottom)), alpha = a, fontFamily = Arcade, fontSize = dpText(sizeDp),
                        shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
                    )
                )
            }
        }
    }
}

/** Grand chiffre du score vedette : contour sombre net, relief porté vers le bas, face en dégradé. */
@Composable
private fun BigDigit(ch: String, sizeDp: Float, top: Color, bottom: Color) {
    val outline = with(androidx.compose.ui.platform.LocalDensity.current) { (sizeDp * 0.15f).dp.toPx() }
    val stroke = androidx.compose.ui.text.TextStyle(
        color = HUD_INK, fontFamily = Arcade, fontSize = dpText(sizeDp),
        drawStyle = Stroke(width = outline, join = androidx.compose.ui.graphics.StrokeJoin.Round)
    )
    Box {
        androidx.compose.foundation.text.BasicText(ch, maxLines = 1, softWrap = false, style = stroke,
            modifier = Modifier.offset(y = (sizeDp * 0.07f).dp))
        androidx.compose.foundation.text.BasicText(ch, maxLines = 1, softWrap = false, style = stroke)
        androidx.compose.foundation.text.BasicText(ch, maxLines = 1, softWrap = false,
            style = androidx.compose.ui.text.TextStyle(
                brush = Brush.verticalGradient(listOf(top, bottom)), fontFamily = Arcade, fontSize = dpText(sizeDp)))
    }
}

/** Panneau du tableau : deux pans coupés soulignés de cramoisi, fond sombre, liseré clair. */
private fun DrawScope.drawScorePanel() {
    val w = size.width
    val h = size.height
    val c = 16.dp.toPx()
    val p = Path().apply { moveTo(c, 0f); lineTo(w, 0f); lineTo(w, h - c); lineTo(w - c, h); lineTo(0f, h); lineTo(0f, c); close() }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xEB1C0F2A), Color(0xF20A0614))))
    drawPath(p, Brush.verticalGradient(listOf(Color(0x70FFFFFF), Color(0x1FFFFFFF))), style = Stroke(1.5f.dp.toPx()))
    drawLine(CRIM, Offset(0f, c), Offset(c, 0f), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
    drawLine(CRIM, Offset(w - c, h), Offset(w, h - c), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)
}

/**
 * Une ligne du tableau : rang (médaille inclinée pour le podium), date, score. [entry] nul = rang encore
 * libre, dessiné en pointillés. [mine] = la partie qui vient de finir : bande cyan qui clignote comme sur une
 * borne, repère dans la marge, et un éclair blanc quand elle s'insère ([flash] 1 → 0).
 */
@Composable
private fun ScoreRow(
    rank: Int, entry: com.goodbrainrot.app.data.ScoreEntry?, mine: Boolean, rowH: Float,
    clock: androidx.compose.runtime.FloatState, flash: () -> Float, modifier: Modifier
) {
    val fs = (rowH * 0.54f).coerceIn(12.5f, 20f)
    val podium = entry != null && rank <= 3
    Row(
        modifier = modifier.fillMaxWidth().height(rowH.dp).drawWithCache {
            val w = size.width
            val h = size.height
            val sk = h * 0.24f
            val m = 1.5f.dp.toPx()
            val band = Path().apply { moveTo(sk, m); lineTo(w, m); lineTo(w - sk, h - m); lineTo(0f, h - m); close() }
            val fill = Brush.horizontalGradient(listOf(CYAN.copy(alpha = 0.42f), CYAN.copy(alpha = 0.12f)))
            val a = 5.dp.toPx()
            val tip = Path().apply { moveTo(-a, h / 2f - a); lineTo(0f, h / 2f); lineTo(-a, h / 2f + a); close() }
            val edge = Stroke(1.5f.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round)
            onDrawBehind {
                if (mine) {
                    val t = clock.floatValue
                    // clignotement de borne : deux niveaux nets, adoucis par une respiration
                    val glow = (if ((t * 2.6f) % 1f < 0.55f) 1f else 0.55f) * (0.90f + 0.10f * sin(t * 3.4f))
                    drawPath(band, fill, alpha = glow)
                    drawPath(band, CYAN.copy(alpha = 0.90f * glow), style = edge)
                    val k = flash()
                    if (k > 0.01f) drawPath(band, Color.White.copy(alpha = k * 0.85f))
                    // repère : une pointe qui désigne la ligne, depuis la marge du panneau
                    translate(-4.dp.toPx() + 1.5f.dp.toPx() * sin(t * 5.2f), 0f) { drawPath(tip, CYAN_HOT) }
                } else {
                    drawRect(Color(0x12FFFFFF), Offset(h * 0.3f, h - 1f), Size(w - h * 0.6f, 1f))
                }
            }
        }.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width((fs * 2.1f).dp).height((fs * 1.36f).dp).drawWithCache {
                val sk = size.height * 0.26f
                val medal = Path().apply { moveTo(sk, 0f); lineTo(size.width, 0f); lineTo(size.width - sk, size.height); lineTo(0f, size.height); close() }
                val metal = Brush.verticalGradient(when (rank) {
                    1 -> listOf(Color(0xFFFFF6B0), Color(0xFFFFC21A))
                    2 -> listOf(Color(0xFFF6F8FF), Color(0xFF98A3BA))
                    else -> listOf(Color(0xFFFFD2A6), Color(0xFFBA6A2C))
                })
                val ink = Stroke(3.dp.toPx(), join = androidx.compose.ui.graphics.StrokeJoin.Round)
                onDrawBehind {
                    if (!podium) return@onDrawBehind
                    drawPath(medal, HUD_INK, style = ink)
                    drawPath(medal, metal)
                    clipPath(medal) { drawRect(Color.White.copy(alpha = 0.35f), Offset.Zero, Size(size.width, size.height * 0.38f)) }
                }
            },
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "$rank", maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(
                    color = when { podium -> HUD_INK; entry != null -> Color(0xA6FFFFFF); else -> Color(0x47FFFFFF) },
                    fontFamily = Arcade, fontSize = dpText(fs * 0.86f)
                )
            )
        }
        Spacer(Modifier.width(12.dp))
        if (entry != null) {
            // (ancienne entrée sans date : la colonne garde sa forme, en pointillés discrets)
            val dated = SCORE_DATE.matches(entry.name)
            androidx.compose.foundation.text.BasicText(
                text = if (dated) entry.name else "--/--/--", maxLines = 1, softWrap = false, modifier = Modifier.weight(1f),
                style = androidx.compose.ui.text.TextStyle(
                    color = when { mine -> Color.White; dated -> Color(0xFFCDBFDB); else -> Color(0x73CDBFDB) }, fontFamily = PixelHud,
                    fontSize = dpText(fs * 0.78f), letterSpacing = dpText(0.8f),
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0xCC000000), Offset(0f, 2f), 3f)
                )
            )
            if (rank == 1) ScoreDigits(entry.score, fs, Color(0xFFFFF6B0), Color(0xFFFFC21A))
            else ScoreDigits(entry.score, fs, Color.White, Color(0xFFB9ECFF))
        } else {
            // rang libre : la date et le score sont des pointillés
            Canvas(modifier = Modifier.weight(1f).height(rowH.dp)) {
                val y = size.height / 2f
                val seg = fs.dp.toPx() * 0.42f
                for (k in 0..2) drawLine(Color(0x33FFFFFF), Offset(k * seg * 1.7f, y), Offset(k * seg * 1.7f + seg, y),
                    strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            Canvas(modifier = Modifier.width((fs * 0.66f * 7f).dp).height(rowH.dp)) {
                val y = size.height / 2f
                val cell = size.width / 7f
                for (k in 0 until 7) drawCircle(Color(0x38FFFFFF), 1.8f.dp.toPx(), Offset(cell * (k + 0.5f), y))
            }
        }
    }
}

/**
 * Tableau des dix meilleurs scores, en colonnes. Les lignes arrivent l'une après l'autre ([appear] 0 → 1) ;
 * celle du joueur ne s'insère qu'une fois son score compté ([mineIn] 0 → 1, puis [mineFlash] 1 → 0).
 * Si la hauteur manque, le tableau montre moins de rangs — et garde toujours la ligne du joueur.
 */
@Composable
private fun ScoreTable(
    scores: List<com.goodbrainrot.app.data.ScoreEntry>, mine: Int, clock: androidx.compose.runtime.FloatState,
    appear: () -> Float, mineIn: () -> Float, mineFlash: () -> Float, modifier: Modifier
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val padV = 10f
        val room = maxHeight.value - padV * 2f
        val n = (room / 24f).toInt().coerceIn(3, 10)
        val rowH = (room / n).coerceIn(20f, 40f)
        val slide = with(androidx.compose.ui.platform.LocalDensity.current) { 46.dp.toPx() }
        Column(
            modifier = Modifier.fillMaxWidth()
                // le panneau se déplie depuis le haut au début de l'entrée, puis les lignes s'y rangent
                .graphicsLayer {
                    val p = (appear() * 3.2f).coerceIn(0f, 1f)
                    val e = 1f - (1f - p) * (1f - p) * (1f - p)
                    alpha = e
                    scaleY = 0.90f + 0.10f * e
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0f)
                }
                .drawBehind { drawScorePanel() }.padding(vertical = padV.dp, horizontal = 12.dp)
        ) {
            for (slot in 0 until n) {
                val i = if (slot == n - 1 && mine >= n) mine else slot
                ScoreRow(
                    rank = i + 1, entry = scores.getOrNull(i), mine = i == mine, rowH = rowH, clock = clock, flash = mineFlash,
                    modifier = Modifier.graphicsLayer {
                        if (i == mine) {
                            // la ligne du joueur arrive de loin, vite, et se cale d'un coup
                            val e = mineIn().coerceIn(0f, 1f)
                            alpha = (e * 3f).coerceIn(0f, 1f)
                            translationX = (1f - e) * (1f - e) * slide * 6f
                        } else {
                            val p = (appear() * (1f + n * 0.09f) - slot * 0.09f).coerceIn(0f, 1f)
                            val e = 1f - (1f - p) * (1f - p)
                            alpha = e
                            translationX = (1f - e) * slide
                        }
                    }
                )
            }
        }
    }
}

/**
 * Plaque du rang obtenu, frappée sous le score une fois celui-ci compté : métal du podium (or, argent,
 * bronze) ou acier bleuté. Elle arrive de devant l'écran ([slam] 0 → 1) et claque ([impact] 1 → 0).
 */
@Composable
private fun RankBadge(rank: Int, sizeDp: Float, slam: () -> Float, impact: () -> Float, clock: androidx.compose.runtime.FloatState) {
    val metal = when (rank) {
        1 -> listOf(Color(0xFFFFF8C8), Color(0xFFFFD43A), Color(0xFFFF9A1A))
        2 -> listOf(Color.White, Color(0xFFDDE4F2), Color(0xFF98A3BA))
        3 -> listOf(Color(0xFFFFE7CC), Color(0xFFFFB877), Color(0xFFBA6A2C))
        else -> listOf(Color(0xFFF2FDFF), Color(0xFF9BE9FF), Color(0xFF3FA9D6))
    }
    Box(contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            with(ShmupFx) { drawStampBurst(center.x, center.y, size.height * 0.95f, metal[1], impact()) }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.graphicsLayer {
                val on = slam().coerceIn(0f, 1f)
                val s = 3.4f - 2.4f * on + 0.10f * impact()
                scaleX = s; scaleY = s
                alpha = (on * 3f).coerceIn(0f, 1f)
                rotationZ = -4f
            }.drawWithCache {
                val w = size.width
                val h = size.height
                val sk = h * 0.26f
                val plate = Path().apply { moveTo(sk, 0f); lineTo(w, 0f); lineTo(w - sk, h); lineTo(0f, h); close() }
                val face = Brush.verticalGradient(metal)
                val ink = Stroke(3.5f.dp.toPx() * 2f, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                onDrawBehind {
                    drawPath(plate, HUD_INK, style = ink)
                    translate(0f, 4.dp.toPx()) { drawPath(plate, HUD_INK) }
                    drawPath(plate, face)
                    clipPath(plate) {
                        drawRect(Color.White.copy(alpha = 0.40f), Offset.Zero, Size(w, h * 0.42f))
                        // un reflet balaie la plaque, une fois par cycle
                        val q = (clock.floatValue / 2.4f) % 1f
                        if (q < 0.32f) {
                            val x = -w * 0.2f + q / 0.32f * w * 1.4f
                            drawLine(Color.White.copy(alpha = 0.60f * sin(q / 0.32f * PI.toFloat())), Offset(x + sk, 0f), Offset(x - sk, h), strokeWidth = h * 0.5f)
                        }
                    }
                }
            }.padding(horizontal = (sizeDp * 0.95f).dp, vertical = (sizeDp * 0.20f).dp)
        ) {
            androidx.compose.foundation.text.BasicText(
                text = "RANK", maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(color = HUD_INK, fontFamily = Arcade, fontSize = dpText(sizeDp * 0.62f), letterSpacing = dpText(2f)))
            Spacer(Modifier.width((sizeDp * 0.36f).dp))
            androidx.compose.foundation.text.BasicText(
                text = "$rank", maxLines = 1, softWrap = false,
                style = androidx.compose.ui.text.TextStyle(color = HUD_INK, fontFamily = Arcade, fontSize = dpText(sizeDp * 1.12f),
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0x8CFFFFFF), Offset(0f, 2.5f), 0.5f)))
        }
    }
}

/**
 * Tableau des scores de fin de partie, sous le « Soleil rouge » : les rayons du soleil tournent, des braises
 * montent, le vaisseau du joueur traverse l'écran en tonneaux. Le score se compte ; s'il dépasse le record,
 * tout bascule à cet instant (éclair doré, chiffres dorés, feux d'artifice, confettis, second passage du
 * vaisseau). Puis la ligne du joueur s'insère dans le tableau, la plaque de son rang est frappée, et la
 * mention du champion arrive. Sans classement : un mot gentil à la place. En paysage : en-tête et boutons
 * à gauche, tableau à droite.
 */
@Composable
private fun ScoreBoard(score: Int, scored: Boolean, newBest: Boolean, shipImg: ImageBitmap,
                       gameKey: String = SHMUP_KEY, subtitle: String? = null, extra: String? = null,
                       onReplay: () -> Unit, onBack: () -> Unit) {
    @Suppress("UNUSED_EXPRESSION") HighScores.version.value
    val scores = remember(HighScores.version.value, gameKey) { HighScores.top(gameKey) }
    // la ligne du joueur : le score de cette partie, enregistré à la date du jour
    val mine = remember(scores, score, scored) {
        if (scored && score > 0) HighScores.today().let { d -> scores.indexOfFirst { it.score == score && it.name == d } } else -1
    }
    // le record à battre : le meilleur des AUTRES scores du tableau
    val prevBest = remember(scores, mine) { scores.filterIndexed { i, _ -> i != mine }.firstOrNull()?.score ?: 0 }
    val art = shArtNow(shArt(R.drawable.cs_intro))
    val clock = rememberFxClock()
    val scene = rememberEntrance(0, 900)
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(120)
        slam.animateTo(1f, androidx.compose.animation.core.tween(200, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        Haptics.heavy()
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(600, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    val heroIn = rememberEntrance(330)
    val tableIn = rememberEntrance(520, 900)
    val buttonsIn = rememberEntrance(900, bounce = true)
    val count = remember { androidx.compose.animation.core.Animatable(0f) }
    val pop = remember { androidx.compose.animation.core.Animatable(0f) }
    val champion = remember { androidx.compose.animation.core.Animatable(0f) }
    val kind = remember { androidx.compose.animation.core.Animatable(0f) }         // le mot gentil (pas de rang)
    val rankSlam = remember { androidx.compose.animation.core.Animatable(0f) }
    val rankHit = remember { androidx.compose.animation.core.Animatable(0f) }
    val mineIn = remember { androidx.compose.animation.core.Animatable(0f) }
    val mineFlash = remember { androidx.compose.animation.core.Animatable(0f) }
    val party = remember { androidx.compose.animation.core.Animatable(0f) }        // fête du record
    val flash = remember { androidx.compose.animation.core.Animatable(0f) }
    val fly = remember { androidx.compose.animation.core.Animatable(0f) }          // passage du vaisseau
    var gilded by remember { mutableStateOf(false) }
    LaunchedEffect(score, scored) {
        val pass = androidx.compose.animation.core.tween<Float>(1900, easing = androidx.compose.animation.core.LinearEasing)
        val bounce = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.5f, stiffness = 420f)
        launch { kotlinx.coroutines.delay(350); fly.animateTo(1f, pass) }
        if (!scored) { kotlinx.coroutines.delay(900); kind.animateTo(1f, bounce); return@LaunchedEffect }
        kotlinx.coroutines.delay(520)
        // le record tombe : tout l'écran bascule dans la fête
        fun record() {
            gilded = true
            Haptics.heavy()
            SoundEngine.playCoin(3)
            launch { flash.snapTo(1f); flash.animateTo(0f, androidx.compose.animation.core.tween(800)) }
            launch { party.animateTo(1f, androidx.compose.animation.core.tween(600)) }
            launch { kotlinx.coroutines.delay(500); fly.snapTo(0f); fly.animateTo(1f, pass) }
        }
        if (score > 0) {
            val ticks = launch { while (true) { SoundEngine.playTick(); kotlinx.coroutines.delay(85) } }
            if (newBest && prevBest in 1 until score) {
                count.animateTo(prevBest.toFloat(), androidx.compose.animation.core.tween(800, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                record()
                count.animateTo(score.toFloat(), androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.FastOutSlowInEasing))
            } else {
                count.animateTo(score.toFloat(), androidx.compose.animation.core.tween(1100, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                if (newBest) record()
            }
            ticks.cancel()
        }
        pop.snapTo(1f)
        launch { pop.animateTo(0f, androidx.compose.animation.core.tween(450)) }
        if (mine >= 0) {
            mineIn.animateTo(1f, androidx.compose.animation.core.tween(260, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            launch { mineFlash.snapTo(1f); mineFlash.animateTo(0f, androidx.compose.animation.core.tween(500)) }
            rankSlam.animateTo(1f, androidx.compose.animation.core.tween(210, easing = androidx.compose.animation.core.FastOutLinearInEasing))
            Haptics.heavy()
            SoundEngine.playCoin(2)
            launch { rankHit.snapTo(1f); rankHit.animateTo(0f, androidx.compose.animation.core.tween(700, easing = androidx.compose.animation.core.LinearOutSlowInEasing)) }
            if (newBest) champion.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.48f, stiffness = 520f))
        } else kind.animateTo(1f, bounce)
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { }
    ) {
        val wide = maxWidth > maxHeight
        val screenW = maxWidth
        val shake = with(androidx.compose.ui.platform.LocalDensity.current) { 4.dp.toPx() }
        Box(modifier = Modifier.fillMaxSize().graphicsLayer {
            val k = max(impact.value, rankHit.value * 0.7f)
            translationX = sin(k * 43f) * k * shake
            translationY = sin(k * 31f + 1f) * k * shake * 0.7f
            scaleX = 1.03f; scaleY = 1.03f
        }.drawWithCache {
            val w = size.width
            val h = size.height
            val veil = if (wide) Brush.horizontalGradient(0f to HUD_INK.copy(alpha = 0.30f), 0.40f to HUD_INK.copy(alpha = 0.42f),
                    0.56f to HUD_INK.copy(alpha = 0.80f), 1f to HUD_INK.copy(alpha = 0.90f))
                else Brush.verticalGradient(0f to HUD_INK.copy(alpha = 0.20f), 0.20f to HUD_INK.copy(alpha = 0.34f),
                    0.42f to HUD_INK.copy(alpha = 0.74f), 1f to HUD_INK.copy(alpha = 0.90f))
            val corners = Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0x80000000), center = Offset(w / 2f, h / 2f), radius = hypot(w, h) / 2f)
            onDrawBehind {
                val t = clock.floatValue
                val fete = party.value
                val zoom = (if (wide) 1.36f else 1.05f) + 0.10f * (1f - scene.value) + 0.012f * sin(t * 0.27f)
                // le soleil rouge : derrière le titre en portrait, derrière l'en-tête (à gauche) en paysage
                val f = if (wide) drawArtCover(art, zoom, 0.5f, 0.087f, 0.27f, 0.42f) else drawArtCover(art, zoom, 0.5f, 0.087f, 0.5f, 0.105f)
                val sx = f.x(0.5f)
                val sy = f.y(0.087f)
                val sr = f.w * 0.26f
                with(ShmupFx) {
                    drawSunRays(t, sx, sy, sr * 3.4f, if (fete > 0.5f) Color(0xFFFFC24A) else Color(0xFFFF6A3C), 0.14f + 0.04f * sin(t * 1.1f) + 0.20f * fete, 14, 3f)
                    drawGlow(sx, sy, sr * (1.5f + 0.06f * sin(t * 1.7f)), 0.20f + 0.20f * fete)
                }
                drawRect(veil)
                with(ShmupFx) {
                    drawRisingSparks(t, Color(0xFFFFD9A0), 0.9f)
                    drawFireworks(t, 6, h * 0.03f, h * 0.52f, fete)
                    drawConfetti(t, fete)
                }
                drawVictoryPass(shipImg, fly.value, t, min(w, h) * 0.26f)
                with(ShmupFx) { drawScanlines(t, 0.12f) }
                drawRect(corners)
                val k = flash.value
                if (k > 0.004f) drawRect(Color(0xFFFFE9A0).copy(alpha = (0.75f * k * k).coerceIn(0f, 1f)))
                val r = 1f - scene.value
                if (r > 0.004f) drawRect(HUD_INK.copy(alpha = (r * r).coerceIn(0f, 1f)))
            }
        }) {}
        val header: @Composable (androidx.compose.ui.unit.Dp) -> Unit = { width ->
            ImpactTitle("HI-SCORES", width, if (wide) 36f else 44f, { slam.value }, { impact.value }, clock,
                top = Color.White, bottom = Color(0xFFFFC21A), glow = Color(0xFFFF7A1E), glowGain = 0.6f)
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.riseIn({ heroIn.value }, from = 16.dp)) {
                if (subtitle != null) {
                    Spacer(Modifier.height(if (wide) 4.dp else 8.dp))
                    ModeChip(subtitle)
                }
                if (extra != null) {
                    Spacer(Modifier.height(4.dp))
                    HudText(extra, dpText(min(if (wide) 14f else 16f, (width.value - 12f) / (extra.length * 0.62f))), Color(0xFFFFF7B0), Color(0xFFFFB02E))
                }
                if (scored) {
                    Spacer(Modifier.height(if (wide) 6.dp else 12.dp))
                    RuledLabel(stringResource(R.string.shmup_your_score), Color(0xFFB9ECFF), 12f)
                    val heroSize = min(if (wide) 40f else 50f, (width.value - 16f) / (7f * 0.66f))
                    Box(modifier = Modifier.graphicsLayer { val s = 1f + 0.12f * pop.value; scaleX = s; scaleY = s }) {
                        // (le dernier chiffre affiché est exactement le score, jamais un arrondi du comptage)
                        ScoreDigits(if (count.value >= score) score else count.value.toInt(), heroSize,
                            if (gilded) Color(0xFFFFFBD6) else Color.White, if (gilded) Color(0xFFFFB81A) else Color(0xFF8FE3FF), big = true)
                    }
                    Spacer(Modifier.height(if (wide) 2.dp else 6.dp))
                }
                // sous le score : la plaque du rang, ou un mot gentil quand la partie n'entre pas au tableau
                Box(contentAlignment = Alignment.Center, modifier = Modifier.height(if (wide) 38.dp else 46.dp)) {
                    if (mine >= 0) RankBadge(mine + 1, if (wide) 21f else 25f, { rankSlam.value }, { rankHit.value }, clock)
                    else {
                        val words = stringResource(R.string.shmup_nice_try)
                        HudText(words, dpText(min(if (wide) 17f else 20f, (width.value - 12f) / (words.length * 0.60f))), Color.White, Color(0xFFFFB9C8),
                            modifier = Modifier.graphicsLayer { val c = kind.value; alpha = c.coerceIn(0f, 1f); scaleX = 0.6f + 0.4f * c; scaleY = 0.6f + 0.4f * c })
                    }
                }
                if (newBest) {
                    Spacer(Modifier.height(if (wide) 2.dp else 5.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.graphicsLayer {
                            val c = champion.value
                            alpha = c.coerceIn(0f, 1f); scaleX = 0.5f + 0.5f * c; scaleY = 0.5f + 0.5f * c
                        }
                    ) {
                        for (side in 0..1) {
                            if (side == 1) HudText(stringResource(R.string.champion), dpText(if (wide) 18f else 22f),
                                Color(0xFFFFF7B0), Color(0xFFFFB02E), modifier = Modifier.padding(horizontal = 9.dp))
                            Canvas(modifier = Modifier.size(if (wide) 16.dp else 20.dp)) {
                                // les deux étoiles scintillent en alternance
                                val k = 0.86f + 0.14f * sin(clock.floatValue * 4.2f + side * PI.toFloat())
                                val star = starPath(center, size.minDimension / 2f * k)
                                drawPath(star, HUD_INK, style = Stroke(size.minDimension * 0.16f, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                                drawPath(star, Brush.verticalGradient(listOf(Color(0xFFFFF7B0), Color(0xFFFFB02E))))
                            }
                        }
                    }
                }
            }
        }
        val buttons: @Composable () -> Unit = {
            Row(
                modifier = Modifier.fillMaxWidth().riseIn({ buttonsIn.value }),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                ArcadeButton(stringResource(R.string.shmup_menu), primary = false, icon = ArcIcon.MENU, clock = clock,
                    modifier = Modifier.weight(0.7f), enabled = { buttonsIn.value > 0.6f }, onClick = onBack)
                ArcadeButton(stringResource(R.string.shmup_replay), primary = true, icon = ArcIcon.REPLAY, clock = clock,
                    modifier = Modifier.weight(1.45f), enabled = { buttonsIn.value > 0.6f }, onClick = onReplay)
            }
        }
        val safe = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        if (wide) {
            Row(modifier = safe.padding(horizontal = 26.dp, vertical = 12.dp)) {
                val colW = ((screenW - 52.dp - 22.dp) * 0.47f).coerceAtMost(400.dp)
                Column(modifier = Modifier.width(colW).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    header(colW)
                    Spacer(Modifier.weight(1f))
                    buttons()
                }
                Spacer(Modifier.width(22.dp))
                ScoreTable(scores, mine, clock, { tableIn.value }, { mineIn.value }, { mineFlash.value }, Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            val colW = (screenW - 32.dp).coerceAtMost(440.dp)
            Column(modifier = safe.padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(modifier = Modifier.width(colW).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    header(colW)
                    Spacer(Modifier.height(8.dp))
                    ScoreTable(scores, mine, clock, { tableIn.value }, { mineIn.value }, { mineFlash.value }, Modifier.weight(1f).fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                    buttons()
                }
            }
        }
    }
}

/**
 * Démo « attract mode » : une partie se joue toute seule en fond (vaisseau invincible auto-piloté
 * qui esquive et tire, vagues qui déferlent). Son coupé le temps de la démo.
 */
@Composable
private fun AttractDemo(sprites: ShSprites, logo: ImageBitmap?,
                        forcedShip: ShShip? = null, forcedLevel: Int? = null,
                        initPower: Int = 4, muteAudio: Boolean = true, shipYFrac: Float = 0.80f) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val demoLevel = remember(forcedLevel) { forcedLevel ?: (1..LAST_LEVEL).random() }
    val demoShip = remember(forcedShip) { forcedShip ?: ShShip.values().filter { it != ShShip.BRAINROT }.random() }
    val game = remember(size, demoShip, demoLevel) {
        if (size == IntSize.Zero) null
        else ShmupGame(size.width.toFloat(), size.height.toFloat(), ShMode.EASY, demoShip,
            level = demoLevel, initPower = initPower)
    }
    var tick by remember { mutableIntStateOf(0) }
    if (muteAudio) DisposableEffect(Unit) {        // coupe les SFX pendant la démo
        SoundEngine.muted = true
        onDispose { SoundEngine.muted = false }
    }
    LaunchedEffect(game) {
        if (game == null) return@LaunchedEffect
        var last = 0L; var t = 0f; var waveCd = 0.4f; var powCd = 5f
        while (true) withFrameNanos { now ->
            if (shmupAppPaused) { last = 0L; return@withFrameNanos }   // app en arrière-plan : la démo se fige aussi
            if (last != 0L) {
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                t += dt
                val w = game.w; val h = game.h
                // Invincible SANS clignotement : on garde invuln à 0 (le vaisseau reste DESSINÉ) et on
                // efface les balles trop proches (bouclier) pour que la démo ne meure jamais.
                game.invuln = 0f
                game.eBullets.removeAll { hypot(it.x - game.px, it.y - game.py) < game.u * 20f }
                // autopilote : balaie horizontalement + esquive la balle la plus proche
                var tx = w * 0.5f + sin(t * 0.9f) * w * 0.30f + sin(t * 2.3f) * w * 0.07f
                for (b in game.eBullets) {
                    val dx = game.px - b.x; val dy = b.y - game.py
                    if (dy > -h * 0.05f && dy < h * 0.20f && abs(dx) < w * 0.14f)
                        tx += if (dx >= 0f) w * 5f * dt else -w * 5f * dt
                }
                val ty = h * shipYFrac
                val nx = (game.px + (tx - game.px) * min(1f, dt * 6f)).coerceIn(w * 0.08f, w * 0.92f)
                game.movePlayer(nx - game.px, ty - game.py)
                // même boucle que le jeu : l'ambiance (particules, textes, étoiles, hit-stop) vieillit aussi,
                // sinon explosions et « +100 » s'empilent à l'infini dans la fenêtre de démo
                game.updateAmbient(dt)
                if (game.hitStop > 0f) game.hitStop = max(0f, game.hitStop - dt) else game.update(dt)
                if (game.gameOver) game.gameOver = false
                waveCd -= dt
                if (waveCd <= 0f && game.enemies.size < 22) {
                    waveCd = 1.5f + (0..6).random() * 0.1f
                    val k = if ((0..1).random() == 0) Kind.DRONE else Kind.INTERCEPTOR
                    game.spawnSwarm(k, 8 + (0..8).random())
                }
                powCd -= dt
                if (powCd <= 0f) { powCd = 7f; game.dropPowerUp() }
                tick++
            }
            last = now
        }
    }
    Box(Modifier.fillMaxSize().onSizeChanged { size = it }) {
        if (game != null) {
            Canvas(Modifier.fillMaxSize()) {
                @Suppress("UNUSED_EXPRESSION") tick
                drawGame(game, ShPhase.PLAYING, logo, sprites)
            }
        }
    }
}

@Composable
private fun ModeSmallButton(label: String, color: Color, onClick: () -> Unit) {
    // Bouton PIXEL ART : coins carrés, biseau (reflet haut/gauche + ombre bas/droite),
    // cadre sombre épais. Petit enfoncement au clic.
    val scope = rememberCoroutineScope()
    val press = remember { androidx.compose.animation.core.Animatable(0f) }
    Box(
        modifier = Modifier
            .background(Color(0xFF0A0912))                        // cadre sombre (pixel)
            .padding(3.dp)
            .background(color.darken(0.45f))                     // ombre bas/droite
            .padding(start = 0.dp, top = 0.dp, end = 3.dp, bottom = 3.dp)
            .background(color.lighten(0.30f))                    // reflet haut/gauche
            .padding(start = 3.dp, top = 3.dp, end = 0.dp, bottom = 0.dp)
            .background(color)                                   // face
            .clickableNoRipple {
                onClick()
                scope.launch { press.snapTo(1f); press.animateTo(0f,
                    androidx.compose.animation.core.tween(120)) }
            }
            .padding(horizontal = 22.dp, vertical = 12.dp)
            .offset(y = (press.value * 2f).dp)
    ) {
        Text(label, color = Color(0xFF07060F), fontFamily = PixelHud,
            fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
    }
}

/**
 * Écran logo « un jeu GoodBrainRot » (après l'image de fin) : la mascotte rebondit en scène devant des
 * rayons qui tournent, puis un grand bouton mène aux scores (un toucher n'importe où aussi).
 */
@Composable
private fun OutroLogoScreen(onDone: () -> Unit) {
    val clock = rememberFxClock()
    val mascotIn = rememberEntrance(150, bounce = true)
    val textIn = rememberEntrance(520)
    val buttonIn = rememberEntrance(900, bounce = true)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { if (buttonIn.value > 0.6f) onDone() }
            .drawBehind {
                val t = clock.floatValue
                val c = Offset(size.width / 2f, size.height * 0.40f)
                with(ShmupFx) {
                    drawSunRays(t, c.x, c.y, hypot(size.width, size.height) * 0.62f, Color(0xFFFF7AB0), (0.20f + 0.05f * sin(t * 1.3f)) * mascotIn.value.coerceIn(0f, 1f), 16, 6f)
                    drawGlow(c.x, c.y, size.minDimension * 0.55f, 0.30f * mascotIn.value.coerceIn(0f, 1f))
                    drawRisingSparks(t, Color(0xFFFFD0E4), 0.8f, 18)
                    drawScanlines(t, 0.08f)
                }
            }
    ) {
        val side = min(maxWidth.value * 0.50f, maxHeight.value * 0.40f)
        val boxW = maxWidth
        val boxH = maxHeight
        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(1f))
            Image(
                painter = painterResource(R.drawable.cs_mascot),
                contentDescription = null,
                modifier = Modifier.size(side.dp).graphicsLayer {
                    val p = mascotIn.value
                    alpha = (p * 2f).coerceIn(0f, 1f)
                    val s = (0.3f + 0.7f * p) * (1f + 0.02f * sin(clock.floatValue * 2.2f))
                    scaleX = s; scaleY = s
                    rotationZ = (1f - p) * -18f + 2.5f * sin(clock.floatValue * 1.4f)
                }.clip(RoundedCornerShape(24.dp))
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.riseIn({ textIn.value }, from = 16.dp)) {
                Text(stringResource(R.string.shmup_a_game_by), color = Color(0xFFCDBFDB), fontFamily = PixelHud, fontSize = dpText(15f),
                    modifier = Modifier.padding(top = 14.dp))
                HudText("GOODBRAINROT", dpText(min(28f, (boxW.value - 60f) / (12f * 0.74f))), Color.White, Color(0xFFF48FB8), spacing = dpText(2f))
            }
            Spacer(Modifier.weight(1f))
            ArcadeButton(stringResource(R.string.shmup_continue), primary = true, icon = ArcIcon.NEXT, clock = clock,
                modifier = Modifier.width(300.dp.coerceAtMost(boxW - 40.dp)).riseIn({ buttonIn.value }), enabled = { buttonIn.value > 0.6f }, onClick = onDone)
            Spacer(Modifier.height(if (boxH < 420.dp) 12.dp else 26.dp))
        }
    }
}

/**
 * Fin du jeu (tous les niveaux terminés, ou le vrai boss final battu) : l'illustration de victoire occupe
 * tout l'écran sous des rayons de soleil qui tournent, des feux d'artifice et des confettis ; le titre
 * s'écrase, le vaisseau du joueur parade, le score défile jusqu'à sa valeur et le bouton arrive.
 * En paysage : l'illustration à gauche, le texte à droite.
 */
@Composable
private fun CongratsOverlay(score: Int, scored: Boolean, shipImg: ImageBitmap, trueEnd: Boolean, onContinue: () -> Unit) {
    val art = shArtNow(shArt(R.drawable.cs_victory))
    // version floutée (fond du paysage) : réduite par paliers jusqu'à quelques pixels, puis étirée au dessin
    val blurred = remember(art) {
        var b = art.asAndroidBitmap()
        for (k in 0 until 3) b = android.graphics.Bitmap.createScaledBitmap(b, max(1, b.width / 4), max(1, b.height / 4), true)
        b.asImageBitmap()
    }
    val clock = rememberFxClock()
    val scene = rememberEntrance(0, 1100)
    val slam = remember { androidx.compose.animation.core.Animatable(0f) }
    val impact = remember { androidx.compose.animation.core.Animatable(0f) }
    val roll = remember { androidx.compose.animation.core.Animatable(0f) }      // tonneau du vaisseau à l'impact
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(520)
        slam.animateTo(1f, androidx.compose.animation.core.tween(220, easing = androidx.compose.animation.core.FastOutLinearInEasing))
        Haptics.heavy()
        launch { roll.snapTo(1f); roll.animateTo(0f, androidx.compose.animation.core.tween(800, easing = androidx.compose.animation.core.LinearEasing)) }
        impact.snapTo(1f)
        impact.animateTo(0f, androidx.compose.animation.core.tween(750, easing = androidx.compose.animation.core.LinearOutSlowInEasing))
    }
    val subIn = rememberEntrance(980)
    val heroIn = rememberEntrance(1300)
    val buttonIn = rememberEntrance(2100, bounce = true)
    val count = remember { androidx.compose.animation.core.Animatable(0f) }
    val pop = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(score, scored) {
        if (!scored || score <= 0) return@LaunchedEffect
        kotlinx.coroutines.delay(1450)
        val ticks = launch { while (true) { SoundEngine.playTick(); kotlinx.coroutines.delay(85) } }
        count.animateTo(score.toFloat(), androidx.compose.animation.core.tween(1300, easing = androidx.compose.animation.core.FastOutSlowInEasing))
        ticks.cancel()
        SoundEngine.playCoin(3)
        pop.snapTo(1f)
        pop.animateTo(0f, androidx.compose.animation.core.tween(450))
    }
    androidx.compose.foundation.layout.BoxWithConstraints(
        // (le fond capte les touchers : rien ne traverse vers le jeu resté dessous)
        modifier = Modifier.fillMaxSize().background(HUD_INK).clickableNoRipple { }
    ) {
        val wide = maxWidth > maxHeight
        val screenH = maxHeight
        val screenW = maxWidth
        val shake = with(androidx.compose.ui.platform.LocalDensity.current) { 5.dp.toPx() }
        Box(modifier = Modifier.fillMaxSize().graphicsLayer {
            val k = impact.value
            translationX = sin(k * 43f) * k * shake
            translationY = sin(k * 31f + 1f) * k * shake * 0.7f
            scaleX = 1.035f; scaleY = 1.035f
        }.drawWithCache {
            val w = size.width
            val h = size.height
            val top = Brush.verticalGradient(0f to HUD_INK.copy(alpha = 0.72f), 0.6f to HUD_INK.copy(alpha = 0.30f), 1f to Color.Transparent, startY = 0f, endY = h * 0.30f)
            val bottom = Brush.verticalGradient(0f to Color.Transparent, 0.40f to HUD_INK.copy(alpha = 0.60f), 0.75f to HUD_INK.copy(alpha = 0.90f), 1f to HUD_INK,
                startY = h * 0.56f, endY = h)
            val right = Brush.horizontalGradient(0f to Color.Transparent, 0.45f to HUD_INK.copy(alpha = 0.66f), 1f to HUD_INK.copy(alpha = 0.88f), startX = w * 0.44f, endX = w * 0.80f)
            val fade = Brush.horizontalGradient(0f to Color.Transparent, 0.20f to Color.Black, 0.80f to Color.Black, 1f to Color.Transparent, startX = 0f, endX = 1f)
            val corners = Brush.radialGradient(0.55f to Color.Transparent, 1f to Color(0x66000000), center = Offset(w / 2f, h / 2f), radius = hypot(w, h) / 2f)
            val layerPaint = androidx.compose.ui.graphics.Paint()
            onDrawBehind {
                val t = clock.floatValue
                val settle = scene.value
                val zoom = 1.05f + 0.14f * (1f - settle) + 0.014f * sin(t * 0.29f)
                // le soleil de l'illustration, d'où partent les rayons
                var sx = w * 0.5f
                var sy = h * 0.10f
                var unit = w
                if (wide) {
                    // paysage : l'illustration (verticale) entière et nette à gauche, sur la même image floutée
                    drawArtCover(blurred, 1.1f, 0.5f, 0.4f, 0.30f, 0.5f)
                    drawRect(HUD_INK.copy(alpha = 0.40f))
                    val s = h / (art.height * 0.62f) * (zoom / 1.05f)
                    val iw = art.width * s
                    val ih = art.height * s
                    val left = w * 0.27f - iw * 0.5f
                    val topY = (h * 0.5f - 0.36f * ih).coerceIn(h - ih, 0f)
                    drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(left, 0f, left + iw, h), layerPaint)
                    translate(left, topY) {
                        scale(s, s, pivot = Offset.Zero) {
                            drawImage(art, IntOffset.Zero, IntSize(art.width, art.height), IntOffset.Zero, IntSize(art.width, art.height),
                                filterQuality = FilterQuality.Medium)
                        }
                    }
                    translate(left, 0f) { scale(iw, 1f, pivot = Offset.Zero) { drawRect(fade, Offset.Zero, Size(1f, h), blendMode = BlendMode.DstIn) } }
                    drawContext.canvas.restore()
                    sx = left + iw * 0.5f; sy = topY + ih * 0.10f; unit = iw
                } else {
                    val f = drawArtCover(art, zoom, 0.5f, 0.42f, 0.5f, 0.42f, driftX = sin(t * 0.21f) * w * 0.004f)
                    sx = f.x(0.5f); sy = f.y(0.10f); unit = f.w
                }
                with(ShmupFx) {
                    drawSunRays(t, sx, sy, unit * 2.3f, Color(0xFFFFE9A0), (0.16f + 0.05f * sin(t * 1.2f)) * settle, 16, 5f)
                    drawGlow(sx, sy, unit * (0.62f + 0.03f * sin(t * 1.9f)), 0.30f * settle)
                }
                if (wide) drawRect(right, Offset(w * 0.44f, 0f), Size(w * 0.56f, h))
                else {
                    drawRect(top, Offset.Zero, Size(w, h * 0.30f))
                    drawRect(bottom, Offset(0f, h * 0.56f), Size(w, h * 0.44f))
                }
                with(ShmupFx) {
                    drawFireworks(t, if (trueEnd) 8 else 6, h * 0.02f, h * (if (wide) 0.55f else 0.36f), settle)
                    drawConfetti(t, settle, if (trueEnd) 70 else 46)
                    drawScanlines(t, 0.07f)
                }
                drawRect(corners)
                // révélation : on sort de l'éclat de la victoire
                val k = 1f - settle
                if (k > 0.004f) drawRect(Color(0xFFFFF6D8).copy(alpha = (0.90f * k * k).coerceIn(0f, 1f)))
            }
        }) {}
        val colW = if (wide) 320.dp else (screenW - 36.dp).coerceAtMost(420.dp)
        val titleText = if (trueEnd) "TRUE END" else stringResource(R.string.shmup_congrats)
        val title: @Composable () -> Unit = {
            ImpactTitle(titleText, colW, if (wide) 40f else 50f, { slam.value }, { impact.value }, clock,
                top = Color.White, bottom = Color(0xFFFFC21A), glow = Color(0xFFFFB02E), glowGain = 1.1f)
            androidx.compose.foundation.text.BasicText(
                text = if (trueEnd) stringResource(R.string.shmup_true_end_sub) else stringResource(R.string.shmup_all_cleared),
                maxLines = 2, modifier = Modifier.width(colW).padding(top = 4.dp).riseIn({ subIn.value }, from = 14.dp),
                style = androidx.compose.ui.text.TextStyle(color = CYAN_HOT, fontFamily = PixelHud, fontSize = dpText(if (wide) 13f else 15f),
                    letterSpacing = dpText(1.2f), textAlign = TextAlign.Center,
                    shadow = androidx.compose.ui.graphics.Shadow(Color(0xF2000000), Offset(0f, 2f), 6f)))
        }
        val bottomBlock: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.riseIn({ heroIn.value }, from = 18.dp)) {
                if (scored) {
                    RuledLabel("SCORE", Color(0xFFFFF3A0), 12f)
                    val heroSize = min(if (wide) 38f else 46f, (colW.value - 16f) / (7f * 0.66f))
                    Box(modifier = Modifier.graphicsLayer { val s = 1f + 0.12f * pop.value; scaleX = s; scaleY = s }) {
                        ScoreDigits(if (count.value >= score) score else count.value.toInt(), heroSize, Color(0xFFFFFBD6), Color(0xFFFFB81A), big = true)
                    }
                }
                androidx.compose.foundation.text.BasicText(
                    text = stringResource(R.string.shmup_thanks), maxLines = 2,
                    modifier = Modifier.width(colW).padding(top = 4.dp),
                    style = androidx.compose.ui.text.TextStyle(color = Color(0xFFF1E6FF), fontFamily = PixelHud, fontSize = dpText(13f),
                        textAlign = TextAlign.Center, shadow = androidx.compose.ui.graphics.Shadow(Color(0xF2000000), Offset(0f, 2f), 6f)))
            }
            Spacer(Modifier.height(if (wide) 10.dp else 16.dp))
            ArcadeButton(stringResource(R.string.shmup_continue), primary = true, icon = ArcIcon.NEXT, clock = clock,
                modifier = Modifier.width(colW.coerceAtMost(330.dp)).riseIn({ buttonIn.value }), enabled = { buttonIn.value > 0.6f }, onClick = onContinue)
        }
        val safe = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
        if (wide) {
            Row(modifier = safe.padding(end = 30.dp), horizontalArrangement = Arrangement.End) {
                Column(
                    modifier = Modifier.width(colW).fillMaxHeight(),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    title()
                    Spacer(Modifier.height(12.dp))
                    bottomBlock()
                }
            }
        } else {
            Column(modifier = safe.padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(screenH * 0.05f))
                title()
                // le vaisseau du joueur parade dans la place laissée libre, devant l'illustration
                Canvas(modifier = Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = (scene.value * 1.5f).coerceIn(0f, 1f) }) {
                    val px = min(size.height * 0.5f, 104.dp.toPx())
                    if (px > 30.dp.toPx()) drawParadeShip(shipImg, clock.floatValue, roll.value, px)
                }
                bottomBlock()
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
