@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.abs

@Composable
fun CalcSettings(cfg: Config, save: (Config) -> Unit, back: () -> Unit) {
    val k = cfg.calc
    var method by rememberSaveable { mutableStateOf(false) }
    var offsets by rememberSaveable { mutableStateOf(false) }
    fun set(i: Int, x: Int) = save(cfg.copy(calc = k.set(i, x)))
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        Page(tr("Calculation"), back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(Icons.Rounded.Build, tr("Method"), methodLabel(k, cfg.place)) { method = true }
            Text(tr("Asr"), style = MaterialTheme.typography.titleLarge)
            AsrChooser(cfg) { save(cfg.copy(hanafi = it)) }
            Block {
                Choose(tr("Isha ends"), listOf(tr("Fajr"), tr("Midnight")), k.v[3]) { set(3, it) }
                Choose(tr("Asr ends"), listOf(tr("Sunset"), tr("Early")), k.v[4]) { set(4, it) }
                Choose(tr("Night ends"), listOf(tr("Fajr"), tr("Sunrise")), k.v[5]) { set(5, it) }
                // Twilight rules only matter far from the equator.
                if (abs(cfg.place?.lat ?: 0.0) >= 48) HighLatitude(k.highLat) { set(6, it) }
            }
            Block(tr("Minutes before Fajr")) {
                Stepper(tr("Suhoor"), k.suhoor, 0..120, { set(1, it) }, 5)
                Stepper(tr("Imsak"), k.imsak, 0..30, { set(2, it) })
            }
            Block(tr("Forbidden time length (minutes)")) {
                listOf(tr("Sunrise"), tr("Noon"), tr("Sunset")).forEachIndexed { i, n ->
                    Stepper(n, k.forbidden[i], 0..45, { set(8 + i, it) }) }
            }
            Block(tr("Adjust times (minutes)")) {
                if (offsets) PRAYERS.forEachIndexed { i, p -> Stepper(tr(p), k.offsets[i], -60..60, { set(11 + i, it) }) }
                TextButton({ offsets = !offsets }) { Text(if (offsets) tr("Hide") else tr("Show each prayer")) }
            }
        }
    }
    if (method) MethodPicker(cfg, { set(0, it); method = false }) { method = false }
}

/** A two-way setting on one line. */
@Composable
private fun Choose(label: String, options: List<String>, selected: Int, pick: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Box(Modifier.width(200.dp)) { Segments(options, selected, pick = pick) }
    }

@Composable
private fun HighLatitude(selected: Int, pick: (Int) -> Unit) {
    val options = listOf(tr("Angle"), tr("Middle of night"), tr("1/7 of night"))
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("High latitude"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Box {
            OutlinedButton({ open = true }) { Text(options[selected] + "  ▾") }
            DropdownMenu(open, { open = false }) {
                options.forEachIndexed { i, o -> DropdownMenuItem({ Text(o) }, { pick(i); open = false }) }
            }
        }
    }
}
