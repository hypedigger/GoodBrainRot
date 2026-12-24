package com.goodbrainrot.app.ui.mirror

import android.content.Context
import org.tensorflow.lite.Interpreter
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Lit un visage dans une image, sur l'appareil : LiteRT seul (le moteur de calcul) et trois petits modèles rangés dans l'appli.
 * À utiliser d'un seul fil. [read] renvoie faux quand il n'y a personne.
 */
internal class FaceReader(context: Context) {
    private class Net(ctx: Context, name: String) {
        val run: Interpreter
        val input: ByteBuffer; private val inFloats: FloatBuffer
        private val outs = HashMap<Int, Any>(); val shapes: List<IntArray>
        init {
            val b = ctx.assets.open("face/$name.tflite").use { it.readBytes() }
            val model = ByteBuffer.allocateDirect(b.size).order(ByteOrder.nativeOrder()); model.put(b); model.rewind()
            run = Interpreter(model, Interpreter.Options().setNumThreads(2))
            val s = run.getInputTensor(0).shape(); if (s[0] != 1) { s[0] = 1; run.resizeInput(0, s) }
            run.allocateTensors()
            input = buffer(run.getInputTensor(0).numBytes()); inFloats = input.asFloatBuffer()
            shapes = List(run.outputTensorCount) { run.getOutputTensor(it).shape() }
            for (i in shapes.indices) outs[i] = buffer(run.getOutputTensor(i).numBytes())
        }
        private fun buffer(n: Int) = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
        fun go(x: FloatArray) { inFloats.rewind(); inFloats.put(x); input.rewind(); for (o in outs.values) (o as ByteBuffer).rewind(); run.runForMultipleInputsOutputs(arrayOf(input), outs) }
        fun get(i: Int, to: FloatArray) { val b = outs[i] as ByteBuffer; b.rewind(); b.asFloatBuffer().get(to) }
        /** Seule sortie de cette taille et de ce nombre de dimensions (les noms changent d'une version du modèle à l'autre). */
        fun which(size: Int, dims: Int = 0) = shapes.indices.first { i -> shapes[i].fold(1) { a, b -> a * b } == size && (dims == 0 || shapes[i].size == dims) }
        fun wipe() { inFloats.rewind(); while (inFloats.hasRemaining()) inFloats.put(0f) }
    }

    private val finder = Net(context, "detector"); private val points = Net(context, "landmarks"); private val looks = Net(context, "expressions")
    private val oBox = finder.which(FaceMath.BOXES * 16); private val oScore = finder.which(FaceMath.BOXES)
    private val oPts = points.which(FaceMath.POINTS * 3); private val oHere = points.which(1, 4); private val oTongue = points.which(1, 2)
    private val small = FloatArray(FaceMath.FIND * FaceMath.FIND * 3); private val big = FloatArray(FaceMath.READ * FaceMath.READ * 3)
    private val boxes = FloatArray(FaceMath.BOXES * 16); private val scores = FloatArray(FaceMath.BOXES)
    private val raw = FloatArray(FaceMath.POINTS * 3); private val pts = FloatArray(FaceMath.POINTS * 2); private val sub = FloatArray(FaceMath.SUBSET.size * 2)
    private val e = FloatArray(52); private val one = FloatArray(1); private val m = FloatArray(6)
    private val box = FaceBox(); private val next = FaceBox(); private var tracking = false; private var last = 0L
    val mood = FaceMood()
    /** Durée du dernier calcul (ms). */
    var cost = 0f; private set

    fun read(f: Frame): Boolean {
        val t0 = System.nanoTime(); val dt = if (last == 0L) 0.033f else ((t0 - last) / 1e9f).coerceIn(0.005f, 0.2f); last = t0
        val w = f.upW; val h = f.upH
        if (!tracking) {
            FaceMath.whole(w, h, box); FaceMath.crop(box, FaceMath.FIND, m); f.sample(m, FaceMath.FIND, small, 1f / 127.5f, -1f)
            finder.go(small); finder.get(oBox, boxes); finder.get(oScore, scores)
            if (!FaceMath.find(boxes, scores, w, h, next)) { cost = (System.nanoTime() - t0) / 1e6f; return false }
        }
        box.cx = next.cx; box.cy = next.cy; box.size = next.size; box.angle = next.angle
        FaceMath.crop(box, FaceMath.READ, m); f.sample(m, FaceMath.READ, big, 1f / 255f, 0f)
        points.go(big); points.get(oHere, one); val here = FaceMath.sigmoid(one[0])
        tracking = here > 0.5f
        if (tracking) {
            points.get(oPts, raw); points.get(oTongue, one)
            FaceMath.project(raw, m, pts); FaceMath.follow(pts, next)
            for ((i, k) in FaceMath.SUBSET.withIndex()) { sub[i * 2] = pts[k * 2]; sub[i * 2 + 1] = pts[k * 2 + 1] }
            looks.go(sub); looks.get(0, e)
            mood.read(raw, e, one[0], next, w, h, dt)
        }
        cost = (System.nanoTime() - t0) / 1e6f
        return tracking
    }

    /** Efface tout ce qui vient de la caméra, puis libère les modèles. */
    fun close() {
        small.fill(0f); big.fill(0f); raw.fill(0f); pts.fill(0f); sub.fill(0f)
        for (n in listOf(finder, points, looks)) { n.wipe(); n.run.close() }
    }
}
