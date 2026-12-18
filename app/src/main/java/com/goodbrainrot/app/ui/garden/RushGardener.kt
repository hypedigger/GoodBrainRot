package com.goodbrainrot.app.ui.garden

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// ===========================================================================
// Jardinier Zen — RUSH : l'animation du jardinier en volume.
// Une vingtaine de paramètres de pose (corps, tête, visage, chapeau, mains,
// sécateur), chacun sur un ressort amorti. L'humeur fixe les CIBLES ; les
// ressorts font l'anticipation, le dépassement et le rebond. Mêmes états que
// l'ancien personnage dessiné : repos, regard vers la pousse la plus pressée,
// coup de sécateur, joie, déception, piqûre, panique, bonjour, fête ou bouderie
// de fin. La scène (RushScene) lit ces valeurs pour poser les maillages.
// Unités : la taille du personnage (pieds = 0, sommet du chapeau = 1) ; les
// mains sont en (x vers sa gauche à l'écran = négatif, y négatif = vers le haut),
// comme dans la version dessinée, pour garder les mêmes poses.
// ===========================================================================
internal class RushGardener {
    private companion object { const val CELEB_W = 9.424778f }   // 3π rad/s : une oscillation par saut de fête
    /** Ressort amorti : [x] rejoint [t] avec un peu de rebond (raideur, frottement). */
    class Sp(var x: Float, private val k: Float, private val d: Float) {
        var v = 0f; var t = x
        fun step(dt: Float) { v += (k * (t - x) - d * v) * dt; x += v * dt }
    }

    val bob = Sp(0f, 200f, 14f); val squash = Sp(0f, 260f, 13f); val lean = Sp(0f, 160f, 12f)
    val headTilt = Sp(0f, 180f, 14f); val headX = Sp(0f, 200f, 16f); val headY = Sp(0f, 200f, 16f)
    val lookX = Sp(0f, 170f, 20f); val lookY = Sp(0f, 170f, 20f)
    val eyeOpen = Sp(1f, 420f, 30f); val eyeHappy = Sp(0f, 380f, 32f)
    val browTilt = Sp(0.15f, 300f, 26f); val browUp = Sp(0f, 300f, 24f)
    val smile = Sp(0.45f, 260f, 24f); val mouthOpen = Sp(0f, 340f, 24f); val mouthO = Sp(0f, 300f, 28f)
    val hatUp = Sp(0f, 170f, 9f); val hatTilt = Sp(0f, 150f, 8f)
    val rhx = Sp(0.30f, 240f, 17f); val rhy = Sp(-0.33f, 240f, 17f); val rhz = Sp(0.10f, 240f, 17f)
    val lhx = Sp(-0.27f, 240f, 17f); val lhy = Sp(-0.30f, 240f, 17f); val lhz = Sp(0.08f, 240f, 17f)
    val toolRot = Sp(58f, 220f, 15f); val toolOpen = Sp(0.6f, 520f, 22f)
    val tremble = Sp(0f, 200f, 22f); val sweat = Sp(0f, 120f, 20f); val gloom = Sp(0f, 120f, 20f)
    private val all = arrayOf(bob, squash, lean, headTilt, headX, headY, lookX, lookY, eyeOpen, eyeHappy, browTilt, browUp, smile, mouthOpen, mouthO,
        hatUp, hatTilt, rhx, rhy, rhz, lhx, lhy, lhz, toolRot, toolOpen, tremble, sweat, gloom)

    var time = 0f; private set
    var jumpY = 0f; private set
    private var jumpV = 0f; private var antic = 0f
    var tSnip = 0f; private set
    var tJoy = 0f; private set
    var tSad = 0f; private set
    var tOuch = 0f; private set
    private var tIntro = 2.8f
    var celebrate = false; private set
    var sulk = false; private set
    private var celebCd = 0f
    private var snipX = 0f; private var snipY = 0f; private var snipFromX = 0f
    private var blinkT = 0f; private var nextBlink = 2f
    /**
     * Portrait de l'écran de fin : nombre de pas (à 1/60 s) d'une boucle parfaite. Les petits mouvements lents qui ne
     * retombent pas sur cette période sont alors figés et le clignement devient régulier. 0 = jeu normal.
     */
    var loopSteps = 0
    private var loopStep = 0
    private var fidgetT = 0f; private var nextFidget = 5f
    val blinking: Boolean get() = blinkT > 0f

