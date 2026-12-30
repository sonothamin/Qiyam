@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState

import androidx.compose.animation.AnimatedVisibility
import kotlinx.coroutines.launch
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

/** Whether that prayer's time is on now. */
fun running(cfg: Config, date: LocalDate, i: Int): Boolean {
    val city = cfg.here ?: return false
    val d = day(city, cfg.hanafi, date, cfg.calc)
    val now = ZonedDateTime.now(ZoneId.of(city.zone))
    return !now.isBefore(d.starts[i]) && now.isBefore(d.ends[i])
}

/** The Sunday that starts [d]'s week. */
fun weekOf(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value % 7).toLong())

private const val WEEKS = 520

/** The record as of now, on the chosen time zone's dates. */
@Composable
fun rememberRecord(cfg: Config, db: Db, version: Int): Record {
    val all = remember(version) { db.all() }
    val city = cfg.here
    val now = ZonedDateTime.now(city?.let { ZoneId.of(it.zone) } ?: ZoneId.systemDefault())
    val today = now.toLocalDate()
    val yesterday = today.minusDays(1)
    val lastIsha = city?.let { day(it, cfg.hanafi, yesterday, cfg.calc).ends[4] }
    val open = yesterday.takeIf { lastIsha != null && now.isBefore(lastIsha) }
    return remember(all, today, open) { Record(all, today, open) }
}

