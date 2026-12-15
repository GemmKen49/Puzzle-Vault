package com.dazzle.puzzlev.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A short press is a tap; keeping the finger down for [holdMs] counts as a hold (fires once, while still
 * pressed, with a small vibration, so no need to lift first). Releasing early or dragging away cancels the hold.
 */
fun Modifier.tapOrHold(
    enabled: Boolean,
    holdMs: Int,
    onTap: () -> Unit,
    onHold: () -> Unit
): Modifier = composed {
    val tap by rememberUpdatedState(onTap)
    val hold by rememberUpdatedState(onHold)
    val haptic = LocalHapticFeedback.current
    pointerInput(enabled, holdMs) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown()
            var cancelled = false
            val up = withTimeoutOrNull(holdMs.toLong()) {
                val u = waitForUpOrCancellation()
                if (u == null) cancelled = true
                u
            }
            when {
                up != null -> tap()
                cancelled -> Unit
                else -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    hold()
                    waitForUpOrCancellation() // swallow the release
                }
            }
        }
    }
}
