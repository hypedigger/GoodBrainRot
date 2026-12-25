package com.goodbrainrot.app.ui.lab

import kotlin.math.PI
import kotlin.math.min

/** Les objets de l'expérience de la lumière. */
internal object RainbowProps {
    private fun lz(f: Shaper.() -> Unit) = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { shape(f) }
    private const val HALF = PI.toFloat() / 2
    /** L'écran : un carton blanc courbé autour de l'objet, à [R] ; il s'arrête à [SPAN] de chaque côté du fond. */
    const val R = 1.78f; const val SPAN = 1.72f; const val TOP = 1.62f; const val TALL = 0.64f
    val screen by lz {
        look(0x8B898A, Mat.DUST, 0.95f, bump = 0.10f, tile = 0.9f); ao = { _, y, _ -> 0.70f + 0.30f * ss(0f, 0.22f, y) }; val nu = 72; val e = 0.022f
        // profil en travers : dedans, dessus arrondi, dehors
        val p = floatArrayOf(0f, 0f, 0f, 0.3f, 0f, 0.8f, 0f, TOP - 0.012f, e * 0.3f, TOP, e * 0.7f, TOP, e, TOP - 0.012f, e, 0.8f, e, 0f); val n = p.size / 2 - 1
        sheet(nu, n, close = false) { u, v, o -> val k = (v * n + 0.5f).toInt(); val a = (0.5f - u) * 2 * SPAN; val r = R + p[2 * k]; o[0] = sn(a) * r; o[1] = p[2 * k + 1]; o[2] = -cs(a) * r; o[3] = a * R; o[4] = p[2 * k + 1] }; done()
        for (s in intArrayOf(-1, 1)) { val a = s * SPAN; look(0xA87345, Mat.WOOD, 0.5f, bump = 0.45f, tile = 0.7f); ao = null; keep { move(sn(a) * (R + 0.01f), 0f, -cs(a) * (R + 0.01f)); lathe(0.15f, 0f, 0.155f, 0.015f, 0.155f, 0.05f, 0.14f, 0.07f, 0.06f, 0.09f, 0.048f, 0.13f, 0.045f, 0.8f, 0.045f, TOP + 0.02f, 0.062f, TOP + 0.05f, 0.066f, TOP + 0.09f, 0.045f, TOP + 0.135f, 0f, TOP + 0.15f, seg = 26) } }
    }
    /** Le tapis sombre : la lumière y laisse sa trace. */
    val paper by lz { look(0x3A4050, Mat.FIBRE, 0.95f, bump = 0.35f, tile = 1.1f); ao = { x, _, z -> 0.74f + 0.26f * ss(0f, 0.22f, if (z > 0.2f) 1f else R - kotlin.math.hypot(x, z)) }; sheet(80, 16) { u, v, o -> val a = u * TAU; val r = (1f - v) * (R - 0.004f); o[0] = sn(a) * r; o[2] = min(cs(a) * r, 1.08f); o[1] = 0.010f; o[3] = o[0]; o[4] = o[2] } }

