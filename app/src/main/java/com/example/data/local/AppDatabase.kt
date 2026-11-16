package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.Appointment
import com.example.data.model.AppSettings
import com.example.data.model.BlockedTime
import com.example.data.model.Client
import com.example.data.model.Product
import com.example.data.model.ServiceItem
import com.example.data.model.SyncTombstone
import com.example.data.model.Transaction

@Database(
    entities = [
        Client::class,
        ServiceItem::class,
        Appointment::class,
        BlockedTime::class,
        AppSettings::class,
        SyncTombstone::class,
        Product::class,
        Transaction::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE app_settings ADD COLUMN businessLogoBase64 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE app_settings ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Non-destructive migration: preserve all pre-existing v2 rows in quarantine under ownerUid = ''
                // with composite primary keys (ownerUid, id) so accounts never collide or mix locally.

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `clients_new` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `customSince` TEXT,
                        `customLastVisit` TEXT,
                        `birthday` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `clients_new` (`id`, `name`, `phone`, `type`, `notes`, `customSince`, `customLastVisit`, `birthday`, `createdAt`, `ownerUid`)
                    SELECT `id`, `name`, `phone`, `type`, `notes`, `customSince`, `customLastVisit`, `birthday`, `createdAt`, '' FROM `clients`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `clients`")
                db.execSQL("ALTER TABLE `clients_new` RENAME TO `clients`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `services_new` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `price` REAL NOT NULL,
                        `durationMinutes` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `services_new` (`id`, `name`, `price`, `durationMinutes`, `ownerUid`)
                    SELECT `id`, `name`, `price`, `durationMinutes`, '' FROM `services`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `services`")
                db.execSQL("ALTER TABLE `services_new` RENAME TO `services`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `appointments_new` (
                        `id` TEXT NOT NULL,
                        `clientId` TEXT NOT NULL,
                        `service` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `time` TEXT NOT NULL,
                        `duration` INTEGER NOT NULL,
                        `value` REAL NOT NULL,
                        `paidValue` REAL NOT NULL,
                        `status` TEXT NOT NULL,
                        `paymentStatus` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `transId` TEXT,
                        `paidAt` INTEGER,
                        `recurringFrom` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `appointments_new` (`id`, `clientId`, `service`, `date`, `time`, `duration`, `value`, `paidValue`, `status`, `paymentStatus`, `notes`, `transId`, `paidAt`, `recurringFrom`, `createdAt`, `ownerUid`)
                    SELECT `id`, `clientId`, `service`, `date`, `time`, `duration`, `value`, `paidValue`, `status`, `paymentStatus`, `notes`, `transId`, `paidAt`, `recurringFrom`, `createdAt`, '' FROM `appointments`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `appointments`")
                db.execSQL("ALTER TABLE `appointments_new` RENAME TO `appointments`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `blocked_times_new` (
                        `id` TEXT NOT NULL,
                        `date` TEXT NOT NULL,
                        `startTime` TEXT NOT NULL,
                        `endTime` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `blocked_times_new` (`id`, `date`, `startTime`, `endTime`, `reason`, `createdAt`, `updatedAt`, `ownerUid`)
                    SELECT `id`, `date`, `startTime`, `endTime`, `reason`, `createdAt`, `updatedAt`, '' FROM `blocked_times`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `blocked_times`")
                db.execSQL("ALTER TABLE `blocked_times_new` RENAME TO `blocked_times`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_settings_new` (
                        `id` INTEGER NOT NULL,
                        `businessName` TEXT NOT NULL,
                        `businessSubtitle` TEXT NOT NULL,
                        `notificationsEnabled` INTEGER NOT NULL,
                        `reminderMinutesBefore` INTEGER NOT NULL,
                        `notifyCancelledAppointments` INTEGER NOT NULL,
                        `notifyClientBirthday` INTEGER NOT NULL,
                        `notifyClientArrived` INTEGER NOT NULL,
                        `notifyNewClient` INTEGER NOT NULL,
                        `notifyOnlineBookingRequest` INTEGER NOT NULL,
                        `notifyUpcomingReminder` INTEGER NOT NULL,
                        `businessLogoBase64` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `app_settings_new` (`id`, `businessName`, `businessSubtitle`, `notificationsEnabled`, `reminderMinutesBefore`, `notifyCancelledAppointments`, `notifyClientBirthday`, `notifyClientArrived`, `notifyNewClient`, `notifyOnlineBookingRequest`, `notifyUpcomingReminder`, `businessLogoBase64`, `updatedAt`, `ownerUid`)
                    SELECT `id`, `businessName`, `businessSubtitle`, `notificationsEnabled`, `reminderMinutesBefore`, `notifyCancelledAppointments`, `notifyClientBirthday`, `notifyClientArrived`, `notifyNewClient`, `notifyOnlineBookingRequest`, `notifyUpcomingReminder`, `businessLogoBase64`, `updatedAt`, '' FROM `app_settings`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `app_settings`")
                db.execSQL("ALTER TABLE `app_settings_new` RENAME TO `app_settings`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sync_tombstones_new` (
                        `entityId` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `deletedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `entityId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `sync_tombstones_new` (`entityId`, `entityType`, `deletedAt`, `ownerUid`)
                    SELECT `entityId`, `entityType`, `deletedAt`, '' FROM `sync_tombstones`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `sync_tombstones`")
                db.execSQL("ALTER TABLE `sync_tombstones_new` RENAME TO `sync_tombstones`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `products_new` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `qty` INTEGER NOT NULL,
                        `minQty` INTEGER NOT NULL,
                        `cost` REAL NOT NULL,
                        `price` REAL NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `products_new` (`id`, `name`, `qty`, `minQty`, `cost`, `price`, `ownerUid`)
                    SELECT `id`, `name`, `qty`, `minQty`, `cost`, `price`, '' FROM `products`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `products`")
                db.execSQL("ALTER TABLE `products_new` RENAME TO `products`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `transactions_new` (
                        `id` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `desc` TEXT NOT NULL,
                        `value` REAL NOT NULL,
                        `date` TEXT NOT NULL,
                        `clientId` TEXT,
                        `paymentMethod` TEXT,
                        `appointmentId` TEXT,
                        `auto` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO `transactions_new` (`id`, `type`, `desc`, `value`, `date`, `clientId`, `paymentMethod`, `appointmentId`, `auto`, `createdAt`, `ownerUid`)
                    SELECT `id`, `type`, `desc`, `value`, `date`, `clientId`, `paymentMethod`, `appointmentId`, `auto`, `createdAt`, '' FROM `transactions`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `transactions`")
                db.execSQL("ALTER TABLE `transactions_new` RENAME TO `transactions`")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `appointments` ADD COLUMN `servicesJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `clients` ADD COLUMN `archived` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `clients` ADD COLUMN `archivedAt` INTEGER")
                db.execSQL("ALTER TABLE `clients` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `clients` SET `updatedAt` = `createdAt` WHERE `updatedAt` = 0")
                db.execSQL("ALTER TABLE `appointments` ADD COLUMN `clientNameSnapshot` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `clientNameSnapshot` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `appointments` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `appointments` SET `updatedAt` = `createdAt` WHERE `updatedAt` = 0")
            }
        }

        val ALL_MIGRATIONS = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "agendamento_database"
                )
                    .addMigrations(*ALL_MIGRATIONS)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
