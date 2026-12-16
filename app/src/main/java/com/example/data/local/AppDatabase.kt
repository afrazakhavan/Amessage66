package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SmsEntity::class,
        SenderRuleEntity::class,
        FavoriteSenderEntity::class,
        SenderSimPreferenceEntity::class,
        SpamReportEntity::class,
        ScheduledSmsEntity::class
    ],
    version = 14,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun smsDao(): SmsDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        private val EXPECTED_SMS_INDICES = setOf(
            "index_sms_messages_isDeleted_isAd_timestamp",
            "index_sms_messages_isDeleted_isAd_categoryName_timestamp",
            "index_sms_messages_normalizedSender_timestamp",
            "index_sms_messages_normalizedSender_isDeleted_timestamp",
            "index_sms_messages_normalizedSender_isDeleted_isAd_isRead_isOutgoing",
            "index_sms_messages_isDeleted_isAd_isPinned_timestamp",
            "index_sms_messages_isDeleted_isSuspicious_timestamp",
            "index_sms_messages_isDeleted_isArchived_isAd_timestamp",
            "index_sms_messages_isDeleted_isArchived_isAd_normalizedSender_timestamp",
            "index_sms_messages_isDeleted_isAd_normalizedSender_adMarkedAt_timestamp",
            "index_sms_messages_deviceSmsId_isMms"
        )

        private fun reconcileSmsSchemaToV7(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `sms_messages` (" +
                    "`id` TEXT NOT NULL PRIMARY KEY, " +
                    "`deviceSmsId` INTEGER, " +
                    "`sender` TEXT NOT NULL, " +
                    "`normalizedSender` TEXT NOT NULL, " +
                    "`contactName` TEXT, " +
                    "`isContact` INTEGER NOT NULL DEFAULT 0, " +
                    "`body` TEXT NOT NULL, " +
                    "`timestamp` INTEGER NOT NULL, " +
                    "`isAd` INTEGER NOT NULL, " +
                    "`categoryName` TEXT NOT NULL, " +
                    "`confidence` INTEGER NOT NULL, " +
                    "`adScore` INTEGER NOT NULL, " +
                    "`sourceName` TEXT NOT NULL, " +
                    "`triggersJoined` TEXT NOT NULL, " +
                    "`reasonFa` TEXT NOT NULL, " +
                    "`extractedOtp` TEXT, " +
                    "`needsAiReview` INTEGER NOT NULL, " +
                    "`userCorrected` INTEGER NOT NULL DEFAULT 0, " +
                    "`isRead` INTEGER NOT NULL DEFAULT 0, " +
                    "`isOutgoing` INTEGER NOT NULL DEFAULT 0, " +
                    "`deliveryStatus` TEXT NOT NULL DEFAULT '', " +
                    "`isPinned` INTEGER NOT NULL DEFAULT 0, " +
                    "`groupId` TEXT, " +
                    "`groupName` TEXT, " +
                    "`noteText` TEXT, " +
                    "`isChatPinned` INTEGER NOT NULL DEFAULT 0, " +
                    "`isDeleted` INTEGER NOT NULL DEFAULT 0, " +
                    "`deletedAt` INTEGER, " +
                    "`bankNameFa` TEXT, " +
                    "`billTypeFa` TEXT, " +
                    "`isSuspicious` INTEGER NOT NULL DEFAULT 0, " +
                    "`scamWarningFa` TEXT)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `sender_rules` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`value` TEXT NOT NULL, " +
                    "`normalizedValue` TEXT NOT NULL, " +
                    "`ruleTypeName` TEXT NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `favorite_senders` (" +
                    "`normalizedSender` TEXT NOT NULL PRIMARY KEY, " +
                    "`senderAddress` TEXT NOT NULL, " +
                    "`displayTitle` TEXT NOT NULL, " +
                    "`addedAt` INTEGER NOT NULL)"
            )

            val existingColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`sms_messages`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) {
                        existingColumns.add(cursor.getString(nameIdx))
                    }
                }
            }

            if ("deviceSmsId" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `deviceSmsId` INTEGER")
            }
            if ("contactName" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `contactName` TEXT")
            }
            if ("isContact" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isContact` INTEGER NOT NULL DEFAULT 0")
            }
            if ("extractedOtp" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `extractedOtp` TEXT")
            }
            if ("needsAiReview" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `needsAiReview` INTEGER NOT NULL DEFAULT 0")
            }
            if ("userCorrected" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `userCorrected` INTEGER NOT NULL DEFAULT 0")
            }
            if ("isRead" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isRead` INTEGER NOT NULL DEFAULT 0")
            }
            if ("isOutgoing" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isOutgoing` INTEGER NOT NULL DEFAULT 0")
            }
            if ("deliveryStatus" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `deliveryStatus` TEXT NOT NULL DEFAULT ''")
            }
            if ("isPinned" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isPinned` INTEGER NOT NULL DEFAULT 0")
            }
            if ("groupId" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `groupId` TEXT")
            }
            if ("groupName" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `groupName` TEXT")
            }
            if ("noteText" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `noteText` TEXT")
            }
            if ("isChatPinned" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isChatPinned` INTEGER NOT NULL DEFAULT 0")
            }
            if ("isDeleted" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isDeleted` INTEGER NOT NULL DEFAULT 0")
            }
            if ("deletedAt" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `deletedAt` INTEGER")
            }
            if ("bankNameFa" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `bankNameFa` TEXT")
            }
            if ("billTypeFa" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `billTypeFa` TEXT")
            }
            if ("isSuspicious" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isSuspicious` INTEGER NOT NULL DEFAULT 0")
            }
            if ("scamWarningFa" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `scamWarningFa` TEXT")
            }

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `sender_sim_prefs` (" +
                    "`normalizedSender` TEXT NOT NULL PRIMARY KEY, " +
                    "`simSlot` INTEGER NOT NULL)"
            )

            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `spam_reports` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`messageId` TEXT NOT NULL, " +
                    "`sender` TEXT NOT NULL, " +
                    "`normalizedSender` TEXT NOT NULL, " +
                    "`sampleBody` TEXT NOT NULL, " +
                    "`originalCategory` TEXT NOT NULL, " +
                    "`reportReasonFa` TEXT NOT NULL, " +
                    "`syncStatus` TEXT NOT NULL, " +
                    "`serverResponseCode` INTEGER, " +
                    "`lastError` TEXT, " +
                    "`attemptCount` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`syncedAt` INTEGER)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_spam_reports_syncStatus_createdAt` ON `spam_reports` (`syncStatus`, `createdAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_spam_reports_normalizedSender` ON `spam_reports` (`normalizedSender`)")

            // Drop any legacy indices so Room's TableInfo index validation never fails on upgrade.
            val existingIndices = mutableListOf<String>()
            db.query(
                "SELECT `name` FROM `sqlite_master` WHERE `type` = 'index' AND `tbl_name` = 'sms_messages' AND `name` NOT LIKE 'sqlite_%'"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    cursor.getString(0)?.let { existingIndices.add(it) }
                }
            }
            for (indexName in existingIndices) {
                if (indexName !in EXPECTED_SMS_INDICES) {
                    db.execSQL("DROP INDEX IF EXISTS `$indexName`")
                }
            }

            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_isDeleted_isAd_timestamp` ON `sms_messages` (`isDeleted`, `isAd`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_isDeleted_isAd_categoryName_timestamp` ON `sms_messages` (`isDeleted`, `isAd`, `categoryName`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_normalizedSender_timestamp` ON `sms_messages` (`normalizedSender`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_normalizedSender_isDeleted_timestamp` ON `sms_messages` (`normalizedSender`, `isDeleted`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_normalizedSender_isDeleted_isAd_isRead_isOutgoing` ON `sms_messages` (`normalizedSender`, `isDeleted`, `isAd`, `isRead`, `isOutgoing`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_isDeleted_isAd_isPinned_timestamp` ON `sms_messages` (`isDeleted`, `isAd`, `isPinned`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_isDeleted_isSuspicious_timestamp` ON `sms_messages` (`isDeleted`, `isSuspicious`, `timestamp`)")
        }

        private fun reconcileSmsSchemaToV8(db: SupportSQLiteDatabase) {
            reconcileSmsSchemaToV7(db)
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `scheduled_sms` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`recipientsJoined` TEXT NOT NULL, " +
                    "`normalizedSender` TEXT NOT NULL, " +
                    "`displayTitle` TEXT NOT NULL, " +
                    "`groupName` TEXT, " +
                    "`isGroup` INTEGER NOT NULL, " +
                    "`body` TEXT NOT NULL, " +
                    "`simSlot` INTEGER NOT NULL, " +
                    "`scheduledAt` INTEGER NOT NULL, " +
                    "`createdAt` INTEGER NOT NULL, " +
                    "`status` TEXT NOT NULL, " +
                    "`errorMessage` TEXT, " +
                    "`sentAt` INTEGER)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_sms_status_scheduledAt` ON `scheduled_sms` (`status`, `scheduledAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_sms_normalizedSender_status_scheduledAt` ON `scheduled_sms` (`normalizedSender`, `status`, `scheduledAt`)")
        }

        private fun reconcileSmsSchemaToV9(db: SupportSQLiteDatabase) {
            reconcileSmsSchemaToV8(db)
            val existingColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`sms_messages`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) {
                        existingColumns.add(cursor.getString(nameIdx))
                    }
                }
            }
            if ("isMms" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isMms` INTEGER NOT NULL DEFAULT 0")
            }
            if ("mmsSubject" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `mmsSubject` TEXT")
            }
            if ("attachmentUri" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `attachmentUri` TEXT")
            }
            if ("attachmentMimeType" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `attachmentMimeType` TEXT")
            }
            if ("attachmentName" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `attachmentName` TEXT")
            }
        }

        private fun reconcileSmsSchemaToV10(db: SupportSQLiteDatabase) {
            reconcileSmsSchemaToV9(db)
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_normalizedSender_isDeleted_timestamp` ON `sms_messages` (`normalizedSender`, `isDeleted`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_normalizedSender_isDeleted_isAd_isRead_isOutgoing` ON `sms_messages` (`normalizedSender`, `isDeleted`, `isAd`, `isRead`, `isOutgoing`)")
        }

        private fun reconcileSmsSchemaToV11(db: SupportSQLiteDatabase) {
            reconcileSmsSchemaToV10(db)
            val existingColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`sms_messages`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) {
                        existingColumns.add(cursor.getString(nameIdx))
                    }
                }
            }
            if ("isArchived" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isArchived` INTEGER NOT NULL DEFAULT 0")
            }
            if ("archivedAt" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `archivedAt` INTEGER")
            }
            if ("noteTagColor" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `noteTagColor` TEXT")
            }
            if ("simSlot" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `simSlot` INTEGER NOT NULL DEFAULT 0")
            }
            if ("carrierNameFa" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `carrierNameFa` TEXT")
            }
            if ("isUrgent" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `isUrgent` INTEGER NOT NULL DEFAULT 0")
            }
            if ("urgencyReasonFa" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `urgencyReasonFa` TEXT")
            }
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_isDeleted_isArchived_isAd_timestamp` ON `sms_messages` (`isDeleted`, `isArchived`, `isAd`, `timestamp`)")
        }

        private fun reconcileSmsSchemaToV12(db: SupportSQLiteDatabase) {
            reconcileSmsSchemaToV11(db)
            val existingColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`sms_messages`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) {
                        existingColumns.add(cursor.getString(nameIdx))
                    }
                }
            }
            if ("adMarkedAt" !in existingColumns) {
                db.execSQL("ALTER TABLE `sms_messages` ADD COLUMN `adMarkedAt` INTEGER")
            }
        }

        private fun reconcileSmsSchemaToV13(db: SupportSQLiteDatabase) {
            reconcileSmsSchemaToV12(db)
            val existingColumns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`sender_rules`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0) {
                        existingColumns.add(cursor.getString(nameIdx))
                    }
                }
            }
            if ("isEnabled" !in existingColumns) {
                db.execSQL("ALTER TABLE `sender_rules` ADD COLUMN `isEnabled` INTEGER NOT NULL DEFAULT 1")
            }
            if ("serverRuleId" !in existingColumns) {
                db.execSQL("ALTER TABLE `sender_rules` ADD COLUMN `serverRuleId` INTEGER")
            }
            if ("origin" !in existingColumns) {
                db.execSQL("ALTER TABLE `sender_rules` ADD COLUMN `origin` TEXT NOT NULL DEFAULT 'USER'")
            }
        }

        private fun reconcileSmsSchemaToV14(db: SupportSQLiteDatabase) {
            reconcileSmsSchemaToV13(db)
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_isDeleted_isArchived_isAd_normalizedSender_timestamp` ON `sms_messages` (`isDeleted`, `isArchived`, `isAd`, `normalizedSender`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_isDeleted_isAd_normalizedSender_adMarkedAt_timestamp` ON `sms_messages` (`isDeleted`, `isAd`, `normalizedSender`, `adMarkedAt`, `timestamp`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_sms_messages_deviceSmsId_isMms` ON `sms_messages` (`deviceSmsId`, `isMms`)")
        }

        private fun buildSafeUpgradeMigrations(): Array<Migration> {
            val migrations = mutableListOf<Migration>()
            for (fromVersion in 1 until 14) {
                migrations += object : Migration(fromVersion, 14) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        reconcileSmsSchemaToV14(db)
                    }
                }
            }
            for (fromVersion in 1 until 13) {
                migrations += object : Migration(fromVersion, 13) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        reconcileSmsSchemaToV13(db)
                    }
                }
            }
            for (fromVersion in 1 until 12) {
                migrations += object : Migration(fromVersion, 12) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        reconcileSmsSchemaToV12(db)
                    }
                }
            }
            for (fromVersion in 1 until 11) {
                migrations += object : Migration(fromVersion, 11) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        reconcileSmsSchemaToV11(db)
                    }
                }
            }
            for (fromVersion in 1 until 10) {
                migrations += object : Migration(fromVersion, 10) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        reconcileSmsSchemaToV10(db)
                    }
                }
            }
            for (fromVersion in 1 until 9) {
                migrations += object : Migration(fromVersion, 9) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        reconcileSmsSchemaToV9(db)
                    }
                }
            }
            for (fromVersion in 1 until 8) {
                migrations += object : Migration(fromVersion, 8) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        reconcileSmsSchemaToV8(db)
                    }
                }
            }
            for (fromVersion in 1 until 7) {
                migrations += object : Migration(fromVersion, 7) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        reconcileSmsSchemaToV7(db)
                    }
                }
            }
            return migrations.toTypedArray()
        }

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "separe_payamak.db"
                )
                    .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                    .addMigrations(*buildSafeUpgradeMigrations())
                    .fallbackToDestructiveMigrationOnDowngrade(dropAllTables = true)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
