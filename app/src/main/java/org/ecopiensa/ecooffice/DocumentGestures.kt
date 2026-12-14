package org.ecopiensa.ecooffice

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// The viewport starts at fit-width. One finger remains available to native
// scroll/selection; a two-finger gesture is intercepted before child scrollers.
internal fun documentZoom(current: Float, factor: Float): Float =
    if (factor.isFinite() && factor > 0f) (current * factor).coerceIn(1f, 3f) else current

@Composable
internal fun Modifier.documentGestures(onTransform: (Float, Offset) -> Unit): Modifier {
    val latest by rememberUpdatedState(onTransform)
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            var multi = false
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val pressed = event.changes.count { it.pressed }
                if (pressed >= 2) {
                    multi = true
                    // Ignore the frame where a pointer lands or lifts.
                    if (event.changes.count { it.pressed && it.previousPressed } >= 2) {
                        latest(event.calculateZoom(), event.calculatePan())
                    }
                }
                // Do not turn a pinch into an accidental single-finger drag
                // or tap when only one of the two fingers is lifted.
                if (multi) event.changes.forEach { it.consume() }
            } while (event.changes.any { it.pressed })
        }
    }
}

@Composable
internal fun DocumentZoomBar(zoom: Float, onZoom: (Float) -> Unit, label: String = "Zoom") {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), maxLines = 1)
        TextButton(enabled = zoom > 1f, onClick = { onZoom((zoom - .25f).coerceAtLeast(1f)) },
            modifier = Modifier.semantics { contentDescription = "Reducir zoom" }) { Text("−") }
        TextButton(onClick = { onZoom(1f) },
            modifier = Modifier.semantics { contentDescription = "Ajustar al ancho" }) { Text("${(zoom * 100).toInt()}%") }
        TextButton(enabled = zoom < 3f, onClick = { onZoom((zoom + .25f).coerceAtMost(3f)) },
            modifier = Modifier.semantics { contentDescription = "Ampliar zoom" }) { Text("+") }
    }
}
