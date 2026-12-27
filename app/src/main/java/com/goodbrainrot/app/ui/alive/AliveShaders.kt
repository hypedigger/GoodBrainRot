package com.goodbrainrot.app.ui.alive

import com.goodbrainrot.app.ui.toy.ToyShaders

/** Papier, table, découpe et yeux : les programmes de la scène, sous la lumière commune des jouets. */
internal object AliveShaders {
    private const val NOISE = """
float h2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float n2(vec2 p) { vec2 i = floor(p); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h2(i), h2(i + vec2(1.0, 0.0)), f.x), mix(h2(i + vec2(0.0, 1.0)), h2(i + vec2(1.0, 1.0)), f.x), f.y); }
// le grain d'un papier à dessin épais, en points de la feuille ; il s'efface quand il devient plus fin que l'écran
float tooth(vec2 p) { float k = smoothstep(1.4, 0.4, length(fwidth(p)) * 0.22); return ((n2(p * 0.22) - 0.5) * 0.6 + (n2(p * vec2(0.09, 0.34) + 9.0) - 0.5) * 0.4) * k; }
const vec3 PAPER = vec3(0.985, 0.968, 0.930);
// (la courbe s'applique au canal le plus fort : un feutre orange reste orange en pleine lumière)
vec3 film(vec3 c) { float m = max(max(c.r, c.g), max(c.b, 1e-4)); float k = m * uExpo; k = k * (1.0 + k * 0.24) / (1.0 + k); return clamp(mix(c / m * k, vec3(k), 0.10 * smoothstep(0.6, 1.2, k)), 0.0, 1.0); }
// l'ombre du soleil d'une fenêtre : douze prises en spirale, bord doux
float sunlit(vec3 s) {
    if (s.x < 0.0 || s.x > 1.0 || s.y < 0.0 || s.y > 1.0 || s.z > 1.0) return 1.0;
    float a = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) * 6.2832; float k = 0.0;
    for (int i = 0; i < 12; i++) { float r = sqrt((float(i) + 0.5) / 12.0) * 6.5 * uShadowPx; float t = a + float(i) * 2.39996; k += texture(uShadow, vec3(s.xy + vec2(cos(t), sin(t)) * r, s.z - 0.0016)); }
    return k / 12.0;
}
"""
    private const val COMMON = """
uniform vec4 uTint; uniform vec4 uMat; uniform sampler2D uDraw; uniform sampler2D uField; uniform vec2 uSheet;
// distance au bord de la découpe, en points de la feuille, positive dedans
float field(vec2 uv) { return (texture(uField, uv).r * 255.0 - 128.0) / 4.0; }
"""

    const val PAPER_VS = ToyShaders.HEAD + """
layout(location = 0) in vec3 aPos; layout(location = 1) in vec3 aNrm; layout(location = 2) in vec2 aUV; layout(location = 3) in vec2 aCol;
uniform mat4 uVP; uniform mat4 uShadowVP; out vec3 vWp; out vec3 vN; out vec2 vUV; out vec2 vSide; out vec3 vSh;
void main() { vWp = aPos; vN = aNrm; vUV = aUV; vSide = aCol; vec4 s = uShadowVP * vec4(aPos + aNrm * 0.012, 1.0); vSh = s.xyz / s.w * 0.5 + 0.5; gl_Position = uVP * vec4(aPos, 1.0); }
"""
    const val DEPTH_VS = ToyShaders.HEAD + "layout(location = 0) in vec3 aPos; uniform mat4 uVP; void main() { gl_Position = uVP * vec4(aPos, 1.0); }\n"

