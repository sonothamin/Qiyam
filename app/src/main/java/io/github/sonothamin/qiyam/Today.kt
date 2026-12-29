@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.*
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter

private fun left(from: ZonedDateTime, to: ZonedDateTime): String {
    val m = (Duration.between(from, to).seconds + 59) / 60
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

/** The day's arch, with what is on now written inside it. */
@Composable
private fun Hero(now: ZonedDateTime, day: Day, log: List<Status>, forbidden: Forbidden?, current: Window?,
                 gapStart: ZonedDateTime, next: Window, status: Status?, edit: (LocalDate, Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val shown = current ?: next
    val from = forbidden?.from ?: current?.start ?: gapStart
    val to = forbidden?.to ?: current?.end ?: next.start
    val (soft, strong) = caution()
    val accent = if (forbidden != null) strong else c.primary
    val paper = if (forbidden != null) soft else c.surfaceContainerLow
    Box(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(paper)) {
        DayArch(day, log, now, from, to, accent, c.outlineVariant, strong, {
            when (it) {
                Status.PRAYED -> c.primary
                Status.QADHA -> c.tertiary
                Status.MISSED -> c.error
                else -> c.outline
            }
        }, paper, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().heightIn(min = 180.dp).padding(start = 36.dp, end = 36.dp, top = 32.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
            // Both names share one line, to keep the card short.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (forbidden != null) NoEntry(18.dp)
                else KuficName(shown.prayer, 18, date = shown.date, color = accent)
                Text(if (forbidden != null) "Forbidden · ${forbidden.label}"
                    else prayerName(shown.prayer, shown.date) + if (current != null) " now" else " next",
                    style = MaterialTheme.typography.titleSmall, color = accent, textAlign = TextAlign.Center)
            }
            // The arch itself shows how far along the day is, so there is no second bar.
            Text(left(now, to), style = MaterialTheme.typography.displaySmall, color = c.onSurface)
            Text("${from.clock()} – ${to.clock()}", style = MaterialTheme.typography.labelMedium,
                color = c.onSurfaceVariant)
            if (current != null && status != null) {
                Spacer(Modifier.height(4.dp))
                Button({ edit(current.date, current.prayer) }, Modifier.height(32.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = paper),
                    contentPadding = PaddingValues(horizontal = 16.dp)) {
                    Icon(if (status == Status.NONE) Icons.Rounded.Add else Icons.Rounded.Check, null,
                        Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (status == Status.NONE) "Log" else status.label)
                }
            }
        }
    }
}

/** A forbidden time beside a prayer: the sign and the hours, tinted only while it is on. */
@Composable
private fun Band(f: Forbidden, active: Boolean) {
    val (soft, strong) = caution()
    val fg = if (active) strong else MaterialTheme.colorScheme.onSurfaceVariant
    val spoken = "Forbidden time, ${f.label}, ${f.from.clock()} to ${f.to.clock()}"
    Row(Modifier.clip(CircleShape).background(if (active) soft else Color.Transparent)
        .clearAndSetSemantics { contentDescription = spoken }.padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        NoEntry(12.dp, strong)
        Text("${f.from.clock()} – ${f.to.clock()}", color = fg, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun Today(name: String, city: City, hanafi: Boolean, calc: Calc, db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    var now by remember(city) { mutableStateOf(ZonedDateTime.now(ZoneId.of(city.zone))) }
    // The clock ticks only while the screen is visible, and catches up at once on return.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(city, owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) { now = ZonedDateTime.now(ZoneId.of(city.zone)); delay(10_000) }
        }
    }
    val date = now.toLocalDate()
    val (before, today, after) = remember(date, city, hanafi, calc) {
        Triple(day(city, hanafi, date.minusDays(1), calc), day(city, hanafi, date, calc),
            day(city, hanafi, date.plusDays(1), calc))
    }
    val log = remember(date, version) { db.day(date) }
    val c = MaterialTheme.colorScheme
    val moment = moment(before, today, after, now)
    val current = moment.current
    val upcoming = moment.next
    val gapStart = moment.gapStart
    val forbidden = moment.forbidden
    val highlight = (current ?: upcoming).takeIf { it.date == date }?.prayer
    val status = remember(current?.date, current?.prayer, version) { current?.let { db.day(it.date)[it.prayer] } }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Column {
            Text(if (name.isEmpty()) "Salam!" else "Salam ${firstName(name)}!", style = MaterialTheme.typography.titleLarge)
            Text(DateTimeFormatter.ofPattern("d MMMM y").format(HijrahDate.from(date)) + " AH · " + city.name,
                style = MaterialTheme.typography.bodyMedium)
        } })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Hero(now, today, log, forbidden, current, gapStart, upcoming, status, edit)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.clip(MaterialTheme.shapes.extraLarge), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PRAYERS.forEachIndexed { i, p ->
                    val open = !today.starts[i].isAfter(now)
                    val bands = today.forbidden.filter { it.prayer == i }
                    val on = i == highlight
                    // One short row a prayer; its forbidden time sits under the name.
                    Row(Modifier.fillMaxWidth()
                        .background(if (on) c.secondaryContainer else c.surfaceContainer)
                        .clickable(enabled = open) { edit(date, i) }
                        .heightIn(min = 52.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(36.dp).background(
                            if (on) c.primary else c.surfaceContainerHighest, MaterialTheme.shapes.medium), Alignment.Center) {
                            SkyGlyph(Sky.entries[i], if (on) c.onPrimary else c.primary, Modifier.size(24.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(prayerName(i, date), style = MaterialTheme.typography.titleMedium)
                                KuficName(i, 13, date = date, color = c.onSurfaceVariant)
                            }
                            bands.forEach { Band(it, now in it) }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(today.starts[i].clock(), style = MaterialTheme.typography.titleSmall)
                            Text("– ${today.ends[i].clock()}", style = MaterialTheme.typography.labelSmall,
                                color = c.onSurfaceVariant)
                        }
                        StatusBadge(log[i], 32, locked = !open)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple("Imsak", today.starts[0].minusMinutes(calc.imsak.toLong()), Sky.IMSAK),
                    Triple("Suhoor", today.starts[0].minusMinutes(calc.suhoor.toLong()), Sky.SUHOOR),
                    Triple("Sunrise", today.sunrise, Sky.FAJR),
                    Triple("Midnight", today.midnight, Sky.ISHA),
                ).forEach { (label, time, sky) ->
                    Column(Modifier.weight(1f).background(c.surfaceContainer, MaterialTheme.shapes.large)
                        .padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        SkyGlyph(sky, c.primary, Modifier.size(20.dp))
                        Text(time.clock(), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
