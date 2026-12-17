package com.example.daily_expenses.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.daily_expenses.data.local.Expense
import com.example.daily_expenses.ui.theme.SpendlyThemeExtras
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WantsAndNeedsScreen(
    viewModel: HomeViewModel,
    onAddNeed: () -> Unit,
    onAddWant: () -> Unit,
    onAddInvestSave: () -> Unit = {},
    onAddGoalTopUp: () -> Unit = {},
    onOpenBudgetAndIncome: () -> Unit = {}
) {
    val selectedMonth by viewModel.selectedMonth.collectAsState()
    val budgetPlan by viewModel.budgetPlan.collectAsState()
    val needsItems by viewModel.needsItems.collectAsState()
    val wantsItems by viewModel.wantsItems.collectAsState()
    val investmentItems by viewModel.investmentItems.collectAsState()
    val savingsItems by viewModel.savingsItems.collectAsState()
    val dailyNeedsSpent by viewModel.dailyNeedsSpent.collectAsState()
    val dailyWantsSpent by viewModel.dailyWantsSpent.collectAsState()
    val prevUnsorted by viewModel.previousMonthUnsortedItems.collectAsState()
    val recurringNeedTitles by viewModel.recurringNeedTitles.collectAsState()
    val savingsGoals by viewModel.savingsGoals.collectAsState()
    val savingsProgressByGoal by viewModel.savingsProgressByGoal.collectAsState()
    val efGoalTarget by viewModel.efGoalTarget.collectAsState()
    val efStartingBalance by viewModel.efStartingBalance.collectAsState()
    val totalEfSaved by viewModel.totalEfSaved.collectAsState()
    val haptic = LocalHapticFeedback.current

    var showEfGoalDialog by remember { mutableStateOf(false) }
    var showAddSavingsGoalDialog by remember { mutableStateOf(false) }
    var contributeGoal by remember { mutableStateOf<SavingsGoal?>(null) }

    var celebrationMessage by remember { mutableStateOf<String?>(null) }
    var celebrationTriggerId by remember { mutableIntStateOf(0) }

    LaunchedEffect(celebrationTriggerId) {
        if (celebrationTriggerId > 0) {
            delay(2800L)
            celebrationMessage = null
        }
    }

    fun triggerCelebration(message: String) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        celebrationMessage = message
        celebrationTriggerId += 1
    }

    val isEmptyState = !budgetPlan.hasBudget &&
        needsItems.isEmpty() &&
        wantsItems.isEmpty() &&
        dailyNeedsSpent == 0.0 &&
        dailyWantsSpent == 0.0

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
        // ── Top Bar: "Wants & Needs" ────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Wants & Needs",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // ── Month Selector: < October 2026 > ────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.selectPreviousMonth() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Previous month",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = selectedMonth.label,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            IconButton(onClick = { viewModel.selectNextMonth() }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Next month",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (isEmptyState) {
            // ── Empty State (Pages 9 & 12) ──────────────────────────────────
            val prevMonthName = selectedMonth.previous().shortMonthName
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Checklist,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(34.dp)
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = "Nothing planned for ${selectedMonth.shortMonthName}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "List what you need and what you want this month. Tick each one off when it is sorted.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(28.dp))

                Button(
                    onClick = onAddNeed,
                    modifier = Modifier
                        .fillMaxWidth(0.82f)
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text(
                        text = "+ Add a need",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onAddWant,
                    modifier = Modifier
                        .fillMaxWidth(0.82f)
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onBackground),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.onBackground
                    )
                ) {
                    Text(
                        text = "+ Add a want",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Carry over unsorted from $prevMonthName",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        textDecoration = TextDecoration.Underline
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.clickable {
                        if (prevUnsorted.isNotEmpty()) {
                            viewModel.carryOverUnsortedFromPreviousMonth()
                        } else {
                            onAddNeed()
                        }
                    }
                )
            }
        } else {
            val needsRaw = needsItems.filter { it.isSorted }.sumOf { it.amount } + dailyNeedsSpent
            val wantsRaw = wantsItems.filter { it.isSorted }.sumOf { it.amount } + dailyWantsSpent
            val allocation = calculateWantsAndNeedsAllocation(
                needsBudget = budgetPlan.needsBudget,
                wantsBudget = budgetPlan.wantsBudget,
                needsSortedRaw = needsRaw,
                wantsSortedRaw = wantsRaw
            )

            // ── Populated State (Pages 3 & 7) ───────────────────────────────
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                // NEEDS Section
                item {
                    val needsSpentTotal = needsRaw + allocation.wantsOverflowToNeeds
                    val needsOverage = (needsSpentTotal - budgetPlan.needsBudget).coerceAtLeast(0.0)
                    val needsWarning = if (budgetPlan.needsBudget > 0 && needsSpentTotal >= budgetPlan.needsBudget) {
                        if (needsOverage > 0) {
                            "No money left for needs — ${formatCurrency(needsOverage)} over your Needs budget."
                        } else {
                            "No money left for needs — your Needs budget is exhausted."
                        }
                    } else {
                        null
                    }

                    BucketChecklistSection(
                        headerLabel = "NEEDS",
                        budget = budgetPlan.needsBudget,
                        extraDailySpent = dailyNeedsSpent + allocation.wantsOverflowToNeeds,
                        clampLeftAtZero = true,
                        warningMessage = needsWarning,
                        subtitleSuffix = if (allocation.wantsOverflowToNeeds > 0) {
                            " · includes ${formatCurrency(allocation.wantsOverflowToNeeds)} from Wants"
                        } else {
                            ""
                        },
                        items = needsItems,
                        recurringTitles = recurringNeedTitles,
                        addLabel = "+ Add a need",
                        onToggleItem = { toggled ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val becomingSorted = !toggled.isSorted
                            val remainingUnsorted = needsItems.count { !it.isSorted && it.id != toggled.id }
                            viewModel.toggleExpenseSorted(toggled)
                            if (becomingSorted && needsItems.isNotEmpty() && remainingUnsorted == 0) {
                                triggerCelebration("Alhamdulillah — all ${selectedMonth.shortMonthName} Needs are sorted!")
                            }
                        },
                        onEditItem = { viewModel.setEditingExpense(it) },
                        onDeleteItem = { viewModel.deleteExpense(it) },
                        onAddClick = onAddNeed
                    )
                }

                // WANTS Section
                item {
                    val wantsWarning = if (allocation.isWantsExhausted) {
                        if (allocation.wantsOverflowToNeeds > 0) {
                            "No money left for wants — ${formatCurrency(allocation.wantsOverflowToNeeds)} has been deducted from your Needs budget."
                        } else {
                            "No money left for wants — any extra want will be deducted from your Needs budget."
                        }
                    } else {
                        null
                    }

                    BucketChecklistSection(
                        headerLabel = "WANTS",
                        budget = budgetPlan.wantsBudget,
                        extraDailySpent = dailyWantsSpent,
                        clampLeftAtZero = true,
                        warningMessage = wantsWarning,
                        items = wantsItems,
                        addLabel = "+ Add a want",
                        onToggleItem = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            viewModel.toggleExpenseSorted(it)
                        },
                        onEditItem = { viewModel.setEditingExpense(it) },
                        onDeleteItem = { viewModel.deleteExpense(it) },
                        onAddClick = onAddWant
                    )
                }

                // INVESTMENTS (30%) Checklist Section (EF + Mutual Funds only)
                item {
                    val isLegacySingleMode = budgetPlan.investmentSorted && investmentItems.isEmpty()

                    if (isLegacySingleMode) {
                        InvestmentCard(
                            amount = budgetPlan.investmentBudget,
                            ratio = budgetPlan.investmentRatio,
                            isSorted = budgetPlan.investmentSorted,
                            onToggle = {
                                val becomingSorted = !budgetPlan.investmentSorted
                                viewModel.toggleInvestmentSorted()
                                if (becomingSorted) {
                                    triggerCelebration("MashaAllah — ${selectedMonth.shortMonthName} Investment sorted!")
                                } else {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                            onEditBudget = onOpenBudgetAndIncome
                        )
                    } else {
                        BucketChecklistSection(
                            headerLabel = "INVESTMENTS (${budgetPlan.investmentRatio}%)",
                            budget = budgetPlan.investmentBudget,
                            items = investmentItems,
                            addLabel = "+ Add investment",
                            onToggleItem = { toggled ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val becomingSorted = !toggled.isSorted
                                val remainingUnsorted = investmentItems.count { !it.isSorted && it.id != toggled.id }
                                viewModel.toggleExpenseSorted(toggled)
                                if (becomingSorted && investmentItems.isNotEmpty() && remainingUnsorted == 0) {
                                    triggerCelebration("MashaAllah — all ${selectedMonth.shortMonthName} Investments sorted!")
                                } else if (becomingSorted) {
                                    triggerCelebration("MashaAllah — ${toggled.category} sorted!")
                                }
                            },
                            onEditItem = { viewModel.setEditingExpense(it) },
                            onDeleteItem = { viewModel.deleteExpense(it) },
                            onAddClick = onAddInvestSave
                        )
                    }
                }

                // GOALS / SINKING FUNDS (10%) Read-Only Accumulated Section
                item {
                    ReadOnlyGoalsSection(
                        headerLabel = "GOALS (${budgetPlan.goalsRatio}%)",
                        budget = budgetPlan.goalsBudget,
                        items = savingsItems
                    )
                }

                // Multi-Month EF & Savings Goals Progress Card
                item {
                    SavingsGoalsOverviewCard(
                        efGoalTarget = efGoalTarget,
                        totalEfSaved = totalEfSaved,
                        savingsGoals = savingsGoals,
                        savingsProgressByGoal = savingsProgressByGoal,
                        onEditEfGoal = { showEfGoalDialog = true },
                        onAddGoal = { showAddSavingsGoalDialog = true },
                        onDeleteGoal = { viewModel.deleteSavingsGoal(it.id) },
                        onContributeGoal = { goal -> contributeGoal = goal }
                    )
                }
            }
        }
        }

        if (showEfGoalDialog) {
            EfGoalDialog(
                currentEfTarget = efGoalTarget,
                currentEfStarting = efStartingBalance,
                onDismiss = { showEfGoalDialog = false },
                onSave = { efTarget, efStart ->
                    viewModel.setEfGoalSettings(efTarget, efStart)
                    showEfGoalDialog = false
                }
            )
        }

        if (showAddSavingsGoalDialog) {
            AddSavingsGoalDialog(
                onDismiss = { showAddSavingsGoalDialog = false },
                onSave = { name, target ->
                    viewModel.addSavingsGoal(name, target)
                    showAddSavingsGoalDialog = false
                }
            )
        }

        contributeGoal?.let { goal ->
            val sortedGoals = savingsItems.sumOf { it.amount }
            ContributeSavingsGoalDialog(
                goal = goal,
                suggestedAmount = (budgetPlan.goalsBudget - sortedGoals).coerceAtLeast(0.0),
                onDismiss = { contributeGoal = null },
                onSave = { amount, note ->
                    viewModel.addSavingsContribution(goal.name, amount, note)
                    contributeGoal = null
                }
            )
        }

        // ── Quiet Milestone Celebration Overlay ─────────────────────────────
        QuietCelebrationOverlay(
            message = celebrationMessage,
            triggerId = celebrationTriggerId,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 20.dp, end = 20.dp)
        )
    }
}