@Composable
fun LogScreen(cfg: Config, db: Db, version: Int, edit: (LocalDate, Int) -> Unit,
              set: (LocalDate, Int, Status) -> Unit) {
    val record = rememberRecord(cfg, db, version)
    val today = record.today
    val city = cfg.here
    val now = ZonedDateTime.now(city?.let { ZoneId.of(it.zone) } ?: ZoneId.systemDefault())
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today)) }
    var picked by rememberSaveable { mutableStateOf(today) }
    var monthly by rememberSaveable { mutableStateOf(false) }
    val c = MaterialTheme.colorScheme

    fun page(d: LocalDate) = (WEEKS - 1 - java.time.temporal.ChronoUnit.WEEKS.between(weekOf(d), weekOf(today)).toInt())
        .coerceIn(0, WEEKS - 1)
    val pager = rememberPagerState(page(picked)) { WEEKS }
    LaunchedEffect(monthly) { if (!monthly) pager.scrollToPage(page(picked)) else month = YearMonth.from(picked) }

    // Oldest first, the order to make them up in. Includes past prayers never logged.
    val owed = remember(record) { record.days(record.first ?: today)
        .flatMap { d -> (0..4).filter { record.at(d, it) == Status.MISSED }.map { d to it } } }
    var makeUp by rememberSaveable { mutableStateOf(false) }
    if (makeUp) return MakeUp(owed, db, set) { makeUp = false }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(tr("Log")) }, colors = clearBar(), actions = {
            FilledTonalIconToggleButton(monthly, { monthly = it }) { Icon(Icons.Rounded.DateRange, tr("Month")) }
        })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (owed.isNotEmpty()) Tile(Icons.Rounded.Refresh, tr("To make up"), tr("{0} missed", owed.size)) { makeUp = true }
            if (monthly) {
            Card(shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.padding(start = 8.dp, top = 16.dp, end = 8.dp, bottom = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ month = month.minusMonths(1) }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, tr("Previous month")) }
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
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, tr("Next month")) }
                    }
                    // Faint and small, set apart from the title so they read as column heads, not dates.
                    Row(Modifier.padding(top = 20.dp, bottom = 4.dp)) {
                        listOf(7, 1, 2, 3, 4, 5, 6).forEach { Box(Modifier.weight(1f), Alignment.Center) {
                            Text(java.time.DayOfWeek.of(it).getDisplayName(java.time.format.TextStyle.NARROW, Lang.locale),
                                style = MaterialTheme.typography.labelMedium,
                                color = c.onSurfaceVariant.copy(alpha = .5f)) } }
                    }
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
                                                "${tr(PRAYERS[p])} ${if (s == Status.NONE) tr("not logged") else tr(s.label)}" } }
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
            } else Column {
                // Arrows and the dates on show say that the week below can be swiped.
                val scope = rememberCoroutineScope()
                val from = weekOf(today).minusWeeks((WEEKS - 1 - pager.currentPage).toLong())
                val short = DateTimeFormatter.ofPattern("d MMM")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                        enabled = pager.currentPage > 0) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, tr("Previous week")) }
                    Text("${from.format(short)} – ${from.plusDays(6).format(short)}", Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = MaterialTheme.typography.titleMedium)
                    IconButton({ scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                        enabled = pager.currentPage < WEEKS - 1) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, tr("Next week")) }
                }
                HorizontalPager(pager) { p ->
                val start = weekOf(today).minusWeeks((WEEKS - 1 - p).toLong())
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(7) { n ->
                        val d = start.plusDays(n.toLong())
                        Surface(selected = d == picked, onClick = { picked = d }, enabled = d <= today,
                            modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.large,
                            color = if (d == picked) c.primaryContainer else c.surfaceContainer) {
                            Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Lang.locale),
                                    style = MaterialTheme.typography.labelSmall)
                                Text(Lang.digits("${d.dayOfMonth}"), style = MaterialTheme.typography.titleMedium,
                                    color = if (d > today) c.outline else if (d == today) c.primary else c.onSurface)
                            }
                        }
                    }
                }
            }
            }
            Text(picked.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = MaterialTheme.typography.titleLarge)
            Group {
                val starts = city?.takeIf { picked == today }?.let { day(it, cfg.hanafi, today, cfg.calc).starts }
                repeat(5) { i ->
                    val open = starts == null || !starts[i].isAfter(now)
                    val status = record.at(picked, i)
                    Surface(onClick = { edit(picked, i) }, enabled = open, shape = itemShape(), color = c.surfaceContainer) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            StatusBadge(status, 40, CircleShape, locked = !open)
                            Text(prayerName(i, picked), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            if (status != Status.NONE) Text(tr(status.label), style = MaterialTheme.typography.labelLarge,
                                color = c.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** Missed prayers, oldest first. A row opens to its two answers and leaves once one is picked. */
@Composable
private fun MakeUp(owed: List<Pair<LocalDate, Int>>, db: Db, set: (LocalDate, Int, Status) -> Unit,
                   back: () -> Unit) {
    val c = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    fun answer(d: LocalDate, i: Int, s: Status) {
        // The stored entry, which may be empty, so that Undo puts back exactly what was there.
        val old = db.day(d)[i]
        set(d, i, s)
        open = null
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val done = if (s == Status.QADHA) tr("made up") else tr("excused")
            val result = snackbar.showSnackbar("${prayerName(i, d)} $done", tr("Undo"), duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) set(d, i, old)
        }
    }
    BackHandler(onBack = back)
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Page(tr("To make up"), back)
            if (owed.isEmpty()) Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
                Box(Modifier.size(128.dp).background(c.primaryContainer, Khatam), Alignment.Center) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(56.dp), tint = c.onPrimaryContainer)
                }
                Text(tr("All caught up"), Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge)
            }
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                owed.groupBy { it.first }.forEach { (date, list) ->
                    item(key = date.toString()) {
                        Text(date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM y")),
                            Modifier.animateItem().padding(start = 8.dp, top = 16.dp, bottom = 8.dp),
                            style = MaterialTheme.typography.titleMedium)
                    }
                    items(list, key = { "${it.first}-${it.second}" }) { (d, i) ->
                        val key = "$d-$i"
                        Column(Modifier.animateItem().fillMaxWidth().clip(MaterialTheme.shapes.large)
                            .background(c.surfaceContainer)) {
                            Row(Modifier.fillMaxWidth().clickable { open = if (open == key) null else key }
                                .padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                StatusBadge(Status.MISSED, 40)
                                Text(prayerName(i, d), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                                KuficName(i, 24, date = d)
                            }
                            AnimatedVisibility(open == key) {
                                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button({ answer(d, i, Status.QADHA) }, Modifier.weight(1f).height(56.dp)) {
                                        Icon(Icons.Rounded.Refresh, null)
                                        Spacer(Modifier.width(8.dp))
                                        Text(tr("Made up"))
                                    }
                                    FilledTonalButton({ answer(d, i, Status.EXCUSED) },
                                        Modifier.weight(1f).height(56.dp)) { Text(tr("Excused")) }
                                }
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}
