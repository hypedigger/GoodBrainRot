package com.goodbrainrot.app.ui.toybox

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

/**
 * Maillage d'un jouet : position, normale, couleur et ombre des creux, matière, quatre os par sommet.
 * Construit hors du fil OpenGL ; [upload] l'envoie une fois par surface.
 */
internal class ToyMesh(internal val vb: ByteBuffer, internal val ib: ByteBuffer, val count: Int) {
    private var vao = 0

    fun upload() {
        val a = IntArray(1); GLES30.glGenVertexArrays(1, a, 0); vao = a[0]
        val b = IntArray(2); GLES30.glGenBuffers(2, b, 0)
        GLES30.glBindVertexArray(vao)
        vb.position(0); ib.position(0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, b[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vb.capacity(), vb, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, b[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, ib.capacity(), ib, GLES30.GL_STATIC_DRAW)
        for (i in 0..5) GLES30.glEnableVertexAttribArray(i)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, STRIDE, 0)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, STRIDE, 12)
        GLES30.glVertexAttribPointer(2, 4, GLES30.GL_UNSIGNED_BYTE, true, STRIDE, 24)
        GLES30.glVertexAttribPointer(3, 4, GLES30.GL_UNSIGNED_BYTE, true, STRIDE, 28)
        GLES30.glVertexAttribPointer(4, 4, GLES30.GL_UNSIGNED_BYTE, false, STRIDE, 32)
        GLES30.glVertexAttribPointer(5, 4, GLES30.GL_UNSIGNED_BYTE, true, STRIDE, 36)
        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, count, GLES30.GL_UNSIGNED_INT, 0)
    }

    companion object {
        const val STRIDE = 40

        /** La peau d'une sculpture, au pas [h]. [paint] peut retoucher la matière de chaque point (motif, dégradé). */
        fun sculpt(s: Sculpt, h: Float, ao: Float = 0.16f, paint: ((Float, Float, Float, FloatArray) -> Unit)? = null): ToyMesh {
            val r = Nets.mesh(s, s.lo, s.hi, h, ao)
            val vb = ByteBuffer.allocateDirect(r.n * STRIDE).order(ByteOrder.nativeOrder())
            val o = FloatArray(16)
            for (i in 0 until r.n) {
                val x = r.pos[i * 3]; val y = r.pos[i * 3 + 1]; val z = r.pos[i * 3 + 2]
                s.skin(x, y, z, o, r.near[i]); paint?.invoke(x, y, z, o)
                for (k in 0 until 3) vb.putFloat(r.pos[i * 3 + k])
                for (k in 0 until 3) vb.putFloat(r.nrm[i * 3 + k])
                for (k in 0 until 3) vb.put(ub(o[k])); vb.put(ub(r.ao[i]))
                for (k in 3 until 7) vb.put(ub(o[k]))
                for (k in 8 until 12) vb.put(o[k].toInt().toByte())
                for (k in 12 until 16) vb.put(ub(o[k]))
            }
            val ib = ByteBuffer.allocateDirect(r.ix.size * 4).order(ByteOrder.nativeOrder())
            ib.asIntBuffer().put(r.ix)
            return ToyMesh(vb, ib, r.ix.size)
        }

        /** Boule parfaite de rayon 1 (yeux, planètes) : tout le détail vient du shader. */
        fun globe(rgb: Int, gloss: Float, seg: Int = 40): ToyMesh {
            val n = (seg + 1) * (seg / 2 + 1); val rows = seg / 2
            val vb = ByteBuffer.allocateDirect(n * STRIDE).order(ByteOrder.nativeOrder())
            for (i in 0..rows) for (j in 0..seg) {
                val a = Math.PI.toFloat() * i / rows; val b = 2f * Math.PI.toFloat() * j / seg
                val x = sin(a) * sin(b); val y = cos(a); val z = sin(a) * cos(b)
                repeat(2) { vb.putFloat(x); vb.putFloat(y); vb.putFloat(z) }
                vb.put((rgb shr 16).toByte()); vb.put((rgb shr 8).toByte()); vb.put(rgb.toByte()); vb.put(-1)
                vb.put(ub(gloss)); vb.put(0); vb.put(0); vb.put(60)
                vb.putInt(0); vb.put(-1); vb.put(0); vb.put(0); vb.put(0)
            }
            val ib = ByteBuffer.allocateDirect(rows * seg * 24).order(ByteOrder.nativeOrder()); val q = ib.asIntBuffer()
            for (i in 0 until rows) for (j in 0 until seg) { val a = i * (seg + 1) + j; val c = a + seg + 1
                q.put(a); q.put(c); q.put(a + 1); q.put(a + 1); q.put(c); q.put(c + 1) }
            return ToyMesh(vb, ib, rows * seg * 6)
        }

        /** Terrain : une nappe [nx] x [nz] sur [x0], [x1] et [z0], [z1], de hauteur [f]. Les creux sont un peu plus sombres. */
        fun field(x0: Float, x1: Float, z0: Float, z1: Float, nx: Int, nz: Int, rgb: Int, f: (Float, Float) -> Float, paint: ((Float, Float, FloatArray) -> Unit)? = null): ToyMesh {
            val o = floatArrayOf(((rgb shr 16) and 255) / 255f, ((rgb shr 8) and 255) / 255f, (rgb and 255) / 255f, 0.12f)   // couleur et brillance ; [paint] les change point par point
            val vb = ByteBuffer.allocateDirect((nx + 1) * (nz + 1) * STRIDE).order(ByteOrder.nativeOrder())
            for (j in 0..nz) for (i in 0..nx) {
                val x = x0 + (x1 - x0) * i / nx; val z = z0 + (z1 - z0) * j / nz; val y = f(x, z); val e = 0.05f
                val gx = (f(x - e, z) - f(x + e, z)) / (2 * e); val gz = (f(x, z - e) - f(x, z + e)) / (2 * e); val l = 1f / kotlin.math.sqrt(gx * gx + gz * gz + 1f)
                val q = 1.1f; val dip = (f(x - q, z) + f(x + q, z) + f(x, z - q) + f(x, z + q)) / 4f - y
                vb.putFloat(x); vb.putFloat(y); vb.putFloat(z); vb.putFloat(gx * l); vb.putFloat(l); vb.putFloat(gz * l)
                paint?.invoke(x, z, o); vb.put(ub(o[0])); vb.put(ub(o[1])); vb.put(ub(o[2])); vb.put(ub(1f - dip * 1.6f))
                vb.put(ub(o[3])); vb.put(0); vb.put(0); vb.put(ub(0.9f)); vb.putInt(0); vb.put(-1); vb.put(0); vb.put(0); vb.put(0)
            }
            val ib = ByteBuffer.allocateDirect(nx * nz * 24).order(ByteOrder.nativeOrder()); val b = ib.asIntBuffer()
            for (j in 0 until nz) for (i in 0 until nx) { val o = j * (nx + 1) + i; val c = o + nx + 1; b.put(o); b.put(c); b.put(o + 1); b.put(o + 1); b.put(c); b.put(c + 1) }
            return ToyMesh(vb, ib, nx * nz * 6)
        }

        /** Des facettes franches : neuf nombres par triangle dans [p], normale d'un seul tenant, sauf si [n] la donne point par point. [paint] remplit couleur, brillance, lumière et translucidité de chaque point. */
        fun facets(p: FloatArray, n: FloatArray? = null, paint: (Int, Float, Float, Float, FloatArray) -> Unit): ToyMesh {
            val k = p.size / 3; val vb = ByteBuffer.allocateDirect(k * STRIDE).order(ByteOrder.nativeOrder()); val ib = ByteBuffer.allocateDirect(k * 4).order(ByteOrder.nativeOrder()); val q = ib.asIntBuffer(); val o = FloatArray(6); val f = FloatArray(3)
            for (i in 0 until k) {
                if (n != null) System.arraycopy(n, i * 3, f, 0, 3) else if (i % 3 == 0) {
                    val ux = p[i * 3 + 3] - p[i * 3]; val uy = p[i * 3 + 4] - p[i * 3 + 1]; val uz = p[i * 3 + 5] - p[i * 3 + 2]; val vx = p[i * 3 + 6] - p[i * 3]; val vy = p[i * 3 + 7] - p[i * 3 + 1]; val vz = p[i * 3 + 8] - p[i * 3 + 2]
                    f[0] = uy * vz - uz * vy; f[1] = uz * vx - ux * vz; f[2] = ux * vy - uy * vx; val l = kotlin.math.sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]).coerceAtLeast(1e-9f); for (j in 0..2) f[j] /= l
                }
                for (j in 0..2) vb.putFloat(p[i * 3 + j]); for (j in 0..2) vb.putFloat(f[j])
                paint(i / 3, p[i * 3], p[i * 3 + 1], p[i * 3 + 2], o); for (j in 0..2) vb.put(ub(o[j])); vb.put(-1); vb.put(ub(o[3])); vb.put(ub(o[4])); vb.put(0); vb.put(ub(o[5])); vb.putInt(0); vb.put(-1); vb.put(0); vb.put(0); vb.put(0); q.put(i)
            }
            return ToyMesh(vb, ib, k)
        }

        private fun ub(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
    }
}

