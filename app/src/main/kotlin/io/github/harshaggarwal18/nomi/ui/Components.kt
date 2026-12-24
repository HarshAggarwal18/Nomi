package io.github.harshaggarwal18.nomi.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * One of Nomi's pictures. Decorative unless a description is given.
 * [NomiArt.CUSTOM] draws the picture of your own being worn.
 */
@Composable
fun NomiPicture(@DrawableRes res: Int, size: Dp, modifier: Modifier = Modifier, description: String? = null) {
    if (res == NomiArt.CUSTOM) {
        val custom = NomiArt.customPicture
        if (custom != null) {
            val image = androidx.compose.runtime.remember(custom) { custom.asImageBitmap() }
            Image(bitmap = image, contentDescription = description, modifier = modifier.size(size))
            return
        }
    }
    Image(
        painter = painterResource(if (res == NomiArt.CUSTOM) NomiArt.faceHappy else res),
        contentDescription = description,
        modifier = modifier.size(size),
    )
}

/**
 * The one bold button: star yellow, cocoa outline and a solid shadow that it presses into.
 * Used only for the main action on a screen.
 */
@Composable
fun ClayButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val drop = if (pressed) 1.dp else 5.dp
    val shape = RoundedCornerShape(20.dp)
    Box(modifier.padding(bottom = 5.dp).alpha(if (enabled) 1f else 0.5f)) {
        Box(
            Modifier
                .matchParentSize()
                .offset(y = 5.dp)
                .background(Nomi.Cocoa, shape)
        )
        Row(
            modifier = Modifier
                .offset(y = 5.dp - drop)
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .clip(shape)
                .background(Nomi.Star)
                .border(2.5.dp, Nomi.Cocoa, shape)
                .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Text(text, fontFamily = Nunito, fontWeight = FontWeight.Black, fontSize = 19.sp, color = Nomi.Cocoa)
        }
    }
}

/** A small square clay button, like the + at the top of the list. */
@Composable
fun ClayIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .size(48.dp)
            .padding(bottom = 4.dp)
            .shadow(0.dp, shape)
    ) {
        Box(Modifier.matchParentSize().offset(y = 4.dp).background(Nomi.Cocoa, shape))
        Box(
            Modifier
                .matchParentSize()
                .clip(shape)
                .background(Nomi.Star)
                .border(2.5.dp, Nomi.Cocoa, shape)
                .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
                .semantics { contentDescription = description },
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = Nomi.Cocoa, modifier = Modifier.size(20.dp))
        }
    }
}

/** A round, quiet icon button (back, close, settings). 44dp so it is easy to hit. */
@Composable
fun SoftIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, background: Color = Nomi.Mist) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(background)
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Nomi.Cocoa, modifier = Modifier.size(20.dp))
    }
}

/** Two or three options side by side, like "Simple | Detailed". */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    track: Color = Nomi.Mist,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(track)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .then(if (on) Modifier.shadow(1.dp, RoundedCornerShape(12.dp)).background(Nomi.Chosen) else Modifier)
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .semantics { this.selected = on },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** The round tick on each task. Ticking turns it green; the row fades and strikes through. */
@Composable
fun TickCircle(done: Boolean, label: String, onToggle: () -> Unit, modifier: Modifier = Modifier, size: Dp = 28.dp) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics {
                contentDescription = (if (done) "Mark not done: " else "Mark done: ") + label
                stateDescription = if (done) "Done" else "Not done"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(if (done) Nomi.Success else Nomi.White)
                .border(BorderStroke(2.5.dp, if (done) Nomi.Success else Nomi.Muted), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (done) Icon(Icons.Check, contentDescription = null, tint = Nomi.White, modifier = Modifier.size(size * 0.6f))
        }
    }
}

/** A small rounded label, like "Today, 7:00 PM" or "Study". */
@Composable
fun Pill(text: String, background: Color, ink: Color, modifier: Modifier = Modifier, dashed: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(999.dp)
    Box(
        modifier
            .clip(shape)
            .background(background)
            .then(if (dashed) Modifier.border(1.5.dp, ink.copy(alpha = 0.6f), shape) else Modifier)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick).sizeIn(minHeight = 36.dp) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}

