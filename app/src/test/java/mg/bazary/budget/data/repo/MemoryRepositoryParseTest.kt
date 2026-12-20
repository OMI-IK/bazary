package mg.bazary.budget.data.repo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryRepositoryParseTest {

    private val repository = MemoryRepository(
        dao = object : mg.bazary.budget.data.db.MemoryEntryDao {
            override fun observePrivate(ownerUid: String) = throw UnsupportedOperationException()
            override fun observeShared() = throw UnsupportedOperationException()
            override suspend fun getPrivate(ownerUid: String) = emptyList<mg.bazary.budget.data.db.MemoryEntryEntity>()
            override suspend fun getShared() = emptyList<mg.bazary.budget.data.db.MemoryEntryEntity>()
            override suspend fun getAll() = emptyList<mg.bazary.budget.data.db.MemoryEntryEntity>()
            override suspend fun getById(id: String) = null
            override suspend fun upsert(entry: mg.bazary.budget.data.db.MemoryEntryEntity) = Unit
            override suspend fun deleteById(id: String) = Unit
            override suspend fun clearPrivate(ownerUid: String) = Unit
        },
    )

    @Test
    fun parsesExportedMarkdownWithMarkersAndPinned() {
        val markdown = """
            # Mémoire de Bazary — Mémoire personnelle

            ## Finances

            ### Objectif épargne voyage
            <!-- épinglé -->
            <!-- résumé -->
            Mettre de côté 500 000 Ar par mois pour Nosy Be.
            <!-- détails -->
            - Départ prévu en août
            - Compte commun

            ## Profil

            ### Prénom et ville
            <!-- résumé -->
            Vit à Antananarivo.
            <!-- détails -->

        """.trimIndent()

        val drafts = repository.parseMarkdown(markdown)

        assertEquals(2, drafts.size)
        assertEquals("Finances", drafts[0].category)
        assertEquals("Objectif épargne voyage", drafts[0].title)
        assertTrue(drafts[0].pinned)
        assertEquals("Mettre de côté 500 000 Ar par mois pour Nosy Be.", drafts[0].summary)
        assertEquals("- Départ prévu en août\n- Compte commun", drafts[0].detailsMarkdown)
        assertEquals("Profil", drafts[1].category)
        assertFalse(drafts[1].pinned)
        assertEquals("Vit à Antananarivo.", drafts[1].summary)
        assertEquals("", drafts[1].detailsMarkdown)
    }

    @Test
    fun parsesHandWrittenMarkdownAndNormalizesCategory() {
        val markdown = """
            ## Inconnue

            ### Facture JIRAMA
            Montant mensuel autour de 80 000 Ar.
            À payer avant le 10.
        """.trimIndent()

        val drafts = repository.parseMarkdown(markdown)

        assertEquals(1, drafts.size)
        assertEquals("Autres", drafts[0].category)
        assertEquals("Facture JIRAMA", drafts[0].title)
        assertEquals("Montant mensuel autour de 80 000 Ar.", drafts[0].summary)
        assertEquals("À payer avant le 10.", drafts[0].detailsMarkdown)
    }
}
