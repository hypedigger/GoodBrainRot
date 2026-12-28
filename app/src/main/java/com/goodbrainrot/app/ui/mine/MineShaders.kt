package com.goodbrainrot.app.ui.mine

// ===========================================================================
// « Mine de rien » — shaders (OpenGL ES 3.0).
//
// Sous terre, tout est mat : la roche prend la lumière chaude des lanternes, le bleu des cristaux et le faisceau du casque, qui
// porte de vraies ombres. Une grande lumière douce (elle aussi avec ses ombres) dessine les volumes ; le pied des blocs s'assombrit
// d'après le plan de la galerie. La netteté (1 - flou) voyage dans le canal alpha de l'image.
// ===========================================================================
internal object MineShaders {
    const val LAMPS = 8
    private const val HEAD = "#version 300 es\nprecision highp float;\nprecision highp sampler2DShadow;\nprecision highp sampler2DArray;\n"

    private const val AIR = """
uniform vec3 uEye; uniform vec4 uFog; uniform vec4 uFocus; uniform vec2 uLook;
float hash1(vec2 p) { return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715)))); }
vec3 lin(vec3 c) { return c * c * (0.30 + 0.70 * c); }
vec3 tone(vec3 c) { c *= uLook.y; float l = dot(c, vec3(0.25, 0.62, 0.13)); c = mix(vec3(l), c, mix(0.98, 0.72, smoothstep(0.7, 3.2, l))); c = (c * (2.35 * c + 0.05)) / (c * (2.25 * c + 0.62) + 0.13); return pow(clamp(c, 0.0, 1.0), vec3(1.0 / 2.2)); }
float sharp(vec3 p) { float d = length(p - uEye); float far = max(d - uFocus.x * uFocus.y, 0.0) / d * uFocus.z; float near = max(uFocus.x * uFocus.w - d, 0.0) / max(d, 1e-3) * 1.5; return 1.0 - clamp(max(far, near), 0.0, 1.0); }
vec4 leave(vec3 c, vec3 p) { float d = length(p - uEye); c = mix(c, uFog.rgb, (1.0 - exp(-max(d - uFog.w, 0.0) * 0.050)) * 0.80); return vec4(tone(c) + (hash1(gl_FragCoord.xy) - 0.5) / 180.0, sharp(p)); }
"""
    private fun light(lamps: Int) = """
uniform sampler2DArray uTex; uniform sampler2D uOcc; uniform vec4 uGrid;
uniform vec3 uKey; uniform vec3 uKeyC; uniform vec3 uSkyC; uniform vec3 uGndC; uniform sampler2DShadow uShT; uniform mat4 uSh; uniform vec4 uShP;
uniform vec4 uLampP[$lamps]; uniform vec3 uLampC[$lamps]; uniform vec4 uHeadP; uniform vec4 uHeadD; uniform vec3 uHeadC; uniform sampler2DShadow uHShT; uniform mat4 uHSh; uniform vec4 uPulse; uniform vec3 uPulseC; uniform vec4 uWave;
float shade(vec3 p, vec3 n) {
  vec4 s = uSh * vec4(p + n * uShP.y, 1.0); vec3 c = s.xyz * 0.5 + 0.5; vec2 e = abs(s.xy); float edge = 1.0 - smoothstep(0.86, 0.99, max(e.x, e.y)); if (edge <= 0.0 || c.z > 1.0) return 1.0; float t = uShP.x; float a = 0.0;
#ifdef SOFT
  float r = hash1(gl_FragCoord.xy) * 6.2832; float cr = cos(r); float sr = sin(r); mat2 m = mat2(cr, sr, -sr, cr) * t * 2.4;
  a += texture(uShT, vec3(c.xy + m * vec2(-0.33, -0.94), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(0.94, -0.33), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(0.20, 0.57), c.z)); a += texture(uShT, vec3(c.xy + m * vec2(-0.57, 0.20), c.z)); a *= 0.25;
#else
  a = texture(uShT, vec3(c.xy, c.z));
#endif
  return mix(1.0, a, edge);
}
/** Ce que le plan de la galerie cache de lumière en ce point : x, blocs voisins ; y, hors de la galerie ; zw, ballast et éboulis. */
vec4 plan(vec3 p, vec3 n) { return texture(uOcc, (p.xz + n.xz * 0.50 - uGrid.xy) * uGrid.zw); }
struct Lit { vec3 dif; vec3 spec; };
Lit lamps(vec3 p, vec3 n, vec3 g, vec3 v, float ao, float gloss, float thin) {
  Lit o; float ex = mix(7.0, 120.0, gloss); float kl = dot(n, uKey); float sh = dot(g, uKey) > -0.2 ? shade(p, g) : 0.0; float d0 = clamp((kl + 0.18) / 1.18, 0.0, 1.0);
  vec3 key = uKeyC * sh; o.dif = mix(uGndC, uSkyC, n.y * 0.5 + 0.5) * ao + key * d0 * d0 * mix(ao, 1.0, 0.6); vec3 h = normalize(uKey + v); o.spec = key * pow(max(dot(n, h), 0.0), ex) * step(0.0, kl);
  for (int i = 0; i < $lamps; i++) {
    vec3 d = uLampP[i].xyz - p; float l2 = dot(d, d); float w = max(0.0, 1.0 - l2 * uLampP[i].w); if (w <= 0.0) continue; w = w * w / (0.28 + 0.50 * l2); d *= inversesqrt(l2 + 1e-4);
    float nl = clamp((dot(n, d) + 0.22 + thin) / (1.22 + thin), 0.0, 1.0); o.dif += uLampC[i] * w * nl * mix(ao, 1.0, 0.45); o.spec += uLampC[i] * w * pow(max(dot(n, normalize(d + v)), 0.0), ex) * step(0.0, dot(g, d)) * 0.7;
  }
  // le faisceau du casque : un cœur vif, un bord doux, des ombres
  { vec3 d = uHeadP.xyz - p; float l = length(d); d /= max(l, 1e-3); float c = dot(-d, uHeadD.xyz); float cone = smoothstep(uHeadD.w, uHeadD.w + 0.20, c); if (cone > 0.0 && l < uHeadP.w) {
    vec4 s = uHSh * vec4(p + g * 0.05, 1.0); vec3 q = s.xyz / s.w * 0.5 + 0.5; float a = texture(uHShT, vec3(q.xy * uShP.z, q.z - 0.0012)); float f = 1.0 - l / uHeadP.w; float w = (cone * 0.62 + 0.75 * smoothstep(0.90, 0.995, c)) * f * f * 3.4 / (0.9 + 0.22 * l * l) * a;
    float nl = clamp((dot(n, d) + 0.10) / 1.10, 0.0, 1.0); o.dif += uHeadC * w * nl; o.spec += uHeadC * w * pow(max(dot(n, normalize(d + v)), 0.0), ex) * step(0.0, dot(g, d)) * 0.5; } }
  // un éclat (bloc qui saute, trésor) éclaire tout autour de lui
  if (uPulse.w > 0.0) { vec3 d = uPulse.xyz - p; float l2 = dot(d, d); o.dif += uPulseC * uPulse.w * clamp(dot(n, d) * inversesqrt(l2 + 1e-4) * 0.6 + 0.4, 0.0, 1.0) / (0.5 + 0.8 * l2); }
  // la porte s'ouvre : une onde de lumière chaude traverse toute la salle
  if (uWave.w > 0.0) o.dif += vec3(1.0, 0.62, 0.26) * uWave.w * smoothstep(2.0, 0.0, abs(length(p.xz - uWave.xy) - uWave.z)) * (0.55 + 0.45 * n.y);
  return o;
}
/** La roche mère boit la lumière chaude : même au pied d'une lanterne elle reste froide, plus sombre que ce qui se casse. */
vec3 cold(vec3 l) { return mix(l, dot(l, vec3(0.30, 0.55, 0.15)) * vec3(0.84, 0.96, 1.12), 0.74) * 0.90; }
/** Une trame vue des trois côtés à la fois ; [nn] : la normale, relevée par le relief. */
vec4 tri(vec3 p, vec3 n, float layer, float bump, out vec3 nn) {
  vec3 w = abs(n); w = w * w * w * w; w /= w.x + w.y + w.z + 1e-5; vec4 a = vec4(0.0); vec3 k = vec3(0.0);
  if (w.x > 0.03) { vec4 t = texture(uTex, vec3(p.zy, layer)); a += t * w.x; k += vec3(0.0, t.a - 0.502, t.b - 0.502) * w.x; }
  if (w.y > 0.03) { vec4 t = texture(uTex, vec3(p.xz, layer)); a += t * w.y; k += vec3(t.b - 0.502, 0.0, t.a - 0.502) * w.y; }
  if (w.z > 0.03) { vec4 t = texture(uTex, vec3(p.xy, layer)); a += t * w.z; k += vec3(t.b - 0.502, t.a - 0.502, 0.0) * w.z; }
  nn = normalize(n + k * bump); return a;
}
"""
    // ------------------------------------------------------------------ objets
    private const val TURN = "vec3 turn(vec4 q, vec3 v) { return v + 2.0 * cross(q.xyz, cross(q.xyz, v) + q.w * v); }\n"
    /**
     * iFx : x, étirement en hauteur ; y, fentes (partie entière, 0 à 64) et éclat (partie décimale) ; z, rôle : -1, à part (ici, seule son ombre
     * compte) ; 0, décor ; 1 et 2, bloc qui cache un cristal ou un trésor (la lumière passe par les fentes) ; 3, le héros ; 4, os pas encore trouvé.
     */
    fun objVs(see: Boolean) = HEAD + """
layout(location=0) in vec3 aPos; layout(location=1) in vec4 aNrm; layout(location=2) in vec4 aCol; layout(location=3) in vec4 aMat;
layout(location=4) in vec4 iPos; layout(location=5) in vec4 iRot; layout(location=6) in vec4 iTint; layout(location=7) in vec3 iFx;
""" + TURN + """
uniform mat4 uVP; uniform vec3 uVeinS; out vec3 vP; out vec3 vN; out vec3 vL; out vec3 vG; out vec4 vC; out vec3 vM; flat out vec4 vQ; flat out vec3 vK; flat out float vId;
void main() {
  vec3 s = vec3(iPos.w); s.y *= 1.0 + iFx.x; s.xz *= 1.0 - iFx.x * 0.35; vec3 l = aPos * s; vec3 p = turn(iRot, l) + iPos.xyz; vec3 g = normalize(aNrm.xyz / s);
  vP = p; vG = g; vN = turn(iRot, g); vL = l + fract(iTint.rgb * vec3(37.0, 71.0, 53.0)) * 7.0; vQ = iRot; vId = floor(aMat.z * 255.0 + 0.5);
  float rl = ${if (see) "floor(iFx.z)" else "iFx.z"}; bool own = vId == 10.0 && rl > 0.5 && rl < 2.5; vec3 c = aCol.rgb * mix(vec3(1.0), own ? uVeinS : iTint.rgb, aMat.x); vC = vec4(c * c * (0.30 + 0.70 * c), aCol.a); vM = vec3(max(aNrm.w, 0.0), aMat.y, l.y);
  vK = vec3(floor(iFx.y) / 64.0, fract(iFx.y), iFx.z); gl_Position = ${if (see) "uVP * vec4(p, 1.0)" else "iFx.z < 0.0 ? vec4(2.0, 2.0, 2.0, 1.0) : uVP * vec4(p, 1.0)"};
}
"""
    fun objFs(soft: Boolean, lamps: Int, see: Boolean) = HEAD + (if (soft) "#define SOFT\n" else "") + AIR + light(lamps) + TURN + """
in vec3 vP; in vec3 vN; in vec3 vL; in vec3 vG; in vec4 vC; in vec3 vM; flat in vec4 vQ; flat in vec3 vK; flat in float vId; out vec4 o; uniform vec3 uVein; uniform vec3 uGold; uniform float uTime;
${if (see) "uniform float uPass;" else ""}
//                          roche dirt  bois  bois  bois  toile cuir  peau  cuivre os   crist peint lampe gemme fer   mère
const float LAY[16] = float[16](0.0, 1.0, 2.0, 2.0, 2.0, 3.0, 4.0, 5.0, 6.0, 7.0, 0.0, 5.0, 5.0, 0.0, 6.0, 0.0);
const float DEN[16] = float[16](0.46, 0.42, 0.62, 0.62, 0.62, 1.70, 1.10, 1.20, 1.50, 1.00, 0.70, 1.00, 1.00, 0.70, 1.20, 0.30);
const float BMP[16] = float[16](2.10, 1.50, 1.80, 1.80, 1.80, 0.90, 1.40, 0.30, 0.85, 1.30, 0.0, 0.40, 0.0, 0.0, 0.90, 0.42);
const float TON[16] = float[16](1.10, 1.10, 1.15, 1.15, 1.15, 0.80, 0.95, 0.35, 0.90, 0.95, 0.0, 0.40, 0.0, 0.0, 0.80, 0.34);
void main() {
${if (see) """
  // ce qui cache le mineur, le wagonnet ou un coffre s'efface ; l'opacité voyage avec le rôle
  float op = fract(vK.z) / 0.99; if (op < 0.02) discard;
  if (uPass < 0.5) { o = vec4(0.0, 0.0, 0.0, mix(1.0, sharp(vP), op)); return; }""" else ""}
  int id = int(vId); vec3 g = normalize(vN); vec3 lg = normalize(vG); vec3 v = normalize(uEye - vP); vec3 n; vec3 ln; vec3 q = vL; vec3 gg = lg; float gloss = vM.x; float ao = vC.a;
  if (id == 3) { q = q.yxz; gg = gg.yxz; } else if (id == 4) { q = q.zyx; gg = gg.zyx; }
  float role = ${if (see) "floor(vK.z)" else "vK.z"}; vec4 tx = tri(q * DEN[id], gg, LAY[id], BMP[id], ln); if (id == 3) ln = ln.yxz; else if (id == 4) ln = ln.zyx; n = turn(vQ, ln);
  vec3 col = vC.rgb * max(0.42, 1.0 + (tx.r - 0.5) * 2.0 * TON[id]); ao *= mix(0.55, 1.0, tx.g); vec3 glow = vec3(0.0);
  vec4 pl = plan(vP, g); ao *= 1.0 - 0.62 * smoothstep(0.0, 1.1, pl.r * 3.0 - vP.y) * (role > 2.5 ? 0.25 : 1.0); ao *= 1.0 - 0.80 * smoothstep(0.35, 1.0, pl.g);
  if (id == 15) {
    // roche mère : une ardoise polie, en longues couches couchées, un grain fin ; aucune arête, aucune fente
    float w = texture(uTex, vec3(vP.xz * 0.055, 0.0)).r; float h = (vP.y + 0.22 * vP.x + (w - 0.5) * 1.3) * 5.2; float s = sin(h); float s2 = sin(h * 2.7 + 1.3);
    col *= 1.0 + 0.24 * smoothstep(0.30, 0.95, s) - 0.20 * smoothstep(0.60, 1.0, -s) + 0.09 * s2 + (texture(uTex, vec3((abs(n.y) > 0.6 ? vP.xz : vec2(vP.x + vP.z, vP.y)) * 1.7, 1.0)).r - 0.5) * 0.34; ao *= 0.80 + 0.20 * smoothstep(0.0, 0.7, vP.y);
  }
  if (id == 0) {
    // l'arête usée prend un ton plus clair, la poussière se pose sur le dessus
    float dust = smoothstep(0.45, 0.95, g.y) * smoothstep(0.35, 0.65, tx.r); col = mix(col, col * 1.30 + 0.012, dust * 0.55);
    if (vK.x > 0.0) {
      // des fentes fines, inégales, creusées : le fond d'un brun sombre, la lèvre du bas accroche la lumière
      vec3 cn; vec4 cr = tri(vL * 0.62, lg, 8.0, 1.0, cn); float open = smoothstep(cr.g, cr.g + 0.20, vK.x * 1.22); float d = cr.r * 6.0 / mix(0.45, 0.90 + 0.55 * vK.x, open); float line = open * (1.0 - smoothstep(0.20, 1.35, d));
      vec3 sl = turn(vQ, cn - lg) * open; n = normalize(n + sl * 1.5); float lip = smoothstep(0.02, 0.20, sl.y) * (1.0 - line) * open; vec3 deep = vC.rgb * vec3(0.185, 0.115, 0.075) + vec3(0.0030, 0.0016, 0.0008);
      col = mix(col * (1.0 + 0.55 * lip), deep, line * 0.94); ao *= 1.0 - 0.30 * line; gloss *= 1.0 - line;
      // le filon : un fil de lumière au fond, interrompu, jamais un trait plein
      vec3 vein = role > 1.5 ? uGold : uVein; if (role > 0.5 && role < 2.5) { float core = open * (1.0 - smoothstep(0.10, 0.75, d)); float bits = smoothstep(0.42, 0.62, texture(uTex, vec3((vL.xy + vL.zz * 0.7) * 1.35, 0.0)).r); glow += vein * core * bits * (0.10 + 0.85 * vK.x * vK.x) * (0.90 + 0.10 * sin(uTime * 5.0 + vL.x * 4.0)); }
    }
  }
  float nv = clamp(dot(n, v), 0.0, 1.0); float thin = id == 10 || id == 13 ? 0.45 : id == 7 ? 0.20 : id == 9 ? 0.12 : 0.0; Lit li = lamps(vP, n, g, v, ao, gloss, thin); if (id == 15) li.dif = cold(li.dif); vec3 c;
  if (id == 10 || id == 13) {
    // cristal : la lumière entre, se perd dans la masse et ressort par les arêtes
    vec3 dp = vL - turn(vec4(-vQ.xyz, vQ.w), v) * 0.10; vec3 z; vec4 deep = tri(dp * 1.3, lg, 0.0, 0.0, z); float veil = smoothstep(0.42, 0.72, deep.r); float fr = pow(1.0 - nv, 2.5); vec3 rf = reflect(-v, g); float sky = smoothstep(0.1, 0.9, rf.y) * 0.5 + smoothstep(0.55, 0.95, dot(rf, normalize(vec3(0.55, 0.45, -0.5)))) * 1.5;
    // le cœur, vu de face, est plus profond et plus saturé ; le pied se perd dans l'ombre, la pointe s'éclaire
    float up = mix(0.50, 1.18, smoothstep(0.02, 0.75, vM.z)); vec3 body = vC.rgb * mix(vec3(1.0), vC.rgb / (max(vC.r, max(vC.g, vC.b)) + 1e-3), 0.55 * nv * nv); float in0 = mix(1.10, 0.52, nv * nv);
    c = body * (li.dif * 0.75 + 0.02) * up + body * vM.y * (0.40 * in0 + 1.55 * veil * veil * in0 + 1.0 * fr) * 0.95 * up + mix(vC.rgb, vec3(1.0), 0.55) * li.spec * (id == 13 ? 0.9 : 0.75) + mix(vC.rgb, uKeyC, 0.60) * (sky * (0.10 + 0.55 * fr) + 0.10 * fr);
  } else if (id == 12) c = vC.rgb * (0.30 + vM.y * 1.25 * (0.30 + 0.70 * nv)) + li.dif * 0.02;
  else {
    float metal = id == 8 ? 1.0 : id == 14 ? 0.6 : 0.0; vec3 f0 = mix(vec3(0.035 + 0.12 * gloss * gloss), vC.rgb * 1.9 + 0.03, metal);
    c = col * li.dif * mix(1.0, 0.72, metal) + li.spec * f0 * (0.5 + 1.6 * gloss) * ao;
    if (metal > 0.0) { vec3 rf = reflect(-v, n); c += f0 * (mix(uGndC, uSkyC, rf.y * 0.5 + 0.5) * 0.6 + uKeyC * 0.22 * smoothstep(0.35, 0.95, dot(rf, uKey))) * metal * ao; }
    if (id == 7) c += vC.rgb * vec3(1.0, 0.32, 0.18) * 0.10 * pow(1.0 - nv, 2.0) * li.dif;
    c += lin(vC.rgb) * vM.y * 3.0;
  }
  // un liseré détache le héros de la pénombre
  if (role > 2.5 && role < 3.5) { float r = pow(1.0 - nv, 2.6) * clamp(dot(n, normalize(vec3(0.30, 0.75, -0.55))) + 0.25, 0.0, 1.0); c += (vec3(1.0, 0.72, 0.42) * 0.42 + vC.rgb * 0.5) * r * ao; c += vC.rgb * clamp(dot(n, normalize(vec3(-0.25, 0.55, 0.80))) * 0.6 + 0.4, 0.0, 1.0) * 0.20; }
  c += glow + (vC.rgb * 0.8 + 0.10) * vK.y * vec3(1.0, 0.86, 0.62) * 0.8;
  o = leave(c, vP);${if (see) " o.a = op;" else ""}
}
"""
    /** Ombre : la silhouette seule. */
    fun shadowVs() = HEAD + "layout(location=0) in vec3 aPos; layout(location=4) in vec4 iPos; layout(location=5) in vec4 iRot; layout(location=7) in vec2 iFx; uniform mat4 uSh;\n" + TURN + "void main() { vec3 l = aPos * iPos.w; l.y *= 1.0 + iFx.x; gl_Position = uSh * vec4(turn(iRot, l) + iPos.xyz, 1.0); }"
    const val EMPTY_FS = "#version 300 es\nprecision mediump float;\nvoid main() {}\n"

