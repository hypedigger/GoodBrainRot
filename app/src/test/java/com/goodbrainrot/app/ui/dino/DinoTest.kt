package com.goodbrainrot.app.ui.dino

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Un ami à la maison : pieds qui ne glissent pas, peau bien tenue, déplacement retrouvé dans l'image du sol, histoires. */
class DinoTest {
    @Test fun a_planted_foot_never_moves() {
        for (s in Species.entries) {
            val b = DinoBody(Plan.of(s), Random(1)); b.place(0f, 0f, 0f); val at = Array(4) { floatArrayOf(b.feet[it].x, b.feet[it].z, 1f) }; var steps = 0; b.onStep = { _, _, _ -> steps++ }; val p = FloatArray(3); val q = FloatArray(3)
            for (f in 0 until 1200) {
                b.wantSpeed = if (f < 900) 0.9f else 0f; if (f < 900) b.wantYaw = 70f * sin(f * 0.008f); b.update(1f / 60f)
                var down = 0
                for (i in 0..3) { val k = b.feet[i]; if (b.plan.rig.biped && k.front) continue          // des ailerons, pas des pattes
                    if (k.down) { down++; if (at[i][2] > 0f) assertTrue("$s foot $i slid", abs(k.x - at[i][0]) + abs(k.z - at[i][1]) < 1e-5f); at[i][0] = k.x; at[i][1] = k.z; at[i][2] = 1f } else at[i][2] = -1f
                    // la patte atteint son pied : la cheville du tibia est celle du pied
                    val r = (if (k.front) b.plan.front else b.plan.rear)[2]; val sx = if (k.left) r[0] else -r[0]
                    M4.point(b.bones.copyOfRange(Bones.leg(i, 1) * 16, Bones.leg(i, 1) * 16 + 16), sx, r[1], r[2], p); M4.point(b.bones.copyOfRange(Bones.leg(i, 2) * 16, Bones.leg(i, 2) * 16 + 16), sx, r[1], r[2], q)
                    val gap = sqrt((p[0] - q[0]) * (p[0] - q[0]) + (p[1] - q[1]) * (p[1] - q[1]) + (p[2] - q[2]) * (p[2] - q[2])); assertTrue("$s leg $i torn by $gap at $f", gap < 0.09f) }
                assertTrue("$s has only $down feet down", down >= if (b.plan.rig.biped) 1 else 2)
            }
            assertTrue("$s took $steps steps", steps > 20); assertTrue("$s went to ${b.z}", b.z > 4f); assertTrue("$s ends on its feet", b.feet.all { it.down })
        }
    }

    @Test fun the_skin_is_well_attached() {
        for (s in Species.entries) {
            val m = DinoMesh.of(s); val n = m.v.size / 12; assertTrue("$n", n in 5_000..65_534); assertEquals(n * 8, m.w.size)
            for (i in 0 until n) { val o = i * 8; assertEquals(1f, m.w[o + 4] + m.w[o + 5] + m.w[o + 6], 0.01f); for (k in 0..2) assertTrue(m.w[o + k] >= 0f && m.w[o + k] < Bones.COUNT) }
            assertTrue(m.ix.all { (it.toInt() and 0xFFFF) < n }); for (x in m.v) assertFalse(x.isNaN())
            // au repos, la peau posée par les os reste celle qu'on a sculptée, à la taille de la tête et aux paupières près
            val b = DinoBody(Plan.of(s), Random(1)); b.place(0f, 0f, 0f); repeat(30) { b.update(1f / 60f) }; for (x in b.bones) assertFalse(x.isNaN())
        }
    }

    @Test fun it_lives_a_whole_little_life() {
        val m = DinoMind(DinoBody(Plan.of(Species.TRI), Random(2)), Random(2)); m.childX = 0f; m.childY = 2.6f; m.childZ = 4f; m.lay(0f, 0f); fun run(s: Float) { repeat((s * 60).toInt()) { m.update(1f / 60f) } }
        run(1f); assertEquals(Mood.EGG, m.mood); repeat(3) { m.knock() }; assertEquals(Mood.HATCH, m.mood); run(5f); assertNotEquals(Mood.HATCH, m.mood); assertEquals(1f, m.body.size, 0.001f)
        m.call(); assertEquals(Mood.COME, m.mood); run(8f); val d = sqrt(m.body.x * m.body.x + (m.body.z - 4f) * (m.body.z - 4f)); assertTrue("comes close: $d", d < m.close + 0.6f)
        m.leafX = 0.3f; m.leafY = 0.9f; m.leafZ = 0.2f; m.offer(true); run(16f); assertFalse("the branch is eaten", m.leaf); assertEquals(3, m.bites)
        repeat(60) { m.pet(0.03f, 0.1f); m.update(1f / 60f) }; assertEquals(Mood.PET, m.mood)
        var slept = false; repeat(60 * 120) { m.update(1f / 60f); if (m.mood == Mood.SLEEP) slept = true }; assertTrue("naps when nothing happens", slept)
        m.call(); run(9f); assertTrue(m.mood != Mood.SLEEP && m.mood != Mood.WAKE)
    }

