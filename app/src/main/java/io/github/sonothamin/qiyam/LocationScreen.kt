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
import android.Manifest
import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.time.*
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.launch

private fun zoneName(id: String) = TimeZone.getTimeZone(id).getDisplayName(false, TimeZone.LONG)

@Composable
fun LocationScreen(cfg: Config, save: (Config) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var open by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<City>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val item = ListItemDefaults.colors(containerColor = c.surfaceContainer)
    val zone = cfg.zone ?: ZoneId.systemDefault().id

    fun pick(p: City) { save(cfg.copy(place = p)); open = null; status = null }
    var wantAuto by remember { mutableStateOf(false) }
    val locator = rememberLocator({ status = it }) { save(cfg.copy(place = it, auto = wantAuto)) }
    fun device(auto: Boolean) { wantAuto = auto; locator.go() }
    BackHandler { if (open == "Map") open = null else back() }

    @Composable
    fun Item(title: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, click: () -> Unit) =
        ListItem(headlineContent = { Text(title) }, supportingContent = { Text(sub) }, colors = item,
            leadingContent = { Box(Modifier.size(40.dp).background(c.primaryContainer, Khatam),
                Alignment.Center) { Icon(icon, null, tint = c.onPrimaryContainer) } },
            modifier = Modifier.clickable(onClick = click))

    @Composable
    fun Group(content: @Composable ColumnScope.() -> Unit) = Column(
        Modifier.clip(MaterialTheme.shapes.extraLarge), verticalArrangement = Arrangement.spacedBy(2.dp), content = content)

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(if (open == "Map") "Map" else "Location") }, navigationIcon = {
            IconButton({ if (open == "Map") open = null else back() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } })
        if (open == "Map") {
            Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large)) {
                AndroidView({ context -> mapView(context, cfg.place).also { web = it } }, Modifier.fillMaxSize(),
                    onRelease = { it.destroy() })
            }
            Button({
                web?.evaluateJavascript("var p=map.getCenter().wrap();p.lat+','+p.lng") { r ->
                    val n = r.trim('"').split(",").mapNotNull { it.toDoubleOrNull() }
                    if (n.size == 2) scope.launch { pick(placeAt(ctx, n[0], n[1])) }
                }
            }, Modifier.fillMaxWidth().padding(16.dp).height(56.dp)) { Text("Use this spot") }
        } else Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            cfg.place?.let { p ->
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(p.name, color = c.primary, style = MaterialTheme.typography.titleLarge)
                    if (p.country.isNotEmpty()) Text(Locale("", p.country).displayCountry)
                    Text("%.4f°  %.4f°".format(p.lat, p.lng))
                    Spacer(Modifier.height(12.dp))
                    val z = ZoneId.of(zone)
                    Text(zoneName(zone), color = c.primary, style = MaterialTheme.typography.titleLarge)
                    Text("GMT " + z.rules.getOffset(Instant.now()).id.replace("Z", "+00:00"))
                    Text(if (z.rules.transitionRules.isEmpty()) "No daylight saving time"
                        else if (z.rules.isDaylightSavings(Instant.now())) "Daylight saving time on"
                        else "Daylight saving time off")
                }
            }
            if (locator.busy) LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
            status?.let { Text(it, color = c.error) }
            Group {
                Item("Device location", "Use where you are now", Icons.Rounded.LocationOn) { device(cfg.auto) }
                ListItem(headlineContent = { Text("Auto update") }, colors = item,
                    supportingContent = { Text("Each time the app opens") },
                    trailingContent = { Switch(cfg.auto, { if (it) device(true) else save(cfg.copy(auto = false)) }) })
            }
            Group {
                // A hand-picked place turns auto update off.
                fun show(t: String) { if (cfg.auto) save(cfg.copy(auto = false)); text = ""; results = emptyList(); open = t }
                Item("Map", "Pick a spot", Icons.Rounded.Place) { show("Map") }
                Item("Search", "Find a city", Icons.Rounded.Search) { show("Search") }
                Item("Manual", "Latitude and longitude", Icons.Rounded.Edit) { show("Manual") }
            }
            Group {
                ListItem(headlineContent = { Text("Automatic time zone") }, colors = item,
                    supportingContent = { Text("From your phone") },
                    trailingContent = { Switch(cfg.zone == null, { save(cfg.copy(zone = if (it) null else zone)) }) })
                ListItem(headlineContent = { Text("Time zone") }, supportingContent = { Text(zoneName(zone)) },
                    colors = item, modifier = Modifier.clickable(enabled = cfg.zone != null) { text = ""; open = "Zone" })
            }
        }
    }

    val title = open
    if (title != null && title != "Map") AlertDialog(onDismissRequest = { open = null }, title = {
        Text(if (title == "Zone") "Time zone" else title) },
        dismissButton = { TextButton({ open = null }) { Text("Cancel") } },
        confirmButton = {
            if (title != "Zone") TextButton({
                if (title == "Search") scope.launch {
                    results = searchPlaces(ctx, text)
                } else {
                    val n = text.split(",").mapNotNull { it.trim().toDoubleOrNull() }
                    if (n.size == 2 && n[0] in -90.0..90.0 && n[1] in -180.0..180.0)
                        scope.launch { pick(placeAt(ctx, n[0], n[1])) }
                }
            }, enabled = text.isNotBlank()) { Text(if (title == "Search") "Search" else "Save") }
        },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, singleLine = true,
                    placeholder = { Text(if (title == "Manual") "23.9459, 90.3731" else "Name") })
                if (title == "Search") results.forEach { r ->
                    ListItem(headlineContent = { Text(r.name) },
                        supportingContent = { Text("%.2f, %.2f".format(r.lat, r.lng)) },
                        modifier = Modifier.clickable { pick(r) })
                }
                if (title == "Zone") LazyColumn(Modifier.height(300.dp)) {
                    items(ZoneId.getAvailableZoneIds().filter { it.contains(text.replace(' ', '_'), true) }.sorted()) {
                        ListItem(headlineContent = { Text(it) },
                            modifier = Modifier.clickable { save(cfg.copy(zone = it)); open = null })
                    }
                }
            }
        })
}

