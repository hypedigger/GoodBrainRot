package com.goodbrainrot.app.ui

import android.content.ComponentCallbacks2
import android.util.Log
import com.goodbrainrot.app.ui.ball.BallGlView
import com.goodbrainrot.app.ui.boa.BoaGlView
import com.goodbrainrot.app.ui.boa.BoaTextures
import com.goodbrainrot.app.ui.broom.BroomGlView
import com.goodbrainrot.app.ui.broom.BroomTextures
import com.goodbrainrot.app.ui.cubes.CubeGlView
import com.goodbrainrot.app.ui.cubes.CubeTextures
import com.goodbrainrot.app.ui.hole.HoleKinds
import com.goodbrainrot.app.ui.island.AmberModel
import com.goodbrainrot.app.ui.island.EastModel
import com.goodbrainrot.app.ui.island.IslandModel
import com.goodbrainrot.app.ui.island.WonderModel
import com.goodbrainrot.app.ui.marble.MarbleGlView
import com.goodbrainrot.app.ui.marble.MarbleTextures
import com.goodbrainrot.app.ui.mine.MineTextures
import com.goodbrainrot.app.ui.run.RunGlView
import com.goodbrainrot.app.ui.run.RunTextures

/**
 * Ce que l'appli garde d'un écran à l'autre pour rouvrir vite, et qu'elle sait refaire : images décodées, îles, matières et
 * modèles des jeux 3D. Rendu quand Android manque de mémoire, sinon il ferme l'appli entière. Un jeu ouvert garde les siens.
 */
internal object SpareMemory {
    fun trim(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN || low(level)) { StickerImages.forget(); QuizPhotos.forget() }
        if (level < ComponentCallbacks2.TRIM_MEMORY_BACKGROUND && !low(level)) return
        IslandModel.forget(); EastModel.forget(); WonderModel.forget(); AmberModel.forget()
        if (!PacedGlView.isOpen(BallGlView::class.java)) { HoleKinds.forget(); MineTextures.forget() }   // (la même vue que Roulacolle)
        if (!PacedGlView.isOpen(CubeGlView::class.java)) CubeTextures.forget()
        if (!PacedGlView.isOpen(BroomGlView::class.java)) BroomTextures.forget()
        if (!PacedGlView.isOpen(BoaGlView::class.java)) BoaTextures.forget()
        if (!PacedGlView.isOpen(MarbleGlView::class.java)) MarbleTextures.forget()
        if (!PacedGlView.isOpen(RunGlView::class.java)) RunTextures.forget()
        Log.i("SpareMemory", "level $level: models and textures dropped")
    }

    /** L'appli est à l'écran et le téléphone manque de mémoire (anciens Android ; les récents ne le disent plus). */
    @Suppress("DEPRECATION")
    private fun low(level: Int) = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
}
