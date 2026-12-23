package com.goodbrainrot.app.ui.shmup

import androidx.compose.ui.graphics.Color
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

// Crimson Sky : mini-boss et boss : apparition, déplacements et motifs de tir.

internal fun ShmupGame.updateMiniBoss(e: Enemy, dt: Float) {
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
internal fun ShmupGame.fireRing(e: Enemy, n: Int, sp: Float, color: Color, spin: Float = 0f) {
    for (i in 0 until n) {
        val a = (i.toFloat() / n) * 2f * Math.PI.toFloat() + spin
        eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.6f, false, color))
    }
}

internal fun ShmupGame.fireSpiral(e: Enemy, arms: Int, sp: Float, color: Color) {
    val base = e.t * 4.5f
    for (k in 0 until arms) {
        val a = base + k * (2f * Math.PI.toFloat() / arms)
        eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.5f, false, color))
    }
}

internal fun ShmupGame.fireAimed(e: Enemy, count: Int, spread: Float, sp: Float, color: Color) {
    val ang = atan2(py - e.y, px - e.x)
    val half = count / 2
    for (k in -half..half) {
        val a = ang + k * spread
        eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.7f, false, color))
    }
}

/** Projectile « trou noir / tourbillon » : gros, lent, visé — un boss et un mid-boss l'utilisent. */
private fun ShmupGame.fireVortex(e: Enemy, sp: Float, color: Color) {
    val ang = atan2(py - e.y, px - e.x)
    eBullets.add(Bullet(e.x, e.y, cos(ang) * sp * 0.55f, sin(ang) * sp * 0.55f,
        u * 4.2f, false, color, dmg = 1, vortex = true))
}

/** Salve de « dents de serpent » (crochets), visée vers le joueur — boss du niveau 2. */
private fun ShmupGame.fireFangs(e: Enemy, count: Int, spread: Float, sp: Float, color: Color) {
    val ang = atan2(py - e.y, px - e.x)
    val half = count / 2
    for (k in -half..half) {
        val a = ang + k * spread
        eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 2.3f, false, color, dmg = 1, fang = true))
    }
}

/** Mur de balles descendant avec un trou à esquiver, aligné sur le joueur. */
private fun ShmupGame.fireWall(e: Enemy, sp: Float, color: Color) {
    val cols = 12
    val gap = ((px / w) * cols).toInt().coerceIn(1, cols - 3)
    for (c in 0 until cols) {
        if (c == gap || c == gap + 1) continue
        val bx = w * (c + 0.5f) / cols
        eBullets.add(Bullet(bx, e.y + u * 4f, 0f, sp * 0.85f, u * 1.6f, false, color))
    }
}

/** Anneau « fleur » : la vitesse ondule autour de l'anneau, les balles dessinent des pétales qui s'ouvrent. */
private fun ShmupGame.fireFlower(e: Enemy, n: Int, petals: Int, sp: Float, color: Color, spin: Float = 0f) {
    for (i in 0 until n) {
        val a = (i.toFloat() / n) * 6.2832f + spin
        val v = sp * (0.72f + 0.28f * cos((a - spin) * petals))
        eBullets.add(Bullet(e.x, e.y, cos(a) * v, sin(a) * v, u * 1.5f, false, color))
    }
}

/** Anneau à PORTE : un secteur vide par où se faufiler. `shift` = 0 : la porte s'ouvre sur le joueur (il suffit de
 *  ne pas paniquer) ; sinon elle est décalée de `shift` radians vers le centre de l'écran : il faut aller la chercher. */
private fun ShmupGame.fireGateRing(e: Enemy, n: Int, sp: Float, color: Color, gate: Float, shift: Float = 0f) {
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
private fun ShmupGame.fireSweep(e: Enemy, count: Int, spread: Float, sp: Float, color: Color, phase: Float, amp: Float) {
    val c = 1.5708f + sin(phase) * amp
    for (k in 0 until count) {
        val a = c + (k - (count - 1) / 2f) * spread
        eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.6f, false, color))
    }
}

/** Double hélice : deux spirales de couleurs différentes qui tournent en sens inverse. */
private fun ShmupGame.fireHelix(e: Enemy, arms: Int, sp: Float, c1: Color, c2: Color) {
    val base = e.atkT * 2.6f
    for (k in 0 until arms) {
        val a = base + k * (6.2832f / arms)
        eBullets.add(Bullet(e.x, e.y, cos(a) * sp, sin(a) * sp, u * 1.5f, false, c1))
        val b = -base + k * (6.2832f / arms) + 3.1416f / arms
        eBullets.add(Bullet(e.x, e.y, cos(b) * sp, sin(b) * sp, u * 1.5f, false, c2))
    }
}

/** Couloirs de pluie : des filets verticaux tombent du haut en laissant des couloirs libres (décalés par `shift`). */
private fun ShmupGame.fireLanes(sp: Float, color: Color, shift: Int) {
    val cols = 6
    for (c in 0 until cols) {
        if ((c + shift) % 3 == 0) continue
        eBullets.add(Bullet(w * (c + 0.5f) / cols, h * 0.10f, 0f, sp * 0.8f, u * 1.5f, false, color))
    }
}

internal fun ShmupGame.updateBoss(e: Enemy, dt: Float) {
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

internal fun ShmupGame.spawnMiniBoss() {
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
internal fun ShmupGame.spawnMiniBossPair() {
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
internal fun ShmupGame.miniBossAlive(): Boolean = enemies.any { it.kind == Kind.MINIBOSS && it.hp > 0 }

internal fun ShmupGame.spawnBoss() {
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
internal fun ShmupGame.spawnTrueLastBoss() {
    val hp = (900 * diffHp * bossHpMul).toInt()
    val e = Enemy(w / 2f, -u * 28f, hp, hp, Kind.BOSS, 30000, u * 18f)
    e.patCd = 2f; e.trueLast = true
    enemies.add(e); boss = e
    bossWarn = 1.3f; bossWarnBoss = true
    Haptics.heavy()
    SoundEngine.playBossWarning()
}
