package com.goodbrainrot.app.ui.dino

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal enum class Mood { EGG, HATCH, IDLE, WALK, COME, EAT, PET, SLEEP, WAKE, JOY, POSE, PLAY }
/** L'endroit caressé. */
internal enum class Zone { HEAD, CHIN, BACK, BELLY, TAIL }
/** Ce que l'écran fait entendre ou raconte. FACT : c'est un bon moment pour une chose vraie sur lui ; CRY : son cri. */
internal enum class Cue { KNOCK, CRACK, HATCHED, STEP, SNIFF, MUNCH, YUM, COO, HOP, YAWN, SHAKE, FACT, SMILE, CRY, THROW, BOUNCE, SLIDE,
    // les tours et les caresses ([FRIENDS_NEW])
    HAPPY, LEAVES, DIG, SCRATCH, LAP, PURR, BOX, RUSTLE, LAND, DOT, THUD, SPLASH, SPLASHBIG, FOAM, DRIP, WET, BEAT, HUM, ROAR, FLAP, PUFF, SPARKLE, OH, GIGGLE, STROKE }

/**
 * L'esprit du petit : ce qu'il a envie de faire. Il vient quand on l'appelle, mange dans la main, ferme les yeux quand on le
 * gratte, explore un peu, et s'endort si plus rien ne se passe. Jamais triste, jamais malade : rien n'est à « entretenir ».
 */
internal class DinoMind(val body: DinoBody, private val rnd: Random = Random(System.nanoTime()), private val fresh: Boolean = FRIENDS_NEW) {
    @Volatile var mood = Mood.EGG; private set
    var age = 0f; private set                 // secondes depuis le début de cette humeur
    /** L'enfant (l'œil de la caméra), en unités ; le coin de sol où le petit se promène. */
    var childX = 0f; var childY = 2.6f; var childZ = 4f
    var homeX = 0f; var homeZ = 0f; var roam = 2f
    /** À quelle distance de l'enfant il s'arrête quand il vient. */
    var close = 2.3f
    /** Vers où l'enfant regarde (à plat, normé) : appelé, il vient se mettre devant lui. Zéro : il vient tout droit. */
    var frontX = 0f; var frontZ = 0f
    /** Œuf : coups reçus sur coups voulus, tremblement ; éclosion 0..1 (les coquilles s'envolent). */
    var knocks = 0; private set
    var knocksWanted = 3
    var wobble = 0f; private set
    var open = 0f; private set
    /** La branche : tendue ou non, où, combien de feuilles mangées (3 : finie). */
    var leaf = false; private set
    var leafX = 0f; var leafY = 1f; var leafZ = 0f; var bites = 0; private set
    private var goalX = 0f; private var goalZ = 0f; private var quiet = 0f; private var next = 2f; private var act = 0; private var actT = 0f; private var lookAway = 0f; private var ax = 0f; private var ay = 0f; private var az = 0f
    private var bite = 0f; private var petHeat = 0f; private var petIdle = 9f; private var side = 1f; private var cooAt = 0f; private var autoKnock = 0f
    private val cues = ArrayDeque<Cue>()
    fun cue(c: Cue) { synchronized(cues) { if (cues.size < 24) cues.addLast(c) } }
    fun poll(): Cue? = synchronized(cues) { cues.removeFirstOrNull() }

    private val rig = body.plan.rig; private val furry = body.plan.coat != null; private var special = 0
    /** Son jeu et son jouet (les dinosaures n'en ont pas). */
    val game: CompanionPlay? = if (fresh) FriendActs(this, rnd) else if (furry) CompanionPlay(this, rnd) else null; val acts = game as? FriendActs
    private val held get() = mood == Mood.PLAY && game?.locked == true; private var later: Mood? = null

    init { body.onStep = { _, _, f -> if (f > 0.25f) cue(Cue.STEP) } }

