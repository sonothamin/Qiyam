package io.github.sonothamin.qiyam

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.*
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter

/** Sky colors while waiting for Fajr, Dhuhr, Asr, Maghrib and Isha. */
private val Skies = listOf(
    0xFF080D24 to 0xFF33407A, 0xFF1F5F96 to 0xFF7FB8D0, 0xFF175B7A to 0xFFC59A58,
    0xFF4A2F62 to 0xFFC4624F, 0xFF1A1C4E to 0xFF5B3F75)

@Composable
fun Today(name: String, prefs: SharedPreferences, db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    val city = CITIES[prefs.getInt("city", 0)]
    val hanafi = prefs.getBoolean("hanafi", true)
    var now by remember { mutableStateOf(ZonedDateTime.now(ZoneId.of(city.zone))) }
    LaunchedEffect(Unit) { while (true) { now = ZonedDateTime.now(ZoneId.of(city.zone)); delay(10_000) } }
    val today = now.toLocalDate()
    val times = remember(today) { times(city, hanafi, today) }
    val log = remember(today, version) { db.day(today) }
    val owed = remember(version) { db.missed() }
    val found = times.indexOfFirst { it.isAfter(now) }
    val next = if (found < 0) 0 else found
    val nextAt = if (found < 0) times(city, hanafi, today.plusDays(1))[0] else times[found]
    val mins = (Duration.between(now, nextAt).seconds + 59) / 60
    val clock = DateTimeFormatter.ofPattern("h:mm a")

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(16.dp))
        Text("Salam, $name", style = MaterialTheme.typography.headlineMedium)
        Text(DateTimeFormatter.ofPattern("d MMMM y").format(HijrahDate.from(today)) + " AH, " + city.name)
        Spacer(Modifier.height(16.dp))

        val sky = Skies[if (found < 0) 0 else found]
        Box(Modifier.fillMaxWidth().height(340.dp).clip(Arch)
            .background(Brush.verticalGradient(listOf(Color(sky.first), Color(sky.second))))) {
            Canvas(Modifier.matchParentSize()) {
                for (i in 0..17) drawCircle(Color.White.copy(alpha = .35f), 1.5.dp.toPx(),
                    Offset(size.width * ((i * 37 % 100) / 100f), size.height * ((i * 53 % 45) / 100f)))
                // skyline: domes along the sill
                for (i in 0..6) drawCircle(Night.copy(alpha = .55f), size.width * (if (i % 2 == 0) .11f else .07f),
                    Offset(size.width * i / 6f, size.height))
            }
            Column(Modifier.align(Alignment.Center).padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(PRAYERS[next].second, fontFamily = Amiri, fontSize = 56.sp, color = Gold)
                Text(if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m",
                    style = MaterialTheme.typography.displayMedium, color = Color.White)
                Text("until ${PRAYERS[next].first} at ${nextAt.format(clock)}", color = Color.White)
            }
        }

        Spacer(Modifier.height(20.dp))
        Text("${log.count { it.done() }} of 5 prayed today", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        PRAYERS.forEachIndexed { i, p ->
            val open = !times[i].isAfter(now)
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                .background(if (i == next && found >= 0) MaterialTheme.colorScheme.surfaceContainer else Color.Transparent)
                .clickable(enabled = open) { edit(today, i) }.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically) {
                StatusStar(log[i])
                Column(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                    Text(p.first, style = MaterialTheme.typography.titleLarge)
                    Text(times[i].format(clock) + if (open) "" else ", upcoming")
                }
                Text(p.second, fontFamily = Amiri, fontSize = 26.sp)
            }
        }
        if (owed > 0) Text("$owed qadha to make up. Find them in Journey.", Modifier.padding(12.dp))
        Spacer(Modifier.height(16.dp))
    }
}
