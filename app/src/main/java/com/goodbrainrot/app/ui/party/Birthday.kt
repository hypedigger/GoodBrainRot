package com.goodbrainrot.app.ui.party

import android.util.Log
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import java.time.LocalDate

/**
 * L'anniversaire de l'enfant qui joue, si un parent l'a donné. Rangé dans le dossier de l'enfant, hors de la sauvegarde
 * automatique d'Android : la date ne quitte jamais le téléphone, et disparaît avec le profil.
 */
internal object Birthday {
    /** Change quand la date change. */
    val version = mutableIntStateOf(0)
    private const val FILE = "date.txt"
    private var known: Pair<String, LocalDate?>? = null

    fun date(): LocalDate? = synchronized(this) {
        val id = Profiles.currentId.value; known?.let { if (it.first == id) return it.second }
        val d = try { ChildData.folder("birthday")?.resolve(FILE)?.takeIf { it.exists() }?.readText()?.let(::parse) } catch (e: Exception) { Log.w("Birthday", "read", e); null }
        known = id to d; d
    }
    fun set(d: LocalDate?) {
        synchronized(this) {
            val dir = ChildData.folder("birthday") ?: return
            try { if (d == null) java.io.File(dir, FILE).delete() else { dir.mkdirs(); java.io.File(dir, FILE).writeText(d.toString()) }; known = Profiles.currentId.value to d } catch (e: Exception) { Log.w("Birthday", "write", e); known = null }
        }
        version.intValue++
    }

    /** Un parent répète la fête : l'accueil se décore et le gâteau arrive, comme le vrai jour, jusqu'à ce qu'on quitte le gâteau. */
    val rehearsing = mutableStateOf(false)
    private var shown: String? = null
    private fun now() = "${Profiles.currentId.value} ${LocalDate.now()}"
    fun rehearse() { shown = null; rehearsing.value = true }
    /** L'arrivée du gâteau n'a pas encore été jouée (une fois par ouverture de l'appli). */
    fun unseen(): Boolean = shown != now()
    fun seen() { shown = now(); com.goodbrainrot.app.ui.mascot.greeted = true }

    /** C'est aujourd'hui ! */
    fun today(): Boolean = date()?.let { isDay(it, LocalDate.now()) } == true
    /** Bougies du gâteau : l'âge que l'enfant fête, ou fêtera la prochaine fois ; cinq si l'on ne sait pas. */
    fun candles(): Int = date()?.let { turning(it, LocalDate.now()).coerceIn(1, 10) } ?: 5

    // --------------------------------------------------------------- calculs, sans Android
    fun parse(s: String): LocalDate? = try { LocalDate.parse(s.trim()) } catch (_: Exception) { null }
    /** Le jour de la fête en [year] : né un 29 février, on fête le 28 les autres années. */
    fun party(birth: LocalDate, year: Int): LocalDate = LocalDate.of(year, birth.month, minOf(birth.dayOfMonth, birth.month.length(java.time.Year.isLeap(year.toLong()))))
    fun isDay(birth: LocalDate, day: LocalDate): Boolean = party(birth, day.year) == day && day.year > birth.year
    fun turning(birth: LocalDate, day: LocalDate): Int { val now = party(birth, day.year); return day.year - birth.year + (if (day.isAfter(now)) 1 else 0) }
    /** La date de naissance d'un enfant de [age] ans fêté le [day]/[month] ; null si ce jour n'existe pas cette année-là. */
    fun birthOf(age: Int, month: Int, day: Int, today: LocalDate): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        val late = party(LocalDate.of(2000, month, minOf(day, java.time.Month.of(month).maxLength())), today.year).isAfter(today)
        val year = java.time.YearMonth.of(today.year - age - (if (late) 1 else 0), month)
        return if (year.isValidDay(day)) year.atDay(day) else null
    }
    /** Le dernier jour possible de ce mois pour cet âge. */
    fun lastDay(age: Int, month: Int, today: LocalDate): Int = (31 downTo 28).first { birthOf(age, month, it, today) != null }
    /** Une vraie date, même si l'on passe de janvier 31 à février. */
    fun safe(day: Int, month: Int, year: Int): LocalDate = LocalDate.of(year, month, minOf(day, java.time.YearMonth.of(year, month).lengthOfMonth()))
}
