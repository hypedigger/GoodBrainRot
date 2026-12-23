package com.goodbrainrot.app.ui

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max

// ===========================================================================
// Vroum — le RELIEF des circuits : tunnels, ponts et bosses, posés à des endroits propres à chaque circuit (mètres
// depuis le départ). Aucune dépendance Android : la hauteur de la route est testée sur JVM (VroumRoadTest).
// Rien ici ne change les règles du jeu : la route monte, descend et s'assombrit, les motifs restent les mêmes.
// ===========================================================================

internal enum class VKind { TUNNEL, BRIDGE, CREST }

/** Un ouvrage du circuit, de [a] à [b] (mètres). [h] : hauteur de la bosse, ou du dos d'âne d'un pont. */
internal class VFeat(val kind: VKind, val a: Float, val b: Float, val h: Float) {
    val mid: Float get() = (a + b) / 2f
}

/**
 * Tracé d'un circuit. Texte compact : `T300-440` tunnel, `B600-720` pont, `C840` bosse (demi-longueur [CREST_HALF]),
 * `C840*1.3` bosse plus haute. Règles respectées par tous les tracés (vérifiées par les tests) : jamais deux tunnels en vue
 * en même temps ; ni tunnel ni bosse dans la zone du grand événement (un géant y traverse la route) ; rien sur l'aire
 * d'arrivée.
 */
internal class VRoad(themeKey: String, private val endless: Boolean) {
    val feats: Array<VFeat> = (VROUM_LAYOUTS[themeKey] ?: "").split(" ").filter { it.isNotEmpty() }.map(::parse).toTypedArray()

    private fun parse(s: String): VFeat {
        val body = s.substring(1)
        if (s[0] == 'C') {
            val k = body.substringAfter('*', "1").toFloat(); val c = body.substringBefore('*').toFloat()
            // (Arcade : le tracé se répète sans tomber toujours au même endroit du relief de fond — bosses plus douces, on voit aussi loin)
            return VFeat(VKind.CREST, c - CREST_HALF, c + CREST_HALF, CREST_H * k * (if (endless) 0.7f else 1f))
        }
        val a = body.substringBefore('-').toFloat(); val b = body.substringAfter('-').toFloat()
        return VFeat(if (s[0] == 'T') VKind.TUNNEL else VKind.BRIDGE, a, b, if (s[0] == 'B') BRIDGE_H else 0f)
    }

    /** Position sur le tracé d'un point [zw] de la route. En Arcade le tracé se répète, calé sur les grands événements. */
    fun course(zw: Float): Float = if (!endless) zw else if (zw < LOOP_AT) -1f else (zw - LOOP_AT) % LOOP
    /** Décalage à ajouter à une position du tracé pour retrouver la route, au voisinage de [zw]. */
    fun base(zw: Float): Float = if (!endless) 0f else if (zw < LOOP_AT) LOOP_AT else zw - (zw - LOOP_AT) % LOOP

    /** Hauteur ajoutée au relief de fond par les bosses et le dos d'âne des ponts (m). */
    fun bump(zw: Float): Float {
        val c = course(zw)
        var y = 0f
        for (f in feats) if (f.h > 0f && c > f.a && c < f.b) y += f.h * (0.5f + 0.5f * cos(PI.toFloat() * (c - f.mid) * 2f / (f.b - f.a)))
        return y
    }

