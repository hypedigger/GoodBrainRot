package com.goodbrainrot.app.ui.popup

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ===========================================================================
// Le livre animé — une double page : des pièces de papier montées sur des plis (Stand), faites de morceaux articulés
// (Node), et les commandes qu'on touche (Handle) : languettes à tirer, roues à tourner, volets, personnages.
// ===========================================================================

/** Ambiance d'une double page. Couleurs 0xRRGGBB ; [lamp] : point de lumière x, y, z, force. */
internal class Look(
    val bgTop: Int, val bgLow: Int, val table: Int, val table2: Int,
    val key: Int, val keyK: Float, val sky: Int, val ground: Int, val ambK: Float,
    /** Part de lumière que gardent fenêtres et lanternes : 0 en plein jour, 1 la nuit. */
    val night: Float, val lampC: Int = 0xFFC870, val lamp: FloatArray = floatArrayOf(0f, 0.5f, 0.1f, 0f)
)

internal object Looks {
    val DAY = Look(0x8FC7E8, 0xF9E3C0, 0xE58F72, 0xF0B27A, 0xFFF1D6, 2.45f, 0xCFE6FF, 0xD9A98A, 0.62f, 0.12f)
    val GARDEN = Look(0xA6D8C9, 0xFBE9B7, 0xD98B6A, 0xE9B26E, 0xFFF0CC, 2.45f, 0xD4F0EE, 0xC9A070, 0.62f, 0.12f)
    val SEA = Look(0x7FC4E6, 0xE4F1E4, 0x5E8FB8, 0x86B7CE, 0xFFF4DD, 2.4f, 0xC4E6FF, 0x8FA9B8, 0.66f, 0.12f)
    val SUNSET = Look(0x7A6BB0, 0xF6A77C, 0x9A5F86, 0xC67F86, 0xFFC890, 2.2f, 0xB9A6E6, 0xC07A72, 0.52f, 0.45f)
    val DUSK = Look(0x3B3F7E, 0xA9718F, 0x54497F, 0x75608F, 0xD9B8FF, 1.35f, 0x7F86D0, 0x5E4A70, 0.52f, 0.8f)
    val NIGHT = Look(0x141A48, 0x3C3B7A, 0x4A4672, 0x635A86, 0xC4CCF4, 1.0f, 0x6E76B4, 0x4A4068, 0.55f, 1f)
    val STORM = Look(0x37485F, 0x74879A, 0x3E5268, 0x56697D, 0xD0E2FF, 1.4f, 0x8CA3BE, 0x4E5B6B, 0.6f, 0.7f)
    val SPACE = Look(0x120F3A, 0x35246B, 0x443A74, 0x5A4C88, 0xD2CCFA, 1.1f, 0x7068B8, 0x4A3A70, 0.58f, 1f)
}

/** Ce que les morceaux savent du moment présent. */
internal class Ctx {
    @JvmField var time = 0f
    /** Secondes depuis que la double page est grande ouverte (0 avant). */
    @JvmField var age = 0f
    /** Ouverture 0..1. */
    @JvmField var open = 0f
    /** 0 = tout bouge, 1 = tout dort (fin de l'histoire du soir). */
    @JvmField var calm = 0f
    @JvmField var p = FloatArray(0)
    operator fun get(i: Int): Float = if (i in p.indices) p[i] else 0f
    /** Se déplie [delay] secondes après l'ouverture, avec un petit rebond ; se replie avec la page. */
    fun pop(delay: Float): Float {
        val a = age - delay; if (a <= 0f) return 0f
        return (1f - exp(-6.5f * a) * cos(10f * a)) * smooth(0.70f, 0.93f, open)
    }
    fun wave(speed: Float, phase: Float = 0f): Float = sin(time * speed * (1f - 0.45f * calm) + phase) * (1f - 0.75f * calm)
}

/** Un morceau mobile : son maillage, sa place dans le morceau qui le porte, et ce qui l'anime. */
internal class Node {
    @JvmField var mesh: Mesh? = null
    @JvmField val kids = ArrayList<Node>()
    @JvmField var anim: (Node.(Ctx) -> Unit)? = null
    @JvmField var x = 0f; @JvmField var y = 0f; @JvmField var z = 0f
    @JvmField var rx = 0f; @JvmField var ry = 0f; @JvmField var rz = 0f
    @JvmField var sx = 1f; @JvmField var sy = 1f; @JvmField var sz = 1f
    /** Force de la lumière propre, et opacité 0/1 (caché sous 0,02 d'échelle). */
    @JvmField var glow = 1f
    private var bx = 0f; private var by = 0f; private var bz = 0f; private var brx = 0f; private var bry = 0f; private var brz = 0f; private var bs = 1f
    @JvmField val world = FloatArray(16)
    private val local = FloatArray(16)

