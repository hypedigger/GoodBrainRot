package com.goodbrainrot.app.ui.lab

// ===========================================================================
// « Le petit laboratoire » — les programmes de la carte graphique (OpenGL ES 3.0).
//
// Une seule lumière porte des ombres : la lampe chaude au-dessus de l'établi, dont l'ombre est nette au contact et s'adoucit en
// s'éloignant. Le reste vient de la pièce elle-même, filmée une fois en cube : elle éclaire les creux, se reflète dans les métaux
// et les verres, et sert de fond flou. Une petite carte vue de dessous donne l'ombre et la couleur que chaque objet pose sur le
// bois. Les couleurs sortent développées ; le canal alpha garde le flou de profondeur.
// ===========================================================================
internal object LabShaders {
    const val HEAD = "#version 300 es\nprecision highp float; precision highp int; precision highp sampler2D; precision highp sampler2DArray; precision highp sampler2DShadow; precision highp samplerCube;\n"
    const val ENV_MAX = 6.0

    private const val FRAME = """
uniform mat4 uVP; uniform mat4 uSh; uniform vec3 uEye; uniform vec4 uKey; uniform vec3 uKeyC; uniform vec4 uPool; uniform vec4 uFocus; uniform vec4 uCoc; uniform float uTime; uniform vec4 uGrid; uniform vec4 uLampP[3]; uniform vec4 uLampC[3]; uniform vec4 uAoBox;
float coc(vec3 p) { float d = dot(p - uEye, uFocus.xyz) - uFocus.w; return clamp(d > 0.0 ? (d - uCoc.x) * uCoc.y : (-d - uCoc.x) * uCoc.z, 0.0, 1.0); }
/** Développe : hautes lumières douces, teintes vives gardées. */
vec3 film(vec3 c) { vec3 t = (c * (2.40 * c + 0.05)) / (c * (2.30 * c + 0.60) + 0.13); float l = max(dot(c, vec3(0.27, 0.62, 0.11)), 1e-4); float m = (l * (2.40 * l + 0.05)) / (l * (2.30 * l + 0.60) + 0.13); return pow(clamp(mix(t, c * (m / l), 0.40), 0.0, 1.0), vec3(1.0 / 2.2)); }
/** L'aquarium : milieu (x, z) et demi-tailles ; fond, surface, agitation, et s'il y en a un. Ronds dans l'eau : place, âge, force. */
uniform vec4 uPondA; uniform vec4 uPondB; uniform vec4 uRing[12];
/** Hauteur de l'eau (x) et sa pente (yz). */
vec3 sea(vec2 p) {
  float w = uPondB.z, t = uTime; vec3 s = vec3(0.0); vec2 k; float a; k = vec2(2.6, 1.1); a = dot(p, k) + t * 1.9; s += vec3(sin(a), cos(a) * k) * 0.42; k = vec2(-3.4, 2.7); a = dot(p, k) + t * 2.6; s += vec3(sin(a), cos(a) * k) * 0.26; k = vec2(5.1, 6.3); a = dot(p, k) - t * 3.7; s += vec3(sin(a), cos(a) * k) * 0.13; k = vec2(-9.0, 7.0); a = dot(p, k) + t * 5.0; s += vec3(sin(a), cos(a) * k) * 0.06; s *= w;
  for (int i = 0; i < 12; i++) { vec4 r = uRing[i]; if (r.w <= 0.0) continue; vec2 d = p - r.xy; float l = length(d) + 1e-3, q = l - 0.06 - r.z * 0.80, f = r.w * (1.0 - r.z / 2.0); f *= f / r.w; float e = exp(-q * q * (q > 0.0 ? 60.0 : 14.0)) * f * 0.020; float c = q * 24.0; s += vec3(e * cos(c), -d / l * e * 24.0 * sin(c)); }
  return s;
}
bool inPond(vec3 w) { return uPondB.w > 0.5 && all(lessThan(abs(w.xz - uPondA.xy), uPondA.zw)) && w.y < uPondB.y + 0.10; }
vec2 cell(vec2 i) { vec2 h = fract(sin(vec2(dot(i, vec2(127.1, 311.7)), dot(i, vec2(269.5, 183.3)))) * 43758.5453); return 0.5 + 0.42 * sin(uTime * 1.1 + 6.2832 * h); }
/** Les reflets qui dansent au fond : la lumière se rassemble le long des bords de cellules qui bougent. */
float net(vec2 p) { vec2 i = floor(p), f = p - i; float a = 9.0, b = 9.0; for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) { vec2 g = vec2(float(x), float(y)); vec2 r = g + cell(i + g) - f; float d = dot(r, r); if (d < a) { b = a; a = d; } else if (d < b) b = d; } return sqrt(b) - sqrt(a); }
float dapple(vec2 p) {
  p += 0.10 * vec2(sin(p.y * 7.0 + uTime * 0.9) + 0.6 * sin(p.y * 13.0 - uTime * 1.3), sin(p.x * 6.0 - uTime * 0.8) + 0.6 * sin(p.x * 11.0 + uTime * 1.1)); float a = net(p * 2.3);
#ifdef SOFT
  float b = net(mat2(0.80, 0.60, -0.60, 0.80) * p * 3.1 + 7.3); return 1.5 * exp(-(a + b) * 3.6) + 0.55 * exp(-a * 7.0) * (0.35 + 0.65 * exp(-b * 2.0)) + 0.10;
#else
  return 1.1 * exp(-a * 5.5) + 0.10;
#endif
}
/** [k] : force de l'effet, plus douce sur les objets pour qu'on les reconnaisse. Ce que l'eau traversée entre l'œil et [w] fait d'une couleur : le rouge se perd, le bleu-vert vient, plus profond vers le bas. */
vec3 pond(vec3 c, vec3 w, float k) {
  if (uPondB.w < 0.5) return c; vec3 d = w - uEye; d += vec3(lessThan(abs(d), vec3(1e-5))) * 1e-4; vec3 lo = vec3(uPondA.x - uPondA.z, uPondB.x - 0.02, uPondA.y - uPondA.w), hi = vec3(uPondA.x + uPondA.z, uPondB.y, uPondA.y + uPondA.w); vec3 a = (lo - uEye) / d, b = (hi - uEye) / d; vec3 n = min(a, b), f = max(a, b); float t0 = max(max(n.x, n.y), max(n.z, 0.0)), t1 = min(min(f.x, f.y), min(f.z, 1.0)); if (t1 <= t0) return c;
  float l = (t1 - t0) * length(d); float y = uEye.y + d.y * mix(t0, t1, 0.62); float deep = clamp((uPondB.y - y) / (uPondB.y - uPondB.x), 0.0, 1.0); vec3 s = mix(vec3(0.120, 0.54, 0.55), vec3(0.010, 0.150, 0.250), smoothstep(0.0, 0.90, deep)); float far = clamp(uPondB.y - w.y, 0.0, uPondB.y - uPondB.x);
  return c * exp((-l * vec3(0.72, 0.17, 0.13) - far * vec3(0.55, 0.15, 0.07)) * k) + s * (1.0 - exp((-l * 0.62 - far * 0.42) * k));
}
"""
    /** La pièce, vue comme lumière. */
    private const val ENV = """
uniform samplerCube uEnv; uniform vec4 uSH[9]; uniform float uRoom;
vec3 env(vec3 d, float rough) { vec3 c = textureLod(uEnv, d, rough * 5.0).rgb; return c * c * ($ENV_MAX * uRoom); }
vec3 sky(vec3 n) { return uRoom * max(uSH[0].rgb + uSH[1].rgb * n.y + uSH[2].rgb * n.z + uSH[3].rgb * n.x + uSH[4].rgb * (n.x * n.y) + uSH[5].rgb * (n.y * n.z) + uSH[6].rgb * (3.0 * n.z * n.z - 1.0) + uSH[7].rgb * (n.x * n.z) + uSH[8].rgb * (n.x * n.x - n.y * n.y), 0.0); }
"""
    private const val LIT = """
uniform sampler2DShadow uShT; uniform sampler2D uShD; uniform sampler2D uAoN; uniform sampler2D uAoW;
float ign(vec2 p) { return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715)))); }
/** Ombre de la lampe : on cherche ce qui cache, puis on adoucit selon l'écart. */
float shade(vec3 wp, vec3 n) {
  float nl = dot(n, uKey.xyz); vec3 p = (uSh * vec4(wp + n * (0.012 + 0.02 * (1.0 - clamp(nl, 0.0, 1.0))), 1.0)).xyz * 0.5 + 0.5; if (p.x < 0.01 || p.y < 0.01 || p.x > 0.99 || p.y > 0.99) return 1.0; p.z = min(p.z, 0.9995) - 0.0004;
  float an = ign(gl_FragCoord.xy) * 6.2832; vec2 r = vec2(cos(an), sin(an));
#ifdef SOFT
  float s = 0.0, k = 0.0, z0 = textureLod(uShD, p.xy, 0.0).r; if (z0 < p.z) { s = z0; k = 1.0; } for (int i = 0; i < 10; i++) { float a = float(i) * 2.399963; float q = sqrt((float(i) + 0.5) / 10.0) * uPool.w; vec2 o = vec2(cos(a), sin(a)) * q; o = vec2(o.x * r.x - o.y * r.y, o.x * r.y + o.y * r.x); float z = textureLod(uShD, p.xy + o, 0.0).r; if (z < p.z) { s += z; k += 1.0; } }
  if (k < 0.5) return 1.0; float w = clamp((p.z - s / k) * uPool.z, 0.0012, uPool.w); float t = 0.0;
  for (int i = 0; i < 14; i++) { float a = float(i) * 2.399963 + 1.0; float q = sqrt((float(i) + 0.5) / 14.0) * w; vec2 o = vec2(cos(a), sin(a)) * q; o = vec2(o.x * r.x - o.y * r.y, o.x * r.y + o.y * r.x); t += texture(uShT, vec3(p.xy + o, p.z)); } return t / 14.0;
#else
  float w = 0.0035, t = 0.0; for (int i = 0; i < 5; i++) { float a = float(i) * 2.399963; vec2 o = vec2(cos(a), sin(a)) * sqrt((float(i) + 0.5) / 5.0) * w; o = vec2(o.x * r.x - o.y * r.y, o.x * r.y + o.y * r.x); t += texture(uShT, vec3(p.xy + o, p.z)); } return t / 5.0;
#endif
}
/** Ce que les objets posés près d'ici cachent (a) et renvoient (rgb). */
vec4 near4(vec3 wp, out float tight) { vec2 u = (wp.xz - uAoBox.xy) * uAoBox.zw; vec4 w = texture(uAoW, u); tight = texture(uAoN, u).a; return w; }
/** La lampe fait une flaque de lumière : moins forte sur les bords de l'établi. */
float pool(vec3 wp) { vec2 d = wp.xz - uPool.xy; float r = dot(d * vec2(0.80, 1.0), d * vec2(0.80, 1.0)); return 0.10 + 0.90 / (1.0 + r * r * 0.0100 + r * 0.085); }
vec3 lamps(vec3 wp, vec3 n, float wrap) { vec3 s = vec3(0.0); for (int i = 0; i < 3; i++) { if (uLampP[i].w <= 0.0) continue; vec3 v = uLampP[i].xyz - wp; float d2 = dot(v, v); float a = max(1.0 - d2 * uLampP[i].w, 0.0); s += uLampC[i].rgb * a * a / (1.0 + d2 * 4.0) * max((dot(n, v) / sqrt(d2 + 0.001) + wrap) / (1.0 + wrap), 0.0); } return s; }
float ggx(float nh, float a) { float a2 = a * a; float d = nh * nh * (a2 - 1.0) + 1.0; return a2 / (3.1416 * d * d); }
/** Réponse d'une matière : [f0] reflet de face, [sh] ombre, [ao] creux. */
vec3 surface(vec3 alb, vec3 f0, float ro, float metal, vec3 n, vec3 g, vec3 wp, float ao, float wrap) {
  vec3 V = normalize(uEye - wp); vec3 L = uKey.xyz; vec3 H = normalize(L + V); float nl = max((dot(n, L) + wrap) / (1.0 + wrap), 0.0); float nv = max(dot(n, V), 0.02); float nh = max(dot(n, H), 0.0); float a = max(ro * ro, 0.012);
  float sh = nl > 0.0 ? shade(wp, g) : 0.0; if (uPondB.w > 0.5 && inPond(wp) && wp.y < uPondB.y) sh = mix(sh, 1.0, 0.36); vec3 key = uKeyC * pool(wp) * sh; vec3 dif = alb * (1.0 - metal);
  vec3 c = dif * (key * nl + sky(n) * ao + lamps(wp, n, wrap));
  float k = (ro + 1.0) * (ro + 1.0) * 0.125; float vis = 0.25 / ((nl * (1.0 - k) + k) * (nv * (1.0 - k) + k)); vec3 F = f0 + (1.0 - f0) * pow(1.0 - max(dot(H, V), 0.0), 5.0); c += key * nl * F * min(ggx(nh, a) * vis, 24.0);
  vec4 q = ro * vec4(-1.0, -0.0275, -0.572, 0.022) + vec4(1.0, 0.0425, 1.04, -0.04); float a4 = min(q.x * q.x, exp2(-9.28 * nv)) * q.x + q.y; vec2 ab = vec2(-1.04, 1.04) * a4 + q.zw;
  vec3 R = reflect(-V, n); float so = clamp(pow(nv + ao, 1.0 + ro * 2.0) - 1.0 + ao, 0.0, 1.0) * mix(1.0, smoothstep(-0.35, 0.10, R.y + 0.25), 0.55); c += env(R, ro) * (f0 * ab.x + ab.y) * so; return c;
}
vec3 bumped(vec3 n, vec3 p, vec2 uv, vec2 s) { vec3 a = dFdx(p), b = dFdy(p); vec2 c = dFdx(uv), d = dFdy(uv); vec3 x = cross(b, n), y = cross(n, a); vec3 T = x * c.x + y * d.x, B = x * c.y + y * d.y; float k = max(dot(T, T), dot(B, B)); return k > 0.0 ? normalize(n - (T * s.x + B * s.y) * inversesqrt(k)) : n; }
"""
    /** La mousse telle que l'établi et le volcan la voient : épaisseur, trace mouillée, couleur. */
    private const val WET = """
uniform sampler2D uFoam; uniform sampler2D uDye; uniform vec4 uFoamK;
float along(vec3 w) { return w.z < uFoamK.x ? w.z : uFoamK.x + max(-w.y, 0.0); }
void wet(vec3 w, inout vec3 alb, inout float ro, inout float bump, inout float ao) { if (uFoamK.w < 0.5) return; vec2 u = (vec2(w.x, along(w)) - uGrid.xy) * uGrid.zw; if (u.x < 0.0 || u.y < 0.0 || u.x > 1.0 || u.y > 1.0) return; vec4 f = texture(uFoam, u); vec3 c = texture(uDye, u).rgb; float k = smoothstep(0.04, 0.30, f.a); alb = mix(alb, alb * (0.30 + 0.55 * c) + c * c * 0.035, k); ro = mix(ro, 0.10, k); bump *= 1.0 - 0.55 * k; ao *= 1.0 - 0.50 * smoothstep(-0.05, 0.03, f.r); }
"""

