package com.goodbrainrot.app.ui.bubbles

// ===========================================================================
// « Les bulles » — shaders GLSL ES 1.00 (OpenGL ES 2.0).
//
// Tout est procédural : aucun fichier image. Une seule texture de bruit 256 x 256 (fabriquée au
// démarrage) sert de générateur : R et V = bruit de valeur lissé (16 mailles par répétition),
// B et A = bruit blanc (tirages par case : étoiles, étoile filante, tramage anti-bandes).
//
// Les décors sont dessinés à résolution réduite dans une texture ; les bulles relisent cette
// texture pour la réfraction et les reflets (une mini-image du décor dans chaque bulle).
// ===========================================================================

internal object BubblesShaders {

    const val PRECISION = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
"""

    /** Rectangle plein cadre ; [uInset] réserve une marge autour de la zone utile (ombre des cartes du menu). */
    const val SCENE_VS = """
attribute vec2 aPos;
uniform vec2 uInset;
uniform float uFlip;
varying vec2 vUv;
void main() {
    vec2 uv = aPos * 0.5 + 0.5;
    vUv = (uv - uInset) / (1.0 - 2.0 * uInset);
    gl_Position = vec4(aPos * uFlip, 0.0, 1.0);
}
"""

    const val SCENE_HEAD = PRECISION + """
uniform sampler2D uNoise;
uniform float uTime;
uniform vec2 uSize;
uniform vec3 uCard;
uniform float uWon;
varying vec2 vUv;

float nR(vec2 p) { return texture2D(uNoise, p).r; }
float nG(vec2 p) { return texture2D(uNoise, p).g; }
float fbm(vec2 p) {
    float s = 0.5 * nR(p);
    s += 0.25 * nG(p * 2.03 + vec2(0.31, 0.17));
    s += 0.125 * nR(p * 4.07 + vec2(0.73, 0.52));
    s += 0.0625 * nG(p * 8.11 + vec2(0.11, 0.87));
    return s * 1.0667;
}
// émerveillement : 0 → 1 quand le palier k (1 à 5) est atteint
float wk(float k) { return smoothstep(k - 1.0, k, uWon); }
vec3 bowHue(float x) { return clamp(0.55 + 0.55 * cos(6.2832 * (x * 0.80 + vec3(0.0, 0.33, 0.67))), 0.0, 1.0); }
// arc-en-ciel : anneau de centre c, de rayon r et d'épaisseur w ; rend la couleur et la force
vec4 bow(vec2 p, vec2 c, float r, float w) {
    float x = (length(p - c) - r) / w;
    float m = smoothstep(0.0, 0.22, x) * smoothstep(1.0, 0.78, x);
    return vec4(bowHue(1.0 - x), m);
}
// coins arrondis + ombre portée (cartes du menu) ; en plein écran : rayon 0, opacité 1
vec4 finish(vec3 col) {
    vec2 q = abs(vUv - 0.5) * uSize - (0.5 * uSize - vec2(uCard.x));
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uCard.x;
    float inside = clamp(0.5 - d, 0.0, 1.0);
    float sh = 0.40 * exp(-max(d, 0.0) / max(uCard.y, 1.0)) * (1.0 - inside) * step(0.5, uCard.y);
    return vec4(col * inside, inside + sh) * uCard.z;
}
"""

    /** Étoiles qui scintillent : une par case d'une grille de n cases, si le tirage dépasse thr ; rad = rayon. */
    const val STARS = """
float starLayer(vec2 p, float n, float thr, float rad) {
    vec2 g = p * n;
    vec2 id = floor(g);
    vec2 f = g - id;
    vec4 h = texture2D(uNoise, (id + 0.5) / 256.0);
    vec4 h2 = texture2D(uNoise, (id + vec2(37.5, 101.5)) / 256.0);
    vec2 c = 0.2 + 0.6 * vec2(h.b, h.a);
    float tw = 0.65 + 0.35 * sin(uTime * (1.0 + 3.0 * h2.a) + h2.a * 40.0);
    return step(thr, h2.b) * tw * smoothstep(rad, 0.0, length(f - c)) * (0.45 + 0.55 * h2.a);
}
"""

    /** Niveau Bébé — lagon : rayons de lumière, récif, sable à caustiques, algues qui ondulent. */
    const val LAGOON_FS = SCENE_HEAD + """
void main() {
    float asp = uSize.x / uSize.y;
    float y = vUv.y;
    vec2 p = vec2(vUv.x * asp, y);
    float t = uTime;

    vec3 col = mix(vec3(0.02, 0.17, 0.42), vec3(0.03, 0.50, 0.72), smoothstep(0.0, 0.62, y));
    col = mix(col, vec3(0.40, 0.90, 0.86), smoothstep(0.50, 1.02, y) * 0.9);

    vec2 sp = vec2(asp * (0.42 + 0.06 * sin(t * 0.05)), 1.12);
    float gl = exp(-length((p - sp) * vec2(1.0, 1.5)) * 2.2);
    col += vec3(0.42, 0.56, 0.46) * gl;

    vec2 dv = p - vec2(sp.x, 1.7);
    float a = dv.x / max(-dv.y, 0.05);
    float r1 = nR(vec2(a * 0.30 + t * 0.0035, 0.13 + t * 0.005));
    float r2 = nG(vec2(a * 0.71 - t * 0.0050, 0.61 + t * 0.004));
    float rays = smoothstep(0.42, 0.80, r1) * 0.65 + smoothstep(0.50, 0.85, r2) * 0.40;
    rays *= smoothstep(0.02, 0.90, y) * (0.55 + 0.45 * y);
    vec3 rayC = mix(vec3(0.40, 0.80, 0.70), bowHue(fract(a * 0.9 + t * 0.01)) * 0.95, 0.75 * wk(4.0));
    col += rayC * rays * (0.45 + 0.30 * wk(1.0) + 0.15 * wk(4.0));
    // cinquième palier : la surface devient rose et or
    col = mix(col, vec3(1.00, 0.72, 0.62), wk(5.0) * smoothstep(0.55, 1.05, y) * 0.55);

    vec2 cp = vec2(p.x, y * 3.2);
    float c1 = nR(cp * 0.55 + vec2(t * 0.010, t * 0.007));
    float c2 = nG(cp * 0.55 + vec2(-t * 0.008, t * 0.009) + vec2(0.37, 0.11));
    float caus = pow(clamp(1.0 - abs(c1 - c2) * 4.5, 0.0, 1.0), 5.0);

    float reef = 0.17 + 0.15 * nR(vec2(p.x * 0.26 + 0.37, 0.31)) + 0.04 * nG(vec2(p.x * 0.80, 0.77));
    float reefM = smoothstep(reef + 0.004, reef - 0.004, y);
    vec3 reefC = mix(vec3(0.02, 0.27, 0.47), col, 0.42) + vec3(0.10, 0.22, 0.20) * caus * 0.35;
    col = mix(col, reefC, reefM);

    float weedB = 0.0;
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        float bx = fract(fi * 0.447 + 0.31) * asp;
        float bh = 0.20 + 0.12 * fract(fi * 0.618 + 0.55);
        float yy = (y - 0.05) / bh;
        float sway = sin(t * 0.6 + fi * 2.3 + yy * 2.0) * 0.022 * yy * yy;
        float wd = (0.011 - 0.008 * yy) * (1.0 + 0.3 * sin(yy * 14.0 + fi));
        float m = smoothstep(wd, wd - 0.004, abs(p.x - bx - sway)) * step(0.0, yy) * smoothstep(1.0, 0.92, yy);
        weedB = max(weedB, m);
    }
    col = mix(col, mix(vec3(0.03, 0.30, 0.44), col, 0.35), weedB);

