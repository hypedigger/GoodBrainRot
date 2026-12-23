package com.goodbrainrot.app.ui.toy

// ===========================================================================
// Jouets en 3D temps réel (concert, carte d'aventure) — les programmes OpenGL ES 3.
// Matière « vinyle » : lumière principale avec ombres douces, jusqu'à quatre projecteurs de couleur, ciel / sol, reflet
// d'un studio imaginaire, liseré, lumière qui traverse un peu la matière. L'alpha du rendu porte ce qui doit luire
// (lampes, éclats) : le passage final en fait un halo, floute ce qui est loin de la mise au point, et vignette.
// ===========================================================================
internal object ToyShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\n"

    /** Sommet : maillage rigide, ou « tuyau » souple (bras, queue, câble) tendu le long d'une courbe de Bézier. */
    private const val VERT = """
layout(location = 0) in vec3 aPos; layout(location = 1) in vec3 aNrm; layout(location = 2) in vec2 aUV; layout(location = 3) in vec4 aCol;
#ifdef SKIN
// peau souple : jusqu'à trois os par sommet ; aBw.w = matière (0 autre, 1 peau du corps, 2 peau de la tête)
layout(location = 5) in vec4 aBi; layout(location = 6) in vec4 aBw;
uniform float uSkin; uniform mat4 uBone[30];
#endif
uniform mat4 uModel; uniform float uHose; uniform vec3 uH0; uniform vec3 uH1; uniform vec3 uH2; uniform vec2 uHR; uniform vec4 uWave;
void shape(out vec3 wp, out vec3 wn) {
    if (uHose > 0.5) {
        float t = aPos.x;
        vec3 c = mix(mix(uH0, uH1, t), mix(uH1, uH2, t), t);
        vec3 d = normalize(mix(uH1 - uH0, uH2 - uH1, t) + vec3(1e-4, 0.0, 0.0));
        vec3 r = abs(d.z) > 0.9 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 0.0, 1.0);
        vec3 b = normalize(cross(d, r)); vec3 n = cross(b, d);
        wn = normalize(b * aPos.y + n * aPos.z);
        wp = c + wn * mix(uHR.x, uHR.y, t) * aNrm.x;
    } else {
        vec3 p = aPos; vec3 nn = aNrm;
#ifdef SKIN
        if (uSkin > 0.5) {
            mat4 b = uBone[int(aBi.x + 0.5)] * aBw.x + uBone[int(aBi.y + 0.5)] * aBw.y + uBone[int(aBi.z + 0.5)] * aBw.z;
            p = (b * vec4(p, 1.0)).xyz; nn = mat3(b) * nn;
        }
#endif
        // rideau, drapeau : ondulation lente qui grandit vers le bas (ou vers le bout)
        p.z += uWave.x * sin(p.x * uWave.y + uWave.z) * aCol.a * uWave.w;
        wp = (uModel * vec4(p, 1.0)).xyz;
        wn = mat3(uModel) * nn;
    }
}
"""

    /** Les mêmes programmes pour une scène dont un personnage a une peau souple (voir ToyScene.skinned). */
    fun skin(src: String): String = src.replace(HEAD, HEAD + "#define SKIN\n")

    const val LIT_VS = HEAD + VERT + """
uniform mat4 uVP; uniform mat4 uShadowVP;
#ifdef SKIN
out float vSkin;
#endif
out vec3 vWp; out vec3 vN; out vec2 vUV; out vec4 vCol; out vec3 vSh; out vec3 vObj;
void main() {
    vec3 wp, wn; shape(wp, wn);
    vWp = wp; vN = wn; vUV = uHose > 0.5 ? vec2(aUV.x, aUV.y) : aUV; vCol = uHose > 0.5 ? vec4(1.0) : aCol; vObj = aPos;
    if (uWave.x != 0.0) vCol.a = 1.0;
#ifdef SKIN
    vSkin = uSkin > 0.5 ? aBw.w : 0.0;
#endif
    vec4 s = uShadowVP * vec4(wp + normalize(wn) * 0.02, 1.0);
    vSh = s.xyz / s.w * 0.5 + 0.5;
    gl_Position = uVP * vec4(wp, 1.0);
}
"""
    const val DEPTH_VS = HEAD + VERT + """
uniform mat4 uVP;
void main() { vec3 wp, wn; shape(wp, wn); gl_Position = uVP * vec4(wp, 1.0); }
"""
    const val DEPTH_FS = HEAD + "void main() {}\n"

    /** Lumière commune aux objets et aux particules éclairées. */
    private const val LIGHT = """
uniform vec3 uEye; uniform vec3 uKeyDir; uniform vec3 uKeyCol; uniform vec3 uSky; uniform vec3 uGround; uniform vec3 uRim;
uniform vec4 uSpotPos[4]; uniform vec4 uSpotDir[4]; uniform vec3 uSpotCol[4];
uniform vec4 uBall[10]; uniform vec3 uFog; uniform vec2 uFogK; uniform float uExpo; uniform float uTime;
uniform highp sampler2DShadow uShadow; uniform float uShadowPx;
vec3 aces(vec3 c) { c *= uExpo; return clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0); }
float shadowAt(vec3 s) {
    if (s.x < 0.0 || s.x > 1.0 || s.y < 0.0 || s.y > 1.0 || s.z > 1.0) return 1.0;
    float k = 0.0;
    for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++)
        k += texture(uShadow, vec3(s.xy + vec2(float(i), float(j)) * uShadowPx * 1.7, s.z - 0.0012));
    return k / 9.0;
}
// ombre de contact : des boules (corps, têtes) qui cachent un peu du ciel
float contact(vec3 p, vec3 n) {
    float a = 1.0;
    for (int i = 0; i < 10; i++) {
        float r = uBall[i].w; if (r <= 0.0) break;
        vec3 d = uBall[i].xyz - p; float l2 = dot(d, d);
        if (l2 < r * r * 1.02) continue;
        a *= 1.0 - 0.75 * clamp(dot(n, d) / sqrt(l2), 0.0, 1.0) * r * r / l2;
    }
    return a;
}
// studio imaginaire reflété par le vinyle : ciel, bande claire à l'horizon, deux boîtes à lumière
vec3 studio(vec3 r) {
    vec3 c = mix(uGround, uSky, smoothstep(-0.35, 0.55, r.y));
    float box = smoothstep(0.55, 0.62, r.y) * (1.0 - smoothstep(0.86, 0.93, r.y)) * smoothstep(0.05, 0.12, abs(r.x));
    return c + uKeyCol * box * 0.55;
}
vec3 light(vec3 base, vec3 n, vec3 wp, float ao, float gloss, float sss, float sh, out float shine) {
    vec3 v = normalize(uEye - wp);
    float nv = max(dot(n, v), 0.0);
    ao *= contact(wp, n);
    float nl = dot(n, uKeyDir);
    float wrap = 0.12 + 0.35 * sss;
    vec3 c = base * uKeyCol * max((nl + wrap) / (1.0 + wrap), 0.0) * mix(sh, 1.0, 0.10 * sss) * (0.55 + 0.45 * ao);
    c += base * mix(uGround, uSky, n.y * 0.5 + 0.5) * ao;
    // la lumière ressort un peu, plus chaude, là où elle rase la matière
    c += base * base * uKeyCol * sss * 0.35 * pow(1.0 - abs(nl), 3.0) * sh;
    float rough = mix(0.62, 0.10, gloss);
    float a2 = rough * rough; a2 *= a2;
    vec3 h = normalize(uKeyDir + v); float nh = max(dot(n, h), 0.0);
    float dn = nh * nh * (a2 - 1.0) + 1.0;
    float spec = a2 / (3.14159 * dn * dn) * (0.05 + 0.1 * gloss) * max(nl, 0.0) * sh;
    vec3 hot = uKeyCol * min(spec, 6.0);
    for (int i = 0; i < 4; i++) {
        vec3 d = uSpotPos[i].xyz - wp; float dist = length(d); d /= dist;
        float cone = smoothstep(uSpotDir[i].w, mix(uSpotDir[i].w, 1.0, 0.55), dot(-d, uSpotDir[i].xyz));
        if (cone <= 0.0) continue;
        vec3 lc = uSpotCol[i] * cone;
        float k = dot(n, d);
        c += base * lc * max((k + 0.25) / 1.25, 0.0) * (0.5 + 0.5 * ao);
        vec3 hh = normalize(d + v); float x = max(dot(n, hh), 0.0); float e = x * x * (a2 - 1.0) + 1.0;
        hot += lc * min(a2 / (3.14159 * e * e), 8.0) * 0.06 * max(k, 0.0);
    }
    float fr = pow(1.0 - nv, 5.0);
    c += studio(reflect(-v, n)) * (0.03 + 0.55 * fr) * gloss * ao;
    c += uRim * pow(1.0 - nv, 3.0) * (0.35 + 0.65 * clamp(n.y * 0.6 + 0.5, 0.0, 1.0)) * ao;
    c += hot;
    shine = clamp((max(hot.r, max(hot.g, hot.b)) - 0.7) * 0.5, 0.0, 1.0);
    return c;
}
vec3 fogged(vec3 c, vec3 wp) { float f = 1.0 - exp(-max(length(wp - uEye) - uFogK.y, 0.0) * uFogK.x); return mix(c, uFog, clamp(f, 0.0, 0.92)); }
"""

    const val LIT_FS = HEAD + LIGHT + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec4 vCol; in vec3 vSh; in vec3 vObj;
