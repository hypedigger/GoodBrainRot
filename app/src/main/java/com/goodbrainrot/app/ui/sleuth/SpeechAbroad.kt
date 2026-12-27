package com.goodbrainrot.app.ui.sleuth

// ===========================================================================
// Les enquêtes en anglais, en italien, en espagnol et en russe. Écrites dans chaque langue, pas traduites mot à mot : des mots
// courts, et jamais un accord qui dirait si le farceur est un garçon ou une fille.
// ===========================================================================

internal object English : Speech {
    override val words = EnglishWords.LEXICON
    override val nothing = "I was asleep."; override val you = "It's you!"
    override fun title(a: Affair) = when (a) {
        Affair.CAKE -> "The Missing Cake"; Affair.CARROTS -> "The Nibbled Carrots"; Affair.SCARF -> "The Lost Scarf"; Affair.TEDDY -> "Where Is Teddy?"
        Affair.BELL -> "The Midnight Bell"; Affair.LANTERNS -> "The Dark Lanterns"; Affair.SNOWMAN -> "The Green Snowman"; Affair.GHOST -> "The Ghost on the Pond"
        Affair.LETTER -> "The Letter with No Name"; Affair.LIBRARY -> "The Upside Down Books"; Affair.SOCKS -> "The Lonely Socks"; Affair.PARTY -> "Nobody Here!" }
    override fun mystery(level: Int, a: Affair) = when (a) {
        Affair.CAKE -> "The cake is gone!"; Affair.CARROTS -> "Who nibbles the carrots?"; Affair.SCARF -> "The scarf is gone!"; Affair.TEDDY -> "Where is Teddy?"
        Affair.BELL -> "The bell rings at night!"; Affair.LANTERNS -> if (level == 1) "It is so dark!" else "There is no more light!"; Affair.SNOWMAN -> if (level == 1) "It is green!" else "The snowman is green!"; Affair.GHOST -> if (level == 1) "A ghost can dance!" else "A ghost is dancing on the water!"
        Affair.LETTER -> "Who wrote this letter?"; Affair.LIBRARY -> "The books are upside down!"; Affair.SOCKS -> if (level == 1) "Where are the socks?" else "Every pair is missing a sock!"; Affair.PARTY -> "Everybody is gone!" }
    override fun question(a: Affair) = when (a) {
        Affair.CAKE -> "Where was the cake?"; Affair.CARROTS -> "What did the joker make with the carrots?"; Affair.SCARF -> "Who was cold?"; Affair.TEDDY -> "What is Teddy doing at the window?"
        Affair.BELL -> "Why does the bell ring?"; Affair.LANTERNS -> "What was the joker doing at night?"; Affair.SNOWMAN -> "What did the joker paint?"; Affair.GHOST -> "Who dances under the sheet?"
        Affair.LETTER -> "Who is the letter for?"; Affair.LIBRARY -> "How does the joker read?"; Affair.SOCKS -> "What are the socks now?"; Affair.PARTY -> "Who is the party for?" }
    override fun answers(a: Affair) = when (a) {
        Affair.CAKE -> emptyList(); Affair.CARROTS -> listOf("flutes", "soup", "a nose"); Affair.SCARF -> listOf("the birds", "the rabbit", "the snowman"); Affair.TEDDY -> listOf("drying", "sleeping", "playing")
        Affair.BELL -> listOf("an itchy back", "an empty tummy", "cold paws"); Affair.LANTERNS -> listOf("reading", "sleeping", "flying"); Affair.SNOWMAN -> listOf("a coat", "a hat", "a tree"); Affair.GHOST -> listOf("the joker", "a ghost", "the wind")
        Affair.LETTER -> listOf("for everybody", "for the rabbit", "for the moon"); Affair.LIBRARY -> listOf("upside down", "under the water", "with closed eyes"); Affair.SOCKS -> listOf("puppets", "hats", "fish"); Affair.PARTY -> listOf("for you", "for the joker", "for the moon") }
    override fun place(at: Spot?) = when (at) {
        Spot.TABLE -> "under the table"; Spot.RUG -> "under the rug"; Spot.BASKET -> "in the basket"; Spot.OVEN -> "in the oven"; Spot.POT -> "in the pot"; Spot.CUPBOARD -> "in the cupboard"; Spot.DRAWER -> "in the drawer"; Spot.CURTAIN -> "behind the curtain"
        Spot.CLOTH -> "under the cloth"; Spot.CRATE -> "in the crate"; Spot.BARREL -> "in the barrel"; Spot.BENCH -> "under the bench"; Spot.SACK -> "in the sack"; Spot.TREE -> "behind the tree"
        Spot.SLED -> "under the sled"; Spot.PAIL -> "in the pail"; Spot.FIR -> "behind the tree"; Spot.DOOR -> "behind the door"; Spot.BOX -> "in the box"; Spot.BONNET -> "under the cap"; Spot.NEST -> "in the nest"
        Spot.TRUNK -> "in the chest"; Spot.CUSHION -> "under the cushion"; Spot.BOOK -> "under the book"; Spot.WINDOW -> "at the window"
        Spot.STONE -> "under the stone"; Spot.WELL -> "in the well"; Spot.HOLE -> "in the hole"
        Spot.BOAT -> "in the boat"; Spot.JETTY -> "under the dock"; Spot.NET -> "under the net"; Spot.LILY -> "under the leaf"; Spot.REEDS -> "behind the reeds"; null -> "outside" }
    override fun hint(level: Int, at: Spot, away: Spot?) = when { level == 1 -> place(at); level == 2 || away == null -> "Look ${place(at)}."; level == 3 -> "It's not ${place(away)}. Look ${place(at)}."
        (at.ordinal + away.ordinal) % 2 == 0 -> "Look ${place(at)}, not ${place(away)}."; else -> "There is nothing ${place(away)}. Look ${place(at)}." }
    private fun tint(t: Tint) = when (t) { Tint.RED -> "red"; Tint.BLUE -> "blue"; Tint.GREEN -> "green"; Tint.YELLOW -> "yellow" }
    private fun thing(c: Clue): String = when (c) {
        is Clue.HasHead -> when (c.h) { Head.CROWN -> "a crown"; Head.FLOWER -> "a flower"; Head.GLASSES -> "glasses"; else -> "a ${tint(c.h.tint!!)} hat" }
        is Clue.HasNeck -> "a ${tint(c.n.tint!!)} scarf"
        is Clue.HasHand -> when (c.h) { Hand.MUSHROOM -> "a mushroom"; Hand.LEAF -> "a leaf"; else -> "a stick" }
        Clue.AnyHat -> "a hat"; Clue.AnyScarf -> "a scarf"; Clue.NoHat -> "no hat"; Clue.NoScarf -> "no scarf"; Clue.NoGlasses -> "no glasses"
        is Clue.But -> (if (c.on == Part.HEAD) "hat" else "scarf") + " is not " + tint(c.t)
        is Clue.Two -> thing(c.a) + " and " + thing(c.b) }
    override fun clue(level: Int, c: Clue): String = if (level == 1) thing(c) else when (c) {
        is Clue.But -> "The joker's ${thing(c)}."
        is Clue.HasHand -> "The joker holds ${thing(c)}."
        else -> "The joker has ${thing(c)}." }
    override fun keys(c: Clue): List<String> = when (c) { is Clue.Two -> keys(c.a) + keys(c.b); else -> thing(c).split(" ") - setOf("a", "is") }
    override fun who(level: Int, f: Folk) = if (level == 1) folk(f) else "Where is ${folk(f)}?"
    override fun joke(j: Joke) = when (j) { Joke.FROG -> "A frog!"; Joke.SOCK -> "A sock!"; Joke.SNAIL -> "A snail!"; Joke.FLOUR -> "Some flour!"; Joke.SPOON -> "A spoon!"; Joke.MOUSE -> "A mouse!"; Joke.BUTTERFLY -> "A butterfly!"; Joke.FISH -> "A fish!"; Joke.DUCK -> "A duck!"; Joke.SNOW -> "Some snow!" }
    private fun here(at: Spot?) = if (at == null) "here" else place(at)
    override fun task(level: Int, a: Affair, at: Spot?) = when (a) {
        Affair.CAKE -> if (level == 1) "The cake is ${place(at)}." else "I hid the cake ${place(at)}."
        Affair.CARROTS -> "The flutes are ${here(at)}."; Affair.SCARF -> if (level == 1) "The scarf is in the nest." else "The scarf is in their nest."; Affair.TEDDY -> "Teddy is drying at the window."
        Affair.BELL -> if (at == null) "My brush is here." else "My brush fell ${place(at)}."; Affair.LANTERNS -> "The lanterns are ${here(at)}."; Affair.SNOWMAN -> "The flowers are ${here(at)}."; Affair.GHOST -> "My slippers are ${here(at)}."
        Affair.LETTER -> "My pencil is ${here(at)}."; Affair.LIBRARY -> "My book is ${here(at)}."; Affair.SOCKS -> "The puppets are ${here(at)}."; Affair.PARTY -> "Your present is ${here(at)}." }
    override fun letter(level: Int, a: Affair, at: Spot?): List<String> { val t = task(level, a, at); val short = level == 1; return when (a) {
        Affair.CAKE -> listOf("Sorry!", t, if (short) "I wanted candles." else "I wanted to add the candles.")
        Affair.CARROTS -> if (short) listOf("Sorry!", "I make flutes.", t) else listOf("Sorry! I don't eat the carrots.", "I make flutes with them.", t)
        Affair.SCARF -> if (short) listOf("Sorry!", "The birds were cold.", t) else listOf("Sorry!", "The little birds were cold.", t)
        Affair.TEDDY -> if (short) listOf("Sorry!", "Teddy had a bath.", t) else listOf("Sorry! Teddy smelled like soup.", "I gave Teddy a bath.", t)
        Affair.BELL -> if (short) listOf("Sorry!", "My back is itchy.", t) else listOf("Sorry! My back is itchy.", "I rub it on the rope.", t)
        Affair.LANTERNS -> if (short) listOf("Sorry!", "I read at night.", t) else listOf("Sorry! My book is so good.", "I wanted to read the end.", t)
        Affair.SNOWMAN -> if (short) listOf("Sorry!", "It is a green coat.", t) else listOf("Sorry! The snowman dreams of spring.", "I painted a green coat.", t)
        Affair.GHOST -> if (short) listOf("Sorry!", "It is my sheet. I dance.", t) else listOf("Sorry! It's not a ghost, it's my sheet.", "I'm learning to dance and I'm shy.", t)
        Affair.LETTER -> if (short) listOf("Sorry!", "It is for everybody.", t) else listOf("Sorry! I forgot to write my name.", "This letter is for everybody.", t)
        Affair.LIBRARY -> if (short) listOf("Sorry!", "I read upside down.", t) else listOf("Sorry! I read upside down.", "Maybe the end is funnier like this.", t)
        Affair.SOCKS -> if (short) listOf("Sorry!", "I make puppets.", t) else listOf("Sorry! I make puppets.", "Tonight, the socks will talk!", t)
        Affair.PARTY -> if (short) listOf("Sorry!", "The party is for you.", t) else listOf("Sorry! We were all hiding.", "You find everything. This party is for you!", t) } }
    override fun folk(f: Folk) = when (f) { Folk.RABBIT -> "the rabbit"; Folk.OWL -> "the owl"; Folk.HEDGEHOG -> "the hedgehog"; Folk.BEAVER -> "the beaver"; Folk.LAMB -> "the sheep"; Folk.BEAR -> "the bear"; Folk.SQUIRREL -> "the squirrel"; Folk.CAT -> "the cat"; Folk.OTTER -> "the otter"; Folk.FOX -> "the fox" }
}

