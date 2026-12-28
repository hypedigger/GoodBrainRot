package com.goodbrainrot.app.ui.dragon

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ===========================================================================
// Les trésors des bords : de temps en temps le chemin s'ouvre, une chose à gauche, une autre à droite. On va chercher celle que l'on veut ;
// chacune fait tout de suite quelque chose. L'aide ne les ramasse jamais toute seule.
// ===========================================================================

/** Un trésor posé à côté de la ligne ; [state] : 0 libre, 1 pris. Deux trésors d'une même fourche ont le même [fork]. */
internal class Prize(var t: Float, var x: Float, var y: Float, val kind: Int, val fork: Int) { var state = 0; var age = 0f; /** Lâché par le rival : temps qu'il lui reste à tomber, et d'où il part. */ var drop = 0f; var fall = 1f; var sx = 0f; var sy = 0f; var st = 0f
    companion object { /** Aimant : les perles accourent. */ const val MAGNET = 0; /** Piment : un très grand feu. */ const val BLAZE = 1; /** Ailes de vent : on file. */ const val RUSH = 2; /** Coffre : beaucoup de points. */ const val CHEST = 3; const val KINDS = 4
        const val POINTS = 10; const val GOLD = 30
        /** Durée des pouvoirs, en secondes. */
        const val MAGNET_T = 7f; const val BLAZE_T = 6f; const val RUSH_T = 2.8f
        /** À moins de ça de la ligne, un trésor pourrait être pris sans le vouloir. */
        const val CLEAR = 9.5f } }

/** Les ouvrages et les arbres d'un pays, vus de près : un trésor ne se pose jamais contre une arche, une colonne ou une branche. */
internal class Solids(private val l: Land) {
    // (les formes du pays seulement : cerfs-volants, anneaux et lanternes viennent après, à chaque vol)
    private val rows = l.set.rows.map { Pair(it, it.n) }; private val p = FloatArray(3); private val tree = Array(2) { k -> WingArt.trees[k * 3].let { floatArrayOf(max(it.hi[0], -it.lo[0]), it.hi[1]) } }
    /** Quelque chose se dessine-t-il à moins de [r] mètres de cette place du monde ? */
    @Synchronized fun near(x: Float, y: Float, t: Float, r: Float): Boolean {
        for ((w, n) in rows) for (j in 0 until n) { val o = j * Row.N; val s = w.a[o + 3]; if (s <= 0f) continue; val dx = x - w.a[o]; val dy = y - w.a[o + 1]; val dz = -t - w.a[o + 2]; val far = w.mesh.radius * s + r; if (dx * dx + dy * dy + dz * dz > far * far) continue
            // dans le repère de la forme : la rotation à l'envers
            val q = floatArrayOf(-w.a[o + 4], -w.a[o + 5], -w.a[o + 6], w.a[o + 7]); Q.rot(q, 0, dx / s, dy / s, dz / s, p, 0); if (hits(w.mesh, r / s)) return true }
        for (b in -1..1) for (a in -1..1) { val i = ((x - Land.X0) / Land.TILE).toInt() + a; val j = ((t - Land.T0) / Land.TILE).toInt() + b; if (i !in 0 until Land.TX || j !in 0 until Land.TT) continue; val id = j * Land.TX + i
            for (k in 0..1) for (e in l.first[k][id] until l.first[k][id + 1]) { val o = e * Land.TREE; val s = l.trees[o + 3]; if (s <= 0f) continue; val dx = x - l.trees[o]; val dz = -t - l.trees[o + 2]; val tall = s * tree[k][1] * tall(l.trees, o); val h = (y - l.trees[o + 1]) / tall; if (h > 1f + r / tall || h < -r / tall) continue; val g = s * tree[k][0] * wide(l.trees, o) * (if (k == 0) (1.08f - h).coerceIn(0.08f, 1f) else 1f) + r; if (dx * dx + dz * dz < g * g) return true } }
        return false
    }
    companion object {
        private fun form(a: FloatArray, o: Int) = (a[o + 6] * 5.37f + 0.13f).let { it - floor(it) }
        /** L'allure de chaque arbre, telle que l'image la dessine (WingShaders.treeVs) : élancé, trapu ou ordinaire. */
        fun wide(a: FloatArray, o: Int): Float { val f = form(a, o); return if (a[o + 5] > 0.5f) (if (f < 0.16f) 0.54f else if (f > 0.70f) 1.32f else 1f) else if (f < 0.30f) 0.70f else if (f > 0.75f) 1.22f else 1f }
        fun tall(a: FloatArray, o: Int): Float { val f = form(a, o); return (if (a[o + 5] > 0.5f) (if (f < 0.16f) 1.42f else if (f > 0.70f) 0.84f else 1f) else if (f < 0.30f) 1.16f else if (f > 0.75f) 0.94f else 1f) * (0.88f + 0.30f * a[o + 7]) }
    }
    private fun hits(m: Mesh, r: Float): Boolean {
        for (k in 0..2) if (p[k] < m.lo[k] - r || p[k] > m.hi[k] + r) return false; val d = m.data; val ix = m.index; val st = Mesh.STRIDE; val r2 = r * r; val v = FloatArray(9)
        for (f in 0 until m.count / 3) { for (c in 0..2) { val a = when (ix) { is java.nio.ShortBuffer -> ix.get(f * 3 + c).toInt() and 0xFFFF; is java.nio.IntBuffer -> ix.get(f * 3 + c); else -> return false } * st; for (k in 0..2) v[c * 3 + k] = d.getFloat(a + k * 4) - p[k] }
            var out = false; for (k in 0..2) if (min(v[k], min(v[3 + k], v[6 + k])) > r || max(v[k], max(v[3 + k], v[6 + k])) < -r) { out = true; break }; if (out) continue
            // le triangle, point par point
            val big = max(abs(v[3] - v[0]) + abs(v[4] - v[1]) + abs(v[5] - v[2]), abs(v[6] - v[0]) + abs(v[7] - v[1]) + abs(v[8] - v[2])); val n = (big / r).toInt().coerceIn(2, 24)
            for (i in 0..n) for (j in 0..n - i) { val a = i / n.toFloat(); val b = j / n.toFloat(); val x = v[0] + (v[3] - v[0]) * a + (v[6] - v[0]) * b; val y = v[1] + (v[4] - v[1]) * a + (v[7] - v[1]) * b; val z = v[2] + (v[5] - v[2]) * a + (v[8] - v[2]) * b; if (x * x + y * y + z * z < r2) return true } }
        return false
    }
}

