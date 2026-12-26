package com.goodbrainrot.app.audio

import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.arena.ARENA_SOUNDS_NEW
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
    ) else emptyMap()
    /** La piste secrète (scripts/make_trail_sounds.py). */
    private val TRAIL = mapOf(
        "tr_bell" to R.raw.sfx_tr_bell, "tr_books" to R.raw.sfx_tr_books, "tr_chest" to R.raw.sfx_tr_chest, "tr_dig" to R.raw.sfx_tr_dig,
        "tr_ink" to R.raw.sfx_tr_ink, "tr_pad" to R.raw.sfx_tr_pad, "tr_winch" to R.raw.sfx_tr_winch, "tr_word" to R.raw.sfx_tr_word, "tr_yarn" to R.raw.sfx_tr_yarn,
    )
    val ALL: Map<String, Int> = MARBLE + ARENA + TRAIL
}