internal object Italian : Speech {
    override val words = ItalianWords.LEXICON
    override val nothing = "Io dormivo."; override val you = "Sei tu!"
    override fun title(a: Affair) = when (a) {
        Affair.CAKE -> "La torta sparita"; Affair.CARROTS -> "Le carote rosicchiate"; Affair.SCARF -> "La sciarpa perduta"; Affair.TEDDY -> "Dov'è l'orsetto?"
        Affair.BELL -> "La campana di mezzanotte"; Affair.LANTERNS -> "Le lanterne spente"; Affair.SNOWMAN -> "Il pupazzo verde"; Affair.GHOST -> "Il fantasma dello stagno"
        Affair.LETTER -> "La lettera senza nome"; Affair.LIBRARY -> "I libri a testa in giù"; Affair.SOCKS -> "I calzini soli"; Affair.PARTY -> "Non c'è nessuno!" }
    override fun mystery(level: Int, a: Affair) = when (a) {
        Affair.CAKE -> "La torta è sparita!"; Affair.CARROTS -> "Chi rosicchia le carote?"; Affair.SCARF -> "La sciarpa è sparita!"; Affair.TEDDY -> "Dov'è l'orsetto?"
        Affair.BELL -> "La campana suona di notte!"; Affair.LANTERNS -> if (level == 1) "È tutto buio!" else "Non c'è più luce!"; Affair.SNOWMAN -> if (level == 1) "Il pupazzo è verde!" else "Il pupazzo di neve è verde!"; Affair.GHOST -> if (level == 1) "Un fantasma balla!" else "Un fantasma balla sull'acqua!"
        Affair.LETTER -> "Chi ha scritto questa lettera?"; Affair.LIBRARY -> "I libri sono a testa in giù!"; Affair.SOCKS -> if (level == 1) "Dove sono i calzini?" else "Manca sempre un calzino!"; Affair.PARTY -> "Sono spariti tutti!" }
    override fun question(a: Affair) = when (a) {
        Affair.CAKE -> "Dov'era la torta?"; Affair.CARROTS -> "Che cosa fa con le carote?"; Affair.SCARF -> "Chi aveva freddo?"; Affair.TEDDY -> "Che cosa fa l'orsetto alla finestra?"
        Affair.BELL -> "Perché suona la campana?"; Affair.LANTERNS -> "Che cosa faceva di sera?"; Affair.SNOWMAN -> "Che cosa ha dipinto?"; Affair.GHOST -> "Chi balla sotto il lenzuolo?"
        Affair.LETTER -> "Per chi è la lettera?"; Affair.LIBRARY -> "Come legge il burlone?"; Affair.SOCKS -> "Che cosa sono ora i calzini?"; Affair.PARTY -> "Per chi è la festa?" }
    override fun answers(a: Affair) = when (a) {
        Affair.CAKE -> emptyList(); Affair.CARROTS -> listOf("dei flauti", "una zuppa", "un naso"); Affair.SCARF -> listOf("gli uccellini", "il coniglio", "il pupazzo"); Affair.TEDDY -> listOf("si asciuga", "dorme", "gioca")
        Affair.BELL -> listOf("la schiena prude", "ha fame", "ha freddo"); Affair.LANTERNS -> listOf("leggeva", "dormiva", "volava"); Affair.SNOWMAN -> listOf("un cappotto", "un cappello", "un abete"); Affair.GHOST -> listOf("il burlone", "un fantasma", "il vento")
        Affair.LETTER -> listOf("per tutti", "per il coniglio", "per la luna"); Affair.LIBRARY -> listOf("a testa in giù", "sotto l'acqua", "a occhi chiusi"); Affair.SOCKS -> listOf("marionette", "berretti", "pesci"); Affair.PARTY -> listOf("per te", "per il burlone", "per la luna") }
    override fun place(at: Spot?) = when (at) {
        Spot.TABLE -> "sotto il tavolo"; Spot.RUG -> "sotto il tappeto"; Spot.BASKET -> "nel cesto"; Spot.OVEN -> "nel forno"; Spot.POT -> "nel vaso"; Spot.CUPBOARD -> "nella credenza"; Spot.DRAWER -> "nel cassetto"; Spot.CURTAIN -> "dietro la tenda"
        Spot.CLOTH -> "sotto la tovaglia"; Spot.CRATE -> "nella cassa"; Spot.BARREL -> "nella botte"; Spot.BENCH -> "sotto la panca"; Spot.SACK -> "nel sacco"; Spot.TREE -> "dietro l'albero"
        Spot.SLED -> "sotto la slitta"; Spot.PAIL -> "nel secchio"; Spot.FIR -> "dietro l'abete"; Spot.DOOR -> "dietro la porta"; Spot.BOX -> "nella scatola"; Spot.BONNET -> "sotto il berretto"; Spot.NEST -> "nel nido"
        Spot.TRUNK -> "nel baule"; Spot.CUSHION -> "sotto il cuscino"; Spot.BOOK -> "sotto il libro"; Spot.WINDOW -> "alla finestra"
        Spot.STONE -> "sotto la pietra"; Spot.WELL -> "nel pozzo"; Spot.HOLE -> "nella buca"
        Spot.BOAT -> "nella barca"; Spot.JETTY -> "sotto il pontile"; Spot.NET -> "sotto la rete"; Spot.LILY -> "sotto la foglia"; Spot.REEDS -> "dietro le canne"; null -> "fuori" }
    override fun hint(level: Int, at: Spot, away: Spot?) = when { level == 1 -> place(at); level == 2 || away == null -> "Guarda ${place(at)}."; level == 3 -> "Non è ${place(away)}. Guarda ${place(at)}."
        (at.ordinal + away.ordinal) % 2 == 0 -> "Guarda ${place(at)}, non ${place(away)}."; else -> "Non c'è niente ${place(away)}. Cerca ${place(at)}." }
    private fun tint(t: Tint, f: Boolean) = when (t) { Tint.RED -> if (f) "rossa" else "rosso"; Tint.BLUE -> "blu"; Tint.GREEN -> "verde"; Tint.YELLOW -> if (f) "gialla" else "giallo" }
    private fun thing(c: Clue): String = when (c) {
        is Clue.HasHead -> when (c.h) { Head.CROWN -> "una corona"; Head.FLOWER -> "un fiore"; Head.GLASSES -> "gli occhiali"; else -> "un cappello " + tint(c.h.tint!!, false) }
        is Clue.HasNeck -> "una sciarpa " + tint(c.n.tint!!, true)
        is Clue.HasHand -> when (c.h) { Hand.MUSHROOM -> "un fungo"; Hand.LEAF -> "una foglia"; else -> "un bastone" }
        Clue.AnyHat -> "un cappello"; Clue.AnyScarf -> "una sciarpa"; Clue.NoHat -> "niente cappello"; Clue.NoScarf -> "niente sciarpa"; Clue.NoGlasses -> "niente occhiali"
        is Clue.But -> if (c.on == Part.HEAD) "un cappello, ma non è " + tint(c.t, false) else "una sciarpa, ma non è " + tint(c.t, true)
        is Clue.Two -> thing(c.a) + " e " + thing(c.b) }
    override fun clue(level: Int, c: Clue): String = if (level == 1) thing(c) else when (c) {
        Clue.NoHat -> "Non ha il cappello."; Clue.NoScarf -> "Non ha la sciarpa."; Clue.NoGlasses -> "Non ha gli occhiali."
        is Clue.HasHand -> "Tiene ${thing(c)}."
        is Clue.HasNeck -> "Porta ${thing(c)}."
        else -> "Ha ${thing(c)}." }
    override fun keys(c: Clue): List<String> = when (c) { is Clue.Two -> keys(c.a) + keys(c.b); Clue.NoHat, Clue.NoScarf, Clue.NoGlasses -> listOf("non", "niente", thing(c).substringAfterLast(' ')); is Clue.But -> listOf(if (c.on == Part.HEAD) "cappello" else "sciarpa", "non", thing(c).substringAfterLast(' ')); else -> thing(c).split(" ").drop(1) }
    override fun who(level: Int, f: Folk) = if (level == 1) folk(f) else "Dov'è ${folk(f)}?"
    override fun joke(j: Joke) = when (j) { Joke.FROG -> "Una rana!"; Joke.SOCK -> "Un calzino!"; Joke.SNAIL -> "Una lumaca!"; Joke.FLOUR -> "Della farina!"; Joke.SPOON -> "Un cucchiaio!"; Joke.MOUSE -> "Un topolino!"; Joke.BUTTERFLY -> "Una farfalla!"; Joke.FISH -> "Un pesce!"; Joke.DUCK -> "Una papera!"; Joke.SNOW -> "Della neve!" }
    private fun here(at: Spot?) = if (at == null) "qui" else place(at)
    override fun task(level: Int, a: Affair, at: Spot?) = when (a) {
        Affair.CAKE -> if (level == 1) "La torta è ${place(at)}." else "Ho nascosto la torta ${place(at)}."
        Affair.CARROTS -> "I flauti sono ${here(at)}."; Affair.SCARF -> if (level == 1) "La sciarpa è nel nido." else "La sciarpa è nel loro nido."; Affair.TEDDY -> "Si asciuga alla finestra."
        Affair.BELL -> if (at == null) "La mia spazzola è qui." else "La mia spazzola è caduta ${place(at)}."; Affair.LANTERNS -> "Le lanterne sono ${here(at)}."; Affair.SNOWMAN -> "I fiori sono ${here(at)}."; Affair.GHOST -> "Le mie pantofole sono ${here(at)}."
        Affair.LETTER -> "La mia matita è ${here(at)}."; Affair.LIBRARY -> "Il mio libro è ${here(at)}."; Affair.SOCKS -> "Le marionette sono ${here(at)}."; Affair.PARTY -> "Il tuo regalo è ${here(at)}." }
    override fun letter(level: Int, a: Affair, at: Spot?): List<String> { val t = task(level, a, at); val short = level == 1; return when (a) {
        Affair.CAKE -> listOf("Scusa!", t, if (short) "Volevo le candeline." else "Volevo mettere le candeline.")
        Affair.CARROTS -> if (short) listOf("Scusa!", "Faccio dei flauti.", t) else listOf("Scusa! Io non mangio le carote.", "Le uso per fare dei flauti.", t)
        Affair.SCARF -> if (short) listOf("Scusa!", "Gli uccellini avevano freddo.", t) else listOf("Scusa!", "Gli uccellini avevano tanto freddo.", t)
        Affair.TEDDY -> if (short) listOf("Scusa!", "L'orsetto ha fatto il bagno.", t) else listOf("Scusa! L'orsetto sapeva di zuppa.", "Gli ho fatto il bagno.", t)
        Affair.BELL -> if (short) listOf("Scusa!", "Mi prude la schiena.", t) else listOf("Scusa! Mi prude la schiena.", "Mi gratto con la corda.", t)
        Affair.LANTERNS -> if (short) listOf("Scusa!", "Leggo di sera.", t) else listOf("Scusa! Il mio libro è troppo bello.", "Volevo leggere la fine.", t)
        Affair.SNOWMAN -> if (short) listOf("Scusa!", "È un cappotto verde.", t) else listOf("Scusa! Il pupazzo sogna la primavera.", "Gli ho dipinto un cappotto verde.", t)
        Affair.GHOST -> if (short) listOf("Scusa!", "È il mio lenzuolo. Io ballo.", t) else listOf("Scusa! Non è un fantasma, è il mio lenzuolo.", "Imparo a ballare, ma mi vergogno.", t)
        Affair.LETTER -> if (short) listOf("Scusa!", "La lettera è per tutti.", t) else listOf("Scusa! Non ho scritto il mio nome.", "Questa lettera è per tutti voi.", t)
        Affair.LIBRARY -> if (short) listOf("Scusa!", "Leggo a testa in giù.", t) else listOf("Scusa! Leggo a testa in giù.", "Forse la fine è più buffa.", t)
        Affair.SOCKS -> if (short) listOf("Scusa!", "Faccio marionette.", t) else listOf("Scusa! Faccio marionette.", "Questa sera i calzini parlano!", t)
        Affair.PARTY -> if (short) listOf("Scusa!", "La festa è per te.", t) else listOf("Scusa! Era tutto un gioco.", "Tu trovi tutto. Questa festa è per te!", t) } }
    override fun folk(f: Folk) = when (f) { Folk.RABBIT -> "il coniglio"; Folk.OWL -> "il gufo"; Folk.HEDGEHOG -> "il riccio"; Folk.BEAVER -> "il castoro"; Folk.LAMB -> "la pecora"; Folk.BEAR -> "l'orso"; Folk.SQUIRREL -> "lo scoiattolo"; Folk.CAT -> "il gatto"; Folk.OTTER -> "la lontra"; Folk.FOX -> "la volpe" }
}

