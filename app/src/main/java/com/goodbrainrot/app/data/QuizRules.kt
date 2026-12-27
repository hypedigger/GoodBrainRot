package com.goodbrainrot.app.data

import com.goodbrainrot.app.QuizType
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.random.Random

/**
 * Règles communes à tous les quiz : étoiles de fin de série, XP, choix des mauvaises réponses.
 * Du calcul pur, sans écran ni base : tout est vérifié par QuizRulesTest.
 */
object QuizRules {

    // ---------------------------------------------------------------------------------------------
    // Étoiles et XP
    // ---------------------------------------------------------------------------------------------

    /** Avance exigée sur le pur hasard (1 chance sur N réponses) pour deux et trois étoiles. */
    private const val LUCK_MARGIN_2 = 0.10f
    private const val LUCK_MARGIN_3 = 0.25f

    /**
     * Combien de bonnes réponses DU PREMIER COUP il faut pour deux et pour trois étoiles, sur [questions] questions
     * à [choices] réponses. Le seuil dépend de l'âge ([AgeRules.Rules.stars]), et reste toujours au-dessus de ce que
     * donne le hasard : avec deux réponses, taper n'importe où en réussit déjà la moitié.
     */
    fun starTargets(band: AgeBand, questions: Int, choices: Int): Pair<Int, Int> {
        val (two, three) = AgeRules.of(band).stars
        val luck = 1f / choices.coerceAtLeast(1)
        fun need(share: Float) = ceil(share * questions - 0.001f).toInt().coerceIn(1, questions.coerceAtLeast(1))
        return need(max(two, luck + LUCK_MARGIN_2)) to need(max(three, luck + LUCK_MARGIN_3))
    }

    /** Étoiles de la série : 1 à 3 (finir une série en vaut toujours une). */
    fun stars(band: AgeBand, firstTry: Int, questions: Int, choices: Int): Int {
        val (two, three) = starTargets(band, questions, choices)
        return when { firstTry >= three -> 3; firstTry >= two -> 2; else -> 1 }
    }

    /**
     * XP d'une question trouvée après [mistakes] erreurs ; [points] = le réglage « points par bonne réponse ».
     * Du premier coup : tous les points, comme avant. Au deuxième essai : un cinquième. Ensuite : rien.
     */
    fun xp(mistakes: Int, points: Int): Int = when (mistakes) {
        0 -> points
        1 -> (points + 4) / 5
        else -> 0
    }

    /** Une série à trois étoiles rapporte en plus l'équivalent d'une bonne réponse. */
    fun bonusXp(stars: Int, points: Int): Int = if (stars >= 3) points else 0

    // ---------------------------------------------------------------------------------------------
    // Mauvaises réponses
    // ---------------------------------------------------------------------------------------------

    /** Un item déjà rencontré par l'enfant a trois fois plus de chances de servir de mauvaise réponse. */
    private const val MET_WEIGHT = 3

    /**
     * Tire [count] mauvaises réponses pour [target]. D'abord dans [near] (les items que le quiz met en jeu), en
     * préférant ceux que l'enfant connaît ([met]) ; s'il en manque, dans [far] (la suite du catalogue, du plus
     * familier au plus rare). Jamais deux sosies ensemble tant qu'il reste autre chose ; à défaut, une réponse de
     * moins plutôt qu'un sosie, sauf si [softTwins] (couleurs, formes, lettres, chiffres : tout est différentiable).
     */
    fun distractors(
        type: QuizType,
        target: String,
        near: List<String>,
        far: List<String>,
        count: Int,
        met: Set<String>,
        band: AgeBand = AgeBand.UNSET,
        rnd: Random = Random.Default
    ): List<String> {
        if (count <= 0) return emptyList()
        val picked = ArrayList<String>(count)
        fun banned(id: String) = id == target || id in picked || areTwins(type, id, target) || picked.any { areTwins(type, id, it) }

        val pool = near.filter { it != target }.distinct().toMutableList()
        while (picked.size < count) {
            pool.removeAll { banned(it) }
            if (pool.isEmpty()) break
            val weights = pool.map { weight(type, it, target, met, band) }
            var r = rnd.nextInt(weights.sum())
            var i = 0
            while (r >= weights[i]) { r -= weights[i]; i++ }
            picked.add(pool[i])
        }
        for (id in far) { if (picked.size >= count) break; if (!banned(id)) picked.add(id) }
        // plus rien de neutre : les sosies « à différencier » complètent la question ; les vrais sosies jamais,
        // sauf s'il n'y avait pas une seule autre réponse à proposer
        if (picked.size < count && (softTwins(type) || picked.isEmpty())) {
            val rest = near.filter { it != target && it !in picked }.distinct().shuffled(rnd)
            picked.addAll(rest.take(if (softTwins(type)) count - picked.size else 1))
        }
        return picked
    }

