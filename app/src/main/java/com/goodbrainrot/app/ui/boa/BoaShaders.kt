package com.goodbrainrot.app.ui.boa

import com.goodbrainrot.app.ui.mascot.MascotShaders

// ===========================================================================
// « Boa glouton » — shaders (OpenGL ES 3.0).
//
// Un soleil bas et chaud, une ombre nette qui bleuit, rien de verni. Le sable lit une carte de son jardin (distance aux îlots) d'où
// sortent les sillons, et une carte vivante des traces laissées par le boa. La peau du boa est calculée écaille par écaille.
// ===========================================================================
internal object BoaShaders {
    const val RINGS = 384; const val SIDES = 26; const val NECK = 40; const val NECK_DS = 0.05f
    const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp int;\nprecision highp sampler2DShadow;\nprecision highp sampler2DArray;\n"

    private const val AIR = """
uniform vec3 uEye; uniform float uTime;
vec3 tone(vec3 c) { c *= 1.10; float l = dot(c, vec3(0.25, 0.62, 0.13)); c = mix(vec3(l), c, mix(1.06, 0.82, smoothstep(0.8, 3.5, l))); c = (c * (2.35 * c + 0.04)) / (c * (2.25 * c + 0.60) + 0.14); return pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2)); }
float hash1(vec2 p) { return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715)))); }
vec4 leave(vec3 c, float a) { return vec4(tone(c) + (hash1(gl_FragCoord.xy) - 0.5) / 200.0, a); }
vec3 lin(vec3 c) { return c * c * (0.30 + 0.70 * c); }
"""
    /** Le soleil et son ombre, le ciel, le rebond du sable. */
    private const val LIGHT = """
uniform sampler2DShadow uShT; uniform mat4 uSh; uniform vec4 uShP; uniform vec3 uKey; uniform vec3 uKeyC; uniform vec3 uSkyC; uniform vec3 uGndC; uniform sampler2D uNear; uniform vec4 uMap; uniform vec3 uLampC;
float shade(vec3 p, vec3 n) {
  vec4 s = uSh * vec4(p + n * uShP.y, 1.0); vec3 c = s.xyz * 0.5 + 0.5; vec2 e = abs(s.xy); if (max(e.x, e.y) > 0.995 || c.z > 1.0) return 1.0; float t = uShP.x; float a = 0.0;
#ifdef SOFT
  float r = hash1(gl_FragCoord.xy) * 6.2832; float cr = cos(r); float sr = sin(r); mat2 m = mat2(cr, sr, -sr, cr) * t * uShP.z;
  a += texture(uShT, vec3(c.xy + m * vec2(-0.33, -0.94), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(0.94, -0.33), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(0.20, 0.57), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(-0.57, 0.20), c.z)); a *= 0.25;
#else
  a = texture(uShT, vec3(c.xy, c.z));
#endif
  return a;
}
/** Ce que le corps du boa cache du ciel au ras du sol : 1 loin de lui. */
float near(vec3 p) { float k = texture(uNear, (p.xz - uMap.xy) * uMap.zw).r; float d = max(0.0, (1.0 - k) * 1.5 - 0.42); return mix(1.0, smoothstep(-0.25, 0.75, d + p.y * 0.9), 0.72 * smoothstep(0.0, 0.12, k)); }
void light(vec3 p, vec3 g, vec3 n, vec3 v, float ao, float gloss, float wrap, out vec3 dif, out vec3 spec) {
  float up = n.y * 0.5 + 0.5; dif = mix(uGndC, uSkyC, up) * ao; float kl = dot(n, uKey); float gl = dot(g, uKey); float sh = gl > -0.25 ? shade(p, g) : 0.0; float d0 = clamp((kl + wrap) / (1.0 + wrap), 0.0, 1.0);
  vec3 key = uKeyC * d0 * sh * mix(ao, 1.0, 0.60); dif += key; float lm = texture(uNear, (p.xz - uMap.xy) * uMap.zw).g; dif += uLampC * lm * (0.55 + 0.45 * n.y) * mix(ao, 1.0, 0.3) * smoothstep(5.0, 1.0, p.y); vec3 h = normalize(uKey + v); float pw = mix(6.0, 90.0, gloss); spec = uKeyC * sh * step(0.0, gl) * pow(max(dot(n, h), 0.0), pw) * (0.10 + 1.6 * gloss) * ao;
}
"""
    private fun defs(soft: Boolean, fine: Boolean) = (if (soft) "#define SOFT\n" else "") + (if (fine) "#define FINE\n" else "") + "#define ROCK ${BoaTex.ROCK}.0\n#define MOSS ${BoaTex.MOSS}.0\n#define SAND ${BoaTex.SAND}.0\n#define LEAF ${BoaTex.LEAF}.0\n#define FRUIT ${BoaTex.FRUIT}.0\n"
    private const val TURN = "vec3 turn(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }\n"
    const val NONE_FS = "#version 300 es\nprecision mediump float;\nvoid main() {}"

