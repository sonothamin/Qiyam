package io.github.sonothamin.qiyam

import androidx.core.content.edit
import android.content.Context
import android.content.SharedPreferences
import java.time.ZoneId

/** Reminder choices. [prayers] is a bit per prayer; a minute value of 0 is off. */
data class Notify(val on: Boolean = false, val prayers: Int = 31, val early: Int = 0, val ending: Int = 0) {
    fun has(i: Int) = prayers and (1 shl i) != 0
    fun toggle(i: Int) = copy(prayers = prayers xor (1 shl i))
}

/** The Reduce animation switch. Kept in step with the saved settings. */
@Volatile var reduceMotion = false

/** theme: 0 follows the device, 1 light, 2 dark. */
data class Config(val name: String?, val place: City?, val hanafi: Boolean, val theme: Int, val dynamic: Boolean,
                  val calc: Calc = Calc(), val auto: Boolean = false, val zone: String? = null,
                  val notify: Notify = Notify(), val jumuah: Boolean = true, val accent: Int = 0,
                  val calm: Boolean = false) {
    /** The place, carrying the time zone that times are shown in. */
    val here get() = place?.copy(zone = zone ?: ZoneId.systemDefault().id)
}

fun Context.prefs(): SharedPreferences = getSharedPreferences("qiyam", Context.MODE_PRIVATE)

fun SharedPreferences.config() = Config(getString("name", null), place(),
    getBoolean("hanafi", true), getInt("theme", 0), getBoolean("dynamic", true),
    getString("calc", null)?.let { s -> Calc(s.split(",").map { it.toInt() }) } ?: Calc(),
    getBoolean("auto", false), getString("zone", null),
    Notify(getBoolean("notify", false), getInt("notifyPrayers", 31), getInt("notifyEarly", 0),
        getInt("notifyEnding", 0)), getBoolean("jumuah", true), getInt("accent", 0),
    getBoolean("calm", false)).also { fridayJumuah = it.jumuah; reduceMotion = it.calm }

fun SharedPreferences.save(c: Config) = edit {
    fridayJumuah = c.jumuah
    reduceMotion = c.calm
    putBoolean("calm", c.calm)
    putBoolean("jumuah", c.jumuah)
    putString("name", c.name).putPlace(c.place)
    .putBoolean("hanafi", c.hanafi).putInt("theme", c.theme).putBoolean("dynamic", c.dynamic).putInt("accent", c.accent)
    .putBoolean("auto", c.auto).putString("zone", c.zone).putString("calc", c.calc.v.joinToString(","))
    .putBoolean("notify", c.notify.on).putInt("notifyPrayers", c.notify.prayers)
    .putInt("notifyEarly", c.notify.early).putInt("notifyEnding", c.notify.ending)
}
