package com.goodbrainrot.app.ui.house

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.goodbrainrot.app.Settings
import com.goodbrainrot.app.ui.VEHICLES
import com.goodbrainrot.app.ui.clay.Toy
import com.goodbrainrot.app.ui.clay.ToyDraw
import com.goodbrainrot.app.ui.clay.ToySink
import com.goodbrainrot.app.ui.clay.glow
import com.goodbrainrot.app.ui.hueShift
import com.goodbrainrot.app.ui.kart.KMesh
import com.goodbrainrot.app.ui.kart.KWheel
import com.goodbrainrot.app.ui.kart.KartModels
import com.goodbrainrot.app.ui.kart.fine
import com.goodbrainrot.app.ui.mascot.MascotMesh
import com.goodbrainrot.app.ui.vroumOwnsVehicle
import com.goodbrainrot.app.ui.vroumPaintOf
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.sin

/**
 * Le bolide de Vroum que l'enfant conduit en ce moment, exposé dans son garage à ses couleurs (les formes du Grand Prix, dans la
 * matière de la maison). Chaque toucher montre le suivant de ceux qu'il a gagnés ; son choix pour la course ne change pas.
 */
internal object HouseKart {
    private class Shown(val body: Toy, val wheel: Toy, val wheels: List<KWheel>, val bodyPal: FloatArray, val wheelPal: FloatArray)
    private val made = ConcurrentHashMap<String, Shown>(); private val asked = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var at = -1; @Volatile private var before: Shown? = null

    private fun mine(): List<Int> = VEHICLES.indices.filter { vroumOwnsVehicle(it, Settings.vroumOwned.value) }
    fun next() { val l = mine(); if (l.isEmpty()) return; val i = l.indexOf(current()); at = l[(i + 1) % l.size] }
    private fun current(): Int { val v = if (at >= 0) at else Settings.vroumVehicle.intValue; return v.coerceIn(0, VEHICLES.lastIndex) }

    private fun shown(): Shown? {
        val v = current(); val c = hueShift(Color(0xFF000000 or KartModels.BASE[v].toLong()), vroumPaintOf(v, Settings.vroumLook.value).hue).toArgb() and 0xFFFFFF; val name = "w_kart_${v}_$c"
        made[name]?.let { before = it; return it }
        if (asked.add(name)) Thread({ try { val m = fine(0.62f) { KartModels.build(v, KartModels.driverOf(v, 0), c) }; val b = clay(m.body); val w = clay(m.wheel); made[name] = Shown(Toy("${name}_b") { b.first }, Toy("${name}_w") { w.first }, m.wheels, b.second, w.second) } catch (e: Throwable) { android.util.Log.w("House", "kart $v", e) } }, "house-kart").apply { isDaemon = true; priority = Thread.NORM_PRIORITY - 1; start() }
        return before
    }
    /** Le maillage d'un kart, et ses huit couleurs les plus présentes : toutes les autres prennent la plus proche. */
    internal fun clay(k: KMesh): Pair<MascotMesh, FloatArray> {
        val b = k.v.duplicate().order(java.nio.ByteOrder.nativeOrder()); val n = b.capacity() / KMesh.STRIDE; val v = FloatArray(n * MascotMesh.STRIDE); val code = IntArray(n); val many = HashMap<Int, Int>()
        for (i in 0 until n) { val o = i * KMesh.STRIDE; val q = i * MascotMesh.STRIDE; for (a in 0..2) { v[q + a] = b.getFloat(o + 4 * a); v[q + 3 + a] = b.get(o + 12 + a) / 127f }
            val gloss = b.get(o + 15).toInt(); val c = ((b.get(o + 16).toInt() and 255) shl 16) or ((b.get(o + 17).toInt() and 255) shl 8) or (b.get(o + 18).toInt() and 255) or (if (gloss < 0) 1 shl 24 else 0); v[q + 6] = (b.get(o + 19).toInt() and 255) / 255f; code[i] = c; many[c] = (many[c] ?: 0) + 1 }
        val top = many.entries.sortedByDescending { it.value }.take(8).map { it.key }
        fun far(a: Int, c: Int): Int { fun d(s: Int): Int { return (a shr s and 255) - (c shr s and 255) }
            return d(16) * d(16) + d(8) * d(8) + d(0) * d(0) + (if (a shr 24 != c shr 24) 9000 else 0) }
        val to = many.keys.associateWith { c -> top.indices.minByOrNull { far(top[it], c) }!! }
        for (i in 0 until n) { val m = to.getValue(code[i]); v[i * MascotMesh.STRIDE + 7] = (m + 8 * m).toFloat() }
        val x = k.i.duplicate(); x.position(0); val ix = ShortArray(k.count); x.get(ix)
        val pal = FloatArray(32); for (m in 0..7) { val c = top.getOrElse(m) { top.last() }; pal[m * 4] = (c shr 16 and 255) / 255f; pal[m * 4 + 1] = (c shr 8 and 255) / 255f; pal[m * 4 + 2] = (c and 255) / 255f; pal[m * 4 + 3] = if (c shr 24 != 0) glow(0.5f) else 0.42f }
        return MascotMesh(v, ix) to pal
    }

    fun draw(s: ToySink, g: ToyDraw, x: Float, y: Float, z: Float, yaw: Float, k: Float, pop: Float) {
        val q = shown() ?: return; if (pop < 0.05f) return
        g.at(x, y, z, yaw, k); g.toy(s, q.body, q.bodyPal); val c = cos(yaw); val n = sin(yaw)
        // (une roue de kart : rayon 1 et demi-largeur 1, son axe est x)
        for (w in q.wheels) { g.at(x + (w.x * c + w.z * n) * k, y + w.y * k, z + (w.z * c - w.x * n) * k, yaw, w.r * k); for (i in 0..2) g.m[i] *= w.w / w.r; g.toy(s, q.wheel, q.wheelPal) }
    }
}
