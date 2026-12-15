package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AppRole
import com.example.i18n.AppLanguage
import com.example.i18n.KgStrings
import com.example.ui.theme.UberBlue
import com.example.ui.theme.UberGreen
import com.example.ui.theme.UberAmber

@Composable
fun TopHeaderBar(
    strings: KgStrings,
    role: AppRole,
    language: AppLanguage,
    darkTheme: Boolean,
    soundEnabled: Boolean,
    offlineMode: Boolean,
    isSignedIn: Boolean,
    userName: String,
    isSigningIn: Boolean,
    onSelectRole: (AppRole) -> Unit,
    onCycleLanguage: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenProfile: () -> Unit,
    onClickSignIn: () -> Unit,
    /** The dispatcher panel is only for the owner and dispatchers. */
    showDispatcher: Boolean = false,
    /** Driver app: the header also has sound, theme and the driver's name, as the owner asked. */
    driver: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = if (driver) 5.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top row: brand, language, profile, and sign-in while signed out.
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Brand Mark
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "KG",
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }
                    Column {
                        Text(
                            text = if (com.example.util.AppKind.isDriver) com.example.i18n.t("Водитель", "Айдоочу") else strings.appTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                        if (offlineMode) Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(UberAmber)
                            )
                            Text(
                                text = strings.offlineMode,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Right controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (driver) 4.dp else 8.dp)
                ) {
                    // Language Pill
                    Surface(
                        onClick = onCycleLanguage,
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Transparent,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .heightIn(min = 36.dp)
                            .testTag("language_switcher")
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = language.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (driver) {
                        IconButton(onClick = onToggleSound, modifier = Modifier.size(38.dp).testTag("sound_toggle")) {
                            Icon(
                                imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                contentDescription = "Sound notifications",
                                tint = if (soundEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onToggleTheme, modifier = Modifier.size(38.dp).testTag("theme_toggle")) {
                            Icon(
                                imageVector = if (darkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                                contentDescription = "Toggle theme",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Driver: the name stands before the profile circle.
                    if (driver && isSignedIn) {
                        Surface(
                            onClick = onOpenProfile,
                            shape = RoundedCornerShape(10.dp),
                            color = UberGreen.copy(alpha = 0.14f),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Box(Modifier.padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    text = userName.substringBefore(" ").take(8),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = UberGreen,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Profile: the first letter of the name once signed in.
                    val initial = if (isSignedIn && !driver) userName.trim().take(1).uppercase() else ""
                    Surface(
                        onClick = onOpenProfile,
                        shape = CircleShape,
                        color = if (initial.isNotEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(38.dp)
                            .then(
                                if (initial.isNotEmpty()) Modifier
                                else Modifier.border(1.5.dp, if (isSignedIn) UberGreen else MaterialTheme.colorScheme.outline, CircleShape)
                            )
                            .testTag("header_profile_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (initial.isNotEmpty()) {
                                Text(initial, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = strings.profile,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Passenger app: no second button, "Войти" lives inside the profile. Driver app keeps it.
                    if (!isSignedIn && driver) {
                        Button(
                            onClick = onClickSignIn,
                            enabled = !isSigningIn,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = UberBlue,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("header_sign_in_button")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = strings.signIn,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Passenger without an account: a quiet hint instead of a second header button. It opens the profile, where "Войти" is.
            if (!isSignedIn && !driver) {
                Surface(
                    onClick = onOpenProfile,
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth().testTag("header_guest_hint")
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            com.example.i18n.t("Войдите, чтобы сохранить поездки и адреса", "Сапарларды жана даректерди сактоо үчүн кириңиз"),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Second row only for the owner and dispatchers: drivers have their own app.
            if (showDispatcher) Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(3.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                RolePill(
                    label = strings.rolePassenger,
                    icon = Icons.Default.DirectionsCar,
                    selected = role == AppRole.PASSENGER,
                    onClick = { onSelectRole(AppRole.PASSENGER) },
                    tag = "role_passenger",
                    modifier = Modifier.weight(1f, fill = false)
                )
                RolePill(
                    label = strings.roleDispatcher,
                    icon = Icons.Default.Dashboard,
                    selected = role == AppRole.DISPATCHER,
                    onClick = { onSelectRole(AppRole.DISPATCHER) },
                    tag = "role_dispatcher",
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
        }
    }
}

@Composable
private fun RolePill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = fg, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}
