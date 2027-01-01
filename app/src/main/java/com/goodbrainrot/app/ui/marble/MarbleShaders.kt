package com.goodbrainrot.app.ui.marble

// ===========================================================================
// « La machine à billes » — shaders (OpenGL ES 3.0).
//
// La lumière vient d'une grande fenêtre à gauche : ses carreaux se projettent sur le panneau, l'ombre des pièces y est
// chaude au bord et froide au fond. Les billes sont de vraies sphères de verre : le rayon entre, traverse les rubans de couleur
// en tournant avec elles, ressort et voit la pièce à l'envers ; sur le bois elles laissent une ombre claire en son milieu, teintée.
// L'alpha de l'image porte la netteté, pour le flou de profondeur.
// ===========================================================================
internal object MarbleShaders {
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp sampler2DShadow;\nprecision highp sampler2DArray;\n"

    private const val LIGHT = """
uniform vec3 uEye; uniform vec3 uSun; uniform vec4 uFocus; uniform mat4 uSh; uniform sampler2DShadow uShT; uniform vec4 uShP; uniform vec2 uRoom;
uniform vec4 uBall[8]; uniform vec4 uBallC[8]; uniform int uBalls;
const vec3 SUNC = vec3(1.56, 1.32, 1.03);
float pane(vec2 q) {
  // les carreaux de la fenêtre, au sol de la lumière : deux rangées de trois, aux bords fondus
  vec2 c = vec2(5.4, 6.8); vec2 k = floor(q / c); vec2 f = q / c - k; vec2 e = vec2(0.075, 0.06);
  float a = smoothstep(0.0, e.x, f.x - 0.045) * smoothstep(0.0, e.x, 0.955 - f.x) * smoothstep(0.0, e.y, f.y - 0.035) * smoothstep(0.0, e.y, 0.965 - f.y);
  float inX = smoothstep(-8.7, -7.9, q.x) * smoothstep(8.7, 7.9, q.x); float inY = smoothstep(-14.2, -13.2, q.y) * smoothstep(7.4, 6.4, q.y);
  return a * inX * inY;
}
float window(vec3 p) { vec3 r = normalize(cross(vec3(0.0, 1.0, 0.0), uSun)); vec3 u = cross(uSun, r); vec3 d = p - vec3(uRoom.x * 0.5, uRoom.y * 0.56, -1.4); return 0.20 + 0.80 * pane(vec2(dot(d, r) + 2.7, dot(d, u) + 3.0)); }
float shade(vec3 p, vec3 n) {
  vec4 s = uSh * vec4(p + n * uShP.y, 1.0); vec3 c = s.xyz * 0.5 + 0.5; vec2 e = abs(s.xy); float edge = 1.0 - smoothstep(0.86, 0.99, max(e.x, e.y)); if (edge <= 0.0 || c.z > 1.0) return 1.0;
  float t = uShP.x; float a = 0.0; c.z -= uShP.z;
#ifdef SOFT
  a += texture(uShT, vec3(c.xy + vec2(-0.7, -1.9) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(1.9, -0.7) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(0.7, 1.9) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(-1.9, 0.7) * t, c.z));
  a += texture(uShT, vec3(c.xy + vec2(-2.6, -2.4) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(2.4, -2.6) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(2.6, 2.4) * t, c.z)); a += texture(uShT, vec3(c.xy + vec2(-2.4, 2.6) * t, c.z)); a += texture(uShT, vec3(c.xy, c.z));
  a /= 9.0;
#else
  // quatre lectures bien placées valent une tente de trois cases sur trois : le bord reste lisse, sans marches
  vec2 uv = c.xy / t; vec2 b = floor(uv + 0.5); vec2 st = uv + 0.5 - b; b = (b - 0.5) * t; vec2 w0 = 3.0 - 2.0 * st; vec2 w1 = 1.0 + 2.0 * st; vec2 o0 = ((2.0 - st) / w0 - 1.0) * t; vec2 o1 = (st / w1 + 1.0) * t;
  a = (w0.x * w0.y * texture(uShT, vec3(b + o0, c.z)) + w1.x * w0.y * texture(uShT, vec3(b + vec2(o1.x, o0.y), c.z)) + w0.x * w1.y * texture(uShT, vec3(b + vec2(o0.x, o1.y), c.z)) + w1.x * w1.y * texture(uShT, vec3(b + o1, c.z))) / 16.0;
#endif
  return mix(1.0, a, edge);
}
/** La pièce, vue dans une direction ; [b] : flou du reflet. */
vec3 env(vec3 r, float b) {
  vec3 c = mix(vec3(0.42, 0.29, 0.19), vec3(0.62, 0.58, 0.52), smoothstep(-0.35 - b, 0.25 + b, r.y));
  c = mix(c, vec3(0.86, 0.85, 0.82), smoothstep(0.3 - b * 0.5, 1.0, r.y));
  c = mix(c, vec3(0.50, 0.36, 0.24), smoothstep(0.35 - b, 0.9, -r.z) * 0.75);
  // la grande fenêtre à gauche, ses quatre carreaux
  vec3 w = normalize(vec3(-0.80, 0.46, 0.62)); float d = dot(r, w);
  if (d > 0.0) { vec3 x = normalize(cross(vec3(0.0, 1.0, 0.0), w)); vec3 y = cross(w, x); vec2 q = vec2(dot(r, x), dot(r, y)) / d; vec2 a = abs(q); float s = 0.02 + b * 0.55;
    float in0 = smoothstep(0.40 + s, 0.40 - s, a.x) * smoothstep(0.56 + s, 0.56 - s, a.y); float bar = mix(smoothstep(0.012, 0.03, a.x) * smoothstep(0.012, 0.03, abs(a.y - 0.05)), 1.0, smoothstep(0.03, 0.2, b));
    c += vec3(2.9, 2.75, 2.45) * in0 * bar * (1.0 - 0.45 * b); }
  return c;
}
uniform vec2 uCoc;
float focus(vec3 p) { float d = abs(dot(p - uEye, uFocus.xyz) - uFocus.w); return clamp((d - uCoc.x) * uCoc.y, 0.0, 1.0); }
"""
    private const val TONE = """
vec3 tone(vec3 c) { c *= 0.80; float l = dot(c, vec3(0.25, 0.62, 0.13)); c = mix(vec3(l), c, mix(1.0, 0.78, smoothstep(0.35, 1.3, l))); c = (c * (2.30 * c + 0.07)) / (c * (2.18 * c + 0.62) + 0.15); return pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2)); }
vec3 lin(vec3 c) { return c * c * (0.35 + 0.65 * c); }
"""

