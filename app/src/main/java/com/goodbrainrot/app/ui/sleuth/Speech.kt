package com.goodbrainrot.app.ui.sleuth

// ===========================================================================
// Les phrases des enquêtes. Chacune se lit, se touche et s'écoute ; aucune n'est doublée d'une image qui dirait la réponse.
// ===========================================================================

private val CUT = Regex("(?<=\\.) |(?<=,) (?=(pas|not|non|no|а не) )")
/** Les morceaux d'une phrase que la voix enregistre à part : « Ce n'est pas sous la table. » puis « Regarde dans le panier. ». */
internal fun pieces(t: String): List<String> = t.split(CUT)

/** Les phrases d'une langue. */
internal interface Speech {
    val words: Lexicon
    val nothing: String; val you: String
    fun title(a: Affair): String
    fun mystery(level: Int, a: Affair): String
    fun question(a: Affair): String
    /** Les réponses à la question de la fin, la bonne d'abord ; vide : la question est « où », et l'on répond par une cachette. */
    fun answers(a: Affair): List<String>
    fun hint(level: Int, at: Spot, away: Spot?): String
    fun clue(level: Int, c: Clue): String
    /** Les mots de la phrase qui décident pour ce suspect : ils s'allument quand il se relève. */
    fun keys(c: Clue): List<String>
    fun place(at: Spot?): String
    fun joke(j: Joke): String
    /** La lettre du farceur ; [task] : la ligne qui dit où trouver la chose cherchée. */
    fun letter(level: Int, a: Affair, at: Spot?): List<String>
    fun task(level: Int, a: Affair, at: Spot?): String
    fun folk(f: Folk): String
    /** Qui a vu quelque chose : il faut lire son nom pour le trouver. */
    fun who(level: Int, f: Folk): String
    /** Le mot de cette phrase qui dit où, ou qui. */
    fun last(t: String): List<String> = listOf(t.trimEnd('.', '!', '?', ' ').substringAfterLast(' ').substringAfterLast('\''))
    /** Tout ce qui peut s'écrire (pour les voix et les tests). */
    fun everything(): Set<String> {
        val out = LinkedHashSet<String>(); out.addAll(listOf(nothing, you)); Joke.entries.forEach { out.add(joke(it)) }; Folk.entries.forEach { out.add(folk(it)); for (l in 1..Case.LEVELS) out.add(who(l, it)) }
        for (a in Affair.entries) { out.add(title(a)); out.add(question(a)); out.addAll(answers(a)); for (l in 1..Case.LEVELS) { out.add(mystery(l, a)); for (s in goals(a)) { out.addAll(letter(l, a, s)); out.add(task(l, a, s)); if (a == Affair.CAKE) out.add(place(s)) } } }
        for (s in Site.entries) for (l in 1..Case.LEVELS) for (a in s.spots) { if (l < 3) out.add(hint(l, a, null)) else for (b in s.spots) if (a != b) out.add(hint(l, a, b)) }
        val some = Head.entries.drop(1).map { Clue.HasHead(it) } + Neck.entries.drop(1).map { Clue.HasNeck(it) } + Hand.entries.drop(1).map { Clue.HasHand(it) }
        for (l in 1..3) some.forEach { out.add(clue(l, it)) }
        val no = listOf(Clue.AnyHat, Clue.NoHat, Clue.AnyScarf, Clue.NoScarf, Clue.NoGlasses) + Tint.entries.flatMap { listOf(Clue.But(Part.HEAD, it), Clue.But(Part.NECK, it)) }; no.forEach { out.add(clue(3, it)) }
        for (x in listOf(Clue.AnyScarf) + Neck.entries.drop(1).map { Clue.HasNeck(it) }) out.add(clue(3, Clue.Two(x, Clue.NoHat))); for (x in listOf(Clue.AnyHat) + Head.entries.filter { it.tint != null }.map { Clue.HasHead(it) }) out.add(clue(3, Clue.Two(x, Clue.NoScarf)))
        return out
    }
    companion object {
        fun of(language: String): Speech = when (language) { "fr" -> French; "it" -> Italian; "es" -> Spanish; "ru" -> Russian; else -> English }
        /** Où peut se trouver la chose cherchée. */ fun goals(a: Affair): List<Spot?> = if (a.home != null) listOf(a.home) else a.site.big.toList() + null }
}

