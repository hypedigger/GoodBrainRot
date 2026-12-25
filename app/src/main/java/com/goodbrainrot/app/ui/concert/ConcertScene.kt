package com.goodbrainrot.app.ui.concert

import android.opengl.Matrix
import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.garden.sstep
import com.goodbrainrot.app.ui.rainbowNoteColor
import com.goodbrainrot.app.ui.toy.AnimalLook
import com.goodbrainrot.app.ui.toy.Ears
import com.goodbrainrot.app.ui.toy.Mark
import com.goodbrainrot.app.ui.toy.Pose
import com.goodbrainrot.app.ui.toy.ToyAnimal
import com.goodbrainrot.app.ui.toy.ToyScene
import com.goodbrainrot.app.ui.toy.brick
import com.goodbrainrot.app.ui.toy.drum
import com.goodbrainrot.app.ui.toy.mat
import com.goodbrainrot.app.ui.toy.paint
import com.goodbrainrot.app.ui.toy.pebble
import com.goodbrainrot.app.ui.toy.rgb
import com.goodbrainrot.app.ui.toy.smoothProfile
import com.goodbrainrot.app.ui.toy.turned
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
 * La scène du concert, en 3D : un lapin joue ce que l'enfant joue, un ours à la batterie, un renard à la guitare ou au
 * ukulélé, une grenouille à la contrebasse, un koala à la clarinette ou à l'accordéon, et le public devant. On voit
 * toujours l'instrument qu'on entend ([colour]), et leurs gestes suivent le son ([BandPulse]).
 */
internal class ConcertScene(private val whites: IntRange, private val xylophone: Boolean, private val colour: Colour) : ToyScene("Concert") {
    // ---- écrit par l'écran
    @Volatile var pulse: BandPulse? = null
    /** Prochaine note de l'enfant (-1 : aucune) : le lapin tend la main vers elle. */
    @Volatile var next = -1
    /** Le rideau s'ouvre. */
    @Volatile var open = false
    private val inbox = ConcurrentLinkedQueue<Int>()
    fun played(midi: Int) { inbox.add(midi) }
    fun missed() { inbox.add(-1) }

    // ---- les personnages
    private lateinit var bunny: ToyAnimal; private lateinit var bear: ToyAnimal; private lateinit var fox: ToyAnimal; private lateinit var frog: ToyAnimal; private lateinit var koala: ToyAnimal
    private lateinit var fans: List<ToyAnimal>
    private val pBunny = Pose(); private val pBear = Pose(); private val pFox = Pose(); private val pFrog = Pose(); private val pKoala = Pose()
    private val pFans = List(13) { Pose() }

    // ---- le décor
    private lateinit var floorM: SMesh; private lateinit var stageM: SMesh; private lateinit var groundM: SMesh; private lateinit var backM: SMesh; private lateinit var skirtM: SMesh; private lateinit var drapeM: SMesh
    private lateinit var trussM: SMesh; private lateinit var canM: SMesh; private lateinit var lensM: SMesh; private lateinit var coneM: SMesh; private lateinit var bulbM: SMesh; private lateinit var archM: SMesh
    private lateinit var kitM: SMesh; private lateinit var kickHeadM: SMesh; private lateinit var hatM: SMesh; private lateinit var crashM: SMesh; private lateinit var tipM: SMesh; private lateinit var clarinetM: SMesh; private lateinit var bellowsM: SMesh; private lateinit var boxM: SMesh; private lateinit var malletM: SMesh
    private lateinit var guitarM: SMesh; private lateinit var bassM: SMesh; private lateinit var speakerM: SMesh; private lateinit var wooferM: SMesh
    private lateinit var tableM: SMesh; private lateinit var keyMs: List<SMesh>; private lateinit var petalM: SMesh; private lateinit var stemM: SMesh

    /** Une touche ou une lame de l'instrument du lapin. */
    private class Key(val midi: Int, val x: Float, val y: Float, val z: Float, val black: Boolean, val mesh: Int) { var down = 0f; var glow = 0f }
    private lateinit var keys: List<Key>

    override val mirrorY get() = 0f

    init { load() }

    // ================================================================== maillages
    private val b = MB()
    private fun take(block: () -> Unit): SMesh { b.clear(); block(); return b.build() }
    private val gold = rgb(0xF2B84B); private val cream = rgb(0xFFF1D6); private val dark = rgb(0x2A2436); private val steel = rgb(0xB9BDCB)

    override fun build() {
        bunny = ToyAnimal(AnimalLook(0xFFF0DA, 0xFFFFFF, Ears.LONG, shirt = 0xFF6F91, bow = 0x4FB6E8))
        bear = ToyAnimal(AnimalLook(0xB9763F, 0xF3D9B0, Ears.ROUND, shirt = 0xFFC23D))
        fox = ToyAnimal(AnimalLook(0xF2793A, 0xFFF3E2, Ears.POINTY, Mark.MASK, shirt = 0x3FA796, tail = true, tailTip = 0xFFF3E2, inner = 0xFFD9C2))
        frog = ToyAnimal(AnimalLook(0x7CC65A, 0xE4F2B0, Ears.FROG, shirt = 0x8E6FE0))
        koala = ToyAnimal(AnimalLook(0xA7B6C8, 0xFFFFFF, Ears.ROUND, shirt = 0xF0824A, inner = 0xFFD3D8))
        fans = listOf(
            ToyAnimal(AnimalLook(0xB79CE6, 0xF6EEFF, Ears.SMALL, shirt = 0xF05D5E), 1), ToyAnimal(AnimalLook(0xF6C445, 0xFFF3D0, Ears.ROUND, shirt = 0x4C8BF5), 1),
            ToyAnimal(AnimalLook(0xF7F3EE, 0xFFFFFF, Ears.ROUND, Mark.PATCHES, shirt = 0x57B894), 1), ToyAnimal(AnimalLook(0xD98BB0, 0xFFE3EE, Ears.LONG, shirt = 0xFFD166), 1),
            ToyAnimal(AnimalLook(0x8A5A3B, 0xE9C9A0, Ears.ROUND, shirt = 0xFF8E5E), 1), ToyAnimal(AnimalLook(0xF29A4B, 0xFFF3E2, Ears.POINTY, shirt = 0x7A6FF0), 1)
        )
        stage(); lamps(); drums(); strings(); wind(); instrument(); flowers()
    }

