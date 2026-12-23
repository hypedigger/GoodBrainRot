package com.goodbrainrot.app.ui.school

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.AnimalSoundPlayer
import com.goodbrainrot.app.data.VehicleSounds
import com.goodbrainrot.app.data.animalsWithSound
import com.goodbrainrot.app.ui.QuizItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ===========================================================================
// Les lettres qui prennent vie : la ligne de lumière quitte la lettre, dessine le contour d'un animal (ou d'un engin) dont
// le nom commence par elle DANS LA LANGUE DE L'ENFANT, l'autocollant apparaît dedans, dit son nom, puis s'en va à sa manière.
// Le serpent et la chenille n'ont pas de contour : leur corps EST la ligne ; pour S et З, celle que l'enfant vient de tracer.
//
// Le choix se fait tout seul à partir des noms traduits : ajouter un dessin ici suffit pour que toutes les langues s'en servent.
// ===========================================================================

/** Façon de s'en aller. */
internal enum class Gait(val seconds: Float) {
    HOP(1.7f), WADDLE(2.1f), FLY(1.8f), SWIM(1.9f), PULSE(2.0f), DRIVE(1.7f), SAIL(2.2f), LAUNCH(1.5f), CRAWL(2.6f), ROLL(1.8f), STOMP(2.2f), SLITHER(2.6f)
}

/** [left] : le dessin regarde à gauche (il part donc de ce côté). [art] : nom de l'image ; vide = dessiné par la ligne elle-même. */
internal class Being(val key: String, val art: String, val gait: Gait, val left: Boolean = false)

internal object Alive {
    val ALL = listOf(
        Being("cat", "ic_cat", Gait.HOP), Being("dog", "ic_dog", Gait.HOP), Being("cow", "ic_cow", Gait.HOP), Being("pig", "ic_pig", Gait.HOP),
        Being("sheep", "ic_sheep", Gait.HOP), Being("rabbit", "ic_rabbit", Gait.HOP), Being("mouse", "ic_mouse", Gait.HOP), Being("goat", "ic_goat", Gait.HOP),
        Being("lion", "ic_lion", Gait.HOP), Being("monkey", "ic_monkey", Gait.HOP), Being("bear", "ic_bear", Gait.HOP), Being("tiger", "ic_tiger", Gait.HOP),
        Being("frog", "ic_frog", Gait.HOP), Being("wolf", "ic_wolf", Gait.HOP), Being("koala", "ic_koala", Gait.HOP), Being("fox", "ic_fox", Gait.HOP),
        Being("hamster", "ic_hamster", Gait.HOP), Being("elephant", "ic_elephant", Gait.STOMP),
        Being("hen", "ic_hen", Gait.WADDLE), Being("rooster", "ic_rooster", Gait.WADDLE, left = true), Being("duck", "ic_duck", Gait.WADDLE), Being("penguin", "ic_penguin", Gait.WADDLE),
        Being("bird", "ic_bird", Gait.FLY), Being("owl", "ic_owl", Gait.FLY), Being("bee", "ic_bee", Gait.FLY), Being("dolphin", "ic_dolphin", Gait.SWIM, left = true),
        Being("car", "ic_car", Gait.DRIVE, left = true), Being("bus", "ic_bus", Gait.DRIVE), Being("fire_truck", "ic_fire_truck", Gait.DRIVE),
        Being("police", "ic_police", Gait.DRIVE, left = true), Being("ambulance", "ic_ambulance", Gait.DRIVE, left = true),
        Being("plane", "ic_plane", Gait.FLY), Being("helicopter", "ic_helicopter", Gait.FLY, left = true), Being("boat", "ic_boat", Gait.SAIL), Being("rocket", "ic_rocket", Gait.LAUNCH),
        // dessinés pour les lettres (scripts/make_letter_creatures.py)
        Being("zebra", "drawn_zebra", Gait.HOP), Being("yak", "drawn_yak", Gait.STOMP), Being("giraffe", "drawn_giraffe", Gait.HOP), Being("jaguar", "drawn_jaguar", Gait.HOP),
        Being("iguana", "drawn_iguana", Gait.WADDLE, left = true), Being("lizard", "drawn_iguana", Gait.WADDLE, left = true), Being("narwhal", "drawn_narwhal", Gait.SWIM, left = true),
        Being("snail", "drawn_snail", Gait.CRAWL, left = true), Being("turtle", "drawn_turtle", Gait.CRAWL, left = true), Being("jellyfish", "drawn_jellyfish", Gait.PULSE),
        Being("octopus", "drawn_octopus", Gait.PULSE), Being("butterfly", "drawn_butterfly", Gait.FLY), Being("flamingo", "drawn_flamingo", Gait.WADDLE, left = true),
        Being("hedgehog", "drawn_hedgehog", Gait.ROLL, left = true),
        Being("heron", "drawn_heron", Gait.WADDLE, left = true), Being("raccoon", "drawn_raccoon", Gait.HOP), Being("shark", "drawn_shark", Gait.SWIM, left = true),
        Being("spider", "drawn_spider", Gait.CRAWL),
        Being("snake", "", Gait.SLITHER), Being("caterpillar", "", Gait.SLITHER)
    )
    private val byKey = ALL.associateBy { it.key }