@Composable
private fun QuietCelebrationOverlay(
    message: String?,
    triggerId: Int,
    modifier: Modifier = Modifier
) {
    val burstProgress = remember { Animatable(0f) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val accentSoft = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)

    LaunchedEffect(triggerId) {
        if (triggerId > 0) {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
            )
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (message != null && burstProgress.value < 0.99f) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val t = burstProgress.value
                val alpha = (1f - t).coerceIn(0f, 1f)
                val count = 14
                for (i in 0 until count) {
                    val angle = (2.0 * Math.PI * i / count)
                    val radiusX = (42.dp.toPx() + (i % 3) * 18.dp.toPx()) * t
                    val radiusY = (20.dp.toPx() + (i % 2) * 14.dp.toPx()) * t
                    val px = cx + (cos(angle) * radiusX).toFloat()
                    val py = cy + (sin(angle) * radiusY).toFloat()
                    val dotRadius = (3.5.dp.toPx() * (1f - t * 0.45f))
                    drawCircle(
                        color = if (i % 2 == 0) primaryColor.copy(alpha = alpha) else accentSoft.copy(alpha = alpha),
                        radius = dotRadius,
                        center = Offset(px, py)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = message != null,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { -it / 2 },
            exit = fadeOut(tween(260)) + slideOutVertically(tween(240)) { -it / 2 }
        ) {
            Surface(
                shape = RoundedCornerShape(100.dp),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = message.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadOnlyGoalsSection(
    headerLabel: String,
    budget: Double,
    items: List<Expense>
) {
    val sortedItems = items.filter { it.isSorted }
    val sortedTotal = sortedItems.sumOf { it.amount }
    val rawLeft = budget - sortedTotal
    val left = rawLeft.coerceAtLeast(0.0)
    val isExhausted = budget > 0 && sortedTotal >= budget
    val overage = (sortedTotal - budget).coerceAtLeast(0.0)
    val progress = if (budget > 0) (sortedTotal / budget).toFloat().coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(durationMillis = 500),
        label = "goals_bucket_progress"
    )

    val groupedGoals = remember(sortedItems) {
        sortedItems
            .groupBy { it.category.trim().lowercase() }
            .values
            .map { group ->
                Triple(
                    group.first().category.trim().ifBlank { "Goal" },
                    group.sumOf { it.amount },
                    group.size
                )
            }
            .sortedByDescending { it.second }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (budget > 0) {
                    "${formatCurrency(left)} left"
                } else {
                    "${formatCurrency(sortedTotal)} sorted"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (isExhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (isExhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = if (budget > 0 && sortedTotal >= budget) {
                "${formatCurrency(budget)} sorted"
            } else {
                "${formatCurrency(sortedTotal)} sorted of ${formatCurrency(budget)}"
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (isExhausted) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = "Goals budget exhausted",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (overage > 0) {
                            "No money left for goals — ${formatCurrency(overage)} over your Goals budget."
                        } else {
                            "No money left for goals — your Goals budget is exhausted."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (groupedGoals.isEmpty()) {
                    Text(
                        text = "Log goal top-ups using the Goal category on the Home expense sheet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
                    )
                } else {
                    groupedGoals.forEachIndexed { index, (name, total, count) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = name,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (count > 1) {
                                    Text(
                                        text = "$count top-ups this month",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = formatCurrency(total),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (index < groupedGoals.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BucketChecklistSection(
    headerLabel: String,
    budget: Double,
    extraDailySpent: Double = 0.0,
    clampLeftAtZero: Boolean = false,
    subtitleSuffix: String = "",
    warningMessage: String? = null,
    items: List<Expense>,
    recurringTitles: Set<String> = emptySet(),
    addLabel: String,
    onToggleItem: (Expense) -> Unit,
    onEditItem: (Expense) -> Unit,
    onDeleteItem: (Expense) -> Unit,
    onAddClick: () -> Unit
) {
    val plannedSorted = items.filter { it.isSorted }.sumOf { it.amount }
    val sortedTotal = plannedSorted + extraDailySpent
    val rawLeft = budget - sortedTotal
    val left = if (clampLeftAtZero) rawLeft.coerceAtLeast(0.0) else rawLeft
    val progress = if (budget > 0) (sortedTotal / budget).toFloat().coerceIn(0f, 1f) else 0f
    val animatedProgress by animateFloatAsState(
        targetValue = progress,
        animationSpec = tween(600),
        label = "bucket_progress"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = headerLabel,
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (budget > 0) {
                    "${formatCurrency(abs(left), prefix = if (left < 0) "-₦" else "₦")} left"
                } else {
                    "${formatCurrency(sortedTotal)} sorted"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (warningMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(animatedProgress)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (warningMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        val dailyBreakdown = if (extraDailySpent > 0) {
            " (${formatCurrency(plannedSorted)} planned + ${formatCurrency(extraDailySpent)} daily)"
        } else {
            ""
        }
        val subtitleText = if (clampLeftAtZero && budget > 0 && sortedTotal >= budget) {
            "${formatCurrency(budget)} sorted$dailyBreakdown"
        } else {
            "${formatCurrency(sortedTotal)} sorted of ${formatCurrency(budget)}$dailyBreakdown$subtitleSuffix"
        }

        Text(
            text = subtitleText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (warningMessage != null) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = "Wants budget exhausted",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = warningMessage,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Checklist Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                items.forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onToggleItem(item) },
                                onLongClick = { onDeleteItem(item) }
                            )
                            .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SpendlyCheckbox(
                            checked = item.isSorted,
                            onCheckedChange = { onToggleItem(item) }
                        )

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onEditItem(item) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = item.category,
                                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (recurringTitles.contains(item.category.trim().lowercase())) {
                                    Surface(
                                        shape = RoundedCornerShape(100.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = "Monthly",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (item.description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = item.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = formatCurrency(item.amount),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        IconButton(
                            onClick = { onDeleteItem(item) },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete ${item.category}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline,
                        thickness = 1.dp
                    )
                }

                // "+ Add a need" / "+ Add a want" row at the bottom of the card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAddClick() }
                        .padding(horizontal = 18.dp, vertical = 15.dp)
                ) {
                    Text(
                        text = addLabel,
                        style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun InvestmentCard(
    amount: Double,
    ratio: Int,
    isSorted: Boolean,
    onToggle: () -> Unit,
    onEditBudget: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { if (amount > 0) onToggle() else onEditBudget() }
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SpendlyCheckbox(
                checked = isSorted,
                onCheckedChange = { if (amount > 0) onToggle() else onEditBudget() }
            )

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Investment",
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$ratio% · set aside when pay lands",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = formatCurrency(amount),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SavingsGoalsOverviewCard(
    efGoalTarget: Double,
    totalEfSaved: Double,
    savingsGoals: List<SavingsGoal>,
    savingsProgressByGoal: Map<String, Double>,
    onEditEfGoal: () -> Unit,
    onAddGoal: () -> Unit,
    onDeleteGoal: (SavingsGoal) -> Unit,
    onContributeGoal: (SavingsGoal) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GOALS TRACKER",
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 1.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "+ New goal",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onAddGoal() }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Emergency Fund (EF) cumulative tracker
                Surface(
                    onClick = onEditEfGoal,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Emergency Fund (EF)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (efGoalTarget > 0.0) {
                                    "${formatCurrency(totalEfSaved)} / ${formatCurrency(efGoalTarget)}"
                                } else {
                                    formatCurrency(totalEfSaved)
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (efGoalTarget > 0.0) {
                            val efProgress = (totalEfSaved / efGoalTarget).toFloat().coerceIn(0f, 1f)
                            Spacer(modifier = Modifier.height(6.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.outline)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(efProgress)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (efGoalTarget > 0.0) "Tap to update EF target or starting balance" else "Tap to set an EF target",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Multi-month Savings Goals (e.g. Crochet bag, Perfume, Skincare, Library fund)
                if (savingsGoals.isEmpty()) {
                    Text(
                        text = "Add a savings goal for multi-month purchases (e.g. Crochet bag, Perfume, Library fund).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    savingsGoals.forEach { goal ->
                        val savedSoFar = savingsProgressByGoal[goal.name.trim().lowercase()] ?: 0.0
                        val hasTarget = goal.targetAmount > 0.0
                        val progress = if (hasTarget) (savedSoFar / goal.targetAmount).toFloat().coerceIn(0f, 1f) else 0f
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = goal.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = if (hasTarget) {
                                            "${formatCurrency(savedSoFar)} / ${formatCurrency(goal.targetAmount)}"
                                        } else {
                                            formatCurrency(savedSoFar)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (hasTarget) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.outline)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(progress)
                                                .fillMaxHeight()
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (savedSoFar >= goal.targetAmount) {
                                            "Goal reached — MashaAllah!"
                                        } else {
                                            "All-time saved"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EfGoalDialog(
    currentEfTarget: Double,
    currentEfStarting: Double,
    onDismiss: () -> Unit,
    onSave: (efTarget: Double, efStarting: Double) -> Unit
) {
    var efTargetText by remember { mutableStateOf(if (currentEfTarget > 0) currentEfTarget.toLong().toString() else "") }
    var efStartText by remember { mutableStateOf(if (currentEfStarting > 0) currentEfStarting.toLong().toString() else "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Emergency Fund goal",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = efTargetText,
                    onValueChange = { efTargetText = it.filter { c -> c.isDigit() } },
                    label = { Text("Emergency Fund target (₦)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = efStartText,
                    onValueChange = { efStartText = it.filter { c -> c.isDigit() } },
                    label = { Text("Existing EF balance (₦, optional)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        efTargetText.toDoubleOrNull() ?: 0.0,
                        efStartText.toDoubleOrNull() ?: 0.0
                    )
                },
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun AddSavingsGoalDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, targetAmount: Double) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var targetText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "New savings goal",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Goal name (e.g. Crochet bag, Perfume)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { c -> c.isDigit() } },
                    label = { Text("Target amount (₦)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = targetText.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && amt > 0.0) onSave(name.trim(), amt)
                },
                enabled = name.isNotBlank() && (targetText.toDoubleOrNull() ?: 0.0) > 0.0,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Save goal")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ContributeSavingsGoalDialog(
    goal: SavingsGoal,
    suggestedAmount: Double,
    onDismiss: () -> Unit,
    onSave: (amount: Double, note: String) -> Unit
) {
    var amountText by remember {
        mutableStateOf(if (suggestedAmount > 0.0) suggestedAmount.toLong().toString() else "")
    }
    var noteText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Add to ${goal.name}",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() } },
                    label = { Text("Amount for this month (₦)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) onSave(amt, noteText.trim())
                },
                enabled = (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SpendlyCheckbox(
    checked: Boolean,
    onCheckedChange: () -> Unit
) {
    Surface(
        onClick = onCheckedChange,
        modifier = Modifier.size(26.dp),
        shape = RoundedCornerShape(6.dp),
        color = if (checked) MaterialTheme.colorScheme.primary else Color.Transparent,
        border = BorderStroke(
            1.5.dp,
            if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        if (checked) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = "Checked",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

// ─── Full-screen Budget Editor (Pages 11 & 14) ───────────────────────────────
@Composable
fun MonthlyBudgetScreenDialog(
    monthName: String,
    prevMonthName: String,
    currentPlan: MonthlyBudgetPlan,
    previousPlan: MonthlyBudgetPlan,
    incomeItems: List<Expense> = emptyList(),
    onAddIncome: () -> Unit = {},
    onDeleteIncome: (Expense) -> Unit = {},
    onDismiss: () -> Unit,
    onSave: (
        income: Double,
        needs: Double,
        wants: Double,
        investment: Double,
        goals: Double,
        needsRatio: Int,
        investmentRatio: Int,
        goalsRatio: Int,
        wantsRatio: Int
    ) -> Unit
) {
    var incomeText by remember(currentPlan.income) {
        mutableStateOf(if (currentPlan.income > 0) currentPlan.income.toLong().toString() else "")
    }
    var needsRatioText by remember {
        mutableStateOf(currentPlan.needsRatio.toString())
    }
    var investRatioText by remember {
        mutableStateOf(currentPlan.investmentRatio.toString())
    }
    var goalsRatioText by remember {
        mutableStateOf(currentPlan.goalsRatio.toString())
    }
    var wantsRatioText by remember {
        mutableStateOf(currentPlan.wantsRatio.toString())
    }
    var needsText by remember(currentPlan.needsBudget) {
        mutableStateOf(if (currentPlan.needsBudget > 0) currentPlan.needsBudget.toLong().toString() else "")
    }
    var wantsText by remember(currentPlan.wantsBudget) {
        mutableStateOf(if (currentPlan.wantsBudget > 0) currentPlan.wantsBudget.toLong().toString() else "")
    }
    var investText by remember(currentPlan.investmentBudget) {
        mutableStateOf(if (currentPlan.investmentBudget > 0) currentPlan.investmentBudget.toLong().toString() else "")
    }
    var goalsText by remember(currentPlan.goalsBudget) {
        mutableStateOf(if (currentPlan.goalsBudget > 0) currentPlan.goalsBudget.toLong().toString() else "")
    }
    var showCustomRatioRow by remember {
        mutableStateOf(
            currentPlan.needsRatio != 45 ||
                currentPlan.investmentRatio != 30 ||
                currentPlan.goalsRatio != 10 ||
                currentPlan.wantsRatio != 15
        )
    }

    val nRatio = needsRatioText.toIntOrNull() ?: 45
    val iRatio = investRatioText.toIntOrNull() ?: 30
    val gRatio = goalsRatioText.toIntOrNull() ?: 10
    val wRatio = wantsRatioText.toIntOrNull() ?: 15

    val incomeVal = incomeText.toDoubleOrNull() ?: 0.0
    val needsVal = needsText.toDoubleOrNull() ?: 0.0
    val wantsVal = wantsText.toDoubleOrNull() ?: 0.0
    val investVal = investText.toDoubleOrNull() ?: 0.0
    val goalsVal = goalsText.toDoubleOrNull() ?: 0.0
    val totalAllocated = needsVal + investVal + goalsVal + wantsVal
    val allocatedPct = if (incomeVal > 0) ((totalAllocated / incomeVal) * 100).toInt() else if (totalAllocated > 0) 100 else 0

    fun recalculateFromIncomeAndRatios(inc: Double, nr: Int, ir: Int, gr: Int, wr: Int) {
        if (inc > 0) {
            needsText = (inc * (nr / 100.0)).toLong().toString()
            investText = (inc * (ir / 100.0)).toLong().toString()
            goalsText = (inc * (gr / 100.0)).toLong().toString()
            wantsText = (inc * (wr / 100.0)).toLong().toString()
        }
    }

    val extras = SpendlyThemeExtras.colors

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // ── Header: < October budget ────────────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "$monthName budget",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ── Monthly income card ─────────────────────────────────────────
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (incomeItems.isNotEmpty()) "Total monthly income (${incomeItems.size} logged)" else "Monthly income (optional)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (showCustomRatioRow) "Use 45/30/10/15" else "Custom ratio",
                            style = MaterialTheme.typography.labelMedium.copy(
                                textDecoration = TextDecoration.Underline
                            ),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable {
                                if (showCustomRatioRow) {
                                    needsRatioText = "45"
                                    investRatioText = "30"
                                    goalsRatioText = "10"
                                    wantsRatioText = "15"
                                    recalculateFromIncomeAndRatios(incomeVal, 45, 30, 10, 15)
                                    showCustomRatioRow = false
                                } else {
                                    showCustomRatioRow = true
                                }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "₦",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            BasicTextField(
                                value = incomeText,
                                onValueChange = { value ->
                                    val clean = value.filter { it.isDigit() }
                                    incomeText = clean
                                    val inc = clean.toDoubleOrNull() ?: 0.0
                                    recalculateFromIncomeAndRatios(inc, nRatio, iRatio, gRatio, wRatio)
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.displaySmall.copy(
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box {
                                        if (incomeText.isEmpty()) {
                                            Text(
                                                text = "0",
                                                style = MaterialTheme.typography.displaySmall.copy(
                                                    fontSize = 34.sp,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }

                        Surface(
                            onClick = onAddIncome,
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = "+ Add income",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    if (incomeItems.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Spacer(modifier = Modifier.height(8.dp))
                        incomeItems.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (item.description.isNotBlank()) "${item.category} · ${item.description}" else item.category,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatCurrency(item.amount, prefix = "+₦"),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                IconButton(
                                    onClick = { onDeleteIncome(item) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete income",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (showCustomRatioRow) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RatioPillField(
                                label = "Needs %",
                                value = needsRatioText,
                                onValueChange = { v ->
                                    val clean = v.filter { it.isDigit() }.take(3)
                                    needsRatioText = clean
                                    recalculateFromIncomeAndRatios(incomeVal, clean.toIntOrNull() ?: 0, iRatio, gRatio, wRatio)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            RatioPillField(
                                label = "Invest %",
                                value = investRatioText,
                                onValueChange = { v ->
                                    val clean = v.filter { it.isDigit() }.take(3)
                                    investRatioText = clean
                                    recalculateFromIncomeAndRatios(incomeVal, nRatio, clean.toIntOrNull() ?: 0, gRatio, wRatio)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            RatioPillField(
                                label = "Goals %",
                                value = goalsRatioText,
                                onValueChange = { v ->
                                    val clean = v.filter { it.isDigit() }.take(3)
                                    goalsRatioText = clean
                                    recalculateFromIncomeAndRatios(incomeVal, nRatio, iRatio, clean.toIntOrNull() ?: 0, wRatio)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            RatioPillField(
                                label = "Wants %",
                                value = wantsRatioText,
                                onValueChange = { v ->
                                    val clean = v.filter { it.isDigit() }.take(3)
                                    wantsRatioText = clean
                                    recalculateFromIncomeAndRatios(incomeVal, nRatio, iRatio, gRatio, clean.toIntOrNull() ?: 0)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Fills the split below using $nRatio / $iRatio / $gRatio / $wRatio. You can edit any percentage or amount.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── 4-segment proportional bar (Needs / Investments / Goals / Wants) ─
            val nWeight = if (totalAllocated > 0) (needsVal / totalAllocated).toFloat().coerceAtLeast(0.05f) else (nRatio / 100f).coerceAtLeast(0.05f)
            val iWeight = if (totalAllocated > 0) (investVal / totalAllocated).toFloat().coerceAtLeast(0.05f) else (iRatio / 100f).coerceAtLeast(0.05f)
            val gWeight = if (totalAllocated > 0) (goalsVal / totalAllocated).toFloat().coerceAtLeast(0.05f) else (gRatio / 100f).coerceAtLeast(0.05f)
            val wWeight = if (totalAllocated > 0) (wantsVal / totalAllocated).toFloat().coerceAtLeast(0.05f) else (wRatio / 100f).coerceAtLeast(0.05f)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(CircleShape)
            ) {
                Box(
                    modifier = Modifier
                        .weight(nWeight)
                        .fillMaxHeight()
                        .background(extras.categories.getOrElse(0) { MaterialTheme.colorScheme.primary })
                )
                Box(
                    modifier = Modifier
                        .weight(iWeight)
                        .fillMaxHeight()
                        .background(extras.categories.getOrElse(1) { MaterialTheme.colorScheme.secondary })
                )
                Box(
                    modifier = Modifier
                        .weight(gWeight)
                        .fillMaxHeight()
                        .background(extras.categories.getOrElse(3) { MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) })
                )
                Box(
                    modifier = Modifier
                        .weight(wWeight)
                        .fillMaxHeight()
                        .background(extras.categories.getOrElse(2) { MaterialTheme.colorScheme.tertiary })
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Needs / Investments / Goals / Wants Split Card ──────────────
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    BudgetBucketInputRow(
                        dotColor = extras.categories.getOrElse(0) { MaterialTheme.colorScheme.primary },
                        title = "Needs",
                        ratioValue = needsRatioText,
                        onRatioChange = { v ->
                            val clean = v.filter { it.isDigit() }.take(3)
                            needsRatioText = clean
                            recalculateFromIncomeAndRatios(incomeVal, clean.toIntOrNull() ?: 0, iRatio, gRatio, wRatio)
                        },
                        value = needsText,
                        onValueChange = { needsText = it.filter { c -> c.isDigit() } }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    BudgetBucketInputRow(
                        dotColor = extras.categories.getOrElse(1) { MaterialTheme.colorScheme.secondary },
                        title = "Investments",
                        ratioValue = investRatioText,
                        onRatioChange = { v ->
                            val clean = v.filter { it.isDigit() }.take(3)
                            investRatioText = clean
                            recalculateFromIncomeAndRatios(incomeVal, nRatio, clean.toIntOrNull() ?: 0, gRatio, wRatio)
                        },
                        value = investText,
                        onValueChange = { investText = it.filter { c -> c.isDigit() } }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    BudgetBucketInputRow(
                        dotColor = extras.categories.getOrElse(3) { MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) },
                        title = "Goals",
                        ratioValue = goalsRatioText,
                        onRatioChange = { v ->
                            val clean = v.filter { it.isDigit() }.take(3)
                            goalsRatioText = clean
                            recalculateFromIncomeAndRatios(incomeVal, nRatio, iRatio, clean.toIntOrNull() ?: 0, wRatio)
                        },
                        value = goalsText,
                        onValueChange = { goalsText = it.filter { c -> c.isDigit() } }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    BudgetBucketInputRow(
                        dotColor = extras.categories.getOrElse(2) { MaterialTheme.colorScheme.tertiary },
                        title = "Wants",
                        ratioValue = wantsRatioText,
                        onRatioChange = { v ->
                            val clean = v.filter { it.isDigit() }.take(3)
                            wantsRatioText = clean
                            recalculateFromIncomeAndRatios(incomeVal, nRatio, iRatio, gRatio, clean.toIntOrNull() ?: 0)
                        },
                        value = wantsText,
                        onValueChange = { wantsText = it.filter { c -> c.isDigit() } }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)

                    // Allocated summary row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Allocated",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${formatCurrency(totalAllocated)} · $allocatedPct%",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // ── Copy previous month budget link ─────────────────────────────
            Text(
                text = "Copy $prevMonthName budget",
                style = MaterialTheme.typography.bodyMedium.copy(
                    textDecoration = TextDecoration.Underline
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .clickable {
                        if (previousPlan.hasBudget) {
                            incomeText = if (previousPlan.income > 0) previousPlan.income.toLong().toString() else ""
                            needsRatioText = previousPlan.needsRatio.toString()
                            investRatioText = previousPlan.investmentRatio.toString()
                            goalsRatioText = previousPlan.goalsRatio.toString()
                            wantsRatioText = previousPlan.wantsRatio.toString()
                            needsText = previousPlan.needsBudget.toLong().toString()
                            wantsText = previousPlan.wantsBudget.toLong().toString()
                            investText = previousPlan.investmentBudget.toLong().toString()
                            goalsText = previousPlan.goalsBudget.toLong().toString()
                        } else {
                            incomeText = "120000"
                            needsText = (120000 * (nRatio / 100.0)).toLong().toString()
                            investText = (120000 * (iRatio / 100.0)).toLong().toString()
                            goalsText = (120000 * (gRatio / 100.0)).toLong().toString()
                            wantsText = (120000 * (wRatio / 100.0)).toLong().toString()
                        }
                    }
            )

            Spacer(modifier = Modifier.height(28.dp))

            // ── Save budget button ──────────────────────────────────────────
            Button(
                onClick = {
                    val finalNeeds = if (needsVal > 0) needsVal else incomeVal * (nRatio / 100.0)
                    val finalInvest = if (investVal > 0) investVal else incomeVal * (iRatio / 100.0)
                    val finalGoals = if (goalsVal > 0) goalsVal else incomeVal * (gRatio / 100.0)
                    val finalWants = if (wantsVal > 0) wantsVal else incomeVal * (wRatio / 100.0)
                    onSave(incomeVal, finalNeeds, finalWants, finalInvest, finalGoals, nRatio, iRatio, gRatio, wRatio)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = "Save budget",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun RatioPillField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.background,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun BudgetBucketInputRow(
    dotColor: Color,
    title: String,
    ratioValue: String,
    onRatioChange: (String) -> Unit,
    value: String,
    onValueChange: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(dotColor)
            )
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(
                        value = ratioValue,
                        onValueChange = onRatioChange,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier.width(IntrinsicSize.Min)
                    )
                    Text(
                        text = "% of income",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier.width(130.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "₦",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.End,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                thickness = 1.dp
            )
        }
    }
}
