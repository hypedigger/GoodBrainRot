package com.goodbrainrot.app.ui.boat

// ===========================================================================
// Turbo Bateau — les circuits. Un circuit est une fiche : le tracé (sommets et rayons), les rivages, les îles et la
// lumière. Tout le reste (relief, eau, décor, ramassages, adversaires) se calcule à partir d'elle.
// ===========================================================================
internal class BoatCourse(
    /** Nom court et stable : clé des records de chaque enfant. */
    val id: String,
    /** Sommets du polygone et rayon de l'arc qui arrondit chacun (x, z, rayon) ; départ en (0, 0), cap +Z. */
    val corners: FloatArray,
    /** Rive (-1 gauche, +1 droite), début et fin (m depuis le départ), genre, distance axe → ligne d'eau (m). */
    val shores: FloatArray,
    /** Îles en plus des rivages : x, z, rayon, hauteur. */
    val islands: FloatArray,
    /** Tours d'une course (environ une minute et demie en tout). */
    val laps: Int,
    val look: BoatLook,
    /** Le pays derrière les berges : vrai = un plateau (gorges), faux = le large. */
    val inland: Boolean = false,
    /** Arches de pierre au-dessus du chenal (m depuis le départ). */
    val arches: FloatArray = floatArrayOf(),
    /** Le quai du podium : rive (-1 gauche, +1 droite) et mètre, là où rien ne gêne et où le soleil l'éclaire de face. */
    val podium: FloatArray = floatArrayOf(1f, 20f),
    /** Allure des adversaires aux petits niveaux, pour que Facile soit aussi facile sur chaque circuit ; l'écart s'estompe ensuite. */
    val rivals: Float = 1f
)

internal object BoatCourses {
    /** Le lagon : grandes courbes, passe en S, mangrove, épingle, île du phare. */
    val LAGOON = BoatCourse(
        id = "lagoon",
        corners = floatArrayOf(
            0f, 152f, 80f,                             // grande courbe à gauche
            106f, 152f, 60f, 144f, 162f, 60f,          // passe des rochers (S si doux qu'une seule glissade le traverse)
            206f, 162f, 34f,                           // angle droit de la falaise
            206f, 112f, 45f, 184f, 68f, 50f, 192f, 20f, 60f,   // mangrove (ondulations)
            192f, -40f, 26f, 140f, -40f, 26f,          // épingle autour de la langue de sable
            140f, 72f, 33f, 74f, 72f, 33f,             // demi-tour à droite autour de l'île du phare
            74f, -84f, 34f, 0f, -84f, 34f              // grande baie, retour au départ
        ),
        // L'extérieur des virages est plus large : on peut y laisser filer une glissade.
        shores = floatArrayOf(
            // rive gauche
            -1f, 0f, 34f, 0f, 14f,         // plage des palmiers
            -1f, 34f, 62f, 6f, 14f,        // banc de sable
            -1f, 62f, 206f, 0f, 14f,       // l'île longue : plage et palmeraie, intérieur de la grande courbe
            -1f, 206f, 284f, 2f, 14f,      // passe des rochers
            -1f, 284f, 352f, 0f, 13.5f,    // pointe de sable de l'angle droit
            -1f, 352f, 478f, 3f, 14f,      // mangrove
            -1f, 478f, 592f, 0f, 13f,      // langue de sable de l'épingle
            -1f, 592f, 628f, 1f, 15f,      // haut-fond de corail
            -1f, 628f, 742f, 0f, 18f,      // dunes et palmiers, extérieur du demi-tour
            -1f, 742f, 818f, 2f, 14f,      // couloir de l'arche
            -1f, 818f, 936f, 4f, 14f,      // roselière, intérieur de la grande baie
            -1f, 936f, 958f, 6f, 14f,
            -1f, 958f, 2000f, 0f, 14f,
            // rive droite
            1f, 0f, 44f, 0f, 14f,          // plage du ponton
            1f, 44f, 206f, 1f, 18f,        // grand récif de corail, extérieur de la grande courbe
            1f, 206f, 280f, 2f, 14f,       // passe des rochers
            1f, 280f, 358f, 5f, 18f,       // falaise verte, extérieur de l'angle droit
            1f, 358f, 462f, 3f, 14f,       // mangrove
            1f, 462f, 484f, 6f, 15f,
            1f, 484f, 594f, 5f, 18f,       // falaise ocre, extérieur de l'épingle
            1f, 594f, 640f, 1f, 15f,       // haut-fond de corail
            1f, 640f, 744f, 2f, 13.5f,     // rochers de l'île du phare
            1f, 744f, 818f, 2f, 14f,       // couloir de l'arche
            1f, 818f, 2000f, 0f, 17f       // village de la grande baie
        ),
        islands = floatArrayOf(
            107f, 39f, 15f, 3.4f,      // île du phare, au cœur du demi-tour
            100f, 114f, 17f, 4.6f,
            38f, 42f, 16f, 4.0f,
            36f, -24f, 13f, 3.0f,
            -50f, 70f, 22f, 5.0f,
            -46f, -45f, 14f, 3.2f,
            254f, 78f, 20f, 4.6f,
            250f, -20f, 13f, 3.0f,
            110f, 222f, 24f, 6.0f,
            22f, 212f, 15f, 3.4f,
            262f, 206f, 18f, 4.2f,
            60f, -156f, 22f, 4.6f,
            164f, -104f, 15f, 3.6f
        ),
        laps = 2, look = BoatLook.LAGOON, arches = floatArrayOf(783f)
    )

