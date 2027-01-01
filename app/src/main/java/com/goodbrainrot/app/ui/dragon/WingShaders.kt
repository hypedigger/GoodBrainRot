package com.goodbrainrot.app.ui.dragon

// ===========================================================================
// « Ailes de braise » — les programmes de la carte graphique (OpenGL ES 3.0).
//
// Toutes les surfaces partagent la même lumière (un soleil chaud, un ciel frais, le rebond du sol, quatre feux proches) et le
// même air : au loin, tout se fond dans la couleur du ciel de ce côté-là. Les couleurs sont déjà développées à la sortie de
// chaque programme ; le canal alpha garde la distance, pour les nuages, les rayons et le flou.
// ===========================================================================
internal object WingShaders {
    const val FRAME = 32 + 26 * 4
    const val HEAD = "#version 300 es\nprecision highp float; precision highp int; precision highp sampler2D; precision highp sampler2DArray; precision highp sampler2DShadow; precision highp sampler3D;\n"
    const val FRAME_UBO = """
layout(std140) uniform Frame { mat4 uVP; mat4 uSh; vec4 Fr[26]; };
#define EYE Fr[0].xyz
#define TIME Fr[0].w
#define SUN Fr[1].xyz
#define EXPO Fr[1].w
#define SUNC Fr[2].rgb
#define NIGHT Fr[2].w
#define SKYC Fr[3].rgb
#define AURORA Fr[3].w
#define GNDC Fr[4].rgb
#define STARS Fr[4].w
#define ZEN Fr[5].rgb
#define HOR Fr[6].rgb
#define GLOW Fr[7].rgb
#define AIR Fr[8]
#define CLOUD Fr[9]
#define SHADOW Fr[10]
#define MAPN Fr[11]
#define MAPF Fr[12]
// ce qui cache le dragon s'efface, et rien d'autre : une arche au-dessus de lui ou sur les côtés reste entière
#define CLEAR(V, dist) (dist >= MAPN.w ? 1.0 : max(clamp(dist / MAPN.w * 2.4 - 1.4, 0.0, 1.0), 1.0 - smoothstep(0.925, 0.970, -dot(V, vec3(Fr[5].w, Fr[6].w, Fr[7].w)))) * smoothstep(1.4, 3.4, dist))
#define THIN (CLEAR(V, dist) < 0.999 && fract(52.9829 * fract(dot(gl_FragCoord.xy, vec2(0.06711, 0.00584)))) > CLEAR(V, dist))
#define CLIP Fr[12].w
#define WATER Fr[13].x
#define LAVA Fr[13].y
#define SNOW Fr[13].zw
"""
    /** Lumière et air, pour les programmes de surface. */
    const val LIGHT = """
vec3 skyBase(vec3 d) {
  float h = max(d.y, 0.0); vec3 c = mix(HOR, ZEN, 1.0 - exp(-h * 3.1)); float s = max(dot(d, SUN), 0.0);
  float w = (0.24 * pow(s, 5.0) + 0.34 * pow(s, 18.0)) * AIR.w; w *= 1.0 - 0.55 * smoothstep(0.1, 0.9, h); return c * (1.0 - w * 0.8) + GLOW * w;
}
vec3 air(vec3 c, vec3 wp, out float d) {
  vec3 v = wp - EYE; d = length(v); vec3 r = v / d; float k = r.y * AIR.y; float e = exp(-max(EYE.y - AIR.z, 0.0) * AIR.y);
  float q = abs(k * d) < 1e-3 ? d : (1.0 - exp(-clamp(k * d, -30.0, 30.0))) / k; float o = min(AIR.x * e * q, 12.0);
  vec3 t = exp(-o * vec3(0.78, 0.98, 1.22)); return c * t + skyBase(normalize(vec3(r.x, max(r.y, 0.0) * 0.6 + 0.02, r.z))) * (1.0 - t);
}
/** Développe la couleur (courbe de film, sans perdre les teintes vives) et range la distance. */
vec4 film(vec3 c, float d) {
  c *= EXPO; vec3 t = (c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14); float l = dot(c, vec3(0.27, 0.62, 0.11)); float m = (l * (2.51 * l + 0.03)) / (l * (2.43 * l + 0.59) + 0.14); t = clamp(mix(t, c * (m / max(l, 1e-4)), 0.45), 0.0, 1.0);
  return vec4(pow(t, vec3(1.0 / 2.2)), clamp(log2(max(d, 4.0) * 0.25) / 11.0, 0.0, 1.0));
}
"""
    const val SURF = """
uniform sampler2DArray uMat; uniform sampler2DShadow uShT;
float shade(vec3 wp, vec3 n) {
  if (SHADOW.w < 0.5) return 1.0;
  vec3 p = (uSh * vec4(wp + n * SHADOW.z, 1.0)).xyz * 0.5 + 0.5; float e = max(abs(p.x - 0.5), abs(p.y - 0.5)); if (e > 0.495 || p.z > 0.999) return 1.0;
  float a = SHADOW.x; p.z -= 0.0006;
  float s = texture(uShT, p + vec3(-0.6 * a, -1.3 * a, 0.0)) + texture(uShT, p + vec3(1.3 * a, -0.6 * a, 0.0)) + texture(uShT, p + vec3(0.6 * a, 1.3 * a, 0.0)) + texture(uShT, p + vec3(-1.3 * a, 0.6 * a, 0.0));
  return mix(s * 0.25, 1.0, smoothstep(0.42, 0.495, e));
}
float veil(vec3 wp) { return mix(1.0, smoothstep(0.30, 0.62, texture(uMat, vec3((wp.xz + SUN.xz / max(SUN.y, 0.2) * -wp.y) * 0.00095 + TIME * vec2(0.0011, 0.0006), 2.0)).b), 0.62 * CLOUD.x); }
vec3 fires(vec3 wp, vec3 n) {
  vec3 s = vec3(0.0);
  for (int i = 0; i < 4; i++) { vec3 v = Fr[14 + i].xyz - wp; float r = Fr[14 + i].w; float d2 = dot(v, v); if (d2 < r * r) { float a = 1.0 - d2 / (r * r); s += Fr[18 + i].rgb * a * a * (0.35 + 0.65 * max(dot(n, v) / sqrt(d2 + 0.01), 0.0)) / (1.0 + d2 * 18.0 / (r * r)); } }
  return s;
}
/** Lumière mate : soleil, ciel, rebond chaud du sol. */
vec3 lit(vec3 alb, vec3 n, vec3 wp, float sun, float ao) {
  float nl = dot(n, SUN); vec3 amb = mix(GNDC * mix(1.0, exp(-max(wp.y - WATER, 0.0) * 0.030) * 1.6, LAVA), SKYC, n.y * 0.5 + 0.5) * ao; vec3 bounce = SUNC * GNDC * 0.16 * max(0.35 - n.y * 0.65, 0.0) * ao;
  return alb * (amb + bounce + SUNC * max(nl, 0.0) * sun * mix(0.55, 1.0, ao) + fires(wp, n));
}
"""
    // ------------------------------------------------------------------ sol
    val LAND_VS = HEAD + FRAME_UBO + """
layout(location = 0) in vec2 aG; layout(location = 4) in vec4 aI; layout(location = 5) in vec4 aM;
uniform highp sampler2D uH; uniform highp sampler2D uHF;
out vec3 vW; out float vF;
vec2 wide(vec2 p) { vec2 u = (p - MAPF.xy) * MAPF.z; ivec2 s = textureSize(uHF, 0); u = clamp(u, vec2(0.0), vec2(s) - 1.01); ivec2 i = ivec2(u); vec2 a = u - vec2(i);
  return mix(mix(texelFetch(uHF, i, 0).rg, texelFetch(uHF, i + ivec2(1, 0), 0).rg, a.x), mix(texelFetch(uHF, i + ivec2(0, 1), 0).rg, texelFetch(uHF, i + ivec2(1, 1), 0).rg, a.x), a.y); }
vec2 H(vec2 p) { ivec2 i = ivec2(floor((p - MAPN.xy) * MAPN.z + 0.5)); ivec2 s = textureSize(uH, 0); return (i.x >= 0 && i.y >= 0 && i.x < s.x && i.y < s.y) ? texelFetch(uH, i, 0).rg : wide(p); }
void main() {
  vec2 p = aI.xy + aG * aI.z; float d = length(p - vec2(EYE.x, -EYE.z)); float k = clamp((d - aM.x) * aM.y, 0.0, 1.0); vec2 o = mod(aG, 2.0) * aI.z;
  vec2 y = H(p); if (k > 0.0 && (o.x + o.y) > 0.0) y = mix(y, 0.5 * (H(p - o) + H(p + o)), k);
  vW = vec3(p.x, y.x, -p.y); vF = y.y; gl_Position = uVP * vec4(vW, 1.0);
}
"""
    fun landFs(fine: Boolean) = HEAD + (if (fine) "#define FINE\n" else "") + FRAME_UBO + LIGHT + SURF + """
uniform sampler2D uN; uniform sampler2D uNF; uniform vec4 uC[9]; uniform float uReach; in vec3 vW; in float vF; out vec4 o;
void main() {
  vec3 wp = vW; if (wp.y < CLIP) discard;
  vec2 p = vec2(wp.x, -wp.z); float dist = length(wp - EYE);
  vec2 un = (p - MAPN.xy) * MAPN.z; vec2 sn = vec2(textureSize(uN, 0)); vec2 e = min(un, sn - 1.0 - un); float in1 = clamp(min(e.x, e.y) * 0.12 - 0.4, 0.0, 1.0);
  vec4 a = texture(uN, (un + 0.5) / sn); vec4 b = texture(uNF, ((p - MAPF.xy) * MAPF.z + 0.5) / vec2(textureSize(uNF, 0))); vec4 g = mix(b, a, in1);
  vec3 N = vec3(g.x * 2.0 - 1.0, 0.0, g.y * 2.0 - 1.0); N.y = sqrt(max(1.0 - dot(N.xz, N.xz), 0.01)); float flatK = N.y; float ao = g.z;
  float mac = texture(uMat, vec3(wp.xz * 0.0061, 2.0)).b; float mid = texture(uMat, vec3(wp.xz * 0.031 + 0.3, 0.0)).b;
  // la roche, vue de côté : deux plans mêlés
  vec3 an = abs(N); float kz = smoothstep(0.35, 0.65, an.z / (an.x + an.z + 1e-4)); vec2 yz = vec2(wp.z, wp.y); vec2 xy = wp.xy;
  vec3 r = mix(texture(uMat, vec3(yz * 0.030, 0.0)).rgb, texture(uMat, vec3(xy * 0.030, 0.0)).rgb, kz);
  float wide = smoothstep(300.0, 1100.0, dist); if (wide > 0.0) r = mix(r, texture(uMat, vec3((kz > 0.5 ? xy : yz) * 0.0047 + 0.2, 0.0)).rgb, wide * 0.85);
#ifdef FINE
  float near = 1.0 - smoothstep(60.0, 260.0, dist);
  vec3 r2 = mix(texture(uMat, vec3(yz * 0.137, 0.0)).rgb, texture(uMat, vec3(xy * 0.137, 0.0)).rgb, kz); r.xy = mix(r.xy, (r.xy + r2.xy) * 0.5 + (r2.xy - 0.5) * 0.35, near); r.z = mix(r.z, r.z * 0.55 + r2.z * 0.45, near);
#endif
  vec3 gr = texture(uMat, vec3(wp.xz * 0.115, 1.0)).rgb;
  float rock = smoothstep(0.86, 0.70, flatK + (mid - 0.5) * 0.16 + (r.z - 0.5) * 0.10);
  float snow = smoothstep(SNOW.x - SNOW.y, SNOW.x + SNOW.y, wp.y + (mac - 0.5) * SNOW.y * 1.6 + (mid - 0.5) * SNOW.y * 0.8) * smoothstep(0.52, 0.74, flatK + (r.z - 0.5) * 0.22);
  vec2 q = r.xy - 0.5; vec3 Nr = normalize(N + vec3(-q.x * (kz), q.y * 0.9, -q.x * (1.0 - kz)) * 1.5); vec2 qg = gr.xy - 0.5; vec3 Ng = normalize(N + vec3(-qg.x, 0.0, -qg.y) * 1.1);
  float band = 0.5 + 0.5 * sin(wp.y * 0.21 + mac * 9.0 + mid * 2.0); band = mix(band, 0.5 + 0.5 * sin(wp.y * 0.67 + mid * 5.0), 0.35);
  // corniches : une lèvre claire, de l'herbe dessus, l'ombre dessous
  float lf = fract(wp.y / 9.5 + (mac - 0.5) * 3.4 + (mid - 0.5) * 0.9 + (r.z - 0.5) * 0.22); float lk = smoothstep(0.36, 0.58, texture(uMat, vec3(wp.xz * 0.017 + wp.y * 0.011, 2.0)).b) * smoothstep(0.30, 0.55, 1.0 - abs(N.y - 0.45)); float top = smoothstep(0.0, 0.05, lf) * smoothstep(0.40, 0.10, lf) * lk; float und = smoothstep(0.78, 0.97, lf) * lk; Nr = normalize(Nr + vec3(0.0, top * 1.1 - und * 0.5, 0.0));
  vec3 cr = mix(uC[2].rgb, uC[3].rgb, clamp(r.z * 0.85 + (band - 0.5) * 0.45 + (mac - 0.5) * 0.4, 0.0, 1.0)) * (0.42 + 0.72 * r.z);
  cr = mix(cr, uC[0].rgb * 0.7, 0.35 * smoothstep(0.45, 0.75, flatK) * smoothstep(0.4, 0.8, mac) * (1.0 - smoothstep(SNOW.x * 0.6, SNOW.x, wp.y)));      // mousse
  cr = mix(cr, mix(uC[0].rgb, uC[1].rgb, mid) * (0.55 + 0.75 * gr.z), smoothstep(0.35, 0.75, top + (gr.z - 0.5) * 0.35) * (1.0 - smoothstep(SNOW.x * 0.6, SNOW.x, wp.y)) * 0.85); ao *= 1.0 - 0.45 * und * smoothstep(0.86, 0.70, flatK);
  if (LAVA < 0.5) { // au ras de l'eau : roche mouillée, puis un liseré d'écume qui monte et descend
    float hw = wp.y - WATER; cr *= mix(0.45, 1.0, smoothstep(0.5, 3.6, hw + (mid - 0.5) * 2.4 + (r.z - 0.5) * 1.6)); cr = mix(cr, vec3(0.72, 0.80, 0.82), 0.8 * smoothstep(1.05, 0.40, hw + (r.z - 0.5) * 1.7 + 0.22 * sin(TIME * 1.1 + wp.x * 0.31 + wp.z * 0.23))); }
  vec3 cg = mix(uC[0].rgb, uC[1].rgb, clamp(mac * 1.3 - 0.25 + (mid - 0.5) * 0.7, 0.0, 1.0)) * (0.62 + 0.62 * gr.z);
  float fo = smoothstep(0.12, 0.60, vF + (gr.z - 0.5) * 0.30 + (mid - 0.5) * 0.35); float can = fo * smoothstep(uReach * 0.62, uReach * 0.95, dist); cg = mix(cg, mix(uC[6].rgb, uC[8].rgb, 0.30 + 0.5 * mid) * (0.40 + 0.75 * gr.z), fo * 0.70); ao *= 1.0 - 0.38 * fo * (1.0 - can); Ng = normalize(mix(Ng, normalize(N + vec3(mid - 0.5, 0.0, r.z - 0.5) * 1.6), can * 0.8)); rock *= 1.0 - can * 0.55;
  float sh = 1.0 - smoothstep(1.2, 3.6, wp.y - WATER + (mid - 0.5) * 2.0); cg = mix(cg, uC[5].rgb * (0.7 + 0.5 * gr.z), sh);
  vec3 alb = mix(cg, cr, rock); vec3 n = normalize(mix(Ng, Nr, rock));
  vec3 sn3 = texture(uMat, vec3(wp.xz * 0.045, 2.0)).rgb; alb = mix(alb, uC[4].rgb * (0.86 + 0.16 * sn3.z), snow); n = normalize(mix(n, normalize(N + vec3(0.5 - sn3.x, 0.0, 0.5 - sn3.y) * 0.8), snow));
  float cav = mix(0.65 + 0.35 * gr.z, 0.40 + 0.60 * r.z, rock); ao *= mix(cav, 1.0, snow * 0.7);
  float sun = g.w * shade(wp, N) * veil(wp); if (wp.y < WATER) { float dp = WATER - wp.y; alb *= mix(vec3(0.75), uC[7].rgb * 1.6, clamp(dp * 0.4, 0.0, 1.0)); }
  vec3 c = lit(alb, n, wp, sun, ao);
  c += SUNC * uC[4].rgb * snow * pow(max(dot(reflect(-SUN, n), normalize(EYE - wp)), 0.0), 12.0) * 0.05 * sun;
  o = film(air(c, wp, dist), dist);
}
"""
    // ------------------------------------------------------------------ ciel
    const val QUAD_VS = "#version 300 es\nlayout(location = 0) in vec2 aP; out vec2 vUv; void main() { vUv = aP * 0.5 + 0.5; gl_Position = vec4(aP, 0.0, 1.0); }"
    val SKY_VS = HEAD + "layout(location = 0) in vec2 aP; uniform vec3 uFw; uniform vec3 uRt; uniform vec3 uUp; out vec3 vD; void main() { vD = uFw + uRt * aP.x + uUp * aP.y; gl_Position = vec4(aP, 1.0, 1.0); }"
    val SKY_FS = HEAD + FRAME_UBO + LIGHT + """
uniform sampler2DArray uMat; in vec3 vD; out vec4 o;
float h2(vec2 p) { vec3 q = fract(vec3(p.xyx) * 0.1031); q += dot(q, q.yzx + 33.33); return fract((q.x + q.y) * q.z); }
float cl(vec2 u) { return texture(uMat, vec3(u, 2.0)).b * 0.60 + texture(uMat, vec3(u * 2.7 + 0.31, 2.0)).b * 0.27 + texture(uMat, vec3(u * 7.1 + 0.77, 0.0)).b * 0.13; }
void main() {
  vec3 d = normalize(vD); vec3 c = skyBase(d); float s = max(dot(d, SUN), 0.0);
  if (STARS > 0.01 && d.y > 0.0) {
    vec2 u = d.xz / (0.35 + d.y) * 60.0; vec2 g = floor(u); float r = h2(g); vec2 q = fract(u) - 0.5 - 0.35 * (vec2(h2(g + 3.1), h2(g + 7.7)) - 0.5); float tw = 0.75 + 0.25 * sin(TIME * (1.0 + 3.0 * r) + r * 40.0);
    c += vec3(0.85, 0.9, 1.0) * STARS * smoothstep(0.82, 1.0, r) * tw * exp(-dot(q, q) * 260.0) * 2.4 * smoothstep(0.0, 0.25, d.y);
  }
  // le soleil, ou la lune
  if (NIGHT < 0.5) c = mix(c, vec3(2.6, 2.0, 1.1), smoothstep(0.99965, 0.99992, s)); else { float m = smoothstep(0.99905, 0.99925, s); vec3 mx = normalize(cross(SUN, vec3(0.0, 1.0, 0.0))); vec2 mu = vec2(dot(d, mx), dot(d, cross(mx, SUN))) * 9.0; c = mix(c, vec3(1.0, 0.97, 0.88) * (0.75 + 0.75 * texture(uMat, vec3(mu + 0.4, 2.0)).b) * 1.7, m); }
  if (AURORA > 0.01) {
    float k = 0.0; vec3 ac = vec3(0.0);
    for (int i = 0; i < 9; i++) { float z = 0.55 + 0.075 * float(i); vec2 u = d.xz / (d.y + 0.16) * z; float w = texture(uMat, vec3(u * 0.055 + vec2(TIME * 0.0016, 0.0), 2.0)).b; float b = exp(-pow(abs(u.y * 0.55 + 1.1 + (w - 0.5) * 3.4 + 0.25 * sin(u.x * 0.9 + TIME * 0.12)) * 3.3, 1.4));
      float ray = 0.55 + 0.45 * (texture(uMat, vec3(u.x * 0.11 + TIME * 0.004, 0.13 + u.y * 0.01, 2.0)).b * 0.7 + texture(uMat, vec3(u.x * 0.43 - TIME * 0.006, 0.57, 2.0)).b * 0.7); ac += mix(vec3(0.05, 0.95, 0.50), vec3(0.45, 0.16, 0.95), float(i) / 8.0) * b * ray * (1.0 - float(i) / 11.0); }
    c += ac * AURORA * 0.20 * smoothstep(0.03, 0.22, d.y);
  }
  // nuages : éclairés par l'épaisseur mesurée vers le soleil
  if (d.y > 0.005) {
    vec2 u = d.xz / (d.y + 0.10) * 0.085 + TIME * vec2(0.00055, 0.0003); float n = cl(u); float th = 1.0 - CLOUD.x * 0.72; float q = smoothstep(th, th + CLOUD.y, n);
    if (q > 0.001) { float t = cl(u + SUN.xz / (abs(SUN.y) + 0.35) * 0.010) ; float lum = exp(-max(t - th, 0.0) * 5.0); float edge = 1.0 - smoothstep(0.0, CLOUD.y * 1.4, n - th);
      vec3 cc = mix(ZEN, HOR, 0.60) * 0.70 + SKYC * 0.20 + SUNC * (0.12 + 0.32 * lum) + GLOW * (pow(s, 8.0) * 0.9 * edge + 0.05); c = mix(c, cc, q * 0.92 * smoothstep(0.005, 0.14, d.y)); }
  }
  o = vec4(film(c, 1e5).rgb, 1.0);
}
"""
    // ------------------------------------------------------------------ arbres
    fun treeVs(shadow: Boolean) = HEAD + FRAME_UBO + """
layout(location = 0) in vec3 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec4 aC; layout(location = 3) in vec4 aS; layout(location = 4) in vec4 aI; layout(location = 5) in vec4 aJ;
uniform vec4 uFade; out vec3 vW; out vec3 vN; out vec4 vC; out vec4 vT; out vec3 vU;
void main() {
  float c = cos(aJ.x), s = sin(aJ.x); vec3 p = aP; float d = distance(aI.xz, EYE.xz); float k = aI.w * (1.0 - smoothstep(uFade.x, uFade.y, d)); if (k <= 0.0 || d < uFade.z || d >= uFade.w) { gl_Position = vec4(2.0, 2.0, 2.0, 1.0); return; }
  float sp = fract(aJ.z * 5.37 + 0.13); vec2 kd = aJ.y > 0.5 ? (sp < 0.16 ? vec2(0.54, 1.42) : sp > 0.70 ? vec2(1.32, 0.84) : vec2(1.0)) : (sp < 0.30 ? vec2(0.70, 1.16) : sp > 0.75 ? vec2(1.22, 0.94) : vec2(1.0));
  p *= k; p.xz *= kd.x; p.y *= kd.y * (0.88 + 0.30 * aJ.w); float sw = p.y * 0.012; p.x += sin(TIME * 1.3 + aI.x * 0.21 + aI.z * 0.17) * sw; p.z += sin(TIME * 1.05 + aI.x * 0.13) * sw * 0.7;
  vec3 w = vec3(c * p.x + s * p.z, p.y, -s * p.x + c * p.z) + aI.xyz; vW = w; vN = vec3(c * aN.x + s * aN.z, aN.y, -s * aN.x + c * aN.z); vC = aC; vT = vec4(aJ.z, aP.y * 0.08, aS.y, aJ.y > 0.5 ? (sp < 0.16 ? 1.0 : sp > 0.70 ? 2.0 : 0.0) : 3.0); int vi = gl_VertexID & 3; vU = vec3(vi == 0 || vi == 3 ? 0.03 : 0.97, vi < 2 ? 0.03 : 0.97, aS.w);
  gl_Position = """ + (if (shadow) "uSh" else "uVP") + """ * vec4(w, 1.0);
}
"""
    val TREE_FS = HEAD + FRAME_UBO + LIGHT + SURF + """
uniform sampler2D uN; uniform vec4 uC[9]; uniform vec4 uGlowC; in vec3 vW; in vec3 vN; in vec4 vC; in vec4 vT; in vec3 vU; out vec4 o;
void main() {
  if (vW.y < CLIP) discard; bool card = vU.z > 0.5; vec3 lf = vec3(0.5); if (card) { bool fd = vU.z < 0.85; lf = texture(uMat, vec3(vU.xy, fd ? 9.0 : 8.0)).rgb; vec2 q = vU.xy - 0.5; float r = fd ? abs(q.x) * 1.25 + max(vU.y - 0.35, 0.0) * 0.55 : length(q); float ig = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5; if (lf.z - 0.45 * smoothstep(0.30, 0.52, r) + ig * 0.12 < 0.23) discard; }
  vec3 n = normalize(vN); vec3 V = EYE - vW; float dist = length(V); V /= dist; if THIN discard; vec3 tx = texture(uMat, vec3(vW.xz * 0.27 + vW.y * vec2(0.23, 0.19), 1.0)).rgb; if (vC.a > 0.5 && !card && abs(dot(n, V)) < (0.72 - tx.z) * mix(0.95, 0.55, smoothstep(200.0, 700.0, dist))) discard; n = normalize(n + vec3(tx.x - 0.5, (tx.z - 0.45) * 0.9, tx.y - 0.5) * (card ? 0.35 : 1.7) * vC.a); if (card) n = normalize(n + vec3(lf.x - 0.5, 0.10, lf.y - 0.5) * 0.7);
  vec2 un = (vec2(vW.x, -vW.z) - MAPN.xy) * MAPN.z; float sun = texture(uN, (un + 0.5) / vec2(textureSize(uN, 0))).w; sun = max(sun, smoothstep(6.0, 16.0, vT.y * 12.5) * 0.35) * shade(vW, n) * veil(vW);
  vec3 leaf = mix(uC[6].rgb, uC[7 + 1].rgb, clamp(vT.x * 0.9 + (vC.r - 0.5) * 0.4, 0.0, 1.0)); leaf *= vT.w < 0.5 ? vec3(1.0) : vT.w < 1.5 ? vec3(1.12, 1.10, 0.72) : vT.w < 2.5 ? vec3(0.72, 0.86, 0.86) : mix(vec3(0.62, 0.84, 0.80), vec3(1.0, 0.98, 0.80), fract(vT.x * 5.37 + 0.13)); vec3 alb = mix(vC.rgb, leaf * (0.55 + 0.75 * vC.g) * (0.55 + 0.9 * tx.z), vC.a); float ao = vT.z; if (card) alb *= 0.62 + 0.62 * lf.z;
  vec3 c = lit(alb, normalize(n + SUN * 0.40 * vC.a), vW, sun, ao); float back = pow(max(dot(-V, SUN), 0.0), 3.0); c += alb * vec3(1.35, 1.20, 0.45) * SUNC * (0.16 * max(0.35 - dot(n, SUN), 0.0) + back * 0.70) * sun * ao * vC.a; float sn = smoothstep(SNOW.x - SNOW.y * 0.7, SNOW.x + SNOW.y * 0.4, vW.y) * smoothstep(0.15, 0.6, n.y); c = mix(c, lit(uC[4].rgb * (card ? 0.60 + 0.50 * lf.z : 0.9), n, vW, sun, ao), sn * vC.a);
  o = film(air(c, vW, dist), dist);
}
"""
    // ------------------------------------------------------------------ dragon
    fun beastVs(shadow: Boolean) = HEAD + FRAME_UBO + """
layout(std140) uniform Bones { vec4 bone[183]; };
layout(location = 0) in vec4 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec4 aM; layout(location = 3) in uvec4 aB; layout(location = 4) in vec4 aW;
uniform vec4 uBody; out vec3 vW; out vec3 vN; out vec3 vR; out vec3 vRn; out vec4 vM; out float vS;
void main() {
  vec3 p = aP.xyz * uBody.x; int mat = int(aM.z * 15.94 + 0.03); vS = aP.w * 16.0;
  if (mat == 5) { float k = max(p.z + 0.28, 0.0); p.x += sin(TIME * 7.3 + p.z * 5.0) * k * 0.10; p.y += (sin(TIME * 9.1 + p.z * 6.0 + p.x * 4.0) * 0.12 + 0.10) * k; }
  if (mat == 11) { float k = vS * vS; p.x += sin(TIME * 8.3 - vS * 7.0) * k * 0.055; p.y += sin(TIME * 10.7 - vS * 8.0 + p.x * 5.0) * k * 0.075; }
  if (mat == 3) p.y += sin(TIME * 11.0 + vS * 3.0 + p.z * 2.0) * 0.022 * aM.x * uBody.y;
  uvec4 b = aB * 3u; vec4 q = vec4(p, 1.0); vec3 w = vec3(0.0), n = vec3(0.0);
  for (int i = 0; i < 4; i++) { float k = aW[i]; if (k <= 0.0) continue; vec4 a = bone[b[i]], c = bone[b[i] + 1u], d = bone[b[i] + 2u]; w += k * vec3(dot(a, q), dot(c, q), dot(d, q)); n += k * vec3(dot(a.xyz, aN.xyz), dot(c.xyz, aN.xyz), dot(d.xyz, aN.xyz)); }
  vW = w; vN = n; vR = p; vRn = aN.xyz; vM = vec4(aM.xy, float(mat), 0.0); gl_Position = """ + (if (shadow) "uSh" else "uVP") + """ * vec4(w, 1.0);
}
"""
    val BEAST_FS = HEAD + FRAME_UBO + LIGHT + SURF + """
uniform vec4 uBody; uniform vec4 uHide[10]; uniform vec4 uLive; in vec3 vW; in vec3 vN; in vec3 vR; in vec3 vRn; in vec4 vM; in float vS; out vec4 o;
void main() {
  if (vW.y < CLIP) discard;
  int mat = int(vM.z + 0.5); vec3 n = normalize(vN); vec3 V = EYE - vW; float dist = length(V); V /= dist; if (mat == 3 ? dot(n, V) < 0.0 : !gl_FrontFacing) n = -n; float ao = vM.y; float sun = shade(vW, n) * uBody.z; vec3 rn = normalize(vRn); vec3 c; vec3 alb; float gloss = 0.16; float mott = texture(uMat, vec3(vR.xz * 0.21 + vR.y * 0.13, 2.0)).b;
  vec3 e1 = normalize(cross(abs(n.y) > 0.9 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0), n));
  if (mat == 0) {
    // écailles : trois plans mêlés, couchées vers la queue ; plus fines sur la tête et les membres
    vec3 a = pow(abs(rn), vec3(4.0)); a /= a.x + a.y + a.z; float fine = max(smoothstep(-2.6, -3.1, vR.z), smoothstep(0.42, 0.62, abs(vR.x))); fine = max(fine, smoothstep(3.0, 5.0, vR.z) * 0.8); vec3 q = vR * 0.80; vec3 r = vR * 1.75;
    vec3 t0 = texture(uMat, vec3(q.yz, 4.0)).rgb * a.x + texture(uMat, vec3(q.xz, 4.0)).rgb * a.y + texture(uMat, vec3(q.xy, 4.0)).rgb * a.z; vec3 t1 = texture(uMat, vec3(r.yz, 4.0)).rgb * a.x + texture(uMat, vec3(r.xz, 4.0)).rgb * a.y + texture(uMat, vec3(r.xy, 4.0)).rgb * a.z; vec3 t = mix(t0, t1, fine);
    float bel = smoothstep(0.30, 0.72, vM.x); float s = vS * 6.2; float f = fract(s); float plate = smoothstep(0.0, 0.10, f) * smoothstep(1.0, 0.86, f); vec2 g = (t.xy - 0.5) * (1.0 - bel); float back = smoothstep(0.35, 0.95, rn.y) ;
    vec3 side = e1; vec3 up = cross(n, side); n = normalize(n - (side * g.x + up * g.y) * 1.7); 
    float pat = smoothstep(0.52, 0.72, mott + 0.10 * sin(vS * 5.0)) * uHide[0].w; float ban = smoothstep(0.55, 0.9, 0.5 + 0.5 * sin(vS * 7.5 + (mott - 0.5) * 5.0)) * back * uHide[1].w;
    alb = mix(uHide[1].rgb, uHide[0].rgb, clamp(back * 0.85 + pat * 0.55 + ban * 0.6 + fine * 0.10, 0.0, 1.0)); alb *= 0.45 + 0.85 * t.z; vec3 ub = uHide[2].rgb * (0.70 + 0.30 * plate) * (0.86 + 0.28 * mott); alb = mix(alb, ub, bel); ao *= mix(0.55 + 0.45 * t.z, 0.65 + 0.35 * plate, bel); gloss = mix(0.26, 0.12, bel);
    c = lit(alb, n, vW, sun, ao); if (uBody.w > 0.0) c += uHide[9].rgb * uBody.w * pow(t.z, 3.0) * (0.6 + 0.4 * sin(TIME * 1.7 + vS * 2.0)) * (1.0 - bel);
  } else if (mat == 1) { float rg = 0.5 + 0.5 * sin(vS * 60.0); alb = mix(uHide[3].rgb * 0.55, uHide[3].rgb * 1.25, smoothstep(0.0, 1.0, vM.x)) * (0.82 + 0.18 * rg); c = lit(alb, n, vW, sun, ao); gloss = 0.30; }
  else if (mat == 2) {
    vec3 gz = normalize(vec3(sign(vR.x) * 0.80, 0.14, -0.58)); vec3 gx = normalize(cross(vec3(0.0, 1.0, 0.0), gz)); vec3 gy = cross(gz, gx); vec2 p = vec2(dot(rn, gx) + uLive.y * 0.22, dot(rn, gy) + uLive.z * 0.15); float r = length(p); float lid = mix(0.62, -1.1, uLive.x);
    alb = mix(uHide[5].rgb * (0.45 + 1.1 * smoothstep(0.62, 0.15, r)) * (0.75 + 0.5 * abs(sin(atan(p.y, p.x) * 9.0))), vec3(0.02), smoothstep(0.60, 0.70, r)); alb = mix(vec3(0.004), alb, smoothstep(0.10, 0.17, length(p * vec2(1.0, 0.36)))); c = lit(alb, n, vW, max(sun, 0.4), 1.0) + alb * 0.30; vec3 H = normalize(SUN + V); c += SUNC * pow(max(dot(n, H), 0.0), 220.0) * 0.9 + SKYC * smoothstep(0.80, 0.88, dot(n, normalize(vec3(-0.3, 0.9, 0.35)))) * 0.9;
    if (p.y > lid) { alb = uHide[0].rgb * 0.7; c = lit(alb, n, vW, sun, 0.8); }
  } else if (mat == 3) {
    float u = fract(vS); float rib = min(u, 1.0 - u); vec3 t = texture(uMat, vec3(vec2(vS * 0.62, vM.x * 0.95) + 0.02, 5.0)).rgb; n = normalize(n - (e1 * (t.x - 0.5) + cross(n, e1) * (t.y - 0.5)) * 0.9);
    float thick = 1.0 - smoothstep(0.0, 0.10, rib) * 0.8; thick = max(thick, t.z * 0.62); thick = max(thick, smoothstep(0.25, 0.0, vM.x) * 0.7); float rim = smoothstep(0.90, 1.0, vM.x);
    float m2 = texture(uMat, vec3(vR.xz * 0.33 + 0.4, 2.0)).b; float gr = clamp(vM.x * 1.25 - 0.25 + (m2 - 0.5) * 0.7 + (mott - 0.5) * 0.35, 0.0, 1.0); vec3 skin = mix(uHide[1].rgb * 1.15, uHide[4].rgb, gr); alb = mix(skin, uHide[0].rgb, clamp(0.10 + 0.50 * thick + rim * 0.35, 0.0, 1.0)) * (0.62 + 0.40 * mott) * (0.62 + 0.55 * t.z); c = lit(alb, n, vW, sun, 1.0);
    // la lumière traverse la voile
    float th = max(dot(-n, SUN), 0.0); float fw = pow(max(dot(-V, SUN), 0.0), 5.0); vec3 tr = skin * (0.45 + skin * 1.1) * (0.55 + 0.9 * t.z); c += (SUNC * (th * 0.60 + fw * 0.5) * sun + SKYC * 0.22) * tr * mix(1.15, 0.10, thick); gloss = 0.12;
  } else if (mat == 4) { alb = vec3(0.30, 0.07, 0.07); c = lit(alb, n, vW, sun * 0.5, ao); }
  else { vec3 g = texture(uMat, vec3(vR.zy * 2.6 + vR.x * 1.7, 1.0)).rgb; n = normalize(n + (e1 * (g.x - 0.5) + cross(n, e1) * (g.y - 0.5)) * 0.8); alb = mat == 5 ? uHide[6].rgb : mat == 6 ? (vM.x > 0.5 ? vec3(0.17, 0.085, 0.04) : vec3(0.13, 0.12, 0.13)) : mat == 7 ? vec3(0.30, 0.125, 0.045) : mat == 11 ? mix(vec3(0.62, 0.42, 0.17), uHide[6].rgb, vM.x * 0.85) : mat == 9 ? vec3(0.006) : mat == 10 ? vec3(0.62, 0.42, 0.14) : vec3(0.62, 0.36, 0.24); alb *= 0.62 + 0.62 * g.z; c = lit(alb, n, vW, sun, ao); if (mat == 5 || mat == 11) c += alb * pow(1.0 - max(dot(n, V), 0.0), 3.0) * SKYC * 0.35; gloss = 0.03; }
  // la suie : noire et mate, par plaques sur les bords ; les yeux restent clairs
  if (uLive.w > 0.0 && mat != 2) { float m = clamp(uLive.w * 1.45 - mott * 0.45, 0.0, 1.0); c = mix(c, lit(vec3(0.020, 0.018, 0.018) * (0.55 + 0.9 * mott), n, vW, sun, ao), m * 0.97); gloss *= 1.0 - 0.8 * m; }
  vec3 H = normalize(SUN + V); float nh = max(dot(n, H), 0.0); float fr = pow(1.0 - max(dot(n, V), 0.0), 4.0); c += SUNC * (pow(nh, 26.0) * 0.55 + pow(nh, 7.0) * 0.10) * gloss * sun * max(dot(n, SUN), 0.0) * ao; c += skyBase(reflect(-V, n)) * fr * (mat == 0 ? 0.10 : 0.22) * ao * (0.25 + gloss * 2.0); c += uHide[8].rgb * fr * 0.05 * ao * (0.5 + sun) * (mat == 0 ? 1.0 : 0.0);
  o = film(air(c, vW, dist), dist);
}
"""
    // ------------------------------------------------------------------ grandes créatures
    fun giantVs(shadow: Boolean) = HEAD + FRAME_UBO + """
layout(std140) uniform Bones { vec4 bone[183]; };
layout(location = 0) in vec4 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec4 aM; layout(location = 3) in uvec4 aB; layout(location = 4) in vec4 aW;
uniform vec4 uBody; out vec3 vW; out vec3 vN; out vec3 vR; out vec3 vRn; out vec3 vX; out vec3 vY; out vec4 vM; out float vS;
void main() {
  vec3 p = aP.xyz * uBody.x; int mat = int(aM.z * 15.94 + 0.03); vS = aP.w * 16.0; if (mat == 9) p.x += sin(TIME * 1.3 + p.x * 2.0 + p.z) * 0.012 * aM.y;
  uvec4 b = aB * 3u; vec4 q = vec4(p, 1.0); vec3 w = vec3(0.0), n = vec3(0.0), x = vec3(0.0), y = vec3(0.0);
  for (int i = 0; i < 4; i++) { float k = aW[i]; if (k <= 0.0) continue; vec4 a = bone[b[i]], c = bone[b[i] + 1u], d = bone[b[i] + 2u]; w += k * vec3(dot(a, q), dot(c, q), dot(d, q)); n += k * vec3(dot(a.xyz, aN.xyz), dot(c.xyz, aN.xyz), dot(d.xyz, aN.xyz)); x += k * vec3(a.x, c.x, d.x); y += k * vec3(a.y, c.y, d.y); }
  vW = w; vN = n; vR = p; vRn = aN.xyz; vX = x; vY = y; vM = vec4(aM.xy, float(mat), 0.0); gl_Position = """ + (if (shadow) "uSh" else "uVP") + """ * vec4(w, 1.0);
}
"""
    /** La peau, la carapace, la montagne et les sources d'un géant. Les pentes des matières se lisent sur le corps au repos, puis tournent avec lui. */
    val GIANT_FS = HEAD + FRAME_UBO + LIGHT + SURF + """
uniform vec4 uBody; uniform vec4 uHide[10]; uniform vec4 uLive; in vec3 vW; in vec3 vN; in vec3 vR; in vec3 vRn; in vec3 vX; in vec3 vY; in vec4 vM; in float vS; out vec4 o;
float chance(float x) { return fract(sin(x * 91.7) * 4371.3); }
float fr0(vec3 n, vec3 v) { return pow(1.0 - max(dot(n, v), 0.0), 2.5); }
/** Pente (dans le repère du corps) et hauteur d'une matière, sur les trois plans. */
vec4 tri(vec3 q, vec3 a, float lay) { vec3 x = texture(uMat, vec3(q.zy, lay)).rgb, y = texture(uMat, vec3(q.xz, lay)).rgb, z = texture(uMat, vec3(q.xy, lay)).rgb; return vec4(vec3(0.0, x.g - 0.5, x.r - 0.5) * a.x + vec3(y.r - 0.5, 0.0, y.g - 0.5) * a.y + vec3(z.r - 0.5, z.g - 0.5, 0.0) * a.z, x.b * a.x + y.b * a.y + z.b * a.z); }
void main() {
  if (vW.y < CLIP) discard;
  int mat = int(vM.z + 0.5); vec3 n = normalize(vN); vec3 V = EYE - vW; float dist = length(V); V /= dist; vec3 rn = normalize(vRn); if (!gl_FrontFacing) { n = -n; rn = -rn; } vec3 g = n; vec3 X = normalize(vX), Y = normalize(vY); mat3 R = mat3(X, Y, cross(X, Y)); float ao = vM.y; float sun = shade(vW, n) * uBody.z; vec3 a = pow(abs(rn), vec3(4.0)); a /= a.x + a.y + a.z; vec3 c, alb; float gloss = 0.05; float mott = texture(uMat, vec3(vR.xz * 0.11 + vR.y * 0.07, 2.0)).b; float fine = 1.0 - smoothstep(60.0, 260.0, dist);
  if (mat == 0) {
    float hd = smoothstep(0.30, 0.75, vM.x); vec4 t0 = tri(vR * 0.36, a, 10.0), t1 = tri(vR * 0.80, a, 10.0); float h = mix(t0.w, t1.w * 0.40 + 0.52, hd); float fs = vS * 13.0 + (mott - 0.5) * 9.0; float fold = 0.5 + 0.5 * sin(fs); float neck = vR.y > 3.9 ? (1.0 - hd) : 0.30;
    vec3 sl = t0.xyz * 1.5 * (1.0 - hd * 0.85) + t1.xyz * mix(0.35 * fine, 0.55, hd) + vec3(0.0, 0.8, -1.0) * cos(fs) * fold * 0.30 * neck; n = normalize(n - R * (sl - rn * dot(sl, rn)));
    alb = mix(uHide[0].rgb, uHide[1].rgb, clamp(h * 1.25 - 0.10 + (mott - 0.5) * 0.5, 0.0, 1.0)); alb = mix(alb, uHide[2].rgb * (0.55 + 0.50 * h) * (0.72 + 0.56 * mott), hd * (0.70 + 0.30 * smoothstep(0.3, 0.7, mott))); alb = mix(alb, uHide[2].rgb * vec3(1.05, 0.80, 0.66) * (0.6 + 0.4 * h), smoothstep(-0.1, -0.7, rn.y) * 0.45 * (1.0 - hd)); ao *= 0.62 + 0.38 * smoothstep(0.05, 0.45, h); ao *= 1.0 - 0.22 * (1.0 - fold) * neck; c = lit(alb, n, vW, sun, ao);
  } else if (mat == 6) {
    // les plaques : le sillon le plus proche se calcule ici, net à toutes les distances ; les cernes suivent ses bords
    float sg = vR.x < 0.0 ? -1.0 : 1.0; vec2 w = vec2(abs(vR.x) / 4.05, vR.z / 4.95); vec2 q = w * vS / max(length(w), 1e-4); float f1 = 9.0, f2 = 9.0; vec2 s1, s2; vec2 sd[9] = vec2[9](vec2(0.0, -0.70), vec2(0.0, -0.36), vec2(0.0), vec2(0.0, 0.36), vec2(0.0, 0.70), vec2(0.47, -0.56), vec2(0.57, -0.19), vec2(0.57, 0.19), vec2(0.47, 0.56)); int id = 0;
    for (int i = 0; i < 9; i++) { vec2 v = q - sd[i]; float d = dot(v, v); if (d < f1) { f2 = f1; s2 = s1; f1 = d; s1 = sd[i]; id = i; } else if (d < f2) { f2 = d; s2 = sd[i]; } }
    float rk = step(0.86, vS); vec2 ow = -normalize(q + 1e-4); vec2 de = normalize(s1 - s2); float e = (f2 - f1) / (2.0 * length(s1 - s2)); if (0.86 - vS < e) { e = 0.86 - vS; de = ow; } float an = atan(vR.x / 4.05, vR.z / 4.95) * 4.138; float f = fract(an); if (rk > 0.5) { float m = min(f, 1.0 - f) * 0.22; e = min(m, vS - 0.86); de = m < vS - 0.86 ? vec2(-ow.y, ow.x) * (f < 0.5 ? -1.0 : 1.0) * sg : -ow; } e = max(e, 0.0);
    float nz = texture(uMat, vec3(vR.xz * 0.23 + vR.y * 0.11, 2.0)).b; vec4 bk = tri(vR * vec3(0.50, 0.26, 0.50), a, 6.0); vec3 dr = vec3(de.x * sg, 0.0, de.y); dr = dr - rn * dot(dr, rn); dr = normalize(dr + 1e-4);
    float ring = (e + (nz - 0.5) * 0.030) * mix(27.0, 40.0, rk); float fr = fract(ring); float ter = smoothstep(0.0, 0.75, fr) * (1.0 - smoothstep(0.78, 1.0, fr)); float stp = smoothstep(0.74, 0.80, fr) * (1.0 - smoothstep(0.94, 1.0, fr)); float gro = smoothstep(0.003, 0.018, e); float top = smoothstep(0.11, 0.19, e) * (1.0 - rk); float far = 1.0 - smoothstep(170.0, 480.0, dist);
    vec3 sl = dr * ((stp * -0.55 + 0.10) * far * (1.0 - top * 0.5) + (1.0 - gro) * 0.9) + bk.xyz * 0.55 * fine; n = normalize(n - R * (sl - rn * dot(sl, rn))); float tone = chance(float(id) * 1.7 + floor(an) * rk + (sg > 0.0 ? 5.0 : 0.0));
    alb = mix(uHide[4].rgb, uHide[6].rgb, clamp(0.30 + 0.34 * ter * far + 0.26 * top + (nz - 0.5) * 1.2 + (tone - 0.5) * 0.28 + (bk.w - 0.5) * 0.55, 0.0, 1.0)); alb *= 1.0 - 0.45 * stp * far; alb = mix(uHide[4].rgb * 0.35, alb, gro); alb = mix(alb, uHide[2].rgb * 0.80, rk * smoothstep(0.94, 1.0, vS) * 0.55); ao *= 0.60 + 0.40 * gro;
    float ms = smoothstep(0.50, 0.72, nz + (1.0 - gro) * 0.20 + (0.50 - vS) * 0.24) * smoothstep(0.25, 0.75, g.y); vec3 gt = texture(uMat, vec3(vR.xz * 0.9, 1.0)).rgb; alb = mix(alb, uHide[8].rgb * (0.45 + 0.75 * gt.b), ms * 0.85); c = lit(alb, n, vW, sun, ao); gloss = 0.06 * (1.0 - ms);
    c += uHide[7].rgb * uLive.w * (1.0 - smoothstep(0.0, 0.040, e)) * (0.6 + 0.4 * sin(TIME * 1.6 + vS * 9.0));
  } else if (mat == 7) { vec4 t = tri(vR * 0.36, a, 0.0), t2 = tri(vR * 1.1 + 0.3, a, 0.0); vec3 sl = t.xyz * 1.3 + t2.xyz * 0.6 * fine; n = normalize(n - R * (sl - rn * dot(sl, rn))); alb = mix(uHide[4].rgb, uHide[1].rgb * vec3(1.35, 1.12, 0.95), clamp(t.w * 0.9 + (mott - 0.5) * 0.7 + 0.15, 0.0, 1.0)); alb *= 0.90 + 0.10 * sin(vR.y * 7.0 + mott * 6.0); float ms = smoothstep(0.42, 0.85, g.y + (t.w - 0.5) * 0.7); alb = mix(alb, uHide[8].rgb * (0.5 + 0.6 * t2.w), ms * 0.9); c = lit(alb, n, vW, sun, ao * (0.65 + 0.35 * t.w)); }
  else if (mat == 8 || mat == 9) { vec4 t = tri(vR * 0.95, a, 1.0); vec3 sl = t.xyz * 0.9; n = normalize(n - R * (sl - rn * dot(sl, rn))); alb = mat == 8 ? uHide[8].rgb * (0.80 + 0.45 * mott) : mix(uHide[9].rgb, uHide[8].rgb, clamp(vM.x + (t.w - 0.5) * 0.7, 0.0, 1.0)); alb *= 0.55 + 0.75 * t.w; c = lit(alb, n, vW, sun, ao) + alb * SUNC * max(dot(-n, SUN), 0.0) * 0.25 * sun; }
  else if (mat == 10) { // la même eau que les cascades du pays : longues mèches claires, bords mangés
    float u = vM.x * 2.0 - 1.0; float v = vS * 7.5; float a = texture(uMat, vec3(u * 0.42 + 0.13, v * 0.021 - TIME * 0.36, 6.0)).b; float b = texture(uMat, vec3(u * 0.90 + 0.5, v * 0.052 - TIME * 0.72, 2.0)).b; float f = texture(uMat, vec3(u * 2.1 + 0.2, v * 0.017 - TIME * 0.50, 6.0)).b; float s = a * 0.42 + b * 0.40 + f * 0.34;
    float fall = smoothstep(4.0, 0.7, vR.y); s += 0.20 * sin(u * 8.0 + b * 7.0 + v * 0.30 - TIME * 5.0) + 0.12 * sin(u * 19.0 - a * 9.0 + v * 0.75 - TIME * 8.0);
    if (abs(u) > 0.62 + 0.55 * (s - 0.35) - 0.30 * fall || s < mix(0.12, 0.86, fall * fall)) discard; c = (SKYC * 0.52 + SUNC * 0.17 * sun) * mix(vec3(0.16, 0.36, 0.44), vec3(0.98, 1.02, 1.04), smoothstep(0.40, 0.92, s)); }
  else if (mat == 3) {
    // écailles en losange du dos aux flancs, larges plaques sous le ventre ; vM.x : du dos (0) au ventre (1), vS : le long du corps
    float along = vS * 4.0; vec3 Z = cross(X, Y); vec3 ar = cross(rn, vec3(0.0, 0.0, 1.0)) * (rn.x < 0.0 ? -1.0 : 1.0); vec3 T = normalize(X * ar.x + Y * ar.y + Z * ar.z + 1e-4); float far = 1.0 - smoothstep(120.0, 420.0, dist); float bel = smoothstep(0.660, 0.672, vM.x);
    vec2 q = vec2(vM.x * 13.0, along * 2.35); float u = q.x + q.y, v = q.y - q.x; vec2 id = floor(vec2(u, v)); vec2 f = vec2(u, v) - id; vec2 m = min(f, 1.0 - f); float e = min(m.x, m.y); float ro = (f.x + f.y) * 0.5; vec2 de = m.x < m.y ? vec2(f.x < 0.5 ? -1.0 : 1.0, 0.0) : vec2(0.0, f.y < 0.5 ? -1.0 : 1.0); vec2 bv = vec2(de.x - de.y, de.x + de.y) * (1.0 - smoothstep(0.02, 0.15, e)); float tone = chance(id.x * 0.37 + id.y * 1.13);
    float pl = along * 1.35; float pf = fract(pl); float pe = min(pf, 1.0 - pf); float pb = (pf < 0.5 ? -1.0 : 1.0) * (1.0 - smoothstep(0.02, 0.16, pe)); vec3 sl = mix(T * bv.x + Z * (bv.y - 0.35 * (ro - 0.5)), Z * pb, bel) * 0.55 * far; vec4 t = tri(vR * 0.8, a, 5.0); n = normalize(n + sl + R * (t.xyz * 0.35 * fine) * -1.0);
    float gro = mix(smoothstep(0.0, 0.09, e), smoothstep(0.0, 0.07, pe), bel); gro = mix(0.85, gro, far); float wash = clamp(vM.x * 1.55 + (mott - 0.5) * 0.7 + (tone - 0.5) * 0.35 * far, 0.0, 1.0);
    alb = mix(uHide[0].rgb, uHide[1].rgb, wash); alb = mix(alb, uHide[2].rgb, 0.30 * smoothstep(0.55, 1.0, ro) * far * smoothstep(0.15, 0.6, vM.x)); alb = mix(alb, uHide[2].rgb * (0.70 + 0.45 * mott), bel); alb *= mix(0.38, 1.0, gro); alb = mix(alb, uHide[4].rgb, 0.75 * smoothstep(0.055, 0.03, abs(vM.x - 0.666))); ao *= 0.7 + 0.3 * gro; c = lit(alb, n, vW, sun, ao); gloss = 0.16 * (1.0 - 0.5 * bel);
    c += uHide[7].rgb * uLive.w * (1.0 - smoothstep(0.0, 0.10, e)) * (1.0 - bel) * far * (0.5 + 0.5 * sin(TIME * 1.7 - along * 0.8));
  } else if (mat == 5) { float rb = 0.5 + 0.5 * sin(vS * 60.0); alb = mix(uHide[4].rgb, uHide[6].rgb, vM.x * 0.8 + 0.2 * rb) * (0.72 + 0.28 * smoothstep(0.1, 0.6, rb)); c = lit(alb, n, vW, sun, ao) + alb * SUNC * max(dot(-n, SUN), 0.0) * 0.32 * sun; }
  else if (mat == 13) {
    // une plume : la tige claire, les barbes en biais, des barres sombres vers la pointe ; vM.x : d'un bord à l'autre, vS : de la base (0) à la pointe (1), plus son rang
    float id = floor(vS + 0.001); float t = fract(vS + 0.001) * 1.02; float u = vM.x * 2.0 - 1.0; float far = 1.0 - smoothstep(110.0, 380.0, dist); float tone = chance(id * 0.731 + (vR.x < 0.0 ? 0.0 : 0.0)); float lg = mod(id, 3.0); float br = sin((t * 9.0 - abs(u) * 1.1) * 14.0); float bar = smoothstep(0.35, 0.65, sin(t * 17.0 - abs(u) * 1.6 + tone * 2.0) * 0.5 + 0.5) * smoothstep(0.20, 0.45, t);
    alb = mix(uHide[1].rgb, uHide[2].rgb, 0.30 + 0.35 * tone); alb = mix(alb, uHide[0].rgb, bar * (lg > 1.5 ? 0.62 : 0.34)); alb = mix(alb, uHide[0].rgb * 0.8, smoothstep(0.80, 0.98, t) * (lg > 1.5 ? 0.85 : 0.35)); alb *= 1.0 + 0.10 * br * far; alb = mix(alb, uHide[3].rgb, (1.0 - smoothstep(0.03, 0.09, abs(u))) * 0.7 * far * (1.0 - t)); alb *= 0.72 + 0.28 * smoothstep(1.0, 0.80, abs(u));
    c = lit(alb, n, vW, sun, ao) + alb * SUNC * max(dot(-n, SUN), 0.0) * 0.26 * sun; float zz = u * 0.9 + 0.40 * (abs(fract(t * 3.4 + tone) - 0.5) * 2.0 - 0.5) + 0.14 * (abs(fract(t * 11.0) - 0.5) * 2.0 - 0.5); float on = step(0.45, tone) * smoothstep(0.10, 0.2, t) * smoothstep(0.98, 0.85, t); c += uHide[7].rgb * uLive.w * on * (1.0 - smoothstep(0.0, 0.10, abs(zz))) * (0.6 + 0.4 * sin(TIME * 9.0 + id * 3.0));
  } else if (mat == 14) {
    // le plumage du corps : des rangs de petites plumes arrondies qui se recouvrent, et le visage de duvet clair (vM.x)
    float arm = step(1.28, abs(vR.x)) * step(vM.x, 0.02) * step(-1.6, vR.z); float th = arm > 0.5 ? (vR.z * 0.8 + vR.y) * 5.2 : atan(vR.x, vR.y) * 9.0; float al = arm > 0.5 ? abs(vR.x) * 3.0 : vS * 16.0 * 1.06; vec2 best = vec2(0.0); float hit = 9.0; float bid = 0.0; for (int k = 0; k < 3; k++) { float row = floor(al) + 1.0 - float(k); float cx = floor(th - 0.5 * mod(row, 2.0)) + 0.5 + 0.5 * mod(row, 2.0); vec2 d = vec2((th - cx) * 1.35, al - row + 0.75); float q = d.y < 0.0 ? abs(d.x) - 0.72 : length(d) - 0.78; if (q < 0.0) { best = d; hit = q; bid = row * 7.3 + cx; break; } }
    float far = 1.0 - smoothstep(110.0, 340.0, dist); float edge = smoothstep(-0.16, -0.02, hit); float tone = chance(bid * 0.173); float face = smoothstep(0.35, 0.70, vM.x); vec4 t = tri(vR * 0.9, a, 9.0); vec3 Z = cross(X, Y); vec3 sl = (Z * -best.y * 0.28 + normalize(X * rn.y - Y * rn.x + 1e-4) * best.x * 0.22) * far * (1.0 - face); n = normalize(n + sl + R * t.xyz * 0.45 * fine);
    float back = max(smoothstep(-0.35, 0.45, rn.y), arm); alb = mix(uHide[2].rgb * (0.82 + 0.25 * tone), mix(uHide[1].rgb, uHide[0].rgb, 0.55 * tone), back * 0.92); alb = mix(alb, uHide[0].rgb, (1.0 - back) * step(0.45, tone) * 0.75 * smoothstep(0.10, 0.0, abs(length(best) - 0.45)) * far); alb = mix(alb, uHide[0].rgb, edge * far * mix(0.55, 0.85, back) * step(0.30, tone)); alb = mix(alb, uHide[0].rgb, 0.30 * back * mott); alb = mix(alb, uHide[2].rgb * (0.80 + 0.30 * t.w), face); alb = mix(alb, uHide[0].rgb * 0.8, smoothstep(0.90, 0.99, vM.x)); ao *= 1.0 - 0.25 * edge * (1.0 - face) * far; c = lit(alb, n, vW, sun, ao); c += alb * SKYC * fr0(n, V) * 0.35;
  } else if (mat == 11) { vec4 t = tri(vR * 2.0, a, 5.0); alb = mix(uHide[8].rgb, uHide[8].rgb * vec3(1.35, 1.6, 1.6), vM.x) * (0.75 + 0.4 * t.w); c = lit(alb, n, vW, sun, ao); }
  else if (mat == 1) { float rg = 0.5 + 0.5 * sin(vS * 40.0); alb = mix(uHide[3].rgb * 0.45, uHide[3].rgb, smoothstep(0.0, 1.0, vM.x)) * (0.86 + 0.14 * rg) * (0.7 + 0.6 * mott); c = lit(alb, n, vW, sun, ao); gloss = 0.14; }
  else if (mat == 12) { vec4 t = tri(vR * 1.6, a, 6.0); alb = vec3(0.17, 0.095, 0.05) * (0.5 + t.w); c = lit(alb, n, vW, sun, ao); }
  else if (mat == 2 || mat == 15) {
    // un grand œil sombre et doux, paupières de peau
    vec3 gz = normalize(mat == 15 ? vec3(sign(vR.x) * 0.26, 0.04, -1.0) : vec3(sign(vR.x) * 0.90, 0.06, -0.42)); vec3 gx = normalize(cross(vec3(0.0, 1.0, 0.0), gz)); vec3 gy = cross(gz, gx); vec2 p = vec2(dot(rn, gx) - uLive.y * 0.20, dot(rn, gy) - uLive.z * 0.18); float r = length(p); float up = dot(rn, gy); float lid = mix(mat == 15 ? 0.86 : 0.58, -1.1, uLive.x) - 0.25 * p.x * p.x; float low = mix(mat == 15 ? -0.86 : -0.72, -0.42, mat == 15 ? 0.0 : uLive.w);
    alb = mix(uHide[5].rgb * (0.35 + 1.1 * smoothstep(0.80, 0.42, r)) * (0.78 + 0.40 * abs(sin(atan(p.y, p.x) * 11.0))), vec3(0.34, 0.30, 0.24), smoothstep(0.80, 0.88, r)); alb = mix(vec3(0.005, 0.005, 0.007), alb, smoothstep(0.42, 0.50, r));
    c = lit(alb, n, vW, max(sun, 0.35), 1.0); vec3 H = normalize(SUN + V); c += SUNC * pow(max(dot(n, H), 0.0), 260.0) * 0.8 + SKYC * smoothstep(0.93, 0.95, dot(n, normalize(V + vec3(0.0, 0.62, 0.0) + X * 0.25))) * 1.3 + SKYC * 0.10 * smoothstep(0.2, -0.8, p.y);
    if (up > lid || up < low) { float ed = up > lid ? up - lid : low - up; alb = mix(uHide[0].rgb * 0.45, uHide[2].rgb * 0.66, smoothstep(0.0, 0.14, ed)) * (0.9 + 0.1 * sin(ed * 60.0)); c = lit(alb, n, vW, sun, 0.9); }
  } else { alb = vec3(0.34, 0.12, 0.10); c = lit(alb, n, vW, sun * 0.5, ao); }
  vec3 H = normalize(SUN + V); float nh = max(dot(n, H), 0.0); float fr = pow(1.0 - max(dot(n, V), 0.0), 4.0); c += SUNC * pow(nh, 16.0) * gloss * sun * ao; c += SKYC * fr * 0.05 * ao; c += uHide[7].rgb * uLive.w * 0.05 * fr;
  o = film(air(c, vW, dist), dist);
}
"""
    // ------------------------------------------------------------------ ouvrages
    fun propVs(shadow: Boolean) = HEAD + FRAME_UBO + """
layout(location = 0) in vec3 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec4 aC; layout(location = 3) in vec4 aS; layout(location = 4) in vec4 aI; layout(location = 5) in vec4 aQ; layout(location = 6) in vec4 aT;
uniform vec4 uWave; out vec3 vW; out vec3 vN; out vec3 vO; out vec4 vC; out vec4 vS; flat out vec4 vQ; out vec4 vT;
vec3 rot(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }
void main() {
  vec3 p = aP; vec3 n = aN.xyz; float ph = aI.x * 0.37 + aI.z * 0.21;
  if (aS.w > 0.0) { float a = sin(TIME * uWave.y + ph + dot(p, vec3(-uWave.z, uWave.z * 0.6, uWave.z * 0.3))) * aS.w * uWave.x; if (uWave.w > 1.5) { p.y += sin(TIME * uWave.y + ph - p.z * uWave.z - abs(p.x) * 0.5) * aS.w * uWave.x; } else if (uWave.w > 0.5) p.y += a; else { p += n * a; n.x += cos(TIME * uWave.y + ph - p.x * uWave.z) * aS.w * 0.5; } }
  vec3 w = rot(aQ, p * aI.w) + aI.xyz; vW = w; vN = n; vO = aP * aI.w; vC = aC; vS = aS; vQ = aQ; vT = aT; gl_Position = """ + (if (shadow) "uSh" else "uVP") + """ * vec4(w, 1.0);
}
"""
    fun propFs(fine: Boolean) = HEAD + (if (fine) "#define FINE\n" else "") + FRAME_UBO + LIGHT + SURF + """
uniform float uVeil; uniform vec4 uC[9]; in vec3 vW; in vec3 vN; in vec3 vO; in vec4 vC; in vec4 vS; flat in vec4 vQ; in vec4 vT; out vec4 o;
vec3 rot(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }
vec4 look(float lay, vec3 q, vec3 n, float k) {
  vec3 a = abs(n);
#ifdef FINE
  a = pow(a, vec3(6.0)); a /= a.x + a.y + a.z; vec3 x = texture(uMat, vec3(q.zy * k, lay)).rgb, y = texture(uMat, vec3(q.xz * k, lay)).rgb, z = texture(uMat, vec3(q.xy * k, lay)).rgb; vec3 g = (vec3(0.0, x.g, 1.0 - x.r) - vec3(0.0, 0.5, 0.5)) * a.x + (vec3(1.0 - y.r, 0.0, y.g) - vec3(0.5, 0.0, 0.5)) * a.y + (vec3(1.0 - z.r, z.g, 0.0) - vec3(0.5, 0.5, 0.0)) * a.z; return vec4(g, x.b * a.x + y.b * a.y + z.b * a.z);
#else
  if (a.y > a.x && a.y > a.z) { vec3 y = texture(uMat, vec3(q.xz * k, lay)).rgb; return vec4(0.5 - y.r, 0.0, y.g - 0.5, y.b); } if (a.x > a.z) { vec3 x = texture(uMat, vec3(q.zy * k, lay)).rgb; return vec4(0.0, x.g - 0.5, 0.5 - x.r, x.b); } vec3 z = texture(uMat, vec3(q.xy * k, lay)).rgb; return vec4(0.5 - z.r, z.g - 0.5, 0.0, z.b);
#endif
}
void main() {
  if (vW.y < CLIP) discard;
  int mat = int(vS.x * 255.0 + 0.5); vec3 V = EYE - vW; float dist = length(V); V /= dist; float cl = CLEAR(V, dist); if (uVeil < 0.5 ? cl < 0.999 : cl >= 0.999 || cl < 0.004) discard; vec3 n0 = normalize(vN); if (!gl_FrontFacing) n0 = -n0; vec3 base = vC.rgb * vC.rgb * (0.7 + 0.3 * vC.rgb) * vT.rgb; float ao = vS.y; vec3 c;
  if (mat == 14) { float r = 1.0 - vS.y; vec2 q = vW.xz; float a = texture(uMat, vec3(q * 0.11 + TIME * vec2(0.012, -0.009), 2.0)).b * 0.6 + texture(uMat, vec3(q * 0.31 - TIME * vec2(0.02, 0.013), 2.0)).b * 0.5; float w = 0.5 + 0.5 * sin(r * 17.0 - TIME * 2.1 + a * 3.0); float ek = a + w * 0.20 + (0.55 - r) * 0.62 - 0.5 * smoothstep(0.75, 1.0, r); if (dist > 700.0 || smoothstep(0.80, 0.87, ek) <= 0.02 + 0.96 * fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))))) discard; c = (SKYC * 0.75 + SUNC * 0.34 * vT.w * shade(vW, vec3(0.0, 1.0, 0.0))) * (0.72 + 0.35 * a) * vT.rgb; c = mix(c * vec3(0.62, 0.78, 0.84), c, smoothstep(0.82, 1.02, ek)); o = film(air(c, vW, dist), dist); return; }
  if (mat == 9) { float fl = 0.86 + 0.14 * sin(TIME * 5.0 + vW.x * 1.7 + vW.z); c = base * vC.a * (NIGHT > 0.5 ? 6.0 : 4.0) * fl; o = film(air(c, vW, dist), dist); if (uVeil > 0.5) o = vec4(o.rgb * cl, cl); return; }
  float lay = mat < 8 ? float(mat) : mat == 10 ? 1.0 : mat == 12 || mat == 11 || mat == 13 ? 2.0 : 3.0; float gr = vS.z * 255.0 / 32.0; vec4 t = mat == 8 ? vec4(0.0, 0.0, 0.0, 0.5) : look(lay, vO, n0, 0.16 * gr); float wear = texture(uMat, vec3(vO.xz * 0.043 + vO.y * vec2(0.031, 0.047), 2.0)).b;
  float amp = mat == 11 ? 0.35 : mat == 13 ? 0.30 : mat == 10 ? 0.4 : mat == 12 ? 1.4 : 1.25; vec3 n = normalize(rot(vQ, normalize(n0 + t.xyz * amp))); vec3 g = normalize(rot(vQ, n0)); float sun = vT.w * shade(vW, g) * veil(vW);
  vec3 alb = base * (mat == 8 ? 1.0 : mat == 3 ? 0.74 + 0.40 * t.w : mat == 11 ? 0.80 + 0.25 * t.w : (0.50 + 0.78 * t.w)) * (0.72 + 0.50 * wear); if (mat != 8 && mat != 11 && mat != 13) ao *= 0.78 + 0.22 * smoothstep(0.1, 0.5, t.w);
  if (mat == 13) { // pierre sombre polie à la main, veinée d'or
    float v1 = texture(uMat, vec3(vO.xy * 0.050 + vO.z * vec2(0.041, 0.017), 2.0)).b + (wear - 0.5) * 0.35; float ve = smoothstep(0.012, 0.0, abs(v1 - 0.5)) * smoothstep(0.45, 0.62, wear); alb = base * (0.90 + 0.18 * t.w) * (0.90 + 0.18 * wear); alb = mix(alb, vec3(0.75, 0.42, 0.12), ve * 0.75); }
  if (mat == 3 || mat == 7 || mat == 0) { float mo = smoothstep(0.45, 0.85, g.y + (wear - 0.5) * 0.9) * smoothstep(0.42, 0.66, wear) * (1.0 - LAVA); alb = mix(alb, uC[0].rgb * (0.7 + 0.5 * t.w), mo * 0.65); }
  if (mat < 8) { float sn = smoothstep(SNOW.x - SNOW.y * 0.7, SNOW.x + SNOW.y * 0.4, vW.y) * smoothstep(0.35, 0.75, g.y); alb = mix(alb, uC[4].rgb, sn); }
  c = lit(alb, n, vW, sun, ao); vec3 H = normalize(SUN + V); float nh = max(dot(n, H), 0.0); float fr = pow(1.0 - max(dot(n, V), 0.0), 4.0);
  if (mat == 11) { vec3 R = reflect(-V, n); vec3 gg = mix(vec3(dot(GNDC, vec3(0.3, 0.6, 0.1))), GNDC, 0.45); vec3 env = mix(gg * 1.2 + SUNC * 0.06, skyBase(vec3(R.x, abs(R.y), R.z)), smoothstep(-0.25, 0.35, R.y)); c = c * 0.45 + base * (env * 0.75 + SUNC * pow(nh, 24.0) * 1.1 * sun) * ao; }
  else if (mat == 12) { float th = pow(max(dot(-V, SUN), 0.0), 3.0); c = c * 0.55 + base * (SKYC * 0.55 + SUNC * (0.10 + 0.55 * th) * vT.w) * (0.6 + 0.8 * t.w) + skyBase(reflect(-V, n)) * (0.05 + 0.55 * fr) + SUNC * pow(nh, 90.0) * 1.4 * sun; }
  else if (mat == 10) { c += alb * SUNC * max(dot(-g, SUN), 0.0) * 0.55 * vT.w; }
  else c += SUNC * pow(nh, 18.0) * 0.035 * sun * ao;
  if (mat == 13) { vec3 R = reflect(-V, n); c += mix(GNDC * 0.55, skyBase(vec3(R.x, abs(R.y), R.z)) * 0.35, smoothstep(-0.4, 0.4, R.y)) * (0.05 + 0.60 * fr) * ao; }
  o = film(air(c, vW, dist), dist);
  if (uVeil > 0.5) o = vec4(o.rgb * cl, cl);
}
"""
    // ------------------------------------------------------------------ cascades
    val FALL_VS = HEAD + FRAME_UBO + "layout(location = 0) in vec3 aP; layout(location = 1) in vec3 aU; out vec3 vW; out vec3 vU; void main() { vec3 p = aP; p.xz += sin(TIME * 3.0 + aU.y * 0.23) * 0.12 * aU.z; vW = p; vU = aU; gl_Position = uVP * vec4(p, 1.0); }"
    val FALL_FS = HEAD + FRAME_UBO + LIGHT + SURF + """
uniform sampler2D uN; in vec3 vW; in vec3 vU; out vec4 o;
void main() {
  if (vW.y < CLIP) discard;
  bool hot = vU.z > 1.5; float vz = hot ? vU.z - 2.0 : vU.z; float v = vU.y * (hot ? 0.6 : 1.0); float a = texture(uMat, vec3(vU.x * 0.42 + 0.13, v * 0.021 - TIME * 0.36, 6.0)).b; float b = texture(uMat, vec3(vU.x * 0.90 + 0.5, v * 0.052 - TIME * 0.72, 2.0)).b; float f = texture(uMat, vec3(vU.x * 2.9 + 0.2, v * 0.017 - TIME * 0.50, 6.0)).b; float s = a * 0.42 + b * 0.40 + f * 0.34;
  float e = 1.0 - pow(min(abs(vU.x + (b - 0.5) * 0.30) + (a - 0.45) * 0.34, 1.0), 2.0) ; e = min(e, 1.0 - vU.x * vU.x); float k = (0.45 * smoothstep(0.15, 0.55, e) + 0.62 * smoothstep(0.40, 0.72, s + e * 0.22 - 0.08)) * smoothstep(0.0, 0.30, e) * vz; k = min(k, 1.0); if (hot) { float dh; vec3 ch = mix(vec3(0.42, 0.035, 0.01), vec3(1.9, 0.42, 0.03), smoothstep(0.46, 0.72, s)); ch = mix(ch, vec3(2.8, 1.15, 0.18), smoothstep(0.72, 0.95, s + e * 0.06)); vec3 qh = air(ch, vW, dh); float ah = smoothstep(0.02, 0.40, e + (s - 0.55) * 0.8) * smoothstep(0.0, 0.5, vz); o = vec4(film(qh, dh).rgb * ah, ah); return; } vec2 un = (vec2(vW.x, -vW.z) - MAPN.xy) * MAPN.z; float sun = max(texture(uN, (un + 0.5) / vec2(textureSize(uN, 0))).w, 0.25) * veil(vW);
  k *= mix(0.40, 1.0, vz); vec3 c = (SKYC * 0.66 + SUNC * 0.27 * sun) * mix(0.55, 1.0, vz) * mix(vec3(0.42, 0.68, 0.80), vec3(1.08), smoothstep(0.44, 0.70, s)); float d; vec3 q = air(c, vW, d); float al = k * 0.92; o = vec4(film(q, d).rgb * al, al);
}
"""
    // ------------------------------------------------------------------ petites images
    val SPRITE_VS = HEAD + FRAME_UBO + """
layout(location = 0) in vec2 aP; layout(location = 4) in vec4 aI; layout(location = 5) in vec4 aC; layout(location = 6) in vec4 aK; uniform vec3 uRight; uniform vec3 uTop; out vec2 vU; out vec4 vC; flat out vec4 vK; out float vD; out float vH;
void main() { float c = cos(aK.x), s = sin(aK.x); vec2 q = vec2(aP.x, aP.y * abs(aK.w)); q = vec2(c * q.x - s * q.y, s * q.x + c * q.y) * aI.w; vec3 w = aI.xyz + uRight * q.x + uTop * q.y; vU = aP; vC = aC; vK = aK; vD = distance(w, EYE); vH = WATER > -900.0 ? (w.y - WATER) / (0.6 + aI.w * 0.22) : 1.0; gl_Position = uVP * vec4(w, 1.0); }
"""
    val SPRITE_FS = HEAD + FRAME_UBO + """
uniform sampler2DArray uMat; in vec2 vU; in vec4 vC; flat in vec4 vK; in float vD; in float vH; out vec4 o;
void main() {
  int k = int(vK.y + 0.5); float r = length(vU); vec4 c = vC; float m = 0.0;
  if (k == 0) m = pow(max(1.0 - r, 0.0), 2.2);
  else if (k == 1) { float n = texture(uMat, vec3(vU * 0.16 + vK.z, 2.0)).b; m = smoothstep(1.0, 0.15, r + (0.5 - n) * 0.9); m *= m * smoothstep(0.0, 1.0, vH); c.rgb *= 0.80 + 0.40 * n; }
  else if (k == 2) { m = pow(max(1.0 - abs(vU.x), 0.0), 2.0) * pow(max(1.0 - abs(vU.y), 0.0), 0.8); }
  else if (k == 3) { float w = 0.55 * (1.0 - vU.y * vU.y); m = smoothstep(w, w - 0.14, abs(vU.x)); c.rgb *= 0.75 + 0.35 * step(0.0, vU.x); }
  else if (k == 4) m = smoothstep(1.0, 0.35, r);
  else if (k == 5) { vec2 u = vU; float h = u.y * 0.5 + 0.5; float n = texture(uMat, vec3(u.x * 0.14 + vK.z, u.y * 0.12 - TIME * 0.62 + vK.z * 3.0, 2.0)).b - 0.5; u.x += n * h * 1.5; float w = 0.62 * pow(max(1.0 - h, 0.0), 0.75) * smoothstep(0.0, 0.16, h); float q = smoothstep(w, w * 0.1, abs(u.x)); m = q; float core = smoothstep(0.35, 1.0, q * (1.25 - h)); c.rgb = c.rgb * (0.55 + 0.5 * q) + vec3(1.0, 0.86, 0.50) * core * 0.75 * vC.a; c.a *= 0.35; }
  else if (k == 6) { // perle de lumière : un cœur vif, un anneau fin qui tourne, une lueur
    float a = atan(vU.y, vU.x); float body = smoothstep(0.30, 0.24, r); float z = 1.0 - r / 0.30; float rg = smoothstep(0.024, 0.008, abs(r - 0.43)) * 0.8 * (0.35 + 0.65 * smoothstep(0.15, 0.85, 0.5 + 0.5 * sin(a * 3.0 + TIME * 2.2 + vK.z * 6.0)));
    float gl = pow(max(1.0 - r, 0.0), 2.6) * 0.30 * smoothstep(3.0, 14.0, vD); float sw = 0.5 + 0.5 * sin(a * 3.0 - TIME * 1.6 + r * 16.0 + vK.z * 6.0); vec3 in1 = mix(c.rgb * vec3(1.0, 0.56, 0.18), c.rgb * vec3(1.0, 0.86, 0.50), smoothstep(0.0, 0.55, z + sw * 0.16)) + vec3(0.7, 0.68, 0.55) * smoothstep(0.35, 0.95, z);
    float f6 = exp(-vD * 0.0022) * smoothstep(3.0, 7.0, vD) * vC.a; o = vec4(in1 * body + c.rgb * (rg * 0.85 + gl) * (1.0 - body), max(body, max(rg * 0.8, gl * 0.7))) * f6; return; }
  else if (k == 12) { // super flamme : des volutes violettes ourlées d'indigo, un cœur lilas tant qu'elles sont jeunes
    float young = clamp(c.r / max(c.g, 1e-3), 0.0, 1.0); vec2 q = vU * 0.21 + vK.z * vec2(3.1, 5.7); float n1 = texture(uMat, vec3(q + TIME * vec2(0.05, -0.16), 2.0)).b; float n2 = texture(uMat, vec3(q * 2.6 - TIME * vec2(0.11, 0.30), 0.0)).b;
    float n = clamp((n1 * 0.62 + n2 * 0.38 - 0.5) * 2.1 + 0.5, 0.0, 1.0); float old = 1.0 - young; float e = 1.0 - r + (n - 0.55) * (1.0 + 1.5 * old) - 0.34 * old; m = smoothstep(0.04, 0.34, e); float heat = clamp(e * 0.85 + young * 0.42 - 0.06, 0.0, 1.0);
    vec3 col = mix(vec3(0.10, 0.004, 0.34), vec3(0.30, 0.012, 0.86), smoothstep(0.05, 0.42, heat)); col = mix(col, vec3(0.52, 0.10, 1.0), smoothstep(0.42, 0.74, heat)); col = mix(col, vec3(0.95, 0.72, 1.10), smoothstep(0.76, 1.0, heat));
    float f8 = exp(-vD * 0.0022) * smoothstep(0.5, 2.5, vD); o = vec4(col * m * c.g * (0.20 + 0.80 * c.a) * 0.92, m * c.a * mix(0.55, 0.86, young)) * f8; return; }
  else if (k == 8) { m = smoothstep(0.10, 0.0, abs(r - 0.86)) * 0.9 + pow(max(1.0 - abs(r - 0.86) * 3.0, 0.0), 3.0) * 0.35; m *= step(r, 1.0); }
  else if (k == 9) { float x = abs(vU.x), y = abs(vU.y); m = max(pow(max(1.0 - x, 0.0), 6.0) * smoothstep(0.10, 0.0, y), pow(max(1.0 - y, 0.0), 6.0) * smoothstep(0.10, 0.0, x)) + pow(max(1.0 - r, 0.0), 6.0) * 0.8; }
  else if (k == 10) { float y = vU.y * 3.0 + vK.z * 7.0; float x = (texture(uMat, vec3(y * 0.045, vK.z, 2.0)).b - 0.5) * 1.5 + (texture(uMat, vec3(y * 0.21, vK.z + 0.4, 0.0)).b - 0.5) * 0.35; float d = abs(vU.x - x); m = smoothstep(0.035, 0.0, d) * 1.4 + pow(max(1.0 - d * 1.6, 0.0), 5.0) * 0.35; m *= smoothstep(1.0, 0.86, abs(vU.y)); }
  else { float h = vU.y * 0.5 + 0.5; float w = 0.16 + 0.84 * h; m = smoothstep(w, w * 0.3, abs(vU.x)) * smoothstep(0.0, 0.10, h) * smoothstep(1.0, 0.25, h) * (0.6 + 0.6 * texture(uMat, vec3(vU.x / w * 0.35, 0.1 + TIME * 0.02, 6.0)).b); }
  if (m <= 0.003) discard; o = c * m * exp(-vD * AIR.x * (vK.w < 0.0 ? 0.12 : 0.8));
}
"""
    // ------------------------------------------------------------------ nuages en volume
    fun cloudFs(steps: Int) = HEAD + FRAME_UBO + LIGHT + """
uniform sampler3D uVol; uniform sampler2D uTex; uniform vec3 uFw; uniform vec3 uRt; uniform vec3 uUp; in vec2 vUv; out vec4 o;
#define SEA Fr[22]
float dens(vec3 p, float lod) {
  float h = (p.y - SEA.x) / SEA.y; if (h <= 0.0 || h >= 1.0) return 0.0; vec3 q = p + vec3(TIME * 2.2, 0.0, TIME * 1.1); float b = textureLod(uVol, q * vec3(0.00125, 0.0021, 0.00125), 0.0).r; float cov = SEA.z + (textureLod(uVol, vec3(q.xz * 0.00031, 0.37), 0.0).r - 0.5) * 0.9; float pr = smoothstep(0.0, 0.16, h) * smoothstep(1.0, 0.35, h);
  float d = (b - (1.0 - cov * pr)) ; if (d <= 0.0) return 0.0; float e = textureLod(uVol, q * vec3(0.0078, 0.0105, 0.0078), 0.0).g; if (lod > 0.5) e = e * 0.65 + 0.35 * textureLod(uVol, q * 0.031, 0.0).g; return clamp((d - e * 0.24 * (1.0 - d)) * 3.4, 0.0, 1.0) * mix(0.10, 1.0, smoothstep(40.0, 260.0, distance(p, EYE)));
}
void main() {
  vec2 a = vUv * 2.0 - 1.0; vec3 v = normalize(uFw + uRt * a.x + uUp * a.y); float al = texture(uTex, vUv).a; float far = al > 0.995 ? 6000.0 : exp2(al * 11.0) * 4.0; far = min(far, 4200.0);
  float t0 = 64.0, t1 = far; float ya = SEA.x - EYE.y, yb = SEA.x + SEA.y - EYE.y; if (abs(v.y) < 1e-4) { if (ya > 0.0 || yb < 0.0) { o = vec4(0.0); return; } } else { float u0 = ya / v.y, u1 = yb / v.y; t0 = max(t0, min(u0, u1)); t1 = min(t1, max(u0, u1)); }
  if (t1 <= t0) { o = vec4(0.0); return; }
  const int N = """ + steps + """; float j = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))); float s = max(dot(v, SUN), 0.0); float ph = 0.30 + 0.9 * pow(s, 6.0) + 1.5 * pow(s, 40.0); vec3 sum = vec3(0.0); float T = 1.0; float md = 0.0; float mw = 0.0; float k = log(t1 / t0); float pt = t0;
  for (int i = 0; i < N; i++) {
    float t = t0 * exp(k * (float(i) + j) / float(N)); vec3 p = EYE + v * t; float dt = t * k / float(N); float d = dens(p, dt < 60.0 ? 1.0 : 0.0);
    if (d > 0.01) { float l = dens(p + SUN * 16.0, 0.0) * 16.0 + dens(p + SUN * 46.0, 0.0) * 38.0; float h = clamp((p.y - SEA.x) / SEA.y, 0.0, 1.0); float bl = exp(-l * 0.055) * 0.75 + exp(-l * 0.012) * 0.25; vec3 c = SUNC * bl * ph * 0.62 + SKYC * (0.42 + 0.55 * h) + GNDC * (1.0 - h) * 0.25 + Fr[23].rgb * Fr[23].w; float x = exp(-d * dt * 0.050); sum += c * T * (1.0 - x); md += t * T * (1.0 - x); mw += T * (1.0 - x); T *= x; if (T < 0.02) { T = 0.0; break; } }
  }
  float A = 1.0 - T; if (A < 0.004) { o = vec4(0.0); return; } vec3 c = sum / max(mw, 1e-4); float d; c = air(c, EYE + v * (md / max(mw, 1e-4)), d); A *= 1.0 - smoothstep(2600.0, 4200.0, d); o = vec4(film(c, d).rgb * A, A);
}
"""
    /** Un voile posé à 45 m : ce qui est plus près (le dragon) reste net devant les nuages. */
    const val MIX_VS = "#version 300 es\nlayout(location = 0) in vec2 aP; uniform float uZ; out vec2 vUv; void main() { vUv = aP * 0.5 + 0.5; gl_Position = vec4(aP, uZ, 1.0); }"
    val MIX_FS = HEAD + "uniform sampler2D uTex; uniform vec2 uPx; in vec2 vUv; out vec4 o; void main() { o = (texture(uTex, vUv + uPx * vec2(-0.667, -0.667)) + texture(uTex, vUv + uPx * vec2(0.667, -0.667)) + texture(uTex, vUv + uPx * vec2(0.667, 0.667)) + texture(uTex, vUv + uPx * vec2(-0.667, 0.667))) * 0.25; }"
    val TREE_SHADOW_FS = HEAD + "uniform sampler2DArray uMat; in vec3 vW; in vec3 vN; in vec4 vC; in vec4 vT; in vec3 vU; void main() { if (vU.z > 0.5 && texture(uMat, vec3(vU.xy, vU.z < 0.85 ? 9.0 : 8.0)).b < 0.22) discard; }"
    const val SHADOW_FS = "#version 300 es\nprecision mediump float; void main() {}"

