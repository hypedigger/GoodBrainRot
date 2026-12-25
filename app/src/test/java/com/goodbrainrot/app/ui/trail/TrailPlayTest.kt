package com.goodbrainrot.app.ui.trail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** L'affaire jouée d'un bout à l'autre par un doigt de test, sur les six formes d'écran ; et ce qu'on doit voir se voit. */
class TrailPlayTest {
    /** Rapport, largeur en dp, marge du haut et du bas (en part de la hauteur). */
    private class Form(val name: String, val aspect: Float, val wide: Float, val top: Float, val bottom: Float)
    private val forms = listOf(Form("téléphone", 1080f / 2340, 384f, 0.104f, 0.053f), Form("petit téléphone", 0.5625f, 360f, 0.134f, 0.106f), Form("tablette", 0.625f, 800f, 0.068f, 0.04f),
        Form("téléphone couché", 2340f / 1080, 832f, 0.083f, 0.063f), Form("petit téléphone couché", 1.7778f, 640f, 0.09f, 0f), Form("tablette couchée", 1.6f, 1280f, 0.04f, 0.06f))
    private fun stage(f: Form, seed: Long, level: Int, lang: String = "fr", at: Int = 0) = TrailStage(TrailMaker.make(seed, Case.BELL, lang, level), at).also { it.aspect = f.aspect; it.dp = 1f / f.wide; it.top = f.top; it.bottom = f.bottom }
    private val said = ArrayList<Line>()
    private fun TrailStage.run(secs: Float) { var t = 0f; while (t < secs) { update(1 / 60f); t += 1 / 60f; while (true) said += takeLine() ?: break } }
    private fun TrailStage.touch(g: Gesture) { down(g.x, g.y); update(1 / 60f); val n = (g.secs * 60).toInt().coerceAtLeast(2); if (g.x != g.x2 || g.y != g.y2) for (k in 1..n) { move(g.x + (g.x2 - g.x) * k / n, g.y + (g.y2 - g.y) * k / n); run(1 / 60f) }; up(); run(0.05f) }

    /** Tout se résout en suivant les signes, sans aide, et la voix dit tout dans l'ordre, une seule fois. */
    @Test fun theCaseIsPlayedToTheEndOnEveryScreen() {
        for (f in forms) for (seed in 0L until 16L) { val lang = Signs.LANGS[(seed % 5).toInt()]; val lv = 1 + (seed / 5 % 4).toInt(); val st = stage(f, seed, lv, lang); val where = "${f.name} graine $seed $lang palier $lv"; said.clear(); st.run(0.5f); var t = 0f
            while (!st.over && t < 150f) { val g = st.place.next(); if (g != null) { assertTrue("$where étape ${st.at} : ${g.x} ${g.y}", g.x in 0.02f..0.98f && g.y in 0.02f..0.98f); st.touch(g) }; st.run(0.5f); t += 0.6f }
            assertTrue("$where arrêté à ${st.at} : ${st.label}", st.over); assertEquals(where, 0, st.named); assertEquals(where, listOf(Line.PULL, Line.PAPER, Line.LAMP, Line.DOOR, Line.WOOL, Line.CHEST, Line.FOUND, Line.HANKY, Line.WHY, Line.SOLVED), said)
        }
    }
    /** Se tromper ne bloque jamais : à la troisième porte fausse la voix nomme la bonne lettre, puis la bonne porte s'ouvre. */
    @Test fun mistakesOnlyHelp() {
        for (f in forms) for (seed in 0L until 8L) { val st = stage(f, seed, 1, at = 2); st.run(1.5f); val d = st.plan.puzzles[1] as Puzzle.Doors; val right = st.place.next()!!; val step = 1.52f
            val wrong = st.tap(((d.at + 1) % 3 - 1) * step, 0.75f, 0.05f)
            repeat(3) { while (st.takeName() != null) Unit; st.touch(Gesture(wrong.x, wrong.y)); st.run(0.4f) }
            assertEquals("${f.name} $seed", 1, st.named); assertEquals("${f.name} $seed", d.signs[d.at], st.takeName()); st.touch(right); st.run(9f); assertEquals("${f.name} $seed", 3, st.at) }
    }
    /** Les étiquettes du jardin sont entières à l'écran, sans se couvrir ni passer sous le cadenas ; tout ce qui se touche est assez large. */
    @Test fun everyLabelIsSeenWhole() {
        for (f in forms) for (lv in 1..2) { val st = stage(f, 3, lv, at = 3); st.run(1f); val p = st.place as LockPlace; val lock = p.lockBox(); val cards = List(TrailMaker.SPOTS) { p.card(it) }
            for (i in cards.indices) { val c = cards[i]; val w = "${f.name} palier $lv étiquette $i ${c.toList()}"; assertTrue(w, c[0] > -0.005f && c[2] < 1.005f && c[1] > f.top - 0.01f && c[3] < 1f - f.bottom + 0.02f); assertFalse("$w cadenas ${lock.toList()}", over(c, lock)); for (j in 0 until i) assertFalse("$w et $j ${cards[j].toList()}", over(c, cards[j])) }
        }
        for (f in forms) for (lv in 1..2) { val d = stage(f, 3, lv, at = 2); d.run(0.5f); val n = if (lv == 1) 3 else 4; val note = (d.place as DoorsPlace).sheet(); assertTrue("${f.name} feuille ${note.toList()}", note[0] > 0.005f && note[2] < 0.995f && note[1] > f.top && note[3] < 1f - f.bottom); val step = if (n > 3) 1.34f else 1.52f; assertTrue("${f.name} portes $n", (d.tap(step, 1f, 0f).x - d.tap(0f, 1f, 0f).x) * f.wide > 60f)
            val l = stage(f, 3, lv, at = 3); l.run(0.5f); val k = if (n > 3) 0.96f else 1.16f; assertTrue("${f.name} roues", (l.tap(TrailProps.PITCH * k, 0.8f, 0.9f).x - l.tap(0f, 0.8f, 0.9f).x) * f.wide > 56f) }
    }
    /** Sur un appareil lent, chaque objet se refaçonne en plus léger : même taille, et la recette tient encore debout. */
    @Test fun everyThingCanBeMadeLighter() {
        val seen = HashSet<com.goodbrainrot.app.ui.lab.Mesh>()
        for (at in 0..5) for (lv in intArrayOf(1, 4)) { val st = stage(forms[0], 3, lv, at = at); st.run(0.5f); repeat(60) { st.place.next()?.let { g -> st.touch(g) }; st.run(0.4f); st.shot.let { s -> for (k in 0 until s.n) seen += s.things[k].mesh } } }
        assertTrue("${seen.size}", seen.size > 40)
        for (m in seen) { val f = m.recipe ?: continue; val s = com.goodbrainrot.app.ui.lab.Shaper(0.70f, m.offs); s.f(); val q = s.build(); for (c in 0..2) { val size = m.hi[c] - m.lo[c]; assertEquals("${m.lo.toList()} ${m.hi.toList()}", size, q.hi[c] - q.lo[c], 0.03f + 0.12f * size) } }
    }
    private fun over(a: FloatArray, b: FloatArray) = minOf(a[2], b[2]) - maxOf(a[0], b[0]) > 0.012f && minOf(a[3], b[3]) - maxOf(a[1], b[1]) > 0.012f
}