    /** Chaque compagnon joue à son jeu jusqu'au bout, dans son coin, et finit sur ses pattes ; les dinosaures n'ont pas de jeu. */
    @Test fun every_friend_plays_its_own_game() {
        if (FRIENDS_NEW) return   // les nouveaux tours ont leur propre test : FriendActsTest
        for (s in Species.entries) for (seed in 1..6) {
            val m = DinoMind(DinoBody(Plan.of(s), Random(seed)), Random(seed)); m.childX = 0f; m.childY = 2.6f; m.childZ = 4f; m.roam = 1.2f; m.lay(0f, 0f); repeat(3) { m.knock() }; repeat(60 * 8) { m.update(1f / 60f) }
            m.play(); if (s.dino) { assertNotEquals(Mood.PLAY, m.mood); continue }
            assertEquals("$s", Mood.PLAY, m.mood); var t = 0f; var far = 0f; var ball = 0f; val seen = HashSet<Cue>()
            while (m.mood == Mood.PLAY && t < 40f) { m.update(1f / 60f); t += 1f / 60f; val b = m.body; far = max(far, sqrt(b.x * b.x + b.z * b.z)); val y = m.game!!.toy; if (y.size > 0f && y.y < 0.2f) ball = max(ball, sqrt(y.x * y.x + y.z * y.z)); while (true) seen += m.poll() ?: break; for (q in b.bones) assertFalse(q.isNaN()) }
            println("$s plays %.1f s, up to %.2f away, toy %.2f, $seen".format(t, far, ball))
            assertTrue("$s played $t s", t in 3f..30f); assertTrue("$s went $far away", far < 2.2f); assertTrue("its toy went $ball away", ball < 3.2f); assertFalse(m.game!!.locked); repeat(90) { m.update(1f / 60f) }; assertTrue("$s is back on the ground", m.body.loose < 0.01f && abs(((m.body.roll3 + 540f) % 360f + 360f) % 360f - 180f) < 1f)
        }
    }
    /** En plein bond ou sur le dos, il finit d'abord : l'ordre de l'enfant attend, puis est suivi. */
    @Test fun a_call_waits_until_the_paws_are_down() {
        for (s in Species.entries.filter { !it.dino }) {
            val m = DinoMind(DinoBody(Plan.of(s), Random(3)), Random(3)); m.childX = 0f; m.childY = 2.6f; m.childZ = 4f; m.roam = 1.2f; m.lay(0f, 0f); repeat(3) { m.knock() }; repeat(60 * 8) { m.update(1f / 60f) }
            m.play(); var t = 0; while (m.game?.locked != true && m.mood == Mood.PLAY && t++ < 60 * 30) m.update(1f / 60f)
            val held = m.game?.locked == true; m.call(); if (held) assertEquals("$s", Mood.PLAY, m.mood)
            var w = 0; while (m.mood == Mood.PLAY && w++ < 60 * 10) m.update(1f / 60f); assertEquals("$s after $w frames", Mood.COME, m.mood)
        }
    }
    /** L'horloge d'un téléphone bafouille parfois : une image de durée nulle ne doit rien casser. */
    @Test fun a_frame_without_time_breaks_nothing() {
        for (s in Species.entries) { val r = Random(3); val m = DinoMind(DinoBody(Plan.of(s), Random(3)), Random(3)); m.childX = 1.8f; m.childY = 1.9f; m.childZ = 4.6f; m.lay(0.1f, -0.4f)
            for (n in 0 until 1800) { if (n in 60..100 && n % 20 == 0) m.knock(); if (n == 900) m.play(); m.update(when (r.nextInt(12)) { 0 -> 0f; 1 -> 0.05f; else -> 0.017f }); for (q in m.body.bones) assertTrue("$s at $n", q.isFinite()) } }
    }
    /** La caméra suit l'animal, et le repas tenu à l'écran suit la caméra : il doit quand même arriver à croquer. */
    @Test fun a_meal_that_drifts_with_the_camera_is_eaten() {
        for (s in Species.entries) for (follow in listOf(0f, 0.4f, 0.7f, 0.8f)) for (seed in 1..6) {
            val m = DinoMind(DinoBody(Plan.of(s), Random(seed)), Random(seed)); m.childX = 1.8f; m.childY = 1.9f; m.childZ = 4.6f; m.roam = 1.2f; m.close = 3.2f; m.lay(0.1f, -0.4f)
            repeat(3) { repeat(20) { m.update(1f / 60f) }; m.knock() }; repeat(500 + seed * 37) { m.update(1f / 60f) }
            val b = m.body; val x0 = b.x; val z0 = b.z; var cx = x0; var cz = z0; var n = 0; m.leafX = 0.4f; m.leafY = 0.8f; m.leafZ = 1.5f; m.offer(true)
            while (m.leaf && n < 60 * 25) { cx += (b.x - cx) * 0.02f; cz += (b.z - cz) * 0.02f; m.leafX = 0.4f + (cx - x0) * follow; m.leafZ = 1.5f + (cz - z0) * follow; m.update(1f / 60f); n++ }
            assertTrue("$s follow $follow seed $seed: ${m.bites} bites", !m.leaf)
        }
    }
    @Test fun everyone_has_things_to_tell() {
        val keys = HashSet<String>(); for (s in Species.entries) { val f = DinoStory.facts(s, 7); assertTrue("$s", f.size >= 4); for (x in f) assertTrue(x.key, keys.add(x.key)); if (s in Species.shown) assertEquals(s, Species.of(s.key)) }
        assertEquals("pup1", DinoStory.next(Species.PUP, 4, emptySet(), null, true) { 0 }.key); assertEquals("egg", DinoStory.next(Species.DIP, 4, emptySet(), null, true) { 0 }.key); assertEquals(Species.TRI, Species.entries.first())
    }

