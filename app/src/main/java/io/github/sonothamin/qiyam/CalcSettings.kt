@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.activity.compose.BackHandler
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import kotlin.math.roundToInt

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, set: (Int) -> Unit) =
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        FilledTonalIconButton({ set(value - 1) }, enabled = value > range.first) { Text("−") }
        Text("$value", Modifier.widthIn(min = 40.dp).padding(horizontal = 8.dp))
        FilledTonalIconButton({ set(value + 1) }, enabled = value < range.last) { Text("+") }
    }

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.clip(MaterialTheme.shapes.extraLarge), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)

@Composable
fun CalcSettings(cfg: Config, save: (Config) -> Unit, back: () -> Unit) {
    val k = cfg.calc
    var open by remember { mutableStateOf<String?>(null) }
    var height by remember { mutableFloatStateOf(k.elevation.toFloat()) }
    val bg = MaterialTheme.colorScheme.surfaceContainer
    fun set(i: Int, x: Int) = save(cfg.copy(calc = k.set(i, x)))
    BackHandler(onBack = back)

    val methods = listOf("Automatic (by location)") + METHODS.map { it.second }
    val ishaEnds = listOf("Midnight", "Fajr")
    val asrEnds = listOf("Sunset", "Before forbidden time")
    val midnight = listOf("Sunset to Fajr", "Sunset to sunrise")
    val highLat = listOf("Angle based", "Middle of the night", "One seventh of the night")

    @Composable
    fun Item(title: String, value: String) = ListItem(headlineContent = { Text(title) },
        supportingContent = { Text(value) },
        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
        colors = ListItemDefaults.colors(containerColor = bg), modifier = Modifier.clickable { open = title })

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Calculation") }, navigationIcon = {
            IconButton(back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Group {
                Item("Calculation method", methods[k.method + 1])
                Item("Juristic (Asr)", MADHABS[if (cfg.hanafi) 0 else 1])
            }
            Group {
                Item("Suhoor begins", "${k.suhoor} minutes before Fajr")
                Item("Imsak", "${k.imsak} minutes before Fajr")
                Item("Isha time ends", ishaEnds[k.v[3]])
                Item("Asr time ends", asrEnds[k.v[4]])
            }
            Group {
                Item("Midnight method", midnight[k.v[5]])
                Item("High latitude adjustment", highLat[k.highLat])
                Column(Modifier.background(bg).padding(16.dp)) {
                    Row {
                        Text("Elevation", Modifier.weight(1f))
                        Text("${height.roundToInt()} m")
                    }
                    Slider(height, { height = it }, valueRange = 0f..3000f,
                        onValueChangeFinished = { set(7, height.roundToInt()) })
                }
            }
            Group {
                Item("Forbidden time", "Durations in minutes")
                Item("Custom offsets", "Shift each prayer time")
            }
        }
    }

    open?.let { title ->
        fun close() { open = null }
        @Composable
        fun Pick(options: List<String>, selected: Int, i: Int, base: Int = 0) =
            Choices(options, selected) { set(i, it + base); close() }
        AlertDialog(onDismissRequest = ::close, title = { Text(title) },
            confirmButton = { TextButton(::close) { Text("Done") } },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    when (title) {
                        "Calculation method" -> Pick(methods, k.method + 1, 0, -1)
                        "Juristic (Asr)" -> Choices(MADHABS, if (cfg.hanafi) 0 else 1) {
                            save(cfg.copy(hanafi = it == 0)); close() }
                        "Suhoor begins" -> Stepper("Minutes", k.suhoor, 0..120) { set(1, it) }
                        "Imsak" -> Stepper("Minutes", k.imsak, 0..30) { set(2, it) }
                        "Isha time ends" -> Pick(ishaEnds, k.v[3], 3)
                        "Asr time ends" -> Pick(asrEnds, k.v[4], 4)
                        "Midnight method" -> Pick(midnight, k.v[5], 5)
                        "High latitude adjustment" -> Pick(highLat, k.highLat, 6)
                        "Forbidden time" -> listOf("Sunrise", "Noon", "Sunset").forEachIndexed { i, n ->
                            Stepper(n, k.forbidden[i], 0..45) { set(8 + i, it) } }
                        else -> PRAYERS.forEachIndexed { i, p ->
                            Stepper(p.first, k.offsets[i], -60..60) { set(11 + i, it) } }
                    }
                }
            })
    }
}