    // ------------------------------------------------------------------ objets
    const val VS = HEAD + """
layout(location = 0) in vec3 aP; layout(location = 1) in vec3 aN; layout(location = 2) in vec2 aU; layout(location = 3) in vec4 aC; layout(location = 4) in vec4 aM;
uniform mat4 uVP; uniform mat4 uM; out vec3 vW; out vec3 vN; out vec2 vU; out vec4 vC; out vec4 vM; out vec3 vO;
void main() { vec4 w = uM * vec4(aP, 1.0); vW = w.xyz; vN = mat3(uM) * aN; vU = aU; vC = aC; vM = aM; vO = aP; gl_Position = uVP * w; }
"""
    /** Pour les verres : la normale reste celle du bord, même là où un point n'est couvert qu'en partie. */
    val VS_EDGE = VS.replace("out vec3 vW; out vec3 vN;", "centroid out vec3 vW; centroid out vec3 vN;")
    const val SHADOW_FS = HEAD + "void main() {}"
    /** Vue de dessous : la couleur de l'objet, d'autant plus forte qu'il est près du bois. */
    const val AO_FS = HEAD + "in vec3 vW; in vec3 vN; in vec2 vU; in vec4 vC; in vec4 vM; in vec3 vO; uniform vec4 uTint; out vec4 o; void main() { float k = exp(-max(vW.y, 0.0) * 2.4) * uTint.a; vec3 c = vC.rgb * vC.rgb * uTint.rgb; o = vec4(c * k, k); }"

