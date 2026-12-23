package com.goodbrainrot.app.ui.kart

import com.goodbrainrot.app.ui.garden.MB
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// Vroum 3D — LES BOLIDES ET LEURS PILOTES, sculptés en formes rondes et laquées.
//
// Repère d'un kart : -z devant, y en haut, 0 au sol sous son milieu ; 2,6 m de long. Les douze bolides de Vroum gardent leur
// silhouette (échelle du camion, grandes roues du tracteur, ailerons de la fusée, queue du dragon…). Aucun visage sur un
// véhicule : ce sont les animaux qui sourient. Les créatures conduisent un kart à leurs couleurs.
// ===========================================================================

/** Une roue : place, rayon, demi-largeur ; [steer] : elle braque. */
internal class KWheel(val x: Float, val y: Float, val z: Float, val r: Float, val w: Float, val steer: Boolean)
/** [far] : le même kart en formes plus simples, pour quand il est loin. */
internal class KartModel(val body: KMesh, val driver: KMesh, val wheels: List<KWheel>, val wheel: KMesh, val seat: Float, val color: Int, val far: KartModel? = null)

internal object KartModels {
    // les animaux pilotes
    const val RABBIT = 0; const val FOX = 1; const val OWL = 2; const val SQUIRREL = 3; const val PANDA = 4; const val CAT = 5; const val MOUSE = 6; const val FROG = 7
    const val DRAGON = 8; const val LION = 9; const val TREX = 10; const val BEAR = 11

    /** Couleur de carrosserie de chaque bolide (ordre de VEHICLES), puis sa deuxième couleur. */
    val BASE = intArrayOf(0x18C9A5, 0x1F7BFF, 0xEE2A2E, 0xFFC814, 0x56C043, 0x8A3FF0, 0xFFA01E, 0x3DB54A, 0xFF6FA8, 0xFF7A22, 0xFFBE0A, 0xA8653A)
    private val SECOND = intArrayOf(0xFFFFFF, 0xFFD23C, 0xFFFFFF, 0x2D3350, 0xFFFFFF, 0xFFD9A8, 0xD9540F, 0xFFE27A, 0x2FA5F5, 0x2E3446, 0x2E3446, 0xFFC53C)
    private val FREE = intArrayOf(FOX, OWL, SQUIRREL, PANDA, CAT, MOUSE, FROG)

    /** Pilote d'un bolide : les créatures conduisent le leur, l'enfant a le lapin, les autres se partagent les animaux restants. */
    fun driverOf(veh: Int, id: Int): Int = when (veh) { 5 -> DRAGON; 6 -> LION; 7 -> TREX; 11 -> BEAR; else -> if (id == 0) RABBIT else FREE[(id - 1) % FREE.size] }

    private fun mul(c: Int, k: Float): Int { fun ch(s: Int) = (((c shr s) and 255) * k).toInt().coerceIn(0, 255) shl s
        return 0xFF000000.toInt() or ch(16) or ch(8) or ch(0) }
    private fun f(vararg x: Float) = x

    private const val TYRE = 0x25222E; private const val CHROME = 0xDDE3F0; private const val DARK = 0x343046; private const val BUMP = 0xFBF7F2; private const val HUB = 0xFF9A1F

    fun build(veh: Int, animal: Int, color: Int, rival: Boolean = false): KartModel {
        if (rival) { val far = fine(0.32f) { build(veh, animal, color) }; return fine(0.8f) { build(veh, animal, color) }.let { KartModel(it.body, it.driver, it.wheels, it.wheel, it.seat, it.color, far) } }
        val c2 = SECOND[veh]; val seat = when (veh) { 1 -> 0.24f; 9 -> 0.20f; 4, 10 -> 0.10f; else -> 0f }
        val b = MB(); b.body(veh, color, c2, seat)
        val d = MB(); d.driver(animal, veh == 3, color)
        val hub = if (veh == 9 || veh == 10) 0xFFD23C else if (veh == 1) 0xFFD23C else if (veh == 8) 0x2FA5F5 else if (veh == 5) 0xFFC53C else HUB
        val w = MB(); w.wheel(hub, if (veh == 1 || veh == 9) 1 else 0)
        return KartModel(b.pack(), d.pack(), wheels(veh), w.pack(), seat, color)
    }

    private fun wheels(v: Int): List<KWheel> {
        fun four(fx: Float, fr: Float, fw: Float, fz: Float, rx: Float, rr: Float, rw: Float, rz: Float) = listOf(KWheel(-fx, fr, fz, fr, fw, true), KWheel(fx, fr, fz, fr, fw, true), KWheel(-rx, rr, rz, rr, rw, false), KWheel(rx, rr, rz, rr, rw, false))
        return when (v) {
            1 -> four(0.86f, 0.52f, 0.21f, -0.80f, 0.90f, 0.55f, 0.24f, 0.70f)
            3 -> four(0.52f, 0.33f, 0.12f, -0.95f, 0.70f, 0.38f, 0.19f, 0.70f)
            4, 10 -> listOf(-0.86f, -0.05f, 0.76f).flatMap { z -> listOf(KWheel(-0.80f, 0.35f, z, 0.35f, 0.20f, z < -0.5f), KWheel(0.80f, 0.35f, z, 0.35f, 0.20f, z < -0.5f)) }
            9 -> four(0.68f, 0.32f, 0.14f, -0.92f, 0.86f, 0.60f, 0.23f, 0.58f)
            else -> four(0.76f, 0.32f, 0.17f, -0.82f, 0.80f, 0.38f, 0.22f, 0.70f)
        }
    }

