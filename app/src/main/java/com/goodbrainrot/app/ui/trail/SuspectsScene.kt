package com.goodbrainrot.app.ui.trail

import android.opengl.Matrix
import com.goodbrainrot.app.ui.forest.Actor
import com.goodbrainrot.app.ui.forest.Backdrop
import com.goodbrainrot.app.ui.forest.Buddy
import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.Clearing
import com.goodbrainrot.app.ui.forest.Dress
import com.goodbrainrot.app.ui.forest.Foam
import com.goodbrainrot.app.ui.forest.ForestLight
import com.goodbrainrot.app.ui.forest.ForestScene
import com.goodbrainrot.app.ui.forest.Hat
import com.goodbrainrot.app.ui.forest.Kind
import com.goodbrainrot.app.ui.forest.Mood
import com.goodbrainrot.app.ui.forest.Orbit
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.sheet
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.STex
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.school.Glyphs
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.paintMix
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.turned
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Les huit amis de la forêt qui peuvent se retrouver parmi les suspects ; [Suspect.who] en désigne un. */
internal val FRIENDS = listOf(Kind.TUFT to 7, Kind.FLOP to 6, Kind.CREST to 1, Kind.PLATES to 2, Kind.SPROUT to 0, Kind.CLOUD to 6, Kind.DROP to 3, Kind.PRANCE to 5)

/**
 * La fin de l'enquête : trois amis en rang dans la clairière, leur prénom au cou et leur écharpe ; au-dessus, le mouchoir brodé ; devant,
 * la pelote trouvée en route. L'enfant montre à qui est le mouchoir. Le coupable rougit, montre l'oisillon, et tout le monde fait la fête.
 */
internal class SuspectsScene(private val st: TrailStage, pic: (String) -> STex?) : ForestScene("Trail", pic) {
    private val choice = Choice(st); private val plan = choice.plan; private val letter = plan.joker.letter
    val who = plan.suspects.map { s -> val (k, c) = FRIENDS[s.who]; Actor(Buddy(k, c, Hat.NONE, Foam.NOODLE), Dress(scarf = s.wool.rgb.toLong()), fine = 0.80f).also { it.holds = false } }
    /** Tout est dit et fêté : la cloche attend. */
    @Volatile var done = false; private set
    private val orbit = Orbit(); private lateinit var land: Clearing; private var far: Backdrop? = null
    private lateinit var hanky: SMesh; private lateinit var sign: SMesh; private lateinit var line: SMesh; private lateinit var yarn: SMesh; private lateinit var stump: SMesh; private lateinit var chick: SMesh; private lateinit var badge: SMesh; private lateinit var names: List<SMesh>
    private val taps = ConcurrentLinkedQueue<FloatArray>(); private var age = 0f; private var told = false; private val hop = FloatArray(3) { 9f }; private val push = FloatArray(3); private var pop = false; private var cheer = false
    fun tap(x: Float, y: Float) { taps.add(floatArrayOf(x, y)) }
    init { load() }

