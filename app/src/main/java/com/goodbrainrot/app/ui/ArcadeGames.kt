package com.goodbrainrot.app.ui

import androidx.compose.runtime.Composable

/**
 * Éclate les bulles — rendu OpenGL (bulles de savon irisées, décors animés par niveau) : voir `ui/bubbles/`.
 * Les règles (niveaux, chrono, score, records) passent toujours par [ArcadeController].
 */
@Composable
fun BubblesScreen(onBack: () -> Unit) = com.goodbrainrot.app.ui.bubbles.BubblesGame(onBack)
