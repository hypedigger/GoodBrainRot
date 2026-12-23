package com.goodbrainrot.app.ui.school

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.goodbrainrot.app.R
import com.goodbrainrot.app.audio.Tts
import com.goodbrainrot.app.data.ChildProfile
import com.goodbrainrot.app.data.shows
import com.goodbrainrot.app.ui.AlbumPage
import com.goodbrainrot.app.ui.Routes
import com.goodbrainrot.app.ui.Sticker

// Les pages de l'album gagnées dans les activités « lettres » et « nombres ». Rien n'y est perdu ni tiré au sort.

internal const val PAGE_TRACED = "traced"
internal const val PAGE_WORDS = "words"
internal const val PAGE_MATHS = "maths"

internal fun schoolPages(context: Context, child: ChildProfile, tint: (Int) -> Color): List<AlbumPage> {
    val out = ArrayList<AlbumPage>()
    if (child.shows(Routes.HUB_LETTERS)) {
        val traced = Traced.all()
        fun has(l: String) = if (l[0].isDigit()) l in traced else l in traced && l.lowercase() in traced
        out.add(AlbumPage(PAGE_TRACED, R.string.album_traced, R.drawable.school_trace, tint(out.size), Routes.TRACE, R.string.album_how_traced, alphabet().map { Sticker(has(it), tracedItem(it)) }))
        out.add(AlbumPage(PAGE_TRACED + "9", R.string.album_traced_numbers, R.drawable.school_trace, tint(out.size), Routes.TRACE, R.string.album_how_traced_numbers, (0..9).map { Sticker(has("$it"), tracedItem("$it")) }))
        val spelled = Spelled.all()
        out.add(AlbumPage(PAGE_WORDS, R.string.activity_words, R.drawable.school_words, tint(out.size), Routes.FIRST_WORDS, R.string.album_how_words, LetterWords.toSpell(context, Tts.currentLocale().language).map { Sticker(it.id in spelled, it) }))
    }
    if (child.shows(Routes.HUB_MATHS)) {
        val done = MathLevels.done()
        out.add(AlbumPage(PAGE_MATHS, R.string.hub_maths, R.drawable.school_maths, tint(out.size), Routes.HUB_MATHS, R.string.album_how_maths,
            MathGame.entries.flatMap { g -> (1..MathLevels.MAX).map { Sticker(MathLevels.key(g, it) in done, badgeItem(g, it)) } }))
    }
    return out
}
