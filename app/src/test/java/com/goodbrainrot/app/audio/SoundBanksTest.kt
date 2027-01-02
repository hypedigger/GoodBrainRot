package com.goodbrainrot.app.audio

import com.goodbrainrot.app.ui.arena.ArenaMix
import com.goodbrainrot.app.ui.cubes.CubeMix
import com.goodbrainrot.app.ui.duel.DuelMix
import com.goodbrainrot.app.ui.jelly.JellySfx
import com.goodbrainrot.app.ui.jump.JumpSound
import com.goodbrainrot.app.ui.marble.MarbleMix
import com.goodbrainrot.app.ui.sling.SlingMix
import com.goodbrainrot.app.ui.toss.TossSound
import com.goodbrainrot.app.ui.trail.TRAIL_SOUNDS
import com.goodbrainrot.app.ui.words.WordsSounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SoundBanksTest {
    /** Un jeu dont la banque changerait de préfixe ne la chargerait plus à son ouverture. */
    @Test fun everyLazyBankIsTheOneItsGameAsksFor() {
        val games = setOf(JumpSound.PREFIX, ArenaMix.PREFIX, SlingMix.PREFIX, TossSound.PREFIX, "yb_", "ym_", JellySfx.PREFIX, MarbleMix.PREFIX, BodySfx.PREFIX, CubeMix.PREFIX, DuelMix.PREFIX, TRAIL_SOUNDS, WordsSounds.PREFIX, "rn_", "bo_") + com.goodbrainrot.app.ui.pegs.PegWorld.entries.map { com.goodbrainrot.app.ui.pegs.PegSounds.PREFIX + it.key }
        assertEquals(games, SoundBanks.LAZY.toSet() - "fr_")
    }

    @Test fun sharedSoundsBelongToNoBank() {
        for (k in listOf("gz_coin", "vv_star", "hs_cat_purr", "bt_hop", "rl_wood_1", "sh_x", "mi_pick")) assertNull(k, SoundBanks.of(k))
        assertEquals("sl_", SoundBanks.of("sl_win"))
    }
}
