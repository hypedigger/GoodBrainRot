package com.goodbrainrot.app.ui.house

import androidx.compose.runtime.mutableIntStateOf
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.data.Rewards

/**
 * Un meuble : sa pièce, sa place ([x], [y], [z], depuis le milieu du sol de la pièce), l'endroit où on le touche (demi-largeur
 * [a], de [low] à [high]), sa teinte de départ. [seat] : la mascotte peut y monter, à cette hauteur. Prix 0 : déjà là.
 */
internal enum class Piece(price: Int, val room: Room, val nameRes: Int, val x: Float, val y: Float, val z: Float, val a: Float, val low: Float, val high: Float, val hue: Int, val seat: Float = -1f) {
    FRIDGE(0, Room.KITCHEN, R.string.house_w_fridge, -1.62f, 0f, -0.78f, 0.38f, 0f, 1.60f, 1),
    STOVE(120, Room.KITCHEN, R.string.house_w_stove, -0.80f, 0f, -0.80f, 0.38f, 0f, 1.15f, 0),
    TOASTER(80, Room.KITCHEN, R.string.house_w_toaster, 0.00f, 0f, -0.80f, 0.40f, 0f, 1.15f, 3),
    TABLE(100, Room.KITCHEN, R.string.house_w_table, 1.20f, 0f, -0.50f, 0.58f, 0f, 0.98f, 2),
    CLOCK(60, Room.KITCHEN, R.string.house_w_clock, 0.42f, 1.72f, -1.07f, 0.30f, -0.30f, 0.30f, 0),
    PENDANT(140, Room.KITCHEN, R.string.house_w_pendant, 1.20f, HouseToys.HH - 0.03f, -0.50f, 0.32f, -0.80f, 0f, 3),

    SOFA(0, Room.LIVING, R.string.house_w_sofa, -0.72f, 0f, -0.72f, 0.82f, 0f, 0.92f, 4, seat = 0.53f),
    LAMP(90, Room.LIVING, R.string.house_w_lamp, -1.80f, 0f, -0.86f, 0.28f, 0f, 1.65f, 3),
    RUG(60, Room.LIVING, R.string.house_w_rug, -0.55f, 0f, 0.40f, 0.80f, -0.05f, 0.16f, 1),
    TANK(220, Room.LIVING, R.string.house_w_tank, 0.50f, 0f, -0.86f, 0.40f, 0f, 1.14f, 2),
    PIANO(260, Room.LIVING, R.string.house_w_piano, 1.48f, 0f, -0.82f, 0.55f, 0f, 1.16f, 0),
    PLANT(70, Room.LIVING, R.string.house_w_plant, 1.36f, 1.56f, -0.98f, 0.40f, -0.08f, 0.68f, 3),

    BED(0, Room.BEDROOM, R.string.house_w_bed, -1.08f, 0f, -0.62f, 0.92f, 0f, 0.92f, 2, seat = 0.49f),
    STAR(90, Room.BEDROOM, R.string.house_w_star, 0.16f, 0f, -0.88f, 0.25f, 0f, 1.02f, 3),
    CHEST(130, Room.BEDROOM, R.string.house_w_chest, 0.76f, 0f, -0.78f, 0.37f, 0f, 0.62f, 1),
    DRUM(80, Room.BEDROOM, R.string.house_w_drum, 1.30f, 0f, -0.42f, 0.26f, 0f, 0.48f, 0),
    ROCKET(240, Room.BEDROOM, R.string.house_w_rocket, 1.78f, 0f, -0.86f, 0.26f, 0f, 1.02f, 0),
    GLOBE(150, Room.BEDROOM, R.string.house_w_globe, 1.00f, 1.36f, -0.98f, 0.40f, -0.08f, 0.56f, 2),

    TUB(0, Room.BATH, R.string.house_w_tub, -1.12f, 0f, -0.62f, 0.88f, 0f, 0.82f, 0, seat = 0.17f),
    SINK(100, Room.BATH, R.string.house_w_sink, 0.20f, 0f, -0.90f, 0.32f, 0f, 1.95f, 3),
    WASHER(200, Room.BATH, R.string.house_w_washer, 0.92f, 0f, -0.82f, 0.35f, 0f, 0.86f, 2),
    TOILET(110, Room.BATH, R.string.house_w_toilet, 1.62f, 0f, -0.82f, 0.28f, 0f, 0.95f, 1),
    BUBBLES(120, Room.BATH, R.string.house_w_bubbles, 1.26f, 1.34f, -0.98f, 0.42f, -0.08f, 0.42f, 4),
    MAT(50, Room.BATH, R.string.house_w_mat, -0.75f, 0f, 0.46f, 0.56f, -0.05f, 0.14f, 4),

