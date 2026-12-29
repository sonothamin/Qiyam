package io.github.sonothamin.qiyam

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * How many Fridays in a row, up to now, Jumu'ah was missed or made up later as qadha.
 * A Friday still unlogged today is not counted yet; one marked excused ends the run.
 */
fun jumuahMissed(r: Record): Int {
    if (!fridayJumuah) return 0
    var friday: LocalDate = r.today.with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY))
    if (friday == r.today && r.at(friday, 1) == Status.NONE) friday = friday.minusWeeks(1)
    return generateSequence(friday) { it.minusWeeks(1) }
        .takeWhile { r.at(it, 1) == Status.MISSED || r.at(it, 1) == Status.QADHA }.count()
}

/** Shown from the second Friday in a row, while there is still time before a third. */
@Composable
fun JumuahWarning(missed: Int) {
    val c = MaterialTheme.colorScheme
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = c.errorContainer, contentColor = c.onErrorContainer)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("You missed $missed consecutive Jumu’ah", style = MaterialTheme.typography.titleMedium)
            Text("مَنْ تَرَكَ ثَلاَثَ جُمَعٍ تَهَاوُنًا بِهَا طَبَعَ اللَّهُ عَلَى قَلْبِهِ", Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.titleLarge.copy(textDirection = TextDirection.Rtl),
                textAlign = TextAlign.Right)
            Text("“Whoever missed three jumu’ahs out of negligence, Allah will place a seal over his heart.”",
                style = MaterialTheme.typography.bodyMedium)
            Text("Sunan an-Nasa’i 1369 · Hasan (Darussalam)", style = MaterialTheme.typography.labelSmall)
        }
    }
}
