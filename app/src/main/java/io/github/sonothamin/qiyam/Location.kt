@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package io.github.sonothamin.qiyam

import android.Manifest
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import android.os.Handler
import android.content.Intent
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.location.*
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.batoulapps.adhan.CalculationMethod
import kotlinx.coroutines.*
import java.time.ZoneId

private fun methodFor(country: String?) = when (country) {
    "BD", "PK", "IN", "AF" -> CalculationMethod.KARACHI
    "SA" -> CalculationMethod.UMM_AL_QURA
    "AE" -> CalculationMethod.DUBAI
    "EG" -> CalculationMethod.EGYPTIAN
    "KW" -> CalculationMethod.KUWAIT
    "QA" -> CalculationMethod.QATAR
    "US", "CA" -> CalculationMethod.NORTH_AMERICA
    else -> CalculationMethod.MUSLIM_WORLD_LEAGUE
}

// Times are shown in the device's time zone.
private fun place(name: String, lat: Double, lng: Double, country: String?) =
    City(name, lat, lng, ZoneId.systemDefault().id, methodFor(country), country.orEmpty())

fun SharedPreferences.place(): City? = getString("place", null)?.let {
    City(it, getFloat("lat", 0f).toDouble(), getFloat("lng", 0f).toDouble(), ZoneId.systemDefault().id,
        CalculationMethod.valueOf(getString("method", "MUSLIM_WORLD_LEAGUE")!!),
        getString("country", "")!!)
}

fun SharedPreferences.Editor.putPlace(p: City?): SharedPreferences.Editor = if (p == null) this else
    putString("place", p.name).putFloat("lat", p.lat.toFloat()).putFloat("lng", p.lng.toFloat())
        .putString("method", p.method.name).putString("country", p.country)

// Takes a recent fix, else listens to every enabled provider until one answers.
@SuppressLint("MissingPermission")
private fun locate(ctx: Context, found: (Location?) -> Unit) {
    val lm = ctx.getSystemService(LocationManager::class.java)
    val main = Handler(Looper.getMainLooper())
    fun last() = lm.getProviders(true)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    last()?.takeIf { System.currentTimeMillis() - it.time < 600_000 }?.let { found(it); return }
    var finished = false
    lateinit var listener: LocationListener
    fun finish(l: Location?) {
        if (finished) return
        finished = true
        main.removeCallbacksAndMessages(null)
        runCatching { lm.removeUpdates(listener) }
        found(l)
    }
    listener = object : LocationListener {
        override fun onLocationChanged(location: Location) = finish(location)
        @Deprecated("Needed below API 30")
        override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
        override fun onProviderEnabled(provider: String) {}
        override fun onProviderDisabled(provider: String) {}
    }
    val started = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }.count {
        runCatching { lm.requestLocationUpdates(it, 0L, 0f, listener, Looper.getMainLooper()) }.isSuccess
    }
    if (started == 0) finish(last()) else main.postDelayed({ finish(last()) }, 20_000)
}

class Locator(val busy: Boolean, val go: () -> Unit)

/** Asks for permission, opens location settings if it is off, then finds the place. */
@Composable
fun rememberLocator(fail: (String?) -> Unit, done: (City) -> Unit): Locator {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        val lm = ctx.getSystemService(LocationManager::class.java)
        val on = if (Build.VERSION.SDK_INT >= 28) lm.isLocationEnabled
            else lm.getProviders(true).any { it != LocationManager.PASSIVE_PROVIDER }
        when {
            granted.values.none { it } -> fail("Allow location in app settings, or search.")
            !on -> {
                fail("Turn location on, then tap again.")
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            }
            else -> {
                busy = true
                deviceLocation(ctx, scope) {
                    busy = false
                    if (it == null) fail("No location fix. Try again, or search.") else done(it)
                }
            }
        }
    }
    return Locator(busy) {
        fail(null)
        ask.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
}

@Suppress("DEPRECATION")
suspend fun placeAt(ctx: Context, lat: Double, lng: Double): City = withContext(Dispatchers.IO) {
    val a = runCatching { Geocoder(ctx).getFromLocation(lat, lng, 1)?.firstOrNull() }.getOrNull()
    place(a?.locality ?: a?.adminArea ?: "%.2f, %.2f".format(lat, lng), lat, lng, a?.countryCode)
}

@Suppress("DEPRECATION")
suspend fun searchPlaces(ctx: Context, query: String): List<City> = withContext(Dispatchers.IO) {
    runCatching {
        Geocoder(ctx).getFromLocationName(query, 5).orEmpty().map {
            place(it.featureName ?: query, it.latitude, it.longitude, it.countryCode)
        }
    }.getOrDefault(emptyList())
}

fun deviceLocation(ctx: Context, scope: CoroutineScope, done: (City?) -> Unit) = locate(ctx) { l ->
    if (l == null) done(null) else scope.launch { done(placeAt(ctx, l.latitude, l.longitude)) }
}

@Composable
fun LocationPicker(current: City?, pick: (City) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val c = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<City>()) }
    var searching by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val locator = rememberLocator({ error = it }) { results = emptyList(); pick(it) }

    fun search() {
        if (query.isBlank()) return
        error = null; results = emptyList()
        // "lat, lng" works offline
        val n = query.split(",").mapNotNull { it.trim().toDoubleOrNull() }
        if (n.size == 2 && n[0] in -90.0..90.0 && n[1] in -180.0..180.0) {
            pick(place("%.2f, %.2f".format(n[0], n[1]), n[0], n[1], null)); return
        }
        searching = true
        scope.launch {
            results = searchPlaces(ctx, query)
            searching = false
            if (results.isEmpty()) error = "No match. Check your connection, or enter latitude, longitude."
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TextField(query, { query = it }, Modifier.weight(1f).padding(end = 6.dp), singleLine = true,
                shape = CircleShape, placeholder = { Text("City") },
                colors = TextFieldDefaults.colors(focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { search() }))
            Surface(::search, Modifier.size(52.dp, 56.dp), color = c.secondaryContainer,
                shape = RoundedCornerShape(28.dp, 8.dp, 8.dp, 28.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.Search, "Search") }
            }
            Surface(locator.go, Modifier.size(52.dp, 56.dp), enabled = !locator.busy, color = c.primary,
                shape = RoundedCornerShape(8.dp, 28.dp, 28.dp, 8.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(Icons.Rounded.LocationOn, "Use my location") }
            }
        }
        if (searching || locator.busy) LoadingIndicator()
        error?.let { Text(it, color = c.error, textAlign = TextAlign.Center) }
        if (results.isNotEmpty()) Column(Modifier.clip(MaterialTheme.shapes.extraLarge),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            results.forEach { r ->
                ListItem(headlineContent = { Text(r.name) },
                    supportingContent = { Text("%.2f, %.2f".format(r.lat, r.lng)) },
                    colors = ListItemDefaults.colors(containerColor = c.surfaceContainer),
                    modifier = Modifier.clickable { pick(r); results = emptyList() })
            }
        }
        if (results.isEmpty()) current?.let {
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).background(c.primaryContainer)
                .girih(c.onPrimaryContainer.copy(alpha = .1f)).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Check, "Selected", tint = c.onPrimaryContainer)
                Text(it.name, style = MaterialTheme.typography.headlineMedium, color = c.onPrimaryContainer,
                    textAlign = TextAlign.Center)
                Text("%.2f°  %.2f°".format(it.lat, it.lng), color = c.onPrimaryContainer)
            }
        }
    }
}
