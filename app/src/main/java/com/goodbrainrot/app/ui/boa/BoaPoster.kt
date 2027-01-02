package com.goodbrainrot.app.ui.boa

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
// L'affiche de « Boa glouton » : il attend, la gueule grande ouverte, le nom du jeu dedans, et lorgne le kaki posé devant lui.
// On touche : le kaki saute dans sa gueule, le titre part avec, il referme la mâchoire, avale, et nous gobe à notre tour.
// ===========================================================================
internal class BoaPoster : PosterArt() {
    override val reveal = 1.34f
    override val gone = 1.82f
    private var land = false; private var bg: Bitmap? = null; private var fruit: Bitmap? = null; private var name: Bitmap? = null
    override fun load(res: Resources, land: Boolean, title: String) { this.land = land; bg = PosterGl.image(res, if (land) R.drawable.po_boa_land else R.drawable.po_boa); fruit = PosterGl.image(res, R.drawable.po_boa_kaki); name = PosterGl.image(res, R.drawable.logo_boa) }
    private var face = 0; private var art = 0; private var tBg = 0; private var tFruit = 0; private var tName = 0; private var asp = 1f; private val cover = FloatArray(4); private var tall = 0f
    override fun create(w: Int, h: Int) {
        val b = bg!!; asp = w / h.toFloat(); tBg = PosterGl.texture(b); tFruit = PosterGl.texture(fruit!!); tName = PosterGl.texture(name!!); val ia = b.width / b.height.toFloat(); val zoom = if (land) 0.90f else 1f
        if (asp > ia) { val k = ia / asp; cover[0] = zoom; cover[1] = k * zoom } else { val k = asp / ia; cover[0] = k * zoom; cover[1] = zoom }
        cover[2] = (1f - cover[0]) * 0.5f + (if (land) 0.004f else 0f); cover[3] = (1f - cover[1]) * (if (land) 0.30f else 0.42f); tall = b.height / b.width.toFloat()
        face = PosterGl.program(PosterGl.FULL, FACE); art = PosterGl.program(ART_V, ART_F)
    }
    private fun ease(x: Float) = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    override fun draw(p: PosterTime, w: Int, h: Int) {
        val g = p.go; val t = p.t; val k = K[if (land) 1 else 0]; GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        // la mâchoire : elle respire ; au départ elle claque, mâche, puis s'ouvre en grand sur nous
        val wide = ease((g - 0.10f) / 0.30f) * (1f - ease((g - 0.52f) / 0.08f)); val chew = if (g > 0.52f && g < 1.0f) 0.20f * sin((g - 0.52f) * 13.1f).let { it * it } else 0f; val lunge = ((g - 0.98f) / 0.30f).coerceIn(0f, 1f)
        val shut = (if (g < 0f) 0.030f + 0.022f * sin(t * 1.25f) else 0.03f - 0.13f * wide + chew) * (1f - lunge) - 0.17f * ease(lunge * 1.6f)
        val zoom = 1f + 0.012f * sin(t * 0.8f) * (if (g < 0f) 1f else 0f) - 0.035f * ease((g - 0.84f) / 0.14f) * (1f - lunge) + 7f * lunge * lunge * lunge; val dark = ease((g - 1.10f) / 0.18f); val open = ((g - 1.36f) / 0.42f).coerceIn(0f, 1f).let { it * it * (2f - it) }
        // le regard : il lorgne le kaki, puis nous ; au départ il suit le fruit, puis plisse les yeux de plaisir
        val a = t % 5.6f; val us = ease((a - 2.9f) / 0.18f) * (1f - ease((a - 5.1f) / 0.18f)); var lx = k[14] * (1f - us); var ly = k[15] * (1f - us); if (g >= 0f) { val q = ease(g / 0.12f); val up = ease((g - 0.18f) / 0.28f); lx = lx * (1f - q) + k[14] * q * (1f - up); ly = ly * (1f - q) + q * (k[15] * (1f - up) + 0.9f * up) }
        val b = t % 3.7f; val blink = if (g < 0f && b < 0.16f) sin(b / 0.16f * 3.1416f) else 0f; val joy = ease((g - 0.54f) / 0.08f) * (1f - ease((g - 0.96f) / 0.08f))
        if (open > 0f) PosterGl.over() else GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glUseProgram(face); PosterGl.bind(0, tBg); i(face, "sBg", 0); f4(face, "uCover", cover); f4(face, "uMouth", floatArrayOf(k[0], k[1], k[2], k[3])); f1(face, "uLow", k[4]); f1(face, "uShut", shut); f1(face, "uTop", k[5]); f1(face, "uTall", tall); f4(face, "uEyes", floatArrayOf(k[6], k[7], k[8], k[9])); f2(face, "uEye", k[10], k[11]); f1(face, "uPup", k[12]); f2(face, "uLook", lx, ly); f2(face, "uLid", max(blink, joy * 0.50f), joy * 0.46f); f2(face, "uSkin", 0.5f, k[13]); f1(face, "uZoom", zoom); f1(face, "uDark", dark); f1(face, "uOpen", open); f1(face, "uAsp", asp); f1(face, "uT", t); PosterGl.quad()
        if (g < 0.58f) { PosterGl.over(); GLES30.glUseProgram(art); i(art, "sArt", 0); f1(art, "uAsp", asp)
            val tx = (k[0] - cover[2]) / cover[0]; val ty = (k[1] + 0.02f - cover[3]) / cover[1]
            // le titre, au fond de la gueule : au départ il tourne et disparaît dans la gorge
            val n = name!!; val u = ease((g - 0.30f) / 0.24f); val come = ease((t - 0.15f) / 0.55f); val sw = k[16] / cover[0] * (0.90f + 0.10f * come) * (1f - 0.93f * u) * (1f + 0.012f * sin(t * 1.25f + 2f)); val sh = sw * asp * n.height / n.width; val cx = 0.5f * 0f + tx; val cy = (k[17] - cover[3]) / cover[1] * (1f - u) + ty * u + 0.004f * sin(t * 1.25f); PosterGl.bind(0, tName); put(cx, cy, sw, sh, 2.6f * u * u, come, 0.85f * u)
            // le kaki : il tremble un peu quand on le regarde ; au départ il saute dans la gueule
            val f = fruit!!; val hop = ((g - 0.06f) / 0.40f).coerceIn(0f, 1f); val fx = (k[18] - cover[2]) / cover[0]; val fy = (k[19] - cover[3]) / cover[1]; val fw = k[20] / 0.7f / cover[0] * (1f - 0.80f * ease(hop)); val fh = fw * asp * f.height / f.width; val sq = if (g in 0f..0.06f) g / 0.06f else 0f; PosterGl.bind(0, tFruit)
            val px = fx + (tx - fx) * hop; val py = fy + (ty - fy) * hop - (if (land) 0.30f else 0.13f) * 4f * hop * (1f - hop); val jig = if (g < 0f && a < 2.9f) 0.018f * sin(t * 19f) * max(0f, sin(a * 2.2f)) else 0f; if (hop < 0.6f) put(fx + 0.035f / cover[0], fy + k[21] / cover[1], k[20] / cover[0] * 1.5f, k[20] / cover[0] * asp * 0.50f, 0f, 0.62f * (1f - hop / 0.6f), 1f, 6.5f); put(px, py + fh * 0.04f * sq, fw * (1f + 0.07f * sq), fh * (1f - 0.09f * sq), jig + 3.5f * hop, 1f, 0.8f * ease((hop - 0.65f) / 0.35f)) }
        GLES30.glDisable(GLES30.GL_BLEND)
    }
    private fun put(x: Float, y: Float, w: Float, h: Float, turn: Float, alpha: Float, dark: Float, soft: Float = -0.4f) { f4(art, "uAt", floatArrayOf(x, y, w, h)); f4(art, "uHow", floatArrayOf(turn, alpha, dark, soft)); PosterGl.quad() }

