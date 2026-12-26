package com.goodbrainrot.app.ui.boat

// ===========================================================================
// « Turbo Glisse » (démo) — shaders (OpenGL ES 2.0).
//
// L'eau : maillage qui suit la caméra, déplacé par la houle de Gerstner (BoatWaves), normales de détail
// animées, réflexion du ciel par Fresnel, traînée de soleil, fond de sable visible en eau peu profonde
// avec caustiques, écume de rivage, et la « carte d'écume » (sillage, gerbes, anneaux) relue en espace monde.
// ===========================================================================
internal object BoatShaders {
    private const val PREC = "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n"

    /** Ciel procédural : dégradé, soleil et halo. Les nuages s'ajoutent à part (plein écran seulement). */
    private fun g(v: FloatArray) = BoatLook.glsl(v)
    private fun g(v: Float) = BoatLook.glsl(v)
    private fun sky(l: BoatLook) = """
const vec3 uSun = ${g(l.sun)};
vec3 gbrSky(vec3 d) {
  float h = max(d.y, 0.0);
  vec3 c = mix(${g(l.skyLow)}, ${g(l.skyHigh)}, 1.0 - exp(-h * 2.6));
  float s = max(dot(d, uSun), 0.0);
  c += ${g(l.glow)} * (pow(s, 6.0) * 0.16 + pow(s, 40.0) * 0.18 + smoothstep(0.9990, 0.9996, s) * 1.6);
  return c;
}
"""

    /**
     * Ombres portées et reflets des berges, lus dans une carte vue de dessus (voir BoatMaps.relief) : L = altitude sous
     * laquelle on est à l'ombre du soleil, A = hauteur du sol et des arbres. Mètres = valeur * 32 - 2.
     */
    private fun shade(l: BoatLook) = """
uniform sampler2D uRelief; uniform vec4 uGMap;
float gbrLit(vec3 w) {
  float s = texture2D(uRelief, (w.xz - uGMap.xy) * uGMap.z).r * 32.0 - 2.0;
  return 1.0 - smoothstep(-0.25, 0.55, s - w.y)${if (l.lava) " * step(w.z, uGMap.y + 1.0 / uGMap.z - 6.0)" else ""};
}
"""

    // ------------------------------------------------------------------ eau
    fun waterVs(l: BoatLook): String = """
uniform mat4 uVP; uniform vec2 uCamXZ; uniform vec2 uRight; uniform vec2 uFwd; uniform float uTime;
attribute vec2 aLocal;
varying vec3 vW; varying vec3 vN; varying float vDist;
${BoatWaves.glsl(l.swell)}
void main() {
  vec2 p = uCamXZ + uRight * aLocal.x + uFwd * aLocal.y;
  float dist = length(aLocal);
  float fade = 1.0 - smoothstep(150.0, 520.0, dist);
  vec3 n;
  vec3 d = gbrWave(p, fade, n);
  vW = vec3(p.x + d.x, d.y, p.y + d.z);
  vN = n; vDist = dist;
  gl_Position = uVP * vec4(vW, 1.0);
}
"""