    /** La lampe à fente : corps de laiton couché le long de x, la lumière sort à l'origine. */
    val lantern by lz {
        look(0xB58A48, Mat.STEEL, 0.34f, 0.88f, bump = 0.35f, tile = 1.4f)
        keep { move(0f, 0.36f, 0f); rotZ(HALF); lathe(0f, -0.0f, 0.15f, 0f, 0.20f, 0.0f, 0.215f, 0.012f, 0.215f, 0.06f, 0.20f, 0.075f, 0.175f, 0.08f, 0.175f, 0.20f, 0.19f, 0.215f, 0.235f, 0.23f, 0.24f, 0.245f, 0.24f, 0.62f, 0.225f, 0.645f, 0.16f, 0.70f, 0.09f, 0.725f, 0.05f, 0.76f, 0.055f, 0.80f, 0.03f, 0.83f, 0f, 0.835f, seg = 44) }
        for (k in 0..3) keep { move(-0.32f - k * 0.075f, 0.36f, 0f); rotZ(HALF); lathe(0.236f, -0.012f, 0.262f, -0.010f, 0.266f, 0f, 0.262f, 0.010f, 0.236f, 0.012f, seg = 44) }
        look(0x7C4F2E, Mat.WOOD, 0.45f, bump = 0.5f, tile = 0.8f); keep { move(-0.42f, 0.045f, 0f); box(0.62f, 0.09f, 0.42f, 0.03f) }; keep { move(-0.42f, 0.12f, 0f); box(0.20f, 0.14f, 0.26f, 0.03f) }
    }
    val slit by lz { look(0xFFFFFF, Mat.DUST, 0.5f, bump = 0f); keep { move(0.004f, 0.34f, 0f); box(0.012f, 0.30f, 0.085f, 0.004f) } }
    val prism by lz { crease = 0.95f; look(0xFFFFFF, Mat.DUST, 0.04f, bump = 0f); val c = Optic.CORNERS; keep { move(0f, 0.02f + TALL / 2, 0f); rotX(-HALF); plate(floatArrayOf(c[0], -c[1], c[4], -c[5], c[2], -c[3]), TALL, 0.030f) } }
    /** Un gobelet d'eau, bien rond. */
    val tumbler by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val r = Optic.R; val inn = floatArrayOf(0f, 0f, r - 0.08f, 0.002f, r - 0.02f, 0.025f, r, 0.08f, r, 0.30f, r, 0.60f, r, 0.84f)
        Vessel(shape { look(0xF2FAFA, Mat.DUST, 0.05f, bump = 0.03f); lathe(0f, -0.055f, r - 0.05f, -0.055f, r + 0.01f, -0.035f, r + 0.032f, 0.02f, r + 0.032f, 0.30f, r + 0.030f, 0.60f, r + 0.028f, 0.835f, r + 0.014f, 0.850f, r, 0.84f, seg = 64); lathe(*inn, seg = 64) },
            shape { look(0xFFFFFF, Mat.DUST, 0.05f); lathe(0f, 0.004f, r - 0.086f, 0.006f, r - 0.026f, 0.030f, r - 0.006f, 0.085f, r - 0.006f, 0.30f, r - 0.006f, 0.60f, r - 0.006f, 0.84f, 0f, 0.84f, seg = 56) }, inn, r, 0.84f)
    }
    /** Une petite lampe de poche peinte, couchée sur son berceau ; elle éclaire vers -z, un peu vers le haut. L'avant de sa vitre est à [NOSE]. */
    const val LEAN = 0.34f; const val NOSE = 0.36f; const val HIGH = 0.26f
    private fun Shaper.lie(f: () -> Unit) = keep { move(0f, HIGH, 0f); rotX(LEAN - HALF); f() }
    val torch by lz {
        look(0xFFFFFF, Mat.DUST, 0.48f, bump = 0.14f, tile = 1f); lie { lathe(0f, -0.36f, 0.075f, -0.36f, 0.092f, -0.345f, 0.095f, -0.32f, 0.095f, 0.10f, 0.105f, 0.13f, 0.158f, 0.215f, 0.165f, 0.23f, seg = 36) }
    }
    val torchRim by lz {
        look(0xD8D6D0, Mat.STEEL, 0.32f, 0.82f, bump = 0.25f, tile = 1.6f); lie { lathe(0.165f, 0.225f, 0.178f, 0.232f, 0.180f, 0.25f, 0.180f, 0.335f, 0.172f, 0.355f, 0.150f, NOSE, 0.146f, 0.335f, seg = 36); lathe(0.097f, -0.20f, 0.104f, -0.19f, 0.104f, -0.17f, 0.097f, -0.16f, seg = 32) }
        look(0x8A5A34, Mat.WOOD, 0.5f, bump = 0.45f, tile = 0.8f); keep { move(0f, 0.035f, 0.02f); box(0.34f, 0.07f, 0.46f, 0.022f) }; keep { move(0f, 0.12f, -0.10f); box(0.11f, 0.16f, 0.09f, 0.02f) }; keep { move(0f, 0.08f, 0.16f); box(0.11f, 0.08f, 0.09f, 0.02f) }
    }
    val lens by lz { look(0xFFFFFF, Mat.DUST, 0.12f, bump = 0f); lie { lathe(0.150f, 0.330f, 0.12f, 0.342f, 0.06f, 0.351f, 0f, 0.354f, seg = 32) } }
    /** Un petit arc-en-ciel de bois peint, pour l'étagère. */
    val arc by lz { val c = intArrayOf(0xC23A2E, 0xD9822B, 0xE0B93C, 0x4E9A55, 0x3C6FB0, 0x6B4A95); for (k in c.indices) { look(c[k], Mat.WOOD, 0.62f, bump = 0.3f, tile = 1.2f); val r = 0.40f - k * 0.043f; val p = FloatArray(39); for (i in 0..12) { val a = i * PI.toFloat() / 12; p[i * 3] = cs(a) * r; p[i * 3 + 1] = sn(a) * r }; tube(p, 10, 48) { 0.0205f } } }
    fun warm() { arc; screen; paper; lantern; slit; prism; tumbler; torch; torchRim; lens }
}
