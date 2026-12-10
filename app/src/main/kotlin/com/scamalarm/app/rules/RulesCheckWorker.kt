package com.scamalarm.app.rules

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.scamalarm.core.RuleUpdater
import java.util.concurrent.TimeUnit

/** Checks for new rules every [RuleUpdater.CHECK_INTERVAL_HOURS] hours, only with a network. */
class RulesCheckWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        Rules.init(applicationContext)
        // On failure Rules keeps what it has and the next period tries again, so never retry early.
        Rules.check()
        return Result.success()
    }

    companion object {
        private const val NAME = "rules-check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RulesCheckWorker>(RuleUpdater.CHECK_INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
