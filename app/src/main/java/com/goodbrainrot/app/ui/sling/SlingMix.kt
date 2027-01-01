package com.goodbrainrot.app.ui.sling

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.random.Random

/** Ce qui joue vraiment les sons (le SoundPool dans l'appli, un carnet dans les tests). [play] rend 0 si rien n'a été joué. */
internal interface SlingVoices {
    fun play(key: String, volume: Float, rate: Float, priority: Int, loop: Boolean): Int
    fun set(id: Int, volume: Float, rate: Float)
    fun stop(id: Int)
}

/** Ce que le jeu montre à une image, résumé pour l'oreille. Rempli par [SlingGame], lu par [SlingMix.frame]. */
internal class SlingScene {
    /** Le doigt tire ; tension de l'élastique (0..1). */
    @JvmField var pulling = false; @JvmField var pull = 0f
    /** Fruit en vol : vitesse (0 : aucun), chemin parcouru vers la tour (0..1), rotation propre. */
    @JvmField var speed = 0f; @JvmField var way = 0f; @JvmField var spin = 0f; @JvmField var fruit = 0
    /** Ce qui tombe ou bascule dans la tour, par matière : somme des (taille x vitesse) des cubes ; et combien ils sont. Voir [SlingMix.level]. */
    @JvmField val stir = FloatArray(4); @JvmField var crowd = 0f
    /** Cubes encore debout qui penchent doucement, et matière du plus gros. */
    @JvmField var lean = 0; @JvmField var leanMat = 0
    /** Vitesse du plus rapide des chariots (0 : rien ne roule). */
    @JvmField var roll = 0f
    @JvmField var world = 0
    /** Assez de cubes sont tombés : la victoire monte. */
    @JvmField var beaten = false
    @JvmField var quiet = false
    fun copyFrom(o: SlingScene) {
        pulling = o.pulling; pull = o.pull; speed = o.speed; way = o.way; spin = o.spin; fruit = o.fruit; o.stir.copyInto(stir); crowd = o.crowd
        lean = o.lean; leanMat = o.leanMat; world = o.world; beaten = o.beaten; quiet = o.quiet; roll = o.roll
    }
}

/**
 * Qui sonne, quand et à quel niveau. Aucun appel Android, l'heure est donnée : tout se teste.
 *
 * Trois idées : un choc est un EMPILEMENT (corps grave, matière, jus) dont les couches s'ajoutent avec la force ; un écroulement est
 * fait de chocs distincts ET d'un grondement dont le niveau suit ce qui bouge vraiment ; un très gros coup fait un court silence
 * autour de lui ([duck]). Sons : scripts/make_sling_sounds.py (clés « sl_… »).
 */
