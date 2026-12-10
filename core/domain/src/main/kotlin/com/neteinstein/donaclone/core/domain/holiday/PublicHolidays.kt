package com.neteinstein.donaclone.core.domain.holiday

import com.neteinstein.donaclone.core.model.HolidayCalendar
import java.time.LocalDate
import java.time.Month

/** One day off, and what it's called. */
data class PublicHoliday(
    val date: LocalDate,
    val name: String,
)

/**
 * Public holidays, worked out on the phone: the fixed dates are listed here and the movable ones
 * follow Easter, so there's nothing to download and nothing to keep up to date year by year. A
 * holiday the law adds or drops in future does need a change here.
 */
object PublicHolidays {
    /**
     * [calendar]'s holidays in [year], in date order. [includeOptional] adds the days that
     * aren't official but are widely given (see [HolidayCalendar]).
     */
    fun of(
        calendar: HolidayCalendar,
        year: Int,
        includeOptional: Boolean = false,
    ): List<PublicHoliday> =
        when (calendar) {
            HolidayCalendar.PORTUGAL -> portugal(year, includeOptional)
        }.sortedBy { it.date }

    /** The first of [calendar]'s holidays on or after [from]. */
    fun next(
        calendar: HolidayCalendar,
        from: LocalDate,
        includeOptional: Boolean = false,
    ): PublicHoliday =
        (of(calendar, from.year, includeOptional) + of(calendar, from.year + 1, includeOptional)).first { it.date >= from }

    /**
     * Easter Sunday in [year] of the Gregorian calendar (the "anonymous" algorithm, as given by
     * Meeus). Good Friday, Corpus Christi and Carnival are counted from it.
     */
    fun easterSunday(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(year, month, day)
    }

    /**
     * The thirteen holidays every employer in Portugal has to give (Código do Trabalho, art.
     * 234), as they have stood since 2016. Carnival Tuesday is the optional one: not a holiday
     * in law, but the state and most companies give it. Each town's own holiday isn't here, as
     * it differs from one town to the next.
     */
    private fun portugal(
        year: Int,
        includeOptional: Boolean,
    ): List<PublicHoliday> {
        val easter = easterSunday(year)
        return buildList {
            add(PublicHoliday(LocalDate.of(year, Month.JANUARY, 1), "New Year's Day"))
            if (includeOptional) add(PublicHoliday(easter.minusDays(CARNIVAL_BEFORE_EASTER), "Carnival Tuesday"))
            add(PublicHoliday(easter.minusDays(2), "Good Friday"))
            add(PublicHoliday(easter, "Easter Sunday"))
            add(PublicHoliday(LocalDate.of(year, Month.APRIL, 25), "Freedom Day"))
            add(PublicHoliday(LocalDate.of(year, Month.MAY, 1), "Labour Day"))
            add(PublicHoliday(easter.plusDays(CORPUS_CHRISTI_AFTER_EASTER), "Corpus Christi"))
            add(PublicHoliday(LocalDate.of(year, Month.JUNE, 10), "Portugal Day"))
            add(PublicHoliday(LocalDate.of(year, Month.AUGUST, 15), "Assumption of Mary"))
            add(PublicHoliday(LocalDate.of(year, Month.OCTOBER, 5), "Republic Day"))
            add(PublicHoliday(LocalDate.of(year, Month.NOVEMBER, 1), "All Saints' Day"))
            add(PublicHoliday(LocalDate.of(year, Month.DECEMBER, 1), "Restoration of Independence"))
            add(PublicHoliday(LocalDate.of(year, Month.DECEMBER, 8), "Immaculate Conception"))
            add(PublicHoliday(LocalDate.of(year, Month.DECEMBER, 25), "Christmas Day"))
        }
    }

    private const val CARNIVAL_BEFORE_EASTER = 47L
    private const val CORPUS_CHRISTI_AFTER_EASTER = 60L
}
