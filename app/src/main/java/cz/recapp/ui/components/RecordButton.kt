package cz.recapp.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cz.recapp.R

@Composable
fun RecordButton(isRecording: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(80.dp)
            .border(2.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .clip(CircleShape)
            .clickable(
                role = Role.Button,
                onClickLabel = if (isRecording) stringResource(R.string.stop_recording) else stringResource(R.string.record),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        // Red dot while idle, rounded square while recording
        // we could use ShapeShifter to animate between the two
        Box(
            modifier = Modifier
                .size(48.dp)
                .background(
                    MaterialTheme.colorScheme.error,
                    if (isRecording) RoundedCornerShape(10.dp) else CircleShape
                )
        )
    }
}