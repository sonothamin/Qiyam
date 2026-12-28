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
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun Journey(db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    val all = remember(version) { db.all() }
    val today = LocalDate.now()
    var month by remember { mutableStateOf(YearMonth.now()) }
    var picked by remember { mutableStateOf(today) }

    fun full(d: LocalDate) = all[d]?.all { it.done() || it == Status.EXCUSED } == true
    var day = if (full(today)) today else today.minusDays(1)
    var streak = 0
    while (full(day)) { streak++; day = day.minusDays(1) }
    val inMonth = all.filterKeys { YearMonth.from(it) == month }.values

    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf("$streak" to "day streak", "${db.missed()}" to "qadha owed").forEach { (n, label) ->
                Column(Modifier.weight(1f).clip(Arch).background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(top = 36.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(n, style = MaterialTheme.typography.displayMedium)
                    Text(label)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton({ month = month.minusMonths(1) }) { Text("‹", style = MaterialTheme.typography.headlineMedium) }
            Text(month.format(DateTimeFormatter.ofPattern("MMMM y")), Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge)
            TextButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.now()) {
                Text("›", style = MaterialTheme.typography.headlineMedium) }
        }
        val cells = List(month.atDay(1).dayOfWeek.value % 7) { null } +
            (1..month.lengthOfMonth()).map { month.atDay(it) }
        Row { "SMTWTFS".forEach { Box(Modifier.weight(1f), Alignment.Center) { Text("$it") } } }
        cells.chunked(7).forEach { week ->
            Row {
                for (i in 0..6) {
                    val d = week.getOrNull(i)
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), Alignment.Center) {
                        if (d != null) {
                            val count = all[d]?.count { it.done() } ?: 0
                            val c = MaterialTheme.colorScheme
                            Box(Modifier.fillMaxSize().clip(if (d == picked) Star else Arch)
                                .background(if (d == picked) Gold else c.primary.copy(alpha = .08f + count * .1f))
                                .clickable(enabled = d <= today) { picked = d }, Alignment.Center) {
                                Text("${d.dayOfMonth}", color = if (d == picked) Night else c.onSurface)
                            }
                        }
                    }
                }
            }
        }
        Text(picked.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")), style = MaterialTheme.typography.titleLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            PRAYERS.forEachIndexed { i, p ->
                Column(Modifier.clickable { edit(picked, i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    StatusStar(all[picked]?.get(i) ?: Status.NONE, 52)
                    Text(p.first)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("This month by prayer", style = MaterialTheme.typography.titleLarge)
        PRAYERS.forEachIndexed { i, p ->
            val logged = inMonth.count { it[i] != Status.NONE && it[i] != Status.EXCUSED }
            val rate = if (logged == 0) 0f else inMonth.count { it[i].done() } / logged.toFloat()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.first, Modifier.width(80.dp))
                LinearWavyProgressIndicator(progress = { rate }, modifier = Modifier.weight(1f))
                Text(if (logged == 0) "–" else "${(rate * 100).toInt()}%", Modifier.padding(start = 12.dp))
            }
        }
    }
}