    /** L'œuf est posé ici ; il regardera l'enfant en sortant. */
    fun lay(x: Float, z: Float) { homeX = x; homeZ = z; body.size = rig.start; body.place(x, z, toChild(x, z)); set(Mood.EGG); knocks = 0; open = 0f; wobble = 0.6f; autoKnock = 0f }
    fun toChild(x: Float, z: Float) = atan2(childX - x, childZ - z) / RAD
    private fun set(m: Mood) { later = null; if (m == Mood.PLAY) game?.start(); mood = m; age = 0f; actT = 0f; act = 0 }
    private fun awake() { quiet = 0f; if (mood == Mood.SLEEP) { set(Mood.WAKE); cue(Cue.YAWN) } }

    // ---- ce que fait l'enfant
    fun knock() { if (mood != Mood.EGG) return; knocks++; wobble = 1f; autoKnock = 0f; if (knocks >= knocksWanted) { set(Mood.HATCH); cue(Cue.CRACK) } else cue(Cue.KNOCK) }
    fun call() { if (mood == Mood.EGG) { knock(); return }; if (mood == Mood.HATCH) return; go(Mood.COME) }
    /** Il change d'activité : tout de suite, après s'être réveillé, ou quand il aura les pattes au sol. */
    private fun go(m: Mood) { if (held) { later = m; return }; awake(); if (mood != Mood.WAKE) set(m) else after = m }
    fun play() { if (game == null || mood == Mood.EGG || mood == Mood.HATCH || mood == Mood.PLAY || leaf) return; go(Mood.PLAY) }
    /** Un tour choisi par l'enfant ; pendant un autre tour, il enchaîne dès qu'il a les pattes au sol. */
    fun play(a: Act) { val g = acts ?: return; if (mood == Mood.EGG || mood == Mood.HATCH || leaf || a !in body.plan.species.acts || mood == Mood.PLAY && g.doing == a) return; g.want(a); go(Mood.PLAY) }
    fun goTo(x: Float, z: Float) { if (mood == Mood.EGG || mood == Mood.HATCH || leaf) return; goalX = x; goalZ = z; go(Mood.WALK) }
    /** On le prend en photo : il se tourne vers l'enfant et sourit ; [Cue.SMILE] dit quand appuyer. Faux : tel qu'il est (il dort, il mange). */
    fun pose(): Boolean { if (mood == Mood.EGG || mood == Mood.HATCH || mood == Mood.SLEEP || mood == Mood.WAKE || leaf || held) return false; quiet = 0f; set(Mood.POSE); return true }
    fun offer(on: Boolean) { if (mood == Mood.EGG || mood == Mood.HATCH) return; if (on && !leaf) { leaf = true; bites = 0; go(Mood.EAT) } else if (!on && leaf) { leaf = false; if (later == Mood.EAT) later = null; if (mood == Mood.EAT) set(Mood.IDLE) } }
    /** Le doigt frotte sa peau ; [px] : de quel côté (repère de l'écran, sert à pencher la tête). */
    fun pet(amount: Float, px: Float) { if (mood == Mood.EGG || mood == Mood.HATCH || held) return; petHeat = min(1f, petHeat + amount); petIdle = 0f; side = if (px < 0f) -1f else 1f; quiet = 0f
        if (mood != Mood.PET && mood != Mood.WAKE) { if (mood == Mood.SLEEP) { awake(); after = Mood.PET } else if (petHeat > 0.12f) set(Mood.PET) } }
    private var after = Mood.IDLE
    /** La main posée sur lui : où elle est, de quel côté de son corps (1 : gauche), depuis combien de temps elle caresse. */
    var zone = Zone.HEAD; private set
    private var flank = 1f; private var stroked = 0f; private var kick = 0f; private var strokeAt = 0f
    /** Une caresse : la main glisse de [amount] sur cette partie de lui. Il ne quitte pas un saut ou une roulade en cours. */
    fun stroke(z: Zone, sideOf: Float, amount: Float, px: Float) {
        if (mood == Mood.EGG || mood == Mood.HATCH || held || leaf) return
        if (z != zone && petHeat > 0.1f) kick = 0f; zone = z; flank = if (sideOf < 0f) -1f else 1f; stroked = 1f; pet(amount * 1.4f, px)
        strokeAt += amount; if (strokeAt > 0.085f) { strokeAt = 0f; cue(Cue.STROKE) }
    }

