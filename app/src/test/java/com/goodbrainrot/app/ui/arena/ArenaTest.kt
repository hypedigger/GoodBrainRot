package com.goodbrainrot.app.ui.arena

import com.goodbrainrot.app.ui.forest.*
import com.goodbrainrot.app.data.AgeBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Les Copains Boing : des milliers de matchs joués par des enfants imaginaires, du spectateur au champion. */
class ArenaTest {
    /**
     * Un enfant : [see] chance de réagir à un élan, [late] retard moyen et [shake] tremblement (s) ; [aim] chance de viser l'anneau.
     * [mash] : il tape partout, [mash] fois par seconde.
     */
    private class Kid(val name: String, val see: Float, val late: Float, val shake: Float, val aim: Float, val mash: Float = 0f)
    private val watcher = Kid("regarde", 0f, 0f, 0f, 0f)
    private val masher = Kid("tape partout", 0f, 0f, 0f, 0f, 4f)
    private val small = Kid("petit", 0.5f, 0.18f, 0.22f, 0.2f)
    private val middle = Kid("moyen", 0.7f, 0.05f, 0.13f, 0.5f)
    private val sharp = Kid("champion", 0.95f, 0f, 0.06f, 0.9f)

    private fun knows(n: Int): Learning = Learning(Power.LEARNT.take(n).associateWith { if (it == Power.LULLABY) 1 else 3 }, n * 4)

    private fun play(kid: Kid, l: Learning, rival: Rival, help: ArenaHelp, seed: Int): ArenaSim {
        val s = ArenaSim(ArenaRules.champion(l, emptyList()), rival.boxer, seed.toLong(), help.window)
        val rnd = Random(seed * 31L + 7); var plan = -9f; var was = false; var shot = -1f; var next = 0f
        while (!s.done) {
            s.step(ArenaSim.STEP)
            assertTrue("sans fin", s.time < 70f)
            if (kid.mash > 0f) { if (s.time > next) { next = s.time + (0.6f + 0.8f * rnd.nextFloat()) / kid.mash; if (help.oneButton || rnd.nextBoolean()) { if (help.oneButton) s.act() else s.hop() } else s.power() }; continue }
            val d = s.threat(s.me)
            if (d >= 0f && !was) plan = if (rnd.nextFloat() < kid.see) 0.24f - kid.late + (rnd.nextFloat() - 0.5f) * 2f * kid.shake else -9f
            was = d >= 0f
            if (d >= 0f && plan > -5f && d <= maxOf(plan, 0.01f)) { s.hop(); plan = -9f }
            if (s.me.ready >= 0f && s.me.asked == null && kid.aim > 0f) {
                if (shot < 0f) shot = if (rnd.nextFloat() < kid.aim) ArenaSim.RING + (rnd.nextFloat() - 0.5f) * 2f * kid.shake else 0.4f + rnd.nextFloat()
                if (s.me.ready >= shot) { s.power(); shot = -1f }
            }
        }
        return s
    }

    private class Season(val wins: Float, val worst: Int, val time: List<Float>, val gap: List<Float>)
    /** [runs] enfants jouent [games] matchs d'affilée, avec l'adaptation du jeu. */
    private fun season(kid: Kid, age: AgeBand, known: Int, runs: Int = 60, games: Int = 40): Season {
        val help = ArenaHelp.of(age); val l = knows(known); var wins = 0; var worst = 0; val times = ArrayList<Float>(); val gaps = ArrayList<Float>()
        for (r in 0 until runs) {
            var grade = help.start; var losses = 0
            for (g in 0 until games) {
                val s = play(kid, l, ArenaRules.rival(l, grade, losses, g % 5 == 4, help, r * 1000 + g), help, r * 1000 + g)
                times.add(s.time); gaps.add(minOf(s.me.laugh, s.foe.laugh))
                if (s.won) { wins++; losses = 0 } else { losses++; worst = maxOf(worst, losses) }
                grade = ArenaRules.regrade(grade, s.won, s.margin)
            }
        }
        return Season(wins.toFloat() / (runs * games), worst, times.sorted(), gaps.sorted())
    }