    fun waterFs(l: BoatLook, rich: Boolean): String = PREC + (if (rich) "#define RICH\n" else "") + """
uniform sampler2D uDetail; uniform sampler2D uGround; uniform sampler2D uFoam;
uniform vec3 uCam; uniform float uTime;
uniform vec4 uFMap; uniform vec4 uBoat[${if (l.lava) 8 else 4}];
varying vec3 vW; varying vec3 vN; varying float vDist;
""" + sky(l) + shade(l) + """
void main() {
  vec2 p = vW.xz;
  vec4 d1 = texture2D(uDetail, p * 0.085 + uTime * vec2(0.020, 0.011));
  vec2 p2 = vec2(p.x * 0.80 - p.y * 0.60, p.x * 0.60 + p.y * 0.80);
  vec2 p3 = vec2(p.x * 0.92 + p.y * 0.39, -p.x * 0.39 + p.y * 0.92);
  vec4 d2 = texture2D(uDetail, p2 * 0.23 + uTime * vec2(-0.031, 0.027));
  vec4 d3 = texture2D(uDetail, p3 * 0.71 + uTime * vec2(0.050, -0.062));
  vec2 g2 = (d2.rg - 0.5) * 0.8; vec2 g3 = (d3.rg - 0.5) * 0.5;
  vec2 dn = (d1.rg - 0.5) * 1.1 + vec2(g2.x * 0.80 + g2.y * 0.60, -g2.x * 0.60 + g2.y * 0.80) + vec2(g3.x * 0.92 - g3.y * 0.39, g3.x * 0.39 + g3.y * 0.92);
  float nearK = 1.0 / (1.0 + vDist * 0.012);
  float ks = 0.22 + 0.42 * nearK;
  vec3 N = normalize(vec3(vN.x + dn.x * ks, vN.y, vN.z + dn.y * ks));
  vec3 V = normalize(uCam - vW);
  float nv = max(dot(N, V), 0.0);
  float fres = 0.025 + 0.975 * pow(1.0 - nv, 5.0);

  // fond : hauteur relue dans la carte, un peu décalée par la normale (réfraction)
  vec4 gm = texture2D(uGround, (p + N.xz * 0.9 - uGMap.xy) * uGMap.z);
  float hs = (gm.r - 0.5) * 4.0; float hd = -gm.b * 8.0;
  float h = mix(hd, hs, smoothstep(0.0, 0.08, gm.r));
  float depth = max(vW.y - h, 0.0);
  // trajet de la lumière dans l'eau : plus long quand on regarde de biais (l'eau paraît plus claire vue d'en haut)
  float path = depth * (0.70 + 0.30 / max(nv, 0.25));

  // couleur selon la profondeur : turquoise sur le sable, bleu franc dans le chenal, bleu profond au large
  float t = exp(-path * 0.21);
  vec3 body = mix(${g(l.deep)}, ${g(l.mid)}, smoothstep(0.03, 0.40, t));
  body = mix(body, ${g(l.shallow)}, smoothstep(0.40, 0.95, t));
  float lit = gbrLit(vec3(vW.x, max(vW.y, 0.0) + 0.1, vW.z));
  // caustiques : deux trames fines qui glissent l'une sur l'autre, on ne garde que leurs croisements
  float ca = min(d2.a, d3.a * 1.3 + 0.12); ca = ca * ca * 2.4;
  // le fond : sable clair, rochers sombres, roche nue au pied des rivages rocheux, massifs de corail sur les récifs et dans le lagon
  vec2 sq = p + N.xz * 0.9;
  float nr = texture2D(uDetail, sq * 0.041 + vec2(0.37, 0.11)).b;
  float nc = texture2D(uDetail, sq * 0.13 + vec2(0.71, 0.53)).b;
  vec3 sand = ${g(l.bottom)} * (0.92 + 0.16 * nc);
  float rock = smoothstep(0.63, 0.70, nr) * (1.0 - smoothstep(-0.6, -0.2, h));
  sand = mix(sand, vec3(0.42, 0.50, 0.46) * (0.75 + 0.5 * nc), rock * 0.85);
  sand = mix(sand, vec3(0.50, 0.55, 0.56) * (0.70 + 0.55 * nc), gm.g * 0.75);
  float coral = ${if (l.lava) "0.0 * " else ""}smoothstep(0.60 - 0.16 * gm.a, 0.66 - 0.14 * gm.a, nc) * smoothstep(0.15, 0.6, gm.a) * smoothstep(-3.4, -1.4, h);
  vec3 cc = mix(vec3(1.0, 0.40, 0.55), vec3(1.0, 0.66, 0.22), smoothstep(0.38, 0.55, nr));
  cc = mix(cc, vec3(0.66, 0.42, 1.0), smoothstep(0.58, 0.72, nr));
  sand = mix(sand, cc * (0.80 + 0.50 * smoothstep(0.60, 0.80, nc)), coral);
  sand *= 0.80 + 0.80 * ca * lit * exp(-depth * 0.42);
  float vis = exp(-path * 0.21);
  vec3 refr = mix(body, sand * vec3(0.58, 0.95, 0.92), min(vis * 1.05, 0.90));
  refr += ${g(l.shallow)} * 0.17 * smoothstep(-0.15, 0.55, vW.y) * lit;     // crêtes traversées par la lumière

  vec3 R = reflect(-V, N); R.y = abs(R.y) + 0.03; R = normalize(R);
  refr *= mix(vec3(0.50, 0.58, 0.72), vec3(1.0), lit);
  vec3 rs = gbrSky(R);
#ifdef RICH
  // la berge se reflète : deux pas le long du rayon renvoyé, comparés à la hauteur du terrain
  vec2 rd = R.xz / max(length(R.xz), 0.05); float slope = R.y / max(length(R.xz), 0.05);
  float h1 = texture2D(uRelief, (p + rd * 5.0 - uGMap.xy) * uGMap.z).a * 32.0 - 2.0;
  float h2 = texture2D(uRelief, (p + rd * 13.0 - uGMap.xy) * uGMap.z).a * 32.0 - 2.0;
  float bk = max(smoothstep(-0.6, 1.4, h1 - slope * 5.0), smoothstep(-1.0, 2.2, h2 - slope * 13.0));
  rs = mix(rs, ${g(l.bank)} * (0.62 + 0.5 * d2.b), bk * 0.86);${if (l.lava) "\n  float rl = texture2D(uGround, (p + rd * 6.0 - uGMap.xy) * uGMap.z).a; rs += vec3(1.15, 0.36, 0.06) * bk * smoothstep(0.55, 1.0, rl);      // la lave de la berge, dans l'eau" else ""}
#else
  float bk = 0.0;
#endif
  vec3 col = mix(refr, rs, fres);
  float sp = max(dot(R, uSun), 0.0) * lit * (1.0 - bk);
  col += ${g(l.sunCol)} * (pow(sp, 420.0) * 2.4 + pow(sp, 40.0) * 0.16);
  // paillettes : les facettes des vaguelettes qui renvoient le soleil scintillent
  float spark = smoothstep(0.70, 0.84, d3.b * 0.55 + d2.a * 0.30 + d1.b * 0.25);
  col += ${g(l.sunCol)} * spark * pow(sp, 26.0) * (0.24 + 0.70 * nearK);

  // ombres des bateaux, décalées à l'opposé du soleil
  for (int i = 0; i < 4; i++) { vec2 q = p - uBoat[i].xy + uSun.xz * 0.7; col *= 1.0 - 0.36 * uBoat[i].z * smoothstep(2.3, 0.6, length(q)); }
""" + (if (!l.lava) "" else """
  // la lave éclaire l'eau : une lueur sur les pentes tournées vers elle, hachée par les vaguelettes
  float lv = gm.a * gm.a * 0.55 + gm.a * 0.45; float fk = 0.88 + 0.12 * sin(uTime * 2.3 + p.x * 0.21) * sin(uTime * 1.7 + p.y * 0.17);
  col += vec3(1.0, 0.36, 0.08) * lv * fk * (0.16 + 1.15 * smoothstep(0.42, 0.74, d2.b * 0.55 + d3.b * 0.45) * (0.35 + 0.65 * fres * 2.0));
  // l'ombre des pierres du volcan, qui se resserre et fonce jusqu'à l'impact ; un liseré chaud la rend lisible sur l'eau sombre
  for (int i = 4; i < 8; i++) { float q = length(p - uBoat[i].xy); float a = uBoat[i].z; float r = uBoat[i].w;
    col *= 1.0 - 0.70 * a * smoothstep(r, r * 0.80, q); col += vec3(1.0, 0.40, 0.08) * a * (1.25 * smoothstep(0.42, 0.12, abs(q - r)) + 0.30 * exp(-abs(q - r) * 1.1)); }
""") + """

  // écume : carte (sillage, gerbes), rivage, moutons sur les crêtes
  vec2 fu = (p - uFMap.xy) * uFMap.z;
  float fm = texture2D(uFoam, fu).r * step(0.0, fu.x) * step(fu.x, 1.0) * step(0.0, fu.y) * step(fu.y, 1.0);
  float shore = smoothstep(0.42, 0.0, depth) * (0.50 + 0.50 * sin(depth * 14.0 - uTime * 1.7 + d1.b * 6.0));
  shore = max(shore * 0.85, smoothstep(0.07, 0.0, depth));
  float crest = smoothstep(0.42, 0.72, vW.y) * 0.5;
  float fo = clamp(fm * 1.05 + shore * 0.9 + crest, 0.0, 1.05);
  float pat = d2.b * 0.30 + d3.b * 0.54 + (1.0 - max(d3.a, d2.a * 0.7)) * 0.16;      // dentelle : l'écume suit une trame de cellules
  col = mix(col, ${g(l.shallow)} * 1.05 * (0.6 + 0.4 * lit), smoothstep(0.03, 0.55, fm) * 0.45);      // eau brassée, laiteuse
  float foam = smoothstep(0.0, 0.20, fo - pat * 1.22);
  vec3 fcol = mix(vec3(0.74, 0.90, 0.96), vec3(1.0), smoothstep(0.0, 0.5, fo - pat * 1.22)) * mix(${g(l.ambHigh)} * 1.12, vec3(0.97, 0.96, 0.93), lit) * (0.92 + 0.10 * max(dot(N, uSun), 0.0));
  col = mix(col, fcol, foam * 0.96);

  float fog = 1.0 - exp(-vDist * ${g(l.fogK)});
  col = mix(col, ${g(l.fog)}, fog);
  gl_FragColor = vec4(col, 1.0);
}
"""

