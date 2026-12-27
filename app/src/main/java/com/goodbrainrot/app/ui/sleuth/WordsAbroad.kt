package com.goodbrainrot.app.ui.sleuth

// ===========================================================================
// Le vocabulaire des enquêtes hors du français, avec ses syllabes.
// ===========================================================================

/** En anglais, un morceau de mot dit seul ne ressemble pas au mot (« ta », « ble ») : les syllabes se voient, mais la voix dit le mot entier. */
internal object EnglishWords {
    val LEXICON = Lexicon("""
        i was a-sleep it's you the mis-sing cak(e) nib-bled car-rots lost scarf where is ted-dy mid-ni(gh)t bell dark lan-terns green snow-man g(h)ost on pond
        let-ter with no nam(e) up-sid(e) down books lon(e)-ly socks no-bod-y here gon(e) who nib-bles rings at ni(gh)t it so there more li(gh)t a can dance dan-cing wa-ter
        (w)rot(e) this are eve-ry pair sock eve-ry-bod-y what did jok-er mak(e) cold do-ing win-dow why does ring paint dan-ces un-der sheet for how read now par-ty
        flut(e)s soup nos(e) birds rab-bit dry-ing sleep-ing play-ing an itch-y back emp-ty tum-my paws read-ing fly-ing coat hat tree wind moon clos(e)d eyes pup-pets hats fish
        ta-ble rug in bas-ket ov-en pot cup-board draw-er be-hind cur-tain cloth crat(e) bar-rel bench sack sled pail door box cap nest chest cush-ion book
        ston(e) well hol(e) boat dock net leaf reeds out-sid(e) look not noth-ing red blu(e) yel-low crown flow-er glass-es mush-room stick and jok-er's holds has
        frog snail some flour spoon mous(e) but-ter-fly duck snow hid their my brush fell flow-ers slip-pers pen-cil your pres-ent
        sor-ry want-ed can-dles to add don't eat them were lit-tle had bath smell(e)d lik(e) gav(e) rub rop(e) good end dreams of spring paint-ed
        i'm learn-ing shy for-got (w)rit(e) may-be fun-ni-er to-ni(gh)t will talk we all hid-ing find eve-ry-thing
        owl hedge-hog bea-ver sheep bear squir-rel cat ot-ter fox
    """, chant = false)
}

internal object ItalianWords {
    val LEXICON = Lexicon("""
        io dor-mi-vo sei tu la tor-ta spa-ri-ta le ca-ro-te ro-sic-chia-te sciar-pa per-du-ta or-set-to spa-ri-to cam-pa-na di mez-za-not-te lan-ter-ne spen-te
        il pu-paz-zo ver-de fan-ta-sma del-lo sta-gno let-te-ra sen-za no-me i li-bri a te-sta in giù cal-zi-ni so-li non c'è nes-su-no è chi ro-sic-chia
        do-v'è do-v'e-ra suo-na not-te tut-to bu-io più lu-ce ne-ve un bal-la sul-l'ac-qua ac-qua ha scrit-to que-sta so-no do-ve man-ca sem-pre cal-zi-no spa-ri-ti tut-ti
        che co-sa fa con a-ve-va fred-do al-la fi-ne-stra per-ché fa-ce-va se-ra di-pin-to sot-to len-zuo-lo per co-me leg-ge bur-lo-ne o-ra fe-sta
        dei flau-ti u-na zup-pa na-so gli uc-cel-li-ni co-ni-glio si a-sciu-ga dor-me gio-ca schie-na pru-de fa-me leg-ge-va dor-mi-va vo-la-va
        cap-pot-to cap-pel-lo a-be-te ven-to lu-na oc-chi chiu-si ma-rio-net-te ber-ret-ti pe-sci te ta-vo-lo tap-pe-to nel ce-sto for-no va-so nel-la
        cre-den-za cas-set-to die-tro ten-da to-va-glia cas-sa bot-te pan-ca sac-co al-be-ro slit-ta sec-chio por-ta sca-to-la ber-ret-to ni-do ba-u-le
        cu-sci-no li-bro pie-tra poz-zo bu-ca bar-ca pon-ti-le re-te fo-glia can-ne fuo-ri guar-da nien-te cer-ca ros-sa ros-so blu gial-la gial-lo
        co-ro-na fio-re oc-chia-li fun-go ba-sto-ne ma e tie-ne ra-na lu-ma-ca del-la fa-ri-na cuc-chia-io to-po-li-no far-fal-la pe-sce pa-pe-ra
        qui ho na-sco-sto lo-ro mi-a spaz-zo-la ca-du-ta fio-ri mi-e pan-to-fo-le ma-ti-ta mi-o tu-o re-ga-lo scu-sa vo-le-vo can-de-li-ne met-te-re
        fac-cio man-gio u-so fa-re a-ve-va-no tan-to fat-to ba-gno sa-pe-va mi grat-to cor-da leg-go trop-po bel-lo leg-ge-re fi-ne so-gna pri-ma-ve-ra
        bal-lo im-pa-ro bal-la-re ver-go-gno voi for-se buf-fa par-la-no e-ra gio-co tro-vi
        gu-fo ric-cio ca-sto-ro pe-co-ra or-so lo sco-iat-to-lo gat-to lon-tra vol-pe
    """)
}

