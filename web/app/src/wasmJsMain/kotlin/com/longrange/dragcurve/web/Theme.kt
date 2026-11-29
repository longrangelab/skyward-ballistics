package com.longrange.dragcurve.web

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val Light = lightColorScheme(
    primary = Color(0xFF01274A), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFBDEFFF), onPrimaryContainer = Color(0xFF01274A),
    secondary = Color(0xFF005F80), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCAF5FE), onSecondaryContainer = Color(0xFF01274A),
    tertiary = Color(0xFF01D1FF), onTertiary = Color(0xFF01274A),
    background = Color(0xFFFCF9F5), onBackground = Color(0xFF01274A),
    surface = Color(0xFFFCF9F5), onSurface = Color(0xFF01274A),
    surfaceVariant = Color(0xFFE6ECF2), onSurfaceVariant = Color(0xFF3A4D66),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF8F4EE),
    surfaceContainer = Color(0xFFF3EFE8), surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFE6ECF2),
    outline = Color(0xFF5A6B80), outlineVariant = Color(0xFFCCD3DB),
    inverseSurface = Color(0xFF01274A), inverseOnSurface = Color(0xFFFCF9F5), inversePrimary = Color(0xFF01D1FF),
    error = Color(0xFFB00020), onError = Color.White,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF01D1FF), onPrimary = Color(0xFF01274A),
    primaryContainer = Color(0xFF0B4A6B), onPrimaryContainer = Color(0xFFD6F6FF),
    secondary = Color(0xFF7FE3FF), onSecondary = Color(0xFF01274A),
    secondaryContainer = Color(0xFF124A6E), onSecondaryContainer = Color(0xFFD6F6FF),
    tertiary = Color(0xFF01D1FF), onTertiary = Color(0xFF01274A),
    background = Color(0xFF04182E), onBackground = Color(0xFFFCF9F5),
    surface = Color(0xFF04182E), onSurface = Color(0xFFFCF9F5),
    surfaceVariant = Color(0xFF163B62), onSurfaceVariant = Color(0xFFC5D0DC),
    surfaceContainerLowest = Color(0xFF03111F), surfaceContainerLow = Color(0xFF071F3A),
    surfaceContainer = Color(0xFF0A2644), surfaceContainerHigh = Color(0xFF0E2F52),
    surfaceContainerHighest = Color(0xFF163B62),
    outline = Color(0xFF8C9BAD), outlineVariant = Color(0xFF2B4666),
    inverseSurface = Color(0xFFFCF9F5), inverseOnSurface = Color(0xFF01274A), inversePrimary = Color(0xFF005F80),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
)

@Immutable
class SkyColors(
    val elevation: Color, val windage: Color, val lead: Color, val windage2: Color, val warn: Color,
    val toolbar: Color, val onToolbar: Color, val accent: Color, val onAccent: Color, val empirical: Color, val ok: Color,
)

private val LightSky = SkyColors(
    elevation = Color(0xFF0A4A7A), windage = Color(0xFF8A3B00), lead = Color(0xFF1B5E20), windage2 = Color(0xFF6D3A1F),
    warn = Color(0xFFB00020), toolbar = Color(0xFF01274A), onToolbar = Color(0xFFFCF9F5), accent = Color(0xFF01D1FF),
    onAccent = Color(0xFF01274A), empirical = Color(0xFF5B3FA6), ok = Color(0xFF2E7D32),
)

private val DarkSky = SkyColors(
    elevation = Color(0xFF7FE3FF), windage = Color(0xFFFFB68A), lead = Color(0xFF9CD69F), windage2 = Color(0xFFE8B79A),
    warn = Color(0xFFFFB4AB), toolbar = Color(0xFF01274A), onToolbar = Color(0xFFFCF9F5), accent = Color(0xFF01D1FF),
    onAccent = Color(0xFF01274A), empirical = Color(0xFFCDB8FF), ok = Color(0xFF9CD69F),
)

val LocalSky = staticCompositionLocalOf { LightSky }

private val Type = Typography(
    displaySmall = TextStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.SemiBold, lineHeight = 30.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    titleSmall = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontSize = 18.sp, lineHeight = 25.sp),
    bodyMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    labelMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    labelSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 17.sp),
)

fun isDark(themeSetting: String): Boolean = when (themeSetting) {
    "light" -> false
    "dark" -> true
    else -> Browser.prefersDark
}

private fun scaled(k: Float): Typography {
    if (k == 1f) return Type
    fun TextStyle.x() = copy(fontSize = fontSize * k, lineHeight = lineHeight * k)
    return Type.copy(
        displaySmall = Type.displaySmall.x(), headlineMedium = Type.headlineMedium.x(), headlineSmall = Type.headlineSmall.x(),
        titleLarge = Type.titleLarge.x(), titleMedium = Type.titleMedium.x(), titleSmall = Type.titleSmall.x(),
        bodyLarge = Type.bodyLarge.x(), bodyMedium = Type.bodyMedium.x(), bodySmall = Type.bodySmall.x(),
        labelLarge = Type.labelLarge.x(), labelMedium = Type.labelMedium.x(), labelSmall = Type.labelSmall.x(),
    )
}

@Composable
fun SkywardTheme(dark: Boolean, textScale: Float = 1f, content: @Composable () -> Unit) {
    val scheme: ColorScheme = if (dark) Dark else Light
    val type = androidx.compose.runtime.remember(textScale) { scaled(textScale) }
    CompositionLocalProvider(LocalSky provides if (dark) DarkSky else LightSky) {
        MaterialTheme(colorScheme = scheme, typography = type, content = content)
    }
}

val sky: SkyColors @Composable get() = LocalSky.current
