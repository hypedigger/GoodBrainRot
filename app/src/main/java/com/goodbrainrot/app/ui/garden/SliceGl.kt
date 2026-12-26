package com.goodbrainrot.app.ui.garden

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

// ===========================================================================
// Jardinier Zen — TRANCHE : briques GL du rendu 3D.
// Maillages indexés (position, normale, uv, couleur + occlusion), textures
// procédurales, lots dynamiques de particules, et les programmes de shaders
// (éclairage « fin d'après-midi » : lumière principale, contre-jour du soleil,
// ciel / sol, spéculaire, liseré, sous-surface, tonemap filmique, brume).
// Rien n'est partagé avec le programme de base de GardenRenderer : la Topiaire
// et le Rush ne sont pas touchés. Chaque objet GL se recrée tout seul quand la
// surface GL change (perte de contexte) grâce au numéro de génération.
// ===========================================================================

/** Flottants par sommet : position(3) normale(3) uv(2) couleur rgba(4) — a = occlusion ambiante. */
internal const val SV = 12

/** Maillage indexé statique (VBO + IBO), créé une fois par surface GL. */
internal open class SMesh(val v: FloatArray, val ix: ShortArray) {
    val count = ix.size
    private var vbo = 0; private var ibo = 0; private var gen = -1
    open fun bind(g: Int) {
        if (gen != g) {
            val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0); vbo = ids[0]; ibo = ids[1]; gen = g
            val fb = ByteBuffer.allocateDirect(v.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer(); fb.put(v).position(0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, v.size * 4, fb, GLES20.GL_STATIC_DRAW)
            val sb = ByteBuffer.allocateDirect(ix.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(ix).position(0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, ix.size * 2, sb, GLES20.GL_STATIC_DRAW)
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, SV * 4, 0)
        GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, SV * 4, 12)
        GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, SV * 4, 24)
        GLES20.glVertexAttribPointer(3, 4, GLES20.GL_FLOAT, false, SV * 4, 32)
    }
    open fun draw() = GLES20.glDrawElements(GLES20.GL_TRIANGLES, count, GLES20.GL_UNSIGNED_SHORT, 0)
    /** Rend sa mémoire au processeur graphique (fil de rendu, contexte [g]) ; il se renverrait tout seul si on le redessinait. */
    fun free(g: Int) { if (gen == g && vbo != 0) GLES20.glDeleteBuffers(2, intArrayOf(vbo, ibo), 0); gen = -1 }
}

/** Texture RGBA (pré-multipliée) calculée hors du thread GL, envoyée au GPU à la première utilisation. */
internal class STex(val w: Int, val h: Int, private val px: ByteBuffer, private val repeat: Boolean, private val mip: Boolean = true) {
    private var id = 0; private var gen = -1
    fun bind(g: Int, unit: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        if (gen != g) {
            val ids = IntArray(1); GLES20.glGenTextures(1, ids, 0); id = ids[0]; gen = g
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
            px.position(0)
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px)
            if (mip) GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, if (mip) GLES20.GL_LINEAR_MIPMAP_LINEAR else GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            val wrap = if (repeat) GLES20.GL_REPEAT else GLES20.GL_CLAMP_TO_EDGE
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap)
        } else GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
    }
    /** Rend la texture au processeur graphique (fil de rendu). */
    fun free(g: Int) { if (gen == g) GLES20.glDeleteTextures(1, intArrayOf(id), 0); gen = -1 }

    companion object {
        /** [argb] non pré-multiplié (une ligne = une rangée de l'image, la première en haut) -> octets RGBA pré-multipliés. */
        fun of(w: Int, h: Int, argb: IntArray, repeat: Boolean, mip: Boolean = true): STex {
            val bb = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
            for (i in 0 until w * h) {
                val c = argb[i]; val a = (c ushr 24) and 255
                bb.put(((((c shr 16) and 255) * a + 127) / 255).toByte())
                bb.put(((((c shr 8) and 255) * a + 127) / 255).toByte())
                bb.put((((c and 255) * a + 127) / 255).toByte())
                bb.put(a.toByte())
            }
            bb.position(0)
            return STex(w, h, bb, repeat, mip)
        }
    }
}

/**
 * Lot de cartes (quadrilatères) recalculé à chaque image et dessiné en UN appel : particules, traînée de lame, éclats.
 * Sommet : position(3) normale/axe(3) uv(2) couleur(4) type(1) — type 0 carte éclairée, 1 goutte (sphère simulée),
 * 2 additif, 3 voile translucide. Aucune allocation après la construction.
 */
