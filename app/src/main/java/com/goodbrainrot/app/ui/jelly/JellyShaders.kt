package com.goodbrainrot.app.ui.jelly

// ===========================================================================
// Animaux en gelée — les shaders (OpenGL ES 2.0).
//  - PIECE : la gelée. Déformation au sommet (écrasement, penché, onde), lumière qui traverse selon l'épaisseur,
//    fenêtres de studio en reflet, liseré clair. Mêmes programmes pour les œufs, ballons, glaçons, paniers.
//  - ROOM  : la chambre arc-en-ciel floue du fond, calculée une fois dans une petite texture.
//  - TRAY  : le plateau de verre, ses alvéoles et le miel qui coule d'une case à l'autre.
//  - FX    : ombres colorées, éclats de gelée, étincelles, anneaux, rayons (un seul lot de rectangles).
// ===========================================================================
internal object JellyShaders {
    const val PIECE_VS = """
attribute vec3 aPos; attribute vec3 aNrm; attribute vec4 aCol; attribute vec4 aPar;
uniform vec4 uView;      // 2/largeur, 2/hauteur, point de fuite (px)
uniform vec4 uP;         // centre (px), taille d'une case (px), profondeur
uniform vec4 uS;         // hauteur (1 = repos), penche en x, penche en z, onde
uniform vec4 uT;         // yeux ouverts, bouche, regard x, regard y
uniform vec2 uW;         // phase de l'onde, gonflement
uniform mat3 uR;
varying vec3 vN; varying vec4 vC; varying vec4 vQ;
void main(){
  vec3 p = aPos; vec3 n = aNrm;
  float part = aPar.z;
  if (part > 0.5) {
    if (part < 1.5) { p.y = mix(aPar.w, p.y, uT.x); p.xy += uT.zw * 0.022; }
    else if (part < 2.5) p.y = mix(aPar.w, p.y, uT.y);
    else p.y -= uT.y * 0.045 * (0.4 + p.z);
  }
  float h = p.y + 0.45;
  float sq = uS.x; float wide = 1.0 / sqrt(max(sq, 0.2));
  float wave = uS.w * sin(p.y * 10.0 - uW.x);
  p.xz *= (wide + wave) * uW.y; p.y = h * sq * uW.y - 0.45 + (1.0 - uW.y) * 0.45;
  n.y /= sq; n.xz /= wide; n.y -= uS.w * cos(p.y * 10.0 - uW.x) * 2.5 * length(aPos.xz);
  p.x += uS.y * h * h * 1.6; p.z += uS.z * h * h * 1.6;
  n.y -= 3.2 * h * (uS.y * n.x + uS.z * n.z);
  p = uR * p; n = uR * n;
  float k = 1.0 / (1.0 - p.z * 0.075);
  vec2 s = uP.xy + vec2(p.x, -p.y) * uP.z;
  s = uView.zw + (s - uView.zw) * mix(1.0, k, 0.55) + vec2(p.x, -p.y) * uP.z * (k - 1.0) * 0.45;
  gl_Position = vec4(s.x * uView.x - 1.0, 1.0 - s.y * uView.y, uP.w - p.z * 0.04, 1.0);
  vN = n; vC = aCol; vQ = vec4(aPar.xy, aPos.y, aPar.w);
}
"""

