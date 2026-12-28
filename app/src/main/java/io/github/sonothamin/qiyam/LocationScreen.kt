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
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import android.Manifest
import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.time.*
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun LocationScreen(cfg: Config, save: (Config) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var open by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var web by remember { mutableStateOf<WebView?>(null) }
    val zone = cfg.zone ?: ZoneId.systemDefault().id

    fun pick(p: City) { save(cfg.copy(place = p, auto = false)); open = null; status = null }
    var wantAuto by remember { mutableStateOf(false) }
    val locator = rememberLocator({ status = it }) { save(cfg.copy(place = it, auto = wantAuto)) }
    fun device(auto: Boolean) { wantAuto = auto; locator.go() }
    BackHandler { if (open == "Map") open = null else back() }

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
                Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.surfaceContainerHigh)
                    .arch(inCard = true).padding(horizontal = 24.dp, vertical = 40.dp)) {
                    Text(p.name, style = MaterialTheme.typography.displayMedium)
                    if (p.country.isNotEmpty()) Text(Locale("", p.country).displayCountry, color = c.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Way("Locate", R.drawable.ic_locate) { device(cfg.auto) }
                Way("Search", R.drawable.ic_search) { open = "Search" }
                Way("Map", R.drawable.ic_map) { open = "Map" }
            }
            if (locator.busy) LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
            status?.let { Text(it, color = c.error) }
            Column(Modifier.clip(MaterialTheme.shapes.extraLarge), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val item = ListItemDefaults.colors(containerColor = c.surfaceContainer)
                ListItem(headlineContent = { Text("Follow me") }, colors = item,
                    trailingContent = { Switch(cfg.auto, { if (it) device(true) else save(cfg.copy(auto = false)) }) })
                val offset = gmt(zone).replace("+0", "+").replace("-0", "-").removeSuffix(":00")
                ListItem(headlineContent = { Text("Time zone") }, colors = item,
                    trailingContent = { Text(if (cfg.zone == null) "Auto · $offset" else offset,
                        style = MaterialTheme.typography.titleMedium, color = c.primary) },
                    modifier = Modifier.clickable { open = "Zone" })
            }
        }
    }

    if (open == "Zone") ZonePicker(zone, cfg.zone == null, { save(cfg.copy(zone = it)); open = null }) { open = null }
    if (open == "Search") SearchPicker(::pick) { open = null }
}

/** One way of choosing the place: a round button with its name under it. */
@Composable
private fun Way(label: String, icon: Int, click: () -> Unit) = Column(horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FilledTonalIconButton(click, Modifier.size(72.dp)) {
        Icon(painterResource(icon), null, Modifier.size(28.dp))
    }
    Text(label, style = MaterialTheme.typography.labelLarge)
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
        <path fill="#006a60" stroke="#fff" stroke-width="2" d="M22 2a20 20 0 1 1 0 40a20 20 0 1 1 0-40Z"/>
        <circle cx="22" cy="22" r="6" fill="#fff"/></svg>
        <script>var map=L.map('m').setView([${p?.lat ?: 23.8},${p?.lng ?: 90.4}],11);
        L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png',
        {maxZoom:19,attribution:'© OpenStreetMap contributors'}).addTo(map);
        addEventListener('resize',function(){map.invalidateSize()});</script>
    """, "text/html", "utf-8", null)
}
