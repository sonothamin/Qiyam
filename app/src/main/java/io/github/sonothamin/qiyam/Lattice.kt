package io.github.sonothamin.qiyam

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * A tiled lattice, barely there across the screen and clearer toward the top end corner
 * (top right, or top left in right-to-left languages). Now and then a soft glint crosses that corner.
 */
@Composable
fun Modifier.lattice(): Modifier {
    val res = LocalResources.current
    val ink = MaterialTheme.colorScheme.primary
    val width = with(LocalDensity.current) { 104.dp.roundToPx() }
    val tile = remember(res, ink, width) {
        val art = res.getDrawable(R.drawable.pattern, null).mutate()
        val height = (width * art.intrinsicHeight / art.intrinsicWidth.toFloat()).roundToInt()
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        art.setTint(ink.toArgb())
        art.setBounds(0, 0, width, height)
        art.draw(android.graphics.Canvas(bitmap))
        ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    }
    // The glint takes 4 seconds, then rests for 5. Read only while drawing.
    val phase = rememberInfiniteTransition(label = "lattice").animateFloat(0f, 1f,
        infiniteRepeatable(tween(4_000, delayMillis = 5_000, easing = LinearEasing), RepeatMode.Restart),
        label = "glint")
    return clipToBounds().drawBehind {
        val side = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
        val corner = Offset(if (side > 0) size.width else 0f, 0f)
        val reach = size.maxDimension * .7f

        // The lattice, showing only as strongly as each mask allows.
        fun layer(vararg masks: Brush) {
            drawContext.canvas.saveLayer(size.toRect(), Paint())
            drawRect(tile)
            masks.forEach { drawRect(it, blendMode = BlendMode.DstIn) }
            drawContext.canvas.restore()
        }
        fun shade(alpha: Float) = Color.Black.copy(alpha = alpha)

        layer(Brush.radialGradient(0f to shade(.16f), .25f to shade(.085f), .5f to shade(.025f), 1f to shade(.01f),
            center = corner, radius = reach))

        val t = phase.value
        if (t > 0f) {
            val far = corner + Offset(-side * reach * .6f, reach * .6f)
            fun along(f: Float) = corner + (far - corner) * f
            val at = t * 1.4f - .2f
            layer(
                Brush.linearGradient(listOf(Color.Transparent, shade(.14f), Color.Transparent),
                    start = along(at - .2f), end = along(at + .2f)),
                Brush.radialGradient(listOf(shade(1f), Color.Transparent), center = corner, radius = reach))
        }
    }
}
