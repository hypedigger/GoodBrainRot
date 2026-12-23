package com.goodbrainrot.app.ui.shmup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

// Crimson Sky : dessin d'une image de la partie (décor, effets, tirs, vaisseau).

internal fun DrawScope.drawGame(g: ShmupGame, phase: ShPhase, logo: ImageBitmap?, spr: ShSprites) {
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

private fun DrawScope.drawFlame(x: Float, y: Float, u: Float) {
    val flick = Random.nextFloat() * u * 2f
    // panache lissé (dégradé jaune -> orange -> transparent)
    drawCircle(Color(0x66FF8A3D), radius = u * 2f, center = Offset(x, y + u * 4.5f + flick))
    drawCircle(Color(0xEEFFE94A), radius = u * 1.1f, center = Offset(x, y + u * 4f))
    drawCircle(Color.White.copy(alpha = 0.8f), radius = u * 0.5f, center = Offset(x, y + u * 3.6f))
}

private const val PROJ_SKULL = 18   // cs_proj_19 = crâne rouge (anneau de rage)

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
