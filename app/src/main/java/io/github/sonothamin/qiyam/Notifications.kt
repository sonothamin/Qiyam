@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** Runs [granted] once the app may post notifications, asking first where Android requires it. */
@Composable
fun rememberNotifyPermission(granted: () -> Unit, denied: () -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) granted() else denied()
    }
    return {
        val manager = ctx.getSystemService(NotificationManager::class.java)
        when {
            manager.areNotificationsEnabled() -> granted()
            Build.VERSION.SDK_INT >= 33 -> ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> denied()
        }
    }
}

/** One star per prayer; lit ones ring. */
@Composable
fun PrayerBells(notify: Notify, change: (Notify) -> Unit) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        PRAYERS.forEachIndexed { i, name ->
            val on = notify.has(i)
            Column(Modifier.clip(MaterialTheme.shapes.large)
                .toggleable(on) { change(notify.toggle(i)) }.padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Mark(Icons.Rounded.Notifications, 52.dp, if (on) c.primary else c.surfaceContainerHighest,
                    if (on) c.onPrimary else c.outline)
                Text(name, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun NotificationSettings(cfg: Config, save: (Config) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val n = cfg.notify
    var blocked by remember { mutableStateOf(false) }
    fun set(x: Notify) = save(cfg.copy(notify = x))
    fun open(intent: Intent) { runCatching { ctx.startActivity(intent) } }
    val appSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
    val enable = rememberNotifyPermission({ blocked = false; set(n.copy(on = true)) }) { blocked = true }
    BackHandler(onBack = back)

    Column(Modifier.fillMaxSize()) {
        Page("Notifications", back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Block {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Prayer reminders", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Switch(n.on, { if (it) enable() else set(n.copy(on = false)) })
                }
            }
            if (blocked) Tile(Icons.Rounded.Warning, "Notifications are blocked", "Tap to allow them") {
                open(appSettings) }
            if (n.on) {
                Block("Which prayers") { PrayerBells(n, ::set) }
                Block("Heads-up before start (min)") {
                    val values = listOf(0, 5, 10, 15, 30)
                    Segments(listOf("Off", "5", "10", "15", "30"), values.indexOf(n.early)) {
                        set(n.copy(early = values[it])) }
                }
                Block("If not logged, before it ends (min)") {
                    val values = listOf(0, 15, 30, 45)
                    Segments(listOf("Off", "15", "30", "45"), values.indexOf(n.ending)) {
                        set(n.copy(ending = values[it])) }
                }
                if (!Reminders.exact(ctx) && Build.VERSION.SDK_INT >= 31)
                    Tile(Icons.Rounded.Warning, "Reminders may be late", "Allow exact alarms") {
                        open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:${ctx.packageName}"))) }
                Tile(Icons.Rounded.Settings, "Sound and vibration", "In system settings") { open(appSettings) }
            }
        }
    }
}
