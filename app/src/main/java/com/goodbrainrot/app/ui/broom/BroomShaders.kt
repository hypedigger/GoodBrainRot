package com.goodbrainrot.app.ui.broom

// ===========================================================================
// « Balai volant » — shaders (OpenGL ES 3.0).
//
// La nuit est bleue, les bougies sont chaudes. Une seule lumière porte des ombres (la lune, à travers de hautes fenêtres quand on
// est dedans) ; les bougies éclairent chaque point par une petite table rangée le long du vol : quatre par endroit, autant qu'on
// veut en tout. Tout est mat, avec du grain. L'alpha de l'image porte le flou de profondeur.
// ===========================================================================
internal object BroomShaders {
    const val CELLS = 64; const val CELL = 2.5f; const val PER = 4
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp sampler2DShadow;\nprecision highp sampler2DArray;\n"

    private const val AIR = """
uniform vec3 uEye; uniform vec3 uFogA; uniform vec3 uFogB; uniform vec4 uFogP; uniform vec4 uMoon; uniform vec3 uMoonC; uniform vec4 uFocus; uniform vec3 uCoc;
/** L'air dans une direction : bas, haut, et la lueur autour de la lune. */
vec3 air(vec3 r) { vec3 c = mix(uFogA, uFogB, smoothstep(-0.30, 0.55, r.y)); float m = max(dot(r, uMoon.xyz), 0.0); return c + uMoonC * (pow(m, 5.0) * 0.20 + pow(m, 32.0) * 0.32) * uMoon.w; }
vec3 fog(vec3 c, vec3 p) { vec3 e = p - uEye; float d = length(e); float f = 1.0 - exp(-pow(max(d - uFogP.x, 0.0) * uFogP.y, 1.35)); float low = exp(-max(p.y - uFogP.w, 0.0) * 0.75) * uFogP.z * smoothstep(4.0, 16.0, d); return mix(c, air(e / d), clamp(f + low * (1.0 - f), 0.0, 1.0)); }
float coc(vec3 p) { float d = dot(p - uEye, uFocus.xyz) - uFocus.w; return clamp(d > 0.0 ? (d - uCoc.x) * uCoc.y : (-d - uCoc.x * 0.8) * uCoc.z, 0.0, 1.0); }
vec3 tone(vec3 c) { c *= 0.92; float l = dot(c, vec3(0.25, 0.62, 0.13)); c = mix(vec3(l), c, mix(1.06, 0.72, smoothstep(0.6, 3.0, l))); c = (c * (2.35 * c + 0.05)) / (c * (2.25 * c + 0.62) + 0.13); return pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2)); }
float hash1(vec2 p) { return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715)))); }
vec4 leave(vec3 c, float a) { return vec4(tone(c) + (hash1(gl_FragCoord.xy) - 0.5) / 200.0, a); }
vec3 lin(vec3 c) { return c * c * (0.30 + 0.70 * c); }
"""
    private const val DEFORM = """
uniform float uTime; uniform vec4 uBend; uniform int uKind;
vec3 turn(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }
void bend(inout vec3 p, inout vec3 n, float k, float ph) {
  if (uKind == 1) { float w = uTime * 9.0 + ph * 6.2832; float a = (0.42 + 0.78 * sin(w - k * 1.1) + 0.10 * sin(w * 2.0 - k * 2.6)) * min(k * 1.6, 1.0); p.y -= 0.10 * sin(w - 0.5); p.x += 0.03 * k * cos(w); float s = p.z < 0.0 ? -1.0 : 1.0; float c = cos(a); float d = sin(a) * s; p.yz = vec2(p.y * c + p.z * d, p.z * c - p.y * d); n.yz = vec2(n.y * c + n.z * d, n.z * c - n.y * d); }
  else if (uKind == 2) { float a = k * k; p.x += a * 0.22 * sin(uTime * 1.1 + ph * 6.2832 + p.y * 0.35); p.z += a * 0.14 * cos(uTime * 0.9 + ph * 9.0 + p.y * 0.3); }
  else if (uKind == 3) { float a = 1.0 + 0.022 * sin(uTime * 1.6 + ph * 6.2832) * k; p.xz *= a; p.y *= 2.0 - a; }
  else if (uKind == 4) { float a = (0.20 + 0.60 * sin(uTime * 2.1 + ph * 6.2832 - k * 0.9)) * k; float s = p.z < 0.0 ? -1.0 : 1.0; float c = cos(a); float d = sin(a) * s; p.yz = vec2(p.y * c + p.z * d, p.z * c - p.y * d); n.yz = vec2(n.y * c + n.z * d, n.z * c - n.y * d); }
  else if (uKind == 5) { p.y += k * k * 0.05 * sin(uTime * 17.0 + p.z * 31.0) + k * k * uBend.x; p.z += k * k * (0.03 * sin(uTime * 13.0 + p.y * 29.0) + uBend.y); }
  else if (uKind == 7) { float a = uBend.x * smoothstep(0.14, 0.60, p.y) * (1.0 - smoothstep(0.17, 0.42, p.x)); float c = cos(a); float s = sin(a); vec2 q = p.xy - vec2(-0.17, 0.14); p.xy = vec2(-0.17, 0.14) + vec2(q.x * c - q.y * s, q.x * s + q.y * c); n.xy = vec2(n.x * c - n.y * s, n.x * s + n.y * c);
    a = (p.z > 0.0 ? uBend.y : uBend.z) * smoothstep(0.06, -0.42, p.y); c = cos(a); s = sin(a); q = p.xy - vec2(0.02, 0.0); p.xy = vec2(0.02, 0.0) + vec2(q.x * c - q.y * s, q.x * s + q.y * c); n.xy = vec2(n.x * c - n.y * s, n.x * s + n.y * c); }
  else if (uKind == 6) { float a = uBend.x * k; float c = cos(a); float s = sin(a); vec2 q = p.xy - uBend.zw; p.xy = uBend.zw + vec2(q.x * c - q.y * s, q.x * s + q.y * c); n.xy = vec2(n.x * c - n.y * s, n.x * s + n.y * c); a = uBend.y * k; c = cos(a); s = sin(a); float y = p.y - uBend.w; p.yz = vec2(uBend.w + y * c - p.z * s, y * s + p.z * c); }
}
"""
    private const val VERT_IN = """
layout(location = 0) in vec3 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec2 aUv; layout(location = 3) in vec4 aC; layout(location = 4) in vec4 aM;
layout(location = 5) in vec4 iPos; layout(location = 6) in vec4 iRot; layout(location = 7) in vec4 iTint; layout(location = 8) in vec3 iFx;
"""
    /** Exemplaires d'un même objet : place, taille, rotation, teinte, étirement en hauteur, décalage du mouvement, lueur. */
    fun solidVs() = HEAD + VERT_IN + DEFORM + """
uniform mat4 uVp; out vec3 vP; out vec3 vN; out vec2 vUv; out vec4 vC; out vec3 vM; flat out float vL; flat out float vFade;
void main() {
  vec3 p = aP; vec3 n = aN.xyz; bend(p, n, max(aN.w, 0.0), iFx.y); p.y *= iFx.x; n.y /= iFx.x; p = turn(iRot, p * iPos.w) + iPos.xyz;
  vP = p; vN = turn(iRot, n); vUv = vec2(aUv.x, aUv.y); vC = vec4(aC.rgb * mix(vec3(1.0), iTint.rgb, aM.y), aC.a); vM = vec3(aM.z * (1.0 + max(iFx.z, 0.0)), aM.w, iFx.z); vL = floor(aM.x * 255.0 + 0.5); vFade = iTint.a * 2.03; gl_Position = uVp * vec4(p, 1.0);
}
"""
    fun shadowVs() = HEAD + VERT_IN + DEFORM + "uniform mat4 uVp; void main() { vec3 p = aP; vec3 n = aN.xyz; bend(p, n, max(aN.w, 0.0), iFx.y); p.y *= iFx.x; gl_Position = uVp * vec4(turn(iRot, p * iPos.w) + iPos.xyz, 1.0); }"
    fun shadowFs() = HEAD + "void main() {}"
    /** La cape : une toile dont les points sont calculés à chaque image. */
    fun capeVs() = HEAD + """
layout(location = 0) in vec3 aP; layout(location = 1) in vec3 aN; layout(location = 2) in vec2 aUv;
uniform mat4 uVp; out vec3 vP; out vec3 vN; out vec2 vUv; out vec4 vC; out vec3 vM; flat out float vL; flat out float vFade;
void main() { vP = aP; vN = aN; vUv = aUv; vC = vec4(1.0); vM = vec3(0.0, 0.10, 0.0); vL = 2.0; vFade = 1.0; gl_Position = uVp * vec4(aP, 1.0); }
"""
    fun capeShadowVs() = HEAD + "layout(location = 0) in vec3 aP; uniform mat4 uVp; void main() { gl_Position = uVp * vec4(aP, 1.0); }"

