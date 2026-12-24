package com.goodbrainrot.app.ui.mascot

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/** Là où part le dessin : OpenGL dans l'appli ([MascotGl]), un simple enregistreur pour l'aperçu sur PC. */
internal interface MascotSink {
    fun program(kind: Int)
    fun mat(name: String, m: FloatArray)
    fun vec(name: String, x: Float, y: Float = 0f, z: Float = 0f, w: Float = 0f)
    /** Couleurs du maillage : rouge, vert, bleu, brillance. */
    fun palette(p: FloatArray)
    fun draw(mesh: String)

    companion object { const val SOLID = 0; const val GLASS = 1; const val SHADOW = 2 }
}

/** Une pièce sculptée autour du corps au repos, qui se déforme avec lui (oreilles, nez, antenne…). */
internal class MascotExtra(val mesh: String, val palette: FloatArray)

/** Ce qu'un jeu lui fait porter : une couleur de peau ([metal] : 0 peau, 1 acier), des pièces, et de quoi flotter ou gonfler. */
internal class Disguise(val skin: FloatArray? = null, val metal: Float = 0f, val extras: Array<MascotExtra> = emptyArray(), val hover: Float = 0f, val puff: Float = 0f)

/** De l'état d'un [Mascot] à ses morceaux posés dans la scène. Ne crée aucun objet pendant le dessin. */
internal class MascotDraw {
    private val body = FloatArray(16); private val m = FloatArray(16); private val a = FloatArray(16); private val b = FloatArray(16)
    private val p0 = FloatArray(3); private val p3 = FloatArray(3); private val dir = FloatArray(3); private val out = FloatArray(3); private val hand = FloatArray(8)
    private val foot = FloatArray(16); private val ankle = FloatArray(3)

