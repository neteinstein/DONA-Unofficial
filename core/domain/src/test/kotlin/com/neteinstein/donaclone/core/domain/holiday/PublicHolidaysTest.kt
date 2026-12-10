package com.neteinstein.donaclone.core.domain.holiday

import com.neteinstein.donaclone.core.model.HolidayCalendar
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class PublicHolidaysTest {
    @Test
    fun `Easter Sunday, early, late and in between`() {
        assertEquals(LocalDate.of(2008, 3, 23), PublicHolidays.easterSunday(2008))
        assertEquals(LocalDate.of(2024, 3, 31), PublicHolidays.easterSunday(2024))
        assertEquals(LocalDate.of(2025, 4, 20), PublicHolidays.easterSunday(2025))
        assertEquals(LocalDate.of(2026, 4, 5), PublicHolidays.easterSunday(2026))
        assertEquals(LocalDate.of(2027, 3, 28), PublicHolidays.easterSunday(2027))
        assertEquals(LocalDate.of(2038, 4, 25), PublicHolidays.easterSunday(2038))
    }

    @Test
    fun `Portugal's thirteen national holidays in 2026, in date order`() {
        val holidays = PublicHolidays.of(HolidayCalendar.PORTUGAL, 2026)

        assertEquals(
            listOf(
                LocalDate.of(2026, 1, 1) to "New Year's Day",
                LocalDate.of(2026, 4, 3) to "Good Friday",
                LocalDate.of(2026, 4, 5) to "Easter Sunday",
                LocalDate.of(2026, 4, 25) to "Freedom Day",
                LocalDate.of(2026, 5, 1) to "Labour Day",
                LocalDate.of(2026, 6, 4) to "Corpus Christi",
                LocalDate.of(2026, 6, 10) to "Portugal Day",
                LocalDate.of(2026, 8, 15) to "Assumption of Mary",
                LocalDate.of(2026, 10, 5) to "Republic Day",
                LocalDate.of(2026, 11, 1) to "All Saints' Day",
                LocalDate.of(2026, 12, 1) to "Restoration of Independence",
                LocalDate.of(2026, 12, 8) to "Immaculate Conception",
                LocalDate.of(2026, 12, 25) to "Christmas Day",
            ),
            holidays.map { it.date to it.name },
        )
    }

    @Test
    fun `the movable ones follow Easter and keep their weekdays`() {
        val holidays = PublicHolidays.of(HolidayCalendar.PORTUGAL, 2027, includeOptional = true).associate { it.name to it.date }

        assertEquals(LocalDate.of(2027, 2, 9), holidays["Carnival Tuesday"])
        assertEquals(LocalDate.of(2027, 3, 26), holidays["Good Friday"])
        assertEquals(LocalDate.of(2027, 5, 27), holidays["Corpus Christi"])
        assertEquals(DayOfWeek.TUESDAY, holidays.getValue("Carnival Tuesday").dayOfWeek)
        assertEquals(DayOfWeek.FRIDAY, holidays.getValue("Good Friday").dayOfWeek)
        assertEquals(DayOfWeek.THURSDAY, holidays.getValue("Corpus Christi").dayOfWeek)
    }

    @Test
    fun `Carnival is only there when asked for`() {
        val carnival = LocalDate.of(2026, 2, 17)

        assertEquals(false, PublicHolidays.of(HolidayCalendar.PORTUGAL, 2026).any { it.date == carnival })
        assertEquals(true, PublicHolidays.of(HolidayCalendar.PORTUGAL, 2026, includeOptional = true).any { it.date == carnival })
    }

    @Test
    fun `the next holiday is today's, this year's, or the first of next year`() {
        val christmas = PublicHoliday(LocalDate.of(2026, 12, 25), "Christmas Day")

        assertEquals(christmas, PublicHolidays.next(HolidayCalendar.PORTUGAL, LocalDate.of(2026, 12, 10)))
        assertEquals(christmas, PublicHolidays.next(HolidayCalendar.PORTUGAL, LocalDate.of(2026, 12, 25)))
        assertEquals(
            PublicHoliday(LocalDate.of(2027, 1, 1), "New Year's Day"),
            PublicHolidays.next(HolidayCalendar.PORTUGAL, LocalDate.of(2026, 12, 26)),
        )
    }
}
