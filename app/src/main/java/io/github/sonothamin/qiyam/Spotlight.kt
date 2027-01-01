package io.github.sonothamin.qiyam

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlinx.coroutines.launch

/**
 * Covers the whole screen but a circle around [target], given in screen pixels, to teach the hold.
 * The circle acts as the button under it does: [hold] on touch and hold, [tap] on a tap.
 * A tap anywhere else, or Back, is [skip].
 */
@Composable
fun Spotlight(target: Rect, hold: () -> Unit, tap: () -> Unit, skip: () -> Unit) {
    Dialog(skip, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // The scrim is drawn here, so the dialog's own dim would darken the cut-out too.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }

        val c = MaterialTheme.colorScheme
        val scope = rememberCoroutineScope()
        val press = remember { Animatable(0f) }
        // A slow swell, never a flash.
        val breath = if (reduceMotion) 0f else rememberInfiniteTransition(label = "spotlight").animateFloat(0f, 1f,
            infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "ring").value
        var origin by remember { mutableStateOf<Offset?>(null) }
        val onHold by rememberUpdatedState(hold)
        val onTap by rememberUpdatedState(tap)
        val onSkip by rememberUpdatedState(skip)
        val extra = with(LocalDensity.current) { 6.dp.toPx() }
        val radius = maxOf(target.width, target.height) / 2 + extra

        Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionOnScreen() }) {
            origin?.let { from ->
                val center = target.center - from
                fun inside(p: Offset) = (p - center).getDistance() <= radius
                Canvas(Modifier.fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .pointerInput(center, radius) {
                        detectTapGestures(
                            onPress = { p ->
                                if (inside(p)) {
                                    val filling = scope.launch {
                                        press.animateTo(1f, tween(viewConfiguration.longPressTimeoutMillis.toInt(),
                                            easing = LinearEasing))
                                    }
                                    tryAwaitRelease()
                                    filling.cancel()
                                    scope.launch { press.snapTo(0f) }
                                }
                            },
                            onLongPress = { if (inside(it)) onHold() },
                            onTap = { if (inside(it)) onTap() else onSkip() })
                    }
                    .semantics {
                        contentDescription = tr("Hold Prayed for jama’ah")
                        onClick { onSkip(); true }
                        onLongClick { onHold(); true }
                    }) {
                    // Dark in the dark theme, bright in the light one.
                    drawRect(c.surface.copy(alpha = .92f))
                    drawCircle(Color.Transparent, radius, center, blendMode = BlendMode.Clear)
                    val ring = radius + 5.dp.toPx()
                    drawCircle(c.primary, ring, center, style = Stroke(3.dp.toPx()))
                    drawCircle(c.primary.copy(alpha = .35f * (1 - breath)), ring + 16.dp.toPx() * breath, center,
                        style = Stroke(2.dp.toPx()))
                    // Fills while the finger is down.
                    val wide = ring + 8.dp.toPx()
                    drawArc(c.tertiary, -90f, 360f * press.value, false, center - Offset(wide, wide),
                        Size(wide * 2, wide * 2), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                }
                val above = with(LocalDensity.current) { (center.y - radius).coerceAtLeast(0f).toDp() }
                Column(Modifier.fillMaxWidth().height(above).padding(horizontal = 32.dp).padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Icon(Icons.Rounded.TouchApp, null, Modifier.size(48.dp), tint = c.primary)
                        Icon(Icons.Rounded.Groups, null, Modifier.size(48.dp), tint = c.primary)
                    }
                    Text(tr("Hold Prayed for jama’ah"), style = MaterialTheme.typography.titleLarge,
                        color = c.onSurface, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