    // ------------------------------------------------------------------ ciel (plein écran, dessiné au fond)
    const val SKY_VS = """
uniform vec3 uRightV; uniform vec3 uUpV; uniform vec3 uFwdV; uniform vec2 uTan; uniform vec2 uShift;
attribute vec2 aPos;
varying vec3 vDir;
void main() {
  vDir = uFwdV + uRightV * ((aPos.x - uShift.x) * uTan.x) + uUpV * ((aPos.y - uShift.y) * uTan.y);
  gl_Position = vec4(aPos, 1.0, 1.0);
}
"""

    fun skyFs(l: BoatLook): String = PREC + """
uniform sampler2D uDetail; uniform float uTime;
varying vec3 vDir;
""" + sky(l) + """
void main() {
  vec3 d = normalize(vDir);
  vec3 c = gbrSky(d);
  // nuages : deux couches de bruit projetées sur un plafond
  vec2 uv = d.xz / (max(d.y, 0.0) + 0.16);
  float n = texture2D(uDetail, uv * vec2(0.10, 0.15) + uTime * 0.0030).b * 0.62 + texture2D(uDetail, uv * vec2(0.31, 0.43) - uTime * 0.0021).b * 0.38;
  float cl = smoothstep(0.54, 0.74, n) * smoothstep(0.02, 0.16, d.y);
  float lit = smoothstep(0.52, 0.86, n);
  c = mix(c, mix(${g(l.cloud)}, ${g(l.cloudShade)}, lit * 0.62), cl * 0.86);
  gl_FragColor = vec4(c, 1.0);
}
"""