internal class FxBatch(private val maxQuads: Int) {
    private val stride = 13
    private val f = FloatArray(maxQuads * 4 * stride)
    private val fb: FloatBuffer = ByteBuffer.allocateDirect(f.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
    var n = 0; private set
    private var vbo = 0; private var ibo = 0; private var gen = -1
    val full: Boolean get() = n >= maxQuads

    private fun put(o: Int, x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float, r: Float, g: Float, b: Float, a: Float, k: Float) {
        f[o] = x; f[o + 1] = y; f[o + 2] = z; f[o + 3] = nx; f[o + 4] = ny; f[o + 5] = nz; f[o + 6] = u; f[o + 7] = v
        f[o + 8] = r; f[o + 9] = g; f[o + 10] = b; f[o + 11] = a; f[o + 12] = k
    }

    /** Carte de centre c, demi-axes A (sens u) et B (sens v), normale/axe n, rectangle d'atlas (u0,v0)-(u1,v1). */
    fun quad(cx: Float, cy: Float, cz: Float, ax: Float, ay: Float, az: Float, bx: Float, by: Float, bz: Float,
             nx: Float, ny: Float, nz: Float, u0: Float, v0: Float, u1: Float, v1: Float,
             r: Float, g: Float, b: Float, a: Float, kind: Float) {
        if (n >= maxQuads) return
        val o = n * 4 * stride; val k = kind
        put(o, cx - ax - bx, cy - ay - by, cz - az - bz, nx, ny, nz, u0, v1, r, g, b, a, k)
        put(o + stride, cx + ax - bx, cy + ay - by, cz + az - bz, nx, ny, nz, u1, v1, r, g, b, a, k)
        put(o + stride * 2, cx + ax + bx, cy + ay + by, cz + az + bz, nx, ny, nz, u1, v0, r, g, b, a, k)
        put(o + stride * 3, cx - ax + bx, cy - ay + by, cz - az + bz, nx, ny, nz, u0, v0, r, g, b, a, k)
        n++
    }

    /** Quadrilatère quelconque (4 coins dans l'ordre), même uv / couleur pour la bande — sert à la traînée de lame. */
    fun quad4(x0: Float, y0: Float, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float,
              u0: Float, v0: Float, u1: Float, v1: Float, r: Float, g: Float, b: Float, a0: Float, a1: Float, kind: Float) {
        if (n >= maxQuads) return
        val o = n * 4 * stride
        put(o, x0, y0, 0f, 0f, 0f, 1f, u0, v0, r, g, b, a0, kind)
        put(o + stride, x1, y1, 0f, 0f, 0f, 1f, u0, v1, r, g, b, a0, kind)
        put(o + stride * 2, x2, y2, 0f, 0f, 0f, 1f, u1, v1, r, g, b, a1, kind)
        put(o + stride * 3, x3, y3, 0f, 0f, 0f, 1f, u1, v0, r, g, b, a1, kind)
        n++
    }

    fun flush(g: Int) {
        if (gen != g) {
            val ids = IntArray(2); GLES20.glGenBuffers(2, ids, 0); vbo = ids[0]; ibo = ids[1]; gen = g
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, f.size * 4, null, GLES20.GL_DYNAMIC_DRAW)
            val idx = ShortArray(maxQuads * 6)
            for (q in 0 until maxQuads) { val b = q * 4; val o = q * 6
                idx[o] = b.toShort(); idx[o + 1] = (b + 1).toShort(); idx[o + 2] = (b + 2).toShort()
                idx[o + 3] = b.toShort(); idx[o + 4] = (b + 2).toShort(); idx[o + 5] = (b + 3).toShort() }
            val sb = ByteBuffer.allocateDirect(idx.size * 2).order(ByteOrder.nativeOrder()).asShortBuffer(); sb.put(idx).position(0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, idx.size * 2, sb, GLES20.GL_STATIC_DRAW)
        }
        if (n == 0) return
        val cnt = n * 4 * stride
        fb.position(0); fb.put(f, 0, cnt); fb.position(0)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
        GLES20.glBufferSubData(GLES20.GL_ARRAY_BUFFER, 0, cnt * 4, fb)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
        GLES20.glVertexAttribPointer(0, 3, GLES20.GL_FLOAT, false, stride * 4, 0)
        GLES20.glVertexAttribPointer(1, 3, GLES20.GL_FLOAT, false, stride * 4, 12)
        GLES20.glVertexAttribPointer(2, 2, GLES20.GL_FLOAT, false, stride * 4, 24)
        GLES20.glVertexAttribPointer(3, 4, GLES20.GL_FLOAT, false, stride * 4, 32)
        GLES20.glVertexAttribPointer(4, 1, GLES20.GL_FLOAT, false, stride * 4, 48)
        GLES20.glDrawElements(GLES20.GL_TRIANGLES, n * 6, GLES20.GL_UNSIGNED_SHORT, 0)
        n = 0
    }
    fun clear() { n = 0 }
}

/** Programme GLSL : emplacements des uniformes relevés une fois (table), attributs aux emplacements 0..4. */
internal class SProg(val id: Int) {
    private val loc = HashMap<String, Int>()
    init {
        val cnt = IntArray(1); GLES20.glGetProgramiv(id, GLES20.GL_ACTIVE_UNIFORMS, cnt, 0)
        val len = IntArray(1); val size = IntArray(1); val type = IntArray(1); val nameBuf = ByteArray(128)
        for (i in 0 until cnt[0]) {
            GLES20.glGetActiveUniform(id, i, nameBuf.size, len, 0, size, 0, type, 0, nameBuf, 0)
            var name = String(nameBuf, 0, len[0])
            val br = name.indexOf('['); if (br >= 0) name = name.substring(0, br)
            loc[name] = GLES20.glGetUniformLocation(id, if (br >= 0) "$name[0]" else name)
        }
    }
    fun u(name: String): Int = loc[name] ?: -1
    fun use() = GLES20.glUseProgram(id)
}

