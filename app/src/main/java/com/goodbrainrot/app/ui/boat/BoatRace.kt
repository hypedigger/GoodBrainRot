package com.goodbrainrot.app.ui.boat

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

// ===========================================================================
// Turbo Bateau — la course : la grille, les feux, trois adversaires, le classement, les bonus et l'arrivée. Rien d'Android ici
// (voir BoatRaceTest). La simulation du bateau de l'enfant reste dans BoatWorld, qui recopie sa position dans [me] à chaque pas
// et applique ce que la course lui fait (poussée, savon, vague, turbo).
// ===========================================================================
internal class BoatRace(private val seed: Long = System.nanoTime()) {
    companion object {
        /** Durée des feux, et moment où chacun s'allume (secondes restantes). */
        const val START_T = 3.6f
        const val LAMP = 0.9f
        const val BOATS = 4
        /** Niveau de la toute première course d'un enfant. */
        const val FIRST_LEVEL = 2
        /** Bateaux trop proches : ils se poussent. */
        const val TOUCH = 2.0f
        private val TRAIL = floatArrayOf(0f, 0.045f, 0.10f)
        private val GRID_M = floatArrayOf(-8f, -13f, -18f, -23f)
        private val GRID_LAT = floatArrayOf(-3.2f, 3.2f, -3.2f, 3.2f)

        /** Feux allumés (0 à 3) quand il reste [left] secondes. */
        fun lamps(left: Float): Int = if (left <= 0f) 3 else (3 - (left / LAMP).toInt()).coerceIn(0, 3)
        /** Départ canon : appuyer quand le troisième feu s'allume (palier 3) ; au deuxième, un petit élan ; trop tôt, rien n'est perdu. */
        fun startBoost(left: Float): Int = when (lamps(left)) { 3 -> 3; 2 -> 1; else -> 0 }

        /** Trois allures au choix (facile, moyen, difficile) : chacune a sa plage de niveaux, et son niveau de départ. */
        val PACE_LOW = intArrayOf(0, 3, 6); val PACE_HIGH = intArrayOf(3, 6, BoatRival.LEVELS); val PACE_START = intArrayOf(1, 4, 7)

        /** Niveau de la prochaine course d'après la place et l'avance ou le retard ([gap] m sur le plus proche des autres), sans sortir de l'allure choisie. */
        fun nextLevel(level: Int, place: Int, gap: Float, pace: Int = -1): Int =
            (level + when (place) { 1 -> if (gap > 150f) 2 else 1; 2 -> 0; 3 -> -1; else -> -2 }).coerceIn(if (pace < 0) 0 else PACE_LOW[pace], if (pace < 0) BoatRival.LEVELS else PACE_HIGH[pace])
    }

    private var rnd = java.util.Random(seed)
    private var runs = 0
    val me = BoatRacer(1f)
    val rivals = Array(BOATS - 1) { BoatRival(it, BoatRival.STYLES[it], seed * 31 + it) }
    /** Les quatre bateaux ; l'enfant est le premier de la liste. */
    val all: Array<BoatRacer> = arrayOf(me, rivals[0], rivals[1], rivals[2])
    var level = FIRST_LEVEL
    var time = 0f; private set
    val laps: Int get() = BoatTrack.course.laps
    val total: Float get() = laps * BoatTrack.length

    /** Place de l'enfant (1 à 4), sans clignoter quand deux bateaux sont au coude à coude. */
    @Volatile var place = BOATS; private set
    private var placeNew = BOATS; private var placeT = 0f
    /** Place à l'arrivée, 0 pendant la course. */
    @Volatile var result = 0; private set
    /** Avance sur le deuxième si on gagne, retard sur le premier sinon (m). */
    var gap = 0f; private set

