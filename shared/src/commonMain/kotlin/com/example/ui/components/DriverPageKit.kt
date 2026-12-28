package com.example.ui.components

import androidx.compose.ui.graphics.luminance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * Shared look for the driver pages (Деньги, Авто, Профиль, Настройки, Предзаказы, Межгород):
 * one card style, turquoise for "chosen", one header, one list row.
 */

/** Big page title at the top of a driver tab. */
@Composable
fun DriverPageTitle(title: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** True on the pages where cards are dark green ("Деньги", "Авто", "Профиль"). */
val LocalDarkCards = androidx.compose.runtime.staticCompositionLocalOf { false }
/** True inside a dark green card: text and icons there are white. */
val LocalOnGreenCard = androidx.compose.runtime.staticCompositionLocalOf { false }

/** Green for icons and links; white on a dark green card, bright green in the night theme. */
@Composable
fun driverAccent(): Color = when {
    LocalOnGreenCard.current -> Color.White
    MaterialTheme.colorScheme.background.luminance() < 0.5f -> DriverGreenBright
    else -> DriverGreenDark
}

/** Red for debts and cancellations, lighter on dark backgrounds. */
@Composable
fun driverDanger(): Color =
    if (LocalOnGreenCard.current || MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFFFFB4AB) else Color(0xFFE11900)

/** White text, icons, lines and buttons for everything on a dark green card. */
@Composable
fun OnGreen(content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    MaterialTheme(
        colorScheme = cs.copy(
            primary = Color.White,
            onPrimary = DriverGreenDark,
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = 0.85f),
            outline = Color.White.copy(alpha = 0.6f),
            outlineVariant = Color.White.copy(alpha = 0.22f)
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalOnGreenCard provides true,
            androidx.compose.material3.LocalContentColor provides Color.White,
            content = content
        )
    }
}

/** The one card used on every driver page. */
@Composable
fun DriverCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    subtitle: String? = null,
    color: Color = MaterialTheme.colorScheme.surfaceVariant,
    border: BorderStroke? = null,
    action: @Composable (() -> Unit)? = null,
    /** Space between children; 0 for menu lists with dividers. */
    gap: androidx.compose.ui.unit.Dp = 8.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = LocalDarkCards.current && color == MaterialTheme.colorScheme.surfaceVariant
    Surface(shape = RoundedCornerShape(18.dp), color = if (dark) DriverGreenDark else color, border = border, modifier = modifier.fillMaxWidth()) {
        val body: @Composable () -> Unit = {
            Column(Modifier.padding(horizontal = 14.dp, vertical = if (gap == 0.dp && title == null) 4.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(gap)) {
                if (title != null || action != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (title != null) Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        action?.invoke()
                    }
                }
                content()
            }
        }
        if (dark) OnGreen(body) else body()
    }
}

/** Small grey caption above a group of cards ("Сегодня", "Вчера"…). */
@Composable
fun DriverCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(start = 4.dp, top = 4.dp)
    )
}

/** A choice chip: turquoise with a check mark when chosen. */
@Composable
fun DriverChoiceChip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    FilterChip(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        label = { Text(label) },
        leadingIcon = if (selected) ({ Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }) else null,
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = DriverGreen,
            selectedLabelColor = Color.White,
            selectedLeadingIconColor = Color.White
        ),
        modifier = modifier
    )
}

