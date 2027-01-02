package com.goodbrainrot.app.ui.pegs

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.goodbrainrot.app.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Un monde : son décor, ses perles, sa lumière, son instrument. Les règles sont les mêmes partout. */
internal enum class PegWorld(val key: String, val label: Int, val ground: Int, val large: Int, val plain: Int, val goal: Int, val power: Int, val gold: Int, val lit: Int, val cup: Int, val gun: Int, val goalGlow: Int, val litGlow: Int, val ballGlow: Int) {
    LANTERNS("lanterns", R.string.pegs_lanterns, R.drawable.pg_lanterns, R.drawable.pg_lanterns_wide, R.drawable.pg_lanterns_plain, R.drawable.pg_lanterns_goal, R.drawable.pg_lanterns_power, R.drawable.pg_lanterns_gold, R.drawable.pg_lanterns_lit, R.drawable.pg_lanterns_cup, R.drawable.pg_lanterns_gun, 0xFF3314, 0xFF8C2E, 0xFFCC80),
    DOME("dome", R.string.pegs_dome, R.drawable.pg_dome, R.drawable.pg_dome_wide, R.drawable.pg_dome_plain, R.drawable.pg_dome_goal, R.drawable.pg_dome_power, R.drawable.pg_dome_gold, R.drawable.pg_dome_lit, R.drawable.pg_dome_cup, R.drawable.pg_dome_gun, 0xFF7320, 0xFFB84D, 0xFFD98C),
    REEF("reef", R.string.pegs_reef, R.drawable.pg_reef, R.drawable.pg_reef_wide, R.drawable.pg_reef_plain, R.drawable.pg_reef_goal, R.drawable.pg_reef_power, R.drawable.pg_reef_gold, R.drawable.pg_reef_lit, R.drawable.pg_reef_cup, R.drawable.pg_reef_gun, 0xFF4D99, 0x40FFD9, 0x99FFF2)
}

