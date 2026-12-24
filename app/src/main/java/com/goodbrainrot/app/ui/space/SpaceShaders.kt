package com.goodbrainrot.app.ui.space

// ===========================================================================
// « Le voyage dans l'espace » — programmes OpenGL ES 3. Chaque astre est une vraie sphère calculée point par point : bord
// net à toute distance, relief qui accroche la lumière près de l'ombre, atmosphère, anneaux et leurs ombres. Le dessin des
// surfaces est fabriqué une fois, au chargement ([BAKE_FS]), dans des images en cube : rien n'est téléchargé.
// ===========================================================================
internal object SpaceShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp samplerCube;\n"

    private const val NOISE = """
uvec3 pcg(uvec3 v) { v = v * 1664525u + 1013904223u; v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y; v ^= v >> 16u; v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y; return v; }
vec3 h3(ivec3 p) { return vec3(pcg(uvec3(p + 4096)) >> 8u) / 16777215.0; }
float gn(vec3 p) {
    ivec3 i = ivec3(floor(p)); vec3 f = fract(p); vec3 u = f * f * f * (f * (f * 6.0 - 15.0) + 10.0); float r = 0.0;
    for (int k = 0; k < 8; k++) { ivec3 c = ivec3(k & 1, (k >> 1) & 1, k >> 2); vec3 w = mix(1.0 - u, u, vec3(c)); r += w.x * w.y * w.z * dot(h3(i + c) * 2.0 - 1.0, f - vec3(c)); }
    return r * 1.5;
}
float fbm(vec3 p, int n) { float s = 0.0, a = 0.5; for (int i = 0; i < n; i++) { s += a * gn(p); p = p * 2.03 + vec3(17.3, 5.1, 9.7); a *= 0.5; } return s; }
float ridge(vec3 p, int n) { float s = 0.0, a = 0.5; for (int i = 0; i < n; i++) { s += a * (1.0 - abs(gn(p)) * 2.2); p = p * 2.07 + vec3(3.3, 15.1, 7.7); a *= 0.5; } return s; }
"""

    const val BAKE_VS = HEAD + """
layout(location = 0) in vec2 aPos; uniform vec3 uFaceU; uniform vec3 uFaceV; uniform vec3 uFaceN; out vec3 vDir;
void main() { vDir = uFaceN + aPos.x * uFaceU + aPos.y * uFaceV; gl_Position = vec4(aPos, 0.0, 1.0); }
"""

    /** Surfaces : couleur (racine carrée) et relief dans l'alpha. uKind : 1 Mercure, 2 Vénus, 3 Terre, 4 Lune, 5 Mars, 6 Jupiter, 7 Saturne, 8 Uranus, 9 Neptune, 0 bruits communs. */
    const val BAKE_FS = HEAD + NOISE + """
in vec3 vDir; uniform int uKind; uniform sampler2D uMask; out vec4 frag;
vec3 at(float lon, float lat) { lon = radians(lon); lat = radians(lat); return vec3(cos(lat) * sin(lon), sin(lat), cos(lat) * cos(lon)); }
// tache ronde (rayon en degrés), bord bruité
float spot(vec3 p, float lon, float lat, float r) { return 1.0 - smoothstep(0.75, 1.15, degrees(acos(clamp(dot(p, at(lon, lat)), -1.0, 1.0))) / r); }
// chaîne : distance (degrés) au segment
float seg(vec3 p, float lon0, float lat0, float lon1, float lat1) { vec3 a = at(lon0, lat0), b = at(lon1, lat1); float t = clamp(dot(p - a, b - a) / dot(b - a, b - a), 0.0, 1.0); return degrees(length(p - normalize(mix(a, b, t)))); }
// cratères : cuvette, bourrelet, éjectas ; renvoie le relief, et la clarté des plus jeunes dans fresh
float craters(vec3 p, float s, int seed, float lo, inout float fresh) {
    vec3 q = p * s; ivec3 c = ivec3(floor(q)); float h = 0.0;
    for (int k = 0; k < 27; k++) {
        ivec3 i = c + ivec3(k % 3, (k / 3) % 3, k / 9) - 1; vec3 r = h3(i + seed * 91); vec3 r2 = h3(i + seed * 91 + 57);
        float rad = mix(0.15, 0.42, r2.x * r2.x); vec3 o = vec3(i) + 0.2 + 0.6 * r; float ol = length(o); if (abs(ol - s) > 0.5) continue; o *= s / ol;
        if (r2.z < lo) continue;
        float d = length(q - o) / rad; if (d > 1.65) continue;
        float bowl = d < 1.0 ? mix(-0.75, 0.42, d * d * d) : 0.42 * exp(-(d - 1.0) * 5.0);
        h += bowl * rad * smoothstep(1.65, 1.25, d); if (r2.y > 0.86) fresh += smoothstep(1.6, 0.4, d) * 0.45;
    }
    return h / s;
}
void main() {
    vec3 p = normalize(vDir); float lat = degrees(asin(p.y)); float lon = degrees(atan(p.x, p.z)); vec3 c = vec3(0.5); float h = 0.5;
    if (uKind == 0) {
        // nuages de la Terre : bandes, et tourbillons aux latitudes moyennes
        vec3 q = p;
        for (int k = 0; k < 11; k++) { float fk = float(k); vec3 o = at(fk * 67.0 + 168.0 + 15.0 * sin(fk * 5.0), (k % 2 == 0 ? 1.0 : -1.0) * (44.0 + 11.0 * sin(fk * 2.7))); float d = length(p - o); float a = (k % 2 == 0 ? -1.0 : 1.0) * 2.6 * exp(-d * d * 22.0) * smoothstep(0.45, 0.9, length(o - at(3.0, 50.0))); q = mix(o * dot(o, q), q, cos(a)) + sin(a) * cross(o, q); }
        vec3 w = vec3(gn(q * 2.2), gn(q * 2.2 + 9.0), gn(q * 2.2 + 21.0));
        float n = fbm(q * vec3(2.6, 4.6, 2.6) + w * 0.9, 8) + 0.35 * ridge(q * vec3(5.0, 8.0, 5.0) + w, 5) - 0.17;
        float belt = 0.10 * exp(-lat * lat / 60.0) + 0.12 * exp(-pow(abs(lat) - 50.0, 2.0) / 260.0) - 0.13 * exp(-pow(abs(lat) - 23.0, 2.0) / 120.0);
        frag = vec4(0.5 + fbm(p * 3.0, 7) * 0.9, clamp(ridge(p * 4.0, 6) * 0.9, 0.0, 1.0), 0.5 + fbm(p * 22.0, 5) * 0.95, smoothstep(0.06, 0.50, n + belt)); return;
    }
    if (uKind == 1) {
        float f = 0.0; h = fbm(p * 2.5, 6) * 0.05; h += craters(p, 3.0, 1, 0.2, f) + craters(p, 7.0, 2, 0.1, f) + craters(p, 15.0, 3, 0.0, f) * 0.9 + craters(p, 34.0, 4, 0.0, f) * 0.8;
        float t = fbm(p * 3.4, 7) + 0.5; c = mix(vec3(0.17, 0.135, 0.115), vec3(0.56, 0.44, 0.34), clamp(t * 1.1 - 0.05 + h * 2.0, 0.0, 1.0)); c = mix(c, vec3(0.95, 0.88, 0.80), clamp(f * 0.38, 0.0, 0.7)); h = 0.5 + h * 2.2;
    } else if (uKind == 2) {
        vec3 q = p; q.xz = mat2(cos(p.y * 2.4), -sin(p.y * 2.4), sin(p.y * 2.4), cos(p.y * 2.4)) * q.xz;
        vec3 w = vec3(fbm(q * vec3(1.6, 4.5, 1.6), 4), fbm(q * vec3(1.6, 4.5, 1.6) + 7.0, 4), 0.0);
        float t = 0.5 + fbm(q * vec3(1.4, 6.5, 1.4) + w * 2.4, 7) * 1.15 + 0.10 * sin(lat * 0.11 + w.x * 6.0);
        c = mix(vec3(0.52, 0.22, 0.045), vec3(0.88, 0.58, 0.20), smoothstep(0.10, 0.62, t)); c = mix(c, vec3(0.97, 0.84, 0.52), smoothstep(0.55, 1.0, t)); h = 0.5 + t * 0.10;
    } else if (uKind == 3) {
        float n = fbm(p * 9.0, 8); float m = texture(uMask, vec2(lon / 360.0 + 0.5, 0.5 - lat / 180.0)).r + n * 0.50 * (0.6 + 0.4 * fbm(p * 3.0, 3)); float land = smoothstep(0.485, 0.515, m);
        float mt = 0.0;
        mt = max(mt, 1.0 - seg(p, 74.0, 35.0, 97.0, 28.5) / 6.5); mt = max(mt, 0.8 - seg(p, 74.0, 39.0, 100.0, 37.0) / 9.0); mt = max(mt, 1.0 - seg(p, -78.0, -4.0, -70.0, -18.0) / 4.0); mt = max(mt, 1.0 - seg(p, -70.0, -18.0, -72.0, -48.0) / 3.2);
        mt = max(mt, 0.8 - seg(p, -106.0, 33.0, -118.0, 51.0) / 6.0); mt = max(mt, 0.8 - seg(p, -118.0, 51.0, -145.0, 62.0) / 5.0); mt = max(mt, 0.95 - seg(p, 6.5, 45.0, 14.0, 47.0) / 2.2); mt = max(mt, 0.7 - seg(p, 42.0, 42.5, 48.0, 41.0) / 2.4);
        mt = max(mt, 0.55 - seg(p, 36.0, 12.0, 39.0, 7.0) / 5.0); mt = max(mt, 0.55 - seg(p, 60.0, 52.0, 60.0, 65.0) / 3.0); mt = max(mt, 0.6 - seg(p, 8.0, 61.0, 16.0, 67.0) / 3.5); mt = max(mt, 0.5 - seg(p, 46.0, 36.0, 56.0, 29.0) / 4.5);
        float r = ridge(p * 14.0, 6); mt = clamp(mt, 0.0, 1.0) * (0.45 + 0.75 * r);
        float dry = 0.0; dry = max(dry, spot(p, 0.0, 23.0, 14.0)); dry = max(dry, spot(p, 16.0, 23.0, 13.0)); dry = max(dry, spot(p, 28.0, 23.0, 10.0)); dry = max(dry, spot(p, 47.0, 24.0, 12.0)); dry = max(dry, 0.8 * spot(p, 62.0, 36.0, 13.0)); dry = max(dry, 0.8 * spot(p, 102.0, 42.0, 11.0)); dry = max(dry, 0.75 * spot(p, 84.0, 40.0, 9.0));
        dry = max(dry, spot(p, 128.0, -25.0, 13.0)); dry = max(dry, 0.8 * spot(p, 20.0, -24.0, 8.0)); dry = max(dry, 0.8 * spot(p, -111.0, 34.0, 9.0)); dry = max(dry, 0.75 * spot(p, -69.0, -24.0, 5.0)); dry = max(dry, 0.6 * spot(p, -69.0, -44.0, 7.0)); dry = max(dry, 0.7 * spot(p, 44.0, 6.0, 7.0));
        dry = clamp(dry * 1.15 + n * 1.3 - 0.12, 0.0, 1.0);
        vec3 g = mix(vec3(0.12, 0.33, 0.05), vec3(0.025, 0.19, 0.04), exp(-lat * lat / 130.0)); g = mix(g, vec3(0.05, 0.19, 0.06), smoothstep(48.0, 60.0, lat)); g = mix(g, vec3(0.30, 0.36, 0.08), clamp(0.30 + n * 2.0, 0.0, 0.6) * (1.0 - smoothstep(50.0, 58.0, abs(lat))));
        vec3 l = mix(g, mix(vec3(0.58, 0.32, 0.11), vec3(0.80, 0.54, 0.24), clamp(0.5 + n * 2.4, 0.0, 1.0)), smoothstep(0.25, 0.7, dry)); l = mix(l, vec3(0.36, 0.34, 0.24), smoothstep(64.0, 72.0, lat + n * 14.0) * 0.8); l = mix(l, vec3(0.42, 0.31, 0.20), smoothstep(0.18, 0.55, mt)); 
        float ice = max(smoothstep(-61.0, -66.0, lat + n * 6.0), max(max(spot(p, -41.0, 74.0, 11.5), spot(p, -45.0, 67.0, 6.0)), smoothstep(79.0, 83.0, lat + n * 10.0))); ice = max(ice, smoothstep(0.50, 0.72, mt)); ice = max(ice, 0.75 * smoothstep(71.0, 77.0, lat + n * 9.0));
        l = mix(l, vec3(0.93, 0.96, 1.0), ice);
        vec3 sea = mix(vec3(0.012, 0.085, 0.33), vec3(0.03, 0.40, 0.62), smoothstep(0.12, 0.49, m)); sea = mix(sea, vec3(0.012, 0.06, 0.26), clamp(0.3 - n * 2.0, 0.0, 0.5)); sea = mix(sea, vec3(0.90, 0.95, 1.0), smoothstep(80.0, 84.0, lat + n * 12.0));
        c = mix(sea, l, land); h = land * (0.24 + 0.22 * (0.5 + n) + 0.42 * mt); h = mix(h, 0.0, 1.0 - land);
    } else if (uKind == 4) {
        // la face que l'on voit : les mers de lave, à leur place ; Tycho et ses rayons
        float n = fbm(p * 6.0, 7); float mare = 0.0; vec3 q = normalize(p + 0.05 * vec3(gn(p * 7.0), gn(p * 7.0 + 5.0), gn(p * 7.0 + 11.0)));
        mare = max(mare, spot(q, -16.0, 34.0, 18.0)); mare = max(mare, spot(q, 18.0, 28.0, 11.0)); mare = max(mare, spot(q, 31.0, 8.0, 14.0)); mare = max(mare, spot(q, 59.0, 17.0, 8.0)); mare = max(mare, spot(q, 52.0, -7.0, 11.0)); mare = max(mare, spot(q, 35.0, -15.0, 6.5));
        mare = max(mare, spot(q, -17.0, -20.0, 11.0)); mare = max(mare, spot(q, -39.0, -24.0, 7.5)); mare = max(mare, spot(q, -55.0, 18.0, 19.0)); mare = max(mare, spot(q, -42.0, -4.0, 13.0)); mare = max(mare, 0.8 * spot(q, -8.0, 57.0, 6.0)); mare = max(mare, 0.8 * spot(q, 20.0, 56.0, 6.0));
        float f = 0.0; float k = 1.0 - 0.75 * mare; h = n * 0.05 * k; h += (craters(p, 3.2, 11, 0.45, f) + craters(p, 7.5, 12, 0.2, f)) * k + craters(p, 16.0, 13, 0.1, f) * (0.35 + 0.65 * k) + craters(p, 36.0, 14, 0.0, f) * 0.8;
        c = mix(vec3(0.52, 0.51, 0.50), vec3(0.13, 0.135, 0.16), clamp(mare * 0.95 + n * 0.5, 0.0, 1.0)); c *= 0.9 + n * 0.7; c = mix(c, vec3(0.92), clamp(f * 0.35, 0.0, 0.6));
        for (int j = 0; j < 3; j++) { vec3 o = j == 0 ? at(-11.0, -43.0) : j == 1 ? at(-20.0, 10.0) : at(-38.0, 8.0); float s = j == 0 ? 1.0 : 0.34; float d = degrees(acos(clamp(dot(p, o), -1.0, 1.0))) / s; vec3 e = normalize(cross(o, vec3(0.0, 1.0, 0.0))); float an = atan(dot(p, cross(o, e)), dot(p, e));
            float ray = pow(0.5 + 0.5 * gn(vec3(cos(an), sin(an), 0.3) * 5.0 + float(j) * 7.0), 2.5) * 2.6; c = mix(c, vec3(0.95), clamp(smoothstep(46.0, 3.0, d) * ray + smoothstep(5.0, 2.0, d), 0.0, 1.0) * 0.6); float x = d / 2.6; if (x < 2.0) h += (x < 1.0 ? mix(-0.7, 0.4, x * x * x) : 0.4 * exp(-(x - 1.0) * 5.0)) * smoothstep(2.0, 1.5, x) * 0.05 * s; }
        h = 0.5 + h * 2.4;
    } else if (uKind == 5) {
        float n = fbm(p * 3.0, 8); vec3 q = normalize(p + 0.22 * vec3(fbm(p * 4.0, 5), fbm(p * 4.0 + 5.0, 5), fbm(p * 4.0 + 11.0, 5)));
        float dk = 0.0; dk = max(dk, spot(q, 69.0, 9.0, 11.0)); dk = max(dk, spot(q, 10.0, -8.0, 16.0)); dk = max(dk, spot(q, -20.0, -12.0, 12.0)); dk = max(dk, spot(q, 100.0, -20.0, 15.0)); dk = max(dk, spot(q, 135.0, -25.0, 17.0)); dk = max(dk, spot(q, 170.0, -30.0, 16.0)); dk = max(dk, spot(q, -45.0, 45.0, 14.0)); dk = max(dk, spot(q, -85.0, -28.0, 9.0));
        c = mix(vec3(0.58, 0.12, 0.030), vec3(0.82, 0.27, 0.085), clamp(0.5 + n * 1.7, 0.0, 1.0)); c = mix(c, vec3(0.24, 0.085, 0.05), clamp(dk * (0.55 + n * 1.9) + n * 0.35, 0.0, 0.85)); c = mix(c, vec3(0.88, 0.44, 0.20), spot(p, 70.0, -42.0, 13.0) * 0.7);
        float f = 0.0; h = n * 0.11 + craters(p, 6.0, 21, 0.55, f) * 0.8 + craters(p, 15.0, 22, 0.4, f) * 0.8 + craters(p, 33.0, 23, 0.3, f) * 0.6;
        // les volcans géants, et le grand canyon
        for (int j = 0; j < 4; j++) { vec3 o = j == 0 ? at(-134.0, 18.6) : j == 1 ? at(-104.0, 11.0) : j == 2 ? at(-113.0, 1.0) : at(-120.0, -8.0); float d = degrees(length(p - o)) / (j == 0 ? 6.0 : 4.2); h += 0.10 * smoothstep(1.0, 0.1, d) - 0.05 * smoothstep(0.18, 0.12, d); c = mix(c, vec3(0.80, 0.40, 0.18), smoothstep(1.2, 0.2, d) * 0.6); }
        vec3 vq = normalize(p + 0.05 * vec3(fbm(p * 9.0, 5), fbm(p * 9.0 + 4.0, 5), 0.0)); float v = min(seg(vq, -93.0, -6.0, -62.0, -11.0), min(seg(vq, -76.0, -13.0, -48.0, -14.0), seg(vq, -48.0, -14.0, -36.0, -4.0))); float cn = smoothstep(2.0, 0.5, v + 1.6 * gn(p * 17.0)); h -= cn * 0.09; c = mix(c, vec3(0.30, 0.09, 0.045), cn * 0.7);
        float ice = max(smoothstep(79.0, 82.5, lat + n * 8.0), smoothstep(-81.0, -84.0, lat + n * 8.0)); c = mix(c, vec3(0.96, 0.96, 0.98), ice); h += ice * 0.02; h = 0.5 + h * 2.0;
    } else if (uKind == 6) {
        vec3 w = vec3(fbm(p * vec3(3.0, 11.0, 3.0), 5), fbm(p * vec3(3.0, 11.0, 3.0) + 9.0, 5), fbm(p * vec3(3.0, 11.0, 3.0) + 19.0, 5));
        vec2 g = vec2(lon + 6.0, (lat + 22.0) * 1.7); float gr = length(g) / 10.5; float turb = fbm(p * vec3(5.0, 34.0, 5.0) + w * 3.2, 7);
        // l'écoulement contourne la grande tache
        float y = lat + w.x * 7.5 + turb * 3.2 + 7.0 * exp(-gr * gr * 0.55) * sign(lat + 22.0) * -0.6;
        vec3 cream = vec3(0.90, 0.76, 0.56), belt = vec3(0.40, 0.155, 0.055), tan_ = vec3(0.72, 0.44, 0.22), grey = vec3(0.36, 0.33, 0.33);
        c = mix(cream, tan_, 0.25 + 0.5 * turb); c = mix(c, belt, smoothstep(6.0, 8.5, y) * smoothstep(19.0, 16.0, y)); c = mix(c, mix(belt, tan_, 0.35), smoothstep(-6.5, -9.0, y) * smoothstep(-20.5, -17.5, y)); c = mix(c, mix(belt, tan_, 0.55), smoothstep(26.0, 27.5, y) * smoothstep(32.0, 30.0, y)); c = mix(c, mix(belt, tan_, 0.6), smoothstep(-29.0, -30.5, y) * smoothstep(-36.0, -33.5, y));
        c = mix(c, tan_, smoothstep(36.0, 40.0, abs(y)) * smoothstep(48.0, 44.0, abs(y)) * 0.8); c = mix(c, grey, smoothstep(46.0, 66.0, abs(y)) * 0.85); c *= 0.94 + turb * 0.75; c = mix(c, c * vec3(1.12, 0.92, 0.80), clamp(w.y * 1.8, 0.0, 0.8));
        // petites perles blanches, puis la tache et ses spires
        for (int k = 0; k < 7; k++) { vec2 e = vec2(mod(lon - 40.0 - float(k) * 17.0 + 180.0, 360.0) - 180.0, (lat + 33.5 + sin(float(k) * 4.0)) * 1.4); c = mix(c, vec3(1.0, 0.96, 0.88), smoothstep(3.2, 1.6, length(e)) * 0.9); }
        float an = atan(g.y, g.x); float sw = 0.5 + 0.5 * sin(an * 2.0 + gr * 15.0 + w.x * 7.0); c = mix(c, vec3(0.98, 0.88, 0.72), smoothstep(1.55, 1.2, gr) * 0.85); c = mix(c, mix(vec3(0.60, 0.10, 0.03), vec3(0.84, 0.30, 0.11), sw * smoothstep(0.1, 0.8, gr)), smoothstep(1.12, 0.93, gr)); h = 0.5 + turb * 0.12;
    } else if (uKind == 7) {
        vec3 w = vec3(fbm(p * vec3(2.0, 9.0, 2.0), 4)); float t = fbm(p * vec3(2.5, 26.0, 2.5) + w * 1.3, 6); float y = lat + w.x * 2.5;
        float b = 0.5 + 0.28 * sin(y * 0.30) + 0.18 * sin(y * 0.71 + 1.0) + 0.10 * sin(y * 1.7) + t * 0.25; c = mix(vec3(0.50, 0.29, 0.11), vec3(0.90, 0.69, 0.38), clamp(b, 0.0, 1.0)); c = mix(c, vec3(0.97, 0.83, 0.56), smoothstep(9.0, 3.0, abs(y)) * 0.7); c = mix(c, vec3(0.42, 0.42, 0.32), smoothstep(62.0, 82.0, abs(y)) * 0.6); h = 0.5 + t * 0.05;
    } else if (uKind == 8) {
        float t = fbm(p * vec3(1.5, 9.0, 1.5), 5); c = mix(vec3(0.17, 0.56, 0.66), vec3(0.36, 0.78, 0.82), 0.45 + t * 0.35 + 0.25 * smoothstep(20.0, 75.0, lat)); c = mix(c, vec3(0.85, 0.98, 0.98), smoothstep(48.0, 78.0, lat) * 0.45); h = 0.5;
    } else {
        vec3 w = vec3(fbm(p * vec3(2.0, 7.0, 2.0), 5)); float t = fbm(p * vec3(2.5, 15.0, 2.5) + w * 2.0, 6); c = mix(vec3(0.015, 0.06, 0.40), vec3(0.06, 0.25, 0.80), clamp(0.5 + t * 1.2 + 0.22 * sin(lat * 0.16), 0.0, 1.0));
        vec2 g = vec2(lon + 14.0, (lat + 20.0) * 1.9); float gr = length(g) / 12.0; c = mix(c, vec3(0.02, 0.06, 0.32), smoothstep(1.1, 0.75, gr + w.x * 0.6) * 0.85);
        float ci = smoothstep(0.20, 0.46, fbm(p * vec3(2.2, 19.0, 2.2) + w * 2.5, 5) + 0.18 * exp(-pow(abs(lat + 28.0) - 7.0, 2.0) / 12.0)); ci = max(ci, smoothstep(0.24, 0.10, abs(gr - 1.22)) * smoothstep(0.0, -8.0, g.y) * 0.9); c = mix(c, vec3(0.93, 0.97, 1.0), ci * 0.85); h = 0.5 + ci * 0.06;
    }
    frag = vec4(sqrt(clamp(c, 0.0, 1.0)), clamp(h, 0.0, 1.0));
}
"""

    /** Un triangle qui couvre l'écran ; le rayon de chaque point part de l'œil. */
    const val RAY_VS = HEAD + """
layout(location = 0) in vec2 aPos; uniform vec3 uFwd; uniform vec3 uRt; uniform vec3 uUpv; out vec3 vRay; out vec2 vNdc;
void main() { vNdc = aPos; vRay = uFwd + aPos.x * uRt + aPos.y * uUpv; gl_Position = vec4(aPos, 0.0, 1.0); }
"""
    private const val TONE = "vec3 aces(vec3 c) { c *= uExpo; return sqrt(clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0)); }\n"

    /** Le ciel profond : nuit bleue, Voie lactée et ses poussières. */
    const val SKY_FS = HEAD + "uniform float uExpo;\n" + TONE + """
in vec3 vRay; in vec2 vNdc; uniform samplerCube uNoise; uniform float uDim; out vec4 frag;
void main() {
    vec3 d = normalize(vRay); vec3 pole = normalize(vec3(0.42, 0.62, 0.66)); float b = dot(d, pole);
    vec4 n = texture(uNoise, d), n2 = texture(uNoise, d.zxy);
    float band = exp(-b * b * 9.0) * (0.35 + 1.1 * n.r), core = exp(-b * b * 40.0) * pow(max(dot(d, normalize(cross(pole, vec3(0.2, 0.9, -0.4)))) * 0.5 + 0.5, 0.0), 2.0);
    float dust = smoothstep(0.42, 0.78, n2.g) * exp(-b * b * 60.0);
    vec3 c = vec3(0.004, 0.006, 0.020) + vec3(0.010, 0.006, 0.024) * n2.r;
    c += band * vec3(0.045, 0.050, 0.095) + core * vec3(0.17, 0.115, 0.10) * (0.4 + n.g); c *= 1.0 - 0.72 * dust; c += vec3(0.07, 0.015, 0.06) * pow(n2.r, 5.0) * band * 2.0;
    frag = vec4(aces(c * 1.05 * uDim) + (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 200.0, 0.0);
}
"""

    /** Étoiles : direction, taille et teinte ; elles scintillent un peu. */
    const val STAR_VS = HEAD + """
layout(location = 0) in vec4 aStar; layout(location = 1) in vec3 aCol; uniform mat4 uVP; uniform float uPx; uniform float uTime; uniform float uDim; out vec3 vCol;
void main() { vec4 p = uVP * vec4(aStar.xyz * 50.0, 1.0); gl_Position = p.xyww * vec4(1.0, 1.0, 0.9999, 1.0); gl_PointSize = max(2.5, (aStar.w + 1.4) * uPx); vCol = aCol * uDim * 1.7 * (0.82 + 0.18 * sin(uTime * (0.8 + fract(aStar.x * 91.0) * 2.0) + aStar.y * 77.0)); }
"""
    const val STAR_FS = HEAD + """
in vec3 vCol; out vec4 frag;
void main() { vec2 q = gl_PointCoord * 2.0 - 1.0; float r = dot(q, q); float g = exp(-r * 9.0) + 0.25 * exp(-r * 3.0) * max(0.0, 1.0 - r); g += 0.35 * max(0.0, 1.0 - sqrt(r)) * exp(-abs(q.x * q.y) * 70.0); frag = vec4(vCol * g, 0.0); }
"""

    /**
     * Un astre, dans son propre repère (y = son axe, rayon 1 à l'équateur). Sortie prémultipliée. uKind : numéro de [BAKE_FS].
     * uSpin : rotation du sol, rotation des nuages, phase des bandes, chaleur à montrer (0..1).
     */
    const val BODY_FS = HEAD + "uniform float uExpo;\n" + TONE + """
in vec3 vRay; in vec2 vNdc; out vec4 frag;
uniform mat3 uObj; uniform vec3 uO; uniform float uC; uniform float uFlat; uniform vec3 uSun; uniform float uPix; uniform int uKind;
uniform samplerCube uMap; uniform samplerCube uNoise; uniform vec4 uSpin; uniform vec4 uAtmo; uniform vec4 uRing; uniform float uBump; uniform vec3 uFill;
uniform vec3 uHome; uniform vec3 uEast; uniform vec3 uNorth; uniform float uR; uniform float uAlt;
vec3 rot(vec3 p, float a) { float c = cos(a), s = sin(a); return vec3(c * p.x - s * p.z, p.y, s * p.x + c * p.z); }
float h1(float x) { return fract(sin(x * 127.1) * 43758.5453); }
float h2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float n1(float x) { float i = floor(x), f = fract(x); return mix(h1(i), h1(i + 1.0), f * f * (3.0 - 2.0 * f)); }
float n2(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f); return mix(mix(h2(i), h2(i + vec2(1.0, 0.0)), f.x), mix(h2(i + vec2(0.0, 1.0)), h2(i + vec2(1.0, 1.0)), f.x), f.y); }
// densité des anneaux au rayon r : C, B, division de Cassini, A et sa fente d'Encke ; pour Uranus, quelques fils
float ringAt(float r) {
    if (r < uRing.x || r > uRing.y) return 0.0;
    if (uKind == 8) { float s = 0.0; s += smoothstep(0.012, 0.004, abs(r - 2.0)); s += 0.45 * smoothstep(0.008, 0.002, abs(r - 1.75)) + 0.4 * smoothstep(0.008, 0.002, abs(r - 1.68)) + 0.4 * smoothstep(0.007, 0.002, abs(r - 1.86)); return s * uRing.z; }
    float g = 0.62 * n1(r * 46.0) + 0.26 * n1(r * 170.0) + 0.12 * n1(r * 520.0);
    float d = smoothstep(1.235, 1.28, r) * smoothstep(1.53, 1.50, r) * (0.16 + 0.26 * g);
    d += smoothstep(1.515, 1.56, r) * smoothstep(1.955, 1.94, r) * (0.72 + 0.34 * g); d += smoothstep(1.955, 1.97, r) * smoothstep(2.03, 2.015, r) * 0.07; d += smoothstep(2.018, 2.03, r) * smoothstep(2.27, 2.262, r) * (0.50 + 0.26 * g) * (1.0 - 0.9 * smoothstep(0.008, 0.004, abs(r - 2.214)));
    return clamp(d, 0.0, 1.0) * uRing.z;
}
// campagne autour du jardin (mètres) : champs, haies, bosquets, rivière, chemin
vec3 country(vec2 q, float px, vec3 far) {
    float d = length(q); vec2 w = q + 9.0 * vec2(n2(q * 0.02), n2(q * 0.02 + 40.0)); vec2 a = mat2(0.93, 0.36, -0.36, 0.93) * w / vec2(46.0, 34.0); a.x += 0.5 * mod(floor(a.y), 2.0); vec2 id = floor(a), f = fract(a);
    float k = h2(id); vec3 c = k < 0.30 ? vec3(0.22, 0.46, 0.10) : k < 0.52 ? vec3(0.34, 0.56, 0.13) : k < 0.72 ? vec3(0.80, 0.62, 0.20) : k < 0.86 ? vec3(0.56, 0.60, 0.18) : vec3(0.44, 0.31, 0.62);
    float stripe = sin((k < 0.5 ? a.x * 46.0 : a.y * 34.0) * 2.6); c *= 1.0 + 0.11 * stripe * smoothstep(0.7, 0.1, px);
    c *= 0.90 + 0.22 * n2(q * 0.35);
    vec2 e = min(f, 1.0 - f) * vec2(46.0, 34.0); float hedge = 1.0 - smoothstep(0.8, 1.6 + px, min(e.x, e.y) + 0.7 * n2(q * 0.8)); c = mix(c, vec3(0.07, 0.24, 0.07), hedge * 0.9);
    float wood = smoothstep(0.50, 0.66, n2(q * 0.011 + 3.0)); c = mix(c, vec3(0.05, 0.20, 0.05), wood * 0.6);
    // arbres ronds, avec leur ombre et leur côté au soleil
    vec2 g = q / 9.0; vec2 gi = floor(g); vec2 gc = (gi + 0.36 + 0.28 * vec2(h2(gi), h2(gi + 7.0))) * 9.0; float gw = smoothstep(0.50, 0.66, n2(gc * 0.011 + 3.0));
    if (h2(gi + 3.0) < 0.07 + 0.85 * gw && length(gc) > 24.0) { float rr = 1.7 + 0.9 * h2(gi + 5.0); float sh = length(q - gc + vec2(0.55, 0.75)); c *= 1.0 - 0.5 * smoothstep(rr + 0.5 + px, rr - 0.3, sh); float tr = length(q - gc) + 0.35 * n2(q * 2.3);
        vec3 leaf = mix(vec3(0.05, 0.22, 0.04), vec3(0.24, 0.50, 0.10), smoothstep(-0.7, 0.9, dot(q - gc, vec2(0.6, -0.8)) / rr)) * (0.85 + 0.35 * h2(gi + 9.0)); c = mix(c, leaf, smoothstep(rr + px, rr - 0.25, tr)); }
    float ry = q.y + 62.0 + 26.0 * sin(q.x * 0.018) + 12.0 * sin(q.x * 0.047 + 1.0); float riv = 1.0 - smoothstep(5.5, 7.0 + px, abs(ry)); c = mix(c, vec3(0.75, 0.68, 0.42), 1.0 - smoothstep(7.0, 8.6 + px, abs(ry))); c = mix(c, vec3(0.05, 0.36, 0.62), riv);
    float ro = q.x - 7.0 * sin(q.y * 0.045) - 4.0; float road = (1.0 - smoothstep(1.3, 1.9 + px, abs(ro))) * smoothstep(-2.0, 6.0, q.y); c = mix(c, vec3(0.86, 0.74, 0.52), road * (1.0 - riv));
    return mix(c, far, smoothstep(230.0, 600.0, d + 160.0 * n2(q * 0.012)));
}
void main() {
    vec3 rd = uObj * normalize(vRay); vec3 s = vec3(1.0, uFlat, 1.0); vec3 o = uO * s, d = rd * s;
    float a = dot(d, d), b = dot(o, d), h = b * b / a - uC; float tc = -b / a; bool ahead = b < 0.0 || uC < 0.0;
    float px = max(tc, 0.0) * uPix * sqrt(a) + 1e-6; float cover = ahead ? clamp(h * 0.5 / px + 0.5, 0.0, 1.0) : 0.0;
    vec3 rgb = vec3(0.0); float alpha = 0.0; float th = 1e9;
    if (cover > 0.0) {
        float sq = sqrt(max(h, 0.0) * a); float t = uC / (-b + sq); th = t; vec3 p = o + d * t; vec3 n = normalize(p * s); vec3 q = rot(normalize(p), uSpin.x);
        vec3 v = -rd; float nv = max(dot(n, v), 0.0); float nl = dot(n, uSun); vec3 base; float spec = 0.0; vec3 emit = vec3(0.0); float cloud = 0.0;
        if (uKind == 6 || uKind == 7 || uKind == 9 || uKind == 2) {
            // gaz : les bandes glissent l'une contre l'autre ; deux images fondues, pour que le dessin ne s'étire jamais
            float jet = uKind == 2 ? 0.0 : sin(q.y * (uKind == 6 ? 21.0 : 15.0)) * 0.9; float ph = uSpin.z; float f0 = fract(ph), f1 = fract(ph + 0.5);
            float keep = uKind == 6 ? smoothstep(0.05, 0.18, length(vec2(atan(q.x, q.z) + 0.10, (asin(clamp(q.y, -1.0, 1.0)) + 0.384) * 1.5))) : 1.0;
            vec4 m0 = texture(uMap, rot(q, jet * (f0 - 0.5) * 0.16 * keep)), m1 = texture(uMap, rot(q, jet * (f1 - 0.5) * 0.16 * keep)); vec4 m = mix(m1, m0, 1.0 - abs(1.0 - 2.0 * f0)); base = m.rgb * m.rgb;
        } else { vec4 m = texture(uMap, q); base = m.rgb * m.rgb;
            if (uBump > 0.0 && !(uKind == 3 && m.a < 0.2)) {
                float e = max(0.0022, t * uPix * 1.2); vec3 tx = normalize(vec3(-q.z, 1e-5, q.x)), ty = cross(q, tx); float lo = uKind == 3 ? 0.36 : 0.0; float h0 = max(m.a, lo), hx = max(texture(uMap, q + tx * e).a, lo) - h0, hy = max(texture(uMap, q + ty * e).a, lo) - h0;
                vec3 g = tx * hx / e + ty * hy / e; g = rot(g, -uSpin.x); n = normalize(n - g * uBump); nl = dot(n, uSun);
            }
            if (uKind == 3) {
                float sea = 1.0 - smoothstep(0.02, 0.12, m.a); float near = smoothstep(0.55, 0.05, uAlt); vec2 g = vec2(dot(p, uEast), dot(p, uNorth)) * uR;
                if (near > 0.0 && dot(p, uHome) > 0.9) { float gl = length(g); base = mix(base, country(g, t * uR * uPix, base), near * smoothstep(620.0, 330.0, gl)); float k = near * smoothstep(420.0, 280.0, gl); sea *= 1.0 - k; nl = mix(nl, dot(normalize(p), uSun), max(k, 0.0)); }
                spec = sea * pow(max(dot(n, normalize(uSun + v)), 0.0), 90.0) * 0.8 + sea * pow(max(dot(n, normalize(uSun + v)), 0.0), 12.0) * 0.10;
                float up = smoothstep(0.035, 0.16, uAlt); vec3 cq = rot(normalize(p), uSpin.y); float cs = 0.0;
                if (up > 0.0) { cloud = texture(uNoise, cq).a * up; cs = texture(uNoise, cq + rot(uSun, uSpin.y) * 0.013).a * up; float away = smoothstep(0.985, 0.90, dot(p, uHome)); cloud *= mix(0.25, 1.0, max(away, smoothstep(0.6, 1.6, uAlt))); }
                base *= 1.0 - 0.55 * cs * (1.0 - cloud); float lit = smoothstep(0.52, 0.80, texture(uNoise, q * 1.0).b) * (1.0 - sea) * smoothstep(0.93, 0.80, abs(q.y)) * smoothstep(0.9, 0.3, base.r + base.b); emit = vec3(1.0, 0.62, 0.22) * lit * smoothstep(0.05, -0.12, dot(normalize(p), uSun)) * (1.0 - cloud) * 1.1;
                base = mix(base, vec3(0.97), cloud); spec *= 1.0 - cloud; nl = mix(nl, dot(normalize(p), uSun), cloud * 0.6);
            }
        }
        float soft = uKind == 4 || uKind == 1 ? 0.02 : 0.10; float day = smoothstep(-soft, soft + 0.02, nl) * max(nl, 0.0); if (uKind == 4 || uKind == 1) day = pow(max(nl, 0.0), 0.72); else day = pow(max((nl + soft) / (1.0 + soft), 0.0), 0.9);
        // ombre des anneaux sur les nuages
        if (uRing.y > 0.0 && uKind == 7) { vec3 x = p / s; float tt = -x.y / uSun.y; if (tt > 0.0) day *= 1.0 - 0.82 * ringAt(length((x + uSun * tt).xz)); }
        vec3 c = base * (vec3(1.95, 1.84, 1.66) * day + uFill) + spec * vec3(3.0, 2.7, 2.2) * smoothstep(0.0, 0.1, nl) + emit;
        if (uKind != 3) { float fr = pow(1.0 - nv, 3.0); c = mix(c, uAtmo.rgb * 1.1 * smoothstep(-0.25, 0.5, dot(normalize(p * s), uSun)), fr * uAtmo.w); c += uAtmo.rgb * fr * uAtmo.w * 0.05; c *= mix(1.0, 0.72 + 0.28 * nv, step(5.5, float(uKind))); if (uKind == 2) c += vec3(1.0, 0.30, 0.05) * uSpin.w * (0.10 + 0.25 * texture(uNoise, q * 1.0).g); }
        rgb = c; alpha = cover;
    }
    if (uKind == 3) {
        // l'air : huit pas dans l'atmosphère, du sol jusqu'à l'espace
        const float TOP = 1.075; float ct = uC - (TOP * TOP - 1.0); float ht = b * b - ct;
        if (ht > 0.0 && (b < 0.0 || ct < 0.0)) {
            float st = sqrt(ht); float t0 = max(0.0, -b - st), t1 = -b + st; if (cover > 0.5) t1 = min(t1, th); float dt = (t1 - t0) / 8.0; float mu = dot(rd, uSun); float od = 0.0; vec3 sum = vec3(0.0); vec3 beta = vec3(0.16, 0.40, 1.0) * 17.0;
            for (int i = 0; i < 8; i++) { float t = t0 + dt * (float(i) + 0.5); float r2 = uC + 2.0 * b * t + t * t; float al = r2 / (sqrt(1.0 + max(r2, 0.0)) + 1.0); float de = exp(-max(al, 0.0) / 0.0125) * dt; float sm = (dot(uO, uSun) + t * mu) / (1.0 + al); od += de; vec3 tint = mix(vec3(1.0, 0.36, 0.12), vec3(1.0), smoothstep(-0.10, 0.30, sm)); sum += de * exp(-od * beta) * tint * smoothstep(-0.18, 0.12, sm); }
            vec3 T = exp(-od * beta); vec3 sky = sum * beta * (0.75 + 0.45 * mu * mu) * vec3(1.05, 1.0, 0.95) + sum * 5.0 * pow(max(mu, 0.0), 24.0) * 0.6; float low = smoothstep(0.16, 0.0, uAlt); if (cover > 0.5) { float hz = mix(1.0, 0.22, low * smoothstep(0.25, 0.02, t1)); sky *= hz; T = mix(vec3(1.0), T, hz); } else sky *= 1.0 + 1.1 * low; rgb = rgb * alpha * T + sky * 1.05; float k = clamp(1.0 - T.b + 0.0, 0.0, 1.0); alpha = max(alpha, k * smoothstep(0.0, 0.25, max(sky.b, max(sky.g, sky.r)))); frag = vec4(aces(rgb), alpha); return;
        }
        rgb *= alpha;
    } else {
        rgb *= alpha;
        if (uAtmo.w > 0.0 && ahead && cover < 1.0) { vec3 q = normalize(o + d * tc); float x = max(-h * 0.5, 0.0) / (0.02 + 0.02 * uAtmo.w); float g = exp(-x) * uAtmo.w * smoothstep(-0.3, 0.45, dot(q, uSun)) * (1.0 - cover); rgb += uAtmo.rgb * g * 0.62; }
    }
    if (uRing.y > 0.0 && abs(rd.y) > 1e-6) {
        float tr = -uO.y / rd.y; if (tr > 0.0) { vec3 x = uO + rd * tr; float r = length(x.xz); float w = max(tr * uPix / max(abs(rd.y), 0.05), 1e-5); float de = w > 0.02 ? (ringAt(r) + ringAt(r - w * 0.35) + ringAt(r + w * 0.35)) / 3.0 : ringAt(r);
            if (de > 0.0) {
                vec3 xs = x * s, ds = uSun * s; float bb = dot(xs, ds) / dot(ds, ds); float hh = dot(xs, xs) - bb * bb * dot(ds, ds); float sh = bb < 0.0 ? smoothstep(0.93, 1.05, hh) : 1.0;
                float side = uSun.y * uO.y > 0.0 ? 1.0 : 0.42; vec3 ice = uKind == 8 ? vec3(0.60, 0.68, 0.72) : mix(vec3(0.70, 0.54, 0.36), vec3(0.98, 0.89, 0.74), smoothstep(1.35, 1.75, r)) * (0.80 + 0.30 * n1(r * 90.0));
                float grain = texture(uNoise, normalize(vec3(x.x, 0.3, x.z) * 1.7)).b; vec3 c = ice * (1.75 * sh * side + 0.03) * (0.85 + 0.3 * grain); c += ice * pow(max(dot(rd, uSun), 0.0), 8.0) * 1.3 * sh * (1.0 - de * 0.6);
                // devant la planète, ou derrière elle
                if (tr < th || cover <= 0.0) { rgb = mix(rgb, c, de); alpha = alpha + de * (1.0 - alpha); } else { float k = de * (1.0 - cover); rgb += c * k; alpha += k; }
            } }
    }
    if (alpha <= 0.0 && dot(rgb, rgb) <= 0.0) discard;
    frag = vec4(aces(rgb), alpha);
}
"""

    /** Le Soleil : surface qui bouillonne, bord incandescent, couronne et protubérances. Additif hors du disque. */
    const val SUN_FS = HEAD + "uniform float uExpo;\n" + TONE + """
in vec3 vRay; in vec2 vNdc; out vec4 frag;
uniform mat3 uObj; uniform vec3 uO; uniform float uC; uniform float uPix; uniform samplerCube uNoise; uniform float uTime; uniform float uDim;
vec3 rot(vec3 p, float a) { float c = cos(a), s = sin(a); return vec3(c * p.x - s * p.z, p.y, s * p.x + c * p.z); }
void main() {
    vec3 rd = uObj * normalize(vRay); float b = dot(uO, rd), h = b * b - uC; if (b >= 0.0) discard; float px = -b * uPix + 1e-6; float cover = clamp(h * 0.5 / px + 0.5, 0.0, 1.0);
    vec3 rgb = vec3(0.0); float big = smoothstep(0.004, 0.05, 1.0 / -b);
    if (cover > 0.0) {
        float t = uC / (-b + sqrt(max(h, 0.0))); vec3 p = uO + rd * t; float nv = max(dot(p, -rd), 0.0); float T = uTime * 0.010;
        vec4 w = texture(uNoise, rot(p, T * 1.3)); vec3 q = normalize(p + (w.rgb - 0.5) * 0.16);
        float g = texture(uNoise, rot(q.yzx, T * 2.0)).b, g2 = texture(uNoise, rot(q, -T * 2.6)).b, r = texture(uNoise, rot(q.zxy, T)).g; float f = clamp(0.62 * r + 0.55 * (g * g2 * 2.0) + 0.30 * w.r - 0.12, 0.0, 1.4);
        vec3 c = mix(vec3(0.95, 0.16, 0.01), vec3(1.0, 0.42, 0.03), smoothstep(0.24, 0.72, f)); c = mix(c, vec3(1.0, 0.74, 0.22), smoothstep(0.66, 1.05, f)); c = mix(c, vec3(1.0, 0.98, 0.85), smoothstep(1.0, 1.35, f));
        c *= 0.75 + 1.5 * f; c = mix(c, vec3(1.0, 0.42, 0.06) * 2.3, pow(1.0 - nv, 2.2) * 0.75); c = mix(vec3(6.0, 5.2, 3.6), c, big); rgb = c * cover;
    }
    if (cover < 1.0) {
        vec3 q = normalize(uO + rd * -b); float e = max(sqrt(max(1.0 - h, 0.0)) - 1.0, 0.0); float T = uTime * 0.006;
        float n = texture(uNoise, rot(q, T)).r, m = texture(uNoise, rot(q.yzx, -T * 1.7)).g; float ray = 0.55 + 0.9 * n * m;
        vec3 far = vec3(1.0, 0.80, 0.52) * (0.030 / (e * e * 0.02 + e * 0.35 + 0.012)) * (0.35 + 0.65 * big) * 0.16;
        float fl = texture(uNoise, normalize(q + vec3(0.0, e * 0.6, 0.0) + (n - 0.5) * 0.25)).g; float tongue = smoothstep(0.62, 0.95, fl + 0.25 * m) * exp(-e * 13.0);
        vec3 near = vec3(1.0, 0.40, 0.07) * (exp(-e * 9.0) * ray * 1.5 + exp(-e * 46.0) * 1.6 + tongue * 2.6) + vec3(1.0, 0.62, 0.28) * exp(-e * 2.3) * ray * 0.34; rgb += (far + near * big) * (1.0 - cover) * smoothstep(0.0, 0.55, -b / sqrt(1.0 + uC));
    }
    frag = vec4(aces(rgb * uDim), cover);
}
"""
}