    // ------------------------------------------------------------------ le décor
    fun solidVs() = HEAD + """
layout(location = 0) in vec3 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec2 aUv; layout(location = 3) in vec4 aC; layout(location = 4) in vec4 aM;
layout(location = 5) in vec4 iPos; layout(location = 6) in vec4 iRot; layout(location = 7) in vec4 iTint; layout(location = 8) in vec3 iFx;
uniform float uSway; uniform float uThin; uniform mat4 uVp; uniform vec4 uHole; uniform vec3 uFrom; uniform float uBough; out vec3 vP; out vec3 vN; out vec2 vUv; out vec4 vC; flat out vec3 vM;
""" + TURN + """
// ce qui passe entre l'œil et le cavalier s'efface : les feuilles rapetissent, les branches s'amincissent (1 : entier)
float whole(vec3 c) { if (uHole.w <= 0.0) return 1.0; vec3 a = uHole.xyz - uFrom; vec3 b = c - uFrom; float t = dot(a, b) / dot(a, a); return t > 0.3 && t < 0.99 && c.y > 1.0 ? smoothstep(uHole.w * 0.62, uHole.w, length(b - a * t)) : 1.0; }
void main() { vec3 p = aP; float k = max(aN.w, 0.0); vec3 n = aN.xyz; float w = uSway + iFx.y * 6.2832 + iPos.x * 0.6; p.x += k * (0.07 * sin(w * 1.6) + 0.03 * sin(w * 3.7)); p.z += k * 0.05 * cos(w * 1.3); if (uThin > 0.5) { float hi = smoothstep(1.0, 2.5, iPos.y); p.y += hi * (p.x * sin(w * 1.9) + p.z * cos(w * 1.5)) * 0.14; }
  p.y *= iFx.x; n.y /= iFx.x; if (uThin > 0.5) { float s = whole(iPos.xyz); p *= s < 0.15 ? 0.0 : s; } else if (uBough > 0.5 && k > 0.0) p -= aN.xyz * k * 0.25 * (1.0 - whole(turn(iRot, p * iPos.w) + iPos.xyz)); p = turn(iRot, p * iPos.w) + iPos.xyz; if (uThin > 0.5) p.x += smoothstep(1.0, 5.0, iPos.y) * 0.05 * sin(uSway * 0.9 + iPos.z * 0.7 + iPos.x * 0.3);
  vP = p; vN = turn(iRot, n); vUv = aUv; vC = vec4(aC.rgb * mix(vec3(1.0), iTint.rgb, aM.y), aC.a); vM = vec3(floor(aM.x * 255.0 + 0.5), aM.w, iFx.z); gl_Position = uVp * vec4(p, 1.0); }
"""
    fun solidFs(soft: Boolean, fine: Boolean, thin: Boolean) = HEAD + defs(soft, fine) + AIR + LIGHT + """
in vec3 vP; in vec3 vN; in vec2 vUv; in vec4 vC; flat in vec3 vM; uniform sampler2DArray uTex; uniform float uSnow; out vec4 o;
void main() {
  vec3 g = normalize(vN); vec3 v = normalize(uEye - vP); float lay = vM.x; float gloss = vM.y; vec3 base = lin(vC.rgb); vec4 t; vec3 n = g; float ao = vC.a;
""" + (if (thin) """
  if (dot(g, v) < 0.0) g = -g; t = texture(uTex, vec3(vUv, lay)); n = g; vec3 col = base * (0.55 + 0.9 * t.r); vec3 dif; vec3 sp; light(vP, g, n, v, ao, gloss, 0.15, dif, sp); float back = clamp(dot(-g, uKey), 0.0, 1.0); float sh = back > 0.0 ? shade(vP, -g) : 0.0;
  vec3 c = col * dif + sp * 0.05 + col * uKeyC * vec3(1.25, 0.8, 0.5) * back * sh * 0.75; o = leave(c, 1.0); }
""" else """
  if (lay == ROCK || lay == MOSS) { // pierre et mousse : la matière est posée sur les trois faces, sans étirement
    float k = lay == ROCK ? 0.46 : 0.42; vec3 a = pow(abs(g), vec3(4.0)); a /= a.x + a.y + a.z; vec4 x = texture(uTex, vec3(vP.zy * k, lay)); vec4 y = texture(uTex, vec3(vP.xz * k + 0.31, lay)); vec4 z = texture(uTex, vec3(vP.xy * k + 0.57, lay)); t = x * a.x + y * a.y + z * a.z;
#ifdef FINE
    vec3 s = vec3(0.0, x.a - 0.502, x.b - 0.502) * a.x + vec3(y.b - 0.502, 0.0, y.a - 0.502) * a.y + vec3(z.b - 0.502, z.a - 0.502, 0.0) * a.z; n = normalize(g + s * (lay == ROCK ? 1.5 : 1.9));
#endif
  } else { t = texture(uTex, vec3(vUv, lay));
#ifdef FINE
    vec3 dx = dFdx(vP); vec3 dy = dFdy(vP); vec2 ux = dFdx(vUv); vec2 uy = dFdy(vUv); vec3 px = cross(dy, g); vec3 py = cross(g, dx); vec3 tu = px * ux.x + py * uy.x; vec3 tv = px * ux.y + py * uy.y; float k = max(dot(tu, tu), dot(tv, tv)); if (k > 1e-16) { vec2 b = (t.ba - 0.502) * 2.0; n = normalize(g + (tu * b.x + tv * b.y) * inversesqrt(k) * 0.8); }
#endif
  }
  vec3 col = base * (0.36 + 1.28 * t.r); ao *= mix(0.45, 1.0, t.g) * (lay == FRUIT ? mix(0.45, 1.0, smoothstep(0.0, 0.30, vP.y)) : near(vP)); 
  if (lay == ROCK) { // un peu de mousse sur les dessus, de la terre au pied
    float mo = smoothstep(0.60, 0.95, n.y * 0.55 + texture(uTex, vec3(vP.xz * 0.21, MOSS)).r * 0.75) * smoothstep(1.4, 0.2, vP.y); col = mix(col, vec3(0.070, 0.066, 0.022) * (0.5 + t.r), mo * 0.6); col *= mix(0.55, 1.0, smoothstep(0.0, 0.45, vP.y)); }
  if (lay == MOSS) { vec4 q = texture(uTex, vec3(vP.xz * 0.11 + 0.2, MOSS)); col *= mix(vec3(0.50, 0.40, 0.36), vec3(0.86, 0.90, 0.90), smoothstep(0.22, 0.55, q.r)); }
  if (uSnow > 0.0 && lay != FRUIT && vM.z <= 0.0) { // la neige tient sur ce qui regarde le ciel, au bord irrégulier
    float nz = texture(uTex, vec3(vP.xz * 0.31 + vP.y * 0.17, SAND)).r; float k = uSnow * smoothstep(0.42, 0.62, g.y + (nz - 0.5) * 0.55 + (lay == MOSS ? 0.25 : 0.0)); col = mix(col, vec3(0.70, 0.74, 0.80) * (0.90 + 0.20 * nz), k); ao = mix(ao, max(ao, 0.80), k); n = normalize(mix(n, g, k * 0.75)); gloss = mix(gloss, 0.05, k); }
  vec3 dif; vec3 sp; light(vP, g, n, v, ao, gloss, lay == MOSS ? 0.30 : 0.08, dif, sp); vec3 c = col * dif + sp * 0.12 * mix(0.4, 1.0, t.r); float nv = clamp(dot(n, v), 0.0, 1.0);
  if (lay == FRUIT) { float up = smoothstep(0.02, 0.42, vP.y); c = c * mix(0.42, 1.0, up) + (base * vec3(1.0, 0.55, 0.25) * uKeyC * 0.10 * pow(1.0 - nv, 2.0) + uSkyC * pow(1.0 - nv, 3.0) * 0.20 * ao) * up; }
  c += vec3(1.0, 0.7, 0.3) * vM.z; o = leave(c, 1.0); }
""")
    fun solidShadowVs() = HEAD + "layout(location = 0) in vec3 aP; layout(location = 5) in vec4 iPos; layout(location = 6) in vec4 iRot; layout(location = 8) in vec3 iFx; uniform float uSway; uniform float uThin; uniform mat4 uVp;\n" + TURN + """
void main() { vec3 p = aP; float w = uSway + iFx.y * 6.2832 + iPos.x * 0.6; if (uThin > 0.5) { float hi = smoothstep(1.0, 2.5, iPos.y); p.y += hi * (p.x * sin(w * 1.9) + p.z * cos(w * 1.5)) * 0.14; } p.y *= iFx.x; p = turn(iRot, p * iPos.w) + iPos.xyz; if (uThin > 0.5) p.x += smoothstep(1.0, 5.0, iPos.y) * 0.05 * sin(uSway * 0.9 + iPos.z * 0.7 + iPos.x * 0.3); gl_Position = uVp * vec4(p, 1.0); }
"""

