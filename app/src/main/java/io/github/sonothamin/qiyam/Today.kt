@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.*
import java.time.chrono.HijrahDate
import java.time.format.DateTimeFormatter

private fun left(from: ZonedDateTime, to: ZonedDateTime): String {
    val m = (Duration.between(from, to).seconds + 59) / 60
    return if (m >= 60) tr("{0}h {1}m", m / 60, m % 60) else tr("{0}m", m)
}

/** What is on now: its name, the time left, and the button to log it. */
@Composable
private fun Hero(now: ZonedDateTime, forbidden: Forbidden?, current: Window?, gapStart: ZonedDateTime,
                 next: Window, status: Status?, edit: (LocalDate, Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val shown = current ?: next
    val from = forbidden?.from ?: current?.start ?: gapStart
    val to = forbidden?.to ?: current?.end ?: next.start
    val (soft, strong) = caution()
    val accent = if (forbidden != null) strong else c.primary
    val paper = if (forbidden != null) soft else c.surfaceContainer
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(paper).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // What it is, with its Arabic name facing it.
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (forbidden != null) NoEntry(20.dp)
            Text(if (forbidden != null) tr("Forbidden · {0}", tr(forbidden.label))
                else prayerName(shown.prayer, shown.date) + " " + if (current != null) tr("now") else tr("next"),
                Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, color = accent)
            KuficName(shown.prayer, 28, date = shown.date, color = accent)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            // An arch that drains as the waqt runs out.
            if (current != null || forbidden != null) {
                val remaining = (Duration.between(now, to).seconds.toFloat() /
                    Duration.between(from, to).seconds.coerceAtLeast(1)).coerceIn(0f, 1f)
                Box(Modifier.padding(end = 16.dp).size(52.dp, 72.dp).clip(Mihrab).background(c.outlineVariant),
                    Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(remaining).background(accent))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(left(now, to), style = MaterialTheme.typography.displayMedium, color = c.onSurface)
                Text("${from.clock()} – ${to.clock()}", style = MaterialTheme.typography.bodyMedium,
                    color = c.onSurfaceVariant)
            }
            if (current != null && status != null) Button({ edit(current.date, current.prayer) },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = paper)) {
                Icon(if (status == Status.NONE) Icons.Rounded.Add else Icons.Rounded.Check, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (status == Status.NONE) tr("Log") else tr(status.label))
            }
        }
    }
    if (current != null || forbidden != null) Row(Modifier.padding(top = 8.dp).fillMaxWidth()
        .clip(CircleShape).background(c.secondaryContainer).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SkyGlyph(Sky.entries[next.prayer], c.onSecondaryContainer, Modifier.size(28.dp))
        Text(prayerName(next.prayer, next.date), Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium, color = c.onSecondaryContainer)
        // The countdown is left out when the arch above already shows the same one.
        Text(if (next.start == to) next.start.clock() else "${next.start.clock()} · ${left(now, next.start)}",
            style = MaterialTheme.typography.bodyMedium, color = c.onSecondaryContainer)
    }
}

/** A forbidden time beside a prayer: the sign and the hours, tinted only while it is on. */
@Composable
private fun Band(f: Forbidden, active: Boolean) {
    val (soft, strong) = caution()
    val fg = if (active) strong else MaterialTheme.colorScheme.onSurfaceVariant
    val spoken = tr("Forbidden time, {0}, {1} to {2}", tr(f.label), f.from.clock(), f.to.clock())
    Row(Modifier.clip(CircleShape).background(if (active) soft else Color.Transparent)
        .clearAndSetSemantics { contentDescription = spoken }.padding(horizontal = 15.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NoEntry(14.dp, strong)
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
            Text(if (name.isEmpty()) tr("Salam!") else tr("Salam {0}!", firstName(name)), style = MaterialTheme.typography.titleLarge)
            Text(DateTimeFormatter.ofPattern("d MMMM y").format(HijrahDate.from(date)) + " " + tr("AH") + " · " + city.name,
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
                            horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            val on = i == highlight
                            Box(Modifier.size(44.dp, 56.dp).background(
                                if (on) c.primary else c.surfaceContainerHighest, Mihrab), Alignment.BottomCenter) {
                                SkyGlyph(Sky.entries[i], if (on) c.onPrimary else c.primary,
                                    Modifier.padding(bottom = 8.dp).size(28.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                Text(prayerName(i, date), style = MaterialTheme.typography.titleLarge)
                                KuficName(i, 14, date = date, color = c.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(today.starts[i].clock(), style = MaterialTheme.typography.titleMedium)
                                Text("– ${today.ends[i].clock()}", style = MaterialTheme.typography.bodySmall,
                                    color = c.onSurfaceVariant)
                            }
                            StatusBadge(log[i], 40, locked = !open)
                        }
                        if (i != 1) bands.forEach { Band(it, now in it) }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            // The day's other marks, set along one pointed arch in time order.
            val line = c.outlineVariant
            Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.surfaceContainer)
                .drawBehind {
                    val l = size.width / 8; val r = size.width - l; val mid = size.width / 2
                    val low = 46.dp.toPx(); val top = 12.dp.toPx()
                    drawPath(Path().apply {
                        moveTo(l, low)
                        cubicTo(l, 20.dp.toPx(), size.width * .36f, 28.dp.toPx(), mid, top)
                        cubicTo(size.width * .64f, 28.dp.toPx(), r, 20.dp.toPx(), r, low)
                    }, line, style = Stroke(2.dp.toPx()))
                }.padding(vertical = 12.dp)) {
                listOf(
                    Triple(tr("Imsak"), today.starts[0].minusMinutes(calc.imsak.toLong()), Sky.IMSAK),
                    Triple(tr("Suhoor"), today.starts[0].minusMinutes(calc.suhoor.toLong()), Sky.SUHOOR),
                    Triple(tr("Sunrise"), today.sunrise, Sky.FAJR),
                    Triple(tr("Midnight"), today.midnight, Sky.ISHA),
                ).sortedBy { it.second.toInstant() }.forEachIndexed { i, (label, time, sky) ->
                    Column(Modifier.weight(1f).padding(top = if (i == 1 || i == 2) 0.dp else 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.background(c.surfaceContainer, CircleShape).padding(4.dp)) {
                            SkyGlyph(sky, c.primary, Modifier.size(28.dp))
                        }
                        Text(time.clock(), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        Text(label, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
