package com.goodbrainrot.app.ui.sling

// ===========================================================================
// Le lance-pastèque — programmes GLSL ES 3.0. Rendu « film de jouets » : soleil avec ombres portées douces, ciel et sol
// qui éclairent, reflets nets sur le bois laqué, gelée et glace qui laissent passer la lumière. Tout est calculé, aucune
// image. Éclairage en lumière linéaire, puis courbe douce ([tone]).
// ===========================================================================
internal object SlingShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2DShadow;\n"

    private const val LIGHT = """
uniform vec3 uEye; uniform vec3 uSun; uniform vec3 uSunC; uniform vec3 uZen; uniform vec3 uHor; uniform vec3 uAmb; uniform vec3 uGnd;
uniform vec2 uFog; uniform float uTime; uniform mat4 uLM;
uniform highp sampler2DShadow uShadow; uniform sampler2D uNoise;
vec3 tone(vec3 c) { c = 1.0 - exp(-c * 1.28); return pow(c, vec3(0.4545)); }
float shadowAt(vec3 wp, vec3 n) {
    vec3 q = (uLM * vec4(wp + n * 0.05, 1.0)).xyz * 0.5 + 0.5;
    vec2 e = abs(q.xy - 0.5);
    if (max(e.x, e.y) > 0.495 || q.z > 1.0) return 1.0;
    float t = 1.1 / float(SHADOW_N);
    float s = texture(uShadow, q) * 2.0;
    s += texture(uShadow, q + vec3(t, t * 0.4, 0.0)) + texture(uShadow, q + vec3(-t * 0.4, t, 0.0));
    s += texture(uShadow, q + vec3(-t, -t * 0.4, 0.0)) + texture(uShadow, q + vec3(t * 0.4, -t, 0.0));
    // une face tournée à l'opposé du soleil est à l'ombre, sans demander à la carte (qui la rayerait)
    s *= smoothstep(-0.08, 0.12, dot(n, uSun)) / 6.0;
    return mix(1.0, s, smoothstep(0.495, 0.44, max(e.x, e.y)));
}
vec3 env(vec3 d) {
    vec3 up = mix(uHor, uZen, smoothstep(0.0, 0.65, d.y));
    // de gros nuages clairs dans les reflets : c'est ce qui fait « laqué »
    up += vec3(0.55) * smoothstep(0.35, 0.95, d.y) * (0.5 + 0.5 * sin(d.x * 5.0 + 1.0) * sin(d.z * 4.0));
    return mix(up, uGnd * 0.7, smoothstep(0.02, -0.22, d.y));
}
// éclat du soleil : vif sur un arrondi (un point), doux sur une face plate, qui sinon deviendrait toute blanche
float glint = 1.5;
vec3 lit(vec3 base, vec3 n, vec3 v, float ao, float sh, float gloss, float wrap) {
    float dif = max((dot(n, uSun) + wrap) / (1.0 + wrap), 0.0) * sh;
    vec3 amb = mix(uGnd, uAmb, n.y * 0.5 + 0.5) * ao;
    vec3 c = base * (uSunC * dif + amb);
    float nv = max(dot(n, v), 0.0);
    float fr = 0.045 + 0.9 * pow(1.0 - nv, 5.0);
    float nh = max(dot(n, normalize(v + uSun)), 0.0);
    c += gloss * (env(reflect(-v, n)) * fr * ao + uSunC * (0.25 + 0.75 * sh) * (pow(nh, 260.0) * glint + pow(nh, 34.0) * 0.11));
    return c;
}
vec3 haze(vec3 c, vec3 wp) {
    vec3 d = wp - uEye; float l = length(d); d /= l;
    float f = 1.0 - exp(-max(l - uFog.y, 0.0) * uFog.x);
    vec3 h = uHor + uSunC * 0.10 * pow(max(dot(d, uSun), 0.0), 6.0);
    return mix(c, h, f);
}
vec4 nz(vec2 p) { return texture(uNoise, p); }
/* relief au pixel d'après une hauteur (les dérivées n'existent pas dans un programme de sommets) */
#ifndef VERTEX
vec3 bump(vec3 n, vec3 wp, float h, float k) {
    vec3 px = dFdx(wp); vec3 py = dFdy(wp); vec3 r1 = cross(py, n); vec3 r2 = cross(n, px);
    float det = dot(px, r1); vec3 g = sign(det) * (dFdx(h) * r1 + dFdy(h) * r2);
    return normalize(abs(det) * n - g * k);
}
#endif
vec3 grain(vec3 base, vec3 o) {
    float w = nz(vec2(o.y * 0.05, o.x * 0.35 + o.z * 0.3)).r;
    float g = nz(vec2(o.y * 0.09 + w * 0.05, (o.x + o.z) * 1.1 + w * 0.35)).g;
    float ln = smoothstep(0.35, 0.75, g);
    return base * mix(0.62, 1.12, ln) * (0.92 + 0.16 * nz(vec2(o.y * 0.3, (o.x - o.z) * 3.0)).a);
}
"""

    // ------------------------------------------------------------------ cubes (et leurs tenons), en un appel par matière
    private const val BLOCK_IN = """
layout(location=0) in vec3 aCorner; layout(location=1) in vec3 aOff; layout(location=2) in vec3 aNrm;
layout(location=4) in vec3 iPos; layout(location=5) in vec4 iQuat; layout(location=6) in vec3 iHalf;
layout(location=7) in vec4 iCol; layout(location=8) in vec4 iWob;
uniform float uSoft;
vec3 qrot(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }
void place(out vec3 wp, out vec3 wn, out vec3 lp) {
    vec3 p = aCorner * iHalf + aOff * iWob.w;
    // (un tenon a des demi-côtés nuls : jamais de division pour les formes dures)
    vec3 n = uSoft > 0.5 ? normalize(aNrm / iHalf) : aNrm;
    float s = iWob.x; float k = 1.0 - s * 0.5;
    p = vec3(p.x * k + iWob.y * (p.y + iHalf.y) * 0.5, p.y * (1.0 + s), p.z * k + iWob.z * (p.y + iHalf.y) * 0.5);
    lp = p;
    wp = iPos + qrot(iQuat, p); wn = qrot(iQuat, n);
}
"""
    fun blockVs() = HEAD + BLOCK_IN + """
uniform mat4 uVP;
out vec3 vWp; out vec3 vN; out vec3 vL; out vec4 vCol; flat out vec3 vHalf;
void main() {
    vec3 wp; vec3 wn; vec3 lp; place(wp, wn, lp);
    vWp = wp; vN = wn; vL = lp; vCol = iCol; vHalf = iHalf;
    gl_Position = uVP * vec4(wp, 1.0);
}
"""
    fun blockDepthVs() = HEAD + BLOCK_IN + """
uniform mat4 uVP;
void main() { vec3 wp; vec3 wn; vec3 lp; place(wp, wn, lp); gl_Position = uVP * vec4(wp, 1.0); }
"""
    /** [kind] : WOOD, JELLY, ICE ou BALLOON. */
    fun blockFs(kind: String, shadowN: Int) = HEAD + "#define $kind\n#define SHADOW_N $shadowN\n" + LIGHT + """
in vec3 vWp; in vec3 vN; in vec3 vL; in vec4 vCol; flat in vec3 vHalf;
out vec4 o;
void main() {
    vec3 n = normalize(vN); vec3 v = normalize(uEye - vWp);
    float sh = shadowAt(vWp, n);
    vec3 base = vCol.rgb * vCol.rgb;
    // un peu d'ombre sous les cubes posés et dans les creux du sol
    float ao = mix(0.62, 1.0, smoothstep(-0.05, 1.1, vWp.y)) * (0.86 + 0.14 * n.y);
    float flash = vCol.a;
    vec3 c; float a = 1.0;
#ifdef WOOD
    // veines couchées, dans le sens de chaque face (dessus : le long de la largeur)
    float up = smoothstep(0.10, 0.03, vHalf.y - abs(vL.y));
    float g = nz(vec2((vL.x + vL.z * (1.0 - up)) * 0.16 + vHalf.x, vL.y * 1.3 * (1.0 - up) + vL.z * 1.2 * up)).g;
    glint = mix(0.18, 1.5, smoothstep(0.004, 0.03, length(fwidth(vN))));
    c = lit(base * (0.92 + 0.16 * g), n, v, ao, sh, 1.45, 0.12);
    // la couleur du jouet reste franche à l'ombre
    c += base * (uSunC * 0.17 + 0.05) * ao;
#endif
#ifdef JELLY
    float nv = max(dot(n, v), 0.0);
    // lumière qui traverse : plus vive et plus claire dans l'épaisseur opposée au soleil
    float back = pow(max(dot(-v, uSun), 0.0), 3.0);
    vec3 deep = base * (0.55 + 0.5 * smoothstep(-1.0, 1.0, vL.y / vHalf.y));
    c = lit(deep, n, v, ao, mix(sh, 1.0, 0.35), 1.5, 0.6);
    c += base * uSunC * (0.32 + 0.9 * back) * mix(0.35, 1.0, sh) + base * env(refract(-v, n, 0.8)) * 0.35;
    // petites bulles prises dedans
    vec3 q = vL * 2.3 - v * 0.25; vec3 id = floor(q); vec3 f = fract(q) - 0.5;
    float hsh = fract(sin(dot(id, vec3(12.9, 78.2, 37.7))) * 43758.5);
    c += vec3(0.5) * smoothstep(0.16, 0.10, length(f - (hsh - 0.5) * 0.4)) * step(0.62, hsh) * nv;
    a = mix(0.97, 0.84, nv);
#endif
#ifdef ICE
    float nv = max(dot(n, v), 0.0);
    vec3 rf = refract(-v, n, 0.76);
    float cr = nz(vL.xy * 0.33 + vL.z * 0.21).b; float cr2 = nz(vL.zy * 0.4 + 0.37).b;
    float crack = smoothstep(0.80, 0.95, max(cr, cr2 * 0.9));
    float edge = smoothstep(0.80, 0.99, max(max(min(abs(vL.x / vHalf.x), abs(vL.y / vHalf.y)), min(abs(vL.y / vHalf.y), abs(vL.z / vHalf.z))), min(abs(vL.x / vHalf.x), abs(vL.z / vHalf.z))));
    vec3 tint = mix(vec3(0.50, 0.80, 0.97), base, 0.42);
    c = lit(tint * 0.55, n, v, ao, mix(sh, 1.0, 0.4), 1.9, 0.5);
    c += tint * env(rf) * 0.55 + vec3(0.75, 0.9, 1.0) * (crack * 0.35 + edge * 0.40);
    a = mix(0.96, 0.62, nv) + crack * 0.2 + edge * 0.25;
#endif
#ifdef BALLOON
    float nv = max(dot(n, v), 0.0);
    float back = pow(max(dot(-v, uSun), 0.0), 2.0);
    c = lit(base * (0.75 + 0.25 * nv), n, v, ao, mix(sh, 1.0, 0.3), 1.7, 0.45);
    c += base * uSunC * (0.18 + 0.6 * back) * (0.4 + 0.6 * sh);
    c += base * 0.35 * pow(1.0 - nv, 2.0);
    a = mix(1.0, 0.93, nv);
#endif
    c = mix(c, vec3(1.6, 1.35, 0.5), flash * 0.55) + flash * vec3(0.25, 0.18, 0.0);
    a = clamp(a, 0.0, 1.0);
    o = vec4(tone(haze(c, vWp)) * a, a);
}
"""

    // ------------------------------------------------------------------ décor, fronde, fruits (maillages d'IslandGeo)
    private const val MESH_IN = """
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aNrm; layout(location=2) in vec4 aCol; layout(location=3) in vec4 aMat;
uniform mat4 uModel; uniform float uTime2;
vec3 sway(vec3 w, float k) {
    w.x += k * (sin(uTime2 * 1.3 + w.x * 0.35 + w.z * 0.2) * 0.6 + sin(uTime2 * 2.7 + w.z * 0.6) * 0.25);
    w.z += k * sin(uTime2 * 1.1 + w.x * 0.3) * 0.3; return w;
}
"""
    fun meshVs() = HEAD + MESH_IN + """
uniform mat4 uVP;
out vec3 vWp; out vec3 vN; out vec3 vO; out vec4 vCol; out vec4 vMat;
void main() {
    vec4 w = uModel * vec4(aPos, 1.0); w.xyz = sway(w.xyz, aMat.y);
    vWp = w.xyz; vN = mat3(uModel) * aNrm; vO = aPos; vCol = aCol; vMat = aMat;
    gl_Position = uVP * w;
}
"""
    fun meshDepthVs() = HEAD + MESH_IN + """
uniform mat4 uVP;
out vec3 vWp;
void main() { vec4 w = uModel * vec4(aPos, 1.0); w.xyz = sway(w.xyz, aMat.y); vWp = w.xyz; gl_Position = uVP * w; }
"""
    /** Ombre des maillages : le décor effacé devant la caméra n'en laisse pas derrière lui. */
    const val MESH_DEPTH_FS = HEAD + """
in vec3 vWp; uniform vec3 uEye; uniform float uNear;
void main() { if (length(vWp - uEye) < uNear * (0.72 + 0.28 * fract(sin(dot(floor(gl_FragCoord.xy), vec2(12.9898, 78.233))) * 43758.5453))) discard; }
"""
    const val DEPTH_FS = "#version 300 es\nprecision mediump float;\nvoid main() {}\n"

    /** Matières du décor (4e canal) : 0 mat, 3 bois verni, 4 métal, 5 nuage, 6 lumière, 7 neige, 8 eau vive. Le 1er canal est le brillant. */
    fun meshFs(shadowN: Int) = HEAD + "#define SHADOW_N $shadowN\n" + LIGHT + """
in vec3 vWp; in vec3 vN; in vec3 vO; in vec4 vCol; in vec4 vMat;
uniform float uNear;
out vec4 o;
void main() {
    // la caméra tourne : le décor qui passerait devant elle s'efface en pointillé
    if (length(vWp - uEye) < uNear * (0.72 + 0.28 * fract(sin(dot(floor(gl_FragCoord.xy), vec2(12.9898, 78.233))) * 43758.5453))) discard;
    vec3 n = normalize(vN); vec3 v = normalize(uEye - vWp);
    if (dot(n, v) < -0.02 && vMat.w < 4.5) n = -n;
    vec3 base = vCol.rgb * vCol.rgb; float m = vMat.w; float gloss = vMat.x; vec3 c;
    if (m > 4.5 && m < 5.5) {
        // nuage : lumière douce qui tourne autour, bas bleuté
        float t = 0.5 + 0.5 * dot(n, uSun);
        c = base * (uSunC * 0.95 * smoothstep(0.05, 0.9, t) + mix(uHor, uZen, 0.3) * 0.62 + vec3(0.30)) + uSunC * 0.14 * pow(1.0 - max(dot(n, v), 0.0), 2.0);
        o = vec4(tone(haze(c, vWp)), 1.0); return;
    }
    if (m > 5.5 && m < 6.5) { o = vec4(tone(base * 2.2), 1.0); return; }
    if (m > 7.5) {
        float f = nz(vec2(vO.x * 0.6 + vO.z * 0.6, vO.y * 0.12 + uTime * 0.35)).g;
        c = lit(mix(vec3(0.25, 0.62, 0.85), vec3(0.95), smoothstep(0.4, 0.75, f)), n, v, 1.0, 1.0, 0.7, 0.5);
        o = vec4(tone(haze(c, vWp)), 1.0); return;
    }
    float sh = shadowAt(vWp, n);
    if (m > 2.5 && m < 3.5) { base = grain(base, m > 3.2 ? vO.yxz : vO); }
    if (m > 6.5) { float s = nz(vWp.xz * 1.7 + vWp.y).a; base *= 0.95 + 0.08 * nz(vWp.xz * 0.15).r; gloss += 0.0; base += vec3(0.5) * step(0.93, s) * max(0.0, 1.0 - length(vWp - uEye) / 30.0) * step(0.5, fract(s * 37.0 + uTime * 0.4)); }
    c = lit(base, n, v, vCol.a, sh, gloss, m > 6.5 ? 0.5 : 0.25);
    if (m > 3.5 && m < 4.5) { vec3 r = reflect(-v, n); c = base * (env(r) * 1.15 + 0.10) * vCol.a + uSunC * pow(max(dot(r, uSun), 0.0), 60.0) * 1.4 * sh; }
    o = vec4(tone(haze(c, vWp)), 1.0);
}
"""

    /** Fruits : [uKind] choisit l'écorce ; 4e canal : 0 couleur du sommet, 1 écorce, 2 chair. */
    fun fruitFs(shadowN: Int) = HEAD + "#define SHADOW_N $shadowN\n" + LIGHT + """
in vec3 vWp; in vec3 vN; in vec3 vO; in vec4 vCol; in vec4 vMat;
uniform int uKind; uniform float uFade;
out vec4 o;
vec4 lod(vec2 p, float l) { return textureLod(uNoise, p, l); }
void main() {
    vec3 n = normalize(vN); vec3 v = normalize(uEye - vWp);
    if (dot(n, v) < -0.05) n = -n;
    vec3 base = vCol.rgb * vCol.rgb; float gloss = vMat.x; float wrap = 0.25; vec3 sss = vec3(0.0);
    float ao = vCol.a * mix(0.7, 1.0, smoothstep(0.0, 0.9, vWp.y));
    vec3 u = normalize(vO); float ang = atan(vO.z, vO.x) / 6.28318; float lat = u.y;
    if (vMat.w > 1.5) {
        // chair de pastèque : rouge au cœur, liseré blanc, pépins en couronne
        float r = length(vO.xy) / max(vCol.a, 0.01); ao = 1.0;
        float a2 = atan(vO.y, vO.x) / 6.28318;
        base = mix(vec3(0.90, 0.06, 0.09), vec3(0.98, 0.20, 0.20), smoothstep(0.2, 0.8, r));
        base *= 0.86 + 0.28 * lod(vO.xy * 0.9, 0.0).a;
        vec2 cell = vec2(a2 * 13.0, 0.0); float sf = fract(cell.x) - 0.5; float ring = 0.60 + 0.07 * sin(floor(cell.x) * 2.4);
        float seed = length(vec2(sf * 0.42, (r - ring) * 1.0) / vec2(0.055, 0.075));
        base = mix(vec3(0.015, 0.01, 0.01), base, smoothstep(0.8, 1.05, seed));
        base = mix(base, vec3(0.93, 0.97, 0.80), smoothstep(0.86, 0.90, r));
        base = mix(base, vec3(0.25, 0.55, 0.13), smoothstep(0.945, 0.965, r));
        gloss = 1.2; wrap = 0.5; sss = base * 0.16;
    } else if (vMat.w > 0.5) {
        if (uKind == 0) {
            float w1 = lod(vec2(ang * 3.0, lat * 0.45), 0.0).r; float w2 = lod(vec2(ang * 9.0, lat * 1.6), 0.0).g;
            float d = abs(fract(ang * 11.0 + (w1 - 0.5) * 1.3) - 0.5) * 2.0;
            float m = smoothstep(0.42, 0.58, d + (w2 - 0.5) * 0.75);
            vec3 dark = vec3(0.012, 0.105, 0.030); vec3 light = mix(vec3(0.17, 0.46, 0.07), vec3(0.36, 0.62, 0.14), w2);
            base = mix(dark, light, m); base = mix(base, vec3(0.55, 0.62, 0.20), smoothstep(0.93, 1.0, abs(lat)) * 0.7);
            gloss = 1.35;
        } else if (uKind == 1) {
            float c1 = lod(vec2(ang * 5.0, lat * 1.05), 0.0).b; float c2 = lod(vec2(ang * 9.0 + 0.3, lat * 1.9), 0.0).b;
            float net = max(smoothstep(0.78, 0.96, c1), smoothstep(0.86, 0.98, c2) * 0.45);
            float rib = 0.5 + 0.5 * cos(ang * 6.28318 * 10.0);
            base = mix(vec3(0.80, 0.36, 0.06), vec3(0.95, 0.55, 0.13), rib); base = mix(base, vec3(0.50, 0.24, 0.05), pow(1.0 - rib, 5.0) * 0.8);
            base = mix(base, vec3(0.98, 0.82, 0.50), net * 0.8);
            n = bump(n, vWp, net * 0.03 + rib * 0.03, 1.0); gloss = 0.55;
        } else if (uKind == 3) {
            float p1 = ang * 9.0 + lat * 3.2; float p2 = ang * 9.0 - lat * 3.2;
            vec2 f = vec2(fract(p1), fract(p2)) - 0.5; float d = max(abs(f.x), abs(f.y)) * 2.0;
            float dome = 1.0 - d * d;
            base = mix(vec3(0.42, 0.17, 0.02), vec3(0.98, 0.56, 0.05), smoothstep(0.0, 0.55, dome));
            base = mix(base, vec3(0.35, 0.42, 0.06), smoothstep(0.25, -0.75, lat) * 0.0 + smoothstep(0.55, 0.95, lat) * 0.5);
            base = mix(vec3(0.20, 0.09, 0.02), base, smoothstep(0.05, 0.16, length(f)));
            n = bump(n, vWp, sqrt(max(dome, 0.0)) * 0.10, 1.0); gloss = 0.9;
        } else if (uKind == 4) {
            float fb = lod(vec2(ang * 14.0, lat * 0.5), 0.0).g; float fb2 = lod(vec2(ang * 34.0, lat * 0.8), 0.0).a;
            base = mix(vec3(0.13, 0.055, 0.02), vec3(0.50, 0.28, 0.12), fb * 0.7 + fb2 * 0.4);
            base = mix(base, vec3(0.58, 0.38, 0.18), smoothstep(0.7, 1.0, abs(lat)) * 0.6);
            n = bump(n, vWp, (fb + fb2) * 0.03, 1.0); gloss = 0.35;
        } else {
            // raisin (2) : pruine mate, lumière qui traverse
            float bl = lod(u.xy * 0.6 + u.z * 0.4, 0.0).r;
            base = mix(vec3(0.17, 0.02, 0.32), vec3(0.42, 0.10, 0.60), bl); base = mix(base, vec3(0.55, 0.42, 0.75), pow(1.0 - max(dot(n, v), 0.0), 2.0) * 0.35);
            sss = vec3(0.30, 0.03, 0.32) * (0.25 + 0.9 * pow(max(dot(-v, uSun), 0.0), 2.0)); wrap = 0.4; gloss = 1.25;
        }
    }
    float sh = shadowAt(vWp, n);
    vec3 c = lit(base, n, v, ao, sh, gloss, wrap) + sss * uSunC;
    o = vec4(tone(haze(c, vWp)) * uFade, uFade);
}
"""

    // ------------------------------------------------------------------ sol
    fun groundVs() = HEAD + """
layout(location=0) in vec3 aPos; uniform mat4 uVP; uniform float uY;
out vec3 vWp;
void main() { vWp = vec3(aPos.x, aPos.y + uY, aPos.z); gl_Position = uVP * vec4(vWp, 1.0); }
"""
    fun groundFs(shadowN: Int) = HEAD + "#define SHADOW_N $shadowN\n" + LIGHT + """
in vec3 vWp; uniform int uKind;
out vec4 o;
void main() {
    vec2 p = vWp.xz; vec3 v = normalize(uEye - vWp); float dist = length(uEye - vWp);
    vec3 n = vec3(0.0, 1.0, 0.0); vec3 c;
    float near = exp(-dist * 0.045);
    if (uKind == 0) {
        float a = nz(p * 0.021).r; float b = nz(p * 0.11).g; float f = nz(p * 0.9).a;
        vec3 base = mix(vec3(0.105, 0.30, 0.030), vec3(0.24, 0.47, 0.055), a * 0.75 + b * 0.35);
        base *= mix(1.0, 0.62 + 0.75 * f, near);
        // l'allée un peu plus claire entre la fronde et la tour
        base = mix(base, base * vec3(1.18, 1.10, 0.95), smoothstep(6.0, 1.5, abs(p.x) + (b - 0.5) * 3.0) * smoothstep(24.0, 12.0, abs(p.y - 5.0)));
        c = lit(base, n, v, 1.0, shadowAt(vWp, n), 0.0, 0.2);
    } else if (uKind == 1) {
        float w = nz(p * 0.03 + 0.2).r; float shore = -13.0 - 3.0 * sin(p.x * 0.09) - (w - 0.5) * 5.0 + 0.6 * sin(uTime * 0.7);
        float d = shore - p.y;                                   // > 0 : dans l'eau
        float g = nz(p * 0.7).a; float rip = nz(vec2(p.x * 0.10 + w * 0.6, p.y * 0.55)).g;
        vec3 sand = mix(vec3(0.80, 0.60, 0.34), vec3(0.93, 0.77, 0.50), w * 0.6 + rip * 0.5) * (0.90 + 0.2 * mix(0.5, g, near));
        n = normalize(vec3((rip - 0.5) * 0.35 * near, 1.0, (w - 0.5) * 0.3));
        sand *= mix(1.0, 0.62, smoothstep(-2.6, -0.2, d));
        vec3 cs = lit(sand, n, v, 1.0, shadowAt(vWp, vec3(0.0, 1.0, 0.0)), smoothstep(-2.0, 0.0, d) * 0.6, 0.25);
        // la mer
        vec2 q = p * 0.045; vec4 w1 = nz(q + uTime * vec2(0.006, 0.011)); vec4 w2 = nz(q * 2.7 - uTime * vec2(0.013, 0.007));
        vec3 wn = normalize(vec3((w1.r - 0.5) * 0.5 + (w2.g - 0.5) * 0.35, 1.0, (w1.g - 0.5) * 0.5 + (w2.r - 0.5) * 0.35));
        float deep = smoothstep(0.0, 34.0, d);
        vec3 wat = mix(vec3(0.16, 0.68, 0.62), vec3(0.015, 0.21, 0.42), deep);
        float fr = 0.04 + 0.75 * pow(1.0 - max(dot(wn, v), 0.0), 4.0);
        vec3 cw = wat * (uAmb * 0.75 + uSunC * 0.42) + env(reflect(-v, wn)) * fr + uSunC * pow(max(dot(reflect(-v, wn), uSun), 0.0), 180.0) * 2.2;
        float foam = smoothstep(0.55, 0.85, w2.b + 0.55 * exp(-abs(d - 0.5) * 1.3)) * exp(-max(d, 0.0) * 0.10);
        cw = mix(cw, vec3(0.95), clamp(foam, 0.0, 0.9) * 0.8);
        c = mix(cs, cw, smoothstep(-0.05, 0.6, d));
    } else if (uKind == 2) {
        float a = nz(p * 0.025).r; float b = nz(p * 0.13).g; float s = nz(p * 1.3).a;
        n = normalize(vec3((a - 0.5) * 0.7 + (b - 0.5) * 0.4, 1.0, (nz(p * 0.03 + 0.4).r - 0.5) * 0.7));
        vec3 base = mix(vec3(0.66, 0.77, 0.92), vec3(0.94, 0.96, 1.0), 0.35 + a * 0.6);
        c = lit(base, n, v, 1.0, shadowAt(vWp, vec3(0.0, 1.0, 0.0)), 0.10, 0.45);
        float gl = nz(p * 2.6 + v.xz * 0.35).a; c += vec3(1.0, 0.97, 0.9) * smoothstep(0.86, 0.95, gl) * near * 1.4;
    } else {
        // mer de nuages, très bas sous l'île
        vec2 q = p * 0.010 + uTime * vec2(0.0012, 0.0004);
        float a = nz(q).r * 0.62 + nz(q * 3.1).g * 0.30; float a2 = nz(q + vec2(0.012, 0.010)).r * 0.62 + nz(q * 3.1 + vec2(0.012, 0.010)).g * 0.30;
        float l = clamp((a - a2) * 5.0 + 0.55, 0.0, 1.0);
        vec3 lo = mix(uZen, uHor, 0.55) * 0.75; vec3 hi = uSunC * 0.42 + uHor * 0.55;
        c = mix(lo, hi, l * smoothstep(0.25, 0.65, a) * 0.85 + 0.15);
    }
    o = vec4(tone(haze(c, vWp)), 1.0);
}
"""

    // ------------------------------------------------------------------ herbe
    fun grassVs(shadowN: Int) = HEAD + "#define VERTEX\n#define SHADOW_N $shadowN\n" + LIGHT + """
layout(location=0) in vec2 aT;                       /* x : côté (-1..1), y : hauteur (0..1) */
layout(location=1) in vec4 iPos;                     /* x, z, hauteur, angle */
layout(location=2) in vec4 iCol;                     /* couleur, penché */
uniform mat4 uVP; uniform float uPart;
out vec3 vC;
void main() {
    float t = aT.y; float h = iPos.z; float ca = cos(iPos.w); float sa = sin(iPos.w);
    float w = 0.028 + 0.03 * h;
    float wind = sin(uTime * 1.8 + iPos.x * 0.45 + iPos.y * 0.3) * 0.5 + sin(uTime * 3.1 + iPos.x * 1.1) * 0.22;
    vec2 lean = vec2(-sa, ca) * iCol.a * h * 0.7 + vec2(1.0, 0.25) * wind * h * 0.22;
    vec3 p = vec3(iPos.x + ca * aT.x * w * (1.0 - t * t), h * t * (1.0 - 0.18 * iCol.a), iPos.y + sa * aT.x * w * (1.0 - t * t));
    p.xz += lean * t * t;
    float sh = shadowAt(vec3(iPos.x, h * 0.4, iPos.y), vec3(0.0, 1.0, 0.0));
    vec3 v = normalize(uEye - p);
    vec3 n = normalize(vec3(-sa * 0.35 * aT.x, 1.0, ca * 0.35));
    vec3 base = iCol.rgb * iCol.rgb * mix(0.35, 1.25, t);
    vec3 c = base * (uSunC * (0.25 + 0.75 * max(dot(n, uSun), 0.0)) * sh + mix(uGnd, uAmb, 0.8) * mix(0.55, 1.0, t));
    c += base * uSunC * sh * pow(max(dot(-v, uSun), 0.0), 3.0) * t * 1.6;
    vC = haze(c, p);
    gl_Position = uVP * vec4(p, 1.0);
}
"""
    fun grassFs() = HEAD + """
in vec3 vC; out vec4 o;
void main() { o = vec4(pow(1.0 - exp(-vC * 1.28), vec3(0.4545)), 1.0); }
"""

    // ------------------------------------------------------------------ ciel
    fun skyVs() = HEAD + """
layout(location=0) in vec2 aPos; uniform vec3 uR; uniform vec3 uU; uniform vec3 uF; uniform vec2 uTan; uniform vec2 uShift;
out vec3 vD;
void main() { vD = uF + uR * (aPos.x - uShift.x) * uTan.x + uU * (aPos.y - uShift.y) * uTan.y; gl_Position = vec4(aPos, 0.99999, 1.0); }
"""
    fun skyFs() = HEAD + "#define SHADOW_N 1024\n" + LIGHT + """
in vec3 vD; uniform float uCloud; uniform float uNight; uniform float uRainbow;
out vec4 o;
void main() {
    vec3 d = normalize(vD);
    vec3 c = mix(uHor, uZen, pow(clamp(d.y * 1.9, 0.0, 1.0), 0.70));
    float s = max(dot(d, uSun), 0.0);
    c += uSunC * (pow(s, 900.0) * 3.0 * (1.0 - uNight) + pow(s, 24.0) * 0.16 + pow(s, 5.0) * 0.10);
    if (d.y > 0.0) {
        // voiles de nuages, projetés sur un plafond
        vec2 q = d.xz / (d.y + 0.16) * 0.11 + uTime * vec2(0.0011, 0.0);
        float a = nz(q).r * 0.6 + nz(q * 2.7).g * 0.32; float b = nz(q + uSun.xz * 0.02).r * 0.6 + nz(q * 2.7 + uSun.xz * 0.02).g * 0.32;
        float k = smoothstep(0.46, 0.72, a) * smoothstep(0.02, 0.22, d.y) * uCloud;
        c = mix(c, uSunC * 0.36 + uHor * 0.5 + clamp((a - b) * 3.0, -0.15, 0.25), k * 0.75);
        if (uNight > 0.0) {
            // aurores : rideaux verts et roses qui ondulent
            vec2 r = d.xz / (d.y + 0.35);
            float w = nz(vec2(r.x * 0.10 + uTime * 0.004, r.y * 0.05)).r; float w2 = nz(vec2(r.x * 0.45 + w + uTime * 0.010, 0.3)).g;
            float band = exp(-pow((r.y + 0.75 + (w - 0.5) * 1.8) * 1.6, 2.0));
            vec3 au = mix(vec3(0.05, 0.95, 0.50), vec3(0.75, 0.20, 0.95), smoothstep(0.15, 0.75, d.y + (w - 0.5) * 0.5));
            c += au * band * (0.25 + 0.95 * w2) * smoothstep(0.04, 0.22, d.y) * uNight * 0.75;
            vec2 g = r * 26.0; vec2 id = floor(g); float h = fract(sin(dot(id, vec2(127.1, 311.7))) * 43758.5);
            c += vec3(1.0, 0.96, 0.9) * step(0.94, h) * smoothstep(0.10, 0.0, length(fract(g) - 0.5)) * (0.6 + 0.4 * sin(uTime * 2.0 + h * 90.0)) * uNight * 1.4;
        }
    }
    if (uRainbow > 0.0) {
        float a = acos(clamp(dot(d, normalize(vec3(0.42, -0.10, -1.0))), -1.0, 1.0));
        float t = (a - 0.56) / 0.085;
        if (t > 0.0 && t < 1.0 && d.y > -0.05) {
            vec3 rb = clamp(abs(fract((1.0 - t) * 0.80 + vec3(0.0, 0.667, 0.333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
            c = mix(c, c * 0.6 + rb * 0.75, sin(t * 3.14159) * 0.42 * smoothstep(-0.05, 0.1, d.y) * uRainbow);
        }
    }
    c = tone(c) + (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    o = vec4(c, 1.0);
}
"""

    // ------------------------------------------------------------------ corde de la fronde : un tube le long d'une courbe
    fun ropeVs() = HEAD + """
layout(location=0) in vec2 aT;                       /* x : le long (0..1), y : tour (0..1) */
uniform mat4 uVP; uniform vec3 uA; uniform vec3 uB; uniform vec3 uC; uniform float uRad;
out vec3 vWp; out vec3 vN; out vec2 vT;
void main() {
    float t = aT.x; vec3 p = mix(mix(uA, uB, t), mix(uB, uC, t), t);
    vec3 d = normalize(mix(uB - uA, uC - uB, t) + vec3(0.0, 1e-4, 0.0));
    vec3 s = normalize(cross(d, abs(d.y) > 0.95 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0))); vec3 u = cross(s, d);
    float a = aT.y * 6.28318; vN = s * cos(a) + u * sin(a); vWp = p + vN * uRad; vT = vec2(t * length(uC - uA), aT.y);
    gl_Position = uVP * vec4(vWp, 1.0);
}
"""
    fun ropeFs(shadowN: Int) = HEAD + "#define SHADOW_N $shadowN\n" + LIGHT + """
in vec3 vWp; in vec3 vN; in vec2 vT; out vec4 o;
void main() {
    vec3 n = normalize(vN); vec3 v = normalize(uEye - vWp);
    float tw = fract(vT.x * 6.0 + vT.y * 2.0); float h = sin(tw * 3.14159);
    vec3 base = mix(vec3(0.38, 0.24, 0.10), vec3(0.86, 0.68, 0.40), h);
    vec3 c = lit(base, n, v, 0.6 + 0.4 * h, shadowAt(vWp, n), 0.25, 0.3);
    o = vec4(tone(haze(c, vWp)), 1.0);
}
"""

    // ------------------------------------------------------------------ vignettes : gouttes, confettis, anneaux, taches…
    fun fxVs() = HEAD + """
layout(location=0) in vec2 aQ;
layout(location=1) in vec4 iPos; layout(location=2) in vec4 iAxis; layout(location=3) in vec4 iCol; layout(location=4) in float iKind;
uniform mat4 uVP; uniform vec3 uR; uniform vec3 uU; uniform vec3 uEye2;
out vec2 vQ; out vec4 vCol; out vec3 vWp; out vec3 vN; flat out float vK;
void main() {
    vec3 r = uR; vec3 u = uU; float s = iPos.w; vN = normalize(uEye2 - iPos.xyz);
    int k = int(iKind + 0.5);
    float ca = cos(iAxis.w); float sa = sin(iAxis.w);
    if (k == 6) {                                    /* traînée : allongée le long de l'axe */
        vec3 a = iAxis.xyz; vec3 sd = normalize(cross(a, vN) + vec3(1e-5)); r = a / max(s, 1e-4); u = sd;
    } else if (k == 3 || k == 10 || k == 5 || k == 9) {
        vec3 n = normalize(iAxis.xyz + vec3(1e-5)); vec3 t = normalize(cross(n, abs(n.y) > 0.9 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0))); vec3 b = cross(n, t);
        r = t * ca + b * sa; u = b * ca - t * sa; vN = n; if (k == 3) u *= 0.6;
    } else if (k == 2) { r = uR * ca + uU * sa; u = uU * ca - uR * sa; }
    vWp = iPos.xyz + (r * aQ.x + u * aQ.y) * s;
    vQ = aQ; vCol = iCol; vK = iKind;
    gl_Position = uVP * vec4(vWp, 1.0);
}
"""
    fun fxFs(shadowN: Int) = HEAD + "#define SHADOW_N $shadowN\n" + LIGHT + """
in vec2 vQ; in vec4 vCol; in vec3 vWp; in vec3 vN; flat in float vK; uniform vec3 uR; uniform vec3 uU;
out vec4 o;
void main() {
    int k = int(vK + 0.5); float r = length(vQ); vec3 base = vCol.rgb * vCol.rgb; float a = vCol.a; vec3 v = normalize(uEye - vWp);
    if (k == 0 || k == 7) {
        if (r > 1.0) discard;
        vec3 n = normalize(uR * vQ.x + uU * vQ.y + v * sqrt(1.0 - r * r));
        vec3 c = k == 0 ? lit(base, n, v, 1.0, 1.0, 1.6, 0.6) + base * 0.35 * uSunC : mix(vec3(0.85, 0.88, 0.95), vec3(1.5), 0.5 + 0.5 * n.y);
        float e = smoothstep(1.0, 0.86, r); o = vec4(tone(c) * a * e, a * e);
    } else if (k == 1) {
        float s = nz(vQ * 0.22 + vCol.rg).r; float e = smoothstep(1.0, 0.15, r + (s - 0.5) * 0.7) * a;
        o = vec4(tone(base * (uSunC * 0.55 + uAmb * 0.7)) * e, e);
    } else if (k == 2) {
        float st = max(0.0, 1.0 - r) * (0.10 / (abs(vQ.x) + 0.05) + 0.10 / (abs(vQ.y) + 0.05)) * 0.55 + pow(max(0.0, 1.0 - r * 1.6), 2.0);
        o = vec4(vCol.rgb * clamp(st, 0.0, 1.6) * a, 0.0);
    } else if (k == 3 || k == 10) {
        if (k == 10 && abs(vQ.x) * 1.2 + abs(vQ.y) * 0.8 > 0.95) discard;
        vec3 n = dot(vN, v) < 0.0 ? -vN : vN;
        o = vec4(tone(lit(base, n, v, 1.0, 1.0, 0.8, 0.5)) * a, a);
    } else if (k == 4) {
        float e = smoothstep(0.62, 0.86, r) * smoothstep(1.0, 0.90, r) * a; o = vec4(vCol.rgb * e, e * 0.35);
    } else if (k == 5) {
        float s = nz(vQ * 0.17 + vCol.gb * 0.7 + vWp.xz * 0.01).r; float e = smoothstep(0.02, 0.12, 0.86 - r - (s - 0.5) * 1.1) * a;
        vec3 c = lit(base, vec3(0.0, 1.0, 0.0), v, 1.0, shadowAt(vWp, vec3(0.0, 1.0, 0.0)), 1.3, 0.3); o = vec4(tone(c) * e, e);
    } else if (k == 6) {
        float e = (1.0 - vQ.y * vQ.y) * smoothstep(-1.0, 0.7, vQ.x) * smoothstep(1.0, 0.8, vQ.x) * a; o = vec4(vCol.rgb * e, e * 0.6);
    } else if (k == 8) {
        float e = smoothstep(1.0, 0.2, r) * a; o = vec4(vCol.rgb * e, e);
    } else {
        // cible : deux anneaux et un point, bordés de blanc
        float ringA = smoothstep(0.10, 0.06, abs(r - 0.84)); float dotA = smoothstep(0.30, 0.25, r);
        float edge = max(smoothstep(0.17, 0.13, abs(r - 0.84)), smoothstep(0.38, 0.33, r));
        vec3 c = mix(vec3(1.0), vCol.rgb, max(ringA, dotA)); o = vec4(c * edge * a, edge * a);
    }
}
"""
}
