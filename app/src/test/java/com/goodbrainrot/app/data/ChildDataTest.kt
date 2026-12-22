package com.goodbrainrot.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Un [ChildStore] en mémoire, avec de vraies transactions ; [failAfter] écritures, il tombe en panne. */
internal class MemoryStore(var failAfter: Int = Int.MAX_VALUE) : ChildStore {
    var data = HashMap<String, HashMap<String, String>>()
    var flags = HashSet<String>()
    override fun load(profileId: String): Map<String, String> = data[profileId] ?: emptyMap()
    override fun put(profileId: String, values: Map<String, String?>) {
        if (failAfter-- <= 0) error("panne")
        val d = data.getOrPut(profileId) { HashMap() }
        for ((k, v) in values) if (v == null) d.remove(k) else d[k] = v
    }
    override fun delete(profileId: String) { data.remove(profileId) }
    override fun hasFlag(name: String) = name in flags
    override fun setFlag(name: String) { flags.add(name) }
    override fun transaction(block: () -> Unit) {
        val d = HashMap(data.mapValues { HashMap(it.value) }); val f = HashSet(flags)
        try { block() } catch (e: Throwable) { data = d; flags = f; throw e }
    }
}

/** Reprise des données communes à l'appareil : rien ne se perd, chacun a les siennes, une seule fois. */
class ChildDataTest {
    private val settings: Map<String, Any?> = mapOf(
        // à l'enfant
        "vroum_coins" to 640, "vroum_coins_total" to 2100, "vroum_owned" to "v_trex|paint_p40", "vroum_stars" to "forest_c1:3|night_a0:2",
        "vroum_missions" to "forest_0|forest_1", "vroum_stickers" to "c_forest|s_vf_car", "vroum_look" to "paint_trex:p40|trail:fire",
        "vroum_endless" to true, "vroum_tuto_seen" to true, "vroum_vehicle" to 6, "vroum_ghost_forest_1" to "6;81.20;0:1,12:1",
        "garden_coins" to 310, "garden_manual" to 3, "garden_electric" to 1, "garden_tool" to 11, "garden_prec" to "0:92|6:71",
        "garden_streak" to 4, "garden_last_day" to "2026-12-20", "garden_bonus_day" to "2026-12-20",
        // déjà rangé par profil
        "learn_done_a" to "piano:ode", "learn_done_b" to "xylophone:mary|piano:twinkle", "bubbles_duration_a" to 60, "vroum_difficulty_b" to 2,
        // à l'appareil
        "vol_music" to 0.4f, "baby_mode" to true, "boat_scheme" to 1, "quiz_questions" to 12, "usage_count" to 33, "bubbles_duration" to 90
    )
    private val scores: Map<String, Any?> = mapOf("bubbles" to "20/12/26:140|19/12/26:90", "vroum" to "18/12/26:5200", "stars" to "")

    private fun migrated(vararg ids: String) = MemoryStore().also { ChildMigration.run(it, ids.toList(), settings, scores) }

    @Test
    fun a_single_profile_gets_everything() {
        val d = migrated("a").load("a")
        assertEquals("640", d["vroum_coins"]); assertEquals("310", d["garden_coins"])
        assertEquals("v_trex|paint_p40", d["vroum_owned"]); assertEquals("c_forest|s_vf_car", d["vroum_stickers"])
        assertEquals("3", d["garden_manual"]); assertEquals("1", d["garden_electric"])
        assertEquals("1", d["vroum_endless"]); assertEquals("6;81.20;0:1,12:1", d["vroum_ghost_forest_1"])
        assertEquals("20/12/26:140|19/12/26:90", d["score:bubbles"]); assertEquals("18/12/26:5200", d["score:vroum"])
        // toutes les anciennes clés d'enfant sont passées, valeur pour valeur
        for (k in ChildKeys.FORMER_SETTINGS) assertEquals(k, ChildMigration.encode(settings[k]), d[k])
    }

    @Test
    fun several_profiles_each_get_a_copy_and_keep_their_own_choices() {
        val s = migrated("a", "b")
        for (id in listOf("a", "b")) {
            assertEquals("640", s.load(id)["vroum_coins"]); assertEquals("v_trex|paint_p40", s.load(id)["vroum_owned"])
            assertEquals("18/12/26:5200", s.load(id)["score:vroum"])
        }
        assertEquals("piano:ode", s.load("a")["learn_done"]); assertEquals("60", s.load("a")["bubbles_duration"]); assertNull(s.load("a")["vroum_difficulty"])
        assertEquals("xylophone:mary|piano:twinkle", s.load("b")["learn_done"]); assertEquals("2", s.load("b")["vroum_difficulty"])
        // deux copies, pas une seule partagée : ce que dépense l'un ne touche pas l'autre
        s.put("a", mapOf("vroum_coins" to "0"))
        assertEquals("640", s.load("b")["vroum_coins"])
    }

    @Test
    fun device_settings_stay_on_the_device() {
        val d = migrated("a").load("a")
        for (k in listOf("vol_music", "baby_mode", "boat_scheme", "quiz_questions", "usage_count")) assertFalse(k, k in d)
    }

    @Test
    fun migration_runs_once() {
        val s = migrated("a")
        s.put("a", mapOf("vroum_coins" to "5"))
        ChildMigration.run(s, listOf("a", "new"), settings, scores)       // lancements suivants
        assertEquals("5", s.load("a")["vroum_coins"])
        assertTrue(s.load("new").isEmpty())                                  // un profil créé après part de zéro
    }

    @Test
    fun a_failure_leaves_nothing_behind_and_is_retried() {
        val s = MemoryStore(failAfter = 1)                                   // la copie du deuxième profil échoue
        assertTrue(runCatching { ChildMigration.run(s, listOf("a", "b"), settings, scores) }.isFailure)
        assertTrue(s.load("a").isEmpty()); assertFalse(s.hasFlag(ChildMigration.FLAG))
        s.failAfter = Int.MAX_VALUE
        ChildMigration.run(s, listOf("a", "b"), settings, scores)
        assertEquals("640", s.load("a")["vroum_coins"]); assertEquals("640", s.load("b")["vroum_coins"])
    }

    @Test
    fun old_values_are_left_untouched_for_an_older_version() {
        val before = HashMap(settings); val scoresBefore = HashMap(scores)
        migrated("a", "b")
        assertEquals(before, settings); assertEquals(scoresBefore, scores)
    }

    @Test
    fun new_install_starts_empty() {
        val s = MemoryStore(); ChildMigration.run(s, listOf("a"), emptyMap(), emptyMap())
        assertTrue(s.load("a").isEmpty()); assertTrue(s.hasFlag(ChildMigration.FLAG))
    }

    @Test
    fun deleting_a_profile_only_removes_its_own_data() {
        val s = migrated("a", "b"); s.delete("a")
        assertTrue(s.load("a").isEmpty()); assertEquals("640", s.load("b")["vroum_coins"])
    }
}
