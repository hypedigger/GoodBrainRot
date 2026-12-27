package com.goodbrainrot.app.ui

import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.goodbrainrot.app.data.AgeBand
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import com.goodbrainrot.app.ui.alive.AliveScreen

/** Les pièces de l'atelier : la galerie de l'enfant, le choix d'un coloriage, la feuille, et la table où elle prend vie. */
internal enum class Room { GALLERY, PAGES, SHEET, ALIVE }

/**
 * L'atelier tel qu'on l'a laissé, gardé tant que l'appli tourne : la feuille, ses annulations et les outils survivent à la
 * rotation, au changement de langue et à un aller-retour hors de l'appli. Si Android arrête l'appli entre-temps, la
 * feuille ouverte ([OPEN]) est relue depuis son enregistrement.
 */
internal object Atelier {
    private const val OPEN = "draw_open"
    private const val TOOLS = "draw_tools"

    var room by mutableStateOf(Room.GALLERY)
        private set
    var doc by mutableStateOf<DrawDoc?>(null)
        private set
    var tool by mutableStateOf(DrawTool.CRAYON)
        private set
    /** Rang dans [DRAW_COLORS], dans [DRAW_SIZES]. */
    var color by mutableIntStateOf(START_COLOR)
        private set
    var size by mutableIntStateOf(START_SIZE)
        private set
    /** Coloriage : le trait reste dans la zone où il commence. */
    var inside by mutableStateOf(true)
        private set
    var stamp by mutableStateOf(STAMPS.first())
        private set
    private var owner = ""

    val argb: Int get() = DRAW_COLORS[color]

    fun enter() {
        val child = Profiles.current()
        if (child.id != owner) {
            owner = child.id
            doc = null; room = Room.GALLERY
            val t = (ChildData.text(TOOLS) ?: "").split(' ')
            tool = DrawTool.entries.firstOrNull { it.name == t.getOrNull(0) } ?: DrawTool.CRAYON
            color = t.getOrNull(1)?.toIntOrNull()?.takeIf { it in DRAW_COLORS.indices } ?: START_COLOR
            // un petit appuie large : un trait plus gros au départ
            size = t.getOrNull(2)?.toIntOrNull()?.takeIf { it in DRAW_SIZES.indices } ?: if (child.age == AgeBand.AGE_3_4) START_SIZE + 1 else START_SIZE
            inside = t.getOrNull(3) != "0"
            stamp = t.getOrNull(4)?.takeIf { it in STAMPS } ?: STAMPS.first()
        }
        if (doc == null) ChildData.text(OPEN)?.let { openSheet(it) }
    }

    fun openSheet(id: String) {
        val d = doc?.takeIf { it.id == id && !it.deleted } ?: DrawingStore.open(id) { if (it === doc && room == Room.SHEET) keep(OPEN to it.id) }
        if (d == null) { keep(OPEN to null); return }
        doc = d
        room = Room.SHEET
        keep(OPEN to id)
    }

    fun newSheet(page: ColouringPage?, land: Boolean) = openSheet(DrawingStore.newId(page, land))

    fun choosePage() { room = Room.PAGES }

    /** Retour à la galerie : la feuille y est rangée d'elle-même. */
    fun leaveSheet() {
        doc?.let { it.commit(); it.bake(); DrawingStore.save(it) }      // (un doigt peut encore dessiner : son trait est gardé)
        keep(OPEN to null)
        room = Room.GALLERY
    }

    /** Le dessin prend vie : la feuille est rangée d'abord, et l'attend telle quelle. */
    fun wake() { val d = doc ?: return; d.commit(); d.bake(); DrawingStore.save(d); room = Room.ALIVE }
    fun lieDown() { room = if (doc == null) Room.GALLERY else Room.SHEET }

    fun pause() { if (room == Room.SHEET) doc?.let { it.commit(); it.bake(); DrawingStore.save(it) } }

    /** Un simple confort (rouvrir la bonne feuille, les bons outils) : sur un appareil plein, on s'en passe sans s'arrêter. */
    private fun keep(value: Pair<String, String?>) {
        try { ChildData.put(value) } catch (e: SQLiteException) { Log.w("Drawings", "not remembered", e) }
    }

    fun forget(id: String) { doc?.takeIf { it.id == id }?.let { it.deleted = true; doc = null } }

    fun pick(tool: DrawTool = this.tool, color: Int = this.color, size: Int = this.size, inside: Boolean = this.inside, stamp: String = this.stamp) {
        if (tool != DrawTool.STAMP) doc?.let { if (it.floating != null) { it.bake(); DrawingStore.saveSoon(it) } }
        this.tool = tool; this.color = color; this.size = size; this.inside = inside; this.stamp = stamp
        keep(TOOLS to "${tool.name} $color $size ${if (inside) 1 else 0} $stamp")
    }

    private const val START_COLOR = 14
    private const val START_SIZE = 1
}

/**
 * L'atelier de dessin : crayon gras, feutre, peinture, paillettes, pot de peinture, tampons, coloriages. Il n'y a pas de
 * bouton « enregistrer » : chaque dessin se range tout seul dans la galerie de l'enfant.
 */
@Composable
fun DrawingScreen(onBack: () -> Unit, onOpenReward: (String) -> Unit = {}) {
    val profile by Profiles.version
    remember(profile) { Atelier.enter() }
    val lifecycle = androidx.compose.ui.platform.LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) Atelier.pause() }
        lifecycle.addObserver(o)
        onDispose { lifecycle.removeObserver(o); Atelier.pause() }
    }
    BackHandler(Atelier.room != Room.GALLERY) { if (Atelier.room == Room.ALIVE) Atelier.lieDown() else Atelier.leaveSheet() }
    PaperScenery(MenuTheme.CREATE) {
        Crossfade(Atelier.room, animationSpec = tween(220), label = "atelier") { room ->
            when (room) {
                Room.GALLERY -> DrawingGallery(onBack)
                Room.PAGES -> ColouringPicker()
                Room.SHEET -> Atelier.doc?.let { DrawingStudio(it) }
                Room.ALIVE -> Atelier.doc?.let { AliveScreen(it, onBack = { Atelier.lieDown() }, onOpenReward = onOpenReward) }
            }
        }
    }
}