    /**
     * Qui peut sortir de [letter] ? [name] : le nom d'une clé dans la langue. D'abord ceux dont le nom COMMENCE par elle ; pour
     * une lettre qui ne commence aucun mot connu, un des mots choisis pour elle dans [LetterWords] (coQ, foX).
     */
    fun of(language: String, letter: String, name: (String) -> String?): List<Being> {
        val starters = ALL.filter { b -> name(b.key)?.let { LetterWords.indexIn(it, letter) == 0 } == true }
        if (starters.isNotEmpty()) return if (letter == "S" || letter == "З") starters.filter { it.key == "snake" }.ifEmpty { starters } else starters
        val words = LetterWords.keys(language)[letter].orEmpty()
        if (words.any { w -> name(w)?.let { LetterWords.indexIn(it, letter) == 0 } == true }) return emptyList()
        return words.mapNotNull { byKey[it] }.filter { b -> name(b.key)?.let { LetterWords.indexIn(it, letter) >= 0 } == true }
    }

    /** Son cri ou son moteur, quand l'appli en a un. */
    fun voice(context: Context, being: Being) {
        val animal = Animals.byKey(being.key)
        if (animal != null) { if (being.key in animalsWithSound(context)) AnimalSoundPlayer.play(context, animal, sayNameAfter = false, speakIfMissing = false) }
        else VehicleSounds.play(context, being.key, 2600L) { }
    }
    fun hush() { AnimalSoundPlayer.stop(); VehicleSounds.stop() }
}

/** Un être prêt à apparaître : son mot, son image et son contour ([x], [y] entre -0,5 et 0,5 de la plus grande dimension). */
internal class Living(val being: Being, val word: QuizItem, val image: ImageBitmap?, val x: FloatArray, val y: FloatArray)

internal object Contours {
    const val POINTS = 240

    suspend fun load(context: Context, being: Being, word: QuizItem): Living? = withContext(Dispatchers.Default) {
        if (being.art.isEmpty()) return@withContext Living(being, word, null, FloatArray(0), FloatArray(0))
        val id = context.resources.getIdentifier(being.art, "drawable", context.packageName)
        val bmp = (if (id == 0) null else android.graphics.BitmapFactory.decodeResource(context.resources, id)) ?: return@withContext null
        val n = 120
        val small = Bitmap.createScaledBitmap(bmp, n, n, true)
        val px = IntArray(n * n); small.getPixels(px, 0, n, 0, 0, n, n)
        val (cx, cy) = trace(n) { x, y -> (px[y * n + x] ushr 24) > 110 } ?: return@withContext null
        Living(being, word, bmp.asImageBitmap(), cx, cy)
    }

