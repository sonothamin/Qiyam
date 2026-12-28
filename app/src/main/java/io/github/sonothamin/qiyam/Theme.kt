@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import android.os.Build
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.*

val Kufi = FontFamily(Font(R.font.reem_kufi))
val Amiri = FontFamily(Font(R.font.amiri))

@Composable
fun QiyamTheme(dark: Boolean, dynamic: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val colors = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(primary = Color(0xFF82D5C8), onPrimary = Color(0xFF003731),
            primaryContainer = Color(0xFF005048), onPrimaryContainer = Color(0xFF9EF2E4))
        else -> lightColorScheme(primary = Color(0xFF006A60), onPrimary = Color.White,
            primaryContainer = Color(0xFF9EF2E4), onPrimaryContainer = Color(0xFF00201C))
    }
    val t = Typography()
    MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(),
        typography = t.copy(displayMedium = t.displayMedium.copy(fontFamily = Kufi),
            headlineMedium = t.headlineMedium.copy(fontFamily = Kufi),
            titleLarge = t.titleLarge.copy(fontFamily = Kufi)), content = content)
}

private fun Path.khatam(center: Offset, radius: Float) {
    repeat(16) { i ->
        val r = if (i % 2 == 0) radius else radius * .7654f
        val a = i * PI.toFloat() / 8
        val x = center.x + r * cos(a)
        val y = center.y + r * sin(a)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** Two overlapped squares: the eight-point star of Islamic geometry. */
val Khatam = GenericShape { size, _ -> khatam(Offset(size.width / 2, size.height / 2), size.minDimension / 2) }

/** Faint tiled star lattice behind a surface. */
fun Modifier.girih(color: Color) = drawBehind {
    val cell = 56.dp.toPx()
    val path = Path()
    var y = 0f
    while (y < size.height + cell) {
        var x = 0f
        while (x < size.width + cell) { path.khatam(Offset(x, y), cell / 2); x += cell }
        y += cell
    }
    clipRect { drawPath(path, color, style = Stroke(1.dp.toPx())) }
}

fun Status.done() = this == Status.PRAYED || this == Status.QADHA

/** Eight-point badge showing how a prayer was logged. */
@Composable
fun StatusBadge(s: Status, size: Int = 48) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = when (s) {
        Status.PRAYED -> c.primary to c.onPrimary
        Status.QADHA -> c.tertiary to c.onTertiary
        Status.MISSED -> c.error to c.onError
        else -> c.surfaceContainerHighest to c.onSurfaceVariant
    }
    Box(Modifier.size(size.dp).background(bg, Khatam), Alignment.Center) {
        when (s) {
            Status.PRAYED -> Icon(Icons.Rounded.Check, s.label, tint = fg)
            Status.QADHA -> Icon(Icons.Rounded.Refresh, s.label, tint = fg)
            Status.MISSED -> Icon(Icons.Rounded.Close, s.label, tint = fg)
            Status.EXCUSED -> Box(Modifier.size(16.dp, 3.dp).background(fg))
            Status.NONE -> Icon(Icons.Rounded.Add, s.label, tint = fg)
        }
    }
}

@Composable
fun Choices(options: List<String>, selected: Int, pick: (Int) -> Unit) = Column(
    Modifier.clip(MaterialTheme.shapes.extraLarge), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    options.forEachIndexed { i, label ->
        ListItem(headlineContent = { Text(label) },
            trailingContent = { RadioButton(i == selected, null) },
            colors = ListItemDefaults.colors(containerColor = if (i == selected)
                MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer),
            modifier = Modifier.clickable { pick(i) })
    }
}

val MADHABS = listOf("Hanafi (later Asr)", "Shafi‘i, Maliki, Hanbali")