/** OpenStreetMap through the bundled Leaflet, with a fixed pin at the centre. */
@SuppressLint("SetJavaScriptEnabled")
private fun mapView(context: android.content.Context, p: City?) = WebView(context).apply {
    // Without explicit size the page lays out with zero height and the map stays blank.
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    settings.javaScriptEnabled = true
    settings.userAgentString += " Qiyam"
    fun asset(name: String) = context.assets.open("leaflet/$name").bufferedReader().use { it.readText() }
    val css = asset("leaflet.css")
    val js = asset("leaflet.js")
    loadDataWithBaseURL("https://sonothamin.github.io/Qiyam/", """<!DOCTYPE html>
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <style>$css</style><script>$js</script>
        <style>body{margin:0}#m{position:fixed;top:0;right:0;bottom:0;left:0}
        #pin{position:fixed;left:50%;top:50%;width:44px;transform:translate(-50%,-100%);z-index:999;pointer-events:none}</style>
        <div id="m"></div>
        <svg id="pin" viewBox="0 0 44 60"><path d="M22 40V59" stroke="#00342e" stroke-width="3"/>
        <path fill="#006a60" stroke="#fff" stroke-width="2" d="M22 2L28 8H36V16L42 22L36 28V36H28L22 42L16 36H8V28L2 22L8 16V8H16Z"/>
        <circle cx="22" cy="22" r="6" fill="#fff"/></svg>
        <script>var map=L.map('m').setView([${p?.lat ?: 23.8},${p?.lng ?: 90.4}],11);
        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',
        {maxZoom:19,attribution:'© OpenStreetMap contributors'}).addTo(map);
        addEventListener('resize',function(){map.invalidateSize()});</script>
    """, "text/html", "utf-8", null)
}