    // la salle de jeux
    BEANBAG(0, Room.GAMES, R.string.house_w_beanbag, 1.62f, 0f, -0.46f, 0.42f, 0f, 0.74f, 1, seat = 0.33f),
    FOOSBALL(160, Room.GAMES, R.string.house_w_foosball, -0.44f, 0f, -0.46f, 0.58f, 0f, 0.84f, 2),
    HOCKEY(200, Room.GAMES, R.string.house_w_hockey, 0.72f, 0f, -0.46f, 0.50f, 0f, 1.18f, 0),
    NEON(90, Room.GAMES, R.string.house_w_neon, -0.36f, 1.60f, -1.10f, 0.56f, -0.30f, 0.30f, 4),
    CABINET(0, Room.ARCADE, R.string.house_w_cabinet, -1.56f, 0f, -0.72f, 0.36f, 0f, 1.64f, 0),
    PINBALL(260, Room.ARCADE, R.string.house_w_pinball, -0.58f, 0f, -0.52f, 0.36f, 0f, 1.50f, 2),
    CLAW(220, Room.ARCADE, R.string.house_w_claw, 0.48f, 0f, -0.72f, 0.43f, 0f, 1.77f, 4),
    JUKEBOX(180, Room.ARCADE, R.string.house_w_jukebox, 1.54f, 0f, -0.84f, 0.42f, 0f, 1.33f, 3),

    // la véranda
    WICKER(0, Room.VERANDA, R.string.house_w_wicker, -1.36f, 0f, -0.54f, 0.47f, 0f, 1.10f, 1, seat = 0.47f),
    TEATABLE(70, Room.VERANDA, R.string.house_w_teatable, -0.52f, 0f, -0.42f, 0.30f, 0f, 0.72f, 0),
    HAMMOCK(190, Room.VERANDA, R.string.house_w_hammock, 0.62f, 0f, -0.60f, 0.80f, 0f, 1.04f, 2, seat = 0.47f),
    PALM(100, Room.VERANDA, R.string.house_w_palm, 1.74f, 0f, -0.84f, 0.32f, 0f, 1.42f, 3),
    HANGPOT(80, Room.VERANDA, R.string.house_w_hangpot, -0.62f, 2.50f, -0.62f, 0.26f, -0.92f, -0.05f, 0),
    CHIME(60, Room.VERANDA, R.string.house_w_chime, 1.02f, 2.46f, -0.10f, 0.17f, -0.80f, -0.05f, 4),

    // la piscine
    RING(0, Room.POOL, R.string.house_w_ring, 1.52f, HouseRooms.WATER, -0.12f, 0.47f, -0.10f, 0.20f, 0, seat = -0.10f),
    SUNBED(130, Room.POOL, R.string.house_w_sunbed, -1.72f, 0f, -0.30f, 0.62f, 0f, 0.80f, 2, seat = 0.35f),
    PARASOL(90, Room.POOL, R.string.house_w_parasol, -1.86f, 0f, -0.86f, 0.74f, 1.44f, 2.06f, 0),
    SLIDE(240, Room.POOL, R.string.house_w_slide, -0.44f, 0f, -0.72f, 0.56f, 0.10f, 1.32f, 3),
    BALLOON(60, Room.POOL, R.string.house_w_balloon, 1.98f, HouseRooms.WATER, 0.64f, 0.20f, -0.08f, 0.32f, 1),

    // le garage
    CITY(0, Room.GARAGE, R.string.house_w_city, 0.98f, 0f, HouseRoad.SLOT, 0.68f, 0f, 0.66f, 2),
    OFFROAD(200, Room.GARAGE, R.string.house_w_offroad, -1.18f, 0f, HouseRoad.SLOT, 0.68f, 0f, 0.92f, 1),
    PEGBOARD(90, Room.GARAGE, R.string.house_w_pegboard, 0.92f, 1.52f, -1.10f, 0.64f, -0.40f, 0.40f, 3),
    RACER(260, Room.STAND, R.string.house_w_racer, 1.02f, 0f, HouseRoad.SLOT, 0.72f, 0f, 0.56f, 0),
    PODIUM(0, Room.STAND, R.string.house_w_podium, -0.98f, 0f, -0.44f, 0.74f, 0f, 0.86f, 4),
    TYRES(70, Room.STAND, R.string.house_w_tyres, 0.96f, 1.28f, -1.00f, 0.62f, -0.10f, 0.44f, 0),

    // la cabane
    CUSHIONS(0, Room.CABIN, R.string.house_w_cushions, -0.94f, 0f, -0.24f, 0.52f, 0f, 0.50f, 4, seat = 0.15f),
    SCOPE(180, Room.CABIN, R.string.house_w_scope, 0.62f, 0f, -0.20f, 0.40f, 0f, 0.98f, 2),
    LANTERNS(90, Room.CABIN, R.string.house_w_lanterns, 0f, 1.62f, 0.30f, 1.30f, -0.56f, -0.10f, 3),
    FLAG(60, Room.CABIN, R.string.house_w_flag, 0.30f, 2.36f, 0.10f, 0.34f, 0.10f, 1.08f, 0),
    PANNIER(130, Room.CABIN, R.string.house_w_pannier, 2.02f, 1.36f, 0.62f, 0.20f, -1.20f, 0.05f, 1),

    // les animaux : leur panier et leur gamelle, à une place fixe ; eux vont où ils veulent
    CAT(0, Room.LIVING, R.string.house_w_cat, 1.02f, 0f, -0.16f, 0.46f, 0f, 0.29f, 0),
    DOG(240, Room.KITCHEN, R.string.house_w_dog, 0.02f, 0f, -0.12f, 0.50f, 0f, 0.29f, 0),

