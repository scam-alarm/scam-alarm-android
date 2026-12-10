package com.scamalarm.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** A found scam (spec, Tech tab: Alert). Stays on the phone; the preview is the first 80 characters. */
@Entity(tableName = "alert", indices = [Index(value = ["fingerprint"], unique = true), Index("createdAt")])
data class AlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val packageName: String,
    val appLabel: String,
    val sender: String,
    val preview: String,
    val score: Int,
    /** "MEDIUM" or "HIGH". */
    val level: String,
    /** Category and check ids, comma separated, heaviest first. */
    val reasons: String,
    /** Web link domains, comma separated. */
    val linkDomains: String,
    val rulesVersion: Long,
    /** Guardian alerts come in step 7. */
    val guardianStatus: String = "none",
    val fingerprint: String,
    val maybeCutOff: Boolean,
)

/** Fingerprints of messages already checked; purged after 3 days. */
@Entity(tableName = "seen_message")
data class SeenMessage(@PrimaryKey val fingerprint: String, val seenAt: Long)

@Entity(tableName = "trusted_sender", indices = [Index(value = ["packageName", "senderKey"], unique = true)])
data class TrustedSender(@PrimaryKey(autoGenerate = true) val id: Long = 0, val packageName: String, val senderKey: String, val addedAt: Long)

/** Registrable domain, lower case. Not used by the scorer yet (needs a scoring change with tests). */
@Entity(tableName = "trusted_domain")
data class TrustedDomain(@PrimaryKey val domain: String, val addedAt: Long)

/**
 * When each app last showed a message (checked or hidden). Covered apps uses it to spot an app
 * that has gone quiet for about 2 weeks ("Notifications off?"). No message content.
 */
@Entity(tableName = "app_seen")
data class AppSeen(@PrimaryKey val packageName: String, val firstSeenAt: Long, val lastSeenAt: Long)

/** Messages checked and hidden per app per report week (week starts Sunday 18:00 local). */
@Entity(tableName = "weekly_count", primaryKeys = ["weekStart", "packageName"])
data class WeeklyCount(val weekStart: Long, val packageName: String, val checked: Int = 0, val hidden: Int = 0)

@Dao
interface PipelineDao {
    /** Returns -1 when the fingerprint is already there. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertSeen(seen: SeenMessage): Long

    @Query("SELECT EXISTS(SELECT 1 FROM trusted_sender WHERE packageName = :packageName AND senderKey = :senderKey)")
    fun isTrustedSender(packageName: String, senderKey: String): Boolean

    @Query("INSERT OR IGNORE INTO weekly_count (weekStart, packageName, checked, hidden) VALUES (:weekStart, :packageName, 0, 0)")
    fun ensureWeek(weekStart: Long, packageName: String)

    @Query("UPDATE weekly_count SET checked = checked + 1 WHERE weekStart = :weekStart AND packageName = :packageName")
    fun addChecked(weekStart: Long, packageName: String)

    @Query("UPDATE weekly_count SET hidden = hidden + 1 WHERE weekStart = :weekStart AND packageName = :packageName")
    fun addHidden(weekStart: Long, packageName: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insertAlert(alert: AlertEntity): Long

    @Query("INSERT OR IGNORE INTO app_seen (packageName, firstSeenAt, lastSeenAt) VALUES (:packageName, :at, :at)")
    fun ensureAppSeen(packageName: String, at: Long)

    @Query("UPDATE app_seen SET lastSeenAt = MAX(lastSeenAt, :at) WHERE packageName = :packageName")
    fun touchAppSeen(packageName: String, at: Long)

    @Query("SELECT id FROM alert WHERE fingerprint = :fingerprint")
    fun alertId(fingerprint: String): Long?

    @Query("DELETE FROM seen_message WHERE seenAt < :before")
    fun deleteSeenBefore(before: Long): Int

    @Query("DELETE FROM alert WHERE createdAt < :before")
    fun deleteAlertsBefore(before: Long): Int
}

@Dao
interface ReadDao {
    @Query("SELECT * FROM alert ORDER BY createdAt DESC")
    fun alerts(): Flow<List<AlertEntity>>

    @Query("SELECT COUNT(*) FROM alert WHERE createdAt >= :since")
    fun foundSince(since: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(checked), 0) FROM weekly_count WHERE weekStart = :weekStart")
    fun checkedInWeek(weekStart: Long): Flow<Int>

    @Query("SELECT * FROM weekly_count WHERE weekStart = :weekStart ORDER BY packageName")
    fun week(weekStart: Long): List<WeeklyCount>

    @Query("SELECT * FROM alert WHERE id = :id")
    fun alert(id: Long): Flow<AlertEntity?>

    @Query("SELECT * FROM app_seen")
    fun appsSeen(): Flow<List<AppSeen>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun addTrustedSender(sender: TrustedSender): Long

    @Query("DELETE FROM trusted_sender WHERE packageName = :packageName AND senderKey = :senderKey")
    fun removeTrustedSender(packageName: String, senderKey: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM trusted_sender WHERE packageName = :packageName AND senderKey = :senderKey)")
    fun isTrusted(packageName: String, senderKey: String): Flow<Boolean>
}

@Database(
    entities = [AlertEntity::class, SeenMessage::class, TrustedSender::class, TrustedDomain::class, WeeklyCount::class, AppSeen::class],
    version = 2,
    exportSchema = false,
)
abstract class ScamAlarmDatabase : RoomDatabase() {
    abstract fun pipeline(): PipelineDao
    abstract fun read(): ReadDao

    companion object {
        /** No cloud backup: android:allowBackup is false in the manifest. */
        fun open(context: Context, name: String = "scam-alarm.db"): ScamAlarmDatabase =
            Room.databaseBuilder(context, ScamAlarmDatabase::class.java, name).addMigrations(MIGRATION_1_2).build()

        /** Step 6: app_seen, for Covered apps. Keeps everything already stored. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `app_seen` (`packageName` TEXT NOT NULL, `firstSeenAt` INTEGER NOT NULL, `lastSeenAt` INTEGER NOT NULL, PRIMARY KEY(`packageName`))")
            }
        }
    }
}