    /** Fait le tour de la plus grande tache pleine d'une image [n] × [n] : [POINTS] points réguliers, adoucis. */
    fun trace(n: Int, full: (Int, Int) -> Boolean): Pair<FloatArray, FloatArray>? {
        fun on(x: Int, y: Int) = x in 0 until n && y in 0 until n && full(x, y)
        // la plus grande tache
        val mark = IntArray(n * n); var best = 0; var size = 0; var id = 0
        for (s in 0 until n * n) if (mark[s] == 0 && on(s % n, s / n)) {
            id++; val stack = ArrayDeque<Int>(); stack.add(s); mark[s] = id; var c = 0
            while (stack.isNotEmpty()) {
                val p = stack.removeLast(); c++
                for ((dx, dy) in SIDES) { val x = p % n + dx; val y = p / n + dy; if (on(x, y) && mark[y * n + x] == 0) { mark[y * n + x] = id; stack.add(y * n + x) } }
            }
            if (c > size) { size = c; best = id }
        }
        if (size < 20) return null
        fun mine(x: Int, y: Int) = x in 0 until n && y in 0 until n && mark[y * n + x] == best
        // on en fait le tour, la main sur le mur
        val start = mark.indexOfFirst { it == best }; val xs = ArrayList<Float>(); val ys = ArrayList<Float>()
        var x = start % n; var y = start / n; var dir = 6       // premier point trouvé : rien au-dessus ni à gauche
        for (guard in 0 until n * n) {
            xs.add(x.toFloat()); ys.add(y.toFloat())
            var turned = false
            for (k in 0 until 8) {
                val d = (dir + 6 + k) % 8          // on commence deux crans en arrière
                if (mine(x + AROUND[d].first, y + AROUND[d].second)) { x += AROUND[d].first; y += AROUND[d].second; dir = d; turned = true; break }
            }
            if (!turned || y * n + x == start && guard > 2) break
        }
        if (xs.size < 12) return null
        // adouci (l'escalier des pixels), puis des points réguliers
        fun soft(a: List<Float>) = FloatArray(a.size) { i -> var s = 0f; for (k in -3..3) s += a[(i + k + a.size) % a.size]; s / 7f }
        val sx = soft(xs); val sy = soft(ys); val m = sx.size
        val at = FloatArray(m + 1); for (i in 0 until m) at[i + 1] = at[i] + hypot(sx[(i + 1) % m] - sx[i], sy[(i + 1) % m] - sy[i])
        val ox = FloatArray(POINTS); val oy = FloatArray(POINTS); var s = 0
        for (i in 0 until POINTS) {
            val d = at[m] * i / POINTS
            while (s < m - 1 && at[s + 1] < d) s++
            val u = ((d - at[s]) / max(1e-4f, at[s + 1] - at[s])).coerceIn(0f, 1f)
            ox[i] = (sx[s] + (sx[(s + 1) % m] - sx[s]) * u + 0.5f) / n - 0.5f; oy[i] = (sy[s] + (sy[(s + 1) % m] - sy[s]) * u + 0.5f) / n - 0.5f
        }
        return ox to oy
    }

    private val SIDES = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
    private val AROUND = listOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1)
}

/** Place et allure d'un être : écart au centre (en parts de sa taille), penché, écrasé. */
internal class Pose(val dx: Float, val dy: Float, val turn: Float = 0f, val sx: Float = 1f, val sy: Float = 1f)

/**
 * [hello] secondes depuis qu'il est apparu, [go] 0 → 1 pendant qu'il s'en va. [reach] : de quoi sortir de la feuille, sur les côtés
 * et par le haut, en parts de sa taille.
 */
