package com.goodbrainrot.app.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

// ===========================================================================
// Vroum — rendu des OUVRAGES du circuit (tracé : VroumRoad.kt).
//  - TUNNEL : une colline (ou un immeuble) percée d'un portail en pierre ; dedans, voûte texturée, arceaux et lampes qui
//    défilent, deux lignes lumineuses au ras du sol qui montrent la route ; à la sortie, le jour déborde puis s'estompe.
//  - PONT : la route enjambe une rivière, un canyon, de la lave ou des nuages ; parapets, puis haubans, arches ou lanternes.
// Géométrie recalculée à chaque image dans le tampon du renderer : aucune allocation. Textures dessinées au chargement
// (128 px, répétées), seulement celles du circuit en cours.
// ===========================================================================

/** Matières dessinées à la volée. */
internal enum class VMat { ROCK, BRICK, PLANK, PANEL, ICE, CANDY, CLOUD, NEON, GLASS, WATER, LAVA, GROUND, TOWER, SPACE, SLAB }

/** Structure d'un pont : haubans, parapets à lanternes, portiques en treillis. */
internal enum class VSpan { CABLE, STONE, TRUSS }

/**
 * Habillage des ouvrages d'un circuit. [wall]/[wallC] : voûte ; [trim] : portail, arceaux ; [lamp] : lampes ; [deep] :
 * pénombre ; [low]/[top] : bas et haut de la colline ([hill] = sa matière ; TOWER = un immeuble). [span], [spanM], [spanC] :
 * pont ; [void]/[voidC] : ce qui coule dessous ([glow] : il éclaire tout seul) ; [depth] : profondeur (m).
 */
internal class VBuild(val wall: VMat, val wallC: C3, val trim: C3, val lamp: C3, val deep: C3, val hill: VMat, val low: C3, val top: C3,
                      val span: VSpan, val spanM: VMat, val spanC: C3, val void: VMat, val voidC: C3, val depth: Float = 8f, val glow: Boolean = false)

private val WARM = C3(1f, 0.74f, 0.42f); private val COOL = C3(0.62f, 0.86f, 1f); private val DIM = C3(0.44f, 0.42f, 0.52f)
private val STONE = C3(0.80f, 0.76f, 0.72f); private val GREY = C3(0.66f, 0.68f, 0.74f); private val WOOD = C3(0.78f, 0.52f, 0.30f)
private val RIVER = C3(0.26f, 0.62f, 0.86f)

private val BUILDS: Map<String, VBuild> = mapOf(
    "forest" to VBuild(VMat.ROCK, C3(0.62f, 0.52f, 0.50f), STONE, WARM, DIM, VMat.GROUND, C3(0.44f, 0.38f, 0.36f), C3(0.24f, 0.56f, 0.26f), VSpan.STONE, VMat.BRICK, STONE, VMat.WATER, C3(0.42f, 0.46f, 0.80f)),
    "night" to VBuild(VMat.ROCK, C3(0.50f, 0.50f, 0.66f), C3(0.62f, 0.62f, 0.74f), WARM, C3(0.42f, 0.44f, 0.60f), VMat.GROUND, C3(0.22f, 0.22f, 0.32f), C3(0.10f, 0.26f, 0.15f), VSpan.STONE, VMat.BRICK, C3(0.46f, 0.46f, 0.60f), VMat.WATER, C3(0.12f, 0.18f, 0.42f)),
    "volcano" to VBuild(VMat.ROCK, C3(0.62f, 0.38f, 0.32f), C3(0.52f, 0.44f, 0.44f), C3(1f, 0.46f, 0.16f), C3(0.50f, 0.36f, 0.36f), VMat.ROCK, C3(0.30f, 0.17f, 0.15f), C3(0.36f, 0.22f, 0.19f), VSpan.STONE, VMat.ROCK, C3(0.46f, 0.40f, 0.42f), VMat.LAVA, C3(1f, 1f, 1f), 9f, glow = true),
    "tokyo" to VBuild(VMat.NEON, C3(1f, 1f, 1f), C3(0.42f, 0.40f, 0.60f), C3(0.95f, 0.42f, 0.86f), C3(0.52f, 0.46f, 0.72f), VMat.TOWER, C3(0.34f, 0.32f, 0.52f), C3(0.42f, 0.38f, 0.62f), VSpan.CABLE, VMat.PANEL, C3(0.95f, 0.30f, 0.32f), VMat.WATER, C3(0.12f, 0.14f, 0.40f), 9f),
    "snow" to VBuild(VMat.ICE, C3(0.62f, 0.80f, 1f), C3(0.86f, 0.92f, 1f), C3(0.74f, 0.90f, 1f), C3(0.50f, 0.60f, 0.80f), VMat.GROUND, C3(0.66f, 0.74f, 0.88f), C3(0.98f, 1f, 1f), VSpan.TRUSS, VMat.PLANK, C3(0.74f, 0.50f, 0.32f), VMat.WATER, C3(0.42f, 0.72f, 0.94f)),
    "beach" to VBuild(VMat.ROCK, C3(0.92f, 0.76f, 0.56f), C3(0.98f, 0.90f, 0.74f), WARM, C3(0.54f, 0.48f, 0.50f), VMat.ROCK, C3(0.86f, 0.70f, 0.50f), C3(0.52f, 0.72f, 0.36f), VSpan.CABLE, VMat.PANEL, C3(0.98f, 0.98f, 1f), VMat.WATER, C3(0.12f, 0.72f, 0.84f), 7f),
    "desert" to VBuild(VMat.ROCK, C3(0.90f, 0.58f, 0.38f), C3(0.94f, 0.72f, 0.48f), WARM, C3(0.54f, 0.44f, 0.46f), VMat.ROCK, C3(0.80f, 0.44f, 0.28f), C3(0.90f, 0.60f, 0.38f), VSpan.TRUSS, VMat.PLANK, WOOD, VMat.GROUND, C3(0.62f, 0.34f, 0.24f), 13f),
    "city" to VBuild(VMat.PANEL, C3(0.74f, 0.76f, 0.80f), C3(0.86f, 0.88f, 0.92f), C3(1f, 0.90f, 0.62f), C3(0.50f, 0.50f, 0.58f), VMat.TOWER, C3(0.62f, 0.58f, 0.62f), C3(0.80f, 0.74f, 0.72f), VSpan.CABLE, VMat.PANEL, C3(0.92f, 0.40f, 0.28f), VMat.WATER, C3(0.24f, 0.54f, 0.76f), 9f),
    "space" to VBuild(VMat.PANEL, C3(0.56f, 0.56f, 0.80f), C3(0.70f, 0.74f, 0.92f), C3(0.50f, 1f, 0.92f), C3(0.46f, 0.44f, 0.70f), VMat.ROCK, C3(0.32f, 0.28f, 0.48f), C3(0.44f, 0.40f, 0.62f), VSpan.CABLE, VMat.PANEL, C3(0.78f, 0.82f, 1f), VMat.SPACE, C3(1f, 1f, 1f), 14f, glow = true),
    "ocean" to VBuild(VMat.GLASS, C3(0.62f, 0.92f, 1f), C3(0.88f, 0.92f, 0.96f), COOL, C3(0.66f, 0.84f, 0.94f), VMat.GROUND, C3(0.4f, 0.5f, 0.5f), C3(0.5f, 0.6f, 0.55f), VSpan.STONE, VMat.PANEL, STONE, VMat.WATER, RIVER),
    "candy" to VBuild(VMat.CANDY, C3(1f, 1f, 1f), C3(1f, 0.96f, 0.98f), C3(1f, 0.82f, 0.62f), C3(0.68f, 0.56f, 0.66f), VMat.CLOUD, C3(0.98f, 0.56f, 0.72f), C3(1f, 0.80f, 0.90f), VSpan.STONE, VMat.CANDY, C3(1f, 1f, 1f), VMat.WATER, C3(1f, 0.66f, 0.82f), 7f),
    "farm" to VBuild(VMat.PLANK, C3(0.94f, 0.62f, 0.40f), C3(0.98f, 0.94f, 0.88f), WARM, C3(0.52f, 0.46f, 0.46f), VMat.GROUND, C3(0.52f, 0.44f, 0.28f), C3(0.44f, 0.70f, 0.26f), VSpan.TRUSS, VMat.PLANK, C3(0.86f, 0.30f, 0.24f), VMat.WATER, C3(0.30f, 0.66f, 0.88f), 6f),
    "jungle" to VBuild(VMat.BRICK, C3(0.58f, 0.62f, 0.50f), C3(0.72f, 0.72f, 0.58f), C3(1f, 0.66f, 0.28f), C3(0.42f, 0.46f, 0.42f), VMat.GROUND, C3(0.34f, 0.36f, 0.26f), C3(0.16f, 0.50f, 0.20f), VSpan.TRUSS, VMat.PLANK, C3(0.66f, 0.46f, 0.26f), VMat.WATER, C3(0.22f, 0.60f, 0.56f), 11f),
    "dino" to VBuild(VMat.ROCK, C3(0.78f, 0.60f, 0.48f), C3(0.86f, 0.76f, 0.62f), WARM, C3(0.50f, 0.44f, 0.46f), VMat.ROCK, C3(0.56f, 0.40f, 0.30f), C3(0.36f, 0.56f, 0.24f), VSpan.STONE, VMat.ROCK, C3(0.80f, 0.68f, 0.54f), VMat.WATER, C3(0.40f, 0.62f, 0.62f), 10f),
    "spooky" to VBuild(VMat.BRICK, C3(0.56f, 0.46f, 0.68f), C3(0.54f, 0.50f, 0.66f), C3(1f, 0.60f, 0.22f), C3(0.44f, 0.38f, 0.56f), VMat.GROUND, C3(0.22f, 0.18f, 0.30f), C3(0.14f, 0.24f, 0.20f), VSpan.STONE, VMat.BRICK, C3(0.46f, 0.42f, 0.58f), VMat.WATER, C3(0.30f, 0.52f, 0.34f), 9f),
    "circuit" to VBuild(VMat.PANEL, C3(0.80f, 0.82f, 0.88f), C3(0.95f, 0.26f, 0.24f), C3(1f, 0.96f, 0.82f), C3(0.52f, 0.52f, 0.60f), VMat.GROUND, C3(0.62f, 0.64f, 0.66f), C3(0.28f, 0.64f, 0.28f), VSpan.TRUSS, VMat.PANEL, C3(0.92f, 0.94f, 0.98f), VMat.WATER, C3(0.26f, 0.60f, 0.86f), 7f),
    "ice" to VBuild(VMat.ICE, C3(0.56f, 0.82f, 0.98f), C3(0.88f, 0.98f, 1f), COOL, C3(0.48f, 0.64f, 0.82f), VMat.ICE, C3(0.64f, 0.84f, 0.96f), C3(0.95f, 1f, 1f), VSpan.CABLE, VMat.PANEL, C3(0.62f, 0.86f, 1f), VMat.WATER, C3(0.22f, 0.56f, 0.80f), 9f),
    "works" to VBuild(VMat.PANEL, C3(0.80f, 0.72f, 0.56f), C3(1f, 0.78f, 0.12f), WARM, C3(0.52f, 0.48f, 0.48f), VMat.GROUND, C3(0.66f, 0.54f, 0.36f), C3(0.76f, 0.66f, 0.44f), VSpan.TRUSS, VMat.PANEL, C3(1f, 0.74f, 0.10f), VMat.GROUND, C3(0.56f, 0.44f, 0.30f), 11f),
    "sky" to VBuild(VMat.CLOUD, C3(0.86f, 0.80f, 1f), C3(1f, 0.90f, 0.96f), C3(1f, 0.86f, 0.70f), C3(0.72f, 0.70f, 0.88f), VMat.CLOUD, C3(0.84f, 0.88f, 1f), C3(1f, 1f, 1f), VSpan.CABLE, VMat.PANEL, C3(1f, 0.82f, 0.42f), VMat.CLOUD, C3(0.62f, 0.80f, 1f), 12f),
    "cyber" to VBuild(VMat.NEON, C3(0.8f, 1f, 1f), C3(0.20f, 0.60f, 0.76f), C3(0.30f, 1f, 0.95f), C3(0.46f, 0.42f, 0.72f), VMat.TOWER, C3(0.22f, 0.16f, 0.44f), C3(0.30f, 0.20f, 0.56f), VSpan.CABLE, VMat.PANEL, C3(0.72f, 0.40f, 1f), VMat.SPACE, C3(0.8f, 0.7f, 1f), 12f, glow = true),
)

