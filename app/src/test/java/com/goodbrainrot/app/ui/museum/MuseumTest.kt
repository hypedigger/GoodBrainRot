package com.goodbrainrot.app.ui.museum

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Le musée vivant : des modèles entiers, des pieds qui ne glissent pas, une galerie où personne ne se touche. */
class MuseumTest {
    private fun model(k: Kind) = Model(File("src/main/assets/museum/${k.id}.mus").readBytes())

    @Test fun everyModelIsWhole() {
        for (k in Kind.entries) { val m = model(k)
            assertTrue("${k.id} bones", m.nb in 1..MuseumShaders.MAX_BONES); assertTrue("${k.id} root", m.bone("root") >= 0)
            for (b in 0 until m.nb) assertTrue("${k.id} parents first", m.parent[b] < b)
            assertTrue("${k.id} light enough", m.nv in 100..60000); assertTrue(File("src/main/assets/museum/${k.id}_c.webp").exists())
            if (!k.people) { assertTrue("${k.id} head", m.bone("head") >= 0); assertEquals("${k.id} eyes", 2, m.eyes) }
        }
    }
    /** Les yeux sont dans la tête, de part et d'autre, à fleur de peau. */
    @Test fun eyesAreInTheHead() {
        for (k in Kind.ANIMALS) { val m = model(k); val r = Rig(m); r.rest(); r.solve(); val head = FloatArray(3); r.pivotAt(m.bone("head"), head); val size = Life(m, k.manner).size
            for (e in 0 until m.eyes) { val x = m.eyeC[e * 4]; val y = m.eyeC[e * 4 + 1]; val z = m.eyeC[e * 4 + 2]
                assertTrue("${k.id} eye far from the head", hypot(hypot(x - head[0], y - head[1]), z - head[2]) < size * 0.25f)
                var gap = 1e9f; for (v in 0 until m.nv) gap = minOf(gap, hypot(hypot(m.at(v, 0) - x, m.at(v, 1) - y), m.at(v, 2) - z)); assertTrue("${k.id} eye off the skin: $gap", gap < m.eyeC[e * 4 + 3] * 1.3f) } }
    }
    /** Chaque os répond à une phrase : on ne touche jamais dans le vide. */
    @Test fun everyBoneTellsSomething() {
        for (k in Kind.ANIMALS) { val m = model(k); assertEquals("${k.id} last part takes the rest", "", k.parts.last().bones.last())
            val names = (0 until m.nb).map { m.names[it] }; val used = names.mapNotNull { n -> k.parts.firstOrNull { p -> p.bones.any { n.startsWith(it) } } }.toSet(); assertEquals("${k.id}: every part can be touched", k.parts.size, used.size); assertEquals("${k.id}: one sentence per part", k.parts.size, k.parts.map { it.say }.toSet().size) }
    }
    /** Un pied posé ne bouge plus, et ne s'enfonce pas. */
    @Test fun feetStayPut() {
        for (k in Kind.ANIMALS) { val m = model(k); val l = Life(m, k.manner, 3); if (l.legCount == 0) continue
            val a = FloatArray(3); val was = Array(l.legCount) { FloatArray(3) }; val down = BooleanArray(l.legCount); var walked = 0f
            for (i in 0 until l.legCount) l.footAt(i, was[i])
            l.stroll(k.manner.stride * 3)
            repeat(1500) { l.step(1 / 60f); walked = maxOf(walked, l.speed); for (i in 0 until l.legCount) { l.footAt(i, a); if (down[i] && l.planted(i)) assertTrue("${k.id} foot $i slides", hypot(a[0] - was[i][0], a[2] - was[i][2]) < 1e-4f && abs(a[1] - was[i][1]) < 1e-3f); down[i] = l.planted(i); a.copyInto(was[i]) } }
            assertTrue("${k.id} walks", walked > 0.5f * k.manner.speed) }
    }
    /** Aucune pose folle : tout os reste près du corps, quel que soit le geste. */
    @Test fun gesturesStaySane() {
        for (k in Kind.ANIMALS) for (g in Act.entries) { val m = model(k); val l = Life(m, k.manner, 5); l.stand(0f, 0f, 0f); l.play(g); val p = FloatArray(3)
            repeat(300) { l.step(1 / 60f); for (b in 0 until m.nb) { l.rig.pivotAt(b, p); assertTrue("${k.id} $g ${m.names[b]}", p.all { it.isFinite() && abs(it) < l.size * 1.7f }) } }
            assertFalse("${k.id} $g ends", l.calling) }
    }
    /** La photo de groupe : personne ne touche personne, tout le monde est dans l'image, et un écran debout empile plus de rangs. */
    @Test fun nobodyOverlaps() {
        val all = Kind.entries.map { Guest(it, model(it), null, null) }; var upright = 0; var lying = 0
        for (shape in floatArrayOf(0.7f, 1f, 2.6f)) for (k in listOf<Kind?>(null) + Kind.ANIMALS) { val s = if (k == null) all else all.filter { it.kind == k || it.kind.people }; Lineup.set(s, shape)
            fun long(g: Guest) = if (g.kind == Kind.CHILD) g.life.wide / 2 else g.life.half
            fun side(g: Guest) = if (g.kind == Kind.CHILD) 0.3f else g.life.wide / 2
            for (a in s) { assertTrue("${k?.id} ${a.kind.id} in", abs(a.x) + long(a) <= Lineup.wide / 2 + 1e-2f)
                for (b in s) if (a !== b) assertTrue("${k?.id}: ${a.kind.id} / ${b.kind.id}", abs(a.x - b.x) >= long(a) + long(b) - 1e-3f || abs(a.z - b.z) >= side(a) + side(b) - 1e-3f) }
            if (k == null) { if (shape < 0.8f) upright = Lineup.rows; if (shape > 2f) lying = Lineup.rows; println("rows $shape: ${Lineup.rows} ${Lineup.wide} x ${Lineup.high} deep ${Lineup.deep}") } }
        assertTrue("$upright > $lying", upright > lying)
    }
    /** Les vraies tailles, en mètres, d'après les fiches des musées et des zoos : une erreur d'échelle ne passe pas. */
    @Test fun trueSizes() {
        fun box(k: Kind) = Life(model(k), k.manner).let { Triple(it.height, it.half * 2, it.wide) }
        fun high(k: Kind, a: Float, b: Float) = assertTrue("${k.id} height ${box(k).first}", box(k).first in a..b)
        fun long(k: Kind, a: Float, b: Float) = assertTrue("${k.id} length ${box(k).second}", box(k).second in a..b)
        high(Kind.CHILD, 1.12f, 1.20f); long(Kind.CAR, 3.8f, 4.2f)
        high(Kind.ELEPHANT, 3.2f, 3.7f); high(Kind.GIRAFFE, 4.8f, 5.6f); high(Kind.LION, 1.2f, 1.7f); high(Kind.TIGER, 1.2f, 1.5f); high(Kind.BEAR, 1.4f, 1.8f); high(Kind.HORSE, 2.0f, 2.4f); high(Kind.PENGUIN, 1.1f, 1.22f)
        long(Kind.CROCODILE, 4.2f, 5.2f); long(Kind.HUMPBACK, 13f, 16f); long(Kind.SHARK, 4.5f, 5.1f); long(Kind.TURTLE, 1.0f, 1.4f); long(Kind.TREX, 12f, 12.6f); high(Kind.BRACHIO, 12.5f, 13.4f)
        assertTrue("eagle wings", box(Kind.EAGLE).third in 2.0f..2.4f)
    }
    /** Sous tous les angles, debout comme couché, l'animal tient dans l'image. */
    @Test fun everyoneFitsThePicture() {
        for (k in Kind.ANIMALS) { val l = Life(model(k), k.manner)
            for (w in floatArrayOf(0.16f, 0.30f, 0.60f)) for (i in 0..24) { val yaw = i * 0.2618f; Framing.fit(yaw, l.half, l.wide, l.height, w, 0.25f); val d = Framing.dist
                for (n in 0 until 24) { val a = n * 0.2618f; val z = l.half * cos(a) - Framing.shift; val x = l.wide / 2 * sin(a)
                    val depth = d - z * cos(yaw) - x * sin(yaw); val side = abs(x * cos(yaw) - z * sin(yaw)); assertTrue("${k.id} yaw $yaw behind", depth > 0f); assertTrue("${k.id} yaw $yaw w $w: ${side / depth}", side / depth < w * 1.08f) } } }
    }
    /** Chacun a sa salle, et l'image de cette salle est là. */
    @Test fun everyoneHasAPlace() {
        for (k in Kind.entries) { val p = k.place; for (f in listOf("mus", "c.webp") + if (k.relief > 0f) listOf("n.webp") else emptyList()) { val n = if (f == "mus") "${k.id}.mus" else "${k.id}_$f"; assertTrue(n, File("src/main/assets/museum/$n").exists()) }; assertTrue(p.pano, File("src/main/assets/museum/${p.pano}.webp").exists()); p.ground?.let { assertTrue(it, File("src/main/assets/museum/$it.webp").exists()) }; k.skin?.let { assertTrue(it.id, File("src/main/assets/museum/s_${it.id}.webp").exists()) } }
    }
}
