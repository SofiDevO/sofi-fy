package com.sofi.music.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/**
 * Base themes: the user-selectable foundation colors of the app (UC-09).
 * The accent is dynamic (album artwork), the base is chosen here.
 */
enum class BaseTheme(
    val displayName: String,
    val background: Color,
    val surfaceBase: Color,
    val glassTint: Color,
    val textPrimary: Color,
    val textSecondary: Color,
) {
    Midnight(
        "Midnight",
        background = Color(0xFF0D1117),
        surfaceBase = Color(0xFF161B22),
        glassTint = Color(0xFF21262D),
        textPrimary = Color(0xFFE6EDF3),
        // Elevated so secondary text keeps ≥4.5:1 even over a high-contrast
        // glass chip (white wash @0.12), not just over the plain surface.
        textSecondary = Color(0xFF9EA6B0),
    ),
    Obsidian(
        "Obsidian",
        background = Color(0xFF000000),
        surfaceBase = Color(0xFF0A0A0C),
        glassTint = Color(0xFF17171A),
        textPrimary = Color(0xFFF2F2F2),
        textSecondary = Color(0xFF9E9EA6),
    ),
    Charcoal(
        "Charcoal",
        background = Color(0xFF1B1B1F),
        surfaceBase = Color(0xFF232329),
        glassTint = Color(0xFF2C2C34),
        textPrimary = Color(0xFFEAEAEA),
        textSecondary = Color(0xFFACACB4),
    ),
    Navy(
        "Navy",
        background = Color(0xFF0A1128),
        surfaceBase = Color(0xFF101A35),
        glassTint = Color(0xFF16223F),
        textPrimary = Color(0xFFE8EEF7),
        textSecondary = Color(0xFF8FA3C4),
    ),
    Forest(
        "Forest",
        background = Color(0xFF0B1E17),
        surfaceBase = Color(0xFF12281F),
        glassTint = Color(0xFF183328),
        textPrimary = Color(0xFFE7F2EC),
        textSecondary = Color(0xFF8FB3A4),
    ),
    Wine(
        "Wine",
        background = Color(0xFF1A0E1B),
        surfaceBase = Color(0xFF241427),
        glassTint = Color(0xFF2E1B31),
        textPrimary = Color(0xFFF2E9F3),
        textSecondary = Color(0xFFB49BB8),
    ),
    Custom(
        "Custom",
        background = Color(0xFF0D1117),
        surfaceBase = Color(0xFF161B22),
        glassTint = Color(0xFF21262D),
        textPrimary = Color(0xFFE6EDF3),
        // Same accessibility floor as Midnight (see comment above).
        textSecondary = Color(0xFF9EA6B0),
    ),
}

/** Fallback accent when artwork has no usable color (logo violet). */
val DefaultAccent = Color(0xFF8B5CF6)
val AccentOnDarkText = Color(0xFFFFFFFF)
