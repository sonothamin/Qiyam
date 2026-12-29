package io.github.sonothamin.qiyam

import android.Manifest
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
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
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
            granted.values.none { it } -> fail(tr("Allow location in app settings, or search."))
            !on -> {
                fail(tr("Turn location on, then tap again."))
                runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
            }
            else -> {
                busy = true
                deviceLocation(ctx, scope) {
                    busy = false
                    if (it == null) fail(tr("No location fix. Try again, or search.")) else done(it)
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

fun coordinates(lat: Double, lng: Double) = place("%.2f, %.2f".format(lat, lng), lat, lng, null)

fun deviceLocation(ctx: Context, scope: CoroutineScope, done: (City?) -> Unit) = locate(ctx) { l ->
    if (l == null) done(null) else scope.launch { done(placeAt(ctx, l.latitude, l.longitude)) }
}
