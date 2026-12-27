package com.goodbrainrot.app.audio

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Décode un petit fichier Ogg Vorbis entier, sans passer par les services du système. MediaCodec coûte plusieurs
 * millisecondes par paquet, et un paquet ne contient que 20 ms de son : pour des dizaines de notes courtes, l'attente se
 * comptait en dizaines de secondes. Ici tout se passe dans le fil appelant ; plusieurs fils peuvent décoder à la fois.
 *
 * D'après la spécification « Vorbis I » de la fondation Xiph (étage 1, résidus 0 à 2, les seuls produits de nos jours).
 */
internal object VorbisDecoder {
    class Unsupported(why: String) : Exception(why)

    /** [maxSeconds] : on ne garde que le début, sans décoder la suite. */
    fun decode(file: ByteArray, maxSeconds: Float = Float.MAX_VALUE): PcmDecoder.Pcm {
        val ogg = Ogg(file); val id = ogg.next() ?: throw Unsupported("empty")
        if (id.size < 30 || id[0].toInt() != 1) throw Unsupported("not vorbis")
        val ch = id[11].toInt() and 0xFF; val sr = le(id, 12); val b0 = 1 shl (id[28].toInt() and 15); val b1 = 1 shl ((id[28].toInt() shr 4) and 15)
        ogg.next()
        val head = ogg.next() ?: throw Unsupported("no setup")
        // les fichiers d'une même fabrique partagent leurs tables : on ne les lit qu'une fois
        val setup = setups.getOrPut("$ch $b0 $b1 ${head.size} ${head.contentHashCode()}") { Setup(Bits().also { it.open(head, head.size) }, ch, b0, b1) }
        return PcmDecoder.Pcm(Stream(setup, ch).run(ogg, (maxSeconds.toDouble() * sr).coerceAtMost(1e9).toLong() * ch), sr, ch)
    }
    private val setups = ConcurrentHashMap<String, Setup>()
    private fun le(b: ByteArray, o: Int) = (b[o].toInt() and 0xFF) or ((b[o + 1].toInt() and 0xFF) shl 8) or ((b[o + 2].toInt() and 0xFF) shl 16) or ((b[o + 3].toInt() and 0xFF) shl 24)

    // ---- les pages Ogg, découpées en paquets
    private class Ogg(private val f: ByteArray) {
        private var page = 0; private var seg = 0; private var segs = 0; private var at = 0
        private var buf = ByteArray(8192)
        /** Nombre d'échantillons annoncé par la dernière page. */
        var total = 0L; private set
        var size = 0; private set
        val data get() = buf
        private fun open(): Boolean {
            if (page + 27 > f.size || f[page] != 'O'.code.toByte() || f[page + 1] != 'g'.code.toByte()) return false
            segs = f[page + 26].toInt() and 0xFF; seg = 0; at = page + 27 + segs
            val g = (le(f, page + 6).toLong() and 0xFFFFFFFFL) or (le(f, page + 10).toLong() shl 32); if (g >= 0) total = g
            return true
        }
        private var started = false
        /** Le paquet suivant dans [data], de longueur [size]. */
        fun step(): Boolean {
            size = 0
            if (!started) { started = true; if (!open()) return false }
            while (true) {
                while (seg < segs) {
                    val n = f[page + 27 + seg].toInt() and 0xFF; if (at + n > f.size) return false
                    if (size + n > buf.size) buf = buf.copyOf(buf.size * 2)
                    System.arraycopy(f, at, buf, size, n); size += n; at += n; seg++
                    if (n < 255) return true
                }
                page = at; if (!open()) return false
            }
        }
        fun next(): ByteArray? = if (step()) buf.copyOf(size) else null
    }

    // ---- bits, du plus faible au plus fort
    private class Bits {
        private var b = ByteArray(0); private var n = 0; private var p = 0; private var acc = 0L; private var have = 0
        /** Le paquet est épuisé : la suite vaut zéro. */
        var over = false; private set
        fun open(data: ByteArray, size: Int) { b = data; n = size; p = 0; acc = 0L; have = 0; over = false }
        private fun fill() { while (have <= 48 && p < n) { acc = acc or ((b[p++].toLong() and 0xFF) shl have); have += 8 } }
        fun peek(k: Int): Int { if (have < k) fill(); return (acc and ((1L shl k) - 1)).toInt() }
        fun skip(k: Int) { if (have < k) { fill(); if (have < k) { over = true; acc = 0L; have = 0; return } }; acc = acc ushr k; have -= k }
        fun read(k: Int): Int { if (k == 0) return 0; val v = peek(k); skip(k); return if (over) 0 else v }
        fun flag() = read(1) == 1
    }

