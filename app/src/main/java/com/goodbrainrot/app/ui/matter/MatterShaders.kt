package com.goodbrainrot.app.ui.matter

// ===========================================================================
// Les shaders de la boîte à matières (OpenGL ES 3.0). La grille arrive en textures :
//   uH : sol, neige, profondeur d'eau (négative hors de l'eau : la rive tombe entre deux colonnes), glace
//   uL : épaisseur de lave (signée de même), chaleur de la lave, vitesse de l'eau x, z
//   uC : couleur du sable, mouillé   uD : pigments de l'eau, écume
//   uS : lumière reçue, creux, verre, roche   uM : chaleur, grains qui bougent, neige sur glace, roche encore rouge
//   uN : bruit répété (grain, nuages doux, caustiques, éclats)
// ===========================================================================
internal object MatterShaders {
    private const val HEAD = """#version 300 es
precision highp float; precision highp sampler2D;
"""
    private const val COMMON = """
uniform vec3 uEye; uniform vec3 uSun; uniform vec3 uSunR; uniform vec3 uSunU; uniform float uT;
uniform vec4 uFire[4];
const float EXPO = 0.50;
// couleur de l'écran, et retour à la lumière (l'eau relit ce qui est déjà dessiné)
vec3 tone(vec3 c) { c *= EXPO; c = (c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14); return sqrt(clamp(c, 0.0, 1.0)); }
vec3 back(vec3 s) { vec3 y = min(s * s, 0.985); vec3 b = 0.59 * y - 0.03; vec3 a = 2.43 * y - 2.51; return (-b - sqrt(max(b * b - 0.56 * a * y, 0.0))) / (2.0 * a) / EXPO; }
const vec3 SUNC = vec3(1.62, 1.42, 1.18);
const vec3 SKYC = vec3(0.50, 0.47, 0.66);
const vec3 GNDC = vec3(0.34, 0.24, 0.28);
// la pièce, telle qu'elle se reflète : mauve et rose, avec une fenêtre à quatre carreaux du côté de la lumière
vec3 room(vec3 r) {
    vec3 c = mix(vec3(0.30, 0.22, 0.36), vec3(0.78, 0.66, 0.82), smoothstep(-0.15, 0.95, r.y));
    float f = dot(r, uSun); float a = dot(r, uSunR); float b = dot(r, uSunU);
    vec2 q = abs(vec2(a, b)) - vec2(0.27, 0.22);
    float w = (1.0 - smoothstep(-0.02, 0.02, max(q.x, q.y))) * step(0.0, f);
    w *= smoothstep(0.012, 0.028, abs(a)) * smoothstep(0.012, 0.028, abs(b));
    return c + vec3(2.6, 2.45, 2.2) * w + vec3(0.5, 0.35, 0.3) * pow(max(f, 0.0), 6.0);
}
vec3 fires(vec3 p, vec3 n) {
    vec3 c = vec3(0.0);
    for (int i = 0; i < 4; i++) { vec3 d = uFire[i].xyz - p; float q = dot(d, d); c += uFire[i].w * (0.35 + 0.65 * max(dot(n, d) / sqrt(q + 0.001), 0.0)) / (1.0 + 16.0 * q); }
    return c * vec3(2.6, 1.05, 0.28);
}
"""
    private const val GRID = """
uniform sampler2D uH; uniform sampler2D uL; uniform sampler2D uC; uniform sampler2D uD; uniform sampler2D uS; uniform sampler2D uM; uniform sampler2D uN;
uniform vec2 uTx; uniform float uDx;
"""

