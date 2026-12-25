package com.goodbrainrot.app.data

import com.goodbrainrot.app.QuizType

/**
 * Pour l'enfant qui sait déjà : répondre vite rapporte trois fois plus (la lumière dorée), et ce qu'il reconnaît vite
 * plusieurs fois reçoit une médaille puis laisse sa place à du nouveau. Aller lentement ne fait jamais rien perdre.
 *
 * Du calcul pur, vérifié par QuizSpeedTest ; seuls [medals] et [record] touchent aux données de l'enfant.
 */
object QuizSpeed {
    /** Pièces et points d'une réponse trouvée pendant la lumière dorée. */
    const val GOLD = 3
    /** Réponses rapides avant la médaille. */
    const val MEDAL_AT = 3
    /** Pièces offertes avec chaque médaille. */
    const val MEDAL_COINS = 10

    /**
     * Durée de la lumière dorée : le temps d'entendre la question et de regarder les [choices] images quand on sait déjà.
     * [count] : combien d'objets il y a à compter.
     */
    fun goldMs(type: QuizType, choices: Int, band: AgeBand, count: Int = 0): Long {
        val look = 1800L + 200L * choices.coerceIn(2, 15)
        val listen = when (type) {
            QuizType.LETTER, QuizType.NUMBER, QuizType.COLOR -> 600L
            QuizType.SOUND, QuizType.INSTRUMENT, QuizType.MAMA -> 1500L
            QuizType.COUNT -> 800L + 400L * count.coerceIn(0, 10)
            else -> 0L
        }
        val age = when (band) { AgeBand.AGE_3_4 -> 1800L; AgeBand.AGE_5_6 -> 600L; else -> 0L }
        return look + listen + age
    }

    /** Réponses rapides déjà comptées pour un item que l'enfant connaît d'avant ([box] : sa boîte de révision). */
    fun start(box: Int): Int = when { box >= 4 -> MEDAL_AT - 1; box == 3 -> 1; else -> 0 }

    /** Après une réponse : une rapide compte, une lente ne change rien, une erreur fait recommencer. Une médaille reste. */
    fun next(before: Int, mistakes: Int, fast: Boolean): Int = when {
        before >= MEDAL_AT -> before
        mistakes > 0 -> 0
        fast -> before + 1
        else -> before
    }

    /**
     * Ce que le quiz peut encore demander : tout, sauf ce qui a sa médaille. S'il reste moins de [needed] items (petites
     * familles : couleurs, chiffres…), des médaillés reviennent compléter, pour ne pas reposer sans cesse les mêmes.
     */
    fun <T> active(pool: List<T>, needed: Int, hasMedal: (T) -> Boolean): List<T> {
        val (known, rest) = pool.partition(hasMedal)
        return if (rest.size >= needed) rest else rest + known.shuffled().take(needed - rest.size)
    }

    /** Un animal reconnu l'est dans tous les quiz de photos ; un cri ou un bébé, c'est une autre question. */
    fun key(type: QuizType, catKey: String, id: String, folder: String?): String {
        val family = if (type == QuizType.SOUND || type == QuizType.MAMA || type == QuizType.INSTRUMENT) catKey
            else if (type == QuizType.ANIMAL) ContentCategory.ANIMAL.folder else folder ?: catKey
        return "$family/$id".replace(':', '_').replace('|', '_')
    }

    private const val STORE = "quiz_fast"
    private fun counts(): Map<String, String> = ChildData.map(STORE)

    /** Les clés qui ont leur médaille. */
    fun medals(): Set<String> = counts().filterValues { (it.toIntOrNull() ?: 0) >= MEDAL_AT }.keys

    /** Retient la réponse donnée à [key] ; vrai si la médaille vient d'être gagnée. */
    fun record(key: String, box: Int, mistakes: Int, fast: Boolean): Boolean {
        val all = counts()
        val before = all[key]?.toIntOrNull() ?: start(box)
        val after = next(before, mistakes, fast)
        if (after.toString() != all[key]) ChildData.put(STORE to all + (key to after.toString()))
        return after >= MEDAL_AT && before < MEDAL_AT
    }
}
