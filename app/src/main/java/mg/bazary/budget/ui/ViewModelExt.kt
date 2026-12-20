package mg.bazary.budget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import mg.bazary.budget.AppContainer
import mg.bazary.budget.BazaryApp

/**
 * Crée un ViewModel en lui injectant le graphe de dépendances de l'application.
 */
@Composable
inline fun <reified T : ViewModel> bazaryViewModel(
    key: String? = null,
    noinline create: (AppContainer) -> T,
): T {
    val container = (LocalContext.current.applicationContext as BazaryApp).container
    return viewModel(
        key = key,
        factory = viewModelFactory {
            initializer { create(container) }
        },
    )
}
