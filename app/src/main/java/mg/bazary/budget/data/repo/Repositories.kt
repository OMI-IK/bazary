package mg.bazary.budget.data.repo

import kotlinx.coroutines.flow.Flow
import mg.bazary.budget.data.db.BudgetDao
import mg.bazary.budget.data.db.BudgetEntity
import mg.bazary.budget.data.db.CategoryDao
import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.ChatAttachmentDao
import mg.bazary.budget.data.db.ChatAttachmentEntity
import mg.bazary.budget.data.db.ChatDao
import mg.bazary.budget.data.db.ChatMessageEntity
import mg.bazary.budget.data.db.GroceryDao
import mg.bazary.budget.data.db.GroceryItemEntity
import mg.bazary.budget.data.db.MealPlanDao
import mg.bazary.budget.data.db.MealPlanEntity
import mg.bazary.budget.data.db.RecurringDao
import mg.bazary.budget.data.db.RecurringEntity
import mg.bazary.budget.data.db.TransactionDao
import mg.bazary.budget.data.db.TransactionEntity
import mg.bazary.budget.data.db.TxType
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID

class CategoryRepository(private val dao: CategoryDao) {
    fun observeActive(): Flow<List<CategoryEntity>> = dao.observeActive()

    suspend fun getAll(): List<CategoryEntity> = dao.getAll()

    suspend fun count(): Int = dao.count()

    suspend fun add(name: String, emoji: String, colorArgb: Long, type: TxType): CategoryEntity {
        val existing = dao.getAll()
        val category = CategoryEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            emoji = emoji,
            colorArgb = colorArgb,
            type = type.name,
            sortOrder = (existing.map { it.sortOrder }.maxOrNull() ?: 0) + 1,
        )
        dao.upsert(category)
        return category
    }

    suspend fun insertDefaults(categories: List<CategoryEntity>) = dao.insertAll(categories)

    suspend fun archive(category: CategoryEntity) = dao.update(category.copy(archived = true))
}

class TransactionRepository(private val dao: TransactionDao) {
    fun observeBetween(start: Long, end: Long): Flow<List<TransactionEntity>> =
        dao.observeBetween(start, end)

    fun observeRecent(limit: Int = 8): Flow<List<TransactionEntity>> = dao.observeRecent(limit)

    suspend fun getAll(): List<TransactionEntity> = dao.getAll()

    suspend fun get(id: String): TransactionEntity? = dao.getById(id)

    suspend fun save(
        id: String? = null,
        amountMinor: Long,
        type: TxType,
        categoryId: String,
        note: String,
        date: LocalDate,
        recurringId: String? = null,
        contributor: String = "",
    ): String {
        val now = System.currentTimeMillis()
        val finalId = id ?: UUID.randomUUID().toString()
        val createdAt = dao.getById(finalId)?.createdAt ?: now
        dao.upsert(
            TransactionEntity(
                id = finalId,
                amountMinor = amountMinor,
                type = type.name,
                categoryId = categoryId,
                note = note.trim(),
                dateEpochDay = date.toEpochDay(),
                createdAt = createdAt,
                updatedAt = now,
                recurringId = recurringId,
                contributor = contributor.trim(),
            ),
        )
        return finalId
    }

    suspend fun delete(id: String) = dao.deleteById(id)

    suspend fun count(): Int = dao.count()
}

class BudgetRepository(private val dao: BudgetDao) {
    fun observeForMonth(monthKey: String): Flow<List<BudgetEntity>> = dao.observeForMonth(monthKey)

    suspend fun getForMonth(monthKey: String): List<BudgetEntity> = dao.getForMonth(monthKey)

    suspend fun setLimit(categoryId: String, monthKey: String, limitMinor: Long) {
        if (limitMinor <= 0) {
            dao.delete(categoryId, monthKey)
        } else {
            dao.upsert(BudgetEntity(categoryId = categoryId, monthKey = monthKey, limitMinor = limitMinor))
        }
    }

    suspend fun delete(categoryId: String, monthKey: String) = dao.delete(categoryId, monthKey)

    /** Recopie les budgets du mois précédent sur le mois cible (fonction pratique). */
    suspend fun copyFrom(previousMonthKey: String, targetMonthKey: String) {
        dao.getForMonth(previousMonthKey).forEach {
            dao.upsert(it.copy(monthKey = targetMonthKey))
        }
    }
}