    private companion object {
        /**
         * Portrait, puis couché, en parts de l'image. Gueule : milieu x, y, demi-largeur, hauteur de la voûte ; 4 : profondeur de la mâchoire ; 5 : dessus de la tête ;
         * 6-9 : les yeux ; 10-11 : leurs rayons ; 12 : la pupille ; 13 : où prendre la peau des paupières ; 14-15 : où est le kaki, vu des yeux ; 16-17 : titre (largeur, y) ; 18-20 : kaki (x, y, largeur) ; 21 : son ombre, plus bas.
         */
        val K = arrayOf(
            floatArrayOf(0.5f, 0.44f, 0.385f, 0.2135f, 0.312f, 0.045f, 0.275f, 0.107f, 0.7305f, 0.107f, 0.136f, 0.0628f, 0.0546f, 0.145f, 0.12f, 0.95f, 0.82f, 0.378f, 0.4905f, 0.800f, 0.31f, 0.058f),
            floatArrayOf(0.5f, 0.42f, 0.235f, 0.135f, 0.49f, 0.02f, 0.366f, 0.128f, 0.628f, 0.128f, 0.028f, 0.078f, 0.0195f, 0.17f, 0.85f, 0.75f, 0.30f, 0.60f, 0.83f, 0.84f, 0.155f, 0.095f))
        const val HEAD = "#version 300 es\nprecision highp float; precision highp int; in vec2 uv; out vec4 o;\n"
        val FACE = HEAD + PosterGl.NOISE + """uniform sampler2D sBg; uniform vec4 uCover, uMouth, uEyes; uniform vec2 uEye, uLook, uLid, uSkin; uniform float uLow, uShut, uTop, uTall, uPup, uZoom, uDark, uOpen, uAsp, uT;
vec3 eye(vec3 c, float hold, vec2 q, vec2 at, vec2 look){ vec2 e = (q - at) / uEye; float d = length(e); if (d > 1.02) return c; float in1 = smoothstep(1.0, 0.95, d); vec2 pc = look * (1.0 - uPup / uEye.x) * 0.72; vec2 w = (e - pc) * uEye.x / uPup; float pr = length(w); float aa = fwidth(pr) * 1.2; vec3 ball = c; ball = mix(ball, ball * 0.80, smoothstep(1.35, 0.9, pr)); ball = mix(ball, vec3(0.018, 0.016, 0.020) + 0.10 * smoothstep(0.55, 1.0, pr) * smoothstep(-0.2, 1.0, w.y) * vec3(1.0, 0.72, 0.5), smoothstep(1.0 + aa, 1.0 - aa, pr)); ball = mix(ball, vec3(1.0), smoothstep(0.215 + aa, 0.215 - aa, length(w - vec2(-0.40, -0.42))) + 0.35 * smoothstep(0.12 + aa, 0.12 - aa, length(w - vec2(0.38, 0.40))));
  float up = -1.05 + 2.1 * uLid.x + 0.16 * (1.0 - e.x * e.x) * (1.0 - 2.0 * abs(uLid.x - 0.5)), lo = 1.05 - 2.1 * uLid.y - 0.34 * (1.0 - e.x * e.x) * smoothstep(0.0, 0.3, uLid.y); float a2 = fwidth(e.y) * 1.5; float lid = max(smoothstep(up + a2, up - a2, e.y) * step(0.01, uLid.x), smoothstep(lo - a2, lo + a2, e.y) * step(0.01, uLid.y)); vec3 sk = texture(sBg, vec2(uSkin.x + e.x * uEye.x * 0.8, uSkin.y + e.y * uEye.y * 0.35)).rgb / 0.91; sk *= 1.06 - 0.30 * d * d * d; float edge = max(smoothstep(0.10, 0.0, abs(e.y - up)) * step(0.01, uLid.x), smoothstep(0.10, 0.0, abs(e.y - lo)) * step(0.01, uLid.y)); sk *= 1.0 - 0.42 * edge; ball *= 1.0 - 0.45 * smoothstep(0.28, 0.0, e.y - up) * step(0.01, uLid.x); ball = mix(ball, sk, lid); return mix(c, ball, in1 * hold); }
void main(){ vec2 z = uCover.xy * uv + uCover.zw; vec2 m0 = uMouth.xy + vec2(0.0, 0.02); vec2 q = m0 + (z - m0) / uZoom; float s = sqrt(max(0.0, 1.0 - pow((q.x - uMouth.x) / uMouth.z, 2.0))); float edge = smoothstep(0.0, 0.35, s); float U = uMouth.y - uMouth.w * s, L = uMouth.y + uLow * s, M = uMouth.y + 0.20 * uLow - 0.05 * uLow * cos((q.x - uMouth.x) / uMouth.z * 3.1416); float sh = uShut; float U1 = mix(U, M, sh * edge), L1 = mix(L, M, sh * edge); float v = q.y, y; float inside = 0.0;
  if (v < U1) { float d = U1 - U, e = uTop + d; y = v > e ? v - d : v * uTop / max(e, 0.001); } else if (v > L1) { y = L + (v - L1) * (1.0 - L) / max(0.001, 1.0 - L1); } else { inside = 1.0; y = U + (v - U1) * (L - U) / max(0.0005, L1 - U1); }
  // la langue ondule à peine
  float to = smoothstep(0.14, 0.0, abs(q.x - uMouth.x)) * smoothstep(uMouth.y + 0.05, uMouth.y + 0.20, y) * smoothstep(L + 0.06, L - 0.05, y); vec2 k = vec2(q.x + to * 0.0045 * sin(y * 26.0 - uT * 2.1), y); vec4 bg = texture(sBg, k); vec3 c = bg.rgb / bg.a; float hold = smoothstep(0.935, 0.975, bg.a);
  c = eye(c, hold, k, uEyes.xy, uLook); c = eye(c, hold, k, uEyes.zw, uLook); float shut = clamp(sh, 0.0, 1.0); float line = smoothstep(0.010, 0.0, abs(v - M)) * smoothstep(0.75, 0.97, shut) * edge; c = mix(c, vec3(0.16, 0.045, 0.03), line * 0.85); c *= 1.0 - 0.28 * smoothstep(0.035, 0.0, v - M) * step(M, v) * smoothstep(0.6, 1.0, shut) * edge; c *= 1.0 - 0.55 * inside * smoothstep(0.25, 0.95, shut);
  c = mix(c, vec3(0.045, 0.008, 0.016), uDark);
  // vue du dedans : la gueule se rouvre sur le jeu, les crochets encore en haut
  float a = 1.0; if (uOpen > 0.0) { vec2 e = (uv - 0.5) * vec2(uAsp, 1.0) / max(uAsp, 1.0); float R = uOpen * 0.95 * length(vec2(uAsp, 1.0)) / max(uAsp, 1.0); float hy = R * (0.35 + 0.65 * uOpen); float d = length(e / vec2(max(R, 1e-3), max(hy, 1e-3))); float hole = smoothstep(1.0, 0.985, d); float gum = smoothstep(1.22, 1.0, d); c = mix(c, vec3(0.50, 0.17, 0.20), gum * 0.9);
    for (int i = 0; i < 2; i++) { float fx = (float(i) * 2.0 - 1.0) * R * 0.42; float top = -hy * sqrt(max(0.0, 1.0 - 0.42 * 0.42)); float l = clamp((e.y - top + 0.01) / (R * 0.42), 0.0, 1.0); float fw = R * 0.075 * sqrt(1.0 - l); float fang = smoothstep(fw + 0.003, fw - 0.003, abs(e.x - fx - 0.02 * R * l)) * step(top - 0.01, e.y) * step(l, 0.999); hole *= 1.0 - fang; c = mix(c, vec3(0.97, 0.94, 0.86) * (0.80 + 0.2 * (1.0 - abs(e.x - fx) / max(fw, 1e-3))), fang); } a = 1.0 - hole; }
  o = vec4(c * a, a); }"""
        const val ART_V = """#version 300 es
layout(location=0) in vec2 a; out vec2 uv; uniform vec4 uAt, uHow; uniform float uAsp; void main(){ uv = vec2(a.x * 0.5 + 0.5, 0.5 - a.y * 0.5); vec2 p = vec2(a.x * 0.5 * uAt.z * uAsp, -a.y * 0.5 * uAt.w); float s = sin(uHow.x), c = cos(uHow.x); p = vec2(p.x * c - p.y * s, p.x * s + p.y * c); p.x /= uAsp; p += uAt.xy; gl_Position = vec4(p.x * 2.0 - 1.0, 1.0 - p.y * 2.0, 0.0, 1.0); }"""
        const val ART_F = """#version 300 es
precision highp float; in vec2 uv; out vec4 o; uniform sampler2D sArt; uniform vec4 uHow; void main(){ vec4 c = uHow.w > 1.0 ? vec4(pow(smoothstep(1.0, 0.0, length(uv * 2.0 - 1.0)), 1.3)) : texture(sArt, uv, uHow.w); c.rgb *= 1.0 - uHow.z; o = c * uHow.y; }"""
    }
}
