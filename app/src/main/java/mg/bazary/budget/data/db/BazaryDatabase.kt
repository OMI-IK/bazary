package mg.bazary.budget.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CategoryEntity::class,
        TransactionEntity::class,
        BudgetEntity::class,
        RecurringEntity::class,
        ChatMessageEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
abstract class BazaryDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao
    abstract fun budgetDao(): BudgetDao
    abstract fun recurringDao(): RecurringDao
    abstract fun chatDao(): ChatDao

    companion object {
        fun create(context: Context): BazaryDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                BazaryDatabase::class.java,
                "bazary.db",
            )
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
