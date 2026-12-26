package com.goodbrainrot.app.ui.forest

import android.opengl.GLES20
import android.opengl.GLES30
import com.goodbrainrot.app.ui.dino.Field
import com.goodbrainrot.app.ui.dino.Prim
import com.goodbrainrot.app.ui.dino.Sculpt
import com.goodbrainrot.app.ui.dino.Skin
import com.goodbrainrot.app.ui.dino.ball
import com.goodbrainrot.app.ui.dino.blend
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SV
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.toy.SkinMesh
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Maillage à peau souple dont les [long] puis [short] premiers indices portent du poil : eux seuls sont dessinés en couches. */
internal class PeltMesh(v: FloatArray, ix: ShortArray, w: FloatArray, val long: Int, val short: Int, private val nude: Int) : SkinMesh(v, ix, w) {
    /** La peau (poilue ou nue), puis tout le reste : truffe, yeux, griffes, étoffe. */
    fun hide() { val c = long + short + nude; if (c > 0) GLES20.glDrawElements(GLES20.GL_TRIANGLES, c, GLES20.GL_UNSIGNED_SHORT, 0) }
    fun worn() { val c = long + short + nude; if (count > c) GLES20.glDrawElements(GLES20.GL_TRIANGLES, count - c, GLES20.GL_UNSIGNED_SHORT, c * 2) }
    /** Les [n] couches du poil long, ou du poil ras rangé derrière lui ; le maillage doit être lié. */
    fun shells(n: Int, ras: Boolean) { val c = if (ras) short else long; if (c > 0) GLES30.glDrawElementsInstanced(GLES20.GL_TRIANGLES, c, GLES20.GL_UNSIGNED_SHORT, if (ras) long * 2 else 0, n) }
}

