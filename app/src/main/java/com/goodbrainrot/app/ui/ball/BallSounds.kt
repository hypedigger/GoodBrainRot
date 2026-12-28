package com.goodbrainrot.app.ui.ball

import com.goodbrainrot.app.audio.Sfx
import kotlin.math.pow
import kotlin.random.Random

/**
 * Ce qu'on entend quand un objet se colle à la boule : le bruit de sa matière, posé sur une note. Une suite de prises monte
 * une gamme, si bien qu'en roulant on joue un air. Sons fabriqués par scripts/make_ball_sounds.py.
 */
internal object BallSounds {
    const val PREFIX = "rl_"
    private const val TAKES = 3
    /** Demi-tons de la gamme, puis une ronde dans l'aigu quand la suite continue (le lecteur ne transpose que d'une octave). */
    private val RISE = intArrayOf(0, 2, 4, 7, 9, 12); private val ROUND = intArrayOf(9, 7, 9, 12, 4, 7, 12, 9)
    /** Matières au son déjà haut perché, ou feutré : une quarte plus bas, elles se mêlent mieux aux autres. */
    private val LOW = setOf("wood", "bounce", "plush", "paper")
    val SOLO = setOf("xylophone", "guitar", "piano", "drum")

    private val FAMILY: Map<String, String> = buildMap {
        fun all(family: String, ids: String): Unit = ids.split(' ').forEach { put(it, family) }
        all("pearl", "marble button bauble ladybug star shell moonlet sphere")
        all("wood", "die pencil block crate barrel bench sled deckchair fence coal")
        all("glass", "cup lantern lamp")
        all("metal", "hydrant mailbox bicycle motorbike car police ambulance bus firetruck truck tractor helicopter")
        all("fruit", "cherry strawberry apple watermelon candy mushroom icecream pumpkin carrot")
        all("plush", "heart mouse hen cat rabbit hedgehog teddy dog sheep pig goat cow horse reindeer firefighter clown duckling penguin snail tophat scarf")
        all("paper", "book gift popcorn eraser")
        all("leaf", "tulip daisy sunflower flowerpot butterfly bush tree roundtree fir palm hay corn grass hilltree hillfir")
        all("snow", "snowflake snowman sandcastle cloud")
        all("bounce", "football balloons cone bucket parasol")
        all("big", "stand boat rocket train tent fountain carousel house bighouse shop chalet windmill church bigtop tower bigfir wheel castle lighthouse barn")
        for (s in SOLO) put(s, s)
    }
    private val last = HashMap<String, Int>()

    fun family(kind: Int, book: KindBook = BallKinds): String = family(book.ALL[kind].id)
    fun family(id: String): String = FAMILY[id] ?: "pearl"
    fun known(id: String) = id in FAMILY
    fun keys(): List<String> = FAMILY.values.distinct().flatMap { f -> if (f in SOLO) listOf(PREFIX + f) else (1..TAKES).map { "$PREFIX${f}_$it" } } + (PREFIX + "grow")

    /** Demi-tons au-dessus de la note de base, pour la [combo]-ième prise d'affilée. */
    fun step(combo: Int): Int = if (combo < RISE.size) RISE[combo] else ROUND[(combo - RISE.size) % ROUND.size]
    fun rate(family: String, combo: Int): Float = when (family) { in SOLO, "big" -> 1f; else -> 2f.pow((step(combo) - (if (family in LOW) 5 else 0)) / 12f) }

    fun load() = Sfx.prefer(PREFIX)
    fun pick(kind: Int, combo: Int, book: KindBook = BallKinds) {
        val f = family(kind, book)
        // jamais deux fois de suite la même prise
        val key = if (f in SOLO) PREFIX + f else { var n = 1 + Random.nextInt(TAKES); if (n == last[f]) n = n % TAKES + 1; last[f] = n; "$PREFIX${f}_$n" }
        Sfx.playEx(key, if (f in SOLO || f == "big") 0.70f else 0.58f, rate(f, combo))
    }
    fun grow() { Sfx.playEx(PREFIX + "grow", 0.90f, priority = 3) }
}