    // deuxième palier : des coraux de toutes les couleurs poussent au pied du récif
    float grow = wk(2.0);
    if (grow > 0.0) for (int i = 0; i < 7; i++) {
        float fi = float(i);
        vec2 cc = vec2((fi + 0.5 + 0.6 * sin(fi * 7.3)) / 7.0 * asp, 0.085 + 0.02 * sin(fi * 3.7));
        vec2 q = p - cc;
        float R = (0.075 + 0.045 * fract(fi * 0.618 + 0.3)) * grow * min(1.0, 0.55 + 0.45 * asp);
        float an = atan(q.x, q.y + 0.004);
        float r = length(q);
        float edge = R * (0.86 + 0.10 * cos(an * 9.0 + fi) + 0.05 * sin(t * 0.8 + an * 3.0 + fi));
        float fan = 0.55 + 0.45 * smoothstep(-0.2, 0.7, cos(an * 26.0 + sin(r * 60.0) * 0.8));
        float m = smoothstep(edge, edge - 0.006, r) * step(-0.05, q.y);
        vec3 cor = mix(vec3(1.00, 0.36, 0.48), vec3(1.00, 0.66, 0.26), fract(fi * 0.41));
        cor = mix(cor, vec3(0.74, 0.42, 1.00), step(0.66, fract(fi * 0.29 + 0.2)));
        cor *= 0.50 + 0.60 * r / max(R, 0.001);
        cor += vec3(1.00, 0.85, 0.70) * smoothstep(edge - 0.018, edge - 0.004, r) * (0.25 + 0.35 * wk(3.0));
        col = mix(col, mix(col, cor, 0.55 + 0.45 * fan), m * 0.95);
    }

    float fl = 0.080 + 0.06 * nR(vec2(p.x * 0.17 + 0.11, 0.57)) + 0.010 * sin(p.x * 9.0 + 0.7);
    float flM = smoothstep(fl + 0.004, fl - 0.004, y);
    vec3 sand = mix(vec3(0.16, 0.42, 0.56), vec3(0.50, 0.76, 0.70), smoothstep(fl - 0.11, fl, y));
    sand += vec3(0.45, 0.60, 0.45) * caus * 0.55;
    col = mix(col, sand, flM);

    float weed = 0.0;
    for (int i = 0; i < 11; i++) {
        float fi = float(i);
        float bx = (fract(fi * 0.381 + 0.07) + 0.035 * sin(fi * 5.1)) * asp;
        float bh = 0.10 + 0.19 * fract(fi * 0.618 + 0.21);
        float yy = (y - 0.012) / bh;
        float sway = sin(t * 0.7 + fi * 1.9 + yy * 2.2) * 0.034 * yy * yy + sin(yy * 7.0 + fi * 2.0 + t * 0.9) * 0.007 * yy;
        float wd = 0.0085 * (1.0 - yy * yy * 0.85) + 0.0015;
        float m = smoothstep(wd, wd - 0.004, abs(p.x - bx - sway)) * step(0.0, yy) * smoothstep(1.0, 0.9, yy);
        weed = max(weed, m);
    }
    vec3 weedC = mix(vec3(0.01, 0.20, 0.30), vec3(0.06, 0.48, 0.42), smoothstep(0.04, 0.30, y));
    // troisième palier : les algues s'illuminent de proche en proche
    weedC += vec3(0.25, 0.95, 0.70) * wk(3.0) * smoothstep(0.05, 0.28, y) * (0.40 + 0.35 * sin(t * 1.6 + p.x * 9.0));
    col = mix(col, weedC, weed * 0.94);

    float sy = 0.962 + 0.010 * sin(p.x * 11.0 + t * 0.8) + 0.007 * sin(p.x * 23.0 - t * 1.3);
    float above = smoothstep(sy - 0.004, sy + 0.004, y);
    float shim = nR(vec2(p.x * 0.6 + t * 0.02, y * 2.5 - t * 0.015));
    col += vec3(0.50, 0.70, 0.60) * smoothstep(0.07, 0.0, sy - y) * (1.0 - above) * (0.35 + 0.65 * shim);
    col = mix(col, vec3(0.78, 0.97, 0.94) + 0.2 * shim, above * 0.85);

    gl_FragColor = finish(col);
}
"""

    /** Niveau Enfant — ciel du soir : soleil bas, nuages éclairés par en dessous, collines en plans successifs. */
    const val SUNSET_FS = SCENE_HEAD + STARS + """
void main() {
    float asp = uSize.x / uSize.y;
    float y = vUv.y;
    vec2 p = vec2(vUv.x * asp, y);
    float t = uTime;

    vec3 col = mix(vec3(1.00, 0.80, 0.50), vec3(0.99, 0.56, 0.47), smoothstep(0.16, 0.40, y));
    col = mix(col, vec3(0.70, 0.40, 0.63), smoothstep(0.36, 0.64, y));
    col = mix(col, vec3(0.25, 0.26, 0.58), smoothstep(0.58, 1.0, y));

    vec2 sun = vec2(asp * 0.62, 0.245);
    float sd = length(p - sun);
    col += vec3(1.00, 0.62, 0.30) * exp(-sd * 5.5) * 0.55;
    col += vec3(1.00, 0.85, 0.55) * exp(-sd * 16.0) * 0.60;
    // quatrième palier : les premières étoiles ; cinquième : le soleil lance de longs rayons
    if (uWon > 3.0) col += vec3(1.0, 0.95, 0.85) * smoothstep(0.50, 0.80, y) * wk(4.0) * (starLayer(p, 26.0, 0.45, 0.075) + starLayer(p + 3.7, 10.0, 0.55, 0.080) * 1.2);
    float sa = atan(p.y - sun.y, p.x - sun.x);
    col += vec3(1.00, 0.72, 0.38) * wk(5.0) * smoothstep(0.1, 0.9, 0.5 + 0.5 * sin(sa * 16.0 + t * 0.25)) * exp(-sd * 1.7) * 0.34;
    col += vec3(1.00, 0.45, 0.42) * wk(1.0) * exp(-sd * 2.4) * 0.22;
    col = mix(col, vec3(1.00, 0.97, 0.84), smoothstep(0.062, 0.056, sd));

    vec2 cp = vec2(p.x * 0.24 + t * 0.0040, y * 0.50 + 0.3);
    float warp = nG(cp * 0.7 + 0.21) - 0.5;
    vec2 cw = cp + vec2(warp * 0.07, warp * 0.04);
    float d1 = fbm(cw);
    float band = smoothstep(0.28, 0.55, y) * (1.0 - 0.45 * smoothstep(0.86, 1.0, y));
    float dens = smoothstep(0.47, 0.66, d1 * (0.70 + 0.42 * band));
    vec2 ld = normalize(sun - p) * 0.030;
    float d2 = fbm(cw + vec2(ld.x * 0.24, ld.y * 0.50));
    float lit = clamp(0.5 + (d1 - d2) * 7.0, 0.0, 1.0);
    vec3 shade = mix(vec3(0.56, 0.34, 0.55), vec3(0.34, 0.29, 0.58), smoothstep(0.45, 1.0, y));
    vec3 cloud = mix(shade, vec3(1.00, 0.80, 0.62), lit);
    cloud += vec3(1.00, 0.55, 0.25) * exp(-sd * 3.0) * 0.35;
    col = mix(col, cloud, dens * 0.93);

    float st = fbm(vec2(p.x * 0.12 - t * 0.0020, y * 1.4 + 0.7));
    float sm = smoothstep(0.50, 0.68, st) * smoothstep(0.20, 0.30, y) * smoothstep(0.50, 0.36, y);
    col = mix(col, vec3(1.00, 0.72, 0.54), sm * 0.55);

    // troisième palier : un arc-en-ciel enjambe les collines
    if (uWon > 2.0) {
        vec4 rb = bow(p, vec2(asp * 0.40, 0.10), 0.36 + 0.16 * min(asp, 1.2), 0.085);
        col = mix(col, mix(col, vec3(1.0), 0.15) * 0.55 + rb.rgb * 0.62, rb.a * 0.62 * wk(3.0));
    }

    float h1 = 0.200 + 0.080 * nR(vec2(p.x * 0.24 + 0.21, 0.13)) + 0.020 * nG(vec2(p.x * 0.70, 0.40));
    vec3 hc1 = mix(vec3(0.74, 0.38, 0.50), vec3(0.95, 0.56, 0.48), smoothstep(h1 - 0.05, h1, y));
    col = mix(col, hc1, smoothstep(h1 + 0.003, h1 - 0.003, y));
    float h2 = 0.130 + 0.090 * nG(vec2(p.x * 0.31 + 0.55, 0.71)) + 0.014 * nR(vec2(p.x * 1.10, 0.20));
    vec3 hc2 = mix(vec3(0.44, 0.20, 0.42), vec3(0.66, 0.32, 0.46), smoothstep(h2 - 0.05, h2, y));
    col = mix(col, hc2, smoothstep(h2 + 0.003, h2 - 0.003, y));
    float h3 = 0.055 + 0.085 * nR(vec2(p.x * 0.27 + 0.83, 0.37)) + 0.010 * nG(vec2(p.x * 1.6, 0.61));
    vec3 hc3 = mix(vec3(0.20, 0.09, 0.27), vec3(0.34, 0.15, 0.34), smoothstep(h3 - 0.05, h3, y));
    col = mix(col, hc3, smoothstep(h3 + 0.003, h3 - 0.003, y));
    // deuxième palier : des lucioles s'allument dans les collines
    if (uWon > 1.0) col += vec3(1.00, 0.80, 0.35) * wk(2.0) * smoothstep(h2 + 0.02, h2 - 0.02, y)
        * (starLayer(p + 1.3, 22.0, 0.55, 0.20) * 0.75 + starLayer(p + vec2(0.4 + 0.004 * sin(t), 5.0), 9.0, 0.45, 0.13) * 1.1);

    gl_FragColor = finish(col);
}
"""

    /** Niveau Expert — nuit polaire : étoiles qui scintillent, lune, aurores, montagnes enneigées, lac miroir. */
    const val AURORA_FS = SCENE_HEAD + STARS + """
