package com.sofi.music.feature.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.components.GlassIconButton
import com.sofi.music.core.designsystem.components.GlassSurface
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.designsystem.theme.LocalPlayerBottomPadding
import com.sofi.music.core.model.HomeSection

/**
 * Home layout editor (Fase 7): enable/disable, reorder and pick a visual style
 * per section — carousel, grid, banner, circular artists or list.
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
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomPadding + 24.dp),
        ) {
            item {
                Text(
                    "Activa las secciones que quieras, cámbialas de orden y elige su aspecto.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                )
            }

            itemsIndexed(
                items = config.sections,
                key = { _, section -> section.type.name },
            ) { index, section ->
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
) {
    val colors = LocalBaseThemeColors.current
    GlassSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        section.type.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        if (section.enabled) "Visible" else "Oculta",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                GlassIconButton(
                    icon = Icons.Default.ArrowUpward,
                    contentDescription = "Subir",
                    onClick = onMoveUp,
                    size = 34,
                    tint = if (index > 0) colors.textPrimary else colors.textSecondary,
                )
                Spacer(Modifier.size(4.dp))
                GlassIconButton(
                    icon = Icons.Default.ArrowDownward,
                    contentDescription = "Bajar",
                    onClick = onMoveDown,
                    size = 34,
                    tint = if (index < lastIndex) colors.textPrimary else colors.textSecondary,
                )
                Spacer(Modifier.size(8.dp))
                Switch(
                    checked = section.enabled,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(checkedThumbColor = accent),
                )
            }

            if (section.enabled) {
                Spacer(Modifier.size(10.dp))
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

                // P1-4: density/size per section.
                Spacer(Modifier.size(8.dp))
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
