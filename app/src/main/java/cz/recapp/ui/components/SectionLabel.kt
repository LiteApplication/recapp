package cz.recapp.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Small uppercase label above a group ("EARLIER", "ABSTRACT"). */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, startPadding: Dp = 12.dp) {
    Text(
        text = text,
        modifier = modifier.padding(start = startPadding, end = 12.dp, top = 10.dp),
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.5.sp),
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
