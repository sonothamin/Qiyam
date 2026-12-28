@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.*

fun ZonedDateTime.clock(): String = format(DateTimeFormatter.ofPattern("h:mm a"))

/** A whole-screen page over the current one, used instead of small pop-up menus. */
@Composable
fun FullScreen(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) =
    Dialog(close, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding()) {
                Page(title, close)
                content()
            }
        }
    }

@Composable
fun Page(title: String, back: () -> Unit) = TopAppBar(title = { Text(title) }, navigationIcon = {
    IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } })

/** An icon set on the eight-point star. */
@Composable
fun Mark(icon: ImageVector, size: Dp = 40.dp, color: Color = MaterialTheme.colorScheme.primaryContainer,
         tint: Color = MaterialTheme.colorScheme.onPrimaryContainer) =
    Box(Modifier.size(size).background(color, Khatam), Alignment.Center) {
        Icon(icon, null, Modifier.size(size * .5f), tint = tint)
    }

/** The "not now" sign, for forbidden times. */
@Composable
fun NoEntry(size: Dp, color: Color = MaterialTheme.colorScheme.error) = Canvas(Modifier.size(size)) {
    val w = this.size.minDimension * .12f
    val r = (this.size.minDimension - w) / 2
    drawCircle(color, r, style = Stroke(w))
    val d = r * .7071f
    drawLine(color, center - Offset(d, d), center + Offset(d, d), w)
}

/**
 * The day as a ring, midnight at the bottom and noon at the top.
 * [spans] are start and end as fractions of the day.
 */
@Composable
fun DayDial(spans: List<Pair<Float, Float>>, now: Float?, modifier: Modifier = Modifier,
            content: @Composable () -> Unit = {}) {
    val c = MaterialTheme.colorScheme
    val colors = listOf(c.primary, c.tertiary, c.secondary, c.primary, c.tertiary)
    Box(modifier.aspectRatio(1f), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 18.dp.toPx()
            val box = Size(size.width - 2 * w, size.height - 2 * w)
            val corner = Offset(w, w)
            drawArc(c.surfaceContainerHighest, 0f, 360f, false, corner, box, style = Stroke(w))
            spans.forEachIndexed { i, (from, to) ->
                val sweep = ((to - from + 1f) % 1f) * 360f
                drawArc(colors[i % colors.size], from * 360f + 90f, (sweep - 9f).coerceAtLeast(1f), false,
                    corner, box, style = Stroke(w, cap = StrokeCap.Round))
            }
            if (now != null) {
                val a = (now * 360f + 90f) * PI.toFloat() / 180f
                val at = center + Offset(cos(a), sin(a)) * (box.width / 2)
                drawPath(Path().apply { khatam(at, w) }, c.surface)
                drawPath(Path().apply { khatam(at, w * .7f) }, c.onSurface)
            }
        }
        content()
    }
}

fun ZonedDateTime.ofDay() = toLocalTime().toSecondOfDay() / 86400f

@Composable
fun Stepper(label: String, value: Int, range: IntRange, set: (Int) -> Unit, step: Int = 1) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        FilledTonalIconButton({ set((value - step).coerceIn(range)) }, enabled = value > range.first) { Text("−") }
        Text("$value", Modifier.widthIn(min = 40.dp).padding(horizontal = 8.dp))
        FilledTonalIconButton({ set((value + step).coerceIn(range)) }, enabled = value < range.last) { Text("+") }
    }

@Composable
fun Segments(options: List<String>, selected: Int, pick: (Int) -> Unit) =
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { i, label ->
            SegmentedButton(i == selected, { pick(i) }, SegmentedButtonDefaults.itemShape(i, options.size),
                icon = {}) { Text(label, maxLines = 1) }
        }
    }

/** A titled block on a rounded surface. */
@Composable
fun Block(title: String? = null, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
        .background(MaterialTheme.colorScheme.surfaceContainer).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
    content()
}

/** A large tappable row: star icon, title, current value. */
@Composable
fun Tile(icon: ImageVector, title: String, value: String, click: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
        .background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = click).padding(16.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Mark(icon, 48.dp)
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
