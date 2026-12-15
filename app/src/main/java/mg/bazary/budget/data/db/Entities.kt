package mg.bazary.budget.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Type de mouvement financier. */
enum class TxType { EXPENSE, INCOME }

@Entity(
    tableName = "categories",
    indices = [Index("type")],
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val emoji: String,
    val colorArgb: Long,
    val type: String,
    val sortOrder: Int = 0,
    val archived: Boolean = false,
)

@Entity(
    tableName = "transactions",
    indices = [Index("dateEpochDay"), Index("categoryId")],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val amountMinor: Long,
    val type: String,
    val categoryId: String,
    val note: String = "",
    val dateEpochDay: Long,
    val createdAt: Long,
    val updatedAt: Long,
    val recurringId: String? = null,
)

@Entity(
    tableName = "budgets",
    primaryKeys = ["categoryId", "monthKey"],
)
data class BudgetEntity(
    val categoryId: String,
    val monthKey: String,
    val limitMinor: Long,
)

@Entity(tableName = "recurring")
data class RecurringEntity(
    @PrimaryKey val id: String,
    val amountMinor: Long,
    val type: String,
    val categoryId: String,
    val note: String = "",
    val dayOfMonth: Int,
    val startEpochDay: Long,
    val lastGeneratedMonthKey: String? = null,
    val active: Boolean = true,
)

/** Message échangé dans la discussion du foyer. */
@Entity(
    tableName = "chat_messages",
    indices = [Index("createdAt")],
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val author: String,
    val text: String,
    val createdAt: Long,
)
