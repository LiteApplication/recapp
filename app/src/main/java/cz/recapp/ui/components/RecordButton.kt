package cz.recapp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cz.recapp.R
import cz.recapp.ui.theme.RecappIcons

/** The big record button: a rounded square with a mic when idle, a circle with a stop square while recording. */
@Composable
fun RecordButton(isRecording: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val corner by animateDpAsState(if (isRecording) 48.dp else 28.dp, label = "corner")
    val container by animateColorAsState(
        if (isRecording) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        label = "container",
    )
    val content by animateColorAsState(
        if (isRecording) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        label = "content",
    )
    Surface(
        onClick = onClick,
        modifier = modifier.size(96.dp),
        shape = RoundedCornerShape(corner),
        color = container,
        contentColor = content,
        shadowElevation = 6.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (isRecording) RecappIcons.Stop else RecappIcons.Mic,
                contentDescription = stringResource(if (isRecording) R.string.stop_recording else R.string.start_recording),
                modifier = Modifier.size(if (isRecording) 36.dp else 40.dp),
            )
        }
    }
}
