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
    ],
    version = 3,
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

        fun create(context: Context): BazaryDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                BazaryDatabase::class.java,
                "bazary.db",
            )
                .addMigrations(MIGRATION_2_3)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