class RecurringRepository(
    private val dao: RecurringDao,
    private val transactionDao: TransactionDao,
) {
    fun observeAll(): Flow<List<RecurringEntity>> = dao.observeAll()

    suspend fun save(
        id: String? = null,
        amountMinor: Long,
        type: TxType,
        categoryId: String,
        note: String,
        dayOfMonth: Int,
        startDate: LocalDate = LocalDate.now(),
        contributor: String = "",
    ) {
        val existing = id?.let { current -> dao.getActive().firstOrNull { it.id == current } }
        dao.upsert(
            RecurringEntity(
                id = id ?: UUID.randomUUID().toString(),
                amountMinor = amountMinor,
                type = type.name,
                categoryId = categoryId,
                note = note.trim(),
                dayOfMonth = dayOfMonth.coerceIn(1, 28),
                startEpochDay = existing?.startEpochDay ?: startDate.toEpochDay(),
                lastGeneratedMonthKey = existing?.lastGeneratedMonthKey,
                active = true,
                contributor = contributor.trim(),
            ),
        )
    }

    suspend fun delete(id: String) = dao.deleteById(id)

    /**
     * Génère les transactions des règles récurrentes arrivées à échéance.
     * Appelée au démarrage de l'application et après chaque modification.
     */
    suspend fun generateDue(today: LocalDate = LocalDate.now()) {
        for (rule in dao.getActive()) {
            val startMonth = YearMonth.from(LocalDate.ofEpochDay(rule.startEpochDay))
            val currentMonth = YearMonth.from(today)
            var lastGenerated = rule.lastGeneratedMonthKey?.let { YearMonth.parse(it) }
                ?: startMonth.minusMonths(1)
            var cursor = maxOf(startMonth, lastGenerated.plusMonths(1))
            var changed = false
            while (cursor <= currentMonth) {
                val day = rule.dayOfMonth.coerceAtMost(cursor.lengthOfMonth())
                val occurrence = cursor.atDay(day)
                if (occurrence.isAfter(today)) break
                val exists = transactionDao.getAll().any {
                    it.recurringId == rule.id && it.dateEpochDay == occurrence.toEpochDay()
                }
                if (!exists) {
                    transactionDao.upsert(
                        TransactionEntity(
                            id = UUID.randomUUID().toString(),
                            amountMinor = rule.amountMinor,
                            type = rule.type,
                            categoryId = rule.categoryId,
                            note = rule.note.ifBlank {
                                if (rule.type == TxType.INCOME.name) "Revenu récurrent" else "Dépense récurrente"
                            },
                            dateEpochDay = occurrence.toEpochDay(),
                            createdAt = System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis(),
                            recurringId = rule.id,
                            contributor = rule.contributor,
                        ),
                    )
                }
                lastGenerated = cursor
                changed = true
                cursor = cursor.plusMonths(1)
            }
            if (changed) {
                dao.upsert(rule.copy(lastGeneratedMonthKey = lastGenerated.toString()))
            }
        }
    }

    fun monthsBetween(from: LocalDate, to: LocalDate): Long =
        ChronoUnit.MONTHS.between(YearMonth.from(from), YearMonth.from(to))
}

class ChatRepository(private val dao: ChatDao) {
    fun observeAll(): Flow<List<ChatMessageEntity>> = dao.observeAll()

    suspend fun getAll(): List<ChatMessageEntity> = dao.getAll()

    suspend fun getAfter(since: Long): List<ChatMessageEntity> = dao.getAfter(since)

    suspend fun post(author: String, text: String, at: Long = System.currentTimeMillis()): ChatMessageEntity {
        val message = ChatMessageEntity(
            id = UUID.randomUUID().toString(),
            author = author.trim(),
            text = text.trim(),
            createdAt = at,
        )
        dao.upsert(message)
        return message
    }

    suspend fun delete(id: String) = dao.deleteById(id)

    suspend fun clear() = dao.clear()
}

class ChatAttachmentRepository(private val dao: ChatAttachmentDao) {
    fun observeAll(): Flow<List<ChatAttachmentEntity>> = dao.observeAll()

    suspend fun getAll(): List<ChatAttachmentEntity> = dao.getAll()

    suspend fun getForMessage(messageId: String): List<ChatAttachmentEntity> =
        dao.getForMessage(messageId)

    suspend fun get(id: String): ChatAttachmentEntity? = dao.getById(id)

    suspend fun upsert(attachment: ChatAttachmentEntity) = dao.upsert(attachment)

    suspend fun delete(id: String) = dao.deleteById(id)
}

