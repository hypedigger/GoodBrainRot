package com.goodbrainrot.app.ui.bubbles

// ===========================================================================
// « Les bulles » — les mondes à débloquer (décors plein cadre, mêmes conventions que BubblesShaders) et la surprise
// de chaque monde. Tout est procédural : aucun fichier image.
// ===========================================================================

internal object BubblesWorldsArt {
    // ------------------------------------------------------------------ deux mondes de plus

    /** Ciel de bonbons : nuages en barbe à papa, collines nappées de sucre glace, sucettes, pluie de vermicelles. */
    const val CANDY_FS = BubblesShaders.SCENE_HEAD + BubblesShaders.STARS + """
// vermicelles de sucre : un bâtonnet penché par case, une couleur chacun (alpha = force)
vec4 sprinkles(vec2 p, float n, float thr) {
    vec2 g = p * n;
    vec2 id = floor(g);
    vec2 f = g - id - 0.5;
    vec4 h = texture2D(uNoise, (id + 0.5) / 256.0);
    float an = h.b * 6.2832;
    f -= 0.22 * (vec2(h.a, h.b) - 0.5);
    f = vec2(f.x * cos(an) + f.y * sin(an), -f.x * sin(an) + f.y * cos(an));
    f.x -= clamp(f.x, -0.15, 0.15);
    float m = smoothstep(0.085, 0.055, length(f)) * step(thr, fract(h.a * 7.0 + h.b * 3.0));
    return vec4(mix(bowHue(h.a), vec3(1.0), 0.15), m);
}
void main() {
    float asp = uSize.x / uSize.y;
    float y = vUv.y;
    vec2 p = vec2(vUv.x * asp, y);
    float t = uTime;

    vec3 col = mix(vec3(1.00, 0.87, 0.74), vec3(1.00, 0.66, 0.80), smoothstep(0.18, 0.50, y));
    col = mix(col, vec3(0.72, 0.62, 0.97), smoothstep(0.44, 0.78, y));
    col = mix(col, vec3(0.42, 0.70, 0.99), smoothstep(0.72, 1.05, y));

    // cinquième palier : de grands rayons pastel tournent derrière les collines
    vec2 sc = vec2(asp * 0.5, 0.20);
    float sa = atan(p.y - sc.y, p.x - sc.x);
    float sl = length(p - sc);
    col = mix(col, vec3(1.0, 0.98, 0.86), wk(5.0) * smoothstep(-0.15, 0.25, sin(sa * 14.0 + t * 0.18)) * exp(-sl * 1.3) * 0.62);

    // nuages en barbe à papa, roses et bleus
    vec2 cp = vec2(p.x * 0.30 + t * 0.0032, y * 0.40 + 0.13);
    float wr = nG(cp * 0.8 + 0.3) - 0.5;
    float d1 = fbm(cp + wr * 0.025);
    float d2 = fbm(cp + wr * 0.025 + vec2(-0.008, 0.014));
    float dens = smoothstep(0.455, 0.565, d1 * (0.70 + 0.40 * smoothstep(0.28, 0.62, y)));
    float lit = clamp(0.52 + (d1 - d2) * 8.0, 0.0, 1.0);
    vec3 cl = mix(vec3(0.95, 0.50, 0.74), vec3(1.00, 0.95, 0.96), lit);
    cl = mix(cl, mix(vec3(0.52, 0.66, 0.97), vec3(0.94, 0.99, 1.00), lit), smoothstep(0.42, 0.62, nR(cp * 1.1 + 0.6)));
    col = mix(col, cl, dens * 0.96);

    // troisième palier : l'arc-en-ciel
    if (uWon > 2.0) {
        vec4 rb = bow(p, vec2(asp * 0.52, 0.12), 0.34 + 0.18 * min(asp, 1.2), 0.095);
        col = mix(col, rb.rgb * 0.70 + 0.34, rb.a * 0.80 * wk(3.0));
    }
    // quatrième palier : étoiles en sucre
    if (uWon > 3.0) col += vec3(1.00, 0.98, 0.80) * wk(4.0) * smoothstep(0.40, 0.60, y)
        * (starLayer(p, 15.0, 0.45, 0.15) + starLayer(p + 3.7, 7.0, 0.50, 0.11)) * 1.3;

    // colline du fond : menthe, nappée de sucre glace qui coule
    float h1 = 0.250 + 0.090 * nR(vec2(p.x * 0.25 + 0.41, 0.23)) + 0.02 * sin(p.x * 5.0);
    float drip = 0.030 + 0.024 * sin(p.x * 34.0) * sin(p.x * 13.0 + 1.0);
    vec3 g1 = mix(vec3(0.45, 0.80, 0.72), vec3(0.66, 0.94, 0.84), smoothstep(h1 - 0.12, h1, y));
    g1 = mix(g1, vec3(1.00, 0.96, 0.97), smoothstep(h1 - drip - 0.004, h1 - drip + 0.004, y));
    col = mix(col, g1, smoothstep(h1 + 0.003, h1 - 0.003, y));

    // sucettes : deux au départ, les autres poussent au premier palier
    for (int i = 0; i < 6; i++) {
        float fi = float(i);
        float gr = i < 2 ? 1.0 : wk(1.0);
        if (gr <= 0.0) continue;
        float bx = (fract(fi * 0.381 + 0.16) * 0.92 + 0.04) * asp;
        float R = (0.036 + 0.020 * fract(fi * 0.618 + 0.4)) * gr * min(1.0, 0.70 + 0.45 * asp);
        float hh = 0.20 + (0.11 + 0.10 * fract(fi * 0.73)) * gr;
        float sway = 0.006 * sin(t * 0.8 + fi * 2.0);
        vec2 q = p - vec2(bx + sway, hh);
        float stick = smoothstep(0.0062, 0.0038, abs(p.x - bx - sway * smoothstep(0.1, hh, y))) * step(y, hh);
        col = mix(col, mix(vec3(0.86, 0.80, 0.90), vec3(1.0), step(0.5, fract(y * 34.0 + p.x * 30.0))), stick);
        float r = length(q);
        float sw = fract(atan(q.y, q.x) * 0.4775 + r / max(R, 0.001) * 1.25 - t * 0.05);
        vec3 cA = mix(bowHue(fract(fi * 0.27 + 0.02)), vec3(1.0, 0.4, 0.6), 0.25);
        vec3 lc = mix(cA, vec3(1.0, 0.97, 0.95), smoothstep(0.44, 0.50, abs(sw - 0.5) + 0.22));
        lc *= 0.84 + 0.20 * smoothstep(-R, R, q.y - q.x);
        lc += 0.45 * smoothstep(0.45, 0.0, length(q / max(R, 0.001) - vec2(-0.38, 0.45)));
        col = mix(col, lc, smoothstep(R + 0.002, R - 0.002, r));
    }

    // colline du milieu : fraise, semée de vermicelles
    float h2 = 0.150 + 0.085 * nG(vec2(p.x * 0.31 + 0.15, 0.61)) + 0.015 * sin(p.x * 7.0 + 2.0);
    float drip2 = 0.026 + 0.020 * sin(p.x * 41.0 + 1.0) * sin(p.x * 17.0);
    vec3 g2 = mix(vec3(0.90, 0.36, 0.52), vec3(1.00, 0.58, 0.68), smoothstep(h2 - 0.11, h2, y));
    vec4 sp = sprinkles(p, 26.0, 0.40);
    float ice = smoothstep(h2 - drip2 - 0.004, h2 - drip2 + 0.004, y);
    g2 = mix(g2, vec3(1.00, 0.93, 0.80), ice);
    g2 = mix(g2, sp.rgb, sp.a * 0.9);
    col = mix(col, g2, smoothstep(h2 + 0.003, h2 - 0.003, y));

    // devant : chocolat brillant
    float h3 = 0.060 + 0.070 * nR(vec2(p.x * 0.27 + 0.73, 0.87)) + 0.012 * sin(p.x * 9.0);
    vec3 g3 = mix(vec3(0.26, 0.11, 0.12), vec3(0.52, 0.26, 0.20), smoothstep(h3 - 0.09, h3, y));
    g3 += vec3(0.42, 0.28, 0.24) * smoothstep(0.012, 0.0, abs(y - h3 + 0.014)) * (0.5 + 0.5 * nG(vec2(p.x * 1.4, 0.3)));
    col = mix(col, g3, smoothstep(h3 + 0.003, h3 - 0.003, y));

    // deuxième palier : il pleut des vermicelles
    if (uWon > 1.0) {
        vec4 s1 = sprinkles(p + vec2(0.02 * sin(t * 0.7), t * 0.055), 13.0, 0.66);
        col = mix(col, s1.rgb, s1.a * wk(2.0) * 0.92);
    }
    gl_FragColor = finish(col);
}
"""

