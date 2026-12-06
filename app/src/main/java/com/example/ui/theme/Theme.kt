package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class DropPulseExtendedColors(
    val border: Color,
    val warning: Color,
    val warningContainer: Color,
    val warningOnContainer: Color,
    val success: Color,
    val successContainer: Color,
    val successOnContainer: Color,
    val logTerminalBg: Color,
    val logTerminalText: Color
)

val LightExtendedColors = DropPulseExtendedColors(
    border = HairlineBorder,
    warning = AmberWarning,
    warningContainer = AmberContainer,
    warningOnContainer = AmberDeep,
    success = EmeraldPrimary,
    successContainer = EmeraldContainer,
    successOnContainer = EmeraldDeep,
    logTerminalBg = Color(0xFF0F172A),
    logTerminalText = Color(0xFFE2E8F0)
)

val DarkExtendedColors = DropPulseExtendedColors(
    border = DarkBorder,
    warning = Color(0xFFFBBF24),
    warningContainer = Color(0xFF3A2A0B),
    warningOnContainer = Color(0xFFFDE68A),
    success = EmeraldBright,
    successContainer = Color(0xFF0A3A2B),
    successOnContainer = Color(0xFFA7F3D0),
    logTerminalBg = Color(0xFF070C0A),
    logTerminalText = Color(0xFFD6E2DD)
)

val LocalDropPulseColors = staticCompositionLocalOf { LightExtendedColors }

private val DropPulseLightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldDeep,
    secondary = CobaltSecondary,
    onSecondary = Color.White,
    secondaryContainer = CobaltContainer,
    onSecondaryContainer = Color(0xFF1E3A8A),
    tertiary = AmberWarning,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberDeep,
    background = AlabasterCanvas,
    onBackground = DeepSlateInk,
    surface = PureWhiteSurface,
    onSurface = DeepSlateInk,
    surfaceVariant = SoftSageSurface,
    onSurfaceVariant = MutedGraphite,
    outline = HairlineBorder,
    outlineVariant = Color(0xFFD5DED3),
    error = CoralError,
    onError = Color.White,
    errorContainer = CoralContainer,
    onErrorContainer = Color(0xFF991B1B)
)

private val DropPulseDarkColorScheme = darkColorScheme(
    primary = EmeraldBright,
    onPrimary = Color(0xFF042F21),
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = Color(0xFF93C5FD),
    onSecondary = Color(0xFF0F265C),
    secondaryContainer = Color(0xFF1E3A8A),
    onSecondaryContainer = Color(0xFFDBEAFE),
    background = DarkCanvas,
    onBackground = DarkInk,
    surface = DarkSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkMuted,
    outline = DarkBorder,
    error = Color(0xFFF87171),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = Color(0xFFFEE2E2)
)

val DropPulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun DropPulseTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DropPulseDarkColorScheme else DropPulseLightColorScheme
    val extended = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalDropPulseColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = DropPulseShapes,
            content = content
        )
    }
}
