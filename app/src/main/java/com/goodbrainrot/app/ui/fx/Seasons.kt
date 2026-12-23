package com.goodbrainrot.app.ui.fx

import androidx.compose.runtime.mutableStateOf
import com.goodbrainrot.app.Settings
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.TimeZone

// ===========================================================================
// Les saisons et les petites fêtes, d'après la date du téléphone. Rien à gagner,
// rien à rater : le décor change, c'est tout. Un parent peut couper l'un, l'autre
// ou les deux (Espace parents). Aucune connexion, aucune position demandée :
// l'hémisphère se devine au fuseau horaire.
// ===========================================================================

internal enum class Season { SPRING, SUMMER, AUTUMN, WINTER }

/** Des fêtes que toutes les familles peuvent partager : des lumières l'hiver, la nouvelle année, des œufs cachés, des citrouilles. */
internal enum class Feast { LIGHTS, NEW_YEAR, EGGS, PUMPKINS }

/** Ce qu'il faut montrer aujourd'hui (nul : coupé par un parent, ou pas de fête). */
internal data class Look(val season: Season?, val party: Feast?) {
    val snowy get() = season == Season.WINTER
    val lights get() = party == Feast.LIGHTS || party == Feast.NEW_YEAR
    val plain get() = season == null && party == null
}

internal object Seasons {
    val look = mutableStateOf(Look(null, null))
    /** Essais seulement (version de débogage) : une autre date que celle du téléphone. */
    var forced: LocalDate? = null

    fun today(): LocalDate = forced ?: LocalDate.now()

    /** À l'ouverture, à chaque retour dans l'appli et quand un parent change le réglage. */
    fun refresh() {
        val d = today()
        look.value = Look(
            if (Settings.seasons.value) seasonOf(d, southern(TimeZone.getDefault().id)) else null,
            if (Settings.parties.value) partyOf(d) else null
        )
    }

    /** Saisons par mois entiers : la neige arrive avec décembre, comme dans la tête des enfants. */
    fun seasonOf(d: LocalDate, south: Boolean): Season {
        val north = when (d.monthValue) { 3, 4, 5 -> Season.SPRING; 6, 7, 8 -> Season.SUMMER; 9, 10, 11 -> Season.AUTUMN; else -> Season.WINTER }
        return if (south) Season.entries[(north.ordinal + 2) % 4] else north
    }

    fun partyOf(d: LocalDate): Feast? {
        val md = d.monthValue * 100 + d.dayOfMonth
        if (md == 1231 || md <= 102) return Feast.NEW_YEAR
        if (md >= 1210 || md <= 108) return Feast.LIGHTS
        if (md in 1015..1105) return Feast.PUMPKINS
        if (near(d, easter(d.year), 10, 3) || near(d, orthodoxEaster(d.year), 4, 3)) return Feast.EGGS
        return null
    }

    private fun near(d: LocalDate, day: LocalDate, before: Int, after: Int) = ChronoUnit.DAYS.between(day, d) in -before.toLong()..after.toLong()

    /** Dimanche de Pâques, calendrier grégorien (Meeus). */
    fun easter(y: Int): LocalDate {
        val a = y % 19; val b = y / 100; val c = y % 100
        val h = (19 * a + b - b / 4 - (b - (b + 8) / 25 + 1) / 3 + 15) % 30
        val l = (32 + 2 * (b % 4) + 2 * (c / 4) - h - c % 4) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val n = h + l - 7 * m + 114
        return LocalDate.of(y, n / 31, n % 31 + 1)
    }

    /** Celui des Églises d'Orient (calendrier julien, 13 jours de décalage jusqu'en 2099). */
    fun orthodoxEaster(y: Int): LocalDate {
        val d = (19 * (y % 19) + 15) % 30
        val e = (2 * (y % 4) + 4 * (y % 7) - d + 34) % 7
        val n = d + e + 114
        return LocalDate.of(y, n / 31, n % 31 + 1).plusDays(13)
    }

    private val SOUTH = listOf(
        "Australia/", "Antarctica/", "America/Argentina", "America/Buenos_Aires", "America/Sao_Paulo", "America/Santiago", "America/Punta_Arenas",
        "America/Montevideo", "America/Asuncion", "America/La_Paz", "America/Lima", "America/Campo_Grande", "America/Cuiaba", "America/Bahia",
        "Africa/Johannesburg", "Africa/Maputo", "Africa/Harare", "Africa/Lusaka", "Africa/Windhoek", "Africa/Gaborone", "Africa/Maseru", "Africa/Mbabane",
        "Africa/Luanda", "Africa/Blantyre", "Indian/Reunion", "Indian/Mauritius", "Indian/Antananarivo", "Indian/Mayotte", "Indian/Comoro",
        "Pacific/Auckland", "Pacific/Chatham", "Pacific/Noumea", "Pacific/Fiji", "Pacific/Tahiti", "Pacific/Tongatapu", "Pacific/Apia", "Atlantic/Stanley"
    )
    fun southern(zone: String): Boolean = SOUTH.any { zone.startsWith(it) }
}
