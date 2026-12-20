package mg.bazary.budget.ai

import mg.bazary.budget.core.CurrencyInfo
import mg.bazary.budget.core.MGA
import mg.bazary.budget.core.minorToUnits
import mg.bazary.budget.core.unitsToMinor
import mg.bazary.budget.data.db.CategoryEntity
import mg.bazary.budget.data.db.TxType
import mg.bazary.budget.data.repo.BudgetRepository
import mg.bazary.budget.data.repo.CategoryRepository
import mg.bazary.budget.data.repo.MarketRepository
import mg.bazary.budget.data.repo.TransactionRepository
import mg.bazary.budget.data.prefs.SettingsRepository
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

data class TransactionProposal(
    val id: String,
    val amountMinor: Long,
    val type: TxType,
    val categoryId: String,
    val categoryName: String,
    val date: LocalDate,
    val note: String,
    val contributor: String = "",
)

/**
 * Outils que l'IA peut appeler. Aucune écriture directe : la création d'une
 * transaction passe par une proposition que l'utilisateur valide.
 */
class FinanceTools(
    private val transactions: TransactionRepository,
    private val categories: CategoryRepository,
    private val budgets: BudgetRepository,
    private val market: MarketRepository? = null,
    private val currency: CurrencyInfo = MGA,
    private val today: LocalDate = LocalDate.now(),
    private val settings: SettingsRepository? = null,
) {
    val proposals = mutableListOf<TransactionProposal>()

    suspend fun execute(name: String, args: JSONObject): JSONObject = when (name) {
        "get_financial_summary" -> summary(args.optString("period", "this_month"))
        "get_category_breakdown" -> breakdown(args.optString("period", "this_month"))
        "get_budget_status" -> budgetStatus(args.optString("month", ""))
        "search_transactions" -> search(args)
        "list_categories" -> listCategories()
        "get_meal_plan" -> mealPlan(args.optInt("day", 0))
        "get_grocery_list" -> groceryList(args.optBoolean("only_unchecked", false))
        "get_exchange_rates" -> exchangeRates()
        "propose_transaction" -> propose(args)
        else -> JSONObject().put("error", "Outil inconnu : $name")
    }

    private fun periodRange(period: String): Pair<LocalDate, LocalDate> {
        val month = YearMonth.from(today)
        return when (period) {
            "last_month" -> {
                val m = month.minusMonths(1)
                m.atDay(1) to m.atEndOfMonth()
            }
            "this_year" -> today.withDayOfYear(1) to today.withMonth(12).withDayOfMonth(31)
            "last_30_days" -> today.minusDays(29) to today
            else -> month.atDay(1) to month.atEndOfMonth()
        }
    }

    private suspend fun txsBetween(start: LocalDate, end: LocalDate) =
        transactions.getAll().filter {
            it.dateEpochDay in start.toEpochDay()..end.toEpochDay()
        }

    private suspend fun categoryMap() = categories.getAll().associateBy { it.id }

    private fun toMainUnits(minor: Long): Any =
        if (currency.decimals == 0) minor else minorToUnits(minor, currency)

    private suspend fun summary(period: String): JSONObject {
        val (start, end) = periodRange(period)
        val txs = txsBetween(start, end)
        val expenses = txs.filter { it.type == TxType.EXPENSE.name }.sumOf { it.amountMinor }
        val incomes = txs.filter { it.type == TxType.INCOME.name }.sumOf { it.amountMinor }
        val cats = categoryMap()
        val byCategory = txs.filter { it.type == TxType.EXPENSE.name }
            .groupBy { it.categoryId }
            .map { (id, list) ->
                val catSum = list.sumOf { it.amountMinor }
                JSONObject()
                    .put("category", cats[id]?.name ?: "Inconnue")
                    .put("amount", toMainUnits(catSum))
                    .put("share_percent", if (expenses == 0L) 0 else (catSum * 100 / expenses))
            }
            .sortedByDescending { it.optDouble("amount") }
        val contributions = txs.filter { it.type == TxType.INCOME.name }
            .groupBy { it.contributor.trim().ifEmpty { "Sans attribution" } }
            .map { (contributor, list) ->
                val sum = list.sumOf { it.amountMinor }
                JSONObject()
                    .put("contributor", contributor)
                    .put("amount", toMainUnits(sum))
                    .put("share_percent", if (incomes == 0L) 0 else (sum * 100 / incomes))
                    .put("count", list.size)
            }
            .sortedByDescending { it.optDouble("amount") }
        return JSONObject()
            .put("period", period)
            .put("currency", currency.code)
            .put("from", start.toString())
            .put("to", end.toString())
            .put("expenses", toMainUnits(expenses))
            .put("incomes", toMainUnits(incomes))
            .put("balance", toMainUnits(incomes - expenses))
            .put("expenses_by_category", JSONArray(byCategory))
            .put("contributions_by_member", JSONArray(contributions))
    }

    private suspend fun breakdown(period: String): JSONObject {
        val (start, end) = periodRange(period)
        val txs = txsBetween(start, end).filter { it.type == TxType.EXPENSE.name }
        val cats = categoryMap()
        val total = txs.sumOf { it.amountMinor }
        val rows = txs.groupBy { it.categoryId }.map { (id, list) ->
            val sum = list.sumOf { it.amountMinor }
            JSONObject()
                .put("category", cats[id]?.name ?: "Inconnue")
                .put("amount", toMainUnits(sum))
                .put("share_percent", if (total == 0L) 0 else sum * 100 / total)
        }.sortedByDescending { it.optDouble("amount") }
        return JSONObject()
            .put("period", period)
            .put("currency", currency.code)
            .put("total_expenses", toMainUnits(total))
            .put("breakdown", JSONArray(rows))
    }

    private suspend fun budgetStatus(monthParam: String): JSONObject {
        val month = runCatching { YearMonth.parse(monthParam) }.getOrNull() ?: YearMonth.from(today)
        val (start, end) = month.atDay(1) to month.atEndOfMonth()
        val txs = txsBetween(start, end).filter { it.type == TxType.EXPENSE.name }
        val spentByCategory = txs.groupBy { it.categoryId }.mapValues { (_, l) -> l.sumOf { it.amountMinor } }
        val cats = categoryMap()
        val list = budgets.getForMonth(month.toString()).mapNotNull { b ->
            val cat = cats[b.categoryId] ?: return@mapNotNull null
            val spent = spentByCategory[b.categoryId] ?: 0L
            JSONObject()
                .put("category", cat.name)
                .put("limit", toMainUnits(b.limitMinor))
                .put("spent", toMainUnits(spent))
                .put("remaining", toMainUnits((b.limitMinor - spent).coerceAtLeast(0)))
                .put("over_budget", spent > b.limitMinor)
                .put(
                    "status",
                    when {
                        spent > b.limitMinor -> "dépassé"
                        spent >= b.limitMinor * 0.8 -> "proche de la limite"
                        else -> "ok"
                    },
                )
        }
        return JSONObject()
            .put("month", month.toString())
            .put("currency", currency.code)
            .put("budgets", JSONArray(list))
    }

    private suspend fun search(args: JSONObject): JSONObject {
        val cats = categoryMap()
        val query = args.optString("query", "").trim().lowercase()
        val categoryQuery = args.optString("category", "").trim().lowercase()
        val contributorQuery = args.optString("contributor", "").trim().lowercase()
        val limit = args.optInt("limit", 20).coerceIn(1, 50)
        val start = args.optString("from", "").takeIf { it.isNotBlank() }
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val end = args.optString("to", "").takeIf { it.isNotBlank() }
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val minMinor = args.optDouble("min_amount", -1.0).takeIf { it >= 0 }?.let { unitsToMinor(it, currency) }
        val maxMinor = args.optDouble("max_amount", -1.0).takeIf { it >= 0 }?.let { unitsToMinor(it, currency) }

        val rows = transactions.getAll()
            .asSequence()
            .filter { tx ->
                (query.isEmpty() || tx.note.lowercase().contains(query) ||
                    (cats[tx.categoryId]?.name?.lowercase()?.contains(query) == true))
            }
            .filter { tx ->
                categoryQuery.isEmpty() ||
                    (cats[tx.categoryId]?.name?.lowercase()?.contains(categoryQuery) == true)
            }
            .filter { tx ->
                contributorQuery.isEmpty() ||
                    tx.contributor.lowercase().contains(contributorQuery)
            }
            .filter { tx -> start == null || tx.dateEpochDay >= start.toEpochDay() }
            .filter { tx -> end == null || tx.dateEpochDay <= end.toEpochDay() }
            .filter { tx -> minMinor == null || tx.amountMinor >= minMinor }
            .filter { tx -> maxMinor == null || tx.amountMinor <= maxMinor }
            .sortedByDescending { it.dateEpochDay }
            .take(limit)
            .map { tx ->
                JSONObject()
                    .put("date", LocalDate.ofEpochDay(tx.dateEpochDay).toString())
                    .put("type", if (tx.type == TxType.EXPENSE.name) "dépense" else "revenu")
                    .put("amount", toMainUnits(tx.amountMinor))
                    .put("category", cats[tx.categoryId]?.name ?: "Inconnue")
                    .put("note", tx.note)
                    .put("contributor", tx.contributor)
            }
            .toList()
        return JSONObject()
            .put("currency", currency.code)
            .put("count", rows.size)
            .put("results", JSONArray(rows))
    }

    private suspend fun listCategories(): JSONObject {
        val rows = categories.getAll().filterNot { it.archived }.map {
            JSONObject()
                .put("name", it.name)
                .put("type", if (it.type == TxType.EXPENSE.name) "dépense" else "revenu")
        }
        return JSONObject().put("categories", JSONArray(rows))
    }

    private suspend fun mealPlan(day: Int): JSONObject {
        val repo = market ?: return JSONObject().put("error", "Module menus indisponible")
        val dayNames = listOf("", "Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")
        val meals = repo.getMeals()
            .filter { day == 0 || it.dayOfWeek == day }
            .map { m ->
                JSONObject()
                    .put("day", dayNames.getOrElse(m.dayOfWeek) { m.dayOfWeek.toString() })
                    .put("slot", m.slot)
                    .put("title", m.title)
                    .put("note", m.note)
            }
        return JSONObject().put("meals", JSONArray(meals))
    }

    private suspend fun groceryList(onlyUnchecked: Boolean): JSONObject {
        val repo = market ?: return JSONObject().put("error", "Module courses indisponible")
        val items = repo.getGroceries().filter { !onlyUnchecked || !it.checked }
        val totalEstimated = items.sumOf { it.estimatedTotalMinor }
        val rows = items.map { g ->
            JSONObject()
                .put("aisle", g.aisle)
                .put("name", g.name)
                .put("quantity", g.quantityLabel)
                .put("estimated", toMainUnits(g.estimatedTotalMinor))
                .put("checked", g.checked)
        }
        return JSONObject()
            .put("currency", currency.code)
            .put("count", rows.size)
            .put("total_estimated", toMainUnits(totalEstimated))
            .put("items", JSONArray(rows))
    }

    /** Taux du jour enregistrés par ExchangeRateService (mise à jour quotidienne). */
    private suspend fun exchangeRates(): JSONObject {
        val repo = settings
            ?: return JSONObject().put("error", "Taux de change indisponibles")
        val prefs = repo.current()
        if (prefs.rateEurMga <= 0) {
            return JSONObject()
                .put("error", "Aucun taux enregistré pour l'instant")
                .put("hint", "Utilise browser_search pour un taux en direct.")
        }
        return JSONObject()
            .put("base", "MGA")
            .put("eur_to_mga", prefs.rateEurMga)
            .put("usd_to_mga", prefs.rateUsdMga)
            .put("updated_at", java.time.Instant.ofEpochMilli(prefs.ratesUpdatedAt).toString())
            .put("note", "Taux indicatifs du jour (source open.er-api.com).")
    }

    private suspend fun propose(args: JSONObject): JSONObject {
        val amount = args.optDouble("amount", 0.0)
        val amountMinor = unitsToMinor(amount, currency)
        if (amount <= 0 || amountMinor <= 0) return JSONObject().put("error", "Montant invalide")
        val type = when (args.optString("type", "expense").lowercase()) {
            "income", "revenu" -> TxType.INCOME
            else -> TxType.EXPENSE
        }
        val categoryName = args.optString("category", "").trim()
        val all = categories.getAll().filter { !it.archived && it.type == type.name }
        val category: CategoryEntity? = all.firstOrNull { it.name.equals(categoryName, ignoreCase = true) }
            ?: all.firstOrNull { it.name.contains(categoryName, ignoreCase = true) }
            ?: all.firstOrNull { categoryName.contains(it.name, ignoreCase = true) }
        if (category == null) {
            return JSONObject()
                .put("error", "Catégorie introuvable : $categoryName")
                .put("available", JSONArray(all.map { it.name }))
        }
        val date = args.optString("date", "").takeIf { it.isNotBlank() }
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: today
        val contributor = if (type == TxType.INCOME) {
            args.optString("contributor", "").trim()
        } else {
            ""
        }
        val proposal = TransactionProposal(
            id = UUID.randomUUID().toString(),
            amountMinor = amountMinor,
            type = type,
            categoryId = category.id,
            categoryName = category.name,
            date = date,
            note = args.optString("note", "").trim(),
            contributor = contributor,
        )
        proposals += proposal
        return JSONObject()
            .put("status", "proposition_enregistree")
            .put("proposal_id", proposal.id)
            .put("amount", toMainUnits(proposal.amountMinor))
            .put("currency", currency.code)
            .put("type", proposal.type.name)
            .put("category", proposal.categoryName)
            .put("date", proposal.date.toString())
            .put("contributor", proposal.contributor)
            .put("message", "Une carte de confirmation est affichée à l'utilisateur. Il doit valider avant l'enregistrement.")
    }

    fun proposalsAsArray(): JSONArray = JSONArray(proposals.map {
        JSONObject()
            .put("id", it.id)
            .put("amount", it.amountMinor)
            .put("category", it.categoryName)
            .put("date", it.date.toString())
            .put("contributor", it.contributor)
    })
}

