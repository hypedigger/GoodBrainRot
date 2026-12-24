package com.goodbrainrot.app.ui.cubes

import com.goodbrainrot.app.ui.ball.BallKind
import com.goodbrainrot.app.ui.ball.BallKinds
import com.goodbrainrot.app.ui.ball.Clay
import kotlin.math.cos
import kotlin.math.sin

// ===========================================================================
// « Cubidou » — ce qui n'est pas un cube, modelé dans la même pâte que Roulacolle (voir ui/ball/BallClay) : arbres, fleurs,
// lampe, porte, barrière, nuages, animaux, et le petit personnage de l'enfant, déguisé comme l'animal de son profil.
// Devant = +z, pied en y = 0, une case = 1.
// ===========================================================================
internal object CubeModels {
    private const val INK = 0x2A2433
    private fun kind(id: String, tints: IntArray = intArrayOf(0xFFFFFF), make: Clay.() -> Unit) = BallKind("cube_$id", "", deco = true, tints = tints, make = make)
    private const val TRUNK = 0xA5683C

    val TREE = kind("tree") {
        c(TRUNK).mat(0.4f, 0.25f); pot(0f, 0f, 0.21f, 0f, 0.15f, 0.16f, 0.12f, 0.8f, 0f, 0.8f, seg = 14)
        // deux grosses boules l'une sur l'autre, et des pommes
        ct().mat(0.62f, 0.45f); ball(0f, 1.08f, 0f, 0.56f, 0.46f, 0.56f, 14, 22); ball(0f, 1.62f, 0f, 0.40f, 0.36f, 0.40f, 12, 18)
        c(0xF2434F).mat(1f, 1f); for (i in 0..5) { val a = i * 2.4f + 0.4f; val y = 0.93f + 0.07f * i; val k = 0.545f - 0.012f * i; ball(cos(a) * k, y, sin(a) * k, 0.062f, lat = 6, lon = 9) }
    }
    val FIR = kind("fir") {
        c(TRUNK).mat(0.4f, 0.25f); log(0f, 0f, 0f, 0.13f, 0.4f, seg = 12); ct().mat(0.55f, 0.4f)
        for (i in 0..2) { val r = 0.52f - 0.12f * i; val y = 0.26f + 0.46f * i; pot(0f, y + 0.06f, r * 0.75f, y, r, y + 0.03f, r * 1.02f, y + 0.10f, r * 0.86f, y + 0.20f, r * 0.38f, y + 0.52f, 0.05f, y + 0.72f, 0f, y + 0.74f, seg = 20) }
    }
    /** La neige sur un sapin planté dans la neige. */
    val FIR_SNOW = kind("firsnow") { c(0xFFFFFF).mat(0.4f, 0.3f); for (i in 0..2) { val r = 0.52f - 0.12f * i; val y = 0.30f + 0.46f * i; pot(r * 0.90f, y + 0.16f, r * 0.86f, y + 0.23f, r * 0.40f, y + 0.54f, 0.06f, y + 0.74f, 0f, y + 0.77f, seg = 20) }; ball(0f, 1.94f, 0f, 0.07f, lat = 6, lon = 9) }
    val PALM = kind("palm") {
        c(0xB98049).mat(0.45f, 0.3f); for (i in 0..5) { val x = 0.035f * i * i * 0.28f; pot(0.105f - 0.006f * i, 0.24f * i, 0.13f - 0.007f * i, 0.24f * i + 0.20f, 0.09f, 0.24f * i + 0.25f, seg = 12, x = x) }
        ct().mat(0.6f, 0.45f)
        for (i in 0..7) at(0.25f, 1.46f, 0f, ry = i * 45f + 10f) { for (k in 0..5) { val u = k / 5f; at(0f, 0.10f + 0.22f * sin(u * 2.3f) - 0.42f * u * u, 0.12f + 0.60f * u, rx = -30f + 85f * u) { ball(0f, 0f, 0f, 0.115f * (1f - 0.55f * u) + 0.02f, 0.03f, 0.13f, 5, 9) } } }
        c(0x8A5A34).mat(0.8f, 0.6f); for (i in 0..2) ball(0.25f + 0.10f * cos(i * 2.1f), 1.40f, 0.10f * sin(i * 2.1f), 0.075f, lat = 7, lon = 10)
    }
    private fun Clay.bloom(x: Float, y: Float, z: Float, s: Float, petal: Int, heart: Int, tilt: Float) {
        c(0x5CB83E).mat(0.5f, 0.35f); rod(x, 0f, z, x, y, z, 0.022f, 0.018f, 6)
        at(x, y, z, ry = tilt * 40f, rx = 32f) { c(petal).mat(0.72f, 0.55f); for (i in 0..5) { val a = i * 1.0472f; at(cos(a) * s * 0.62f, 0f, sin(a) * s * 0.62f, ry = -a * 57.3f) { ball(0f, 0f, 0f, s * 0.48f, s * 0.17f, s * 0.36f, 6, 9) } }; c(heart).mat(0.8f, 0.6f); ball(0f, s * 0.10f, 0f, s * 0.36f, s * 0.24f, s * 0.36f, 7, 10) }
    }
    val FLOWER = kind("flower") {
        c(0x6CC543).mat(0.5f, 0.35f); for (i in 0..5) { val a = i * 1.05f + 0.3f; at(cos(a) * 0.10f, 0.05f, sin(a) * 0.10f, ry = -a * 57.3f, rz = 32f) { ball(0.09f, 0f, 0f, 0.15f, 0.035f, 0.06f, 5, 9) } }
        bloom(-0.16f, 0.40f, 0.12f, 0.15f, 0xFFFFFF, 0xFFC52E, -1f); bloom(0.19f, 0.33f, 0.14f, 0.13f, 0xFF7FB4, 0xFFE07A, 1f); bloom(0.02f, 0.52f, -0.13f, 0.16f, 0xFFB52B, 0xB5552A, 0.3f)
    }
    val TUFT = kind("tuft", intArrayOf(0x7CCB45, 0x93D957)) { ct().mat(0.4f, 0.25f); for (i in 0..4) { val a = i * 1.26f; val r = 0.05f; at(cos(a) * r, 0f, sin(a) * r, ry = -a * 57.3f, rz = -20f - 5f * (i % 2)) { pot(0.028f, 0f, 0.024f, 0.09f, 0f, 0.20f + 0.03f * (i % 3), seg = 6) } } }
    val DAISY = kind("daisy") { bloom(0f, 0.13f, 0f, 0.075f, 0xFFFFFF, 0xFFC52E, 0f) }
    val PEBBLE = kind("pebble", intArrayOf(0xD8D3CB, 0xBFC6D2, 0xF0C9A0)) { ct().mat(0.7f, 0.5f); ball(0f, 0.03f, 0f, 0.10f, 0.055f, 0.08f, 7, 10); ball(0.12f, 0.02f, 0.05f, 0.06f, 0.04f, 0.055f, 6, 9) }
    val SHELL = kind("shell") { c(0xFFB9A8).mat(0.9f, 0.8f); at(0f, 0.05f, 0f, rx = -55f) { for (i in -3..3) at(0f, 0f, 0f, rz = i * 21f) { ball(0f, 0.08f, 0f, 0.030f, 0.10f, 0.03f, 5, 8) } } }