    fun solidFs(soft: Boolean, fine: Boolean, lamps: Int, cape: Boolean) = HEAD + (if (soft) "#define SOFT\n" else "") + (if (fine) "#define FINE\n" else "") + (if (cape) "#define CAPE\n" else "") + "#define LAMPS $lamps\n#define CELLS $CELLS\n#define CELL ${CELL}\n" + AIR + """
in vec3 vP; in vec3 vN; in vec2 vUv; in vec4 vC; in vec3 vM; flat in float vL; flat in float vFade;
uniform sampler2DArray uTex; uniform highp sampler2D uLamp; uniform sampler2DShadow uShT; uniform mat4 uSh; uniform vec3 uShP;
uniform vec3 uKey; uniform vec3 uKeyC; uniform vec3 uSkyC; uniform vec3 uGndC; uniform vec4 uRim; uniform vec4 uWin; uniform vec4 uHeroL; uniform vec3 uHeroC; uniform vec4 uGlowAt; uniform vec3 uGlowC; uniform vec4 uFlash; uniform vec4 uBack; uniform float uTime;
out vec4 o;
float shade(vec3 p, vec3 n) {
  vec4 s = uSh * vec4(p + n * uShP.y, 1.0); vec3 c = s.xyz * 0.5 + 0.5; vec2 e = abs(s.xy); float edge = 1.0 - smoothstep(0.84, 0.99, max(e.x, e.y)); if (edge <= 0.0 || c.z > 1.0) return 1.0; float t = uShP.x; float a = 0.0;
#ifdef SOFT
  float r = hash1(gl_FragCoord.xy) * 6.2832; float cr = cos(r); float sr = sin(r); mat2 m = mat2(cr, sr, -sr, cr) * t * 2.2;
  a += texture(uShT, vec3(c.xy + m * vec2(-0.33, -0.94), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(0.94, -0.33), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(0.20, 0.57), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(-0.57, 0.20), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(0.05, 0.02), c.z)); a *= 0.2;
#else
  a = texture(uShT, vec3(c.xy, c.z));
#endif
  return mix(1.0, a, edge);
}
/** Hautes fenêtres en arc, derrière nous : la lune n'entre que par leurs carreaux. */
float panes(vec3 p) {
  float k = (uWin.x - p.z) / max(uKey.z, 0.1); vec2 q = p.xy + uKey.xy * k; float soft = 0.05 + 0.012 * k; float w = uWin.y; float x = q.x - w * floor(q.x / w + 0.5); float y = q.y - uWin.z; float hw = w * 0.30; float top = 4.6 + 2.3 * sqrt(max(0.0, 1.0 - x * x / (hw * hw)));
  float a = smoothstep(hw, hw - soft * 2.0, abs(x)) * smoothstep(-3.2, -3.2 + soft * 3.0, y) * smoothstep(top, top - soft * 3.0, y);
  float bar = smoothstep(0.03, 0.05 + soft, abs(abs(x) - hw * 0.34)) * smoothstep(0.03, 0.05 + soft, abs(fract(y / 1.55) - 0.5) * 1.55); return a * mix(0.22, 1.0, bar);
}
#ifdef CAPE
float h2(vec2 p) { return fract(sin(dot(p, vec2(12.99, 78.23))) * 43758.5); }
/** Les pièces cousues : une couleur et un motif chacune, un fil clair au bord. */
vec3 patches(vec2 uv, out float seam) {
  vec2 q = uv * vec2(6.0, 7.0); q.x += 0.10 * sin(q.y * 2.3); q.y += 0.10 * sin(q.x * 2.9 + 1.0); float row = floor(q.y); q.x += 0.45 * mod(row, 2.0) + 0.3 * h2(vec2(row, 3.0)); vec2 id = floor(q); vec2 f = fract(q); float h = h2(id); float g = h2(id + 7.7);
  vec3 c = h < 0.20 ? vec3(0.13, 0.30, 0.38) : h < 0.38 ? vec3(0.42, 0.17, 0.33) : h < 0.54 ? vec3(0.78, 0.50, 0.16) : h < 0.70 ? vec3(0.62, 0.22, 0.13) : h < 0.86 ? vec3(0.19, 0.20, 0.42) : vec3(0.36, 0.44, 0.24); vec3 d = mix(c, vec3(0.92, 0.80, 0.58), 0.55);
  if (g < 0.22) c = mix(c, d, smoothstep(0.30, 0.36, abs(fract(f.x * 4.0) - 0.5)) * 0.65);
  else if (g < 0.44) { vec2 k = fract(f * 3.0) - 0.5; c = mix(c, d, smoothstep(0.24, 0.17, length(k)) * 0.8); }
  else if (g < 0.58) c = mix(c, d, (step(0.5, fract(f.x * 3.0)) * 0.3 + step(0.5, fract(f.y * 3.0)) * 0.3));
  vec2 e = min(f, 1.0 - f); float m = min(e.x, e.y); seam = smoothstep(0.0, 0.045, m); float along = e.x < e.y ? f.y : f.x; float st = smoothstep(0.018, 0.008, abs(m - 0.085)) * step(0.35, fract(along * 7.0)); c = mix(c, vec3(0.90, 0.80, 0.62), st * 0.85);
  float hem = smoothstep(0.952, 0.958, uv.y); return mix(c, vec3(0.80, 0.55, 0.20), hem);
}
#endif
void main() {
  if (vFade < 0.99 && vFade < hash1(gl_FragCoord.xy)) discard;
  vec3 g = normalize(vN); vec3 v = normalize(uEye - vP);
#ifdef CAPE
  if (!gl_FrontFacing) g = -g;
#endif
  // la vapeur : ni grain ni reflet ; la lumière l'enveloppe et la traverse, son bord s'effiloche dans l'air
  if (vL > 8.5) {
    vec2 dr = vec2(uTime * 0.006, 0.0); float q1 = texture(uTex, vec3(vP.xy * 0.13 + vP.z * 0.05 + dr, 4.0)).r; float q2 = texture(uTex, vec3(vP.zy * 0.31 + vP.x * 0.11 - dr, 4.0)).r; float q3 = texture(uTex, vec3(vP.xz * 0.62 + vP.y * 0.2, 4.0)).r; float f = q1 * 0.45 + q2 * 0.33 + q3 * 0.22 - 0.5;
    vec3 n = normalize(g + vec3(q1 - 0.5, (q2 - 0.5) * 0.8, q3 - 0.5) * 1.1); float nv = clamp(dot(g, v), 0.0, 1.0); float edge = smoothstep(0.0, 0.62, nv + f * 0.85); if (edge < hash1(gl_FragCoord.xy) * 0.38) discard;
    float wrap = clamp(dot(n, uKey) * 0.5 + 0.5, 0.0, 1.0); float back = clamp(dot(n, uMoon.xyz) * 0.5 + 0.5, 0.0, 1.0); float thru = pow(max(dot(-v, uMoon.xyz), 0.0), 3.0) * (1.0 - nv * 0.7); float up = vC.a;
    vec3 c = mix(uGndC, uSkyC, n.y * 0.5 + 0.5) * mix(0.34, 0.86, up) + uKeyC * wrap * wrap * 0.27 * mix(0.12, 1.0, up * up) + uMoonC * (back * back * 0.40 * up + thru * 1.3); c *= 0.92 + 0.35 * f;
    { vec3 d = uGlowAt.xyz - vP; float l2 = dot(d, d); float w = max(0.0, 1.0 - l2 / (uGlowAt.w * uGlowAt.w)); c += uGlowC * w * w / (1.2 + 0.8 * l2) * 0.22; }
    int cell = int(floor(vP.x / CELL)) & (CELLS - 1); for (int i = 0; i < 2; i++) { vec4 q = texelFetch(uLamp, ivec2(cell, i * 2), 0); if (q.w <= 0.0) break; vec3 k = texelFetch(uLamp, ivec2(cell, i * 2 + 1), 0).rgb; vec3 d = q.xyz - vP; float l2 = dot(d, d); float w = max(0.0, 1.0 - l2 / (q.w * q.w)); c += k * w * w / (0.8 + 0.7 * l2) * 0.22; }
    vec3 mist = (uFogA * 1.25 + uSkyC * 0.22) + uMoonC * thru * 0.7; c = mix(mist, c, smoothstep(0.0, 0.75, edge) * mix(0.45, 1.0, smoothstep(-1.3, 0.6, vP.y))); o = leave(fog(c, vP), max(coc(vP), 0.10 + 0.25 * (1.0 - edge))); return;
  }
  vec4 t = texture(uTex, vec3(vUv, vL)); vec3 n = g;
#ifdef FINE
  { vec3 dx = dFdx(vP); vec3 dy = dFdy(vP); vec2 ux = dFdx(vUv); vec2 uy = dFdy(vUv); vec3 px = cross(dy, g); vec3 py = cross(g, dx); vec3 tu = px * ux.x + py * uy.x; vec3 tv = px * ux.y + py * uy.y; float k = max(dot(tu, tu), dot(tv, tv)); if (k > 1e-16) { vec2 b = (t.ba - 0.502) * 2.0; n = normalize(g + (tu * b.x + tv * b.y) * inversesqrt(k) * (vL > 7.5 ? 0.22 : 1.15)); } }
#endif
  vec3 col = lin(vC.rgb); float seam = 1.0;
#ifdef CAPE
  col = lin(patches(vUv * 0.5, seam) * 1.02); if (!gl_FrontFacing) col = lin(vec3(0.36, 0.13, 0.20));
#endif
  col *= 0.42 + 1.16 * t.r; float ao = vC.a * mix(0.55, 1.0, t.g) * mix(0.55, 1.0, seam); float nv = clamp(dot(n, v), 0.0, 1.0); float gloss = vM.y;
  // la lune (ou la grande lumière du lieu), son ombre, ses carreaux
  float kl = dot(n, uKey); float sh = kl > -0.25 ? shade(vP, g) : 0.0; float win = mix(1.0, panes(vP), uWin.w); float direct = clamp((kl + 0.22) / 1.22, 0.0, 1.0); vec3 key = uKeyC * direct * direct * sh * win;
  vec3 amb = mix(uGndC, uSkyC, n.y * 0.5 + 0.5) * ao; vec3 c = col * (amb + key * mix(ao, 1.0, 0.5)); vec3 h = normalize(uKey + v); float a = mix(0.75, 0.22, gloss); float a2 = a * a * a * a; float nh = max(dot(n, h), 0.0); float dd = nh * nh * (a2 - 1.0) + 1.0; c += key * min(a2 / (3.14 * dd * dd), 6.0) * 0.045;
  // les bougies d'ici
  int cell = int(floor(vP.x / CELL)) & (CELLS - 1); vec3 warm = vec3(0.0); vec3 spec = vec3(0.0);
  for (int i = 0; i < LAMPS; i++) {
    vec4 q = texelFetch(uLamp, ivec2(cell, i * 2), 0); if (q.w <= 0.0) break; vec3 k = texelFetch(uLamp, ivec2(cell, i * 2 + 1), 0).rgb; vec3 d = q.xyz - vP; float l2 = dot(d, d); float w = max(0.0, 1.0 - l2 / (q.w * q.w)); if (w <= 0.0) continue; w = w * w / (0.30 + 0.55 * l2); d *= inversesqrt(l2 + 1e-4);
    float nl = clamp((dot(n, d) + 0.30) / 1.30, 0.0, 1.0); warm += k * w * nl * nl; vec3 hv = normalize(d + v); spec += k * w * pow(max(dot(n, hv), 0.0), mix(9.0, 110.0, gloss)) * step(0.0, dot(g, d));
  }
  // la lanterne du balai
  { vec3 d = uGlowAt.xyz - vP; float l2 = dot(d, d); float w = max(0.0, 1.0 - l2 / (uGlowAt.w * uGlowAt.w)); w = w * w / (0.35 + 0.7 * l2); d *= inversesqrt(l2 + 1e-4); float nl = clamp((dot(n, d) + 0.35) / 1.35, 0.0, 1.0); warm += uGlowC * w * nl * nl; }
  c += col * warm * mix(ao, 1.0, 0.35) + spec * (0.03 + 0.22 * gloss * gloss) * ao;
  // un liseré froid détache les formes du fond ; le héros a en plus sa lumière à lui
  float fr = pow(1.0 - nv, 3.0); c += uRim.rgb * fr * ao * (0.35 + 0.65 * clamp(dot(n, vec3(0.35, 0.80, -0.48)), 0.0, 1.0)) * (0.12 + col);
  if (uHeroL.w > 0.0) { float l = clamp((dot(n, uHeroL.xyz) + 0.45) / 1.45, 0.0, 1.0); c += col * uHeroC * l * l * mix(ao, 1.0, 0.3) * uHeroL.w; vec3 hh = normalize(uHeroL.xyz + v); c += uHeroC * pow(max(dot(n, hh), 0.0), mix(12.0, 260.0, gloss)) * (0.02 + 0.9 * gloss * gloss) * uHeroL.w; c += uRim.rgb * pow(1.0 - nv, 2.2) * clamp(dot(n, normalize(vec3(-0.45, 0.55, -0.7))) + 0.25, 0.0, 1.0) * 1.7; }
  c += lin(vC.rgb) * vM.x * 5.2 * (0.75 + 0.5 * t.r); if (uFlash.a > 1.0) { if (mod(floor(gl_FragCoord.x) + floor(gl_FragCoord.y), 2.0) > 0.5) discard; c = uFlash.rgb * (0.16 + 1.15 * dot(c, vec3(0.3, 0.55, 0.15)) + 1.5 * fr); } else c = mix(c, uFlash.rgb, uFlash.a * (0.25 + 0.75 * fr));
  if (vM.z < 0.0) { float e = 1.0 - nv; c += vec3(1.0, 0.56, 0.20) * -vM.z * (e * e * e * (0.25 + 0.75 * clamp(n.y * 0.6 + 0.6, 0.0, 1.0)) * 1.1 + 0.16 * col); }
  float back = uHeroL.w > 0.0 ? 0.0 : smoothstep(uBack.x, uBack.x - 1.6, vP.z) * uBack.y; { float l = dot(c, vec3(0.25, 0.62, 0.13)); c = mix(c, mix(vec3(l), c, 0.62 + 0.34 * smoothstep(0.0, 0.10, c.r - c.b)) * 0.78 + (uFogA + uFogB) * 0.14, back); }
  o = leave(fog(c, vP), max(coc(vP), back * uBack.z));
}
"""

