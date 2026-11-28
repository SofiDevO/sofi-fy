package com.sofi.music.core.designsystem.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors

/** One row inside [ActionSheet]. */
data class SheetAction(
    val label: String,
    val icon: ImageVector,
    val enabled: Boolean = true,
    /** Close the sheet before running the action (default). */
    val dismissOnClick: Boolean = true,
    /** Optional icon tint (e.g. [FavoriteRed]) instead of the accent. */
    val tint: Color? = null,
    val onClick: () -> Unit,
)

/**
 * Reliable long-press / “⋯” action sheet (Fase 7 / R2-5).
 *
 * Uses a ModalBottomSheet (same window as the app) instead of a DropdownMenu
 * popup: it cannot be clipped by grids, works over Haze content and is
 * announced correctly by accessibility services.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(
    visible: Boolean,
    actions: List<SheetAction>,
    onDismissRequest: () -> Unit,
    title: String? = null,
) {
    if (!visible) return
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        containerColor = colors.surfaceBase,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp),
        ) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
            actions.forEach { action ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = action.enabled) {
                            if (action.dismissOnClick) onDismissRequest()
                            action.onClick()
                        }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = action.icon,
                        contentDescription = null,
                        tint = if (action.enabled) action.tint ?: accent else colors.textSecondary,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (action.enabled) colors.textPrimary else colors.textSecondary,
                    )
                }
            }
        }
    }
}
