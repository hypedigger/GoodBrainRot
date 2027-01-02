package com.goodbrainrot.app.audio

/**
 * Les banques de sons qui ne servent qu'à un jeu. Décodées toutes ensemble elles prennent près de 40 Mo de mémoire, trop pour
 * une petite tablette : [Sfx] ne charge que celle du jeu ouvert, et la rend quand un autre jeu ouvre la sienne.
 */
internal object SoundBanks {
    /** La grenouille sauteuse, l'arène des copains, Badaboum Pastèque, le lancer du yéti, les Gommimaux, la machine à billes,
     *  le voyage dans le corps, Cubidou, Soleil contre Lune, la piste secrète, le Goulu des mots, Dino aux trousses, Boa glouton, les trois mondes du jeu de billes ; « fr_ » : les objets de la
     *  maison, demandés un par un ([Sfx.ready]). */
    val LAZY = listOf("jp_", "ar_", "sl_", "yt_", "yb_", "ym_", "gm_", "ma_", "bd_", "cu_", "du_", "tr_", "wo_", "rn_", "bo_", "pg_lanterns", "pg_dome", "pg_reef", "fr_")

    /** La banque du son [key], ou null s'il sert à toute l'appli. */
    fun of(key: String): String? = LAZY.firstOrNull { key.startsWith(it) }
}