    override fun build() {
        val aside = Thread({ earth(); far = Backdrop(picture, "arena_clairiere", floatArrayOf(0.74f, 0.70f)) }, "Trail-grain"); aside.start(); val b = MB(); land = Clearing(b)
        hanky = take(b) { b.wild(CLOTH, 0.04f) { val white = rgb(0xF4EDE0); val blue = rgb(0x7FA0BE)
            for (side in intArrayOf(1, -1)) b.sheet(36, 36, floatArrayOf(0f, 0f, side.toFloat()), { u, v, o -> val low = u; o[0] = v * (0.50f - 0.02f * sin(u * 3.14f)); o[1] = -1.0f * u - 0.045f * (1f - v * v) * (1f - u) * (1f - u); o[2] = 0.032f * sin(v * 5.2f + 0.6f) * (0.25f + low) + side * 0.003f }) { u, v -> val e = max(abs(v), abs(u * 2f - 1f)); if (e > 0.86f && e < 0.93f) b.paint(blue) else b.paint(white) } }
            b.wild(WOOD, 0.14f) { b.paint(rgb(0xB98A55)); for (s in intArrayOf(-1, 1)) b.brick(s * 0.42f, 0.015f, 0.01f, 0.022f, 0.075f, 0.03f, 0.008f) } }
        sign = take(b) { b.wild(CLOTH, 0.08f) { b.paint(rgb(0xA83A44)); glyph(b, letter, 0f, 0f, 0.0064f, 0.052f, true) } }
        line = take(b) { b.wild(WOOD, 0.10f) { b.paint(rgb(0x7A5234)); for (s in intArrayOf(-1, 1)) b.rope(floatArrayOf(s * 1.0f, -3.2f, 0f, s * 0.99f, -1.5f, 0f, s * 0.97f, 0.16f, 0f), 0.050f, 0.040f, 14, 4) }; b.wild(CLOTH, 0.05f) { b.paint(rgb(0xC4A878)); b.rope(floatArrayOf(-0.97f, 0.10f, 0f, -0.45f, 0.02f, 0f, 0f, 0f, 0f, 0.45f, 0.02f, 0f, 0.97f, 0.10f, 0f), 0.011f, 0.011f, 8, 8) } }
        badge = take(b) { b.wild(WOOD, 0.12f) { b.paint(rgb(0xE6CDA2)); b.brick(0f, 0f, 0f, 0.40f, 0.205f, 0.022f, 0.02f) }; b.wild(CLOTH, 0.05f) { b.paint(rgb(0xB08A5A)); for (s in intArrayOf(-1, 1)) b.rope(floatArrayOf(s * 0.33f, 0.18f, 0.02f, s * 0.27f, 0.30f, 0f, s * 0.20f, 0.42f, -0.10f), 0.012f, 0.012f, 8, 5) }; b.wild(SMOOTH, 0.55f) { b.paint(rgb(0xB98B3E)); for (s in intArrayOf(-1, 1)) b.pebble(s * 0.33f, 0.155f, 0.022f, 0.020f, 0.020f, 0.012f, 8, 12) } }
        names = plan.suspects.map { q -> take(b) { b.wild(SMOOTH, 0.16f) { b.paint(rgb(0x27304A)); name(b, q.name) } } }
        yarn = take(b) { b.wild(CLOTH, 0.03f) { b.paint(floatArrayOf(1f, 1f, 1f), 0.80f); b.pebble(0f, 0f, 0f, 0.176f, 0.176f, 0.176f, 16, 24); b.paint(floatArrayOf(1f, 1f, 1f)); for (g in 0 until 7) { val tilt = g * 0.9f; val turn = g * 1.7f; for (k in -2..2) { val h = k * 0.030f; val r = kotlin.math.sqrt(0.196f * 0.196f - h * h); b.push(); b.rotate(turn * 57f, 0f, 1f, 0f); b.rotate(tilt * 57f, 1f, 0f, 0f); b.rope(FloatArray(51) { i -> val a = (i / 3) * 6.2831853f / 16f; when (i % 3) { 0 -> cos(a) * r; 1 -> h; else -> sin(a) * r } }, 0.0145f, 0.0145f, 6, 2); b.pop() } }
            b.rope(floatArrayOf(0.12f, -0.15f, 0.08f, 0.24f, -0.17f, 0.14f, 0.34f, -0.165f, 0.06f, 0.46f, -0.17f, 0.12f), 0.0145f, 0.012f, 7, 6) } }
        stump = take(b) { b.wild(5, 0.05f) { b.turned(floatArrayOf(0f, 0.05f, 0.16f, 0.30f, 0.34f), floatArrayOf(0.36f, 0.33f, 0.29f, 0.28f, 0.27f), 40, 16) { u, v -> b.paintMix(rgb(0x6B4A32), rgb(0x8A6646), 0.5f + 0.5f * sin(u * 62f + 3f * v)) } }; b.wild(WOOD, 0.10f) { b.pebble(0f, 0.335f, 0f, 0.268f, 0.018f, 0.268f, 10, 40, 5f) { dx, _, dz -> b.paintMix(rgb(0xDDBB88), rgb(0xB78A58), 0.5f + 0.5f * sin(38f * kotlin.math.sqrt(dx * dx + dz * dz))) } } }
        chick = take(b) { b.wild(CLOTH, 0.05f) { b.pebble(0f, 0f, 0f, 0.125f, 0.118f, 0.118f, 18, 26) { _, dy, _ -> b.paintMix(rgb(0xE9B23E), rgb(0xF8E3A4), sstep(0.1f, -0.8f, dy)) }; b.paint(rgb(0xE0A636)); for (s in intArrayOf(-1, 1)) b.pebble(s * 0.115f, -0.012f, -0.01f, 0.024f, 0.058f, 0.058f, 10, 14); for (k in 0..2) b.rope(floatArrayOf((k - 1) * 0.01f, 0.105f, 0f, (k - 1) * 0.022f, 0.15f, -0.005f, (k - 1) * 0.045f, 0.17f, -0.015f), 0.007f, 0.003f, 6, 3) }
            b.wild(SMOOTH, 0.3f) { b.paint(rgb(0xDE7F28)); b.pebble(0f, 0f, 0.128f, 0.024f, 0.017f, 0.028f, 10, 12) }; b.wild(SMOOTH, 0.85f) { b.paint(rgb(0x17110D)); for (s in intArrayOf(-1, 1)) b.pebble(s * 0.050f, 0.034f, 0.101f, 0.016f, 0.018f, 0.010f, 10, 12) } }
        aside.join(); hire(*who.toTypedArray())
    }
    /** Un signe d'écolier en ruban épais, aplati ; [k] : taille d'une unité du dessin ; centré sur (x, y) si [mid], sinon posé à gauche. */
    private fun glyph(b: MB, s: String, x: Float, y: Float, k: Float, r: Float, mid: Boolean) { val g = Glyphs.of(s) ?: return; val top = g.strokes.minOf { q -> q.y.minOrNull() ?: 0f }; val low = g.strokes.maxOf { q -> q.y.maxOrNull() ?: 0f }; val ox = if (mid) (g.left + g.right) / 2 else g.left; val oy = if (mid) (top + low) / 2 else 0f
        b.push(); Matrix.scaleM(b.m, 0, 1f, 1f, 0.45f)
        for (q in g.strokes) { val m = max(2, q.n / 3); val p = FloatArray(m * 3) { val j = min((it / 3) * (q.n - 1) / max(1, m - 1), q.n - 1); when (it % 3) { 0 -> x + (q.x[j] - ox) * k; 1 -> y - (q.y[j] - oy) * k; else -> 0f } }
            if (!q.dot) b.rope(p, r, r, 12, 2); for (e in intArrayOf(0, m - 1)) b.pebble(p[e * 3], p[e * 3 + 1], 0f, r, r, r, 10, 14) }
        b.pop() }
    /** Le prénom : la première lettre bien plus grande ; tout tient dans l'étiquette. Les petites lettres se glissent sous la barre d'un T. */
    private fun name(b: MB, n: String) { val g = n.map { Glyphs.of("$it")!! }; val big = 0.0033f; val small = 0.0017f; fun k(i: Int): Float { return if (i == 0) big else small }; fun gap(i: Int): Float { return if (i == 0 && n[0] in "TFPVYГТУР" && n[1] !in "bdfhijklt") -0.045f else 0.045f }; var w = 0f; for (i in g.indices) w += (g[i].right - g[i].left) * k(i) + (if (i < g.lastIndex) gap(i) else 0f); val fit = min(1f, 0.70f / w); var x = -w * fit / 2
        for (i in g.indices) { glyph(b, "${n[i]}", x, if (i == 0) 0.165f else 0.006f, k(i) * fit, (if (i == 0) 0.026f else 0.015f) * fit, false); x += ((g[i].right - g[i].left) * k(i) + gap(i)) * fit } }