    val crateWait = FloatArray(BoatItems.MAX)
    val soapX = FloatArray(BoatItems.SOAP_MAX); val soapZ = FloatArray(BoatItems.SOAP_MAX); val soapT = FloatArray(BoatItems.SOAP_MAX); private val soapBy = IntArray(BoatItems.SOAP_MAX)
    private val soapM = FloatArray(BoatItems.SOAP_MAX); private val soapLat = FloatArray(BoatItems.SOAP_MAX)
    val waveM = FloatArray(BoatItems.WAVE_MAX); val waveLat = FloatArray(BoatItems.WAVE_MAX); val waveT = FloatArray(BoatItems.WAVE_MAX)
    private val waveV = FloatArray(BoatItems.WAVE_MAX); private val waveHit = IntArray(BoatItems.WAVE_MAX)

    /** Ce qui vient d'arriver, relu puis effacé par BoatWorld (sons, gerbes) : bits [EV_CRATE]… */
    var events = 0
    var evX = 0f; var evZ = 0f

    /** Remet tout le monde sur la grille ; l'enfant part dernier : tout est à doubler. */
    fun reset() {
        BoatItems.ensure(); runs++; rnd = java.util.Random(seed + runs * 7919L)
        val turn = rnd.nextInt(3); val spread = 1f - level / 14f
        for (k in rivals.indices) rivals[k].place(GRID_M[k], GRID_LAT[k], level, TRAIL[(k + turn) % 3] * spread)
        me.clear(GRID_M[BOATS - 1], GRID_LAT[BOATS - 1])
        time = 0f; place = BOATS; placeNew = BOATS; result = 0; gap = 0f; events = 0
        crateWait.fill(0f); soapT.fill(0f); waveT.fill(0f)
    }

    fun go() { for (r in rivals) r.go() }

    /** Un pas de course ; [me] vient d'être mis à jour. [started] : les feux sont passés. */
    fun step(dt: Float, clock: Float, started: Boolean) {
        if (!started) { for (r in rivals) r.pose(dt, clock); return }
        time += dt
        for (b in all) b.timers(dt)
        me.follow()
        for (r in rivals) r.step(dt, clock, this)
        contacts(dt)
        crates(dt); soap(dt); waves(dt)
        for (r in rivals) if (r.item != BoatItems.NONE && r.wantsItem(nearest(r, true), nearest(r, false))) use(r)
        ranking(dt)
        for (b in all) if (b.finish == 0f && b.dist >= total) b.finish = time
        if (result == 0 && me.finish > 0f) {
            result = 1 + rivals.count { it.finish > 0f && it.finish < me.finish }
            val others = rivals.map { it.dist }
            gap = if (result == 1) me.dist - others.max() else others.max() - me.dist
        }
    }

    /** Place d'un bateau d'après les arrivées, puis le chemin parcouru. */
    fun rankOf(b: BoatRacer): Int = 1 + all.count { it !== b && (if (b.finish > 0f) it.finish > 0f && it.finish < b.finish else it.finish > 0f || it.dist > b.dist) }

    private fun ranking(dt: Float) {
        val p = rankOf(me)
        if (p == place) { placeT = 0f; placeNew = p; return }
        if (p != placeNew) { placeNew = p; placeT = 0f }
        placeT += dt
        if (placeT > 0.22f || me.finish > 0f) { place = p; placeT = 0f }
    }

    /** Distance au bateau le plus proche devant ou derrière (m), 999 s'il n'y en a pas. */
    private fun nearest(b: BoatRacer, front: Boolean): Float {
        var d = 999f
        for (o in all) { if (o === b || o.finish > 0f) continue; val g = if (front) o.dist - b.dist else b.dist - o.dist; if (g > 0f && g < d) d = g }
        return d
    }

