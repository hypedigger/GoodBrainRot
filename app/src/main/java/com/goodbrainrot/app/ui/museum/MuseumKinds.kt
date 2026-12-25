package com.goodbrainrot.app.ui.museum

import com.goodbrainrot.app.R
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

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
    /** Comment il se présente : tourné de combien, et combien de moins sur un écran debout (un long corps y vient plus de face) ; vu de haut ou de dessous. */
    val yaw: Float = 0.62f, val turn: Float = 1f, val tilt: Float = 0.09f, val rough: Float = 0.72f, val relief: Float = 1f, val fuzz: Float = 0f, val tint: FloatArray = floatArrayOf(1f, 1f, 1f),
    val skin: Skin? = null, val fur: Fur? = null, val iris: Long = 0, val lid: Long = 0, val pupil: Float = 0f, val people: Boolean = false
) {
    ELEPHANT("elephant", R.string.mu_elephant, R.string.mu_elephant_size, R.drawable.mu_elephant, Place.SAVANNA, Manner(Form.WALKER, stride = 2.0f, speed = 0.65f, lift = 0.22f, duty = 0.70f, flexF = 0.75f, flexH = 0.45f, circle = 6f, breath = 5.5f, puff = 0.006f, lookY = 0.45f, lookX = 0.16f, steps = 4.5f),
        listOf(Part(R.string.mu_elephant_ears, Act.EARS, "ear"), Part(R.string.mu_elephant_tusks, Act.HEAD, "tusk"), Part(R.string.mu_elephant_trunk, Act.TRUNK, "trunk", "head", "neck", "jaw"), Part(R.string.mu_elephant_tail, Act.TAIL, "tail"), Part(R.string.mu_elephant_feet, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_elephant_body, Act.BELLY, "")),
        voice = "elephant", relief = 1.7f, tint = floatArrayOf(0.37f, 0.385f, 0.41f), skin = Skin("elephant", 0.8f, 2.4f, 0.7f, 0.5f), iris = 0x3A2212, lid = 0x5A5049),
    GIRAFFE("giraffe", R.string.mu_giraffe, R.string.mu_giraffe_size, R.drawable.mu_giraffe, Place.SAVANNA, Manner(Form.WALKER, stride = 2.9f, speed = 0.95f, lift = 0.24f, duty = 0.68f, flexF = 0.85f, flexH = 0.45f, circle = 7f, breath = 4.5f, puff = 0.004f, lookY = 0.7f, lookX = 0.35f, steps = 5f),
        listOf(Part(R.string.mu_giraffe_head, Act.HEAD, "head", "ear", "jaw"), Part(R.string.mu_giraffe_neck, Act.NECK, "neck"), Part(R.string.mu_giraffe_tail, Act.TAIL, "tail"), Part(R.string.mu_giraffe_legs, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_giraffe_body, Act.BELLY, "")),
        yaw = 0.75f, rough = 0.68f, relief = 1.2f, fuzz = 0.25f, tint = floatArrayOf(0.62f, 0.60f, 0.58f), skin = Skin("hair", 2.6f, 0.5f, 0.45f), iris = 0x2A1A10, lid = 0x4A3826, pupil = 2f),
    LION("lion", R.string.mu_lion, R.string.mu_lion_size, R.drawable.mu_lion, Place.KOPJE, Manner(Form.WALKER, stride = 1.35f, speed = 0.75f, lift = 0.13f, duty = 0.67f, flexF = 0.7f, flexH = 0.45f, circle = 4.2f, breath = 4f, puff = 0.006f, lookY = 0.6f, lookX = 0.28f, steps = 4f),
        listOf(Part(R.string.mu_lion_paws, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_lion_tail, Act.TAIL, "tail"), Part(R.string.mu_lion_head, Act.CALL, "head", "jaw"), Part(R.string.mu_lion_mane, Act.MANE, "neck", "chest"), Part(R.string.mu_lion_body, Act.BELLY, "")),
        voice = "lion", yaw = 0.7f, rough = 0.8f, relief = 1.1f, fuzz = 0.2f, tint = floatArrayOf(0.72f, 0.64f, 0.55f), skin = Skin("hair", 4f, 0.5f, 0.35f), fur = Fur(24, 0.06f, 1.2f, 0.25f, 900f, 1.05f, 0.35f), iris = 0xAE7A2E, lid = 0x2A1E16),
    TIGER("tiger", R.string.mu_tiger, R.string.mu_tiger_size, R.drawable.mu_tiger, Place.JUNGLE, Manner(Form.WALKER, stride = 1.35f, speed = 0.75f, lift = 0.12f, duty = 0.67f, flexF = 0.7f, flexH = 0.45f, circle = 4.2f, breath = 4.2f, puff = 0.006f, lookY = 0.55f, lookX = 0.25f, steps = 4f),
        listOf(Part(R.string.mu_tiger_paws, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_tiger_tail, Act.TAIL, "tail"), Part(R.string.mu_tiger_head, Act.HEAD, "head", "jaw", "ear", "neck"), Part(R.string.mu_tiger_body, Act.BELLY, "")),
        yaw = 0.7f, rough = 0.8f, relief = 1.0f, fuzz = 0.2f, tint = floatArrayOf(0.86f, 0.84f, 0.82f), skin = Skin("hair", 4f, 0.45f, 0.3f), fur = Fur(14, 0.03f, 1.2f, 0.2f, 950f, 1.0f, 0.3f), iris = 0xB8862E, lid = 0x1C1512),
    CROCODILE("crocodile", R.string.mu_crocodile, R.string.mu_crocodile_size, R.drawable.mu_crocodile, Place.RIVER, Manner(Form.WALKER, stride = 0.7f, speed = 0.28f, lift = 0.07f, duty = 0.72f, flexF = 0.3f, flexH = 0.3f, circle = 5f, breath = 6f, puff = 0.01f, lookY = 0.25f, lookX = 0.1f, steps = 1.4f),
        listOf(Part(R.string.mu_crocodile_head, Act.HEAD, "head", "jaw", "neck"), Part(R.string.mu_crocodile_tail, Act.TAIL, "tail"), Part(R.string.mu_crocodile_legs, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_crocodile_body, Act.BELLY, "")),
        yaw = -0.75f, turn = 0.62f, tilt = 0.20f, rough = 0.62f, relief = 1.2f, skin = Skin("scales", 4.5f, 1.0f, 0.55f), iris = 0x7A6A30, lid = 0x4A4632, pupil = 1f),
    BEAR("polar_bear", R.string.mu_polar_bear, R.string.mu_polar_bear_size, R.drawable.mu_polar_bear, Place.ICE, Manner(Form.WALKER, stride = 1.25f, speed = 0.7f, lift = 0.13f, duty = 0.68f, flexF = 0.7f, flexH = 0.5f, circle = 4.5f, breath = 4.6f, puff = 0.01f, lookY = 0.6f, lookX = 0.3f, steps = 4f),
        listOf(Part(R.string.mu_polar_bear_ears, Act.EARS, "ear"), Part(R.string.mu_polar_bear_head, Act.HEAD, "head", "jaw", "neck"), Part(R.string.mu_polar_bear_paws, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_polar_bear_body, Act.BELLY, "")),
        voice = "bear", yaw = 0.75f, rough = 0.85f, relief = 1f, fuzz = 0.35f, tint = floatArrayOf(0.95f, 0.92f, 0.86f), skin = Skin("coat", 3f, 0.6f, 0.3f), fur = Fur(18, 0.05f, 0.9f, 0.3f, 900f, 0.95f, 0.3f), iris = 0x1C120A, lid = 0x1E1B1A),
    HORSE("horse", R.string.mu_horse, R.string.mu_horse_size, R.drawable.mu_horse, Place.MEADOW, Manner(Form.WALKER, stride = 1.7f, speed = 1.0f, lift = 0.16f, duty = 0.64f, flexF = 0.95f, flexH = 0.5f, circle = 5f, breath = 4.2f, puff = 0.005f, lookY = 0.6f, lookX = 0.32f, steps = 4f),
        listOf(Part(R.string.mu_horse_ears, Act.EARS, "ear"), Part(R.string.mu_horse_head, Act.HEAD, "head", "neck", "jaw"), Part(R.string.mu_horse_tail, Act.TAIL, "tail"), Part(R.string.mu_horse_hooves, Act.STOMP, "fl2", "fr2", "hl2", "hr2", "fl3", "fr3", "hl3", "hr3", "fl4", "fr4", "hl4", "hr4"), Part(R.string.mu_horse_legs, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_horse_body, Act.BELLY, "")),
        voice = "horse", yaw = 0.8f, rough = 0.55f, relief = 1.1f, fuzz = 0.2f, tint = floatArrayOf(1.15f, 1.05f, 1.0f), skin = Skin("hair", 5f, 0.35f, 0.3f), iris = 0x2A1608, lid = 0x2E1E14, pupil = 2f),
    HUMPBACK("humpback", R.string.mu_humpback, R.string.mu_humpback_size, R.drawable.mu_humpback, Place.OCEAN, Manner(Form.WHALE, breath = 9f, puff = 0.003f, lookY = 0.25f, lookX = 0.1f, wave = 0.11f),
        listOf(Part(R.string.mu_humpback_fins, Act.FIN, "fin"), Part(R.string.mu_humpback_head, Act.HEAD, "head", "jaw"), Part(R.string.mu_humpback_tail, Act.TAIL, "spine2", "spine3", "spine4"), Part(R.string.mu_humpback_body, Act.ROLL, "")),
        voice = "whale", yaw = 0.9f, turn = 0.62f, tilt = 0.02f, rough = 0.45f, relief = 1.2f, tint = floatArrayOf(0.8f, 0.85f, 0.9f), skin = Skin("whale", 0.35f, 1.0f, 0.35f), iris = 0x20140C, lid = 0x26303A),
    PENGUIN("penguin", R.string.mu_penguin, R.string.mu_penguin_size, R.drawable.mu_penguin, Place.ANTARCTIC, Manner(Form.BIRD, stride = 0.24f, speed = 0.17f, lift = 0.035f, duty = 0.62f, flexH = 0.25f, circle = 1.6f, breath = 3.6f, puff = 0.004f, lookY = 0.9f, lookX = 0.35f, steps = 0.9f),
        listOf(Part(R.string.mu_penguin_wings, Act.WING, "wing"), Part(R.string.mu_penguin_head, Act.NECK, "head", "neck1", "jaw"), Part(R.string.mu_penguin_feet, Act.STOMP, "hl", "hr"), Part(R.string.mu_penguin_body, Act.BELLY, "")),
        yaw = 0.6f, rough = 0.6f, relief = 1.1f, fuzz = 0.25f, tint = floatArrayOf(0.95f, 0.95f, 0.95f), skin = Skin("feather", 6f, 0.6f, 0.35f), iris = 0x2A1A12, lid = 0x15171C),
    TURTLE("turtle", R.string.mu_turtle, R.string.mu_turtle_size, R.drawable.mu_turtle, Place.REEF, Manner(Form.TURTLE, breath = 7f, puff = 0f, lookY = 0.45f, lookX = 0.2f),
        listOf(Part(R.string.mu_turtle_flippers, Act.FIN, "fin", "pad"), Part(R.string.mu_turtle_head, Act.HEAD, "head", "neck"), Part(R.string.mu_turtle_tail, Act.TAIL, "tail"), Part(R.string.mu_turtle_shell, Act.ROLL, "")),
        yaw = 0.8f, turn = 0.65f, tilt = 0.16f, rough = 0.5f, relief = 1.2f, skin = Skin("scales", 5f, 0.35f, 0.3f), iris = 0x120C08, lid = 0x4A463C),
    EAGLE("eagle", R.string.mu_eagle, R.string.mu_eagle_size, R.drawable.mu_eagle, Place.AERIAL, Manner(Form.FLYER, breath = 3f, puff = 0f, lookY = 0.6f, lookX = 0.35f),
        listOf(Part(R.string.mu_eagle_wings, Act.WING, "wing"), Part(R.string.mu_eagle_head, Act.HEAD, "head", "neck"), Part(R.string.mu_eagle_tail, Act.TAIL, "tail"), Part(R.string.mu_eagle_body, Act.ROLL, "")),
        yaw = 0.7f, rough = 0.7f, relief = 1.2f, fuzz = 0.2f, skin = Skin("feather", 5f, 0.9f, 0.5f), iris = 0xD9B64A, lid = 0x6A5A30),
    SHARK("shark", R.string.mu_shark, R.string.mu_shark_size, R.drawable.mu_shark, Place.OCEAN, Manner(Form.FISH, breath = 6f, puff = 0f, lookY = 0.2f, wave = 0.16f),
        listOf(Part(R.string.mu_shark_fins, Act.FIN, "fin"), Part(R.string.mu_shark_head, Act.HEAD, "head", "jaw"), Part(R.string.mu_shark_tail, Act.TAIL, "spine2", "spine3"), Part(R.string.mu_shark_body, Act.ROLL, "")),
        yaw = 0.9f, turn = 0.62f, tilt = -0.10f, rough = 0.5f, relief = 1.2f, tint = floatArrayOf(0.85f, 0.88f, 0.92f), skin = Skin("scales", 9f, 0.25f, 0.2f), iris = 0x0A0A0C, lid = 0x3A3E44),
    TREX("trex", R.string.mu_trex, R.string.mu_trex_size, R.drawable.mu_trex, Place.CRETACEOUS, Manner(Form.BIPED, stride = 3.6f, speed = 1.25f, lift = 0.35f, duty = 0.66f, flexH = 0.5f, circle = 9f, breath = 5f, puff = 0.012f, lookY = 0.45f, lookX = 0.18f, steps = 6f),
        listOf(Part(R.string.mu_trex_arms, Act.ARMS, "fin"), Part(R.string.mu_trex_head, Act.HEAD, "head", "jaw", "neck"), Part(R.string.mu_trex_tail, Act.TAIL, "tail"), Part(R.string.mu_trex_legs, Act.STOMP, "hl", "hr"), Part(R.string.mu_trex_body, Act.BELLY, "")),
        yaw = 0.75f, rough = 0.78f, relief = 1.5f, tint = floatArrayOf(0.74f, 0.80f, 0.72f), skin = Skin("scales", 1.6f, 1.1f, 0.5f), iris = 0xC98A2A, lid = 0x3E3226, pupil = 1f),
    BRACHIO("brachio", R.string.mu_brachio, R.string.mu_brachio_size, R.drawable.mu_brachio, Place.CRETACEOUS, Manner(Form.WALKER, stride = 4.2f, speed = 1.1f, lift = 0.5f, duty = 0.72f, flexF = 0.6f, flexH = 0.4f, circle = 16f, breath = 7f, puff = 0.025f, lookY = 0.7f, lookX = 0.3f, steps = 8f),
        listOf(Part(R.string.mu_brachio_neck, Act.NECK, "neck"), Part(R.string.mu_brachio_head, Act.HEAD, "head", "jaw"), Part(R.string.mu_brachio_tail, Act.TAIL, "tail"), Part(R.string.mu_brachio_legs, Act.STOMP, "fl", "fr", "hl", "hr"), Part(R.string.mu_brachio_body, Act.BELLY, "")),
        yaw = 0.85f, rough = 0.93f, relief = 1.4f, tint = floatArrayOf(0.60f, 0.61f, 0.52f), skin = Skin("elephant", 0.45f, 1.6f, 0.6f, 0.4f), iris = 0x5A3A18, lid = 0x2E2A24),
    CHILD("child", 0, 0, 0, Place.HALL, Manner(Form.WALKER), emptyList(), people = true),
    CAR("car", 0, 0, 0, Place.HALL, Manner(Form.WALKER), emptyList(), rough = 0.5f, relief = 0f, people = true);
    companion object { val ANIMALS = entries.filter { !it.people } }
}

