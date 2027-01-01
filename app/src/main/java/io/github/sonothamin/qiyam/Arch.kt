package io.github.sonothamin.qiyam

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/** A fine speckle, tiled, to give the niche a surface. */
private fun grain(ink: Color): Brush {
    val random = java.util.Random(7)
    val pixels = IntArray(128 * 128) { ink.copy(alpha = random.nextFloat() * .035f).toArgb() }
    val bitmap = android.graphics.Bitmap.createBitmap(pixels, 128, 128, android.graphics.Bitmap.Config.ARGB_8888)
    return ShaderBrush(ImageShader(bitmap.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

/** One fleck of glitter, on the same drawing as the arch. It swells and fades [beats] times a loop. */
private class Speck(val x: Float, val y: Float, val radius: Float, val beats: Int, val offset: Float)

private val specks = java.util.Random(11).let { r ->
    List(80) {
        Speck(181 + r.nextFloat() * 890, 394 + r.nextFloat() * 750, 1.5f + r.nextFloat() * 2.5f,
            4 + r.nextInt(4), r.nextFloat() * 2 * PI.toFloat())
    }
}

/**
 * A lobed arch set right of centre that fades into the screen below.
 * Its points are measured on a drawing 843 wide. It scales with the width of a screen,
 * or, [inCard], with the card's height so the whole crown shows on the right.
 */
@Composable
fun Modifier.arch(inCard: Boolean = false, glitter: Boolean = false): Modifier {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.background
    val grain = remember(ink) { grain(ink) }
    // Read only while drawing, so a twinkle never recomposes the screen.
    val phase = if (glitter && !reduceMotion) rememberInfiniteTransition(label = "glitter").animateFloat(
        0f, 2 * PI.toFloat(), infiniteRepeatable(tween(48_000, easing = LinearEasing)), label = "phase") else null
    return drawBehind {
        val u = if (inCard) size.height / 620f else size.width / 843f
        // In a card, the apex (626, 394) is moved to the right-hand side, just below the top.
        val dx = if (inCard) size.width * .78f - 626 * u else 0f
        val dy = if (inCard) size.height * .08f - 394 * u else 0f
        val path = Path().apply {
            moveTo(181 * u, 1220 * u)
            lineTo(181 * u, 890 * u)
            cubicTo(181 * u, 800 * u, 248 * u, 722 * u, 328 * u, 710 * u)
            cubicTo(328 * u, 570 * u, 470 * u, 505 * u, 540 * u, 462 * u)
            cubicTo(575 * u, 440 * u, 600 * u, 419 * u, 626 * u, 394 * u)
            cubicTo(652 * u, 419 * u, 677 * u, 440 * u, 712 * u, 462 * u)
            cubicTo(782 * u, 505 * u, 924 * u, 570 * u, 924 * u, 710 * u)
            cubicTo(1004 * u, 722 * u, 1071 * u, 800 * u, 1071 * u, 890 * u)
            lineTo(1071 * u, 1220 * u)
        }
        // Right-to-left text starts on the right, so the arch is mirrored to the other side.
        val mirror = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
        scale(mirror, 1f) { translate(dx, dy) {
            drawPath(path, Brush.verticalGradient(listOf(ink.copy(alpha = .055f), ink.copy(alpha = .02f)),
                394 * u, 1220 * u))
            drawPath(path, grain)
            if (phase != null) clipPath(path) {
                specks.forEach {
                    // A wave with no hard edge: each speck takes 7 to 12 seconds to swell and fade.
                    val lit = ((1 + sin(phase.value * it.beats + it.offset)) / 2).pow(3)
                    val fade = ((1150 - it.y) / 750).coerceIn(0f, 1f)
                    val centre = Offset(it.x * u, it.y * u)
                    drawCircle(ink, it.radius * u * 3, centre, alpha = lit * fade * .06f)
                    drawCircle(ink, it.radius * u, centre, alpha = lit * fade * .45f)
                }
            }
            drawPath(path, ink, alpha = .16f, style = Stroke(21 * u))
        } }
        // A screen fades the arch out under its text; a card just cuts it off.
        if (!inCard) drawRect(Brush.verticalGradient(listOf(paper.copy(alpha = 0f), paper), 800 * u, 1200 * u),
            Offset(0f, 800 * u), Size(size.width, (size.height - 800 * u).coerceAtLeast(0f)))
    }
}
