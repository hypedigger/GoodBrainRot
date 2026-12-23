package com.goodbrainrot.app.ui.kart

/** Vroum 3D — les programmes de la carte graphique (GLSL ES 1.00). Lumière de jouet laqué : grands reflets doux, ombres colorées. */
internal object KartShaders {
    private const val HP = "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n"
    /** Ciel et lumière, partagés par tous. uSun : direction ; uFar : (début, étendue) du flou lointain. */
    private const val LIGHT = """
uniform vec3 uCam; uniform vec3 uSun; uniform vec3 uSunCol; uniform vec3 uZen; uniform vec3 uHor; uniform vec3 uUpC; uniform vec3 uDnC; uniform vec4 uFar;
vec3 tone(vec3 c) { c = c * (2.35 * c + 0.12) / (c * (2.13 * c + 0.62) + 0.14); return sqrt(clamp(c, 0.0, 1.0)); }
vec3 skyAt(float y) { return mix(uHor, uZen, smoothstep(-0.05, 0.75, y)); }
vec4 finish(vec3 c, float dist) { float f = 1.0 - exp(-max(0.0, dist - uFar.z) * uFar.w); return vec4(tone(mix(c, uHor * 1.02, f * 0.86)), clamp((dist - uFar.x) * uFar.y, 0.0, 0.9)); }
"""

    const val LIT_VS = """
uniform mat4 uVP; uniform mat4 uM; uniform vec3 uNs;
attribute vec3 aPos; attribute vec4 aNrm; attribute vec4 aCol;
varying vec3 vP; varying vec3 vN; varying vec4 vC; varying float vG;
void main() { vec4 p = uM * vec4(aPos, 1.0); vP = p.xyz; vN = (uM * vec4(aNrm.xyz * uNs, 0.0)).xyz; vC = aCol; vG = aNrm.w; gl_Position = uVP * p; }
"""
    const val LIT_FS = HP + LIGHT + """
uniform vec4 uTint; uniform float uLit;
#ifdef FADE
uniform float uFade;
#endif
varying vec3 vP; varying vec3 vN; varying vec4 vC; varying float vG;
void main() {
#ifdef FADE
  if (fract(dot(gl_FragCoord.xy, vec2(0.7548777, 0.5698403))) > uFade) discard;
#endif
  vec3 n = normalize(vN); vec3 d = uCam - vP; float dist = length(d); vec3 v = d / dist;
  vec3 alb = vC.rgb * vC.rgb; alb = mix(alb, uTint.rgb, uTint.a);
  float ao = vC.a; float nl = dot(n, uSun); float nv = max(dot(n, v), 0.0);
  float g = max(vG, 0.0); float soft = 1.0 - smoothstep(0.0, 0.25, g);
  float w = mix(0.12, 0.42, soft); float dif = clamp((nl + w) / (1.0 + w), 0.0, 1.0); dif *= dif * (3.0 - 2.0 * dif) * 0.35 + 0.65;
  vec3 amb = mix(uDnC, uUpC, n.y * 0.5 + 0.5) * ao;
  vec3 c = alb * (amb * 0.62 + uSunCol * dif * mix(ao, 1.0, 0.35) * uLit * 1.18);
  // feutre et nuages : la lumière passe un peu au travers et ourle les bords
  c += alb * soft * (uSunCol * 0.16 * clamp(-nl * 0.6 + 0.4, 0.0, 1.0) + uUpC * 0.35 * pow(1.0 - nv, 3.0) * ao);
  // laque : ciel réfléchi, grande boîte à lumière et point de soleil
  if (g > 0.02) {
    vec3 r = reflect(-v, n); float f = 0.045 + 0.60 * pow(1.0 - nv, 4.0); float rs = dot(r, uSun);
    vec3 env = mix(uDnC * 0.75, skyAt(r.y) * 1.15, smoothstep(-0.25, 0.15, r.y));
    float box = smoothstep(0.80, 0.90, rs) * 0.30 + smoothstep(0.965, 0.985, rs) * 1.5;
    float strip = smoothstep(0.55, 0.62, r.y) * (1.0 - smoothstep(0.78, 0.86, r.y)) * 0.22;
    c = mix(c, env, f * g * ao) + (box * uLit + strip) * g * g * 0.55 * ao;
  }
  if (vG < 0.0) c = alb * (0.9 - vG * 1.6);
  gl_FragColor = finish(c, dist);
}
"""

