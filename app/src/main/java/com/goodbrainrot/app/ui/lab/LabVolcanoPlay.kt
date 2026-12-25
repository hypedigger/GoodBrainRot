package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Le volcan de mousse. On prend un récipient, on l'amène au-dessus du cratère : il se penche à mesure qu'il s'approche, et ça coule
 * vraiment quand la surface dépasse le bec. Un simple toucher verse une petite dose. Les récipients se remplissent en revenant à leur place.
 */
internal class VolcanoPlay(st: LabStage) : Play(st) {
    override val lab = Lab.VOLCANO
    override fun look(tall: Boolean) = if (tall) Look(0f, 1.22f, 0.62f, 31f, 2.20f, 2.9f, 44f, 2.7f) else Look(0f, 0.92f, 0.16f, 24f, 3.55f, 2.12f, 34f, 2.2f)

    private enum class What { SODA, VINEGAR, SOAP, DYE }
    private class Tool(val what: What, val v: Vessel, val hx: Float, val hz: Float, val sole: Float, val full: Float, val steep: Float, val yaw0: Float, val rgb: Int = 0xFFFFFF, val size: Float = 1f) {
        var x = hx; var y = sole; var z = hz; var yaw = yaw0; var n = 0f; var fill = full; var state = HOME; var t = 0f; var given = 0f; var drop = 0f; var flow = 0f; var wx = hx; var wy = sole; var wz = hz; var wn = 0f; val m = FloatArray(16); val lip = FloatArray(3); var hop = 0f; var cork = 0f; var side = -1f; var ran = 0f
        fun home() { if (state != HOME) state = BACK; wx = hx; wy = sole; wz = hz; wn = 0f }
        fun pose() { M4.set(m, x, y + 0.10f * hop, z, size, yaw, 0f, -n * steep); M4.apply(m, v.lipX, v.lipY, 0f, lip) }
    }
    private val tools: List<Tool>; private val rackX: Float; private val rackZ: Float
    private val mix = VolcanoMix(); private val foam: Foam; private val fizz: Fizz
    private var grab: Tool? = null; private var fx = 0f; private var fy = 0f; private var quiet = 0f; private var told = true; private var wiping = 0f; private var tossed = 0f; private var beat = 0f; private var gurgle = 0f; private var puff = 0f
    /** Ce qui tombe d'un récipient : place, vitesse, taille ; sorte et couleur à part. */
    private val fall = FloatArray(460 * 7); private val kinds = IntArray(460); private val tints = IntArray(460); private var nf = 0; private var seq = 0; private val o3 = FloatArray(3)

    init {
        val tall = st.tall; val rx = if (tall) 0f else 1.86f; val rz = if (tall) 3.24f else 1.98f; rackX = rx; rackZ = rz
        tools = listOf(
            if (tall) Tool(What.SODA, Props.cup, -1.40f, 1.58f, 0.055f, 0.86f, 1.95f, 2.5f) else Tool(What.SODA, Props.cup, -3.35f, -0.35f, 0.055f, 0.86f, 1.95f, 0.25f),
            if (tall) Tool(What.VINEGAR, Props.carafe, 0.02f, 1.84f, 0.06f, 0.66f, 1.85f, -0.4f, 0xFFD24A) else Tool(What.VINEGAR, Props.carafe, -2.05f, 1.68f, 0.06f, 0.66f, 1.85f, -0.3f, 0xFFD24A),
            if (tall) Tool(What.SOAP, Props.flask, 1.40f, 1.58f, 0.05f, 0.74f, 1.25f, 2.4f, 0x7FD66A) else Tool(What.SOAP, Props.flask, 2.80f, -0.15f, 0.05f, 0.74f, 1.25f, 2.6f, 0x7FD66A)
        ) + DYES.mapIndexed { k, c -> Tool(What.DYE, Props.vial, rx + (k - 2) * Props.RACK, rz, 0.150f, 0.80f, 2.1f, PI.toFloat() / 2, c, VIAL) }
        for (a in tools) a.pose()
        foam = Foam(if (tall) 150 else 195, if (tall) 172 else 150, 0.04f, if (tall) -3.0f else -3.9f, -2.3f, st.edge) { x, z -> Cone.height(x - Cone.X, z - Cone.Z) }; fizz = Fizz(foam)
    }
    override val messy: Boolean get() = mix.made > 0.01f || mix.soda > 0f || mix.vinegar > 0f || mix.soap > 0f || mix.coloured || foam.live > 0
    override fun reset() { wiping = 0.55f; for (t in tools) t.home() }