internal class VroumScape(private val gl: VroumRenderer, private val g: VroumGame, private val day: VDayNow) {
    val b: VBuild = BUILDS[g.theme.key] ?: BUILDS.getValue("forest")
    private val road = g.road
    private var tWall = 0; private var tHill = 0; private var tSpan = 0; private var tVoid = 0; private var tBank = 0; private var tTrim = 0
    val glass: Boolean get() = b.wall == VMat.GLASS

    fun load() {
        val made = HashMap<VMat, Int>()
        fun t(m: VMat) = made.getOrPut(m) { gl.repeatTexture(VMatPaint.paint(m), VMatPaint.N) }
        val has = road.feats
        if (has.any { it.kind == VKind.TUNNEL }) { tWall = t(b.wall); tHill = t(b.hill); tTrim = t(VMat.SLAB) }
        if (has.any { it.kind == VKind.BRIDGE }) { tSpan = t(b.spanM); tVoid = t(b.void); tBank = t(VMat.GROUND) }
    }

    // ------------------------------------------------------------------ voûte : profil en anse de panier (13 points)
    private val px = FloatArray(NP); private val py = FloatArray(NP)      // x en fraction de la demi-largeur, y en mètres
    private val nx = FloatArray(NP); private val ny = FloatArray(NP)      // vers l'intérieur
    private val pu = FloatArray(NP)                                       // abscisse le long de l'arc (tuiles de texture)
    private val ps = FloatArray(NP)                                       // éclairage : plus vif près des lampes
    init {
        for (k in 0 until NP) {
            when {
                k < 2 -> { px[k] = -1f; py[k] = k * 2.4f; nx[k] = 1f }
                k > NP - 3 -> { px[k] = 1f; py[k] = (NP - 1 - k) * 2.4f; nx[k] = -1f }
                else -> { val a = PI.toFloat() * (1f - (k - 2) / (NP - 5f)); px[k] = cos(a); py[k] = SPRING + (TOP - SPRING) * sin(a); nx[k] = -cos(a); ny[k] = -sin(a) }
            }
            if (k > 0) pu[k] = pu[k - 1] + kotlin.math.hypot((px[k] - px[k - 1]) * 6.8f, py[k] - py[k - 1]) / TILE
            val dl = min(abs(k - LK), abs(k - (NP - 1 - LK))).toFloat()
            ps[k] = 1.12f - 0.085f * dl
        }
    }

    // ------------------------------------------------------------------ ce qui est en vue
    /** Téléphone modeste : tranches plus longues, moins d'arceaux et de lampes au loin (décidé par VroumRenderer, voir [VroumRenderer.adapt]). */
    var lite = false
    /** Tunnel en vue : début et fin sur la route (m), ou -1. */
    var tunA = -1f; private set
    var tunB = -1f; private set
    private var briA = -1f; private var briB = -1f
    private var s = 0f

    fun frame(dist: Float) {
        s = dist; tunA = -1f; tunB = -1f
        val b0 = road.base(s)
        for (n in 0..(if (g.endless) 1 else 0)) for (f in road.feats) if (f.kind == VKind.TUNNEL) {
            val a = f.a + b0 + n * VRoad.LOOP; val e = f.b + b0 + n * VRoad.LOOP
            if (tunA < 0f && a < s + FAR && e > s + 1f) { tunA = a; tunB = e }
        }
    }
    /** Hauteur de la caméra à retirer sous une voûte. */
    fun duck(): Float = 0.9f * VDayNow.smooth(road.dark(s))
    private fun fade(z: Float) = VDayNow.smooth((FAR - 6f - z) / 55f)

