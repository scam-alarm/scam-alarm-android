package com.scamalarm.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters

/**
 * The report week: the 7 days up to Sunday 18:00, phone's local time (spec, Tech tab).
 * A week starts at Sunday 18:00 and the weekly summary goes out when the next one starts.
 */
object ReportWeek {
    private val BOUNDARY_DAY = DayOfWeek.SUNDAY
    private val BOUNDARY_TIME = LocalTime.of(18, 0)

    /** Start of the week [now] falls in. */
    fun start(now: Instant, zone: ZoneId): Instant {
        val local = now.atZone(zone)
        var start = local.with(TemporalAdjusters.previousOrSame(BOUNDARY_DAY)).with(BOUNDARY_TIME)
        if (start.isAfter(local)) start = start.minusWeeks(1)
        return start.toInstant()
    }

    /** Start of the week before the one [now] falls in. */
    fun previousStart(now: Instant, zone: ZoneId): Instant =
        ZonedDateTime.ofInstant(start(now, zone), zone).minusWeeks(1).toInstant()
}