    /**
     * Dessine la mascotte debout en (0, 0, 0), haute d'environ 2,2. [vp] : projection × vue ; [eye] : la caméra ;
     * [px] : taille d'un pixel de l'écran dans la scène, à l'endroit de la mascotte ; [fine] : de près, le maillage détaillé.
     * [lamp] : une lampe proche (place, portée, rouge, vert, bleu, force).
     * Pour la placer ailleurs ou la mettre à une autre taille, on déplace la caméra ([vp] et [eye]).
     */
    fun draw(c: Mascot, s: MascotSink, vp: FloatArray, ex: Float, ey: Float, ez: Float, px: Float, fine: Boolean, tint: Int = 0xFFFFFF, tintForce: Float = 0f, lamp: FloatArray? = null) = synchronized(c) {
        val q = c.cur
        val look = c.costume.look
        val here = c.presence
        if (here <= 0.01f) return@synchronized
        val sq = q[Mascot.SQUASH] * (0.35f + 0.65f * here); val wide = 1f / sqrt(max(0.3f, sq)) * here * (1f + 0.10f * c.puff)
        val lift = c.air + c.hover

        // ---- le corps : pivote autour du bas du ventre
        id(body); translate(body, q[Mascot.BODY_X], (REST_Y - 0.9f) * here + lift - (1f - sq) * 0.10f, 0f)
        rotY(body, q[Mascot.YAW] + c.spin); rotX(body, q[Mascot.PITCH]); rotZ(body, q[Mascot.ROLL])
        translate(body, 0f, 0.9f, 0f)

        // ---- ombres au sol
        val far = 1f / (1f + lift * 1.6f)
        s.program(MascotSink.SHADOW); s.mat("uVP", vp)
        s.vec("uShade", 0.20f, 0.04f, 0.18f, 0.42f * far * here)
        s.vec("uAt", q[Mascot.BODY_X] + 0.05f, 0.02f, 1.45f * wide, 0.86f * wide); s.draw(QUAD)
        s.vec("uShade", 0.20f, 0.03f, 0.14f, 0.50f * far * far * here)
        for (k in 0..1) { val o = if (k == 0) Mascot.FOOT_L else Mascot.FOOT_R; val sd = if (k == 0) -1f else 1f
            s.vec("uAt", sd * q[o], q[o + 2] + 0.07f, 0.34f, 0.40f); s.draw(QUAD) }

        s.program(MascotSink.SOLID); s.mat("uVP", vp); s.vec("uEye", ex, ey, ez); s.vec("uAlpha", 1f)
        s.vec("uTint", (tint shr 16 and 255) / 255f, (tint shr 8 and 255) / 255f, (tint and 255) / 255f, tintForce)
        if (lamp != null) { s.vec("uLamp", lamp[0], lamp[1], lamp[2], lamp[3]); s.vec("uLampC", lamp[4], lamp[5], lamp[6], lamp[7]) } else s.vec("uLampC", 0f)
        s.vec("uSq", wide, sq, wide); s.vec("uBend", q[Mascot.LEAN], 0f, q[Mascot.TWIST])
        s.vec("uWob", c.wobble, c.time * 21f, c.breath)

        s.vec("uCoat", c.coat[0], c.coat[1], c.coat[2], c.coat[3]); s.vec("uShell", c.coat[4])

        // ---- les bras (leurs mains font de l'ombre sur le corps : on les calcule d'abord)
        s.vec("uFace", 0f)
        s.vec("uSkin", 1f); s.palette(look.limbs)
        for (k in 0..1) {
            val o = if (k == 0) Mascot.ARM_L else Mascot.ARM_R; val sd = if (k == 0) -1f else 1f
            place(q, sd * 0.93f, -0.10f, 0.20f, sq, wide, p0)
            place(q, sd * q[o], q[o + 1], q[o + 2], 1f + (sq - 1f) * 0.6f, 1f + (wide - 1f) * 0.8f, p3)
            var x = sd * q[o + 3]; var y = q[o + 4]; var z = q[o + 5]; val l = 1f / (sqrt(x * x + y * y + z * z) + 1e-4f); x *= l; y *= l; z *= l
            turn(body, x, y, z, dir)
            if (here < 0.999f) for (i in 0..2) p3[i] = p0[i] + (p3[i] - p0[i]) * here
            // le coude : le bras sort vers le dehors, puis arrive dans l'axe de la main
            turn(body, sd * 0.85f, -0.35f + 0.55f * max(0f, y), 0.35f, out)
            val d = len(p3[0] - p0[0], p3[1] - p0[1], p3[2] - p0[2])
            val e = 0.20f + 0.22f * d; val f = 0.16f + 0.20f * d
            s.vec("uB0", p0[0], p0[1], p0[2]); s.vec("uB1", p0[0] + out[0] * e, p0[1] + out[1] * e, p0[2] + out[2] * e)
            s.vec("uB2", p3[0] - dir[0] * f, p3[1] - dir[1] * f, p3[2] - dir[2] * f); s.vec("uB3", p3[0], p3[1], p3[2])
            // la paume : vers l'enfant quand la main est levée, vers le corps quand elle pend
            val up = MascotGeo.smooth(y * 0.9f + 0.55f)
            turn(body, -sd * (1f - up), 0f, 0.30f + 0.70f * up, out)
            s.vec("uRef", out[0], out[1], out[2])
            s.vec("uFlip", sd)
            s.vec("uLimb", MascotGeo.ARM, 0.4f + 0.6f * here, if (look.sleeve != null) 0.74f else 0f, if (y < 0f) 0.55f else 0f)
            look.sleeve.let { if (it != null) s.vec("uSleeve", it[0], it[1], it[2], 0.74f) else s.vec("uSleeve", 0f) }
            s.vec("uMode", 1f); s.vec("uSkin", if (look.gloves) 0f else 1f)
            s.draw(ARM)
            hand[k * 4] = p3[0] + dir[0] * 0.13f; hand[k * 4 + 1] = p3[1] + dir[1] * 0.13f; hand[k * 4 + 2] = p3[2] + dir[2] * 0.13f; hand[k * 4 + 3] = 0.21f
        }
        // ---- les jambes et les chaussures
        s.vec("uSkin", if (look.trousers) 0f else 1f); s.vec("uSleeve", 0f)
        for (k in 0..1) {
            val o = if (k == 0) Mascot.FOOT_L else Mascot.FOOT_R; val sd = if (k == 0) -1f else 1f
            val fy = q[o + 1] + lift * 0.92f
            id(foot); translate(foot, sd * q[o] * (0.5f + 0.5f * here), fy, q[o + 2])
            // sur la pointe : le pied tourne autour de son bout ; talon posé, bout levé : autour du talon
            val tip = if (q[o + 3] > 0f) 0.22f else -0.10f
            rotY(foot, sd * 0.22f + q[Mascot.YAW] * 0.35f + c.spin); translate(foot, 0f, 0f, tip); rotX(foot, q[o + 3]); translate(foot, 0f, 0f, -tip); scale(foot, here)
            turn4(foot, 0f, 0.17f, -0.03f, ankle)
            place(q, sd * 0.36f, -0.70f, 0.02f, sq, wide, p0)
            val d = len(ankle[0] - p0[0], ankle[1] - p0[1], ankle[2] - p0[2])
            val knee = max(0f, 0.42f - d) * 0.5f
            s.vec("uB0", p0[0], p0[1], p0[2]); s.vec("uB1", p0[0], p0[1] - d * 0.35f, p0[2] + knee)
            s.vec("uB2", ankle[0], ankle[1] + d * 0.35f, ankle[2] + knee); s.vec("uB3", ankle[0], ankle[1], ankle[2])
            s.vec("uRef", 0f, 0.05f, 1f); s.vec("uFlip", 1f); s.vec("uLimb", MascotGeo.LEG, 0.4f + 0.6f * here, 0f, 0f)
            s.vec("uMode", 1f); s.draw(LEG)
            s.vec("uMode", 2f); s.vec("uSkin", 0f); s.mat("uM", foot); s.palette(look.shoes); s.draw(SHOE)
            s.vec("uSkin", if (look.trousers) 0f else 1f); s.palette(look.limbs)
        }
        // ---- le corps et son visage
        s.vec("uMode", 0f); s.vec("uSkin", 1f); s.vec("uFace", 1f); s.mat("uM", body)
        s.vec("uOcc0", hand[0], hand[1], hand[2], hand[3]); s.vec("uOcc1", hand[4], hand[5], hand[6], hand[7])
        val bl = c.blinkK
        s.vec("uEyeL", (q[Mascot.EYE_L] * bl).coerceIn(0f, 1.15f), q[Mascot.LID], q[Mascot.TIGHT].coerceIn(0f, 1f), q[Mascot.LOW].coerceIn(0f, 1f))
        s.vec("uEyeR", (q[Mascot.EYE_R] * bl).coerceIn(0f, 1.15f), q[Mascot.LID], q[Mascot.TIGHT].coerceIn(0f, 1f), q[Mascot.LOW].coerceIn(0f, 1f))
        s.vec("uGaze", q[Mascot.GAZE_X], q[Mascot.GAZE_Y], q[Mascot.PUPIL], 1f)
        s.vec("uBrow", q[Mascot.BROW_L], q[Mascot.BROW_TL], q[Mascot.BROW_R], q[Mascot.BROW_TR])
        s.vec("uMouth", q[Mascot.M_OPEN].coerceIn(0f, 1.1f), q[Mascot.M_WIDE].coerceIn(0.03f, 0.26f), q[Mascot.M_SMILE], q[Mascot.M_ROUND].coerceIn(0f, 1f))
        s.vec("uCheek", q[Mascot.CHEEK].coerceIn(0f, 1f), q[Mascot.CROSS].coerceIn(0f, 1f), q[Mascot.TONGUE].coerceIn(0f, 1.2f), px)
        s.palette(look.limbs); s.draw(if (fine) BODY else BODY_SMALL)
        s.vec("uFace", 0f); s.vec("uSkin", 0f)
        // ---- le costume : déformé avec le corps
        if (c.costume.solid) { s.palette(look.cloth); s.draw(COSTUME + c.costume.name) }
        c.disguise?.let { d -> for (i in d.extras.indices) { s.palette(d.extras[i].palette); s.draw(d.extras[i].mesh) } }
        if (c.costume.glass) {
            s.program(MascotSink.GLASS); s.mat("uVP", vp); s.vec("uEye", ex, ey, ez); s.vec("uAlpha", here); s.vec("uSq", wide, sq, wide); s.vec("uBend", q[Mascot.LEAN], 0f, q[Mascot.TWIST])
            s.vec("uWob", c.wobble, c.time * 21f, c.breath); s.vec("uMode", 0f); s.mat("uM", body); s.palette(look.glass); s.draw(GLASS + c.costume.name)
        }
    }