    // ------------------------------------------------------------------ le sable
    fun sandVs() = HEAD + "layout(location = 0) in vec2 aQ; uniform mat4 uVp; uniform vec4 uMap; out vec3 vP; void main() { vP = vec3(uMap.x + (aQ.x * 0.5 + 0.5) / uMap.z, 0.0, uMap.y + (aQ.y * 0.5 + 0.5) / uMap.w); gl_Position = uVp * vec4(vP, 1.0); }"
    fun sandFs(soft: Boolean, fine: Boolean) = HEAD + defs(soft, fine) + AIR + LIGHT + """
in vec3 vP; uniform sampler2DArray uTex; uniform sampler2D uField; uniform sampler2D uTrail; uniform vec3 uSand; uniform float uSnow; out vec4 o;
void main() {
  vec2 p = vP.xz; vec2 uv = (p - uMap.xy) * uMap.zw; vec3 v = normalize(uEye - vP); vec4 f = texture(uField, uv); vec4 tr = texture(uTrail, uv); float a = smoothstep(0.0, 0.9, tr.a);
  mat2 ro = mat2(0.829, 0.559, -0.559, 0.829); vec4 t = texture(uTex, vec3(ro * p * 0.36, SAND)); vec4 t2 = texture(uTex, vec3(p.yx * vec2(0.083, -0.083) + 0.37, SAND)); vec2 sl = (t.ba - 0.502) * ro * 1.5 + (t2.ba - 0.502) * 0.7;
  // les anneaux du râteau : hauteur et pente d'une onde aux crêtes arrondies, aux creux serrés
  float wob = (t2.g - 0.7) * 0.05; float ph = (f.x + wob) / 0.215; float fw = fwidth(ph); float keep = f.w * (1.0 - a) * smoothstep(0.75, 0.25, fw) * step(0.02, f.x); float w = fract(ph) * 6.28318; float s1 = sin(w); float hgt = 0.5 - 0.5 * cos(w); hgt = hgt * hgt; float ds = s1 * (0.5 - 0.5 * cos(w)) * 2.0;
  float rough = 0.72 + 0.55 * t.r; vec2 grad = f.yz * ds * 0.72 * keep * rough; float cav = mix(1.0, 0.70 + 0.42 * hgt, keep);
  // la trace du boa
  vec2 ts = (tr.rg - 0.5) * 2.0; grad += ts * 1.35 * a * rough; cav *= mix(1.0, 0.62 + 0.76 * tr.b, a);
  vec3 g = vec3(0.0, 1.0, 0.0); vec3 n = normalize(vec3(-grad.x + sl.x, 1.0, -grad.y + sl.y));
  float edge = smoothstep(0.0, 0.55, f.x); float ao = mix(0.55, 1.0, edge) * near(vP) * clamp(cav, 0.0, 1.0); vec3 sand = mix(vec3(0.190, 0.160, 0.128), vec3(0.258, 0.225, 0.184), clamp(t.r * 0.75 + t2.r * 0.55 - 0.16, 0.0, 1.0)); sand *= 0.48 + 0.92 * t.r; sand *= mix(vec3(0.62, 0.55, 0.46), vec3(1.0), smoothstep(-0.05, 0.42, f.x + (t.r - 0.5) * 0.4)); sand *= 0.80 + 0.40 * cav * mix(1.0, 0.9 + 0.2 * hgt, keep);
  sand *= uSand; sand = mix(sand, vec3(0.70, 0.74, 0.80) * (0.86 + 0.16 * t.r + 0.12 * t2.r) * (0.80 + 0.22 * cav) * mix(0.86, 1.0, edge), uSnow);
  vec3 dif; vec3 sp; light(vP, g, n, v, ao, 0.05, 0.05, dif, sp); vec3 c = sand * dif + sp * 0.02 * t.r; o = leave(c, 1.0);
}
"""
    // ------------------------------------------------------------------ les traces et l'ombre proche, dessinées à plat
    /** Un bout de trace : un quadrilatère le long du chemin. [aQ].x en travers (-1..1), déjà en coordonnées du jardin. */
    fun trailVs() = HEAD + "layout(location = 0) in vec4 aQ; layout(location = 1) in vec4 aD; uniform vec4 uMap; out vec4 vD; out float vX; void main() { vD = aD; vX = aQ.z; gl_Position = vec4(((aQ.xy - uMap.xy) * uMap.zw) * 2.0 - 1.0, 0.0, 1.0); }"
    /** En travers : un creux ratissé de fines rides, deux bourrelets. Pente dans le jardin, hauteur, présence. */
    fun trailFs() = HEAD + "in vec4 vD; in float vX; out vec4 o; void main() { float x = vX; float r = abs(x); float s = sign(x); float in1 = smoothstep(0.62, 0.50, r); float w = x * 6.28318 * 5.0; float dh = cos(w) * 0.42 * in1; float berm = exp(-pow((r - 0.72) / 0.11, 2.0)); dh += -s * (r - 0.72) / 0.11 * berm * 0.95; float h = 0.42 + 0.16 * sin(w) * in1 - 0.18 * in1 + 0.42 * berm; float a = smoothstep(1.0, 0.86, r); vec2 sl = vD.xy * clamp(dh, -1.0, 1.0); o = vec4(sl * 0.5 + 0.5, clamp(h, 0.0, 1.0), a * vD.z); }"
    fun nearVs() = HEAD + "layout(location = 0) in vec2 aQ; layout(location = 1) in vec4 aC; uniform vec4 uMap; out vec2 vQ; flat out float vR; void main() { vQ = aQ; vR = aC.z; gl_Position = vec4(((aC.xy + aQ * (aC.w > 0.0 ? aC.w : 1.5) - uMap.xy) * uMap.zw) * 2.0 - 1.0, 0.0, 1.0); }"
    fun nearFs() = HEAD + "in vec2 vQ; flat in float vR; out vec4 o; void main() { float k = max(0.0, 1.0 - length(vQ)); o = vR < 0.0 ? vec4(0.0, k * k * (3.0 - 2.0 * k) * -vR, 0.0, 1.0) : vec4(k * vR, 0.0, 0.0, 1.0); }"

