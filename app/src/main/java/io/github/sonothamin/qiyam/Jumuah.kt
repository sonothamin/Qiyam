package io.github.sonothamin.qiyam

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/** The latest Friday that counts: today only once it has been logged. */
private fun lastFriday(r: Record): LocalDate {
    val friday = r.today.with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY))
    return if (friday == r.today && r.at(friday, 1) == Status.NONE) friday.minusWeeks(1) else friday
}

/**
 * How many Fridays in a row, up to now, Jumu'ah was missed or made up later as qadha.
 * A Friday still unlogged today is not counted yet; one marked excused ends the run.
 */
fun jumuahMissed(r: Record): Int {
    if (!fridayJumuah) return 0
    return generateSequence(lastFriday(r)) { it.minusWeeks(1) }
        .takeWhile { r.at(it, 1) == Status.MISSED || r.at(it, 1) == Status.QADHA }.count()
}

/** Fridays in a row just before [friday] on which Jumu'ah was missed or made up later. */
fun jumuahRunBefore(r: Record, friday: LocalDate): Int =
    generateSequence(friday.minusWeeks(1)) { it.minusWeeks(1) }
        .takeWhile { r.at(it, 1) == Status.MISSED || r.at(it, 1) == Status.QADHA }.count()

/** The warning, shown in Insights from the second Friday until closed for that week. */
@Composable
fun JumuahNotice(r: Record) {
    val prefs = LocalContext.current.prefs()
    val week = r.today.with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY)).toString()
    var dismissed by remember { mutableStateOf(prefs.getString("jumuahDismissed", null)) }
    val missed = jumuahMissed(r)
    if (missed < 2 || dismissed == week) return
    // Amber only marks the icon; the card itself is the same as its neighbours.
    val (soft, strong) = caution()
    val c = MaterialTheme.colorScheme
    // The last three of the run, oldest first; with two, the third place is the coming Friday.
    val first = lastFriday(r).minusWeeks(minOf(missed, 3) - 1L)
    val day = DateTimeFormatter.ofPattern("d MMM")
    Card(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, colors = quietCard()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Mark(Icons.Rounded.Mosque, 48.dp, soft, strong)
                Text(tr("{0} Jumu’ahs missed in a row", missed), Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge)
                IconButton({
                    prefs.edit { putString("jumuahDismissed", week) }
                    dismissed = week
                }) { Icon(Icons.Rounded.Close, tr("Dismiss")) }
            }
            Row(Modifier.fillMaxWidth()) {
                repeat(3) { i ->
                    val friday = first.plusWeeks(i.toLong())
                    val coming = i >= missed
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        StatusBadge(if (coming) Status.NONE else r.at(friday, 1), 40, locked = coming)
                        Text(Lang.digits(friday.format(day)), style = MaterialTheme.typography.labelSmall,
                            color = c.onSurfaceVariant)
                    }
                }
            }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val quote = tr("“Whoever missed three jumu’ahs out of negligence, Allah will place a seal over his heart.”")
                // The warning itself is stressed: from Allah to the end of the sentence.
                // Arabic, which gets the hadith in its own words, is left unstyled.
                val from = maxOf(quote.indexOf("Allah"), quote.indexOf("আল্লাহ"))
                androidx.compose.material3.Text(buildAnnotatedString {
                    append(quote)
                    if (from >= 0) addStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                        from, quote.trimEnd('”', '.', '।').length)
                }, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Text(tr("Sunan an-Nasa’i 1369 · Hasan (Darussalam)"), color = c.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