    /** Espace : nébuleuse, planète à anneaux, sol lunaire ; puis cristaux, galaxie, lune et rubans de lumière. */
    const val SPACE_FS = BubblesShaders.SCENE_HEAD + BubblesShaders.STARS + """
void main() {
    float asp = uSize.x / uSize.y;
    float y = vUv.y;
    vec2 p = vec2(vUv.x * asp, y);
    float t = uTime;
    float unit = min(1.0, 0.62 + 0.42 * asp);

    vec3 col = mix(vec3(0.17, 0.07, 0.36), vec3(0.025, 0.02, 0.12), smoothstep(0.05, 0.95, y));
    // nébuleuse
    vec2 np = p * 0.17 + vec2(t * 0.0012, 0.21);
    float wr = nR(np * 1.3 + 0.4) - 0.5;
    float n1 = fbm(np + wr * 0.045);
    float n2 = fbm(np * 1.25 + vec2(0.47, 0.13) - wr * 0.05);
    float gain = 0.62 + 0.42 * wk(1.0) + 0.18 * wk(5.0);
    col += vec3(0.86, 0.22, 0.62) * smoothstep(0.40, 0.72, n1) * 0.66 * gain;
    col += vec3(0.10, 0.52, 0.86) * smoothstep(0.42, 0.76, n2) * 0.70 * gain;
    col += vec3(1.00, 0.62, 0.40) * smoothstep(0.58, 0.80, n1 * 0.6 + n2 * 0.5) * 0.45 * wk(1.0);
    col += vec3(0.95, 0.95, 1.00) * (starLayer(p, 34.0, 0.42, 0.070) * 0.85 + starLayer(p + 3.7, 12.0, 0.55, 0.085) * 1.3);

    // troisième palier : une galaxie spirale
    if (uWon > 2.0) {
        vec2 q = p - vec2(asp * 0.25, 0.85);
        q = vec2(q.x * 0.90 + q.y * 0.44, (-q.x * 0.44 + q.y * 0.90) * 1.75) / (0.15 * unit);
        float r = length(q);
        float arm = 0.5 + 0.5 * cos(2.0 * atan(q.y, q.x) - 6.0 * log(r + 0.10) - t * 0.10);
        float br = exp(-r * 2.1) * (0.30 + 0.95 * arm * arm) + exp(-r * 9.0) * 1.3;
        col += mix(vec3(0.55, 0.65, 1.00), vec3(1.00, 0.86, 0.66), exp(-r * 3.0)) * br * wk(3.0);
    }

    // cinquième palier : un ruban de lumière traverse le ciel
    if (uWon > 4.0) {
        float base = 0.52 + 0.22 * (nR(vec2(p.x * 0.22 + t * 0.005, 0.37)) - 0.5) + 0.05 * sin(p.x * 3.0 + t * 0.15);
        float hh = y - base;
        float ray = 0.45 + 0.55 * nG(vec2(p.x * 1.6 + t * 0.01, 0.15));
        col += bowHue(fract(p.x * 0.45 + hh * 2.0 + t * 0.03)) * smoothstep(-0.03, 0.01, hh) * exp(-max(hh, 0.0) * 7.0) * ray * 0.60 * wk(5.0);
    }

    // planète à anneaux
    vec2 pc = vec2(asp * 0.65, 0.73);
    float R = 0.115 * unit;
    vec2 q = p - pc;
    q = vec2(q.x * 0.94 + q.y * 0.34, -q.x * 0.34 + q.y * 0.94);
    float d = length(q);
    vec2 rq = vec2(q.x, q.y * 3.6);
    float rr = length(rq) / R;
    float ringM = smoothstep(1.32, 1.36, rr) * smoothstep(2.10, 2.04, rr);
    vec3 ringC = mix(vec3(1.00, 0.80, 0.55), vec3(0.98, 0.56, 0.70), smoothstep(1.4, 2.0, rr)) * (0.60 + 0.55 * nR(vec2(rr * 0.62, 0.2)));
    ringM *= 0.90 - 0.55 * smoothstep(0.035, 0.0, abs(rr - 1.72));
    col += vec3(0.95, 0.55, 0.45) * exp(-max(d - R, 0.0) * 16.0) * 0.22;
    col = mix(col, ringC, ringM);
    if (d < R + 0.004) {
        float z = sqrt(max(1.0 - d * d / (R * R), 0.0));
        float band = q.y / R + 0.10 * (nG(vec2(q.x / R * 0.10 + t * 0.004, q.y / R * 0.22)) - 0.5) * 4.0;
        vec3 pl = mix(vec3(0.98, 0.56, 0.42), vec3(1.00, 0.84, 0.62), 0.5 + 0.5 * sin(band * 9.0));
        pl = mix(pl, vec3(0.86, 0.38, 0.52), smoothstep(0.75, 1.0, sin(band * 5.0 + 1.0)) * 0.8);
        float li = clamp(dot(vec3(q / R, z), vec3(-0.52, 0.52, 0.68)), 0.0, 1.0);
        pl *= 0.22 + 0.95 * li;
        pl *= 1.0 - 0.40 * smoothstep(0.10, 0.02, abs(rq.y / R * 0.28 + 0.12)) ;
        col = mix(col, pl, smoothstep(R + 0.002, R - 0.002, d));
        col = mix(col, ringC, ringM * step(q.y, 0.0));
    }

    // quatrième palier : une petite lune turquoise se lève
    if (uWon > 3.0) {
        vec2 m = p - vec2(asp * 0.21, mix(0.10, 0.56, wk(4.0)));
        float Rm = 0.050 * unit;
        float md = length(m) / Rm;
        float mz = sqrt(max(1.0 - md * md, 0.0));
        float cr = nR(m * 2.4 + 0.3) * 0.6 + nG(m * 5.0) * 0.4;
        vec3 mc = mix(vec3(0.30, 0.70, 0.78), vec3(0.70, 1.00, 0.92), smoothstep(0.35, 0.65, cr));
        mc *= 0.25 + 0.95 * clamp(dot(vec3(m / Rm, mz), vec3(-0.52, 0.52, 0.68)), 0.0, 1.0);
        col += vec3(0.30, 0.85, 0.85) * exp(-max(md - 1.0, 0.0) * 2.2) * 0.22 * wk(4.0);
        col = mix(col, mc, smoothstep(1.03, 0.97, md));
    }

    // deuxième palier : des cristaux lumineux sortent du sol
    float gx = vUv.x - 0.5;
    float gy = 0.150 - 0.16 * gx * gx + 0.022 * (nR(vec2(p.x * 0.7 + 0.2, 0.44)) - 0.5) + 0.010 * nG(vec2(p.x * 2.6, 0.7));
    if (uWon > 1.0) for (int i = 0; i < 8; i++) {
        float fi = float(i);
        float bx = (fi + 0.5 + 0.55 * sin(fi * 5.3)) / 8.0 * asp;
        float H = (0.070 + 0.090 * fract(fi * 0.618 + 0.2)) * wk(2.0) * unit;
        vec2 c = vec2(p.x - bx, y - 0.105);
        c.x -= c.y * 0.28 * sin(fi * 2.7);
        float w = 0.021 * unit * min(1.0, (H + 0.045 - c.y) / 0.040);
        float m = smoothstep(w, w - 0.003, abs(c.x)) * step(c.y, H + 0.045) * step(0.0, c.y);
        vec3 cc = mix(bowHue(fract(fi * 0.23 + 0.45)), vec3(1.0), 0.18);
        float glow = exp(-abs(c.x) * 26.0) * exp(-abs(c.y - H * 0.5) * 11.0) * 0.38;
        col += cc * glow * wk(2.0) * (0.75 + 0.25 * sin(t * 1.4 + fi));
        col = mix(col, cc * (c.x > 0.0 ? 0.62 : 1.05) + 0.25 * smoothstep(0.004, 0.0, abs(c.x)), m * 0.93);
    }

    // sol lunaire, cratères
    vec3 gr = mix(vec3(0.16, 0.10, 0.30), vec3(0.50, 0.38, 0.68), smoothstep(gy - 0.15, gy, y));
    gr *= 0.86 + 0.28 * nG(p * vec2(1.6, 4.0));
    for (int i = 0; i < 6; i++) {
        float fi = float(i);
        vec2 cc = vec2((fract(fi * 0.382 + 0.09)) * asp, 0.018 + 0.080 * fract(fi * 0.618 + 0.35));
        float cr = 0.030 + 0.030 * fract(fi * 0.47 + 0.2);
        float cd = length((p - cc) * vec2(1.0, 2.7)) / cr;
        gr *= 1.0 - 0.38 * smoothstep(1.0, 0.75, cd);
        gr += vec3(0.30, 0.24, 0.40) * smoothstep(0.16, 0.0, abs(cd - 1.0)) * (0.35 + 0.65 * step(p.y, cc.y));
    }
    gr += vec3(0.62, 0.46, 0.80) * smoothstep(0.012, 0.0, gy - y) * 0.55;
    col = mix(col, gr, smoothstep(gy + 0.0025, gy - 0.0025, y));
    gl_FragColor = finish(col);
}
"""

