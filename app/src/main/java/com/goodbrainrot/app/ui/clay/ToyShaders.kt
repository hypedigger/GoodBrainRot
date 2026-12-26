package com.goodbrainrot.app.ui.clay

/**
 * Les programmes des scènes de jouets (OpenGL ES 2.0) : même matière brillante et mêmes lumières de studio que la
 * mascotte, plus deux petites lampes chaudes, l'ombre des coins d'une pièce, et quelques motifs (parquet, papier peint).
 */
internal object ToyShaders {
    const val VERT = """
precision highp float;
attribute vec3 aP; attribute vec3 aN; attribute vec2 aX;
uniform mat4 uVP; uniform mat4 uM; uniform vec3 uInv;   // uInv : 1 / echelle au carre, pour des normales justes
uniform vec4 uPal[8];
varying vec3 vL; varying vec3 vN; varying vec3 vW; varying vec4 vC; varying float vA; varying float vM;
void main() {
  vec4 w = uM * vec4(aP, 1.0);
  vL = aP; vA = aX.x; vW = w.xyz; vN = (uM * vec4(aN * uInv, 0.0)).xyz;
  float code = floor(aX.y + 0.5); float mixed = floor(code / 64.0); code -= mixed * 64.0; float second = floor(code / 8.0);
  float first = code - second * 8.0;
  vC = mix(uPal[int(first + 0.5)], uPal[int(second + 0.5)], mixed / 32.0);
  vM = first < 0.5 ? (second < 0.5 ? 1.0 : 1.0 - mixed / 32.0) : (second < 0.5 ? mixed / 32.0 : 0.0);
  gl_Position = uVP * w;
}
"""

    private const val LIGHT = """
float softbox(vec3 r, vec3 d, vec3 u, vec3 s, vec2 size, float blur) {
  float k = dot(r, d); if (k <= 0.05) return 0.0;
  vec2 q = abs(vec2(dot(r, s), dot(r, u)) / k) - size;
  return (1.0 - smoothstep(-blur, blur, q.x)) * (1.0 - smoothstep(-blur, blur, q.y));
}
"""

