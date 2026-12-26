package cz.recapp.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import cz.recapp.ui.haptics.LocalHaptics
import cz.recapp.ui.haptics.rememberPressSpring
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
    val press = rememberPressSpring(0.97f)
    val haptics = LocalHaptics.current
    val clickable = if (onClick != null) {
        Modifier.then(press.modifier).clip(CardShape).combinedClickable(
            interactionSource = press.interactionSource,
            indication = LocalIndication.current,
            onClick = onClick,
            onLongClick = onLongClick?.let { longClick -> { haptics.heavy(); longClick() } },
        )
    } else Modifier
    val color by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer, label = "noteColor")
    val borderColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0f), label = "noteBorder")
    Surface(
        modifier = modifier.fillMaxWidth().then(clickable),
        shape = CardShape,
        color = color,
        border = if (borderColor.alpha > 0f) BorderStroke(2.dp, borderColor) else null,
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
fun BulletList(lines: List<String>, onLineClick: ((Int) -> Unit)? = null, clickableLines: Int = lines.size) {
    if (lines.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        lines.forEachIndexed { index, line ->
            val clickable = onLineClick != null && index < clickableLines
            Row(
                Modifier.fillMaxWidth().let { if (clickable) it.clickable { onLineClick.invoke(index) }.padding(vertical = 6.dp) else it },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                Text(line, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                if (clickable) Icon(
                    Icons.Outlined.Event,
                    contentDescription = "Add to calendar",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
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
    modifier: Modifier = Modifier,
) {
    NoteSurface(modifier, onClick = onClick, onLongClick = onLongClick, selected = selected) {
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
    hasAudio: Boolean = true, // false when only the text is left, then there is no waveform and no play button
    modifier: Modifier = Modifier,
) {
    NoteSurface(modifier, onClick = onClick, onLongClick = onLongClick, selected = selected) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            NoteHeader(title, meta, unread)
            if (!preview.isNullOrBlank()) NotePreview(preview)
            BulletList(keyPoints)
            if (hasAudio) NoteWaveform(audioPath, Modifier.padding(top = 4.dp), progress = progress)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                if (hasAudio) PlayButton(isPlaying = isPlaying, onClick = onPlay) else Spacer(Modifier)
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
    val press = rememberPressSpring(0.88f)
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(size).then(press.modifier),
        interactionSource = press.interactionSource,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                (fadeIn(tween(120)) + scaleIn(tween(120), initialScale = 0.6f)) togetherWith
                    (fadeOut(tween(90)) + scaleOut(tween(90), targetScale = 0.6f))
            },
            label = "playPause",
        ) { playing ->
            Icon(
                if (playing) RecappIcons.Pause else RecappIcons.Play,
                contentDescription = if (playing) "Pause" else "Play audio",
                modifier = Modifier.size(size / 2),
            )
        }
    }
}

/** Borderless 44dp icon button for the actions of a card. */
@Composable
fun TonalActionButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    val press = rememberPressSpring(0.85f)
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp).then(press.modifier),
        interactionSource = press.interactionSource,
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
    val press = rememberPressSpring(0.985f)
    val haptics = LocalHaptics.current
    val background by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0f), label = "rowColor")
    if (showDivider) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height) // grows for a title of two or more lines
            .then(press.modifier)
            .background(background)
            .combinedClickable(
                interactionSource = press.interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
                onLongClick = onLongClick?.let { longClick -> { haptics.heavy(); longClick() } },
            )
            .padding(start = 16.dp, top = 10.dp, end = 8.dp, bottom = 10.dp),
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
    val press = rememberPressSpring(0.85f)
    OutlinedIconButton(
        onClick = onClick,
        modifier = Modifier.size(44.dp).then(press.modifier),
        interactionSource = press.interactionSource,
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
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium), label = "chevron")
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Icon(
            RecappIcons.ChevronDown, contentDescription = null, modifier = Modifier.size(22.dp).rotate(rotation),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
