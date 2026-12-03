package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.data.model.AssistantPersona

@Immutable
data class AssistantAccentColors(
    val auraGlowStart: Color,
    val auraGlowEnd: Color,
    val companionBackground: Color,
    val onlineDot: Color,
    val warningAccent: Color
)

val LocalAssistantColors = staticCompositionLocalOf {
    AssistantAccentColors(
        auraGlowStart = ElitaPrimary,
        auraGlowEnd = ElitaSecondary,
        companionBackground = ElitaAuraBg,
        onlineDot = StatusOnline,
        warningAccent = StatusWarning
    )
}

private val ElitaDarkColorScheme = darkColorScheme(
    primary = ElitaPrimary,
    onPrimary = ElitaOnPrimary,
    primaryContainer = ElitaPrimaryContainer,
    onPrimaryContainer = ElitaOnPrimaryContainer,
    secondary = ElitaSecondary,
    onSecondary = Color(0xFF1F0A38),
    secondaryContainer = Color(0xFF331D54),
    onSecondaryContainer = Color(0xFFF3E8FF),
    tertiary = ElitaTertiary,
    onTertiary = Color(0xFF361A04),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = ObsidianSurfaceElevated,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    error = StatusError,
    onError = Color(0xFF3B0514),
    errorContainer = StatusErrorContainer,
    onErrorContainer = Color(0xFFFFD9E0)
)

private val OptimusDarkColorScheme = darkColorScheme(
    primary = OptimusPrimary,
    onPrimary = OptimusOnPrimary,
    primaryContainer = OptimusPrimaryContainer,
    onPrimaryContainer = OptimusOnPrimaryContainer,
    secondary = OptimusSecondary,
    onSecondary = Color(0xFF062044),
    secondaryContainer = Color(0xFF17325C),
    onSecondaryContainer = Color(0xFFDBEAFE),
    tertiary = OptimusTertiary,
    onTertiary = Color(0xFF311B00),
    background = ObsidianBg,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerHigh = ObsidianSurfaceElevated,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    error = StatusError,
    onError = Color(0xFF3B0514),
    errorContainer = StatusErrorContainer,
    onErrorContainer = Color(0xFFFFD9E0)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun OptimusElitaTheme(
    activePersona: AssistantPersona = AssistantPersona.ELITA,
    content: @Composable () -> Unit
) {
    val colorScheme = when (activePersona) {
        AssistantPersona.ELITA -> ElitaDarkColorScheme
        AssistantPersona.OPTIMUS -> OptimusDarkColorScheme
    }

    val accentColors = when (activePersona) {
        AssistantPersona.ELITA -> AssistantAccentColors(
            auraGlowStart = ElitaPrimary,
            auraGlowEnd = ElitaSecondary,
            companionBackground = ElitaAuraBg,
            onlineDot = StatusOnline,
            warningAccent = StatusWarning
        )
        AssistantPersona.OPTIMUS -> AssistantAccentColors(
            auraGlowStart = OptimusPrimary,
            auraGlowEnd = OptimusTertiary,
            companionBackground = OptimusAuraBg,
            onlineDot = StatusOnline,
            warningAccent = StatusWarning
        )
    }

    CompositionLocalProvider(LocalAssistantColors provides accentColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content
        )
    }
}
