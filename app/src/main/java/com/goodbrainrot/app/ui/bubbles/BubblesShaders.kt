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

    private const val PRECISION = """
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
varying vec2 vUv;
void main() {
    vec2 uv = aPos * 0.5 + 0.5;
    vUv = (uv - uInset) / (1.0 - 2.0 * uInset);
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

    private const val SCENE_HEAD = PRECISION + """
uniform sampler2D uNoise;
uniform float uTime;
uniform vec2 uSize;
uniform vec3 uCard;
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
// coins arrondis + ombre portée (cartes du menu) ; en plein écran : rayon 0, opacité 1
vec4 finish(vec3 col) {
    vec2 q = abs(vUv - 0.5) * uSize - (0.5 * uSize - vec2(uCard.x));
    float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uCard.x;
    float inside = clamp(0.5 - d, 0.0, 1.0);
    float sh = 0.40 * exp(-max(d, 0.0) / max(uCard.y, 1.0)) * (1.0 - inside) * step(0.5, uCard.y);
    return vec4(col * inside, inside + sh) * uCard.z;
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
    col += vec3(0.40, 0.80, 0.70) * rays * 0.45;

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
    const val SUNSET_FS = SCENE_HEAD + """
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

    float h1 = 0.200 + 0.080 * nR(vec2(p.x * 0.24 + 0.21, 0.13)) + 0.020 * nG(vec2(p.x * 0.70, 0.40));
    vec3 hc1 = mix(vec3(0.74, 0.38, 0.50), vec3(0.95, 0.56, 0.48), smoothstep(h1 - 0.05, h1, y));
    col = mix(col, hc1, smoothstep(h1 + 0.003, h1 - 0.003, y));
    float h2 = 0.130 + 0.090 * nG(vec2(p.x * 0.31 + 0.55, 0.71)) + 0.014 * nR(vec2(p.x * 1.10, 0.20));
    vec3 hc2 = mix(vec3(0.44, 0.20, 0.42), vec3(0.66, 0.32, 0.46), smoothstep(h2 - 0.05, h2, y));
    col = mix(col, hc2, smoothstep(h2 + 0.003, h2 - 0.003, y));
    float h3 = 0.055 + 0.085 * nR(vec2(p.x * 0.27 + 0.83, 0.37)) + 0.010 * nG(vec2(p.x * 1.6, 0.61));
    vec3 hc3 = mix(vec3(0.20, 0.09, 0.27), vec3(0.34, 0.15, 0.34), smoothstep(h3 - 0.05, h3, y));
    col = mix(col, hc3, smoothstep(h3 + 0.003, h3 - 0.003, y));

    gl_FragColor = finish(col);
}
"""

    /** Niveau Expert — nuit polaire : étoiles qui scintillent, lune, aurores, montagnes enneigées, lac miroir. */
    const val AURORA_FS = SCENE_HEAD + """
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
        aur += mix(vec3(0.12, 1.00, 0.55), vec3(0.60, 0.28, 1.00), smoothstep(0.02, 0.24, hh)) * inten;
    }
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
    vec3 snowC = vec3(0.55, 0.68, 0.82) * (0.80 + 0.22 * nR(vec2(p.x * 1.3, y * 2.0))) + aur * 0.12;
    col = mix(col, mix(rock, snowC, snow), smoothstep(m1 + 0.003, m1 - 0.003, y));
    float m2 = 0.15 + 0.085 * ridge(nG(vec2(p.x * 0.30 + 0.90, 0.19))) + 0.03 * ridge(nR(vec2(p.x * 1.0 + 0.3, 0.83)));
    vec3 mc2 = mix(vec3(0.02, 0.05, 0.12), vec3(0.06, 0.13, 0.25), smoothstep(m2 - 0.08, m2, y));
    col = mix(col, mc2, smoothstep(m2 + 0.003, m2 - 0.003, y));

    col = mix(col, col * 0.72 + vec3(0.0, 0.014, 0.035), refl);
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
varying vec2 vUv;
void main() {
    vUv = aPos * 0.5 + 0.5;
    gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

    /** Recopie du décor à l'écran : éclair, rosissement des dernières secondes, vignettage, tramage. */
    const val BLIT_FS = PRECISION + """
uniform sampler2D uTex;
uniform sampler2D uNoise;
uniform vec4 uFx;
varying vec2 vUv;
void main() {
    vec3 c = texture2D(uTex, vUv).rgb;
    float v = distance(vUv, vec2(0.5));
    c *= 1.0 - 0.16 * smoothstep(0.35, 0.85, v);
    c += uFx.x * vec3(0.26, 0.22, 0.30);
    c = mix(c, vec3(1.00, 0.36, 0.52), uFx.y * (0.10 + 0.50 * smoothstep(0.30, 0.80, v)));
    c *= 1.0 - 0.42 * uFx.z;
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
    gl_Position = vec4(pos.x / uResV.x * 2.0 - 1.0, 1.0 - pos.y / uResV.y * 2.0, 0.0, 1.0);
}
"""

    /**
     * Film de savon : sphère reconstruite dans le rectangle (normale = position), bord de Fresnel,
     * irisation par interférences (épaisseur du film = bruit qui coule + pesanteur), reflets du décor
     * (face avant à l'endroit, face arrière à l'envers), réfraction du décor près du bord avec une
     * légère dispersion des couleurs, reflet de fenêtre + contre-reflet, tremblement du contour.
     * vPar = rayon px, graine, teinte, opacité ; vFx = tremblement, flou, déchirure (-1 = non), grosse bulle ;
     * vTap = point touché (xy), décalage de phase.
     */
    const val BUBBLE_FS = PRECISION + """
uniform sampler2D uBg;
uniform sampler2D uNoise;
uniform vec2 uInvRes;
uniform float uTimeF;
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
    vec2 off = -pn * bend * R * uInvRes * 1.15;
    vec3 refr;
    refr.r = texture2D(uBg, suv + off * 0.90).r;
    refr.g = texture2D(uBg, suv + off).g;
    refr.b = texture2D(uBg, suv + off * 1.10).b;
    float lens = smoothstep(0.50, 0.93, d) * 0.92;

    // reflets du décor : mini-panorama à l'endroit (face avant) et à l'envers (face arrière)
    vec2 rxy = 2.0 * z * pn;
    vec3 env = texture2D(uBg, vec2(0.5) + rxy * 0.46).rgb * 0.62 + texture2D(uBg, vec2(0.5) - rxy * 0.40).rgb * 0.38;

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
    if (vFx.w > 0.5) {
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
varying vec2 vQ;
varying vec4 vCol;
varying vec2 vKp;
void main() {
    vQ = aQ;
    vCol = aCol;
    vKp = aKp;
    gl_Position = vec4(aPosP.x / uResP.x * 2.0 - 1.0, 1.0 - aPosP.y / uResP.y * 2.0, 0.0, 1.0);
}
"""

    /** Particules : 0 halo doux, 1 gouttelette (avec son reflet), 2 onde en anneau, 3 étoile scintillante. */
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
}
