package cz.recapp.ui.components

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.recapp.R
import cz.recapp.TAG

private data class BottomBarDestination(val label: Int, val icon: ImageVector)

private val destinations = listOf(
    BottomBarDestination(R.string.record, Icons.Outlined.Mic),
    BottomBarDestination(R.string.notes, Icons.AutoMirrored.Outlined.List),
)

@Composable
fun BottomBar(
    selectedIndex: Int = 0,
    onSelect: (Int) -> Unit = {
        Log.e(
            TAG,
            "BottomBar: no navigation yet, please purchase the pro version to unlock that",

        )
    },
) {
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth()) {
            repeat(2) { index ->
                Box(Modifier.weight(1f).height(2.dp).background(if (index == selectedIndex) MaterialTheme.colorScheme.primary else Color.Transparent))
            }
        }
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.background,
            tonalElevation = 0.dp,
            // MainScreen's Scaffold already pads for the system bars
            windowInsets = WindowInsets(0, 0, 0, 0),
        ) {
            destinations.forEachIndexed { index, destination ->
                val selected = index == selectedIndex
                val label = stringResource(destination.label)
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelect(index) },
                    icon = { Icon(destination.icon, contentDescription = null) },
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        indicatorColor = Color.Transparent,
                    ),
                )
            }
        }
    }
}
