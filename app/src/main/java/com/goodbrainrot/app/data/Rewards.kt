package com.goodbrainrot.app.data

/**
 * Les pièces : une seule bourse par enfant, la même dans toute l'appli. Les jeux paient comme avant (une course de
 * Vroum : une centaine de pièces) ; apprendre rapporte nettement plus. Tous les montants de l'apprentissage sont dans
 * [table]. Rien n'est tiré au sort, rien ne se perd, rien ne dépend du jour ni de l'heure.
 *
 * Du calcul pur, vérifié par RewardsTest (qui contient aussi les prix des deux boutiques, en séries de quiz).
 */
object Rewards {
    /**
     * Quiz, par question : [firstTry] trouvée du premier coup, [laterTry] trouvée ensuite, [finish] pour chaque question
     * d'une série menée au bout, [newItem] quand un mot vient d'être acquis pour de bon.
     * Leçons de musique : [phrase] par phrase apprise ; le morceau entier paie selon sa difficulté ([SONG]).
     */
    class Pay(val firstTry: Int, val laterTry: Int, val finish: Int, val newItem: Int, val phrase: Int)

    /**
     * Un petit se trompe plus souvent : chaque réussite lui rapporte un peu plus, pour qu'une série ordinaire vaille
     * autant à 3 ans qu'à 7 (environ 180 pièces pour dix questions).
     */
    private val table: Map<AgeBand, Pay> = mapOf(
        AgeBand.UNSET to Pay(firstTry = 17, laterTry = 4, finish = 3, newItem = 10, phrase = 25),
        AgeBand.AGE_3_4 to Pay(firstTry = 18, laterTry = 6, finish = 3, newItem = 10, phrase = 28),
        AgeBand.AGE_5_6 to Pay(firstTry = 17, laterTry = 4, finish = 3, newItem = 10, phrase = 25),
        AgeBand.AGE_7_PLUS to Pay(firstTry = 16, laterTry = 3, finish = 3, newItem = 10, phrase = 22)
    )
    /** Morceau joué en entier : facile, moyen, difficile. */
    private val SONG = listOf(70, 100, 140)
    /** En plus, la première fois qu'on sait jouer un morceau. */
    private const val NEW_SONG = 50
    /** Un concert mené jusqu'au salut, avec un morceau facile, moyen, difficile : moins que d'apprendre, plus qu'un tour de jeu. */
    private val CONCERT = listOf(40, 60, 80)

    /** Cadeau de bienvenue d'un nouvel enfant, comme au garage de Vroum depuis toujours. */
    const val WELCOME = 100

    fun of(band: AgeBand): Pay = table.getValue(band)

    /** Une question de quiz réussie. */
    fun answer(band: AgeBand, firstTry: Boolean, newItem: Boolean): Int =
        of(band).let { (if (firstTry) it.firstTry else it.laterTry) + (if (newItem) it.newItem else 0) }

    /** Une série de [questions] questions menée au bout. */
    fun finish(band: AgeBand, questions: Int): Int = of(band).finish * questions

    fun phrase(band: AgeBand): Int = of(band).phrase

    /**
     * Petites mains : une manche réussie sur [rounds], quel que soit le nombre d'essais (on ne perd jamais). Une série
     * vaut à peu près une série de quiz pour les petits ; les grands, qui vont plus vite, y gagnent un peu moins.
     */
    fun little(band: AgeBand, rounds: Int, last: Boolean): Int {
        val whole = when (band) { AgeBand.AGE_3_4 -> 170; AgeBand.AGE_7_PLUS -> 130; else -> 150 }
        return whole / rounds + (if (last) 12 else 0)
    }

