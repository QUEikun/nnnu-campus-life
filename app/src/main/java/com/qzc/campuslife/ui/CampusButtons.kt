package com.qzc.campuslife.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

/** Material buttons keep their native focus, disabled state, ripple and accessibility,
 * while sharing the same short key-travel animation as the custom home controls.
 */
@Composable
internal fun CampusButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    Button(onClick = onClick, modifier = modifier.keyTravel(interaction, enabled),
        enabled = enabled, shape = MaterialTheme.shapes.medium,
        contentPadding = contentPadding, interactionSource = interaction, content = content)
}

@Composable
internal fun CampusOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(onClick = onClick, modifier = modifier.keyTravel(interaction, enabled),
        enabled = enabled, shape = MaterialTheme.shapes.medium,
        contentPadding = contentPadding, interactionSource = interaction, content = content)
}