float ridge(float n) { return 1.0 - abs(2.0 * n - 1.0); }
void main() {
    float asp = uSize.x / uSize.y;
    float sy = vUv.y;
    vec2 p = vec2(vUv.x * asp, sy);
    float t = uTime;
    float lakeY = 0.15;
    float refl = step(sy, lakeY);
    float dd = max(lakeY - sy, 0.0);
    p.y = mix(sy, lakeY + dd * 3.0, refl);
    p.x += refl * (sin(dd * 240.0 + t * 1.5) * 0.003 * (0.3 + dd * 9.0) + (nR(vec2(p.x * 0.4, dd * 3.0 + t * 0.02)) - 0.5) * 0.02);
    float y = p.y;

    vec3 col = mix(vec3(0.05, 0.15, 0.29), vec3(0.015, 0.03, 0.11), smoothstep(0.15, 0.85, y));

    // quatrième palier : la Voie lactée traverse le ciel
    if (uWon > 3.0) {
        float mw = p.x * 0.55 + (y - 0.80);
        float mb = exp(-(mw - 0.12 * asp) * (mw - 0.12 * asp) * 26.0) * smoothstep(0.30, 0.60, y);
        vec2 mq = vec2(p.x * 0.80 + p.y * 0.60, p.y * 0.80 - p.x * 0.60) * vec2(0.30, 0.52);
        float mn = fbm(mq + 0.05 * (nG(mq * 1.7) - 0.5));
        col += (vec3(0.34, 0.36, 0.66) * smoothstep(0.34, 0.66, mn) + vec3(0.42, 0.24, 0.40) * smoothstep(0.52, 0.76, mn)) * mb * wk(4.0);
    }
    float sf = smoothstep(0.26, 0.55, y);
    col += vec3(0.85, 0.92, 1.00) * sf * (starLayer(p, 36.0, 0.50, 0.060) * 0.8 + starLayer(p + 3.7, 13.0, 0.62, 0.075) * 1.2);

    float cyc = floor(t / 9.0);
    float ct = (t - cyc * 9.0) / 0.75;
    vec4 sr = texture2D(uNoise, (vec2(mod(cyc, 200.0), 7.0) + 0.5) / 256.0);
    vec2 sdir = normalize(vec2(0.80, -0.45));
    vec2 rel = p - (vec2(asp * (0.10 + 0.55 * sr.b), 0.74 + 0.20 * sr.a) + sdir * ct * 0.35);
    float along = -dot(rel, sdir);
    float perp = abs(rel.x * sdir.y - rel.y * sdir.x);
    col += vec3(0.90, 0.95, 1.00) * step(ct, 1.0) * sin(clamp(ct, 0.0, 1.0) * 3.1416)
        * step(0.0, along) * smoothstep(0.16, 0.0, along) * smoothstep(0.0035, 0.0, perp);

    vec3 aur = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float xw = p.x * (0.16 + 0.05 * fi) + fi * 0.37;
        float base = 0.44 + 0.11 * fi + 0.34 * (nR(vec2(xw + t * 0.004, 0.30 + fi * 0.21)) - 0.5);
        float hh = y - base;
        float ray = 0.30 + 0.70 * nG(vec2(p.x * 1.7 + fi * 0.5 + 0.15 * sin(t * 0.07 + fi), t * 0.012 + fi * 0.3));
        float inten = smoothstep(-0.05, 0.01, hh) * exp(-max(hh, 0.0) * (3.3 + 1.2 * fi)) * ray;
        inten *= smoothstep(0.28, 0.66, nR(vec2(xw * 1.7 - t * 0.003, 0.80 - fi * 0.3)));
        // troisième palier : l'aurore prend toutes les couleurs
        vec3 ac = mix(vec3(0.12, 1.00, 0.55), vec3(0.60, 0.28, 1.00), smoothstep(0.02, 0.24, hh));
        ac = mix(ac, bowHue(abs(fract(p.x * 0.28 + hh * 0.75 + fi * 0.11 + t * 0.01) * 2.0 - 1.0)) * 1.15, 0.75 * wk(3.0));
        aur += ac * inten;
    }
    aur *= 1.0 + 0.45 * wk(1.0) + 0.30 * wk(5.0);
    aur /= 1.0 + 0.50 * wk(1.0) * max(aur.r, max(aur.g, aur.b));     // garde ses couleurs au lieu de blanchir
    col += aur * 1.05;

    vec2 mp = vec2(asp * 0.76, 0.80);
    float md = length(p - mp);
    col += vec3(0.45, 0.60, 0.85) * (exp(-md * 7.0) * 0.38 + exp(-md * 24.0) * 0.40);
    float crat = 0.6 * nR((p - mp) * 1.6 + 0.4) + 0.4 * nG((p - mp) * 4.0 + 0.2);
    vec3 moon = vec3(1.00, 0.99, 0.95) * (0.92 + 0.13 * crat) * (1.0 - 0.10 * smoothstep(0.0, 0.040, md));
    col = mix(col, moon, smoothstep(0.040, 0.036, md));

    float m1 = 0.20 + 0.20 * ridge(nR(vec2(p.x * 0.20 + 0.17, 0.23))) + 0.05 * ridge(nG(vec2(p.x * 0.62 + 0.61, 0.57)));
    float snowLine = 0.275 + 0.045 * nG(vec2(p.x * 1.9, 0.35)) + 0.014 * nR(vec2(p.x * 6.0, 0.62)) + 0.35 * (m1 - y) * nG(vec2(p.x * 3.1, 0.9));
    float snow = smoothstep(snowLine - 0.004, snowLine + 0.004, y);
    vec3 rock = mix(vec3(0.03, 0.07, 0.17), vec3(0.09, 0.15, 0.30), smoothstep(0.15, m1, y));
    vec3 snowC = vec3(0.55, 0.68, 0.82) * (0.80 + 0.22 * nR(vec2(p.x * 1.3, y * 2.0))) + aur * (0.12 + 0.55 * wk(2.0));
    col = mix(col, mix(rock, snowC, snow), smoothstep(m1 + 0.003, m1 - 0.003, y));
    float m2 = 0.15 + 0.085 * ridge(nG(vec2(p.x * 0.30 + 0.90, 0.19))) + 0.03 * ridge(nR(vec2(p.x * 1.0 + 0.3, 0.83)));
    vec3 mc2 = mix(vec3(0.02, 0.05, 0.12), vec3(0.06, 0.13, 0.25), smoothstep(m2 - 0.08, m2, y));
    col = mix(col, mc2, smoothstep(m2 + 0.003, m2 - 0.003, y));

    col = mix(col, col * (0.72 + 0.26 * wk(2.0)) + vec3(0.0, 0.014, 0.035), refl);
    // cinquième palier : la neige se met à briller
    if (uWon > 4.0) col += vec3(0.80, 0.95, 1.00) * wk(5.0) * smoothstep(0.40, 0.28, y) * (1.0 - refl) * starLayer(p + 2.1, 40.0, 0.50, 0.16);
    col += vec3(0.20, 0.32, 0.42) * smoothstep(0.010, 0.0, abs(sy - lakeY)) * 0.5;

    gl_FragColor = finish(col);
}
"""

    /** Menu : fond bleu nuit à volutes douces, sur lequel sont posées les trois cartes. */
    const val MENU_FS = SCENE_HEAD + """
