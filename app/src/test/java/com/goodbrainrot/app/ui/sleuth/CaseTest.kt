package com.goodbrainrot.app.ui.sleuth

import com.goodbrainrot.app.ui.forest.Foam
import com.goodbrainrot.app.ui.forest.Hat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseTest {
    /** Chaque affaire, à chaque échelon : vingt-quatre mille tirages. */
    private val each = sequence { for (a in Affair.entries) for (l in 1..Case.LEVELS) for (s in 0L until 500L) yield(Case.of(l, s, a)) }
    private val talk = French

    @Test fun oneJokerOnlyAndEveryClueHelps() {
        for (c in each) {
            assertEquals("un seul suspect vérifie tout", listOf(c.culprit), c.left(c.clues.size))
            for (k in c.clues.indices) assertTrue("l'indice $k n'écarte personne", c.left(k + 1).size < c.left(k).size)
            for (q in c.clues) for (s in c.suspects) assertNotNull("discutable : $q pour $s", q.fits(s))
            assertEquals(c.suspects.size, c.suspects.map { it.folk }.distinct().size); assertTrue(c.witness !in c.suspects.map { it.folk } && c.sleeper !in c.suspects.map { it.folk })
        }
    }

    /** La phrase, relue mot à mot, dit vrai de l'animal tel qu'il est habillé en 3D. */
    @Test fun sentencesAreTrueOfTheAnimalOnScreen() {
        for (c in each) for (q in c.clues) for (s in c.suspects) {
            val a = s.actor(); val t = talk.clue(c.level, q).lowercase().trimEnd('.'); val hat = a.look.hat; val d = a.dress
            val tints = mapOf("rouge" to Tint.RED, "bleu" to Tint.BLUE, "bleue" to Tint.BLUE, "vert" to Tint.GREEN, "verte" to Tint.GREEN, "jaune" to Tint.YELLOW)
            fun named(p: String): Tint? = tints[p.substringAfterLast(' ')]
            fun colour(x: String): Long? = tints[x]?.let { if (t.contains("écharpe $x")) it.scarf else it.hat }
            fun one(p: String): Boolean = when {
                p == "pas de chapeau" -> hat != Hat.COOK && hat != Hat.WIZARD
                p == "pas d'écharpe" -> d.scarfless
                p == "pas de lunettes" -> hat != Hat.GLASSES
                p.startsWith("un chapeau, mais pas le ") -> (hat == Hat.COOK || hat == Hat.WIZARD) && d.hat != named(p)!!.hat
                p.startsWith("une écharpe, mais pas la ") -> !d.scarfless && d.scarf != named(p)!!.scarf
                p == "un chapeau" -> hat == Hat.COOK || hat == Hat.WIZARD
                p.startsWith("un chapeau ") -> (hat == Hat.COOK || hat == Hat.WIZARD) && d.hat == colour(p.substringAfterLast(' '))
                p == "une écharpe" -> !d.scarfless
                p.startsWith("une écharpe ") -> !d.scarfless && d.scarf == colour(p.substringAfterLast(' '))
                p == "une couronne" -> hat == Hat.CROWN
                p == "une fleur" -> hat == Hat.FLOWER
                p == "des lunettes" -> hat == Hat.GLASSES
                p == "un champignon" -> a.holds && a.look.foam == Foam.MALLET
                p == "une feuille" -> a.holds && a.look.foam == Foam.HAND
                p == "un bâton" -> a.holds && a.look.foam == Foam.FISH
                else -> error("phrase inconnue : $p")
            }
            val said = t.removePrefix("il n'a ").removePrefix("il a ").removePrefix("il tient ").removePrefix("il porte ").split(" et ").all { one(it) }
            assertEquals("« $t » pour $s", q.fits(s), said)
        }
    }

    @Test fun everyWordIsInTheVocabulary() {
        for (t in talk.everything()) for (b in talk.words.read(t)) if (b.word) { val p = talk.words.parts(b.text); assertNotNull("mot inconnu « ${b.text} » dans « $t »", p); assertEquals(b.text, p!!.joinToString("") { it.text }); assertTrue(p.any { s -> s.mute.any { !it } }) }
        assertTrue("vocabulaire de ${talk.words.size} mots", talk.words.size <= 300)
        val all = talk.everything(); for (c in each) { for (q in c.clues) assertTrue(talk.clue(c.level, q) in all); c.steps.forEachIndexed { i, s -> if (s == Step.SEARCH) assertTrue(talk.hint(c.level, c.spots[i]!!, c.away[i]) in all) } }
    }

    @Test fun sentencesStayShort() { for (t in talk.everything()) for (part in t.split(". ")) assertTrue("trop long : $part", talk.words.read(part).count { it.word } <= 9) }

    @Test fun syllables() {
        assertEquals(listOf("cha", "peau"), talk.words.parts("chapeau")!!.map { it.text }); assertEquals(listOf("d'é", "charpe"), talk.words.parts("d'écharpe")!!.map { it.text })
        assertEquals(listOf("Re", "garde"), talk.words.parts("Regarde")!!.map { it.text }); assertTrue(talk.words.parts("tapis")!![1].mute.contentEquals(booleanArrayOf(false, false, true)))
        assertEquals(listOf("chaus", "sette"), talk.words.parts("chaussette")!!.map { it.text })
        assertEquals("Il a un chapeau.", talk.words.read("Il a un chapeau.").joinToString("") { it.text })
    }

    /** La chose cherchée tient dans sa cachette, dans le bon lieu, et n'est jamais là où l'enfant a déjà regardé. */
    @Test fun theThingIsNeverWhereTheChildLooked() {
        for (c in each) { val site = c.affair.site; for (s in c.spots.filterNotNull() + c.away.filterNotNull()) assertTrue("$s n'est pas dans ${c.affair}", s in site.spots)
            val home = c.affair.home; if (home != null) { assertEquals(home, c.goal(site.spots.toSet())); assertTrue(home !in site.spots); continue }
            assertNotNull(c.goal(c.spots.filterNotNull().toSet())); val open = HashSet<Spot>(); for (s in site.spots.shuffled(kotlin.random.Random(c.culprit))) { val k = c.goal(open); if (k != null) assertTrue(k !in open && k in site.big); open.add(s) }; assertEquals(null, c.goal(open)) }
    }

    /** La lettre dit où chercher, et la question a trois réponses différentes. */
    @Test fun everyStoryIsTold() {
        val all = talk.everything()
        for (a in Affair.entries) { val said = talk.answers(a); assertTrue(said.isEmpty() || said.distinct().size == 3); assertTrue(talk.title(a) in all)
            for (l in 1..Case.LEVELS) for (g in Speech.goals(a)) { val letter = talk.letter(l, a, g); assertTrue(letter.size in 2..3); assertTrue("$a : ${talk.task(l, a, g)}", talk.task(l, a, g) in letter); if (g != null && a.home == null) assertTrue(talk.place(g) in talk.task(l, a, g)) } }
        assertEquals(12, Affair.entries.map { talk.title(it) }.distinct().size); assertEquals(listOf(4, 4, 4), (0..2).map { c -> Affair.entries.count { it.chapter == c } })
    }

    /** Une affaire s'ouvre quand toutes celles d'avant sont résolues ; la récompense vient avec la quatrième. */
    @Test fun casesOpenOneAfterAnother() {
        var cases = 0; for (a in Affair.entries) { assertEquals(a, SleuthProgress.next(cases)); assertEquals(a.ordinal + 1, Affair.entries.count { SleuthProgress.open(cases, it) }); assertTrue(!SleuthProgress.won(cases, a.chapter)); cases = cases or (1 shl a.ordinal); assertEquals(a.ordinal % 4 == 3, SleuthProgress.won(cases, a.chapter)) }
        assertEquals(null, SleuthProgress.next(cases)); assertEquals(12, Affair.entries.count { SleuthProgress.open(cases, it) })
    }

    @Test fun replayingChangesTheJoker() { for (a in Affair.entries) for (l in 1..Case.LEVELS) { val all = (0L until 40L).map { Case.of(l, it, a) }; assertTrue(all.map { it.suspects[it.culprit].folk }.distinct().size >= 8); assertTrue(all.map { c -> c.clues.map { talk.clue(l, it) } }.distinct().size >= 25); assertEquals(all[3].suspects, Case.of(l, 3L, a).suspects) } }

    /** Deux enquêtes faciles de suite : un échelon de plus. Trop dure : un de moins. Jamais au-delà des quatre échelons. */
    @Test fun theLadderFollowsTheChild() {
        assertEquals(1 to 1, SleuthProgress.next(1, 0, 0, 1f)); assertEquals(2 to 0, SleuthProgress.next(1, 1, 1, 0.8f)); assertEquals(4 to 0, SleuthProgress.next(3, 1, 0, 1f)); assertEquals(4 to 1, SleuthProgress.next(4, 1, 0, 1f))
        assertEquals(1 to 0, SleuthProgress.next(2, 1, 9, 0.8f)); assertEquals(1 to 0, SleuthProgress.next(1, 0, 20, 0f)); assertEquals(2 to 0, SleuthProgress.next(2, 1, 4, 0.5f))
    }

    /** « Regarde derrière l'arbre » : l'arbre du bord se voit, écran debout ou couché. */
    @Test fun everyHidingPlaceFitsTheScreen() {
        val garden = listOf(floatArrayOf(0.68f, 0.05f, 0.30f, 0.36f), floatArrayOf(1.38f, 0.55f, -1.08f, 0.48f), floatArrayOf(1.56f, 0.24f, 0.46f, 0.44f), floatArrayOf(-1.98f, 0.75f, -0.92f, 0.55f))
        val th = kotlin.math.tan(Math.toRadians(15.0)); val c = kotlin.math.cos(Math.toRadians(13.0))
        for (asp in listOf(0.44f, 0.5625f, 0.625f, 1.6f, 1.78f, 2.2f)) for (fh in listOf(0.72f, 0.84f, 1f)) {
            val (ax, wide) = fitAll(garden, asp, 3.75f, 3.2f, 1f, fh, -0.5f, 13f); assertTrue("trop large : $wide", wide in 3.75f..5f)
            val d = maxOf(3.2 / (2 * th * fh), wide / (2 * th * asp))
            for (s in garden) { val x = 0.5 + (s[0] - ax) / (2 * th * asp * (d - (s[2] + 0.5) * c)); assertTrue("$asp $fh : $x", x in 0.05..0.95) }
        }
    }
}
