package com.goodbrainrot.app.ui.museum

import com.goodbrainrot.app.R

/** Un pelage en couches : combien, long comment (m), couché comment, vent ; poils par unité d'image, plein, contraste. */
internal class Fur(val coats: Int, val long: Float, val lay: Float, val wind: Float, val fine: Float, val full: Float, val deep: Float)
/** Le grain de la peau : image, motifs par mètre, relief, teinte, creux. */
internal class Skin(val id: String, val fine: Float, val relief: Float, val tone: Float, val hollow: Float = 0f)
/** Une partie qu'on touche : les os qui la portent (début du nom), la phrase dite une fois, le geste en réponse. */
internal class Part(val say: Int, val act: Act, vararg val bones: String)

/** Les pensionnaires du musée. */
internal enum class Kind(
    val id: String, val nameRes: Int, val sizeRes: Int, val portrait: Int, val place: Place, val manner: Manner, val parts: List<Part>,
    /** Son enregistrement (clé de l'imagier sonore), s'il en existe un vrai. */
    val voice: String? = null,
    val yaw: Float = 0.62f, val rough: Float = 0.72f, val relief: Float = 1f, val fuzz: Float = 0f, val tint: FloatArray = floatArrayOf(1f, 1f, 1f),
    val skin: Skin? = null, val fur: Fur? = null, val iris: Long = 0, val lid: Long = 0, val pupil: Float = 0f, val people: Boolean = false
) {
    ELEPHANT("elephant", R.string.mu_elephant, R.string.mu_elephant_size, R.drawable.mu_elephant, Place.SAVANNA, Manner(Form.WALKER, stride = 2.0f, speed = 0.65f, lift = 0.22f, duty = 0.70f, flexF = 0.75f, flexH = 0.45f, circle = 6f, breath = 5.5f, puff = 0.006f, lookY = 0.45f, lookX = 0.16f, steps = 4.5f),
        listOf(Part(R.string.mu_elephant_ears, Act.EARS, "ear"), Part(R.string.mu_elephant_tusks, Act.HEAD, "tusk"), Part(R.string.mu_elephant_trunk, Act.TRUNK, "trunk", "head", "neck", "jaw"), Part(R.string.mu_elephant_tail, Act.TAIL, "tail"), Part(R.string.mu_elephant_feet, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_elephant_body, Act.BELLY, "")),
        voice = "elephant", relief = 1.7f, tint = floatArrayOf(0.37f, 0.385f, 0.41f), skin = Skin("elephant", 0.8f, 2.4f, 0.7f, 0.5f), iris = 0x3A2212, lid = 0x5A5049),
    GIRAFFE("giraffe", R.string.mu_giraffe, R.string.mu_giraffe_size, R.drawable.mu_giraffe, Place.SAVANNA, Manner(Form.WALKER, stride = 2.9f, speed = 0.95f, lift = 0.24f, duty = 0.68f, flexF = 0.85f, flexH = 0.45f, circle = 7f, breath = 4.5f, puff = 0.004f, lookY = 0.7f, lookX = 0.35f, steps = 5f),
        listOf(Part(R.string.mu_giraffe_head, Act.HEAD, "head", "ear", "jaw"), Part(R.string.mu_giraffe_neck, Act.NECK, "neck"), Part(R.string.mu_giraffe_tail, Act.TAIL, "tail"), Part(R.string.mu_giraffe_legs, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_giraffe_body, Act.BELLY, "")),
        yaw = 0.75f, rough = 0.68f, relief = 1.2f, fuzz = 0.25f, tint = floatArrayOf(0.62f, 0.60f, 0.58f), skin = Skin("hair", 2.6f, 0.5f, 0.45f), iris = 0x2A1A10, lid = 0x4A3826, pupil = 2f),
    BEAR("polar_bear", R.string.mu_polar_bear, R.string.mu_polar_bear_size, R.drawable.mu_polar_bear, Place.ICE, Manner(Form.WALKER, stride = 1.25f, speed = 0.7f, lift = 0.13f, duty = 0.68f, flexF = 0.7f, flexH = 0.5f, circle = 4.5f, breath = 4.6f, puff = 0.01f, lookY = 0.6f, lookX = 0.3f, steps = 4f),
        listOf(Part(R.string.mu_polar_bear_ears, Act.EARS, "ear"), Part(R.string.mu_polar_bear_head, Act.HEAD, "head", "jaw", "neck"), Part(R.string.mu_polar_bear_paws, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_polar_bear_body, Act.BELLY, "")),
        voice = "bear", yaw = 0.75f, rough = 0.85f, relief = 1f, fuzz = 0.35f, tint = floatArrayOf(0.95f, 0.92f, 0.86f), skin = Skin("coat", 3f, 0.6f, 0.3f), fur = Fur(18, 0.05f, 0.9f, 0.3f, 900f, 0.95f, 0.3f), iris = 0x1C120A, lid = 0x1E1B1A),
    HORSE("horse", R.string.mu_horse, R.string.mu_horse_size, R.drawable.mu_horse, Place.MEADOW, Manner(Form.WALKER, stride = 1.7f, speed = 1.0f, lift = 0.16f, duty = 0.64f, flexF = 0.95f, flexH = 0.5f, circle = 5f, breath = 4.2f, puff = 0.005f, lookY = 0.6f, lookX = 0.32f, steps = 4f),
        listOf(Part(R.string.mu_horse_ears, Act.EARS, "ear"), Part(R.string.mu_horse_head, Act.HEAD, "head", "neck", "jaw"), Part(R.string.mu_horse_tail, Act.TAIL, "tail"), Part(R.string.mu_horse_hooves, Act.STOMP, "fl2", "fr2", "hl2", "hr2", "fl3", "fr3", "hl3", "hr3", "fl4", "fr4", "hl4", "hr4"), Part(R.string.mu_horse_legs, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_horse_body, Act.BELLY, "")),
        voice = "horse", yaw = 0.8f, rough = 0.42f, relief = 1.1f, fuzz = 0.2f, tint = floatArrayOf(1.15f, 1.05f, 1.0f), skin = Skin("hair", 5f, 0.35f, 0.3f), iris = 0x2A1608, lid = 0x2E1E14, pupil = 2f),
    HUMPBACK("humpback", R.string.mu_humpback, R.string.mu_humpback_size, R.drawable.mu_humpback, Place.OCEAN, Manner(Form.WHALE, breath = 9f, puff = 0.003f, lookY = 0.25f, lookX = 0.1f, wave = 0.11f),
        listOf(Part(R.string.mu_humpback_fins, Act.FIN, "fin"), Part(R.string.mu_humpback_head, Act.HEAD, "head", "jaw"), Part(R.string.mu_humpback_tail, Act.TAIL, "spine2", "spine3", "spine4"), Part(R.string.mu_humpback_body, Act.ROLL, "")),
        voice = "whale", yaw = 0.9f, rough = 0.45f, relief = 1.2f, tint = floatArrayOf(0.8f, 0.85f, 0.9f), skin = Skin("whale", 0.35f, 1.0f, 0.35f), iris = 0x20140C, lid = 0x26303A),
    CHILD("child", 0, 0, 0, Place.HALL, Manner(Form.WALKER), emptyList(), people = true),
    CAR("car", 0, 0, 0, Place.HALL, Manner(Form.WALKER), emptyList(), rough = 0.35f, people = true);
    companion object { val ANIMALS = entries.filter { !it.people } }
}