    // ------------------------------------------------------------------ le sol et la masse de roche, d'un seul tenant
    fun landVs() = HEAD + "layout(location=0) in vec3 aPos; layout(location=1) in vec3 aNrm; uniform mat4 uVP; out vec3 vP; out vec3 vN; void main() { vP = aPos; vN = aNrm; gl_Position = uVP * vec4(aPos, 1.0); }"
    fun landFs(soft: Boolean, lamps: Int) = HEAD + (if (soft) "#define SOFT\n" else "") + AIR + light(lamps) + """
in vec3 vP; in vec3 vN; out vec4 o; uniform vec3 uDirt0; uniform vec3 uDirt1; uniform vec3 uRock; uniform vec3 uRub; uniform float uBed; uniform vec4 uDoor; uniform float uTime;
void main() {
  vec3 g = normalize(vN); vec3 v = normalize(uEye - vP); vec4 pl = plan(vP, vec3(0.0)); vec3 n; vec4 a = tri(vP * 0.38, g, 1.0, 1.7, n); float big = texture(uTex, vec3(vP.xz * 0.061, 0.0)).r; float mid = texture(uTex, vec3(vP.zx * 0.19 + 0.3, 1.0)).r;
  float wall = max(smoothstep(0.30, 0.95, vP.y + (a.r - 0.5) * 0.5), uBed * smoothstep(0.06, 0.34, vP.y + (a.r - 0.5) * 0.10)); vec3 col = mix(uDirt0, uDirt1, smoothstep(0.30, 0.70, big * 0.6 + mid * 0.4)) * (1.0 + (a.r - 0.5) * 1.9); float ao = mix(0.55, 1.0, a.g);
  // gravier clair sous les rails, éboulis là où un bloc a sauté
  vec2 off = (vec2(mid, texture(uTex, vec3(vP.xz * 0.23, 1.0)).r) - 0.5) * 2.6; float scat = texture(uOcc, (vP.xz + off - uGrid.xy) * uGrid.zw).a; float rub = smoothstep(0.25, 0.95, scat * (0.35 + 1.1 * mid) + (a.r - 0.5) * 0.9 * scat); col = mix(col, uRub * (0.30 + 0.50 * a.r), rub * 0.32); float bal = smoothstep(0.30, 0.75, pl.b + (a.r - 0.5) * 0.7); col = mix(col, uRub * (0.28 + 0.60 * a.r), bal * 0.50);
  if (wall > 0.0) { vec3 rn; vec4 r = tri(vP * 0.34, g, 0.0, 2.2, rn); col = mix(col, uRock * (1.0 + (r.r - 0.5) * mix(2.3, 1.3, uBed)), wall); n = normalize(mix(n, mix(rn, g, 0.65 * uBed), wall)); ao = mix(ao, mix(0.5, 1.0, r.g), wall); }
  ao *= 1.0 - 0.70 * smoothstep(0.0, 1.0, pl.r * 3.0 - vP.y * 1.2) * (1.0 - wall); float out0 = smoothstep(0.30, 1.0, pl.g); ao *= 1.0 - 0.86 * out0; Lit li = lamps(vP, n, g, v, ao, 0.12, 0.0); li.dif = mix(li.dif, cold(li.dif), wall * uBed);
  // la clarté du tunnel couchée sur le sol : un éventail qui s'élargit, où des chevrons pâles glissent sans hâte vers la porte
  if (uDoor.z > 0.0) { vec2 q = vP.xz - uDoor.xy; float d = max(q.y, 0.0); float w = 0.62 + 0.34 * d; float x = abs(q.x); float a = smoothstep(w * 1.10, w * 0.62, x) * exp(-d * 0.36) * smoothstep(5.6, 3.6, d) * (1.0 - wall);
    float arrow = smoothstep(0.35, 0.95, sin((d - 0.62 * x) * 5.2 + uTime * 2.8)) * smoothstep(0.1, 0.5, q.y); arrow *= smoothstep(0.3, 1.6, d);
    // (un sol sombre en reçoit davantage : le chemin se lit dans toutes les galeries)
    li.dif += vec3(1.0, 0.66, 0.32) * uDoor.z * a * (1.35 + 2.6 * arrow) * mix(ao, 1.0, 0.5) * clamp(0.13 / max(dot(col, vec3(0.30, 0.55, 0.15)), 0.01), 1.0, 2.4); }
  vec3 c = col * li.dif * (1.0 - 0.72 * out0 * smoothstep(1.4, 4.2, vP.y)) + li.spec * 0.022 * ao; o = leave(c, vP);
}
"""
    // ------------------------------------------------------------------ le faisceau dans la poussière : un ruban tourné vers l'œil
    fun beamVs() = HEAD + "layout(location=0) in vec2 aQ; uniform mat4 uVP; uniform vec3 uEye; uniform vec4 uA; uniform vec4 uB; out vec2 vQ; out vec3 vP; void main() { float t = aQ.y * 0.5 + 0.5; vec3 c = mix(uA.xyz, uB.xyz, t); vec3 s = normalize(cross(uB.xyz - uA.xyz, uEye - c)); vQ = vec2(aQ.x, t); vP = c + s * aQ.x * mix(uA.w, uB.w, t); gl_Position = uVP * vec4(vP, 1.0); }"
    fun beamFs() = HEAD + "in vec2 vQ; in vec3 vP; uniform vec4 uCol; uniform sampler2DArray uTex; uniform float uTime; out vec4 o; void main() { float e = 1.0 - vQ.x * vQ.x; float d = texture(uTex, vec3(vP.xy * 0.16 + vec2(uTime * 0.02, -uTime * 0.012), 0.0)).r; float a = e * e * smoothstep(0.0, 0.05, vQ.y) * pow(1.0 - vQ.y, 1.7) * (0.45 + 1.1 * d) * uCol.a; o = vec4(uCol.rgb * a, 0.0); }"
}