    fun place(x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float, s: Float) { bx = x; by = y; bz = z; brx = rx; bry = ry; brz = rz; bs = s }
    fun update(parent: FloatArray, c: Ctx) {
        x = bx; y = by; z = bz; rx = brx; ry = bry; rz = brz; sx = bs; sy = bs; sz = bs; glow = 1f
        anim?.invoke(this, c)
        M4.trs(local, x, y, z, rx, ry, rz, sx, sy, sz); M4.mul(world, parent, local)
        for (i in kids.indices) kids[i].update(world, c)
    }
    val hidden get() = abs(sx) < 0.02f || abs(sy) < 0.02f
}

/** Une pièce montée sur la page : [side] -1 à gauche, 0 à cheval sur la reliure, 1 à droite. */
internal class Stand(@JvmField val side: Int, @JvmField val x: Float, @JvmField val z: Float, @JvmField val y: Float, @JvmField val delay: Float, @JvmField val fall: Float, @JvmField val flat: Boolean, @JvmField val root: Node) {
    /** Redressement 0..1 et sa vitesse (ressort). */
    @JvmField var rise = 0f; @JvmField var vel = 0f
    @JvmField val fl = FloatArray(16); @JvmField val fr = FloatArray(16)
    @JvmField val nl = FloatArray(9); @JvmField val nr = FloatArray(9)
}

internal enum class Pull { POKE, FLAP, TAB, WHEEL }

/**
 * Quelque chose à toucher : une ellipse ([hx], [hy], [hw], [hh]) dans le plan z = [hz] de [node], qui commande le réglage
 * [param]. Une languette glisse dans la direction ([dx], [dy], [dz]) du repère de sa pièce, sur cette longueur.
 */
internal class Handle(
    @JvmField val pull: Pull, @JvmField val param: Int, @JvmField val stand: Stand, @JvmField val node: Node,
    @JvmField val hx: Float, @JvmField val hy: Float, @JvmField val hz: Float, @JvmField val hw: Float, @JvmField val hh: Float,
    @JvmField val dx: Float, @JvmField val dy: Float, @JvmField val dz: Float, @JvmField val sound: Int, @JvmField val fx: Int, @JvmField val choice: Int
)

/** Un réglage de la page : ressort (personnage touché), volet (0 ou 1), languette (0..1), roue (tours, sans fin). */
internal class Param(@JvmField val pull: Pull, @JvmField val start: Float) { @JvmField var v = start; @JvmField var vel = 0f; @JvmField var to = start; @JvmField var held = false
    fun step(dt: Float) { when (pull) {
        Pull.POKE -> { vel += (-190f * v - 9f * vel) * dt; v += vel * dt }
        Pull.FLAP -> { vel += (150f * (to - v) - 13f * vel) * dt; v += vel * dt }
        Pull.TAB -> if (held) { v += (to - v) * (1f - exp(-28f * dt)); vel = 0f }
        Pull.WHEEL -> if (!held) { v += vel * dt; vel *= exp(-1.1f * dt) }
    } }
    fun reset() { v = start; vel = 0f; to = start; held = false }
}

internal object Fx { const val NONE = 0; const val STARS = 1; const val CONFETTI = 2; const val DROPS = 3; const val HEARTS = 4; const val LEAVES = 5; const val SNOW = 6 }

/** Une double page prête à être montrée. [paint] dessine le fond des deux pages (x de -1 à 1, z de -PAGE_Z à PAGE_Z). */
internal class Spread(var look: Look, val stands: List<Stand>, val handles: List<Handle>, val params: List<Param>, val paint: Paper.() -> Unit, val ambient: Int) {
    val ctx = Ctx().also { it.p = FloatArray(params.size) }
    /** Images du fond : gauche, droite (préparées hors du fil de rendu). */
    @Volatile var pages: Array<PageTex>? = null
    var choice = -1
    /** Pose la lampe de la page (point chaud qui éclaire autour de lui). */
    fun withLamp(x: Float, y: Float, z: Float, k: Float): Spread { look = Look(look.bgTop, look.bgLow, look.table, look.table2, look.key, look.keyK, look.sky, look.ground, look.ambK, look.night, look.lampC, floatArrayOf(x, y, z, k)); return this }
    fun update(dt: Float) { for (i in params.indices) { params[i].step(dt); ctx.p[i] = params[i].v } }
    fun shut() { for (p in params) p.reset(); for (s in stands) { s.rise = 0f; s.vel = 0f }; ctx.age = 0f }
}