    /** Le dessin qui prend vie : une course sur la table, [stars] étoiles de papier attrapées. */
    fun alive(stars: Int): Int = if (stars <= 0) 0 else (8 + stars).coerceAtMost(110)
    /** Saut vers les étoiles : [clouds] nuages gravis et [stars] étoiles attrapées ; une belle ascension vaut une course de Vroum. */
    fun jump(clouds: Int, stars: Int): Int = if (clouds <= 0) 0 else (10 + clouds * 3 + stars * 2).coerceAtMost(180)
    /**
     * Les Copains Boing : un match (moins d'une minute), gagné ou non ; les [bravos] récompensent les beaux gestes, avec un
     * plafond. À durée égale, un quiz rapporte toujours nettement plus.
     */
    fun arena(won: Boolean, bravos: Int): Int = 18 + (bravos / 8).coerceIn(0, 18) + (if (won) 8 else 0)
    /** Une enquête résolue : [alone] phrases lues sans aide (4 à 6 minutes de lecture). */
    fun sleuth(alone: Int): Int = 40 + 4 * alone.coerceIn(0, 12)
    /** Turbo Bateau : une course à quatre, finie à la place [place] (1 à 4), et les étoiles de mer cueillies ; autant qu'une course de Vroum au mieux. */
    fun boat(place: Int, stars: Int): Int = 46 + 14 * (4 - place.coerceIn(1, 4)) + (stars / 2).coerceIn(0, 22)
    /** Une boule finie : [things] objets collés, [counted] défis « compte avec moi » réussis (autant qu'une course de Vroum). */
    fun ball(things: Int, counted: Int): Int = 40 + (things / 10).coerceAtMost(40) + 8 * counted.coerceAtMost(6)
    /** Un lieu avalé tout entier (Le trou gourmand) : autant que Roulacolle, pour une partie aussi longue. */
    fun hole(things: Int, counted: Int): Int = 40 + (things / 6).coerceAtMost(40) + 8 * counted.coerceAtMost(6)
    /** Mine de rien : une descente ; surtout les galeries finies, un peu le score. */
    fun mine(score: Int, galleries: Int): Int = 10 + (score / 150).coerceAtMost(40) + 20 * galleries.coerceAtMost(4)
    /** Le flipper de la maison : trois billes, une à trois minutes ; à durée égale, moins qu'un quiz. */
    fun pinball(score: Int): Int = if (score <= 0) 0 else 10 + (score / 4000).coerceAtMost(50)
    /** Le poisson-lune de la borne d'arcade : une partie d'une à deux minutes. */
    fun puffer(score: Int): Int = if (score <= 0) 0 else 6 + (score / 40).coerceAtMost(44)
    /** Le jeu des mots : une partie ; un peu le score, surtout les lieux traversés. */
    fun words(score: Int, places: Int): Int = if (score <= 0) 0 else 10 + (score / 200).coerceAtMost(40) + 15 * places.coerceIn(0, 4)
    /** Boîte à matières : une réaction découverte, payée une seule fois par enfant. Le reste du jeu ne rapporte rien. */
    const val WONDER = 20
    /** Un dinosaure à la maison : première éclosion d'une espèce, puis chaque chose apprise ; une seule fois par enfant. */
    const val DINO_HATCH = 30
    const val DINO_FACT = 10

    /** Soleil contre Lune : un duel à deux ; la même récompense, qui que soit le plus rapide. */
    const val DUEL = 24
    /** Le chasseur de couleurs : un objet trouvé ([new] : une couleur qui manquait à l'arc-en-ciel, ou une demande spéciale). */
    fun hunt(new: Boolean): Int = if (new) 10 else 2
    /** L'arc-en-ciel entier : le premier de la journée, puis les suivants. */
    fun huntRainbow(first: Boolean): Int = if (first) 90 else 20

    /** Le grand lancer : [throws] lancers, et un petit plus pour avoir trouvé le plus long du premier coup. */
    fun toss(throws: Int, right: Boolean): Int = throws * 22 + (if (right) 18 else 0)

    /** Une partie de billes : [lit] perles allumées, un plus pour les avoir toutes eues. */
    fun pegs(lit: Int, won: Boolean): Int = if (lit == 0) 0 else (6 + lit / 2 + (if (won) 20 else 0)).coerceAtMost(70)

    /** Un vol en balai : [metres] parcourus, [stars] étoiles (autant qu'une course de Vroum, au plus). */
    fun broom(metres: Int, stars: Int): Int = if (metres < 30) 0 else (12 + metres / 12 + stars / 3).coerceAtMost(110)
    /** Une course dans la mine : [metres] parcourus, [nuggets] pépites. */
    fun run(metres: Int, nuggets: Int): Int = if (metres < 30) 0 else (12 + metres / 14 + nuggets / 5).coerceAtMost(110)

