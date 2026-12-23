package com.goodbrainrot.app.ui.matter

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/** Une boîte en octets : pour l'annulation (en mémoire) et pour la garder d'une fois sur l'autre (compressée). */
internal object MatterCodec {
    private const val MAGIC = 0x4D425831      // « MBX1 »

    /** Les couches, dans l'ordre d'enregistrement ; les [WIDE] premières sur deux octets (0..2), les autres sur un. */
    const val LAYERS = 17
    private const val WIDE = 9
    fun layer(s: MatterSim, i: Int): FloatArray = when (i) {
        0 -> s.rock; 1 -> s.sand; 2 -> s.lava; 3 -> s.water; 4 -> s.ice; 5 -> s.snow
        6 -> s.dc; 7 -> s.dm; 8 -> s.dy
        9 -> s.cr; 10 -> s.cg; 11 -> s.cb; 12 -> s.wet; 13 -> s.hot; 14 -> s.glass; 15 -> s.stone; else -> s.temp
    }
    private fun range(i: Int) = if (i in 6..8) 0.25f else 2f

    fun pack(b: MatterBox): ByteArray {
        val s = b.sim; val n = s.n
        val grid = ByteArray(n * (WIDE * 2 + LAYERS - WIDE))
        var o = 0
        for (l in 0 until LAYERS) {
            val a = layer(s, l)
            if (l < WIDE) { val k = 65535f / range(l); for (i in 0 until n) { val v = (a[i] * k + 0.5f).toInt().coerceIn(0, 65535); grid[o++] = (v shr 8).toByte(); grid[o++] = v.toByte() } }
            // (la chaleur va de -1 à 1,5)
            else if (l == LAYERS - 1) for (i in 0 until n) grid[o++] = ((a[i] + 1f) * 100f + 0.5f).toInt().coerceIn(0, 255).toByte()
            else for (i in 0 until n) grid[o++] = MatterSim.byte(a[i])
        }
        val out = ByteArrayOutputStream(grid.size + s.strata.size + 4096)
        DataOutputStream(out).run {
            writeInt(MAGIC); writeInt(s.nx); writeInt(s.nz); write(grid); write(s.strata)
            writeFloat(s.vapor); writeFloat(b.cloud); writeFloat(b.cloudX); writeFloat(b.cloudZ); writeBoolean(b.raining); writeFloat(b.hue); writeInt(b.ink)
            for (t in b.toys) { writeFloat(t.x); writeFloat(t.y); writeFloat(t.z); writeFloat(t.yaw); writeFloat(t.cap) }
            writeInt(b.plants.size)
            for (p in b.plants) { writeFloat(p.x); writeFloat(p.z); writeInt(p.kind); writeFloat(p.r); writeFloat(p.g); writeFloat(p.b); writeFloat(p.ir); writeFloat(p.ig); writeFloat(p.ib); writeFloat(p.y); writeFloat(p.grow); writeFloat(p.turn); writeFloat(p.size) }
            // (un caillou encore en l'air n'a pas encore sa bosse : on ne le garde pas)
            val laid = b.pebbles.filter { it.fall >= 1f }
            writeInt(laid.size)
            for (p in laid) { writeFloat(p.x); writeFloat(p.z); writeFloat(p.r); writeFloat(p.tone); writeFloat(p.turn) }
            writeInt(b.flames.size)
            for (f in b.flames) { writeFloat(f.x); writeFloat(f.z); writeFloat(f.life); writeFloat(f.size) }
        }
        return out.toByteArray()
    }

