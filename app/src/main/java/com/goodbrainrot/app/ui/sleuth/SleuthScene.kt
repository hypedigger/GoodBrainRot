package com.goodbrainrot.app.ui.sleuth

import android.opengl.Matrix
import com.goodbrainrot.app.ui.forest.Actor
import com.goodbrainrot.app.ui.forest.Backdrop
import com.goodbrainrot.app.ui.forest.CLOTH
import com.goodbrainrot.app.ui.forest.ForestLight
import com.goodbrainrot.app.ui.forest.ForestScene
import com.goodbrainrot.app.ui.forest.Mood
import com.goodbrainrot.app.ui.forest.Orbit
import com.goodbrainrot.app.ui.forest.Portrait
import com.goodbrainrot.app.ui.forest.Rig
import com.goodbrainrot.app.ui.forest.SMOOTH
import com.goodbrainrot.app.ui.forest.WOOD
import com.goodbrainrot.app.ui.forest.loupe
import com.goodbrainrot.app.ui.forest.rope
import com.goodbrainrot.app.ui.forest.wild
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.STex
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random

/** Ce que l'enfant a touché dans le lieu. */
internal sealed class Touch { data class At(val spot: Spot) : Touch(); data object Witness : Touch(); data object Sleeper : Touch() }

/**
 * L'image d'une enquête : le lieu en volume où l'on cherche, et le carnet posé sur la table où l'on réfléchit. L'écran décide de
 * l'histoire ; ici on la joue. Toutes les demandes passent par [ask], pour n'arriver qu'entre deux images.
 */
internal class SleuthScene(picture: (String) -> STex?) : ForestScene("Sleuth", picture) {
    private lateinit var trifles: Trifles; private lateinit var glass: SMesh; private lateinit var gear: Gear; private lateinit var desk: SMesh; private lateinit var tools: SMesh
    @Volatile private var place: Place? = null; @Volatile private var tale: Tale? = null; private var far: Backdrop? = null; private val fars = HashMap<String, Backdrop>()
    private val asked = ConcurrentLinkedQueue<() -> Unit>()
    private fun ask(block: () -> Unit) { asked.add(block) }

    // ------------------------------------------------------------------ la distribution
    private class Cast(val case: Case, val suspects: List<Actor>, val witness: Actor, val sleeper: Actor) { val cards = suspects.map { Portrait(it) }; val all = suspects + witness + sleeper }
    @Volatile private var cast: Cast? = null
    /** L'affaire demandée : tant que ses acteurs ne sont pas là, ceux de la précédente ne comptent pas. */
    @Volatile private var due: Case? = null
    /** Une nouvelle affaire : son lieu puis ses acteurs se fabriquent en arrière-plan, les deux amis d'abord. */
    fun play(c: Case) {
        due = c
        val new = Cast(c, c.suspects.map { it.actor(0.85f) }, Suspect(c.witness, Head.NONE, Neck.NONE, Hand.NONE).actor(), Suspect(c.sleeper, Head.NONE, Neck.NONE, Hand.NONE).actor())
        for (a in new.suspects) a.extra = { r, _ -> if (mode == BOOK && a.holds && !a.busy) { r.hx = 0.28f; r.hy = 0.62f; r.hz = 0.36f; r.hout = 6f }; bend(a, r) }
        for (a in listOf(new.witness, new.sleeper)) a.extra = { r, _ -> bend(a, r) }
        ask { cast = null }
        later { val b = MB(); val old = place; val oldTale = tale; val home = if (old?.site == c.affair.site && old.site != Site.POND) old else site(b, c.affair.site, c.affair); val story = stage(b, c.affair, home); val f = synchronized(fars) { fars.getOrPut(home.painting) { Backdrop(picture, home.painting, home.horizon) } }
            if (home !== old) warm(home.all); warm(story.all)
            ask { if (old != null && old !== home) old.all.forEach { it.free(gen) }; oldTale?.all?.forEach { it.free(gen) }; place = home; fitted = null; tale = story; far = f; cast = new; mode = PLACE; act = Act.WAIT; sorry = false; gift = -1; t = 0f; lit = 1f; open.fill(0f); goal.fill(0f); from = null; joke = null; note = 0f; sweep()
                if (viewH > viewW) story.marks.friendTall.let { wx = it[0]; wz = it[1] } else story.marks.friend.let { wx = it[0]; wz = it[1] } } }
        hire(new.witness, new.sleeper, *new.suspects.toTypedArray())
    }
    private var guests: List<Actor> = emptyList()
    private fun bend(a: Actor, r: Rig) { if (mode == PLACE && act == Act.FEAST) { val i = guests.indexOf(a); if (i >= 0) tale?.pose(this, a, i, r, t) } }
    /** Les deux amis sont là : l'histoire peut commencer. */
    val present: Boolean get() = cast?.let { it.case === due && it.witness.beast != null && it.sleeper.beast != null && (tale?.crowded != true || everybody) } == true && frames > 2
    val everybody: Boolean get() = cast?.let { c -> c.case === due && c.all.all { it.beast != null } } == true

