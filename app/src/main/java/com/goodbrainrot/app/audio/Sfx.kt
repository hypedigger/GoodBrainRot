package com.goodbrainrot.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.goodbrainrot.app.R

/**
 * Lecteur d'effets échantillonnés (fichiers .ogg libres de droit, CC0 – packs
 * Kenney « Sci-Fi Sounds » / « Impact Sounds ») pour le shmup Crimson Sky.
 *
 * Utilise un [SoundPool] : les sons courts sont décodés une fois puis rejoués
 * quasi sans latence, plusieurs fois en simultané. Si l'init échoue ou n'a pas
 * eu lieu, [play] renvoie false et l'appelant retombe sur la synthèse.
 */
object Sfx {
    @Volatile private var pool: SoundPool? = null
    private val ids = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val ready = HashSet<Int>()

    // Clés logiques → ressource res/raw.
    private val RES = mapOf(
        // Magie et réussite : entendus partout, dès l'ouverture (scripts/make_cue_sounds.py).
        "sig_magic" to R.raw.sfx_sig_magic, "sig_ok" to R.raw.sfx_sig_ok,
        // Objets flottants des menus (voir MenuSfx) : chargés en premier, l'accueil est le premier écran.
        "mn_home_1" to R.raw.sfx_mn_home_1, "mn_home_2" to R.raw.sfx_mn_home_2, "mn_home_3" to R.raw.sfx_mn_home_3, "mn_home_4" to R.raw.sfx_mn_home_4,
        "mn_music_1" to R.raw.sfx_mn_music_1, "mn_music_2" to R.raw.sfx_mn_music_2, "mn_music_3" to R.raw.sfx_mn_music_3, "mn_music_4" to R.raw.sfx_mn_music_4,
        "mn_music_5" to R.raw.sfx_mn_music_5, "mn_music_6" to R.raw.sfx_mn_music_6, "mn_music_7" to R.raw.sfx_mn_music_7,
        "mn_recog_1" to R.raw.sfx_mn_recog_1, "mn_recog_2" to R.raw.sfx_mn_recog_2, "mn_recog_3" to R.raw.sfx_mn_recog_3, "mn_recog_4" to R.raw.sfx_mn_recog_4,
        "mn_devine_1" to R.raw.sfx_mn_devine_1, "mn_devine_2" to R.raw.sfx_mn_devine_2, "mn_devine_3" to R.raw.sfx_mn_devine_3, "mn_devine_4" to R.raw.sfx_mn_devine_4,
        "mn_listen_1" to R.raw.sfx_mn_listen_1, "mn_listen_2" to R.raw.sfx_mn_listen_2, "mn_listen_3" to R.raw.sfx_mn_listen_3, "mn_listen_4" to R.raw.sfx_mn_listen_4,
        "mn_games_1" to R.raw.sfx_mn_games_1, "mn_games_2" to R.raw.sfx_mn_games_2, "mn_games_3" to R.raw.sfx_mn_games_3, "mn_games_4" to R.raw.sfx_mn_games_4,
        "mn_create_1" to R.raw.sfx_mn_create_1, "mn_create_2" to R.raw.sfx_mn_create_2, "mn_create_3" to R.raw.sfx_mn_create_3, "mn_create_4" to R.raw.sfx_mn_create_4,
        // explosion d'un objet flottant tapé 20 fois (un « pouf » par thème)
        "mn_boom_home" to R.raw.sfx_mn_boom_home, "mn_boom_music" to R.raw.sfx_mn_boom_music, "mn_boom_recog" to R.raw.sfx_mn_boom_recog,
        "mn_boom_devine" to R.raw.sfx_mn_boom_devine, "mn_boom_listen" to R.raw.sfx_mn_boom_listen, "mn_boom_games" to R.raw.sfx_mn_boom_games,
        "mn_boom_create" to R.raw.sfx_mn_boom_create,
        // Easter egg BrainRot (accueil) : enregistrements libres CC0 (Freesound / OpenGameArt), voir BrainRotSfx.
        // En tête de liste : le SoundPool charge dans l'ordre et l'accueil est le premier écran.
        "br_squeeze" to R.raw.sfx_br_squeeze,
        "br_zombify" to R.raw.sfx_br_zombify,
        "br_fart01" to R.raw.sfx_br_fart01, "br_fart02" to R.raw.sfx_br_fart02, "br_fart03" to R.raw.sfx_br_fart03,
        "br_fart04" to R.raw.sfx_br_fart04, "br_fart05" to R.raw.sfx_br_fart05, "br_fart06" to R.raw.sfx_br_fart06,
        "br_fart07" to R.raw.sfx_br_fart07, "br_fart08" to R.raw.sfx_br_fart08, "br_fart09" to R.raw.sfx_br_fart09,
        "br_fart10" to R.raw.sfx_br_fart10, "br_fart11" to R.raw.sfx_br_fart11, "br_fart12" to R.raw.sfx_br_fart12,
        "br_fart_super" to R.raw.sfx_br_fart_super,
        "shoot" to R.raw.sfx_shoot,
        "explosion" to R.raw.sfx_explosion,
        "explosion2" to R.raw.sfx_explosion2,
        "explosion_big" to R.raw.sfx_explosion_big,
        "rumble" to R.raw.sfx_rumble,
        "debris" to R.raw.sfx_debris,
        "hit" to R.raw.sfx_hit,
        "bomb" to R.raw.sfx_bomb,
        "powerup" to R.raw.sfx_powerup,
        // alarmes des bandeaux WARNING / DANGER : synthétisées pour le jeu (scripts/make_shmup_alarms.py)
        "sh_warning" to R.raw.sfx_sh_warning,
        "sh_danger" to R.raw.sfx_sh_danger,
        // Vroum Vrouuuuuuum : bruitages synthétisés pour le jeu (scripts/make_vroum_sfx.py) ; restent des fichiers
        // libres les ramassages, l'étoile et les jingles (Kenney, OpenGameArt — CC0) et la boucle du boost (Wikimedia)
        "vv_horn" to R.raw.sfx_vv_horn,
        "vv_splash" to R.raw.sfx_vv_splash,
        "vv_bump" to R.raw.sfx_vv_bump,
        "vv_crush" to R.raw.sfx_vv_crush,
        "vv_land" to R.raw.sfx_vv_land,
        "vv_pick1" to R.raw.sfx_vv_pick1,
        "vv_pick2" to R.raw.sfx_vv_pick2,
        "vv_pick3" to R.raw.sfx_vv_pick3,
        "vv_fuel" to R.raw.sfx_vv_fuel,
        "vv_star" to R.raw.sfx_vv_star,
        "vv_lane" to R.raw.sfx_vv_lane,
        "vv_jump" to R.raw.sfx_vv_jump,
        "vv_turbo" to R.raw.sfx_vv_turbo,
        // menus de Vroum (jamais en course) : palette « garage mécanique » — cliquet, levier de vitesse, interrupteur,
        // loquet (Freesound / Kenney, CC0, voir CREDITS-ASSETS.md) ; « départ » de l'écran titre = synthèse originale
        "vv_ui_start" to R.raw.sfx_vv_ui_start, "vv_ui_select" to R.raw.sfx_vv_ui_select, "vv_ui_toggle" to R.raw.sfx_vv_ui_toggle,
        "vv_ui_confirm" to R.raw.sfx_vv_ui_confirm, "vv_ui_back" to R.raw.sfx_vv_ui_back, "vv_ui_locked" to R.raw.sfx_vv_ui_locked,
        "vv_thud" to R.raw.sfx_vv_thud,
        "vv_stall" to R.raw.sfx_vv_stall,
        "vv_engine" to R.raw.sfx_vv_engine,
        "vv_accel" to R.raw.sfx_vv_accel,
        "vv_boom" to R.raw.sfx_vv_boom,
        "vv_shot" to R.raw.sfx_vv_shot,
        "vv_coin2" to R.raw.sfx_vv_coin2,
        "vv_success" to R.raw.sfx_vv_success,
        "vv_roar" to R.raw.sfx_vv_roar,
        "vv_go" to R.raw.sfx_vv_go,
        "vv_fanfare" to R.raw.sfx_vv_fanfare,
        "vv_victory" to R.raw.sfx_vv_victory,
        "vv_yahoo" to R.raw.sfx_vv_yahoo,
        "vv_gameover" to R.raw.sfx_vv_gameover,
        "vv_tick" to R.raw.sfx_vv_tick,
        "vv_count" to R.raw.sfx_vv_count,           // bip du décompte 3-2-1 (le GO est le même une octave au-dessus)
        "vv_applause" to R.raw.sfx_vv_applause,
        "vv_fanfare2" to R.raw.sfx_vv_fanfare2,
        "vv_beep" to R.raw.sfx_vv_beep,
        "vv_bear" to R.raw.sfx_vv_bear,
        "vv_boostloop" to R.raw.sfx_vv_boostloop,   // moteur de course à plein régime (boost, en boucle)
        // ---- Jardinier Zen — OUTILS de l'atelier (début) : enregistrements réels CC0 retravaillés
        // (scripts/make_garden_tool_sfx.py) ; variantes « clé », « clé_2 »… tirées par GardenSfx.Bank
        "gt_leaf" to R.raw.sfx_gt_leaf, "gt_leaf_2" to R.raw.sfx_gt_leaf_2, "gt_leaf_3" to R.raw.sfx_gt_leaf_3, "gt_leaf_4" to R.raw.sfx_gt_leaf_4, "gt_leaf_5" to R.raw.sfx_gt_leaf_5,
        "gt_clip" to R.raw.sfx_gt_clip, "gt_clip_2" to R.raw.sfx_gt_clip_2, "gt_clip_3" to R.raw.sfx_gt_clip_3, "gt_clip_4" to R.raw.sfx_gt_clip_4,
        "gt_scis" to R.raw.sfx_gt_scis, "gt_scis_2" to R.raw.sfx_gt_scis_2, "gt_scis_3" to R.raw.sfx_gt_scis_3, "gt_scis_4" to R.raw.sfx_gt_scis_4,
        "gt_secat" to R.raw.sfx_gt_secat, "gt_secat_2" to R.raw.sfx_gt_secat_2, "gt_secat_3" to R.raw.sfx_gt_secat_3, "gt_secat_4" to R.raw.sfx_gt_secat_4,
        "gt_shears" to R.raw.sfx_gt_shears, "gt_shears_2" to R.raw.sfx_gt_shears_2, "gt_shears_3" to R.raw.sfx_gt_shears_3, "gt_shears_4" to R.raw.sfx_gt_shears_4,
        "gt_shark" to R.raw.sfx_gt_shark, "gt_shark_2" to R.raw.sfx_gt_shark_2, "gt_shark_3" to R.raw.sfx_gt_shark_3, "gt_shark_4" to R.raw.sfx_gt_shark_4,
        "gt_axe" to R.raw.sfx_gt_axe, "gt_axe_2" to R.raw.sfx_gt_axe_2, "gt_axe_3" to R.raw.sfx_gt_axe_3, "gt_axe_4" to R.raw.sfx_gt_axe_4,
        "gt_axe_swing" to R.raw.sfx_gt_axe_swing, "gt_axe_swing_2" to R.raw.sfx_gt_axe_swing_2, "gt_axe_swing_3" to R.raw.sfx_gt_axe_swing_3,
        "gt_mous_loop" to R.raw.sfx_gt_mous_loop,
        "gt_mous_cut" to R.raw.sfx_gt_mous_cut, "gt_mous_cut_2" to R.raw.sfx_gt_mous_cut_2, "gt_mous_cut_3" to R.raw.sfx_gt_mous_cut_3,
        "gt_mini_loop" to R.raw.sfx_gt_mini_loop,
        "gt_mini_cut" to R.raw.sfx_gt_mini_cut, "gt_mini_cut_2" to R.raw.sfx_gt_mini_cut_2, "gt_mini_cut_3" to R.raw.sfx_gt_mini_cut_3,
        "gt_hedge_loop" to R.raw.sfx_gt_hedge_loop,
        "gt_hedge_cut" to R.raw.sfx_gt_hedge_cut, "gt_hedge_cut_2" to R.raw.sfx_gt_hedge_cut_2, "gt_hedge_cut_3" to R.raw.sfx_gt_hedge_cut_3,
        "gt_saber_loop" to R.raw.sfx_gt_saber_loop,
        "gt_saber_on" to R.raw.sfx_gt_saber_on, "gt_saber_on_2" to R.raw.sfx_gt_saber_on_2,
        "gt_saber_swing" to R.raw.sfx_gt_saber_swing, "gt_saber_swing_2" to R.raw.sfx_gt_saber_swing_2, "gt_saber_swing_3" to R.raw.sfx_gt_saber_swing_3, "gt_saber_swing_4" to R.raw.sfx_gt_saber_swing_4,
        "gt_saber_cut" to R.raw.sfx_gt_saber_cut, "gt_saber_cut_2" to R.raw.sfx_gt_saber_cut_2, "gt_saber_cut_3" to R.raw.sfx_gt_saber_cut_3,
        "gt_saw_loop" to R.raw.sfx_gt_saw_loop,
        "gt_saw_rev" to R.raw.sfx_gt_saw_rev, "gt_saw_rev_2" to R.raw.sfx_gt_saw_rev_2,
        "gt_saw_cut" to R.raw.sfx_gt_saw_cut, "gt_saw_cut_2" to R.raw.sfx_gt_saw_cut_2, "gt_saw_cut_3" to R.raw.sfx_gt_saw_cut_3,
        "gt_nuke_loop" to R.raw.sfx_gt_nuke_loop,
        "gt_nuke_rev" to R.raw.sfx_gt_nuke_rev, "gt_nuke_rev_2" to R.raw.sfx_gt_nuke_rev_2,
        "gt_nuke_cut" to R.raw.sfx_gt_nuke_cut, "gt_nuke_cut_2" to R.raw.sfx_gt_nuke_cut_2, "gt_nuke_cut_3" to R.raw.sfx_gt_nuke_cut_3,
        // Épée de feu : synthèse originale (« torche magique »), un fichier par son, hauteur variée à la lecture
        "dra_puff_1" to R.raw.sfx_fr_dra_puff_1, "dra_puff_2" to R.raw.sfx_fr_dra_puff_2, "dra_puff_3" to R.raw.sfx_fr_dra_puff_3, // le petit dragon de la maison ; aussi le rival du vol à dos de dragon
        "dr_orb_1" to R.raw.sfx_dr_orb_1, "dr_orb_2" to R.raw.sfx_dr_orb_2, "dr_orb_3" to R.raw.sfx_dr_orb_3, "dr_orb_4" to R.raw.sfx_dr_orb_4, "dr_orb_5" to R.raw.sfx_dr_orb_5,
        "gt_flame_ignite" to R.raw.sfx_gt_flame_ignite, "gt_flame_swing" to R.raw.sfx_gt_flame_swing, "gt_flame_cut" to R.raw.sfx_gt_flame_cut,
        // ---- Jardinier Zen — OUTILS de l'atelier (fin)
        // Jardinier Zen : sons synthétisés pour le jeu (scripts/make_garden_sfx.py), en plusieurs variantes
        // (« clé », « clé_2 », « clé_3 »… tirées au hasard par GardenSfx) ; gz_swish, gz_tchak et gz_nuke viennent
        // d'enregistrements réels (scripts/make_garden_tool_sfx.py, voir le bloc OUTILS)
        "gz_swish" to R.raw.sfx_gz_swish, "gz_swish_2" to R.raw.sfx_gz_swish_2, "gz_swish_3" to R.raw.sfx_gz_swish_3, "gz_swish_4" to R.raw.sfx_gz_swish_4, "gz_swish_5" to R.raw.sfx_gz_swish_5,
        "sp_liftoff" to R.raw.sfx_sp_liftoff,
        "gz_launch" to R.raw.sfx_gz_launch, "gz_launch_2" to R.raw.sfx_gz_launch_2, "gz_launch_3" to R.raw.sfx_gz_launch_3, "gz_launch_4" to R.raw.sfx_gz_launch_4,
        "gz_splat" to R.raw.sfx_gz_splat, "gz_splat_2" to R.raw.sfx_gz_splat_2, "gz_splat_3" to R.raw.sfx_gz_splat_3, "gz_splat_4" to R.raw.sfx_gz_splat_4, "gz_splat_5" to R.raw.sfx_gz_splat_5,
        "gz_bamboo" to R.raw.sfx_gz_bamboo, "gz_bamboo_2" to R.raw.sfx_gz_bamboo_2, "gz_bamboo_3" to R.raw.sfx_gz_bamboo_3, "gz_bamboo_4" to R.raw.sfx_gz_bamboo_4,
        "gz_chew" to R.raw.sfx_gz_chew, "gz_chew_2" to R.raw.sfx_gz_chew_2, "gz_chew_3" to R.raw.sfx_gz_chew_3, "gz_chew_4" to R.raw.sfx_gz_chew_4,
        "gz_combo3" to R.raw.sfx_gz_combo3,
        "gz_combo4" to R.raw.sfx_gz_combo4,
        // le balai volant
        "bv_arches" to R.raw.sfx_bv_arches, "bv_bird" to R.raw.sfx_bv_bird, "bv_bump" to R.raw.sfx_bv_bump, "bv_cauldron" to R.raw.sfx_bv_cauldron, "bv_fizzle" to R.raw.sfx_bv_fizzle, "bv_forest" to R.raw.sfx_bv_forest, "bv_pages" to R.raw.sfx_bv_pages,
        "bv_rise" to R.raw.sfx_bv_rise, "bv_shield" to R.raw.sfx_bv_shield, "bv_spell" to R.raw.sfx_bv_spell, "bv_stairs" to R.raw.sfx_bv_stairs, "bv_whale" to R.raw.sfx_bv_whale, "bv_wind" to R.raw.sfx_bv_wind, "mb_roll_wood" to R.raw.sfx_mb_roll_wood, "mb_roll_metal" to R.raw.sfx_mb_roll_metal, "mb_roll_glass" to R.raw.sfx_mb_roll_glass,
        "gz_combo5" to R.raw.sfx_gz_combo5,
        "gz_combo6" to R.raw.sfx_gz_combo6,
        "gz_combo7" to R.raw.sfx_gz_combo7,
        "gz_combo8" to R.raw.sfx_gz_combo8,
        "gz_slowmo" to R.raw.sfx_gz_slowmo, "gz_slowmo_2" to R.raw.sfx_gz_slowmo_2,
        "gz_gold" to R.raw.sfx_gz_gold, "gz_gold_2" to R.raw.sfx_gz_gold_2, "gz_gold_3" to R.raw.sfx_gz_gold_3,
        "gz_tchak" to R.raw.sfx_gz_tchak, "gz_tchak_2" to R.raw.sfx_gz_tchak_2, "gz_tchak_3" to R.raw.sfx_gz_tchak_3,
        "gz_nuke" to R.raw.sfx_gz_nuke, "gz_nuke_2" to R.raw.sfx_gz_nuke_2,
        "gz_error" to R.raw.sfx_gz_error, "gz_error_2" to R.raw.sfx_gz_error_2, "gz_error_3" to R.raw.sfx_gz_error_3,
        "gz_sting" to R.raw.sfx_gz_sting, "gz_sting_2" to R.raw.sfx_gz_sting_2, "gz_sting_3" to R.raw.sfx_gz_sting_3,
        "gz_nest" to R.raw.sfx_gz_nest, "gz_nest_2" to R.raw.sfx_gz_nest_2, "gz_nest_3" to R.raw.sfx_gz_nest_3,
        "gz_miss" to R.raw.sfx_gz_miss, "gz_miss_2" to R.raw.sfx_gz_miss_2, "gz_miss_3" to R.raw.sfx_gz_miss_3,
        "gz_newbush" to R.raw.sfx_gz_newbush, "gz_newbush_2" to R.raw.sfx_gz_newbush_2,
        "gz_done" to R.raw.sfx_gz_done, "gz_done_2" to R.raw.sfx_gz_done_2, "gz_done_3" to R.raw.sfx_gz_done_3,
        "gz_watered" to R.raw.sfx_gz_watered, "gz_watered_2" to R.raw.sfx_gz_watered_2,
        "gz_timeup" to R.raw.sfx_gz_timeup, "gz_timeup_2" to R.raw.sfx_gz_timeup_2,
        "gz_dead" to R.raw.sfx_gz_dead, "gz_dead_2" to R.raw.sfx_gz_dead_2,
        "gz_tick" to R.raw.sfx_gz_tick,
        "gz_coin" to R.raw.sfx_gz_coin,
        "gz_buy" to R.raw.sfx_gz_buy,
        // « Mine de rien » : outils, roche, wagonnet, trouvailles (scripts/make_mine_sounds.py), voir MineSounds ; ce qui sert dès la première roche en tête
        "mi_soft_1" to R.raw.sfx_mi_soft_1, "mi_soft_2" to R.raw.sfx_mi_soft_2, "mi_soft_3" to R.raw.sfx_mi_soft_3, "mi_hard_1" to R.raw.sfx_mi_hard_1, "mi_hard_2" to R.raw.sfx_mi_hard_2,
        "mi_tool_0" to R.raw.sfx_mi_tool_0, "mi_tool_1" to R.raw.sfx_mi_tool_1, "mi_cart_1" to R.raw.sfx_mi_cart_1, "mi_cart_2" to R.raw.sfx_mi_cart_2, "mi_cart_3" to R.raw.sfx_mi_cart_3,
        "mi_crystal_1" to R.raw.sfx_mi_crystal_1, "mi_crystal_2" to R.raw.sfx_mi_crystal_2, "mi_nugget" to R.raw.sfx_mi_nugget, "mi_chest" to R.raw.sfx_mi_chest, "mi_found" to R.raw.sfx_mi_found,
        "mi_roll" to R.raw.sfx_mi_roll, "mi_tip" to R.raw.sfx_mi_tip, "mi_way" to R.raw.sfx_mi_way, "end_run" to R.raw.sfx_end_run, "sig_ball" to R.raw.sfx_sig_ball, "sig_hole" to R.raw.sfx_sig_hole, "vi_gape" to R.raw.sfx_vi_gape, "vi_fire" to R.raw.sfx_vi_fire, "vi_peak" to R.raw.sfx_vi_peak, "mi_tool_2" to R.raw.sfx_mi_tool_2, "mi_tool_3" to R.raw.sfx_mi_tool_3,
        "mi_tool_4" to R.raw.sfx_mi_tool_4, "mi_bone_1" to R.raw.sfx_mi_bone_1, "mi_bone_2" to R.raw.sfx_mi_bone_2, "mi_bone_3" to R.raw.sfx_mi_bone_3, "mi_bone_4" to R.raw.sfx_mi_bone_4,
        "mi_bone_5" to R.raw.sfx_mi_bone_5, "mi_whole" to R.raw.sfx_mi_whole,
        // Le jeu des mots, à la boulangerie (scripts/make_words_sounds.py), voir WordsSounds
        "wo_touch_1" to R.raw.sfx_wo_touch_1, "wo_touch_2" to R.raw.sfx_wo_touch_2, "wo_touch_3" to R.raw.sfx_wo_touch_3, "wo_touch_4" to R.raw.sfx_wo_touch_4, "wo_touch_5" to R.raw.sfx_wo_touch_5,
        "wo_touch_6" to R.raw.sfx_wo_touch_6, "wo_touch_7" to R.raw.sfx_wo_touch_7, "wo_touch_8" to R.raw.sfx_wo_touch_8, "wo_short" to R.raw.sfx_wo_short, "wo_long" to R.raw.sfx_wo_long,
        "wo_huge" to R.raw.sfx_wo_huge, "wo_land" to R.raw.sfx_wo_land, "wo_chew" to R.raw.sfx_wo_chew, "wo_ember" to R.raw.sfx_wo_ember, "wo_burn" to R.raw.sfx_wo_burn,
        "wo_ice" to R.raw.sfx_wo_ice, "wo_level" to R.raw.sfx_wo_level, "wo_over" to R.raw.sfx_wo_over, "wo_danger" to R.raw.sfx_wo_danger,
        // Badaboum Pastèque : sa banque à lui (scripts/make_sling_sounds.py), voir SlingMix ; dans l'ordre où l'enfant les entend
        "sl_tap" to R.raw.sfx_sl_tap, "sl_wood_1" to R.raw.sfx_sl_wood_1, "sl_wood_2" to R.raw.sfx_sl_wood_2, "sl_wood_3" to R.raw.sfx_sl_wood_3, "sl_wood_4" to R.raw.sfx_sl_wood_4,
        "sl_wood_5" to R.raw.sfx_sl_wood_5, "sl_wood_6" to R.raw.sfx_sl_wood_6, "sl_beam_1" to R.raw.sfx_sl_beam_1, "sl_beam_2" to R.raw.sfx_sl_beam_2, "sl_beam_3" to R.raw.sfx_sl_beam_3,
        "sl_beam_4" to R.raw.sfx_sl_beam_4, "sl_beam_5" to R.raw.sfx_sl_beam_5, "sl_jelly_1" to R.raw.sfx_sl_jelly_1, "sl_jelly_2" to R.raw.sfx_sl_jelly_2, "sl_jelly_3" to R.raw.sfx_sl_jelly_3,
        "sl_jelly_4" to R.raw.sfx_sl_jelly_4, "sl_jelly_5" to R.raw.sfx_sl_jelly_5, "sl_jelly_6" to R.raw.sfx_sl_jelly_6, "sl_ice_1" to R.raw.sfx_sl_ice_1, "sl_ice_2" to R.raw.sfx_sl_ice_2,
        "sl_ice_3" to R.raw.sfx_sl_ice_3, "sl_ice_4" to R.raw.sfx_sl_ice_4, "sl_ice_5" to R.raw.sfx_sl_ice_5, "sl_ice_6" to R.raw.sfx_sl_ice_6, "sl_rub_1" to R.raw.sfx_sl_rub_1,
        "sl_rub_2" to R.raw.sfx_sl_rub_2, "sl_rub_3" to R.raw.sfx_sl_rub_3, "sl_rub_4" to R.raw.sfx_sl_rub_4, "sl_rub_5" to R.raw.sfx_sl_rub_5, "sl_pull_1" to R.raw.sfx_sl_pull_1,
        "sl_pull_2" to R.raw.sfx_sl_pull_2, "sl_pull_3" to R.raw.sfx_sl_pull_3, "sl_pull_4" to R.raw.sfx_sl_pull_4, "sl_pull_5" to R.raw.sfx_sl_pull_5, "sl_pull_6" to R.raw.sfx_sl_pull_6,
        "sl_pull_7" to R.raw.sfx_sl_pull_7, "sl_pull_8" to R.raw.sfx_sl_pull_8, "sl_taut" to R.raw.sfx_sl_taut, "sl_slack" to R.raw.sfx_sl_slack, "sl_throw_1" to R.raw.sfx_sl_throw_1,
        "sl_throw_2" to R.raw.sfx_sl_throw_2, "sl_throw_3" to R.raw.sfx_sl_throw_3, "sl_swoosh_1" to R.raw.sfx_sl_swoosh_1, "sl_swoosh_2" to R.raw.sfx_sl_swoosh_2, "sl_swoosh_3" to R.raw.sfx_sl_swoosh_3,
        "sl_swoosh_4" to R.raw.sfx_sl_swoosh_4, "sl_air" to R.raw.sfx_sl_air, "sl_punch_1" to R.raw.sfx_sl_punch_1, "sl_punch_2" to R.raw.sfx_sl_punch_2, "sl_punch_3" to R.raw.sfx_sl_punch_3,
        "sl_punch_4" to R.raw.sfx_sl_punch_4, "sl_thump_1" to R.raw.sfx_sl_thump_1, "sl_thump_2" to R.raw.sfx_sl_thump_2, "sl_thump_3" to R.raw.sfx_sl_thump_3, "sl_thump_4" to R.raw.sfx_sl_thump_4,
        "sl_juice_1" to R.raw.sfx_sl_juice_1, "sl_juice_2" to R.raw.sfx_sl_juice_2, "sl_juice_3" to R.raw.sfx_sl_juice_3, "sl_juice_4" to R.raw.sfx_sl_juice_4, "sl_juice_5" to R.raw.sfx_sl_juice_5,
        "sl_grass_1" to R.raw.sfx_sl_grass_1, "sl_grass_2" to R.raw.sfx_sl_grass_2, "sl_grass_3" to R.raw.sfx_sl_grass_3, "sl_sand_1" to R.raw.sfx_sl_sand_1, "sl_sand_2" to R.raw.sfx_sl_sand_2,
        "sl_sand_3" to R.raw.sfx_sl_sand_3, "sl_snow_1" to R.raw.sfx_sl_snow_1, "sl_snow_2" to R.raw.sfx_sl_snow_2, "sl_snow_3" to R.raw.sfx_sl_snow_3, "sl_space_0" to R.raw.sfx_sl_space_0,
        "sl_space_1" to R.raw.sfx_sl_space_1, "sl_space_2" to R.raw.sfx_sl_space_2, "sl_space_3" to R.raw.sfx_sl_space_3, "sl_rumble" to R.raw.sfx_sl_rumble, "sl_icefall" to R.raw.sfx_sl_icefall,
        "sl_softfall" to R.raw.sfx_sl_softfall, "sl_split_1" to R.raw.sfx_sl_split_1, "sl_split_2" to R.raw.sfx_sl_split_2, "sl_split_3" to R.raw.sfx_sl_split_3, "sl_split_4" to R.raw.sfx_sl_split_4,
        "sl_shatter_1" to R.raw.sfx_sl_shatter_1, "sl_shatter_2" to R.raw.sfx_sl_shatter_2, "sl_shatter_3" to R.raw.sfx_sl_shatter_3, "sl_shatter_4" to R.raw.sfx_sl_shatter_4, "sl_shatter_5" to R.raw.sfx_sl_shatter_5,
        "sl_pop_1" to R.raw.sfx_sl_pop_1, "sl_pop_2" to R.raw.sfx_sl_pop_2, "sl_pop_3" to R.raw.sfx_sl_pop_3, "sl_pop_4" to R.raw.sfx_sl_pop_4, "sl_pop_5" to R.raw.sfx_sl_pop_5,
        "sl_lean_1" to R.raw.sfx_sl_lean_1, "sl_lean_2" to R.raw.sfx_sl_lean_2, "sl_lean_3" to R.raw.sfx_sl_lean_3, "sl_settle_1" to R.raw.sfx_sl_settle_1, "sl_settle_2" to R.raw.sfx_sl_settle_2,
        "sl_settle_3" to R.raw.sfx_sl_settle_3, "sl_settle_4" to R.raw.sfx_sl_settle_4, "sl_dust_1" to R.raw.sfx_sl_dust_1, "sl_dust_2" to R.raw.sfx_sl_dust_2, "sl_icelean_1" to R.raw.sfx_sl_icelean_1,
        "sl_icelean_2" to R.raw.sfx_sl_icelean_2, "sl_icesettle_1" to R.raw.sfx_sl_icesettle_1, "sl_icesettle_2" to R.raw.sfx_sl_icesettle_2, "sl_swell" to R.raw.sfx_sl_swell, "sl_win" to R.raw.sfx_sl_win,
        "sl_amb_0" to R.raw.sfx_sl_amb_0, "sl_amb_1" to R.raw.sfx_sl_amb_1, "sl_amb_2" to R.raw.sfx_sl_amb_2, "sl_amb_3" to R.raw.sfx_sl_amb_3, "sl_grapes" to R.raw.sfx_sl_grapes,
        "sl_bomb_1" to R.raw.sfx_sl_bomb_1, "sl_bomb_2" to R.raw.sfx_sl_bomb_2, "sl_drill" to R.raw.sfx_sl_drill, "sl_turn" to R.raw.sfx_sl_turn, "sl_bounce_1" to R.raw.sfx_sl_bounce_1,
        "sl_bounce_2" to R.raw.sfx_sl_bounce_2, "sl_bounce_3" to R.raw.sfx_sl_bounce_3, "sl_whirl" to R.raw.sfx_sl_whirl,
        // Le lancer du yéti et les Gommimaux (scripts/make_yeti_jelly_sounds.py)
        *com.goodbrainrot.app.ui.toss.TossSound.entries(), *com.goodbrainrot.app.ui.jelly.JellySfx.entries(),
        // Roulacolle : une matière, une note (scripts/make_ball_sounds.py), voir BallSounds
        "rl_big_1" to R.raw.sfx_rl_big_1, "rl_big_2" to R.raw.sfx_rl_big_2, "rl_big_3" to R.raw.sfx_rl_big_3, "rl_bounce_1" to R.raw.sfx_rl_bounce_1,
        "rl_bounce_2" to R.raw.sfx_rl_bounce_2, "rl_bounce_3" to R.raw.sfx_rl_bounce_3, "rl_drum" to R.raw.sfx_rl_drum, "rl_fruit_1" to R.raw.sfx_rl_fruit_1,
        "rl_fruit_2" to R.raw.sfx_rl_fruit_2, "rl_fruit_3" to R.raw.sfx_rl_fruit_3, "rl_glass_1" to R.raw.sfx_rl_glass_1, "rl_glass_2" to R.raw.sfx_rl_glass_2,
        "rl_glass_3" to R.raw.sfx_rl_glass_3, "rl_grow" to R.raw.sfx_rl_grow, "rl_guitar" to R.raw.sfx_rl_guitar, "rl_leaf_1" to R.raw.sfx_rl_leaf_1,
        "rl_leaf_2" to R.raw.sfx_rl_leaf_2, "rl_leaf_3" to R.raw.sfx_rl_leaf_3, "rl_metal_1" to R.raw.sfx_rl_metal_1, "rl_metal_2" to R.raw.sfx_rl_metal_2,
        "rl_metal_3" to R.raw.sfx_rl_metal_3, "rl_paper_1" to R.raw.sfx_rl_paper_1, "rl_paper_2" to R.raw.sfx_rl_paper_2, "rl_paper_3" to R.raw.sfx_rl_paper_3,
        "rl_pearl_1" to R.raw.sfx_rl_pearl_1, "rl_pearl_2" to R.raw.sfx_rl_pearl_2, "rl_pearl_3" to R.raw.sfx_rl_pearl_3, "rl_piano" to R.raw.sfx_rl_piano,
        "rl_plush_1" to R.raw.sfx_rl_plush_1, "rl_plush_2" to R.raw.sfx_rl_plush_2, "rl_plush_3" to R.raw.sfx_rl_plush_3, "rl_snow_1" to R.raw.sfx_rl_snow_1,
        "rl_snow_2" to R.raw.sfx_rl_snow_2, "rl_snow_3" to R.raw.sfx_rl_snow_3, "rl_wood_1" to R.raw.sfx_rl_wood_1, "rl_wood_2" to R.raw.sfx_rl_wood_2,
        "rl_wood_3" to R.raw.sfx_rl_wood_3, "rl_xylophone" to R.raw.sfx_rl_xylophone,
        // Drôles d'enquêtes : la cloche, la flûte-carotte et la bulle (scripts/make_sleuth_sounds.py)
        "eq_ding" to R.raw.sfx_eq_ding, "eq_dong" to R.raw.sfx_eq_dong, "eq_flute" to R.raw.sfx_eq_flute, "eq_concert" to R.raw.sfx_eq_concert,
        "eq_waltz" to R.raw.sfx_eq_waltz, "eq_bubble" to R.raw.sfx_eq_bubble, "eq_plop" to R.raw.sfx_eq_plop,
        // La course dans la mine : le dinosaure, la léchouille, le bois brisé (scripts/make_run_sounds.py), voir RunSounds
        "rn_roar" to R.raw.sfx_rn_roar_1, "rn_growl" to R.raw.sfx_rn_growl_1, "rn_snort" to R.raw.sfx_rn_snort, "rn_step" to R.raw.sfx_rn_step_1,
        "rn_lick" to R.raw.sfx_rn_lick_1, "rn_clang" to R.raw.sfx_rn_clang, "rn_smash" to R.raw.sfx_rn_smash_3,
        // Boa glouton : il glisse sur le sable (boucle), sa langue, le fruit avalé (scripts/make_boa_sounds.py)
        "bo_glide" to R.raw.sfx_bo_glide, "bo_tongue" to R.raw.sfx_bo_tongue, "bo_gulp" to R.raw.sfx_bo_gulp,
        // Le jeu de billes : par monde, les notes des perles (n), celles à allumer (g), le tir et la fête (scripts/make_peg_sounds.py)
        "pg_dome_end" to R.raw.sfx_pg_dome_end, "pg_dome_g00" to R.raw.sfx_pg_dome_g00, "pg_dome_g01" to R.raw.sfx_pg_dome_g01, "pg_dome_g02" to R.raw.sfx_pg_dome_g02, "pg_dome_g03" to R.raw.sfx_pg_dome_g03,
        "pg_dome_g04" to R.raw.sfx_pg_dome_g04, "pg_dome_g05" to R.raw.sfx_pg_dome_g05, "pg_dome_g06" to R.raw.sfx_pg_dome_g06, "pg_dome_g07" to R.raw.sfx_pg_dome_g07, "pg_dome_g08" to R.raw.sfx_pg_dome_g08,
        "pg_dome_g09" to R.raw.sfx_pg_dome_g09, "pg_dome_g10" to R.raw.sfx_pg_dome_g10, "pg_dome_g11" to R.raw.sfx_pg_dome_g11, "pg_dome_g12" to R.raw.sfx_pg_dome_g12, "pg_dome_g13" to R.raw.sfx_pg_dome_g13,
        "pg_dome_n00" to R.raw.sfx_pg_dome_n00, "pg_dome_n01" to R.raw.sfx_pg_dome_n01, "pg_dome_n02" to R.raw.sfx_pg_dome_n02, "pg_dome_n03" to R.raw.sfx_pg_dome_n03, "pg_dome_n04" to R.raw.sfx_pg_dome_n04,
        "pg_dome_n05" to R.raw.sfx_pg_dome_n05, "pg_dome_n06" to R.raw.sfx_pg_dome_n06, "pg_dome_n07" to R.raw.sfx_pg_dome_n07, "pg_dome_n08" to R.raw.sfx_pg_dome_n08, "pg_dome_n09" to R.raw.sfx_pg_dome_n09,
        "pg_dome_n10" to R.raw.sfx_pg_dome_n10, "pg_dome_n11" to R.raw.sfx_pg_dome_n11, "pg_dome_n12" to R.raw.sfx_pg_dome_n12, "pg_dome_n13" to R.raw.sfx_pg_dome_n13, "pg_dome_shot" to R.raw.sfx_pg_dome_shot,
        "pg_lanterns_end" to R.raw.sfx_pg_lanterns_end, "pg_lanterns_g00" to R.raw.sfx_pg_lanterns_g00, "pg_lanterns_g01" to R.raw.sfx_pg_lanterns_g01, "pg_lanterns_g02" to R.raw.sfx_pg_lanterns_g02, "pg_lanterns_g03" to R.raw.sfx_pg_lanterns_g03,
        "pg_lanterns_g04" to R.raw.sfx_pg_lanterns_g04, "pg_lanterns_g05" to R.raw.sfx_pg_lanterns_g05, "pg_lanterns_g06" to R.raw.sfx_pg_lanterns_g06, "pg_lanterns_g07" to R.raw.sfx_pg_lanterns_g07, "pg_lanterns_g08" to R.raw.sfx_pg_lanterns_g08,
        "pg_lanterns_g09" to R.raw.sfx_pg_lanterns_g09, "pg_lanterns_g10" to R.raw.sfx_pg_lanterns_g10, "pg_lanterns_g11" to R.raw.sfx_pg_lanterns_g11, "pg_lanterns_g12" to R.raw.sfx_pg_lanterns_g12, "pg_lanterns_g13" to R.raw.sfx_pg_lanterns_g13,
        "pg_lanterns_n00" to R.raw.sfx_pg_lanterns_n00, "pg_lanterns_n01" to R.raw.sfx_pg_lanterns_n01, "pg_lanterns_n02" to R.raw.sfx_pg_lanterns_n02, "pg_lanterns_n03" to R.raw.sfx_pg_lanterns_n03, "pg_lanterns_n04" to R.raw.sfx_pg_lanterns_n04,
        "pg_lanterns_n05" to R.raw.sfx_pg_lanterns_n05, "pg_lanterns_n06" to R.raw.sfx_pg_lanterns_n06, "pg_lanterns_n07" to R.raw.sfx_pg_lanterns_n07, "pg_lanterns_n08" to R.raw.sfx_pg_lanterns_n08, "pg_lanterns_n09" to R.raw.sfx_pg_lanterns_n09,
        "pg_lanterns_n10" to R.raw.sfx_pg_lanterns_n10, "pg_lanterns_n11" to R.raw.sfx_pg_lanterns_n11, "pg_lanterns_n12" to R.raw.sfx_pg_lanterns_n12, "pg_lanterns_n13" to R.raw.sfx_pg_lanterns_n13, "pg_lanterns_shot" to R.raw.sfx_pg_lanterns_shot,
        "pg_reef_end" to R.raw.sfx_pg_reef_end, "pg_reef_g00" to R.raw.sfx_pg_reef_g00, "pg_reef_g01" to R.raw.sfx_pg_reef_g01, "pg_reef_g02" to R.raw.sfx_pg_reef_g02, "pg_reef_g03" to R.raw.sfx_pg_reef_g03,
        "pg_reef_g04" to R.raw.sfx_pg_reef_g04, "pg_reef_g05" to R.raw.sfx_pg_reef_g05, "pg_reef_g06" to R.raw.sfx_pg_reef_g06, "pg_reef_g07" to R.raw.sfx_pg_reef_g07, "pg_reef_g08" to R.raw.sfx_pg_reef_g08,
        "pg_reef_g09" to R.raw.sfx_pg_reef_g09, "pg_reef_g10" to R.raw.sfx_pg_reef_g10, "pg_reef_g11" to R.raw.sfx_pg_reef_g11, "pg_reef_g12" to R.raw.sfx_pg_reef_g12, "pg_reef_g13" to R.raw.sfx_pg_reef_g13,
        "pg_reef_n00" to R.raw.sfx_pg_reef_n00, "pg_reef_n01" to R.raw.sfx_pg_reef_n01, "pg_reef_n02" to R.raw.sfx_pg_reef_n02, "pg_reef_n03" to R.raw.sfx_pg_reef_n03, "pg_reef_n04" to R.raw.sfx_pg_reef_n04,
        "pg_reef_n05" to R.raw.sfx_pg_reef_n05, "pg_reef_n06" to R.raw.sfx_pg_reef_n06, "pg_reef_n07" to R.raw.sfx_pg_reef_n07, "pg_reef_n08" to R.raw.sfx_pg_reef_n08, "pg_reef_n09" to R.raw.sfx_pg_reef_n09,
        "pg_reef_n10" to R.raw.sfx_pg_reef_n10, "pg_reef_n11" to R.raw.sfx_pg_reef_n11, "pg_reef_n12" to R.raw.sfx_pg_reef_n12, "pg_reef_n13" to R.raw.sfx_pg_reef_n13, "pg_reef_shot" to R.raw.sfx_pg_reef_shot,
        // Quelques bruits d'« Un ami à la maison », pour les objets de la maison de BrainRot (voir HouseSounds)
        "fr_all_boxopen_1" to R.raw.sfx_fr_all_boxopen_1, "fr_all_leaves_1" to R.raw.sfx_fr_all_leaves_1, "fr_all_splashbig_1" to R.raw.sfx_fr_all_splashbig_1, "fr_all_foam_1" to R.raw.sfx_fr_all_foam_1,
        "fr_all_drip_1" to R.raw.sfx_fr_all_drip_1, "fr_all_drip_2" to R.raw.sfx_fr_all_drip_2, "fr_all_slide_1" to R.raw.sfx_fr_all_slide_1,
        // Boîte à matières : l'eau qui coule (la gerbe de Turbo Glisse, en boucle)
        "bt_spray" to R.raw.sfx_bt_spray,
        // La bulle de Turbo Glisse, pour le flipper du lagon et le poisson-lune
        "bt_bubble" to R.raw.sfx_bt_bubble,
        // La maison de BrainRot : la pince, le garage, la voix des animaux, et le flipper (choisis et écoutés un par un
        // avec le propriétaire, scripts/make_house_sounds.py ; crédits dans CREDITS-ASSETS.md)
        "hs_claw_motor" to R.raw.sfx_hs_claw_motor, "hs_claw_grab" to R.raw.sfx_hs_claw_grab, "hs_claw_drop" to R.raw.sfx_hs_claw_drop,
        "hs_garage_door" to R.raw.sfx_hs_garage_door,
        "hs_cat_meow" to R.raw.sfx_hs_cat_meow, "hs_cat_meow_small" to R.raw.sfx_hs_cat_meow_small,
        "hs_cat_hello" to R.raw.sfx_hs_cat_hello, "hs_cat_hello_2" to R.raw.sfx_hs_cat_hello_2,
        "hs_cat_purr" to R.raw.sfx_hs_cat_purr, "hs_cat_purr_2" to R.raw.sfx_hs_cat_purr_2, "hs_cat_purr_3" to R.raw.sfx_hs_cat_purr_3,
        "hs_dog_bark" to R.raw.sfx_hs_dog_bark, "hs_dog_bark_2" to R.raw.sfx_hs_dog_bark_2,
        "hs_dog_pant" to R.raw.sfx_hs_dog_pant, "hs_dog_pant_2" to R.raw.sfx_hs_dog_pant_2, "hs_dog_sniff" to R.raw.sfx_hs_dog_sniff,
        "hs_pin_plunger" to R.raw.sfx_hs_pin_plunger, "hs_pin_flipper" to R.raw.sfx_hs_pin_flipper, "hs_pin_bumper" to R.raw.sfx_hs_pin_bumper,
        "hs_pin_target" to R.raw.sfx_hs_pin_target, "hs_pin_bell" to R.raw.sfx_hs_pin_bell, "hs_pin_bell_2" to R.raw.sfx_hs_pin_bell_2,
        "hs_pin_ball_out" to R.raw.sfx_hs_pin_ball_out,
    ) + (if (com.goodbrainrot.app.ui.jump.JUMP_SOUNDS_NEW) com.goodbrainrot.app.ui.jump.JumpSound.KEYS else emptyMap()) + GameBanks.ALL + (if (BODY_SOUNDS_NEW) BodySfx.FILES else emptyMap())