    /** Roue de rayon 1 et de demi-largeur 1 (mise à l'échelle au dessin), axe x. [kind] 1 : gros crampons. */
    private fun MB.wheel(hub: Int, kind: Int) {
        push(); rotate(90f, 0f, 0f, 1f)
        gloss(0.35f) { rgb(TYRE); spin(f(-1f, 0.55f, -1f, 0.74f, -0.86f, 0.90f, -0.55f, 0.99f, 0f, 1f, 0.55f, 0.99f, 0.86f, 0.90f, 1f, 0.74f, 1f, 0.55f), 28) }
        for (s in listOf(-1f, 1f)) {
            gloss(0.9f) { rgb(BUMP); torus(0f, s * 0.98f, 0f, 0.60f, 0.045f, 1f, 24, 6)
                rgb(hub); push(); if (s < 0) rotate(180f, 1f, 0f, 0f); spin(f(0.80f, 0.60f, 0.93f, 0.55f, 0.90f, 0.36f, 1.02f, 0.24f, 1.10f, 0.13f, 1.12f, 0f), 20)
                // cinq boulons : on voit la roue tourner
                rgb(BUMP); for (k in 0 until 5) { val a = k * 2f * PI.toFloat() / 5f; ball(cos(a) * 0.41f, 0.93f, sin(a) * 0.41f, 0.075f, 0.09f, 0.075f, 5, 8) }
                pop() } }
        gloss(0.25f) { rgb(0x35313F); val n = if (kind == 1) 14 else 18
            for (k in 0 until n) { push(); rotate(k * 360f / n, 0f, 1f, 0f); if (kind == 1) rbox(1f, 0f, 0f, 0.09f, 0.72f, 0.10f, 0.05f, 2) else rbox(0.985f, 0f, 0f, 0.03f, 0.62f, 0.05f, 0.02f, 1); pop() } }
        pop()
    }

    private fun MB.body(v: Int, c: Int, c2: Int, lift: Float) {
        push(); translate(0f, lift, 0f)
        val lo = mul(c, 0.72f)
        gloss(0.95f) {
            // la coque : un nez plongeant, des hanches rondes
            rgb(c); if (v == 3) loft(f(-1.10f, -0.85f, -0.45f, 0f, 0.45f, 0.95f), f(0.13f, 0.20f, 0.23f, 0.34f, 0.40f, 0.30f), f(0.20f, 0.17f, 0.15f, 0.15f, 0.16f, 0.24f), f(0.62f, 0.72f, 0.58f, 0.46f, 0.50f, 0.62f), 2.6f)
            else loft(f(-1.18f, -0.98f, -0.62f, -0.15f, 0.35f, 0.80f, 1.02f), f(0.20f, 0.31f, 0.38f, 0.46f, 0.50f, 0.46f, 0.38f), f(0.18f, 0.15f, 0.13f, 0.13f, 0.14f, 0.18f, 0.24f), f(0.36f, 0.46f, 0.56f, 0.50f, 0.47f, 0.60f, 0.56f), 3f)
            // les pontons
            if (v != 3) for (s in listOf(-1f, 1f)) { rgb(c); loft(f(-0.42f, -0.24f, 0.10f, 0.30f), f(0.12f, 0.19f, 0.20f, 0.13f), f(0.17f, 0.13f, 0.13f, 0.17f), f(0.36f, 0.45f, 0.46f, 0.38f), 3.2f, cx = s * 0.62f, seg0 = 16)
                rgb(c2); loft(f(-0.30f, 0f, 0.20f), f(0.05f, 0.075f, 0.05f), f(0.41f, 0.435f, 0.42f), f(0.45f, 0.475f, 0.46f), 2.4f, cx = s * 0.62f, seg0 = 10) }
            // une bande de la deuxième couleur sur le nez
            if (v != 3) { rgb(c2); loft(f(-1.10f, -0.92f, -0.62f, -0.34f), f(0.07f, 0.10f, 0.11f, 0.08f), f(0.34f, 0.40f, 0.48f, 0.48f), f(0.425f, 0.50f, 0.580f, 0.555f), 2.6f, seg0 = 12) }
        }
        gloss(0.8f) {
            // pare-chocs tout ronds, comme sur un jouet de manège
            rgb(BUMP); val w = if (v == 3) 0.30f else 0.56f
            path(f(-w, 0.30f, -1.06f, 0.075f, -w * 0.72f, 0.28f, -1.27f, 0.085f, 0f, 0.27f, -1.36f, 0.09f, w * 0.72f, 0.28f, -1.27f, 0.085f, w, 0.30f, -1.06f, 0.075f), 12)
            // (à l'arrière : un pare-chocs sombre et droit, des feux en barres, des sorties plates. Rien qui dessine deux yeux et une bouche)
            rgb(DARK); rbox(0f, 0.31f, 1.13f, 0.60f, 0.085f, 0.075f, 0.06f); rgb(BUMP); rbox(0f, 0.31f, 1.205f, 0.17f, 0.055f, 0.012f, 0.012f, 2); rgb(c2); rbox(0f, 0.31f, 1.215f, 0.14f, 0.030f, 0.010f, 0.01f, 1)
            // siège, moteur et volant
            rgb(DARK, 0.85f); rbox(0f, 0.50f, 0.22f, 0.33f, 0.09f, 0.32f, 0.08f)
            push(); translate(0f, 0.76f, 0.56f); rotate(-14f, 1f, 0f, 0f); rgb(mul(c2, 0.96f)); rbox(0f, 0f, 0f, 0.35f, 0.33f, 0.085f, 0.085f, 4); rgb(DARK); rbox(0f, 0.01f, -0.055f, 0.27f, 0.25f, 0.06f, 0.05f, 3); pop()
        }
        gloss(1f) {
            if (v != 8) { rgb(0x565C72); rbox(0f, 0.62f, 0.90f, 0.27f, 0.13f, 0.17f, 0.06f); rgb(CHROME); for (k in -2..2) rbox(k * 0.095f, 0.77f, 0.90f, 0.028f, 0.05f, 0.14f, 0.025f, 2)
                for (s in listOf(-1f, 1f)) { path(f(s * 0.22f, 0.55f, 0.92f, 0.05f, s * 0.34f, 0.56f, 1.02f, 0.05f, s * 0.42f, 0.64f, 1.10f, 0.05f), 12)
                    push(); translate(s * 0.43f, 0.70f, 1.18f); rotate(-38f, 1f, 0f, 0f); rbox(0f, 0f, 0f, 0.115f, 0.042f, 0.12f, 0.04f); rgb(0x1B1822); rbox(0f, 0f, 0.115f, 0.085f, 0.022f, 0.012f, 0.01f, 1); pop(); rgb(CHROME) } }
            rgb(DARK); path(f(0f, 0.50f, -0.42f, 0.03f, 0f, 0.80f, -0.20f, 0.03f), 8)
            push(); translate(0f, 0.82f, -0.19f); rotate(58f, 1f, 0f, 0f); rgb(0x2B2738); torus(0f, 0f, 0f, 0.20f, 0.036f, 1f, 24, 8); rgb(c); ball(0f, 0f, 0f, 0.07f, 0.04f, 0.07f, 6, 10); rgb(CHROME); rbox(0f, 0f, 0f, 0.18f, 0.015f, 0.02f, 0.012f, 1); pop()
        }
        // feux arrière et phares (de simples lampes rondes)
        gloss(1f) { for (s in listOf(-1f, 1f)) { val x = if (v == 3) 0.20f else 0.36f; rgb(DARK); rbox(s * x, 0.47f, 1.06f, 0.125f, 0.045f, 0.03f, 0.03f, 2); rgb(0xFF2B2B, 1.5f); rbox(s * x, 0.47f, 1.082f, 0.10f, 0.024f, 0.02f, 0.018f, 2)
            if (v != 3 && v != 8) { rgb(0xFFF3C8, 1.35f); ball(s * 0.27f, 0.42f, -1.02f, 0.07f, 0.07f, 0.05f, 8, 12); rgb(CHROME); torusZ(s * 0.27f, 0.42f, -1.03f, 0.078f, 0.016f) } } }
        extras(v, c, c2, lo)
        pop()
    }
    private fun MB.torusZ(x: Float, y: Float, z: Float, R: Float, r: Float) { push(); translate(x, y, z); rotate(90f, 1f, 0f, 0f); torus(0f, 0f, 0f, R, r, 1f, 18, 6); pop() }

