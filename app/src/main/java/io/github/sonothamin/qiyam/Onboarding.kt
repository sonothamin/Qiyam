@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.intl.LocaleList
import java.time.*
import java.util.Locale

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
            if (step > WELCOME) IconButton({ step-- }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Back")) }
            Spacer(Modifier.weight(1f))
            if (step == WELCOME) LanguageButton()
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
                        Text(tr("Meet Qiyam."), style = MaterialTheme.typography.displayLarge.copy(fontFamily = headingFont),
                            color = MaterialTheme.colorScheme.primary)
                        Text(tr("Qiyam reminds you when it’s time to pray and helps you keep track of your prayers."),
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp))
                        Text(tr("It’s FOSS!"), Modifier.clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                    }
                    NAME -> {
                        Say(tr("What’s your name?"))
                        NameField(name, { name = it.take(30) }, ::next)
                    }
                    PLACE -> {
                        if (name.isNotBlank()) Text(tr("Ahlan, {0}!", firstName(name)),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary)
                        Say(tr("Where do you pray?"))
                        Aside(tr("Prayer times follow the sun, so they change from place to place."))
                        // Once there is an answer it stands alone; tapping it opens search, which also locates.
                        val place = draft.place
                        if (place != null) Choice(place.name, tr("Got it. Tap to change."), true) { search = true }
                        else {
                            Choice(tr("Where I am now"),
                                if (locator.busy) tr("Finding you…") else tr("Asks for location access"), false) {
                                if (!locator.busy) locator.go()
                            }
                            Choice(tr("Somewhere I’ll type"), tr("Search by city, no permission needed"), false) {
                                search = true }
                        }
                        if (locator.busy) LoadingIndicator()
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                    ASR -> {
                        Say(tr("When is Asr?"))
                        AsrChooser(draft) { draft = draft.copy(hanafi = it) }
                        // The method in one chip; tapping it opens the list.
                        AssistChip({ method = true }, modifier = Modifier.align(Alignment.CenterHorizontally),
                            label = { Text(if (draft.calc.method < 0) tr("Method: Auto")
                                else methodLabel(draft.calc, draft.place), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp)) },
                            trailingIcon = { Icon(Icons.Rounded.KeyboardArrowDown, tr("Change"), Modifier.size(18.dp)) })
                    }
                    REMIND -> {
                        Say(tr("Shall I remind you?"))
                        Aside(tr("I’ll send a note when each of these begins. You can log it right from there."))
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
                    WELCOME -> tr("Let’s begin")
                    NAME -> if (name.isBlank()) tr("Skip for now") else tr("That’s me")
                    REMIND -> tr("Yes, remind me")
                    DONE -> tr("Open Qiyam")
                    else -> tr("Continue")
                })
            }
            // The second line keeps its height so the button does not jump between questions.
            Box(Modifier.height(48.dp), Alignment.Center) {
                if (step == WELCOME) TextButton({ restore() }) {
                    Text(if (badFile) tr("That wasn’t a Qiyam backup. Try another") else tr("I have a backup"))
                }
                if (step == REMIND) TextButton({ finishReminders(false) }) { Text(tr("Not now")) }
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
private fun Say(text: String) = Text(text, style = MaterialTheme.typography.headlineMedium.copy(fontFamily = headingFont))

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
                if (value.isEmpty()) Text(tr("Your name"), style = style, color = c.outline)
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
    Say(if (name.isEmpty()) tr("You’re all set.") else tr("You’re all set, {0}.", firstName(name)))
    Aside(tr("Next is {0} at {1} in {2}.", prayerName(next.first, next.second.toLocalDate()), next.second.clock(), city.name))
}

/** A globe in the corner, for anyone who would rather not start in English. */
@Composable
private fun LanguageButton() {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) { Icon(ImageVector.vectorResource(R.drawable.ic_language), tr("Language")) }
    if (open) LanguageSheet { open = false }
}

/** Every language, in a drawer from the bottom of the screen. Picking one closes it. */
@Composable
internal fun LanguageSheet(close: () -> Unit) {
    ModalBottomSheet(onDismissRequest = close, sheetState = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(tr("Language"), Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.titleLarge)
            LanguageChooser(close)
        }
    }
}

/**
 * One list, each language behind an arch holding a letter of its script. Its name is written in
 * that script, so it can be found whatever is showing, with the current language's word for it below.
 */
@Composable
internal fun LanguageChooser(picked: () -> Unit) {
    val ctx = LocalContext.current
    val options = remember { Lang.options(ctx) }
    val c = MaterialTheme.colorScheme
    Box(Modifier.selectableGroup()) {
        Group {
            options.forEach { o ->
                val on = o.code == Lang.code
                val ink = if (on) c.onSecondaryContainer else c.onSurface
                val own = MaterialTheme.typography.titleMedium.copy(localeList = LocaleList(o.code))
                val known = Locale.forLanguageTag(o.code).getDisplayLanguage(Lang.locale)
                Row(Modifier.fillMaxWidth().clip(itemShape())
                    .background(if (on) c.secondaryContainer else c.surfaceContainerHigh)
                    .selectable(on, role = Role.RadioButton) { Lang.use(ctx, o.code); picked() }
                    .heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    // The letter is decoration: the name beside it is what gets read out.
                    Box(Modifier.size(40.dp, 48.dp).background(if (on) c.primary else c.surfaceContainerHighest, Mihrab)
                        .clearAndSetSemantics {}.padding(top = 8.dp), Alignment.Center) {
                        Text(o.letter, color = if (on) c.onPrimary else c.onSurfaceVariant,
                            fontFamily = scriptFont(o.code), style = own)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(o.name, color = ink, fontFamily = scriptFont(o.code), style = own)
                        if (!known.equals(o.name, ignoreCase = true)) Text(known, color = c.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (on) Box(Modifier.size(28.dp).background(c.primary, Khatam), Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = c.onPrimary)
                    }
                }
            }
        }
    }
}
