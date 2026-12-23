package com.goodbrainrot.app.ui.shmup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.SoundEngine
import com.goodbrainrot.app.ui.clickableNoRipple
import kotlin.math.roundToInt

// Crimson Sky : réglages en jeu (volumes, équilibrage).

/** Réglages du shmup : volumes musique / tirs / objets ramassés. */
@Composable
internal fun OptionsOverlay(onClose: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color(0xE6070610)).clickableNoRipple { },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(0.86f).fillMaxHeight(0.9f)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(stringResource(R.string.shmup_options), color = CYAN, fontFamily = Arcade, fontSize = 30.sp,
                modifier = Modifier.padding(top = 20.dp, bottom = 14.dp))
            // Onglets : MUSIQUE (volumes) / JEU (gameplay) — libellés traduits (strings_shmup.xml).
            var tab by remember { mutableStateOf(0) }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                OptTab(stringResource(R.string.shmup_opt_music), tab == 0) { tab = 0 }
                Spacer(Modifier.width(10.dp))
                OptTab(stringResource(R.string.shmup_opt_game), tab == 1) { tab = 1 }
            }
            Spacer(Modifier.height(14.dp))
            if (tab == 0) {
                VolumeSlider(stringResource(R.string.shmup_opt_music), com.goodbrainrot.app.Settings.musicVolume.floatValue, GOLD) {
                    com.goodbrainrot.app.Settings.setMusicVolume(it)
                }
                VolumeSlider(stringResource(R.string.shmup_opt_shots), com.goodbrainrot.app.Settings.shotVolume.floatValue, CYAN) {
                    com.goodbrainrot.app.Settings.setShotVolume(it)
                }
                VolumeSlider(stringResource(R.string.shmup_opt_explosions), com.goodbrainrot.app.Settings.explosionVolume.floatValue, CRIM) {
                    com.goodbrainrot.app.Settings.setExplosionVolume(it)
                }
                VolumeSlider(stringResource(R.string.shmup_opt_pickups), com.goodbrainrot.app.Settings.pickupVolume.floatValue, GREEN) {
                    com.goodbrainrot.app.Settings.setPickupVolume(it)
                }
            } else {
                VolumeSlider(stringResource(R.string.shmup_opt_bg), com.goodbrainrot.app.Settings.bgIntensity.floatValue, Color(0xFFB98CFF)) {
                    com.goodbrainrot.app.Settings.setBgIntensity(it)
                }
                // Taille des mini-boss : 100 % .. 200 %
                val mbs = com.goodbrainrot.app.Settings.midBossScale.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_midboss), "${(mbs * 100).toInt()}%", mbs, 1f..2f, 0, ORANGE) {
                    com.goodbrainrot.app.Settings.setMidBossScale(it)
                }
                // Starting lives (scored mode) : 1 .. 9
                val lv = com.goodbrainrot.app.Settings.shmupLives.intValue
                TuneSlider(stringResource(R.string.shmup_opt_lives), "$lv", lv.toFloat(), 1f..9f, 7, CRIM) {
                    com.goodbrainrot.app.Settings.setShmupLives(it.roundToInt().coerceIn(1, 9))
                }
                // Valeur des trésors : ×0,5 .. ×2
                val tm = com.goodbrainrot.app.Settings.shmupTreasureMult.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_treasure), "x${"%.2f".format(tm)}", tm, 0.5f..2f, 0, GOLD) {
                    com.goodbrainrot.app.Settings.setShmupTreasureMult((it * 20f).roundToInt() / 20f)
                }
                // Fréquence des power-ups : ×0,5 .. ×2
                val pf = com.goodbrainrot.app.Settings.shmupPowerupFreq.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_powerup), "x${"%.2f".format(pf)}", pf, 0.5f..2f, 0, CYAN) {
                    com.goodbrainrot.app.Settings.setShmupPowerupFreq((it * 20f).roundToInt() / 20f)
                }
                // Pièces : 0 .. 200 % (au-delà de 100 %, plusieurs pièces par destructible)
                val cd = com.goodbrainrot.app.Settings.shmupCoinDrop.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_coins), "${(cd * 100).roundToInt()}%", cd, 0f..2f, 0, GREEN) {
                    com.goodbrainrot.app.Settings.setShmupCoinDrop(it)
                }
                // Enemy vulnerable once this fraction of its sprite is on-screen (entry)
                val ev = com.goodbrainrot.app.Settings.enemyEntryVuln.floatValue
                TuneSlider(stringResource(R.string.shmup_opt_vuln), "${(ev * 100).roundToInt()}%", ev, 0f..1f, 0, ORANGE) {
                    com.goodbrainrot.app.Settings.setEnemyEntryVuln(it)
                }
                Spacer(Modifier.height(10.dp))
                ModeSmallButton(stringResource(R.string.shmup_opt_reset), CYAN) { SoundEngine.playUi(); com.goodbrainrot.app.Settings.resetShmupTuning() }
            }

            Spacer(Modifier.height(18.dp))
            ModeSmallButton(stringResource(R.string.shmup_close), PINK, onClose)
        }
    }
}

/** Onglet du menu OPTIONS en jeu (MUSIC / GAME). */
@Composable
private fun OptTab(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (on) CYAN.copy(alpha = 0.22f) else Color(0x14FFFFFF))
            .border(2.dp, if (on) CYAN else Color(0x44FFFFFF), RoundedCornerShape(8.dp))
            .clickableNoRipple { SoundEngine.playUi(); onClick() }
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (on) CYAN else Color(0xCCFFFFFF), fontFamily = Arcade, fontSize = 18.sp)
    }
}

/** Slider générique du menu configuration : libellé + valeur formatée à droite. */
@Composable
private fun TuneSlider(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>,
                       steps: Int, color: Color, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = color, fontFamily = PixelHud, fontSize = 16.sp)
            Text(valueText, color = Color.White, fontFamily = PixelHud, fontSize = 16.sp)
        }
        androidx.compose.material3.Slider(
            value = value, onValueChange = onChange, valueRange = range, steps = steps,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = color, activeTrackColor = color, inactiveTrackColor = color.copy(alpha = 0.25f)
            )
        )
    }
}

@Composable
private fun VolumeSlider(label: String, value: Float, color: Color, onChange: (Float) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = color, fontFamily = PixelHud, fontSize = 16.sp)
            Text("${(value * 100).toInt()}%", color = Color.White, fontFamily = PixelHud, fontSize = 16.sp)
        }
        androidx.compose.material3.Slider(
            value = value, onValueChange = onChange, valueRange = 0f..1f,
            colors = androidx.compose.material3.SliderDefaults.colors(
                thumbColor = color, activeTrackColor = color, inactiveTrackColor = color.copy(alpha = 0.25f)
            )
        )
    }
}
