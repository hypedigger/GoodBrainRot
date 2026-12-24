package com.goodbrainrot.app.ui.film

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R
import com.goodbrainrot.app.ui.theme.InkColor

/** Espace parents : revoir le film d'ouverture. */
@Composable
internal fun FilmCard(onWatch: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // une pellicule : ses perforations, et le triangle de lecture
        Canvas(Modifier.padding(end = 8.dp).size(24.dp)) {
            drawRoundRect(Color(0xFFFF7FA6), Offset(0f, size.height * 0.12f), Size(size.width, size.height * 0.76f), CornerRadius(size.width * 0.16f))
            for (k in 0..3) for (y in floatArrayOf(0.18f, 0.73f)) drawRoundRect(Color.White, Offset(size.width * (0.09f + 0.23f * k), size.height * y), Size(size.width * 0.13f, size.height * 0.09f), CornerRadius(size.width * 0.03f))
            drawPath(Path().apply { moveTo(size.width * 0.40f, size.height * 0.35f); lineTo(size.width * 0.66f, size.height * 0.5f); lineTo(size.width * 0.40f, size.height * 0.65f); close() }, Color.White)
        }
        Text(stringResource(R.string.film_title), fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold)
    }
    Text(stringResource(R.string.film_text), fontSize = 14.sp, lineHeight = 19.sp, color = InkColor, modifier = Modifier.padding(top = 6.dp))
    Box(
        Modifier.padding(top = 10.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFFC7D8)).clickable(role = Role.Button, onClick = onWatch).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center
    ) { Text(stringResource(R.string.film_watch), fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = InkColor) }
}
