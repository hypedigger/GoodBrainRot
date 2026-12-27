package com.goodbrainrot.app.ui.concert

import android.opengl.Matrix
import com.goodbrainrot.app.ui.Quality
import com.goodbrainrot.app.ui.forest.Actor
import com.goodbrainrot.app.ui.forest.Backdrop
import com.goodbrainrot.app.ui.forest.Beast
import com.goodbrainrot.app.ui.forest.Bone
import com.goodbrainrot.app.ui.forest.Buddy
import com.goodbrainrot.app.ui.forest.Dress
import com.goodbrainrot.app.ui.forest.Foam
import com.goodbrainrot.app.ui.forest.ForestLight
import com.goodbrainrot.app.ui.forest.ForestScene
import com.goodbrainrot.app.ui.forest.Hat
import com.goodbrainrot.app.ui.forest.Hold
import com.goodbrainrot.app.ui.forest.Kind
import com.goodbrainrot.app.ui.forest.Mood
import com.goodbrainrot.app.ui.forest.Rig
import com.goodbrainrot.app.ui.forest.paw
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.STex
import com.goodbrainrot.app.ui.garden.mixf
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.rainbowNoteColor
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.whiteIndex
import com.goodbrainrot.app.ui.whiteIndexToMidi
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * La scène du concert : une petite scène de planches dans la clairière, le soir, et les animaux de la forêt. Le lapin joue ce que l'enfant
 * joue ; un ours à la batterie, un renard à la guitare ou au ukulélé, un chat à la contrebasse, une loutre à la clarinette ou à
 * l'accordéon, et le public devant. On voit toujours l'instrument qu'on entend ([colour]), et leurs gestes suivent le son ([BandPulse]).
 */
internal class ConcertScene(private val whites: IntRange, private val xylophone: Boolean, private val colour: Colour, picture: (String) -> STex? = { null }) : ForestScene("Concert", picture) {
    // ---- écrit par l'écran
    @Volatile var pulse: BandPulse? = null
    /** Prochaine note de l'enfant (-1 : aucune) : le lapin tend la patte vers elle. */
    @Volatile var next = -1
    /** Le rideau s'ouvre. */
    @Volatile var open = false
    private val inbox = ConcurrentLinkedQueue<Int>()
    fun played(midi: Int) { inbox.add(midi) }
    fun missed() { inbox.add(-1) }

    // ---- les personnages
    private fun player(k: Kind, coat: Int, scarf: Long, h: Hold, fine: Float = 0.80f) = Actor(Buddy(k, coat, Hat.NONE, Foam.NOODLE), Dress(scarf), 1, fine).also { it.holds = false; it.rig.hold = h; it.rig.sight = null }
    private val rabbit = player(Kind.FLOP, 6, 0xB23A2E, Hold(::onKeys), 0.90f)
    private val bear = player(Kind.TUFT, 7, 0xC98A2C, Hold(::onDrums))
    private val fox = player(Kind.ASTRO, 1, 0x3E7F78, Hold(::onGuitar))
    private val cat = player(Kind.PRANCE, 3, 0xA8452E, Hold(::onBass))
    private val otter = player(Kind.DROP, 4, 0x3F62A8, Hold(::onWind))
    private val band = listOf(rabbit, bear, fox, cat, otter)
    private fun fan(k: Kind, coat: Int) = Actor(Buddy(k, coat, Hat.NONE, Foam.NOODLE), Dress(), -1, 0.62f).also { it.holds = false; it.rig.sight = null }
    private val fans = if (!AUDIENCE) emptyList() else listOf(fan(Kind.SPROUT, 1), fan(Kind.CLOUD, 6), fan(Kind.CYCLO, 2), fan(Kind.CREST, 0), fan(Kind.PLATES, 7), fan(Kind.PRANCE, 5), fan(Kind.TUFT, 1))
    /** Tout le monde est arrivé : le rideau peut se lever. */
    val everybody get() = band.all { it.beast != null } && fans.all { it.beast != null }

    // ---- le décor
    private var painting: Backdrop? = null
    private lateinit var deckM: SMesh; private lateinit var skirtM: SMesh; private lateinit var sliceMs: List<SMesh>; private lateinit var postM: SMesh; private lateinit var beamM: SMesh; private lateinit var veilM: SMesh; private lateinit var tiedMs: List<SMesh>; private lateinit var lampMs: List<SMesh>; private lateinit var bulbM: SMesh
    private lateinit var groundM: SMesh; private lateinit var grassMs: List<SMesh>; private lateinit var fernMs: List<SMesh>; private lateinit var trunkMs: List<SMesh>; private lateinit var bitsM: SMesh; private lateinit var leavesM: SMesh; private lateinit var daisyM: SMesh; private lateinit var heartF: SMesh
    private lateinit var guitarM: SMesh; private lateinit var bassM: SMesh; private lateinit var reedM: SMesh; private lateinit var boxM: SMesh; private lateinit var bellowsM: SMesh
    private lateinit var kickM: SMesh; private lateinit var kickHeadM: SMesh; private lateinit var tomAM: SMesh; private lateinit var tomBM: SMesh; private lateinit var floorTomM: SMesh; private lateinit var snareM: SMesh; private lateinit var rackM: SMesh; private lateinit var stoolM: SMesh; private lateinit var hatM: SMesh; private lateinit var crashM: SMesh; private lateinit var stickM: SMesh; private lateinit var malletM: SMesh
    private lateinit var caseM: SMesh; private lateinit var legM: SMesh; private lateinit var keyMs: List<SMesh>

    /** Une touche ou une lame de l'instrument du lapin. */
    private class Key(val midi: Int, val x: Float, val y: Float, val z: Float, val black: Boolean, val mesh: Int) { var down = 0f; var glow = 0f }
    private lateinit var keys: List<Key>

    init { load(); hire(*band.toTypedArray()); hire(*fans.toTypedArray()) }

