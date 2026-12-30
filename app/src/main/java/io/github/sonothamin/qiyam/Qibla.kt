@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import android.view.Surface
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.*

/** Degrees clockwise from true north of the shortest way to the Kaaba. */
fun qibla(lat: Double, lng: Double): Float {
    val from = Math.toRadians(lat)
    val to = Math.toRadians(21.4225)
    val across = Math.toRadians(39.8262 - lng)
    val bearing = atan2(sin(across), cos(from) * tan(to) - sin(from) * cos(across))
    return ((Math.toDegrees(bearing) + 360) % 360).toFloat()
}

@Composable
fun Qibla(place: City) {
    val ctx = LocalContext.current
    val view = LocalView.current
    val sensors = remember { ctx.getSystemService(SensorManager::class.java) }
    val sensor = remember { sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    // Kept unwrapped, so that passing north does not spin the dial the long way round.
    var heading by remember { mutableStateOf<Float?>(null) }
    var unsure by remember { mutableStateOf(false) }
    val bearing = remember(place) { qibla(place.lat, place.lng) }

    // Listens only while the screen is in front.
    LifecycleResumeEffect(place) {
        // The sensor reports magnetic north; the bearing is from true north.
        val declination = GeomagneticField(place.lat.toFloat(), place.lng.toFloat(), 0f,
            System.currentTimeMillis()).declination
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val m = FloatArray(9)
                val turned = FloatArray(9)
                SensorManager.getRotationMatrixFromVector(m, e.values)
                val (x, y) = when (view.display?.rotation) {
                    Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                    Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                    Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                    else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
                }
                SensorManager.remapCoordinateSystem(m, x, y, turned)
                val now = Math.toDegrees(SensorManager.getOrientation(turned, FloatArray(3))[0].toDouble())
                    .toFloat() + declination
                val old = heading
                // The first reading too takes the short way round from north.
                heading = if (old == null) (now + 540).mod(360f) - 180 else old + ((now - old) % 360 + 540).mod(360f).minus(180) * .15f
            }
            override fun onAccuracyChanged(s: Sensor, accuracy: Int) {
                unsure = accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW
            }
        }
        if (sensor != null) sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose { sensors.unregisterListener(listener) }
    }

    // The dial swings to each reading, so opening the screen does not jump.
    val turn by animateFloatAsState(heading ?: 0f, spring(stiffness = Spring.StiffnessLow), label = "heading")
    // Nothing to say until the compass has answered.
    val shown by animateFloatAsState(if (heading != null || sensor == null) 1f else 0f, tween(500), label = "reading")
    // How far to turn: positive is clockwise.
    val off = (bearing - turn + 540).mod(360f) - 180
    // Not while the dial is still sweeping past on its way.
    val aligned = heading?.let { abs(it - turn) < 4 && abs(off) <= 4 } == true
    LaunchedEffect(aligned) { if (aligned) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS) }

    val c = MaterialTheme.colorScheme
    val text = rememberTextMeasurer()
    val letter = MaterialTheme.typography.titleMedium.copy(color = c.onSurface)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        TopAppBar(title = { Text(tr("Qibla")) }, colors = clearBar())
        Spacer(Modifier.weight(1f))
        Canvas(Modifier.padding(32.dp).widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f)) {
            val r = size.minDimension / 2
            // The fixed mark: where the top of the phone points.
            drawPath(Path().apply {
                moveTo(center.x, -6.dp.toPx()); lineTo(center.x - 10.dp.toPx(), -26.dp.toPx())
                lineTo(center.x + 10.dp.toPx(), -26.dp.toPx()); close()
            }, if (aligned) c.primary else c.onSurface)
            // The dial is inset, leaving the Kaaba an orbit of its own outside the rim.
            val dial = r * .77f
            val unit = dial / .92f
            // The dial stays dark in both states; lining up only lights its rim.
            drawCircle(c.surfaceContainerHigh, dial)
            drawCircle(if (aligned) c.primary else c.outlineVariant, dial,
                style = Stroke(if (aligned) 6.dp.toPx() else 2.dp.toPx()))
            rotate(-turn) {
                // A tick every 6 degrees, longer every 30.
                repeat(60) { i ->
                    val long = i % 5 == 0
                    rotate(i * 6f) {
                        drawLine(if (long) c.onSurfaceVariant else c.outlineVariant,
                            Offset(center.x, center.y - unit * .86f),
                            Offset(center.x, center.y - unit * if (long) .78f else .82f),
                            (if (long) 2.dp else 1.dp).toPx(), StrokeCap.Round)
                    }
                }
                // A faint eight-point rosette at the heart.
                listOf(.44f, .30f).forEach { size ->
                    drawPath(Path().apply { khatam(center, unit * size) }, c.outlineVariant, style = Stroke(1.dp.toPx()))
                }
                listOf("N", "E", "S", "W").forEachIndexed { i, s ->
                    rotate(i * 90f) {
                        val t = text.measure(s, letter)
                        drawText(t, topLeft = Offset(center.x - t.size.width / 2, center.y - unit * .72f))
                    }
                }
                rotate(bearing) {
                    drawLine(c.primary, center, Offset(center.x, center.y - unit * .5f), 6.dp.toPx(), StrokeCap.Round)
                }
                drawCircle(c.primary, 8.dp.toPx())
            }
            // Placed by angle and never rotated, so the Kaaba always stands upright.
            val angle = Math.toRadians((bearing - turn).toDouble())
            val at = center + Offset(sin(angle).toFloat(), -cos(angle).toFloat()) * (r * .89f)
            if (aligned) drawPath(Path().apply { khatam(at, r * .13f) }, c.primary.copy(alpha = .35f))
            kaaba(at, r * .17f)
        }
        Text(if (sensor == null) tr("{0}° from north", bearing.roundToInt())
            else if (aligned) tr("Facing the Qibla")
            else tr(if (off > 0) "Turn right {0}°" else "Turn left {0}°", abs(off).roundToInt()),
            modifier = Modifier.alpha(shown),
            style = MaterialTheme.typography.headlineMedium, color = if (aligned) c.primary else c.onSurface)
        Text(if (sensor == null) tr("This phone has no compass") else tr("Qibla {0}° · {1}", bearing.roundToInt(), place.name),
            style = MaterialTheme.typography.bodyLarge, color = c.onSurfaceVariant)
        if (sensor != null) Text(if (unsure) tr("Wave the phone in a figure 8 to calibrate") else tr("Hold flat, away from metal"),
            Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium,
            color = if (unsure) c.error else c.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
    }
}

