package com.goodbrainrot.app.ui.words

/** Les programmes du jeu des mots. Toutes les couleurs sortent pré-multipliées. */
internal object WordsShaders {
    private const val HEAD = "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n"

    /** Une image plein cadre : le fournil, puis la plaque. */
    const val PIC_VS = "attribute vec2 aP; attribute vec2 aT; varying vec2 vT; varying vec2 vP; void main() { vT = aT; vP = aP; gl_Position = vec4(aP, 0.0, 1.0); }"
    const val BACK_FS = HEAD + """
        uniform sampler2D uPic; uniform vec3 uTint; uniform float uGlow; varying vec2 vT; varying vec2 vP;
        void main() {
            vec3 c = texture2D(uPic, vT).rgb * uTint; float y = vP.y * 0.5 + 0.5;
            float k = mix(0.60, 0.10, smoothstep(0.0, 0.55, y)); k = mix(k, 0.05, smoothstep(0.55, 0.78, y)); k = mix(k, 0.44, smoothstep(0.78, 1.0, y));
            c = mix(c, vec3(0.14, 0.06, 0.03), k) + vec3(1.0, 0.52, 0.18) * uGlow * (0.16 + 0.10 * y);
            gl_FragColor = vec4(c, 1.0);
        }"""
    const val TRAY_FS = HEAD + """
        uniform sampler2D uPic; uniform vec3 uTint; uniform float uGlow; varying vec2 vT; varying vec2 vP;
        void main() { vec4 c = texture2D(uPic, vT); gl_FragColor = vec4((c.rgb * uTint + vec3(0.30, 0.13, 0.03) * uGlow) * c.a, c.a); }"""

    // Tout le plateau en un seul dessin : aM dit ce qu'est chaque morceau (voir WordsPaint), aX en règle la force.
    const val VS = """
        attribute vec2 aP; attribute vec2 aT; attribute vec4 aC; attribute vec2 aM; varying vec2 vT; varying vec4 vC; varying vec2 vM; uniform vec4 uView;
        void main() { vT = aT; vC = aC; vM = aM; gl_Position = vec4(aP * uView.xy + uView.zw, 0.0, 1.0); }"""
    const val FS = HEAD + """
        uniform sampler2D uPieces; uniform sampler2D uGlyphs; uniform float uTime; uniform vec2 uStep; varying vec2 vT; varying vec4 vC; varying vec2 vM;
        float hash(vec2 p) { p = fract(p * vec2(0.1031, 0.1130)); p += dot(p, p.yx + 33.33); return fract((p.x + p.y) * p.x); }
        float noise(vec2 p) { vec2 i = floor(p); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f); return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), f.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), f.x), f.y); }
        void main() {
            float m = vM.x; vec4 o;
            if (m < 0.5) {                      // un morceau de la planche
                vec4 c = texture2D(uPieces, vT); o = vec4(c.rgb * c.a, c.a) * vec4(vC.rgb, 1.0) * vC.a;
            } else if (m < 1.5) {               // une lettre de chocolat pressée dans la pâte : le bord du haut est à l'ombre, celui du bas prend la lumière
                float a = texture2D(uGlyphs, vT).a; float up = texture2D(uGlyphs, vT + uStep * vec2(-1.0, -1.0)).a; float lo = texture2D(uGlyphs, vT + uStep).a;
                float g = noise(vT * 900.0) * 0.6 + noise(vT * 2300.0) * 0.4; vec3 c = vec3(0.225, 0.105, 0.070) * (0.86 + 0.30 * g);
                c *= 1.0 - 0.55 * clamp(a - up, 0.0, 1.0); c += vec3(0.20, 0.115, 0.07) * clamp(a - lo, 0.0, 1.0);
                float lit = clamp(up - a, 0.0, 1.0) * (1.0 - a) * 0.42;        // la lèvre de pâte, éclairée, sous la lettre
                a = smoothstep(0.30, 0.70, a); o = vec4(c * a, a) + vec4(vec3(1.0, 0.84, 0.60) * lit * 0.55, 0.0); o *= vC.a;
            } else if (m < 2.5) {               // la même lettre dans une braise : la pâte au fond est encore blanche de chaleur
                float a = smoothstep(0.30, 0.70, texture2D(uGlyphs, vT).a); float s = texture2D(uGlyphs, vT, 3.6).a; float p = 0.92 + 0.08 * sin(uTime * 5.0 + vM.y);
                o = vec4(mix(vec3(1.0, 0.42, 0.10) * s * 0.75, vec3(1.0, 0.84, 0.60), a) * p, max(a, s * 0.25)) * vC.a;
            } else if (m < 3.5) {               // une tache douce : ombre, lueur, vapeur, étincelle
                float d = max(0.0, 1.0 - dot(vT, vT)); float f = pow(d, vM.y); o = vec4(vC.rgb * vC.a, vC.a) * f;
            } else if (m < 4.5) {               // une petite flamme : elle ondule du pied vers la pointe
                float s = vM.y; float y = vT.y; float sway = (noise(vec2(s * 7.0, y * 2.2 - uTime * 2.6)) - 0.5) * 1.1 * y + (noise(vec2(s * 3.0 + 9.0, y * 5.0 - uTime * 4.2)) - 0.5) * 0.45 * y;
                float x = vT.x + sway; float tall = 0.72 + 0.28 * noise(vec2(uTime * 2.0, s * 13.0)); float h = y / tall;
                float w = 0.62 * pow(max(0.0, 1.0 - h), 0.62) * (1.0 - exp(-h * 9.0)); float f = clamp(1.0 - abs(x) / (w + 0.001), 0.0, 1.0) * step(h, 1.0);
                float core = clamp(f * 1.9, 0.0, 1.0); vec3 c = mix(vec3(0.90, 0.19, 0.03), vec3(1.0, 0.54, 0.08), clamp(core * 2.0, 0.0, 1.0)); c = mix(c, vec3(1.0, 0.90, 0.52), clamp(core * 2.0 - 1.0, 0.0, 1.0));
                float a = pow(clamp(f * 1.6, 0.0, 1.0), 1.1) * smoothstep(0.0, 0.12, y) * vC.a; o = vec4(c * a, a * 0.45);
            } else {                            // un biscuit qui se consume : un liseré rouge avance, il ne reste que du noir, puis rien
                vec4 c = texture2D(uPieces, vT); float n = noise(vT * 70.0) * 0.65 + noise(vT * 210.0) * 0.35; float q = vM.y * 1.35 - 0.12; float e = n - q;
                vec3 k = mix(c.rgb, vec3(0.07, 0.045, 0.04), smoothstep(0.42, 0.10, e)); float rim = smoothstep(0.16, 0.0, e); k += vec3(1.0, 0.36, 0.06) * rim * 1.3;
                float a = c.a * smoothstep(0.0, 0.035, e); o = vec4(k * a, a) * vC.a;
            }
            gl_FragColor = o;
        }"""
}