    const val PIECE_FS = """
precision mediump float;
varying vec3 vN; varying vec4 vC; varying vec4 vQ;
uniform vec4 uFx;        // lueur intérieure, blanc, opacité, givre
uniform vec3 uEnvT; uniform vec3 uEnvB; uniform vec3 uTint;
void main(){
  vec3 N = normalize(vN); N.z = max(N.z, 0.0); N = normalize(N + vec3(0.0, 0.0, 0.0001));
  float nv = N.z;
  vec3 c = vC.rgb * uTint; float jel = clamp(vC.a, 0.0, 1.0);
  if (vC.a < -0.5) { gl_FragColor = vec4(vec3(uFx.z), uFx.z); return; }
  float th = vQ.x; float ao = vQ.y;
  float d = dot(N, vec3(-0.40, 0.70, 0.59));
  float wrap = clamp(d * 0.5 + 0.5, 0.0, 1.0);
  float rim = 1.0 - nv;
  // la gelée : profonde et saturée au cœur, claire là où elle est mince, et la lumière entrée en haut ressort en bas
  vec3 deep = c * mix(vec3(1.0), c, 0.85);
  float outl = clamp(dot(N, vec3(0.42, -0.80, 0.42)) * 0.62 + 0.38, 0.0, 1.0); outl *= outl;
  vec3 thin = c * 1.10 + 0.13;
  vec3 J = mix(thin, deep, clamp(th * (0.95 - 0.55 * outl) * (0.50 + 0.50 * nv), 0.0, 1.0));
  J *= 0.60 + 0.52 * wrap;
  J += (c * 0.80 + 0.03) * outl * 0.50;
  J += thin * uFx.x;
  // le bonbon opaque
  vec3 S = c * (0.34 + 0.80 * wrap * wrap) + c * uEnvB * 0.16 * (1.0 - wrap);
  vec3 col = mix(S, J, jel) * (0.62 + 0.38 * ao);
  // reflets : grande fenêtre en haut à gauche, bandeau à droite, sol coloré dessous
  vec3 R = vec3(2.0 * nv * N.x, 2.0 * nv * N.y, 2.0 * nv * nv - 1.0);
  float fres = rim * rim; fres *= fres * 0.55 + 0.45 * rim;
  vec3 env = mix(uEnvB, uEnvT, smoothstep(-0.5, 0.7, R.y));
  col += env * (0.045 + 0.62 * fres) * (0.40 + 0.60 * jel);
  vec2 q = vec2(R.x * 0.92 + R.y * 0.39, R.y * 0.92 - R.x * 0.39) - vec2(-0.16, 0.74);
  float win = smoothstep(0.20, 0.13, abs(q.x)) * smoothstep(0.135, 0.075, abs(q.y)) * step(0.0, R.z + 0.6);
  float bar = smoothstep(0.07, 0.02, abs(R.x - 0.80)) * smoothstep(0.42, 0.20, abs(R.y - 0.10));
  float spk = pow(clamp(dot(N, vec3(-0.27, 0.50, 0.82)), 0.0, 1.0), 60.0);
  // épaule douce : une gelée claire ne devient jamais un trou blanc
  vec3 over = max(col - 0.84, 0.0); col = min(col, vec3(0.84)) + 0.17 * (1.0 - exp(-over * 3.2));
  float open = smoothstep(0.62, 0.92, ao);
  col += win * 0.80 * (0.35 + 0.65 * open) + bar * 0.26 * open + spk * 0.20;
  col = mix(col, vec3(0.80, 0.93, 1.0) * (0.55 + 0.5 * wrap), uFx.w);
  col = mix(col, vec3(1.0, 0.98, 0.92), uFx.y);
  gl_FragColor = vec4(col * uFx.z, uFx.z);
}
"""

    /** Le glaçon : presque transparent de face, blanc sur les arêtes, fêlé quand il a pris un coup. */
    const val ICE_FS = """
precision mediump float;
varying vec3 vN; varying vec4 vC; varying vec4 vQ;
uniform vec4 uFx;        // fêlure (0..1), blanc, opacité, épaisseur (0.5 ou 1)
uniform vec3 uEnvT; uniform vec3 uEnvB; uniform vec3 uTint;
void main(){
  vec3 N = normalize(vN); float nv = max(N.z, 0.0); float rim = 1.0 - nv;
  vec3 R = vec3(2.0 * nv * N.x, 2.0 * nv * N.y, 2.0 * nv * nv - 1.0);
  vec2 q = vec2(R.x * 0.92 + R.y * 0.39, R.y * 0.92 - R.x * 0.39) - vec2(-0.16, 0.74);
  float win = smoothstep(0.22, 0.12, abs(q.x)) * smoothstep(0.15, 0.07, abs(q.y));
  float edge = smoothstep(0.15, 0.95, rim);
  float a = 0.16 + 0.34 * (uFx.w - 0.5) + 0.62 * edge + win * 0.8;
  // les fêlures partent d'un point et zigzaguent
  vec2 u = vC.rg - vec2(0.56, 0.47); float an = atan(u.y, u.x) + 0.30 * sin(length(u) * 34.0); float r = length(u);
  float sp = abs(fract(an * 0.9549 + 0.18) - 0.5); float cr = smoothstep(0.030, 0.004, sp * r) * smoothstep(0.50, 0.30, r) * uFx.x;
  a += cr * 0.9;
  vec3 col = mix(vec3(0.62, 0.87, 1.0), vec3(0.95, 0.99, 1.0), edge) + win * 0.6 + clamp(N.y, 0.0, 1.0) * 0.15 + cr * 0.4;
  a = clamp(a + uFx.y, 0.0, 1.0) * uFx.z;
  gl_FragColor = vec4(mix(col, vec3(1.0), uFx.y) * a, a);
}
"""

