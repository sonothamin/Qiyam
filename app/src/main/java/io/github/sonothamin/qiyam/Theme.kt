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
    Box(Modifier.size(size.dp).background(bg, MaterialShapes.Sunny.toShape()), Alignment.Center) {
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
