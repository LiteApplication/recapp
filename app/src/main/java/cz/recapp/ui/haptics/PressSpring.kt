package cz.recapp.ui.haptics

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch

/** Pass [interactionSource] to the clickable (it only feeds the ripple) and add [modifier] (before any clip) to the same element. */
class PressSpring(val interactionSource: MutableInteractionSource, val modifier: Modifier)

/**
 * Physical press: the element is pushed down to [pressedScale] and, on release, springs back and overshoots.
 *
 * The touches are read on the Initial pass, so the feedback starts on the very frame of the touch-down and does not
 * wait for the clickable (which delays its press inside scrolling lists) and does not consume anything.
 * Touch-down plays [onDown] (a light tick by default), a lift of the finger plays [onUp] (a click as strong as the
 * press was deep by default). Moving past the touch slop (a scroll) springs back silently.
 */
@Composable
fun rememberPressSpring(
    pressedScale: Float = 0.95f,
    onDown: (() -> Unit)? = null,
    onUp: (() -> Unit)? = null,
): PressSpring {
    val haptics = LocalHaptics.current
    val source = remember { MutableInteractionSource() }
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    val mod = remember(scale, pressedScale, haptics) {
        Modifier
            .pointerInput(pressedScale, haptics) {
                awaitEachGesture {
                    val first = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    down?.invoke() ?: haptics.press()
                    scope.launch { scale.animateTo(pressedScale, spring(Spring.DampingRatioNoBouncy, Spring.StiffnessHigh)) }
                    var lifted = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.none { it.pressed }) { lifted = true; break }
                        val moved = event.changes.firstOrNull { it.id == first.id }
                            ?.let { (it.position - first.position).getDistance() > viewConfiguration.touchSlop } ?: true
                        if (moved) break
                    }
                    if (lifted) {
                        up?.invoke() ?: run {
                            val depth = ((1f - scale.value) / (1f - pressedScale).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                            haptics.impact(0.4f + 0.6f * depth)
                        }
                    }
                    scope.launch {
                        scale.animateTo(1f, spring(if (lifted) 0.4f else 0.6f, if (lifted) Spring.StiffnessMediumLow else Spring.StiffnessMedium))
                    }
                }
            }
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
    }
    return PressSpring(source, mod)
}
