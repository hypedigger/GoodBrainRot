package com.goodbrainrot.app.ui.run

import com.goodbrainrot.app.ui.mascot.MascotShaders

// ===========================================================================
// La course — shaders (OpenGL ES 3.0).
//
// La grotte est froide et profonde, les lanternes sont chaudes. Les lampes sont rangées dans un quadrillage du sol : chaque point
// lit les quatre qui comptent chez lui, autant qu'on veut en tout. Une seconde grille, floue, dit combien le lac proche éclaire
// d'en bas et combien le lieu est ouvert. Tout est mat, avec du grain ; l'eau rend un vrai reflet.
// ===========================================================================
internal object RunShaders {
    const val GRID = 32; const val CELL = 4f; const val LAMPS = 96; const val BONES = 32
    const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2DShadow;\nprecision highp sampler2DArray;\nprecision highp usampler2D;\nprecision highp sampler3D;\n"

    private const val AIR = """
uniform vec3 uEye; uniform float uTime; uniform vec3 uFogA; uniform vec3 uFogB; uniform vec4 uFogP; uniform vec4 uGlowD; uniform vec3 uGlowC; uniform vec4 uClip;
vec3 air(vec3 r) { float m = max(dot(r, uGlowD.xyz), 0.0); return mix(uFogA, uFogB, smoothstep(-0.15, 0.75, r.y)) + uGlowC * (pow(m, 3.0) * 0.30 + pow(m, 14.0) * 0.55) * uGlowD.w; }
vec3 fog(vec3 c, vec3 p) { vec3 e = p - uEye; float d = length(e); float f = 1.0 - exp(-pow(max(d - uFogP.x, 0.0) * uFogP.y, 1.25)); float low = exp(-max(p.y - uFogP.w, 0.0) * 0.55) * uFogP.z * smoothstep(9.0, 38.0, d); return mix(c, air(e / d), clamp(f + low * (1.0 - f), 0.0, 1.0)); }
vec3 tone(vec3 c) { c *= 1.22; float l = dot(c, vec3(0.25, 0.62, 0.13)); c = mix(vec3(l), c, mix(1.06, 0.78, smoothstep(0.8, 3.5, l))); c = (c * (2.35 * c + 0.04)) / (c * (2.25 * c + 0.60) + 0.14); return pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2)); }
float hash1(vec2 p) { return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715)))); }
vec4 leave(vec3 c, float a) { return vec4(tone(c) + (hash1(gl_FragCoord.xy) - 0.5) / 200.0, a); }
vec3 lin(vec3 c) { return c * c * (0.30 + 0.70 * c); }
"""
    /** Tout ce qui éclaire une surface. Le tronçon de code est commun à la roche, aux objets et au dinosaure. */
    private const val LIGHT = """
uniform highp usampler2D uCell; uniform highp sampler2D uLamp; uniform sampler2D uEnv; uniform sampler2DShadow uShT; uniform mat4 uSh; uniform vec4 uShP;
uniform vec3 uKey; uniform vec3 uKeyC; uniform vec3 uSkyC; uniform vec3 uGndC; uniform vec3 uLakeC; uniform vec4 uBall[6]; uniform vec3 uShC;
float shade(vec3 p, vec3 n) {
  vec4 s = uSh * vec4(p + n * uShP.y, 1.0); vec3 c = s.xyz * 0.5 + 0.5; vec2 e = abs(s.xy); float edge = 1.0 - smoothstep(0.80, 0.98, max(e.x, e.y)); if (edge <= 0.0 || c.z > 1.0) return 1.0; float t = uShP.x; float a = 0.0;
#ifdef SOFT
  float r = hash1(gl_FragCoord.xy) * 6.2832; float cr = cos(r); float sr = sin(r); mat2 m = mat2(cr, sr, -sr, cr) * t * 2.6;
  a += texture(uShT, vec3(c.xy + m * vec2(-0.33, -0.94), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(0.94, -0.33), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(0.20, 0.57), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(-0.57, 0.20), c.z)); a *= 0.25;
#else
  a = texture(uShT, vec3(c.xy, c.z));
#endif
  return mix(1.0, a, edge);
}
/** Ombre douce des corps tout proches : le héros et le dinosaure pèsent sur le sol. */
float weigh(vec3 p, vec3 n) { float k = 1.0; for (int i = 0; i < 6; i++) { float r = uBall[i].w; if (r <= 0.0) break; vec3 d = uBall[i].xyz - p; float l2 = dot(d, d); if (l2 > r * r * 22.0) continue; k *= 1.0 - 0.82 * clamp(dot(n, d) * inversesqrt(l2) + 0.15, 0.0, 1.0) * min(r * r / l2, 1.0); } return k; }
vec2 env(vec3 p) { return texture(uEnv, p.xz / (CELL * float(GRID))).rg; }
/** Ambiance, grande lumière à ombres, lueur du lac, lampes d'ici. [wrap] : à quel point la lumière contourne la forme. */
void light(vec3 p, vec3 g, vec3 n, vec3 v, float ao, float gloss, float wrap, out vec3 dif, out vec3 spec) {
  vec2 e = env(p); float w0 = weigh(p, g); ao *= w0; float open = 0.35 + 0.65 * e.y; dif = mix(uGndC, uSkyC, n.y * 0.5 + 0.5) * ao * open; spec = vec3(0.0);
  float kl = dot(n, uKey); float sh = kl > -0.3 ? shade(p, g) : 0.0; float d0 = clamp((kl + wrap) / (1.0 + wrap), 0.0, 1.0); vec3 kc = p - uShC; vec3 key = uKeyC * (d0 * d0 * sh / (1.0 + dot(kc, kc) * uShP.z)) * mix(0.25, 1.0, e.y) * mix(ao, 1.0, 0.45); dif += key;
  vec3 h = normalize(uKey + v); float pw = mix(7.0, 120.0, gloss); spec += key * pow(max(dot(n, h), 0.0), pw) * (0.12 + 2.2 * gloss);
  float up = max(p.y - uClip.z, 0.0); dif += uLakeC * e.x * exp(-up * 0.30) * (0.62 - 0.38 * n.y) * mix(ao, 1.0, 0.3);
  ivec2 c = ivec2(floor(p.xz / CELL)) & (GRID - 1); uvec4 id = texelFetch(uCell, c, 0); 
  for (int i = 0; i < NEAR; i++) { uint k = id[i]; if (k == 255u) break; vec4 q = texelFetch(uLamp, ivec2(int(k), 0), 0); vec3 rgb = texelFetch(uLamp, ivec2(int(k), 1), 0).rgb; vec3 d = q.xyz - p; float l2 = dot(d, d); float w = max(0.0, 1.0 - l2 / (q.w * q.w)); if (w <= 0.0) continue; w = w * w / (0.35 + 0.42 * l2); d *= inversesqrt(l2 + 1e-4);
    float nl = clamp((dot(n, d) + wrap) / (1.0 + wrap), 0.0, 1.0); dif += rgb * w * nl * nl * mix(ao, 1.0, 0.35); vec3 hv = normalize(d + v); spec += rgb * w * pow(max(dot(n, hv), 0.0), pw) * (0.10 + 2.0 * gloss) * step(0.0, dot(g, d)) * ao; }
}
"""
    private fun defs(soft: Boolean, fine: Boolean, near: Int) = (if (soft) "#define SOFT\n" else "") + (if (fine) "#define FINE\n" else "") + "#define NEAR $near\n#define GRID $GRID\n#define CELL ${CELL}\n"