internal class SlingMix(private val out: SlingVoices, private val rnd: Random = Random.Default) {
    companion object {
        const val PREFIX = "sl_"
        /** De vraies roues de bois qui roulent : prises à la machine à billes, un ton plus bas. */
        const val WHEELS = "ma_roll_wood"
        /** Le roulement des chariots attend d'être écouté et choisi. */
        const val WHEELS_ON = false
        /** Priorités du SoundPool (20 flux) : une boucle volée laisserait un trou, un gros coup ne doit jamais manquer. */
        const val P_DUST = 0; const val P_LOW = 1; const val P_MID = 2; const val P_BIG = 3; const val P_LOOP = 4
        /** Creux autour d'un très gros coup : profondeur, tenue, retour. */
        /** Niveau d'ensemble : les couches d'un gros coup s'additionnent, il faut leur laisser de la place. */
        const val MASTER = 0.80f
        const val DUCK = 0.38f; const val DUCK_HOLD = 90L; const val DUCK_BACK = 0.26f
        /** Fruits : hauteur de ce qu'ils déplacent (le gros est grave), part de jus. */
        val WEIGHT = floatArrayOf(0.86f, 0.94f, 1.08f, 1.0f, 1.04f, 1.14f)
        val JUICY = floatArrayOf(1f, 0.85f, 0.6f, 0.55f, 0.25f, 0.55f)
        val FLOOR = arrayOf("grass", "sand", "snow", "grass")
        val FALL = arrayOf("rumble", "softfall", "icefall", "softfall")
        val AMBIENT = floatArrayOf(0.85f, 0.90f, 0.95f, 0.95f)

        /** Niveau (0..1) du grondement : [stir] = tailles x vitesses, [crowd] = combien bougent. Rien pour un cube tout seul, plein quand la tour part. */
        fun level(stir: Float, crowd: Float): Float = (1f - exp(-max(0f, stir - 1f) / 11f)) * ((crowd - 0.8f) / 4f).coerceIn(0f, 1f)
        /** Force d'un premier choc : surtout l'élan donné par l'enfant ([pull]), un peu ce qu'a mesuré le moteur ([k]). */
        fun power(pull: Float, k: Float): Float = (0.18f + 0.62f * pull + 0.28f * k).coerceIn(0f, 1f)
        const val LIGHT = 0.36f; const val STRONG = 0.60f

        /** Hauteur d'un cube de bois selon son volume (1 = un cube) : une poutre est grave, une planchette claque. */
        fun pitch(volume: Float): Float = max(volume, 0.05f).pow(-0.20f).coerceIn(0.72f, 1.35f)
    }

    // ------------------------------------------------------------------ outillage
    private val last = HashMap<String, Long>()
    private val lastK = HashMap<String, Float>()
    private val take = HashMap<String, Int>()

    /** Vrai si [key] peut sonner : pas plus d'un tous les [ms], sauf un choc nettement plus fort que le précédent. */
    private fun gap(key: String, now: Long, ms: Long, k: Float = 0f): Boolean {
        val l = last[key]
        if (l != null && now - l < ms && k < (lastK[key] ?: 0f) + 0.35f) return false
        last[key] = now; lastK[key] = k; return true
    }

    /** Une prise parmi [n], jamais deux fois la même de suite. */
    private fun pick(family: String, n: Int): String {
        var v = 1 + rnd.nextInt(n)
        if (v == take[family]) v = v % n + 1
        take[family] = v; return "${family}_$v"
    }

    private fun near(d: Float = 0.05f) = 1f + d * (2f * rnd.nextFloat() - 1f)

    /** Les derniers sons partis, pour pouvoir les baisser autour d'un gros coup. */
    private class Shot { var id = 0; var volume = 0f; var rate = 1f; var at = 0L; var over = false }
    private val shots = Array(14) { Shot() }; private var shotI = 0
    private var hold = 0L; private var duck = 1f; private var lastNow = 0L; private var ducked = false

    private fun shot(now: Long, key: String, volume: Float, rate: Float = 1f, priority: Int = P_LOW, over: Boolean = false): Int {
        val v = (volume * MASTER).coerceIn(0f, 1f); if (v < 0.015f) return 0
        val r = rate.coerceIn(0.5f, 2f)
        val id = out.play(PREFIX + key, if (over) v else v * duck, r, priority, false)
        if (id != 0) { val s = shots[shotI]; shotI = (shotI + 1) % shots.size; s.id = id; s.volume = v; s.rate = r; s.at = now; s.over = over }
        return id
    }