/** Où s'ouvre le chemin, et ce qu'on y trouve. */
internal object Forks {
    /** De quoi venir jusque-là : le couloir est libre depuis la ligne, le sol est assez bas, rien ne pousse dehors. */
    fun way(c: Course, t: Float, x: Float, y: Float): Boolean {
        val p = c.plan; if (abs(x) > p.half(t) * 0.92f || abs(x - c.lx(t)) < Prize.CLEAR || abs(y) > p.lift(t) * 0.8f) return false
        var q = t - 48f; while (q <= t + 14f) { val u = step01(t - 48f, t - 10f, q); val a = mix(c.lx(q), x, u); if (abs(a) > p.half(q) || !c.free(q, a, y, 1.6f) || !c.free(q + 2f, mix(c.lx(q + 2f), x, step01(t - 48f, t - 10f, q + 2f)), y)) return false; if (c.land.at(p.px(q) + a, q) + 5.2f > p.py(q) + mix(max(y, c.ly(q)), y, u) || p.water + 4f > p.py(q) + y) return false; q += 4f }
        // la ligne, ramenée au milieu par la fourche, ne traverse rien non plus
        q = t - 90f; while (q <= t + 90f) { if (!c.free(q, c.lx(q), c.ly(q))) return false; q += 4f }
        // tout l'éventail est ouvert : que l'enfant tourne tôt ou tard, il ne trouve ni tronc ni colonne
        q = t - 64f; while (q <= t - 14f) { for (j in 0..5) { val a = mix(c.lx(q), x, j / 5f); if (abs(a) <= p.half(q) && !c.free(q, a, mix(c.ly(q), y, step01(t - 64f, t - 14f, q)))) return false }; q += 5f }
        // et le retour aussi
        q = t + 14f; while (q <= t + 46f) { if (!c.free(q, mix(x, c.lx(q), step01(t + 6f, t + 44f, q)), y)) return false; q += 4f }
        return c.drafts.none { t - it.t in -it.r - 14f..it.r + 100f } && c.targets.none { it.kind != Target.TORCH && it.t - t in -30f..75f } && clear(c, t, x, y)
    }
    /** Rien de bâti ni de planté contre le trésor, ni sur les derniers mètres qui y mènent. */
    private fun clear(c: Course, t: Float, x: Float, y: Float): Boolean { val p = c.plan; val s = c.land.solids; if (s.near(p.px(t) + x, p.py(t) + y, t, 4.2f)) return false; for (d in floatArrayOf(-9f, -18f, 9f)) { val q = t + d; val a = mix(c.lx(q), x, step01(t - 48f, t - 10f, q)); if (s.near(p.px(q) + a, p.py(q) + y, q, 2.6f)) return false }; return true }
    /** La hauteur où poser un trésor : près de celle de la ligne, jamais au ras du sol. */
    private fun height(c: Course, t: Float, x: Float, s: Int): Float { val p = c.plan; var g = p.water; var q = t - 24f; while (q <= t + 12f) { g = max(g, c.land.at(p.px(q) + x, q) + p.py(t) - p.py(q)); q += 6f }; return max(c.ly(t) * 0.6f + 3f * (chance(t.toInt(), s + 72) - 0.5f), g + 6.4f - p.py(t)) }
    private fun side(c: Course, t: Float, g: Float) = g * (c.plan.half(t) * 0.70f).coerceIn(min(11f, c.plan.half(t) * 0.88f), 15f)

