package com.goodbrainrot.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.goodbrainrot.app.R

@Composable
fun WarningScreen(onContinue: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // téléphone tenu en paysage : la carte et le bouton côte à côte, pour que le bouton soit à l'écran d'emblée
        if (maxWidth > maxHeight && maxHeight < 500.dp) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                WarningCard(Modifier.weight(1f), compact = true)
                Button(
                    onClick = onContinue,
                    modifier = Modifier
                        .padding(start = 20.dp)
                        .width(220.dp)
                        .heightIn(min = 64.dp)
                ) {
                    Text(text = stringResource(R.string.warning_continue), fontSize = 20.sp, textAlign = TextAlign.Center)
                }
            }
        } else WarningPortrait(onContinue)
    }
}

@Composable
private fun WarningPortrait(onContinue: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            // défilement de secours : avec une grande police, le bouton « continuer »
            // sortait de l'écran (quand tout tient, le contenu reste centré comme avant)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        WarningCard(Modifier.fillMaxWidth(), compact = false)
        Button(
            onClick = onContinue,
            modifier = Modifier
                .padding(top = 32.dp)
                .fillMaxWidth()
                .height(64.dp)
        ) {
            Text(text = stringResource(R.string.warning_continue), fontSize = 20.sp)
        }
    }
}

@Composable
private fun WarningCard(modifier: Modifier, compact: Boolean) {
        Card(
            modifier = modifier,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = if (compact) 16.dp else 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_warning),
                    contentDescription = null,
                    modifier = Modifier.height(if (compact) 56.dp else 72.dp)
                )
                Text(
                    text = stringResource(R.string.warning_title),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Text(
                    text = stringResource(R.string.warning_text),
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 26.sp,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
}
