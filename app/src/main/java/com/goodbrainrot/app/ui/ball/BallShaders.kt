package com.goodbrainrot.app.ui.ball

// ===========================================================================
// La boule qui ramasse tout — shaders (OpenGL ES 3.0 : objets instanciés, ombres filtrées par la carte graphique).
//
// Rendu « film de jouets » : lumière chaude enveloppante, plastique laqué qui reflète un ciel et une grande boîte à
// lumière, ombres douces, occlusion et reflet coloré de la boule sur ce qui l'entoure, puis un flou de profondeur qui
// fait miniature et un halo autour des lumières. La netteté (1 - flou) voyage dans le canal alpha de l'image.
// ===========================================================================
internal object BallShaders {
    internal const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp sampler2DShadow;\n"

    /** Lumière commune à tous les matériaux. */
    internal const val LIGHT = """
uniform vec3 uSun; uniform vec3 uSunC; uniform vec3 uSky; uniform vec3 uGnd; uniform vec3 uZen; uniform vec3 uHor;
uniform vec3 uEye; uniform vec4 uBall; uniform vec3 uBallC; uniform vec4 uFog; uniform vec4 uFocus; uniform vec2 uLook;
uniform sampler2DShadow uShT; uniform vec4 uShP; uniform float uSpace;
float shade(vec4 s) {
  vec3 c = s.xyz * 0.5 + 0.5;
  vec2 e = abs(s.xy);
  float edge = 1.0 - smoothstep(0.82, 0.98, max(e.x, e.y));
  if (edge <= 0.0 || c.z > 1.0) return 1.0;
  float t = uShP.x; float a = 0.0;
#ifdef SOFT
  a += texture(uShT, vec3(c.xy + vec2(-0.6, -1.5) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(1.5, -0.6) * t, c.z));
  a += texture(uShT, vec3(c.xy + vec2(0.6, 1.5) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(-1.5, 0.6) * t, c.z));
  a *= 0.25;
#else
  a = texture(uShT, vec3(c.xy, c.z));
#endif
  return mix(1.0, a, edge);
}
vec3 env(vec3 r) {
  vec3 c = mix(uGnd * 0.55, uHor, smoothstep(-0.25, 0.12, r.y));
  c = mix(c, uZen, smoothstep(0.1, 0.9, r.y));
  // grande boîte à lumière du studio, à gauche et en haut
  vec3 k = normalize(vec3(-0.52, 0.66, 0.54));
  float d = dot(r, k);
  c += uSunC * (smoothstep(0.80, 0.93, d) * 0.42 + max(dot(r, uSun), 0.0) * 0.10);
  return c;
}
/** Occlusion que la boule fait autour d'elle (exacte pour une sphère). */
float ballAo(vec3 p, vec3 n) {
  vec3 d = uBall.xyz - p; float l2 = max(dot(d, d), 1e-6); float r2 = uBall.w * uBall.w;
  return clamp((dot(n, d) / sqrt(l2) * 0.75 + 0.25) * r2 / l2, 0.0, 1.0);
}
vec3 light(vec3 alb, vec3 n, vec3 p, float ao, float gloss, float coat, float sh, float occ, float glow) {
  vec3 v = normalize(uEye - p);
  float nl = dot(n, uSun);
  float wrap = clamp((nl + 0.28) / 1.28, 0.0, 1.0);
  float direct = wrap * wrap * mix(1.0, sh, smoothstep(-0.1, 0.25, nl));
  float amb = ao * (1.0 - 0.82 * occ);
  vec3 a = mix(uGnd, uSky, n.y * 0.5 + 0.5);
  vec3 c = alb * (uSunC * direct * mix(1.0, ao, 0.35) + a * amb + uBallC * occ * 0.30 * uLook.x);
  // un peu de lumière traverse les bords, comme dans de la pâte
  c += alb * uSunC * 0.10 * smoothstep(0.0, 0.5, 0.5 - abs(nl)) * amb;
  vec3 h = normalize(uSun + v);
  float nv = clamp(dot(n, v), 0.0, 1.0);
  float f = 0.045 + 0.955 * pow(1.0 - nv, 5.0);
  float ex = mix(10.0, 240.0, gloss * gloss);
  c += uSunC * sh * pow(max(dot(n, h), 0.0), ex) * (0.04 + 0.55 * gloss * gloss) * step(0.0, nl);
  c += env(reflect(-v, n)) * (f * 0.75 + 0.055) * coat * amb;
  c += uSky * pow(1.0 - nv, 3.0) * 0.16 * amb;
  c += alb * glow * 2.6;
  return c;
}
vec4 finish(vec3 c, vec3 p) {
  float d = length(p - uEye);
  float fog = 1.0 - exp(-max(d - uFog.w * 0.35, 0.0) / uFog.w);
  c = mix(c, uFog.rgb, fog * 0.86 * (1.0 - uSpace));
  c *= uLook.y;
  // courbe douce de film : les blancs s'arrondissent, les couleurs restent vives
  c = c * (1.0 + c * 0.11) / (1.0 + c * 0.62);
  float g = dot(c, vec3(0.3, 0.55, 0.15));
  c = max(mix(vec3(g), c, 1.16), 0.0);
  float far = max(d - uFocus.x * uFocus.y, 0.0) / d * uFocus.z;
  float near = max(uFocus.x * uFocus.w - d, 0.0) / max(d, 1e-3) * 1.1;
  return vec4(sqrt(c), 1.0 - clamp(max(far, near), 0.0, 1.0));
}
"""
    internal const val TURN = "vec3 turn(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }\n"

