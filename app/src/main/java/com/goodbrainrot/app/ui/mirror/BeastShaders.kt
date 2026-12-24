package com.goodbrainrot.app.ui.mirror

/**
 * La tête des animaux : la forme bouge (mâchoire, joues, lèvres) et le visage est dessiné au pixel par-dessus, donc net à toute
 * taille. Même lumière que la mascotte (voir MascotShaders).
 */
internal object BeastShaders {
    const val VERT = """
precision highp float;
attribute vec3 aP; attribute vec3 aN; attribute vec2 aX;
uniform mat4 uVP; uniform mat4 uM; uniform vec4 uPal[8];
uniform vec4 uMouth;               // ouverture, sourire, bisou, langue
uniform vec4 uAtMouth;             // hauteur, largeur, bas du nez, moustaches
varying vec3 vP; varying vec3 vN; varying vec3 vW; varying vec4 vC; varying float vA; varying float vF;
void main() {
  vec3 p = aP; float front = smoothstep(0.12, 0.42, p.z); float my = uAtMouth.x;
  float jaw = smoothstep(my + 0.02, my - 0.16, p.y) * front;
  p.y -= jaw * uMouth.x * 0.21; p.z -= jaw * uMouth.x * 0.035;
  vec2 c = vec2(abs(aP.x) - 0.42, aP.y - my - 0.12); p += aN * exp(-dot(c, c) * 15.0) * front * 0.065 * max(uMouth.y, 0.0);
  vec2 k = vec2(aP.x, aP.y - my); float lips = exp(-dot(k, k) * 17.0) * front * uMouth.z; p.z += lips * 0.17; p.x *= 1.0 - 0.16 * lips;
  vP = p; vF = front; vA = aX.x; vW = (uM * vec4(p, 1.0)).xyz; vN = (uM * vec4(aN, 0.0)).xyz;
  float code = floor(aX.y + 0.5); float mixed = floor(code / 64.0); code -= mixed * 64.0; float second = floor(code / 8.0);
  vC = mix(uPal[int(code - second * 8.0 + 0.5)], uPal[int(second + 0.5)], mixed / 32.0);
  gl_Position = uVP * vec4(vW, 1.0);
}
"""

