package com.goodbrainrot.app.ui.school

import com.goodbrainrot.app.data.ChildData
import kotlin.math.abs
import kotlin.random.Random

// ===========================================================================
// Les questions des activités « nombres », sans rien d'Android ni de dessin (vérifié par MathRulesTest).
// Trois niveaux par activité. Une série à deux étoiles ouvre le suivant ; une série difficile revient au précédent.
// ===========================================================================

internal enum class MathGame(val id: String) { COUNT("count"), COMPARE("compare"), SUMS("sums"), CLOCK("clock"), SHOP("shop") }

internal object MathLevels {
    const val MAX = 3
    private const val DONE = "maths_done"
    fun now(g: MathGame): Int = ChildData.int("maths_level_${g.id}", 1).coerceIn(1, MAX)
    fun done(): Set<String> = ChildData.set(DONE)
    fun key(g: MathGame, level: Int) = "${g.id}$level"

    /** Niveau de la série suivante. */
    fun after(level: Int, stars: Int): Int = (if (stars >= 2) level + 1 else if (stars <= 1) level - 1 else level).coerceIn(1, MAX)

    /** Fin d'une série : renvoie vrai si ce niveau vient d'être réussi pour la première fois. */
    fun finish(g: MathGame, level: Int, stars: Int): Boolean {
        val won = stars >= 2 && key(g, level) !in done()
        ChildData.put("maths_level_${g.id}" to after(level, stars), DONE to if (won) done() + key(g, level) else done())
        return won
    }
}

internal object MathRules {
    // ---------------------------------------------------------------- compter

    fun count(level: Int, rnd: Random, last: Int = 0): Int {
        val range = when (level) { 1 -> 11..20; 2 -> 21..50; else -> 51..100 }
        while (true) { val n = range.random(rnd); if (n != last) return n }
    }

    /** [n] et trois ou plus autres nombres qu'on peut confondre avec lui : un de plus, dix de moins, chiffres échangés… */
    fun near(n: Int, count: Int, rnd: Random, min: Int = 0, max: Int = 100): List<Int> {
        val swapped = if (n in 12..98 && n % 10 != 0) n % 10 * 10 + n / 10 else n
        val close = listOf(n + 1, n - 1, n + 10, n - 10, swapped, n + 2, n - 2).filter { it != n && it in min..max }.distinct().shuffled(rnd)
        // un proche voisin au moins, pour qu'il faille vraiment compter
        val first = close.filter { abs(it - n) == 1 }.take(1)
        val out = (first + close).distinct().take(count - 1).toMutableList()
        var d = 3
        while (out.size < count - 1) { for (c in listOf(n + d, n - d)) if (c in min..max && c !in out && out.size < count - 1) out.add(c); d++ }
        return (out + n).shuffled(rnd)
    }

    // ---------------------------------------------------------------- comparer

    /** [sign] : « < », « = » ou « > » entre [a] et [b]. [pick] : on touche le tas qui en a le plus ([more]) ou le moins. */
    class Pair2(val a: Int, val b: Int, val pick: Boolean, val more: Boolean) {
        val sign get() = if (a < b) "<" else if (a > b) ">" else "="
    }

    fun compare(level: Int, index: Int, rnd: Random): Pair2 {
        if (level == 1) {
            val a = rnd.nextInt(2, 11); var b: Int
            do { b = rnd.nextInt(1, 11) } while (b == a || abs(a - b) > 5)
            return Pair2(a, b, pick = true, more = index % 3 != 2)
        }
        if (rnd.nextInt(7) == 0) { val n = if (level == 2) rnd.nextInt(3, 21) else rnd.nextInt(20, 100); return Pair2(n, n, false, true) }
        if (level == 2) { val a = rnd.nextInt(2, 21); var b: Int; do { b = rnd.nextInt(2, 21) } while (b == a); return Pair2(a, b, false, true) }
        // les grands : souvent les mêmes chiffres échangés, ou la même dizaine
        val a = rnd.nextInt(21, 99)
        val b = when (rnd.nextInt(3)) { 0 -> a % 10 * 10 + a / 10; 1 -> a / 10 * 10 + rnd.nextInt(10); else -> rnd.nextInt(20, 100) }.let { if (it == a || it < 10) a + (if (a % 2 == 0) 1 else -1) else it }
        return Pair2(a, b, false, true)
    }

    // ---------------------------------------------------------------- plus et moins