    private fun weight(type: QuizType, id: String, target: String, met: Set<String>, band: AgeBand): Int {
        // « Compte » : les réponses voisines font réfléchir ; à 3-4 ans, on propose plutôt des nombres bien différents
        if (type == QuizType.COUNT) {
            val gap = abs((id.drop(1).toIntOrNull() ?: 0) - (target.drop(1).toIntOrNull() ?: 0))
            return if (band == AgeBand.AGE_3_4) (if (gap >= 2) 4 else 1) else (if (gap <= 2) 4 else 1)
        }
        return if (id in met) MET_WEIGHT else 1
    }

    private fun softTwins(type: QuizType) =
        type == QuizType.COLOR || type == QuizType.SHAPE || type == QuizType.LETTER || type == QuizType.NUMBER || type == QuizType.JOB

    /** [a] et [b] se confondent-ils (même silhouette, ou un nom qui convient aux deux photos) ? */
    fun areTwins(type: QuizType, a: String, b: String): Boolean {
        if (a == b) return false
        return twinGroups(type).any { a in it && b in it } || generic(type, a, b) || generic(type, b, a)
    }

    private fun generic(type: QuizType, name: String, other: String): Boolean =
        type in ANIMAL_TYPES && GENERIC_NAMES[name]?.contains(other) == true

    private val ANIMAL_TYPES = setOf(QuizType.ANIMAL, QuizType.SOUND, QuizType.MAMA, QuizType.IMG_ANIMAL, QuizType.IMG_MIXED)

    private fun twinGroups(type: QuizType): List<Set<String>> = when (type) {
        QuizType.ANIMAL, QuizType.SOUND, QuizType.MAMA, QuizType.IMG_ANIMAL -> ANIMALS
        QuizType.IMG_VEHICLE -> VEHICLES
        QuizType.IMG_DINO -> DINOS
        QuizType.IMG_FLOWER -> FLOWERS
        QuizType.IMG_TREE -> TREES
        QuizType.IMG_MIXED -> MIXED
        QuizType.FLAG -> FLAGS
        QuizType.JOB -> JOBS
        QuizType.COLOR -> COLORS
        QuizType.SHAPE -> SHAPES
        QuizType.LETTER -> LETTERS
        QuizType.NUMBER -> DIGITS
        QuizType.COUNT, QuizType.INSTRUMENT -> emptyList()
    }

    private fun g(ids: String): Set<String> = ids.split(' ').toSet()
    private fun g(prefix: String, ids: String): Set<String> = ids.split(' ').map { prefix + it }.toSet()

    private val BIRDS = g(
        "owl penguin parrot swan eagle peacock flamingo ostrich pigeon crow seagull toucan stork falcon hawk vulture pelican heron " +
            "woodpecker robin sparrow raven magpie hummingbird kingfisher emu kiwi_bird cockatoo macaw crane_bird puffin albatross " +
            "nightingale cassowary goldcrest duck goose hen rooster turkey_bird"
    )

    /** Noms génériques : « Oiseau » conviendrait aussi à une photo de pigeon, « Singe » à un chimpanzé… */
    private val GENERIC_NAMES: Map<String, Set<String>> = mapOf(
        "bird" to BIRDS,
        "snake" to g("cobra python_genus boa_genus rattlesnake anaconda"),
        "monkey" to g("gorilla chimpanzee orangutan baboon marmoset gibbon mandrill"),
        "bear" to g("polar_bear"),
        "whale" to g("orca beluga_whale narwhal"),
        "parrot" to g("cockatoo macaw"),
        "lizard" to g("iguana gecko komodo_dragon gila_monster"),
        "butterfly" to g("moth"),
        "beetle" to g("ladybird firefly")
    )