    // ------------------------------------------------------------------ le doigt
    override fun down(x: Float, y: Float): Boolean {
        if (wiping > 0f) return false; var g = 56f; var best: Tool? = null
        for (t in tools) { val h = t.v.height * t.size; val q = min(st.gap(x, y, t.x, t.y + h * 0.3f, t.z), st.gap(x, y, t.x, t.y + h * 0.75f, t.z)); if (q < g) { g = q; best = t } }
        val t = best ?: return false; grab = t; fx = x; fy = y; st.cue(Cue.GRAB); if (t.state == HOME) { t.hop = 0.35f; if (t.what == What.DYE) st.cue(Cue.CORK) }; return true
    }
    override fun move(x: Float, y: Float) { val t = grab ?: return; if (t.state != HELD) { t.state = HELD; t.given = 0f }; fx = x; fy = y }
    override fun up(tap: Boolean) { val t = grab ?: return; grab = null; if (tap && t.state != AUTO) { t.state = AUTO; t.t = 0f; t.given = 0f } else if (t.state == HELD) t.home() }

    /** Où le doigt porte le récipient, et combien il se penche. */
    private fun follow(t: Tool) {
        val r = st.aim(fx, fy - 26f * st.dp * st.aspect); val zp = Cone.Z + 0.50f; val k = (zp - r[2]) / r[5]; var px = r[0] + r[3] * k; var py = r[1] + r[4] * k; var pz = zp
        if (py < 0.32f) { val q = (0.32f - r[1]) / r[4]; px = r[0] + r[3] * q; pz = r[2] + r[5] * q; py = 0.32f }
        t.wn = ss(1.55f, 0.42f, hypot(px - Cone.X, (pz - zp) * 1.2f)) * ss(0.75f, 1.45f, py); val lim = if (st.tall) 2.1f else 3.7f; t.wx = px.coerceIn(-lim, lim); t.wz = pz
        var low = 0.06f; for (a in 0..4) low = max(low, 0.10f + Cone.height(t.wx + 0.34f * OX[a] - Cone.X, t.wz + 0.34f * OZ[a] - Cone.Z)); t.wy = max(low, py - t.v.height * t.size * 0.5f)
    }
    private fun drive(t: Tool, dt: Float) {
        t.hop = ease(t.hop, 0f, 9f, dt)
        when (t.state) {
            HELD -> follow(t)
            AUTO -> { t.t += dt; t.wx = Cone.X + (if (t.hx < Cone.X + 0.05f) -0.95f else 0.95f); t.wy = Cone.TOP + 0.25f; t.wz = Cone.Z + 0.35f; t.wn = if (t.t > 0.42f) 1f else 0f; if (t.given >= (if (t.what == What.SODA || t.what == What.VINEGAR) 0.55f else 0.99f) || t.t > 4.5f) t.home() }
            BACK -> if (hypot(t.x - t.hx, t.z - t.hz) < 0.05f && near(t.y, t.sole, 0.03f)) { t.state = HOME; st.cue(Cue.CLINK, 0.6f) }
        }
        if (t.state == HELD || t.state == AUTO) { val off = t.wx - Cone.X; if (off * t.side < -0.30f || t.n < 0.02f) t.side = if (off < 0f) -1f else 1f }
        val quick = if (t.state == HELD) 16f else 7.5f; t.n = ease(t.n, t.wn, if (t.wn > t.n) 6.5f else 9f, dt)
        val rest = t.state == HOME || t.state == BACK; t.yaw = easeAngle(t.yaw, if (rest) t.yaw0 else if (t.side < 0f) 0.32f else PI.toFloat() - 0.32f, if (t.state == HELD) 9f else 7f, dt)
        val d = hypot(t.x - t.hx, t.z - t.hz); val lift = if (t.state == BACK) min(1.4f, d * 0.9f) * ss(0.02f, 0.5f, d) else 0f; var gx = t.wx; var gy = t.wy + lift; var gz = t.wz
        // au-dessus du cratère, c'est le bec qui vise ; ailleurs, le fond du récipient suit
        if (t.state != BACK && t.n > 0.02f) { val k = t.n; M4.set(t.m, 0f, 0f, 0f, t.size, t.yaw, 0f, -k * t.steep); M4.apply(t.m, t.v.lipX, t.v.lipY, 0f, o3); gx = mixf(gx, Cone.X - 0.03f * cs(t.yaw) - o3[0], k); gy = mixf(gy, max(0.2f, Cone.TOP + 0.30f - o3[1]), k); gz = mixf(gz, Cone.Z + 0.03f * sn(t.yaw) - o3[2], k) }
        t.x = ease(t.x, gx, quick, dt); t.y = ease(t.y, gy, quick, dt); t.z = ease(t.z, gz, quick, dt); t.pose()
        t.cork = ease(t.cork, if (t.what == What.DYE && (t.state != HOME || grab === t)) 1f else 0f, 10f, dt); if (t.state == HOME) t.fill = ease(t.fill, t.full, 3.5f, dt); pour(t, dt)
    }
    private fun over(t: Tool) = hypot(t.lip[0] - Cone.X, t.lip[2] - Cone.Z) < Cone.HOLE * 0.85f && t.lip[1] > Cone.TOP
    private fun pour(t: Tool, dt: Float) {
        t.flow = 0f; if (t.state == HOME) return
        if (t.what == What.SOAP || t.what == What.DYE) { // goutte à goutte
            if (t.n > 0.80f && over(t)) { t.drop -= dt; if (t.drop <= 0f && (t.state != AUTO || t.given < 0.99f)) { t.drop = 0.30f; t.given += 0.34f; t.fill = max(0.10f, t.fill - 0.045f); spill(t.lip[0], t.lip[1] - 0.02f, t.lip[2], 0f, 0f, 0f, 0.034f, if (t.what == What.SOAP) SOAP else DYE, t.rgb); st.cue(Cue.DROP) } } else t.drop = min(t.drop, 0.12f); return
        }
        val head = level(t) - t.lip[1] + 0.015f; if (head <= 0f || t.fill < 0.02f || t.n < 0.35f) { t.ran = 0f; return }
        t.flow = min(0.62f, 0.10f + head * 5.5f); val used = min(t.fill, t.flow * dt); t.fill -= used; t.ran += dt; val dose = used * (if (t.what == What.SODA) 1.9f else 2.3f); t.given += dose
        if (t.what == What.SODA) { puff += t.flow * dt * 1000f; while (puff > 1f) { puff -= 1f; seq++; val a = rnd(seq, 3) * TAU; val r = 0.075f * rnd(seq, 4); spill(t.lip[0] + sn(a) * r, t.lip[1] - 0.01f - 0.03f * rnd(seq, 5), t.lip[2] + cs(a) * r, cs(t.yaw) * 0.10f, -0.3f - 0.5f * rnd(seq, 6), -sn(t.yaw) * 0.10f, 0.006f + 0.010f * rnd(seq, 7), GRAIN, 0xFBF8F2) }; if (over(t)) mix.addSoda(dose) }
        else if (over(t) && t.ran > 0.10f) mix.addVinegar(dose)
        gurgle -= dt; if (gurgle <= 0f) { gurgle = 0.16f; st.cue(if (t.what == What.SODA) Cue.POWDER else Cue.STREAM, t.flow / 0.6f) }
    }
    private fun spill(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, size: Float, kind: Int, rgb: Int) { if (nf >= 455) return; val o = nf * 7; fall[o] = x; fall[o + 1] = y; fall[o + 2] = z; fall[o + 3] = vx; fall[o + 4] = vy; fall[o + 5] = vz; fall[o + 6] = size; kinds[nf] = kind; tints[nf++] = rgb }
    private fun level(t: Tool) = t.v.surface(t.m, t.fill)
    /** Haut de ce qu'il y a dans le cratère. */
    private fun bed() = Cone.FLOOR + sqrt(mix.level) * (Cone.TOP - 0.10f - Cone.FLOOR)
    private fun brim() = max(foam.top(Cone.X, Cone.Z), bed())

