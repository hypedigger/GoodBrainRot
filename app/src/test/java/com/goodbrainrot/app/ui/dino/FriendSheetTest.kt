package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.ui.garden.MB
import com.goodbrainrot.app.ui.garden.SMesh
import com.goodbrainrot.app.ui.toy.ToyShaders
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Pour regarder les amis sans téléphone (scripts/render_friends.py) : les vrais maillages, les vrais os, les vrais nuanceurs. Seulement si le
 * dossier .tmp/friends est là. Chaque ligne de shots.txt : nom espèce tour,hauteur,recul[,hauteur visée] secondes réglage=valeur… (ou act=TOUR, joué jusqu'à cette seconde)
 */
class FriendSheetTest {
    private val b64 = Base64.getEncoder()
    private fun js(a: FloatArray) = a.joinToString(",", "[", "]")
    private fun floats(a: FloatArray): String { val v = ByteBuffer.allocate(a.size * 4).order(ByteOrder.LITTLE_ENDIAN); v.asFloatBuffer().put(a); return b64.encodeToString(v.array()) }
    private fun shorts(a: ShortArray): String { val v = ByteBuffer.allocate(a.size * 2).order(ByteOrder.LITTLE_ENDIAN); v.asShortBuffer().put(a); return b64.encodeToString(v.array()) }

    private fun set(b: DinoBody, k: String, v: List<Float>) { val x = v[0]
        when (k) { "jaw" -> b.jaw = x; "happy" -> b.happy = x; "squint" -> b.squint = x; "drowsy" -> b.drowsy = x; "nod" -> b.nod = x; "tilt" -> b.tilt = x; "lean" -> b.lean = x; "crouch" -> b.crouch = x; "sit" -> b.sit = x; "bow" -> b.bow = x; "lie" -> b.lie = x
            "rear" -> b.rear = x; "swing" -> b.waist = x; "arc" -> b.bow3 = x; "wing" -> b.wing = x; "spread" -> b.spread = x; "tiltbrow" -> b.browTilt = x; "up" -> b.browUp = x; "odd" -> b.browOdd = x; "hop" -> b.hop = x; "ear" -> b.earBack = x; "flap" -> b.flap = x
            "roll" -> b.roll3 = x; "tip" -> b.tip = x; "loose" -> b.loose = x; "curl" -> b.curl = x; "squash" -> b.squash = x; "left" -> for (i in v.indices) b.arm[0][i] = v[i]; "right" -> for (i in v.indices) b.arm[1][i] = v[i]
            "paw" -> b.lift(v[0].toInt(), 1f, v[1], v[2], v[3], v[4]); "speed" -> b.wantSpeed = x; "look" -> { b.lookX = v[0]; b.lookY = v[1]; b.lookZ = v[2] } } }

    @Test fun writesThemForTheViewer() {
        val dir = listOf(File(".tmp/friends"), File("../.tmp/friends")).firstOrNull { it.isDirectory }; assumeTrue(dir != null); val list = File(dir, "shots.txt"); assumeTrue(list.exists())
        val out = StringBuilder("const SHOTS=[\n"); val used = LinkedHashSet<Species>(); val solid = LinkedHashMap<SMesh, String>(); val look = FloatArray(44); val kit = FriendProps(); val stages = HashMap<Species, FriendStage>(); val toys = HashMap<Species, SMesh?>()
        for (line in list.readLines()) { val w = line.trim().split(" ").filter { it.isNotEmpty() }; if (w.size < 4 || line.startsWith("#")) continue
            val s = Species.entries.first { it.key == w[1] }; val cam = w[2].split(",").map { it.toFloat() }; val q = Plan.of(s); used += s; val time = w[3].toFloat(); val b = DinoBody(q, Random(3)); val ks = w.drop(4).map { e -> e.split("=").let { it[0] to it[1] } }
            val a = cam[0] * RAD; val p = cam[1] * RAD; val ty = if (cam.size > 3) cam[3] else 0.42f * q.tall + 0.10f; val eye = floatArrayOf(cam[2] * sin(a) * cos(p), ty + cam[2] * sin(p), cam[2] * cos(a) * cos(p)); val at = floatArrayOf(0f, ty, 0f); val items = StringBuilder()
            val act = ks.firstOrNull { it.first == "act" }?.second
            if (act != null) { // un vrai tour, joué par le vrai esprit jusqu'à cet instant (graine : seed=…)
                val seed = ks.firstOrNull { it.first == "seed" }?.second?.toInt() ?: 1; val m = DinoMind(b, Random(seed), true); m.childX = eye[0]; m.childY = eye[1]; m.childZ = eye[2]; m.roam = 1.2f; m.close = 3.2f; m.lay(0f, 0f); repeat(3) { m.knock() }; repeat(60 * 8) { m.update(1f / 60f) }
                m.call(); repeat(60 * 3) { m.update(1f / 60f) }; m.play(Act.valueOf(act)); var left = (time * 60).toInt(); while (left-- > 0) { m.update(1f / 60f); if (m.mood != Mood.PLAY) { println("${w[0]}: over after ${time - left / 60f} s"); break } }
                for (k in 0..2 step 2) { val d = if (k == 0) b.belly[0] else b.belly[2]; eye[k] += d; at[k] += d }; stages.getOrPut(s) { FriendStage(kit, if (s.egg) null else Crate(q)) }.set(m.acts!!, b, time) { k, f, g -> items.append("{n:'${solid.getOrPut(k) { "s${solid.size}" }}',m:${js(f)},g:1,s:$g},") }
                val toy = m.acts!!.toy; val ball = toys.getOrPut(s) { plaything(MB(), s, true) }; if (toy.size > 0f && ball != null) { val f = FloatArray(16); M4.id(f); M4.move(f, toy.x, toy.y, toy.z); items.append("{n:'${solid.getOrPut(ball) { "s${solid.size}" }}',m:${js(f)},g:1,s:0.3},") }
            } else { b.place(0f, 0f, 0f); b.look = 1f; b.lookX = eye[0]; b.lookY = eye[1]; b.lookZ = eye[2]; for ((k, v) in ks) if (k != "food" && k != "prop") set(b, k, v.split("/").map { it.toFloat() }); repeat((time * 60).toInt()) { b.update(1f / 60f) } }
            ks.firstOrNull { it.first == "food" }?.let { val mb = MB(); meal(mb, s, it.second.toInt()); val f = FloatArray(16); M4.id(f); M4.move(f, 0.62f, 0.55f, 0.55f); items.append("{n:'${solid.getOrPut(mb.build()) { "s${solid.size}" }}',m:${js(f)},g:1,s:0.4},") }
            ks.firstOrNull { it.first == "prop" }?.let { val f = FloatArray(16); M4.id(f); M4.move(f, 0.7f, 0.7f, 0.7f); val v = it.second.split("/"); if (v.size > 1) M4.rx(f, v[1].toFloat()); if (v[0] == "hand") M4.size(f, 0.6f); items.append("{n:'${solid.getOrPut(when (v[0]) { "hand" -> kit.hand; "cloud" -> kit.cloud; "heap" -> kit.heap; "tub" -> kit.tub; else -> kit.foam }) { "s${solid.size}" }}',m:${js(f)},g:1,s:0.5},") }
            faceLook(q, b, look); if (look[36] > 0.02f && b.drowsy == 0f && b.squint == 0f) look[36] = 0f            // (pas de clignement au moment de la photo)
            out.append("{name:'${w[0]}',s:'${s.key}',eye:${js(eye)},at:${js(at)},bones:${js(b.bones)},look:${js(look)},solids:[$items]},\n") }
        out.append("];\nconst KIND={\n")
        for (s in used) { val q = Plan.of(s); val m = DinoMesh.of(s); val o = q.coat; val f = q.face
            fun c(h: Long) = js(floatArrayOf(((h shr 16) and 255) / 255f, ((h shr 8) and 255) / 255f, (h and 255) / 255f))
            println("$s: ${m.v.size / 12} vertices, ${m.ix.size / 3} triangles")
            out.append("${s.key}:{v:'${floats(m.v)}',w:'${floats(m.w)}',i:'${shorts(m.ix)}',furry:${m.furry},spots:${js(FloatArray(56).also { a -> q.spots.copyInto(a) })},dark:${c(q.dark)},light:${c(q.light)},ink:${c(q.ink)},brow:${c(q.brow)}," +
                "coat:${js(if (o == null) FloatArray(4) else floatArrayOf(o.long, o.fine, 0f, o.lay))},mark:${c(o?.mark ?: 0)},trimA:${c(o?.trimA ?: 0)},trimB:${c(o?.trimB ?: 0)},muzzle:${js(if (o == null) FloatArray(4) else floatArrayOf(0f, f.mouth[1] + 0.06f, f.nose[2] - 0.12f, f.lip))}},\n") }
        out.append("};\nconst MESH={\n"); val room = DinoRoom(); for ((m, n) in solid + mapOf(room.floor to "floor", room.felt to "felt")) out.append("$n:{v:'${floats(m.v)}',i:'${shorts(m.ix)}'},\n")
        out.append("};\n"); fun src(n: String, s: String) = out.append("const $n=`${s.trim()}`;\n")
        src("LIT_VS", ToyShaders.skin(ToyShaders.LIT_VS)); src("LIT_FS", ToyShaders.skin(ToyShaders.LIT_FS)); src("DEPTH_VS", ToyShaders.skin(ToyShaders.DEPTH_VS)); src("DEPTH_FS", ToyShaders.DEPTH_FS)
        File(dir, "data.js").writeText(out.toString())
    }
}
