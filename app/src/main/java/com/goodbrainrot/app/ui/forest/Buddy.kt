package com.goodbrainrot.app.ui.forest

import kotlin.random.Random

// ===========================================================================
// L'allure d'un compagnon : dix animaux de la forêt et un yéti, huit pelages, des coiffes et des trouvailles. Rien ici ne change
// la force : c'est ce que l'enfant apprend qui compte (voir ArenaRules). Les clés sont enregistrées : ne pas les changer.
// ===========================================================================

internal enum class Kind(val key: String) { TUFT("tuft"), SPROUT("sprout"), CYCLO("cyclo"), FLOP("flop"), PLATES("plates"), CREST("crest"), CLOUD("cloud"), PRANCE("prance"), DROP("drop"), ASTRO("astro"), YETI("yeti") }

/** Pelage, seconde couleur (ventre, visage), couleur vive (queue, crête, pieds). */
internal class Coat(val key: String, val main: Long, val pale: Long, val pop: Long)

internal val COATS = listOf(
    Coat("coral", 0x74473A, 0xEBCBA2, 0x2F7F78), Coat("sun", 0xC08A45, 0xF1DDB6, 0x3E6FA8), Coat("mint", 0x7E7F6C, 0xE0DBC6, 0xC2562E), Coat("sky", 0x5E6F92, 0xE4E0DA, 0xC42B22),
    Coat("plum", 0x5C4648, 0xD8C0B0, 0x7D9A3A), Coat("candy", 0xBF8F7C, 0xF2DDCB, 0x7A5391), Coat("snow", 0xE2D6C2, 0xFBF5EA, 0xB23A2E), Coat("cocoa", 0x674738, 0xD9B28A, 0xD0921F)
)

/** Accessoire de tête ; [after] : au bout de combien de matchs joués (gagnés ou non) il arrive. */
internal enum class Hat(val key: String, val after: Int) { NONE("none", 0), PARTY("party", 0), BOW("bow", 0), CAP("cap", 1), GLASSES("glasses", 3), FLOWER("flower", 5), PHONES("phones", 8), CROWN("crown", 12), WIZARD("wizard", 17), COOK("cook", 23) }
/** Trouvaille tenue à la main (fougère, pissenlit, champignon, grande feuille, pomme de pin, bâton moussu ; les clés datent des premières versions) : toutes se valent. */
internal enum class Foam(val key: String, val after: Int) { NOODLE("noodle", 0), PILLOW("pillow", 0), MALLET("mallet", 2), HAND("hand", 6), LOLLY("lolly", 10), FISH("fish", 15) }

internal data class Buddy(val kind: Kind, val coat: Int, val hat: Hat, val foam: Foam) {
    fun encode() = "${kind.key},${COATS[coat].key},${hat.key},${foam.key}"

    companion object {
        val FIRST = Buddy(Kind.TUFT, 7, Hat.NONE, Foam.NOODLE)
        fun decode(s: String): Buddy? {
            val p = s.split(","); if (p.size != 4) return null
            return Buddy(Kind.entries.firstOrNull { it.key == p[0] } ?: return null, COATS.indexOfFirst { it.key == p[1] }.takeIf { it >= 0 } ?: return null,
                Hat.entries.firstOrNull { it.key == p[2] } ?: Hat.NONE, Foam.entries.firstOrNull { it.key == p[3] } ?: Foam.NOODLE)
        }
        /** Un rival : jamais l'espèce ni la couleur de [mine] ; les grands rendez-vous portent la couronne. */
        fun rival(seed: Int, mine: Buddy, boss: Boolean): Buddy {
            val r = Random(seed * 104729L + 5)
            return Buddy(Kind.entries.filter { it != mine.kind }.random(r), COATS.indices.filter { it != mine.coat }.random(r),
                if (boss) Hat.CROWN else Hat.entries.filter { it != Hat.CROWN }.random(r), Foam.entries.filter { it != mine.foam }.random(r))
        }
    }
}

/** Ce que l'on peut lire sur le visage. */
internal enum class Mood { CALM, GLAD, LAUGH, FIERCE, OUCH, DIZZY, SLEEP, WOW }