    // ------------------------------------------------------------------ les surprises des autres mondes

    /**
     * À la place du canard, une surprise par monde, dans le même repère que lui (BubblesShaders.DUCK_FS) et avec les mêmes
     * commandes : uDk = (bec 0..1, yeux rieurs, œil fermé, aile en radians), uDa = (opacité, taille d'un pixel).
     * uKd : 1 papillon (ciel du soir), 2 bébé manchot (nuit polaire), 3 bonbon qui vole avec son papier, 4 fusée.
     */
    const val PET_FS = BubblesShaders.PRECISION + BubblesArt.SDF + """
uniform vec4 uDk;
uniform vec2 uDa;
uniform float uKd;
uniform float uTk;
varying vec2 vQ;
vec4 over(vec4 back, vec3 c, float m) { return vec4(back.rgb * (1.0 - m) + c * m, back.a * (1.0 - m) + m); }
float cov(float d) { return 1.0 - smoothstep(-uDa.y, uDa.y, d); }
vec2 rot(vec2 p, float a) { float c = cos(a); float s = sin(a); return vec2(p.x * c + p.y * s, -p.x * s + p.y * c); }
// œil : ouvert (avec son éclat), fermé, ou rieur en accent circonflexe
vec4 eye(vec4 o, vec2 ep, float r) {
    float open = length(ep) - r;
    float shut = max(abs(ep.y) - r * 0.24, abs(ep.x) - r * 1.07);
    float grin = max(abs(length(ep - vec2(0.0, -r * 0.64)) - r * 1.07) - r * 0.30, -(ep.y + r * 0.43));
    float happy = step(0.25, uDk.y);
    float closed = step(0.5, uDk.z) * (1.0 - happy);
    o = over(o, vec3(0.10, 0.07, 0.12), cov(mix(mix(open, shut, closed), grin, happy)));
    return over(o, vec3(1.0), cov(length(ep - vec2(r * 0.32, r * 0.36)) - r * 0.30) * (1.0 - closed) * (1.0 - happy));
}
void main() {
    vec2 p = vQ * 1.5;
    vec4 o = vec4(0.0);
    float glow = exp(-max(length(p) - 0.75, 0.0) * 5.0) * 0.26 * smoothstep(1.5, 1.1, length(p));
    o = vec4(vec3(1.00, 0.95, 0.80) * glow, glow * 0.55);
    if (uKd < 1.5) {
        // papillon : les ailes se referment et s'ouvrent (vues de face)
        float k = 0.42 + 0.58 * abs(cos(uDk.w * 1.25));
        vec2 q = vec2(abs(p.x) / k, p.y);
        vec2 u = rot(q - vec2(0.50, 0.36), -0.55);
        vec2 l = rot(q - vec2(0.40, -0.42), 0.55);
        float up = ell(u, vec2(0.0), vec2(0.50, 0.44));
        float lo = ell(l, vec2(0.0), vec2(0.37, 0.33));
        float d = min(up, lo) * k;
        vec3 wing = mix(vec3(1.00, 0.42, 0.38), vec3(1.00, 0.80, 0.30), smoothstep(0.75, 0.05, length(q - vec2(0.05, 0.05))));
        wing = mix(wing, vec3(0.80, 0.34, 0.86), smoothstep(-0.10, -0.55, q.y));
        float vein = smoothstep(0.035, 0.0, abs(sin(atan(q.y + 0.02, q.x) * 7.0)) * length(q) * 0.5);
        wing = mix(wing, wing * 0.72, vein * 0.7);
        wing = mix(wing, vec3(1.0, 0.97, 0.86), cov(length(u - vec2(0.17, 0.05)) - 0.115));
        wing = mix(wing, vec3(0.36, 0.72, 1.00), cov(length(u - vec2(0.17, 0.05)) - 0.060));
        wing = mix(wing, vec3(1.0, 0.90, 0.60), cov(length(l - vec2(0.10, -0.02)) - 0.075));
        wing = mix(vec3(0.27, 0.10, 0.30), wing, smoothstep(0.0, 0.075, -d));
        wing = mix(wing, vec3(1.0), 0.75 * smoothstep(0.018, 0.0, abs(d + 0.040)) * step(0.0, sin(atan(q.y, q.x) * 26.0)));
        wing *= 0.80 + 0.20 * k;
        o = over(o, wing, cov(d));
        vec2 an = vec2(abs(p.x), p.y);
        float ant = max(abs(an.x - 0.05 - 0.60 * (an.y - 0.55) * (an.y - 0.20)) - 0.014, max(0.50 - an.y, an.y - 0.92));
        o = over(o, vec3(0.27, 0.10, 0.30), cov(min(ant, length(an - vec2(0.215, 0.93)) - 0.045)));
        float body = min(ell(p, vec2(0.0, -0.16), vec2(0.105, 0.50)), length(p - vec2(0.0, 0.42)) - 0.185);
        vec3 bc = mix(vec3(0.32, 0.14, 0.36), vec3(0.58, 0.32, 0.60), smoothstep(-0.10, 0.10, p.y * 0.2 - p.x));
        bc = mix(bc, vec3(1.0, 0.82, 0.42), step(0.55, fract(p.y * 5.5)) * step(p.y, 0.12) * 0.85);
        o = over(o, bc, cov(body));
        o = eye(o, p - vec2(-0.072, 0.45), 0.044);
        o = eye(o, p - vec2(0.082, 0.45), 0.044);
        o = over(o, vec3(1.0, 0.62, 0.62), cov(max(abs(length(p - vec2(0.005, 0.385)) - 0.045) - 0.012, p.y - 0.375)));
    } else if (uKd < 2.5) {
        // bébé manchot, une écharpe au cou
        vec3 dk = vec3(0.24, 0.32, 0.50);
        o = over(o, vec3(1.00, 0.62, 0.16), cov(min(ell(p, vec2(-0.20, -0.90), vec2(0.20, 0.085)), ell(p, vec2(0.24, -0.90), vec2(0.20, 0.085)))));
        vec2 fl = rot(p - vec2(-0.44, -0.06), -2.05 + uDk.w * 1.15);
        o = over(o, dk * 0.80, cov(ell(fl, vec2(0.26, 0.0), vec2(0.32, 0.125))));
        vec2 fr = rot(vec2(-p.x, p.y) - vec2(-0.48, -0.06), -2.05 + uDk.w * 1.15);
        o = over(o, dk * 0.80, cov(ell(fr, vec2(0.26, 0.0), vec2(0.32, 0.125))));
        float body = ell(p, vec2(0.0, -0.36), vec2(0.58, 0.56));
        float head = length(p - vec2(0.03, 0.40)) - 0.46;
        float h = clamp(0.5 + 0.5 * (head - body) / 0.14, 0.0, 1.0);
        float sil = mix(head, body, h) - 0.14 * h * (1.0 - h);
        vec3 c = mix(dk, dk * 1.65, smoothstep(-0.2, 0.75, p.y - p.x * 0.35));
        o = over(o, c, cov(sil));
        o = over(o, mix(vec3(0.84, 0.90, 0.98), vec3(1.0), smoothstep(-0.9, -0.1, p.y)), cov(max(ell(p, vec2(0.05, -0.44), vec2(0.42, 0.48)), sil + 0.03)));
        vec2 f = p - vec2(0.10, 0.34);
        o = over(o, vec3(1.0), cov(max(min(length(f - vec2(-0.155, 0.06)) - 0.205, min(length(f - vec2(0.165, 0.06)) - 0.205, ell(f, vec2(0.0, -0.11), vec2(0.27, 0.18)))), sil + 0.03)));
        float sc = max(abs(p.y + 0.02 + 0.10 * p.x * p.x) - 0.085, abs(p.x) - 0.50);
        vec3 sr = mix(vec3(0.93, 0.24, 0.30), vec3(1.0, 0.94, 0.88), step(0.5, fract(p.x * 4.0 + p.y)));
        o = over(o, sr * 0.92, cov(max(abs(p.x + 0.26 + 0.12 * p.y) - 0.085, abs(p.y + 0.27) - 0.20)));
        o = over(o, sr, cov(sc));
        o = over(o, vec3(1.0, 0.62, 0.62), 0.55 * smoothstep(0.105, 0.03, length(f - vec2(-0.235, -0.06))) + 0.55 * smoothstep(0.105, 0.03, length(f - vec2(0.245, -0.06))));
        o = over(o, vec3(0.80, 0.36, 0.08), cov(ell(f, vec2(0.02, -0.095 - 0.055 * uDk.x), vec2(0.085, 0.030 + 0.030 * uDk.x))));
        o = over(o, vec3(1.00, 0.64, 0.16), cov(ell(f, vec2(0.02, -0.045), vec2(0.115, 0.052))));
        o = eye(o, f - vec2(-0.135, 0.075), 0.062);
        o = eye(o, f - vec2(0.165, 0.075), 0.062);
    } else if (uKd < 3.5) {
        // bonbon : une bille tourbillon, et son papier qui bat comme deux ailes
        for (int i = 0; i < 2; i++) {
            float sg = i == 0 ? -1.0 : 1.0;
            vec2 q = rot(vec2(p.x * sg, p.y) - vec2(0.50, 0.0), 0.62 * uDk.w - 0.22);
            float fan = max(abs(q.y) - (0.07 + 0.66 * max(q.x, 0.0)), max(-q.x - 0.10, q.x - 0.66 - 0.035 * cos(q.y * 34.0)));
            float pl = 0.5 + 0.5 * cos(q.y / (0.09 + max(q.x, 0.0) * 0.66) * 12.0);
            vec3 c = mix(vec3(0.98, 0.42, 0.66), vec3(1.00, 0.86, 0.93), pl);
            c = mix(c, vec3(1.0), 0.55 * smoothstep(0.52, 0.60, q.x));
            o = over(o, c, cov(fan) * 0.94);
        }
        float r = length(p);
        float R = 0.60;
        float sw = fract(atan(p.y, p.x) * 0.4775 + r * 1.45 - uTk * 0.12);
        float s3 = floor(sw * 3.0);
        vec3 c = s3 < 0.5 ? vec3(1.00, 0.36, 0.56) : (s3 < 1.5 ? vec3(1.00, 0.95, 0.90) : vec3(0.36, 0.80, 0.95));
        float z = sqrt(max(1.0 - r * r / (R * R), 0.0));
        c *= 0.62 + 0.46 * clamp(dot(vec3(p / R, z), vec3(-0.45, 0.62, 0.64)), 0.0, 1.0);
        c += vec3(0.75) * smoothstep(0.22, 0.05, length((p - vec2(-0.20, 0.28)) * vec2(0.8, 1.35)));
        c += vec3(0.30) * smoothstep(0.86, 1.0, r / R) * smoothstep(0.1, 0.6, p.y - p.x);
        o = over(o, c, cov(r - R));
    } else {
        // fusée : coque blanche, nez et ailerons rouges, un hublot, une flamme qui grandit quand on la touche
        float pw = 0.35 + 0.35 * uDk.x + 0.30 * clamp(uDk.w, 0.0, 1.0);
        float fk = 0.92 + 0.08 * sin(uTk * 31.0);
        vec2 q = p - vec2(0.0, -0.66);
        float fh = (0.24 + 0.46 * pw) * fk;
        float fw = 0.21 * (1.0 - clamp(-q.y / fh, 0.0, 1.0)) * (1.0 + 0.25 * sin(q.y * 14.0 + uTk * 20.0));
        float fd = max(abs(q.x) - fw, max(q.y - 0.05, -q.y - fh));
        o.rgb += vec3(1.0, 0.55, 0.18) * exp(-length((p - vec2(0.0, -0.85)) * vec2(1.4, 1.0)) * 4.5) * pw * 0.8 * smoothstep(1.5, 1.2, length(p));
        o = over(o, mix(vec3(1.00, 0.45, 0.12), vec3(1.00, 0.96, 0.66), smoothstep(0.03, 0.14, -fd)), cov(fd));
        float ax = abs(p.x);
        float fin = max(max(ax - 0.62 + max(p.y + 0.42, 0.0) * 0.95, -p.y - 0.74 - 0.10 * step(0.4, ax)), p.y - 0.02);
        o = over(o, mix(vec3(0.80, 0.14, 0.22), vec3(1.00, 0.36, 0.36), smoothstep(-0.8, 0.0, p.y)), cov(fin));
        float hy = clamp((p.y + 0.62) / 1.66, 0.0, 1.0);
        float bw = 0.36 * sqrt(max(1.0 - pow(hy, 2.4), 0.0)) * (0.80 + 0.40 * smoothstep(0.0, 0.32, hy) * 0.5);
        float hull = max((ax - bw) * 0.86, max(-p.y - 0.62, p.y - 1.04));
        vec3 c = mix(vec3(0.70, 0.76, 0.90), vec3(1.0), smoothstep(0.30, -0.22, p.x));
        c = mix(c, mix(vec3(0.80, 0.14, 0.22), vec3(1.00, 0.40, 0.38), smoothstep(0.25, -0.18, p.x)), smoothstep(0.585, 0.605, p.y + p.x * p.x * 0.4));
        c = mix(c, vec3(1.00, 0.76, 0.24), step(abs(p.y + 0.44 - p.x * p.x * 0.3), 0.060));
        o = over(o, c, cov(hull));
        float hd = length(p - vec2(0.0, 0.18));
        o = over(o, vec3(0.42, 0.48, 0.66), cov(hd - 0.215));
        vec3 gl = mix(vec3(0.10, 0.34, 0.72), vec3(0.50, 0.90, 1.00), smoothstep(-0.10, 0.36, p.y - p.x * 0.6));
        gl += 0.75 * smoothstep(0.075, 0.02, length(p - vec2(-0.065, 0.255)));
        o = over(o, gl, cov(hd - 0.155));
        o = over(o, vec3(0.80, 0.14, 0.22), cov(max(ax - 0.050, max(-p.y - 0.78, p.y + 0.26 - ax))));
    }
    gl_FragColor = o * uDa.x;
}
"""
}