    /** Ce qui fait reconnaître chaque bolide de Vroum. */
    private fun MB.extras(v: Int, c: Int, c2: Int, lo: Int) = when (v) {
        0 -> gloss(0.95f) {                                       // voiture de course : grand aileron, deux filets orange
            for (s in listOf(-1f, 1f)) { rgb(DARK); rbox(s * 0.36f, 0.86f, 1.02f, 0.03f, 0.22f, 0.09f, 0.025f, 2) }
            rgb(c); push(); translate(0f, 1.10f, 1.06f); rotate(12f, 1f, 0f, 0f); rbox(0f, 0f, 0f, 0.76f, 0.035f, 0.17f, 0.035f); pop()
            for (s in listOf(-1f, 1f)) { rgb(0xFF7A22); rbox(s * 0.77f, 1.09f, 1.05f, 0.035f, 0.13f, 0.21f, 0.035f); rbox(s * 0.20f, 1.143f, 1.06f, 0.05f, 0.010f, 0.13f, 0.01f, 1) }
        }
        1 -> gloss(0.95f) {                                       // monster truck : arceau, projecteurs, gros ressorts
            rgb(c2); for (s in listOf(-1f, 1f)) path(f(s * 0.44f, 0.45f, 0.72f, 0.05f, s * 0.44f, 1.30f, 0.64f, 0.05f, s * 0.36f, 1.42f, 0.60f, 0.05f, 0f, 1.45f, 0.59f, 0.05f), 10)
            rgb(c); rbox(0f, 1.52f, 0.58f, 0.40f, 0.075f, 0.075f, 0.06f); for (k in 0..3) { rgb(0xFFF3C8, 1.5f); ball((k - 1.5f) * 0.18f, 1.52f, 0.505f, 0.06f, 0.055f, 0.03f, 8, 12) }
            for (sx in listOf(-1f, 1f)) for (z in listOf(-0.72f, 0.66f)) { rgb(DARK); pill(sx * 0.42f, 0.28f, z, sx * 0.70f, 0.24f, z, 0.05f); rgb(0xFF4B3A); for (k in 0..3) { push(); translate(sx * 0.52f, 0.08f + k * 0.07f, z); torus(0f, 0f, 0f, 0.085f, 0.022f, 1f, 14, 6); pop() } }
            rgb(c); rbox(0f, 0.62f, 0.98f, 0.46f, 0.12f, 0.20f, 0.08f)
        }
        2 -> gloss(0.95f) {                                       // pompiers : échelle, gyrophares, lance enroulée
            rgb(c); rbox(0f, 0.66f, 0.92f, 0.50f, 0.20f, 0.24f, 0.07f); rgb(c2); rbox(0f, 0.62f, 0.92f, 0.515f, 0.05f, 0.255f, 0.04f)
            push(); translate(0f, 1.12f, 0.98f); rotate(24f, 1f, 0f, 0f); rgb(CHROME); for (s in listOf(-1f, 1f)) pill(s * 0.17f, -0.10f, -0.05f, s * 0.17f, 0.06f, 0.75f, 0.032f); for (k in 0..5) pill(-0.17f, -0.09f + k * 0.028f, 0.02f + k * 0.135f, 0.17f, -0.09f + k * 0.028f, 0.02f + k * 0.135f, 0.024f, seg = 8); pop()
            rgb(DARK); pill(0f, 0.80f, 0.98f, 0f, 1.04f, 0.98f, 0.09f)
            for (s in listOf(-1f, 1f)) { rgb(DARK); rbox(s * 0.40f, 0.88f, 0.86f, 0.09f, 0.03f, 0.09f, 0.02f, 2); rgb(0x2E8BFF, 1.8f); ball(s * 0.40f, 0.94f, 0.86f, 0.075f, 0.10f, 0.075f, 8, 12); push(); translate(s * 0.53f, 0.70f, 0.92f); rotate(90f, 0f, 0f, 1f); rgb(0xFFD23C); torus(0f, 0f, 0f, 0.10f, 0.035f, 1f, 18, 8); pop() }
        }
        3 -> gloss(1f) {                                          // moto : bulle, guidon, rétroviseurs, garde-boue
            rgb(0xBFE8FF); push(); translate(0f, 0.86f, -0.70f); rotate(-32f, 1f, 0f, 0f); rbox(0f, 0f, 0f, 0.20f, 0.20f, 0.02f, 0.02f); pop()
            rgb(CHROME); path(f(-0.42f, 0.92f, -0.36f, 0.035f, -0.20f, 0.90f, -0.52f, 0.035f, 0.20f, 0.90f, -0.52f, 0.035f, 0.42f, 0.92f, -0.36f, 0.035f), 10)
            for (s in listOf(-1f, 1f)) { rgb(DARK); pill(s * 0.36f, 0.92f, -0.40f, s * 0.47f, 0.92f, -0.32f, 0.05f); rgb(CHROME); path(f(s * 0.30f, 0.94f, -0.46f, 0.018f, s * 0.44f, 1.12f, -0.52f, 0.018f), 8); rgb(c); ball(s * 0.46f, 1.16f, -0.52f, 0.10f, 0.075f, 0.05f, 8, 12)
                rgb(c); push(); translate(s * 0.52f, 0.36f, -0.95f); arch(0.40f, 0.13f, 20f, 160f); pop(); rgb(c); push(); translate(s * 0.70f, 0.40f, 0.70f); arch(0.46f, 0.20f, 15f, 150f); pop(); rgb(DARK); pill(s * 0.20f, 0.34f, -0.90f, s * 0.46f, 0.34f, -0.95f, 0.04f) }
            rgb(0xFFF3C8, 1.4f); ball(0f, 0.55f, -1.15f, 0.11f, 0.11f, 0.07f, 10, 14)
        }
        4 -> gloss(0.85f) {                                       // char : tourelle à l'arrière, canon fleuri
            for (s in listOf(-1f, 1f)) { rgb(lo); loft(f(-1.15f, -0.9f, 0.85f, 1.05f), f(0.20f, 0.25f, 0.25f, 0.20f), f(0.44f, 0.50f, 0.50f, 0.44f), f(0.56f, 0.64f, 0.64f, 0.56f), 3f, cx = s * 0.80f, seg0 = 14) }
            rgb(c); push(); translate(0f, 0.74f, 0.98f); spin(f(-0.12f, 0.30f, -0.04f, 0.37f, 0.12f, 0.35f, 0.24f, 0.24f, 0.28f, 0.10f, 0.285f, 0f), 22); pop()
            rgb(lo); pill(0.62f, 0.72f, 0.4f, 0.62f, 0.78f, -0.75f, 0.075f); rgb(c); pill(0.62f, 0.78f, -0.74f, 0.62f, 0.785f, -0.92f, 0.10f)
            flower(0.62f, 0.79f, -1.06f, 0.075f, 0xFFFFFF); push(); translate(0f, 0.80f, 1.35f); rotate(180f, 0f, 1f, 0f); flower(0f, 0f, 0f, 0.07f, 0xFFFFFF); pop()
        }
        5 -> gloss(0.75f) {                                       // dragon : ailes, crête, queue
            for (s in listOf(-1f, 1f)) { rgb(c); path(f(s * 0.44f, 0.55f, 0.55f, 0.055f, s * 0.86f, 1.05f, 0.72f, 0.045f, s * 1.18f, 1.10f, 0.95f, 0.025f), 8); wing(s, mul(c, 0.82f)) }
            tail(c, 0.75f); spikes(c2)
        }
        6 -> gloss(0.55f) {                                       // lion : col de fourrure, queue à pompon
            rgb(c2); for (k in 0 until 11) { val a = PI.toFloat() * k / 10f; ball(cos(a) * 0.40f, 0.72f + sin(a) * 0.36f, 0.66f, 0.14f, 0.14f, 0.12f, 7, 10) }
            rgb(c); path(f(0f, 0.55f, 1.05f, 0.05f, 0f, 0.62f, 1.36f, 0.048f, 0.10f, 0.92f, 1.50f, 0.045f, 0.22f, 1.22f, 1.46f, 0.04f), 10); rgb(c2); ball(0.25f, 1.32f, 1.44f, 0.12f, 0.16f, 0.12f)
        }
        7 -> gloss(0.75f) { tail(c, 0.95f); spikes(mul(c, 0.66f)) }   // T-rex : queue et crête (pas de dents : un véhicule n'a pas de bouche)
        8 -> gloss(1f) {                                          // fusée : fuselage couché, hublots, ailerons, tuyère
            rgb(c); push(); translate(0f, 0.66f, 0.92f); rotate(90f, 1f, 0f, 0f); spin(f(-0.30f, 0.20f, -0.10f, 0.31f, 0.15f, 0.33f, 0.36f, 0.27f, 0.40f, 0.20f), 22); rgb(DARK); spin(f(0.38f, 0.20f, 0.44f, 0.17f, 0.56f, 0.25f, 0.54f, 0.22f, 0.42f, 0.12f), 20); rgb(0xFFB340, 1.7f); ball(0f, 0.44f, 0f, 0.13f, 0.03f, 0.13f, 6, 14); pop()
            for (k in 0..2) { push(); translate(0f, 0.66f, 1.02f); rotate(k * 90f - 90f, 0f, 0f, 1f); rgb(0xF0397F); rbox(0f, 0.42f, 0.10f, 0.035f, 0.20f, 0.20f, 0.035f); pop() }
            for (s in listOf(-1f, 1f)) { rgb(CHROME); push(); translate(s * 0.31f, 0.72f, 0.86f); rotate(90f, 0f, 0f, 1f); torus(0f, 0f, 0f, 0.10f, 0.025f, 1f, 18, 8); pop(); rgb(c2); ball(s * 0.305f, 0.72f, 0.86f, 0.04f, 0.09f, 0.09f, 8, 12) }
            rgb(0xF0397F); push(); translate(0f, 0.30f, -1.16f); rotate(-90f, 1f, 0f, 0f); spin(f(0f, 0.20f, 0.10f, 0.16f, 0.22f, 0.07f, 0.27f, 0f), 18); pop()
        }
        9 -> gloss(0.9f) {                                        // tracteur : cheminée, garde-boue, calandre
            for (s in listOf(-1f, 1f)) { rgb(c); push(); translate(s * 0.84f, 0.40f, 0.58f); arch(0.70f, 0.22f, 20f, 145f); pop() }
            rgb(DARK); path(f(0.24f, 0.45f, -0.72f, 0.045f, 0.24f, 1.18f, -0.72f, 0.045f, 0.27f, 1.30f, -0.66f, 0.05f), 10); rgb(CHROME); pill(0.24f, 0.72f, -0.72f, 0.24f, 0.98f, -0.72f, 0.07f)
            rgb(c); rbox(0f, 0.54f, -0.72f, 0.33f, 0.16f, 0.36f, 0.09f); rgb(c2); for (k in 0..3) rbox(0f, 0.43f + k * 0.07f, -1.085f, 0.22f, 0.02f, 0.02f, 0.018f, 1)
        }
        10 -> gloss(0.9f) {                                       // pelleteuse : bras plié et godet
            for (s in listOf(-1f, 1f)) { rgb(DARK); loft(f(-1.12f, -0.9f, 0.85f, 1.02f), f(0.18f, 0.23f, 0.23f, 0.18f), f(0.46f, 0.52f, 0.52f, 0.46f), f(0.56f, 0.63f, 0.63f, 0.56f), 3f, cx = s * 0.80f, seg0 = 14) }
            rgb(c); rbox(0f, 0.68f, 0.95f, 0.46f, 0.20f, 0.22f, 0.10f)
            rgb(c); path(f(-0.60f, 0.58f, 0.62f, 0.095f, -0.62f, 1.10f, 0.52f, 0.095f, -0.62f, 1.55f, 0.12f, 0.085f, -0.62f, 1.62f, -0.18f, 0.08f), 10); path(f(-0.62f, 1.62f, -0.18f, 0.075f, -0.62f, 1.30f, -0.62f, 0.065f, -0.62f, 1.10f, -0.80f, 0.06f), 10)
            rgb(CHROME); pill(-0.62f, 0.92f, 0.36f, -0.62f, 1.38f, 0.14f, 0.032f); pill(-0.62f, 1.66f, 0.10f, -0.62f, 1.42f, -0.46f, 0.030f)
            rgb(DARK); push(); translate(-0.62f, 0.98f, -0.86f); rotate(90f, 0f, 0f, 1f); arch(0.17f, 0.20f, 70f, 290f, 0.03f); pop()
        }
        else -> gloss(0.9f) {                                     // ours : pot de miel à l'arrière
            rgb(c2); push(); translate(0f, 0.62f, 0.96f); spin(f(0f, 0.20f, 0.06f, 0.28f, 0.20f, 0.31f, 0.34f, 0.27f, 0.40f, 0.23f), 22); rgb(BUMP); torus(0f, 0.40f, 0f, 0.235f, 0.045f, 1f, 22, 8); rgb(0xFFAA10); spin(f(0.38f, 0.22f, 0.46f, 0.15f, 0.48f, 0f), 18)
            for (k in 0 until 5) { val a = k * 1.2566f + 0.5f; pill(cos(a) * 0.27f, 0.36f, sin(a) * 0.27f, cos(a) * 0.315f, 0.24f - (k % 2) * 0.07f, sin(a) * 0.315f, 0.045f, seg = 8) }; rgb(0xB9702F); pill(0.05f, 0.42f, 0f, 0.26f, 0.80f, 0.06f, 0.028f); ball(0.28f, 0.83f, 0.065f, 0.07f); pop()
        }
    }