    const val FRAG = """
precision highp float;
varying vec3 vP; varying vec3 vN; varying vec3 vW; varying vec4 vC; varying float vA; varying float vF;
uniform mat4 uM; uniform vec3 uEye; uniform float uPx;
uniform vec4 uMouth; uniform vec4 uAtMouth;
uniform vec4 uAtEye;               // x, y, demi-largeur, demi-hauteur
uniform vec4 uLids;                // ouverture gauche, droite ; yeux qui sourient ; surprise
uniform vec4 uGaze;                // regard x, y
uniform vec4 uBrow;                // x, y au repos, montee, colere
uniform vec3 uBrowInk; uniform float uFace;
float aa(float d, float px) { return clamp(0.5 - d / px, 0.0, 1.0); }
float softbox(vec3 r, vec3 d, vec3 u, vec3 s, vec2 size, float blur) {
  float k = dot(r, d); if (k <= 0.05) return 0.0;
  vec2 q = abs(vec2(dot(r, s), dot(r, u)) / k) - size;
  return (1.0 - smoothstep(-blur, blur, q.x)) * (1.0 - smoothstep(-blur, blur, q.y));
}
void main() {
  vec3 N = normalize(vN); vec3 V = normalize(uEye - vW);
  vec3 alb = vC.rgb; float gloss = max(vC.a, 0.0); float flat_ = 0.0; float occ = vA; vec3 deep = alb * alb * vec3(0.80, 0.66, 0.70);
  if (uFace > 0.5 && vF > 0.02) {
    vec3 X = normalize(uM[0].xyz); vec3 Y = normalize(uM[1].xyz); vec3 Z = normalize(uM[2].xyz);
    vec2 f = vP.xy; float px = uPx / max(dot(N, V), 0.35); vec3 ink = vec3(0.20, 0.075, 0.085);
    // joues roses
    for (int i = 0; i < 2; i++) { float s = i == 0 ? -1.0 : 1.0; vec2 q = f - vec2(s * 0.475, uAtMouth.x + 0.135 + 0.02 * uMouth.y);
      float a = 1.0 - smoothstep(0.03, 0.135, length(q)); alb = mix(alb, vec3(1.0, 0.44, 0.36), a * (0.34 + 0.22 * max(uMouth.y, 0.0))); }
    // moustaches : trois points et trois traits fins de chaque cote
    if (uAtMouth.w > 0.5) for (int i = 0; i < 3; i++) {
      float t = float(i) - 1.0; vec2 q = vec2(abs(f.x), f.y) - vec2(0.205 + 0.035 * (1.0 - abs(t)), uAtMouth.x + 0.085 + t * 0.042);
      alb = mix(alb, ink * 1.8, aa(length(q) - 0.0105, px) * 0.75);
      vec2 a0 = vec2(0.175, 0.020 + t * 0.030); vec2 ba = vec2(0.150, 0.006 + t * 0.042); float u = clamp(dot(q - a0, ba) / dot(ba, ba), 0.0, 1.0);
      alb = mix(alb, ink * 1.8, aa(length(q - a0 - ba * u + vec2(0.0, 0.012 * u * u)) - 0.0062 * (1.0 - 0.5 * u), px) * 0.55);
    }
    // bouche
    {
      float open = uMouth.x; float smile = uMouth.y; float kiss = uMouth.z;
      float w = uAtMouth.y * (1.0 + 0.16 * smile) * (1.0 - 0.56 * kiss) * (1.0 - 0.10 * open); float H = 0.335 * open + 0.085 * kiss;
      vec2 q = f - vec2(0.0, uAtMouth.x + 0.012 * open);
      float x = clamp(q.x / w, -1.0, 1.0); float s = sqrt(max(1.0 - x * x, 0.0));
      float bow = smile * 0.085; float two = 0.040 * (1.0 - kiss) * (1.0 - 0.35 * open);
      float base = bow * (x * x - 0.30); float pads = -two * sin(3.14159 * min(abs(x) * 1.12, 1.0));
      float top = base + pads + H * kiss * 0.50 * s + 0.003; float bot = base + min(pads, 0.0) * (1.0 - s) - H * (1.0 - 0.50 * kiss) * pow(s, mix(0.72, 1.0, kiss)) - 0.003;
      bot = min(bot, top - 0.006 * s);
      float slope = (2.0 * bow * abs(x) - two * 3.52 * cos(3.14159 * min(abs(x) * 1.12, 1.0))) / w;
      float side = abs(q.x) - w; float d = max(max(q.y - top, bot - q.y) / sqrt(1.0 + min(slope * slope, 2.0)), side);
      if (side > 0.0) d = length(vec2(side, q.y - base));
      alb = mix(alb, vec3(0.93, 0.36, 0.40), kiss * aa(d - 0.040, 0.014) * 0.85); gloss = mix(gloss, 1.2, kiss * aa(d - 0.040, 0.014));
      float in_ = aa(d, px); float big = smoothstep(0.03, 0.25, open);
      alb = mix(alb, deep, (1.0 - smoothstep(0.0, 0.050, abs(d - 0.012))) * 0.22 * big); occ = mix(occ, 1.0, 1.0 - smoothstep(0.0, 0.10, d));
      // le fond recule quand la tete tourne
      vec2 par = vec2(dot(V, X), dot(V, Y)) / max(dot(V, Z), 0.4);
      vec2 b = q + par * 0.055;
      vec3 inside = mix(vec3(0.62, 0.095, 0.125), vec3(0.235, 0.020, 0.055), smoothstep(0.0, 0.17, d * -1.0));
      vec2 tq = (b - vec2(0.0, base * 0.0 - H * (1.0 - 0.45 * kiss) + H * 0.12)) / vec2(w * 0.66, H * 0.46 + 0.001); float tl = length(tq);
      float tg = (1.0 - smoothstep(0.93, 1.05, tl)) * big * (1.0 - smoothstep(0.1, 0.4, uMouth.w));
      vec3 tc = mix(vec3(0.90, 0.30, 0.35), vec3(1.0, 0.52, 0.52), clamp(tq.y + 0.35, 0.0, 1.0)); tc *= 1.0 - 0.20 * (1.0 - smoothstep(0.02, 0.10, abs(tq.x))) * step(tq.y, 0.75);
      inside = mix(inside, tc, tg);
      float line = aa(abs(d) - mix(0.0125, 0.0085, big), px);
      // du nez a la bouche
      float up = clamp(q.y, 0.0, uAtMouth.z - uAtMouth.x); line = max(line, aa(length(vec2(q.x, q.y - up)) - 0.0095, px) * (1.0 - kiss * 0.6));
      vec3 mc = mix(inside, ink, line * (1.0 - 0.35 * big)); float a = max(in_, line);
      alb = mix(alb, mc, a); flat_ = max(flat_, a * 0.88); gloss = mix(gloss, 0.08 + 0.55 * tg, a);
    }
    // yeux
    for (int i = 0; i < 2; i++) {
      float s = i == 0 ? -1.0 : 1.0; float o = i == 0 ? uLids.x : uLids.y;
      vec2 R = uAtEye.zw * (1.0 + 0.13 * uLids.w); vec2 q = f - vec2(s * uAtEye.x, uAtEye.y) - uGaze.xy * vec2(0.022, 0.018) * smoothstep(0.2, 0.7, o);
      if (abs(q.x) > R.x * 1.7 || abs(q.y) > R.y * 1.7) continue;
      float x = q.x / R.x; float cl = 1.0 - min(o, 1.0);
      float mid = mix(-0.30 + 0.34 * x * x, 0.42 - 0.66 * x * x, uLids.z) * cl; float ho = max(o, 0.03);
      vec2 k = vec2(x, (q.y / R.y - mid) / ho); float l = length(k); vec2 g = k / max(l, 1e-3) / vec2(R.x, R.y * ho); float d = (l - 1.0) / max(length(g), 1e-3);
      float open_ = aa(d, px) * smoothstep(0.02, 0.12, o);
      vec2 e = q / R; vec3 ec = mix(vec3(0.050, 0.022, 0.030), vec3(0.36, 0.17, 0.10), smoothstep(0.05, 1.0, -e.y) * smoothstep(1.02, 0.62, length(e)));
      vec2 h = e - vec2(-0.30, 0.36) - uGaze.xy * 0.10; float hi = aa((length(h) - 0.30) * R.x, px) + 0.80 * aa((length(e - vec2(0.36, -0.38) - uGaze.xy * 0.06) - 0.135) * R.x, px);
      ec = mix(ec, vec3(1.0), clamp(hi, 0.0, 1.0));
      alb = mix(alb, deep, (1.0 - smoothstep(0.0, 0.035, d)) * 0.35 * smoothstep(0.02, 0.1, o));
      alb = mix(alb, ec, open_); flat_ = max(flat_, open_ * 0.86); gloss = mix(gloss, 0.8, open_); occ = mix(occ, 1.0, 1.0 - smoothstep(0.0, 0.04, d));
      N = normalize(mix(N, normalize(N + (X * k.x + Y * k.y) * 0.60), open_));
      // ferme : un trait courbe aux bouts ronds
      float sl = mix(0.68, -1.32, uLids.z) * x * R.y / R.x * cl; float ex_ = max(abs(x) - 1.05, 0.0) * R.x;
      float shut = length(vec2((q.y / R.y - mid) * R.y / sqrt(1.0 + sl * sl), ex_)) - 0.0185;
      float lash = aa(shut, px) * (1.0 - smoothstep(0.04, 0.14, o)); alb = mix(alb, ink, lash); flat_ = max(flat_, lash * 0.5); gloss = mix(gloss, 0.3, lash);
    }
    // sourcils : deux boudins
    for (int i = 0; i < 2; i++) {
      float s = i == 0 ? -1.0 : 1.0; vec2 q = f - vec2(s * (uBrow.x - 0.030 * uBrow.w), uBrow.y + 0.075 * uBrow.z - 0.070 * uBrow.w);
      float an = s * (0.42 * uBrow.w - 0.16 * uBrow.z - 0.10); float c = cos(an); float n = sin(an); q = vec2(c * q.x + n * q.y, c * q.y - n * q.x); q.y += 1.7 * q.x * q.x;
      float l = clamp(q.x, -0.078, 0.078); vec2 o = q - vec2(l, 0.0); float r = 0.0265 - 1.1 * l * l; float a = aa(length(o) - r, px);
      alb = mix(alb, deep, (1.0 - smoothstep(0.0, 0.03, length(q - vec2(l, -0.012)) - r)) * 0.35);
      alb = mix(alb, uBrowInk, a); gloss = mix(gloss, 0.6, a); occ = mix(occ, 1.0, a); N = normalize(mix(N, normalize(N + (X * o.x + Y * o.y) / r * 0.9), a));
    }
  }
  // ---- lumiere
  vec3 L = normalize(vec3(0.42, 0.80, 0.62)); float nv = clamp(dot(N, V), 0.0, 1.0);
  float dif = clamp((dot(N, L) + 0.42) / 1.42, 0.0, 1.0); dif *= dif * 0.35 + 0.65; float up = N.y * 0.5 + 0.5; float ao = mix(0.70, 1.0, occ);
  vec3 amb = mix(vec3(0.74, 0.60, 0.70), vec3(0.70, 0.67, 0.74), up);
  vec3 col = alb * (amb * ao + vec3(0.45, 0.41, 0.38) * dif * mix(0.75, 1.0, ao));
  col = mix(col, deep * (0.62 + 0.42 * up) * mix(0.8, 1.0, ao), (1.0 - dif) * 0.14); col = mix(col, alb * (0.86 + 0.16 * dif), flat_);
  vec3 r = reflect(-V, N); vec3 bd = normalize(vec3(0.36, 0.78, 0.55)); vec3 bu = normalize(vec3(-0.2, 0.55, -0.8)); vec3 bs = normalize(vec3(0.86, 0.0, -0.52));
  float s1 = softbox(r, bd, bu, bs, vec2(0.40, 0.30), 0.17); float s1b = softbox(r, bd, bu, bs, vec2(0.55, 0.45), 0.55);
  float s2 = softbox(r, normalize(vec3(-0.80, 0.45, 0.35)), vec3(0.0, 1.0, 0.0), normalize(vec3(0.40, 0.0, 0.92)), vec2(0.16, 0.55), 0.20);
  float fr = pow(1.0 - nv, 3.0); float cr = smoothstep(0.15, 0.75, occ);
  col += gloss * cr * (vec3(1.0, 0.97, 0.96) * (0.30 * s1 + 0.12 * s1b) + vec3(0.80, 0.78, 1.0) * 0.16 * s2);
  col += gloss * fr * cr * mix(vec3(0.45, 0.22, 0.42), vec3(0.95, 0.80, 0.92), up) * 0.42;
  col += vec3(0.16, 0.03, 0.12) * clamp(-N.y, 0.0, 1.0) * (0.4 + 0.6 * fr) * 0.35;
  gl_FragColor = vec4(min(col, vec3(1.0)), 1.0);
}
"""
}
