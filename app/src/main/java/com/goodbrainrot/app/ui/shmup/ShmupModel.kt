package com.goodbrainrot.app.ui.shmup

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.goodbrainrot.app.R
import kotlin.random.Random

// Crimson Sky : le modèle (phases, modes, vaisseaux, ennemis, balles, pièces) et les réglages du jeu.

internal const val SHMUP_KEY = "shmup"
// Tableau des scores propre au mode DIFFICILE (la clé « shmup » reste celle du mode NORMAL : les scores existants restent lisibles).
internal const val SHMUP_HARD_KEY = "shmup_hard"

// App en arrière-plan (ON_PAUSE) : simulation, directeur et minuteries du jeu sont gelés jusqu'au retour (voir ShmupScreen).
@Volatile internal var shmupAppPaused = false

/** Attente du jeu, GELÉE tant que l'app est en arrière-plan : le temps passé hors de l'app ne compte pas. */
internal suspend fun shDelay(ms: Long) {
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
internal const val MAX_PARTICLES = 1500
internal const val MAX_SPARKS = 300
internal const val MAX_BLASTS = 200
internal const val MAX_BOOMS = 48
internal const val MAX_TEXTS = 160
// Cadence de référence (60 images/s) des effets autrefois appliqués « une fois par frame ».
internal const val FRAME_TICK = 1f / 60f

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
internal const val SH_EBULLET_MAX = 0.62f
// Pas de tir visé à bout portant : sous cette distance (en h) l'ennemi ne tire pas (réaction impossible).
internal const val SH_AIM_MIN_DIST = 0.25f
// Télégraphe d'un tir visé de la piétaille : l'anneau de charge se resserre pendant ce délai avant le départ du tir.
internal const val SH_AIM_TELEGRAPH = 0.25f

internal enum class ShPhase { CINEMA, MODE, SHIP, INTRO, PLAYING, LEVEL_CLEAR, BOSS_DYING, SHIP_EXIT, STAGE_RESULT, CONGRATS, DEATH, GAME_OVER, NAME_ENTRY, SCORES }

internal const val LAST_LEVEL = 5   // niveaux visibles ; le 6 est caché (run sans dégât)

internal enum class ShMode(val label: String, val lives: Int, val bulletSpeed: Float,
                          val fireRate: Float, val hpMul: Float, val scored: Boolean) {
    // (label = identifiant interne, jamais affiché : les libellés visibles viennent de strings_shmup.xml)
    EASY("EASY", 99, 0.30f, 0.55f, 0.8f, false),
    NORMAL("NORMAL", 3, 0.44f, 1.0f, 1.0f, true),
    HARD("HARD", 3, 0.60f, 1.55f, 1.4f, true),
    SCORE("SCORE ATTACK", 3, 0.44f, 1.0f, 1.0f, true),  // 2 minutes chrono, vagues continues, pas de boss de fin
    BOSSRUSH("BOSS RUSH", 3, 0.44f, 1.0f, 1.0f, true)   // les 6 boss d'affilée, chrono total
}
internal const val RUSH_BOSSES = 6
internal const val SCORE_ATTACK_S = 120f

/** Les archétypes de vaisseau. BRAINROT = le logo de l'app (tir guidé mais faible). */
internal enum class ShShip(val labelRes: Int, val subRes: Int, val accent: Color) {
    // nom + description : ressources (strings_shmup.xml), traduites dans les 5 langues
    VULCAN(R.string.shmup_ship_vulcan, R.string.shmup_ship_vulcan_sub, CRIM),
    SPREAD(R.string.shmup_ship_spread, R.string.shmup_ship_spread_sub, GREEN),
    LASER(R.string.shmup_ship_laser, R.string.shmup_ship_laser_sub, CYAN),
    BEE(R.string.shmup_ship_bee, R.string.shmup_ship_bee_sub, GOLD),
    BRAINROT(R.string.shmup_ship_brainrot, R.string.shmup_ship_brainrot_sub, Color(0xFFF4AFC9))
}

internal enum class Kind { DRONE, INTERCEPTOR, MINIBOSS, BOSS }

internal class Bullet(var x: Float, var y: Float, var vx: Float, var vy: Float,
                     val r: Float, val friendly: Boolean, val color: Color, val dmg: Int = 1,
                     val homing: Boolean = false, val pierce: Boolean = false, val dart: Boolean = false,
                     val fang: Boolean = false,    // fang = projectile en "dent de serpent" (boss 2)
                     val vortex: Boolean = false)  // vortex = projectile "trou noir/tourbillon" (gros, lent)
{
    var pierceCd = 0f   // tir perçant : délai avant de pouvoir refrapper (dégâts cadencés, pas « par frame »)
}

internal class Enemy(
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
internal class ShSquad(val total: Int) { var killed = 0; var escaped = false }

/**
 * Trajectoire d'escadron : points de passage normalisés (x de 0 à 1 sur la largeur de l'écran, y de 0 à 1 sur la
 * hauteur ; hors de 0..1 = hors champ). [dur] secondes de vol, [shotAt] avancement où les tireurs font feu.
 */
internal class ShPath(val dur: Float, val shotAt: Float, vararg val p: Float)
internal const val P_SWOOP = 0; internal const val P_SNAKE = 1; internal const val P_LOOP = 2; internal const val P_SIDE = 3
internal const val P_PINCER = 4; internal const val P_CROSS = 5; internal const val P_CIRCLE = 6

internal val SH_PATHS = listOf(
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
internal fun miniBossTintOf(v: Int): Color = MINIBOSS_TINT[v % MINIBOSS_TINT.size]
internal fun miniBossBulletOf(v: Int): Color = MINIBOSS_BULLET[v % MINIBOSS_BULLET.size]

internal class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float,
                       var life: Float, val maxLife: Float, val color: Color, val size: Float)

/** Éclat d'impact (étoile blanche brève au point de contact balle/ennemi). */
internal class HitSpark(var x: Float, var y: Float, var life: Float = 0.14f)

/** Onde de choc / anneau de feu d'une explosion (grandit + s'estompe). */
internal class Blast(var x: Float, var y: Float, val maxR: Float, val color: Color,
                    val dur: Float, var age: Float = 0f, val thick: Float = 1f)

internal class FloatText(var x: Float, var y: Float, val text: String, var life: Float, val color: Color,
                        val powerup: Boolean = false,  // powerup = affiché via le sprite « POWER UP »
                        val coin: Boolean = false)     // coin = montant $ affiché via la police IA (glyphes)

internal class PowerUp(var x: Float, var y: Float, var vy: Float) {
    var vx = 0f          // le tourbillon (blackhole) rebondit -> a une vitesse horizontale
    var magnet = false; var mega = false
    var giant = false      // item géant (×3 + invincible + rayons)
    var blackhole = false  // item trou noir (aspire tout + points)
}

// Obstacle destructible qui descend et bloque le passage (mur / bâtiment).
internal enum class ObKind { WALL, BUILDING }

internal class Obstacle(var x: Float, var y: Float, val halfW: Float, val halfH: Float,
                       var hp: Int, val maxHp: Int, val kind: ObKind) {
    var hitFlash = 0f
    var spriteImg: ImageBitmap? = null   // sprite destructible IA (rôle « bloc »), sinon briques procédurales
}

internal class Coin(var x: Float, var y: Float, var vy: Float, var vx: Float, val value: Int, var t: Float = 0f) {
    var magnet = false   // aspirée vers le vaisseau (effet bombe)
    val forOption = Random.nextFloat() < 0.5f   // ~moitié des pièces ramassables par les ailiers
}

// Trésors : pièce d'argent 1 / pièce d'or 5 / rubis 10 / saphir 20 / lingot d'or 50 / diamant 100
internal fun randomCoinValue(): Int {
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

internal fun coinColor(v: Int): Color = when (v) {
    1 -> Color(0xFFCBD2DE)      // pièce d'argent
    5 -> GOLD                   // pièce d'or
    10 -> Color(0xFFFF3B5C)     // rubis
    20 -> Color(0xFF3B7CFF)     // saphir
    50 -> Color(0xFFFFD24A)     // lingot d'or
    else -> Color(0xFF7BE6FF)   // diamant
}
internal fun coinTier(v: Int): Int = when (v) { 1 -> 0; 5 -> 1; 10 -> 1; 20 -> 2; 50 -> 2; else -> 3 }

internal class Star(var x: Float, var y: Float, val z: Float, val size: Float)