internal object SpanishWords {
    val LEXICON = Lexicon("""
        yo dor-mí-a e-res tú la tar-ta per-di-da las za-na-ho-rias mor-di-das bu-fan-da el o-si-to per-di-do cam-pa-na de me-dia-no-che los fa-ro-les a-pa-ga-dos
        mu-ñe-co ver-de fan-tas-ma del es-tan-que car-ta sin nom-bre li-bros al re-vés cal-ce-ti-nes so-los no hay na-die es-tá quién muer-de dón-de sue-na no-che
        to-do ne-gro ya luz es nie-ve un bai-la en a-gua es-cri-bió es-ta es-tán siem-pre fal-ta cal-ce-tín to-dos es-ta-ba qué ha-ce con te-ní-a frí-o ven-ta-na
        por ha-cí-a pin-tó bro-mis-ta ba-jo sá-ba-na pa-ra có-mo le-e son a-ho-ra fies-ta flau-tas u-na so-pa na-riz pá-ja-ros co-ne-jo se se-ca duer-me jue-ga
        le pi-ca es-pal-da tie-ne ham-bre le-í-a vo-la-ba a-bri-go som-bre-ro a-be-to vien-to lu-na bo-ca a-ba-jo o-jos ce-rra-dos ma-rio-ne-tas go-rros pe-ces ti
        me-sa al-fom-bra ces-ta hor-no ta-rro ar-ma-rio ca-jón de-trás cor-ti-na man-tel ca-ja ba-rril ban-co sa-co ár-bol tri-ne-o cu-bo puer-ta go-rro ni-do ba-úl
        co-jín li-bro pie-dra po-zo ho-yo bar-ca mue-lle red ho-ja jun-cos fue-ra mi-ra na-da bus-ca ro-ja ro-jo a-zul a-ma-ri-lla a-ma-ri-llo
        co-ro-na flor u-nas ga-fas se-ta pa-lo lle-va pe-ro y ma-no ra-na ca-ra-col ha-ri-na cu-cha-ra ra-tón ma-ri-po-sa pez pa-to a-quí es-con-dí su mi
        ce-pi-llo ca-yó flo-res mis za-pa-ti-llas lá-piz tu re-ga-lo per-dón que-rí-a ve-las po-ner ha-go co-mo e-llas te-ní-an mu-cho dio ba-ño o-lí-a a di
        me ras-co cuer-da le-o muy bo-ni-to le-er fi-nal sue-ña pri-ma-ve-ra pin-té bai-lo a-pren-do bai-lar da ver-güen-za ol-vi-dé es-cri-bir a-sí más di-ver-ti-do
        van ha-blar e-ra jue-go en-cuen-tras bú-ho e-ri-zo cas-tor o-ve-ja o-so ar-di-lla ga-to nu-tria zo-rro
    """)
}

/** En russe, l'école coupe avant la consonne : une syllabe finit par une voyelle quand elle le peut. */
internal object RussianWords {
    val LEXICON = Lexicon("""
        я е-щё сплю э-то ты торт про-пал кто гры-зёт мор-ков-ку шарф миш-ка ко-ло-кол в пол-ночь тём-ные фо-на-ри зе-лё-ный сне-го-вик при-зрак на пру-ду
        пись-мо без и-ме-ни кни-ги вверх но-га-ми нос-ки па-ры ни-ко-го нет где зво-нит но-чью как тем-но све-та боль-ше он стал зе-лё-ным там тан-цу-ет во-де
        на-пи-сал сто-ят все про-па-ли был что шут-ник де-ла-ет из мор-ков-ки ко-му бы-ло хо-лод-но у ок-на по-че-му де-лал ве-че-ром на-ри-со-вал под про-сты-нёй
        для ко-го чи-та-ет чем ста-ли празд-ник ду-доч-ки суп нос птич-кам зай-цу сне-го-ви-ку сох-нет спит иг-ра-ет че-шет-ся спи-на хо-чет-ся есть мёрз-нут ла-пы
        чи-тал спал ле-тал паль-то шля-пу ёл-ку ве-тер всех зай-ца лу-ны во-дой за-крыв гла-за кук-ла-ми шап-ка-ми рыб-ка-ми те-бя шут-ни-ка
        сто-лом ков-ром кор-зи-не печ-ке горш-ке шка-фу я-щи-ке за што-рой ска-тер-тью боч-ке лав-кой меш-ке де-ре-вом сан-ка-ми вед-ре ёл-кой две-рью ко-роб-ке шап-кой
        гнез-де сун-ду-ке по-душ-кой кни-гой кам-нем ко-лод-це ям-ке лод-ке мос-ти-ком сет-кой лис-том ка-мы-шом во дво-ре по-смот-ри не а ни-че-го по-и-щи
        крас-на-я крас-ный си-ня-я си-ний зе-лё-на-я жёл-та-я жёл-тый ко-ро-на цве-ток оч-ки шля-па гриб лист пал-ка шля-пы шар-фа оч-ков но ла-пе
        ля-гуш-ка но-сок у-лит-ка тут му-ка лож-ка мыш-ка ба-боч-ка рыб-ка у-точ-ка снег здесь спря-тан те-перь мо-я щёт-ка цве-ты мо-и та-поч-ки мой ка-ран-даш кни-га кук-лы твой по-да-рок
        про-сти мне нуж-ны све-чи тор-та де-ла-ю ем не-ё ма-лень-ким мыл-ся ван-не пах су-пом ме-ня че-шу е-ё ве-рёв-кой чи-та-ю о-чень хо-ро-ша-я хо-чу уз-нать ко-нец
        зе-лё-но-е меч-та-ет о вес-не не-го про-сты-ня тан-цу-ю у-чусь тан-це-вать и стес-ня-юсь мо-е-го так смеш-не-е за-го-во-рят мы иг-ра-ем прят-ки всё на-хо-дишь э-тот
        за-яц со-ва ё-жик бобр ба-ра-шек мед-ведь бел-ка кот выд-ра ли-са
    """)
}
