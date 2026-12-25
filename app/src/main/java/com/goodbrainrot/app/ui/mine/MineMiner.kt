package com.goodbrainrot.app.ui.mine

import com.goodbrainrot.app.ui.ball.PI_F
import com.goodbrainrot.app.ui.ball.TWO_PI
import com.goodbrainrot.app.ui.ball.mul
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Une place et une orientation dans l'espace, à enchaîner de morceau en morceau. */
internal class Joint { var x = 0f; var y = 0f; var z = 0f; val q = floatArrayOf(0f, 0f, 0f, 1f)
    fun turnX(vx: Float, vy: Float, vz: Float): Float { val ux = q[1] * vz - q[2] * vy + q[3] * vx; val uy = q[2] * vx - q[0] * vz + q[3] * vy; val uz = q[0] * vy - q[1] * vx + q[3] * vz; ry = vy + 2f * (q[2] * ux - q[0] * uz); rz = vz + 2f * (q[0] * uy - q[1] * ux); return vx + 2f * (q[1] * uz - q[2] * uy) }
    var ry = 0f; var rz = 0f
    /** Pose ce morceau à ([ax], [ay], [az]) dans le repère de [p], tourné de yaw, puis rx, puis rz. */
    fun on(p: Joint, ax: Float, ay: Float, az: Float, yaw: Float = 0f, rx: Float = 0f, rzz: Float = 0f): Joint {
        val s = p.s; val nx = p.turnX(ax * s, ay * s, az * s); x = p.x + nx; y = p.y + p.ry; z = p.z + p.rz; this.s = s
        val a = sin(yaw / 2f); val b = cos(yaw / 2f); val c = sin(rx / 2f); val d = cos(rx / 2f); val e = sin(rzz / 2f); val f = cos(rzz / 2f); val x0 = b * c; val y0 = a * d; val z0 = -a * c; val w0 = b * d
        mul(p.q[0], p.q[1], p.q[2], p.q[3], x0 * f + y0 * e, y0 * f - x0 * e, w0 * e + z0 * f, w0 * f - z0 * e, q); return this
    }
    var s = 1f
    /** Tend le bas du morceau (-y) vers une direction de longueur 1. */
    fun aim(dx: Float, dy: Float, dz: Float) { val w = 1f - dy; if (w < 1e-3f) { q[0] = 1f; q[1] = 0f; q[2] = 0f; q[3] = 0f; return }; val l = 1f / sqrt(dz * dz + dx * dx + w * w); q[0] = -dz * l; q[1] = 0f; q[2] = dx * l; q[3] = w * l }
}

// ===========================================================================
// « Mine de rien » — le mineur en mouvement : marche, martèle (tout le corps tremble), souffle, fête, conduit la foreuse. Les bras
// suivent les poignées de l'outil (deux os, coude calculé). Rien d'aléatoire : tout vient de l'état du jeu et de l'horloge.
// ===========================================================================
internal class MineMiner {
    companion object { const val S = 1.30f; private const val UP = 0.165f; private const val LOW = 0.185f; private const val HIP = 0.362f }
    val root = Joint(); val torso = Joint(); val head = Joint(); val eyes = Joint(); val upper = Array(2) { Joint() }; val lower = Array(2) { Joint() }; val leg = Array(2) { Joint() }; val boot = Array(2) { Joint() }; val tool = Joint(); val tip = Joint(); val wheel = Array(4) { Joint() }
    private val hand = Joint(); private val sh = Joint()
    var blink = 0f; private set; var gear = 0
    /** Le travail (0 à 1), lissé, et la joie du passage ouvert. */
    private var work = 0f; private var run = 0f; private var joy = 0f; private var lean = 0f; private var spin = 0f; private var lastYaw = 0f; private var steer = 0f
    /** Lampe du casque : place et direction. */
    val lamp = FloatArray(3); val beam = FloatArray(3)
    /** Bout de l'outil, là où la roche éclate. */
    val point = FloatArray(3)

