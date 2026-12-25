package com.goodbrainrot.app.ui.sleuth

import com.goodbrainrot.app.ui.forest.Foam
import com.goodbrainrot.app.ui.forest.Hat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseTest {
    private val each = sequence { for (l in 1..3) for (s in 0L until 6000L) yield(Case.of(l, s)) }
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
            fun colour(x: String): Long? = mapOf("rouge" to Tint.RED, "bleu" to Tint.BLUE, "bleue" to Tint.BLUE, "vert" to Tint.GREEN, "verte" to Tint.GREEN, "jaune" to Tint.YELLOW)[x]?.let { if (t.contains("écharpe $x")) it.scarf else it.hat }
            fun one(p: String): Boolean = when {
                p == "pas de chapeau" -> hat != Hat.COOK && hat != Hat.WIZARD
                p == "pas d'écharpe" -> d.scarfless
                p == "pas de lunettes" -> hat != Hat.GLASSES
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
        assertTrue("vocabulaire de ${talk.words.size} mots", talk.words.size <= 150)
        val all = talk.everything(); for (c in each) { for (q in c.clues) assertTrue(talk.clue(c.level, q) in all); c.steps.forEachIndexed { i, s -> if (s == Step.SEARCH) assertTrue(talk.hint(c.level, c.spots[i]!!, c.away[i]) in all) } }
    }

    @Test fun sentencesStayShort() { for (t in talk.everything()) for (part in t.split(". ")) assertTrue("trop long : $part", talk.words.read(part).count { it.word } <= 9) }

    @Test fun syllables() {
        assertEquals(listOf("cha", "peau"), talk.words.parts("chapeau")!!.map { it.text }); assertEquals(listOf("d'é", "charpe"), talk.words.parts("d'écharpe")!!.map { it.text })
        assertEquals(listOf("Re", "garde"), talk.words.parts("Regarde")!!.map { it.text }); assertTrue(talk.words.parts("tapis")!![1].mute.contentEquals(booleanArrayOf(false, false, true)))
        assertEquals("Il a un chapeau.", talk.words.read("Il a un chapeau.").joinToString("") { it.text })
    }

    @Test fun theCakeIsNeverWhereTheChildLooked() {
        for (c in each) { assertNotNull(c.cake(c.spots.filterNotNull().toSet())); val open = HashSet<Spot>(); for (s in Spot.entries.shuffled(kotlin.random.Random(c.culprit))) { val k = c.cake(open); if (k != null) assertTrue(k !in open && k.big); open.add(s) }; assertEquals(null, c.cake(open)) }
    }

    @Test fun replayingChangesTheJoker() { for (l in 1..3) { val all = (0L until 40L).map { Case.of(l, it) }; assertTrue(all.map { it.suspects[it.culprit].folk }.distinct().size >= 8); assertTrue(all.map { c -> c.clues.map { talk.clue(l, it) } }.distinct().size >= 25); assertEquals(all[3].suspects, Case.of(l, 3L).suspects) } }

    /** Deux enquêtes faciles de suite : un échelon de plus. Trop dure : un de moins. Jamais au-delà des trois échelons. */
    @Test fun theLadderFollowsTheChild() {
        assertEquals(1 to 1, SleuthProgress.next(1, 0, 0, 1f)); assertEquals(2 to 0, SleuthProgress.next(1, 1, 1, 0.8f)); assertEquals(3 to 1, SleuthProgress.next(3, 1, 0, 1f))
        assertEquals(1 to 0, SleuthProgress.next(2, 1, 9, 0.8f)); assertEquals(1 to 0, SleuthProgress.next(1, 0, 20, 0f)); assertEquals(2 to 0, SleuthProgress.next(2, 1, 4, 0.5f))
    }
}
