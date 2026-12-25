package com.goodbrainrot.app.ui.hunt

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/** Une image droite, telle qu'on la voit à l'écran ; [px] en ARGB. */
internal class Photo(val w: Int, val h: Int, val px: IntArray = IntArray(w * h))

/** Les couleurs demandées. [key] est enregistré : ne pas le changer. Les six premières font l'arc-en-ciel. */
internal enum class Hue(val key: String, val argb: Long) {
    RED("red", 0xFFE0362F), ORANGE("orange", 0xFFF58A1F), YELLOW("yellow", 0xFFFFD02E), GREEN("green", 0xFF3FAE4C),
    BLUE("blue", 0xFF2F7FE0), PURPLE("purple", 0xFF8A4FC4), PINK("pink", 0xFFF47FB2), BROWN("brown", 0xFF8A5530);

    companion object {
        val RAINBOW = listOf(RED, ORANGE, YELLOW, GREEN, BLUE, PURPLE)
        fun of(key: String?): Hue? = entries.firstOrNull { it.key == key }
    }
}

/** Clair, foncé, ou ni l'un ni l'autre avec certitude. */
internal enum class Tone { LIGHT, PLAIN, DARK }

/**
 * Ce que montre le viseur. [name] : la couleur, seulement quand elle ne fait aucun doute. Sinon [maybe] donne les deux noms entre
 * lesquels elle hésite, ou rien (blanc, gris, noir, beige, image trop sombre, plusieurs couleurs mêlées). [rgb] : la teinte lue.
 */
internal class Reading(val name: Hue?, val tone: Tone, val maybe: Pair<Hue, Hue>?, val rgb: Int, val dim: Boolean = false)

/** Une couleur dans l'espace OKLab, où un même écart se voit autant partout. */
internal class Lab(val l: Float, val a: Float, val b: Float) {
    /** Vivacité et teinte ne changent pas quand l'objet est à l'ombre : seule la clarté [l] baisse. */
    val vivid get() = if (l < 0.02f) 0f else hypot(a, b) / l
    val hue: Float get() { val d = Math.toDegrees(atan2(b, a).toDouble()).toFloat(); return if (d < 0f) d + 360f else d }

    companion object {
        /** Depuis du rouge, vert, bleu linéaires. */
        fun of(r: Float, g: Float, b: Float): Lab {
            val l = cbrt(0.41222147f * r + 0.53633254f * g + 0.05144599f * b); val m = cbrt(0.21190350f * r + 0.68069955f * g + 0.10739696f * b); val s = cbrt(0.08830246f * r + 0.28171884f * g + 0.62997870f * b)
            return Lab(0.21045426f * l + 0.79361779f * m - 0.00407205f * s, 1.97799850f * l - 2.42859221f * m + 0.45059371f * s, 0.02590404f * l + 0.78277177f * m - 0.80867577f * s)
        }
        fun of(argb: Int, light: Light = Light.NONE) = of(LINEAR[(argb shr 16) and 255] * light.r, LINEAR[(argb shr 8) and 255] * light.g, LINEAR[argb and 255] * light.b)
        val LINEAR = FloatArray(256) { val c = it / 255f; if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f) }
        fun gamma(x: Float): Int { val c = x.coerceIn(0f, 1f); return ((if (c <= 0.0031308f) c * 12.92f else 1.055f * c.pow(1f / 2.4f) - 0.055f) * 255f + 0.5f).toInt() }
    }
}

/**
 * Ce qu'il faut multiplier à l'image pour que le blanc de la pièce redevienne blanc ; [white] : la clarté de ce blanc. [doubt] :
 * de 0 (du blanc bien visible) à 1 (rien de blanc dans l'image : la correction n'est qu'une supposition).
 */
internal class Light(val r: Float, val g: Float, val b: Float, val white: Float = 1f, val warm: Float = 0f, val doubt: Float = 0f) {
    /** La même correction, en partie seulement. */
    fun part(k: Float) = Light(r.pow(k), g.pow(k), b.pow(k), white, warm * k, doubt)
    companion object { val NONE = Light(1f, 1f, 1f) }
}

