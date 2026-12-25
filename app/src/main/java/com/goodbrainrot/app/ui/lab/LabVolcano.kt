package com.goodbrainrot.app.ui.lab

import kotlin.math.min

/**
 * Bicarbonate et vinaigre, en doses (calcul pur). Ils se consomment ensemble, dose pour dose : celui qui manque arrête tout, et en
 * remettre fait repartir la mousse, comme en vrai. Le gaz s'échappe aussitôt sans liquide vaisselle ; avec, il reste pris dans les
 * bulles et la mousse gonfle et tient. Rien ne chauffe : le mélange refroidit même un peu.
 */
internal class VolcanoMix {
    enum class Size { NONE, BURP, VOLCANO, FLOOD }
    var soda = 0f; private set; var vinegar = 0f; private set
    /** Gouttes de liquide vaisselle, de 0 à [SOAP_MAX]. */
    var soap = 0f; private set
    /** Mousse sortie depuis le début (dm³), et ce qui sort à l'instant (dm³ par seconde). */
    var made = 0f; private set; var rate = 0f; private set
    /** Eau et sel qui restent au fond quand tout a réagi. */
    var spent = 0f; private set
    private var r = 1f; private var g = 1f; private var b = 1f; private var dye = 0f
    /** Couleur du mélange : blanc cassé tant qu'on n'y a rien mis ; deux couleurs se mélangent. */
    val rgb: Int get() { val k = min(1f, dye); fun c(x: Float, w: Float) = ((w + (x - w) * k).coerceIn(0f, 1f) * 255f).toInt()
        return (c(r, 0.97f) shl 16) or (c(g, 0.965f) shl 8) or c(b, 0.94f) }
    val coloured: Boolean get() = dye > 0f
    /** 0 : la mousse retombe tout de suite ; 1 : elle tient. */
    val body: Float get() = min(1f, soap)
    val busy: Boolean get() = rate > 0.02f
    val size: Size get() = if (made < 0.012f) Size.NONE else if (made < BURP) Size.BURP else if (made < FLOOD) Size.VOLCANO else Size.FLOOD
    /** Hauteur du mélange dans le cratère, 0 à 1. */
    val level: Float get() = min(1f, (soda * 0.55f + vinegar * 0.45f + spent * 0.30f + soap * 0.05f) / 3f)

    fun addSoda(d: Float) { soda = min(MAX, soda + d) }
    fun addVinegar(d: Float) { vinegar = min(MAX, vinegar + d) }
    fun addSoap(d: Float) { soap = min(SOAP_MAX, soap + d) }
    fun addDye(rgb: Int, d: Float = 0.5f) { val w = d / (dye + d); r += (((rgb shr 16) and 255) / 255f - r) * w; g += (((rgb shr 8) and 255) / 255f - g) * w; b += ((rgb and 255) / 255f - b) * w; dye += d }
    fun reset() { soda = 0f; vinegar = 0f; soap = 0f; made = 0f; rate = 0f; spent = 0f; r = 1f; g = 1f; b = 1f; dye = 0f }

    /** Avance de [dt] secondes ; rend la mousse produite (dm³). */
    fun step(dt: Float): Float {
        val both = min(soda, vinegar); if (both <= 1e-4f) { soda = if (soda < 1e-4f) 0f else soda; rate *= 0.85f; if (rate < 1e-3f) rate = 0f; return 0f }
        // ça démarre vite, puis s'essouffle à mesure que les deux s'épuisent
        val used = min(both, dt * (0.05f + 0.21f * both + 0.16f * both * both)); soda -= used; vinegar -= used; spent += used; val v = used * (THIN + (RICH - THIN) * body); made += v; rate += (v / dt - rate) * min(1f, dt * 8f); return v
    }
    companion object {
        const val MAX = 3f; const val SOAP_MAX = 2f
        /** Volume de mousse pour une dose, sans puis avec liquide vaisselle. */
        const val THIN = 0.26f; const val RICH = 1.05f
        /** En dessous : un petit rot ; au-dessus de [FLOOD] : l'établi est recouvert. */
        const val BURP = 0.30f; const val FLOOD = 1.35f
    }
}
