package com.goodbrainrot.app.ui.mine

import kotlin.random.Random

// ===========================================================================
// « Mine de rien » — le carnet des trouvailles : quels os, quels fossiles l'enfant a déjà, et lesquels cacher dans la prochaine galerie.
// Les os d'un même animal viennent ensemble : le squelette en cours se termine avant d'en commencer un autre. Calcul pur.
// ===========================================================================
internal class MineBook(bones: IntArray, var fossils: Int) {
    /** Un nombre par animal, un bit par morceau. */
    val bones = IntArray(MineBones.DINOS) { bones.getOrElse(it) { 0 } and MineBones.ALL }

    fun has(what: Int) = bones[what / MineBones.PARTS] shr (what % MineBones.PARTS) and 1 == 1
    fun whole(dino: Int) = bones[dino] == MineBones.ALL
    /** Nombre de squelettes finis. */
    val done get() = (0 until MineBones.DINOS).count { whole(it) }
    /** Celui qu'on montre : en cours, sinon le dernier fini. */
    val shown: Int get() { val i = (0 until MineBones.DINOS).firstOrNull { !whole(it) } ?: return MineBones.DINOS - 1; return if (bones[i] == 0 && i > 0) i - 1 else i }

    /** Garde un os ; vrai si c'est le dernier de son squelette. Le retrouver une seconde fois ne change rien. */
    fun keep(what: Int): Boolean { val d = what / MineBones.PARTS; val was = whole(d); bones[d] = bones[d] or (1 shl what % MineBones.PARTS); return !was && whole(d) }
    fun keepFossil(i: Int) { fossils = fossils or (1 shl i) }

    /** Les os à cacher dans la prochaine galerie : [n] morceaux qui manquent, du même animal. */
    fun hide(n: Int, rnd: Random): IntArray { val d = (0 until MineBones.DINOS).firstOrNull { !whole(it) } ?: return IntArray(0); return (0 until MineBones.PARTS).filter { bones[d] shr it and 1 == 0 }.shuffled(rnd).take(n).map { d * MineBones.PARTS + it }.toIntArray() }
    fun hideFossil(rnd: Random): IntArray { val l = (0 until MineKinds.FOSSILS).filter { fossils shr it and 1 == 0 }; return if (l.isEmpty()) IntArray(0) else intArrayOf(l[rnd.nextInt(l.size)]) }

    override fun toString() = bones.joinToString(",")
    companion object {
        fun read(bones: String?, fossils: Int) = MineBook((bones ?: "").split(",").map { it.trim().toIntOrNull() ?: 0 }.toIntArray(), fossils and ((1 shl MineKinds.FOSSILS) - 1))
    }
}
