package io.github.harshaggarwal18.nomi.panel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.harshaggarwal18.nomi.data.Hand
import io.github.harshaggarwal18.nomi.data.NomiSettings
import io.github.harshaggarwal18.nomi.ui.ClayButton
import io.github.harshaggarwal18.nomi.ui.Icons
import io.github.harshaggarwal18.nomi.ui.Nomi
import io.github.harshaggarwal18.nomi.ui.Segmented
import kotlin.math.roundToInt

/**
 * Hold the big Nomi (or Settings › Panel size): make the panel shorter and narrower until
 * everything sits under your thumb. The list above shows the size live; Done keeps it.
 */
@Composable
fun ResizeControls(
    height: Float,
    width: Float,
    hand: Hand,
    fits: Int,
    onHeight: (Float) -> Unit,
    onWidth: (Float) -> Unit,
    onHand: (Hand) -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        HorizontalDivider(color = Color(0xFFEEF2F6))
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
            Text("Fit Nomi to your thumb", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            Text("Fits about $fits", style = MaterialTheme.typography.labelMedium, color = Nomi.Muted)
        }
        SliderRow("Height", height, NomiSettings.PANEL_HEIGHT_MIN..NomiSettings.PANEL_HEIGHT_MAX, onHeight)
        SliderRow("Width", width, NomiSettings.PANEL_WIDTH_MIN..NomiSettings.PANEL_WIDTH_MAX, onWidth)
        Segmented(
            options = listOf(Hand.LEFT, Hand.RIGHT),
            selected = hand,
            label = { if (it == Hand.LEFT) "Left hand" else "Right hand" },
            onSelect = onHand,
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Reset",
                style = MaterialTheme.typography.labelLarge,
                color = Nomi.Caramel,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .clickable(role = Role.Button, onClick = onReset)
                    .padding(horizontal = 14.dp, vertical = 16.dp),
            )
            ClayButton("Done", onClick = onDone, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 10.dp))
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier.weight(1f).semantics { contentDescription = "$label of the panel" },
            colors = SliderDefaults.colors(thumbColor = Nomi.Star, activeTrackColor = Nomi.Cocoa, inactiveTrackColor = Nomi.Segment),
        )
        Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = Nomi.Muted, modifier = Modifier.padding(start = 8.dp))
    }
}

/** The corner opposite your thumb: drag it to change height and width at once. */
@Composable
fun ResizeGrip(hand: Hand, onDrag: (dx: Float, dy: Float) -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .padding(6.dp)
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Nomi.Star)
            .pointerInput(hand) { detectDragGestures { change, amount -> change.consume(); onDrag(amount.x, amount.y) } }
            .semantics { contentDescription = "Drag to resize the panel" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Grip, contentDescription = null, tint = Nomi.Cocoa, modifier = Modifier.size(20.dp))
    }
}

/**
 * Roughly where a thumb reaches without stretching, drawn from the bottom corner on your hand's
 * side. A guide, not a measurement: hands and grips differ.
 */
@Composable
fun ThumbReach(hand: Hand, bottomInset: Dp) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = maxWidth
        Canvas(Modifier.fillMaxSize()) {
            val r = size.width * 0.82f
            val cx = if (hand == Hand.LEFT) 0f else size.width
            val cy = size.height - bottomInset.toPx()
            drawArc(
                color = Nomi.Star.copy(alpha = 0.10f),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2, r * 2),
            )
            drawArc(
                color = Nomi.Star,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(cx - r, cy - r),
                size = Size(r * 2, r * 2),
                style = Stroke(width = 3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f))),
            )
        }
        Text(
            "Easy thumb reach (about)",
            style = MaterialTheme.typography.labelSmall,
            color = Nomi.Cocoa,
            modifier = Modifier
                .align(if (hand == Hand.LEFT) Alignment.BottomStart else Alignment.BottomEnd)
                .offset(x = if (hand == Hand.LEFT) w * 0.06f else -(w * 0.06f), y = -(bottomInset + w * 0.84f))
                .clip(RoundedCornerShape(99.dp))
                .background(Nomi.Star)
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .heightIn(min = 0.dp),
        )
    }
}
