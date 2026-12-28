package io.github.sonothamin.qiyam

import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Onboarding(prefs: SharedPreferences, done: (String) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf("") }
    var city by rememberSaveable { mutableIntStateOf(0) }
    var hanafi by rememberSaveable { mutableStateOf(true) }
    BackHandler(step > 0) { step-- }
    Column(Modifier.fillMaxSize().imePadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        LinearProgressIndicator(progress = { (step + 1) / 4f }, modifier = Modifier.fillMaxWidth())
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Spacer(Modifier.height(24.dp))
            if (step == 0) Box(Modifier.size(220.dp, 280.dp).clip(Arch).background(Night), Alignment.Center) {
                Text("أهلاً", fontFamily = Amiri, fontSize = 72.sp, color = Gold)
            }
            Text(listOf("Ahlan wa sahlan", "What should we call you?", "Where do you pray?",
                "When does your Asr begin?")[step],
                style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            when (step) {
                0 -> Text("Your prayers, kept on your phone only.", textAlign = TextAlign.Center)
                1 -> OutlinedTextField(name, { name = it.take(30) }, label = { Text("Your name") }, singleLine = true)
                else -> {
                    val options = if (step == 2) CITIES.map { it.name }
                        else listOf("Later (Hanafi)", "Earlier (Shafi‘i, Maliki, Hanbali)")
                    val selected = if (step == 2) city else if (hanafi) 0 else 1
                    options.forEachIndexed { i, label ->
                        Surface(onClick = { if (step == 2) city = i else hanafi = i == 0 },
                            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                            color = if (i == selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainer) {
                            Text(label, Modifier.padding(18.dp))
                        }
                    }
                }
            }
        }
        Button(onClick = {
            if (step < 3) step++ else {
                prefs.edit().putString("name", name.trim()).putInt("city", city)
                    .putBoolean("hanafi", hanafi).apply()
                done(name.trim())
            }
        }, enabled = step != 1 || name.isNotBlank(), modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(if (step == 3) "Start tracking" else "Continue")
        }
    }
}