    /** Une partie de Boa glouton : [score] points (autant qu'un vol en balai, au plus). */
    fun boa(score: Int): Int = if (score < 30) 0 else (10 + score / 40).coerceAtMost(110)

    /** Un morceau de difficulté [level] (1 à 3) joué en entier ; [first] : l'enfant ne le savait pas encore. */
    fun song(level: Int, first: Boolean): Int = SONG[(level - 1).coerceIn(0, 2)] + (if (first) NEW_SONG else 0)
    fun concert(level: Int): Int = CONCERT[(level - 1).coerceIn(0, 2)]
    /** La surprise au bout d'un monde de l'aventure ; chacune ne s'ouvre qu'une fois. */
    const val ADVENTURE_GIFT = 150
    /** Tous les astres du voyage rencontrés : une seule fois. */
    const val SPACE_TRIP = 120
    /** Le petit laboratoire : une découverte, payée une seule fois par enfant. */
    const val LAB_FIND = 15
    /** La piste secrète : une affaire résolue. */
    const val TRAIL_CASE = 60
    /** Tous les lieux du corps visités : une seule fois. */
    const val BODY_TRIP = 100

    /**
     * Un niveau d'Animaux en gelée fini : [first] fois davantage, puis pour chaque étoile de plus qu'avant ([newStars]).
     * Le mode calme paie un peu selon le score, avec un plafond : on y reste pour le plaisir.
     */
    fun cubePlan(level: Int, first: Boolean): Int = if (first) 25 + 5 * level.coerceIn(0, 2) else 8
    fun marblePuzzle(stage: Int, first: Boolean): Int = if (first) 20 + 10 * stage.coerceIn(0, 2) else 6
    fun jellyLevel(first: Boolean, newStars: Int): Int = (if (first) 35 else 15) + 10 * newStars.coerceIn(0, 3)
    fun jellyCalm(score: Int): Int = (score / 250).coerceIn(0, 50)

    /**
     * Une tour renversée au lance-pierre avec [stars] étoiles (1 à 3) ; chaque étoile gagnée pour la première fois compte
     * en plus ([before] : les étoiles déjà obtenues sur cette tour). Trois étoiles d'un coup : autant qu'une course.
     */
    fun tower(stars: Int, before: Int): Int = 10 + 12 * stars + 25 * (stars - before).coerceAtLeast(0)

    /** Un vol à dos de dragon mené jusqu'au grand feu : [stars] étoiles (1 à 3), dont celles gagnées pour la première fois, et [right] bonnes portes. */
    fun wings(stars: Int, before: Int, kites: Int): Int = 30 + 14 * stars + 25 * (stars - before).coerceAtLeast(0) + 2 * kites.coerceIn(0, 12)

    /**
     * Première ouverture de la bourse commune : les pièces de Vroum et celles du jardin s'additionnent. Un enfant qui
     * n'avait jamais ouvert Vroum reçoit le cadeau du garage (plus 20 pièces par étoile de circuit).
     */
    fun openingPurse(vroum: Int?, garden: Int?, vroumStars: Int): Int = (vroum ?: garageGift(vroumStars)) + (garden ?: 0)
    fun garageGift(vroumStars: Int): Int = WELCOME + 20 * vroumStars

    /** Un livre animé refermé : [pages] doubles pages écoutées jusqu'au bout. L'histoire du soir, elle, ne rapporte rien. */
    fun story(pages: Int): Int = 8 * pages.coerceIn(0, 8)

    /** Un village aux cerbères de [score] points. */
    fun village(score: Int): Int = if (score < 30) 0 else (10 + score / 25).coerceAtMost(110)

    /** Quelque chose à acheter : [id] dans sa boutique, et son prix. */
    open class Item(val id: String, val price: Int)

    /**
     * Ce qui VIENT de devenir possible en passant de [before] à [now] pièces : le plus beau (le plus cher), ou rien.
     * Ce que l'enfant pouvait déjà s'offrir avant n'est pas redit à chaque fois.
     */
    fun <T : Item> justWithinReach(items: List<T>, before: Int, now: Int): T? =
        items.filter { it.price in (before + 1)..now }.maxByOrNull { it.price }
}
