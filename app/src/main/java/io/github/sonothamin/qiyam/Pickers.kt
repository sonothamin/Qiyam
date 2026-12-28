@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
package io.github.sonothamin.qiyam

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.batoulapps.adhan.CalculationMethod
import java.time.LocalDate
import java.util.Locale
import kotlin.math.*
import kotlinx.coroutines.delay

private fun methodName(m: CalculationMethod) = METHODS.firstOrNull { it.first == m }?.second ?: m.name

/** The name of the method in use, saying when it was chosen from the location. */
fun methodLabel(calc: Calc, city: City?) = METHODS.getOrNull(calc.method)?.second
    ?: city?.let { "Auto · " + methodName(it.method) } ?: "Automatic"

/** Every method as a card showing what it would make Fajr and Isha today, here. */
@Composable
fun MethodPicker(cfg: Config, pick: (Int) -> Unit, close: () -> Unit) {
    val city = cfg.here
    FullScreen("Calculation method", close) {
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(listOf<Pair<CalculationMethod, String>?>(null) + METHODS) { row, entry ->
                val index = row - 1
                val on = index == cfg.calc.method
                val c = MaterialTheme.colorScheme
                val fg = if (on) c.onPrimaryContainer else c.onSurface
                val method = entry?.first ?: city?.method ?: CalculationMethod.MUSLIM_WORLD_LEAGUE
                val today = remember(city, method) {
                    city?.let { times(it, cfg.hanafi, LocalDate.now(), cfg.calc.set(0, index)) }
                }
                Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
                    .background(if (on) c.primaryContainer else c.surfaceContainer)
                    .selectable(on) { pick(index) }.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(entry?.second ?: "Automatic", color = fg, style = MaterialTheme.typography.titleLarge)
                            if (entry == null) Text(methodName(method), color = fg)
                        }
                        if (on) Mark(Icons.Rounded.Check, 36.dp, c.primary, c.onPrimary)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        if (today != null) listOf("Fajr" to today.prayers[0], "Isha" to today.prayers[4])
                            .forEach { (label, time) ->
                                Column {
                                    Text(label, color = fg, style = MaterialTheme.typography.labelMedium)
                                    Text(time.clock(), color = fg, style = MaterialTheme.typography.titleMedium)
                                }
                            }
                    }
                }
            }
        }
    }
}

/** The two schools of Asr, each with today's time. */
@Composable
fun AsrChooser(cfg: Config, pick: (Boolean) -> Unit) {
    val city = cfg.here
    fun asr(hanafi: Boolean) = city?.let { times(it, hanafi, LocalDate.now(), cfg.calc).prayers[2].clock() }.orEmpty()
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(MaterialTheme.shapes.extraLarge),
        horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        listOf(false to "Shafi‘i, Maliki, Hanbali", true to "Hanafi").forEach { (hanafi, school) ->
            val on = cfg.hanafi == hanafi
            val fg = if (on) c.onPrimaryContainer else c.onSurface
            Column(Modifier.weight(1f).fillMaxHeight()
                .background(if (on) c.primaryContainer else c.surfaceContainer)
                .selectable(on) { pick(hanafi) }.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(asr(hanafi), style = MaterialTheme.typography.headlineMedium, color = fg)
                Text(school, style = MaterialTheme.typography.bodySmall, color = fg, textAlign = TextAlign.Center)
                if (on) Icon(Icons.Rounded.Check, null, tint = fg)
            }
        }
    }
}

private fun flag(country: String) = if (country.length != 2) "📍" else
    country.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")

/** Full-screen place search: live results, coordinates, or the device's own location. */
@Composable
fun SearchPicker(pick: (City) -> Unit, close: () -> Unit) {
    val ctx = LocalContext.current
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<City>()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val locator = rememberLocator({ error = it }) { pick(it) }
    // "lat, lng" works offline.
    val point = query.split(",").mapNotNull { it.trim().toDoubleOrNull() }
        .takeIf { it.size == 2 && it[0] in -90.0..90.0 && it[1] in -180.0..180.0 }

    LaunchedEffect(query) {
        results = emptyList()
        searching = false
        if (query.trim().length < 2 || point != null) return@LaunchedEffect
        delay(500)
        searching = true
        results = searchPlaces(ctx, query.trim())
        searched = query
        searching = false
    }

    FullScreen("Find your city", close) {
        TextField(query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp).focusRequester(focus),
            singleLine = true, shape = CircleShape, placeholder = { Text("City or 23.81, 90.41") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(Icons.Rounded.Clear, "Clear") }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent))
        LaunchedEffect(Unit) { focus.requestFocus() }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Tile(Icons.Rounded.LocationOn, "Use my location", if (locator.busy) "Finding you…" else "Most accurate") {
                if (!locator.busy) locator.go()
            }
            if (searching || locator.busy) LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (point != null) Tile(Icons.Rounded.Place, "Use these coordinates",
                "%.4f, %.4f".format(point[0], point[1])) { pick(coordinates(point[0], point[1])) }
            results.forEach { r ->
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
                    .background(MaterialTheme.colorScheme.surfaceContainer).clickable { pick(r) }.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(flag(r.country), style = MaterialTheme.typography.displaySmall)
                    Column {
                        Text(r.name, style = MaterialTheme.typography.titleLarge)
                        Text(listOf(Locale("", r.country).displayCountry, "%.2f, %.2f".format(r.lat, r.lng))
                            .filter { it.isNotEmpty() }.joinToString(" · "))
                    }
                }
            }
            if (!searching && results.isEmpty() && searched == query && query.isNotBlank() && point == null)
                Text("No match. Check your connection, or enter latitude, longitude.")
        }
    }
}
