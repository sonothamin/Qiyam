@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.sp
import java.time.*

private const val WELCOME = 0
private const val NAME = 1
private const val PLACE = 2
private const val ASR = 3
private const val REMIND = 4
private const val DONE = 5

/** Setup as a short conversation: one question at a time, each answer carried into the next. */
@Composable
fun Onboarding(cfg: Config, db: Db, done: (Config) -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(WELCOME) }
    var name by rememberSaveable { mutableStateOf(cfg.name.orEmpty()) }
    var draft by remember { mutableStateOf(cfg) }
    var search by remember { mutableStateOf(false) }
    var method by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val locator = rememberLocator({ error = it }) { draft = draft.copy(place = it) }
    fun finishReminders(on: Boolean) {
        draft = draft.copy(notify = draft.notify.copy(on = on))
        step = DONE
    }
    val remind = rememberNotifyPermission({ finishReminders(true) }) { finishReminders(false) }
    var badFile by remember { mutableStateOf(false) }
    val restore = rememberImport { b ->
        badFile = b == null
        if (b != null) {
            db.restore(b.entries)
            val c = b.config
            if (c?.place != null) done(c.copy(name = c.name.orEmpty())) else step = NAME
        }
    }
    fun next() {
        focus.clearFocus()
        step++
    }
    // The chosen place is not kept if Android recreates the screen.
    if (step > PLACE && draft.place == null) step = PLACE
    BackHandler(step > WELCOME) { step-- }

    Column(Modifier.fillMaxSize().arch(glitter = true).safeDrawingPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (step > WELCOME) IconButton({ step-- }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
            Spacer(Modifier.weight(1f))
            if (step in NAME..REMIND) Dots(step - NAME, REMIND - NAME + 1)
        }
        AnimatedContent(step, Modifier.weight(1f).widthIn(max = 480.dp).fillMaxWidth(),
            transitionSpec = { (fadeIn() + slideInVertically { it / 10 }) togetherWith fadeOut() },
            label = "question") { page ->
            // Sits low on the screen, near the thumb and the button.
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp,
                vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.Bottom)) {
                when (page) {
                    WELCOME -> {
                        // Three clear steps down: the name, what it does, then the footnote.
                        Text("Meet Qiyam.", style = MaterialTheme.typography.displayLarge.copy(fontFamily = Kufi),
                            color = MaterialTheme.colorScheme.primary)
                        Text("Qiyam reminds you when it’s time to pray and helps you keep track of your prayers.",
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp))
                        Text("It’s FOSS!", Modifier.clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    NAME -> {
                        Say("What’s your name?")
                        NameField(name, { name = it.take(30) }, ::next)
                    }
                    PLACE -> {
                        if (name.isNotBlank()) Text("Ahlan, ${firstName(name)}!",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary)
                        Say("Where do you pray?")
                        Aside("Prayer times follow the sun, so they change from place to place.")
                        // Once there is an answer it stands alone; tapping it opens search, which also locates.
                        val place = draft.place
                        if (place != null) Choice(place.name, "Got it. Tap to change.", true) { search = true }
                        else {
                            Choice("Where I am now",
                                if (locator.busy) "Finding you…" else "Asks for location access", false) {
                                if (!locator.busy) locator.go()
                            }
                            Choice("Somewhere I’ll type", "Search by city, no permission needed", false) {
                                search = true }
                        }
                        if (locator.busy) LoadingIndicator()
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                    ASR -> {
                        Say("When is Asr?")
                        AsrChooser(draft) { draft = draft.copy(hanafi = it) }
                        // The method in one chip; tapping it opens the list.
                        AssistChip({ method = true }, modifier = Modifier.align(Alignment.CenterHorizontally),
                            label = { Text(if (draft.calc.method < 0) "Method: Auto"
                                else methodLabel(draft.calc, draft.place), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp)) },
                            trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, "Change", Modifier.size(18.dp)) })
                    }
                    REMIND -> {
                        Say("Shall I remind you?")
                        Aside("I’ll send a note when each of these begins. You can log it right from there.")
                        PrayerChips(draft.notify, cascade = true) { draft = draft.copy(notify = it) }
                    }
                    else -> AllSet(draft, name.trim())
                }
            }
        }
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(horizontal = 28.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            Button({
                when (step) {
                    REMIND -> remind()
                    DONE -> done(draft.copy(name = name.trim()))
                    else -> next()
                }
            }, Modifier.fillMaxWidth().height(56.dp), enabled = step != PLACE || draft.place != null) {
                Text(when (step) {
                    WELCOME -> "Let’s begin"
                    NAME -> if (name.isBlank()) "Skip for now" else "That’s me"
                    REMIND -> "Yes, remind me"
                    DONE -> "Open Qiyam"
                    else -> "Continue"
                })
            }
            // The second line keeps its height so the button does not jump between questions.
            Box(Modifier.height(48.dp), Alignment.Center) {
                if (step == WELCOME) TextButton({ restore() }) {
                    Text(if (badFile) "That wasn’t a Qiyam backup. Try another" else "I have a backup")
                }
                if (step == REMIND) TextButton({ finishReminders(false) }) { Text("Not now") }
            }
        }
    }
    if (search) SearchPicker({ draft = draft.copy(place = it); search = false; error = null }) { search = false }
    if (method) MethodPicker(draft, { draft = draft.copy(calc = draft.calc.set(0, it)); method = false }) {
        method = false }
}

/** The name to greet by, passing over initials and short forms such as "Md." that come before it. */
internal fun firstName(full: String): String {
    val words = full.trim().split(Regex("\\s+"))
    return words.firstOrNull { it.length > 1 && !it.endsWith('.') && it.lowercase() !in setOf("md", "mst") } ?: words.first()
}

@Composable
private fun Say(text: String) = Text(text, style = MaterialTheme.typography.headlineMedium.copy(fontFamily = Kufi))

@Composable
private fun Aside(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant)

/** How far along the questions are. */
@Composable
private fun Dots(at: Int, count: Int) = Row(Modifier.padding(end = 20.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    val c = MaterialTheme.colorScheme
    repeat(count) { i ->
        Box(Modifier.size(if (i == at) 24.dp else 8.dp, 8.dp).clip(CircleShape)
            .background(if (i == at) c.primary else c.surfaceContainerHighest))
    }
}

/** The answer is written large, straight under the question. */
@Composable
private fun NameField(value: String, change: (String) -> Unit, next: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.displaySmall.copy(color = c.primary)
    val focus = remember { FocusRequester() }
    BasicTextField(value, change, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
        textStyle = style, cursorBrush = SolidColor(c.primary),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        keyboardActions = KeyboardActions(onNext = { next() }),
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) Text("Your name", style = style, color = c.outline)
                field()
            }
        })
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@Composable
private fun AllSet(cfg: Config, name: String) {
    val city = cfg.here ?: return
    val next = remember(cfg) {
        val now = ZonedDateTime.now(ZoneId.of(city.zone))
        (0L..1L).asSequence().flatMap { offset ->
            day(city, cfg.hanafi, now.toLocalDate().plusDays(offset), cfg.calc).starts.mapIndexed { i, t -> i to t }
                .asSequence()
        }.first { it.second.isAfter(now) }
    }
    Say(if (name.isEmpty()) "You’re all set." else "You’re all set, ${firstName(name)}.")
    Aside("Next is ${prayerName(next.first, next.second.toLocalDate())} at ${next.second.clock()} in ${city.name}.")
}