    /**
     * Animaux qu'un enfant ne peut pas distinguer sur nos photos (toutes regardées une à une) : jamais dans la même
     * question. Volontairement court : deux animaux seulement cousins (canard et oie, otarie et morse) restent ensemble.
     */
    private val ANIMALS = listOf(
        g("deer elk reindeer moose"), g("antelope gazelle pronghorn"), g("ibex chamois"), g("bison buffalo"), g("llama alpaca"),
        g("horse mule donkey"), g("hen rooster"), g("boar warthog"), g("kangaroo wallaby"),
        g("wolf coyote jackal dingo"), g("lynx bobcat"), g("cougar caracal"),
        g("leopard jaguar cheetah snow_leopard clouded_leopard ocelot serval"),
        g("rabbit hare"), g("mouse rat hamster gerbil vole shrew lemming"), g("weasel stoat ferret"), g("hedgehog echidna porcupine"),
        g("armadillo pangolin"), g("bushbaby tarsier"),
        g("seal sea_lion"), g("stingray manta_ray"), g("carp salmon tuna"), g("turtle tortoise"),
        g("frog toad tree_frog bullfrog"), g("salamander newt gila_monster"), g("cobra python_genus boa_genus rattlesnake anaconda"),
        g("crow raven"), g("hawk falcon"), g("heron stork crane_bird"), g("ostrich emu"), g("sparrow nightingale goldcrest"),
        g("bee wasp hornet"), g("grasshopper cricket_insect"), g("spider tarantula tick"), g("ant termite aphid"),
        g("seagull albatross"), g("crocodile komodo_dragon")
    )

    /** Bateau / navire : un enfant les appelle pareil. Un camion de pompiers est un camion, une voiture de police une voiture. */
    private val VEHICLES = listOf(g("boat ship"), g("truck fire_truck"), g("car police"))

    private val DINOS = listOf(g("diplodocus brachiosaurus brontosaurus"), g("trex allosaurus"), g("velociraptor compsognathus"))

    /** Fleurs de même forme et de même couleur sur la photo. */
    private val FLOWERS = listOf(
        g("oxeye_daisy daisy"),                      // marguerite / pâquerette
        g("rose peony camellia carnation"),          // fleurs rondes à pétales serrés
        g("pansy violet"),                           // pensée / violette
        g("lily amaryllis hibiscus"),                // grandes trompettes
        g("camellia hibiscus"),                      // grandes fleurs roses sur feuillage sombre
        g("lilac wisteria rhododendron"),            // grappes mauves
        g("hydrangea rhododendron"),                 // grosses boules de fleurs
        g("lavender heather"),                       // petits épis violets
        g("lupin foxglove hyacinth snapdragon"),     // épis dressés
        g("lily_of_the_valley snowdrop"),            // clochettes blanches penchées
        g("dahlia chrysanthemum"),                   // pompons
        g("cyclamen fuchsia"),                       // pétales retroussés roses
        g("geranium begonia"),                       // fleurs de balcon rouges
        g("dandelion marigold buttercup primrose"),  // petites fleurs jaunes / orangées
        g("daffodil primrose"),                      // jaunes de printemps
        g("crocus tulip magnolia"),                  // coupes dressées
        g("gerbera marigold oxeye_daisy")            // marguerites colorées
    )

    /** Arbres : même silhouette, mêmes fruits à l'œil d'un enfant, ou un nom qui conviendrait aux deux photos. */
    private val TREES = listOf(
        g("fir cedar monkey_puzzle larch"),          // grands conifères en pointe
        g("palm_tree coconut_palm"),                 // palmier / cocotier
        g("cypress poplar"),                         // colonnes dressées
        g("pine umbrella_pine"),                     // pin / pin parasol
        g("umbrella_pine acacia baobab"),            // couronnes plates en parasol
        g("chestnut_tree horse_chestnut"),           // bogues piquantes
        g("hazel walnut_tree almond_tree"),          // fruits secs dans leur coque verte
        g("cherry_tree japanese_cherry"),            // cerisier / cerisier du Japon
        g("maple japanese_maple"),                   // érable / érable du Japon
        g("maple larch"),                            // feuillages d'automne orangés
        g("orange_tree tangerine_tree persimmon_tree"),   // boules orange
        g("peach_tree apricot_tree"),                // pêche / abricot
        g("apple_tree pomegranate_tree"),            // gros fruits rouges et ronds
        g("lemon_tree quince_tree"),                 // gros fruits jaunes
        g("pear_tree quince_tree"),
        g("pear_tree avocado_tree"),                 // fruits verts en poire
        g("avocado_tree mango_tree papaya_tree"),    // fruits verts pendants
        g("plum_tree fig_tree"),                     // fruits violets
        g("cherry_tree coffee_tree"),                // petites boules rouges
        g("holly rowan coffee_tree")                 // grappes de baies
    )

