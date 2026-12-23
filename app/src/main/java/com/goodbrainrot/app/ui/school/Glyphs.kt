package com.goodbrainrot.app.ui.school

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Les lettres et les chiffres à tracer, trait par trait, dans l'ordre où on les écrit (écriture scripte).
//
// Repère : y vers le bas, 0 = haut des capitales, 45 = haut des petites lettres, 100 = la ligne, 140 = bas des jambages ;
// x libre (la lettre est recentrée au dessin). Un trait par segment séparé de « | » :
//   « 8 0 L 8 100 »                 départ, puis droites
//   « … C x1 y1 x2 y2 x y »         courbe
//   « A cx cy rx ry début angle »   arc d'ellipse (degrés, 0 = à droite, 90 = en bas ; angle négatif = vers la gauche)
//   « 8 22 »                        un point, à toucher
// Du calcul pur, vérifié par GlyphsTest.
// ===========================================================================

internal object Glyphs {
    const val X_HEIGHT = 45f
    const val BASE = 100f
    const val DESCENT = 140f
    /** Écart entre deux points d'un trait. */
    const val STEP = 2f

    /** Un trait : des points réguliers ; [len] = sa longueur. Un seul point : c'est un point à poser. */
    class Stroke(val x: FloatArray, val y: FloatArray) {
        val n get() = x.size
        val dot get() = n == 1
        val len get() = (n - 1) * step
        /** Écart exact entre deux points (proche de [STEP]). */
        var step = 0f; internal set

        fun xAt(d: Float): Float = at(x, d)
        fun yAt(d: Float): Float = at(y, d)
        private fun at(a: FloatArray, d: Float): Float {
            if (n == 1) return a[0]
            val f = (d / step).coerceIn(0f, n - 1f); val i = min(f.toInt(), n - 2)
            return a[i] + (a[i + 1] - a[i]) * (f - i)
        }
    }

    class Glyph(val text: String, val strokes: List<Stroke>) {
        val left = strokes.minOf { it.x.min() }; val right = strokes.maxOf { it.x.max() }
        val top = strokes.minOf { it.y.min() }; val bottom = strokes.maxOf { it.y.max() }
        /** Petite lettre : posée entre les lignes du cahier, avec la place des hampes et des jambages. */
        val small = text[0].isLowerCase()
        /** Hauteur réservée au dessin : une petite lettre sans hampe ni jambage peut être écrite plus grand. */
        val boxTop = if (small) min(20f, top) else min(0f, top); val boxBottom = if (small) max(120f, bottom) else max(BASE, bottom)
    }

    private val cache = HashMap<String, Glyph>()
    /** Le tracé de [text] (une lettre ou un chiffre), ou null si l'appli ne sait pas l'écrire. */
    fun of(text: String): Glyph? = synchronized(cache) {
        cache[text] ?: path(text)?.let { p -> Glyph(text, p.split('|').map { parse(it) }).also { cache[text] = it } }
    }

    // ------------------------------------------------------------------------------------------ les tracés

    private const val BOWL_LEFT = "A 32 72 27 28 -35 -325"        // le rond de a, d, g, q : il part en haut à droite
    private const val BOWL_RIGHT = "A 35 72 27 28 180 360"        // le rond de b et p : il part du bâton