    fun solidVs() = HEAD + """
layout(location = 0) in vec3 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec2 aUv; layout(location = 3) in vec4 aC; layout(location = 4) in vec4 aX;
uniform mat4 uVp; uniform mat4 uM; uniform vec4 uTint;
out vec3 vP; out vec3 vN; out vec2 vUv; out vec3 vC; out float vA; flat out int vMat; out vec3 vG;
void main() { vec4 p = uM * vec4(aP, 1.0); vP = p.xyz; vN = mat3(uM) * aN.xyz; vUv = aUv; vMat = int(aC.a * 255.0 + 0.5); vC = aC.rgb; if (uTint.a > 0.5 && aC.r > 0.99 && aC.g > 0.99 && aC.b > 0.99) vC = uTint.rgb; vA = aX.x; vG = mat3(uM) * vec3(1.0, 0.0, 0.0); gl_Position = uVp * p; }
"""
    fun solidFs(soft: Boolean, bump: Boolean) = HEAD + "#define WALLZ (${WALL_Z})\n" + (if (soft) "#define SOFT\n" else "") + (if (bump) "#define BUMP\n" else "") + LIGHT + TONE + """
in vec3 vP; in vec3 vN; in vec2 vUv; in vec3 vC; in float vA; flat in int vMat; in vec3 vG;
uniform sampler2DArray uTex; uniform vec4 uGlow; uniform float uAlpha;
out vec4 o;
/** Le fil fin s'efface avant de devenir plus petit que l'image : rien ne scintille. */
vec4 grain(vec2 q, float l) { float px = max(length(dFdx(q)), length(dFdy(q))) * 512.0; return texture(uTex, vec3(q, l), 2.6 * smoothstep(0.35, 2.2, px)); }
void main() {
  vec3 n = normalize(vN); vec3 v = normalize(uEye - vP); if (dot(n, v) < 0.0 && uAlpha > 1.5) n = -n; vec3 col = lin(vC); float rough = 0.6; float metal = 0.0; float relief = 0.0; vec4 t; float dist = length(uEye - vP);
  if (vMat == 0) { t = grain(vUv * vec2(0.17, 0.46), 0.0); col *= mix(vec3(0.60, 0.47, 0.35), vec3(1.12, 1.10, 1.06), t.r * 1.40 - 0.14); col *= 1.0 - 0.26 * t.b; rough = 0.52; relief = 0.0045; }
  else if (vMat == 4) { vec2 q = vUv + vec2(0.9 * sin(vUv.y * 0.43), 0.16 * sin(vUv.x * 0.37 + 0.8) + 0.10 * sin(vUv.x * 0.83)); t = grain(q * vec2(0.072, 0.21), 1.0); col *= mix(vec3(0.60, 0.48, 0.37), vec3(1.15, 1.12, 1.06), t.r * 1.35 - 0.12); col *= 1.0 - 0.18 * t.b; rough = 0.60; relief = 0.007;
    // le joint entre deux planches : plus fin qu'un pixel, il s'éclaircit au lieu de se hacher
    if (vP.z < WALLZ + 0.004) { float ph = (uRoom.y + 1.1) / (floor((uRoom.y + 1.1) / 1.5) + 1.0); float j = abs(fract((vP.y + 0.4) / ph + 0.5) - 0.5) * ph; float px = max(length(vec2(dFdx(vP.y), dFdy(vP.y))), 1e-4) * 1.4; float g = 0.026 + px; col *= (1.0 - 0.86 * clamp((0.007 + 0.5 * px - j) / px, 0.0, min(1.0, 0.014 / px))) * (1.0 - 0.30 * (1.0 - smoothstep(0.0, g, j)) * min(1.0, 0.030 / g)); }
  }
  else if (vMat == 5) { t = grain(vUv * vec2(0.075, 0.24), 2.0); col *= mix(vec3(0.42, 0.32, 0.25), vec3(1.30, 1.22, 1.12), t.r * 1.5 - 0.15); col *= 1.0 - 0.22 * t.b; rough = 0.44; relief = 0.006; }
  else if (vMat == 6) { t = texture(uTex, vec3(vP.xy * 0.11, 3.0)); col *= 0.90 + 0.20 * t.r; rough = 0.95; relief = 0.012; }
  else if (vMat == 1) { t = grain(vUv * vec2(0.24, 0.8), 0.0); col *= 0.95 + 0.14 * (t.a - 0.5) + 0.26 * (t.r - 0.45); rough = 0.74; relief = 0.0030;
#ifdef BUMP
    // la peinture s'use sur les arêtes : là où la surface tourne court, le bois revient par touches
    float turn = length(fwidth(vN)) / max(length(fwidth(vP)), 1e-5); float wear = smoothstep(13.0, 30.0, turn) * smoothstep(0.44, 0.66, t.r * 0.55 + t.a * 0.45) * smoothstep(13.0, 5.0, dist); col = mix(col, vec3(0.46, 0.29, 0.155) * (0.75 + 0.5 * t.r), 0.62 * wear); rough = mix(rough, 0.6, wear);
#endif
  }
  else if (vMat == 7) { t = texture(uTex, vec3(vUv * 1.3, 3.0)); col *= 0.80 + 0.40 * t.a; rough = 0.98; relief = 0.02; }
  else { t = grain(vUv * vec2(0.22, 1.1), 0.0); metal = 1.0; rough = (vMat == 3 ? 0.30 : 0.34) + 0.25 * (t.a - 0.5); relief = 0.0010; }
#ifdef BUMP
  { vec3 dx = dFdx(vP); vec3 dy = dFdy(vP); float hx = dFdx(t.a); float hy = dFdy(t.a); vec3 r1 = cross(dy, n); vec3 r2 = cross(n, dx); float det = dot(dx, r1); vec3 g = (r1 * hx + r2 * hy) * sign(det); n = normalize(abs(det) * n - g * relief * smoothstep(26.0, 6.0, dist)); }
#endif
  float ndl = dot(n, uSun); float lit = smoothstep(-0.10, 1.0, ndl) * 1.05; float ao = vA; float sh = lit > 0.0 ? shade(vP, normalize(vN)) : 0.0; vec3 sunC = SUNC * window(vP) * sh; vec3 caust = vec3(0.0); float press = 1.0;
  for (int i = 0; i < uBalls; i++) {
    vec3 q = uBall[i].xyz - vP; float r = uBall[i].w; float d2 = dot(q, q); if (d2 > 30.0) continue; float d = sqrt(d2);
    ao *= 1.0 - 0.75 * clamp(dot(n, q) / d, 0.0, 1.0) * min(1.0, r * r / d2 * 1.15);
    // le point de contact : presque pas de lumière sous la bille, un liseré fondu tout autour
    float touch = exp(-max(d - r, 0.0) / (0.085 * r)); touch *= smoothstep(-0.1, 0.5, dot(n, q) / d); ao *= 1.0 - 0.72 * touch; press *= 1.0 - 0.80 * touch;
    float along = dot(q, uSun); if (along > 0.0) { vec3 off = q - uSun * along; float m = length(off) / r; float soft = 0.10 + along * 0.10; float in1 = 1.0 - smoothstep(1.0 - soft, 1.0 + soft, m); float fade = 1.0 / (1.0 + along * 0.55); sunC *= 1.0 - 0.72 * in1 * mix(0.55, 1.0, fade);
      float foc = exp(-m * m * 9.0) * 1.5 + 0.35 * smoothstep(0.75, 0.95, m) * (1.0 - smoothstep(0.95, 1.08, m)); caust += uBallC[i].rgb * foc * in1 * fade; }
  }
  sunC = (sunC + SUNC * window(vP) * sh * caust * 1.25) * press;
  vec3 h = normalize(uSun + v); float nh = max(dot(n, h), 0.0); float nv = max(dot(n, v), 0.02); vec3 rfl = reflect(-v, n); vec3 c;
  vec3 amb = mix(vec3(0.30, 0.22, 0.17), vec3(0.44, 0.49, 0.58), n.y * 0.5 + 0.5) + vec3(0.30, 0.31, 0.33) * max(0.0, dot(n, normalize(vec3(-0.7, 0.25, 0.65)))) + vec3(0.12) * max(0.0, n.z);
  if (metal < 0.5) {
    c = col * (amb * ao + sunC * lit); float a = rough * rough; float d = nh * nh * (a * a - 1.0) + 1.0; float sp = a * a / (3.14159 * d * d) * 0.055 / (0.35 + 0.65 * nv); c += sunC * lit * sp;
    float fr = 0.035 + 0.40 * pow(1.0 - nv, 5.0); c += env(rfl, rough) * fr * ao * (1.0 - rough) * 0.9;
  } else {
    // brossé : le reflet s'étale en travers des rayures
    vec3 g = normalize(vG + 1e-3); vec3 e = env(rfl, 0.38) * 0.5 + 0.25 * env(normalize(rfl + g * 0.35), 0.45) + 0.25 * env(normalize(rfl - g * 0.35), 0.45); e *= mix(vec3(0.42), vec3(1.30), smoothstep(0.25, 1.15, dot(e, vec3(0.33)))); float d = pow(nh, 38.0) * 1.6 + pow(nh, 7.0) * 0.35;
    c = col * (e * 1.02 * mix(0.45, 1.0, ao) + amb * 0.22 * ao + sunC * (d + 0.20 * lit)); c = mix(c, e, 0.35 * pow(1.0 - nv, 5.0));
  }
  float rim = pow(1.0 - nv, 2.2); c = mix(c, uGlow.rgb, uGlow.a * (0.16 + 0.62 * rim)); c += uGlow.rgb * uGlow.a * 0.10;
  float al = min(uAlpha, 1.0); o = vec4(tone(c), uAlpha < 1.0 ? al : focus(vP));
}
"""
    fun shadowVs() = HEAD + "layout(location = 0) in vec3 aP; uniform mat4 uVp; uniform mat4 uM; void main() { gl_Position = uVp * (uM * vec4(aP, 1.0)); }"
    fun shadowFs() = HEAD + "void main() {}"

