package mg.bazary.budget.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        RecurringEntity::class,
        ChatMessageEntity::class,
        MealPlanEntity::class,
        GroceryItemEntity::class,
        ChatAttachmentEntity::class,
        MemoryEntryEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class BazaryDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringDao(): RecurringDao
    abstract fun chatDao(): ChatDao
    abstract fun mealPlanDao(): MealPlanDao
    abstract fun groceryDao(): GroceryDao
    abstract fun chatAttachmentDao(): ChatAttachmentDao
    abstract fun memoryEntryDao(): MemoryEntryDao

    companion object {
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `meal_plans` (" +
                        "`id` TEXT NOT NULL, `dayOfWeek` INTEGER NOT NULL, " +
                        "`slot` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_meal_plans_dayOfWeek` ON `meal_plans` (`dayOfWeek`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `grocery_items` (" +
                        "`id` TEXT NOT NULL, `aisle` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, `quantityLabel` TEXT NOT NULL, " +
                        "`perMealLabel` TEXT NOT NULL, `unitPriceMinor` INTEGER NOT NULL, " +
                        "`estimatedTotalMinor` INTEGER NOT NULL, `actualTotalMinor` INTEGER NOT NULL, " +
                        "`checked` INTEGER NOT NULL, `note` TEXT NOT NULL, " +
                        "`sortOrder` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_grocery_items_aisle` ON `grocery_items` (`aisle`)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `transactions` ADD COLUMN `contributor` TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    "ALTER TABLE `recurring` ADD COLUMN `contributor` TEXT NOT NULL DEFAULT ''",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `chat_attachments` (" +
                        "`id` TEXT NOT NULL, `messageId` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, `mime` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, " +
                        "`localPath` TEXT, `remoteUrl` TEXT, `descriptionMarkdown` TEXT NOT NULL, " +
                        "`extractedText` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                        "`expiresAt` INTEGER NOT NULL, `expired` INTEGER NOT NULL, " +
                        "`uploadedBy` TEXT NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chat_attachments_messageId` ON `chat_attachments` (`messageId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chat_attachments_expiresAt` ON `chat_attachments` (`expiresAt`)",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `memory_entries` (" +
                        "`id` TEXT NOT NULL, `scope` TEXT NOT NULL, `ownerUid` TEXT NOT NULL, " +
                        "`createdBy` TEXT NOT NULL, `updatedBy` TEXT NOT NULL, `category` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `summary` TEXT NOT NULL, `detailsMarkdown` TEXT NOT NULL, " +
                        "`source` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "`pinned` INTEGER NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_memory_entries_scope` ON `memory_entries` (`scope`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_memory_entries_ownerUid` ON `memory_entries` (`ownerUid`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_memory_entries_updatedAt` ON `memory_entries` (`updatedAt`)",
                )
            }
        }

        fun create(context: Context): BazaryDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                BazaryDatabase::class.java,
                "bazary.db",
            )
                .addMigrations(MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