    private const val TURN = "vec3 turn(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }\n"
    private const val VERT_IN = """
layout(location = 0) in vec3 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec2 aUv; layout(location = 3) in vec4 aC; layout(location = 4) in vec4 aM;
layout(location = 5) in vec4 iPos; layout(location = 6) in vec4 iRot; layout(location = 7) in vec4 iTint; layout(location = 8) in vec3 iFx;
uniform float uSway;
"""
    // ------------------------------------------------------------------ objets
    /** Exemplaires d'un même objet : place, taille, rotation, teinte, étirement, balancement, lueur. */
    fun solidVs(shadow: Boolean) = HEAD + VERT_IN + TURN + """
uniform mat4 uVp; out vec3 vP; out vec3 vN; out vec2 vUv; out vec4 vC; out vec4 vM; flat out float vL; flat out float vFade;
void main() { vec3 p = aP; float k = max(aN.w, 0.0); p.x += k * sin(uSway * 1.3 + iFx.y * 6.2832 + p.y * 0.4) * 0.06; p.z += k * cos(uSway * 1.1 + iFx.y * 9.0) * 0.05; vec3 n = aN.xyz; p.y *= iFx.x; n.y /= iFx.x; p = turn(iRot, p * iPos.w) + iPos.xyz;
  vP = p; vN = turn(iRot, n); vUv = aUv; vC = vec4(aC.rgb * mix(vec3(1.0), iTint.rgb, aM.y), aC.a); vM = vec4(aM.z, aM.w, iFx.z, iFx.y); vL = floor(aM.x * 255.0 + 0.5); vFade = iTint.a * 2.03; gl_Position = uVp * vec4(p, 1.0); }
"""
    const val NONE_FS = "#version 300 es\nprecision mediump float;\nvoid main() {}"

