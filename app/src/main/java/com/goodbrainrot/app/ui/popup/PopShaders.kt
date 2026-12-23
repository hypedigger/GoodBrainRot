package com.goodbrainrot.app.ui.popup

import android.opengl.GLES30
import android.util.Log

// ===========================================================================
// Le livre animé — programmes GLSL (OpenGL ES 3.0) : papier éclairé et ombré, pages imprimées, courtepointe, fond flou,
// lueurs. Lumière principale avec carte d'ombre adoucie, ciel et sol, une lampe, transparence du papier à contre-jour.
// ===========================================================================

internal class Prog(val id: Int) {
    private val loc = HashMap<String, Int>()
    fun u(n: String): Int = loc.getOrPut(n) { GLES30.glGetUniformLocation(id, n) }
    fun use() = GLES30.glUseProgram(id)
}

internal object PopShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\n"

    private const val LIGHT = """
uniform vec3 uEye; uniform vec3 uKeyDir; uniform vec3 uKey; uniform vec3 uSky; uniform vec3 uGnd;
uniform vec3 uLampPos; uniform vec3 uLamp; uniform vec3 uFill; uniform float uExpo; uniform vec4 uBgMix;
uniform highp sampler2DShadow uShadow; uniform mat4 uShadowVP; uniform float uTexel;
float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
float vnoise(vec2 p) { vec2 i = floor(p); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y); }
float shade(vec3 wp, vec3 n) {
    float nl = max(dot(n, uKeyDir), 0.0);
    vec4 q = uShadowVP * vec4(wp + n * (0.006 + 0.010 * (1.0 - nl)), 1.0);
    vec3 s = q.xyz * 0.5 + 0.5;
    if (s.x < 0.0 || s.x > 1.0 || s.y < 0.0 || s.y > 1.0 || s.z > 1.0) return 1.0;
    float a = hash(gl_FragCoord.xy) * 6.2832; float ca = cos(a); float sa = sin(a); mat2 r = mat2(ca, sa, -sa, ca);
    float near = 0.0; float wide = 0.0;
    for (int i = 0; i < TAPS; i++) {
        float k = (float(i) + 0.5) / float(TAPS); float t = float(i) * 2.39996; vec2 o = r * vec2(cos(t), sin(t)) * sqrt(k);
        near += texture(uShadow, vec3(s.xy + o * uTexel * 3.2, s.z - 0.0012));
        if ((i & 1) == 0) wide += texture(uShadow, vec3(s.xy + o * uTexel * 13.0, s.z - 0.0045));
    }
    return near / float(TAPS) * 0.62 + wide / float((TAPS + 1) / 2) * 0.38;
}
vec3 tone(vec3 c) { c *= uExpo; c = (c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14); return sqrt(clamp(c, 0.0, 1.0)); }
vec3 light(vec3 base, vec3 n, vec3 wp, float ao, float gloss, float thinPaper) {
    vec3 v = normalize(uEye - wp);
    float sh = shade(wp, n);
    float nl = dot(n, uKeyDir);
    float dif = max((nl + 0.22) / 1.22, 0.0);
    float through = max(-nl, 0.0) * 0.28 * thinPaper;
    vec3 hemi = mix(uGnd, uSky, n.y * 0.5 + 0.5);
    vec3 h = normalize(uKeyDir + v);
    float spec = pow(max(dot(n, h), 0.0), mix(18.0, 90.0, gloss)) * mix(0.05, 1.1, gloss);
    float fr = pow(1.0 - max(dot(n, v), 0.0), 3.0);
    vec3 l = uLampPos - wp; float d2 = dot(l, l); vec3 ld = l * inversesqrt(d2 + 0.0001);
    float lam = max((dot(n, ld) + 0.45) / 1.45, 0.0) / (1.0 + d2 * 9.0);
    float fil = max(dot(n, v) * 0.6 + 0.4, 0.0);
    vec3 c = base * (uKey * (dif * mix(1.0, sh, step(0.0, nl + 0.22)) + through) + hemi * ao * (0.82 + 0.18 * sh) + uLamp * lam * ao + uFill * fil * ao);
    c += uKey * spec * sh * 0.45 + uSky * fr * mix(0.10, 0.35, gloss) * ao;
    c += uLamp * pow(max(dot(n, normalize(ld + v)), 0.0), 24.0) * gloss * 0.5 / (1.0 + d2 * 9.0);
    return c;
}
"""

    private const val PAPER_VS = """
uniform mat4 uVP; uniform mat4 uM; uniform mat4 uL; uniform mat4 uR; uniform mat3 uNL; uniform mat3 uNR;
layout(location = 0) in vec3 aPos; layout(location = 1) in vec3 aNrm; layout(location = 2) in vec2 aMat; layout(location = 3) in vec4 aCol;
out vec3 vWp; out vec3 vN; out vec3 vObj; out vec2 vMat; out vec4 vCol;
void main() {
    vec4 p = uM * vec4(aPos, 1.0); bool left = p.x < 0.0;
    vec4 w = (left ? uL : uR) * p;
    vWp = w.xyz; vN = (left ? uNL : uNR) * (mat3(uM) * aNrm); vObj = p.xyz; vMat = aMat; vCol = aCol;
    gl_Position = uVP * w;
}"""
    private const val PAPER_FS = """
uniform float uGlow; uniform float uFlash;
in vec3 vWp; in vec3 vN; in vec3 vObj; in vec2 vMat; in vec4 vCol; out vec4 oCol;
void main() {
    vec3 g = cross(dFdx(vWp), dFdy(vWp)); vec3 v = uEye - vWp; if (dot(g, v) < 0.0) g = -g;
    vec3 n = normalize(vN); if (dot(n, g) < 0.0) n = -n;
    // fibres du papier et léger crayon gras
    vec2 q = vObj.xy * 90.0 + vObj.z * 37.0; float f = vnoise(q) + 0.5 * vnoise(q * 2.7);
    float wax = vnoise(vec2(vObj.x * 46.0 + vObj.y * 30.0, vObj.y * 9.0 - vObj.x * 13.0 + vObj.z * 11.0));
    vec3 base = vCol.rgb * (0.965 + 0.045 * f) * (0.95 + 0.09 * wax); base *= base;
    n = normalize(n + vec3(f - 0.75, vnoise(q + 9.0) - 0.5, 0.0) * 0.05 * (1.0 - vMat.y));
    vec3 c = light(base, n, vWp, vCol.a, vMat.y, 1.0);
    c += base * vMat.x * uGlow + base * uFlash;
    oCol = vec4(tone(c), 1.0);
}"""

    /** Feuilles, tranches, couvertures : sommets déjà en place. */
    private const val PAGE_VS = """
uniform mat4 uVP;
layout(location = 0) in vec3 aPos; layout(location = 1) in vec3 aNrm; layout(location = 2) in vec2 aUV;
out vec3 vWp; out vec3 vN; out vec2 vUV;
void main() { vWp = aPos; vN = aNrm; vUV = aUV; gl_Position = uVP * vec4(aPos, 1.0); }"""
    /** uKind : 0 image, 1 tranche des pages, 2 toile de couverture, 3 image de couverture. */
    private const val PAGE_FS = """
uniform sampler2D uTex; uniform int uKind; uniform vec3 uTint;
in vec3 vWp; in vec3 vN; in vec2 vUV; out vec4 oCol;
void main() {
    vec3 v = uEye - vWp; vec3 n = normalize(vN); if (dot(n, v) < 0.0 && uKind != 1) n = -n;
    vec3 b; float gloss = 0.04; float ao = 1.0;
    if (uKind == 0 || uKind == 3) {
        b = texture(uTex, vUV).rgb; float f = vnoise(vWp.xz * 110.0); b *= 0.97 + 0.04 * f;
        if (uKind == 0) { float g = smoothstep(0.0, 0.16, abs(vWp.x)); ao = 0.62 + 0.38 * g; } else gloss = 0.35;
    } else if (uKind == 1) { float s = fract(vUV.y * 118.0); b = vec3(0.97, 0.93, 0.85) * (0.80 + 0.20 * smoothstep(0.05, 0.5, s)) * (0.93 + 0.07 * hash(vec2(floor(vUV.y * 118.0), 3.0))); }
    else { float w = vnoise(vUV * vec2(300.0, 60.0)) + vnoise(vUV * vec2(60.0, 300.0)); b = uTint * (0.90 + 0.10 * w); gloss = 0.12; }
    b *= b;
    oCol = vec4(tone(light(b, n, vWp, ao, gloss, uKind == 0 ? 0.6 : 0.0)), 1.0);
}"""

    /** Courtepointe : carrés de tissu rembourrés, coutures ; elle se fond au loin dans le décor flou. */
    private const val TABLE_FS = """
uniform vec3 uT1; uniform vec3 uT2;
in vec3 vWp; in vec3 vN; in vec2 vUV; out vec4 oCol;
void main() {
    vec2 p = mat2(0.93, 0.36, -0.36, 0.93) * vWp.xz * 1.55 + 0.3; vec2 id = floor(p); vec2 f = fract(p) - 0.5; vec2 a = abs(f);
    float e = max(a.x, a.y); float puff = 1.0 - smoothstep(0.30, 0.5, e);
    vec2 g = f * smoothstep(0.24, 0.5, a) * 2.3;
    vec3 n = normalize(vec3(g.x * 0.93 - g.y * 0.36, 1.0, g.x * 0.36 + g.y * 0.93) + vec3(vnoise(p * 5.0) - 0.5, 0.0, vnoise(p * 5.0 + 7.0) - 0.5) * 0.35);
    float h = hash(id + 3.0); vec3 b = mix(uT1, uT2, h);
    float k = hash(id * 1.7 + 11.0);
    if (k < 0.3) { vec2 q = fract(p * 6.0) - 0.5; b = mix(b, mix(b, vec3(1.0, 0.96, 0.88), 0.45), smoothstep(0.23, 0.17, length(q))); }
    else if (k < 0.55) b = mix(b, mix(b, vec3(1.0, 0.96, 0.88), 0.28), smoothstep(0.32, 0.38, abs(fract(p.x * 5.0) - 0.5) * 2.0) * 0.9);
    else if (k < 0.72) { vec2 q = step(0.5, fract(p * 4.0)); b = mix(b, mix(b, vec3(0.25, 0.18, 0.35), 0.16), abs(q.x - q.y)); }
    float st = smoothstep(0.020, 0.012, abs(e - 0.455)) * step(0.45, fract((a.x > a.y ? f.y : f.x) * 17.0)); b = mix(b, vec3(1.0, 0.97, 0.9), st * 0.7);
    b *= 0.94 + 0.08 * vnoise(vWp.xz * 160.0); b *= b;
    vec3 c = tone(light(b, n, vWp, 0.55 + 0.45 * puff, 0.0, 0.0));
    float d = length(vWp.xz - vec2(0.0, 0.1)); float fade = smoothstep(1.25, 3.1, d);
    oCol = vec4(mix(c, uBgMix.rgb, fade * uBgMix.a), 1.0);
}"""

    private const val BACK_VS = """
layout(location = 0) in vec3 aPos; out vec2 vQ; void main() { vQ = aPos.xy; gl_Position = vec4(aPos.xy, 0.9999, 1.0); }"""
    /** Chambre floue : dégradé et ronds de lumière hors de la mise au point. */
    private const val BACK_FS = """
uniform vec3 uTop; uniform vec3 uLow; uniform float uAspect; uniform float uTime; uniform float uHorizon; uniform vec3 uBokeh; uniform vec2 uPan;
in vec2 vQ; out vec4 oCol;
float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
void main() {
    float y = clamp((vQ.y - uHorizon) / (1.0 - uHorizon), 0.0, 1.0);
    vec3 c = mix(uLow, uTop, smoothstep(0.0, 1.0, y));
    vec2 p = vQ * vec2(uAspect, 1.0) + uPan;
    for (int i = 0; i < 16; i++) {
        float f = float(i); vec2 o = vec2((hash(vec2(f, 1.0)) * 2.0 - 1.0) * max(uAspect, 0.6) * 1.1, uHorizon + 0.10 + hash(vec2(f, 2.0)) * (1.0 - uHorizon));
        o.y += sin(uTime * 0.12 + f) * 0.02;
        float r = 0.035 + 0.085 * hash(vec2(f, 3.0)); float d = length(p - o);
        float disc = smoothstep(r, r * 0.86, d) * (0.55 + 0.45 * smoothstep(r * 0.5, r, d));
        c += uBokeh * disc * (0.05 + 0.09 * hash(vec2(f, 4.0))) * (0.75 + 0.25 * sin(uTime * 0.5 + f * 2.0));
    }
    c += (hash(gl_FragCoord.xy) - 0.5) / 160.0;
    oCol = vec4(c, 1.0);
}"""

    private const val DEPTH_VS = """
uniform mat4 uVP; uniform mat4 uM; uniform mat4 uL; uniform mat4 uR; layout(location = 0) in vec3 aPos;
void main() { vec4 p = uM * vec4(aPos, 1.0); gl_Position = uVP * ((p.x < 0.0 ? uL : uR) * p); }"""
    private const val DEPTH_FS = "void main() { }"

    /** Lueurs et confettis : type 0 confetti éclairé, 1 halo, 2 étoile, 3 goutte, 4 cœur, 5 feuille, 6 flocon. */
    private const val FX_VS = """
uniform mat4 uVP; layout(location = 0) in vec3 aPos; layout(location = 1) in vec2 aUV; layout(location = 2) in vec4 aCol; layout(location = 3) in float aKind;
out vec2 vUV; out vec4 vCol; flat out int vKind; void main() { vUV = aUV; vCol = aCol; vKind = int(aKind + 0.5); gl_Position = uVP * vec4(aPos, 1.0); }"""
    private const val FX_FS = """
in vec2 vUV; in vec4 vCol; flat in int vKind; out vec4 oCol;
void main() {
    float r = length(vUV); vec3 c = vCol.rgb; float a = vCol.a;
    if (vKind == 0) { a *= step(max(abs(vUV.x) * 1.5, abs(vUV.y)), 0.8); oCol = vec4(c * a, a); }
    else if (vKind == 1) { float g = max(0.0, 1.0 - r); g = g * g * g; oCol = vec4(c * g * a, 0.0); }
    else if (vKind == 2) { float t = atan(vUV.y, vUV.x); float s = r * (1.0 + 0.30 * cos(t * 5.0 - 1.5708)); float k = smoothstep(0.74, 0.66, s); float g = max(0.0, 1.0 - r); a *= k; oCol = vec4(c * (a + g * g * 0.5 * vCol.a), a); }
    else if (vKind == 3) { float k = smoothstep(0.8, 0.7, r); a *= k; float hi = smoothstep(0.35, 0.1, length(vUV - vec2(-0.25, 0.3))); oCol = vec4((c + hi) * a, a * 0.85); }
    else if (vKind == 4) { vec2 p = vUV * vec2(1.25, 1.2) + vec2(0.0, 0.18); p.y -= 0.62 * sqrt(abs(p.x)) - 0.12; a *= smoothstep(0.80, 0.72, length(p)); oCol = vec4(c * a, a); }
    else if (vKind == 5) { float w = 0.42 * (1.0 - vUV.y * vUV.y); a *= smoothstep(w, w - 0.08, abs(vUV.x)) * step(abs(vUV.y), 0.98); c *= 0.85 + 0.15 * step(0.03, abs(vUV.x)); oCol = vec4(c * a, a); }
    else { float t = atan(vUV.y, vUV.x); float s = r * (1.0 + 0.45 * abs(sin(t * 3.0))); a *= smoothstep(0.8, 0.6, s); oCol = vec4(c * a, a * 0.8); }
}"""

    /** Voile de nuit et coins assombris, par-dessus l'image. */
    private const val VEIL_FS = """
uniform vec3 uVeil; uniform float uDim; uniform float uVig; uniform vec2 uCenter; in vec2 vQ; out vec4 oCol;
void main() { float d = length((vQ - uCenter) * vec2(0.62, 0.62)); float a = clamp(uDim + (uVig + uDim * 0.6) * smoothstep(0.35, 1.05, d), 0.0, 1.0); oCol = vec4(uVeil * a, a); }"""

    class All(val paper: Prog, val page: Prog, val table: Prog, val back: Prog, val depth: Prog, val fx: Prog, val veil: Prog)

    fun build(taps: Int): All? {
        val light = LIGHT.replace("TAPS", "$taps")
        return All(link(PAPER_VS, light + PAPER_FS) ?: return null, link(PAGE_VS, light + PAGE_FS) ?: return null, link(PAGE_VS, light + TABLE_FS) ?: return null,
            link(BACK_VS, BACK_FS) ?: return null, link(DEPTH_VS, DEPTH_FS) ?: return null, link(FX_VS, FX_FS) ?: return null, link(BACK_VS, VEIL_FS) ?: return null)
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES30.glCreateShader(type); GLES30.glShaderSource(s, HEAD + src); GLES30.glCompileShader(s)
        val ok = IntArray(1); GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) { Log.e("PopBook", "shader: " + GLES30.glGetShaderInfoLog(s)); GLES30.glDeleteShader(s); return 0 }
        return s
    }
    private fun link(vs: String, fs: String): Prog? {
        val v = compile(GLES30.GL_VERTEX_SHADER, vs); val f = compile(GLES30.GL_FRAGMENT_SHADER, fs); if (v == 0 || f == 0) return null
        val p = GLES30.glCreateProgram(); GLES30.glAttachShader(p, v); GLES30.glAttachShader(p, f); GLES30.glLinkProgram(p)
        val ok = IntArray(1); GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0); GLES30.glDeleteShader(v); GLES30.glDeleteShader(f)
        if (ok[0] == 0) { Log.e("PopBook", "program: " + GLES30.glGetProgramInfoLog(p)); GLES30.glDeleteProgram(p); return null }
        return Prog(p)
    }
}
