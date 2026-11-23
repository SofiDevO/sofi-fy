package com.sofi.music.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors

/**
 * Solid context menu (long-press / “⋯”) for lists and cards (Fase 7).
 *
 * Popups live in their own window, so backdrop blur cannot reach them — a
 * near-opaque container is what keeps every action legible over artwork.
 */
@Composable
fun GlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier.background(Color(0xFF14181F)),
        shape = RoundedCornerShape(18.dp),
        containerColor = Color(0xFF14181F),
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        content = content,
    )
}

@Composable
fun ContextMenuItem(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                color = if (enabled) colors.textPrimary else colors.textSecondary,
            )
        },
        leadingIcon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) accent else colors.textSecondary,
            )
        },
        enabled = enabled,
        onClick = onClick,
    )
}
