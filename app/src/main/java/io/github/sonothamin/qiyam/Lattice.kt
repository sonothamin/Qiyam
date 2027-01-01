package io.github.sonothamin.qiyam

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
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
 * A faint tiled lattice in the top end corner (top right, or top left in right-to-left
 * languages), gone before it reaches the headings or the content below.
 */
@Composable
fun Modifier.lattice(): Modifier {
    val tile = latticeBrush(LocalResources.current, MaterialTheme.colorScheme.primary)
    return clipToBounds().drawBehind {
        val corner = Offset(if (layoutDirection == LayoutDirection.Rtl) 0f else size.width, 0f)
        val reach = size.minDimension

        // The lattice, showing only as strongly as the gradient allows.
        fun shade(alpha: Float) = Color.Black.copy(alpha = alpha)
        drawContext.canvas.saveLayer(size.toRect(), Paint())
        drawRect(tile)
        drawRect(Brush.radialGradient(0f to shade(.09f), .35f to shade(.04f), .65f to shade(.012f), 1f to shade(0f),
            center = corner, radius = reach), blendMode = BlendMode.DstIn)
        drawContext.canvas.restore()
    }
}

/** The tile of the lattice in [ink], repeating in both directions. */
@Composable
fun latticeBrush(res: android.content.res.Resources, ink: Color): ShaderBrush {
    val width = with(LocalDensity.current) { 104.dp.roundToPx() }
    return remember(res, ink, width) {
        val art = res.getDrawable(R.drawable.pattern, null).mutate()
        val height = (width * art.intrinsicHeight / art.intrinsicWidth.toFloat()).roundToInt()
        val bitmap = android.graphics.Bitmap.createBitmap(width, height, android.graphics.Bitmap.Config.ARGB_8888)
        art.setTint(ink.toArgb())
        art.setBounds(0, 0, width, height)
        art.draw(android.graphics.Canvas(bitmap))
        ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
    }
}
