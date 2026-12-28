package com.goodbrainrot.app.ui.dragon

// ===========================================================================
// Les matières du cavalier : acier satiné et gravé, cuir usé, laine, fourrure, corne, cheveux, et la cape, dont la surface est
// calculée ici à partir de ses points. Rien de brillant comme du plastique : la lumière glisse, le grain se voit.
// ===========================================================================
internal object RiderShaders {
    fun vs(shadow: Boolean) = WingShaders.HEAD + WingShaders.FRAME_UBO + """
layout(std140) uniform Bones { vec4 bone[183]; };
layout(location = 0) in vec4 aP; layout(location = 1) in vec4 aN; layout(location = 2) in vec4 aM; layout(location = 3) in uvec4 aB; layout(location = 4) in vec4 aW;
uniform vec4 uBody; uniform vec4 uCut; out vec3 vW; out vec3 vN; out vec3 vR; out vec4 vM; out vec2 vS;
const int S0 = ${K.SHEET}; const int SW = ${K.NU + 2};
void main() {
  vec3 p = aP.xyz * uBody.x; int mat = int(aM.z * 15.94 + 0.03); vS = vec2(aP.w * 16.0, 0.0); vM = vec4(aM.xyw, float(mat)); vec3 w = vec3(0.0), n = vec3(0.0);
  if (mat == 10) {
    // la cape : une surface lisse qui passe entre ses points, et les plis qui descendent des épaules
    vec2 g = p.xy * vec2(${K.NU - 1}.0, ${K.NV - 1}.0); vec2 b = clamp(floor(g), vec2(0.0), vec2(${K.NU - 2}.0, ${K.NV - 2}.0)); vec2 f = g - b; vec2 q = 1.0 - f; ivec2 i = ivec2(b);
    vec4 bu = vec4(q.x * q.x * q.x, 3.0 * f.x * f.x * f.x - 6.0 * f.x * f.x + 4.0, 3.0 * q.x * q.x * q.x - 6.0 * q.x * q.x + 4.0, f.x * f.x * f.x) / 6.0; vec4 bv = vec4(q.y * q.y * q.y, 3.0 * f.y * f.y * f.y - 6.0 * f.y * f.y + 4.0, 3.0 * q.y * q.y * q.y - 6.0 * q.y * q.y + 4.0, f.y * f.y * f.y) / 6.0;
    vec4 du = vec4(-q.x * q.x, 3.0 * f.x * f.x - 4.0 * f.x, -3.0 * q.x * q.x + 4.0 * q.x, f.x * f.x) * 0.5; vec4 dv = vec4(-q.y * q.y, 3.0 * f.y * f.y - 4.0 * f.y, -3.0 * q.y * q.y + 4.0 * q.y, f.y * f.y) * 0.5; vec3 s = vec3(0.0), su = vec3(0.0), sv = vec3(0.0);
    for (int r = 0; r < 4; r++) { vec3 a = vec3(0.0), e = vec3(0.0); for (int c = 0; c < 4; c++) { vec3 k = bone[S0 + (i.y + r) * SW + i.x + c].xyz; a += bu[c] * k; e += du[c] * k; } s += bv[r] * a; su += bv[r] * e; sv += dv[r] * a; }
    vec3 m = normalize(cross(sv, su)); float ph = (p.x - 0.5) * uCut.x * 6.2832; float deep = uCut.y * smoothstep(0.02, 0.55, p.y) * (0.55 + 0.45 * smoothstep(0.0, 0.18, min(p.x, 1.0 - p.x))) * (1.0 - 0.6 * (1.0 - smoothstep(0.10, 0.30, abs(p.x - 0.5))) * (1.0 - smoothstep(0.50, 0.85, p.y))); float sway = 0.7 * sin(TIME * 1.3 + p.y * 2.2) + 1.1 * p.y * sin(p.x * 5.0 + 1.0);
    float d = cos(ph + sway) + 0.35 * cos(ph * 2.0 + 1.3 - sway); float dd = -(sin(ph + sway) + 0.70 * sin(ph * 2.0 + 1.3 - sway)) * uCut.x * 6.2832; s += m * d * deep; m = normalize(m - su * ${K.NU - 1}.0 / max(dot(su, su) * ${(K.NU - 1) * (K.NU - 1)}.0, 1e-5) * dd * deep);
    vS = vec2(d, p.y); vM.x = p.x; vec4 a4 = vec4(s, 1.0); w = vec3(dot(bone[0], a4), dot(bone[1], a4), dot(bone[2], a4)); n = vec3(dot(bone[0].xyz, m), dot(bone[1].xyz, m), dot(bone[2].xyz, m));
  } else {
    uvec4 b = aB * 3u; vec4 q = vec4(p, 1.0);
    for (int i = 0; i < 4; i++) { float k = aW[i]; if (k <= 0.0) continue; vec4 a = bone[b[i]], c = bone[b[i] + 1u], d = bone[b[i] + 2u]; w += k * vec3(dot(a, q), dot(c, q), dot(d, q)); n += k * vec3(dot(a.xyz, aN.xyz), dot(c.xyz, aN.xyz), dot(d.xyz, aN.xyz)); }
  }
  vW = w; vN = n; vR = p; gl_Position = """ + (if (shadow) "uSh" else "uVP") + """ * vec4(w, 1.0);
}
"""
    val FS = WingShaders.HEAD + WingShaders.FRAME_UBO + WingShaders.LIGHT + WingShaders.SURF + """
uniform vec4 uBody; uniform vec4 uPal[16]; uniform vec4 uCape[2]; in vec3 vW; in vec3 vN; in vec3 vR; in vec4 vM; in vec2 vS; out vec4 o;
#define MET uPal[2].rgb
#define ORN uPal[3].rgb
#define LUM uPal[11].rgb
vec3 grain(float k, float layer) { return texture(uMat, vec3(vR.zy * k + vR.x * k * 0.63, layer)).rgb; }
float band(float x, float a, float b) { float w = fwidth(x) * 0.75 + 0.002; return smoothstep(a - w, a + w, x) * (1.0 - smoothstep(b - w, b + w, x)); }
float inside(float d) { float w = fwidth(d) * 0.75 + 0.002; return 1.0 - smoothstep(-w, w, d); }
float seg(vec2 p, vec2 a, vec2 b) { vec2 q = p - a, d = b - a; return length(q - d * clamp(dot(q, d) / dot(d, d), 0.0, 1.0)); }
/** Une écriture inventée : une hampe, et des traits obliques qui changent d'une case à l'autre. */
float rune(vec2 p, float id) {
  float h = fract(sin(id * 12.9898) * 43758.5453), g = fract(h * 57.31), k = fract(h * 91.7); vec2 q = p; float d = seg(q, vec2(-0.12, -0.42), vec2(-0.12, 0.42));
  d = min(d, h < 0.5 ? seg(q, vec2(-0.12, 0.42), vec2(0.24, 0.12)) : seg(q, vec2(-0.12, 0.05), vec2(0.24, 0.36))); d = min(d, g < 0.35 ? seg(q, vec2(0.24, 0.12), vec2(-0.12, -0.14)) : g < 0.7 ? seg(q, vec2(-0.12, -0.05), vec2(0.24, -0.36)) : seg(q, vec2(0.24, 0.36), vec2(0.24, -0.20))); if (k > 0.6) d = min(d, seg(q, vec2(-0.12, -0.42), vec2(0.20, -0.18))); return d;
}
void main() {
  if (vW.y < CLIP) discard;
  int mat = int(vM.w + 0.5); vec3 n = normalize(vN); vec3 V = EYE - vW; float dist = length(V); V /= dist; bool front = gl_FrontFacing; if (!front) n = -n; float ao = vM.y; vec3 alb = uPal[mat].rgb; vec3 c; float gloss = 0.0, metal = 0.0, sheen = 0.0, power = 24.0; vec3 lum = vec3(0.0); vec3 tone = alb;
  float mott = texture(uMat, vec3(vR.xz * 0.9 + vR.y * 0.57, 2.0)).b; vec3 e1 = normalize(cross(abs(n.y) > 0.9 ? vec3(1.0, 0.0, 0.0) : vec3(0.0, 1.0, 0.0), n)), e2 = cross(n, e1);
  if (mat == 10) {
    float u = vM.x, v = vS.y, a = abs(u - 0.5) * 2.0; float hem = texture(uMat, vec3(vec2(u * 1.3, v * 1.6), 1.0)).b; vec3 w = texture(uMat, vec3(vec2(u * 3.1, v * 4.3), 1.0)).rgb; n = normalize(n + (e1 * (w.x - 0.5) + e2 * (w.y - 0.5)) * 0.45); ao = (0.70 + 0.30 * smoothstep(-1.1, 0.7, vS.x)) * smoothstep(-0.10, 0.16, v); vec2 q = vec2((u - 0.5) * 0.95, v * uBody.y);
    float rim = min((1.0 - a) * 0.46, vR.z);
#CAPES#
    alb *= 0.72 + 0.42 * w.z; sheen = 0.55; tone = alb;
  } else if (mat == 2 || mat == 14) {
    vec3 g = grain(1.9, 2.0); float worn = texture(uMat, vec3(vR.zy * 0.8 + vR.x * 0.6, 0.0)).b; n = normalize(n + (e1 * (g.x - 0.5) + e2 * (g.y - 0.5)) * 0.22); metal = 1.0; alb = alb * (0.72 + 0.40 * worn); gloss = 0.55; power = 20.0;
    if (mat == 14) { float u = vM.x, v = vM.z, a = min(u, 1.0 - u) * 2.2, b = min(v, 1.0 - v); float e = min(a, b * 1.4); float s = vS.x; vec3 t = texture(uMat, vec3(vec2(abs(u - 0.5) * 2.6, v * 0.95) * (s > 2.5 ? 1.25 : 1.0), ${WingEngineLayers.ENGRAVE}.0)).rgb; float on = smoothstep(0.14, 0.18, e); float line = band(e, 0.095, 0.130); n = normalize(n + (e1 * (t.x - 0.5) + e2 * (t.y - 0.5)) * 1.1 * on); alb = mix(alb * (1.0 - (s > 1.5 && s < 2.5 ? 0.22 : 0.45) * on * (1.0 - t.z)), ORN, max(line, on * smoothstep(0.55, 0.80, t.z) * (s > 1.5 ? 0.35 : 0.85))); ao *= 1.0 - 0.30 * on * (1.0 - t.z); }
    else if (vM.x > 0.5) { vec3 t = texture(uMat, vec3(vec2(abs(vR.x), vR.y) * 2.3 + vec2(0.0, 0.1), ${WingEngineLayers.ENGRAVE}.0)).rgb; n = normalize(n + (e1 * (t.x - 0.5) + e2 * (t.y - 0.5)) * 0.7); alb *= 0.74 + 0.36 * t.z; }
    tone = alb;
  } else if (mat == 3) { vec3 g = grain(2.6, 2.0); n = normalize(n + (e1 * (g.x - 0.5) + e2 * (g.y - 0.5)) * 0.25); metal = 1.0; gloss = 0.60; power = 18.0; alb *= 0.70 + 0.45 * g.z; tone = alb; }
  else if (mat == 4 || mat == 5) { vec3 g = grain(1.5, 5.0); n = normalize(n + (e1 * (g.x - 0.5) + e2 * (g.y - 0.5)) * 0.7); alb *= (0.62 + 0.62 * mott) * (0.75 + 0.35 * g.z); alb = mix(alb, uPal[5].rgb * 1.5, vM.x * 0.55); gloss = 0.16; power = 14.0; }
  else if (mat == 6 || mat == 12) {
    vec3 g = grain(2.4, 1.0); n = normalize(n + (e1 * (g.x - 0.5) + e2 * (g.y - 0.5)) * 0.8); alb *= 0.66 + 0.60 * g.z; sheen = 0.35;
    if (mat == 12) { float u = vM.x, v = vM.z, e = min(min(u, 1.0 - u) * 1.6, min(v, 1.0 - v)); if (e > 0.001) { float z = abs(fract(v * 14.0) - 0.5) * 2.0; alb = mix(alb, uPal[3].rgb * 0.75, band(e, 0.075, 0.105) + band(e + z * 0.03, 0.155, 0.185)); } }
  }
  else if (mat == 7) { alb = mix(alb * 0.42, alb, smoothstep(0.0, 0.55, vM.x)); alb = mix(alb, uPal[15].rgb, smoothstep(0.45, 1.0, vM.x) * step(0.45, vM.z) * 0.85); alb *= 0.80 + 0.35 * vM.z; sheen = 0.45; }
  else if (mat == 1) { float s = texture(uMat, vec3(vec2(vM.z * 3.1 + vS.x * 0.13, vS.x * 0.6), 6.0)).b; alb *= (0.55 + 0.75 * s) * (0.72 + 0.50 * vM.x) * (0.80 + 0.40 * vM.z); gloss = 0.10; power = 10.0; sheen = 0.25; }
  else if (mat == 0) { vec3 g = grain(3.0, 2.0); alb *= 0.93 + 0.12 * g.z; alb = mix(alb, alb * vec3(1.02, 0.52, 0.48), vM.x * 0.75); alb = mix(alb, uCape[1].rgb * 0.8, vM.z * 0.75); gloss = 0.05; }
  else if (mat == 8) { alb = mix(alb * vec3(0.42, 0.34, 0.28), alb, smoothstep(0.0, 0.75, vM.x)) * (0.86 + 0.14 * sin(vS.x * 46.0)) * (0.80 + 0.35 * mott); gloss = 0.14; }
  else if (mat == 9) { float r = vS.x; float w = fwidth(r) * 0.8 + 0.01; alb = mix(vec3(0.006), uPal[9].rgb * (0.55 + 1.5 * smoothstep(0.36, 0.76, r)), smoothstep(0.36 - w, 0.36 + w, r)); alb = mix(alb, vec3(0.03), smoothstep(0.74 - w, 0.74 + w, r)); alb = mix(alb, vec3(0.56, 0.54, 0.52), smoothstep(0.83 - w, 0.83 + w, r)); ao = 0.9; gloss = 0.5; power = 90.0; }
  else if (mat == 11) { lum = LUM * (1.10 + 0.35 * sin(TIME * 1.9 + vR.z * 5.0)); alb = LUM * 0.4; }
  float sun = shade(vW, n) * uBody.z; vec3 H = normalize(SUN + V); float nh = max(dot(n, H), 0.0), nv = max(dot(n, V), 0.0), fr = pow(1.0 - nv, 4.0);
  if (metal > 0.5) {
    // métal : peu de couleur propre, le ciel et le sol qui s'y étalent, et un long reflet de soleil
    vec3 R = normalize(reflect(-V, n) + n * 0.35); vec3 sky = mix(GNDC * 0.42 + SKYC * 0.34, skyBase(vec3(R.x, max(R.y, 0.0), R.z)), smoothstep(-0.25, 0.30, R.y)); c = lit(alb * 0.40, n, vW, sun, ao) + sky * tone * (0.62 + 0.38 * fr) * ao; c += SUNC * tone * (pow(nh, power) * gloss + pow(nh, 5.0) * 0.10) * sun * ao;
  } else {
    c = lit(alb, n, vW, sun, ao); if (mat == 0) c += alb * SUNC * vec3(0.30, 0.09, 0.05) * smoothstep(-0.45, 0.35, dot(n, SUN)) * (0.4 + 0.6 * sun); if (mat == 10 || mat == 7) c += alb * SUNC * max(dot(-n, SUN), 0.0) * 0.20 * sun; c += SUNC * pow(nh, power) * gloss * sun * ao * 0.6;
    c += alb * (SKYC * 1.1 + SUNC * 0.10 * sun) * pow(1.0 - nv, 3.0) * sheen * ao;
  }
  c += (SKYC * 0.10 + SUNC * 0.035 * sun) * fr * ao; c += lum;
  o = film(air(c, vW, dist), dist);
}
"""
    /** Ce qui est tissé dans la cape. q : mètres depuis le milieu du col ; rim : distance au bord ; front : l'endroit. */
    private val WOVEN = arrayOf(
        // rouge profond, galon d'or double, et un blason : le soleil à huit rayons
        """
    alb = front ? uCape[0].rgb : uCape[0].rgb * 0.42; float z = abs(fract((a > 0.86 ? v * 9.0 : u * 8.0)) - 0.5); float gold = band(rim, 0.020, 0.044) + band(rim + z * 0.020, 0.066, 0.076);
    vec2 h = vec2(q.x, q.y - 0.66); float l = length(h); float k = abs(fract(atan(h.x, h.y) * 1.27324 + 0.5) - 0.5) * 2.0; float w8 = abs(fract(atan(h.x, h.y) * 0.63662 + 0.5) - 0.5) * 2.0; float far = mix(0.330, 0.225, smoothstep(0.25, 0.75, w8)); float s = min(l - 0.070, abs(l - 0.106) - 0.0100); s = min(s, max(k * l * 0.785 - 0.050 * (1.0 - l / far), 0.128 - l));
    if (front) alb = mix(alb, uCape[1].rgb, clamp(gold + inside(s), 0.0, 1.0) * 0.92);
""",
        // laine claire, bandes tissées de chevrons, ourlet effiloché
        """
    float fringe = vR.z + 0.030 * (abs(fract(u * 34.0) - 0.5) * 2.0) - 0.030; if (fringe < 0.0) discard; alb = front ? uCape[0].rgb * (0.80 + 0.30 * hem) : uCape[0].rgb * 0.45; float z = abs(fract(u * 9.0) - 0.5); float y = vR.z; float w1 = band(y, 0.075, 0.090) + band(y, 0.225, 0.240) + band(y + z * 0.090, 0.130, 0.165) + band(y + z * 0.090, 0.185, 0.200); float w2 = band(y, 0.46, 0.475) + band(y + z * 0.06, 0.505, 0.525) + band(y, 0.555, 0.570); float side = band((1.0 - a) * 0.46, 0.022, 0.040);
    if (front) alb = mix(alb, uCape[1].rgb, clamp(w1 + w2 + side * step(0.24, y), 0.0, 1.0) * 0.90);
""",
        // du bleu nuit au lilas pâle ; les runes courent le long des bords et au milieu, et luisent doucement
        """
    float fade = smoothstep(0.38, 1.05, v + (hem - 0.5) * 0.10); alb = mix(uCape[0].rgb, uCape[1].rgb, fade * fade) * (front ? 1.0 : 0.55); float line = band(rim, 0.012, 0.024) + band(rim, 0.118, 0.126); alb = mix(alb, uPal[3].rgb, band(rim, 0.0, 0.012) * 0.8);
    float side = (1.0 - a) * 0.46; vec2 g = vec2((side - 0.071) / 0.105, v * uBody.y / 0.135); float id = floor(g.y) + (u > 0.5 ? 40.0 : 0.0); float r = rune(vec2(g.x * (u > 0.5 ? 1.0 : -1.0), 0.5 - fract(g.y)) * 1.15, id); float on = inside(r - 0.055) * step(0.3, v * uBody.y) * step(abs(g.x), 0.5) * step(0.15, vR.z);
    vec2 h = vec2(abs(q.x), q.y - 0.52); float s = abs(length(h) - 0.115) - 0.006; s = min(s, seg(h, vec2(0.0, -0.20), vec2(0.0, 0.24)) - 0.0065); s = min(s, seg(h, vec2(0.0, -0.06), vec2(0.075, -0.155)) - 0.006); s = min(s, seg(h, vec2(0.0, 0.03), vec2(0.082, -0.080)) - 0.006); s = min(s, seg(h, vec2(0.0, 0.12), vec2(0.050, 0.050)) - 0.006); s = min(s, abs(h.x) * 1.5 + abs(h.y - 0.29) - 0.030); on = max(on, inside(s));
    float puls = 0.75 + 0.25 * sin(TIME * 1.6 - v * 6.0); if (front) lum = LUM * (on * 1.05 + line * 0.35) * puls; else lum = LUM * on * 0.10;
""")
    fun fs(kind: Int) = FS.replace("#CAPES#", WOVEN[kind - 1])
}
/** Le rang de la gravure parmi les matières (WingEngine.LAYERS). */
internal object WingEngineLayers { const val ENGRAVE = 11 }
