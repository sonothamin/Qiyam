@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
                // Prayers down the side, dates across, newest at the end. A star is jama’ah.
                val dark = c.surface.luminance() < .5f
                val prayed = if (dark) Color(0xFF7FA98D) else Color(0xFF4F7D61)
                val qadha = if (dark) Color(0xFFC2A878) else Color(0xFF9C7F4A)
                val missed = if (dark) Color(0xFFA97874) else Color(0xFFB5706A)
                val none = c.onSurface.copy(alpha = .08f)
                val square = MaterialTheme.shapes.extraSmall
                val together = Star
                fun fill(st: Status) = when (st) {
                    Status.PRAYED, Status.JAMAAH -> prayed
                    Status.QADHA -> qadha
                    Status.MISSED -> missed
                    Status.EXCUSED -> c.outline
                    Status.NONE -> none
                }
                // At least two weeks, so the first days of a month still fill the card.
                val count = ChronoUnit.DAYS.between(if (all == 1) r.first ?: r.today else month, r.today).toInt()
                    .coerceAtLeast(13) + 1
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Spacer(Modifier.height(32.dp))
                        PRAYERS.forEach { Box(Modifier.height(20.dp), Alignment.CenterStart) {
                            Text(tr(it), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant) } }
                    }
                    LazyRow(Modifier.weight(1f), reverseLayout = true,
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End)) {
                        items(count) { back ->
                            val day = r.today.minusDays(back.toLong())
                            val spoken = day.format(date) + ": " + (0..4).joinToString { i ->
                                "${tr(PRAYERS[i])} ${tr(r.at(day, i).label)}" }
                            Column(Modifier.clip(square)
                                .background(if (day == picked) c.onSurface.copy(alpha = .14f) else Color.Transparent)
                                .clickable { picked = day }.semantics { contentDescription = spoken },
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Column(Modifier.size(20.dp, 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    // The month is named over its first day, and over the oldest one shown.
                                    Text(if (day.dayOfMonth == 1 || back == count - 1)
                                            day.month.getDisplayName(TextStyle.SHORT, Lang.locale) else "",
                                        Modifier.height(16.dp).wrapContentWidth(unbounded = true),
                                        style = MaterialTheme.typography.labelSmall, softWrap = false)
                                    Text(Lang.digits("${day.dayOfMonth}"), style = MaterialTheme.typography.labelSmall,
                                        color = c.onSurfaceVariant)
                                }
                                repeat(5) { i ->
                                    val st = r.at(day, i)
                                    Box(Modifier.size(20.dp).background(fill(st),
                                        if (st == Status.JAMAAH) together else square))
                                }
                            }
                        }
                    }
                }
                FlowRow(Modifier.padding(top = 12.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(Status.PRAYED, Status.JAMAAH, Status.QADHA, Status.MISSED, Status.EXCUSED).forEach { st ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(12.dp).background(fill(st), if (st == Status.JAMAAH) together else square))
                            Text(tr(st.label), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                // The tapped day. A prayer opens the logging drawer.
                picked?.let { p ->
                    Text(p.format(date), style = MaterialTheme.typography.labelLarge)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        repeat(5) { i ->
                            Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                                .combinedClickable(onLongClick = { jamaah(p, i) }) { edit(p, i) }.padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                StatusBadge(r.at(p, i), 40, if (r.at(p, i) == Status.JAMAAH) together else CircleShape)
                                Text(prayerName(i, p), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }

            val together = r.count(days) { it == Status.JAMAAH }
            if (together > 0) Panel(tr("In jama’ah")) {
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

/** A plump five-point star, still readable at the size of a heatmap cell. */
private val Star = androidx.compose.foundation.shape.GenericShape { size, _ ->
    val outer = size.minDimension * .525f
    repeat(10) { i ->
        val r = if (i % 2 == 0) outer else outer * .52f
        val a = i * Math.PI / 5 - Math.PI / 2
        // Set a little low, as a five-point star reaches further up than down.
        val x = size.width / 2 + r * kotlin.math.cos(a).toFloat()
        val y = size.height * .55f + r * kotlin.math.sin(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

@Composable
private fun Panel(title: String, content: @Composable ColumnScope.() -> Unit) =
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, colors = quietCard()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }

@Composable
private fun Fact(modifier: Modifier, value: String, label: String, note: String = "", icon: @Composable () -> Unit) =
    Card(modifier, shape = MaterialTheme.shapes.large, colors = quietCard()) {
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
        Bento(r, recent)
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

/** Full days in a tall tile, with the weekday patterns stacked beside it once there are enough weeks. */
@Composable
private fun Bento(r: Record, recent: List<LocalDate>) {
    // Rates, not totals, as some weekdays occur more often than others in the span.
    val past = if (r.tracked < 28) emptyMap() else
        r.days(r.today.minusDays(90), r.today.minusDays(1)).groupBy { it.dayOfWeek }
    fun name(d: java.time.DayOfWeek) = d.getDisplayName(TextStyle.FULL, Lang.locale)
    val day = past.mapValues { (_, ds) -> r.count(ds) { it == Status.MISSED }.toFloat() / ds.size }.worst()
    val pair = past.flatMap { (w, ds) -> (0..4).map { i ->
        (w to i) to ds.count { r.at(it, i) == Status.MISSED }.toFloat() / ds.size } }.toMap().worst()
    val small = MaterialTheme.typography.titleLarge
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat("${recent.count { r.full(it) }}", tr("full days in the last 30"), Modifier.weight(1f).fillMaxHeight(),
            MaterialTheme.typography.displayMedium)
        if (day != null || pair != null) Column(Modifier.weight(1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val tile = Modifier.fillMaxWidth().weight(1f)
            if (day != null) Stat(name(day), tr("weakest day"), tile, small)
            if (pair != null) {
                val (w, i) = pair
                val jumuah = fridayJumuah && w == java.time.DayOfWeek.FRIDAY && i == 1
                Stat("${name(w)}\n${tr(if (jumuah) "Jumu’ah" else PRAYERS[i])}", tr("slips most often"), tile, small)
            }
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
private fun Stat(value: String, label: String, modifier: Modifier,
                 style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.headlineMedium) =
    Card(modifier, shape = MaterialTheme.shapes.large, colors = quietCard()) {
        Column(Modifier.fillMaxHeight().padding(16.dp), verticalArrangement = Arrangement.Center) {
            Text(value, style = style)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }

/** A card a step above the background, not the bright default. */
@Composable
fun quietCard() = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
