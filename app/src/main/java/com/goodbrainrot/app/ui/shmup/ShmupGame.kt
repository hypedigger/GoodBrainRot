package com.goodbrainrot.app.ui.shmup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.SoundEngine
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

// Crimson Sky : le moteur (vaisseau, tirs, collisions, objets, explosions). Voir aussi ShmupEnemies.kt et ShmupBosses.kt.

internal class ShmupGame(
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
    fun tagEnemy(e: Enemy) { if (enemySprites.isNotEmpty()) e.spriteImg = enemySprites.random() }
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
    fun eHp(base: Int): Int = max(1, (base * diffHp).toInt()) * gruntHpMul
    // Fraction des ennemis d'un essaim qui tirent (le reste ne fait que descendre) → moins de balles.
    val swarmShootFrac: Float get() = when (mode) { ShMode.EASY -> 0.16f; ShMode.NORMAL, ShMode.SCORE -> 0.24f; else -> 0.38f }
    // Délai avant qu'un ennemi commence à tirer après son apparition (laisse le temps d'attaquer).
    val fireGrace = 1.8f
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
    fun visibleFrac(e: Enemy): Float {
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
    fun spawnFireball(x: Float, y: Float, count: Int, spread: Float) {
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

    // -----------------------------------------------------------------------
    // ESCADRONS : files d'ennemis sur trajectoire, formations, canonnières
    // -----------------------------------------------------------------------
    val squads = HashMap<Int, ShSquad>()
    var squadSeq = 0
    val tmpPos = FloatArray(2)

    /** Lâche un power-up qui descend depuis le haut (distribution pilotée par le directeur). */
    fun dropPowerUp() {
        val x = u * 9f + Random.nextFloat() * (w - u * 18f)
        powerups.add(PowerUp(x, -u * 4f, h * 0.2f))
    }

    /** Super power-up (après un continue) : met directement au niveau MAX quand ramassé. */
    fun dropMegaPowerUp() {
        powerups.add(PowerUp(w / 2f, -u * 4f, h * 0.16f).also { it.mega = true })
    }
}