    /** La ligne d'un adversaire, corrigée par ce qu'il voit devant lui. */
    fun steer(r: BoatRival, line0: Float): Float {
        var line = line0; val m = BoatTrack.length
        if (r.item == BoatItems.NONE) for (k in 0 until BoatItems.n) {
            if (crateWait[k] > 0f) continue
            val f = ((BoatItems.cM[k] - r.idx * BoatTrack.STEP) % m + m) % m
            if (f in 8f..42f && k % BoatItems.PER == nearestCrate(line0)) { line = BoatItems.cLat[k]; break }
        }
        val lat = r.lateral()
        for (o in all) {
            if (o === r) continue
            val g = o.dist - r.dist
            if (g < 0.5f || g > 13f || o.speed > r.speed + 1.5f) continue
            val dl = o.lateral() - lat
            if (abs(dl) > 2.8f) continue
            // le gros pousse un peu puis déborde, les autres débordent tout de suite
            if (!r.style.pushy || g > 5f) line = o.lateral() + (if (dl > 0f) -3.4f else 3.4f)
        }
        for (k in 0 until BoatItems.SOAP_MAX) {
            if (soapT[k] <= 0f) continue
            val f = ((soapM[k] - r.idx * BoatTrack.STEP) % m + m) % m
            // (un débutant ne la voit pas toujours)
            if (f < 24f && abs(soapLat[k] - line) < 3.2f && (k * 7 + r.number * 3 + runs) % 10 < 4 + r.level / 2) line = soapLat[k] + (if (line > soapLat[k]) 3.8f else -3.8f)
        }
        return line
    }
    private fun nearestCrate(line: Float): Int = if (line < -2.6f) 0 else if (line > 2.6f) 2 else 1

    // --- on se bouscule : chacun s'écarte selon son poids, personne ne s'arrête
    private var touchWait = 0f
    private fun contacts(dt: Float) {
        touchWait -= dt
        for (i in 0 until BOATS) for (j in i + 1 until BOATS) {
            val a = all[i]; val b = all[j]
            var dx = b.x - a.x; var dz = b.z - a.z; val d2 = dx * dx + dz * dz
            if (d2 >= TOUCH * TOUCH) continue
            val d = sqrt(d2)
            if (d < 0.05f) { dx = -BoatTrack.tz[a.idx]; dz = BoatTrack.tx[a.idx] } else { dx /= d; dz /= d }
            val ma = a.mass * (if (a.shield > 0f) 2.5f else 1f); val mb = b.mass * (if (b.shield > 0f) 2.5f else 1f)
            val sa = mb / (ma + mb); val sb = 1f - sa; val deep = TOUCH - d
            val fix = min(deep, 5f * dt)
            a.x -= dx * fix * sa; a.z -= dz * fix * sa; b.x += dx * fix * sb; b.z += dz * fix * sb
            // petite poussée, surtout de côté : l'enfant garde toujours son élan
            val hit = 2.6f + 2f * deep
            if (abs(a.kx) + abs(a.kz) + abs(b.kx) + abs(b.kz) < 1.6f) {
                a.kx = -dx * hit * sa * 1.6f; a.kz = -dz * hit * sa * 1.6f; b.kx = dx * hit * sb * 1.6f; b.kz = dz * hit * sb * 1.6f
                if (i == 0 && touchWait <= 0f) { touchWait = 0.6f; events = events or EV_TOUCH; evX = (a.x + b.x) / 2f; evZ = (a.z + b.z) / 2f }
            }
        }
    }

    // --- caisses
    private fun crates(dt: Float) {
        for (k in 0 until BoatItems.n) {
            if (crateWait[k] > 0f) { crateWait[k] = max(0f, crateWait[k] - dt); continue }
            for (b in all) {
                val dx = BoatItems.cx[k] - b.x; val dz = BoatItems.cz[k] - b.z
                if (b.finish > 0f || dx * dx + dz * dz > BoatItems.CRATE_R * BoatItems.CRATE_R) continue
                crateWait[k] = BoatItems.CRATE_BACK
                if (b.item == BoatItems.NONE) { b.item = BoatItems.draw(rankOf(b), rnd.nextFloat()); b.itemWait = BoatItems.ROLL_T }
                if (b === me) { events = events or EV_CRATE; evX = BoatItems.cx[k]; evZ = BoatItems.cz[k] }
                break
            }
        }
    }

