package com.goodbrainrot.app.ui.dino

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import kotlin.random.Random

/**
 * Les bruits des amis à la maison : de vrais enregistrements, plusieurs prises de chacun, jamais deux fois la même d'affilée. Un lecteur à
 * part, qui ne charge que les bruits communs et ceux de l'ami présent : 179 petits fichiers dans le lecteur général retarderaient tous les jeux.
 */
internal class FriendSounds(context: Context) {
    private val app = context.applicationContext
    private val pool = SoundPool.Builder().setMaxStreams(7).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
    private val ids = HashMap<Int, Int>(); private val ready = HashSet<Int>(); private val last = HashMap<String, Int>(); private val calm = HashMap<String, Long>()
    init { pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) synchronized(ready) { ready.add(id) } } }

    /** Prépare les bruits de cet ami (les siens d'abord, puis ceux de tous). */
    fun load(s: Species) { for (p in arrayOf(s.key + "_", "all_")) for ((k, v) in RES) if (k.startsWith(p)) for (r in v) if (r !in ids) ids[r] = pool.load(app, r, 1) }

    /** Une prise au hasard de [name] ; [wait] : pas plus souvent que toutes les tant de millisecondes. Faux : ce bruit n'existe pas pour lui. */
    fun play(name: String, volume: Float, rate: Float = 1f, wait: Long = 0L): Boolean {
        val v = RES[name] ?: return false; if (SoundEngine.muted || SoundEngine.appPaused) return true; val now = android.os.SystemClock.uptimeMillis(); if (wait > 0L && now - (calm[name] ?: 0L) < wait) return true; calm[name] = now
        var i = Random.nextInt(v.size); if (v.size > 1 && i == last[name]) i = (i + 1) % v.size; last[name] = i; val id = ids[v[i]] ?: return true
        if (synchronized(ready) { id in ready }) { val g = volume.coerceIn(0f, 1f); pool.play(id, g, g, 1, 0, (rate * (0.97f + 0.06f * Random.nextFloat())).coerceIn(0.5f, 2f)) }; return true
    }
    fun release() = pool.release()

    /** Ce qu'on entend quand [c] arrive à [s]. */
    fun cue(c: Cue, s: Species) {
        val k = s.key; val heavy = s == Species.TRI || s == Species.DIP; fun own(n: String, v: Float, r: Float = 1f, w: Long = 0L) = play("${k}_$n", v, r, w)
        fun all(n: String, v: Float, r: Float = 1f, w: Long = 0L) = play("all_$n", v, r, w)
        when (c) {
            Cue.KNOCK -> all(if (s.egg) "eggknock" else if (s == Species.BAN) "crateknock" else "boxknock", 1f)
            Cue.CRACK -> all(if (s.egg) "eggcrack" else if (s == Species.BAN) "crateopen" else "boxopen", 1f)
            Cue.HATCHED -> glad(s, 0.85f)
            Cue.STEP -> when (s) { Species.TRI, Species.DIP -> all("stepbig", 0.55f, if (s == Species.DIP) 0.9f else 1f); Species.PEN -> all("stepwet", 0.6f); Species.BAN -> all("stepshoe", 0.6f); else -> all("steppaw", 0.45f) }
            Cue.SNIFF -> if (s == Species.BAN) own("hum", 0.4f, 1f, 2500) else all("sniff", 0.7f, if (heavy) 0.8f else 1f)
            Cue.MUNCH -> when (s) { Species.TRI, Species.DIP, Species.DRA -> all("chewleaf", 1f); Species.PUP -> all("crunch", 1f); Species.BAN -> all("lap", 0.9f); else -> all("chewmeat", 0.95f) }
            Cue.YUM, Cue.HAPPY -> glad(s, 0.8f)
            Cue.COO, Cue.PURR -> when (s) { Species.CAT -> own("purr", 1f, 1f, 1800); Species.TIG -> own("chuff", 0.8f); Species.PUP -> own(if (Random.nextBoolean()) "whine" else "pant", 0.6f, 1f, 1600); Species.PEN -> own("chirp", 0.6f); Species.BAN -> own("hum", 0.7f, 1f, 1800); else -> glad(s, 0.6f) }
            Cue.HOP -> all("hop", 0.6f)
            Cue.YAWN -> own("yawn", 0.7f) || own("trill", 0.6f) || own("chirp", 0.5f) || own("oh", 0.6f)
            Cue.SHAKE -> if (s == Species.BAN) own("squeak", 0.6f) else all("shakefur", 0.8f, if (heavy) 0.85f else 1f)
            Cue.CRY -> own("voice", 0.85f) || own("bark", 0.85f) || own("meow", 0.85f) || own("call", 0.8f) || own("hey", 0.9f) || own("chuff", 0.85f)
            Cue.THROW -> all("throw", 0.7f)
            Cue.BOUNCE -> when (s) { Species.CAT, Species.TIG -> all("yarn", 0.8f); Species.PEN -> all("pebble", 0.9f); else -> all("bounce", 0.8f, 1f, 90) }
            Cue.SLIDE -> all("slide", 0.9f)
            Cue.LEAVES, Cue.DIG -> all("leaves", 0.85f)
            Cue.SCRATCH -> all("scratch", 0.9f)
            Cue.LAP -> all("lap", 0.7f)
            Cue.BOX -> { all("thump", 0.7f); all("boxrustle", 0.8f) }
            Cue.RUSTLE -> all("boxrustle", 0.8f)
            Cue.LAND, Cue.THUD -> all("thump", if (c == Cue.LAND) 0.6f else 0.95f)
            Cue.SPLASH -> all("splash", 0.75f); Cue.SPLASHBIG -> all("splashbig", 1f); Cue.FOAM -> all("foam", 0.8f); Cue.DRIP -> { all("splash", 0.7f); all("drip", 0.7f) }; Cue.WET -> all("shakewater", 1f)
            Cue.BEAT -> if (s == Species.BAN) all("stepshoe", 0.95f) else all("stepwet", 0.8f)
            Cue.HUM -> own("hum", 0.9f) || own("chirp", 0.7f)
            Cue.ROAR -> own("roar", 1f)
            Cue.FLAP -> own("flap", 0.8f); Cue.PUFF -> own("puff", 0.95f); Cue.SPARKLE -> all("sparkle", 0.6f)
            Cue.OH -> own("oh", 0.9f); Cue.GIGGLE -> own("giggle", 0.9f, 1f, 900)
            Cue.STROKE -> all("stroke", 0.75f, if (s == Species.BAN || heavy) 1.12f else 1f, 240)
            Cue.DOT, Cue.FACT, Cue.SMILE -> false
        }
    }
    private fun glad(s: Species, v: Float): Boolean { val k = s.key; return play("${k}_happy", v) || play("${k}_yip", v) || play("${k}_trill", v) || play("${k}_chirp", v) || play("${k}_giggle", v) || play("${k}_chuff", v) }

    companion object { /** Nom sans numéro -> ses prises. */ private val RES = linkedMapOf(
        "all_bounce" to intArrayOf(R.raw.sfx_fr_all_bounce_1, R.raw.sfx_fr_all_bounce_2, R.raw.sfx_fr_all_bounce_3, R.raw.sfx_fr_all_bounce_4),
        "all_boxknock" to intArrayOf(R.raw.sfx_fr_all_boxknock_1, R.raw.sfx_fr_all_boxknock_2, R.raw.sfx_fr_all_boxknock_3),
        "all_boxopen" to intArrayOf(R.raw.sfx_fr_all_boxopen_1, R.raw.sfx_fr_all_boxopen_2),
        "all_boxrustle" to intArrayOf(R.raw.sfx_fr_all_boxrustle_1, R.raw.sfx_fr_all_boxrustle_2, R.raw.sfx_fr_all_boxrustle_3),
        "all_brush" to intArrayOf(R.raw.sfx_fr_all_brush_1, R.raw.sfx_fr_all_brush_2),
        "all_chewleaf" to intArrayOf(R.raw.sfx_fr_all_chewleaf_1, R.raw.sfx_fr_all_chewleaf_2, R.raw.sfx_fr_all_chewleaf_3, R.raw.sfx_fr_all_chewleaf_4),
        "all_chewmeat" to intArrayOf(R.raw.sfx_fr_all_chewmeat_1, R.raw.sfx_fr_all_chewmeat_2, R.raw.sfx_fr_all_chewmeat_3),
        "all_crateknock" to intArrayOf(R.raw.sfx_fr_all_crateknock_1, R.raw.sfx_fr_all_crateknock_2, R.raw.sfx_fr_all_crateknock_3),
        "all_crateopen" to intArrayOf(R.raw.sfx_fr_all_crateopen_1, R.raw.sfx_fr_all_crateopen_2),
        "all_crunch" to intArrayOf(R.raw.sfx_fr_all_crunch_1, R.raw.sfx_fr_all_crunch_2, R.raw.sfx_fr_all_crunch_3, R.raw.sfx_fr_all_crunch_4),
        "all_drip" to intArrayOf(R.raw.sfx_fr_all_drip_1, R.raw.sfx_fr_all_drip_2),
        "all_eggcrack" to intArrayOf(R.raw.sfx_fr_all_eggcrack_1, R.raw.sfx_fr_all_eggcrack_2, R.raw.sfx_fr_all_eggcrack_3),
        "all_eggknock" to intArrayOf(R.raw.sfx_fr_all_eggknock_1, R.raw.sfx_fr_all_eggknock_2, R.raw.sfx_fr_all_eggknock_3),
        "all_foam" to intArrayOf(R.raw.sfx_fr_all_foam_1, R.raw.sfx_fr_all_foam_2),
        "all_hop" to intArrayOf(R.raw.sfx_fr_all_hop_1, R.raw.sfx_fr_all_hop_2, R.raw.sfx_fr_all_hop_3),
        "all_lap" to intArrayOf(R.raw.sfx_fr_all_lap_1, R.raw.sfx_fr_all_lap_2),
        "all_leaves" to intArrayOf(R.raw.sfx_fr_all_leaves_1, R.raw.sfx_fr_all_leaves_2, R.raw.sfx_fr_all_leaves_3, R.raw.sfx_fr_all_leaves_4, R.raw.sfx_fr_all_leaves_5),
        "all_pebble" to intArrayOf(R.raw.sfx_fr_all_pebble_1, R.raw.sfx_fr_all_pebble_2, R.raw.sfx_fr_all_pebble_3),
        "all_scratch" to intArrayOf(R.raw.sfx_fr_all_scratch_1, R.raw.sfx_fr_all_scratch_2, R.raw.sfx_fr_all_scratch_3),
        "all_shakefur" to intArrayOf(R.raw.sfx_fr_all_shakefur_1, R.raw.sfx_fr_all_shakefur_2, R.raw.sfx_fr_all_shakefur_3),
        "all_shakewater" to intArrayOf(R.raw.sfx_fr_all_shakewater_1, R.raw.sfx_fr_all_shakewater_2),
        "all_slide" to intArrayOf(R.raw.sfx_fr_all_slide_1, R.raw.sfx_fr_all_slide_2),
        "all_sniff" to intArrayOf(R.raw.sfx_fr_all_sniff_1, R.raw.sfx_fr_all_sniff_2, R.raw.sfx_fr_all_sniff_3, R.raw.sfx_fr_all_sniff_4),
        "all_snore" to intArrayOf(R.raw.sfx_fr_all_snore_1, R.raw.sfx_fr_all_snore_2),
        "all_sparkle" to intArrayOf(R.raw.sfx_fr_all_sparkle_1, R.raw.sfx_fr_all_sparkle_2),
        "all_splash" to intArrayOf(R.raw.sfx_fr_all_splash_1, R.raw.sfx_fr_all_splash_2, R.raw.sfx_fr_all_splash_3, R.raw.sfx_fr_all_splash_4),
        "all_splashbig" to intArrayOf(R.raw.sfx_fr_all_splashbig_1, R.raw.sfx_fr_all_splashbig_2),
        "all_stepbig" to intArrayOf(R.raw.sfx_fr_all_stepbig_1, R.raw.sfx_fr_all_stepbig_2, R.raw.sfx_fr_all_stepbig_3, R.raw.sfx_fr_all_stepbig_4, R.raw.sfx_fr_all_stepbig_5),
        "all_steppaw" to intArrayOf(R.raw.sfx_fr_all_steppaw_1, R.raw.sfx_fr_all_steppaw_2, R.raw.sfx_fr_all_steppaw_3, R.raw.sfx_fr_all_steppaw_4, R.raw.sfx_fr_all_steppaw_5),
        "all_stepshoe" to intArrayOf(R.raw.sfx_fr_all_stepshoe_1, R.raw.sfx_fr_all_stepshoe_2, R.raw.sfx_fr_all_stepshoe_3, R.raw.sfx_fr_all_stepshoe_4),
        "all_stepwet" to intArrayOf(R.raw.sfx_fr_all_stepwet_1, R.raw.sfx_fr_all_stepwet_2, R.raw.sfx_fr_all_stepwet_3, R.raw.sfx_fr_all_stepwet_4),
        "all_stroke" to intArrayOf(R.raw.sfx_fr_all_stroke_1, R.raw.sfx_fr_all_stroke_2, R.raw.sfx_fr_all_stroke_3, R.raw.sfx_fr_all_stroke_4),
        "all_throw" to intArrayOf(R.raw.sfx_fr_all_throw_1, R.raw.sfx_fr_all_throw_2, R.raw.sfx_fr_all_throw_3),
        "all_thump" to intArrayOf(R.raw.sfx_fr_all_thump_1, R.raw.sfx_fr_all_thump_2, R.raw.sfx_fr_all_thump_3),
        "all_yarn" to intArrayOf(R.raw.sfx_fr_all_yarn_1, R.raw.sfx_fr_all_yarn_2),
        "ban_giggle" to intArrayOf(R.raw.sfx_fr_ban_giggle_1, R.raw.sfx_fr_ban_giggle_2, R.raw.sfx_fr_ban_giggle_3),
        "ban_hey" to intArrayOf(R.raw.sfx_fr_ban_hey_1, R.raw.sfx_fr_ban_hey_2),
        "ban_hum" to intArrayOf(R.raw.sfx_fr_ban_hum_1, R.raw.sfx_fr_ban_hum_2),
        "ban_oh" to intArrayOf(R.raw.sfx_fr_ban_oh_1, R.raw.sfx_fr_ban_oh_2),
        "ban_squeak" to intArrayOf(R.raw.sfx_fr_ban_squeak_1, R.raw.sfx_fr_ban_squeak_2, R.raw.sfx_fr_ban_squeak_3),
        "cat_meow" to intArrayOf(R.raw.sfx_fr_cat_meow_1, R.raw.sfx_fr_cat_meow_2, R.raw.sfx_fr_cat_meow_3, R.raw.sfx_fr_cat_meow_4),
        "cat_purr" to intArrayOf(R.raw.sfx_fr_cat_purr_1, R.raw.sfx_fr_cat_purr_2),
        "cat_trill" to intArrayOf(R.raw.sfx_fr_cat_trill_1, R.raw.sfx_fr_cat_trill_2),
        "dip_happy" to intArrayOf(R.raw.sfx_fr_dip_happy_1, R.raw.sfx_fr_dip_happy_2),
        "dip_voice" to intArrayOf(R.raw.sfx_fr_dip_voice_1, R.raw.sfx_fr_dip_voice_2, R.raw.sfx_fr_dip_voice_3, R.raw.sfx_fr_dip_voice_4),
        "dip_yawn" to intArrayOf(R.raw.sfx_fr_dip_yawn_1),
        "dra_flap" to intArrayOf(R.raw.sfx_fr_dra_flap_1, R.raw.sfx_fr_dra_flap_2, R.raw.sfx_fr_dra_flap_3, R.raw.sfx_fr_dra_flap_4),
        "dra_happy" to intArrayOf(R.raw.sfx_fr_dra_happy_1, R.raw.sfx_fr_dra_happy_2),
        "dra_puff" to intArrayOf(R.raw.sfx_fr_dra_puff_1, R.raw.sfx_fr_dra_puff_2, R.raw.sfx_fr_dra_puff_3),
        "dra_voice" to intArrayOf(R.raw.sfx_fr_dra_voice_1, R.raw.sfx_fr_dra_voice_2, R.raw.sfx_fr_dra_voice_3, R.raw.sfx_fr_dra_voice_4),
        "dra_yawn" to intArrayOf(R.raw.sfx_fr_dra_yawn_1),
        "pen_call" to intArrayOf(R.raw.sfx_fr_pen_call_1, R.raw.sfx_fr_pen_call_2, R.raw.sfx_fr_pen_call_3),
        "pen_chirp" to intArrayOf(R.raw.sfx_fr_pen_chirp_1, R.raw.sfx_fr_pen_chirp_2),
        "pup_bark" to intArrayOf(R.raw.sfx_fr_pup_bark_1, R.raw.sfx_fr_pup_bark_2, R.raw.sfx_fr_pup_bark_3, R.raw.sfx_fr_pup_bark_4),
        "pup_growl" to intArrayOf(R.raw.sfx_fr_pup_growl_1),
        "pup_pant" to intArrayOf(R.raw.sfx_fr_pup_pant_1, R.raw.sfx_fr_pup_pant_2),
        "pup_whine" to intArrayOf(R.raw.sfx_fr_pup_whine_1, R.raw.sfx_fr_pup_whine_2),
        "pup_yawn" to intArrayOf(R.raw.sfx_fr_pup_yawn_1),
        "pup_yip" to intArrayOf(R.raw.sfx_fr_pup_yip_1, R.raw.sfx_fr_pup_yip_2),
        "tig_chuff" to intArrayOf(R.raw.sfx_fr_tig_chuff_1, R.raw.sfx_fr_tig_chuff_2, R.raw.sfx_fr_tig_chuff_3),
        "tig_moan" to intArrayOf(R.raw.sfx_fr_tig_moan_1),
        "tig_roar" to intArrayOf(R.raw.sfx_fr_tig_roar_1, R.raw.sfx_fr_tig_roar_2),
        "tig_yawn" to intArrayOf(R.raw.sfx_fr_tig_yawn_1),
        "tri_happy" to intArrayOf(R.raw.sfx_fr_tri_happy_1, R.raw.sfx_fr_tri_happy_2),
        "tri_voice" to intArrayOf(R.raw.sfx_fr_tri_voice_1, R.raw.sfx_fr_tri_voice_2, R.raw.sfx_fr_tri_voice_3, R.raw.sfx_fr_tri_voice_4),
        "tri_yawn" to intArrayOf(R.raw.sfx_fr_tri_yawn_1)) }
}