uniform vec4 uTint; uniform vec4 uMat; uniform float uKind;
#ifdef SKIN
in float vSkin; uniform vec4 uSpot[14]; uniform vec3 uSpotA; uniform vec3 uSpotB; uniform vec3 uLip; uniform vec4 uMouth; uniform vec4 uMouth2;
#endif
out vec4 frag;
float h2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float n2(vec2 p) { vec2 i = floor(p); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h2(i), h2(i + vec2(1.0, 0.0)), f.x), mix(h2(i + vec2(0.0, 1.0)), h2(i + vec2(1.0, 1.0)), f.x), f.y); }
void main() {
    vec3 base = vCol.rgb * uTint.rgb; base *= base;
    float gloss = clamp(vUV.x * uMat.x, 0.0, 1.0); float alpha = uTint.a;
    vec3 n = normalize(vN); if (!gl_FrontFacing && uMat.w > 0.5) n = -n;
    if (uKind > 0.5 && uKind < 1.5) {
        // plancher de scène : lames vernies, veines, reflet plus fort en rasant
        float row = floor(vWp.x * 3.2); float w = abs(fract(vWp.x * 3.2) - 0.5);
        float z = vWp.z * 0.55 + h2(vec2(row, 3.0)) * 7.0; float cut = abs(fract(z) - 0.5);
        float grain = n2(vec2(vWp.x * 38.0 + row * 9.0, vWp.z * 2.4)) * 0.6 + n2(vec2(vWp.x * 90.0, vWp.z * 5.0)) * 0.4;
        base *= 0.80 + 0.22 * h2(vec2(row, floor(z))) + 0.20 * (grain - 0.5);
        base *= 1.0 - 0.55 * max(smoothstep(0.478, 0.497, w), smoothstep(0.492, 0.499, cut));
        float nv = max(dot(n, normalize(uEye - vWp)), 0.0);
        alpha = 0.90 - 0.42 * pow(1.0 - nv, 2.5);
    } else if (uKind > 1.5 && uKind < 2.5) {
        // herbe en feutrine : mouchetis doux
        float g = n2(vWp.xz * 9.0) * 0.6 + n2(vWp.xz * 31.0) * 0.4;
        base *= 0.82 + 0.36 * g;
    }
#ifdef SKIN
    else if (vSkin > 0.5) {
        // peau : taches nettes (dans la pose de repos, elles suivent donc le corps), grain très fin, sourire au trait
        vec3 q = vec3(abs(vObj.x), vObj.yz); vec3 c0 = vCol.rgb;
        for (int i = 0; i < 14; i++) {
            float r = uSpot[i].w; if (r == 0.0) break;
            float d = length(q - uSpot[i].xyz); float a = abs(r); float m = 1.0 - smoothstep(a * 0.88, a, d);
            c0 = mix(c0, r > 0.0 ? uSpotA : uSpotB, m * 0.92);
        }
        if (vSkin > 1.5) {
            float my = uMouth.x + uMouth.y * pow(clamp(uMouth.z - q.z, 0.0, 1.0), 1.6) + uMouth.w * q.x * q.x - uMouth2.y * smoothstep(uMouth2.z, uMouth2.w, q.z);
            float e = smoothstep(0.0125, 0.0060, abs(q.y - my)) * smoothstep(uMouth2.x - 0.012, uMouth2.x + 0.004, q.z);
            c0 = mix(c0, uLip, e);
        }
        base = c0 * uTint.rgb; base *= base;
        vec2 g = q.zy * 95.0 + q.x * 60.0;
        n = normalize(n + (vec3(n2(g), n2(g + 17.0), n2(g + 41.0)) - 0.5) * 0.075);
    }
#endif
    else if (uKind > 2.5 && uKind < 3.5) {
        // velours : les plis accrochent la lumière de côté
        float nv = abs(dot(n, normalize(uEye - vWp)));
        base *= 0.75 + 0.9 * pow(1.0 - nv, 2.0);
    }
    float sh = shadowAt(vSh);
    float shine;
    vec3 c = light(base, n, vWp, vCol.a, gloss, uMat.z, sh, shine);
    float em = vUV.y + uMat.y;
    c += vCol.rgb * vCol.rgb * uTint.rgb * uTint.rgb * em * 2.2;
    c = fogged(c, vWp);
    frag = vec4(sqrt(aces(c)), 0.0);
    if (uTint.a < 0.999 || uKind == 1.0) frag.a = alpha;
    else frag.a = clamp(max(shine, em * 0.55), 0.0, 1.0);
}
"""

    /**
     * Ombre posée sur un sol qui n'est pas dessiné (celui de l'image de la caméra) : l'ombre portée, très floue, et
     * l'ombre de contact. uTint : couleur de l'ombre, force ; uMat.x : flou, en fraction de la carte d'ombre.
     */
    const val CATCH_FS = HEAD + LIGHT + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec4 vCol; in vec3 vSh; in vec3 vObj;
uniform vec4 uTint; uniform vec4 uMat;
out vec4 frag;
void main() {
    float a = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) * 6.2832; float k = 0.0;
    if (vSh.x > 0.0 && vSh.x < 1.0 && vSh.y > 0.0 && vSh.y < 1.0) {
        for (int i = 0; i < 20; i++) { float r = sqrt((float(i) + 0.5) / 20.0) * uMat.x; float t = a + float(i) * 2.39996;
            k += texture(uShadow, vec3(vSh.xy + vec2(cos(t), sin(t)) * r, vSh.z - 0.002)); }
        k /= 20.0;
    } else k = 1.0;
    float c = contact(vWp, vec3(0.0, 1.0, 0.0));
    float s = 1.0 - mix(1.0, k, uTint.a) * mix(1.0, c, 0.80);
    frag = vec4(uTint.rgb, clamp(s * (1.0 - smoothstep(0.75, 1.0, length(vUV * 2.0 - 1.0))), 0.0, 1.0));
}
"""

    /** Faisceau de projecteur : cône additif, doux sur les bords, strié de fumée. */
    const val BEAM_FS = HEAD + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec4 vCol; in vec3 vSh; in vec3 vObj;