    fun init(context: Context) {
        if (pool != null) return
        val p = try {
            SoundPool.Builder()
                .setMaxStreams(20)   // les combos de Tranche + moteur + musique peuvent dépasser 12 flux
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .build()
        } catch (_: Exception) { return }
        p.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) synchronized(ready) { ready.add(sampleId) }
            loading.release()
        }
        pool = p
        // Hors du fil principal : SoundPool.load() BLOQUE dès que sa file d'attente interne est pleine. Charger les
        // ~240 sons ici figeait l'écran de lancement jusqu'à ce que presque tous soient décodés.
        app = context.applicationContext
        synchronized(waiting) { waiting.addAll(RES.keys.filter { SoundBanks.of(it) == null && it !in waiting }); pump() }
    }

    private var app: Context? = null
    /** Un fil décode déjà (gardé par [waiting]). */
    private var pumping = false
    /** Sons d'une banque de jeu demandés, en route ou chargés (gardé par [waiting]). */
    private val asked = HashSet<String>()

    /** Décode ce qui attend, dans l'ordre ; à appeler en tenant [waiting]. */
    private fun pump() {
        val p = pool ?: return; val app = app ?: return
        if (pumping || waiting.isEmpty()) return
        pumping = true
        Thread({
            val began = System.nanoTime(); var gentle = 0; var count = 0
            while (true) {
                val soft = inGame && urgent <= 0
                val key = synchronized(waiting) { waiting.removeFirstOrNull()?.also { if (urgent > 0) urgent-- } ?: run { pumping = false; null } } ?: break
                count++
                val t0 = System.nanoTime()
                // peu de sons en route à la fois : ceux d'un jeu qu'on vient d'ouvrir passent devant (voir [prefer])
                loading.tryAcquire(LOAD_PATIENCE_S, java.util.concurrent.TimeUnit.SECONDS)
                val id = try { p.load(app, RES.getValue(key), 1) } catch (_: Exception) { 0 }
                if (id != 0) ids[key] = id else loading.release()
                if (soft) { gentle++; breathe(t0) }
            }
            android.util.Log.i("Sfx", "$count sounds handed over in ${(System.nanoTime() - began) / 1_000_000} ms, $gentle of them gently")
        }, "sfx-load").apply { priority = Thread.NORM_PRIORITY - 1 }.start()
    }

    /** Un jeu est à l'écran : les sons des AUTRES jeux se décodent un par un, avec de longues pauses (il lui faut le processeur). */
    @Volatile var inGame = false
    /** Combien de sons en tête de file sont attendus tout de suite. */
    @Volatile private var urgent = 0

    /** Attend la fin du son confié à [since], puis se repose [REST] fois ce temps ; s'arrête dès qu'un son est attendu. */
    private fun breathe(since: Long) {
        fun idle() = inGame && urgent <= 0
        while (idle() && loading.availablePermits() < IN_FLIGHT && System.nanoTime() - since < 2_000_000_000L) Thread.sleep(5)
        val until = System.nanoTime() + (System.nanoTime() - since) * REST
        while (idle() && System.nanoTime() < until) Thread.sleep(20)
    }

    /** Le son [key] est demandé alors qu'il n'est pas prêt : il passe devant tous les autres. */
    private fun ask(key: String) = synchronized(waiting) {
        if (waiting.remove(key) || SoundBanks.of(key) != null && RES.containsKey(key) && asked.add(key)) { waiting.addFirst(key); urgent++; pump() }
    }

    /** Clés pas encore confiées au SoundPool, dans l'ordre de chargement. */
    private val waiting = ArrayDeque<String>()
    private const val LOAD_PATIENCE_S = 10L
    private const val IN_FLIGHT = 6
    private const val REST = 6
    private val loading = java.util.concurrent.Semaphore(IN_FLIGHT)

    /**
     * Charge en priorité les sons dont la clé commence par l'un des [prefixes] (à l'ouverture d'un jeu). Si ce jeu a sa
     * propre banque ([SoundBanks]), elle est chargée maintenant et celle du jeu d'avant est rendue.
     */
    fun prefer(vararg prefixes: String): Unit = synchronized(waiting) {
        val open = SoundBanks.LAZY.filter { it in prefixes }
        if (open.isNotEmpty()) {
            for (k in asked.filter { SoundBanks.of(it) !in open }) {
                if (waiting.remove(k)) { asked.remove(k); continue }
                val id = ids[k] ?: continue
                // (un son encore en route garde sa place : rendu avant d'être prêt, il ne rendrait jamais son tour)
                if (!synchronized(ready) { ready.remove(id) }) continue
                ids.remove(k); asked.remove(k); try { pool?.unload(id) } catch (_: Exception) {}
            }
            for (k in RES.keys) if (SoundBanks.of(k) in open && asked.add(k)) waiting.add(k)
        }
        val (first, rest) = waiting.partition { k -> prefixes.any { k.startsWith(it) } }
        if (first.isNotEmpty()) { waiting.clear(); waiting.addAll(first); waiting.addAll(rest); urgent = first.size }
        pump()
    }

    /** Prépare seulement ces sons-là, sans ouvrir toute la banque du jeu d'où ils viennent ni rendre celle qui est ouverte. */
    fun ready(vararg keys: String) { for (k in keys) if (!ids.containsKey(k)) ask(k) }

    fun has(key: String): Boolean = RES.containsKey(key)

    /**
     * Joue l'échantillon [key]. [rate] = variation de hauteur (0.5..2.0) pour
     * éviter la répétition mécanique. Renvoie false si indisponible.
     */
    fun play(key: String, volume: Float = 1f, rate: Float = 1f): Boolean {
        if (SoundEngine.muted || SoundEngine.appPaused) return false
        val p = pool ?: return false
        val id = ids[key] ?: run { ask(key); return false }
        synchronized(ready) { if (!ready.contains(id)) return false }
        return try {
            p.play(id, volume, volume, 1, 0, rate.coerceIn(0.5f, 2f))
            true
        } catch (_: Exception) { false }
    }

    /** Joue [key] EN BOUCLE (moteur d'outil) ; renvoie l'id de flux (0 si indisponible). */
    fun loop(key: String, volume: Float = 1f, rate: Float = 1f): Int {
        if (SoundEngine.muted || SoundEngine.appPaused) return 0
        val p = pool ?: return 0
        val id = ids[key] ?: run { ask(key); return 0 }
        synchronized(ready) { if (!ready.contains(id)) return 0 }
        return try { p.play(id, volume, volume, 1, -1, rate.coerceIn(0.5f, 2f)) } catch (_: Exception) { 0 }
    }
    fun stopStream(streamId: Int) { if (streamId != 0) try { pool?.stop(streamId) } catch (_: Exception) {} }
    /** Relance un flux mis en pause par [stopAll] (boucle moteur au retour au premier plan) ; sans effet s'il joue déjà. */
    fun resumeStream(streamId: Int) { if (streamId != 0 && !SoundEngine.appPaused) try { pool?.resume(streamId) } catch (_: Exception) {} }
    fun setStreamRate(streamId: Int, rate: Float) { if (streamId != 0) try { pool?.setRate(streamId, rate.coerceIn(0.5f, 2f)) } catch (_: Exception) {} }
    fun setStreamVolume(streamId: Int, volume: Float) { if (streamId != 0) try { pool?.setVolume(streamId, volume.coerceIn(0f, 1f), volume.coerceIn(0f, 1f)) } catch (_: Exception) {} }

    /** Met en pause tous les échantillons en cours (app en arrière-plan). */
    fun stopAll() { try { pool?.autoPause() } catch (_: Exception) {} }

    /**
     * Comme [play] / [loop], avec une PRIORITÉ : quand tous les flux sont pris, le SoundPool coupe d'abord le flux de
     * plus faible priorité (le plus ancien à égalité). Un son important (récompense, alerte, moteur en boucle) ne doit
     * pas être volé par une rafale de coupes. Renvoie l'id de flux (0 si rien n'a été joué).
     */
    fun playEx(key: String, volume: Float = 1f, rate: Float = 1f, priority: Int = 1, loop: Boolean = false): Int {
        if (SoundEngine.muted || SoundEngine.appPaused) return 0
        val p = pool ?: return 0
        val id = ids[key] ?: run { ask(key); return 0 }
        synchronized(ready) { if (!ready.contains(id)) return 0 }
        return try { p.play(id, volume, volume, priority, if (loop) -1 else 0, rate.coerceIn(0.5f, 2f)) } catch (_: Exception) { 0 }
    }
}