    // ------------------------------------------------------------------ le boa
    private const val SPINE = """
uniform highp sampler2D uPath;
void frame(vec4 b, out vec3 T, out vec3 U, out vec3 S) { float ch = cos(b.x); float sh = sin(b.x); float cp = cos(b.y); float sp = sin(b.y); T = vec3(ch * cp, sp, sh * cp); U = vec3(-ch * sp, cp, -sh * sp); S = vec3(-sh, 0.0, ch); }
"""
    /** Le corps : une grille d'anneaux posée sur le chemin. Rangée 0 : place et rayon ; rangée 1 : cap, montée, rang des écailles, pente du rayon. */
    fun bodyVs(shadow: Boolean) = HEAD + SPINE + "layout(location = 0) in vec2 aQ; uniform mat4 uVp;" + (if (shadow) "" else "out vec3 vP; out vec3 vN; out vec3 vT; out vec3 vA; out vec2 vS; out vec3 vL; out float vAo;") + """
void main() { int i = int(aQ.x + 0.5); vec4 a = texelFetch(uPath, ivec2(i, 0), 0); vec4 b = texelFetch(uPath, ivec2(i, 1), 0); vec3 T; vec3 U; vec3 S; frame(b, T, U, S); float ca = cos(aQ.y); float sa = sin(aQ.y); float low = sa < 0.0 ? 0.80 : 0.96; vec3 off = S * ca * 1.05 + U * sa * low; vec3 p = a.xyz + off * a.w;
""" + (if (shadow) "" else "vP = p; vN = S * ca + U * sa / low * 1.02 - T * b.w; vT = T; vA = normalize(U * ca * low - S * sa); vS = vec2(aQ.y / 6.2831853, b.z); vL = vec3(0.0, 9.0, -9.0); vAo = mix(0.42, 1.0, smoothstep(-0.95, 0.35, sa));") + "gl_Position = uVp * vec4(p, 1.0); }"