uniform vec4 uTint; uniform vec3 uEye; uniform float uTime;
out vec4 frag;
float h2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float n2(vec2 p) { vec2 i = floor(p); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h2(i), h2(i + vec2(1.0, 0.0)), f.x), mix(h2(i + vec2(0.0, 1.0)), h2(i + vec2(1.0, 1.0)), f.x), f.y); }
void main() {
    float e = abs(dot(normalize(vN), normalize(uEye - vWp)));
    float t = vUV.y;
    float smoke = 0.65 + 0.5 * n2(vec2(vWp.x * 0.9 + uTime * 0.13, vWp.y * 1.1 - uTime * 0.17) + vWp.z * 0.5) * (0.6 + 0.6 * n2(vWp.xy * 2.7 - uTime * 0.2));
    float k = pow(e, 2.2) * smoothstep(0.0, 0.03, t) * pow(1.0 - t, 1.35) * smoke * uTint.a;
    frag = vec4(uTint.rgb * k, k * 0.12);
}
"""

    /** Mer de jouet : fond clair près des rives, ondulations, écume, reflet du ciel et du soleil. vCol.a = profondeur. */
    const val WATER_FS = HEAD + LIGHT + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec4 vCol; in vec3 vSh; in vec3 vObj;
uniform vec4 uTint; uniform vec4 uIsle[24]; uniform vec3 uDeep; uniform vec3 uShallow;
out vec4 frag;
float h2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float n2(vec2 p) { vec2 i = floor(p); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h2(i), h2(i + vec2(1.0, 0.0)), f.x), mix(h2(i + vec2(0.0, 1.0)), h2(i + vec2(1.0, 1.0)), f.x), f.y); }
void main() {
    vec2 p = vWp.xz; float t = uTime;
    float d = 99.0;
    for (int i = 0; i < 24; i++) { if (uIsle[i].z <= 0.0) break; d = min(d, length((p - uIsle[i].xy) * vec2(1.0, uIsle[i].w)) - uIsle[i].z); }
    float wob = (n2(p * 1.7 + t * 0.25) - 0.5) * 0.34;
    d += wob;
    vec2 q = p + vec2(n2(p * 0.9 + t * 0.12), n2(p * 0.9 - t * 0.10)) * 1.6;
    float a = n2(q * 1.5 + t * 0.10), b = n2(q * 1.5 + vec2(0.05, 0.0) + t * 0.10), c0 = n2(q * 1.5 + vec2(0.0, 0.05) + t * 0.10);
    vec3 n = normalize(vec3((a - b) * 2.6, 1.0, (a - c0) * 2.6));
    vec3 v = normalize(uEye - vWp);
    vec3 col = mix(uShallow, uDeep, smoothstep(-0.05, 1.25, d));
    // filets clairs qui serpentent, comme dans une résine coulée
    float vein = abs(n2(q * vec2(0.55, 0.95) + 7.0) - 0.5); col = mix(col, uShallow, 0.30 * (1.0 - smoothstep(0.0, 0.07, vein)));
    float vein2 = abs(n2(q * vec2(0.9, 1.5) + 31.0) - 0.5); col = mix(col, uDeep * 0.72, 0.45 * (1.0 - smoothstep(0.0, 0.10, vein2)));
    col *= col;
    float sh = shadowAt(vSh);
    vec3 c = col * (uKeyCol * max(dot(n, uKeyDir), 0.0) * (0.35 + 0.65 * sh) + mix(uGround, uSky, 0.8));
    float fr = 0.03 + 0.75 * pow(1.0 - max(dot(n, v), 0.0), 4.0);
    c = mix(c, uSky * 1.35, fr);
    float sp = pow(max(dot(n, normalize(uKeyDir + v)), 0.0), 260.0) * sh;
    c += uKeyCol * sp * 1.6;
    // liserés d'écume qui viennent lécher la rive
    float lace = smoothstep(0.30, 0.55, n2(p * 6.0 + t * 0.3));
    float w1 = smoothstep(0.085, 0.03, abs(d - 0.05)) * (0.55 + 0.45 * lace), w2 = smoothstep(0.035, 0.008, abs(d - 0.24 - 0.06 * sin(t * 0.8))) * lace, w3 = smoothstep(0.022, 0.004, abs(d - 0.46 - 0.08 * sin(t * 0.8 + 1.0))) * lace;
    float foam = max(w1 * 0.95, max(w2 * 0.62, w3 * 0.34));
    c = mix(c, vec3(1.0) * (uKeyCol * 1.05 * (0.4 + 0.6 * sh) + uSky * 0.7), foam);
    c = fogged(c, vWp);
    frag = vec4(sqrt(aces(c)), clamp(sp * 0.7, 0.0, 1.0));
}
"""

    /** Particules : position, axe, case, couleur, genre — 0 papier éclairé, 1 fumée, 2 lueur, 3 étoile, 4 pétale. */
    const val FX_VS = HEAD + """
layout(location = 0) in vec3 aPos; layout(location = 1) in vec3 aNrm; layout(location = 2) in vec2 aUV; layout(location = 3) in vec4 aCol; layout(location = 4) in float aKind;
uniform mat4 uVP; out vec3 vWp; out vec3 vN; out vec2 vUV; out vec4 vCol; flat out float vKind;
void main() { vWp = aPos; vN = aNrm; vUV = aUV; vCol = aCol; vKind = aKind; gl_Position = uVP * vec4(aPos, 1.0); }
"""
    const val FX_FS = HEAD + LIGHT + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec4 vCol; flat in float vKind; out vec4 frag;
