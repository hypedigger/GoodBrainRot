package com.goodbrainrot.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** L'option « dessins » : chaque animal, véhicule et dinosaure a le sien, sinon l'appli montrerait un emoji. */
class DrawingsTest {
    private val main = File("src/main").takeIf { it.exists() } ?: File("app/src/main")
    private val drawings = File(main, "res").listFiles()!!.filter { it.name.startsWith("drawable") }
        .flatMap { it.list()!!.toList() }.map { it.substringBefore('.') }.toSet()

    @Test
    fun everything_has_a_drawing() {
        for (cat in listOf("animals", "vehicles", "dinos")) {
            val items = Regex("\"key\"\\s*:").split(File(main, "assets/content/$cat.json").readText()).drop(1)
            assertTrue(cat, items.isNotEmpty())
            val missing = items.mapNotNull { o ->
                val key = Regex("^\\s*\"([^\"]+)\"").find(o)!!.groupValues[1]
                val own = Regex("\"drawable\"\\s*:\\s*\"([^\"]+)\"").find(o)?.groupValues?.get(1)
                key.takeIf { "ic_$key" !in drawings && own !in drawings }
            }
            assertEquals("$cat sans dessin", emptyList<String>(), missing)
        }
    }
}