    val LAMP = kind("lamp") {
        c(0x7A5A3E).mat(0.6f, 0.45f); log(0f, 0f, 0f, 0.17f, 0.09f, seg = 18); log(0f, 0.08f, 0f, 0.055f, 0.30f, seg = 12); log(0f, 0.36f, 0f, 0.15f, 0.06f, seg = 18)
        c(0xFFE7A6).mat(0.95f, 0.9f).lit(0.85f); ball(0f, 0.59f, 0f, 0.215f, lat = 14, lon = 22)
        c(0x7A5A3E).mat(0.6f, 0.45f); pot(0.17f, 0.73f, 0.19f, 0.755f, 0.10f, 0.84f, 0.03f, 0.88f, 0f, 0.88f, seg = 18); for (i in 0..3) { val a = i * 1.571f + 0.785f; arc3(a) }; c(0xFFCF3F).mat(1f, 1f); ball(0f, 0.92f, 0f, 0.05f, lat = 7, lon = 10)
    }
    private fun Clay.arc3(a: Float) { val p = FloatArray(7 * 3); for (i in 0..6) { val t = -0.95f + i * 0.3167f; p[i * 3] = cos(a) * 0.228f * cos(t); p[i * 3 + 1] = 0.59f + 0.228f * sin(t); p[i * 3 + 2] = sin(a) * 0.228f * cos(t) }; worm(p, 0.017f, 0.017f, 6) }

