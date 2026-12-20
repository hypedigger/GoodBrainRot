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
    private var pool: SoundPool? = null
    private val ids = HashMap<String, Int>()
    private val ready = HashSet<Int>()

    // Clés logiques → ressource res/raw.
    private val RES = mapOf(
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
        "vv_ui" to R.raw.sfx_vv_ui,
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
        // Jardinier Zen : sons synthétisés pour le jeu (scripts/make_garden_sfx.py), en plusieurs variantes
        // (« clé », « clé_2 », « clé_3 »… tirées au hasard par GardenSfx)
        "gz_swish" to R.raw.sfx_gz_swish, "gz_swish_2" to R.raw.sfx_gz_swish_2, "gz_swish_3" to R.raw.sfx_gz_swish_3, "gz_swish_4" to R.raw.sfx_gz_swish_4, "gz_swish_5" to R.raw.sfx_gz_swish_5,
        "gz_launch" to R.raw.sfx_gz_launch, "gz_launch_2" to R.raw.sfx_gz_launch_2, "gz_launch_3" to R.raw.sfx_gz_launch_3, "gz_launch_4" to R.raw.sfx_gz_launch_4,
        "gz_chop" to R.raw.sfx_gz_chop, "gz_chop_2" to R.raw.sfx_gz_chop_2, "gz_chop_3" to R.raw.sfx_gz_chop_3, "gz_chop_4" to R.raw.sfx_gz_chop_4, "gz_chop_5" to R.raw.sfx_gz_chop_5,
        "gz_splat" to R.raw.sfx_gz_splat, "gz_splat_2" to R.raw.sfx_gz_splat_2, "gz_splat_3" to R.raw.sfx_gz_splat_3, "gz_splat_4" to R.raw.sfx_gz_splat_4, "gz_splat_5" to R.raw.sfx_gz_splat_5,
        "gz_bamboo" to R.raw.sfx_gz_bamboo, "gz_bamboo_2" to R.raw.sfx_gz_bamboo_2, "gz_bamboo_3" to R.raw.sfx_gz_bamboo_3, "gz_bamboo_4" to R.raw.sfx_gz_bamboo_4,
        "gz_snip" to R.raw.sfx_gz_snip, "gz_snip_2" to R.raw.sfx_gz_snip_2, "gz_snip_3" to R.raw.sfx_gz_snip_3, "gz_snip_4" to R.raw.sfx_gz_snip_4,
        "gz_zap" to R.raw.sfx_gz_zap, "gz_zap_2" to R.raw.sfx_gz_zap_2, "gz_zap_3" to R.raw.sfx_gz_zap_3,
        "gz_chew" to R.raw.sfx_gz_chew, "gz_chew_2" to R.raw.sfx_gz_chew_2, "gz_chew_3" to R.raw.sfx_gz_chew_3, "gz_chew_4" to R.raw.sfx_gz_chew_4,
        "gz_combo3" to R.raw.sfx_gz_combo3,
        "gz_combo4" to R.raw.sfx_gz_combo4,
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
        "gz_thud" to R.raw.sfx_gz_thud,
        "gz_rustle" to R.raw.sfx_gz_rustle,
        "gz_newbush" to R.raw.sfx_gz_newbush, "gz_newbush_2" to R.raw.sfx_gz_newbush_2,
        "gz_done" to R.raw.sfx_gz_done, "gz_done_2" to R.raw.sfx_gz_done_2, "gz_done_3" to R.raw.sfx_gz_done_3,
        "gz_watered" to R.raw.sfx_gz_watered, "gz_watered_2" to R.raw.sfx_gz_watered_2,
        "gz_timeup" to R.raw.sfx_gz_timeup, "gz_timeup_2" to R.raw.sfx_gz_timeup_2,
        "gz_dead" to R.raw.sfx_gz_dead, "gz_dead_2" to R.raw.sfx_gz_dead_2,
        "gz_tick" to R.raw.sfx_gz_tick,
        "gz_coin" to R.raw.sfx_gz_coin,
        "gz_buy" to R.raw.sfx_gz_buy,
        "gz_trimmer" to R.raw.sfx_gz_trimmer,
        "gz_chainsaw" to R.raw.sfx_gz_chainsaw,
    )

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
        }
        val app = context.applicationContext
        for ((key, res) in RES) {
            try {
                val id = p.load(app, res, 1)
                ids[key] = id
            } catch (_: Exception) {}
        }
        pool = p
    }

    fun has(key: String): Boolean = ids.containsKey(key)

    /**
     * Joue l'échantillon [key]. [rate] = variation de hauteur (0.5..2.0) pour
     * éviter la répétition mécanique. Renvoie false si indisponible.
     */
    fun play(key: String, volume: Float = 1f, rate: Float = 1f): Boolean {
        if (SoundEngine.muted || SoundEngine.appPaused) return false
        val p = pool ?: return false
        val id = ids[key] ?: return false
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
        val id = ids[key] ?: return 0
        synchronized(ready) { if (!ready.contains(id)) return 0 }
        return try { p.play(id, volume, volume, 1, -1, rate.coerceIn(0.5f, 2f)) } catch (_: Exception) { 0 }
    }
    fun stopStream(streamId: Int) { if (streamId != 0) try { pool?.stop(streamId) } catch (_: Exception) {} }
    fun setStreamRate(streamId: Int, rate: Float) { if (streamId != 0) try { pool?.setRate(streamId, rate.coerceIn(0.5f, 2f)) } catch (_: Exception) {} }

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
        val id = ids[key] ?: return 0
        synchronized(ready) { if (!ready.contains(id)) return 0 }
        return try { p.play(id, volume, volume, priority, if (loop) -1 else 0, rate.coerceIn(0.5f, 2f)) } catch (_: Exception) { 0 }
    }
}