    fun sow(c: Course, s: Int, end: Float) {
        var t = 190f + 40f * chance(1, s + 70); var n = 0; val bag = ArrayList<Int>(); var turn = 0
        while (t < end - 45f) {
            // la première place où les deux côtés sont libres ; à défaut, un seul
            var at = -1f; var both = true; val wide = chance(n, s + 73) < 0.75f
            for (pass in 0..1) { var q = t; while (q < min(end - 45f, t + 85f) && at < 0f) { c.forks += q; val l = way(c, q, side(c, q, -1f), height(c, q, side(c, q, -1f), s)); val r = way(c, q, side(c, q, 1f), height(c, q, side(c, q, 1f), s)); if ((l && r) || (pass == 1 && (l || r))) { at = q; both = l && r } else c.forks.removeAt(c.forks.size - 1); q += 5f }; if (at >= 0f) break }
            if (at < 0f) { t += 60f; continue }
            val open = (at.toInt() until (at + 190f).toInt() step 6).none { q -> c.blocks.any { b -> abs(b.t - q) < 8f && abs(b.x - c.plan.px(b.t)) < b.rx + 9f } } && at + 190f < end
            val go = if (both && wide) floatArrayOf(-1f, 1f) else if (both) floatArrayOf(if (chance(n, s + 74) < 0.5f) -1f else 1f) else floatArrayOf(-1f, 1f).filter { g -> way(c, at, side(c, at, g), height(c, at, side(c, at, g), s)) }.toFloatArray()
            var other = -1
            for (g in go) {
                if (bag.none { it != other && (open || it != Prize.RUSH) }) { val more = arrayListOf(0, 1, 2, 3); for (i in 3 downTo 1) { val j = (chance(turn * 4 + i, s + 75) * (i + 0.99f)).toInt(); val a = more[i]; more[i] = more[j]; more[j] = a }; turn++; bag += more }
                val k = bag.removeAt(bag.indexOfFirst { it != other && (open || it != Prize.RUSH) }); other = k
                val x = side(c, at, g); val y = height(c, at, x, s); c.prizes += Prize(at, x, y, k, n)
                // trois perles montrent le chemin
                for (j in 1..3) { val q = at - 6f - j * 6.6f; val u = 1f - j * 0.11f; val xx = x * u; if (abs(xx - c.lx(q)) > 8.6f && c.free(q, xx, y)) c.orbs += Orb(q, xx, y, true) }
            }
            n++; t = at + 180f + 40f * chance(n, s + 71)
        }
    }
    /** La ligne repasse au milieu à l'approche d'une fourche : les deux côtés sont à la même distance. */
    fun calm(forks: List<Float>, t: Float): Float { var k = 1f; for (f in forks) { val d = abs(f - t); if (d < 100f) k = min(k, step01(14f, 100f, d)) }; return k }
    /** Ni perle ni anneau de la ligne à la hauteur d'une fourche. */
    fun quiet(forks: List<Float>, t: Float, before: Float = 24f, after: Float = 10f) = forks.any { t > it - before && t < it + after }
}