    // ------------------------------------------------------------------ objets éclairés (bateau, îles, décor)
    fun litVs(l: BoatLook): String = """
uniform mat4 uVP; uniform mat4 uModel; uniform float uTime;
attribute vec3 aPos; attribute vec4 aNrm; attribute vec3 aCol; attribute vec2 aAnc;      // aNrm.w : comportement / 127
varying vec3 vCol; varying vec3 vNrm; varying vec3 vW; varying float vFall;
${BoatWaves.glsl(l.swell)}
void main() {
  vec4 w = uModel * vec4(aPos, 1.0);
  vNrm = (uModel * vec4(aNrm.xyz, 0.0)).xyz;
  float kind = aNrm.w * 127.0;
  vFall = kind > 4.5 ? 3.0 : (kind > 3.5 ? 2.0 : (kind > 2.5 ? 1.0 : 0.0));${if (l.lava) " if (kind > 5.5) vFall = kind > 8.5 ? 7.0 : (kind > 7.5 ? 6.0 : 4.0);" else ""}          // 3 : eau qui tombe (cascade), 4 : roche en couches, 5 : glace et neige
  if (kind > 0.5 && kind < 1.5) {
    vec3 n; vec3 d = gbrWave(aAnc, 1.0, n);
    w.y += d.y; w.xz += d.xz * 0.6;
  }""" + (if (!l.lava) "" else """ else if (kind > 6.5 && kind < 7.5) {
    // panache : chaque boule part du cratère, gonfle, dérive au vent, s'efface en haut
    float t = fract(aAnc.x + uTime * 0.021); vec3 c = vec3(${g(BoatLava.VX)}, ${g(BoatLava.cone(BoatLava.CR * 1.05f, 0f))}, ${g(BoatLava.VZ)}); vec3 o = w.xyz - c;
    float k = (0.45 + 2.0 * t) * smoothstep(0.0, 0.10, t) * (1.0 - smoothstep(0.72, 1.0, t));
    w.xyz = c + o * k + vec3(-70.0 * t * t + 3.0 * sin(aAnc.y + t * 5.0), 52.0 * t - 3.0, -20.0 * t * t + 3.0 * cos(aAnc.y * 1.7 + t * 4.0)); vFall = 5.0 + t * 0.4;
  }""") + """ else if (kind > 1.5 && kind < 2.5) {
    float k = max(aPos.y, 0.0) * 0.016;
    w.x += sin(uTime * 1.4 + aAnc.x * 0.37) * k; w.z += cos(uTime * 1.1 + aAnc.y * 0.41) * k;
  }
  vW = w.xyz; vCol = aCol;
  gl_Position = uVP * w;
}
"""