    /** L'encadrement (le passage regarde vers z) ; le battant, charnière à l'origine, s'étend vers +x. */
    val FRAME = kind("frame") {
        c(0xF6E4C4).mat(0.72f, 0.55f); for (s in intArrayOf(-1, 1)) box(s * 0.435f, 0.43f, 0f, 0.065f, 0.43f, 0.20f, 0.045f); box(0f, 0.945f, 0f, 0.50f, 0.055f, 0.20f, 0.04f)
        for (s in intArrayOf(-1, 1)) { val p = FloatArray(6 * 3); for (i in 0..5) { val a = i * 0.314f; p[i * 3] = s * 0.37f * cos(a); p[i * 3 + 1] = 0.62f + 0.27f * sin(a); p[i * 3 + 2] = 0f }; at(0f, 0f, 0f) { worm(p, 0.055f, 0.055f, 8); push(); move(0f, 0f, 0.12f); worm(p, 0.05f, 0.05f, 8); move(0f, 0f, -0.24f); worm(p, 0.05f, 0.05f, 8); pop() } }
        c(0xC9A06C).mat(0.6f, 0.4f); box(0f, 0.015f, 0f, 0.38f, 0.02f, 0.24f, 0.015f)
    }
    val LEAF = kind("leaf") {
        for (i in 0..3) { c(if (i % 2 == 0) 0xC9793C else 0xD98A4A).mat(0.75f, 0.6f); val h = if (i == 0 || i == 3) 0.375f else 0.41f; box(0.095f + 0.178f * i, h + 0.02f, 0f, 0.088f, h, 0.04f, 0.028f) }
        c(0x9A5427).mat(0.6f, 0.45f); for (y in floatArrayOf(0.18f, 0.62f)) for (s in intArrayOf(-1, 1)) box(0.36f, y, s * 0.042f, 0.34f, 0.035f, 0.014f, 0.012f)
        c(0xFFCF3F).mat(1f, 1f); for (s in intArrayOf(-1, 1)) ball(0.62f, 0.40f, s * 0.075f, 0.04f, lat = 7, lon = 10)
    }
    val POST = kind("post") { c(0xD08D4E).mat(0.6f, 0.45f); log(0f, 0f, 0f, 0.085f, 0.62f, seg = 14); ball(0f, 0.66f, 0f, 0.105f, lat = 9, lon = 14) }
    /** Une barre, du poteau (origine) au bord de la case, vers +x. */
    val RAIL = kind("rail") { c(0xE0A263).mat(0.6f, 0.45f); for (y in floatArrayOf(0.22f, 0.46f)) rod(0f, y, 0f, 0.5f, y, 0f, 0.048f, seg = 9) }