internal object Spanish : Speech {
    override val words = SpanishWords.LEXICON
    override val nothing = "Yo dormía."; override val you = "¡Eres tú!"
    override fun title(a: Affair) = when (a) {
        Affair.CAKE -> "La tarta perdida"; Affair.CARROTS -> "Las zanahorias mordidas"; Affair.SCARF -> "La bufanda perdida"; Affair.TEDDY -> "¿Dónde está el osito?"
        Affair.BELL -> "La campana de medianoche"; Affair.LANTERNS -> "Los faroles apagados"; Affair.SNOWMAN -> "El muñeco verde"; Affair.GHOST -> "El fantasma del estanque"
        Affair.LETTER -> "La carta sin nombre"; Affair.LIBRARY -> "Los libros al revés"; Affair.SOCKS -> "Los calcetines solos"; Affair.PARTY -> "¡No hay nadie!" }
    override fun mystery(level: Int, a: Affair) = when (a) {
        Affair.CAKE -> "¡La tarta no está!"; Affair.CARROTS -> "¿Quién muerde las zanahorias?"; Affair.SCARF -> "¡La bufanda no está!"; Affair.TEDDY -> "¿Dónde está el osito?"
        Affair.BELL -> "¡La campana suena de noche!"; Affair.LANTERNS -> if (level == 1) "¡Está todo negro!" else "¡Ya no hay luz!"; Affair.SNOWMAN -> if (level == 1) "¡El muñeco es verde!" else "¡El muñeco de nieve es verde!"; Affair.GHOST -> if (level == 1) "¡Un fantasma baila!" else "¡Un fantasma baila en el agua!"
        Affair.LETTER -> "¿Quién escribió esta carta?"; Affair.LIBRARY -> "¡Los libros están al revés!"; Affair.SOCKS -> if (level == 1) "¿Dónde están los calcetines?" else "¡Siempre falta un calcetín!"; Affair.PARTY -> "¿Dónde están todos?" }
    override fun question(a: Affair) = when (a) {
        Affair.CAKE -> "¿Dónde estaba la tarta?"; Affair.CARROTS -> "¿Qué hace con las zanahorias?"; Affair.SCARF -> "¿Quién tenía frío?"; Affair.TEDDY -> "¿Qué hace el osito en la ventana?"
        Affair.BELL -> "¿Por qué suena la campana?"; Affair.LANTERNS -> "¿Qué hacía por la noche?"; Affair.SNOWMAN -> "¿Qué pintó el bromista?"; Affair.GHOST -> "¿Quién baila bajo la sábana?"
        Affair.LETTER -> "¿Para quién es la carta?"; Affair.LIBRARY -> "¿Cómo lee el bromista?"; Affair.SOCKS -> "¿Qué son ahora los calcetines?"; Affair.PARTY -> "¿Para quién es la fiesta?" }
    override fun answers(a: Affair) = when (a) {
        Affair.CAKE -> emptyList(); Affair.CARROTS -> listOf("flautas", "una sopa", "una nariz"); Affair.SCARF -> listOf("los pájaros", "el conejo", "el muñeco"); Affair.TEDDY -> listOf("se seca", "duerme", "juega")
        Affair.BELL -> listOf("le pica la espalda", "tiene hambre", "tiene frío"); Affair.LANTERNS -> listOf("leía", "dormía", "volaba"); Affair.SNOWMAN -> listOf("un abrigo", "un sombrero", "un abeto"); Affair.GHOST -> listOf("el bromista", "un fantasma", "el viento")
        Affair.LETTER -> listOf("para todos", "para el conejo", "para la luna"); Affair.LIBRARY -> listOf("boca abajo", "bajo el agua", "con los ojos cerrados"); Affair.SOCKS -> listOf("marionetas", "gorros", "peces"); Affair.PARTY -> listOf("para ti", "para el bromista", "para la luna") }
    override fun place(at: Spot?) = when (at) {
        Spot.TABLE -> "bajo la mesa"; Spot.RUG -> "bajo la alfombra"; Spot.BASKET -> "en la cesta"; Spot.OVEN -> "en el horno"; Spot.POT -> "en el tarro"; Spot.CUPBOARD -> "en el armario"; Spot.DRAWER -> "en el cajón"; Spot.CURTAIN -> "detrás de la cortina"
        Spot.CLOTH -> "bajo el mantel"; Spot.CRATE -> "en la caja"; Spot.BARREL -> "en el barril"; Spot.BENCH -> "bajo el banco"; Spot.SACK -> "en el saco"; Spot.TREE -> "detrás del árbol"
        Spot.SLED -> "bajo el trineo"; Spot.PAIL -> "en el cubo"; Spot.FIR -> "detrás del abeto"; Spot.DOOR -> "detrás de la puerta"; Spot.BOX -> "en la caja"; Spot.BONNET -> "bajo el gorro"; Spot.NEST -> "en el nido"
        Spot.TRUNK -> "en el baúl"; Spot.CUSHION -> "bajo el cojín"; Spot.BOOK -> "bajo el libro"; Spot.WINDOW -> "en la ventana"
        Spot.STONE -> "bajo la piedra"; Spot.WELL -> "en el pozo"; Spot.HOLE -> "en el hoyo"
        Spot.BOAT -> "en la barca"; Spot.JETTY -> "bajo el muelle"; Spot.NET -> "bajo la red"; Spot.LILY -> "bajo la hoja"; Spot.REEDS -> "detrás de los juncos"; null -> "fuera" }
    override fun hint(level: Int, at: Spot, away: Spot?) = when { level == 1 -> place(at); level == 2 || away == null -> "Mira ${place(at)}."; level == 3 -> "No está ${place(away)}. Mira ${place(at)}."
        (at.ordinal + away.ordinal) % 2 == 0 -> "Mira ${place(at)}, no ${place(away)}."; else -> "No hay nada ${place(away)}. Busca ${place(at)}." }
    private fun tint(t: Tint, f: Boolean) = when (t) { Tint.RED -> if (f) "roja" else "rojo"; Tint.BLUE -> "azul"; Tint.GREEN -> "verde"; Tint.YELLOW -> if (f) "amarilla" else "amarillo" }
    private fun thing(c: Clue): String = when (c) {
        is Clue.HasHead -> when (c.h) { Head.CROWN -> "una corona"; Head.FLOWER -> "una flor"; Head.GLASSES -> "unas gafas"; else -> "un sombrero " + tint(c.h.tint!!, false) }
        is Clue.HasNeck -> "una bufanda " + tint(c.n.tint!!, true)
        is Clue.HasHand -> when (c.h) { Hand.MUSHROOM -> "una seta"; Hand.LEAF -> "una hoja"; else -> "un palo" }
        Clue.AnyHat -> "un sombrero"; Clue.AnyScarf -> "una bufanda"; Clue.NoHat -> "no lleva sombrero"; Clue.NoScarf -> "no lleva bufanda"; Clue.NoGlasses -> "no lleva gafas"
        is Clue.But -> if (c.on == Part.HEAD) "un sombrero, pero no es " + tint(c.t, false) else "una bufanda, pero no es " + tint(c.t, true)
        is Clue.Two -> thing(c.a) + " y " + thing(c.b) }
    override fun clue(level: Int, c: Clue): String = if (level == 1) thing(c) else when (c) {
        Clue.NoHat, Clue.NoScarf, Clue.NoGlasses -> thing(c).replaceFirstChar { it.uppercase() } + "."
        is Clue.HasHand -> "En la mano tiene ${thing(c)}."
        else -> "Lleva ${thing(c)}." }
    override fun keys(c: Clue): List<String> = when (c) { is Clue.Two -> keys(c.a) + keys(c.b); Clue.NoHat, Clue.NoScarf, Clue.NoGlasses -> listOf("no", thing(c).substringAfterLast(' ')); is Clue.But -> listOf(if (c.on == Part.HEAD) "sombrero" else "bufanda", "no", thing(c).substringAfterLast(' ')); else -> thing(c).split(" ").drop(1) }
    override fun who(level: Int, f: Folk) = if (level == 1) folk(f) else "¿Dónde está ${folk(f)}?"
    override fun joke(j: Joke) = when (j) { Joke.FROG -> "¡Una rana!"; Joke.SOCK -> "¡Un calcetín!"; Joke.SNAIL -> "¡Un caracol!"; Joke.FLOUR -> "¡Es harina!"; Joke.SPOON -> "¡Una cuchara!"; Joke.MOUSE -> "¡Un ratón!"; Joke.BUTTERFLY -> "¡Una mariposa!"; Joke.FISH -> "¡Un pez!"; Joke.DUCK -> "¡Un pato!"; Joke.SNOW -> "¡Es nieve!" }
    private fun here(at: Spot?) = if (at == null) "aquí" else place(at)
    override fun task(level: Int, a: Affair, at: Spot?) = when (a) {
        Affair.CAKE -> if (level == 1) "La tarta está ${place(at)}." else "Escondí la tarta ${place(at)}."
        Affair.CARROTS -> "Las flautas están ${here(at)}."; Affair.SCARF -> if (level == 1) "La bufanda está en el nido." else "La bufanda está en su nido."; Affair.TEDDY -> "Se seca en la ventana."
        Affair.BELL -> if (at == null) "Mi cepillo está aquí." else "Mi cepillo se cayó ${place(at)}."; Affair.LANTERNS -> "Los faroles están ${here(at)}."; Affair.SNOWMAN -> "Las flores están ${here(at)}."; Affair.GHOST -> "Mis zapatillas están ${here(at)}."
        Affair.LETTER -> "Mi lápiz está ${here(at)}."; Affair.LIBRARY -> "Mi libro está ${here(at)}."; Affair.SOCKS -> "Las marionetas están ${here(at)}."; Affair.PARTY -> "Tu regalo está ${here(at)}." }
    override fun letter(level: Int, a: Affair, at: Spot?): List<String> { val t = task(level, a, at); val short = level == 1; return when (a) {
        Affair.CAKE -> listOf("¡Perdón!", t, if (short) "Quería velas." else "Quería poner las velas.")
        Affair.CARROTS -> if (short) listOf("¡Perdón!", "Hago flautas.", t) else listOf("¡Perdón! Yo no como zanahorias.", "Hago flautas con ellas.", t)
        Affair.SCARF -> if (short) listOf("¡Perdón!", "Los pájaros tenían frío.", t) else listOf("¡Perdón!", "Los pájaros tenían mucho frío.", t)
        Affair.TEDDY -> if (short) listOf("¡Perdón!", "El osito se dio un baño.", t) else listOf("¡Perdón! El osito olía a sopa.", "Le di un baño.", t)
        Affair.BELL -> if (short) listOf("¡Perdón!", "Me pica la espalda.", t) else listOf("¡Perdón! Me pica la espalda.", "Me rasco con la cuerda.", t)
        Affair.LANTERNS -> if (short) listOf("¡Perdón!", "Leo por la noche.", t) else listOf("¡Perdón! Mi libro es muy bonito.", "Quería leer el final.", t)
        Affair.SNOWMAN -> if (short) listOf("¡Perdón!", "Es un abrigo verde.", t) else listOf("¡Perdón! El muñeco sueña con la primavera.", "Le pinté un abrigo verde.", t)
        Affair.GHOST -> if (short) listOf("¡Perdón!", "Es mi sábana. Yo bailo.", t) else listOf("¡Perdón! No es un fantasma, es mi sábana.", "Aprendo a bailar y me da vergüenza.", t)
        Affair.LETTER -> if (short) listOf("¡Perdón!", "La carta es para todos.", t) else listOf("¡Perdón! Olvidé escribir mi nombre.", "Esta carta es para todos.", t)
        Affair.LIBRARY -> if (short) listOf("¡Perdón!", "Leo boca abajo.", t) else listOf("¡Perdón! Leo boca abajo.", "Así el final es más divertido.", t)
        Affair.SOCKS -> if (short) listOf("¡Perdón!", "Hago marionetas.", t) else listOf("¡Perdón! Hago marionetas.", "¡Esta noche van a hablar!", t)
        Affair.PARTY -> if (short) listOf("¡Perdón!", "La fiesta es para ti.", t) else listOf("¡Perdón! Era todo un juego.", "Tú encuentras todo. ¡Esta fiesta es para ti!", t) } }
    override fun folk(f: Folk) = when (f) { Folk.RABBIT -> "el conejo"; Folk.OWL -> "el búho"; Folk.HEDGEHOG -> "el erizo"; Folk.BEAVER -> "el castor"; Folk.LAMB -> "la oveja"; Folk.BEAR -> "el oso"; Folk.SQUIRREL -> "la ardilla"; Folk.CAT -> "el gato"; Folk.OTTER -> "la nutria"; Folk.FOX -> "el zorro" }
}

