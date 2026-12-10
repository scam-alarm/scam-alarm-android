package com.scamalarm.app.data

import android.database.sqlite.SQLiteDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Phones that ran step 4 or 5 keep their finds when the app updates to step 6. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MigrationTest {
    @Test fun version_1_database_opens_with_its_finds_kept() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        // The tables exactly as step 4's Room wrote them (version 1).
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name).apply { parentFile?.mkdirs() }, null).use { db ->
            for (sql in V1) db.execSQL(sql)
            db.execSQL("INSERT INTO alert (createdAt, packageName, appLabel, sender, preview, score, level, reasons, linkDomains, rulesVersion, guardianStatus, fingerprint, maybeCutOff) VALUES (5, 'com.whatsapp', 'WhatsApp', 'Bob', 'Hi Mum', 80, 'HIGH', 'new_number_family', '', 3, 'none', 'fp', 0)")
            db.version = 1
        }
        val room = ScamAlarmDatabase.open(context, name)
        try {
            assertEquals(listOf("Hi Mum"), room.read().alerts().first().map { it.preview })
            assertEquals(emptyList<AppSeen>(), room.read().appsSeen().first())
        } finally {
            room.close()
        }
    }

    private val V1 = listOf(
        "CREATE TABLE IF NOT EXISTS `alert` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `createdAt` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `appLabel` TEXT NOT NULL, `sender` TEXT NOT NULL, `preview` TEXT NOT NULL, `score` INTEGER NOT NULL, `level` TEXT NOT NULL, `reasons` TEXT NOT NULL, `linkDomains` TEXT NOT NULL, `rulesVersion` INTEGER NOT NULL, `guardianStatus` TEXT NOT NULL, `fingerprint` TEXT NOT NULL, `maybeCutOff` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_alert_fingerprint` ON `alert` (`fingerprint`)",
        "CREATE INDEX IF NOT EXISTS `index_alert_createdAt` ON `alert` (`createdAt`)",
        "CREATE TABLE IF NOT EXISTS `seen_message` (`fingerprint` TEXT NOT NULL, `seenAt` INTEGER NOT NULL, PRIMARY KEY(`fingerprint`))",
        "CREATE TABLE IF NOT EXISTS `trusted_sender` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `packageName` TEXT NOT NULL, `senderKey` TEXT NOT NULL, `addedAt` INTEGER NOT NULL)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_trusted_sender_packageName_senderKey` ON `trusted_sender` (`packageName`, `senderKey`)",
        "CREATE TABLE IF NOT EXISTS `trusted_domain` (`domain` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`domain`))",
        "CREATE TABLE IF NOT EXISTS `weekly_count` (`weekStart` INTEGER NOT NULL, `packageName` TEXT NOT NULL, `checked` INTEGER NOT NULL, `hidden` INTEGER NOT NULL, PRIMARY KEY(`weekStart`, `packageName`))",
        "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)",
        "INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'e78b5b18d0b6596596d72c17b061202b')",
    )
}