/**
 * La couleur de l'éclairage. L'appareil photo corrige déjà le gros ; il reste souvent du jaune le soir sous une lampe et du bleu à
 * l'ombre. On cherche, sur la ligne qui va de l'ombre à la lampe, la lumière qui rend blancs ou gris le plus de points clairs de
 * l'image (murs, plafond, papier). Un mur rouge n'est sur cette ligne nulle part : il ne trompe personne.
 */
internal object Lamp {
    private const val WARM_R = 0.80f; private const val WARM_B = -1.27f      // une ampoule à filament, sans aucune correction
    private const val FROM = -0.36f; private const val TO = 0.72f; private const val STEPS = 27
    private const val NEAR = 0.075f

    /** [p] : une petite image (une centaine de points de côté) ; ([ax], [ay], [ar]) : le viseur, dont la couleur ne compte pas. */
    fun guess(p: Photo, ax: Float, ay: Float, ar: Float): Light {
        val aim = Aim.read(p, ax, ay, ar)
        val n = p.w * p.h; val lr = FloatArray(n); val lb = FloatArray(n); val w = FloatArray(n); var k = 0
        val bright = IntArray(256); var seen = 0
        for (i in 0 until n) { val c = p.px[i]; bright[luma(c)]++; seen++ }
        var top = 255; var over = 0; while (top > 1 && over < seen * 0.03f) over += bright[top--]
        val white = (top / 255f).coerceIn(0.10f, 1f)
        val step = if (n > 9000) 2 else 1
        // la teinte de l'objet visé, si elle est vive : ses points ne disent rien de la lumière
        val av = aim != null && aim.lab.vivid > 0.15f; val aa = if (aim != null) atan2(aim.lab.b, aim.lab.a) else 0f
        var i = 0
        while (i < n) {
            val x = i % p.w; val y = i / p.w; val c = p.px[i]; val r = (c shr 16) and 255; val g = (c shr 8) and 255; val b = c and 255
            i += step
            if (max(r, max(g, b)) > 250 || g < 14 || r < 6 || b < 3) continue
            if (hypot(x + 0.5f - ax, y + 0.5f - ay) < ar * 1.25f) continue
            val rl = Lab.LINEAR[r]; val gl = Lab.LINEAR[g]; val bl = Lab.LINEAR[b]
            if (av) { val q = Lab.of(rl, gl, bl); if (q.vivid > 0.10f && abs(turn(atan2(q.b, q.a) - aa)) < 0.35f) continue }
            val v = min(1f, luma(c) / 255f / white)
            // (une table en bois n'est pas un mur blanc sous une lampe : ce qui est sombre compte peu)
            lr[k] = ln(rl / gl); lb[k] = ln(bl / gl); w[k] = v * v * v * ((luma(c) - 105f) / 85f).coerceIn(0.06f, 1f); k++
        }
        val need = n / step * 0.012f; var best = 0f; var at = 0f; var tint = 0f; var plain = 0f
        for (s in 0 until STEPS) for (q in -1..1) {
            val t = FROM + (TO - FROM) * s / (STEPS - 1); val e = q * 0.07f; val cr = WARM_R * t + e; val cb = WARM_B * t + e
            var sum = 0f; for (j in 0 until k) { val dr = lr[j] - cr; val db = lb[j] - cb; val d = (dr * dr + db * db) / (NEAR * NEAR); if (d < 9f) sum += w[j] * exp(-d / 2f) }
            // plus une lumière est loin du blanc, plus il faut de preuves
            val far = if (t > 0f) t / 0.42f else t / 0.30f; val score = (sum + need * 0.5f) * exp(-far * far / 2f) * (if (q == 0) 1f else 0.80f)
            if (score > best) { best = score; at = t; tint = e; plain = sum }
        }
        val sure = ((plain - need) / (need * 9f)).coerceIn(0f, 1f); val lw = cbrt(Lab.LINEAR[top.coerceIn(0, 255)])
        // sans blanc à l'image, on suppose une photo ordinaire, bien exposée
        return make(at * sure, tint * sure, max(lw, 0.86f - 0.20f * sure).coerceAtMost(1f), 1f - sure)
    }
    /** La lumière de réchauffement [t] : 0 le jour, positif sous une lampe, négatif à l'ombre. */
    fun make(t: Float, tint: Float = 0f, white: Float = 1f, doubt: Float = 0f): Light {
        val r = exp(-(WARM_R * t + tint)); val b = exp(-(WARM_B * t + tint)); val y = 1f / (0.2126f * r + 0.7152f + 0.0722f * b)      // (la clarté d'ensemble ne change pas)
        return Light(r * y, y, b * y, white, t, doubt)
    }
    private fun luma(c: Int) = (((c shr 16) and 255) * 54 + ((c shr 8) and 255) * 183 + (c and 255) * 19) shr 8
    private fun turn(d: Float): Float { var x = d; while (x > 3.1416f) x -= 6.2832f; while (x < -3.1416f) x += 6.2832f; return x }