    /** La créature : recto, verso (le dessin traverse le papier), tranche. vSide.x : 0 recto, 1 verso, 2 tranche. */
    const val PAPER_FS = ToyShaders.HEAD + ToyShaders.LIGHT + NOISE + COMMON + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec2 vSide; in vec3 vSh; out vec4 frag;
void main() {
    vec2 p = vUV * uSheet; vec3 n = normalize(vN); vec4 t = texture(uDraw, vUV, vSide.x > 0.5 ? 1.5 : 0.0); float g = tooth(p + vSide.x * 77.0);
    vec3 c = t.rgb + PAPER * (1.0 - t.a);
    if (vSide.x > 0.5 && vSide.x < 1.5) c = mix(PAPER * 0.97, c, 0.74);
    if (vSide.x > 1.5) c = PAPER * (0.90 + 0.06 * n2(p * 0.5)); else { c *= 1.0 + 0.05 * g; n = normalize(n + vec3(g, tooth(p + 31.0), 0.0) * 0.16); }
    float ao = mix(0.72, 1.0, smoothstep(0.0, 0.16, vWp.y - uMat.y)); float s;
    vec3 o = light(c * c, n, vWp, ao, 0.05, 0.42, sunlit(vSh), s);
    frag = vec4(sqrt(film(fogged(o, vWp))), 0.0);
}
"""

    /**
     * La table (uMat.x = 0), la feuille (1), le bloc dessous (2), le fond de la pièce (3). uCut : x la découpe est faite (0..1, elle court autour), y le trou est
     * ouvert ; la place vide montre la feuille d'en dessous, que le bord du trou assombrit du côté de la lumière.
     */
    const val DESK_FS = ToyShaders.HEAD + ToyShaders.LIGHT + NOISE + COMMON + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec4 vCol; in vec3 vSh; in vec3 vObj; uniform vec3 uCut; uniform vec2 uHeart; out vec4 frag;
float fbm(vec2 p) { return n2(p) * 0.5 + n2(p * 2.1 + 7.0) * 0.3 + n2(p * 4.3 + 3.0) * 0.2; }
void main() {
    if (uMat.x > 2.5) { frag = vec4(sqrt(film(uFog)), 0.0); return; }        // le fond de la pièce, dans l'ombre
    vec3 n = normalize(vN); vec3 c; float ao = vCol.a; float gloss = 0.06; float sh = sunlit(vSh);
    if (uMat.x < 0.5) {
        // une table de chêne huilé, mate : larges planches, veines étirées, pores fins
        vec2 q = vWp.xz * vec2(0.42, 1.0); float row = floor(q.y / 1.35 + 0.5); float e = abs(fract(q.y / 1.35) - 0.5); q.x += h2(vec2(row, 2.0)) * 17.0;
        float w = fbm(vec2(q.x * 0.8, q.y * 3.2 + row * 5.0)); float ring = fbm(vec2(q.x * 0.35 + w * 0.5, q.y * 7.0 + w * 2.2)); float k = smoothstep(2.6, 0.7, length(fwidth(vWp.xz)) * 90.0);
        float pore = (n2(vec2(q.x * 14.0, q.y * 95.0)) - 0.5) * k;
        c = mix(vec3(0.560, 0.385, 0.255), vec3(0.700, 0.505, 0.345), ring) * (0.93 + 0.12 * h2(vec2(row, 5.0))) * (1.0 + 0.13 * pore);
        c *= 1.0 - 0.38 * smoothstep(0.010, 0.0, 0.5 - e);
        n = normalize(n + vec3(0.0, 0.0, pore * 0.10)); gloss = 0.16;
        vec2 d = abs(vWp.xz) - uSheet * 0.5 * uMat.z; float b = length(max(d, 0.0)); ao *= mix(0.62, 1.0, smoothstep(0.0, 0.13, b));
    } else if (uMat.x < 1.5) {
        vec2 p = vUV * uSheet; vec4 t = texture(uDraw, vUV); float f = field(vUV); float px = max(fwidth(f), 0.35); float g = tooth(p);
        c = (t.rgb + PAPER * (1.0 - t.a)) * (1.0 + 0.05 * g);
        // la découpe court autour de la créature, en partant du haut
        float a = atan(p.x - uHeart.x, uHeart.y - p.y) / 6.2832 + 0.5; float done = smoothstep(uCut.x * 1.04 + 0.002, uCut.x * 1.04 - 0.02, fract(a + 0.5));
        float hole = smoothstep(-px, px, f) * uCut.y;
        vec2 to = normalize(uKeyDir.xz + 1e-4) / uSheet; float dark = smoothstep(5.0, -5.0, min(field(vUV + to * 16.0), field(vUV + to * 8.0))); float deep = exp(-max(f, 0.0) / 16.0);
        vec3 under = PAPER * (0.955 + 0.03 * tooth(p + 200.0)) * (1.0 - 0.24 * deep) * 0.95; sh *= mix(1.0, 1.0 - 0.80 * dark, hole); c = mix(c, under, hole);
        // avant les ciseaux : des pointillés qui défilent tout autour de celle qui va se lever
        vec2 st = 6.0 / uSheet; vec2 way = vec2(field(vUV + vec2(st.x, 0.0)) - field(vUV - vec2(st.x, 0.0)), field(vUV + vec2(0.0, st.y)) - field(vUV - vec2(0.0, st.y)));
        float run = abs(way.x) > abs(way.y) ? p.y * sign(way.x) : -p.x * sign(way.y);
        float dots = uCut.z * smoothstep(3.4 + px, 2.2, abs(f)) * smoothstep(0.40, 0.52, abs(fract(run / 34.0 - uTime * 0.7) - 0.5) * 2.0); c = mix(c, vec3(0.16, 0.42, 0.86), dots * 0.92);
        float line = smoothstep(1.3 + px, 0.6, abs(f)) * done; c = mix(c, vec3(0.62, 0.55, 0.50), line * mix(0.62, 0.30, uCut.y));
        n = normalize(n + vec3(g, 0.0, tooth(p + 31.0)) * 0.14);
    } else { float s = fract(vWp.y * 190.0); c = PAPER * (0.84 + 0.10 * smoothstep(0.2, 0.5, abs(s - 0.5))); }
    float s; vec3 o = light(c * c, n, vWp, ao, gloss, 0.12, sh, s);
    // au loin, la table se perd tout à fait dans l'ombre de la pièce : pas de ligne d'horizon
    float far = length(vWp - uEye) - uFogK.y;
    frag = vec4(sqrt(film(mix(fogged(o, vWp), uFog, smoothstep(2.0, 15.0, far)))), 0.0);
}
"""