/** The Kaaba seen from a corner: black cube, gold band and door. [width] is corner to corner. */
private fun DrawScope.kaaba(at: Offset, width: Float) {
    val gold = Color(0xFFE0B94F)
    val half = width / 2
    val slant = width * .2f
    val tall = width * .72f
    val front = Offset(at.x, at.y - tall / 2 + slant)
    val left = Offset(at.x - half, at.y - tall / 2)
    val right = Offset(at.x + half, at.y - tall / 2)
    val back = Offset(at.x, at.y - tall / 2 - slant)

    fun shape(p: List<Offset>) = Path().apply {
        moveTo(p[0].x, p[0].y)
        p.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
    // A strip of a side face: [u0]..[u1] along its top edge, [v0]..[v1] down its height.
    fun patch(from: Offset, to: Offset, u0: Float, u1: Float, v0: Float, v1: Float): Path {
        fun point(u: Float, v: Float) = from + (to - from) * u + Offset(0f, tall * v)
        return shape(listOf(point(u0, v0), point(u1, v0), point(u1, v1), point(u0, v1)))
    }

    drawPath(patch(left, front, 0f, 1f, 0f, 1f), Color(0xFF121212))
    drawPath(patch(front, right, 0f, 1f, 0f, 1f), Color(0xFF262626))
    drawPath(shape(listOf(back, right, front, left)), Color(0xFF454545))
    drawPath(patch(left, front, 0f, 1f, .2f, .34f), gold)
    drawPath(patch(front, right, 0f, 1f, .2f, .34f), gold)
    drawPath(patch(front, right, .3f, .64f, .52f, .94f), gold)
    // A gold edge keeps the silhouette clear on a dark ground.
    val down = Offset(0f, tall)
    drawPath(shape(listOf(back, right, right + down, front + down, left + down, left)), gold,
        style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round))
}
