@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit

/** The log as insights read it: a past prayer left unlogged since the first entry counts as missed. */
class Record(private val log: Map<LocalDate, List<Status>>, val today: LocalDate,
             /** The date whose Isha is still running past midnight, if any. */
             private val running: LocalDate? = null) {
    val first = log.filterValues { day -> day.any { it != Status.NONE } }.keys.minOrNull()
    /** Days that have ended since tracking began. */
    val tracked = first?.let { ChronoUnit.DAYS.between(it, today).toInt() } ?: 0

    fun at(d: LocalDate, i: Int): Status {
        val s = log[d]?.get(i) ?: Status.NONE
        return if (s == Status.NONE && first != null && d >= first && d < today && !(i == 4 && d == running)) Status.MISSED else s
    }
    fun full(d: LocalDate) = (0..4).all { at(d, it).done() || at(d, it) == Status.EXCUSED }

    /** Tracked dates from [from] to [to], both included. */
    fun days(from: LocalDate, to: LocalDate = today): List<LocalDate> {
        var d = maxOf(from, first ?: return emptyList())
        val out = mutableListOf<LocalDate>()
        while (d <= to) { out += d; d = d.plusDays(1) }
        return out
    }
    fun count(days: List<LocalDate>, match: (Status) -> Boolean) = days.sumOf { d -> (0..4).count { match(at(d, it)) } }

    val streak: Int get() {
        var d = if (full(today)) today else today.minusDays(1)
        // A night still open neither counts nor breaks the streak.
        if (d == running && !full(d) && (0..3).all { at(d, it).done() || at(d, it) == Status.EXCUSED }) d = d.minusDays(1)
        var n = 0
        while (full(d)) { n++; d = d.minusDays(1) }
        return n
    }
    val best: Int get() {
        var run = 0
        return days(first ?: today).maxOfOrNull { run = if (full(it)) run + 1 else 0; run } ?: 0
    }
}