void main() {
    vec2 q = vUV * 2.0 - 1.0; float r = length(q);
    if (vKind < 0.5 || vKind > 3.5) {
        if (vKind > 3.5) { float w = 1.0 - q.y * q.y; if (abs(q.x) > w * (0.72 + 0.2 * q.y)) discard; }
        float s; vec3 b = vCol.rgb * vCol.rgb; vec3 n = normalize(vN); if (!gl_FrontFacing) n = -n;
        frag = vec4(sqrt(aces(light(b, n, vWp, 1.0, 0.45, 0.4, 1.0, s))) * vCol.a, vCol.a);
    } else if (vKind < 1.5) {
        float a = smoothstep(1.0, 0.0, r); a = a * a * vCol.a; frag = vec4(vCol.rgb * a, a);
    } else if (vKind < 2.5) {
        float g = exp(-r * r * 5.0) * smoothstep(1.0, 0.7, r) * vCol.a; frag = vec4(vCol.rgb * g, 0.0);
    } else {
        float s = max(0.0, 1.0 - r) * (exp(-abs(q.x * q.y) * 60.0) + exp(-r * 9.0)) * vCol.a; frag = vec4(vCol.rgb * s, 0.0);
    }
}
"""

    const val POST_VS = HEAD + "layout(location = 0) in vec2 aPos; out vec2 vUV;\nvoid main() { vUV = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }\n"

    private const val COC = """