/**
 * Génération GL propre à la Tranche, unique pour tout le processus : elle change à chaque nouveau contexte
 * (nouveau rendu OU surface recréée). Les maillages/textures partagés d'une partie à l'autre se re-téléversent
 * alors d'eux-mêmes, et les programmes ne sont compilés qu'une fois par contexte. (Thread GL uniquement.)
 */
internal object SliceGpu {
    private var renderer = java.lang.ref.WeakReference<GardenRenderer>(null)
    private var surf = -1; private var counter = 0
    var gen = 0; private set
    var shaders: SliceShaders.Set? = null
    fun sync(r: GardenRenderer): Int {
        if (renderer.get() !== r || r.surfaceGen != surf) {
            renderer = java.lang.ref.WeakReference(r); surf = r.surfaceGen; gen = ++counter; shaders = null; asked = false
        }
        return gen
    }
    private var asked = false
    /** Les programmes du contexte courant (après [sync]) ; null tant qu'ils se compilent, un par image. Refusés : [GardenRenderer.failed]. */
    fun shaders(r: GardenRenderer): SliceShaders.Set? {
        if (!asked) { asked = true; val g = gen; SliceShaders.build(r.loader) { if (it == null) r.failed = true else if (g == gen) shaders = it } }
        return shaders
    }
}

internal object SliceShaders {
    private const val PREC = """
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
"""
    /** Éclairage commun : lumière principale (avant-droite), soleil bas en contre-jour (liseré, transluminescence, reflets), ciel/sol. */
    private const val LIGHT = """
uniform vec3 uKeyDir; uniform vec3 uKeyCol; uniform vec3 uSunDir; uniform vec3 uSunCol;
uniform vec3 uSkyCol; uniform vec3 uGndCol; uniform vec3 uEye;
uniform vec3 uHaze; uniform vec3 uHazeSun; uniform vec2 uFogK; uniform float uExpo;
vec3 tone(vec3 c) {
    c *= uExpo;
    c = (c * (2.51 * c + 0.03)) / (c * (2.43 * c + 0.59) + 0.14);
    return sqrt(clamp(c, 0.0, 1.0));
}
vec3 fogMix(vec3 c, vec3 wp) {
    vec3 d = wp - uEye; float dist = length(d);
    float f = 1.0 - exp(-max(dist - uFogK.y, 0.0) * uFogK.x);
    float s = max(dot(d / max(dist, 0.001), uSunDir), 0.0);
    s = s * s; s = s * s;
    // (plafonnée : les montagnes du fond gardent une silhouette dans la brume)
    return mix(c, mix(uHaze, uHazeSun, s), clamp(f, 0.0, 0.9));
}
vec3 light(vec3 base, vec3 n, vec3 wp, float ao, vec4 mat, float transl) {
    vec3 v = normalize(uEye - wp);
    float dif = max((dot(n, uKeyDir) + mat.z) / (1.0 + mat.z), 0.0);
    vec3 hemi = mix(uGndCol, uSkyCol, n.y * 0.5 + 0.5);
    float spec = pow(max(dot(n, normalize(uKeyDir + v)), 0.0), mat.x) * mat.y;
    float fr = 1.0 - max(dot(n, v), 0.0);
    float back = max(dot(-v, uSunDir), 0.0);
    float rim = fr * fr * fr * (0.35 + 0.65 * clamp(dot(n, uSunDir) + 0.55, 0.0, 1.0)) * mat.w;
    float sss = transl * (0.22 + 1.5 * back * back) * (0.55 + 0.45 * fr);
    float sspec = pow(max(dot(n, normalize(uSunDir + v)), 0.0), mat.x * 0.6 + 4.0) * mat.y * 0.8;
    return base * (uKeyCol * dif * ao + hemi * ao + uSunCol * sss) + uKeyCol * spec * ao + uSunCol * (sspec * ao + rim);
}
"""

