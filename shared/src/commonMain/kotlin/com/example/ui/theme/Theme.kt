package com.example.ui.theme

import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

// Light theme: white and turquoise, no black (passenger side and registration).
private val LightColors = lightColorScheme(
    primary = KgTurquoise,
    onPrimary = UberWhite,
    primaryContainer = KgTurquoiseLight,
    onPrimaryContainer = KgInk,
    secondary = KgTurquoiseDark,
    onSecondary = UberWhite,
    secondaryContainer = KgTurquoiseLight,
    onSecondaryContainer = KgTurquoiseDark,
    tertiary = UberGreen,
    onTertiary = UberWhite,
    tertiaryContainer = UberGreen.copy(alpha = 0.12f),
    onTertiaryContainer = UberGreen,
    error = UberRed,
    onError = UberWhite,
    errorContainer = UberRed.copy(alpha = 0.12f),
    onErrorContainer = UberRed,
    background = Color(0xFFE3F1F2),
    onBackground = KgInk,
    surface = Color(0xFFE3F1F2),
    onSurface = KgInk,
    surfaceVariant = UberWhite,
    onSurfaceVariant = Color(0xFF51666A),
    outline = Color(0xFFAFCDD1),
    outlineVariant = Color(0xFFC3DCDF),
    inverseSurface = KgTurquoiseDark,
    inverseOnSurface = UberWhite,
    inversePrimary = KgTurquoiseLight
)

private val DarkColors = darkColorScheme(
    primary = UberWhite,
    onPrimary = UberBlack,
    primaryContainer = UberDarkSurfaceElevated,
    onPrimaryContainer = UberWhite,
    secondary = UberBlueDark,
    onSecondary = UberBlack,
    secondaryContainer = UberBlueDark.copy(alpha = 0.18f),
    onSecondaryContainer = UberBlueDark,
    tertiary = UberGreenDark,
    onTertiary = UberBlack,
    tertiaryContainer = UberGreenDark.copy(alpha = 0.18f),
    onTertiaryContainer = UberGreenDark,
    error = UberRedDark,
    onError = UberWhite,
    errorContainer = UberRedDark.copy(alpha = 0.18f),
    onErrorContainer = UberRedDark,
    background = UberDarkBg,
    onBackground = UberWhite,
    surface = UberDarkSurface,
    onSurface = UberWhite,
    surfaceVariant = UberDarkSurfaceElevated,
    onSurfaceVariant = UberDarkSecondaryText,
    outline = UberDarkBorder,
    outlineVariant = UberDarkSurfaceElevated
)

private val UberShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/** The clock and the battery at the top of the phone stay readable on the app's background. */
@Composable
internal expect fun SystemBars(darkTheme: Boolean, fromPhone: Boolean)

/** Pages that stay light in the dark theme too (registration). While one is open, the clock and the battery above it are dark. */
private val lightPages = androidx.compose.runtime.mutableIntStateOf(0)

@Composable
fun LightPageBars() {
    androidx.compose.runtime.DisposableEffect(Unit) {
        lightPages.intValue++
        onDispose { lightPages.intValue-- }
    }
}

@Composable
fun KgTaxiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    textScale: Float = 1f,
    /** The theme is the phone's own. On the iPhone the app's choice must not hide the phone's. */
    fromPhone: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    SystemBars(darkTheme && lightPages.intValue == 0, fromPhone)
    val text = textFont()
    val mono = monoFont()
    val typography = remember(text, mono) { kgTypography(text, mono) }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = UberShapes,
        // Text with no colour of its own must follow the theme; the default is black,
        // which was invisible on the dark screens.
        content = {
            val base = androidx.compose.ui.platform.LocalDensity.current
            CompositionLocalProvider(
                LocalContentColor provides colorScheme.onBackground,
                LocalMono provides mono,
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(base.density, base.fontScale * textScale),
                content = content
            )
        }
    )
}

/** For panels that stay white in the dark theme too: their buttons and input fields keep dark, readable text. */
@Composable
fun WhitePanelTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalContentColor provides LightColors.onBackground, content = content)
    }
}

/** True while the app shows its dark theme (maps follow it instead of a fixed day style). */
@androidx.compose.runtime.Composable
fun isAppDark(): Boolean = androidx.compose.material3.MaterialTheme.colorScheme.background.let {
    it.luminance() < 0.5f
}

/** The brand's dark turquoise for letters and signs; on the dark theme its light one, or they could not be read. */
val tealInk: Color @Composable get() = if (isAppDark()) KgTurquoiseLight else KgTurquoiseDark