    /** Un point du corps au repos, après écrasement, torsion et flexion : le même calcul que le programme de rendu. */
    private fun place(q: FloatArray, x0: Float, y0: Float, z0: Float, sq: Float, wide: Float, o: FloatArray) {
        val h = y0 + 0.9f; val belly = 1f + (1f - sq) * 0.45f * (1f - h / 1.1f)
        val x = x0 * wide * belly; val z = z0 * wide * belly; val y = h * sq - 0.9f
        val an = q[Mascot.TWIST] * (h - 0.7f); val c = cos(an); val s = sin(an)
        turn4(body, c * x + s * z + q[Mascot.LEAN] * h * h * 0.28f, y, c * z - s * x, o)
    }

    companion object {
        const val REST_Y = 1.27f
        const val QUAD = "quad"; const val BODY = "body"; const val BODY_SMALL = "body_small"; const val ARM = "arm"; const val LEG = "leg"; const val SHOE = "shoe"
        const val COSTUME = "costume_"; const val GLASS = "glass_"

        private val learned = java.util.concurrent.ConcurrentHashMap<String, () -> MascotMesh>()
        /** Apprend une forme de plus (les accessoires d'un jeu) ; elle n'est sculptée que si on la demande. */
        fun learn(name: String, make: () -> MascotMesh) { learned[name] = make }
        fun isProp(name: String) = learned.containsKey(name)

        /** Le maillage [name], calculé (lent : hors du fil de l'interface). */
        fun build(name: String): MascotMesh = when {
            name == QUAD -> MascotMesh(floatArrayOf(-1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f, -1f, 0f, 1f, 0f, 1f, 0f, 1f, 0f), shortArrayOf(0, 1, 2, 0, 2, 3))
            name == BODY -> MascotGeo.body(100)
            name == BODY_SMALL -> MascotGeo.body(56)
            name == ARM -> MascotGeo.arm()
            name == LEG -> MascotGeo.leg()
            name == SHOE -> MascotGeo.shoe()
            learned.containsKey(name) -> learned.getValue(name)()
            name.startsWith(COSTUME) -> Costume.valueOf(name.removePrefix(COSTUME)).cloth()
            else -> Costume.valueOf(name.removePrefix(GLASS)).glassMesh()
        }

        // ---- petites matrices 4 × 4 en colonnes
        fun id(m: FloatArray) { java.util.Arrays.fill(m, 0f); m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f }
        fun translate(m: FloatArray, x: Float, y: Float, z: Float) { for (i in 0..3) m[12 + i] += m[i] * x + m[4 + i] * y + m[8 + i] * z }
        fun scale(m: FloatArray, k: Float) { for (i in 0..11) m[i] *= k }
        private fun rot(m: FloatArray, p: Int, q: Int, a: Float) { val c = cos(a); val s = sin(a)
            for (i in 0..3) { val u = m[p + i]; val v = m[q + i]; m[p + i] = c * u + s * v; m[q + i] = c * v - s * u } }
        fun rotX(m: FloatArray, a: Float) = rot(m, 4, 8, a)
        fun rotY(m: FloatArray, a: Float) = rot(m, 8, 0, a)
        fun rotZ(m: FloatArray, a: Float) = rot(m, 0, 4, a)
        fun turn(m: FloatArray, x: Float, y: Float, z: Float, o: FloatArray) { for (i in 0..2) o[i] = m[i] * x + m[4 + i] * y + m[8 + i] * z }
        fun turn4(m: FloatArray, x: Float, y: Float, z: Float, o: FloatArray) { for (i in 0..2) o[i] = m[i] * x + m[4 + i] * y + m[8 + i] * z + m[12 + i] }
        private fun len(x: Float, y: Float, z: Float) = sqrt(x * x + y * y + z * z)
        fun mul(o: FloatArray, l: FloatArray, r: FloatArray) { for (j in 0..3) for (i in 0..3) { var s = 0f; for (k in 0..3) s += l[k * 4 + i] * r[j * 4 + k]; o[j * 4 + i] = s } }

        /** Caméra : [fov] vertical en radians, placée en (ex, ey, ez), qui vise (tx, ty, tz) ; écrit projection × vue. */
        fun camera(vp: FloatArray, fov: Float, aspect: Float, ex: Float, ey: Float, ez: Float, tx: Float, ty: Float, tz: Float, near: Float = 0.5f, far: Float = 40f) {
            val p = FloatArray(16); val v = FloatArray(16)
            val f = 1f / kotlin.math.tan(fov / 2f); val n = near; val z = far
            p[0] = f / aspect; p[5] = f; p[10] = (z + n) / (n - z); p[11] = -1f; p[14] = 2f * z * n / (n - z)
            var fx = ex - tx; var fy = ey - ty; var fz = ez - tz; var l = 1f / len(fx, fy, fz); fx *= l; fy *= l; fz *= l
            var rx = fz; var rz = -fx; l = 1f / len(rx, 0f, rz); rx *= l; rz *= l
            val ux = fy * rz; val uy = fz * rx - fx * rz; val uz = -fy * rx
            v[0] = rx; v[4] = 0f; v[8] = rz; v[1] = ux; v[5] = uy; v[9] = uz; v[2] = fx; v[6] = fy; v[10] = fz; v[15] = 1f
            v[12] = -(rx * ex + rz * ez); v[13] = -(ux * ex + uy * ey + uz * ez); v[14] = -(fx * ex + fy * ey + fz * ez)
            mul(vp, p, v)
        }
    }
}
