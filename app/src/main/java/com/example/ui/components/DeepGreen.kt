package com.example.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Dark green instead of plain white, for «Мои данные» and «Куда вы едете?». */
@Composable
fun DeepGreen(content: @Composable () -> Unit) {
    val card = Color(0xFF1E4D3B)
    val mint = Color(0xFF9BE3C0)
    val soft = Color(0xFFC4DED1)
    val scheme = darkColorScheme(
        primary = mint, onPrimary = Color(0xFF0C3324),
        secondaryContainer = mint, onSecondaryContainer = Color(0xFF0C3324),
        surface = card, onSurface = Color.White,
        surfaceVariant = card, onSurfaceVariant = soft,
        surfaceContainerHigh = card, surfaceContainerHighest = card,
        outline = Color(0xFF6FA88E), outlineVariant = Color(0xFF4E8A70)
    )
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes, content = content)
}