    /** Un œil : vUV de -1 à 1 sur sa vignette. uEyeA : colonne, ouverture, son globe existe, demi-taille du globe ; uEyeB : prunelle (place, taille). */
    const val EYE_FS = ToyShaders.HEAD + ToyShaders.LIGHT + NOISE + """
in vec3 vWp; in vec3 vN; in vec2 vUV; in vec2 vSide; in vec3 vSh; uniform sampler2D uEyes; uniform vec4 uEyeA; uniform vec4 uEyeB; uniform vec4 uMat; uniform vec3 uLid; out vec4 frag;
vec4 tile(vec2 q, float row) { if (abs(q.x) >= 0.99 || abs(q.y) >= 0.99) return vec4(0.0); return texture(uEyes, vec2((uEyeA.x + q.x * 0.5 + 0.5) / 4.0, (row + q.y * 0.5 + 0.5) / 2.0)); }
void main() {
    float open = uEyeA.y; vec2 q = vUV; float mid = 0.22 * (1.0 - open); vec2 e = vec2(q.x, (q.y - mid) / max(open, 0.04));
    vec4 c = tile(e, 0.0) * smoothstep(0.05, 0.20, open);
    if (uEyeB.z > 0.0) { vec4 k = tile((e - uEyeB.xy) / uEyeB.zw, 1.0); k *= smoothstep(0.86, 0.74, length(e)) * smoothstep(0.05, 0.20, open); c = k + c * (1.0 - k.a); }
    // fermé : une paupière, un simple trait courbe, qui s'affine aux deux bouts
    float y = q.y - 0.22 - 0.20 * (1.0 - q.x * q.x * 1.6); float w = uEyeA.w * sqrt(max(0.0, 1.0 - q.x * q.x / 0.62)); float l = smoothstep(1.0, 0.0, (abs(y) - w) / max(fwidth(q.y), 0.01)) * smoothstep(0.80, 0.70, abs(q.x)) * smoothstep(0.30, 0.10, open);
    c = vec4(uLid * l, l) + c * (1.0 - l);
    if (c.a < 0.004) discard;
    vec3 b = c.rgb / c.a; float s; vec3 n = normalize(vN); vec3 o = light(b * b, n, vWp, 1.0, 0.06, 0.30, sunlit(vSh), s);
    frag = vec4(sqrt(film(fogged(o, vWp))) * c.a, c.a);
}
"""
}
