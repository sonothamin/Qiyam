@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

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
    // The streak in a star, beside this month as a ring.
    val shares = listOf(Status.PRAYED to c.primary, Status.QADHA to c.tertiary,
        Status.MISSED to c.error, Status.EXCUSED to c.outline)
        .map { (status, color) -> Triple(status, color, r.count(month) { it == status }) }
    val total = shares.sumOf { it.third }.coerceAtLeast(1)
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).aspectRatio(1f).background(c.primaryContainer, Khatam), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${r.streak}", style = MaterialTheme.typography.displayMedium, color = c.onPrimaryContainer)
                Text("day streak", style = MaterialTheme.typography.labelMedium, color = c.onPrimaryContainer)
                Text("best ${r.best}", style = MaterialTheme.typography.labelSmall, color = c.onPrimaryContainer)
            }
        }
        Box(Modifier.weight(1f).aspectRatio(1f).padding(8.dp).drawBehind {
            val w = 16.dp.toPx()
            val at = Offset(w / 2, w / 2)
            val box = Size(size.width - w, size.height - w)
            drawArc(c.surfaceContainerHighest, 0f, 360f, false, at, box, style = Stroke(w))
            var start = -90f
            shares.forEach { (_, color, n) ->
                val sweep = 360f * n / total
                drawArc(color, start, sweep, false, at, box, style = Stroke(w))
                start += sweep
            }
        }, Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${shares[0].third + shares[1].third}", style = MaterialTheme.typography.headlineMedium)
                Text("this month", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        shares.forEach { (status, _, n) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusBadge(status, 32)
                Text("$n", style = MaterialTheme.typography.titleMedium)
            }
        }
    }

    // One tile per prayer per day: each was either prayed or not.
    Block {
        PRAYERS.forEachIndexed { i, p ->
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                SkyGlyph(Sky.entries[i], c.primary,
                    Modifier.padding(end = 8.dp).size(20.dp).semantics { contentDescription = p })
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
            Text("${7 - r.tracked} more days for patterns", style = MaterialTheme.typography.titleMedium)
        }
    } else {
        val recent = r.days(r.today.minusDays(29))
        (0..4).associateWith { i -> recent.count { r.at(it, i) == Status.MISSED }.toFloat() }.worst()?.let { i ->
            val n = recent.count { r.at(it, i) == Status.MISSED }
            Block("Most missed, last 30 days") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${PRAYERS[i]} · $n", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    KuficName(i, 40)
                }
            }
        }
        Stat("${recent.count { r.full(it) }}", "full days in the last 30", Modifier.fillMaxWidth())
    }

    if (r.tracked >= 28) {
        // Rates, not totals, as some weekdays occur more often than others in the span.
        val past = r.days(r.today.minusDays(90), r.today.minusDays(1)).groupBy { it.dayOfWeek }
        fun name(d: java.time.DayOfWeek) = d.getDisplayName(TextStyle.FULL, Locale.getDefault())
        val day = past.mapValues { (_, ds) -> r.count(ds) { it == Status.MISSED }.toFloat() / ds.size }.worst()
        val pair = past.flatMap { (w, ds) -> (0..4).map { i ->
            (w to i) to ds.count { r.at(it, i) == Status.MISSED }.toFloat() / ds.size } }.toMap().worst()
        if (day != null) Stat(name(day), "weakest day", Modifier.fillMaxWidth())
        if (pair != null) Stat("${name(pair.first)} ${if (pair.first == java.time.DayOfWeek.FRIDAY && pair.second == 1) "Jumu’ah" else PRAYERS[pair.second]}", "slips most often", Modifier.fillMaxWidth())
    }

    if (r.tracked >= 60) {
        // The same number of days in each month.
        val before = start.minusMonths(1)
        val span = minOf(r.today.dayOfMonth - 1, before.lengthOfMonth())
        if (span > 0) {
            fun missed(from: LocalDate) =
                r.count(r.days(from, from.plusDays(span - 1L))) { it == Status.MISSED }
            val change = missed(start) - missed(before)
            Stat(if (change == 0) "Same" else "${kotlin.math.abs(change)} ${if (change < 0) "fewer" else "more"}",
                "missed than this point last month", Modifier.fillMaxWidth())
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
