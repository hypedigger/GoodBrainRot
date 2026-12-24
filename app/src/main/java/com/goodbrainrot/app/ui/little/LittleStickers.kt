package com.goodbrainrot.app.ui.little

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.goodbrainrot.app.QuizType
import com.goodbrainrot.app.R
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.ui.AlbumPage
import com.goodbrainrot.app.ui.QuizDisplay
import com.goodbrainrot.app.ui.QuizItem
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.Sticker
import com.goodbrainrot.app.ui.buildPool
import com.goodbrainrot.app.ui.contentIconRes

// Les deux pages d'album des « Petites mains » : un copain par jeu terminé, une photo par puzzle reconstitué.

internal const val PUZZLES_KEY = "little_puzzles"
internal const val FRIENDS_KEY = "little_friends"
internal const val PUZZLES_PAGE = "little_puzzles"
internal const val FRIENDS_PAGE = "little_friends"

/** Le nom de chaque animal, véhicule et fleur, dans la langue de l'appli (tous enregistrés, sauf la licorne et le caneton). */
internal fun littleNames(context: Context): Map<String, String> = buildPool(context, QuizType.IMG_MIXED).associate { it.id to it.spoken } +
    mapOf("unicorn" to context.getString(R.string.little_name_unicorn), "duckling" to context.getString(R.string.baby_duck).replaceFirstChar { it.uppercase() })

internal fun friendItem(context: Context, key: String, names: Map<String, String>) = QuizItem(key, names[key] ?: "", QuizDisplay.IconImage(contentIconRes(context, key)))
internal fun puzzleItem(key: String, names: Map<String, String>) =
    QuizItem(key, names[key] ?: "", QuizDisplay.AssetImage(PUZZLE_PHOTOS.first { it.second == key }.first, key))

/** [names] : voir [littleNames]. */
internal fun littlePages(context: Context, names: Map<String, String>, tint: (Int) -> Color): List<AlbumPage> {
    val friends = ChildData.set(FRIENDS_KEY); val puzzles = ChildData.set(PUZZLES_KEY)
    return listOf(
        AlbumPage(FRIENDS_PAGE, R.string.album_friends, R.drawable.ic_hub_little, tint(0), Routes.HUB_LITTLE, R.string.album_friends_how,
            LITTLE_FRIENDS.map { Sticker(it in friends, friendItem(context, it, names)) }),
        // une photo n'a pas de silhouette : sa place montre une pièce de puzzle
        AlbumPage(PUZZLES_PAGE, R.string.album_puzzles, R.drawable.ic_little_puzzle, tint(1), Routes.LITTLE_PUZZLE, R.string.album_puzzles_how,
            PUZZLE_PHOTOS.map { (_, k) -> val it = puzzleItem(k, names); Sticker(k in puzzles, if (k in puzzles) it else it.copy(display = QuizDisplay.IconImage(R.drawable.ic_little_puzzle))) })
    )
}