    /** Sommets éclairés : maillage -> objet (échelle, attache) -> monde ; vent sur la hauteur (feuillages, herbes). */
    private const val LIT_VS = """
uniform mat4 uVP; uniform mat4 uModel; uniform mat4 uAttach; uniform vec3 uScale; uniform vec2 uUvScale; uniform vec4 uWind;
attribute vec3 aPos; attribute vec3 aNrm; attribute vec2 aUV; attribute vec4 aCol;
varying vec3 vObj; varying vec3 vWp; varying vec3 vN; varying vec2 vUV; varying vec4 vCol;
void main() {
    vec4 o = uAttach * vec4(aPos * uScale, 1.0);
    vObj = o.xyz;
    vec4 w = uModel * o;
    float k = max(w.y - uWind.x, 0.0) * uWind.y;
    w.x += k * (sin(uWind.z * 1.3 + w.x * 0.35 + w.z * 0.21) * 0.6 + sin(uWind.z * 2.9 + w.z * 0.7 + w.x) * 0.25);
    w.z += k * sin(uWind.z * 1.1 + w.x * 0.3) * 0.3;
    vWp = w.xyz;
    vN = mat3(uModel) * (mat3(uAttach) * (aNrm / uScale));
    vUV = aUV * uUvScale;
    vCol = aCol;
    gl_Position = uVP * w;
}
"""
    private const val LIT_FS = """
uniform sampler2D uTex; uniform vec4 uTint; uniform vec4 uMat; uniform float uTransl; uniform float uEmis; uniform float uBack;
#ifdef CUT
uniform vec4 uClip0; uniform vec4 uClip1; uniform vec4 uNode; uniform float uAlphaRef;
#endif
varying vec3 vObj; varying vec3 vWp; varying vec3 vN; varying vec2 vUV; varying vec4 vCol;
void main() {
#ifdef CUT
    if (dot(uClip0.xyz, vObj) + uClip0.w > 0.0) discard;
    if (dot(uClip1.xyz, vObj) + uClip1.w > 0.0) discard;
    vec4 t = texture2D(uTex, vUV);
    if (t.a < uAlphaRef) discard;
    vec3 tc = t.rgb / max(t.a, 0.004);
#else
    vec3 tc = texture2D(uTex, vUV).rgb;
#endif
    vec3 base = tc * vCol.rgb * uTint.rgb;
    base *= base;
#ifdef CUT
    if (uNode.z > 0.5) {
        float q = (vObj.y - uNode.y) / uNode.x;
        float d = abs(q - floor(q + 0.5)) * uNode.x;
        base *= mix(0.28, 1.0, smoothstep(0.004, 0.022, d));
        base += vec3(0.06, 0.07, 0.015) * (1.0 - smoothstep(0.022, 0.05, d)) * smoothstep(0.004, 0.022, d);
    }
#endif
    vec3 n = normalize(vN);
    float dk = 1.0;
    if (!gl_FrontFacing) { if (uBack >= 0.0) n = -n; dk = abs(uBack); }
    vec3 c = light(base, n, vWp, vCol.a, uMat, uTransl) * dk + base * uEmis;
    c = fogMix(tone(c), vWp);
    gl_FragColor = vec4(c * uTint.a, uTint.a);
}
"""