    /** La tête : sculptée, pliée le long du cou comme le corps. Rangées 2 et 3 : le cou tous les 5 centièmes. [aX].y : 1 mâchoire du haut, -1 du bas. */
    fun headVs(shadow: Boolean) = HEAD + SPINE + "layout(location = 0) in vec3 aP; layout(location = 1) in vec3 aN; layout(location = 2) in vec2 aX; uniform mat4 uVp; uniform vec4 uJaw;" + (if (shadow) "" else "out vec3 vP; out vec3 vN; out vec3 vT; out vec3 vA; out vec2 vS; out vec3 vL; out float vAo;") + """
void main() { vec3 p = aP; vec3 n = aN; float w = smoothstep(-0.05, 0.30, p.z); float an = (aX.y > 0.0 ? uJaw.x : -uJaw.y) * w; float c = cos(an); float s = sin(an); vec2 q = vec2(p.z - 0.05, p.y + 0.10); p.z = q.x * c - q.y * s + 0.05; p.y = q.x * s + q.y * c - 0.10; n = vec3(n.x, n.z * s + n.y * c, n.z * c - n.y * s);
  float k = clamp(-p.z / ${NECK_DS}, 0.0, float(${NECK - 1}) - 0.001); int i = int(k); float f = k - float(i); vec4 a = mix(texelFetch(uPath, ivec2(i, 2), 0), texelFetch(uPath, ivec2(i + 1, 2), 0), f); vec4 b = mix(texelFetch(uPath, ivec2(i, 3), 0), texelFetch(uPath, ivec2(i + 1, 3), 0), f); vec3 T; vec3 U; vec3 S; frame(b, T, U, S); vec3 at = a.xyz + (S * p.x + U * p.y) * a.w + T * max(p.z, 0.0);
""" + (if (shadow) "" else "vP = at; vN = S * n.x + U * n.y + T * n.z; vT = T; vec2 r = normalize(vec2(aP.x, aP.y) + 1e-5); vA = normalize(U * r.x - S * r.y); vS = vec2(atan(aP.y, aP.x) / 6.2831853, b.z - max(aP.z, 0.0) * 2.0); vL = aP; vAo = aX.x;") + "gl_Position = uVp * vec4(at, 1.0); }"

