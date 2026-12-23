package com.goodbrainrot.app.ui.shmup

import androidx.compose.ui.graphics.Color
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

// Crimson Sky : la piétaille (essaims, escadrons, formations, canonnières) : apparition, vol et tirs.

internal fun ShmupGame.updateEnemies(dt: Float) {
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

private fun ShmupGame.maybeFireAimed(e: Enemy, dt: Float, baseCd: Float, count: Int) {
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

// --- spawns (appelés par le directeur) ---
internal fun ShmupGame.spawnLine(kind: Kind, count: Int) {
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
internal fun ShmupGame.spawnSwarm(kind: Kind, count: Int) {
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
internal fun ShmupGame.spawnMixedSwarm(count: Int) {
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
internal fun ShmupGame.spawnArc(kind: Kind, count: Int) {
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
internal fun ShmupGame.gruntCount(): Int = enemies.count { it.kind == Kind.DRONE || it.kind == Kind.INTERCEPTOR }

/** Ennemis LOURDS : peu nombreux, gros, beaucoup de PV, descendent lentement en tirant. */
internal fun ShmupGame.spawnHeavies(count: Int) {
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
internal fun ShmupGame.spawnCannons(count: Int) {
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
internal fun ShmupGame.spawnFromSides(count: Int) {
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

/** Courbe lisse (Catmull-Rom) passant par les points de [p] ; [t] de 0 à 1. */
private fun ShmupGame.pathPos(p: FloatArray, t: Float, out: FloatArray) {
    val n = p.size / 2
    val f = t.coerceIn(0f, 1f) * (n - 1); val i = min(f.toInt(), n - 2); val s = f - i
    val s2 = s * s; val s3 = s2 * s
    for (c in 0..1) {
        val a = p[2 * (i - 1).coerceAtLeast(0) + c]; val b = p[2 * i + c]
        val d = p[2 * (i + 1) + c]; val e = p[2 * (i + 2).coerceAtMost(n - 1) + c]
        out[c] = 0.5f * (2f * b + (d - a) * s + (2f * a - 5f * b + 4f * d - e) * s2 + (3f * b - a - 3f * d + e) * s3)
    }
}

private fun ShmupGame.gruntHp(kind: Kind) = eHp(if (kind == Kind.INTERCEPTOR) 3 else 2)

/** Un tireur sur [every] dans un escadron (moins en Facile, plus en Difficile) ; 0 = personne ne tire. */
private fun ShmupGame.shooterStep(every: Int): Int = if (every <= 0) 0 else when (mode) { ShMode.EASY -> every * 2; ShMode.HARD -> max(1, every - 1); else -> every }

/**
 * Escadron de [count] ennemis en FILE sur la trajectoire [pathId] (voir SH_PATHS), cadrée sur l'écran au moment
 * de l'appel ; [mirror] = symétrie gauche/droite ; [gap] secondes entre deux ennemis ; [shot] motif de tir des
 * tireurs (un sur [every]), annoncé par un anneau lumineux avant de partir.
 */
internal fun ShmupGame.spawnSquad(pathId: Int, count: Int, kind: Kind, mirror: Boolean = false, gap: Float = 0.30f, shot: Int = 0, every: Int = 3, repeatShot: Boolean = false) {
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
internal fun ShmupGame.spawnDivers(count: Int) {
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
internal fun ShmupGame.spawnFormation(count: Int, kind: Kind, shape: Int, shoot: Boolean) {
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
internal fun ShmupGame.spawnGunships(count: Int, variant: Int) {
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
internal fun ShmupGame.flyingCount(): Int = enemies.count { it.path != null || it.gunship }
/** Membres d'une formation encore en place. */
internal fun ShmupGame.formationCount(): Int = enemies.count { it.formation }

private fun ShmupGame.squadEscaped(e: Enemy) { squads[e.squad]?.escaped = true }

/** Escadron entièrement détruit : prime, pluie de pièces, texte. */
internal fun ShmupGame.squadKill(e: Enemy) {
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
private fun ShmupGame.updatePathEnemy(e: Enemy, dt: Float) {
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

private fun ShmupGame.onScreen(e: Enemy) = e.x > camX - u * 2f && e.x < camX + viewW + u * 2f && e.y > u * 2f && e.y < h * 0.68f

private fun ShmupGame.updateShot(e: Enemy, dt: Float) {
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

private fun ShmupGame.fireShot(e: Enemy) {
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
private fun ShmupGame.updateGunship(e: Enemy, dt: Float) {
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

/** Renfort léger pendant un combat de mini-boss (peu nombreux). */
internal fun ShmupGame.spawnEscort(kind: Kind) {
    if (gruntCount() > 6) return
    val hp = gruntHp(kind)
    val x = u * 8f + Random.nextFloat() * (w - u * 16f)
    val e = Enemy(x, -u * 6f, hp, hp, kind, if (kind == Kind.INTERCEPTOR) 150 else 100, u * 3.6f)
    e.baseX = x; e.canShoot = Random.nextFloat() < 0.4f
    tagEnemy(e); enemies.add(e)
}