    /** Le même, en pointillé très fin : un kart qui passe juste devant la caméra devient transparent. */
    const val FADE_FS = "#define FADE\n" + LIT_FS

    const val ROAD_VS = """
uniform mat4 uVP;
attribute vec3 aPos; attribute vec4 aNrm; attribute vec2 aLs; attribute vec4 aCol;
varying vec3 vP; varying vec3 vN; varying vec2 vLs; varying vec4 vC;
void main() { vP = aPos; vN = aNrm.xyz; vLs = aLs; vC = aCol; gl_Position = uVP * vec4(aPos, 1.0); }
"""
    const val ROAD_FS = HP + LIGHT + """
uniform float uTime; uniform float uHalf;
varying vec3 vP; varying vec3 vN; varying vec2 vLs; varying vec4 vC;
float hash(vec2 p) { p = fract(p * vec2(0.1031, 0.1137)); p += dot(p, p.yx + 33.33); return fract((p.x + p.y) * p.x); }
float noise(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f); return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y); }
vec3 bands(float u) {
  float b = u * 7.0; float i = floor(b); float f = smoothstep(0.86, 1.0, fract(b));

  vec3 c0 = i < 0.5 ? vec3(1.0, 0.16, 0.26) : i < 1.5 ? vec3(1.0, 0.45, 0.10) : i < 2.5 ? vec3(1.0, 0.80, 0.12) : i < 3.5 ? vec3(0.22, 0.86, 0.35) : i < 4.5 ? vec3(0.12, 0.72, 1.0) : i < 5.5 ? vec3(0.28, 0.36, 1.0) : vec3(0.72, 0.28, 1.0);
  i += 1.0;
  vec3 c1 = i < 1.5 ? vec3(1.0, 0.45, 0.10) : i < 2.5 ? vec3(1.0, 0.80, 0.12) : i < 3.5 ? vec3(0.22, 0.86, 0.35) : i < 4.5 ? vec3(0.12, 0.72, 1.0) : i < 5.5 ? vec3(0.28, 0.36, 1.0) : vec3(0.72, 0.28, 1.0);
  return mix(c0, c1, f);
}
void main() {
  vec3 n = normalize(vN); vec3 d = uCam - vP; float dist = length(d); vec3 v = d / dist; float near = 1.0 - smoothstep(25.0, 70.0, dist);
  float lat = vLs.x; float s = vLs.y; float u = clamp((lat + uHalf) / (2.0 * uHalf), 0.0, 0.9999);
  // asphalte de jouet : lilas, grain fin, pointillés entre les voies, liserés
  float gr = noise(vec2(lat * 24.0, s * 24.0)) * 0.4 * (1.0 - smoothstep(6.0, 22.0, dist)) + noise(vec2(lat * 2.1, s * 0.5)) * 0.6;
  vec3 as = vec3(0.092, 0.082, 0.150) * (0.86 + 0.28 * gr);
  float ln = abs(abs(lat) - 1.55); float aa = 0.02 + dist * 0.0022;
  float dash = smoothstep(0.02, 0.10, abs(fract(s / 4.0) - 0.5) - 0.20);
  as = mix(as, vec3(0.90, 0.88, 0.95), (1.0 - smoothstep(0.07 - aa, 0.07 + aa, ln)) * dash * 0.85);
  as = mix(as, vec3(0.95, 0.93, 1.0), 1.0 - smoothstep(0.09 - aa, 0.09 + aa, abs(abs(lat) - uHalf + 0.34)));
  // damier du départ
  float ck = step(0.5, fract((floor(lat / 0.9) + floor(s / 0.9)) * 0.5)); as = mix(as, vec3(0.04 + 0.9 * ck), step(1.8, s) * step(s, 4.5));
  // ruban arc-en-ciel : bandes satinées, ondes de lumière qui filent devant, poussière d'étoiles
  vec3 rb = bands(u); rb *= rb * 0.62 + 0.30;
  float wave = pow(0.5 + 0.5 * sin(s * 0.16 - uTime * 5.0 + sin(lat * 0.6)), 10.0); rb += wave * 0.13;
  rb *= 0.98 + 0.02 * sin(lat * 40.0) * near;
  rb = mix(rb, vec3(1.0), (1.0 - smoothstep(0.05 - aa, 0.05 + aa, ln)) * dash * 0.55);
  vec2 cell = floor(vec2(lat * 1.4, s * 0.7)); vec2 q = fract(vec2(lat * 1.4, s * 0.7)) - 0.5; float h = hash(cell + 7.0);
  float tw = pow(max(0.0, sin(uTime * (1.5 + h * 3.0) + h * 40.0)), 6.0); vec2 e = abs(q - (vec2(h, fract(h * 13.7)) - 0.5) * 0.6);
  float st = smoothstep(0.16, 0.0, e.x + e.y * 1.6) + smoothstep(0.30, 0.0, e.x * 7.0 + e.y) * 0.7 + smoothstep(0.30, 0.0, e.x + e.y * 7.0) * 0.7;
  rb += st * tw * step(0.45, h) * near * 1.1;
  float sky = vC.g; vec3 alb = mix(as, rb, smoothstep(0.35, 0.65, sky + (gr - 0.5) * 0.35));
  float nl = clamp(dot(n, uSun) * 0.85 + 0.15, 0.0, 1.0); float lit = mix(vC.r, 0.30 + 0.70 * vC.r, sky);
  vec3 c = alb * (mix(uDnC, uUpC, n.y * 0.5 + 0.5) * mix(0.60, 0.58, sky) + uSunCol * nl * lit * mix(1.10, 0.92, sky));
  vec3 r = reflect(-v, n); float f = (0.02 + 0.40 * pow(1.0 - max(dot(n, v), 0.0), 5.0)) * mix(0.45, 0.80, sky); float rs = max(dot(r, uSun), 0.0);
  c = mix(c, skyAt(r.y) * 1.1, f) + uSunCol * lit * (pow(rs, 60.0) * 0.35 + pow(rs, 8.0) * 0.06) * (0.4 + 0.6 * sky);
  gl_FragColor = finish(c, dist);
}
"""