    /** Relit [bytes] dans [b], à la finesse de [b]. Faux si l'enregistrement est abîmé : [b] n'est alors pas modifiée. */
    fun unpack(bytes: ByteArray, b: MatterBox): Boolean = try {
        val d = DataInputStream(ByteArrayInputStream(bytes))
        require(d.readInt() == MAGIC)
        val nx = d.readInt(); val nz = d.readInt()
        require(nx in 16..512 && nz in 16..512)
        val s = MatterSim(nx, nz); val n = s.n
        val grid = ByteArray(n * (WIDE * 2 + LAYERS - WIDE)); d.readFully(grid); d.readFully(s.strata)
        var o = 0
        for (l in 0 until LAYERS) {
            val a = layer(s, l)
            if (l < WIDE) { val k = range(l) / 65535f; for (i in 0 until n) { a[i] = (((grid[o].toInt() and 255) shl 8) or (grid[o + 1].toInt() and 255)) * k; o += 2 } }
            else if (l == LAYERS - 1) for (i in 0 until n) a[i] = (grid[o++].toInt() and 255) / 100f - 1f
            else for (i in 0 until n) a[i] = (grid[o++].toInt() and 255) / 255f
        }
        s.vapor = d.readFloat()
        val cloud = FloatArray(3) { d.readFloat() }; val raining = d.readBoolean(); val hue = d.readFloat(); val ink = d.readInt()
        val toys = List(3) { FloatArray(5) { d.readFloat() } }
        val plants = List(d.readInt().also { require(it in 0..1000) }) {
            Plant(d.readFloat(), d.readFloat(), d.readInt().coerceIn(0, MatterBox.LILY), d.readFloat(), d.readFloat(), d.readFloat()).apply {
                ir = d.readFloat(); ig = d.readFloat(); ib = d.readFloat(); y = d.readFloat(); grow = d.readFloat(); turn = d.readFloat(); size = d.readFloat()
            }
        }
        val pebbles = List(d.readInt().also { require(it in 0..1000) }) { Pebble(d.readFloat(), d.readFloat(), d.readFloat(), d.readFloat(), d.readFloat()).apply { fall = 1f } }
        val flames = List(d.readInt().also { require(it in 0..100) }) { Flame(d.readFloat(), d.readFloat()).apply { life = d.readFloat(); size = d.readFloat() } }
        // tout est lu : on remplace
        b.sim.copyFrom(s)
        b.cloud = cloud[0]; b.cloudX = cloud[1]; b.cloudZ = cloud[2]; b.raining = raining; b.hue = hue.coerceIn(0f, 0.999f); b.ink = ink.coerceIn(0, MatterBox.INKS.size - 1)
        for (i in 0..2) b.toys[i].run { val t = toys[i]; x = t[0]; y = t[1]; z = t[2]; yaw = t[3]; cap = t[4]; vx = 0f; vy = 0f; vz = 0f; held = false }
        b.plants.clear(); b.plants.addAll(plants); b.pebbles.clear(); b.pebbles.addAll(pebbles); b.flames.clear(); b.flames.addAll(flames)
        for (p in b.pebbles) p.y = b.sim.sample(p.x, p.z) { b.sim.ground(it) } - p.r * MatterBox.PEBBLE_H * 0.85f
        true
    } catch (e: Exception) { false }

    fun squeeze(bytes: ByteArray): ByteArray = ByteArrayOutputStream().also { o -> DeflaterOutputStream(o, Deflater(Deflater.BEST_SPEED)).use { it.write(bytes) } }.toByteArray()
    fun expand(bytes: ByteArray): ByteArray? = try { InflaterInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() } } catch (e: Exception) { null }
}

/** Recopie une boîte, même d'une autre finesse (les hauteurs sont alors lissées entre les colonnes). */
internal fun MatterSim.copyFrom(o: MatterSim) {
    for (l in 0 until MatterCodec.LAYERS) {
        val a = MatterCodec.layer(this, l); val b = MatterCodec.layer(o, l)
        if (o.nx == nx && o.nz == nz) System.arraycopy(b, 0, a, 0, n)
        else for (i in 0 until n) a[i] = o.sample(xOf(i), zOf(i)) { b[it] }
    }
    vapor = o.vapor
    if (o.rim == rim) System.arraycopy(o.strata, 0, strata, 0, strata.size)
    else for (p in 0 until rim) {
        // même côté, même endroit le long de la paroi
        val q = when {
            p < nx -> p * o.nx / nx
            p < 2 * nx -> o.nx + (p - nx) * o.nx / nx
            p < 2 * nx + nz -> 2 * o.nx + (p - 2 * nx) * o.nz / nz
            else -> 2 * o.nx + o.nz + (p - 2 * nx - nz) * o.nz / nz
        }
        for (l in 0 until MatterSim.LEVELS) System.arraycopy(o.strata, (l * o.rim + q) * 4, strata, (l * rim + p) * 4, 4)
    }
    strataLoaded(); wake()
}