    fun glassFs() = HEAD + LIGHT + TONE + """
in vec3 vP; in vec3 vN; in vec2 vUv; in vec3 vC; in float vA; flat in int vMat; in vec3 vG;
uniform float uBack; uniform vec4 uGlow; uniform float uAlpha;
out vec4 o;
void main() {
  vec3 n = normalize(vN); vec3 v = normalize(uEye - vP); if (dot(n, v) < 0.0) n = -n; float nv = max(dot(n, v), 0.0); float f = 0.07 + 0.93 * pow(1.0 - nv, 3.2); vec3 tint = lin(vC); vec3 e = env(reflect(-v, n), 0.03); vec3 h = normalize(uSun + v);
  vec3 c = e * f * 0.85 + SUNC * window(vP) * pow(max(dot(n, h), 0.0), 380.0) * 5.0; float body = mix(0.06, 0.50, pow(1.0 - nv, 2.4)); c += tint * body * (0.62 + 0.3 * window(vP)); float a = clamp(f * 0.72 + body, 0.0, 0.92) * uBack;
  c = mix(c, uGlow.rgb, uGlow.a * 0.3); vec3 q = tone(c * uBack / max(a, 0.02)); o = vec4(q * a * uAlpha, a * uAlpha);
}
"""

    fun ballVs() = HEAD + "layout(location = 0) in vec3 aP; uniform mat4 uVp; uniform vec4 uC; out vec3 vP; void main() { vec3 p = uC.xyz + aP * uC.w; vP = p; gl_Position = uVp * vec4(p, 1.0); }"
    fun ballFs(steps: Int, soft: Boolean) = HEAD + (if (soft) "#define SOFT\n" else "") + "#define STEPS $steps\n" + LIGHT + TONE + """
in vec3 vP; uniform vec4 uC; uniform vec4 uQ; uniform vec3 uA; uniform vec3 uB; uniform vec3 uK; uniform vec4 uType; uniform vec3 uUnder; uniform vec4 uGlow; uniform float uClay;
out vec4 o;
vec3 rot(vec3 p) { return p + 2.0 * cross(-uQ.xyz, cross(-uQ.xyz, p) + uQ.w * p); }
/** Les rubans pris dans le verre : (couleur, opacité) en un point de la bille. */
vec4 swirl(vec3 p) {
  float r = length(p.xy); float a = atan(p.y, p.x) + p.z * uType.x + r * 1.1 + 0.30 * sin(p.z * 3.1 + 0.7); float k = uType.y; float pole = smoothstep(0.96, 0.55, abs(p.z)); float len = 0.80 * sqrt(max(0.0, 1.0 - p.z * p.z));
  float w = cos(a * k); float s = smoothstep(uType.z, 1.0, w) * smoothstep(len, len - 0.10, r) * smoothstep(0.02, 0.14, r) * pole; float side = sin(a * k);
  vec4 c = vec4(mix(uA, uB, smoothstep(-0.45, 0.45, side)), s);
  // de fins filets blancs, près de la surface
  float f = smoothstep(0.90, 0.985, cos(a * k * 3.0 + p.z * 1.4)) * smoothstep(0.07, 0.02, abs(r - 0.86 * sqrt(max(0.0, 1.0 - p.z * p.z * 0.92)))) * uType.w * pole; c = mix(c, vec4(0.95, 0.93, 0.88, 1.0), f); return c;
}
void main() {
  vec3 rd = normalize(vP - uEye); vec3 oc = uEye - uC.xyz; float b = dot(oc, rd); float h = b * b - dot(oc, oc) + uC.w * uC.w; float t = -b - sqrt(max(h, 0.0)); vec3 p = (oc + rd * t) / uC.w; vec3 n = normalize(p); vec3 wp = uC.xyz + n * uC.w;
  float nv = max(-dot(rd, n), 0.0); float f = 0.045 + 0.955 * pow(1.0 - nv, 5.0); float sh = shade(wp, n); float win = window(wp); vec3 sun = SUNC * win * mix(0.25, 1.0, sh);
  if (uClay > 0.5) {
    // terre cuite peinte : une couleur, une bande, un grain fin ; aucun éclat, à peine un reflet au bord
    vec3 m = rot(n); vec3 g = floor(m * 34.0); float gr = fract(sin(dot(g, vec3(12.9, 78.2, 37.7))) * 4375.5); vec3 base = mix(uB, uA, smoothstep(0.17, 0.21, abs(m.z))) * (0.90 + 0.14 * gr);
    vec3 amb = mix(vec3(0.36, 0.28, 0.21), vec3(0.60, 0.62, 0.68), n.y * 0.5 + 0.5); vec3 k = base * (amb * 0.80 + SUNC * win * mix(0.10, 1.0, sh) * max(dot(n, uSun), 0.0) * 0.80) + env(reflect(rd, n), 0.6) * pow(1.0 - nv, 4.0) * 0.16; k = mix(k, uGlow.rgb, uGlow.a * pow(1.0 - nv, 2.0)); o = vec4(tone(k), focus(wp)); return;
  }
  vec3 q = refract(rd, n, 0.66); float len = -2.0 * dot(q, n); vec3 e = n + q * len; vec3 li = rot(uSun);
  vec3 a = rot(n); vec3 d = rot(q); float st = len / float(STEPS); vec3 acc = vec3(0.0); float tr = 1.0;
  for (int i = 0; i < STEPS; i++) { vec3 x = a + d * st * (float(i) + 0.5); vec4 s = swirl(x); float al = 1.0 - pow(1.0 - s.a * 0.93, st * 9.0); vec3 g = normalize(vec3(x.xy, 0.001)); float l = 0.62 + 0.38 * dot(g, li) * sign(dot(g, -d)) ; float deep = 0.75 + 0.25 * dot(x, li); acc += tr * al * s.rgb * (sun * 0.72 * l * deep + vec3(0.42, 0.42, 0.44)); tr *= 1.0 - al; if (tr < 0.03) break; }
  // ce qu'on voit à travers : la pièce à l'envers, le bois clair dessous
  vec3 out1 = refract(q, -normalize(e), 1.5); if (dot(out1, out1) < 0.01) out1 = reflect(q, -normalize(e)); vec3 back = env(out1, 0.10) * 0.72; back = mix(back, uUnder, smoothstep(0.1, -0.7, out1.y) * 0.65); vec3 absorb = exp(-(1.0 - uK) * len * 0.62); back *= absorb;
  // le soleil concentré au fond de la bille
  float foc = pow(max(dot(normalize(e), -uSun), 0.0), 26.0); back += sun * uK * foc * 1.5;
  vec3 c = acc * mix(vec3(1.0), absorb, 0.35) + back * tr; vec3 rf = reflect(rd, n); c = c * (1.0 - f) + env(rf, 0.0) * f; vec3 hv = normalize(uSun - rd); c += sun * pow(max(dot(n, hv), 0.0), 900.0) * 7.0 + sun * pow(max(dot(n, hv), 0.0), 60.0) * 0.06;
  c *= mix(0.72, 1.0, smoothstep(-1.0, 0.1, n.y)); c = mix(c, uGlow.rgb, uGlow.a * pow(1.0 - nv, 2.0)); o = vec4(tone(c), focus(wp));
}
"""