    const val QUAD_VS = """
attribute vec2 aPos; varying vec2 vP;
uniform vec4 uRect;      // centre et demi-taille en coordonnées d'écran normalisées
uniform vec4 uMap;       // vP = aPos * uMap.xy + uMap.zw
void main(){ vP = aPos * uMap.xy + uMap.zw; gl_Position = vec4(uRect.xy + aPos * uRect.zw, 0.99, 1.0); }
"""

    /** vP : x de -aspect à +aspect, y de -1 (bas) à 1 (haut), rapporté au petit côté. */
    const val ROOM_FS = """
precision highp float;
varying vec2 vP;
uniform vec2 uHalf;      // demi-largeur et demi-hauteur dans ce repère
uniform vec3 uTop; uniform vec3 uLow; uniform vec3 uFloor; uniform vec4 uMood;   // arc-en-ciel, teinte des jouets, lueur, graine
vec3 hue(float h){ return clamp(abs(mod(h * 6.0 + vec3(0.0, 4.0, 2.0), 6.0) - 3.0) - 1.0, 0.0, 1.0); }
vec3 toyCol(float i){ return mix(vec3(1.0), hue(fract(uMood.y + i * 0.381)), 0.78); }
float disc(vec2 p, vec2 c, float r, float s){ return smoothstep(r + s, r - s, length(p - c)); }
vec3 ball(vec3 bg, vec2 p, vec2 c, float r, float s, vec3 k){
  float a = disc(p, c, r, s); vec2 q = (p - c) / r;
  float l = clamp(0.62 + 0.45 * q.y - 0.18 * q.x, 0.0, 1.3);
  vec3 b = k * l + 0.30 * smoothstep(0.55, 0.0, length(q - vec2(-0.35, 0.45)));
  return mix(bg, b, a);
}
void main(){
  vec2 p = vP; float fl = -uHalf.y * 0.62;
  float y = (p.y + uHalf.y) / (2.0 * uHalf.y);
  vec3 col = mix(uLow, uTop, smoothstep(0.15, 1.0, y));
  // lueur derrière la scène
  col += uMood.z * vec3(1.0, 0.80, 0.92) * exp(-dot(p - vec2(0.0, fl + 0.35), p - vec2(0.0, fl + 0.35)) * 0.9);
  // l'arc-en-ciel
  vec2 rc = vec2(uHalf.x * 0.95 + 0.25, fl - 0.15); float rr = length(p - rc);
  float R0 = max(uHalf.x * 1.25, uHalf.y * 0.92) + 0.15; float t = (R0 - rr) / 0.62;
  float band = smoothstep(-0.05, 0.05, t) * smoothstep(1.05, 0.95, t);
  float st = clamp(t, 0.0, 0.999) * 6.0; float si = floor(st); float sf = smoothstep(0.80, 1.0, fract(st));
  vec3 bow = mix(hue(si * 0.145), hue((si + 1.0) * 0.145), sf);
  bow = mix(vec3(1.0), bow, 0.74) * (0.88 + 0.20 * smoothstep(1.0, 0.0, abs(fract(st) - 0.35)));
  col = mix(col, bow, band * uMood.x * smoothstep(fl - 0.1, fl + 0.9, p.y));
  // le sol brillant et ce qu'il reflète
  float floorA = smoothstep(fl + 0.05, fl - 0.05, p.y);
  vec3 g = uFloor * (0.90 + 0.25 * smoothstep(-uHalf.y, fl, p.y));
  vec2 m = vec2(p.x, 2.0 * fl - p.y); float mr = length(m - rc); float mt = (R0 - mr) / 0.62;
  g += (mix(vec3(1.0), hue(clamp(mt, 0.0, 1.0) * 0.86), 0.7) - 0.3) * smoothstep(-0.15, 0.15, mt) * smoothstep(1.15, 0.85, mt) * 0.22 * uMood.x;
  g += vec3(1.0, 0.85, 0.95) * 0.35 * exp(-p.x * p.x * 1.2 - (fl - p.y) * (fl - p.y) * 5.0);
  col = mix(col, g, floorA);
  // jouets flous au fond, puis très flous devant
  for (int i = 0; i < 9; i++) {
    float f = float(i); float a = fract(f * 0.618 + uMood.w); float b = fract(f * 0.7548 + uMood.w * 1.7);
    float side = mod(f, 2.0) < 0.5 ? -1.0 : 1.0; float r = 0.13 + 0.17 * b;
    vec2 c = vec2(side * uHalf.x * (0.62 + 0.42 * a), fl + r * 0.75 + (i > 5 ? 0.5 + a * uHalf.y : 0.0));
    if (i > 5) r *= 0.42;
    col = ball(col, p, c, r, 0.035 + 0.02 * b, toyCol(f));
    if (i <= 5) { vec2 rc2 = vec2(c.x, 2.0 * fl - c.y - r * 0.4); col += toyCol(f) * 0.10 * disc(p, rc2, r * 0.9, 0.12); }
  }
  col = ball(col, p, vec2(-uHalf.x * 1.02, -uHalf.y * 0.98), 0.40, 0.09, toyCol(9.0) * 0.9);
  col = ball(col, p, vec2(uHalf.x * 1.05, -uHalf.y * 1.00), 0.36, 0.09, toyCol(10.0) * 0.9);
  // points de lumière
  for (int i = 0; i < 16; i++) {
    float f = float(i); vec2 c = vec2((fract(f * 0.618 + 0.13) * 2.0 - 1.0) * uHalf.x, (fract(f * 0.4142 + 0.31) * 1.5 - 0.5) * uHalf.y);
    col += toyCol(f + 3.0) * 0.16 * disc(p, c, 0.018 + 0.03 * fract(f * 0.27), 0.012);
  }
  float v = length(p / uHalf); col *= 1.05 - 0.28 * v * v;
  float n = fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453);
  gl_FragColor = vec4(col + (n - 0.5) / 160.0, 1.0);
}
"""

