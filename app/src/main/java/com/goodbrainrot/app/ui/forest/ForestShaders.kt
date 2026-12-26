package com.goodbrainrot.app.ui.forest

import com.goodbrainrot.app.ui.toy.ToyShaders

// ===========================================================================
// La forêt de l'arène, en OpenGL ES 3 : matières naturelles (bois, pierre, mousse, feuille, tissu), pelage en couches, sol de
// terre battue. Un soleil bas et chaud passe entre les arbres ; le ciel, frais, remplit les ombres.
// ===========================================================================
internal object ForestShaders {
    private const val HEAD = ToyShaders.HEAD
    const val BONES = 32

    /** Bruits, relief sans texture de normales, taches de soleil, et l'éclairage commun à tout ce qui vit ici. */
    private const val MATTER = """
uniform sampler2D uNoise;      // R nuages, G grain, B fibres le long de v, A cellules
uniform vec4 uBack;            // d'où vient le contre-jour ; w : force des taches de soleil
vec4 tri3(vec3 p, vec3 n) { vec3 w = n * n; w *= w; w /= w.x + w.y + w.z; return texture(uNoise, p.zy, 1.0) * w.x + texture(uNoise, p.xz, 1.0) * w.y + texture(uNoise, p.xy, 1.0) * w.z; }
vec3 bump(vec3 n, float h, float k) {
    vec3 a = dFdx(vWp); vec3 b = dFdy(vWp); vec3 r = cross(b, n); vec3 s = cross(n, a); float det = dot(a, r);
    vec3 g = k * sign(det) * (dFdx(h) * r + dFdy(h) * s); float w = abs(det); g *= min(1.0, 0.75 * w / max(length(g), 1e-12)); return normalize(w * n - g);   // pente bornée : pas de pointillés sur les petits objets
}
float dapple(vec3 p) {
    vec2 q = p.xz - uKeyDir.xz / uKeyDir.y * p.y; float r = length((q - vec2(0.0, -0.75)) * vec2(0.84, 1.05));
    float t = texture(uNoise, q * 0.105 + vec2(0.31, 0.12)).r * 0.75 + texture(uNoise, q * 0.31).r * 0.25;
    return mix(1.0, smoothstep(0.50, 0.62, t + 0.27 * smoothstep(3.0, 1.0, r)) * (0.55 + 0.45 * smoothstep(3.6, 2.0, r)), uBack.w);
}
/** [edge] : part du liseré de contre-jour ; presque nulle au sol, qu'on voit toujours rasant. */
vec3 sunlit(vec3 base, vec3 n, vec3 wp, float ao, float gloss, float trans, float sh, float edge) {
    vec3 v = normalize(uEye - wp); float nl = dot(n, uKeyDir); float nv = max(dot(n, v), 0.0);
    vec3 c = base * uKeyCol * max((nl + 0.18) / 1.18, 0.0) * sh * (0.6 + 0.4 * ao);
    c += base * mix(uGround, uSky, n.y * 0.5 + 0.5) * ao;
    // feuille, pétale : le soleil la traverse, plus jaune
    c += base * vec3(1.05, 1.10, 0.50) * uKeyCol * trans * max(0.25 - nl, 0.0) * 0.45 * sh;
    vec3 h = normalize(uKeyDir + v); float p = mix(6.0, 90.0, gloss);
    c += uKeyCol * pow(max(dot(n, h), 0.0), p) * gloss * gloss * 0.55 * sh * step(0.0, nl);
    c += uSky * gloss * 0.35 * pow(1.0 - nv, 4.0) * ao;
    c += uRim * pow(1.0 - nv, 3.0) * max(dot(n, uBack.xyz) + 0.25, 0.0) * mix(base, vec3(1.0), 0.25) * ao * edge;
    for (int i = 0; i < 4; i++) {
        if (uSpotCol[i].r + uSpotCol[i].g + uSpotCol[i].b <= 0.0) continue;
        vec3 d = uSpotPos[i].xyz - wp; d /= length(d);
        c += base * uSpotCol[i] * smoothstep(uSpotDir[i].w, mix(uSpotDir[i].w, 1.0, 0.55), dot(-d, uSpotDir[i].xyz)) * max((dot(n, d) + 0.25) / 1.25, 0.0) * (0.5 + 0.5 * ao);
    }
    return c;
}
/** La même lumière pour la terre et la mousse, qui n'ont ni reflet ni transparence : le sol couvre la moitié de l'image. */
vec3 sunlitGround(vec3 base, vec3 n, vec3 wp, float ao, float sh) {
    vec3 c = base * (uKeyCol * max((dot(n, uKeyDir) + 0.18) / 1.18, 0.0) * sh * (0.6 + 0.4 * ao) + mix(uGround, uSky, n.y * 0.5 + 0.5) * ao);
    float e = 1.0 - max(dot(n, normalize(uEye - wp)), 0.0); c += uRim * e * e * e * max(dot(n, uBack.xyz) + 0.25, 0.0) * mix(base, vec3(1.0), 0.25) * ao * 0.12;
    for (int i = 0; i < 4; i++) {
        if (uSpotCol[i].r + uSpotCol[i].g + uSpotCol[i].b <= 0.0) continue;
        vec3 d = uSpotPos[i].xyz - wp; d /= length(d);
        c += base * uSpotCol[i] * smoothstep(uSpotDir[i].w, mix(uSpotDir[i].w, 1.0, 0.55), dot(-d, uSpotDir[i].xyz)) * max((dot(n, d) + 0.25) / 1.25, 0.0) * (0.5 + 0.5 * ao);
    }
    return c;
}
/** L'ombre au sol en quatre lectures, chacune déjà adoucie par la carte graphique. */
float shadowSoft(vec3 s) {
    if (s.x < 0.0 || s.x > 1.0 || s.y < 0.0 || s.y > 1.0 || s.z > 1.0) return 1.0;
    float z = s.z - 0.0012; vec2 a = vec2(1.55, 0.60) * uShadowPx; vec2 b = vec2(-a.y, a.x);
    return (texture(uShadow, vec3(s.xy + a, z)) + texture(uShadow, vec3(s.xy - a, z)) + texture(uShadow, vec3(s.xy + b, z)) + texture(uShadow, vec3(s.xy - b, z))) * 0.25;
}
/** Matière [m] : 0 lisse, 1 bois, 2 pierre moussue, 3 feuille, 4 tissu, 5 écorce, 6 mousse, 7 cuir de dino. Couleur, normale et occlusion en ressortent. */
void matter(int m, vec3 o, vec3 on, inout vec3 b, inout vec3 n, inout float ao, inout float trans) {
    float fine = smoothstep(0.0040, 0.0012, length(fwidth(vWp)));      // le grain fin n'a de relief que vu de très près
    if (m == 1) { vec4 t = tri3(o * vec3(2.6, 0.55, 2.6), on); float f = t.b * 0.7 + t.g * 0.3; b *= 0.62 + 0.70 * f; n = bump(n, f, 0.010 * fine); }
    else if (m == 2) {
        vec4 t = tri3(o * 0.9, on); vec4 u = tri3(o * 3.1, on); float f = t.r * 0.6 + u.g * 0.4; b *= 0.60 + 0.80 * f; b = mix(b, b * vec3(1.18, 1.05, 0.86), smoothstep(0.45, 0.7, t.g));
        n = bump(n, f, 0.018); float mo = smoothstep(0.50, 0.68, t.r + 0.30 * n.y - 0.12 + 0.25 * (u.r - 0.5)) * smoothstep(0.25, 0.75, on.y);
        b = mix(b, vec3(0.050, 0.085, 0.018) * (0.45 + 0.9 * u.g), mo * 0.80);
    }
    else if (m == 3) { vec4 t = tri3(o * 2.3, on); b *= 0.80 + 0.40 * t.r; trans = 1.0; }
    else if (m == 4) { vec4 t = tri3(o * 5.0, on); b *= 0.86 + 0.28 * t.g; trans = 0.25; }
    else if (m == 5) {
        vec4 t = tri3(o * vec3(0.62, 0.17, 0.62), on); vec4 u = tri3(o * vec3(1.9, 0.5, 1.9), on); float fp = smoothstep(0.022, 0.005, length(fwidth(vWp))); float f = mix(0.52, t.b * 0.65 + u.b * 0.35, 0.35 + 0.65 * fp); b *= 0.30 + 1.15 * f * f + 0.25 * u.g; n = bump(n, mix(t.b * 0.65, f, fine), 0.075 * fp); ao *= 0.55 + 0.45 * smoothstep(0.25, 0.55, f);
        float mo = smoothstep(0.50, 0.66, t.r + 0.10 * n.z) * smoothstep(3.0, 0.2, vWp.y); b = mix(b, vec3(0.075, 0.115, 0.022) * (0.5 + u.g), mo * 0.8);
    }
    else if (m == 6) { vec4 t = tri3(o * 1.3, on); vec4 u = tri3(o * 4.7, on); float f = u.g * 0.7 + u.r * 0.3; b *= 0.40 + 0.80 * f + 0.45 * t.r; n = bump(n, mix(t.r * 0.8, f, fine), 0.030); trans = 0.30; }
    else if (m == 7) { vec4 t = tri3(o * 3.3, on); b *= 0.84 + 0.24 * smoothstep(0.02, 0.45, t.a) * (0.7 + 0.6 * t.r); n = bump(n, smoothstep(0.0, 0.35, t.a), 0.006); }
}
"""