    const val FRAG = """
precision highp float;
varying vec3 vL; varying vec3 vN; varying vec3 vW; varying vec4 vC; varying float vA; varying float vM;
uniform vec3 uEye; uniform float uAlpha;
uniform vec4 uTint;                // lumiere de l'endroit : teinte, force
uniform vec4 uPat; uniform vec4 uPatC;    // motif de la matiere 0 : genre, pas, axe ; couleur, force
uniform vec4 uLampA; uniform vec4 uLampB; // lampes : place, portee
uniform vec4 uLampC;               // leur couleur, leur force
uniform vec4 uRoom; uniform vec4 uRoomH;  // piece : centre ; demi-cotes, force de l'ombre des coins
uniform vec4 uHot;                 // couleur ajoutee (objet touche), force
$LIGHT
float edge(float d, float w) { return smoothstep(-w, w, d); }

vec3 pattern(vec3 c) {
  vec2 q = uPat.z < 0.5 ? vL.xz : (uPat.z < 1.5 ? vL.xy : vL.zy);
  q /= uPat.y; float w = 0.012 / uPat.y; float a = 0.0;
  if (uPat.x < 1.5) {              // lames de parquet, decalees d'une rangee a l'autre
    float row = floor(q.y); float n0 = 0.22 / (1.0 + uPat.w); float x = q.x * n0 + fract(row * 0.37); float col = floor(x);
    float n = fract(sin(row * 12.9 + col * 78.2) * 437.5);
    float f = min(fract(q.y), 1.0 - fract(q.y)); float g = min(fract(x), 1.0 - fract(x)) / n0;
    a = (1.0 - smoothstep(0.0, w * 2.5, min(f, g))) * 0.9 + (n - 0.5) * 0.45 + 0.10 * sin(q.x * 3.0 + n * 40.0 + 2.0 * sin(q.y * 6.28));
  } else if (uPat.x < 2.5) {       // rayures
    a = edge(abs(fract(q.x) - 0.5) - 0.25, w);
  } else if (uPat.x < 3.5) {       // pois, en quinconce
    vec2 g = vec2(q.x, q.y); float r = floor(g.y); g.x += 0.5 * mod(r, 2.0); a = 1.0 - edge(length(fract(g) - 0.5) - 0.20, w);
  } else if (uPat.x < 4.5) {       // carreaux
    vec2 f = min(fract(q), 1.0 - fract(q)); a = 1.0 - smoothstep(0.0, w * 3.0, min(f.x, f.y));
  } else if (uPat.x < 5.5) {       // damier
    vec2 f = fract(q * 0.5) - 0.5; a = edge(f.x * f.y * 4.0, w * 1.5);
  } else if (uPat.x < 6.5) {       // etoiles
    vec2 g = q; float r = floor(g.y); g.x += 0.5 * mod(r, 2.0); g = fract(g) - 0.5; float t = atan(g.x, g.y); float k = abs(fract(t / 1.2566 + 0.5) - 0.5) * 2.0;
    a = 1.0 - edge(length(g) - mix(0.23, 0.10, 1.0 - k), w);
  } else if (uPat.x > 7.5) {       // terre en coupe : des couches, des cailloux
    float wob = 0.10 * sin(vL.x * 0.9) + 0.05 * sin(vL.x * 2.3 + 1.0); float y = vL.y + wob;
    c = mix(c, c * vec3(0.78, 0.74, 0.74), smoothstep(-1.55, -1.65, y)); c = mix(c, c * vec3(0.80, 0.80, 0.86), smoothstep(-3.35, -3.5, y)); c *= 1.0 - 0.30 * smoothstep(-4.0, -9.0, y);
    vec2 g = vL.xy * vec2(1.25, 1.55); g.x += 0.5 * mod(floor(g.y), 2.0); vec2 id = floor(g); float n = fract(sin(dot(id, vec2(12.9, 78.2))) * 437.5); float m = fract(n * 57.3);
    vec2 k = (fract(g) - vec2(0.3 + 0.4 * n, 0.3 + 0.4 * m)) * vec2(1.0, 1.35); float s = 0.06 + 0.13 * fract(n * 91.7); float d = length(k) - s;
    float st = (1.0 - smoothstep(-0.018, 0.018, d)) * step(0.45, m); return mix(c * (1.0 - 0.16 * (1.0 - smoothstep(0.0, 0.10, d)) * step(0.45, m)), uPatC.rgb * (0.92 + 0.45 * (k.y - k.x * 0.4) / s * 0.30), st * uPatC.a);
  } else {                         // nuages et collines : papier peint du jardin
    float h = 0.35 + 0.10 * sin(q.x * 2.1) + 0.05 * sin(q.x * 5.3 + 1.0); a = 1.0 - edge(q.y - h, w);
  }
  return mix(c, uPatC.rgb, a * uPatC.a);
}

void main() {
  vec3 N = normalize(vN); vec3 V = normalize(uEye - vW);
  if (dot(N, V) < 0.0 && uAlpha < 0.99) N = -N;
  vec3 alb = vC.rgb; float gloss = vC.a; float glow = 0.0;
  if (gloss > 3.9) { glow = clamp(gloss - 4.0, 0.0, 1.0); gloss = 0.6; }
  if (uPat.x > 0.5 && vM > 0.01) alb = mix(alb, pattern(alb), vM);
  vec3 deep = alb * alb * vec3(0.86, 0.74, 0.80);
  float occ = vA; float room = 1.0;
  if (uRoomH.w > 0.001) {
    vec3 e = uRoomH.xyz - abs(vW - uRoom.xyz);            // distance aux six parois
    vec3 m = step(abs(N), vec3(0.75));                    // (une paroi ne s'assombrit pas elle-meme)
    vec3 k = exp(-max(e, 0.0) / 0.42) * m;
    float back = exp(-max(vW.z - (uRoom.z - uRoomH.z), 0.0) / 0.55) * m.z;
    room = 1.0 - uRoomH.w * clamp(0.42 * k.x + 0.40 * k.y + 0.40 * back, 0.0, 0.9);
  }
  vec3 L = normalize(vec3(0.42, 0.80, 0.62));
  float nv = clamp(dot(N, V), 0.0, 1.0);
  float dif = clamp((dot(N, L) + 0.42) / 1.42, 0.0, 1.0); dif *= dif * 0.35 + 0.65;
  float up = N.y * 0.5 + 0.5;
  float ao = mix(0.62, 1.0, occ) * room;
  vec3 amb = mix(vec3(0.70, 0.60, 0.68), vec3(0.70, 0.67, 0.74), up);
  vec3 lit = amb * ao + vec3(0.45, 0.41, 0.38) * dif * mix(0.70, 1.0, ao);
  vec3 col = alb * lit;
  col = mix(col, deep * (0.62 + 0.42 * up), (1.0 - dif) * 0.20);
  for (int i = 0; i < 2; i++) {
    vec4 l = i == 0 ? uLampA : uLampB; if (l.w <= 0.0) continue;
    vec3 d = l.xyz - vW; float q = length(d); float k = clamp(1.0 - q / l.w, 0.0, 1.0); k *= k * (0.30 + 0.70 * clamp(dot(N, d / q) * 0.8 + 0.2, 0.0, 1.0));
    col += alb * uLampC.rgb * uLampC.a * k * mix(0.55, 1.0, occ);
  }
  vec3 r = reflect(-V, N);
  float s1 = softbox(r, normalize(vec3(0.36, 0.78, 0.55)), normalize(vec3(-0.2, 0.55, -0.8)), normalize(vec3(0.86, 0.0, -0.52)), vec2(0.40, 0.30), 0.17);
  float s1b = softbox(r, normalize(vec3(0.36, 0.78, 0.55)), normalize(vec3(-0.2, 0.55, -0.8)), normalize(vec3(0.86, 0.0, -0.52)), vec2(0.55, 0.45), 0.55);
  float s2 = softbox(r, normalize(vec3(-0.80, 0.45, 0.35)), vec3(0.0, 1.0, 0.0), normalize(vec3(0.40, 0.0, 0.92)), vec2(0.16, 0.55), 0.20);
  float fr = pow(1.0 - nv, 3.0); float cr = smoothstep(0.15, 0.75, occ) * room;
  col += gloss * cr * (vec3(1.0, 0.97, 0.96) * (0.34 * s1 + 0.13 * s1b) + vec3(0.80, 0.78, 1.0) * 0.16 * s2);
  col += gloss * fr * cr * mix(vec3(0.42, 0.26, 0.36), vec3(0.95, 0.84, 0.90), up) * 0.34;
  col += vec3(0.10, 0.03, 0.08) * clamp(-N.y, 0.0, 1.0) * 0.4;
  col = mix(col, alb * (1.05 + 0.25 * nv), glow);
  col *= mix(vec3(1.0), uTint.rgb, uTint.w * (1.0 - glow));
  col += uHot.rgb * uHot.w * (0.35 + 0.65 * fr);
  gl_FragColor = vec4(min(col, vec3(1.0)) * uAlpha, uAlpha);
}
"""