    /**
     * Matières mates : grain, une lumière chaude qui porte ombre, une lumière de ciel fraîche dans les creux. [uMat].x : part
     * de satiné (bateaux), .y : pied mouillé près de l'eau.
     */
    fun litFs(l: BoatLook): String = PREC + """
uniform vec3 uCam; uniform vec2 uMat; uniform vec3 uGlow; uniform sampler2D uDetail; uniform float uTime;
${if (l.lava) "uniform float uBurst;\n" else ""}varying vec3 vCol; varying vec3 vNrm; varying vec3 vW; varying float vFall;
const vec3 uSun = ${g(l.sun)};
""" + shade(l) + """
void main() {
  vec3 n = normalize(vNrm);
  vec3 toCam = uCam - vW;
  float dist = length(toCam);
  vec3 V = toCam / dist;
  if (dot(n, V) < 0.0) n = -n;
  vec2 gu = abs(n.y) > 0.6 ? vW.xz : vec2(vW.x + vW.z, vW.y * 1.6);
  float gr = texture2D(uDetail, gu * 0.17).b * 0.6 + texture2D(uDetail, gu * 0.83).b * 0.4;
  vec3 al = vCol * (0.80 + 0.40 * mix(gr, 0.5, uMat.x));
  float alpha = 0.0; vec3 em = vec3(0.0);
""" + (if (!l.lava) "" else """
  if (vFall > 6.5) {                                       // pierre du volcan : croûte noire, le feu dans les creux
    float hot = smoothstep(0.34, 0.80, vCol.r); al = mix(vec3(0.13, 0.10, 0.10), vec3(0.45, 0.13, 0.05), hot); em = mix(vec3(0.42, 0.09, 0.02), vec3(1.10, 0.33, 0.045), hot) * (0.62 + 0.55 * max(dot(n, V), 0.0));
  } else if (vFall > 5.5) {                                // sable noir et lave cordée refroidie, fendue de rouge
    vec2 g = vW.xz; float big = texture2D(uDetail, g * 0.0170).b; float wp = texture2D(uDetail, g * 0.047 + 0.37).b;
    float near = 1.0 / (1.0 + dist * dist * 0.0006);
    float rope = smoothstep(0.45, 0.53, big + (gr - 0.5) * 0.12) * smoothstep(0.25, 0.8, vW.y);
    float f = sin((g.x * 0.8 + g.y * 0.6) * 1.5 + wp * 30.0 + gr * 3.0); f = 1.0 - f * f;
    al = vCol * mix(0.62 + 0.62 * gr, 0.74 + (0.16 + 0.34 * near) * f, rope) * mix(vec3(1.0), vec3(1.06, 1.02, 1.10), rope);
    float c1 = texture2D(uDetail, g * 0.075 + wp * 0.45).b; float cr = smoothstep(0.045 + 0.02 / near * 0.3, 0.0, abs(c1 - 0.5)) * rope * smoothstep(0.50, 0.60, texture2D(uDetail, g * 0.011 + 0.6).b + 0.05);
    em = vec3(1.05, 0.30, 0.045) * cr * (0.75 + 0.25 * sin(uTime * 0.9 + big * 40.0)); al *= 1.0 - 0.5 * cr;
  } else if (vFall > 4.5) {                                       // fumée : grise et mate, chaude au-dessus du cratère
    al = mix(vCol * vec3(1.05, 0.92, 0.88), vec3(0.62, 0.55, 0.58), smoothstep(5.0, 5.4, vFall)) * (0.86 + 0.28 * gr); em = vec3(0.80, 0.215, 0.035) * smoothstep(5.05 + 0.13 * (1.0 + uBurst), 5.0, vFall) * clamp(0.62 - 0.70 * n.y, 0.0, 1.0) * (0.75 + 0.65 * uBurst);
  } else if (vFall > 3.5) {                                // lave : une croûte sombre qui se fend, le cœur orange dessous
    // des plaques de croûte dérivent sur le courant : vives sur leurs bords, sombres au milieu
    vec2 uv = mix(vW.xz * 0.040 + vec2(uTime * 0.0050, -uTime * 0.0038), vec2((vW.x + vW.z) * 0.085, vW.y * 0.030 + uTime * 0.055), vCol.g);
    vec4 a0 = texture2D(uDetail, uv * 0.55 + 0.21); vec2 wv = (a0.rg - 0.5) * 0.22;
    float pl = texture2D(uDetail, uv + wv).b * 0.72 + texture2D(uDetail, uv * 3.1 - wv + vec2(uTime * 0.003, 0.4)).b * 0.28;
    float th = 0.36 + 0.31 * vCol.r + (a0.b - 0.5) * 0.45 + 0.06 * vCol.g;       // plus la coulée est chaude, moins il reste de croûte
    float gap = pl - th;                                   // > 0 : une plaque ; < 0 : le courant
    float crust = smoothstep(-0.004, 0.022, gap); float rim = exp(-abs(gap) * 38.0);
    float fine = texture2D(uDetail, uv * 7.0 + wv).b;
    al = mix(vec3(0.36, 0.09, 0.04), vec3(0.135, 0.112, 0.125) * (0.55 + 0.95 * fine), crust);
    vec3 run = mix(vec3(0.60, 0.085, 0.010), vec3(1.02, 0.300, 0.036), smoothstep(0.36, 0.62, fine * 0.75 + a0.b * 0.25));
    em = (run + vec3(0.62, 0.44, 0.12) * rim) * (1.0 - crust) + vec3(0.70, 0.13, 0.015) * crust * rim * rim;
  } else
""") + """  if (vFall > 2.5) {                                       // glace : veines de tassement bleutées, neige sur ce qui regarde le ciel
    float yy = vW.y + (gr - 0.5) * 0.7;
    float bd = texture2D(uDetail, vec2(0.13 + gu.x * 0.003, yy * 0.075)).b * 0.6 + texture2D(uDetail, vec2(gu.x * 0.045, yy * 0.012)).b * 0.4;
    al *= mix(vec3(0.70, 0.86, 0.97), vec3(1.10, 1.07, 1.03), smoothstep(0.36, 0.62, bd));
    al = mix(al, vec3(0.94, 0.96, 1.0) * (0.92 + 0.12 * gr), smoothstep(0.50, 0.78, n.y + (gr - 0.5) * 0.5) * step(0.3, vW.y));
  } else if (vFall > 1.5) {                                       // couches de pierre : lits clairs et sombres, joints fins
    float yy = vW.y + (gr - 0.5) * 0.9;
    float bd = texture2D(uDetail, vec2(0.31 + gu.x * 0.0021, yy * 0.052)).b * 0.55 + texture2D(uDetail, vec2(0.77 + gu.x * 0.004, yy * 0.17)).b * 0.45;
    al *= 0.66 + 0.62 * smoothstep(0.36, 0.62, bd);
  } else if (vFall > 0.5) {                                       // cascade : des filets blancs qui descendent
    float f = texture2D(uDetail, vec2(gu.x * 0.23, vW.y * 0.045 + uTime * 0.55)).b * 0.6 + texture2D(uDetail, vec2(gu.x * 0.61, vW.y * 0.09 + uTime * 0.95)).b * 0.4;
    al = mix(vCol * 0.90, vec3(1.0), smoothstep(0.34, 0.62, f)) * 1.15;
  }
  float nl = dot(n, uSun);
  float lit = gbrLit(vW + n * 0.7 + vec3(0.0, 0.3, 0.0));
  if (vFall > 0.5 && vFall < 1.5) { nl = 0.75; lit = 0.55 + 0.45 * lit; }
  float d = clamp(nl * 0.85 + 0.15, 0.0, 1.0) * lit;
  vec3 amb = mix(${g(l.ambLow)}, ${g(l.ambHigh)}, 0.5 + 0.5 * n.y);
  vec3 c = al * (amb + ${g(l.sunCol)} * d * 0.92);
  c += al * ${g(l.sunCol)} * pow(1.0 - max(dot(n, V), 0.0), 3.0) * lit * 0.16;        // liseré doux
  vec3 H = normalize(uSun + V);
  c += ${g(l.sunCol)} * pow(max(dot(n, H), 0.0), 26.0) * uMat.x * 0.34 * lit;
  c *= 1.0 - 0.30 * uMat.y * smoothstep(0.40, 0.02, vW.y);       // pied mouillé près de l'eau
  c += uGlow * (0.6 + 0.4 * vCol) + em;
  c = 1.0 - exp(-c * 1.62);                                   // les hautes lumières s'adoucissent au lieu de brûler
  float fog = 1.0 - exp(-dist * ${g(l.fogK)});
  // alpha 0 : rien ne transparaît sous l'eau ici (l'eau ne laisse voir que la vie marine, alpha > 0)
  gl_FragColor = vec4(mix(c, ${g(l.fog)}, fog), 0.0);
}
"""