    val CLOUD = kind("cloud", intArrayOf(0xFFFFFF)) { ct().mat(0.15f, 0.05f).lit(0.16f); ball(0f, 0.6f, 0f, 1.25f, 1.05f, 1.0f, 14, 22); ball(1.2f, 0.35f, 0.1f, 0.85f, 0.70f, 0.75f, 12, 18); ball(-1.2f, 0.42f, 0f, 0.95f, 0.78f, 0.8f, 12, 18); ball(2.0f, 0.12f, 0f, 0.5f, 0.4f, 0.5f, 10, 14); ball(-2.05f, 0.15f, 0.1f, 0.55f, 0.42f, 0.5f, 10, 14); ball(0.5f, 1.25f, -0.1f, 0.8f, 0.7f, 0.7f, 12, 18) }
    /** Une petite île au loin. */
    val ISLET = kind("islet") { c(0xB67A50).mat(0.4f, 0.25f); pot(0f, -2.4f, 0.4f, -2.2f, 1.1f, -1.2f, 1.9f, -0.4f, 2.05f, -0.05f, seg = 22); c(0x86CE4E).mat(0.45f, 0.3f); pot(1.8f, -0.36f, 2.18f, -0.22f, 2.22f, -0.02f, 1.95f, 0.16f, 0f, 0.26f, seg = 26)
        for (i in 0..2) { val x = -0.9f + 0.95f * i; val z = 0.4f * (i % 2) - 0.2f; val s = 1f - 0.18f * i; c(TRUNK); log(x, 0.1f, z, 0.14f * s, 0.7f * s, seg = 9); c(if (i == 1) 0x4FB35A else 0x6CC446).mat(0.5f, 0.35f); ball(x, 1.1f * s + 0.1f, z, 0.55f * s, lat = 10, lon = 15); ball(x, 1.72f * s + 0.1f, z, 0.38f * s, lat = 9, lon = 14) } }
    val STAR = kind("star") { c(0xFFCF3F).mat(1f, 1f); cut(starPath(), 0.22f, 0.12f) }

    // ------------------------------------------------------------------ le personnage
    /** Déguisement : couleur du costume, du ventre, et les oreilles. */
    class Look(val suit: Int, val belly: Int, val ears: String)
    private val LOOKS = mapOf(
        "🐣" to Look(0xFFD23F, 0xFFF0B0, "tuft"), "🦊" to Look(0xFF8A3C, 0xFFF3E0, "point"), "🐱" to Look(0xFFB054, 0xFFF0DA, "point"), "🐯" to Look(0xFFA02E, 0xFFF3DC, "stripe"),
        "🐰" to Look(0xF6EEF2, 0xFFC9D6, "long"), "🐻" to Look(0xB57A4C, 0xF0D2AC, "round"), "🦁" to Look(0xFFBE4A, 0xFFE9B8, "mane"), "🐸" to Look(0x62C654, 0xD9F3B4, "frog"),
        "🐵" to Look(0xA9714C, 0xF3D3B0, "side"), "🐧" to Look(0x46506E, 0xFFFFFF, "none"), "🦄" to Look(0xF4ECFF, 0xFFD0EA, "horn"), "🐨" to Look(0xA9B2C4, 0xEEF1F7, "big")
    )
    fun look(avatar: String) = LOOKS[avatar] ?: Look(0x3B9BF5, 0xD9ECFF, "round")