    // ------------------------------------------------------------------ le temps qui passe
    override fun step(dt: Float) {
        for (t in tools) drive(t, dt)
        val y1 = brim(); var i = 0
        while (i < nf) { val o = i * 7; fall[o + 4] -= 9.8f * dt; for (k in 0..2) fall[o + k] += fall[o + 3 + k] * dt; if (fall[o + 1] >= y1) { i++; continue }
            if (kinds[i] == SOAP) { mix.addSoap(0.34f); st.cue(Cue.PLOP, 0.5f) } else if (kinds[i] == DYE) { mix.addDye(tints[i], 0.34f); st.cue(Cue.PLOP, 0.5f) }; nf--; System.arraycopy(fall, nf * 7, fall, o, 7); kinds[i] = kinds[nf]; tints[i] = tints[nf] }
        if (wiping > 0f) { wiping -= dt; foam.shrink(1f - min(1f, dt * 9f)); if (wiping <= 0f) { foam.clear(); fizz.clear(); mix.reset(); told = true; quiet = 0f } }
        else {
            val made = mix.step(dt); foam.body = mix.body; foam.busy = mix.busy; foam.dyed = mix.coloured; if (made > 0f) { foam.well(made, mix.rgb); told = false; quiet = 0f }
            // une grosse dose lance de courtes gerbes
            val rush = max(0f, mix.rate - 0.34f) * mix.body; tossed += dt * rush * 95f; while (tossed > 1f) { tossed -= 1f; fizz.toss(min(1f, 0.42f + mix.rate * 0.55f), 0.0010f, mix.rgb) }
            beat -= dt; if (mix.busy && beat <= 0f) { beat = 0.22f; st.cue(if (rush > 0.05f) Cue.GUSH else Cue.FIZZ, min(1f, 0.3f + mix.rate)) }
            if (foam.fell > 0.004f) { foam.fell = 0f; fizz.drip(foam.fellX, -(foam.z0 + foam.nz * foam.dx - foam.edge), foam.edge + 0.05f, mix.rgb) }
            if (!mix.busy && !told) { quiet += dt; if (quiet > 0.7f) { told = true; if (mix.size == VolcanoMix.Size.BURP) st.cue(Cue.BURP); st.find(when { mix.size == VolcanoMix.Size.FLOOD -> Find.FLOOD; mix.size == VolcanoMix.Size.VOLCANO -> Find.VOLCANO; mix.body < 0.3f && mix.spent > 0.7f -> Find.FIZZ; else -> Find.BURP }) } }
        }
        foam.step(dt); fizz.step(dt, mix.rate, mix.body, mix.rgb); if (fizz.pops > 0) { fizz.pops = 0; st.cue(Cue.POP, 0.3f) }
        // personne ne touche : le prochain récipient utile sautille
        if (st.idle > 5f && !mix.busy && wiping <= 0f && foam.live < 40) { val w = if (mix.soda < 0.2f) 0 else if (mix.vinegar < 0.05f) 1 else -1; val p = (st.idle - 5f) % 3.2f; if (w >= 0 && p < 0.9f) tools[w].hop = max(tools[w].hop, 0.9f * abs(sn(p / 0.9f * TAU))) }
    }

