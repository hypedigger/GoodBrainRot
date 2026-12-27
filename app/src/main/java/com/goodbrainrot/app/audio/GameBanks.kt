package com.goodbrainrot.app.audio

import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.arena.ARENA_SOUNDS_NEW
import com.goodbrainrot.app.ui.cubes.CUBE_SOUNDS_NEW
import com.goodbrainrot.app.ui.duel.DUEL_SOUNDS_NEW
import com.goodbrainrot.app.ui.marble.MARBLE_SOUNDS_NEW

/** Les banques de sons propres à un jeu. Tant qu'une banque n'est pas en service, rien n'en est chargé. */
internal object GameBanks {
    /** La machine à billes (scripts/make_marble_sounds.py), voir MarbleMix. */
    private val MARBLE = if (MARBLE_SOUNDS_NEW) mapOf(
        "ma_bar_1a" to R.raw.sfx_ma_bar_1a, "ma_bar_1b" to R.raw.sfx_ma_bar_1b, "ma_bar_2a" to R.raw.sfx_ma_bar_2a, "ma_bar_2b" to R.raw.sfx_ma_bar_2b,
        "ma_bar_3a" to R.raw.sfx_ma_bar_3a, "ma_bar_3b" to R.raw.sfx_ma_bar_3b, "ma_bar_4a" to R.raw.sfx_ma_bar_4a, "ma_bar_4b" to R.raw.sfx_ma_bar_4b,
        "ma_bell_1a" to R.raw.sfx_ma_bell_1a, "ma_bell_1b" to R.raw.sfx_ma_bell_1b, "ma_bell_2a" to R.raw.sfx_ma_bell_2a, "ma_bell_2b" to R.raw.sfx_ma_bell_2b,
        "ma_bell_3a" to R.raw.sfx_ma_bell_3a, "ma_bell_3b" to R.raw.sfx_ma_bell_3b, "ma_bell_4a" to R.raw.sfx_ma_bell_4a, "ma_bell_4b" to R.raw.sfx_ma_bell_4b,
        "ma_bowl_1" to R.raw.sfx_ma_bowl_1, "ma_bowl_2" to R.raw.sfx_ma_bowl_2, "ma_bowl_3" to R.raw.sfx_ma_bowl_3,
        "ma_bucket_1" to R.raw.sfx_ma_bucket_1, "ma_bucket_2" to R.raw.sfx_ma_bucket_2, "ma_bucket_3" to R.raw.sfx_ma_bucket_3, "ma_bucket_4" to R.raw.sfx_ma_bucket_4,
        "ma_clink_1" to R.raw.sfx_ma_clink_1, "ma_clink_2" to R.raw.sfx_ma_clink_2, "ma_clink_3" to R.raw.sfx_ma_clink_3, "ma_clink_4" to R.raw.sfx_ma_clink_4,
        "ma_clink_5" to R.raw.sfx_ma_clink_5, "ma_domino_1" to R.raw.sfx_ma_domino_1, "ma_domino_2" to R.raw.sfx_ma_domino_2, "ma_domino_3" to R.raw.sfx_ma_domino_3,
        "ma_domino_4" to R.raw.sfx_ma_domino_4, "ma_domino_5" to R.raw.sfx_ma_domino_5, "ma_domino_6" to R.raw.sfx_ma_domino_6, "ma_domino_end" to R.raw.sfx_ma_domino_end,
        "ma_drop_1" to R.raw.sfx_ma_drop_1, "ma_drop_2" to R.raw.sfx_ma_drop_2, "ma_drop_3" to R.raw.sfx_ma_drop_3, "ma_flap_1" to R.raw.sfx_ma_flap_1,
        "ma_flap_2" to R.raw.sfx_ma_flap_2, "ma_flap_3" to R.raw.sfx_ma_flap_3, "ma_gone" to R.raw.sfx_ma_gone, "ma_good" to R.raw.sfx_ma_good,
        "ma_hole_1" to R.raw.sfx_ma_hole_1, "ma_hole_2" to R.raw.sfx_ma_hole_2, "ma_hop_1" to R.raw.sfx_ma_hop_1, "ma_hop_2" to R.raw.sfx_ma_hop_2,
        "ma_join_1" to R.raw.sfx_ma_join_1, "ma_join_2" to R.raw.sfx_ma_join_2, "ma_joint_1" to R.raw.sfx_ma_joint_1, "ma_joint_2" to R.raw.sfx_ma_joint_2,
        "ma_joint_3" to R.raw.sfx_ma_joint_3, "ma_joint_4" to R.raw.sfx_ma_joint_4, "ma_latch_1" to R.raw.sfx_ma_latch_1, "ma_latch_2" to R.raw.sfx_ma_latch_2,
        "ma_latch_3" to R.raw.sfx_ma_latch_3, "ma_lift" to R.raw.sfx_ma_lift, "ma_loop" to R.raw.sfx_ma_loop, "ma_metal_1" to R.raw.sfx_ma_metal_1,
        "ma_metal_2" to R.raw.sfx_ma_metal_2, "ma_metal_3" to R.raw.sfx_ma_metal_3, "ma_metal_4" to R.raw.sfx_ma_metal_4, "ma_mill_1" to R.raw.sfx_ma_mill_1,
        "ma_mill_2" to R.raw.sfx_ma_mill_2, "ma_mill_3" to R.raw.sfx_ma_mill_3, "ma_peg_1" to R.raw.sfx_ma_peg_1, "ma_peg_2" to R.raw.sfx_ma_peg_2,
        "ma_peg_3" to R.raw.sfx_ma_peg_3, "ma_pick_1" to R.raw.sfx_ma_pick_1, "ma_pick_2" to R.raw.sfx_ma_pick_2, "ma_pick_3" to R.raw.sfx_ma_pick_3,
        "ma_pile_1" to R.raw.sfx_ma_pile_1, "ma_pile_2" to R.raw.sfx_ma_pile_2, "ma_pile_3" to R.raw.sfx_ma_pile_3, "ma_pile_4" to R.raw.sfx_ma_pile_4,
        "ma_roll_glass" to R.raw.sfx_ma_roll_glass, "ma_roll_metal" to R.raw.sfx_ma_roll_metal, "ma_roll_table" to R.raw.sfx_ma_roll_table, "ma_roll_wood" to R.raw.sfx_ma_roll_wood,
        "ma_saw_1" to R.raw.sfx_ma_saw_1, "ma_saw_2" to R.raw.sfx_ma_saw_2, "ma_saw_3" to R.raw.sfx_ma_saw_3, "ma_snap_1" to R.raw.sfx_ma_snap_1,
        "ma_snap_2" to R.raw.sfx_ma_snap_2, "ma_snap_3" to R.raw.sfx_ma_snap_3, "ma_spring_1" to R.raw.sfx_ma_spring_1, "ma_spring_2" to R.raw.sfx_ma_spring_2,
        "ma_spring_3" to R.raw.sfx_ma_spring_3, "ma_table_1" to R.raw.sfx_ma_table_1, "ma_table_2" to R.raw.sfx_ma_table_2, "ma_table_3" to R.raw.sfx_ma_table_3,
        "ma_tube_1" to R.raw.sfx_ma_tube_1, "ma_tube_2" to R.raw.sfx_ma_tube_2, "ma_tube_3" to R.raw.sfx_ma_tube_3, "ma_turn_1" to R.raw.sfx_ma_turn_1,
        "ma_turn_2" to R.raw.sfx_ma_turn_2, "ma_ui" to R.raw.sfx_ma_ui, "ma_undo" to R.raw.sfx_ma_undo, "ma_wake" to R.raw.sfx_ma_wake,
        "ma_win" to R.raw.sfx_ma_win, "ma_wood_1" to R.raw.sfx_ma_wood_1, "ma_wood_2" to R.raw.sfx_ma_wood_2, "ma_wood_3" to R.raw.sfx_ma_wood_3,
        "ma_wood_4" to R.raw.sfx_ma_wood_4, "ma_wood_5" to R.raw.sfx_ma_wood_5, "ma_wood_6" to R.raw.sfx_ma_wood_6,
    ) else emptyMap()
    /** L'arène des copains (scripts/make_arena_sounds.py), voir ArenaMix. */
    private val ARENA = if (ARENA_SOUNDS_NEW) mapOf(
        "ar_amb_day" to R.raw.sfx_ar_amb_day, "ar_amb_dusk" to R.raw.sfx_ar_amb_dusk, "ar_astro_1" to R.raw.sfx_ar_astro_1, "ar_astro_2" to R.raw.sfx_ar_astro_2,
        "ar_astro_3" to R.raw.sfx_ar_astro_3, "ar_bigroll" to R.raw.sfx_ar_bigroll, "ar_block_1" to R.raw.sfx_ar_block_1, "ar_block_2" to R.raw.sfx_ar_block_2,
        "ar_block_3" to R.raw.sfx_ar_block_3, "ar_boom_1" to R.raw.sfx_ar_boom_1, "ar_boom_2" to R.raw.sfx_ar_boom_2, "ar_bounce_1" to R.raw.sfx_ar_bounce_1,
        "ar_bounce_2" to R.raw.sfx_ar_bounce_2, "ar_bounce_3" to R.raw.sfx_ar_bounce_3, "ar_bravo" to R.raw.sfx_ar_bravo, "ar_bump_1" to R.raw.sfx_ar_bump_1,
        "ar_bump_2" to R.raw.sfx_ar_bump_2, "ar_bush_1" to R.raw.sfx_ar_bush_1, "ar_bush_2" to R.raw.sfx_ar_bush_2, "ar_call" to R.raw.sfx_ar_call,
        "ar_cast_1" to R.raw.sfx_ar_cast_1, "ar_cast_2" to R.raw.sfx_ar_cast_2, "ar_clack_1" to R.raw.sfx_ar_clack_1, "ar_clack_2" to R.raw.sfx_ar_clack_2,
        "ar_clack_3" to R.raw.sfx_ar_clack_3, "ar_clap" to R.raw.sfx_ar_clap, "ar_cloud_1" to R.raw.sfx_ar_cloud_1, "ar_cloud_2" to R.raw.sfx_ar_cloud_2,
        "ar_cloud_3" to R.raw.sfx_ar_cloud_3, "ar_crest_1" to R.raw.sfx_ar_crest_1, "ar_crest_2" to R.raw.sfx_ar_crest_2, "ar_crest_3" to R.raw.sfx_ar_crest_3,
        "ar_cyclo_1" to R.raw.sfx_ar_cyclo_1, "ar_cyclo_2" to R.raw.sfx_ar_cyclo_2, "ar_cyclo_3" to R.raw.sfx_ar_cyclo_3, "ar_dance_1" to R.raw.sfx_ar_dance_1,
        "ar_dance_2" to R.raw.sfx_ar_dance_2, "ar_dance_3" to R.raw.sfx_ar_dance_3, "ar_dance_4" to R.raw.sfx_ar_dance_4, "ar_dance_5" to R.raw.sfx_ar_dance_5,
        "ar_dance_6" to R.raw.sfx_ar_dance_6, "ar_dino" to R.raw.sfx_ar_dino, "ar_drop_1" to R.raw.sfx_ar_drop_1, "ar_drop_2" to R.raw.sfx_ar_drop_2,
        "ar_drop_3" to R.raw.sfx_ar_drop_3, "ar_fall_1" to R.raw.sfx_ar_fall_1, "ar_fall_2" to R.raw.sfx_ar_fall_2, "ar_fall_3" to R.raw.sfx_ar_fall_3,
        "ar_flop_1" to R.raw.sfx_ar_flop_1, "ar_flop_2" to R.raw.sfx_ar_flop_2, "ar_flop_3" to R.raw.sfx_ar_flop_3, "ar_flower" to R.raw.sfx_ar_flower,
        "ar_gift" to R.raw.sfx_ar_gift, "ar_giggle_1" to R.raw.sfx_ar_giggle_1, "ar_giggle_2" to R.raw.sfx_ar_giggle_2, "ar_go" to R.raw.sfx_ar_go,
        "ar_grow" to R.raw.sfx_ar_grow, "ar_heavy_1" to R.raw.sfx_ar_heavy_1, "ar_heavy_2" to R.raw.sfx_ar_heavy_2, "ar_heavy_3" to R.raw.sfx_ar_heavy_3,
        "ar_heavy_4" to R.raw.sfx_ar_heavy_4, "ar_heavy_5" to R.raw.sfx_ar_heavy_5, "ar_helmet" to R.raw.sfx_ar_helmet, "ar_hit_1" to R.raw.sfx_ar_hit_1,
        "ar_hit_2" to R.raw.sfx_ar_hit_2, "ar_hit_3" to R.raw.sfx_ar_hit_3, "ar_hit_4" to R.raw.sfx_ar_hit_4, "ar_hit_5" to R.raw.sfx_ar_hit_5,
        "ar_honk" to R.raw.sfx_ar_honk, "ar_hoop_1" to R.raw.sfx_ar_hoop_1, "ar_hoop_2" to R.raw.sfx_ar_hoop_2, "ar_hoop_3" to R.raw.sfx_ar_hoop_3,
        "ar_hop_1" to R.raw.sfx_ar_hop_1, "ar_hop_2" to R.raw.sfx_ar_hop_2, "ar_hop_3" to R.raw.sfx_ar_hop_3, "ar_hop_4" to R.raw.sfx_ar_hop_4,
        "ar_hose" to R.raw.sfx_ar_hose, "ar_hug" to R.raw.sfx_ar_hug, "ar_inhale" to R.raw.sfx_ar_inhale, "ar_land_1" to R.raw.sfx_ar_land_1,
        "ar_land_2" to R.raw.sfx_ar_land_2, "ar_land_3" to R.raw.sfx_ar_land_3, "ar_land_4" to R.raw.sfx_ar_land_4, "ar_lick" to R.raw.sfx_ar_lick,
        "ar_light_1" to R.raw.sfx_ar_light_1, "ar_light_2" to R.raw.sfx_ar_light_2, "ar_light_3" to R.raw.sfx_ar_light_3, "ar_light_4" to R.raw.sfx_ar_light_4,
        "ar_light_5" to R.raw.sfx_ar_light_5, "ar_lull_1" to R.raw.sfx_ar_lull_1, "ar_lull_2" to R.raw.sfx_ar_lull_2, "ar_lull_3" to R.raw.sfx_ar_lull_3,
        "ar_lull_4" to R.raw.sfx_ar_lull_4, "ar_miss_1" to R.raw.sfx_ar_miss_1, "ar_miss_2" to R.raw.sfx_ar_miss_2, "ar_miss_3" to R.raw.sfx_ar_miss_3,
        "ar_motor" to R.raw.sfx_ar_motor, "ar_perfect" to R.raw.sfx_ar_perfect, "ar_pick_1" to R.raw.sfx_ar_pick_1, "ar_pick_2" to R.raw.sfx_ar_pick_2,
        "ar_pick_3" to R.raw.sfx_ar_pick_3, "ar_plates_1" to R.raw.sfx_ar_plates_1, "ar_plates_2" to R.raw.sfx_ar_plates_2, "ar_plates_3" to R.raw.sfx_ar_plates_3,
        "ar_poof_1" to R.raw.sfx_ar_poof_1, "ar_poof_2" to R.raw.sfx_ar_poof_2, "ar_pop_1" to R.raw.sfx_ar_pop_1, "ar_pop_2" to R.raw.sfx_ar_pop_2,
        "ar_pop_3" to R.raw.sfx_ar_pop_3, "ar_prance_1" to R.raw.sfx_ar_prance_1, "ar_prance_2" to R.raw.sfx_ar_prance_2, "ar_prance_3" to R.raw.sfx_ar_prance_3,
        "ar_rainbow" to R.raw.sfx_ar_rainbow, "ar_ready" to R.raw.sfx_ar_ready, "ar_roll_1" to R.raw.sfx_ar_roll_1, "ar_roll_2" to R.raw.sfx_ar_roll_2,
        "ar_shout" to R.raw.sfx_ar_shout, "ar_shrink" to R.raw.sfx_ar_shrink, "ar_slab_1" to R.raw.sfx_ar_slab_1, "ar_slab_2" to R.raw.sfx_ar_slab_2,
        "ar_slab_3" to R.raw.sfx_ar_slab_3, "ar_slide" to R.raw.sfx_ar_slide, "ar_sneeze_1" to R.raw.sfx_ar_sneeze_1, "ar_sneeze_2" to R.raw.sfx_ar_sneeze_2,
        "ar_sneeze_3" to R.raw.sfx_ar_sneeze_3, "ar_snore_1" to R.raw.sfx_ar_snore_1, "ar_snore_2" to R.raw.sfx_ar_snore_2, "ar_spin_1" to R.raw.sfx_ar_spin_1,
        "ar_spin_2" to R.raw.sfx_ar_spin_2, "ar_sprout_1" to R.raw.sfx_ar_sprout_1, "ar_sprout_2" to R.raw.sfx_ar_sprout_2, "ar_sprout_3" to R.raw.sfx_ar_sprout_3,
        "ar_squash" to R.raw.sfx_ar_squash, "ar_swing_1" to R.raw.sfx_ar_swing_1, "ar_swing_2" to R.raw.sfx_ar_swing_2, "ar_swing_3" to R.raw.sfx_ar_swing_3,
        "ar_swing_4" to R.raw.sfx_ar_swing_4, "ar_thud_1" to R.raw.sfx_ar_thud_1, "ar_thud_2" to R.raw.sfx_ar_thud_2, "ar_thud_3" to R.raw.sfx_ar_thud_3,
        "ar_tuft_1" to R.raw.sfx_ar_tuft_1, "ar_tuft_2" to R.raw.sfx_ar_tuft_2, "ar_tuft_3" to R.raw.sfx_ar_tuft_3, "ar_unsquash" to R.raw.sfx_ar_unsquash,
        "ar_win" to R.raw.sfx_ar_win, "ar_windup_1" to R.raw.sfx_ar_windup_1, "ar_windup_2" to R.raw.sfx_ar_windup_2, "ar_windup_3" to R.raw.sfx_ar_windup_3,
        "ar_woah_1" to R.raw.sfx_ar_woah_1, "ar_woah_2" to R.raw.sfx_ar_woah_2,
        "ar_yeti_1" to R.raw.sfx_ar_yeti_1, "ar_yeti_2" to R.raw.sfx_ar_yeti_2, "ar_yeti_3" to R.raw.sfx_ar_yeti_3, "ar_snowroll" to R.raw.sfx_ar_snowroll,
        "ar_snowpuff_1" to R.raw.sfx_ar_snowpuff_1, "ar_snowpuff_2" to R.raw.sfx_ar_snowpuff_2,
    ) else emptyMap()
    /** Cubidou (scripts/make_cube_sounds.py), voir CubeMix. */
    private val CUBES = if (CUBE_SOUNDS_NEW) mapOf(
        "cu_beach_1" to R.raw.sfx_cu_beach_1, "cu_beach_2" to R.raw.sfx_cu_beach_2, "cu_beach_3" to R.raw.sfx_cu_beach_3, "cu_block_1" to R.raw.sfx_cu_block_1,
        "cu_block_2" to R.raw.sfx_cu_block_2, "cu_block_3" to R.raw.sfx_cu_block_3, "cu_block_4" to R.raw.sfx_cu_block_4, "cu_block_5" to R.raw.sfx_cu_block_5,
        "cu_block_6" to R.raw.sfx_cu_block_6, "cu_close_1" to R.raw.sfx_cu_close_1, "cu_close_2" to R.raw.sfx_cu_close_2, "cu_crisp_1" to R.raw.sfx_cu_crisp_1,
        "cu_crisp_2" to R.raw.sfx_cu_crisp_2, "cu_crisp_3" to R.raw.sfx_cu_crisp_3, "cu_day" to R.raw.sfx_cu_day, "cu_earth_1" to R.raw.sfx_cu_earth_1,
        "cu_earth_2" to R.raw.sfx_cu_earth_2, "cu_earth_3" to R.raw.sfx_cu_earth_3, "cu_earth_4" to R.raw.sfx_cu_earth_4, "cu_flower_1" to R.raw.sfx_cu_flower_1,
        "cu_flower_2" to R.raw.sfx_cu_flower_2, "cu_flower_3" to R.raw.sfx_cu_flower_3, "cu_glass_1" to R.raw.sfx_cu_glass_1, "cu_glass_2" to R.raw.sfx_cu_glass_2,
        "cu_glass_3" to R.raw.sfx_cu_glass_3, "cu_good" to R.raw.sfx_cu_good, "cu_grass_1" to R.raw.sfx_cu_grass_1, "cu_grass_2" to R.raw.sfx_cu_grass_2,
        "cu_grass_3" to R.raw.sfx_cu_grass_3, "cu_grass_4" to R.raw.sfx_cu_grass_4, "cu_hard_1" to R.raw.sfx_cu_hard_1, "cu_hard_2" to R.raw.sfx_cu_hard_2,
        "cu_hard_3" to R.raw.sfx_cu_hard_3, "cu_hard_4" to R.raw.sfx_cu_hard_4, "cu_hop_1" to R.raw.sfx_cu_hop_1, "cu_hop_2" to R.raw.sfx_cu_hop_2,
        "cu_lamp_1" to R.raw.sfx_cu_lamp_1, "cu_lamp_2" to R.raw.sfx_cu_lamp_2, "cu_land_1" to R.raw.sfx_cu_land_1, "cu_land_2" to R.raw.sfx_cu_land_2,
        "cu_land_3" to R.raw.sfx_cu_land_3, "cu_night" to R.raw.sfx_cu_night, "cu_nope_1" to R.raw.sfx_cu_nope_1, "cu_nope_2" to R.raw.sfx_cu_nope_2,
        "cu_nope_3" to R.raw.sfx_cu_nope_3, "cu_note_1a" to R.raw.sfx_cu_note_1a, "cu_note_1b" to R.raw.sfx_cu_note_1b, "cu_note_2a" to R.raw.sfx_cu_note_2a,
        "cu_note_2b" to R.raw.sfx_cu_note_2b, "cu_note_3a" to R.raw.sfx_cu_note_3a, "cu_note_3b" to R.raw.sfx_cu_note_3b, "cu_note_4a" to R.raw.sfx_cu_note_4a,
        "cu_note_4b" to R.raw.sfx_cu_note_4b, "cu_off_1" to R.raw.sfx_cu_off_1, "cu_off_2" to R.raw.sfx_cu_off_2, "cu_off_3" to R.raw.sfx_cu_off_3,
        "cu_off_4" to R.raw.sfx_cu_off_4, "cu_open_1" to R.raw.sfx_cu_open_1, "cu_open_2" to R.raw.sfx_cu_open_2, "cu_plank_1" to R.raw.sfx_cu_plank_1,
        "cu_plank_2" to R.raw.sfx_cu_plank_2, "cu_plank_3" to R.raw.sfx_cu_plank_3, "cu_plank_4" to R.raw.sfx_cu_plank_4, "cu_redo" to R.raw.sfx_cu_redo,
        "cu_sand_1" to R.raw.sfx_cu_sand_1, "cu_sand_2" to R.raw.sfx_cu_sand_2, "cu_sand_3" to R.raw.sfx_cu_sand_3, "cu_snow_1" to R.raw.sfx_cu_snow_1,
        "cu_snow_2" to R.raw.sfx_cu_snow_2, "cu_snow_3" to R.raw.sfx_cu_snow_3, "cu_splash_1" to R.raw.sfx_cu_splash_1, "cu_splash_2" to R.raw.sfx_cu_splash_2,
        "cu_splash_3" to R.raw.sfx_cu_splash_3, "cu_stone_1" to R.raw.sfx_cu_stone_1, "cu_stone_2" to R.raw.sfx_cu_stone_2, "cu_stone_3" to R.raw.sfx_cu_stone_3,
        "cu_stone_4" to R.raw.sfx_cu_stone_4, "cu_stream" to R.raw.sfx_cu_stream, "cu_tile_1" to R.raw.sfx_cu_tile_1, "cu_tile_2" to R.raw.sfx_cu_tile_2,
        "cu_tile_3" to R.raw.sfx_cu_tile_3, "cu_tile_4" to R.raw.sfx_cu_tile_4, "cu_tree_1" to R.raw.sfx_cu_tree_1, "cu_tree_2" to R.raw.sfx_cu_tree_2,
        "cu_tree_3" to R.raw.sfx_cu_tree_3, "cu_tree_4" to R.raw.sfx_cu_tree_4, "cu_ui" to R.raw.sfx_cu_ui, "cu_undo" to R.raw.sfx_cu_undo,
        "cu_water_1" to R.raw.sfx_cu_water_1, "cu_water_2" to R.raw.sfx_cu_water_2, "cu_water_3" to R.raw.sfx_cu_water_3, "cu_win" to R.raw.sfx_cu_win,
        "cu_wooden_1" to R.raw.sfx_cu_wooden_1, "cu_wooden_2" to R.raw.sfx_cu_wooden_2, "cu_wooden_3" to R.raw.sfx_cu_wooden_3, "cu_wooden_4" to R.raw.sfx_cu_wooden_4,
    ) else emptyMap()
    /** Soleil contre Lune (scripts/make_duel_sounds.py), voir DuelMix. */
    private val DUEL = if (DUEL_SOUNDS_NEW) mapOf(
        "du_away_1" to R.raw.sfx_du_away_1, "du_away_2" to R.raw.sfx_du_away_2, "du_blow_1" to R.raw.sfx_du_blow_1, "du_blow_2" to R.raw.sfx_du_blow_2,
        "du_both_1" to R.raw.sfx_du_both_1, "du_both_2" to R.raw.sfx_du_both_2, "du_card_1" to R.raw.sfx_du_card_1, "du_card_2" to R.raw.sfx_du_card_2,
        "du_card_ok_1" to R.raw.sfx_du_card_ok_1, "du_card_ok_2" to R.raw.sfx_du_card_ok_2, "du_card_ok_3" to R.raw.sfx_du_card_ok_3, "du_confetti_1" to R.raw.sfx_du_confetti_1,
        "du_confetti_2" to R.raw.sfx_du_confetti_2, "du_confetti_3" to R.raw.sfx_du_confetti_3, "du_count_1" to R.raw.sfx_du_count_1, "du_count_2" to R.raw.sfx_du_count_2,
        "du_go" to R.raw.sfx_du_go, "du_golden" to R.raw.sfx_du_golden, "du_hint" to R.raw.sfx_du_hint, "du_hit_1" to R.raw.sfx_du_hit_1,
        "du_hit_2" to R.raw.sfx_du_hit_2, "du_hit_3" to R.raw.sfx_du_hit_3, "du_moon_1" to R.raw.sfx_du_moon_1, "du_moon_2" to R.raw.sfx_du_moon_2,
        "du_moon_3" to R.raw.sfx_du_moon_3, "du_moon_wave_1" to R.raw.sfx_du_moon_wave_1, "du_moon_wave_2" to R.raw.sfx_du_moon_wave_2, "du_moon_wave_3" to R.raw.sfx_du_moon_wave_3,
        "du_nope_1" to R.raw.sfx_du_nope_1, "du_nope_2" to R.raw.sfx_du_nope_2, "du_nope_3" to R.raw.sfx_du_nope_3, "du_pick_1" to R.raw.sfx_du_pick_1,
        "du_pick_2" to R.raw.sfx_du_pick_2, "du_pop_1" to R.raw.sfx_du_pop_1, "du_pop_2" to R.raw.sfx_du_pop_2, "du_pop_3" to R.raw.sfx_du_pop_3,
        "du_pop_4" to R.raw.sfx_du_pop_4, "du_pop_5" to R.raw.sfx_du_pop_5, "du_ready" to R.raw.sfx_du_ready, "du_star_1" to R.raw.sfx_du_star_1,
        "du_star_2" to R.raw.sfx_du_star_2, "du_star_3" to R.raw.sfx_du_star_3, "du_star_4" to R.raw.sfx_du_star_4, "du_star_5" to R.raw.sfx_du_star_5,
        "du_sun_1" to R.raw.sfx_du_sun_1, "du_sun_2" to R.raw.sfx_du_sun_2, "du_sun_3" to R.raw.sfx_du_sun_3, "du_sun_wave_1" to R.raw.sfx_du_sun_wave_1,
        "du_sun_wave_2" to R.raw.sfx_du_sun_wave_2, "du_sun_wave_3" to R.raw.sfx_du_sun_wave_3, "du_unready" to R.raw.sfx_du_unready, "du_win" to R.raw.sfx_du_win,
    ) else emptyMap()
    /** La piste secrète (scripts/make_trail_sounds.py). */
    private val TRAIL = mapOf(
        "tr_bell" to R.raw.sfx_tr_bell, "tr_books" to R.raw.sfx_tr_books, "tr_chest" to R.raw.sfx_tr_chest, "tr_dig" to R.raw.sfx_tr_dig,
        "tr_door" to R.raw.sfx_tr_door, "tr_drawer" to R.raw.sfx_tr_drawer,
        "tr_ink" to R.raw.sfx_tr_ink, "tr_pad" to R.raw.sfx_tr_pad, "tr_winch" to R.raw.sfx_tr_winch, "tr_word" to R.raw.sfx_tr_word, "tr_yarn" to R.raw.sfx_tr_yarn,
    )
    /** Le trou gourmand (scripts/make_hole_sounds.py). */
    private val HOLE = mapOf(
        "ho_small_1" to R.raw.sfx_ho_small_1, "ho_small_2" to R.raw.sfx_ho_small_2, "ho_small_3" to R.raw.sfx_ho_small_3, "ho_mid_1" to R.raw.sfx_ho_mid_1,
        "ho_mid_2" to R.raw.sfx_ho_mid_2, "ho_mid_3" to R.raw.sfx_ho_mid_3, "ho_big_1" to R.raw.sfx_ho_big_1, "ho_big_2" to R.raw.sfx_ho_big_2,
        "ho_big_3" to R.raw.sfx_ho_big_3, "ho_wobble_1" to R.raw.sfx_ho_wobble_1, "ho_wobble_2" to R.raw.sfx_ho_wobble_2, "ho_grow" to R.raw.sfx_ho_grow,
        "ho_fall" to R.raw.sfx_ho_fall, "ho_back" to R.raw.sfx_ho_back,
    )
    val ALL: Map<String, Int> = MARBLE + ARENA + CUBES + DUEL + TRAIL + HOLE
}
