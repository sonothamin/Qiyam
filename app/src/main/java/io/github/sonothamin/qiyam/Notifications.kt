@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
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
fun PrayerChips(notify: Notify, cascade: Boolean = false, change: (Notify) -> Unit) {
    // With [cascade], they start unlit and light one by one, to show that each is a switch.
    var shown by remember { mutableIntStateOf(if (cascade) 0 else PRAYERS.size) }
    LaunchedEffect(Unit) {
        if (shown == 0) delay(400)
        while (shown < PRAYERS.size) { shown++; delay(160) }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val c = MaterialTheme.colorScheme
        PRAYERS.forEachIndexed { i, name ->
            val on = notify.has(i) && i < shown
            val fg by animateColorAsState(if (on) c.onPrimary else c.onSurfaceVariant, label = "ink")
            val fill by animateColorAsState(if (on) c.primary else c.surfaceContainerHighest, label = "fill")
            val scale by animateFloatAsState(if (on) 1f else .9f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                label = "pop")
            Column(Modifier.weight(1f).graphicsLayer { scaleX = scale; scaleY = scale }.clip(Mihrab).background(fill)
                // A tap ends the cascade and then acts on the real setting.
                .toggleable(on, role = Role.Checkbox) { shown = PRAYERS.size; change(notify.toggle(i)) }
                .padding(top = 28.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SkyGlyph(Sky.entries[i], fg, Modifier.size(28.dp))
                KuficName(i, 12, color = fg)
                Text(tr(name), color = fg, style = MaterialTheme.typography.labelSmall, maxLines = 1)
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
        Page(tr("Notifications"), back)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Block {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("Prayer reminders"), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    Switch(n.on, { if (it) enable() else set(n.copy(on = false)) })
                }
            }
            if (blocked) Tile(Icons.Rounded.Warning, tr("Notifications are blocked"), tr("Tap to allow them")) {
                open(appSettings) }
            if (n.on) {
                Block(tr("Which prayers")) { PrayerChips(n, change = ::set) }
                Block(tr("Heads-up before start (min)")) {
                    val values = listOf(0, 5, 10, 15, 30)
                    Segments(listOf(tr("Off"), "5", "10", "15", "30"), values.indexOf(n.early)) {
                        set(n.copy(early = values[it])) }
                }
                Block(tr("If not logged, before it ends (min)")) {
                    val values = listOf(0, 15, 30, 45)
                    Segments(listOf(tr("Off"), "15", "30", "45"), values.indexOf(n.ending)) {
                        set(n.copy(ending = values[it])) }
                }
                if (!Reminders.exact(ctx))
                    Tile(Icons.Rounded.Warning, tr("Reminders may be late"), tr("Allow exact alarms")) {
                        open(Intent("android.settings.REQUEST_SCHEDULE_EXACT_ALARM",
                            "package:${ctx.packageName}".toUri())) }
                Tile(Icons.Rounded.Settings, tr("Sound and vibration"), tr("In system settings")) { open(appSettings) }
            }
        }
    }
}
