package mg.bazary.budget.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE archived = 0 ORDER BY sortOrder ASC, name ASC")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @androidx.room.Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)
}

@Dao
interface TransactionDao {
    @Query(
        "SELECT * FROM transactions WHERE dateEpochDay BETWEEN :start AND :end " +
            "ORDER BY dateEpochDay DESC, createdAt DESC",
    )
    fun observeBetween(start: Long, end: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY dateEpochDay DESC, createdAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY dateEpochDay ASC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT COUNT(*) FROM transactions")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE monthKey = :monthKey")
    fun observeForMonth(monthKey: String): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE monthKey = :monthKey")
    suspend fun getForMonth(monthKey: String): List<BudgetEntity>

    @Query("SELECT * FROM budgets")
    suspend fun getAll(): List<BudgetEntity>

    @Upsert
    suspend fun upsert(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId AND monthKey = :monthKey")
    suspend fun delete(categoryId: String, monthKey: String)

    @Query("DELETE FROM budgets")
    suspend fun clear()
}

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring ORDER BY dayOfMonth ASC")
    fun observeAll(): Flow<List<RecurringEntity>>

    @Query("SELECT * FROM recurring WHERE active = 1")
    suspend fun getActive(): List<RecurringEntity>

    @Query("SELECT * FROM recurring")
    suspend fun getAll(): List<RecurringEntity>

    @Upsert
    suspend fun upsert(rule: RecurringEntity)

    @Query("DELETE FROM recurring WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY createdAt ASC")
    suspend fun getAll(): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE createdAt > :since ORDER BY createdAt ASC")
    suspend fun getAfter(since: Long): List<ChatMessageEntity>

    @Upsert
    suspend fun upsert(message: ChatMessageEntity)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM chat_messages")
    suspend fun clear()
}

@Dao
interface MealPlanDao {
    @Query("SELECT * FROM meal_plans ORDER BY dayOfWeek ASC")
    fun observeAll(): Flow<List<MealPlanEntity>>

    @Query("SELECT * FROM meal_plans ORDER BY dayOfWeek ASC")
    suspend fun getAll(): List<MealPlanEntity>

    @Query("SELECT COUNT(*) FROM meal_plans")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(meal: MealPlanEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(meals: List<MealPlanEntity>)

    @Query("DELETE FROM meal_plans WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface ChatAttachmentDao {
    @Query("SELECT * FROM chat_attachments ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<ChatAttachmentEntity>>

    @Query("SELECT * FROM chat_attachments ORDER BY createdAt ASC")
    suspend fun getAll(): List<ChatAttachmentEntity>

    @Query("SELECT * FROM chat_attachments WHERE messageId = :messageId ORDER BY createdAt ASC")
    suspend fun getForMessage(messageId: String): List<ChatAttachmentEntity>

    @Query("SELECT * FROM chat_attachments WHERE id = :id")
    suspend fun getById(id: String): ChatAttachmentEntity?

    @Upsert
    suspend fun upsert(attachment: ChatAttachmentEntity)

    @Query("DELETE FROM chat_attachments WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM chat_attachments")
    suspend fun clear()
}

@Dao
interface MemoryEntryDao {
    @Query("SELECT * FROM memory_entries WHERE scope = 'PRIVEE' AND ownerUid = :ownerUid ORDER BY pinned DESC, updatedAt DESC")
    fun observePrivate(ownerUid: String): Flow<List<MemoryEntryEntity>>

    @Query("SELECT * FROM memory_entries WHERE scope = 'PARTAGEE' ORDER BY pinned DESC, updatedAt DESC")
    fun observeShared(): Flow<List<MemoryEntryEntity>>

    @Query("SELECT * FROM memory_entries WHERE scope = 'PRIVEE' AND ownerUid = :ownerUid ORDER BY pinned DESC, updatedAt DESC")
    suspend fun getPrivate(ownerUid: String): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries WHERE scope = 'PARTAGEE' ORDER BY pinned DESC, updatedAt DESC")
    suspend fun getShared(): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries ORDER BY updatedAt DESC")
    suspend fun getAll(): List<MemoryEntryEntity>

    @Query("SELECT * FROM memory_entries WHERE id = :id")
    suspend fun getById(id: String): MemoryEntryEntity?

    @Upsert
    suspend fun upsert(entry: MemoryEntryEntity)

    @Query("DELETE FROM memory_entries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM memory_entries WHERE scope = 'PRIVEE' AND ownerUid = :ownerUid")
    suspend fun clearPrivate(ownerUid: String)
}

@Dao
interface GroceryDao {
    @Query("SELECT * FROM grocery_items ORDER BY sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<GroceryItemEntity>>

    @Query("SELECT * FROM grocery_items ORDER BY sortOrder ASC, name ASC")
    suspend fun getAll(): List<GroceryItemEntity>

    @Query("SELECT COUNT(*) FROM grocery_items")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(item: GroceryItemEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<GroceryItemEntity>)

    @Query("DELETE FROM grocery_items WHERE id = :id")
    suspend fun deleteById(id: String)
}