    override fun build() {
        val b = MB(); earth(b); painting = Backdrop(picture, "arena_jardin", floatArrayOf(0.70f, 0.70f))
        val s = ConcertStage(b); deckM = s.deck(); skirtM = s.skirt(); sliceMs = List(2) { s.slice(3 + it * 4) }; postM = s.post(POST); beamM = s.beam(1f); veilM = s.drape(false, 2.6f, DROP); tiedMs = listOf(s.drape(true, 0.62f, DROP), s.drape(true, -0.62f, DROP)); lampMs = List(3) { s.lantern(it) }; bulbM = s.bulb()
        groundM = s.ground(); grassMs = s.grass(); fernMs = s.ferns(); trunkMs = s.trunks(); bitsM = s.bits(); leavesM = s.leaves(); daisyM = s.daisy(); heartF = s.heart()
        val i = ConcertInstruments(b); guitarM = i.guitar(colour); bassM = i.bass(); reedM = i.clarinet(); boxM = i.box(); bellowsM = i.bellows()
        kickM = i.kick(); kickHeadM = i.kickHead(); tomAM = i.tom(0.135f, 0.135f); tomBM = i.tom(0.152f, 0.150f); floorTomM = i.tom(0.190f, 0.340f); snareM = i.snare(); rackM = i.rack(); stoolM = i.stool(SEAT); hatM = i.cymbal(0.170f); crashM = i.cymbal(0.235f); stickM = if (colour == Colour.PICNIC) i.stick() else i.brush(); malletM = i.mallet(); legM = i.leg()
        table(i)
        warm(listOf(deckM, skirtM, postM, beamM, veilM, bulbM, groundM, bitsM, leavesM, guitarM, bassM, reedM, boxM, bellowsM, kickM, kickHeadM, tomAM, tomBM, floorTomM, snareM, rackM, stoolM, hatM, crashM, stickM, malletM, legM, caseM) + sliceMs + tiedMs + lampMs + grassMs + fernMs + trunkMs + keyMs)
    }
    /** L'instrument du lapin ; mêmes touches (ou lames) et mêmes couleurs que sous les doigts de l'enfant. */
    private fun table(i: ConcertInstruments) {
        val ks = ArrayList<Key>(); val ms = ArrayList<SMesh>(); val n = whites.last - whites.first + 1
        if (xylophone) { val w = WIDE * 1.04f / n; val c0 = FloatArray(3)
            for (j in 0 until n) { val c = rainbowNoteColor(whites.first + j); c0[0] = c.red * 0.82f + 0.05f; c0[1] = c.green * 0.80f + 0.03f; c0[2] = c.blue * 0.78f + 0.02f; ms.add(i.bar(w, 0.285f - 0.090f * j / (n - 1), c0)); ks.add(Key(whiteIndexToMidi(whites.first + j), (j - (n - 1) / 2f) * w, 0.075f, 0f, false, j)) }
            caseM = i.frame(WIDE * 0.52f, 0.285f, 0.195f)
        } else { val w = WIDE / n; ms.add(i.white(w)); ms.add(i.black(w))
            for (j in 0 until n) { val m = whiteIndexToMidi(whites.first + j); val x = (j - (n - 1) / 2f) * w; ks.add(Key(m, x, 0.075f, 0.040f, false, 0)); if (j < n - 1 && whiteIndex(m + 1) < 0) ks.add(Key(m + 1, x + w / 2f, 0.104f, -0.085f, true, 1)) }
            caseM = i.case(WIDE * 0.5f) }
        keys = ks; keyMs = ms
    }

    // ================================================================== le temps
    private val seen = IntArray(BandPulse.COUNT); private val env = FloatArray(BandPulse.COUNT); private val att = FloatArray(BandPulse.COUNT)
    private var beat = 0f; private var tempo = 1.4f; private var curtain = 0f; private var curtainV = 0f
    private var endAt = -1f; private var started = false; private var look = 0f; private var sad = 0f; private var joy = 0f; private var over = 0f; private var level = 0f; private var amp = 0f; private var dt = 0f
    private var kl = -0.25f; private var kr = 0.25f; private var strikeL = 0f; private var strikeR = 0f; private var useR = true
    private var crashSw = 0f; private var crashV = 0f; private var blowFor = 0f; private var blow = 0f; private var awake = 0f; private var raised = 1f; private var bellows = 0.35f; private var bellowsTo = 1f; private var fret = 0.30f; private var stop = 1.10f
    private val m = FloatArray(16); private val km = FloatArray(16); private val gm = FloatArray(16); private val cm = FloatArray(16); private val dm = FloatArray(16); private val p = FloatArray(3); private val q = FloatArray(3); private val q2 = FloatArray(3); private val c3 = FloatArray(3)
    /** 0 debout, 1 couché : la place de chacun glisse de l'une à l'autre. */
    private var lay = 0f
    private fun ease(x: Float) = sstep(0f, 1f, x)
    private fun at(up: Float, wide: Float) = mixf(up, wide, lay)

    override fun frame(dt: Float) {
        this.dt = dt; val pu = pulse
        if (pu != null) {
            tempo += (pu.tempo - tempo) * min(1f, dt * 3f); beat += dt * tempo; var e = (pu.beat - beat) % 1f; if (e > 0.5f) e -= 1f; if (e < -0.5f) e += 1f; beat += e * min(1f, dt * 3.5f)
            for (i in 0 until BandPulse.COUNT) { if (pu.hits[i] != seen[i]) { seen[i] = pu.hits[i]; env[i] = 0.55f + 0.45f * pu.vel[i]; onHit(i, pu) }; att[i] += (env[i] - att[i]) * min(1f, dt * 45f); env[i] *= exp(-dt * (if (i == Drum.CLAP.ordinal) 7f else 10f)) }
            level += (pu.level - level) * min(1f, dt * 1.5f); if (pu.ended && endAt < 0f) endAt = clock
        } else beat += dt * 1.1f
        while (true) { val k = inbox.poll() ?: break; if (k < 0) sad = 1f else hitKey(k) }
        sad *= exp(-dt * 3f)
        val wait = pu != null && pu.waiting && pu.hits[BandPulse.MELODY] > 0 && endAt < 0f; look += ((if (wait) 1f else 0f) - look) * min(1f, dt * 2.5f)
        over = if (endAt < 0f) 0f else clock - endAt; joy = ease((over - 0.25f) / 0.5f)
        val to = if (open) 1f else 0f; curtainV += (to - curtain) * dt * 7f; curtainV *= exp(-dt * 4.2f); curtain += curtainV * dt * 2.2f
        amp = (if (started) 0.55f + 0.25f * level else 0.38f) * (1f - 0.40f * look)
        beasts.clear(); beasts.layers = PELTS[step]; view(); lighting(); solo(); drums(); guitarist(); bassist(); winds(); scenery(); crowd(); bouquet(); dusts(dt)
    }
    private fun onHit(i: Int, pu: BandPulse) {
        if (i == Drum.CRASH.ordinal) crashV += 9f
        if (i == BandPulse.WIND) { blowFor = max(0.12f, pu.breath); awake = 2.6f; bellowsTo = 1f - bellowsTo }
    }
    private fun hitKey(midi: Int) {
        val k = keys.firstOrNull { it.midi == midi } ?: return; k.down = 1f; k.glow = 1f; started = true
        useR = if (abs(k.x) < 0.13f) !useR else k.x > 0f; if (useR) { strikeR = 1f; kr = k.x } else { strikeL = 1f; kl = k.x }
        world(k.x, k.y + 0.05f, 0.16f, q); val wi = whiteIndex(midi).let { if (it < 0) whiteIndex(midi - 1) else it }; val c = rainbowNoteColor(wi)
        // la note s’envole, de la couleur de sa touche ; debout elle s’éteint avant le visage du renard ou du chat
        part(NOTE, q[0], q[1] + 0.03f, q[2] + 0.05f, 0.092f, (if (k.x < 0f) -1f else 1f) * at(rf(0.24f, 0.34f), rf(0.42f, 0.58f)), rf(0.42f, 0.58f), 0.10f, at(1.15f, 1.8f), -0.10f, 0.35f, c.red, c.green, c.blue).also { it.floor = false; it.spin = rf(1.5f, 2.6f) * (if (k.x < 0f) -1f else 1f); it.rot = 0f }
        glow(q[0], q[1], q[2] + 0.04f, 0.26f, c.red, c.green, c.blue, 0f, 0.05f, 0f, 0.38f)
        for (n in 0 until 3) glow(q[0], q[1], q[2], rf(0.03f, 0.05f), 0.5f + c.red * 0.5f, 0.5f + c.green * 0.5f, 0.4f + c.blue * 0.5f, rf(-0.35f, 0.35f), rf(0.4f, 0.8f), rf(0f, 0.3f), rf(0.5f, 0.9f))
    }