    private val table: Map<String, String> = mapOf(
        "A" to "38 0 L 4 100|38 0 L 72 100|17 64 L 59 64",
        "B" to "8 0 L 8 100|8 0 L 32 0 C 62 0 62 47 32 47 L 8 47|8 47 L 34 47 C 72 47 72 100 34 100 L 8 100",
        "C" to "A 44 50 42 50 -45 -270",
        "D" to "8 0 L 8 100|8 0 L 26 0 C 86 0 86 100 26 100 L 8 100",
        "E" to "8 0 L 8 100|8 0 L 60 0|8 48 L 52 48|8 100 L 62 100",
        "F" to "8 0 L 8 100|8 0 L 60 0|8 48 L 52 48",
        "G" to "A 44 50 42 50 -45 -307 L 54 57",
        "H" to "8 0 L 8 100|66 0 L 66 100|8 48 L 66 48",
        "I" to "10 0 L 10 100",
        "J" to "46 0 L 46 72 C 46 108 6 108 4 76",
        "K" to "8 0 L 8 100|62 0 L 10 54 L 64 100",
        "L" to "8 0 L 8 100 L 58 100",
        "M" to "8 0 L 8 100|8 0 L 44 66 L 80 0 L 80 100",
        "N" to "8 0 L 8 100|8 0 L 68 100 L 68 0",
        "Ñ" to "8 0 L 8 100|8 0 L 68 100 L 68 0|18 -18 C 28 -32 46 -8 58 -22",
        "O" to "A 46 50 42 50 -90 -360",
        "P" to "8 0 L 8 100|8 0 L 32 0 C 68 0 68 54 32 54 L 8 54",
        "Q" to "A 46 50 42 50 -90 -360|56 70 L 88 104",
        "R" to "8 0 L 8 100|8 0 L 32 0 C 66 0 66 50 32 50 L 8 50|32 50 L 66 100",
        "S" to "62 16 C 52 -6 8 -6 8 26 C 8 56 66 42 66 74 C 66 108 12 108 4 82",
        "T" to "36 0 L 36 100|0 0 L 72 0",
        "U" to "8 0 L 8 62 C 8 112 68 112 68 62 L 68 0",
        "V" to "2 0 L 36 100 L 70 0",
        "W" to "0 0 L 24 100 L 48 18 L 72 100 L 96 0",
        "X" to "4 0 L 66 100|66 0 L 4 100",
        "Y" to "2 0 L 34 50|66 0 L 34 50 L 34 100",
        "Z" to "4 0 L 64 0 L 4 100 L 66 100",

        "a" to "$BOWL_LEFT|59 45 L 59 100",
        "b" to "8 0 L 8 100|$BOWL_RIGHT",
        "c" to "A 34 72 28 28 -45 -270",
        "d" to "$BOWL_LEFT|59 0 L 59 100",
        "e" to "6 72 L 60 72 A 33 72 27 28 0 -315",
        "f" to "46 8 C 36 -6 20 0 20 22 L 20 100|4 45 L 40 45",
        "g" to "$BOWL_LEFT|59 45 L 59 112 C 59 148 14 146 8 124",
        "h" to "8 0 L 8 100|8 68 C 14 36 56 34 56 68 L 56 100",
        "i" to "8 45 L 8 100|8 22",
        "j" to "30 45 L 30 116 C 30 144 8 144 2 128|30 22",
        "k" to "8 0 L 8 100|48 45 L 10 76 L 50 100",
        "l" to "8 0 L 8 100",
        "m" to "8 45 L 8 100|8 66 C 12 38 46 36 46 66 L 46 100|46 66 C 50 38 84 36 84 66 L 84 100",
        "n" to "8 45 L 8 100|8 66 C 14 36 54 36 54 66 L 54 100",
        "ñ" to "8 45 L 8 100|8 66 C 14 36 54 36 54 66 L 54 100|12 26 C 20 12 36 34 48 20",
        "o" to "A 34 72 28 28 -90 -360",
        "p" to "8 45 L 8 140|$BOWL_RIGHT",
        "q" to "$BOWL_LEFT|59 45 L 59 140",
        "r" to "8 45 L 8 100|8 70 C 10 48 26 40 40 48",
        "s" to "46 56 C 38 38 8 40 8 58 C 8 76 50 68 50 84 C 50 106 12 104 4 90",
        "t" to "20 14 L 20 84 C 20 102 34 102 42 94|4 45 L 38 45",
        "u" to "8 45 L 8 78 C 8 108 52 106 54 76|54 45 L 54 100",
        "v" to "4 45 L 30 100 L 56 45",
        "w" to "2 45 L 20 100 L 40 54 L 60 100 L 78 45",
        "x" to "4 45 L 50 100|50 45 L 4 100",
        "y" to "4 45 L 32 98|58 45 L 16 140",
        "z" to "4 45 L 50 45 L 4 100 L 52 100",

        "0" to "A 36 50 32 50 -90 -360",
        "1" to "10 24 L 36 0 L 36 100",
        "2" to "6 24 C 10 -8 64 -8 62 28 C 61 52 20 78 4 100 L 66 100",
        "3" to "6 14 C 20 -8 60 -4 58 24 C 57 44 40 47 26 47 C 44 47 64 52 63 74 C 62 106 14 108 3 84",
        "4" to "42 0 L 4 68 L 70 68|50 40 L 50 100",
        "5" to "12 0 L 8 44 C 30 30 66 40 64 70 C 62 106 14 106 4 84|12 0 L 58 0",
        "6" to "52 2 C 20 12 4 46 4 70 C 4 110 64 110 64 70 C 64 38 12 36 5 66",
        "7" to "4 0 L 64 0 L 24 100",
        "8" to "55 20 C 52 -7 10 -7 10 23 C 10 50 64 46 64 75 C 64 108 4 108 4 75 C 4 46 56 50 55 20",
        "9" to "60 28 C 58 -9 4 -9 4 30 C 4 66 58 64 60 28 C 62 60 56 84 42 100",

        // les signes des calculs (dessinés, jamais tracés)
        "+" to "36 22 L 36 78|8 50 L 64 50", "−" to "8 50 L 58 50", "=" to "8 36 L 60 36|8 64 L 60 64",
        "<" to "58 18 L 8 50 L 58 82", ">" to "8 18 L 58 50 L 8 82", "?" to "10 24 C 14 -6 62 -4 58 28 C 56 46 34 50 34 70|34 96",

        "Б" to "8 0 L 8 100|8 46 L 34 46 C 70 46 70 100 34 100 L 8 100|8 0 L 58 0",
        "Г" to "8 0 L 8 100|8 0 L 56 0",
        "Д" to "24 0 C 24 50 20 66 10 82|24 0 L 62 0 L 62 82|0 100 L 0 82 L 74 82 L 74 100",
        "Ё" to "8 0 L 8 100|8 0 L 60 0|8 48 L 52 48|8 100 L 62 100|22 -22|46 -22",
        "Ж" to "44 0 L 44 100|4 0 L 40 48 L 2 100|84 0 L 48 48 L 86 100",
        "И" to "8 0 L 8 100 L 66 0 L 66 100",
        "Й" to "8 0 L 8 100 L 66 0 L 66 100|22 -28 C 26 -12 48 -12 52 -28",
        "Л" to "24 0 C 24 56 22 96 2 100|24 0 L 64 0 L 64 100",
        "П" to "8 0 L 8 100|8 0 L 64 0 L 64 100",
        "У" to "4 0 L 36 56|68 0 L 28 88 C 24 100 14 102 6 96",
        "Ф" to "44 0 L 44 100|A 44 46 40 30 -90 -360",
        "Ц" to "8 0 L 8 86 L 74 86 L 74 104|60 0 L 60 86",
        "Ч" to "8 0 L 8 34 C 8 58 40 60 60 48|60 0 L 60 100",
        "Ш" to "8 0 L 8 100 L 84 100|46 0 L 46 100|84 0 L 84 100",
        "Щ" to "8 0 L 8 86 L 94 86 L 94 104|44 0 L 44 86|80 0 L 80 86",
        "Ы" to "8 0 L 8 100|8 48 L 26 48 C 58 48 58 100 26 100 L 8 100|76 0 L 76 100",
        "Э" to "A 28 50 40 50 -135 270|30 50 L 66 50",
        "Ю" to "8 0 L 8 100|8 50 L 30 50|A 62 50 32 50 180 360",
        "Я" to "60 0 L 60 100|60 0 L 36 0 C 2 0 2 52 36 52 L 60 52|36 52 L 4 100",
        "б" to "50 2 C 20 10 6 40 6 72 C 6 108 60 108 60 72 C 60 40 14 40 7 66",
        "ё" to "6 72 L 60 72 A 33 72 27 28 0 -315|22 24|44 24",
        "ф" to "44 10 L 44 140|A 44 72 34 28 -90 -360"
    )
    /** Les lettres russes qui s'écrivent comme des lettres latines. */
    private val twins = ("АA ВB ЕE КK МM НH ОO РP СC ТT ХX аa еe оo рp сc уy хx").split(' ').associate { it.substring(0, 1) to it.substring(1) }
    /** Petites lettres russes qui sont leur capitale, en petit. */
    private const val SMALL_CAPS = "вгджзийклмнптцчшщыэюя"