uniform highp sampler2D uDepth; uniform vec2 uNearFar; uniform vec4 uFocus;
float dist(vec2 uv) { float z = texture(uDepth, uv).r * 2.0 - 1.0; return 2.0 * uNearFar.x * uNearFar.y / (uNearFar.y + uNearFar.x - z * (uNearFar.y - uNearFar.x)); }
// flou : x = devant la zone nette, y = derrière
vec2 coc(vec2 uv) { float d = dist(uv); return vec2(clamp((uFocus.x - d) * uFocus.y, 0.0, 1.0), clamp((d - uFocus.z) * uFocus.w, 0.0, 1.0)); }
"""
    /** Réduction au quart : couleur, et le flou de premier plan dans l'alpha (il doit déborder des silhouettes). */
    const val DOWN_FS = HEAD + COC + """
in vec2 vUV; uniform sampler2D uTex; uniform vec2 uPx; out vec4 frag;
void main() {
    vec3 c = vec3(0.0); float nearC = 0.0;
    for (int i = 0; i < 4; i++) { vec2 o = vec2(float(i & 1) * 2.0 - 1.0, float(i >> 1) * 2.0 - 1.0) * uPx; c += texture(uTex, vUV + o).rgb; nearC = max(nearC, coc(vUV + o).x); }
    frag = vec4(c * 0.25, nearC);
}
"""
    const val BRIGHT_FS = HEAD + """