    // ------------------------------------------------------------------ objets
    private const val OBJ_IN = """
layout(location=0) in vec3 aPos; layout(location=1) in vec4 aNrm; layout(location=2) in vec4 aCol; layout(location=3) in vec4 aMat;
layout(location=4) in vec4 iPos; layout(location=5) in vec4 iRot; layout(location=6) in vec4 iTint; layout(location=7) in vec3 iFx;
"""
    fun objVs() = HEAD + OBJ_IN + TURN + """
uniform mat4 uVP; uniform mat4 uSh;
out vec3 vP; out vec3 vN; out vec4 vC; out vec4 vM; out vec4 vS; out float vA;
void main() {
  vec3 l = aPos * iPos.w; l.y *= 1.0 + iFx.x; l.xz *= 1.0 - iFx.x * 0.45;
  vec3 p = turn(iRot, l) + iPos.xyz; vec3 n = turn(iRot, aNrm.xyz);
  vP = p; vN = n;
  vec3 c = aCol.rgb * mix(vec3(1.0), iTint.rgb, aMat.x);
  vC = vec4(c * c, aCol.a); vM = vec4(aNrm.w, aMat.z, aMat.y, iFx.y);
  vS = uSh * vec4(p + n * uShN(), 1.0);
  // iFx.z : 0, dessiné comme les autres ; -1, à part (ici, seule son ombre compte) ; au-dessus, son opacité
  vA = iFx.z; gl_Position = iFx.z < 0.0 ? vec4(2.0, 2.0, 2.0, 1.0) : uVP * vec4(p, 1.0);
}
""".replace("uShN()", "uBias").replace("uniform mat4 uSh;", "uniform mat4 uSh; uniform float uBias;")

    /** [see] : variante des grands objets qui cachent la boule, vraiment transparents. uPass 0 : profondeur et netteté ; 1 : couleur, o.a = opacité. */
    fun objFs(soft: Boolean, see: Boolean) = HEAD + (if (soft) "#define SOFT\n" else "") + LIGHT + """
in vec3 vP; in vec3 vN; in vec4 vC; in vec4 vM; in vec4 vS; out vec4 o; uniform float uNight;${if (see) " in float vA; uniform float uPass;" else ""}
void main() {
${if (see) """
  vec3 ax = uBall.xyz - uEye; float al = length(ax); ax /= al; vec3 e = vP - uEye; float t = dot(e, ax);
  float r = length(e - ax * t); float w = uBall.w * 1.9 * mix(0.55, 1.0, t / al);
  // tout près de la caméra, il s'efface en entier : on ne traverse pas un lapin fantôme
  float op = vA * (1.0 - max((1.0 - smoothstep(w * 0.55, w, r)) * 0.94 * smoothstep(0.4, 1.8, (al - t) / uBall.w), 1.0 - smoothstep(al * 0.42, al * 0.62, length(e))));
  if (op < 0.01) discard;
  if (uPass < 0.5) { o = vec4(0.0, 0.0, 0.0, mix(1.0, finish(vec3(0.0), vP).a, op)); return; }""" else ""}
  vec3 n = normalize(vN);
  float occ = ballAo(vP, n);
  vec3 c = light(vC.rgb, n, vP, vC.a, vM.x, vM.y, shade(vS), occ, vM.z * mix(0.45, 1.0, uNight));
  c += (vC.rgb * 0.6 + 0.12) * vM.w * uSunC;
  o = finish(c, vP);${if (see) " o.a = op;" else ""}
}
"""
    /** Ombre : la silhouette seule. */
    fun shadowVs() = HEAD + """
layout(location=0) in vec3 aPos; layout(location=4) in vec4 iPos; layout(location=5) in vec4 iRot; layout(location=7) in vec2 iFx;
uniform mat4 uSh;
""" + TURN + """
void main() { vec3 l = aPos * iPos.w; l.y *= 1.0 + iFx.x; gl_Position = uSh * vec4(turn(iRot, l) + iPos.xyz, 1.0); }
"""
    const val EMPTY_FS = "#version 300 es\nprecision mediump float;\nvoid main() {}\n"

