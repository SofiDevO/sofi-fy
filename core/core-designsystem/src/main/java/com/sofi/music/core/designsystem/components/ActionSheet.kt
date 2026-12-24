package com.sofi.music.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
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
 * Reliable long-press / “⋯” action sheet.
 *
 * Uses a ModalBottomSheet (same window as the app) instead of a DropdownMenu
 * popup: it cannot be clipped by grids, works over Haze content and is
 * announced correctly by accessibility services.
 *
 * Glass note 22: real backdrop blur is not possible here — Haze can only
 * sample a source drawn in its own window, and ModalBottomSheet renders in a
 * dialog window. The frosted look is approximated with an accent wash, a soft
 * halo (real blur on API 31+) and a specular top line.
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
    val isLandscape = LocalAdaptiveLayout.current.isLandscape
    val body: @Composable (Modifier) -> Unit = { bodyModifier ->
        Box(modifier = bodyModifier) {
            // Accent wash: tinted glass that fades into the theme background.
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                accent.copy(alpha = 0.16f),
                                accent.copy(alpha = 0.04f),
                                Color.Transparent,
                            ),
                        ),
                    ),
            )
            // Soft accent halo behind the title (blur is real on API 31+).
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .size(200.dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.35f), Color.Transparent),
                        ),
                    )
                    .blur(48.dp),
            )
            // Specular top edge, like the floating glass pills.
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(0.6f)
                    .height(1.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color.Transparent, Color.White.copy(alpha = 0.35f), Color.Transparent),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (isLandscape) Modifier else Modifier.navigationBarsPadding())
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

    if (isLandscape) {
        // Compact-height landscape: a bounded, scrollable dialog instead of a
        // bottom sheet that would clip long action lists.
        androidx.compose.ui.window.Dialog(
            onDismissRequest = onDismissRequest,
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(24.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(20.dp))
                        .background(colors.background),
                ) {
                    body(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()))
                    androidx.compose.material3.IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(48.dp),
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Cerrar",
                            tint = colors.textPrimary,
                        )
                    }
                }
            }
        }
    } else {
        ModalBottomSheet(
            onDismissRequest = onDismissRequest,
            containerColor = colors.background,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            dragHandle = {
                BottomSheetDefaults.DragHandle(color = colors.textSecondary.copy(alpha = 0.4f))
            },
        ) {
            body(Modifier.fillMaxWidth())
        }
    }
}
