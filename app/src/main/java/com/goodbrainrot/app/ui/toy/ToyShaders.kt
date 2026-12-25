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
// peau souple : jusqu'à trois os par sommet ; aBw.w = matière (0 autre, 1 peau du corps, 2 peau de la tête), plus 0,4 fois la
// longueur du poil. uCoat (pelage, « COAT ») : longueur, finesse, hauteur de cette couche de poils (0 : la peau), poil couché
layout(location = 5) in vec4 aBi; layout(location = 6) in vec4 aBw;
uniform float uSkin; uniform mat4 uBone[30]; uniform vec4 uCoat; uniform vec4 uMuzzle;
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
            if (uCoat.z > 0.0 && aBw.w > 0.5) {
                // une couche de poils : la peau, un peu plus loin, et peignée vers l'arrière (depuis le museau, sur la tête)
                float hd = step(1.5, aBw.w); vec3 lay = mix(vec3(0.0, -0.5, -0.86), normalize(p - uMuzzle.xyz), hd); lay -= nn * dot(lay, nn);
                p += (nn * uCoat.z + lay * uCoat.z * uCoat.z * uCoat.w) * uCoat.x * max(aBw.w - 1.0 - hd, 0.0) * 2.5;
            }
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

    /** Matière « peluche et feutrine » au lieu du vinyle, et un décor éclairé à peu de frais (voir ToyScene.plush). */
    fun plush(src: String): String = src.replace(HEAD, HEAD + "#define PLUSH\n")

    const val LIT_VS = HEAD + VERT + """
uniform mat4 uVP; uniform mat4 uShadowVP;
#ifdef SKIN
out float vSkin; out float vFur; out vec3 vTx; out vec3 vTy; out vec3 vTz;
#endif
out vec3 vWp; out vec3 vN; out vec2 vUV; out vec4 vCol; out vec3 vSh; out vec3 vObj;
void main() {
    vec3 wp, wn; shape(wp, wn);
    vWp = wp; vN = wn; vUV = uHose > 0.5 ? vec2(aUV.x, aUV.y) : aUV; vCol = uHose > 0.5 ? vec4(1.0) : aCol; vObj = aPos;
    if (uWave.x != 0.0) vCol.a = 1.0;
#ifdef PLUSH
    if (uHose > 0.5) vObj = vec3(aPos.x * 0.35, aPos.yz * uHR.x);      // le poil d'un bras garde la taille de celui du corps
#endif
#ifdef SKIN
    vSkin = uSkin > 0.5 ? aBw.w : -0.4; vFur = vSkin > 0.5 ? max(vSkin - (vSkin > 1.5 ? 2.0 : 1.0), 0.0) * 2.5 : 0.0; vTx = vec3(1.0, 0.0, 0.0); vTy = vec3(0.0, 1.0, 0.0); vTz = vec3(0.0, 0.0, 1.0);
    if (vSkin > 1.5) { mat3 h = mat3(uModel) * mat3(uBone[int(aBi.x + 0.5)]); vTx = normalize(h[0]); vTy = normalize(h[1]); vTz = normalize(h[2]); }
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
        if (uSpotCol[i].r + uSpotCol[i].g + uSpotCol[i].b <= 0.0) continue;      // éteint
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

    /**
     * Un visage d'animal, dessiné au pixel sur sa tête : net à toute distance, il suit la peau quand la mâchoire s'ouvre. Tout est donné
     * dans la pose de repos (voir ui.dino.Face) ; vTx, vTy, vTz sont les axes de la tête dans le monde.
     */
    private const val FACE = """
