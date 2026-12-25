package com.goodbrainrot.app.ui.mirror

import com.goodbrainrot.app.ui.mascot.MascotDraw
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BeastTest {
    @Test fun everythingIsSculpted() {
        for (n in Beast.entries.flatMap { it.meshes } + BeastGeo.TONGUE + BeastGeo.DECOR) {
            val t0 = System.nanoTime(); val g = MascotDraw.build(n); println("$n ${g.vertices} sommets ${(System.nanoTime() - t0) / 1_000_000} ms")
            assertTrue("$n ${g.vertices}", g.vertices in 200 until 65536); for (f in g.v) assertTrue(n, f.isFinite())
        }
    }

    /** Chaque grimace montrée par l'animal est celle qu'on reconnaît, et elle seule. */
    @Test fun everyFaceIsItsOwn() {
        val p = FloatArray(FaceMood.COUNT)
        for (f in Funny.entries) { f.pose(p); if (f == Funny.SMILE || f == Funny.KISS) { p[FaceMood.BLINK_L] = 0f; p[FaceMood.BLINK_R] = 0f }; assertEquals(f.name, listOf(f), Funny.entries.filter { it.seen(p) }) }
        p.fill(0f); assertTrue(Funny.entries.none { it.seen(p) })
    }

    /** Une grimace déjà réussie compte encore : une fois à chaque fois qu'on la refait, jamais en boucle tant qu'on la tient. */
    @Test fun aFaceMadeAgainCountsAgain() {
        for (f in Funny.entries) {
            val w = FunnyWatch(); val made = ArrayList<Funny>(); val p = FloatArray(FaceMood.COUNT); val calm = FloatArray(FaceMood.COUNT)
            f.pose(p); if (f == Funny.SMILE || f == Funny.KISS) { p[FaceMood.BLINK_L] = 0f; p[FaceMood.BLINK_R] = 0f }
            for (n in 1..4) {
                repeat(120) { w.update(1f / 60f, p) { made.add(it) } }; assertEquals("$f tenue", List(n) { f }, made)
                repeat(30) { w.update(1f / 60f, if (n % 2 == 0) calm else null) { made.add(it) } }; assertEquals("$f", n, made.size)
            }
        }
    }

    @Test fun itCopiesThenLivesItsOwnLife() {
        val m = BeastMotion(4); m.enter(); val face = FloatArray(FaceMood.COUNT); face[FaceMood.OPEN] = 1f; face[FaceMood.YAW] = 0.4f; face[FaceMood.BLINK_L] = 1f
        repeat(30) { m.update(1f / 60f, face) }
        assertTrue(m.live > 0.95f && m.cur[FaceMood.OPEN] > 0.95f && m.cur[FaceMood.YAW] > 0.35f && m.cur[FaceMood.BLINK_L] > 0.95f && m.cur[FaceMood.BLINK_R] < 0.05f)
        var faces = 0; var was = false
        repeat(60 * 40) { m.update(1f / 60f, null); if (m.busy && !was) faces++; was = m.busy }
        assertTrue("$faces", faces in 4..12 && m.live < 0.01f)
    }

    @Test fun nothingEverExplodes() {
        val m = BeastMotion(9); m.enter(); val r = java.util.Random(3); val face = FloatArray(FaceMood.COUNT)
        repeat(60 * 60) { i ->
            for (k in face.indices) face[k] = r.nextFloat() * 6f - 3f
            if (i % 37 == 0) m.show(Funny.entries[i % 6]); if (i % 91 == 0) m.party(3); if (i % 53 == 0) m.poke()
            m.update(if (i % 11 == 0) 0.05f else 1f / 60f, if (i % 300 < 200) face else null)
            for (x in m.cur) assertTrue(x.isFinite() && abs(x) < 4f); for (x in m.lag) assertTrue(abs(x) < 3f)
            assertTrue(m.squash in 0.7f..1.3f && m.hop < 1.5f && abs(m.spin) < 7f && m.presence in 0f..1f)
        }
        m.leave(); repeat(60) { m.update(1f / 60f, null) }; assertTrue(m.gone); m.enter(); repeat(90) { m.update(1f / 60f, null) }; assertFalse(m.gone); assertTrue(m.presence > 0.98f)
    }

    /** Chaque pièce posée existe, quelle que soit la grimace, et reste en un seul morceau. */
    @Test fun everyBeastIsPutTogether() {
        val rig = BeastRig()
        for (k in Beast.entries) for (f in Funny.entries) {
            val mo = BeastMotion(1); mo.still(f); var faces = 0; var parts = 0
            for (whole in listOf(true, false)) rig.draw(k, mo, whole) { mesh, m, colors, _, face ->
                assertTrue("$k $mesh", mesh == BeastGeo.TONGUE || mesh in k.meshes); assertEquals(32, colors.size); for (x in m) assertTrue("$k $mesh", x.isFinite() && abs(x) < 4f)
                if (face) faces++; parts++
            }
            assertEquals("$k", 2, faces); assertTrue("$k", parts >= 5)
        }
        assertEquals(Beast.entries.size, Beast.entries.map { it.icon }.distinct().size)
    }

    // ------------------------------------------------------------------ pour les regarder sans téléphone (scripts/render_beasts.py) : seulement si le dossier est là
    @Test fun writesThemForTheViewer() {
        val dir = listOf(java.io.File(".tmp/beasts"), java.io.File("../.tmp/beasts")).firstOrNull { it.isDirectory }; org.junit.Assume.assumeTrue(dir != null)
        val b64 = java.util.Base64.getEncoder(); val meshes = HashSet<String>(); val out = StringBuilder("const SCENES=[\n"); val rig = BeastRig(); val h = FloatArray(16); BeastGeo.DECOR
        fun js(a: FloatArray) = a.joinToString(",", "[", "]")
        val only = java.io.File(dir, "only.txt").takeIf { it.exists() }?.readText()?.trim()?.split(" ")?.filter { it.isNotEmpty() }
        for (k in Beast.entries) if (only.isNullOrEmpty() || k.name in only) for ((n, f) in (listOf<Funny?>(null) + Funny.entries + Funny.entries + null).withIndex()) {
            val icon = n > 2 * Funny.entries.size; val whole = n <= Funny.entries.size; val tall = icon && k == Beast.BRACHIOSAURUS; val mo = BeastMotion(1); val p = k.plan.face
            // (l'image du bouton : la tête, yeux ouverts, un petit sourire ; le long-cou, lui, en entier)
            if (icon) { mo.still(Funny.SMILE); mo.cur.fill(0f); mo.cur[FaceMood.SMILE] = 0.55f }
            else if (f == null) { mo.enter(); repeat(240) { mo.update(1f / 60f, FloatArray(FaceMood.COUNT).also { x -> x[FaceMood.SMILE] = 0.35f; x[FaceMood.SIZE] = 0.55f }) } }
            else if (whole) { mo.enter(); val x = FloatArray(FaceMood.COUNT); f.pose(x); x[FaceMood.SIZE] = 0.55f; if (n % 2 == 0) x[FaceMood.YAW] = 0.45f; if (n == 5) x[FaceMood.YAW] = -0.5f; repeat(240) { mo.update(1f / 60f, x) } }
            else mo.still(f)
            val c = mo.cur; val lids = floatArrayOf(1f - c[FaceMood.BLINK_L], 1f - c[FaceMood.BLINK_R], (c[FaceMood.SMILE] * 1.3f).coerceIn(0f, 1f), c[FaceMood.BROW_UP]); for (i in 0..1) lids[i] = lids[i].coerceIn(0f, 1f)
            out.append("{beast:'${k.name}',pose:'${if (icon) "ICON" else f?.name ?: "REST"}',whole:$whole,mid:${if (tall) 1.42f else BeastGeo.NECK + BeastGeo.HEAD + k.plan.shot[0]},tall:${if (tall) 3.4f else k.plan.shot[1]},u:{uMouth:${js(floatArrayOf(c[FaceMood.OPEN], c[FaceMood.SMILE], c[FaceMood.KISS], c[FaceMood.TONGUE]))},uAtMouth:${js(floatArrayOf(p.mouthY, p.mouthW, p.noseY, p.whiskers))},uAtEye:${js(floatArrayOf(p.eyeX, p.eyeY, p.eyeRX, p.eyeRY))},")
            out.append("uLip:${js(floatArrayOf(p.lobes, p.noseLine, p.teeth, p.fang))},uLids:${js(lids)},uGaze:${js(floatArrayOf(c[FaceMood.LOOK_X], c[FaceMood.LOOK_Y], 0f, 0f))},uBrow:${js(floatArrayOf(p.browX, p.browY, c[FaceMood.BROW_UP], c[FaceMood.BROW_DOWN]))},uIris:${js(p.iris)},uPupil:${js(p.pupil + p.lash)},uCheek:${js(floatArrayOf(p.cheekX, p.cheekUp, p.blush, p.lips))}},ink:${js(p.brow)},jaw:${p.jaw},parts:[")
            rig.draw(k, mo, whole || tall) { mesh, m, colors, l, face -> meshes.add(mesh); m.copyInto(h); out.append("{n:'$mesh',m:${js(h)},p:${js(colors)},c:${js(l.coat)},g:${js(l.grow)},s:${js(l.sway)},t:${js(l.curl)},f:${if (face) 1 else 0}},") }
            out.append("]},\n")
        }
        out.append("];\nconst MESH={\n")
        for (n in meshes) { val g = MascotDraw.build(n); val v = java.nio.ByteBuffer.allocate(g.v.size * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN); v.asFloatBuffer().put(g.v); val i = java.nio.ByteBuffer.allocate(g.idx.size * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN); i.asShortBuffer().put(g.idx)
            out.append("$n:['${b64.encodeToString(v.array())}','${b64.encodeToString(i.array())}'],\n") }
        val cam = FloatArray(16); MascotDraw.camera(cam, 0.40f, 1f, 0f, 1f, 2f, 0f, 0f, 0f)
        out.append("};\nconst VERT=`${BeastShaders.VERT.trim()}`;\nconst FRAG=`${BeastShaders.FRAG.trim()}`;\n"); java.io.File(dir, "data.js").writeText(out.toString())
    }
}