    // ================================================================== le cadre et la lumière
    private val dp = android.content.res.Resources.getSystem()?.displayMetrics?.density ?: 1f
    private var fanTop = 0f; private var fanSpan = 1f; private var half = 1f; private var asp = 1f; private var eyeZ = 7f
    private fun view() {
        asp = viewW.toFloat() / max(1, viewH); lay = sstep(1.25f, 2.3f, asp)
        half = max(1.12f, at(2.02f, 3.80f) / asp); val push = at(0.05f, 0.012f) * ease(over / 4f); val h = half * (1f - push); val d = at(7.4f, 6.8f)
        val sway = sin(clock * 0.23f) * 0.16f; val short = sstep(0.78f, 0.92f, asp) * (1f - sstep(1.1f, 1.3f, asp)) * (1f - sstep(440f, 560f, viewH / dp))
        val ty = at(1.02f + 0.16f * (half - 1.6f).coerceIn(0f, 1.6f) + 0.30f * short, 0.88f); val ey = at(2.05f, 1.62f) + 0.05f * sin(clock * 0.17f); eyeZ = d - 0.2f
        camera(sway, ey, eyeZ, sway * 0.25f, ty, 0f, 2f * atan(h / d) * 57.29578f, 0.5f, 60f)
        val dz = eyeZ - FANZ; fanTop = ey + (ty - ey) * dz / eyeZ - h * dz / d; fanSpan = h * asp * dz / d
        look(0.98f); val l = light; l.focusNear = eyeZ - 2.2f; l.blurNear = 0.42f; l.focusFar = eyeZ + 2.4f; l.blurFar = 0.20f; l.blurMax = 0.7f
    }
    private fun lighting() {
        val l = light; ForestLight.dusk(l, eyeZ); val up = 0.45f + 0.55f * ease(curtain); back[1] = -0.08f; back[3] = 0.10f; for (i in 0..2) l.rim[i] *= 0.75f; l.grade[2] = 1.0f; val beatGlow = 0.5f + 0.5f * cos(beat * TAU)
        l.set(l.keyDir, -0.46f, 0.70f, 0.55f); for (i in 0..2) l.keyCol[i] *= 0.74f * up; l.fogStart = eyeZ + 1.8f; l.fogK = 0.13f
        val g = LAMP; val lv = up * (0.92f + 0.05f * level + 0.05f * beatGlow * level * 0.5f)
        // une lanterne suit le lapin ; les autres baignent la scène, un peu plus fort sur celui qu'on entend
        val s0 = (0.62f + 0.16f * att[BandPulse.MELODY]) * up; l.spot(0, -0.5f, 4.2f, 4.4f, 0.12f * (kl + kr), 0.75f, 0.7f, 0.22f, g[0] * s0, g[1] * s0 * 1.18f, g[2] * s0 * 1.5f)
        val s1 = (0.62f + 0.18f * att[BandPulse.GUITAR]) * lv; l.spot(1, at(-1.9f, -3.0f), 3.6f, 2.6f, at(-1.4f, -2.2f), 0.8f, 0.3f, at(0.46f, 0.44f), g[0] * s1, g[1] * s1, g[2] * s1)
        val s2 = (0.62f + 0.18f * att[BandPulse.BASS]) * lv; l.spot(2, at(1.9f, 3.0f), 3.6f, 2.6f, at(1.4f, 2.2f), 0.8f, 0.3f, at(0.46f, 0.44f), g[0] * s2, g[1] * s2, g[2] * s2)
        val s3 = (0.75f + 0.20f * max(att[Drum.KICK.ordinal], att[BandPulse.WIND])) * lv; l.spot(3, 0f, 4.6f, 1.6f, 0f, at(1.0f, 0.5f), at(-1.6f, -0.9f), at(0.42f, 0.70f), g[0] * s3, g[1] * s3, g[2] * s3)
        shadowBox(0f, 0.6f, -0.2f, at(2.6f, 3.6f)); l.balls.fill(0f)
    }

    // ================================================================== les musiciens
    /** Le corps en mesure : il respire, balance, et tape du pied. */
    private fun sway(a: Actor, r: Rig, phase: Float, k: Float) {
        val t = (beat + phase) * TAU; r.squashTo = 1f + 0.040f * k * cos(t); r.rollTo = 4.2f * k * sin(t * 0.5f); r.shift = 0.030f * k * sin(t * 0.5f); r.headTilt += -5.0f * k * sin(t * 0.5f - 0.5f); r.headNod += 4.5f * k * cos(t - 0.6f)
        r.stepL = 0.55f * k * max(0f, cos(t)); a.rig.quick = 13f
    }
    /** Le salut : deux révérences, bien tenues. */
    private val bow: Float get() { if (over < 1.1f) return 0f; val t = over - 1.1f; return if (t < 1.7f) ease(t / 0.55f) * (1f - ease((t - 1.05f) / 0.55f)) else if (t in 2.1f..4.0f) ease((t - 2.1f) / 0.5f) * (1f - ease((t - 3.2f) / 0.6f)) else 0f }
    private fun put(a: Actor, x: Float, y: Float, z: Float, yaw: Float, size: Float) { a.x = x; a.y = y; a.z = z; a.yaw = yaw; a.size = size }
    /** Il regarde l'enfant pendant qu'on l'attend, sinon ce point. */
    private fun eyes(a: Actor, x: Float, y: Float, z: Float, still: Float = look) { val k = max(still, joy); a.lookAt(mixf(x, eye[0], k), mixf(y, eye[1], k), mixf(z, eye[2], k)) }
    /** Réjouis à la fin et dans les grands passages. */
    private fun mood(a: Actor, k: Float) { a.mood = if (joy > 0.6f && bow < 0.3f) Mood.LAUGH else if (k >= 0f || joy > 0.2f) Mood.GLAD else Mood.CALM }
    /** Fin du morceau : les bras en l'air, puis une patte sur le ventre pour saluer. */
    private fun cheer(r: Rig, ph: Float, one: Boolean = false) { val b = bow; r.hx = mixf(0.46f, 0.12f, b); r.hy = mixf(1.02f + 0.06f * sin(clock * 9f + ph), 0.44f, b); r.hz = mixf(0.16f, 0.36f, b); if (!one) { r.ox = mixf(0.46f, 0.46f, b); r.oy = mixf(1.02f + 0.06f * sin(clock * 9f + ph + 2f), 0.40f, b); r.oz = mixf(0.16f, -0.02f, b) }; r.quick = 11f }
    private fun bone(r: Rig, b: Int, o: FloatArray) = System.arraycopy(r.bones, b * 16, o, 0, 16)
    private fun to(mat: FloatArray, x: Float, y: Float, z: Float, o: FloatArray) { for (i in 0..2) o[i] = mat[i] * x + mat[4 + i] * y + mat[8 + i] * z + mat[12 + i] }
    /** Un objet long (l'axe y) tenu en [a], tourné vers [t]. */
    private fun along(a: FloatArray, t: FloatArray, s: Float, o: FloatArray) {
        var yx = t[0] - a[0]; var yy = t[1] - a[1]; var yz = t[2] - a[2]; val l = sqrt(yx * yx + yy * yy + yz * yz).coerceAtLeast(1e-4f); yx /= l; yy /= l; yz /= l; var xx = -yz; var xz = yx; val n = sqrt(xx * xx + xz * xz).coerceAtLeast(1e-4f); xx /= n; xz /= n
        val zx = 0f * yz - xz * yy; val zy = xz * yx - xx * yz; val zz = xx * yy - 0f * yx
        o[0] = xx * s; o[1] = 0f; o[2] = xz * s; o[3] = 0f; o[4] = yx * s; o[5] = yy * s; o[6] = yz * s; o[7] = 0f; o[8] = zx * s; o[9] = zy * s; o[10] = zz * s; o[11] = 0f; o[12] = a[0]; o[13] = a[1]; o[14] = a[2]; o[15] = 1f
    }
    /** Couche un maillage long (son axe y) de gauche à droite : x vers le public, z vers le haut. */
    private fun lying(o: FloatArray) { System.arraycopy(o, 0, cm, 0, 16); for (r in 0..2) { o[r] = cm[8 + r]; o[4 + r] = cm[r]; o[8 + r] = cm[4 + r] } }
    private fun mult(o: FloatArray, a: FloatArray, b: FloatArray) = Matrix.multiplyMM(o, 0, a, 0, b, 0)
    /** Épaule approchée de [a], côté [k] (0 : gauche), un peu plus bas : d'où part le geste. */
    private fun shoulder(r: Rig, n: Beast, k: Int, drop: Float, o: FloatArray) { bone(r, Bone.CHEST, dm); val s = n.a.shoulder; to(dm, if (k == 0) s[0] else -s[0], s[1] - drop, s[2] + 0.02f, o) }
    /** La main se place pour que le bout de ce qu'elle tient, long de [len], touche [t]. */
    private fun reach(h: Hold, r: Rig, n: Beast, k: Int, t: FloatArray, len: Float, drop: Float) { shoulder(r, n, k, drop, q2); var l = 0f; for (i in 0..2) { c3[i] = t[i] - q2[i]; l += c3[i] * c3[i] }; l = sqrt(l).coerceAtLeast(1e-3f); for (i in 0..2) { c3[i] /= l; q2[i] = t[i] - c3[i] * len }; h.hand(k, q2); h.grip(k, c3[0], c3[1], c3[2]) }