    /** Une boucle qui suit une valeur : montée et descente douces, flux rendu quand elle s'éteint. */
    private inner class Follow(val up: Float, val down: Float, val prefix: String = PREFIX) {
        private var key = ""; private var id = 0; var volume = 0f; private set
        private var sent = -1f; private var sentR = -1f
        fun to(name: String, level: Float, rate: Float, dt: Float) {
            val want = level * MASTER
            if (id != 0 && name != key && want > 0f) { out.stop(id); id = 0; volume = 0f }
            volume += (want - volume) * (1f - exp(-dt / (if (want > volume) up else down)))
            if (want <= 0f && volume < 0.012f) { hush(); return }
            if (id == 0) {
                if (want <= 0f) { volume = 0f; return }
                key = name; id = out.play(prefix + name, volume * duck, rate.coerceIn(0.5f, 2f), P_LOOP, true); sent = volume * duck; sentR = rate
            } else { val v = volume * duck; if (abs(v - sent) > 0.004f || abs(rate - sentR) > 0.004f) { out.set(id, v, rate.coerceIn(0.5f, 2f)); sent = v; sentR = rate } }
        }
        fun hush() { if (id != 0) out.stop(id); id = 0; volume = 0f }
    }

    private val taut = Follow(0.05f, 0.03f); private val air = Follow(0.05f, 0.07f); private val whirl = Follow(0.08f, 0.09f)
    private val fall = Array(4) { Follow(0.045f, 0.20f) }; private val ambient = Follow(0.9f, 0.5f); private val wheels = Follow(0.25f, 0.20f, "")

    /** Un très gros coup : tout le reste s'efface un instant. */
    private fun duck(now: Long) { duck = DUCK; hold = now + DUCK_HOLD; ducked = true; for (s in shots) if (s.id != 0 && !s.over && now - s.at in 25..1500) out.set(s.id, s.volume * duck, s.rate) }

    // ------------------------------------------------------------------ une image
    private var lastPull = 0f; private var travel = 0f; private var wasPulling = false; private var loosed = false
    private var peak = 0f; private var peakMat = 0; private var swell = 0; private var swellV = 0f; private var swelling = false; private var over = false
    private var world = 0

    fun frame(now: Long, s: SlingScene) {
        val dt = ((now - lastNow) / 1000f).coerceIn(0f, 0.1f); lastNow = now; world = s.world
        if (ducked && now >= hold) {
            duck = min(1f, duck + (1f - DUCK) * dt / DUCK_BACK)
            for (x in shots) if (x.id != 0 && !x.over && now - x.at in 0..1500) out.set(x.id, x.volume * duck, x.rate)
            if (duck >= 1f) ducked = false
        }
        if (s.quiet) { hush(); return }
        pulling(now, s, dt)
        // l'air autour du fruit : il s'éloigne, donc il baisse et descend un peu
        val fast = ((s.speed - 6f) / 20f).coerceIn(0f, 1f); val far = 1f - 0.45f * s.way
        val pitch = WEIGHT[s.fruit] * (0.80f + 0.32f * fast) * (1.05f - 0.13f * s.way)
        air.to("air", if (fast > 0f) (0.30f + 0.62f * fast) * far else 0f, pitch, dt)
        whirl.to("whirl", if (fast > 0f && s.spin > 12f) 0.55f * far else 0f, 0.9f + 0.35f * fast, dt)
        falling(now, s, dt)
        // le chariot roule : à peine plus fort que l'air du décor, plus grave quand il ralentit
        val roll = (s.roll / 1.3f).coerceIn(0f, 1f); wheels.to(WHEELS, if (WHEELS_ON && roll > 0.06f) 0.30f * roll else 0f, 0.62f + 0.16f * roll, dt)
        ambient.to("amb_${s.world}", AMBIENT[s.world], 1f, dt)
        // la victoire se prépare : timbale et cordes montent dès que la tour est vaincue
        if (s.beaten && !swelling && !over) { swelling = true; swellV = 0.62f; swell = shot(now, "swell", swellV, 1f, P_BIG, true) }
        if (over && swell != 0) { swellV -= 1.6f * dt; if (swellV <= 0f) { out.stop(swell); swell = 0 } else out.set(swell, swellV * MASTER, 1f) }
        if (!s.beaten) { if (swell != 0 && !over) { out.stop(swell); swell = 0 }; swelling = false; over = false }
    }

