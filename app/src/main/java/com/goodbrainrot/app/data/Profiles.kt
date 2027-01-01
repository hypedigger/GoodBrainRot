package com.goodbrainrot.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.goodbrainrot.app.R
import com.goodbrainrot.app.Settings
import org.json.JSONArray
import java.text.BreakIterator
import java.util.UUID

/**
 * Un profil enfant : prénom, avatar emoji, âge en mois (ancienne colonne, jamais demandée ni utilisée), XP cumulés.
 * [age] : tranche d'âge choisie par un parent ([AgeBand.UNSET] = non précisé, comme tous les profils d'avant) ;
 * [allowed] : activités masquées à cet âge mais réaffichées par un parent ; [ageAsked] : la proposition « quel âge ? »
 * a déjà été écartée pour ce profil.
 */
data class ChildProfile(
    val id: String,
    val name: String,
    val avatar: String,
    val ageMonths: Int,
    val xp: Int,
    val age: AgeBand = AgeBand.UNSET,
    val allowed: Set<String> = emptySet(),
    val ageAsked: Boolean = false
)

/** Le début de [s], [max] signes au plus, sans jamais couper en deux un emoji ou une lettre accentuée. */
internal fun cutName(s: String, max: Int): String {
    if (s.length <= max) return s
    val signs = BreakIterator.getCharacterInstance().apply { setText(s) }
    val end = if (signs.isBoundary(max)) max else signs.preceding(max)
    return s.take(if (end > 0) end else max)
}

/**
 * Profils enfants (multi-enfants par appareil), persistés en **SQLite** ([Db]).
 * Toutes les données d'apprentissage ([Stats], répétition espacée) et de jeu
 * ([ChildData]) sont rattachées au profil **courant** via son id.
 */
object Profiles {
    private lateinit var db: Db
    private const val XP_PER_LEVEL = 100
    // Préfixes des clés de la table meta (suivis de l'id du profil)
    private const val META_AGE = "age_band:"
    private const val META_ALLOWED = "age_allowed:"
    private const val META_AGE_ASKED = "age_asked:"

    val list = mutableStateListOf<ChildProfile>()
    val currentId = mutableStateOf("")
    /** Bump pour forcer la recomposition après une modification. */
    val version = mutableStateOf(0)

    val AVATARS = listOf("🐣", "🦊", "🐱", "🐯", "🐰", "🐻", "🦁", "🐸", "🐵", "🐧", "🦄", "🐨")

    /** Longueur maximale d'un prénom : au-delà, la barre de profil et la liste débordent. */
    const val MAX_NAME_LENGTH = 16

    // Noms par défaut, lus dans les ressources (langue de l'app) à chaque init().
    private var defaultBabyName = "Baby"
    private var defaultChildName = "Child"

    /** Prénom nettoyé : sans espaces autour, borné à [MAX_NAME_LENGTH], jamais vide. */
    private fun cleanName(name: String): String =
        cutName(name.trim(), MAX_NAME_LENGTH).trim().ifBlank { defaultChildName }

    fun init(context: Context) {
        // Relu à chaque création de l'activité (elle est recréée au changement de langue).
        defaultBabyName = context.getString(R.string.profile_default_baby)
        defaultChildName = context.getString(R.string.profile_default_child)
        if (::db.isInitialized) return
        db = Db.get(context)
        migrateFromPrefsIfNeeded(context)
        load()
        if (list.isEmpty()) {
            // Profil par défaut au premier lancement
            // (« Enfant » : « Bébé » se confondait avec le mode bébé)
            add(name = defaultChildName, avatar = "🐣", ageMonths = 0)
        }
    }

