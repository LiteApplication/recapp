package cz.recapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cz.recapp.ui.theme.RecappIcons

private val CardShape = RoundedCornerShape(24.dp)

/** Rounded tonal surface that holds one note card or a group of rows. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteSurface(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val clickable = if (onClick != null) Modifier.clip(CardShape).combinedClickable(onClick = onClick, onLongClick = onLongClick) else Modifier
    Surface(
        modifier = modifier.fillMaxWidth().then(clickable),
        shape = CardShape,
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) { Column(content = content) }
}

@Composable
private fun UnreadDot(modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(8.dp)
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .semantics { contentDescription = "Unread" }
    )
}

@Composable
private fun NoteHeader(title: String, meta: String, unread: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(meta, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (unread) UnreadDot(Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun NotePreview(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, lineHeight = 22.sp),
        color = MaterialTheme.colorScheme.onSurface,
    )
}

/** Short lines with a dot, used for the things to remember. */
@Composable
fun BulletList(lines: List<String>) {
    if (lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** Card for a note without the extras: title, meta line and a short preview. */
@Composable
fun NoteSummaryCard(
    title: String,
    meta: String,
    preview: String?,
    unread: Boolean,
    onClick: () -> Unit,
    keyPoints: List<String> = emptyList(),
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
) {
    NoteSurface(onClick = onClick, onLongClick = onLongClick, selected = selected) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            NoteHeader(title, meta, unread)
            if (!preview.isNullOrBlank()) NotePreview(preview)
            BulletList(keyPoints)
        }
    }
}

/** Expanded card: summary, key points, waveform with a play button and the quick actions. */
@Composable
fun NoteCard(
    title: String,
    meta: String,
    preview: String?,
    keyPoints: List<String>,
    audioPath: String,
    unread: Boolean,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onShowTranscript: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    isPlaying: Boolean = false,
    progress: Float = 0f, // playhead of the waveform, 0 to 1
) {
    NoteSurface(onClick = onClick, onLongClick = onLongClick, selected = selected) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NoteHeader(title, meta, unread)
            if (!preview.isNullOrBlank()) NotePreview(preview)
            BulletList(keyPoints)
            NoteWaveform(audioPath, Modifier.padding(top = 4.dp), progress = progress)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                PlayButton(isPlaying = isPlaying, onClick = onPlay)
                Row {
                    TonalActionButton(RecappIcons.Transcript, "Show transcript", onShowTranscript)
                    TonalActionButton(RecappIcons.Copy, "Copy text", onCopy)
                    TonalActionButton(RecappIcons.Share, "Share", onShare)
                }
            }
        }
    }
}

/** Round button (48dp by default) with a play / pause triangle, used by the cards and the note detail. */
@Composable
fun PlayButton(isPlaying: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp) {
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(size),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Icon(
            if (isPlaying) RecappIcons.Pause else RecappIcons.Play,
            contentDescription = if (isPlaying) "Pause" else "Play audio",
            modifier = Modifier.size(size / 2),
        )
    }
}

/** Borderless 44dp icon button for the actions of a card. */
@Composable
fun TonalActionButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp),
        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
    ) {
        Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp))
    }
}

/** One row of the "Earlier" group; [trailing] is a chevron or a button. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteListRow(
    title: String,
    meta: String,
    height: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    showDivider: Boolean,
    onLongClick: (() -> Unit)? = null,
    selected: Boolean = false,
    dimmed: Boolean = false, // a note with no speech in it
    trailing: @Composable () -> Unit,
) {
    if (showDivider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        Modifier
            .fillMaxWidth()
            .height(height)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 16.dp, end = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp, fontWeight = FontWeight.Medium),
                color = if (dimmed) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f) else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                meta,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (dimmed) 0.6f else 1f),
            )
        }
        trailing()
    }
}

/** Outlined round button with a bolt: "transcribe this note now". */
@Composable
fun TranscribeNowButton(onClick: () -> Unit) {
    OutlinedIconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = IconButtonDefaults.outlinedIconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
    ) {
        Icon(RecappIcons.Bolt, contentDescription = "Transcribe now", modifier = Modifier.size(20.dp))
    }
}

/** Replaces the bolt while the note is being transcribed: a round progress, spinning until the first chunk is done. */
@Composable
fun TranscribingIndicator(progress: Float?) {
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        // The first chunk takes a moment, so never show an empty ring
        if (progress == null || progress == 0f) CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        else CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
    }
}

/** Decorative chevron at the end of a collapsed row. */
@Composable
fun ExpandChevron(expanded: Boolean = false) {
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Icon(
            RecappIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(22.dp).rotate(if (expanded) 180f else 0f),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
