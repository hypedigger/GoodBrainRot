package com.goodbrainrot.app.ui.cubes

import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.AgeRules
import com.goodbrainrot.app.data.Rewards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CubePlansTest {
    @Test fun everyPlanCanBeBuilt() {
        assertEquals(CubePlans.ALL.size, CubePlans.ALL.map { it.id }.toSet().size)
        for (p in CubePlans.ALL.filter { it.kind != PlanKind.COUNT }) {
            val w = p.world(); assertFalse(p.id, p.done(w)); assertEquals(p.size, p.missing(w).size)
            for (i in p.order) assertTrue("${p.id} $i", w.place(p.cells[i]!!, CubeWorld.x(i), CubeWorld.y(i), CubeWorld.z(i))?.at?.single() == i); assertTrue(p.id, p.done(w))
        }
    }
    @Test fun mirrorsAreTrueMirrors() { for (p in CubePlans.ALL.filter { it.kind == PlanKind.MIRROR }) assertEquals(p.id, p.given.map { (i, k) -> CubeWorld.ix(19 - CubeWorld.x(i), CubeWorld.y(i), CubeWorld.z(i)) to k }.toMap(), p.cells) }
    @Test fun countingAlwaysOffersTheAnswer() { for (p in CubePlans.ALL.filter { it.kind == PlanKind.COUNT }) { assertEquals(3, p.answers.toSet().size); assertTrue(p.size in p.answers); assertTrue(p.answers.all { it > 0 }) } }
    @Test fun kitsAndPlansFollowTheAge() {
        val little = AgeRules.of(AgeBand.AGE_3_4).cubes; val big = AgeRules.of(AgeBand.AGE_7_PLUS).cubes; assertEquals(6, CubeKits.of(little.kit).size); assertEquals(21, CubeKits.of(big.kit).size); assertTrue(CubeKits.of(1).containsAll(CubeKits.of(0))); assertTrue(CubeKits.of(2).containsAll(CubeKits.of(1)))
        assertTrue(CubePlans.upTo(little.plans).size in 3..6); assertEquals(CubePlans.ALL.size, CubePlans.upTo(big.plans).size); assertTrue(Rewards.cubePlan(0, true) > Rewards.cubePlan(2, false))
    }
}
