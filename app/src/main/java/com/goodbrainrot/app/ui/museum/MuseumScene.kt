package com.goodbrainrot.app.ui.museum

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.util.Log
import com.goodbrainrot.app.ui.FramePacer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/** Un animal chargé : son modèle, ses images, sa vie. [half] : images réduites (vue des tailles). */
internal class Guest(val kind: Kind, val model: Model, var col: Bitmap?, var nor: Bitmap?, var pore: Bitmap? = null) {
    val life = Life(model, kind.manner, kind.ordinal + 3); var hide: Hide? = null; var x = 0f; var z = 0f; var turn = 0f
}
/**
 * Le cadrage : de quel recul, et vers quel point du corps regarder, pour qu'il tienne en entier dans l'image. La tête tournée vers
 * nous est plus près, donc plus grande : on vise un peu vers elle. [w] et [h] : demi-ouvertures utiles de l'image.
 */
internal object Framing {
    private fun plump(v: Float) = if (v < 0f) -(-v).pow(0.62f) else v.pow(0.62f)
    var dist = 1f; private set; var shift = 0f; private set
    fun fit(yaw: Float, half: Float, wide: Float, high: Float, w: Float, h: Float) {
        val sn = sin(yaw); val cs = cos(yaw); val c = abs(cs); val deep = half * c + wide * 0.5f * abs(sn)
        val floor = max(high * 0.60f / h + deep * 0.55f, max(half * 1.02f, high * 0.5f) * 0.85f + deep); var d = floor; var near = 0f
        // le contour du corps, vu d'en haut : une ellipse un peu carrée (épaules, croupe), dont chaque point doit rester dans l'image
        repeat(3) { near = min(half * half * c / d, half * 0.45f); val move = if (cs >= 0f) near else -near; d = floor
            for (n in 0 until 24) { val a = n * 0.2618f; val z = half * plump(cos(a)) - move; val x = wide * 0.5f * plump(sin(a)); d = max(d, abs(x * cs - z * sn) * 1.09f / w + z * cs + x * sn) } }
        dist = d; shift = if (cs >= 0f) near else -near
    }
}
/** Un objet du décor. */
internal class Thing(val model: Model, var col: Bitmap?, var nor: Bitmap?, val spots: List<Spot>, val life: Rig = Rig(model)) { var hide: Hide? = null; init { life.rest(); life.solve() } }

/**
 * La salle vivante : un seul animal, dans un morceau de son pays ; ou la grande galerie, où plusieurs se comparent à un enfant et à
 * une voiture, à la même échelle. Tout est chargé sur un fil à part ; rien n'est alloué par image.
 */
internal class MuseumScene(private val ctx: Context) : GLSurfaceView.Renderer {
    @Volatile var failed = false; private set
    /** L'animal affiché (ou la galerie) correspond à ce qui est demandé. */
    @Volatile var shown: Kind? = null; private set
    @Volatile var sized = false; private set
    @Volatile var frames = 0; private set
    private var want: Kind? = null; private var wantSizes = false
    @Volatile private var closed = false
    private var loader: Thread? = null

    // ---- ce que le doigt règle
    @Volatile var held = false
    private var yawV = 0f; private var yaw = 0.62f; private var pitch = 0.10f; private var zoom = 1f; private var pan = 0f; private var panV = 0f
    @Volatile private var dYaw = 0f; @Volatile private var dPitch = 0f; @Volatile private var dZoom = 1f; @Volatile private var dPan = 0f; @Volatile private var dRise = 0f; private var rise = 0f
    /** Place prise par l'interface : décalage du centre, et part de l'écran laissée libre (largeur, hauteur). */
    @Volatile var offX = 0f; @Volatile var offY = 0f; @Volatile var freeW = 1f; @Volatile var freeH = 1f
    private val tap = AtomicReference<FloatArray?>(null)
    /** Le toucher a rencontré l'animal : point de la peau au repos, os. Appelé sur le fil de rendu. */
    @Volatile var onTouch: ((Kind, FloatArray, String) -> Unit)? = null
    @Volatile var onMiss: (() -> Unit)? = null

    fun turnBy(dx: Float, dy: Float) { if (sized) { dPan += dx; dRise += dy } else { dYaw += dx; dPitch += dy } }
    fun zoomBy(k: Float) { dZoom *= k }
    fun touch(x: Float, y: Float) { tap.set(floatArrayOf(x, y)) }
    fun play(a: Act) { orders.add(a) }
    private val orders = java.util.concurrent.ConcurrentLinkedQueue<Act>()
    /** Toute la famille : la caméra recule jusqu'à voir tout le monde. */
    @Volatile var everyone = false