    @Test
    fun thousands_of_matches_stay_short_close_and_kind() {
        val wrong = ArrayList<String>()
        for (age in AgeBand.entries) for (known in intArrayOf(0, 3, 9, 15)) for (kid in listOf(watcher, masher, small, middle, sharp)) {
            val s = season(kid, age, known); val n = s.time.size
            println("%-8s %2d pouvoirs %-13s gagne %.0f%%  pire série %d  durée %.0f/%.0f/%.0f s  second %.2f (1 sur 10 : %.2f)".format(age, known, kid.name, s.wins * 100, s.worst, s.time[n / 10], s.time[n / 2], s.time[n - 1], s.gap[n / 2], s.gap[n / 10]))
            if (s.wins !in 0.42f..0.985f) wrong.add("${kid.name} $age $known gagne ${s.wins}")
            if (s.worst > 4) wrong.add("${kid.name} $age $known : ${s.worst} défaites de suite")
            if (s.time[n - 1] > 55f || s.time[n / 10] < 11f) wrong.add("${kid.name} $age $known durée ${s.time[n / 10]}..${s.time[n - 1]}")
            if (s.gap[n / 2] < 0.5f || s.gap[n / 10] < 0.15f) wrong.add("${kid.name} $age $known à sens unique")
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** Face au même rival, bien viser et sauter à temps gagne nettement plus que regarder ou taper partout. */
    @Test
    fun timing_beats_luck() {
        val help = ArenaHelp.of(AgeBand.AGE_7_PLUS); val l = knows(6)
        fun rate(k: Kid) = (0 until 1500).count { play(k, l, ArenaRules.rival(l, 0.6f, 0, false, help, it), help, it).won } / 1500f
        val w = rate(watcher); val m = rate(masher); val s = rate(small); val mid = rate(middle); val c = rate(sharp)
        println("même rival : regarde $w, tape partout $m, petit $s, moyen $mid, champion $c")
        assertTrue(c > mid + 0.05f && mid > s && s > w && mid > w + 0.3f && c > m + 0.5f && c > 0.85f)
    }

    /** Apprendre aide toujours : à adresse égale, plus de pouvoirs et plus de mots font gagner davantage. */
    @Test
    fun learning_helps() {
        val help = ArenaHelp.of(AgeBand.AGE_5_6)
        fun rate(n: Int): Float { val l = knows(n); val mild = knows(2); return (0 until 1500).count { play(middle, l, ArenaRules.rival(mild, 0.75f, 0, false, help, it), help, it).won } / 1500f }
        val a = rate(0); val b = rate(5); val c = rate(15)
        println("même rival, 0 / 5 / 15 pouvoirs : $a $b $c")
        assertTrue(b > a + 0.03f && c > b)
    }

    /** Aucun pouvoir n'écrase les autres : chacun, seul, face à tous. */
    @Test
    fun every_power_is_worth_it() {
        val help = ArenaHelp.of(AgeBand.UNSET); val base = knows(5); val rates = HashMap<Power, Float>()
        for (p in Power.entries) {
            var n = 0
            for (i in 0 until 1200) {
                val r = ArenaRules.rival(base, 0.28f, 0, false, help, i)
                val s = ArenaSim(Boxer(1.05f, 1f, 1f, 1.08f, listOf(p to 1)), r.boxer, i.toLong(), help.window)
                while (!s.done) { s.step(ArenaSim.STEP); if (s.me.ready > 1.3f) s.power() }
                if (s.won) n++
            }
            println("%-8s %.0f%%".format(p.key, n / 12f)); rates[p] = n / 1200f
        }
        assertTrue("$rates", rates.values.max() - rates.values.min() < 0.25f)
    }

    /** Le yéti roule sa boule de neige au lieu de faire la toupie, et lui seul. */
    @Test
    fun the_yeti_brings_the_snow() {
        for (k in Kind.entries) {
            val mine = ArenaRules.champion(knows(0), emptyList(), k).powers.map { it.first }; assertEquals("$k", listOf(if (k == Kind.YETI) Power.SNOW else Power.START), mine)
            for (i in 0 until 40) assertEquals("$k", k == Kind.YETI, Power.SNOW in ArenaRules.rival(knows(5), 0.5f, 0, false, ArenaHelp.of(AgeBand.UNSET), i, k).boxer.powers.map { it.first })
        }
        assertTrue(Power.SNOW !in knows(5).known); assertTrue(Power.SNOW !in Power.LEARNT)
    }

    /** Lourd et lent, mais ni meilleur ni moins bon : les deux côtés gagnent autant avec lui qu'avec un autre. */
    @Test
    fun the_yeti_is_heavy_but_fair() {
        val help = ArenaHelp.of(AgeBand.UNSET); val l = knows(3)
        fun rate(me: Kind, foe: Kind): Float { var n = 0
            for (i in 0 until 3000) { val s = ArenaSim(ArenaRules.champion(l, emptyList(), me), ArenaRules.rival(l, 0.35f, 0, false, help, i, foe).boxer, i.toLong(), help.window)
                while (!s.done) { s.step(ArenaSim.STEP); if (s.me.ready > 1.3f) s.power() }; if (s.won) n++ }
            return n / 3000f }
        val plain = rate(Kind.TUFT, Kind.FLOP); val mine = rate(Kind.YETI, Kind.FLOP); val his = rate(Kind.TUFT, Kind.YETI)
        println("yéti : sans lui %.3f, avec lui %.3f, contre lui %.3f".format(plain, mine, his))
        assertEquals(plain, mine, 0.05f); assertEquals(plain, his, 0.05f)
    }

    @Test
    fun words_give_powers_and_growth() {
        assertEquals(listOf(Power.START), knows(0).known)
        assertEquals(0, Power.LETTERS.level(2)); assertEquals(1, Power.LETTERS.level(3)); assertEquals(3, Power.RAINBOW.level(8))
        assertEquals(1, Power.LETTERS.missing(2)); assertEquals(2, Power.LETTERS.missing(3)); assertEquals(0, Power.LETTERS.missing(8))
        assertEquals(1, Power.LULLABY.level(1))
        assertEquals(0, Learning(emptyMap(), 5).growth); assertEquals(1, Learning(emptyMap(), 6).growth); assertEquals(4, Learning(emptyMap(), 90).growth)
        val l = Learning(mapOf(Power.LETTERS to 3, Power.SHAPES to 2, Power.DINO to 1), 6)
        assertEquals(Power.SHAPES, l.nearest { true }); assertEquals(Power.DINO, l.nearest { it != Power.SHAPES })
        assertEquals(setOf(Power.LETTERS, Power.START), ArenaRules.carried(l, listOf(Power.DINO)).toSet())
        assertTrue("au moins douze pouvoirs", Power.entries.size >= 12)
        assertEquals("un quiz, un pouvoir", Power.entries.count { it.quiz != null }, Power.entries.mapNotNull { it.quiz }.toSet().size)
    }

    @Test
    fun a_jump_in_time_avoids_everything() {
        val quiet = Boxer(1f, 1f, 1f, 1f, listOf(Power.START to 1)); val s = ArenaSim(quiet, Boxer(1f, 1f, 1f, 0f, listOf(Power.START to 1), windup = 0.8f), 3)
        while (!s.done) { s.step(ArenaSim.STEP); if (s.threat(s.me) in 0f..0.25f) s.hop() }
        assertTrue(s.won); assertEquals(0, s.foe.bonks)
    }
}
