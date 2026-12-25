package com.goodbrainrot.app.ui.dino

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// Pelage, plumage et vêtements des compagnons : chaque morceau (corps, tête, gilet, bec…) est un champ de distance dont on
// tire une peau ; une fonction peint chaque sommet. Les poils sont ajoutés au dessin, en couches (voir ToyShaders, « COAT »).
// ===========================================================================

/** Ce qu'on pose sur un sommet : couleur, vernis, longueur du poil (0 nu … 1), et la rayure ([mark] > 0 : dedans, en unités).
 * Sur un vêtement, [mark] et [band] tracent ses deux garnitures (voir [Coat.trimA], [Coat.trimB]). */
internal class Dab {
    var r = 1f; var g = 1f; var b = 1f; var gloss = 0.08f; var fur = 0f; var mark = -1f; var band = -0.4f
    fun paint(c: Long, k: Float = 1f) { r = ((c shr 16) and 255) / 255f * k; g = ((c shr 8) and 255) / 255f * k; b = (c and 255) / 255f * k }
    fun mix(c: Long, t: Float) { val k = t.coerceIn(0f, 1f); r += (((c shr 16) and 255) / 255f - r) * k; g += (((c shr 8) and 255) / 255f - g) * k; b += ((c and 255) / 255f - b) * k }
}
internal fun interface Tone { fun Dab.at(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float) }

/** Ce qui porte un morceau : le corps souple, la tête (mâchoire et oreilles comprises), un seul os (son double à droite), ou ses propres boules ([Part.own]). */
internal enum class Hold { BODY, HEAD, BONE, SOFT }

/** Un morceau : son champ, sa boîte, sa maille. [head] : il est donné dans le repère de la tête, avant son grossissement ;
 * [ready] : sa peau, déjà faite (moustaches) ; [own] : les boules qui le portent ; [face] : le visage y est dessiné. */
internal class Part(val field: Field, val box: FloatArray, val h: Float, val hold: Hold, val bone: Int = 0, val head: Boolean = hold == Hold.HEAD, val furry: Boolean = false, val ready: Skin? = null, val own: List<Prim> = emptyList(), val face: Boolean = false, val tone: Tone)

/** Le pelage : [long] longueur du poil (unités), [fine] poils par unité, [lay] à quel point il est couché, [mark] couleur des rayures ;
 * [trimA], [trimB] : garnitures des vêtements. */
internal class Coat(val parts: List<Part>, val long: Float, val fine: Float, val lay: Float, val mark: Long, val trimA: Long = 0xFFFFFF, val trimB: Long = 0xFFFFFF)

/** Part de peau où le poil a sa place : ni sur les yeux, ni sur la bouche (dessinés à même la peau). */
internal fun Face.bare(x: Float, y: Float, z: Float): Float {
    val ax = abs(x); val dx = ax - eye[0]; val dy = y - eye[1]; val dz = z - eye[2]; val l = sqrt(axis[0] * axis[0] + axis[2] * axis[2])
    val ux = axis[2] / l; val uz = -axis[0] / l; val u = dx * ux + dz * uz; val out = dx * axis[0] + dy * axis[1] + dz * axis[2]
    val e = if (out < -0.10f) 9f else sqrt((u / eyeR[0]) * (u / eyeR[0]) + (dy / eyeR[1]) * (dy / eyeR[1]))
    var k = smooth(1.02f, 1.32f, e)
    if (z > mouth[0]) { val q = atan2(ax, z - mouth[0]) / mouth[3]; val my = y - mouth[1] - mouth[2] * min(q * q, 1.6f) - lip * exp(-q * q * 13f)
        val m = max(my - 0.004f, -my - open[0] * 0.75f) + max(0f, q - 1f) * 0.2f; k *= smooth(0.002f, 0.024f, m); if (lip > 0f && my > 0f && my < 0.075f) k *= smooth(0.006f, 0.022f, ax) }
    return k
}

/** Un trait qui s'affine, sur un plan (u, v) : positif dedans. */
internal fun stroke(u: Float, v: Float, au: Float, av: Float, bu: Float, bv: Float, r0: Float, r1: Float): Float {
    val x = bu - au; val y = bv - av; val h = (((u - au) * x + (v - av) * y) / (x * x + y * y)).coerceIn(0f, 1f); val px = u - au - h * x; val py = v - av - h * y
    return r0 + (r1 - r0) * h - sqrt(px * px + py * py)
}
/** Petite ondulation douce, sans hasard : casse les bords trop réguliers. */
internal fun wave(x: Float, y: Float, z: Float) = 0.5f * sin(x * 13f + 1.7f * sin(z * 9f)) + 0.3f * sin(y * 17f + z * 11f) + 0.2f * sin(z * 29f - x * 21f)
/** Pavé à bords ronds (demi-dimensions), pour le champ d'un sac. */
internal fun box(x: Float, y: Float, z: Float, hx: Float, hy: Float, hz: Float, r: Float): Float {
    val a = abs(x) - hx + r; val b = abs(y) - hy + r; val c = abs(z) - hz + r; val i = max(a, 0f); val j = max(b, 0f); val k = max(c, 0f)
    return sqrt(i * i + j * j + k * k) + min(max(a, max(b, c)), 0f) - r
}
