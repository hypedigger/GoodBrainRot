package com.goodbrainrot.app.ui.duel

// ===========================================================================
// « Soleil contre Lune » — les programmes OpenGL ES 3 : une prairie de feutrine au soleil, une clairière au clair de lune,
// et la ligne d'énergie où les deux ciels se touchent. Matières mates (grain, bords duveteux), une lumière principale,
// des ombres douces ; les lampes de la nuit sont de vraies petites lumières.
// ===========================================================================
internal object DuelShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\n"

    /** aUV.x : souplesse (herbe, feuillages) ou vernis (personnages) ; aUV.y : lumière propre ; aCol.a : ombre de contact peinte. */
    private const val VERT = """
layout(location = 0) in vec3 aPos; layout(location = 1) in vec3 aNrm; layout(location = 2) in vec2 aUV; layout(location = 3) in vec4 aCol;
uniform mat4 uVP; uniform mat4 uModel; uniform float uTime; uniform vec2 uGust; uniform float uSway;
vec3 place() {
    vec3 p = (uModel * vec4(aPos, 1.0)).xyz; float s = aUV.x * uSway;
    // la brise, et le souffle d'une vague qui traverse la prairie du fond vers le joueur
    p.x += s * (sin(uTime * 1.25 + p.x * 0.9 + p.z * 0.7) * 0.055 + sin(uTime * 3.1 + p.z * 2.1 + p.x * 2.3) * 0.016);
    float g = uGust.x * exp(-(p.z - uGust.y) * (p.z - uGust.y) * 0.10); p.z += s * g * 0.55; p.y -= s * abs(g) * 0.16;
    return p;
}
"""
    const val DEPTH_VS = HEAD + VERT + "void main() { gl_Position = uVP * vec4(place(), 1.0); }\n"
    const val DEPTH_FS = HEAD + "void main() {}\n"

    const val WORLD_VS = HEAD + VERT + """
uniform mat4 uShadowVP;
out vec3 vWp; out vec3 vN; out vec2 vM; out vec4 vCol; out vec3 vSh; out vec3 vObj;
void main() {
    vec3 p = place(); vWp = p; vN = mat3(uModel) * aNrm; vM = aUV; vCol = aCol; vObj = aPos;
    vec4 s = uShadowVP * vec4(p + normalize(vN) * 0.05, 1.0); vSh = s.xyz * 0.5 + 0.5;
    gl_Position = uVP * vec4(p, 1.0);
}
"""
    const val WORLD_FS = HEAD + """
in vec3 vWp; in vec3 vN; in vec2 vM; in vec4 vCol; in vec3 vSh; in vec3 vObj; out vec4 frag;
uniform vec3 uEye; uniform vec3 uKeyDir; uniform vec3 uKeyCol; uniform vec3 uSky; uniform vec3 uGround; uniform vec3 uFog; uniform vec2 uFogK; uniform float uExpo;
uniform highp sampler2DShadow uShadow; uniform float uShadowPx; uniform sampler2D uNoise;
uniform vec4 uLampPos[4]; uniform vec3 uLampCol[4]; uniform float uActor; uniform vec4 uTint; uniform float uTime;
vec3 aces(vec3 c) { c *= uExpo; return clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0); }
float shade(vec3 s) {
    if (s.x < 0.0 || s.x > 1.0 || s.y < 0.0 || s.y > 1.0 || s.z > 1.0) return 1.0;
    float k = 0.0;
    for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) k += texture(uShadow, vec3(s.xy + vec2(float(i), float(j)) * uShadowPx * 1.8, s.z - 0.0016));
    return k / 9.0;
}
void main() {
    vec3 base = vCol.rgb * uTint.rgb; base *= base; float ao = vCol.a; float gloss = uActor * vM.x;
    vec3 n = normalize(vN); vec3 v = uActor > 0.5 ? vec3(0.0, 0.0, 1.0) : normalize(uEye - vWp);
    // feutrine : fibres fines, nuages de teinte plus larges ; le grain suit l'objet, jamais l'écran
    vec3 q = uActor > 0.5 ? vObj * 1.15 : vWp; vec3 w = abs(n); vec2 uv = w.y > 0.6 ? q.xz : (w.x > w.z ? q.zy : q.xy);
    vec4 a = texture(uNoise, uv * vec2(0.55, 0.42)); vec4 b = texture(uNoise, uv * 0.085 + 0.37); float felt = 1.0 - gloss;
    base *= 1.0 + felt * ((a.r - 0.5) * 0.52 + (b.g - 0.5) * 0.30);
    n = normalize(n + (vec3(a.g, a.b, a.a) - 0.5) * 0.42 * felt);
    float nl = dot(n, uKeyDir); float nv = max(dot(n, v), 0.0); float sh = uActor > 0.5 ? 1.0 : shade(vSh);
    vec3 c = base * uKeyCol * max((nl + 0.28) / 1.28, 0.0) * sh * (0.6 + 0.4 * ao) + base * mix(uGround, uSky, n.y * 0.5 + 0.5) * ao;
    for (int i = 0; i < 4; i++) {
        if (uLampPos[i].w <= 0.0) continue;
        vec3 d = uLampPos[i].xyz - vWp; float l = length(d); c += base * uLampCol[i] * max((dot(n, d / l) + 0.45) / 1.45, 0.0) / (1.0 + l * l * uLampPos[i].w);
    }
    // duvet : le bord des formes accroche le ciel et le soleil
    c += mix(base, vec3(dot(base, vec3(0.33))), 0.2) * felt * pow(1.0 - nv, 2.4) * (uSky * 0.95 + uKeyCol * 0.55 * sh * (nl * 0.5 + 0.5)) * ao;
    if (gloss > 0.0) { vec3 h = normalize(uKeyDir + v); c += uKeyCol * pow(max(dot(n, h), 0.0), 60.0) * gloss * 0.55; }
    c += vCol.rgb * vCol.rgb * vM.y * (uActor > 0.5 ? 1.0 : 2.4 + 0.25 * sin(uTime * 2.3 + vWp.x * 3.0));
    if (uActor < 0.5) { float f = 1.0 - exp(-max(distance(vWp, uEye) - uFogK.y, 0.0) * uFogK.x); c = mix(c, uFog, clamp(f, 0.0, 0.88)); }
    frag = vec4(sqrt(aces(c)) * uTint.a, uTint.a);
}
"""

    const val QUAD_VS = HEAD + "layout(location = 0) in vec2 aPos; out vec2 vUV;\nvoid main() { vUV = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }\n"

    /** Le ciel d'un côté (uNight 0 ou 1), peint : dégradé, nuages lointains au pastel, étoiles. vUV.y = 0 chez le joueur. */
    const val SKY_FS = HEAD + """
in vec2 vUV; out vec4 frag; uniform float uNight; uniform float uTime; uniform float uAspect; uniform sampler2D uNoise;
float h2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
void main() {
    float y = clamp((vUV.y - 0.46) / 0.54, 0.0, 1.0); vec2 p = vec2((vUV.x - 0.5) * uAspect, vUV.y);
    vec3 day = mix(mix(vec3(1.0, 0.86, 0.66), vec3(0.74, 0.88, 0.93), smoothstep(0.0, 0.42, y)), vec3(0.42, 0.72, 0.92), smoothstep(0.30, 1.0, y));
    vec3 nig = mix(mix(vec3(0.52, 0.42, 0.68), vec3(0.24, 0.27, 0.56), smoothstep(0.0, 0.40, y)), vec3(0.09, 0.12, 0.34), smoothstep(0.25, 1.0, y));
    float a = texture(uNoise, p * vec2(0.055, 0.15) + vec2(uTime * 0.0012, 0.0)).g; float b = texture(uNoise, p * vec2(0.16, 0.42) - vec2(uTime * 0.0022, 0.3)).g; float c = texture(uNoise, p * vec2(1.6, 4.5)).r;
    float cl = smoothstep(0.50, 0.74, a * 0.66 + b * 0.34 + (c - 0.5) * 0.05) * smoothstep(0.0, 0.22, y);
    day = mix(day, vec3(1.0, 0.97, 0.91), cl * 0.72); nig = mix(nig, vec3(0.40, 0.38, 0.68), cl * 0.42);
    // étoiles : trois tailles, elles clignotent chacune à son heure
    float st = 0.0;
    for (int k = 0; k < 3; k++) {
        float g = 15.0 + 13.0 * float(k); vec2 q = p * g; vec2 i = floor(q); float r = h2(i + float(k) * 7.7); vec2 o = vec2(h2(i + 3.1), h2(i + 9.4)) * 0.6 + 0.2;
        if (r > 0.80) st += smoothstep(0.13 - 0.02 * float(k), 0.0, length(fract(q) - o)) * (0.55 + 0.45 * sin(uTime * (0.8 + 2.0 * r) + r * 90.0)) * (1.0 - 0.22 * float(k));
    }
    nig += vec3(1.0, 0.95, 0.82) * st * smoothstep(0.10, 0.45, y) * (1.0 - cl);
    vec3 col = mix(day, nig, uNight);
    frag = vec4(col + (h2(gl_FragCoord.xy) - 0.5) / 160.0, 1.0);
}
"""

    /**
     * Assemblage : le monde du soleil en bas, celui de la lune en haut (retourné), séparés par la ligne d'énergie. Une vague
     * part du personnage gagnant, passe la ligne, déforme et éclaire l'autre camp.
     */
    const val MIX_VS = HEAD + "layout(location = 0) in vec2 aPos; uniform vec4 uTurn; out vec2 vC;\nvoid main() { vec2 c = vec2(uTurn.x * aPos.x + uTurn.y * aPos.y, uTurn.z * aPos.x + uTurn.w * aPos.y); vC = vec2(c.x * 0.5 + 0.5, 0.5 - c.y * 0.5); gl_Position = vec4(aPos, 0.0, 1.0); }\n"
    const val MIX_FS = HEAD + """
in vec2 vC; out vec4 frag;
uniform sampler2D uSun; uniform sampler2D uMoon; uniform sampler2D uNoise; uniform vec2 uSize; uniform float uDp; uniform float uSpan; uniform float uTime;
uniform float uFront; uniform float uPower; uniform vec4 uWave; uniform vec4 uHit; uniform vec2 uShakeS; uniform vec2 uShakeM; uniform float uSoft; uniform float uGold;
vec3 blurred(sampler2D t, vec2 uv, float l) {
    if (l < 0.05) return textureLod(t, uv, 0.0).rgb;
    vec2 o = exp2(l) * 0.75 / vec2(textureSize(t, 0)); vec3 c = textureLod(t, uv, l).rgb * 0.28;
    c += (textureLod(t, uv + vec2(o.x, o.y), l).rgb + textureLod(t, uv + vec2(-o.x, o.y), l).rgb + textureLod(t, uv + vec2(o.x, -o.y), l).rgb + textureLod(t, uv - o, l).rgb) * 0.18;
    return c;
}
void main() {
    vec2 px = vC * uSize / uDp; float H = uSize.y / uDp; vec2 c = vC;
    // ---- la vague : un anneau (centre uWave.xy, rayon uWave.z en dp, force uWave.w) ; uHit = couleur, et côté touché (+1 en haut)
    vec2 d = px - uWave.xy; float r = length(d); float e = (r - uWave.z) / 34.0; float ring = uWave.w * exp(-e * e); float ahead = uWave.w * exp(-(e - 1.0) * (e - 1.0) * 1.6);
    vec2 dir = d / max(r, 1.0); c -= dir * (ring * 15.0 - ahead * 5.0) * uDp / uSize;
    // ---- la frontière ondule ; plus il y a d'énergie, plus elle s'agite
    float x = c.x * uSize.x / uDp;
    float n1 = texture(uNoise, vec2(x * 0.0023 + uTime * 0.021, uTime * 0.013)).g - 0.5; float n2 = texture(uNoise, vec2(x * 0.0091 - uTime * 0.055, uTime * 0.037)).g - 0.5;
    float line = uFront * H + n1 * (26.0 + 30.0 * uPower) + n2 * (8.0 + 26.0 * uPower); float s = c.y * H - line;
    vec2 us = c + uShakeS; vec2 um = c + uShakeM; float vs = (1.0 - us.y) / uSpan; float vm = um.y / uSpan;
    // ---- mise au point : l'avant-plan est flou, et tout le décor un peu pendant qu'on joue
    vec3 sun = blurred(uSun, vec2(us.x, vs), 2.3 * smoothstep(0.26, 0.0, vs) + 1.15 * uSoft); vec3 moon = blurred(uMoon, vec2(1.0 - um.x, vm), 2.3 * smoothstep(0.26, 0.0, vm) + 1.15 * uSoft);
    vec3 col = mix(moon, sun, smoothstep(-0.8, 0.8, s));
    // ---- la ligne : un coeur blanc, une lueur chaude d'un côté, froide de l'autre, trois filaments vivants
    vec3 warm = mix(vec3(1.0, 0.62, 0.20), vec3(1.0, 0.80, 0.25), uGold); vec3 cold = mix(vec3(0.34, 0.66, 1.0), vec3(1.0, 0.80, 0.25), uGold);
    float a = abs(s); vec3 tint = mix(cold, warm, smoothstep(-9.0, 9.0, s)); float pulse = 0.9 + 0.1 * sin(uTime * 2.1);
    col += tint * (0.50 * exp(-a / 7.0) + (0.20 + 0.20 * uPower) * exp(-a / 26.0)) * pulse;
    for (int k = 0; k < 3; k++) {
        float f = float(k); float m = texture(uNoise, vec2(x * (0.0022 + 0.0013 * f) + uTime * (0.05 - 0.04 * f), f * 0.31 + uTime * 0.045)).g - 0.5; float env = 0.45 + 1.1 * texture(uNoise, vec2(x * 0.0013 - uTime * 0.03, f * 0.17)).g;
        float g = abs(s - m * (34.0 + 60.0 * uPower) * env); col += mix(tint, vec3(1.0), 0.45) * exp(-g * g / (1.0 + 1.6 * uPower)) * (0.32 + 0.30 * uPower);
    }
    col = mix(col, vec3(1.0, 0.985, 0.95), exp(-a * a / (4.0 + 5.0 * uPower)));
    // ---- l'anneau : un front de lumière mate, plus vif chez celui qui le reçoit
    float there = smoothstep(-12.0, 12.0, -s * uHit.w); col = mix(col, uHit.rgb, clamp(ring * (0.18 + 0.40 * there), 0.0, 0.75)); col += uHit.rgb * ahead * 0.10 * there;
    // ---- chaque joueur a son bord un peu plus sombre : l'oeil va vers le milieu
    float edge = min(vC.y, 1.0 - vC.y); col *= 1.0 - 0.20 * smoothstep(0.13, 0.0, edge); vec2 q = vC - 0.5; col *= 1.0 - 0.13 * smoothstep(0.32, 0.56, abs(q.x));
    float l = dot(col, vec3(0.3, 0.59, 0.11)); col = mix(vec3(l), col, 1.04);
    col += (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 128.0;
    frag = vec4(col, 1.0);
}
"""

    const val COPY_FS = HEAD + "in vec2 vUV; out vec4 frag; uniform sampler2D uImage;\nvoid main() { frag = vec4(texture(uImage, vUV).rgb, 1.0); }\n"

    /** Ce qui vole devant tout : 0 lueur, 1 étincelle, 2 papier de feutrine, 3 bulle de savon teintée, 4 goutte de bulle, 5 ombre douce. */
    const val FX_VS = HEAD + """
layout(location = 0) in vec2 aPos; layout(location = 1) in vec2 aUV; layout(location = 2) in vec4 aCol; layout(location = 3) in vec2 aK;
uniform mat4 uC; out vec2 vQ; out vec4 vCol; flat out vec2 vK;
void main() { vQ = aUV; vCol = aCol; vK = aK; gl_Position = uC * vec4(aPos, 0.0, 1.0); }
"""
    const val FX_FS = HEAD + """
in vec2 vQ; in vec4 vCol; flat in vec2 vK; out vec4 frag; uniform float uTime; uniform sampler2D uNoise;
void main() {
    float r = length(vQ);
    if (vK.x < 0.5) { float g = exp(-r * r * 4.5) * smoothstep(1.0, 0.65, r) * vCol.a; frag = vec4(vCol.rgb * g, 0.0); }
    else if (vK.x < 1.5) { float s = max(0.0, 1.0 - r) * (exp(-abs(vQ.x * vQ.y) * 70.0) + exp(-r * 8.0)) * vCol.a; frag = vec4(vCol.rgb * s, 0.0); }
    else if (vK.x < 2.5) {
        float a = smoothstep(0.98, 0.90, max(abs(vQ.x), abs(vQ.y))) * vCol.a; float g = texture(uNoise, vQ * 0.11 + vK.y).r; frag = vec4(vCol.rgb * (0.86 + 0.28 * g) * a, a);
    } else if (vK.x < 3.5) {
        float px = fwidth(r); float in_ = 1.0 - smoothstep(1.0 - 1.5 * px, 1.0, r); if (in_ <= 0.0) discard;
        float z = sqrt(max(0.0, 1.0 - r * r)); vec3 n = vec3(vQ, z); float fr = pow(1.0 - z, 1.6);
        // la couleur est dans l'épaisseur : un coeur bien lisible, un bord profond, des irisations qui tournent lentement
        float sw = texture(uNoise, vQ * 0.09 + vec2(uTime * 0.012 + vK.y, vK.y * 3.0)).g; vec3 iri = 0.5 + 0.5 * cos(6.2832 * (vec3(0.0, 0.33, 0.67) + sw * 1.6 + r * 0.9));
        vec3 b = vCol.rgb; vec3 c = mix(b * 1.10, b * 0.80, smoothstep(0.40, 1.0, r)); c = mix(c, iri, 0.20 * fr + 0.05);
        vec3 L = normalize(vec3(-0.45, 0.62, 0.64)); float dif = max(dot(n, L), 0.0); c *= 0.80 + 0.30 * dif;
        // reflet d'une fenêtre, et la lumière qui ressort en bas
        vec2 w = vQ - vec2(-0.40, 0.46); w = vec2(w.x * 0.86 + w.y * 0.5, w.y * 0.86 - w.x * 0.5); w.y += w.x * w.x * 0.9; float win = smoothstep(0.075, -0.02, max(abs(w.x) - 0.17, abs(w.y) - 0.075)); c = mix(c, vec3(1.0), win * 0.58);
        float bot = smoothstep(0.55, 0.95, dot(normalize(vQ + 1e-4), normalize(vec2(0.45, -0.75)))) * smoothstep(0.55, 0.86, r) * (1.0 - smoothstep(0.90, 0.99, r)); c += (b * 0.4 + 0.6) * bot * 0.42;
        float rim = smoothstep(0.90, 0.975, r); c = mix(c, mix(b, vec3(1.0), 0.72), rim * 0.70);
        float al = in_ * vCol.a * mix(0.90, 0.97, max(fr, max(win, rim))); frag = vec4(c * al, al);
    } else if (vK.x < 4.5) {
        float a = (1.0 - smoothstep(0.80, 0.96, r)) * vCol.a; vec3 c = mix(vCol.rgb, vec3(1.0), 0.75 * smoothstep(0.42, 0.10, length(vQ - vec2(-0.25, 0.3)))); frag = vec4(c * a, a);
    } else { float a = exp(-r * r * 3.2) * smoothstep(1.0, 0.7, r) * vCol.a; frag = vec4(vCol.rgb * a, a); }
}
"""
}