    /** L'élastique : il ne craque que si le doigt bouge, de plus en plus serré et aigu ; tenu tendu, il râle, et tremble à fond. */
    private fun pulling(now: Long, s: SlingScene, dt: Float) {
        if (s.pulling) {
            if (!wasPulling) { travel = 0.03f; lastPull = 0f; loosed = false }
            val d = s.pull - lastPull; lastPull = s.pull; travel += abs(d)
            val step = 0.085f - 0.03f * s.pull
            if (travel > step && gap("pull", now, 48)) {
                travel = 0f; val back = if (d < 0f) 0.55f else 1f
                shot(now, pick("pull", 8), (0.34f + 0.52f * s.pull) * back, (0.80f + 0.42f * s.pull) * near(0.04f), P_MID)
            }
            taut.to("taut", if (s.pull > 0.42f) 0.78f * ((s.pull - 0.42f) / 0.58f).pow(1.4f) else 0f, 0.88f + 0.22f * s.pull, dt)
        } else {
            taut.to("taut", 0f, 1f, dt)
            if (wasPulling && !loosed && lastPull > 0.12f) shot(now, "slack", 0.35f + 0.45f * lastPull, near(), P_MID)
        }
        wasPulling = s.pulling
    }

    /** L'écroulement : la plainte avant, le grondement pendant, les derniers cubes et la poussière après. */
    private fun falling(now: Long, s: SlingScene, dt: Float) {
        var all = 0f; var top = 0
        // le caoutchouc des ballons fait peu de poids : il compte avec la gelée
        for (m in 0 until 3) {
            val st = if (m == Mat.JELLY) s.stir[Mat.JELLY] + s.stir[Mat.BALLOON] else s.stir[m]
            val l = level(st, s.crowd); if (l > all) { all = l; top = m }
            fall[m].to(FALL[m], if (l < 0.02f) 0f else 0.16f + 0.84f * l, 0.90f + 0.16f * l, dt)
        }
        if (s.lean >= 2 && all < 0.35f && s.leanMat != Mat.BALLOON && gap("lean", now, 1300)) {
            if (s.leanMat == Mat.ICE) shot(now, pick("icelean", 2), 0.62f, near(0.08f), P_MID)
            else if (s.leanMat == Mat.WOOD) shot(now, pick("lean", 3), 0.68f, near(0.08f), P_MID)
        }
        if (all > peak) { peak = all; peakMat = top }
        if (peak > 0.30f && all < 0.34f * peak) {
            if (peakMat == Mat.ICE) shot(now, pick("icesettle", 2), 0.35f + 0.5f * peak, near(), P_MID)
            else if (peakMat == Mat.WOOD) shot(now, pick("settle", 4), 0.35f + 0.5f * peak, near(), P_MID)
            if (peak > 0.5f && gap("dust", now, 900)) shot(now, pick("dust", 2), 0.75f * peak, near(), P_DUST)
            peak = 0f
        } else if (all < 0.02f) peak = 0f
    }

    /** Plus rien : pause, sortie, appli en arrière-plan. */
    fun hush() {
        taut.hush(); air.hush(); whirl.hush(); ambient.hush(); wheels.hush(); for (f in fall) f.hush()
        if (swell != 0) { out.stop(swell); swell = 0 }
        peak = 0f; wasPulling = false
    }

    // ------------------------------------------------------------------ les moments
    fun launch(now: Long, p: Float, fruit: Int) {
        loosed = true; taut.hush()
        val w = WEIGHT[fruit]
        shot(now, pick("throw", 3), 0.62f + 0.38f * p, w * (1.06f - 0.12f * p) * near(0.03f), P_BIG, true)
        shot(now, pick("swoosh", 4), 0.30f + 0.65f * p * p, w * (0.84f + 0.26f * p), P_MID, true)
    }