    /** Face de coupe : un quadrilatère posé dans le plan de coupe ; le profil de l'objet (texture) dit ce qui est dedans. */
    private const val CAP_VS = """
uniform mat4 uVP; uniform mat4 uModel; uniform vec3 uCapC; uniform vec3 uCapU; uniform vec3 uCapV; uniform vec3 uCapN;
attribute vec3 aPos;
varying vec3 vObj; varying vec3 vWp; varying vec2 vQ; varying vec3 vN;
void main() {
    vec3 o = uCapC + aPos.x * uCapU + aPos.y * uCapV;
    vObj = o;
    vQ = aPos.xy * vec2(length(uCapU), length(uCapV));
    vec4 w = uModel * vec4(o, 1.0);
    vWp = w.xyz;
    vN = mat3(uModel) * uCapN;
    gl_Position = uVP * w;
}
"""
    private const val CAP_FS = """
uniform vec4 uClip0; uniform vec4 uClip1; uniform vec3 uScale; uniform sampler2D uProf; uniform vec3 uProfP;
uniform float uKind; uniform vec4 uNode; uniform float uSeed; uniform float uFresh; uniform float uEdge; uniform float uEmber;
varying vec3 vObj; varying vec3 vWp; varying vec2 vQ; varying vec3 vN;
float h2(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453); }
float n2(vec2 p) {
    vec2 i = floor(p); vec2 f = fract(p); f = f * f * (3.0 - 2.0 * f);
    return mix(mix(h2(i), h2(i + vec2(1.0, 0.0)), f.x), mix(h2(i + vec2(0.0, 1.0)), h2(i + vec2(1.0, 1.0)), f.x), f.y);
}
float band(float x, float a, float b, float s) { return smoothstep(a - s, a + s, x) * (1.0 - smoothstep(b - s, b + s, x)); }
void main() {
    if (dot(uClip0.xyz, vObj) + uClip0.w > 0.002) discard;
    if (dot(uClip1.xyz, vObj) + uClip1.w > 0.002) discard;
    vec3 m = vObj / uScale;
    float y01 = (m.y - uProfP.y) / (uProfP.z - uProfP.y);
    if (y01 < 0.0 || y01 > 1.0) discard;
    float R = texture2D(uProf, vec2(y01, uProfP.x)).r;
    float rad = length(m.xz);
    float rd = rad / max(R, 0.002);
    if (rd > uEdge) discard;
    rd /= uEdge;
    float ang = atan(m.z, m.x);
    vec3 col; vec4 mat = vec4(70.0, 0.55, 0.5, 0.3); float sss = 0.0;
    if (uKind < 0.5) {
        // bois : écorce, cambium vert, cernes ondulés, cœur plus foncé, moelle, fibres
        float nz = n2(vec2(ang * 1.6 + uSeed * 7.0, m.y * 4.0)) - 0.5;
        float r2 = rd + nz * 0.07;
        float ring = fract(r2 * 6.5 + uSeed * 3.0);
        float line = smoothstep(0.70, 0.92, ring) * (1.0 - smoothstep(0.92, 1.0, ring));
        col = mix(vec3(0.95, 0.80, 0.56), vec3(0.78, 0.55, 0.32), (1.0 - smoothstep(0.0, 0.65, rd)) * 0.75);
        col = mix(col, vec3(0.58, 0.36, 0.19), line * 0.75);
        col = mix(vec3(0.40, 0.24, 0.12), col, smoothstep(0.035, 0.09, rd));
        col = mix(col, vec3(0.62, 0.70, 0.30), band(rd, 0.84, 0.885, 0.01));
        col = mix(col, vec3(0.34, 0.22, 0.14) * (0.8 + 0.4 * n2(vec2(ang * 9.0, m.y * 30.0))), smoothstep(0.88, 0.9, rd));
        col *= 0.9 + 0.1 * n2(vQ * vec2(90.0, 14.0));
        mat = vec4(24.0, 0.10, 0.35, 0.25);
    } else if (uKind < 1.5) {
        // bambou : paroi crème, creux sombre (ou cloison pleine sur un nœud), peau verte
        float q = (vObj.y - uNode.y) / uNode.x;
        float dn = abs(q - floor(q + 0.5)) * uNode.x;
        float wall = smoothstep(0.66, 0.70, rd);
        vec3 hole = mix(vec3(0.10, 0.12, 0.04), vec3(0.55, 0.52, 0.30), smoothstep(0.25, 0.70, rd) * smoothstep(0.25, 0.70, rd));
        vec3 w2 = vec3(0.93, 0.89, 0.66) * (0.9 + 0.1 * n2(vec2(ang * 30.0, rd * 40.0)));
        col = mix(hole, w2, wall);
        if (dn < 0.035) col = mix(vec3(0.90, 0.86, 0.62), vec3(0.78, 0.74, 0.46), smoothstep(0.0, 0.7, rd)) * (0.92 + 0.08 * n2(vQ * 60.0));
        col = mix(col, vec3(0.42, 0.62, 0.18), smoothstep(0.93, 0.96, rd));
        mat = vec4(30.0, 0.18, 0.4, 0.2);
    } else if (uKind < 3.5) {
        // pomme (2) / poire (3) : peau, chair crème veloutée, cœur, pépins
        bool pear = uKind > 2.5;
        vec3 skin = pear ? vec3(0.72, 0.74, 0.22) : vec3(0.80, 0.10, 0.08);
        vec3 flesh = pear ? vec3(0.98, 0.95, 0.80) : vec3(0.99, 0.95, 0.78);
        col = mix(flesh, flesh * vec3(0.94, 1.0, 0.86), smoothstep(0.6, 0.95, rd));
        col *= 0.94 + 0.06 * n2(vQ * 70.0);
        if (pear) col *= 0.96 + 0.04 * step(0.82, n2(vQ * 140.0));
        float cy = pear ? -0.30 : 0.0;
        float core = length(vec2(rad / 0.30, (m.y - cy) / 0.52));
        col = mix(col, vec3(0.97, 0.90, 0.68), (1.0 - smoothstep(0.9, 1.0, core)) * 0.6);
        col = mix(col, vec3(0.78, 0.82, 0.48), band(core, 0.97, 1.03, 0.02) * 0.6);
        for (int i = 0; i < 5; i++) {
            float a = float(i) * 1.2566 + 0.4;
            vec3 sc = vec3(cos(a) * 0.15, cy + 0.06, sin(a) * 0.15);
            vec3 dd = m - sc;
            vec3 rdir = vec3(cos(a), 0.0, sin(a));
            float along = dot(dd, rdir); vec3 rest = dd - rdir * along;
            float e = length(vec3(along / 0.055, rest.y / 0.12, length(rest.xz) / 0.045));
            col = mix(col, mix(vec3(0.22, 0.11, 0.05), vec3(0.50, 0.28, 0.12), smoothstep(0.2, 1.0, e)), 1.0 - smoothstep(0.85, 1.0, e));
            float pocket = length(vec3(along / 0.09, rest.y / 0.18, length(rest.xz) / 0.07));
            col = mix(col, col * vec3(0.93, 0.90, 0.80), (1.0 - smoothstep(0.9, 1.0, pocket)) * 0.5);
        }
        col = mix(col, skin, smoothstep(0.955, 0.975, rd));
        mat = vec4(60.0, 0.22, 0.55, 0.25); sss = 0.30;
    } else if (uKind < 5.5) {
        // orange (4) / citron (5) : zeste, albédo blanc, quartiers avec membranes, vésicules de jus
        bool lemon = uKind > 4.5;
        vec3 peel = lemon ? vec3(0.98, 0.84, 0.16) : vec3(0.98, 0.50, 0.06);
        vec3 pulp = lemon ? vec3(1.0, 0.93, 0.42) : vec3(1.0, 0.60, 0.10);
        float nseg = lemon ? 9.0 : 11.0;
        float sa = ang / 6.2832 * nseg + uSeed * 3.0;
        float sf = fract(sa);
        float memb = 1.0 - smoothstep(0.0, 0.05, min(sf, 1.0 - sf) * (0.3 + rd));
        float ves = n2(vec2(sa * 6.0, rd * 26.0)) * 0.6 + n2(vec2(sa * 14.0, rd * 60.0)) * 0.4;
        col = pulp * (0.80 + 0.32 * ves);
        col = mix(col, vec3(1.0, 0.95, 0.82), memb * smoothstep(0.08, 0.2, rd));
        col = mix(vec3(1.0, 0.96, 0.86), col, smoothstep(0.07, 0.13, rd));
        col = mix(col, vec3(1.0, 0.96, 0.84), smoothstep(0.82, 0.86, rd));
        col = mix(col, peel, smoothstep(0.92, 0.95, rd));
        if (lemon) {
            float sd = length(vec2((rd - 0.3) / 0.07, (fract(sa + 0.5) - 0.5) / 0.12));
            col = mix(col, vec3(0.98, 0.95, 0.78), (1.0 - smoothstep(0.8, 1.0, sd)) * step(0.5, h2(vec2(floor(sa + 0.5), 3.0))));
        }
        mat = vec4(70.0, 0.28, 0.55, 0.3); sss = 0.45;
    } else if (uKind < 6.5) {
        // pastèque : écorce rayée, blanc, chair rouge granuleuse, pépins noirs en couronne
        col = mix(vec3(0.97, 0.42, 0.40), vec3(0.93, 0.15, 0.17), 1.0 - smoothstep(0.62, 0.86, rd));
        col *= 0.88 + 0.16 * n2(vQ * 55.0);
        vec3 e = vec3(m.x, m.y / 1.32, m.z);
        float er = length(e);
        float sa = ang / 6.2832 * 13.0;
        vec2 cell = vec2(floor(sa), floor(m.y * 3.2));
        vec2 fc = vec2(fract(sa), fract(m.y * 3.2)) - 0.5;
        vec2 jit = vec2(h2(cell) - 0.5, h2(cell + 7.1) - 0.5) * 0.35;
        float sd = length(vec2((fc.x - jit.x) / 0.16, (fc.y - jit.y) / 0.30));
        float shell = abs(er - 0.58 - (h2(cell + 3.3) - 0.5) * 0.08);
        float seed = (1.0 - smoothstep(0.75, 1.0, sd)) * (1.0 - smoothstep(0.035, 0.06, shell)) * step(0.25, h2(cell + 1.7));
        col = mix(col, vec3(0.07, 0.05, 0.04), seed);
        col = mix(col, vec3(0.95, 0.96, 0.82), smoothstep(0.85, 0.88, rd));
        col = mix(col, vec3(0.55, 0.76, 0.34), smoothstep(0.91, 0.93, rd));
        col = mix(col, vec3(0.10, 0.30, 0.08), smoothstep(0.955, 0.97, rd));
        mat = vec4(60.0, 0.24, 0.55, 0.3); sss = 0.40;
    } else if (uKind < 7.5) {
        // fraise : bord rouge, cœur pâle, nervures blanches qui rayonnent
        col = mix(vec3(0.97, 0.66, 0.64), vec3(0.88, 0.10, 0.14), smoothstep(0.2, 0.8, rd));
        col = mix(vec3(1.0, 0.86, 0.82), col, smoothstep(0.05, 0.22, rd));
        float st = sin(ang * 16.0 + n2(vec2(ang * 3.0, rd * 5.0)) * 3.0);
        col = mix(col, vec3(1.0, 0.78, 0.76), smoothstep(0.85, 1.0, st) * smoothstep(0.25, 0.5, rd) * (1.0 - smoothstep(0.7, 0.85, rd)) * 0.6);
        col *= 0.9 + 0.12 * n2(vQ * 60.0);
        col = mix(col, vec3(0.80, 0.05, 0.08), smoothstep(0.93, 0.96, rd));
        mat = vec4(60.0, 0.24, 0.55, 0.3); sss = 0.45;
    } else {
        // nid : alvéoles de cire pleines de miel, coque de paille
        vec2 p = vQ * 9.0;
        vec2 r = vec2(1.0, 1.732);
        vec2 a = mod(p, r) - r * 0.5; vec2 b = mod(p - r * 0.5, r) - r * 0.5;
        vec2 gv = dot(a, a) < dot(b, b) ? a : b;
        vec2 id = p - gv;
        float hx = max(abs(gv.x) * 0.866 + abs(gv.y) * 0.5, abs(gv.y));
        float wall = smoothstep(0.36, 0.44, hx);
        vec3 honey = mix(vec3(1.0, 0.62, 0.08), vec3(0.85, 0.40, 0.04), smoothstep(0.0, 0.4, hx)) * (h2(id) > 0.15 ? 1.0 : 0.45);
        col = mix(honey, vec3(1.0, 0.86, 0.45), wall);
        col = mix(col, vec3(0.70, 0.50, 0.22) * (0.85 + 0.3 * n2(vec2(ang * 20.0, rd * 30.0))), smoothstep(0.86, 0.9, rd));
        mat = vec4(80.0, 0.35, 0.5, 0.3); sss = 0.5;
    }
    vec3 base = col * col;
    vec3 n = normalize(vN);
    vec3 c = light(base, n, vWp, 1.0, mat, sss);
    c += base * uKeyCol * sss * smoothstep(0.55, 0.95, rd) * 0.6;
    c += vec3(1.0, 0.95, 0.85) * uFresh * 0.45;
    if (uEmber > 0.0) {
        // Épée de feu : le bord de la coupe rougeoie (braises qui palpitent), un liseré à peine roussi, puis tout refroidit
        float rim = smoothstep(0.58, 0.97, rd);
        float spots = 0.55 + 0.9 * n2(vec2(ang * 7.0 + uSeed * 13.0, rd * 9.0 + uEmber * 3.0));
        c = mix(c, c * vec3(0.62, 0.46, 0.38), smoothstep(0.90, 1.0, rd) * uEmber * 0.55);
        c += vec3(1.0, 0.40, 0.07) * (rim * spots * 2.2 + 0.14) * uEmber * uEmber;
    }
    gl_FragColor = vec4(fogMix(tone(c), vWp), 1.0);
}
"""

