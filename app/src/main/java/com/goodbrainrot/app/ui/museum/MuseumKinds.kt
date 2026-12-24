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
        voice = "elephant", relief = 1.7f, tint = floatArrayOf(0.37f, 0.385f, 0.41f), skin = Skin("elephant", 1.1f, 2.4f, 0.7f, 0.5f), iris = 0x4A2C14, lid = 0x5A5049),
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
