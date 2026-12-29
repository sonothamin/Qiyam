@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.shape.CircleShape
import java.time.LocalDate
import java.time.YearMonth
import java.time.chrono.HijrahDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@Composable
fun CalendarScreen(cfg: Config, db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    val all = remember(version) { db.all() }
    // Dates follow the chosen time zone, as Home does.
    val city = cfg.here
    val now = ZonedDateTime.now(city?.let { ZoneId.of(it.zone) } ?: ZoneId.systemDefault())
    val today = now.toLocalDate()
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    var picked by rememberSaveable { mutableStateOf(today) }
    val c = MaterialTheme.colorScheme

    val yesterday = today.minusDays(1)
    val lastIsha = city?.let { day(it, cfg.hanafi, yesterday, cfg.calc).ends[4] }
    val running = yesterday.takeIf { lastIsha != null && now.isBefore(lastIsha) }
    val record = remember(all, today, running) { Record(all, today, running) }
    var view by rememberSaveable { mutableIntStateOf(0) }

    // Oldest first, the order to make them up in. Includes past prayers never logged.
    val owed = remember(record) { record.days(record.first ?: today)
        .flatMap { d -> (0..4).filter { record.at(d, it) == Status.MISSED }.map { d to it } } }
    var makeUp by rememberSaveable { mutableStateOf(false) }
    if (makeUp) return MakeUp(owed, edit) { makeUp = false }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Calendar") })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Segments(listOf("Month", "Insights"), view) { view = it }
            if (view == 1) Insights(record) else {
            Card(shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ month = month.minusMonths(1) }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous month") }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(month.format(DateTimeFormatter.ofPattern("MMMM y")),
                                style = MaterialTheme.typography.titleLarge)
                            // The Hijri months this grid runs across.
                            Text(listOf(month.atDay(1), month.atEndOfMonth()).map {
                                DateTimeFormatter.ofPattern("MMMM y").format(HijrahDate.from(it))
                            }.distinct().joinToString(" – "), style = MaterialTheme.typography.bodySmall,
                                color = c.onSurfaceVariant)
                        }
                        IconButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.from(today)) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next month") }
                    }
                    Row { "SMTWTFS".forEach { Box(Modifier.weight(1f), Alignment.Center) { Text("$it") } } }
                    val cells = List(month.atDay(1).dayOfWeek.value % 7) { null } +
                        (1..month.lengthOfMonth()).map { month.atDay(it) }
                    cells.chunked(7).forEach { week ->
                        Row {
                            for (i in 0..6) {
                                val d = week.getOrNull(i)
                                Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp)) {
                                    if (d != null) {
                                        // A ring in five parts, one for each prayer, clockwise from Fajr.
                                        Box(Modifier.fillMaxSize().clip(CircleShape)
                                            .background(if (d == picked) c.primaryContainer else Color.Transparent)
                                            .clickable(enabled = d <= today) { picked = d }
                                            // The ring is colour only, so say it too.
                                            .semantics { contentDescription = (0..4).joinToString(
                                                prefix = "${d.dayOfMonth}: ") { p -> val s = record.at(d, p)
                                                "${PRAYERS[p]} ${if (s == Status.NONE) "not logged" else s.label}" } }
                                            .drawBehind {
                                                val w = 3.dp.toPx()
                                                repeat(5) { i ->
                                                    val st = record.at(d, i)
                                                    if (st != Status.NONE) drawArc(when {
                                                        st == Status.QADHA -> c.tertiary
                                                        st == Status.PRAYED -> c.primary
                                                        st == Status.MISSED -> c.error
                                                        else -> c.outline
                                                    }, -90f + i * 72f + 6f, 60f, false, Offset(w / 2, w / 2),
                                                        Size(size.width - w, size.height - w),
                                                        style = Stroke(w, cap = StrokeCap.Round))
                                                }
                                            }, Alignment.Center) {
                                            Text("${d.dayOfMonth}",
                                                fontWeight = if (d == today) FontWeight.Bold else null,
                                                color = when {
                                                    d == picked -> c.onPrimaryContainer
                                                    d > today -> c.outline
                                                    d == today -> c.primary
                                                    else -> c.onSurface
                                                })
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Text(picked.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                val starts = city?.takeIf { picked == today }?.let { day(it, cfg.hanafi, today, cfg.calc).starts }
                PRAYERS.forEachIndexed { i, p ->
                    val open = starts == null || !starts[i].isAfter(now)
                    Column(Modifier.clip(MaterialTheme.shapes.large).clickable(enabled = open) { edit(picked, i) },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        StatusBadge(record.at(picked, i), 56, locked = !open)
                        Text(prayerName(i, picked), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (owed.isNotEmpty()) Tile(Icons.Rounded.Refresh, "To make up", "${owed.size} missed") { makeUp = true }
            }
        }
    }
}

@Composable
private fun MakeUp(owed: List<Pair<LocalDate, Int>>, edit: (LocalDate, Int) -> Unit, back: () -> Unit) {
    val c = MaterialTheme.colorScheme
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize()) {
        Page("To make up", back)
        if (owed.isEmpty()) Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
            Box(Modifier.size(128.dp).background(c.primaryContainer, Khatam), Alignment.Center) {
                Icon(Icons.Rounded.Check, null, Modifier.size(56.dp), tint = c.onPrimaryContainer)
            }
            Text("All caught up", Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            owed.groupBy { it.first }.forEach { (date, list) ->
                item(key = date.toString()) {
                    Text(date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM y")),
                        Modifier.padding(start = 8.dp, top = 16.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.titleMedium)
                }
                items(list, key = { "${it.first}-${it.second}" }) { (d, i) ->
                    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(c.surfaceContainer)
                        .clickable { edit(d, i) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        StatusBadge(Status.MISSED, 40)
                        Text(prayerName(i, d), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                        KuficName(i, 24, date = d)
                    }
                }
            }
        }
    }
}