    /** Gravier ratissé : sillons parallèles, cercles autour des rochers ; relief calculé au pixel, atténué au loin (pas de moiré). */
    private const val GRAVEL_FS = """
uniform sampler2D uTex; uniform vec4 uRocks[5];
varying vec3 vObj; varying vec3 vWp; varying vec3 vN; varying vec2 vUV; varying vec4 vCol;
void main() {
    vec2 p = vWp.xz;
    float best = 99.0; vec2 dir = vec2(0.0, 1.0);
    for (int i = 0; i < 5; i++) {
        vec2 d = p - uRocks[i].xy;
        float l = length(d);
        float e = l - uRocks[i].z;
        if (e < best) { best = e; dir = d / max(l, 0.001); }
    }
    float ringZone = step(best, 0.95);
    float phase = mix(p.y, best, ringZone);
    vec2 g = mix(vec2(0.0, 1.0), dir, ringZone);
    float k = 6.2832 / 0.13;
    float dist = length(vWp - uEye);
    float amp = 1.0 - smoothstep(5.0, 20.0, dist);
    float s = sin(phase * k);
    float c0 = cos(phase * k) * 0.55 * amp;
    vec3 n = normalize(vec3(-g.x * c0, 1.0, -g.y * c0));
    vec3 tx = texture2D(uTex, vUV).rgb;
    vec3 base = vec3(0.86, 0.82, 0.74) * tx * vCol.rgb * (1.0 - 0.10 * amp * (1.0 - s) * 0.5);
    base *= base;
    vec3 c = light(base, n, vWp, vCol.a, vec4(20.0, 0.05, 0.2, 0.0), 0.0);
    gl_FragColor = vec4(fogMix(tone(c), vWp), 1.0);
}
"""

