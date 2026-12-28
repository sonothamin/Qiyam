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
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.LocalDate

/** theme: 0 follows the device, 1 light, 2 dark. */
data class Config(val name: String?, val place: City?, val hanafi: Boolean, val theme: Int, val dynamic: Boolean,
    val calc: Calc = Calc(),
    val auto: Boolean = false, val zone: String? = null)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("qiyam", MODE_PRIVATE)
        val db = Db(applicationContext)
        setContent {
            var cfg by remember { mutableStateOf(Config(prefs.getString("name", null), prefs.place(),
                prefs.getBoolean("hanafi", true), prefs.getInt("theme", 0), prefs.getBoolean("dynamic", true),
                prefs.getString("calc", null)?.let { s -> Calc(s.split(",").map { it.toInt() }) } ?: Calc(),
                prefs.getBoolean("auto", false), prefs.getString("zone", null))) }
            fun save(n: Config) {
                cfg = n
                prefs.edit().putString("name", n.name).putPlace(n.place).putBoolean("hanafi", n.hanafi)
                    .putInt("theme", n.theme).putBoolean("dynamic", n.dynamic).putBoolean("auto", n.auto).putString("zone", n.zone).putString("calc", n.calc.v.joinToString(",")).apply()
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
            QiyamTheme(dark, cfg.dynamic) {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var version by remember { mutableIntStateOf(0) }
                var editing by remember { mutableStateOf<Pair<LocalDate, Int>?>(null) }
                val edit = { d: LocalDate, p: Int -> editing = d to p }
                BackHandler(tab != 0) { tab = 0 }
                Scaffold(contentWindowInsets = WindowInsets(0), bottomBar = {
                    if (cfg.name != null && cfg.place != null) NavigationBar {
                        listOf("Home" to Icons.Rounded.Home, "Calendar" to Icons.Rounded.DateRange,
                            "Settings" to Icons.Rounded.Settings).forEachIndexed { i, (label, icon) ->
                            NavigationBarItem(tab == i, { tab = i }, icon = { Icon(icon, null) }, label = { Text(label) })
                        }
                    }
                }) { pad ->
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        val name = cfg.name
                        val place = cfg.place
                        if (name == null || place == null) Onboarding(cfg, ::save)
                        else when (tab) {
                            0 -> Today(name, place.copy(zone = cfg.zone ?: java.time.ZoneId.systemDefault().id), cfg.hanafi, cfg.calc, db, version, edit)
                            1 -> CalendarScreen(db, version, edit)
                            else -> Settings(cfg, ::save)
                        }
                    }
                }
                editing?.let { (date, i) ->
                    fun log(s: Status) { db.set(date, i, s); version++; editing = null }
                    ModalBottomSheet(onDismissRequest = { editing = null }) {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(PRAYERS[i].second, fontFamily = Amiri, style = MaterialTheme.typography.displayMedium)
                            Text(PRAYERS[i].first, style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(24.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                Status.entries.drop(1).forEach { s ->
                                    Column(Modifier.clickable { log(s) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                        StatusBadge(s, 64); Text(s.label)
                                    }
                                }
                            }
                            TextButton({ log(Status.NONE) }) { Text("Clear") }
                        }
                    }
                }
            }
        }
    }
}
