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
import androidx.compose.foundation.layout.Box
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
import java.util.concurrent.TimeUnit
import kotlin.math.*
import nl.dionsegijn.konfetti.compose.KonfettiView
import nl.dionsegijn.konfetti.core.Party
import nl.dionsegijn.konfetti.core.Position
import nl.dionsegijn.konfetti.core.Spread
import nl.dionsegijn.konfetti.core.emitter.Emitter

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
        if (!reduceMotion &&
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f)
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

/** Drawn over the whole app: golden fireworks for a prayer, the lattice blooming for jama’ah. */
@Composable
fun CelebrationOverlay() {
    val event = Celebrate.event ?: return
    val context = LocalContext.current
    val together = event.status == Status.JAMAAH
    val time = remember(event) { Animatable(0f) }
    var origin by remember { mutableStateOf<Offset?>(null) }
    LaunchedEffect(event) {
        // The confetti needs longer than the ripple to fall and fade.
        time.animateTo(1f, tween(if (together) 1400 else 2600, easing = LinearEasing))
        if (Celebrate.event === event) Celebrate.event = null
    }
    val ink = MaterialTheme.colorScheme.primary
    val tile = latticeBrush(context.resources, ink)

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionOnScreen() }) {
        val corner = origin ?: return@Box
        if (together) Canvas(Modifier.fillMaxSize()) {
            // A ring of lit lattice travels from the finger to the farthest corner.
            val at = if (event.at == Offset.Unspecified) center else event.at - corner
            val t = time.value
            val fade = ((1f - t) / .35f).coerceIn(0f, 1f)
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
        if (event.status == Status.PRAYED) {
            val parties = remember(event) {
                // Bursts from the prayer's badge; from the finger only if that badge is out of sight.
                val badge = Celebrate.badges[event.key]?.takeIf {
                    it.isAttached && it.boundsInWindow().height >= it.size.height / 2f
                }
                val spot = badge?.let {
                    it.positionOnScreen() + Offset(it.size.width / 2f, it.size.height / 2f)
                } ?: event.at
                val at = if (spot == Offset.Unspecified) Position.Relative(.5, .4)
                    else Position.Absolute(spot.x - corner.x, spot.y - corner.y)
                val burst = Party(speed = 8f, maxSpeed = 28f, damping = .9f, spread = Spread.ROUND,
                    colors = listOf(0xFFC94A, 0xFFE08A, 0xF2A900, 0xFFF3C4).map { it or 0xFF000000.toInt() },
                    timeToLive = 1200L, fadeOutEnabled = true, position = at,
                    emitter = Emitter(80, TimeUnit.MILLISECONDS).max(70))
                // A second, smaller pop just after, like a firework.
                listOf(burst, burst.copy(delay = 220, maxSpeed = 18f,
                    emitter = Emitter(60, TimeUnit.MILLISECONDS).max(30)))
            }
            // The whole burst is faded out before it is removed, so no piece is ever cut off.
            KonfettiView(Modifier.fillMaxSize().graphicsLayer {
                alpha = FastOutSlowInEasing.transform(((1f - time.value) / .45f).coerceIn(0f, 1f))
            }, parties)
        }
    }
}