class MarketRepository(
    private val mealDao: MealPlanDao,
    private val groceryDao: GroceryDao,
    private val transactionDao: TransactionDao,
    private val categoryDao: CategoryDao,
) {
    fun observeMeals(): Flow<List<MealPlanEntity>> = mealDao.observeAll()

    suspend fun getMeals(): List<MealPlanEntity> = mealDao.getAll()

    suspend fun mealCount(): Int = mealDao.count()

    suspend fun insertDefaultMeals(meals: List<MealPlanEntity>) = mealDao.insertAll(meals)

    suspend fun saveMeal(dayOfWeek: Int, slot: String, title: String, note: String) {
        mealDao.upsert(
            MealPlanEntity(
                id = "meal_${dayOfWeek}_${slot}",
                dayOfWeek = dayOfWeek,
                slot = slot,
                title = title.trim(),
                note = note.trim(),
            ),
        )
    }

    fun observeGroceries(): Flow<List<GroceryItemEntity>> = groceryDao.observeAll()

    suspend fun getGroceries(): List<GroceryItemEntity> = groceryDao.getAll()

    suspend fun groceryCount(): Int = groceryDao.count()

    suspend fun insertDefaultGroceries(items: List<GroceryItemEntity>) = groceryDao.insertAll(items)

    suspend fun toggleChecked(item: GroceryItemEntity) {
        groceryDao.upsert(item.copy(checked = !item.checked))
    }

    suspend fun saveGrocery(
        id: String? = null,
        aisle: String,
        name: String,
        quantityLabel: String,
        perMealLabel: String = "",
        unitPriceMinor: Long = 0L,
        estimatedTotalMinor: Long = 0L,
        actualTotalMinor: Long = 0L,
        checked: Boolean = false,
        note: String = "",
    ) {
        val existing = id?.let { target -> groceryDao.getAll().firstOrNull { it.id == target } }
        val maxOrder = groceryDao.getAll().maxOfOrNull { it.sortOrder } ?: 0
        groceryDao.upsert(
            GroceryItemEntity(
                id = id ?: UUID.randomUUID().toString(),
                aisle = aisle.trim().ifEmpty { "Produits divers" },
                name = name.trim(),
                quantityLabel = quantityLabel.trim(),
                perMealLabel = perMealLabel.trim(),
                unitPriceMinor = unitPriceMinor,
                estimatedTotalMinor = estimatedTotalMinor,
                actualTotalMinor = actualTotalMinor,
                checked = existing?.checked ?: checked,
                note = note.trim(),
                sortOrder = existing?.sortOrder ?: (maxOrder + 1),
            ),
        )
    }

    suspend fun deleteGrocery(id: String) = groceryDao.deleteById(id)

    suspend fun resetChecked() {
        groceryDao.getAll()
            .filter { it.checked || it.actualTotalMinor > 0L }
            .forEach { groceryDao.upsert(it.copy(checked = false, actualTotalMinor = 0L)) }
    }

    /**
     * Enregistre les articles cochés comme une dépense dans la catégorie Alimentation
     * (ou la première catégorie de dépense disponible), puis décoche les articles.
     */
    suspend fun recordCheckedAsExpense(today: LocalDate = LocalDate.now()): Long {
        val checkedItems = groceryDao.getAll().filter { it.checked }
        if (checkedItems.isEmpty()) return 0L
        val totalMinor = checkedItems.sumOf { item ->
            if (item.actualTotalMinor > 0L) item.actualTotalMinor else item.estimatedTotalMinor
        }
        if (totalMinor <= 0L) return 0L

        val categories = categoryDao.getAll().filter { !it.archived && it.type == TxType.EXPENSE.name }
        val foodCategory = categories.firstOrNull { it.id == "cat_alimentation" }
            ?: categories.firstOrNull { it.name.contains("Alimentation", ignoreCase = true) }
            ?: categories.firstOrNull()
            ?: return 0L

        val now = System.currentTimeMillis()
        val summaryNote = "Courses marché (${checkedItems.size} articles)"
        transactionDao.upsert(
            TransactionEntity(
                id = UUID.randomUUID().toString(),
                amountMinor = totalMinor,
                type = TxType.EXPENSE.name,
                categoryId = foodCategory.id,
                note = summaryNote,
                dateEpochDay = today.toEpochDay(),
                createdAt = now,
                updatedAt = now,
            ),
        )
        checkedItems.forEach { item ->
            groceryDao.upsert(item.copy(checked = false))
        }
        return totalMinor
    }
}
