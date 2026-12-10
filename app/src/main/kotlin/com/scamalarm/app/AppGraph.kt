package com.scamalarm.app

import android.content.Context
import android.content.pm.PackageManager
import com.scamalarm.app.data.RoomPipelineStore
import com.scamalarm.app.data.ScamAlarmDatabase
import com.scamalarm.app.rules.Rules
import com.scamalarm.app.settings.AppSettings
import com.scamalarm.core.MessagePipeline
import com.scamalarm.core.ReportWeek
import java.time.Instant
import java.time.ZoneId

/** The app's long-lived objects, made once. */
class AppGraph private constructor(context: Context) {
    val db: ScamAlarmDatabase = ScamAlarmDatabase.open(context)
    val settings = AppSettings(context)
    private val pm: PackageManager = context.packageManager
    val store = RoomPipelineStore(db, appLabel = { pkg -> appLabel(pm, pkg) })
    val pipeline = MessagePipeline(
        scorer = { Rules.scorer },
        rulesVersion = { Rules.current.version },
        store = store,
        weekStart = { now -> weekStart(now) },
    )

    companion object {
        @Volatile private var instance: AppGraph? = null

        fun from(context: Context): AppGraph = instance ?: synchronized(this) {
            instance ?: run {
                Rules.init(context.applicationContext)
                AppGraph(context.applicationContext).also { instance = it }
            }
        }

        fun weekStart(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
            ReportWeek.start(Instant.ofEpochMilli(now), zone).toEpochMilli()

        fun appLabel(pm: PackageManager, pkg: String): String = try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            pkg
        }
    }
}
