package cz.recapp.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cz.recapp.R
import cz.recapp.ui.haptics.LocalHaptics
import cz.recapp.ui.haptics.rememberPressSpring
import cz.recapp.ui.theme.RecappIcons

/** The big record button: a rounded square with a mic when idle, a circle with a stop square while recording. */
@Composable
fun RecordButton(isRecording: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, level: Float = 0f) {
    val haptics = LocalHaptics.current
    // The start feedback plays on touch-down, before the mic opens; while recording nothing may play on the way down or up
    val press = rememberPressSpring(0.9f, onDown = { if (!isRecording) haptics.start() }, onUp = {})
    val haloColor = MaterialTheme.colorScheme.errorContainer
    val haloRadius by animateFloatAsState(
        targetValue = if (isRecording) level.coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "haloRadius",
    )
    val haloAlpha by animateFloatAsState(if (isRecording) 0.6f else 0f, label = "haloAlpha")
    val corner by animateDpAsState(if (isRecording) 48.dp else 28.dp, label = "corner")
    val container by animateColorAsState(
        if (isRecording) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        label = "container",
    )
    val content by animateColorAsState(
        if (isRecording) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
        label = "content",
    )
    Box(
        modifier = modifier
            .size(96.dp)
            .drawBehind {
                if (haloAlpha > 0f) {
                    drawCircle(
                        color = haloColor.copy(alpha = haloAlpha),
                        radius = 48.dp.toPx() + haloRadius * 28.dp.toPx(),
                    )
                }
            },
    ) {
    Surface(
        onClick = onClick,
        interactionSource = press.interactionSource,
        modifier = Modifier.size(96.dp).then(press.modifier),
        shape = RoundedCornerShape(corner),
        color = container,
        contentColor = content,
        shadowElevation = 6.dp,
    ) {
        Box(contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = isRecording,
                transitionSpec = {
                    (scaleIn(spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium), initialScale = 0.4f) +
                        fadeIn(tween(150))) togetherWith
                        (scaleOut(tween(150), targetScale = 0.4f) + fadeOut(tween(100)))
                },
                contentAlignment = Alignment.Center,
                label = "recordIcon",
            ) { recording ->
                val rotation by transition.animateFloat(label = "iconRotation") { state ->
                    when (state) {
                        EnterExitState.PreEnter -> -90f
                        EnterExitState.Visible -> 0f
                        EnterExitState.PostExit -> 90f
                    }
                }
                Icon(
                    imageVector = if (recording) RecappIcons.Stop else RecappIcons.Mic,
                    contentDescription = stringResource(if (recording) R.string.stop_recording else R.string.start_recording),
                    modifier = Modifier
                        .size(if (recording) 36.dp else 40.dp)
                        .graphicsLayer { rotationZ = rotation },
                )
            }
        }
    }
    }
}