    // ------------------------------------------------------------------ l'histoire
    private enum class Act { WAIT, INTRO, SEEK, TALK, REVEAL, FEAST }
    private var act = Act.WAIT; private var t = 0f; private var was = -1f; @Volatile private var mode = DESK
    private var lit = 1f; private val open = FloatArray(Spot.entries.size); private val goal = FloatArray(Spot.entries.size); private val speed = FloatArray(Spot.entries.size)
    private var phase = Phase.GONE; private var from: FloatArray? = null
    /** L'introduction est finie : la chose n'est plus là. */
    @Volatile var gone = false; private set
    private fun go(a: Act) { act = a; t = 0f; was = -1f }
    fun intro() { gone = false; ask { mode = PLACE; go(Act.INTRO); phase = Phase.BEFORE; lit = 1f; orbit.pose(-6f, 12f, 1f) } }
    fun skipIntro() = ask { val s = tale ?: return@ask; if (act == Act.INTRO && t < s.span - 0.5f) { t = s.span - 0.5f; was = t } }
    /** On cherche : la caméra montre tout le lieu. */
    fun seek() = ask { mode = PLACE; sorry = false; phase = Phase.GONE; if (act != Act.SEEK) go(Act.SEEK); who = null; focus = null; joke = null; note = 0f; goal.fill(0f); cast?.let { it.witness.lookAhead(); it.sleeper.lookAhead() } }
    /** On attend qu'un témoin soit touché : celui qui sait fait signe de la main une fois. */
    fun talk() = ask { mode = PLACE; phase = Phase.GONE; go(Act.TALK); who = null; focus = null; joke = null; note = 0f; goal.fill(0f) }
    private var who: Actor? = null
    /** [witness] ou l'autre ami répond, pendant [sec]. */
    fun speak(witness: Boolean, sec: Float) = ask { val c = cast ?: return@ask; val a = if (witness) c.witness else c.sleeper; who = a; a.stop(); a.talk(sec); if (witness) a.play(Actor.Do.NOPE, 0.01f) else a.play(Actor.Do.SHY, sec); snd("br_squeeze", 0.25f, 1.5f) }

    /** On les touche pour rire. */
    fun tickle(witness: Boolean) = ask { val c = cast ?: return@ask; val a = if (witness) c.witness else c.sleeper; if (!a.busy) { a.hop(); a.laugh(0.9f); snd("br_squeeze", 0.25f, 1.4f) } }
    /** Le farceur a dit où est la chose : il attend, dans le lieu, qu'on aille la chercher. */
    fun hunt() = ask { go(Act.SEEK); sorry = true; focus = null; joke = null; note = 0f; goal.fill(0f) }
    private var sorry = false

    /** Ouvre une cachette : [found] vrai, le petit mot en sort ; sinon une surprise pour rire. */
    fun look(s: Spot, found: Boolean, surprise: Joke) = ask { val k = place ?: return@ask
        goal.fill(0f); goal[s.ordinal] = 1f; focus = s; focusT = 0f; popped = false; joke = if (found) null else surprise; note = if (found) 0.001f else 0f; snd(if (s in SOFT) "gz_swish" else "rl_wood_1", 0.6f, 1f)
        for (a in listOfNotNull(cast?.witness, cast?.sleeper)) { val p = k.mouth(s); a.lookAt(p[0], p[1] + 0.2f, p[2]) }
    }
    /** Une cachette qui n'a rien à dire maintenant : elle frémit seulement. */
    fun rattle(s: Spot) = ask { speed[s.ordinal] += 1.6f; snd("gz_swish", 0.35f, 1.3f); cast?.witness?.let { if (!it.busy) it.laugh(0.8f) } }
    private var focus: Spot? = null; private var focusT = 0f; private var popped = false; private var joke: Joke? = null; private var note = 0f
    /** Le farceur arrive, tout penaud. */
    fun reveal() = ask { mode = PLACE; phase = Phase.GONE; go(Act.REVEAL); focus = null; joke = null; note = 0f; goal.fill(0f); who = null }
    /** La chose sort de sa cachette ([s] null : le farceur la tenait) et revient à sa place. */
    fun feast(s: Spot?) = ask { val k = place ?: return@ask; mode = PLACE; go(Act.FEAST); phase = Phase.HOME; goal.fill(0f); if (s != null) goal[s.ordinal] = 1f; focus = null; joke = null; note = 0f; from = if (s != null) k.mouth(s) else (tale?.marks ?: k.marks).feast.let { floatArrayOf(it[0], 0.6f, it[1] + 0.25f) }; round = 0; snd("gz_swish", 0.6f, 0.9f) }
    private var round = 0

