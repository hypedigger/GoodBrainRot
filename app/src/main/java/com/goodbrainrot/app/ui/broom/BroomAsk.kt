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
import com.goodbrainrot.app.ui.QuizRound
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
    private val used = HashSet<String>(); private val asked = ArrayDeque<String>(); private var last: String? = null; private var n = 0; private var sum = 0; private val pools = HashMap<QuizType, List<QuizItem>>(); private val band = Profiles.current().age
    fun next(): BroomAsk {
        val i = n++; val sums = when (band) { AgeBand.AGE_3_4 -> false; AgeBand.AGE_7_PLUS -> i % 3 != 2; else -> i % 3 == 2 }
        if (sums) { val q = BroomSums.next(MathLevels.now(MathGame.SUMS), sum++, asked, Random); val c = MathRules.near(q.answer, lanes, Random).shuffled(); return BroomAsk(c.map { "$it" }, c.indexOf(q.answer), speak(q), q.text(false), null, "") }
        val type = if (i % 2 == 0) QuizType.LETTER else QuizType.NUMBER; val pool = pools.getOrPut(type) { buildPool(context, type) }; val cat = categoryKey(type); val window = AgeRules.poolSize(band, type, Stats.learnedCount(cat), lanes, pool.size)
        val r = buildRound(type, pool, window, lanes, used, cat, previousId = last); last = r.target.id; used += r.target.id
        return BroomAsk(r.choices.map { it.spoken }, r.choices.indexOf(r.target), r.target.spoken, written(type, r), cat, r.target.id)
    }
    /** Comme dans le quiz, mais la lettre est écrite en capitale, telle que l'arche la montre. */
    private fun written(type: QuizType, r: QuizRound): String = if (type == QuizType.LETTER) context.getString(R.string.quiz_find_letter, r.target.spoken) else questionText(context, type, r, Tts.canSpeak.value)
    private fun speak(q: MathRules.Sum): String = context.getString(if (q.hole) (if (q.plus) R.string.broom_say_hole else R.string.broom_say_minus) else if (q.plus) R.string.broom_say_plus else R.string.broom_say_minus, q.a, if (q.hole) q.total else q.b)
}

/**
 * Les calculs posés en vol : ceux des jeux de calcul ([MathRules.sum], au niveau de l'enfant), mais seulement ceux de cette
 * liste, pour que la voix de l'appli sache tous les dire. `scripts/make_voice_list.py` lit ces trois lignes.
 */
internal object BroomSums {
    const val PLUS = "1+2 2+1 2+2 3+1 3+2 4+1 3+3 4+2 5+1 4+3 5+2 4+4 5+3 6+2 5+5 7+3 8+3 9+2 6+6 8+4 7+5 10+4 9+5 8+8 10+7 12+3 15+5 9+9"
    const val MINUS = "3-1 4-1 4-2 5-1 5-2 6-3 7-2 8-4 9-3 10-5 11-2 12-6 12-4 13-3 14-7 15-5 16-8 17-3 18-9 20-10"
    /** « 7=10 » : sept plus combien font dix ? */
    const val HOLE = "5=7 5=8 6=10 7=10 8=10 9=11 8=12 10=13 7=14 10=15 12=15 15=20"
    private val known = (PLUS.split(" ") + MINUS.split(" ") + HOLE.split(" ")).toHashSet()
    fun key(q: MathRules.Sum) = if (q.hole) "${q.a}=${q.total}" else if (q.plus) "${q.a}+${q.b}" else "${q.a}-${q.b}"

    /** Un calcul du niveau [level] que la voix connaît ; [last] : les derniers posés, qui ne reviennent pas tout de suite. */
    fun next(level: Int, index: Int, last: ArrayDeque<String>, rnd: Random): MathRules.Sum {
        while (true) {
            val q = MathRules.sum(level, index, rnd); val k = key(q)
            if (k !in known || k in last) continue
            last.addLast(k); if (last.size > 6) last.removeFirst(); return q
        }
    }
}