    /** Ombre ou flaque de lumière posée sur une surface : un rectangle arrondi aux bords fondus. */
    const val DECAL_VERT = """
precision highp float;
attribute vec3 aP; uniform mat4 uVP; uniform mat4 uM; uniform vec4 uSize; varying vec2 vQ;
void main() { vQ = aP.xz * (uSize.xy + uSize.zz); gl_Position = uVP * (uM * vec4(vQ.x, 0.0, vQ.y, 1.0)); }
"""
    const val DECAL_FRAG = """
precision highp float;
varying vec2 vQ; uniform vec4 uSize; uniform vec4 uShade; uniform float uAdd;   // uSize : demi-cotes, flou, arrondi
void main() {
  vec2 q = abs(vQ) - uSize.xy + uSize.w; float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - uSize.w;
  float a = 1.0 - smoothstep(-uSize.z, uSize.z, d); a *= uShade.a;
  gl_FragColor = vec4(uShade.rgb * a, a * (1.0 - uAdd));
}
"""

    /** Le fond du studio : un mur et un sol fondus l'un dans l'autre, une lumière douce au milieu. */
    const val BACK_VERT = """
precision highp float;
attribute vec3 aP; varying vec2 vQ;
void main() { vQ = aP.xz; gl_Position = vec4(aP.x, aP.z, 0.999, 1.0); }
"""
    const val BACK_FRAG = """
precision highp float;
varying vec2 vQ; uniform vec4 uTop; uniform vec4 uMid; uniform vec4 uLow; uniform vec4 uFront; uniform vec4 uHalo;
void main() {                      // uTop.w : hauteur de l'horizon ; uMid.w : largeur du fondu ; uHalo : place, taille, force
  float y = vQ.y - uTop.w;
  vec3 wall = mix(uMid.rgb, uTop.rgb, smoothstep(0.0, 1.5, y)); vec3 low = mix(uLow.rgb, uFront.rgb, smoothstep(0.0, -1.1, y));
  vec3 c = mix(low, wall, smoothstep(-uMid.w, uMid.w, y));
  float h = length((vQ - uHalo.xy) * vec2(uLow.w, 1.0)) / uHalo.z; c += c * uHalo.w * exp(-h * h);
  c *= 1.0 - 0.20 * smoothstep(0.7, 1.7, length(vQ));
  c += (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 160.0;    // (pas de bandes dans les degrades)
  gl_FragColor = vec4(c, 1.0);
}
"""

