package io.github.sonothamin.qiyam

import androidx.core.database.sqlite.transaction
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.batoulapps.adhan.*
import com.batoulapps.adhan.data.DateComponents
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

enum class Status(val label: String) {
    NONE("Log"), PRAYED("Prayed"), JAMAAH("Jama’ah"), QADHA("Qadha"), MISSED("Missed"), EXCUSED("Excused")
}

val PRAYERS = listOf("Fajr", "Dhuhr", "Asr", "Maghrib", "Isha")

/** Off for those who pray Dhuhr on Fridays, such as women. Kept in step with the saved settings. */
@Volatile var fridayJumuah = true

fun jumuah(prayer: Int, date: java.time.LocalDate) =
    fridayJumuah && prayer == 1 && date.dayOfWeek == java.time.DayOfWeek.FRIDAY

/** The prayer's name on [date]: Friday's noon prayer is Jumu’ah. */
fun prayerName(prayer: Int, date: java.time.LocalDate) = tr(if (jumuah(prayer, date)) "Jumu’ah" else PRAYERS[prayer])

data class City(val name: String, val lat: Double, val lng: Double, val zone: String,
                val method: CalculationMethod, val country: String = "")

/** All calculation options, stored as one list of ints. */
data class Calc(val v: List<Int> = listOf(-1, 45, 2, 0, 0, 0, 0, 0, 15, 6, 15, 0, 0, 0, 0, 0)) {
    val method get() = v[0]          // -1: chosen from location
    val suhoor get() = v[1]
    val imsak get() = v[2]
    val ishaEndsAtFajr get() = v[3] == 0   // 1 ends it at midnight
    val asrEndsEarly get() = v[4] == 1
    val midnightToSunrise get() = v[5] == 1
    val highLat get() = v[6]
    // v[7] held an elevation correction; the slot stays so saved settings keep their order.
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

class DayTimes(val prayers: List<ZonedDateTime>, val sunrise: ZonedDateTime)

/** Sunrise and sunset are for a level horizon at sea level, as published timetables are. */
fun times(city: City, hanafi: Boolean, date: LocalDate, calc: Calc): DayTimes {
    val params = METHODS.getOrNull(calc.method)?.first?.parameters ?: city.method.parameters
    params.madhab = if (hanafi) Madhab.HANAFI else Madhab.SHAFI
    params.highLatitudeRule = listOf(HighLatitudeRule.TWILIGHT_ANGLE, HighLatitudeRule.MIDDLE_OF_THE_NIGHT,
        HighLatitudeRule.SEVENTH_OF_THE_NIGHT)[calc.highLat]
    val t = PrayerTimes(Coordinates(city.lat, city.lng),
        DateComponents(date.year, date.monthValue, date.dayOfMonth), params)
    // Adhan leaves the current clock's milliseconds on its results; drop them.
    fun java.util.Date.local() = toInstant().truncatedTo(ChronoUnit.MINUTES).atZone(ZoneId.of(city.zone))
    val list = listOf(t.fajr.local(), t.dhuhr.local(), t.asr.local(), t.maghrib.local(), t.isha.local())
    return DayTimes(list.mapIndexed { i, time -> time.plusMinutes(calc.offsets[i].toLong()) }, t.sunrise.local())
}

/** A time when voluntary prayer is not offered; [prayer] is the card it is shown in. */
class Forbidden(val label: String, val prayer: Int, val from: ZonedDateTime, val to: ZonedDateTime) {
    operator fun contains(t: ZonedDateTime) = !t.isBefore(from) && t.isBefore(to)
}

/** One day's prayer windows. */
class Day(val date: LocalDate, val starts: List<ZonedDateTime>, val ends: List<ZonedDateTime>,
          val sunrise: ZonedDateTime, val midnight: ZonedDateTime, val forbidden: List<Forbidden>)

fun day(city: City, hanafi: Boolean, date: LocalDate, calc: Calc): Day {
    val today = times(city, hanafi, date, calc)
    val next = times(city, hanafi, date.plusDays(1), calc)
    val starts = today.prayers
    val sunset = starts[3]
    val night = if (calc.midnightToSunrise) next.sunrise else next.prayers[0]
    val midnight = sunset.plus(Duration.between(sunset, night).dividedBy(2))
    val (rise, noon, set) = calc.forbidden.map { it.toLong() }
    val ends = listOf(today.sunrise, starts[2], if (calc.asrEndsEarly) sunset.minusMinutes(set) else sunset,
        starts[4], if (calc.ishaEndsAtFajr) next.prayers[0] else midnight)
    val forbidden = listOf(
        Forbidden("Sunrise", 0, today.sunrise, today.sunrise.plusMinutes(rise)),
        Forbidden("Noon", 1, starts[1].minusMinutes(noon), starts[1]),
        Forbidden("Sunset", 2, sunset.minusMinutes(set), sunset)).filter { it.from.isBefore(it.to) }
    return Day(date, starts, ends, today.sunrise, midnight, forbidden)
}

class Window(val date: LocalDate, val prayer: Int, val start: ZonedDateTime, val end: ZonedDateTime)

/** What is on at one instant. [gapStart] is when the last prayer window closed. */
class Moment(val current: Window?, val next: Window, val gapStart: ZonedDateTime, val forbidden: Forbidden?)

fun moment(before: Day, today: Day, after: Day, now: ZonedDateTime): Moment {
    // Last night's Isha can still be running after the date has changed.
    val windows = listOf(Window(before.date, 4, before.starts[4], before.ends[4])) +
        (0..4).map { Window(today.date, it, today.starts[it], today.ends[it]) }
    return Moment(windows.lastOrNull { !now.isBefore(it.start) && now.isBefore(it.end) },
        windows.firstOrNull { it.start.isAfter(now) } ?: Window(after.date, 0, after.starts[0], after.ends[0]),
        windows.lastOrNull { !it.end.isAfter(now) }?.end ?: before.starts[4],
        today.forbidden.firstOrNull { now in it })
}

class Db private constructor(context: Context) : SQLiteOpenHelper(context, "qiyam.db", null, 1) {
    companion object {
        @Volatile private var instance: Db? = null

        /** One connection for the whole process, shared by the screens and the receiver. */
        fun get(context: Context): Db = instance ?: synchronized(this) {
            instance ?: Db(context.applicationContext).also { instance = it }
        }
    }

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

    /** Writes many entries at once, replacing any for the same day and prayer. */
    fun restore(entries: List<Triple<LocalDate, Int, Status>>) {
        writableDatabase.transaction {
            entries.forEach { (d, p, s) -> set(d, p, s) }
        }
    }
}