    // ---- les tables de l'en-tête
    private class Book(b: Bits) {
        val dim: Int; val entries: Int
        /** Accès direct par les 10 premiers bits : (numéro shl 5) or longueur ; négatif : suite dans l'arbre. */
        private val fast = IntArray(FAST_SIZE); private var tree = IntArray(64); private var nodes = 1
        /** Valeurs des vecteurs, [dim] par numéro. */
        var vec: FloatArray? = null; private set

        init {
            if (b.read(24) != 0x564342) throw Unsupported("codebook")
            dim = b.read(16); entries = b.read(24); val len = IntArray(entries)
            if (b.flag()) { // longueurs croissantes
                var i = 0; var l = b.read(5) + 1
                while (i < entries) { val k = b.read(ilog(entries - i)); if (i + k > entries || b.over) throw Unsupported("lengths"); for (j in 0 until k) len[i++] = l; l++ }
            } else { val sparse = b.flag(); for (i in 0 until entries) len[i] = if (!sparse || b.flag()) b.read(5) + 1 else 0 }
            codes(len)
            val type = b.read(4)
            if (type == 1 || type == 2) {
                val min = float32(b.read(32)); val delta = float32(b.read(32)); val bits = b.read(4) + 1; val seq = b.flag()
                val values = if (type == 1) roots() else entries * dim
                val m = IntArray(values) { b.read(bits) }; val v = FloatArray(entries * dim)
                for (e in 0 until entries) { var last = 0f; var div = 1
                    for (d in 0 until dim) { val q = if (type == 1) (e / div) % values else e * dim + d; val x = m[q] * delta + min + last; v[e * dim + d] = x; if (seq) last = x; if (type == 1 && d < dim - 1) div *= values } }
                vec = v
            } else if (type != 0) throw Unsupported("lookup $type")
        }
        private fun roots(): Int { var r = floor(entries.toDouble().pow(1.0 / dim)).toInt()
            fun fits(x: Int): Boolean { var p = 1L; for (i in 0 until dim) { p *= x; if (p > entries) return false }; return true }
            while (fits(r + 1)) r++; while (!fits(r)) r--; return r }
        private fun float32(x: Int): Float { val m = (x and 0x1FFFFF).toDouble(); val e = ((x ushr 21) and 0x3FF) - 788; return ((if (x < 0) -m else m) * 2.0.pow(e)).toFloat() }

        /** Attribue les codes dans l'ordre des numéros, chacun à la place libre la plus à gauche. */
        private fun codes(len: IntArray) {
            val free = IntArray(33); var first = true
            for (i in len.indices) { val l = len[i]; if (l == 0) continue
                val code: Int
                if (first) { first = false; code = 0; for (k in 1..l) free[k] = 1 shl (32 - k) }
                else { var z = l; while (z > 0 && free[z] == 0) z--; if (z == 0) throw Unsupported("overfull book"); code = free[z]; free[z] = 0; for (y in l downTo z + 1) free[y] = code + (1 shl (32 - y)) }
                put(Integer.reverse(code), l, i)
            }
        }
        private fun put(code: Int, l: Int, i: Int) {
            if (l <= FAST) { var c = code; while (c < FAST_SIZE) { fast[c] = (i shl 5) or l; c += 1 shl l }; return }
            val low = code and (FAST_SIZE - 1); if (fast[low] == 0) fast[low] = -node()
            var at = -fast[low]
            for (k in FAST until l) { val s = at * 2 + ((code ushr k) and 1); if (k == l - 1) tree[s] = -(i + 1) else { if (tree[s] == 0) { val n = node(); tree[s] = n }; at = tree[s] } }
        }
        private fun node(): Int { val n = nodes++; if (nodes * 2 + 2 > tree.size) tree = tree.copyOf(tree.size * 2); return n }

