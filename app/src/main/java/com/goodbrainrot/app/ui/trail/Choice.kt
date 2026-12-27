package com.goodbrainrot.app.ui.trail

/** Le choix entre les trois suspects : ce qui se passe quand l'enfant en montre un, où qu'ils soient dessinés. */
internal class Choice(private val st: TrailStage) {
    val plan = st.plan; private val misses = Misses(st)
    /** Temps depuis la bonne réponse ; négatif : pas encore. */
    var won = -1f; private set
    val glow get() = misses.glow && won < 0f
    fun pick(i: Int): Boolean {
        st.name(plan.suspects[i].letter); if (i == plan.culprit) { won = 0f; st.cue(Noise.PEEP); return true }
        misses.miss(plan.joker.letter); if (misses.n == 1) st.say(Line.WRONG); return false
    }
    fun step(dt: Float) { if (won < 0f) return; val a = won; won += dt; if (a < 1.4f && won >= 1.4f) st.say(Line.WHY) }
}
