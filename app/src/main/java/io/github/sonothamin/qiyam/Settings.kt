@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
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

@Composable
fun Settings(cfg: Config, save: (Config) -> Unit, db: Db, imported: () -> Unit) {
    var page by rememberSaveable { mutableStateOf("") }
    val back = { page = "" }
    when (page) {
        "location" -> return LocationScreen(cfg, save, back)
        "calc" -> return CalcSettings(cfg, save, back)
        "notify" -> return NotificationSettings(cfg, save, back)
        "backup" -> return BackupScreen(cfg, save, db, imported, back)
        "about" -> return About(back)
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Settings") })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            var name by remember(cfg.name) { mutableStateOf(cfg.name.orEmpty()) }
            var editing by remember { mutableStateOf(false) }
            val focus = LocalFocusManager.current
            fun done() {
                name = name.trim()
                save(cfg.copy(name = name))
                focus.clearFocus()
            }
            val tick: @Composable () -> Unit = { IconButton({ done() }) { Icon(Icons.Rounded.Check, "Save name") } }
            OutlinedTextField(name, { name = it.take(30) },
                Modifier.fillMaxWidth().onFocusChanged { editing = it.isFocused },
                singleLine = true, label = { Text("Your name") },
                leadingIcon = { Icon(Icons.Rounded.Person, null) },
                trailingIcon = if (editing) tick else null,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }),
                shape = MaterialTheme.shapes.extraLarge)
            Tile(Icons.Rounded.LocationOn, "Location", cfg.place?.name.orEmpty()) { page = "location" }
            Tile(Icons.Rounded.DateRange, "Calculation", methodLabel(cfg.calc, cfg.place)) { page = "calc" }
            Tile(Icons.Rounded.Notifications, "Notifications", if (cfg.notify.on) "On" else "Off") { page = "notify" }
            Tile(Icons.Rounded.Share, "Backup", "Import and export") { page = "backup" }
            Block("Theme") {
                Segments(listOf("System", "Light", "Dark"), cfg.theme) { save(cfg.copy(theme = it)) }
                if (android.os.Build.VERSION.SDK_INT >= 31) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Wallpaper colors", Modifier.weight(1f))
                    Switch(cfg.dynamic, { save(cfg.copy(dynamic = it)) })
                }
            }
            Tile(Icons.Rounded.Info, "About", "Version, source, license") { page = "about" }
        }
    }
}
