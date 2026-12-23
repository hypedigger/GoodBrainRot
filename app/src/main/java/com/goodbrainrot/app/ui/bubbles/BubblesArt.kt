package com.goodbrainrot.app.ui.bubbles

// ===========================================================================
// « Les bulles » — ce qui peuple les mondes : les visiteurs qui traversent le décor quand il s'embellit.
// Tout est dessiné par distances signées, comme le canard (BubblesShaders) : aucun fichier image.
// ===========================================================================

internal object BubblesArt {
    const val SDF = """
float ell(vec2 p, vec2 c, vec2 r) {
    return (length((p - c) / r) - 1.0) * min(r.x, r.y);
}
vec3 hueOf(float h) { return 0.5 + 0.5 * cos(6.2832 * (h + vec3(0.0, 0.33, 0.67))); }
"""

    /**
     * Un visiteur par rectangle, dessiné avec BubblesShaders.DECO_VS (il regarde vers +x, y vers le haut).
     * uGu = (genre, temps, teinte, opacité) ; uGp = taille d'un pixel dans ce repère. Alpha pré-multiplié.
     */
    const val GUEST_FS = BubblesShaders.PRECISION + SDF + """
uniform vec4 uGu;
uniform float uGp;
varying vec2 vQ;
vec4 over(vec4 back, vec3 c, float m) { return vec4(back.rgb * (1.0 - m) + c * m, back.a * (1.0 - m) + m); }
float cov(float d) { return 1.0 - smoothstep(-uGp, uGp, d); }
void main() {
    vec2 p = vQ;
    float k = uGu.x;
    float t = uGu.y;
    vec3 hu = mix(hueOf(uGu.z), vec3(1.0, 0.95, 0.85), 0.22);
    vec4 o = vec4(0.0);
    if (k < 0.5) {
        // poisson : corps ovale, queue en éventail, deux rayures blanches
        float sw = sin(t * 9.0 + p.x * 2.6);
        vec2 b = vec2(p.x, p.y + 0.11 * sw * smoothstep(0.25, -0.95, p.x));
        float tx = b.x + 0.44;
        float tail = max(abs(b.y) - (0.05 - tx * 0.80), max(tx, -tx - 0.36 - 0.10 * abs(b.y)));
        o = over(o, hu * 0.80, cov(tail));
        o = over(o, hu * 0.72, cov(ell(b, vec2(0.02, 0.27), vec2(0.28, 0.17))));
        float body = ell(b, vec2(0.12, 0.0), vec2(0.58, 0.32));
        vec3 c = mix(hu * 0.85, mix(hu, vec3(1.0), 0.45), smoothstep(0.10, -0.30, b.y));
        float st = min(abs(b.x - 0.30 + b.y * b.y * 0.9), abs(b.x + 0.08 + b.y * b.y * 0.9));
        c = mix(c, vec3(1.0, 0.98, 0.94), smoothstep(0.070, 0.045, st));
        c = mix(c, vec3(1.0), 0.45 * smoothstep(0.16, 0.0, length((b - vec2(0.16, 0.17)) * vec2(0.45, 1.6))));
        o = over(o, c, cov(body));
        o = over(o, hu * 0.70, cov(ell(b, vec2(0.06, -0.06 + 0.02 * sw), vec2(0.14, 0.075))));
        o = over(o, vec3(1.0), cov(length(b - vec2(0.47, 0.08)) - 0.085));
        o = over(o, vec3(0.08, 0.08, 0.16), cov(length(b - vec2(0.49, 0.08)) - 0.052));
    } else if (k < 1.5) {
        // tortue : quatre nageoires qui rament, carapace à écailles
        float f = sin(t * 1.9);
        vec3 sk = vec3(0.52, 0.80, 0.52);
        vec2 q = p - vec2(0.30, -0.10); float a = -0.9 - 0.55 * f;
        q = vec2(q.x * cos(a) + q.y * sin(a), -q.x * sin(a) + q.y * cos(a));
        o = over(o, sk * 0.86, cov(ell(q, vec2(0.30, 0.0), vec2(0.36, 0.115))));
        q = p - vec2(-0.42, -0.08); a = -2.35 + 0.35 * f;
        q = vec2(q.x * cos(a) + q.y * sin(a), -q.x * sin(a) + q.y * cos(a));
        o = over(o, sk * 0.86, cov(ell(q, vec2(0.17, 0.0), vec2(0.22, 0.09))));
        o = over(o, sk, cov(ell(p, vec2(0.66, 0.07 + 0.015 * f), vec2(0.21, 0.155))));
        float sh = max(ell(p, vec2(-0.05, -0.08), vec2(0.60, 0.44)), -(p.y + 0.12));
        o = over(o, mix(sk, vec3(1.0, 0.95, 0.70), 0.5), cov(ell(p, vec2(-0.05, -0.12), vec2(0.57, 0.12))));
        vec2 g = vec2(p.x * 4.6 + p.y * 0.8, p.y * 4.8);
        g.x += 0.5 * mod(floor(g.y), 2.0);
        vec2 gf = abs(fract(g) - 0.5);
        float cell = smoothstep(0.50, 0.38, max(gf.x, gf.y));
        vec3 c = mix(vec3(0.36, 0.30, 0.16), mix(vec3(0.62, 0.50, 0.20), vec3(0.95, 0.78, 0.34), smoothstep(-0.1, 0.34, p.y)), cell);
        o = over(o, c, cov(sh));
        o = over(o, vec3(0.08, 0.10, 0.14), cov(length(p - vec2(0.74, 0.11)) - 0.030));
    } else if (k < 2.5) {
        // oiseau au loin : deux ailes qui battent, un petit corps
        float f = sin(t * 5.2);
        float ax = abs(p.x);
        float w = (0.10 + 0.42 * f) * ax * (1.35 - 0.75 * ax) + 0.10 * (1.0 - f) * ax * ax;
        float th = 0.085 * (1.0 - ax * 0.96) + 0.006;
        float d = max(abs(p.y - w) - th, ax - 0.95);
        d = min(d, ell(p, vec2(0.04, -0.03), vec2(0.22, 0.085)));
        vec3 c = mix(vec3(0.24, 0.13, 0.32), vec3(1.00, 0.72, 0.55), 0.55 * smoothstep(-0.05, 0.10, p.y - w));
        c = mix(c, vec3(1.0), step(0.5, uGu.z) * 0.85);
        o = over(o, c, cov(d));
    } else if (k < 3.5) {
        // montgolfière : une voile à fuseaux de couleur, une petite nacelle
        vec2 q = p - vec2(0.0, 0.28);
        float R = 0.60;
        float env = length(q) - R;
        float neck = max(abs(p.x) - mix(0.13, 0.52, smoothstep(-0.48, 0.02, p.y)), max(p.y - 0.10, -0.48 - p.y));
        env = min(env, neck);
        o = over(o, vec3(0.42, 0.26, 0.16), cov(max(abs(abs(p.x) - 0.10 - 0.02 * (p.y + 0.72) * 4.0) - 0.010, max(p.y + 0.46, -0.76 - p.y))));
        float span = sqrt(max(R * R - q.y * q.y, 0.02));
        if (q.y < -0.25) span = mix(0.13, 0.545, smoothstep(-0.76, -0.25, q.y));
        float u = asin(clamp(p.x / span, -1.0, 1.0)) * 0.3183 + 0.5;
        float seg = floor(u * 6.0);
        vec3 c = mix(hu, vec3(1.0, 0.96, 0.88), step(0.5, fract(seg * 0.5)));
        c = mix(c, hueOf(uGu.z + 0.18), step(0.86, abs(sin(q.y * 6.0 + 0.6))) * 0.65);
        c *= 0.72 + 0.34 * smoothstep(-0.7, 0.5, q.y - p.x * 0.6);
        c += vec3(0.35) * smoothstep(0.30, 0.0, length(q - vec2(-0.24, 0.26)));
        o = over(o, c, cov(env));
        o = over(o, mix(vec3(0.50, 0.28, 0.14), vec3(0.78, 0.50, 0.26), step(0.5, fract(p.y * 16.0 + step(0.5, fract(p.x * 9.0)) * 0.5))),
            cov(max(abs(p.x) - 0.125 - (p.y + 0.84) * 0.12, abs(p.y + 0.84) - 0.095)));
        o.rgb += vec3(1.0, 0.62, 0.20) * exp(-length((p - vec2(0.0, -0.50)) * vec2(1.0, 0.8)) * 9.0) * (0.55 + 0.25 * sin(t * 9.0)) * o.a;
    } else if (k > 6.5) {
        // soucoupe : une bulle de verre sur un disque, des feux qui tournent
        float dome = max(length((p - vec2(0.0, 0.08)) * vec2(1.0, 0.95)) - 0.42, -p.y + 0.04);
        o = over(o, mix(vec3(0.30, 0.75, 0.95), vec3(0.85, 1.00, 1.00), smoothstep(0.0, 0.45, p.y - p.x * 0.5)), cov(dome) * 0.80);
        float beam = smoothstep(0.10 + 0.40 * max(-p.y, 0.0), 0.0, abs(p.x)) * smoothstep(-1.0, -0.15, p.y) * step(p.y, -0.08);
        o += vec4(mix(hu, vec3(1.0), 0.4) * beam * 0.40, beam * 0.10);
        float disc = ell(p, vec2(0.0, -0.05), vec2(0.90, 0.21));
        vec3 c = mix(vec3(0.50, 0.42, 0.72), vec3(0.96, 0.92, 1.00), smoothstep(-0.22, 0.14, p.y));
        o = over(o, c, cov(disc));
        float lx = p.x / max(sqrt(1.0 - clamp((p.y + 0.08) * (p.y + 0.08) * 18.0, 0.0, 0.9)), 0.3);
        float u = asin(clamp(lx / 0.88, -1.0, 1.0)) * 2.546 + t * 1.6;
        vec2 lf = vec2((fract(u) - 0.5) * 0.30 * sqrt(max(1.0 - lx * lx, 0.05)), p.y + 0.08);
        o = over(o, mix(hueOf(floor(u) * 0.21), vec3(1.0), 0.30), cov(length(lf) - 0.058) * step(abs(p.x), 0.80));
    } else if (k > 5.5) {
        // comète : une tête d'étoile et sa chevelure arc-en-ciel, vers l'arrière
        float x = 0.72 - p.x;
        float w = 0.05 + 0.13 * x;
        float tl = exp(-p.y * p.y / (w * w)) * smoothstep(1.70, 0.0, x) * step(0.0, x);
        float hd = length(p - vec2(0.72, 0.0));
        vec3 c = mix(hueOf(uGu.z + p.y / w * 0.16 + x * 0.12), vec3(1.0), 0.35);
        float g = exp(-hd * 9.0);
        o = vec4(c * tl * 0.80 + vec3(1.0, 0.97, 0.88) * (g * 0.9 + exp(-hd * hd * 260.0)), tl * 0.25 + g * 0.4);
        o *= smoothstep(1.0, 0.86, max(abs(p.x), abs(p.y)));
    } else if (k > 4.5) {
        // ballon en forme de cœur, brillant, au bout de sa ficelle
        float sx = 0.045 * sin(p.y * 7.0 + t * 1.6) * smoothstep(-0.25, -0.9, p.y);
        o = over(o, vec3(1.0, 0.97, 0.95), cov(max(abs(p.x - sx) - 0.014, max(p.y + 0.28, -0.97 - p.y))) * 0.85);
        vec2 q = vec2(abs(p.x), p.y - 0.30);
        float lobe = length(q - vec2(0.29, 0.20)) - 0.335;
        vec2 e = q - vec2(0.0, -0.60);
        float tip = max(dot(e, vec2(0.755, -0.655)), q.y - 0.20);
        float d = min(lobe, tip);
        vec3 c = hu * (0.72 + 0.36 * smoothstep(-0.5, 0.5, p.y - 0.3 - p.x * 0.6));
        c += vec3(0.62) * smoothstep(0.17, 0.05, length((p - vec2(-0.32, 0.60)) * vec2(1.0, 1.35)));
        c += vec3(0.22) * smoothstep(-0.10, 0.0, d) * smoothstep(0.1, 0.5, p.x - p.y + 0.2);
        o = over(o, c, cov(d) * 0.96);
        o = over(o, hu * 0.70, cov(max(abs(p.x) - 0.05 - (-0.26 - p.y) * 0.5, abs(p.y + 0.315) - 0.045)));
    } else {
        // lanterne de papier : elle éclaire autour d'elle
        float fl = 0.88 + 0.08 * sin(t * 7.0) + 0.04 * sin(t * 17.0);
        float hw = 0.36 + 0.12 * p.y;
        float d = max(abs(p.x) - hw, abs(p.y) - 0.46) - 0.06;
        float halo = exp(-max(d, 0.0) * 5.0) * 0.42 * fl * smoothstep(1.0, 0.55, length(p));
        o = vec4(vec3(1.00, 0.58, 0.20) * halo, halo * 0.25);
        float gl = exp(-length((p - vec2(0.0, -0.34)) * vec2(1.0, 0.75)) * 2.3) * fl;
        vec3 c = mix(vec3(0.86, 0.26, 0.12), vec3(1.00, 0.74, 0.30), clamp(gl * 1.5, 0.0, 1.0));
        c = mix(c, vec3(1.00, 0.97, 0.78), smoothstep(0.55, 1.0, gl));
        c *= 1.0 - 0.18 * smoothstep(0.03, 0.0, abs(abs(p.x) - hw * 0.45));
        o = over(o, c, cov(d));
        o = over(o, vec3(0.42, 0.16, 0.10), cov(max(abs(p.x) - 0.33, abs(p.y + 0.50) - 0.030)));
    }
    gl_FragColor = o * uGu.w;
}
"""
}