        /** Le numéro suivant, ou -1 à la fin du paquet. */
        fun next(b: Bits): Int {
            val f = fast[b.peek(FAST)]
            if (f > 0) { b.skip(f and 31); return if (b.over) -1 else f ushr 5 }
            if (f == 0) { b.skip(FAST); return -1 }
            b.skip(FAST); var at = -f
            while (!b.over) { val t = tree[at * 2 + b.read(1)]; if (t < 0) return if (b.over) -1 else -t - 1; if (t == 0) return -1; at = t }
            return -1
        }
    }

    private class Floor(b: Bits) {
        val parts = IntArray(b.read(5)) { b.read(4) }; private val classes = (parts.maxOrNull() ?: -1) + 1
        val dim = IntArray(classes); val sub = IntArray(classes); val master = IntArray(classes); val books = Array(classes) { IntArray(8) }
        val mult: Int; val x: IntArray; val order: IntArray; val low: IntArray; val high: IntArray
        init {
            for (c in 0 until classes) { dim[c] = b.read(3) + 1; sub[c] = b.read(2); if (sub[c] > 0) master[c] = b.read(8); for (j in 0 until (1 shl sub[c])) books[c][j] = b.read(8) - 1 }
            mult = b.read(2) + 1; val bits = b.read(4); val xs = ArrayList<Int>(); xs.add(0); xs.add(1 shl bits)
            for (p in parts) for (j in 0 until dim[p]) xs.add(b.read(bits))
            x = xs.toIntArray(); order = x.indices.sortedBy { x[it] }.toIntArray(); low = IntArray(x.size); high = IntArray(x.size)
            for (i in 2 until x.size) { var l = 0; var h = 1; for (j in 0 until i) { if (x[j] < x[i] && x[j] > x[l]) l = j; if (x[j] > x[i] && x[j] < x[h]) h = j }; low[i] = l; high[i] = h }
        }
    }
    private class Residue(b: Bits) {
        val type = b.read(16); val begin = b.read(24); val end = b.read(24); val part = b.read(24) + 1; val classes = b.read(6) + 1; val book = b.read(8)
        val books: Array<IntArray>
        init { val casc = IntArray(classes) { val lo = b.read(3); if (b.flag()) (b.read(5) shl 3) or lo else lo }; books = Array(classes) { c -> IntArray(8) { if ((casc[c] shr it) and 1 == 1) b.read(8) else -1 } } }
    }
    private class Mapping(b: Bits, ch: Int) {
        val floor: IntArray; val residue: IntArray; val mag: IntArray; val ang: IntArray; val mux = IntArray(ch)
        init {
            if (b.read(16) != 0) throw Unsupported("mapping")
            val subs = if (b.flag()) b.read(4) + 1 else 1; val steps = if (b.flag()) b.read(8) + 1 else 0; val w = ilog(ch - 1); mag = IntArray(steps); ang = IntArray(steps)
            for (i in 0 until steps) { mag[i] = b.read(w); ang[i] = b.read(w) }
            b.read(2); if (subs > 1) for (c in 0 until ch) mux[c] = b.read(4)
            floor = IntArray(subs); residue = IntArray(subs); for (s in 0 until subs) { b.read(8); floor[s] = b.read(8); residue[s] = b.read(8) }
        }
    }
    private class Setup(b: Bits, ch: Int, val b0: Int, val b1: Int) {
        val books: Array<Book>; val floors: Array<Floor>; val residues: Array<Residue>; val maps: Array<Mapping>; val long: BooleanArray; val map: IntArray
        val small = Mdct(b0); val big = Mdct(b1); val rise = slope(b0 / 2); val riseBig = slope(b1 / 2)
        init {
            if (b.read(8) != 5) throw Unsupported("setup"); for (i in 0 until 6) b.read(8)
            books = Array(b.read(8) + 1) { Book(b) }
            for (i in 0 until b.read(6) + 1) b.read(16)
            floors = Array(b.read(6) + 1) { if (b.read(16) != 1) throw Unsupported("floor 0"); Floor(b) }
            residues = Array(b.read(6) + 1) { Residue(b) }
            maps = Array(b.read(6) + 1) { Mapping(b, ch) }
            val n = b.read(6) + 1; long = BooleanArray(n); map = IntArray(n); for (i in 0 until n) { long[i] = b.flag(); b.read(32); map[i] = b.read(8) }
            if (!b.flag()) throw Unsupported("framing")
        }
    }

