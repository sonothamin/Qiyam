@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.foundation.shape.CircleShape
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

@Composable
fun CalendarScreen(db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    val all = remember(version) { db.all() }
    val owed = remember(version) { db.missed() }
    val today = LocalDate.now()
    var month by remember { mutableStateOf(YearMonth.now()) }
    var picked by remember { mutableStateOf(today) }
    val c = MaterialTheme.colorScheme

    fun full(d: LocalDate) = all[d]?.all { it.done() || it == Status.EXCUSED } == true
    var day = if (full(today)) today else today.minusDays(1)
    var streak = 0
    while (full(day)) { streak++; day = day.minusDays(1) }
    val inMonth = all.filterKeys { YearMonth.from(it) == month }.values

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Calendar") })
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(Triple(streak, "Day streak", c.primaryContainer),
                    Triple(owed, "Qadha owed", c.tertiaryContainer)).forEach { (n, label, color) ->
                    Card(Modifier.weight(1f), shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = color)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("$n", style = MaterialTheme.typography.displayMedium)
                            Text(label)
                        }
                    }
                }
            }
            Card(shape = MaterialTheme.shapes.extraLarge) {
                Column(Modifier.padding(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ month = month.minusMonths(1) }) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous month") }
                        Text(month.format(DateTimeFormatter.ofPattern("MMMM y")), Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge)
                        IconButton({ month = month.plusMonths(1) }, enabled = month < YearMonth.now()) {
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
                                        val n = all[d]?.count { it.done() } ?: 0
                                        val shape = if (d == picked) MaterialShapes.Sunny.toShape() else CircleShape
                                        Box(Modifier.fillMaxSize().clip(shape)
                                            .background(if (d == picked) c.primary else c.primary.copy(alpha = n * .09f))
                                            .clickable(enabled = d <= today) { picked = d }, Alignment.Center) {
                                            Text("${d.dayOfMonth}", color = when {
                                                d == picked -> c.onPrimary
                                                d > today -> c.outline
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
                PRAYERS.forEachIndexed { i, p ->
                    Column(Modifier.clickable { edit(picked, i) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        StatusBadge(all[picked]?.get(i) ?: Status.NONE, 56)
                        Text(p.first, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            PRAYERS.forEachIndexed { i, p ->
                val logged = inMonth.count { it[i] != Status.NONE && it[i] != Status.EXCUSED }
                val rate = if (logged == 0) 0f else inMonth.count { it[i].done() } / logged.toFloat()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.second, Modifier.width(72.dp), fontFamily = Amiri, style = MaterialTheme.typography.titleLarge)
                    LinearWavyProgressIndicator(progress = { rate }, modifier = Modifier.weight(1f))
                    Text(if (logged == 0) "–" else "${(rate * 100).toInt()}%", Modifier.width(52.dp).padding(start = 12.dp))
                }
            }
        }
    }
}
