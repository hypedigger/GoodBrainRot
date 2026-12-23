package com.goodbrainrot.app.ui.fx

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Haptics
import com.goodbrainrot.app.ui.FramePacer
import com.goodbrainrot.app.ui.QuizTileContent
import com.goodbrainrot.app.ui.bleed
import com.goodbrainrot.app.ui.quizPaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// ===========================================================================
// La fête : images (coffre, pièce et étoile calculées par scripts/make_celebration_art.py), mouvement, dessin.
// Les distances du monde sont en dp ; y monte à partir du sol ; z va de -1 (au fond) à 1 (devant).
// ===========================================================================

private const val LIDS = 11
/** Coffre dans son image : largeur du dessin, hauteur du sol, bouche (d'où tout sort), en fraction de la largeur / hauteur. */
private const val ART_H = 1.10f
private const val ART_FLOOR = 0.835f
private const val ART_MOUTH = 0.545f

/** Images de la fête : chargées hors du fil de l'interface, gardées seulement le temps d'une fête. */
internal class PartyArt(val lids: List<Bitmap>, val front: Bitmap?, val coin: Bitmap, val star: Bitmap, val blur: Bitmap) {
    companion object {
        private val LID_RES = intArrayOf(
            R.drawable.fx_chest_0, R.drawable.fx_chest_1, R.drawable.fx_chest_2, R.drawable.fx_chest_3, R.drawable.fx_chest_4, R.drawable.fx_chest_5,
            R.drawable.fx_chest_6, R.drawable.fx_chest_7, R.drawable.fx_chest_8, R.drawable.fx_chest_9, R.drawable.fx_chest_10
        )
        @Volatile private var ready: PartyArt? = null

        /** [chest] : avec le coffre. Appelé d'avance par les écrans de fin : la fête part sans attendre. */
        suspend fun load(context: Context, chest: Boolean): PartyArt = ready?.takeIf { !chest || it.lids.isNotEmpty() } ?: withContext(Dispatchers.Default) {
            val small = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
            fun pic(res: Int): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.resources, res)) { d, _, _ -> if (small) d.setTargetSampleSize(2) }
            PartyArt(
                if (chest) LID_RES.map(::pic) else emptyList(), if (chest) pic(R.drawable.fx_chest_front) else null,
                pic(R.drawable.fx_coin), pic(R.drawable.fx_star), pic(R.drawable.fx_coin_blur)
            ).also { ready = it }
        }
        fun release() { ready = null }
    }
}

private fun ease(u: Float): Float { val v = u.coerceIn(0f, 1f); return v * v * (3f - 2f * v) }
private fun back(u: Float): Float { val v = u.coerceIn(0f, 1f) - 1f; return 1f + 2.6f * v * v * v + 1.6f * v * v }

private val SLIPS = intArrayOf(
    0xFFFF6B8B.toInt(), 0xFFFF9A3D.toInt(), 0xFFFFC421.toInt(), 0xFF3FCB7C.toInt(), 0xFF2FBDB4.toInt(), 0xFF4A97F5.toInt(), 0xFFA06BF0.toInt(), 0xFFFFFDF6.toInt()
)

/** Le mouvement et le dessin d'une fête : aucun objet créé pendant qu'elle tourne. */
private class PartySim(val s: Show, val art: PartyArt) {
    private val rnd = Random(s.seed * 7919L + 5)
    private fun r(a: Float, b: Float) = a + rnd.nextFloat() * (b - a)
    val size = s.size
    // --- moments (s)
    val open = if (s.chest) 0.50f else 0.02f
    val suck = if (s.chest) 1.22f else 0.86f            // les pièces partent vers la bourse
    val end = if (s.chest) size.secs else size.secs - 0.5f
    var t = 0f
    private var gone = 0f                               // effacement après un toucher
    // --- décor
    var dp = 1f; private var W = 0f; private var H = 0f
    private var cx = 0f; private var floor = 0f; private var chestW = 0f
    private var px = 0f; private var py = 0f; private var hasPurse = false
    val keeps = ArrayList<RectF>()