    // ------------------------------------------------------------------ sol : sable, roche, verre, lave, neige
    const val GROUND_VS = HEAD + GRID + """
layout(location = 0) in vec2 aT; uniform mat4 uVP; out vec3 vP; out vec2 vT;
void main() {
    vec4 h = textureLod(uH, aT, 0.0); float l = textureLod(uL, aT, 0.0).r;
    vT = aT; vP = vec3(aT.x * 3.0, h.r + max(l, 0.0) + (h.b < 0.0 ? h.g : 0.0), aT.y * 4.0);
    gl_Position = uVP * vec4(vP, 1.0);
}
"""
    const val GROUND_FS = HEAD + COMMON + GRID + """
in vec3 vP; in vec2 vT; out vec4 o; uniform float uSwirl;
float solid(vec2 t) { vec4 h = texture(uH, t); float l = texture(uL, t).r; return h.r + max(l, 0.0) + h.g * smoothstep(0.004, -0.004, h.b); }
void main() {
    vec2 t = vT;
    vec4 H = texture(uH, t); vec4 L = texture(uL, t); vec4 S = texture(uS, t); vec4 M = texture(uM, t);
    vec2 cu = t;
    if (uSwirl > 0.0) { vec2 q = vP.xz - vec2(1.5, 2.0); float a = uSwirl * exp(-dot(q, q) * 0.55); q = mat2(cos(a), -sin(a), sin(a), cos(a)) * q; cu = (q + vec2(1.5, 2.0)) / vec2(3.0, 4.0); }
    // au bord d'une couleur, les grains se mêlent
    cu += (vec2(texture(uN, vP.xz * 1.35).a, texture(uN, vP.zx * 1.35 + 0.3).a) - 0.5) * uTx * 2.4;
    vec4 C = texture(uC, cu);
    vec3 n = normalize(vec3(solid(t - vec2(uTx.x, 0.0)) - solid(t + vec2(uTx.x, 0.0)), 2.0 * uDx, solid(t - vec2(0.0, uTx.y)) - solid(t + vec2(0.0, uTx.y))));
    vec3 v = normalize(uEye - vP); float snow = smoothstep(0.0, 0.014, H.g) * smoothstep(0.004, -0.004, H.b);
    float lava = smoothstep(0.0, 0.012, L.r); float T = (M.r * 255.0 - 128.0) / 80.0; float wet = C.a; float stir = M.g; float deep = max(H.b, 0.0);

    // --- sable : des grains de plusieurs tailles, chacun un peu à sa couleur
    vec2 gu = vP.xz * 0.62; if (stir > 0.02) gu += vec2(sin(uT * 23.0), cos(uT * 19.0)) * 0.004 * stir;
    vec4 N = texture(uN, gu); vec4 N2 = texture(uN, gu * 2.17 + 0.37);
    float gx = texture(uN, gu + vec2(0.0035, 0.0)).r - N.r; float gz = texture(uN, gu + vec2(0.0, 0.0035)).r - N.r;
    vec3 sand = C.rgb * C.rgb;
    float g = N.r * 0.65 + N2.r * 0.35;
    sand *= mix(0.60, 1.42, g); sand = mix(sand, sand * vec3(1.12, 0.94, 0.86), N2.a * 0.7);
    sand = mix(sand, vec3(1.0, 0.95, 0.88), smoothstep(0.90, 0.97, N.a) * 0.42 * (1.0 - wet * 0.6));
    sand *= mix(1.0, 0.50, wet * (1.0 - 0.35 * smoothstep(0.0, 0.05, deep)));
    vec3 nd = normalize(n + vec3(-gx, 0.0, -gz) * (1.5 - 0.8 * wet) * (1.0 - snow) * (1.0 - lava));
    vec3 alb = sand; float gloss = 0.05 + 0.40 * wet; float rough = mix(12.0, 70.0, wet); vec3 emis = vec3(0.0);
    float under = 1.0 - smoothstep(0.002, 0.014, H.r); alb = mix(alb, vec3(0.62, 0.55, 0.72), under);

    // --- croûte de lave froide, encore rouge dans ses fentes
    float fb = texture(uN, vP.xz * 0.35).g; float fb2 = texture(uN, vP.xz * 1.3 + 0.2).g;
    if (S.a > 0.01) {
        float cr = texture(uN, vP.xz * 0.85 + fb * 0.25).b;
        vec3 rk = mix(vec3(0.050, 0.042, 0.066), vec3(0.17, 0.14, 0.20), fb2) * (0.65 + 0.7 * N.r);
        alb = mix(alb, rk, S.a); gloss = mix(gloss, 0.30, S.a); rough = mix(rough, 22.0, S.a);
        nd = normalize(nd + vec3(texture(uN, vP.xz * 1.3 + vec2(0.215, 0.2)).g - fb2, 0.0, texture(uN, vP.xz * 1.3 + vec2(0.2, 0.215)).g - fb2) * 3.5 * S.a);
        emis += vec3(3.2, 0.62, 0.07) * smoothstep(0.35, 0.9, cr) * M.a * S.a;
    }
    // --- verre : lisse, vert d'eau, la fenêtre s'y reflète
    if (S.b > 0.01) {
        float w = smoothstep(0.15, 0.7, S.b); vec3 rn = normalize(n + vec3(fb2 - 0.5, 0.0, fb - 0.5) * 0.22);
        float fr = 0.07 + 0.75 * pow(1.0 - max(dot(rn, v), 0.0), 3.0);
        vec3 gl = mix(vec3(0.10, 0.52, 0.47), vec3(0.45, 0.95, 0.84), 0.35 + 0.65 * texture(uN, vP.xz * 0.9 + rn.xz * 0.4).g);
        float sheen = fract((vP.x * 0.8 - vP.z * 0.5) * 1.5 + (fb - 0.5) * 0.9 + dot(v.xz, vec2(0.4))); sheen = smoothstep(0.42, 0.47, sheen) * smoothstep(0.62, 0.56, sheen) + 0.6 * smoothstep(0.70, 0.73, sheen) * smoothstep(0.80, 0.77, sheen);
        alb = mix(alb, gl * 0.75, w); emis += (room(reflect(-v, rn)) * (fr + 0.12) + gl * 0.45 * S.r + vec3(0.75, 0.95, 0.92) * sheen * 0.75) * w; gloss = mix(gloss, 1.2, w); rough = mix(rough, 160.0, w); nd = normalize(mix(nd, rn, w));
    }
    // --- givre et neige
    float frost = smoothstep(0.10, 0.55, -T) * (1.0 - lava);
    alb = mix(alb, vec3(0.80, 0.90, 1.0), frost * (0.30 + 0.55 * smoothstep(0.35, 0.65, texture(uN, vP.xz * 1.9).b + 0.3 * N.r)));
    if (snow > 0.0) { alb = mix(alb, vec3(0.90, 0.94, 1.0) * (0.93 + 0.09 * N2.r), snow); gloss = mix(gloss, 0.10, snow); nd = normalize(mix(nd, normalize(n + vec3(-gx, 0.0, -gz) * 0.45), snow)); }

    // --- lumière
    float sh = S.r; float ao = S.g;
    float dl = dot(nd, uSun); float dif = max((dl + 0.18) / 1.18, 0.0) * mix(sh, 1.0, 0.04);
    vec3 hemi = mix(GNDC, SKYC, nd.y * 0.5 + 0.5) * ao;
    vec3 h = normalize(uSun + v);
    float sp = pow(max(dot(nd, h), 0.0), rough) * gloss * sh;
    // éclats : quelques grains renvoient la lumière selon l'angle
    vec3 fn = normalize(nd + (vec3(N.a, N2.r, N2.a) - 0.5) * 1.5);
    float gl = pow(max(dot(fn, h), 0.0), 60.0) * step(0.72, N2.a) * sh * (1.0 - lava) * (0.7 + 1.6 * snow + stir);
    vec3 c = alb * (SUNC * dif + hemi + fires(vP, nd)) + SUNC * (sp + gl * 1.1);
    // la lumière traverse un peu les grains : les ombres gardent la couleur du sable
    c += alb * alb * vec3(0.55, 0.42, 0.40) * (1.0 - 0.5 * dif) * ao * (1.0 - snow);
    c += alb * snow * vec3(0.05, 0.10, 0.22) * (1.0 - dif);
    c += emis;
    // grand feu : le sable rougeoie avant de fondre
    c += (C.rgb * 0.5 + 0.2) * vec3(1.5, 0.26, 0.03) * smoothstep(0.72, 1.25, T) * (1.0 - lava) * (0.6 + 0.5 * g);
    // --- caustiques au fond de l'eau
    if (deep > 0.002) {
        vec2 q = vP.xz * 0.21 + vP.y * 0.08; q += (texture(uN, q * 0.8 + uT * 0.01).g - 0.5) * 0.05; float k = min(texture(uN, q + vec2(uT * 0.021, uT * 0.013)).b, texture(uN, q * 1.27 - vec2(uT * 0.017, -uT * 0.019)).b);
        c += alb * vec3(1.0, 1.15, 1.1) * pow(k, 2.2) * 3.0 * smoothstep(0.0, 0.10, deep) * (0.35 + 0.65 * sh);
    }
    // --- lave : une peau sombre qui se déchire sur le feu
    if (lava > 0.0) {
        float q = clamp(L.g, 0.0, 1.0); vec2 lu = vP.xz * 0.55 + vec2(uT * 0.006, -uT * 0.004);
        float a = texture(uN, lu + texture(uN, lu * 0.7 + uT * 0.004).g * 0.22).g; float skin = smoothstep(0.38, 0.62, a + (1.03 - q) * 0.75); float vein = texture(uN, lu * 1.6 + a * 0.25).b;
        skin *= 1.0 - 0.8 * smoothstep(0.45, 0.85, vein) * q;
        vec3 hotc = mix(vec3(1.9, 0.12, 0.02), vec3(3.3, 0.42, 0.03), smoothstep(0.25, 0.95, q * 0.75 + 0.45 * (0.6 - a)));
        vec3 lc = mix(hotc * (0.35 + 0.75 * q), vec3(0.075, 0.045, 0.055) * (SUNC * dif + hemi) + vec3(0.30, 0.03, 0.0) * q, skin);
        lc += SUNC * pow(max(dot(normalize(n + vec3(a - 0.5, 0.0, vein - 0.4) * 0.4), h), 0.0), 70.0) * 0.8 * sh;
        c = mix(c, lc, lava);
    }
    o = vec4(tone(c), 1.0);
}
"""

