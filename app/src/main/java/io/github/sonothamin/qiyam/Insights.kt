@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package io.github.sonothamin.qiyam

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

/** The single highest entry above zero; nothing when there is a tie. */
private fun <K> Map<K, Float>.worst(): K? {
    val top = values.maxOrNull() ?: return null
    return if (top > 0) filterValues { it == top }.keys.singleOrNull() else null
}

@Composable
fun Insights(r: Record) {
    val c = MaterialTheme.colorScheme
    val start = r.today.withDayOfMonth(1)
    val month = r.days(start)
    Stat("${r.streak}", tr("day streak · best {0}", r.best), Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Stat("${r.count(month) { it.done() }}", tr("prayed this month"), Modifier.weight(1f))
        Stat("${r.count(month) { it == Status.MISSED }}", tr("missed this month"), Modifier.weight(1f))
    }

    // One tile per prayer per day: each was either prayed or not.
    Block {
        PRAYERS.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(tr(p), Modifier.width(60.dp), style = MaterialTheme.typography.labelMedium)
                (1..r.today.lengthOfMonth()).forEach { n ->
                    val color = when (r.at(start.withDayOfMonth(n), i)) {
                        Status.PRAYED -> c.primary
                        Status.QADHA -> c.tertiary
                        Status.MISSED -> c.error
                        Status.EXCUSED -> c.outline
                        Status.NONE -> c.surfaceContainerHighest
                    }
                    Box(Modifier.weight(1f).height(16.dp).clip(MaterialTheme.shapes.extraSmall).background(color))
                }
            }
        }
    }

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