/** A row in a list card: icon, title, optional note, and a trailing value or arrow. */
@Composable
fun DriverMenuRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    trailing: @Composable (() -> Unit)? = null,
    tint: Color = driverAccent(),
    onClick: (() -> Unit)? = null
) {
    val body: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when {
                trailing != null -> trailing()
                onClick != null -> Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (onClick != null) Surface(onClick = onClick, color = Color.Transparent, modifier = modifier.fillMaxWidth()) { body() }
    else Box(modifier.fillMaxWidth()) { body() }
}

enum class BadgeKind { OK, WARN, BAD, NONE }

/** Coloured pill: green = fine, amber = soon, red = expired or debt. */
@Composable
fun DriverBadge(text: String, kind: BadgeKind) {
    val (bg, fg) = when (kind) {
        BadgeKind.OK -> Color(0xFFE1F5EE) to Color(0xFF085041)
        BadgeKind.WARN -> Color(0xFFFAEEDA) to Color(0xFF633806)
        BadgeKind.BAD -> Color(0xFFFCEBEB) to Color(0xFF791F1F)
        BadgeKind.NONE -> if (LocalOnGreenCard.current) Color.White to DriverGreenDark else MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(shape = RoundedCornerShape(50), color = bg) {
        Text(text, color = fg, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/** Friendly empty state: icon, title, one line of explanation and an optional button. */
@Composable
fun DriverEmptyState(icon: ImageVector, title: String, text: String, modifier: Modifier = Modifier, button: String? = null, onButton: () -> Unit = {}) {
    DriverCard(modifier = modifier) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, contentDescription = null, tint = driverAccent(), modifier = Modifier.size(36.dp))
            Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            if (button != null) Button(
                onClick = onButton,
                colors = ButtonDefaults.buttonColors(containerColor = if (LocalOnGreenCard.current) Color.White else DriverGreen, contentColor = if (LocalOnGreenCard.current) DriverGreenDark else Color.White),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.padding(top = 4.dp)
            ) { Text(button, fontWeight = FontWeight.Bold) }
        }
    }
}

// Green for the driver pages (Деньги, Авто, Профиль, settings, pre-orders, intercity).
// The main map, header and GO button keep the KG Taxi turquoise.
val DriverGreen = Color(0xFF2F7A5A)
val DriverGreenDark = Color(0xFF3A6B56)
val DriverGreenLight = Color(0xFFE2F1E9)
val DriverGreenBg = Color(0xFFF5FAF7)
/** The dark green page of the driver, and the light green that reads on it. */
val DriverPageGreen = Color(0xFF21392F)
val DriverGreenBright = Color(0xFF6FE0A0)

/** Gives switches, chips and buttons on a driver page the green colours. */
@Composable
fun DriverPageTheme(darkCards: Boolean = false, content: @Composable () -> Unit) {
    val cs = MaterialTheme.colorScheme
    if (cs.background.luminance() < 0.5f) { content(); return }
    if (darkCards) {
        // The whole page is dark green with white text; cards are a lighter green.
        MaterialTheme(
            colorScheme = cs.copy(
                primary = DriverGreenBright, onPrimary = DriverPageGreen,
                secondary = DriverGreenBright, onSecondary = DriverPageGreen,
                primaryContainer = DriverGreenDark, onPrimaryContainer = Color.White,
                secondaryContainer = DriverGreenDark, onSecondaryContainer = Color.White,
                background = DriverPageGreen, onBackground = Color.White,
                surface = DriverPageGreen, onSurface = Color.White,
                surfaceVariant = DriverGreenDark, onSurfaceVariant = Color.White.copy(alpha = 0.85f),
                // Dialogs, menus and sheets opened from the page.
                surfaceContainerLowest = DriverPageGreen, surfaceContainerLow = DriverPageGreen, surfaceContainer = DriverPageGreen,
                surfaceContainerHigh = DriverPageGreen, surfaceContainerHighest = DriverGreenDark,
                outline = Color.White.copy(alpha = 0.6f), outlineVariant = Color.White.copy(alpha = 0.22f)
            ),
            typography = MaterialTheme.typography,
            shapes = MaterialTheme.shapes
        ) {
            Surface(color = DriverPageGreen, contentColor = Color.White) {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalDarkCards provides true, LocalOnGreenCard provides true, content = content
                )
            }
        }
        return
    }
    MaterialTheme(
        colorScheme = cs.copy(
            primary = DriverGreen,
            secondary = DriverGreenDark,
            primaryContainer = DriverGreenLight,
            secondaryContainer = DriverGreenLight,
            onSecondaryContainer = DriverGreenDark,
            surfaceVariant = Color(0xFFDDEFE5),
            onSurfaceVariant = Color(0xFF2C5443),
            outline = Color(0xFFB5D6C5),
            outlineVariant = Color(0xFFC4E0D2)
        ),
        typography = MaterialTheme.typography,
        shapes = MaterialTheme.shapes,
        content = { androidx.compose.runtime.CompositionLocalProvider(LocalDarkCards provides darkCards, content = content) }
    )
}

/** Coloured text that stays readable on a white page, on the dark green page and at night. */
@Composable
fun inkGreen(): Color = if (onDark()) DriverGreenBright else DriverGreenDark

@Composable
fun inkTurquoise(): Color = if (LocalDarkCards.current) DriverGreenBright else if (onDark()) Color(0xFF4DD0E1) else com.example.ui.theme.KgTurquoiseDark

@Composable
private fun onDark(): Boolean = LocalDarkCards.current || MaterialTheme.colorScheme.background.luminance() < 0.5f
