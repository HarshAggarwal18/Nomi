package io.github.harshaggarwal18.nomi.panel

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos

/**
 * Speech arrives in bursts: nothing, then four words at once, then a word changed. Shown as it
 * comes, that jumps. This types it out instead: one letter per frame, a little faster when far
 * behind, so the words flow in like someone typing them. A word the speech engine corrects is
 * taken back to where it changed and typed again.
 */
@Composable
fun rememberTyped(target: String): String {
    var shown by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        val same = shown.commonPrefixWith(target).length
        if (same < shown.length) shown = target.substring(0, same)
        while (shown.length < target.length) {
            withFrameNanos { }
            val behind = target.length - shown.length
            val step = (behind / 10).coerceIn(1, 4)
            shown = target.substring(0, (shown.length + step).coerceAtMost(target.length))
        }
    }
    return shown
}

/** A soft blinking caret's opacity, 0 to 1, for the end of words still being typed. */
@Composable
fun caretAlpha(): Float {
    val blink = rememberInfiniteTransition(label = "caret")
    val a by blink.animateFloat(1f, 0.15f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "caretAlpha")
    return a
}