internal object Russian : Speech {
    override val words = RussianWords.LEXICON
    override val nothing = "Я ещё сплю."; override val you = "Это ты!"
    override fun title(a: Affair) = when (a) {
        Affair.CAKE -> "Торт пропал"; Affair.CARROTS -> "Кто грызёт морковку?"; Affair.SCARF -> "Потерянный шарф"; Affair.TEDDY -> "Где мишка?"
        Affair.BELL -> "Колокол в полночь"; Affair.LANTERNS -> "Тёмные фонари"; Affair.SNOWMAN -> "Зелёный снеговик"; Affair.GHOST -> "Призрак на пруду"
        Affair.LETTER -> "Письмо без имени"; Affair.LIBRARY -> "Книги вверх ногами"; Affair.SOCKS -> "Носки без пары"; Affair.PARTY -> "Никого нет!" }
    override fun mystery(level: Int, a: Affair) = when (a) {
        Affair.CAKE -> "Торт пропал!"; Affair.CARROTS -> "Кто грызёт морковку?"; Affair.SCARF -> "Шарф пропал!"; Affair.TEDDY -> "Где мишка?"
        Affair.BELL -> "Колокол звонит ночью!"; Affair.LANTERNS -> if (level == 1) "Как темно!" else "Света больше нет!"; Affair.SNOWMAN -> if (level == 1) "Он зелёный!" else "Снеговик стал зелёным!"; Affair.GHOST -> if (level == 1) "Там призрак!" else "Призрак танцует на воде!"
        Affair.LETTER -> "Кто написал это письмо?"; Affair.LIBRARY -> "Книги стоят вверх ногами!"; Affair.SOCKS -> if (level == 1) "Где носки?" else "Все носки без пары!"; Affair.PARTY -> "Все пропали!" }
    override fun question(a: Affair) = when (a) {
        Affair.CAKE -> "Где был торт?"; Affair.CARROTS -> "Что шутник делает из морковки?"; Affair.SCARF -> "Кому было холодно?"; Affair.TEDDY -> "Что мишка делает у окна?"
        Affair.BELL -> "Почему звонит колокол?"; Affair.LANTERNS -> "Что шутник делал вечером?"; Affair.SNOWMAN -> "Что шутник нарисовал?"; Affair.GHOST -> "Кто танцует под простынёй?"
        Affair.LETTER -> "Для кого письмо?"; Affair.LIBRARY -> "Как шутник читает?"; Affair.SOCKS -> "Чем стали носки?"; Affair.PARTY -> "Для кого праздник?" }
    override fun answers(a: Affair) = when (a) {
        Affair.CAKE -> emptyList(); Affair.CARROTS -> listOf("дудочки", "суп", "нос"); Affair.SCARF -> listOf("птичкам", "зайцу", "снеговику"); Affair.TEDDY -> listOf("сохнет", "спит", "играет")
        Affair.BELL -> listOf("чешется спина", "хочется есть", "мёрзнут лапы"); Affair.LANTERNS -> listOf("читал", "спал", "летал"); Affair.SNOWMAN -> listOf("пальто", "шляпу", "ёлку"); Affair.GHOST -> listOf("шутник", "призрак", "ветер")
        Affair.LETTER -> listOf("для всех", "для зайца", "для луны"); Affair.LIBRARY -> listOf("вверх ногами", "под водой", "закрыв глаза"); Affair.SOCKS -> listOf("куклами", "шапками", "рыбками"); Affair.PARTY -> listOf("для тебя", "для шутника", "для луны") }
    override fun place(at: Spot?) = when (at) {
        Spot.TABLE -> "под столом"; Spot.RUG -> "под ковром"; Spot.BASKET -> "в корзине"; Spot.OVEN -> "в печке"; Spot.POT -> "в горшке"; Spot.CUPBOARD -> "в шкафу"; Spot.DRAWER -> "в ящике"; Spot.CURTAIN -> "за шторой"
        Spot.CLOTH -> "под скатертью"; Spot.CRATE -> "в ящике"; Spot.BARREL -> "в бочке"; Spot.BENCH -> "под лавкой"; Spot.SACK -> "в мешке"; Spot.TREE -> "за деревом"
        Spot.SLED -> "под санками"; Spot.PAIL -> "в ведре"; Spot.FIR -> "за ёлкой"; Spot.DOOR -> "за дверью"; Spot.BOX -> "в коробке"; Spot.BONNET -> "под шапкой"; Spot.NEST -> "в гнезде"
        Spot.TRUNK -> "в сундуке"; Spot.CUSHION -> "под подушкой"; Spot.BOOK -> "под книгой"; Spot.WINDOW -> "у окна"
        Spot.STONE -> "под камнем"; Spot.WELL -> "в колодце"; Spot.HOLE -> "в ямке"
        Spot.BOAT -> "в лодке"; Spot.JETTY -> "под мостиком"; Spot.NET -> "под сеткой"; Spot.LILY -> "под листом"; Spot.REEDS -> "за камышом"; null -> "во дворе" }
    override fun hint(level: Int, at: Spot, away: Spot?) = when { level == 1 -> place(at); level == 2 || away == null -> "Посмотри ${place(at)}."; level == 3 -> "Не ${place(away)}. Посмотри ${place(at)}."
        (at.ordinal + away.ordinal) % 2 == 0 -> "Посмотри ${place(at)}, а не ${place(away)}."; else -> "${place(away).replaceFirstChar { it.uppercase() }} ничего нет. Поищи ${place(at)}." }
    private fun tint(t: Tint, f: Boolean) = when (t) { Tint.RED -> if (f) "красная" else "красный"; Tint.BLUE -> if (f) "синяя" else "синий"; Tint.GREEN -> if (f) "зелёная" else "зелёный"; Tint.YELLOW -> if (f) "жёлтая" else "жёлтый" }
    private fun thing(c: Clue): String = when (c) {
        is Clue.HasHead -> when (c.h) { Head.CROWN -> "корона"; Head.FLOWER -> "цветок"; Head.GLASSES -> "очки"; else -> tint(c.h.tint!!, true) + " шляпа" }
        is Clue.HasNeck -> tint(c.n.tint!!, false) + " шарф"
        is Clue.HasHand -> when (c.h) { Hand.MUSHROOM -> "гриб"; Hand.LEAF -> "лист"; else -> "палка" }
        Clue.AnyHat -> "шляпа"; Clue.AnyScarf -> "шарф"; Clue.NoHat -> "шляпы нет"; Clue.NoScarf -> "шарфа нет"; Clue.NoGlasses -> "очков нет"
        is Clue.But -> if (c.on == Part.HEAD) "шляпа, но не " + tint(c.t, true) else "шарф, но не " + tint(c.t, false)
        is Clue.Two -> thing(c.a) + ", а " + thing(c.b) }
    override fun clue(level: Int, c: Clue): String = if (level == 1) thing(c) else when (c) {
        Clue.NoHat -> "У шутника нет шляпы."; Clue.NoScarf -> "У шутника нет шарфа."; Clue.NoGlasses -> "У шутника нет очков."
        is Clue.HasHand -> "У шутника в лапе ${thing(c)}."
        else -> "У шутника ${thing(c)}." }
    override fun keys(c: Clue): List<String> = when (c) { is Clue.Two -> keys(c.a) + keys(c.b); is Clue.But -> listOf(if (c.on == Part.HEAD) "шляпа" else "шарф", "не", thing(c).substringAfterLast(' ')); else -> thing(c).split(" ") }
    override fun who(level: Int, f: Folk) = if (level == 1) folk(f) else "Где ${folk(f)}?"
    override fun joke(j: Joke) = when (j) { Joke.FROG -> "Лягушка!"; Joke.SOCK -> "Носок!"; Joke.SNAIL -> "Улитка!"; Joke.FLOUR -> "Тут мука!"; Joke.SPOON -> "Ложка!"; Joke.MOUSE -> "Мышка!"; Joke.BUTTERFLY -> "Бабочка!"; Joke.FISH -> "Рыбка!"; Joke.DUCK -> "Уточка!"; Joke.SNOW -> "Тут снег!" }
    private fun here(at: Spot?) = if (at == null) "здесь" else place(at)
    override fun task(level: Int, a: Affair, at: Spot?) = when (a) {
        Affair.CAKE -> if (level == 1) "Торт ${place(at)}." else "Торт спрятан ${place(at)}."
        Affair.CARROTS -> "Дудочки ${here(at)}."; Affair.SCARF -> if (level == 1) "Шарф в гнезде." else "Шарф теперь в гнезде."; Affair.TEDDY -> "Мишка сохнет у окна."
        Affair.BELL -> "Моя щётка ${here(at)}."; Affair.LANTERNS -> "Фонари ${here(at)}."; Affair.SNOWMAN -> "Цветы ${here(at)}."; Affair.GHOST -> "Мои тапочки ${here(at)}."
        Affair.LETTER -> "Мой карандаш ${here(at)}."; Affair.LIBRARY -> "Моя книга ${here(at)}."; Affair.SOCKS -> "Куклы ${here(at)}."; Affair.PARTY -> "Твой подарок ${here(at)}." }
    override fun letter(level: Int, a: Affair, at: Spot?): List<String> { val t = task(level, a, at); val short = level == 1; return when (a) {
        Affair.CAKE -> listOf("Прости!", t, if (short) "Мне нужны свечи." else "Мне нужны свечи для торта.")
        Affair.CARROTS -> if (short) listOf("Прости!", "Я делаю дудочки.", t) else listOf("Прости! Я не ем морковку.", "Я делаю из неё дудочки.", t)
        Affair.SCARF -> if (short) listOf("Прости!", "Птичкам было холодно.", t) else listOf("Прости!", "Маленьким птичкам было холодно.", t)
        Affair.TEDDY -> if (short) listOf("Прости!", "Мишка мылся в ванне.", t) else listOf("Прости! Мишка пах супом.", "Он мылся в ванне.", t)
        Affair.BELL -> if (short) listOf("Прости!", "У меня чешется спина.", t) else listOf("Прости! У меня чешется спина.", "Я чешу её верёвкой.", t)
        Affair.LANTERNS -> if (short) listOf("Прости!", "Я читаю вечером.", t) else listOf("Прости! У меня очень хорошая книга.", "Я хочу узнать конец.", t)
        Affair.SNOWMAN -> if (short) listOf("Прости!", "Это зелёное пальто.", t) else listOf("Прости! Снеговик мечтает о весне.", "Теперь у него зелёное пальто.", t)
        Affair.GHOST -> if (short) listOf("Прости!", "Это простыня. Я танцую.", t) else listOf("Прости! Это не призрак, это простыня.", "Я учусь танцевать и стесняюсь.", t)
        Affair.LETTER -> if (short) listOf("Прости!", "Письмо для всех.", t) else listOf("Прости! Там нет моего имени.", "Это письмо для всех.", t)
        Affair.LIBRARY -> if (short) listOf("Прости!", "Я читаю вверх ногами.", t) else listOf("Прости! Я читаю вверх ногами.", "Так конец ещё смешнее.", t)
        Affair.SOCKS -> if (short) listOf("Прости!", "Я делаю куклы.", t) else listOf("Прости! Я делаю куклы.", "Вечером носки заговорят!", t)
        Affair.PARTY -> if (short) listOf("Прости!", "Праздник для тебя.", t) else listOf("Прости! Мы все играем в прятки.", "Ты всё находишь. Этот праздник для тебя!", t) } }
    override fun folk(f: Folk) = when (f) { Folk.RABBIT -> "заяц"; Folk.OWL -> "сова"; Folk.HEDGEHOG -> "ёжик"; Folk.BEAVER -> "бобр"; Folk.LAMB -> "барашек"; Folk.BEAR -> "медведь"; Folk.SQUIRREL -> "белка"; Folk.CAT -> "кот"; Folk.OTTER -> "выдра"; Folk.FOX -> "лиса" }
}
