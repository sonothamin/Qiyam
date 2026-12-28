@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)
package io.github.sonothamin.qiyam

import android.Manifest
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

@SuppressLint("MissingPermission")
private fun locate(ctx: Context, found: (Location?) -> Unit) {
    runCatching {
        val lm = ctx.getSystemService(LocationManager::class.java)
        val on = lm.getProviders(true)
        val provider = listOf("fused", "network", "gps").first { it in on }
        fun last() = lm.getLastKnownLocation(provider)
        if (Build.VERSION.SDK_INT >= 30) lm.getCurrentLocation(provider, null, ctx.mainExecutor) { found(it ?: last()) }
        else last()?.let(found) ?: lm.requestSingleUpdate(provider, object : LocationListener {
            override fun onLocationChanged(l: Location) = found(l)
            override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
            override fun onProviderEnabled(p: String) {}
            override fun onProviderDisabled(p: String) {}
        }, Looper.getMainLooper())
    }.onFailure { found(null) }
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
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<City>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun useDevice() {
        busy = true; error = null
        deviceLocation(ctx, scope) {
            busy = false
            if (it == null) error = "Couldn’t get location. Turn it on, or search below." else pick(it)
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) useDevice() else error = "Permission denied. Search below instead."
    }
    fun search() {
        error = null; results = emptyList()
        // "lat, lng" works offline
        val n = query.split(",").mapNotNull { it.trim().toDoubleOrNull() }
        if (n.size == 2 && n[0] in -90.0..90.0 && n[1] in -180.0..180.0) {
            pick(place("%.2f, %.2f".format(n[0], n[1]), n[0], n[1], null)); return
        }
        busy = true
        scope.launch {
            results = searchPlaces(ctx, query)
            busy = false
            if (results.isEmpty()) error = "No match. Check your connection, or enter latitude, longitude."
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        FilledTonalButton({ ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
            Modifier.fillMaxWidth().height(56.dp)) {
            Icon(Icons.Rounded.LocationOn, null)
            Spacer(Modifier.width(8.dp))
            Text("Use my location")
        }
        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            shape = MaterialTheme.shapes.large, placeholder = { Text("City or latitude, longitude") },
            trailingIcon = { IconButton(::search, enabled = query.isNotBlank()) { Icon(Icons.Rounded.Search, "Search") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (query.isNotBlank()) search() }))
        if (busy) LoadingIndicator()
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        results.forEach { r ->
            ListItem(headlineContent = { Text(r.name) }, modifier = Modifier.clickable { pick(r); results = emptyList() })
        }
        current?.let { AssistChip({}, { Text(it.name) }, leadingIcon = { Icon(Icons.Rounded.Check, null) }) }
    }
}