    /** Petites images toujours face à l'enfant : flammes, lueurs, confettis, fumée, étoiles, cœurs, notes. */
    const val SPRITE_VERT = """
precision highp float;
attribute vec3 aP; attribute vec3 aN; attribute vec2 aX; attribute vec4 aC; uniform mat4 uVP;
varying vec3 vQ; varying vec2 vX; varying vec4 vC;
void main() { vQ = aN; vX = aX; vC = aC; gl_Position = uVP * vec4(aP, 1.0); }
"""
    const val SPRITE_FRAG = """
precision highp float;
varying vec3 vQ; varying vec2 vX; varying vec4 vC;
void main() {
  vec2 q = vQ.xy; float k = vQ.z; vec3 c = vC.rgb; float a = 0.0; float add = 0.0; float d = length(q);
  if (k < 0.5) { a = clamp(1.0 - d, 0.0, 1.0); a *= a; add = 1.0; }                     // lueur
  else if (k < 1.5) {                                                                      // flamme : vX.x le temps, vX.y la vigueur
    float y = q.y * 0.5 + 0.5; float sway = (0.10 * sin(vX.x * 9.0 + y * 5.0) + 0.05 * sin(vX.x * 23.0 + y * 9.0)) * y;
    float x = q.x - sway; float w = 0.62 * pow(max(y, 0.0), 0.42) * pow(max(1.0 - y, 0.0), 0.72) * 1.55;
    float e = abs(x) - w; a = 1.0 - smoothstep(-0.10, 0.04, e);
    float core = 1.0 - smoothstep(-0.30, -0.02, abs(x) - w * 0.62 + 0.55 * max(y - 0.42, 0.0));
    c = mix(vec3(1.0, 0.45, 0.08), vec3(1.0, 0.80, 0.25), smoothstep(-0.02, -0.30, e)); c = mix(c, vec3(1.0, 0.98, 0.82), core);
    c = mix(c, vec3(0.35, 0.55, 1.0), (1.0 - smoothstep(0.02, 0.17, y)) * 0.75); a *= 0.96 * smoothstep(0.0, 0.04, y); add = 0.35;
  }
  else if (k < 2.5) { a = 1.0; c *= vX.x; }                                               // confetti : vX.x son eclairage
  else if (k < 3.5) { a = clamp(1.0 - d, 0.0, 1.0); a = a * a * (0.7 + 0.3 * sin(q.x * 5.0 + vX.x) * sin(q.y * 4.0 - vX.x)); }   // fumee
  else if (k < 4.5) { a = (1.0 - smoothstep(0.80, 1.0, d)) * (0.65 + 0.35 * smoothstep(0.3, 0.95, d)); }                          // rond de lumiere flou
  else if (k < 5.5) { float s = max(0.0, 1.0 - d); a = min(1.0, s * s * 0.5 + 0.10 * s / (0.05 + 6.0 * abs(q.x * q.y))) ; add = 1.0; }   // eclat
  else if (k < 6.5) { vec2 h = vec2(abs(q.x), q.y * 1.05 + 0.18) * 1.18; h.y -= 0.62 * sqrt(h.x) * 0.95; a = 1.0 - smoothstep(0.62, 0.70, length(h)); c += 0.25 * (1.0 - smoothstep(0.0, 0.3, length(q - vec2(-0.32, 0.32)))); }   // coeur
  else {                                                                                   // note de musique
    vec2 b = q - vec2(-0.25, -0.55); b = vec2(b.x * 0.94 + b.y * 0.34, b.y * 0.94 - b.x * 0.34); float n = length(b / vec2(0.36, 0.26)) - 1.0;
    float s = max(abs(q.x - 0.06) - 0.055, abs(q.y - 0.10) - 0.65); vec2 f = q - vec2(0.06, 0.75); float t = clamp(f.x / 0.5, 0.0, 1.0); float g = max(max(-f.x, f.x - 0.5), abs(f.y + 0.55 * t * t + 0.14) - 0.16 * (1.0 - 0.6 * t));
    a = 1.0 - smoothstep(0.0, 0.06, min(min(n * 0.3, s), g)); }
  a *= vC.a; gl_FragColor = vec4(c * a, a * (1.0 - add));
}
"""

