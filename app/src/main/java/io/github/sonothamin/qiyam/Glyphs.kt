package io.github.sonothamin.qiyam

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import kotlin.math.*

/** A pointed arch, the outline of a mihrab. */
val Mihrab = GenericShape { s, _ ->
    val w = s.width
    val h = s.height
    moveTo(0f, h)
    lineTo(0f, h * .45f)
    cubicTo(0f, h * .2f, w * .3f, h * .14f, w / 2, 0f)
    cubicTo(w * .7f, h * .14f, w, h * .2f, w, h * .45f)
    lineTo(w, h)
    close()
}

enum class Sky { FAJR, DHUHR, ASR, MAGHRIB, ISHA, SUHOOR, IMSAK }

/** The sky at a time of day, drawn so a prayer can be found without reading. */
@Composable
fun SkyGlyph(sky: Sky, tint: Color, modifier: Modifier) = Canvas(modifier) {
    val s = size.minDimension
    val w = s * .085f
    fun at(x: Float, y: Float) = Offset(center.x + (x - .5f) * s, center.y + (y - .5f) * s)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(tint, at(x1, y1), at(x2, y2), w, StrokeCap.Round)
    fun rays(x: Float, y: Float, from: Float, to: Float, angles: List<Int>) = angles.forEach {
        val a = it * PI.toFloat() / 180
        line(x + from * cos(a), y + from * sin(a), x + to * cos(a), y + to * sin(a))
    }
    fun half(y: Float, r: Float) = drawArc(tint, 180f, 180f, true, at(.5f - r, y - r), Size(2 * r * s, 2 * r * s))
    when (sky) {
        Sky.FAJR -> { half(.7f, .2f); line(.1f, .78f, .9f, .78f); rays(.5f, .7f, .3f, .42f, listOf(225, 270, 315)) }
        Sky.DHUHR -> { drawCircle(tint, s * .2f, center); rays(.5f, .5f, .32f, .43f, List(8) { it * 45 }) }
        Sky.ASR -> {
            drawCircle(tint, s * .18f, at(.58f, .48f)); rays(.58f, .48f, .27f, .36f, listOf(180, 225, 270, 315, 0))
            line(.1f, .84f, .9f, .84f)
        }
        Sky.MAGHRIB -> { half(.6f, .26f); line(.1f, .68f, .9f, .68f); line(.28f, .84f, .72f, .84f) }
        Sky.ISHA -> {
            val moon = Path().apply { addOval(androidx.compose.ui.geometry.Rect(at(.43f, .54f), s * .34f)) }
            val bite = Path().apply { addOval(androidx.compose.ui.geometry.Rect(at(.6f, .4f), s * .3f)) }
            drawPath(Path().apply { op(moon, bite, PathOperation.Difference) }, tint)
            drawPath(Path().apply { khatam(at(.76f, .3f), s * .13f) }, tint)
        }
        Sky.SUHOOR -> {
            drawArc(tint, 0f, 180f, true, at(.15f, .25f), Size(s * .7f, s * .6f))
            line(.38f, .18f, .38f, .38f); line(.62f, .18f, .62f, .38f)
        }
        Sky.IMSAK -> {
            line(.25f, .14f, .75f, .14f); line(.25f, .86f, .75f, .86f)
            line(.3f, .14f, .7f, .86f); line(.7f, .14f, .3f, .86f)
        }
    }
}
