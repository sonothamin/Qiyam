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
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun Onboarding(cfg: Config, done: (Config) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(cfg.name.orEmpty()) }
    var place by remember { mutableStateOf(cfg.place) }
    var hanafi by rememberSaveable { mutableStateOf(true) }
    val c = MaterialTheme.colorScheme
    BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LinearWavyProgressIndicator(progress = { (step + 1) / 3f }, modifier = Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(112.dp).background(c.primaryContainer, MaterialShapes.Sunny.toShape()), Alignment.Center) {
                Icon(listOf(Icons.Rounded.Person, Icons.Rounded.LocationOn, Icons.Rounded.DateRange)[step], null,
                    Modifier.size(48.dp), tint = c.onPrimaryContainer)
            }
            Text(listOf("Your name", "Your location", "Asr time")[step], style = MaterialTheme.typography.headlineMedium)
            when (step) {
                0 -> OutlinedTextField(name, { name = it.take(30) }, singleLine = true, shape = MaterialTheme.shapes.large)
                1 -> LocationPicker(place) { place = it }
                else -> Choices(MADHABS, if (hanafi) 0 else 1) { hanafi = it == 0 }
            }
        }
        Button(onClick = {
            if (step < 2) step++ else done(cfg.copy(name = name.trim(), place = place, hanafi = hanafi))
        }, enabled = (step != 0 || name.isNotBlank()) && (step != 1 || place != null), modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(if (step == 2) "Start" else "Continue")
        }
    }
}