/** Ce que l'on voit d'eux. */
internal class WingPrizeView(private val s: WingSim, private val stage: WingStage) {
    private val at = FloatArray(3); /** Ceux des bords, et ceux que lâche le rival. */ private val all = s.prizes + (s.burn?.gifts ?: emptyList()); private val rows: Array<Row>; private val slot: IntArray; private var clock = 0f; private var coins = 0f
    init { val set = s.land.set; rows = Array(Prize.KINDS) { k -> set.row(WingPrizeKit.of(k), 640f, true).also { it.n = 0 } }; slot = IntArray(all.size) { i -> set.put(rows[all[i].kind], 0f, -900f, 0f, 0f, 0f) } }
    private fun tone(k: Int) = TONES[k]
    fun draw(dt: Float) {
        clock += dt; val sp = stage.sprites; val fx = stage.fx
        for ((i, q) in all.withIndex()) {
            val r = rows[q.kind]; val j = slot[i]; val d = q.t - s.r; if (d < -45f || d > 460f || q.state == 2 || (q.state == 1 && q.age > 0.4f)) { r.size(j, 0f); continue }
            s.route(q.t, q.x, q.y, at); if (q.drop > 0f) stage.fall(1f - q.drop / q.fall, q.sx, q.sy, q.st, at); val c = tone(q.kind); val z = -at[2]; val y = at[1] + 0.45f * sin(clock * 1.7f + i * 2f); var x = at[0]; var yy = y; var zz = z; var big = SIZE * step01(460f, 360f, d)
            if (q.state == 1) { val u = sat(q.age / 0.32f); val k = u * u; x = mix(x, s.x, k); yy = mix(y, s.y + 1.2f, k); zz = mix(z, -s.t - 2f, k); big *= 1f + 0.35f * sin(u * PI.toFloat()) - 0.9f * k }
            r.move(j, x, yy, zz); r.turn(j, -s.heading(q.t) + 0.42f * sin(clock * 1.15f + i), 0.10f * sin(clock * 1.4f + i), 0.09f * sin(clock * 1.9f + i)); r.size(j, big)
            if (q.state == 1) { if (q.age < 0.05f) { stage.burst(at[0], y, z, 46, c.spark, 13f); stage.burst(at[0], y, z, 20, WingFx.GOLD, 9f); if (q.kind == Prize.CHEST) coins = 1.5f }; continue }
            // un halo de sa couleur et une colonne de lumière : on le voit de loin, du bon côté
            val k = step01(430f, 330f, d) * step01(-20f, 0f, d); val beat = 1f + 0.06f * sin(clock * 3.1f + i); sp.add(x, yy, zz, 6.6f * beat, c.r, c.g, c.b, 0.42f * k * mix(0.45f, 1f, step01(12f, 90f, d)), 0.10f, Sprites.GLOW); sp.add(x, yy + 5f, zz, 1.5f, c.r, c.g, c.b, 0.30f * k * step01(40f, 110f, d), 0f, Sprites.GLOW); sp.stretch(11f)
            if (d < 170f && fx.rnd() < 0.30f) { val a = fx.rnd() * TAU_F; fx.add(x + cos(a) * 3.2f, yy + sin(a) * 2.6f, zz, 0f, 1.6f, 0f, 0.9f, 0.20f, 0.03f, c.spark) }
        }
        val h = if (s.dueling) s.heading(s.r) else 0f; val fw = sin(h) * s.speed; val fz = -cos(h) * s.speed
        // l'aimant : des étincelles tournent autour du dragon
        if (s.magnet > 0f) for (i in 0..1) { val a = clock * 5.5f + i * PI.toFloat(); val k = min(1f, s.magnet); val r = 4.6f; fx.add(s.x + cos(a) * r, s.y + 0.6f + 1.4f * sin(a * 0.7f), -s.t + sin(a) * r * 0.7f, fw * 0.96f, 0f, fz * 0.96f, 0.5f * k, 0.34f, 0.04f, WingFx.CYAN) }
        // le vent : de longues traînées
        if (s.rush > 0.2f) for (i in 0..2) { val a = fx.rnd() * TAU_F; val r = 4f + 6f * fx.rnd(); val f = 20f + 26f * fx.rnd(); fx.add(s.x + cos(a) * r * cos(h) + sin(h) * f, s.y + sin(a) * r, -s.t - cos(h) * f + cos(a) * r * sin(h), -sin(h) * 10f, 0f, cos(h) * 10f, 0.5f, 0.45f, 2.2f, WingFx.PUFF) }
        // le coffre : une pluie de pièces suit le dragon
        if (coins > 0f) { coins -= dt; for (i in 0..1) fx.add(s.x + (fx.rnd() - 0.5f) * 7f, s.y + 3f + 3f * fx.rnd(), -s.t + (fx.rnd() - 0.5f) * 4f, fw * 0.9f + (fx.rnd() - 0.5f) * 4f, 3f * fx.rnd() - 1f, fz * 0.9f, 1.0f, 0.26f, 0.10f, WingFx.GOLD) }
    }
    private class Tone(val r: Float, val g: Float, val b: Float, val spark: Int)
    private companion object { const val SIZE = 2.35f; val TONES = arrayOf(Tone(0.45f, 0.42f, 1f, WingFx.CYAN), Tone(1f, 0.42f, 0.14f, WingFx.EMBER), Tone(0.30f, 0.95f, 0.78f, WingFx.LIME), Tone(1f, 0.76f, 0.30f, WingFx.GOLD)) }
}

