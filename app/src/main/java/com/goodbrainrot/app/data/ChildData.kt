package com.goodbrainrot.app.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.goodbrainrot.app.Settings
import java.io.File

/**
 * Tout ce qui appartient à UN enfant : records, pièces, étoiles, autocollants, outils, fantômes, derniers choix.
 * Les réglages de l'APPAREIL (volumes, langue, mode bébé, commandes, options des quiz) restent dans [Settings].
 */
object ChildKeys {
    /** Clés reprises telles quelles des anciennes préférences communes à tout l'appareil. */
    val FORMER_SETTINGS = listOf(
        "vroum_endless", "vroum_stars", "vroum_tuto_seen", "vroum_vehicle", "vroum_coins", "vroum_coins_total",
        "vroum_owned", "vroum_missions", "vroum_stickers", "vroum_look",
        "garden_prec", "garden_coins", "garden_manual", "garden_electric", "garden_tool",
        "garden_streak", "garden_last_day", "garden_bonus_day"
    )
    /** Fantômes de Vroum : une clé par circuit et par difficulté. */
    const val GHOST = "vroum_ghost_"
    /** Tableaux des records : une clé par jeu, niveau et durée. */
    const val SCORE = "score:"

    const val LEARNED_SONGS = "learn_done"
    /** Anciennes clés déjà rangées par profil : « <clé>_<id du profil> ». */
    val FORMER_PER_PROFILE = listOf(LEARNED_SONGS, "bubbles_duration", "stars_duration", "vroum_difficulty")
}

/** Rangement (profil, clé) -> texte. Une interface pour que la reprise des anciennes données se teste sans Android. */
internal interface ChildStore {
    fun load(profileId: String): Map<String, String>
    /** Écrit ces valeurs d'un bloc ; null efface la clé. */
    fun put(profileId: String, values: Map<String, String?>)
    fun delete(profileId: String)
    fun hasFlag(name: String): Boolean
    fun setFlag(name: String)
    /** Tout ou rien : si [block] échoue, rien de ce qu'il a écrit ne reste. */
    fun transaction(block: () -> Unit)
}

/**
 * Reprise unique des données d'avant, quand les records, pièces et achats étaient communs à tout l'appareil.
 *
 * Rien ne disait à quel enfant ils appartenaient : chaque profil existant en reçoit une COPIE entière. Avec un seul
 * profil, c'est simplement le sien ; avec plusieurs, personne ne perd un bolide ou un record, et chacun continue de
 * son côté. Un profil créé ensuite part de zéro. Les anciennes préférences ne sont ni modifiées ni effacées : une
 * version antérieure de l'appli les retrouve telles quelles.
 */
internal object ChildMigration {
    const val FLAG = "child_data_migrated"

    /** [settings] et [scores] : le contenu brut des deux anciens fichiers de préférences. */
    fun run(store: ChildStore, profileIds: List<String>, settings: Map<String, Any?>, scores: Map<String, Any?>) {
        if (store.hasFlag(FLAG)) return
        store.transaction {
            val shared = shared(settings, scores)
            for (id in profileIds) store.put(id, shared + ownOf(id, settings))
            store.setFlag(FLAG)
        }
    }

    /** Ce qui était commun à tous les enfants. */
    fun shared(settings: Map<String, Any?>, scores: Map<String, Any?>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, v) in settings) if (k in ChildKeys.FORMER_SETTINGS || k.startsWith(ChildKeys.GHOST)) encode(v)?.let { out[k] = it }
        for ((k, v) in scores) (v as? String)?.takeIf { it.isNotBlank() }?.let { out[ChildKeys.SCORE + k] = it }
        return out
    }

    /** Ce qui était déjà rangé par profil, sous des clés « <clé>_<id> ». */
    fun ownOf(profileId: String, settings: Map<String, Any?>): Map<String, String> =
        ChildKeys.FORMER_PER_PROFILE.mapNotNull { k -> encode(settings["${k}_$profileId"])?.let { k to it } }.toMap()

    fun encode(v: Any?): String? = when (v) {
        null -> null
        is Boolean -> if (v) "1" else "0"
        is String, is Int, is Long, is Float -> v.toString()
        else -> null
    }
}

/**
 * Les données de l'enfant qui joue, gardées en mémoire et écrites aussitôt en base. Un changement de profil recharge
 * tout d'un coup ([open]) : les écrans affichent immédiatement les données du nouvel enfant.
 */
object ChildData {
    private var store: ChildStore? = null
    private var pid = ""
    private val cache = HashMap<String, String>()
    private var files: File? = null

