package com.goodbrainrot.app.ui.forest

import android.opengl.GLES20
import com.goodbrainrot.app.ui.toy.ToyProg
import com.goodbrainrot.app.ui.toy.ToyShaders

/** Les animaux de l'image : leurs os sont recopiés à l'ajout, puis dessinés dans la carte d'ombre, à nu, et en couches de poils. */
internal class Beasts {
    private class One { lateinit var mesh: PeltMesh; var n: Beast? = null; val bones = FloatArray(Bone.COUNT * 16); var count = 0; val tint = floatArrayOf(1f, 1f, 1f, 1f); val gaze = FloatArray(4); val lids = FloatArray(4); val jaw = FloatArray(2); val brows = FloatArray(2); val drag = FloatArray(4); var shells = 1f }
    private val list = ArrayList<One>(); private var used = 0
    /** Couches de poils : la première chose à céder quand le téléphone peine. */
    var layers = 14
    fun clear() { used = 0 }
    private fun next(m: PeltMesh, tint: FloatArray?, alpha: Float): One { if (used == list.size) list.add(One()); val o = list[used++]; o.mesh = m; for (k in 0..2) o.tint[k] = tint?.get(k) ?: 1f; o.tint[3] = alpha; return o }
    fun add(r: Rig, n: Beast, tint: FloatArray?, alpha: Float, share: Float = 1f) {
        val o = next(n.mesh, tint, alpha); o.n = n; o.count = Bone.COUNT; System.arraycopy(r.bones, 0, o.bones, 0, r.bones.size); System.arraycopy(r.gaze, 0, o.gaze, 0, 4); System.arraycopy(r.lids, 0, o.lids, 0, 4); System.arraycopy(r.jaw, 0, o.jaw, 0, 2); System.arraycopy(r.brows, 0, o.brows, 0, 2); System.arraycopy(r.drag, 0, o.drag, 0, 4); o.shells = share
        if (r.armed) { val w = next(n.weapon.mesh, tint, alpha); w.n = null; w.count = 4; System.arraycopy(r.grip, 0, w.bones, 0, 64) }
    }
    private fun bones(p: ToyProg, o: One) = GLES20.glUniformMatrix4fv(p.u("uBone"), o.count, false, o.bones, 0)

    fun shadows(p: ToyProg, sunVP: FloatArray, gen: Int) {
        if (used == 0) return
        p.use(); GLES20.glUniformMatrix4fv(p.u("uVP"), 1, false, sunVP, 0)
        for (i in 0 until used) { val o = list[i]; if (o.tint[3] < 0.6f || o.shells < 1f) continue; bones(p, o); o.mesh.bind(gen); o.mesh.draw() }
    }

    /** [lights] règle la lumière commune d'un programme (voir ToyScene.lights). */
    fun draw(worn: ToyProg, hide: ToyProg, shell: ToyProg, gen: Int, solid: Boolean, lights: (ToyProg) -> Unit) {
        if ((0 until used).none { (list[it].tint[3] >= 0.99f) == solid }) return
        if (solid) fur(shell, gen, true, lights)
        for (skin in arrayOf(hide, worn)) { lights(skin); GLES20.glUniform1i(skin.u("uFur"), 2)
        for (i in 0 until used) { val o = list[i]; if ((o.tint[3] >= 0.99f) != solid) continue; bones(skin, o); look(skin, o); GLES20.glUniform4f(skin.u("uDrag"), 0f, 0f, 0f, 1f)
            if (o.tint[3] < 0.99f) { GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFuncSeparate(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA, GLES20.GL_ZERO, GLES20.GL_ONE) } else GLES20.glColorMask(true, true, true, false)
            o.mesh.bind(gen); if (skin === hide) o.mesh.hide() else o.mesh.worn(); GLES20.glDisable(GLES20.GL_BLEND) } }
        GLES20.glColorMask(true, true, true, true); GLES20.glDisableVertexAttribArray(5); GLES20.glDisableVertexAttribArray(6)
        if (!solid) fur(shell, gen, false, lights)
    }
    /** Les couches, de la pointe vers la racine : ce que les premières cachent n'est plus calculé. La part de chaque poil dans le pixel choisit les échantillons, sans rien trier. */
    private fun fur(shell: ToyProg, gen: Int, solid: Boolean, lights: (ToyProg) -> Unit) {
        lights(shell); GLES20.glUniform1i(shell.u("uFur"), 2); GLES20.glColorMask(true, true, true, false); GLES20.glEnable(GLES20.GL_SAMPLE_ALPHA_TO_COVERAGE); GLES20.glEnable(GLES20.GL_CULL_FACE)
        for (i in 0 until used) { val o = list[i]; val n = o.n ?: continue; if ((o.tint[3] >= 0.99f) != solid) continue; val k = maxOf(if (o.shells < 1f) 3 else 1, (layers * o.shells).toInt()); bones(shell, o); GLES20.glUniform4fv(shell.u("uTint"), 1, o.tint, 0); GLES20.glUniform4fv(shell.u("uDrag"), 1, o.drag, 0); GLES20.glUniform1f(shell.u("uFine"), n.a.fine)
            brow(shell, o, n); o.mesh.bind(gen); val half = maxOf(if (k < 3) k else 3, (k * 0.55f).toInt()); GLES20.glUniform1f(shell.u("uShells"), k.toFloat()); o.mesh.shells(k, false); GLES20.glUniform1f(shell.u("uShells"), half.toFloat()); o.mesh.shells(half, true) }
        GLES20.glDisable(GLES20.GL_CULL_FACE); GLES20.glDisable(GLES20.GL_SAMPLE_ALPHA_TO_COVERAGE); GLES20.glColorMask(true, true, true, true); GLES20.glDisableVertexAttribArray(5); GLES20.glDisableVertexAttribArray(6)
    }
    private fun brow(p: ToyProg, o: One, n: Beast) { GLES20.glUniform4fv(p.u("uBrow"), 1, n.a.brow, 0); GLES20.glUniform2f(p.u("uBrowAt"), o.brows[0], o.brows[1]) }
    private fun look(p: ToyProg, o: One) {
        GLES20.glUniform4fv(p.u("uTint"), 1, o.tint, 0); val n = o.n; if (n == null) { GLES20.glUniform4f(p.u("uMouth2"), 0f, 0f, 0f, 0f); return }
        val a = n.a; brow(p, o, n); GLES20.glUniform4fv(p.u("uEyeAt"), 1, a.eye, 0); GLES20.glUniform4fv(p.u("uEyeDir"), 1, a.look, 0); GLES20.glUniform4fv(p.u("uGaze"), 1, o.gaze, 0); GLES20.glUniform4fv(p.u("uLid"), 1, o.lids, 0); GLES20.glUniform3fv(p.u("uIris"), 1, a.irisCol, 0); GLES20.glUniform3fv(p.u("uLidCol"), 1, n.lid, 0)
        GLES20.glUniform4fv(p.u("uMouth"), 1, a.mouth, 0); GLES20.glUniform4f(p.u("uMouth2"), o.jaw[0], a.gape[0], a.gape[1], if (a.beak) 0f else 1f)
    }
    companion object {
        /** Programmes, dans l'ordre : ombre, peau, couches. */
        val SOURCES = listOf(ForestShaders.PELT_DEPTH to ToyShaders.DEPTH_FS, ForestShaders.peltVs(false) to ForestShaders.PELT_FS, ForestShaders.peltVs(true) to ForestShaders.SHELL_FS)
    }
}
