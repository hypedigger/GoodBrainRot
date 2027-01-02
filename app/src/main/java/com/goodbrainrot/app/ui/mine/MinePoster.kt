package com.goodbrainrot.app.ui.mine

import android.content.res.Resources
import android.graphics.Bitmap
import android.opengl.GLES30
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.title.PosterArt
import com.goodbrainrot.app.ui.title.PosterGl
import com.goodbrainrot.app.ui.title.PosterGl.f1
import com.goodbrainrot.app.ui.title.PosterGl.f2
import com.goodbrainrot.app.ui.title.PosterGl.f4
import com.goodbrainrot.app.ui.title.PosterGl.i
import com.goodbrainrot.app.ui.title.PosterTime
import java.util.Random
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// ===========================================================================
// L'affiche de « Mine de rien » : le nom du jeu est percé dans la paroi, l'or brille derrière. On touche : la pioche prend son
// élan, frappe, la roche se fend depuis le point d'impact, les morceaux tombent, et le jeu est derrière.
// ===========================================================================
internal class MinePoster : PosterArt() {
    override val reveal = 1.02f
    override val gone = 2.25f
    private var land = false; private var bg: Bitmap? = null; private var tool: Bitmap? = null; private var name: Bitmap? = null
    override fun load(res: Resources, land: Boolean, title: String) {
        this.land = land; bg = PosterGl.image(res, if (land) R.drawable.po_mine_land else R.drawable.po_mine); tool = PosterGl.image(res, R.drawable.po_mine_pick); name = PosterGl.title(res, R.font.title_stone, title, if (land) 1100 else 1000, most = 1.5f)
    }
    private var wall = 0; private var rays = 0; private var sprite = 0; private var shard = 0; private var gold = 0; private var tBg = 0; private var tTool = 0; private var tName = 0; private var tRay = IntArray(4); private var scene = IntArray(4); private var vbo = 0; private var count = 0; private var asp = 1f
    private val cover = FloatArray(4); private val box = FloatArray(4); private var hx = 0f; private var hy = 0f; private var toolAsp = 1f