    // ------------------------------------------------------------------ eau et glace
    const val WATER_VS = HEAD + GRID + """
layout(location = 0) in vec2 aT; uniform mat4 uVP; out vec3 vP; out vec2 vT; out vec4 vQ;
void main() {
    vec4 h = textureLod(uH, aT, 0.0); float l = max(textureLod(uL, aT, 0.0).r, 0.0);
    vT = aT; vP = vec3(aT.x * 3.0, h.r + l + max(h.b, -0.03) + h.a + textureLod(uM, aT, 0.0).b * 0.4, aT.y * 4.0);
    gl_Position = uVP * vec4(vP, 1.0); vQ = gl_Position;
}
"""
    /** Couleur que l'eau retire à la lumière : la sienne, puis celle des pigments. */
    private const val INK = """
uniform sampler2D uScene; uniform vec2 uRes;
vec3 soak(vec3 pig, float d) {
    vec3 a = pig / max(vec3(0.004), 1.0 - pig) * 1.25;
    return exp(-vec3(11.0, 1.5, 1.1) * d - vec3(a.x + 0.05 * a.y, 0.22 * a.x + a.y + 0.06 * a.z, 0.02 * a.x + 0.30 * a.y + a.z));
}
"""
    const val WATER_FS = HEAD + COMMON + GRID + INK + """
uniform vec3 uRight;
in vec3 vP; in vec2 vT; in vec4 vQ; out vec4 o;
// pente d'une petite houle : six ondes qui se croisent
vec2 waves(vec2 p) {
    vec2 g = vec2(0.0); vec2 d = vec2(1.0, 0.0); float f = 5.0; float a = 1.0;
    p += 0.10 * sin(p.yx * 4.1 + uT * 0.3);
    for (int i = 0; i < 6; i++) { g += d * a * cos(dot(p, d) * f + uT * (0.9 + 0.28 * f * 0.4) + f * 1.7); d = mat2(-0.74, 0.67, -0.67, -0.74) * d; f *= 1.37; a *= 0.80; }
    return g * 0.05;
}
float top(vec2 t) { vec4 h = texture(uH, t); return h.r + max(texture(uL, t).r, 0.0) + max(h.b, -0.03) + h.a + texture(uM, t).b * 0.4; }
void main() {
    vec4 H = texture(uH, vT); float d = H.b; float ice = smoothstep(0.0015, 0.016, H.a);
    float edge = max(smoothstep(0.0, 0.0045, d), ice); if (edge <= 0.003) discard;
    vec4 L = texture(uL, vT); vec4 D = texture(uD, vT); vec4 S = texture(uS, vT); vec4 M = texture(uM, vT);
    vec3 n = vec3(top(vT - vec2(uTx.x, 0.0)) - top(vT + vec2(uTx.x, 0.0)), 2.0 * uDx, top(vT - vec2(0.0, uTx.y)) - top(vT + vec2(0.0, uTx.y)));
    n.xz *= smoothstep(0.0, 0.02, d + H.a * 4.0); n = normalize(n);
    vec2 fl = L.ba; float sp = min(length(fl), 1.5);
    // rides fines, portées par le courant (deux phases qui se relaient : elles ne s'étirent jamais)
    float p0 = fract(uT * 0.45); float p1 = fract(uT * 0.45 + 0.5); float w0 = abs(p0 * 2.0 - 1.0);
    vec2 a0 = vP.xz * 0.55 - fl * p0 * 0.55 + vec2(uT * 0.012, 0.0); vec2 a1 = vP.xz * 0.55 - fl * p1 * 0.55 + vec2(0.31, 0.47 + uT * 0.012);
    vec2 r0 = waves(a0 * 1.8); vec2 r1 = waves(a1 * 1.8 + 3.0);
    vec2 rip = mix(r0, r1, w0); float calm = smoothstep(0.0, 0.05, d) * (1.0 - ice);
    vec3 nw = normalize(n + vec3(-rip.x, 0.0, -rip.y) * (0.80 + 1.1 * sp) * calm);
    vec3 v = normalize(uEye - vP);
    float dk = max(d, 0.0);
    vec2 suv = vQ.xy / vQ.w * 0.5 + 0.5; vec2 bend = vec2(dot(nw.xz, uRight.xz), nw.x * uRight.z - nw.z * uRight.x) * min(dk, 0.16) * 0.42;
    vec3 sc = back(texture(uScene, clamp(suv + bend, 0.002, 0.998)).rgb);
    // un peu de couleurs séparées dans la réfraction : le brillant d'un verre épais
    sc.r = back(texture(uScene, clamp(suv + bend * 1.18, 0.002, 0.998)).rgb).r;
    vec3 ab = soak(D.rgb, dk);
    float dens = 1.0 - exp(-dk * 9.0);
    vec3 tintc = mix(vec3(0.03, 0.60, 0.74), ab * 0.95 + 0.02, clamp(max(D.r, max(D.g, D.b)) * 1.6, 0.0, 1.0));
    vec3 c = sc * ab + tintc * (0.22 + 0.74 * dens) * (0.35 + 0.65 * S.r) * dens;
    float fr = 0.025 + 0.80 * pow(1.0 - max(dot(nw, v), 0.0), 4.0);
    vec3 re = room(reflect(-v, nw));
    c = mix(c, re, fr) + SUNC * pow(max(dot(nw, normalize(uSun + v)), 0.0), 420.0) * 2.4 * S.r;
    // ménisque clair au bord, écume dans les remous
    float rim = smoothstep(0.0, 0.006, d) * (1.0 - smoothstep(0.006, 0.026, d)); c += vec3(0.20, 0.27, 0.28) * rim * (0.4 + 0.6 * S.r) * (1.0 - ice);
    float fo = D.a; if (fo > 0.01) {
        float b = mix(texture(uN, a0 * 2.4).b, texture(uN, a1 * 2.4).b, w0); float k = smoothstep(0.62 - 0.34 * fo, 0.98 - 0.36 * fo, b + 0.08 * fo) * smoothstep(0.0, 0.25, fo);
        c = mix(c, vec3(0.94, 0.99, 1.0) * (0.95 + 1.05 * S.r), k * 0.80 * (1.0 - ice));
    }
    // --- glace : pâle, fêlée, un peu creusée de bulles, givrée par-dessus
    if (ice > 0.0) {
        float k1 = texture(uN, vP.xz * 0.42 + 0.1).b; float k2 = texture(uN, (vP.xz - v.xz * 0.05) * 0.95 + 0.33).b; float fz = texture(uN, vP.xz * 2.2).r; float cl = texture(uN, vP.xz * 0.6).g;
        vec3 ni = normalize(n + vec3(cl - 0.5, 0.0, texture(uN, vP.zx * 0.6).g - 0.5) * 0.16);
        vec3 ic = mix(vec3(0.22, 0.60, 0.92), vec3(0.66, 0.88, 1.0), smoothstep(0.35, 0.7, cl)) * mix(vec3(1.0), ab + 0.1, 0.55);
        ic += vec3(0.75, 0.9, 1.0) * (smoothstep(0.88, 1.0, k1) * 0.55 + smoothstep(0.90, 1.0, k2) * 0.30) + smoothstep(0.86, 0.95, fz) * 0.10;
        float di = max(dot(ni, uSun) * 0.75 + 0.25, 0.0) * S.r;
        vec3 lit = ic * (SUNC * di * 0.62 + SKYC * 0.62 + fires(vP, ni)) + sc * 0.16;
        float fi = 0.05 + 0.55 * pow(1.0 - max(dot(ni, v), 0.0), 3.0); lit = mix(lit, room(reflect(-v, ni)), fi) + SUNC * pow(max(dot(ni, normalize(uSun + v)), 0.0), 180.0) * 1.6 * S.r;
        c = mix(c, lit, ice * (0.80 + 0.2 * smoothstep(0.01, 0.06, H.a)));
        float sn = smoothstep(0.02, 0.12, M.b); vec4 G = texture(uN, vP.xz * 0.62);
        c = mix(c, vec3(0.90, 0.95, 1.0) * (0.92 + 0.12 * G.r) * (SUNC * max(dot(n, uSun) * 0.85 + 0.15, 0.0) * S.r + SKYC), sn);
    }
    o = vec4(tone(c), 1.0) * edge;
}
"""

