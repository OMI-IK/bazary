package mg.bazary.budget.ui.settings

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import mg.bazary.budget.TestApp
import mg.bazary.budget.ui.BazaryRoot
import mg.bazary.budget.ui.theme.BazaryTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Reproduction du crash constaté à l'ouverture des Réglages, sans appareil :
 * l'application réelle (racine + navigation) est montée dans une JVM
 * Robolectric, puis on appuie sur l'engrenage comme sur le téléphone.
 * Toute exception fait échouer le test avec la stack trace complète.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = TestApp::class, qualifiers = "w411dp-h891dp-xhdpi")
class SettingsScreenTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun settingsScreenOpens() {
        compose.setContent {
            BazaryTheme {
                SettingsScreen(onBack = {}, onOpenRecurring = {})
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun openSettingsFromHome() {
        compose.setContent {
            BazaryTheme {
                BazaryRoot()
            }
        }
        compose.onNodeWithContentDescription("Réglages").performClick()
        compose.waitForIdle()
    }
}
