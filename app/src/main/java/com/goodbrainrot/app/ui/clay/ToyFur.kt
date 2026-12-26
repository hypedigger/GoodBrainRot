package com.goodbrainrot.app.ui.clay

import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors

/** Un maillage à peau souple : 20 nombres par sommet (place, normale, brillance et rayure, couleur et creux, trois os, leurs poids et le poil). [furry] : combien d'indices, au début, portent du poil. */
internal class FurMesh(val v: FloatArray, val idx: ShortArray, val furry: Int) { companion object { const val STRIDE = 20 } }

/**
 * Un animal à poil dans une scène de jouets : son maillage, son visage dessiné au pixel et son pelage. [face] : onze fois quatre
 * nombres (voir [FurShaders]) ; [coat] : longueur, finesse, (hauteur de la couche), poil couché ; [muzzle] : d'où part le poil de la tête.
 */
internal class Fur(val name: String, val face: FloatArray, val coat: FloatArray, val muzzle: FloatArray, val ink: Int, val mark: Int, val trimA: Int, val trimB: Int, private val make: () -> FurMesh) {
    @Volatile var mesh: FurMesh? = null; private set
    @Volatile private var asked = false
    /** Prêt ? Sinon il se sculpte, hors du fil de l'interface. */
    fun ready(): Boolean { if (mesh != null) return true; if (!asked) { asked = true; worker.execute { try { mesh = make() } catch (e: Throwable) { Log.w("Toy", "fur $name", e) } } }; return false }
    internal fun now(): FurMesh = mesh ?: make().also { mesh = it }
    private companion object { val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "toy-fur").apply { priority = Thread.NORM_PRIORITY - 1; isDaemon = true } } }
}

/** Les tampons d'un [Fur] dans le contexte courant, et son dessin : la peau, puis ses couches de poils. */
internal class FurGl {
    private class Buf(val v: Int, val i: Int, val n: Int, val furry: Int)
    private val bufs = HashMap<String, Buf>(); private val rows = FloatArray(FurShaders.BONES * 12)
    fun clear() = bufs.clear()
    /** Trois lignes par os suffisent (la quatrième est toujours 0, 0, 0, 1). */
    fun rows(bones: FloatArray): FloatArray { for (b in 0 until minOf(FurShaders.BONES, bones.size / 16)) for (r in 0..2) for (c in 0..3) rows[b * 12 + r * 4 + c] = bones[b * 16 + c * 4 + r]; return rows }
    /** [loc] donne la place d'un uniforme ; [alpha] sous 1 : une silhouette claire, sans rien voir à travers elle-même. */
    fun draw(f: Fur, bones: FloatArray, face: FloatArray, layers: Int, alpha: Float, loc: (String) -> Int) {
        val m = f.mesh ?: return; val b = bufs.getOrPut(f.name) { upload(m) }
        GLES20.glUniform4fv(loc("uBone"), FurShaders.BONES * 3, rows(bones), 0); GLES20.glUniform4fv(loc("uF"), 11, face, 0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, b.v); GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, b.i); var at = 0
        for (k in SIZES.indices) { GLES20.glEnableVertexAttribArray(k); GLES20.glVertexAttribPointer(k, SIZES[k], GLES20.GL_FLOAT, false, FurMesh.STRIDE * 4, at * 4); at += SIZES[k] }
        val coat = loc("uCoat"); fun layer(h: Float, n: Int) { GLES20.glUniform4f(coat, f.coat[0], f.coat[1], h, f.coat[3]); GLES20.glDrawElements(GLES20.GL_TRIANGLES, n, GLES20.GL_UNSIGNED_SHORT, 0) }
        GLES20.glDepthMask(true); if (alpha < 0.99f) { GLES20.glColorMask(false, false, false, false); layer(0f, b.n); GLES20.glColorMask(true, true, true, true); GLES20.glDepthFunc(GLES20.GL_LEQUAL) }
        layer(0f, b.n); GLES20.glDepthMask(false); for (k in 1..layers) layer(k.toFloat() / layers, b.furry); GLES20.glDepthMask(true)
        if (alpha < 0.99f) GLES20.glDepthFunc(GLES20.GL_LESS)
        for (k in 3 until SIZES.size) GLES20.glDisableVertexAttribArray(k)
    }
    private fun upload(m: FurMesh): Buf {
        val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0)
        val v = ByteBuffer.allocateDirect(m.v.size * 4).order(ByteOrder.nativeOrder()); v.asFloatBuffer().put(m.v); val i = ByteBuffer.allocateDirect(m.idx.size * 2).order(ByteOrder.nativeOrder()); i.asShortBuffer().put(m.idx)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, ids[0]); GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, m.v.size * 4, v, GLES20.GL_STATIC_DRAW)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ids[1]); GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, m.idx.size * 2, i, GLES20.GL_STATIC_DRAW)
        return Buf(ids[0], ids[1], m.idx.size, m.furry)
    }
    private companion object { /** aP, aN, aX, aC, aBi, aBw. */ val SIZES = intArrayOf(3, 3, 2, 4, 4, 4) }
}