    fun update(dt: Float) {
        age += dt; actT += dt; quiet += dt; petIdle += dt; petHeat = max(0f, petHeat - dt * 0.35f); wobble = max(0f, wobble - dt * 1.1f)
        val b = body; b.nod = 0f; b.tilt = 0f; b.lean = 0f; b.jaw = 0f; b.wantSpeed = 0f; b.squash = 1f; b.hop = 0f; b.shake = 0f; b.drowsy = 0f; b.squint = 0f; b.turnMax = 95f
        b.crouch = 0f; b.sit = 0f; b.bow = 0f; b.loose = 0f; b.leap = 0f; b.curl = 0f; b.roll3 = 0f; b.tip = 0f; b.earBack = 0f; b.flap = 0f; b.dash = 1f; b.lie = 0f; b.calm()
        var happy = 0f; var lie = 0f; var look = 1f
        // le regard : l'enfant, sauf quand autre chose l'intéresse
        b.lookX = childX; b.lookY = childY; b.lookZ = childZ
        when (mood) {
            Mood.EGG -> { look = 0f; autoKnock += dt; if (autoKnock > 3.2f) { autoKnock = 0f; wobble = max(wobble, 0.55f) } }
            Mood.HATCH -> {
                // la coquille saute, il pointe la tête, s'ébroue, puis grandit en faisant ses premiers pas
                open = smooth(0f, 0.55f, age); val pop = smooth(0.05f, 0.45f, age); b.squash = if (age < 0.9f) 1f + 0.22f * sin(min(1f, age / 0.9f) * 3f * PI.toFloat()) * (1f - age / 0.9f) else 1f
                b.hop = 0.10f * pop * (1f - smooth(1.9f, 2.4f, age)); b.shake = smooth(1.0f, 1.2f, age) * (1f - smooth(1.7f, 1.95f, age)); happy = smooth(1.9f, 2.3f, age); b.jaw = if (age in 0.5f..0.95f) 0.8f else 0f
                if (actT >= 1.05f && act == 0) { act = 1; cue(Cue.SHAKE) }
                if (furry && actT >= 0.5f && act == 0) { act = -1; cue(Cue.CRY) }; if (actT >= 1.05f && act == -1) { act = 1; cue(Cue.SHAKE) }
                b.size = rig.start + (1f - rig.start) * smooth(1.9f, 4.4f, age); if (age > 2.1f) { b.wantYaw = toChild(b.x, b.z); b.wantSpeed = 0.45f }
                if (age > 4.5f) { b.size = 1f; set(Mood.JOY); cue(Cue.HATCHED) }
            }
            Mood.IDLE -> { look = idle(dt); lie = b.lie }
            Mood.WALK -> { val d = head(goalX, goalZ, 0.62f, 0.16f); b.lookX = goalX; b.lookY = 0.35f; b.lookZ = goalZ; look = 0.7f; if (d < 0.18f || age > 12f) { set(Mood.IDLE); act = 3; next = 1.6f; cue(Cue.SNIFF) } }
            Mood.COME -> {
                val dx = b.x - childX; val dz = b.z - childZ; val l = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
                val front = frontX != 0f || frontZ != 0f; val there = if (front) abs(l - close) < 0.45f && (dx * frontX + dz * frontZ) / l > 0.95f || age > 9f else l <= close + 0.12f
                if (there) { val t = toChild(b.x, b.z); b.wantYaw = t; if (abs(wrap(t - b.yaw)) < 14f || age > 6f) { homeX = b.x; homeZ = b.z; set(Mood.JOY); cue(Cue.HOP); if (furry) cue(Cue.CRY) } }
                else { if (front) head(childX + frontX * close, childZ + frontZ * close, 1.15f, 0.1f) else head(childX + dx / l * close, childZ + dz / l * close, 1.15f, 0.1f); happy = 0.6f; b.jaw = 0.30f }
            }
            Mood.EAT -> happy = eat(dt)
            Mood.PLAY -> { val j = game?.update(dt) ?: -1f; quiet = 0f; if (j < 0f) { set(Mood.JOY); cue(Cue.FACT) } else { happy = j; lie = b.lie; if (!held) later?.let { set(it) } } }
            Mood.PET -> if (stroked > 0f) { val h = cuddle(dt); happy = h[0]; look = h[1]; stroked = max(0f, stroked - dt * 0.7f); if (petIdle > 1.6f) { stroked = 0f; set(Mood.JOY); cue(Cue.FACT) } } else {
                happy = smooth(0f, 0.4f, petHeat); b.squint = smooth(0.40f, 0.80f, petHeat); b.tilt = -side * 13f * happy; b.lean = side * 4.5f * happy; b.nod = 7f * happy; look = 1f - 0.5f * happy
                cooAt -= dt; if (cooAt < 0f && happy > 0.5f) { cooAt = 2.6f + rnd.nextFloat(); cue(Cue.COO) }
                if (petIdle > 1.6f) { set(Mood.JOY); cue(Cue.FACT) }
            }
            Mood.JOY -> {
                happy = 1f; b.jaw = 0.72f * smooth(0f, 0.25f, age) * (1f - smooth(1.4f, 1.9f, age)); val u = age / 0.42f; val n = if (body.plan.species == Species.TRI) 3 else 2
                if (u < n) { val s = sin(PI.toFloat() * (u - kotlin.math.floor(u))); b.hop = 0.13f * s; b.squash = 1f + 0.07f * s - 0.09f * (1f - s) * smooth(0f, 0.3f, u) }
                if (rig.arms) { val k = bump(age, 1.7f); for (a in b.arm) { a[0] = 140f * k; a[3] = 22f * sin(age * 15f) * k }; b.browUp = k } else if (rig.biped) game?.let { b.flap = it.flutter(age) }; if (rig.wing != null) { val k = bump(age, 1.5f); b.spread = k; b.wing = (18f + 34f * sin(age * 19f)) * k }
                b.wantYaw = toChild(b.x, b.z); if (age > 1.9f) set(Mood.IDLE)
            }
            Mood.POSE -> {
                val t = toChild(b.x, b.z); b.wantYaw = t; b.turnMax = 240f; happy = 1f; val ok = abs(wrap(t - b.yaw)) < 12f; val k = smooth(0.1f, 0.5f, age); b.jaw = 0.62f * k; b.tilt = 7f * k
                if (act == 0) { if (!ok) actT = 0f; if (actT > 0.45f || age > 2.2f) { act = 1; actT = 0f; cue(Cue.SMILE) } } else if (actT > 0.7f) set(Mood.IDLE)
            }
            Mood.SLEEP -> { lie = smooth(0f, 2.2f, age); b.drowsy = smooth(1.2f, 3f, age); look = 1f - smooth(0.5f, 2f, age) }
            Mood.WAKE -> {
                // il s'étire, bâille, puis s'occupe de ce qui l'a réveillé
                lie = 1f - smooth(0.6f, 1.5f, age); b.drowsy = 1f - smooth(0f, 0.7f, age); b.jaw = sin(PI.toFloat() * ((age - 0.3f) / 1.1f).coerceIn(0f, 1f)); b.nod = -22f * b.jaw
                if (age > 1.7f) { val a = after; after = Mood.IDLE; set(a); if (a == Mood.IDLE) act = 0 }
            }
        }
        b.happy += (happy - b.happy) * ease(5f, dt); b.lie = lie; b.look += (look - b.look) * ease(4f, dt)
        if (mood != Mood.HATCH && b.size < 1f && mood != Mood.EGG) b.size = min(1f, b.size + dt)
        b.update(dt); game?.toy(dt, mood == Mood.PLAY)
    }

