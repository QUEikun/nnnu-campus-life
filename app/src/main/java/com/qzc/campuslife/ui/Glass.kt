package com.qzc.campuslife.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

/** A quiet, opaque canvas. No blur, gradients or bitmap backdrop. */
@Composable
internal fun CampusBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
}

/** Surfaces distinguish content from the page, not one feature from another. */
@Composable
internal fun Modifier.campusSurface(primary: Boolean = false): Modifier {
    val colors = MaterialTheme.colorScheme
    val shape = if (primary) MaterialTheme.shapes.large else MaterialTheme.shapes.medium
    return this.clip(shape)
        .background(colors.surface)
        .border(1.dp, colors.outlineVariant.copy(alpha = if (primary) 0.95f else 0.70f), shape)
}
