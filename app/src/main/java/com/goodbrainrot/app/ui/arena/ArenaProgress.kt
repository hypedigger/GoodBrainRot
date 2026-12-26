package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.forest.*
import android.content.Context
import androidx.annotation.StringRes
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.data.shows
import com.goodbrainrot.app.ui.QUIZ_PAGES
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.buildPool
import com.goodbrainrot.app.ui.categoryKey

/** Ce que l'enfant actif garde d'un match à l'autre. */
internal object ArenaProgress {
    private const val BUDDY = "arena_buddy"; private const val GAMES = "arena_games"; private const val WINS = "arena_wins"; private const val GRADE = "arena_grade"
    private const val LOSSES = "arena_losses"; private const val ORDER = "arena_order"; private const val SEEN = "arena_seen"; private const val GROWN = "arena_grown"

    var buddy: Buddy
        get() = ChildData.text(BUDDY)?.let { Buddy.decode(it) } ?: Buddy.FIRST
        set(v) = ChildData.put(BUDDY to v.encode())
    val games: Int get() = ChildData.int(GAMES, 0)
    val wins: Int get() = ChildData.int(WINS, 0)
    val losses: Int get() = ChildData.int(LOSSES, 0)
    val grade: Float get() = ChildData.text(GRADE)?.toFloatOrNull() ?: ArenaHelp.of(Profiles.current().age).start
    var order: List<Power>
        get() = (ChildData.text(ORDER) ?: "").split(",").mapNotNull { Power.of(it) }
        set(v) = ChildData.put(ORDER to v.joinToString(",") { it.key })
    /** Pouvoirs (« clé/niveau ») déjà fêtés, et taille déjà vue. */
    val seen: Set<String> get() = ChildData.set(SEEN)
    val grown: Int get() = ChildData.int(GROWN, 0)
    fun celebrated(l: Learning) = ChildData.put(SEEN to l.known.map { "${it.key}/${l.level(it)}" }.toSet(), GROWN to l.growth)

    fun finish(won: Boolean, margin: Float) = ChildData.put(GAMES to games + 1, WINS to wins + (if (won) 1 else 0), LOSSES to (if (won) 0 else losses + 1), GRADE to ArenaRules.regrade(grade, won, margin))

    /** Un match sur cinq est un grand rendez-vous : le rival porte la couronne. */
    val boss: Boolean get() = games % 5 == 4

    fun learning(context: Context): Learning {
        val mixed = Stats.learnedKeys(categoryKey(QuizType.IMG_MIXED)); val songs = Settings.learnedSongs().size
        val words = Power.LEARNT.associateWith { p ->
            val q = p.quiz ?: return@associateWith songs
            val own = Stats.learnedKeys(categoryKey(q))
            if (mixed.isEmpty() || !q.name.startsWith("IMG_")) own.size else { val ids = buildPool(context, q).map { it.id }.toSet(); (own + mixed.filter { it in ids }).size }
        }
        return Learning(words, Stats.totalLearned() + 2 * songs)
    }
    /** Le quiz (ou les leçons de musique) qui apprend ce pouvoir est montré à cet enfant. */
    fun shown(p: Power): Boolean = !p.innate && Profiles.current().shows(p.route)
}

internal val Power.route: String get() = if (quiz == null) Routes.LEARN else QUIZ_PAGES.first { it.type == quiz }.route
@get:StringRes internal val Power.lesson: Int get() = if (quiz == null) R.string.activity_learn else QUIZ_PAGES.first { it.type == quiz }.titleRes
/** Le pouvoir porte l'image de son quiz : c'est ainsi qu'on reconnaît d'où il vient. */
internal val Power.icon: Int get() = when (this) {
    Power.START -> R.drawable.ic_star; Power.LETTERS -> R.drawable.ic_hub_guess; Power.NUMBERS -> R.drawable.ic_numbers; Power.RAINBOW -> R.drawable.ic_palette; Power.SHAPES -> R.drawable.ic_shape; Power.TWINS -> R.drawable.ic_abacus
    Power.SHOUT -> R.drawable.ic_hub_listen; Power.GIANT -> R.drawable.ic_lion; Power.BUMPER -> R.drawable.ic_car; Power.DINO -> R.drawable.ic_dino; Power.FLOWER -> R.drawable.ic_flower; Power.DANCE -> R.drawable.ic_drum
    Power.GLOBE -> R.drawable.ic_flags; Power.FOAM -> R.drawable.ic_jobs; Power.HUG -> R.drawable.ic_chick; Power.LULLABY -> R.drawable.ic_learn; Power.SNOW -> R.drawable.ic_snowball
}
@get:StringRes internal val Power.label: Int get() = when (this) {
    Power.START -> R.string.arena_p_spin; Power.LETTERS -> R.string.arena_p_letters; Power.NUMBERS -> R.string.arena_p_numbers; Power.RAINBOW -> R.string.arena_p_rainbow; Power.SHAPES -> R.string.arena_p_shapes; Power.TWINS -> R.string.arena_p_twins
    Power.SHOUT -> R.string.arena_p_shout; Power.GIANT -> R.string.arena_p_giant; Power.BUMPER -> R.string.arena_p_bumper; Power.DINO -> R.string.arena_p_dino; Power.FLOWER -> R.string.arena_p_flower; Power.DANCE -> R.string.arena_p_dance
    Power.GLOBE -> R.string.arena_p_globe; Power.FOAM -> R.string.arena_p_foam; Power.HUG -> R.string.arena_p_hug; Power.LULLABY -> R.string.arena_p_lullaby; Power.SNOW -> R.string.arena_p_snow
}
@get:StringRes internal val Kind.label: Int get() = when (this) {
    Kind.TUFT -> R.string.arena_k_tuft; Kind.SPROUT -> R.string.arena_k_sprout; Kind.CYCLO -> R.string.arena_k_cyclo; Kind.FLOP -> R.string.arena_k_flop; Kind.PLATES -> R.string.arena_k_plates
    Kind.CREST -> R.string.arena_k_crest; Kind.CLOUD -> R.string.arena_k_cloud; Kind.PRANCE -> R.string.arena_k_prance; Kind.DROP -> R.string.arena_k_drop; Kind.ASTRO -> R.string.arena_k_astro; Kind.YETI -> R.string.arena_k_yeti
}
