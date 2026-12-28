@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.sonothamin.qiyam

import android.content.SharedPreferences
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.*
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter
import kotlin.math.*

val Arch = RoundedCornerShape(topStartPercent = 50, topEndPercent = 50,
    bottomStartPercent = 10, bottomEndPercent = 10)

val Star = GenericShape { size, _ ->
    for (i in 0 until 16) {
        val r = size.minDimension / 2 * if (i % 2 == 0) 1f else 0.76f
        val a = i * PI / 8
        val x = size.width / 2 + r * cos(a).toFloat()
        val y = size.height / 2 + r * sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("qiyam", MODE_PRIVATE)
        val db = Db(applicationContext)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme(
                primary = Color(0xFF7FD6B6), secondaryContainer = Color(0xFF5A4715),
                background = Color(0xFF0D1613), surface = Color(0xFF0D1613))
            else lightColorScheme(
                primary = Color(0xFF00695A), secondaryContainer = Color(0xFFF4DFA6),
                background = Color(0xFFFBF6EA), surface = Color(0xFFFBF6EA))
            MaterialExpressiveTheme(colorScheme = colors, motionScheme = MotionScheme.expressive()) {
                Surface(Modifier.fillMaxSize()) {
                    var name by remember { mutableStateOf(prefs.getString("name", null)) }
                    Column(
                        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        val n = name
                        if (n == null) Onboarding(prefs) { name = it } else Home(n, prefs, db)
                    }
                }
            }
        }
    }
}

@Composable
fun Onboarding(prefs: SharedPreferences, done: (String) -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf("") }
    var city by remember { mutableIntStateOf(0) }
    var hanafi by remember { mutableStateOf(true) }
    Box(Modifier.size(140.dp).background(MaterialTheme.colorScheme.secondaryContainer, Star),
        Alignment.Center) { Text("☪", style = MaterialTheme.typography.displayMedium) }
    Text(listOf("أهلاً\nAhlan", "Your name?", "Your city?", "Asr time?")[step],
        style = MaterialTheme.typography.displaySmallEmphasized)
    when (step) {
        1 -> OutlinedTextField(name, { name = it }, singleLine = true)
        2 -> CITIES.forEachIndexed { i, c ->
            FilterChip(city == i, { city = i }, { Text(c.name) })
        }
        3 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(hanafi, { hanafi = true }, { Text("Hanafi") })
            FilterChip(!hanafi, { hanafi = false }, { Text("Shafi‘i / others") })
        }
    }
    Button(
        onClick = {
            if (step < 3) step++ else {
                prefs.edit().putString("name", name.trim()).putInt("city", city)
                    .putBoolean("hanafi", hanafi).apply()
                done(name.trim())
            }
        },
        enabled = step != 1 || name.isNotBlank(),
    ) { Text("→", style = MaterialTheme.typography.headlineMedium) }
}

@Composable
fun Home(name: String, prefs: SharedPreferences, db: Db) {
    val city = CITIES[prefs.getInt("city", 0)]
    val hanafi = prefs.getBoolean("hanafi", true)
    var now by remember { mutableStateOf(ZonedDateTime.now(ZoneId.of(city.zone))) }
    LaunchedEffect(Unit) {
        while (true) { delay(15_000); now = ZonedDateTime.now(ZoneId.of(city.zone)) }
    }
    val today = now.toLocalDate()
    var version by remember { mutableIntStateOf(0) }
    val log = remember(today, version) { db.day(today) }
    val missed = remember(version) { db.missed() }
    val times = remember(today) { times(city, hanafi, today) }
    val next = times.indexOfFirst { it.isAfter(now) }
    val nextTime = if (next >= 0) times[next] else times(city, hanafi, today.plusDays(1))[0]
    val left = Duration.between(now, nextTime)
    val clock = DateTimeFormatter.ofPattern("h:mm a")

    Text("السلام عليكم", style = MaterialTheme.typography.headlineMedium)
    Text("Salam, $name", style = MaterialTheme.typography.displaySmallEmphasized)
    Text(DateTimeFormatter.ofPattern("d MMMM y").format(HijrahDate.from(today)) + " AH")

    Card(Modifier.fillMaxWidth(), shape = Arch,
        colors = CardDefaults.cardColors(MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            val p = PRAYERS[if (next >= 0) next else 0]
            Text(p.second, style = MaterialTheme.typography.displayMedium)
            Text("${p.first} · ${nextTime.format(clock)}")
            Text("${left.toHours()}h ${left.toMinutes() % 60}m",
                style = MaterialTheme.typography.headlineLargeEmphasized)
        }
    }

    LinearWavyProgressIndicator(
        progress = { log.count { it == Status.PRAYED || it == Status.QADHA } / 5f },
        modifier = Modifier.fillMaxWidth())

    PRAYERS.forEachIndexed { i, p ->
        val s = log[i]
        val done = s == Status.PRAYED || s == Status.QADHA
        ElevatedCard(
            onClick = { db.set(today, i, Status.entries[(s.ordinal + 1) % Status.entries.size]); version++ },
            enabled = !times[i].isAfter(now),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).background(
                    if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
                    if (done) Star else Arch), Alignment.Center) {
                    Text(s.mark, color = if (done) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSecondaryContainer)
                }
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text("${p.first}  ${p.second}", style = MaterialTheme.typography.titleLarge)
                    Text(times[i].format(clock))
                }
                Text(s.label)
            }
        }
    }
    Text("Qadha owed: $missed", style = MaterialTheme.typography.titleMedium)
}