    /** La peau : des écailles en nid, chacune d'une seule couleur, qui se recouvrent comme des tuiles. */
    fun skinFs(soft: Boolean, fine: Boolean, head: Boolean) = HEAD + defs(soft, fine) + (if (head) "#define HEADED\n" else "") + AIR + LIGHT + """
in vec3 vP; in vec3 vN; in vec3 vT; in vec3 vA; in vec2 vS; in vec3 vL; in float vAo; uniform sampler2DArray uTex; uniform vec4 uHurt; uniform vec4 uMouth; out vec4 o;
const vec3 CLAY = vec3(0.330, 0.083, 0.030); const vec3 DEEP = vec3(0.250, 0.058, 0.022); const vec3 CREAM = vec3(0.530, 0.420, 0.262); const vec3 DARK = vec3(0.060, 0.019, 0.010); const vec3 BELLY = vec3(0.420, 0.265, 0.140);
/** Dessin du dos, d'après la place d'une écaille : arc depuis l'échine et long du corps, en rayons. */
float diamond(vec2 c) { float P = 2.95; float al = (fract(c.y / P + 0.12) - 0.5) * P; return abs(c.x) / 0.98 + abs(al) / 1.06; }
void main() {
  vec3 g = normalize(vN); vec3 v = normalize(uEye - vP); vec2 q = vec2(vS.x * 28.0, vS.y * 28.0 / 6.2831853 * 1.12); vec2 R = vec2(1.0, 1.7320508); vec2 H = R * 0.5; vec2 a = mod(q, R) - H; vec2 b = mod(q - H, R) - H; vec2 e = dot(a, a) < dot(b, b) ? a : b; vec2 id = q - e; float hd = max(abs(e.x), dot(abs(e), vec2(0.5, 0.8660254))); float pix = max(length(dFdx(q)), length(dFdy(q))); pix = min(pix, 1.2);
  float arc = (fract(id.x / 28.0 - 0.25 + 0.5) - 0.5) * 6.2831853; vec2 cc = vec2(arc, id.y * 6.2831853 / 28.0 / 1.12); float d = diamond(cc); float far = 0.0;
#ifdef HEADED
  far = smoothstep(-0.55, -0.15, vL.z); d += far * 5.0;
#endif
  float h1 = fract(sin(dot(floor(id * 2.0 + 0.5), vec2(12.9898, 78.233))) * 43758.5453); float seam = smoothstep(0.5 - 0.11 - pix * 0.55, 0.5 - 0.015, hd); float show = smoothstep(0.75, 0.30, pix);
  // chaque écaille a sa couleur ; celles du bord du losange sont cernées de sombre
  float cream = step(d, 1.0) * step(0.37, d); vec3 col = mix(CLAY, DEEP, h1 * 0.55); float under = smoothstep(1.75, 2.25, abs(arc)); col = mix(col, BELLY, under); col = mix(col, CREAM * (0.82 + 0.30 * h1), cream); if (d <= 0.37) col = mix(CLAY, DEEP, 0.35 + 0.4 * h1); float rim = step(1.0, d) * step(d, 1.24); col = mix(col, mix(DEEP, DARK, 0.55), rim * 0.85); 
  float ridge = 1.0;
#ifdef HEADED
  { float face = smoothstep(-0.35, 0.35, vL.z); col = mix(col, vec3(0.318, 0.080, 0.030) * (0.90 + 0.20 * h1), face); ridge = mix(1.0, 0.50, face) * smoothstep(1.02, 0.66, vL.z); float lip = smoothstep(-0.02, -0.16, vL.y) * smoothstep(-0.2, 0.25, vL.z); col = mix(col, vec3(0.430, 0.200, 0.092), lip * 0.8); }
#endif
  vec2 sl = vec2(0.0); float bump = 0.0;
  { float k = smoothstep(0.18, 0.5, hd); vec2 dir = e / max(length(e), 0.05); sl = dir * k * k * 1.25; sl.y += (0.16 + 0.55 * e.y) * 0.55; sl *= show * ridge; bump = e.y; }
  vec4 t = texture(uTex, vec3(vS.x * 3.0, vS.y * 0.32, 0.0)); vec3 A = normalize(vA - g * dot(vA, g)); vec3 T = normalize(vT - g * dot(vT, g)); vec3 n = normalize(g + A * (sl.x * 0.52 + (t.b - 0.502) * 0.45) + T * (-sl.y * 0.52 + (t.a - 0.502) * 0.45));
  col *= 0.80 + 0.40 * t.r; float cav = 1.0 - seam * show * 0.55 * ridge; col *= mix(1.0, 0.50, seam * show * ridge); col *= 1.0 - 0.22 * show * ridge * smoothstep(0.0, 0.5, -e.y);
  float ao = vAo * cav; float gloss = 0.22;
#ifdef HEADED
  // l'intérieur de la bouche, les narines, le pli des lèvres
  float cut = smoothstep(0.30, 0.90, dot(g, uMouth.xyz * (vL.y > -0.10 ? -1.0 : 1.0))) * step(abs(vL.y + 0.10), 0.13) * smoothstep(0.02, 0.12, vL.z) * step(0.02, uMouth.w); cut = max(cut, step(abs(vL.y + 0.10), 0.014) * step(0.12, vL.z) * step(0.02, uMouth.w)); if (cut > 0.0) { col = mix(col, mix(vec3(0.075, 0.010, 0.012), vec3(0.34, 0.075, 0.070), smoothstep(-0.02, -0.10, -abs(vL.y + 0.10))), cut); n = normalize(mix(n, g, cut)); ao = mix(ao, 0.55, cut); gloss = 0.35; } else col *= mix(0.35, 1.0, smoothstep(0.0, 0.035, abs(vL.y + 0.10) + step(vL.z, 0.12)));
  vec2 no = vec2(abs(vL.x) - 0.150, vL.z - 0.985); col *= mix(0.05, 1.0, smoothstep(0.026, 0.044, length(no * vec2(1.0, 0.72)) + step(vL.y, -0.05)));
#endif
  if (vP.y < 0.5) ao *= mix(0.55, 1.0, smoothstep(0.0, 0.40, vP.y));
  vec3 dif; vec3 sp; light(vP, g, n, v, ao, gloss, 0.12, dif, sp); vec3 c = col * dif + sp * (0.045 + 0.05 * t.r) * cav; float nv = clamp(dot(n, v), 0.0, 1.0); c += uSkyC * pow(1.0 - nv, 4.0) * 0.16 * ao; c += col * uGndC * 0.35 * clamp(0.4 - g.y, 0.0, 1.0) * vAo; c = mix(c, uHurt.rgb, uHurt.a); o = leave(c, 1.0);
}
"""
    /** Les yeux : deux boules ; regard et paupière calculés sur la boule. */
    fun eyeVs(shadow: Boolean) = HEAD + SPINE + "layout(location = 0) in vec3 aP; uniform mat4 uVp; uniform vec4 uJaw; uniform vec4 uEyeAt;" + (if (shadow) "" else "out vec3 vP; out vec3 vN; out vec3 vQ; flat out vec3 vT; flat out vec3 vU; flat out vec3 vS; flat out float vI;") + """
void main() { float sd = gl_InstanceID == 0 ? -1.0 : 1.0; vec3 p = vec3(sd * uEyeAt.x, uEyeAt.y, uEyeAt.z) + aP * uEyeAt.w; float an = uJaw.x * smoothstep(-0.05, 0.30, p.z); float c = cos(an); float s = sin(an); vec2 q = vec2(p.z - 0.05, p.y + 0.10); p.z = q.x * c - q.y * s + 0.05; p.y = q.x * s + q.y * c - 0.10; vec4 a = texelFetch(uPath, ivec2(0, 2), 0); vec4 b = texelFetch(uPath, ivec2(0, 3), 0); vec3 T; vec3 U; vec3 S; frame(b, T, U, S); vec3 at = a.xyz + S * p.x + U * p.y + T * p.z;
""" + (if (shadow) "" else "vP = at; vN = S * aP.x + U * aP.y + T * aP.z; vQ = aP; vT = T; vU = U; vS = S; vI = sd;") + "gl_Position = uVp * vec4(at, 1.0); }"
    fun eyeFs(soft: Boolean, fine: Boolean) = HEAD + defs(soft, fine) + AIR + LIGHT + """
in vec3 vP; in vec3 vN; in vec3 vQ; flat in vec3 vT; flat in vec3 vU; flat in vec3 vS; flat in float vI; uniform vec4 uGaze[2]; uniform vec4 uLid; out vec4 o;
void main() { vec3 g = normalize(vN); vec3 q = normalize(vQ); vec3 v = normalize(uEye - vP); vec3 gz = normalize(uGaze[vI < 0.0 ? 0 : 1].xyz); float m = dot(q, gz); float r = acos(clamp(m, -1.0, 1.0)); float px = fwidth(r) + 0.004;
  // la paupière : une calotte crème posée par l'arrière et le dehors, qui se ferme pour un clin d'œil
  vec3 ld = normalize(vec3(vI * 0.66, 0.10, -0.78)); float lr = acos(clamp(dot(q, ld), -1.0, 1.0)); float lim = mix(0.86, 2.75, uLid.x) ; float lid = smoothstep(px, -px, lr - lim); float lip = smoothstep(0.16, 0.02, abs(lr - lim + 0.05));
  vec3 col = vec3(0.60, 0.55, 0.47); float ir = 0.62; col = mix(col, mix(vec3(0.50, 0.25, 0.05), vec3(0.20, 0.08, 0.02), smoothstep(0.42, 0.62, r)), smoothstep(px, -px, r - ir)); float pu = uLid.y; col = mix(col, vec3(0.010, 0.007, 0.007), smoothstep(px, -px, r - pu)); col = mix(col, mix(vec3(0.52, 0.34, 0.18), vec3(0.36, 0.105, 0.036), smoothstep(0.35, 0.85, lim - lr)), lid);
  float ao = mix(0.62, 1.0, smoothstep(-0.5, 0.25, q.y)) * mix(1.0, 0.68, smoothstep(0.30, 0.0, lr - lim) * (1.0 - lid)); vec3 dif; vec3 sp; light(vP, g, g, v, ao, mix(0.9, 0.25, lid), 0.20, dif, sp); vec3 c = col * dif + sp * mix(0.35, 0.05, lid) + col * lip * lid * 0.10;
  vec3 h1 = normalize(gz + vec3(-0.22, 0.16, 0.10)); vec3 h2 = normalize(gz + vec3(0.20, -0.14, -0.10)); float k = (1.0 - lid) * smoothstep(ir + 0.35, ir, r); c = mix(c, vec3(1.25, 1.18, 1.05), k * smoothstep(0.17, 0.12, acos(clamp(dot(q, h1), -1.0, 1.0)))); c = mix(c, vec3(1.1, 1.05, 0.95), k * 0.7 * smoothstep(0.10, 0.06, acos(clamp(dot(q, h2), -1.0, 1.0)))); o = leave(c, 1.0); }
"""
    // ------------------------------------------------------------------ poussière, gouttes, étoiles
    fun fxVs() = HEAD + "layout(location = 0) in vec2 aQ; layout(location = 1) in vec4 aC; layout(location = 2) in vec4 aK; layout(location = 3) in vec4 aR; uniform mat4 uVp; uniform vec3 uRt; uniform vec3 uUp; uniform vec3 uEye; out vec2 vQ; out vec4 vK; flat out vec2 vT; void main() { float c = cos(aR.y); float s = sin(aR.y); vec2 q = vec2(aQ.x * aR.z, aQ.y); q = vec2(q.x * c - q.y * s, q.x * s + q.y * c); vQ = aQ; vK = aK; vT = vec2(aR.x, aR.w); vec3 p = aC.xyz + (uRt * q.x + uUp * q.y) * aC.w; vec3 t = normalize(uEye - aC.xyz); gl_Position = uVp * vec4(p + t * min(aC.w * 0.5, 0.6), 1.0); }"
    fun fxFs() = HEAD + AIR + """
in vec2 vQ; in vec4 vK; flat in vec2 vT; uniform sampler2DArray uTex; out vec4 o;
void main() { float r = length(vQ); float a = 0.0; vec3 c = vK.rgb;
  if (vT.x < 0.5) { float n = texture(uTex, vec3(vQ * 0.13 + vT.y, 2.0)).r; float m = texture(uTex, vec3(vQ * 0.05 - vT.y, 0.0)).r; a = smoothstep(1.0, 0.15, r + (n - 0.4) * 0.75 + (m - 0.5) * 0.5); c *= 0.72 + 0.35 * dot(vQ, vec2(-0.6, 0.7)) + 0.35 * n; }   // nuage
  else if (vT.x < 1.5) { a = smoothstep(1.0, 0.75, r); vec3 n = vec3(vQ, sqrt(max(0.0, 1.0 - r * r))); c *= 0.55 + 0.6 * max(0.0, dot(n, normalize(vec3(-0.5, 0.7, 0.5)))); c += 0.35 * smoothstep(0.30, 0.10, length(vQ - vec2(-0.35, 0.40))); }   // goutte, grain
  else if (vT.x > 3.5) { a = smoothstep(1.0, 0.35, r); }   // flocon
  else if (vT.x > 2.5) { float k = max(0.0, 1.0 - r); a = k * k * vK.a; if (a < 0.003) discard; o = vec4(c * a, a * 0.12); return; }   // lueur
  else { float an = atan(vQ.y, vQ.x); float k = 0.62 + 0.22 * cos(an * 5.0 - 1.5708); a = smoothstep(k + 0.05, k - 0.05, r); c *= 0.75 + 0.35 * smoothstep(0.5, 0.0, r); }   // étoile
  a *= vK.a; if (a < 0.004) discard; o = vec4(c * a, a); }
"""
    // ------------------------------------------------------------------ image finale
    const val QUAD_VS = "#version 300 es\nlayout(location = 0) in vec2 aQ; out vec2 vUv; void main() { vUv = aQ * 0.5 + 0.5; gl_Position = vec4(aQ, 0.0, 1.0); }"
    fun fadeFs() = HEAD + "in vec2 vUv; out vec4 o; void main() { o = vec4(0.0, 0.0, 0.0, 1.0 / 255.0); }"
    fun downFs() = HEAD + "in vec2 vUv; uniform sampler2D uT; uniform vec2 uPx; uniform float uCut; out vec4 o; void main() { vec3 a = texture(uT, vUv + uPx * vec2(-1.0, -1.0)).rgb + texture(uT, vUv + uPx * vec2(1.0, -1.0)).rgb + texture(uT, vUv + uPx * vec2(-1.0, 1.0)).rgb + texture(uT, vUv + uPx * vec2(1.0, 1.0)).rgb; a *= 0.25; float l = max(a.r, max(a.g, a.b)); o = vec4(a * smoothstep(uCut, 1.0, l), 1.0); }"
    fun blurFs() = HEAD + "in vec2 vUv; uniform sampler2D uT; uniform vec2 uD; out vec4 o; void main() { vec3 c = vec3(0.0); float w = 0.0; for (int i = -5; i <= 5; i++) { float k = exp(-float(i * i) / 11.0); c += texture(uT, vUv + uD * float(i)).rgb * k; w += k; } o = vec4(c / w, 1.0); }"
    fun finalFs(aa: Boolean) = HEAD + (if (aa) "#define AA\n" else "") + """
in vec2 vUv; uniform sampler2D uT; uniform sampler2D uG; uniform vec2 uPx; uniform vec4 uFade; uniform vec3 uHi; uniform float uAsp; uniform float uTime; out vec4 o;
void main() { vec3 c = texture(uT, vUv).rgb;
#ifdef AA
  { vec3 l = vec3(0.3, 0.6, 0.1); float a = dot(texture(uT, vUv + uPx * vec2(-1.0, -1.0)).rgb, l); float b = dot(texture(uT, vUv + uPx * vec2(1.0, -1.0)).rgb, l); float d = dot(texture(uT, vUv + uPx * vec2(-1.0, 1.0)).rgb, l); float e = dot(texture(uT, vUv + uPx * vec2(1.0, 1.0)).rgb, l); float m = dot(c, l); float lo = min(m, min(min(a, b), min(d, e))); float hi = max(m, max(max(a, b), max(d, e)));
    if (hi - lo > 0.05) { vec2 g = vec2(-((a + b) - (d + e)), (a + d) - (b + e)); g /= (min(abs(g.x), abs(g.y)) + 0.03); g = clamp(g, -6.0, 6.0) * uPx; vec3 p = 0.5 * (texture(uT, vUv + g * -0.1667).rgb + texture(uT, vUv + g * 0.1667).rgb); vec3 q = p * 0.5 + 0.25 * (texture(uT, vUv + g * -0.5).rgb + texture(uT, vUv + g * 0.5).rgb); float k = dot(q, l); c = k < lo || k > hi ? p : q; } }
#endif
  vec3 g = texture(uG, vUv).rgb; c += g * 0.22 * (1.0 - c * 0.7); vec2 q = (vUv - 0.5) * vec2(min(1.0, uAsp), min(1.0, 1.0 / uAsp)); c *= 1.0 - 0.95 * dot(q, q);
  // étalonnage : lumières de miel, ombres à peine froides
  float l = dot(c, vec3(0.3, 0.6, 0.1)); c = mix(c, c * c * (3.0 - 2.0 * c), 0.42); c += vec3(-0.004, 0.000, 0.010) * (1.0 - smoothstep(0.0, 0.40, l)); c *= mix(vec3(1.0), uHi, smoothstep(0.25, 0.9, l)); c = mix(vec3(l), c, 1.05);
  c = mix(c, uFade.rgb, uFade.a); float n = hash(gl_FragCoord.xy + floor(uTime * 24.0) * 5.588); o = vec4(c + (n - 0.5) * 0.014, 1.0); }
""".replace("hash(gl_FragCoord.xy + floor(uTime * 24.0) * 5.588)", "fract(52.9829189 * fract(dot(gl_FragCoord.xy + floor(uTime * 24.0) * 5.588, vec2(0.06711056, 0.00583715))))")