    /** Corps, tête (origine : le cou), bras (origine : l'épaule), jambe (origine : la hanche). */
    fun hero(l: Look): List<BallKind> = listOf(
        kind("body") { c(l.suit).mat(0.55f, 0.35f); pot(0f, 0.14f, 0.10f, 0.145f, 0.165f, 0.20f, 0.175f, 0.30f, 0.135f, 0.42f, 0.09f, 0.48f, 0f, 0.49f, seg = 22); c(l.belly).mat(0.45f, 0.25f); ball(0f, 0.29f, 0.075f, 0.115f, 0.125f, 0.11f, 9, 14); if (l.ears != "none" && l.ears != "tuft" && l.ears != "frog") { c(l.suit).mat(0.55f, 0.35f); if (l.ears == "long") { c(0xFFFFFF); ball(0f, 0.22f, -0.17f, 0.06f, lat = 7, lon = 10) } else worm(floatArrayOf(0f, 0.20f, -0.14f, 0f, 0.20f, -0.24f, 0f, 0.29f, -0.30f), 0.035f, 0.028f, 8) } },
        kind("head") {
            val s = l.suit
            c(s).mat(0.55f, 0.35f); ball(0f, 0.19f, -0.015f, 0.232f, 0.222f, 0.215f, 16, 24)
            // le visage dans sa capuche
            c(0xFFD9B8).mat(0.5f, 0.3f); ball(0f, 0.172f, 0.052f, 0.176f, 0.162f, 0.172f, 14, 20); c(l.belly).mat(0.5f, 0.3f); at(0f, 0.176f, 0.118f, rx = 90f) { ring(0f, 0f, 0f, 0.170f, 0.026f, n = 28, m0 = 8) }
            for (k in intArrayOf(-1, 1)) { c(INK).mat(1f, 1f); ball(k * 0.068f, 0.190f, 0.205f, 0.023f, 0.031f, 0.018f, 8, 11); c(0xFFFFFF).mat(0.7f); ball(k * 0.068f + 0.008f, 0.202f, 0.220f, 0.0085f, lat = 5, lon = 7); c(0xFF9C98).mat(0.35f, 0.1f); ball(k * 0.115f, 0.137f, 0.180f, 0.031f, 0.021f, 0.016f, 7, 10) }
            c(0xB5524E).mat(0.6f); arc(0f, 0.148f, 0.221f, 0.032f, 205f, 335f, 0.0085f, n = 8, seg = 6)
            c(s).mat(0.55f, 0.35f)
            when (l.ears) {
                "point", "stripe" -> for (k in intArrayOf(-1, 1)) at(k * 0.135f, 0.335f, -0.02f, rz = -k * 20f) { c(s); pot(0.082f, 0f, 0.055f, 0.09f, 0f, 0.175f, seg = 12); c(l.belly); at(0f, 0.012f, 0.03f) { pot(0.045f, 0f, 0f, 0.115f, seg = 9) } }
                "round", "big", "mane" -> { val r = if (l.ears == "big") 0.105f else 0.074f; if (l.ears == "mane") { c(0xC9702A).mat(0.4f, 0.2f); for (i in 0..12) { val a = -0.5f + i * 0.345f; ball(cos(a) * 0.225f, 0.19f + sin(a) * 0.215f, 0.015f, 0.066f, lat = 7, lon = 10) } }; for (k in intArrayOf(-1, 1)) { c(s).mat(0.5f, 0.3f); ball(k * (0.15f + r * 0.35f), 0.35f, 0f, r, r, r * 0.6f, 9, 13); c(l.belly); ball(k * (0.15f + r * 0.35f), 0.345f, r * 0.38f, r * 0.62f, r * 0.62f, r * 0.35f, 8, 11) } }
                "long" -> for (k in intArrayOf(-1, 1)) at(k * 0.085f, 0.37f, -0.02f, rz = -k * 10f) { c(s); ball(0f, 0.12f, 0f, 0.052f, 0.165f, 0.036f, 11, 13); c(l.belly); ball(0f, 0.115f, 0.016f, 0.031f, 0.125f, 0.028f, 10, 11) }
                "side" -> for (k in intArrayOf(-1, 1)) { c(s); ball(k * 0.245f, 0.20f, -0.01f, 0.072f, 0.072f, 0.04f, 9, 12); c(l.belly); ball(k * 0.247f, 0.20f, 0.012f, 0.046f, 0.046f, 0.032f, 8, 10) }
                "frog" -> for (k in intArrayOf(-1, 1)) { c(s); ball(k * 0.105f, 0.385f, 0.05f, 0.072f, lat = 9, lon = 13); c(0xFFFFFF).mat(0.9f, 0.8f); ball(k * 0.105f, 0.395f, 0.085f, 0.050f, lat = 8, lon = 11); c(INK); ball(k * 0.105f, 0.398f, 0.125f, 0.022f, lat = 6, lon = 9) }
                "tuft" -> for (k in -1..1) at(0f, 0.395f, -0.02f, rz = k * 26f) { ball(0f, 0.045f, 0f, 0.022f, 0.062f, 0.022f, 7, 9) }
                "horn" -> { c(0xFFCF3F).mat(1f, 1f); at(0f, 0.385f, 0.07f, rx = 22f) { pot(0.045f, 0f, 0f, 0.19f, seg = 12) }; val m = intArrayOf(0xFF8FC0, 0x9AD8FF, 0xC9A6FF); for (i in 0..4) { c(m[i % 3]).mat(0.6f, 0.4f); val a = 1.2f + i * 0.42f; ball(0f, 0.19f + sin(a) * 0.225f, -0.03f + cos(a) * 0.225f, 0.06f, lat = 7, lon = 10) } }
            }
            if (l.ears == "stripe") { c(0x5A3A26).mat(0.4f, 0.2f); for (k in -1..1) at(0f, 0.19f, -0.015f, rz = k * 20f, rx = -18f) { ball(0f, 0.215f, 0f, 0.016f, 0.018f, 0.07f, 6, 8) } }
            if (l.ears == "none") { c(0xFFA733).mat(0.8f, 0.6f); at(0f, 0.31f, 0.17f, rx = 100f) { pot(0.045f, 0f, 0f, 0.09f, seg = 10) } }
            if (l.ears == "tuft") { c(0xFF9A2E).mat(0.8f, 0.6f); at(0f, 0.325f, 0.165f, rx = 100f) { pot(0.045f, 0f, 0f, 0.085f, seg = 10) } }
        },
        kind("arm") { c(l.suit).mat(0.55f, 0.35f); worm(floatArrayOf(0f, 0f, 0f, 0f, -0.07f, 0f, 0f, -0.135f, 0.01f), 0.052f, 0.048f, 10); c(0xFFD9B8).mat(0.5f, 0.3f); ball(0f, -0.172f, 0.012f, 0.046f, lat = 8, lon = 11) },
        kind("foot") { c(l.suit).mat(0.55f, 0.35f); worm(floatArrayOf(0f, 0f, 0f, 0f, -0.06f, 0f, 0f, -0.115f, 0f), 0.060f, 0.058f, 10); c(if (l.suit == 0x46506E || l.ears == "tuft") 0xFFA733 else 0xF2434F).mat(0.85f, 0.75f); ball(0f, -0.150f, 0.028f, 0.066f, 0.048f, 0.092f, 9, 13) }
    )