    // ---- ce qui est chargé
    private class Stage(val kind: Kind, val sizes: Boolean, val place: Place, val guests: List<Guest>, val things: List<Thing>, val pano: Bitmap, val ground: Bitmap?, val card: Bitmap?, val grass: FloatArray?, val cards: FloatArray?)
    private val ready = AtomicReference<Stage?>(null); private var stage: Stage? = null
    private val extra = java.util.concurrent.ConcurrentLinkedQueue<Guest>()
    private val guests = ArrayList<Guest>()
    /** Ceux qu'on voit : tous, ou l'animal choisi avec l'enfant et la voiture. */
    private val cast = ArrayList<Guest>(); private var castAll = false; private var castShape = 0f

    /** Demande un animal, dans son pays ou dans la galerie des tailles. */
    fun show(k: Kind, sizes: Boolean) {
        if (want == k && wantSizes == sizes) return
        want = k; wantSizes = sizes; closed = false; val prev = loader
        loader = Thread({ try { prev?.join(); if (!stale(k, sizes)) load(k, sizes) } catch (t: Throwable) { Log.e(TAG, "load", t); failed = true } }, "museum").also { it.priority = Thread.NORM_PRIORITY - 1; it.start() }
    }
    private fun stale(k: Kind, s: Boolean) = closed || want != k || wantSizes != s
    fun leave() { closed = true; want = null }

    private fun bytes(p: String) = ctx.assets.open("museum/$p").use { it.readBytes() }
    private fun guest(k: Kind, half: Int) = Guest(k, Model(bytes("${k.id}.mus")), MuGl.image(ctx, "museum/${k.id}_c.webp", half), if (half > 1 || k.relief == 0f) null else MuGl.image(ctx, "museum/${k.id}_n.webp", half), if (half > 1) null else k.skin?.let { MuGl.pores(MuGl.image(ctx, "museum/s_${it.id}.webp")) })
    private fun load(k: Kind, sizes: Boolean) {
        val place = if (sizes) Place.HALL else k.place; val all = ArrayList<Guest>()
        if (!sizes) all += guest(k, 0)
        else { all += guest(Kind.CHILD, 1); all += guest(k, 1); all += guest(Kind.CAR, 1); if (stale(k, sizes)) return }
        val u = if (sizes) 6f else all[0].life.size
        val things = place.things.map { (n, spots) -> Thing(Model(bytes("$n.mus")), MuGl.image(ctx, "museum/${n}_c.webp"), null, spots.map { it.scaled(u) }) }
        if (stale(k, sizes)) return
        ready.set(Stage(k, sizes, place, all, things, MuGl.image(ctx, "museum/${place.pano}.webp"), place.ground?.let { MuGl.image(ctx, "museum/$it.webp") }, place.card?.let { MuGl.image(ctx, "museum/$it.webp") }, place.grass?.sow(u, k.manner.circle), place.cards?.sow(u)))
        if (sizes) { val rest = Kind.ANIMALS.filter { it != k }.map { r -> if (stale(k, sizes)) return; guest(r, 2) }; for (g in rest) extra.add(g) }
    }

