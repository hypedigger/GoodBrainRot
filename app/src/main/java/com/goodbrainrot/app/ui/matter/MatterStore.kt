package com.goodbrainrot.app.ui.matter

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.goodbrainrot.app.data.ChildData
import com.goodbrainrot.app.data.Profiles
import java.io.File
import java.util.concurrent.Executors

/**
 * La boîte de l'enfant qui joue. Elle reste en mémoire tant que l'appli vit (rotation, appel, détour par le menu) et se
 * range dans son dossier à chaque pause : il la retrouve telle quelle le lendemain.
 */
internal object MatterHome {
    private const val DONE = "matter_done"; private const val TOOL = "matter_tool"
    private val writer = Executors.newSingleThreadExecutor { Thread(it, "matter-store").apply { isDaemon = true } }
    private var owner: String? = null
    private var file: File? = null
    private var link: MatterLink? = null
    var tool by mutableStateOf(Matter.SAND)
    /** Défis déjà réussis par cet enfant. */
    var done by mutableStateOf(emptySet<Wonder>())

    /** Branche l'écran sur la boîte de l'enfant actif, relue hors du fil de l'interface. */
    fun enter(nx: Int, nz: Int): MatterLink {
        val id = Profiles.current().id
        link?.takeIf { owner == id }?.let { return it }
        val l = MatterLink(); link = l; owner = id
        val f = ChildData.folder("matter")?.let { File(it, "box.bin") }; file = f
        done = ChildData.set(DONE).mapNotNull { n -> Wonder.entries.firstOrNull { it.name == n } }.toSet()
        tool = Matter.entries.firstOrNull { it.name == ChildData.text(TOOL) } ?: Matter.SAND
        l.save = { bytes -> store(f, bytes) }
        writer.execute {
            val b = MatterBox(nx, nz)
            val kept = f?.takeIf { it.exists() }?.let { runCatching { MatterCodec.expand(it.readBytes()) }.getOrNull() }
            if (kept == null || !MatterCodec.unpack(kept, b)) b.welcome()
            l.box = b
        }
        return l
    }

    /** À appeler une fois le fil de rendu arrêté : lui seul touche à la boîte quand il tourne. */
    fun keep(l: MatterLink) { val b = l.box ?: return; if (b.dirty) { b.dirty = false; l.save?.invoke(MatterCodec.pack(b)) } }

    private fun store(f: File?, bytes: ByteArray) {
        if (f == null) return
        writer.execute {
            // d'abord à côté, puis d'un coup à sa place : une coupure ne laisse jamais une boîte à moitié écrite
            try { f.parentFile?.mkdirs(); val t = File(f.path + ".tmp"); t.writeBytes(MatterCodec.squeeze(bytes)); if (!t.renameTo(f)) { f.delete(); t.renameTo(f) } } catch (e: Exception) { Log.e("Matter", "save", e) }
        }
    }

    fun choose(m: Matter) { tool = m; ChildData.put(TOOL to m.name) }
    /** Vrai la première fois. */
    fun achieve(w: Wonder): Boolean { if (w in done) return false; done = done + w; ChildData.put(DONE to done.map { it.name }.toSet()); return true }
}