/** La galerie : l'enfant devant, l'animal, la voiture derrière, puis tous les autres, sans qu'aucun ne se touche. */
internal object Lineup {
    var left = 0f; private set; var right = 0f; private set
    /** Tous vus de côté, la tête vers la gauche ; rangés sur l'axe x. */
    fun set(all: List<Guest>, who: Kind) {
        val one = all.first { it.kind == who }; val child = all.first { it.kind == Kind.CHILD }; val car = all.first { it.kind == Kind.CAR }; val t = -1.5707964f; val gap = 0.35f + one.life.size * 0.03f
        one.x = 0f; one.turn = t; child.turn = 0.25f; child.x = -(one.life.half + gap + child.life.wide / 2); car.turn = t; car.x = one.life.half + gap + car.life.half
        left = child.x - child.life.wide; right = car.x + car.life.half
        var a = left - gap; var b = right + gap
        for ((i, g) in all.filter { it !== one && it !== child && it !== car }.sortedBy { it.life.size }.withIndex()) { g.turn = t; val s = 0.4f + g.life.size * 0.04f; if (i % 2 == 0) { a -= g.life.half + s; g.x = a; a -= g.life.half } else { b += g.life.half + s; g.x = b; b += g.life.half } }
        for (g in all) if (!g.life.grounded) g.life.lifted = -g.life.midY + g.life.height / 2 + 0.05f * g.life.size
    }
}