    // ---- un tapis de synthèse, vu par une caméra de 160 x 120 tenue à 1,05 m qui tourne autour de l'animal
    /** Il est aux pieds de l'enfant, hors de l'image : appelé, il vient devant. */
    @Test fun called_it_comes_in_front() {
        val m = DinoMind(DinoBody(Plan.of(Species.TRI), Random(2)), Random(2)); m.childX = 0f; m.childY = 2.6f; m.childZ = 0.4f; m.frontX = 1f; m.lay(0f, 0f); repeat(3) { m.knock() }
        repeat(900) { m.update(1f / 60f) }; m.call(); var best = 9f; repeat(600) { m.update(1f / 60f); best = kotlin.math.min(best, sqrt((m.body.x - m.close) * (m.body.x - m.close) + (m.body.z - 0.4f) * (m.body.z - 0.4f))) }
        assertTrue("stayed $best away from the place in front", best < 0.95f)
    }

    private fun hash(i: Int, j: Int): Float { val h = sin(i * 127.1f + j * 311.7f) * 43758.547f; return h - floor(h) }
    private fun noise(x: Float, z: Float): Float { val i = floor(x).toInt(); val j = floor(z).toInt(); val a = x - i; val b = z - j; val u = a * a * (3 - 2 * a); val v = b * b * (3 - 2 * b); return (hash(i, j) * (1 - u) + hash(i + 1, j) * u) * (1 - v) + (hash(i, j + 1) * (1 - u) + hash(i + 1, j + 1) * u) * v }
    private fun rug(x: Float, z: Float) = 120f + 45f * (noise(x * 7f, z * 7f) - 0.5f) + 40f * (noise(x * 19f + 5f, z * 19f) - 0.5f) + 18f * sin(x * 11f)