    /** 0..1 : profondeur du vide sous un pont (les berges descendent sur [BANK] mètres). */
    fun gap(zw: Float): Float {
        val c = course(zw)
        for (f in feats) if (f.kind == VKind.BRIDGE && c > f.a && c < f.b) { val k = (minOf(c - f.a, f.b - c) / BANK).coerceAtMost(1f); return k * k * (3f - 2f * k) }
        return 0f
    }
    fun over(kind: VKind, zw: Float, margin: Float = 0f): Boolean {
        val c = course(zw)
        for (f in feats) if (f.kind == kind && c > f.a - margin && c < f.b + margin) return true
        return false
    }
    /** 0 au jour, 1 au cœur d'un tunnel : la lumière du jour entre d'une vingtaine de mètres. */
    fun dark(zw: Float): Float {
        val c = course(zw)
        for (f in feats) if (f.kind == VKind.TUNNEL && c > f.a && c < f.b) return (minOf(c - f.a, f.b - c) / DAYLIGHT).coerceIn(0f, 1f)
        return 0f
    }
    /** Lueur des lampes d'un tunnel au point [zw] : 1 juste dessous, 0 entre deux. */
    fun lamp(zw: Float): Float { val u = (((zw % LAMP) + LAMP) % LAMP) / LAMP; val g = 1f - abs(u - 0.5f) * 2f; return g * g }

    /** Le bolide vient-il de passer le sommet d'une bosse entre [z0] et [z1] ? Rend sa hauteur relative (0 = non). */
    fun crestPassed(z0: Float, z1: Float): Float {
        val c0 = course(z0); val c1 = course(z1)
        for (f in feats) if (f.kind == VKind.CREST) { val top = f.mid + 4f; if (c0 < top && c1 >= top) return f.h / CREST_H }
        return 0f
    }

    /** La caméra prend un peu de hauteur en abordant une bosse, pour voir par-dessus : mètres à ajouter quand elle est en [zw]. */
    fun cameraLift(zw: Float): Float = 0.8f * bump(zw + 50f)

    companion object {
        const val CREST_HALF = 74f
        const val CREST_H = 4.2f
        const val BRIDGE_H = 1.6f
        const val BANK = 16f
        const val DAYLIGHT = 22f
        const val LAMP = 20f
        /** Arcade : le tracé commence là et se répète ; les grands événements (1 300 m puis tous les 2 200 m) y tombent au
         *  même endroit que dans une Course (840 m). */
        const val LOOP_AT = 460f
        const val LOOP = 2200f
        /** zone du tracé que traverse le géant du grand événement (m) */
        const val SET_A = 880f; const val SET_B = 1190f
    }
}

/**
 * Les vingt tracés. Chacun a sa propre suite d'ouvrages ; les circuits à géant marcheur n'ont pas de pont dans sa zone. Les
 * bosses sont placées là où le relief de fond ne s'ajoute pas à elles : on voit la route aussi loin que sur le plat.
 */
internal val VROUM_LAYOUTS: Map<String, String> = mapOf(
    "forest" to "B310-440 C570 T1270-1430 C1590",
    "night" to "C350 T480-660 B1240-1370 C1600",
    "volcano" to "B300-430 T560-740 C1400 B1500-1630",
    "tokyo" to "C340 B450-640 T1240-1450 C1610",
    "snow" to "T310-460 C570 C770 B1240-1380 C1600",
    "beach" to "C350 C560 B900-1180 T1360-1510 C1620",
    "desert" to "C360*1.15 T560-720 C1390*1.15 B1490-1640",
    "city" to "T300-480 C580 B1230-1430 C1610",
    "space" to "C350*1.3 B460-630 T1240-1410 C1610*1.3",
    "ocean" to "T290-560 C760 T1240-1470 C1610",
    "candy" to "C340 B440-560 C760 T1230-1380 C1600",
    "farm" to "B300-420 C570 C770 T1240-1370 C1590",
    "jungle" to "T310-480 B610-750 C1400 T1500-1650",
    "dino" to "C340 T450-620 C770 B1240-1370 C1600",
    "spooky" to "B290-410 C560 T660-840 C1390 T1500-1650",
    "circuit" to "C350 B470-590 C770 T1230-1410 C1600",
    "ice" to "C360 T460-640 B1240-1390 C1600",
    "works" to "T290-420 C560 B650-790 C1390 C1600",
    "sky" to "B300-470 C580 C770 T1240-1390 C1610",
    "cyber" to "C360 T460-670 B1230-1430 C1610",
)