    /** Le fruit touche la tour, le grand moment : [k] sa force, [mat] ce qu'il a touché. Trois étages. */
    fun first(now: Long, k: Float, fruit: Int, mat: Int) {
        val w = WEIGHT[fruit]; val soft = mat == Mat.JELLY || mat == Mat.BALLOON
        val strong = k >= STRONG; struck = now
        // (les cubes heurtés à la même image sont déjà partis : ils passent dessous)
        for (s in shots) if (s.id != 0 && !s.over && now - s.at in 0..24) { s.volume *= 0.5f; out.set(s.id, s.volume, s.rate) }
        if (strong) duck(now)
        if (k < LIGHT) shot(now, pick("thump", 4), 0.45f + 0.6f * k, w, P_BIG, true)
        else shot(now, pick("punch", 4), (0.30f + 0.56f * k) * (if (soft) 0.95f else 1f), w * (if (soft) 0.88f else 1f) * near(0.03f), P_BIG, true)
        shot(now, pick("juice", 5), JUICY[fruit] * (0.20f + 0.42f * k), w * near(), P_BIG, true)
        if (k >= LIGHT) when (mat) {
            Mat.WOOD -> { shot(now, pick("beam", 5), 0.12f + 0.30f * k, near(), P_MID, true); if (strong) shot(now, pick("split", 4), 0.38f * k, near(0.08f), P_MID, true) }
            Mat.ICE -> if (strong) shot(now, pick("icelean", 2), 0.40f, 1.25f * near(), P_MID, true)
            Mat.JELLY -> shot(now, pick("jelly", 6), 0.34f + 0.45f * k, 0.80f * near(), P_MID, true)
        }
        if (fruit == Fruit.COCONUT) shot(now, pick("bounce", 3), 0.45f, 0.92f, P_MID, true)
        if (strong) shot(now, "space_$world", 0.20f + 0.45f * k, 1f, P_MID, true)
    }

    private var struck = -1000L
    /** Au moment même du premier choc, les cubes heurtés ne couvrent pas le coup. */
    private fun under(now: Long) = if (now - struck < 55) 0.5f else 1f

    /** Deux corps se cognent : [volume] = taille du cube (1 = un cube). */
    fun hit(now: Long, mat: Int, k: Float, volume: Float) {
        val v = k.coerceIn(0f, 1f).pow(0.75f) * under(now)
        when (mat) {
            Mat.JELLY -> if (gap("jelly", now, 75, k)) shot(now, pick("jelly", 6), 0.12f + 0.75f * v, pitch(volume) * near(0.09f), if (k > 0.5f) P_MID else P_LOW)
            Mat.ICE -> if (gap("ice", now, 34, k)) shot(now, pick("ice", 6), 0.10f + 0.78f * v, pitch(volume) * near(0.09f), if (k > 0.5f) P_MID else P_LOW)
            Mat.BALLOON -> if (gap("rub", now, 95, k)) shot(now, pick("rub", 5), 0.12f + 0.5f * v, near(0.12f), P_LOW)
            else -> if (gap("wood", now, 30, k)) {
                val big = volume >= 1.8f
                shot(now, pick(if (big) "beam" else "wood", if (big) 5 else 6), 0.10f + 0.80f * v, (if (big) pitch(volume / 2.4f) else pitch(volume)) * near(0.07f), if (k > 0.5f) P_MID else P_LOW)
                if (k > 0.85f && gap("split", now, 320)) shot(now, pick("split", 4), 0.45f, near(0.1f), P_LOW)
            }
        }
        if (k > 0.62f && mat != Mat.BALLOON && now - struck >= 55 && gap("thump", now, 90)) shot(now, pick("thump", 4), 0.25f + 0.55f * k, near(0.1f), P_MID)
    }

    /** Le fruit, déjà lancé dans la tour, cogne encore : sourd et mouillé. */
    fun bump(now: Long, k: Float, fruit: Int) {
        if (now - struck < 55 || !gap("bump", now, 85, k)) return
        shot(now, pick("thump", 4), 0.20f + 0.60f * k, WEIGHT[fruit] * near(0.08f), P_MID)
        if (k > 0.45f && gap("squish", now, 260)) shot(now, pick("juice", 5), JUICY[fruit] * 0.45f * k, 1.15f * near(0.08f), P_LOW)
    }

