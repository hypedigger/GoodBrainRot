package com.goodbrainrot.app.ui.kart

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * LA CAMÉRA, douce exprès : elle suit la ROUTE et non le kart. Ni secousse, ni sursaut au changement de voie, l'horizon ne
 * penche que d'une partie du dévers, et dans un looping elle tourne avec la route à vitesse régulière (KartCamTest vérifie
 * les vitesses de rotation). Le kart, lui, peut sauter, glisser et faire la toupie devant elle.
 */
internal class KartCam(private val track: KartTrack) {
    var ex = 0f; var ey = 0f; var ez = 0f; var lx = 0f; var ly = 0f; var lz = 0f
    var ux = 0f; var uy = 1f; var uz = 0f; var fov = 58f
    private var lat = 0f; private var h = 0f; private var back = 0f; private var s = 0f; private var first = true
    private val f = KFrame(); private val g = KFrame()

    /** [wide] : écran couché ; [intro] 1 → 0 : la caméra descend derrière le kart avant le départ ; [over] secondes depuis l'arrivée. */
    fun update(k: Kart, dt: Float, wide: Boolean, intro: Float, over: Float) {
        val e = { r: Float -> 1f - exp(-r * dt) }
        val fast = if (k.starT > 0f || k.boostT > 0f || k.padT > 0f) 1f else 0f
        if (first) { first = false; lat = k.lat; back = 0f; s = k.s; fov = if (wide) 50f else 66f }
        s = k.s
        lat += (k.lat * 0.86f - lat) * e(4.2f)
        h += (k.h * 0.45f - h) * e(5f)
        back += (fast - back) * e(2.2f)
        fov += ((if (wide) 50f else 66f) + 6f * back - fov) * e(3f)
        val dist = (if (wide) 6.6f else 7.6f) + back * 0.9f
        track.at(s - dist, f)
        val tall = if (wide) 2.75f else 3.5f
        // part du dévers que la caméra accepte : un peu dans les virages, tout dans un looping
        val upright = f.uy; val keep = if (track.freeAt(s - dist) || upright < 0.6f) 1f else 0.42f
        roll += (keep - roll) * e(2.5f)
        var x = f.ux * roll; var y = f.uy * roll + (1f - roll); var z = f.uz * roll
        val l = sqrt(x * x + y * y + z * z).coerceAtLeast(0.01f); x /= l; y /= l; z /= l
        ex = f.x + f.rx * lat + f.ux * (tall + h); ey = f.y + f.ry * lat + f.uy * (tall + h); ez = f.z + f.rz * lat + f.uz * (tall + h)
        // (viser tout près devant le kart : dans un virage ou un looping, il reste au milieu de l'image)
        track.at(s + (if (wide) 3.8f else 3.4f), g)
        val look = if (wide) 1.35f else 1.5f
        lx = g.x + g.rx * lat + g.ux * (look + h * 0.7f); ly = g.y + g.ry * lat + g.uy * (look + h * 0.7f); lz = g.z + g.rz * lat + g.uz * (look + h * 0.7f)
        // le kart ne descend jamais derrière les boutons (dans un looping la route monte devant nous) : le regard s'abaisse vers lui
        track.at(k.s, g)
        val px = g.x + g.rx * lat + g.ux * 0.5f - ex; val py = g.y + g.ry * lat + g.uy * 0.5f - ey; val pz = g.z + g.rz * lat + g.uz * 0.5f - ez
        val vx = lx - ex; val vy = ly - ey; val vz = lz - ez; val vl = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(0.01f)
        val ahead = ((px * vx + py * vy + pz * vz) / vl).coerceAtLeast(0.5f); val dot = (f.ux * vx + f.uy * vy + f.uz * vz) / vl
        val wx = f.ux - vx / vl * dot; val wy = f.uy - vy / vl * dot; val wz = f.uz - vz / vl * dot; val wl = sqrt(wx * wx + wy * wy + wz * wz).coerceAtLeast(0.01f)
        val low = -(px * wx + py * wy + pz * wz) / wl / ahead - lowest * tan(fov * 0.0087266f)
        if (low > 0f) { val m = low * vl / wl; lx -= wx * m; ly -= wy * m; lz -= wz * m }
        // avant le départ : un quart de tour autour de la grille ; après l'arrivée : la caméra passe devant et salue le pilote
        val turn = if (over > 0f) smooth(min(1f, over / 2.4f)) else 0f
        if (intro > 0f || turn > 0f) {
            track.at(k.s, g)
            val a = if (turn > 0f) turn * 2.5f else intro * intro * 1.9f
            val r = if (turn > 0f) 7.4f - 1.6f * turn else 7.6f + intro * 5f
            val tx = g.x + g.rx * k.lat; val ty = g.y + 0.9f + k.h * 0.5f; val tz = g.z + g.rz * k.lat
            val bx = -g.tx * cos(a) + g.rx * sin(a); val bz = -g.tz * cos(a) + g.rz * sin(a)
            val q = if (turn > 0f) min(1f, over / 0.8f) else min(1f, intro * 2.5f); val m = smooth(q)
            ex += (tx + bx * r - ex) * m; ey += (ty + (if (turn > 0f) 1.5f else 2f + intro * 2.5f) - ey) * m; ez += (tz + bz * r - ez) * m
            lx += (tx - lx) * m; ly += (ty - ly) * m; lz += (tz - lz) * m
        }
        val kk = 1f - exp(-9f * dt)
        ux += (x - ux) * kk; uy += (y - uy) * kk; uz += (z - uz) * kk
    }
    private var roll = 0.42f
    /** Le milieu du kart, au plus bas (0 = milieu de l'image, 1 = bas) ; moins sur un écran court, où les boutons montent plus haut. */
    var lowest = 0.40f
    private fun smooth(x: Float) = x * x * (3f - 2f * x)
}
