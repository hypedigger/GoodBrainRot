package com.goodbrainrot.app.ui.boat

import android.content.res.Resources
import android.graphics.Bitmap
import android.opengl.GLES30
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.title.PosterArt
import com.goodbrainrot.app.ui.title.PosterGl
import com.goodbrainrot.app.ui.title.PosterGl.f1
import com.goodbrainrot.app.ui.title.PosterGl.f2
import com.goodbrainrot.app.ui.title.PosterGl.f4
import com.goodbrainrot.app.ui.title.PosterGl.i
import com.goodbrainrot.app.ui.title.PosterTime
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// L'affiche de « Turbo Bateau » : on regarde au ras de l'eau, le bateau au-dessus, le nom du jeu dessous. On touche : il
// s'enfonce, bondit par-dessus nous, et l'écume recouvre tout ; quand elle s'écarte, le circuit est là.
// ===========================================================================
internal class BoatPoster : PosterArt() {
    override val reveal = 1.16f
    override val gone = 2.1f
    private var land = false; private var bg: Bitmap? = null; private var hull: Bitmap? = null; private var name: Bitmap? = null
    override fun load(res: Resources, land: Boolean, title: String) {
        this.land = land; bg = PosterGl.image(res, if (land) R.drawable.po_boat_land else R.drawable.po_boat); hull = PosterGl.image(res, if (land) R.drawable.po_boat_land_hull else R.drawable.po_boat_hull)
        name = PosterGl.title(res, R.font.title_metal, title, if (land) 1400 else 1000, track = 0.012f, lean = 0.16f, most = 1.35f, pad = 0.06f, rows = if (land) 1 else 2)
    }
    private var sea = 0; private var art = 0; private var drop = 0; private var foam = 0; private var tBg = 0; private var tHull = 0; private var tName = 0; private var asp = 1f; private val cover = FloatArray(4); private val box = FloatArray(4); private var line = 0f
    override fun create(w: Int, h: Int) {
        val b = bg!!; val n = name!!; asp = w / h.toFloat(); tBg = PosterGl.texture(b); tHull = PosterGl.texture(hull!!); tName = PosterGl.texture(n)
        val ia = b.width / b.height.toFloat(); if (asp > ia) { val k = ia / asp; cover[0] = 1f; cover[1] = k; cover[2] = 0f; cover[3] = (1f - k) * (if (land) 0.75f else 0.15f) } else { val k = asp / ia; cover[0] = k; cover[1] = 1f; cover[2] = (1f - k) * (if (land) 0.10f else 0.55f); cover[3] = 0f }
        line = (LINE[if (land) 1 else 0] - cover[3]) / cover[1]; var tw = if (land) 0.66f else min(0.93f, 0.62f / asp); var th = tw * asp * n.height / n.width; val most = (1f - line) * (if (land) 0.88f else 0.46f); if (th > most) { tw *= most / th; th = most }
        box[0] = 0.5f; box[1] = line + (1f - line) * (if (land) 0.52f else 0.43f); box[2] = tw / 2f; box[3] = th / 2f
        sea = PosterGl.program(PosterGl.FULL, SEA); art = PosterGl.program(HULL_V, HULL_F); drop = PosterGl.program(DROP_V, DROP_F); foam = PosterGl.program(PosterGl.FULL, FOAM)
    }
    override fun draw(p: PosterTime, w: Int, h: Int) {
        val g = p.go; val t = p.t; GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDisable(GLES30.GL_DEPTH_TEST); if (g < FULL) {
            GLES30.glUseProgram(sea); PosterGl.bind(0, tBg); PosterGl.bind(1, tName); i(sea, "sBg", 0); i(sea, "sName", 1); f4(sea, "uCover", cover); f4(sea, "uBox", box); f1(sea, "uT", t); f1(sea, "uAsp", asp); f1(sea, "uLine", line); f1(sea, "uGo", max(0f, g)); f1(sea, "uCome", (t / 1.1f).coerceIn(0f, 1f)); PosterGl.quad()
            hull(g, t); drops(g, t, h) }
        if (g > RISE) { PosterGl.over(); GLES30.glUseProgram(foam); f1(foam, "uT", t); f1(foam, "uGo", g - RISE); f1(foam, "uAsp", asp); f1(foam, "uLine", line); f1(foam, "uOut", ((g - 1.16f) / 0.90f).coerceIn(0f, 1f)); PosterGl.quad(); GLES30.glDisable(GLES30.GL_BLEND) }
    }
    /** Le bateau, à sa place dans l'image ; il danse sur la houle, puis s'enfonce et saute par-dessus nous. */
    private fun hull(g: Float, t: Float) {
        val r = RECT[if (land) 1 else 0]; val x0 = (r[0] - cover[2]) / cover[0]; val x1 = (r[2] - cover[2]) / cover[0]; val y0 = (r[1] - cover[3]) / cover[1]; val y1 = (r[3] - cover[3]) / cover[1]
        val sit = (g / 0.26f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }; val u = ((g - 0.26f) / 0.62f).coerceIn(0f, 1f); val rev = if (g > 0f) sit * (1f - u) else 0f; val px = x0 + (x1 - x0) * 0.55f; val py = y0 + (y1 - y0) * 0.86f
        val swell = 0.0045f * sin(t * 1.35f + 0.6f) + 0.0022f * sin(t * 2.3f); val z = 1f + 3.4f * u * u * (0.35f + 0.65f * u); val dy = swell * (1f - u) + 0.022f * sit * (1f - u) - 0.30f * u * (1.25f - u) - (if (land) 0.55f else 0.34f) * u * u * u
        val turn = (0.011f * sin(t * 1.15f) + 0.006f * sin(t * 2.9f)) * (1f - u) - 0.085f * sit * (1f - 0.4f * u) + 0.05f * u * u + 0.004f * rev * sin(t * 70f); val dx = (0.5f - px) * 0.75f * u * u + 0.0015f * rev * sin(t * 83f)
        PosterGl.over(); GLES30.glUseProgram(art); PosterGl.bind(0, tHull); i(art, "sArt", 0); f4(art, "uRect", floatArrayOf(x0, y0, x1, y1)); f2(art, "uPivot", px, py); f4(art, "uMove", floatArrayOf(dx, dy, z, turn)); f1(art, "uAsp", asp); f1(art, "uDark", 0.35f * u * u); PosterGl.quad(); GLES30.glDisable(GLES30.GL_BLEND)
    }
    /** Les gouttes : l'étrave et le moteur en lancent sans cesse ; au départ, une gerbe. */
    private fun drops(g: Float, t: Float, h: Int) {
        val r = RECT[if (land) 1 else 0]
        fun sx(v: Float) = (v - cover[2]) / cover[0]
        fun sy(v: Float) = (v - cover[3]) / cover[1]
        PosterGl.over(); GLES30.glUseProgram(drop); f1(drop, "uT", t); f1(drop, "uGo", g); f1(drop, "uAsp", asp); f1(drop, "uTall", h.toFloat()); val s = NOSE[if (land) 1 else 0]; f4(drop, "uFrom", floatArrayOf(sx(s[0]), sy(s[1]), sx(s[2]), sy(s[3]))); f1(drop, "uSize", (r[3] - r[1]) / cover[1]); GLES30.glDrawArrays(GLES30.GL_POINTS, 0, 420); GLES30.glDisable(GLES30.GL_BLEND)
    }
    private companion object {
        const val RISE = 0.50f; const val FULL = 1.14f
        /** Portrait, puis couché : la surface de l'eau, la place du bateau dans l'image, et d'où jaillit l'eau (étrave, moteur). */
        val LINE = floatArrayOf(0.425f, 0.700f); val RECT = arrayOf(floatArrayOf(0f, 0.084f, 0.9292f, 0.3891f), floatArrayOf(0f, 0.0556f, 0.5061f, 0.6535f)); val NOSE = arrayOf(floatArrayOf(0.70f, 0.372f, 0.12f, 0.345f), floatArrayOf(0.437f, 0.615f, 0.085f, 0.585f))
        const val HEAD = "#version 300 es\nprecision highp float; precision highp int; in vec2 uv; out vec4 o;\n"
        val SEA = HEAD + PosterGl.NOISE + """uniform sampler2D sBg, sName; uniform vec4 uCover, uBox; uniform float uT, uAsp, uLine, uGo, uCome;
float m(vec2 p){ vec2 q = (p - uBox.xy) / (uBox.zw * 2.0) + 0.5; if (any(lessThan(q, vec2(0.0))) || any(greaterThan(q, vec2(1.0)))) return 0.0; return texture(sName, q).a; }
float mb(vec2 p, float l){ vec2 q = (p - uBox.xy) / (uBox.zw * 2.0) + 0.5; if (any(lessThan(q, vec2(0.0))) || any(greaterThan(q, vec2(1.0)))) return 0.0; return textureLod(sName, q, l).a; }
float caus(vec2 p){ float a = 0.0; for (int i = 0; i < 3; i++) { float f = float(i); vec2 q = p * (1.0 + 0.55 * f) + vec2(uT * (0.22 + 0.07 * f), -uT * (0.13 + 0.05 * f)); q += 0.55 * vec2(vn(q * 1.3 + uT * 0.25), vn(q * 1.3 + 9.0 - uT * 0.21)); a += pow(1.0 - abs(2.0 * vn(q * 1.7) - 1.0), 6.0); } return a * 0.42; }
float bub(vec2 p, float n, float sp){ p *= n; p.y += uT * sp; p.x += 0.22 * sin(p.y * 1.6 + uT); vec2 i = floor(p), f = fract(p) - 0.5; float h = h1(i); vec2 c = (vec2(h1(i + 3.1), h1(i + 5.7)) - 0.5) * 0.6; float s = 0.05 + 0.12 * h * h, d = length(f - c); return step(0.72, h) * (smoothstep(s, s * 0.86, d) * 0.18 + smoothstep(s * 0.22, 0.0, abs(d - s * 0.88)) * 0.55 + smoothstep(s * 0.30, 0.0, length(f - c + s * 0.38)) * 0.9); }
void main(){ float push = uGo * uGo; float dv = uv.y - uLine; float near = exp(-abs(dv) * 9.0); float sw = 0.0050 * sin(uv.x * 5.0 - uT * 1.35) + 0.0026 * sin(uv.x * 11.0 + uT * 1.9) + 0.016 * push * sin(uv.x * 7.0 - uT * 7.0); vec2 p = uv - vec2(0.0, sw * near);
  float under = smoothstep(-0.002, 0.014, p.y - uLine); vec2 wob = vec2(sin(p.y * 21.0 + uT * 1.5) + 0.5 * sin(p.y * 47.0 - uT * 2.1), cos(p.x * 15.0 + uT * 1.2)) * (0.0011 + 0.006 * push); vec3 c = texture(sBg, uCover.xy * (p + wob * under) + uCover.zw).rgb;
  // au-dessus : la mer scintille
  float band = smoothstep(0.075, 0.01, -dv) * (1.0 - under); c += band * pow(vn(vec2(uv.x * uAsp * 70.0 + uT * 1.5, uv.y * 190.0 - uT * 2.0)), 9.0) * 1.1;
  // au-dessous : des rais de soleil, des reflets qui dansent, des bulles
  vec2 s = vec2((uv.x - 0.22) * uAsp, uv.y - uLine + 0.55); float an = atan(s.x, s.y); float ra = vn(vec2(an * 16.0, uT * 0.22)) * 0.6 + vn(vec2(an * 41.0, uT * 0.35)) * 0.4; float deep = max(0.0, dv) / max(0.1, 1.0 - uLine); c += under * pow(ra, 2.2) * exp(-deep * 2.3) * vec3(0.16, 0.38, 0.36) * 0.85;
  c += under * caus(vec2(uv.x * uAsp, uv.y) * 7.0) * exp(-deep * 5.5) * vec3(0.20, 0.38, 0.34); float bb = bub(vec2(uv.x * uAsp, uv.y), 15.0, 1.5) * 0.55 + bub(vec2(uv.x * uAsp + 4.0, uv.y), 26.0, 2.6) * 0.45; c += under * bb * vec3(0.45, 0.75, 0.75) * (0.55 + 2.0 * push);
  // le nom du jeu, plein et blanc, porté par l'eau ; il remonte du fond à l'arrivée
  float e = 1.0 - uCome; vec2 q = uv + vec2(0.0022 * sin(uv.y * 15.0 + uT * 1.7), 0.0026 * sin(uv.x * 7.0 + uT * 1.3)) * (1.0 + 10.0 * push) - vec2(0.0, 0.10 * e * e * e - 0.05 * push); float px = uBox.w * 2.0 / (uBox.w > 0.09 ? 27.0 : 12.0);
  float th = 0.0; for (int i = 1; i <= 7; i++) th = max(th, m(q - vec2(0.0, px * float(i) / 7.0))); float a = m(q), sh = mb(q - vec2(0.0, px * 1.5), 3.5); float y = clamp((uv.y - uBox.y) / uBox.w * 0.5 + 0.5, 0.0, 1.0); float vis = 1.0 - e * e;
  c = mix(c, c * vec3(0.10, 0.32, 0.42), sh * 0.75 * vis); c = mix(c, vec3(0.015, 0.27, 0.37), th * vis); vec3 f = mix(vec3(1.0), vec3(0.79, 0.945, 0.975), y); f *= 0.955 + 0.11 * clamp(caus(vec2(uv.x * uAsp, uv.y) * 6.0 + 2.0), 0.0, 1.0); c = mix(c, f, a * vis); o = vec4(c, 1.0); }"""
        /** L'écume : elle monte de la surface, couvre tout, puis se déchire et découvre le jeu. */
        val FOAM = HEAD + PosterGl.NOISE + """uniform float uT, uGo, uAsp, uLine, uOut;
float cell(vec2 p){ vec2 i = floor(p), f = fract(p); float d = 1.0, e = 1.0; for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) { vec2 g = vec2(x, y); vec2 r = g + vec2(h1(i + g), h1(i + g + 17.3)) - f; float l = dot(r, r); if (l < d) { e = d; d = l; } else if (l < e) e = l; } return sqrt(e) - sqrt(d); }
void main(){ vec2 p = vec2(uv.x * uAsp, uv.y); vec2 fl = vec2(0.0, uGo * 1.5 - uGo * uGo * 0.35); float n = fbm(p * 3.0 + fl * 1.4); float d = abs(uv.y - uLine); float lev = uGo * (1.35 + 1.25 * uGo); float a = smoothstep(0.0, 0.16, lev - d - 0.42 * n + 0.10); float cut = uOut * 1.55; float hole = smoothstep(cut - 0.34, cut, fbm(p * 2.3 + fl * 0.7 + 3.0) * 1.25 + 0.20 + 0.16 * (1.0 - uv.y)); a *= mix(1.0, hole, step(0.0001, uOut));
  vec2 w = p + 0.10 * vec2(vn(p * 5.0 + uT), vn(p * 5.0 + 7.0 - uT)); float c1 = cell(w * 9.0 + fl * 5.0), c2 = cell(w * 21.0 + fl * 9.0 + 4.0); float lace = smoothstep(0.02, 0.30, c1) * 0.55 + smoothstep(0.02, 0.35, c2) * 0.35; float body = clamp(n * 1.25 + 0.18, 0.0, 1.0); vec3 c = mix(vec3(0.96, 0.995, 1.0), vec3(0.30, 0.74, 0.80), lace * (0.25 + 0.75 * (1.0 - body))); c = mix(c, vec3(1.0), smoothstep(0.55, 0.8, n)); c *= 0.90 + 0.14 * vn(p * 2.0 + fl * 2.0); float rim = smoothstep(0.0, 0.5, a) * (1.0 - smoothstep(0.5, 1.0, a)); c = mix(c, vec3(1.0), rim); o = vec4(c * a, a); }"""
        const val HULL_V = """#version 300 es
layout(location=0) in vec2 a; out vec2 uv; uniform vec4 uRect, uMove; uniform vec2 uPivot; uniform float uAsp;
void main(){ uv = vec2(a.x * 0.5 + 0.5, 0.5 - a.y * 0.5); vec2 p = mix(uRect.xy, uRect.zw, uv) - uPivot; p.x *= uAsp; p *= uMove.z; float s = sin(uMove.w), c = cos(uMove.w); p = vec2(p.x * c - p.y * s, p.x * s + p.y * c); p.x /= uAsp; p += uPivot + uMove.xy; gl_Position = vec4(p.x * 2.0 - 1.0, 1.0 - p.y * 2.0, 0.0, 1.0); }"""
        const val HULL_F = """#version 300 es
precision highp float; in vec2 uv; out vec4 o; uniform sampler2D sArt; uniform float uDark; void main(){ vec4 c = texture(sArt, uv, -0.3); c.rgb *= 1.0 - uDark * smoothstep(0.2, 1.0, uv.y); o = c; }"""
        const val DROP_V = """#version 300 es
precision highp float; uniform float uT, uGo, uAsp, uTall, uSize; uniform vec4 uFrom; out float k; float h(float n){ return fract(sin(n * 91.345) * 47453.5453); }
void main(){ float n = float(gl_VertexID); float bow = step(0.42, h(n + 0.5)); float burst = step(200.0, n); float life = 0.75 + 0.55 * h(n + 1.7); float t = fract(uT / life + h(n)) * life, al = 1.0; if (burst > 0.5) { t = uGo - 0.28 - 0.10 * h(n + 2.0); al = step(0.0, t) * step(0.0, uGo); t = max(t, 0.0); }
  vec2 v = bow > 0.5 ? vec2(0.05 + 0.55 * h(n + 3.1), -0.28 - 0.62 * h(n + 4.7)) : vec2(-0.12 - 0.32 * h(n + 3.1), -0.45 - 0.85 * h(n + 4.7)); if (burst > 0.5) v = vec2((h(n + 3.1) - 0.42) * 3.0, -1.0 - 2.4 * h(n + 4.7)) * 0.9; v *= uSize * 1.35; vec2 p = (bow > 0.5 ? uFrom.xy : uFrom.zw) + vec2(0.05 * (h(n + 9.0) - 0.5) / uAsp, 0.0); p += vec2(v.x / uAsp, v.y) * t + vec2(0.0, 1.05 * uSize) * t * t * 1.6; float z = burst > 0.5 ? 1.0 + 5.0 * t * h(n + 6.0) : 1.0;
  gl_Position = vec4(p.x * 2.0 - 1.0, 1.0 - p.y * 2.0, 0.0, 1.0); gl_PointSize = max(1.5, uTall * (0.0016 + 0.0042 * pow(h(n + 5.3), 3.0)) * z); k = al * smoothstep(0.0, 0.06, t) * (burst > 0.5 ? 1.0 : 1.0 - smoothstep(life * 0.6, life, t)); }"""
        const val DROP_F = """#version 300 es
precision highp float; in float k; out vec4 o; void main(){ vec2 p = gl_PointCoord * 2.0 - 1.0; float d = length(p); float a = smoothstep(1.0, 0.72, d) * k; vec3 c = mix(vec3(0.72, 0.90, 0.97), vec3(1.0), smoothstep(0.9, 0.1, length(p + 0.3))); a *= 0.92; o = vec4(c * a, a); }"""
    }
}