    const val SKY_VS = """
attribute vec2 aPos; uniform vec3 uR; uniform vec3 uU; uniform vec3 uF; varying vec3 vD;
void main() { vD = uF + uR * aPos.x + uU * aPos.y; gl_Position = vec4(aPos, 1.0, 1.0); }
"""
    const val SKY_FS = HP + LIGHT + """
uniform vec4 uBow; uniform float uTime; uniform float uStars; varying vec3 vD;
float hash(vec2 p) { p = fract(p * vec2(0.1031, 0.1137)); p += dot(p, p.yx + 33.33); return fract((p.x + p.y) * p.x); }
float noise(vec2 p) { vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f); return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y); }
void main() {
  vec3 d = normalize(vD); vec3 c = skyAt(d.y); float rs = max(dot(d, uSun), 0.0);
  c += uSunCol * (pow(rs, 400.0) * 1.6 + pow(rs, 24.0) * 0.22 + pow(rs, 4.0) * 0.10);
  // voiles de nuages hauts, très flous
  vec2 q = d.xz / (abs(d.y) + 0.18) * 1.6; float cl = noise(q + uTime * 0.01) * 0.6 + noise(q * 2.3 - uTime * 0.013) * 0.4;
  c = mix(c, vec3(1.0) * dot(uHor, vec3(0.36)) + uSunCol * 0.12, smoothstep(0.58, 0.90, cl) * 0.26 * smoothstep(0.02, 0.35, d.y));
  // le grand arc-en-ciel pastel
  float b = (acos(clamp(dot(d, uBow.xyz), -1.0, 1.0)) - 0.62) / 0.115; float m = smoothstep(0.0, 0.12, b) * (1.0 - smoothstep(0.88, 1.0, b)) * smoothstep(-0.12, 0.10, d.y);
  vec3 h = clamp(abs(fract(vec3(0.78) - b * 0.80 + vec3(0.0, 0.6667, 0.3333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
  c = mix(c, h * 0.75 + 0.35, m * 0.55 * uBow.w);
  if (uStars > 0.0) { vec2 g = vec2(atan(d.x, d.z) * 34.0, d.y * 46.0); vec2 id = floor(g); vec2 e = fract(g) - 0.5; float k = hash(id); float on = step(0.80, k) * uStars * smoothstep(0.0, 0.3, d.y); c += vec3(1.0, 0.95, 0.85) * on * smoothstep(0.13 * fract(k * 71.0) + 0.05, 0.0, length(e - (vec2(fract(k * 17.0), fract(k * 31.0)) - 0.5) * 0.6)) * (0.6 + 0.4 * sin(uTime * 2.0 + k * 60.0)); }
  gl_FragColor = vec4(tone(c), 0.55);
}
"""