    // ------------------------------------------------------------------ la tranche vue à travers la vitre
    const val SKIRT_VS = HEAD + GRID + """
layout(location = 0) in vec4 aP; layout(location = 1) in vec2 aN; uniform mat4 uVP; uniform float uWet;
out vec3 vP; out vec4 vK; out vec3 vN; out vec4 vQ;
void main() {
    vec2 t = vec2(aP.x / 3.0, aP.y / 4.0); vec4 h = textureLod(uH, t, 0.0); float l = max(textureLod(uL, t, 0.0).r, 0.0); float ice = h.a;
    float g = h.r + l + (h.b < 0.0 ? h.g : 0.0);
    float lo = uWet > 0.5 ? g : 0.0; float hi = uWet > 0.5 ? h.r + l + max(h.b, 0.0) + ice : g;
    vP = vec3(aP.x, mix(lo, hi, aP.w), aP.y); vK = vec4(aP.z, h.r, h.r + l, uWet > 0.5 ? max(h.b, 0.0) + ice : h.g); vN = vec3(aN.x, 0.0, aN.y);
    gl_Position = uVP * vec4(vP, 1.0); vQ = gl_Position;
}
"""
    const val SKIRT_FS = HEAD + COMMON + GRID + """
uniform sampler2D uY; in vec3 vP; in vec4 vK; in vec3 vN; in vec4 vQ; out vec4 o;
void main() {
    vec2 a = vec2(dot(vP.xz, vec2(-vN.z, vN.x)), vP.y); vec4 N = texture(uN, a * 0.62); vec4 N2 = texture(uN, a * 1.35 + 0.37);
    vec3 s = texture(uY, vec2(vK.x, vP.y + (N.g - 0.5) * 0.020)).rgb; s *= s;
    s *= mix(0.62, 1.36, N.r * 0.65 + N2.r * 0.35); s = mix(s, vec3(1.0, 0.95, 0.88), smoothstep(0.90, 0.97, N.a) * 0.4);
    vec4 C = texture(uC, vP.xz / vec2(3.0, 4.0)); s *= mix(1.0, 0.55, C.a * smoothstep(0.10, 0.0, vK.y - vP.y));
    vec3 c = s * (SUNC * 0.42 + SKYC * 0.75 + fires(vP, vN));
    c += s * s * 0.35;
    if (vP.y > vK.y) { float q = texture(uL, vP.xz / vec2(3.0, 4.0)).g; vec3 l = mix(vec3(0.08, 0.05, 0.06), mix(vec3(1.7, 0.14, 0.02), vec3(3.0, 0.5, 0.04), q), smoothstep(0.1, 0.6, q)); c = vP.y > vK.z ? vec3(0.86, 0.92, 1.0) : l; }
    c *= 0.72 + 0.28 * smoothstep(0.0, 0.16, vP.y);
    o = vec4(tone(c), 1.0);
}
"""
    const val SKIRT_WATER_FS = HEAD + COMMON + GRID + INK + """
in vec3 vP; in vec4 vK; in vec3 vN; in vec4 vQ; out vec4 o;
void main() {
    float d = vK.w; if (d < 0.002) discard;
    vec2 t = vP.xz / vec2(3.0, 4.0); vec4 D = texture(uD, t); float ice = texture(uH, t).a; float up = vK.z + d - vP.y;
    vec3 sc = back(texture(uScene, vQ.xy / vQ.w * 0.5 + 0.5).rgb);
    vec3 ab = soak(D.rgb, 0.16); vec3 c = sc * ab * 0.45 + mix(vec3(0.07, 0.60, 0.72), ab, clamp(max(D.r, max(D.g, D.b)) * 1.6, 0.0, 1.0)) * (0.42 + 0.22 * smoothstep(0.25, 0.0, up));
    float w = min(texture(uN, vec2(vP.x + vP.z, vP.y) * 0.8 + uT * 0.02).b, texture(uN, vec2(vP.x + vP.z, vP.y) * 1.1 - uT * 0.017).b); c += vec3(0.35, 0.6, 0.6) * w * 0.8;
    if (up < ice) c = mix(c, vec3(0.78, 0.92, 1.0), 0.8);
    c += vec3(0.45, 0.6, 0.62) * smoothstep(0.014, 0.0, abs(up - 0.006));
    o = vec4(tone(c), 1.0) * 0.96;
}
"""

