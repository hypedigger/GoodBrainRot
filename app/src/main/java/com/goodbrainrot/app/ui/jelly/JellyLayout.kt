package com.goodbrainrot.app.ui.jelly

import kotlin.math.max
import kotlin.math.min

/**
 * Où va chaque chose, en pixels de la vue (bord à bord ; [l], [t], [r], [b] = barres du système). Un seul calcul pour la 3D
 * et pour les boutons posés dessus : ils ne se décalent jamais.
 */
internal class JellyLayout(val w: Float, val h: Float, val dp: Float, val l: Float, val t: Float, val r: Float, val b: Float) {
    val land = w > h
    private val sw = w - l - r; private val sh = h - t - b
    /** Taille des choses : 1 sur un téléphone, jusqu'à 1,75 sur une tablette. */
    val big = (min(w, h) / dp / 400f).coerceIn(0.85f, 1.75f)
    val u = dp * big

    // ---------------------------------------------------------------- plateau
    var cell = 1f; private set
    var bx = 0f; private set
    var by = 0f; private set
    var cols = 7; private set
    var rows = 7; private set
    val goalX = FloatArray(4); val goalY = FloatArray(4)
    var goalS = 1f; private set
    var goals = 0; private set
    /** Hauteur du bandeau du haut (retour, numéro du niveau). */
    val bar = 60f * dp

    fun board(cols: Int, rows: Int, goals: Int, baskets: Boolean) {
        this.cols = cols; this.rows = rows; this.goals = goals
        val foot = if (baskets) 0.62f else 0.12f
        if (!land) {
            goalS = min(74f * u, sw / max(3.2f, goals + 0.6f))
            val zone = if (goals > 0) goalS * 1.46f else 0f
            val top = t + bar + zone
            val free = h - b - top - 8f * u
            cell = min(sw * 0.94f / (cols + 0.35f), free / (rows + 0.35f + foot))
            // (un petit plateau ne grossit pas au point de paraître vide)
            cell = min(cell, sw * 0.94f / 5.6f)
            bx = l + (sw - cell * cols) / 2f
            val hgt = cell * (rows + foot)
            by = top + cell * 0.18f + max(0f, (free - hgt - cell * 0.3f) * 0.42f)
            val gap = min(goalS * 1.45f, sw / max(goals, 1))
            for (i in 0 until goals) { goalX[i] = l + sw / 2f + (i - (goals - 1) / 2f) * gap; goalY[i] = top - zone + goalS * 0.52f + max(0f, by - top - cell * 0.18f) * 0.55f }
        } else {
            // à gauche, le bandeau du niveau et les buts ; à droite, le haut-parleur : le plateau ne passe jamais dessous
            val leftMin = 190f * dp; val rightMin = 62f * dp
            cell = min(min(sh * 0.95f / (rows + 0.35f + foot), sw * 0.60f / (cols + 0.35f)), (sw - leftMin - rightMin) / (cols + 0.35f))
            bx = l + max((sw - cell * cols) / 2f, leftMin + cell * 0.18f)
            by = t + (sh - cell * (rows + foot)) / 2f
            val left = bx - cell * 0.3f - l
            val room = sh - bar - 6f * dp
            goalS = min(min(78f * u, left / 2.15f), room / max(goals, 2) * 0.80f)
            for (i in 0 until goals) { goalX[i] = l + left * 0.5f - goalS * 0.42f; goalY[i] = t + bar + room * (i + 0.5f) / max(goals, 1) }
        }
    }

    // ---------------------------------------------------------------- chemin
    val nodeR = 34f * u
    val spacing = 104f * u
    private val sway = if (land) min(sh * 0.17f, 74f * u) else min(sw * 0.27f, 150f * u)
    /** Place du galet [i] (0 = le premier) quand le chemin est déroulé de [scroll] galets. */
    fun nodeX(i: Float, scroll: Float) = if (land) l + sw * 0.5f + (i - scroll) * spacing else l + sw / 2f + kotlin.math.sin(i * 0.92f) * sway
    fun nodeY(i: Float, scroll: Float) = if (land) t + bar + (sh - bar - 96f * u) * 0.60f + kotlin.math.sin(i * 0.92f) * sway * 0.8f else t + sh * 0.52f - (i - scroll) * spacing
    /** Combien de galets tiennent d'un côté du milieu. */
    val reach = (if (land) w else h) / spacing * 0.62f + 1f

    // ---------------------------------------------------------------- fête de fin
    val stageX = if (land) l + sw * 0.27f else l + sw / 2f
    val stageW = if (land) sw * 0.52f else sw
    val stageY = if (land) t + sh * 0.60f else t + sh * 0.40f
    val heroS = if (land) min(sh * 0.56f, stageW * 0.48f) else min(sw * 0.52f, sh * 0.27f)
}