/**
 * La galerie : une photo de groupe. Les petits devant, les grands derrière, chaque rang visible au-dessus du précédent ; le nombre de
 * rangs dépend de la forme de l'écran, pour que chacun soit le plus grand possible. Vu de loin, au téléobjectif : l'échelle reste juste.
 */
internal object Lineup {
    /** Taille de la photo, en mètres dans le plan de l'image ; plongée ; profondeur du dernier rang. */
    var wide = 1f; private set; var high = 1f; private set; var tilt = 0f; private set; var deep = 0f; private set; var rows = 1; private set
    /** Ce que la largeur du premier rang (le flanc et les roues côté spectateur) prend sous la ligne du sol, déjà compté dans [high]. */
    var base = 0f; private set
    /** Milieu de la photo au-dessus de la ligne du sol, et recul qui la fait tenir dans la place libre ([wide] et [tall] : ses demi-ouvertures). */
    val mid get() = high / 2f - base
    fun far(w: Float, t: Float) = max(wide * 0.52f / w, high * 0.53f / t) + deep * cos(tilt) * 0.3f
    private fun long(g: Guest) = if (g.kind == Kind.CHILD) g.life.wide else g.life.half * 2f
    private fun side(g: Guest) = if (g.kind == Kind.CHILD) 0.6f else g.life.wide
    /** Le haut du corps ; ceux qui nagent ou volent flottent juste au-dessus du sol. */
    private fun top(g: Guest) = g.life.height + if (g.life.grounded) 0f else 0.05f * g.life.size
    private fun gap(g: Guest) = 0.30f + g.life.size * 0.05f
    private fun tilt(n: Int) = if (n < 2) 0.24f else if (n == 2) 0.27f else 0.40f
    private fun pack(all: List<Guest>, max: Float): List<List<Guest>> { val r = ArrayList<ArrayList<Guest>>(); var x = 0f
        for (g in all) { val l = long(g) + gap(g); if (r.isEmpty() || x + l > max) { r.add(ArrayList()); x = 0f }; r.last().add(g); x += l }; return r }
    /** Pose tout le monde ; [aspect] : largeur sur hauteur de la place libre à l'écran. */
    fun set(all: List<Guest>, aspect: Float) {
        val line = all.sortedBy { if (it.kind == Kind.CHILD) 0f else max(it.life.height, it.life.half * 0.8f) }; val most = line.maxOf { long(it) + gap(it) } + 0.01f; val sum = line.sumOf { (long(it) + gap(it)).toDouble() }.toFloat() + 0.01f
        var best = Float.MAX_VALUE; var pick = listOf(line)
        for (i in 0..60) { val r = pack(line, most + (sum - most) * i / 60f); lay(r); val cost = max(wide / aspect, high) * (1f + 0.08f * (r.size - 1)); if (cost < best * 0.995f) { best = cost; pick = r } }
        lay(pick)
    }
    private fun lay(r: List<List<Guest>>) {
        val a = tilt(r.size); val sn = sin(a); val cs = cos(a); var z = 0f; wide = 0f; high = 0f; var room = 0f
        for (row in r) room = max(room, row.sumOf { (long(it) + gap(it)).toDouble() }.toFloat())
        for ((i, row) in r.withIndex()) {
            if (i > 0) { val f = r[i - 1]; z -= max(f.maxOf { top(it) } * cs * 0.98f / sn, (f.maxOf { side(it) } + row.maxOf { side(it) }) / 2f + 0.4f) }
            // un rang court s'étale un peu, sans se disperser
            val len = row.sumOf { (long(it) + gap(it)).toDouble() }.toFloat(); val more = min((room - len) / (row.size + 1), 0.6f + len * 0.10f); var x = -(len + more * (row.size - 1)) / 2f
            for (g in row) { x += gap(g) / 2f; g.x = x + long(g) / 2f; g.z = z; g.turn = if (g.kind == Kind.CHILD) 0.25f else -1.5707964f; x += long(g) + gap(g) / 2f + more; if (!g.life.grounded) g.life.lifted = -g.life.midY + g.life.height / 2 + 0.05f * g.life.size; high = max(high, -z * sn + top(g) * cs + side(g) / 2f * sn) }
        }
        base = r[0].maxOf { side(it) } / 2f * sn; high += base; wide = room; tilt = a; deep = -z; rows = r.size
    }
}