    // ------------------------------------------------------------------ la boîte transparente et la table
    const val GLASS_VS = HEAD + """
layout(location = 0) in vec3 aP; layout(location = 1) in vec3 aN; uniform mat4 uVP; out vec3 vP; out vec3 vN;
void main() { vP = aP; vN = aN; gl_Position = uVP * vec4(aP, 1.0); }
"""
    const val GLASS_FS = HEAD + COMMON + """
in vec3 vP; in vec3 vN; out vec4 o;
void main() {
    vec3 v = normalize(uEye - vP); vec3 n = normalize(vN); if (dot(n, v) < 0.0) n = -n;
    float fr = pow(1.0 - max(dot(n, v), 0.0), 3.0);
    // l'épaisseur du plastique : vive sur les tranches, presque rien sur les faces
    float slab = step(0.5, n.y); vec3 re = room(reflect(-v, n));
    float s = abs(n.x) > 0.5 ? vP.z : vP.x; float st = s * 0.9 + vP.y * 0.7;
    float streak = smoothstep(0.40, 0.44, fract(st * 0.36)) * smoothstep(0.60, 0.52, fract(st * 0.36)) + 0.5 * smoothstep(0.66, 0.68, fract(st * 0.36)) * smoothstep(0.73, 0.71, fract(st * 0.36));
    float low = smoothstep(0.0, 0.9, vP.y);
    vec3 face = vec3(0.75, 0.86, 1.0) * (0.022 + 0.055 * streak * low) + re * fr * 0.16;
    float a = 0.035 + 0.10 * fr;
    vec3 rimc = vec3(0.80, 0.86, 1.0) * 0.52 + re * 0.30; vec3 c = mix(face, rimc, slab);
    o = vec4(sqrt(clamp(c, 0.0, 1.0)) * mix(0.55, 0.85, slab), mix(a, 0.55, slab));
}
"""
    const val TABLE_FS = HEAD + COMMON + """
in vec3 vP; in vec3 vN; out vec4 o; uniform sampler2D uN; uniform vec2 uAway;
float box(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r; }
void main() {
    vec2 p = vP.xz - vec2(1.5, 2.0);
    // une table de papier rose et mauve, au crayon gras
    float far = dot(p, uAway);
    vec4 N = texture(uN, p * 0.42); vec4 K = texture(uN, vec2(p.x * 1.1 + p.y * 0.35, p.y * 0.10 - p.x * 0.03));
    vec3 c = mix(vec3(0.66, 0.40, 0.62), vec3(0.42, 0.30, 0.62), smoothstep(-3.5, 5.0, far));
    c *= 0.86 + 0.26 * K.r * (0.6 + 0.4 * N.g);
    vec2 sd = -uSun.xz / uSun.y;
    // l'ombre du bac, douce, et la lumière colorée qui le traverse
    float d0 = box(p, vec2(1.56, 2.06), 0.08); float d1 = box(p - sd * 0.32, vec2(1.55, 2.05), 0.12);
    float s = 1.0 - 0.62 * smoothstep(0.55, -0.12, d1); s *= 1.0 - 0.45 * smoothstep(0.22, 0.0, d0);
    float pool = exp(-dot(p, p) * 0.045);
    c *= (SUNC * 0.62 * s + SKYC * 0.55) * (0.45 + 0.65 * pool);
    // au loin, la pièce est floue : des ronds de lumière
    float hz = smoothstep(3.2, 8.5, far); vec3 bg = vec3(0.20, 0.13, 0.32);
    vec2 q = vec2(dot(p, vec2(-uAway.y, uAway.x)), far);
    for (int i = 0; i < 9; i++) { float k = float(i); vec2 b = vec2(sin(k * 2.4) * 5.2, 5.2 + 3.2 * fract(k * 0.618)); float r = 0.34 + 0.34 * fract(k * 0.37); float e = length((q - b) * vec2(1.0, 0.42)); vec3 bc = 0.5 + 0.5 * cos(vec3(0.0, 2.1, 4.2) + k * 1.7); bg += bc * 0.20 * smoothstep(r, r * 0.80, e) * (0.65 + 0.35 * smoothstep(r * 0.55, r * 0.95, e)); }
    c = mix(c, bg, hz);
    o = vec4(tone(c), 1.0);
}
"""