    /** Effets : ombres et marques posées sur la route, étincelles, fumée, étoiles. Couleurs pré-multipliées ; alpha 0 = lumière ajoutée. */
    const val FX_VS = """
uniform mat4 uVP; attribute vec3 aPos; attribute vec3 aUv; attribute vec4 aCol; varying vec3 vU; varying vec4 vC;
void main() { vU = aUv; vC = aCol; gl_Position = uVP * vec4(aPos, 1.0); }
"""
    const val FX_FS = HP + """
uniform float uTime; varying vec3 vU; varying vec4 vC;
float sbox(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r; }
void main() {
  vec2 p = vU.xy; float k = vU.z; float a; vec3 add = vec3(0.0);
  if (k < 0.5) { a = 1.0 - smoothstep(-0.34, 0.26, sbox(p, vec2(0.72, 0.74), 0.42)); a *= a * 0.4 + 0.6; }                       // ombre d'un kart
  else if (k < 1.5) { a = 1.0 - smoothstep(0.0, 1.0, length(p)); a *= a; }                                                      // lueur
  else if (k < 2.5) { float r = length(p); float t = atan(p.x, p.y); float e = 0.62 + 0.30 * cos(t * 5.0); a = 1.0 - smoothstep(e - 0.10, e, r); add = vec3(0.35) * (1.0 - smoothstep(0.0, 0.5, r)); }   // étoile
  else if (k < 3.5) { a = (1.0 - smoothstep(0.2, 1.0, abs(p.x))) * smoothstep(-1.0, -0.2, p.y) * (1.0 - smoothstep(0.6, 1.0, p.y)); }   // trait
  else if (k < 4.5) { float c = fract(p.y * 1.5 + abs(p.x) * 0.55 - uTime * 2.2); float ch = smoothstep(0.0, 0.08, c) * (1.0 - smoothstep(0.42, 0.52, c)); float b = 1.0 - smoothstep(-0.04, 0.0, sbox(p, vec2(1.0), 0.22)); a = b; add = vec3(1.0, 0.95, 0.55) * ch * b * 0.9; }   // accélérateur
  else if (k < 5.5) { float r = length(p); a = smoothstep(0.70, 0.82, r) * (1.0 - smoothstep(0.90, 1.0, r)); }                       // anneau
  else if (k < 6.5) { float r = length(p + vec2(0.0, 0.0)); a = 1.0 - smoothstep(0.55, 1.0, r); add = vec3(0.16) * (p.y * 0.8 + 0.3) * a * vC.a; }      // bouffée de coton
  else { float r = length(p) + 0.07 * sin(atan(p.x, p.y) * 7.0); a = 1.0 - smoothstep(0.86, 0.94, r); add = vec3(0.55) * smoothstep(0.30, 0.0, length(p - vec2(-0.32, 0.36))) + vec3(0.12) * smoothstep(0.55, 0.85, r) * a; }   // gelée
  gl_FragColor = vec4(vC.rgb * a + add * max(vC.a, 0.3), vC.a * a);
}
"""

    /** Bulles de savon, boîtes et boucliers : une sphère mince, irisée, claire au bord. */
    const val BUB_VS = """
uniform mat4 uVP; uniform vec4 uB; attribute vec3 aPos; varying vec3 vN; varying vec3 vP;
void main() { vN = aPos; vP = uB.xyz + aPos * uB.w; gl_Position = uVP * vec4(vP, 1.0); }
"""
    const val BUB_FS = HP + LIGHT + """
uniform vec4 uCol; uniform float uTime; varying vec3 vN; varying vec3 vP;
void main() {
  vec3 n = normalize(vN); vec3 d = uCam - vP; float dist = length(d); vec3 v = d / dist; float nv = abs(dot(n, v)); float rim = pow(1.0 - nv, 2.2);
  float t = nv * 1.6 + n.y * 0.35 + sin(n.x * 4.0 + uTime) * 0.08; vec3 iri = 0.5 + 0.5 * cos(6.2832 * (t + vec3(0.0, 0.33, 0.67)));
  vec3 r = reflect(-v, n); float sp = smoothstep(0.94, 0.97, dot(r, uSun)) + smoothstep(0.965, 0.985, dot(r, normalize(uSun * vec3(-0.8, 0.5, -0.8)))) * 0.5;
  vec3 c = mix(uCol.rgb, iri * 0.8 + 0.35, 0.45) * (0.12 + rim * 0.95) + sp * 1.1; float a = uCol.a * (0.10 + 0.55 * rim);
  gl_FragColor = vec4(c * uCol.a, a);
}
"""