    // ------------------------------------------------------------------ la vie sous l'eau
    /** Fait nager le petit peuple sur ses cercles (paramètres dans les sommets) ; les baleines suivent [uWhale]. */
    const val SEA_VS = """
uniform mat4 uVP; uniform mat4 uWhale; uniform float uTime;
attribute vec3 aPos; attribute vec3 aNrm; attribute vec3 aCol; attribute vec4 aOrb; attribute vec4 aMov;
varying vec3 vCol; varying vec3 vNrm; varying vec3 vW; varying float vKind;
void main() {
  vec3 p = aPos; vec3 n = aNrm; vec3 w;
  float ph = aOrb.w;
  if (aMov.w > 2.5) {
    p.y += sin(uTime * 1.3) * 0.9 * aMov.z;                                    // la queue bat lentement
    w = (uWhale * vec4(p, 1.0)).xyz; n = (uWhale * vec4(n, 0.0)).xyz;
  } else {
    float ang = ph + aMov.x * uTime;
    float r = aOrb.z * (1.0 + 0.12 * sin(uTime * 0.6 + ph * 5.0));            // le banc respire
    vec2 c = aOrb.xy + r * vec2(cos(ang), sin(ang));
    vec2 f = vec2(-sin(ang), cos(ang)) * sign(aMov.x);
    if (aMov.w < 0.5) p.x += sin(uTime * 9.0 + ph * 13.0 + p.z * 6.0) * 0.07 * aMov.z;        // queue du poisson
    else if (aMov.w < 1.5) p.y += sin(uTime * 2.4 + ph * 7.0) * 0.28 * aMov.z * abs(p.x);     // nageoires de la tortue
    else p.y += sin(uTime * 1.8 + ph * 7.0 - p.z * 0.7) * 0.45 * aMov.z * aMov.z;            // ailes de la raie
    float bob = sin(uTime * 0.8 + ph * 3.0) * 0.12;
    w = vec3(c.x + f.y * p.x + f.x * p.z, aMov.y + p.y + bob, c.y - f.x * p.x + f.y * p.z);
    n = vec3(f.y * n.x + f.x * n.z, n.y, -f.x * n.x + f.y * n.z);
  }
  // la surface ondule : ce qu'on voit dessous tremble un peu (réfraction bon marché)
  w.xz += 0.07 * vec2(sin(uTime * 1.9 + w.z * 0.8), cos(uTime * 1.7 + w.x * 0.8)) * clamp(-w.y, 0.0, 1.5);
  vW = w; vNrm = n; vCol = aCol; vKind = aMov.w;
  gl_Position = uVP * vec4(w, 1.0);
}
"""