uniform vec4 uFace[11]; uniform vec3 uInk; uniform vec3 uBrowInk; uniform vec4 uMuzzle;
float aa(float d, float px) { return clamp(0.5 - d / px, 0.0, 1.0); }
void face(inout vec3 c, inout vec3 n, inout float gloss, inout float occ, inout float flat_) {
    vec3 o = vObj; float sg = o.x < 0.0 ? -1.0 : 1.0; vec3 q = vec3(abs(o.x), o.yz); float px = max(length(fwidth(vObj)) * 0.75, 1e-5);
    vec3 deep = c * c * vec3(0.80, 0.72, 0.70); vec4 mood = uFace[9]; vec4 gaze = uFace[10];
    // joues roses, narines
    c = mix(c, vec3(1.0, 0.42, 0.50), (1.0 - smoothstep(0.15, 1.0, length(q - uFace[4].xyz) / uFace[4].w)) * (uFace[2].w > 0.0 ? uFace[2].w : 0.80 + 0.12 * gaze.z));
    float nd = length((q - uFace[5].xyz) / vec3(1.25, 0.9, 1.0)) - uFace[5].w;
    c = mix(c, uInk, aa(nd, px) * 0.8); c = mix(c, deep, (1.0 - smoothstep(0.0, 0.02, nd)) * 0.25);
    // ---- bouche : un sillon creusé dans la peau, qui s'ouvre sur du rose et une langue
    if (o.z > uFace[7].x + 0.02) {
        float op = mood.z; float big = smoothstep(0.05, 0.35, op); float r = length(vec2(o.x, o.z - uFace[7].x));
        float u = atan(o.x, o.z - uFace[7].x) / uFace[7].w; float side = (abs(u) - 1.0) * uFace[7].w * r;
        float y = o.y - uFace[7].y - uFace[7].z * min(u * u, 1.6) - uMuzzle.w * exp(-u * u * 13.0); float s = sqrt(clamp(1.0 - u * u, 0.0, 1.0)); float H = uFace[8].x * op;
        float top = 0.002; float bot = -H * pow(s, 0.75) - 0.002; float d = side > 0.0 ? length(vec2(side, y)) : max(max(y - top, bot - y), side);
        float dv = y > top ? y - top : min(y - bot, 0.0); float e = side > 0.0 ? length(vec2(side, y)) : dv;
        c = mix(c, deep, exp(-e * e / 0.000256) * 0.34 * smoothstep(0.012, -0.03, side));
        n = normalize(n + vTy * (dv / 0.016 * exp(-dv * dv / 0.000256) * 1.3 * smoothstep(0.004, -0.035, side)));
        vec3 ins = mix(vec3(0.80, 0.30, 0.36), vec3(0.52, 0.12, 0.20), smoothstep(0.0, 0.030, -d));
        vec2 tq = vec2(o.x / uFace[8].z, ((y - bot) / max(H, 0.001) - 0.10) / 0.56); float tg = (1.0 - smoothstep(0.90, 1.06, length(tq))) * big;
        vec3 tc = mix(vec3(0.93, 0.38, 0.43), vec3(1.0, 0.55, 0.58), clamp(tq.y + 0.35, 0.0, 1.0)) * (1.0 - 0.16 * (1.0 - smoothstep(0.0, 0.012, abs(o.x))));
        ins = mix(ins, tc, tg);
        float line = aa(abs(d) - (0.0062 - 0.0022 * big), px); float a = max(aa(d, px) * big, line);
        // (babines : la ligne remonte au milieu, jusque sous la truffe)
        if (uMuzzle.w > 0.0) { float ph = max(abs(o.x) - 0.0034, max(top - y, y - 0.042)); line = max(line, aa(ph, px) * step(0.0, o.z - uFace[7].x)); a = max(a, line); }
        c = mix(c, mix(ins, uInk, line * (1.0 - 0.45 * big)), a); flat_ = max(flat_, a * 0.55 * big); gloss = mix(gloss, 0.10 + 0.12 * tg, a); occ = mix(occ, 1.0, a * big);
    }
    // ---- yeux
    vec3 ax = uFace[1].xyz; vec3 U = normalize(vec3(ax.z, 0.0, -ax.x)); vec3 V = cross(ax, U); vec3 d3 = q - uFace[0].xyz; if (dot(d3, ax) < -0.10) return;
    vec3 wu = (vTx * U.x * sg + vTy * U.y + vTz * U.z) * sg; vec3 wv = vTx * V.x * sg + vTy * V.y + vTz * V.z;
    float uy = dot(d3, V); float ux = (dot(d3, U) - uFace[0].w * uy) * sg; vec2 R = uFace[2].xy; vec2 g = vec2(ux - gaze.x * 0.010, uy - gaze.y * 0.008);
    float cl = mood.x; float o_ = 1.0 - cl; float x = g.x / R.x; float mid = mix(-0.30 + 0.34 * x * x, 0.42 - 0.66 * x * x, mood.y) * cl; float ho = max(o_, 0.03);
    vec2 k = vec2(x, (g.y / R.y - mid) / ho); float l = length(k); float dd = (l - 1.0) / max(length(k / max(l, 1e-3) / vec2(R.x, R.y * ho)), 1e-3);
    float opn = aa(dd, px) * smoothstep(0.02, 0.12, o_); vec2 e = g / R; float le = length(e);
    vec3 ec = mix(vec3(0.075, 0.035, 0.040), uFace[3].rgb, smoothstep(-0.05, 1.0, -e.y) * smoothstep(1.02, 0.62, le));
    if (uFace[3].w > 0.0) {
        // œil de chat : iris clair, grande pupille ovale, cerne sombre
        float pu = length(e / vec2(uFace[3].w, 0.80)); float ray = 0.5 + 0.5 * sin(atan(e.y, e.x) * 26.0); vec3 ir = uFace[3].rgb * (0.62 + 0.55 * smoothstep(0.75, -0.85, e.y) + 0.10 * ray * smoothstep(0.55, 0.9, le));
        ec = mix(vec3(0.050, 0.030, 0.040), ir, smoothstep(0.96, 1.10, pu)); ec = mix(ec, vec3(0.075, 0.035, 0.040), smoothstep(0.80, 0.93, le));
    }
    float hl = aa((length(e - vec2(-0.28 + gaze.x * 0.1, 0.38 + gaze.y * 0.1)) - 0.33) * R.x, px) + 0.85 * aa((length(e - vec2(0.34, -0.36)) - 0.15) * R.x, px);
    ec = mix(ec, vec3(1.0), clamp(hl, 0.0, 1.0));
    c = mix(c, deep, (1.0 - smoothstep(0.0, 0.030, dd)) * 0.30 * o_); c = mix(c, ec, opn); flat_ = max(flat_, opn * 0.80); gloss = mix(gloss, 0.7, opn); occ = mix(occ, 1.0, opn);
    n = normalize(n + (wu * k.x + wv * k.y) * opn * 0.5);
    // fermé : un trait courbe aux bouts ronds
    float sl = mix(0.68, -1.32, mood.y) * x * R.y / R.x * cl; float shut = length(vec2((g.y / R.y - mid) * R.y / sqrt(1.0 + sl * sl), max(abs(x) - 1.02, 0.0) * R.x)) - R.x * 0.15;
    c = mix(c, uInk, aa(shut, px) * (1.0 - smoothstep(0.04, 0.14, o_)));
    // ---- sourcils : deux petits boudins, hauts et ronds
    vec2 b = vec2(ux - sg * uFace[6].x, uy - uFace[6].y - 0.030 * mood.w); float an = sg * uFace[1].w; float ca = cos(an); float sa = sin(an);
    b = vec2(b.x * ca + b.y * sa, b.y * ca - b.x * sa); b.y += uFace[6].w * b.x * b.x; float m = clamp(b.x, -uFace[6].z, uFace[6].z); float w = uFace[2].z * (1.0 - 0.35 * m * m / (uFace[6].z * uFace[6].z));
    float bd = length(vec2(b.x - m, b.y)) - w; float ba = aa(bd, px); c = mix(c, deep, (1.0 - smoothstep(0.0, 0.018, bd)) * 0.25); c = mix(c, uBrowInk, ba);
    gloss *= 1.0 - ba; flat_ = max(flat_, ba * 0.35); n = normalize(n + (wu * (b.x - m) + wv * b.y) / w * 0.25 * ba);
}
"""

    /**
     * Pelage et plumage : la peau est redessinée une douzaine de fois, de plus en plus loin, et seuls les poils y restent (des grains
     * semés dans la pose de repos, qui s'affinent vers la pointe). vUV.y est la distance au bord d'une rayure ([Coat.mark]).
     */
    private const val COAT = """