    // ------------------------------------------------------------------ objets (jouets, fleurs, cailloux, bois), en série
    const val THING_VS = HEAD + """
layout(location = 0) in vec3 aP; layout(location = 1) in vec3 aN; layout(location = 2) in vec3 aS; layout(location = 3) in vec4 aC;
layout(location = 4) in vec4 i0; layout(location = 5) in vec4 i1; layout(location = 6) in vec4 i2; layout(location = 7) in vec4 i3;
uniform mat4 uVP; uniform float uT; out vec3 vP; out vec3 vN; out vec4 vC; out vec4 vE;
void main() {
    vec3 p = mix(aS, aP, i1.z); vec3 n = normalize(mix(normalize(vec3(aP.x, 0.35, aP.z) + 0.0001), aN, 0.35 + 0.65 * i1.z)); if (i1.w < 0.5) { p = aP; n = aN; }
    p *= vec3(i1.x, i1.y, i1.x);
    float hh = p.y;
    // les tiges se balancent, le jouet penche
    if (i1.w > 0.5) { p.x += hh * hh * 1.6 * sin(uT * 1.5 + i0.x * 5.0 + i0.z * 3.0) * 0.35; p.z += hh * hh * 1.6 * cos(uT * 1.2 + i0.z * 4.0) * 0.25; }
    float c = cos(i0.w); float s = sin(i0.w); p = vec3(c * p.x + s * p.z, p.y, -s * p.x + c * p.z); n = vec3(c * n.x + s * n.z, n.y, -s * n.x + c * n.z);
    float a = i3.x; float cz = cos(a); float sz = sin(a); p.yz = vec2(cz * p.y - sz * p.z, sz * p.y + cz * p.z); n.yz = vec2(cz * n.y - sz * n.z, sz * n.y + cz * n.z);
    a = i3.y; cz = cos(a); sz = sin(a); p.xy = vec2(cz * p.x - sz * p.y, sz * p.x + cz * p.y); n.xy = vec2(cz * n.x - sz * n.y, sz * n.x + cz * n.y);
    vP = p + i0.xyz; vN = n; vC = vec4(aC.rgb * mix(vec3(1.0), i2.rgb, aC.a), aC.a); vE = vec4(i2.a, i3.z, i3.w, hh);
    gl_Position = uVP * vec4(vP, 1.0);
}
"""
    const val THING_FS = HEAD + COMMON + """
in vec3 vP; in vec3 vN; in vec4 vC; in vec4 vE; out vec4 o; uniform sampler2D uS; uniform sampler2D uN;
// vE : bonnet de neige, brillant, transparence des pétales, hauteur
void main() {
    vec3 n = normalize(vN); vec3 v = normalize(uEye - vP); if (dot(n, v) < 0.0 && vE.z > 0.0) n = -n;
    vec3 b = vC.rgb * vC.rgb; float sh = mix(texture(uS, vP.xz / vec2(3.0, 4.0)).r, 1.0, smoothstep(0.0, 0.32, vE.w));
    float grain = texture(uN, vP.xz * 2.0 + vP.y).g; if (vE.y < 0.25) b *= 0.75 + 0.5 * grain;
    float cap = vE.x * smoothstep(0.10, 0.45, n.y + (grain - 0.5) * 0.7); b = mix(b, vec3(0.92, 0.96, 1.0), cap); float gl = mix(vE.y, 0.1, cap);
    float dl = dot(n, uSun); float dif = max((dl + 0.35) / 1.35, 0.0) * sh; float ao = 0.55 + 0.45 * smoothstep(0.0, 0.16, vE.w);
    float fr = pow(1.0 - max(dot(n, v), 0.0), 3.0);
    vec3 c = b * (SUNC * dif + mix(GNDC, SKYC, n.y * 0.5 + 0.5) * 1.15 * ao + fires(vP, n));
    c += b * SUNC * vE.z * (0.28 + 0.5 * max(-dl, 0.0)) * sh;
    c += b * b * 0.28 * ao;
    c += room(reflect(-v, n)) * (0.045 + 0.42 * fr) * gl * ao + SUNC * pow(max(dot(n, normalize(uSun + v)), 0.0), 60.0) * 0.55 * gl * sh;
    c += vec3(0.42, 0.34, 0.48) * fr * 0.35 * ao;
    o = vec4(tone(c), 1.0);
}
"""

