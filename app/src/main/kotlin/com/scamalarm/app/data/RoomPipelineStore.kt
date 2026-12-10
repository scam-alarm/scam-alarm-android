package com.scamalarm.app.data

import com.scamalarm.core.FoundScam
import com.scamalarm.core.PipelineStore
import java.util.concurrent.TimeUnit

/** The core pipeline's storage, in Room. Called off the main thread. */
class RoomPipelineStore(
    private val db: ScamAlarmDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val appLabel: (packageName: String) -> String,
) : PipelineStore {
    private val dao = db.pipeline()

    override fun markSeen(fingerprint: String, at: Long): Boolean = dao.insertSeen(SeenMessage(fingerprint, at)) != -1L

    override fun isTrustedSender(packageName: String, sender: String): Boolean =
        dao.isTrustedSender(packageName, senderKey(sender))

    override fun countChecked(weekStart: Long, packageName: String) = db.runInTransaction {
        dao.ensureWeek(weekStart, packageName); dao.addChecked(weekStart, packageName); seen(packageName)
    }

    override fun countHidden(weekStart: Long, packageName: String) = db.runInTransaction {
        dao.ensureWeek(weekStart, packageName); dao.addHidden(weekStart, packageName); seen(packageName)
    }

    private fun seen(packageName: String) {
        val now = clock()
        dao.ensureAppSeen(packageName, now); dao.touchAppSeen(packageName, now)
    }

    /** The id of the History row for a find, for the warning's Why? button. */
    fun alertId(fingerprint: String): Long? = dao.alertId(fingerprint)

    override fun saveFound(scam: FoundScam) {
        dao.insertAlert(
            AlertEntity(
                createdAt = scam.createdAt,
                packageName = scam.packageName,
                appLabel = appLabel(scam.packageName),
                sender = scam.sender,
                preview = scam.preview,
                score = scam.score,
                level = scam.level.name,
                reasons = scam.reasons.joinToString(","),
                linkDomains = scam.linkDomains.joinToString(","),
                rulesVersion = scam.rulesVersion,
                fingerprint = scam.fingerprint,
                maybeCutOff = scam.maybeCutOff,
            ),
        )
    }

    /** Removes old fingerprints (3 days) and old finds (30 days, Jon 10 Dec 2026). */
    fun purge(now: Long) {
        dao.deleteSeenBefore(now - TimeUnit.DAYS.toMillis(SEEN_DAYS))
        dao.deleteAlertsBefore(now - TimeUnit.DAYS.toMillis(KEEP_FOUND_DAYS))
    }

    companion object {
        const val SEEN_DAYS = 3L
        const val KEEP_FOUND_DAYS = 30L

        /** Same sender however the app spaces or capitalises it. */
        fun senderKey(sender: String): String = sender.trim().lowercase().replace(Regex("""\s+"""), " ")
    }
}