    private fun stage() {
        // plancher (disque verni), tranche de la scène en bois clair cerclée d'or, sol de la salle
        floorM = take { b.mat(0.9f) { b.paint(rgb(0xB06A3C)); b.drum(0f, -0.02f, CZ, R, 0.02f, 0.004f, 72) } }
        stageM = take {
            b.mat(0.75f) { b.paint(gold); b.push(); b.translate(0f, 0f, CZ); b.turned(floatArrayOf(-0.10f, -0.09f, -0.05f, 0.0f, 0.012f), floatArrayOf(R, R + 0.07f, R + 0.10f, R + 0.06f, R - 0.005f), 96, 16); b.pop() }
            b.mat(0.5f) { b.paint(rgb(0xE05A6D)); b.push(); b.translate(0f, 0f, CZ)
                b.lathe(floatArrayOf(-0.85f, -0.09f), floatArrayOf(R + 0.02f, R + 0.02f), 192, disp = { u, _ -> 1f + 0.012f * abs(sin(u * 6.2831853f * 24f)) }, color = { u, v -> val k = 0.72f + 0.28f * abs(sin(u * 6.2831853f * 24f)); b.paint(rgb(0xE05A6D), k, 0.5f + 0.5f * v) })
                b.pop() }
            // estrade du fond, ovale : le batteur à droite, l'instrument à vent à gauche
            fun oval(y0: Float, r: Float, h: Float, e: Float) { b.push(); b.translate(0f, y0, DZ)
                b.lathe(floatArrayOf(0f, 0f, e * 0.3f, e, h - e, h - e * 0.3f, h, h), floatArrayOf(0f, r - e, r - e * 0.3f, r, r, r - e * 0.3f, r - e, 0f), 96, disp = { u, _ -> val a = u * 6.2831853f; val c = cos(a) / WIDE; 1f / sqrt(c * c + sin(a) * sin(a)) }); b.pop() }
            b.mat(0.8f) { b.paint(rgb(0x7A5BD0)); oval(0f, 1.12f, RISE - 0.02f, 0.05f); b.paint(gold); oval(RISE - 0.025f, 1.10f, 0.02f, 0.009f); b.paint(rgb(0x9C7BEA)); oval(RISE - 0.012f, 1.04f, 0.015f, 0.006f) }
        }
        groundM = take { b.mat(0.3f) { b.paint(rgb(0x3A2B52)); val s = 14f; b.vtx(-s, -0.85f, -s, 0f, 1f, 0f, 0f, 0f); b.vtx(s, -0.85f, -s, 0f, 1f, 0f, 0f, 0f); b.vtx(s, -0.85f, s, 0f, 1f, 0f, 0f, 0f); b.vtx(-s, -0.85f, s, 0f, 1f, 0f, 0f, 0f); b.tri(0, 1, 2); b.tri(0, 2, 3) } }
        // grand rideau du fond : velours bleu nuit, en arc, à plis réguliers
        fun drape(w: Float, y0: Float, y1: Float, folds: Float, depth: Float, arc: Float, c: FloatArray) {
            val cols = (folds * 10).toInt() + 1; val rows = 12
            val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2) { if (it % 2 == 0) 0.25f else 0f }; val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            for (i in 0 until rows) for (j in 0 until cols) {
                val v = i / (rows - 1f); val u = j / (cols - 1f); val k = (i * cols + j)
                val f = sin(u * folds * 6.2831853f + 0.5f * sin(v * 2.4f)); val a = (u - 0.5f) * 2f
                p[k * 3] = a * w * 0.5f; p[k * 3 + 1] = y0 + (y1 - y0) * v; p[k * 3 + 2] = f * depth * (1.25f - 0.6f * v) - arc * (1f - a * a) * 1f
                ref[k * 3 + 2] = 1f
                val sh = 0.62f + 0.38f * (f * 0.5f + 0.5f)
                cl[k * 4] = c[0] * sh; cl[k * 4 + 1] = c[1] * sh; cl[k * 4 + 2] = c[2] * sh; cl[k * 4 + 3] = 0.5f + 0.5f * (f * 0.5f + 0.5f)
            }
            b.grid(rows, cols, p, uv, ref, cl, false)
        }
        backM = take { b.push(); b.translate(0f, 0f, -2.1f); drape(15f, 0f, 5.6f, 30f, 0.10f, 1.35f, rgb(0x4B3FA8)); b.pop() }
        skirtM = take { b.push(); b.translate(0f, 0f, -2.1f); drape(15f, -0.9f, 0.02f, 30f, 0.10f, 1.35f, rgb(0x3A3088)); b.pop() }
        // rideau d'avant-scène : un pan, attache en x = 0, un mètre de large (mis à l'échelle en s'ouvrant)
        drapeM = take { b.push(); b.translate(0.5f, 0f, 0f); drape(1f, -0.88f, 5.4f, 9f, 0.075f, 0f, rgb(0xD93A55)); b.pop() }
        archM = take {
            b.mat(0.8f) {
                for ((k, c) in listOf(cream, rgb(0xFF7C9A), rgb(0x45BFD2)).withIndex()) {
                    val rr = ARCH - 0.235f * k; val n = 64; val seg = 16; val q = 0.112f
                    val p = FloatArray((n + 1) * (seg + 1) * 3); val ref = FloatArray(p.size); val uv = FloatArray((n + 1) * (seg + 1) * 2)
                    for (i in 0..n) for (j in 0..seg) { val a = PI.toFloat() * i / n; val e = 6.2831853f * j / seg; val o = (i * (seg + 1) + j) * 3
                        ref[o] = cos(a) * cos(e); ref[o + 1] = sin(a) * cos(e); ref[o + 2] = sin(e)
                        p[o] = cos(a) * rr + ref[o] * q; p[o + 1] = ARCHY + sin(a) * rr + ref[o + 1] * q; p[o + 2] = -0.03f * k + ref[o + 2] * q }
                    b.paint(c); b.grid(n + 1, seg + 1, p, uv, ref, null, true)
                    for (s in intArrayOf(-1, 1)) b.tube(s * rr, 0f, -0.03f * k, s * rr, ARCHY, -0.03f * k, q, q, 16)
                }
                b.paint(gold); for (s in intArrayOf(-1, 1)) { b.pebble(s * ARCH, 0.10f, 0f, 0.19f, 0.13f, 0.19f, 12, 18) }
            }
        }
        bulbM = take { b.mat(1f, 1f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.pebble(0f, 0f, 0f, 0.052f, 0.052f, 0.052f, 10, 14) } }
    }

    private fun lamps() {
        trussM = take {
            b.mat(0.8f) { b.paint(steel, 0.8f)
                for ((y, z) in listOf(0f to 0.09f, 0f to -0.09f, 0.18f to 0f)) b.tube(-7f, y, z, 7f, y, z, 0.028f, 0.028f, 10)
                b.paint(steel, 0.6f)
                for (q in -28 until 28) { val x = q * 0.25f; val s = if (q % 2 == 0) 1f else -1f; b.tube(x, 0f, 0.09f * s, x + 0.25f, 0f, -0.09f * s, 0.013f, 0.013f, 6); b.tube(x, 0f, 0.09f, x + 0.125f, 0.18f, 0f, 0.013f, 0.013f, 6); b.tube(x + 0.125f, 0.18f, 0f, x + 0.25f, 0f, 0.09f, 0.013f, 0.013f, 6) }
            }
        }
        // projecteur : bouche en y = 0, dos vers le haut
        canM = take { b.mat(0.75f) { b.paint(rgb(0x3B3550)); b.turned(floatArrayOf(0f, 0.01f, 0.14f, 0.26f, 0.32f, 0.34f), floatArrayOf(0.115f, 0.125f, 0.115f, 0.105f, 0.07f, 0f), 28, 24); b.paint(gold); b.drum(0f, -0.012f, 0f, 0.132f, 0.03f, 0.01f, 28) } }
        lensM = take { b.mat(1f, 1f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.pebble(0f, -0.004f, 0f, 0.108f, 0.03f, 0.108f, 8, 24) } }
        coneM = take { val n = 10; b.lathe(FloatArray(n + 1) { -it / n.toFloat() }, FloatArray(n + 1) { 0.028f + 0.972f * it / n }, 40) }
        // enceintes : coffre arrondi, deux membranes
        speakerM = take {
            b.mat(0.55f) { b.paint(dark); b.brick(0f, 0.72f, 0f, 0.36f, 0.72f, 0.28f, 0.07f) }
            b.mat(0.85f) { b.paint(gold)
                for ((y, r) in listOf(0.48f to 0.27f, 1.08f to 0.19f)) { b.push(); b.translate(0f, y, 0.275f); b.rotate(90f, 1f, 0f, 0f); b.turned(floatArrayOf(0f, 0.02f, 0.03f, 0.02f, 0f), floatArrayOf(r + 0.03f, r + 0.025f, r + 0.005f, r - 0.012f, r - 0.02f), 40, 14); b.pop() } }
        }
        wooferM = take { b.push(); b.rotate(90f, 1f, 0f, 0f); b.mat(0.5f) { b.paint(rgb(0x59506F)); b.lathe(floatArrayOf(0f, -0.10f, -0.13f), floatArrayOf(1f, 0.45f, 0.40f), 36) }; b.mat(0.85f) { b.paint(rgb(0xFF8FA8)); b.pebble(0f, -0.10f, 0f, 0.40f, 0.12f, 0.40f, 10, 24) }; b.pop() }
    }

    private fun drums() {
        fun shell(cx: Float, cy: Float, cz: Float, r: Float, h: Float, tx: Float, tz: Float, c: FloatArray) {
            b.push(); b.translate(cx, cy, cz); b.rotate(tx, 1f, 0f, 0f); b.rotate(tz, 0f, 0f, 1f)
            b.mat(0.9f) { b.paint(c); b.drum(0f, 0f, 0f, r, h, 0.01f, 40); b.paint(steel); for (y in floatArrayOf(-0.008f, h - 0.02f)) b.turned(floatArrayOf(y, y + 0.004f, y + 0.014f, y + 0.026f, y + 0.03f), floatArrayOf(r - 0.004f, r + 0.014f, r + 0.018f, r + 0.014f, r - 0.004f), 40, 12) }
            b.mat(0.45f) { b.paint(cream); b.drum(0f, h - 0.004f, 0f, r - 0.012f, 0.008f, 0.003f, 40) }
            b.pop()
        }
        fun stand(x: Float, y1: Float, z: Float) { b.mat(0.9f) { b.paint(steel); b.tube(x, 0f, z, x, y1, z, 0.014f, 0.012f, 8); for (k in 0..2) { val a = k * 2.094f + 0.5f; b.tube(x, 0.16f, z, x + cos(a) * 0.17f, 0.005f, z + sin(a) * 0.17f, 0.011f, 0.011f, 6) } } }
        val red = rgb(0xEF4F5F)
        kitM = take {
            // grosse caisse, couchée face au public
            b.push(); b.translate(0f, 0.42f, 0.10f); b.rotate(90f, 1f, 0f, 0f); b.mat(0.92f) { b.paint(red); b.drum(0f, -0.20f, 0f, 0.395f, 0.40f, 0.01f, 56)
                b.paint(gold); for (y in floatArrayOf(-0.215f, 0.17f)) b.turned(floatArrayOf(y, y + 0.006f, y + 0.02f, y + 0.038f, y + 0.045f), floatArrayOf(0.39f, 0.422f, 0.43f, 0.422f, 0.39f), 56, 12) }; b.pop()
            shell(-0.21f, 0.80f, 0.06f, 0.150f, 0.17f, 14f, 6f, red); shell(0.21f, 0.80f, 0.06f, 0.165f, 0.18f, 14f, -6f, red)
            shell(-0.50f, 0.40f, -0.10f, 0.185f, 0.13f, 6f, 0f, rgb(0xF6E3B8)); shell(0.58f, 0.12f, -0.12f, 0.225f, 0.40f, 0f, 0f, red)
            stand(-0.50f, 0.40f, -0.10f); stand(-0.82f, 0.74f, 0.02f); stand(0.86f, 1.12f, 0.06f)
            // tabouret
            b.mat(0.7f) { b.paint(dark); b.drum(0f, 0.20f, -0.52f, 0.20f, 0.09f, 0.035f, 32) }; stand(0f, 0.2f, -0.52f)
        }
        kickHeadM = take { b.push(); b.rotate(90f, 1f, 0f, 0f); b.mat(0.5f) { b.paint(cream); b.turned(floatArrayOf(0f, 0.012f, 0.022f, 0.026f), floatArrayOf(0.385f, 0.33f, 0.18f, 0f), 56, 18) }; b.pop()
            // une étoile, en relief
            b.mat(0.85f) { b.paint(rgb(0x4C8BF5)); val c = b.vtx(0f, 0f, 0.055f, 0f, 0f, 1f, 0f, 0f); val o = IntArray(10) { k -> val a = PI.toFloat() * (0.5f + k / 5f); val r = if (k % 2 == 0) 0.22f else 0.105f; val ns = if (k % 2 == 0) 0.55f else 0.15f; b.vtx(cos(a) * r, sin(a) * r, 0.026f, cos(a) * ns, sin(a) * ns, 1f, 0f, 0f) }; for (k in 0 until 10) b.tri(c, o[k], o[(k + 1) % 10]) } }
        fun cymbal(r: Float) { b.mat(0.98f) { b.paint(rgb(0xFFC94A)); b.turned(floatArrayOf(-0.012f, -0.006f, 0.010f, 0.022f, 0.045f, 0.050f), floatArrayOf(r, r * 0.97f, r * 0.55f, r * 0.24f, r * 0.12f, 0f), 44, 22) } }
        hatM = take { cymbal(0.185f) }; crashM = take { cymbal(0.27f) }
        tipM = take { b.mat(0.7f) { b.paint(rgb(0xF7DDB0)); b.pebble(0f, 0f, 0f, 0.022f, 0.022f, 0.022f, 8, 10) } }
        malletM = take { b.mat(0.75f) { b.paint(floatArrayOf(1f, 1f, 1f)); b.pebble(0f, 0f, 0f, 0.050f, 0.050f, 0.050f, 12, 16) } }
    }

    /** Guitares, le manche vers +x : classique (nuit), de jazz à ouïes (club) ou ukulélé (pique-nique). */
    private fun strings() {
        fun holes(x: Float, y: Float, z: Float) { b.paint(rgb(0x3A2018)); for (s in intArrayOf(-1, 1)) { b.tube(x - 0.045f, s * (y + 0.012f), z, x + 0.045f, s * (y - 0.012f), z, 0.0075f, 0.0075f, 8); for (e in intArrayOf(-1, 1)) b.pebble(x + e * 0.048f, s * (y - e * 0.004f), z, 0.012f, 0.012f, 0.007f, 6, 10) } }
        guitarM = take {
            if (colour == Colour.PICNIC) {
                b.mat(0.7f) { b.paint(rgb(0xB9793F)); b.pebble(-0.105f, 0f, 0f, 0.150f, 0.138f, 0.050f, 18, 32, 2.7f); b.pebble(0.055f, 0f, 0f, 0.118f, 0.104f, 0.048f, 16, 28, 2.7f)
                    b.paint(rgb(0xF6D49A)); b.pebble(-0.105f, 0f, 0.014f, 0.135f, 0.123f, 0.041f, 16, 28, 3f); b.pebble(0.055f, 0f, 0.013f, 0.103f, 0.089f, 0.040f, 16, 28, 3f)
                    b.paint(rgb(0x4A2A1C)); b.pebble(0.0f, 0f, 0.047f, 0.044f, 0.044f, 0.010f, 8, 22); b.brick(-0.145f, 0f, 0.057f, 0.013f, 0.048f, 0.008f, 0.006f)
                    b.paint(rgb(0x7A4527)); b.brick(0.29f, 0f, 0.030f, 0.155f, 0.026f, 0.018f, 0.010f); b.brick(0.485f, 0f, 0.024f, 0.052f, 0.040f, 0.015f, 0.010f)
                    b.paint(cream); for (k in 0..1) for (s in intArrayOf(-1, 1)) b.pebble(0.462f + k * 0.046f, s * 0.050f, 0.024f, 0.013f, 0.013f, 0.013f, 6, 8)
                    for (k in 0..4) b.brick(0.17f + k * 0.055f, 0f, 0.0485f, 0.003f, 0.025f, 0.0025f, 0.002f) }
                b.mat(0.8f) { b.paint(cream); for (k in 0..3) b.tube(-0.145f, (k - 1.5f) * 0.014f, 0.068f, 0.44f, (k - 1.5f) * 0.010f, 0.053f, 0.0024f, 0.0024f, 5) }
            } else {
                val jazz = colour == Colour.BRUSHES
                b.mat(0.75f) { b.paint(if (jazz) rgb(0x7A3B1E) else rgb(0xC9853F)); b.pebble(-0.13f, 0f, 0f, 0.205f, 0.190f, 0.060f, 18, 34, 2.7f); b.pebble(0.085f, 0f, 0f, 0.155f, 0.140f, 0.058f, 16, 30, 2.7f)
                    b.paint(if (jazz) rgb(0xE79A45) else rgb(0xFFD08A)); b.pebble(-0.13f, 0f, 0.016f, 0.186f, 0.171f, 0.049f, 16, 30, 3f); b.pebble(0.085f, 0f, 0.015f, 0.137f, 0.122f, 0.048f, 16, 30, 3f)
                    if (jazz) { holes(-0.10f, 0.108f, 0.064f); b.paint(gold); b.brick(-0.255f, 0f, 0.063f, 0.055f, 0.022f, 0.007f, 0.006f); b.paint(rgb(0x3A2018)); b.brick(-0.14f, 0f, 0.069f, 0.012f, 0.060f, 0.010f, 0.007f) }
                    else { b.paint(rgb(0x4A2A1C)); b.pebble(0.02f, 0f, 0.056f, 0.062f, 0.062f, 0.012f, 8, 24); b.brick(-0.19f, 0f, 0.068f, 0.016f, 0.07f, 0.010f, 0.007f) }
                    b.paint(rgb(0x5E3420)); b.brick(0.46f, 0f, 0.035f, 0.26f, 0.032f, 0.022f, 0.012f); b.brick(0.77f, 0f, 0.028f, 0.075f, 0.050f, 0.018f, 0.012f)
                    b.paint(gold); for (k in 0..2) for (s in intArrayOf(-1, 1)) b.pebble(0.725f + k * 0.044f, s * 0.062f, 0.028f, 0.014f, 0.014f, 0.014f, 6, 8)
                    for (k in 0..4) b.brick(0.27f + k * 0.085f, 0f, 0.058f, 0.004f, 0.031f, 0.003f, 0.002f) }
                b.mat(0.8f) { b.paint(cream); for (k in -2..2) b.tube(-0.19f, k * 0.012f, 0.082f, 0.70f, k * 0.009f, 0.064f, 0.0026f, 0.0026f, 5) }
            }
        }
        // la contrebasse, debout sur sa pique (y = 0), les cordes vers +z
        bassM = take {
            val side = rgb(0x8E4522); val front = rgb(0xD98643)
            b.mat(0.7f) {
                val (y, w) = smoothProfile(floatArrayOf(0.10f, 0.112f, 0.19f, 0.31f, 0.44f, 0.555f, 0.66f, 0.76f, 0.86f, 0.945f, 0.985f), floatArrayOf(0f, 0.10f, 0.245f, 0.290f, 0.235f, 0.172f, 0.200f, 0.212f, 0.160f, 0.062f, 0f), 56)
                val rows = y.size; val seg = 56; val cols = seg + 1; val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
                fun sq(v: Float) = (if (v < 0f) -1f else 1f) * sqrt(sqrt(abs(v)))
                for (i in 0 until rows) for (j in 0..seg) {
                    val a = 6.2831853f * j / seg; val c = cos(a); val s = sin(a); val k = i * cols + j; val fill = sqrt((w[i] / 0.29f).coerceIn(0f, 1f))
                    // tranche presque carrée, table légèrement bombée
                    val x = sq(c) * w[i]; val z = sq(s) * (0.074f + 0.022f * (1f - abs(sq(c)))) * (0.45f + 0.55f * fill)
                    p[k * 3] = x; p[k * 3 + 1] = y[i]; p[k * 3 + 2] = z; ref[k * 3] = c; ref[k * 3 + 1] = (y[i] - 0.52f) * 0.6f; ref[k * 3 + 2] = s
                    val f = sstep(0.55f, 0.70f, s); val rim = sstep(0.80f, 0.95f, abs(sq(c))); val glowIn = 1f - 0.22f * sstep(0.3f, 0.9f, abs(sq(c)))
                    for (q in 0..2) cl[k * 4 + q] = side[q] + (front[q] * glowIn - side[q]) * f * (1f - rim); cl[k * 4 + 3] = 1f
                }
                b.grid(rows, cols, p, uv, ref, cl, true)
                // ouïes, chevalet, cordier
                b.paint(rgb(0x3A2018)); for (s in intArrayOf(-1, 1)) { b.tube(s * 0.122f, 0.40f, 0.088f, s * 0.098f, 0.53f, 0.090f, 0.008f, 0.008f, 8); b.pebble(s * 0.112f, 0.395f, 0.088f, 0.014f, 0.014f, 0.008f, 6, 10); b.pebble(s * 0.108f, 0.535f, 0.089f, 0.014f, 0.014f, 0.008f, 6, 10) }
                b.paint(cream); b.brick(0f, 0.455f, 0.118f, 0.068f, 0.030f, 0.010f, 0.008f)
                b.paint(rgb(0x2C2026)); b.pebble(0f, 0.27f, 0.108f, 0.040f, 0.115f, 0.016f, 12, 18, 2.6f)
                // touche, manche, volute, chevilles, pique
                b.push(); b.translate(0f, 1.02f, 0.105f); b.rotate(-3f, 1f, 0f, 0f); b.brick(0f, 0f, 0f, 0.030f, 0.40f, 0.012f, 0.010f); b.pop()
                b.paint(side, 1.1f); b.tube(0f, 0.93f, 0.055f, 0f, 1.45f, 0.052f, 0.036f, 0.027f, 14); b.brick(0f, 1.49f, 0.052f, 0.034f, 0.065f, 0.030f, 0.016f)
                b.pebble(0f, 1.575f, 0.066f, 0.030f, 0.048f, 0.048f, 12, 18); for (s in intArrayOf(-1, 1)) b.pebble(s * 0.032f, 1.575f, 0.066f, 0.010f, 0.026f, 0.026f, 8, 14)
                b.paint(gold); for (k in 0..1) for (s in intArrayOf(-1, 1)) { b.tube(s * 0.02f, 1.46f + 0.055f * k, 0.05f, s * 0.075f, 1.46f + 0.055f * k, 0.05f, 0.007f, 0.007f, 8); b.pebble(s * 0.082f, 1.46f + 0.055f * k, 0.05f, 0.012f, 0.020f, 0.016f, 8, 10) }
                b.paint(steel); b.tube(0f, 0f, 0f, 0f, 0.13f, 0f, 0.010f, 0.013f, 10)
            }
            b.mat(0.85f) { b.paint(steel); for (k in 0..3) { val o = k - 1.5f; b.tube(o * 0.014f, 0.35f, 0.124f, o * 0.018f, 0.485f, 0.146f, 0.0032f, 0.0032f, 5); b.tube(o * 0.018f, 0.485f, 0.146f, o * 0.011f, 1.43f, 0.104f, 0.0032f, 0.0032f, 5) } }
        }
    }

    /** L'instrument à vent du koala : une clarinette (bec en y = 0, pavillon vers le bas) ou un accordéon. */
    private fun wind() {
        clarinetM = take {
            b.mat(0.7f) { b.paint(rgb(0x2B2530))
                b.turned(floatArrayOf(-0.60f, -0.592f, -0.565f, -0.52f, -0.46f, -0.30f, -0.12f, -0.085f), floatArrayOf(0.040f, 0.062f, 0.050f, 0.031f, 0.0235f, 0.0215f, 0.0205f, 0.0205f), 28, 40)
                b.drum(0f, -0.090f, 0f, 0.0245f, 0.05f, 0.006f, 24); b.turned(floatArrayOf(-0.045f, -0.03f, -0.005f, 0.012f), floatArrayOf(0.0195f, 0.0185f, 0.0125f, 0f), 20, 14) }
            b.mat(0.9f) { b.paint(steel, 1.15f)
                for (y in floatArrayOf(-0.094f, -0.043f, -0.30f, -0.455f)) b.turned(floatArrayOf(y - 0.007f, y - 0.004f, y + 0.004f, y + 0.007f), floatArrayOf(0.021f, 0.0275f, 0.0275f, 0.021f), 24, 8)
                for (k in 0..6) { val y = -0.145f - 0.044f * k - (if (k > 2) 0.03f else 0f); b.pebble(0f, y, 0.0235f, 0.0125f, 0.0125f, 0.006f, 6, 12) }
                b.tube(0.021f, -0.13f, 0.010f, 0.021f, -0.44f, 0.010f, 0.0042f, 0.0042f, 6); b.tube(-0.021f, -0.20f, 0.010f, -0.021f, -0.40f, 0.010f, 0.0042f, 0.0042f, 6)
                for (y in floatArrayOf(-0.19f, -0.35f, -0.42f)) b.pebble(0.027f, y, 0.008f, 0.010f, 0.020f, 0.012f, 6, 10) }
        }
        val red = rgb(0xD8434F)
        // un côté de l'accordéon : l'extérieur vers +x
        boxM = take {
            b.mat(0.75f) { b.paint(red); b.brick(0.058f, 0f, 0f, 0.058f, 0.185f, 0.105f, 0.030f); b.paint(cream); b.brick(0.058f, 0f, 0.103f, 0.040f, 0.150f, 0.006f, 0.006f)
                b.paint(gold); b.brick(0.004f, 0f, 0f, 0.008f, 0.188f, 0.108f, 0.006f); for (k in 0..4) b.pebble(0.036f, -0.112f + 0.056f * k, 0.110f, 0.0125f, 0.0125f, 0.009f, 6, 12)
                b.paint(rgb(0x2B2530)); for (k in 0..4) b.pebble(0.076f, -0.112f + 0.056f * k, 0.110f, 0.0125f, 0.0125f, 0.009f, 6, 12) }
        }
        // le soufflet, large d'une unité en x, douze plis
        bellowsM = take {
            val folds = 12; val rows = folds * 4 + 1; val seg = 40; val cols = seg + 1; val p = FloatArray(rows * cols * 3); val uv = FloatArray(rows * cols * 2); val ref = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
            fun sq(v: Float) = (if (v < 0f) -1f else 1f) * sqrt(sqrt(abs(v)))
            val deep = rgb(0x6A2036); val edge = rgb(0xF3D9B0)
            for (i in 0 until rows) for (j in 0..seg) { val f = abs((i % 4) / 2f - 1f); val a = 6.2831853f * j / seg; val k = i * cols + j; val g = 0.86f + 0.14f * f
                p[k * 3] = i / (rows - 1f) - 0.5f; p[k * 3 + 1] = sq(sin(a)) * 0.172f * g; p[k * 3 + 2] = sq(cos(a)) * 0.094f * (0.80f + 0.20f * f); ref[k * 3 + 1] = sin(a); ref[k * 3 + 2] = cos(a)
                val t = if (f > 0.9f) 1f else 0f; for (q in 0..2) cl[k * 4 + q] = deep[q] + (edge[q] - deep[q]) * t; cl[k * 4 + 3] = 0.45f + 0.55f * f }
            b.mat(0.45f) { b.grid(rows, cols, p, uv, ref, cl, true) }
        }
    }

    /** L'instrument du lapin, incliné vers le public ; mêmes touches (ou lames) et mêmes couleurs que sous les doigts de l'enfant. */
    private fun instrument() {
        val ks = ArrayList<Key>(); val ms = ArrayList<SMesh>()
        val n = whites.last - whites.first + 1
        if (xylophone) {
            val w = 1.62f / n
            for (j in 0 until n) {
                val c = rainbowNoteColor(whites.first + j).let { floatArrayOf(it.red, it.green, it.blue) }
                val len = 0.33f - 0.105f * j / (n - 1)
                ms.add(take { b.mat(0.95f) { b.paint(c); b.brick(0f, 0f, 0f, w * 0.43f, 0.028f, len, 0.022f); b.paint(steel); for (s in intArrayOf(-1, 1)) b.pebble(0f, 0.028f, s * len * 0.72f, 0.020f, 0.012f, 0.020f, 6, 12) } })
                ks.add(Key(whiteIndexToMidi(whites.first + j), (j - (n - 1) / 2f) * w, 0.10f, 0f, false, j))
            }
            tableM = take {
                b.mat(0.85f) {
                    b.paint(rgb(0xF5C77E)); for (s in intArrayOf(-1, 1)) for (q in 0 until 8) { 
                        fun z(i: Int) = s * (0.24f - 0.075f * i / 8f)
                        fun x(i: Int) = -0.86f + 1.72f * i / 8f
                        b.tube(x(q), 0.045f, z(q), x(q + 1), 0.045f, z(q + 1), 0.032f, 0.032f, 12) }
                    for (s in intArrayOf(-1, 1)) { b.paint(rgb(0x4C8BF5)); b.pebble(s * 0.88f, 0.035f, 0f, 0.062f, 0.062f, if (s < 0) 0.33f else 0.26f, 14, 20, 2.6f) }
                }
            }
        } else {
            val w = 1.56f / n; val cr = rgb(0xFFFDF5)
            ms.add(take { b.mat(0.92f) { b.paint(cr); b.brick(0f, 0f, 0f, w * 0.47f, 0.035f, 0.235f, 0.016f) } })
            ms.add(take { b.mat(0.95f) { b.paint(rgb(0x241E2C)); b.brick(0f, 0f, 0f, w * 0.27f, 0.036f, 0.140f, 0.016f) } })
            for (j in 0 until n) { val m = whiteIndexToMidi(whites.first + j); val x = (j - (n - 1) / 2f) * w
                ks.add(Key(m, x, 0.10f, 0.02f, false, 0))
                if (j < n - 1 && whiteIndex(m + 1) < 0) ks.add(Key(m + 1, x + w / 2f, 0.135f, -0.085f, true, 1)) }
            tableM = take {
                b.mat(0.95f) { b.paint(rgb(0xE8445A)); b.brick(0f, 0f, 0f, 0.88f, 0.075f, 0.33f, 0.05f); b.brick(0f, 0.13f, -0.285f, 0.88f, 0.10f, 0.05f, 0.04f); for (s in intArrayOf(-1, 1)) b.brick(s * 0.845f, 0.06f, 0f, 0.05f, 0.085f, 0.33f, 0.035f)
                    b.paint(gold); b.brick(0f, 0.02f, 0.335f, 0.70f, 0.012f, 0.008f, 0.006f) }
            }
        }
        keys = ks; keyMs = ms
    }

    private fun flowers() {
        petalM = take { b.mat(0.6f) { b.paint(floatArrayOf(1f, 1f, 1f)); for (k in 0 until 7) { b.push(); b.rotate(k * 360f / 7f, 0f, 1f, 0f); b.rotate(-24f, 0f, 0f, 1f); b.pebble(0.085f, 0f, 0f, 0.075f, 0.016f, 0.046f, 8, 14, 2.1f); b.pop() } } }
        stemM = take { b.mat(0.6f) { b.paint(rgb(0xFFCE45)); b.pebble(0f, 0.012f, 0f, 0.042f, 0.030f, 0.042f, 8, 14); b.paint(rgb(0x4FAE5B)); b.tube(0f, 0f, 0f, 0f, -0.34f, 0f, 0.013f, 0.012f, 8); b.push(); b.translate(0.05f, -0.20f, 0f); b.rotate(35f, 0f, 0f, 1f); b.pebble(0f, 0f, 0f, 0.065f, 0.012f, 0.03f, 6, 12); b.pop() } }
    }

    // ================================================================== animation
    private val seen = IntArray(BandPulse.COUNT); private val env = FloatArray(BandPulse.COUNT); private val att = FloatArray(BandPulse.COUNT)
    private var beat = 0f; private var tempo = 1.4f; private var curtain = 0f; private var curtainV = 0f
    private var endAt = -1f; private var started = false; private var look = 0f; private var sad = 0f; private var joy = 0f
    private var hx = 0f; private var hx2 = 0f; private var strikeL = 0f; private var strikeR = 0f; private var useR = true
    private var crashSw = 0f; private var crashV = 0f; private var hue = 0f; private var hueTo = 0f; private var phraseSeen = 0; private var level = 0f
    private val m = FloatArray(16); private val km = FloatArray(16); private val gm = FloatArray(16); private val q = FloatArray(3); private val q2 = FloatArray(3); private val w = FloatArray(3)
    private var blowFor = 0f; private var blow = 0f; private var awake = 0f; private var bellows = 0.35f; private var bellowsTo = 1f
    private val blink = FloatArray(18) { it * 0.37f }
    private val rnd = java.util.Random(5)

    private class Spark(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, val c: FloatArray, var life: Float, val s: Float, val kind: Int, var a: Float, val va: Float)
    private val sparks = ArrayList<Spark>()
    private class Flower(var x: Float, var y: Float, var z: Float, var vx: Float, var vy: Float, var vz: Float, val c: FloatArray, var a: Float, var va: Float, val yaw: Float, var still: Boolean = false)
    private val thrown = ArrayList<Flower>()
    private var nextThrow = 0f; private var nextPop = 0f

    private fun ease(x: Float) = sstep(0f, 1f, x)
    private fun f(r: Float) = r * (rnd.nextFloat() * 2f - 1f)
    /** Un clignement toutes les trois ou quatre secondes, décalé pour chacun. */
    private fun lid(i: Int): Float { val p = (clock * 0.29f + blink[i]) % 1f; return if (p < 0.035f) abs(p / 0.0175f - 1f) else 1f }
    private val col = FloatArray(3)
    /** Couleur vive de teinte [h] (0..1). */
    private fun vivid(h: Float, out: FloatArray) { for (k in 0..2) { val a = (h + (3 - k) % 3 / 3f) % 1f * 6f; val v = (abs(a - 3f) - 1f).coerceIn(0f, 1f); out[k] = 0.18f + 0.82f * v } }

    override fun frame(dt: Float) {
        val pu = pulse
        // ---- le temps : la mesure du son, lissée
        if (pu != null) {
            tempo += (pu.tempo - tempo) * min(1f, dt * 3f); beat += dt * tempo
            var e = (pu.beat - beat) % 1f; if (e > 0.5f) e -= 1f; if (e < -0.5f) e += 1f
            beat += e * min(1f, dt * 3.5f)
            for (i in 0 until BandPulse.COUNT) {
                if (pu.hits[i] != seen[i]) { seen[i] = pu.hits[i]; env[i] = 0.55f + 0.45f * pu.vel[i]; onHit(i, pu) }
                att[i] += (env[i] - att[i]) * min(1f, dt * 45f); env[i] *= exp(-dt * (if (i == Drum.CLAP.ordinal) 7f else 10f))
            }
            level += (pu.level - level) * min(1f, dt * 1.5f)
            if (pu.ended && endAt < 0f) endAt = clock
        } else beat += dt * 1.1f
        while (true) { val k = inbox.poll() ?: break; if (k < 0) sad = 1f else hitKey(k) }
        sad *= exp(-dt * 3f)
        val wait = pu != null && pu.waiting && pu.hits[BandPulse.MELODY] > 0 && endAt < 0f
        look += ((if (wait) 1f else 0f) - look) * min(1f, dt * 2.5f)
        val over = if (endAt >= 0f) clock - endAt else -1f
        joy += ((if (over > 0.5f) 1f else 0f) - joy) * min(1f, dt * 3f)
        // rideau : un ressort lent
        val to = if (open) 1f else 0f; curtainV += (to - curtain) * dt * 7f; curtainV *= exp(-dt * 4.2f); curtain += curtainV * dt * 2.2f

        view(over); lighting(over); band(dt, over); scenery(over); crowd(over); bouquet(dt, over); particles(dt, over)
    }

    private fun onHit(i: Int, pu: BandPulse) {
        if (i == Drum.CRASH.ordinal) crashV += 9f
        if (i == BandPulse.WIND) { blowFor = max(0.12f, pu.breath); awake = 2.6f; bellowsTo = 1f - bellowsTo }
        if (i == Drum.HAT.ordinal || i == Drum.KICK.ordinal) return
        if (i == BandPulse.MELODY) { val ph = pu.hits[i] / 7; if (ph != phraseSeen) { phraseSeen = ph; hueTo += 0.17f } }
    }

    private fun hitKey(midi: Int) {
        val k = keys.firstOrNull { it.midi == midi } ?: return
        k.down = 1f; k.glow = 1f; started = true
        useR = if (abs(k.x) < 0.16f) !useR else k.x > 0f
        if (useR) { strikeR = 1f; hx2 = k.x } else { strikeL = 1f; hx = k.x }
        world(k.x, k.y + 0.05f, k.z, q)
        val wi = whiteIndex(midi).let { if (it < 0) whiteIndex(midi - 1) else it }; val c = rainbowNoteColor(wi)
        for (n in 0 until 7) { val a = n / 7f * 6.28f + rnd.nextFloat(); sparks.add(Spark(q[0], q[1], q[2], cos(a) * (0.35f + 0.35f * rnd.nextFloat()), 0.9f + 0.7f * rnd.nextFloat(), 0.25f + 0.3f * sin(a), floatArrayOf(c.red, c.green, c.blue), 0.9f + 0.4f * rnd.nextFloat(), 0.10f + 0.07f * rnd.nextFloat(), 3, a, 2f)) }
        sparks.add(Spark(q[0], q[1], q[2], 0f, 0.15f, 0.1f, floatArrayOf(c.red, c.green, c.blue), 0.45f, 0.42f, 2, 0f, 0f))
    }
    /** Point de l'instrument -> monde. */
    private fun world(x: Float, y: Float, z: Float, out: FloatArray) {
        val c = cos(TILT); val s = sin(TILT); out[0] = x; out[1] = IY + y * c - z * s; out[2] = IZ + y * s + z * c
    }

    private val dp = android.content.res.Resources.getSystem()?.displayMetrics?.density ?: 1f
    private fun view(over: Float) {
        val asp = viewW.toFloat() / max(1, viewH); val d = 7.6f
        // le cadre tient toujours les quatre musiciens ; très large, il se resserre en hauteur
        val wide = sstep(1.1f, 2.4f, asp)
        val half = max(1.66f - 0.10f * wide, 2.18f / asp)
        val sway = sin(clock * 0.23f) * 0.22f; val push = (if (viewW > viewH) 0.14f else 0.05f) * ease(over / 4f)
        // petit téléphone debout : la scène descend un peu, pour que le titre ne couvre pas les musiciens du fond
        val short = sstep(0.78f, 0.92f, asp) * (1f - sstep(1.1f, 1.3f, asp)) * (1f - sstep(440f, 560f, viewH / dp))
        val ty = 1.14f + 0.20f * (half - 1.6f).coerceIn(0f, 1.6f) + 0.30f * short
        camera(sway, 2.15f + 0.08f * sin(clock * 0.17f), d - 0.3f, sway * 0.25f, ty, 0f, 2f * atan(half * (1f - push) / d) * 57.29578f, 0.4f, 40f)
        val h = half * (1f - push); val ez = d - 0.3f; val dz = ez - FANZ
        fanTop = 2.15f + (ty - 2.15f) * dz / ez - h * dz / d; fanSpan = h * asp * dz / d
        val l = light
        l.focusNear = 5.1f; l.blurNear = 0.55f; l.focusFar = 9.6f; l.blurFar = 0.16f
    }

    private fun lighting(over: Float) {
        val l = light; hue += (hueTo - hue) * 0.03f
        val up = ease(curtain); val warm = 0.55f + 0.45f * up
        l.set(l.keyDir, -0.42f, 0.78f, 0.62f); l.set(l.keyCol, 1.50f * warm, 1.30f * warm, 1.16f * warm)
        l.set(l.sky, 0.30f, 0.26f, 0.44f); l.set(l.ground, 0.20f, 0.12f, 0.20f); l.set(l.rim, 0.34f, 0.22f, 0.58f)
        l.set(l.fog, 0.085f, 0.055f, 0.17f); l.fogK = 0.045f; l.fogStart = 7.5f; l.expo = 0.70f
        l.grade[0] = 1.15f; l.grade[1] = 0.42f; l.grade[2] = 1.20f; l.grade[3] = 0f; l.set(l.fade, 0.07f, 0.045f, 0.14f)
        val sp = 0.35f * sin(beat * PI.toFloat() * 0.5f) * (0.3f + 0.35f * level)
        // poursuite sur le lapin, puis trois couleurs qui balaient les autres
        val solo = (0.9f + 0.5f * att[BandPulse.MELODY]) * up
        l.spot(0, 0.2f, 4.6f, 3.6f, 0.25f * (hx + hx2) * 0.5f, 0.7f, 1.0f, 0.20f, 1.25f * solo, 1.08f * solo, 0.82f * solo)
        for (i in 1..3) {
            vivid(((hue + i * 0.31f) % 1f + 1f) % 1f, col); val k = (1.1f + 0.8f * level * 0.5f + 1.1f * att[if (i == 1) BandPulse.GUITAR else if (i == 2) Drum.KICK.ordinal else BandPulse.BASS]) * up * (1f + 0.5f * joy)
            val x = when (i) { 1 -> -1.55f; 2 -> BX; else -> 1.45f }
            l.spot(i, LAMPS[i][0], TY, LAMPS[i][1], x + sp * (if (i == 2) -1f else 1f), 0.5f, if (i == 2) -1.5f else 0f, 0.26f, col[0] * k * 0.62f, col[1] * k * 0.62f, col[2] * k * 0.62f)
        }
        shadowBox(0f, 0.6f, -0.1f, 3.5f)
        l.balls.fill(0f)
    }

    private fun bob(p: Pose, phase: Float, amp: Float) {
        val t = (beat + phase) * 6.2831853f; p.squash = 1f + amp * 0.045f * cos(t); p.hop = 0f
        p.roll = 3.4f * amp * sin(t * 0.5f); p.headRoll = -4.6f * amp * sin(t * 0.5f - 0.5f); p.headPitch = 2f + 3.2f * amp * cos(t - 0.6f); p.earSwing = 9f * amp * cos(t - 1.4f); p.tail = 0.8f * sin(t * 0.5f - 0.7f)
    }
    /** Le salut : deux révérences, bien tenues. */
    private fun bow(over: Float): Float { if (over < 1.1f) return 0f; val t = over - 1.1f; return if (t < 1.7f) ease(t / 0.55f) * (1f - ease((t - 1.05f) / 0.55f)) else if (t in 2.1f..4.0f) ease((t - 2.1f) / 0.5f) * (1f - ease((t - 3.2f) / 0.6f)) else 0f }

    private fun band(dt: Float, over: Float) {
        val s = this; val bw = bow(over); val lift = 0.5f + 0.25f * level
        val amp = (if (started) lift else 0.35f) * (1f - 0.35f * look)
        // ---- instrument du lapin
        Matrix.setIdentityM(km, 0); Matrix.translateM(km, 0, 0f, IY, IZ); Matrix.rotateM(km, 0, TILT * 57.29578f, 1f, 0f, 0f)
        put(tableM, km, 0.3f)
        val leg = if (xylophone) BLUE else RED
        for (sx in intArrayOf(-1, 1)) for (sz in intArrayOf(-1, 1)) { world(sx * 0.74f, -0.02f, sz * 0.20f, q); hose(q[0], q[1], q[2], q[0] + sx * 0.03f, q[1] * 0.5f, q[2], q[0] + sx * 0.05f, 0.0f, q[2] + sz * 0.05f, 0.042f, 0.028f, leg, 0.85f) }
        val hintOn = if (endAt < 0f && started) next else -1
        for (k in keys) {
            k.down += ((if (k.glow > 0.55f) 1f else 0f) - k.down) * min(1f, dt * 18f); k.glow = max(0f, k.glow - dt * 2.4f)
            System.arraycopy(km, 0, m, 0, 16)
            if (xylophone) { Matrix.translateM(m, 0, k.x, k.y - 0.018f * k.down * cos(clock * 60f), k.z) } else { Matrix.translateM(m, 0, k.x, k.y - 0.030f * k.down, k.z); Matrix.rotateM(m, 0, 3f * k.down, 1f, 0f, 0f) }
            val it = put(keyMs[k.mesh], m, 0.35f)
            if (!xylophone && k.glow > 0f) { val c = rainbowNoteColor(whiteIndex(k.midi).let { w -> if (w < 0) whiteIndex(k.midi - 1) else w }); val a = min(1f, k.glow * 1.3f) * (if (k.black) 0.5f else 0.85f); it.tint[0] = 1f + (c.red - 1f) * a; it.tint[1] = 1f + (c.green - 1f) * a; it.tint[2] = 1f + (c.blue - 1f) * a }
            it.glow = 0.55f * k.glow + (if (k.midi == hintOn) 0.22f + 0.18f * sin(clock * 5f) * look else 0f)
        }
        // ---- le lapin
        var p = pBunny; bob(p, 0f, amp * 1.05f); p.x = 0f; p.z = 0.56f; p.y = 0.03f; p.blink = lid(0); p.happy = joy > 0.6f || (pulseHit() > 0.5f && level > 1.4f)
        strikeL *= exp(-dt * 11f); strikeR *= exp(-dt * 11f)
        val nk = keys.firstOrNull { it.midi == next }
        if (nk != null && endAt < 0f) { val r = nk.x > 0f; val sp = min(1f, dt * 7f); if (r) { if (strikeR < 0.25f) hx2 += (nk.x - hx2) * sp; hx += (-0.28f - hx) * sp * 0.4f } else { if (strikeL < 0.25f) hx += (nk.x - hx) * sp; hx2 += (0.28f - hx2) * sp * 0.4f } }
        p.yaw = 0f; p.lean = 5f + 36f * bw; p.headYaw = 16f * (hx + hx2) * (1f - joy); p.headPitch += 13f * (1f - joy) - 12f * joy * (1f - bw) + 4f * sad; p.headRoll += 7f * sad * sin(clock * 16f); p.earSwing += 34f * bw - 10f * att[BandPulse.MELODY]
        p.sing = if (joy > 0.6f && bw < 0.2f) 0.8f else 0f; p.hop = if (joy > 0.5f && bw < 0.05f) 0.10f * abs(sin(beat * PI.toFloat())) else 0f
        p.solve(bunny)
        if (joy < 0.5f) {
            val up = if (xylophone) 0.20f else 0.085f
            for (r in 0..1) {
                val kx = if (r == 1) hx2 else hx; val st = if (r == 1) strikeR else strikeL; val o = if (r == 1) p.rh else p.lh
                val hv = up * (1f - ease(min(1f, st * 1.8f))) + 0.012f * sin(beat * 6.28f + r)
                if (xylophone) {
                    world(kx, 0.165f + hv, 0.02f, q); world(kx * 0.72f, 0.22f + hv * 0.65f, -0.36f, o)
                    hose(o[0], o[1], o[2], (o[0] + q[0]) / 2f, (o[1] + q[1]) / 2f + 0.004f, (o[2] + q[2]) / 2f, q[0], q[1], q[2], 0.013f, 0.011f, WOOD, 0.7f)
                    Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, q[0], q[1], q[2]); put(malletM, m, 0.5f).also { it.tint[0] = 1f; it.tint[1] = 0.42f; it.tint[2] = 0.50f }
                } else world(kx, 0.175f + hv, -0.10f, o)
            }
        } else wave(p, bw, over, 0f)
        p.draw(s, bunny, light.balls, 0)

        // ---- l'ours à la batterie
        Matrix.setIdentityM(km, 0); Matrix.translateM(km, 0, BX, RISE, DZ); put(kitM, km, 0.3f)
        val kick = att[Drum.KICK.ordinal]
        System.arraycopy(km, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, 0.42f, 0.305f); val ks = 1f + 0.025f * kick; Matrix.scaleM(m, 0, ks, ks, 1f + 1.6f * kick * cos(clock * 70f)); put(kickHeadM, m, 0.4f)
        val hat = max(att[Drum.HAT.ordinal], att[Drum.SHAKER.ordinal]); val snare = max(att[Drum.SNARE.ordinal], att[Drum.RIM.ordinal]); val crash = att[Drum.CRASH.ordinal]
        for (k in 0..1) { System.arraycopy(km, 0, m, 0, 16); Matrix.translateM(m, 0, -0.82f, 0.72f + k * (0.045f + 0.02f * (1f - hat)), 0.02f); Matrix.rotateM(m, 0, if (k == 0) 180f else 4f * hat * sin(clock * 50f), 1f, 0f, 0f); put(hatM, m, 0f) }
        crashV += -crashSw * dt * 120f; crashV *= exp(-dt * 2.2f); crashSw += crashV * dt * 6f; crashSw = crashSw.coerceIn(-22f, 22f)
        System.arraycopy(km, 0, m, 0, 16); Matrix.translateM(m, 0, 0.86f, 1.12f, 0.06f); Matrix.rotateM(m, 0, 12f + crashSw, 1f, 0f, 0.3f); put(crashM, m, 0f)
        p = pBear; bob(p, 0f, amp * 1.2f); p.x = BX; p.y = RISE + 0.16f; p.z = DZ - 0.50f; p.size = 1.06f; p.sit = true; p.blink = lid(1); p.happy = joy > 0.6f || level > 1.7f && att[Drum.CRASH.ordinal] > 0.3f
        p.lean = 4f + 30f * bw; p.headPitch += 5f * kick + 4f - 10f * joy; p.headYaw = -10f * hat + 12f * crash; p.sing = if (level > 1.6f && look < 0.3f) 0.35f + 0.25f * kick else if (joy > 0.6f) 0.7f else 0f
        p.solve(bear)
        val count = pu0() && att[Drum.RIM.ordinal] > 0f && !started
        if (joy > 0.5f) wave(p, bw, over, 1.3f)
        else if (count) { // quatre coups de baguettes au-dessus de la tête
            val c = att[Drum.RIM.ordinal]; for (r in 0..1) { val sx = if (r == 1) 1f else -1f; p.point(p.body, sx * (0.34f - 0.12f * c), 1.36f, 0.42f, if (r == 1) p.rh else p.lh) }
            stick(p.lh, 0.16f, 0.24f, 0.10f, false); stick(p.rh, -0.16f, 0.24f, 0.10f, false)
        } else {
            // main droite de l'écran : tom et crash ; main gauche : charleston ; la caisse claire se partage
            val a = 1f - ease(min(1f, hat * 1.6f)); hand(km, -0.62f, 0.93f + 0.20f * a, -0.10f - 0.04f * a, p.lh)
            val cs = ease(min(1f, crash * 1.5f)); val sn = ease(min(1f, snare * 1.6f)); hand(km, 0.10f - 0.40f * sn + 0.46f * cs, 0.98f - 0.28f * sn + 0.32f * cs, -0.16f, p.rh)
            stick(p.lh, -0.17f, -0.16f - 0.03f * (1f - a), 0.13f, true); stick(p.rh, -0.10f + 0.30f * cs - 0.08f * sn, 0.05f - 0.22f * max(sn, cs * 0.3f), 0.20f - 0.10f * sn, true)
        }
        p.draw(s, bear, light.balls, 2)

        // ---- le renard et la grenouille, guitare et basse
        for (r in 0..1) {
            val an = if (r == 0) fox else frog; p = if (r == 0) pFox else pFrog; val sx = if (r == 0) -1f else 1f; val h = att[if (r == 0) BandPulse.GUITAR else BandPulse.BASS]
            bob(p, if (r == 0) 0f else 0.5f, amp * (if (r == 0) 1.15f else 0.8f)); p.x = sx * (if (r == 0) 1.52f else 1.53f); p.z = if (r == 0) 0.10f else -0.02f; p.size = if (r == 0) 1.0f else 1.04f; p.blink = lid(2 + r)
            p.y = 0f; p.hop = if (r == 0) 0.05f * level * abs(sin(beat * PI.toFloat())) * (1f - look) else 0f
            p.yaw = -sx * ((if (r == 0) 12f else 20f) + 16f * look * (1 - r)) * (1f - joy); p.headYaw = -sx * (6f + 24f * look) * (1f - joy) + sx * 6f * sin(beat * 1.57f); p.lean = 2f + 34f * bw; p.headPitch -= 4f * h + 8f * joy
            p.happy = joy > 0.6f || (level > 1.6f && sin(beat * 0.785f) > 0.75f); p.sing = if (joy > 0.6f && bw < 0.2f) 0.75f else if (level > 1.4f && look < 0.2f) max(0f, 0.55f * sin(beat * 3.14f)) else 0f
            p.solve(an)
            val strum = if (r == 0) p.lh else p.rh; val fret = if (r == 0) p.rh else p.lh; val st = ease(min(1f, h * 1.4f))
            if (r == 0) {
                val uke = colour == Colour.PICNIC
                System.arraycopy(p.body, 0, gm, 0, 16); Matrix.translateM(gm, 0, sx * 0.05f, if (uke) 0.45f else 0.40f, if (uke) 0.325f else 0.335f); Matrix.scaleM(gm, 0, -sx, 1f, 1f)
                Matrix.rotateM(gm, 0, 27f + 4f * sin(beat * 1.57f), 0f, 0f, 1f); Matrix.rotateM(gm, 0, -7f, 1f, 0f, 0f); Matrix.scaleM(gm, 0, 1.06f, 1.06f, 1.06f)
                put(guitarM, gm, 0.3f)
                // la main gratte de haut en bas, et change de case avec les accords
                p.point(gm, -0.06f + 0.03f * st, (0.085f - 0.17f * st) * (if (uke) 0.8f else 1f), 0.12f + 0.02f * (1f - st), strum)
                val k = (floor(beat / 2f).toInt() * 5) % 4; val pos = if (uke) 0.235f + 0.045f * k else 0.36f + 0.07f * k
                fretAt[0] += (pos - fretAt[0]) * min(1f, dt * 9f); p.point(gm, fretAt[0], -0.035f, 0.035f, fret)
            } else {
                // la contrebasse penche vers son épaule ; une main pince, l'autre monte et descend le long du manche
                Matrix.setIdentityM(gm, 0); Matrix.translateM(gm, 0, 1.26f, 0f, 0.36f); Matrix.rotateM(gm, 0, 14f + 1.3f * sin(beat * 1.57f + 1.2f) + 4f * bw, 0f, 0f, 1f); Matrix.rotateM(gm, 0, -7f, 1f, 0f, 0f); Matrix.rotateM(gm, 0, -8f, 0f, 1f, 0f)
                put(bassM, gm, 0.3f)
                p.point(gm, 0.075f - 0.085f * st, 0.655f, 0.165f + 0.02f * st, strum)
                val pos = 1.01f + 0.075f * ((pulseCount(BandPulse.BASS) * 3) % 4)
                fretAt[1] += (pos - fretAt[1]) * min(1f, dt * 12f); p.point(gm, 0.012f, fretAt[1], 0.125f, fret)
            }
            if (joy > 0.5f && bw < 0.1f) { p.point(p.body, sx * (if (r == 0) -0.42f else 0.44f), 1.14f + 0.10f * sin(clock * 9f + r), 0.18f, if (r == 0) fret else strum) }
            p.draw(s, an, light.balls, 4 + 2 * r)
        }
        breath(dt, bw, amp)
    }
    private val fretAt = floatArrayOf(0.4f, 1.1f)
    private fun pulseCount(i: Int) = pulse?.hits?.get(i) ?: 0

    /** Le koala, sur l'estrade : il se balance sur ses longues notes, et abaisse sa clarinette quand il se tait. */
    private fun breath(dt: Float, bw: Float, amp: Float) {
        val p = pKoala; val reed = colour.wind == Inst.CLARINET
        blowFor -= dt; awake -= dt; blow += ((if (blowFor > 0f) 1f else 0f) - blow) * min(1f, dt * 12f)
        raised += ((if (awake > 0f || joy < 0.1f && !started) 1f else 0f) - raised) * min(1f, dt * 3.5f)
        bob(p, 0.25f, amp * (if (reed) 0.8f else 1f)); p.x = KX; p.y = RISE; p.z = DZ + 0.02f; p.size = 1.0f; p.blink = lid(4)
        p.yaw = 9f * (1f - joy); p.headYaw = (5f + 10f * look) * (1f - joy); p.lean = 1f + 32f * bw - 4f * blow
        p.happy = joy > 0.6f || blow > 0.6f && sin(beat * 0.785f + 0.6f) > 0.1f; p.sing = if (joy > 0.6f && bw < 0.2f) 0.7f else 0f
        if (reed) { p.headPitch = p.headPitch * 0.4f - 5f * blow * sin(beat * 1.57f) + 2f; p.headRoll *= 0.6f }
        p.solve(koala)
        if (reed) {
            // au bec ; au repos, l'instrument descend devant le ventre
            val low = 1f - raised * (1f - joy); System.arraycopy(p.head, 0, gm, 0, 16); Matrix.translateM(gm, 0, 0.02f * low, -0.140f - 0.23f * low, 0.425f + 0.02f * low)
            Matrix.rotateM(gm, 0, -21f + 9f * low, 1f, 0f, 0f); Matrix.rotateM(gm, 0, 10f * low, 0f, 0f, 1f); put(clarinetM, gm, 0.2f)
            val key = 0.006f * sin(beat * 12.566f) * blow
            p.point(gm, -0.052f, -0.215f, 0.012f + key, p.lh); p.point(gm, 0.052f, -0.355f, 0.012f - key, p.rh)
            if (joy > 0.5f && bw < 0.1f) p.point(p.body, -0.44f, 1.12f + 0.09f * sin(clock * 9f + 2f), 0.16f, p.lh)
        } else {
            // le soufflet s'ouvre et se ferme d'une note à l'autre, plus loin si elle est longue
            bellows += (bellowsTo * 0.8f + 0.1f - bellows) * min(1f, dt * (if (blowFor > 0f) 1.9f else 0.5f)); val wide = 0.17f + 0.20f * bellows
            for (r in 0..1) { val sx = if (r == 1) 1f else -1f
                System.arraycopy(p.body, 0, m, 0, 16); Matrix.translateM(m, 0, sx * wide * 0.5f, 0.405f, 0.375f); Matrix.scaleM(m, 0, sx, 1f, 1f); put(boxM, m, 0.2f)
                p.point(p.body, sx * (wide * 0.5f + 0.125f), 0.40f + 0.012f * sin(beat * 12.566f + r) * blow, 0.40f, if (r == 1) p.rh else p.lh)
                p.point(p.body, sx * 0.165f, 0.715f, 0.10f, q); p.point(p.body, sx * (wide * 0.5f + 0.02f), 0.585f, 0.335f, q2)
                hose(q[0], q[1], q[2], (q[0] + q2[0]) / 2f + sx * 0.02f, (q[1] + q2[1]) / 2f + 0.03f, (q[2] + q2[2]) / 2f + 0.03f, q2[0], q2[1], q2[2], 0.021f, 0.019f, STRAP, 0.5f) }
            System.arraycopy(p.body, 0, m, 0, 16); Matrix.translateM(m, 0, 0f, 0.405f, 0.375f); Matrix.scaleM(m, 0, wide, 1f, 1f); put(bellowsM, m, 0.2f)
        }
        p.draw(this, koala, light.balls, 8)
    }
    private var raised = 1f
    private fun pu0() = pulse != null
    private fun pulseHit() = att[BandPulse.MELODY]
    private fun hand(mat: FloatArray, x: Float, y: Float, z: Float, out: FloatArray) = pBear.point(mat, x, y, z, out)
    /** Baguette tenue dans la main, vers (dx, dy, dz) depuis elle ; [down] : un balai, pour jouer. */
    private fun stick(h: FloatArray, dx: Float, dy: Float, dz: Float, down: Boolean) {
        val k = if (down) 1.35f else 1.2f; val x = h[0] + dx * k; val y = h[1] + dy * k; val z = h[2] + dz * k
        if (down) { // des balais : un manche court, puis un éventail de brins
            val bx = h[0] + dx * 0.5f; val by = h[1] + dy * 0.5f; val bz = h[2] + dz * 0.5f; val n = sqrt(dx * dx + dz * dz).coerceAtLeast(1e-3f); val px = -dz / n; val pz = dx / n
            hose(h[0] - dx * 0.35f, h[1] - dy * 0.35f, h[2] - dz * 0.35f, h[0], h[1], h[2], bx, by, bz, 0.017f, 0.015f, STRAP, 0.6f)
            for (i in -2..2) { val o = i * 0.022f; hose(bx, by, bz, (bx + x) / 2f + px * o * 0.45f, (by + y) / 2f, (bz + z) / 2f + pz * o * 0.45f, x + px * o, y, z + pz * o, 0.0050f, 0.0036f, WIRE, 0.6f) }
            return
        }
        hose(h[0] - dx * 0.35f, h[1] - dy * 0.35f, h[2] - dz * 0.35f, (h[0] + x) / 2f, (h[1] + y) / 2f, (h[2] + z) / 2f, x, y, z, 0.016f, 0.011f, WOOD, 0.7f)
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, y, z); put(tipM, m, 0.3f)
    }
    /** Fin du morceau : les bras en l'air, puis une main sur le ventre pour saluer. */
    private fun wave(p: Pose, bw: Float, over: Float, ph: Float) {
        for (r in 0..1) { val sx = if (r == 1) 1f else -1f; val o = if (r == 1) p.rh else p.lh
            p.point(p.body, sx * 0.46f, 1.12f + 0.09f * sin(clock * 9f + ph + r * 2f), 0.16f, q); p.point(p.body, sx * (if (r == 1) 0.04f else 0.42f), if (r == 1) 0.40f else 0.50f, if (r == 1) 0.32f else 0.0f, q2)
            for (k in 0..2) o[k] = q[k] + (q2[k] - q[k]) * bw }
    }

    private fun scenery(over: Float) {
        Matrix.setIdentityM(m, 0)
        put(groundM, m, 0f, false, false); put(stageM, m, 0.2f, true, false)
        put(floorM, m, 0f, false, false).kind = 1f
        put(backM, m, 0.2f, false, true).also { it.kind = 3f; it.twoSided = true }
        put(skirtM, m, 0.2f, false, false).also { it.kind = 3f; it.twoSided = true }
        // arche et ses ampoules : une lumière court sur chaque temps
        Matrix.translateM(m, 0, 0f, 0f, -2.55f); put(archM, m, 0.3f)
        val n = 19; val run = beat * 2f
        for (k in 0 until n) {
            val a = PI.toFloat() * (k + 0.5f) / n; Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, cos(a) * ARCH, ARCHY + sin(a) * ARCH, -2.43f)
            val on = max(0.18f, 1f - abs(((k - run) % 4f + 4f) % 4f - 2f)) * (0.6f + 0.2f * level + 0.5f * joy); put(bulbM, m, 0f, false).also { it.tint[0] = 1f; it.tint[1] = 0.74f; it.tint[2] = 0.34f; it.glow = on * 2.2f - 0.9f }
        }
        // rampe au bord de la scène
        for (k in 0 until 17) { val a = PI.toFloat() * (0.12f + 0.76f * k / 16f); Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, cos(a) * (R + 0.02f), 0.035f, CZ + sin(a) * (R + 0.02f)); Matrix.scaleM(m, 0, 0.8f, 0.8f, 0.8f)
            val on = if ((k + floor(beat).toInt()) % 2 == 0) 0.9f else 0.35f; put(bulbM, m, 0f, false).also { it.tint[0] = 1f; it.tint[1] = 0.70f; it.tint[2] = 0.30f; it.glow = on * 1.9f - 0.9f } }
        // rampe de projecteurs
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, 0f, TY + 0.25f, 0.55f); put(trussM, m, 0f, false)
        for (i in 1 until LAMPS.size) {
            aim(LAMPS[i][0], TY, LAMPS[i][1], i); System.arraycopy(gm, 0, m, 0, 16); put(canM, m, 0f, false)
            lampColor(i); put(lensM, m, 0f, false).also { it.tint[0] = col[0]; it.tint[1] = col[1]; it.tint[2] = col[2]; it.glow = 0.4f * curtain }
        }
        // enceintes : leurs membranes battent avec la basse et la grosse caisse
        for (sx in intArrayOf(-1, 1)) {
            Matrix.setIdentityM(gm, 0); Matrix.translateM(gm, 0, sx * 2.52f, 0f, -0.55f); Matrix.rotateM(gm, 0, -sx * 22f, 0f, 1f, 0f); put(speakerM, gm, 0.1f)
            for (k in 0..1) { System.arraycopy(gm, 0, m, 0, 16); val e = if (k == 0) max(att[Drum.KICK.ordinal], att[BandPulse.BASS]) else att[BandPulse.GUITAR]
                Matrix.translateM(m, 0, 0f, if (k == 0) 0.48f else 1.08f, 0.285f + 0.05f * e); val r = if (k == 0) 0.255f else 0.178f; Matrix.scaleM(m, 0, r, r, r * (1f - 0.4f * e)); put(wooferM, m, 0.1f, false) }
        }
        // rideau rouge : chaque pan se ramasse vers le bord en s'ouvrant
        val asp = viewW.toFloat() / max(1, viewH); val edge = max(2.45f, min(5.4f, 1.9f * asp)); val o = curtain.coerceIn(0f, 1.05f)
        for (sx in intArrayOf(-1, 1)) {
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, sx * (edge + 1.0f), 0f, 2.55f); Matrix.scaleM(m, 0, -sx * ((edge + 1.02f) * (1f - o) + 1.05f * o), 1f, 1f + 0.5f * o)
            put(drapeM, m, 0.2f, false, false).also { it.kind = 3f; it.twoSided = true; it.wave[0] = 0.05f + 0.25f * abs(curtainV); it.wave[1] = 5f; it.wave[2] = clock * 1.3f; it.wave[3] = 0.6f }
        }
        @Suppress("UNUSED_EXPRESSION") over
    }

    private fun lampColor(i: Int) { if (i <= 3) vivid(((hue + i * 0.31f) % 1f + 1f) % 1f, col) else vivid(((hue + 0.5f + i * 0.17f) % 1f + 1f) % 1f, col) }
    /** Repère d'un projecteur (dans [gm]) : -y vers ce qu'il éclaire. */
    private fun aim(x: Float, y: Float, z: Float, i: Int) {
        val l = light; var dx: Float; var dy: Float; var dz: Float
        if (i <= 3) { dx = l.spotDir[i * 4]; dy = l.spotDir[i * 4 + 1]; dz = l.spotDir[i * 4 + 2] }
        else { val sd = if (x < 0) -1f else 1f; val a = 0.35f * sin(beat * 0.785f + i); dx = -sd * (0.12f + a); dy = -1f; dz = -0.35f; val n = sqrt(dx * dx + dy * dy + dz * dz); dx /= n; dy /= n; dz /= n }
        // base orthonormée : y = -direction
        val yx = -dx; val yy = -dy; val yz = -dz; var xx = yy; var xy = -yx; val xz = 0f; val n = sqrt(xx * xx + xy * xy).coerceAtLeast(1e-4f); xx /= n; xy /= n
        val zx = xy * yz - xz * yy; val zy = xz * yx - xx * yz; val zz = xx * yy - xy * yx
        gm[0] = xx; gm[1] = xy; gm[2] = xz; gm[3] = 0f; gm[4] = yx; gm[5] = yy; gm[6] = yz; gm[7] = 0f; gm[8] = zx; gm[9] = zy; gm[10] = zz; gm[11] = 0f; gm[12] = x; gm[13] = y; gm[14] = z; gm[15] = 1f
    }

    private fun crowd(over: Float) {
        val wide = viewW > viewH * 1.6f          // écran couché : la salle s'écarte devant le soliste
        val span = fanSpan + 0.12f; val n = ((span * 2f / 0.60f).toInt() + 1).coerceIn(4, 13)
        val clap = att[Drum.CLAP.ordinal]; val cheer = if (over > 0.8f) 1f else 0f
        for (k in 0 until n) {
            val p = pFans[k]; val ph = (k * 0.618f) % 1f
            bob(p, ph * 0.12f, 0.55f + 0.2f * level); p.x = ((k - (n - 1) / 2f) * (2f * span / (n - 1)) + 0.08f * sin(k * 3f)).let { x -> if (wide) (if (x < 0f) -1f else 1f) * (0.92f + abs(x) * (span - 0.92f) / span) else x }; p.z = FANZ - 0.16f * (k % 2); p.y = fanTop - (if (wide) 0.68f else 0.60f) + 0.05f * sin(k * 2.3f); p.yaw = 180f - p.x * 6f; p.size = 0.62f; p.legs = false
            // couché, pas de longues oreilles devant les musiciens
            val an = fans[((k * 5 + 1) % fans.size).let { if (wide && it == HARE && abs(p.x) < 2.2f) 0 else it }]
            p.blink = lid(5 + k); p.hop = cheer * 0.14f * abs(sin(clock * 6f + ph * 6f)) + 0.02f * level * abs(sin(beat * 3.1416f))
            p.solve(an)
            val e = if (cheer > 0f) 0.5f + 0.5f * sin(clock * 17f + ph * 6f) else ease(min(1f, clap * 1.5f)); val hi = if (cheer > 0f || level > 0.9f) 1f else 0f; handsUp += (hi - handsUp) * 0.004f
            // les mains montent au-dessus des têtes pour taper
            for (r in 0..1) { val sx = if (r == 1) 1f else -1f; p.point(p.body, sx * (0.07f + 0.20f * (1f - e)), 0.52f + 0.80f * handsUp, 0.34f - 0.10f * handsUp, if (r == 1) p.rh else p.lh) }
            p.draw(this, an, null, -1, false)
        }
    }
    private var handsUp = 0f; private var fanTop = 0f; private var fanSpan = 1f

    private fun bouquet(dt: Float, over: Float) {
        if (over > 1.6f && over < 6.5f && clock > nextThrow && thrown.size < 16) {
            nextThrow = clock + 0.16f + 0.2f * rnd.nextFloat(); vivid(FLOWERS[rnd.nextInt(FLOWERS.size)], w)
            val x0 = f(1.8f); val x1 = f(1.75f); val z1 = 1.95f + 0.55f * rnd.nextFloat(); val t = 1.15f
            thrown.add(Flower(x0, -0.2f, 4.1f, (x1 - x0) / t, (0.05f + 0.2f + 0.5f * G * t * t) / t, (z1 - 4.1f) / t, w.copyOf(), f(180f), 260f + f(80f), f(180f)))
        }
        for (o in thrown) {
            if (!o.still) { o.vy -= G * dt; o.x += o.vx * dt; o.y += o.vy * dt; o.z += o.vz * dt; o.a += o.va * dt
                if (o.y < 0.045f && o.vy < 0f) { o.y = 0.045f; if (o.vy < -1.2f) { o.vy *= -0.26f; o.vx *= 0.4f; o.vz *= 0.4f; o.va *= 0.3f } else { o.still = true; o.a = 84f } } }
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, o.x, o.y, o.z); Matrix.rotateM(m, 0, o.yaw, 0f, 1f, 0f); Matrix.rotateM(m, 0, if (o.still) 84f else o.a, 1f, 0f, 0f)
            put(stemM, m, 0.5f); put(petalM, m, 0.6f).also { it.tint[0] = o.c[0]; it.tint[1] = o.c[1]; it.tint[2] = o.c[2] }
        }
    }

    private fun particles(dt: Float, over: Float) {
        if (over > 0.6f && over < 7f && clock > nextPop) {
            nextPop = clock + 0.05f
            for (k in 0 until 3) { vivid(rnd.nextFloat(), w); sparks.add(Spark(f(2.6f), 4.0f, 0.6f + f(1.6f), f(0.4f), -0.5f, f(0.3f), w.copyOf(), 5f, 0.045f + 0.02f * rnd.nextFloat(), if (k == 0) 4 else 0, f(3f), 3f + f(3f))) }
        }
        val i = sparks.iterator()
        while (i.hasNext()) { val s = i.next(); s.life -= dt; s.a += s.va * dt
            if (s.kind == 0 || s.kind == 4) { if (s.y > 0.02f) { s.vy += (-0.95f - s.vy) * dt * 2f; s.x += (s.vx + 0.35f * sin(s.a * 1.3f)) * dt; s.y += s.vy * dt; s.z += s.vz * dt } } else { s.vy -= (if (s.kind == 3) 1.6f else 0f) * dt; s.x += s.vx * dt; s.y += s.vy * dt; s.z += s.vz * dt }
            if (s.life <= 0f) i.remove() }
        while (sparks.size > 520) sparks.removeAt(0)
    }

    override fun glow() {
        // faisceaux
        beamsBegin()
        val o = ease(curtain) * (0.75f + 0.18f * level + 0.3f * joy)
        for (i in 1 until LAMPS.size) {
            aim(LAMPS[i][0], TY, LAMPS[i][1], i); lampColor(i); val len = 4.6f; val r = len * (if (i <= 3) 0.21f else 0.13f)
            System.arraycopy(gm, 0, m, 0, 16); Matrix.scaleM(m, 0, r, len, r)
            val k = (if (i <= 3) 0.34f else 0.24f) * o * (1f + 0.5f * att[if (i % 2 == 0) Drum.KICK.ordinal else BandPulse.GUITAR]); beam(coneM, m, col[0], col[1], col[2], k)
        }
        // fumée basse, qui rampe sur le plancher et autour de l'estrade
        for (k in 0 until 26) {
            val a = k * 2.399f + clock * 0.05f * (if (k % 2 == 0) 1f else -1f); val r = 1.3f + 1.7f * ((k * 0.618f) % 1f); val x = cos(a) * r * 1.1f; val z = CZ + sin(a) * r * 0.9f
            if (z > 0.7f) continue
            lampColor(1 + k % 3); val al = 0.045f * (0.7f + 0.3f * sin(clock * 0.4f + k)) * ease(curtain)
            sprite(x + 0.3f * sin(clock * 0.21f + k), 0.16f + 0.08f * sin(clock * 0.3f + k * 2f), z, 0.75f + 0.25f * ((k * 0.37f) % 1f), 0.42f + 0.35f * col[0], 0.40f + 0.35f * col[1], 0.52f + 0.35f * col[2], al, 1f, clock * 0.05f + k)
        }
        for (s in sparks) when (s.kind) {
            2 -> sprite(s.x, s.y, s.z, s.s * (1.4f - s.life), s.c[0], s.c[1], s.c[2], min(1f, s.life * 2.2f) * 0.8f, 2f)
            3 -> sprite(s.x, s.y, s.z, s.s, s.c[0] * 0.6f + 0.4f, s.c[1] * 0.6f + 0.4f, s.c[2] * 0.6f + 0.4f, min(1f, s.life * 1.6f), 3f, s.a)
            else -> { val c = cos(s.a); val n = sin(s.a); val c2 = cos(s.a * 0.7f + 1f); val n2 = sin(s.a * 0.7f + 1f); val fl = s.y <= 0.02f; val al = min(1f, s.life)
                if (fl) solid.quad(s.x, 0.012f, s.z, s.s * c2, 0f, s.s * n2, -s.s * n2, 0f, s.s * c2, 0f, 1f, 0f, 0f, 0f, 1f, 1f, s.c[0], s.c[1], s.c[2], al, s.kind.toFloat())
                else solid.quad(s.x, s.y, s.z, s.s * c2, s.s * n2 * c, s.s * n2 * n, -s.s * n2, s.s * c2 * c, s.s * c2 * n, 0f, -n, c, 0f, 0f, 1f, 1f, s.c[0], s.c[1], s.c[2], al, s.kind.toFloat()) }
        }
        drawFx()
    }

    private companion object {
        const val R = 3.05f; const val CZ = -0.35f; const val DZ = -1.42f; const val ARCH = 1.98f; const val TY = 3.42f; const val G = 6.2f; const val FANZ = 3.2f; const val HARE = 3
        /** Hauteur de l'estrade et du pied de l'arche. */
        const val RISE = 0.72f; const val ARCHY = 0.62f
        /** Instrument du lapin : hauteur, avancée, inclinaison (rad). */
        const val IY = 0.50f; const val IZ = 1.12f; const val TILT = 0.50f
        /** Le batteur est à droite de l'axe, l'instrument à vent à gauche, sur une estrade ovale. */
        const val BX = 0.78f; const val KX = -0.93f; const val WIDE = 1.62f
        val STRAP = floatArrayOf(0.17f, 0.14f, 0.20f); val WIRE = floatArrayOf(0.86f, 0.84f, 0.80f)
        val WOOD = floatArrayOf(0.96f, 0.80f, 0.56f); val BLUE = floatArrayOf(0.30f, 0.55f, 0.96f); val RED = floatArrayOf(0.91f, 0.27f, 0.35f)
        /** Projecteurs de la rampe (x, z) ; les trois premiers après la poursuite éclairent vraiment, les autres balaient la fumée. */
        val LAMPS = arrayOf(floatArrayOf(0f, 3.6f), floatArrayOf(-0.95f, 0.62f), floatArrayOf(0f, 0.62f), floatArrayOf(0.95f, 0.62f), floatArrayOf(-1.85f, 0.62f), floatArrayOf(1.85f, 0.62f), floatArrayOf(-3.1f, 0.62f), floatArrayOf(3.1f, 0.62f))
        val FLOWERS = floatArrayOf(0f, 0.92f, 0.08f, 0.13f, 0.75f)
    }
}