@Composable
fun InsightsScreen(cfg: Config, db: Db, version: Int, edit: (LocalDate, Int) -> Unit,
                   openLog: () -> Unit) {
    val r = rememberRecord(cfg, db, version)
    val c = MaterialTheme.colorScheme
    var all by rememberSaveable { mutableIntStateOf(0) }
    var picked by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var span by rememberSaveable { mutableIntStateOf(6) }
    val month = r.today.withDayOfMonth(1)
    val days = r.days(if (all == 1) r.first ?: r.today else month)

    // Excused prayers and those still to come are not counted against anyone.
    fun due(s: Status) = s != Status.NONE && s != Status.EXCUSED
    fun rate(ds: List<LocalDate>, match: (Status) -> Boolean): Int? {
        val total = r.count(ds, ::due)
        return if (total == 0) null else r.count(ds, match) * 100 / total
    }
    fun pct(v: Int?) = if (v == null) "–" else Lang.digits("$v%")

    // The longest run of full days, and where it began and ended.
    var run = 0
    var best = 0
    var end = r.today
    r.days(r.first ?: r.today).forEach { run = if (r.full(it)) run + 1 else 0; if (run > best) { best = run; end = it } }
    val weekday = r.days(r.first ?: r.today).groupBy { it.dayOfWeek }
        .mapNotNull { (w, ds) -> rate(ds) { it == Status.PRAYED }?.let { w to it } }.maxByOrNull { it.second }
    val date = DateTimeFormatter.ofPattern("d MMM y")

    Column(Modifier.fillMaxSize()) {
        TopAppBar(colors = clearBar(), title = { Text(tr("Insights")) }, actions = {
            if (r.first != null) SingleChoiceSegmentedButtonRow(Modifier.padding(end = 12.dp)) {
                listOf("Month", "All").forEachIndexed { i, label ->
                    SegmentedButton(all == i, { all = i; picked = null }, SegmentedButtonDefaults.itemShape(i, 2),
                        icon = {}) { Text(tr(label)) }
                }
            }
        })
        // With nothing logged there is nothing to chart: say so, rather than draw empty charts.
        if (r.first == null) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.BarChart, null, Modifier.size(64.dp), tint = c.primary)
            Text(tr("No prayers logged yet"), Modifier.padding(16.dp), style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center)
            Button(openLog) { Text(tr("Log a prayer")) }
        } else
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            JumuahNotice(r)
            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tile = Modifier.weight(1f).fillMaxHeight()
                Fact(tile, tr("{0} days", r.streak), tr("Current streak")) { Icon(Icons.Rounded.LocalFireDepartment, null) }
                val onTime = rate(days) { it == Status.PRAYED }
                Fact(tile, pct(onTime), tr("On-time rate")) {
                    CircularProgressIndicator({ (onTime ?: 0) / 100f }, Modifier.size(24.dp), strokeWidth = 3.dp)
                }
                Fact(tile, Lang.digits("${r.count(days) { it.done() }} / ${r.count(days, ::due)}"), tr("Prayers made")) {
                    Icon(Icons.Rounded.DateRange, null)
                }
            }

            Panel(tr("Prayer activity")) {
                // Deeper for more prayed; a late prayer counts half as much as one on time.
                @Composable
                fun Cell(d: LocalDate, modifier: Modifier) {
                    val logged = (0..4).map { r.at(d, it) }
                    val score = (logged.count { it == Status.PRAYED } + logged.count { it == Status.QADHA } * .5f) / 5
                    val color = if (score > 0) c.primary.copy(alpha = .2f + .8f * score)
                        else c.onSurface.copy(alpha = if (d > r.today) .04f else .12f)
                    val spoken = d.format(date) + ", " + logged.count { it.done() } + "/5"
                    Box(modifier.clip(MaterialTheme.shapes.extraSmall).background(color)
                        .then(if (d == (picked ?: r.today)) Modifier.border(2.dp, c.onSurface, MaterialTheme.shapes.extraSmall) else Modifier)
                        .clickable(enabled = d <= r.today) { picked = d }
                        .semantics { contentDescription = spoken })
                }
                fun initial(w: Int) = java.time.DayOfWeek.of(w).getDisplayName(TextStyle.NARROW, Lang.locale)
                val week = listOf(7, 1, 2, 3, 4, 5, 6)
                if (all == 0) {
                    Row { week.forEach { Text(initial(it), Modifier.weight(1f), textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant) } }
                    val cells = List(month.dayOfWeek.value % 7) { null } +
                        (1..month.lengthOfMonth()).map { month.withDayOfMonth(it) }
                    cells.chunked(7).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            repeat(7) { n ->
                                val d = row.getOrNull(n)
                                val box = Modifier.weight(1f).height(28.dp)
                                if (d == null) Spacer(box) else Cell(d, box)
                            }
                        }
                    }
                } else {
                    // A column a week, newest at the end; at least 18 so a new log still fills the card.
                    val from = minOf(weekOf(r.first ?: r.today), weekOf(r.today).minusWeeks(17))
                    val weeks = ChronoUnit.WEEKS.between(from, weekOf(r.today)).toInt() + 1
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            week.forEach { Box(Modifier.height(18.dp), Alignment.Center) {
                                Text(initial(it), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant) } }
                        }
                        LazyRow(reverseLayout = true, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(weeks) { back ->
                                val start = weekOf(r.today).minusWeeks(back.toLong())
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    repeat(7) { n ->
                                        val d = start.plusDays(n.toLong())
                                        if (d > r.today) Spacer(Modifier.size(18.dp)) else Cell(d, Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                // The tapped day. A prayer opens the logging drawer.
                picked?.let { p ->
                    Text(p.format(date), style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        repeat(5) { i ->
                            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable { edit(p, i) }.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                StatusBadge(r.at(p, i), 40, CircleShape)
                                Text(prayerName(i, p), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            Panel(tr("Prayer breakdown")) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    val overall = rate(days) { it.done() }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator({ (overall ?: 0) / 100f }, Modifier.size(112.dp), strokeWidth = 14.dp)
                            Text(pct(overall), style = MaterialTheme.typography.headlineMedium)
                        }
                        Text(tr("Overall consistency"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(5) { i ->
                            val total = days.count { due(r.at(it, i)) }
                            val done = days.count { r.at(it, i).done() }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SkyGlyph(Sky.entries[i], c.onSurfaceVariant, Modifier.size(20.dp))
                                Text(tr(PRAYERS[i]), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                Text(pct(if (total == 0) null else done * 100 / total), style = MaterialTheme.typography.titleSmall)
                            }
                        }
                    }
                }
            }

            Panel(tr("Your prayer pattern")) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(6, 12).forEach { n -> FilterChip(span == n, { span = n }, label = { Text(tr("Last {0} months", n)) }) }
                }
                val months = (span - 1 downTo 0).map { month.minusMonths(it.toLong()) }
                val values = months.map { m -> rate(r.days(m, minOf(m.plusMonths(1).minusDays(1), r.today))) { it.done() } }
                val spoken = months.indices.joinToString { "${months[it].month}: ${values[it] ?: "-"}" }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.height(120.dp), Arrangement.SpaceBetween) {
                        listOf(100, 50, 0).forEach { Text(pct(it), style = MaterialTheme.typography.labelSmall) }
                    }
                    Column(Modifier.weight(1f)) {
                        Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = spoken }) {
                            val step = size.width / span
                            val inset = 6.dp.toPx()
                            val points = values.mapIndexedNotNull { n, v -> v?.let {
                                val x = step * (n + .5f)
                                Offset(if (Lang.rtl) size.width - x else x, inset + (size.height - 2 * inset) * (1 - it / 100f))
                            } }
                            if (points.isNotEmpty()) {
                                val line = Path().apply {
                                    moveTo(points[0].x, points[0].y)
                                    points.zipWithNext { a, b ->
                                        val mid = (a.x + b.x) / 2
                                        cubicTo(mid, a.y, mid, b.y, b.x, b.y)
                                    }
                                }
                                drawPath(Path().apply {
                                    addPath(line); lineTo(points.last().x, size.height); lineTo(points[0].x, size.height); close()
                                }, c.primary.copy(alpha = .12f))
                                drawPath(line, c.primary, style = Stroke(2.dp.toPx()))
                                points.forEach { drawCircle(c.primary, 4.dp.toPx(), it) }
                            }
                        }
                        Row { months.forEach { Text(it.month.getDisplayName(
                            if (span > 6) TextStyle.NARROW else TextStyle.SHORT, Lang.locale),
                            Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall) } }
                    }
                }
            }

            Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tile = Modifier.weight(1f).fillMaxHeight()
                Fact(tile, tr("{0} days", best), tr("Longest streak"),
                    if (best == 0) "" else "${end.minusDays(best - 1L).format(date)} – ${end.format(date)}") {
                    Icon(Icons.Rounded.Star, null)
                }
                Fact(tile, weekday?.first?.getDisplayName(TextStyle.FULL, Lang.locale) ?: "–", tr("Most consistent day"),
                    weekday?.let { tr("{0}% on time", it.second) }.orEmpty()) { Icon(Icons.Rounded.DateRange, null) }
            }
        }
    }
}

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) =
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }

@Composable
private fun Fact(modifier: Modifier, value: String, label: String, note: String = "", icon: @Composable () -> Unit) =
    Card(modifier, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            icon()
            Text(value, style = MaterialTheme.typography.titleLarge)
            Text(label, style = MaterialTheme.typography.labelMedium)
            if (note.isNotEmpty()) Text(note, style = MaterialTheme.typography.labelSmall)
        }
    }
