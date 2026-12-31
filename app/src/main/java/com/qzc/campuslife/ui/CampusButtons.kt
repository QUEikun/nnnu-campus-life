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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape

/** Material buttons keep their native focus, disabled state, ripple and accessibility,
 * while sharing theme glass and the same short key-travel animation.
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
    val useGlass = LocalGlobalGlassEnabled.current && enabled
    val shape = MaterialTheme.shapes.medium
    val travel = modifier.keyTravel(interaction, enabled)
    val material = if (useGlass) travel.globalGlassMaterial(shape, emphasis = true) else travel
    val colors = if (useGlass) ButtonDefaults.buttonColors(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.primary
    ) else ButtonDefaults.buttonColors()
    Button(
        onClick = onClick, modifier = material, colors = colors,
        enabled = enabled, shape = shape,
        contentPadding = contentPadding, interactionSource = interaction, content = content
    )
}

@Composable
internal fun CampusOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    shape: Shape = MaterialTheme.shapes.medium,
    content: @Composable RowScope.() -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val useGlass = LocalGlobalGlassEnabled.current && enabled
    val travel = modifier.keyTravel(interaction, enabled)
    val material = if (useGlass) travel.globalGlassMaterial(shape) else travel
    if (useGlass) {
        OutlinedButton(
            onClick = onClick, modifier = material, enabled = enabled, shape = shape,
            border = null, contentPadding = contentPadding, interactionSource = interaction, content = content
        )
    } else {
        OutlinedButton(
            onClick = onClick, modifier = material, enabled = enabled, shape = shape,
            contentPadding = contentPadding, interactionSource = interaction, content = content
        )
    }
}
