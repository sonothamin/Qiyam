@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import android.os.Build
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle

val Kufi = FontFamily(Font(R.font.reem_kufi))

/** Bangla's face. One variable file, set to each weight the type scale asks for. */
@OptIn(ExperimentalTextApi::class)
private val Bengali = FontFamily(listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
    .map { Font(R.font.noto_serif_bengali, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) })

/** The face for a language's own name, whatever the app is set in. Kufi suits neither Arabic body text nor Urdu. */
fun scriptFont(code: String) = if (code == "bn") Bengali else FontFamily.Default

/** For headings: Kufi has no Bangla letters. */
val headingFont get() = if (Lang.code == "bn") Bengali else Kufi

/** Every style in [family], the emphasized ones too. */
private fun Typography.all(family: FontFamily): Typography {
    fun TextStyle.f() = copy(fontFamily = family)
    return copy(
        displayLarge = displayLarge.f(),
        displayMedium = displayMedium.f(),
        displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(),
        headlineMedium = headlineMedium.f(),
        headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(),
        titleMedium = titleMedium.f(),
        titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(),
        bodyMedium = bodyMedium.f(),
        bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(),
        labelMedium = labelMedium.f(),
        labelSmall = labelSmall.f(),
        displayLargeEmphasized = displayLargeEmphasized.f(),
        displayMediumEmphasized = displayMediumEmphasized.f(),
        displaySmallEmphasized = displaySmallEmphasized.f(),
        headlineLargeEmphasized = headlineLargeEmphasized.f(),
        headlineMediumEmphasized = headlineMediumEmphasized.f(),
        headlineSmallEmphasized = headlineSmallEmphasized.f(),
        titleLargeEmphasized = titleLargeEmphasized.f(),
        titleMediumEmphasized = titleMediumEmphasized.f(),
        titleSmallEmphasized = titleSmallEmphasized.f(),
        bodyLargeEmphasized = bodyLargeEmphasized.f(),
        bodyMediumEmphasized = bodyMediumEmphasized.f(),
        bodySmallEmphasized = bodySmallEmphasized.f(),
        labelLargeEmphasized = labelLargeEmphasized.f(),
        labelMediumEmphasized = labelMediumEmphasized.f(),
        labelSmallEmphasized = labelSmallEmphasized.f())
}
private val ARABIC = listOf("الفجر", "الظهر", "العصر", "المغرب", "العشاء")

fun arabicName(prayer: Int, date: java.time.LocalDate?) =
    if (date != null && jumuah(prayer, date)) "الجمعة" else ARABIC[prayer]

/** Shown in Kufic in place of a prayer's name during a forbidden time. */
const val FORBIDDEN_ARABIC = "وقت النهي"

/** The prayer's name in Kufic, faint enough to read as part of the surface. */
@Composable
fun KuficName(prayer: Int, size: Int, modifier: Modifier = Modifier, date: java.time.LocalDate? = null,
              color: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = .12f)) =
    // Decoration: the name is already there in text, so screen readers skip it.
    // Faded as one layer: a see-through colour darkens where the joined letters overlap.
    Text(arabicName(prayer, date), modifier.clearAndSetSemantics {}.alpha(color.alpha), fontFamily = Kufi,
        fontSize = size.sp, color = color.copy(alpha = 1f),
        textAlign = TextAlign.End, maxLines = 1, softWrap = false)

/** Hues offered when wallpaper colors are off, as CIELAB angles. Teal, the app's own, comes first. */
val ACCENTS = listOf(185, 275, 315, 10, 75, 140)

/** A color of [hue] and [chroma] at [tone], 0 black to 100 white. */
private fun tone(hue: Int, chroma: Int, tone: Int): Color {
    val a = hue * PI / 180
    return Color(ColorUtils.LABToColor(tone.toDouble(), chroma * cos(a), chroma * sin(a)))
}

/** The swatch shown for an accent. */
fun accentColor(i: Int) = tone(ACCENTS[i], 40, 60)

