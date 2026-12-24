package com.goodbrainrot.app.ui.mascot

/**
 * Les programmes de la mascotte (OpenGL ES 2.0, donc utilisables dans n'importe quelle scène 3D de l'appli).
 *
 * Un seul programme pour toute la matière brillante : le corps (déformé d'un bloc : écrasement, flexion, torsion,
 * tremblement de gelée), les membres (tubes posés sur une courbe) et les pièces rigides. Le visage est dessiné par le
 * calcul, au pixel, à même la peau : il reste net à toute taille et suit toutes les déformations.
 */
internal object MascotShaders {
    const val VERT = """
precision highp float;
attribute vec3 aP; attribute vec3 aN; attribute vec2 aX;
uniform mat4 uVP; uniform mat4 uM;
uniform float uMode;               // 0 corps, 1 membre, 2 rigide
uniform vec3 uSq;                  // ecrasement x, y, z
uniform vec3 uBend;                // flexion x, flexion z, torsion
uniform vec4 uWob;                 // gelee : force, phase ; souffle ; -
uniform vec3 uB0; uniform vec3 uB1; uniform vec3 uB2; uniform vec3 uB3; uniform vec3 uRef; uniform float uFlip;
uniform vec4 uLimb;                // longueur, grosseur, fin de manche, doigts plies
uniform vec4 uPal[8];
varying vec3 vP; varying vec3 vN; varying vec3 vW; varying vec4 vC; varying float vA; varying float vT;
void main() {
  vec3 p = aP; vec3 n = aN; vec3 w; vec3 wn; float t = 0.0;
  vP = aP; vA = aX.x;
  if (uMode < 0.5) {
    p += n * (uWob.x * sin(p.y * 4.2 + p.x * 2.6 - uWob.y) + uWob.z * (0.6 + 0.4 * p.y));
    float h = p.y + 0.9;
    float belly = 1.0 + (1.0 - uSq.y) * 0.45 * (1.0 - h / 1.1);
    p.x *= uSq.x * belly; p.z *= uSq.z * belly; p.y = h * uSq.y - 0.9;
    n = normalize(n / uSq);
    float a = uBend.z * (h - 0.7); float c = cos(a); float s = sin(a);
    p.xz = vec2(c * p.x + s * p.z, c * p.z - s * p.x);
    n.xz = vec2(c * n.x + s * n.z, c * n.z - s * n.x);
    p.xz += uBend.xy * h * h * 0.28;
    n.y -= dot(uBend.xy, n.xz) * h * 0.56;
    w = (uM * vec4(p, 1.0)).xyz; wn = (uM * vec4(n, 0.0)).xyz;
  } else if (uMode < 1.5) {
    t = clamp(p.y / uLimb.x, 0.0, 1.0);
    float over = p.y - t * uLimb.x;
    float k = 1.0 - t;
    vec3 b = uB0 * k * k * k + uB1 * 3.0 * k * k * t + uB2 * 3.0 * k * t * t + uB3 * t * t * t;
    vec3 T = normalize((uB1 - uB0) * k * k + (uB2 - uB1) * 2.0 * k * t + (uB3 - uB2) * t * t + vec3(0.0, 1e-5, 0.0));
    vec3 Z = normalize(uRef - T * dot(uRef, T));
    vec3 X = cross(T, Z) * uFlip;
    float r = uLimb.y;
    if (uLimb.z > 0.01) {
      float e = t - uLimb.z;
      r *= 1.0 + 0.24 * (1.0 - smoothstep(-0.05, 0.02, e)) + 0.12 * exp(-e * e * 260.0);
    }
    p.x *= r; p.z *= r;
    float up = max(over - 0.16, 0.0); p.z += uLimb.w * up * up * 2.4; over -= uLimb.w * up * 0.25;
    w = b + X * p.x + T * over + Z * p.z;
    wn = X * n.x + T * n.y + Z * n.z;
  } else {
    w = (uM * vec4(p, 1.0)).xyz; wn = (uM * vec4(n, 0.0)).xyz;
  }
  vT = t; vW = w; vN = wn; 
  float code = floor(aX.y + 0.5); float mixed = floor(code / 64.0); code -= mixed * 64.0; float second = floor(code / 8.0);
  vC = mix(uPal[int(code - second * 8.0 + 0.5)], uPal[int(second + 0.5)], mixed / 32.0);
  gl_Position = uVP * vec4(w, 1.0);
}
"""

