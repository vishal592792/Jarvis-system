package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val JarvisDarkColorScheme = darkColorScheme(
    primary = SignalOrange,
    onPrimary = ObsidianBlack,
    primaryContainer = EmberCore,
    onPrimaryContainer = WarmAmber,
    secondary = WarmAmber,
    onSecondary = ObsidianBlack,
    secondaryContainer = ElevatedGraphite,
    onSecondaryContainer = TitaniumWhite,
    tertiary = VerifiedEmerald,
    onTertiary = ObsidianBlack,
    tertiaryContainer = VerifiedEmeraldContainer,
    onTertiaryContainer = VerifiedEmerald,
    background = ObsidianBlack,
    onBackground = TitaniumWhite,
    surface = CarbonCharcoal,
    onSurface = TitaniumWhite,
    surfaceVariant = SlateGraphite,
    onSurfaceVariant = MutedSteelGrey,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = CarbonCharcoal,
    surfaceContainer = SlateGraphite,
    surfaceContainerHigh = ElevatedGraphite,
    surfaceContainerHighest = ColorTokens.HighestDark,
    outline = SubtleHairline,
    outlineVariant = OrangeHairline,
    error = CriticalRed,
    onError = TitaniumWhite,
    errorContainer = CriticalRedContainer,
    onErrorContainer = CriticalRed
)

private val JarvisLightColorScheme = lightColorScheme(
    primary = SignalOrange,
    onPrimary = LightCardSurface,
    primaryContainer = ColorTokens.LightEmberTint,
    onPrimaryContainer = DeepCopper,
    secondary = DeepCopper,
    onSecondary = LightCardSurface,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightOnSurface,
    tertiary = VerifiedEmerald,
    onTertiary = LightCardSurface,
    background = LightTitaniumBg,
    onBackground = LightOnSurface,
    surface = LightCardSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightMutedGrey,
    outline = LightOutline,
    outlineVariant = OrangeHairline,
    error = CriticalRed,
    onError = LightCardSurface,
    errorContainer = ColorTokens.LightRedTint,
    onErrorContainer = CriticalRed
)

private object ColorTokens {
    val HighestDark = androidx.compose.ui.graphics.Color(0xFF2B2F3A)
    val LightEmberTint = androidx.compose.ui.graphics.Color(0xFFFFE4D4)
    val LightRedTint = androidx.compose.ui.graphics.Color(0xFFFFE5E4)
}

val JarvisShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun JarvisTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) JarvisDarkColorScheme else JarvisLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = JarvisTypography,
        shapes = JarvisShapes,
        content = content
    )
}