    // ------------------------------------------------------------------ tunnel
    /** Fin de la tranche qui commence en [zw] : 5 m de près, 10 m au loin (deux fois moins de sommets, rien ne se voit à cette distance). */
    private fun segEnd(zw: Float, to: Float): Float = min(zw + (if (zw - s > (if (lite) 35f else 100f) && ((zw / SEG).roundToInt() and 1) == 0) 2f * SEG else SEG), to)
    private fun halfAt(zw: Float) = g.roadHalfAt(zw) + SIDE

    /** Colline et portail : éclairés par le jour. À dessiner avant l'intérieur. */
    fun portal() {
        if (tunA < 0f || glass) return
        val z = tunA - s
        if (z < 1.2f) return
        val al = fade(z)
        if (al < 0.01f) return
        val xc = g.xCenter(z); val y = g.groundY(tunA); val w = halfAt(tunA)
        val flat = b.hill == VMat.TOWER
        gl.begin()
        // colonnes : l'épaule gauche, les points de l'arche, l'épaule droite ; rangées : du bas vers la crête, qui recule
        val cols = SIDE_COLS * 2 + NP
        var pxx = 0f; var pyb = 0f; var pyt = 0f; var psd = 0f
        for (c in 0 until cols) {
            val x: Float; val yb: Float
            if (c < SIDE_COLS) { val u = 1f - c / SIDE_COLS.toFloat(); x = -w - (SPREAD - w) * u * u; yb = -0.6f }
            else if (c < SIDE_COLS + NP) { val k = c - SIDE_COLS; x = px[k] * w; yb = py[k] }
            else { val u = (c - SIDE_COLS - NP + 1) / SIDE_COLS.toFloat(); x = w + (SPREAD - w) * u * u; yb = -0.6f }
            val e = (abs(x) / SPREAD).coerceAtMost(1f)
            val yt = if (flat) CREST_Y + (if (((x + 200f) / 16f).toInt() % 2 == 0) 0f else 1.8f)
                     else max(yb + 0.2f, (CREST_Y + 1.6f * sin(x * 0.13f + tunA) + 0.9f * sin(x * 0.31f + 2f)) * (1f - e * e * e))
            val sd = 0.93f + 0.09f * sin(x * 0.57f + tunA * 0.3f)
            if (c > 0) for (r in 0 until ROWS) {
                val f0 = r / ROWS.toFloat(); val f1 = (r + 1) / ROWS.toFloat()
                val z0 = if (flat) z else z + HILL_D * f0 * f0; val z1 = if (flat) z else z + HILL_D * f1 * f1
                hillV(xc + pxx, y + pyb + (pyt - pyb) * f0, z0, f0, psd, pxx, al); hillV(xc + x, y + yb + (yt - yb) * f0, z0, f0, sd, x, al); hillV(xc + x, y + yb + (yt - yb) * f1, z1, f1, sd, x, al)
                hillV(xc + pxx, y + pyb + (pyt - pyb) * f0, z0, f0, psd, pxx, al); hillV(xc + x, y + yb + (yt - yb) * f1, z1, f1, sd, x, al); hillV(xc + pxx, y + pyb + (pyt - pyb) * f1, z1, f1, psd, pxx, al)
            }
            pxx = x; pyb = yb; pyt = yt; psd = sd
        }
        gl.flush(tHill)
        // encadrement du portail : claveaux clairs, posés un rien devant la colline
        gl.begin()
        ring(xc, y, w, z - 0.35f, -RIM, 0.12f, b.trim, 1f, al, joints = true)
        // clé de voûte (un coin de pierre, plus large en haut) et deux bornes au pied de l'arche
        val ka = al * ((z - 3f) / 14f).coerceIn(0f, 1f); val t = b.trim          // (elle s'efface avant de passer sous nos yeux)
        gl.quad(z - 0.7f, xc - 0.58f, y + TOP - 0.4f, xc + 0.58f, y + TOP - 0.4f, xc + 0.92f, y + TOP + 1.8f, xc - 0.92f, y + TOP + 1.8f, 0f, 0f, 1f, 1f, t.r * 1.06f, t.g * 1.06f, t.b * 1.06f, ka)
        strip(xc - 0.58f, y + TOP - 0.4f, z - 0.7f, xc + 0.58f, y + TOP - 0.4f, xc - 0.58f, y + TOP - 0.4f, z - 0.2f, xc + 0.58f, y + TOP - 0.4f, t, 0.9f, ka)
        for (sd in SIDES) box(xc + sd * (w + 0.75f) - 0.95f, xc + sd * (w + 0.75f) + 0.95f, y - 0.4f, y + 2.2f, z - 0.9f, z - 0.2f, b.trim, 0.96f, al, 1.9f, 1.3f)
        gl.flush(tTrim)
    }
    private fun hillV(x: Float, y: Float, z: Float, f: Float, sd: Float, lx: Float, al: Float) {
        val k = VDayNow.smooth((f - 0.02f) / 0.46f); val l = sd * (0.82f + 0.30f * f)
        gl.v(x, y, z, lx / 10f, (y + (z - tunA + s) * 0.6f) / 10f, (b.low.r + (b.top.r - b.low.r) * k) * l, (b.low.g + (b.top.g - b.low.g) * k) * l, (b.low.b + (b.top.b - b.low.b) * k) * l, al)
    }
    /** Anneau plat qui suit la voûte, entre deux décalages vers l'intérieur ([d0], [d1], en mètres ; négatif = dehors). */
    private fun ring(xc: Float, y: Float, w: Float, z: Float, d0: Float, d1: Float, c: C3, l: Float, al: Float, joints: Boolean = false) {
        for (k in 0 until NP - 1) {
            val sh = l * (if (joints) (if (k % 2 == 0) 1f else 0.93f) else ps[k])
            val ax = xc + px[k] * w; val bx = xc + px[k + 1] * w
            gl.quad(z, ax + nx[k] * d0, y + py[k] + ny[k] * d0, bx + nx[k + 1] * d0, y + py[k + 1] + ny[k + 1] * d0, bx + nx[k + 1] * d1, y + py[k + 1] + ny[k + 1] * d1, ax + nx[k] * d1, y + py[k] + ny[k] * d1,
                0f, 1f, 2f, 0f, c.r * sh, c.g * sh, c.b * sh, al)          // deux pierres par pan
        }
    }