/** Définitions JSON des outils fournies au modèle. */
fun financeToolDefinitions(): JSONArray {
    fun tool(name: String, description: String, properties: JSONObject, required: JSONArray): JSONObject =
        JSONObject()
            .put("type", "function")
            .put(
                "function",
                JSONObject()
                    .put("name", name)
                    .put("description", description)
                    .put("parameters", JSONObject()
                        .put("type", "object")
                        .put("properties", properties)
                        .put("required", required)),
            )

    val period = JSONObject()
        .put("type", "string")
        .put("enum", JSONArray(listOf("this_month", "last_month", "this_year", "last_30_days")))
        .put("description", "Période analysée")

    return JSONArray(
        listOf(
            tool(
                "get_financial_summary",
                "Résumé financier (revenus, dépenses, solde), répartition des dépenses par catégorie " +
                    "et contributions aux revenus par membre du foyer.",
                JSONObject().put("period", period),
                JSONArray(listOf("period")),
            ),
            tool(
                "get_category_breakdown",
                "Détail des dépenses par catégorie pour une période.",
                JSONObject().put("period", period),
                JSONArray(listOf("period")),
            ),
            tool(
                "get_budget_status",
                "État des budgets mensuels par catégorie : limite, dépensé, reste, dépassement.",
                JSONObject().put(
                    "month",
                    JSONObject().put("type", "string")
                        .put("description", "Mois au format AAAA-MM (vide = mois courant)"),
                ),
                JSONArray(),
            ),
            tool(
                "search_transactions",
                "Recherche des transactions par texte, catégorie, date ou montant.",
                JSONObject()
                    .put("query", JSONObject().put("type", "string").put("description", "Texte recherché dans les notes"))
                    .put("category", JSONObject().put("type", "string").put("description", "Nom de catégorie"))
                    .put("contributor", JSONObject().put("type", "string").put("description", "Membre contributeur du revenu"))
                    .put("from", JSONObject().put("type", "string").put("description", "Date de début AAAA-MM-JJ"))
                    .put("to", JSONObject().put("type", "string").put("description", "Date de fin AAAA-MM-JJ"))
                    .put("min_amount", JSONObject().put("type", "number").put("description", "Montant minimum dans la devise du foyer"))
                    .put("max_amount", JSONObject().put("type", "number").put("description", "Montant maximum dans la devise du foyer"))
                    .put("limit", JSONObject().put("type", "integer").put("description", "Nombre maximum de résultats")),
                JSONArray(),
            ),
            tool(
                "list_categories",
                "Liste les catégories disponibles (dépenses et revenus).",
                JSONObject(),
                JSONArray(),
            ),
            tool(
                "get_meal_plan",
                "Consulte le menu familial de la semaine (1 = Lundi .. 7 = Dimanche, 0 = toute la semaine).",
                JSONObject().put(
                    "day",
                    JSONObject().put("type", "integer").put("description", "Jour (1=Lundi..7=Dimanche, 0=toute la semaine)"),
                ),
                JSONArray(),
            ),
            tool(
                "get_grocery_list",
                "Consulte la liste des courses et le budget estimé par article.",
                JSONObject().put(
                    "only_unchecked",
                    JSONObject().put("type", "boolean").put("description", "Vrai pour ne lister que les articles non cochés"),
                ),
                JSONArray(),
            ),
            tool(
                "get_exchange_rates",
                "Taux de change du jour entre l'ariary (MGA), l'euro (EUR) et le dollar (USD). " +
                    "À utiliser pour toute conversion ou question sur la devise.",
                JSONObject(),
                JSONArray(),
            ),
            tool(
                "propose_transaction",
                "Prépare une transaction (dépense ou revenu) que l'utilisateur devra confirmer. " +
                    "À utiliser seulement quand l'utilisateur demande d'enregistrer une dépense ou un revenu.",
                JSONObject()
                    .put("amount", JSONObject().put("type", "number").put("description", "Montant dans la devise du foyer"))
                    .put("type", JSONObject().put("type", "string").put("enum", JSONArray(listOf("expense", "income"))))
                    .put("category", JSONObject().put("type", "string").put("description", "Nom exact d'une catégorie"))
                    .put("date", JSONObject().put("type", "string").put("description", "Date AAAA-MM-JJ (vide = aujourd'hui)"))
                    .put("note", JSONObject().put("type", "string").put("description", "Note courte"))
                    .put(
                        "contributor",
                        JSONObject().put("type", "string")
                            .put("description", "Pour un revenu : membre du foyer qui a perçu ce revenu (facultatif)"),
                    ),
                JSONArray(listOf("amount", "type", "category")),
            ),
        ),
    )
}