    /** Étang : reflet du ciel (même texture que le ciel), vaguelettes, éclat du soleil, berges plus sombres. */
    private const val WATER_FS = """
uniform sampler2D uSky; uniform float uTime;
varying vec3 vObj; varying vec3 vWp; varying vec3 vN; varying vec2 vUV; varying vec4 vCol;
vec2 skyUV(vec3 d) {
    float az = atan(d.x, -d.z);
    float el = asin(clamp(d.y, -1.0, 1.0));
    return vec2(az / 3.4907 + 0.5, (1.2217 - el) / 1.3265);
}
void main() {
    vec2 p = vWp.xz;
    vec2 g = vec2(cos(p.x * 2.1 + uTime * 1.3) + 0.6 * cos(p.x * 3.7 - p.y * 2.3 + uTime * 1.9),
                  cos(p.y * 2.7 - uTime * 1.1) + 0.5 * cos(p.y * 4.1 + p.x * 1.7 + uTime * 2.3)) * 0.03;
    vec3 n = normalize(vec3(g.x, 1.0, g.y));
    vec3 v = normalize(uEye - vWp);
    vec3 r = reflect(-v, n);
    vec3 refl = texture2D(uSky, skyUV(r)).rgb;
    float fr = 0.04 + 0.96 * pow(1.0 - max(dot(n, v), 0.0), 5.0);
    vec3 deep = vec3(0.12, 0.22, 0.21);
    vec3 c = mix(deep, refl * 0.92, clamp(fr * 1.1, 0.0, 1.0));
    c += vec3(1.0, 0.85, 0.6) * pow(max(dot(r, uSunDir), 0.0), 400.0) * 1.6;
    c *= mix(0.55, 1.0, vCol.a);
    gl_FragColor = vec4(fogMix(c, vWp), 1.0);
}
"""

    /** Ciel : dôme centré sur l'œil, texture précalculée (dégradé, halo, nuages) + disque du soleil + tramage anti-bandes. */
    private const val SKY_VS = """
uniform mat4 uVP; uniform vec3 uEye;
attribute vec3 aPos;
varying vec3 vDir;
void main() {
    vDir = aPos;
    vec4 p = uVP * vec4(uEye + aPos * 300.0, 1.0);
    gl_Position = vec4(p.xy, p.w * 0.99995, p.w);
}
"""
    private const val SKY_FS = """
uniform sampler2D uSky; uniform vec3 uSunDir;
varying vec3 vDir;
vec2 skyUV(vec3 d) {
    float az = atan(d.x, -d.z);
    float el = asin(clamp(d.y, -1.0, 1.0));
    return vec2(az / 3.4907 + 0.5, (1.2217 - el) / 1.3265);
}
void main() {
    vec3 d = normalize(vDir);
    vec3 c = texture2D(uSky, skyUV(d)).rgb;
    float s = max(dot(d, uSunDir), 0.0);
    c += vec3(1.0, 0.90, 0.72) * smoothstep(0.99955, 0.99975, s);
    c += vec3(1.0, 0.80, 0.55) * pow(s, 700.0) * 0.5;
    c += (fract(sin(dot(gl_FragCoord.xy, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    gl_FragColor = vec4(c, 1.0);
}
"""

