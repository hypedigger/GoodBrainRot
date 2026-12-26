package com.goodbrainrot.app.ui.boa

import org.junit.Assert.assertTrue
import org.junit.Test

/** Les objets du jardin : pas un sommet perdu (un seul efface l'ombre de l'objet). */
class BoaPropsTest {
    @Test fun `every prop has a finite reach`() { BoaProps.build(); for (k in BoaProps.ALL) assertTrue(k.id, k.near!!.reach.isFinite() && k.near!!.reach > 0f) }
}
