package com.sofi.music.feature.playlists

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sofi.music.core.designsystem.components.GlassChip
import com.sofi.music.core.designsystem.theme.LocalAccent
import com.sofi.music.core.designsystem.theme.LocalAdaptiveLayout
import com.sofi.music.core.designsystem.theme.LocalBaseThemeColors
import com.sofi.music.core.model.RuleCombinator
import com.sofi.music.core.model.SmartField
import com.sofi.music.core.model.SmartOperator
import com.sofi.music.core.model.SmartPlaylist
import com.sofi.music.core.model.SmartRule
import com.sofi.music.core.model.SmartRuleSet

private const val DEFAULT_SMART_VALUE = "4"

@Composable
internal fun SmartPlaylistEditorDialog(
    initial: SmartPlaylist? = null,
    genreSuggestions: List<String> = emptyList(),
    artistSuggestions: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (name: String, description: String?, rules: SmartRuleSet) -> Unit,
) {
    val colors = LocalBaseThemeColors.current
    val accent = LocalAccent.current
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var description by remember(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    var combinator by remember(initial?.id) {
        mutableStateOf(initial?.rules?.combinator ?: RuleCombinator.AND)
    }
    val rules = remember(initial?.id) {
        mutableStateListOf<SmartRule>().apply {
            val source = initial?.rules?.rules
            if (source.isNullOrEmpty()) {
                add(
                    SmartRule(
                        field = SmartField.RATING,
                        op = SmartOperator.GTE,
                        value = DEFAULT_SMART_VALUE,
                    ),
                )
            } else {
                addAll(source)
            }
        }
    }
    var error by remember(initial?.id) { mutableStateOf<String?>(null) }

    val isLandscape = LocalAdaptiveLayout.current.isLandscape

    val body: @Composable () -> Unit = {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it; error = null },
                label = { Text("Nombre") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Descripción (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Se recalcula sola desde tu biblioteca local; nunca se sincroniza.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
            )
            Text("Combinar reglas", color = colors.textSecondary, style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip(
                    label = "Todas (AND)",
                    selected = combinator == RuleCombinator.AND,
                    onClick = { combinator = RuleCombinator.AND },
                )
                GlassChip(
                    label = "Cualquiera (OR)",
                    selected = combinator == RuleCombinator.OR,
                    onClick = { combinator = RuleCombinator.OR },
                )
            }

            rules.forEachIndexed { index, rule ->
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DropdownSelector(
                            modifier = Modifier.weight(1f),
                            selected = rule.field,
                            options = SmartField.entries,
                            optionLabel = { fieldLabel(it) },
                            onSelect = { field ->
                                val ops = operatorsFor(field)
                                val op = if (rule.op in ops) rule.op else ops.first()
                                val defaultValue = when (field) {
                                    SmartField.FAVORITE -> "true"
                                    SmartField.RATING ->
                                        rule.value.toIntOrNull()?.takeIf { it in 0..5 }?.toString() ?: "4"
                                    SmartField.PLAY_COUNT ->
                                        rule.value.toIntOrNull()?.takeIf { it >= 0 }?.toString() ?: "1"
                                    SmartField.LAST_PLAYED_DAYS, SmartField.DATE_ADDED_DAYS ->
                                        rule.value.toLongOrNull()?.takeIf { it >= 0 }?.toString() ?: "30"
                                    SmartField.YEAR ->
                                        rule.value.toIntOrNull()?.takeIf { it in 1000..9999 }?.toString() ?: ""
                                    SmartField.GENRE, SmartField.ARTIST -> rule.value
                                }
                                rules[index] = SmartRule(
                                    field = field,
                                    op = op,
                                    value = if (op == SmartOperator.IN) "" else defaultValue,
                                    values = if (op == SmartOperator.IN) rule.values else emptyList(),
                                )
                                error = null
                            },
                        )
                        IconButton(onClick = { rules.removeAt(index) }) {
                            Icon(Icons.Default.Delete, "Quitar regla", tint = colors.textSecondary)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        DropdownSelector(
                            modifier = Modifier.weight(1f),
                            selected = rule.op,
                            options = operatorsFor(rule.field),
                            optionLabel = { operatorLabel(it) },
                            onSelect = { op ->
                                val currentText = rule.displayValue()
                                rules[index] = rule.copy(
                                    op = op,
                                    value = if (op == SmartOperator.IN) "" else currentText,
                                    values = if (op == SmartOperator.IN) {
                                        currentText.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                                    } else {
                                        emptyList()
                                    },
                                )
                                error = null
                            },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            if (rule.field == SmartField.FAVORITE) {
                                DropdownSelector(
                                    selected = rule.value.ifBlank { "true" },
                                    options = listOf("true", "false"),
                                    optionLabel = { if (it == "true") "Sí (en favoritos)" else "No (no favoritos)" },
                                    onSelect = { selected ->
                                        rules[index] = rule.copy(value = selected, values = emptyList())
                                        error = null
                                    },
                                )
                            } else {
                                OutlinedTextField(
                                    value = rule.displayValue(),
                                    onValueChange = { text ->
                                        rules[index] = rule.withValue(text)
                                        error = null
                                    },
                                    label = { Text(valueHint(rule.field, rule.op)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                val suggestions = smartSuggestionsFor(rule, genreSuggestions, artistSuggestions)
                                if (suggestions.isNotEmpty()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 4.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        suggestions.forEach { suggestion ->
                                            Text(
                                                text = suggestion,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        rules[index] = rule.withSuggestion(suggestion)
                                                        error = null
                                                    }
                                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            TextButton(
                onClick = {
                    rules.add(SmartRule(SmartField.ARTIST, SmartOperator.EQ, ""))
                    error = null
                },
            ) {
                Icon(Icons.Default.Add, null, tint = accent)
                Spacer(Modifier.size(4.dp))
                Text("Agregar regla", color = accent)
            }
            if (rules.isEmpty()) {
                Text(
                    "Sin reglas = todas las canciones de la biblioteca.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }
            error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    val dialogTitle: @Composable () -> Unit = {
        Text(
            if (initial == null) "Nueva smart playlist" else "Editar smart playlist",
            color = colors.textPrimary,
        )
    }

    val confirm: @Composable () -> Unit = {
        TextButton(onClick = {
            val trimmedName = name.trim()
            if (trimmedName.isEmpty()) {
                error = "El nombre es obligatorio."
                return@TextButton
            }
            val invalidRule = rules.mapIndexedNotNull { index, rule ->
                validateRule(rule)?.let { "Regla ${index + 1}: $it" }
            }.firstOrNull()
            if (invalidRule != null) {
                error = invalidRule
                return@TextButton
            }
            onSave(
                trimmedName,
                description.trim().takeIf { it.isNotEmpty() },
                SmartRuleSet(combinator = combinator, rules = rules.toList()),
            )
        }) { Text("Guardar", color = accent) }
    }

    val cancel: @Composable () -> Unit = {
        TextButton(onClick = onDismiss) { Text("Cancelar") }
    }

    if (isLandscape) {
        // Landscape: bounded full-height dialog so the rules and suggestions
        // stay reachable in compact-height windows.
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(24.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.surfaceBase)
                        .padding(20.dp),
                ) {
                    dialogTitle()
                    Spacer(Modifier.size(8.dp))
                    Box(modifier = Modifier.weight(1f)) { body() }
                    Spacer(Modifier.size(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        cancel()
                        Spacer(Modifier.size(8.dp))
                        confirm()
                    }
                }
            }
        }
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { dialogTitle() },
            text = { body() },
            confirmButton = { confirm() },
            dismissButton = { cancel() },
        )
    }
}

@Composable
private fun <T> DropdownSelector(
    selected: T,
    options: List<T>,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        ) {
            Text(
                optionLabel(selected),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelect(option)
                    },
                )
            }
        }
    }
}

private fun fieldLabel(field: SmartField): String = when (field) {
    SmartField.RATING -> "Valoración"
    SmartField.FAVORITE -> "Favoritos"
    SmartField.PLAY_COUNT -> "Reproducciones"
    SmartField.LAST_PLAYED_DAYS -> "Días sin escuchar"
    SmartField.DATE_ADDED_DAYS -> "Días desde añadida"
    SmartField.GENRE -> "Género"
    SmartField.YEAR -> "Año"
    SmartField.ARTIST -> "Artista"
}

private fun operatorLabel(op: SmartOperator): String = when (op) {
    SmartOperator.GTE -> "≥"
    SmartOperator.LTE -> "≤"
    SmartOperator.EQ -> "="
    SmartOperator.IN -> "en lista"
    SmartOperator.NOT_PLAYED_SINCE -> "sin escuchar hace"
    SmartOperator.ADDED_WITHIN -> "añadida hace"
}

private fun operatorsFor(field: SmartField): List<SmartOperator> = when (field) {
    SmartField.RATING, SmartField.PLAY_COUNT ->
        listOf(SmartOperator.GTE, SmartOperator.LTE, SmartOperator.EQ)
    SmartField.FAVORITE -> listOf(SmartOperator.EQ)
    SmartField.LAST_PLAYED_DAYS -> listOf(SmartOperator.NOT_PLAYED_SINCE)
    SmartField.DATE_ADDED_DAYS -> listOf(SmartOperator.ADDED_WITHIN)
    SmartField.GENRE, SmartField.ARTIST, SmartField.YEAR ->
        listOf(SmartOperator.EQ, SmartOperator.IN)
}

private fun valueHint(field: SmartField, op: SmartOperator): String = when {
    op == SmartOperator.IN -> "Valores separados por coma"
    field == SmartField.RATING -> "0 a 5"
    field == SmartField.FAVORITE -> "Sí o No"
    field == SmartField.PLAY_COUNT -> "Cantidad mínima/máxima"
    field == SmartField.LAST_PLAYED_DAYS -> "Días (ej. 30)"
    field == SmartField.DATE_ADDED_DAYS -> "Días (ej. 7)"
    field == SmartField.GENRE -> "Género exacto"
    field == SmartField.YEAR -> "Año (ej. 1999)"
    field == SmartField.ARTIST -> "Artista exacto"
    else -> "Valor"
}

private fun SmartRule.displayValue(): String =
    if (op == SmartOperator.IN) values.joinToString(", ") else value

private fun smartSuggestionsFor(
    rule: SmartRule,
    genres: List<String>,
    artists: List<String>,
): List<String> {
    val source = when (rule.field) {
        SmartField.GENRE -> genres
        SmartField.ARTIST -> artists
        else -> return emptyList()
    }
    if (source.isEmpty()) return emptyList()
    val query = when (rule.op) {
        SmartOperator.IN -> rule.displayValue().substringAfterLast(',').trim()
        else -> rule.displayValue().trim()
    }
    val matches = if (query.isEmpty()) source else source.filter { it.contains(query, ignoreCase = true) }
    // Don't suggest the exact value already selected.
    val currentExact = query.lowercase()
    return matches
        .filterNot { it.equals(currentExact, ignoreCase = true) && query.isNotEmpty() }
        .take(5)
}

private fun SmartRule.withSuggestion(suggestion: String): SmartRule = when (op) {
    SmartOperator.IN -> {
        val parts = displayValue().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        if (parts.isEmpty()) {
            copy(value = "", values = listOf(suggestion))
        } else {
            parts[parts.lastIndex] = suggestion
            val unique = parts.distinct()
            copy(value = "", values = unique)
        }
    }
    else -> copy(value = suggestion, values = emptyList())
}

private fun SmartRule.withValue(text: String): SmartRule =
    if (op == SmartOperator.IN) {
        copy(
            value = "",
            values = text.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        )
    } else {
        copy(value = text.trim(), values = emptyList())
    }

private fun validateRule(rule: SmartRule): String? = when (rule.field) {
    SmartField.RATING -> {
        val value = rule.value.toIntOrNull()
        if (value == null || value !in 0..5) "la valoración debe ser un número entre 0 y 5." else null
    }
    SmartField.FAVORITE -> {
        if (rule.value != "true" && rule.value != "false") "elige Sí o No." else null
    }
    SmartField.PLAY_COUNT -> {
        val value = rule.value.toIntOrNull()
        if (value == null || value < 0) "las reproducciones deben ser un número entero ≥ 0." else null
    }
    SmartField.LAST_PLAYED_DAYS -> {
        val value = rule.value.toLongOrNull()
        if (value == null || value < 0) "los días deben ser un número entero ≥ 0." else null
    }
    SmartField.DATE_ADDED_DAYS -> {
        val value = rule.value.toLongOrNull()
        if (value == null || value < 0) "los días deben ser un número entero ≥ 0." else null
    }
    SmartField.YEAR -> {
        val values = if (rule.op == SmartOperator.IN) rule.values else listOf(rule.value)
        if (values.isEmpty() || values.any { it.toIntOrNull()?.let { y -> y !in 1000..9999 } != false }) {
            "el año debe ser un número entre 1000 y 9999."
        } else {
            null
        }
    }
    SmartField.GENRE, SmartField.ARTIST -> {
        if (rule.op == SmartOperator.IN) {
            if (rule.values.isEmpty()) "agrega al menos un valor." else null
        } else if (rule.value.isBlank()) {
            "el texto es obligatorio."
        } else {
            null
        }
    }
}