    /** Qui se promène sur chaque île (modèles de Roulacolle), et sa taille. */
    val HERDS: Map<Land, List<Pair<String, Float>>> = mapOf(
        Land.MEADOW to listOf("sheep" to 0.72f, "sheep" to 0.60f, "hen" to 0.95f, "rabbit" to 1.0f),
        Land.BEACH to listOf("duckling" to 1.25f, "cat" to 0.95f, "dog" to 0.72f),
        Land.SNOW to listOf("penguin" to 0.95f, "penguin" to 0.78f, "reindeer" to 0.5f, "rabbit" to 1.0f),
        Land.PLAN to listOf("hen" to 0.95f)
    )

    /** Tout ce qui est fixe, dans l'ordre de leur numéro ; les quatre morceaux du personnage viennent ensuite. */
    val FIXED = listOf(TREE, FIR, FIR_SNOW, PALM, FLOWER, TUFT, DAISY, PEBBLE, SHELL, LAMP, FRAME, LEAF, POST, RAIL, CLOUD, ISLET, STAR) + HERDS.values.flatten().map { it.first }.distinct().map { BallKinds[it] }
    private val number = HashMap<BallKind, Int>().also { m -> FIXED.forEachIndexed { i, k -> m[k] = i } }
    fun of(k: BallKind) = number.getValue(k)
    val HERO = FIXED.size
    val COUNT = HERO + 4
    @Volatile var parts: List<BallKind>? = null; private set
    private var built = false; private var worn = ""

    /** Modèle tout, hors du fil de rendu ; le personnage est refait si l'enfant a changé d'animal. */
    @Synchronized fun build(avatar: String) {
        val pool = java.util.concurrent.Executors.newFixedThreadPool(3); val jobs = ArrayList<java.util.concurrent.Future<*>>()
        if (!built) for (k in FIXED) jobs += pool.submit { k.build() }
        if (worn != avatar || parts == null) { val h = hero(look(avatar)); for (k in h) k.build(); parts = h; worn = avatar }
        jobs.forEach { it.get() }; pool.shutdown(); built = true
    }
}