    /** L'intérieur : voûte, arceaux, trottoirs, lignes lumineuses. Éclairé par les lampes (shader). */
    fun tube() {
        if (tunA < 0f) return
        val al = if (glass) 1f else fade(max(0f, tunA - s))
        if (al < 0.01f) return
        val from = max(tunA, floor((s - 4f) / SEG) * SEG); val to = min(tunB, s + FAR)
        val wc = b.wallC; val a = if (glass) 0.30f * fade(max(0f, tunA - s)) else al
        gl.begin()
        var zw = from
        while (zw < to - 0.01f) {
            val ze = segEnd(zw, to)
            val z0 = zw - s; val z1 = ze - s
            val x0 = g.xCenter(z0); val x1 = g.xCenter(z1); val y0 = g.groundY(zw); val y1 = g.groundY(ze); val w0 = halfAt(zw); val w1 = halfAt(ze)
            val u0 = (zw % TILE) / TILE + (if (glass) g.elapsed * 0.03f % 1f else 0f); val u1 = u0 + (ze - zw) / TILE
            for (k in 0 until NP - 1) {
                val s0 = ps[k]; val s1 = ps[k + 1]; val v0 = pu[k]; val v1 = pu[k + 1]
                gl.v(x0 + px[k] * w0, y0 + py[k], z0, u0, v0, wc.r * s0, wc.g * s0, wc.b * s0, a)
                gl.v(x0 + px[k + 1] * w0, y0 + py[k + 1], z0, u0, v1, wc.r * s1, wc.g * s1, wc.b * s1, a)
                gl.v(x1 + px[k + 1] * w1, y1 + py[k + 1], z1, u1, v1, wc.r * s1, wc.g * s1, wc.b * s1, a)
                gl.v(x0 + px[k] * w0, y0 + py[k], z0, u0, v0, wc.r * s0, wc.g * s0, wc.b * s0, a)
                gl.v(x1 + px[k + 1] * w1, y1 + py[k + 1], z1, u1, v1, wc.r * s1, wc.g * s1, wc.b * s1, a)
                gl.v(x1 + px[k] * w1, y1 + py[k], z1, u1, v0, wc.r * s0, wc.g * s0, wc.b * s0, a)
            }
            zw = ze
        }
        if (glass) gl.depthWrite(false)
        gl.flush(tWall)
        if (glass) gl.depthWrite(true)
        // trottoirs et lignes lumineuses (couleur > 1 : elles brillent malgré la pénombre), arceaux
        gl.begin()
        zw = from
        while (zw < to - 0.01f) {
            val ze = segEnd(zw, to); val z0 = zw - s; val z1 = ze - s
            val x0 = g.xCenter(z0); val x1 = g.xCenter(z1); val y0 = g.groundY(zw); val y1 = g.groundY(ze); val w0 = halfAt(zw); val w1 = halfAt(ze)
            val h0 = w0 - SIDE; val h1 = w1 - SIDE
            for (sd in SIDES) {
                strip(x0 + sd * h0, y0 + 0.22f, z0, x0 + sd * w0, y0 + 0.22f, x1 + sd * h1, y1 + 0.22f, z1, x1 + sd * w1, y1 + 0.22f, b.trim, 0.62f, al)
                strip(x0 + sd * h0, y0, z0, x0 + sd * h0, y0 + 0.22f, x1 + sd * h1, y1, z1, x1 + sd * h1, y1 + 0.22f, b.trim, 0.42f, al)
                strip(x0 + sd * (w0 - 0.08f), y0 + 1.05f, z0, x0 + sd * (w0 - 0.08f), y0 + 1.38f, x1 + sd * (w1 - 0.08f), y1 + 1.05f, z1, x1 + sd * (w1 - 0.08f), y1 + 1.38f, b.lamp, 1.7f, al)
            }
            zw = ze
        }
        var zr = firstLamp(from); val last = min(to, s + (if (lite) 120f else 230f))
        while (zr < last) {
            val z = zr - s
            if (z > 0.8f) {
                val xc = g.xCenter(z); val y = g.groundY(zr); val w = halfAt(zr)
                ring(xc, y, w, z - 0.45f, 0f, RIB, b.trim, 0.86f, al)
                if (z < (if (lite) 45f else 120f)) for (k in 0 until NP - 1) {         // dessous de l'arceau
                    val ax = xc + px[k] * w + nx[k] * RIB; val ay = y + py[k] + ny[k] * RIB; val bx = xc + px[k + 1] * w + nx[k + 1] * RIB; val by = y + py[k + 1] + ny[k + 1] * RIB
                    val l = 0.62f * ps[k]
                    strip(ax, ay, z - 0.45f, bx, by, ax, ay, z + 0.45f, bx, by, b.trim, l, al)
                }
            }
            zr += VRoad.LAMP
        }
        gl.flush(gl.whiteId)
    }
    private fun firstLamp(from: Float): Float { val h = VRoad.LAMP / 2f; return kotlin.math.ceil((from - h) / VRoad.LAMP) * VRoad.LAMP + h }
    private fun strip(x0: Float, y0: Float, z0: Float, x1: Float, y1: Float, x2: Float, y2: Float, z1: Float, x3: Float, y3: Float, c: C3, l: Float, al: Float) {
        val r = c.r * l; val gg = c.g * l; val bb = c.b * l
        gl.v(x0, y0, z0, 0f, 0f, r, gg, bb, al); gl.v(x1, y1, z0, 0f, 0f, r, gg, bb, al); gl.v(x3, y3, z1, 0f, 0f, r, gg, bb, al)
        gl.v(x0, y0, z0, 0f, 0f, r, gg, bb, al); gl.v(x3, y3, z1, 0f, 0f, r, gg, bb, al); gl.v(x2, y2, z1, 0f, 0f, r, gg, bb, al)
    }

    // ------------------------------------------------------------------ lumières (mélange additif, sous les sprites)
    fun glows() {
        gl.begin()
        if (tunA >= 0f) {
            val lc = b.lamp
            val al = fade(max(0f, tunA - s))
            val far = if (lite) 110f else 190f
            var zr = firstLamp(tunA); val last = min(tunB, s + far)
            while (zr < last) {
                val z = zr - s
                if (z > 1f) {
                    val xc = g.xCenter(z); val y = g.groundY(zr); val w = halfAt(zr); val k = al * ((far - z) / 60f).coerceIn(0f, 1f) * ((z - 1f) / 16f).coerceIn(0f, 1f)
                    for (i in 0..1) { val p = if (i == 0) LK else NP - 1 - LK
                        val x = xc + px[p] * w + nx[p] * 0.75f; val yy = y + py[p] + ny[p] * 0.75f
                        disc(x, yy, z - 0.6f, 2.1f, lc.r, lc.g, lc.b, 0.42f * k)
                        disc(x, yy, z - 0.7f, 0.62f, 1f, 0.97f, 0.90f, 0.95f * k) }
                    // flaque de lumière sur la route
                    if (z < (if (lite) 60f else 130f)) pool(zr, w * 0.95f, 7.5f, lc, 0.20f * al * (((if (lite) 60f else 130f) - z) / 40f).coerceAtMost(1f))
                }
                zr += VRoad.LAMP
            }
            // la sortie, au bout : le jour déborde, de plus en plus fort en approchant
            val ze = tunB - s
            if (ze > 2f && ze < 260f && s + VroumGame.PLAYER_Z > tunA - 60f) {
                val k = (1f - ze / 260f); val z = max(1.6f, ze - 9f)
                val fz = min(1f, ze / 14f); val a = (0.20f + 0.40f * k * k) * fz * (1f - 0.65f * dazzle()) * (0.4f + 0.6f * glare())
                val r = 0.35f + 0.65f * day.sky[9]; val gg = 0.35f + 0.65f * day.sky[10]; val bb = 0.35f + 0.65f * day.sky[11]
                // (le halo s'arrête au sol et aux murs : aucune arête là où il les toucherait)
                val x = g.xCenter(z); val y = g.groundY(s + z); val w = halfAt(s + z)
                gl.quad(z, x - w, y, x + w, y, x + w, y + 11f, x - w, y + 11f, 0f, 1f, 1f, 0f, r, gg, bb, a)
            }
        }
        bridgeGlows()
        gl.additive(true); gl.flush(gl.discId); gl.additive(false)
    }
    /** Flaque de lumière posée sur la route, qui en épouse la pente. */
    private fun pool(zw: Float, w: Float, len: Float, c: C3, a: Float) {
        for (i in 0 until 6) {
            val f0 = i / 6f; val f1 = (i + 1) / 6f; val za = zw - len + 2f * len * f0; val zb = zw - len + 2f * len * f1
            val xa = g.xCenter(za - s); val xb = g.xCenter(zb - s); val ya = g.groundY(za) + 0.06f; val yb = g.groundY(zb) + 0.06f
            gl.v(xa - w, ya, za - s, 0f, f0, c.r, c.g, c.b, a); gl.v(xa + w, ya, za - s, 1f, f0, c.r, c.g, c.b, a); gl.v(xb + w, yb, zb - s, 1f, f1, c.r, c.g, c.b, a)
            gl.v(xa - w, ya, za - s, 0f, f0, c.r, c.g, c.b, a); gl.v(xb + w, yb, zb - s, 1f, f1, c.r, c.g, c.b, a); gl.v(xb - w, yb, zb - s, 0f, f1, c.r, c.g, c.b, a)
        }
    }
    private fun disc(x: Float, y: Float, z: Float, r: Float, cr: Float, cg: Float, cb: Float, a: Float) =
        gl.quad(z, x - r, y - r, x + r, y - r, x + r, y + r, x - r, y + r, 0f, 1f, 1f, 0f, cr, cg, cb, a)