    /** Un arbre en fleurs à côté d'une fleur : le bouquet rose du cerisier du Japon ; le mimosa, qui est un acacia. */
    private val TREES_AND_FLOWERS =
        listOf("peony", "carnation", "camellia", "hydrangea", "rhododendron", "lilac", "magnolia").map { setOf("japanese_cherry", it) } +
            listOf(g("acacia mimosa"))

    /**
     * « Tout mélangé » : la règle de chaque famille (les clés ne se recoupent pas d'une famille à l'autre), et la grue,
     * oiseau ou engin, qui porte le même nom en français, en anglais et en italien.
     */
    private val MIXED = ANIMALS + VEHICLES + DINOS + FLOWERS + TREES + TREES_AND_FLOWERS + listOf(g("crane_bird crane_vehicle"))

    /** Drapeaux qu'un enfant confond (regardés un à un) : mêmes couleurs aux mêmes places, seul un détail change, ou l'un est le miroir de l'autre. */
    private val FLAGS = listOf(
        g("fl_", "id mc pl"),   // Indonésie / Monaco / Pologne, la même à l'envers
        g("fl_", "ro td"),   // Roumanie / Tchad
        g("fl_", "nl lu"),   // Pays-Bas / Luxembourg
        g("fl_", "jo ps ae kw sd"),   // Jordanie / Palestine / Émirats / Koweït / Soudan
        g("fl_", "au nz"),   // Australie / Nouvelle-Zélande
        g("fl_", "ie ci"),   // Irlande / Côte d'Ivoire
        g("fl_", "it mx"),   // Italie / Mexique
        g("fl_", "sn ml gn"),   // Sénégal / Mali / Guinée
        g("fl_", "ni sv hn"),   // Nicaragua / Salvador / Honduras
        g("fl_", "co ec ve"),   // Colombie / Équateur / Venezuela
        g("fl_", "qa bh"),   // Qatar / Bahreïn
        g("fl_", "ru si sk"),   // Russie / Slovénie / Slovaquie
        g("fl_", "us lr my"),   // États-Unis / Liberia / Malaisie
        g("fl_", "sy iq eg ye"),   // Syrie / Irak / Égypte / Yémen
        g("fl_", "at lv"),   // Autriche / Lettonie
        g("fl_", "in ne"),   // Inde / Niger
        g("fl_", "tr tn"),   // Turquie / Tunisie
        g("fl_", "gh bo")    // Ghana / Bolivie
    )

    /** Métiers à la tenue presque identique sur les dessins. */
    private val JOBS = listOf(
        g("job_", "cook baker pastry_chef butcher"), g("job_", "doctor nurse pharmacist scientist"), g("job_", "pilot sailor train_driver"),
        g("job_", "builder electrician plumber mechanic"), g("job_", "teacher librarian")
    )

    private val COLORS = listOf(g("col_", "red orange"), g("col_", "red pink"), g("col_", "pink purple"), g("col_", "orange yellow"), g("col_", "brown orange"))
    private val SHAPES = listOf(g("sh_", "CIRCLE OVAL"), g("sh_", "SQUARE RECTANGLE"), g("sh_", "CIRCLE HEXAGON"))

    /** Lettres proches à l'œil ou à l'oreille (alphabets latin et russe). */
    private val LETTERS = listOf(
        "OQ", "CG", "EF", "MN", "MW", "UV", "BP", "BD", "PR", "IJ", "IL", "NÑ", "SZ", "DT", "VW", "KX",
        "ЕЁ", "ИЙ", "ШЩ", "ЭЕ", "БВ", "БП", "ДТ", "ЗС", "ЗЭ", "ЦЩ", "ЬЫ", "НИ", "ОЮ", "ГК", "ЖШ"
    ).map { pair -> pair.map { "l$it" }.toSet() }

    private val DIGITS = listOf(g("n", "6 9"), g("n", "1 7"), g("n", "3 8"), g("n", "0 8"))
}
