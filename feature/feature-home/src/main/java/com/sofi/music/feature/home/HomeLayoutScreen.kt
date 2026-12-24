package com.sofi.music.feature.home

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveGutter
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.HomeSection
import com.sofi.music.core.model.HomeSectionType

/**
 * Home layout editor: enable/disable, reorder and pick a visual style
 * per section.
 *
 * Visibility uses an eye toggle (show/hide) and order is changed by dragging
 * the handle. Dragging alone is not accessible, so the handle also exposes
 * "Mover arriba/abajo" custom actions for screen readers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeLayoutScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val config by viewModel.homeConfig.collectAsStateWithLifecycle()
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    val bottomPadding = LocalPlayerBottomPadding.current
    val visibleCount = config.sections.count { it.enabled }

    // Drag state. Item heights are keyed by section type so they survive the
    // reordering that happens while dragging.
    var draggingIndex by remember { mutableIntStateOf(-1) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<HomeSectionType, Int>() }
    val latestConfig by rememberUpdatedState(config)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = { Text("Página de inicio", color = colors.textPrimary) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = colors.textPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = LocalAdaptiveGutter.current),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding + 24.dp),
        ) {
            item {
                Column {
                    Text(
                        "Activa, oculta y ordena las secciones de tu Home.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        "$visibleCount de ${config.sections.size} secciones visibles · arrastra el asa para reordenar",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
            }

            itemsIndexed(
                items = config.sections,
                key = { _, section -> section.type.name },
            ) { index, section ->
                val dragging = draggingIndex == index
                // Same-key items survive reordering, so the drag coroutine must
                // read the current index, not the one it was created with.
                val latestIndex by rememberUpdatedState(index)
                SectionEditor(
                    section = section,
                    index = index,
                    lastIndex = config.sections.lastIndex,
                    accent = accent,
                    onMoveUp = { viewModel.moveSection(index, -1) },
                    onMoveDown = { viewModel.moveSection(index, +1) },
                    onToggle = { viewModel.toggleSection(section.type) },
                    onStyle = { viewModel.setSectionStyle(section.type, it) },
                    onSize = { viewModel.setSectionSize(section.type, it) },
                    onMeasured = { itemHeights[section.type] = it },
                    modifier = Modifier
                        .then(if (dragging) Modifier else Modifier.animateItem())
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (dragging) dragOffset else 0f
                        },
                    dragHandleModifier = Modifier.pointerInput(section.type.name) {
                        detectDragGestures(
                            onDragStart = {
                                draggingIndex = latestIndex
                                dragOffset = 0f
                            },
                            onDrag = { change, amount ->
                                change.consume()
                                dragOffset += amount.y
                                val current = draggingIndex
                                if (current < 0) return@detectDragGestures
                                val sections = latestConfig.sections
                                val height = itemHeights[sections[current].type]
                                    ?: return@detectDragGestures
                                if (dragOffset > height / 2f && current < sections.lastIndex) {
                                    viewModel.moveSection(current, +1)
                                    draggingIndex = current + 1
                                    dragOffset -= height
                                } else if (dragOffset < -height / 2f && current > 0) {
                                    viewModel.moveSection(current, -1)
                                    draggingIndex = current - 1
                                    dragOffset += height
                                }
                            },
                            onDragEnd = {
                                draggingIndex = -1
                                dragOffset = 0f
                            },
                            onDragCancel = {
                                draggingIndex = -1
                                dragOffset = 0f
                            },
                        )
                    },
                )
            }

            item {
                TextButton(onClick = viewModel::resetLayout) {
                    Text("Restaurar diseño predeterminado", color = accent)
                }
            }
        }
    }
}

@Composable
private fun SectionEditor(
    section: HomeSection,
    index: Int,
    lastIndex: Int,
    accent: Color,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onToggle: () -> Unit,
    onStyle: (com.sofi.music.core.model.HomeSectionStyle) -> Unit,
    onSize: (com.sofi.music.core.model.HomeSectionSize) -> Unit,
    onMeasured: (Int) -> Unit,
    modifier: Modifier = Modifier,
    dragHandleModifier: Modifier = Modifier,
) {
    val colors = LocalBaseThemeColors.current
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { onMeasured(it.size.height) },
    ) {
        Column(modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        section.type.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        if (section.enabled) "Visible en Home" else "Oculta",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary,
                    )
                }
                // Eye toggle: clearer than a switch for show/hide, and it has a
                // real off state (outlined eye) instead of a low-contrast track.
                IconButton(onClick = onToggle) {
                    Icon(
                        imageVector = if (section.enabled) {
                            Icons.Default.Visibility
                        } else {
                            Icons.Default.VisibilityOff
                        },
                        contentDescription = if (section.enabled) "Ocultar sección" else "Mostrar sección",
                        tint = if (section.enabled) accent else colors.textSecondary,
                    )
                }
                // Drag handle: 48 dp target, with accessible move actions.
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics {
                            contentDescription = "Reordenar ${section.type.title}"
                            customActions = listOfNotNull(
                                if (index > 0) {
                                    CustomAccessibilityAction("Mover arriba") {
                                        onMoveUp()
                                        true
                                    }
                                } else {
                                    null
                                },
                                if (index < lastIndex) {
                                    CustomAccessibilityAction("Mover abajo") {
                                        onMoveDown()
                                        true
                                    }
                                } else {
                                    null
                                },
                            )
                        }
                        .then(dragHandleModifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.DragHandle,
                        contentDescription = null,
                        tint = colors.textSecondary,
                    )
                }
            }

            if (section.enabled) {
                Spacer(Modifier.size(8.dp))
                Text(
                    "Estilo",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.size(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    section.type.allowedStyles().forEach { style ->
                        GlassChip(
                            label = style.label,
                            selected = section.style == style,
                            onClick = { onStyle(style) },
                        )
                    }
                }

                // Density/size per section.
                Spacer(Modifier.size(10.dp))
                Text(
                    "Tamaño",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
                Spacer(Modifier.size(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    com.sofi.music.core.model.HomeSectionSize.entries.forEach { size ->
                        GlassChip(
                            label = size.label,
                            selected = section.size == size,
                            onClick = { onSize(size) },
                        )
                    }
                }
            }
        }
    }
}