    /** Une vitre ou de l'eau. uPane : genre (0 surface de l'eau, 1 eau en coupe, 2 lumières au fond, 3 vitre, 4 lueur sous l'eau), temps, force, niveau. */
    const val PANE_VERT = """
precision highp float;
attribute vec3 aP; uniform mat4 uVP; uniform mat4 uM; varying vec3 vW; varying vec2 vQ;
void main() { vec4 w = uM * vec4(aP, 1.0); vW = w.xyz; vQ = aP.xz; gl_Position = uVP * w; }
"""
    const val PANE_FRAG = """
precision highp float;
varying vec3 vW; varying vec2 vQ;
uniform vec4 uPane; uniform vec4 uShade; uniform vec4 uDeep;   // couleurs ; uShade.a : lumiere du jour, uDeep.a : fond du bassin
uniform vec4 uDrop; uniform vec3 uEye;                         // le dernier plouf : x, z, age, force
float ring(vec2 p) { if (uDrop.w <= 0.0) return 0.0; float d = length(p - uDrop.xy) - uDrop.z * 1.15; return uDrop.w * exp(-uDrop.z * 1.5) * sin(d * 11.0) * exp(-d * d * 3.0); }
float net(vec2 p, float t) {       // le filet de lumiere que fait l'eau
  vec2 q = p + 0.34 * sin(p.yx * 1.9 + t * vec2(0.8, 1.0)); q += 0.16 * sin(q.yx * 4.1 - t * vec2(1.1, 0.7));
  float a = abs(sin(q.x * 2.3 + 0.4 * t) + sin(q.y * 2.6 - 0.3 * t) + sin((q.x + q.y) * 1.7 + 0.5 * t)) * 0.45; return pow(clamp(1.0 - a, 0.0, 1.0), 4.0);
}
void main() {
  float k = uPane.x; float t = uPane.y; vec3 c = uShade.rgb; float a = 0.0; float add = 0.0;
  if (k < 0.5) {
    vec2 p = vW.xz * vec2(1.0, 1.7); float w = sin(p.x * 3.1 + t * 1.3 + 1.6 * sin(p.y * 2.0 + t * 0.6)) + sin(p.y * 6.0 - t * 1.7 + 1.2 * sin(p.x * 1.7 - t * 0.5)) + 5.0 * ring(vW.xz);
    float g = smoothstep(1.15, 1.85, w); c = mix(uDeep.rgb, uShade.rgb, 0.62 + 0.16 * w * 0.5); c += vec3(0.34) * g * uShade.a; a = uPane.z;
  } else if (k < 1.5) {
    float h = 0.016 * sin(vW.x * 3.3 + t * 1.6) + 0.011 * sin(vW.x * 6.1 - t * 2.2) + 0.10 * ring(vec2(vW.x, uDrop.y + 0.25)); float d = uPane.w + h - vW.y; float e = clamp(d / (uPane.w - uDeep.a), 0.0, 1.0);
    float ray = 0.5 + 0.5 * sin(vW.x * 2.6 + vW.y * 1.1 + 0.8 * sin(t * 0.35)) * sin(vW.x * 1.1 - 0.5 * t * 0.4); c = mix(uShade.rgb, uDeep.rgb, smoothstep(0.0, 1.0, e)) + 0.10 * ray * (1.0 - e) * uShade.a;
    a = uPane.z * mix(0.72, 1.25, e); float rim = 1.0 - smoothstep(0.012, 0.045, d); c = mix(c, vec3(1.0) * mix(0.62, 1.0, uShade.a), rim * 0.75); a = mix(a, 0.80, rim); a *= smoothstep(0.0, 0.010, d);
  } else if (k < 2.5) { float n = net(abs(vW.z - uDeep.a) < 0.02 ? vW.xy * vec2(1.5, 1.5) : vW.xz * vec2(1.5, 2.2), t); a = n * uPane.z * smoothstep(0.0, 0.10, uPane.w - vW.y); add = 1.0; }
  else if (k < 3.5) {              // deux reflets en biais, qui glissent quand on se deplace
    float s = vW.x * 0.8 + vW.y * 0.55 - uEye.x * 0.35; float f = fract(s * 0.42); float b = smoothstep(0.10, 0.18, f) * (1.0 - smoothstep(0.34, 0.42, f)) + 0.6 * smoothstep(0.50, 0.53, f) * (1.0 - smoothstep(0.57, 0.60, f));
    a = uPane.z * (0.30 + b * (0.55 + 0.45 * vQ.y)) + 0.10 * uPane.z * smoothstep(0.6, 1.0, max(abs(vQ.x), abs(vQ.y)));
  } else { vec2 q = abs(vQ); a = uPane.z * (1.0 - smoothstep(0.0, 1.0, length(q))); add = 1.0; }
  gl_FragColor = vec4(min(c, vec3(1.0)) * a, a * (1.0 - add));
}
"""
}
