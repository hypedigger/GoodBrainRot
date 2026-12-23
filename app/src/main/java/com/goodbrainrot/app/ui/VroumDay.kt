package com.goodbrainrot.app.ui

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max

// ===========================================================================
// Vroum — LE TEMPS QUI PASSE pendant une course. Chaque circuit part de SA lumière (VTheme) et arrive à une autre : la
// plage finit au soleil couchant, la nuit pluvieuse s'éclaircit jusqu'à l'aube, la banquise plonge dans la nuit polaire…
// Tout glisse d'un bout à l'autre (ciel, brume, lumière sur le décor, astre, étoiles, particules) : jamais de saut.
// En Arcade, l'aller-retour dure 4 400 m. Aucune dépendance Android.
// ===========================================================================

/** Un moment du jour. Ciel : 4 bandes (haut → horizon). [light] : lumière sur la route et le sol ; [sprite] : sur le décor. */
internal class VSky(top: Long, high: Long, low: Long, horizon: Long, fog: Long, val light: C3, val sprite: C3, val stars: Float = 0f, val dark: Float = 0f) {
    val bands = arrayOf(hex(top), hex(high), hex(low), hex(horizon)); val fogC = hex(fog)
    private fun hex(v: Long) = C3(((v shr 16) and 255) / 255f, ((v shr 8) and 255) / 255f, (v and 255) / 255f)
}

private val S_GOLD = VSky(0x3E74C8, 0x8FB0DC, 0xFFD39A, 0xFFE9B4, 0xF6D3A0, C3(1.02f, 0.93f, 0.78f), C3(1f, 0.95f, 0.84f))
private val S_SUNSET = VSky(0x35307F, 0x93479A, 0xF9805C, 0xFFCB73, 0xF0A274, C3(0.98f, 0.80f, 0.70f), C3(1f, 0.87f, 0.80f), 0.12f, 0.15f)
private val S_ROSE = VSky(0x5660BE, 0xB678C6, 0xFF9DB2, 0xFFE2BC, 0xF6BDB8, C3(1f, 0.88f, 0.88f), C3(1f, 0.93f, 0.93f), 0.1f, 0.05f)
private val S_DUSK = VSky(0x161A4A, 0x3E337A, 0x8E4A8C, 0xE88878, 0x8C5A86, C3(0.74f, 0.68f, 0.84f), C3(0.80f, 0.76f, 0.92f), 0.6f, 0.6f)
private val S_NIGHT = VSky(0x070B26, 0x121C49, 0x263A74, 0x4A68A2, 0x2B3D70, C3(0.58f, 0.64f, 0.90f), C3(0.68f, 0.72f, 0.94f), 1f, 1f)
private val S_POLAR = VSky(0x05142A, 0x0B3350, 0x1E6E7C, 0x74D6B4, 0x3A7F92, C3(0.56f, 0.70f, 0.86f), C3(0.70f, 0.80f, 0.94f), 1f, 0.9f)
private val S_DAWN = VSky(0x2B4590, 0x7C78C2, 0xF2A6A8, 0xFFE4B0, 0xD9A6A6, C3(1.95f, 1.75f, 1.65f), C3(1.75f, 1.65f, 1.65f), 0.05f, 0f)      // (sols de nuit : la lumière les rallume)
private val S_DUSK_FOR_NIGHT = VSky(0x0C1238, 0x2C2C6C, 0x5C4A8E, 0x9C7AA0, 0x40386E, C3(1.35f, 1.28f, 1.35f), C3(1.3f, 1.25f, 1.3f), 0.8f, 0.7f)
private val S_ROSE_FOR_NIGHT = VSky(0x3A48A4, 0x9A62B4, 0xF58EA8, 0xFFD6B4, 0xC088A4, C3(1.7f, 1.55f, 1.6f), C3(1.5f, 1.4f, 1.5f), 0.2f, 0.2f)
private val S_NEBULA = VSky(0x04142B, 0x0C3F62, 0x208A96, 0x9BE6C6, 0x1C5F74, C3(0.86f, 1.06f, 1.12f), C3(0.92f, 1f, 1f), 1f, 0.3f)
private val S_ABYSS = VSky(0x010818, 0x031C40, 0x07406A, 0x1F86A0, 0x0A3E62, C3(0.66f, 0.78f, 0.94f), C3(0.78f, 0.88f, 1f), 0f, 0.7f)
private val S_EMBER = VSky(0x080308, 0x240914, 0x5E1614, 0xE0541E, 0x4A140C, C3(1.0f, 0.82f, 0.84f), C3(0.92f, 0.82f, 0.82f), 0.7f, 0.7f)
private val S_NEON = VSky(0x120A40, 0x501786, 0xD23C9C, 0xFFA878, 0x7A2C7C, C3(1.35f, 1.15f, 1.2f), C3(1.05f, 1f, 1.05f), 0.4f, 0.4f)