    /** Un corps touche le sol du décor. */
    fun ground(now: Long, k: Float, mat: Int, volume: Float) {
        if (!gap("ground", now, 46, k)) return
        val v = k.coerceIn(0f, 1f).pow(0.75f) * under(now); val light = if (mat == Mat.BALLOON) 0.35f else 1f
        shot(now, pick(FLOOR[world], 3), (0.10f + 0.85f * v) * light, pitch(volume) * near(0.09f), if (k > 0.5f) P_MID else P_LOW)
        if (k > 0.12f) hit(now, mat, k * 0.45f, volume)
    }

    /** Un cube se pose pendant la construction : à peine un bruit. */
    fun place(now: Long, mat: Int, volume: Float) { if (gap("place", now, 42)) when (mat) {
        Mat.JELLY -> shot(now, pick("jelly", 6), 0.20f, pitch(volume) * near(0.08f)); Mat.ICE -> shot(now, pick("ice", 6), 0.24f, pitch(volume) * near(0.08f))
        Mat.BALLOON -> shot(now, pick("rub", 5), 0.20f, near(0.1f)); else -> shot(now, pick(if (volume >= 1.8f) "beam" else "wood", if (volume >= 1.8f) 5 else 6), 0.26f, (if (volume >= 1.8f) pitch(volume / 2.4f) else pitch(volume)) * near(0.06f)) } }

    fun crack(now: Long, fruit: Int) { duck(now); shot(now, pick("juice", 5), 1f, 0.86f * near(), P_BIG, true); shot(now, pick("punch", 4), 0.7f, 1.05f * WEIGHT[fruit], P_BIG, true) }
    private var burstN = 0
    /** Un glaçon éclate ; plusieurs d'un coup : les suivants plus légers et plus aigus. */
    fun shatter(now: Long) { val more = last["shatter"]?.let { now - it < 220 } ?: false; if (last["shatter"] == now && burstN < 2) { burstN++; shot(now, pick("shatter", 5), 0.45f, 0.84f * near(0.05f), P_MID, true) }
        else if (gap("shatter", now, 38)) { burstN = 1; shot(now, pick("shatter", 5), if (more) 0.55f else 0.95f, (if (more) 1.16f else 1f) * near(0.07f), if (more) P_MID else P_BIG, true) } }
    fun pop(now: Long) { val more = last["pop"]?.let { now - it < 160 } ?: false; if (gap("pop", now, 34)) shot(now, pick("pop", 5), if (more) 0.62f else 0.9f, near(0.11f), P_MID, true) }
    fun burst(now: Long) { duck(now); shot(now, pick("bomb", 2), 1.22f, near(0.03f), P_BIG, true); shot(now, "space_$world", 0.9f, 0.92f, P_MID, true) }
    fun split(now: Long) { shot(now, "grapes", 0.85f, near(), P_BIG, true) }
    fun drill(now: Long) { shot(now, "drill", 0.92f, 1f, P_BIG, true) }
    fun turn(now: Long) { shot(now, "turn", 0.85f, 1f, P_BIG, true) }
    fun boing(now: Long, k: Float) { if (gap("bounce", now, 60)) shot(now, pick("bounce", 3), 0.45f + 0.5f * k, 0.88f + 0.22f * (1f - k), P_BIG, true) }
    /** La tour est vaincue : trois appels, puis l'accord tombe pile sur le panneau (une seconde plus tard). */
    fun party(now: Long) { over = true; shot(now, "win", 0.92f, 1f, P_BIG, true) }
    fun tap(now: Long) { shot(now, "tap", 0.6f, near(0.06f), P_MID, true) }
}
