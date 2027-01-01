@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package io.github.sonothamin.qiyam

import android.content.Context
import java.time.LocalDate
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import kotlin.math.*
import kotlin.random.Random

/** What the last log sets off, and where on the screen it starts. */
object Celebrate {
    var press = Offset.Unspecified
    var event by mutableStateOf<Event?>(null)

    class Event(val status: Status, val at: Offset, val key: Pair<LocalDate, Int>)

    /** The badges on screen, so the effect can land on the one that was just logged. */
    val badges = HashMap<Pair<LocalDate, Int>, LayoutCoordinates>()

    fun logged(context: Context, status: Status, date: LocalDate, prayer: Int) {
        if (status != Status.PRAYED && status != Status.JAMAAH && status != Status.QADHA) return
        buzz(context, status)
        if (Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f)
            event = Event(status, press, date to prayer)
    }

    /** Jama’ah is three rising taps and a thud; praying alone is one crisp tick. */
    private fun buzz(context: Context, status: Status) {
        if (Settings.System.getInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) == 0) return
        val vibrator = context.getSystemService(Vibrator::class.java) ?: return
        val together = status == Status.JAMAAH
        val effect = if (Build.VERSION.SDK_INT >= 30 && vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK)) {
            val c = VibrationEffect.startComposition()
            if (together) {
                listOf(.4f, .7f, 1f).forEach { c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, it, 70) }
                c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 400)
            } else c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, .7f)
            c.compose()
        } else if (together) VibrationEffect.createWaveform(longArrayOf(0, 20, 70, 25, 70, 30, 350, 60), -1)
        else VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE)
        if (Build.VERSION.SDK_INT >= 33)
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        else vibrator.vibrate(effect)
    }
}

/** Marks this as the badge of a prayer: it springs up when that prayer is logged. */
fun Modifier.celebrates(date: LocalDate, prayer: Int): Modifier = composed {
    val key = date to prayer
    val scale = remember { Animatable(1f) }
    val own = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val event = Celebrate.event
    LaunchedEffect(event, key) {
        if (event?.key == key && !reduceMotion) {
            scale.snapTo(.4f)
            scale.animateTo(1f, spring(dampingRatio = .4f, stiffness = 200f))
        } else scale.snapTo(1f)
    }
    DisposableEffect(key) { onDispose { Celebrate.badges.remove(key, own[0]) } }
    onGloballyPositioned { own[0] = it; Celebrate.badges[key] = it }
        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

/** Notes where each finger lands, without taking the touch from what is under it. */
fun Modifier.trackPress(): Modifier = composed {
    val origin = remember { arrayOf(Offset.Zero) }
    onGloballyPositioned { origin[0] = it.positionOnScreen() }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                if (e.type == PointerEventType.Press) Celebrate.press = origin[0] + e.changes.first().position
            }
        }
    }
}

/** Drawn over the whole app: the lattice blooming, and a ring and gold dust around the logged badge. */
@Composable
fun CelebrationOverlay() {
    val event = Celebrate.event ?: return
    val context = LocalContext.current
    val together = event.status == Status.JAMAAH
    val time = remember(event) { Animatable(0f) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(event) {
        time.animateTo(1f, tween(if (together) 1400 else 1600, easing = LinearEasing))
        if (Celebrate.event === event) Celebrate.event = null
    }

    val ink = MaterialTheme.colorScheme.primary
    val gold = if (MaterialTheme.colorScheme.surface.luminance() < .5f) Color(0xFFF2C66D) else Color(0xFFA87514)
    val tile = latticeBrush(context.resources, ink)
    val morph = remember { Morph(MaterialShapes.Circle, MaterialShapes.Cookie9Sided) }
    val dust = remember(event) {
        List(18) { Triple(Random.nextFloat() * 2 * PI.toFloat(), 30 + Random.nextFloat() * 50, Random.nextFloat()) }
    }

    Canvas(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionOnScreen() }) {
        val corner = origin ?: return@Canvas
        val at = if (event.at == Offset.Unspecified) center else event.at - corner
        val t = time.value
        val fade = ((1f - t) / .35f).coerceIn(0f, 1f)

        if (together && !reduceMotion) {
            // A ring of lit lattice travels from the finger to the farthest corner.
            val band = 180.dp.toPx()
            val far = hypot(max(at.x, size.width - at.x), max(at.y, size.height - at.y))
            val r = max(1f, (far + band) * FastOutSlowInEasing.transform(t))
            fun ring(peak: Float) = Brush.radialGradient(
                0f to Color.Transparent,
                ((r - band) / r).coerceIn(0f, 1f) to Color.Transparent,
                ((r - band * .3f) / r).coerceIn(0f, 1f) to ink.copy(alpha = peak),
                1f to Color.Transparent,
                center = at, radius = r)
            drawRect(ring(.18f), alpha = fade)
            drawContext.canvas.saveLayer(size.toRect(), Paint())
            drawRect(tile)
            drawRect(ring(.7f * fade), blendMode = BlendMode.DstIn)
            drawContext.canvas.restore()
        }

        // Centred on the prayer's badge; on the finger only if that badge is out of sight.
        val badge = Celebrate.badges[event.key]?.takeIf {
            it.isAttached && it.boundsInWindow().height >= it.size.height / 2f
        }
        val spot = badge?.let {
            it.positionOnScreen() + Offset(it.size.width / 2f, it.size.height / 2f) - corner
        } ?: at
        val edge = badge?.let { it.size.width / 2f } ?: 24.dp.toPx()

        // An outline leaves the badge, turning from a circle into a scalloped cookie.
        val grow = if (reduceMotion) .3f else LinearOutSlowInEasing.transform((t / .6f).coerceAtMost(1f))
        val d = (edge + 22.dp.toPx() * grow) * 2
        val shape = Path().apply {
            val cubics = morph.asCubics(if (reduceMotion) 1f else grow)
            moveTo(cubics.first().anchor0X, cubics.first().anchor0Y)
            cubics.forEach {
                cubicTo(it.control0X, it.control0Y, it.control1X, it.control1Y, it.anchor1X, it.anchor1Y)
            }
            close()
        }
        translate(spot.x - d / 2, spot.y - d / 2) {
            scale(d, d, Offset.Zero) {
                drawPath(shape, ink, alpha = if (reduceMotion) fade else 1f - grow, style = Stroke(3.dp.toPx() / d))
            }
        }

        // Gold dust for praying alone: dots and tiny arches that drift up once, with no flicker.
        if (event.status == Status.PRAYED && !reduceMotion) dust.forEachIndexed { i, (angle, reach, late) ->
            val life = ((t - late * .25f) / .75f).coerceIn(0f, 1f)
            val out = edge + reach.dp.toPx() * .6f * LinearOutSlowInEasing.transform(life)
            val p = spot + Offset(cos(angle) * out, sin(angle) * out - 20.dp.toPx() * life)
            val alpha = sin(life * PI.toFloat())
            val s = (2 + late * 3).dp.toPx()
            if (i % 3 != 0) drawCircle(gold, s * .6f, p, alpha)
            else drawPath(Path().apply {
                moveTo(p.x - s, p.y + s); lineTo(p.x - s, p.y)
                quadraticTo(p.x - s, p.y - s, p.x, p.y - s * 1.7f)
                quadraticTo(p.x + s, p.y - s, p.x + s, p.y)
                lineTo(p.x + s, p.y + s); close()
            }, gold, alpha)
        }
    }
}