    // ---- la transformée inverse, par une FFT complexe quatre fois plus courte
    private class Mdct(val n: Int) {
        private val m = n / 4; private val co = FloatArray(m) { cos(2 * PI * (it + 0.125) / n).toFloat() }; private val si = FloatArray(m) { sin(2 * PI * (it + 0.125) / n).toFloat() }
        private val wr = FloatArray(m / 2 + 1) { cos(2 * PI * it / m).toFloat() }; private val wi = FloatArray(m / 2 + 1) { sin(2 * PI * it / m).toFloat() }
        private val rev = IntArray(m).also { r -> var bits = 0; while ((1 shl bits) < m) bits++; for (i in 0 until m) r[i] = if (bits == 0) 0 else Integer.reverse(i) ushr (32 - bits) }

        /** [x] : n/2 raies ; [y] : n points ; [re], [im] : travail. */
        fun inverse(x: FloatArray, y: FloatArray, re: FloatArray, im: FloatArray) {
            val h = n / 2
            for (k in 0 until m) { val a = x[2 * k]; val b = x[h - 1 - 2 * k]; val r = rev[k]; re[r] = -(b * co[k] - a * si[k]); im[r] = -(b * si[k] + a * co[k]) }
            var s = 1
            // premier étage à deux points, sans multiplication, puis les autres
            while (s < m) { val st = m / (2 * s); var i = 0
                while (i < m) { var t = 0
                    for (j in i until i + s) { val o = j + s; val c = wr[t]; val d = wi[t]; val pr = re[o] * c - im[o] * d; val pi = re[o] * d + im[o] * c; re[o] = re[j] - pr; im[o] = im[j] - pi; re[j] += pr; im[j] += pi; t += st }
                    i += 2 * s }
                s *= 2 }
            // le quart central de chaque côté, puis les symétries
            for (k in 0 until m) { val r = im[k] * si[k] - re[k] * co[k]; val q = im[k] * co[k] + re[k] * si[k]; re[k] = r; im[k] = q }
            for (k in 0 until m) { y[m + 2 * k] = re[k]; y[m + 2 * k + 1] = im[m - 1 - k] }
            for (k in 0 until m) { y[k] = -y[h - 1 - k]; y[n - 1 - k] = y[h + k] }
        }
    }

    // ---- le son
    private class Stream(private val s: Setup, private val ch: Int) {
        private val b = Bits(); private val half = s.b1 / 2
        private val spec = Array(ch) { FloatArray(half) }; private val wave = FloatArray(s.b1); private val tail = Array(ch) { FloatArray(half) }; private var before = 0
        private val re = FloatArray(s.b1 / 4); private val im = FloatArray(s.b1 / 4); private val ys = Array(ch) { IntArray(260) }; private val keep = BooleanArray(260)
        private val heard = BooleanArray(ch); private val mixed = FloatArray(half * ch); private var cls = IntArray(64)
        private var out = ShortArray(44100 * ch); private var at = 0

        fun run(ogg: Ogg, limit: Long): ShortArray {
            var whole = true; while (ogg.step()) { b.open(ogg.data, ogg.size); packet(); if (at >= limit) { whole = !ogg.step(); break } }
            // la dernière page dit la vraie longueur ; arrêté avant elle, c'est la limite qui compte
            val n = (if (whole) minOf(at.toLong(), ogg.total * ch, limit) else limit).toInt(); return if (n == out.size) out else out.copyOf(n)
        }

