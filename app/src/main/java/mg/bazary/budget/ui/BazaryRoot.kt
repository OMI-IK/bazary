package mg.bazary.budget.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import mg.bazary.budget.ui.budgets.BudgetsScreen
import mg.bazary.budget.ui.foyer.FoyerScreen
import mg.bazary.budget.ui.home.HomeScreen
import mg.bazary.budget.ui.market.MarketScreen
import mg.bazary.budget.ui.recurring.RecurringScreen
import mg.bazary.budget.ui.reports.ReportsScreen
import mg.bazary.budget.ui.settings.SettingsScreen
import mg.bazary.budget.ui.transactions.TransactionEditScreen
import mg.bazary.budget.ui.transactions.TransactionsScreen

private data class TabItem(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val tabs = listOf(
    TabItem("home", "Accueil", Icons.Filled.Home),
    TabItem("budgets", "Budgets", Icons.Filled.AccountBalanceWallet),
    TabItem("transactions", "Journal", Icons.Filled.ReceiptLong),
    TabItem("reports", "Rapports", Icons.Filled.PieChart),
    TabItem("foyer", "Chat", Icons.Filled.Forum),
)

private val mainRoutes = tabs.map { it.route }.toSet()

@Composable
fun BazaryRoot() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            if (currentRoute in mainRoutes) {
                BazaryBottomBar(
                    currentRoute = currentRoute,
                    onSelect = { route -> navController.navigateToTab(route) },
                )
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(padding),
        ) {
            composable("home") {
                HomeScreen(
                    onAddTransaction = { navController.navigate("transaction") },
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenTransactions = { navController.navigateToTab("transactions") },
                    onOpenBudgets = { navController.navigateToTab("budgets") },
                )
            }
            composable("transactions") {
                TransactionsScreen(
                    onAddTransaction = { navController.navigate("transaction") },
                    onEditTransaction = { id -> navController.navigate("transaction?txId=$id") },
                )
            }
            composable("budgets") {
                BudgetsScreen(
                    onOpenRecurring = { navController.navigate("recurring") },
                    onOpenMarket = { navController.navigate("market") },
                )
            }
            composable("market") {
                MarketScreen(onBack = { navController.popBackStack() })
            }
            composable("reports") { ReportsScreen() }
            composable("foyer") {
                FoyerScreen(onOpenSettings = { navController.navigate("settings") })
            }
            composable("settings") {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenRecurring = { navController.navigate("recurring") },
                )
            }
            composable("recurring") {
                RecurringScreen(onBack = { navController.popBackStack() })
            }
            composable(
                route = "transaction?txId={txId}",
                arguments = listOf(
                    navArgument("txId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    },
                ),
            ) { entry ->
                TransactionEditScreen(
                    txId = entry.arguments?.getString("txId"),
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

@Composable
private fun BazaryBottomBar(
    currentRoute: String?,
    onSelect: (String) -> Unit,
) {
    NavigationBar {
        tabs.forEach { tab ->
            NavigationBarItem(
                selected = currentRoute == tab.route,
                onClick = { onSelect(tab.route) },
                icon = { Icon(tab.icon, contentDescription = tab.label) },
                label = {
                    Text(
                        text = tab.label,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