/**
 * Les maillages d'un jeu gardés sur l'appareil d'une visite à l'autre : on ne sculpte qu'une fois par version de l'appli.
 * Un fichier absent, abîmé ou d'une autre version est ignoré, puis remplacé.
 */
internal class ToyCache(private val file: java.io.File, private val stamp: Long) {
    fun read(n: Int): List<ToyMesh>? = try {
        if (!file.exists()) null else java.io.DataInputStream(file.inputStream().buffered(1 shl 16)).use { s ->
            if (s.readLong() != stamp || s.readInt() != n) null else List(n) {
                val v = s.readInt(); val i = s.readInt(); val c = s.readInt(); check(v in 0..MAX && i in 0..MAX && c * 4 == i && v % ToyMesh.STRIDE == 0)
                fun take(size: Int): ByteBuffer { val b = ByteArray(size); s.readFully(b); return ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()).put(b) }
                ToyMesh(take(v), take(i), c)
            }
        }
    } catch (_: Exception) { null }

    fun write(all: List<ToyMesh>) = try {
        val tmp = java.io.File(file.path + ".new")
        java.io.DataOutputStream(tmp.outputStream().buffered(1 shl 16)).use { s ->
            s.writeLong(stamp); s.writeInt(all.size)
            for (m in all) { s.writeInt(m.vb.capacity()); s.writeInt(m.ib.capacity()); s.writeInt(m.count)
                // (copie de la vue : le fil OpenGL lit les mêmes tampons au même moment)
                for (b in listOf(m.vb.duplicate(), m.ib.duplicate())) { b.clear(); val a = ByteArray(b.capacity()); b.get(a); s.write(a) } }
        }
        java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); true
    } catch (_: Exception) { false }

    companion object {
        private const val MAX = 40_000_000
        fun of(context: android.content.Context, name: String): ToyCache =
            ToyCache(java.io.File(context.cacheDir, "toys_$name.bin"), context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime)
    }
}