/**
 * La journée d'un circuit : [mid] à mi-course, [end] à l'arrivée. [sunEnd] : hauteur de l'astre à l'arrivée, en rayons
 * au-dessus de l'horizon (négatif = couché) ; [moon] : une lune se lève quand il fait nuit. [air] : particules qui
 * prennent peu à peu la place de celles du départ ; [airMul] : leur densité à l'arrivée.
 */
internal class VDay(val mid: VSky, val end: VSky, val sunEnd: Float, val sunCol: C3, val moon: Boolean = false, val air: Int = 0, val airMul: Float = 1f)

private val RED_SUN = C3(1f, 0.55f, 0.32f); private val GOLD_SUN = C3(1f, 0.86f, 0.52f); private val PALE_SUN = C3(1f, 0.93f, 0.78f)
internal val VROUM_DAYS: Map<String, VDay> = mapOf(
    "forest" to VDay(S_DUSK, S_NIGHT, -1.3f, RED_SUN, moon = true, air = 1, airMul = 1.6f),
    "night" to VDay(S_DUSK_FOR_NIGHT, S_DAWN, -1.3f, PALE_SUN, air = 10, airMul = 1f),
    "volcano" to VDay(S_SUNSET, S_EMBER, -0.6f, RED_SUN, air = 2, airMul = 2.4f),
    "tokyo" to VDay(S_NEON, S_ROSE_FOR_NIGHT, -1.3f, PALE_SUN, air = 3, airMul = 1.8f),
    "snow" to VDay(S_GOLD, S_DUSK, -0.2f, RED_SUN, air = 4, airMul = 0.8f),
    "beach" to VDay(S_GOLD, S_SUNSET, 0.25f, RED_SUN, air = 10),
    "desert" to VDay(S_SUNSET, S_NIGHT, -1.3f, RED_SUN, moon = true, air = 8),
    "city" to VDay(S_GOLD, S_DUSK, -0.7f, RED_SUN, air = 10, airMul = 0.8f),
    "space" to VDay(S_NEBULA, S_NEBULA, 2.0f, C3(0.72f, 1f, 0.88f), air = 8, airMul = 2f),
    "ocean" to VDay(S_ABYSS, S_ABYSS, 1.6f, C3(0.45f, 0.8f, 0.95f), air = 6, airMul = 2.2f),
    "candy" to VDay(S_ROSE, S_SUNSET, 0.3f, C3(1f, 0.78f, 0.62f), air = 8, airMul = 1.2f),
    "farm" to VDay(S_GOLD, S_SUNSET, 0.3f, GOLD_SUN, air = 10, airMul = 1.2f),
    "jungle" to VDay(S_GOLD, S_DUSK, -0.8f, RED_SUN, air = 1, airMul = 2.2f),
    "dino" to VDay(S_SUNSET, S_DUSK, -0.9f, RED_SUN, moon = true, air = 2, airMul = 1.6f),
    "spooky" to VDay(S_DUSK_FOR_NIGHT, S_DAWN, -1.3f, PALE_SUN, air = 10, airMul = 0.8f),
    "circuit" to VDay(S_GOLD, S_SUNSET, 0.3f, RED_SUN, air = 9, airMul = 1.6f),
    "ice" to VDay(S_ROSE, S_POLAR, -1.3f, PALE_SUN, moon = true, air = 8, airMul = 1.2f),
    "works" to VDay(S_GOLD, S_SUNSET, 0.4f, GOLD_SUN, air = 10, airMul = 1.2f),
    "sky" to VDay(S_ROSE, S_SUNSET, 0.4f, C3(1f, 0.8f, 0.6f), air = 8, airMul = 1.4f),
    "cyber" to VDay(S_NEON, S_NEON, 0.1f, C3(1f, 0.6f, 0.5f), air = 9, airMul = 1.2f),
)