    fun pose(x: Float, z: Float, yaw: Float, walk: Float, speed: Float, working: Float, cheer: Boolean, gear: Int, clock: Float, dt: Float) {
        this.gear = gear; val k = 1f - exp(-dt * 14f); work += (working - work) * k; run += (min(1f, speed / 2.6f) - run) * k; joy += ((if (cheer) 1f else 0f) - joy) * (1f - exp(-dt * 8f)); var dy = yaw - lastYaw; while (dy > PI_F) dy -= TWO_PI; while (dy < -PI_F) dy += TWO_PI; lastYaw = yaw; if (dt > 0f) steer += ((dy / dt).coerceIn(-6f, 6f) - steer) * k
        val cycle = clock % 3.7f; blink = if (cycle < 0.13f) -0.92f * sin(cycle / 0.13f * PI_F) else 0f; val ride = gear == 4
        val hop = joy * abs(sin(clock * 7.5f)) * 0.22f; val buzz = work * 0.010f * sin(clock * 88f); val breath = sin(clock * 2.3f)
        root.x = x; root.y = hop; root.z = z; root.s = S; root.q[0] = 0f; root.q[1] = sin(yaw / 2f); root.q[2] = 0f; root.q[3] = cos(yaw / 2f)
        if (ride) { ride(walk, clock, dt, buzz, breath); light(); return }
        // un pas tous les 0,62 : les jambes balancent, le bassin monte et descend
        val ph = walk / 0.62f * PI_F; val sw = sin(ph) * run; val up = abs(cos(ph)) * run; lean = 0.17f * run + 0.24f * work; val crouch = 0.030f * work
        torso.on(root, buzz * 0.6f, HIP + 0.028f * up - crouch + 0.004f * breath, 0.02f * work + buzz, 0.10f * sw, lean, 0.05f * sin(ph) * run - 0.04f * steer * 0.2f)
        for (i in 0..1) { val s = if (i == 0) 1f else -1f; val a = -s * sw * 0.72f + work * (if (i == 0) -0.34f else 0.26f); val lift = max(0f, -s * cos(ph)) * run; leg[i].on(root, s * 0.098f, HIP - 0.012f + 0.028f * up - crouch, 0f, 0f, a, s * 0.03f + work * s * 0.10f); val c = cos(a); val d = sin(a); boot[i].on(root, s * (0.104f + 0.022f * work), HIP - 0.012f + 0.028f * up - crouch - 0.206f * c + 0.045f * lift, -0.206f * d, 0f, a * 0.55f + 0.5f * lift * run) ; if (boot[i].y < root.y + 0.150f * S) boot[i].y = root.y + 0.150f * S }
        head.on(torso, 0f, 0.385f, 0.012f, 0.05f * sin(clock * 0.9f) * (1f - work) * (1f - run) + 0.02f * steer, -lean * 0.72f + 0.10f * work + 0.5f * buzz - 0.30f * joy, 0.02f * breath * (1f - run)); eyes.on(head, 0f, 0.222f, 0.2035f)
        // l'outil : porté devant lui au repos, planté droit devant quand il travaille, brandi à la fête
        val pump = work * 0.030f * (if (gear == 1 || gear == 3) sin(clock * 9f) * 0.5f else sin(clock * 52f)); val rest = 1f - work; val ty = 0.185f + 0.02f * sin(ph * 2f) * run * 0.6f + 0.31f * joy; val tz = 0.265f + pump + 0.02f * work - 0.14f * joy
        tool.on(torso, 0.02f * rest, ty, tz, -0.38f * rest * (1f - joy), -lean + 0.16f * work + 0.42f * rest * (1f - joy) - 1.05f * joy, 0f)
        arms(gripX(gear), 0f, gripZ(gear)); spin += dt * (if (gear == 1 || gear == 3) 26f * work + 1.5f * run else 0f); val hit = if (gear == 0 || gear == 2) 0.035f * work * abs(sin(clock * 44f)) else 0f; tip.on(tool, 0f, 0f, hit, 0f, 0f, spin); end(floatArrayOf(0.57f, 0.66f, 0.70f, 0.66f)[gear]); light()
    }
    private fun gripX(g: Int) = floatArrayOf(0.115f, 0.120f, 0.150f, 0.135f)[g]; private fun gripZ(g: Int) = floatArrayOf(-0.085f, -0.10f, -0.135f, -0.155f)[g]
    private fun end(l: Float) { val a = tool.turnX(0f, 0f, l * S); point[0] = tool.x + a; point[1] = tool.y + tool.ry; point[2] = tool.z + tool.rz }

