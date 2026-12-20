package mg.bazary.budget.domain

import mg.bazary.budget.data.db.TransactionEntity
import mg.bazary.budget.data.db.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatsContributionTest {

    private fun tx(
        id: String,
        amount: Long,
        type: TxType,
        contributor: String = "",
    ) = TransactionEntity(
        id = id,
        amountMinor = amount,
        type = type.name,
        categoryId = "cat",
        note = "",
        dateEpochDay = 0L,
        createdAt = 0L,
        updatedAt = 0L,
        contributor = contributor,
    )

    @Test
    fun incomeByContributorGroupsOnlyIncomes() {
        val transactions = listOf(
            tx("1", 500_000L, TxType.INCOME, "Maman"),
            tx("2", 300_000L, TxType.INCOME, "Papa"),
            tx("3", 200_000L, TxType.INCOME, "Maman"),
            tx("4", 100_000L, TxType.INCOME, ""),
            tx("5", 900_000L, TxType.EXPENSE, "Maman"),
        )

        val result = transactions.incomeByContributor()

        assertEquals(3, result.size)
        assertEquals("Maman", result[0].contributor)
        assertEquals(700_000L, result[0].totalMinor)
        assertEquals(2, result[0].count)
        assertEquals("Papa", result[1].contributor)
        assertEquals(300_000L, result[1].totalMinor)
        assertEquals("Sans attribution", result[2].contributor)
        assertEquals(100_000L, result[2].totalMinor)
        assertTrue(result.none { it.contributor == "" })
    }
}