    fun thingFs(soft: Boolean) = HEAD + (if (soft) "#define SOFT\n" else "") + FRAME + ENV + LIT + WET + """
uniform mat4 uM; uniform float uAir; uniform sampler2DArray uMat; uniform vec4 uTint; uniform vec4 uGlow; uniform vec4 uCut; in vec3 vW; in vec3 vN; in vec2 vU; in vec4 vC; in vec4 vM; in vec3 vO; out vec4 o;
const float SH[8] = float[8](0.80, 0.20, 0.70, 0.60, 0.22, 0.30, 0.08, 0.80);
void main() {
  if (dot(uCut.xyz, vW) > uCut.w) discard; vec3 g = normalize(vN); bool cap = !gl_FrontFacing; if (cap) g = dot(uCut.xyz, uCut.xyz) > 0.1 ? uCut.xyz : -g; int l = int(vM.x * 255.0 + 0.5); vec2 uv = cap && dot(uCut.xyz, uCut.xyz) > 0.1 ? vW.xz * 1.3 : vU; vec3 t = texture(uMat, vec3(uv, vM.x * 255.0)).rgb; vec3 big = texture(uMat, vec3(uv * 0.23 + 0.31, 6.0)).rgb;
  vec3 alb = vC.rgb * vC.rgb * uTint.rgb; float ro = clamp(vM.y + (t.b - 0.5) * (l == 1 ? 0.25 : -0.16) + (big.b - 0.4) * 0.20 * (1.0 - vM.y), 0.04, 1.0); float bump = vM.w * 2.0; float ao = vC.a * vC.a;
  if (l == 0) alb *= mix(vec3(0.40, 0.29, 0.21), vec3(1.22, 1.20, 1.16), clamp(t.b * 1.12, 0.0, 1.0)); else alb *= mix(1.0, 0.45 + 1.0 * t.b, SH[l]); alb *= 0.90 + 0.22 * big.b;
  float dummy = bump; if (uTint.w > 1.5) wet(vW, alb, ro, bump, ao);
  // dans l'aquarium : sous l'eau, juste au-dessus de la ligne d'eau (mouillé), ou au sec dans le creux du bateau
  bool wetb = inPond(vW) && uAir < 0.5; if (uAir > 1.5 && inPond(vW)) { vec3 ln = g * mat3(uM); wetb = !(ln.y > 0.55 || dot(ln.xz, vO.xz) < 0.0); } float rise = 9.0; if (wetb) { rise = vW.y - uPondB.y - sea(vW.xz).x; float k = smoothstep(0.075, 0.02, rise); alb *= 1.0 - 0.38 * k; float dip = smoothstep(0.0, -0.06, rise); ro = mix(ro, mix(0.16, 0.80, dip * (1.0 - vM.z)), 0.75 * k); bump *= 1.0 - 0.6 * k; alb = max(mix(vec3(dot(alb, vec3(0.30, 0.55, 0.15))), alb, 1.0 + 0.40 * dip), vec3(0.0)); }
  vec3 n = bumped(g, vW, uv, (t.rg - 0.5) * bump); float tight; vec4 by = near4(vW, tight); float low = exp(-max(vW.y, 0.0) * 2.2); float under = clamp(0.5 - g.y * 0.6, 0.0, 1.0); ao *= 1.0 - 0.62 * under * low;
  vec3 c = surface(alb, mix(vec3(0.04), alb, vM.z), ro, vM.z, n, g, vW, ao, 0.0); c += alb * (1.0 - vM.z) * uKeyC * vec3(0.30, 0.17, 0.09) * pool(vW) * under * low * 0.55; c += uGlow.rgb * uGlow.a * vC.rgb;
  if (rise < 0.0) { float d = min(-rise, 1.4); vec2 q = vW.xz + uKey.xz / uKey.y * d * 0.7; float up = clamp(n.y * 0.65 + 0.35, 0.0, 1.0); c = c * 0.80 + (alb * (1.0 - 0.6 * vM.z) + 0.004) * uKeyC * vec3(0.92, 1.0, 0.92) * pool(vW) * dapple(q) * up * (0.35 + 0.65 * smoothstep(0.0, 0.5, d)) * 0.62; }
  if (rise < 9.0) c += (uKeyC * pool(vW) * vec3(0.10, 0.13, 0.13) + sky(vec3(0.0, 1.0, 0.0)) * 0.35) * exp(-rise * rise * 9000.0);
  if (uAir < 0.5 || wetb) c = pond(c, vW, uAir < -0.5 || !inPond(vW) ? 1.0 : 0.13);
  o = vec4(film(c), coc(vW));
}
"""
    /** Le plateau de l'établi : sa propre image, sa cire usée, l'ombre et la couleur de ce qui est posé dessus. */
    fun benchFs(soft: Boolean) = HEAD + (if (soft) "#define SOFT\n" else "") + FRAME + ENV + LIT + WET + """
uniform sampler2D uTop; uniform sampler2D uTopN; uniform sampler2DArray uMat; uniform vec4 uTint; in vec3 vW; in vec3 vN; in vec2 vU; in vec4 vC; in vec4 vM; in vec3 vO; out vec4 o;
void main() {
  vec3 g = normalize(vN); vec3 a = texture(uTop, vU).rgb; vec3 t = texture(uTopN, vU).rgb; vec3 alb = pow(a, vec3(2.35, 2.25, 2.10)) * vec3(0.66, 0.68, 0.74); float ro = clamp(t.b * 1.05 - 0.06, 0.2, 1.0); float bump = 1.0; float ao = vC.a; wet(vW, alb, ro, bump, ao);
  vec3 n = bumped(g, vW, vU, (t.rg - 0.5) * bump * 1.6 * vec2(fract(vU.x * 0.5) < 0.5 ? 1.0 : 1.0, 1.0)); float tight; vec4 w = near4(vW, tight); float top = smoothstep(0.6, 0.95, g.y); float occ = (1.0 - 0.62 * tight * top) * (1.0 - 0.72 * w.a * top); ao *= occ;
  vec3 c = surface(alb, vec3(0.042), ro, 0.0, n, g, vW, ao, 0.0); c += alb * w.rgb / max(w.a, 0.05) * w.a * uKeyC * 0.34 * pool(vW) * top * (1.0 - 0.6 * tight);
  o = vec4(film(pond(c, vW, 1.0)), coc(vW));
}
"""
    // ------------------------------------------------------------------ la mousse
    private const val CUBIC = """
vec4 cubic(sampler2D m, vec2 u) { vec2 s = vec2(textureSize(m, 0)); vec2 p = u * s - 0.5; vec2 f = fract(p); p -= f; vec2 f2 = f * f, f3 = f2 * f; vec2 w0 = (1.0 - 3.0 * f + 3.0 * f2 - f3) / 6.0, w1 = (4.0 - 6.0 * f2 + 3.0 * f3) / 6.0, w3 = f3 / 6.0; vec2 g0 = w0 + w1, g1 = 1.0 - g0; vec2 a = (p - 0.5 + w1 / g0) / s, b = (p + 1.5 + w3 / g1) / s;
  return (textureLod(m, a, 0.0) * g0.x + textureLod(m, vec2(b.x, a.y), 0.0) * g1.x) * g0.y + (textureLod(m, vec2(a.x, b.y), 0.0) * g0.x + textureLod(m, b, 0.0) * g1.x) * g1.y; }
"""
    /** Un quadrillage posé sur l'établi et le volcan : [uBase] donne le relief dessous (normale, hauteur), [uFoam] l'épaisseur montrée (négative : rien), sa pente, la trace mouillée. */
    private const val PUFF = """
uniform sampler2D uBillow; uniform sampler2D uFlow;
/** Les gros bourrelets : pente (xy) et hauteur (z, en dm). Ils avancent avec le courant et s'arrêtent avec lui. */
vec3 puffs(vec2 q, vec2 g, float thick, float t) { vec3 fw = texture(uFlow, g).rgb; vec2 v = (fw.rg - 0.5) * 2.0; v = sign(v) * max(abs(v) - 0.01, 0.0) * 0.75; float ph = t * 0.8; float a = fract(ph), b = fract(ph + 0.5); float w = abs(2.0 * a - 1.0); vec3 p = textureLod(uBillow, (q - v * (a - 0.5)) / 2.4, 0.0).rgb, r = textureLod(uBillow, (q - v * (b - 0.5)) / 2.4, 0.0).rgb; vec3 m = mix(p, r, smoothstep(-0.35, 0.35, (2.0 * w - 1.0) * 1.35 + (r.b - p.b) * 0.8)); float k = smoothstep(0.0, 0.16, thick) * (1.0 - 0.45 * fw.b); return vec3((m.rg - 0.5) * 7.4 * k, (m.b - 0.30) * 0.278 * k); }
"""
    const val FOAM_VS = HEAD + CUBIC + PUFF + """
layout(location = 0) in vec2 aG; uniform mat4 uVP; uniform vec4 uGrid; uniform vec4 uFoamK; uniform float uTime; uniform sampler2D uFoam; uniform sampler2D uBase; out vec3 vW; out vec2 vG; out float vH; out vec3 vB;
void main() {
  vG = aG; vec4 b = textureLod(uBase, aG, 0.0); vec2 q = uGrid.xy + aG / uGrid.zw; vec3 n = normalize(b.xyz); vec3 p = q.y <= uFoamK.x ? vec3(q.x, b.w, q.y) : vec3(q.x, uFoamK.x - q.y, uFoamK.x + b.w); float d = cubic(uFoam, aG).r; vH = d; if (d > 0.0) d += puffs(q, aG, d, uTime).z; vB = n; vW = p + n * d; gl_Position = uVP * vec4(vW, 1.0);
}
"""
    /**
     * L'écume : des milliers de bulles serrées. La trame suit le courant sur trois plans, en deux passages qui se relaient ; le relais se
     * fait bulle par bulle (la plus bombée l'emporte), on les voit donc éclater et se reformer. Laiteuse, la lumière y entre : le relief des
     * bulles compte pour les reflets, à peine pour l'ombre. La couleur se tient dans les creux.
     */
    fun foamFs(soft: Boolean) = HEAD + (if (soft) "#define SOFT\n" else "") + CUBIC + PUFF + FRAME + ENV + LIT + """
const float K = 1.35, J = 2.1; uniform sampler2D uDye; uniform sampler2D uFoam; uniform sampler2D uFroth; uniform vec4 uFoamK; in vec3 vW; in vec2 vG; in float vH; in vec3 vB; out vec4 o;
vec3 relay(vec2 a, vec2 b, float w) { vec3 p = texture(uFroth, a).rgb, q = texture(uFroth, b).rgb; return mix(p, q, smoothstep(-0.16, 0.16, (2.0 * w - 1.0) * 1.2 + (q.b - p.b) * 0.5)); }
void main() {
  if (vH < -0.035) discard; vec4 f = cubic(uFoam, vG); vec2 gq = uGrid.xy + vG / uGrid.zw; vec3 pf = puffs(gq, vG, max(f.r, 0.0), uTime); vec3 nb = normalize(vB); vec3 T1 = normalize(vec3(1.0, 0.0, 0.0) - nb * nb.x); vec3 T2 = cross(T1, nb); vec3 g = normalize(nb - T1 * (f.g + pf.x) - T2 * (f.b + pf.y)); float puff = clamp(pf.z / 0.278 + 0.30, 0.0, 1.0);
  vec3 col = texture(uDye, vG).rgb; col *= col; vec4 fl = texture(uFlow, vG); vec2 v = (fl.rg - 0.5) * 2.0; v = sign(v) * max(abs(v) - 0.01, 0.0); float age = fl.b;
  float ph = uTime * 0.45; vec3 V3 = (T1 * v.x + T2 * v.y) * 0.42; float a = fract(ph), b = fract(ph + 0.5); float w = abs(2.0 * a - 1.0); float ia = floor(ph) * 0.37, ib = floor(ph + 0.5) * 0.37 + 0.18;
  vec3 p1 = vW - V3 * (a - 0.5) + ia, p2 = vW - V3 * (b - 0.5) + ib; vec3 pw = pow(abs(g), vec3(7.0)); pw = max(pw / (pw.x + pw.y + pw.z) - 0.10, 0.0); pw /= pw.x + pw.y + pw.z;
  vec3 slo = vec3(0.0); float dome = 0.0;
  if (pw.x > 0.0) { vec3 t = relay(p1.zy * K, p2.zy * J, w); vec2 s = t.rg - 0.5; slo += vec3(0.0, s.y, s.x) * pw.x; dome += t.b * pw.x; }
  if (pw.y > 0.0) { vec3 t = relay(p1.xz * K, p2.xz * J, w); vec2 s = t.rg - 0.5; slo += vec3(s.x, 0.0, s.y) * pw.y; dome += t.b * pw.y; }
  if (pw.z > 0.0) { vec3 t = relay(p1.xy * K, p2.xy * J, w); vec2 s = t.rg - 0.5; slo += vec3(s.x, s.y, 0.0) * pw.z; dome += t.b * pw.z; }
  float fp = length(fwidth(vW)) * 30.0; slo /= 1.0 + fp * fp; vec3 n = normalize(g - slo * 2.2); vec3 nd = normalize(g - slo * 0.95);
  // blanche ; le colorant court en rubans et en marbrures, plus larges près du cratère, et se perd dans le blanc vers les bords
  vec2 mq = gq - v * 0.42 * (a - 0.5); vec3 m1 = texture(uBillow, mq / 1.35 + 0.3).rgb; vec3 m2 = texture(uBillow, mq / 0.62 + (m1.rg - 0.5) * 0.9).rgb; float ink = texture(uFlow, vG + ((m1.rg - 0.5) * 0.62 + (m2.rg - 0.5) * 0.22) * uGrid.zw).a; ink *= smoothstep(0.02, 0.16, ink) ; float mar = (m1.b - 0.5) * 0.20 + (m2.b - 0.5) * 0.20; float bead = (0.62 - dome) * 0.30;
  float ri = smoothstep(0.32, 0.64, ink + mar + bead); ri *= smoothstep(0.03, 0.12, ink); float halo = smoothstep(0.10, 0.60, ink + mar * 0.5) * 0.13;
  vec3 white = vec3(0.80, 0.86, 0.95); vec3 dye = mix(white, max(col * 1.04 - 0.012, 0.004), mix(0.90, 1.0, smoothstep(0.9, 0.3, dome))); vec3 alb = mix(mix(white, white * mix(vec3(1.0), col, 0.8), halo), dye, ri);
  float thin = 1.0 - smoothstep(0.02, 0.13, f.r); float ao = (0.74 + 0.26 * smoothstep(0.0, 0.75, dome)) * (0.62 + 0.38 * smoothstep(-0.02, 0.12, f.r)) * (0.40 + 0.60 * smoothstep(0.02, 0.60, puff)); float tight; vec4 by = near4(vW, tight);
  vec3 V = normalize(uEye - vW), L = uKey.xyz, H = normalize(L + V); float nl = dot(nd, L); float sh = shade(vW, g); vec3 key = uKeyC * pool(vW) * vec3(0.90, 1.0, 1.12); float wrap = max((nl + 0.35) / 1.35, 0.0); wrap *= wrap;
  vec3 c = alb * (key * wrap * mix(0.10, 1.0, sh) * (0.66 + 0.34 * dome) * 0.64 + sky(nd) * ao * 0.95 + lamps(vW, nd, 0.4));
  float through = pow(max(dot(V, -normalize(L + g * 0.5)), 0.0), 2.0) * 0.22 + thin * 0.10 * max(dot(g, L) * 0.5 + 0.5, 0.0); c += alb * key * through * (0.35 + 0.65 * sh);
  float nv = max(dot(n, V), 0.16); float F = 0.028 + 0.75 * pow(1.0 - nv, 5.0); c += env(reflect(-V, n), 0.10) * F * ao * 1.3; float nh = max(dot(n, H), 0.0); c += key * sh * (pow(nh, 160.0) * 0.32 + pow(nh, 22.0) * 0.02) * smoothstep(0.3, 0.8, dome);
  o = vec4(film(c), coc(vW));
}
"""
    // ------------------------------------------------------------------ verre, liquides, lumière
    /** Verre mince : ce qu'il renvoie, et ses bords qui foncent. Mélange prémultiplié. */
    fun glassFs() = HEAD + "#undef SOFT\n" + FRAME + ENV + LIT + """
uniform sampler2DArray uMat; uniform vec4 uTint; uniform vec4 uGlow; centroid in vec3 vW; centroid in vec3 vN; in vec2 vU; in vec4 vC; in vec4 vM; in vec3 vO; out vec4 o;
void main() {
  vec3 n = normalize(vN); vec3 V = normalize(uEye - vW); bool back = !gl_FrontFacing; if (dot(n, V) < 0.0) n = -n; vec3 d = texture(uMat, vec3(vU * 0.6, 6.0)).rgb; n = normalize(n + (d.x - 0.5) * 0.05); float nv = max(dot(n, V), 0.0); float edge = smoothstep(0.0, 0.22, nv);
  float F = 0.10 + 0.85 * pow(1.0 - max(nv, 0.10), 3.2) * (0.35 + 0.65 * edge); vec3 R = reflect(-V, n); vec3 c = env(R, 0.04 + 0.25 * d.b * d.b) * F * (back ? 0.5 : 1.0); vec3 H = normalize(uKey.xyz + V); float sh = shade(vW, n); c += uKeyC * pool(vW) * sh * min(ggx(max(dot(n, H), 0.0), 0.012), 60.0) * 0.085 * (back ? 0.4 : 1.0);
  float e = pow(1.0 - nv, 1.8); vec3 tint = uTint.rgb * vC.rgb; float a = clamp(e * 0.55 * (0.5 + 0.5 * edge) + 0.02 + 0.03 * d.b, 0.0, 0.8) * (back ? 0.6 : 1.0) * vC.a; vec3 body = tint * (sky(n) * 0.22 + uKeyC * pool(vW) * 0.030 * sh) * a + vec3(0.13, 0.165, 0.20) * e * e * (0.4 + 0.6 * edge) * (back ? 0.3 : 1.0) + vec3(0.004, 0.005, 0.006); vec3 q = body + c;
  o = vec4(film(q) * clamp(a + F + 0.35, 0.0, 1.0), clamp(a + F * 0.6, 0.0, 1.0));
}
"""
    /** Liquide ou verre plein : on voit la scène au travers, déviée et teintée selon l'épaisseur. [uTint].a : épaisseur ; [uGlow] : indice, opacité, bulles. */
    fun clearFs() = HEAD + FRAME + ENV + LIT + """
uniform sampler2DArray uMat; uniform sampler2D uScene; uniform float uDry; uniform vec4 uTint; uniform vec4 uGlow; uniform vec4 uCut; centroid in vec3 vW; centroid in vec3 vN; in vec2 vU; in vec4 vC; in vec4 vM; in vec3 vO; out vec4 o;
void main() {
  if (dot(uCut.xyz, vW) > uCut.w) discard; vec3 n = normalize(vN); bool cut = dot(uCut.xyz, uCut.xyz) > 0.1; vec3 V = normalize(uEye - vW); if (cut && !gl_FrontFacing) n = uCut.xyz; if (dot(n, V) < 0.0) n = -n; float nv = max(dot(n, V), 0.0); vec3 T = refract(-V, n, 1.0 / uGlow.x); float th = uTint.a * vC.a * (0.25 + 0.75 * nv); vec4 q = uVP * vec4(vW + T * th * 1.3, 1.0); vec2 u = clamp(q.xy / q.w * 0.5 + 0.5, 0.002, 0.998); if (uDry > 0.5) { vec4 q0 = uVP * vec4(vW, 1.0); vec2 px = 2.0 / vec2(textureSize(uScene, 0)); float hit = 0.0; for (int i = 0; i < 9; i++) hit = max(hit, texture(uScene, u + px * vec2(float(i % 3) - 1.0, float(i / 3) - 1.0)).a); if (hit > 0.01) u = q0.xy / q0.w * 0.5 + 0.5; } vec3 b = texture(uScene, u).rgb; if (uGlow.z > 0.0) { float ro = ign(gl_FragCoord.xy) * 6.2832; vec3 s = b; for (int i = 0; i < 9; i++) { float a = float(i) * 2.399963 + ro; s += texture(uScene, clamp(u + vec2(cos(a), sin(a) * 1.6) * sqrt((float(i) + 0.6) / 9.0) * uGlow.z, 0.002, 0.998)).rgb; } b = s * 0.1; b = mix(b, vec3(dot(b, vec3(0.33))) * 1.12, 0.45); }
  vec3 tr = pow(max(uTint.rgb, 0.001), vec3(th * 2.2)); float F = 0.03 + 0.97 * pow(1.0 - nv, 5.0); vec3 R = reflect(-V, n); float sh = shade(vW, n); vec3 H = normalize(uKey.xyz + V); vec3 c = env(R, 0.03) * F + uKeyC * pool(vW) * sh * min(ggx(max(dot(n, H), 0.0), 0.014), 50.0) * 0.045;
  vec3 milk = uTint.rgb * uTint.rgb * (sky(n) * 1.2 + uKeyC * pool(vW) * (0.42 + 0.40 * max(dot(n, uKey.xyz), 0.0)) * (0.35 + 0.65 * sh)) + vec3(0.004); vec3 back = b * pow(tr, vec3(1.0 / 2.2)); vec3 r = mix(back, film(milk), uGlow.y); r = r * (1.0 - F * 0.8) + film(c) * (1.0 - r * 0.6); o = vec4(r, coc(vW));
}
"""
    /** L'eau de l'aquarium : une boîte de côté 2 mise à ses mesures ; le dessus suit les vagues et grimpe un peu le long du verre. */
    const val WATER_VS = HEAD + "#define VSTAGE\n" + FRAME + """
layout(location = 0) in vec3 aP; layout(location = 2) in vec2 aU; out vec3 vW; out float vTop;
void main() { vec2 p = uPondA.xy + aP.xz * uPondA.zw; vec3 s = sea(p); vec2 e = (1.0 - abs(aP.xz)) * uPondA.zw; vW = vec3(p.x, mix(uPondB.x, uPondB.y + s.x + 0.016 * exp(-min(e.x, e.y) * 60.0), aP.y), p.y); vTop = aU.x; gl_Position = uVP * vec4(vW, 1.0); }
"""
    fun waterFs() = HEAD + FRAME + ENV + LIT + """
uniform sampler2D uScene; uniform float uDry; in vec3 vW; in float vTop; out vec4 o;
void main() {
  vec3 V = normalize(uEye - vW); vec2 c0 = vW.xz - uPondA.xy; vec2 e = uPondA.zw - abs(c0); bool top = vTop > 0.5; vec3 s = sea(vW.xz); vec3 n; float edge = min(e.x, e.y);
  if (top) { vec2 dir = e.x < e.y ? vec2(sign(c0.x), 0.0) : vec2(0.0, sign(c0.y)); vec2 g = s.yz + dir * 0.45 * exp(-edge * 40.0); n = normalize(vec3(-g.x, 1.0, -g.y)); if (dot(n, V) < 0.02) n = normalize(n + V * (0.03 - dot(n, V))); }
  else { n = e.x < e.y ? vec3(sign(c0.x), 0.0, 0.0) : vec3(0.0, 0.0, sign(c0.y)); if (dot(n, V) < 0.0) discard; }
  // jusqu'où va le regard une fois dans l'eau
  vec3 T = refract(-V, top ? normalize(vec3(-s.y, 1.0, -s.z)) : n, 0.752); vec3 q = T + vec3(lessThan(abs(T), vec3(1e-4))) * 1e-3; vec3 a = (vec3(uPondA.x, uPondB.x, uPondA.y) - vec3(uPondA.z, 0.0, uPondA.w) - vW) / q, b = (vec3(uPondA.x, uPondB.y, uPondA.y) + vec3(uPondA.z, 0.2, uPondA.w) - vW) / q; vec3 f = max(a, b); float L = clamp(min(f.x, min(f.y, f.z)), 0.0, 1.2); vec3 B = vW + mix(-V, T, 0.62) * L;
  vec4 q0 = uVP * vec4(vW, 1.0), q1 = uVP * vec4(B, 1.0); vec2 u0 = q0.xy / q0.w * 0.5 + 0.5, u = clamp(q1.xy / q1.w * 0.5 + 0.5, 0.002, 0.998);
  // ce qui est plus près de l'œil que ce point de la surface ne peut pas se voir au travers : on montre l'eau d'à côté
  vec3 back = texture(uScene, u).rgb; if (uDry > 0.5 && top) { vec2 px = 1.6 / vec2(textureSize(uScene, 0)); float me = (vW.z - uPondA.y + uPondA.w) / (2.0 * uPondA.w) * 0.8 + 0.1, hit = 0.0; for (int i = 0; i < 9; i++) hit += step(me + 0.02, texture(uScene, u + px * vec2(float(i % 3) - 1.0, float(i / 3) - 1.0)).a);
    // les planches et le sable courent de gauche à droite : l'eau d'à côté, à la même hauteur, fait un raccord invisible
    if (hit > 0.0) { vec3 side = back; for (int i = 1; i < 15; i++) { float x = float((i + 1) / 2) * (i % 2 == 0 ? -0.024 : 0.024); vec4 t = texture(uScene, vec2(clamp(u.x + x, 0.002, 0.998), u.y)); vec4 t2 = texture(uScene, vec2(clamp(u.x + x * 1.12, 0.002, 0.998), u.y)); if (max(t.a, t2.a) < 0.02) { side = t.rgb; break; } } back = side; } }
  float nv = max(dot(n, V), 0.0); vec3 R = reflect(-V, n); R.y = abs(R.y); vec3 H = normalize(uKey.xyz + V); vec3 key = uKeyC * pool(vW); vec3 c = vec3(0.0); float F = 0.0;
  if (top) { float sh = shade(vW, vec3(0.0, 1.0, 0.0)); F = 0.05 + 0.95 * pow(1.0 - nv, 4.0); c = env(R, 0.10) * F * 1.5 + sky(n) * vec3(0.55, 0.95, 1.0) * (0.05 + 0.16 * F); float nh = max(dot(n, H), 0.0); c += key * sh * (min(ggx(nh, 0.10), 9.0) * 0.022 + min(ggx(nh, 0.02), 60.0) * 0.012); float wv = dot(n.xz, uKey.xz) * 1.6; back *= clamp(1.0 + wv, 0.70, 1.45); c += key * sh * vec3(0.5, 0.95, 1.0) * max(wv, 0.0) * 0.10; c += (key * vec3(0.07, 0.12, 0.12) + sky(n) * vec3(0.3, 0.5, 0.55)) * exp(-edge * edge * 14000.0); }
  else { float d = uPondB.y + s.x + 0.016 - vW.y; F = 0.02; c = (key * vec3(0.12, 0.17, 0.17) + sky(n) * 0.9) * exp(-d * d * 7000.0); back *= 1.0 - 0.28 * exp(-pow((d - 0.045) * 38.0, 2.0)); }
  vec3 g = film(c); o = vec4(back * (1.0 - F * 0.8) + g * (1.0 - back * 0.6), coc(vW));
}
"""
    /** La place en profondeur de ce qui est dans l'aquarium, gardée dans la copie de la scène. */
    const val DRY_FS = HEAD + "uniform vec4 uPondA; in vec3 vW; out vec4 o; void main() { if (any(greaterThan(abs(vW.xz - uPondA.xy), uPondA.zw + 0.05))) discard; o = vec4(clamp((vW.z - uPondA.y + uPondA.w) / (2.0 * uPondA.w) * 0.8 + 0.1, 0.05, 1.0)); }"
    // ------------------------------------------------------------------ la pièce, filmée une fois
    const val ROOM_FS = HEAD + """
uniform sampler2DArray uMat; uniform vec4 uTint; uniform vec4 uGlow; uniform vec4 uRoomP[6]; uniform vec4 uRoomC[6]; uniform vec3 uFill; in vec3 vW; in vec3 vN; in vec2 vU; in vec4 vC; in vec4 vM; in vec3 vO; out vec4 o;
void main() {
  vec3 n = normalize(vN); vec3 t = texture(uMat, vec3(vU, vM.x * 255.0)).rgb; vec3 alb = vC.rgb * vC.rgb * uTint.rgb * (0.45 + 0.9 * t.b); n = normalize(n + vec3(t.r - 0.5, t.g - 0.5, 0.0) * vM.w); vec3 V = normalize(vec3(0.0, 1.2, 0.0) - vW); vec3 c = alb * uFill * (0.6 + 0.4 * n.y) * vC.a;
  for (int i = 0; i < 6; i++) { vec3 v = uRoomP[i].xyz - vW; float d2 = dot(v, v); vec3 l = v / sqrt(d2 + 0.001); float a = 1.0 / (1.0 + d2 * uRoomP[i].w); vec3 H = normalize(l + V); c += uRoomC[i].rgb * a * (alb * max(dot(n, l), 0.0) * vC.a + mix(vec3(0.04), alb, vM.z) * pow(max(dot(n, H), 0.0), mix(90.0, 6.0, vM.y)) * 2.5 * (1.0 - vM.y)); }
  c += uGlow.rgb * uGlow.a * vC.rgb; o = vec4(sqrt(clamp(c / $ENV_MAX, 0.0, 1.0)), 1.0);
}
"""
    const val QUAD_VS = HEAD + "layout(location = 0) in vec2 aP; out vec2 vUv; void main() { vUv = aP * 0.5 + 0.5; gl_Position = vec4(aP, 0.0, 1.0); }"
    /** Étale la pièce autour de chaque direction : le fond flou, puis les reflets de plus en plus mats. */
    const val SMEAR_FS = HEAD + """
in vec2 vUv; uniform samplerCube uEnv; uniform vec4 uFace[3]; uniform vec4 uK; out vec4 o;
void main() { vec2 p = vUv * 2.0 - 1.0; vec3 d = normalize(uFace[0].xyz + uFace[1].xyz * p.x + uFace[2].xyz * p.y); vec3 x = normalize(cross(abs(d.y) < 0.95 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0), d)); vec3 y = cross(d, x); vec3 s = vec3(0.0); float w = 0.0; int n = int(uK.y);
  for (int i = 0; i < n; i++) { float a = float(i) * 2.399963; float r = sqrt((float(i) + 0.5) / float(n)) * uK.x; float g = uK.w > 0.5 ? exp(-2.0 * float(i) / float(n)) : 1.0; vec3 q = d + (x * cos(a) + y * sin(a)) * r; vec3 c = textureLod(uEnv, q, uK.z).rgb; c = c * c; s += c * g; w += g; } o = vec4(sqrt(s / w), 1.0); }
"""
    const val BACK_VS = HEAD + "layout(location = 0) in vec2 aP; uniform vec4 uFace[3]; out vec3 vD; void main() { vD = uFace[0].xyz + uFace[1].xyz * aP.x + uFace[2].xyz * aP.y; gl_Position = vec4(aP, 0.99999, 1.0); }"
    const val BACK_FS = HEAD + FRAME + "uniform samplerCube uEnv; uniform float uRoom; in vec3 vD; out vec4 o; void main() { vec3 c = texture(uEnv, vD).rgb; o = vec4(film(pond(c * c * ($ENV_MAX * uRoom), uEye + vD * 30.0, 1.0)), 0.0); }"