    /** Éblouissement à la sortie d'un tunnel : 0..1, du nez du bolide au portail jusqu'à 55 m plus loin. */
    fun dazzle(): Float {
        if (glass) return 0f
        val p = s + VroumGame.PLAYER_Z; val c = road.course(p)
        for (f in road.feats) if (f.kind == VKind.TUNNEL) { val d = c - f.b
            if (d > -14f && d < 55f) { val k = if (d < 0f) VDayNow.smooth((d + 14f) / 14f) else 1f - d / 55f; return k * k * glare() } }
        return 0f
    }
    /** Un paysage déjà clair (neige, sable en plein jour) éblouit moins : la route doit rester lisible. */
    private fun glare(): Float = (1.25f - 0.95f * (day.sky[9] + day.sky[10] + day.sky[11]) / 3f).coerceIn(0.35f, 1f)

    // ------------------------------------------------------------------ pont
    private fun inView(f: VFeat, n: Int): Boolean {
        val b0 = road.base(s) + n * VRoad.LOOP
        briA = f.a + b0; briB = f.b + b0
        return briA < s + FAR && briB > s - 6f
    }
    /** Niveau de ce qui coule sous le pont en vue. */
    private fun level(): Float = g.groundY((briA + briB) / 2f) - VRoad.BRIDGE_H - b.depth * 0.80f

    /** Le vide (rivière, lave, nuages…) puis, sous la lumière du jour, tablier et structure. */
    fun bridges(under: Boolean) {
        for (n in 0..(if (g.endless) 1 else 0)) for (f in road.feats) if (f.kind == VKind.BRIDGE && inView(f, n)) { if (under) voidPlane() else span() }
    }
    private fun voidPlane() {
        val y = level(); val c = b.voidC
        // (deux courants : la nappe avance et ondule ; les berges la recouvrent, le tablier aussi)
        val t = g.elapsed; val ground = b.void == VMat.GROUND
        val du = if (ground) 0f else (t * 0.035f) % 1f; val dv = if (ground) 0f else 0.05f * sin(t * 0.7f)
        gl.begin()
        var zw = max(briA, floor((s - 5f) / 10f) * 10f); val to = min(briB, s + FAR)
        while (zw < to - 0.01f) {
            val ze = min(zw + 10f, to); val z0 = zw - s; val z1 = ze - s
            val v0 = (zw % 160f) / 16f + dv; val v1 = v0 + (ze - zw) / 16f
            // plus clair près des rives
            val l0 = 1f + 0.22f * (1f - (min(zw - briA, briB - zw) / 34f).coerceIn(0f, 1f)); val l1 = 1f + 0.22f * (1f - (min(ze - briA, briB - ze) / 34f).coerceIn(0f, 1f))
            for (i in -5 until 5) {
                val xa = i * 32f; val xb = xa + 32f; val u0 = du; val u1 = du + 2f
                gl.v(xa, y, z0, u0, v0, c.r * l0, c.g * l0, c.b * l0, 1f); gl.v(xb, y, z0, u1, v0, c.r * l0, c.g * l0, c.b * l0, 1f); gl.v(xb, y, z1, u1, v1, c.r * l1, c.g * l1, c.b * l1, 1f)
                gl.v(xa, y, z0, u0, v0, c.r * l0, c.g * l0, c.b * l0, 1f); gl.v(xb, y, z1, u1, v1, c.r * l1, c.g * l1, c.b * l1, 1f); gl.v(xa, y, z1, u0, v1, c.r * l1, c.g * l1, c.b * l1, 1f)
            }
            zw = ze
        }
        gl.flush(tVoid)
    }

    /** Berges : elles remplacent les bas-côtés du terrain entre [zw0] et [zw1] ; appelé par le terrain, segment par segment. */
    fun bank(zw0: Float, zw1: Float, x0: Float, x1: Float, half0: Float, half1: Float, y0: Float, y1: Float, k0: Float, k1: Float, r: Float, gg: Float, bb: Float) {
        val z0 = zw0 - s; val z1 = zw1 - s
        val d0 = b.depth * k0; val d1 = b.depth * k1
        // en descendant, la terre s'assombrit et prend le reflet de ce qui coule en bas
        val l0 = 1f - 0.22f * k0; val l1 = 1f - 0.22f * k1; val m0 = 0.45f * k0; val m1 = 0.45f * k1; val w = b.voidC
        val r0 = (r + (w.r * 0.70f - r) * m0) * l0; val g0 = (gg + (w.g * 0.70f - gg) * m0) * l0; val b0 = (bb + (w.b * 0.70f - bb) * m0) * l0
        val r1 = (r + (w.r * 0.70f - r) * m1) * l1; val g1 = (gg + (w.g * 0.70f - gg) * m1) * l1; val b1 = (bb + (w.b * 0.70f - bb) * m1) * l1
        for (sd in SIDES) {
            val a0 = x0 + sd * half0; val a1 = x1 + sd * half1; val o0 = x0 + sd * 150f; val o1 = x1 + sd * 150f
            val u = 150f / 12f; val v0 = (zw0 % 60f) / 12f; val v1 = v0 + (zw1 - zw0) / 12f
            gl.v(a0, y0 - d0, z0, 0f, v0, r0, g0, b0, 1f); gl.v(o0, y0 + 2f - d0, z0, u, v0, r0, g0, b0, 1f); gl.v(o1, y1 + 2f - d1, z1, u, v1, r1, g1, b1, 1f)
            gl.v(a0, y0 - d0, z0, 0f, v0, r0, g0, b0, 1f); gl.v(o1, y1 + 2f - d1, z1, u, v1, r1, g1, b1, 1f); gl.v(a1, y1 - d1, z1, 0f, v1, r1, g1, b1, 1f)
        }
    }
    val bankTex: Int get() = tBank

    private fun box(x0: Float, x1: Float, y0: Float, y1: Float, z0: Float, z1: Float, c: C3, l: Float, al: Float, tu: Float = 3f, tv: Float = 3f) {
        // trois faces suffisent : devant, le flanc tourné vers la route, et le dessus ou le dessous
        val uw = (x1 - x0) / tu; val vh = (y1 - y0) / tv; val ud = (z1 - z0) / tu
        gl.quad(z0, x0, y0, x1, y0, x1, y1, x0, y1, 0f, 0f, uw, vh, c.r * l, c.g * l, c.b * l, al)
        val sx = if (abs(x0) < abs(x1)) x0 else x1; val m = l * 0.72f
        gl.v(sx, y0, z0, 0f, 0f, c.r * m, c.g * m, c.b * m, al); gl.v(sx, y0, z1, ud, 0f, c.r * m, c.g * m, c.b * m, al); gl.v(sx, y1, z1, ud, vh, c.r * m, c.g * m, c.b * m, al)
        gl.v(sx, y0, z0, 0f, 0f, c.r * m, c.g * m, c.b * m, al); gl.v(sx, y1, z1, ud, vh, c.r * m, c.g * m, c.b * m, al); gl.v(sx, y1, z0, 0f, vh, c.r * m, c.g * m, c.b * m, al)
        val up = y1 < 7f; val yy = if (up) y1 else y0; val t = l * (if (up) 1.16f else 0.58f)
        gl.v(x0, yy, z0, 0f, 0f, c.r * t, c.g * t, c.b * t, al); gl.v(x1, yy, z0, uw, 0f, c.r * t, c.g * t, c.b * t, al); gl.v(x1, yy, z1, uw, ud, c.r * t, c.g * t, c.b * t, al)
        gl.v(x0, yy, z0, 0f, 0f, c.r * t, c.g * t, c.b * t, al); gl.v(x1, yy, z1, uw, ud, c.r * t, c.g * t, c.b * t, al); gl.v(x0, yy, z1, 0f, ud, c.r * t, c.g * t, c.b * t, al)
    }