    private fun path(text: String): String? {
        if (text == "З") return table["3"]
        table[text]?.let { return it }
        twins[text]?.let { t -> return table[t] }
        if (text.length == 1 && text[0] in SMALL_CAPS) return path(text.uppercase())?.let { shrink(it) }
        return null
    }

    /** Ramène une capitale entre les deux lignes des petites lettres. */
    private fun shrink(path: String): String = path.split('|').joinToString("|") { s ->
        val t = s.trim().split(' '); val out = ArrayList<String>(); var i = 0
        fun x(v: String) = (v.toFloat() * 0.72f).toString()
        fun y(v: String) = (X_HEIGHT + v.toFloat() * 0.55f).toString()
        while (i < t.size) when (t[i]) {
            "L", "C" -> out.add(t[i++])
            "A" -> { out.addAll(listOf("A", x(t[i + 1]), y(t[i + 2]), x(t[i + 3]), (t[i + 4].toFloat() * 0.55f).toString(), t[i + 5], t[i + 6])); i += 7 }
            else -> { out.add(x(t[i])); out.add(y(t[i + 1])); i += 2 }
        }
        out.joinToString(" ")
    }

    // ------------------------------------------------------------------------------------------ lecture

    private fun parse(path: String): Stroke {
        val t = path.trim().split(' '); var i = 0
        val px = ArrayList<Float>(); val py = ArrayList<Float>()
        fun f() = t[i++].toFloat()
        fun to(x: Float, y: Float) { if (px.isEmpty() || abs(px.last() - x) + abs(py.last() - y) > 0.01f) { px.add(x); py.add(y) } }
        if (t[0] != "A") to(f(), f())
        while (i < t.size) when (t[i++]) {
            "L" -> while (i < t.size && t[i][0] !in 'A'..'Z') to(f(), f())
            "C" -> {
                val x0 = px.last(); val y0 = py.last(); val x1 = f(); val y1 = f(); val x2 = f(); val y2 = f(); val x3 = f(); val y3 = f()
                for (k in 1..40) {
                    val u = k / 40f; val v = 1f - u
                    to(v * v * v * x0 + 3 * v * v * u * x1 + 3 * v * u * u * x2 + u * u * u * x3, v * v * v * y0 + 3 * v * v * u * y1 + 3 * v * u * u * y2 + u * u * u * y3)
                }
            }
            "A" -> {
                val cx = f(); val cy = f(); val rx = f(); val ry = f(); val a0 = f(); val sweep = f()
                val n = max(8, ceil(abs(sweep) / 5f).toInt())
                for (k in 0..n) { val a = (a0 + sweep * k / n) * PI.toFloat() / 180f; to(cx + rx * cos(a), cy + ry * sin(a)) }
            }
            else -> error("tracé illisible : $path")
        }
        return resample(px, py)
    }

