package com.goodbrainrot.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

class DrawDocTest {
    /** Un dessin illisible n'est jamais réécrit : la feuille neuve a son propre dossier, à côté. */
    @Test fun `a sheet that starts again leaves the old folder alone`() {
        val doc = DrawDoc("1_blank_p", false, null, File("drawings", "1_blank_p"))
        doc.restart("2_blank_p")
        assertEquals("2_blank_p", doc.id); assertEquals(File("drawings", "2_blank_p"), doc.dir)
    }
}