    /** Où il s'arrête devant l'enfant (x, z). */
    fun spot(out: FloatArray) {
        val dx = body.x - childX; val dz = body.z - childZ; val l = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
        if (frontX != 0f || frontZ != 0f) { out[0] = childX + frontX * close; out[1] = childZ + frontZ * close } else { out[0] = childX + dx / l * close; out[1] = childZ + dz / l * close }
    }

    /** Marche vers ce point ; rend la distance qui reste. */
    fun head(x: Float, z: Float, speed: Float, stop: Float): Float {
        val dx = x - body.x; val dz = z - body.z; val d = sqrt(dx * dx + dz * dz)
        if (d > stop) { body.wantYaw = atan2(dx, dz) / RAD; body.wantSpeed = speed * body.plan.pace * min(1f, 0.25f + d * 1.1f) }
        return d
    }

    /** Caressé : chaque endroit a sa réponse. Rend sa joie, puis l'attention qu'il garde pour l'enfant. */
    private fun cuddle(dt: Float): FloatArray {
        val b = body; val k = smooth(0f, 0.4f, petHeat); val f = flank; kick += dt; cooAt -= dt; var look = 1f - 0.6f * k; val deep = smooth(0.35f, 0.75f, petHeat); val man = rig.arms
        when {
            man && zone != Zone.HEAD -> { // la banane est très chatouilleuse
                b.waist = 9f * sin(kick * 17f) * k; b.lean = f * 5f * k; b.squint = 0.9f * deep; b.jaw = (0.55f + 0.25f * sin(kick * 23f)) * k; b.browUp = 0.8f * k; b.hop = 0.035f * abs(sin(kick * 8.5f)) * deep; for (a in b.arm) { a[0] = 12f * k; a[1] = 40f * k; a[2] = 78f * k; a[3] = -50f * k }; if (cooAt < 0f && k > 0.4f) { cooAt = 1.5f + rnd.nextFloat() * 0.6f; cue(Cue.GIGGLE) } }
            zone == Zone.CHIN -> { b.nod = -24f * k; b.squint = deep; b.tilt = f * 6f * sin(kick * 1.6f) * k; b.earBack = 0.4f * k }
            zone == Zone.BACK -> { // il monte le dos vers la main, la queue en l'air
                b.bow = 11f * deep; b.nod = -10f * k; b.squint = 0.75f * deep; b.lean = f * 4f * k; b.earBack = 0.3f * k; b.flap = 12f * k; b.squash = 1f + 0.035f * k * (0.5f + 0.5f * sin(kick * 3f)); if (rig.wing != null) { b.spread = 0.75f * deep; b.wing = (10f + 9f * sin(kick * 9f)) * deep } }
            zone == Zone.BELLY -> { // la patte de derrière part toute seule
                b.lean = f * 7f * k; b.tilt = f * 12f * k; b.nod = 8f * k; b.squint = 0.55f * deep; b.jaw = 0.55f * k; b.flap = 26f * abs(sin(kick * 9f)) * k
                if (!rig.biped) b.lift(if (f > 0f) 2 else 3, smooth(0.2f, 0.5f, petHeat), 0.05f, 0.16f + 0.045f * sin(kick * 38f), 0.09f + 0.05f * sin(kick * 38f), 18f + 14f * sin(kick * 38f)) }
            zone == Zone.TAIL -> { // qui est là ?
                val a = (b.yaw + f * 130f) * RAD; b.lookX = b.x + sin(a) * 1.6f; b.lookY = 0.5f; b.lookZ = b.z + kotlin.math.cos(a) * 1.6f; look = 1f; b.tilt = -f * 12f * k; b.jaw = 0.4f * k; b.crouch = 0.25f * k }
            else -> { // sur la tête : il pousse le front dans la main, les yeux fermés
                b.tilt = -side * 13f * k; b.lean = side * 4.5f * k; b.nod = (-5f + 5f * sin(kick * 2.4f)) * k; b.squint = deep; b.earBack = 0.85f * k; b.squash = 1f + 0.02f * k; b.browUp = 0.5f * k; b.browTilt = -0.12f * k; if (man) b.waist = 4f * sin(kick * 2f) * k }
        }
        if (cooAt < 0f && k > 0.5f) { cooAt = 2.3f + rnd.nextFloat(); cue(if (zone == Zone.BELLY || zone == Zone.TAIL) Cue.HAPPY else Cue.PURR) }
        return floatArrayOf(k, look)
    }