    const val FRAG = """
precision highp float;
varying vec3 vP; varying vec3 vN; varying vec3 vW; varying vec4 vC; varying float vA; varying float vT;
uniform mat4 uM;
uniform vec3 uEye;                 // camera
uniform float uSkin;               // 1 : peau de cerveau (corps, bras, jambes)
uniform float uFace;               // 1 : porte le visage
uniform vec4 uEyeL; uniform vec4 uEyeR;   // ouverture, sourire de l'oeil ferme, rire (> <), joue qui remonte
uniform vec4 uGaze;                // regard x, y, pupille, eclat
uniform vec4 uBrow;                // hauteur et angle, gauche puis droite
uniform vec4 uMouth;               // ouverture, largeur, sourire, arrondi
uniform vec4 uCheek;               // force, strabisme, langue tiree, taille d'un pixel
uniform vec4 uCoat;                // peau d'emprunt : couleur, force
uniform float uShell;              // peau d'acier
uniform vec4 uSleeve;              // couleur de manche, fin
uniform vec4 uOcc0; uniform vec4 uOcc1;   // mains : centre, rayon (ombre douce sur le corps)
uniform vec4 uTint;                // lumiere de l'endroit : teinte, force
uniform vec4 uLamp; uniform vec4 uLampC;   // lampe proche : place, portee ; couleur, force
uniform float uAlpha;

float aa(float d, float px) { return clamp(0.5 - d / px, 0.0, 1.0); }

float softbox(vec3 r, vec3 d, vec3 u, vec3 s, vec2 size, float blur) {
  float k = dot(r, d); if (k <= 0.05) return 0.0;
  vec2 q = abs(vec2(dot(r, s), dot(r, u)) / k) - size;
  return (1.0 - smoothstep(-blur, blur, q.x)) * (1.0 - smoothstep(-blur, blur, q.y));
}

void main() {
  vec3 N = normalize(vN);
  vec3 V = normalize(uEye - vW);
  vec3 alb = vC.rgb; float gloss = max(vC.a, 0.0); float flat_ = 0.0; float occ = vA;
  // matieres a part : brillance au-dela de 2,6 = metal poli ; negative = lampe allumee
  float metal = smoothstep(2.45, 2.90, vC.a); float lamp = 1.0 - smoothstep(-0.90, -0.30, vC.a); gloss = mix(gloss, 1.0, metal);
  vec3 deep = alb * alb * vec3(0.80, 0.70, 0.78);
  if (uSkin > 0.5) {
    float hgt = clamp(vW.y / 2.2, 0.0, 1.0);
    alb = mix(vec3(0.985, 0.560, 0.680), vec3(1.0, 0.725, 0.810), smoothstep(0.1, 0.9, hgt));
    deep = vec3(0.90, 0.36, 0.52);
    alb = mix(alb, uCoat.rgb * mix(0.93, 1.07, smoothstep(0.1, 0.9, hgt)), uCoat.w); deep = mix(deep, uCoat.rgb * uCoat.rgb * 0.78, uCoat.w); metal = uShell;
    gloss = 1.0;
    if (uSleeve.w > 0.01) { float s = smoothstep(uSleeve.w + 0.012, uSleeve.w - 0.012, vT); alb = mix(alb, uSleeve.rgb, s); deep = mix(deep, uSleeve.rgb * uSleeve.rgb * 0.75, s); }
    alb = mix(mix(deep, alb, 0.15), alb, occ);
  }
  float glow = 0.0;

  // ---------------------------------------------------------------- le visage
  if (uFace > 0.5 && vP.z > 0.0) {
    vec2 f = vec2(1.03 * atan(vP.x, vP.z), vP.y);
    vec3 X = normalize(uM[0].xyz); vec3 Y = normalize(uM[1].xyz);
    float px = uCheek.w / max(dot(N, V), 0.35);
    vec3 ink = vec3(0.235, 0.075, 0.150);
    // joues
    for (int i = 0; i < 2; i++) {
      float s = i == 0 ? -1.0 : 1.0;
      vec2 q = f - vec2(s * 0.585, -0.115 + 0.03 * uCheek.x);
      float d = length(q * vec2(1.0, 1.06)) - (0.150 + 0.012 * uCheek.x);
      float a = 1.0 - smoothstep(-0.055, 0.02, d);
      alb = mix(alb, vec3(1.0, 0.42, 0.41), a * (0.62 + 0.25 * uCheek.x));
      occ = mix(occ, 1.0, a);
    }
    // bouche
    {
      float w = uMouth.y * (1.0 - 0.30 * uMouth.w); float H = 0.36 * uMouth.x;
      vec2 q = f - vec2(0.0, -0.085 + 0.02 * uMouth.x);
      float x = clamp(q.x / w, -1.0, 1.0); float s = sqrt(max(1.0 - x * x, 0.0));
      float bow = uMouth.z * mix(0.085, 0.030, smoothstep(0.05, 0.45, uMouth.x));
      float mid = bow * (x * x - 0.45);
      float top = mid + H * uMouth.w * 0.50 * s + 0.004;
      float bot = mid - H * (1.0 - 0.50 * uMouth.w) * mix(pow(s, 0.80), s, uMouth.w) - 0.004;
      float slope = 2.0 * bow * x / w;
      float side = abs(q.x) - w;
      float d = max(max(q.y - top, bot - q.y) / sqrt(1.0 + slope * slope), side);
      if (side > 0.0) d = length(vec2(side, q.y - mid));
      float in_ = aa(d, px);
      // levre : un bourrelet autour de l'ouverture, creuse au bord
      float lip = 1.0 - smoothstep(0.0, 0.055, abs(d - 0.02));
      alb = mix(alb, vec3(0.93, 0.42, 0.55), lip * 0.30 * smoothstep(0.02, 0.2, uMouth.x));
      vec3 inside = mix(vec3(0.50, 0.075, 0.150), vec3(0.24, 0.02, 0.07), smoothstep(-0.02, 0.10 + H * 0.4, q.y - bot));
      vec2 tq = (q - vec2(0.0, bot * 0.0 - H * (1.0 - 0.42 * uMouth.w) - 0.004 + H * 0.10)) / vec2(w * 0.72, H * 0.42 + 0.001);
      float tg = 1.0 - smoothstep(0.92, 1.04, length(tq));
      inside = mix(inside, mix(vec3(0.95, 0.38, 0.45), vec3(1.0, 0.55, 0.58), clamp(tq.y, 0.0, 1.0)), tg);
      float line = aa(abs(d) - 0.0125, px);
      vec3 mc = mix(inside, ink * 1.25, line * (1.0 - 0.45 * smoothstep(0.1, 0.4, uMouth.x)));
      float a = max(in_, line);
      alb = mix(alb, mc, a); flat_ = max(flat_, a * 0.85); gloss = mix(gloss, 0.10 + 0.5 * tg, a); occ = mix(occ, 1.0, a);
      // la langue tiree : elle sort de la bouche et pend sur le menton
      if (uCheek.z > 0.02) {
        vec2 t0 = vec2(0.012, bot + 0.055); vec2 t1 = vec2(0.030, bot - 0.02 - 0.150 * uCheek.z);
        vec2 ba = t1 - t0; float u = clamp(dot(q - t0, ba) / dot(ba, ba), 0.0, 1.0); vec2 o = q - t0 - ba * u;
        float r = (0.070 + 0.014 * u) * smoothstep(0.0, 0.35, uCheek.z); float dt = length(o) - r;
        float shade = (1.0 - smoothstep(0.0, 0.05, dt)) * 0.35 * step(q.y, bot + 0.02); alb = mix(alb, deep, shade);
        float ta = aa(dt, px); vec3 tc = mix(vec3(1.0, 0.50, 0.56), vec3(0.90, 0.30, 0.40), smoothstep(0.55, 1.0, length(o) / r));
        tc = mix(tc, vec3(0.80, 0.24, 0.34), (1.0 - smoothstep(0.004, 0.014, abs(o.x))) * smoothstep(0.05, 0.4, u) * (1.0 - smoothstep(0.75, 1.0, u)) * 0.7);
        alb = mix(alb, tc, ta); flat_ = mix(flat_, 0.55, ta); gloss = mix(gloss, 0.8, ta); occ = mix(occ, 1.0, ta);
      }
    }
    // yeux
    for (int i = 0; i < 2; i++) {
      float s = i == 0 ? -1.0 : 1.0;
      vec4 e = i == 0 ? uEyeL : uEyeR;
      vec2 R = vec2(0.176, 0.192);
      vec2 q = f - vec2(s * 0.365, 0.215);
      if (abs(q.x) > 0.27 || abs(q.y) > 0.30) continue;
      float x = q.x / R.x;
      float o = clamp(e.x, 0.0, 1.15);
      float cl = 1.0 - min(o, 1.0);
      float mid = (e.y * (0.26 - 0.56 * x * x) - 0.12) * cl;
      float ho = max(o, 0.03);
      vec2 k = vec2(x, (q.y / R.y - mid) / ho);
      // la joue qui remonte coupe le bas de l'oeil (sourire des yeux)
      float low = k.y + 1.0 - e.w * (0.72 - 0.5 * x * x);
      float l = length(k); vec2 g = k / max(l, 1e-3) / vec2(R.x, R.y * ho);
      float d = (l - 1.0) / max(length(g), 1e-3);
      float dl = -low * R.y * ho;
      float dd = max(d, dl);
      float show = 1.0 - e.z;
      float open_ = aa(dd, px) * smoothstep(0.02, 0.10, o) * show;
      // oeil : blanc bombe, iris nuit, reflets
      vec2 pc = uGaze.xy * vec2(0.052, 0.058) + vec2(-s * (0.014 + 0.050 * uCheek.y), -0.004);
      float pr = 0.134 * uGaze.z;
      vec2 pq = q - pc; float pd = length(pq) - pr;
      vec3 white = mix(vec3(0.99, 0.985, 1.0), vec3(0.72, 0.66, 0.84), smoothstep(-0.10, 0.0, d) * smoothstep(-0.6, 1.0, k.y));
      vec3 iris = mix(vec3(0.018, 0.020, 0.075), vec3(0.10, 0.20, 0.52), smoothstep(0.15, 1.0, -pq.y / pr) * smoothstep(1.0, 0.55, length(pq) / pr));
      iris += vec3(0.05, 0.03, 0.12) * smoothstep(0.75, 1.0, length(pq) / pr);
      vec3 ec = mix(white, iris, aa(pd, px));
      vec2 hq = pq - vec2(-0.046, 0.058) + uGaze.xy * 0.012;
      float hi = aa(length(hq * vec2(1.0, 0.92)) - 0.036 * uGaze.w, px) + 0.85 * aa(length(pq - vec2(0.052, -0.054)) - 0.0165 * uGaze.w, px);
      ec = mix(ec, vec3(1.0), clamp(hi, 0.0, 1.0));
      // paupiere : l'arrondi de peau autour de l'oeil, ombre au-dessus
      float ring = (1.0 - smoothstep(0.0, 0.05, dd)) * show * smoothstep(0.02, 0.1, o);
      alb = mix(alb, deep, ring * 0.35);
      alb = mix(alb, ec, open_); flat_ = max(flat_, open_ * 0.93); gloss = mix(gloss, 0.55, open_); occ = mix(occ, 1.0, open_);
      N = normalize(mix(N, normalize(N + (X * k.x + Y * k.y) * 0.55), open_));
      // cils : trait epais en haut, qui devient tout l'oeil quand il est ferme
      float th = mix(0.0165, 0.0150, o) * (1.0 - 0.35 * x * x);
      float upper = mix(1.0, smoothstep(-0.25, 0.35, k.y), smoothstep(0.05, 0.35, o));
      // (ferme : un seul trait sur la courbe de la paupiere, aux bouts arrondis)
      float sl = -1.12 * e.y * cl * x * R.y / R.x; float ex_ = max(abs(x) - 0.88, 0.0) * R.x;
      float shut = length(vec2((q.y / R.y - mid) * R.y / sqrt(1.0 + sl * sl), ex_));
      float lash = mix(aa(shut - 0.0175, px), aa(abs(d - th * 0.4) - th, px) * upper, smoothstep(0.03, 0.12, o)) * show;
      // yeux qui rient tres fort : > <
      vec2 a0 = vec2(s * 0.13, 0.095); vec2 a1 = vec2(-s * 0.105, 0.0); vec2 hq2 = vec2(q.x, abs(q.y + 0.01));
      vec2 ba = a1 - a0; float tt = clamp(dot(hq2 - a0, ba) / dot(ba, ba), 0.0, 1.0);
      lash = max(lash, aa(length(hq2 - a0 - ba * tt) - 0.023, px) * e.z);
      alb = mix(alb, ink, lash); flat_ = max(flat_, lash * 0.5); gloss = mix(gloss, 0.4, lash);
    }
    // sourcils : de petits boudins sombres
    for (int i = 0; i < 2; i++) {
      float s = i == 0 ? -1.0 : 1.0;
      vec2 b = i == 0 ? uBrow.xy : uBrow.zw;
      vec2 q = f - vec2(s * 0.355, 0.515 + b.x);
      float c = cos(b.y * s); float n = -sin(b.y * s);
      q = vec2(c * q.x + n * q.y, c * q.y - n * q.x);
      q.y += 1.9 * q.x * q.x;
      float l = clamp(q.x, -0.082, 0.082); vec2 o = q - vec2(l, 0.0);
      float r = 0.0285 - 0.05 * abs(l) * abs(l);
      float a = aa(length(o) - r, px);
      alb = mix(alb, vec3(0.30, 0.10, 0.18), a); gloss = mix(gloss, 0.7, a); occ = mix(occ, 1.0, a);
      N = normalize(mix(N, normalize(N + (X * o.x + Y * o.y) / r * 0.9), a));
      float sh = 1.0 - smoothstep(0.0, 0.035, length(q - vec2(l, -0.012)) - r); alb = mix(alb, deep, sh * (1.0 - a) * 0.35);
    }
  }

  // ---------------------------------------------------------------- ombres douces des mains
  float sh = 1.0;
  if (uFace > 0.5) {
    for (int i = 0; i < 2; i++) {
      vec4 o = i == 0 ? uOcc0 : uOcc1;
      vec3 d = o.xyz + vec3(-0.05, 0.10, 0.04) - vW; float l = length(d);
      sh *= 1.0 - 0.50 * clamp(dot(N, d / l) + 0.35, 0.0, 1.0) * clamp(o.w * o.w / (l * l), 0.0, 1.0);
    }
  }

  // ---------------------------------------------------------------- lumiere
  vec3 L = normalize(vec3(0.42, 0.80, 0.62));
  float nv = clamp(dot(N, V), 0.0, 1.0);
  float dif = clamp((dot(N, L) + 0.42) / 1.42, 0.0, 1.0); dif *= dif * 0.35 + 0.65;
  float up = N.y * 0.5 + 0.5;
  float ao = mix(0.70, 1.0, occ) * sh;
  vec3 amb = mix(vec3(0.74, 0.60, 0.70), vec3(0.70, 0.67, 0.74), up);
  vec3 lit = amb * ao + vec3(0.45, 0.41, 0.38) * dif * mix(0.75, 1.0, ao);
  vec3 col = alb * lit;
  // la lumiere passe dans la matiere : l'ombre reste rose et chaude
  float scatter = (1.0 - dif) * (0.55 + 0.45 * ao);
  col = mix(col, deep * (0.62 + 0.42 * up) * mix(0.8, 1.0, ao), scatter * 0.32 * uSkin);
  col = mix(col, alb * (0.86 + 0.16 * dif) * mix(0.8, 1.0, sh), flat_);
  // reflets : une grande boite a lumiere, une bande froide, un lisere
  vec3 r = reflect(-V, N);
  float s1 = softbox(r, normalize(vec3(0.36, 0.78, 0.55)), normalize(vec3(-0.2, 0.55, -0.8)), normalize(vec3(0.86, 0.0, -0.52)), vec2(0.40, 0.30), 0.17);
  float s1b = softbox(r, normalize(vec3(0.36, 0.78, 0.55)), normalize(vec3(-0.2, 0.55, -0.8)), normalize(vec3(0.86, 0.0, -0.52)), vec2(0.55, 0.45), 0.55);
  float s2 = softbox(r, normalize(vec3(-0.80, 0.45, 0.35)), vec3(0.0, 1.0, 0.0), normalize(vec3(0.40, 0.0, 0.92)), vec2(0.16, 0.55), 0.20);
  float fr = pow(1.0 - nv, 3.0);
  float cr = smoothstep(0.15, 0.75, occ) * sh;
  if (uFace > 0.5) cr *= mix(0.30, 1.0, max(smoothstep(0.55, 0.95, length((vP.xy - vec2(0.0, -0.05)) * vec2(1.0, 1.12))), step(vP.z, 0.0)));
  col += gloss * cr * (vec3(1.0, 0.97, 0.96) * (0.34 * s1 + 0.13 * s1b) + vec3(0.80, 0.78, 1.0) * 0.16 * s2);
  col += gloss * fr * cr * (mix(vec3(0.45, 0.22, 0.42), vec3(0.95, 0.80, 0.92), up) * 0.42);
  // renvoi mauve du sol, par en dessous
  col += vec3(0.16, 0.03, 0.12) * clamp(-N.y, 0.0, 1.0) * (0.4 + 0.6 * fr) * mix(0.35, 1.0, uSkin);
  metal *= 1.0 - flat_;
  if (metal > 0.01) {
    // un studio dans le metal : le sol rose, l'horizon sombre, le mur mauve, la lumiere d'en haut
    vec3 env = mix(vec3(0.72, 0.52, 0.66), vec3(0.46, 0.42, 0.70), smoothstep(-0.55, 0.30, r.y));
    env = mix(env, vec3(1.0, 0.97, 1.0), 0.85 * smoothstep(0.25, 0.90, r.y));
    // (le sol s'assombrit vers le bas, l'horizon est doux : pas de ligne en travers du visage)
    env *= mix(0.42, 1.0, smoothstep(-0.95, -0.25, r.y)) * (1.0 - 0.34 * (1.0 - smoothstep(0.0, 0.42, abs(r.y + 0.02))));
    vec3 mc = alb * (env * 1.12 + 0.16) * mix(0.42, 1.0, ao) + (vec3(1.0, 0.98, 0.96) * (0.60 * s1 + 0.18 * s1b) + vec3(0.72, 0.76, 1.0) * 0.45 * s2) * cr + alb * fr * 0.35;
    col = mix(col, mc, metal);
  }
  col = mix(col, vC.rgb, lamp * (1.0 - uSkin));
  col *= mix(vec3(1.0), uTint.rgb, uTint.w);
  if (uLampC.a > 0.0) {
    vec3 d = uLamp.xyz - vW; float q = length(d); float k = clamp(1.0 - q / uLamp.w, 0.0, 1.0); k *= k * (0.30 + 0.70 * clamp(dot(N, d / q) * 0.8 + 0.2, 0.0, 1.0));
    col += mix(alb, vec3(1.0), 0.10) * uLampC.rgb * uLampC.a * k * mix(0.5, 1.0, occ);
  }
  gl_FragColor = vec4(min(col, vec3(1.0)) * uAlpha, uAlpha);
}
"""

