package com.goodbrainrot.app.ui.body

// ===========================================================================
// Les parois vivantes du corps, calculées point par point : un seul couloir souple dont la forme, la couleur et le
// mouvement changent d'un lieu à l'autre (mêmes limites que BodyTrip). Couleurs de bonbon, matière vernie qui laisse
// passer la lumière : rien de médical, rien qui fasse peur.
// ===========================================================================
internal object BodyShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\n"

    /** Forme du couloir : son axe, ses lieux, son rayon à l'endroit (s, angle). uPulse : battement, vague qui pousse (s), souffle, trouble. */
    private const val SHAPE = """
uniform float uTime; uniform vec4 uPulse;
vec3 axis(float s) { return vec3(2.2 * sin(s * 0.045) + 1.1 * sin(s * 0.11 + 1.3), 1.6 * sin(s * 0.037 + 0.7) + 0.8 * sin(s * 0.093), -s); }
float bell(float s, float a, float b, float k) { return smoothstep(a - k, a + k, s) * (1.0 - smoothstep(b - k, b + k, s)); }
float hh(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float nz(vec2 p, float per) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f); float a = mod(i.x, per), b = mod(i.x + 1.0, per); return mix(mix(hh(vec2(a, i.y)), hh(vec2(b, i.y)), f.x), mix(hh(vec2(a, i.y + 1.0)), hh(vec2(b, i.y + 1.0)), f.x), f.y); }
// une case sur deux est décalée : des bulles serrées comme dans un nid d'abeilles
float cells(vec2 p, float per) { float d = 9.0; vec2 i = floor(p); for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) { vec2 c = i + vec2(float(x), float(y)); vec2 k = vec2(mod(c.x, per), c.y); vec2 o = c + 0.5 + 0.30 * (vec2(hh(k), hh(k + 17.0)) - 0.5) + vec2(0.5 * mod(c.y, 2.0), 0.0); d = min(d, length(p - o)); } return d; }
"""

    const val WALL_VS = HEAD + SHAPE + """
layout(location = 0) in vec2 aPos; uniform mat4 uVP; uniform vec2 uSpan;
out vec3 vWp; out vec3 vN; out vec3 vP; out vec3 vHi; out vec3 vLo; out vec4 vMat;
uniform vec3 uHi[9]; uniform vec3 uLo[9];
void zones(float s, out float w[9]) {
    w[0] = 1.0 - smoothstep(13.0, 19.0, s); w[1] = bell(s, 16.0, 50.0, 3.0); w[2] = bell(s, 50.0, 80.0, 4.0); w[3] = bell(s, 80.0, 122.0, 3.0);
    w[4] = bell(s, 122.0, 152.0, 2.5) + bell(s, 206.0, 216.0, 3.0) + bell(s, 246.0, 266.0, 3.0) + smoothstep(293.0, 299.0, s);
    w[5] = bell(s, 152.0, 182.0, 1.2); w[6] = bell(s, 183.0, 205.0, 2.0); w[7] = bell(s, 216.0, 246.0, 3.0); w[8] = bell(s, 266.0, 296.0, 3.0);
}
float radius(float w[9], float s, float th, out float fold) {
    float t = uTime, u = th / 6.2831853, d = 0.0, f = 0.0, q, sum = 0.0; for (int i = 0; i < 9; i++) sum += w[i];
    float r = w[0] * 4.4 + w[1] * 2.5 + w[2] * 7.2 + w[3] * 3.3 + w[4] * 3.6 + w[5] * 10.5 + w[6] * 5.6 + w[7] * 6.2 + w[8] * 8.2;
    if (w[0] > 0.0) { d += w[0] * 0.25 * nz(vec2(u * 6.0, s * 0.3), 6.0); f += w[0] * 0.8; }
    if (w[1] > 0.0) { q = 0.5 + 0.5 * sin(s * 1.15 + th * 2.0); d += w[1] * (0.10 - 0.42 * q); f += w[1] * (0.25 + 0.75 * q); float x = s - uPulse.y; d -= w[1] * 0.85 * exp(-x * x * 0.22); }
    if (w[2] > 0.0) { q = 0.5 + 0.5 * sin(th * 8.0 + 1.6 * sin(s * 0.30 + th) + 0.9 * sin(s * 0.55 + t * 0.3)); d += w[2] * (0.35 - 0.80 * q + 0.35 * (1.0 + uPulse.w) * sin(t * 0.8 - s * 0.35 + 2.0 * sin(th))); f += w[2] * q; }
    if (w[3] > 0.0) { q = 0.5 + 0.5 * cos(s * 1.35 + 0.8 * sin(th * 2.0 + s * 0.13) + 0.4 * sin(th * 3.0)); d += w[3] * (0.20 - 0.55 * q + 0.14 * sin(t * 1.2 - s * 0.5)); f += w[3] * (0.2 + 0.8 * q); }
    if (w[4] > 0.0) { q = nz(vec2(u * 8.0, s * 0.35), 8.0); d += w[4] * (-0.28 * q + 0.22 * uPulse.x * sin(s * 0.5 - t * 2.0)); f += w[4] * (0.4 + 0.6 * q); }
    if (w[5] > 0.0) { q = 0.5 + 0.5 * cos(s * 0.95 + 0.5 * sin(th)); d -= w[5] * 0.9 * q * q; f += w[5] * (0.35 + 0.65 * q); }
    if (w[6] > 0.0) { q = 0.5 + 0.5 * cos(th * 6.0 + 1.3 * sin(s * 0.24) + 0.5 * sin(s * 0.5 + th * 2.0)); d += w[6] * (0.25 - 1.0 * q); f += w[6] * (0.2 + 0.8 * q); r *= 1.0 - 0.17 * w[6] * uPulse.x; }
    if (w[7] > 0.0) { float c = cells(vec2(u * 11.0, s * 0.36), 11.0); q = sqrt(max(0.0, 1.0 - c * c / 0.33)); d += w[7] * (0.6 - 1.55 * q * (0.80 + 0.32 * uPulse.z)); f += w[7] * q; }
    if (w[8] > 0.0) { q = sin(th * 4.0 + 1.9 * sin(s * 0.40 + 1.2 * sin(th)) + 0.8 * sin(s * 0.75 - th * 2.0)); q = 1.24 * q * q / (q * q + 0.24); d += w[8] * (0.4 - 0.7 * q); f += w[8] * q; }
    fold = clamp(f / sum, 0.0, 1.0); r = r / sum + d / sum;
    return r * (1.0 - 0.62 * bell(s, 181.2, 184.0, 0.9)) * (1.0 + 0.012 * sin(t * 1.1 + s * 0.3));
}
void main() {
    float s = uSpan.x + uSpan.y * (0.35 * aPos.x + 0.65 * aPos.x * aPos.x), th = aPos.y * 6.2831853, f, g; float w[9]; float e = 0.06;
    vec3 c = axis(s), t = normalize(axis(s + 0.05) - axis(s - 0.05)), n = normalize(vec3(0.0, 1.0, 0.0) - t * t.y), b = cross(t, n), c2 = axis(s + e);
    zones(s, w); float r = radius(w, s, th, f), rt = radius(w, s, th + 0.02, g); vec3 hi = vec3(0.0), lo = vec3(0.0); float sum = 0.0; for (int i = 0; i < 9; i++) { hi += uHi[i] * w[i]; lo += uLo[i] * w[i]; sum += w[i]; }
    vMat = vec4(w[7], w[8], w[2], w[5]) / sum; float w2[9]; zones(s + e, w2); float rs = radius(w2, s + e, th, g);
    vec3 dir = n * cos(th) + b * sin(th), p = c + dir * r; vec3 pt = c + (n * cos(th + 0.02) + b * sin(th + 0.02)) * rt, ps = c2 + dir * rs;
    vN = normalize(cross(pt - p, ps - p)); vWp = p; vP = vec3(s, th / 6.2831853, f); vHi = hi / sum; vLo = lo / sum; gl_Position = uVP * vec4(p, 1.0);
}
"""

    const val WALL_FS = HEAD + SHAPE + """
in vec3 vWp; in vec3 vN; in vec3 vP; in vec3 vHi; in vec3 vLo; in vec4 vMat; out vec4 frag;
uniform vec3 uEye; uniform vec3 uLamp; uniform float uExpo; uniform vec4 uSpark; uniform vec3 uShade;
vec3 aces(vec3 c) { c *= uExpo; return clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0); }
void main() {
    float f = vP.z, s = vP.x, u = vP.y; vec3 base = mix(vLo, vHi, smoothstep(0.0, 0.85, f)); base *= base; // couleurs données telles qu'à l'écran
    base *= 0.90 + 0.20 * nz(vec2(u * 40.0, s * 2.0), 40.0);
    vec3 n = normalize(vN), v = uEye - vWp; float dist = length(v); v /= dist; if (dot(n, v) < 0.0) n = -n;
    n = normalize(n + 0.10 * (vec3(nz(vec2(u * 60.0, s * 3.4), 60.0), nz(vec2(u * 60.0 + 31.0, s * 3.4), 60.0), 0.5) - 0.5));
    float nv = max(dot(n, v), 0.0), ao = 0.50 + 0.50 * f;
    vec3 L = uLamp - vWp; float d = length(L); L /= d; float att = min(30.0 / (d * d + 16.0), 0.85);
    vec3 top = normalize(vec3(-0.35, 0.85, 0.40));
    vec3 c = base * (vec3(1.7, 1.45, 1.35) * max((dot(n, L) + 0.35) / 1.35, 0.0) * att + vec3(1.6, 1.16, 1.26) * (0.55 + 0.45 * dot(n, top))) * ao;
    c += base * vec3(1.9, 0.9, 0.9) * pow(1.0 - nv, 2.0) * 0.8 * f; // la matière s'éclaire en transparence sur ses bords
    // vernis : la lampe, une grande fenêtre douce au-dessus, le liseré
    vec3 r = reflect(-v, n); float win = smoothstep(0.45, 0.62, r.y) * smoothstep(1.0, 0.80, r.y) * smoothstep(-0.7, -0.2, r.x) * smoothstep(0.75, 0.35, r.x);
    c += vec3(1.0, 0.90, 0.90) * (pow(max(dot(n, normalize(L + v)), 0.0), 60.0) * 0.45 * att + win * 0.12 + pow(1.0 - nv, 4.0) * 0.07) * ao;
    // sous le sous-marin, une ombre douce
    vec3 q = vWp - uShade; c *= 1.0 - 0.35 * exp(-dot(q.xz, q.xz) * 0.9) * smoothstep(0.0, -1.0, q.y);
    float glow = 0.0;
    if (vMat.y > 0.01) { // le cerveau : des étincelles d'idées courent dans les sillons
        float a = fract(s * 0.10 - uTime * 0.45 + 3.0 * hh(vec2(floor(u * 10.0), 3.0))); float k = pow(a, 14.0) * smoothstep(0.55, 0.1, f) * (0.35 + 1.4 * uSpark.x) * vMat.y; float all = uSpark.x * vMat.y * smoothstep(0.7, 0.0, f) * (0.5 + 0.5 * sin(s * 1.4 - uTime * 9.0));
        c += vec3(1.0, 0.85, 0.35) * (k * 3.4 + all * 1.4); glow = clamp(k + all * 0.6, 0.0, 1.0); }
    if (vMat.x > 0.01) c += vec3(0.25, 0.42, 0.75) * vMat.x * f * 0.45 * (0.6 + 0.4 * uPulse.z); // les poumons : pleins de ciel
    vec3 deep = mix(vLo, vHi, 0.72); deep = deep * deep * 1.5 + vec3(0.10, 0.03, 0.05);
    c = mix(c, deep, 1.0 - exp(-max(dist - 9.0, 0.0) * (0.045 - 0.02 * vMat.w - 0.025 * vMat.y)));
    frag = vec4(sqrt(aces(c)), glow * 0.8);
}
"""
}