    const val QUAD_VS = "attribute vec2 aPos; varying vec2 vT; void main() { vT = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }"
    /** Réduction au quart, puis flou en deux passes. L'alpha porte la part de flou de chaque pixel. */
    const val DOWN_FS = HP + "uniform sampler2D uT; uniform vec2 uPx; varying vec2 vT; void main() { gl_FragColor = 0.25 * (texture2D(uT, vT + uPx * vec2(-1.0, -1.0)) + texture2D(uT, vT + uPx * vec2(1.0, -1.0)) + texture2D(uT, vT + uPx * vec2(-1.0, 1.0)) + texture2D(uT, vT + uPx)); }"
    const val BLUR_FS = HP + "uniform sampler2D uT; uniform vec2 uPx; varying vec2 vT; void main() { gl_FragColor = texture2D(uT, vT) * 0.2270 + (texture2D(uT, vT + uPx * 1.3846) + texture2D(uT, vT - uPx * 1.3846)) * 0.3162 + (texture2D(uT, vT + uPx * 3.2308) + texture2D(uT, vT - uPx * 3.2308)) * 0.0703; }"
    /** Image finale : bords lissés, lointain flou comme un film de jouets, halo des lumières, filets de vitesse. uFx : (vitesse, éclair, flou permis, temps). */
    const val OUT_FS = HP + """
uniform sampler2D uT; uniform sampler2D uB; uniform vec2 uPx; uniform vec4 uFx; uniform float uAsp; uniform vec3 uFlash; varying vec2 vT;
float hash(float p) { p = fract(p * 0.1031); p *= p + 33.33; return fract(p * (p + p)); }
float luma(vec3 c) { return dot(c, vec3(0.30, 0.59, 0.11)); }
void main() {
  vec4 m = texture2D(uT, vT);
  vec3 a = texture2D(uT, vT + uPx * vec2(-0.5, -0.5)).rgb, b = texture2D(uT, vT + uPx * vec2(0.5, -0.5)).rgb, c = texture2D(uT, vT + uPx * vec2(-0.5, 0.5)).rgb, d = texture2D(uT, vT + uPx * vec2(0.5, 0.5)).rgb;
  float la = luma(a), lb = luma(b), lc = luma(c), ld = luma(d), lm = luma(m.rgb); float lo = min(lm, min(min(la, lb), min(lc, ld))), hi = max(lm, max(max(la, lb), max(lc, ld)));
  vec2 dir = vec2(-((la + lb) - (lc + ld)), (la + lc) - (lb + ld)); float red = max((la + lb + lc + ld) * 0.03, 0.008); dir = clamp(dir / (min(abs(dir.x), abs(dir.y)) + red), -4.0, 4.0) * uPx;
  vec3 e1 = 0.5 * (texture2D(uT, vT - dir * 0.1667).rgb + texture2D(uT, vT + dir * 0.1667).rgb); vec3 e2 = e1 * 0.5 + 0.25 * (texture2D(uT, vT - dir * 0.5).rgb + texture2D(uT, vT + dir * 0.5).rgb); float l2 = luma(e2);
  vec3 col = hi - lo < 0.06 ? m.rgb : (l2 < lo || l2 > hi ? e1 : e2);
  if (uFx.z > 0.5) { vec4 bl = texture2D(uB, vT); col = mix(col, bl.rgb, smoothstep(0.02, 0.8, max(m.a, bl.a * m.a * 1.4))); vec3 gl = max(bl.rgb - 0.80, 0.0); col += gl * 0.75; }
  vec2 q = (vT - vec2(0.5, 0.54)) * vec2(uAsp, 1.0) / max(1.0, uAsp) * 2.0; float r = length(q);
  if (uFx.x > 0.01) { float an = atan(q.y, q.x) * 26.0; float id = floor(an); float h = hash(id + floor(uFx.w * 14.0) * 7.0); float w = 1.0 - abs(fract(an) - 0.5) * 2.0; float st = smoothstep(0.55, 1.0, w) * step(0.62, h) * smoothstep(0.72 + h * 0.25, 1.35, r); col = mix(col, vec3(1.0), st * uFx.x * 0.55); }
  col = mix(col, uFlash, uFx.y); col *= 1.0 - 0.16 * smoothstep(0.75, 1.6, r);
  float l = luma(col); col = mix(vec3(l), col, 1.20);
  gl_FragColor = vec4(col, 1.0);
}
"""
}