    /** Verre (casque, lunettes) : presque rien de face, brillant sur les bords. */
    const val GLASS_FRAG = """
precision highp float;
varying vec3 vP; varying vec3 vN; varying vec3 vW; varying vec4 vC; varying float vA; varying float vT;
uniform vec3 uEye; uniform float uAlpha;
void main() {
  vec3 N = normalize(vN); vec3 V = normalize(uEye - vW);
  float nv = abs(dot(N, V)); float fr = pow(1.0 - nv, 2.6);
  vec3 r = reflect(-V, N);
  vec2 q = vec2(r.x - 0.42 + r.y * 0.25, r.y - 0.62);
  float w1 = (1.0 - smoothstep(0.10, 0.17, abs(q.x))) * (1.0 - smoothstep(0.17, 0.26, abs(q.y)));
  float w2 = (1.0 - smoothstep(0.02, 0.05, abs(q.x + 0.25))) * (1.0 - smoothstep(0.17, 0.26, abs(q.y)));
  float a = clamp(vC.a * 0.16 + fr * 0.75, 0.0, 0.9);
  vec3 c = mix(vC.rgb, vec3(0.93, 0.96, 1.0), fr) * a + vec3(1.0) * (0.55 * w1 + 0.35 * w2);
  gl_FragColor = vec4(c, max(a, 0.55 * w1 + 0.35 * w2)) * uAlpha;
}
"""

    const val SHADOW_VERT = """
precision highp float;
attribute vec3 aP; uniform mat4 uVP; uniform vec4 uAt; varying vec2 vQ;
void main() { vQ = aP.xz; gl_Position = uVP * vec4(uAt.x + aP.x * uAt.z, 0.0, uAt.y + aP.z * uAt.w, 1.0); }
"""
    const val SHADOW_FRAG = """
precision highp float;
varying vec2 vQ; uniform vec4 uShade;
void main() { float d = clamp(1.0 - length(vQ), 0.0, 1.0); float a = uShade.a * d * d * (3.0 - 2.0 * d); gl_FragColor = vec4(uShade.rgb * a, a); }
"""
}