    // --- pièces ou étoiles
    private val n = size.coins
    private val x = FloatArray(n); private val y = FloatArray(n); private val z = FloatArray(n)
    private val vx = FloatArray(n); private val vy = FloatArray(n); private val vz = FloatArray(n)
    private val turn = FloatArray(n); private val vTurn = FloatArray(n)          // demi-tours sur elle-même
    private val roll = FloatArray(n); private val vRoll = FloatArray(n)
    private val born = FloatArray(n); private val rad = FloatArray(n)
    private val rest = FloatArray(n)                    // 1 : posée à plat
    private val goAt = FloatArray(n); private val inPurse = BooleanArray(n)
    private var landed = 0
    private val order = IntArray(n) { it }

    // --- papiers
    private val m = size.slips
    private val qx = FloatArray(m); private val qy = FloatArray(m); private val qvx = FloatArray(m); private val qvy = FloatArray(m)
    private val qa = FloatArray(m); private val qva = FloatArray(m); private val qf = FloatArray(m); private val qvf = FloatArray(m)
    private val qs = FloatArray(m); private val qAt = FloatArray(m); private val qc = IntArray(m)

    // --- étincelles
    private val k = size.sparks * 2 + 24
    private val ex = FloatArray(k); private val ey = FloatArray(k); private val evx = FloatArray(k); private val evy = FloatArray(k)
    private val el = FloatArray(k); private val eMax = FloatArray(k); private val es = FloatArray(k)
    private var eNext = 0

    // --- grosses pièces floues qui passent tout près
    private val f = if (!s.coins) 0 else when (size) { Party.HUGE -> 4; Party.BIG -> 2; else -> 0 }
    private val fx = FloatArray(f); private val fv = FloatArray(f); private val fh = FloatArray(f); private val fs = FloatArray(f)

    private var fell = false; private var opened = false; private var offered = false
    private var lastTick = -1f
    private var ready = false

    private var asked = 0
    /** La place sur l'écran, relue de temps en temps (les cartes de l'écran de fin peuvent encore bouger). */
    fun layout(w: Float, h: Float, density: Float, ox: Float, oy: Float) {
        if (ready && w == W && h == H && ++asked % 8 != 0) return
        dp = density; W = w; H = h
        val st = Celebration.stage
        val sl = if (st != null) st.left - ox else 0f; val sr = if (st != null) st.right - ox else w
        val stTop = if (st != null) st.top - oy else h * 0.25f; val sb = if (st != null) st.bottom - oy else h * 0.75f
        // le couvercle ouvert peut dépasser un peu au-dessus de la place, jamais sur un bouton
        chestW = min(size.chest * dp * (if (min(w, h) / dp >= 600f) 1.75f else 1f), max(min((sr - sl) * 0.86f, (sb - stTop) * 1.30f), 132f * dp))
        cx = (sl + sr) / 2f
        val tall = chestW * ART_H * 0.70f
        floor = min(sb - 8f * dp, (stTop + sb) / 2f + tall * 0.55f)
        if (!s.chest) { cx = if (st != null) cx else w / 2f; floor = (if (st != null) (stTop + sb) / 2f else h * 0.42f) + 40f * dp }
        val p = Celebration.purse.takeIf { s.coins }
        hasPurse = p != null
        if (p != null) { px = p.x - ox; py = p.y - oy }
        keeps.clear()
        for (b in Celebration.keeps.values) if (b.width > 1f && b.height > 1f) keeps.add(RectF(b.left - ox, b.top - oy, b.right - ox, b.bottom - oy))
        if (!ready) { ready = true; seed() }
    }