    /** Assis sur la foreuse, les mains sur les leviers. */
    private fun ride(walk: Float, clock: Float, dt: Float, buzz: Float, breath: Float) {
        val hum = 0.004f * sin(clock * 61f) * (0.4f + 0.6f * run) + buzz; tool.on(root, 0f, hum, 0f, 0f, -0.02f * run, 0.012f * steer * run); val roll = walk / (0.195f * S)
        for (i in 0..3) wheel[i].on(tool, (if (i % 2 == 0) 1f else -1f) * 0.375f, 0.195f - hum, if (i < 2) 0.34f else -0.34f, if (i % 2 == 0) 0f else PI_F, if (i % 2 == 0) roll else -roll); spin += dt * (3f * run + 17f * work); tip.on(tool, 0f, 0.31f, 0.86f, 0f, spin, 0f)
        torso.on(tool, 0f, 0.535f + 0.004f * breath, -0.10f, 0f, 0.10f + 0.06f * work, -0.03f * steer * run); head.on(torso, 0f, 0.385f, 0.012f, 0.05f * steer * run, -0.08f - 0.25f * joy, 0f); eyes.on(head, 0f, 0.222f, 0.2035f)
        for (i in 0..1) { val s = if (i == 0) 1f else -1f; leg[i].on(torso, s * 0.105f, -0.02f, 0.06f, s * 0.12f, -1.32f, 0f); boot[i].on(torso, s * 0.135f, -0.075f, 0.275f, s * 0.12f, -0.35f) }
        arms(0.115f, 0.65f, 0.220f)
        val a = tool.turnX(0f, 0.31f * S, 1.10f * S); point[0] = tool.x + a; point[1] = tool.y + tool.ry; point[2] = tool.z + tool.rz
    }
    /** Les deux bras vers ([gx], [gy], [gz]) dans le repère de l'outil, à gauche et à droite. */
    private fun arms(gx: Float, gy: Float, gz: Float) {
        for (i in 0..1) {
            val s = if (i == 0) 1f else -1f; sh.on(torso, s * 0.186f, 0.288f, 0.005f); hand.on(tool, s * gx, gy, gz); var dx = hand.x - sh.x; var dy = hand.y - sh.y; var dz = hand.z - sh.z; var l = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-3f); val a = UP * S; val b = LOW * S; dx /= l; dy /= l; dz /= l; l = min(l, (a + b) * 0.995f)
            // le coude part vers le bas et le dehors
            val px = torso.turnX(s * 0.75f, -0.8f, -0.25f); var ox = px; var oy = torso.ry; var oz = torso.rz; val d = ox * dx + oy * dy + oz * dz; ox -= d * dx; oy -= d * dy; oz -= d * dz; val n = 1f / sqrt(ox * ox + oy * oy + oz * oz).coerceAtLeast(1e-3f); ox *= n; oy *= n; oz *= n
            val c = ((a * a + l * l - b * b) / (2f * a * l)).coerceIn(-1f, 1f); val h = sqrt(1f - c * c); val ux = dx * c + ox * h; val uy = dy * c + oy * h; val uz = dz * c + oz * h; val u = upper[i]; u.x = sh.x; u.y = sh.y; u.z = sh.z; u.s = S; u.aim(ux, uy, uz)
            val e = lower[i]; e.x = sh.x + ux * a; e.y = sh.y + uy * a; e.z = sh.z + uz * a; e.s = S; val fx = sh.x + dx * l - e.x; val fy = sh.y + dy * l - e.y; val fz = sh.z + dz * l - e.z; val m = 1f / sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-3f); e.aim(fx * m, fy * m, fz * m)
        }
    }
    private fun light() { val a = head.turnX(0f, 0.41f * S, 0.375f * S); lamp[0] = head.x + a; lamp[1] = head.y + head.ry; lamp[2] = head.z + head.rz; val b = head.turnX(0f, -0.36f, 0.933f); beam[0] = b; beam[1] = head.ry; beam[2] = head.rz }
}
