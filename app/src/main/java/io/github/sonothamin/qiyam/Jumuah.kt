package io.github.sonothamin.qiyam

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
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

/** The warning, shown in Insights from the second Friday until closed for that week. */
@Composable
fun JumuahNotice(r: Record) {
    val prefs = LocalContext.current.prefs()
    val week = r.today.with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY)).toString()
    var dismissed by remember { mutableStateOf(prefs.getString("jumuahDismissed", null)) }
    val missed = jumuahMissed(r)
    if (missed < 2 || dismissed == week) return
    // The app's amber for caution, which is easier on the eyes than error red.
    val (soft, strong) = caution()
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(soft)
        .border(1.dp, strong.copy(alpha = .4f), MaterialTheme.shapes.extraLarge)
        .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // One star for each of the three Fridays; the filled ones have gone by.
            repeat(3) { i ->
                Box(Modifier.size(24.dp).background(if (i < missed) strong else strong.copy(alpha = .2f), Khatam))
            }
            Spacer(Modifier.weight(1f))
            IconButton({
                prefs.edit { putString("jumuahDismissed", week) }
                dismissed = week
            }) { Icon(Icons.Rounded.Close, tr("Dismiss"), tint = strong) }
        }
        Text(tr("{0} Jumu’ahs missed in a row", missed), color = strong, style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center)
        Text("مَنْ تَرَكَ ثَلاَثَ جُمَعٍ تَهَاوُنًا بِهَا طَبَعَ اللَّهُ عَلَى قَلْبِهِ", Modifier.fillMaxWidth(), color = ink,
            style = MaterialTheme.typography.headlineSmall.copy(textDirection = TextDirection.Rtl,
                lineHeight = 44.sp), textAlign = TextAlign.Center)
        Box(Modifier.size(12.dp).background(strong, Khatam))
        Text(tr("“Whoever missed three jumu’ahs out of negligence, Allah will place a seal over his heart.”"),
            color = ink, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Text(tr("Sunan an-Nasa’i 1369 · Hasan (Darussalam)"), color = ink.copy(alpha = .7f),
            style = MaterialTheme.typography.labelSmall)
    }
}
