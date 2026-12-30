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
fun InsightsScreen(cfg: Config, db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    val r = rememberRecord(cfg, db, version)
    val c = MaterialTheme.colorScheme
    val weeks = ChronoUnit.WEEKS.between(weekOf(r.first ?: r.today), weekOf(r.today)).toInt().coerceAtLeast(0) + 1
    val pager = rememberPagerState(weeks - 1) { weeks }
    val scope = rememberCoroutineScope()
    val start = weekOf(r.today).minusWeeks((weeks - 1 - pager.currentPage).toLong())
    var picked by rememberSaveable { mutableStateOf(r.today) }

    fun week(from: LocalDate) = List(7) { from.plusDays(it.toLong()) }.filter { it <= r.today }
    // Prayers that are due an answer: excused ones and those still to come are left out.
    fun due(s: Status) = s != Status.NONE && s != Status.EXCUSED
    fun percent(days: List<LocalDate>) = r.count(days, ::due).let { if (it == 0) null else r.count(days) { s -> s.done() } * 100 / it }

    val shown = week(start)
    val day = DateTimeFormatter.ofPattern("d MMM")
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(tr("Insights")) }, colors = clearBar())
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            JumuahNotice(r)
            Card(shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                            enabled = pager.currentPage > 0) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, tr("Previous week")) }
                        Text("${start.format(day)} – ${start.plusDays(6).format(day)}", Modifier.weight(1f),
                            textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                        IconButton({ scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                            enabled = pager.currentPage < weeks - 1) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, tr("Next week")) }
                    }
                    Text(tr("{0} of {1}", r.count(shown) { it.done() }, r.count(shown, ::due)),
                        style = MaterialTheme.typography.displayMedium)
                    val now = percent(shown)
                    val before = percent(week(start.minusWeeks(1)))
                    if (now != null && before != null) Text(tr("{0}% vs last week", (if (now >= before) "+" else "") + (now - before)),
                        style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant)
                    HorizontalPager(pager) { p ->
                        val from = weekOf(r.today).minusWeeks((weeks - 1 - p).toLong())
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            repeat(7) { n ->
                                val d = from.plusDays(n.toLong())
                                val prayed = (0..4).count { r.at(d, it) == Status.PRAYED }
                                val qadha = (0..4).count { r.at(d, it) == Status.QADHA }
                                val name = d.dayOfWeek.getDisplayName(TextStyle.SHORT, Lang.locale)
                                val spoken = "$name, ${tr("On time")} $prayed, ${tr("Qadha")} $qadha"
                                Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium)
                                    .background(if (d == picked) c.surfaceContainerHighest else Color.Transparent)
                                    .clickable(enabled = d <= r.today) { picked = d }
                                    .semantics { contentDescription = spoken }.padding(4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    // Stacked from the bottom: on time, then qadha, out of five.
                                    Column(Modifier.fillMaxWidth().height(160.dp).clip(MaterialTheme.shapes.small)
                                        .background(c.surfaceContainerLow), Arrangement.Bottom) {
                                        Box(Modifier.fillMaxWidth().height(32.dp * qadha).background(c.tertiary))
                                        Box(Modifier.fillMaxWidth().height(32.dp * prayed).background(c.primary))
                                    }
                                    Text(name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        listOf("On time" to c.primary, "Qadha" to c.tertiary).forEach { (label, color) ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(10.dp).background(color, CircleShape))
                                Text(tr(label), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
            // The tapped day, when it is in the week on show. A tap on a prayer corrects it.
            if (picked in shown) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(5) { i ->
                    Column(Modifier.clip(MaterialTheme.shapes.medium).clickable { edit(picked, i) },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        StatusBadge(r.at(picked, i), 48, CircleShape)
                        Text(prayerName(i, picked), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Card(shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(5) { i ->
                        val total = shown.count { due(r.at(it, i)) }
                        val done = shown.count { r.at(it, i).done() }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(tr(PRAYERS[i]), Modifier.width(72.dp), style = MaterialTheme.typography.labelLarge)
                            LinearProgressIndicator({ if (total == 0) 0f else done / total.toFloat() },
                                Modifier.weight(1f).height(8.dp))
                            Text(Lang.digits("$done/$total"), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}