/**
 * Squelette : chaque os tourne autour de son pivot, dans le repère de son parent. La pose de repos est celle de la
 * sculpture. [rows] = trois lignes de matrice par os, prêtes pour le shader.
 */
internal class ToyRig(private val parent: IntArray, private val pivot: FloatArray) {
    val n = parent.size
    /** Par os : rotations x, y, z (radians), décalage x, y, z, échelle x, y, z. */
    val pose = FloatArray(n * 9)
    private val m = FloatArray(n * 16)
    val rows = FloatArray(n * 12)
    private val a = FloatArray(16); private val b = FloatArray(16)

    init { reset() }
    fun reset() { java.util.Arrays.fill(pose, 0f); for (i in 0 until n) for (k in 6..8) pose[i * 9 + k] = 1f }
    fun rot(i: Int, x: Float, y: Float = 0f, z: Float = 0f) { pose[i * 9] = x; pose[i * 9 + 1] = y; pose[i * 9 + 2] = z }
    fun move(i: Int, x: Float, y: Float, z: Float) { pose[i * 9 + 3] = x; pose[i * 9 + 4] = y; pose[i * 9 + 5] = z }
    fun scale(i: Int, x: Float, y: Float = x, z: Float = x) { pose[i * 9 + 6] = x; pose[i * 9 + 7] = y; pose[i * 9 + 8] = z }

    fun solve() {
        for (i in 0 until n) {
            val o = i * 9; val p = i * 3
            val cx = cos(pose[o]); val sx = sin(pose[o]); val cy = cos(pose[o + 1]); val sy = sin(pose[o + 1]); val cz = cos(pose[o + 2]); val sz = sin(pose[o + 2])
            val ex = pose[o + 6]; val ey = pose[o + 7]; val ez = pose[o + 8]
            // Rz * Ry * Rx, puis échelle, en colonnes
            a[0] = cz * cy * ex; a[1] = sz * cy * ex; a[2] = -sy * ex; a[3] = 0f
            a[4] = (cz * sy * sx - sz * cx) * ey; a[5] = (sz * sy * sx + cz * cx) * ey; a[6] = cy * sx * ey; a[7] = 0f
            a[8] = (cz * sy * cx + sz * sx) * ez; a[9] = (sz * sy * cx - cz * sx) * ez; a[10] = cy * cx * ez; a[11] = 0f
            val px = pivot[p]; val py = pivot[p + 1]; val pz = pivot[p + 2]
            a[12] = px + pose[o + 3] - (a[0] * px + a[4] * py + a[8] * pz)
            a[13] = py + pose[o + 4] - (a[1] * px + a[5] * py + a[9] * pz)
            a[14] = pz + pose[o + 5] - (a[2] * px + a[6] * py + a[10] * pz); a[15] = 1f
            if (parent[i] < 0) System.arraycopy(a, 0, m, i * 16, 16)
            else { android.opengl.Matrix.multiplyMM(b, 0, m, parent[i] * 16, a, 0); System.arraycopy(b, 0, m, i * 16, 16) }
            for (r in 0 until 3) for (c in 0 until 4) rows[i * 12 + r * 4 + c] = m[i * 16 + c * 4 + r]
        }
    }
    /** out = root * os [i] (pour accrocher un objet dessiné à part). */
    fun attach(out: FloatArray, root: FloatArray, i: Int) = android.opengl.Matrix.multiplyMM(out, 0, root, 0, m, i * 16)
}