    const val COPY_FS = """
precision mediump float;
varying vec2 vP; uniform sampler2D uTex; uniform vec4 uFx;   // assombri, éclair blanc, opacité
void main(){ vec3 c = texture2D(uTex, vP).rgb; c = c * (1.0 - uFx.x) + uFx.y * vec3(1.0, 0.95, 0.85); gl_FragColor = vec4(c, 1.0) * uFx.z; }
"""

    /**
     * vP : coordonnées en cases (0,0 en haut à gauche du plateau). uCells : une case par texel, bordée d'une case vide ;
     * r = case ouverte, g = miel, b = lumière.
     */
    const val TRAY_FS = """
precision highp float;
varying vec2 vP;
uniform sampler2D uCells; uniform vec4 uInfo;   // 1/taille de la texture, temps, opacité, taille d'un pixel en cases
uniform vec3 uGlass; uniform vec3 uShine;
vec4 cellAt(vec2 p){ return texture2D(uCells, (floor(p) + 1.5) * uInfo.x); }
vec4 blurAt(vec2 p){ return texture2D(uCells, (p + 1.0) * uInfo.x); }
float honey(vec2 p){
  p += 0.050 * vec2(sin(p.y * 5.3 + uInfo.y * 0.7), sin(p.x * 4.7 + uInfo.y * 0.6));
  return blurAt(p).g;
}
void main(){
  vec2 p = vP; float px = uInfo.w * 1.5;
  float m = blurAt(p).r;
  float body = smoothstep(0.17, 0.17 + px * 1.2, m);
  if (body <= 0.0) { float sh = smoothstep(0.0, 0.17, blurAt(p - vec2(0.0, 0.14)).r) * 0.34; gl_FragColor = vec4(0.0, 0.0, 0.0, sh * uInfo.z); return; }
  float up = blurAt(p - vec2(0.03, 0.08)).r; float edge = smoothstep(0.36, 0.17, m);
  vec3 col = uGlass * 0.72; float a = 0.80;
  // liseré de verre : clair en haut, coloré en bas
  float lit = clamp((m - up) * 7.0 + 0.45, 0.0, 1.0);
  col = mix(col, uGlass * 1.15 + uShine * (0.15 + 0.75 * lit), edge); a = mix(a, 0.94, edge);
  vec4 c = cellAt(p);
  if (c.r > 0.5) {
    vec2 q = fract(p) - 0.5; vec2 d = abs(q) - 0.265; float s = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0) - 0.205;
    float in_ = smoothstep(px, -px, s);
    float chk = mod(floor(p.x) + floor(p.y), 2.0);
    vec3 pit = uGlass * (0.40 + 0.10 * chk) * (1.0 + 0.30 * q.y);
    pit *= 0.66 + 0.34 * smoothstep(0.0, -0.17, s + 0.10 * q.y);                      // ombre du bord
    pit += uShine * 0.16 * smoothstep(-0.05, 0.0, s) * smoothstep(0.1, 0.5, q.y);     // arête du bas
    pit += (uShine * 0.55 + 0.45) * c.b * (0.45 + 0.55 * smoothstep(-0.35, 0.0, s));
    col = mix(col, pit, in_); a = mix(a, 0.90, in_);
  }
  // le miel : une nappe dorée qui se rejoint d'une case à l'autre
  float h = honey(p);
  if (h > 0.10) {
    float e = 0.045; float hx = honey(p + vec2(e, 0.0)) - h; float hy = honey(p + vec2(0.0, e)) - h;
    float k = smoothstep(0.24, 0.24 + px * 1.6, h);
    float bulge = smoothstep(0.24, 0.46, h);
    vec3 N = normalize(vec3(-hx * 9.0, hy * 9.0, 0.35 + bulge));
    vec3 hc = mix(vec3(0.96, 0.52, 0.05), vec3(0.74, 0.30, 0.01), smoothstep(0.3, 0.95, h));
    float l = dot(N, vec3(-0.40, 0.70, 0.59));
    hc *= 0.72 + 0.42 * l; hc += vec3(1.0, 0.70, 0.22) * 0.38 * (1.0 - bulge);
    hc += smoothstep(0.90, 0.97, dot(N, vec3(-0.42, 0.62, 0.66))) * vec3(1.0, 0.95, 0.8) * 0.9;
    if (c.r > 0.5) { vec2 q = abs(fract(p) - 0.5); float g = max(q.x, q.y); hc *= 0.86 + 0.16 * smoothstep(0.49, 0.40, g); }   // on devine les cases dessous
    col = mix(col, hc, k); a = mix(a, 1.0, k);
  }
  a *= body * uInfo.z;
  gl_FragColor = vec4(col * a, a);
}
"""