    // ---- le lapin
    /** Point de l'instrument (incliné vers le public) -> monde. */
    private fun world(x: Float, y: Float, z: Float, out: FloatArray) { val c = cos(TILT); val s = sin(TILT); out[0] = x; out[1] = IY + y * c - z * s; out[2] = IZ + y * s + z * c }
    private val tip = Array(2) { FloatArray(3) }
    private fun solo() {
        Matrix.setIdentityM(km, 0); Matrix.translateM(km, 0, 0f, IY, IZ); Matrix.rotateM(km, 0, TILT * 57.29578f, 1f, 0f, 0f); System.arraycopy(km, 0, m, 0, 16); lying(m); put(caseM, m, 0.2f).twoSided = true
        for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) { world(sx * (WIDE * 0.5f - 0.03f), -0.045f, if (xylophone) sz * (if (sx < 0) 0.19f else 0.12f) else sz * 0.165f + 0.02f, q); Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, q[0], q[1], q[2]); Matrix.rotateM(m, 0, sx * 4f, 0f, 0f, 1f); Matrix.rotateM(m, 0, -sz * 4f, 1f, 0f, 0f); Matrix.scaleM(m, 0, 1f, q[1] + 0.012f, 1f); put(legM, m, 0.2f) }
        val hint = if (endAt < 0f && started) next else -1
        for (k in keys) { k.down += ((if (k.glow > 0.55f) 1f else 0f) - k.down) * min(1f, dt * 18f); k.glow = max(0f, k.glow - dt * 2.4f); System.arraycopy(km, 0, m, 0, 16)
            if (xylophone) { Matrix.translateM(m, 0, k.x, k.y - 0.014f * k.down * cos(clock * 60f), k.z); lying2(m) } else { Matrix.translateM(m, 0, k.x, k.y - 0.024f * k.down, k.z); Matrix.rotateM(m, 0, 3f * k.down, 1f, 0f, 0f) }
            val it = put(keyMs[k.mesh], m, 0.2f)
            if (!xylophone && k.glow > 0f) { val c = rainbowNoteColor(whiteIndex(k.midi).let { w -> if (w < 0) whiteIndex(k.midi - 1) else w }); val a = min(1f, k.glow * 1.3f) * (if (k.black) 0.5f else 0.85f); it.tint[0] = 1f + (c.red - 1f) * a; it.tint[1] = 1f + (c.green - 1f) * a; it.tint[2] = 1f + (c.blue - 1f) * a }
            it.glow = 0.30f * k.glow + (if (k.midi == hint) 0.10f + 0.10f * (0.5f + 0.5f * sin(clock * 5f)) * look else 0f) }
        val nk = keys.firstOrNull { it.midi == next }; strikeL *= exp(-dt * 6f); strikeR *= exp(-dt * 6f)
        if (nk != null && endAt < 0f) { val sp = min(1f, dt * 7f); if (nk.x > 0f) { if (strikeR < 0.25f) kr += (nk.x - kr) * sp; kl += (-0.22f - kl) * sp * 0.4f } else { if (strikeL < 0.25f) kl += (nk.x - kl) * sp; kr += (0.22f - kr) * sp * 0.4f } }
        // les yeux sur ses touches, et souvent un regard complice vers l'enfant
        val glance = sstep(0.05f, 0.45f, sin(clock * 1.15f)) * (if (started) 1f else 0.6f)
        val mid = (kl + kr) * 0.5f; put(rabbit, 0.85f * mid, 0f, IZ - (if (xylophone) 0.50f else 0.455f), 0f, 1.10f); eyes(rabbit, mid * 1.6f, 0.86f, IZ + 1.1f, max(look * 0.92f, glance * 0.80f)); mood(rabbit, max(look * 0.8f, if (level > 1.4f) att[BandPulse.MELODY] else 0f))
        rabbit.extra = { r, _ -> sway(rabbit, r, 0f, amp * 0.9f); r.leanTo = (if (xylophone) 8f else 17f) - 3f * look + 32f * bow - 4f * joy; r.headNod += -3f * (1f - joy) + 4f * att[BandPulse.MELODY] + 4f * sad; r.headTilt += 8f * look * sin(clock * 0.9f) + 6f * sad * sin(clock * 16f); r.rollTo -= 22f * mid * (1f - joy); r.shift += 0.5f * mid * (1f - joy); if (joy > 0.4f) { cheer(r, 0f); r.y += 0.07f * abs(sin(beat * PI.toFloat())) * (1f - bow) * joy } }
        rabbit.act(dt); val n = rabbit.beast ?: return; joyful(rabbit.rig); ears(rabbit.rig, n)
        if (xylophone && joy < 0.5f) for (k in 0..1) { rabbit.rig.paw(n, k, p); along(p, tip[k], 1f, m); put(malletM, m, 0.2f) }
        cast(rabbit)
    }
    /** La vedette a l'œil grand ouvert et les sourcils levés ; il cligne et rit comme les autres. */
    private fun joyful(r: Rig) { val k = ((r.lids[0] - 0.40f) / 0.30f).coerceIn(0f, 1f) * (1f - r.lids[3]); r.lids[0] += 0.42f * k; r.lids[1] -= 0.10f * k; r.lids[2] *= 1f - k; r.brows[0] += 0.016f; r.brows[1] = 0.10f }
    /** Ses longues oreilles se couchent en arrière, la pointe repliée : elles ne cachent personne et restent dans l'image. */
    private fun ears(r: Rig, n: Beast) {
        val e = n.a.ears.firstOrNull() ?: return; val flick = 5f * sin(clock * 2.3f) * att[BandPulse.MELODY]
        for (k in 0..1) { val sd = if (k == 0) 1f else -1f; val b = (Bone.EAR + 2 * k) * 16; val x = sd * e.base[0]; val mx = sd * (e.base[0] + e.tip[0]) * 0.5f; val my = (e.base[1] + e.tip[1]) * 0.5f; val mz = (e.base[2] + e.tip[2]) * 0.5f
            for (t in 0..1) { System.arraycopy(r.bones, b + 16 * t, dm, 0, 16); Matrix.translateM(dm, 0, x, e.base[1], e.base[2]); Matrix.rotateM(dm, 0, -at(EARS[0], EARS[2]) + flick, 1f, 0f, 0f); Matrix.rotateM(dm, 0, -sd * at(EARS[1], EARS[3]), 0f, 0f, 1f); Matrix.translateM(dm, 0, -x, -e.base[1], -e.base[2])
                if (t == 1) { Matrix.translateM(dm, 0, mx, my, mz); Matrix.rotateM(dm, 0, -at(34f, 34f), 1f, 0f, 0f); Matrix.translateM(dm, 0, -mx, -my, -mz) }
                System.arraycopy(dm, 0, r.bones, b + 16 * t, 16) } }
    }
    private fun lying2(o: FloatArray) { System.arraycopy(o, 0, cm, 0, 16); for (r in 0..2) { o[4 + r] = -cm[8 + r]; o[8 + r] = cm[4 + r] } }
    private fun onKeys(r: Rig, h: Hold) { val n = rabbit.beast ?: return
        for (k in 0..1) { if (joy >= 0.5f) { h.on[k] = 0f; continue }; val x = if (k == 0) kr else kl; val st = if (k == 0) strikeR else strikeL; val up = (if (xylophone) 0.17f else 0.075f) * (1f - ease(min(1f, st * 1.8f))) + 0.010f * sin(beat * TAU + k)
            if (xylophone) { world(x, 0.135f + up, 0.02f, tip[k]); reach(h, r, n, k, tip[k], MALLET, 0.16f) } else { val bl = keys.any { it.black && abs(it.x - x) < 0.012f }; world(x, (if (bl) 0.134f else 0.112f) + n.a.paw[0].d * 0.80f * r.scaleOf(n) + up, if (bl) -0.075f else -0.005f, p); h.hand(k, p) } } }

    // ---- l'ours
    private fun kit(x: Float, y: Float, z: Float, mesh: SMesh, tx: Float = 0f, tz: Float = 0f) { System.arraycopy(km, 0, m, 0, 16); Matrix.translateM(m, 0, x, y, z); if (tz != 0f) Matrix.rotateM(m, 0, tz, 0f, 0f, 1f); if (tx != 0f) Matrix.rotateM(m, 0, tx, 1f, 0f, 0f); put(mesh, m, 0.2f) }
    private fun drums() {
        val x = at(0.74f, 1.27f); val y = at(0.92f, 0.17f); val z = at(-1.42f, -0.62f); Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, LOWER, z - 0.12f); Matrix.scaleM(m, 0, 1.02f, y - LOWER, 0.86f); put(sliceMs[0], m, 0.2f)
        Matrix.setIdentityM(km, 0); Matrix.translateM(km, 0, x, y, z); val kick = att[Drum.KICK.ordinal]; val s = 0.335f
        kit(0f, s + 0.012f, 0.02f, kickM, 90f); System.arraycopy(km, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, s + 0.012f, 0.384f); val ks = 1f + 0.02f * kick; Matrix.scaleM(m, 0, ks, ks, 1f + 0.6f * kick * cos(clock * 70f)); put(kickHeadM, m, 0.2f)
        kit(-0.165f, 0.690f, 0.12f, tomAM, 14f, 5f); kit(0.175f, 0.690f, 0.12f, tomBM, 14f, -5f); kit(-0.47f, 0.05f, 0.02f, floorTomM); kit(SNAREX, 0.420f, SNAREZ, snareM, 6f); kit(0f, 0f, 0f, rackM); kit(0f, 0f, -0.56f, stoolM)
        val hat = max(att[Drum.HAT.ordinal], att[Drum.SHAKER.ordinal]); val crash = att[Drum.CRASH.ordinal]
        for (k in 0..1) kit(HATX, 0.655f + k * (0.026f + 0.020f * (1f - hat)), HATZ, hatM, if (k == 0) 180f else 4f * hat * sin(clock * 50f)); crashV += -crashSw * dt * 120f; crashV *= exp(-dt * 2.2f); crashSw = (crashSw + crashV * dt * 6f).coerceIn(-22f, 22f); kit(CRASHX, 0.985f, CRASHZ, crashM, 12f + crashSw)
        put(bear, x, y + SEAT - 0.17f, z - 0.56f, 0f, 1f); eyes(bear, 0f, 0.8f, 1.2f); mood(bear, max(look * 0.6f, if (level > 1.6f) kick else 0f))
        bear.extra = { r, _ -> sway(bear, r, 0f, amp * 1.1f); r.stepL = 0f; r.leanTo = 6f + 24f * bow; r.headNod += 5f * kick + 2f; r.headTurn += -8f * hat * (1f - look) + 10f * crash; if (joy > 0.4f) { cheer(r, 1.3f); val w = lay * (1f - bow); r.hy -= 0.26f * w; r.oy -= 0.26f * w; r.hx += 0.10f * w; r.ox += 0.10f * w } }
        bear.act(dt); val n = bear.beast ?: return
        for (k in 0..1) { bear.rig.paw(n, k, p); if (joy >= 0.5f) { q[0] = p[0] * 1.0f + (if (k == 0) 0.10f else -0.10f); q[1] = p[1] + 0.3f; q[2] = p[2] + 0.02f; along(p, q, 1f, m) } else along(p, tipB[k], 1f, m); put(stickM, m, 0.2f) }
        cast(bear, 0.9f)
    }
    private val tipB = Array(2) { FloatArray(3) }
    private fun onDrums(r: Rig, h: Hold) { val n = bear.beast ?: return; for (k in 0..1) { val s = if (k == 0) 1f else -1f; to(km, s * 0.24f, SEAT - 0.02f, -0.22f, p); h.foot(k, p[0], p[1], p[2]) }
        if (joy >= 0.5f) { for (k in 0..1) { val s = if (k == 0) 1f else -1f; h.on[k] = 0f; h.grip(k, s * 0.3f, 1f, 0.1f) }; return }
        val hat = max(att[Drum.HAT.ordinal], att[Drum.SHAKER.ordinal]); val snare = max(att[Drum.SNARE.ordinal], att[Drum.RIM.ordinal]); val crash = att[Drum.CRASH.ordinal]
        if (pulse != null && !started && att[Drum.RIM.ordinal] > 0.02f) { // quatre coups de baguettes au-dessus de la tête
            val c = att[Drum.RIM.ordinal]; for (k in 0..1) { val s = if (k == 0) 1f else -1f; to(km, s * (0.05f - 0.035f * c), 1.62f, -0.36f, tipB[k]); to(km, s * (0.27f - 0.04f * c), 1.42f, -0.36f, p); h.hand(k, p); h.grip(k, tipB[k][0] - p[0], tipB[k][1] - p[1], tipB[k][2] - p[2]) }; return }
        val a = 1f - ease(min(1f, hat * 1.6f)); to(km, HATX + 0.07f, 0.700f + 0.15f * a, HATZ - 0.02f, tipB[1]); reach(h, r, n, 1, tipB[1], STICK, 0.20f)
        val cs = ease(min(1f, crash * 1.5f)); val sn = 1f - ease(min(1f, snare * 1.6f)); to(km, mixf(SNAREX - 0.03f, CRASHX - 0.13f, cs), mixf(0.565f + 0.17f * sn, 1.02f, cs), mixf(SNAREZ, CRASHZ, cs), tipB[0]); reach(h, r, n, 0, tipB[0], STICK, 0.20f)
    }

    // ---- le renard
    private fun guitarist() {
        put(fox, at(-1.24f, -2.30f), 0f, at(0.02f, 0.20f), at(10f, 12f) * (1f - joy), 1.08f); eyes(fox, 0f, 0.7f, 1.3f); mood(fox, max(look * 0.7f, if (level > 1.4f && sin(beat * 0.785f) > 0.3f) 1f else 0f)); val g = att[BandPulse.GUITAR]
        fox.extra = { r, _ -> sway(fox, r, 0f, amp * 1.1f); r.leanTo = 3f + 30f * bow; r.bob = 0.035f * level * abs(sin(beat * PI.toFloat())) * (1f - look) * (1f - joy); r.headNod += 3f * g; if (joy > 0.4f) cheer(r, 0f, true) }
        fox.act(dt); if (fox.beast == null) return; put(guitarM, gm, 0.2f)
        // la sangle passe sur l'épaule, du côté du manche
        bone(fox.rig, Bone.CHEST, dm); to(gm, 0.02f, if (colour == Colour.PICNIC) 0.12f else 0.16f, 0.03f, q); val a = fox.beast!!.a; to(dm, 0.105f, a.shoulder[1] + 0.075f, 0.055f, p); to(dm, 0.150f, a.shoulder[1] - 0.02f, 0.150f, q2); hose(q[0], q[1], q[2], q2[0], q2[1], q2[2], p[0], p[1], p[2], 0.016f, 0.016f, STRAP, 0.1f).kind = LEATHER
        cast(fox)
    }
    private fun onGuitar(r: Rig, h: Hold) { val uke = colour == Colour.PICNIC; val g = ease(min(1f, att[BandPulse.GUITAR] * 1.4f)); bone(r, Bone.CHEST, dm); Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, if (uke) -0.045f else -0.055f, if (uke) 0.545f else 0.500f, if (uke) 0.235f else 0.240f); Matrix.rotateM(m, 0, -6f, 1f, 0f, 0f); Matrix.rotateM(m, 0, -62f + 3f * sin(beat * 1.57f), 0f, 0f, 1f); mult(gm, dm, m)
        // la patte gratte de haut en bas, l'autre change de case avec les accords
        val k = (floor(beat / 2f).toInt() * 5) % 4; val pos = if (uke) 0.175f + 0.030f * k else 0.230f + 0.045f * k; fret += (pos - fret) * min(1f, dt * 9f); val z0 = if (uke) 0.052f else 0.062f
        to(gm, 0.018f, fret, z0 - 0.022f, p); h.hand(0, p); h.grip(0, gm[4], gm[5], gm[6]); if (joy > 0.5f) h.on[1] = 0f else { to(gm, 0.075f - 0.15f * g, if (uke) -0.045f else -0.055f, z0 + 0.060f + 0.02f * (1f - g), p); h.hand(1, p) } }

    // ---- le chat
    private fun bassist() {
        val x = at(1.36f, 2.42f); val z = at(-0.12f, 0.02f); put(cat, x, 0f, z, -14f * (1f - joy), 1.10f); eyes(cat, 0f, 0.7f, 1.3f); mood(cat, max(look * 0.7f, if (level > 1.4f && sin(beat * 0.785f + 2f) > 0.4f) 1f else 0f)); val g = att[BandPulse.BASS]
        Matrix.setIdentityM(gm2, 0); Matrix.translateM(gm2, 0, x - 0.17f, 0f, z + 0.36f); Matrix.rotateM(gm2, 0, -13f, 0f, 1f, 0f); Matrix.rotateM(gm2, 0, 15f + 1.3f * sin(beat * 1.57f + 1.2f) + 3f * bow, 0f, 0f, 1f); Matrix.rotateM(gm2, 0, -5f, 1f, 0f, 0f); Matrix.scaleM(gm2, 0, 0.95f, 0.95f, 0.95f)
        cat.extra = { r, _ -> sway(cat, r, 0.5f, amp * 0.75f); r.leanTo = 6f + 22f * bow; r.twistTo += -15f * (1f - joy); r.headTilt -= 7f * (1f - joy); r.headNod += 4f * g; if (joy > 0.4f) cheer(r, 2f, true) }
        cat.act(dt); if (cat.beast == null) return; put(bassM, gm2, 0.2f); cast(cat)
    }
    private val gm2 = FloatArray(16)
    private fun onBass(r: Rig, h: Hold) { val g = ease(min(1f, att[BandPulse.BASS] * 1.4f)); val pos = 0.985f + 0.060f * (((pulse?.hits?.get(BandPulse.BASS) ?: 0) * 3) % 4); stop += (pos - stop) * min(1f, dt * 12f)
        to(gm2, -0.004f, stop, 0.088f, p); h.hand(1, p); h.grip(1, gm2[4], gm2[5], gm2[6]); if (joy > 0.5f) h.on[0] = 0f else { to(gm2, 0.105f - 0.14f * g, 0.665f + 0.02f * g, 0.180f + 0.035f * sin(3.14159f * g), p); h.hand(0, p) } }

    // ---- la loutre : elle se balance sur ses longues notes, et abaisse sa clarinette quand elle se tait
    private val reed = colour.wind == Inst.CLARINET
    private fun winds() {
        blowFor -= dt; awake -= dt; blow += ((if (blowFor > 0f) 1f else 0f) - blow) * min(1f, dt * 12f); raised += ((if (awake > 0f || joy < 0.1f && !started) 1f else 0f) - raised) * min(1f, dt * 3.5f)
        val x = at(-0.88f, -1.20f); val y = at(0.92f, 0.14f); val z = at(-1.42f, -0.62f); Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, LOWER, z); Matrix.scaleM(m, 0, 0.56f, y - LOWER, 0.52f); put(sliceMs[1], m, 0.2f)
        put(otter, x, y, z, 8f * (1f - joy), 1.10f); eyes(otter, 0f, 0.8f, 1.2f, look * (if (reed) 0.7f else 1f)); mood(otter, if (reed && raised > 0.5f) -1f else max(look * 0.7f, blow))
        otter.extra = { r, _ -> sway(otter, r, 0.25f, amp * (if (reed) 0.8f else 1f)); r.leanTo = 2f + 28f * bow - 4f * blow; if (reed) { r.headNod = r.headNod * 0.4f + 5f - 5f * blow * sin(beat * 1.57f); r.headTilt *= 0.6f; if (blow > 0.4f) r.eyeWide = 0.75f }; if (joy > 0.4f) cheer(r, 1f, reed) }
        otter.act(dt); if (otter.beast == null) return
        if (reed) put(reedM, gm3, 0.2f) else { for (k in 0..1) { bone(otter.rig, Bone.CHEST, dm); val s = if (k == 0) 1f else -1f; System.arraycopy(dm, 0, m, 0, 16); Matrix.translateM(m, 0, s * open2 * 0.5f, ACY, ACZ); Matrix.scaleM(m, 0, s, 1f, 1f); put(boxM, m, 0.2f)
                val a = otter.beast!!.a; to(dm, s * 0.115f, a.shoulder[1] + 0.07f, 0.06f, p); to(dm, s * (open2 * 0.5f + 0.03f), ACY + 0.150f, ACZ + 0.02f, q); to(dm, s * 0.19f, a.shoulder[1] - 0.02f, 0.21f, q2); hose(p[0], p[1], p[2], q2[0], q2[1], q2[2], q[0], q[1], q[2], 0.016f, 0.016f, STRAP, 0.1f).kind = LEATHER }
            System.arraycopy(dm, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, ACY, ACZ); Matrix.scaleM(m, 0, open2, 1f, 1f); put(bellowsM, m, 0.2f) }
        cast(otter, 0.9f)
    }
    private val gm3 = FloatArray(16); private var open2 = 0.3f
    private fun onWind(r: Rig, h: Hold) { val n = otter.beast ?: return
        if (reed) { val low = 1f - raised * (1f - joy); bone(r, Bone.HEAD, dm); Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, 0f, n.a.mouth[0] - 0.012f - 0.20f * low, n.a.nose[1] - 0.030f + 0.05f * low); Matrix.rotateM(m, 0, -17f + 5f * low, 1f, 0f, 0f); Matrix.rotateM(m, 0, 10f * low, 0f, 0f, 1f); Matrix.scaleM(m, 0, 0.95f, 0.95f, 0.95f); mult(gm3, dm, m); val key = 0.006f * sin(beat * 12.566f) * blow
            to(gm3, 0.030f, -0.185f, 0.010f + key, p); h.hand(0, p); h.grip(0, gm3[4], gm3[5], gm3[6]); if (joy > 0.5f) h.on[1] = 0f else { to(gm3, -0.030f, -0.300f, 0.010f - key, p); h.hand(1, p); h.grip(1, gm3[4], gm3[5], gm3[6]) }
        } else { // le soufflet s'ouvre et se ferme d'une note à l'autre, plus loin si elle est longue
            bellows += (bellowsTo * 0.8f + 0.1f - bellows) * min(1f, dt * (if (blowFor > 0f) 1.9f else 0.5f)); open2 = 0.15f + 0.17f * bellows; bone(r, Bone.CHEST, dm)
            for (k in 0..1) { val s = if (k == 0) 1f else -1f; to(dm, s * (open2 * 0.5f + 0.130f), ACY + 0.010f * sin(beat * 12.566f + k) * blow, ACZ + 0.010f, p); h.hand(k, p) } } }

    // ================================================================== le décor
    private val id = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private fun cool(i: Item, k: Float = 1f) { i.tint[0] = 1f - 0.38f * k; i.tint[1] = 1f - 0.24f * k; i.tint[2] = 1f - 0.05f * k }
    private fun scenery() {
        val wide = lay > 0.05f || asp > 1.0f; Matrix.setIdentityM(m, 0); lying(m); put(deckM, m, 0.2f, false, false); put(skirtM, id, 0.2f, false, false); put(bitsM, id, 0f, false, false).twoSided = true; put(leavesM, id, 0f, false, false).twoSided = true
        for ((i, g) in grassMs.withIndex()) { val it = put(g, id, 0f, false, false); it.kind = 5f; it.wave[0] = 0.022f; it.wave[1] = 2.3f; it.wave[2] = clock * 1.6f + i * 2f; it.wave[3] = 1f; cool(it) }
        cool(put(fernMs[0], id, 0f, false, false).also { it.kind = 5f }, 0.7f); if (wide) cool(put(fernMs[1], id, 0f, false, false).also { it.kind = 5f }, 0.7f)
        for ((i, t) in trunkMs.withIndex()) if (if (i < 2) lay < 0.5f else wide) { val it = put(t, id, 0f, false, false); it.kind = 5f; cool(it) }
        posts(); lamps(); put(groundM, id, 0f, false, false).also { it.kind = 6f; cool(it, 0.8f) }
    }
    /** Deux poteaux, une perche, et le rideau qui se ramasse contre eux. */
    private var px = 3f
    private fun posts() {
        px = min(ConcertStage.HALF - 0.12f, half * asp * (1f - PZ / eyeZ) + at(0.04f, -0.22f)); val o = curtain.coerceIn(0f, 1.05f)
        for (s in intArrayOf(-1, 1)) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, s * px, 0f, PZ); if (s < 0) Matrix.rotateM(m, 0, 180f, 0f, 1f, 0f); put(postM, m, 0.2f)
            // fermé : un grand pan ; ouvert : ramassé par sa cordelière
            val w = (px - 0.05f) * (1f - ease(o)) + 0.10f; if (o < 0.97f) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, s * (px - 0.05f), POST - 0.10f, PZ); Matrix.scaleM(m, 0, -s * max(0.42f, w) / 2.6f, 1f, 1f + 0.8f * o); val it = put(veilM, m, 0.2f, false, false); it.twoSided = true; it.wave[0] = 0.02f + 0.10f * abs(curtainV); it.wave[1] = 4f; it.wave[2] = clock * 1.3f; it.wave[3] = 0.6f }
            else { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, s * (px - 0.05f), POST - 0.10f, PZ); Matrix.scaleM(m, 0, at(0.72f, 1f), 1f, 1f); val it = put(tiedMs[if (s < 0) 0 else 1], m, 0.2f, false, false); it.twoSided = true; it.wave[0] = 0.008f; it.wave[1] = 3f; it.wave[2] = clock * 0.9f; it.wave[3] = 0.6f } }
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, 0f, POST - 0.09f, PZ); Matrix.scaleM(m, 0, px + 0.16f, 1f, 1f); lying(m); put(beamM, m, 0.2f, false, false)
    }
    private val lampAt = Array(5) { FloatArray(3) }
    /** Une corde de lampes d'un arbre à l'autre derrière les musiciens, et cinq lanternes de papier : elles luisent un peu plus sur les temps. */
    private fun lamps() {
        val beatGlow = (0.5f + 0.5f * cos(beat * TAU)) * 0.10f * level; val w = at(2.3f, 4.6f); val top = at(3.05f, 2.42f)
        for (g in 0..1) { val x0 = if (g == 0) -w else 0f; val x1 = if (g == 0) 0f else w; val z = at(-2.0f, -1.7f); val sag = at(0.42f, 0.30f); val n = 9; for (i in 0 until n) { val y = { t: Float -> top - 4f * sag * t * (1f - t) }; val a = i / n.toFloat(); val c = (i + 1f) / n; val h = (a + c) * 0.5f; hose(mixf(x0, x1, a), y(a), z, mixf(x0, x1, h), y(h), z, mixf(x0, x1, c), y(c), z, 0.008f, 0.008f, CORD, 0.05f).also { it.casts = false }
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, mixf(x0, x1, h), y(h) - 0.055f, z); val it = put(bulbM, m, 0f, false, false); it.kind = 5f; it.glow = 0.12f * sin(clock * 0.9f + i * 2.1f + g) + beatGlow * 2f - 0.15f } }
        for (i in 0..4) { val s = LAMPS[i]; val x = at(s[0], s[3]); val y = at(s[1], s[4]); val z = at(s[2], s[5]); val a = 1.6f * sin(clock * 0.9f + i * 1.7f); val e = at(1f, 0.82f); lampAt[i][0] = x; lampAt[i][1] = y; lampAt[i][2] = z; Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, y + 0.88f * e, z); Matrix.rotateM(m, 0, a, 0f, 0f, 1f); Matrix.translateM(m, 0, 0f, -0.88f * e, 0f); Matrix.scaleM(m, 0, e, e, e); val it = put(lampMs[i % 3], m, 0f, false, false); it.kind = 5f; it.glow = beatGlow - 0.22f }
    }

    // ================================================================== le public
    private var handsUp = 0f
    private fun crowd() {
        val clap = att[Drum.CLAP.ordinal]; val cheer = if (over > 0.8f) 1f else 0f; val hi = if (cheer > 0f || level > 0.9f) 1f else 0f; handsUp += (hi - handsUp) * min(1f, dt * 0.6f); val n = if (!AUDIENCE) 0 else if (lay > 0.5f) 6 else 4
        for (k in fans.indices) { val a = fans[k]; if (k >= n) continue; val ph = (k * 0.618f) % 1f; val s = 0.86f; val wide = lay > 0.5f
            val u = if (wide) WIDEFANS[k * 2] else (k - (n - 1) / 2f) / ((n - 1) / 2f) * 0.86f; val x = u * fanSpan; val b = a.beast ?: continue; val tall = b.a.crown * a.rig.scaleOf(b)
            put(a, x, fanTop - tall + (if (wide) WIDEFANS[k * 2 + 1] else 0.46f - 0.36f * sstep(0.80f, 1.40f, asp)) + 0.04f * sin(k * 2.3f) + cheer * (0.07f * abs(sin(clock * 6f + ph * 6f)) - 0.10f), FANZ - 0.12f * (k % 2), 180f - x * (if (wide) 11f else 7f), s); a.lookAt(0f, 0.9f, 0.3f)
            a.extra = { r, _ -> sway(a, r, ph * 0.12f, 0.6f + 0.25f * level); val e = if (cheer > 0f) 0.5f + 0.5f * sin(clock * 17f + ph * 6f) else ease(min(1f, clap * 1.5f)); val o = 0.10f + 0.26f * (1f - e); r.hx = o; r.ox = o; r.hy = 0.62f + 0.62f * handsUp * (1f - joy); r.oy = r.hy; r.hz = 0.30f; r.oz = 0.30f; r.quick = 26f }
            a.act(dt); beasts.add(a.rig, b, null, 1f, 0.5f) }
    }

    private class Flower(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, val c: FloatArray, var a: Float, var va: Float, val yaw: Float, var still: Boolean = false)
    private val thrown = ArrayList<Flower>(); private var nextThrow = 0f; private var nextPop = 0f
    /** À la fin : des fleurs lancées par le public, et des feuilles d'or qui tombent. */
    private fun bouquet() {
        if (over > 0.6f && over < 7f && clock > nextPop) { nextPop = clock + 0.06f; val c = FLAGS[rnd.nextInt(5)]; val w = at(1.9f, 3.4f); part(PAPER, rf(-w, w), at(3.6f, 2.5f), rf(-1.4f, 1.2f), rf(0.05f, 0.085f), rf(-0.3f, 0.3f), -0.5f, 0f, 4.5f, 0.9f, 1.4f, c[0], c[1], c[2]) }
        if (over > 1.6f && over < 6.5f && clock > nextThrow && thrown.size < 14) { nextThrow = clock + rf(0.16f, 0.36f); val w = at(1.6f, 2.6f); val x0 = rf(-w, w); val x1 = rf(-w, w); val z1 = rf(1.0f, 1.45f); val t = 1.15f; thrown.add(Flower(x0, -0.2f, 3.9f, (x1 - x0) / t, (0.25f + 0.5f * G * t * t) / t, (z1 - 3.9f) / t, BLOOMS[rnd.nextInt(BLOOMS.size)], rf(-180f, 180f), rf(180f, 340f), rf(-180f, 180f))) }
        for (o in thrown) { if (!o.still) { o.vy -= G * dt; o.x += o.vx * dt; o.y += o.vy * dt; o.z += o.vz * dt; o.a += o.va * dt; if (o.y < 0.045f && o.vy < 0f) { o.y = 0.045f; if (o.vy < -1.2f) { o.vy *= -0.26f; o.vx *= 0.4f; o.vz *= 0.4f; o.va *= 0.3f } else { o.still = true; o.a = 84f } } }
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, o.x, o.y, o.z); Matrix.rotateM(m, 0, o.yaw, 0f, 1f, 0f); Matrix.rotateM(m, 0, if (o.still) 84f else o.a, 1f, 0f, 0f); put(heartF, m, 0f).twoSided = true; put(daisyM, m, 0f).also { it.twoSided = true; for (i in 0..2) it.tint[i] = o.c[i] } }
    }

    // ================================================================== par-dessus
    override fun solids() { painted(painting, eye[0] * 0.02f, 0.92f, HUE); super.solids() }
    override fun glow() {
        val beatGlow = (0.5f + 0.5f * cos(beat * TAU)) * level
        for (l in lampAt) sprite(l[0], l[1], l[2], 0.62f, 1f, 0.52f, 0.18f, 0.10f + 0.03f * beatGlow, 2f)
        // quelques lucioles
        for (i in 0 until 12) { val a = clock * (0.12f + 0.03f * (i % 4)) + i * 2.4f; val x = sin(a * 1.3f + i) * at(2.2f, 4.2f); val y = 0.5f + 1.3f * ((i * 0.618f) % 1f) + 0.2f * sin(a * 2.1f); val z = -2.2f - 1.2f * ((i * 0.37f) % 1f); val b = max(0f, sin(clock * 1.1f + i * 1.9f)); sprite(x, y, z, 0.055f, 0.95f, 0.90f, 0.35f, 0.75f * b, 2f) }
        motes(); drawFx()
    }

    /** Le téléphone peine : moins de couches de poils ; retenu pour les concerts suivants. */
    override fun lighten(): Boolean { if (step >= PELTS.lastIndex) return false; step++; return true }
    override fun enrich(): Boolean { if (step <= (if (Quality.light) 1 else 0)) return false; step--; return true }
    init { if (Quality.light) step = max(step, 1) else if (Quality.fine) step = 0 }
    private companion object {
        /** Couches de poils à chaque cran, et le cran trouvé sur ce téléphone. */
        private val PELTS = intArrayOf(12, 9, 7); private var step = 0
        const val TAU = 6.2831853f; const val G = 6.2f; const val FANZ = 3.0f; const val LOWER = -0.02f
        /** Le poteau du rideau : hauteur, et place vers le public. */
        /** Le public, de dos, devant la scène ; faux : la scène seule. */
        const val AUDIENCE = true
        /** Oreilles du lapin, debout puis couché : en arrière, vers le côté (degrés). */
        val EARS = floatArrayOf(30f, 4f, 34f, 14f)
        const val POST = 3.05f; const val DROP = POST - 0.12f; const val PZ = 1.45f; const val SEAT = 0.27f
        /** Instrument du lapin : largeur, hauteur, avancée, inclinaison (rad). */
        const val WIDE = 1.16f; const val IY = 0.48f; const val IZ = 1.06f; const val TILT = 0.42f
        /** L'accordéon, sur la poitrine de la loutre. */
        const val ACY = 0.60f; const val ACZ = 0.325f
        const val LEATHER = -4.5f
        /** Un peu plus douce que dans l'arène : cinq animaux et du bois clair la reçoivent. */
        val LAMP = floatArrayOf(2.6f, 1.46f, 0.66f); val STRAP = rgb(0x6A4027); val CORD = rgb(0x3E2C22); val HUE = floatArrayOf(1f, 0.96f, 1.02f)
        /** Lanternes : place debout (x, y, z), puis couché. */
        val LAMPS = arrayOf(floatArrayOf(-1.55f, 2.45f, -1.9f, -3.05f, 1.72f, -1.6f), floatArrayOf(1.62f, 2.55f, -1.9f, 3.10f, 1.78f, -1.6f), floatArrayOf(0f, 2.75f, -2.2f, 0.02f, 1.86f, -2.0f), floatArrayOf(-0.85f, 3.05f, -2.6f, -1.75f, 1.95f, -2.4f), floatArrayOf(0.95f, 3.15f, -2.6f, 1.95f, 2.0f, -2.4f))
        /** Couché : place (part de la largeur) et hauteur visible de chacun ; les plus grands sur les côtés. */
        val WIDEFANS = floatArrayOf(-0.93f, 0.52f, -0.73f, 0.30f, -0.42f, 0.14f, 0.36f, 0.12f, 0.74f, 0.30f, 0.93f, 0.48f)
        val BLOOMS = arrayOf(rgb(0xF6F1E6), rgb(0xE8B84A), rgb(0xD9785A), rgb(0xC9A6E0))
    }
}