    /** À appeler après [Profiles.init] : reprend les anciennes données si besoin, puis charge l'enfant actif. */
    fun init(context: Context) {
        if (store != null) return
        val app = context.applicationContext
        val s = SqliteChildStore(Db.get(app).writableDatabase)
        ChildMigration.run(
            s, Profiles.list.map { it.id },
            app.getSharedPreferences("goodbrainrot", Context.MODE_PRIVATE).all,
            app.getSharedPreferences("goodbrainrot_scores", Context.MODE_PRIVATE).all
        )
        store = s
        files = File(app.noBackupFilesDir, "children")
        open(Profiles.currentId.value)
    }

    /** L'enfant [profileId] prend la main : ses données remplacent celles du précédent, partout. */
    fun open(profileId: String) {
        val s = store ?: return
        synchronized(this) {
            if (profileId == pid) return
            pid = profileId
            cache.clear()
            cache.putAll(s.load(profileId))
        }
        Settings.loadChild()
        HighScores.version.value++
    }

    /** Efface tout ce qui appartient à un profil supprimé. */
    fun forget(profileId: String) {
        store?.delete(profileId)
        files?.let { File(it, profileId).deleteRecursively() }
        synchronized(this) { if (profileId == pid) { pid = ""; cache.clear() } }
    }

    /**
     * Le dossier [name] de l'enfant actif, pour ce qui ne tient pas dans la base (ses dessins). Hors de la sauvegarde
     * automatique d'Android : au-delà de 25 Mo, elle s'arrêterait pour TOUTE l'appli, profils et records compris.
     */
    @Synchronized fun folder(name: String): File? = if (pid.isEmpty()) null else files?.let { File(File(it, pid), name) }

    @Synchronized fun text(key: String): String? = cache[key]
    fun int(key: String, default: Int): Int = text(key)?.toIntOrNull() ?: default
    fun flag(key: String): Boolean = text(key) == "1"
    fun set(key: String): Set<String> = (text(key) ?: "").split("|").filter { it.isNotEmpty() }.toSet()
    /** « a:1|b:2 » */
    fun map(key: String): Map<String, String> = (text(key) ?: "").split("|").mapNotNull { e ->
        val p = e.split(":"); if (p.size == 2) p[0] to p[1] else null
    }.toMap()

    /** Écrit d'un bloc (un achat = le débit ET l'objet, jamais l'un sans l'autre) ; null efface la clé. */
    fun put(vararg values: Pair<String, Any?>) {
        val s = store ?: return
        val encoded = values.associate { (k, v) ->
            k to when (v) {
                is Set<*> -> v.joinToString("|")
                is Map<*, *> -> v.entries.joinToString("|") { "${it.key}:${it.value}" }
                else -> ChildMigration.encode(v)
            }
        }
        synchronized(this) {
            if (pid.isEmpty()) return
            for ((k, v) in encoded) if (v == null) cache.remove(k) else cache[k] = v
            s.put(pid, encoded)
        }
    }

    /** Efface toutes les clés commençant par [prefix] chez l'enfant actif. */
    fun removeAll(prefix: String) {
        val keys = synchronized(this) { cache.keys.filter { it.startsWith(prefix) } }
        if (keys.isNotEmpty()) put(*keys.map { it to null }.toTypedArray())
    }
}

/** [ChildStore] dans la base de l'appli ([Db.TABLE_CHILD]). */
private class SqliteChildStore(private val db: SQLiteDatabase) : ChildStore {
    override fun load(profileId: String): Map<String, String> {
        val out = HashMap<String, String>()
        db.rawQuery("SELECT key, value FROM ${Db.TABLE_CHILD} WHERE profile_id=?", arrayOf(profileId)).use {
            while (it.moveToNext()) out[it.getString(0)] = it.getString(1)
        }
        return out
    }

    override fun put(profileId: String, values: Map<String, String?>) = transaction {
        for ((k, v) in values) {
            if (v == null) db.delete(Db.TABLE_CHILD, "profile_id=? AND key=?", arrayOf(profileId, k))
            else db.execSQL("INSERT OR REPLACE INTO ${Db.TABLE_CHILD}(profile_id, key, value) VALUES(?, ?, ?)", arrayOf(profileId, k, v))
        }
    }

    override fun delete(profileId: String) { db.delete(Db.TABLE_CHILD, "profile_id=?", arrayOf(profileId)) }

    override fun hasFlag(name: String): Boolean =
        db.rawQuery("SELECT value FROM ${Db.TABLE_META} WHERE key=?", arrayOf(name)).use { it.moveToFirst() }

    override fun setFlag(name: String) =
        db.execSQL("INSERT OR REPLACE INTO ${Db.TABLE_META}(key, value) VALUES(?, '1')", arrayOf(name))

    override fun transaction(block: () -> Unit) {
        db.beginTransaction()
        try { block(); db.setTransactionSuccessful() } finally { db.endTransaction() }
    }
}
