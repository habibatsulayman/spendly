package com.example.daily_expenses

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.daily_expenses.ui.home.AddExpenseSheet
import com.example.daily_expenses.ui.home.HomeScreen
import com.example.daily_expenses.ui.home.HomeViewModel
import com.example.daily_expenses.ui.home.HomeViewModelFactory
import com.example.daily_expenses.ui.home.IncomeScreen
import com.example.daily_expenses.ui.home.LocalPrivacyMode
import com.example.daily_expenses.ui.home.SelectedDay
import com.example.daily_expenses.ui.home.WantsAndNeedsScreen
import com.example.daily_expenses.ui.summary.SummaryScreen
import com.example.daily_expenses.ui.summary.SummaryViewModel
import com.example.daily_expenses.ui.summary.SummaryViewModelFactory
import com.example.daily_expenses.ui.theme.SpendlyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as SpendlyApp).repository
        setContent {
            SpendlyTheme {
                SpendlyApp(repository)
            }
        }
    }
}

data class NavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun SpendlyApp(repository: com.example.daily_expenses.data.repository.ExpenseRepository) {
    val navController = rememberNavController()
    val navItems = listOf(
        NavItem("home", "Home", Icons.Outlined.Home),
        NavItem("budget_income", "Budget & Income", Icons.Outlined.AccountBalanceWallet),
        NavItem("wants_needs", "Wants & Needs", Icons.Outlined.Checklist),
        NavItem("insights", "Insights", Icons.Outlined.PieChart),
    )

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModelFactory(repository, LocalContext.current)
    )
    val summaryViewModel: SummaryViewModel = viewModel(
        factory = SummaryViewModelFactory(repository)
    )

    val editingExpense by homeViewModel.editingExpense.collectAsState()
    val selectedDay by homeViewModel.selectedDay.collectAsState()
    val selectedMonth by homeViewModel.selectedMonth.collectAsState()
    val budgetPlan by homeViewModel.budgetPlan.collectAsState()
    val budgetVersion by homeViewModel.budgetVersion.collectAsState()
    val totalLoggedIncome by homeViewModel.totalLoggedIncome.collectAsState()
    val privacyMode by homeViewModel.privacyMode.collectAsState()
    val savingsGoals by homeViewModel.savingsGoals.collectAsState()
    var showAddSheet by remember { mutableStateOf(false) }
    var addSheetInitialBucket by remember { mutableStateOf("Expense") }

    // Keep SummaryViewModel continuously synced in the background so switching to Insights
    // renders up-to-date totals immediately with zero flicker.
    LaunchedEffect(selectedMonth, budgetPlan, totalLoggedIncome, budgetVersion) {
        summaryViewModel.selectMonth(selectedMonth.year, selectedMonth.month)
        val entries = homeViewModel.getSortedInvestmentEntriesForMonth(
            selectedMonth.year,
            selectedMonth.month,
            totalLoggedIncome
        ).map { (label, pair) -> Triple(label, pair.first, pair.second) }
        summaryViewModel.setSortedInvestmentEntries(entries)
        summaryViewModel.setPastMonthInvestmentProvider(
            revision = budgetVersion,
            sortedMonthsProvider = { homeViewModel.getSortedInvestmentMonths() }
        ) { year, month, loggedIncome ->
            homeViewModel.getSortedInvestmentForMonth(year, month, loggedIncome)
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        homeViewModel.snackbarEvents.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = "Undo",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                event.onUndo()
            }
        }
    }

    LaunchedEffect(editingExpense) {
        if (editingExpense != null) {
            addSheetInitialBucket = editingExpense!!.bucket
            showAddSheet = true
        }
    }

    CompositionLocalProvider(LocalPrivacyMode provides privacyMode) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    actionColor = MaterialTheme.colorScheme.primary,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)
                )
            }
        },
        bottomBar = {
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination

            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    navItems.forEach { item ->
                        val selected = currentDestination?.hierarchy?.any { it.route == item.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label
                                )
                            },
                            label = {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = Color.Transparent,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(innerPadding),
            enterTransition = { fadeIn(animationSpec = tween(110)) },
            exitTransition = { fadeOut(animationSpec = tween(90)) },
            popEnterTransition = { fadeIn(animationSpec = tween(110)) },
            popExitTransition = { fadeOut(animationSpec = tween(90)) }
        ) {
            composable("home") {
                HomeScreen(
                    viewModel = homeViewModel,
                    onAddClick = {
                        homeViewModel.setEditingExpense(null)
                        addSheetInitialBucket = "Expense"
                        showAddSheet = true
                    },
                    onAddIncomeClick = {
                        homeViewModel.setEditingExpense(null)
                        addSheetInitialBucket = "Income"
                        showAddSheet = true
                    },
                    onOpenWantsAndNeeds = {
                        navController.navigate("wants_needs") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable("budget_income") {
                IncomeScreen(
                    viewModel = homeViewModel,
                    onAddIncome = {
                        homeViewModel.setEditingExpense(null)
                        addSheetInitialBucket = "Income"
                        showAddSheet = true
                    }
                )
            }
            composable("wants_needs") {
                WantsAndNeedsScreen(
                    viewModel = homeViewModel,
                    onAddNeed = {
                        homeViewModel.setEditingExpense(null)
                        addSheetInitialBucket = "Needs"
                        showAddSheet = true
                    },
                    onAddWant = {
                        homeViewModel.setEditingExpense(null)
                        addSheetInitialBucket = "Wants"
                        showAddSheet = true
                    },
                    onAddInvestSave = {
                        homeViewModel.setEditingExpense(null)
                        addSheetInitialBucket = "Investment"
                        showAddSheet = true
                    },
                    onAddGoalTopUp = {
                        homeViewModel.setEditingExpense(null)
                        addSheetInitialBucket = "Savings"
                        showAddSheet = true
                    },
                    onOpenBudgetAndIncome = {
                        navController.navigate("budget_income") {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }
            composable("insights") {
                SummaryScreen(
                    summaryViewModel = summaryViewModel,
                    homeViewModel = homeViewModel
                )
            }
        }
    }

    if (showAddSheet) {
        val initialDayForSheet = remember(addSheetInitialBucket, selectedDay, selectedMonth) {
            if (addSheetInitialBucket == "Income") {
                val nowCal = java.util.Calendar.getInstance()
                if (nowCal.get(java.util.Calendar.YEAR) == selectedMonth.year &&
                    nowCal.get(java.util.Calendar.MONTH) == selectedMonth.month
                ) {
                    SelectedDay.today()
                } else {
                    SelectedDay(selectedMonth.year, selectedMonth.month, 1)
                }
            } else {
                selectedDay
            }
        }
        val initialIsRecurring = remember(editingExpense) {
            editingExpense?.let { it.bucket == "Needs" && homeViewModel.isRecurringNeed(it.category) } ?: false
        }
        AddExpenseSheet(
            editingExpense = editingExpense,
            initialBucket = addSheetInitialBucket,
            initialDay = initialDayForSheet,
            initialIsRecurring = initialIsRecurring,
            savingsGoals = savingsGoals,
            onDismiss = {
                showAddSheet = false
                homeViewModel.setEditingExpense(null)
            },
            onDelete = { expenseToDelete ->
                homeViewModel.deleteExpense(expenseToDelete)
            },
            onSave = { amount, category, description, bucket, dateMillis, isRecurring ->
                val editing = editingExpense
                if (editing != null) {
                    homeViewModel.updateExpense(
                        editing.copy(
                            amount = amount,
                            category = category,
                            description = description,
                            bucket = bucket,
                            date = dateMillis
                        ),
                        isRecurring = if (bucket == "Needs") isRecurring else null
                    )
                } else {
                    when (bucket) {
                        "Needs", "Wants", "Investment", "Savings" -> {
                            if (addSheetInitialBucket == "Expense" && bucket == "Savings") {
                                homeViewModel.ensureSavingsGoalExists(category)
                            }
                            homeViewModel.addPlannedItem(
                                title = category,
                                note = description,
                                amount = amount,
                                bucket = bucket,
                                isRecurring = bucket == "Needs" && isRecurring,
                                timestamp = if (addSheetInitialBucket == "Expense" && bucket == "Savings") dateMillis else null,
                                isSorted = addSheetInitialBucket == "Expense" && bucket == "Savings"
                            )
                        }
                        "Income" -> {
                            homeViewModel.addIncome(
                                amount = amount,
                                source = category,
                                note = description,
                                timestamp = dateMillis
                            )
                        }
                        else -> {
                            homeViewModel.addDailyExpense(
                                amount = amount,
                                category = category,
                                description = description,
                                timestamp = dateMillis
                            )
                        }
                    }
                }
                showAddSheet = false
            }
        )
    }
    }
}
