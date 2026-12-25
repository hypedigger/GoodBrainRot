package com.goodbrainrot.app.ui.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class LabMagnetTest {
    private val dt = 1f / 60f
    private fun piece(m: Matter, x: Float = 0.36f) = Piece(m, x, 0f, 0.3f, 0.05f, Q.euler(0f, -1.5708f))
    /** L'aimant, immobile en (0, h, 0), pendant [t] secondes ; vrai si la pièce est arrivée au contact. */
    private fun under(p: Piece, h: Float, t: Float = 1.5f): Boolean { var k = 0f; while (k < t) { if (p.drawn(0f, h, 0f, dt)) return true; if (!p.matter.magnetic) p.still(); p.settle(dt); k += dt }; return false }

    @Test fun onlyIronIsMagnetic() { for (m in Matter.entries) assertEquals(m == Matter.IRON, m.magnetic) }
    @Test fun ironJumpsWhenThePoleIsJustAbove() = assertTrue(under(piece(Matter.IRON), 0.34f))
    @Test fun ironStaysWhenTheMagnetIsFar() { val p = piece(Matter.IRON); assertFalse(under(p, 1.2f)); assertEquals(Piece.At.BENCH, p.at); assertEquals(0.36f, p.x, 0.01f) }
    @Test fun othersNeverMove() { for (m in Matter.entries.filter { it != Matter.IRON }) { val p = piece(m); assertFalse(under(p, 0.2f)); assertEquals(Piece.At.BENCH, p.at); assertEquals(0.36f, p.x, 1e-4f) } }
    @Test fun ironSlidesTowardsTheMagnetBeforeJumping() { val p = piece(Matter.IRON, 0.98f); val x = p.x; for (i in 0 until 12) if (p.drawn(0f, 0.30f, 0f, dt)) break; assertTrue(p.x < x) }
    @Test fun pullFallsVeryFast() { val o = FloatArray(3); Magnet.pull(0.36f, -0.4f, 0f, o); val a = o[1]; Magnet.pull(0.36f, -0.8f, 0f, o); assertTrue(a > 12f * o[1]) }
    @Test fun fieldGoesFromOnePoleToTheOther() { val o = FloatArray(3); Magnet.field(0f, 0f, 0f, o); assertTrue(o[0] > 0f); assertEquals(0f, o[2], 1e-5f); Magnet.field(0f, -0.4f, 0.3f, o); assertTrue(o[0] > 0f); assertEquals(0f, o[2], 1e-5f) }
    /** En suivant le champ, on reste sur la même ligne : c'est elle que la limaille dessine. */
    @Test fun lineKeepsItsValueAlongTheField() { var x = -0.1f; var z = 0.5f; val o = FloatArray(3); val c = Magnet.line(x, 0f, z); for (i in 0 until 200) { Magnet.field(x, 0f, z, o); val l = 0.002f / sqrt(o[0] * o[0] + o[2] * o[2]); x += o[0] * l; z += o[2] * l }; assertTrue(abs(x) > 0.1f); assertEquals(c, Magnet.line(x, 0f, z), 0.03f) }
    @Test fun droppedPieceComesHome() { val p = piece(Matter.IRON); p.stick(1, 1, null); for (i in 0 until 60) p.hang(-1f, 1.2f, -0.8f, 0f, 0f, dt); assertTrue(p.y < 1.2f); p.drop(); for (i in 0 until 180) p.settle(dt); assertEquals(Piece.At.BENCH, p.at); assertEquals(p.hx, p.x, 0.03f); assertEquals(p.hz, p.z, 0.03f); assertEquals(p.rest, p.y, 0.01f) }
    @Test fun hangingPieceIsUprightUnderThePole() { val p = piece(Matter.IRON); p.stick(1, 1, null); for (i in 0 until 120) p.hang(0f, 1.5f, 0f, 0f, 0f, dt); assertTrue(p.endY < 1.05f); assertTrue(abs(p.endX) < 0.15f) }
    @Test fun turnsKeepUnitLength() { val q = Q.euler(0.4f); val to = Q.euler(2f, 1f, 0.5f); for (i in 0 until 50) Q.turn(q, to, 0.2f); assertEquals(1f, q.map { it * it }.sum(), 1e-3f); for (i in 0..3) assertEquals(abs(to[i]), abs(q[i]), 0.01f) }
    @Test fun filingsLineUpThenShakeFlat() {
        val f = Filings(900, 2.9f, 1.1f); for (i in 0 until 300) f.step(0f, 0.3f, 0f, dt); assertTrue(f.drawn > 0.7f); val o = FloatArray(3); var good = 0; var n = 0
        for (i in 0 until f.n) { Magnet.field(f.x[i], -0.3f, f.z[i], o); val h = sqrt(o[0] * o[0] + o[2] * o[2]); if (h < 0.8f) continue; n++; val l = sqrt(f.dx[i] * f.dx[i] + f.dz[i] * f.dz[i]); if (abs(o[0] * f.dx[i] + o[2] * f.dz[i]) > 0.94f * h * l) good++ }; assertTrue(n > 200); assertTrue(good > 0.9f * n)
        for (i in 0 until f.n) { assertTrue(abs(f.x[i]) <= 1.4501f); assertTrue(abs(f.z[i]) <= 0.5501f) }; f.shake(); for (i in 0 until 60) f.step(9f, 9f, 9f, dt); assertEquals(0f, f.drawn, 0f)
    }
    @Test fun filingsKeepTheirDrawingWhenTheMagnetLeaves() { val f = Filings(300, 2.9f, 1.1f); for (i in 0 until 200) f.step(0f, 0.3f, 0f, dt); val x = f.x.clone(); assertFalse(f.step(0f, 3f, 0f, dt)); assertTrue(x.contentEquals(f.x)) }
}
