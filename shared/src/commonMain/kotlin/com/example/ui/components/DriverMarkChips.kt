package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.DriverMarks
import com.example.i18n.t
import com.example.ui.theme.UberGreen
import com.example.ui.theme.UberRed

/** "В избранные" and "Не назначать" for one driver. */
@Composable
fun DriverMarkChips(
    driverId: String,
    driverName: String,
    favorites: Set<String>,
    blocked: Set<String>,
    onFavorite: (String) -> Unit,
    onBlock: (String) -> Unit
) {
    val favorite = DriverMarks.find(favorites, driverId)
    val block = DriverMarks.find(blocked, driverId)
    val fresh = DriverMarks.entry(driverId, driverName)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = favorite != null,
            onClick = { onFavorite(favorite ?: block ?: fresh) },
            label = { Text(if (favorite != null) t("★ В избранных", "★ Тандалмаларда") else t("В избранные", "Тандалмаларга"), style = MaterialTheme.typography.labelSmall) },
            leadingIcon = { Icon(Icons.Default.Favorite, contentDescription = null, modifier = Modifier.size(15.dp), tint = if (favorite != null) UberGreen else MaterialTheme.colorScheme.onSurfaceVariant) },
            modifier = Modifier.weight(1f).testTag("receipt_favorite_driver_chip")
        )
        FilterChip(
            selected = block != null,
            onClick = { onBlock(block ?: favorite ?: fresh) },
            label = { Text(if (block != null) t("Не назначается", "Дайындалбайт") else t("Не назначать", "Дайындабоо"), style = MaterialTheme.typography.labelSmall) },
            leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(15.dp), tint = if (block != null) UberRed else MaterialTheme.colorScheme.onSurfaceVariant) },
            modifier = Modifier.weight(1f).testTag("receipt_block_driver_chip")
        )
    }
}