    private fun seed() {
        val mouth = if (s.chest) chestW / dp * ART_H * (ART_FLOOR - ART_MOUTH) else 40f
        val wide = if (s.chest) chestW / dp * 0.24f else 16f
        for (i in 0 until n) {
            val u = (i + 0.5f) / n * 2f - 1f
            x[i] = r(-wide, wide); y[i] = mouth; z[i] = 0f
            val a = u * 0.92f + r(-0.12f, 0.12f)
            val v = r(560f, 930f) * size.push * (if (s.chest) 1f else 0.86f)
            vx[i] = sin(a) * v * (if (W > H) 0.72f else 0.42f); vy[i] = cos(a * 0.7f) * v; vz[i] = r(-0.55f, 1.05f)
            turn[i] = rnd.nextFloat(); vTurn[i] = r(1.6f, 4.6f) * (if (rnd.nextBoolean()) 1f else -1f)
            roll[i] = r(-40f, 40f); vRoll[i] = r(-190f, 190f)
            born[i] = open + 0.06f + (if (s.chest) 0.34f else 0.10f) * ((i * 7) % n) / n
            rad[i] = r(10.5f, 14f) * (if (s.coins) 1f else r(0.7f, 1.35f)) * (0.8f + 0.2f * size.push)
            goAt[i] = suck + (end - 0.52f - suck) * ((i * 5) % n) / n
        }
        for (i in 0 until m) {
            // deux tiers sortent avec les pièces, le reste vient des deux côtés du bas (grandes fêtes)
            val side = size >= Party.BIG && i % 3 == 0
            if (side) {
                val left = i % 2 == 0
                qx[i] = if (left) -8f else W / dp + 8f; qy[i] = H / dp * r(0.55f, 0.85f)
                qvx[i] = r(220f, 640f) * (if (left) 1f else -1f); qvy[i] = -r(420f, 900f); qAt[i] = open + r(0f, 0.18f)
            } else {
                val a = r(-1.15f, 1.15f); val v = r(300f, 1050f) * size.push
                qx[i] = cx / dp + r(-wide, wide); qy[i] = floor / dp - mouth
                qvx[i] = sin(a) * v; qvy[i] = -cos(a) * v; qAt[i] = open + r(0f, 0.16f)
            }
            qa[i] = r(0f, 360f); qva[i] = r(-320f, 320f); qf[i] = r(0f, 6.28f); qvf[i] = r(6f, 15f)
            qs[i] = r(3.6f, 6.8f); qc[i] = SLIPS[rnd.nextInt(SLIPS.size)]
        }
        for (i in 0 until f) {
            fx[i] = if (i % 2 == 0) r(0.02f, 0.16f) else r(0.84f, 0.98f); fv[i] = r(1.5f, 2.1f); fh[i] = r(0.02f, 0.22f); fs[i] = r(34f, 50f)
        }
    }

    private fun spark(xx: Float, yy: Float, a: Float, v: Float, life: Float, sz: Float) {
        val j = eNext; eNext = (eNext + 1) % k
        ex[j] = xx; ey[j] = yy; evx[j] = cos(a) * v; evy[j] = sin(a) * v; el[j] = life; eMax[j] = life; es[j] = sz
    }
    private fun ring(xx: Float, yy: Float, c: Int, v0: Float, v1: Float) { for (i in 0 until c) spark(xx, yy, r(0f, 6.283f), r(v0, v1), r(0.35f, 0.8f), r(3.5f, 8f)) }

    /** Position à l'écran d'une pièce (px). */
    private fun sx(i: Int) = cx + x[i] * dp * (1f + 0.22f * z[i])
    private fun sy(i: Int) = floor + (z[i] * 17f + 4f) * dp - y[i] * dp * (1f + 0.22f * z[i])

    /** Avance de [dt] secondes ; faux quand c'est fini. */
    fun step(dt: Float): Boolean {
        if (s.skipped) { gone += dt; if (gone > 0.18f) return false }
        var left = dt
        while (left > 0f) { val h = min(left, 1f / 120f); tick(h); left -= h }
        return t < end + 0.12f
    }

