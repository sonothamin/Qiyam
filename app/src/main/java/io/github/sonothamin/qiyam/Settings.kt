@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import android.content.Intent
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun Settings(cfg: Config, save: (Config) -> Unit, db: Db, close: () -> Unit, imported: () -> Unit) {
    var page by rememberSaveable { mutableStateOf("") }
    val back = { page = "" }
    when (page) {
        "location" -> return LocationScreen(cfg, save, back)
        "calc" -> return CalcSettings(cfg, save, back)
        "notify" -> return NotificationSettings(cfg, save, back)
        "about" -> return About(back)
    }
    Column(Modifier.fillMaxSize()) {
        Page(tr("Settings"), close)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            NameRow(cfg.name.orEmpty()) { save(cfg.copy(name = it)) }
            SupportRow()
            // Prayer
            Group {
                Tile(Icons.Rounded.LocationOn, tr("Location"), cfg.place?.name.orEmpty()) { page = "location" }
                Tile(Icons.Rounded.DateRange, tr("Calculation"), methodLabel(cfg.calc, cfg.place)) { page = "calc" }
                Block(tr("Friday noon prayer"), Icons.Rounded.Mosque) {
                    Segments(listOf(tr("Jumu’ah"), tr("Dhuhr")), if (cfg.jumuah) 0 else 1) {
                        save(cfg.copy(jumuah = it == 0))
                    }
                    Text(tr("Jumu’ah is not obligatory for women."), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Tile(Icons.Rounded.Notifications, tr("Notifications"), if (cfg.notify.on) tr("On") else tr("Off")) {
                    page = "notify" }
            }
            // Look and language
            var choosing by remember { mutableStateOf(false) }
            val ctx = LocalContext.current
            Group {
                Block(tr("Theme"), Icons.Rounded.Palette) {
                    Segments(listOf(tr("System"), tr("Light"), tr("Dark")), cfg.theme,
                        listOf(Icons.Rounded.BrightnessAuto, Icons.Rounded.LightMode, Icons.Rounded.DarkMode)) {
                        save(cfg.copy(theme = it))
                    }
                }
                if (android.os.Build.VERSION.SDK_INT >= 31) SwitchRow(Icons.Rounded.Wallpaper, "Wallpaper colors", cfg.dynamic) {
                    save(cfg.copy(dynamic = it))
                }
                if (android.os.Build.VERSION.SDK_INT < 31 || !cfg.dynamic)
                    AccentRow(cfg.accent) { save(cfg.copy(accent = it)) }
                SwitchRow(Icons.Rounded.Animation, "Reduce animation", cfg.calm) { save(cfg.copy(calm = it)) }
                Tile(ImageVector.vectorResource(R.drawable.ic_language), tr("Language"),
                    Lang.options(ctx).first { it.code == Lang.code }.name) { choosing = true }
            }
            if (choosing) LanguageSheet { choosing = false }
            BackupGroup(cfg, save, db, imported)
            Group {
                Tile(Icons.Rounded.Info, tr("About"), tr("Version, source, license")) { page = "about" }
            }
        }
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, label: String, on: Boolean, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(itemShape()).background(MaterialTheme.colorScheme.surfaceContainer)
        .toggleable(on, role = Role.Switch, onValueChange = change).padding(16.dp),
    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    Mark(icon, 48.dp)
    Text(tr(label), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
    Switch(on, null)
}

@Composable
private fun AccentRow(chosen: Int, choose: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(itemShape()).background(MaterialTheme.colorScheme.surfaceContainer)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.SpaceBetween) {
    val label = tr("Accent color")
    ACCENTS.indices.forEach { i ->
        val on = i == chosen
        Box(Modifier.size(48.dp).clip(CircleShape)
            .selectable(on, role = Role.RadioButton) { choose(i) }
            .semantics { contentDescription = "$label ${i + 1}" }
            .background(accentColor(i)), Alignment.Center) {
            if (on) Icon(Icons.Rounded.Check, null, tint = androidx.compose.ui.graphics.Color.White)
        }
    }
}

/** The name as settled text; changing it happens in a dialog. */
@Composable
private fun NameRow(name: String, change: (String) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(name)) }
    val focus = remember { FocusRequester() }
    val c = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.headlineMedium.copy(color = c.onSurface)
    fun edit() {
        draft = TextFieldValue(name, TextRange(name.length))
        editing = true
    }
    fun done() {
        change(draft.text.trim())
        editing = false
    }
    BackHandler(editing) { editing = false }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(64.dp).background(c.primaryContainer, Khatam), Alignment.Center) {
            if (name.isEmpty()) Icon(Icons.Rounded.Person, null, tint = c.onPrimaryContainer)
            else Text(firstName(name).take(1).uppercase(), style = MaterialTheme.typography.headlineMedium,
                color = c.onPrimaryContainer)
        }
        if (editing) {
            BasicTextField(draft, { if (it.text.length <= 30) draft = it },
                Modifier.weight(1f).focusRequester(focus)
                    .drawBehind { drawLine(c.primary, Offset(0f, size.height), Offset(size.width, size.height), 2.dp.toPx()) },
                textStyle = style, singleLine = true, cursorBrush = SolidColor(c.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done() }))
            LaunchedEffect(Unit) { focus.requestFocus() }
        } else Text(name.ifEmpty { tr("Add your name") }, Modifier.weight(1f), style = style)
        FilledTonalIconButton({ if (editing) done() else edit() }) {
            if (editing) Icon(Icons.Rounded.Check, tr("Save")) else Icon(Icons.Rounded.Edit, tr("Edit name"))
        }
    }
}

private const val REPO = "https://github.com/sonothamin/Qiyam"

/** Quiet ways to back the app, side by side. */
@Composable
private fun SupportRow() {
    val ctx = LocalContext.current
    val web = LocalUriHandler.current
    fun open(url: String) { runCatching { web.openUri(url) } }
    Row(Modifier.fillMaxWidth().clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        Support(ImageVector.vectorResource(R.drawable.ic_coffee), tr("Coffee")) { open("https://www.supportkori.com/sonoth") }
        Support(Icons.Rounded.Star, tr("Review")) { open("$REPO/issues/new") }
        Support(Icons.Rounded.Share, tr("Share")) {
            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "$REPO/releases")
            runCatching { ctx.startActivity(Intent.createChooser(send, null)) }
        }
    }
}

@Composable
private fun RowScope.Support(icon: ImageVector, label: String, click: () -> Unit) = Row(
    Modifier.weight(1f).clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceContainer).clickable(onClick = click)
        .padding(vertical = 12.dp), Arrangement.Center, Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.tertiary)
    Spacer(Modifier.width(6.dp))
    Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
}