// ------------------------------------------------------------------------------------------ écriture des pages

@DslMarker internal annotation class Fold

@Fold internal class SpreadMaker(private val look: Look) {
    private val stands = ArrayList<Stand>(); internal val handles = ArrayList<Handle>(); internal val params = ArrayList<Param>()
    private var paint: Paper.() -> Unit = { }
    var ambient = Fx.NONE
    fun poke() = add(Pull.POKE, 0f)
    fun flap(open: Boolean = false) = add(Pull.FLAP, if (open) 1f else 0f)
    fun tab(at: Float = 0f) = add(Pull.TAB, at)
    fun wheel() = add(Pull.WHEEL, 0f)
    private fun add(k: Pull, s: Float): Int { params.add(Param(k, s)); return params.size - 1 }
    fun paint(b: Paper.() -> Unit) { paint = b }

    /** Pièce dressée : à cheval sur la reliure ([x] = 0 et [spine]), ou sur la page où se trouve [x]. */
    fun stand(x: Float, z: Float, delay: Float = 0f, spine: Boolean = false, y: Float = 0f, back: Boolean = z > 0.05f, b: NodeMaker.() -> Unit) = mount(x, z, delay, spine, y, back, false, b)
    /** Pièce posée à plat sur la page (languettes, roues) : z du morceau = au-dessus de la page, y = vers le fond. */
    fun lay(x: Float, z: Float, b: NodeMaker.() -> Unit) = mount(x, z, 0f, false, 0.003f, false, true, b)
    private fun mount(x: Float, z: Float, delay: Float, spine: Boolean, y: Float, back: Boolean, flat: Boolean, b: NodeMaker.() -> Unit) {
        val root = Node(); val s = Stand(if (spine) 0 else if (x < 0f) -1 else 1, x, z, y, delay, if (back) -1f else 1f, flat, root)
        stands.add(s); NodeMaker(root, this, s).also(b).done()
    }
    fun make() = Spread(look, stands, handles, params, paint, ambient)
}

@Fold internal class NodeMaker(private val node: Node, private val sm: SpreadMaker, private val stand: Stand) {
    private val art = Art()
    /** Papier fixe de ce morceau. */
    fun art(b: Art.() -> Unit) { art.b() }
    /** Morceau mobile porté par celui-ci. */
    fun part(x: Float = 0f, y: Float = 0f, z: Float = 0f, rx: Float = 0f, ry: Float = 0f, rz: Float = 0f, s: Float = 1f, anim: (Node.(Ctx) -> Unit)? = null, b: NodeMaker.() -> Unit) {
        val n = Node(); n.place(x, y, z, rx, ry, rz, s); n.anim = anim; node.kids.add(n)
        NodeMaker(n, sm, stand).also(b).done()
    }
    fun anim(a: Node.(Ctx) -> Unit) { node.anim = a }
    /** Zone à toucher. */
    fun touch(param: Int, hx: Float, hy: Float, hw: Float, hh: Float, hz: Float = 0.02f, dx: Float = 0f, dy: Float = 0f, dz: Float = 0f, sound: Int = Snd.POP, fx: Int = Fx.STARS, choice: Int = -1) {
        if (param < 0) return            // (une porte qui ne s'ouvre pas)
        sm.handles.add(Handle(sm.params[param].pull, param, stand, node, hx, hy, hz, hw, hh, dx, dy, dz, sound, fx, choice))
    }
    internal fun done() { if (!art.empty) node.mesh = art.build() }
    /** Pour les figures : un réglage de plus sur la page. */
    fun newPoke() = sm.poke()
}

internal fun spread(look: Look, b: SpreadMaker.() -> Unit): Spread = SpreadMaker(look).also(b).make()

/** Sons du livre : seulement des sons déjà dans l'appli (voir StorySounds). */
internal object Snd { const val POP = 0; const val WOOD = 1; const val WATER = 2; const val CHIME = 3; const val LEAF = 4; const val BELL = 5; const val SOFT = 6; const val PAPER = 7; const val BUBBLE = 8; const val NONE = 9 }