    /** Rien de spécial : il regarde l'enfant, penche la tête, renifle, sautille, va voir un peu plus loin. */
    private fun idle(dt: Float): Float {
        val b = body; next -= dt; var look = 1f
        if (next < 0f && furry) return whim()
        if (next < 0f) {
            val r = rnd.nextFloat(); act = when { r < 0.24f -> 1; r < 0.46f -> 2; r < 0.62f -> 3; r < 0.70f -> 4; else -> 5 }; actT = 0f; next = 2.4f + rnd.nextFloat() * 3f; side = if (rnd.nextBoolean()) 1f else -1f
            if (act == 2) { val a = (b.yaw + side * (35f + rnd.nextFloat() * 40f)) * RAD; ax = b.x + sin(a) * 3f; az = b.z + kotlin.math.cos(a) * 3f; ay = 0.3f + rnd.nextFloat() * 1.6f }
            if (act == 3) cue(Cue.SNIFF)
            if (act == 4) cue(Cue.HOP)
            if (act == 5 && quiet < SLEEPY - 8f) { val a = rnd.nextFloat() * 2f * PI.toFloat(); val d = roam * sqrt(rnd.nextFloat()); set(Mood.WALK); goalX = homeX + sin(a) * d; goalZ = homeZ + kotlin.math.cos(a) * d; return look }
        }
        when (act) {
            1 -> b.tilt = side * 15f * bump(actT, 1.9f)
            2 -> if (actT < 2f) { b.lookX = ax; b.lookY = ay; b.lookZ = az }
            3 -> if (actT < 1.8f) { val k = bump(actT, 1.8f); b.nod = 44f * k + 3f * sin(actT * 17f) * k; look = 1f - k }
            4 -> { val u = actT / 0.4f; if (u < 1f) { val s = sin(PI.toFloat() * u); b.hop = 0.09f * s; b.squash = 1f + 0.05f * s } }
            6 -> look = whim(actT)
        }
        // il se tourne vers l'enfant quand celui-ci passe derrière lui
        val t = toChild(b.x, b.z); if (abs(wrap(t - b.yaw)) > (if (rig.arms) 28f else 62f)) b.wantYaw = t
        if (quiet > SLEEPY) set(Mood.SLEEP)
        return look
    }
    /** Les envies des compagnons à poil et à plumes : les mêmes que le dinosaure, plus celles de leur espèce. */
    private fun whim(): Float {
        val b = body; val r = rnd.nextFloat(); actT = 0f; next = 2.4f + rnd.nextFloat() * 2.6f; side = if (rnd.nextBoolean()) 1f else -1f
        act = when { r < 0.16f -> 1; r < 0.32f -> 2; r < 0.44f -> 3; r < 0.50f -> 4; r < 0.76f -> 6; else -> 5 }
        when (act) {
            2 -> { val a = (b.yaw + side * (35f + rnd.nextFloat() * 40f)) * RAD; ax = b.x + sin(a) * 3f; az = b.z + kotlin.math.cos(a) * 3f; ay = 0.3f + rnd.nextFloat() * 1.6f }
            3 -> cue(Cue.SNIFF); 4 -> cue(Cue.HOP); 6 -> { special = rnd.nextInt(2); next = 4.6f + rnd.nextFloat() }
            5 -> if (quiet < SLEEPY - 8f) { val a = rnd.nextFloat() * 2f * PI.toFloat(); val d = roam * sqrt(rnd.nextFloat()); set(Mood.WALK); goalX = homeX + sin(a) * d; goalZ = homeZ + kotlin.math.cos(a) * d }
        }
        return 1f
    }
    /** L'envie de l'espèce, à [t] secondes de son début ; rend l'attention qu'il garde pour l'enfant. */
    private fun whim(t: Float): Float {
        val b = body; val rest = smooth(0f, 0.5f, t) * (1f - smooth(3.8f, 4.3f, t))
        when (b.plan.species) {
            Species.PUP -> if (special == 0) { b.sit = rest; b.tilt = side * 13f * bump(t - 1f, 1.8f); b.jaw = 0.35f * rest } else { b.bow = 24f * bump(t, 1.6f); b.jaw = 0.5f * bump(t, 1.6f) }
            Species.CAT -> if (special == 0) game?.stretch(t) else { b.sit = rest; b.squint = 0.9f * bump(t - 1.4f, 1.3f) }
            Species.TIG -> if (special == 0) { b.sit = rest; val y = bump(t - 1f, 1.7f); b.jaw = y; b.nod = -16f * y; b.squint = y } else { b.lie = rest; b.tilt = side * 8f * bump(t - 1.2f, 1.6f) }
            Species.DRA -> if (special == 0) { b.sit = rest; val k = bump(t - 1f, 1.6f); b.spread = k; b.wing = (14f + 18f * sin(t * 13f)) * k; b.tilt = side * 9f * k } else game?.stretch(t)
            Species.BAN -> { b.browUp = 0.6f * rest; b.browOdd = side * 0.7f * bump(t - 1f, 1.6f); if (special == 0) { for (a in b.arm) { a[0] = 34f * rest; a[2] = 58f * rest; a[3] = -52f * rest }; b.waist = 5f * sin(t * 3.1f) * rest; b.tilt = side * 9f * rest } else { b.waist = side * 8f * rest; b.bow3 = 1f - rest * (1f + side); b.arm[if (side > 0f) 0 else 1][0] = 150f * bump(t - 0.4f, 2.4f) } }
            else -> if (special == 0) game?.let { b.flap = it.flutter(t) } else { b.shake = 0.8f * bump(t, 1f); b.flap = 18f * bump(t, 1f) }
        }
        return 1f
    }
    private fun bump(t: Float, len: Float) = smooth(0f, 0.35f, t) * (1f - smooth(len - 0.4f, len, t))

