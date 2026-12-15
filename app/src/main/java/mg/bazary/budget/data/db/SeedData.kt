package mg.bazary.budget.data.db

import java.util.UUID

/** Catégories créées au premier lancement. */
fun defaultCategories(): List<CategoryEntity> = listOf(
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Alimentation", emoji = "🍚", colorArgb = 0xFF2E7359, type = TxType.EXPENSE.name, sortOrder = 0),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Transport", emoji = "🚌", colorArgb = 0xFF3E7CB1, type = TxType.EXPENSE.name, sortOrder = 1),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Loyer", emoji = "🏠", colorArgb = 0xFF8A5A44, type = TxType.EXPENSE.name, sortOrder = 2),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Électricité", emoji = "💡", colorArgb = 0xFFF2C94C, type = TxType.EXPENSE.name, sortOrder = 3),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Eau", emoji = "💧", colorArgb = 0xFF4F9DA6, type = TxType.EXPENSE.name, sortOrder = 4),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Santé", emoji = "🏥", colorArgb = 0xFFB3261E, type = TxType.EXPENSE.name, sortOrder = 5),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "École", emoji = "📚", colorArgb = 0xFF6A4C93, type = TxType.EXPENSE.name, sortOrder = 6),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Téléphone", emoji = "📱", colorArgb = 0xFFC4622D, type = TxType.EXPENSE.name, sortOrder = 7),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Habillement", emoji = "👕", colorArgb = 0xFFDB7093, type = TxType.EXPENSE.name, sortOrder = 8),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Loisirs", emoji = "🎉", colorArgb = 0xFFF2994A, type = TxType.EXPENSE.name, sortOrder = 9),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Divers", emoji = "📦", colorArgb = 0xFF8A7E73, type = TxType.EXPENSE.name, sortOrder = 10),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Salaire", emoji = "💼", colorArgb = 0xFF2E7D32, type = TxType.INCOME.name, sortOrder = 20),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Business", emoji = "🏪", colorArgb = 0xFF1F5C4A, type = TxType.INCOME.name, sortOrder = 21),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Aide / cadeau", emoji = "🎁", colorArgb = 0xFF6A4C93, type = TxType.INCOME.name, sortOrder = 22),
    CategoryEntity(id = UUID.randomUUID().toString(), name = "Autre revenu", emoji = "💰", colorArgb = 0xFF3E7CB1, type = TxType.INCOME.name, sortOrder = 23),
)
