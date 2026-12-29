@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.selection.selectable
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.*

fun ZonedDateTime.clock(): String = format(DateTimeFormatter.ofPattern("h:mm a"))

/** A whole-screen page over the current one, used instead of small pop-up menus. */
@Composable
fun FullScreen(title: String, close: () -> Unit, underBar: Boolean = false,
               content: @Composable ColumnScope.() -> Unit) =
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            // A list may run under the bottom bar; it then pads its own end.
            Column(if (underBar) Modifier.windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                else Modifier.safeDrawingPadding()) {
                Page(title, close)
                content()
            }
        }
    }

/** A top bar that lets the calligraphy behind the screen show through. */
@Composable
fun clearBar() = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)

/** The faint lettering behind the app's screens, inked in the theme's own colour. */
@Composable
fun Modifier.calligraphy() = clipToBounds().paint(painterResource(R.drawable.calligraphy), sizeToIntrinsics = false,
    contentScale = ContentScale.Crop, alpha = .06f, colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.primary))

@Composable
fun Page(title: String, back: () -> Unit) = TopAppBar(title = { Text(title) }, colors = clearBar(), navigationIcon = {
    IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back")) } })

private val LocalItemShape = compositionLocalOf<Shape?> { null }

/** The corners of a surface: tight inside a [Group], fully round on its own. */
@Composable
fun itemShape(): Shape = LocalItemShape.current ?: MaterialTheme.shapes.extraLarge

/** Related rows stacked as one: round outside, tight seams between. */
@Composable
fun Group(content: @Composable ColumnScope.() -> Unit) =
    CompositionLocalProvider(LocalItemShape provides RoundedCornerShape(4.dp)) {
        Column(Modifier.clip(MaterialTheme.shapes.extraLarge), Arrangement.spacedBy(2.dp), content = content)
    }

/** An icon set on a round backing. */
@Composable
fun Mark(icon: ImageVector, size: Dp = 40.dp, color: Color = MaterialTheme.colorScheme.primaryContainer,
         tint: Color = MaterialTheme.colorScheme.onPrimaryContainer) =
    Box(Modifier.size(size).background(color, CircleShape), Alignment.Center) {
        Icon(icon, null, Modifier.size(size * .5f), tint = tint)
    }

/** The "not now" sign, for forbidden times. */
@Composable
fun NoEntry(size: Dp, color: Color = caution().second) = Canvas(Modifier.size(size)) {
    val w = this.size.minDimension * .12f
    val r = (this.size.minDimension - w) / 2
    drawCircle(color, r, style = Stroke(w))
    val d = r * .7071f
    drawLine(color, center - Offset(d, d), center + Offset(d, d), w)
}

/** A full-width answer to a question; the chosen one is filled and ticked. */
@Composable
fun Choice(title: String, line: String, selected: Boolean, pick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val fg = if (selected) c.onPrimaryContainer else c.onSurface
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
        .background(if (selected) c.primaryContainer else c.surfaceContainer)
        .selectable(selected, onClick = pick).padding(horizontal = 24.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = fg, style = MaterialTheme.typography.titleLarge)
            Text(line, color = fg, style = MaterialTheme.typography.bodyMedium)
        }
        if (selected) Icon(Icons.Rounded.Check, null, tint = fg)
    }
}

@Composable
fun Stepper(label: String, value: Int, range: IntRange, set: (Int) -> Unit, step: Int = 1) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        FilledTonalIconButton({ set((value - step).coerceIn(range)) }, enabled = value > range.first,
            modifier = Modifier.semantics { contentDescription = tr("Decrease {0}", label) }) { Text("−") }
        Text("$value", Modifier.widthIn(min = 40.dp).padding(horizontal = 8.dp))
        FilledTonalIconButton({ set((value + step).coerceIn(range)) }, enabled = value < range.last,
            modifier = Modifier.semantics { contentDescription = tr("Increase {0}", label) }) { Text("+") }
    }

/** One choice of a few: a rounded track with the chosen one filled in. No outlines, so it mirrors cleanly. */
@Composable
fun Segments(options: List<String>, selected: Int, icons: List<ImageVector>? = null, pick: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(c.surfaceContainerHighest).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Box(Modifier.weight(1f).height(44.dp).clip(CircleShape)
                .background(if (on) c.primary else Color.Transparent)
                .selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { pick(i) },
                Alignment.Center) {
                val ink = if (on) c.onPrimary else c.onSurfaceVariant
                // With icons, the label is only spoken.
                if (icons != null) Icon(icons[i], label, tint = ink)
                else Text(label, color = ink, style = MaterialTheme.typography.labelLarge, maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        }
    }
}

/** A titled block on a rounded surface. */
@Composable
fun Block(title: String? = null, icon: ImageVector? = null, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(itemShape())
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (title != null) Row(verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (icon != null) Mark(icon, 48.dp)
        Text(title, style = MaterialTheme.typography.titleMedium)
    }
    content()
}

/** A large tappable row: icon, title, current value if it has one. */
@Composable
fun Tile(icon: ImageVector, title: String, value: String? = null, click: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(itemShape())
        .background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = click).padding(16.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Mark(icon, 48.dp)
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
