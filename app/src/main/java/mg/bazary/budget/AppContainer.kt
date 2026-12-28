package mg.bazary.budget

import android.content.Context
import mg.bazary.budget.data.attachments.AttachmentManager
import mg.bazary.budget.data.auth.AuthRepository
import mg.bazary.budget.data.db.BazaryDatabase
import mg.bazary.budget.data.db.defaultCategories
import mg.bazary.budget.data.db.defaultGroceryItems
import mg.bazary.budget.data.db.defaultMealPlans
import mg.bazary.budget.data.export.CsvExporter
import mg.bazary.budget.data.prefs.AssistantHistoryRepository
import mg.bazary.budget.data.prefs.SettingsRepository
import mg.bazary.budget.data.rates.ExchangeRateService
import mg.bazary.budget.data.repo.BudgetRepository
import mg.bazary.budget.data.repo.CategoryRepository
import mg.bazary.budget.data.repo.ChatAttachmentRepository
import mg.bazary.budget.data.repo.ChatRepository
import mg.bazary.budget.data.repo.MarketRepository
import mg.bazary.budget.data.repo.MemoryRepository
import mg.bazary.budget.data.repo.RecurringRepository
import mg.bazary.budget.data.repo.TransactionRepository
import mg.bazary.budget.data.sync.SyncRepository

/**
 * Injection de dépendances manuelle : un seul graphe, créé au démarrage.
 * Volontairement sans Hilt pour garder le build simple et rapide.
 */
class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext
    private val database = BazaryDatabase.create(appContext)

    val settingsRepository = SettingsRepository(appContext)
    val assistantHistoryRepository = AssistantHistoryRepository(appContext)
    val exchangeRateService = ExchangeRateService(settingsRepository)
    val authRepository = AuthRepository(appContext)
    val categoryRepository = CategoryRepository(database.categoryDao())
    val transactionRepository = TransactionRepository(database.transactionDao())
    val budgetRepository = BudgetRepository(database.budgetDao())
    val recurringRepository = RecurringRepository(database.recurringDao(), database.transactionDao())
    val chatRepository = ChatRepository(database.chatDao())
    val chatAttachmentRepository = ChatAttachmentRepository(database.chatAttachmentDao())
    val memoryRepository = MemoryRepository(database.memoryEntryDao())
    val attachmentManager = AttachmentManager(
        context = appContext,
        chatAttachmentRepository = chatAttachmentRepository,
        memoryRepository = memoryRepository,
        assistantHistoryRepository = assistantHistoryRepository,
        settingsRepository = settingsRepository,
    )
    val marketRepository = MarketRepository(
        mealDao = database.mealPlanDao(),
        groceryDao = database.groceryDao(),
        transactionDao = database.transactionDao(),
        categoryDao = database.categoryDao(),
    )
    val syncRepository = SyncRepository(database, settingsRepository)
    val csvExporter = CsvExporter(
        context = appContext,
        transactionRepository = transactionRepository,
        categoryRepository = categoryRepository,
        settingsRepository = settingsRepository,
    )

    suspend fun seedIfNeeded() {
        if (categoryRepository.count() == 0) {
            categoryRepository.insertDefaults(defaultCategories())
        }
        if (marketRepository.mealCount() == 0) {
            marketRepository.insertDefaultMeals(defaultMealPlans())
        }
        if (marketRepository.groceryCount() == 0) {
            marketRepository.insertDefaultGroceries(defaultGroceryItems())
        }
    }

    suspend fun generateRecurring() = recurringRepository.generateDue()
}