    private fun MB.flower(x: Float, y: Float, z: Float, r: Float, c: Int) { rgb(c); for (k in 0 until 6) { val a = k * PI.toFloat() / 3f; ball(x + cos(a) * r, y + sin(a) * r, z, r * 0.62f, r * 0.62f, r * 0.30f, 6, 8) }; rgb(0xFFC21E); ball(x, y, z - r * 0.15f, r * 0.55f, r * 0.55f, r * 0.4f, 6, 8) }
    /** Garde-boue : un arc de cylindre épais, d'axe x, de l'angle [a0] à [a1] (0 = devant). */
    private fun MB.arch(R: Float, w: Float, a0: Float, a1: Float, th: Float = 0.035f) {
        val n = 14; val base = nv; val prof = f(-w, 0f, -w, th, -w + th, th * 1.7f, w - th, th * 1.7f, w, th, w, 0f, -w, 0f); val m = prof.size / 2
        for (i in 0..n) { val a = Math.toRadians((a0 + (a1 - a0) * i / n).toDouble()).toFloat(); val c = -cos(a); val s = sin(a)
            for (j in 0 until m) { val x = prof[j * 2]; val h = prof[j * 2 + 1]; val up = if (j == 0 || j >= m - 2) -1f else 1f; vtx(x, s * (R + h), c * (R + h), if (j == 1 || j == 0 || j == m - 1) -0.8f else if (j == 4 || j == 5) 0.8f else 0f, s * up, c * up, 0f, 0f) } }
        quads(base, n + 1, m)
        for (i in listOf(0, n)) { val b = base + i * m; val a = Math.toRadians((a0 + (a1 - a0) * i / n).toDouble()).toFloat(); val d = if (i == 0) -1f else 1f; val e = nv
            for (j in 0 until m) { val o = (b + j) * 12; val ix = v[o]; val iy = v[o + 1]; val iz = v[o + 2]; raw(ix, iy, iz, 0f, cos(a) * d, sin(a) * d) }
            for (j in 1 until m - 1) face(e, e + j, e + j + 1) }
    }
    /** Sommet déjà placé dans le monde (sans repasser par la matrice). */
    private fun MB.raw(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) { val i = vtx(0f, 0f, 0f, nx, ny, nz, 0f, 0f); v[i * 12] = x; v[i * 12 + 1] = y; v[i * 12 + 2] = z }
    private fun MB.wing(s: Float, c: Int) {
        // voile tendue entre trois doigts, bord festonné
        val n = 24; val m = 6; val rows = m + 1; val cols = n + 1; val p = FloatArray(rows * cols * 3); val cl = FloatArray(rows * cols * 4)
        for (side in 0..1) { val back = if (side == 0) -1f else 1f; val ref = FloatArray(rows * cols * 3)
            for (j in 0..m) for (i in 0..n) { val u = i / n.toFloat(); val t = j / m.toFloat(); val o = j * cols + i; val rib = kotlin.math.abs(sin(u * 3f * PI.toFloat()))
                val x = 0.44f + 0.80f * u; val y = 0.55f + 0.58f * sin(u * 1.45f); val z = 0.55f + 0.42f * u * u; val drop = (0.56f - 0.40f * u) * (1f - 0.30f * rib) * t
                p[o * 3] = s * (x + 0.05f * t); p[o * 3 + 1] = y - drop; p[o * 3 + 2] = z + 0.13f * t + 0.10f * rib * sin(t * PI.toFloat()) * (1f - 0.4f * u) + back * 0.008f; ref[o * 3 + 2] = back
                rgb(c, 0.95f - 0.22f * t); cl[o * 4] = cr; cl[o * 4 + 1] = cg; cl[o * 4 + 2] = cb; cl[o * 4 + 3] = ca }
            grid(rows, cols, p, FloatArray(rows * cols * 2), ref, cl, false) }
        // les doigts qui la tendent
        rgb(mul(c, 0.8f)); for (k in 1..2) { val u = k / 3f; val x = 0.44f + 0.80f * u; val y = 0.55f + 0.58f * sin(u * 1.45f); val z = 0.55f + 0.42f * u * u; path(f(s * x, y, z, 0.028f, s * (x + 0.03f), y - (0.56f - 0.40f * u) * 0.5f, z + 0.065f, 0.022f, s * (x + 0.05f), y - (0.56f - 0.40f * u), z + 0.13f, 0.012f), 8) }
    }
    private fun MB.tail(c: Int, k: Float) { rgb(c); path(f(0f, 0.55f, 1.00f, 0.19f, 0f, 0.54f, 1.28f, 0.155f * k + 0.03f, 0.04f, 0.62f, 1.52f, 0.11f, 0.12f, 0.80f, 1.70f, 0.07f, 0.20f, 1.00f, 1.76f, 0.03f), 12) }
    private fun MB.spikes(c: Int) { rgb(c); for (k in 0..3) { push(); translate(0f + k * 0.02f, 0.72f - k * 0.03f + (if (k == 3) 0.05f else 0f), 1.02f + k * 0.17f); rotate(18f, 1f, 0f, 0f); spin(f(0f, 0.075f - k * 0.008f, 0.07f, 0.05f, 0.16f - k * 0.015f, 0.006f), 8); pop() } }