/** A whole scheme from one hue, so that surfaces and containers agree with the accent. */
private fun accentScheme(accent: Int, dark: Boolean): ColorScheme {
    val h = ACCENTS.getOrElse(accent) { ACCENTS[0] }
    // Amber marks qadha, unless amber is the accent, when teal takes its place.
    val other = if (h == 75) 185 else 80
    fun t(light: Int, night: Int, chroma: Int = 40, hue: Int = h) = tone(hue, chroma, if (dark) night else light)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = t(40, 80), onPrimary = t(100, 20),
        primaryContainer = t(90, 30), onPrimaryContainer = t(10, 90),
        secondary = t(40, 80, 16), onSecondary = t(100, 20, 16),
        secondaryContainer = t(90, 30, 16), onSecondaryContainer = t(10, 90, 16),
        tertiary = t(40, 80, hue = other), onTertiary = t(100, 20, hue = other),
        tertiaryContainer = t(90, 30, hue = other), onTertiaryContainer = t(10, 90, hue = other),
        background = t(98, 6, 3), onBackground = t(10, 90, 3),
        surface = t(98, 6, 3), onSurface = t(10, 90, 3),
        surfaceVariant = t(90, 30, 6), onSurfaceVariant = t(30, 80, 6),
        surfaceContainerLowest = t(100, 4, 3), surfaceContainerLow = t(96, 10, 3),
        surfaceContainer = t(94, 12, 4), surfaceContainerHigh = t(92, 17, 4),
        surfaceContainerHighest = t(90, 22, 5),
        outline = t(50, 60, 6), outlineVariant = t(80, 30, 6))
}

@Composable
fun QiyamTheme(dark: Boolean, dynamic: Boolean, accent: Int, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val colors = when {
        dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        else -> accentScheme(accent, dark)
    }
    val t = Typography()
    val type = if (Lang.code == "bn") t.all(Bengali)
        else t.copy(displayMedium = t.displayMedium.copy(fontFamily = Kufi),
            headlineMedium = t.headlineMedium.copy(fontFamily = Kufi),
            titleLarge = t.titleLarge.copy(fontFamily = Kufi))
    MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive(),
        typography = type, content = content)
}

fun Path.khatam(center: Offset, radius: Float) {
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

/** Prayed in its time, alone or in congregation. */
fun Status.onTime() = this == Status.PRAYED || this == Status.JAMAAH

fun Status.done() = onTime() || this == Status.QADHA

/** Forbidden times use a soft amber, kept apart from the red of errors and missed prayers. */
@Composable
fun caution(): Pair<Color, Color> =
    if (MaterialTheme.colorScheme.surface.luminance() < .5f) Color(0xFF3A2F1C) to Color(0xFFE8C385)
    else Color(0xFFFBEBCB) to Color(0xFF725213)

/** Eight-point badge showing how a prayer was logged. */
@Composable
fun StatusBadge(s: Status, size: Int = 48, shape: Shape = Khatam, locked: Boolean = false) {
    val c = MaterialTheme.colorScheme
    val (bg, fg) = when (s) {
        Status.PRAYED, Status.JAMAAH -> c.primary to c.onPrimary
        Status.QADHA -> c.tertiary to c.onTertiary
        Status.MISSED -> c.error to c.onError
        else -> c.surfaceContainerHighest to c.onSurfaceVariant
    }
    Box(Modifier.size(size.dp).background(bg, shape), Alignment.Center) {
        when (s) {
            Status.PRAYED -> Icon(Icons.Rounded.Check, s.label, tint = fg)
            Status.JAMAAH -> Icon(Icons.Rounded.Groups, s.label, tint = fg)
            Status.QADHA -> Icon(Icons.Rounded.Refresh, s.label, tint = fg)
            Status.MISSED -> Icon(Icons.Rounded.Close, s.label, tint = fg)
            Status.EXCUSED -> Box(Modifier.size(16.dp, 3.dp).background(fg))
            // A dot, not a plus, until the prayer's time comes: there is nothing to add yet.
            Status.NONE -> if (locked) Box(Modifier.size(6.dp).background(c.outline, CircleShape))
                else Icon(Icons.Rounded.Add, s.label, tint = fg)
        }
    }
}

