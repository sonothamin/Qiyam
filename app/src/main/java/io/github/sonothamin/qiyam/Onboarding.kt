@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun Onboarding(cfg: Config, done: (Config) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(cfg.name.orEmpty()) }
    var place by remember { mutableStateOf(cfg.place) }
    var hanafi by rememberSaveable { mutableStateOf(true) }
    val c = MaterialTheme.colorScheme
    val ready = (step != 0 || name.isNotBlank()) && (step != 1 || place != null)
    fun advance() {
        if (!ready) return
        if (step < 2) step++ else done(cfg.copy(name = name.trim(), place = place, hanafi = hanafi))
    }
    BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize().girih(c.primary.copy(alpha = .06f)).safeDrawingPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(128.dp).background(c.primaryContainer, Khatam), Alignment.Center) {
                Icon(listOf(Icons.Rounded.Person, Icons.Rounded.LocationOn, Icons.Rounded.DateRange)[step], null,
                    Modifier.size(48.dp), tint = c.onPrimaryContainer)
            }
            Text(listOf("السلام عليكم", "أين أنت؟", "العصر")[step], fontFamily = Amiri, color = c.primary,
                style = MaterialTheme.typography.displayMedium)
            when (step) {
                0 -> NameField(name, { name = it.take(30) }, ::advance)
                1 -> LocationPicker(place) { place = it }
                else -> Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AsrCard("Hanafi", 2, hanafi, Modifier.weight(1f)) { hanafi = true }
                    AsrCard("Shafi‘i, Maliki, Hanbali", 1, !hanafi, Modifier.weight(1f)) { hanafi = false }
                }
            }
        }
        // Three stars mark the step.
        Row(Modifier.padding(bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            repeat(3) { i ->
                Box(Modifier.size(if (i == step) 18.dp else 12.dp)
                    .background(if (i <= step) c.primary else c.surfaceContainerHighest, Khatam))
            }
        }
        Button(::advance, Modifier.fillMaxWidth().height(56.dp), enabled = ready) {
            Text(if (step == 2) "Start" else "Continue")
        }
    }
}

/** The name is set large, like a title, instead of sitting in a form box. */
@Composable
private fun NameField(value: String, change: (String) -> Unit, next: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.displayMedium.copy(color = c.onSurface, textAlign = TextAlign.Center)
    BasicTextField(value, change, Modifier.fillMaxWidth(), singleLine = true, textStyle = style,
        cursorBrush = SolidColor(c.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { next() }),
        decorationBox = { field ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth(), Alignment.Center) {
                    if (value.isEmpty()) Text("Your name", style = style, color = c.outline)
                    field()
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f), 2.dp, c.outlineVariant)
                    Box(Modifier.padding(horizontal = 8.dp).size(16.dp).background(c.primary, Khatam))
                    HorizontalDivider(Modifier.weight(1f), 2.dp, c.outlineVariant)
                }
            }
        })
}

/** Asr starts when a shadow grows by one or two times the object's height; draw it. */
@Composable
private fun AsrCard(label: String, length: Int, selected: Boolean, modifier: Modifier, pick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val fg = if (selected) c.onPrimaryContainer else c.onSurfaceVariant
    Column(modifier.fillMaxHeight().clip(MaterialTheme.shapes.extraLarge)
        .background(if (selected) c.primaryContainer else c.surfaceContainer)
        .selectable(selected, onClick = pick).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(80.dp)) {
            val h = minOf(32.dp.toPx(), size.width / 3.2f)
            val ground = size.height - 8.dp.toPx()
            val x = (size.width - h * 2) / 2
            val top = Offset(x, ground - h)
            val tip = Offset(x + h * length, ground)
            val sun = Offset(x - (tip.x - x) * .6f, ground - h * 1.6f)
            drawLine(fg.copy(alpha = .3f), Offset(0f, ground), Offset(size.width, ground), 1.dp.toPx())
            drawLine(fg.copy(alpha = .5f), sun, tip, 1.dp.toPx())
            drawLine(fg, Offset(x, ground), top, 5.dp.toPx())
            drawLine(c.primary, Offset(x, ground), tip, 5.dp.toPx())
            drawCircle(c.tertiary, 7.dp.toPx(), sun)
        }
        Text("×$length", style = MaterialTheme.typography.headlineMedium, color = fg)
        Text(label, textAlign = TextAlign.Center, color = fg)
    }
}