/** Line icons drawn to match the design (2.5px strokes, round caps). No icon library needed. */
object Icons {
    val Plus: ImageVector = stroke("plus", "M12 5v14M5 12h14", width = 3.4f)
    val Check: ImageVector = stroke("check", "M5 12.5l4.5 4.5L19 7.5", width = 3.2f)
    val Close: ImageVector = stroke("close", "M6 6l12 12M18 6L6 18")
    val Back: ImageVector = stroke("back", "M15 6l-6 6 6 6")
    val Settings: ImageVector = stroke("settings", "M12 15a3 3 0 1 0 0-6a3 3 0 1 0 0 6M10.3 3h3.4l.5 2.4l1.6.9l2.3-.8l1.7 2.9l-1.8 1.6v1.9l1.8 1.6l-1.7 2.9l-2.3-.8l-1.6.9l-.5 2.4h-3.4l-.5-2.4l-1.6-.9l-2.3.8l-1.7-2.9l1.8-1.6v-1.9L4.2 8.4l1.7-2.9l2.3.8l1.6-.9z", width = 2f)
    val PinchOut: ImageVector = stroke("pinch_out", "M10 10L4 4M4 4v5M4 4h5M14 14l6 6M20 20v-5M20 20h-5", width = 2.2f)
    val PinchIn: ImageVector = stroke("pinch_in", "M4 4l6 6M10 10V5M10 10H5M20 20l-6-6M14 14v5M14 14h5", width = 2.2f)
    val Bell: ImageVector = stroke("bell", "M6 16V11a6 6 0 1 1 12 0v5l2 2H4zM10 21h4", width = 2.2f)
    val Trash: ImageVector = stroke("trash", "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13", width = 2.2f)
    val Edit: ImageVector = stroke("edit", "M4 20h4L19 9l-4-4L4 16zM13 7l4 4", width = 2.2f)
    val Expand: ImageVector = stroke("expand", "M14 4h6v6M10 20H4v-6M20 4l-7 7M4 20l7-7", width = 2.2f)
    val Lock: ImageVector = stroke("lock", "M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3", width = 2.2f)
    val Unlock: ImageVector = stroke("unlock", "M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 6.8-1.2", width = 2.2f)
    val Mic: ImageVector = stroke("mic", "M12 4a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V7a3 3 0 0 1 3-3M6 11.5a6 6 0 0 0 12 0M12 17.5V20", width = 2.2f)
    val Send: ImageVector = stroke("send", "M12 19V5M6 11l6-6 6 6", width = 2.8f)
    val Down: ImageVector = stroke("down", "M6 9l6 6 6-6")
    val Money: ImageVector = stroke("money", "M3.5 7.5h15a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-15zM3.5 7.5l11-3.5v3.5M15.5 13.5h2", width = 2.2f)
    val Select: ImageVector = stroke("select", "M4 6.5l1.8 1.8L9 5M12 7h8M4 13.5l1.8 1.8L9 12M12 14h8M12 20h8M4.5 20h3", width = 2.2f)
    val Share: ImageVector = stroke("share", "M12 15V4M7.5 8.5L12 4l4.5 4.5M5 13v6.5h14V13", width = 2.2f)
    val Grip: ImageVector = stroke("grip", "M6 12l6-6M6 18l12-12M12 18l6-6", width = 2.4f)
    val Link: ImageVector = stroke("link", "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1", width = 2.2f)
    val Details: ImageVector = stroke("details", "M6 4h9l3 3v13H6zM9 11h6M9 15h4", width = 2.2f)
    val Copy: ImageVector = stroke("copy", "M9 9h10v11H9zM5 15V4h10", width = 2.2f)
    val Keyboard: ImageVector = stroke("keyboard", "M3 7h18v11H3zM7 10.5h.01M11 10.5h.01M15 10.5h.01M8 14.5h8", width = 2.2f)

    private fun stroke(name: String, pathData: String, width: Float = 2.5f): ImageVector =
        ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = PathParser().parsePathString(pathData).toNodes(),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
            .build()
}

/** A section label in the list, like "Overdue" or "Notes". */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = Nomi.Muted) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = color, modifier = modifier)
}

@Composable
fun RowScope.Spacer1() = androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
