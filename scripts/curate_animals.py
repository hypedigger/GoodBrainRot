# -*- coding: utf-8 -*-
"""Noms d'animaux relus à la main (en|fr|it|es|ru) + ordre du plus classique au plus exotique.
Remplace les noms importés de Wikidata (latin, homonymes, traductions manquantes)."""
import json, io, sys

NAMES = """
goose|goose|oie|oca|ganso|гусь
turkey_bird|turkey|dindon|tacchino|pavo|индюк
rat|rat|rat|ratto|rata|крыса
hamster|hamster|hamster|criceto|hámster|хомяк
guinea_pig|guinea pig|cochon d'Inde|porcellino d'India|cobaya|морская свинка
ferret|ferret|furet|furetto|hurón|хорёк
leopard|leopard|léopard|leopardo|leopardo|леопард
cheetah|cheetah|guépard|ghepardo|guepardo|гепард
jaguar|jaguar|jaguar|giaguaro|jaguar|ягуар
cougar|cougar|puma|puma|puma|пума
panther|black panther|panthère noire|pantera nera|pantera negra|чёрная пантера
giraffe|giraffe|girafe|giraffa|jirafa|жираф
zebra|zebra|zèbre|zebra|cebra|зебра
hippopotamus|hippopotamus|hippopotame|ippopotamo|hipopótamo|бегемот
rhinoceros|rhinoceros|rhinocéros|rinoceronte|rinoceronte|носорог
gorilla|gorilla|gorille|gorilla|gorila|горилла
chimpanzee|chimpanzee|chimpanzé|scimpanzé|chimpancé|шимпанзе
orangutan|orangutan|orang-outan|orango|orangután|орангутан
baboon|baboon|babouin|babbuino|babuino|павиан
lemur|lemur|lémurien|lemure|lémur|лемур
sloth|sloth|paresseux|bradipo|perezoso|ленивец
koala|koala|koala|koala|koala|коала
kangaroo|kangaroo|kangourou|canguro|canguro|кенгуру
wombat|wombat|wombat|vombato|wombat|вомбат
panda|panda|panda|panda|panda|панда
polar_bear|polar bear|ours polaire|orso polare|oso polar|белый медведь
fox|fox|renard|volpe|zorro|лиса
coyote|coyote|coyote|coyote|coyote|койот
raccoon|raccoon|raton laveur|procione|mapache|енот
badger|badger|blaireau|tasso|tejón|барсук
otter|otter|loutre|lontra|nutria|выдра
beaver|beaver|castor|castoro|castor|бобр
squirrel|squirrel|écureuil|scoiattolo|ardilla|белка
chipmunk|chipmunk|tamia|tamia|ardilla listada|бурундук
hedgehog|hedgehog|hérisson|riccio|erizo|ёж
mole_animal|mole|taupe|talpa|topo|крот
bat|bat|chauve-souris|pipistrello|murciélago|летучая мышь
deer|deer|cerf|cervo|ciervo|олень
moose|moose|élan|alce|alce|лось
elk|elk|wapiti|wapiti|uapití|вапити
reindeer|reindeer|renne|renna|reno|северный олень
antelope|antelope|antilope|antilope|antílope|антилопа
gazelle|gazelle|gazelle|gazzella|gacela|газель
bison|bison|bison|bisonte|bisonte|бизон
buffalo|buffalo|buffle|bufalo|búfalo|буйвол
yak|yak|yack|yak|yak|як
camel|camel|dromadaire|dromedario|dromedario|верблюд
llama|llama|lama|lama|llama|лама
alpaca|alpaca|alpaga|alpaca|alpaca|альпака
donkey|donkey|âne|asino|burro|осёл
mule|mule|mulet|mulo|mula|мул
boar|wild boar|sanglier|cinghiale|jabalí|кабан
hyena|hyena|hyène|iena|hiena|гиена
meerkat|meerkat|suricate|suricato|suricata|сурикат
mongoose|mongoose|mangouste|mangusta|mangosta|мангуст
armadillo|armadillo|tatou|armadillo|armadillo|броненосец
anteater|anteater|fourmilier|formichiere|oso hormiguero|муравьед
porcupine|porcupine|porc-épic|porcospino|puercoespín|дикобраз
skunk|skunk|mouffette|moffetta|mofeta|скунс
opossum|opossum|opossum|opossum|zarigüeya|опоссум
platypus|platypus|ornithorynque|ornitorinco|ornitorrinco|утконос
echidna|echidna|échidné|echidna|equidna|ехидна
whale|whale|baleine|balena|ballena|кит
orca|orca|orque|orca|orca|косатка
shark|shark|requin|squalo|tiburón|акула
seal|seal|phoque|foca|foca|тюлень
sea_lion|sea lion|otarie|leone marino|león marino|морской лев
walrus|walrus|morse|tricheco|morsa|морж
manatee|manatee|lamantin|lamantino|manatí|ламантин
octopus|octopus|pieuvre|polpo|pulpo|осьминог
squid|squid|calmar|calamaro|calamar|кальмар
jellyfish|jellyfish|méduse|medusa|medusa|медуза
crab|crab|crabe|granchio|cangrejo|краб
lobster|lobster|homard|astice|bogavante|омар
shrimp|shrimp|crevette|gamberetto|gamba|креветка
starfish|starfish|étoile de mer|stella marina|estrella de mar|морская звезда
seahorse|seahorse|hippocampe|cavalluccio marino|caballito de mar|морской конёк
clownfish|clownfish|poisson-clown|pesce pagliaccio|pez payaso|рыба-клоун
goldfish|goldfish|poisson rouge|pesce rosso|pez dorado|золотая рыбка
salmon|salmon|saumon|salmone|salmón|лосось
tuna|tuna|thon|tonno|atún|тунец
pufferfish|pufferfish|poisson-globe|pesce palla|pez globo|рыба-шар
eel|eel|anguille|anguilla|anguila|угорь
stingray|stingray|raie|razza|raya|скат
eagle|eagle|aigle|aquila|águila|орёл
hawk|hawk|épervier|sparviero|gavilán|ястреб
falcon|falcon|faucon|falco|halcón|сокол
vulture|vulture|vautour|avvoltoio|buitre|гриф
parrot|parrot|perroquet|pappagallo|loro|попугай
macaw|macaw|ara|ara|guacamayo|ара
cockatoo|cockatoo|cacatoès|cacatua|cacatúa|какаду
penguin|penguin|manchot|pinguino|pingüino|пингвин
flamingo|flamingo|flamant rose|fenicottero|flamenco|фламинго
peacock|peacock|paon|pavone|pavo real|павлин
swan|swan|cygne|cigno|cisne|лебедь
pelican|pelican|pélican|pellicano|pelícano|пеликан
seagull|seagull|mouette|gabbiano|gaviota|чайка
stork|stork|cigogne|cicogna|cigüeña|аист
crane_bird|crane|grue|gru|grulla|журавль
heron|heron|héron|airone|garza|цапля
woodpecker|woodpecker|pic|picchio|pájaro carpintero|дятел
robin|robin|rouge-gorge|pettirosso|petirrojo|малиновка
sparrow|sparrow|moineau|passero|gorrión|воробей
pigeon|pigeon|pigeon|piccione|paloma|голубь
crow|crow|corneille|cornacchia|corneja|ворона
raven|raven|corbeau|corvo|cuervo|ворон
magpie|magpie|pie|gazza|urraca|сорока
hummingbird|hummingbird|colibri|colibrì|colibrí|колибри
kingfisher|kingfisher|martin-pêcheur|martin pescatore|martín pescador|зимородок
toucan|toucan|toucan|tucano|tucán|тукан
ostrich|ostrich|autruche|struzzo|avestruz|страус
emu|emu|émeu|emù|emú|эму
kiwi_bird|kiwi|kiwi|kiwi|kiwi|киви
toad|toad|crapaud|rospo|sapo|жаба
salamander|salamander|salamandre|salamandra|salamandra|саламандра
newt|newt|triton|tritone|tritón|тритон
turtle|turtle|tortue|tartaruga|tortuga|черепаха
tortoise|giant tortoise|tortue géante|tartaruga gigante|tortuga gigante|гигантская черепаха
crocodile|crocodile|crocodile|coccodrillo|cocodrilo|крокодил
lizard|lizard|lézard|lucertola|lagarto|ящерица
iguana|iguana|iguane|iguana|iguana|игуана
chameleon|chameleon|caméléon|camaleonte|camaleón|хамелеон
gecko|gecko|gecko|geco|geco|геккон
komodo_dragon|Komodo dragon|dragon de Komodo|drago di Komodo|dragón de Komodo|комодский варан
cobra|cobra|cobra|cobra|cobra|кобра
python_genus|python|python|pitone|pitón|питон
rattlesnake|rattlesnake|serpent à sonnette|serpente a sonagli|serpiente de cascabel|гремучая змея
boa_genus|boa|boa|boa|boa|удав
anaconda|anaconda|anaconda|anaconda|anaconda|анаконда
wasp|wasp|guêpe|vespa|avispa|оса
hornet|hornet|frelon|calabrone|avispón|шершень
ant|ant|fourmi|formica|hormiga|муравей
butterfly|butterfly|papillon|farfalla|mariposa|бабочка
moth|moth|papillon de nuit|falena|polilla|мотылёк
dragonfly|dragonfly|libellule|libellula|libélula|стрекоза
ladybird|ladybug|coccinelle|coccinella|mariquita|божья коровка
grasshopper|grasshopper|sauterelle|cavalletta|saltamontes|кузнечик
cricket_insect|cricket|grillon|grillo|grillo|сверчок
beetle|beetle|scarabée|scarabeo|escarabajo|жук
caterpillar|caterpillar|chenille|bruco|oruga|гусеница
spider|spider|araignée|ragno|araña|паук
tarantula|tarantula|mygale|tarantola|tarántula|тарантул
scorpion|scorpion|scorpion|scorpione|escorpión|скорпион
snail|snail|escargot|chiocciola|caracol|улитка
slug|slug|limace|lumaca|babosa|слизень
worm|earthworm|ver de terre|lombrico|lombriz|дождевой червь
centipede|centipede|mille-pattes|centopiedi|ciempiés|сороконожка
mosquito|mosquito|moustique|zanzara|mosquito|комар
fly|fly|mouche|mosca|mosca|муха
firefly|firefly|luciole|lucciola|luciérnaga|светлячок
hare|hare|lièvre|lepre|liebre|заяц
weasel|weasel|belette|donnola|comadreja|ласка
stoat|stoat|hermine|ermellino|armiño|горностай
wildebeest|wildebeest|gnou|gnu|ñu|гну
warthog|warthog|phacochère|facocero|facóquero|бородавочник
tapir|tapir|tapir|tapiro|tapir|тапир
okapi|okapi|okapi|okapi|okapi|окапи
lemming|lemming|lemming|lemming|lemming|лемминг
puffin|puffin|macareux|pulcinella di mare|frailecillo|тупик
albatross|albatross|albatros|albatro|albatros|альбатрос
cassowary|cassowary|casoar|casuario|casuario|казуар
goldcrest|goldcrest|roitelet|regolo|reyezuelo|королёк
nightingale|nightingale|rossignol|usignolo|ruiseñor|соловей
narwhal|narwhal|narval|narvalo|narval|нарвал
beluga_whale|beluga|béluga|beluga|beluga|белуха
manta_ray|manta ray|raie manta|manta|mantarraya|манта
catfish|catfish|poisson-chat|pesce gatto|pez gato|сом
carp|carp|carpe|carpa|carpa|карп
axolotl|axolotl|axolotl|axolotl|ajolote|аксолотль
tree_frog|tree frog|rainette|raganella|rana arborícola|квакша
bullfrog|bullfrog|grenouille-taureau|rana toro|rana toro|лягушка-бык
gila_monster|Gila monster|monstre de Gila|mostro di Gila|monstruo de Gila|ядозуб
praying_mantis|praying mantis|mante religieuse|mantide religiosa|mantis religiosa|богомол
cockroach|cockroach|cafard|scarafaggio|cucaracha|таракан
termite|termite|termite|termite|termita|термит
earwig|earwig|perce-oreille|forbicina|tijereta|уховёртка
aphid|aphid|puceron|afide|pulgón|тля
tick|tick|tique|zecca|garrapata|клещ
flea|flea|puce|pulce|pulga|блоха
capybara|capybara|capybara|capibara|capibara|капибара
chinchilla|chinchilla|chinchilla|cincillà|chinchilla|шиншилла
gerbil|gerbil|gerbille|gerbillo|jerbo|песчанка
vole|vole|campagnol|arvicola|topillo|полёвка
shrew|shrew|musaraigne|toporagno|musaraña|землеройка
pangolin|pangolin|pangolin|pangolino|pangolín|панголин
aardvark|aardvark|oryctérope|oritteropo|cerdo hormiguero|трубкозуб
bushbaby|bushbaby|galago|galagone|gálago|галаго
tarsier|tarsier|tarsier|tarsio|tarsero|долгопят
marmoset|marmoset|ouistiti|uistitì|tití|игрунка
gibbon|gibbon|gibbon|gibbone|gibón|гиббон
mandrill|mandrill|mandrill|mandrillo|mandril|мандрил
wallaby|wallaby|wallaby|wallaby|ualabí|валлаби
tasmanian_devil|Tasmanian devil|diable de Tasmanie|diavolo della Tasmania|demonio de Tasmania|тасманийский дьявол
dingo|dingo|dingo|dingo|dingo|динго
jackal|jackal|chacal|sciacallo|chacal|шакал
ibex|ibex|bouquetin|stambecco|íbice|горный козёл
chamois|chamois|chamois|camoscio|rebeco|серна
pronghorn|pronghorn|antilope d'Amérique|antilocapra|berrendo|вилорог
snow_leopard|snow leopard|léopard des neiges|leopardo delle nevi|leopardo de las nieves|снежный барс
clouded_leopard|clouded leopard|panthère nébuleuse|leopardo nebuloso|pantera nebulosa|дымчатый леопард
serval|serval|serval|serval|serval|сервал
caracal|caracal|caracal|caracal|caracal|каракал
ocelot|ocelot|ocelot|ocelot|ocelote|оцелот
bobcat|bobcat|lynx roux|lince rossa|lince rojo|рыжая рысь
lynx|lynx|lynx|lince|lince|рысь
"""

