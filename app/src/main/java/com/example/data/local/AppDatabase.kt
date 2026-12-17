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
import com.example.data.model.OnlineBookingRequest
import com.example.data.model.Product
import com.example.data.model.Professional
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
        Transaction::class,
        OnlineBookingRequest::class,
        Professional::class
    ],
    version = 17,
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

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `onlineBookingEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingSlug` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingWorkingDays` TEXT NOT NULL DEFAULT '1,2,3,4,5,6'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingStartHour` TEXT NOT NULL DEFAULT '08:00'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingEndHour` TEXT NOT NULL DEFAULT '19:00'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingSlotStepMinutes` INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingMinAdvanceHours` INTEGER NOT NULL DEFAULT 2")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingMaxDaysAhead` INTEGER NOT NULL DEFAULT 30")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingBaseUrl` TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `online_booking_requests` (
                        `id` TEXT NOT NULL,
                        `slug` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        `clientName` TEXT NOT NULL,
                        `clientPhone` TEXT NOT NULL,
                        `serviceId` TEXT NOT NULL,
                        `serviceName` TEXT NOT NULL,
                        `servicePrice` REAL NOT NULL,
                        `durationMinutes` INTEGER NOT NULL,
                        `date` TEXT NOT NULL,
                        `time` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `appointmentId` TEXT,
                        `clientId` TEXT,
                        `rejectionReason` TEXT,
                        `source` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `professionals` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `specialty` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `colorHex` TEXT NOT NULL,
                        `commissionPercent` REAL NOT NULL,
                        `active` INTEGER NOT NULL,
                        `availableOnline` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `ownerUid` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`ownerUid`, `id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE `appointments` ADD COLUMN `professionalId` TEXT")
                db.execSQL("ALTER TABLE `appointments` ADD COLUMN `professionalNameSnapshot` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `appointments` ADD COLUMN `commissionPercent` REAL")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `professionalId` TEXT")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `professionalName` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `professionals` ADD COLUMN `email` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `servicesJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `onboardingWelcomeSeen` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `onboardingStatus` TEXT NOT NULL DEFAULT 'not_started'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `onboardingStep` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingLinkShared` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `tourStatus` TEXT NOT NULL DEFAULT 'not_started'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `tourStepIndex` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `checklistDismissed` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `primaryColorHex` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `secondaryColorHex` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `coverPhotoBase64` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `businessAddress` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `businessWhatsapp` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `businessInstagram` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `galleryPhotosJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `services` ADD COLUMN `description` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `services` ADD COLUMN `category` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `services` ADD COLUMN `photoBase64` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `professionals` ADD COLUMN `photoBase64` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `backgroundColorHex` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `bookingDayHoursJson` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `autoConfirmOnlineBooking` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `autoConfirmed` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `products` ADD COLUMN `forSale` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `category` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `description` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `showInBooking` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `photoBase64` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `updatedAt` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE `appointments` ADD COLUMN `productsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `appointments` ADD COLUMN `productsTotal` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `appointments` ADD COLUMN `stockDeducted` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `requestType` TEXT NOT NULL DEFAULT 'service_booking'")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `productsJson` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `productsTotal` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `stockDeducted` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `services` ADD COLUMN `promoEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `services` ADD COLUMN `promoPrice` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `services` ADD COLUMN `advanceEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `services` ADD COLUMN `advanceType` TEXT NOT NULL DEFAULT 'fixed'")
                db.execSQL("ALTER TABLE `services` ADD COLUMN `advanceValue` REAL NOT NULL DEFAULT 0.0")

                db.execSQL("ALTER TABLE `products` ADD COLUMN `promoEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `promoPrice` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `advanceEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `advanceType` TEXT NOT NULL DEFAULT 'fixed'")
                db.execSQL("ALTER TABLE `products` ADD COLUMN `advanceValue` REAL NOT NULL DEFAULT 0.0")

                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `pixEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `pixMode` TEXT NOT NULL DEFAULT 'manual'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `pixKeyType` TEXT NOT NULL DEFAULT 'cpf'")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `pixKey` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `pixRecipientName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `pixCity` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `app_settings` ADD COLUMN `pixAutoConfigured` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `advanceAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `pixMode` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `pixStatus` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `pixPaidAmount` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `mpPaymentId` TEXT")
                db.execSQL("ALTER TABLE `online_booking_requests` ADD COLUMN `pixPaidAt` INTEGER")
            }
        }

        val ALL_MIGRATIONS = arrayOf(
            MIGRATION_1_2,
            MIGRATION_2_3,
            MIGRATION_3_4,
            MIGRATION_4_5,
            MIGRATION_5_6,
            MIGRATION_6_7,
            MIGRATION_7_8,
            MIGRATION_8_9,
            MIGRATION_9_10,
            MIGRATION_10_11,
            MIGRATION_11_12,
            MIGRATION_12_13,
            MIGRATION_13_14,
            MIGRATION_14_15,
            MIGRATION_15_16,
            MIGRATION_16_17
        )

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
