@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlin.math.*

val Gold = Color(0xFFD9AE52)
val Night = Color(0xFF142048)
val Kufi = FontFamily(Font(R.font.reem_kufi))
val Amiri = FontFamily(Font(R.font.amiri))

val Arch = GenericShape { s, _ ->
    val w = s.width; val h = s.height
    moveTo(0f, h); lineTo(0f, h * .36f)
    cubicTo(0f, h * .16f, w * .34f, h * .12f, w / 2, 0f)
    cubicTo(w * .66f, h * .12f, w, h * .16f, w, h * .36f)
    lineTo(w, h); close()
}
val Star = GenericShape { s, _ ->
    for (i in 0 until 16) {
        val r = s.minDimension / 2 * if (i % 2 == 0) 1f else .76f
        val x = s.width / 2 + r * cos(i * PI / 8).toFloat()
        val y = s.height / 2 + r * sin(i * PI / 8).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
fun QiyamTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF6FD0BC), onPrimary = Color(0xFF00382F), secondaryContainer = Color(0xFF2B3A6B),
        background = Color(0xFF0C1330), surface = Color(0xFF0C1330), surfaceContainer = Color(0xFF151F45))
    else lightColorScheme(
        primary = Color(0xFF0F6E66), secondaryContainer = Color(0xFFDCE5EC), onSecondaryContainer = Night,
        background = Color(0xFFF1F4F4), surface = Color(0xFFF1F4F4), surfaceContainer = Color.White,
        onSurface = Night)
    val t = Typography()
    MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(),
        typography = t.copy(
            displayMedium = t.displayMedium.copy(fontFamily = Kufi),
            headlineMedium = t.headlineMedium.copy(fontFamily = Kufi),
            titleLarge = t.titleLarge.copy(fontFamily = Kufi)), content = content)
}

fun Status.done() = this == Status.PRAYED || this == Status.QADHA

@Composable
fun StatusStar(s: Status, size: Int = 44) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = when (s) {
        Status.PRAYED -> c.primary to c.onPrimary
        Status.QADHA -> Gold to Night
        Status.MISSED -> c.errorContainer to c.onErrorContainer
        else -> c.secondaryContainer to c.onSecondaryContainer
    }
    Box(Modifier.size(size.dp).background(bg, Star), Alignment.Center) { Text(s.mark, color = fg) }
}