    /** Migration unique des anciens SharedPreferences vers SQLite. */
    private fun migrateFromPrefsIfNeeded(context: Context) {
        val d = db.writableDatabase
        val migrated = d.rawQuery(
            "SELECT value FROM ${Db.TABLE_META} WHERE key='profiles_migrated'", null
        ).use { it.moveToFirst() }
        if (migrated) return

        val sp = context.applicationContext
            .getSharedPreferences("goodbrainrot_profiles", Context.MODE_PRIVATE)
        val raw = sp.getString("profiles", "") ?: ""
        if (raw.isBlank()) {
            // Rien à migrer (nouvelle installation).
            putMeta(d, "profiles_migrated", "1")
            return
        }
        try {
            val arr = JSONArray(raw)
            d.beginTransaction()
            try {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    d.insertWithOnConflict(
                        Db.TABLE_PROFILES, null,
                        ContentValues().apply {
                            put("id", o.getString("id"))
                            put("name", o.optString("name", defaultChildName))
                            put("avatar", o.optString("avatar", "🐣"))
                            put("age_months", o.optInt("age", 0))
                            put("xp", o.optInt("xp", 0))
                            put("sort", i)
                        },
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                }
                val current = sp.getString("current", "") ?: ""
                putMeta(d, "current", current)
                // Marquée « faite » dans la MÊME transaction que les données : si quoi que ce soit
                // échoue, rien n'est écrit et la migration sera retentée au prochain lancement.
                putMeta(d, "profiles_migrated", "1")
                d.setTransactionSuccessful()
            } finally {
                d.endTransaction()
            }
        } catch (_: Exception) {
            // Échec : la migration n'est PAS marquée comme faite (nouvel essai au prochain lancement).
        }
    }

