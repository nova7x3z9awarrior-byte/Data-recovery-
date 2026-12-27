package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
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
import com.example.data.model.RecoveryCategory

@Immutable
data class UtilityColors(
    val success: Color,
    val successContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroGlow: Color,
    val photosFg: Color,
    val photosBg: Color,
    val videosFg: Color,
    val videosBg: Color,
    val audioFg: Color,
    val audioBg: Color,
    val docsFg: Color,
    val docsBg: Color,
    val otherFg: Color,
    val otherBg: Color
) {
    fun categoryFg(category: RecoveryCategory): Color = when (category) {
        RecoveryCategory.PHOTOS -> photosFg
        RecoveryCategory.VIDEOS -> videosFg
        RecoveryCategory.AUDIO -> audioFg
        RecoveryCategory.DOCUMENTS -> docsFg
        RecoveryCategory.OTHER -> otherFg
    }

    fun categoryBg(category: RecoveryCategory): Color = when (category) {
        RecoveryCategory.PHOTOS -> photosBg
        RecoveryCategory.VIDEOS -> videosBg
        RecoveryCategory.AUDIO -> audioBg
        RecoveryCategory.DOCUMENTS -> docsBg
        RecoveryCategory.OTHER -> otherBg
    }
}

private val LightUtilityColors = UtilityColors(
    success = LightSuccess,
    successContainer = LightSuccessContainer,
    warning = LightWarning,
    warningContainer = LightWarningContainer,
    heroStart = LightPrimaryDeep,
    heroEnd = LightPrimary,
    heroGlow = LightPrimaryGlow,
    photosFg = CatPhotosLight,
    photosBg = CatPhotosBgLight,
    videosFg = CatVideosLight,
    videosBg = CatVideosBgLight,
    audioFg = CatAudioLight,
    audioBg = CatAudioBgLight,
    docsFg = CatDocsLight,
    docsBg = CatDocsBgLight,
    otherFg = CatOtherLight,
    otherBg = CatOtherBgLight
)

private val DarkUtilityColors = UtilityColors(
    success = DarkSuccess,
    successContainer = DarkSuccessContainer,
    warning = DarkWarning,
    warningContainer = DarkWarningContainer,
    heroStart = Color(0xFF172554),
    heroEnd = Color(0xFF1D4ED8),
    heroGlow = DarkPrimaryGlow,
    photosFg = CatPhotosDark,
    photosBg = CatPhotosBgDark,
    videosFg = CatVideosDark,
    videosBg = CatVideosBgDark,
    audioFg = CatAudioDark,
    audioBg = CatAudioBgDark,
    docsFg = CatDocsDark,
    docsBg = CatDocsBgDark,
    otherFg = CatOtherDark,
    otherBg = CatOtherBgDark
)

val LocalUtilityColors = staticCompositionLocalOf { LightUtilityColors }

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    secondary = DarkOnSurfaceVariant,
    onSecondary = DarkBackground,
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkOnBackground,
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnBackground,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurfaceContainer,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    surfaceContainerHighest = DarkSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkError
)

private val LightColorScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightOnPrimaryContainer,
    secondary = LightOnSurfaceVariant,
    onSecondary = LightOnPrimary,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightOnBackground,
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnBackground,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceContainer,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    surfaceContainerHighest = LightSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = LightError,
    onError = LightOnError,
    errorContainer = LightErrorContainer,
    onErrorContainer = LightError
)

private val ModernShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun FileRestoreTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val utilityColors = if (darkTheme) DarkUtilityColors else LightUtilityColors

    CompositionLocalProvider(LocalUtilityColors provides utilityColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = ModernShapes,
            content = content
        )
    }
}