    // ------------------------------------------------------------------ la mascotte dans cette lumière
    val HERO_FRAG: String by lazy {
        fun String.sub(a: String, b: String): String { check(contains(a)) { "mascot shader changed: $a" }; return replace(a, b) }
        MascotShaders.FRAG.sub("uniform float uZombie;", "uniform float uZombie; uniform vec4 uSunL; uniform vec4 uSunC; uniform vec4 uSkyA; uniform vec4 uGndA;")
            .sub("vec3 L = normalize(vec3(0.42, 0.80, 0.62));", "vec3 L = uSunL.xyz; gloss *= uSunL.w;")
            .sub("vec3 amb = mix(vec3(0.74, 0.60, 0.70), vec3(0.70, 0.67, 0.74), up);", "vec3 amb = mix(uGndA.rgb, uSkyA.rgb, up);")
            .sub("vec3 lit = amb * ao + vec3(0.45, 0.41, 0.38) * dif * mix(0.75, 1.0, ao);", "vec3 lit = amb * ao + uSunC.rgb * dif * mix(0.75, 1.0, ao);")
            .sub("deep * (0.62 + 0.42 * up)", "deep * (amb * 0.55 + uSunC.rgb * 0.45)").sub("alb * (0.86 + 0.16 * dif)", "alb * (amb * 0.75 + uSunC.rgb * (0.35 + 0.40 * dif))")
    }
}
