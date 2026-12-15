package com.gzesl.masareef.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import android.net.Uri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.gzesl.masareef.data.model.ExpenseCategory
import com.gzesl.masareef.ui.navigation.MizanRoute
import com.gzesl.masareef.ui.navigation.topLevelDestinations
import com.gzesl.masareef.ui.screens.DebtsScreen
import com.gzesl.masareef.ui.screens.HomeScreen
import com.gzesl.masareef.ui.screens.ObligationsScreen
import com.gzesl.masareef.ui.screens.SettingsScreen
import com.gzesl.masareef.ui.sheets.ReceiptActions
import com.gzesl.masareef.ui.sheets.ReceiptScanSheet
import com.gzesl.masareef.ui.sheets.BankSmsParserSheet
import com.gzesl.masareef.ui.sheets.QuickExpenseSheet
import com.gzesl.masareef.ui.theme.EmeraldContainer
import com.gzesl.masareef.ui.theme.EmeraldPrimary
import com.gzesl.masareef.ui.theme.ObsidianBackground
import com.gzesl.masareef.ui.theme.ObsidianSurface
import com.gzesl.masareef.ui.theme.TextMuted
import com.gzesl.masareef.ui.viewmodel.MizanViewModel
import kotlinx.coroutines.launch

@Composable
fun MizanApp(
    viewModel: MizanViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showQuickExpenseSheet by remember { mutableStateOf(false) }
    var quickExpenseInitialCategory by remember { mutableStateOf(ExpenseCategory.GROCERIES) }
    var showSmsParserSheet by remember { mutableStateOf(false) }
    var showReceiptSheet by remember { mutableStateOf(false) }
    val sharedReceiptUri by viewModel.sharedReceiptUri.collectAsStateWithLifecycle()

    LaunchedEffect(uiState.statusMessage) {
        val msg = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearStatusMessage()
    }

    val isSettingsRoute = currentDestination?.hasRoute(MizanRoute.SettingsRoute::class) == true

    fun navigateToTab(route: MizanRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = ObsidianBackground,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (!isSettingsRoute) {
                    FloatingActionButton(
                        onClick = {
                            quickExpenseInitialCategory = ExpenseCategory.GROCERIES
                            showQuickExpenseSheet = true
                        },
                        containerColor = EmeraldPrimary,
                        contentColor = ObsidianBackground,
                        modifier = Modifier.testTag("fab_add_expense")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "تسجيل مصروف سريع"
                        )
                    }
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        tonalElevation = 0.dp
                    ) {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = EmeraldPrimary,
                                    selectedTextColor = EmeraldPrimary,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface
                    ) {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentDestination?.hasRoute(dest.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(dest.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = EmeraldPrimary,
                                    selectedTextColor = EmeraldPrimary,
                                    indicatorColor = EmeraldContainer,
                                    unselectedIconColor = TextMuted,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = MizanRoute.HomeRoute,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                    ) {
                        composable<MizanRoute.HomeRoute> {
                            HomeScreen(
                                uiState = uiState,
                                onOpenAddExpense = { cat ->
                                    quickExpenseInitialCategory = cat
                                    showQuickExpenseSheet = true
                                },
                                onOpenSmsParser = { showSmsParserSheet = true },
                                onOpenReceiptScanner = { showReceiptSheet = true },
                                onNavigateObligations = { navigateToTab(MizanRoute.ObligationsRoute) },
                                onNavigateDebts = { navigateToTab(MizanRoute.DebtsRoute) },
                                onDeleteExpense = viewModel::deleteExpense,
                                onChangeExpenseCategory = viewModel::updateExpenseCategory,
                                onAcceptPendingAlert = { viewModel.acceptPendingAlert(it) },
                                onDismissPendingAlert = viewModel::dismissPendingAlert,
                                onSaveFuelBudget = viewModel::updateFuelBudget,
                                onAddIncome = { amount, note, kind -> viewModel.addIncome(amount, note, kind) },
                                onUpdateIncome = { id, amount, note, kind -> viewModel.updateIncome(id, amount, note, kind) },
                                onDeleteIncome = viewModel::deleteIncome,
                                onSetIncomeKind = viewModel::setIncomeKind
                            )
                        }

                        composable<MizanRoute.ObligationsRoute> {
                            ObligationsScreen(
                                uiState = uiState,
                                onTogglePaid = viewModel::toggleObligationPaid,
                                onUpdateAmount = viewModel::updateObligationAmount,
                                onAddObligation = viewModel::addObligation,
                                onDeleteObligation = viewModel::deleteObligation
                            )
                        }

                        composable<MizanRoute.DebtsRoute> {
                            DebtsScreen(
                                uiState = uiState,
                                onAddDebt = viewModel::addDebt,
                                onUpdateInstallment = viewModel::updateDebtInstallment,
                                onLogPayment = viewModel::logDebtPayment,
                                onDeleteDebt = viewModel::deleteDebt
                            )
                        }

                        composable<MizanRoute.SettingsRoute> {
                            SettingsScreen(
                                uiState = uiState,
                                onSaveSalaryAndPayday = viewModel::updateSalaryAndPayday,
                                onUpdateAlertSettings = viewModel::updateAlertSettings,
                                onSaveFuelBudget = viewModel::updateFuelBudget,
                                onCheckForUpdates = viewModel::checkForUpdates,
                                onExportBackupJson = viewModel::exportBackupJson,
                                onImportBackupJson = viewModel::importBackupJson,
                                onShowMessage = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showQuickExpenseSheet) {
        QuickExpenseSheet(
            initialCategory = quickExpenseInitialCategory,
            onDismiss = { showQuickExpenseSheet = false },
            onSaveExpense = { amount, category, merchant, note ->
                viewModel.addExpense(amount, category, merchant, note)
            }
        )
    }

    // A receipt shared from another app opens the scanner straight away.
    val pendingShared = sharedReceiptUri
    if (showReceiptSheet || pendingShared != null) {
        ReceiptScanSheet(
            actions = ReceiptActions(
                scan = viewModel::scanReceiptText,
                findSaved = viewModel::findSavedReceipt,
                findMatch = viewModel::findMatchingExpense,
                save = viewModel::saveReceiptExpense
            ),
            sharedImageUri = pendingShared?.let { Uri.parse(it) },
            onDismiss = {
                showReceiptSheet = false
                viewModel.consumeSharedReceipt()
            }
        )
    }

    if (showSmsParserSheet) {
        BankSmsParserSheet(
            onDismiss = { showSmsParserSheet = false },
            onSaveParsedExpense = { amount, category, merchant, rawMsg ->
                viewModel.addExpense(
                    amount = amount,
                    category = category,
                    merchant = merchant,
                    note = "",
                    source = "SMS_PASTE",
                    rawMessage = rawMsg
                )
            }
        )
    }
}
