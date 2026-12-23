package com.goodbrainrot.app.ui.arena

import kotlin.random.Random

// ===========================================================================
// L'allure d'un compagnon : dix espèces de jouets, huit couleurs, des accessoires et des mousses. Rien ici ne change
// la force : c'est ce que l'enfant apprend qui compte (voir ArenaRules). Les clés sont enregistrées : ne pas les changer.
// ===========================================================================

internal enum class Kind(val key: String) { TUFT("tuft"), SPROUT("sprout"), CYCLO("cyclo"), FLOP("flop"), PLATES("plates"), CREST("crest"), CLOUD("cloud"), PRANCE("prance"), DROP("drop"), ASTRO("astro") }

/** Pelage, seconde couleur (ventre, visage), couleur vive (queue, crête, pieds). */
internal class Coat(val key: String, val main: Long, val pale: Long, val pop: Long)

internal val COATS = listOf(
    Coat("coral", 0xF4614F, 0xFFE3CE, 0xFFB03A), Coat("sun", 0xFFC21F, 0xFFF3CC, 0x2FB9B0), Coat("mint", 0x3CC48E, 0xE4FAD8, 0xFF7FA3), Coat("sky", 0x3E9BF0, 0xDFF2FF, 0xFFC53D),
    Coat("plum", 0x9A68E8, 0xF2E2FF, 0x5BD6C0), Coat("candy", 0xFF7DB2, 0xFFE9F1, 0x7C6BEE), Coat("snow", 0xF6EEE2, 0xFFFFFF, 0xF0614F), Coat("cocoa", 0xA8683F, 0xF6DDB9, 0x59C3E8)
)

/** Accessoire de tête ; [after] : au bout de combien de matchs joués (gagnés ou non) il arrive. */
internal enum class Hat(val key: String, val after: Int) { NONE("none", 0), PARTY("party", 0), BOW("bow", 0), CAP("cap", 1), GLASSES("glasses", 3), FLOWER("flower", 5), PHONES("phones", 8), CROWN("crown", 12), WIZARD("wizard", 17), COOK("cook", 23) }
/** Mousse tenue à la main : toutes se valent. */
internal enum class Foam(val key: String, val after: Int) { NOODLE("noodle", 0), PILLOW("pillow", 0), MALLET("mallet", 2), HAND("hand", 6), LOLLY("lolly", 10), FISH("fish", 15) }

internal data class Buddy(val kind: Kind, val coat: Int, val hat: Hat, val foam: Foam) {
    fun encode() = "${kind.key},${COATS[coat].key},${hat.key},${foam.key}"

    companion object {
        val FIRST = Buddy(Kind.TUFT, 0, Hat.NONE, Foam.NOODLE)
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
