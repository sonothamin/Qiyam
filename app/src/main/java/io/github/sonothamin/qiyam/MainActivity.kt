@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import android.graphics.Color
import android.os.Bundle
import android.view.HapticFeedbackConstants
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    // Bumped on return, as the log may have changed from a notification.
    private var resumes by mutableIntStateOf(0)

    // Set by the Friday notification.
    private var openInsights by mutableStateOf(false)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("insights", false)) openInsights = true
    }

    override fun onResume() {
        super.onResume()
        resumes++
        Reminders.schedule(this)
        Widgets.refresh(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Reminders.register(this)
        if (savedInstanceState == null) openInsights = intent.getBooleanExtra("insights", false)
        val prefs = prefs()
        val db = Db.get(this)
        Lang.load(this)
        setContent {
            var cfg by remember { mutableStateOf(prefs.config()) }
            fun save(n: Config) {
                val timing = n.copy(name = null, theme = 0, dynamic = false, accent = 0, calm = false) !=
                    cfg.copy(name = null, theme = 0, dynamic = false, accent = 0, calm = false)
                cfg = n
                prefs.save(n)
                if (timing) Reminders.reset(this@MainActivity)
                Widgets.refresh(this@MainActivity)
            }
            val scope = rememberCoroutineScope()
            LaunchedEffect(Unit) {
                if (cfg.auto && checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    android.content.pm.PackageManager.PERMISSION_GRANTED)
                    deviceLocation(this@MainActivity, scope) { if (it != null) save(cfg.copy(place = it)) }
            }
            val dark = if (cfg.theme == 0) isSystemInDarkTheme() else cfg.theme == 2
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            val direction = if (Lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            QiyamTheme(dark, cfg.dynamic, cfg.accent) { CompositionLocalProvider(LocalLayoutDirection provides direction) {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var version by remember { mutableIntStateOf(0) }
                var editing by remember { mutableStateOf<Pair<LocalDate, Int>?>(null) }
                val edit = { d: LocalDate, p: Int -> editing = d to p }
                var taught by remember { mutableStateOf(prefs.getBoolean("taught_spotlight", false)) }
                // Every log from the screens comes through here.
                val put: (LocalDate, Int, Status) -> Unit = { d, p, s ->
                    // Only a change is celebrated, not logging the same thing again.
                    if (db.day(d)[p] != s) Celebrate.logged(this@MainActivity, s, d, p)
                    db.set(d, p, s); version++
                    if (s != Status.NONE) {
                        if (jumuah(p, d)) getSystemService(android.app.NotificationManager::class.java)
                            .cancel(JUMUAH_ID)
                        // The reminder for the running prayer has been answered.
                        if (running(cfg, d, p)) getSystemService(android.app.NotificationManager::class.java).cancel(p)
                    }
                }
                val jamaah = { d: LocalDate, p: Int -> put(d, p, Status.JAMAAH) }
                Box(Modifier.fillMaxSize().trackPress()) {
                    BackHandler(tab != 0) { tab = 0 }
                    LaunchedEffect(openInsights) { if (openInsights) { tab = 2; openInsights = false } }
                    Scaffold(contentWindowInsets = WindowInsets(0), bottomBar = {
                        if (cfg.name != null && cfg.place != null && tab < 4) NavigationBar {
                            listOf("Home" to Icons.Rounded.Home, "Log" to Icons.Rounded.DateRange,
                                "Insights" to Icons.Rounded.BarChart,
                                "Qibla" to ImageVector.vectorResource(R.drawable.ic_qibla)).forEachIndexed { i, (label, icon) ->
                                NavigationBarItem(tab == i, { tab = i }, icon = { Icon(icon, null) }, label = { Text(tr(label)) })
                            }
                        }
                    }) { pad ->
                        val name = cfg.name
                        val place = cfg.place
                        // Onboarding has its own arch, so the lattice starts after it.
                        val ground = if (name == null || place == null) Modifier else Modifier.lattice()
                        Box(Modifier.fillMaxSize().padding(pad).then(ground)) {
                            if (name == null || place == null) Onboarding(cfg, db) { version++; save(it) }
                            else when (tab) {
                                0 -> Today(name, cfg.here ?: place, cfg.hanafi, cfg.calc, db, version + resumes, edit, jamaah) { tab = 4 }
                                1 -> LogScreen(cfg, db, version + resumes, edit, put, jamaah)
                                2 -> InsightsScreen(cfg, db, version + resumes, edit, jamaah) { tab = 1 }
                                3 -> Qibla(cfg.here ?: place)
                                else -> Settings(cfg, ::save, db, { tab = 0 }) { version++ }
                            }
                        }
                    }
                    CelebrationOverlay()
                }
                editing?.let { (date, i) ->
                    val view = LocalView.current
                    val logged = db.day(date)[i]
                    // While the waqt is running there is nothing yet to miss or make up.
                    val running = running(cfg, date, i)
                    fun log(s: Status) {
                        // Prayed and Qadha have their own feel, from Celebrate.
                        if (s != Status.PRAYED && s != Status.QADHA)
                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        put(date, i, s); editing = null
                    }
                    val choices = if (running) listOf(Status.PRAYED, Status.EXCUSED) else Status.entries.drop(1) - Status.JAMAAH
                    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
                    // Where Prayed sits on screen, for the one-time lesson to cut around.
                    var spot by remember { mutableStateOf<Rect?>(null) }
                    fun learned() { prefs.edit().putBoolean("taught_spotlight", true).apply(); taught = true }
                    ModalBottomSheet(onDismissRequest = { editing = null }, sheetState = sheet) {
                        Column(Modifier.fillMaxWidth().trackPress().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            KuficName(i, 48, date = date)
                            Text(prayerName(i, date), style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.height(24.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                choices.forEach { s ->
                                    // Holding Prayed logs it in jama’ah, and the same button then says so.
                                    val holds = s == Status.PRAYED
                                    val shown = if (holds && logged == Status.JAMAAH) Status.JAMAAH else s
                                    Column(Modifier
                                        .onGloballyPositioned {
                                            if (holds && !taught) spot = Rect(it.positionOnScreen(), it.size.toSize())
                                        }
                                        .clip(MaterialTheme.shapes.large)
                                        .background(if (shown == logged) MaterialTheme.colorScheme.secondaryContainer
                                            else androidx.compose.ui.graphics.Color.Transparent)
                                        .combinedClickable(role = Role.RadioButton,
                                            onLongClickLabel = if (holds) tr("Jama’ah") else null,
                                            onLongClick = if (holds) ({
                                                put(date, i, Status.JAMAAH); editing = null
                                            }) else null) { log(s) }
                                        .semantics { selected = shown == logged }.padding(4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally) {
                                        StatusBadge(shown, 64, CircleShape); Text(tr(shown.label))
                                    }
                                }
                            }
                            TextButton({ log(Status.NONE) }) { Text(tr("Clear")) }
                        }
                        val target = spot
                        if (!taught && target != null && sheet.currentValue != SheetValue.Hidden)
                            Spotlight(target, hold = {
                                learned()
                                Celebrate.press = target.center
                                put(date, i, Status.JAMAAH); editing = null
                            }, tap = { learned(); Celebrate.press = target.center; log(Status.PRAYED) }, skip = ::learned)
                    }
                }
            } }
        }
    }
}