    /** Il s'approche de la branche, ouvre la bouche, croque : trois bouchées. */
    private fun eat(dt: Float): Float {
        val b = body; if (!leaf) { set(Mood.IDLE); return 0f }
        quiet = 0f; b.lookX = leafX; b.lookY = leafY; b.lookZ = leafZ
        val reach = rig.reach; val dx = leafX - b.x; val dz = leafZ - b.z; val d = sqrt(dx * dx + dz * dz); val yaw = atan2(dx, dz) / RAD
        // une bouchée commencée se finit : la caméra qui le suit écarte un peu le repas, il fait le petit pas qui manque
        val far = if (bite > 0f) 0.30f else 0.10f
        if (d > reach + far) { b.wantYaw = yaw; b.wantSpeed = (if (d > reach + 1.2f) 1.1f else 0.55f) * b.plan.pace * min(1f, 0.2f + (d - reach) * 1.6f); bite = 0f; return 0.35f }
        if (d > reach + 0.06f) b.wantSpeed = 0.55f * b.plan.pace * min(1f, 0.2f + (d - reach) * 1.6f)
        if (d < reach - 0.06f && bite == 0f) { b.wantYaw = yaw; b.wantSpeed = -0.45f; if (d < reach - 0.16f) return 0.35f }
        b.wantYaw = yaw; if (abs(wrap(yaw - b.yaw)) > 22f && bite == 0f) return 0.35f
        // une bouchée : ouvrir, avancer le museau, fermer, mâcher
        val was = bite; bite += dt / 1.55f
        b.jaw = when { bite < 0.22f -> bite / 0.22f; bite < 0.32f -> 1f - (bite - 0.22f) / 0.10f; bite < 0.9f -> 0.24f * abs(sin((bite - 0.32f) * 21f)); else -> 0f }
        b.nod = -6f * smooth(0f, 0.2f, bite) + 9f * smooth(0.24f, 0.34f, bite) * (1f - smooth(0.5f, 0.8f, bite))
        if (was < 0.30f && bite >= 0.30f) { bites++; cue(Cue.MUNCH) }
        if (bite >= 1f) { bite = 0f; if (bites >= 3) { leaf = false; homeX = b.x; homeZ = b.z; set(Mood.JOY); cue(Cue.YUM); cue(Cue.FACT) } }
        return 0.5f
    }

    companion object {
        /** Secondes de calme avant la sieste. */
        const val SLEEPY = 42f
    }
}
