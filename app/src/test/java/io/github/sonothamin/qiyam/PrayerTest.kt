package io.github.sonothamin.qiyam

import com.batoulapps.adhan.CalculationMethod
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerTest {
    private val dhaka = City("Dhaka", 23.81, 90.41, "Asia/Dhaka", CalculationMethod.KARACHI)
    private val date = LocalDate.of(2026, 3, 10)
    private fun on(d: LocalDate) = day(dhaka, true, d, Calc())
    private val before = on(date.minusDays(1))
    private val today = on(date)
    private val after = on(date.plusDays(1))

    @Test fun prayersRunInOrder() {
        today.starts.zipWithNext().forEach { (a, b) -> assertTrue(a.isBefore(b)) }
        (0..4).forEach { assertTrue(today.starts[it].isBefore(today.ends[it])) }
        assertEquals(today.sunrise, today.ends[0])
        assertTrue(today.midnight.isAfter(today.starts[4]))
    }

    @Test fun forbiddenTimesIncludeTheirStartButNotTheirEnd() {
        assertEquals(3, today.forbidden.size)
        today.forbidden.forEach {
            assertTrue(it.from in it)
            assertTrue(it.to !in it)
        }
    }

    @Test fun aPrayerIsCurrentFromItsStart() {
        val m = moment(before, today, after, today.starts[1])
        assertEquals(1, m.current?.prayer)
        assertEquals(2, m.next.prayer)
    }

    @Test fun lastNightsIshaRunsPastMidnight() {
        val m = moment(before, today, after, date.atTime(1, 0).atZone(today.starts[0].zone))
        assertEquals(4, m.current?.prayer)
        assertEquals(date.minusDays(1), m.current?.date)
        assertEquals(0, m.next.prayer)
    }

    @Test fun nothingIsCurrentBetweenSunriseAndDhuhr() {
        assertNull(moment(before, today, after, today.sunrise.plusHours(1)).current)
    }

    private fun backup(prayer: Int, status: String) =
        """{"app":"qiyam","version":1,"log":[{"day":"2026-03-10","prayer":$prayer,"status":"$status"}]}"""

    @Test fun aBackupKeepsItsEntries() {
        assertEquals(listOf(Triple(date, 2, Status.JAMAAH)), parse(backup(2, "JAMAAH")).entries)
    }

    @Test fun aWrongBackupIsRefused() {
        assertThrows(IllegalArgumentException::class.java) { parse(backup(5, "PRAYED")) }
        assertThrows(IllegalArgumentException::class.java) { parse(backup(1, "SLEPT")) }
    }
}