    // ------------------------------------------------------------------ le carnet
    /** Places des portraits (centre x, y, demi-largeur, demi-hauteur en parts d'écran) et pages (gauche, haut, droite, bas), mesurées par l'écran. */
    fun lay(cards: List<FloatArray>, pages: List<FloatArray>) = ask { slots = cards; if (pages != sheets || cards.size != slotted) { sheets = pages; slotted = cards.size; bound = null } }
    private var slots: List<FloatArray> = emptyList(); private var slotted = 0; private var sheets: List<FloatArray> = emptyList(); private var bound: Any? = null; private var paper: SMesh? = null
    fun book() = ask { mode = BOOK; t = 0f; act = Act.WAIT; cast?.suspects?.forEach { it.stop(); it.lookAhead() } }
    private val fold = FloatArray(8); private val foldTo = FloatArray(8); private val foldV = FloatArray(8)
    fun fold(i: Int, down: Boolean) = ask { foldTo[i] = if (down) 1f else 0f; snd(if (down) "rl_paper_1" else "rl_paper_2", 0.7f, 1f) }
    fun unfoldAll() = ask { fold.fill(0f); foldTo.fill(0f); foldV.fill(0f) }
    /** Le suspect se relève poliment et montre ce qu'il porte. */
    fun protest(i: Int, p: com.goodbrainrot.app.ui.sleuth.Part) = ask { foldTo[i] = 0f; val a = cast?.suspects?.getOrNull(i) ?: return@ask; a.play(when (p) { com.goodbrainrot.app.ui.sleuth.Part.HEAD -> Actor.Do.HAT; com.goodbrainrot.app.ui.sleuth.Part.NECK -> Actor.Do.SCARF; com.goodbrainrot.app.ui.sleuth.Part.HAND -> Actor.Do.HAND }, 2.6f); snd("rl_paper_3", 0.7f, 1.1f) }
    /** Un pli léger du doigt : la carte frémit avant de se rabattre. */
    fun nudge(i: Int) = ask { foldV[i] += 1.6f }
    /** La table seule, sous le tableau des enquêtes. */
    fun rest() { gift = -1; ask { mode = DESK; act = Act.WAIT; focus = null } }
    /** L'enfant a gagné la belle loupe : c'est elle qui grossit. */
    @Volatile var golden = false
    /** Ce que gagne la fin d'un chapitre (0 à 2) : il tourne dans la lumière au-dessus de la fête ; -1 : rien. */
    @Volatile var gift = -1; private var giftT = 0f
    /** Celui qu'on a démasqué : sa carte grandit et il a l'air surpris. */
    @Volatile var chosen = -1
    fun caught(i: Int) = ask { cast?.suspects?.getOrNull(i)?.let { it.stop(); it.play(Actor.Do.WOW, 1.6f) }; snd("vv_pick3", 0.6f, 1f) }

    // ------------------------------------------------------------------ le doigt
    val orbit = Orbit(26f, 6f, 24f, 2.6f)
    @Volatile private var fx = 0.5f; @Volatile private var fy = 0.5f; @Volatile private var held = false; private var lens = 0f; private var lx = 0.5f; private var ly = 0.5f
    /** Le doigt glisse : la loupe le suit, et la pièce tourne un peu avec lui. */
    fun finger(x: Float, y: Float) { fx = x; fy = y; held = true; orbit.az = (x - 0.5f) * 44f; orbit.el = 13f + (y - 0.5f) * 14f }
    fun lift() { held = false }
    /** Le milieu d'une cachette ; celui du témoin. */
    fun at(s: Spot): FloatArray = place?.spot(s) ?: floatArrayOf(0f, 0.4f, 0f)
    fun friend(): FloatArray = cast?.witness?.let { floatArrayOf(it.x, 0.42f, it.z) } ?: floatArrayOf(0f, 0.4f, 0f)
    private val pt = FloatArray(2); private val pu = FloatArray(2)
    /** Ce qui se trouve sous (x, y) (parts d'écran) ; null : rien qui s'ouvre. */
    fun pick(x: Float, y: Float): Touch? {
        val k = place; if (k == null || !ready || mode != PLACE) return null; var best: Touch? = null; var near = 1.12f; val asp = viewW.toFloat() / max(1, viewH)
        fun test(o: Touch, wx: Float, wy: Float, wz: Float, r: Float, k: Float) { if (!where(wx, wy, wz, pt) || !where(wx, wy + r, wz, pu)) return; val rr = max(abs(pt[1] - pu[1]), 0.045f); val dx = (x - pt[0]) * asp; val dy = y - pt[1]; val d = sqrt(dx * dx + dy * dy) / rr * k; if (d < near) { near = d; best = o } }
        for (s in k.site.spots + listOfNotNull(cast?.case?.affair?.home)) { val p = k.spot(s); test(Touch.At(s), p[0], p[1], p[2], p[3], 1f) }
        cast?.let { c -> for ((o, a) in listOf(Touch.Witness to c.witness, Touch.Sleeper to c.sleeper)) if (a.beast != null) test(o, a.x, 0.42f, a.z, 0.40f, 0.9f) }
        return best
    }