/** Assemble sommets, os et poils ; ce qui est à poil est rangé devant. */
internal class PeltMaker {
    private var v = FloatArray(SV * 16000); private var w = FloatArray(8 * 16000); var n = 0; private set
    private var fur = ShortArray(60000); private var nf = 0; private var ras = ShortArray(40000); private var nr = 0; private var skin = ShortArray(20000); private var ns = 0; private var bare = ShortArray(40000); private var nb = 0
    fun vertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, t: Float, r: Float, g: Float, b: Float, ao: Float, len: Float, kind: Float, bw: FloatArray): Int {
        if ((n + 1) * SV > v.size) { v = v.copyOf(v.size * 2); w = w.copyOf(w.size * 2) }
        val o = n * SV; v[o] = x; v[o + 1] = y; v[o + 2] = z; v[o + 3] = nx; v[o + 4] = ny; v[o + 5] = nz; v[o + 6] = u; v[o + 7] = t; v[o + 8] = r; v[o + 9] = g; v[o + 10] = b; v[o + 11] = ao
        val q = n * 8; w[q] = bw[0]; w[q + 1] = bw[1]; w[q + 2] = bw[2]; w[q + 3] = len; w[q + 4] = bw[4]; w[q + 5] = bw[5]; w[q + 6] = bw[6]; w[q + 7] = kind
        return n++
    }
    fun tri(a: Int, b: Int, c: Int) {
        val hairy = (w[a * 8 + 7] == 0f && w[b * 8 + 7] == 0f && w[c * 8 + 7] == 0f) && max(w[a * 8 + 3], max(w[b * 8 + 3], w[c * 8 + 3])) > 0.003f
        if (hairy && max(w[a * 8 + 3], max(w[b * 8 + 3], w[c * 8 + 3])) < 0.030f) { if (nr + 3 > ras.size) ras = ras.copyOf(ras.size * 2); ras[nr++] = a.toShort(); ras[nr++] = b.toShort(); ras[nr++] = c.toShort() }
        else if (!hairy && w[a * 8 + 7] == 0f && w[b * 8 + 7] == 0f && w[c * 8 + 7] == 0f) { if (ns + 3 > skin.size) skin = skin.copyOf(skin.size * 2); skin[ns++] = a.toShort(); skin[ns++] = b.toShort(); skin[ns++] = c.toShort() }
        else if (hairy) { if (nf + 3 > fur.size) fur = fur.copyOf(fur.size * 2); fur[nf++] = a.toShort(); fur[nf++] = b.toShort(); fur[nf++] = c.toShort() }
        else { if (nb + 3 > bare.size) bare = bare.copyOf(bare.size * 2); bare[nb++] = a.toShort(); bare[nb++] = b.toShort(); bare[nb++] = c.toShort() }
    }
    /** Un objet du constructeur ordinaire, porté par un os ([weigh] : plusieurs os). Couleurs, matière et occlusion sont les siennes. */
    fun add(m: MB, bone: Int, weigh: ((Float, Float, Float, FloatArray) -> Unit)? = null) {
        val base = n; val bw = one(bone)
        for (i in 0 until m.nv) { val o = i * SV; val q = m.v; if (weigh != null) weigh(q[o], q[o + 1], q[o + 2], bw); vertex(q[o], q[o + 1], q[o + 2], q[o + 3], q[o + 4], q[o + 5], q[o + 6], q[o + 7], q[o + 8], q[o + 9], q[o + 10], q[o + 11], 0f, 4f, bw) }
        for (i in 0 until m.ni / 3) tri(base + (m.ix[i * 3].toInt() and 0xFFFF), base + (m.ix[i * 3 + 1].toInt() and 0xFFFF), base + (m.ix[i * 3 + 2].toInt() and 0xFFFF))
    }
    fun one(b: Int) = floatArrayOf(b.toFloat(), b.toFloat(), b.toFloat(), 0f, 1f, 0f, 0f, 0f)
    fun build(): PeltMesh { check(n < 65535) { "pelt too big: $n" }; val ix = fur.copyOf(nf + nr + ns + nb); System.arraycopy(ras, 0, ix, nf, nr); System.arraycopy(skin, 0, ix, nf + nr, ns); System.arraycopy(bare, 0, ix, nf + nr + ns, nb); return PeltMesh(v.copyOf(n * SV), ix, w.copyOf(n * 8), nf, nr, ns) }

    companion object {
        /** Direction -> deux nombres entre -1 et 1 (octaèdre). */
        fun octa(x: Float, y: Float, z: Float, out: FloatArray) { val l = abs(x) + abs(y) + abs(z) + 1e-9f; val a = x / l; val b = y / l; if (z < 0f) { out[0] = (1f - abs(b)) * (if (a < 0f) -1f else 1f); out[1] = (1f - abs(a)) * (if (b < 0f) -1f else 1f) } else { out[0] = a; out[1] = b } }
    }
}

/** Un compagnon fabriqué : un seul maillage (corps, tête, pattes, oreilles, écharpe, coiffe) et ce qu'il tient. */
internal class Beast(val look: Buddy, val growth: Int, detail: Float = 1f, val dress: Dress = Dress()) {
    val coat = COATS[look.coat]; val a = Zoo.of(look.kind, coat); val main = rgb(coat.main); val pop = rgb(dress.scarf ?: coat.pop)
    val mesh: PeltMesh
    val weapon: Weapon = Weapon.of(look.foam)
    val lid: FloatArray
    /** Attache et sens de chaque os des deux pans d'écharpe, au repos. */
    val scarf = FloatArray(2 * 5 * 3)
    /** Avancée du nœud de l'écharpe : on y épingle son insigne. */
    var knot = 0f
    val all: List<com.goodbrainrot.app.ui.garden.SMesh?> get() = listOf(mesh, weapon.mesh)