    private fun span() {
        val c = b.spanC; val stone = b.span == VSpan.STONE
        gl.begin()
        // ---- tablier : trottoir, parapet plein (pierre) ou garde-corps à deux lisses
        var zw = max(briA, floor((s - 5f) / SEG) * SEG); val to = min(briB, s + FAR)
        while (zw < to - 0.01f) {
            val ze = segEnd(zw, to); val z0 = zw - s; val z1 = ze - s
            val x0 = g.xCenter(z0); val x1 = g.xCenter(z1); val y0 = g.groundY(zw); val y1 = g.groundY(ze); val h0 = g.roadHalfAt(zw); val h1 = g.roadHalfAt(ze)
            for (sd in SIDES) {
                strip(x0 + sd * h0, y0 + 0.16f, z0, x0 + sd * (h0 + WALK), y0 + 0.16f, x1 + sd * h1, y1 + 0.16f, z1, x1 + sd * (h1 + WALK), y1 + 0.16f, c, 0.80f, 1f)
                if (stone) {
                    strip(x0 + sd * (h0 + WALK - 0.45f), y0, z0, x0 + sd * (h0 + WALK - 0.45f), y0 + 1.0f, x1 + sd * (h1 + WALK - 0.45f), y1, z1, x1 + sd * (h1 + WALK - 0.45f), y1 + 1.0f, c, 0.72f, 1f)
                    strip(x0 + sd * (h0 + WALK - 0.55f), y0 + 1.0f, z0, x0 + sd * (h0 + WALK + 0.15f), y0 + 1.0f, x1 + sd * (h1 + WALK - 0.55f), y1 + 1.0f, z1, x1 + sd * (h1 + WALK + 0.15f), y1 + 1.0f, c, 1.12f, 1f)
                } else {
                    strip(x0 + sd * (h0 + WALK - 0.16f), y0 + 1.15f, z0, x0 + sd * (h0 + WALK + 0.16f), y0 + 1.15f, x1 + sd * (h1 + WALK - 0.16f), y1 + 1.15f, z1, x1 + sd * (h1 + WALK + 0.16f), y1 + 1.15f, c, 1.14f, 1f)
                    strip(x0 + sd * (h0 + WALK), y0 + 0.95f, z0, x0 + sd * (h0 + WALK), y0 + 1.15f, x1 + sd * (h1 + WALK), y1 + 0.95f, z1, x1 + sd * (h1 + WALK), y1 + 1.15f, c, 0.80f, 1f)
                    strip(x0 + sd * (h0 + WALK), y0 + 0.50f, z0, x0 + sd * (h0 + WALK), y0 + 0.62f, x1 + sd * (h1 + WALK), y1 + 0.50f, z1, x1 + sd * (h1 + WALK), y1 + 0.62f, c, 0.80f, 1f)
                    if (z0 > 1f && z0 < 150f) { val px = x0 + sd * (h0 + WALK); gl.quad(z0, px - 0.11f, y0, px + 0.11f, y0, px + 0.11f, y0 + 1.1f, px - 0.11f, y0 + 1.1f, 0f, 0f, 0.1f, 0.4f, c.r * 0.92f, c.g * 0.92f, c.b * 0.92f, 1f) }
                }
            }
            zw = ze
        }
        // ---- bornes d'entrée et de sortie
        for (e in 0..1) { val zz = if (e == 0) briA + 2f else briB - 2f; pillar(zz, 1.5f, 2.6f, c) }
        when (b.span) {
            VSpan.CABLE -> cable(c)
            VSpan.TRUSS -> truss(c)
            VSpan.STONE -> { var zz = briA + 20f; while (zz < briB - 10f) { lantern(zz, c); zz += 20f } }
        }
        gl.flush(tSpan)
    }
    /** Deux piles carrées de part et d'autre de la route. */
    private fun pillar(zz: Float, w: Float, h: Float, c: C3) {
        val z = zz - s; if (z < 1.2f || z > FAR) return
        val x = g.xCenter(z); val y = g.groundY(zz); val o = g.roadHalfAt(zz) + WALK + 0.2f; val al = fade(z)
        for (sd in SIDES) box(min(x + sd * o, x + sd * (o + w)), max(x + sd * o, x + sd * (o + w)), y - 0.6f, y + h, z, z + w, c, 1f, al)
    }
    private fun lantern(zz: Float, c: C3) {
        val z = zz - s; if (z < 1.2f || z > 260f) return
        val x = g.xCenter(z); val y = g.groundY(zz); val o = g.roadHalfAt(zz) + WALK - 0.15f; val al = fade(z)
        for (sd in SIDES) { val cx = x + sd * o
            box(cx - 0.42f, cx + 0.42f, y + 0.9f, y + 1.5f, z, z + 0.8f, c, 1.05f, al)
            box(cx - 0.12f, cx + 0.12f, y + 1.5f, y + 4.0f, z + 0.3f, z + 0.5f, POLE, 1f, al)
            box(cx - 0.36f, cx + 0.36f, y + 4.0f, y + 4.9f, z + 0.1f, z + 0.7f, b.lamp, 1.25f, al)
            box(cx - 0.48f, cx + 0.48f, y + 4.9f, y + 5.1f, z, z + 0.8f, POLE, 1f, al) }
    }
    private fun towerA() = briA + (briB - briA) * 0.24f
    private fun towerB() = briB - (briB - briA) * 0.24f
    /** Hauteur du câble porteur au-dessus de la route. */
    private fun sag(zw: Float): Float {
        val ta = towerA(); val tb = towerB()
        return when {
            zw < ta -> { val u = (zw - briA) / (ta - briA); 1.2f + (TOWER_H - 1.2f) * u * u }
            zw > tb -> { val u = (briB - zw) / (briB - tb); 1.2f + (TOWER_H - 1.2f) * u * u }
            else -> { val u = (zw - (ta + tb) / 2f) / ((tb - ta) / 2f); 3.4f + (TOWER_H - 3.4f) * u * u }
        }
    }
    private fun cable(c: C3) {
        var zw = max(briA, floor((s - 5f) / SEG) * SEG); val to = min(briB, s + 280f)
        while (zw < to - 0.01f) {
            val ze = min(zw + SEG, to); val z0 = zw - s; val z1 = ze - s
            val x0 = g.xCenter(z0); val x1 = g.xCenter(z1); val o0 = g.roadHalfAt(zw) + WALK + 0.65f; val o1 = g.roadHalfAt(ze) + WALK + 0.65f
            val y0 = g.groundY(zw) + sag(zw); val y1 = g.groundY(ze) + sag(ze); val al = fade(z1)
            for (sd in SIDES) {
                strip(x0 + sd * o0, y0 - 0.17f, z0, x0 + sd * o0, y0 + 0.17f, x1 + sd * o1, y1 - 0.17f, z1, x1 + sd * o1, y1 + 0.17f, c, 0.92f, al)
                strip(x0 + sd * o0 - 0.17f, y0, z0, x0 + sd * o0 + 0.17f, y0, x1 + sd * o1 - 0.17f, y1, z1, x1 + sd * o1 + 0.17f, y1, c, 1.08f, al)
                // suspentes
                if (z0 > 1f && z0 < 170f) { val hx = x0 + sd * o0; val gy = g.groundY(zw) + 0.4f; val a = al * ((170f - z0) / 40f).coerceAtMost(1f)
                    gl.quad(z0, hx - 0.055f, gy, hx + 0.055f, gy, hx + 0.055f, y0, hx - 0.055f, y0, 0f, 0f, 0.1f, 1f, c.r * 0.85f, c.g * 0.85f, c.b * 0.85f, a) }
            }
            zw = ze
        }
        for (i in 1 downTo 0) {
            val zz = if (i == 0) towerA() else towerB(); val z = zz - s
            if (z < 1.2f || z > FAR) continue
            val x = g.xCenter(z); val y = g.groundY(zz); val o = g.roadHalfAt(zz) + WALK + 0.15f; val al = fade(z)
            for (sd in SIDES) {
                box(min(x + sd * o, x + sd * (o + 1.3f)), max(x + sd * o, x + sd * (o + 1.3f)), y - 1f, y + TOWER_H + 0.6f, z, z + 1.6f, c, 1f, al)
                box(min(x + sd * (o - 0.2f), x + sd * (o + 1.5f)), max(x + sd * (o - 0.2f), x + sd * (o + 1.5f)), y + TOWER_H + 0.6f, y + TOWER_H + 1.3f, z - 0.2f, z + 1.8f, c, 1.14f, al)
            }
            box(x - o - 0.2f, x + o + 0.2f, y + 12.6f, y + 13.6f, z + 0.2f, z + 1.4f, c, 0.94f, al)
            box(x - o - 0.2f, x + o + 0.2f, y + TOWER_H - 1.1f, y + TOWER_H, z + 0.2f, z + 1.4f, c, 0.98f, al)
        }
    }
    private fun truss(c: C3) {
        val n = max(2, ((briB - briA) / 24f).toInt()); val step = (briB - briA) / n
        for (i in n - 1 downTo 0) {
            val za = briA + i * step + (if (i == 0) 3f else 0f)
            val z = za - s
            if (z > 1.2f && z < FAR) {
                val x = g.xCenter(z); val y = g.groundY(za); val o = g.roadHalfAt(za) + WALK + 0.1f; val al = fade(z)
                for (sd in SIDES) box(min(x + sd * o, x + sd * (o + 0.7f)), max(x + sd * o, x + sd * (o + 0.7f)), y - 0.4f, y + TRUSS_H, z, z + 0.7f, c, 1f, al)
                box(x - o - 0.7f, x + o + 0.7f, y + TRUSS_H, y + TRUSS_H + 0.8f, z - 0.1f, z + 0.8f, c, 1.1f, al)
                // jambes de force dans les angles
                for (sd in SIDES) { val ix = x + sd * o; gl.quad(z + 0.1f, ix, y + TRUSS_H - 3.0f, ix, y + TRUSS_H - 2.3f, ix - sd * 2.3f, y + TRUSS_H, ix - sd * 3.0f, y + TRUSS_H, 0f, 0f, 1f, 0.3f, c.r * 0.84f, c.g * 0.84f, c.b * 0.84f, al) }
            }
            // poutre haute et croisillons le long des côtés
            val zb = briA + (i + 1) * step; if (zb - s < 0f || z > 240f) continue
            val z0 = max(z, 0.5f); val z1 = zb - s; if (z1 <= z0) continue
            val k0 = (z0 - z) / (z1 - z)
            val x0 = g.xCenter(z0); val x1 = g.xCenter(z1); val o0 = g.roadHalfAt(s + z0) + WALK + 0.4f; val o1 = g.roadHalfAt(zb) + WALK + 0.4f; val y0 = g.groundY(s + z0); val y1 = g.groundY(zb); val al = fade(z1)
            val hi = TRUSS_H; val lo = 1.2f
            for (sd in SIDES) {
                strip(x0 + sd * o0, y0 + hi, z0, x0 + sd * o0, y0 + hi + 0.55f, x1 + sd * o1, y1 + hi, z1, x1 + sd * o1, y1 + hi + 0.55f, c, 0.86f, al)
                val a0 = lo + (hi - lo) * k0; val b0 = hi - (hi - lo) * k0
                strip(x0 + sd * o0, y0 + a0 - 0.2f, z0, x0 + sd * o0, y0 + a0 + 0.2f, x1 + sd * o1, y1 + hi - 0.2f, z1, x1 + sd * o1, y1 + hi + 0.2f, c, 0.78f, al)
                strip(x0 + sd * o0, y0 + b0 - 0.2f, z0, x0 + sd * o0, y0 + b0 + 0.2f, x1 + sd * o1, y1 + lo - 0.2f, z1, x1 + sd * o1, y1 + lo + 0.2f, c, 0.70f, al)
            }
        }
    }
    /** Reflets qui scintillent sur l'eau, lanternes et guirlandes des câbles quand le soir tombe. */
    private fun bridgeGlows() {
        for (n in 0..(if (g.endless) 1 else 0)) for (f in road.feats) if (f.kind == VKind.BRIDGE && inView(f, n)) {
            val y = level() + 0.15f; val wet = b.void == VMat.WATER
            if (wet || b.glow) for (i in 0 until 26) {
                val h1 = ((i * 7919 + 131) % 997) / 997f; val h2 = ((i * 5023 + 77) % 991) / 991f; val h3 = ((i * 3571 + 19) % 983) / 983f
                val zw = briA + 18f + (briB - briA - 36f) * h1; val z = zw - s
                if (z < 3f || z > 240f) continue
                val tw = sin(g.elapsed * (1.2f + 1.6f * h3) + h2 * 20f); if (tw <= 0f) continue
                val x = g.xCenter(z) + (if (i % 2 == 0) -1f else 1f) * (9f + 46f * h2); val w = 1.2f + 2.2f * h3
                val cr = if (b.glow) b.lamp.r else day.sky[9]; val cg = if (b.glow) b.lamp.g else day.sky[10]; val cb = if (b.glow) b.lamp.b else day.sky[11]
                gl.quadFlat(x - w, x + w, y, z - 0.5f, z + 0.5f, cr, cg, cb, 0.75f * tw * ((240f - z) / 60f).coerceAtMost(1f))
            }
            val lc = b.lamp
            if (b.span == VSpan.STONE) { var zz = briA + 20f; while (zz < briB - 10f) { val z = zz - s
                if (z > 1.5f && z < 200f) { val o = g.roadHalfAt(zz) + WALK - 0.15f; val a = 0.18f + 0.40f * day.dark
                    for (sd in SIDES) disc(g.xCenter(z) + sd * o, g.groundY(zz) + 4.45f, z - 0.1f, 1.5f, lc.r, lc.g, lc.b, a * ((200f - z) / 50f).coerceAtMost(1f)) }
                zz += 20f } }
            else if (b.span == VSpan.CABLE && day.dark > 0.05f) { var zz = briA + 10f; while (zz < briB - 5f) { val z = zz - s
                if (z > 1.5f && z < 200f) { val o = g.roadHalfAt(zz) + WALK + 0.65f
                    for (sd in SIDES) { val x = g.xCenter(z) + sd * o; val yy = g.groundY(zz) + sag(zz); val a = day.dark * ((200f - z) / 50f).coerceAtMost(1f)
                        disc(x, yy, z - 0.1f, 0.75f, lc.r, lc.g, lc.b, 0.55f * a); disc(x, yy, z - 0.2f, 0.24f, 1f, 0.97f, 0.9f, 0.9f * a) } }
                zz += 10f } }
        }
    }

