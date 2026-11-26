package cz.recapp.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import cz.recapp.R
import cz.recapp.ui.haptics.rememberPressSpring
import cz.recapp.ui.theme.RecappIcons

private data class BottomBarDestination(val label: Int, val icon: ImageVector)

private val destinations = listOf(
    BottomBarDestination(R.string.record, RecappIcons.Mic),
    BottomBarDestination(R.string.notes, RecappIcons.Notes),
)

@Composable
fun BottomBar(selectedIndex: Int = 0, onSelect: (Int) -> Unit = {}) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        destinations.forEachIndexed { index, destination ->
            val selected = index == selectedIndex
            val press = rememberPressSpring(0.9f)
            val iconScale by animateFloatAsState(
                if (selected) 1.12f else 1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                label = "navIconScale",
            )
            NavigationBarItem(
                selected = selected,
                onClick = { onSelect(index) },
                modifier = press.modifier,
                interactionSource = press.interactionSource,
                icon = { Icon(destination.icon, contentDescription = null, modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale }) },
                label = {
                    Text(
                        text = stringResource(destination.label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
            )
        }
    }
}