    /** Le bateau [b] se sert de sa réserve. Rend le bonus utilisé (0 : rien, ou la roulette tourne encore). */
    fun use(b: BoatRacer): Int {
        val it = b.item
        if (it == BoatItems.NONE || b.itemWait > 0f || b.finish > 0f) return BoatItems.NONE
        b.item = BoatItems.NONE
        when (it) {
            BoatItems.FAN -> { b.fan = BoatItems.FAN_T; if (b is BoatRival) b.push(1f, BoatItems.FAN_T) }
            BoatItems.SOAP -> {
                var k = 0; for (q in 0 until BoatItems.SOAP_MAX) if (soapT[q] < soapT[k]) k = q
                val s = kotlin.math.sin(b.vHead); val c = kotlin.math.cos(b.vHead)
                soapX[k] = b.x - s * 4.2f; soapZ[k] = b.z - c * 4.2f; soapT[k] = BoatItems.SOAP_T; soapBy[k] = all.indexOf(b)
                val i = BoatTrack.nearest(soapX[k], soapZ[k], b.idx); soapM[k] = i * BoatTrack.STEP; soapLat[k] = BoatTrack.lateral(soapX[k], soapZ[k], i)
            }
            BoatItems.WAVE -> {
                var k = 0; for (q in 0 until BoatItems.WAVE_MAX) if (waveT[q] < waveT[k]) k = q
                waveM[k] = b.dist + 3f; waveLat[k] = b.lateral(); waveT[k] = BoatItems.WAVE_T; waveV[k] = max(b.speed, BoatTuning.cruise) * 1.65f; waveHit[k] = 1 shl all.indexOf(b)
            }
            BoatItems.RING -> b.shield = BoatItems.RING_T
            BoatItems.DOLPHINS -> { b.tow = BoatItems.TOW_T; if (b is BoatRival) b.push(1f, BoatItems.TOW_T) }
        }
        return it
    }

    /** Une bêtise atteint [b] : la grande bouée l'absorbe, et on n'en subit jamais deux d'affilée. */
    private fun bother(b: BoatRacer, soap: Boolean): Boolean {
        if (b.calm > 0f || b.finish > 0f) return false
        if (b.shield > 0f) { b.shield = 0f; b.calm = 1.2f; if (b === me) events = events or EV_SAVED; return false }
        b.calm = BoatItems.CALM_T
        if (soap) b.wobble = BoatItems.WOBBLE_T else { b.slow = BoatItems.SLOW_T; if (b is BoatRival) b.hop() }
        if (b === me) { events = events or (if (soap) EV_SOAP else EV_WAVE); evX = b.x; evZ = b.z }
        return true
    }

    private fun soap(dt: Float) {
        for (k in 0 until BoatItems.SOAP_MAX) {
            if (soapT[k] <= 0f) continue
            soapT[k] = max(0f, soapT[k] - dt)
            for (i in 0 until BOATS) {
                if (i == soapBy[k] && soapT[k] > BoatItems.SOAP_T - 2f) continue
                val b = all[i]; val dx = soapX[k] - b.x; val dz = soapZ[k] - b.z
                if (dx * dx + dz * dz < BoatItems.SOAP_R * BoatItems.SOAP_R) { val had = b.shield > 0f; if (bother(b, true) || had) { soapT[k] = 0f; break } }
            }
        }
    }

    private fun waves(dt: Float) {
        for (k in 0 until BoatItems.WAVE_MAX) {
            if (waveT[k] <= 0f) continue
            waveT[k] = max(0f, waveT[k] - dt)
            val from = waveM[k]; waveM[k] += waveV[k] * dt
            for (i in 0 until BOATS) {
                val b = all[i]
                if (waveHit[k] and (1 shl i) != 0 || b.dist < from - 1f || b.dist > waveM[k] + 1f || abs(b.lateral() - waveLat[k]) > BoatItems.WAVE_HALF + 0.6f) continue
                waveHit[k] = waveHit[k] or (1 shl i); bother(b, false)
            }
        }
    }
}

internal const val EV_CRATE = 1
internal const val EV_TOUCH = 2
internal const val EV_SOAP = 4
internal const val EV_WAVE = 8
internal const val EV_SAVED = 16
