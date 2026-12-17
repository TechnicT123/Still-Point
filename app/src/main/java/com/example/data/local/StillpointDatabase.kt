package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AppGroupEntity::class,
        AppRuleEntity::class,
        BlockedWebsiteEntity::class,
        DailyStatEntity::class,
        AppDailyStatEntity::class,
        SessionLogEntity::class,
        BlockingScheduleEntity::class,
        FocusPresetEntity::class
    ],
    version = 11,
    exportSchema = false
)
abstract class StillpointDatabase : RoomDatabase() {
    abstract fun stillpointDao(): StillpointDao

    companion object {
        @Volatile
        private var INSTANCE: StillpointDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS blocking_schedules (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        startMinutesOfDay INTEGER NOT NULL,
                        endMinutesOfDay INTEGER NOT NULL,
                        daysOfWeekMask INTEGER NOT NULL,
                        targetPackagesCsv TEXT NOT NULL,
                        targetGroupIdsCsv TEXT NOT NULL,
                        targetDomainsCsv TEXT NOT NULL,
                        isEnabled INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN groupId INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN isManuallyBlocked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN minutesUsedToday INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_blocked_websites_groupId ON blocked_websites(groupId)")
                db.execSQL("ALTER TABLE blocking_schedules ADD COLUMN mode TEXT NOT NULL DEFAULT 'FULL_BLOCK'")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN individualLimitMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN mindfulPauseSeconds INTEGER NOT NULL DEFAULT 10")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN maxDailyOpens INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN opensToday INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN pausesCompletedToday INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN pausesResistedToday INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS focus_presets (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        timerMode TEXT NOT NULL,
                        durationMinutes INTEGER NOT NULL,
                        pomodoroWorkMinutes INTEGER NOT NULL,
                        pomodoroBreakMinutes INTEGER NOT NULL,
                        pomodoroCycles INTEGER NOT NULL,
                        targetGroupIdsCsv TEXT NOT NULL,
                        targetPackagesCsv TEXT NOT NULL,
                        targetDomainsCsv TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE blocking_schedules ADD COLUMN dayRulesJson TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_rules ADD COLUMN mindfulPauseEnabled INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN mindfulPauseEnabled INTEGER NOT NULL DEFAULT 1")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_groups ADD COLUMN grayscaleEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN grayscaleEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN grayscaleEnabled INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_groups ADD COLUMN lockAfterDailyGoal INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN grayscaleExemptFromGroup INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_groups ADD COLUMN fixedSessionMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE app_groups ADD COLUMN reopenCooldownMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN fixedSessionMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN reopenCooldownMinutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN reopenCooldownUntilMillis INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_groups ADD COLUMN reopenCooldownSeconds INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE app_groups SET reopenCooldownSeconds = reopenCooldownMinutes * 60 WHERE reopenCooldownMinutes > 0")
                db.execSQL("ALTER TABLE app_rules ADD COLUMN reopenCooldownSeconds INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE app_rules SET reopenCooldownSeconds = reopenCooldownMinutes * 60 WHERE reopenCooldownMinutes > 0")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN reopenCooldownSeconds INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN reopenCooldownUntilMillis INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): StillpointDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StillpointDatabase::class.java,
                    "stillpoint_db"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