    // ------------------------------------------------------------------ eau
    val WATER_VS = HEAD + FRAME_UBO + "layout(location = 0) in vec2 aP; out vec3 vW; void main() { float r = aP.x < 0.0 ? 0.0 : 1.0; vec2 p = aP * 7000.0; vW = vec3(EYE.x + p.x, WATER, EYE.z + p.y); gl_Position = uVP * vec4(vW, 1.0); }"
    fun waterFs(mirror: Boolean) = HEAD + (if (mirror) "#define MIRROR\n" else "") + FRAME_UBO + LIGHT + SURF + """
uniform sampler2D uN; uniform highp sampler2D uH; uniform sampler2D uMir; uniform vec4 uC[9]; uniform vec2 uPx; in vec3 vW; out vec4 o;
float bed(vec2 p) { vec2 u = (p - MAPN.xy) * MAPN.z; ivec2 i = ivec2(floor(u)); ivec2 s = textureSize(uH, 0); if (i.x < 0 || i.y < 0 || i.x > s.x - 2 || i.y > s.y - 2) return WATER - 30.0; vec2 a = u - vec2(i);
  return mix(mix(texelFetch(uH, i, 0).r, texelFetch(uH, i + ivec2(1, 0), 0).r, a.x), mix(texelFetch(uH, i + ivec2(0, 1), 0).r, texelFetch(uH, i + ivec2(1, 1), 0).r, a.x), a.y); }
void main() {
  vec3 V = EYE - vW; float dist = length(V); V /= dist; vec2 p = vW.xz; float far = 1.0 / (1.0 + dist * 0.006);
  if (LAVA > 0.5) { // roche fondue : des plaques sombres qui dérivent sur un cœur ardent
    vec2 fl = vec2(TIME * 0.007, TIME * 0.020); float big = texture(uMat, vec3(p * 0.0085 + fl * 0.5, 2.0)).b; vec2 wa = (texture(uMat, vec3(p * 0.020 + fl, 2.0)).rg - 0.5) * 0.34; float pl = texture(uMat, vec3(p * 0.030 + fl * 1.5 + wa, 0.0)).b; float fi = texture(uMat, vec3(p * 0.115 + fl * 4.0 + wa * 2.0, 0.0)).b;
    float dpL = max(WATER - bed(vec2(vW.x, -vW.z)), 0.0); float k = pl * 0.62 + fi * 0.24 * mix(0.5, 1.0, far) + (big - 0.5) * 0.7; float cr = smoothstep(0.34, 0.50, k + (LAVA - 1.0) * 0.9) * smoothstep(0.6, 3.0, dpL); float heat = smoothstep(0.44, 0.10, k) * (0.86 + 0.14 * sin(TIME * 0.9 + big * 30.0)); vec3 sh = vec3(uC[0].w, uC[1].w, uC[2].w);
    vec3 hot = mix(sh * vec3(1.5, 0.62, 0.3), sh * vec3(2.9, 2.3, 1.3) + vec3(0.15, 0.05, 0.0), heat * heat * heat * heat); vec3 cru = vec3(0.035, 0.022, 0.022) * (0.6 + 1.4 * fi) + sh * 0.20 * smoothstep(0.66, 0.50, k); float dL; vec3 cL = air(mix(hot, cru, cr), vW, dL); float aL = smoothstep(0.0, 0.5, dpL); o = vec4(film(cL, dist).rgb * aL, aL); return; }
  vec2 s = (texture(uMat, vec3(p * 0.021 + TIME * vec2(0.010, 0.017), 2.0)).rg - 0.5) * 0.9 + (texture(uMat, vec3(p.yx * 0.063 - TIME * vec2(0.021, 0.013), 2.0)).rg - 0.5) * 0.7 + (texture(uMat, vec3(p * 0.19 + TIME * vec2(-0.03, 0.05), 1.0)).rg - 0.5) * 0.35;
  vec3 n = normalize(vec3(-s.x * (0.10 + 0.34 * far), 1.0, -s.y * (0.10 + 0.34 * far))); float nv = max(dot(n, V), 0.0); float fr = 0.03 + 0.97 * pow(1.0 - nv, 5.0);
  float dep = max(WATER - bed(vec2(vW.x, -vW.z) + n.xz * 2.0), 0.0); float path = dep * (0.7 + 0.5 / max(nv, 0.2));
  vec2 un = (vec2(vW.x, -vW.z) - MAPN.xy) * MAPN.z; float sun = texture(uN, (un + 0.5) / vec2(textureSize(uN, 0))).w * veil(vW); sun *= shade(vW, vec3(0.0, 1.0, 0.0));
  vec3 R = reflect(-V, n); R.y = abs(R.y) + 0.01; R = normalize(R); vec3 ref = skyBase(R);
#ifdef MIRROR
  vec2 uv = gl_FragCoord.xy * uPx; vec4 m = texture(uMir, clamp(uv + n.xz * vec2(0.055, 0.10), 0.002, 0.998)); vec3 lm = pow(m.rgb, vec3(2.2)); lm = lm / max(1.18 - lm, 0.14) * 0.72 / EXPO; ref = mix(ref, lm, 0.92);
#endif
  vec3 deep = uC[7].rgb; vec3 shal = vec3(uC[0].w, uC[1].w, uC[2].w);
  float a = 1.0 - exp(-path * 0.42); vec3 bc = mix(shal, deep, 1.0 - exp(-path * 0.13)) * (SKYC * 0.55 + SUNC * 0.22 * sun);
  float fo = texture(uMat, vec3(p * 0.09 + TIME * vec2(0.012, -0.008) + n.xz * 0.3, 5.0)).b; float edge = smoothstep(1.5, 0.05, dep + (fo - 0.4) * 1.1) * step(0.01, dep) ;
  vec3 c = mix(bc, ref, fr); c += SUNC * (pow(max(dot(R, SUN), 0.0), 380.0) * 7.0 + pow(max(dot(R, SUN), 0.0), 40.0) * 0.14) * sun; c += fires(vW, n) * (0.15 + fr);
  c = mix(c, (SKYC * 0.7 + SUNC * 0.42 * sun) * 0.85, edge * 0.75); a = max(max(a, fr), edge); float dd; vec3 q = air(c, vW, dd); a = max(a, smoothstep(500.0, 1200.0, dist)); o = vec4(film(q, dist).rgb * a, a);
}
"""
    // ------------------------------------------------------------------ après
    val DOWN_FS = HEAD + "uniform sampler2D uTex; uniform vec2 uPx; in vec2 vUv; out vec4 o; void main() { vec4 a = texture(uTex, vUv + uPx * vec2(-1.0, -1.0)); vec4 b = texture(uTex, vUv + uPx * vec2(1.0, -1.0)); vec4 c = texture(uTex, vUv + uPx * vec2(-1.0, 1.0)); vec4 d = texture(uTex, vUv + uPx * vec2(1.0, 1.0)); vec3 s = (a.rgb + b.rgb + c.rgb + d.rgb) * 0.25; float l = max(s.r, max(s.g, s.b)); float lo = min(min(a.a, b.a), min(c.a, d.a)); o = vec4(s * smoothstep(0.80, 1.0, l), lo < 0.62 ? max(max(a.a, b.a), max(c.a, d.a)) : lo); }"
    val BLUR_FS = HEAD + "uniform sampler2D uTex; uniform vec2 uPx; in vec2 vUv; out vec4 o; void main() { o = texture(uTex, vUv) * 0.227 + (texture(uTex, vUv + uPx * 1.385) + texture(uTex, vUv - uPx * 1.385)) * 0.316 + (texture(uTex, vUv + uPx * 3.231) + texture(uTex, vUv - uPx * 3.231)) * 0.0703; }"
    /** Rayons : ce qui brille autour du soleil s'étire depuis lui. */
    val RAYS_FS = HEAD + "uniform sampler2D uTex; uniform vec4 uAt; in vec2 vUv; out vec4 o; void main() { vec2 v = (uAt.xy - vUv) * 0.052 * uAt.z; vec2 p = vUv + v * fract(52.98 * fract(dot(gl_FragCoord.xy, vec2(0.0671, 0.00584)))); float s = 0.0; float w = 1.0; for (int i = 0; i < 16; i++) { s += smoothstep(0.93, 1.0, texture(uTex, p).a) * w; w *= 0.945; p += v; } vec2 e = (uAt.xy - vUv) * vec2(uAt.w, 1.0); o = vec4(vec3(s / 11.0 * exp(-dot(e, e) * 2.2)), 1.0); }"
    fun finalFs(aa: Boolean) = HEAD + (if (aa) "#define AA\n" else "") + """
uniform sampler2D uTex; uniform sampler2D uHalo; uniform sampler2D uWide; uniform sampler2D uRays; uniform vec2 uPx; uniform vec4 uGrade; uniform vec4 uRayC; uniform vec4 uMix; in vec2 vUv; out vec4 o;
float lu(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
void main() {
  vec3 c = texture(uTex, vUv).rgb;
#ifdef AA
  vec3 nw = texture(uTex, vUv + uPx * vec2(-0.75)).rgb, ne = texture(uTex, vUv + uPx * vec2(0.75, -0.75)).rgb, sw = texture(uTex, vUv + uPx * vec2(-0.75, 0.75)).rgb, se = texture(uTex, vUv + uPx * vec2(0.75)).rgb; float a = lu(nw), b = lu(ne), d = lu(sw), e = lu(se), m = lu(c); float lo = min(m, min(min(a, b), min(d, e))), hi = max(m, max(max(a, b), max(d, e)));
  if (hi - lo > max(0.03, hi * 0.08)) { vec2 g = vec2(-((a + b) - (d + e)), (a + d) - (b + e)); float k = 1.0 / (min(abs(g.x), abs(g.y)) + max((a + b + d + e) * 0.03, 0.008)); g = clamp(g * k, -6.0, 6.0) * uPx; vec3 u = 0.5 * (texture(uTex, vUv - g / 6.0).rgb + texture(uTex, vUv + g / 6.0).rgb); vec3 w = u * 0.5 + 0.25 * (texture(uTex, vUv - g * 0.5).rgb + texture(uTex, vUv + g * 0.5).rgb); float l = lu(w); c = (l < lo || l > hi) ? u : w; }
#else
  vec3 q = texture(uTex, vUv + vec2(uPx.x, 0.0)).rgb + texture(uTex, vUv - vec2(uPx.x, 0.0)).rgb + texture(uTex, vUv + vec2(0.0, uPx.y)).rgb + texture(uTex, vUv - vec2(0.0, uPx.y)).rgb; c = clamp(c + clamp((c - q * 0.25) * 0.42, -0.06, 0.06), 0.0, 1.0);
#endif
  vec3 b2 = texture(uHalo, vUv).rgb * 0.30 + texture(uWide, vUv).rgb * 0.42; c = 1.0 - (1.0 - c) * (1.0 - b2 * uMix.x); c = 1.0 - (1.0 - c) * (1.0 - uRayC.rgb * texture(uRays, vUv).r * uRayC.w);
  float l = lu(c); c = mix(vec3(l), c, uGrade.x); c = clamp((c - 0.5) * uGrade.y + 0.5, 0.0, 1.0); c += vec3(uGrade.z, uGrade.z * 0.25, -uGrade.z) * smoothstep(0.35, 0.95, l) + vec3(-uGrade.w * 0.5, 0.0, uGrade.w) * (1.0 - smoothstep(0.0, 0.45, l));
  vec2 v = vUv - 0.5; c *= 1.0 - 0.13 * smoothstep(0.40, 0.95, length(v) * 1.2); c = mix(c, uMix.yyy, uMix.z);
  float g = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) - 0.5; o = vec4(c + g / 160.0, 1.0);
}
"""
}
