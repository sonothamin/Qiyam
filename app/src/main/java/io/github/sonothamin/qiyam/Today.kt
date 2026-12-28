@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import kotlinx.coroutines.delay
import java.time.*
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter

private class Window(val date: LocalDate, val prayer: Int, val start: ZonedDateTime, val end: ZonedDateTime)

private fun left(from: ZonedDateTime, to: ZonedDateTime): String {
    val m = (Duration.between(from, to).seconds + 59) / 60
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

/** The running prayer with its time window, then what comes next. */
@Composable
private fun Hero(now: ZonedDateTime, current: Window?, gapStart: ZonedDateTime, next: Window,
                 status: Status?, edit: (LocalDate, Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val clock = DateTimeFormatter.ofPattern("h:mm a")
    val shown = current ?: next
    val from = current?.start ?: gapStart
    val to = current?.end ?: next.start
    val progress = (Duration.between(from, now).seconds.toFloat() /
        Duration.between(from, to).seconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.surfaceContainerHigh)
        .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (current != null) "${PRAYERS[shown.prayer].first} now" else "${PRAYERS[shown.prayer].first} next",
                    style = MaterialTheme.typography.titleLarge, color = c.primary)
                Text(left(now, to) + if (current != null) " left" else "",
                    style = MaterialTheme.typography.displayMedium)
            }
            Text(PRAYERS[shown.prayer].second, fontFamily = Amiri, color = c.primary,
                style = MaterialTheme.typography.displayMedium)
        }
        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
            val r = size.height / 2
            val x = r + (size.width - 2 * r) * progress
            drawLine(c.outlineVariant, Offset(r, r), Offset(size.width - r, r), 6.dp.toPx(), StrokeCap.Round)
            drawLine(c.primary, Offset(r, r), Offset(x, r), 6.dp.toPx(), StrokeCap.Round)
            drawPath(Path().apply { khatam(Offset(x, r), r) }, c.primary)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(from.format(clock), style = MaterialTheme.typography.labelMedium)
            Text(to.format(clock), style = MaterialTheme.typography.labelMedium)
        }
        if (current != null && status != null) {
            FilledTonalButton({ edit(current.date, current.prayer) }, Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (status == Status.NONE) "Log ${PRAYERS[current.prayer].first}" else status.label)
            }
            HorizontalDivider(color = c.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Next: ${PRAYERS[next.prayer].first}", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium)
                Text("${next.start.format(clock)} · in ${left(now, next.start)}",
                    style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun Today(name: String, city: City, hanafi: Boolean, calc: Calc, db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    var now by remember(city) { mutableStateOf(ZonedDateTime.now(ZoneId.of(city.zone))) }
    LaunchedEffect(city) { while (true) { delay(10_000); now = ZonedDateTime.now(ZoneId.of(city.zone)) } }
    val today = now.toLocalDate()
    val day = remember(today, city, hanafi, calc) { times(city, hanafi, today, calc) }
    val tomorrow = remember(today, city, hanafi, calc) { times(city, hanafi, today.plusDays(1), calc) }
    val times = day.prayers
    val log = remember(today, version) { db.day(today) }
    val clock = DateTimeFormatter.ofPattern("h:mm a")
    val c = MaterialTheme.colorScheme
    fun ZonedDateTime.text() = format(clock)
    val sunset = times[3]
    val night = if (calc.midnightToSunrise) tomorrow.sunrise else tomorrow.prayers[0]
    val midnight = sunset.plus(Duration.between(sunset, night).dividedBy(2))
    val (rise, noon, set) = calc.forbidden.map { it.toLong() }
    val ends = listOf(day.sunrise, times[2], if (calc.asrEndsEarly) sunset.minusMinutes(set) else sunset,
        times[4], if (calc.ishaEndsAtFajr) tomorrow.prayers[0] else midnight)
    // Last night's Isha can still be running after the date has changed.
    val before = remember(today, city, hanafi, calc) { times(city, hanafi, today.minusDays(1), calc) }
    val lastNight = if (calc.midnightToSunrise) day.sunrise else times[0]
    val lastIshaEnd = if (calc.ishaEndsAtFajr) times[0] else
        before.prayers[3].plus(Duration.between(before.prayers[3], lastNight).dividedBy(2))
    val windows = listOf(Window(today.minusDays(1), 4, before.prayers[4], lastIshaEnd)) +
        times.indices.map { Window(today, it, times[it], ends[it]) }
    val current = windows.lastOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
    val upcoming = windows.firstOrNull { it.start.isAfter(now) }
        ?: Window(today.plusDays(1), 0, tomorrow.prayers[0], tomorrow.sunrise)
    val gapStart = windows.lastOrNull { !it.end.isAfter(now) }?.end ?: before.prayers[4]
    val highlight = (current ?: upcoming).takeIf { it.date == today }?.prayer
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
            Hero(now, current, gapStart, upcoming, current?.let { db.day(it.date)[it.prayer] }, edit)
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
                            if (i == highlight) c.secondaryContainer else c.surfaceContainer),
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