    // ------------------------------------------------------------------ la boule
    fun ballVs() = HEAD + """
layout(location=0) in vec3 aPos;
uniform mat4 uVP; uniform mat4 uSh; uniform vec4 uQ; uniform vec4 uAt; uniform float uSquash; uniform float uBias;
out vec3 vP; out vec3 vN; out vec3 vL; out vec4 vS;
""" + TURN + """
void main() {
  vec3 w = turn(uQ, aPos); vL = aPos; vec3 s = vec3(1.0 - uSquash * 0.4, 1.0 + uSquash, 1.0 - uSquash * 0.4);
  vN = w / s; vP = uAt.xyz + w * s * uAt.w; vS = uSh * vec4(vP + normalize(vN) * uBias, 1.0); gl_Position = uVP * vec4(vP, 1.0);
}
"""
    fun ballFs(soft: Boolean) = HEAD + (if (soft) "#define SOFT\n" else "") + LIGHT + """
in vec3 vP; in vec3 vN; in vec3 vL; in vec4 vS; out vec4 o;
uniform vec3 uC0; uniform vec3 uC1; uniform sampler2D uTex; uniform vec2 uMorph;
float tri(vec3 p, float s) { vec3 w = abs(normalize(p)); w *= w; w /= w.x + w.y + w.z; return texture(uTex, p.yz * s).r * w.x + texture(uTex, p.zx * s).r * w.y + texture(uTex, p.xy * s).r * w.z; }
void main() {
  vec3 l = normalize(vL); vec3 n = normalize(vN);
  // berlingot : deux couleurs en spirale, des pépites de sucre
  float a = atan(l.z, l.x); float tw = a * 3.0 + l.y * 5.5 + 0.5 * sin(l.y * 9.0);
  float band = smoothstep(-0.12, 0.12, sin(tw)); float line = smoothstep(0.17, 0.07, abs(sin(tw)));
  vec3 c = mix(uC0, uC1, band); c = mix(c, vec3(1.0, 0.97, 0.92), line * 0.85);
  float grain = tri(l, 1.1); c *= 0.93 + 0.14 * grain;
  float gloss = 0.86; float coat = 0.95; float glow = 0.0;
  if (uMorph.x > 0.0) {          // planète : océans, terres, neiges aux pôles
    float h = tri(l + 3.1, 0.30) * 0.68 + tri(l, 0.85) * 0.32; float land = smoothstep(0.485, 0.505, h);
    vec3 sea = mix(vec3(0.02, 0.22, 0.62), vec3(0.05, 0.52, 0.78), smoothstep(0.36, 0.5, h));
    vec3 gr = mix(vec3(0.20, 0.55, 0.12), vec3(0.42, 0.68, 0.16), smoothstep(0.5, 0.66, h)); gr = mix(vec3(0.86, 0.72, 0.38), gr, smoothstep(0.495, 0.53, h));
    vec3 pl = mix(sea, gr, land); pl = mix(pl, vec3(0.95, 0.98, 1.0), smoothstep(0.80, 0.86, abs(l.y) + (h - 0.5) * 0.5));
    float k = smoothstep(0.0, 0.25, uMorph.x * 1.4 - (1.0 - l.y) * 0.5 - h * 0.35 + 0.1);
    c = mix(c, pl, k); gloss = mix(gloss, mix(0.9, 0.25, land), k); coat = mix(coat, mix(0.9, 0.2, land), k);
  }
  if (uMorph.y > 0.0) {          // boule de neige : la neige la gagne par plaques
    float h = tri(l, 0.7); float k = smoothstep(0.0, 0.12, uMorph.y * 1.25 - h);
    c = mix(c, vec3(0.93, 0.96, 1.0) * (0.95 + 0.08 * grain), k); gloss = mix(gloss, 0.25, k); coat = mix(coat, 0.15, k);
  }
  float low = clamp((uBall.y - vP.y) / uBall.w, 0.0, 1.0); float ao = 1.0 - 0.62 * low * low * (1.0 - uSpace);
  vec3 r = light(c, n, vP, ao, gloss, coat, shade(vS), 0.0, glow);
  o = finish(r, vP);
}
"""
    // ------------------------------------------------------------------ le sol
    fun groundVs() = HEAD + """
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aNrm;
uniform mat4 uVP; uniform mat4 uSh; out vec3 vP; out vec3 vN; out vec4 vS;
void main() { vP = aPos; vN = aNrm; vS = uSh * vec4(aPos, 1.0); gl_Position = uVP * vec4(aPos, 1.0); }
"""
    fun groundFs(soft: Boolean) = HEAD + (if (soft) "#define SOFT\n" else "") + LIGHT + """
in vec3 vP; in vec3 vN; in vec4 vS; out vec4 o;
uniform sampler2D uMap; uniform sampler2D uTex; uniform float uSpan; uniform float uNear;
uniform vec3 uG0; uniform vec3 uG1; uniform vec3 uP0; uniform vec3 uP1; uniform vec3 uRd; uniform vec3 uMk; uniform vec3 uCb; uniform vec3 uS0; uniform vec3 uS1; uniform vec3 uHill; uniform vec2 uKind;
void main() {
  vec2 w = vP.xz; vec3 n = normalize(vN);
  vec2 uv = w / uSpan + 0.5;
  vec4 m = texture(uMap, uv); vec3 sd = (m.rgb - 0.5) * 8.0; float road = sd.x; float pave = sd.y; float spot = sd.z;
  float px = max(length(fwidth(w)) * 0.7, 1e-4);
  vec4 t0 = texture(uTex, w * 0.031); vec4 t1 = texture(uTex, w * 0.37); vec4 t2 = texture(uTex, w * 3.1);
  float fine = 1.0 - smoothstep(0.02, 0.16, px); float mid = 1.0 - smoothstep(0.15, 1.2, px);
  // herbe (ou neige) : grandes nappes, brins
  vec3 g = mix(uG0, uG1, smoothstep(0.35, 0.65, t0.r * 0.65 + t1.r * 0.35)); g *= 1.0 + (t1.g - 0.5) * 0.22 * mid + (t2.g - 0.5) * 0.40 * fine;
  float out0 = smoothstep(0.0, 8.0, length(w) - uKind.y); g = mix(g, uHill * (0.9 + 0.2 * t0.r), out0);
  vec3 bump = vec3((t1.b - 0.5) * 0.22 * mid + (t2.b - 0.5) * 0.35 * fine, 0.0, (t1.a - 0.5) * 0.22 * mid + (t2.a - 0.5) * 0.35 * fine);
  float gloss = 0.12; float coat = 0.02 + 0.10 * uKind.x; vec3 c = g; vec3 bn = bump;
  // dallage : pierres arrondies en quinconce
  float kp = smoothstep(-px, px, pave);
  if (kp > 0.0) {
    vec2 q = w * vec2(1.05, 1.05); q.x += 0.5 * mod(floor(q.y), 2.0); vec2 id = floor(q); vec2 f = fract(q) - 0.5;
    float h = fract(sin(dot(id, vec2(12.99, 78.23))) * 43758.5); vec2 e = 0.5 - abs(f); float joint = min(e.x, e.y); float jw = 0.030 + px * 0.6;
    float s = smoothstep(jw * 0.5, jw * 1.5, joint); float vis = 1.0 - smoothstep(0.12, 0.5, px);
    vec3 pc = mix(uP0, uP1, h * 0.75 + t1.r * 0.3); pc *= 1.0 + (t2.g - 0.5) * 0.16 * fine; pc = mix(pc, mix(uP0, uP1, 0.55) * 0.74, (1.0 - s) * vis);
    vec2 bev = smoothstep(0.10, 0.02, e) * sign(f) * vis * 0.5; vec3 pb = bump * 0.18 + vec3(bev.x, 0.0, bev.y);
    // bordure claire autour de la place
    float rim = smoothstep(0.20 + px, 0.20, pave); pc = mix(pc, uCb, rim * 0.8);
    c = mix(c, pc, kp); bn = mix(bn, pb, kp); gloss = mix(gloss, 0.42, kp); coat = mix(coat, 0.16, kp);
  }
  float ks = smoothstep(-px, px, spot);
  if (ks > 0.0) {
    vec3 sc = mix(uS0, uS1, smoothstep(0.3, 0.7, t1.r)) * (1.0 + (t2.g - 0.5) * 0.25 * fine * (1.0 - uKind.x));
    float rim = smoothstep(0.24 + px, 0.24, spot); sc = mix(sc, uCb, rim * 0.9);
    c = mix(c, sc, ks); bn = mix(bn, bump * (0.8 - 0.75 * uKind.x), ks); gloss = mix(gloss, mix(0.2, 0.92, uKind.x), ks); coat = mix(coat, mix(0.03, 1.0, uKind.x), ks);
  }
  // rue, et son trottoir arrondi
  float kr = 1.0 - smoothstep(-px, px, road);
  vec3 rc = uRd * (0.92 + 0.12 * t0.g + (t2.r - 0.5) * 0.22 * fine);
  float edge = smoothstep(0.13 + px, 0.13, abs(road + 0.42)); rc = mix(rc, uMk, edge * 0.55);
  c = mix(c, rc, kr); bn = mix(bn, bump * 0.25, kr); gloss = mix(gloss, 0.30, kr); coat = mix(coat, 0.10 + 0.35 * uKind.x, kr);
  float cb = smoothstep(0.17 + px, 0.17, abs(road - 0.15)); vec2 gd = vec2(dFdx(road), dFdy(road)); vec3 wx = dFdx(vP); vec3 wz = dFdy(vP);
  vec3 dir = wx * gd.x / max(dot(wx, wx), 1e-9) + wz * gd.y / max(dot(wz, wz), 1e-9); dir.y = 0.0; float dl = length(dir); dir = dl > 1e-4 ? dir / dl : vec3(0.0);
  c = mix(c, uCb, cb); bn = mix(bn, dir * -(0.15 - road) * -3.2, cb * 0.8); gloss = mix(gloss, 0.5, cb);
  float gut = smoothstep(0.30, 0.0, -road) * kr;
  n = normalize(n + bn * (1.0 - out0 * 0.6));
  float occ = ballAo(vP, vec3(0.0, 1.0, 0.0));
  vec3 r = light(c, n, vP, 1.0 - 0.28 * gut, gloss, coat, shade(vS), occ * occ * 0.9 + occ * 0.1, 0.0);
  // neige : paillettes
  if (uKind.x > 0.0) { float sp = step(0.93, t2.g) * step(0.62, fract(t2.r * 7.0 + dot(normalize(uEye - vP), vec3(9.0, 5.0, 7.0)))); r += sp * fine * 0.7 * uSunC * (1.0 - kr) * (1.0 - kp); }
  o = finish(r, vP);
}
"""
    /** Marques blanches au sol et tout ce qui est plat et simple. */
    // ------------------------------------------------------------------ taches au sol (ombre de contact, flaque de lumière)
    fun spotVs() = HEAD + """
layout(location=0) in vec2 aQ; layout(location=4) in vec4 iPos; layout(location=5) in vec4 iPar; layout(location=6) in vec4 iCol;
uniform mat4 uVP; out vec2 vQ; out vec4 vC;
void main() { vQ = aQ; vC = iCol; vec2 s = aQ * iPar.xy; float c = iPar.z; float d = iPar.w; vec3 p = iPos.xyz + vec3(s.x * c + s.y * d, 0.0, -s.x * d + s.y * c); gl_Position = uVP * vec4(p, 1.0); gl_Position.z -= 0.00015 * gl_Position.w; }
"""
    fun spotFs() = HEAD + """
in vec2 vQ; in vec4 vC; out vec4 o; uniform float uAdd;
void main() { float d = length(vQ); if (d > 1.0) discard; float k = 1.0 - d; k = k * k * (3.0 - 2.0 * k); if (uAdd > 0.5) k *= k; o = vec4(vC.rgb * vC.a * k * uAdd, vC.a * k * (1.0 - uAdd)); }
"""
    // ------------------------------------------------------------------ particules (toujours face à l'œil)
    fun fxVs() = HEAD + """
layout(location=0) in vec2 aQ; layout(location=4) in vec4 iPos; layout(location=5) in vec4 iPar; layout(location=6) in vec4 iCol;
uniform mat4 uVP; uniform vec3 uRight; uniform vec3 uUp; out vec2 vQ; out vec4 vC; flat out int vK;
void main() {
  vK = int(iPar.x + 0.5); vQ = aQ; vC = iCol; float c = cos(iPar.y); float s = sin(iPar.y); vec2 q = aQ; q.x *= iPar.z;
  q = vec2(q.x * c - q.y * s, q.x * s + q.y * c) * iPos.w; vec3 p = iPos.xyz + uRight * q.x + uUp * q.y; gl_Position = uVP * vec4(p, 1.0);
}
"""
    fun fxFs() = HEAD + """
in vec2 vQ; in vec4 vC; flat in int vK; out vec4 o;
void main() {
  float d = length(vQ); float a = 0.0; vec3 c = vC.rgb; float add = 0.0;
  if (vK == 0) { a = smoothstep(1.0, 0.0, d); a *= a; }                                                      // voile de poussière
  else if (vK == 1) { vec2 q = abs(vQ); a = smoothstep(0.09, 0.0, q.x * q.y) * smoothstep(1.0, 0.1, d) + smoothstep(0.28, 0.0, d); add = 1.0; }   // étincelle
  else if (vK == 2) { a = smoothstep(0.13, 0.0, abs(d - 0.84)); add = 1.0; }                                  // anneau
  else if (vK == 3) { a = step(max(abs(vQ.x), abs(vQ.y)), 0.92); c *= 0.8 + 0.3 * vQ.y; }                     // confetti
  else if (vK == 4) { a = smoothstep(1.0, 0.86, d); c *= 0.78 + 0.32 * (vQ.y - vQ.x * 0.5); }                 // flocon, pépite
  else { a = smoothstep(1.0, 0.0, d); a = a * a * a + smoothstep(0.22, 0.05, d); add = 1.0; }                 // lueur
  a = clamp(a, 0.0, 1.0) * vC.a; if (a < 0.004) discard;
  o = vec4(c * a, a * (1.0 - add));
}
"""
    // ------------------------------------------------------------------ ciel
    const val QUAD_VS = "#version 300 es\nlayout(location=0) in vec2 aQ; out vec2 vU; void main() { vU = aQ * 0.5 + 0.5; gl_Position = vec4(aQ, 0.0, 1.0); }\n"
    fun skyFs() = HEAD + """
in vec2 vU; out vec4 o; uniform vec3 uFw; uniform vec3 uRt; uniform vec3 uUp; uniform vec2 uTan; uniform vec3 uSun; uniform vec3 uZen; uniform vec3 uHor; uniform vec3 uGlow; uniform float uSpace; uniform float uNight; uniform float uTime; uniform float uBlur;
float hash(vec3 p) { p = fract(p * 0.3183099 + 0.1); p *= 17.0; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
void main() {
  vec2 q = vU * 2.0 - 1.0; vec3 d = normalize(uFw + uRt * q.x * uTan.x + uUp * q.y * uTan.y);
  float h = max(d.y, 0.0); vec3 c = mix(uHor, uZen, 1.0 - exp(-h * 3.2));
  float s = max(dot(d, uSun), 0.0); c += uGlow * (pow(s, 6.0) * 0.22 + pow(s, 40.0) * 0.30) * (1.0 - 0.6 * uNight) + uGlow * smoothstep(0.9985, 0.9992, s) * 1.6 * (1.0 - uSpace);
  vec3 sp = mix(vec3(0.030, 0.028, 0.11), vec3(0.13, 0.05, 0.22), smoothstep(-0.6, 0.7, d.x + d.y * 0.4)); c = mix(c, sp, uSpace);
  float st = max(uSpace, uNight * smoothstep(0.05, 0.4, d.y));
  if (st > 0.01) for (int i = 0; i < 2; i++) { float k = 46.0 + 58.0 * float(i); vec3 g = d * k; vec3 id = floor(g); float r = hash(id); if (r > 0.965) { vec3 f = fract(g) - 0.5; float t = 0.6 + 0.4 * sin(uTime * (1.0 + r * 3.0) + r * 60.0); c += vec3(1.0, 0.95, 0.85) * smoothstep(0.30, 0.02, length(f)) * t * st * 1.1; } }
  o = vec4(sqrt(clamp(c, 0.0, 1.0)), 1.0 - uBlur);
}
"""
    // ------------------------------------------------------------------ image finale
    fun downFs() = HEAD + """
in vec2 vU; out vec4 o; uniform sampler2D uTex; uniform vec2 uPx;
void main() { vec4 a = texture(uTex, vU + uPx * vec2(-1.0, -1.0)) + texture(uTex, vU + uPx * vec2(1.0, -1.0)) + texture(uTex, vU + uPx * vec2(-1.0, 1.0)) + texture(uTex, vU + uPx * vec2(1.0, 1.0)); o = a * 0.25; }
"""
    fun blurFs() = HEAD + """
in vec2 vU; out vec4 o; uniform sampler2D uTex; uniform vec2 uPx;
void main() { o = texture(uTex, vU) * 0.227 + (texture(uTex, vU + uPx * 1.385) + texture(uTex, vU - uPx * 1.385)) * 0.316 + (texture(uTex, vU + uPx * 3.231) + texture(uTex, vU - uPx * 3.231)) * 0.0705; }
"""
    fun finalFs(fxaa: Boolean) = HEAD + """
in vec2 vU; out vec4 o; uniform sampler2D uTex; uniform sampler2D uSoft; uniform sampler2D uWide; uniform vec2 uPx; uniform vec4 uGrade;
float lum(vec3 c) { return dot(c, vec3(0.3, 0.59, 0.11)); }
void main() {
  vec4 s = texture(uTex, vU); vec3 c = s.rgb;
${if (fxaa) """
  float nw = lum(texture(uTex, vU + uPx * vec2(-1.0, -1.0)).rgb); float ne = lum(texture(uTex, vU + uPx * vec2(1.0, -1.0)).rgb); float sw = lum(texture(uTex, vU + uPx * vec2(-1.0, 1.0)).rgb); float se = lum(texture(uTex, vU + uPx * vec2(1.0, 1.0)).rgb); float lm = lum(c);
  float lo = min(lm, min(min(nw, ne), min(sw, se))); float hi = max(lm, max(max(nw, ne), max(sw, se)));
  if (hi - lo > 0.05) { vec2 d = vec2(-((nw + ne) - (sw + se)), (nw + sw) - (ne + se)); float rd = max((nw + ne + sw + se) * 0.03, 0.008); d = clamp(d / (min(abs(d.x), abs(d.y)) + rd), -6.0, 6.0) * uPx;
    vec3 a = 0.5 * (texture(uTex, vU + d * -0.166).rgb + texture(uTex, vU + d * 0.166).rgb); vec3 b = a * 0.5 + 0.25 * (texture(uTex, vU + d * -0.5).rgb + texture(uTex, vU + d * 0.5).rgb); float lb = lum(b); c = (lb < lo || lb > hi) ? a : b; }""" else ""}
  vec4 soft = texture(uSoft, vU); vec4 wide = texture(uWide, vU);
  float blur = max(1.0 - s.a, (1.0 - soft.a) * 0.85); vec3 b = mix(soft.rgb, wide.rgb, smoothstep(0.55, 1.0, blur));
  c = mix(c, b, smoothstep(0.06, 0.55, blur) * uGrade.z);
  vec3 gl = max(wide.rgb - 0.52, 0.0) * 0.7 + max(soft.rgb - 0.78, 0.0) * 0.5; c += gl * uGrade.x * (1.0 - c * 0.6);
  vec2 q = vU - 0.5; c *= 1.0 - dot(q, q) * uGrade.y; c = mix(c, vec3(1.0), uGrade.w);
  o = vec4(c, 1.0);
}
"""
}
