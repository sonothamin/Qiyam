@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.*

private const val WELCOME = 0
private const val PLACE = 1
private const val TIMES = 2
private const val REMIND = 3
private const val DONE = 4

/** What the app does, then setup with a reason for each request, then a summary of the day. */
@Composable
fun Onboarding(cfg: Config, db: Db, done: (Config) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(WELCOME) }
    var name by rememberSaveable { mutableStateOf(cfg.name.orEmpty()) }
    var draft by remember { mutableStateOf(cfg) }
    var search by remember { mutableStateOf(false) }
    var method by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val locator = rememberLocator({ error = it }) { draft = draft.copy(place = it) }
    val remind = rememberNotifyPermission({ draft = draft.copy(notify = draft.notify.copy(on = true)); step = DONE }) {
        draft = draft.copy(notify = draft.notify.copy(on = false)); step = DONE
    }
    var badFile by remember { mutableStateOf(false) }
    val restore = rememberImport { b ->
        badFile = b == null
        if (b != null) {
            db.restore(b.entries)
            val c = b.config
            if (c?.place != null) done(c.copy(name = c.name.orEmpty())) else step = PLACE
        }
    }
    // The chosen place is not kept if Android recreates the screen.
    if (step > PLACE && draft.place == null) step = PLACE
    BackHandler(step > WELCOME) { step-- }

    Column(Modifier.fillMaxSize().safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (step in PLACE..REMIND) Row(Modifier.fillMaxWidth().padding(end = 24.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton({ step-- }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            LinearWavyProgressIndicator(progress = { step / 3f }, modifier = Modifier.weight(1f))
        }
        Column(Modifier.weight(1f).widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            when (step) {
                WELCOME -> Welcome()
                PLACE -> {
                    Title("Where do you pray?", "Your location sets the prayer times. It stays on this phone.")
                    val place = draft.place
                    if (place != null) Block {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Mark(Icons.Rounded.Check, 48.dp)
                            Text(place.name, style = MaterialTheme.typography.headlineMedium)
                        }
                    }
                    Tile(Icons.Rounded.LocationOn, "Use my location",
                        if (locator.busy) "Finding you…" else "Asks for location access") {
                        if (!locator.busy) locator.go()
                    }
                    Tile(Icons.Rounded.Search, "Search for a city", "No permission needed") { search = true }
                    if (locator.busy) LoadingIndicator()
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    OutlinedTextField(name, { name = it.take(30) }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("Your name (optional)") }, shape = MaterialTheme.shapes.extraLarge,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done))
                }
                TIMES -> {
                    Title("How are times set?", "Match your local mosque. You can change this later.")
                    Tile(Icons.Rounded.Build, "Method", methodLabel(draft.calc, draft.place)) { method = true }
                    Text("Asr", style = MaterialTheme.typography.titleLarge)
                    AsrChooser(draft) { draft = draft.copy(hanafi = it) }
                }
                REMIND -> {
                    Mark(Icons.Rounded.Notifications, 112.dp)
                    Title("Remind you?", "A notification when each prayer begins, with one tap to log it.")
                    PrayerBells(draft.notify) { draft = draft.copy(notify = it) }
                }
                else -> AllSet(draft, name.trim())
            }
        }
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Button({
                when (step) {
                    REMIND -> remind()
                    DONE -> done(draft.copy(name = name.trim()))
                    else -> step++
                }
            }, Modifier.fillMaxWidth().height(56.dp), enabled = step != PLACE || draft.place != null) {
                Text(when (step) {
                    WELCOME -> "Get started"
                    REMIND -> "Turn on reminders"
                    DONE -> "Open Qiyam"
                    else -> "Continue"
                })
            }
            if (step == WELCOME) TextButton({ restore() }) {
                Text(if (badFile) "Not a Qiyam backup. Try another" else "Restore a backup")
            }
            if (step == REMIND) TextButton({
                draft = draft.copy(notify = draft.notify.copy(on = false)); step = DONE
            }) { Text("Not now") }
        }
    }
    if (search) SearchPicker({ draft = draft.copy(place = it); search = false; error = null }) { search = false }
    if (method) MethodPicker(draft, { draft = draft.copy(calc = draft.calc.set(0, it)); method = false }) {
        method = false }
}

@Composable
private fun Title(title: String, line: String) = Column(horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    Text(line, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Welcome() {
    val c = MaterialTheme.colorScheme
    // A typical day, to show what the ring means.
    val sample = listOf(.20f to .25f, .50f to .65f, .65f to .75f, .75f to .80f, .80f to .98f)
    DayDial(sample, .58f, Modifier.fillMaxWidth(.82f)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Mark(ImageVector.vectorResource(R.drawable.ic_notify), 56.dp, c.primary, c.onPrimary)
            Text("Qiyam", style = MaterialTheme.typography.displayMedium)
        }
    }
    Title("Pray on time. Keep track.", "Offline prayer times and a private prayer log.")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        listOf(Icons.Rounded.Notifications to "Times", Icons.Rounded.CheckCircle to "Log",
            Icons.Rounded.DateRange to "Streaks").forEach { (icon, label) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Mark(icon, 56.dp)
                Text(label)
            }
        }
    }
}

@Composable
private fun AllSet(cfg: Config, name: String) {
    val city = cfg.here ?: return
    val now = ZonedDateTime.now(ZoneId.of(city.zone))
    val today = remember(cfg) { day(city, cfg.hanafi, now.toLocalDate(), cfg.calc) }
    Title(if (name.isEmpty()) "All set" else "All set, $name", "Today in ${city.name}")
    DayDial(today.starts.indices.map { today.starts[it].ofDay() to today.ends[it].ofDay() }, now.ofDay(),
        Modifier.fillMaxWidth(.7f)) { Mark(Icons.Rounded.Check, 72.dp) }
    Block {
        PRAYERS.forEachIndexed { i, p ->
            Row {
                Text(p, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(today.starts[i].clock())
            }
        }
    }
}