    /**
     * [uUnder] = 1 : dessinée AVANT l'eau ; couleur déjà teintée par l'eau (profondeur, caustiques) et, en alpha, la part
     * qui transparaîtra à travers la surface (moins au loin et aux angles rasants, où la surface reflète le ciel).
     * L'eau se mélange ensuite par-dessus selon cet alpha. [uUnder] = 0 : ce qui dépasse de l'eau (baleines), opaque.
     */
    fun seaFs(l: BoatLook): String = PREC + """
const vec3 uSun = ${g(l.sun)}; uniform vec3 uCam; uniform float uUnder; uniform float uTime; uniform sampler2D uDetail;
varying vec3 vCol; varying vec3 vNrm; varying vec3 vW; varying float vKind;
void main() {
  vec3 n = normalize(vNrm);
  vec3 toCam = uCam - vW; float dist = length(toCam); vec3 V = toCam / dist;
  if (dot(n, V) < 0.0) n = -n;
  float d = 0.5 + 0.5 * dot(n, uSun);
  vec3 c = vCol * (vec3(0.62, 0.74, 0.78) + vec3(1.0, 0.95, 0.84) * d * 0.62);
  vec3 H = normalize(uSun + V);
  c += vec3(1.0) * pow(max(dot(n, H), 0.0), 30.0) * 0.25;
  if (uUnder > 0.5) {
    float depth = max(-vW.y, 0.0);
    float ca = texture2D(uDetail, vW.xz * 0.23 + uTime * vec2(-0.031, 0.027)).a;
    c *= 0.88 + 0.9 * ca * ca * smoothstep(-0.4, 0.7, n.y);
    float vy = max(V.y, 0.10);
    float t = exp(-(depth / vy) * 0.05 - depth * 0.03);
    t *= 1.0 - 0.75 * pow(1.0 - vy, 5.0);                                     // aux angles rasants, la surface reflète
    t *= exp(-max(dist - 18.0, 0.0) * (vKind > 2.5 ? 0.0035 : 0.007));
    c = mix(vec3(dot(c, vec3(0.333))), c, 1.35);                               // couleurs franches (lisibles sous l'eau)
    vec3 tint = mix(${g(l.deep)}, ${g(l.mid)}, exp(-depth * 0.35)) * 1.1;
    c = mix(tint, c * vec3(0.95, 1.08, 1.08), 0.45 + 0.55 * exp(-depth * 0.22));
    gl_FragColor = vec4(c, clamp(t, 0.0, 0.86));
  } else {
    if (vW.y < -0.25) discard;
    float fog = 1.0 - exp(-dist * ${g(l.fogK)});
    gl_FragColor = vec4(mix(c, ${g(l.fog)}, fog), 1.0);
  }
}
"""

    // ------------------------------------------------------------------ bulle turbo (transparente, irisée)
    const val BUBBLE_VS = """
uniform mat4 uVP; uniform vec4 uBub;
attribute vec3 aPos;
varying vec3 vN; varying vec3 vW;
void main() {
  vN = aPos;
  vW = uBub.xyz + aPos * uBub.w;
  gl_Position = uVP * vec4(vW, 1.0);
}
"""

    /** Film de savon : presque invisible de face, irisé et lumineux sur le pourtour, reflet du soleil. Alpha pré-multiplié. */
    val BUBBLE_FS = PREC + """
uniform vec3 uCam; uniform vec3 uSun; uniform float uTime; uniform float uFade;
varying vec3 vN; varying vec3 vW;
void main() {
  vec3 n = normalize(vN);
  vec3 V = normalize(uCam - vW);
  float nv = dot(n, V);
  if (nv < 0.0) discard;                       // (face arrière : une seule épaisseur de film)
  float f = pow(1.0 - nv, 2.2);
  float ph = f * 1.6 + n.y * 0.35 + uTime * 0.18;
  vec3 irid = 0.5 + 0.5 * cos(6.2832 * (ph + vec3(0.0, 0.33, 0.67)));
  vec3 col = mix(vec3(1.0), irid, 0.75) * (0.10 + 1.05 * f);
  float a = 0.08 + 0.72 * f;
  vec3 H = normalize(uSun + V);
  float sp = pow(max(dot(n, H), 0.0), 60.0);
  col += vec3(1.0) * sp * 1.4; a += sp * 0.8;
  col += vec3(1.0, 0.92, 0.45) * 0.10;         // lueur dorée de l'éclair, à l'intérieur
  a = clamp(a, 0.0, 1.0) * uFade;
  gl_FragColor = vec4(col * uFade, a);
}
"""

    // ------------------------------------------------------------------ gouttes (points)
    const val PART_VS = """
uniform mat4 uVP; uniform float uPx;
attribute vec3 aPos; attribute float aSize; attribute vec4 aCol; attribute vec2 aKs;
varying vec4 vCol; varying vec2 vKs;
void main() {
  gl_Position = uVP * vec4(aPos, 1.0);
  gl_PointSize = clamp(aSize * uPx / max(gl_Position.w, 0.1), 1.0, 128.0);
  vCol = aCol; vKs = aKs;
}
"""