    // ------------------------------------------------------------------ rayons de lumière
    /** Un rai : un ruban qui se tourne vers l'œil autour de son axe, plein de poussière. */
    fun beamVs() = HEAD + "layout(location = 0) in vec2 aQ; layout(location = 1) in vec4 aA; layout(location = 2) in vec4 aB; layout(location = 3) in vec4 aK; uniform mat4 uVp; uniform vec3 uEye; out vec2 vQ; out vec4 vK; out vec3 vP; flat out float vS; void main() { float t = aQ.y * 0.5 + 0.5; vec3 c = mix(aA.xyz, aB.xyz, t); vec3 d = normalize(aB.xyz - aA.xyz); vec3 s = normalize(cross(d, uEye - c)); float w = mix(aA.w, aB.w, t); vQ = vec2(aQ.x, t); vK = aK; vS = aA.x * 0.37 + aA.z; vP = c + s * aQ.x * w; gl_Position = uVp * vec4(vP, 1.0); }"
    fun beamFs() = HEAD + AIR + """
in vec2 vQ; in vec4 vK; in vec3 vP; flat in float vS; uniform float uTime; uniform sampler2DArray uTex; out vec4 o;
void main() { float e = 1.0 - vQ.x * vQ.x; float s = texture(uTex, vec3(vQ.x * 0.09 + vS, vQ.y * 0.04 + uTime * 0.004, 4.0)).r; float d = texture(uTex, vec3(vP.xy * 0.045 + vec2(uTime * 0.006, -uTime * 0.004), 4.0)).r; float a = e * e * smoothstep(0.0, 0.10, vQ.y) * pow(1.0 - vQ.y, 1.4) * (0.35 + 1.3 * smoothstep(0.30, 0.72, s)) * (0.5 + d); float z = length(vP - uEye); a *= vK.a * smoothstep(1.5, 5.0, z) * exp(-pow(max(z - uFogP.x, 0.0) * uFogP.y * 0.7, 1.3));
  o = vec4(vK.rgb * a, 0.0); }
"""
    // ------------------------------------------------------------------ lueurs, flammes, étincelles, poussière
    fun fxVs() = HEAD + "layout(location = 0) in vec2 aQ; layout(location = 1) in vec4 aC; layout(location = 2) in vec4 aK; layout(location = 3) in vec4 aR; uniform mat4 uVp; uniform vec3 uRt; uniform vec3 uUp; out vec2 vQ; out vec4 vK; out vec3 vP; flat out vec2 vT; void main() { float c = cos(aR.y); float s = sin(aR.y); vec2 q = vec2(aQ.x * aR.z, aQ.y); q = vec2(q.x * c - q.y * s, q.x * s + q.y * c); vQ = aQ; vK = aK; vT = vec2(aR.x, aR.w); vP = aC.xyz + (uRt * q.x + uUp * q.y) * aC.w; gl_Position = uVp * vec4(vP, 1.0); }"
    fun fxFs() = HEAD + AIR + """
in vec2 vQ; in vec4 vK; in vec3 vP; flat in vec2 vT; uniform float uTime; uniform sampler2D uSign; out vec4 o;
void main() { float r = length(vQ); float a = 0.0; float cover = 0.0; vec3 c = vK.rgb;
  if (vT.x < 0.5) { a = max(0.0, 1.0 - r); a = a * a * (0.35 + 0.65 * a); }                                                   // halo
  else if (vT.x < 1.5) { vec2 q = vQ; float t = uTime * 7.0 + vT.y * 40.0; q.x += (0.10 * sin(t) + 0.06 * sin(t * 2.3 + 1.0)) * (q.y + 1.0) * 0.5; float w = 0.46 * sqrt(max(0.0, (q.y + 0.95) * 0.5)) * (1.0 - smoothstep(-0.2, 1.0, q.y)) * 1.35; float b = smoothstep(w, w * 0.25, abs(q.x)) * smoothstep(-0.95, -0.75, q.y); a = b; c = mix(vec3(1.0, 0.36, 0.07), vec3(1.0, 0.86, 0.50), smoothstep(0.1, 0.8, b)) * (1.3 + b); c = mix(c, vec3(0.25, 0.35, 1.0), smoothstep(-0.55, -0.95, q.y) * 0.5); }   // flamme
  else if (vT.x < 2.5) { vec2 q = abs(vQ); a = exp(-r * r * 11.0) + 0.7 * max(0.0, 1.0 - q.x * 10.0) * (1.0 - q.y) * (1.0 - q.y) + 0.7 * max(0.0, 1.0 - q.y * 10.0) * (1.0 - q.x) * (1.0 - q.x); }   // étincelle
  else if (vT.x < 3.5) { a = smoothstep(1.0, 0.55, r) * 0.8; }                                                                 // poussière, luciole
  else if (vT.x < 4.5) { a = smoothstep(1.0, 0.0, r); a *= a; cover = 0.55; }                                                  // fumée, brume
  else if (vT.x > 6.5) { vec2 q = vQ * 1.36; vec2 u = vec2((clamp(q.x, -0.99, 0.99) * 0.5 + 0.5 + vT.y) / 5.0, 0.5 - q.y * 0.5); vec2 g = max(abs(q.x), abs(q.y)) < 1.0 ? texture(uSign, u).rg : vec2(0.0); float disc = smoothstep(1.0, 0.80, r); float back = disc * 0.66; a = 1.0; c = mix(vec3(0.05, 0.07, 0.17) * back + c * g.g * 0.38 * disc, vec3(1.0, 0.96, 0.84), g.r); cover = mix(back, 1.0, g.r); if (cover < 0.004) discard; }   // signe
  else if (vT.x < 5.5) { a = smoothstep(0.10, 0.0, abs(r - 0.88)) * 0.9 + 0.10 * smoothstep(0.4, 0.95, r) * step(r, 0.95); }     // onde
  else { float e = smoothstep(0.99, 0.95, r); float rim = pow(clamp(r, 0.0, 1.0), 5.0); vec2 q = vQ - vec2(-0.36, 0.42); float sp = smoothstep(0.26, 0.05, length(q * vec2(1.0, 1.5))); vec3 ir = 0.55 + 0.45 * cos(vec3(0.0, 2.1, 4.2) + r * 5.0 + vQ.x * 2.0 + uTime * 0.7); a = e; c = mix(vK.rgb, ir, 0.45) * (0.05 + 0.75 * rim) + vec3(0.9) * sp * 0.7 + vec3(0.25) * smoothstep(0.35, 0.05, length(vQ - vec2(0.38, -0.45))); cover = 0.06; }   // bulle
  float z = length(vP - uEye); a *= vK.a; if (vT.x < 3.6 || (vT.x > 4.5 && vT.x < 6.5)) a *= mix(1.0, exp(-pow(max(z - uFogP.x, 0.0) * uFogP.y * 0.62, 1.3)), 0.9); if (a < 0.003) discard; o = vec4(c * a, a * cover); }
"""
    // ------------------------------------------------------------------ fond : brume, étoiles, grande lune
    const val QUAD_VS = "#version 300 es\nlayout(location = 0) in vec2 aQ; out vec2 vUv; void main() { vUv = aQ * 0.5 + 0.5; gl_Position = vec4(aQ, 0.0, 1.0); }"
    fun skyFs() = HEAD + AIR + """
in vec2 vUv; uniform vec3 uFw; uniform vec3 uRt; uniform vec3 uUp; uniform vec2 uTan; uniform float uTime; uniform vec2 uStars; uniform sampler2DArray uTex; out vec4 o;
float h3(vec3 p) { p = fract(p * 0.3183099 + 0.1); p *= 17.0; return fract(p.x * p.y * p.z * (p.x + p.y + p.z)); }
void main() { vec2 q = vUv * 2.0 - 1.0; vec3 d = normalize(uFw + uRt * q.x * uTan.x + uUp * q.y * uTan.y); vec3 c = air(d);
  if (uStars.x > 0.01) {
    vec2 m = vec2(atan(d.x, -d.z), d.y); float mw = texture(uTex, vec3(m * vec2(0.22, 0.30) + 0.3, 4.0), 1.0).r * 0.6 + texture(uTex, vec3(m * vec2(0.55, 0.8), 1.0), 1.0).r * 0.4; float band = smoothstep(0.55, 0.0, abs(m.y - 0.42 - m.x * 0.28)); c += (vec3(0.10, 0.12, 0.30) * smoothstep(0.32, 0.75, mw) + vec3(0.20, 0.09, 0.22) * smoothstep(0.50, 0.85, mw)) * band * uStars.x * 0.75;
    for (int i = 0; i < 2; i++) { float k = 58.0 + 74.0 * float(i); vec3 g = d * k; vec3 id = floor(g); float r = h3(id); if (r > 0.968) { vec3 f = fract(g) - 0.5; float t = 0.65 + 0.35 * sin(uTime * (0.8 + r * 2.5) + r * 60.0); c += mix(vec3(0.70, 0.82, 1.0), vec3(1.0, 0.88, 0.70), fract(r * 91.0)) * smoothstep(0.26, 0.0, length(f)) * t * uStars.x * (1.7 - 0.8 * float(i)) * smoothstep(-0.05, 0.25, d.y); } }
  }
  if (uStars.y > 0.01) { float cm = dot(d, uMoon.xyz); float R = uStars.y; float sr = sqrt(max(0.0, 1.0 - cm * cm)); if (cm > 0.0 && sr < R * 1.08) { vec3 x = normalize(cross(vec3(0.0, 1.0, 0.0), uMoon.xyz)); vec3 y = cross(uMoon.xyz, x); vec2 p = vec2(dot(d, x), dot(d, y)) / R; float r = length(p); vec2 w = p * (1.0 + 0.35 * r * r); float a = texture(uTex, vec3(w * 0.20 + 0.40, 4.0)).r; float b = texture(uTex, vec3(w * 0.42 + 0.10, 1.0)).r; float e = 1.0 - smoothstep(0.985, 1.0, r); vec3 s = mix(vec3(0.52, 0.53, 0.60), vec3(1.0, 0.95, 0.84), smoothstep(0.38, 0.56, a)) * (0.72 + 0.35 * b); s *= 1.15 * mix(1.0, 0.72, smoothstep(0.4, 1.0, r)); c = mix(c, s * 1.02, e); } }
  o = leave(c, 0.55); }
"""
    // ------------------------------------------------------------------ image finale
    fun downFs() = HEAD + "in vec2 vUv; uniform sampler2D uT; uniform vec2 uPx; out vec4 o; void main() { vec4 a = texture(uT, vUv + uPx * vec2(-0.5, -0.5)); vec4 b = texture(uT, vUv + uPx * vec2(0.5, -0.5)); vec4 c = texture(uT, vUv + uPx * vec2(-0.5, 0.5)); vec4 d = texture(uT, vUv + uPx * vec2(0.5, 0.5)); float w = 0.05 + a.a, x = 0.05 + b.a, y = 0.05 + c.a, z = 0.05 + d.a; o = vec4((a.rgb * w + b.rgb * x + c.rgb * y + d.rgb * z) / (w + x + y + z), max(max(a.a, b.a), max(c.a, d.a))); }"
    /** Disque de points, plus large là où l'image est floue ; les bougies lointaines font des pastilles. */
    fun bokehFs() = HEAD + """
in vec2 vUv; uniform sampler2D uT; uniform vec2 uPx; uniform float uR; out vec4 o;
void main() { vec4 m = texture(uT, vUv); float r = m.a; vec3 c = m.rgb; float w = 1.0; float mx = r;
  for (int i = 1; i < 20; i++) { float k = sqrt(float(i) / 19.0); float g = float(i) * 2.399963; vec2 d = vec2(cos(g), sin(g)) * k; vec4 s = texture(uT, vUv + d * uPx * uR * max(0.15, r)); float l = dot(s.rgb, vec3(0.3, 0.6, 0.1)); float q = smoothstep(k * r * 0.55 - 0.08, k * r * 0.55 + 0.08, s.a) * (0.5 + 3.5 * l * l * l); c += s.rgb * q; w += q; mx += s.a; }
  o = vec4(c / w, mx / 20.0); }
"""
    fun glowFs() = HEAD + "in vec2 vUv; uniform sampler2D uT; uniform vec2 uD; uniform float uCut; out vec4 o; void main() { vec3 c = vec3(0.0); float w = 0.0; for (int i = -5; i <= 5; i++) { float k = exp(-float(i * i) / 11.0); vec3 s = texture(uT, vUv + uD * float(i)).rgb; float l = max(s.r, max(s.g, s.b)); s *= smoothstep(uCut, 1.0, l); c += s * k; w += k; } o = vec4(c / w, 1.0); }"
    fun finalFs(aa: Boolean, dof: Boolean) = HEAD + (if (aa) "#define AA\n" else "") + (if (dof) "#define DOF\n" else "") + """
in vec2 vUv; uniform sampler2D uT; uniform sampler2D uB; uniform sampler2D uG; uniform vec2 uPx; uniform vec4 uFade; uniform float uAsp; uniform float uTime; out vec4 o;
void main() { vec4 s = texture(uT, vUv); vec3 c = s.rgb;
#ifdef AA
  { vec3 l = vec3(0.3, 0.6, 0.1); float a = dot(texture(uT, vUv + uPx * vec2(-1.0, -1.0)).rgb, l); float b = dot(texture(uT, vUv + uPx * vec2(1.0, -1.0)).rgb, l); float d = dot(texture(uT, vUv + uPx * vec2(-1.0, 1.0)).rgb, l); float e = dot(texture(uT, vUv + uPx * vec2(1.0, 1.0)).rgb, l); float m = dot(c, l); float lo = min(m, min(min(a, b), min(d, e))); float hi = max(m, max(max(a, b), max(d, e)));
    if (hi - lo > 0.04) { vec2 g = vec2(-((a + b) - (d + e)), (a + d) - (b + e)); g /= (min(abs(g.x), abs(g.y)) + 0.03); g = clamp(g, -6.0, 6.0) * uPx; vec3 p = 0.5 * (texture(uT, vUv + g * -0.1667).rgb + texture(uT, vUv + g * 0.1667).rgb); vec3 q = p * 0.5 + 0.25 * (texture(uT, vUv + g * -0.5).rgb + texture(uT, vUv + g * 0.5).rgb); float k = dot(q, l); c = k < lo || k > hi ? p : q; } }
#endif
#ifdef DOF
  vec4 b1 = texture(uB, vUv); c = mix(c, b1.rgb, smoothstep(0.08, 0.40, max(s.a, b1.a * 0.7)));
#endif
  vec3 g = texture(uG, vUv).rgb; c += g * 0.42 * (1.0 - c * 0.5); vec2 q = (vUv - 0.5) * vec2(min(1.0, uAsp), min(1.0, 1.0 / uAsp)); c *= 1.0 - 0.75 * dot(q, q);
  // étalonnage : ombres bleu nuit, lumières de miel, une courbe douce
  float l = dot(c, vec3(0.3, 0.6, 0.1)); c = mix(c, c * c * (3.0 - 2.0 * c), 0.24); c += vec3(-0.004, 0.004, 0.020) * (1.0 - smoothstep(0.0, 0.45, l)); c *= mix(vec3(1.0), vec3(1.035, 1.0, 0.95), smoothstep(0.35, 0.9, l)); c = mix(vec3(l), c, 0.98);
  c = mix(c, uFade.rgb, uFade.a); float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy + floor(uTime * 24.0) * 5.588, vec2(0.06711056, 0.00583715)))); o = vec4(c + (n - 0.5) * 0.016, 1.0); }
"""
}