# Doublons (même photo qu'une autre entrée) ou image inutilisable -> retirés du contenu.
REMOVED = {
    "cattle": "même photo que cow",
    "chicken": "même photo que hen",
    "brown_bear": "même photo que bear",
    "caribou": "même animal et même photo que reindeer",
    "wild_boar": "même photo que boar",
    "seal_animal": "même photo que seal",
    "cardinal_bird": "même photo que bird (et ce n'est pas un cardinal)",
    "monitor_lizard": "l'image est une carte de répartition, pas l'animal",
    "alligator": "gravure ancienne illisible",
}

# Du plus classique (ce qu'un tout-petit connaît) au plus exotique.
ORDER = """
cat dog cow horse pig sheep hen rooster duck rabbit mouse bird goat donkey lion elephant giraffe monkey bear
tiger zebra frog snake wolf fox bee butterfly turtle owl penguin dolphin whale crocodile snail ladybird spider
shark squirrel hedgehog kangaroo panda goose turkey_bird

hippopotamus rhinoceros gorilla camel polar_bear koala deer parrot swan eagle ant fly crab octopus jellyfish
starfish goldfish seal hamster bat caterpillar mosquito wasp worm peacock flamingo ostrich pigeon crow seagull
rat cheetah leopard chimpanzee raccoon beaver mole_animal hare boar lizard toad dragonfly grasshopper beetle
scorpion llama guinea_pig clownfish seahorse sloth toucan stork

panther jaguar cougar orangutan baboon lemur otter badger skunk moose reindeer bison buffalo antelope gazelle
yak alpaca mule hyena meerkat walrus sea_lion orca lobster shrimp squid salmon tuna eel stingray falcon hawk
vulture pelican heron woodpecker robin sparrow raven magpie hummingbird kingfisher emu kiwi_bird salamander
tortoise iguana chameleon gecko cobra python_genus boa_genus hornet moth cricket_insect slug firefly ferret lynx
snow_leopard porcupine platypus armadillo anteater cockatoo macaw crane_bird tarantula centipede pufferfish
manta_ray komodo_dragon rattlesnake anaconda praying_mantis cockroach narwhal beluga_whale manatee wombat
chipmunk coyote tapir warthog wildebeest weasel puffin albatross nightingale newt tree_frog catfish carp axolotl
capybara chinchilla

elk mongoose opossum echidna stoat okapi lemming cassowary goldcrest bullfrog gila_monster termite earwig aphid
tick flea gerbil vole shrew pangolin aardvark bushbaby tarsier marmoset gibbon mandrill wallaby tasmanian_devil
dingo jackal ibex chamois pronghorn clouded_leopard serval caracal ocelot bobcat
""".split()