    fun solidFs(soft: Boolean, fine: Boolean, near: Int, mirror: Boolean) = HEAD + defs(soft, fine, near) + AIR + LIGHT + """
in vec3 vP; in vec3 vN; in vec2 vUv; in vec4 vC; in vec4 vM; flat in float vL; flat in float vFade; uniform sampler2DArray uTex; out vec4 o;
void main() {
  if (vFade < 0.99 && vFade < hash1(gl_FragCoord.xy)) discard;
""" + (if (mirror) "  if (vP.y < uClip.x) discard;\n" else "") + """
  vec3 g = normalize(vN); vec3 v = normalize(uEye - vP); vec3 base = lin(vC.rgb);
  if (vL > 8.5 && vL < 9.5) { // verre de lanterne : la flamme derrière, plus claire au cœur
    float nv = clamp(dot(g, v), 0.0, 1.0); vec3 c = mix(vec3(0.75, 0.24, 0.05), vec3(2.6, 1.55, 0.62), smoothstep(0.15, 0.95, nv) * (0.55 + 0.45 * vC.a)) * (1.0 + 0.10 * sin(uTime * 9.0 + vP.x * 3.0 + vP.z * 5.0)) * vC.rgb; o = leave(fog(c, vP), 1.0); return; }
  if (vL > 7.5 && vL < 8.5) { // cristal : clair au bord des facettes, une lueur qui monte du pied
    float nv = clamp(dot(g, v), 0.0, 1.0); vec3 n2 = normalize(g + (texture(uTex, vec3(vUv * 1.7, 5.0)).ba - 0.502).xyx * 0.9); vec3 r = reflect(-v, n2); float vein = texture(uTex, vec3(vUv * 0.9 + 0.3, 5.0)).r; vec3 dif; vec3 sp; light(vP, g, n2, v, 1.0, 0.75, 0.6, dif, sp);
    vec3 c = base * (0.20 + 1.30 * vC.a * vC.a) * (0.45 + 1.0 * vein) + base * dif * 0.6 + sp * 0.35 + vec3(0.55, 0.95, 0.90) * pow(1.0 - nv, 2.6) * 0.55 + vec3(0.6, 1.0, 0.95) * pow(max(r.y, 0.0), 5.0) * 0.30; o = leave(fog(c, vP), 1.0); return; }
  float lay = vL > 9.5 ? 3.0 : vL; vec4 t = texture(uTex, vec3(vUv, lay)); vec3 n = g;
#ifdef FINE
  { vec3 dx = dFdx(vP); vec3 dy = dFdy(vP); vec2 ux = dFdx(vUv); vec2 uy = dFdy(vUv); vec3 px = cross(dy, g); vec3 py = cross(g, dx); vec3 tu = px * ux.x + py * uy.x; vec3 tv = px * ux.y + py * uy.y; float k = max(dot(tu, tu), dot(tv, tv)); if (k > 1e-16) { vec2 b = (t.ba - 0.502) * 2.0; n = normalize(g + (tu * b.x + tv * b.y) * inversesqrt(k) * 1.1); } }
#endif
  vec3 col = base * (0.36 + 1.28 * t.r); float ao = vC.a * mix(0.50, 1.0, t.g); float gloss = vM.y;
  // au ras de l'eau, le bois et la pierre sont mouillés
  float wet = smoothstep(1.1, 0.05, vP.y - uClip.z + (t.r - 0.5) * 0.6); col *= mix(1.0, 0.45, wet); gloss = mix(gloss, 0.7, wet * 0.8);
  vec3 dif; vec3 sp; light(vP, g, n, v, ao, gloss, 0.25, dif, sp); vec3 c;
  // ce que l'enfant doit lire (la voie, les obstacles) reste clair même au fond d'une galerie
  float lift = max(-vM.z, 0.0); if (lift > 0.0) dif += vec3(1.0, 0.80, 0.56) * lift * (0.45 + 0.55 * clamp(dot(n, v) * 0.6 + 0.4, 0.0, 1.0)) * mix(ao, 1.0, 0.4) * (1.3 - 0.9 * env(vP).y);
  if (vL > 9.5) { vec3 r = reflect(-v, n); float up = smoothstep(-0.3, 0.8, r.y); c = base * (dif * 0.55 + mix(vec3(0.05, 0.03, 0.015), vec3(0.62, 0.47, 0.27), up * up)) * (0.5 + 0.7 * t.r) + sp * base * 1.8 + base * 0.05; }
  else c = col * dif + sp * 0.10 * mix(0.4, 1.0, t.r);
  float nv = clamp(dot(n, v), 0.0, 1.0); c += uSkyC * pow(1.0 - nv, 4.0) * 0.35 * ao * (0.2 + gloss); c += base * vM.x * 5.0; c += vec3(1.0, 0.80, 0.50) * max(vM.z, 0.0) * 0.6;
  o = leave(fog(c, vP), 1.0);
}
"""
    // ------------------------------------------------------------------ roche
    fun rockVs() = HEAD + "layout(location = 0) in vec3 aP; layout(location = 1) in vec4 aN; layout(location = 3) in vec4 aC; uniform mat4 uVp; out vec3 vP; out vec3 vN; out vec4 vC; void main() { vP = aP; vN = aN.xyz; vC = aC; gl_Position = uVp * vec4(aP, 1.0); }"
    fun rockFs(soft: Boolean, fine: Boolean, near: Int, mirror: Boolean) = HEAD + defs(soft, fine, near) + AIR + LIGHT + """
in vec3 vP; in vec3 vN; in vec4 vC; uniform sampler2DArray uTex; out vec4 o;
vec4 tri(vec3 p, vec3 a, float l, float k, out vec3 s) { vec4 x = texture(uTex, vec3(p.zy * k, l)); vec4 y = texture(uTex, vec3(p.xz * k, l)); vec4 z = texture(uTex, vec3(p.xy * k, l)); s = vec3(0.0, x.a - 0.502, x.b - 0.502) * a.x + vec3(y.b - 0.502, 0.0, y.a - 0.502) * a.y + vec3(z.b - 0.502, z.a - 0.502, 0.0) * a.z; return x * a.x + y * a.y + z * a.z; }
void main() {
""" + (if (mirror) "  if (vP.y < uClip.x) discard;\n" else "") + """
  vec3 g = normalize(vN); vec3 v = normalize(uEye - vP); vec3 a = pow(abs(g), vec3(5.0)); a /= a.x + a.y + a.z; vec3 s;
#ifdef FINE
  vec4 t = tri(vP, a, 5.0, 0.115, s); vec3 s2; vec4 t2 = tri(vP, a, 1.0, 0.43, s2); t.r = t.r * (0.55 + 0.9 * t2.r); t.g *= t2.g; s = s * 1.25 + s2 * 0.75; vec3 n = normalize(g + s * 2.2);
#else
  vec3 q = vP; vec2 uv = a.y > 0.5 ? q.xz : a.x > a.z ? q.zy : q.xy; vec4 t = texture(uTex, vec3(uv * 0.115, 5.0)); vec3 n = g;
#endif
  vec3 col = lin(vC.rgb) * (0.30 + 1.55 * t.r); float ao = vC.a * mix(0.40, 1.0, t.g); float gloss = 0.16;
  // de la mousse là où ça retient l'eau, surtout près du sol
  float mo = smoothstep(0.62, 0.92, n.y * 0.62 + texture(uTex, vec3(vP.xz * 0.045 + 0.3, 6.0)).g * 0.56 + (t.r - 0.45) * 0.4) * smoothstep(4.5, 0.0, vP.y) * smoothstep(-2.2, -1.2, vP.y); if (mo > 0.01) { vec4 m = texture(uTex, vec3(vP.xz * 0.55, 4.0)); vec3 mc = mix(vec3(0.020, 0.028, 0.009), vec3(0.085, 0.100, 0.028), m.r); float k = smoothstep(0.35, 0.65, mo + (m.r - 0.5) * 0.9); col = mix(col, mc, k * 0.85); gloss = mix(gloss, 0.03, k); ao *= mix(1.0, 0.5 + 0.5 * m.g, k); }
  float wet = smoothstep(1.5, 0.1, vP.y - uClip.z + (t.r - 0.5) * 1.3); col *= mix(1.0, 0.38, wet); gloss = mix(gloss, 0.75, wet);
  vec3 dif; vec3 sp; light(vP, g, n, v, ao, gloss, 0.20, dif, sp); vec3 c = col * dif + sp * (0.045 + 0.10 * wet);
  float line = smoothstep(0.16, 0.02, abs(vP.y - uClip.z - 0.03 - 0.04 * sin(uTime * 1.3 + vP.x * 0.9 + vP.z * 0.7))); c += uLakeC * line * 0.45 * env(vP).x;
  if (vP.y < uClip.z) c *= mix(vec3(0.15, 0.75, 0.70), vec3(0.0, 0.25, 0.26), clamp((uClip.z - vP.y) * 0.5, 0.0, 1.0));
  float nv = clamp(dot(n, v), 0.0, 1.0); c += uSkyC * pow(1.0 - nv, 4.0) * 0.18 * ao; o = leave(fog(c, vP), 1.0);
}
"""
    // ------------------------------------------------------------------ eau
    fun waterVs() = HEAD + "layout(location = 0) in vec2 aQ; uniform mat4 uVp; uniform vec3 uEye; uniform vec4 uClip; out vec3 vP; void main() { vP = vec3(uEye.x + aQ.x * 130.0, uClip.z, uEye.z + aQ.y * 130.0); gl_Position = uVp * vec4(vP, 1.0); }"
    fun waterFs(mirror: Boolean, near: Int) = HEAD + defs(false, mirror, near) + AIR + LIGHT + """
in vec3 vP; uniform sampler2DArray uTex; uniform sampler2D uMirror; uniform vec2 uView; out vec4 o;
void main() {
  vec3 e = uEye - vP; float d = length(e); vec3 v = e / d; vec2 p = vP.xz; float near = 1.0 / (1.0 + d * 0.030);
  vec4 a = texture(uTex, vec3(p * 0.085 + uTime * vec2(0.011, 0.007), 6.0)); vec4 b = texture(uTex, vec3(p.yx * 0.21 - uTime * vec2(0.016, -0.012), 6.0)); vec4 c4 = texture(uTex, vec3(p * 0.034 + uTime * 0.003, 6.0));
  vec2 s = (a.ba - 0.502) * 0.9 + (b.ba - 0.502) * 0.8 * near + (c4.ba - 0.502) * 0.5; vec3 n = normalize(vec3(s.x, 1.35, s.y)); float nv = clamp(dot(n, v), 0.0, 1.0); float fr = 0.05 + 0.95 * pow(1.0 - nv, 3.6);
  vec2 en = env(vP); float lace = smoothstep(0.62, 1.0, a.r * 0.62 + b.r * 0.48); float deep = smoothstep(0.30, 0.75, c4.g * 0.6 + a.g * 0.4);
  vec3 body = mix(vec3(0.006, 0.090, 0.100), vec3(0.012, 0.245, 0.245), deep) * (0.65 + 0.35 * en.x) + vec3(0.12, 0.62, 0.55) * lace * 0.30 * near; body *= 0.55 + 0.45 * pow(nv, 0.6);
  vec3 r = reflect(-v, n); vec3 sky = air(normalize(vec3(r.x, abs(r.y), r.z)));
#ifdef FINE
  vec2 uv = gl_FragCoord.xy * uView + s * vec2(0.055, 0.11) * (0.35 + 0.65 * near); vec3 m = texture(uMirror, clamp(uv, 0.002, 0.998)).rgb; m = m * m * (0.45 + 1.0 * m); sky = min(m * vec3(0.66, 0.92, 0.90), vec3(0.36, 0.52, 0.50));
#endif
  vec3 c = mix(body, sky, clamp(fr * 0.86, 0.0, 1.0));
  // les lampes proches font des paillettes dans les vagues
  ivec2 ce = ivec2(floor(p / CELL)) & (GRID - 1); uvec4 id = texelFetch(uCell, ce, 0); for (int i = 0; i < 2; i++) { uint k = id[i]; if (k == 255u) break; vec4 q = texelFetch(uLamp, ivec2(int(k), 0), 0); vec3 rgb = texelFetch(uLamp, ivec2(int(k), 1), 0).rgb; vec3 l = q.xyz - vP; float l2 = dot(l, l); float w = max(0.0, 1.0 - l2 / (q.w * q.w)); vec3 h = normalize(l * inversesqrt(l2) + v); c += rgb * w * (pow(max(dot(n, h), 0.0), 90.0) * 0.9 + 0.012); }
  { vec3 h = normalize(uKey + v); c += uKeyC * pow(max(dot(n, h), 0.0), 140.0) * 1.2 * en.y; }
  c *= mix(0.55, 1.0, weigh(vP, vec3(0.0, 1.0, 0.0))); o = leave(fog(c, vP), 1.0);
}
"""
    // ------------------------------------------------------------------ dinosaure
    private const val SKINNED = """
layout(location = 0) in vec3 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec4 aC; layout(location = 3) in vec4 aB; layout(location = 4) in vec4 aW; layout(location = 5) in vec4 aD;
uniform mat4 uVp; uniform mat4 uBone[$BONES];
mat4 bones() { vec3 w = aW.xyz / max(aW.x + aW.y + aW.z, 1e-3);  return uBone[int(aB.x * 255.0 + 0.5)] * w.x + uBone[int(aB.y * 255.0 + 0.5)] * w.y + uBone[int(aB.z * 255.0 + 0.5)] * w.z; }
"""
    fun dinoShadowVs() = HEAD + SKINNED + "void main() { gl_Position = uVp * bones() * vec4(aP, 1.0); }"
    /** [aN].w : à quel point la peau est cuirassée ; [aD] : la normale au repos et la sorte de matière. */
    fun dinoVs() = HEAD + SKINNED + """
out vec3 vP; out vec3 vN; out vec3 vO; out vec3 vNo; out vec4 vC; out float vPl; out mat3 vR; flat out float vK;
void main() { mat4 B = bones(); mat3 R = mat3(B); vec3 p = (B * vec4(aP, 1.0)).xyz; vP = p; vN = R * aN.xyz; vO = aP; vNo = aD.xyz; vC = aC; vPl = aN.w; vR = R; vK = floor(aD.w * 127.0 + 0.5); gl_Position = uVp * vec4(p, 1.0); }
"""
    fun dinoFs(soft: Boolean, fine: Boolean, near: Int) = HEAD + defs(soft, fine, near) + AIR + LIGHT + """
in vec3 vP; in vec3 vN; in vec3 vO; in vec3 vNo; in vec4 vC; in float vPl; in mat3 vR; flat in float vK; uniform sampler2DArray uTex; uniform vec4 uLook; uniform float uGlow; out vec4 o;
/** Une balafre de a à b, vue de côté : 1 au milieu. */
float scar(vec2 p, vec2 a, vec2 b, float w) { vec2 d = b - a; float t = clamp(dot(p - a, d) / dot(d, d), 0.0, 1.0); return smoothstep(w * (1.0 - 0.7 * abs(2.0 * t - 1.0)), 0.0, length(p - a - d * t)); }
void main() {
  vec3 g = normalize(vN); vec3 v = normalize(uEye - vP); vec3 base = lin(vC.rgb); vec3 dif; vec3 sp; float nv = clamp(dot(g, v), 0.0, 1.0);
  if (vK > 2.5 && vK < 3.5) { // l'œil : ambre, pupille en fente, et la lueur des lanternes au fond
    vec3 q = normalize(vC.rgb * 2.0 - 1.0); vec2 p = vec2(q.x, q.y) - (vO.x > 0.0 ? uLook.xy : uLook.zw); float r = length(p); float side = step(0.0, q.z); float an = atan(p.y, p.x);
    float fib = 0.5 + 0.5 * sin(an * 34.0 + 3.0 * sin(an * 7.0)); vec3 iris = mix(vec3(0.95, 0.50, 0.07), vec3(0.46, 0.13, 0.015), smoothstep(0.16, 0.74, r)) * (0.72 + 0.40 * fib);
    float slit = length(vec2(p.x / 0.135, p.y / 0.60)); float pup = smoothstep(1.12, 0.90, slit) * side; iris = mix(iris, vec3(1.25, 0.72, 0.16), smoothstep(1.9, 1.05, slit) * 0.55);
    vec3 col = mix(vec3(0.10, 0.045, 0.02), iris, smoothstep(0.82, 0.70, r) * side); col = mix(col, vec3(0.004, 0.003, 0.003), pup);
    light(vP, g, g, v, 0.9, 0.95, 0.45, dif, sp); vec3 c = col * (dif * 0.55 + vec3(0.42, 0.35, 0.26) * uGlow); c *= 1.0 - 0.60 * smoothstep(0.15, 0.62, q.y); vec2 h1 = q.xy - vec2(-0.24, 0.26); c += vec3(1.0, 0.84, 0.58) * smoothstep(0.13, 0.06, length(h1)) * 1.3 * side + sp * 0.30; o = leave(fog(c, vP), 1.0); return; }
  if (vK > 6.5) { // la langue : une chair mate, au grain fin, juste humide ; le dessous plus sombre
    vec4 t = texture(uTex, vec3(vO.x * 5.5, vO.z * 5.5, 7.0)); float top = smoothstep(-0.3, 0.5, vNo.y); vec3 n = normalize(g + vR * vec3(t.b - 0.502, 0.0, t.a - 0.502) * 0.45 * top); light(vP, g, n, v, vC.a, 0.42, 0.55, dif, sp);
    vec3 c = base * dif * mix(0.62, 0.78 + 0.42 * t.r, top) + min(sp, vec3(0.9)) * 0.055 * (0.5 + t.r); o = leave(fog(c, vP), 1.0); return; }
  if (vK > 5.5) { // dents, griffes, cornes : de l'os mat, strié dans la longueur
    float st = texture(uTex, vec3(vO.xz * 2.7 + vO.y * 0.4, 7.0)).r; light(vP, g, g, v, vC.a, 0.34, 0.35, dif, sp); vec3 c = base * dif * (0.62 + 0.62 * st) + sp * 0.035 + uSkyC * pow(1.0 - nv, 3.0) * 0.25 * vC.a * base; o = leave(fog(c, vP), 1.0); return; }
  if (vK > 3.5) { // la gueule : humide, sombre vers le fond
    float deep = smoothstep(3.0, 4.3, vO.z); vec4 t = texture(uTex, vec3(vO.xz * 1.9, 7.0)); vec3 n = normalize(g + vec3(t.b - 0.502, 0.0, t.a - 0.502) * 0.7); light(vP, g, n, v, vC.a, 0.55, 0.40, dif, sp); vec3 c = base * dif * (0.35 + 0.75 * deep) * (0.7 + 0.5 * t.r) + sp * 0.07 * deep; o = leave(fog(c, vP), 1.0); return; }
  // la peau : des écailles rugueuses, plus grosses et plus relevées sur le dos, posées sans étirement dans les trois plans
  vec3 w = abs(vNo); w = w * w * w * w; w /= w.x + w.y + w.z; float hd = smoothstep(2.0, 2.7, vO.z) * smoothstep(3.0, 3.7, vO.y); float f = mix(0.78, 1.25, hd); vec4 tx = texture(uTex, vec3(vO.zy * f, 7.0)); vec4 ty = texture(uTex, vec3(vO.xz * f, 7.0)); vec4 tz = texture(uTex, vec3(vO.xy * f, 7.0)); vec4 t = tx * w.x + ty * w.y + tz * w.z;
  vec2 sx = tx.ba - 0.502; vec2 sy = ty.ba - 0.502; vec2 sz = tz.ba - 0.502; vec3 dn = vec3(0.0, sx.y, sx.x) * w.x + vec3(sy.x, 0.0, sy.y) * w.y + vec3(sz.x, sz.y, 0.0) * w.z;
  float pl = clamp(vPl, 0.0, 1.0); float big = 1.0;
#ifdef FINE
  { vec4 bx = texture(uTex, vec3(vO.zy * f * 0.31 + 0.2, 7.0)); vec4 by = texture(uTex, vec3(vO.xz * f * 0.31 + 0.2, 7.0)); big = mix(1.0, mix(bx.g, by.g, w.y), pl); vec2 u = bx.ba - 0.502; vec2 k = by.ba - 0.502; dn += (vec3(0.0, u.y, u.x) * (w.x + w.z) + vec3(k.x, 0.0, k.y) * w.y) * 1.1 * pl; }
#endif
  // de grands plis de peau au cou et aux épaules
  float fold = 0.0; { float d = vO.y * 0.75 - vO.z + 0.10 * sin(vO.y * 5.0 + vO.x * 4.0); float zone = smoothstep(0.5, 1.2, vO.z) * smoothstep(2.35, 2.0, vO.z) * smoothstep(0.75, 0.2, abs(vNo.y)); float q = d * 21.0 + 1.5 * sin(d * 6.0); fold = zone * smoothstep(0.55, 1.0, sin(q)); dn += vec3(0.0, 0.75, -1.0) * cos(q) * 0.16 * zone; }
  // les cicatrices : une sur l'œil gauche, deux sur le museau, trois griffures au flanc
  float sc = 0.0; if (vO.x > 0.0) { sc = max(scar(vO.zy, vec2(3.40, 4.86), vec2(3.66, 3.98), 0.045), max(scar(vO.zy, vec2(0.75, 3.15), vec2(0.20, 2.35), 0.05), max(scar(vO.zy, vec2(0.98, 3.10), vec2(0.42, 2.25), 0.055), scar(vO.zy, vec2(1.20, 2.98), vec2(0.66, 2.20), 0.045)))); } else sc = max(scar(vO.zy, vec2(3.70, 4.62), vec2(4.18, 4.02), 0.050), scar(vO.zy, vec2(3.92, 4.62), vec2(4.32, 4.10), 0.040)); sc *= smoothstep(0.25, 0.60, abs(vNo.x));
  vec3 no = normalize(vNo + dn * 1.75 * (1.0 - 0.6 * sc)); vec3 n = normalize(vR * no); float ao = vC.a * mix(0.42, 1.0, t.g) * mix(0.62, 1.0, big) * (1.0 - 0.45 * fold);
  vec3 col = base * (0.62 + 1.15 * t.r) * mix(0.72, 1.0, big); col = mix(col, vec3(0.30, 0.17, 0.115) * (0.7 + 0.5 * t.r), sc * 0.72);
  light(vP, g, n, v, ao, 0.20, 0.22, dif, sp); vec3 c = col * dif + sp * 0.055 * t.r; c += uSkyC * pow(1.0 - clamp(dot(n, v), 0.0, 1.0), 3.0) * 0.55 * ao * (0.10 + base); o = leave(fog(c, vP), 1.0);
}
"""
    // ------------------------------------------------------------------ lueurs, flammes, poussière, rais
    fun fxVs() = HEAD + "layout(location = 0) in vec2 aQ; layout(location = 1) in vec4 aC; layout(location = 2) in vec4 aK; layout(location = 3) in vec4 aR; uniform mat4 uVp; uniform vec3 uRt; uniform vec3 uUp; uniform vec3 uEye; out vec2 vQ; out vec4 vK; out vec3 vP; flat out vec2 vT; void main() { float c = cos(aR.y); float s = sin(aR.y); vec2 q = vec2(aQ.x * aR.z, aQ.y); q = vec2(q.x * c - q.y * s, q.x * s + q.y * c); vQ = aQ; vK = aK; vT = vec2(aR.x, aR.w); vP = aC.xyz + (uRt * q.x + uUp * q.y) * aC.w; vec3 t = normalize(uEye - aC.xyz); gl_Position = uVp * vec4(vP + t * min(aC.w * 0.35, 0.6), 1.0); }"
    fun fxFs() = HEAD + AIR + """
in vec2 vQ; in vec4 vK; in vec3 vP; flat in vec2 vT; uniform sampler2DArray uTex; out vec4 o;
void main() { float r = length(vQ); float a = 0.0; float cover = 0.0; vec3 c = vK.rgb; float keep = 0.45;
  if (vT.x < 0.5) { a = max(0.0, 1.0 - r); a = a * a * (0.30 + 0.70 * a); }                                                    // halo
  else if (vT.x < 1.5) { vec2 q = vQ; float t = uTime * 7.0 + vT.y * 40.0; q.x += (0.10 * sin(t) + 0.06 * sin(t * 2.3 + 1.0)) * (q.y + 1.0) * 0.5; float w = 0.46 * sqrt(max(0.0, (q.y + 0.95) * 0.5)) * (1.0 - smoothstep(-0.2, 1.0, q.y)) * 1.35; float b = smoothstep(w, w * 0.25, abs(q.x)) * smoothstep(-0.95, -0.75, q.y); a = b; c = mix(vec3(1.0, 0.40, 0.09), vec3(1.0, 0.90, 0.58), smoothstep(0.1, 0.8, b)) * (1.3 + b); }   // flamme
  else if (vT.x < 2.5) { vec2 q = abs(vQ); a = exp(-r * r * 11.0) + 0.7 * max(0.0, 1.0 - q.x * 10.0) * (1.0 - q.y) * (1.0 - q.y) + 0.7 * max(0.0, 1.0 - q.y * 10.0) * (1.0 - q.x) * (1.0 - q.x); }   // étincelle
  else if (vT.x < 3.5) { a = smoothstep(1.0, 0.4, r) * 0.8; }                                                                  // luciole, goutte
  else if (vT.x < 4.5) { float n = texture(uTex, vec3(vQ * 0.16 + vT.y, 4.0)).r; a = smoothstep(1.0, 0.1, r + (n - 0.5) * 0.7); a *= a; cover = 1.0; keep = 1.0; c *= 0.6 + 0.8 * n; }            // poussière
  else if (vT.x < 5.5) { float n = texture(uTex, vec3(vQ * 0.09 + 0.31, 5.0)).r; float e = r + (n - 0.5) * 0.75 + 0.05 * sin(atan(vQ.y, vQ.x) * 2.0 + 0.7) + 0.05 * sin(atan(vQ.y, vQ.x) * 3.0 + 2.0) + 0.03 * sin(atan(vQ.y, vQ.x) * 7.0); a = smoothstep(0.70, 0.52, e); float lum = 0.75 + 0.5 * texture(uTex, vec3(vQ * 0.05 + 0.7, 6.0)).g; c *= lum; a = a * 1.0 + 0.16 * max(0.0, 1.0 - r); keep = 1.0; cover = 0.6 * smoothstep(0.70, 0.52, e); }   // le trou de la voûte
  else { float w = 1.0 - vQ.x * vQ.x; float s = texture(uTex, vec3(vQ.x * 0.13 + vT.y, vQ.y * 0.02 + uTime * 0.004, 6.0)).r; a = w * w * (0.35 + 0.9 * s) * smoothstep(-1.0, -0.2, vQ.y) * smoothstep(1.0, 0.9, vQ.y); keep = 0.7; }   // rai
  float z = length(vP - uEye); a *= vK.a; float f = exp(-pow(max(z - uFogP.x, 0.0) * uFogP.y * keep, 1.25)); a *= f; if (a < 0.003) discard; o = vec4(c * a, a * cover); }
"""
    // ------------------------------------------------------------------ fond et image finale
    const val QUAD_VS = "#version 300 es\nlayout(location = 0) in vec2 aQ; out vec2 vUv; void main() { vUv = aQ * 0.5 + 0.5; gl_Position = vec4(aQ, 0.0, 1.0); }"
    fun skyFs() = HEAD + AIR + "in vec2 vUv; uniform vec3 uFw; uniform vec3 uRt; uniform vec3 uUp; uniform vec2 uTan; out vec4 o; void main() { vec2 q = vUv * 2.0 - 1.0; o = leave(air(normalize(uFw + uRt * q.x * uTan.x + uUp * q.y * uTan.y)), 1.0); }"
    fun downFs() = HEAD + "in vec2 vUv; uniform sampler2D uT; uniform vec2 uPx; uniform float uCut; out vec4 o; void main() { vec3 a = texture(uT, vUv + uPx * vec2(-1.0, -1.0)).rgb + texture(uT, vUv + uPx * vec2(1.0, -1.0)).rgb + texture(uT, vUv + uPx * vec2(-1.0, 1.0)).rgb + texture(uT, vUv + uPx * vec2(1.0, 1.0)).rgb; a *= 0.25; float l = max(a.r, max(a.g, a.b)); o = vec4(a * smoothstep(uCut, 1.0, l), 1.0); }"
    fun blurFs() = HEAD + "in vec2 vUv; uniform sampler2D uT; uniform vec2 uD; out vec4 o; void main() { vec3 c = vec3(0.0); float w = 0.0; for (int i = -5; i <= 5; i++) { float k = exp(-float(i * i) / 11.0); c += texture(uT, vUv + uD * float(i)).rgb * k; w += k; } o = vec4(c / w, 1.0); }"
    fun finalFs(aa: Boolean) = HEAD + (if (aa) "#define AA\n" else "") + """
in vec2 vUv; uniform sampler2D uT; uniform sampler2D uG; uniform sampler2D uW; uniform vec2 uPx; uniform vec4 uFade; uniform float uAsp; uniform float uTime; out vec4 o;
void main() { vec3 c = texture(uT, vUv).rgb;
#ifdef AA
  { vec3 l = vec3(0.3, 0.6, 0.1); float a = dot(texture(uT, vUv + uPx * vec2(-1.0, -1.0)).rgb, l); float b = dot(texture(uT, vUv + uPx * vec2(1.0, -1.0)).rgb, l); float d = dot(texture(uT, vUv + uPx * vec2(-1.0, 1.0)).rgb, l); float e = dot(texture(uT, vUv + uPx * vec2(1.0, 1.0)).rgb, l); float m = dot(c, l); float lo = min(m, min(min(a, b), min(d, e))); float hi = max(m, max(max(a, b), max(d, e)));
    if (hi - lo > 0.04) { vec2 g = vec2(-((a + b) - (d + e)), (a + d) - (b + e)); g /= (min(abs(g.x), abs(g.y)) + 0.03); g = clamp(g, -6.0, 6.0) * uPx; vec3 p = 0.5 * (texture(uT, vUv + g * -0.1667).rgb + texture(uT, vUv + g * 0.1667).rgb); vec3 q = p * 0.5 + 0.25 * (texture(uT, vUv + g * -0.5).rgb + texture(uT, vUv + g * 0.5).rgb); float k = dot(q, l); c = k < lo || k > hi ? p : q; } }
#endif
  vec3 g = texture(uG, vUv).rgb; vec3 w = texture(uW, vUv).rgb; c += (g * 0.38 + w * 0.42) * (1.0 - c * 0.6); vec2 q = (vUv - 0.5) * vec2(min(1.0, uAsp), min(1.0, 1.0 / uAsp)); c *= 1.0 - 0.85 * dot(q, q);
  // étalonnage : ombres bleu canard, lumières de miel, une courbe douce
  float l = dot(c, vec3(0.3, 0.6, 0.1)); c = mix(c, c * c * (3.0 - 2.0 * c), 0.30); c += vec3(-0.006, 0.006, 0.012) * (1.0 - smoothstep(0.0, 0.40, l)); c *= mix(vec3(1.0), vec3(1.04, 1.0, 0.94), smoothstep(0.35, 0.9, l)); c = mix(vec3(l), c, 1.04);
  c = mix(c, uFade.rgb, uFade.a); float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy + floor(uTime * 24.0) * 5.588, vec2(0.06711056, 0.00583715)))); o = vec4(c + (n - 0.5) * 0.016, 1.0); }
"""
    // ------------------------------------------------------------------ la mascotte dans cette lumière
    /** Son programme habituel, avec la lumière du lieu : une lampe chaude dont la place change, l'ombre froide de la grotte, et moins de vernis. */
    val HERO_FRAG: String by lazy {
        fun String.sub(a: String, b: String): String { check(contains(a)) { "mascot shader changed: $a" }; return replace(a, b) }
        MascotShaders.FRAG.sub("uniform float uZombie;", "uniform float uZombie; uniform vec4 uSunL; uniform vec4 uSunC; uniform vec4 uSkyA; uniform vec4 uGndA; uniform vec4 uRimL; uniform vec4 uRimA;")
            .sub("vec3 L = normalize(vec3(0.42, 0.80, 0.62));", "vec3 L = uSunL.xyz; gloss *= uSunL.w;")
            .sub("vec3 amb = mix(vec3(0.74, 0.60, 0.70), vec3(0.70, 0.67, 0.74), up);", "vec3 amb = mix(uGndA.rgb, uSkyA.rgb, up);")
            .sub("vec3 lit = amb * ao + vec3(0.45, 0.41, 0.38) * dif * mix(0.75, 1.0, ao);", "vec3 lit = amb * ao + uSunC.rgb * dif * mix(0.75, 1.0, ao);")
            .sub("col = mix(col, vC.rgb, lamp * (1.0 - uSkin));", "col += uRimA.rgb * pow(1.0 - nv, 2.2) * clamp(dot(N, uRimL.xyz) + 0.30, 0.0, 1.0) * mix(0.4, 1.0, ao); col = mix(col, vC.rgb, lamp * (1.0 - uSkin));")
            .sub("deep * (0.62 + 0.42 * up)", "deep * (amb * 0.55 + uSunC.rgb * 0.45)").sub("alb * (0.86 + 0.16 * dif)", "alb * (amb * 0.75 + uSunC.rgb * (0.35 + 0.40 * dif))")
            .sub("col += vec3(0.16, 0.03, 0.12) * clamp(-N.y, 0.0, 1.0)", "col += vec3(0.10, 0.05, 0.05) * clamp(-N.y, 0.0, 1.0)")
    }
}
