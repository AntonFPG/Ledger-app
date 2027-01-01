package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AdminProfile::class,
        Borrower::class,
        Loan::class,
        Installment::class,
        AuditLog::class,
        PaymentReceipt::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class InkLedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE loans ADD COLUMN fundingSource TEXT NOT NULL DEFAULT 'MY_WALLET'"
                )
                db.execSQL(
                    "ALTER TABLE loans ADD COLUMN fundingSourceCustom TEXT"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE loans ADD COLUMN nativeInterestType TEXT NOT NULL DEFAULT 'ZERO_INTEREST'"
                )
                db.execSQL(
                    "ALTER TABLE loans ADD COLUMN nativeInterestRateBps INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE loans ADD COLUMN nativeInterestCents INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE loans ADD COLUMN myInterestCents INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "UPDATE loans SET myInterestCents = totalInterestCents"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `payment_receipts` (
                        `id` TEXT NOT NULL,
                        `receiptNumber` TEXT NOT NULL,
                        `loanId` TEXT NOT NULL,
                        `borrowerName` TEXT NOT NULL,
                        `borrowerPhone` TEXT NOT NULL,
                        `fundingSource` TEXT NOT NULL,
                        `fundingSourceLabel` TEXT NOT NULL,
                        `paymentMode` TEXT NOT NULL,
                        `amountPaidCents` INTEGER NOT NULL,
                        `remainingBalanceAfterCents` INTEGER NOT NULL,
                        `totalDueWithFeesCents` INTEGER NOT NULL,
                        `totalPaidAfterCents` INTEGER NOT NULL,
                        `principalCents` INTEGER NOT NULL,
                        `sourcePaybackCents` INTEGER NOT NULL,
                        `myInterestCents` INTEGER NOT NULL,
                        `lateFeeSnapshotCents` INTEGER NOT NULL,
                        `coveredInstallmentsSummary` TEXT NOT NULL,
                        `paidInstallmentsAfter` INTEGER NOT NULL,
                        `totalInstallments` INTEGER NOT NULL,
                        `note` TEXT NOT NULL,
                        `proofImagePath` TEXT NOT NULL,
                        `createdAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_receipts_loanId` ON `payment_receipts` (`loanId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_payment_receipts_createdAtMillis` ON `payment_receipts` (`createdAtMillis`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE loans ADD COLUMN topUpSource TEXT")
                db.execSQL("ALTER TABLE loans ADD COLUMN topUpSourceCustom TEXT")
                db.execSQL("ALTER TABLE loans ADD COLUMN topUpPrincipalCents INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: InkLedgerDatabase? = null

        fun getInstance(context: Context): InkLedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    InkLedgerDatabase::class.java,
                    "inkledger_local.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
