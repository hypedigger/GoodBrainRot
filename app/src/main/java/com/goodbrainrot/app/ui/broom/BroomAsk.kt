package com.goodbrainrot.app.ui.broom

import android.content.Context
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.data.Stats
import com.goodbrainrot.app.ui.QuizItem
import com.goodbrainrot.app.ui.buildPool
import com.goodbrainrot.app.ui.buildRound
import com.goodbrainrot.app.ui.categoryKey
import com.goodbrainrot.app.ui.questionText
import com.goodbrainrot.app.ui.school.MathGame
import com.goodbrainrot.app.ui.school.MathLevels
import com.goodbrainrot.app.ui.school.MathRules
import kotlin.random.Random

/** Une question des arches : les signes à montrer, la place du bon, ce qui est dit et ce qui est écrit. */
internal class BroomAsk(val signs: List<String>, val good: Int, val said: String, val text: String, private val cat: String?, private val id: String) {
    /** La réponse compte dans les progrès de l'enfant, comme celle d'un quiz. */
    fun answered(right: Boolean) { if (cat != null) Stats.recordAnswer(cat, id, right) }
}

/** Les questions viennent des quiz et des jeux de calcul de l'appli, avec leurs niveaux : lettres, chiffres, petites sommes. */
internal class BroomAsker(private val context: Context, private val lanes: Int) {
    private val used = HashSet<String>(); private var last: String? = null; private var n = 0; private val pools = HashMap<QuizType, List<QuizItem>>(); private val band = Profiles.current().age
    fun next(): BroomAsk {
        val i = n++; val sums = when (band) { AgeBand.AGE_3_4 -> false; AgeBand.AGE_7_PLUS -> i % 3 != 2; else -> i % 3 == 2 }
        if (sums) { val q = MathRules.sum(MathLevels.now(MathGame.SUMS), i, Random); val c = MathRules.near(q.answer, lanes, Random).shuffled(); return BroomAsk(c.map { "$it" }, c.indexOf(q.answer), speak(q), q.text(false), null, "") }
        val type = if (i % 2 == 0) QuizType.LETTER else QuizType.NUMBER; val pool = pools.getOrPut(type) { buildPool(context, type) }; val cat = categoryKey(type); val window = AgeRules.poolSize(band, type, Stats.learnedCount(cat), lanes, pool.size)
        val r = buildRound(type, pool, window, lanes, used, cat, previousId = last); last = r.target.id; used += r.target.id
        return BroomAsk(r.choices.map { it.spoken }, r.choices.indexOf(r.target), r.target.spoken, questionText(context, type, r, Tts.canSpeak.value), cat, r.target.id)
    }
    private fun speak(q: MathRules.Sum): String = context.getString(if (q.hole) (if (q.plus) R.string.broom_say_hole else R.string.broom_say_minus) else if (q.plus) R.string.broom_say_plus else R.string.broom_say_minus, q.a, if (q.hole) q.total else q.b)
}