    // ------------------------------------------------------------------ les pilotes en peluche
    /** Pilote assis, hanches à l'origine : gros buste rond, bras sur le volant, grosse tête. */
    fun MB.driver(a: Int, helmet: Boolean, kart: Int) {
        val fur = intArrayOf(0xFFF6EF, 0xFF8A34, 0xA9743F, 0xC4622D, 0xFFFFFF, 0xF6B45A, 0xB9BDCB, 0x7CCB4A, 0x9A55F5, 0xFFC04A, 0x55C45A, 0xA8704A)[a]
        val belly = intArrayOf(0xFFFFFF, 0xFFF4E6, 0xF6DDB4, 0xFFE3C2, 0xFFFFFF, 0xFFF1DA, 0xEFEFF5, 0xEAF7B8, 0xFFD9A8, 0xFFEFC9, 0xF6EDB0, 0xF1CFA4)[a]
        val limb = if (a == PANDA) 0x3A3644 else fur
        gloss(0.12f) {
            rgb(limb, 0.9f); ball(0f, 0.22f, 0.02f, 0.25f, 0.29f, 0.22f); rgb(belly); ball(0f, 0.21f, -0.07f, 0.18f, 0.22f, 0.165f)
            // une écharpe à la couleur du kart
            rgb(kart); push(); translate(0f, 0.45f, 0f); torus(0f, 0f, 0f, 0.155f, 0.062f, 0.9f, 20, 8); pop(); rgb(mul(kart, 0.92f)); path(f(0.05f, 0.45f, 0.17f, 0.05f, 0.09f, 0.42f, 0.32f, 0.055f, 0.06f, 0.46f, 0.47f, 0.045f), 8)
            rgb(limb); for (s in listOf(-1f, 1f)) { path(f(s * 0.20f, 0.34f, -0.02f, 0.085f, s * 0.30f, 0.27f, -0.20f, 0.08f, s * 0.19f, 0.31f, -0.44f, 0.085f), 10); pill(s * 0.15f, 0.04f, -0.05f, s * 0.17f, 0.02f, -0.45f, 0.095f, 0.10f, 10) }
        }
        push(); translate(0f, 0.80f, -0.03f)
        head(a, fur, belly, helmet, kart)
        pop()
    }

