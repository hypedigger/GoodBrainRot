package com.goodbrainrot.app.ui.mirror

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class FaceMathTest {
    /** Une image dont la luminosité dit la position : clair en haut à gauche de l'image REDRESSÉE. */
    private fun frame(turn: Int): Frame {
        val f = Frame(); f.size(64, 48); f.turn = turn; f.u.fill(128.toByte()); f.v.fill(128.toByte())
        for (sy in 0 until 48) for (sx in 0 until 64) {
            // capteur → redressée, dans le sens des aiguilles
            val (x, y) = when (turn) { 90 -> 47 - sy to sx; 180 -> 63 - sx to 47 - sy; 270 -> sy to 63 - sx; else -> sx to sy }
            f.y[sy * 64 + sx] = (x + 2 * y).toByte()
        }
        return f
    }

    @Test fun theFrameIsReadUprightWhateverTheRotation() {
        for (turn in intArrayOf(0, 90, 180, 270)) {
            val f = frame(turn); assertEquals(if (turn % 180 == 0) 64 else 48, f.upW)
            val out = FloatArray(16 * 16 * 3); f.sample(floatArrayOf(2f, 0f, 5f, 0f, 2f, 4f), 16, out, 1f, 0f)
            for ((i, j) in listOf(0 to 0, 9 to 3, 15 to 15)) assertEquals("$turn $i $j", (2 * i + 5) + 2f * (2 * j + 4), out[(j * 16 + i) * 3], 0.01f)
        }
    }

    @Test fun outsideTheImageIsBlack() { val out = FloatArray(4 * 4 * 3); frame(0).sample(floatArrayOf(1f, 0f, -50f, 0f, 1f, 0f), 4, out, 1f / 127.5f, -1f); assertTrue(out.all { it == -1f }) }

    @Test fun coloursAreRight() {
        val f = Frame(); f.size(8, 8); f.y.fill(76); f.u.fill(85); f.v.fill(255.toByte())            // rouge pur
        val out = FloatArray(3); f.sample(floatArrayOf(1f, 0f, 3f, 0f, 1f, 3f), 1, out, 1f, 0f)
        assertTrue(out.joinToString(), out[0] > 250f && out[1] < 6f && out[2] < 6f)
    }

    @Test fun aTiltedCropGoesThereAndBack() {
        val b = FaceBox().apply { cx = 200f; cy = 150f; size = 100f; angle = 0.5f }; val m = FloatArray(6); FaceMath.crop(b, 256, m)
        val raw = FloatArray(FaceMath.POINTS * 3) { if (it % 3 == 2) 0f else 128f }; val pts = FloatArray(FaceMath.POINTS * 2); FaceMath.project(raw, m, pts)
        assertEquals(200f, pts[0], 0.01f); assertEquals(150f, pts[1], 0.01f)
    }

    @Test fun theDetectorBoxIsDecoded() {
        val boxes = FloatArray(FaceMath.BOXES * 16); val scores = FloatArray(FaceMath.BOXES) { -9f }; val out = FaceBox()
        assertFalse(FaceMath.find(boxes, scores, 480, 640, out))
        // case (8, 8) de la grille 16 × 16 : centre à 0,53125
        val i = (8 * 16 + 8) * 2; scores[i] = 3f; boxes[i * 16 + 2] = 32f; boxes[i * 16 + 3] = 32f; boxes[i * 16 + 4] = -8f; boxes[i * 16 + 6] = 8f
        assertTrue(FaceMath.find(boxes, scores, 480, 640, out))
        assertEquals(240f + 0.03125f * 640f, out.cx, 0.1f); assertEquals(320f + 0.03125f * 640f, out.cy, 0.1f); assertEquals(240f, out.size, 0.1f); assertEquals(0f, out.angle, 1e-4f)
    }

    /** Un visage de face, en points : les seuls qui comptent pour l'expression. */
    private fun face(open: Float = 0f, turnZ: Float = 0f) = FloatArray(FaceMath.POINTS * 3).also { r ->
        fun p(i: Int, x: Float, y: Float, z: Float) { r[i * 3] = x; r[i * 3 + 1] = y; r[i * 3 + 2] = z }
        p(234, 50f, 128f, 60f - turnZ); p(454, 206f, 128f, 60f + turnZ); p(10, 128f, 40f, 0f); p(152, 128f, 220f, 18f); p(13, 128f, 170f, -20f); p(14, 128f, 171f + open, -20f)
    }
    private val box = FaceBox().apply { cx = 120f; cy = 240f; size = 200f }

    @Test fun itIsAMirror() {
        val m = FaceMood(); val e = FloatArray(52); e[9] = 0.8f                      // l'œil GAUCHE de l'enfant se ferme
        m.read(face(turnZ = 40f), e, 0f, box, 480, 640, 0.03f)
        assertTrue(m.now[FaceMood.BLINK_L] > 0.9f && m.now[FaceMood.BLINK_R] < 0.1f)
        assertTrue("tournée vers la droite de l'image : vers la gauche de l'écran", m.now[FaceMood.YAW] < -0.3f)
        assertTrue("à gauche dans l'image : à droite dans le miroir", m.now[FaceMood.X] > 0.4f)
    }

    @Test fun mouthTongueAndRestFace() {
        val m = FaceMood(); val e = FloatArray(52)
        m.read(face(), e, 0f, box, 480, 640, 0.03f); assertTrue(m.now[FaceMood.OPEN] < 0.02f && m.now[FaceMood.TONGUE] == 0f)
        m.read(face(open = 50f), e, 0.95f, box, 480, 640, 0.03f); assertTrue(m.now[FaceMood.OPEN] > 0.9f && m.now[FaceMood.TONGUE] > 0.9f)
        // des yeux naturellement mi-clos deviennent le repos, un vrai clignement se voit toujours
        e[9] = 0.35f; e[10] = 0.35f; repeat(3000) { m.read(face(), e, 0f, box, 480, 640, 0.033f) }
        assertTrue("${m.now[FaceMood.BLINK_L]}", m.now[FaceMood.BLINK_L] < 0.1f); e[9] = 0.9f; e[10] = 0.9f; m.read(face(), e, 0f, box, 480, 640, 0.033f); assertTrue(m.now[FaceMood.BLINK_L] > 0.8f)
        for (x in m.now) assertTrue(x.isFinite() && abs(x) < 10f)
    }

    @Test fun followingStaysOnTheFace() {
        val pts = FloatArray(FaceMath.POINTS * 2) { if (it % 2 == 0) 100f + (it / 2) % 50 else 200f + (it / 2) % 60 }
        pts[33 * 2] = 100f; pts[33 * 2 + 1] = 220f; pts[263 * 2] = 149f; pts[263 * 2 + 1] = 220f
        val b = FaceBox(); FaceMath.follow(pts, b); assertEquals(124.5f, b.cx, 1f); assertEquals(229.5f, b.cy, 1f); assertEquals(88.5f, b.size, 1f)
    }
}