    // ---- déclencheurs
    /** Une coupe en (sx, sy) écran : le sécateur s'ouvre en grand, claque, rebondit ; le bras part vers la coupe. */
    fun snip(sx: Float, sy: Float) {
        if (celebrate || tOuch > 0.3f) return
        tSnip = 0.30f; snipX = sx; snipY = sy; tSad = min(tSad, 0.12f); tIntro = 0f; fidgetT = 0f
        toolOpen.x = 1.1f; toolOpen.v = -30f
        squash.v -= 1.3f; hatUp.v += 0.6f; headY.v += 0.25f
        val dx = sx - snipFromX
        lean.v += (if (dx >= 0f) 1f else -1f) * 70f
    }
    /** Série de coupes (le multiplicateur monte) ou pousse dorée : petit accroupi d'élan puis saut de joie. */
    fun joy() { if (celebrate) return; tJoy = 0.95f; tSad = 0f; tOuch = 0f; if (antic <= 0f && jumpY <= 0f) antic = 0.09f }
    /** Une pousse est devenue trop longue : il s'affaisse, déçu. */
    fun sad() { if (celebrate) return; tSad = 1.35f; tJoy = 0f; squash.v += 1.2f; hatUp.v -= 0.4f }
    /** Nid d'abeilles coupé : il se protège la tête. */
    fun ouch() { if (celebrate) return; tOuch = 1.15f; tJoy = 0f; tSad = 0f; squash.v += 1.6f; hatUp.v += 0.9f }
    /** Fin de partie : [happy] = il saute de joie, sinon il boude (partie sans le moindre point). */
    fun finish(happy: Boolean) { celebrate = happy; sulk = !happy; tSad = 0f; tOuch = 0f; tSnip = 0f; tIntro = 0f }

    private fun to(s: Sp, v: Float, w: Float) { s.t += (v - s.t) * w }