    override fun create(w: Int, h: Int) {
        val b = bg!!; val n = name!!; val p = tool!!; asp = w / h.toFloat(); tBg = PosterGl.texture(b); tName = PosterGl.texture(n); tTool = PosterGl.texture(p); toolAsp = p.width / p.height.toFloat()
        // l'image couvre l'écran ; on garde le bas (rails, lanterne) plutôt que le haut
        val ia = b.width / b.height.toFloat(); if (asp > ia) { val k = ia / asp; cover[0] = 1f; cover[1] = k; cover[2] = 0f; cover[3] = (1f - k) * 0.62f } else { val k = asp / ia; cover[0] = k; cover[1] = 1f; cover[2] = (1f - k) * 0.5f; cover[3] = 0f }
        // le titre : au milieu de la paroi
        var tw = if (land) 0.56f else min(0.94f, 0.50f / asp); var th = tw * asp * n.height / n.width; if (land && th > 0.46f) { tw *= 0.46f / th; th = 0.46f }; box[0] = 0.5f; box[1] = if (land) 0.375f else 0.385f; box[2] = tw / 2f; box[3] = th / 2f
        hx = 0f; hy = 1f - 2f * (box[1] + box[3] * (if (land) 0.80f else 1.15f))
        wall = PosterGl.program(PosterGl.FULL, WALL); rays = PosterGl.program(PosterGl.FULL, RAYS); sprite = PosterGl.program(SPRITE_V, SPRITE_F); shard = PosterGl.program(SHARD_V, SHARD_F); gold = PosterGl.program(PosterGl.FULL, GOLD)
        tRay = PosterGl.target(max(1, w / 4), max(1, h / 4)); scene = PosterGl.target(w, h); crack()
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, tRay[1]); GLES30.glViewport(0, 0, tRay[2], tRay[3]); GLES30.glDisable(GLES30.GL_BLEND); GLES30.glUseProgram(rays); PosterGl.bind(0, tName); i(rays, "sName", 0); f4(rays, "uBox", box); f1(rays, "uAsp", asp); PosterGl.quad(); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    /** La paroi en morceaux : des cellules, petites près du choc, grandes au loin. */
    private fun crack() {
        val r = Random(41); val far = hypot(asp.toDouble(), 1.0).toFloat() * 1.15f; val seeds = ArrayList<FloatArray>()
        while (seeds.size < 120) { val a = r.nextFloat() * 6.2832f; val d = far * (0.03f + 0.97f * r.nextFloat().toDouble().pow(0.85).toFloat()); val x = hx + d * cos(a); val y = hy + d * sin(a); if (x > -asp && x < asp && y > -1f && y < 1f) seeds.add(floatArrayOf(x, y)) }
        val out = ArrayList<Float>()
        for (s in seeds) {
            var poly = listOf(floatArrayOf(-asp, -1f), floatArrayOf(asp, -1f), floatArrayOf(asp, 1f), floatArrayOf(-asp, 1f))
            for (o in seeds) { if (o === s) continue; val mx = (s[0] + o[0]) / 2f; val my = (s[1] + o[1]) / 2f; val nx = o[0] - s[0]; val ny = o[1] - s[1]; val next = ArrayList<FloatArray>(poly.size + 1)
                for (i in poly.indices) { val a = poly[i]; val b = poly[(i + 1) % poly.size]; val da = (a[0] - mx) * nx + (a[1] - my) * ny; val db = (b[0] - mx) * nx + (b[1] - my) * ny; if (da <= 0f) next.add(a); if ((da < 0f) != (db < 0f) && da != 0f && db != 0f) { val k = da / (da - db); next.add(floatArrayOf(a[0] + (b[0] - a[0]) * k, a[1] + (b[1] - a[1]) * k)) } }; poly = next; if (poly.size < 3) break }
            if (poly.size < 3) continue
            val cx = poly.sumOf { it[0].toDouble() }.toFloat() / poly.size; val cy = poly.sumOf { it[1].toDouble() }.toFloat() / poly.size; val dist = hypot(cx - hx, cy - hy); val q = floatArrayOf(r.nextFloat(), r.nextFloat(), r.nextFloat()); val deep = 0.05f + 0.09f * r.nextFloat()
            fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) { for (f in floatArrayOf(x, y, z, cx, cy, dist, nx, ny, nz, q[0], q[1], q[2])) out.add(f) }
            for (i in 1 until poly.size - 1) for (k in intArrayOf(0, i, i + 1)) v(poly[k][0], poly[k][1], 0f, 0f, 0f, 1f)
            for (i in poly.indices) { val a = poly[i]; val b = poly[(i + 1) % poly.size]; val l = max(1e-5f, hypot(b[0] - a[0], b[1] - a[1])); val nx = (b[1] - a[1]) / l; val ny = -(b[0] - a[0]) / l; val k = 0.86f
                val ax = cx + (a[0] - cx) * k; val ay = cy + (a[1] - cy) * k; val bx = cx + (b[0] - cx) * k; val by = cy + (b[1] - cy) * k
                v(a[0], a[1], 0f, nx, ny, -0.3f); v(b[0], b[1], 0f, nx, ny, -0.3f); v(bx, by, -deep, nx, ny, -0.3f); v(a[0], a[1], 0f, nx, ny, -0.3f); v(bx, by, -deep, nx, ny, -0.3f); v(ax, ay, -deep, nx, ny, -0.3f) }
        }
        val a = out.toFloatArray(); count = a.size / 12; val id = IntArray(1); GLES30.glGenBuffers(1, id, 0); vbo = id[0]; GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo); GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, a.size * 4, PosterGl.floats(a), GLES30.GL_STATIC_DRAW); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
    }

    override fun draw(p: PosterTime, w: Int, h: Int) {
        val g = p.go; val broken = g >= HIT; GLES30.glDisable(GLES30.GL_DEPTH_TEST); GLES30.glDisable(GLES30.GL_BLEND)
        if (broken) { GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, scene[1]); GLES30.glViewport(0, 0, w, h) }
        // la paroi, son titre, ses lumières
        GLES30.glUseProgram(wall); PosterGl.bind(0, tBg); PosterGl.bind(1, tName); PosterGl.bind(2, tRay[0]); i(wall, "sBg", 0); i(wall, "sName", 1); i(wall, "sRay", 2); f4(wall, "uCover", cover); f4(wall, "uBox", box); f1(wall, "uT", p.t); f1(wall, "uAsp", asp); f1(wall, "uGo", max(0f, g)); f1(wall, "uCome", min(1f, p.t / 0.7f))
        if (land) f2(wall, "uLamp", 0.108f, 0.87f) else f2(wall, "uLamp", 0.094f, 0.835f); PosterGl.quad()
        val shake = if (broken) 0.018f * (1f - (g - HIT) / 0.75f).coerceIn(0f, 1f) else 0f; val sx = shake * sin(g * 91f); val sy = shake * sin(g * 73f + 1f)
        if (broken) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, w, h)
            GLES30.glUseProgram(gold); f1(gold, "uT", p.t); f1(gold, "uGo", g); f1(gold, "uAsp", asp); f2(gold, "uHit", hx / asp * 0.5f + 0.5f, 0.5f - hy * 0.5f); PosterGl.quad()
            GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glUseProgram(shard); PosterGl.bind(0, scene[0]); i(shard, "sScene", 0); f1(shard, "uGo", g - HIT); f1(shard, "uAsp", asp); f2(shard, "uShake", sx, sy); f2(shard, "uHit", hx, hy)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo); for ((k, n, o) in LAY) { GLES30.glEnableVertexAttribArray(k); GLES30.glVertexAttribPointer(k, n, GLES30.GL_FLOAT, false, 48, o) }
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, count); for (k in 1..3) GLES30.glDisableVertexAttribArray(k); GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0); GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        }
        pick(p, g)
    }

    /** La pioche : posée contre la paroi ; elle se lève, s'arme, frappe de sa pointe, rebondit et retombe. */
    private fun pick(p: PosterTime, g: Float) {
        val unit = min(1f, asp); val tall = (if (land) 0.86f else 0.50f * (asp / 0.4615f).coerceAtMost(1.15f)); val kx0 = if (land) asp * 0.80f else -0.30f * asp; val ky0 = if (land) -0.90f else -0.775f
        // les mains, à l'instant du choc : la pointe claire, à droite, est sur la fissure
        val a1 = 0.60f; val s1 = 1.28f; val tipX = tall * toolAsp * 0.45f; val tipY = tall * 0.76f; val hitX = hx - (tipX * cos(a1) + tipY * sin(a1)) * s1; val hitY = hy - (tipY * cos(a1) - tipX * sin(a1)) * s1
        val up = ease((g / 0.24f).coerceIn(0f, 1f)); val down = ((g - 0.24f) / (HIT - 0.24f)).coerceIn(0f, 1f).let { it * it }; val back = ((g - HIT) / 0.12f).coerceIn(0f, 1f); val fall = max(0f, g - HIT - 0.14f)
        val rest = -0.33f + 0.006f * sin(p.t * 1.1f); val a = if (g < 0f) rest else rest + (-0.95f - rest) * up + (a1 + 0.95f) * down - 0.20f * sin(back * 1.57f) - fall * 1.8f; val s = 1f + (s1 - 1f) * (if (g < 0f) 0f else up)
        val x = kx0 + (if (g < 0f) 0f else (hitX - kx0) * up) - fall * 0.5f * unit; val y = ky0 + (if (g < 0f) 0f else (hitY - ky0) * up) - 5.5f * fall * fall + 0.25f * fall; if (y < -3.2f) return
        PosterGl.over(); GLES30.glUseProgram(sprite); PosterGl.bind(0, tTool); i(sprite, "sArt", 0); f1(sprite, "uAsp", asp); f4(sprite, "uSize", floatArrayOf(tall * toolAsp * s, tall * s, 0.95f, a)); val lift = if (g < 0f) 0f else up * (1f - down)
        if (g < HIT) { f4(sprite, "uInk", floatArrayOf(0.02f, 0.02f, 0.04f, 0.62f - 0.25f * lift)); f1(sprite, "uSoft", 3.5f + 1.5f * lift); f2(sprite, "uAt", x + 0.03f + 0.10f * lift, y - 0.02f - 0.08f * lift); PosterGl.quad() }
        f4(sprite, "uInk", floatArrayOf(0f, 0f, 0f, 0f)); f1(sprite, "uSoft", -0.4f); f2(sprite, "uAt", x, y); PosterGl.quad(); GLES30.glDisable(GLES30.GL_BLEND)
    }
    private fun ease(x: Float) = x * x * (3f - 2f * x)

    companion object {
        /** L'instant où la pioche touche la roche. */
        const val HIT = 0.42f
        private val LAY = listOf(Triple(0, 3, 0), Triple(1, 3, 12), Triple(2, 3, 24), Triple(3, 3, 36))
        private const val HEAD = "#version 300 es\nprecision highp float; precision highp int; in vec2 uv; out vec4 o;\n"
        /** La lumière qui sort des lettres, calculée une fois : r, les rayons ; g, le halo serré ; b, le halo large. */
        private val RAYS = HEAD + """uniform sampler2D sName; uniform vec4 uBox; uniform float uAsp;
float m(vec2 p, float l){ vec2 q = (p - uBox.xy) / (uBox.zw * 2.0) + 0.5; if (any(lessThan(q, vec2(0.0))) || any(greaterThan(q, vec2(1.0)))) return 0.0; return textureLod(sName, q, l).a; }
void main(){ vec2 c = uBox.xy - vec2(0.0, uBox.w * 3.0); float r = 0.0, k = 0.0; for (int i = 1; i <= 44; i++) { float s = 1.0 + 0.0125 * float(i); float w = pow(1.0 - float(i) / 45.0, 2.0); r += m(c + (uv - c) / s, 1.5) * w; k += w; }
float a = 0.0, b = 0.0; for (int i = 0; i < 40; i++) { float t = float(i) * 2.39996; float d = sqrt((float(i) + 0.5) / 40.0); vec2 e = vec2(cos(t) / uAsp, sin(t)) * d; a += m(uv + e * 0.020, 2.5); b += m(uv + e * 0.085, 4.0); } o = vec4(r / k, a / 40.0, b / 40.0, 1.0); }"""
        private val WALL = HEAD + PosterGl.NOISE + """uniform sampler2D sBg, sName, sRay; uniform vec4 uCover, uBox; uniform float uT, uAsp, uGo, uCome; uniform vec2 uLamp;
float m(vec2 p){ vec2 q = (p - uBox.xy) / (uBox.zw * 2.0) + 0.5; if (any(lessThan(q, vec2(0.0))) || any(greaterThan(q, vec2(1.0)))) return 0.0; return texture(sName, q).a; }
float motes(vec2 p, float n, float sp){ p *= n; p.y += uT * sp; p.x += sin(p.y * 0.7 + uT * 0.3) * 0.25; vec2 i = floor(p), f = fract(p) - 0.5; float h = h1(i); vec2 c = (vec2(h1(i + 3.1), h1(i + 5.7)) - 0.5) * 0.7; float s = 0.018 + 0.05 * h * h; return step(0.45, h) * smoothstep(s, s * 0.2, length(f - c)) * (0.45 + 0.55 * sin(uT * (1.0 + 2.0 * h) + h * 40.0)); }
void main(){ vec2 iu = uCover.xy * uv + uCover.zw; vec3 c = texture(sBg, iu).rgb;
  // la lanterne vacille, les veines d'or respirent
  vec2 l = (iu - uLamp) / uCover.xy * vec2(uAsp, 1.0); float fl = 0.5 + 0.5 * vn(vec2(uT * 3.1, 4.0)) + 0.25 * vn(vec2(uT * 9.0, 1.0)); c *= 1.0 + exp(-dot(l, l) * 16.0) * (fl - 0.72) * 0.85;
  float warm = smoothstep(0.18, 0.55, c.r - c.b); float beat = 0.5 + 0.5 * sin(uT * 1.25 + uv.y * 5.0); c += c * warm * (0.10 + 0.30 * beat);
  vec3 ra = texture(sRay, vec2(uv.x, 1.0 - uv.y)).rgb; vec2 e = uv - (uBox.xy - vec2(0.0, uBox.w * 3.0)); float an = atan(e.x * uAsp, e.y); float sw = 0.55 + 0.75 * vn(vec2(an * 15.0, uT * 0.33)) * (0.8 + 0.4 * vn(vec2(an * 47.0, uT * 0.5)));
  float heat = (0.92 + 0.08 * sin(uT * 2.3)) * uCome + 1.6 * smoothstep(0.0, 0.42, uGo) * step(0.001, uGo); float a = m(uv), dk = 1.0 - 0.45 * clamp(ra.b * 2.2, 0.0, 1.0);
  c = mix(c * dk, c, a); c += (ra.r * 1.55 * sw * vec3(0.95, 0.58, 0.17) + ra.g * vec3(0.62, 0.34, 0.08) + ra.b * vec3(0.34, 0.18, 0.05)) * heat;
  float d = motes(vec2(uv.x * uAsp, uv.y), 16.0, 0.28) + 0.8 * motes(vec2(uv.x * uAsp, uv.y) + 3.3, 27.0, 0.45) + 0.6 * motes(vec2(uv.x * uAsp, uv.y) + 7.7, 9.0, 0.16); c += d * vec3(1.0, 0.74, 0.34) * (0.12 + 1.5 * ra.r + 1.1 * ra.b + 0.5 * warm);
  // les lettres : des trous taillés dans la roche, l'épaisseur visible en haut, et l'or derrière
  float px = uBox.w * 0.040; float ed = clamp(a - m(uv - vec2(0.0, px)) * a, 0.0, 1.0), e2 = clamp(a - m(uv - vec2(0.0, px * 0.45)) * a, 0.0, 1.0); float y = clamp((uv.y - uBox.y) / uBox.w * 0.5 + 0.5, 0.0, 1.0);
  vec3 au = mix(vec3(1.0, 0.975, 0.86), vec3(1.0, 0.755, 0.29), y); au *= 0.94 + 0.10 * vn(uv * vec2(uAsp, 1.0) * 7.0 + vec2(0.0, -uT * 0.35)) + 0.35 * smoothstep(0.0, 0.42, uGo); vec3 ro = mix(vec3(0.24, 0.125, 0.06), vec3(0.10, 0.05, 0.03), e2);
  au = mix(vec3(0.13, 0.075, 0.05), au, uCome); c = mix(c, mix(au, ro, ed * 0.96), a); float lip = clamp(m(uv - vec2(0.0, 0.0024)) - a, 0.0, 1.0); c += lip * vec3(1.0, 0.72, 0.34) * 0.9 * uCome; o = vec4(c, 1.0); }"""
        /** L'or derrière la paroi : plein, puis une poussière qui se dissipe sur le jeu. */
        private val GOLD = HEAD + PosterGl.NOISE + """uniform float uT, uGo, uAsp; uniform vec2 uHit;
void main(){ vec2 p = (uv - uHit) * vec2(uAsp, 1.0); float r = length(p), an = atan(p.y, p.x); float q = 1.0 - smoothstep(1.05, 1.75, uGo); float dust = fbm(vec2(uv.x * uAsp, uv.y + uGo * 0.22) * 3.2); float a = q * smoothstep(0.0, 0.35, q * 1.5 + dust * 0.9 - 0.55);
  float ray = 0.7 + 0.6 * vn(vec2(an * 9.0, uT * 0.8)) * smoothstep(0.0, 0.5, r); vec3 c = mix(vec3(1.0, 0.95, 0.76), vec3(0.98, 0.62, 0.17), smoothstep(0.0, 0.75, r)) * ray; c = mix(c, c * vec3(0.72, 0.55, 0.42), dust * smoothstep(0.9, 1.5, uGo)); o = vec4(c * a, a); }"""
        private const val SHARD_V = """#version 300 es
layout(location=0) in vec3 aPos; layout(location=1) in vec3 aMid; layout(location=2) in vec3 aNor; layout(location=3) in vec3 aRnd; uniform float uGo, uAsp; uniform vec2 uShake, uHit; out vec2 uv; out vec3 nor; out float side; out float fly;
mat3 turn(vec3 a, float t){ a = normalize(a); float s = sin(t), c = cos(t), d = 1.0 - c; return mat3(d*a.x*a.x+c, d*a.x*a.y+s*a.z, d*a.x*a.z-s*a.y, d*a.x*a.y-s*a.z, d*a.y*a.y+c, d*a.y*a.z+s*a.x, d*a.x*a.z+s*a.y, d*a.y*a.z-s*a.x, d*a.z*a.z+c); }
void main(){ float crk = clamp((uGo - aMid.z * 0.17) / 0.10, 0.0, 1.0); float t = max(0.0, uGo - 0.26 - aMid.z * 0.13 - aRnd.x * 0.16); vec3 l = vec3(aPos.xy - aMid.xy, aPos.z); l.xy *= 1.0 - (0.012 + 0.022 * aRnd.y) * crk;
  vec2 away = normalize(aMid.xy - uHit + vec2(0.0001)); mat3 m = turn(vec3(aRnd.y - 0.5 - away.y * 0.9, away.x * 0.9 + aRnd.z - 0.5, (aRnd.x - 0.5) * 0.9), t * (1.6 + 3.4 * aRnd.z)); l = m * l; nor = m * aNor;
  vec3 c = vec3(aMid.xy, 0.0); c.z += 0.012 * crk * aRnd.x + t * (0.55 + 1.05 * aRnd.y); c.xy += away * t * (0.18 + 0.42 * aRnd.x) * exp(-aMid.z * 0.5); c.y -= 3.6 * t * t; c.xy += uShake * (1.0 + aRnd.z); vec3 p = c + l; uv = vec2(aPos.x / uAsp * 0.5 + 0.5, aPos.y * 0.5 + 0.5); side = 1.0 - aNor.z * 1.0; side = aNor.z > 0.5 ? 0.0 : 1.0; fly = t;
  float w = max(0.05, 1.0 - p.z / 2.6); gl_Position = vec4(p.x / uAsp, p.y, -p.z * 0.2 * w, w); }"""
        private const val SHARD_F = """#version 300 es
precision highp float; in vec2 uv; in vec3 nor; in float side; in float fly; out vec4 o; uniform sampler2D sScene;
void main(){ vec3 n = normalize(nor); vec3 c = texture(sScene, uv).rgb; float front = clamp(n.z, 0.0, 1.0), back = clamp(-n.z * 0.6 + n.y * 0.5 + 0.25, 0.0, 1.0); if (side > 0.5) c = mix(vec3(0.16, 0.115, 0.09), vec3(1.0, 0.64, 0.24), 0.22 + 0.55 * back); else { c *= mix(1.0, 0.45 + 0.65 * front, clamp(fly * 5.0, 0.0, 1.0)); if (!gl_FrontFacing) c = vec3(0.20, 0.12, 0.07) + vec3(0.75, 0.46, 0.16) * (0.35 + 0.4 * back); } o = vec4(c, 1.0); }"""
        /** Un objet découpé, posé par le bas de son manche, tourné. */
        private const val SPRITE_V = """#version 300 es
layout(location=0) in vec2 a; out vec2 uv; uniform vec4 uSize; uniform vec2 uAt; uniform float uAsp;
void main(){ uv = vec2(a.x * 0.5 + 0.5, 0.5 - a.y * 0.5); vec2 p = vec2(a.x * 0.5 * uSize.x, (a.y * 0.5 + 0.5) * uSize.y - (1.0 - uSize.z) * uSize.y); float s = sin(-uSize.w), c = cos(-uSize.w); p = vec2(p.x * c - p.y * s, p.x * s + p.y * c) + uAt; gl_Position = vec4(p.x / uAsp, p.y, 0.0, 1.0); }"""
        private const val SPRITE_F = """#version 300 es
precision highp float; in vec2 uv; out vec4 o; uniform sampler2D sArt; uniform vec4 uInk; uniform float uSoft;
void main(){ vec4 c = uSoft > 0.0 ? textureLod(sArt, uv, uSoft) : texture(sArt, uv, uSoft); o = uInk.a > 0.0 ? vec4(uInk.rgb, 1.0) * c.a * uInk.a : c; }"""
    }
}
