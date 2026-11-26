package cz.recapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import cz.recapp.ui.haptics.rememberPressSpring

/** Small outlined chip that states something ("Transcribes tonight"); tappable when [onClick] is given. */
@Composable
fun StatusChip(text: String, icon: ImageVector, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(8.dp)
    val press = rememberPressSpring(0.94f)
    val color = androidx.compose.ui.graphics.Color.Transparent
    val contentColor = MaterialTheme.colorScheme.onSurfaceVariant
    val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.then(press.modifier).height(32.dp), shape = shape, color = color,
            interactionSource = press.interactionSource, contentColor = contentColor, border = border, content = content)
    } else {
        Surface(modifier = modifier.height(32.dp), shape = shape, color = color,
            contentColor = contentColor, border = border, content = content)
    }
}