    private class Walk(val x: Float, val y: Float, val z: Float, val m: FloatArray)
    /** Regarde ce point depuis là ; lignes = monde, colonnes = image (droite, bas, devant). */
    private fun at(x: Float, y: Float, z: Float, tx: Float, tz: Float): Walk { var fx = tx - x; var fy = -y; var fz = tz - z; val l = sqrt(fx * fx + fy * fy + fz * fz); fx /= l; fy /= l; fz /= l; val h = sqrt(fx * fx + fz * fz); val rx = -fz / h; val rz = fx / h
        val dx = fy * rz; val dy = fz * rx - fx * rz; val dz = -fy * rx; return Walk(x, y, z, floatArrayOf(rx, dx, fx, 0f, dy, fy, rz, dz, fz)) }
    private fun shot(w: Walk, f: Float, floor: (Float, Float) -> Float, noise: Random, out: FloatArray) { val m = w.m
        for (v in 0 until 120) for (u in 0 until 160) { val a = u + 0.5f - 80f; val b = v + 0.5f - 60f; val dy = m[3] * a + m[4] * b + m[5] * f; val dx = m[0] * a + m[1] * b + m[2] * f; val dz = m[6] * a + m[7] * b + m[8] * f
            val c = if (dy < -1f) { val s = -w.y / dy; if (s * sqrt(dx * dx + dy * dy + dz * dz) < 6f) floor(w.x + dx * s, w.z + dz * s) else 150f } else 150f; out[v * 160 + u] = c + (noise.nextFloat() - 0.5f) * 6f } }

    @Test fun a_photo_waits_for_the_smile() {
        for (s in Species.entries) {
            val m = DinoMind(DinoBody(Plan.of(s), Random(2)), Random(2)); m.childX = 0f; m.childY = 1.2f; m.childZ = 4f; m.lay(0f, 0f); fun run(t: Float) { repeat((t * 60).toInt()) { m.update(1f / 60f) } }
            assertFalse("an egg does not pose", m.pose()); repeat(3) { m.knock() }; run(8f)
            m.childX = 0f; m.childZ = -4f; assertTrue(m.pose()); while (m.poll() != null) Unit                 // on est passé derrière lui
            var t = 0f; var ok = false; while (t < 4f && !ok) { m.update(1f / 60f); t += 1f / 60f; while (true) { if ((m.poll() ?: break) == Cue.SMILE) ok = true } }
            val b = m.body; val away = abs(((180f - b.yaw + 540f) % 360f + 360f) % 360f - 180f)
            println("$s smiles after %.2f s, %.0f degrees off, mouth %.2f, lids %.2f".format(t, away, b.face[2], b.face[0]))
            assertTrue("$s took $t", ok && t < 2.4f); assertTrue("$s looks $away off", away < 25f); assertTrue(b.face[2] > 0.3f); run(1.2f); assertTrue(m.mood != Mood.POSE)
        }
    }

    @Test fun the_mouth_opens_without_tearing() {
        // (un bec est fait de deux morceaux : sa peau ne s'étire pas)
        for (s in Species.entries) { if (Plan.of(s).rig.hinge != null) continue; val f = Plan.of(s).face; var y = f.mouth[1] - 0.2f; var last = f.jaw(0f, y, f.nose[2])
            assertEquals("$s chin", 1f, last, 0.02f); while (y < f.mouth[1] + 0.1f) { y += 0.004f; val j = f.jaw(0f, y, f.nose[2]); assertTrue(j <= last + 1e-4f && last - j < 0.12f); last = j }; assertEquals(0f, last, 1e-4f) }
    }

    @Test fun the_rug_tells_where_the_phone_went() {
        val f = 125f; val t = FloorTracker(160, 120, f); val img = FloatArray(160 * 120); val r = Random(4); val dt = 1f / 30f; var worst = 0f; var path = 0f; var last: Walk? = null; var x0 = 0f; var z0 = 0f; var end = 0f
        // un quart de tour autour du tapis en 6 s (environ 2 m de marche), avec le balancement des pas
        for (i in 0..180) { val u = i / 180f; val a = PI.toFloat() * 0.5f * u * u * (3 - 2 * u); val w = at(1.3f * sin(a), FloorTracker.START + 0.015f * sin(i * 0.35f), 1.3f * cos(a), 0f, 0f); if (i == 0) { x0 = w.x; z0 = w.z }
            shot(w, f, ::rug, r, img); t.hold(true); t.feed(img, w.m, dt); last?.let { path += sqrt((w.x - it.x) * (w.x - it.x) + (w.z - it.z) * (w.z - it.z)) }; last = w
            end = sqrt((t.x - (w.x - x0)) * (t.x - (w.x - x0)) + (t.z - (w.z - z0)) * (t.z - (w.z - z0))); worst = max(worst, end) }
        println("floor tracker: walked $path m, worst error $worst m, final $end m, height ${t.y}, trust ${t.trust}")
        assertTrue("lost the floor: $worst m after $path m", worst < 0.22f); assertTrue(t.trust > 0.5f)
    }

