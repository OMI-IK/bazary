package mg.bazary.budget.ai

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import mg.bazary.budget.TestApp
import mg.bazary.budget.data.repo.MemoryScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class AssistantEngineMemoryTest {

    @Test
    fun parseMemoryDraftsRespectsSharedToggleAndCategories() {
        val app = ApplicationProvider.getApplicationContext<Application>() as TestApp
        val engine = AssistantEngine(app.container)
        val raw = """
            ```json
            {"memories":[
              {"category":"préférence","title":" Préférence pain ","summary":"Achète du pain complet.","details_markdown":"Le samedi.","scope":"PARTAGEE"},
              {"category":"projets","title":"Projet vélo","summary":"Économiser 300 000 Ar.","details_markdown":"","scope":"PRIVEE"}
            ]}
            ```""".trimIndent()

        val sharedAllowed = engine.parseMemoryDrafts(raw, allowShared = true)
        assertEquals(2, sharedAllowed.size)
        assertEquals("Préférence pain", sharedAllowed[0].title)
        assertEquals("Préférences", sharedAllowed[0].category)
        assertEquals(MemoryScope.SHARED, sharedAllowed[0].scope)
        assertEquals("Projets", sharedAllowed[1].category)
        assertEquals(MemoryScope.PRIVATE, sharedAllowed[1].scope)

        val sharedDisabled = engine.parseMemoryDrafts(raw, allowShared = false)
        assertTrue(sharedDisabled.all { it.scope == MemoryScope.PRIVATE })
    }

    @Test
    fun parseMemoryDraftsIgnoresInvalidJson() {
        val app = ApplicationProvider.getApplicationContext<Application>() as TestApp
        val engine = AssistantEngine(app.container)
        assertTrue(engine.parseMemoryDrafts("pas de json", allowShared = true).isEmpty())
        assertTrue(engine.parseMemoryDrafts("""{"memories":[]}""", allowShared = true).isEmpty())
    }
}
