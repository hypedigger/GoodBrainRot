package com.goodbrainrot.app.ui.boat

/**
 * PROVISOIRE — réglages de la démo de dérapage (outil de test, à retirer quand le feeling sera choisi).
 * Tout est lu à chaque image par la simulation : un curseur déplacé s'applique tout de suite.
 */
internal object BoatTuning {
    @Volatile var hopH = 0.50f        // hauteur du petit saut (m)
    @Volatile var hopT = 0.26f        // durée du saut (s)
    @Volatile var slewDeg = 34f       // angle de travers pendant la glissade (degrés)
    @Volatile var radius = 21f        // rayon du virage au début de la glissade (m)
    @Volatile var tighten = 0.30f     // anciennes commandes : resserrement du rayon par seconde d'appui (0 = rayon fixe)
    @Volatile var driftIn = 1.7f      // manette : courbure croix vers l'intérieur (part de l'arc neutre)
    @Volatile var driftOut = 0.2f     // manette : courbure croix vers l'extérieur (part de l'arc neutre, jamais 0)
    @Volatile var slide = 0.35f       // glisse latérale : retard de la trajectoire sur le cap (0 = sur des rails)
    @Volatile var levelT = 0.70f      // durée d'un palier de turbo (s)
    @Volatile var boostK = 0.50f      // force du turbo (part de la vitesse de croisière)
    @Volatile var boostT = 1.30f      // durée du turbo (s)
    @Volatile var assist = 0.45f      // aide d'alignement sur le chenal quand on n'appuie sur rien (0..1)
    @Volatile var cruise = 22f        // vitesse de croisière (m/s)
    @Volatile var bubbleT = 2.6f      // durée du turbo donné par une bulle (s)
    /** Échelle de rendu imposée (en dessous de 0,45 : automatique). */
    @Volatile var renderScale = 0f
    /** Pilote automatique (pour regarder la mécanique sans toucher l'écran). */
    @Volatile var autopilot = false
    /** Préréglage en cours (-1 : valeurs modifiées à la main). */
    @Volatile var preset = 0

    // --- commandes (mémorisées dans Settings ; les préréglages n'y touchent pas)
    /** Schéma de commandes : [PAD] (défaut) = croix directionnelle en bas à droite + bouton Glisser en bas à
     *  gauche ; [TURN] = moitiés d'écran, double tape tenu pour déraper ; [DRIFT_ONLY] = l'ancien « glisse seule ». */
    @Volatile var scheme = PAD
    const val PAD = 0
    const val TURN = 1
    const val DRIFT_ONLY = 2
    val driftOnly: Boolean get() = scheme == DRIFT_ONLY
    @Volatile var turnDeg = 55f       // vitesse du virage normal (degrés par seconde)
    @Volatile var dtapWin = 0.30f     // délai max entre le lever du doigt et le nouvel appui pour un double tape (s)

    /** Relit les commandes mémorisées (à l'ouverture du jeu). */
    fun loadControls() {
        val st = com.goodbrainrot.app.Settings
        scheme = st.boatScheme.intValue; turnDeg = st.boatTurnDeg.floatValue; dtapWin = st.boatDoubleTap.floatValue
    }

    /** [handling] : faux pour un curseur qui ne touche pas à la conduite (il ne « modifie » pas le préréglage). */
    class Slider(val label: String, val unit: String, val min: Float, val max: Float, val get: () -> Float, val set: (Float) -> Unit, val handling: Boolean = true)

    val SLIDERS = listOf(
        Slider("Hauteur du saut", "m", 0f, 1.2f, { hopH }, { hopH = it }),
        Slider("Durée du saut", "s", 0.10f, 0.50f, { hopT }, { hopT = it }),
        Slider("Angle de travers", "°", 0f, 60f, { slewDeg }, { slewDeg = it }),
        Slider("Rayon du virage", "m", 10f, 45f, { radius }, { radius = it }),
        Slider("Glissade, croix dedans : arc ×", "", 1f, 2.6f, { driftIn }, { driftIn = it }),
        Slider("Glissade, croix dehors : arc ×", "", 0.05f, 1f, { driftOut }, { driftOut = it }),
        Slider("Resserrement (anciennes commandes)", "/s", 0f, 1.2f, { tighten }, { tighten = it }),
        Slider("Glisse latérale", "", 0f, 1f, { slide }, { slide = it }),
        Slider("Durée d'un palier de turbo", "s", 0.30f, 1.50f, { levelT }, { levelT = it }),
        Slider("Force du turbo", "", 0f, 1f, { boostK }, { boostK = it }),
        Slider("Durée du turbo", "s", 0.4f, 3f, { boostT }, { boostT = it }),
        Slider("Aide d'alignement", "", 0f, 1f, { assist }, { assist = it }),
        Slider("Vitesse de croisière", "m/s", 12f, 32f, { cruise }, { cruise = it }),
        Slider("Vitesse du virage normal", "°/s", 25f, 120f, { turnDeg }, { turnDeg = it; com.goodbrainrot.app.Settings.setBoatTurnDeg(it) }, handling = false),
        Slider("Délai du double tape", "s", 0.15f, 0.50f, { dtapWin }, { dtapWin = it; com.goodbrainrot.app.Settings.setBoatDoubleTap(it) }, handling = false),
        Slider("Durée du turbo des bulles", "s", 1f, 4f, { bubbleT }, { bubbleT = it }, handling = false),
        Slider("Finesse du rendu (0 = auto)", "", 0f, 1f, { renderScale }, { renderScale = it }, handling = false)
    )

    val PRESET_NAMES = listOf("Nerveux", "Glissant", "Large")

    init { apply(0) }

    // Braquage adouci (retour utilisateur : « le drift est trop fort ») : rayon de départ ~1,5× plus grand,
    // angle de travers réduit d'un quart ; le resserrement est augmenté pour que l'épingle (≈ 15 m) reste
    // passable en tenant l'appui environ 2 s. À la manette, le rayon ne dépend plus du temps mais de la croix
    // (« Nerveux » : 14 m dedans, 24 m au neutre, 120 m dehors, pour des virages de 26 à 80 m d'axe).
    fun apply(i: Int) {
        preset = i
        when (i) {
            0 -> { hopH = 0.42f; hopT = 0.20f; slewDeg = 20f; radius = 24f; tighten = 0.35f; driftIn = 1.70f; driftOut = 0.20f; slide = 0.12f; levelT = 0.55f; boostK = 0.45f; boostT = 1.10f; assist = 0.50f; cruise = 22f }
            1 -> { hopH = 0.55f; hopT = 0.28f; slewDeg = 34f; radius = 30f; tighten = 0.45f; driftIn = 2.00f; driftOut = 0.24f; slide = 0.70f; levelT = 0.75f; boostK = 0.55f; boostT = 1.40f; assist = 0.40f; cruise = 22f }
            else -> { hopH = 0.50f; hopT = 0.26f; slewDeg = 26f; radius = 40f; tighten = 0.80f; driftIn = 2.40f; driftOut = 0.30f; slide = 0.35f; levelT = 0.90f; boostK = 0.50f; boostT = 1.60f; assist = 0.60f; cruise = 22f }
        }
    }
}
