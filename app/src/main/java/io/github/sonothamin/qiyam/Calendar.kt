@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import java.time.format.DateTimeFormatter

@Composable
fun CalendarScreen(db: Db, version: Int, edit: (LocalDate, Int) -> Unit) {
    val all = remember(version) { db.all() }
    val today = LocalDate.now()
    var month by remember { mutableStateOf(YearMonth.now()) }
    var picked by remember { mutableStateOf(today) }
    val c = MaterialTheme.colorScheme

    val record = Record(all, today)
    var view by rememberSaveable { mutableIntStateOf(0) }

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
                                        Column(Modifier.fillMaxSize().clip(CircleShape)
                                            .background(if (d == picked) c.primary else Color.Transparent)
                                            .clickable(enabled = d <= today) { picked = d },
                                            Arrangement.Center, Alignment.CenterHorizontally) {
                                            Text("${d.dayOfMonth}", color = when {
                                                d == picked -> c.onPrimary
                                                d > today -> c.outline
                                                else -> c.onSurface
                                            })
                                            // One dot for each prayer.
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                repeat(5) { i ->
                                                    val st = record.at(d, i)
                                                    Box(Modifier.size(4.dp).background(when {
                                                        st == Status.NONE -> Color.Transparent
                                                        d == picked -> c.onPrimary.copy(alpha = if (st.done()) 1f else .35f)
                                                        st.done() -> c.primary
                                                        st == Status.MISSED -> c.error
                                                        else -> c.outline
                                                    }, CircleShape))
                                                }
                                            }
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
                        StatusBadge(record.at(picked, i), 56)
                        Text(p, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            // Only what was marked missed, and only when there is something to make up.
            val owed = all.toSortedMap().flatMap { (d, list) ->
                list.indices.filter { list[it] == Status.MISSED }.map { d to it } }
            if (owed.isNotEmpty()) Block("To make up · ${owed.size}") {
                owed.take(5).forEach { (d, i) ->
                    OutlinedButton({ edit(d, i) }, Modifier.fillMaxWidth()) {
                        Text("${PRAYERS[i]} · ${d.format(DateTimeFormatter.ofPattern("d MMM"))}")
                    }
                }
            }
            }
        }
    }
}