    private fun tick(h: Float) {
        t += h
        if (s.chest && !fell && t > 0.20f) {
            fell = true; Haptics.party(0)
            for (i in 0 until 8) spark(cx + r(-0.36f, 0.36f) * chestW, floor, if (i % 2 == 0) r(-0.5f, -0.1f) else r(3.24f, 3.64f), r(60f, 170f) * dp, r(0.25f, 0.45f), r(3f, 5f))
        }
        if (!opened && t > open + 0.04f) {
            opened = true; Haptics.party(1 + size.ordinal)
            val my = if (s.chest) floor - chestW * ART_H * (ART_FLOOR - ART_MOUTH) else floor - 40f * dp
            for (i in 0 until size.sparks) spark(cx + r(-0.2f, 0.2f) * (if (s.chest) chestW else 40f * dp), my, r(-2.9f, -0.24f), r(160f, 620f) * size.push * dp, r(0.45f, 1.05f), r(4f, 10f))
        }
        for (i in 0 until n) if (t > born[i] && !inPurse[i]) {
            if (s.coins && hasPurse && t > goAt[i]) {
                if (t > goAt[i] + FLY) {
                    inPurse[i] = true; landed++
                    s.landed.floatValue = max(s.landed.floatValue, landed / n.toFloat())
                    if (i % 3 == 0) for (q in 0 until 2) spark(px + r(-9f, 9f) * dp, py, r(-2.8f, -0.3f), r(60f, 170f) * dp, r(0.25f, 0.45f), r(3f, 5.5f))
                    if (t - lastTick > 0.085f) { lastTick = t; Haptics.party(-1) }
                } else { turn[i] += 5f * h; rest[i] = max(0f, rest[i] - 7f * h) }
                continue
            }
            vy[i] -= G * h
            x[i] += vx[i] * h; y[i] += vy[i] * h; z[i] = (z[i] + vz[i] * h).coerceIn(-1f, 1f)
            turn[i] += vTurn[i] * h; roll[i] += vRoll[i] * h
            if (y[i] <= 0f && vy[i] < 0f) {
                // la pièce est lourde : elle rebondit peu, et perd de l'élan à chaque fois
                y[i] = 0f
                val hit = -vy[i]
                if (hit > 95f) {
                    vy[i] = hit * (if (s.coins) 0.40f else 0.52f); vx[i] *= 0.62f; vz[i] *= 0.5f; vTurn[i] *= 0.72f; vRoll[i] *= 0.55f
                    if (hit > 420f && t - lastTick > 0.07f) { lastTick = t; Haptics.party(-1) }
                } else { vy[i] = 0f; rest[i] = min(1f, rest[i] + 9f * h); val d = exp(-6f * h); vx[i] *= d; vz[i] *= d; vTurn[i] *= d; vRoll[i] *= d }
            }
        }
        for (i in 0 until m) if (t > qAt[i]) {
            val drag = exp(-(if (qvy[i] < 0f) 2.7f else 3.4f) * h)
            qvx[i] *= drag; qvy[i] = qvy[i] * drag + 620f * h
            qx[i] += (qvx[i] + sin(t * 5f + i) * 34f) * h; qy[i] += qvy[i] * h; qa[i] += qva[i] * h; qf[i] += qvf[i] * h
        }
        for (i in 0 until k) if (el[i] > 0f) {
            el[i] -= h; val d = exp(-2.6f * h); evx[i] *= d; evy[i] = evy[i] * d + 330f * dp * h; ex[i] += evx[i] * h; ey[i] += evy[i] * h
        }
        // tout est dans la bourse : la carte de ce qu'on vient de gagner s'allume
        if (!offered && s.coins && landed == n) { offered = true; Celebration.card?.let { c -> cardAt = t; cardX = c.x; cardY = c.y } }
    }
    private var cardAt = -1f; private var cardX = 0f; private var cardY = 0f

