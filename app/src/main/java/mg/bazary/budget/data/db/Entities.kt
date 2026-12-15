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

/** Créneau de repas dans le menu familial hebdomadaire. */
enum class MealSlot(val label: String, val order: Int) {
    BREAKFAST("Petit-déjeuner", 0),
    LUNCH("Déjeuner", 1),
    SNACK("Goûter", 2),
    DINNER("Dîner", 3),
}

/** Repas planifié pour un jour de la semaine (1 = Lundi .. 7 = Dimanche). */
@Entity(
    tableName = "meal_plans",
    indices = [Index("dayOfWeek")],
)
data class MealPlanEntity(
    @PrimaryKey val id: String,
    val dayOfWeek: Int,
    val slot: String,
    val title: String,
    val note: String = "",
)

/** Article de la liste des courses du foyer. */
@Entity(
    tableName = "grocery_items",
    indices = [Index("aisle")],
)
data class GroceryItemEntity(
    @PrimaryKey val id: String,
    val aisle: String,
    val name: String,
    val quantityLabel: String,
    val perMealLabel: String = "",
    val unitPriceMinor: Long = 0L,
    val estimatedTotalMinor: Long = 0L,
    val actualTotalMinor: Long = 0L,
    val checked: Boolean = false,
    val note: String = "",
    val sortOrder: Int = 0,
)