internal fun pose(b: Being, hello: Float, go: Float, reach: Offset): Pose {
    val d = if (b.left) -1f else 1f; val tau = 2f * PI.toFloat()
    val nod = (1f - hello / 0.7f).coerceIn(0f, 1f).let { sin(hello * 16f) * it * 0.10f }     // il se secoue en arrivant
    val x = reach.x * d
    return when (b.gait) {
        Gait.HOP -> { val h = abs(sin(go * 3.5f * PI.toFloat())); val land = (1f - h) * min(1f, go * 12f); Pose(x * go, -0.34f * h, d * 7f * cos(go * 3.5f * tau / 2f) * min(1f, go * 8f), 1f + nod + 0.10f * land, 1f - nod - 0.12f * land) }
        Gait.WADDLE -> Pose(x * go, -0.05f * abs(sin(go * 7f * PI.toFloat())), 10f * sin(go * 7f * PI.toFloat()), 1f + nod, 1f - nod)
        Gait.STOMP -> { val s = abs(sin(go * 4f * PI.toFloat())); Pose(x * (go + 0.03f * sin(go * 8f * PI.toFloat())), -0.10f * s, d * 5f * sin(go * 4f * PI.toFloat()), 1f + nod + 0.06f * (1f - s) * min(1f, go * 10f), 1f - nod - 0.07f * (1f - s) * min(1f, go * 10f)) }
        Gait.FLY -> { val flap = 0.07f * sin(hello * 24f + go * 40f) * min(1f, hello * 3f); Pose(x * go.pow(1.5f), -reach.y * 0.75f * go.pow(1.3f) + 0.05f * sin(hello * 6f), -d * 14f * min(1f, go * 3f), 1f + nod + flap, 1f - nod - flap * 0.5f) }
        Gait.SWIM -> { val a = go * 1.5f * tau; Pose(x * go, -0.26f * sin(a), -d * 20f * cos(a) * min(1f, go * 6f), 1f + nod, 1f - nod) }
        Gait.PULSE -> { val p = sin(go * 4f * tau) * min(1f, go * 8f); Pose(0.12f * sin(go * tau), -reach.y * (go * go * 0.6f + go * 0.4f) , 6f * sin(go * tau), 1f + nod + 0.10f * p, 1f - nod - 0.12f * p) }
        Gait.DRIVE -> { val back = -0.10f * sin(min(1f, go / 0.28f) * PI.toFloat()); val run = ((go - 0.22f) / 0.78f).coerceIn(0f, 1f); Pose(d * back + x * run.pow(2f), 0.008f * sin(hello * 46f), if (run > 0f && run < 0.5f) -d * 5f * sin(run * tau) else 0f, 1f + nod, 1f - nod) }
        Gait.SAIL -> Pose(x * go * go.coerceAtLeast(0.35f), 0.05f * sin(go * 2.5f * tau), 9f * sin(hello * 3.2f) * min(1f, hello), 1f + nod, 1f - nod)
        Gait.LAUNCH -> { val run = ((go - 0.30f) / 0.70f).coerceIn(0f, 1f); Pose(0.012f * sin(hello * 60f) * min(1f, go * 5f), 0.03f * min(1f, go * 4f) - reach.y * run * run, 0f, 1f + nod, 1f - nod) }
        Gait.CRAWL -> { val c = sin(go * 5f * tau) * min(1f, go * 8f) * 0.08f; Pose(x * (go + 0.012f * cos(go * 5f * tau) - 0.012f), 0.5f * c * 0.6f, 0f, 1f + nod + c, 1f - nod - c) }
        Gait.ROLL -> { val run = ((go - 0.15f) / 0.85f).coerceIn(0f, 1f); Pose(x * run * run.coerceAtLeast(0.4f), -0.12f * abs(sin(run * 3f * PI.toFloat())), d * 1080f * run * run.coerceAtLeast(0.4f), 1f + nod, 1f - nod) }
        Gait.SLITHER -> Pose(0f, 0f)
    }
}

/**
 * Le corps d'une bête-ligne qui avance : [spine] (la tête d'abord) prolongé d'un chemin qui serpente vers la droite. À la distance
 * [gone], chaque point du corps passe exactement où la tête est passée.
 */
internal class Crawl(private val sx: FloatArray, private val sy: FloatArray, reach: Float) {
    private val px: FloatArray; private val py: FloatArray; private val step: Float
    private val body = sx.size
    val total: Float
    init {
        step = hypot(sx[1] - sx[0], sy[1] - sy[0]).coerceAtLeast(0.5f)
        val n = (reach / step).toInt() + body
        px = FloatArray(n + body); py = FloatArray(n + body)
        for (i in 0 until body) { px[n + i] = sx[i]; py[n + i] = sy[i] }
        var a = kotlin.math.atan2(sy[0] - sy[1], sx[0] - sx[1]); var x = sx[0]; var y = sy[0]
        val y0 = sy[0]
        for (i in 1..n) {
            val s = i * step
            // la tête tourne peu à peu vers la sortie, puis ondule
            val want = 0.95f * sin(s / 13f) + 0.010f * (y0 + 25f - y)
            var gap = want - a; while (gap > PI) gap -= 2f * PI.toFloat(); while (gap < -PI) gap += 2f * PI.toFloat()
            a += gap.coerceIn(-0.105f * step, 0.105f * step)
            x += cos(a) * step; y += sin(a) * step
            px[n - i] = x; py[n - i] = y
        }
        total = n * step
    }
    val size get() = body
    /** Chemin à faire pour que tout le corps ait passé l'abscisse [edge]. */
    fun leaves(edge: Float): Float {
        var i = px.size - body
        while (i > 0 && px[i] < edge) i--
        return ((px.size - body - i + body) * step).coerceAtMost(total)
    }
    /** Point [i] du corps (0 = la tête) quand elle a avancé de [gone]. */
    fun at(i: Int, gone: Float): Offset {
        val f = (px.size - body - gone / step + i).coerceIn(0f, px.size - 1f); val k = min(f.toInt(), px.size - 2); val u = f - k
        return Offset(px[k] + (px[k + 1] - px[k]) * u, py[k] + (py[k + 1] - py[k]) * u)
    }
}