    init {
        val k = PeltMaker(); val s = Spot(); val sum = FloatArray(Bone.COUNT); val oc = FloatArray(2)
        fun whole(x: Float, y: Float, z: Float) = min(blend(a.body, x, y, z), blend(a.head, x, y, z))
        fun shade(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float): Float { var o = 0f; for (d in floatArrayOf(0.05f, 0.12f)) o += (whole(x + nx * d, y + ny * d, z + nz * d) / d).coerceIn(0f, 1f) * 0.5f; return (0.30f + 0.70f * o) * (0.70f + 0.30f * sstep(0f, 0.22f, y)) }
        fun put(part: Skin, weigh: (FloatArray) -> Unit, comb: (FloatArray) -> Unit, ao: Boolean = true) {
            val base = k.n; val bw = FloatArray(8); val d = FloatArray(3)
            for (i in 0 until part.n) { val o = i * 6; val p = part.p; s.x = p[o]; s.y = p[o + 1]; s.z = p[o + 2]; s.nx = p[o + 3]; s.ny = p[o + 4]; s.nz = p[o + 5]
                weigh(bw); s.bone = bw[0].toInt(); s.u = 0f; a.paint(s); comb(d)
                // le sens du poil, couché sur la peau
                val q = d[0] * s.nx + d[1] * s.ny + d[2] * s.nz; val dx = d[0] - q * s.nx; val dy = d[1] - q * s.ny; val dz = d[2] - q * s.nz; PeltMaker.octa(dx, dy - 1e-4f, dz, oc)
                k.vertex(s.x, s.y, s.z, s.nx, s.ny, s.nz, oc[0], oc[1], s.r, s.g, s.b, if (ao) shade(s.x, s.y, s.z, s.nx, s.ny, s.nz) else 0.92f, s.len, 0f, bw) }
            for (t in 0 until part.ix.size / 3) k.tri(base + part.ix[t * 3], base + part.ix[t * 3 + 1], base + part.ix[t * 3 + 2])
        }
        // ---- corps : le poil suit chaque muscle, partagé en douceur aux articulations
        val dirs = a.comb; val broad = (a.body[0].d / 0.25f).coerceIn(1f, 1.28f); val skull = (a.head[0].d / 0.20f).coerceIn(1f, 1.22f)
        put(Sculpt.skin({ x, y, z -> blend(a.body, x, y, z) }, Sculpt.box(a.body), 0.0440f * broad / detail), { bw -> Sculpt.weights(a.body, s.x, s.y, s.z, bw, sum, Bone::other); bw[3] = 0f }, { d ->
            d.fill(0f); var near = 9f; for (p in a.body) near = min(near, p.dist(s.ax, s.y, s.z)); for ((i, p) in a.body.withIndex()) { val f = exp(-(p.dist(s.ax, s.y, s.z) - near) / 0.05f); val c = dirs[i]; val l = sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2]); d[0] += f * c[0] / l * (if (s.x < 0f) -1f else 1f); d[1] += f * c[1] / l; d[2] += f * c[2] / l } })
        // ---- tête : le poil fuit la truffe ; le menton suit la mâchoire
        val m = a.mouth
        put(Sculpt.skin({ x, y, z -> blend(a.head, x, y, z) }, Sculpt.box(a.head), 0.0270f * skull / detail), { bw ->
            val j = sstep(m[0] + 0.004f, m[0] - 0.020f, s.y) * sstep(m[1] - 0.02f, m[1] + 0.05f, s.z); bw[0] = Bone.HEAD.toFloat(); bw[1] = Bone.JAW.toFloat(); bw[2] = 0f; bw[4] = 1f - j; bw[5] = j; bw[6] = 0f
        }, { d -> d[0] = s.x; d[1] = s.y - a.nose[0]; d[2] = s.z - a.nose[1] - 0.02f; val l = sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]) + 1e-5f; for (i in 0..2) d[i] /= l; d[1] -= 0.35f })
        lid = run { s.x = a.eye[0]; s.y = a.eye[1] + a.eye[3] * (if (look.kind == Kind.CLOUD || a.beak) -1.4f else 1.5f); s.z = a.eye[2] + a.eye[3]; s.bone = Bone.HEAD; a.paint(s); floatArrayOf(s.r * 0.86f, s.g * 0.86f, s.b * 0.86f) }
        val hb = k.one(Bone.HEAD)
        // ---- pattes : poings et pieds, plus finement sculptés
        fun limb(f: List<Prim>, bone: Int, h: Float, comb: FloatArray) { if (f.isEmpty()) return; val box = Sculpt.box(f, 0.03f)
            put(Sculpt.skin({ x, y, z -> blend(f, x, y, z) }, box, 1.2f * h / detail), { bw -> val q = (if (s.x < 0f) Bone.other(bone) else bone).toFloat(); bw.fill(0f); bw[0] = q; bw[1] = q; bw[2] = q; bw[4] = 1f }, { d -> d[0] = comb[0] * (if (s.x < 0f) -1f else 1f); d[1] = comb[1]; d[2] = comb[2] }, false) }
        val f = floatArrayOf(a.hand[0] - a.elbow[0], a.hand[1] - a.elbow[1], a.hand[2] - a.elbow[2]); limb(a.paw, Bone.ARM + 2, max(0.0105f, a.paw[0].d * 0.17f), f); limb(a.foot, Bone.LEG + 2, max(0.012f, a.foot[0].d * 0.16f), floatArrayOf(0f, -0.4f, 1f))
        // ---- oreilles
        for (e in a.ears) for (sd in intArrayOf(1, -1)) ear(k, s, e, sd)
        // ---- truffe, yeux, griffes
        if (!a.beak) globe(k, 0f, a.nose[0], a.nose[1], a.nose[2], a.nose[3], a.nose[4], 1f, a.noseCol, hb, 14, 20, 2.3f, 0.28f)
        for (sd in intArrayOf(1, -1)) globe(k, sd * a.eye[0], a.eye[1], a.eye[2], a.eye[3], a.eye[3], a.eye[3], 3f, floatArrayOf(1f, 1f, 1f), hb, 18, 26, 2f)
        val horn = rgb(if (look.kind == Kind.YETI) 0x3D4557 else 0x3A2C26); for (c in a.claws) for (sd in intArrayOf(1, -1)) claw(k, c, sd, horn)
        // ---- dents, bec, feuilles
        val mb = com.goodbrainrot.app.ui.garden.MB()
        for (t in a.teeth) for (sd in intArrayOf(1, -1)) mb.wild(SMOOTH, 0.35f) { mb.paint(rgb(0xEFE6CF)); mb.brick(sd * t[0], t[1] - t[4], t[2], t[3] * 0.94f, t[4], t[6], t[6] * 0.7f) }
        if (a.beak) mb.wild(SMOOTH, 0.40f) { mb.push(); mb.translate(0f, a.nose[0] + 0.012f, a.nose[1] - 0.028f); mb.rotate(62f, 1f, 0f, 0f); mb.paint(a.noseCol); mb.pebble(0f, 0f, 0f, 0.030f, 0.030f, 0.026f, 12, 16, 2f); mb.pebble(0f, 0.022f, 0f, 0.024f, 0.046f, 0.022f, 14, 16, 1.8f, 0.55f) { _, y, _ -> mb.paint(a.noseCol, 1f - 0.45f * sstep(0.2f, 1f, y)) }; mb.pop() }
        if (mb.nv > 0) k.add(mb, Bone.HEAD)
        if (a.leaves > 0) { val fall = listOf(rgb(0xB5702C), rgb(0x9C4326), rgb(0xC99A3C), rgb(0x7E8F3A)); for (i in 0 until a.leaves) { val m1 = com.goodbrainrot.app.ui.garden.MB(); val up = i % 3 == 0; val an = 3.14159f + (i * 1.9f % 2.4f - 1.2f); val y = if (up) 1.13f else 0.34f + 0.42f * (i * 0.618f % 1f); val r = if (up) 0.15f else 0.30f; m1.push(); m1.translate(sin(an) * r * (if (up) 0.7f else 1f), y, cos(an) * r); m1.rotate(an * 57.3f + i * 40f, 0f, 1f, 0f); m1.rotate(20f + i * 13f % 40f, 1f, 0f, 0f); m1.wild(LEAF, 0.1f) { m1.paint(fall[i % 4]); m1.leaf(0.13f, 0.042f, 0.35f, 0.3f) }; m1.pop(); k.add(m1, if (up) Bone.HEAD else if (y < 0.46f) Bone.HIPS else Bone.CHEST) } }
        // ---- écharpe, coiffe (les curieux de la lisière n'en portent pas)
        if (growth >= 0) { val wool = look.kind == Kind.CLOUD; val torso = if (wool) a.body.subList(0, 3) else a.body; if (!dress.scarfless) Attire.scarf(k, this, { x, y, z -> blend(torso, x, y, z) - (if (wool) 0.060f else 0f) }); Attire.hat(k, this) }
        mesh = k.build()
    }

    /** Rayon du tronc, par tranches de hauteur : les pattes et l'écharpe passent devant, jamais au travers. */
    private val hull = FloatArray(24) { i -> val y = i * 0.06f; val torso = a.body.filter { it.bone <= Bone.CHEST }; var r = 0f; while (r < 0.6f && blend(torso, 0f, y, r) < 0f) r += 0.01f; r }
    private fun girth(y: Float): Float { val q = (y / 0.06f).coerceIn(0f, 22.99f); val i = q.toInt(); return hull[i] + (hull[i + 1] - hull[i]) * (q - i) }
    /** Le devant du tronc tel qu'il est, ni rond ni régulier : son rayon par hauteur (6 cm) et par angle depuis le milieu (15 degrés, jusqu'aux flancs). */
    private val front = FloatArray(24 * 7) { i -> val y = i / 7 * 0.06f; val an = i % 7 * 0.2618f; val torso = a.body.filter { it.bone <= Bone.CHEST }; val sx = sin(an); val sz = cos(an); var r = 0f; while (r < 0.7f && blend(torso, sx * r, y, sz * r) < 0f) r += 0.01f; r }
    /** Pose un bout de tissu devant la peau, à [air] d'elle ; vrai s'il a bougé. */
    fun drape(p: FloatArray, air: Float): Boolean { if (p[2] <= 0f) return push(p, air); val d = sqrt(p[0] * p[0] + p[2] * p[2]); if (d < 1e-3f) return push(p, air)
        val u = (kotlin.math.atan2(abs(p[0]), p[2]) / 0.2618f).coerceIn(0f, 5.999f); val q = (p[1] / 0.06f).coerceIn(0f, 22.99f); val i = u.toInt(); val j = q.toInt(); fun at(j: Int) = front[j * 7 + i] + (front[j * 7 + i + 1] - front[j * 7 + i]) * (u - i)
        val r = at(j) + (at(j + 1) - at(j)) * (q - j) + air; if (d >= r || r <= air) return false; p[0] *= r / d; p[2] *= r / d; return true }
    /** Écarte [p] (repère du tronc) de la peau, de [air] ; vrai s'il a bougé. */
    fun push(p: FloatArray, air: Float): Boolean { val r = girth(p[1]) + air; val d = sqrt(p[0] * p[0] + p[2] * p[2]); if (d >= r || r <= air) return false; if (d < 1e-3f) p[2] = r else { p[0] *= r / d; p[2] *= r / d }; return true }
    private val q3 = FloatArray(3)
    fun clear(chest: FloatArray, p: FloatArray, air: Float) { com.goodbrainrot.app.ui.dino.M4.local(chest, p[0], p[1], p[2], q3); if (push(q3, air)) com.goodbrainrot.app.ui.dino.M4.point(chest, q3[0], q3[1], q3[2], p) }

    private fun globe(k: PeltMaker, cx: Float, cy: Float, cz: Float, rx: Float, ry: Float, rz: Float, kind: Float, c: FloatArray, bw: FloatArray, lat: Int, lon: Int, e: Float, taper: Float = 0f) {
        val base = k.n
        for (i in 0..lat) for (j in 0..lon) { val p = PI.toFloat() * i / lat; val t = 2f * PI.toFloat() * j / lon; val x = sin(p) * cos(t); val y = cos(p); val z = sin(p) * sin(t); val f = (abs(x).pow(e) + abs(y).pow(e) + abs(z).pow(e)).pow(-1f / e); val w = 1f - taper * (0.5f - 0.5f * y)
            val nx = x / rx; val ny = y / ry; val nz = z / rz; val l = sqrt(nx * nx + ny * ny + nz * nz); k.vertex(cx + x * f * rx * w, cy + y * f * ry, cz + z * f * rz, nx / l, ny / l, nz / l, 0f, 0f, c[0], c[1], c[2], 1f, 0f, kind, bw) }
        for (i in 0 until lat) for (j in 0 until lon) { val q = base + i * (lon + 1) + j; k.tri(q, q + 1, q + lon + 2); k.tri(q, q + lon + 2, q + lon + 1) }
    }
    /** Griffe : petit cône courbe. */
    private fun claw(k: PeltMaker, c: FloatArray, sd: Int, col: FloatArray) {
        val bone = c[7].toInt(); val bw = k.one(if (sd < 0) Bone.other(bone) else bone); val base = k.n; val rows = 5; val seg = 7
        val dx = (c[3] - c[0]) * sd; val dy = c[4] - c[1]; val dz = c[5] - c[2]; val l = sqrt(dx * dx + dy * dy + dz * dz); val ux = if (abs(dy) > 0.9f * l) 1f else 0f; val uy = 1f - ux
        var ax = dy * 0f - dz * uy; var ay = dz * ux - dx * 0f; var az = dx * uy - dy * ux; val m = sqrt(ax * ax + ay * ay + az * az); ax /= m; ay /= m; az /= m; val bx = (dy * az - dz * ay) / l; val by = (dz * ax - dx * az) / l; val bz = (dx * ay - dy * ax) / l
        for (i in 0..rows) for (j in 0..seg) { val t = i / rows.toFloat(); val r = c[6] * sqrt(1f - t * t * 0.98f) * (1f - 0.35f * t); val e = 2f * PI.toFloat() * j / seg; val ca = cos(e); val sa = sin(e); val nx = ax * ca + bx * sa; val ny = ay * ca + by * sa; val nz = az * ca + bz * sa
            k.vertex(c[0] * sd + dx * t + nx * r, c[1] + dy * t + ny * r - 0.004f * t * t, c[2] + dz * t + nz * r, nx, ny, nz, 0f, 0f, col[0], col[1], col[2], 0.8f + 0.2f * t, 0f, 2f, bw) }
        for (i in 0 until rows) for (j in 0 until seg) { val q = base + i * (seg + 1) + j; k.tri(q, q + 1, q + seg + 2); k.tri(q, q + seg + 2, q + seg + 1) }
    }
    /** Oreille : une feuille creuse à deux faces, large au milieu, portée par deux os ; [Spot.u] vaut 0 au creux, 1 au bord, sur la face avant. */
    private fun ear(k: PeltMaker, s: Spot, e: Ear, sd: Int) {
        val rows = 18; val cols = 12; val oc = FloatArray(2); val a0 = floatArrayOf(e.base[0] * sd, e.base[1], e.base[2]); val ax = floatArrayOf((e.tip[0] - e.base[0]) * sd, e.tip[1] - e.base[1], e.tip[2] - e.base[2]); val l = sqrt(ax[0] * ax[0] + ax[1] * ax[1] + ax[2] * ax[2]); for (i in 0..2) ax[i] /= l
        val f = floatArrayOf(e.face[0] * sd, e.face[1], e.face[2]); val q = f[0] * ax[0] + f[1] * ax[1] + f[2] * ax[2]; for (i in 0..2) f[i] -= q * ax[i]; val fl = sqrt(f[0] * f[0] + f[1] * f[1] + f[2] * f[2]); for (i in 0..2) f[i] /= fl
        val u = floatArrayOf(ax[1] * f[2] - ax[2] * f[1], ax[2] * f[0] - ax[0] * f[2], ax[0] * f[1] - ax[1] * f[0])
        val b0 = (if (sd < 0) Bone.other(Bone.EAR) else Bone.EAR).toFloat(); val bw = FloatArray(8)
        fun width(t: Float): Float { val g = e.round; val x = if (t < g) 0.62f + 0.38f * sin(PI.toFloat() / 2f * t / g) else sqrt(max(0f, 1f - ((t - g) / (1f - g)).pow(2))); return e.wide * x }
        fun at(t: Float, v: Float, side: Float, o: FloatArray) { val w = width(t); val c = e.cup * (1f - v * v) * (1f - 0.55f * t) * (if (t > 0.97f) 0f else 1f); val th = 0.010f * sqrt(max(0f, 1f - v * v)) * (1f - 0.6f * t); val up = l * (-0.12f + 1.12f * t); for (i in 0..2) o[i] = a0[i] + ax[i] * up + u[i] * w * v - f[i] * (c - side * th) }
        val p = FloatArray(3); val p1 = FloatArray(3); val p2 = FloatArray(3)
        for (side in intArrayOf(1, -1)) { val base = k.n
            for (i in 0..rows) for (j in 0..cols) { val t = (i / rows.toFloat()).pow(0.9f); val v = sin(PI.toFloat() * (j / cols.toFloat() - 0.5f)); at(t, v, side.toFloat(), p)
                at(min(1f, t + 0.02f), v * 0.98f, side.toFloat(), p1); at(max(0f, t - 0.02f), v * 0.98f, side.toFloat(), p2); val ex = p1[0] - p2[0]; val ey = p1[1] - p2[1]; val ez = p1[2] - p2[2]; at(min(t, 0.985f), min(1f, v + 0.03f), side.toFloat(), p1); at(min(t, 0.985f), max(-1f, v - 0.03f), side.toFloat(), p2); val gx = p1[0] - p2[0]; val gy = p1[1] - p2[1]; val gz = p1[2] - p2[2]
                var nx = ey * gz - ez * gy; var ny = ez * gx - ex * gz; var nz = ex * gy - ey * gx; val nl = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-9f); val sg = if (nx * f[0] + ny * f[1] + nz * f[2] < 0f) -side else side; nx *= sg / nl; ny *= sg / nl; nz *= sg / nl
                // le bord s'arrondit d'une face à l'autre
                val rim = abs(v).pow(6); nx += u[0] * v * rim * 1.5f; ny += u[1] * v * rim * 1.5f; nz += u[2] * v * rim * 1.5f; val r = sqrt(nx * nx + ny * ny + nz * nz); nx /= r; ny /= r; nz /= r
                val b = sstep(0.30f, 0.75f, t); bw[0] = b0; bw[1] = b0 + 1f; bw[4] = 1f - b; bw[5] = b; val root = 1f - sstep(0f, 0.20f, t); if (root > 0f) { bw[2] = Bone.HEAD.toFloat(); bw[6] = root; bw[4] *= 1f - root } else { bw[2] = b0; bw[6] = 0f }
                s.x = p[0]; s.y = p[1]; s.z = p[2]; s.nx = nx; s.ny = ny; s.nz = nz; s.bone = Bone.EAR; s.u = if (side > 0) max(0.01f, max(abs(v), sstep(0.80f, 1f, t))) else 0f; s.v = t; a.paint(s)
                PeltMaker.octa(ax[0] + u[0] * v * 0.5f, ax[1] + u[1] * v * 0.5f, ax[2] + u[2] * v * 0.5f, oc); k.vertex(p[0], p[1], p[2], nx, ny, nz, oc[0], oc[1], s.r, s.g, s.b, if (side > 0) 0.55f + 0.45f * abs(v) else 0.95f, s.len, 0f, bw) }
            for (i in 0 until rows) for (j in 0 until cols) { val c = base + i * (cols + 1) + j; val flip = (side > 0) == (sd > 0); if (flip) { k.tri(c, c + 1, c + cols + 2); k.tri(c, c + cols + 2, c + cols + 1) } else { k.tri(c, c + cols + 2, c + 1); k.tri(c, c + cols + 1, c + cols + 2) } } }
    }
}