    /** « [a] + [b] = [total] » ou « [a] − [b] = [total] » ; [hole] : ce qu'on cherche est [b], pas le résultat. */
    class Sum(val a: Int, val b: Int, val plus: Boolean, val hole: Boolean) {
        val total get() = if (plus) a + b else a - b
        val answer get() = if (hole) b else total
        fun text(shown: Boolean): String = "$a${if (plus) "+" else "−"}${if (hole && !shown) "?" else "$b"}=${if (!hole && !shown) "?" else "$total"}"
    }

    fun sum(level: Int, index: Int, rnd: Random): Sum {
        val top = if (level == 1) 10 else 20
        val low = if (level == 1) 1 else 2
        // le niveau 1 commence par des additions
        val plus = if (level == 1 && index < 3) true else if (level == 3) index % 3 != 2 else rnd.nextBoolean()
        val big = rnd.nextInt(if (level == 1) 3 else 7, top + 1)
        val part = rnd.nextInt(low, big - low + 1)
        return if (plus) Sum(big - part, part, true, hole = level == 3) else Sum(big, part, false, hole = false)
    }

    // ---------------------------------------------------------------- l'heure

    /** Une heure : [h] de 1 à 12, [m] en minutes. */
    data class Time(val h: Int, val m: Int) {
        /** Rang dans les listes de phrases « maths_times » : trois heures, trois heures et quart, et demie, moins le quart. */
        val phrase get() = (h - 1) * 4 + m / 15
        /** Angles des aiguilles, en degrés depuis midi. */
        val hourAngle get() = (h % 12) * 30f + m * 0.5f
        val minuteAngle get() = m * 6f
    }

    fun time(level: Int, rnd: Random): Time {
        val h = rnd.nextInt(1, 13)
        val m = when (level) { 1 -> 0; 2 -> if (rnd.nextInt(3) == 0) 0 else 30; else -> listOf(15, 45, 15, 45, 30, 0).random(rnd) }
        return Time(h, m)
    }

    /** Autres heures proposées : une heure à côté, les aiguilles confondues, une autre demie… */
    fun times(t: Time, level: Int, count: Int, rnd: Random): List<Time> {
        val out = LinkedHashSet<Time>()
        val minutes = when (level) { 1 -> listOf(0); 2 -> listOf(0, 30); else -> listOf(0, 15, 30, 45) }
        // la grande aiguille lue comme la petite
        val mixed = Time((t.m / 5).let { if (it == 0) 12 else it }, minutes.minBy { abs(it - t.h % 12 * 5) })
        val list = listOf(Time(t.h % 12 + 1, t.m), Time((t.h + 10) % 12 + 1, t.m), mixed) + minutes.map { Time(t.h, it) }
        for (c in list.shuffled(rnd)) if (c != t && out.size < count - 1) out.add(c)
        while (out.size < count - 1) Time(rnd.nextInt(1, 13), minutes.random(rnd)).let { if (it != t) out.add(it) }
        return (out + t).shuffled(rnd)
    }

    /** Tourne une aiguille : le doigt est à [angle] degrés. La petite garde les minutes, la grande fait passer les heures. */
    fun drag(t: Time, minuteHand: Boolean, angle: Float, step: Int): Time {
        val a = ((angle % 360f) + 360f) % 360f
        if (!minuteHand) { val h = (((a - t.m * 0.5f + 360f + 15f) % 360f) / 30f).toInt(); return Time(if (h == 0) 12 else h, t.m) }
        val m = ((a / 6f / step + 0.5f).toInt() * step) % 60
        // on passe le douze dans un sens ou dans l'autre
        val h = when { t.m >= 45 && m < 15 -> t.h % 12 + 1; t.m < 15 && m >= 45 -> (t.h + 10) % 12 + 1; else -> t.h }
        return Time(h, m)
    }

    // ---------------------------------------------------------------- la marchande

    /** Ce qu'on achète : une chose, ou deux dont il faut ajouter les prix. */
    class Basket(val prices: List<Int>) { val total get() = prices.sum() }

    fun coins(level: Int): List<Int> = if (level == 1) listOf(1, 2, 5) else listOf(1, 2, 5, 10)

    fun basket(level: Int, rnd: Random, last: Int = 0): Basket {
        while (true) {
            val b = when (level) { 1 -> Basket(listOf(rnd.nextInt(3, 11))); 2 -> Basket(listOf(rnd.nextInt(8, 21))); else -> Basket(listOf(rnd.nextInt(3, 11), rnd.nextInt(2, 11))) }
            if (b.total != last) return b
        }
    }
    /** Jamais plus de pièces sur le comptoir. */
    const val MAX_COINS = 12
}
