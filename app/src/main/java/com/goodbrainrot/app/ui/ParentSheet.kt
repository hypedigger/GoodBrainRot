package com.goodbrainrot.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.goodbrainrot.app.R

/** Une phrase pour les parents, avant la question du téléphone. */
@Composable
internal fun ParentSheet(why: String, yes: String, no: String, canYes: Boolean, icon: DrawScope.() -> Unit, onYes: () -> Unit, onNo: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color(0x99201536)).clickable(remember { MutableInteractionSource() }, null) { }.unbleed().padding(18.dp), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 500.dp).quizPaper(23, 28.dp, lift = 10.dp).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Canvas(Modifier.size(30.dp)) { icon() }
                QuizText(stringResource(R.string.parrot_parents), maxSp = 22f)
            }
            QuizText(why, maxSp = 17f, minSp = 13f, maxLines = 9, weight = FontWeight.Medium)
            if (canYes) SheetKey(yes, Color(0xFF3FB673), Color.White, onYes)
            SheetKey(no, Color(0xFFEDE6F5), QuizInk, onNo)
        }
    }
}

@Composable
private fun SheetKey(label: String, color: Color, ink: Color, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 50.dp).quizPaper(label.length, 18.dp, color = color, lift = 2.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        QuizText(label, maxSp = 18f, color = ink, weight = FontWeight.Bold)
    }
}