    // ------------------------------------------------------------------ ce qui coule du doigt
    /** Un ruban face à l'œil : une goutte ronde en haut, un cou qui s'affine, un pied qui s'évase. */
    const val STREAM_VS = HEAD + """
layout(location = 0) in vec2 aP; uniform mat4 uVP; uniform vec4 uA; uniform vec4 uB; uniform vec3 uRight; uniform float uT; uniform float uKind;
out vec2 vU; out vec3 vP; out vec4 vQ; out float vR;
void main() {
    // uA : pied (x, z), bas et haut du filet ; uB : grosseur, goutte, évasement, graine
    float y = mix(uA.w, uA.z, aP.y); float l = max(uA.w - uA.z, 0.001); float dn = uA.w - y; float up = y - uA.z;
    float r = uB.x * (1.0 - 0.32 * smoothstep(0.0, 0.7, dn));
    float hd = uB.y; float q = (dn - hd) / hd; float ball = q < 1.0 ? hd * sqrt(max(1.0 - q * q, 0.0)) : 0.0; float neck = smoothstep(hd * 0.9, hd * 2.6, dn);
    r = max(mix(hd * 0.92, r, neck) * step(hd, dn), dn < hd * 1.6 ? ball : 0.0);
    r += uB.x * uB.z * exp(-up * 26.0);
    float w = uKind < 0.5 ? 0.075 : 0.05;
    r *= 1.0 + w * sin(y * 21.0 + uT * 17.0 + uB.w) * neck + w * 0.6 * sin(y * 47.0 + uT * 31.0) * neck;
    vec3 c = vec3(uA.x, y, uA.y) + uRight * (sin(y * 7.0 + uT * 6.0 + uB.w) * 0.010 * neck * smoothstep(0.0, 0.2, up));
    vU = vec2(aP.x, dn); vR = r; vP = c + uRight * aP.x * r; gl_Position = uVP * vec4(vP, 1.0); vQ = gl_Position;
}
"""
    const val STREAM_FS = HEAD + COMMON + INK + """
in vec2 vU; in vec3 vP; in vec4 vQ; in float vR; out vec4 o; uniform sampler2D uN; uniform float uKind; uniform vec3 uCol; uniform vec3 uRight; uniform float uFade;
void main() {
    float s = vU.x; float z = sqrt(max(1.0 - s * s, 0.0)); vec3 v = normalize(uEye - vP); vec3 fw = normalize(v - uRight * dot(v, uRight));
    vec3 n = normalize(uRight * s + fw * z); vec2 suv = vQ.xy / vQ.w * 0.5 + 0.5;
    if (uKind < 0.5) {      // eau
        float a = texture(uN, vec2(s * 0.10 + 0.3, vU.y * 0.42 - uT * 1.15)).g - 0.5; float b = texture(uN, vec2(s * 0.22, vU.y * 0.9 - uT * 1.9)).g - 0.5;
        vec3 m = normalize(n + uRight * (a * 1.5 + b * 0.9) + vec3(0.0, a * 0.7, 0.0));
        vec3 sc = texture(uScene, clamp(suv + vec2(dot(m, uRight), m.y) * 0.035, 0.002, 0.998)).rgb; sc = back(sc);
        vec3 c = sc * vec3(0.50, 0.95, 0.98) * 0.75 + vec3(0.10, 0.85, 1.0) * (0.30 + 0.45 * z + 0.7 * max(a, 0.0)); float fr = 0.05 + 0.85 * pow(1.0 - abs(z), 2.2);
        c = mix(c, room(reflect(-v, m)) * vec3(0.85, 1.0, 1.05), min(fr, 0.75)); c += SUNC * pow(max(dot(m, normalize(uSun + v)), 0.0), 90.0) * 1.5; c += vec3(0.35, 0.75, 0.75) * smoothstep(0.55, 0.95, abs(s + a * 0.5)) * 0.35;
        float e = smoothstep(1.0, 0.90, abs(s)) * uFade; o = vec4(tone(c), 1.0) * e;
    } else if (uKind < 1.5) {      // sable
        vec2 q = vec2(s * vR * 5.0, vU.y * 0.62 - uT * 1.25); vec4 N = texture(uN, q + 0.13); vec4 N2 = texture(uN, q * 1.9);
        float ed = 1.0 - abs(s); float ball = smoothstep(0.30, 0.12, vU.y); float a = smoothstep(0.0, 0.10, ed - (N.r * 0.62 + N2.r * 0.3) * mix(0.75, 0.30, ball));
        vec3 b = uCol * uCol * mix(0.55, 1.45, N.r * 0.6 + N2.r * 0.4); b = mix(b, vec3(1.0, 0.95, 0.88), smoothstep(0.90, 0.97, N.a) * 0.45);
        vec3 c = b * (SUNC * max(dot(n, uSun) * 0.7 + 0.3, 0.0) + SKYC) + b * b * 0.3; o = vec4(tone(c), 1.0) * a * uFade;
    } else {      // lave
        float a = texture(uN, vec2(s * 0.12, vU.y * 0.30 - uT * 0.42)).g; float k = smoothstep(0.50, 0.70, a + 0.10 * abs(s));
        vec3 c = mix(mix(vec3(1.9, 0.18, 0.02), vec3(3.4, 0.75, 0.06), z * 0.8 + 0.3 - a * 0.3), vec3(0.30, 0.05, 0.03), k * 0.75) + SUNC * pow(max(dot(n, normalize(uSun + v)), 0.0), 60.0) * 0.8;
        o = vec4(tone(c), 1.0) * smoothstep(1.0, 0.92, abs(s)) * uFade;
    }
}
"""