    /** La lumière change en douceur d'une image à l'autre : un objet qui remplit soudain l'image ne la fait pas basculer. */
    fun blend(old: Light?, new: Light, k: Float): Light = if (old == null) new else
        Light(mix(old.r, new.r, k), mix(old.g, new.g, k), mix(old.b, new.b, k), mix(old.white, new.white, k), mix(old.warm, new.warm, k), mix(old.doubt, new.doubt, k))
    private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
}

/** La couleur qui domine dans le viseur : [part] des points la partagent. Un reflet, une ombre ou un petit motif ne la changent pas. */
internal class Aim(val lab: Lab, val rgb: Int, val part: Float) {
    companion object {
        fun read(p: Photo, ax: Float, ay: Float, ar: Float, light: Light = Light.NONE): Aim? {
            val x0 = max(0, (ax - ar).toInt()); val x1 = min(p.w - 1, (ax + ar).toInt()); val y0 = max(0, (ay - ar).toInt()); val y1 = min(p.h - 1, (ay + ar).toInt())
            val step = max(1, sqrt(ar * ar * 3.1f / 260f).toInt()); val u = ArrayList<FloatArray>(300)
            for (y in y0..y1 step step) for (x in x0..x1 step step) {
                val dx = x + 0.5f - ax; val dy = y + 0.5f - ay; if (dx * dx + dy * dy > ar * ar) continue
                val c = p.px[y * p.w + x]; val q = Lab.of(c, light); val k = max(q.l, 0.10f)
                // les points tout blancs d'un reflet pèsent moins
                val burnt = min((c shr 16) and 255, min((c shr 8) and 255, c and 255)) > 244
                u += floatArrayOf(q.l, q.a / k, q.b / k, if (burnt) 0.35f else 1f, ((c shr 16) and 255).toFloat(), ((c shr 8) and 255).toFloat(), (c and 255).toFloat())
            }
            if (u.size < 12) return null
            fun near(o: FloatArray, q: FloatArray): Boolean { val a = o[1] - q[1]; val b = o[2] - q[2]; val l = (o[0] - q[0]) * 0.28f; return a * a + b * b + l * l < R2 }
            var best: FloatArray? = null; var most = 0f; var all = 0f; for (q in u) all += q[3]
            for (i in u.indices step 2) { val o = u[i]; var s = 0f; for (q in u) if (near(o, q)) s += q[3]; if (s > most) { most = s; best = o } }
            val o = best ?: return null; val m = FloatArray(7)
            for (q in u) if (near(o, q)) { for (j in 0..2) m[j] += q[j] * q[3]; for (j in 4..6) m[j] += q[j] * q[3] }
            val l = m[0] / most
            return Aim(Lab(l, m[1] / most * l, m[2] / most * l), (255 shl 24) or ((m[4] / most).toInt() shl 16) or ((m[5] / most).toInt() shl 8) or (m[6] / most).toInt(), most / all)
        }
        private const val R2 = 0.075f * 0.075f
    }
}