    // ------------------------------------------------------------------ petites choses qui volent
    /** Grains, gouttes, éclats : carrés face à l'œil. */
    const val BIT_VS = HEAD + """
layout(location = 0) in vec2 aP; layout(location = 5) in vec4 aI; layout(location = 6) in vec4 aJ; layout(location = 7) in vec4 aK; uniform mat4 uVP; uniform vec3 uRt; uniform vec3 uUp; out vec2 vP; out vec4 vC; out vec4 vK; out vec3 vW;
void main() { vP = aP; vC = aJ; vK = aK; float c = cos(aK.y), s = sin(aK.y); vec2 q = vec2(aP.x, aP.y * aK.z); q = vec2(q.x * c - q.y * s, q.x * s + q.y * c); vW = aI.xyz + (uRt * q.x + uUp * q.y) * aI.w; gl_Position = uVP * vec4(vW, 1.0); }
"""
    const val BIT_FS = HEAD + FRAME + ENV + """
uniform sampler2DArray uMat; in vec2 vP; in vec4 vC; in vec4 vK; in vec3 vW; uniform vec3 uRt; uniform vec3 uUp; out vec4 o;
void main() {
  float r = length(vP); int k = int(vK.x + 0.5); if (r > 1.0) discard; vec3 n = vec3(vP, sqrt(max(1.0 - r * r, 0.0))); vec3 fw = normalize(cross(uRt, uUp)); vec3 N = normalize(uRt * n.x + uUp * n.y + fw * n.z); vec3 col = vC.rgb * vC.rgb; float e = smoothstep(1.0, 0.86, r);
  if (k == 0) { vec3 c = col * (sky(N) + uKeyC * max(dot(N, uKey.xyz) * 0.7 + 0.3, 0.0)); o = vec4(film(c), 1.0) * e * vC.a; }                                                              // grain, mousse
  else if (k == 1) { vec3 V = normalize(uEye - vW); vec3 R = reflect(-V, N); float F = 0.05 + 0.95 * pow(1.0 - max(dot(N, V), 0.0), 4.0); vec3 c = col * (sky(N) * 0.6 + uKeyC * 0.25) + env(R, 0.05) * F + uKeyC * pow(max(dot(N, normalize(uKey.xyz + V)), 0.0), 160.0) * 3.0; o = vec4(film(c), 0.55 + 0.45 * F) * e * vC.a; o.rgb = film(c) * (0.55 + 0.45 * F) * e * vC.a; }  // goutte
  else if (k == 2) { vec3 V = normalize(uEye - vW); float nv = n.z; float F = 0.04 + 0.96 * pow(1.0 - nv, 2.2); float th = 1.5 * nv + 0.55 * vP.y + 0.25 * sin(vP.x * 3.0 + vK.w * 9.0) + vK.w * 3.0; vec3 fr = 0.5 + 0.5 * cos(6.2832 * (th + vec3(0.0, 0.33, 0.67))); vec3 c = env(reflect(-V, N), 0.03) * F * (0.35 + 1.3 * fr) * 1.5 + (sky(N) + uKeyC * 0.10) * F * mix(vec3(0.75), fr * 1.4, 0.60) * 0.9; vec3 H = normalize(uKey.xyz + V); float s1 = pow(max(dot(N, H), 0.0), 240.0), s2 = pow(max(dot(vec3(-N.x, -N.y, N.z), H), 0.0), 90.0); vec2 wq = (vP - vec2(-0.42, 0.44)) * mat2(0.92, 0.38, -0.38, 0.92); float win = smoothstep(0.17, 0.13, abs(wq.x)) * smoothstep(0.13, 0.09, abs(wq.y)) * smoothstep(0.012, 0.03, abs(wq.x)); c += uKeyC * (s1 * 3.0 + s2 * 0.45) + vec3(0.9, 1.0, 1.2) * win * 0.55; float rim = smoothstep(0.80, 0.93, r) * smoothstep(1.0, 0.95, r); float a = clamp(F * 0.80 + 0.10 + rim * 0.25 + s1 + win * 0.40, 0.0, 1.0); o = vec4(film(c + sky(N) * 0.05) * clamp(a + 0.22 * F + s2 * 0.5, 0.0, 1.0), a) * e * vC.a; }  // bulle
  else if (k == 4) { vec3 t = texture(uMat, vec3(vP * 0.13 + vK.w, 3.0)).rgb; float q = r + 0.10 * sin(atan(vP.y, vP.x) * 3.0 + vK.w * 40.0) + 0.05 * sin(atan(vP.y, vP.x) * 7.0 + vK.w * 90.0) + (0.6 - t.b) * 0.14; float cover = 1.0 - smoothstep(0.80, 0.90, q); if (cover <= 0.0) discard; N = normalize(N - uRt * (t.r - 0.5) * 0.7 - uUp * (t.g - 0.5) * 0.7); vec3 V = normalize(uEye - vW); vec3 alb = mix(vec3(0.80, 0.86, 0.95), col * 0.95, 0.94 * smoothstep(0.05, 0.75, sin(vP.x * 2.4 + vP.y * 1.5 + (t.b - 0.5) * 1.6 + vK.w * 50.0))); float wr = max((dot(N, uKey.xyz) + 0.45) / 1.45, 0.0); vec3 c = alb * (uKeyC * wr * wr * 0.66 + sky(N) * 0.95) + env(reflect(-V, N), 0.12) * 0.05 + uKeyC * pow(max(dot(N, normalize(uKey.xyz + V)), 0.0), 90.0) * 0.4; o = vec4(film(c), 1.0) * cover * vC.a; }  // écume
  else if (k == 5) { float t = texture(uMat, vec3(vP * 0.22 + vK.w, 6.0)).b; float g = smoothstep(1.0, 0.1, r + (t - 0.5) * 0.35); g *= g * vC.a; vec3 c = col * (sky(vec3(0.0, 1.0, 0.0)) + uKeyC * 0.42); o = vec4(film(c) * g, g); }   // nuage de poudre
  else if (k == 6) { float rim = smoothstep(0.45, 0.92, r); vec2 h = vP - vec2(-0.36, 0.40); float s = exp(-dot(h, h) * 38.0); vec3 c = vec3(0.62, 0.95, 1.0) * (0.10 + rim * (0.35 + 0.45 * smoothstep(-0.8, 0.9, vP.y))) + uKeyC * s * 0.40; float a = clamp(0.10 + 0.55 * rim + s, 0.0, 1.0) * e * vC.a; o = vec4(film(c) * a, a); }   // bulle d'air dans l'eau
  else if (k == 7) { vec2 h = vP - vec2(-0.32, 0.38); float s = exp(-dot(h, h) * 22.0); float rim = smoothstep(0.35, 0.95, r); vec3 c = vec3(0.20, 0.62, 0.68) * (0.55 + 0.75 * rim) + vec3(0.5, 0.6, 0.6) * smoothstep(-0.2, -0.9, vP.y) + uKeyC * s * 0.7; float a = clamp(0.42 + 0.45 * rim + s, 0.0, 1.0) * e * vC.a; o = vec4(film(c) * a, a); }   // goutte d'eau claire
  else { float g = exp(-r * r * 4.0) - 0.0183; o = vec4(vC.rgb * g * vC.a, 0.0); }                                                                                                                 // lueur
}
"""
    // ------------------------------------------------------------------ la limaille : des brindilles, larges au milieu, face à l'œil
    /** [uFlat].w : 1 pour l'ombre, couchée sur le papier. */
    const val FUZZ_VS = HEAD + """
layout(location = 0) in vec4 aP; layout(location = 1) in vec4 aD; uniform mat4 uVP; uniform vec3 uEye; uniform vec4 uFlat; out vec3 vW; out vec3 vT; out vec2 vK;
void main() { int i = gl_VertexID / 2; float t = float(i) - 1.0; float s = float(gl_VertexID % 2) * 2.0 - 1.0; vec3 ax = aD.xyz; vec3 p = aP.xyz + ax * t * 0.5; if (uFlat.w > 0.5) { float h = max(p.y - uFlat.z, 0.0) + 0.004; p = vec3(p.x - uFlat.x * h, uFlat.z + 0.001, p.z - uFlat.y * h); ax.y = 0.0; }
  vec3 V = normalize(uEye - p); vec3 sd = normalize(cross(ax + vec3(1e-4, 0.0, 0.0), V)); float w = aP.w * (i == 1 ? 1.0 : 0.35) * (uFlat.w > 0.5 ? 1.5 : 1.0); p += sd * s * w; vW = p; vT = normalize(ax + vec3(1e-4, 0.0, 0.0)); vK = vec2(aD.w, s); gl_Position = uVP * vec4(p, 1.0); }
"""
    const val FUZZ_FS = HEAD + FRAME + ENV + LIT + """
uniform vec4 uFlat; in vec3 vW; in vec3 vT; in vec2 vK; out vec4 o;
void main() { if (uFlat.w > 0.5) { o = vec4(0.0, 0.0, 0.0, 0.34 * (1.0 - abs(vK.y))); return; }
  vec3 V = normalize(uEye - vW); vec3 T = normalize(vT); vec3 N = normalize(V - T * dot(V, T) + cross(T, V) * vK.y * 0.7); vec3 L = uKey.xyz; vec3 H = normalize(L + V); float th = dot(T, H); float sp = pow(max(1.0 - th * th, 0.0), 24.0); vec3 key = uKeyC * pool(vW) * shade(vW, vec3(0.0, 1.0, 0.0)); vec3 alb = vec3(0.030, 0.031, 0.035) * (0.6 + 1.1 * vK.x); vec3 c = alb * (key * max(dot(N, L), 0.0) + sky(N)) + key * sp * 0.10 * vK.x + env(reflect(-V, N), 0.4) * 0.05; o = vec4(film(c), coc(vW)); }
"""
    // ------------------------------------------------------------------ les faisceaux : de la lumière qui s'ajoute à ce qui est déjà peint
    const val RAYS_VS = HEAD + "layout(location = 0) in vec4 aP; layout(location = 1) in vec4 aC; uniform mat4 uVP; out vec4 vC; out float vE; void main() { vC = aC; vE = aP.w; gl_Position = uVP * vec4(aP.xyz, 1.0); }"
    const val RAYS_FS = HEAD + "in vec4 vC; in float vE; out vec4 o; void main() { float e = 1.0 - smoothstep(0.62, 1.0, abs(vE)); float n = fract(52.9829189 * fract(dot(gl_FragCoord.xy + vC.rg * 700.0, vec2(0.06711056, 0.00583715)))); vec3 c = vC.rgb * vC.a * e; o = vec4(c + (n - 0.5) / 255.0 * step(0.0005, c), 0.0); }"
    // ------------------------------------------------------------------ la photo
    const val HALF_FS = HEAD + """
in vec2 vUv; uniform sampler2D uSrc; uniform vec2 uPx; out vec4 o;
void main() { vec4 a = texture(uSrc, vUv + uPx * vec2(-0.5, -0.5)), b = texture(uSrc, vUv + uPx * vec2(0.5, -0.5)), c = texture(uSrc, vUv + uPx * vec2(-0.5, 0.5)), d = texture(uSrc, vUv + uPx * vec2(0.5, 0.5)); float k = max(max(a.a, b.a), max(c.a, d.a)); o = vec4((a.rgb + b.rgb + c.rgb + d.rgb) * 0.25, k); }
"""
    /** Flou d'objectif : un disque de points, chacun ne déborde que s'il est flou lui-même. */
    const val LENS_FS = HEAD + """
in vec2 vUv; uniform sampler2D uSrc; uniform vec4 uK; out vec4 o;
void main() { vec4 m = texture(uSrc, vUv); float mc = m.a; vec3 s = m.rgb * m.rgb; float w = 1.0; float an = fract(52.98 * fract(dot(gl_FragCoord.xy, vec2(0.0671, 0.00584)))) * 6.2832; float big = m.a;
  for (int i = 0; i < 26; i++) { float a = float(i) * 2.399963 + an * 0.35; float r = sqrt((float(i) + 0.6) / 26.0); vec4 t = texture(uSrc, vUv + vec2(cos(a), sin(a)) * r * uK.xy); float k = smoothstep(r - 0.12, r + 0.12, max(min(t.a, 1.0), min(mc, t.a + 0.3))); vec3 q = t.rgb * t.rgb; k *= 1.0 + 3.0 * dot(q, vec3(0.33)); s += q * k; w += k; big = max(big, t.a * step(r, t.a)); }
  o = vec4(sqrt(s / w), mix(mc, big, 0.6)); }
"""
    const val GLOW_FS = HEAD + "in vec2 vUv; uniform sampler2D uSrc; uniform vec2 uPx; uniform float uCut; out vec4 o; void main() { vec3 s = vec3(0.0); float w = 0.0; for (int i = -4; i <= 4; i++) { float g = exp(-float(i * i) * 0.14); vec3 c = texture(uSrc, vUv + uPx * float(i) * 1.5).rgb; if (uCut > 0.0) { float l = max(c.r, max(c.g, c.b)); c *= smoothstep(uCut, 1.0, l); } s += c * g; w += g; } o = vec4(s / w, 1.0); }"
    const val LAST_FS = HEAD + """
in vec2 vUv; uniform sampler2D uSrc; uniform sampler2D uLens; uniform sampler2D uGlow1; uniform sampler2D uGlow2; uniform vec4 uK; uniform vec3 uVeil; out vec4 o;
float h(vec2 p) { return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() { vec4 a = texture(uSrc, vUv); vec4 b = texture(uLens, vUv); vec3 c = mix(a.rgb, b.rgb, smoothstep(0.06, 0.34, max(a.a, b.a * 0.9)) * uK.x); vec3 g = texture(uGlow1, vUv).rgb * 0.55 + texture(uGlow2, vUv).rgb * 0.60; c = c + g * (1.0 - c) * uK.y;
  vec2 q = vUv - 0.5; float v = 1.0 - dot(q * vec2(0.95, 0.80), q * vec2(0.95, 0.80)) * 0.95; c *= mix(1.0, v, 0.75); float l = dot(c, vec3(0.3, 0.59, 0.11)); c = mix(c, c * vec3(0.93, 0.97, 1.10), (1.0 - smoothstep(0.0, 0.45, l)) * 0.55); c = mix(vec3(l), c, 1.06); c = mix(c, uVeil, uK.w); c += (h(gl_FragCoord.xy + uK.z) - 0.5) / 160.0; o = vec4(c, 1.0); }
"""
}
