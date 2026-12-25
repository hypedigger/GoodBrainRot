package com.goodbrainrot.app.ui

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R
import kotlinx.coroutines.delay

/** Quelle caméra ouvrir. Les tablettes ne se décrivent pas toutes comme un téléphone. */
internal object Eyes {
    /** [facing] : ce que la caméra dit d'elle-même (rien, parfois) ; [plain] : elle donne des images ordinaires (pas une profondeur). */
    class Eye(val id: String, val facing: Int?, val plain: Boolean = true)
    /** Celle du bon côté ; sinon une caméra branchée ou qui ne dit pas où elle regarde ; jamais celle de l'autre côté. */
    fun pick(all: List<Eye>, front: Boolean): String? {
        val side = if (front) CameraCharacteristics.LENS_FACING_FRONT else CameraCharacteristics.LENS_FACING_BACK; val l = all.sortedBy { if (it.plain) 0 else 1 }
        return (l.firstOrNull { it.facing == side } ?: l.firstOrNull { it.facing == CameraCharacteristics.LENS_FACING_EXTERNAL } ?: l.firstOrNull { it.facing == null })?.id
    }
    fun find(c: Context, front: Boolean): String? {
        val m = c.getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return null; val ids = try { m.cameraIdList } catch (_: Exception) { return null }
        // (une caméra qui refuse de se décrire ne cache pas les autres)
        return pick(ids.mapNotNull { id -> try { val i = m.getCameraCharacteristics(id)
            Eye(id, i.get(CameraCharacteristics.LENS_FACING), i.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES)?.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BACKWARD_COMPATIBLE) != false) } catch (_: Exception) { null } }, front)
    }
}

/** La caméra à ouvrir, ou rien. Sa liste peut être vide un instant (service qui redémarre, caméra qui s'éveille) : on redemande. */
@Composable
internal fun rememberEye(front: Boolean): String? {
    val context = LocalContext.current; var id by remember { mutableStateOf(Eyes.find(context, front)) }
    if (id == null) LaunchedEffect(Unit) { for (i in 0 until 8) { delay(500L + 400L * i); id = Eyes.find(context, front); if (id != null) break } }
    return id
}

/** Allumer la caméra quand elle est éteinte : un dessin ET son mot, pour qu'un parent le trouve sans chercher. */
@Composable
internal fun EyeKey(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, art: DrawScope.() -> Unit) {
    Box(modifier.heightIn(min = 48.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Row(Modifier.height(42.dp).menuGlass(14.dp).padding(start = 8.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Canvas(Modifier.size(28.dp)) { art() }; QuizText(stringResource(R.string.cam_key), 17f, Modifier.widthIn(max = 74.dp)) }
    }
}
