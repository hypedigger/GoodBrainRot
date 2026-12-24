package com.goodbrainrot.app.ui.hunt

import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Rewards
import java.io.File

/** Une couleur ; une couleur claire ou foncée ; deux couleurs, l'une après l'autre ; quelque chose de rond. */
internal enum class Ask { ONE, SHADE, PAIR, ROUND }

/** Ce que l'enfant cherche. [hue] est nul pour « quelque chose de rond ». */
internal class Quest(val ask: Ask, val hue: Hue?, val then: Hue? = null, val tone: Tone = Tone.PLAIN)

/** Ce qui vient de se passer, à faire entendre ou voir. */
internal enum class Cue { QUARTER, CAUGHT, OTHER }

/**
 * La partie : la couleur demandée, et le rond qui se remplit tant qu'elle est au milieu. Une autre couleur ne coûte rien : le rond
 * se vide doucement. Une couleur douteuse ne compte ni pour ni contre. Sans Android, pour être vérifiée par HuntTest.
 */
internal class HuntGame(private val rules: AgeRules.Hunt, private val pick: (Int) -> Int) {
    var quest = Quest(Ask.ONE, Hue.RED); private set
    var step = 0; private set
    var fill = 0f; private set
    /** La couleur du moment est la bonne. */
    var warm = false; private set
    /** Secondes sans rien de lisible dans le rond ; secondes dans le noir. */
    var lost = 0f; private set
    var dark = 0f; private set
    /** Dans la maison dessinée, rien n'est vraiment foncé : on n'y demande que du clair. */
    var drawn = false
    private var asked = 0; private var other: Hue? = null; private var otherFor = 0f; private val named = HashSet<Hue>()

    val hue: Hue? get() = if (step == 0) quest.hue else quest.then
    fun start(q: Quest) { quest = q; step = 0; clear(); asked++ }
    private fun clear() { fill = 0f; warm = false; lost = 0f; dark = 0f; other = null; otherFor = 0f; named.clear() }

    /** La demande suivante : d'abord les couleurs qui manquent à l'arc-en-ciel ; de temps en temps, autre chose pour les plus grands. */
    fun next(found: Set<Hue>): Quest {
        val every = when (rules.extras) { 0 -> 0; 1 -> 4; else -> 3 }
        val q = if (every > 0 && asked > 0 && asked % every == every - 1) extra() else one(found)
        start(q); return q
    }
    private fun one(found: Set<Hue>): Quest {
        val last = hue; val rest = Hue.entries.take(rules.colours).filter { it !in Hue.RAINBOW }
        // (rose et marron ne sont pas dans l'arc-en-ciel : une fois sur cinq environ)
        val from = if (rest.isNotEmpty() && asked > 0 && pick(5) == 0) rest else Hue.RAINBOW.filter { it !in found }.ifEmpty { Hue.RAINBOW }
        return Quest(Ask.ONE, choose(from.filter { it != last }.ifEmpty { from }))
    }
    private fun extra(): Quest {
        val last = hue; val kind = if (rules.extras == 1) pick(2) else pick(3)
        return when (kind) {
            0 -> { val a = choose(Hue.RAINBOW.filter { it != last }); Quest(Ask.PAIR, a, choose(Hue.RAINBOW.filter { it != a })) }
            1 -> Quest(Ask.SHADE, if (pick(2) == 0) Hue.BLUE else Hue.GREEN, tone = if (drawn || pick(2) == 0) Tone.LIGHT else Tone.DARK)
            else -> Quest(Ask.ROUND, null)
        }
    }
    private fun <T> choose(l: List<T>): T = l[pick(l.size)]

    fun fits(r: Reading, round: Boolean): Boolean = when (quest.ask) { Ask.ROUND -> round; Ask.SHADE -> r.name == quest.hue && r.tone == quest.tone; else -> r.name == hue }