    // ---- objets de la carte graphique
    private var gen = 0
    private lateinit var skin: MuProg; private lateinit var depth: MuProg; private lateinit var picker: MuProg; private lateinit var pano: MuProg; private lateinit var soil: MuProg; private lateinit var grass: MuProg; private lateinit var card: MuProg; private lateinit var mote: MuProg
    private var shadowTex = 0; private var shadowFbo = 0; private var pickFbo = 0; private var none = 0
    private var soilVa = 0; private var soilN = 0; private var panoTex = 0; private var soilTex = 0; private var cardTex = 0
    private var grassVa = 0; private var grassN = 0; private var grassIx = 0; private var cardVa = 0; private var cardN = 0; private var moteVa = 0; private val tufts = ArrayList<Int>()
    private var w = 1; private var h = 1

    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
        gen++; failed = false; panoTex = 0; soilTex = 0; cardTex = 0; grassVa = 0; cardVa = 0
        try {
            skin = MuProg(MuseumShaders.SKIN_V, MuseumShaders.SKIN_F); depth = MuProg(MuseumShaders.SKIN_V, MuseumShaders.DEPTH_F); picker = MuProg(MuseumShaders.SKIN_V, MuseumShaders.PICK_F)
            pano = MuProg(MuseumShaders.PANO_V, MuseumShaders.PANO_F); soil = MuProg(MuseumShaders.GROUND_V, MuseumShaders.GROUND_F); grass = MuProg(MuseumShaders.GRASS_V, MuseumShaders.GRASS_F); card = MuProg(MuseumShaders.CARD_V, MuseumShaders.CARD_F); mote = MuProg(MuseumShaders.MOTE_V, MuseumShaders.MOTE_F)
            val a = IntArray(1); GLES30.glGenVertexArrays(1, a, 0); none = a[0]
            targets(); soilMesh(); motes()
        } catch (t: Throwable) { Log.e(TAG, "gl", t); failed = true }
        // l'écran revient avec un contexte neuf : on recharge ce qui était là
        val s = stage; stage = null; guests.clear(); cast.clear(); frames = 0; shown = null; val k = want; if (s != null && k != null) { val z = wantSizes; want = null; show(k, z) }
    }
    override fun onSurfaceChanged(g: GL10?, a: Int, b: Int) { w = max(1, a); h = max(1, b) }

    private fun targets() {
        val t = IntArray(1); val f = IntArray(2); GLES30.glGenTextures(1, t, 0); GLES30.glGenFramebuffers(2, f, 0); shadowTex = t[0]; shadowFbo = f[0]; pickFbo = f[1]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTex); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_DEPTH_COMPONENT24, SHADOW, SHADOW)
        for ((p, v) in listOf(GLES30.GL_TEXTURE_MIN_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_MAG_FILTER to GLES30.GL_LINEAR, GLES30.GL_TEXTURE_WRAP_S to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_WRAP_T to GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_TEXTURE_COMPARE_MODE to GLES30.GL_COMPARE_REF_TO_TEXTURE, GLES30.GL_TEXTURE_COMPARE_FUNC to GLES30.GL_LEQUAL)) GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, p, v)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo); GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTex, 0)
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0); GLES30.glReadBuffer(GLES30.GL_NONE); check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE) { "shadow target" }
        val r = IntArray(2); GLES30.glGenRenderbuffers(2, r, 0); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, pickFbo)
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, r[0]); GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_RGBA16UI, 1, 1); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, r[0])
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, r[1]); GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, 1, 1); GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, r[1])
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }
    /** Un disque de sol, plus fin au milieu. */
    private fun soilMesh() {
        val rings = 40; val sides = 72; val v = FloatArray((rings + 1) * sides * 2); val ix = ShortArray(rings * sides * 6); var n = 0
        for (i in 0..rings) { val r = (i.toFloat() / rings).pow(2.2f); for (j in 0 until sides) { val a = 2 * PI.toFloat() * j / sides; v[(i * sides + j) * 2] = r * cos(a); v[(i * sides + j) * 2 + 1] = r * sin(a) } }
        for (i in 0 until rings) for (j in 0 until sides) { val a = i * sides + j; val b = i * sides + (j + 1) % sides; for (q in intArrayOf(a, b, a + sides, b, b + sides, a + sides)) ix[n++] = q.toShort() }
        soilN = n; soilUnit = v; soilIx = ix
    }
    private lateinit var soilUnit: FloatArray; private lateinit var soilIx: ShortArray
    private fun motes() { val r = java.util.Random(5); val v = FloatArray(MOTES * 4) { r.nextFloat() }; moteVa = MuGl.array { MuGl.floats(v); GLES30.glVertexAttribPointer(0, 4, GLES30.GL_FLOAT, false, 16, 0); GLES30.glEnableVertexAttribArray(0) } }

    /** Une touffe : quelques brins courbes et pointus. */
    private fun tuft(s: Grass): Pair<FloatArray, ShortArray> {
        val r = java.util.Random(11); val v = ArrayList<Float>(); val ix = ArrayList<Short>(); val seg = 2
        repeat(s.blades) { val a = r.nextFloat() * 6.283f; val d = r.nextFloat() * s.spread; val tall = 0.55f + 0.45f * r.nextFloat(); val lean = s.lean * (0.3f + r.nextFloat()); val la = r.nextFloat() * 6.283f; val tone = r.nextFloat(); val wd = s.width * (0.7f + 0.6f * r.nextFloat()); val base = v.size / 4; val px = -sin(a); val pz = cos(a)
            for (i in 0..seg) { val t = i.toFloat() / seg; val x = cos(a) * d + cos(la) * lean * t * t; val z = sin(a) * d + sin(la) * lean * t * t; val q = wd * (1f - t * t); for (e in intArrayOf(-1, 1)) { v += x + px * q * e; v += t * tall; v += z + pz * q * e; v += tone } }
            for (i in 0 until seg) { val b = base + i * 2; for (q in intArrayOf(b, b + 1, b + 2, b + 1, b + 3, b + 2)) ix += q.toShort() } }
        return v.toFloatArray() to ix.toShortArray()
    }

    private fun settle(s: Stage) {
        val old = stage
        if (old != null) { val ts = intArrayOf(panoTex, soilTex, cardTex); MuGl.drop(ts, tufts.toIntArray(), intArrayOf(soilVa, grassVa, cardVa)); tufts.clear(); for (g in guests) g.hide?.drop(); for (t in old.things) t.hide?.drop() }
        guests.clear(); cast.clear(); extra.clear(); stage = s; soilTex = 0; cardTex = 0; grassVa = 0; cardVa = 0
        panoTex = MuGl.texture(s.pano, GLES30.GL_REPEAT, GLES30.GL_CLAMP_TO_EDGE); s.pano.recycle()
        s.ground?.let { soilTex = MuGl.texture(it, GLES30.GL_MIRRORED_REPEAT, GLES30.GL_MIRRORED_REPEAT, 8f); it.recycle() }; s.card?.let { cardTex = MuGl.texture(it, GLES30.GL_CLAMP_TO_EDGE, GLES30.GL_CLAMP_TO_EDGE); it.recycle() }
        for (g in s.guests) up(g); for (t in s.things) { t.hide = Hide(t.model, t.col!!, t.nor); t.col?.recycle(); t.col = null }
        val u = unit(s); val far = s.place.edge * u * (if (s.sizes) 9f else 1.5f); val v = FloatArray(soilUnit.size) { soilUnit[it] * far }
        soilVa = MuGl.array { tufts += MuGl.floats(v); tufts += MuGl.shorts(soilIx); GLES30.glVertexAttribPointer(0, 2, GLES30.GL_FLOAT, false, 8, 0); GLES30.glEnableVertexAttribArray(0) }
        s.grass?.let { a -> val (tv, ti) = tuft(s.place.grass!!); grassN = a.size / 8; grassIx = ti.size
            grassVa = MuGl.array { tufts += MuGl.floats(tv); GLES30.glVertexAttribPointer(0, 4, GLES30.GL_FLOAT, false, 16, 0); tufts += MuGl.shorts(ti); inst(a) } }
        s.cards?.let { a -> cardN = a.size / 8; val q = floatArrayOf(-0.5f, 0f, 0f, 1f, 0.5f, 0f, 1f, 1f, -0.5f, 1f, 0f, 0f, 0.5f, 1f, 1f, 0f)
            cardVa = MuGl.array { tufts += MuGl.floats(q); GLES30.glVertexAttribPointer(0, 4, GLES30.GL_FLOAT, false, 16, 0); inst(a) } }
        GLES30.glBindVertexArray(0)
        yaw = if (s.sizes) 0f else s.kind.yaw; pitch = if (s.sizes) 0.05f else 0.09f; zoom = 1f; yawV = 0f; pan = 0f; panV = 0f; rise = 0f; castShape = 0f; everyone = false; focus = -1f; frames = 0; sized = s.sizes; shown = s.kind
    }
    private fun inst(a: FloatArray) { tufts += MuGl.floats(a); for (i in 1..2) { GLES30.glVertexAttribPointer(i, 4, GLES30.GL_FLOAT, false, 32, (i - 1) * 16); GLES30.glVertexAttribDivisor(i, 1); GLES30.glEnableVertexAttribArray(i) }; GLES30.glEnableVertexAttribArray(0) }
    private fun up(g: Guest) { g.hide = Hide(g.model, g.col!!, g.nor, g.pore); g.col?.recycle(); g.nor?.recycle(); g.pore?.recycle(); g.col = null; g.nor = null; g.pore = null; guests += g; if (!stage!!.sizes) cast += g }
    private fun unit(s: Stage) = if (s.sizes) 6f else s.guests[0].life.size

    // ---- caméra
    private val proj = FloatArray(16); private val view = FloatArray(16); private val vp = FloatArray(16); private val inv = FloatArray(16); private val sunVp = FloatArray(16); private val sunP = FloatArray(16); private val sunV = FloatArray(16); private val pickP = FloatArray(16); private val pickVp = FloatArray(16)
    private val eye = FloatArray(3); private val aim = FloatArray(3); private val sun = FloatArray(3); private val id = FloatArray(16).also { Matrix.setIdentityM(it, 0) }; private val spot = FloatArray(16)
    private var focus = -1f; private var far = 1f; private var drift = 0f; private var last = 0L; private val feet = FloatArray(16)

    private fun camera(s: Stage, dt: Float) {
        val fov = 0.62f; val asp = w.toFloat() / h; val t = tan(fov / 2f); var tall = if (asp < 1f) t * 1.12f else t * 0.92f; var wide = tall * asp
        val k = 5f * dt; val y0 = dYaw; val p0 = dPitch; dYaw = 0f; dPitch = 0f; val z0 = dZoom; dZoom = 1f; val n0 = dPan; dPan = 0f; val r0 = dRise; dRise = 0f
        zoom = (zoom * z0).coerceIn(0.32f, 1.35f)
        if (s.sizes) {
            val shape = wide * freeW / (tall * freeH); val all = everyone && guests.size == Kind.entries.size; val new = castShape == 0f || all != castAll; val one = guests.firstOrNull { it.kind == s.kind } ?: return
            if (new || abs(shape - castShape) > 0.02f) { val was = lens; castAll = all; castShape = shape; cast.clear(); for (g in guests) if (all || g === one || g.kind.people) cast += g; Lineup.set(cast, shape); for (g in cast) g.life.stand(g.x, g.z, g.turn)
                lens = if (Lineup.rows < 2) 0.6f else 0.24f; pan = 0f; rise = 0f; zoom = 1f; if (focus > 0f && new) { focus *= was / lens; ax = one.x; ay = one.life.height * 0.5f; az = one.z } else focus = -1f }
            val g = Lineup; val sn = sin(g.tilt); val cs = cos(g.tilt); wide *= lens; tall *= lens
            val dist = max(g.wide * 0.52f / (wide * freeW), g.high * 0.53f / (tall * freeH)) + g.deep * cs * 0.3f; if (focus < 0f) { focus = dist; ax = 0f; ay = cs * g.high / 2f; az = -sn * g.high / 2f } else focus = chase(focus, dist, 2.2f, dt); val d = focus * zoom; far = d
            // en gros plan, l'image se promène d'un bout à l'autre de la photo
            val seenW = d * wide * freeW; val seenH = d * tall * freeH; val roomX = max(0f, g.wide / 2f - seenW * 0.8f); val roomY = max(0f, g.high / 2f - seenH * 0.8f); panV = if (held) -n0 * d * wide * 2f / max(dt, 0.008f) else panV * exp(-3f * dt); pan = (pan + if (held) -n0 * d * wide * 2f else panV * dt).coerceIn(-roomX, roomX); rise = (rise + r0 * d * tall * 0.6f).coerceIn(-roomY, roomY)
            val near = ease((1f - zoom) / 0.6f); val t0 = near * (1f - min(1f, (abs(pan) + abs(rise)) / (seenW + 0.01f))); val mid = g.high / 2f + rise; val soft = 1f - exp(-2.4f * dt)
            ax += (mixf(pan, (one.x + pan).coerceIn(-g.wide / 2f, g.wide / 2f), t0) - ax) * soft; ay += (mixf(cs * mid, one.life.height * 0.5f, t0) - ay) * soft; az += (mixf(-sn * mid, one.z, t0) - az) * soft
            aim[0] = ax; aim[1] = ay; aim[2] = az; eye[0] = ax; eye[1] = max(ay + d * sn, 0.3f); eye[2] = az + d * cs
        } else {
            val l = s.guests[0].life; val g = l.height; val r = max(l.half * 1.02f, g * 0.5f)
            yawV = if (held) mixf(yawV, y0 / max(dt, 0.008f), 0.5f) else yawV * exp(-2.6f * dt); yaw += if (held) y0 else yawV * dt; pitch = (pitch + p0).coerceIn(if (s.place.water || s.kind.manner.form == Form.FLYER) -0.75f else -0.03f, 0.85f); drift += dt; if (!held && abs(yawV) < 0.02f) yaw += 0.018f * sin(drift * 0.13f) * dt
            Framing.fit(yaw, l.half, l.wide, if (s.kind.manner.form == Form.FLYER) l.wide * 0.62f else g, wide * freeW, tall * freeH); val dist = Framing.dist; slide = if (frames < 2) Framing.shift else chase(slide, Framing.shift, 3f, dt)
            focus = if (focus < 0f) dist * 1.35f else chase(focus, dist, 1.8f, dt); far = focus * zoom
            val c = cos(l.yaw); val e = sin(l.yaw); val mz = l.mid + slide; val bx = l.pos[0] + e * mz; val bz = l.pos[2] + c * mz; val by = g * 0.50f * (if (l.grounded) 1f else 0f) + if (l.grounded) 0f else l.midY
            // de près, on regarde plutôt la tête
            val near = ease((1f - zoom) / 0.6f); val hx = l.headAt[0]; val hy = l.headAt[1]; val hz = l.headAt[2]; val soft = if (frames < 2) 1f else 1f - exp(-k)
            ax += (bx + (hx - bx) * near * 0.85f - ax) * soft; ay += (by + (hy - by) * near * 0.85f - ay) * soft; az += (bz + (hz - bz) * near * 0.85f - az) * soft
            aim[0] = ax; aim[1] = ay; aim[2] = az; val q = l.yaw + yaw; val cp = cos(pitch); eye[0] = ax + far * cp * sin(q); eye[1] = ay + far * sin(pitch); eye[2] = az + far * cp * cos(q)
            if (l.grounded && s.place.ground != null) eye[1] = max(eye[1], 0.06f * g + 0.03f)
        }
        val nr = far * (if (s.sizes) 0.25f else 0.02f) + 0.02f; Matrix.frustumM(proj, 0, -wide * nr * 1f, wide * nr, -tall * nr, tall * nr, nr, far * 12f + 200f); proj[8] = offX; proj[9] = offY
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], aim[0], aim[1], aim[2], 0f, 1f, 0f); Matrix.multiplyMM(vp, 0, proj, 0, view, 0); Matrix.invertM(inv, 0, vp, 0)
    }
    private var ax = 0f; private var ay = 0f; private var az = 0f; private var lens = 1f; private var slide = 0f

    override fun onDrawFrame(g: GL10?) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); val now = FramePacer.glTime(); val dt = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f); last = now
        if (failed) { GLES30.glClearColor(0.93f, 0.89f, 0.82f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        try { ready.getAndSet(null)?.let { if (it.kind == want && it.sizes == wantSizes) settle(it) }; if (stage?.sizes == true && frames > 20 && frames % 6 == 0) extra.poll()?.let { up(it) }; stage?.let { draw(it, dt) } ?: run { GLES30.glClearColor(0.10f, 0.09f, 0.08f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT) } }
        catch (t: Throwable) { Log.e(TAG, "frame", t); failed = true }
    }

    private fun draw(s: Stage, dt: Float) {
        while (true) { val a = orders.poll() ?: break; guests.firstOrNull { it.kind == s.kind }?.life?.play(a) }
        camera(s, dt); for (x in cast) { x.life.watch = eye; x.life.step(dt) }; val p = s.place; val u = unit(s); time += dt; val one = guests.firstOrNull { it.kind == s.kind } ?: guests[0]
        // ---- ombres
        val cp = cos(p.sunUp); val sy = p.sunTurn; sun[0] = cp * sin(sy); sun[1] = sin(p.sunUp); sun[2] = cp * cos(sy); val r = if (s.sizes) max(Lineup.wide, Lineup.deep + Lineup.high * 0.5f) * 0.56f else one.life.size * 0.86f; val fx = if (s.sizes) 0f else one.life.centre[0]; val fz = if (s.sizes) -Lineup.deep / 2f else one.life.centre[2]; val fy = if (s.sizes) Lineup.high * 0.2f else one.life.centre[1]
        Matrix.setLookAtM(sunV, 0, fx + sun[0] * r * 3f, fy + sun[1] * r * 3f, fz + sun[2] * r * 3f, fx, fy, fz, 0f, 1f, 0.01f); Matrix.orthoM(sunP, 0, -r, r, -r, r, r * 0.5f, r * 5.5f); Matrix.multiplyMM(sunVp, 0, sunP, 0, sunV, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo); GLES30.glViewport(0, 0, SHADOW, SHADOW); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthMask(true); GLES30.glDepthFunc(GLES30.GL_LEQUAL); GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glPolygonOffset(2f, 4f); GLES30.glDisable(GLES30.GL_CULL_FACE); GLES30.glDisable(GLES30.GL_BLEND)
        depth.use(); depth.m("uVP", sunVp); depth.m("uModel", id); depth.v4("uFur", 0f, 0f, 0f, 0f); for (x in cast) { bones(depth, x); x.hide?.draw() }
        for (t in s.things) { still(depth, t); for (q in t.spots) { place(depth, q); t.hide?.draw() } }
        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, w, h)
        GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        // ---- ombres de contact : les quatre pieds, ou le ventre
        for (i in 0 until 16) feet[i] = one.life.feet[i]; feet[15] = p.blur; if (!one.life.grounded) feet.fill(0f, 0, 15)
        // ---- animaux
        air(skin, s, u); skin.m("uVP", vp); skin.m("uModel", id)
        for (x in cast) { hide(x); x.hide?.draw() }
        for (t in s.things) { still(skin, t); skin.f("uEyes", 0f); skin.v4("uGrain", 0f, 0f, 0f, 0f); skin.v4("uMat", 0.9f, 0f, 0f, 1f); skin.v3("uTint", p.tint); skin.v4("uFurB", 0f, 0f, 0f, 0f); skin.f("uGlow", 0f); skin.f("uBreath", 0f); skin.tex("uCol", 2, t.hide!!.col); for (q in t.spots) { place(skin, q); t.hide!!.draw() } }
        skin.m("uModel", id)
        for (x in cast) { val f = x.kind.fur ?: continue; if (s.sizes) continue; hide(x); skin.v4("uFur", f.coats.toFloat(), f.long, f.lay, f.wind); x.hide?.draw(x.model.nfur, f.coats) }
        // ---- décor
        if (grassVa != 0) { air(grass, s, u); grass.m("uVP", vp); grass.v4("uWind", 0.10f, 0.05f, 0.05f, 0f); ground(grass, p, u); GLES30.glBindVertexArray(grassVa); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, grassIx, GLES30.GL_UNSIGNED_SHORT, 0, grassN) }
        if (cardVa != 0) { air(card, s, u); card.m("uVP", vp); card.v4("uWind", 0.1f, 0.05f, 0.006f, 1f / p.cards!!.kinds); ground(card, p, u); card.v3("uTint", p.tint); card.tex("uCol", 2, cardTex); GLES30.glBindVertexArray(cardVa); GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, cardN) }
        if (soilTex != 0) { air(soil, s, u); soil.m("uVP", vp); ground(soil, p, u); soil.v4("uGMat", p.tiles / u, p.relief, 0.9f, p.wet); soil.v3("uTint", p.tint); soil.tex("uCol", 2, soilTex); GLES30.glBindVertexArray(soilVa); GLES30.glDrawElements(GLES30.GL_TRIANGLES, soilN, GLES30.GL_UNSIGNED_SHORT, 0) }
        air(pano, s, u); pano.m("uInv", inv); GLES30.glBindVertexArray(none); GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        if (p.motes > 0f) { GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glDepthMask(false); mote.use(); mote.m("uVP", vp); mote.f("uTime", time); mote.v4("uMote", u * 1.2f, u * p.moteSize, p.motes, 0f); mote.v3("uDrift", p.drift); mote.v3("uTint", p.moteCol); mote.f("uPx", h * proj[5] * 0.5f); GLES30.glBindVertexArray(moteVa); GLES30.glDrawArrays(GLES30.GL_POINTS, 0, MOTES); GLES30.glDepthMask(true); GLES30.glDisable(GLES30.GL_BLEND) }
        GLES30.glBindVertexArray(0); tap.getAndSet(null)?.let { pick(it) }; frames++
    }
    private var time = 0f

    private fun air(q: MuProg, s: Stage, u: Float) {
        val p = s.place; q.use(); q.tex("uPano", 0, panoTex); q.tex("uShade", 1, shadowTex); q.m("uShadeM", sunVp); q.v3("uEye", eye); q.v3("uSun", sun); q.v3("uSunCol", p.sunCol); q.v4("uAir", p.air[0], p.air[1], p.air[2], p.air[3] / u); q.v4("uSky", p.horizon, p.sky, p.expo, if (p.water) 1f else 0f); val f = if (s.sizes) max(1f, Lineup.wide / 10f).coerceAtMost(8f) else 1f; q.v2("uEdge", p.edge * u * 0.5f * f, p.edge * u * f); q.f("uTime", time); q.v4s("uFeet", feet, 4)
    }
    private fun ground(q: MuProg, p: Place, u: Float) = q.v4("uGround", 0f, p.bumps * u, 1f, u * 1.4f)
    private fun bones(q: MuProg, g: Guest) { q.v4s("uB", g.life.rig.world, g.model.nb * 3); q.v3("uSc", g.model.scale); q.v3("uOf", g.model.offset); q.f("uBreath", g.life.breath * g.kind.manner.puff * g.life.size); q.f("uTime", time) }
    private fun still(q: MuProg, t: Thing) { q.v4s("uB", t.life.world, t.model.nb * 3); q.v3("uSc", t.model.scale); q.v3("uOf", t.model.offset); q.f("uBreath", 0f); q.v4("uFur", 0f, 0f, 0f, 0f) }
    private fun place(q: MuProg, t: Spot) { Matrix.setIdentityM(spot, 0); Matrix.translateM(spot, 0, t.x, t.y, t.z); Matrix.rotateM(spot, 0, t.turn, 0f, 1f, 0f); Matrix.scaleM(spot, 0, t.size, t.size, t.size); q.m("uModel", spot) }
    private fun hide(g: Guest) {
        val k = g.kind; val m = g.model; val h = g.hide ?: return; bones(skin, g); skin.v4("uFur", 0f, 0f, 0f, 0f); skin.tex("uCol", 2, h.col); skin.tex("uNor", 3, h.nor); val z = k.skin; if (z != null && h.pore != 0) { skin.tex("uPore", 4, h.pore); skin.v4("uGrain", z.fine, z.relief, z.tone, z.hollow) } else skin.v4("uGrain", 0f, 0f, 0f, 0f); skin.v4("uMat", k.rough, if (h.nor == 0) 0f else k.relief, k.fuzz, g.life.size * 0.1f); skin.v3("uTint", k.tint); val f = k.fur; if (f == null || stage!!.sizes) skin.v4("uFurB", 0f, 0f, 0f, 0f) else skin.v4("uFurB", f.fine, f.full, f.deep, 0f)
        skin.f("uEyes", if (m.eyes > 0 && k.iris != 0L) 1f else 0f); if (m.eyes > 0) { skin.v4s("uEyeC", m.eyeC, 2); skin.v4s("uEyeN", m.eyeN, 2); GLES30.glUniform3fv(skin.u("uEyeU"), 2, m.eyeU, 0) }
        rgb(k.iris); skin.v3("uIris", c[0], c[1], c[2]); rgb(k.lid); skin.v3("uLid", c[0], c[1], c[2]); skin.v4("uLook", g.life.gazeX, g.life.gazeY, g.life.lid, k.pupil); skin.f("uGlow", 0f)
    }
    private val c = FloatArray(3)
    private fun rgb(v: Long) { c[0] = ((v shr 16) and 255) / 255f; c[1] = ((v shr 8) and 255) / 255f; c[2] = (v and 255) / 255f }

    /** Qui est sous le doigt ? On redessine les animaux dans un seul point, agrandi autour du toucher. */
    private val out = ByteBuffer.allocateDirect(16).order(ByteOrder.nativeOrder())
    private fun pick(t: FloatArray) {
        val nx = t[0] * 2f - 1f; val ny = 1f - t[1] * 2f; Matrix.setIdentityM(pickP, 0); val k = min(w, h) / 6f; pickP[0] = w / k; pickP[5] = h / k; pickP[12] = -nx * pickP[0]; pickP[13] = -ny * pickP[5]; Matrix.multiplyMM(pickVp, 0, pickP, 0, vp, 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, pickFbo); GLES30.glViewport(0, 0, 1, 1); var hit: Guest? = null; val at = FloatArray(3)
        for (z in floatArrayOf(1f, 4f)) { // d'abord juste sous le doigt, puis tout près
            val e = pickP.copyOf(); e[0] *= 12f / z; e[5] *= 12f / z; e[12] = -nx * e[0]; e[13] = -ny * e[5]; Matrix.multiplyMM(pickVp, 0, e, 0, vp, 0)
            picker.use(); picker.m("uVP", pickVp); picker.m("uModel", id); picker.v4("uFur", 0f, 0f, 0f, 0f)
            for (g in cast) { GLES30.glClearBufferuiv(GLES30.GL_COLOR, 0, intArrayOf(0, 0, 0, 0), 0); GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT); bones(picker, g); g.hide?.draw(); out.position(0); GLES30.glReadPixels(0, 0, 1, 1, GLES30.GL_RGBA_INTEGER, GLES30.GL_UNSIGNED_INT, out)
                if (out.getInt(12) != 0) { hit = g; for (i in 0..2) at[i] = (out.getInt(i * 4) / 65535f * 2f - 1f) * g.model.scale[i] + g.model.offset[i]; break } }
            if (hit != null) break
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0); GLES30.glViewport(0, 0, w, h)
        val g = hit; if (g == null) onMiss?.invoke() else onTouch?.invoke(g.kind, at, g.model.names[g.model.boneAt(at[0], at[1], at[2])])
    }

    private companion object { const val TAG = "museum"; const val SHADOW = 2048; const val MOTES = 240 }
}