        private fun packet() {
            if (b.flag()) return
            val mode = b.read(ilog(s.long.size - 1)); if (mode >= s.long.size) return
            val long = s.long[mode]; val n = if (long) s.b1 else s.b0; val h = n / 2; val m = s.maps[s.map[mode]]
            val left = if (long && !b.flag()) s.b0 else n; val right = if (long && !b.flag()) s.b0 else n
            if (b.over) return
            for (c in 0 until ch) heard[c] = curve(s.floors[m.floor[m.mux[c]]], ys[c])
            val live = heard.copyOf()
            for (i in m.mag.indices) if (heard[m.mag[i]] || heard[m.ang[i]]) { live[m.mag[i]] = true; live[m.ang[i]] = true }
            for (c in 0 until ch) java.util.Arrays.fill(spec[c], 0, h, 0f)
            for (g in m.residue.indices) { val who = (0 until ch).filter { m.mux[it] == g }; if (who.isNotEmpty()) residue(s.residues[m.residue[g]], who, live, h) }
            for (i in m.mag.indices.reversed()) { val x = spec[m.mag[i]]; val y = spec[m.ang[i]]
                for (k in 0 until h) { val a = x[k]; val d = y[k]; if (a > 0f) { if (d > 0f) y[k] = a - d else { y[k] = a; x[k] = a + d } } else { if (d > 0f) y[k] = a + d else { y[k] = a; x[k] = a - d } } } }
            val count = if (before == 0) 0 else before / 4 + n / 4
            if (at + count * ch > out.size) out = out.copyOf(maxOf(out.size * 2, at + count * ch))
            for (c in 0 until ch) {
                val x = spec[c]
                if (heard[c]) { apply(s.floors[m.floor[m.mux[c]]], ys[c], x, h); (if (long) s.big else s.small).inverse(x, wave, re, im); shape(wave, n, left, right) } else java.util.Arrays.fill(wave, 0, n, 0f)
                if (before > 0) join(wave, h, tail[c], before / 2, c)
                System.arraycopy(wave, h, tail[c], 0, h)
            }
            at += count * ch; before = n
        }

        private fun shape(w: FloatArray, n: Int, left: Int, right: Int) {
            val a = if (left == s.b1) s.riseBig else s.rise; val z = if (right == s.b1) s.riseBig else s.rise; val h = n / 2
            val l0 = n / 4 - left / 4; java.util.Arrays.fill(w, 0, l0, 0f); for (i in 0 until left / 2) w[l0 + i] *= a[i]
            val r0 = h + n / 4 - right / 4; val rn = right / 2; for (i in 0 until rn) w[r0 + i] *= z[rn - 1 - i]; java.util.Arrays.fill(w, r0 + rn, n, 0f)
        }
        /** Fond la fin du bloc d'avant ([p], [ph] points) dans le début de celui-ci. */
        private fun join(w: FloatArray, h: Int, p: FloatArray, ph: Int, c: Int) {
            val count = ph / 2 + h / 2; var o = at + c; val dw = h / 2 - ph / 2
            for (i in 0 until count) { val k = i + dw; var v = if (i < ph) p[i] else 0f; if (k >= 0) v += w[k]
                val q = v * 32767f; out[o] = (if (q >= 32767f) 32767 else if (q <= -32768f) -32768 else (q + (if (q < 0f) -0.5f else 0.5f)).toInt()).toShort(); o += ch }
        }