    /** Points réguliers le long de la ligne. */
    private fun resample(px: List<Float>, py: List<Float>): Stroke {
        if (px.size == 1) return Stroke(floatArrayOf(px[0]), floatArrayOf(py[0]))
        val at = FloatArray(px.size)
        for (k in 1 until px.size) at[k] = at[k - 1] + hypot(px[k] - px[k - 1], py[k] - py[k - 1])
        val n = max(2, (at.last() / STEP).toInt() + 1); val step = at.last() / (n - 1)
        val x = FloatArray(n); val y = FloatArray(n); var s = 0
        for (k in 0 until n) {
            val d = k * step
            while (s < px.size - 2 && at[s + 1] < d) s++
            val u = ((d - at[s]) / (at[s + 1] - at[s])).coerceIn(0f, 1f)
            x[k] = px[s] + (px[s + 1] - px[s]) * u; y[k] = py[s] + (py[s + 1] - py[s]) * u
        }
        return Stroke(x, y).also { it.step = step }
    }
}

/**
 * Le doigt qui suit le modèle. Tolérant : la lumière avance tant que le doigt passe à moins de [tolerance] du trait, elle
 * attend s'il s'écarte, et l'enfant peut lever le doigt puis reprendre où il en était. Rien n'est jamais faux. Seuls
 * l'ordre et le sens sont guidés : un trait ne s'allume qu'à partir de son départ.
 */
internal class Tracer(val glyph: Glyphs.Glyph) {
    /** Trait en cours ; après le dernier : la lettre est finie. */
    var stroke = 0; private set
    /** Chemin déjà parcouru sur ce trait. */
    var done = 0f; private set
    val finished get() = stroke >= glyph.strokes.size

    /** Le doigt vient-il de se poser assez près de la lumière pour la reprendre ? */
    fun near(x: Float, y: Float, tolerance: Float): Boolean {
        val s = glyph.strokes.getOrNull(stroke) ?: return false
        // on peut aussi reprendre un peu en arrière, sur ce qui est déjà allumé
        var d = max(0f, done - BACK)
        while (d <= done + 0.01f) { if (hypot(s.xAt(d) - x, s.yAt(d) - y) <= tolerance * 1.25f) return true; d += Glyphs.STEP }
        return hypot(s.xAt(done) - x, s.yAt(done) - y) <= tolerance * 1.25f
    }

    /** Le doigt est en ([x], [y]) : renvoie vrai si le trait vient d'être terminé. */
    fun follow(x: Float, y: Float, tolerance: Float): Boolean {
        val s = glyph.strokes.getOrNull(stroke) ?: return false
        if (s.dot) return if (hypot(s.x[0] - x, s.y[0] - y) <= tolerance * 1.25f) next() else false
        var best = tolerance; var at = done
        var d = done
        while (d <= min(done + AHEAD, s.len)) {
            val gap = hypot(s.xAt(d) - x, s.yAt(d) - y)
            if (gap < best) { best = gap; at = d }
            d += Glyphs.STEP
        }
        done = at
        // un petit s'arrête souvent juste avant la fin : la lumière termine toute seule
        return if (done >= s.len - END) next() else false
    }

    private fun next(): Boolean { stroke++; done = 0f; return true }

    companion object {
        /** Avance possible d'un coup : assez pour un doigt rapide, trop peu pour sauter une boucle. */
        const val AHEAD = 28f
        const val BACK = 24f
        const val END = 7f
    }
}