    companion object {
        private const val NP = 13
        private const val LK = 4                // point de la voûte où pendent les lampes (et son symétrique)
        private const val SPRING = 4.8f         // naissance de la voûte (m)
        const val TOP = 11.8f                   // clé de voûte : au-dessus de la caméra, même en portrait
        private const val SIDE = 1.7f           // trottoir
        private const val RIB = 0.55f
        private const val RIM = 1.5f
        private const val TILE = 8f
        private const val SEG = 5f
        private const val FAR = 320f
        private const val SIDE_COLS = 9
        private const val ROWS = 5
        private const val SPREAD = 84f
        private const val CREST_Y = 20f
        private const val HILL_D = 20f
        const val WALK = 1.1f
        private const val TOWER_H = 17f
        private const val TRUSS_H = 12.2f
        private val SIDES = floatArrayOf(-1f, 1f)
        private val POLE = C3(0.20f, 0.19f, 0.26f)
    }
}

/** Les matières, peintes pixel par pixel dans un carré de [N] qui se répète sans couture. */
internal object VMatPaint {
    const val N = 128
    private fun h(x: Int, y: Int, s: Int): Float { var v = x * 374761393 + y * 668265263 + s * 1274126177; v = (v xor (v ushr 13)) * 1274126177; return ((v xor (v ushr 16)) and 0xFFFFFF) / 16777216f }
    /** bruit lissé, périodique de [p] cellules */
    private fun noise(x: Float, y: Float, p: Int, s: Int): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt(); var fx = x - xi; var fy = y - yi
        fx = fx * fx * (3f - 2f * fx); fy = fy * fy * (3f - 2f * fy)
        val x0 = Math.floorMod(xi, p); val x1 = Math.floorMod(xi + 1, p); val y0 = Math.floorMod(yi, p); val y1 = Math.floorMod(yi + 1, p)
        val a = h(x0, y0, s); val b = h(x1, y0, s); val c = h(x0, y1, s); val d = h(x1, y1, s)
        return (a + (b - a) * fx) * (1f - fy) + (c + (d - c) * fx) * fy
    }
    private fun fbm(u: Float, v: Float, p: Int, s: Int): Float = 0.5f * noise(u * p, v * p, p, s) + 0.3f * noise(u * p * 2, v * p * 2, p * 2, s + 1) + 0.2f * noise(u * p * 4, v * p * 4, p * 4, s + 2)
    /** fines veines claires : 1 sur la veine, 0 ailleurs */
    private fun vein(u: Float, v: Float, p: Int, s: Int, w: Float): Float = (1f - abs(fbm(u, v, p, s) - 0.5f) / w).coerceIn(0f, 1f)
    private fun rgb(r: Float, g: Float, b: Float): Int = (255 shl 24) or ((r.coerceIn(0f, 1f) * 255f).toInt() shl 16) or ((g.coerceIn(0f, 1f) * 255f).toInt() shl 8) or (b.coerceIn(0f, 1f) * 255f).toInt()
    private fun grey(v: Float) = rgb(v, v, v)

    fun paint(m: VMat): IntArray {
        val out = IntArray(N * N)
        for (y in 0 until N) for (x in 0 until N) {
            val u = x / N.toFloat(); val v = y / N.toFloat()
            out[y * N + x] = when (m) {
                VMat.ROCK -> { val n = fbm(u, v, 4, 3); val c = vein(u, v, 3, 17, 0.045f); val l = fbm(u, v, 8, 41); grey((0.58f + 0.62f * (n - 0.2f) + 0.16f * (l - 0.5f)) * (1f - 0.30f * c)) }
                VMat.GROUND -> { val n = fbm(u, v, 5, 7); val f = h(x / 2, y / 2, 5); grey(0.76f + 0.34f * (n - 0.35f) + 0.10f * (f - 0.5f)) }
                VMat.BRICK -> {
                    val row = (v * 8f).toInt(); val bu = u * 4f + (if (row % 2 == 0) 0f else 0.5f); val col = Math.floorMod(floor(bu).toInt(), 4)
                    val fx = bu - floor(bu); val fy = v * 8f - row; val ex = min(fx, 1f - fx) * 2f; val ey = min(fy, 1f - fy)
                    val joint = min(ex / 0.10f, ey / 0.10f).coerceIn(0f, 1f); val tone = 0.80f + 0.20f * h(col, row, 9)
                    grey((0.46f + (tone - 0.46f) * joint) * (0.90f + 0.20f * (fbm(u, v, 8, 23) - 0.3f)) * (if (fy > 0.8f) 0.94f else 1f)) }
                VMat.PLANK -> {
                    val bu = v * 8f; val col = bu.toInt(); val f = bu - col; val joint = (min(f, 1f - f) / 0.06f).coerceIn(0f, 1f)
                    val grain = noise(u * 4, v * 64, 64, 31 + col); val knot = noise(u * 8, v * 8, 8, 77)
                    grey((0.80f + 0.14f * h(col, 3, 5) + 0.12f * (grain - 0.5f) - 0.10f * (knot * knot)) * (0.55f + 0.45f * joint)) }
                VMat.PANEL -> {
                    val cu = u * 4f; val cv = v * 4f; val fx = cu - floor(cu); val fy = cv - floor(cv); val e = min(min(fx, 1f - fx), min(fy, 1f - fy))
                    val seam = (e / 0.035f).coerceIn(0f, 1f); val dx = min(fx, 1f - fx) - 0.12f; val dy = min(fy, 1f - fy) - 0.12f
                    val rivet = if (dx * dx + dy * dy < 0.0011f) 0.14f else 0f
                    grey((0.84f + 0.08f * h(cu.toInt(), cv.toInt(), 13) + 0.05f * (1f - fy) + rivet + 0.06f * (fbm(u, v, 8, 3) - 0.4f)) * (0.62f + 0.38f * seam)) }
                VMat.ICE -> { val n = fbm(u, v, 3, 11); val c = vein(u, v, 3, 29, 0.03f); val d = vein(u, v, 5, 57, 0.02f); val l = 0.70f + 0.36f * (n - 0.3f) + 0.26f * c + 0.14f * d; rgb(l * 0.96f, l, l * 1.05f) }
                VMat.CANDY -> { val k = 0.5f + 0.5f * sin((u + v) * 2f * PI.toFloat() * 4f); val t = VDayNow.smooth((k - 0.5f) * 5f + 0.5f); val n = 0.96f + 0.08f * (fbm(u, v, 6, 5) - 0.4f)
                    rgb((1f) * n, (0.55f + 0.42f * t) * n, (0.70f + 0.27f * t) * n) }
                VMat.CLOUD -> { val n = VDayNow.smooth((fbm(u, v, 3, 19) - 0.25f) / 0.5f); val l = 0.80f + 0.22f * n; rgb(l * 0.98f, l, l * 1.03f) }
                VMat.NEON -> {
                    val cu = u * 4f; val cv = v * 4f; val ex = min(cu - floor(cu), 1f - (cu - floor(cu))); val ey = min(cv - floor(cv), 1f - (cv - floor(cv)))
                    val a = (1f - ex / 0.045f).coerceIn(0f, 1f); val b = (1f - ey / 0.045f).coerceIn(0f, 1f); val ga = (1f - ex / 0.25f).coerceIn(0f, 1f) * 0.18f; val gb = (1f - ey / 0.25f).coerceIn(0f, 1f) * 0.18f
                    val base = 0.20f + 0.05f * h(cu.toInt(), cv.toInt(), 3)
                    rgb(base * 0.9f + 0.95f * b + 0.9f * gb + 0.10f * a, base * 0.8f + 0.9f * a + ga + 0.25f * b, base * 1.7f + 0.95f * a + ga + 0.80f * b + gb) }
                VMat.GLASS -> { val c = vein(u, v, 3, 5, 0.09f); val l = 0.52f + 0.48f * c; rgb(l, l, l) }
                VMat.WATER -> { val c = vein(u, v, 3, 8, 0.085f); val d = vein(v, u, 5, 21, 0.05f); val n = fbm(u, v, 4, 2); val l = 0.74f + 0.16f * n + 0.26f * c * c + 0.12f * d; rgb(l, l, l) }
                VMat.LAVA -> { val c = vein(u, v, 3, 8, 0.15f); val n = fbm(u, v, 4, 6); val k = VDayNow.smooth(c * 1.25f); rgb(0.34f + 0.68f * k + 0.2f * n, 0.06f + 0.62f * k * k + 0.06f * n, 0.05f + 0.22f * k * k * k) }
                VMat.TOWER -> {
                    val cu = u * 6f; val cv = v * 5f; val fx = cu - floor(cu); val fy = cv - floor(cv); val win = fx in 0.24f..0.76f && fy in 0.26f..0.80f; val r = h(cu.toInt(), cv.toInt(), 7)
                    if (win) { if (r > 0.40f) rgb(1f, 0.90f, 0.62f) else rgb(0.44f, 0.52f, 0.70f) } else grey(0.82f + 0.08f * (fbm(u, v, 8, 3) - 0.4f)) }
                VMat.SLAB -> {          // une pierre taillée : arêtes adoucies, claire en haut à gauche, sombre en bas à droite
                    val e = min(min(u, 1f - u), min(v, 1f - v)); val joint = VDayNow.smooth((e / 0.035f).coerceIn(0f, 1f))
                    val lit = (1f - min(u, 1f - v) / 0.11f).coerceIn(0f, 1f) * 0.12f; val drk = (1f - min(1f - u, v) / 0.13f).coerceIn(0f, 1f) * 0.18f
                    val grain = 0.22f * (fbm(u, v, 5, 61) - 0.5f) + 0.07f * (h(x / 2, y / 2, 15) - 0.5f) + 0.09f * (noise((u + v) * 20f, (u - v) * 5f, 20, 47) - 0.5f) - 0.14f * vein(u, v, 3, 53, 0.03f)
                    grey((0.86f + 0.06f * (v - 0.5f) + lit - drk + grain) * (0.52f + 0.48f * joint)) }
                VMat.SPACE -> { val n = fbm(u, v, 2, 33); val st = h(x, y, 71); val t = if (st > 0.9945f) 0.75f else 0f; rgb(0.07f + 0.30f * n * n + t, 0.05f + 0.14f * n + t, 0.18f + 0.46f * n + t) }
            }
        }
        return out
    }
}
