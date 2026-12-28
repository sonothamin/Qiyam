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
    var name by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableIntStateOf(0) }
    var hanafi by rememberSaveable { mutableStateOf(true) }
    val c = MaterialTheme.colorScheme
    BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LinearWavyProgressIndicator(progress = { (step + 1) / 4f }, modifier = Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(Modifier.size(if (step == 0) 240.dp else 128.dp)
                .background(c.primaryContainer, MaterialShapes.Arch.toShape()), Alignment.Center) {
                Text(listOf("أهلاً", "اسم", "مكان", "العصر")[step], fontFamily = Amiri, color = c.onPrimaryContainer,
                    style = if (step == 0) MaterialTheme.typography.displayLarge else MaterialTheme.typography.headlineMedium)
            }
            Text(listOf("Ahlan wa sahlan", "Your name", "Your city", "Asr time")[step],
                style = MaterialTheme.typography.headlineMedium)
            when (step) {
                1 -> OutlinedTextField(name, { name = it.take(30) }, singleLine = true, shape = MaterialTheme.shapes.large,
                    leadingIcon = { Icon(Icons.Rounded.Person, null) })
                2 -> Choices(CITIES.map { it.name }, city) { city = it }
                3 -> Choices(MADHABS, if (hanafi) 0 else 1) { hanafi = it == 0 }
            }
        }
        Button(onClick = {
            if (step < 3) step++ else done(cfg.copy(name = name.trim(), city = city, hanafi = hanafi))
        }, enabled = step != 1 || name.isNotBlank(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(if (step == 3) "Start" else "Continue")
        }
    }
}