    /**
     * [danger] 0..1 et sa position écran ; doigt du joueur ; [mult] multiplicateur courant ;
     * (headPxX, headPxY) position de la tête à l'écran et [unitPx] taille du personnage à l'écran, pour orienter le regard.
     */
    fun step(dt0: Float, danger: Float, dangerSx: Float, dangerSy: Float, fingerDown: Boolean, fx: Float, fy: Float, mult: Int, headPxX: Float, headPxY: Float, unitPx: Float) {
        val dt = dt0.coerceIn(0f, 0.034f)
        time += dt
        snipFromX = headPxX
        tSnip = max(0f, tSnip - dt); tJoy = max(0f, tJoy - dt); tSad = max(0f, tSad - dt); tOuch = max(0f, tOuch - dt); tIntro = max(0f, tIntro - dt)
        val busy = celebrate || sulk || tSad > 0f || tOuch > 0f
        val panic = if (busy) 0f else ((danger - 0.28f) / 0.45f).coerceIn(0f, 1f)
        val groove = if (busy || mult < 2) 0f else (0.45f + (mult - 2) * 0.18f).coerceAtMost(1f)

        // ---- regard : la coupe qu'il vient de faire, sinon la pousse en danger, sinon le doigt, sinon il flâne
        val tx: Float; val ty: Float
        if (tSnip > 0f && snipX >= 0f) { tx = snipX - headPxX; ty = snipY - headPxY }
        else if (danger > 0.14f && !busy) { tx = dangerSx - headPxX; ty = dangerSy - headPxY }
        else if (fingerDown && fx >= 0f) { tx = fx - headPxX; ty = fy - headPxY }
        else { tx = (0.9f + sin(time * 0.53f) * 1.4f) * unitPx; ty = (-0.9f + sin(time * 0.37f + 1f) * 0.8f) * unitPx }
        val tl = sqrt(tx * tx + ty * ty) / max(1f, unitPx)
        val gz = if (tl > 0.001f) min(1f, tl / 0.8f) / (tl * max(1f, unitPx)) else 0f
        var gx = tx * gz; var gy = ty * gz

        // ---- pose de repos : il respire, se balance un peu, suit l'action des yeux
        val br = if (loopSteps > 0 && celebrate) 0f else sin(time * 2.6f)
        bob.t = br * 0.006f; squash.t = br * 0.012f; headY.t = 0f
        eyeOpen.t = 1f; eyeHappy.t = 0f; browTilt.t = 0.15f; browUp.t = 0f; smile.t = 0.45f; mouthOpen.t = 0f; mouthO.t = 0f
        hatUp.t = 0f; tremble.t = 0f; sweat.t = 0f; gloom.t = 0f
        rhx.t = 0.30f + sin(time * 1.3f) * 0.006f; rhy.t = -0.33f + br * 0.006f; rhz.t = 0.10f
        lhx.t = -0.27f; lhy.t = -0.30f + br * 0.006f; lhz.t = 0.08f
        toolRot.t = 58f; toolOpen.t = 0.6f

        // petite manie quand tout est calme : deux « clic-clic » de sécateur en le regardant
        if (!busy && panic <= 0f && groove <= 0f && tSnip <= 0f && tIntro <= 0f) {
            nextFidget -= dt
            if (nextFidget <= 0f) { fidgetT = 0.9f; nextFidget = 4.5f + Random.nextFloat() * 4f }
        }
        if (fidgetT > 0f) {
            fidgetT -= dt
            val u = 0.9f - fidgetT
            rhx.t = 0.27f; rhy.t = -0.52f; rhz.t = 0.16f; toolRot.t = 82f
            toolOpen.t = if ((u > 0.2f && u < 0.33f) || (u > 0.5f && u < 0.63f)) 0f else 0.85f
            gx = 0.55f; gy = -0.1f
        }
        if (tIntro > 0f) {
            // bonjour : il salue le joueur de la main libre
            val w = (tIntro / 0.3f).coerceIn(0f, 1f)
            to(lhx, -0.36f + sin(time * 11f) * 0.06f, w); to(lhy, -0.80f, w); to(lhz, 0.12f, w); to(smile, 0.9f, w); to(mouthOpen, 0.45f, w); to(eyeHappy, 0.0f, w)
            gx *= 1f - w; gy = gy * (1f - w) + 0.1f * w
        }
        if (groove > 0f) {
            // série en cours : il danse sur place et fait claquer le sécateur en rythme
            val beat = abs(sin(time * 7f))
            to(bob, beat * 0.022f, groove); to(squash, sin(time * 14f) * 0.022f, groove); to(smile, 0.9f, groove); to(mouthOpen, 0.35f, groove * 0.8f)
            to(lhy, -0.38f - beat * 0.09f, groove); to(lhx, -0.29f, groove)
            if (tSnip <= 0f) to(toolOpen, 0.4f + 0.4f * sin(time * 14f), groove)
        }
        if (panic > 0f) {
            // panique : yeux écarquillés, bouche en O, gouttes de sueur, main sur la joue, sécateur agité, chapeau qui saute
            to(eyeOpen, 1.6f, panic); to(browUp, 1f, panic); to(browTilt, -1f, panic); to(mouthOpen, 0.8f, panic); to(mouthO, 1f, panic); to(smile, -0.3f, panic)
            tremble.t = 0.011f * panic; sweat.t = panic
            if (panic > 0.3f) { to(lhx, -0.22f, panic); to(lhy, -0.60f, panic); to(lhz, 0.17f, panic) }
            if (tSnip <= 0f) { to(rhx, 0.33f, panic); to(rhy, -0.47f + sin(time * 22f) * 0.05f, panic); to(toolRot, 80f + sin(time * 22f) * 18f, panic) }
            to(hatUp, 0.035f + abs(sin(time * 11f)) * 0.025f, panic); to(squash, -0.035f, panic); to(headY, -0.012f, panic)
        }
        if (tSnip > 0f) {
            // coup de sécateur : le bras part vers la coupe, les lames claquent puis se rouvrent
            val u = 1f - tSnip / 0.30f
            val thrust = if (u < 0.3f) u / 0.3f else 1f - (u - 0.3f) / 0.7f
            rhx.t += gx * 0.24f * thrust; rhy.t += gy * 0.24f * thrust - 0.07f * thrust; rhz.t += 0.10f * thrust
            toolRot.t = Math.toDegrees(atan2(-gy.toDouble(), gx.toDouble())).toFloat().coerceIn(-20f, 150f)
            toolOpen.t = if (u < 0.38f) 0f else 0.75f
            if (panic <= 0f) { smile.t = max(smile.t, 0.7f); browTilt.t = 0.6f }
        }
        if (tJoy > 0f) {
            val w = (tJoy / 0.22f).coerceIn(0f, 1f)
            to(eyeHappy, 1f, w); to(smile, 1f, w); to(mouthOpen, 0.85f, w); to(mouthO, 0f, w); to(browUp, 0.6f, w); to(browTilt, 0f, w); to(eyeOpen, 1f, w)
            to(lhx, -0.30f, w); to(lhy, -0.90f, w); to(rhx, 0.31f, w); to(rhy, -0.92f, w); to(toolRot, 96f, w); to(toolOpen, 0.8f, w)
            to(tremble, 0f, w); to(sweat, 0f, w)
        }
        if (tSad > 0f || sulk) {
            val w = if (sulk) 1f else (tSad / 0.3f).coerceIn(0f, 1f)
            to(squash, 0.075f, w); to(headY, 0.035f, w); to(eyeOpen, 0.55f, w); to(browTilt, -1f, w); to(browUp, 0.25f, w); to(smile, -0.9f, w); to(mouthOpen, 0f, w)
            to(rhx, 0.25f, w); to(rhy, -0.20f, w); to(toolRot, -58f, w); to(toolOpen, 0.12f, w); to(lhx, -0.24f, w); to(lhy, -0.20f, w)
            to(hatUp, -0.012f, w); gloom.t = w
            gx = gx * (1f - w) - 0.25f * w; gy = gy * (1f - w) + 0.9f * w
        }
        if (tOuch > 0f) {
            val w = (tOuch / 0.25f).coerceIn(0f, 1f)
            to(eyeOpen, 0f, w); to(browTilt, -1f, w); to(mouthOpen, 0f, w); to(smile, -0.7f, w); to(squash, 0.09f, w); to(headY, 0.02f, w)
            to(lhx, -0.20f, w); to(lhy, -0.90f, w); to(lhz, 0.10f, w); to(rhx, 0.21f, w); to(rhy, -0.90f, w); to(toolRot, 118f, w); to(toolOpen, 0.2f, w)
            tremble.t = 0.012f * w
        }
        if (celebrate) {
            // victoire : il saute en boucle, bras levés, le sécateur fait clic-clic au-dessus de sa tête
            eyeHappy.t = 1f; smile.t = 1f; mouthOpen.t = 0.95f; mouthO.t = 0f; browUp.t = 0.7f; browTilt.t = 0f
            // (bras et sécateur battent au rythme des sauts : un saut toutes les 2/3 s = 40 pas à 60 images/s)
            lhx.t = -0.31f; lhy.t = -0.90f + sin(time * CELEB_W) * 0.06f; rhx.t = 0.31f; rhy.t = -0.92f - sin(time * CELEB_W) * 0.06f
            toolRot.t = 96f + sin(time * CELEB_W) * 10f; toolOpen.t = 0.45f + 0.45f * sin(time * CELEB_W * 2f)
            celebCd -= dt
            if (celebCd <= 0f && jumpY <= 0f && antic <= 0f) { antic = 0.09f; celebCd = 0.66f }
        }
        // tête et corps accompagnent le regard
        lookX.t = gx; lookY.t = gy
        lean.t = gx * 1.6f + (if (panic > 0f) sin(time * 19f) * 2f * panic else 0f) + (if (tSad > 0f || sulk) -2f else 0f)
        headTilt.t = gx * 4.5f + (if (loopSteps > 0) 0f else sin(time * 0.8f) * 1.5f) + (if (groove > 0f) sin(time * 7f) * 4f * groove else 0f) +
            (if (celebrate) sin(time * CELEB_W) * 6f else if (tJoy > 0f) sin(time * 10f) * 6f else 0f) + (if (tSad > 0f || sulk) 9f else 0f) + (if (tIntro > 0f) -5f else 0f)
        headX.t = gx * 0.012f
        hatTilt.t = -gx * 2.5f + (if (tSad > 0f || sulk) 7f else 0f)

        // ---- saut : accroupi d'élan, détente, réception écrasée
        if (antic > 0f) {
            antic -= dt; squash.t = 0.11f
            if (antic <= 0f) { jumpV = 1.4f; squash.v = -2.2f; hatUp.v += 0.6f }
        }
        if (jumpY > 0f || jumpV > 0f) {
            jumpV -= 8.5f * dt; jumpY += jumpV * dt
            if (jumpY <= 0f) { jumpY = 0f; jumpV = 0f; squash.v += 1.9f; hatUp.v -= 0.7f; hatTilt.v += 30f }
        }
        // ---- clignement
        if (loopSteps > 0) { loopStep++; if (loopStep >= loopSteps) { loopStep = 0; blinkT = 0.13f } }
        else {
            nextBlink -= dt
            if (nextBlink <= 0f) { blinkT = 0.13f; nextBlink = 1.8f + Random.nextFloat() * 3.2f }
        }
        if (blinkT > 0f) blinkT -= dt
        // deux demi-pas : stable même si une image arrive en retard
        val h = dt / 2f
        for (i in all.indices) { all[i].step(h); all[i].step(h) }
    }
}