    /** Comme en vrai : capteurs un peu faux et en retard, objectif mal connu, téléphone plus bas que supposé. */
    @Test fun a_clumsy_phone_drifts_little() {
        val f = 125f; val real = 0.85f; val t = FloorTracker(160, 120, f * 1.04f); val img = FloatArray(160 * 120); val r = Random(4); val scale = FloorTracker.START / real; var worst = 0f; var x0 = 0f; var z0 = 0f; val poses = ArrayList<Walk>()
        for (i in 0..180) { val u = i / 180f; val a = PI.toFloat() * 0.5f * u * u * (3 - 2 * u); val w = at(1.1f * sin(a), real + 0.015f * sin(i * 0.35f), 1.1f * cos(a), 0.05f * sin(i * 0.2f), 0.04f * sin(i * 0.27f)); poses += w; if (i == 0) { x0 = w.x; z0 = w.z }
            shot(w, f, ::rug, r, img)
            // l'orientation arrive 8 ms en retard, avec une erreur lente d'un demi-degré
            val p = poses[max(0, i - 1)].m; val m = FloatArray(9) { w.m[it] * 0.75f + p[it] * 0.25f }; val e = 0.5f * RAD * sin(i * 0.05f); for (c in 0..2) { val y = m[3 + c]; val z = m[6 + c]; m[3 + c] = y - e * z; m[6 + c] = z + e * y }
            t.hold(true); t.feed(img, m, 1f / 30f); worst = max(worst, sqrt((t.x / scale - (w.x - x0)) * (t.x / scale - (w.x - x0)) + (t.z / scale - (w.z - z0)) * (t.z / scale - (w.z - z0)))) }
        println("clumsy phone: worst error $worst m after 1.7 m, trust ${t.trust}")
        assertTrue("drifted by $worst m", worst < 0.25f)
    }

    /** Un enfant pressé et un téléphone lent : dix images par seconde seulement. */
    @Test fun a_hurried_walk_on_a_slow_phone() {
        for (speed in listOf(0.5f, 0.8f, 1.2f)) {
            val f = 125f; val t = FloorTracker(160, 120, f); val img = FloatArray(160 * 120); val r = Random(4); val dt = 0.095f; var worst = 0f; var low = 9f; var high = 0f; var a = 0f; t.hold(true); var x0 = 0f; var z0 = 0f; val n = (4f / speed / dt).toInt(); var end = 0f
            for (i in 0..n) { if (i > 0) a += speed * min(1f, i * dt / 0.6f) * dt / 1.3f; val w = at(1.3f * sin(a), FloorTracker.START + 0.015f * sin(i * 1.1f), 1.3f * cos(a), 0f, 0f); if (i == 0) { x0 = w.x; z0 = w.z }
                shot(w, f, ::rug, r, img); t.feed(img, w.m, dt); end = sqrt((t.x - (w.x - x0)) * (t.x - (w.x - x0)) + (t.z - (w.z - z0)) * (t.z - (w.z - z0))); worst = max(worst, end); low = min(low, t.y); high = max(high, t.y) }
            println("hurried $speed m/s, 4 m: worst $worst m, end $end m, height $low..$high, trust ${t.trust}")
            assertTrue("height $low..$high at $speed", low > 0.85f && high < 1.25f); if (speed < 1f) assertTrue("off by $worst at $speed", worst < 0.40f)
        }
    }

    /** Le téléphone regarde d'abord droit devant, vers un mur à motifs, et tourne : la hauteur, donc l'échelle, ne doit pas filer. */
    @Test fun a_wall_never_changes_the_scale() {
        for (placed in listOf(false, true)) {
            val f = 125f; val t = FloorTracker(160, 120, f); val img = FloatArray(160 * 120); val r = Random(4); var worst = 0f; t.hold(placed)
            for (i in 0..120) { val w = at(0.004f * i, FloorTracker.START, 1.3f, 1.2f * sin(i * 0.05f), -4.5f); shot(w, f, { _, _ -> 130f }, r, img); val m = w.m
                for (v in 0 until 120) for (u in 0 until 160) { val a = u + 0.5f - 80f; val b = v + 0.5f - 60f; val dz = m[6] * a + m[7] * b + m[8] * f; if (dz >= -1f) continue
                    val s = -2.5f / dz; val hx = w.x + (m[0] * a + m[1] * b + m[2] * f) * s; val hy = w.y + (m[3] * a + m[4] * b + m[5] * f) * s; img[v * 160 + u] = if (hy > 0f) rug(hx, hy) else rug(w.x + (hx - w.x) * w.y / (w.y - hy), w.z - 2.5f * w.y / (w.y - hy)) }
                t.feed(img, m, 1f / 30f); worst = max(worst, abs(t.y - FloorTracker.START)) }
            println("wall, placed $placed: height error $worst m, at ${t.x}, ${t.z}, trust ${t.trust}"); assertTrue("height went off by $worst (placed $placed)", worst < 0.12f)
        }
    }