    // ------------------------------------------------------------------ fabrication
    init { light.expo = 0.6f; load() }
    override fun build() {
        earth(); val b = MB(); trifles = Trifles(b); glass = loupe(b); gear = Gear(b)
        desk = take(b) { val r = Random(5); for (i in 0 until 11) { var x = -7.2f + r.nextFloat(); while (x < 7f) { val l = 4.5f + 3f * r.nextFloat(); b.wild(WOOD, 0.14f) { b.paint(rgb(0x7A5238), 0.80f + 0.30f * r.nextFloat()); b.brick(x + l / 2f, -0.10f, -2.75f + i * 0.55f, l / 2f - 0.004f, 0.10f, 0.272f, 0.02f) }; x += l } } }
        tools = take(b) { // un crayon, un gland : posés au bord de la table
            b.push(); b.rotate(78f, 0f, 1f, 0f); b.wild(WOOD, 0.22f) { b.paint(rgb(0xD0702E)); b.rope(floatArrayOf(-0.75f, 0.055f, 0f, 0.62f, 0.055f, 0f), 0.052f, 0.052f, 6, 1); b.paint(rgb(0xE8C99A)); b.rope(floatArrayOf(0.62f, 0.055f, 0f, 0.80f, 0.040f, 0f), 0.050f, 0.014f, 12, 2); b.paint(rgb(0x2C2A2C)); b.rope(floatArrayOf(0.79f, 0.040f, 0f, 0.84f, 0.036f, 0f), 0.016f, 0.004f, 8, 1) }; b.wild(SMOOTH, 0.4f) { b.paint(rgb(0xC79A4A)); b.rope(floatArrayOf(-0.86f, 0.055f, 0f, -0.75f, 0.055f, 0f), 0.056f, 0.056f, 14, 1); b.paint(rgb(0xC9685E)); b.pebble(-0.90f, 0.055f, 0f, 0.07f, 0.052f, 0.052f, 10, 14) }; b.pop() }
        warm(trifles.all); warm(listOf(glass, desk, tools)); warm(gear.all)
    }
    private fun site(b: MB, s: Site, a: Affair): Place = when (s) { Site.KITCHEN -> Kitchen(b); Site.MARKET -> Market(b); Site.SNOW -> Snow(b); Site.ATTIC -> Attic(b); Site.GARDEN -> Garden(b); Site.POND -> Pond(b, a == Affair.GHOST) }
    private fun stage(b: MB, a: Affair, p: Place): Tale = when (a) { Affair.CAKE -> CakeTale(b, p); Affair.CARROTS -> CarrotTale(b, p); Affair.LETTER -> LetterTale(b, p); Affair.SCARF -> ScarfTale(b, p); Affair.SNOWMAN -> GreenTale(b, p); Affair.TEDDY -> TeddyTale(b, p); Affair.LIBRARY -> LibraryTale(b, p); Affair.BELL -> BellTale(b, p); Affair.LANTERNS -> LanternTale(b, p); Affair.GHOST -> GhostTale(b, p); Affair.SOCKS -> SocksTale(b, p); Affair.PARTY -> PartyTale(b, p) }
    /** Le carnet, aux mesures de l'écran : couverture de cuir, tranche de feuilles, pages, et une fenêtre sombre sous chaque portrait. */
    private fun bind(hw: Float, hh: Float) {
        if (slots.isEmpty() || sheets.isEmpty() || (bound == sheets && slotted == slots.size)) return; bound = sheets; val pages = sheets; val cards = slots
        later { val b = MB(); val r = Random(9)
            val wx = { f: Float -> (f * 2f - 1f) * hw * NIGH }
            val wz = { f: Float -> (f * 2f - 1f) * hh * NIGH }
            val m = take(b) { val l = wx(pages.first()[0]); val rr = wx(pages.last()[2]); val top = wz(pages.first()[1]); val bot = wz(pages.first()[3]); val cx = (l + rr) / 2f; val cz = (top + bot) / 2f
                b.wild(CLOTH, 0.10f) { b.paint(rgb(0x6E3B2A)); b.brick(cx, 0.03f, cz, (rr - l) / 2f + 0.07f, 0.03f, (bot - top) / 2f + 0.07f, 0.03f) }
                for (p in pages) { val a = wx(p[0]); val c = wx(p[2])
                    for (i in 0..3) b.wild(SMOOTH, 0.02f) { b.paint(rgb(0xEFE3C8), 0.80f + 0.05f * i); b.brick((a + c) / 2f + 0.006f * (r.nextFloat() - 0.5f), 0.050f + 0.016f * i, cz + 0.006f * (r.nextFloat() - 0.5f), (c - a) / 2f - 0.004f * i, 0.011f, (bot - top) / 2f - 0.004f * i, 0.010f) }
                    b.wild(SMOOTH, 0.02f) { val n = 24; val q = FloatArray((n + 1) * (n + 1) * 3); val ref = FloatArray(q.size) { if (it % 3 == 1) 1f else 0f }; val cl = FloatArray((n + 1) * (n + 1) * 4); val left = pages.size > 1 && p === pages.first(); val right = pages.size > 1 && !left
                        for (i in 0..n) for (j in 0..n) { val u = j / n.toFloat(); val v = i / n.toFloat(); val k = i * (n + 1) + j; val seam = if (left) 1f - u else if (right) u else 1f; val dip = exp(-seam * 9f); q[k * 3] = a + 0.012f + (c - a - 0.024f) * u; q[k * 3 + 1] = 0.166f - 0.05f * dip; q[k * 3 + 2] = top + 0.012f + (bot - top - 0.024f) * v
                            val e = min(min(u, 1f - u), min(v, 1f - v)); val s = (0.93f + 0.07f * min(1f, e * 12f)) * (1f - 0.30f * dip); cl[k * 4] = 0.90f * s; cl[k * 4 + 1] = 0.83f * s * (0.99f + 0.01f * s); cl[k * 4 + 2] = 0.68f * s; cl[k * 4 + 3] = 1f - 0.35f * dip }
                        b.grid(n + 1, n + 1, q, FloatArray((n + 1) * (n + 1) * 2), ref, cl, false) } }
                // la place de chaque photo, un peu creusée, avec ses quatre coins de papier
                for (s in cards) { val x = wx(s[0]); val z = wz(s[1]); val sw = s[2] * 2f * hw; val sh = s[3] * 2f * hh
                    b.wild(SMOOTH, 0f) { b.paint(rgb(0xB9A57F)); b.brick(x, 0.168f, z, sw * 0.97f, 0.003f, sh * 0.97f, 0.002f); b.paint(rgb(0xD6C49C)); b.brick(x, 0.170f, z + 0.01f, sw * 0.94f, 0.003f, sh * 0.955f, 0.002f) } }
                b.wild(CLOTH, 0.15f) { b.paint(rgb(0xB23A34)); val x = if (pages.size > 1) wx(pages.first()[2]) else rr - 0.18f; b.brick(x + 0.03f, 0.172f, bot + 0.02f, 0.035f, 0.004f, 0.16f, 0.003f) } }
            warm(listOf(m)); ask { paper?.free(gen); paper = m } }
    }