LANGS = ["en", "fr", "it", "es", "ru"]
names = {}
for line in NAMES.strip().splitlines():
    p = line.split("|")
    assert len(p) == 6 and all(x.strip() for x in p), line
    assert p[0] not in names, p[0]
    names[p[0]] = dict(zip(LANGS, p[1:]))

path = "app/src/main/assets/content/animals.json"
data = json.load(io.open(path, encoding="utf-8"))
assert len(ORDER) == len(set(ORDER)), [k for k in ORDER if ORDER.count(k) > 1]
out, seen = [], set()
for e in data:
    k = e["key"]
    if k in REMOVED:
        continue
    seen.add(k)
    n = {"key": k}
    if e.get("nameKey"):
        n["nameKey"] = e["nameKey"]
        assert k not in names or k in ("whale",), k
    else:
        assert k in names, "nom manquant: " + k
        n["names"] = names[k]
    if e.get("emoji"): n["emoji"] = e["emoji"]
    if e.get("drawable"): n["drawable"] = e["drawable"]
    out.append(n)
for k in names:
    if k not in seen:
        assert k == "lynx", "clé inconnue: " + k
        out.append({"key": k, "names": names[k]})
        seen.add(k)
assert seen == set(ORDER), (seen - set(ORDER), set(ORDER) - seen)
for n in out:
    n["rank"] = ORDER.index(n["key"]) + 1
out.sort(key=lambda n: n["rank"])
# aucun nom en double dans une même langue (deux tuiles identiques dans un quiz)
for lang in LANGS:
    vals = [n["names"][lang].lower() for n in out if "names" in n]
    dup = sorted({v for v in vals if vals.count(v) > 1})
    print(lang, "doublons:", dup)
with io.open(path, "w", encoding="utf-8", newline="\n") as f:
    f.write("[\n" + ",\n".join("  " + json.dumps(n, ensure_ascii=False) for n in out) + "\n]\n")
print(len(data), "->", len(out))