    @Test fun a_plain_floor_keeps_still_instead_of_guessing() {
        val f = 125f; val t = FloorTracker(160, 120, f); val img = FloatArray(160 * 120); val r = Random(4)
        for (i in 0..60) { val w = at(0.01f * i, FloorTracker.START, 1.3f, 0f, 0f); shot(w, f, { _, _ -> 130f }, r, img); t.feed(img, w.m, 1f / 30f) }
        assertTrue("moved by ${t.x}, ${t.z}", abs(t.x) < 0.1f && abs(t.z) < 0.1f); assertTrue(t.trust < 0.3f)
    }

    // ---------------------------------------------------------------- une tablette sans gyroscope : l'image et la pesanteur seulement
    /** Ce que devient un point posé sur le sol : [worst] et [end], son écart à l'image en pixels (sur 160) ; [shiver], son tremblement d'une image à l'autre. */
    private class Glue(val worst: Float, val end: Float, val shiver: Float, val tall: Float, val turned: Float)
    /**
     * La tablette suit [path] pendant [n] images ; [steady] : l'accéléromètre existe. Il est bruité et sent aussi les mouvements,
     * comme un vrai. Le point est posé à la 20e image, là où le sol est vu au milieu.
     */
    private fun glued(n: Int, dt: Float = 1f / 30f, steady: Boolean = true, lens: Float = 1f, floor: (Float, Float) -> Float = ::rug, chest: Boolean = false, path: (Float) -> Walk): Glue {
        val f = 125f; val p = PicturePose(160, 120, f * lens); val plumb = Plumb(); val img = FloatArray(160 * 120); val r = Random(4); val up = FloatArray(4); val m = FloatArray(9); val e = FloatArray(3)
        var worst = 0f; var end = 0f; var shiver = 0f; var px = 0f; var pz = 0f; var tx = 0f; var tz = 0f; var lu = 0f; var lv = 0f; val m0 = FloatArray(9)
        val fine = 8; var spent = 0L
        for (i in 0..n) {
            val t = i * dt; val w = path(t); shot(w, f, floor, r, img); if (chest) furnish(w, f, img); val time = 1_000_000_000L + (t * 1e9f).toLong()
            for (q in fine - 1 downTo 0) { val s = max(0f, t - q * dt / fine); val a = path(max(0f, s - 0.02f)); val b = path(s); val c = path(s + 0.02f); val g = FloatArray(3); val k = 1f / (0.02f * 0.02f)
                val ax = (a.x - 2 * b.x + c.x) * k; val ay = (a.y - 2 * b.y + c.y) * k + 9.81f; val az = (a.z - 2 * b.z + c.z) * k; for (j in 0..2) g[j] = b.m[j] * ax + b.m[3 + j] * ay + b.m[6 + j] * az + (r.nextFloat() - 0.5f) * 0.25f
                plumb.feed(time - (q * dt / fine * 1e9f).toLong(), g[0], g[1], g[2]) }
            if (steady) plumb.at(time, up) else { up[0] = 0f; up[1] = -0.77f; up[2] = -0.64f; up[3] = -1f }
            val t0 = System.nanoTime(); p.feed(img, up, up[3], time, i > 20); if (i > 60) spent += System.nanoTime() - t0; assertTrue(p.at(time, m, e))
            fun seen(m: FloatArray, x: Float, y: Float, z: Float, k: Float, out: FloatArray) { val a = m[0] * x + m[3] * y + m[6] * z; val b = m[1] * x + m[4] * y + m[7] * z; val c = m[2] * x + m[5] * y + m[8] * z; out[0] = k * a / c; out[1] = k * b / c }
            if (i < 20) continue
            if (i == 20) { val s = -w.y / w.m[5]; tx = w.x + w.m[2] * s; tz = w.z + w.m[8] * s; val q = -e[1] / m[5]; px = e[0] + m[2] * q; pz = e[2] + m[8] * q; m.copyInto(m0); continue }
            val o = FloatArray(2); val v = FloatArray(2); seen(w.m, tx - w.x, -w.y, tz - w.z, f, o); seen(m, px - e[0], -e[1], pz - e[2], f * lens, v); val du = v[0] - o[0]; val dv = v[1] - o[1]
            if (abs(o[0]) < 80f && abs(o[1]) < 60f) { end = sqrt(du * du + dv * dv); worst = max(worst, end); if (i > 21) shiver = max(shiver, sqrt((du - lu) * (du - lu) + (dv - lv) * (dv - lv))) }; lu = du; lv = dv
        }
        // de combien a-t-elle tourné à plat depuis que le point est posé
        val a0 = kotlin.math.atan2(m0[2], m0[8]); val a1 = kotlin.math.atan2(m[2], m[8]); var d = (a1 - a0) / RAD; while (d > 180f) d -= 360f; while (d < -180f) d += 360f
        println("no gyroscope: worst $worst px, end $end px, shiver $shiver px, turned $d deg, height ${e[1]}, trust ${p.trust}, ${spent / 1000 / max(1, n - 60)} us an image"); return Glue(worst, end, shiver, e[1], d)
    }
    /** Un meuble à motifs posé sur le tapis, à droite : il cache une bonne part du sol, et n'est pas plat. */
    private fun furnish(w: Walk, f: Float, out: FloatArray) { val m = w.m
        for (v in 0 until 120) for (u in 0 until 160) { val a = u + 0.5f - 80f; val b = v + 0.5f - 60f; val dx = m[0] * a + m[1] * b + m[2] * f; val dy = m[3] * a + m[4] * b + m[5] * f; val dz = m[6] * a + m[7] * b + m[8] * f
            if (dz < -1f) { val s = (-0.35f - w.z) / dz; val x = w.x + dx * s; val y = w.y + dy * s; if (x > 0.3f && y > 0f && y < 0.6f) { out[v * 160 + u] = 0.8f * rug(x, y + 5f); continue } }
            if (dx > 1f) { val s = (0.3f - w.x) / dx; val z = w.z + dz * s; val y = w.y + dy * s; if (z < -0.35f && z > -0.9f && y > 0f && y < 0.6f) { out[v * 160 + u] = 0.6f * rug(z, y + 9f); continue } }
            if (dy < -1f) { val s = (0.6f - w.y) / dy; val x = w.x + dx * s; val z = w.z + dz * s; if (x > 0.3f && z < -0.35f && z > -0.9f) out[v * 160 + u] = 1.1f * rug(x + 3f, z) } } }
    /** On balaie vers le meuble et l'on revient : ni l'ami ni sa taille ne bougent. */
    @Test fun a_piece_of_furniture_does_not_push_the_friend_away() {
        for (y in listOf(1.05f, 1.4f)) { val g = glued(300, chest = true) { t -> val u = max(0f, t - 1f); val a = 0.30f * sin(u * 2f * PI.toFloat() / 4.5f); at(0f, y, 1.3f, 1.3f * sin(a), 1.3f - 1.3f * cos(a)) }; val k = g.tall / FloorTracker.START; assertTrue("slid by ${g.worst} at $y", g.worst < 4f); assertTrue("grew by $k at $y", abs(k - 1f) < 0.06f) }
    }
    private fun hand(t: Float, k: Float) = k * (0.6f * sin(t * 2.3f) + 0.3f * sin(t * 5.1f + 1f) + 0.12f * sin(t * 17f))
    /** Tenue à deux mains : elle respire et tremble un peu, l'ami ne bouge pas du tapis. */
    @Test fun a_tablet_held_still_keeps_the_friend_in_place() { val g = glued(240) { t -> at(hand(t, 0.006f), 1.05f + hand(t + 3f, 0.004f), 1.3f, hand(t + 7f, 0.01f), hand(t + 9f, 0.01f)) }; assertTrue("slid by ${g.worst}", g.worst < 1.6f); assertTrue("shivers by ${g.shiver}", g.shiver < 0.7f) }
    @Test fun a_tablet_on_a_stand_never_shivers() { val g = glued(150) { at(0f, 1.05f, 1.3f, 0f, 0f) }; assertTrue("slid by ${g.worst}", g.worst < 0.5f); assertTrue("shivers by ${g.shiver}", g.shiver < 0.25f) }
    /** On balaie doucement la pièce, à gauche puis à droite, et l'on revient. */
    @Test fun a_tablet_that_turns_slowly_finds_its_friend_again() {
        for (dt in listOf(1f / 30f, 1f / 15f)) { val n = (9f / dt).toInt(); val g = glued(n, dt) { t -> val a = 0.5f * sin(max(0f, t - 1f) * 2f * PI.toFloat() / 8f); at(0.10f * sin(a), 1.05f + hand(t, 0.005f), 1.3f + 0.05f * a, 1.3f * sin(a), 1.3f - 1.3f * cos(a)) }; assertTrue("slid by ${g.worst}", g.worst < 6f); assertTrue(g.end < 4f) }
    }
    @Test fun a_tablet_turned_for_good_knows_by_how_much() { val g = glued(150) { t -> val a = 0.6f * ((t - 1f) / 3.5f).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }; at(0f, 1.05f, 1.3f, 1.3f * sin(a), 1.3f - 1.3f * cos(a)) }; assertTrue("turned by ${g.turned}", abs(abs(g.turned) - 34.4f) < 4f) }
    /** On s'approche, on s'éloigne, et l'on tourne autour ; et si la tablette est plus basse que supposé. */
    @Test fun a_tablet_walked_around_keeps_the_friend_on_the_rug() {
        for (y in listOf(1.05f, 0.85f)) for (lens in listOf(1f, 1.04f)) { val g = glued(210, lens = lens) { t -> val u = (max(0f, t - 1f) / 6f).coerceIn(0f, 1f); val a = 0.9f * u * u * (3 - 2 * u); val d = 1.3f - 0.25f * sin(u * PI.toFloat()); at(d * sin(a), y + hand(t, 0.01f), d * cos(a), hand(t, 0.03f), 0f) }; assertTrue("slid by ${g.worst} at $y, lens $lens", g.worst < 12f) }
    }
    /** Même pas d'accéléromètre : l'inclinaison habituelle, et l'image. */
    @Test fun a_tablet_without_any_sensor_still_shows_its_friend() { val g = glued(240, steady = false) { t -> val a = 0.25f * sin(max(0f, t - 1f)); at(hand(t, 0.006f), 1.05f, 1.3f, 1.3f * sin(a), 1.3f - 1.3f * cos(a)) }; assertTrue("slid by ${g.worst}", g.worst < 8f) }
    /** Un sol tout uni : on ne sait plus rien, alors rien ne file. */
    @Test fun a_tablet_over_a_plain_floor_stays_put() { val g = glued(150, floor = { _, _ -> 130f }) { t -> at(hand(t, 0.006f), 1.05f, 1.3f, 0f, 0f) }; assertTrue("turned by ${g.turned}", abs(g.turned) < 1f); assertTrue("slid by ${g.worst}", g.worst < 4f) }
    @Test fun a_plumb_line_is_quiet_at_rest_and_quick_when_tilted() {
        val p = Plumb(); val r = Random(3); val o = FloatArray(4);
        fun noise() = (r.nextFloat() - 0.5f) * 0.3f
        var t = 0L; var lo = 99f; var hi = -99f; assertTrue(!p.at(0L, o))
        fun angle() = kotlin.math.atan2(o[2], o[1]) / RAD
        repeat(400) { t += 10_000_000L; p.feed(t, noise(), 9.81f * cos(0.7f) + noise(), 9.81f * sin(0.7f) + noise()); p.at(t, o); if (it > 100) { lo = minOf(lo, angle()); hi = max(hi, angle()) } }
        assertTrue("wanders by ${hi - lo}", hi - lo < 0.5f); assertTrue(o[3] > 0.7f)
        repeat(60) { t += 10_000_000L; p.feed(t, noise(), 9.81f * cos(1.1f) + noise(), 9.81f * sin(1.1f) + noise()) }; p.at(t, o); assertTrue("late: ${angle()}", abs(angle() - 63f) < 1.5f)
    }

    @Test fun facts_come_in_order_then_again() {
        val known = HashSet<String>(); val n = AgeRules.of(AgeBand.AGE_3_4).dino.facts; assertEquals("egg", DinoStory.next(Species.TRI, n, known, null, true) { 0 }.key); known += "egg"
        for (i in 1..n) { val f = DinoStory.next(Species.TRI, n, known, null, false) { 0 }; assertEquals("tri$i", f.key); known += f.key }
        assertNotEquals("tri1", DinoStory.next(Species.TRI, n, known, "tri1", false) { 0 }.key)
        for (b in AgeBand.entries) { val d = AgeRules.of(b).dino; assertTrue(d.knocks in 1..3 && d.facts in 4..7) }
    }
}
