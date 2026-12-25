package com.goodbrainrot.app.ui.ball

import android.content.Context
import com.goodbrainrot.app.data.Animal
import com.goodbrainrot.app.data.Animals
import com.goodbrainrot.app.data.ContentCategory
import com.goodbrainrot.app.data.ContentRepository

/** Le mot d'un objet, écrit et dit comme dans les quiz : un animal, un véhicule ou une fleur y a déjà sa voix. */
internal object BallWords {
    private val cache = HashMap<String, String>()
    private var lang = ""

    @Synchronized fun of(context: Context, kind: Int, book: KindBook = BallKinds): String {
        val now = com.goodbrainrot.app.audio.Tts.currentLocale().language; if (now != lang) { lang = now; cache.clear() }
        val w = book.ALL[kind].word
        return cache.getOrPut(w) {
            if (w.isEmpty()) return@getOrPut ""
            val key = w.drop(2)
            fun res(name: String): String? = context.resources.getIdentifier(name, "string", context.packageName).let { if (it != 0) context.getString(it) else null }
            fun item(c: ContentCategory): String? = ContentRepository.items(context, c).firstOrNull { it.key == key }?.displayName(context)
            when (w[0]) {
                'a' -> item(ContentCategory.ANIMAL); 'v' -> item(ContentCategory.VEHICLE); 'f' -> item(ContentCategory.FLOWER); 's' -> res(key); else -> res("ball_w_$key")
            } ?: key
        }
    }

    /** L'animal enregistré qui correspond, pour son cri. */
    fun animal(kind: Int, book: KindBook = BallKinds): Animal? = book.ALL[kind].word.let { w -> if (w.startsWith("a:")) Animals.ALL.firstOrNull { it.key == w.drop(2) } else null }

    /** Le klaxon d'un véhicule (voir SoundEngine.playHorn), ou -1. */
    fun horn(kind: Int, book: KindBook = BallKinds): Int = when (book.ALL[kind].id) { "car", "bus", "truck" -> 0; "police", "ambulance", "firetruck" -> 2; "motorbike" -> 3; "tractor", "train" -> 9; "rocket" -> 8; else -> -1 }
}