/** Le plateau dessiné : tout est une image posée, une lueur ajoutée, ou une étincelle. Aucune allocation pendant le jeu. */
internal class PegStage(private val res: Resources, val world: PegWorld) {
    private class Spark { var x = 0f; var y = 0f; var vx = 0f; var vy = 0f; var life = 0f; var full = 1f; var big = 1f; var rgb = 0 }
    private val sparks = Array(420) { Spark() }; private var next = 0
    private val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG); private val add = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { blendMode = BlendMode.PLUS }
    private val box = RectF(); private val mat = Matrix(); private val dots = FloatArray(120)
    private var ground: Bitmap? = null; private val art = HashMap<Int, Bitmap>(); private val glows = HashMap<Int, Bitmap>(); private var shade: Bitmap? = null; private var ball: Bitmap? = null; private var u = 0f
    private val trail = FloatArray(2 * 2 * TRAIL); private var head = 0; private var kick = 0f; private var party = -1f; private var px = 0f; private var py = 0f

    /** À appeler hors du fil de l'écran : charge les images à la taille de [side] pixels par perle. */
    fun load(unit: Float, w: Int, h: Int) {
        u = unit; val d = (2.2f * PEG * unit).toInt().coerceAtLeast(8)
        ground = BitmapFactory.decodeResource(res, if (w > h) world.large else world.ground)?.let { b -> val k = max(w / b.width.toFloat(), h / b.height.toFloat()); Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(w), (b.height * k).toInt().coerceAtLeast(h), true) }
        for (id in intArrayOf(world.plain, world.goal, world.power, world.gold, world.lit)) art[id] = Bitmap.createScaledBitmap(BitmapFactory.decodeResource(res, id), d, d, true)
        for ((id, size) in listOf(world.cup to 1f, world.gun to 1.9f)) { val b = BitmapFactory.decodeResource(res, id); val ww = if (id == world.cup) 2.6f * unit else size * unit; art[id] = Bitmap.createScaledBitmap(b, ww.toInt().coerceAtLeast(4), (ww * b.height / b.width).toInt().coerceAtLeast(4), true) }
        for (c in intArrayOf(world.goalGlow, world.litGlow, world.ballGlow, 0xFFF2DD)) glows[c] = glow(c)
        shade = Bitmap.createBitmap(d * 2, d * 2, Bitmap.Config.ARGB_8888).also { b -> val r = d.toFloat(); Canvas(b).drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(r, r, r, intArrayOf(0xB0000000.toInt(), 0x90000000.toInt(), 0), floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP) }) }
        ball = (2f * BALL * unit).toInt().coerceAtLeast(6).let { s -> Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888).also { b -> val r = s / 2f; Canvas(b).drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(r * 0.72f, r * 0.62f, r * 1.35f, intArrayOf(0xFFFFFFFF.toInt(), 0xFFFFF4DE.toInt(), 0xFFB98E5A.toInt()), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP) }) } }
    }
    private fun glow(rgb: Int): Bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { b -> val n = 9; val c = IntArray(n) { i -> val k = 1f - i / (n - 1f); ((255 * Math.pow(k.toDouble(), 2.2)).toInt() shl 24) or rgb }; Canvas(b).drawCircle(48f, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(48f, 48f, 48f, c, null, Shader.TileMode.CLAMP) }) }
    val ready get() = ball != null

    fun reset() { for (s in sparks) s.life = 0f; party = -1f; kick = 0f; head = 0; trail.fill(-99f) }
    /** Ce que le tir vient de faire, pour l'image : une gerbe, un recul, ou la grande fête. */
    fun event(e: Event) {
        when (e.hit) {
            Hit.PEG -> burst(e.x, e.y, 5, world.litGlow, 2.4f); Hit.GOAL -> burst(e.x, e.y, 12, world.goalGlow, 3.4f); Hit.GOLD -> burst(e.x, e.y, 18, 0xFFD25A, 4f); Hit.POWER -> burst(e.x, e.y, 18, world.ballGlow, 4f)
            Hit.BASKET -> burst(e.x, e.y, 30, world.ballGlow, 5f); Hit.SHOT -> kick = 1f; Hit.LAST -> { party = 0f; px = e.x; py = e.y; burst(e.x, e.y, 110, world.litGlow, 8f) }; else -> Unit
        }
    }
    private fun burst(x: Float, y: Float, n: Int, rgb: Int, v: Float) { repeat(n) { val s = sparks[next]; next = (next + 1) % sparks.size; val a = Math.random().toFloat() * 2f * PI.toFloat(); val k = v * (0.25f + 0.75f * Math.random().toFloat()); s.x = x; s.y = y; s.vx = cos(a) * k; s.vy = sin(a) * k - 0.25f * v; s.full = 0.5f + 0.9f * Math.random().toFloat(); s.life = s.full; s.big = 0.6f + 0.8f * Math.random().toFloat(); s.rgb = rgb } }

    /** [x0], [y0] : le coin du plateau à l'écran ; [dt] : secondes de jeu depuis l'image d'avant. */
    fun draw(c: Canvas, w: Float, h: Float, x0: Float, y0: Float, sim: PegSim, dt: Float, aiming: Boolean, menu: Boolean) {
        ground?.let { b -> c.drawBitmap(b, (w - b.width) / 2f, (h - b.height) / 2f, img) }
        if (menu && h < 2f * w) return   // couché ou petit écran, le titre et le nom du monde prennent la place du plateau
        c.save(); c.translate(x0, y0)
        kick = max(0f, kick - dt * 5f); val t = sim.t
        for (p in sim.pegs) if (!p.gone && p.half == 0f) shade?.let { c.drawBitmap(it, p.x * u - it.width / 2f + 0.04f * u, p.y * u - it.height / 2f + 0.14f * u, img) }
        for (p in sim.pegs) if (!p.gone) peg(c, p, t) else if (t - p.off < (if (sim.feast >= 0f) 3.6f else 0.22f)) leave(c, p, t, sim.feast >= 0f)
        if (menu) { c.restore(); return }
        // le panier et le lanceur
        art[world.cup]?.let { b -> val k = sim.basket / 2.6f; val ww = 2.6f * u * k * 1.10f; val hh = ww * b.height / b.width; box.set(sim.basketX * u - ww / 2f, (sim.field.h - 0.62f) * u, sim.basketX * u + ww / 2f, (sim.field.h - 0.62f) * u + hh); c.drawBitmap(b, null, box, img) }
        if (aiming) { val n = sim.path(dots); val g = glows.getValue(0xFFF2DD); for (i in 0 until n) { val k = 1f - i / max(8f, n * 1.15f); val run = (t * 2.2f + 0f) % 1f; halo(c, g, dots[2 * i], dots[2 * i + 1], 0.13f + 0.05f * sin((i * 0.9f - run * 2f * PI.toFloat())), 0.95f * k) } }
        art[world.gun]?.let { b -> mat.setTranslate(-b.width / 2f, -b.height * 0.42f - kick * 0.14f * u); mat.postRotate(-sim.aim * 180f / PI.toFloat()); mat.postTranslate(sim.muzzleX * u, PegSim.MUZZLE_Y * u); c.drawBitmap(b, mat, img) }
        if (aiming) { val s = sin(sim.aim); val k = cos(sim.aim); val mx = sim.muzzleX; marble(c, mx + s * 0.8f, PegSim.MUZZLE_Y + k * 0.8f, 0.5f) }
        // les billes et leur traînée
        head = (head + 1) % TRAIL
        for (j in 0..1) { val b = sim.balls.getOrNull(j)?.takeIf { !it.out }; val at = 2 * (j * TRAIL + head); trail[at] = b?.x ?: -99f; trail[at + 1] = b?.y ?: -99f
            val g = glows.getValue(world.ballGlow); for (i in 1 until TRAIL) { val q = 2 * (j * TRAIL + (head - i + TRAIL) % TRAIL); if (trail[q] > -50f) halo(c, g, trail[q], trail[q + 1], 0.34f * (1f - i / TRAIL.toFloat()), 0.34f * (1f - i / TRAIL.toFloat())) }
            if (b != null) marble(c, b.x, b.y, 0.9f) }
        party(c, w, h, x0, y0, dt); sparks(c, dt); c.restore()
    }
    private fun marble(c: Canvas, x: Float, y: Float, glow: Float) { halo(c, glows.getValue(world.ballGlow), x, y, 0.72f, glow * 0.8f); ball?.let { c.drawBitmap(it, x * u - it.width / 2f, y * u - it.height / 2f, img) } }
    private fun halo(c: Canvas, g: Bitmap, x: Float, y: Float, r: Float, a: Float) { if (a <= 0.01f) return; add.alpha = (255 * min(1f, a)).toInt(); box.set((x - r) * u, (y - r) * u, (x + r) * u, (y + r) * u); c.drawBitmap(g, null, box, add) }
    private fun peg(c: Canvas, p: Peg, t: Float) {
        val age = t - p.at; val pop = if (p.lit) 1f + 0.38f * exp(-9f * age) * cos(18f * age) else 1f; val face = if (p.lit) world.lit else when (p.kind) { Kind.GOAL -> world.goal; Kind.POWER -> world.power; Kind.GOLD -> world.gold; Kind.PLAIN -> world.plain }
        if (p.lit) halo(c, glows.getValue(world.litGlow), p.x, p.y, 0.95f, 0.50f + 0.9f * exp(-5f * age)) else if (p.kind != Kind.PLAIN) halo(c, glows.getValue(if (p.kind == Kind.GOAL) world.goalGlow else world.ballGlow), p.x, p.y, 0.55f, 0.34f + 0.08f * sin(t * 2.3f + p.x * 1.7f))
        val b = art[face] ?: return; val r = b.width / 2f * pop
        if (p.half == 0f) { box.set(p.x * u - r, p.y * u - r, p.x * u + r, p.y * u + r); c.drawBitmap(b, null, box, img) }
        else { // une barre : trois perles fondues l'une dans l'autre, étirées
            c.save(); c.rotate(p.turn * 180f / PI.toFloat(), p.x * u, p.y * u); val ww = (p.half + PegSim.BAR) * u * pop; val hh = PegSim.BAR * 1.15f * u * pop; box.set(p.x * u - ww, p.y * u - hh, p.x * u + ww, p.y * u + hh); c.drawBitmap(b, null, box, img); c.restore() }
    }
    /** Une perle qui s'en va : elle rétrécit après un tir ; le soir de la fête, elle s'envole en se balançant. */
    private fun leave(c: Canvas, p: Peg, t: Float, feast: Boolean) {
        val age = t - p.off; val b = art[world.lit] ?: return
        if (!feast) { val r = b.width / 2f * (1f - age / 0.22f); box.set(p.x * u - r, p.y * u - r, p.x * u + r, p.y * u + r); c.drawBitmap(b, null, box, img); return }
        val sway = sin(p.ang + p.x * 1.7f + age * (1.5f + 0.3f * sin(p.y * 3f))); val x = p.x + 0.42f * sway * min(1f, age); val y = p.y - 0.35f * age - (1.05f + 0.35f * sin(p.x * 5.3f + p.y)) * age * age; val fade = min(1f, (3.6f - age) / 0.6f)
        val r = b.width / 2f * (1f + 0.22f * min(1f, age)); halo(c, glows.getValue(world.litGlow), x, y, 1.15f, fade * (0.62f + 0.14f * sin(t * 5f + p.x * 4f))); img.alpha = (255 * fade).toInt(); box.set(x * u - r, y * u - r, x * u + r, y * u + r); c.drawBitmap(b, null, box, img); img.alpha = 255
    }
    private fun party(c: Canvas, w: Float, h: Float, x0: Float, y0: Float, dt: Float) {
        if (party < 0f) return; val was = party; party += dt
        if (party < 1f) halo(c, glows.getValue(world.litGlow), px, py, 3f + 9f * party, (1f - party) * 0.9f)
        // des bouquets qui éclatent ailleurs, l'un après l'autre
        for (k in 1..9) { val at = 0.22f * k; if (was < at && party >= at) { val x = (0.08f + 0.84f * Math.random().toFloat()) * w; val y = (0.10f + 0.5f * Math.random().toFloat()) * h; burst((x - x0) / u, (y - y0) / u, 34, if (k % 3 == 0) 0xFFF2DD else if (k % 2 == 0) world.goalGlow else world.litGlow, 5.5f) } }
    }
    private fun sparks(c: Canvas, dt: Float) { val g = glows.getValue(0xFFF2DD); for (s in sparks) { if (s.life <= 0f) continue; s.life -= dt; if (s.life <= 0f) continue; val f = exp(-1.9f * dt); s.vx *= f; s.vy = s.vy * f + 3.2f * dt; s.x += s.vx * dt; s.y += s.vy * dt; val k = s.life / s.full; halo(c, glows[s.rgb] ?: g, s.x, s.y, 0.30f * s.big, 0.55f * k); halo(c, g, s.x, s.y, 0.10f * s.big, k) } }
    fun free() { ground = null; art.clear(); glows.clear(); ball = null; shade = null }
    private companion object { const val TRAIL = 16 }
}
