@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.*
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter

private class Window(val date: LocalDate, val prayer: Int, val start: ZonedDateTime, val end: ZonedDateTime)

private fun left(from: ZonedDateTime, to: ZonedDateTime): String {
    val m = (Duration.between(from, to).seconds + 59) / 60
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

/** The forbidden time if one is on; otherwise the running prayer, or the next. */
@Composable
private fun Hero(now: ZonedDateTime, forbidden: Forbidden?, current: Window?, gapStart: ZonedDateTime, next: Window,
                 status: Status?, edit: (LocalDate, Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val shown = current ?: next
    val from = forbidden?.from ?: current?.start ?: gapStart
    val to = forbidden?.to ?: current?.end ?: next.start
    val progress = (Duration.between(from, now).seconds.toFloat() /
        Duration.between(from, to).seconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    val (soft, strong) = caution()
    val accent = if (forbidden != null) strong else c.primary
    val fg = c.onSurface
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
        .background(if (forbidden != null) soft else c.surfaceContainerHigh)
        .padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (forbidden != null) "Forbidden time · ${forbidden.label}"
                    else if (current != null) "${PRAYERS[shown.prayer]} now" else "${PRAYERS[shown.prayer]} next",
                    style = MaterialTheme.typography.titleLarge, color = accent)
                Text(left(now, to) + if (forbidden != null || current != null) " left" else "",
                    style = MaterialTheme.typography.displayMedium, color = fg)
            }
            if (forbidden != null) NoEntry(56.dp) else KuficName(shown.prayer, 48)
        }
        Canvas(Modifier.fillMaxWidth().height(20.dp)) {
            val r = size.height / 2
            val x = r + (size.width - 2 * r) * progress
            drawLine(c.outlineVariant, Offset(r, r), Offset(size.width - r, r), 6.dp.toPx(), StrokeCap.Round)
            drawLine(accent, Offset(r, r), Offset(x, r), 6.dp.toPx(), StrokeCap.Round)
            drawCircle(accent, r, Offset(x, r))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(from.clock(), style = MaterialTheme.typography.labelMedium, color = fg)
            Text(to.clock(), style = MaterialTheme.typography.labelMedium, color = fg)
        }
        if (current != null && status != null) {
            FilledTonalButton({ edit(current.date, current.prayer) }, Modifier.fillMaxWidth().height(48.dp)) {
                Text(if (status == Status.NONE) "Log ${PRAYERS[current.prayer]}" else status.label)
            }
        }
        if (current != null || forbidden != null) {
            HorizontalDivider(color = c.outlineVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Next: ${PRAYERS[next.prayer]}", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, color = fg)
                Text("${next.start.clock()} · in ${left(now, next.start)}",
                    style = MaterialTheme.typography.bodyMedium, color = fg)
            }
        }
    }
}

/** A forbidden time noted inside the prayer card it falls beside; tinted only while it is on. */
@Composable
private fun Band(f: Forbidden, active: Boolean) {
    val (soft, strong) = caution()
    val fg = if (active) strong else MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().clip(CircleShape).background(if (active) soft else Color.Transparent)
        // The icon sits under the badge and the name under the prayer's name.
        .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        NoEntry(14.dp, strong)
        Text(f.label, Modifier.weight(1f).padding(start = 34.dp), color = fg,
            style = MaterialTheme.typography.bodySmall)
        Text("${f.from.clock()} – ${f.to.clock()}", color = fg, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
fun Today(name: String, city: City, hanafi: Boolean, calc: Calc, db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    var now by remember(city) { mutableStateOf(ZonedDateTime.now(ZoneId.of(city.zone))) }
    LaunchedEffect(city) { while (true) { delay(10_000); now = ZonedDateTime.now(ZoneId.of(city.zone)) } }
    val date = now.toLocalDate()
    val (before, today, after) = remember(date, city, hanafi, calc) {
        Triple(day(city, hanafi, date.minusDays(1), calc), day(city, hanafi, date, calc),
            day(city, hanafi, date.plusDays(1), calc))
    }
    val log = remember(date, version) { db.day(date) }
    val c = MaterialTheme.colorScheme
    // Last night's Isha can still be running after the date has changed.
    val windows = listOf(Window(before.date, 4, before.starts[4], before.ends[4])) +
        (0..4).map { Window(date, it, today.starts[it], today.ends[it]) }
    val current = windows.lastOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }
    val upcoming = windows.firstOrNull { it.start.isAfter(now) }
        ?: Window(after.date, 0, after.starts[0], after.ends[0])
    val gapStart = windows.lastOrNull { !it.end.isAfter(now) }?.end ?: before.starts[4]
    val highlight = (current ?: upcoming).takeIf { it.date == date }?.prayer
    val forbidden = today.forbidden.firstOrNull { now in it }
    val status = remember(current?.date, current?.prayer, version) { current?.let { db.day(it.date)[it.prayer] } }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Column {
            Text(if (name.isEmpty()) "Salam" else "Salam, $name", style = MaterialTheme.typography.titleLarge)
            Text(DateTimeFormatter.ofPattern("d MMMM y").format(HijrahDate.from(date)) + " AH · " + city.name,
                style = MaterialTheme.typography.bodyMedium)
        } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Hero(now, forbidden, current, gapStart, upcoming, status, edit)
            Spacer(Modifier.height(16.dp))
            Column(Modifier.clip(MaterialTheme.shapes.extraLarge), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PRAYERS.forEachIndexed { i, p ->
                    val open = !today.starts[i].isAfter(now)
                    val bands = today.forbidden.filter { it.prayer == i }
                    Column(Modifier.fillMaxWidth()
                        .background(if (i == highlight) c.secondaryContainer else c.surfaceContainer)
                        .clickable(enabled = open) { edit(date, i) }.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        // The noon band comes before Dhuhr; the others follow their prayer.
                        if (i == 1) bands.forEach { Band(it, now in it) }
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            StatusBadge(log[i])
                            Text(p, style = MaterialTheme.typography.titleLarge)
                            KuficName(i, 28, Modifier.weight(1f))
                            Column(horizontalAlignment = Alignment.End) {
                                Text(today.starts[i].clock(), style = MaterialTheme.typography.titleMedium)
                                Text("to ${today.ends[i].clock()}", style = MaterialTheme.typography.bodySmall,
                                    color = c.onSurfaceVariant)
                            }
                        }
                        if (i != 1) bands.forEach { Band(it, now in it) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            listOf(listOf("Suhoor" to today.starts[0].minusMinutes(calc.suhoor.toLong()),
                "Imsak" to today.starts[0].minusMinutes(calc.imsak.toLong())),
                listOf("Sunrise" to today.sunrise, "Midnight" to today.midnight)).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    pair.forEach { (label, time) ->
                        Card(Modifier.weight(1f)) { Column(Modifier.padding(16.dp)) {
                            Text(label, style = MaterialTheme.typography.labelMedium)
                            Text(time.clock(), style = MaterialTheme.typography.titleLarge)
                        } }
                    }
                }
            }
        }
    }
}
