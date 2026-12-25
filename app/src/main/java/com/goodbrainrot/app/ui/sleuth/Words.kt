package com.goodbrainrot.app.ui.sleuth

// ===========================================================================
// Les mots des enquêtes et leurs syllabes. Un enfant qui apprend à lire n'y rencontre aucun mot qui ne soit pas ici :
// les tests vérifient chaque phrase, pour chaque tirage.
// ===========================================================================

/** Une syllabe orale, telle qu'on la voit ; [mute] : pour chaque lettre, vrai si elle ne s'entend pas. */
internal class Syllable(val text: String, val mute: BooleanArray)

/** Un morceau de phrase : un mot (avec ses syllabes), ou ce qui l'entoure (espace, point). */
internal class Bit(val text: String, val word: Boolean, val parts: List<Syllable>)

/**
 * Vocabulaire d'une langue. Écriture : syllabes séparées par des tirets, lettres muettes entre parenthèses : « cha-peau », « ta-pi(s) »,
 * « roug(e) ». Syllabes orales, comme on les frappe dans ses mains : « rouge » n'en a qu'une.
 */
internal class Lexicon(list: String) {
    private val known: Map<String, List<Syllable>> = list.split(Regex("\\s+")).filter { it.isNotEmpty() }.associate { w -> val p = w.split("-").map(::syllable); p.joinToString("") { it.text } to p }
    val size get() = known.size
    val words get() = known.keys
    private fun syllable(s: String): Syllable { val t = StringBuilder(); val m = ArrayList<Boolean>(); var on = false; for (c in s) when (c) { '(' -> on = true; ')' -> on = false; else -> { t.append(c); m.add(on) } }; return Syllable(t.toString(), m.toBooleanArray()) }

    /** Les syllabes d'un mot tel qu'il est écrit dans la phrase (majuscule, élision « d'écharpe ») ; null s'il n'est pas au vocabulaire. */
    fun parts(word: String): List<Syllable>? {
        val w = word.lowercase().replace('’', '\''); var p = known[w]
        if (p == null && w.length > 2 && w[1] == '\'') { val rest = known[w.substring(2)] ?: return null; val f = rest[0]; p = listOf(Syllable(w.substring(0, 2) + f.text, booleanArrayOf(false, false) + f.mute)) + rest.drop(1) }
        if (p == null) return null
        var i = 0; return p.map { s -> Syllable(word.substring(i, i + s.text.length), s.mute).also { i += s.text.length } }
    }
    /** Découpe une phrase ; un mot inconnu n'a qu'une syllabe (les tests l'interdisent). */
    fun read(sentence: String): List<Bit> {
        val out = ArrayList<Bit>(); var i = 0
        while (i < sentence.length) { val letter = sentence[i].isLetter(); var j = i; while (j < sentence.length && (sentence[j].isLetter() || (letter && (sentence[j] == '\'' || sentence[j] == '’'))) == letter) j++
            val t = sentence.substring(i, j); out.add(Bit(t, letter, if (letter) parts(t) ?: listOf(Syllable(t, BooleanArray(t.length))) else emptyList())); i = j }
        return out
    }
}

internal object FrenchWords {
    val LEXICON = Lexicon("""
        il el(le) a un un(e) de de(s) le la le(s) du et ni ne pa(s) en
        cha-peau é-charp(e) cou-ronn(e) fleur lu-nett(es) cham-pi-gnon feuill(e) bâ-ton
        roug(e) bleu bleu(e) ver(t) vert(e) jaun(e)
        port(e) tien(t) re-gard(e) cherch(e) ai as es(t) é-tai(t) dor-mai(s) vou-lai(s) a-jou-ter ca-ché dis-pa-ru
        sou(s) dan(s) sur der-rièr(e)
        tabl(e) ta-pi(s) pa-nier four po(t) pla-car(d) ti-roir ri-deau de-hor(s)
        gâ-teau bou-gi(es) par-don où qui ce c'es(t) j'ai n'es(t) je tu toi moi rien vu
        gre-nouill(e) chau-ssett(e) es-car-go(t) fa-rin(e) cui-llèr(e)
        la-pin chou-ett(e) hé-ri-sson ca-stor our(s) a-gneau é-cu-reuil re-nar(d) chat loutr(e) mou-ton
        pour ma mon mer-ci bra-vo
    """)
}