/** Le nom des couleurs, avec des frontières larges : entre deux noms, on ne tranche pas. */
internal object Names {
    /** 0 avant [a], 1 après [b] (ou l'inverse si [b] est avant [a]), en douceur entre les deux. */
    private fun ramp(x: Float, a: Float, b: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
    /** 1 pour une teinte entre [b] et [c], 0 hors de [a]..[d] (en degrés ; [a] peut être négatif). */
    private fun arc(h: Float, a: Float, b: Float, c: Float, d: Float): Float { val x = if (a < 0f && h > 180f) h - 360f else h; return min(ramp(x, a, b), ramp(x, d, c)) }

    /** À quel point chaque nom convient (0 à 1), dans l'ordre de [Hue]. [white] : clarté du blanc dans cette pièce. */
    fun scores(c: Lab, white: Float): FloatArray {
        val s = FloatArray(Hue.entries.size); val h = c.hue; val v = c.vivid; val l = (c.l / white).coerceAtMost(1.05f)
        val lit = ramp(c.l, 0.10f, 0.20f)
        // rouge et rose : la même teinte, le rose est plus clair ou tire sur le violet
        val side = if (h > 180f) h - 360f else h      // (0 : rose franc, 30 : rouge vif)
        val pinkFrom = 0.50f + 0.20f * ramp(side, 2f, 20f) + 0.09f * ramp(v, 0.25f, 0.34f)
        val pale = ramp(l, pinkFrom - 0.035f, pinkFrom + 0.045f)
        s[0] = arc(h, 6f, 15f, 35f, 39.5f) * ramp(v, 0.17f, 0.24f) * (1f - pale) * ramp(l + 0.07f * ramp(v, 0.25f, 0.32f), 0.26f, 0.34f)
        s[6] = arc(h, -32f, -14f, 25f, 34f) * ramp(v, 0.050f, 0.082f) * pale * (1f - 0.8f * ramp(side, 12f, 26f) * ramp(v, 0.20f, 0.09f))
        // orange et marron : la même teinte, le marron est sombre
        val glow = ramp(l, 0.56f, 0.67f)
        s[1] = arc(h, 35.5f, 41f, 73f, 81f) * ramp(v, 0.128f, 0.168f) * glow
        // (peu vif, comme le bois ou un ours en peluche, il reste marron un peu plus clair)
        val soft = 0.07f * ramp(v, 0.175f, 0.135f); s[7] = arc(h, 33f, 44f, 82f, 97f) * ramp(v, 0.075f, 0.12f) * ramp(l, 0.64f + soft, 0.54f + soft)
        s[2] = arc(h, 77f, 85f, 112f, 119f) * ramp(v, 0.11f, 0.15f) * ramp(l, 0.69f, 0.77f)
        // (sombre, un vert tirant sur le jaune reste vert ; très clair, il est entre les deux)
        val lime = 11f * ramp(l, 0.78f, 0.90f)
        s[3] = arc(h, 111f + lime, 119f + lime, 160f, 172f) * ramp(v, 0.075f, 0.12f)
        s[4] = arc(h, 208f, 224f, 276f, 286f) * ramp(v, 0.055f, 0.088f)
        val dark = 9f * ramp(l, 0.58f, 0.46f) - 20f * ramp(l, 0.56f, 0.66f)
        s[5] = arc(h, 284f, 295f, 330f + dark, 340f + dark) * ramp(v, 0.09f, 0.13f)
        for (i in s.indices) s[i] *= lit
        return s
    }

    fun tone(c: Lab, white: Float, name: Hue?): Tone { val l = c.l / white
        return when (name) {
            Hue.BLUE -> if (l > 0.70f && c.vivid < 0.24f) Tone.LIGHT else if (l < 0.47f) Tone.DARK else Tone.PLAIN
            Hue.GREEN -> if (l > 0.79f && c.vivid < 0.30f) Tone.LIGHT else if (l < 0.48f) Tone.DARK else Tone.PLAIN
            else -> Tone.PLAIN
        }
    }

    /**
     * Lit le viseur. Sous une lumière mal connue, la couleur est jugée deux fois, avec et sans la correction entière : si les deux
     * ne disent pas la même chose, on ne dit rien.
     */
    fun read(p: Photo, ax: Float, ay: Float, ar: Float, light: Light): Reading {
        val full = Aim.read(p, ax, ay, ar, light) ?: return Reading(null, Tone.PLAIN, null, 0xFF808080.toInt(), true)
        val half = if (abs(light.warm) > 0.06f) Aim.read(p, ax, ay, ar, light.part(0.6f)) ?: full else full
        val a = scores(full.lab, light.white); val b = scores(half.lab, light.white)
        val s = FloatArray(a.size) { a[it] * 0.62f + b[it] * 0.38f }
        // rien de blanc à l'image : le nom doit tenir sous une lampe comme à l'ombre
        if (light.doubt > 0.25f) { val d = ((light.doubt - 0.25f) / 0.5f).coerceAtMost(1f)
            for (t in floatArrayOf(-0.12f, 0.20f)) { val o = Aim.read(p, ax, ay, ar, Lamp.make(light.warm + t, 0f, light.white)) ?: continue; val q = scores(o.lab, light.white); for (i in s.indices) s[i] = min(s[i], s[i] * (1f - d) + d * (0.25f + 0.75f * q[i])) } }
        val shown = shade(full.lab)
        val order = s.indices.sortedByDescending { s[it] }; val one = Hue.entries[order[0]]; val two = Hue.entries[order[1]]; val v1 = s[order[0]]; val v2 = s[order[1]]
        val dim = full.lab.l < 0.17f && light.white < 0.62f
        if (full.part < 0.42f) return Reading(null, Tone.PLAIN, null, shown, dim)
        if (v1 >= 0.62f && v2 <= 0.30f) return Reading(one, tone(full.lab, light.white, one), null, shown)
        if (v1 >= 0.12f && v2 >= 0.12f && v1 + v2 > 0.45f) return Reading(null, Tone.PLAIN, if (one < two) one to two else two to one, shown)
        between(full.lab)?.let { return Reading(null, Tone.PLAIN, it, shown) }
        return Reading(null, Tone.PLAIN, null, shown, dim)
    }
    /** Turquoise, mauve bleuté… : des couleurs vives qui ont deux noms possibles. */
    private fun between(c: Lab): Pair<Hue, Hue>? { val h = c.hue; if (c.vivid < 0.10f || c.l < 0.25f) return null
        return when { h > 166f && h < 220f -> Hue.GREEN to Hue.BLUE; h > 278f && h < 295f -> Hue.BLUE to Hue.PURPLE; h > 318f && h < 346f && c.l > 0.55f -> Hue.PURPLE to Hue.PINK; h > 113f && h < 130f && c.l > 0.75f -> Hue.YELLOW to Hue.GREEN; h > 34f && h < 42f && c.l > 0.5f && c.vivid > 0.2f -> Hue.RED to Hue.ORANGE; else -> null } }

    /** La couleur corrigée, pour la montrer dans le viseur. */
    private fun shade(c: Lab): Int {
        val l = (c.l + 0.3963378f * c.a + 0.2158038f * c.b).let { it * it * it }; val m = (c.l - 0.1055613f * c.a - 0.0638542f * c.b).let { it * it * it }; val s = (c.l - 0.0894842f * c.a - 1.2914855f * c.b).let { it * it * it }
        val r = Lab.gamma(4.0767417f * l - 3.3077116f * m + 0.2309699f * s); val g = Lab.gamma(-1.2684380f * l + 2.6097574f * m - 0.3413194f * s); val b = Lab.gamma(-0.0041961f * l - 0.7034186f * m + 1.7076147f * s)
        return (255 shl 24) or (r shl 16) or (g shl 8) or b
    }
}
