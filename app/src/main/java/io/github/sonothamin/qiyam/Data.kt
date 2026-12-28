package io.github.sonothamin.qiyam

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.batoulapps.adhan.*
import com.batoulapps.adhan.data.DateComponents
import java.time.LocalDate
import java.time.ZoneId

enum class Status(val label: String, val mark: String) {
    NONE("Log", "○"), PRAYED("Prayed", "✓"), QADHA("Qadha", "↺"),
    MISSED("Missed", "✕"), EXCUSED("Excused", "–")
}

val PRAYERS = listOf("Fajr" to "الفجر", "Dhuhr" to "الظهر", "Asr" to "العصر",
    "Maghrib" to "المغرب", "Isha" to "العشاء")

data class City(val name: String, val lat: Double, val lng: Double, val zone: String,
                val method: CalculationMethod)

val CITIES = listOf(
    City("Dhaka", 23.81, 90.41, "Asia/Dhaka", CalculationMethod.KARACHI),
    City("Karachi", 24.86, 67.01, "Asia/Karachi", CalculationMethod.KARACHI),
    City("Makkah", 21.42, 39.83, "Asia/Riyadh", CalculationMethod.UMM_AL_QURA),
    City("Dubai", 25.20, 55.27, "Asia/Dubai", CalculationMethod.DUBAI),
    City("Cairo", 30.04, 31.24, "Africa/Cairo", CalculationMethod.EGYPTIAN),
    City("London", 51.51, -0.13, "Europe/London", CalculationMethod.MUSLIM_WORLD_LEAGUE),
    City("New York", 40.71, -74.01, "America/New_York", CalculationMethod.NORTH_AMERICA),
    City("Kuala Lumpur", 3.14, 101.69, "Asia/Kuala_Lumpur", CalculationMethod.MUSLIM_WORLD_LEAGUE),
)

fun times(city: City, hanafi: Boolean, date: LocalDate): List<java.time.ZonedDateTime> {
    val params = city.method.parameters
    params.madhab = if (hanafi) Madhab.HANAFI else Madhab.SHAFI
    val t = PrayerTimes(Coordinates(city.lat, city.lng),
        DateComponents(date.year, date.monthValue, date.dayOfMonth), params)
    return listOf(t.fajr, t.dhuhr, t.asr, t.maghrib, t.isha)
        .map { it.toInstant().atZone(ZoneId.of(city.zone)) }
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
