package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.kgtaxi.shared.res.Res
import com.kgtaxi.shared.res.jetbrains_mono
import com.kgtaxi.shared.res.plus_jakarta_sans
import org.jetbrains.compose.resources.Font

/** The app's fonts, given to every screen by [KgTaxiTheme]. */
internal val LocalMono = staticCompositionLocalOf<FontFamily> { FontFamily.Monospace }

/** For codes, sums and times. */
val JetBrainsMono: FontFamily @Composable @ReadOnlyComposable get() = LocalMono.current

/**
 * The files hold one weight only. Asking them for a bold one changes nothing in Latin letters, but the phone then
 * draws the Russian ones (which the files do not have) bold, and one line gets two kinds of letters.
 */
private val ONE_WEIGHT = FontVariation.Settings()
private val WEIGHTS = listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

/**
 * True: the app brings its own letters. An iPhone always draws the missing Russian ones bold next to thin Latin ones,
 * so there the phone's own font is used for everything.
 */
internal expect val ownLetters: Boolean

@Composable
internal fun textFont(): FontFamily = if (!ownLetters) FontFamily.Default else FontFamily(WEIGHTS.map { Font(Res.font.plus_jakarta_sans, it, variationSettings = ONE_WEIGHT) })

@Composable
internal fun monoFont(): FontFamily = if (!ownLetters) FontFamily.Default else FontFamily((WEIGHTS - FontWeight.SemiBold).map { Font(Res.font.jetbrains_mono, it, variationSettings = ONE_WEIGHT) })

internal fun kgTypography(font: FontFamily, mono: FontFamily) = Typography(
    displaySmall = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp
    ),
    titleLarge = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    titleSmall = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = font,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = mono,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp
    )
)