void main() {
    float asp = uSize.x / uSize.y;
    float y = vUv.y;
    vec2 p = vec2(vUv.x * asp, y);
    float t = uTime;
    vec3 col = mix(vec3(0.12, 0.09, 0.34), vec3(0.08, 0.33, 0.60), smoothstep(0.0, 1.0, y + 0.25 * (vUv.x - 0.5)));
    float f = fbm(vec2(p.x * 0.06 + t * 0.0020, y * 0.06 - t * 0.0030));
    col += vec3(0.30, 0.14, 0.42) * smoothstep(0.40, 0.75, f) * 0.55;
    float f2 = fbm(vec2(p.x * 0.05 - t * 0.0025 + 0.5, y * 0.05 + 0.3));
    col += vec3(0.04, 0.30, 0.40) * smoothstep(0.45, 0.80, f2) * 0.60;
    gl_FragColor = finish(col);
}
"""

    const val BLIT_VS = """
attribute vec2 aPos;
uniform vec4 uUv;
varying vec2 vUv;
varying vec2 vTex;
void main() {
    vUv = aPos * 0.5 + 0.5;
    vTex = uUv.xy + uUv.zw * vUv;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

    /** Recopie du décor à l'écran : éclair, rosissement des dernières secondes, couleur du joueur, voile, vignettage, tramage. */
    const val BLIT_FS = PRECISION + """
uniform sampler2D uTex;
uniform sampler2D uNoise;
uniform vec4 uFx;
uniform vec4 uSide;
varying vec2 vUv;
varying vec2 vTex;
void main() {
    vec3 c = texture2D(uTex, vTex).rgb;
    float v = distance(vUv, vec2(0.5));
    c *= 1.0 - 0.16 * smoothstep(0.35, 0.85, v);
    c += uFx.x * vec3(0.26, 0.22, 0.30);
    c = mix(c, vec3(1.00, 0.36, 0.52), uFx.y * (0.10 + 0.50 * smoothstep(0.30, 0.80, v)));
    c *= 1.0 - 0.42 * uFx.z;
    // à deux : le bord du côté prend la couleur du joueur
    vec2 e = abs(vUv - 0.5) * 2.0;
    c = mix(c, uSide.rgb, uSide.a * (0.42 * smoothstep(0.80, 1.0, max(e.x, e.y)) + 0.05));
    // voile de lumière : passage d'un écran à l'autre
    c = mix(c, vec3(0.45, 0.66, 0.90), uFx.w);     // voile bleu ciel, doux pour les yeux même la nuit
    c += (texture2D(uNoise, gl_FragCoord.xy / 256.0).a - 0.5) / 128.0;
    gl_FragColor = vec4(c, 1.0);
}
"""

    /** Bulles : un rectangle par bulle, tous dans le même tampon de sommets (un seul appel de dessin). */
    const val BUBBLE_VS = """
attribute vec2 aCenter;
attribute vec2 aCorner;
attribute vec4 aPar;
attribute vec4 aFx;
attribute vec4 aTap;
uniform vec2 uResV;
uniform float uFlip;
varying vec2 vP;
varying vec4 vPar;
varying vec4 vFx;
varying vec4 vTap;
void main() {
    vec2 pos = aCenter + aCorner * aPar.x;
    vP = aCorner;
    vPar = aPar;
    vFx = aFx;
    vTap = aTap;
    gl_Position = vec4(vec2(pos.x / uResV.x * 2.0 - 1.0, 1.0 - pos.y / uResV.y * 2.0) * uFlip, 0.0, 1.0);
}
"""

    /**
     * Film de savon : sphère reconstruite dans le rectangle (normale = position), bord de Fresnel,
     * irisation par interférences (épaisseur du film = bruit qui coule + pesanteur), reflets du décor
     * (face avant à l'endroit, face arrière à l'envers), réfraction du décor près du bord avec une
     * légère dispersion des couleurs, reflet de fenêtre + contre-reflet, tremblement du contour.
     * vPar = rayon px, graine, teinte, opacité ; vFx = tremblement, flou, déchirure (-1 = non), genre (1 = grosse
     * bulle à étoile, 2 = bulle surprise) ; vTap = point touché (xy), décalage de phase, éclair.
     * uBgR : centre et demi-taille du décor dans la texture (demi-taille négative : côté retourné) ; uTint : couleur du joueur.
     * Bulle surprise entière : vTap.xy = (avancement 0..1, sursaut de la dernière fissure).
     */
    const val BUBBLE_FS = PRECISION + """
uniform sampler2D uBg;
uniform sampler2D uNoise;
uniform vec2 uInvRes;
uniform float uTimeF;
uniform vec4 uBgR;
uniform vec4 uTint;
varying vec2 vP;
varying vec4 vPar;
varying vec4 vFx;
varying vec4 vTap;

float star5(vec2 p) {
    float a = atan(p.x, p.y);
    float r = length(p);
    float sec = 1.2566371;
    float aa = abs(mod(a + 0.5 * sec, sec) - 0.5 * sec);
    vec2 q = r * vec2(sin(aa), cos(aa));
    vec2 A = vec2(0.0, 1.0);
    vec2 B = 0.46 * vec2(sin(0.5 * sec), cos(0.5 * sec));
    vec2 e = B - A;
    vec2 w = q - A;
    return (e.x * w.y - e.y * w.x) / length(e);
}

void main() {
    vec2 p = vec2(vP.x, -vP.y);
    float R = vPar.x;
    float seed = vPar.y;
    float blur = vFx.y;
    float ang = atan(p.y, p.x);
    float wob = vFx.x * (0.6 * sin(2.0 * ang + uTimeF * 4.3 + seed * 40.0) + 0.4 * sin(3.0 * ang - uTimeF * 5.9 + seed * 17.0));
    vec2 pn = p / (1.0 + wob);
    float d = length(pn);
    float aa = 1.5 / R + blur * 0.32;
    float mask = 1.0 - smoothstep(1.0 - aa, 1.0, d);
    if (mask <= 0.0) discard;
    float z = sqrt(max(1.0 - d * d, 0.0));
    float fr = pow(1.0 - z, 2.4);
    vec2 suv = gl_FragCoord.xy * uInvRes;

    // réfraction : le décor est replié vers le centre près du bord, rouge et bleu légèrement décalés
    float bend = d * d * d * d * d;
    vec2 off = -pn * bend * R * uInvRes * 1.15 * sign(uBgR.w);
    vec3 refr;
    refr.r = texture2D(uBg, suv + off * 0.90).r;
    refr.g = texture2D(uBg, suv + off).g;
    refr.b = texture2D(uBg, suv + off * 1.10).b;
    float lens = smoothstep(0.50, 0.93, d) * 0.92;

    // reflets du décor : mini-panorama à l'endroit (face avant) et à l'envers (face arrière)
    vec2 rxy = 2.0 * z * pn;
    vec3 env = texture2D(uBg, uBgR.xy + rxy * 0.92 * uBgR.zw).rgb * 0.62 + texture2D(uBg, uBgR.xy - rxy * 0.80 * uBgR.zw).rgb * 0.38;

    // irisation : épaisseur du film = volutes lentes qui coulent + film plus épais en bas
    vec2 q = pn * 0.042 + vec2(seed * 3.1, seed * 7.7);
    float flow = uTimeF * 0.009;
    float s1 = texture2D(uNoise, q + vec2(flow, -flow * 1.6)).r;
    float s2 = texture2D(uNoise, q * 2.1 + vec2(s1 * 0.05 - flow * 1.3, flow)).g;
    float thick = 0.85 * s1 + 0.36 * s2 - 0.22 * pn.y;
    float ph = thick * (1.5 + 1.2 * (1.0 - z)) + vTap.z + vPar.z;
    vec3 irid = 0.5 + 0.5 * cos(6.2832 * (ph * vec3(1.0, 1.22, 1.50) + vec3(0.0, 0.05, 0.12)));
    irid = clamp(mix(vec3(dot(irid, vec3(0.333))), irid, 1.2), 0.0, 1.0);

    // la lumière réfléchie est colorée par le film ; elle remplace d'autant la lumière transmise
    float reflAmt = 0.035 + 0.62 * fr;
    vec3 film = mix(vec3(1.0), irid * 1.7, 0.72);
    vec3 col = refr * lens * (1.0 - reflAmt) + (env * 0.75 + 0.20) * film * reflAmt;
    float alpha = lens + reflAmt * 0.60;
    float rimF = smoothstep(0.30, 1.0, d);
    float veil = 0.030 + 0.15 * rimF * rimF;
    col += irid * veil;
    alpha += veil * 0.8;

    // teinte pastel propre à la bulle + bord légèrement assombri (la bulle se détache sur fond clair)
    vec3 tint = 0.5 + 0.5 * cos(6.2832 * (vPar.z + vec3(0.0, 0.33, 0.67)));
    col += mix(vec3(1.0), tint, 0.6) * (0.015 + 0.05 * d * d);
    alpha += 0.02 + 0.10 * smoothstep(0.72, 1.0, d);

    // à deux : chacun ses bulles, au bord de sa couleur
    float own = uTint.a * smoothstep(0.55, 0.98, d);
    col = mix(col, uTint.rgb, own * 0.62);
    alpha = mix(alpha, 1.0, own * 0.55);

    // reflets nets : croissant en haut à gauche, point chaud, contre-reflet en bas à droite, liseré
    float soft = 0.010 + blur * 0.22;
    vec2 dn = pn / max(d, 0.001);
    float span = smoothstep(0.76, 0.98, dot(dn, vec2(-0.707, 0.707)));
    float th = 0.070 * span;
    float arc1 = span * (1.0 - smoothstep(th - soft, th + soft, abs(d - 0.74)));
    float hot = 1.0 - smoothstep(0.050 - soft, 0.062 + soft, length(pn - vec2(0.10, 0.76)));
    float span2 = smoothstep(0.80, 0.99, dot(dn, vec2(0.707, -0.707)));
    float arc2 = span2 * (1.0 - smoothstep(0.028 * span2 - soft, 0.028 * span2 + soft, abs(d - 0.85)));
    float rim = smoothstep(0.88, 0.975, d) * (0.20 + 0.40 * smoothstep(-0.2, 0.9, dot(dn, vec2(-0.6, 0.8))));
    float spec = arc1 * 0.92 + hot * 0.90 + arc2 * 0.34 + rim * 0.50;
    col += vec3(spec);
    alpha += spec * 0.9;

    // grosse bulle touchée : le film s'illumine un instant (vTap.w = éclair, 1 → 0)
    float gl = vTap.w;
    if (gl > 0.0) {
        float ringG = smoothstep(0.45, 0.97, d);
        col += (vec3(1.0, 0.97, 0.90) * 0.38 + irid * 0.50) * gl * (0.40 + 0.60 * ringG);
        alpha += gl * (0.16 + 0.30 * ringG);
    }

    // grosse bulle : couronne arc-en-ciel et étoile dorée qui flotte à l'intérieur
    if (vFx.w > 0.5 && vFx.w < 1.5) {
        vec3 rb = 0.5 + 0.5 * cos(6.2832 * (ang / 6.2832 + uTimeF * 0.07 + vec3(0.0, 0.33, 0.67)));
        float bandR = smoothstep(0.58, 0.84, d) * (1.0 - smoothstep(0.90, 1.0, d));
        col += rb * bandR * 0.36;
        alpha += bandR * 0.22;
        float ca = sin(uTimeF * 0.9 + seed * 6.0) * 0.22;
        vec2 sp = (p * (1.0 + 0.20 * d * d) - vec2(0.0, -0.03)) / (0.44 + 0.02 * sin(uTimeF * 2.3 + seed * 9.0));
        sp = vec2(sp.x * cos(ca) - sp.y * sin(ca), sp.x * sin(ca) + sp.y * cos(ca));
        float sdist = star5(sp);
        float core = 1.0 - smoothstep(-0.05, 0.03, sdist - 0.03);
        float glow = exp(-max(sdist, 0.0) * 4.5);
        vec3 sc = mix(vec3(1.00, 0.80, 0.28), vec3(1.00, 0.98, 0.80), smoothstep(-0.05, -0.45, sdist));
        sc *= 0.92 + 0.08 * sin(uTimeF * 5.0 + sp.x * 6.0);
        col = col * (1.0 - core * 0.92) + sc * core + vec3(1.00, 0.78, 0.35) * glow * 0.42 * (1.0 - core);
        alpha = max(alpha, core * 0.97) + glow * 0.18 * (1.0 - core);
    }

    // bulle surprise : film doré, liseré arc-en-ciel qui tourne, et une fissure de lumière par toucher
    // (elle part de la perle qui vient de s'allumer sur la couronne et file vers le centre)
    if (vFx.w > 1.5) {
        float prog = vFx.z >= 0.0 ? 1.0 : vTap.x;
        float jolt = vFx.z >= 0.0 ? 0.0 : vTap.y;
        vec3 rb = 0.5 + 0.5 * cos(6.2832 * (ang / 6.2832 - uTimeF * 0.11 + vec3(0.0, 0.33, 0.67)));
        float bandR = smoothstep(0.64, 0.88, d) * (1.0 - smoothstep(0.93, 1.0, d));
        col += (rb * 0.27 + vec3(1.00, 0.78, 0.28) * 0.13) * bandR * (1.0 + 0.45 * prog);
        alpha += bandR * 0.26;
        col += vec3(1.00, 0.80, 0.34) * (0.035 + 0.060 * prog) * (0.35 + 0.65 * d * d);
        alpha += 0.02 + 0.03 * prog;
        float tcw = fract(atan(p.x, p.y) / 6.2832) * 10.0;
        float seg = floor(tcw);
        float la = (tcw - seg - 0.5) * 0.62832;
        float lit = step(seg + 0.5, prog * 10.0);
        float wig = 0.11 * sin(d * 19.0 + seg * 4.1) + 0.05 * sin(d * 43.0 - seg * 2.3);
        float reach = smoothstep(0.50, 0.66, d);
        float cd = abs(la + wig * (1.0 - d) * 2.2) * d;
        float cw = 0.009 + 0.040 * max(d - 0.50, 0.0);
        float core = (1.0 - smoothstep(cw * 0.35, cw, cd)) * reach * lit;
        float halo = exp(-cd * 20.0) * reach * lit * 0.34;
        float fresh = step(prog * 10.0 - 1.5, seg) * jolt;
        col += mix(vec3(1.00, 0.88, 0.50), vec3(1.0), core) * (core * 0.85 + halo) * (1.0 + 1.6 * fresh);
        alpha += core * 0.55 + halo * 0.40;
    }

    // la bulle prend les couleurs de son monde (SKIN est défini à la compilation, voir BubblesRenderer.bubbleProgram)
    if (vFx.w < 1.5 && blur < 0.28) {
        float mid = vFx.w > 0.5 ? smoothstep(0.52, 0.74, d) : 1.0;     // (l'étoile d'une grosse bulle reste bien visible)
#if SKIN == 1
        // ciel du soir : une lueur de lampion au creux de la bulle, et des grains d'or qui tournent
        float lamp = exp(-length((pn - vec2(0.0, -0.40)) * vec2(1.0, 1.25)) * 2.6) * (0.90 + 0.10 * sin(uTimeF * 3.0 + seed * 30.0));
        col += vec3(1.00, 0.60, 0.24) * lamp * 0.40;
        alpha += lamp * 0.14;
        float ga = ang + uTimeF * 0.25 + seed * 6.0;
        float gs = floor(ga * 1.4324);
        vec2 gc = vec2(fract(ga * 1.4324) - 0.5, (d - 0.42 - 0.26 * fract(seed * 7.0 + gs * 0.37)) * 2.0);
        float grain = smoothstep(0.13, 0.0, length(gc)) * (0.55 + 0.45 * sin(uTimeF * 4.0 + gs * 2.4)) * smoothstep(0.96, 0.80, d);
        col += vec3(1.00, 0.86, 0.45) * grain * 0.95;
        alpha += grain * 0.35;
#elif SKIN == 2
        // nuit polaire : un cristal de neige pris dans la bulle, le bord givré
        float sa = ang + uTimeF * 0.12 * (seed - 0.5) + seed * 6.0;
        sa = abs(mod(sa, 1.0472) - 0.5236);
        vec2 sq = d * vec2(cos(0.5236 - sa), sin(0.5236 - sa));
        float bx = fract(sq.x * 6.0) / 6.0;
        float w1 = 2.0 / R + 0.012;
        float arm = 1.0 - smoothstep(w1 * 0.5, w1 * 1.5, abs(sq.y));
        float brn = (1.0 - smoothstep(w1 * 0.4, w1 * 1.4, abs(sq.y - bx * 1.05) * 0.70)) * step(sq.y, 0.135) * step(0.17, sq.x);
        float flake = max(arm, brn) * smoothstep(0.72, 0.62, d) * mid;
        col += vec3(0.80, 0.95, 1.00) * flake * 0.52;
        alpha += flake * 0.34;
        float fro = texture2D(uNoise, pn * 0.23 + seed).g * 0.6 + texture2D(uNoise, pn * 0.61 + seed).r * 0.4;
        float ice = smoothstep(0.62, 1.0, d + (fro - 0.5) * 0.55) * smoothstep(0.34, 0.62, fro);
        col += vec3(0.74, 0.92, 1.00) * ice * 0.46;
        alpha += ice * 0.34;
#elif SKIN == 3
        // ciel de bonbons : un berlingot de verre, rayures sucrées qui tournent sur le pourtour
        float sw = sin(ang * 6.0 + d * 5.5 - uTimeF * 0.7 + seed * 20.0);
        float cut = 0.06 + 6.0 / R;
        float stripe = smoothstep(-cut, cut, sw);
        float zone = smoothstep(0.34, 0.88, d);
        vec3 sug = mix(vec3(1.0, 0.97, 0.98), clamp(tint * 0.72 + vec3(0.36, 0.20, 0.30), 0.0, 1.0), stripe);
        float sk = zone * (0.40 + 0.20 * stripe);
        col = mix(col, sug, sk);
        alpha = mix(alpha, 1.0, sk);
#elif SKIN == 4
        // espace : une petite nébuleuse étoilée enfermée dans la bulle
        float neb = smoothstep(0.38, 0.78, s1) ;
        vec3 deep = mix(vec3(0.10, 0.10, 0.36), mix(tint, vec3(0.75, 0.30, 0.95), 0.35), neb * 0.85);
        float inn = smoothstep(1.0, 0.72, d) * 0.46 * mid;
        col = mix(col, deep, inn);
        alpha = mix(alpha, 0.92, inn);
        vec2 sg = pn * (1.0 + 0.25 * d * d) * 5.0 + seed * 40.0 + vec2(uTimeF * 0.05, 0.0);
        vec4 sh = texture2D(uNoise, (floor(sg) + 0.5) / 256.0);
        float st = smoothstep(0.20, 0.0, length(fract(sg) - 0.3 - 0.4 * vec2(sh.b, sh.a))) * step(0.42, sh.a) * smoothstep(0.92, 0.70, d);
        col += vec3(1.0, 0.97, 0.88) * st * (0.65 + 0.35 * sin(uTimeF * 3.0 + sh.b * 40.0));
        alpha += st * 0.4;
        float orb = abs(length(vec2(pn.x * 0.94 + pn.y * 0.34, (pn.y * 0.94 - pn.x * 0.34) * 3.4)) - 0.92);
        float orbit = smoothstep(0.075, 0.0, orb) * smoothstep(1.0, 0.9, d) * 0.55;
        col += mix(tint, vec3(1.0), 0.5) * orbit;
        alpha += orbit * 0.35;
#endif
    }

    // éclatement : le film se retire à partir du point touché, avec un bourrelet brillant
    float pt = vFx.z;
    if (pt >= 0.0) {
        float td = length(p - vTap.xy);
        float jag = sin(ang * 7.0 + seed * 31.0) * 0.5 + sin(ang * 13.0 - seed * 17.0) * 0.5;
        float edge = td - (pt * 2.25 + jag * 0.16 * pt);
        float keep = smoothstep(0.0, 0.06, edge);
        float lip = smoothstep(0.11, 0.02, edge) * keep;
        col = col * keep * (1.0 + 0.25 * pt) + vec3(lip * 0.60);
        alpha = alpha * keep + lip * 0.40;
        mask *= 1.0 - smoothstep(0.75, 1.0, pt);
    }

    float o = mask * vPar.w * (1.0 - 0.40 * blur);
    gl_FragColor = vec4(col, min(alpha, 1.0)) * o;
}
"""

    const val PART_VS = """
attribute vec2 aPosP;
attribute vec2 aQ;
attribute vec4 aCol;
attribute vec2 aKp;
uniform vec2 uResP;
uniform float uFlip;
varying vec2 vQ;
varying vec4 vCol;
varying vec2 vKp;
void main() {
    vQ = aQ;
    vCol = aCol;
    vKp = aKp;
    gl_Position = vec4(vec2(aPosP.x / uResP.x * 2.0 - 1.0, 1.0 - aPosP.y / uResP.y * 2.0) * uFlip, 0.0, 1.0);
}
"""

    /** Particules : 0 halo doux, 1 gouttelette (avec son reflet), 2 onde en anneau, 3 étoile scintillante, 4 confetti, 5 perle, 6 onde irisée. */
    const val PART_FS = """
precision mediump float;
varying vec2 vQ;
varying vec4 vCol;
varying vec2 vKp;
void main() {
    float d = length(vQ);
    float k = vKp.x;
    vec3 c = vCol.rgb;
    float a;
    float add = 0.0;
    if (k < 0.5) {
        float g = clamp(1.0 - d, 0.0, 1.0);
        a = g * g;
        add = 0.6;
    } else if (k < 1.5) {
        a = (1.0 - smoothstep(0.80, 1.0, d)) * 0.92;
        float hl = smoothstep(0.52, 0.0, length(vQ - vec2(-0.28, -0.32)));
        c = mix(c, vec3(1.0), 0.25 + 0.75 * hl) * (0.82 + 0.18 * smoothstep(1.0, 0.3, d));
    } else if (k < 2.5) {
        float th = vKp.y;
        a = smoothstep(1.0 - 2.4 * th, 1.0 - th, d) * (1.0 - smoothstep(1.0 - 0.6 * th, 1.0, d));
        add = 0.5;
    } else if (k > 5.5) {
        // onde irisée du jackpot : anneau épais aux couleurs d'arc-en-ciel, liseré blanc sur le front (vKp.y = épaisseur)
        float th = vKp.y;
        float x = (d - (1.0 - th)) / th;
        float band = smoothstep(0.0, 0.60, x) * (1.0 - smoothstep(0.86, 1.0, x));
        float ang = atan(vQ.y, vQ.x);
        vec3 rb = 0.5 + 0.5 * cos(6.2832 * (ang / 3.1416 + x * 0.55 + vec3(0.0, 0.33, 0.67)));
        float edge = smoothstep(0.72, 0.95, x) * (1.0 - smoothstep(0.95, 1.0, x));
        c = mix(c * mix(vec3(1.0), rb, 0.70), vec3(1.0), edge * 0.75);
        a = band * 0.62 + edge * 0.45;
        add = 0.55;
    } else if (k > 4.5) {
        // perle du jackpot : petite sphère brillante (reflet, liseré), halo et croix scintillante (vKp.y = scintillement)
        float rc = 0.44;
        float core = 1.0 - smoothstep(rc - 0.04, rc, d);
        vec2 p = vQ / rc;
        float lp = length(p);
        float hl = smoothstep(0.42, 0.0, length(p - vec2(-0.30, -0.36)));
        float shade = 0.55 + 0.45 * clamp(1.0 - 0.75 * length(p - vec2(-0.25, -0.30)), 0.0, 1.0);
        // liseré sombre au bord (lisible sur les rayons clairs), reflet en bas à droite, éclat blanc en haut à gauche
        float edgeD = smoothstep(0.78, 0.97, lp);
        float back = smoothstep(0.35, 0.0, length(p - vec2(0.38, 0.45))) * 0.35;
        vec3 body = (c * shade + vec3(1.0) * (hl * 0.90 + back)) * (1.0 - 0.45 * edgeD);
        float g = clamp(1.0 - d, 0.0, 1.0);
        vec2 q = abs(vQ);
        float glow = g * g * 0.50 + g * g / (1.0 + 110.0 * q.x * q.y) * (0.35 + 0.75 * vKp.y);
        vec3 col = body * core + (c * 0.85 + 0.30) * glow * (1.0 - core);
        gl_FragColor = vec4(col, core) * vCol.a;
        return;
    } else if (k > 3.5) {
        // confetti : petit papier, plus clair quand il présente sa face (vKp.y = -1..1)
        vec2 q = abs(vQ);
        a = 1.0 - smoothstep(0.72, 1.0, max(q.x, q.y));
        c *= 0.80 + 0.20 * vKp.y;
        c = mix(c, vec3(1.0), 0.25 * smoothstep(0.2, 1.0, vKp.y) * (1.0 - q.y));
    } else {
        vec2 q = abs(vQ);
        float g = clamp(1.0 - d, 0.0, 1.0);
        float spike = g * g / (1.0 + 70.0 * q.x * q.y);
        float core = smoothstep(0.32, 0.0, d);
        a = clamp(spike * 1.7 + core, 0.0, 1.0);
        c = mix(c, vec3(1.0), core * 0.8);
        add = 0.7;
    }
    a *= vCol.a;
    gl_FragColor = vec4(c * a, a * (1.0 - add));
}
"""

    // ------------------------------------------------------------------ bulle surprise : couronne et canard

    /** Rectangle orienté posé à l'écran : centre uCtr, demi-axes uAx.xy (vQ.x) et uAx.zw (vQ.y), en pixels. */
    const val DECO_VS = """
attribute vec2 aPos;
uniform vec2 uResD;
uniform vec2 uCtr;
uniform vec4 uAx;
uniform float uFlip;
varying vec2 vQ;
void main() {
    vQ = aPos;
    vec2 pos = uCtr + uAx.xy * aPos.x + uAx.zw * aPos.y;
    gl_Position = vec4(vec2(pos.x / uResD.x * 2.0 - 1.0, 1.0 - pos.y / uResD.y * 2.0) * uFlip, 0.0, 1.0);
}
"""

    /**
     * Autour de la bulle surprise (uCr.w = 0) : dix perles en couronne, une par toucher. Éteinte, une perle est un
     * petit grain de verre ; allumée, elle prend sa couleur d'arc-en-ciel et rayonne (la dernière gonfle un instant) ;
     * un fil doré relie celles qui sont allumées. S'y ajoutent un halo doré qui enfle avec l'avancement et, tant
     * qu'on n'y a pas touché, deux ondes qui se resserrent vers la bulle (« touche ici »).
     * uCr = (touchers, sursaut de la dernière perle, phase de l'invitation ou -1, mode) ; repère : rayon de la bulle = 1.
     * Mode 1 : rayons de fête qui tournent derrière le canard libéré.
     */
    const val CROWN_FS = PRECISION + """
uniform vec4 uCr;
uniform vec2 uCt;
varying vec2 vQ;
void main() {
    vec2 p = vQ * 2.0;
    float d = length(p);
    float t = uCt.x;
    vec3 col = vec3(0.0);
    float a = 0.0;
    if (uCr.w > 0.5) {
        float an = atan(p.y, p.x) + t * 0.8;
        float ray = smoothstep(0.05, 0.50, sin(an * 12.0)) * (0.65 + 0.35 * sin(an * 4.0 - t * 2.0));
        float fall = smoothstep(2.0, 0.25, d) * smoothstep(0.10, 0.45, d);
        float core = exp(-d * d * 2.2) * 0.55;
        vec3 rc = mix(vec3(1.00, 0.84, 0.42), vec3(1.00, 0.97, 0.86), ray);
        float i = (ray * fall * 0.50 + core) * uCt.y;
        gl_FragColor = vec4(rc * i, i * 0.15);
        return;
    }
    float hits = uCr.x;
    float e = hits / 10.0;
    // halo doré derrière la bulle
    float aura = smoothstep(0.80, 1.0, d) * exp(-max(d - 1.0, 0.0) * 5.0) * (0.10 + 0.42 * e * e) * (0.85 + 0.15 * sin(t * 7.0));
    col += vec3(1.00, 0.82, 0.38) * aura;
    // invitation : deux ondes qui se resserrent
    if (uCr.z >= 0.0) {
        for (int k = 0; k < 2; k++) {
            float ph = fract(uCr.z + float(k) * 0.5);
            float rr = mix(1.72, 1.30, ph * ph * (3.0 - 2.0 * ph));
            float w = 1.0 - smoothstep(0.004, 0.026, abs(d - rr));
            col += vec3(1.0, 0.98, 0.90) * w * sin(3.1416 * ph) * 0.30;
        }
    }
    // la couronne
    float tcw = fract(atan(p.x, p.y) / 6.2832) * 10.0;
    float seg = floor(tcw);
    float RC = 1.19;
    float track = 1.0 - smoothstep(0.004, 0.016, abs(d - RC));
    float done = step(tcw, hits - 0.5 + 0.0001) ;
    col += mix(vec3(1.0) * 0.16, vec3(1.00, 0.86, 0.45) * 0.60, done) * track;
    float ac = (seg + 0.5) * 0.62832;
    vec2 bc = RC * vec2(sin(ac), cos(ac));
    float bd = length(p - bc);
    float lit = step(seg + 0.5, hits);
    float fresh = step(hits - 1.5, seg) * lit * uCr.y;
    float br = mix(0.046, 0.070, lit) * (1.0 + 0.85 * fresh);
    float px = uCt.y;
    float disc = 1.0 - smoothstep(br - px, br + px, bd);
    vec3 hue = 0.5 + 0.5 * cos(6.2832 * (seg / 10.0 - vec3(0.0, 0.33, 0.67)));
    hue = mix(hue, vec3(1.0), 0.30);
    // perle éteinte : grain de verre
    float ring = disc * smoothstep(br * 0.50, br * 0.95, bd);
    vec3 offC = vec3(1.0) * (0.16 * disc + 0.42 * ring);
    float offA = 0.10 * disc + 0.30 * ring;
    // perle allumée : couleur pleine, cœur blanc, rayonnement
    float hot = 1.0 - smoothstep(0.0, br * 0.75, length(p - bc - vec2(-0.25, 0.28) * br));
    vec3 onC = mix(hue, vec3(1.0), hot * 0.80) * disc;
    float glow = exp(-bd * bd / (br * br) * 0.55) * (0.38 + 0.70 * fresh);
    col = col * (1.0 - mix(offA, disc, lit)) + mix(offC, onC, lit) + hue * glow * lit * (1.0 - disc);
    a = mix(offA, disc, lit);
    a += (track * mix(0.10, 0.30, done) + aura * 0.25) * (1.0 - a);
    gl_FragColor = vec4(col, a);
}
"""

    /**
     * Le canard de bain, dessiné par distances signées : corps et croupion, tête ronde, bec orange qui s'ouvre,
     * aile qui bat, œil (ouvert, fermé, ou rieur en accent circonflexe), joue rose, reflets de caoutchouc brillant.
     * Il regarde vers +x ; le rectangle le retourne, le penche et l'écrase. uDk = (bec 0..1, yeux rieurs, œil fermé, aile en radians) ;
     * uDa = (opacité, taille d'un pixel dans ce repère).
     */
    const val DUCK_FS = PRECISION + """
uniform vec4 uDk;
uniform vec2 uDa;
varying vec2 vQ;
float ell(vec2 p, vec2 c, vec2 r) {
    return (length((p - c) / r) - 1.0) * min(r.x, r.y);
}
float smin(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}
void main() {
    vec2 p = vQ * 1.5;
    float px = uDa.y;
    float beak = uDk.x;
    vec3 col = vec3(0.0);
    float a = 0.0;
    float m;

    float body = ell(p, vec2(-0.10, -0.32), vec2(0.68, 0.45));
    float tail = ell(p, vec2(-0.74, -0.03), vec2(0.20, 0.15));
    float head = length(p - vec2(0.30, 0.33)) - 0.37;
    float sil = smin(smin(body, tail, 0.20), head, 0.12);

    // halo clair : le canard se détache de n'importe quel décor
    float hl = exp(-max(sil, 0.0) * 7.0) * 0.30;
    col = vec3(1.00, 0.95, 0.75) * hl;
    a = hl * 0.55;

    // bec : mandibule du bas (elle s'abaisse), intérieur, mandibule du haut
    vec3 bkD = vec3(0.86, 0.33, 0.03);
    float lo = ell(p, vec2(0.70, 0.215 - 0.115 * beak), vec2(0.17, 0.062));
    m = 1.0 - smoothstep(-px, px, lo);
    vec3 bc = mix(bkD, vec3(1.00, 0.50, 0.08), smoothstep(0.0, 0.035, -lo));
    col = col * (1.0 - m) + bc * m; a = a * (1.0 - m) + m;
    float mo = ell(p, vec2(0.66, 0.235 - 0.055 * beak), vec2(0.13, 0.012 + 0.062 * beak));
    m = (1.0 - smoothstep(-px, px, mo)) * step(0.05, beak);
    col = col * (1.0 - m) + vec3(0.62, 0.13, 0.12) * m; a = a * (1.0 - m) + m;
    float up = ell(p, vec2(0.73, 0.285), vec2(0.215, 0.085));
    m = 1.0 - smoothstep(-px, px, up);
    bc = mix(bkD, mix(vec3(1.00, 0.52, 0.08), vec3(1.00, 0.70, 0.26), smoothstep(0.26, 0.36, p.y)), smoothstep(0.0, 0.035, -up));
    col = col * (1.0 - m) + bc * m; a = a * (1.0 - m) + m;

    // corps et tête : jaune, plus clair vers la lumière (en haut à gauche), ourlet ambré
    m = 1.0 - smoothstep(-px, px, sil);
    float lit = smoothstep(-0.70, 0.62, p.y - 0.22 * p.x);
    vec3 yc = mix(vec3(0.99, 0.66, 0.05), vec3(1.00, 0.89, 0.22), lit);
    yc = mix(yc, vec3(1.00, 0.96, 0.55), smoothstep(0.30, 0.72, p.y - 0.25 * p.x) * 0.55);
    yc = mix(vec3(0.83, 0.47, 0.02), yc, smoothstep(0.0, 0.055, -sil));
    col = col * (1.0 - m) + yc * m; a = a * (1.0 - m) + m;

    // reflets de caoutchouc
    float g1 = 1.0 - smoothstep(0.0, 1.0, length((p - vec2(0.16, 0.53)) / vec2(0.15, 0.075)));
    float g2 = 1.0 - smoothstep(0.0, 1.0, length((p - vec2(-0.42, -0.02)) / vec2(0.20, 0.07)));
    float gg = (g1 * 0.80 + g2 * 0.45) * m;
    col = mix(col, vec3(1.0), gg);

    // joue rose
    float ck = (1.0 - smoothstep(0.03, 0.10, length(p - vec2(0.50, 0.19)))) * 0.42 * m;
    col = mix(col, vec3(1.00, 0.50, 0.46), ck);

    // aile : elle pivote autour de son attache, la pointe se lève
    float cw = cos(uDk.w); float sw = sin(uDk.w);
    vec2 wq = p - vec2(0.12, -0.22);
    wq = vec2(wq.x * cw - wq.y * sw, wq.x * sw + wq.y * cw);
    float wg = ell(wq, vec2(-0.30, -0.05), vec2(0.31, 0.185));
    m = 1.0 - smoothstep(-px, px, wg);
    vec3 wc = mix(vec3(1.00, 0.72, 0.06), vec3(1.00, 0.86, 0.26), smoothstep(-0.20, 0.12, wq.y));
    wc = mix(vec3(0.82, 0.45, 0.02), wc, smoothstep(0.0, 0.050, -wg));
    col = col * (1.0 - m) + wc * m; a = a * (1.0 - m) + m;

    // œil
    vec2 ep = p - vec2(0.42, 0.43);
    float open = length(ep) - 0.070;
    float shut = max(abs(ep.y) - 0.017, abs(ep.x) - 0.075);
    float grin = max(abs(length(ep - vec2(0.0, -0.045)) - 0.075) - 0.021, -(ep.y + 0.030));
    float happy = step(0.25, uDk.y);
    float closed = step(0.5, uDk.z) * (1.0 - happy);
    float eye = mix(mix(open, shut, closed), grin, happy);
    m = 1.0 - smoothstep(-px, px, eye);
    col = col * (1.0 - m) + vec3(0.15, 0.09, 0.06) * m; a = a * (1.0 - m) + m;
    float sp = (1.0 - smoothstep(0.018, 0.018 + 2.0 * px, length(ep - vec2(0.022, 0.026)))) * (1.0 - closed) * (1.0 - happy);
    col = mix(col, vec3(1.0), sp);

    gl_FragColor = vec4(col, a) * uDa.x;
}
"""
}
