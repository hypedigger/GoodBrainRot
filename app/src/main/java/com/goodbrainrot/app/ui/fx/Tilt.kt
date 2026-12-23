package com.goodbrainrot.app.ui.fx

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.Display
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import kotlinx.coroutines.channels.Channel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * L'inclinaison du téléphone, pour l'effet de profondeur : ce qui est loin et ce qui est près ne glissent pas du même côté.
 *
 *  - capteur de gravité (sinon de rotation), sans aucune autorisation ; pas de capteur, économie d'énergie ou animations
 *    coupées dans le téléphone : tout reste en place ;
 *  - seul compte le MOUVEMENT : la position de repos suit doucement la main ([REST_S]), que l'enfant soit assis ou couché ;
 *  - le capteur ne tourne que sur un écran qui s'en sert ([UseTilt]), et rien n'est redessiné quand le téléphone ne bouge pas ;
 *    il ne réveille pas la pleine cadence (voir FramePacer) ;
 *  - les boutons ne changent jamais de place : seul leur dessin a du relief.
 */
internal object Tilt : SensorEventListener {
    /** Glissement des lointains, de -1 à 1 (à droite, vers le bas) ; les choses proches vont à l'opposé. À lire au dessin. */
    val x = mutableFloatStateOf(0f)
    val y = mutableFloatStateOf(0f)
    /** Ce téléphone a de quoi : les décors sont dessinés un peu plus grands que l'écran, pour glisser sans montrer leur bord. */
    var able by mutableStateOf(false)
        private set

    internal val users = mutableIntStateOf(0)
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var manager: SensorManager? = null
    private var sensor: Sensor? = null
    private var display: Display? = null
    private var on = false
    private var goalX = 0f; private var goalY = 0f
    private var restA = 0f; private var restB = 0f; private var stamp = 0L
    private val matrix = FloatArray(9)

    fun find(context: Context) {
        if (manager != null) return
        val m = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        manager = m
        sensor = m.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: m.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        display = (context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)
        able = sensor != null
    }

    fun listen(want: Boolean) {
        val s = sensor ?: return
        if (want == on) return
        on = want
        if (want) { stamp = 0L; manager?.registerListener(this, s, PERIOD_US) }
        else { manager?.unregisterListener(this); goalX = 0f; goalY = 0f; wake.trySend(Unit) }
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    override fun onSensorChanged(e: SensorEvent) {
        if (!on) return
        // le « haut » du monde, vu du téléphone
        val gx: Float; val gy: Float; val gz: Float
        if (e.sensor.type == Sensor.TYPE_GRAVITY) { gx = e.values[0]; gy = e.values[1]; gz = e.values[2] }
        else { SensorManager.getRotationMatrixFromVector(matrix, e.values); gx = matrix[6]; gy = matrix[7]; gz = matrix[8] }
        val len = sqrt(gx * gx + gy * gy + gz * gz)
        if (len < 1e-3f) return
        // … puis vu de l'écran, qui peut être tourné
        val ux: Float; val uy: Float
        when (display?.rotation) {
            Surface.ROTATION_90 -> { ux = -gy; uy = gx }
            Surface.ROTATION_180 -> { ux = -gx; uy = -gy }
            Surface.ROTATION_270 -> { ux = gy; uy = -gx }
            else -> { ux = gx; uy = gy }
        }
        val a = asin((ux / len).coerceIn(-1f, 1f)); val b = atan2(uy, gz)
        val dt = (e.timestamp - stamp) / 1e9f
        if (stamp == 0L || dt > 1f || dt < 0f) { restA = a; restB = b; stamp = e.timestamp; return }
        stamp = e.timestamp
        val k = 1f - exp(-dt / REST_S)
        restA += (a - restA) * k; restB = turn(restB + turn(b - restB) * k)
        goalX = tanh((a - restA) / FULL); goalY = -tanh(turn(b - restB) / FULL)
        if (abs(goalX - x.floatValue) > 0.012f || abs(goalY - y.floatValue) > 0.012f) wake.trySend(Unit)
    }

    private fun turn(r: Float): Float { val p = PI.toFloat(); return if (r > p) r - 2f * p else if (r < -p) r + 2f * p else r }

    /** Rejoint l'inclinaison en douceur ; dort dès qu'il n'y a plus rien à rattraper. */
    suspend fun follow() {
        for (go in wake) {
            var last = 0L
            while (true) {
                withFrameNanos { t ->
                    val k = if (last == 0L) 0.12f else 1f - exp(-((t - last) / 1e9f).coerceIn(0f, 0.1f) / SMOOTH_S)
                    last = t
                    x.floatValue += (goalX - x.floatValue) * k; y.floatValue += (goalY - y.floatValue) * k
                }
                if (abs(goalX - x.floatValue) < 0.003f && abs(goalY - y.floatValue) < 0.003f) break
            }
        }
    }

    private const val PERIOD_US = 25_000
    private const val REST_S = 4.5f                         // retour au repos quand on garde le téléphone penché
    private const val SMOOTH_S = 0.11f
    private val FULL = (15f * PI / 180f).toFloat()          // à cet angle, on est aux trois quarts de la course
}

/** Cet écran a du relief : le capteur tourne tant qu'il est affiché. */
@Composable
internal fun UseTilt() {
    DisposableEffect(Unit) { Tilt.users.intValue++; onDispose { Tilt.users.intValue-- } }
}

/** Une seule fois, à la racine de l'appli : allume le capteur quand un écran s'en sert, et seulement s'il a le droit de bouger. */
@Composable
internal fun TiltHost() {
    val context = LocalContext.current.applicationContext
    val owner = LocalLifecycleOwner.current
    remember { Tilt.find(context) }
    if (!Tilt.able) return
    var shown by remember { mutableStateOf(false) }
    var calm by remember { mutableStateOf(resting(context)) }
    DisposableEffect(owner) {
        val watch = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) { calm = resting(context); shown = true } else if (e == Lifecycle.Event.ON_PAUSE) shown = false
        }
        val saver = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { calm = resting(context) } }
        owner.lifecycle.addObserver(watch)
        val filter = IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(saver, filter, Context.RECEIVER_NOT_EXPORTED) else context.registerReceiver(saver, filter)
        onDispose { owner.lifecycle.removeObserver(watch); context.unregisterReceiver(saver); Tilt.listen(false) }
    }
    val want = shown && !calm && Tilt.users.intValue > 0
    LaunchedEffect(want) { Tilt.listen(want) }
    LaunchedEffect(Unit) { Tilt.follow() }
}

/** Économie d'énergie, ou animations coupées dans les réglages du téléphone. */
internal fun resting(c: Context): Boolean =
    (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode ||
        Settings.Global.getFloat(c.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