    // l'héliport
    HELI(0, Room.PAD, R.string.house_w_heli, -0.16f, 0f, -0.10f, 0.62f, 0f, 1.66f, 2, seat = 0.47f),
    HELIPAD(80, Room.PAD, R.string.house_w_helipad, -0.20f, 0f, -0.10f, 0.95f, -0.05f, 0.14f, 3),
    SAUCER(240, Room.PAD, R.string.house_w_saucer, -2.05f, 0f, -0.26f, 0.68f, 0f, 1.30f, 4, seat = 0.19f),
    DRAGON(260, Room.PAD, R.string.house_w_dragon, 1.34f, 0f, -0.28f, 0.62f, 0f, 0.86f, 0, seat = 0.55f);

    val item = Rewards.Item("house_" + name.lowercase(), price)
    val price: Int get() = item.price
    val gift: Boolean get() = price == 0
    /** La mascotte peut s'y installer. */
    val sits: Boolean get() = seat > -0.9f
}

/** Un papier peint : couleur du fond, motif (voir ToyShaders), pas, couleur et force du motif, couleur de la plinthe et du plafond. */
internal class Paper(val base: Int, val kind: Int, val step: Float, val ink: Int, val force: Float, val trim: Int)

/**
 * La maison de l'enfant qui joue : ce qu'elle contient et ses couleurs. Rien ne se perd et rien ne se vide : un meuble
 * gagné reste là pour toujours, et changer de couleur ne coûte rien.
 */
internal object House {
    val PAPERS = listOf(
        Paper(0xFFE9C9, 2, 0.30f, 0xFFD39B, 0.85f, 0xFFFBF0), Paper(0xC9F0E2, 3, 0.34f, 0xFFFFFF, 0.85f, 0xFFFDF4),
        Paper(0xC8DCFF, 6, 0.42f, 0xFFF3B8, 0.95f, 0xFFFFFF), Paper(0xFFD5DE, 2, 0.16f, 0xFFF0F3, 0.90f, 0xFFFDFB), Paper(0xDCCFFF, 5, 0.42f, 0xCBB9FA, 0.70f, 0xFFFFFF),
        // (les murs d'origine de la salle de jeux et du garage ; les pots, eux, proposent les cinq premiers)
        Paper(0x6E6796, 6, 0.46f, 0x9A92C4, 0.55f, 0x4F4974), Paper(0xE9E4DA, 2, 0.60f, 0xDDD5C6, 0.55f, 0xC9BFAE)
    )
    val version = mutableIntStateOf(0)
    private const val OWNED = "house_owned"; private const val WALLS = "house_walls"

    /** Teinte de chaque meuble gagné ; -1 : pas encore là. */
    fun hues(): IntArray = read(ChildData.text(OWNED))
    fun walls(): IntArray = readWalls(ChildData.text(WALLS))
    fun count(): Int = hues().count { it >= 0 }

    /** Achète ; faux s'il manque des pièces. */
    fun buy(p: Piece): Boolean {
        val h = hues(); if (h[p.ordinal] >= 0) return true
        h[p.ordinal] = p.hue
        if (!Settings.spendCoins(p.price, OWNED to write(h))) return false
        version.intValue++; return true
    }
    fun paint(p: Piece, hue: Int) { val h = hues(); if (h[p.ordinal] >= 0) { h[p.ordinal] = hue; save(h) } }
    fun paper(r: Room, k: Int) { val w = walls(); w[r.ordinal] = k; r.twin?.let { w[it.ordinal] = k }; ChildData.put(WALLS to w.joinToString(",")); version.intValue++ }
    private fun save(h: IntArray) { ChildData.put(OWNED to write(h)); version.intValue++ }

    // --------------------------------------------------------------- lecture et écriture, sans Android
    /** « SOFA:2,BED:0 » : par nom, pour que l'ordre des meubles puisse changer d'une version à l'autre. */
    fun write(h: IntArray): String = Piece.entries.filter { h[it.ordinal] >= 0 }.joinToString(",") { "${it.name}:${h[it.ordinal]}" }
    fun read(s: String?): IntArray {
        val h = IntArray(Piece.entries.size) { if (Piece.entries[it].gift) Piece.entries[it].hue else -1 }
        for (w in s.orEmpty().split(",")) { val p = Piece.entries.firstOrNull { it.name == w.substringBefore(":") } ?: continue; h[p.ordinal] = (w.substringAfter(":").toIntOrNull() ?: p.hue).coerceIn(0, HouseToys.HUES.lastIndex) }
        return h
    }
    /** Un numéro par pièce, dans l'ordre de [Room] : une maison d'avant les ailes n'en a que quatre, les autres gardent leurs murs d'origine. */
    fun readWalls(s: String?): IntArray { val q = s.orEmpty().split(","); return IntArray(Room.entries.size) { val k = q.getOrNull(it)?.toIntOrNull() ?: Room.entries[it].paper; if (k > PAPERS.lastIndex) 4 else maxOf(0, k) } }
}
