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
internal class Lexicon(list: String, /** La voix sait-elle dire les syllabes une à une ? Sinon elle dit le mot entier. */ val chant: Boolean = true) {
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
        il el(le) el(les) a un un(e) de de(s) le la le(s) du et ni ne pa(s) en
        cha-peau é-charp(e) cou-ronn(e) fleur fleur(s) lu-nett(es) cham-pi-gnon feuill(e) bâ-ton
        roug(e) bleu bleu(e) ver(t) vert(e) jaun(e)
        port(e) tien(t) re-gard(e) cherch(e) ai es(t) son(t) é-tai(t) dor-mai(s) dor-mai(t) dor(t) vou-lai(s) a-jou-ter ca-ché dis-pa-ru
        sou(s) dan(s) sur der-rièr(e) i-ci de-hor(s) par-tou(t) mai(s)
        tabl(e) ta-pi(s) pa-nier four po(t) pla-car(d) ti-roir ri-deau
        napp(e) caiss(e) ton-neau ban(c) sac arbr(e) lug(e) seau sa-pin boît(e) bon-ne(t) bon-ne(ts) ni(d)
        mall(e) cous-sin livr(e) livr(es) fe-nêtr(e) pierr(e) pui(ts) trou barqu(e) pon-ton fi-le(t) ro-seau(x)
        gâ-teau bou-gi(es) par-don où qui que c'es(t) ce ce(t) cett(e) j'ai n'es(t) j'en n'y je tu toi me vu rien y
        gre-nouill(e) chaus-sett(e) chaus-sett(es) es-car-go(t) fa-rin(e) cuil-lèr(e) sou-ri(s) pa-pil-lon pois-son pois-son(s) ca-nar(d) neig(e)
        la-pin chou-ett(e) hé-ris-son cas-tor ours é-cu-reuil re-nar(d) cha(t) loutr(e) mou-ton far-ceur
        ca-rott(es) cro-qu(e) cro-qué(es) fai(t) fai(s) fai-sai(t) a-vec flût(es) soup(e) ne(z) mang(e)
        per-du(e) froi(d) a-vai(t) a-vai(ent) oi-seau(x) bon-homm(e) pe-ti(ts) leur
        dou-dou par-ti sèch(e) jou(e) pri(s) bain sen-tai(t) lui don-né
        cloch(e) mi-nui(t) sonn(e) nui(t) do(s) son gratt(e) faim ma mon me(s) bross(e) tom-bé(e) frott(e) cord(e) pour-quoi
        lan-tern(es) é-teint(es) tou(t) tous noir plu(s) lu-mièr(e) soir li-sai(t) vo-lai(t) lir(e) li(s) li(t) fin trop beau
        peint man-teau rêv(e) prin-tem(ps)
        fan-tôm(e) é-tan(g) dans(e) dan-ser eau dra(p) ven(t) chaus-son(s) j'ap-pren(ds) sui(s) ti-mid(e)
        lettr(e) san(s) nom é-cri(t) é-crir(e) ou-bli-é pour lun(e) vou(s) cra-yon
        à en-ver(s) com-men(t) têt(e) ba(s) li(t) yeu(x) fer-mé(s) peu(t) êtr(e) drôl(e)
        seul(es) manqu(e) ma-rion-nett(es) von(t) par-ler
        per-sonn(e) mond(e) fêt(e) ton ca-deau nou(s) é-tion(s) ca-ché(s) trouv(es)
    """)
}
