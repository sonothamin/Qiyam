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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun Settings(cfg: Config, save: (Config) -> Unit) {
    var calc by rememberSaveable { mutableStateOf(false) }
    if (calc) { CalcSettings(cfg, save) { calc = false }; return }
    var location by rememberSaveable { mutableStateOf(false) }
    if (location) { LocationScreen(cfg, save) { location = false }; return }
    var dialog by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    val item = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer)

    @Composable
    fun Row(title: String, value: String, key: String) = ListItem(headlineContent = { Text(title) },
        supportingContent = { Text(value) }, colors = item,
        modifier = Modifier.clickable { draft = cfg.name.orEmpty(); dialog = key })

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Settings") })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.clip(MaterialTheme.shapes.extraLarge), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row("Name", cfg.name.orEmpty(), "name")
                ListItem(headlineContent = { Text("Location") }, colors = item,
                    supportingContent = { Text(cfg.place?.name.orEmpty()) },
                    trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
                    modifier = Modifier.clickable { location = true })
                ListItem(headlineContent = { Text("Calculation") }, colors = item,
                    supportingContent = { Text("Method, times and offsets") },
                    trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
                    modifier = Modifier.clickable { calc = true })
            }
            Text("Theme", style = MaterialTheme.typography.titleLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("System", "Light", "Dark").forEachIndexed { i, label ->
                    SegmentedButton(cfg.theme == i, { save(cfg.copy(theme = i)) },
                        SegmentedButtonDefaults.itemShape(i, 3)) { Text(label) }
                }
            }
            if (android.os.Build.VERSION.SDK_INT >= 31) ListItem(
                headlineContent = { Text("Wallpaper colors") }, colors = item,
                trailingContent = { Switch(cfg.dynamic, { save(cfg.copy(dynamic = it)) }) },
                modifier = Modifier.clip(MaterialTheme.shapes.extraLarge))
        }
    }
    dialog?.let { key ->
        AlertDialog(onDismissRequest = { dialog = null },
            title = { Text(when (key) { "name" -> "Name"; "place" -> "Location"; else -> "" }) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    when (key) {
                        "name" -> OutlinedTextField(draft, { draft = it.take(30) }, singleLine = true)
                    }
                }
            },
            confirmButton = {
                TextButton({
                    if (key == "name") save(cfg.copy(name = draft.trim()))
                    dialog = null
                }, enabled = key != "name" || draft.isNotBlank()) { Text(if (key == "name") "Save" else "Done") }
            })
    }
}