    // ------------------------------------------------------------------ dessin
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 100f, intArrayOf(0xFFFFFBE6.toInt(), 0xD9FFE58A.toInt(), 0x59FFB93C, 0x00FF9A1E), floatArrayOf(0f, 0.22f, 0.55f, 1f), Shader.TileMode.CLAMP)
    }
    private val dusk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 100f, intArrayOf(0xB8402046.toInt(), 0x8C3A2050.toInt(), 0x40302050, 0x00302050), floatArrayOf(0f, 0.42f, 0.74f, 1f), Shader.TileMode.CLAMP)
    }
    private val ray = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 100f, intArrayOf(0xCCFFF3B8.toInt(), 0x73FFD968, 0x00FFC040), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        blendMode = BlendMode.SCREEN
    }
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 100f, intArrayOf(0x8C2A1230.toInt(), 0x4D2A1230, 0x002A1230), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
    }
    private val flat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val src = android.graphics.Rect(); private val dst = RectF()
    private val rays = Path().apply {
        for (i in 0 until 11) {
            val a = i * 6.2831855f / 11f; val w = if (i % 2 == 0) 0.13f else 0.075f
            moveTo(0f, 0f); lineTo(100f * cos(a - w), 100f * sin(a - w)); lineTo(100f * cos(a + w), 100f * sin(a + w)); close()
        }
    }
    private val glint = Path().apply {
        moveTo(0f, -1f); quadTo(0.10f, -0.10f, 1f, 0f); quadTo(0.10f, 0.10f, 0f, 1f); quadTo(-0.10f, 0.10f, -1f, 0f); quadTo(-0.10f, -0.10f, 0f, -1f); close()
    }
    private val hole = Path()

    private fun Canvas.disc(p: Paint, x: Float, y: Float, rx: Float, ry: Float, a: Float) {
        if (a <= 0.004f || rx <= 0f) return
        p.alpha = (a.coerceIn(0f, 1f) * 255f).toInt()
        save(); translate(x, y); scale(rx / 100f, ry / 100f); drawCircle(0f, 0f, 100f, p); restore()
    }

    private fun Canvas.sprite(sheet: Bitmap, x: Float, y: Float, r: Float, half: Float, rot: Float, a: Float) {
        val c = sheet.width / 4
        val i = (((half - kotlin.math.floor(half)) * 16f).toInt()).coerceIn(0, 15)
        src.set(i % 4 * c, i / 4 * c, i % 4 * c + c, i / 4 * c + c)
        paint.alpha = (a.coerceIn(0f, 1f) * 255f).toInt()
        save(); translate(x, y); rotate(rot); dst.set(-r, -r, r, r); drawBitmap(sheet, src, dst, paint); restore()
    }

    /** L'image du coffre à cet instant : fermée, en train de s'ouvrir, ouverte. */
    private fun lid(): Int = (back((t - open) / 0.26f) * (LIDS - 1)).toInt().coerceIn(0, LIDS - 1)

    fun draw(c: Canvas) {
        if (!ready) return
        val fade = (1f - gone / 0.18f).coerceIn(0f, 1f)
        val out = ease((t - (end - 0.30f)) / 0.30f)             // la fin : le coffre s'en va, la lumière baisse
        val lit = ease((t - open) / 0.16f) * (1f - out) * fade
        val here = (if (s.chest) ease(t / 0.18f) else ease(t / 0.10f)) * (1f - out) * fade
        val base = if (s.chest) chestW else 118f * dp * size.push
        val my = if (s.chest) floor - chestW * ART_H * (ART_FLOOR - ART_MOUTH) else floor - 40f * dp
        c.save()
        for (b in keeps) { hole.rewind(); hole.addRoundRect(b, b.height() / 2f, b.height() / 2f, Path.Direction.CW); c.clipOutPath(hole) }

        // la pénombre autour du coffre : la lumière se voit, même sur un décor clair
        if (s.chest) c.disc(dusk, cx, my + base * 0.06f, base * 1.32f, base * 1.12f, here * 0.92f)
        // les rayons et la lueur derrière
        if (lit > 0f) {
            val g = base * (1.05f + 0.05f * sin(t * 11f)) * (0.55f + 0.45f * back((t - open) / 0.35f))
            ray.alpha = (lit * 225).toInt()
            c.save(); c.translate(cx, my); c.rotate(t * 24f); c.scale(g * 1.18f / 100f, g * 1.18f / 100f); c.drawPath(rays, ray); c.restore()
            c.disc(glow, cx, my, g * 0.62f, g * 0.55f, lit * (if (s.chest) 0.85f else 0.35f))
        }
        if (s.chest) chest(c, out, fade)
        // l'éclair doux de l'ouverture
        val fl = 1f - (t - open - 0.02f) / 0.30f
        if (t > open && fl > 0f) c.disc(glow, cx, my, base * (1.5f - 0.5f * fl), base * (1.4f - 0.5f * fl), fl * fl * (if (s.chest) 0.8f else 0.6f) * fade)

        slips(c, fade)
        coins(c, fade)
        // la carte de ce qui vient d'être gagné
        if (cardAt >= 0f) {
            val u = (t - cardAt) / 0.5f
            if (u < 1f) c.disc(glow, cardX - offX, cardY - offY, 150f * dp * (0.4f + 0.6f * ease(u)), 74f * dp * (0.4f + 0.6f * ease(u)), (1f - u) * 0.7f * fade)
        }
        for (i in 0 until k) if (el[i] > 0f) {
            val u = el[i] / eMax[i]; val r = es[i] * dp * (0.35f + 0.65f * u)
            c.disc(glow, ex[i], ey[i], r * 1.5f, r * 1.5f, u * 0.75f * fade)
            flat.color = 0xFFFFFDF0.toInt(); flat.alpha = (min(1f, u * 1.6f) * 255f * fade).toInt()
            c.save(); c.translate(ex[i], ey[i]); c.rotate(i * 31f + t * 90f); c.scale(r, r); c.drawPath(glint, flat); c.restore()
        }
        // tout près de l'œil : de grosses pièces floues
        for (i in 0 until f) {
            val u = (t - open - 0.05f - i * 0.07f) / 1.15f
            if (u <= 0f || u >= 1f) continue
            val yy = H * (1.12f - fv[i] * u * (1.75f - 1.55f * u) + fh[i])
            c.sprite4(art.blur, fx[i] * W + (if (i % 2 == 0) 1f else -1f) * u * 46f * dp, yy, fs[i] * dp, u * 1.6f + i * 0.3f, 24f * i + u * 80f, 0.92f * fade)
        }
        c.restore()
    }
    var offX = 0f; var offY = 0f

    private fun Canvas.sprite4(sheet: Bitmap, x: Float, y: Float, r: Float, half: Float, rot: Float, a: Float) {
        val c = sheet.width / 4; val i = (((half - kotlin.math.floor(half)) * 4f).toInt()).coerceIn(0, 3)
        src.set(i * c, 0, i * c + c, c); paint.alpha = (a.coerceIn(0f, 1f) * 255f).toInt()
        save(); translate(x, y); rotate(rot); dst.set(-r, -r, r, r); drawBitmap(sheet, src, dst, paint); restore()
    }

    /** Déformation du coffre : écrasé en touchant le sol, tremblant avant de s'ouvrir, étiré quand il s'ouvre. */
    private fun pose(c: Canvas, out: Float) {
        val fall = (t / 0.20f).coerceAtMost(1f)
        val drop = (1f - fall * fall) * 300f * dp
        val land = t - 0.20f
        var sq = if (land > 0f) 0.16f * exp(-land * 11f) * cos(land * 30f) else -0.07f * fall
        val op = t - open
        if (op > 0f) sq -= 0.15f * exp(-op * 9f) * cos(op * 26f)
        val shake = if (land > 0.08f && op < 0f) (land - 0.08f) / 0.22f else 0f
        c.translate(cx + sin(t * 92f) * shake * 2.4f * dp, floor - drop)
        c.rotate(sin(t * 71f) * shake * 2.6f)
        val k = 1f - 0.92f * out * out
        c.scale((1f + sq * 0.7f) * k, (1f - sq) * k)
    }

    private fun chest(c: Canvas, out: Float, fade: Float) {
        val fall = (t / 0.20f).coerceAtMost(1f)
        c.disc(shade, cx + chestW * 0.02f, floor - 1f * dp, chestW * 0.50f * (0.6f + 0.4f * fall) * (1f - out), chestW * 0.085f * (1f - out), fall * fall * fade)
        val h = chestW * ART_H
        dst.set(-chestW / 2f, -h * ART_FLOOR, chestW / 2f, h * (1f - ART_FLOOR))
        paint.alpha = (255f * fade * (1f - out * out)).toInt()
        c.save(); pose(c, out)
        c.drawBitmap(art.lids[lid()], null, dst, paint)
        c.restore()
        // les pièces qui sortent : derrière la façade du coffre
        for (i in 0 until n) if (t > born[i] && t < born[i] + 0.10f) coin(c, i, fade)
        dst.set(-chestW / 2f, -h * ART_FLOOR, chestW / 2f, h * (1f - ART_FLOOR))
        paint.alpha = (255f * fade * (1f - out * out)).toInt()
        art.front?.let { c.save(); pose(c, out); c.drawBitmap(it, null, dst, paint); c.restore() }
    }

    private fun coins(c: Canvas, fade: Float) {
        // de la plus lointaine à la plus proche
        for (a in 1 until n) { var b = a; while (b > 0 && z[order[b - 1]] > z[order[b]]) { val q = order[b]; order[b] = order[b - 1]; order[b - 1] = q; b-- } }
        for (i in order) if (t > born[i] && !inPurse[i] && y[i] < 90f && !(s.coins && hasPurse && t > goAt[i])) {
            val near = 1f - y[i] / 90f; val r = rad[i] * dp * (1f + 0.22f * z[i])
            if (s.chest) c.disc(shade, sx(i), floor + (z[i] * 17f + 4f) * dp + r * 0.28f, r * (1.35f - 0.3f * near), r * 0.36f, near * near * 0.8f * fade)
        }
        for (i in order) if (t > born[i] + (if (s.chest) 0.10f else 0f) && !inPurse[i]) coin(c, i, fade)
    }

    private fun coin(c: Canvas, i: Int, fade: Float) {
        var xx = sx(i); var yy = sy(i); var r = rad[i] * dp * (1f + 0.22f * z[i]) * 1.12f
        var a = fade
        if (s.coins && hasPurse && t > goAt[i]) {
            // happée par la bourse : elle prend son élan, passe par le haut, et rapetisse en arrivant
            val u = ((t - goAt[i]) / FLY).coerceIn(0f, 1f); val e = u * u * (2.2f - 1.2f * u)
            val mx = (xx + px) / 2f + (if (i % 2 == 0) 1f else -1f) * 34f * dp; val my = min(yy, py) - 46f * dp
            val q = 1f - e
            xx = q * q * xx + 2f * q * e * mx + e * e * px; yy = q * q * yy + 2f * q * e * my + e * e * py
            r *= 1f + 0.25f * sin(u * PI.toFloat()) - 0.42f * e
        } else if (!s.coins || !hasPurse) a *= 1f - ease((t - (end - 0.45f) + (i % 5) * 0.04f) / 0.32f)
        if (a <= 0.01f) return
        if (s.coins) {
            // posée : elle s'allonge sur le sol, vue presque par la tranche
            val w = rest[i]; val half = turn[i] * (1f - w) + (kotlin.math.floor(turn[i]) + 0.405f) * w
            val flatRoll = 90f + (i % 5 - 2) * 3f
            c.sprite(art.coin, xx, yy - r * (1f - 0.72f * w), r, half, roll[i] * (1f - w) + flatRoll * w, a)
        } else c.sprite(art.star, xx, yy - r, r, turn[i] * 0.5f, roll[i] * 0.5f, a)
    }

    private fun slips(c: Canvas, fade: Float) {
        for (i in 0 until m) {
            val a = t - qAt[i]
            if (a <= 0f) continue
            val al = fade * (1f - ease((t - (end - 0.55f)) / 0.60f))
            if (al <= 0.01f) return
            val fl = cos(qf[i]); val w = qs[i] * dp
            flat.color = qc[i]
            // le papier s'assombrit un peu quand il se tourne : il a deux faces
            if (fl < 0f) { val q = qc[i]; flat.color = android.graphics.Color.rgb((q shr 16 and 255) * 4 / 5, (q shr 8 and 255) * 4 / 5, (q and 255) * 4 / 5) }
            flat.alpha = (255f * al).toInt()
            c.save(); c.translate(qx[i] * dp, qy[i] * dp); c.rotate(qa[i]); c.scale(1f, max(abs(fl), 0.12f))
            if (i % 4 == 0) c.drawCircle(0f, 0f, w * 0.72f, flat) else c.drawRoundRect(-w, -w * 0.56f, w, w * 0.56f, w * 0.2f, w * 0.2f, flat)
            c.restore()
        }
    }

    /** Un autocollant neuf : il sort du coffre, se montre, puis part vers sa carte. out = x, y, échelle, rotation. */
    fun sticker(i: Int, count: Int, out: FloatArray) {
        val a = t - open - 0.14f - i * 0.09f
        val my = floor - chestW * ART_H * (ART_FLOOR - ART_MOUTH)
        val topX = cx + (i - (count - 1) / 2f) * 74f * dp; val topY = max(my - chestW * 0.42f - 26f * dp, 64f * dp)   // (jamais coupé en haut d'un téléphone couché)
        val u = back(a / 0.42f)
        var xx = cx + (topX - cx) * u; var yy = my + (topY - my) * u; var k = if (a <= 0f) 0f else 0.15f + 0.85f * u.coerceAtLeast(0f)
        val go = ease((t - (end - 0.62f) - i * 0.05f) / 0.40f); val c = Celebration.card
        if (go > 0f && c != null) { xx += (c.x - offX - xx) * go; yy += (c.y - offY - yy) * go - sin(go * PI.toFloat()) * 40f * dp; k *= 1f - 0.62f * go }
        if (go >= 1f) k = 0f
        out[0] = xx; out[1] = yy; out[2] = k * (1f - gone / 0.18f).coerceIn(0f, 1f); out[3] = (i - (count - 1) / 2f) * 8f + sin(t * 6f + i) * 4f + (1f - u) * 200f
    }

    companion object { const val G = 2350f; const val FLY = 0.40f }
}