    // ------------------------------------------------------------------ ce qu'on voit
    override fun draw(s: Shot) {
        st.put(Props.volcano, How.SOLID, Cone.X, 0f, Cone.Z).tint[3] = 2f; st.put(Props.rack, How.SOLID, rackX, 0f, rackZ)
        for (i in 0 until 5) { val a = TREES[i * 2]; st.put(Props.tree, How.SOLID, Cone.X + sn(a) * 1.64f, Cone.BOARD, Cone.Z + cs(a) * 1.64f, TREES[i * 2 + 1], i * 1.3f) }
        for (i in 0 until 6) { val a = STONES[i]; val r = 1.60f + 0.06f * rnd(i, 1); st.put(Props.pebble, How.SOLID, Cone.X + sn(a) * r, Cone.BOARD + 0.02f, Cone.Z + cs(a) * r, 0.6f + 0.7f * rnd(i, 2), i * 2f) }
        for (t in tools) {
            if (t.what == What.SODA) { copy(s.put(t.v.shell), t); val c = copy(s.put(t.v.inside), t); heap(t, c); c.glow[0] = 1f; c.glow[1] = 0.95f; c.glow[2] = 0.88f; c.glow[3] = 0.16f }
            else { copy(s.put(t.v.shell, How.GLASS), t); val c = copy(s.put(t.v.inside, How.CLEAR, t.rgb), t); c.cut[1] = 1f; c.cut[3] = level(t); c.tint[3] = if (t.what == What.VINEGAR) 0.55f else 0.7f; c.glow[1] = if (t.what == What.DYE) 0.72f else if (t.what == What.SOAP) 0.40f else 0.42f }
            if (t.what == What.SOAP) copy(s.put(Props.spout), t); if (t.what == What.VINEGAR && t.ran > 0f) stream(s, t)
            if (t.what == What.DYE) { // le bouchon attend devant pendant qu'on verse
                val k = t.cork; M4.apply(t.m, 0f, 0.46f, 0f, o3); val q = ss(0f, 1f, k); val c = s.put(Props.cork); M4.set(c.m, mixf(o3[0], t.hx + 0.02f, q), mixf(o3[1], 0.09f, ss(0.2f, 1f, k)) + 0.9f * k * (1f - k), mixf(o3[2], t.hz + 0.36f, q), VIAL, t.hx * 3f * k, 0f, k * 1.62f) }
        }
        // le mélange au fond du cratère
        val up = foam.inside; if (up > 0f) lit(s.put(Props.pool, How.SOLID, blend(0xF6F8FC, mix.rgb, if (mix.coloured) 0.45f else 0f), 0f), up - 0.012f)
        else if (mix.level > 0.004f && foam.at(Cone.X, Cone.Z) < 0.05f) { val dry = mix.vinegar <= 0f && mix.spent <= 0f; lit(s.put(if (dry) Props.pool else Props.pond, How.SOLID, if (dry) 0xF8F6F0 else blend(mix.rgb, 0xFFD88A, if (mix.coloured) 0.1f else 0.45f), 0f), bed()) }
        s.foam = foam; fizz.draw(s)
        for (i in 0 until nf) { val o = i * 7; if (kinds[i] == GRAIN) s.bit(Shot.GRAIN, fall[o], fall[o + 1], fall[o + 2], fall[o + 6], tints[i], 1f, 0f, 1f - fall[o + 4] * 0.10f) else s.bit(Shot.DROP, fall[o], fall[o + 1], fall[o + 2], fall[o + 6], tints[i], 1f, 0f, 1.15f - fall[o + 4] * 0.08f) }
    }
    /** Au fond du cratère il ferait trop noir : un peu de lumière à travers la mousse. */
    private fun lit(t: Thing, y: Float) { M4.set(t.m, Cone.X, y, Cone.Z); for (k in 0..2) t.glow[k] = t.tint[k]; t.glow[3] = 0.10f * ss(Cone.TOP - 0.05f, Cone.TOP - 0.35f, y) }
    private fun copy(o: Thing, t: Tool): Thing { t.m.copyInto(o.m); return o }
    /** La poudre ne se met à plat qu'à moitié : elle garde une pente. */
    private fun heap(t: Tool, c: Thing) { val k = 0.42f / t.size; val x = t.m[4] * k; val y = max(0.2f, t.m[5] * k + 0.58f); val z = t.m[6] * k; val l = 1f / sqrt(x * x + y * y + z * z); c.cut[0] = x * l; c.cut[1] = y * l; c.cut[2] = z * l; c.cut[3] = t.v.surface(t.m, t.fill, x * l, y * l, z * l) }
    private fun stream(s: Shot, t: Tool) {
        val y0 = t.lip[1] - 0.005f; val y1 = max(brim() - 0.02f, y0 - 6.9f * t.ran * t.ran - 0.02f); val r = 0.026f + 0.045f * t.flow; val c = s.put(Props.stream, How.CLEAR, t.rgb); val m = c.m; val ex = cs(t.yaw) * 0.055f; val ez = -sn(t.yaw) * 0.055f
        m.fill(0f); m[0] = r; m[10] = r; m[4] = ex + 0.006f * sn(st.time * 31f); m[5] = y1 - y0; m[6] = ez; m[12] = t.lip[0]; m[13] = y0; m[14] = t.lip[2]; m[15] = 1f; c.tint[3] = 0.55f; c.glow[1] = 0.70f
        val f = (st.time * 30).toInt(); if (t.ran > 0.2f) for (k in 0..2) { val a = rnd(f * 3 + k, 1) * TAU; val q = 0.05f + 0.05f * rnd(k, 2); s.bit(Shot.DROP, t.lip[0] + ex + sn(a) * q, y1 + 0.03f + 0.05f * rnd(f + k, 3), t.lip[2] + ez + cs(a) * q, 0.010f, t.rgb, 0.9f) }
    }
    override fun mini(s: Shot, x: Float, y: Float, z: Float, k: Float) { val q = 0.27f * k; st.put(Props.volcano, How.SOLID, x, y, z, q); st.put(Props.cap, How.SOLID, x, y, z, q); for (i in 0..2) { val a = TREES[i * 2]; st.put(Props.tree, How.SOLID, x + sn(a) * 1.64f * q, y + Cone.BOARD * q, z + cs(a) * 1.64f * q, q * 1.2f) } }

    companion object {
        private const val HOME = 0; private const val HELD = 1; private const val AUTO = 2; private const val BACK = 3; private const val GRAIN = 0; private const val SOAP = 1; private const val DYE = 2; const val VIAL = 1.25f
        val DYES = intArrayOf(0xE0244E, 0xF07A14, 0xFFD21E, 0x3FA535, 0x1F5FE0)
        private val OX = floatArrayOf(0f, 1f, -1f, 0f, 0f); private val OZ = floatArrayOf(0f, 0f, 0f, 1f, -1f)
        private val TREES = floatArrayOf(-2.2f, 1f, -1.75f, 0.72f, 2.45f, 0.9f, 1.5f, 0.62f, 3.0f, 1.1f); private val STONES = floatArrayOf(0.7f, 0.9f, -0.8f, -1.35f, 2.0f, 0.15f)
    }
}