    // ------------------------------------------------------------------ particules
    const val BIT_VS = HEAD + """
layout(location = 0) in vec4 aP; layout(location = 1) in vec4 aC; layout(location = 2) in vec4 aK; uniform mat4 uVP; uniform vec3 uRight; uniform vec3 uUp;
out vec2 vU; out vec4 vC; out vec4 vK; out vec3 vP;
void main() {
    // aP : centre, taille ; aK : coin (x, y), genre, tour ou âge. Une flamme et un trait de pluie restent debout.
    vec2 q = aK.xy; float k = aK.z; vec2 r = q; vec3 up = uUp;
    if (k == 5.0 || k == 3.0) { float a = aK.w; r = vec2(cos(a) * q.x - sin(a) * q.y, sin(a) * q.x + cos(a) * q.y); }
    if (k == 6.0) { r = q * vec2(0.09, 1.0); up = vec3(0.0, 1.0, 0.0); }
    if (k == 10.0) { r = q * vec2(0.62, 1.0) + vec2(0.0, 1.0); up = normalize(vec3(0.0, 1.0, 0.0) + uUp * 0.35); }
    vP = aP.xyz + (uRight * r.x + up * r.y) * aP.w; vU = q; vC = aC; vK = aK; gl_Position = uVP * vec4(vP, 1.0);
}
"""
    const val BIT_FS = HEAD + COMMON + """
in vec2 vU; in vec4 vC; in vec4 vK; in vec3 vP; out vec4 o; uniform sampler2D uN; uniform vec3 uRight; uniform vec3 uUp;
void main() {
    float k = vK.z; float r = length(vU); vec3 b = vC.rgb * vC.rgb; float a = vC.a;
    if (k < 1.5) {      // grain, puis goutte
        if (r > 1.0) discard; float z = sqrt(1.0 - r * r); vec3 v = normalize(uEye - vP); vec3 n = normalize(uRight * vU.x + uUp * vU.y + v * z);
        vec3 c = b * (SUNC * max(dot(n, uSun) * 0.7 + 0.3, 0.0) + SKYC);
        if (k > 0.5) { c = b * 0.75 + room(reflect(-v, n)) * (0.12 + 0.6 * pow(1.0 - z, 2.0)) + SUNC * pow(max(dot(n, normalize(uSun + v)), 0.0), 40.0) * 1.4; }
        o = vec4(tone(c), 1.0) * a * smoothstep(1.0, 0.82, r);
    } else if (k < 2.5) {      // vapeur
        float f = texture(uN, vU * 0.13 + vK.w).g; float d = smoothstep(1.0, 0.15, r + (f - 0.5) * 0.9); o = vec4(tone(b * (1.55 + 0.50 * vU.y + 1.5 * (f - 0.5))), 1.0) * d * a;
    } else if (k < 3.5) {      // flocon à six branches
        float g = atan(vU.y, vU.x); float s = abs(cos(g * 3.0)); float d = smoothstep(0.55, 0.0, r) * 0.8 + smoothstep(0.94, 1.0, s) * smoothstep(1.0, 0.75, r); o = vec4(vec3(1.0), 1.0) * min(d, 1.0) * a;
    } else if (k < 4.5) {      // étincelle : ajoutée à la lumière
        float d = max(1.0 - r, 0.0); o = vec4(vC.rgb * (d * d * 0.7 + smoothstep(0.30, 0.0, r)) * a, 0.0);
    } else if (k < 5.5) {      // pétale
        vec2 q = vU * vec2(1.0, 1.9); float d = length(q); if (d > 1.0) discard; o = vec4(tone(b * (1.25 + 0.5 * vU.x)), 1.0) * a * smoothstep(1.0, 0.85, d);
    } else if (k < 6.5) {      // pluie
        o = vec4(0.80, 0.95, 1.0, 1.0) * a * smoothstep(1.0, 0.3, abs(vU.x)) * smoothstep(1.0, 0.2, abs(vU.y));
    } else if (k < 7.5) {      // rond dans l'eau
        o = vec4(vec3(1.0), 0.6) * a * smoothstep(0.11, 0.0, abs(r - 0.86));
    } else if (k < 8.5) {      // éclat de joie : une étoile à quatre branches
        vec2 q = abs(vU); float d = smoothstep(0.55, 0.0, pow(q.x, 0.55) + pow(q.y, 0.55) - 0.45); o = vec4(vC.rgb * (d + 0.35 * max(1.0 - r, 0.0)) * a, 0.0);
    } else if (k < 9.5) {      // boule de nuage
        float f = texture(uN, vU * 0.16 + vK.w).g - 0.5; float d = r + f * 0.42; if (d > 1.0) discard; float z = sqrt(max(1.0 - min(r * r, 1.0), 0.0)); vec3 v = normalize(uEye - vP);
        vec3 n = normalize(uRight * vU.x + uUp * vU.y + v * z + vec3(f) * 0.5); vec3 c = b * (SUNC * max(dot(n, uSun) * 0.55 + 0.45, 0.0) * 1.25 + SKYC * (1.7 + 0.5 * n.y)); o = vec4(tone(c), 1.0) * a * smoothstep(1.0, 0.62, d);
    } else if (k < 10.5) {      // flamme
        float y = vU.y * 0.5 + 0.5; float t = uT * 1.25 + vK.w; float n1 = texture(uN, vec2(vU.x * 0.13 + vK.w, y * 0.26 - t * 0.42)).g - 0.5; float n2 = texture(uN, vec2(vU.x * 0.30 - vK.w, y * 0.55 - t * 0.85)).g - 0.5;
        float x = vU.x + (n1 * 1.5 + n2 * 0.8) * y; float w = 0.62 * sqrt(max(y * 3.2, 0.0)) * (1.0 - y) * 1.5 + 0.02; float d = abs(x) / w + max(0.0, 0.10 - y) * 4.0;
        float body = smoothstep(1.0, 0.72, d) * smoothstep(1.0, 0.55, y + n2 * 0.7); float core = smoothstep(0.75, 0.10, d + y * 0.75);
        vec3 c = mix(vec3(1.0, 0.30, 0.04), vec3(1.0, 0.66, 0.10), smoothstep(1.0, 0.45, d + y * 0.35)); c = mix(c, vec3(1.0, 0.95, 0.62), core); o = vec4(c * body, body * 0.72) * a;
    } else {      // lueur
        float d = max(1.0 - r, 0.0); o = vec4(vC.rgb * d * d * a, 0.0);
    }
}
"""

    // ------------------------------------------------------------------ image finale : un halo sur ce qui brille, coins adoucis
    const val FULL_VS = HEAD + """
layout(location = 0) in vec2 aP; out vec2 vU; void main() { vU = aP * 0.5 + 0.5; gl_Position = vec4(aP, 0.0, 1.0); }
"""
    const val POST_FS = HEAD + """
in vec2 vU; out vec4 o; uniform sampler2D uScene; uniform vec2 uRes; uniform float uGlow;
vec3 soft(vec2 u, float l) { vec3 c = textureLod(uScene, u, l).rgb; return max(c - 0.80, 0.0); }
void main() {
    vec3 c = texture(uScene, vU).rgb;
    if (uGlow > 0.0) {
        vec2 e = 9.0 / uRes; vec3 g = vec3(0.0);
        g += soft(vU + e * vec2(1.0, 0.4), 3.0) + soft(vU + e * vec2(-0.4, 1.0), 3.0) + soft(vU + e * vec2(-1.0, -0.4), 3.0) + soft(vU + e * vec2(0.4, -1.0), 3.0);
        e *= 3.2; g += (soft(vU + e * vec2(0.8, 0.8), 4.6) + soft(vU + e * vec2(-0.8, 0.8), 4.6) + soft(vU + e * vec2(-0.8, -0.8), 4.6) + soft(vU + e * vec2(0.8, -0.8), 4.6)) * 0.9;
        c += g * vec3(0.17, 0.145, 0.13) * uGlow;
    }
    vec2 q = vU - 0.5; c *= 1.0 - 0.34 * smoothstep(0.25, 0.95, dot(q, q) * 2.2);
    o = vec4(c, 1.0);
}
"""
}