    private fun load() {
        list.clear()
        val d = db.readableDatabase
        d.rawQuery(
            "SELECT id, name, avatar, age_months, xp FROM ${Db.TABLE_PROFILES} ORDER BY sort ASC", null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ChildProfile(
                        id = c.getString(0),
                        name = c.getString(1),
                        avatar = c.getString(2),
                        ageMonths = c.getInt(3),
                        xp = c.getInt(4)
                    )
                )
            }
        }
        // Âge : rangé dans la table meta (pas de nouvelle colonne) ; un profil d'avant n'y a rien = « non précisé ».
        for (i in list.indices) {
            val p = list[i]
            list[i] = p.copy(
                age = AgeBand.of(getMeta(d, META_AGE + p.id)),
                allowed = AgeRules.decodeAllowed(getMeta(d, META_ALLOWED + p.id)),
                ageAsked = getMeta(d, META_AGE_ASKED + p.id) != null
            )
        }
        currentId.value = getMeta(d, "current") ?: ""
        if (list.none { it.id == currentId.value }) {
            currentId.value = list.firstOrNull()?.id ?: ""
        }
    }

    /** Réécrit la table profils (données minuscules → réécriture complète). */
    private fun save() {
        val d = db.writableDatabase
        d.beginTransaction()
        try {
            d.delete(Db.TABLE_PROFILES, null, null)
            list.forEachIndexed { i, p ->
                d.insert(
                    Db.TABLE_PROFILES, null,
                    ContentValues().apply {
                        put("id", p.id)
                        put("name", p.name)
                        put("avatar", p.avatar)
                        put("age_months", p.ageMonths)
                        put("xp", p.xp)
                        put("sort", i)
                    }
                )
            }
            putMeta(d, "current", currentId.value)
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
        version.value++
    }

    /** L'âge n'a encore été donné pour aucun enfant : il se demande à l'ouverture, sans pouvoir passer. */
    fun needsSetup(): Boolean = list.none { it.age != AgeBand.UNSET }
    /** Aucun enfant enregistré : rien que le profil créé d'office, sans âge, et qui n'a rien appris. */
    fun noChild(): Boolean = needsSetup() && list.none { it.xp > 0 }

    fun current(): ChildProfile =
        list.firstOrNull { it.id == currentId.value } ?: list.firstOrNull()
        ?: ChildProfile("default", defaultChildName, "🐣", 0, 0)

    fun add(name: String, avatar: String, ageMonths: Int = 0, age: AgeBand = AgeBand.UNSET) {
        Stats.flushSession() // le temps déjà joué reste au profil précédent
        val p = ChildProfile(UUID.randomUUID().toString(), cleanName(name), avatar, ageMonths, 0, age)
        if (age != AgeBand.UNSET) putMeta(db.writableDatabase, META_AGE + p.id, age.code)
        list.add(p)
        currentId.value = p.id
        ChildData.open(p.id)
        save()
    }

    /** Change la tranche d'âge d'un profil (geste de parent). Ne touche ni à l'XP, ni aux statistiques, ni aux records. */
    fun setAge(id: String, age: AgeBand) = edit(id, META_AGE, age.code) { it.copy(age = age) }

    /** Le profil créé d'office porte le nom « Enfant » : un adulte qui s'en sert reçoit [name] à la place. Un nom choisi reste. */
    fun nameGrownUp(id: String, name: String) {
        val idx = list.indexOfFirst { it.id == id && it.name == defaultChildName }; if (idx < 0) return
        list[idx] = list[idx].copy(name = cleanName(name)); save(); version.value++
    }

    /** Réaffiche ([shown]) ou masque de nouveau une activité cachée à l'âge du profil. */
    fun setAllowed(id: String, activity: String, shown: Boolean) {
        val p = list.firstOrNull { it.id == id } ?: return
        val allowed = if (shown) p.allowed + activity else p.allowed - activity
        edit(id, META_ALLOWED, AgeRules.encodeAllowed(allowed)) { it.copy(allowed = allowed) }
    }

    /** La proposition « quel âge ? » a été écartée : elle ne revient plus (l'âge reste réglable dans l'espace Parents). */
    fun setAgeAsked(id: String) = edit(id, META_AGE_ASKED, "1") { it.copy(ageAsked = true) }

    private fun edit(id: String, meta: String, value: String, change: (ChildProfile) -> ChildProfile) {
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return
        putMeta(db.writableDatabase, meta + id, value)
        list[idx] = change(list[idx])
        version.value++
    }

    fun select(id: String) {
        if (list.any { it.id == id }) {
            if (id != currentId.value) Stats.flushSession() // le temps déjà joué reste au profil précédent
            currentId.value = id
            ChildData.open(id)
            save()
        }
    }

    fun update(id: String, name: String, avatar: String, ageMonths: Int) {
        val idx = list.indexOfFirst { it.id == id }
        if (idx >= 0) {
            list[idx] = list[idx].copy(name = cleanName(name), avatar = avatar, ageMonths = ageMonths)
            save()
        }
    }

    fun delete(id: String) {
        Stats.flushSession() // avant tout changement de profil courant
        val d = db.writableDatabase
        d.beginTransaction()   // le profil et tout ce qui est à lui disparaissent ensemble
        try {
            list.removeAll { it.id == id }
            for (k in listOf(META_AGE, META_ALLOWED, META_AGE_ASKED)) d.delete(Db.TABLE_META, "key=?", arrayOf(k + id))
            Stats.deleteProfileData(id)
            ChildData.forget(id)
            if (list.isEmpty()) add(defaultBabyName, "🐣", 0)
            if (list.none { it.id == currentId.value }) currentId.value = list.first().id
            save()
            d.setTransactionSuccessful()
        } finally {
            d.endTransaction()
        }
        Settings.forgetChild(id)
        ChildData.open(currentId.value)
    }

    fun addXp(amount: Int) {
        if (amount <= 0) return
        val idx = list.indexOfFirst { it.id == currentId.value }
        if (idx >= 0) {
            list[idx] = list[idx].copy(xp = list[idx].xp + amount)
            save()
        }
    }

    fun level(xp: Int): Int = 1 + xp / XP_PER_LEVEL
    fun xpInLevel(xp: Int): Int = xp % XP_PER_LEVEL
    fun xpPerLevel(): Int = XP_PER_LEVEL

    // ---- Helpers meta ----

    private fun putMeta(d: SQLiteDatabase, key: String, value: String) {
        d.execSQL(
            "INSERT OR REPLACE INTO ${Db.TABLE_META}(key, value) VALUES(?, ?)",
            arrayOf(key, value)
        )
    }

    private fun getMeta(d: SQLiteDatabase, key: String): String? =
        d.rawQuery("SELECT value FROM ${Db.TABLE_META} WHERE key=?", arrayOf(key)).use {
            if (it.moveToFirst()) it.getString(0) else null
        }
}