    private fun MB.head(a: Int, fur: Int, light: Int, helmet: Boolean, kart: Int) {
        val R = 0.36f
        gloss(0.12f) {
            rgb(fur); ball(0f, 0f, 0f, R * 1.08f, R, R, 16, 24)
            when (a) {
                RABBIT -> for (s in listOf(-1f, 1f)) { rgb(fur); path(f(s * 0.13f, 0.27f, 0.02f, 0.085f, s * 0.17f, 0.52f, 0.06f, 0.115f, s * 0.21f, 0.74f, 0.13f, 0.095f, s * 0.23f, 0.84f, 0.20f, 0.05f), 12); rgb(0xFFB0BC); path(f(s * 0.135f, 0.36f, -0.055f, 0.04f, s * 0.17f, 0.54f, -0.035f, 0.055f, s * 0.205f, 0.72f, 0.045f, 0.04f), 8) }
                FOX, CAT, SQUIRREL -> for (s in listOf(-1f, 1f)) { push(); translate(s * 0.22f, 0.24f, 0.02f); rotate(s * -20f, 0f, 0f, 1f); rgb(fur); val h = if (a == CAT) 0.22f else 0.27f; spin(f(-0.05f, 0.12f, 0.02f, 0.135f, h * 0.5f, 0.09f, h * 0.85f, 0.03f, h * 0.92f, 0f), 14); rgb(if (a == FOX) 0x40303A else 0xFFB9AE); translate(0f, -0.01f, -0.055f); spin(f(0f, 0.08f, h * 0.45f, 0.055f, h * 0.78f, 0.01f), 10); pop() }
                OWL -> for (s in listOf(-1f, 1f)) { rgb(mul(fur, 0.82f)); push(); translate(s * 0.22f, 0.24f, 0f); rotate(s * -34f, 0f, 0f, 1f); spin(f(-0.05f, 0.09f, 0.08f, 0.07f, 0.24f, 0.008f), 10); pop() }
                PANDA, BEAR -> for (s in listOf(-1f, 1f)) { rgb(if (a == PANDA) 0x3A3644 else fur); ball(s * 0.27f, 0.27f, 0.02f, 0.125f, 0.125f, 0.08f); rgb(if (a == PANDA) 0x57525F else light); ball(s * 0.27f, 0.265f, -0.035f, 0.075f, 0.075f, 0.05f, 8, 12) }
                MOUSE -> for (s in listOf(-1f, 1f)) { rgb(fur); ball(s * 0.33f, 0.28f, 0.04f, 0.20f, 0.20f, 0.06f); rgb(0xFFB9C4); ball(s * 0.33f, 0.28f, -0.005f, 0.145f, 0.145f, 0.04f, 8, 14) }
                FROG -> for (s in listOf(-1f, 1f)) { rgb(fur); ball(s * 0.19f, 0.30f, -0.08f, 0.135f) }
                DRAGON -> { for (s in listOf(-1f, 1f)) { rgb(0xFFD9A8); path(f(s * 0.17f, 0.28f, 0.05f, 0.065f, s * 0.24f, 0.44f, 0.10f, 0.05f, s * 0.22f, 0.56f, 0.05f, 0.025f), 10); rgb(fur); push(); translate(s * 0.36f, 0.06f, 0.06f); rotate(s * -70f, 0f, 0f, 1f); spin(f(0f, 0.07f, 0.10f, 0.06f, 0.24f, 0.006f), 10); pop() }; rgb(0xFFD9A8); for (k in 0..2) { push(); translate(0f, 0.32f - k * 0.13f, 0.16f + k * 0.12f); rotate(35f + k * 30f, 1f, 0f, 0f); spin(f(-0.02f, 0.07f, 0.06f, 0.045f, 0.14f, 0.005f), 8); pop() } }
                LION -> { rgb(0xE8661A); for (k in 0 until 15) { val t = k * 2f * PI.toFloat() / 15f; ball(cos(t) * 0.36f, 0.01f + sin(t) * 0.35f, 0.07f, 0.145f, 0.145f, 0.16f, 8, 10) }; ball(0f, 0.02f, 0.16f, 0.40f, 0.39f, 0.27f, 12, 18); rgb(0xF68A2A); ball(0f, 0.40f, -0.05f, 0.11f, 0.13f, 0.12f); rgb(fur); for (s in listOf(-1f, 1f)) ball(s * 0.30f, 0.27f, -0.06f, 0.10f, 0.10f, 0.07f) }
                TREX -> { rgb(mul(fur, 0.68f)); for (k in 0..4) { val t = 0.2f + k * 0.42f; push(); translate(0f, cos(t) * 0.34f, sin(t) * 0.34f); rotate(t * 57.3f, 1f, 0f, 0f); spin(f(-0.02f, 0.085f, 0.06f, 0.06f, 0.15f, 0.006f), 8); pop() } }
            }
            if (a == FOX || a == PANDA || a == CAT || a == MOUSE || a == RABBIT || a == SQUIRREL || a == BEAR || a == LION) {     // museau, truffe, joues
                rgb(light); ball(0f, -0.10f, -0.27f, 0.16f, 0.115f, 0.13f); rgb(if (a == RABBIT || a == MOUSE) 0xFF8FA0 else 0x2E2630); ball(0f, -0.045f, -0.395f, 0.045f, 0.033f, 0.03f, 6, 10)
            }
            if (a == OWL) { rgb(0xFFE9C8); for (s in listOf(-1f, 1f)) ball(s * 0.145f, 0.05f, -0.235f, 0.15f, 0.16f, 0.12f); rgb(0xFFAA22); push(); translate(0f, -0.04f, -0.35f); rotate(-120f, 1f, 0f, 0f); spin(f(-0.02f, 0.045f, 0.04f, 0.03f, 0.10f, 0.004f), 8); pop() }
            if (a == PANDA) { rgb(0x3A3644); for (s in listOf(-1f, 1f)) ball(s * 0.15f, 0.045f, -0.27f, 0.085f, 0.10f, 0.08f) }
            if (a == FROG || a == TREX || a == DRAGON) { rgb(light); ball(0f, -0.13f, -0.20f, 0.23f, 0.13f, 0.17f); rgb(0x3A2B3A); for (s in listOf(-1f, 1f)) ball(s * 0.045f, -0.055f, -0.355f, 0.014f, 0.014f, 0.01f, 4, 6) }
            // joues roses et grand sourire
            rgb(0xFF8E9B); for (s in listOf(-1f, 1f)) ball(s * 0.255f, -0.095f, -0.215f, 0.065f, 0.05f, 0.05f, 8, 10)
            if (a != OWL) { rgb(0x4A2230); val y = if (a == FROG || a == TREX || a == DRAGON) -0.15f else -0.125f; val z = if (a == FROG || a == TREX || a == DRAGON) -0.355f else -0.385f; path(FloatArray(28) { i -> val t = (i / 4) / 6f * 2f - 1f; when (i % 4) { 0 -> t * 0.075f; 1 -> y - 0.03f * (1f - t * t); 2 -> z + 0.035f * t * t; else -> 0.012f } }, 6) }
        }
        gloss(1f) { val ey = if (a == FROG) 0.33f else 0.055f; val ez = if (a == FROG) -0.19f else if (a == PANDA || a == OWL) -0.335f else -0.31f; val ex = if (a == FROG) 0.19f else 0.145f
            for (s in listOf(-1f, 1f)) { rgb(0x1F1826); ball(s * ex, ey, ez, 0.052f, 0.066f, 0.035f, 8, 12); rgb(0xFFFFFF, 1.6f); ball(s * ex - 0.014f, ey + 0.024f, ez - 0.031f, 0.016f, 0.018f, 0.008f, 5, 8) } }
        if (helmet) gloss(1f) { rgb(kart); push(); translate(0f, 0.03f, 0.035f); spinHelmet(); pop() }
    }
    /** Casque de moto ouvert : la calotte s'arrête au-dessus des yeux, les oreilles dépassent. */
    private fun MB.spinHelmet() {
        val base = nv; val n = 24; val m = 9
        for (i in 0..m) { val ph = i / m.toFloat(); for (j in 0..n) { val th = j / n.toFloat() * 2f * PI.toFloat(); val front = (0.5f - 0.5f * sin(th)); val a = ph * (1.05f + 1.0f * (1f - front)); val x = sin(a) * cos(th); val y = cos(a); val z = sin(a) * sin(th); vtx(x * 0.425f, y * 0.40f, z * 0.40f, x, y, z, 0f, 0f) } }
        quads(base, m + 1, n + 1)
        rgb(0xFFFFFF); path(FloatArray(5 * 4) { i -> val t = (i / 4) / 4f; val a = -0.9f + t * 2.2f; when (i % 4) { 0 -> 0f; 1 -> cos(a) * 0.402f; 2 -> sin(a) * 0.402f; else -> 0.03f } }, 8)
    }
}