/**
 * Le pelage et le visage des compagnons (voir ui.toy.ToyShaders, « COAT » et « FACE »), récrits pour les scènes de jouets : OpenGL ES 2,
 * sans extension, sous les lumières de la maison. Mat, à part l'œil et la truffe.
 */
internal object FurShaders {
    /** Autant d'os que ui.dino.Bones. */
    const val BONES = 30
    const val VERT = """
precision highp float;
attribute vec3 aP; attribute vec3 aN; attribute vec2 aX; attribute vec4 aC; attribute vec4 aBi; attribute vec4 aBw;
uniform mat4 uVP; uniform mat4 uM; uniform vec4 uBone[90]; uniform vec4 uCoat; uniform vec4 uMuzzle;
varying vec3 vO; varying vec3 vN; varying vec3 vW; varying vec4 vC; varying vec4 vK; varying vec3 vTx; varying vec3 vTy;   // vK : brillance, rayure, genre, poil
void main() {
  vec3 p = aP; vec3 n = aN; float k = aBw.w;
  if (uCoat.z > 0.0 && k > 0.5) {      // une couche de poils : la peau, un peu plus loin, peignee vers l'arriere
    float hd = step(1.5, k); vec3 lay = mix(vec3(0.0, -0.5, -0.86), normalize(p - uMuzzle.xyz), hd); lay -= n * dot(lay, n);
    p += (n * uCoat.z + lay * uCoat.z * uCoat.z * uCoat.w) * uCoat.x * max(k - 1.0 - hd, 0.0) * 2.5;
  }
  int a = int(aBi.x + 0.5) * 3; int b = int(aBi.y + 0.5) * 3; int c = int(aBi.z + 0.5) * 3;
  vec4 r0 = uBone[a] * aBw.x + uBone[b] * aBw.y + uBone[c] * aBw.z;
  vec4 r1 = uBone[a + 1] * aBw.x + uBone[b + 1] * aBw.y + uBone[c + 1] * aBw.z;
  vec4 r2 = uBone[a + 2] * aBw.x + uBone[b + 2] * aBw.y + uBone[c + 2] * aBw.z;
  vec4 q = vec4(p, 1.0); vec4 w = uM * vec4(dot(r0, q), dot(r1, q), dot(r2, q), 1.0);
  vO = aP; vW = w.xyz; vN = (uM * vec4(dot(r0.xyz, n), dot(r1.xyz, n), dot(r2.xyz, n), 0.0)).xyz; vC = aC;
  vK = vec4(aX, k, k > 0.5 ? max(k - (k > 1.5 ? 2.0 : 1.0), 0.0) * 2.5 : 0.0);
  vTx = (uM * vec4(uBone[a].x, uBone[a + 1].x, uBone[a + 2].x, 0.0)).xyz; vTy = (uM * vec4(uBone[a].y, uBone[a + 1].y, uBone[a + 2].y, 0.0)).xyz;
  gl_Position = uVP * w;
}
"""
    const val FRAG = """
precision highp float;
varying vec3 vO; varying vec3 vN; varying vec3 vW; varying vec4 vC; varying vec4 vK; varying vec3 vTx; varying vec3 vTy;
uniform vec3 uEye; uniform float uAlpha; uniform vec4 uTint; uniform vec4 uLampA; uniform vec4 uLampB; uniform vec4 uLampC; uniform vec4 uRoom; uniform vec4 uRoomH; uniform vec4 uHot;
uniform vec4 uCoat; uniform vec4 uMuzzle; uniform vec4 uF[11]; uniform vec4 uInk; uniform vec4 uMark; uniform vec4 uTrimA; uniform vec4 uTrimB; uniform vec4 uDye; uniform vec4 uPix;   // uDye : teinte du poil, part de sa couleur ; uPix.x : un point d'ecran, en unites de l'animal
float aa(float d, float px) { return clamp(0.5 - d / px, 0.0, 1.0); }
float g3(vec3 p) { p = fract(p * 0.1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
vec3 dye(vec3 c) { float l = dot(c, vec3(0.30, 0.59, 0.11)); return mix(mix(vec3(l), c, uDye.w) * uDye.rgb, c, smoothstep(0.80, 0.93, l)); }      // (le blanc reste blanc)
float tuft(out float rn, out vec3 off) {
  vec3 q = mat3(0.80, 0.36, -0.48, -0.60, 0.48, -0.64, 0.0, 0.80, 0.60) * vO * uCoat.y; q += 0.42 * sin(q.yzx * 0.43 + 1.7) + 0.25 * sin(q.zxy * 1.07);
  vec3 i = floor(q); rn = g3(i); off = vec3(rn, fract(rn * 57.31), fract(rn * 113.7)) - 0.5; return length(fract(q) - 0.5 - off * 0.42) * 2.0;
}
vec3 coat(float rn) { return mix(dye(vC.rgb), dye(uMark.rgb), smoothstep(-0.0045, 0.0045, vK.y + (rn - 0.5) * 0.013 * smoothstep(0.0, 0.2, vK.w)) * 0.94); }
void face(inout vec3 c, inout vec3 n, inout float gloss, inout float occ, inout float even) {
  vec3 o = vO; float sg = o.x < 0.0 ? -1.0 : 1.0; vec3 q = vec3(abs(o.x), o.yz); float px = uPix.x; vec3 deep = c * c * vec3(0.80, 0.72, 0.70); vec4 mood = uF[9]; vec4 gaze = uF[10];
  vec3 tx = normalize(vTx); vec3 ty = normalize(vTy); vec3 tz = cross(tx, ty);
  c = mix(c, vec3(1.0, 0.62, 0.62), (1.0 - smoothstep(0.15, 1.0, length(q - uF[4].xyz) / uF[4].w)) * uF[2].w);
  if (o.z > uF[7].x + 0.02) {          // la bouche : un sillon dans la peau, qui s'ouvre sur du rose et une langue
    float op = mood.z; float big = smoothstep(0.05, 0.35, op); float r = length(vec2(o.x, o.z - uF[7].x));
    float u = atan(o.x, o.z - uF[7].x) / uF[7].w; float side = (abs(u) - 1.0) * uF[7].w * r;
    float y = o.y - uF[7].y - uF[7].z * min(u * u, 1.6) - uMuzzle.w * exp(-u * u * 13.0); float s = sqrt(clamp(1.0 - u * u, 0.0, 1.0)); float H = uF[8].x * op;
    float top = 0.002; float bot = -H * pow(s, 0.75) - 0.002; float d = side > 0.0 ? length(vec2(side, y)) : max(max(y - top, bot - y), side);
    float dv = y > top ? y - top : min(y - bot, 0.0); float e = side > 0.0 ? length(vec2(side, y)) : dv;
    c = mix(c, deep, exp(-e * e / 0.000256) * 0.34 * smoothstep(0.012, -0.03, side)); n = normalize(n + ty * (dv / 0.016 * exp(-dv * dv / 0.000256) * 1.3 * smoothstep(0.004, -0.035, side)));
    vec3 ins = mix(vec3(0.80, 0.30, 0.36), vec3(0.52, 0.12, 0.20), smoothstep(0.0, 0.030, -d));
    vec2 tq = vec2(o.x / uF[8].z, ((y - bot) / max(H, 0.001) - 0.10) / 0.56); float tg = (1.0 - smoothstep(0.90, 1.06, length(tq))) * big;
    ins = mix(ins, mix(vec3(0.93, 0.38, 0.43), vec3(1.0, 0.55, 0.58), clamp(tq.y + 0.35, 0.0, 1.0)) * (1.0 - 0.16 * (1.0 - smoothstep(0.0, 0.012, abs(o.x)))), tg);
    float line = aa(abs(d) - (0.0062 - 0.0022 * big), px); float a = max(aa(d, px) * big, line);
    float ph = max(abs(o.x) - 0.0034, max(top - y, y - 0.042)); line = max(line, aa(ph, px) * step(0.0, o.z - uF[7].x)); a = max(a, line);
    c = mix(c, mix(ins, uInk.rgb, line * (1.0 - 0.45 * big)), a); even = max(even, a * 0.55 * big); gloss = mix(gloss, 0.10 + 0.12 * tg, a); occ = mix(occ, 1.0, a * big);
  }
  vec3 ax = uF[1].xyz; vec3 U = normalize(vec3(ax.z, 0.0, -ax.x)); vec3 V = cross(ax, U); vec3 d3 = q - uF[0].xyz; if (dot(d3, ax) < -0.10) return;
  vec3 wu = (tx * U.x * sg + ty * U.y + tz * U.z) * sg; vec3 wv = tx * V.x * sg + ty * V.y + tz * V.z;
  float uy = dot(d3, V); float ux = (dot(d3, U) - uF[0].w * uy) * sg; vec2 R = uF[2].xy; vec2 g = vec2(ux - gaze.x * 0.010, uy - gaze.y * 0.008);
  float cl = mood.x; float o_ = 1.0 - cl; float x = g.x / R.x; float mid = mix(-0.30 + 0.34 * x * x, 0.42 - 0.66 * x * x, mood.y) * cl; float ho = max(o_, 0.03);
  vec2 k = vec2(x, (g.y / R.y - mid) / ho); float l = length(k); float dd = (l - 1.0) / max(length(k / max(l, 1e-3) / vec2(R.x, R.y * ho)), 1e-3);
  float opn = aa(dd, px) * smoothstep(0.02, 0.12, o_); vec2 e = g / R; float le = length(e);
  vec3 ec = mix(vec3(0.075, 0.035, 0.040), uF[3].rgb, smoothstep(-0.05, 1.0, -e.y) * smoothstep(1.02, 0.62, le));
  if (uF[3].w > 0.0) {                 // oeil de chat : iris clair, grande pupille ovale, cerne sombre
    float pu = length(e / vec2(uF[3].w, 0.80)); float ray = 0.5 + 0.5 * sin(atan(e.y, e.x) * 26.0); vec3 ir = uF[3].rgb * (0.62 + 0.55 * smoothstep(0.75, -0.85, e.y) + 0.10 * ray * smoothstep(0.55, 0.9, le));
    ec = mix(vec3(0.050, 0.030, 0.040), ir, smoothstep(0.96, 1.10, pu)); ec = mix(ec, vec3(0.075, 0.035, 0.040), smoothstep(0.80, 0.93, le));
  }
  float hl = aa((length(e - vec2(-0.28 + gaze.x * 0.1, 0.38 + gaze.y * 0.1)) - 0.28) * R.x, px) + 0.55 * aa((length(e - vec2(0.34, -0.36)) - 0.13) * R.x, px);
  ec = mix(ec, vec3(1.0), clamp(hl, 0.0, 1.0));
  c = mix(c, deep, (1.0 - smoothstep(0.0, 0.030, dd)) * 0.30 * o_); c = mix(c, ec, opn); even = max(even, opn * 0.80); gloss = mix(gloss, 0.6, opn); occ = mix(occ, 1.0, opn); n = normalize(n + (wu * k.x + wv * k.y) * opn * 0.5);
  float sl = mix(0.68, -1.32, mood.y) * x * R.y / R.x * cl; float shut = length(vec2((g.y / R.y - mid) * R.y / sqrt(1.0 + sl * sl), max(abs(x) - 1.02, 0.0) * R.x)) - R.x * 0.15;
  c = mix(c, uInk.rgb, aa(shut, px) * (1.0 - smoothstep(0.04, 0.14, o_)));
}
void main() {
  vec3 N = normalize(vN); vec3 V = normalize(uEye - vW); float occ = vC.a; float even = 0.0; float gloss = 0.0; float a = 1.0; vec3 alb; float rn; vec3 off;
  if (uCoat.z > 0.0) {                 // les poils : des grains semes dans la pose de repos, qui s'affinent vers la pointe
    if (vK.w < 0.03) discard; float d = tuft(rn, off); float h = uCoat.z; float top = 0.55 + 0.45 * rn; float rad = 1.32 * sqrt(max(1.0 - h / top, 0.0)); float px = uPix.x * uCoat.y * 0.8;
    a = h < top ? smoothstep(rad, rad - 0.40 - min(px, 1.0) * 0.4, d) : 0.0; a = mix(a, (1.0 - h) * (1.0 - h * 0.4), smoothstep(0.9, 2.0, px)); a *= smoothstep(0.03, 0.10, vK.w); if (a < 0.05) discard;
    alb = coat(rn); if (vK.z > 1.5) { vec3 q = vec3(abs(vO.x), vO.yz); alb = mix(alb, vec3(1.0, 0.62, 0.62), (1.0 - smoothstep(0.15, 1.0, length(q - uF[4].xyz) / uF[4].w)) * uF[2].w); }
    alb *= mix(0.84, 1.05, pow(h, 0.6)) * (1.0 + 0.09 * (rn - 0.5)); N = normalize(N + off * 0.34 * smoothstep(0.05, 0.5, vK.w)); occ *= mix(0.72, 1.0, h);
  } else if (vK.z > 0.5) {
    tuft(rn, off); alb = coat(rn) * mix(1.0, 0.84, smoothstep(0.02, 0.30, vK.w)) * (1.0 + 0.10 * (rn - 0.5) * smoothstep(0.1, 0.5, vK.w)); N = normalize(N + off * 0.30 * smoothstep(0.1, 0.5, vK.w));
    if (vK.z > 1.5) face(alb, N, gloss, occ, even);
  } else { float w = max(uPix.x, 0.0008); alb = mix(vC.rgb, uTrimB.rgb, smoothstep(-w, w, vK.z)); alb = mix(alb, uTrimA.rgb, smoothstep(-w, w, vK.y)); gloss = vK.x; }
  float room = 1.0;
  if (uRoomH.w > 0.001) { vec3 e = uRoomH.xyz - abs(vW - uRoom.xyz); vec3 m = step(abs(N), vec3(0.75)); vec3 k = exp(-max(e, 0.0) / 0.42) * m; room = 1.0 - uRoomH.w * clamp(0.42 * k.x + 0.40 * k.y + 0.40 * exp(-max(vW.z - (uRoom.z - uRoomH.z), 0.0) / 0.55) * m.z, 0.0, 0.9); }
  vec3 L = normalize(vec3(0.42, 0.80, 0.62)); float nv = clamp(dot(N, V), 0.0, 1.0); float dif = clamp((dot(N, L) + 0.42) / 1.42, 0.0, 1.0); dif *= dif * 0.35 + 0.65; float up = N.y * 0.5 + 0.5; float ao = mix(0.50, 1.0, occ) * room;
  vec3 lit = mix(vec3(0.70, 0.60, 0.68), vec3(0.70, 0.67, 0.74), up) * ao + vec3(0.45, 0.41, 0.38) * dif * mix(0.60, 1.0, ao);
  vec3 col = alb * lit; col = mix(col, alb * alb * vec3(0.90, 0.78, 0.78) * (0.62 + 0.42 * up), (1.0 - dif) * 0.24); col = mix(col, alb * 1.04, even);
  for (int i = 0; i < 2; i++) { vec4 l = i == 0 ? uLampA : uLampB; if (l.w <= 0.0) continue; vec3 d = l.xyz - vW; float q = length(d); float k = clamp(1.0 - q / l.w, 0.0, 1.0); k *= k * (0.30 + 0.70 * clamp(dot(N, d / q) * 0.8 + 0.2, 0.0, 1.0)); col += alb * uLampC.rgb * uLampC.a * k * mix(0.55, 1.0, occ); }
  vec3 hv = normalize(L + V); col += gloss * vec3(1.0, 0.97, 0.94) * 0.55 * pow(max(dot(N, hv), 0.0), 46.0);
  col += mix(alb, vec3(1.0), 0.25) * pow(1.0 - nv, 2.6) * 0.20 * room * (uCoat.z > 0.0 ? uCoat.z : 0.35) * (0.4 + 0.6 * up);      // la pointe des poils accroche la lumiere
  col *= mix(vec3(1.0), uTint.rgb, uTint.w) * 1.13; col += uHot.rgb * uHot.w;
  a *= uAlpha; gl_FragColor = vec4(min(col, vec3(1.0)) * a, a);
}
"""
}
