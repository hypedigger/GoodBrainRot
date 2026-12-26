package com.goodbrainrot.app.ui.words

import java.nio.ByteBuffer

/**
 * Le dictionnaire d'une langue : un graphe de lettres en lecture seule, écrit par scripts/build_word_lists.py
 * (qui en décrit le format). Chercher un mot ne crée aucun objet ; chercher tous les mots d'un plateau suit le graphe
 * en même temps que les tuiles, et s'arrête dès qu'aucun mot ne commence ainsi.
 *
 * Les mots y sont en minuscules, sans accents (seuls le ñ espagnol et le й russe sont des lettres à part).
 *
 * [common] : les mots courants, dans un graphe à part (autre source, autre licence : voir CREDITS-ASSETS.md). C'est lui qui dit
 * lesquels un enfant connaît, quelles lettres tombent souvent et ce qu'elles valent.
 */
class WordBook(bytes: ByteArray, common: ByteArray? = null) {
    val known: WordBook? = common?.let { WordBook(it) }
    /** Les lettres de la langue, dans l'ordre alphabétique. */
    val letters: CharArray
    /** Fréquence de chaque lettre dans les mots que tout le monde connaît. */
    val weight: IntArray
    /** Ce que vaut chaque lettre, de 1 (très courante) à 9 (très rare). */
    val points: IntArray
    val vowel: BooleanArray
    private val edges: IntArray

    init {
        val b = ByteBuffer.wrap(bytes)
        require(b.int == MAGIC) { "not a word book" }
        val n = b.int; letters = CharArray(n); weight = IntArray(n); points = IntArray(n); vowel = BooleanArray(n)
        for (i in 0 until n) { letters[i] = b.char; weight[i] = b.get().toInt() and 255; points[i] = b.get().toInt(); vowel[i] = b.get() != 0.toByte() }
        edges = IntArray(b.int); b.asIntBuffer().get(edges)
        known?.let { k -> require(k.letters.contentEquals(letters)); k.weight.copyInto(weight); k.points.copyInto(points) }
    }

    private val index = letters.withIndex().associate { it.value to it.index }
    fun letter(c: Char): Int = index[c] ?: -1

    /** Cherche [letter] parmi les flèches du nœud [node] ([ROOT] pour commencer) ; -1 : aucun mot ne continue ainsi. */
    fun step(node: Int, letter: Int): Int {
        if (node < 0) return -1
        var i = node
        while (true) { val e = edges[i]; if (e ushr 27 == letter) return i; if (e ushr 26 and 1 == 1) return -1; i++ }
    }
    /** Le mot qui s'arrête sur cette flèche : 0 aucun, 1 accepté, et dans [known] 2 connu de presque tous, 3 connu des enfants. */
    fun level(edge: Int): Int = if (edge < 0) 0 else edges[edge] ushr 24 and 3
    /** Le nœud où mène cette flèche ; -1 : rien après. */
    fun next(edge: Int): Int = if (edge < 0) -1 else (edges[edge] and 0xFFFFFF).let { if (it == 0) -1 else it }

    /** 0 : pas un mot ; sinon sa familiarité, de 1 à 3. */
    fun level(word: CharSequence): Int {
        known?.level(word)?.let { if (it > 0) return it }
        var node = ROOT; var e = -1
        for (c in word) { e = step(node, letter(c)); if (e < 0) return 0; node = next(e) }
        return level(e)
    }
    operator fun contains(word: String): Boolean = level(word) > 0

    companion object {
        const val ROOT = 0
        private const val MAGIC = 0x47425731 // « GBW1 »
    }
}
