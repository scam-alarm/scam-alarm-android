package com.scamalarm.app.ui.shell

import com.scamalarm.app.data.AlertEntity
import com.scamalarm.app.ui.components.Risk
import com.scamalarm.app.ui.components.SourceApp
import com.scamalarm.core.ReportWeek
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** Plain JVM test: History sections and time labels. */
class HistoryDataTest {
    private val zone = ZoneId.of("Europe/London")
    private val now = Instant.parse("2026-12-10T15:00:00Z") // Thu
    private val week = ReportWeek.start(now, zone).toEpochMilli()
    private val lastWeek = ReportWeek.previousStart(now, zone).toEpochMilli()

    private fun alert(at: String, pkg: String, level: String) = AlertEntity(
        createdAt = Instant.parse(at).toEpochMilli(), packageName = pkg, appLabel = "Label", sender = "s", preview = "p",
        score = 90, level = level, reasons = "", linkDomains = "", rulesVersion = 3, fingerprint = at, maybeCutOff = false,
    )

    @Test fun sections_times_and_apps() {
        val items = HistoryData.items(
            listOf(
                alert("2026-12-03T10:00:00Z", "com.facebook.orca", "MEDIUM"),
                alert("2026-12-10T14:32:00Z", "com.whatsapp", "HIGH"),
                alert("2026-12-08T09:10:00Z", "com.google.android.apps.messaging", "HIGH"),
                alert("2026-11-20T09:10:00Z", "com.example.bank", "MEDIUM"),
            ),
            now.toEpochMilli(), week, lastWeek, zone,
        )
        assertEquals(listOf("Today 14:32", "Tue 09:10", "Thu 3 Dec", "Fri 20 Nov"), items.map { it.time })
        assertEquals(listOf("This week", "This week", "Last week", "Earlier"), items.map { it.section })
        assertEquals(listOf(SourceApp.WhatsApp, SourceApp.Sms, SourceApp.Messenger, SourceApp.Other), items.map { it.app })
        assertEquals(listOf(Risk.High, Risk.High, Risk.Medium, Risk.Medium), items.map { it.risk })
    }
}