    /** Vignettes : lueurs d'aimant, étincelles, poussière dans la lumière. Une instance : centre et taille, couleur et sorte. */
    fun fxVs() = HEAD + "layout(location = 0) in vec2 aQ; layout(location = 1) in vec4 aC; layout(location = 2) in vec4 aK; layout(location = 3) in vec4 aR; uniform mat4 uVp; uniform vec3 uRt; uniform vec3 uUp; out vec2 vQ; out vec4 vK; flat out float vT; void main() { float c = cos(aR.y); float s = sin(aR.y); vec2 q = vec2(aQ.x * c - aQ.y * s, aQ.x * s + aQ.y * c * aR.z); vQ = aQ; vK = aK; vT = aR.x; gl_Position = uVp * vec4(aC.xyz + (uRt * q.x + uUp * q.y) * aC.w, 1.0); }"
    fun fxFs() = HEAD + """
in vec2 vQ; in vec4 vK; flat in float vT; out vec4 o;
void main() { float r = length(vQ); float a;
  if (vT < 0.5) a = exp(-r * r * 4.5) * smoothstep(1.0, 0.8, r);
  else if (vT < 1.5) a = smoothstep(0.10, 0.0, abs(r - 0.78)) + 0.22 * exp(-r * r * 3.0) * smoothstep(1.0, 0.8, r);
  else if (vT < 2.5) { vec2 q = abs(vQ); a = smoothstep(0.95, 0.80, max(q.x, q.y)); }
  else { vec2 q = abs(vQ); a = exp(-r * r * 9.0) + 0.6 * max(0.0, 1.0 - q.x * 9.0) * (1.0 - q.y) + 0.6 * max(0.0, 1.0 - q.y * 9.0) * (1.0 - q.x); }
  a *= vK.a; if (a < 0.004) discard; o = vec4(vK.rgb * a, a * (vT > 1.5 && vT < 2.5 ? 1.0 : 0.35)); }
"""
    const val QUAD_VS = "#version 300 es\nlayout(location = 0) in vec2 aQ; out vec2 vUv; void main() { vUv = aQ * 0.5 + 0.5; gl_Position = vec4(aQ, 0.0, 1.0); }"
    /** Demi-taille : garde la couleur et le flou voulu ; ce qui est net ne bave pas sur le flou. */
    fun downFs() = HEAD + "in vec2 vUv; uniform sampler2D uT; uniform vec2 uPx; out vec4 o; void main() { vec4 a = texture(uT, vUv + uPx * vec2(-0.5, -0.5)); vec4 b = texture(uT, vUv + uPx * vec2(0.5, -0.5)); vec4 c = texture(uT, vUv + uPx * vec2(-0.5, 0.5)); vec4 d = texture(uT, vUv + uPx * vec2(0.5, 0.5)); float w = 0.05 + a.a, x = 0.05 + b.a, y = 0.05 + c.a, z = 0.05 + d.a; o = vec4((a.rgb * w + b.rgb * x + c.rgb * y + d.rgb * z) / (w + x + y + z), max(max(a.a, b.a), max(c.a, d.a))); }"
    /** Disque de seize points, plus large là où l'image est floue ; les points brillants comptent plus : ils font des pastilles. */
    fun bokehFs() = HEAD + """
in vec2 vUv; uniform sampler2D uT; uniform vec2 uPx; uniform float uR; out vec4 o;
void main() { vec4 m = texture(uT, vUv); float r = m.a; vec3 c = m.rgb; float w = 1.0; float ga = 2.399963; float mx = r;
  for (int i = 1; i < 23; i++) { float k = sqrt(float(i) / 22.0); vec2 d = vec2(cos(float(i) * ga), sin(float(i) * ga)) * k; vec4 s = texture(uT, vUv + d * uPx * uR * max(0.18, r)); float lum = dot(s.rgb, vec3(0.3, 0.6, 0.1)); float q = smoothstep(k * r * 0.55 - 0.08, k * r * 0.55 + 0.08, s.a) * (0.6 + 2.6 * pow(lum, 5.0)); c += s.rgb * q; w += q; mx += s.a; }
  o = vec4(c / w, mx / 23.0); }
"""
    fun glowFs() = HEAD + "in vec2 vUv; uniform sampler2D uT; uniform vec2 uD; uniform float uCut; out vec4 o; void main() { vec3 c = vec3(0.0); float w = 0.0; for (int i = -5; i <= 5; i++) { float k = exp(-float(i * i) / 12.0); vec3 s = texture(uT, vUv + uD * float(i)).rgb; float l = max(s.r, max(s.g, s.b)); s *= smoothstep(uCut, 1.0, l); c += s * k; w += k; } o = vec4(c / w, 1.0); }"
    fun finalFs(aa: Boolean, dof: Boolean) = HEAD + (if (aa) "#define AA\n" else "") + (if (dof) "#define DOF\n" else "") + """
in vec2 vUv; uniform sampler2D uT; uniform sampler2D uB; uniform sampler2D uG; uniform vec2 uPx; uniform vec4 uFade; uniform float uAsp; out vec4 o;
void main() { vec4 s = texture(uT, vUv); vec3 c = s.rgb;
#ifdef AA
  { vec3 l = vec3(0.3, 0.6, 0.1); float a = dot(texture(uT, vUv + uPx * vec2(-1.0, -1.0)).rgb, l); float b = dot(texture(uT, vUv + uPx * vec2(1.0, -1.0)).rgb, l); float d = dot(texture(uT, vUv + uPx * vec2(-1.0, 1.0)).rgb, l); float e = dot(texture(uT, vUv + uPx * vec2(1.0, 1.0)).rgb, l); float m = dot(c, l); float lo = min(m, min(min(a, b), min(d, e))); float hi = max(m, max(max(a, b), max(d, e)));
    if (hi - lo > 0.045) { vec2 g = vec2(-((a + b) - (d + e)), (a + d) - (b + e)); g /= (min(abs(g.x), abs(g.y)) + 0.03); g = clamp(g, -6.0, 6.0) * uPx; vec3 p = 0.5 * (texture(uT, vUv + g * -0.1667).rgb + texture(uT, vUv + g * 0.1667).rgb); vec3 q = p * 0.5 + 0.25 * (texture(uT, vUv + g * -0.5).rgb + texture(uT, vUv + g * 0.5).rgb); float k = dot(q, l); c = k < lo || k > hi ? p : q; } }
#endif
#ifdef DOF
  vec4 b1 = texture(uB, vUv); c = mix(c, b1.rgb, smoothstep(0.08, 0.42, max(s.a, b1.a * 0.75)));
#endif
  c += texture(uG, vUv).rgb * 0.30; vec2 q = (vUv - 0.5) * vec2(min(1.0, uAsp), min(1.0, 1.0 / uAsp)); c *= 1.0 - 0.62 * dot(q, q); c = mix(c, c * c * (3.0 - 2.0 * c), 0.22); c = mix(vec3(dot(c, vec3(0.3, 0.6, 0.1))), c, 1.08); c = mix(c, uFade.rgb, uFade.a);
  float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))); o = vec4(c + (n - 0.5) / 255.0, 1.0); }
"""
}
