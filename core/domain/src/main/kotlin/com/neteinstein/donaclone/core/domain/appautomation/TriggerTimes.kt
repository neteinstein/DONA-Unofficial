package com.neteinstein.donaclone.core.domain.appautomation

import com.neteinstein.donaclone.core.domain.sun.SunCalculator
import com.neteinstein.donaclone.core.model.AppTrigger
import com.neteinstein.donaclone.core.model.TimeOfDay
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** When the triggers that go off at a time of day (sunrise/sunset, the clock) go off next. */
object TriggerTimes {
    /**
     * The first time after [afterMillis] that [trigger] goes off, as epoch millis, or null for a
     * trigger that isn't set by the time (location, Wi-Fi) or a sun event that doesn't happen
     * there within a year. Clock times are read in [zone].
     */
    fun next(
        trigger: AppTrigger,
        afterMillis: Long,
        zone: ZoneId,
    ): Long? =
        when (trigger) {
            is AppTrigger.Sun -> SunCalculator.next(trigger.event, trigger.location, trigger.offsetMinutes, afterMillis)
            is AppTrigger.Time -> nextClockTime(trigger.time, trigger.days, afterMillis, zone)
            is AppTrigger.Location, is AppTrigger.Wifi -> null
        }

    /**
     * The first [time] on one of [days] (any day when empty) strictly after [afterMillis]. On the
     * night the clocks go forward, a time inside the skipped hour happens an hour later; on the
     * night they go back, a time that happens twice goes off the first time.
     */
    fun nextClockTime(
        time: TimeOfDay,
        days: Set<DayOfWeek>,
        afterMillis: Long,
        zone: ZoneId,
    ): Long {
        val startDate = Instant.ofEpochMilli(afterMillis).atZone(zone).toLocalDate()
        val localTime = LocalTime.of(time.hour, time.minute)
        // Eight days covers "today, but that time has passed" plus a full week.
        for (dayOffset in 0L..7L) {
            val date = startDate.plusDays(dayOffset)
            if (days.isNotEmpty() && date.dayOfWeek !in days) continue
            val at = ZonedDateTime.of(date, localTime, zone).toInstant().toEpochMilli()
            if (at > afterMillis) return at
        }
        error("No $time on $days within a week")
    }
}
