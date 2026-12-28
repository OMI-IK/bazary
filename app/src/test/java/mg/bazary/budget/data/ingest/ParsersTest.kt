package mg.bazary.budget.data.ingest

import mg.bazary.budget.core.stringsFor
import mg.bazary.budget.data.db.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ParsersTest {

    @Test
    fun parsesMvolaExpenseSms() {
        val result = BankMessageParser.parse(
            title = "MVola",
            body = "Vous avez paye 15 000 Ar chez Epicerie Tsena le 28/12/2026.",
        )
        assertNotNull(result)
        assertEquals(15_000L, result!!.amountMinor)
        assertEquals("MGA", result.currencyCode)
        assertEquals(TxType.EXPENSE, result.type)
        assertEquals("MVola", result.provider)
    }

    @Test
    fun parsesOrangeMoneyIncomeSms() {
        val result = BankMessageParser.parse(
            title = "Orange Money",
            body = "Vous avez recu 250.000 Ar de Jean Rakoto.",
        )
        assertNotNull(result)
        assertEquals(250_000L, result!!.amountMinor)
        assertEquals("MGA", result.currencyCode)
        assertEquals(TxType.INCOME, result.type)
        assertEquals("Orange Money", result.provider)
    }

    @Test
    fun parsesEuroDebitNotification() {
        val result = BankMessageParser.parse(
            title = "BNI",
            body = "Paiement carte de 12,50 EUR chez Carrefour.",
        )
        assertNotNull(result)
        assertEquals(1_250L, result!!.amountMinor)
        assertEquals("EUR", result.currencyCode)
        assertEquals(TxType.EXPENSE, result.type)
        assertEquals("BNI", result.provider)
    }

    @Test
    fun returnsNullWhenNoAmountPresent() {
        assertNull(BankMessageParser.parse(title = "MVola", body = "Bienvenue sur votre compte"))
    }

    @Test
    fun parsesReceiptTotalMerchantAndDate() {
        val raw = """
            SUPER U ANALAKELY
            Facture N° 1234
            28/12/2026
            Riz 5kg 20 000 Ar
            Huile 1L 12 000 Ar
            TOTAL A PAYER : 32 000 Ar
        """.trimIndent()
        val parsed = ReceiptParser.parse(raw)
        assertEquals("SUPER U ANALAKELY", parsed.merchant)
        assertEquals(32_000L, parsed.totalMinor)
        assertEquals("MGA", parsed.currencyCode)
        assertEquals(LocalDate.of(2026, 12, 28), parsed.date)
    }

    @Test
    fun switchesStringsBetweenFrenchAndMalagasy() {
        assertEquals("Réglages", stringsFor("fr").settingsTitle)
        assertEquals("Fikirakirana", stringsFor("mg").settingsTitle)
        assertEquals("Fandraisana", stringsFor("mg").tabHome)
    }
}
