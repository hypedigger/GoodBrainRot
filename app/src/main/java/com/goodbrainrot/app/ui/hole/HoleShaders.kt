package com.goodbrainrot.app.ui.hole

import com.goodbrainrot.app.ui.ball.BallShaders

// ===========================================================================
// « Le trou gourmand » — matières : la lumière, le ciel et le flou de Roulacolle, mais tout est mat et porte un grain (pâte,
// bois peint, terre). Le trou est percé dans le sol au point près : le sol n'y est pas dessiné, on voit la paroi du dessous,
// ses couches de terre, et ce qui tombe, éclairé par le soleil tant que son rayon passe par l'ouverture.
// ===========================================================================
internal object HoleShaders {
    private fun top(soft: Boolean) = BallShaders.HEAD + (if (soft) "#define SOFT\n" else "") + BallShaders.LIGHT + PIT
    /** uHole : centre (x, z), rayon, 1 / rayon. Rend la part de soleil et la part de ciel qui arrivent sous le sol. */
    private const val PIT = """
uniform vec4 uHole; uniform vec4 uRiv[3];
// le trou où est tombé ce point : celui de l'enfant, ou un rival
vec4 well(vec3 p) { vec4 h = uHole; for (int i = 0; i < 3; i++) { vec2 e = p.xz - uRiv[i].xy; if (dot(e, e) < uRiv[i].z * uRiv[i].z * 1.2) h = uRiv[i]; } return h; }
vec2 pit(vec3 p) {
  if (p.y >= 0.0) return vec2(1.0);
  vec4 h = well(p); float d = -p.y * h.w; vec2 e = p.xz - uSun.xz / uSun.y * p.y - h.xy;
  return vec2(1.0 - smoothstep(0.84, 1.04, length(e) * h.w), exp(-d * 1.15));
}
"""
    fun objVs() = BallShaders.HEAD + """
layout(location=0) in vec3 aPos; layout(location=1) in vec4 aNrm; layout(location=2) in vec4 aCol; layout(location=3) in vec4 aMat;
layout(location=4) in vec4 iPos; layout(location=5) in vec4 iRot; layout(location=6) in vec4 iTint; layout(location=7) in vec3 iFx;
""" + BallShaders.TURN + """
uniform mat4 uVP; uniform mat4 uSh; uniform float uBias;
out vec3 vP; out vec3 vN; out vec4 vC; out vec4 vM; out vec4 vS; out vec3 vL; out vec3 vK; out float vA;
void main() {
  vec3 l = aPos * iPos.w; l.y *= 1.0 + iFx.x; l.xz *= 1.0 - iFx.x * 0.45;
  vec3 p = turn(iRot, l) + iPos.xyz; vec3 n = turn(iRot, aNrm.xyz);
  vP = p; vN = n; vL = aPos; vK = aNrm.xyz;
  vec3 c = aCol.rgb * mix(vec3(1.0), iTint.rgb, aMat.x);
  vC = vec4(c * c, aCol.a); vM = vec4(aNrm.w, aMat.z, aMat.y, iFx.y);
  vS = uSh * vec4(p + n * uBias, 1.0);
  // iFx.z : 0, dessiné comme les autres ; -1, à part (ici, seule son ombre compte) ; au-dessus, son opacité
  vA = iFx.z; gl_Position = iFx.z < 0.0 ? vec4(2.0, 2.0, 2.0, 1.0) : uVP * vec4(p, 1.0);
}
"""
    /** [see] : variante des grands objets qui cachent le trou, vraiment transparents. uPass 0 : profondeur et netteté ; 1 : couleur, o.a = opacité. */
    fun objFs(soft: Boolean, see: Boolean) = top(soft) + """
in vec3 vP; in vec3 vN; in vec4 vC; in vec4 vM; in vec4 vS; in vec3 vL; in vec3 vK; out vec4 o; uniform float uNight; uniform sampler2D uTex;${if (see) " in float vA; uniform float uPass; uniform float uSeeK;" else ""}
void main() {
${if (see) """
  float op = vA;
  if (uSeeK > 0.0) {
    vec3 ax = uBall.xyz - uEye; float al = length(ax); ax /= al; vec3 e = vP - uEye; float t = dot(e, ax); float r = length(e - ax * t); float w = uBall.w * 3.2 * mix(0.6, 1.0, t / al);
    op *= 1.0 - uSeeK * max((1.0 - smoothstep(w * 0.55, w, r)) * smoothstep(0.4, 2.2, (al - t) / uBall.w), 1.0 - smoothstep(0.68, 0.88, t / al));
  }
  if (op < 0.01) discard;
  if (uPass < 0.5) { o = vec4(0.0, 0.0, 0.0, mix(1.0, finish(vec3(0.0), vP).a, op)); return; }""" else ""}
  vec3 k = abs(vK); float dist = length(vP - uEye) / uFocus.x;
  vec2 uv = k.y > max(k.x, k.z) ? vL.xz : (k.x > k.z ? vL.zy : vL.xy);
  vec4 g0 = texture(uTex, uv * 0.55); vec4 g1 = texture(uTex, uv * 2.3 + 0.37);
  // le grain : une nappe douce, un grain fin, un peu de relief
  vec3 alb = vC.rgb * (0.90 + 0.14 * g0.r + (g1.g - 0.5) * 0.16);
  vec3 n = normalize(vN); n = normalize(n + (vec3(g1.b, g0.b, g1.a) - 0.5) * 0.16);
  vec2 q = pit(vP); float deep = vP.y < 0.0 ? -vP.y * well(vP).w : 0.0;
  vec3 c = light(alb, n, vP, vC.a * q.y, vM.x * 0.42, vM.y * 0.22, shade(vS) * q.x, 0.0, vM.z * mix(0.45, 1.0, uNight));
  c *= mix(1.0, 0.55 + 0.45 * q.x, step(0.0001, deep)) * exp(-deep * 0.62);
  c += (alb * 0.6 + 0.10) * (vM.w > 1.5 ? vM.w - 2.0 : vM.w) * uSunC;
  o = finish(c, vP); o.a = mix(o.a, 1.0, smoothstep(0.0, 0.3, deep));${if (see) " o.a = op;" else ""}
}
"""
    // ------------------------------------------------------------------ le bord et la paroi du trou (maillage de rayon 1)
    fun pitVs() = BallShaders.HEAD + """
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aNrm; layout(location=2) in vec2 aUv;
""" + BallShaders.TURN + """
// uAt : place et rayon ; uJig : les pierres sautillent (hauteur, heure) ; uTear : le trou qui avale ce bord (x, z, rayon) et l'avancée (moins de 0 : rien),
// chaque pierre s'arrache à son tour, tourne autour de lui en s'élevant, et y plonge
uniform mat4 uVP; uniform mat4 uSh; uniform vec4 uAt; uniform vec4 uTear; uniform vec2 uJig; uniform float uBias; out vec3 vP; out vec3 vN; out vec4 vS; out vec2 vT;
void main() { vec3 l = aPos; if (aUv.x > 0.5) l.y += uJig.x * abs(sin(uJig.y + aUv.x * 2.4)); vP = uAt.xyz + l * uAt.w; vN = aNrm; vT = aUv;
  if (uTear.w >= 0.0) {
    float id = floor(aUv.x + 0.5) - 1.0; float a = (id + 0.5) * 0.2617994; vec3 c = vec3(cos(a), 0.0, sin(a)) * 1.08; vec3 q = aPos - c;
    vec2 p = uAt.xz + c.xz * uAt.w - uTear.xy; float d = length(p); float at = atan(p.y, p.x) / 6.2831853; float late = fract(at + 0.5); float k = clamp(uTear.w * 1.75 - late * 0.75, 0.0, 1.0); float e = k * k * (3.0 - 2.0 * k);
    float an = at * 6.2831853 + 5.6 * e; float r = mix(d, 0.30 * uTear.z, e) * (1.0 + 0.55 * sin(3.14159 * k)); float s = mix(uAt.w, min(uAt.w, 0.62 * uTear.z), e) * (1.0 + 0.8 * sin(3.14159 * k));
    float y = 2.0 * uTear.z * sin(3.14159 * min(1.0, k * 1.12)) - 2.3 * uTear.z * k * k * k * k * k; float h = (3.0 + mod(id, 5.0)) * e; vec4 t = vec4(vec3(sin(id * 2.1), 0.3, cos(id * 2.1)) * sin(h * 0.5) / 1.044, cos(h * 0.5));
    vP = vec3(uTear.x + cos(an) * r, y, uTear.y + sin(an) * r) + turn(t, q) * s; vN = turn(t, aNrm);
  } vS = uSh * vec4(vP + vN * uBias, 1.0); gl_Position = uVP * vec4(vP, 1.0); }
"""
    /** vT.x : 0 pour la paroi, sinon le numéro de la pierre du bord (à partir de 1) ; vT.y : creux entre deux pierres. */
    fun pitFs(soft: Boolean) = top(soft) + """
in vec3 vP; in vec3 vN; in vec4 vS; in vec2 vT; out vec4 o; uniform sampler2D uTex; uniform vec3 uStone; uniform vec3 uTurf; uniform float uLit;
float cell(vec2 q, float seed, out vec2 dir) { vec2 id = floor(q); vec2 f = fract(q); float best = 1.0; dir = vec2(0.0);
  for (int j = 0; j < 2; j++) for (int i = 0; i < 2; i++) { vec2 g = vec2(float(i), float(j)) - step(f, vec2(0.5)); vec2 h = fract(sin(vec2(dot(id + g, vec2(127.1, 311.7)), dot(id + g, vec2(269.5, 183.3))) + seed) * 43758.5); vec2 d = g + 0.25 + 0.5 * h - f; d.y *= 1.35; float l = length(d) / (0.16 + 0.24 * h.x * h.y); if (l < best) { best = l; dir = d; } }
  return best; }
void main() {
  vec3 n = normalize(vN);
  if (vT.x > 0.5) {      // pierres du bord, polies par le temps
    vec2 uv = (vP.xz - uHole.xy) * uHole.w; vec4 a = texture(uTex, uv * 1.1 + vT.x * 0.13); vec4 b = texture(uTex, uv * 3.7);
    float h = fract(sin(floor(vT.x + 0.5) * 91.7) * 437.5); vec3 c = uStone * (0.80 + 0.26 * h) * (0.88 + 0.20 * a.r + (b.g - 0.5) * 0.26); c = mix(c, c * vec3(1.06, 0.98, 0.88), step(0.6, fract(h * 7.0)));
    n = normalize(n + vec3(b.b - 0.5, 0.0, b.a - 0.5) * 0.5); vec2 q = pit(vP);
    o = finish(light(c, n, vP, (1.0 - 0.62 * vT.y) * mix(1.0, q.y, 0.7), 0.16, 0.05, shade(vS) * mix(1.0, q.x, 0.8), 0.0, uLit), vP); return;
  }
  float d = -vP.y * uHole.w; float s = uHole.w * 0.62;
  // les couches restent dans la terre pendant que le trou avance : leurs dessins viennent de la place dans le lieu
  vec2 ua = vec2(vP.z, vP.y) * s; vec2 ub = vec2(vP.x, vP.y) * s; float k = smoothstep(0.42, 0.58, abs(n.x) / (abs(n.x) + abs(n.z)));
  vec4 lo = mix(texture(uTex, ub * 0.30), texture(uTex, ua * 0.30), k); vec4 hi = mix(texture(uTex, ub * 1.35), texture(uTex, ua * 1.35), k);
  float w = d + (lo.r - 0.5) * 0.20 + (hi.r - 0.5) * 0.05;
  vec3 dark = vec3(0.115, 0.062, 0.036); vec3 clay = vec3(0.42, 0.205, 0.092); vec3 rust = vec3(0.30, 0.098, 0.052); vec3 rock = vec3(0.20, 0.165, 0.165);
  vec3 c = mix(uTurf * 0.55, dark, smoothstep(0.10, 0.14, w)); c = mix(c, clay, smoothstep(0.36, 0.43, w)); c = mix(c, vec3(0.62, 0.40, 0.21), smoothstep(0.62, 0.66, w) * (1.0 - smoothstep(0.74, 0.78, w)));
  c = mix(c, rust, smoothstep(0.92, 0.99, w)); c = mix(c, rock, smoothstep(1.40, 1.50, w)); c *= 0.80 + 0.30 * hi.r + (hi.g - 0.5) * 0.55;
  // cailloux pris dans la terre
  vec2 da; vec2 db; float ca = cell(ua * 5.2, 1.0, da); float cb = cell(ub * 5.2, 2.0, db); float cc = mix(cb, ca, k); vec2 dd = mix(db, da, k); float st = (1.0 - smoothstep(0.80, 1.0, cc)) * smoothstep(0.16, 0.24, w);
  c = mix(c, mix(vec3(0.52, 0.44, 0.35), vec3(0.34, 0.27, 0.23), lo.g) * (0.85 + 0.3 * hi.g), st);
  vec3 side = vec3(-n.z, 0.0, n.x); vec2 rel = mix((vec2(hi.b, hi.a) - 0.5) * 1.5, -dd * 1.5, st); n = normalize(n + side * rel.x * (n.z > 0.0 ? 1.0 : -1.0) + vec3(0.0, 1.0, 0.0) * rel.y);
  vec2 q = pit(vP); vec3 r = light(c, n, vP, q.y * (0.75 + 0.25 * smoothstep(0.0, 0.25, d)), 0.08, 0.0, shade(vS) * q.x, 0.0, 0.0);
  r *= (0.50 + 0.50 * q.x) * exp(-d * 0.72) * (1.0 - smoothstep(1.7, 2.35, d)); r += vec3(0.010, 0.006, 0.014);
  o = finish(r, vP); o.a = 1.0;
}
"""
    // ------------------------------------------------------------------ le sol
    fun groundFs(soft: Boolean) = top(soft) + """
in vec3 vP; in vec3 vN; in vec4 vS; out vec4 o;
uniform sampler2D uMap; uniform sampler2D uTex; uniform float uSpan; uniform float uTime; uniform vec4 uRing;
uniform vec3 uG0; uniform vec3 uG1; uniform vec3 uP0; uniform vec3 uP1; uniform vec3 uRd; uniform vec3 uMk; uniform vec3 uCb; uniform vec3 uS0; uniform vec3 uS1; uniform vec3 uHill; uniform vec3 uFour; uniform vec2 uKind;
void main() {
  vec2 w = vP.xz; vec2 hd = w - uHole.xy; float hr = length(hd) * uHole.w; if (hr < 1.0 && uHole.z > 0.0) discard;
  float fr = 9.0; for (int i = 0; i < 3; i++) { vec2 e = (w - uRiv[i].xy) * uRiv[i].w; fr = min(fr, dot(e, e)); } if (fr < 1.0) discard;
  vec3 n = normalize(vN); vec4 m = texture(uMap, w / uSpan + 0.5); vec4 sd = (m - 0.5) * 8.0;
  float px = max(length(fwidth(w)) * 0.7, 1e-4);
  vec4 t0 = texture(uTex, w * 0.031); vec4 t1 = texture(uTex, w * 0.37); vec4 t2 = texture(uTex, w * 3.1);
  float fine = 1.0 - smoothstep(0.02, 0.16, px); float mid = 1.0 - smoothstep(0.15, 1.2, px); float rag = (t1.r - 0.5) * 0.55 + (t2.r - 0.5) * 0.10;
  float road = sd.x; float pave = sd.y; float spot = sd.z + rag; float four = sd.w + (uKind.x == 1.0 ? 0.0 : rag * 0.7);
  // herbe : grandes nappes, touffes, brins
  vec3 g = mix(uG0, uG1, smoothstep(0.32, 0.68, t0.r * 0.6 + t1.r * 0.4)); g *= 1.0 + (t1.g - 0.5) * 0.30 * mid + (t2.g - 0.5) * 0.46 * fine; g = mix(g, g * vec3(1.20, 1.08, 0.72), smoothstep(0.55, 0.8, t0.g) * 0.5);
  float out0 = smoothstep(0.0, 9.0, length(w) - uKind.y); g = mix(g, uHill * (0.88 + 0.24 * t0.r), out0);
  vec3 bump = vec3((t1.b - 0.5) * 0.30 * mid + (t2.b - 0.5) * 0.45 * fine, 0.0, (t1.a - 0.5) * 0.30 * mid + (t2.a - 0.5) * 0.45 * fine);
  float gloss = 0.08; float coat = 0.0; float glow = 0.0; vec3 c = g; vec3 bn = bump;
  if (uKind.x != 1.0 && px < 0.05) {      // pâquerettes et boutons d'or, par plaques
    vec2 q = w * 1.15; vec2 id = floor(q); vec3 h = fract(sin(vec3(dot(id, vec2(127.1, 311.7)), dot(id, vec2(269.5, 183.3)), dot(id, vec2(419.2, 371.9)))) * 43758.5);
    vec2 f = (q - id - 0.25 - 0.5 * h.xy) / (0.055 + 0.030 * h.z); float l = length(f); float a = atan(f.y, f.x); float on = step(0.62, h.z + 0.55 * smoothstep(0.45, 0.65, t0.b)) * (1.0 - smoothstep(0.03, 0.05, px));
    float aa = px * 17.0; float pet = (1.0 - smoothstep(0.80 - aa, 0.80 + aa, l / (0.72 + 0.28 * cos(a * 6.0 + h.x * 6.0)))) * on; float eye = (1.0 - smoothstep(0.30 - aa, 0.30 + aa, l)) * on;
    c = mix(c, c * 0.72, (1.0 - smoothstep(0.7, 1.6, length(f - vec2(0.25, -0.2)))) * on * 0.8); c = mix(c, h.x > 0.35 ? vec3(0.90, 0.88, 0.80) : vec3(0.92, 0.66, 0.12), pet); c = mix(c, h.x > 0.35 ? vec3(0.92, 0.60, 0.10) : vec3(0.70, 0.36, 0.05), eye); bn *= 1.0 - 0.7 * pet;
  }
  float ks = smoothstep(-0.10 - px, 0.10 + px, spot);
  if (ks > 0.0) { vec3 sc = mix(uS0, uS1, smoothstep(0.3, 0.7, t1.r * 0.6 + t0.r * 0.4)) * (1.0 + (t2.g - 0.5) * 0.30 * fine + (t1.g - 0.5) * 0.10 * mid); c = mix(c, sc, ks); bn = mix(bn, bump * 0.85, ks); }
  float kf = smoothstep(-0.08 - px, 0.08 + px, four);
  if (uKind.x == 1.0) {
    // la mer : claire au bord, profonde au loin ; le sable mouillé, l'écume qui va et vient
    float tide = 0.55 * sin(uTime * 0.55 + t0.r * 3.0) + rag * 0.8; float wet = smoothstep(-2.6, -0.6, sd.w + tide * 0.5); c = mix(c, c * vec3(0.66, 0.60, 0.55), wet * ks); gloss = mix(gloss, 0.34, wet * ks); bn *= 1.0 - 0.5 * wet;
    float sea = smoothstep(-px, 0.12 + px, sd.w + tide * 0.45);
    if (sea > 0.0) {
      vec4 wa = texture(uTex, w * 0.10 + vec2(uTime * 0.012, uTime * 0.020)); vec4 wb = texture(uTex, w * 0.23 - vec2(uTime * 0.021, uTime * 0.010));
      vec3 wc = mix(uFour * 1.9 + vec3(0.10, 0.16, 0.10), uFour, smoothstep(0.0, 3.6, sd.w)); wc = mix(wc, uFour * 0.62, smoothstep(6.0, 60.0, -w.y - 17.0));
      float line = abs(fract((sd.w + tide * 0.45) * 0.55 - uTime * 0.10 + (wa.r - 0.5) * 0.7) - 0.5) * 2.0; float foam = smoothstep(0.93, 1.0, line) * (1.0 - smoothstep(1.6, 3.6, sd.w)) * 0.55 + (1.0 - smoothstep(0.10, 0.34 + 0.3 * wa.r, sd.w + tide * 0.45)); foam += smoothstep(0.62, 0.72, wa.r * 0.5 + wb.r * 0.5) * 0.30;
      wc = mix(wc, vec3(0.92, 0.95, 0.93), clamp(foam, 0.0, 1.0) * 0.85); c = mix(c, wc, sea); bn = mix(bn, vec3(wa.b + wb.b - 1.0, 0.0, wa.a + wb.a - 1.0) * 0.9, sea); gloss = mix(gloss, 0.55, sea); coat = mix(coat, 0.45, sea);
    }
  } else if (kf > 0.0) {
    // terre : massif, ou labour en sillons
    vec3 sc = uFour * (0.82 + 0.34 * t1.r + (t2.g - 0.5) * 0.55 * fine + (t1.g - 0.5) * 0.25 * mid); vec3 sb = bump * 1.3;
    if (uKind.x == 2.0) { float vis = 1.0 - smoothstep(0.25, 0.8, px); float f = w.y * 1.55 + (t1.r - 0.5) * 0.35; float a = sin(f * 6.2832); sc *= 1.0 + 0.24 * a * vis; sb.z -= cos(f * 6.2832) * 0.75 * vis; }
    c = mix(c, sc, kf); bn = mix(bn, sb, kf);
  }
  // dallage : pierres arrondies en quinconce
  float kp = smoothstep(-px, px, pave);
  if (kp > 0.0) {
    vec2 q = w * 1.05; q.x += 0.5 * mod(floor(q.y), 2.0); vec2 id = floor(q); vec2 f = fract(q) - 0.5;
    float h = fract(sin(dot(id, vec2(12.99, 78.23))) * 43758.5); vec2 e = 0.5 - abs(f); float joint = min(e.x, e.y) + (t2.r - 0.5) * 0.02 * fine; float jw = 0.030 + px * 0.6;
    float s = smoothstep(jw * 0.5, jw * 1.5, joint); float vis = 1.0 - smoothstep(0.12, 0.5, px);
    vec3 pc = mix(uP0, uP1, h * 0.75 + t1.r * 0.3); pc *= 1.0 + (t2.g - 0.5) * 0.26 * fine + (t1.g - 0.5) * 0.10 * mid; pc = mix(pc, mix(uP0, uP1, 0.55) * 0.66, (1.0 - s) * vis);
    vec2 bev = smoothstep(0.10, 0.02, e) * sign(f) * vis * 0.5; vec3 pb = bump * 0.30 + vec3(bev.x, 0.0, bev.y);
    float rim = smoothstep(0.20 + px, 0.20, pave); pc = mix(pc, uCb, rim * 0.8);
    c = mix(c, pc, kp); bn = mix(bn, pb, kp); gloss = mix(gloss, 0.12, kp); coat *= 1.0 - kp;
  }
  // rue, et son trottoir arrondi (un chemin de terre, à la ferme, n'en a pas)
  float dirt = step(1.5, uKind.x); float rr = road + dirt * rag * 0.8; float kr = 1.0 - smoothstep(-px - 0.12 * dirt, px + 0.12 * dirt, rr);
  vec3 rc = uRd * (0.90 + 0.16 * t0.g + (t2.r - 0.5) * 0.30 * fine + (t1.g - 0.5) * 0.10 * mid); rc = mix(rc, rc * 0.80, dirt * smoothstep(0.30, 0.0, abs(road + 0.75)));
  float edge = smoothstep(0.13 + px, 0.13, abs(road + 0.42)); rc = mix(rc, uMk, edge * 0.55 * (1.0 - dirt));
  c = mix(c, rc, kr); bn = mix(bn, bump * (0.4 + 0.5 * dirt), kr); gloss = mix(gloss, 0.12, kr); coat *= 1.0 - kr;
  float cb = smoothstep(0.17 + px, 0.17, abs(road - 0.15)) * (1.0 - dirt); vec2 gd = vec2(dFdx(road), dFdy(road)); vec3 wx = dFdx(vP); vec3 wz = dFdy(vP);
  vec3 dir = wx * gd.x / max(dot(wx, wx), 1e-9) + wz * gd.y / max(dot(wz, wz), 1e-9); dir.y = 0.0; float dl = length(dir); dir = dl > 1e-4 ? dir / dl : vec3(0.0);
  c = mix(c, uCb * (0.92 + (t2.g - 0.5) * 0.2 * fine), cb); bn = mix(bn, dir * -(0.15 - road) * -3.2, cb * 0.8);
  float gut = smoothstep(0.30, 0.0, -road) * kr * (1.0 - dirt);
  // autour du trou : une ombre douce, et l'anneau qui se remplit jusqu'au prochain palier
  float by = 1.0 - 0.42 * (1.0 - smoothstep(1.08, 1.42, min(hr, sqrt(fr))));
  if (uRing.y > 0.0 && hr < 1.5) {
    float aa = fwidth(hr) * 0.8; float band = smoothstep(1.235 - aa, 1.235 + aa, hr) * (1.0 - smoothstep(1.325 - aa, 1.325 + aa, hr)); float an = atan(hd.x, -hd.y) / 6.2832; an = an < 0.0 ? an + 1.0 : an; float on = 1.0 - smoothstep(uRing.x - 0.004, uRing.x + 0.004, an);
    c = mix(c, c * 0.55, band * 0.55 * uRing.y); c = mix(c, vec3(1.0, 0.86, 0.46), band * on * 0.95 * uRing.y); glow += band * on * 0.30 * uRing.y; bn = mix(bn, vec3(0.0), band * on); by = mix(by, 1.0, band * on);
  }
  n = normalize(n + bn * (1.0 - out0 * 0.6));
  vec3 r = light(c, n, vP, (1.0 - 0.28 * gut) * by, gloss, coat, shade(vS), 0.0, glow);
  o = finish(r, vP);
}
"""
    // ------------------------------------------------------------------ ombres de contact : jamais au-dessus du vide
    fun spotVs() = BallShaders.HEAD + """
layout(location=0) in vec2 aQ; layout(location=4) in vec4 iPos; layout(location=5) in vec4 iPar; layout(location=6) in vec4 iCol;
uniform mat4 uVP; out vec2 vQ; out vec4 vC; out vec2 vW;
void main() { vQ = aQ; vC = iCol; vec2 s = aQ * iPar.xy; float c = iPar.z; float d = iPar.w; vec3 p = iPos.xyz + vec3(s.x * c + s.y * d, 0.0, -s.x * d + s.y * c); vW = p.xz; gl_Position = uVP * vec4(p, 1.0); gl_Position.z -= 0.00015 * gl_Position.w; }
"""
    fun spotFs() = BallShaders.HEAD + """
in vec2 vQ; in vec4 vC; in vec2 vW; out vec4 o; uniform vec4 uHole; uniform vec4 uRiv[3];
void main() { float d = length(vQ); for (int i = 0; i < 3; i++) { vec2 e = (vW - uRiv[i].xy) * uRiv[i].w; if (dot(e, e) < 1.21) discard; } float hr = length(vW - uHole.xy) * uHole.w; if (d > 1.0 || (hr < 1.10 && uHole.z > 0.0)) discard; float k = 1.0 - d; k = k * k * (3.0 - 2.0 * k); o = vec4(vC.rgb * 0.0, vC.a * k); }
"""
}