    /** Une image de plus, [dt] secondes après la précédente. */
    fun look(r: Reading?, round: Boolean, dt: Float, tell: (Cue) -> Unit) {
        val ok = r != null && fits(r, round); warm = ok
        // entre deux couleurs dont la bonne : on attend sans rien perdre
        val near = r != null && !ok && (r.maybe?.let { it.first == hue || it.second == hue } == true || quest.ask == Ask.SHADE && r.name == quest.hue)
        val before = fill
        fill = if (ok) fill + dt / rules.hold else (fill - dt * (if (near) 0.12f else 0.8f)).coerceAtLeast(0f)
        for (k in 1..3) if (before < k * 0.25f && fill >= k * 0.25f) tell(Cue.QUARTER)
        dark = if (r?.dim == true) dark + dt else 0f
        lost = if (r == null || r.name == null) lost + dt else if (ok || quest.ask != Ask.ROUND) 0f else lost + dt
        // une autre couleur, bien nette et tenue : on dit son nom, une fois par demande
        val o = r?.name?.takeIf { !ok && !near && quest.ask != Ask.ROUND }
        if (o != null && o == other) otherFor += dt else { other = o; otherFor = 0f }
        if (o != null && otherFor > 1.3f && named.add(o)) tell(Cue.OTHER)
        if (fill >= 1f) { fill = 1f; tell(Cue.CAUGHT) }
    }
    /** Le rond se déplace : rien ne se remplit, et il se vide un peu. */
    fun rest(dt: Float) { fill = (fill - dt * 0.8f).coerceAtLeast(0f); warm = false; other = null; otherFor = 0f }
    /** L'objet est attrapé ; vrai s'il reste la seconde couleur à trouver. */
    fun caught(): Boolean { val more = quest.ask == Ask.PAIR && step == 0; clear(); if (more) step = 1; return more }
}

/** Ce que l'enfant actif garde du jeu. */
internal object HuntBook {
    private const val PLACE = "hunt_place"; private const val FOUND = "hunt_found"; private const val BOWS = "hunt_bows"; private const val TOLD = "hunt_told"; private const val DAY = "hunt_day"
    /** « cam », « room », ou null tant qu'un parent n'a pas choisi. */
    var place: String? get() = ChildData.text(PLACE); set(v) = ChildData.put(PLACE to v)
    var told: Boolean get() = ChildData.flag(TOLD); set(v) = ChildData.put(TOLD to v)
    /** Les couleurs de l'arc-en-ciel en cours. */
    val found: Set<Hue> get() = ChildData.set(FOUND).mapNotNull { Hue.of(it) }.toSet()
    val bows: Int get() = ChildData.int(BOWS, 0)

    /** Un objet de plus, le jour [today]. L'arc-en-ciel fini, un autre commence. */
    fun add(h: Hue?, extra: Boolean, today: Long): Won {
        val before = found; val new = h != null && h in Hue.RAINBOW && h !in before; val pay = Rewards.hunt(new || extra)
        if (!new) return Won(pay, 0)
        val now = before + h!!; if (!now.containsAll(Hue.RAINBOW)) { ChildData.put(FOUND to now.map { it.key }.toSet()); return Won(pay, 0) }
        val first = ChildData.text(DAY) != today.toString(); ChildData.put(FOUND to null, BOWS to bows + 1, DAY to today.toString())
        return Won(pay, Rewards.huntRainbow(first))
    }
}
/** Les pièces d'un objet, et celles de l'arc-en-ciel s'il vient d'être fini (sinon 0). */
internal class Won(val coins: Int, val rainbow: Int)

/** Un autocollant de l'album : [hue] nul pour ce qui a été trouvé rond. */
internal class Find(val file: File, val hue: Hue?) { val key: String get() = file.name }

/**
 * « Mes trouvailles » : dans le dossier privé de l'appli, hors de la galerie du téléphone et des sauvegardes. Rien ne part nulle part ;
 * tout s'efface d'ici, de l'espace parents, ou avec le profil.
 */
internal object HuntFinds {
    /** Au-delà, on propose l'album pour faire de la place : un autocollant ne disparaît jamais tout seul. */
    const val MAX = 150
    private const val ROUND = "round"
    private fun folder() = ChildData.folder("hunt_finds")
    fun list(): List<Find> = folder()?.listFiles { f -> f.name.endsWith(".webp") }?.sortedByDescending { it.name }?.map { Find(it, hueOf(it.name)) } ?: emptyList()
    fun name(time: Long, h: Hue?) = "${time}_${h?.key ?: ROUND}.webp"
    fun hueOf(name: String): Hue? = Hue.of(name.substringAfter('_').substringBefore('.'))
    fun save(b: android.graphics.Bitmap, h: Hue?): Find? = try {
        val d = folder(); if (d == null) null else { d.mkdirs(); val f = File(d, name(System.currentTimeMillis(), h)); val part = File(d, "${f.name}.part")
            @Suppress("DEPRECATION") part.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.WEBP, 88, it) }; if (part.renameTo(f)) Find(f, h) else null }
    } catch (_: Exception) { null }
    fun load(f: File, small: Boolean): android.graphics.Bitmap? = try { android.graphics.BitmapFactory.decodeFile(f.path, android.graphics.BitmapFactory.Options().apply { if (small) inSampleSize = 2 }) } catch (_: Throwable) { null }
    fun clear() { folder()?.listFiles()?.forEach { it.delete() } }
}
