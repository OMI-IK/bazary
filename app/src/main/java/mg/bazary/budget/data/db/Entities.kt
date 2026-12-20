package mg.bazary.budget.data.db

import androidx.room.ColumnInfo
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
    @ColumnInfo(defaultValue = "''")
    val contributor: String = "",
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
    @ColumnInfo(defaultValue = "''")
    val contributor: String = "",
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

/** Pièce jointe éphémère d'un message du chat (image ou fichier). */
@Entity(
    tableName = "chat_attachments",
    indices = [Index("messageId"), Index("expiresAt")],
)
data class ChatAttachmentEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val kind: String, // IMAGE ou FILE
    val name: String,
    val mime: String = "",
    val sizeBytes: Long = 0L,
    val localPath: String? = null,
    val remoteUrl: String? = null,
    val descriptionMarkdown: String = "",
    val extractedText: String = "",
    val createdAt: Long,
    val expiresAt: Long,
    val expired: Boolean = false,
    val uploadedBy: String = "",
)

/** Souvenir durable de l'assistant : privé (par compte) ou partagé (foyer). */
@Entity(
    tableName = "memory_entries",
    indices = [Index("scope"), Index("ownerUid"), Index("updatedAt")],
)
data class MemoryEntryEntity(
    @PrimaryKey val id: String,
    val scope: String = "PRIVEE", // PRIVEE ou PARTAGEE
    val ownerUid: String = "",
    val createdBy: String = "",
    val updatedBy: String = "",
    val category: String = "Autres",
    val title: String,
    val summary: String = "",
    val detailsMarkdown: String = "",
    val source: String = "manual",
    val createdAt: Long,
    val updatedAt: Long,
    val pinned: Boolean = false,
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