    /** Gouttes (0), papiers de la fête (0,25), étincelles lumineuses des paliers (1, additives) et bouffées d'embruns aux bords déchiquetés (2). */
    val PART_FS = PREC + """
uniform sampler2D uDetail;
varying vec4 vCol; varying vec2 vKs;
void main() {
  vec2 q = gl_PointCoord * 2.0 - 1.0;
  float r2 = dot(q, q);
  if (r2 > 1.0) discard;
  float op = vCol.a;
  if (vKs.x > 0.1 && vKs.x < 0.5) {
    // papier de fête : un petit rectangle qui tourne et se retourne
    float c = cos(vKs.y), s = sin(vKs.y); vec2 e = abs(vec2(c * q.x + s * q.y, c * q.y - s * q.x));
    float a = smoothstep(0.86, 0.74, e.x) * smoothstep(0.52, 0.40, e.y / max(abs(sin(vKs.y * 1.7)), 0.18)) * op;
    gl_FragColor = vec4(vCol.rgb * (0.82 + 0.18 * abs(sin(vKs.y * 1.7))) * a, a);
  } else if (vKs.x < 0.5) {
    float a = smoothstep(1.0, 0.30, r2) * op;
    gl_FragColor = vec4(vCol.rgb * a, a * 0.95);
  } else if (vKs.x < 1.5) {
    float g = (exp(-r2 * 7.0) * 1.5 + exp(-r2 * 1.8) * 0.40) * op * (1.0 - r2);
    vec3 c = mix(vCol.rgb, vec3(1.0), exp(-r2 * 9.0) * 0.7);
    if (vKs.x > 1.3) { float n = texture2D(uDetail, gl_PointCoord * 0.21 + vec2(vKs.y, vKs.y * 7.31)).b; g = exp(-r2 * 2.4) * (1.0 - r2) * smoothstep(0.22, 0.72, n + 0.18 * (1.0 - r2)) * op; c = mix(vCol.rgb, vec3(1.0, 0.66, 0.20), exp(-r2 * 5.0) * 0.55 * op); }      // flamme : déchirée, opaque, sans cœur blanc
    gl_FragColor = vec4(c * g, vKs.x > 1.3 ? g * 0.85 : 0.0);
  } else {
    float fall = vKs.x > 2.5 ? (1.0 - r2) * (1.0 - 0.35 * r2) : (1.0 - r2) * (1.0 - r2);
    float n = texture2D(uDetail, gl_PointCoord * 0.23 + vec2(vKs.y, vKs.y * 7.31)).b;
    float a = fall * smoothstep(0.28, 0.70, n * 0.75 + fall * 0.55) * op * (vKs.x > 3.2 ? 1.25 : 1.0);
    vec3 c = mix(vCol.rgb, vec3(1.0), vKs.x > 3.2 ? 0.0 : 0.35) * (1.0 - 0.14 * gl_PointCoord.y);
    gl_FragColor = vec4(c * a, a);
  }
}
"""

    // ------------------------------------------------------------------ carte d'écume
    const val QUAD_VS = """
attribute vec2 aPos;
varying vec2 vUv;
void main() { vUv = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }
"""

    /** Recopie la carte précédente décalée (elle suit le bateau), l'étale un peu et la fait s'éteindre. */
    val FOAM_FADE_FS = PREC + """
uniform sampler2D uTex; uniform vec2 uShift; uniform vec3 uPar; uniform float uTexel;
varying vec2 vUv;
void main() {
  vec2 uv = vUv + uShift;
  float c = texture2D(uTex, uv).r;
  float a = texture2D(uTex, uv + vec2(uTexel, 0.0)).r + texture2D(uTex, uv - vec2(uTexel, 0.0)).r
          + texture2D(uTex, uv + vec2(0.0, uTexel)).r + texture2D(uTex, uv - vec2(0.0, uTexel)).r;
  float m = mix(c, a * 0.25, uPar.z);
  float v = max(m - uPar.x * (m * m * 1.5 + m * 0.10 + 0.012), 0.0);
  v *= step(0.012, uv.x) * step(uv.x, 0.988) * step(0.012, uv.y) * step(uv.y, 0.988);
  gl_FragColor = vec4(v, v, v, 1.0);
}
"""

    const val STAMP_VS = """
attribute vec2 aPos; attribute vec2 aUv; attribute vec2 aPar;
varying vec2 vUv; varying vec2 vPar;
void main() { vUv = aUv; vPar = aPar; gl_Position = vec4(aPos, 0.0, 1.0); }
"""

    val STAMP_FS = PREC + """
varying vec2 vUv; varying vec2 vPar;
void main() {
  float r = length(vUv);
  float disc = smoothstep(1.0, 0.25, r);
  float ring = smoothstep(0.26, 0.0, abs(r - 0.72));
  float a = mix(disc, ring, vPar.y) * vPar.x;
  gl_FragColor = vec4(a, a, a, a);
}
"""

    // ------------------------------------------------------------------ recopie à l'écran + filets de vitesse du turbo
    val BLIT_FS = PREC + """
uniform sampler2D uTex; uniform sampler2D uDetail; uniform vec4 uFx; uniform vec3 uTint; uniform float uAspect; uniform vec2 uCenter;
varying vec2 vUv;
void main() {
  vec3 c = texture2D(uTex, vUv).rgb;
  vec2 q = vUv - uCenter;
  q.x *= uAspect;
  float r = length(q);
  if (uFx.x > 0.003) {
    float ang = atan(q.y, q.x);
    float n = texture2D(uDetail, vec2(ang * 0.4775, r * 0.22 - uFx.y * 1.6)).b;
    float streak = smoothstep(0.60, 0.86, n) * smoothstep(0.22, 0.62, r) * uFx.x;
    c += mix(vec3(1.0), uTint, 0.45) * streak * 0.55;
    c = mix(c, c * (0.85 + 0.15 * uTint), uFx.x * smoothstep(0.3, 0.8, r) * 0.6);
  }
  c += uTint * uFx.z * (0.10 + 0.25 * smoothstep(0.2, 0.75, r));     // éclair de passage de palier
  c *= 1.0 - 0.16 * smoothstep(0.45, 0.95, r);                      // vignette douce
  gl_FragColor = vec4(c, 1.0);
}
"""
}
