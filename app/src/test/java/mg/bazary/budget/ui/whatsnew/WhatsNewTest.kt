package mg.bazary.budget.ui.whatsnew

import androidx.test.core.app.ApplicationProvider
import mg.bazary.budget.TestApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = TestApp::class)
class WhatsNewTest {

    @Test
    fun loadsWhatsNewContentFromRawJson() {
        val app = ApplicationProvider.getApplicationContext<TestApp>()
        val content = WhatsNewRepository.load(app)
        assertTrue(content != null)
        assertEquals("0.3.11", content!!.version)
        assertEquals("Nouveautés Bazary 0.3.11", content.title)
        assertTrue(content.items.size >= 4)
        assertTrue(content.items.all { it.title.isNotBlank() && it.text.isNotBlank() })
    }
}