    private val m = FloatArray(16); private fun at(x: Float, y: Float, z: Float, s: Float = 1f, yaw: Float = 0f, pitch: Float = 0f, roll: Float = 0f): FloatArray { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, y, z); if (yaw != 0f) Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f); if (pitch != 0f) Matrix.rotateM(m, 0, pitch, 1f, 0f, 0f); if (roll != 0f) Matrix.rotateM(m, 0, roll, 0f, 0f, 1f); Matrix.scaleM(m, 0, s, s, s); return m }
    private val out = FloatArray(2)
    /** Qui est sous le doigt, ou -1. */
    private fun under(x: Float, y: Float): Int { var best = -1; var d = 9f; for (i in who.indices) { val a = who[i]; if (!where(a.x, 0.75f, 0.2f, out)) continue; val e = abs(out[0] - x); if (e < d) { d = e; best = i } }; if (best < 0) return -1; val a = who[best]; where(a.x + STEP(wide) / 2, 1.75f, 0f, out); val r = out[0]; val t = out[1]; where(a.x - STEP(wide) / 2, -0.15f, 0.3f, out); return if (x in out[0]..r && y in t..out[1]) best else -1 }
    private val wide get() = viewW > viewH
    private fun STEP(w: Boolean) = if (w) 1.22f else 0.93f
    /** Où toucher pour répondre juste (les essais). */
    fun aim(): FloatArray? = if (choice.won >= 0f || age < 1f) null else { val o = FloatArray(2); if (where(who[plan.culprit].x, 0.6f, 0.3f, o)) o else null }

    override fun frame(dt: Float) {
        beasts.clear(); light.balls.fill(0f); if (who.all { it.beast != null }) age += dt; val w = wide; val won = choice.won
        ForestLight.golden(light, camD); back[3] = 1f; light.focusNear = 0f; light.blurNear = 0f; light.focusFar = camD + 1.6f; light.blurFar = 0.14f; light.blurMax = 0.5f
        if (age > 0.8f && !told) { told = true; st.say(Line.HANKY) }
        val hx = if (w) -1.95f else 0f; val hy = if (w) 1.70f else 2.86f; val hz = if (w) 0.05f else -0.55f; val hk = if (w) 0.94f else 1.12f; val cx = if (w) 0.75f else 0f
        orbit.pose(0f, 7f); orbit.aim(0f, if (w) 0.94f else 1.42f, 0f); if (age <= dt) orbit.jump(); diorama(orbit, dt, if (w) 5.9f else 3.02f, if (w) 2.35f else 3.3f); shadowBox(0f, 0.9f, 0f, 3.6f)
        while (true) { val t = taps.poll() ?: break; if (won >= 0f || age < 0.8f) continue; if (where(hx, hy - 0.5f * hk, hz, out) && abs(out[0] - t[0]) * viewW < 0.09f * viewH.coerceAtMost(viewW * 2) && abs(out[1] - t[1]) < 0.09f) { st.name(letter); continue }
            val i = under(t[0], t[1]); if (i < 0) continue; if (choice.pick(i)) { who[i].startle(); hop[i] = 0f } else { hop[i] = 0f; who[i].play(Actor.Do.NOPE, 1.7f); who[i].laugh(1.2f) } }
        choice.step(dt); reveal(dt)
        for ((i, a) in who.withIndex()) { hop[i] += dt; push[i] += ((if (a.busy) 1f else 0f) - push[i]) * min(1f, dt * 9f); a.x = cx + (i - 1) * STEP(w); a.z = -0.06f * abs(i - 1) + 0.30f * sstep(0f, 0.8f, if (i == plan.culprit) choice.won else -1f); a.yaw = -(i - 1) * 6f; a.size = if (w) 0.92f else 0.84f
            if (choice.won < 0f && !a.busy) { if (age > 0.8f && age - dt <= 0.8f + i * 0.5f && age > 0.8f + i * 0.5f) a.wave(); a.lookAt(a.x * 0.4f, 1.1f, 4f) } else if (choice.won > 0.9f && i != plan.culprit) a.lookAt(who[plan.culprit].x, 1.2f, 0.4f) else a.lookAhead()
            a.act(dt); cast(a, 0.55f); if (a.beast != null) tag(i, a) }
        // le mouchoir et la pelote : les deux indices restent sous les yeux
        val glow = if (choice.glow) 0.5f + 0.5f * sin(clock * 4f) else 0f; put(line, at(hx, hy, hz, hk), 0f, true, false); val sway = 2.5f * sin(clock * 1.2f); put(hanky, at(hx, hy, hz + 0.01f, hk, 0f, sway), 0.5f, true, false)
        Matrix.translateM(m, 0, 0f, -0.52f, 0.045f); put(sign, m, 0.2f, false, false).glow = 0.55f * glow
        val sx = if (w) hx + 0.05f else 0f; val sz = if (w) 0.75f else 2.45f; val sk = if (w) 1.1f else 0.74f; put(stump, at(sx, 0f, sz, sk), 0f, true, false).closed = true; val c = rgb(plan.clue.rgb.toLong()); put(yarn, at(sx - 0.03f, 0.51f * sk, sz, sk, 24f), 0.3f, true, false).let { it.tint[0] = c[0]; it.tint[1] = c[1]; it.tint[2] = c[2] }
        land.draw(this, clock, false, w); dusts(dt)
    }
    private fun tag(i: Int, a: Actor) { val r = a.rig; val s = if (wide) 1.24f else 1.04f; val z = r.chest[2] + r.trunkR * 0.98f + 0.16f + 0.10f * push[i]; val y = max(0.24f, r.chest[1] - 0.10f); at(r.chest[0], y, z, s, a.yaw * 0.5f, -7f, 2f * sin(clock * 1.5f + i) + 5f * sin(hop[i] * 16f) * kotlin.math.exp(-hop[i] * 3f)); put(badge, m, 0f, true, false)
        Matrix.translateM(m, 0, 0f, 0f, 0.026f); val t = put(names[i], m, 0f, false, false); if (choice.glow && i == plan.culprit) { t.glow = 0.5f + 0.4f * sin(clock * 4f); t.tint[0] = 2.2f; t.tint[1] = 1.4f; t.tint[2] = 0.7f } }
    /** Le coupable sursaute, rougit, puis l'oisillon sort de derrière lui et se pose sur sa tête ; tous sautent de joie. */
    private fun reveal(dt: Float) {
        val t = choice.won; if (t < 0f) return; val c = who[plan.culprit]
        if (t > 1.0f && !pop) { pop = true; c.play(Actor.Do.SHY, 4.2f); hearts(c.x, 1.5f, 0.3f, 4) }
        if (t > 2.0f) { val u = ((t - 2.0f) / 0.7f).coerceIn(0f, 1f); val k = c.rig.skull; val rise = 1f - (1f - u) * (1f - u); val y = k[1] + c.rig.skullR * (-0.4f + 1.42f * rise) + 0.09f + 0.22f * sin(3.1416f * u) + (if (cheer) 0.05f * abs(sin(t * 9f)) else 0f); put(chick, at(k[0], y, k[2] - 0.10f * (1f - rise) + 0.02f, 1.05f, 14f * sin(t * 1.4f), 0f, 5f * sin(t * 4f)), 0.6f, true, false) }
        if (t > 5.6f && !cheer) { cheer = true; for (a in who) a.play(Actor.Do.CHEER, 4f); for (a in who) stars(a.x, 1.3f, 0.3f, 6, 1.1f) }
        if (cheer && rnd.nextFloat() < dt * 40f) confetti(); if (t > 9f) done = true
        c.mood = Mood.GLAD
    }
    override fun solids() { painted(far, 0f, 1f); super.solids() }
}