    /** Objets du décor et accessoires. uv.x : matière + brillance (partie décimale), uv.y : lueur. Genre 6 : le sol. Genre 7 : couleur telle quelle. */
    const val WILD_FS = HEAD + ToyShaders.LIGHT + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec4 vCol; in vec3 vSh; in vec3 vObj;
uniform vec4 uTint; uniform vec4 uMat; uniform float uKind;
out vec4 frag;
""" + MATTER + """
void main() {
    if (uKind > 6.5) { frag = vec4(vCol.rgb * uTint.rgb, 0.0); return; }
    vec3 n = normalize(vN); vec3 base = vCol.rgb * uTint.rgb; base *= base; float ao = vCol.a; float trans = 0.0;
    int m = int(vUV.x); float gloss = clamp(fract(vUV.x) * uMat.x, 0.0, 1.0); float sh; vec3 ob = vObj;
    if (uKind > 0.5 && uKind < 1.5) {
        // l'eau d'un étang, posée sur la scène renversée : on y voit d'autant plus le reflet qu'elle est rasante ; uMat.x : l'heure, uTint.r : le jour
        vec2 p = vWp.xz; vec4 a = texture(uNoise, p * vec2(0.22, 0.50) + vec2(uMat.x * 0.010, uMat.x * 0.016)); vec4 d = texture(uNoise, p * vec2(0.55, 1.5) - vec2(uMat.x * 0.014, uMat.x * 0.021));
        float w = a.r * 0.6 + d.r * 0.4; float e = 1.0 - normalize(uEye - vWp).y; vec3 deep = mix(vec3(0.030, 0.050, 0.095), vec3(0.020, 0.115, 0.115), uTint.r); vec3 skyc = mix(vec3(0.15, 0.23, 0.46), vec3(0.42, 0.62, 0.56), uTint.r);
        float line = smoothstep(0.035, 0.0, abs(w - 0.52)) * 0.55 + smoothstep(0.025, 0.0, abs(w - 0.60)) * 0.35; vec3 c = mix(deep, skyc, e * e * 0.55 + (w - 0.5) * 0.35) + skyc * line * 0.45;
        c += uKeyCol * 0.05 * smoothstep(0.66, 0.74, w); float bank = smoothstep(0.90, 1.0, vCol.r); c = fogged(c, vWp);
        frag = vec4(sqrt(aces(c)), clamp(0.80 - 0.26 * e + line * 0.30 + (w - 0.5) * 0.35, 0.25, 0.92) * (1.0 - 0.45 * bank)); return;
    }
    if (uKind < -0.5) { m = int(-uKind - 0.5); gloss = uMat.x; ob = vWp; }      // tuyau souple : sa matière vient du genre
    if (uKind > 6.3) {
        // la neige : des bosses douces, des creux bleus, quelques grains qui brillent
        vec2 p = vWp.xz; vec4 a = texture(uNoise, p * 0.21); vec4 d = texture(uNoise, p * 1.3 + 0.11, 0.6); base = mix(vec3(0.62, 0.70, 0.84), vec3(0.90, 0.93, 0.97), clamp(a.r * 0.8 + d.r * 0.35, 0.0, 1.0));
        n = bump(n, a.r * 0.10 + d.g * 0.018, 0.55 / (1.0 + 40.0 * length(fwidth(p)))); sh = mix(1.0, dapple(vWp), 0.6); if (dot(p, p) < 12.0) { sh *= shadowSoft(vSh); ao *= contact(vWp, vec3(0.0, 1.0, 0.0)); }
        base += step(0.93, d.g * 0.6 + d.a * 0.5) * 0.25 * smoothstep(0.012, 0.004, length(fwidth(p)));
    } else if (uKind > 5.5) {
        // le sol : terre battue au milieu, mousse et litière de feuilles autour ; vCol.r : part de terre
        vec2 p = vWp.xz; vec4 a = texture(uNoise, p * 0.155); vec4 b = texture(uNoise, p.yx * 0.52 + 0.37, 0.7); vec4 d = texture(uNoise, p * 1.7 + 0.11, 1.0);
        float e = smoothstep(0.36, 0.64, vCol.r + (a.r - 0.5) * 0.55 + (b.g - 0.5) * 0.35);
        float crumbs = smoothstep(0.62, 0.80, b.a * 0.5 + d.g * 0.5);
        vec3 earth = mix(vec3(0.118, 0.066, 0.036), vec3(0.330, 0.200, 0.108), clamp(a.r * 0.7 + b.r * 0.5 - 0.1, 0.0, 1.0)) * (0.78 + 0.44 * d.g); earth = mix(earth, earth * 0.62, crumbs * 0.6);
        float lit = smoothstep(0.52, 0.64, b.a + 0.35 * (a.g - 0.5)); vec3 moss = mix(vec3(0.036, 0.062, 0.014), vec3(0.120, 0.165, 0.032), clamp(b.g * 0.8 + d.r * 0.4 - 0.1, 0.0, 1.0)); moss = mix(moss, vec3(0.135, 0.070, 0.030) * (0.6 + 0.8 * d.g), lit * 0.55 * (1.0 - vCol.g));
        float pave = 0.0;
        if (uKind > 6.1) { // jardin : de grandes dalles en cercles, de la mousse dans les joints, une rosace de feuilles gravée au milieu
            vec2 q = p + (vec2(a.r, a.g) - 0.5) * 0.10; float r = length(q); if (r < 4.2) { float an = atan(q.y, q.x) / 6.28318; float k = floor(r / 0.62 + 0.45); float n0 = max(1.0, k * 5.0 + 1.0); float u = an * n0 + k * 0.37; float cell = floor(u) + k * 17.0;
            float jr = abs(fract(r / 0.62 + 0.45) - 0.5) * 0.62; float ja = abs(fract(u) - 0.5) / n0 * 6.28318 * r; float px = 1.5 * length(fwidth(p)); float jb = 3.14159 * r / n0; float joint = max(smoothstep(0.285 - px, 0.305 + px, jr), k < 0.5 ? 0.0 : smoothstep(jb - 0.026 - px, jb - 0.006 + px, ja));
            float tone = fract(sin(cell * 12.9898) * 43758.5453); float etch = 0.0;
            if (k > 0.5) { // une feuille gravée dans une dalle sur deux : le contour, la nervure, ses branches
                vec2 l = vec2((fract(u) - 0.5) * 2.0 * jb, (fract(r / 0.62 + 0.45) - 0.5) * 0.62); if (tone > 0.72) l.y = -l.y; float t = (l.y + 0.23) / 0.46; float hw = 0.215 * pow(max(sin(3.14159 * pow(clamp(t, 0.0, 1.0), 0.75)), 0.0), 0.85); float lw = 0.0085; float ins = step(0.0, t) * step(t, 1.0);
                etch = max(smoothstep(lw + px, lw * 0.4, abs(abs(l.x) - hw)) * ins, smoothstep(lw + px, lw * 0.4, abs(l.x)) * step(-0.27, l.y) * step(l.y, 0.23)); float rib = abs(fract((l.y - 0.75 * abs(l.x)) * 13.0) - 0.5) / 13.0; etch = max(etch, smoothstep(lw * 0.7 + px, lw * 0.3, rib) * step(abs(l.x), hw) * ins * 0.7) * step(0.42, tone);
            }
            float leafy = abs(cos(an * 6.28318 * 4.0)); float carve = 0.0;
            float pr = r / 1.62; float w = pow(leafy, 0.55); carve = smoothstep(0.035 + px, 0.012, abs(pr - w * 0.98)) * step(0.2, w) + smoothstep(0.045, 0.015, abs(sin(an * 6.28318 * 4.0)) * r) * step(leafy, 1.0) * step(0.18, r) * step(r, 1.5); carve = clamp(max(carve * step(k, 2.5), etch), 0.0, 1.0);
            vec3 slab = mix(vec3(0.062, 0.057, 0.070), vec3(0.136, 0.122, 0.138), tone * 0.55 + a.r * 0.45) * (0.72 + 0.56 * d.g) * (1.0 - 0.55 * carve); earth = mix(slab, moss * 0.45, joint * (0.55 + 0.45 * b.r)); earth = mix(earth, moss * 0.6, smoothstep(0.62, 0.78, b.r * 0.6 + a.g * 0.5) * 0.45); pave = max(joint, carve); } crumbs = 0.0; gloss = 0.0;
        }
        base = mix(uKind > 6.1 ? moss * vec3(0.34, 0.44, 0.60) : moss, earth, e); float h = mix(b.g * 0.05 + d.g * 0.03, b.r * 0.030 + d.g * 0.010 - crumbs * 0.012 - pave * 0.020 * smoothstep(0.012, 0.004, length(fwidth(p))), e); n = bump(n, h, 0.28 / (1.0 + 60.0 * length(fwidth(p)))); trans = 0.0; gloss = 0.0;
        sh = dapple(vWp); if (dot(p, p) < 12.0) { sh *= shadowSoft(vSh); ao *= contact(vWp, vec3(0.0, 1.0, 0.0)); }      // au-delà du rond, aucune ombre d'animal
    } else {
        if (m == 3 || m == 4) n = faceforward(n, vWp - uEye, n); else if (!gl_FrontFacing && uMat.w > 0.5) n = -n;
        matter(m, ob, abs(normalize(vN)), base, n, ao, trans);
        sh = (uKind > 4.5 ? 1.0 : shadowAt(vSh)) * dapple(vWp);
        if (uKind < 4.5) ao *= 0.35 + 0.65 * contact(vWp, n);
    }
    vec3 c = uKind > 5.5 ? sunlitGround(base, n, vWp, ao, sh) : sunlit(base, n, vWp, ao, gloss, trans, sh, 1.0); float em = vUV.y + uMat.y;
    c += vCol.rgb * vCol.rgb * uTint.rgb * em * 2.2; c = fogged(c, vWp);
    frag = vec4(sqrt(aces(c)), uTint.a < 0.999 ? uTint.a : clamp(em * 0.55, 0.0, 1.0));
}
"""

    /**
     * Un animal : peau et os, et une couche de poils par exemplaire (gl_InstanceID). Au repos, uv = sens du poil (octaèdre) ;
     * aBi.w = longueur du poil ; aBw.w = genre (0 pelage, 1 truffe, 2 griffe, 3 œil, 4 matière du décor : uv = matière, lueur).
     */
    private const val BODY = """
layout(location = 0) in vec3 aPos; layout(location = 1) in vec3 aNrm; layout(location = 2) in vec2 aUV; layout(location = 3) in vec4 aCol;
layout(location = 5) in vec4 aBi; layout(location = 6) in vec4 aBw;
uniform mat4 uBone[$BONES]; uniform mat4 uVP;
mat4 bones() { return uBone[int(aBi.x + 0.5)] * aBw.x + uBone[int(aBi.y + 0.5)] * aBw.y + uBone[int(aBi.z + 0.5)] * aBw.z; }
"""
    const val PELT_DEPTH = HEAD + BODY + "void main() { vec3 p = aPos + (aBw.w < 0.5 ? aNrm * aBi.w * 0.55 : vec3(0.0)); gl_Position = uVP * (bones() * vec4(p, 1.0)); }\n"

    private const val PELT_LIGHT = """
uniform vec3 uKeyDir; uniform vec3 uKeyCol; uniform vec3 uSky; uniform vec3 uGround; uniform vec3 uRim; uniform vec4 uBack; uniform vec3 uEye;
uniform vec4 uBall[10]; uniform mat4 uShadowVP; uniform highp sampler2DShadow uShadow; uniform float uShadowPx; uniform sampler2D uNoise;
uniform vec4 uSpotPos[4]; uniform vec4 uSpotDir[4]; uniform vec3 uSpotCol[4];
"""

    /** Peau et couches de poils : tout l'éclairage du pelage se fait par sommet, les couches ne coûtent presque rien. */
    fun peltVs(shell: Boolean) = HEAD + (if (shell) "#define SHELL\n" else "") + BODY + PELT_LIGHT + """
uniform float uShells; uniform vec4 uDrag;     // traînée du poil dans l'élan (monde) ; w : longueur
out vec3 vWp; out vec3 vN; out vec3 vObj; out vec4 vCol; out vec2 vUV; out vec3 vLit; out vec3 vEdge; out float vH; out float vLen; flat out float vKind;
#ifndef SHELL
out vec3 vSh; out vec3 vRn;
#endif
vec3 oct(vec2 e) { vec3 v = vec3(e, 1.0 - abs(e.x) - abs(e.y)); if (v.z < 0.0) v.xy = (1.0 - abs(v.yx)) * vec2(v.x < 0.0 ? -1.0 : 1.0, v.y < 0.0 ? -1.0 : 1.0); return normalize(v); }
void main() {
    mat4 B = bones(); mat3 R = mat3(B); vec3 n = normalize(R * aNrm); float len = aBw.w < 0.5 ? aBi.w * uDrag.w : 0.0; float sc = length(R[1]);
    vec3 wp = (B * vec4(aPos, 1.0)).xyz; vec3 t = n; float h = 0.0;
#ifdef SHELL
    h = (uShells - float(gl_InstanceID)) / uShells;
#endif
    if (aBw.w < 0.5) {
        // le poil part droit puis se couche dans son sens ; l'élan et le poids l'entraînent
        vec3 cb = normalize(R * oct(aUV)); vec3 bend = cb * 1.15 + uDrag.xyz; vec3 at = n * h * (1.0 - 0.22 * h) + bend * h * h; wp += at * len * sc; t = normalize(n * (1.0 - 0.44 * h) + bend * 2.0 * h);
    }
    vWp = wp; vN = n; vObj = aPos; vCol = aCol; vUV = aUV; vH = h; vLen = len; vKind = aBw.w;
    vec4 s = uShadowVP * vec4(wp + n * 0.05, 1.0); vec3 sp = s.xyz / s.w * 0.5 + 0.5;
#ifndef SHELL
    vSh = sp; vRn = aNrm;
#endif
#ifdef SHELL
    float sh = texture(uShadow, vec3(sp.xy, sp.z - 0.003));
#else
    float sh = 0.0; for (int i = 0; i < 4; i++) sh += texture(uShadow, vec3(sp.xy + vec2(float(i & 1) - 0.5, float(i >> 1) - 0.5) * uShadowPx * 4.0, sp.z - 0.003)) * 0.25;
#endif
    sh = 0.34 + 0.66 * sh;      // l'ombre portée reste claire sur un pelage : trop dense, elle y fait des taches
    float ao = aCol.a;
    for (int i = 0; i < 10; i++) { float r = uBall[i].w; if (r <= 0.0) break; vec3 d = uBall[i].xyz - wp; float l2 = dot(d, d); if (l2 < r * r * 1.35) continue; ao *= 1.0 - 0.55 * clamp(dot(n, d) / sqrt(l2), 0.0, 1.0) * r * r / l2; }
    vec3 v = normalize(uEye - wp); float nl = dot(n, uKeyDir); float nv = clamp(dot(n, v), 0.0, 1.0);
    vec3 lit = uKeyCol * max((nl + 0.30) / 1.30, 0.0) * sh * (0.6 + 0.4 * ao) + mix(uGround, uSky, n.y * 0.5 + 0.5) * ao;
    // le long du poil : reflet étiré, puis le contre-jour qui dore les bords
    float th = dot(t, normalize(uKeyDir + v)); float sheen = pow(max(1.0 - th * th, 0.0), 14.0) * max(nl + 0.2, 0.0) * sh;
    lit += uKeyCol * sheen * 0.30;
    for (int i = 0; i < 4; i++) { if (uSpotCol[i].r + uSpotCol[i].g + uSpotCol[i].b <= 0.0) continue; vec3 d = uSpotPos[i].xyz - wp; d /= length(d); lit += uSpotCol[i] * smoothstep(uSpotDir[i].w, mix(uSpotDir[i].w, 1.0, 0.55), dot(-d, uSpotDir[i].xyz)) * max((dot(n, d) + 0.3) / 1.3, 0.0); }
    vLit = lit; float edge = pow(1.0 - nv, 2.4);
    vEdge = (uRim * max(dot(n, uBack.xyz) + 0.30, 0.0) * 1.0 + uSky * 0.35 + uKeyCol * 0.25 * max(nl + 0.3, 0.0) * sh) * edge * ao;
    gl_Position = uVP * vec4(wp, 1.0);
}
"""

    private const val STRANDS = """
uniform highp sampler3D uFur;      // R : cœur de chaque poil (1) vers son bord (0), G : son numéro
uniform vec4 uBrow; uniform vec2 uBrowAt;      // sourcils : place, demi-longueur, épaisseur ; levée, inclinaison
float brow(vec3 o) {
    if (o.z < 0.05) return 0.0; vec2 q = vec2(abs(o.x) - uBrow.x, o.y - uBrow.y - uBrowAt.x); float c = cos(uBrowAt.y); float s = sin(uBrowAt.y); q = vec2(q.x * c + q.y * s, q.y * c - q.x * s); q.y += 3.0 * q.x * q.x;
    return 1.0 - smoothstep(0.35, 1.45, length(vec2(q.x - clamp(q.x, -uBrow.z, uBrow.z), q.y)) / uBrow.w);
}
"""

    /** Une couche de poils : on garde le cœur de chaque poil, de plus en plus fin vers la pointe. */
    const val SHELL_FS = HEAD + """
in vec3 vWp; in vec3 vN; in vec3 vObj; in vec4 vCol; in vec2 vUV; in vec3 vLit; in vec3 vEdge; in float vH; in float vLen; flat in float vKind;
uniform vec3 uEye; uniform vec3 uFog; uniform vec2 uFogK; uniform float uExpo; uniform vec4 uTint; uniform float uFine; uniform float uShells;
out vec4 frag;
""" + STRANDS + """
void main() {
    if (vLen < 0.003) discard;
    vec2 f = texture(uFur, vObj * uFine).rg; float tuft = mix(0.62, texture(uFur, vObj * uFine * 0.23 + 0.37).r, smoothstep(0.018, 0.050, vLen)); float few = smoothstep(9.0, 4.0, uShells);      // un poil ras ne fait pas de touffes ; peu de couches : on gomme leurs marches
    float h = vH / (0.50 + 0.28 * f.g + 0.42 * tuft);
    float far = smoothstep(0.0045, 0.0095, length(fwidth(vObj)));      // poils plus fins que le pixel : on tend vers leur teinte moyenne, sans piquetis
    float e = f.r - (0.16 + 0.62 * h) + 0.075 * (14.0 / uShells - 1.0) + 0.05 * far; float a = clamp(e / max(fwidth(f.r), 0.04) * 0.9 + 0.5, 0.0, 1.0) * step(h, 1.0);
    if (a < 0.06) discard;
    vec3 b = vCol.rgb * vCol.rgb * uTint.rgb * (1.0 - 0.62 * brow(vObj)); float root = mix(mix(0.42, 1.12, smoothstep(0.0, 0.85, vH)), 0.84, max(0.75 * far, 0.65 * few));
    vec3 c = b * vLit * root * mix(0.80 + 0.42 * f.g, 0.72 + 0.50 * tuft, 0.7 * far) + mix(b, vec3(dot(b, vec3(0.4))), 0.15) * vEdge * (0.4 + 1.2 * mix(vH, 0.55, 0.6 * far)) * 2.2 + vEdge * 0.045 * vH;
    float fg = 1.0 - exp(-max(length(vWp - uEye) - uFogK.y, 0.0) * uFogK.x); c = mix(c, uFog, clamp(fg, 0.0, 0.92)); c *= uExpo;
    frag = vec4(sqrt(clamp((c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14), 0.0, 1.0)), a * uTint.a);
}
"""

    /** La peau sous le poil, la truffe, les griffes, les yeux, la gueule, et ce que l'animal porte. */
    private const val PELT_HEAD = ToyShaders.LIGHT + """
in vec3 vWp; in vec3 vN; in vec3 vObj; in vec4 vCol; in vec2 vUV; in vec3 vLit; in vec3 vEdge; in float vH; in float vLen; flat in float vKind; in vec3 vSh; in vec3 vRn;
uniform vec4 uTint; uniform vec4 uEyeAt; uniform vec4 uEyeDir; uniform vec4 uGaze; uniform vec4 uLid; uniform vec3 uIris; uniform vec3 uLidCol; uniform vec4 uMouth; uniform vec4 uMouth2;
out vec4 frag;
"""
    private const val PELT_BODY = STRANDS + """
float aa(float d, float px) { return clamp(0.5 - d / px, 0.0, 1.0); }
void main() {
    vec3 base = vCol.rgb * vCol.rgb; vec3 n = normalize(vN); float ao = vCol.a; vec3 c; float glow = 0.0;
#ifdef HIDE
    {
        // sous le poil : sa couleur, plus sombre ; à nu (museau, oreille, coussinets), un velours très court
        vec2 f = texture(uFur, vObj * 7.0).rg; float bare = 1.0 - smoothstep(0.004, 0.022, vLen); base *= 1.0 - 0.62 * brow(vObj);
        vec3 b = base * mix(mix(0.45, 0.74, smoothstep(0.0045, 0.0095, length(fwidth(vObj)))), 0.86 + 0.28 * f.r * (0.5 + 0.5 * f.g), bare); float px = max(length(fwidth(vObj)) * 0.75, 1e-5); float inside = 0.0;
        if (uMouth2.w > 0.0 && vObj.z > uMouth.y) {
            // la gueule : un trait souple sous la truffe, qui s'ouvre sur du rose et une langue
            float r = length(vec2(vObj.x, vObj.z - uMouth.y)); float u = atan(vObj.x, vObj.z - uMouth.y) / uMouth.z; float op = uMouth2.x; float big = smoothstep(0.04, 0.30, op);
            float side = (abs(u) - 1.0) * uMouth.z * r; float y = vObj.y - uMouth.x - uMouth.w * min(u * u, 1.7) * (1.0 + 0.3 * op); float s = sqrt(clamp(1.0 - u * u, 0.0, 1.0));
            float bot = -uMouth2.y * op * pow(s, 0.7); float d = side > 0.0 ? length(vec2(side, y)) : max(max(y, bot - y), side);
            float line = aa(abs(side > 0.0 ? d : y > 0.0 ? y : min(y - bot, 0.0)) - uMouth2.z * (1.0 - 0.55 * smoothstep(0.3, 1.0, abs(u))), px);
            vec3 deep = mix(vec3(0.42, 0.10, 0.10), vec3(0.055, 0.008, 0.012), smoothstep(0.0, 0.022, -d)); vec2 tq = vec2(u * 1.25, (y - bot) / max(-bot, 0.001) - 0.12); float tg = 1.0 - smoothstep(0.42, 0.56, length(tq * vec2(0.62, 1.0)));
            deep = mix(deep, vec3(0.60, 0.17, 0.17) * (0.75 + 0.4 * tq.y), tg); float in_ = aa(d, px) * big; inside = in_;
            b *= 1.0 - 0.45 * exp(-d * d / 0.00012) * step(0.0, d); b = mix(b, deep, in_); b = mix(b, vec3(0.022, 0.010, 0.010), line * 0.88 * step(side, 0.004));
            float cleft = aa(abs(vObj.x) - uMouth2.z * 0.75, px) * step(0.0, y) * step(y, 0.07); b = mix(b, vec3(0.03, 0.014, 0.012), cleft * 0.75);
        }
        c = b * mix(vLit, vLit * 0.55 + uSky * 0.35 + uKeyCol * 0.10, inside) + b * vEdge * 1.4 * bare * (1.0 - inside);
    }
#else
    if (vKind < 1.5) {
        // truffe : humide, grenue
        vec4 t = tri3(vObj * 9.0, abs(normalize(vRn))); base *= 0.75 + 0.5 * t.a; vec3 v = normalize(uEye - vWp); float sp = pow(max(dot(n, normalize(uKeyDir + v)), 0.0), 30.0) * (0.55 + 0.6 * t.a); float sk = smoothstep(0.35, 0.95, reflect(-v, n).y);
        c = base * vLit + uSky * sk * 0.16 + uKeyCol * sp * 0.30;
    } else if (vKind < 2.5) c = sunlit(base, n, vWp, ao, 0.45, 0.0, shadowAt(vSh), 1.0);
    else if (vKind < 3.5) {
        // l'œil : globe blanc, iris, pupille, paupières qui glissent dessus
        float sg = vObj.x < 0.0 ? -1.0 : 1.0; vec3 q = vec3(vObj.x * sg, vObj.yz); vec3 d = normalize(q - uEyeAt.xyz); vec3 a = normalize(uEyeDir.xyz); vec3 U = normalize(vec3(a.z, 0.0, -a.x)); vec3 V = cross(a, U);
        float ex = dot(d, U); float ey = dot(d, V); vec3 g = normalize(a + U * (uGaze.x * sg - uEyeDir.w) + V * uGaze.y); float an = acos(clamp(dot(d, g), -1.0, 1.0)); float px = max(length(fwidth(d)), 1e-4);
        vec3 w = vec3(0.86, 0.83, 0.78); float ir = uGaze.z; vec3 iris = uIris * uIris * (0.55 + 0.9 * smoothstep(0.25, 1.0, an / ir)) * (1.0 - 0.55 * smoothstep(0.80, 1.0, an / ir));
        iris *= 0.85 + 0.3 * texture(uNoise, vec2(atan(dot(d, V) - dot(g, V), dot(d, U) - dot(g, U)) * 0.32, 0.3)).b; vec3 e = mix(w, iris, aa(an - ir, px * 1.5)); e = mix(e, vec3(0.006), aa(an - uGaze.w, px * 1.5));
        // paupières : haut, bas, inclinaison ; elles se rejoignent en arc quand il rit
        float tx = ex + 0.0; float top = uLid.x - uLid.z * tx - 0.16 * tx * tx * (1.0 - uLid.w) - uLid.w * 1.05 * tx * tx; float bot = uLid.y + 0.26 * tx * tx * (1.0 - uLid.w) - uLid.w * 1.05 * tx * tx;
        float lid = max(ey - top, bot - ey); float shade = 1.0 - 0.45 * smoothstep(-0.30, 0.0, ey - top) - 0.14 * smoothstep(-0.2, 0.0, bot - ey);
        vec3 v = normalize(uEye - vWp); vec3 lt = vLit * 0.45 + uSky * 0.55 + uKeyCol * 0.16; vec3 rv = reflect(-v, n);
        vec3 ball = e * lt * shade; vec3 hl = normalize(normalize(vec3(-0.45, 0.62, 0.0) + v * 1.4)); ball += vec3(1.0, 0.97, 0.90) * 2.2 * aa((acos(clamp(dot(n, hl), -1.0, 1.0)) - 0.20), px * 1.5) * step(0.45, shade); vec3 h2 = normalize(normalize(vec3(0.5, -0.45, 0.0)) * 0.9 + v * 1.4); ball += vec3(0.80, 0.86, 0.95) * 0.75 * aa((acos(clamp(dot(n, h2), -1.0, 1.0)) - 0.085), px * 1.5); ball += uSky * 0.20 * smoothstep(0.3, 0.9, rv.y) * shade;
        vec3 skin = uLidCol * uLidCol * vLit * (0.75 + 0.25 * smoothstep(0.0, 0.35, lid)); float ink = aa(abs(lid - 0.02) - 0.034 - 0.06 * uLid.w, px * 1.5); skin = mix(skin, vec3(0.012, 0.008, 0.008), ink * 0.9);
        c = mix(ball, skin, aa(-lid, px * 1.5));
    } else {
        float trans = 0.0; float gloss = fract(vUV.x); int m = int(vUV.x); if (m == 3 || m == 4) n = faceforward(n, vWp - uEye, n); matter(m, vObj, abs(normalize(vRn)), base, n, ao, trans);
        c = sunlit(base, n, vWp, ao, gloss, trans, shadowAt(vSh), 1.0); glow = vUV.y; c += base * glow * 2.2;
    }
#endif
    c = fogged(c * uTint.rgb, vWp); frag = vec4(sqrt(aces(c)), uTint.a < 0.999 ? uTint.a : 1.0);
}
"""
    const val HIDE_FS = HEAD + "#define HIDE\n" + PELT_HEAD + PELT_BODY
    const val PELT_FS = HEAD + PELT_HEAD + MATTER + PELT_BODY

    /** Le fond peint : une image tendue derrière la clairière, qui bouge à peine moins que le reste. */
    const val FAR_VS = HEAD + "layout(location = 0) in vec2 aPos; uniform vec4 uCrop; uniform float uDeep; out vec2 vUV; out vec2 vP;\nvoid main() { vP = aPos * 0.5 + 0.5; vUV = uCrop.xy + vec2(vP.x, 1.0 - vP.y) * uCrop.zw; gl_Position = vec4(aPos, uDeep, 1.0); }\n"
    const val FAR_FS = HEAD + """
in vec2 vUV; in vec2 vP; uniform sampler2D uTex; uniform vec3 uTone; out vec4 frag;
void main() { frag = vec4(texture(uTex, vUV).rgb * uTone, 0.0); }
"""

    /**
     * Le carton d'un portrait, ou le verre de la loupe : [aPos] couvre trois fois le cadre, qui va de -1 à 1. Dedans, le fond et une profondeur
     * vidée ; dehors, une profondeur fermée : ce qui dépasse du cadre ne se dessine pas. uCard : proportions du cadre, forme (0 carte, 1 ovale, 2 rond de verre), lumière.
     */
    const val CARD_VS = HEAD + "layout(location = 0) in vec2 aPos; uniform mat4 uVP; out vec2 vP;\nvoid main() { vP = aPos * 3.0; gl_Position = uVP * vec4(vP, 0.0, 1.0); }\n"
    const val CARD_FS = HEAD + """
in vec2 vP; uniform vec4 uCard; uniform vec3 uTone; out vec4 frag;
float grain(vec2 p) { p = floor(p); return fract(sin(dot(p, vec2(12.9898, 78.233))) * 43758.5453); }
void main() {
    vec2 a = uCard.xy; vec2 p = vP * a; float e;      // e : distance au bord, négative dedans (1 = la demi-hauteur du cadre)
    if (uCard.z > 0.5) { float l = length(vP); e = (l - 1.0) * (uCard.z > 1.5 ? 1.0 : 0.5 * (a.x + a.y)); }
    else { vec2 q = abs(p) - a + 0.11; e = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.11; }
    float px = max(fwidth(e), 1e-4);
    if (uCard.z > 1.5) { if (e > 0.0) { gl_FragDepth = 0.0; frag = vec4(0.0); } else { gl_FragDepth = 1.0; frag = vec4(uTone, 0.0); } return; }
    float edge = 0.055; float inner = e + edge; float cover = 1.0 - smoothstep(-px, px, e);
    // le fond : un mur de studio, plus clair derrière la tête, une ombre dans les coins
    float glow = 1.0 - smoothstep(0.1, 1.5, length(vP - vec2(-0.15, 0.30))); vec3 wall = uTone * (0.62 + 0.62 * glow); wall *= 0.985 + 0.03 * grain(p * 190.0); wall *= 1.0 - 0.45 * smoothstep(0.10, 0.0, -inner);
    vec3 rim = vec3(0.955, 0.925, 0.860) * (0.90 + 0.10 * smoothstep(-edge, 0.0, -abs(e + edge * 0.5) * 1.0)) * (0.97 + 0.05 * grain(p * 160.0)); rim *= 0.90 + 0.14 * smoothstep(-1.0, 1.0, vP.y - vP.x * 0.4);
    vec3 c = mix(wall, rim, smoothstep(-px, px, inner)) * uCard.w;
    gl_FragDepth = inner < 0.0 ? 1.0 : 0.0; frag = vec4(c, cover);
}
"""
}
