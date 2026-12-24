package com.goodbrainrot.app.ui.party

import com.goodbrainrot.app.ui.mascot.Mascot
import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.ToySink

/** Un dessin qui ne dessine rien, pour essayer une scène sans écran. */
internal object NoSink : ToySink {
    override fun program(kind: Int) = Unit
    override fun mat(name: String, m: FloatArray) = Unit
    override fun vec(name: String, x: Float, y: Float, z: Float, w: Float) = Unit
    override fun palette(p: FloatArray) = Unit
    override fun draw(mesh: String) = Unit
    override fun sprites(v: FloatArray, n: Int) = Unit
    override fun has(t: Toy) = true
    override fun ready(c: Mascot, fine: Boolean) = true
    override fun sharp() = true
}