/** Les quatre formes, hautes d'environ deux mètres, tournées vers l'enfant. Une silhouette et une couleur chacune, tout en mat. */
internal object WingPrizeKit {
    fun of(k: Int): Mesh = when (k) { Prize.MAGNET -> magnet(); Prize.BLAZE -> pepper(); Prize.RUSH -> wings(); else -> chest() }
    private const val PIF = 3.1415927f
    /** Un aimant : un fer à cheval bleu nuit, le bout des branches en argent. */
    private fun magnet(): Mesh = WingKit.get("prize_magnet") {
        fun arm(a0: Float, a1: Float, y0: Float) { val n = 10; val q = FloatArray((n + 1) * 4); for (i in 0..n) { val a = mix(a0, a1, i / n.toFloat()); q[i * 4] = cos(a) * 0.72f; q[i * 4 + 1] = -0.22f + sin(a) * 0.72f + y0; q[i * 4 + 3] = 0.30f }; tube(12, q) }
        paint(0x3A3FA8, Mat.PLAIN, 40); arm(PIF, PIF * 2f, 0f)
        for (g in floatArrayOf(-1f, 1f)) { paint(0x3A3FA8, Mat.PLAIN, 40); tube(12, floatArrayOf(g * 0.72f, -0.24f, 0f, 0.30f, g * 0.72f, 0.42f, 0f, 0.30f), capped = false); paint(0xDCDDE2, Mat.PLAIN, 40); tube(12, floatArrayOf(g * 0.72f, 0.42f, 0f, 0.315f, g * 0.72f, 1.0f, 0f, 0.315f)); paint(WingKit.GOLDC, Mat.GOLD); tube(12, floatArrayOf(g * 0.72f, 0.36f, 0f, 0.345f, g * 0.72f, 0.46f, 0f, 0.345f)) }
    }
    /** Un gros piment rouge, sa queue verte : le feu. */
    private fun pepper(): Mesh = WingKit.get("prize_pepper") {
        val n = 16; val q = FloatArray((n + 1) * 4); for (i in 0..n) { val u = i / n.toFloat(); q[i * 4] = 0.42f - 0.25f * u - 0.95f * u * u + 0.10f * sin(u * PIF); q[i * 4 + 1] = 0.72f - 1.75f * u + 0.42f * u * u * u; q[i * 4 + 3] = max(0.03f, 0.46f * (0.62f + 0.38f * sin(min(1f, u * 2.6f) * PIF * 0.5f)) * (1f - u.pow(2.4f))) }
        paint(0xC63218, Mat.PLAIN, 36); blob(0.42f, 0.72f, 0f, 0.36f, 0.20f, 0.36f, 6, 12, 0f, 1, WingNoise(1)); tube(14, q)
        paint(0x4F7D2C, Mat.PLAIN, 36); blob(0.43f, 0.84f, 0f, 0.38f, 0.14f, 0.38f, 5, 10, 0.12f, 1, WingNoise(5)); tube(8, floatArrayOf(0.43f, 0.86f, 0f, 0.12f, 0.48f, 1.08f, 0f, 0.09f, 0.66f, 1.28f, 0f, 0.10f))
    }
    /** Deux ailes déployées autour d'une pierre d'or : la vitesse. */
    private fun wings(): Mesh = WingKit.get("prize_wings") {
        for (g in floatArrayOf(-1f, 1f)) for (row in 0..1) for (i in 0 until 5 - row) { // des plumes en éventail, les plus longues en haut
            val a = (62f - i * 25f - row * 9f) * PIF / 180f; val l = (1.62f - 0.20f * i) * (if (row == 0) 1f else 0.62f); val w = 0.17f - 0.012f * i; val z = 0.05f + 0.09f * row - 0.02f * i; val n = 6; val q = FloatArray((n + 1) * 4)
            for (k in 0..n) { val u = k / n.toFloat(); val e = a + 0.30f * u * u; q[k * 4] = g * (0.20f + cos(e) * l * u); q[k * 4 + 1] = -0.12f + sin(e) * l * u; q[k * 4 + 2] = z; q[k * 4 + 3] = max(0.03f, w * (0.55f + 0.9f * u) * (1f - u.pow(5f))) }
            paint(if (row == 0) (if (i % 2 == 0) 0x1F9C8C else 0x2FB49E) else 0xE9EFE2, Mat.PLAIN, 44); at(0f, 0f, 0f, 0f, 0f, 0f, 1f, 1f, 0.55f) { tube(8, q) } }
        paint(WingKit.GOLDC, Mat.GOLD); blob(0f, -0.10f, 0.12f, 0.30f, 0.40f, 0.24f, 8, 12, 0f, 1, WingNoise(1))
    }
    /** Un coffre de bois ferré d'or, le couvercle levé sur un tas de pièces. */
    private fun chest(): Mesh = WingKit.get("prize_chest") {
        paint(0x7A4826, Mat.BARK, 40); box(-0.95f, -0.85f, -0.60f, 0.95f, 0.05f, 0.60f, 1.04f, 170, true)
        paint(WingKit.GOLDC, Mat.GOLD); for (x in floatArrayOf(-0.80f, 0.80f)) box(x - 0.10f, -0.88f, -0.64f, x + 0.10f, 0.08f, 0.64f, 1.03f, 200, true); box(-1.01f, -0.04f, 0.56f, 1.01f, 0.10f, 0.67f, 1f, 220, true); box(-0.17f, -0.36f, 0.58f, 0.17f, 0.04f, 0.72f, 1f, 220, true)
        // les pièces
        paint(0xE2A32E, Mat.PLAIN, 60); blob(0f, 0.02f, 0f, 0.86f, 0.36f, 0.50f, 8, 16, 0.22f, 2, WingNoise(9)); for (i in 0 until 11) { val a = i * 2.4f; val r = 0.62f * ((i + 0.5f) / 11f).pow(0.5f); at(cos(a) * r * 1.15f, 0.36f - 0.30f * r, sin(a) * r * 0.55f, a, 0.7f, 0.4f * sin(a)) { lathe(12, floatArrayOf(0.01f, -0.03f, 0.17f, -0.03f, 0.17f, 0.03f, 0.01f, 0.03f), sharp = true) } }
        // le couvercle bombé, ouvert vers l'arrière
        at(0f, 0.06f, -0.60f, 0f, -1.05f) { fun lid(x0: Float, x1: Float, r: Float) { val n = 8; for (i in 0 until n) { val a = PIF * i / n; val b = PIF * (i + 1) / n; val za = 0.60f + cos(a) * r; val ya = sin(a) * r * 0.75f; val zb = 0.60f + cos(b) * r; val yb = sin(b) * r * 0.75f; face(x0, ya, za, x1, ya, za, x1, yb, zb, x0, yb, zb); face(x0, yb, zb, x1, yb, zb, x1, ya, za, x0, ya, za); face(x1, 0f, 0.60f, x1, yb, zb, x1, yb, zb, x1, ya, za); tri(p(x1, 0f, 0.60f, 1f, 0f, 0f), p(x1, yb, zb, 1f, 0f, 0f), p(x1, ya, za, 1f, 0f, 0f)); tri(p(x0, 0f, 0.60f, -1f, 0f, 0f), p(x0, ya, za, -1f, 0f, 0f), p(x0, yb, zb, -1f, 0f, 0f)) } }
            paint(0x8A5530, Mat.BARK, 40); lid(-0.97f, 0.97f, 0.62f); paint(WingKit.GOLDC, Mat.GOLD); lid(-0.90f, -0.70f, 0.66f); lid(0.70f, 0.90f, 0.66f) }
    }
}
