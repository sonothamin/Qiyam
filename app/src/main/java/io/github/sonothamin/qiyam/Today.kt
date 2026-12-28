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
import kotlinx.coroutines.delay
import java.time.*
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter

@Composable
fun Today(name: String, city: City, hanafi: Boolean, calc: Calc, db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    var now by remember(city) { mutableStateOf(ZonedDateTime.now(ZoneId.of(city.zone))) }
    LaunchedEffect(city) { while (true) { delay(10_000); now = ZonedDateTime.now(ZoneId.of(city.zone)) } }
    val today = now.toLocalDate()
    val day = remember(today, city, hanafi, calc) { times(city, hanafi, today, calc) }
    val tomorrow = remember(today, city, hanafi, calc) { times(city, hanafi, today.plusDays(1), calc) }
    val times = day.prayers
    val log = remember(today, version) { db.day(today) }
    val found = times.indexOfFirst { it.isAfter(now) }
    val next = if (found < 0) 0 else found
    val nextAt = if (found < 0) tomorrow.prayers[0] else times[found]
    val mins = (Duration.between(now, nextAt).seconds + 59) / 60
    val clock = DateTimeFormatter.ofPattern("h:mm a")
    val c = MaterialTheme.colorScheme
    val done = log.count { it.done() }
    fun ZonedDateTime.text() = format(clock)
    val sunset = times[3]
    val night = if (calc.midnightToSunrise) tomorrow.sunrise else tomorrow.prayers[0]
    val midnight = sunset.plus(Duration.between(sunset, night).dividedBy(2))
    val (rise, noon, set) = calc.forbidden.map { it.toLong() }
    val ends = listOf(day.sunrise, times[2], if (calc.asrEndsEarly) sunset.minusMinutes(set) else sunset,
        times[4], if (calc.ishaEndsAtFajr) tomorrow.prayers[0] else midnight)
    val forbidden = listOf("Sunrise" to (day.sunrise to day.sunrise.plusMinutes(rise)),
        "Noon" to (times[1].minusMinutes(noon) to times[1]),
        "Sunset" to (sunset.minusMinutes(set) to sunset))

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Column {
            Text("Salam, $name", style = MaterialTheme.typography.titleLarge)
            Text(DateTimeFormatter.ofPattern("d MMMM y").format(HijrahDate.from(today)) + " AH · " + city.name,
                style = MaterialTheme.typography.bodyMedium)
        } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.primaryContainer)
                .girih(c.onPrimaryContainer.copy(alpha = .08f)).padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(PRAYERS[next].second, fontFamily = Amiri, color = c.onPrimaryContainer,
                    style = MaterialTheme.typography.displayMedium)
                Text(if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m",
                    style = MaterialTheme.typography.displayLarge, color = c.onPrimaryContainer)
                Text("${PRAYERS[next].first} · ${nextAt.format(clock)}", color = c.onPrimaryContainer)
                Spacer(Modifier.height(16.dp))
                Box(contentAlignment = Alignment.Center) {
                    CircularWavyProgressIndicator(progress = { done / 5f }, modifier = Modifier.size(72.dp))
                    Text("$done/5", color = c.onPrimaryContainer, style = MaterialTheme.typography.titleLarge)
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.clip(MaterialTheme.shapes.extraLarge), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PRAYERS.forEachIndexed { i, p ->
                    val open = !times[i].isAfter(now)
                    ListItem(
                        leadingContent = { StatusBadge(log[i]) },
                        headlineContent = { Text(p.first, style = MaterialTheme.typography.titleLarge) },
                        supportingContent = { Text("${times[i].text()} – ${ends[i].text()}") },
                        trailingContent = { Text(p.second, fontFamily = Amiri, style = MaterialTheme.typography.headlineMedium) },
                        colors = ListItemDefaults.colors(containerColor =
                            if (i == found) c.secondaryContainer else c.surfaceContainer),
                        modifier = Modifier.clickable(enabled = open) { edit(today, i) })
                }
            }
            Spacer(Modifier.height(16.dp))
            listOf(listOf("Suhoor" to times[0].minusMinutes(calc.suhoor.toLong()),
                "Imsak" to times[0].minusMinutes(calc.imsak.toLong())),
                listOf("Sunrise" to day.sunrise, "Midnight" to midnight)).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    pair.forEach { (label, time) ->
                        Card(Modifier.weight(1f)) { Column(Modifier.padding(16.dp)) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                            Text(time.text(), style = MaterialTheme.typography.titleLarge)
                        } }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text("Forbidden times", style = MaterialTheme.typography.titleLarge)
            forbidden.forEach { (label, range) ->
                val active = !now.isBefore(range.first) && now.isBefore(range.second)
                ListItem(headlineContent = { Text(label) },
                    trailingContent = { Text("${range.first.text()} – ${range.second.text()}") },
                    colors = ListItemDefaults.colors(containerColor = if (active) c.errorContainer else c.surfaceContainer))
            }
        }
    }
}
