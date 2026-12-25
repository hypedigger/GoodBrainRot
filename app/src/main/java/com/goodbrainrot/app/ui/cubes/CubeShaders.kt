package com.goodbrainrot.app.ui.cubes

// ===========================================================================
// « Cubidou » — shaders (OpenGL ES 3.0). Même lumière de film que Roulacolle (soleil enveloppant, plastique laqué, ciel
// réfléchi, courbe douce), plus l'air du monde (voir [CubeAir]) : une image en trois dimensions qui donne partout l'ombre
// de contact, la lueur des lampes et le ciel visible. Le flou, le halo et l'image finale sont ceux de Roulacolle.
// ===========================================================================
internal object CubeShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2DShadow;\nprecision highp sampler3D;\nprecision highp sampler2DArray;\n"

    /** Le monde qui frémit autour d'un cube qu'on vient de poser : jusqu'à trois ondes (lieu, force). */
    private const val SHOCK = """
uniform vec4 uShock[3];
vec3 shock(vec3 p) { for (int i = 0; i < 3; i++) { if (uShock[i].w == 0.0) continue; vec3 d = p - uShock[i].xyz; float l = length(d); p += d / max(l, 0.2) * uShock[i].w * exp(-l * 0.85) * min(l, 1.0); } return p; }
"""
    private const val TURN = "vec3 turn(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }\n"

    private val AIR = """
uniform sampler3D uAir;
vec3 airAt(vec3 p) { return (p + vec3(${-CubeWorld.OX + CubeAir.P}.0, ${-CubeWorld.OY + CubeAir.P}.0, ${-CubeWorld.OX + CubeAir.P}.0)) / vec3(${CubeAir.W}.0, ${CubeAir.HH}.0, ${CubeAir.W}.0); }
"""
    private val LIGHT = AIR + """
uniform vec3 uSun; uniform vec3 uSunC; uniform vec3 uSky; uniform vec3 uGnd; uniform vec3 uZen; uniform vec3 uHor;
uniform vec3 uEye; uniform vec4 uFog; uniform vec4 uFocus; uniform vec3 uLampC; uniform float uExpo;
uniform sampler2DShadow uShT; uniform float uShP;
float shade(vec4 s) {
  vec3 c = s.xyz * 0.5 + 0.5; vec2 e = abs(s.xy); float edge = 1.0 - smoothstep(0.90, 0.99, max(e.x, e.y));
  if (edge <= 0.0 || c.z > 1.0) return 1.0;
  float t = uShP; float a = 0.0;
#ifdef SOFT
  a += texture(uShT, vec3(c.xy + vec2(-0.9, -2.1) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(2.1, -0.9) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(0.9, 2.1) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(-2.1, 0.9) * t, c.z));
  a += texture(uShT, vec3(c.xy + vec2(0.0, 0.0) * t, c.z)); a *= 0.2;
#else
  a = texture(uShT, vec3(c.xy, c.z));
#endif
  return mix(1.0, a, edge);
}
vec3 env(vec3 r) {
  vec3 c = mix(uGnd * 0.55, uHor, smoothstep(-0.25, 0.12, r.y)); c = mix(c, uZen, smoothstep(0.1, 0.9, r.y));
  float d = dot(r, normalize(vec3(-0.52, 0.66, 0.54)));
  return c + uSunC * (smoothstep(0.80, 0.93, d) * 0.42 + max(dot(r, uSun), 0.0) * 0.10);
}
/** x : ombre de contact, y : ciel visible, z : lueur des lampes. */
vec3 air(vec3 p, vec3 n) {
  vec4 a = texture(uAir, airAt(p + n * 0.52)); vec4 b = texture(uAir, airAt(p + n * 1.05));
  float ao = (1.0 - 0.60 * a.r) * (1.0 - 0.55 * b.g);
  return vec3(ao, mix(0.42, 1.0, 0.5 * (a.a + b.a)), a.b);
}
vec3 light(vec3 alb, vec3 n, vec3 p, vec3 q, float cav, float gloss, float coat, float sh, float glow) {
  vec3 v = normalize(uEye - p); float nl = dot(n, uSun);
  float wrap = clamp((nl + 0.28) / 1.28, 0.0, 1.0); float direct = wrap * wrap * mix(1.0, sh, smoothstep(-0.1, 0.25, nl));
  float amb = q.x * q.y * cav;
  vec3 c = alb * (uSunC * direct * mix(1.0, q.x * cav, 0.40) + mix(uGnd, uSky, n.y * 0.5 + 0.5) * amb);
  c += alb * uSunC * 0.10 * smoothstep(0.0, 0.5, 0.5 - abs(nl)) * amb;
  // la lampe : une lueur chaude qui remplit l'air autour d'elle
  c += alb * uLampC * (q.z * q.z * 1.25 + q.z * 0.12) * mix(0.55, 1.0, q.x) * cav;
  vec3 h = normalize(uSun + v); float nv = clamp(dot(n, v), 0.0, 1.0); float f = 0.045 + 0.955 * pow(1.0 - nv, 5.0);
  c += uSunC * sh * pow(max(dot(n, h), 0.0), mix(10.0, 240.0, gloss * gloss)) * (0.04 + 0.50 * gloss * gloss) * step(0.0, nl);
  c += env(reflect(-v, n)) * (f * 0.75 + 0.055) * coat * amb;
  c += uSky * pow(1.0 - nv, 3.0) * 0.16 * amb;
  return c + alb * glow * 2.6;
}
vec4 finish(vec3 c, vec3 p) {
  float d = length(p - uEye); float fog = 1.0 - exp(-max(d - uFog.w * 0.4, 0.0) / uFog.w); c = mix(c, uFog.rgb, fog * 0.8);
  // (sous l'île, tout se perd dans la brume)
  c = mix(c, uFog.rgb, smoothstep(-4.0, -15.0, p.y) * 0.85);
  c *= uExpo; c = c * (1.0 + c * 0.11) / (1.0 + c * 0.62); float g = dot(c, vec3(0.3, 0.55, 0.15)); c = max(mix(vec3(g), c, 1.08), 0.0);
  float far = smoothstep(uFocus.x, uFocus.y, d) * uFocus.z; float near = max(uFocus.w - d, 0.0) / max(uFocus.w, 1e-3) * 0.9;
  return vec4(sqrt(c), 1.0 - clamp(max(far, near), 0.0, 1.0));
}
"""
    /** Ce qui cache le personnage devient transparent : on ne le perd jamais de vue, et la caméra ne saute pas. Rend l'opacité. */
    private const val VEIL = """
uniform vec4 uWho;
float veil(vec3 p) {
  if (uWho.w <= 0.0) return 1.0;
  vec3 ax = uWho.xyz - uEye; float al = length(ax); ax /= al; vec3 e = p - uEye; float t = dot(e, ax);
  float r = length(e - ax * t); float w = uWho.w * mix(0.5, 1.0, t / al);
  return 1.0 - (1.0 - smoothstep(w * 0.55, w, r)) * smoothstep(0.40, 0.75, al - t) * smoothstep(-0.45, -0.20, p.y - uWho.y);
}
"""
    /** uPass 0 : ce qui est plein, seulement ; puis ce qui est transparent, à part : 1, sa profondeur et sa netteté ; 2, sa couleur (o.a = opacité). */
    private const val PASS = """
  float op = veil(vP); if (uPass < 0.5) { if (op < 0.999) discard; } else if (op >= 0.999 || op < 0.01) discard;
  if (uPass > 0.5 && uPass < 1.5) { o = vec4(0.0, 0.0, 0.0, mix(1.0, finish(vec3(0.0), vP).a, op)); return; }
"""
    private fun soft(on: Boolean) = if (on) "#define SOFT\n" else ""

    // ------------------------------------------------------------------ les cubes
    /** Rayon des arrondis d'un cube. */
    const val ROUND = 0.15f
    private const val FACE_IN = """
layout(location=0) in vec3 aRoll; layout(location=4) in uvec4 iAt; layout(location=5) in uvec4 iSkin; layout(location=6) in vec4 iTint;
const vec3 N[6] = vec3[6](vec3(1,0,0), vec3(-1,0,0), vec3(0,1,0), vec3(0,-1,0), vec3(0,0,1), vec3(0,0,-1));
const vec3 U[6] = vec3[6](vec3(0,0,-1), vec3(0,0,1), vec3(1,0,0), vec3(1,0,0), vec3(1,0,0), vec3(-1,0,0));
const vec3 V[6] = vec3[6](vec3(0,1,0), vec3(0,1,0), vec3(0,0,-1), vec3(0,0,1), vec3(0,1,0), vec3(0,1,0));
"""
    /** [uPop] : le cube qui saute en place (taille, écrasement, montée), ou (1, 0, 0). */
    fun faceVs() = HEAD + FACE_IN + SHOCK + """
uniform mat4 uVP; uniform mat4 uSh; uniform float uBias; uniform vec4 uPop;
out vec3 vP; out vec3 vN; out vec2 vUv; flat out ivec4 vF; flat out vec4 vT; flat out int vD; out vec4 vS;
const float R = $ROUND;
float edge(uint flags, int e) { return float((flags >> uint(2 * e)) & 3u); }
void main() {
  int d = int(iAt.w); uint fl = iSkin.y; vec2 s = sign(aRoll.xy); vec2 t = abs(aRoll.xy);
  float eu = edge(fl, s.x > 0.0 ? 0 : 1); float ev = edge(fl, s.y > 0.0 ? 2 : 3); bool cu = eu < 0.5; bool cv = ev < 0.5;
  vec3 l; vec3 n = vec3(0.0, 0.0, 1.0);
  if (aRoll.z > 0.5) l = vec3(s.x * (cu ? 0.45 : 0.5), s.y * (cv ? 0.45 : 0.5), 0.5 - 0.062);
  else {
    vec2 a = vec2(cu ? tan(t.x * 0.7854) * s.x : 0.0, cv ? tan(t.y * 0.7854) * s.y : 0.0); n = normalize(vec3(a, 1.0));
    vec2 c = vec2(s.x * (cu ? 0.5 - R : 0.5 - R * (1.0 - t.x)), s.y * (cv ? 0.5 - R : 0.5 - R * (1.0 - t.y)));
    l = vec3(c + n.xy * R, 0.5 - R + n.z * R);
  }
  mat3 m = mat3(U[d], V[d], N[d]); vec3 p = m * l; vUv = l.xy + 0.5; vN = m * n;
  p.y = (p.y + 0.5) * (1.0 + uPop.y) - 0.5; p.xz *= 1.0 - uPop.y * 0.5; p *= uPop.x; p.y += uPop.z;
  p += vec3(iAt.xyz) + vec3(${CubeWorld.OX + 0.5f}, ${CubeWorld.OY + 0.5f}, ${CubeWorld.OX + 0.5f});
  p = shock(p); vP = p; vF = ivec4(iSkin.x, iSkin.y, iSkin.z, iSkin.w); vT = iTint; vD = d; vS = uSh * vec4(p + vN * uBias, 1.0); gl_Position = uVP * vec4(p, 1.0);
}
"""

    fun faceFs(soft: Boolean) = HEAD + soft(soft) + LIGHT + VEIL + """
in vec3 vP; in vec3 vN; in vec2 vUv; flat in ivec4 vF; flat in vec4 vT; flat in int vD; in vec4 vS; out vec4 o; uniform float uPass;
uniform sampler2DArray uCol; uniform sampler2DArray uBmp;
const vec3 U[6] = vec3[6](vec3(0,0,-1), vec3(0,0,1), vec3(1,0,0), vec3(1,0,0), vec3(1,0,0), vec3(-1,0,0));
const vec3 V[6] = vec3[6](vec3(0,1,0), vec3(0,1,0), vec3(0,0,-1), vec3(0,0,1), vec3(0,1,0), vec3(0,1,0));
void main() {
$PASS  vec2 uv = clamp(vUv, 0.002, 0.998); vec4 a = texture(uCol, vec3(uv, float(vF.x))); vec4 b = texture(uBmp, vec3(uv, float(vF.x)));
  vec2 k = (b.rg - 0.5) * 2.0; vec3 nn = normalize(vN);
  // le sillon entre deux cubes qui se touchent, et un peu d'ombre au fond
  float g = float(vF.z) / 255.0; float dark = 1.0; float w = 0.075;
  for (int e = 0; e < 4; e++) { if (((vF.y >> (2 * e)) & 3) != 1) continue; float q = e == 0 ? 1.0 - vUv.x : e == 1 ? vUv.x : e == 2 ? 1.0 - vUv.y : vUv.y; float s = clamp(1.0 - q / w, 0.0, 1.0); s = s * s; float si = (e % 2 == 0) ? 1.0 : -1.0; if (e < 2) k.x += si * s * 0.75 * g; else k.y += si * s * 0.75 * g; dark *= 1.0 - 0.42 * s * s * g; }
  vec3 n = normalize(nn + U[vD] * k.x + V[vD] * k.y);
  vec3 c = a.rgb * vT.rgb; float r = float(vF.w) / 255.0; c *= c;
  // de grandes nappes : la pelouse n'est jamais unie
  float m = sin(vP.x * 0.9 + sin(vP.z * 0.7) * 1.3) * sin(vP.z * 0.8 + sin(vP.x * 0.5) * 1.7); c *= 1.0 + (0.10 * m + 0.09 * (r - 0.5)) * step(0.5, float(vF.x));
  vec3 q = air(vP, nn); vec3 l = light(c, n, vP, q, a.a * dark, b.b, b.a, shade(vS), vT.a * 0.35);
  o = finish(l, vP); if (uPass > 1.5) o.a = op;
}
"""
    /** L'ombre des cubes : des faces plates, un peu rentrées. */
    fun faceShadowVs() = HEAD + FACE_IN + """
uniform mat4 uSh; uniform vec4 uPop;
void main() { int d = int(iAt.w); vec3 p = U[d] * sign(aRoll.x) * 0.48 + V[d] * sign(aRoll.y) * 0.48 + N[d] * 0.445; p *= uPop.x; p.y += uPop.z; gl_Position = uSh * vec4(p + vec3(iAt.xyz) + vec3(${CubeWorld.OX + 0.5f}, ${CubeWorld.OY + 0.5f}, ${CubeWorld.OX + 0.5f}), 1.0); }
"""
    // ------------------------------------------------------------------ le verre
    fun glassFs() = HEAD + LIGHT + """
in vec3 vP; in vec3 vN; in vec2 vUv; flat in ivec4 vF; flat in vec4 vT; flat in int vD; in vec4 vS; out vec4 o;
void main() {
  vec3 n = normalize(vN); vec3 v = normalize(uEye - vP); vec3 q = air(vP, n); float rim = 0.0;
  for (int e = 0; e < 4; e++) { if (((vF.y >> (2 * e)) & 3) == 1) continue; float d = e == 0 ? 1.0 - vUv.x : e == 1 ? vUv.x : e == 2 ? 1.0 - vUv.y : vUv.y; rim = max(rim, smoothstep(0.135, 0.105, d)); }
  float f = 0.05 + 0.95 * pow(1.0 - clamp(dot(n, v), 0.0, 1.0), 5.0); vec3 fr = light(vec3(0.92, 0.96, 1.0), n, vP, q, 1.0, 0.85, 0.8, shade(vS), 0.0);
  float shine = smoothstep(0.03, 0.0, abs(vUv.x - vUv.y + 0.22) - 0.07) + 0.6 * smoothstep(0.02, 0.0, abs(vUv.x - vUv.y - 0.02) - 0.02);
  vec3 g = vec3(0.45, 0.80, 0.98) * uSky * 0.55 * q.y + env(reflect(-v, n)) * (f + 0.10) + uSunC * 0.16 * shine + vec3(0.55, 0.85, 1.0) * uLampC * q.z * 0.5;
  float a = mix(0.28 + 0.5 * f + 0.22 * shine, 1.0, rim); o = vec4(finish(mix(g, fr, rim), vP).rgb, 1.0); o = vec4(o.rgb * a, a);
}
"""
    // ------------------------------------------------------------------ les objets modelés
    fun objVs() = HEAD + """
layout(location=0) in vec3 aPos; layout(location=1) in vec4 aNrm; layout(location=2) in vec4 aCol; layout(location=3) in vec4 aMat;
layout(location=4) in vec4 iPos; layout(location=5) in vec4 iRot; layout(location=6) in vec4 iTint; layout(location=7) in vec2 iFx;
uniform mat4 uVP; uniform mat4 uSh; uniform float uBias; uniform float uTime;
out vec3 vP; out vec3 vN; out vec4 vC; out vec4 vM; out vec4 vS;
""" + TURN + SHOCK + """
void main() {
  vec3 l = aPos * iPos.w; l.y *= 1.0 + iFx.x; l.xz *= 1.0 - iFx.x * 0.45;
  vec3 p = turn(iRot, l) + iPos.xyz; vec3 n = turn(iRot, aNrm.xyz);
  // ce qui pousse se balance ([iFx.y] : souplesse)
  float h = max(l.y, 0.0); p.xz += iFx.y * h * h * vec2(sin(uTime * 1.3 + iPos.x * 0.8 + iPos.z), cos(uTime * 1.1 + iPos.z * 0.7)) * 0.03;
  p = shock(p); vP = p; vN = n; vec3 c = aCol.rgb * mix(vec3(1.0), iTint.rgb, aMat.x); vC = vec4(c * c, aCol.a); vM = vec4(aNrm.w, aMat.z, aMat.y, 0.0);
  vS = uSh * vec4(p + n * uBias, 1.0); gl_Position = uVP * vec4(p, 1.0);
}
"""
    fun objFs(soft: Boolean) = HEAD + soft(soft) + LIGHT + VEIL + """
in vec3 vP; in vec3 vN; in vec4 vC; in vec4 vM; in vec4 vS; out vec4 o; uniform float uNight; uniform float uFar; uniform float uPass;
void main() {
${PASS.replace("veil(vP)", "uFar > 0.5 ? 1.0 : veil(vP)")}  vec3 n = normalize(vN); vec3 q = uFar > 0.5 ? vec3(1.0, 1.0, 0.0) : air(vP, n); q.x = mix(q.x, 1.0, 0.35);
  o = finish(light(vC.rgb, n, vP, q, vC.a, vM.x, vM.y, uFar > 0.5 ? 1.0 : shade(vS), vM.z * mix(0.30, 1.0, uNight)), vP); if (uPass > 1.5) o.a = op;
}
"""
    fun objShadowVs() = HEAD + """
layout(location=0) in vec3 aPos; layout(location=4) in vec4 iPos; layout(location=5) in vec4 iRot; layout(location=7) in vec2 iFx; uniform mat4 uSh;
""" + TURN + "void main() { vec3 l = aPos * iPos.w; l.y *= 1.0 + iFx.x; gl_Position = uSh * vec4(turn(iRot, l) + iPos.xyz, 1.0); }\n"

    // ------------------------------------------------------------------ l'eau
    fun waterVs() = HEAD + """
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aNrm; layout(location=2) in vec3 aDat; uniform mat4 uVP; uniform mat4 uSh; uniform float uTime;
out vec3 vP; out vec3 vN; out vec3 vD; out vec4 vS;
""" + SHOCK + """
void main() { vec3 p = aPos; if (aDat.x < 0.5) p.y += 0.018 * sin(uTime * 1.9 + p.x * 2.1 + p.z * 1.7) + 0.012 * sin(uTime * 2.7 - p.x * 3.1 + p.z * 2.3) - 0.03; p = shock(p); vP = p; vN = aNrm; vD = aDat; vS = uSh * vec4(p, 1.0); gl_Position = uVP * vec4(p, 1.0); }
"""
    /** [uFront] : jusqu'où l'eau a coulé (en pas) ; ce qui est plus loin n'est pas encore là. */
    fun waterFs() = HEAD + LIGHT + VEIL + """
in vec3 vP; in vec3 vN; in vec3 vD; in vec4 vS; out vec4 o; uniform float uTime; uniform float uFront; uniform sampler2DArray uCol;
void main() {
  float here = uFront - vD.y - (vD.x > 0.5 ? 1.0 - fract(vP.y) : 0.0); if (here < 0.0) discard; float op = veil(vP); if (op < 0.01) discard;
  float born = clamp(here * 0.7, 0.0, 1.0); vec3 n = normalize(vN); vec3 v = normalize(uEye - vP); float foam = 0.0; vec3 q = air(vP, vec3(0.0, 1.0, 0.0)); vec3 c = mix(vec3(0.030, 0.36, 0.70), vec3(0.10, 0.66, 0.86), 0.55);
  if (vD.x > 0.5) {
    // cascade : de longs rubans clairs qui descendent
    float a = abs(n.x) > abs(n.z) ? vP.z : vP.x; float y = vP.y * 0.55 + uTime * 1.5;
    float s = sin(a * 15.0 + 1.3 * sin(y * 1.7 + a * 4.0)) * 0.5 + 0.5; float r = sin(a * 31.0 + 2.0 * sin(y * 2.6)) * 0.5 + 0.5; float b = sin(y * 5.0 + a * 9.0 + 2.0 * s) * 0.5 + 0.5;
    foam = smoothstep(0.62, 0.95, s * (0.55 + 0.45 * b)) * 0.75 + smoothstep(0.75, 1.0, r * b) * 0.45; n = normalize(n + vec3(abs(n.z) * (s - 0.5), 0.15 * b, abs(n.x) * (s - 0.5)) * 0.35);
    foam = max(foam, smoothstep(0.35, 1.0, vD.z + 0.18 * sin(a * 12.0 + uTime * 7.0)));
    c = mix(c, vec3(0.20, 0.74, 0.95), 0.45);
  } else {
    vec2 w = vP.xz; float t = uTime; float a = sin(w.x * 3.3 + t * 1.3 + 1.7 * sin(w.y * 2.1 + t * 0.7)); float b = sin(w.y * 3.9 - t * 1.1 + 1.9 * sin(w.x * 1.7 - t * 0.9));
    n = normalize(n + vec3(a, 0.0, b) * 0.075); float net = pow(1.0 - abs(a * b), 6.0); c += vec3(0.30, 0.50, 0.45) * net * 0.30;
    // un liseré d'écume contre les bords, des bulles au pied des cascades
    float base = floor(vP.y + 0.06); float wall = texture(uAir, airAt(vec3(vP.x, base + 0.5, vP.z))).r; foam = smoothstep(0.34 + 0.05 * a, 0.50, wall) * 0.85;
    foam = max(foam, (1.0 - smoothstep(0.02, 0.10 + 0.03 * b, vP.y - base)) * 0.7);          // (l'eau qui s'étale finit en un mince liseré)
    float d = 0.5 + 0.5 * sin(length(fract(w + 0.5) - 0.5) * 24.0 - t * 7.0 + a); foam = max(foam, smoothstep(0.25, 0.95, vD.z * (0.55 + 0.55 * d)));
  }
  float nv = clamp(dot(n, v), 0.0, 1.0); float f = 0.03 + 0.97 * pow(1.0 - nv, 5.0); float sh = shade(vS); vec3 h = normalize(uSun + v);
  c = mix(c, vec3(0.94, 0.98, 1.0), clamp(foam, 0.0, 1.0));
  vec3 l = c * (uSunC * (0.35 + 0.55 * sh) * (0.45 + 0.55 * max(dot(n, uSun), 0.0)) + uSky * 0.75 * q.y * q.x + uLampC * q.z * 0.9) + env(reflect(-v, n)) * (f * 0.85 + 0.05) * q.y + uSunC * sh * pow(max(dot(n, h), 0.0), 260.0) * 1.3;
  float al = mix(0.74, 0.96, max(foam, f)) * born; al *= smoothstep(-15.0, -7.5, vP.y) * op; vec4 r = finish(l, vP); o = vec4(r.rgb * al, al);
}
"""
    // ------------------------------------------------------------------ repères translucides : visée, modèle à remplir, miroir
    /** Une instance par face : case (fractions admises), face, demi-taille, couleur. [uKind] : 0 cadre de visée, 1 cube à poser, 2 miroir. */
    fun markVs() = HEAD + """
layout(location=0) in vec3 aRoll; layout(location=4) in vec4 iPos; layout(location=5) in vec4 iBox; layout(location=6) in vec4 iCol; uniform mat4 uVP; out vec2 vQ; out vec4 vC; flat out vec2 vZ; out vec3 vP;
const vec3 N[6] = vec3[6](vec3(1,0,0), vec3(-1,0,0), vec3(0,1,0), vec3(0,-1,0), vec3(0,0,1), vec3(0,0,-1));
const vec3 U[6] = vec3[6](vec3(0,0,-1), vec3(0,0,1), vec3(1,0,0), vec3(1,0,0), vec3(1,0,0), vec3(-1,0,0));
const vec3 V[6] = vec3[6](vec3(0,1,0), vec3(0,1,0), vec3(0,0,-1), vec3(0,0,1), vec3(0,1,0), vec3(0,1,0));
void main() { int d = int(iPos.w + 0.5); vec2 s = sign(aRoll.xy); vec3 e = iBox.xyz; vec3 p = iPos.xyz + (U[d] * s.x + V[d] * s.y + N[d]) * e; vZ = vec2(dot(abs(U[d]), e), dot(abs(V[d]), e)); vQ = s * vZ; vC = iCol; vP = p; gl_Position = uVP * vec4(p, 1.0); gl_Position.z -= iBox.w * gl_Position.w; }
"""
    fun markFs() = HEAD + """
in vec2 vQ; in vec4 vC; flat in vec2 vZ; in vec3 vP; out vec4 o; uniform float uTime; uniform int uKind;
float box(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r; }
void main() {
  float d = box(vQ, vZ, 0.16); if (d > 0.0) discard; float px = max(fwidth(d), 1e-4); float cut = smoothstep(0.0, -px * 1.5, d); float a; vec3 c = vC.rgb; float beat = 0.5 + 0.5 * sin(uTime * 4.0);
  if (uKind == 0) { float w = 0.085 + 0.02 * beat; float line = smoothstep(-w - px, -w, d); a = mix(0.22 + 0.10 * beat, 1.0, line); }
  else if (uKind == 1) { float w = 0.055; float line = smoothstep(-w - px, -w, d); vec2 q = abs(vQ); float t = q.x > q.y ? vQ.y : vQ.x; float dash = smoothstep(0.30, 0.42, abs(fract(t * 3.5 + 0.25) - 0.5) + 0.22); a = mix(0.26 + 0.14 * beat, 0.95 * mix(0.45, 1.0, dash), line); c = mix(c, vec3(1.0), line * 0.65); }
  else { float s = 0.5 + 0.5 * sin((vQ.x + vQ.y) * 2.2 - uTime * 1.4); a = 0.16 + 0.10 * s; float line = smoothstep(-0.09, -0.05, d); a = mix(a, 0.75, line); }
  a *= vC.a * cut; o = vec4(c * a, a);
}
"""
}