    /** Les gorges : une rivière étroite et vive entre de hautes parois, lacets serrés, courts dérapages. */
    val CANYON = BoatCourse(
        id = "canyon",
        corners = floatArrayOf(
            0f, 118f, 34f,
            78f, 118f, 30f, 78f, 190f, 32f,
            168f, 190f, 34f, 168f, 104f, 30f,
            234f, 104f, 30f, 234f, 6f, 36f,
            146f, 6f, 30f, 146f, 52f, 20f, 92f, 52f, 24f,
            92f, -48f, 38f, 0f, -48f, 36f
        ),
        shores = floatArrayOf(
            -1f, 0f, 40f, 0f, 13f, -1f, 40f, 2000f, 7f, 12.5f,
            1f, 0f, 30f, 7f, 12.5f, 1f, 30f, 2000f, 7f, 12.5f
        ),
        islands = floatArrayOf(),
        laps = 2, look = BoatLook.CANYON, inland = true
    )

    /** Le fjord des glaces : grands virages au large, houle creuse, glaces à contourner. */
    val ICE = BoatCourse(
        id = "ice",
        corners = floatArrayOf(
            0f, 170f, 74f,
            150f, 170f, 58f, 178f, 78f, 60f,
            262f, 60f, 50f, 262f, -66f, 54f,
            128f, -66f, 38f, 108f, 8f, 34f, 52f, 8f, 26f,
            52f, -98f, 24f, 0f, -98f, 24f
        ),
        shores = floatArrayOf(
            -1f, 0f, 60f, 9f, 17f, -1f, 60f, 260f, 8f, 17f, -1f, 260f, 420f, 9f, 17f, -1f, 420f, 600f, 8f, 18f, -1f, 600f, 2000f, 9f, 17f,
            1f, 0f, 90f, 9f, 17f, 1f, 90f, 300f, 8f, 21f, 1f, 300f, 460f, 9f, 18f, 1f, 460f, 640f, 8f, 21f, 1f, 640f, 2000f, 9f, 18f
        ),
        islands = floatArrayOf(),
        laps = 2, look = BoatLook.ICE
    )

    /** L'île du volcan : un tour complet du cône, entre les orgues de basalte et les coulées, et un tunnel de lave. */
    val LAVA = BoatCourse(
        id = "lava",
        corners = floatArrayOf(
            0f, 126f, 38f, 70f, 142f, 34f,                // vers le volcan, puis au pied de ses coulées
            78f, 18f, 34f, 146f, -2f, 32f,                // on redescend, épingle
            158f, 128f, 34f, 232f, 120f, 36f,             // de nouveau face au volcan
            250f, 20f, 60f, 214f, -92f, 40f,              // le tunnel
            120f, -84f, 50f, 60f, -118f, 40f, 0f, -84f, 38f
        ),
        shores = floatArrayOf(
            // rive gauche, intérieure
            -1f, 0f, 52f, 12f, 14f, -1f, 52f, 112f, 10f, 14f, -1f, 112f, 160f, 12f, 13.5f, -1f, 160f, 200f, 10f, 13.5f, -1f, 200f, 246f, 11f, 14f, -1f, 246f, 332f, 10f, 13.5f,
            -1f, 332f, 380f, 11f, 14f, -1f, 380f, 402f, 12f, 13.5f, -1f, 402f, 500f, 10f, 12.5f, -1f, 500f, 546f, 12f, 14f, -1f, 546f, 600f, 11f, 14f, -1f, 600f, 706f, 10f, 13f,
            -1f, 706f, 782f, 11f, 14f, -1f, 782f, 862f, 10f, 13.5f, -1f, 862f, 2000f, 12f, 14f,
            // rive droite, extérieure : au pied du volcan dans les deux grandes courbes
            1f, 0f, 62f, 12f, 15f, 1f, 62f, 96f, 10f, 15f, 1f, 96f, 138f, 11f, 16f, 1f, 138f, 152f, 10f, 16f, 1f, 152f, 190f, 11f, 16f, 1f, 190f, 206f, 10f, 15f,
            1f, 206f, 248f, 11f, 15f, 1f, 248f, 398f, 10f, 15.5f, 1f, 398f, 426f, 12f, 15f, 1f, 426f, 472f, 10f, 15.5f, 1f, 472f, 492f, 11f, 16f, 1f, 492f, 504f, 10f, 16f,
            1f, 504f, 534f, 11f, 16f, 1f, 534f, 704f, 10f, 13.5f, 1f, 704f, 800f, 10f, 16f, 1f, 800f, 850f, 11f, 16f, 1f, 850f, 930f, 12f, 15f, 1f, 930f, 2000f, 10f, 15f
        ),
        islands = floatArrayOf(),
        laps = 2, look = BoatLook.LAVA, podium = floatArrayOf(-1f, 24f),
        rivals = 1.085f                                    // (ses épingles les freinent plus que l'enfant)
    )

    val ALL = listOf(LAGOON, CANYON, ICE, LAVA)
}