/** Repères des pièces selon la position des deux pages (angles [a] à droite, [b] à gauche ; b > a). */
internal object Folding {
    private val pt = FloatArray(3)
    /** Colonnes X, Y, Z et origine d'un repère affine ; [n] = matrice des normales (inverse transposée, au signe près). */
    private fun frame(m: FloatArray, n: FloatArray, xx: Float, xy: Float, dx: Float, dy: Float, dz: Float, zx: Float, zy: Float, zz: Float, ox: Float, oy: Float, oz: Float) {
        m[0] = xx; m[1] = xy; m[2] = 0f; m[3] = 0f; m[4] = dx; m[5] = dy; m[6] = dz; m[7] = 0f
        m[8] = zx; m[9] = zy; m[10] = zz; m[11] = 0f; m[12] = ox; m[13] = oy; m[14] = oz; m[15] = 1f
        // Y x Z, Z x X, X x Y
        n[0] = dy * zz - dz * zy; n[1] = dz * zx - dx * zz; n[2] = dx * zy - dy * zx
        n[3] = zy * 0f - zz * xy; n[4] = zz * xx - zx * 0f; n[5] = zx * xy - zy * xx
        n[6] = xy * dz - 0f * dy; n[7] = 0f * dx - xx * dz; n[8] = xx * dy - xy * dx
    }

    /**
     * Angle sous lequel une pièce plate tient contre une feuille courbée sans la traverser : la corde la plus haute de la feuille
     * quand elle porte la pièce à droite ([under] vrai), la plus basse quand elle la porte à gauche.
     */
    private fun lean(s: Sheet, z: Float, under: Boolean): Float {
        val flat = s.angle(0.35f, z); val w = min(1f, abs(s.lead) * 4f); if (w < 0.01f || s.stiff) return flat
        s.point(if ((s.lead > 0f) == under) 0.9f else 0.25f, z, pt)
        return lerp(flat, kotlin.math.atan2(pt[1] - s.y0, pt[0]), w)
    }

    /** Place [s] ; [right] et [left] : les feuilles qui portent la double page ; [open] : leur angle d'ouverture. */
    fun place(s: Stand, right: Sheet, left: Sheet, open: Float, dt: Float, calm: Float) {
        val goal = if (s.flat) 1f else if (s.side == 0) smooth(0.05f, 0.95f, open / PIF) else standRise(open, s.delay)
        // le papier dépasse un peu, revient, se cale
        s.vel += (230f * (goal - s.rise) - lerp(13f, 24f, calm) * s.vel) * dt; s.rise += s.vel * dt
        if (open < 0.5f) { s.rise = goal; s.vel = 0f }
        val c = s.z
        if (s.side == 0) {
            // moyenne des angles sur la partie collée
            val a = lean(right, c, true); val b = max(a, lean(left, c, false))
            val mid = (a + b) / 2f
            val tilt = (vFoldTilt(b - a, 1.12f) + (goal - s.rise) * 0.9f) * s.fall
            val ct = cos(tilt); val st = sin(tilt); val dx = cos(mid) * ct; val dy = sin(mid) * ct
            val oy = right.y0 + s.y
            frame(s.fr, s.nr, cos(a), sin(a), dx, dy, st, 0f, 0f, 1f, 0f, oy, c)
            frame(s.fl, s.nl, -cos(b), -sin(b), dx, dy, st, 0f, 0f, 1f, 0f, oy, c)
        } else {
            val sh = if (s.side > 0) right else left
            sh.point(min(1f, abs(s.x)), c, pt)
            val a = pt[2]; val k = s.side.toFloat()
            val xx = cos(a) * k; val xy = sin(a) * k; val nx = -sin(a) * k; val ny = cos(a) * k
            if (s.flat) {
                // x de la pièce le long de la page, y vers le fond, z au-dessus
                frame(s.fr, s.nr, xx, xy, 0f, 0f, -1f, nx, ny, 0f, pt[0] + nx * s.y, pt[1] + ny * s.y, c)
            } else {
                val tilt = (1f - s.rise).coerceIn(-0.25f, 1f) * PIF / 2f * s.fall
                val ct = cos(tilt); val st = sin(tilt)
                // en se couchant, l'épaisseur s'écrase : la pièce tient entre deux pages fermées
                val thin = max(0.04f, min(1f, s.rise * 1.6f))
                frame(s.fr, s.nr, xx, xy, nx * ct, ny * ct, st, -nx * st * thin * 0.6f, -ny * st * thin * 0.6f, lerp(0.25f, 1f, thin), pt[0] + nx * s.y, pt[1] + ny * s.y, c)
            }
            s.fr.copyInto(s.fl); s.nr.copyInto(s.nl)
        }
        // pages presque refermées : la pièce se tasse vers son point de colle, elle ne perce jamais la feuille courbée
        val q = smooth(0.03f, 0.14f, open / PIF); if (!s.flat && q < 1f) for (i in 0..10) { s.fr[i] *= q; s.fl[i] *= q }
    }
}
