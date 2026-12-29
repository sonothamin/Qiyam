@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.core.net.toUri
import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** An arched niche per prayer, with its sky and Arabic name; the lit ones ring. */
@Composable
fun PrayerChips(notify: Notify, change: (Notify) -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val c = MaterialTheme.colorScheme
        PRAYERS.forEachIndexed { i, name ->
            val on = notify.has(i)
            val fg = if (on) c.onPrimary else c.onSurfaceVariant
            Column(Modifier.weight(1f).clip(Mihrab).background(if (on) c.primary else c.surfaceContainerHighest)
                .toggleable(on, role = Role.Checkbox) { change(notify.toggle(i)) }
                .padding(top = 28.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SkyGlyph(Sky.entries[i], fg, Modifier.size(28.dp))
                KuficName(i, 12, color = fg)
                Text(name, color = fg, style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
                Block("Which prayers") { PrayerChips(n, ::set) }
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
                if (!Reminders.exact(ctx))
                    Tile(Icons.Rounded.Warning, "Reminders may be late", "Allow exact alarms") {
                        open(Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                            "package:${ctx.packageName}".toUri())) }
                Tile(Icons.Rounded.Settings, "Sound and vibration", "In system settings") { open(appSettings) }
            }
        }
    }
}