    private const val FX_VS = """
uniform mat4 uVP;
attribute vec3 aPos; attribute vec3 aNrm; attribute vec2 aUV; attribute vec4 aCol; attribute float aKind;
varying vec3 vWp; varying vec3 vN; varying vec2 vUV; varying vec4 vCol; varying float vKind;
void main() {
    vWp = aPos; vN = aNrm; vUV = aUV; vCol = aCol; vKind = aKind;
    gl_Position = uVP * vec4(aPos, 1.0);
}
"""
    private const val FX_FS = """
uniform sampler2D uTex; uniform vec3 uCamF;
varying vec3 vWp; varying vec3 vN; varying vec2 vUV; varying vec4 vCol; varying float vKind;
void main() {
    if (vKind < 0.5) {
        vec4 t = texture2D(uTex, vUV);
        if (t.a < 0.45) discard;
        vec3 base = t.rgb / t.a * vCol.rgb; base *= base;
        vec3 n = normalize(vN); if (!gl_FrontFacing) n = -n;
        vec3 c = light(base, n, vWp, 1.0, vec4(18.0, 0.2, 0.45, 0.5), 0.6);
        gl_FragColor = vec4(fogMix(tone(c), vWp) * vCol.a, vCol.a);
    } else if (vKind < 1.5) {
        vec2 q = vUV * 2.0 - 1.0; float r2 = dot(q, q);
        if (r2 > 1.0) discard;
        vec3 a = normalize(vN); vec3 b = normalize(cross(uCamF, a));
        vec3 n = normalize(q.x * a + q.y * b + sqrt(1.0 - r2) * uCamF);
        vec3 base = vCol.rgb * vCol.rgb;
        vec3 c = light(base, n, vWp, 1.0, vec4(80.0, 0.9, 0.6, 0.6), 0.9);
        gl_FragColor = vec4(fogMix(tone(c), vWp), 1.0);
    } else if (vKind < 2.5) {
        vec4 t = texture2D(uTex, vUV);
        gl_FragColor = vec4(t.rgb * vCol.rgb * vCol.a, 0.0);
    } else {
        vec4 t = texture2D(uTex, vUV);
        float a = t.a * vCol.a;
        gl_FragColor = vec4(t.rgb / max(t.a, 0.004) * vCol.rgb * a, a);
    }
}
"""

    class Set(val lit: SProg, val cut: SProg, val cap: SProg, val gravel: SProg, val water: SProg, val sky: SProg, val fx: SProg)

    /** Compile tous les programmes, un pas chacun ; [done] reçoit null si l'un d'eux échoue (l'écran de jeu revient alors au menu). */
    fun build(loader: com.goodbrainrot.app.ui.GlLoader, done: (Set?) -> Unit) {
        val srcs = listOf(LIT_VS to PREC + LIGHT + LIT_FS, LIT_VS to "#define CUT\n" + PREC + LIGHT + LIT_FS, CAP_VS to PREC + LIGHT + CAP_FS, LIT_VS to PREC + LIGHT + GRAVEL_FS,
            LIT_VS to PREC + LIGHT + WATER_FS, SKY_VS to PREC + SKY_FS, FX_VS to PREC + LIGHT + FX_FS)
        val p = arrayOfNulls<SProg>(srcs.size)
        for ((i, s) in srcs.withIndex()) loader.add { p[i] = link(s.first, s.second)?.let { SProg(it) } }
        loader.add { done(if (p.any { it == null }) null else Set(p[0]!!, p[1]!!, p[2]!!, p[3]!!, p[4]!!, p[5]!!, p[6]!!)) }
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type); GLES20.glShaderSource(s, src); GLES20.glCompileShader(s)
        val ok = IntArray(1); GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            android.util.Log.e("SliceGl", "shader compile failed: " + GLES20.glGetShaderInfoLog(s))
            GLES20.glDeleteShader(s); return 0
        }
        return s
    }
    private fun link(vsSrc: String, fsSrc: String): Int? {
        val v = compile(GLES20.GL_VERTEX_SHADER, vsSrc); val f = compile(GLES20.GL_FRAGMENT_SHADER, fsSrc)
        if (v == 0 || f == 0) return null
        val p = GLES20.glCreateProgram(); GLES20.glAttachShader(p, v); GLES20.glAttachShader(p, f)
        GLES20.glBindAttribLocation(p, 0, "aPos"); GLES20.glBindAttribLocation(p, 1, "aNrm"); GLES20.glBindAttribLocation(p, 2, "aUV")
        GLES20.glBindAttribLocation(p, 3, "aCol"); GLES20.glBindAttribLocation(p, 4, "aKind")
        GLES20.glLinkProgram(p)
        val ok = IntArray(1); GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        GLES20.glDeleteShader(v); GLES20.glDeleteShader(f)
        if (ok[0] == 0) {
            android.util.Log.e("SliceGl", "program link failed: " + GLES20.glGetProgramInfoLog(p))
            GLES20.glDeleteProgram(p); return null
        }
        return p
    }
}
