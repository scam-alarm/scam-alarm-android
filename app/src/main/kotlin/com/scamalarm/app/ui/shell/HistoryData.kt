package com.scamalarm.app.ui.shell

import com.scamalarm.app.data.AlertEntity
import com.scamalarm.app.ui.components.Risk
import com.scamalarm.app.ui.components.SourceApp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Turns stored finds into History rows: sections by report week, times as the canvas shows them. */
object HistoryData {
    private val TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)
    private val DAY_TIME = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.UK)
    private val DAY_DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK)

    fun items(alerts: List<AlertEntity>, now: Long, weekStart: Long, lastWeekStart: Long, zone: ZoneId = ZoneId.systemDefault()): List<HistoryItem> {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return alerts.sortedByDescending { it.createdAt }.map { a ->
            HistoryItem(
                id = a.id,
                app = SourceApp.of(a.packageName),
                appLabel = a.appLabel,
                preview = a.preview,
                time = time(a.createdAt, today, zone),
                risk = if (a.level == "HIGH") Risk.High else Risk.Medium,
                section = when {
                    a.createdAt >= weekStart -> "This week"
                    a.createdAt >= lastWeekStart -> "Last week"
                    else -> "Earlier"
                },
            )
        }
    }

    /** "Today 14:32", "Tue 09:10" within 6 days, else "Thu 3 Dec". */
    fun time(at: Long, today: LocalDate, zone: ZoneId): String {
        val t = Instant.ofEpochMilli(at).atZone(zone)
        val days = today.toEpochDay() - t.toLocalDate().toEpochDay()
        return when {
            days == 0L -> "Today " + TIME.format(t)
            days in 1..6 -> DAY_TIME.format(t)
            else -> DAY_DATE.format(t)
        }
    }
}
