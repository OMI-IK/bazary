package mg.bazary.budget.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import mg.bazary.budget.BazaryApp
import mg.bazary.budget.data.prefs.AppSettings
import mg.bazary.budget.ui.budgets.BudgetsScreen
import mg.bazary.budget.ui.foyer.FoyerScreen
import mg.bazary.budget.ui.home.HomeScreen
import mg.bazary.budget.ui.market.MarketScreen
import mg.bazary.budget.ui.memory.MemoryScreen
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

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BazaryRoot(
    openChatSignal: Boolean = false,
    onOpenChatHandled: () -> Unit = {},
    onCheckUpdate: () -> Unit = {},
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val context = LocalContext.current
    val container = remember { (context.applicationContext as BazaryApp).container }
    val settings by container.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = AppSettings())
    val chatMessages by container.chatRepository.observeAll()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val unreadChat = chatMessages.count { it.createdAt > settings.chatLastReadAt }
    val imeVisible = WindowInsets.isImeVisible

    // Tap sur une notification : ouvre directement l'onglet Chat.
    LaunchedEffect(openChatSignal) {
        if (openChatSignal) {
            navController.navigateToTab("foyer")
            onOpenChatHandled()
        }
    }

    Scaffold(
        bottomBar = {
            // Pendant la saisie dans le chat, la barre d'onglets laisse la place
            // aux messages sur les petits écrans.
            if (currentRoute in mainRoutes && !(imeVisible && currentRoute == "foyer")) {
                BazaryBottomBar(
                    currentRoute = currentRoute,
                    unreadChat = unreadChat,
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
                FoyerScreen(
                    onOpenSettings = { navController.navigate("settings") },
                    onOpenMemory = { navController.navigate("memory") },
                )
            }
            composable("settings") {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenRecurring = { navController.navigate("recurring") },
                    onOpenMemory = { navController.navigate("memory") },
                    onCheckUpdate = onCheckUpdate,
                )
            }
            composable("memory") {
                MemoryScreen(onBack = { navController.popBackStack() })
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
    unreadChat: Int,
    onSelect: (String) -> Unit,
) {
    val strings = mg.bazary.budget.core.LocalAppStrings.current
    NavigationBar {
        tabs.forEach { tab ->
            val label = when (tab.route) {
                "home" -> strings.tabHome
                "budgets" -> strings.tabBudgets
                "transactions" -> strings.tabJournal
                "reports" -> strings.tabReports
                "foyer" -> strings.tabChat
                else -> tab.label
            }
            NavigationBarItem(
                selected = currentRoute == tab.route,
                onClick = { onSelect(tab.route) },
                icon = {
                    if (tab.route == "foyer" && unreadChat > 0) {
                        BadgedBox(
                            badge = {
                                Badge {
                                    Text(if (unreadChat > 99) "99+" else unreadChat.toString())
                                }
                            },
                        ) {
                            Icon(tab.icon, contentDescription = label)
                        }
                    } else {
                        Icon(tab.icon, contentDescription = label)
                    }
                },
                label = {
                    Text(
                        text = label,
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