        private fun curve(f: Floor, y: IntArray): Boolean {
            if (!b.flag()) return false
            val range = RANGE[f.mult - 1]; val w = ilog(range - 1); y[0] = b.read(w); y[1] = b.read(w); var o = 2
            for (p in f.parts) { val dim = f.dim[p]; val sb = f.sub[p]; val mask = (1 shl sb) - 1
                var v = if (sb > 0) s.books[f.master[p]].next(b) else 0; if (v < 0) return false
                for (j in 0 until dim) { val k = f.books[p][v and mask]; v = v ushr sb; y[o + j] = if (k >= 0) s.books[k].next(b).also { if (it < 0) return false } else 0 }
                o += dim }
            return !b.over
        }
        private fun point(x0: Int, y0: Int, x1: Int, y1: Int, x: Int): Int { val dy = y1 - y0; val off = kotlin.math.abs(dy) * (x - x0) / (x1 - x0); return if (dy < 0) y0 - off else y0 + off }
        /** Dessine la courbe de l'étage et l'applique aux raies. */
        private fun apply(f: Floor, y: IntArray, x: FloatArray, h: Int) {
            val range = RANGE[f.mult - 1]; keep[0] = true; keep[1] = true
            for (i in 2 until f.x.size) { val l = f.low[i]; val u = f.high[i]; val pred = point(f.x[l], y[l], f.x[u], y[u], f.x[i]); val v = y[i]; val hi = range - pred
                if (v != 0) { val room = min(hi, pred) * 2; keep[l] = true; keep[u] = true; keep[i] = true
                    y[i] = if (v >= room) { if (hi > pred) v - pred + pred else pred - v + hi - 1 } else if (v and 1 == 1) pred - (v + 1) / 2 else pred + v / 2
                } else { keep[i] = false; y[i] = pred } }
            var hx = 0; var lx = 0; var ly = y[0] * f.mult
            for (k in 1 until f.order.size) { val i = f.order[k]; if (!keep[i]) continue
                val hy = y[i] * f.mult; hx = f.x[i]
                if (lx < h) line(lx, ly, hx, hy, x, h)
                lx = hx; ly = hy }
            if (hx < h) { val g = DB[ly.coerceIn(0, 255)]; for (i in hx until h) x[i] *= g }
        }
        private fun line(x0: Int, y0: Int, x1: Int, y1: Int, v: FloatArray, h: Int) {
            val dy = y1 - y0; val adx = x1 - x0; if (adx <= 0) return
            val base = dy / adx; val sy = if (dy < 0) base - 1 else base + 1; val ady = kotlin.math.abs(dy) - kotlin.math.abs(base) * adx; var y = y0; var err = 0
            for (x in x0 until min(x1, h)) { if (x > x0) { err += ady; if (err >= adx) { err -= adx; y += sy } else y += base }; v[x] *= DB[y and 255] }
        }

        private fun residue(r: Residue, who: List<Int>, live: BooleanArray, h: Int) {
            val joint = r.type == 2; if (joint && who.none { live[it] }) return
            val lanes = if (joint) 1 else who.size; val size = if (joint) h * who.size else h
            val from = min(r.begin, size); val to = min(r.end, size); val parts = (to - from) / r.part; if (parts <= 0) return
            val cb = s.books[r.book]; val per = cb.dim; val w = parts + per; if (cls.size < w * lanes) cls = IntArray(w * lanes)
            val target = if (joint && who.size > 1) mixed.also { java.util.Arrays.fill(it, 0, size, 0f) } else null
            run@ for (pass in 0 until 8) { var p = 0
                while (p < parts) {
                    if (pass == 0) for (c in 0 until lanes) if (joint || live[who[c]]) { var v = cb.next(b); if (v < 0) break@run; for (i in per - 1 downTo 0) { cls[c * w + p + i] = v % r.classes; v /= r.classes } }
                    var i = 0
                    while (i < per && p < parts) {
                        for (c in 0 until lanes) if (joint || live[who[c]]) { val k = r.books[cls[c * w + p]][pass]
                            if (k >= 0 && !add(s.books[k], target ?: spec[who[c]], from + p * r.part, r.part, r.type == 0)) break@run }
                        p++; i++ }
                } }
            if (target != null) { val n = who.size; for (c in 0 until n) { val x = spec[who[c]]; var o = c; for (i in 0 until h) { x[i] = target[o]; o += n } } }
        }
        private fun add(k: Book, x: FloatArray, o: Int, n: Int, spread: Boolean): Boolean {
            val v = k.vec ?: return false; val d = k.dim
            if (spread) { val step = n / d; for (i in 0 until step) { val e = k.next(b); if (e < 0) return false; for (j in 0 until d) x[o + i + j * step] += v[e * d + j] } }
            else { var i = 0; while (i < n) { val e = k.next(b); if (e < 0) return false; var q = e * d; val z = min(n, i + d); while (i < z) x[o + i++] += v[q++] } }
            return true
        }
    }

    private const val FAST = 10; private const val FAST_SIZE = 1 shl FAST
    private val RANGE = intArrayOf(256, 128, 86, 64)
    /** Les 256 niveaux de l'étage, de 0,55 en 0,55 dB. */
    private val DB = FloatArray(256) { 10.0.pow((it - 255) * 0.02734375).toFloat() }
    private fun slope(h: Int) = FloatArray(h) { val a = sin(PI * (it + 0.5) / (2 * h)); sin(PI / 2 * a * a).toFloat() }
    private fun ilog(v: Int) = 32 - Integer.numberOfLeadingZeros(v)
}
