package com.goodbrainrot.app.ui.dino

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.annotation.StringRes
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.ChildData
import java.io.File

/** Une chose vraie et simple. Les premières de chaque liste sont les plus faciles ; [key] est enregistré, ne pas le changer. */
internal class Fact(val key: String, @StringRes val text: Int)

/** Ce que l'enfant actif garde : où il joue, ce qu'il a appris, les compagnons déjà sortis de l'œuf ou du carton. */
internal object DinoStory {
    private const val PLACE = "dino_place"; private const val KNOWN = "dino_facts"; private const val BORN = "dino_born"; private const val KIND = "dino_kind"

    /** « cam », « room », ou null tant qu'un parent n'a pas choisi. */
    var place: String? get() = ChildData.text(PLACE); set(v) = ChildData.put(PLACE to v)
    var kind: Species get() = Species.of(ChildData.text(KIND)); set(v) = ChildData.put(KIND to v.key)
    val known: Set<String> get() = ChildData.set(KNOWN)

    private val EGG = Fact("egg", R.string.dino_egg)
    private val TRI = listOf(R.string.dino_tri_1, R.string.dino_tri_2, R.string.dino_tri_3, R.string.dino_tri_4, R.string.dino_tri_5, R.string.dino_tri_6, R.string.dino_tri_7).mapIndexed { i, t -> Fact("tri${i + 1}", t) }
    private val DIP = listOf(R.string.dino_dip_1, R.string.dino_dip_2, R.string.dino_dip_3, R.string.dino_dip_4, R.string.dino_dip_5, R.string.dino_dip_6, R.string.dino_dip_7).mapIndexed { i, t -> Fact("dip${i + 1}", t) }
    private fun four(k: String, vararg t: Int) = t.mapIndexed { i, r -> Fact("$k${i + 1}", r) }
    private val PUP = four("pup", R.string.dino_pup_1, R.string.dino_pup_2, R.string.dino_pup_3, R.string.dino_pup_4)
    private val CAT = four("cat", R.string.dino_cat_1, R.string.dino_cat_2, R.string.dino_cat_3, R.string.dino_cat_4)
    private val PEN = four("pen", R.string.dino_pen_1, R.string.dino_pen_2, R.string.dino_pen_3, R.string.dino_pen_4)
    private val TIG = four("tig", R.string.dino_tig_1, R.string.dino_tig_2, R.string.dino_tig_3, R.string.dino_tig_4)
    private val DRA = four("dra", R.string.dino_dra_1, R.string.dino_dra_2, R.string.dino_dra_3, R.string.dino_dra_4)
    private val BAN = four("ban", R.string.dino_ban_1, R.string.dino_ban_2, R.string.dino_ban_3, R.string.dino_ban_4)
    fun facts(s: Species, count: Int): List<Fact> = (when (s) { Species.TRI -> TRI; Species.DIP -> DIP; Species.PUP -> PUP; Species.CAT -> CAT; Species.PEN -> PEN; Species.TIG -> TIG; Species.DRA -> DRA; Species.BAN -> BAN }).take(count)

    /** La prochaine chose à raconter : jamais dite d'abord, dans l'ordre ; sinon une déjà connue, mais pas la dernière dite. */
    fun next(s: Species, count: Int, known: Set<String>, last: String?, hatching: Boolean, pick: (Int) -> Int): Fact {
        if (hatching && s.dino && EGG.key !in known) return EGG
        val all = facts(s, count); all.firstOrNull { it.key !in known }?.let { return it }
        val rest = all.filter { it.key != last }; return rest[pick(rest.size)]
    }
    /** Vrai si c'est nouveau pour cet enfant. */
    fun learn(f: Fact): Boolean { val k = known; if (f.key in k) return false; ChildData.put(KNOWN to k + f.key); return true }
    fun born(s: Species): Boolean { val k = ChildData.set(BORN); if (s.key in k) return false; ChildData.put(BORN to k + s.key); return true }
}

/**
 * Les photos de l'enfant : dans le dossier privé de l'appli, hors de la galerie du téléphone et des sauvegardes. Elles ne
 * partent nulle part ; elles s'effacent d'ici, ou avec le profil.
 */
internal object DinoAlbum {
    /** Au-delà, on propose l'album pour faire de la place : jamais une photo ne s'efface toute seule. */
    const val MAX = 60
    private fun folder() = ChildData.folder("dino_photos")
    fun list(): List<File> = folder()?.listFiles { f -> f.name.endsWith(".jpg") }?.sortedByDescending { it.name } ?: emptyList()
    fun full() = list().size >= MAX
    fun save(b: Bitmap): File? = try {
        val d = folder() ?: return null; d.mkdirs(); val f = File(d, "${System.currentTimeMillis()}.jpg"); val part = File(d, "${f.name}.part")
        part.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }; if (part.renameTo(f)) f else null
    } catch (_: Exception) { null }
    fun load(f: File, side: Int): Bitmap? = try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }; BitmapFactory.decodeFile(f.path, o); var k = 1; while (minOf(o.outWidth, o.outHeight) / (k * 2) >= side) k *= 2
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = k })
    } catch (_: Throwable) { null }
}