in vec2 vUV; uniform sampler2D uTex; uniform vec2 uPx; out vec4 frag;
void main() { vec3 c = vec3(0.0);
    for (int i = -1; i <= 2; i++) for (int j = -1; j <= 2; j++) { vec4 t = texture(uTex, vUV + (vec2(float(i), float(j)) - 0.5) * uPx * 2.0); c += t.rgb * t.a; }
    frag = vec4(c / 16.0, 1.0); }
"""
    const val BLUR_FS = HEAD + """
in vec2 vUV; uniform sampler2D uTex; uniform vec2 uPx; out vec4 frag;
void main() {
    vec4 c = texture(uTex, vUV) * 0.1964;
    c += (texture(uTex, vUV + uPx * 1.4118) + texture(uTex, vUV - uPx * 1.4118)) * 0.2969;
    c += (texture(uTex, vUV + uPx * 3.2941) + texture(uTex, vUV - uPx * 3.2941)) * 0.0945;
    c += (texture(uTex, vUV + uPx * 5.1765) + texture(uTex, vUV - uPx * 5.1765)) * 0.0104;
    frag = c;
}
"""
    const val FINAL_FS = HEAD + COC + """
in vec2 vUV; uniform sampler2D uTex; uniform sampler2D uSoft; uniform sampler2D uGlow; uniform vec4 uGrade; uniform vec3 uFade;
out vec4 frag;
void main() {
    vec3 c = texture(uTex, vUV).rgb; vec4 s = texture(uSoft, vUV);
    vec2 k = coc(vUV);
    float f = max(max(k.x, k.y), smoothstep(0.05, 0.55, s.a));
    c = mix(c, s.rgb, f);
    c += texture(uGlow, vUV).rgb * uGrade.x;
    vec2 q = vUV - 0.5; c *= 1.0 - uGrade.y * smoothstep(0.35, 0.85, length(q * vec2(1.0, 0.95)));
    float l = dot(c, vec3(0.3, 0.59, 0.11)); c = mix(vec3(l), c, uGrade.z);
    c = mix(c, uFade, uGrade.w);
    c += (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    frag = vec4(c, 1.0);
}
"""
}