uniform vec4 uCoat; uniform vec3 uMark; uniform vec3 uTrimA; uniform vec3 uTrimB; uniform float uRoot;
float g3(vec3 p) { p = fract(p * 0.1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
vec2 cloth(vec3 p) { vec3 q = p * 150.0; float a = sin(q.x + 0.6 * sin(q.y * 0.21)) * sin(q.y + 0.6 * sin(q.z * 0.23)); float b = sin(q.z + 1.3) * sin(q.y * 0.97 + 0.4); float f = smoothstep(1.6, 0.5, length(fwidth(p)) * 150.0); return vec2(0.5 + 0.28 * a * f + 0.22 * (g3(floor(p * 210.0)) - 0.5), 0.5 + 0.28 * b * f); }
// le poil sous ce point : distance à son axe (0 au centre), son hasard, de quel côté il penche
float tuft(out float rn, out vec3 off) {
    vec3 q = mat3(0.80, 0.36, -0.48, -0.60, 0.48, -0.64, 0.0, 0.80, 0.60) * vObj * uCoat.y; q += 0.42 * sin(q.yzx * 0.43 + 1.7) + 0.25 * sin(q.zxy * 1.07);
    vec3 i = floor(q); rn = g3(i); off = vec3(rn, fract(rn * 57.31), fract(rn * 113.7)) - 0.5; return length(fract(q) - 0.5 - off * 0.42) * 2.0;
}
vec3 coat(float rn) { return mix(vCol.rgb, uMark, smoothstep(-0.0045, 0.0045, vUV.y + (rn - 0.5) * 0.013 * smoothstep(0.0, 0.2, vFur)) * 0.94); }
vec4 hair(vec3 n, float occ) {
    if (vFur < 0.03) discard;
    float rn; vec3 off; float d = tuft(rn, off); float h = uCoat.z; float top = 0.55 + 0.45 * rn; float rad = 1.32 * sqrt(max(1.0 - h / top, 0.0));
    float px = min(length(dFdx(vObj)), length(dFdy(vObj))) * uCoat.y; float a = h < top ? smoothstep(rad, rad - 0.40 - min(px, 1.0) * 0.4, d) : 0.0; a = mix(a, (1.0 - h) * (1.0 - h * 0.4), smoothstep(0.9, 2.0, px)); a *= smoothstep(0.03, 0.10, vFur);
    if (a < 0.06) discard;
    vec3 c = coat(rn);
    if (vSkin > 1.5) { vec3 q = vec3(abs(vObj.x), vObj.yz); c = mix(c, vec3(1.0, 0.42, 0.50), (1.0 - smoothstep(0.15, 1.0, length(q - uFace[4].xyz) / uFace[4].w)) * uFace[2].w); }
    c *= mix(uRoot, 1.05, pow(h, 0.6)) * (1.0 + 0.09 * (rn - 0.5)); c *= c; n = normalize(n + off * 0.34 * smoothstep(0.05, 0.5, vFur));
    float sh = 1.0; if (vSh.x > 0.0 && vSh.x < 1.0 && vSh.y > 0.0 && vSh.y < 1.0 && vSh.z < 1.0) sh = texture(uShadow, vec3(vSh.xy, vSh.z - 0.0022));
    float ao = occ * mix(0.72, 1.0, h); vec3 v = normalize(uEye - vWp); float nv = max(dot(n, v), 0.0); float nl = dot(n, uKeyDir); float wrap = 0.12 + 0.35 * uMat.z;
    vec3 o = c * uKeyCol * max((nl + wrap) / (1.0 + wrap), 0.0) * mix(sh, 1.0, 0.10 * uMat.z) * (0.55 + 0.45 * ao) + c * mix(uGround, uSky, n.y * 0.5 + 0.5) * ao;
    // la pointe des poils accroche la lumière sur les bords
    o += mix(c, vec3(dot(c, vec3(0.3, 0.59, 0.11))), 0.25) * pow(1.0 - nv, 2.6) * h * (uSky * 0.8 + uKeyCol * 0.45 * sh * (nl * 0.5 + 0.5)) * ao;
    return vec4(sqrt(aces(fogged(o, vWp))), a);
}
"""

    const val LIT_FS = HEAD + LIGHT + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec4 vCol; in vec3 vSh; in vec3 vObj;
uniform vec4 uTint; uniform vec4 uMat; uniform float uKind;
#ifdef SKIN
in float vSkin; in float vFur; in vec3 vTx; in vec3 vTy; in vec3 vTz; uniform vec4 uSpot[14]; uniform vec3 uSpotA; uniform vec3 uSpotB;
#endif
out vec4 frag;
float h2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float n2(vec2 p) { vec2 i = floor(p); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h2(i), h2(i + vec2(1.0, 0.0)), f.x), mix(h2(i + vec2(0.0, 1.0)), h2(i + vec2(1.0, 1.0)), f.x), f.y); }
#ifdef SKIN
""" + FACE + COAT + """
#endif
#ifdef PLUSH
uniform float uPool;
float h3(vec3 p) { p = fract(p * 0.1031); p += dot(p, p.zyx + 31.32); return fract((p.x + p.y) * p.z); }
float n3(vec3 p) { vec3 i = floor(p); vec3 f = fract(p); f = f * f * (3.0 - 2.0 * f); vec2 e = vec2(1.0, 0.0);
    return mix(mix(mix(h3(i), h3(i + e.xyy), f.x), mix(h3(i + e.yxy), h3(i + e.xxy), f.x), f.y), mix(mix(h3(i + e.yyx), h3(i + e.xyx), f.x), mix(h3(i + e.yxx), h3(i + e.xxx), f.x), f.y), f.z); }
/**
 * Décor (genre 5) et tapis (genre 6), tout en matière mate : lumière principale et ciel, sans reflet. Seul le tapis reçoit
 * les ombres. La lumière tombe sur le rond et s'éteint vers les gradins ([uPool] : ce qu'il en reste au fond).
 */
vec3 stage(vec3 base, vec3 n, float occ) {
    float far = length(vWp.xz); float sh = 1.0;
    if (uKind > 5.5) {
        float px = length(fwidth(vWp.xz)); float fine = smoothstep(1.2, 0.35, px * 70.0);
        float a = n2(vWp.xz * vec2(70.0, 34.0)); float b = n2(vWp.xz * vec2(30.0, 74.0) + 9.0); float c = n2(vWp.xz * 5.0);
        base *= 1.0 + ((a + b - 1.0) * 0.26 * fine + (c - 0.5) * 0.14) * step(far, 2.62);
        n = normalize(n + vec3(a - 0.5, 0.0, b - 0.5) * 0.35 * fine);
        // deux coutures de gros fil, dans un sillon
        for (int k = 0; k < 2; k++) {
            float R = k == 0 ? 1.80 : 2.33; float N = k == 0 ? 72.0 : 92.0;
            float u = atan(vWp.x, vWp.z) * 0.1591549 * N; float along = (abs(fract(u) - 0.5) - 0.29) * 6.2832 * R / N; float d = length(vec2(max(along, 0.0), far - R));
            base *= 1.0 - 0.30 * smoothstep(0.050, 0.0, abs(far - R)); base = mix(base, vec3(0.93, 0.80, 0.62), clamp(0.5 - (d - 0.013) / max(px, 0.002), 0.0, 1.0));
        }
        if (far < 4.4) { sh = shadowAt(vSh); occ *= contact(vWp, n); }
    }
    float nl = dot(n, uKeyDir); float nv = max(dot(n, normalize(uEye - vWp)), 0.0);
    vec3 c = base * (uKeyCol * max((nl + 0.30) / 1.30, 0.0) * sh * (0.55 + 0.45 * occ) + mix(uGround, uSky, n.y * 0.5 + 0.5) * occ);
    c += base * uSky * 0.9 * pow(1.0 - nv, 3.0) * occ;
    c *= mix(uPool, 1.0, smoothstep(8.2, 3.0, far));
    for (int i = 0; i < 4; i++) {
        if (uSpotCol[i].r + uSpotCol[i].g + uSpotCol[i].b <= 0.0) continue;
        vec3 d = uSpotPos[i].xyz - vWp; d /= length(d);
        c += base * uSpotCol[i] * smoothstep(uSpotDir[i].w, mix(uSpotDir[i].w, 1.0, 0.55), dot(-d, uSpotDir[i].xyz)) * max((dot(n, d) + 0.25) / 1.25, 0.0) * (0.5 + 0.5 * occ);
    }
    return c;
}
#endif
void main() {
    float flat_ = 0.0; float occ = vCol.a;
    vec3 base = vCol.rgb * uTint.rgb; base *= base;
    float gloss = clamp(vUV.x * uMat.x, 0.0, 1.0); float alpha = uTint.a;
    vec3 n = normalize(vN); if (!gl_FrontFacing && uMat.w > 0.5) n = -n;
#ifdef SKIN
    if (uCoat.z > 0.0) { frag = hair(n, occ); return; }
#endif
#ifdef PLUSH
    if (uKind > 6.5) { frag = vec4(vCol.rgb, 0.0); return; }      // ciel : sa couleur telle quelle
    if (uKind > 4.5) { float g = vUV.y + uMat.y; frag = vec4(sqrt(aces(fogged(stage(base, n, occ) + base * g * 2.2, vWp))), clamp(g * 0.55, 0.0, 1.0)); return; }
    // poil ras : tout ce qui n'est pas verni (yeux, truffe, médaille) est en peluche
    float opx = length(fwidth(vObj)); float felt = smoothstep(0.76, 0.66, gloss) * step(vUV.y, 0.02);
    if (felt > 0.0) {
        float fine = smoothstep(1.3, 0.4, opx * 120.0); vec3 q = vObj * vec3(120.0, 46.0, 120.0);
        float a = n3(q); float b = n3(vObj * 30.0 + 7.0); float d = fine > 0.0 ? n3(q * 0.8 + 19.7) : 0.5;
        base *= 1.0 + felt * ((a - 0.5) * 0.50 * fine + (b - 0.5) * 0.20);
        n = normalize(n + vec3(a - 0.5, (d - 0.5) * 0.7, b - 0.5) * vec3(0.55, 0.55, 0.40) * felt * mix(0.35, 1.0, fine));
        gloss = mix(gloss, 0.02, felt);
    }
#endif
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
    else if (uCoat.x > 0.0) {
        vec3 c0 = vCol.rgb;
        if (vSkin > 0.5) { float rn; vec3 off; tuft(rn, off); c0 = coat(rn) * mix(1.0, uRoot, smoothstep(0.02, 0.30, vFur)) * (1.0 + 0.10 * (rn - 0.5) * smoothstep(0.1, 0.5, vFur)); n = normalize(n + off * 0.30 * smoothstep(0.1, 0.5, vFur)); if (vSkin > 1.5) face(c0, n, gloss, occ, flat_); }
        else {
            // vêtement : ses liserés et ses bandes ont un bord net (deux distances, comme les rayures du pelage)
            float w = max(length(fwidth(vObj)) * 0.7, 0.0008); c0 = mix(c0, uTrimB, smoothstep(-w, w, vSkin)); c0 = mix(c0, uTrimA, smoothstep(-w, w, vUV.y));
            if (gloss < 0.15) { vec2 g = cloth(vObj); c0 *= 0.93 + 0.14 * g.x; n = normalize(n + vec3(g.x - 0.5, g.y - 0.5, g.x - g.y) * 0.22); }
        }
        base = c0 * uTint.rgb; base *= base;
    }
    else if (vSkin > 0.5) {
        // peau : quelques grandes taches douces (dans la pose de repos, elles suivent donc le corps), grain très fin
        vec3 q = vec3(abs(vObj.x), vObj.yz); vec3 c0 = vCol.rgb;
        for (int i = 0; i < 14; i++) {
            float r = uSpot[i].w; if (r == 0.0) break;
            float a = abs(r); c0 = mix(c0, r > 0.0 ? uSpotA : uSpotB, (1.0 - smoothstep(a * 0.80, a, length(q - uSpot[i].xyz))) * 0.80);
        }
        vec2 g = q.zy * 95.0 + q.x * 60.0;
        n = normalize(n + (vec3(n2(g), n2(g + 17.0), n2(g + 41.0)) - 0.5) * 0.04);
        if (vSkin > 1.5) face(c0, n, gloss, occ, flat_);
        base = c0 * uTint.rgb; base *= base;
    }
#endif
    else if (uKind > 2.5 && uKind < 3.5) {
        // velours : les plis accrochent la lumière de côté
        float nv = abs(dot(n, normalize(uEye - vWp)));
        base *= 0.75 + 0.9 * pow(1.0 - nv, 2.0);
    }
    float glass = uKind > 3.5 && uKind < 4.5 ? 1.0 : 0.0;
    float sh = glass > 0.5 ? 1.0 : shadowAt(vSh);
    float shine;
    vec3 c = light(base, n, vWp, occ, gloss, uMat.z, sh, shine);
#ifdef PLUSH
    if (felt > 0.0) {
        // la pointe des poils accroche la lumière sur les bords ; de face, l'épaisseur l'avale un peu
        float nv = max(dot(normalize(vN), normalize(uEye - vWp)), 0.0); float up = dot(n, uKeyDir) * 0.5 + 0.5; float g = dot(base, vec3(0.3, 0.59, 0.11));
        c *= 1.0 - 0.10 * felt * nv; shine *= 1.0 - felt;
        c += mix(base, vec3(g), 0.20) * felt * pow(1.0 - nv, 2.2) * (uSky * 0.9 + uKeyCol * 0.60 * sh * up) * occ;
    }
#endif
    // yeux et bouche : presque sans ombre, pour rester lisibles
    c = mix(c, base * (uKeyCol * 0.45 + uSky * 0.60) + max(c - base * 2.0, 0.0) * 0.3, flat_); shine *= 1.0 - flat_;
    float em = vUV.y + uMat.y;
#ifdef SKIN
    if (uCoat.x > 0.0) em = 0.0;      // (le pelage y range ses rayures)
#endif
    c += vCol.rgb * vCol.rgb * uTint.rgb * uTint.rgb * em * 2.2;
    c = fogged(c, vWp);
    // verre : presque rien de face, un bord clair, des reflets francs
    if (glass > 0.5) { float nv = abs(dot(n, normalize(uEye - vWp))); alpha = clamp(uTint.a + 0.62 * pow(1.0 - nv, 2.6) + shine + 0.35 * smoothstep(0.62, 0.66, reflect(normalize(vWp - uEye), n).y) * smoothstep(0.92, 0.80, reflect(normalize(vWp - uEye), n).y) * step(0.0, n.x), 0.0, 0.95); }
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
