package com.neteinstein.donaclone.core.model

/**
 * Where a shutter really stops at either end. Some blinds are limited so they never close or
 * open all the way, to spare their mechanism, and the hub reports where they actually stop (5%
 * rather than 0%, say). The app learns these from use ([learnedFrom]) and shows a position at or
 * past a limit as that end ([shownPercentage]), so a limited blind that has closed as far as it
 * goes still reads "Closed".
 */
data class ShutterLimits(
    /** The position the shutter stops at when sent fully closed. */
    val closedAt: Int = FULLY_CLOSED_PERCENTAGE,
    /** The position the shutter stops at when sent fully open. */
    val openAt: Int = FULLY_OPEN_PERCENTAGE,
) {
    /** [reportedPercentage], a position the hub reported, as the app shows it: at or past
     * [closedAt] is fully closed, at or past [openAt] fully open, and anything between is shown
     * as reported. */
    fun shownPercentage(reportedPercentage: Int): Int =
        when {
            reportedPercentage <= closedAt -> FULLY_CLOSED_PERCENTAGE
            reportedPercentage >= openAt -> FULLY_OPEN_PERCENTAGE
            else -> reportedPercentage
        }

    /**
     * These limits, corrected by the hub reporting [reportedPercentage] for a shutter the app sent
     * to [sentTo]. Only a trip to an end teaches anything, and only a stop within
     * [MAX_SHUTTER_LIMIT_INSET] of that end: one further away is taken as a stop part-way (a wall
     * switch, an obstacle), not a limit. The latest such stop wins, so a limit learned from a
     * stop part-way is put right by the next full close or open.
     */
    fun learnedFrom(
        sentTo: Int,
        reportedPercentage: Int,
    ): ShutterLimits =
        when {
            sentTo == FULLY_CLOSED_PERCENTAGE && reportedPercentage in FULLY_CLOSED_PERCENTAGE..MAX_SHUTTER_LIMIT_INSET ->
                copy(closedAt = reportedPercentage)
            sentTo == FULLY_OPEN_PERCENTAGE && reportedPercentage in (FULLY_OPEN_PERCENTAGE - MAX_SHUTTER_LIMIT_INSET)..FULLY_OPEN_PERCENTAGE ->
                copy(openAt = reportedPercentage)
            else -> this
        }
}

/** How far short of an end a limited shutter is taken to stop, at most, in percentage points. */
const val MAX_SHUTTER_LIMIT_INSET = 20

private const val FULLY_CLOSED_PERCENTAGE = 0
private const val FULLY_OPEN_PERCENTAGE = 100
