package com.sofi.music.core.designsystem.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sofi.music.core.designsystem.R
import dev.chrisbanes.haze.HazeState

/** Dynamic color carriers exposed through CompositionLocals. */
data class BaseThemeColors(
    val background: Color,
    val surfaceBase: Color,
    val glassTint: Color,
    val textPrimary: Color,
    val textSecondary: Color,
)

val LocalAccent: ProvidableCompositionLocal<Color> =
    staticCompositionLocalOf { DefaultAccent }

/**
 * Fixed favorite red: the heart must not follow the artwork accent, otherwise
 * it can disappear over album covers with a similar hue.
 */
val FavoriteRed = Color(0xFFE63328)

/**
 * Glassmorphism user preferences (UC-09 / Fase 7): how strong the glass effect
 * is and whether legibility overrides the approved mockup look.
 */
data class GlassSettings(
    /** Multiplier over every glass tint/border opacity. 0 = flat surfaces. */
    val intensity: Float = 1f,
    /** Raises opacity and borders for contrast-sensitive users. */
    val highContrast: Boolean = false,
) {
    companion object {
        /** Extra opacity applied when high contrast is enabled. */
        const val HIGH_CONTRAST_BOOST = 1.6f
    }
}

val LocalGlassSettings: ProvidableCompositionLocal<GlassSettings> =
    staticCompositionLocalOf { GlassSettings() }

/**
 * Bottom space covered by the floating mini player + glass bottom bar.
 * The app shell provides a value that changes with what is visible so every
 * scrollable screen can keep its last item above the overlay.
 */
val LocalPlayerBottomPadding: ProvidableCompositionLocal<Dp> =
    compositionLocalOf { 0.dp }

/**
 * V1.1-3: global animations switch (UC-09). When false, marquees stay static,
 * equalizer bars render frozen mid-state and animated transitions snap.
 */
val LocalAnimationsEnabled: ProvidableCompositionLocal<Boolean> =
    staticCompositionLocalOf { true }

/**
 * Optional Haze state for real backdrop blur (Fase 7). Provided by the app
 * shell; GlassSurface only consumes it when `blurBackdrop = true`, so cards
 * inside scrolling lists never pay the rendering cost.
 */
val LocalHazeState: ProvidableCompositionLocal<HazeState?> =
    staticCompositionLocalOf { null }

val LocalBaseThemeColors: ProvidableCompositionLocal<BaseThemeColors> =
    staticCompositionLocalOf {
        BaseThemeColors(
            background = BaseTheme.Midnight.background,
            surfaceBase = BaseTheme.Midnight.surfaceBase,
            glassTint = BaseTheme.Midnight.glassTint,
            textPrimary = BaseTheme.Midnight.textPrimary,
            textSecondary = BaseTheme.Midnight.textSecondary,
        )
    }

/**
 * Root theme. Base colors from the selected [BaseTheme]; [accent] comes from
 * album artwork (Palette extraction, see core-ui ArtworkColorExtractor).
 *
 * AuroraBackground renders the layered glow typical of the approved mockups:
 * the accent glows from top corners over the dark base.
 */
@Composable
fun SoFiTheme(
    baseTheme: BaseTheme = BaseTheme.Midnight,
    customBaseColor: Color? = null,
    accent: Color = DefaultAccent,
    glassSettings: GlassSettings = GlassSettings(),
    animationsEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colors = BaseThemeColors(
        background = customBaseColor ?: baseTheme.background,
        surfaceBase = baseTheme.surfaceBase,
        glassTint = baseTheme.glassTint,
        textPrimary = baseTheme.textPrimary,
        textSecondary = baseTheme.textSecondary,
    )

    val colorScheme = darkColorScheme(
        primary = accent,
        onPrimary = Color.White,
        secondary = accent.copy(alpha = 0.8f),
        background = colors.background,
        surface = colors.surfaceBase,
        onBackground = colors.textPrimary,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.glassTint,
        outline = Color.White.copy(alpha = 0.12f),
    )

    CompositionLocalProvider(
        LocalAccent provides accent,
        LocalBaseThemeColors provides colors,
        LocalGlassSettings provides glassSettings,
        LocalAnimationsEnabled provides animationsEnabled,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SoFiTypography,
            shapes = SoFiShapes,
            content = content,
        )
    }
}

/** Aurora glow background: two radial accent glows over the dark base. */
@Composable
fun AuroraBackground(
    modifier: Modifier = Modifier,
    accent: Color = LocalAccent.current,
    base: Color = LocalBaseThemeColors.current.background,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(base),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.22f),
                            Color.Transparent,
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        radius = 700f,
                        colors = listOf(
                            accent.copy(alpha = 0.12f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        content()
    }
}

/**
 * Inter (OFL) bundled in res/font — P1-11. Modern, highly legible UI face with
 * tabular-friendly proportions; no runtime font download is used.
 */
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

val SoFiTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
    ),
)

val SoFiShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(32.dp),
)