internal object French : Speech {
    override val words = FrenchWords.LEXICON
    override val nothing = "Je dormais."; override val you = "C'est toi !"
    override fun title(a: Affair) = when (a) {
        Affair.CAKE -> "Le gâteau disparu"; Affair.CARROTS -> "Les carottes croquées"; Affair.SCARF -> "L'écharpe perdue"; Affair.TEDDY -> "Le doudou parti"
        Affair.BELL -> "La cloche de minuit"; Affair.LANTERNS -> "Les lanternes éteintes"; Affair.SNOWMAN -> "Le bonhomme vert"; Affair.GHOST -> "Le fantôme de l'étang"
        Affair.LETTER -> "La lettre sans nom"; Affair.LIBRARY -> "Les livres à l'envers"; Affair.SOCKS -> "Les chaussettes seules"; Affair.PARTY -> "Plus personne !" }
    override fun mystery(level: Int, a: Affair) = when (a) {
        Affair.CAKE -> "Le gâteau a disparu !"; Affair.CARROTS -> "Qui croque les carottes ?"; Affair.SCARF -> "L'écharpe a disparu !"; Affair.TEDDY -> "Où est le doudou ?"
        Affair.BELL -> "La cloche sonne la nuit !"; Affair.LANTERNS -> if (level == 1) "Il fait tout noir !" else "Il n'y a plus de lumière !"; Affair.SNOWMAN -> if (level == 1) "Le bonhomme est vert !" else "Le bonhomme de neige est vert !"; Affair.GHOST -> if (level == 1) "Un fantôme danse !" else "Un fantôme danse sur l'eau !"
        Affair.LETTER -> "Qui a écrit cette lettre ?"; Affair.LIBRARY -> "Les livres sont à l'envers !"; Affair.SOCKS -> if (level == 1) "Où sont les chaussettes ?" else "Il manque une chaussette partout !"; Affair.PARTY -> "Tout le monde a disparu !" }
    override fun question(a: Affair) = when (a) {
        Affair.CAKE -> "Où était le gâteau ?"; Affair.CARROTS -> "Que fait-il avec les carottes ?"; Affair.SCARF -> "Qui avait froid ?"; Affair.TEDDY -> "Que fait le doudou à la fenêtre ?"
        Affair.BELL -> "Pourquoi la cloche sonne ?"; Affair.LANTERNS -> "Que faisait-il le soir ?"; Affair.SNOWMAN -> "Que peint le farceur ?"; Affair.GHOST -> "Qui danse sous le drap ?"
        Affair.LETTER -> "Pour qui est la lettre ?"; Affair.LIBRARY -> "Comment lit-il ?"; Affair.SOCKS -> "Que sont les chaussettes ?"; Affair.PARTY -> "Pour qui est la fête ?" }
    override fun answers(a: Affair) = when (a) {
        Affair.CAKE -> emptyList(); Affair.CARROTS -> listOf("des flûtes", "une soupe", "un nez"); Affair.SCARF -> listOf("les oiseaux", "le lapin", "le bonhomme"); Affair.TEDDY -> listOf("il sèche", "il dort", "il joue")
        Affair.BELL -> listOf("son dos le gratte", "il a faim", "il a froid"); Affair.LANTERNS -> listOf("il lisait", "il dormait", "il volait"); Affair.SNOWMAN -> listOf("un manteau", "un chapeau", "un sapin"); Affair.GHOST -> listOf("le farceur", "un fantôme", "le vent")
        Affair.LETTER -> listOf("pour tous", "pour le lapin", "pour la lune"); Affair.LIBRARY -> listOf("la tête en bas", "dans son lit", "les yeux fermés"); Affair.SOCKS -> listOf("des marionnettes", "des bonnets", "des poissons"); Affair.PARTY -> listOf("pour toi", "pour le farceur", "pour la lune") }
    override fun place(at: Spot?) = when (at) {
        Spot.TABLE -> "sous la table"; Spot.RUG -> "sous le tapis"; Spot.BASKET -> "dans le panier"; Spot.OVEN -> "dans le four"; Spot.POT -> "dans le pot"; Spot.CUPBOARD -> "dans le placard"; Spot.DRAWER -> "dans le tiroir"; Spot.CURTAIN -> "derrière le rideau"
        Spot.CLOTH -> "sous la nappe"; Spot.CRATE -> "dans la caisse"; Spot.BARREL -> "dans le tonneau"; Spot.BENCH -> "sous le banc"; Spot.SACK -> "dans le sac"; Spot.TREE -> "derrière l'arbre"
        Spot.SLED -> "sous la luge"; Spot.PAIL -> "dans le seau"; Spot.FIR -> "derrière le sapin"; Spot.DOOR -> "derrière la porte"; Spot.BOX -> "dans la boîte"; Spot.BONNET -> "sous le bonnet"; Spot.NEST -> "dans le nid"
        Spot.TRUNK -> "dans la malle"; Spot.CUSHION -> "sous le coussin"; Spot.BOOK -> "sous le livre"; Spot.WINDOW -> "à la fenêtre"
        Spot.STONE -> "sous la pierre"; Spot.WELL -> "dans le puits"; Spot.HOLE -> "dans le trou"
        Spot.BOAT -> "dans la barque"; Spot.JETTY -> "sous le ponton"; Spot.NET -> "sous le filet"; Spot.LILY -> "sous la feuille"; Spot.REEDS -> "derrière les roseaux"; null -> "dehors" }
    override fun hint(level: Int, at: Spot, away: Spot?) = when { level == 1 -> place(at); level == 2 || away == null -> "Regarde ${place(at)}."; level == 3 -> "Ce n'est pas ${place(away)}. Regarde ${place(at)}."
        (at.ordinal + away.ordinal) % 2 == 0 -> "Regarde ${place(at)}, pas ${place(away)}."; else -> "Il n'y a rien ${place(away)}. Cherche ${place(at)}." }
    private fun tint(t: Tint, f: Boolean) = when (t) { Tint.RED -> "rouge"; Tint.BLUE -> if (f) "bleue" else "bleu"; Tint.GREEN -> if (f) "verte" else "vert"; Tint.YELLOW -> "jaune" }
    private fun thing(c: Clue): String = when (c) {
        is Clue.HasHead -> when (c.h) { Head.CROWN -> "une couronne"; Head.FLOWER -> "une fleur"; Head.GLASSES -> "des lunettes"; else -> "un chapeau " + tint(c.h.tint!!, false) }
        is Clue.HasNeck -> "une écharpe " + tint(c.n.tint!!, true)
        is Clue.HasHand -> when (c.h) { Hand.MUSHROOM -> "un champignon"; Hand.LEAF -> "une feuille"; else -> "un bâton" }
        Clue.AnyHat -> "un chapeau"; Clue.AnyScarf -> "une écharpe"; Clue.NoHat -> "pas de chapeau"; Clue.NoScarf -> "pas d'écharpe"; Clue.NoGlasses -> "pas de lunettes"
        is Clue.But -> if (c.on == Part.HEAD) "un chapeau, mais pas le " + tint(c.t, false) else "une écharpe, mais pas la " + tint(c.t, true)
        is Clue.Two -> thing(c.a) + " et " + thing(c.b) }
    override fun clue(level: Int, c: Clue): String = if (level == 1) thing(c) else when (c) {
        Clue.NoHat, Clue.NoScarf, Clue.NoGlasses -> "Il n'a ${thing(c)}."
        is Clue.HasHand -> "Il tient ${thing(c)}."
        is Clue.HasNeck -> "Il porte ${thing(c)}."
        else -> "Il a ${thing(c)}." }
    override fun keys(c: Clue): List<String> = when (c) { is Clue.Two -> keys(c.a) + keys(c.b); Clue.NoHat, Clue.NoScarf, Clue.NoGlasses -> listOf("pas", thing(c).substringAfterLast(' ')); is Clue.But -> listOf(if (c.on == Part.HEAD) "chapeau" else "écharpe", "pas", thing(c).substringAfterLast(' ')); else -> thing(c).split(" ").drop(1) }
    override fun who(level: Int, f: Folk) = if (level == 1) folk(f) else "Où est ${folk(f)} ?"
    override fun joke(j: Joke) = when (j) { Joke.FROG -> "Une grenouille !"; Joke.SOCK -> "Une chaussette !"; Joke.SNAIL -> "Un escargot !"; Joke.FLOUR -> "De la farine !"; Joke.SPOON -> "Une cuillère !"; Joke.MOUSE -> "Une souris !"; Joke.BUTTERFLY -> "Un papillon !"; Joke.FISH -> "Un poisson !"; Joke.DUCK -> "Un canard !"; Joke.SNOW -> "De la neige !" }
    /** Où est la chose : « ici » quand le farceur la tient. */
    private fun here(at: Spot?) = if (at == null) "ici" else place(at)
    override fun task(level: Int, a: Affair, at: Spot?) = when (a) {
        Affair.CAKE -> if (level == 1) (if (at == null) "Le gâteau est dehors." else "Le gâteau est ${place(at)}.") else "J'ai caché le gâteau ${place(at)}."
        Affair.CARROTS -> "Les flûtes sont ${here(at)}."; Affair.SCARF -> if (level == 1) "L'écharpe est dans le nid." else "L'écharpe est dans leur nid."; Affair.TEDDY -> "Il sèche à la fenêtre."
        Affair.BELL -> if (at == null) "Ma brosse est ici." else "Ma brosse est tombée ${place(at)}."; Affair.LANTERNS -> "Les lanternes sont ${here(at)}."; Affair.SNOWMAN -> "Les fleurs sont ${here(at)}."; Affair.GHOST -> "Mes chaussons sont ${here(at)}."
        Affair.LETTER -> "Mon crayon est ${here(at)}."; Affair.LIBRARY -> "Mon livre est ${here(at)}."; Affair.SOCKS -> "Elles sont ${here(at)}."; Affair.PARTY -> "Ton cadeau est ${here(at)}." }
    override fun letter(level: Int, a: Affair, at: Spot?): List<String> { val t = task(level, a, at); val short = level == 1; return when (a) {
        Affair.CAKE -> listOf("Pardon !", t, if (short) "Je voulais des bougies." else "Je voulais ajouter les bougies.")
        Affair.CARROTS -> if (short) listOf("Pardon !", "Je fais des flûtes.", t) else listOf("Pardon ! Je ne mange pas les carottes.", "J'en fais des flûtes.", t)
        Affair.SCARF -> if (short) listOf("Pardon !", "Les oiseaux avaient froid.", t) else listOf("Pardon !", "Les petits oiseaux avaient froid.", t)
        Affair.TEDDY -> if (short) listOf("Pardon !", "Le doudou a pris un bain.", t) else listOf("Pardon ! Le doudou sentait la soupe.", "Je lui ai donné un bain.", t)
        Affair.BELL -> if (short) listOf("Pardon !", "Mon dos me gratte.", t) else listOf("Pardon ! Mon dos me gratte.", "Je me frotte à la corde.", t)
        Affair.LANTERNS -> if (short) listOf("Pardon !", "Je lis le soir.", t) else listOf("Pardon ! Mon livre est trop beau.", "Je voulais lire la fin.", t)
        Affair.SNOWMAN -> if (short) listOf("Pardon !", "C'est un manteau vert.", t) else listOf("Pardon ! Le bonhomme rêve du printemps.", "Je lui ai peint un manteau vert.", t)
        Affair.GHOST -> if (short) listOf("Pardon !", "C'est mon drap. Je danse.", t) else listOf("Pardon ! Ce n'est pas un fantôme, c'est mon drap.", "J'apprends à danser et je suis timide.", t)
        Affair.LETTER -> if (short) listOf("Pardon !", "La lettre est pour tous.", t) else listOf("Pardon ! J'ai oublié d'écrire mon nom.", "Cette lettre est pour vous tous.", t)
        Affair.LIBRARY -> if (short) listOf("Pardon !", "Je lis la tête en bas.", t) else listOf("Pardon ! Je lis la tête en bas.", "La fin est peut-être plus drôle.", t)
        Affair.SOCKS -> if (short) listOf("Pardon !", "J'en fais des marionnettes.", t) else listOf("Pardon ! Je fais des marionnettes.", "Ce soir, les chaussettes vont parler !", t)
        Affair.PARTY -> if (short) listOf("Pardon !", "La fête est pour toi.", t) else listOf("Pardon ! Nous étions tous cachés.", "Tu trouves tout. Cette fête est pour toi !", t) } }
    override fun folk(f: Folk) = when (f) { Folk.RABBIT -> "le lapin"; Folk.OWL -> "la chouette"; Folk.HEDGEHOG -> "le hérisson"; Folk.BEAVER -> "le castor"; Folk.LAMB -> "le mouton"; Folk.BEAR -> "l'ours"; Folk.SQUIRREL -> "l'écureuil"; Folk.CAT -> "le chat"; Folk.OTTER -> "la loutre"; Folk.FOX -> "le renard" }
}
