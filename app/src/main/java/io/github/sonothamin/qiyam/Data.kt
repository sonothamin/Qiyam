package io.github.sonothamin.qiyam

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.batoulapps.adhan.*
import com.batoulapps.adhan.data.DateComponents
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.*

enum class Status(val label: String, val mark: String) {
    NONE("Log", "○"), PRAYED("Prayed", "✓"), QADHA("Qadha", "↺"),
    MISSED("Missed", "✕"), EXCUSED("Excused", "–")
}

val PRAYERS = listOf("Fajr" to "الفجر", "Dhuhr" to "الظهر", "Asr" to "العصر",
    "Maghrib" to "المغرب", "Isha" to "العشاء")

data class City(val name: String, val lat: Double, val lng: Double, val zone: String,
                val method: CalculationMethod, val country: String = "")

/** All calculation options, stored as one list of ints. */
data class Calc(val v: List<Int> = listOf(-1, 45, 2, 0, 0, 0, 0, 0, 15, 6, 15, 0, 0, 0, 0, 0)) {
    val method get() = v[0]          // -1: chosen from location
    val suhoor get() = v[1]
    val imsak get() = v[2]
    val ishaEndsAtFajr get() = v[3] == 1
    val asrEndsEarly get() = v[4] == 1
    val midnightToSunrise get() = v[5] == 1
    val highLat get() = v[6]
    val elevation get() = v[7]
    val forbidden get() = v.subList(8, 11)  // sunrise, noon, sunset minutes
    val offsets get() = v.subList(11, 16)
    fun set(i: Int, x: Int) = Calc(v.toMutableList().also { it[i] = x })
}

val METHODS = listOf(
    CalculationMethod.MUSLIM_WORLD_LEAGUE to "Muslim World League",
    CalculationMethod.KARACHI to "University of Islamic Sciences, Karachi",
    CalculationMethod.EGYPTIAN to "Egyptian General Authority",
    CalculationMethod.UMM_AL_QURA to "Umm al-Qura, Makkah",
    CalculationMethod.DUBAI to "Dubai",
    CalculationMethod.MOON_SIGHTING_COMMITTEE to "Moonsighting Committee",
    CalculationMethod.NORTH_AMERICA to "ISNA, North America",
    CalculationMethod.KUWAIT to "Kuwait",
    CalculationMethod.QATAR to "Qatar",
    CalculationMethod.SINGAPORE to "Singapore")

/** Extra minutes of daylight at each end of the day from seeing over a lower horizon. */
private fun dipMinutes(lat: Double, date: LocalDate, metres: Int): Long {
    val dec = Math.toRadians(-23.44 * cos(2 * PI * (date.dayOfYear + 10) / 365))
    val phi = Math.toRadians(lat)
    fun hourAngle(alt: Double) = Math.toDegrees(acos(((sin(Math.toRadians(alt)) - sin(phi) * sin(dec)) /
        (cos(phi) * cos(dec))).coerceIn(-1.0, 1.0)))
    return ((hourAngle(-0.833 - 0.0347 * sqrt(metres.toDouble())) - hourAngle(-0.833)) * 4).roundToLong()
}

class DayTimes(val prayers: List<ZonedDateTime>, val sunrise: ZonedDateTime)

fun times(city: City, hanafi: Boolean, date: LocalDate, calc: Calc): DayTimes {
    val params = METHODS.getOrNull(calc.method)?.first?.parameters ?: city.method.parameters
    params.madhab = if (hanafi) Madhab.HANAFI else Madhab.SHAFI
    params.highLatitudeRule = listOf(HighLatitudeRule.TWILIGHT_ANGLE, HighLatitudeRule.MIDDLE_OF_THE_NIGHT,
        HighLatitudeRule.SEVENTH_OF_THE_NIGHT)[calc.highLat]
    val t = PrayerTimes(Coordinates(city.lat, city.lng),
        DateComponents(date.year, date.monthValue, date.dayOfMonth), params)
    fun java.util.Date.local() = toInstant().atZone(ZoneId.of(city.zone))
    val dip = dipMinutes(city.lat, date, calc.elevation)
    val list = listOf(t.fajr.local(), t.dhuhr.local(), t.asr.local(), t.maghrib.local().plusMinutes(dip), t.isha.local())
    return DayTimes(list.mapIndexed { i, time -> time.plusMinutes(calc.offsets[i].toLong()) },
        t.sunrise.local().minusMinutes(dip))
}

class Db(context: Context) : SQLiteOpenHelper(context, "qiyam.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) = db.execSQL(
        "CREATE TABLE log(day TEXT, prayer INTEGER, status TEXT, PRIMARY KEY(day, prayer))")

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {}

    fun day(date: LocalDate): List<Status> {
        val out = MutableList(5) { Status.NONE }
        readableDatabase.rawQuery("SELECT prayer, status FROM log WHERE day=?",
            arrayOf(date.toString())).use {
            while (it.moveToNext()) out[it.getInt(0)] = Status.valueOf(it.getString(1))
        }
        return out
    }

    fun set(date: LocalDate, prayer: Int, status: Status) = writableDatabase.execSQL(
        "INSERT OR REPLACE INTO log VALUES(?,?,?)",
        arrayOf<Any>(date.toString(), prayer, status.name))

    fun all(): Map<LocalDate, List<Status>> {
        val out = HashMap<LocalDate, MutableList<Status>>()
        readableDatabase.rawQuery("SELECT day, prayer, status FROM log", null).use {
            while (it.moveToNext()) out.getOrPut(LocalDate.parse(it.getString(0))) {
                MutableList(5) { Status.NONE } }[it.getInt(1)] = Status.valueOf(it.getString(2))
        }
        return out
    }

    fun missed(): Int = readableDatabase.rawQuery(
        "SELECT COUNT(*) FROM log WHERE status='MISSED'", null)
        .use { it.moveToFirst(); it.getInt(0) }
}