/** La lumière de l'instant, recalculée à chaque image sans rien allouer. */
internal class VDayNow(private val theme: VTheme) {
    val day: VDay = VROUM_DAYS[theme.key] ?: VDay(S_GOLD, S_SUNSET, 0.3f, GOLD_SUN)
    /** ciel : r, g, b des 4 bandes, du haut vers l'horizon */
    val sky = FloatArray(12)
    val fog = FloatArray(3); val light = FloatArray(3); val sprite = FloatArray(3); val sun = FloatArray(3)
    var stars = 0f; var dark = 0f
    /** hauteur du centre de l'astre au-dessus de l'horizon (en rayons) ; lever de la lune 0..1 */
    var sunUp = 1f; var moon = 0f
    /** avancement de la journée, 0..1 */
    var k = 0f; private set

    fun set(progress: Float) {
        k = progress
        val base = if (theme.night) 0.5f else 1f
        // deux moitiés : départ → milieu → arrivée ; la courbe est lissée aux deux bouts seulement (pas d'arrêt au milieu)
        for (b in 0..3) { val o = b * 3; val s = theme.sky[b]; val m = day.mid.bands[b]; val e = day.end.bands[b]
            sky[o] = tri(s.r, m.r, e.r); sky[o + 1] = tri(s.g, m.g, e.g); sky[o + 2] = tri(s.b, m.b, e.b) }
        val fm = day.mid.fogC; val fe = day.end.fogC
        // (la brume garde un peu de la teinte du circuit)
        fog[0] = tri(theme.fog.r, fm.r, fe.r * 0.85f + theme.fog.r * 0.15f); fog[1] = tri(theme.fog.g, fm.g, fe.g * 0.85f + theme.fog.g * 0.15f); fog[2] = tri(theme.fog.b, fm.b, fe.b * 0.85f + theme.fog.b * 0.15f)
        val lm = day.mid.light; val le = day.end.light
        light[0] = tri(1f, lm.r, le.r); light[1] = tri(1f, lm.g, le.g); light[2] = tri(1f, lm.b, le.b)
        val sm = day.mid.sprite; val se = day.end.sprite
        sprite[0] = base * tri(1f, sm.r, se.r); sprite[1] = base * tri(1f, sm.g, se.g); sprite[2] = base * tri(if (theme.night) 1.1f else 1f, sm.b, se.b)
        sun[0] = mix(theme.sun.r, day.sunCol.r, k); sun[1] = mix(theme.sun.g, day.sunCol.g, k); sun[2] = mix(theme.sun.b, day.sunCol.b, k)
        stars = tri(if (theme.stars) 1f else 0f, max(day.mid.stars, 0f), day.end.stars)
        dark = tri(if (theme.night) 1f else 0f, day.mid.dark, day.end.dark)
        sunUp = mix(if (theme.stripes) 0.30f else 1.1f, day.sunEnd, k)
        moon = if (day.moon) smooth((k - 0.62f) / 0.38f) else 0f
    }
    private fun tri(a: Float, m: Float, e: Float) = if (k < 0.5f) mix(a, m, k * 2f) else mix(m, e, k * 2f - 1f)

    companion object {
        fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
        fun smooth(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
        /** Course : 0 au départ, 1 peu avant la ligne ; Arcade : aller-retour tout en douceur. */
        fun progress(dist: Float, endless: Boolean): Float =
            if (endless) 0.5f - 0.5f * cos(2f * PI.toFloat() * dist / 4400f) else { val t = ((dist - 60f) / (VroumGame.LEVEL_LEN - 200f)).coerceIn(0f, 1f); 0.35f * smooth(t) + 0.65f * t }
    }
}
