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
import androidx.compose.ui.graphics.luminance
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
                   jamaah: (LocalDate, Int) -> Unit, openLog: () -> Unit) {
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
        .mapNotNull { (w, ds) -> rate(ds) { it.onTime() }?.let { w to it } }.maxByOrNull { it.second }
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
                val onTime = rate(days) { it.onTime() }
                Fact(tile, pct(onTime), tr("On-time rate")) {
                    CircularProgressIndicator({ (onTime ?: 0) / 100f }, Modifier.size(24.dp), strokeWidth = 3.dp)
                }
                Fact(tile, Lang.digits("${r.count(days) { it.done() }} / ${r.count(days, ::due)}"), tr("Prayers made")) {
                    Icon(Icons.Rounded.DateRange, null)
                }
            }

            Panel(tr("Prayer activity")) {
                // GitHub's greens: a column a week, newest at the end. A circle is a day with jama’ah.
                val greens = if (c.surface.luminance() < .5f)
                    listOf(Color(0xFF0E4429), Color(0xFF006D32), Color(0xFF26A641), Color(0xFF39D353), Color(0xFF7EE787))
                    else listOf(Color(0xFF9BE9A8), Color(0xFF40C463), Color(0xFF30A14E), Color(0xFF216E39), Color(0xFF0E4429))
                val none = c.onSurface.copy(alpha = .1f)
                val square = MaterialTheme.shapes.extraSmall
                fun initial(w: Int) = java.time.DayOfWeek.of(w).getDisplayName(TextStyle.NARROW, Lang.locale)
                // At least 18 weeks, so a new log still fills the card.
                val from = minOf(weekOf(r.first ?: r.today), weekOf(r.today).minusWeeks(17))
                val weeks = ChronoUnit.WEEKS.between(from, weekOf(r.today)).toInt() + 1
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Spacer(Modifier.height(16.dp))
                        listOf(7, 1, 2, 3, 4, 5, 6).forEach { Box(Modifier.height(16.dp), Alignment.Center) {
                            Text(initial(it), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant) } }
                    }
                    LazyRow(reverseLayout = true, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        items(weeks) { back ->
                            val start = weekOf(r.today).minusWeeks(back.toLong())
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                val turn = start.plusDays(6)
                                Box(Modifier.size(16.dp)) {
                                    if (turn.dayOfMonth <= 7) Text(turn.month.getDisplayName(TextStyle.SHORT, Lang.locale),
                                        Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                                        style = MaterialTheme.typography.labelSmall, softWrap = false)
                                }
                                repeat(7) { n ->
                                    val day = start.plusDays(n.toLong())
                                    if (day > r.today) Spacer(Modifier.size(16.dp)) else {
                                        val logged = (0..4).map { r.at(day, it) }
                                        val done = logged.count { it.done() }
                                        val together = logged.count { it == Status.JAMAAH }
                                        val shape = if (together > 0) CircleShape else square
                                        // One shade for each prayer of the five.
                                        val color = if (done == 0) none else greens[done - 1]
                                        val spoken = "${day.format(date)}, $done/5, ${tr("Jama’ah")} $together"
                                        Box(Modifier.size(16.dp).clip(shape).background(color)
                                            .then(if (day == picked) Modifier.border(2.dp, c.onSurface, shape) else Modifier)
                                            .clickable { picked = day }
                                            .semantics { contentDescription = spoken })
                                    }
                                }
                            }
                        }
                    }
                }
                Text(tr("Prayers each day"), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    (listOf(none) + greens).forEachIndexed { n, color ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(16.dp).background(color, square))
                            Text(Lang.digits("$n"), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(14.dp).background(greens[2], square))
                    Text(tr("Alone"), Modifier.padding(end = 12.dp), style = MaterialTheme.typography.labelSmall)
                    Box(Modifier.size(14.dp).background(greens[2], CircleShape))
                    Text(tr("Jama’ah"), style = MaterialTheme.typography.labelSmall)
                }
                // The tapped day. A prayer opens the logging drawer.
                picked?.let { p ->
                    Text(p.format(date), style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        repeat(5) { i ->
                            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                                .combinedClickable(onLongClick = { jamaah(p, i) }) { edit(p, i) }.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                StatusBadge(r.at(p, i), 40, CircleShape)
                                Text(prayerName(i, p), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            Panel(tr("In jama’ah")) {
                val together = r.count(days) { it == Status.JAMAAH }
                val made = r.count(days) { it.done() }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(Lang.digits("$together"), style = MaterialTheme.typography.displayMedium)
                    Text(tr("{0}% of prayers made", if (made == 0) 0 else together * 100 / made),
                        Modifier.padding(bottom = 8.dp), color = c.onSurfaceVariant)
                }
                Row(Modifier.fillMaxWidth()) {
                    repeat(5) { i ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            SkyGlyph(Sky.entries[i], c.primary, Modifier.size(24.dp))
                            Text(Lang.digits("${days.count { r.at(it, i) == Status.JAMAAH }}"),
                                style = MaterialTheme.typography.titleMedium)
                            Text(tr(PRAYERS[i]), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                if (together == 0) Text(tr("Touch and hold a prayer to log it in jama’ah."),
                    style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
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

            Patterns(r)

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

/** The single highest entry above zero; nothing when there is a tie. */
private fun <K> Map<K, Float>.worst(): K? {
    val top = values.maxOrNull() ?: return null
    return if (top > 0) filterValues { it == top }.keys.singleOrNull() else null
}

@Composable
private fun Patterns(r: Record) {
    val start = r.today.withDayOfMonth(1)
    if (r.tracked < 7) Block {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            StatusBadge(Status.NONE)
            Text(tr("{0} more days for patterns", 7 - r.tracked), style = MaterialTheme.typography.titleMedium)
        }
    } else {
        val recent = r.days(r.today.minusDays(29))
        Top(r, recent, Status.MISSED, tr("Most missed, last 30 days"))
        Top(r, recent, Status.QADHA, tr("Most qadha, last 30 days"))
        Stat("${recent.count { r.full(it) }}", tr("full days in the last 30"), Modifier.fillMaxWidth())
    }

    if (r.tracked >= 28) {
        // Rates, not totals, as some weekdays occur more often than others in the span.
        val past = r.days(r.today.minusDays(90), r.today.minusDays(1)).groupBy { it.dayOfWeek }
        fun name(d: java.time.DayOfWeek) = d.getDisplayName(TextStyle.FULL, Lang.locale)
        val day = past.mapValues { (_, ds) -> r.count(ds) { it == Status.MISSED }.toFloat() / ds.size }.worst()
        val pair = past.flatMap { (w, ds) -> (0..4).map { i ->
            (w to i) to ds.count { r.at(it, i) == Status.MISSED }.toFloat() / ds.size } }.toMap().worst()
        if (day != null) Stat(name(day), tr("weakest day"), Modifier.fillMaxWidth())
        if (pair != null) Stat("${name(pair.first)} ${if (fridayJumuah && pair.first == java.time.DayOfWeek.FRIDAY && pair.second == 1) tr("Jumu’ah") else tr(PRAYERS[pair.second])}", tr("slips most often"), Modifier.fillMaxWidth())
    }

    if (r.tracked >= 60) {
        // The same number of days in each month.
        val before = start.minusMonths(1)
        val span = minOf(r.today.dayOfMonth - 1, before.lengthOfMonth())
        if (span > 0) {
            fun missed(from: LocalDate) =
                r.count(r.days(from, from.plusDays(span - 1L))) { it == Status.MISSED }
            val change = missed(start) - missed(before)
            Stat(if (change == 0) tr("Same") else tr(if (change < 0) "{0} fewer" else "{0} more", kotlin.math.abs(change)),
                tr("missed than this point last month"), Modifier.fillMaxWidth())
        }
    }
}

/** The prayer marked [status] most often; every one of them when they tie. Nothing if there are none. */
@Composable
private fun Top(r: Record, days: List<LocalDate>, status: Status, title: String) {
    val counts = (0..4).map { i -> days.count { r.at(it, i) == status } }
    val top = counts.max()
    if (top == 0) return
    val tied = (0..4).filter { counts[it] == top }
    Block(title) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val names = if (tied.size == 5) tr("All five") else tied.joinToString { tr(PRAYERS[it]) }
            Text("$names · $top", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
            tied.singleOrNull()?.let { KuficName(it, 40) }
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier) =
    Card(modifier, shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(16.dp)) {
            Text(value, style = MaterialTheme.typography.headlineMedium)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