@Composable
internal fun PartyLayer(s: Show) {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    var tick by remember { mutableLongStateOf(0L) }
    val sim = remember { arrayOfNulls<PartySim>(1) }
    val origin = remember { FloatArray(2) }
    LaunchedEffect(s) {
        FramePacer.hold()             // (deux secondes qui se regardent sans toucher : pleine cadence, puis la cadence d'avant)
        try {
            val sm = PartySim(s, PartyArt.load(context.applicationContext, s.chest)); sim[0] = sm
            var last = withFrameNanos { it }
            var go = true
            while (go) withFrameNanos { now ->
                val dt = ((now - last) / 1e9f).coerceIn(0f, 0.05f); last = now
                go = sm.step(dt); tick = now
            }
        } finally {
            FramePacer.release()
            PartyArt.release()
            Celebration.finish(s)
        }
    }
    Box(
        Modifier.bleed().fillMaxSize()
            .onGloballyPositioned { val p = it.positionInRoot(); origin[0] = p.x; origin[1] = p.y }
            .drawBehind {
                tick
                val sm = sim[0] ?: return@drawBehind
                sm.offX = origin[0]; sm.offY = origin[1]
                sm.layout(size.width, size.height, density, origin[0], origin[1])
                drawIntoCanvas { sm.draw(it.nativeCanvas) }
            }
    ) {
        val shown = s.stickers.take(3)
        shown.forEachIndexed { i, item ->
            val at = remember { FloatArray(4) }
            Box(
                Modifier.size(78.dp)
                    .graphicsLayer {
                        tick
                        val sm = sim[0]
                        if (sm == null) { alpha = 0f; return@graphicsLayer }
                        sm.sticker(i, shown.size, at)
                        translationX = at[0] - size.width / 2f; translationY = at[1] - size.height / 2f
                        scaleX = at[2]; scaleY = at[2]; rotationZ = at[3]; alpha = if (at[2] <= 0.01f) 0f else 1f
                    }
                    .quizPaper(i * 5 + 2, 18.dp, lift = 6.dp).padding(6.dp)
            ) { QuizTileContent(item, Modifier.fillMaxSize()) }
        }
    }
}