    const val FX_VS = """
attribute vec2 aPos; attribute vec2 aUv; attribute vec4 aCol; attribute vec2 aKind;
uniform vec4 uView; varying vec2 vU; varying vec4 vC; varying vec2 vK;
void main(){ vU = aUv; vC = aCol; vK = aKind; gl_Position = vec4(aPos.x * uView.x - 1.0, 1.0 - aPos.y * uView.y, 0.0, 1.0); }
"""

    /** Sorties en alpha pré-multiplié ; les lumières n'ajoutent que de la couleur (alpha 0). */
    const val FX_FS = """
precision mediump float;
varying vec2 vU; varying vec4 vC; varying vec2 vK;
uniform sampler2D uDigits;
float star(vec2 p, float n, float r0, float r1){
  float an = 3.14159 / n; float a = atan(p.x, p.y); a = mod(a + an, 2.0 * an) - an;
  float r = length(p); vec2 q = vec2(sin(abs(a)), cos(a)) * r;
  vec2 A = vec2(0.0, r0); vec2 B = r1 * vec2(sin(an), cos(an)); vec2 e = B - A; vec2 w = q - A;
  float s = (e.x * w.y - e.y * w.x) / length(e);
  return s;
}
void main(){
  float k = vK.x; vec2 u = vU; float r = length(u); vec4 o = vec4(0.0);
  if (k < 0.5) { float a = smoothstep(1.0, vK.y, r); o = vec4(vC.rgb, 1.0) * a * vC.a; }                                    // tache douce
  else if (k < 1.5) { float a = max(0.0, 1.0 - r); a *= a; o = vec4(vC.rgb * a * vC.a, 0.0); }                             // lueur
  else if (k < 2.5) { vec2 q = abs(u); float a = exp(-r * 5.0) * 0.8 + 0.045 / (q.x * 9.0 + q.y * q.y * 26.0 + 0.05) + 0.045 / (q.y * 9.0 + q.x * q.x * 26.0 + 0.05);
    a *= smoothstep(1.0, 0.45, r); o = vec4(vC.rgb * min(a, 1.4) * vC.a, 0.0); }                                            // scintillement
  else if (k < 3.5) { float w = vK.y; float a = smoothstep(w, 0.0, abs(r - (1.0 - w))); o = vec4(vC.rgb * a * vC.a, 0.0); } // onde
  else if (k < 4.5) {                                                                                                      // éclat de gelée
    float sh = vK.y; float d;
    if (sh < 0.5) { vec2 q = vec2(abs(u.x) - 0.36, u.y + 0.21); if (q.x + 1.732 * q.y > 0.0) q = vec2(q.x - 1.732 * q.y, -1.732 * q.x - q.y) * 0.5; q.x -= clamp(q.x, -0.72, 0.0); d = -length(q) * sign(q.y) - 0.34; }
    else if (sh < 1.5) { vec2 q = u; q.x -= clamp(q.x, -0.42, 0.42); d = length(q) - 0.40; }
    else if (sh < 2.5) d = r - 0.80;
    else { vec2 q = u; q.x -= clamp(q.x, -0.72, 0.72); d = length(q) - 0.17; }
    float a = smoothstep(0.03, -0.03, d); float t = clamp(-d * 2.6, 0.0, 1.0);
    vec3 N = normalize(vec3(u * (1.15 - t), 0.35 + t));
    vec3 c = vC.rgb; float l = dot(N, vec3(-0.40, -0.70, 0.59));
    vec3 j = mix(c * 1.1 + 0.18, c * c, t * 0.65) * (0.75 + 0.45 * l) + c * 0.35 * smoothstep(0.1, 0.8, u.y);
    j += smoothstep(0.88, 0.96, dot(N, vec3(-0.45, -0.62, 0.64)));
    o = vec4(j, 1.0) * a * vC.a; }
  else if (k < 5.5) { float d = max(abs(u.x), abs(u.y)); float a = smoothstep(1.0, 0.9, d); o = vec4(vC.rgb, 1.0) * a * vC.a; } // confetti
  else if (k < 6.5) { float a = (1.0 - abs(u.y)); a = a * a * a * smoothstep(1.0, 0.75, abs(u.x)); float w = smoothstep(0.75, 1.0, 1.0 - abs(u.y)) * smoothstep(1.0, 0.9, abs(u.x));
    o = vec4((vC.rgb * a + w * 0.8) * vC.a, 0.0); }                                                                         // rayon
  else if (k < 7.5) { float d = star(vec2(u.x, -u.y), 5.0, 0.72, 0.40) - 0.20; float a = smoothstep(0.03, -0.03, d); float t = clamp(-d * 3.2, 0.0, 1.0);
    vec3 c = vC.rgb * (0.86 + 0.28 * t - 0.25 * u.y) + 0.35 * smoothstep(0.5, 0.0, length(u - vec2(-0.22, -0.30))); o = vec4(c, 1.0) * a * vC.a; }    // étoile
  else { vec4 g = texture2D(uDigits, u); o = vec4(vC.rgb, 1.0) * g.a * vC.a; }                                              // chiffre
  gl_FragColor = o;
}
"""
}