    // ------------------------------------------------------------------ une image
    private val m = FloatArray(16); private var wideNow = 4.6f; private var tallNow = 3.3f
    private fun near(c: Float, to: Float, dt: Float, k: Float = 6f) = c + (to - c) * (1f - exp(-dt * k))
    override val mirrorY: Float get() = if (mode == PLACE) place?.mirror ?: Float.NaN else Float.NaN
    override fun frame(dt: Float) {
        while (true) { val q = asked.poll() ?: break; q() }
        was = t; t += dt; if (was < dt * 0.5f) was = -1f; beasts.clear(); light.balls.fill(0f); light.focusFar = 1e4f; light.blurFar = 0f; light.blurNear = 0f; back[3] = 0f
        for (i in fold.indices) { foldV[i] += ((foldTo[i] - fold[i]) * 150f - foldV[i] * 17f) * dt; fold[i] = (fold[i] + foldV[i] * dt).coerceIn(0f, 1.06f); if (fold[i] >= 1.05f || fold[i] <= 0f) foldV[i] *= -0.25f }
        val p = place; val s = tale; if (mode != PLACE || p == null || s == null) page(dt) else room(p, s, dt)
        dusts(dt)
    }

    private fun page(dt: Float) {
        ForestLight.golden(light, 6f); light.set(light.keyDir, -0.55f, 0.74f, -0.38f); light.set(light.keyCol, 2.5f, 1.95f, 1.35f); light.set(light.sky, 0.36f, 0.38f, 0.46f); light.fogK = 0f; light.expo = 0.62f; light.grade[1] = 0.45f; light.grade[2] = 1f
        val hh = 6f * tan(Math.toRadians(15.0)).toFloat(); val hw = hh * viewW / max(1, viewH); camera(0f, 6f, 0f, 0f, 0f, 0f, 30f, 1f, 9f, 0f, 0f, 0f, 0f, -1f); shadowBox(0f, 0f, 0f, max(hw, hh) + 0.3f)
        val open = mode == BOOK; if (open) bind(hw, hh); Matrix.setIdentityM(m, 0); if (viewH > viewW) Matrix.rotateM(m, 0, 90f, 0f, 1f, 0f); put(desk, m, 0f, false, false); if (open) paper?.let { Matrix.setIdentityM(m, 0); put(it, m, 0f, true, false).twoSided = true }
        if (open && sheets.isNotEmpty()) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, (sheets.last()[2] * 2f - 1f) * hw + 0.20f, 0f, 0.15f * hh); put(tools, m, 0f, true, false) }
        if (mode == DESK && gift >= 0) prize(0f, 0.05f, 0f, dt, true)
        look(1f)
    }
    private fun prize(x: Float, y: Float, z: Float, dt: Float, flat: Boolean) { giftT += dt; val q = min(1f, giftT * 1.6f); val pop = q * (1f + 0.35f * sin(q * 3.1416f)); Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, y, z)
        if (flat) { Matrix.rotateM(m, 0, if (gift == 1) -42f else -90f, 1f, 0f, 0f); if (gift == 1) Matrix.rotateM(m, 0, 30f, 0f, 1f, 0f); val k = floatArrayOf(0.42f, 1.55f, 3.0f)[gift]; Matrix.scaleM(m, 0, k, k, k); if (gift == 0) Matrix.translateM(m, 0, -0.50f, 0.50f, 0.1f) } else { Matrix.rotateM(m, 0, 30f * sin(clock * 1.4f) + 360f * (1f - q), 0f, 1f, 0f); if (gift == 1) Matrix.rotateM(m, 0, 10f, 1f, 0f, 0f); val k = floatArrayOf(0.25f, 1.05f, 1.35f)[gift] * pop; Matrix.scaleM(m, 0, k, k, k); if (gift == 0) Matrix.translateM(m, 0, -0.45f, 0.45f, 0f) }
        put(gear.all[gift], m, 0f, true, false).also { it.twoSided = true; if (!flat) it.glow = 0.08f }
        if (!flat) { if (giftT - dt <= 0f) { snd("vv_fanfare", 0.45f, 1f); stars(x, y, z + 0.2f, 14, 1.3f) }; if (rnd.nextFloat() < dt * 14f) glow(x + rf(-0.35f, 0.35f), y + rf(-0.2f, 0.4f), z + 0.1f, rf(0.014f, 0.032f), 1f, 0.85f, 0.4f, rf(-0.2f, 0.2f), rf(0f, 0.3f), 0f, 1.2f) } }

    /** Le cadrage du lieu entier, recalculé seulement quand l'écran ou le lieu change. */
    private fun whole(k: Place, f: FloatArray): FloatArray {
        val asp = viewW.toFloat() / max(1, viewH); val fw = max(0.2f, room[2] - room[0]); val fh = max(0.2f, room[3] - room[1])
        if (k !== fitted || asp != fitFor[0] || fw != fitFor[1] || fh != fitFor[2]) { fitted = k; fitFor[0] = asp; fitFor[1] = fw; fitFor[2] = fh; val home = cast?.case?.affair?.home; fit = fitAll((k.site.spots + listOfNotNull(home)).map { k.spot(it) }, asp, f[2], f[3], fw, fh, f[1], 13f) }
        return fit
    }
    private var fitted: Place? = null; private val fitFor = FloatArray(3); private var fit = FloatArray(2)

    private fun room(k: Place, s: Tale, dt: Float) {
        val c = cast; val tall = viewH > viewW; lit += (s.lamp(phase, t) - lit) * (1f - exp(-dt * 22f)); k.light(light, camD, lit, clock); back[3] = k.dapple
        // ce qui s'ouvre rebondit un peu
        for (i in open.indices) { speed[i] += ((goal[i] - open[i]) * 95f - speed[i] * 13f) * dt; open[i] = (open[i] + speed[i] * dt).coerceIn(0f, 1.12f); if (open[i] == 0f && speed[i] < 0f) speed[i] = 0f }
        val f = if (tall) k.frameTall else k.frame; val seen = whole(k, f); var ax = seen[0]; var ay = f[0]; var az = f[1]; var wide = seen[1]; var high = f[3]; var follow = 4f
        when (act) {
            Act.WAIT -> {}
            Act.INTRO -> { val u = min(1f, t / 1.6f); val l = s.look; if (t < s.span - 0.3f) { ax = l[0]; ay = l[1]; az = l[2]; wide = l[3] + 0.4f * (1f - u); high = l[4] + 0.3f * (1f - u) }; follow = 2.2f }
            Act.SEEK -> focus?.let { val p = k.spot(it); val q = k.mouth(it); if (focusT > 0.35f) { ax = p[0] * 0.75f; ay = max(if (q[2] > 0.3f && q[1] < 0.3f) 0.58f else 0.75f, min(p[1], q[1] + 0.25f) * 0.7f + 0.35f); az = p[2] * 0.6f; wide = 2.6f; high = 1.9f } }
            Act.TALK -> who?.let { ax = it.x * 0.8f; ay = 0.75f; az = it.z * 0.6f; wide = 2.3f; high = 1.7f }
            Act.REVEAL -> { ax = s.marks.joker[0] - 0.27f; ay = 0.80f; az = 0.2f; wide = 2.7f; high = 1.9f; follow = 3f }
            Act.FEAST -> { val q = from; val near = s.view(t); if (near != null) { ax = near[0]; ay = near[1]; az = near[2]; wide = near[3]; high = near[4] } else if (t < 1.0f && q != null) { ax = q[0] * 0.7f; ay = 0.95f; az = -0.4f; wide = 3.2f; high = 2.4f } else { ax = 0.05f; ay = 0.95f; az = -0.2f; wide = if (tall) 3.55f else (room[2] - room[0]).let { r -> min(4.5f, 5.9f * r / (1f - r * 0.5f)) }      // pas plus loin que les arbres du bord
                high = if (tall) 2.4f else if (room[2] < 0.7f) 2.3f else 2.75f }; follow = 3f }
        }
        wideNow = near(wideNow, wide, dt, follow); tallNow = near(tallNow, high, dt, follow); orbit.pace = follow; orbit.aim(ax, ay, az); if (act == Act.REVEAL || act == Act.FEAST) orbit.pose(0f, 11f)
        diorama(orbit, dt, wideNow, tallNow); shadowBox(0f, 1.0f, -0.4f, 3.0f)
        if (c != null) people(k, s, c, dt)
        k.draw(this, clock, open, lit, !tall); s.draw(this, phase, t, from); things(k, s, dt); k.air(this, dt, lit); if (gift in 0..1 && act == Act.FEAST) prize(0.02f, if (gift == 0) 1.78f else 1.70f, 0.25f, dt, false) else if (gift < 0) giftT = 0f
        // la loupe : sous le doigt, ou posée sur ce qui vient de s'ouvrir
        val on = held && act != Act.INTRO; lens = near(lens, if (on) 1f else 0f, dt, if (on) 14f else 7f); if (on) { lx = near(lx, fx, dt, 22f); ly = near(ly, fy - (if (tall) 0.05f else 0.10f), dt, 22f) }
        if (lens < 0.05f && held) { lx = fx; ly = fy - (if (tall) 0.05f else 0.10f) }
    }

    /** Où se tient chacun, et ce qu'il fait à ce moment de l'histoire. */
    private var aside = false; private var wx = -1.4f; private var wz = 0.55f
    private fun people(k: Place, story: Tale, c: Cast, dt: Float) {
        val w = c.witness; val s = c.sleeper; val bad = c.suspects[c.case.culprit]; val tall = viewH > viewW; val mk = story.marks; val fr = if (tall) mk.friendTall else mk.friend; val ot = if (tall) mk.otherTall else mk.other; val hx = k.hero[0]; val hz = k.hero[2]
        w.y = 0f; w.yaw = fr[2]; s.x = ot[0]; s.y = 0f; s.z = ot[1]; s.yaw = ot[2]
        // devant ce qu'on ouvre, il se pousse d'un petit saut
        val off = focus?.let { mk.aside[it] }; if (off != null && !aside) w.hop(); aside = off != null; wx = near(wx, off?.get(0) ?: fr[0], dt, 7f); wz = near(wz, off?.get(1) ?: fr[1], dt, 7f); w.x = wx; w.z = wz
        w.size = 0.70f; s.size = 0.70f; w.mood = Mood.CALM; s.mood = Mood.CALM; val two = listOf(w, s)
        when (act) {
            Act.INTRO -> { val l = if (story.crowded) two + c.suspects else two; for (a in two) { a.lookAt(hx, k.hero[1] + 0.19f, hz); a.mood = if (t < story.shock) Mood.GLAD else Mood.WOW }; story.intro(this, t, was, l); if (t > story.span) gone = true }
            Act.TALK -> { if (who == null) { w.lookAhead(); s.lookAhead(); if (t % 4f < dt) { w.wave(); } } else for (a in two) if (a === who) a.lookAt(eye[0], 0.9f, eye[2]) else a.lookAt(who!!.x, 0.7f, who!!.z) }
            Act.REVEAL, Act.FEAST -> { for (a in two) { a.lookAt(bad.x, 0.8f, bad.z); if (act == Act.FEAST) a.mood = Mood.GLAD } }
            else -> {}
        }
        if (act == Act.REVEAL || act == Act.FEAST) {
            bad.shown = true; bad.mood = Mood.GLAD; bad.y = 0f; bad.size = 0.80f; val u = if (act == Act.FEAST) 1f else min(1f, t / 1.7f); val to = if (act == Act.REVEAL) mk.joker else if (tall) mk.feastTall else mk.feast; bad.x = 2.5f + (to[0] - 2.5f) * u; bad.z = 0.95f + (to[1] - 0.95f) * u; bad.yaw = -70f * (1f - u * u * u)
            if (act == Act.REVEAL) { bad.lookAt(eye[0], 0.9f, eye[2]); if (was < 0f) bad.play(Actor.Do.SNEAK, 1.7f); if (was < 1.75f && t >= 1.75f) { bad.play(Actor.Do.SHY, 60f); w.startle(); s.laugh(1.4f); snd("br_squeeze", 0.3f, 1.3f) }; story.reveal(this, t, was, bad) }
        }
        val waits = act == Act.SEEK && sorry; if (waits) { bad.shown = true; bad.mood = Mood.GLAD; bad.y = 0f; bad.size = 0.80f; bad.x = mk.sorry[0]; bad.z = mk.sorry[1]; bad.yaw = 0f; val f = focus; if (f == null) bad.lookAt(eye[0], 0.9f, eye[2]) else { val p = k.mouth(f); bad.lookAt(p[0], p[1], p[2]) } }
        var extra: List<Actor> = emptyList()
        if (act == Act.INTRO && story.crowded) { extra = c.suspects.filter { it.beast != null && it.shown }.take(4) }
        if (act == Act.FEAST && t > 1.15f) { // tout le monde fait la fête : les innocents aussi
            val guests = c.suspects.filter { it !== bad && it.beast != null }.take(3); val at = if (tall) mk.guestsTall else mk.guests; val o = if (tall) mk.otherFeastTall else mk.otherFeast; s.x = o[0]; s.z = o[1]; val all = guests + listOf(w, s, bad)
            for ((i, a) in guests.withIndex()) { a.shown = true; a.mood = Mood.GLAD; a.y = 0f; a.x = at[i][0]; a.z = at[i][1]; a.size = 0.66f; a.yaw = if (a.x < hx) 40f else -20f }
            if (round == 0) { round = 1; for (a in all) { a.stop(); a.lookAhead(); a.play(Actor.Do.CHEER, if (story.show < 9f) story.show - 1.2f else 3f + rnd.nextFloat()) }; snd("vv_applause", 0.5f, 1f); stars(hx, k.hero[1] + 0.54f, hz, 10, 1.4f) }
            if (t > 4.6f && t < story.show) { val n = ((t - 4.6f) / 1.9f).toInt(); if (n != round - 2) { round = n + 2; val a = all[n % all.size]; when (n % 3) { 0 -> a.laugh(1.5f); 1 -> a.hop(); else -> a.wave() } } }
            extra = guests; val everyone = listOf(bad) + guests + listOf(w, s); this.guests = everyone; story.party(this, t, was, everyone)
            if (t < 9f && rnd.nextFloat() < dt * 9f) confetti()
        }
        for (a in extra) { a.act(dt); cast(a, 0.42f) }
        val q = if (act == Act.FEAST) 0.5f else 0.75f; for (a in two) { a.act(dt); cast(a, q) }; if ((act == Act.REVEAL || act == Act.FEAST || waits) && bad.beast != null) { bad.act(dt); cast(bad, q) }
    }

    /** Le petit mot et les surprises. */
    private fun things(k: Place, s: Tale, dt: Float) {
        focusT += dt; val f = focus ?: return; val p = k.mouth(f); val u = focusT - 0.55f
        if (!popped && u > 0f) { popped = true; if (note > 0f) { snd("vv_star", 0.5f, 1.1f); stars(p[0], p[1] + 0.2f, p[2], 5, 0.8f) } else { snd(if (joke == Joke.FROG) "br_squeeze" else "vv_jump", 0.4f, 1.3f); if (joke == Joke.FLOUR || joke == Joke.SNOW) { val b = if (joke == Joke.SNOW) floatArrayOf(0.90f, 0.95f, 1f) else floatArrayOf(0.95f, 0.92f, 0.86f); for (i in 0..2) for (q in 0 until 8) part(PUFF, p[0], p[1], p[2] + 0.1f, rf(0.10f, 0.20f), rf(-0.5f, 0.5f), rf(0.2f, 1.1f), rf(0f, 0.6f), rf(1.6f, 2.8f), 0f, 2.4f, b[0], b[1], b[2]).grow = 0.3f } }; cast?.witness?.let { if (joke != null) it.laugh(1.2f) } }
        if (!popped) return; val rise = 1f - exp(-u * 6f); val low = p[1] < 0.2f
        if (note > 0f) { trifles.drawNote(this, p[0], p[1] + 0.34f * rise + 0.02f * sin(clock * 2.4f), p[2] + k.out(f) * rise, 14f * sin(clock * 1.3f), 58f * rise, u > 0.35f, 1.5f * min(1f, u * 5f))
            s.trace?.let { val h = max(0f, sin(min(u, 0.6f) / 0.6f * 3.14f)); Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + 0.24f * rise, (if (low) 0f else p[1] - 0.06f) + 0.30f * h, p[2] + 0.16f * rise); Matrix.rotateM(m, 0, 160f * rise, 0f, 1f, 0f); val z = 1.2f * min(1f, u * 5f); Matrix.scaleM(m, 0, z, z, z); if (low || h > 0.02f || u < 0.6f) put(it, m, 0f, true, false).twoSided = true } }
        joke?.let { j -> val hop = max(0f, sin(min(u, 0.55f) / 0.55f * 3.14f)); val y = (if (low) 0f else p[1] - 0.10f) + 0.36f * hop + (if (j == Joke.SPOON) 0.24f else 0f); val z = p[2] + 0.10f * min(1f, u * 2f); val b = if (u > 0.9f && (j == Joke.FROG || j == Joke.DUCK)) 0.06f * abs(sin(u * 5f)) else 0f
            if (j != Joke.FLOUR && j != Joke.SNOW) trifles.drawJoke(this, j, p[0], y + b + (if (low) 0f else 0.02f), z, 12f * sin(clock * 2f) + (if (j == Joke.SNAIL || j == Joke.FISH) -20f else 0f), 10f * hop, 1.25f * min(1f, u * 6f), clock) }
    }

    override fun solids() { val p = place; if (mode == PLACE && p != null) { val q = if (p.site == Site.GARDEN) 0.42f + 0.58f * lit else 1f; for (i in 0..2) hue[i] = p.tone[i] * q; painted(far, 0f, 1f, hue) }; super.solids() }
    private val hue = FloatArray(3); private var lastClock = 0f
    override fun inset() {
        val dt = (clock - lastClock).coerceIn(0f, 0.05f); lastClock = clock
        if (mode == BOOK) { val c = cast ?: return; if (paper == null) return
            for ((i, p) in c.cards.withIndex()) { val s = slots.getOrNull(i) ?: continue; if (fold[i] > 0.985f && foldTo[i] == 1f) { shut(p, s); continue }; val grow = if (chosen == i) 1.05f + 0.02f * sin(clock * 5f) else 1f; p.x = s[0]; p.y = s[1]; p.w = s[2] * 2f * grow; p.h = s[3] * 2f * grow; p.fold = min(1f, fold[i]); p.zoom = 0.80f * (if (p.actor.holds) min(1f, s[2] * viewW / (s[3] * viewH * 0.94f)) else 1f); p.aim = 0.74f; p.aside = if (p.actor.holds) 0.20f else 0f; p.layers = if (c.cards.size > 4) 6 else 7; p.actor.mood = if (foldTo[i] == 1f) Mood.WOW else Mood.CALM; portrait(p, dt) } }
        else if (mode == PLACE && lens > 0.03f) magnify(lx, ly, 0.17f * lens * (if (viewH > viewW) 0.62f else 1f), 1.9f, if (golden) gear.glass else glass, 0f)
    }
    private fun shut(p: Portrait, s: FloatArray) { p.x = s[0]; p.y = s[1]; p.w = s[2] * 2f; p.h = s[3] * 2f; p.fold = 1f }

    companion object { private const val PLACE = 0; private const val BOOK = 1; private const val DESK = 2; /** Ce qui s'ouvre sans bruit de bois. */ private val SOFT = setOf(Spot.TABLE, Spot.CURTAIN, Spot.RUG, Spot.CLOTH, Spot.SACK, Spot.TREE, Spot.FIR, Spot.BONNET, Spot.CUSHION, Spot.HOLE, Spot.NET, Spot.LILY, Spot.REEDS); /** Les pages sont un peu plus près de l'œil que la table. */ private const val NIGH = 0.972f }
}
