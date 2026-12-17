package com.example.daily_expenses.ui.home

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.daily_expenses.data.local.Expense
import com.example.daily_expenses.data.model.CategoryHelper
import java.util.*

@Composable
fun AddExpenseSheet(
    editingExpense: Expense?,
    initialBucket: String = "Expense", // "Expense", "Income", "Needs", "Wants", "Investment", or "Savings"
    initialDay: SelectedDay = SelectedDay.today(),
    initialIsRecurring: Boolean = false,
    savingsGoals: List<SavingsGoal> = emptyList(),
    onDismiss: () -> Unit,
    onDelete: ((Expense) -> Unit)? = null,
    onSave: (amount: Double, category: String, description: String, bucket: String, dateMillis: Long, isRecurring: Boolean) -> Unit
) {
    var activeBucket by remember(editingExpense, initialBucket) {
        mutableStateOf(editingExpense?.bucket ?: initialBucket)
    }
    val isInvestSave = activeBucket == "Investment" || activeBucket == "Savings"
    val isPlannedItem = activeBucket == "Needs" || activeBucket == "Wants" || isInvestSave
    val isIncome = activeBucket == "Income"
    var isRecurring by remember(editingExpense, initialIsRecurring) {
        mutableStateOf(initialIsRecurring)
    }

    var investType by remember(editingExpense, initialBucket) {
        mutableStateOf(
            when {
                editingExpense?.bucket == "Savings" || initialBucket == "Savings" -> "Savings"
                editingExpense?.category.equals("Mutual Funds", ignoreCase = true) -> "Mutual Funds"
                else -> "Emergency Fund"
            }
        )
    }

    val context = LocalContext.current
    var chosenDay by remember(editingExpense, initialDay) {
        mutableStateOf(
            if (editingExpense != null) {
                val cal = Calendar.getInstance().apply { timeInMillis = editingExpense.date }
                SelectedDay(
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH),
                    cal.get(Calendar.DAY_OF_MONTH)
                )
            } else {
                initialDay
            }
        )
    }

    var rawAmount by remember(editingExpense) {
        mutableStateOf(
            editingExpense?.amount?.let {
                if (it % 1.0 == 0.0) it.toLong().toString() else it.toString()
            } ?: ""
        )
    }

    var selectedCategory by remember(editingExpense) {
        mutableStateOf(
            if (editingExpense != null && activeBucket == "Expense" && CategoryHelper.predefinedCategories.contains(editingExpense.category))
                editingExpense.category
            else "Food"
        )
    }

    var selectedGoalName by remember(editingExpense, savingsGoals) {
        mutableStateOf(
            if (editingExpense != null && editingExpense.bucket == "Savings") {
                editingExpense.category
            } else {
                savingsGoals.firstOrNull()?.name ?: ""
            }
        )
    }

    var isCreatingNewGoal by remember(editingExpense) {
        mutableStateOf(false)
    }

    var selectedIncomeSource by remember(editingExpense) {
        mutableStateOf(
            if (editingExpense != null && activeBucket == "Income" && CategoryHelper.incomeSources.contains(editingExpense.category))
                editingExpense.category
            else "Salary"
        )
    }

    var itemTitle by remember(editingExpense) {
        mutableStateOf(if (editingExpense != null && isPlannedItem) editingExpense.category else "")
    }

    var noteText by remember(editingExpense) {
        mutableStateOf(editingExpense?.description ?: "")
    }

    fun openDatePicker() {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                chosenDay = SelectedDay(year, month, dayOfMonth)
            },
            chosenDay.year,
            chosenDay.month,
            chosenDay.dayOfMonth
        ).apply {
            if (!isIncome) {
                datePicker.maxDate = System.currentTimeMillis()
            }
        }.show()
    }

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
                .padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // ── Top Bar: Close 'X' on left, Centered title, Delete on right ─
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(24.dp)
                    )
                }

                val headerTitle = when {
                    editingExpense != null -> when (activeBucket) {
                        "Investment" -> "Edit investment"
                        "Savings" -> "Edit goal top-up"
                        else -> "Edit ${activeBucket.lowercase()}"
                    }
                    activeBucket == "Needs" -> "Add a need"
                    activeBucket == "Wants" -> "Add a want"
                    activeBucket == "Investment" -> "Add investment"
                    activeBucket == "Savings" -> "Add goal top-up"
                    activeBucket == "Income" -> "Add income"
                    else -> "Add expense"
                }

                Text(
                    text = headerTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.align(Alignment.Center)
                )

                if (editingExpense != null && onDelete != null) {
                    IconButton(
                        onClick = {
                            onDelete(editingExpense)
                            onDismiss()
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Delete",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // ── Date Selector (for Daily Expense or Income) ─────────────────
            if (!isPlannedItem) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Date selector pill (so user can log an expense for any day they forgot!)
                    Surface(
                        onClick = { openDatePicker() },
                        shape = RoundedCornerShape(100.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarToday,
                                contentDescription = "Select date",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = if (chosenDay.isToday) "Today (${chosenDay.topBarLabel})"
                                       else if (chosenDay.isYesterday) "Yesterday (${chosenDay.topBarLabel})"
                                       else chosenDay.topBarLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // ── Formatted Amount Display ────────────────────────────────────
            val displayNumber = formatInputAmount(rawAmount)
            Text(
                text = "₦$displayNumber",
                style = MaterialTheme.typography.displayLarge.copy(
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(20.dp))

            // ── Category Pills (for Daily Expense), Source Pills (for Income), OR Item Title (for Needs/Wants) ──
            when {
                activeBucket == "Expense" -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                        ) {
                            CategoryHelper.predefinedCategories.forEach { cat ->
                                val chosen = selectedCategory == cat
                                Surface(
                                    onClick = { selectedCategory = cat },
                                    shape = RoundedCornerShape(100.dp),
                                    color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(
                                        1.dp,
                                        if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Text(
                                        text = cat,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }

                        if (selectedCategory == "Goal") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                            ) {
                                savingsGoals.forEach { goal ->
                                    val goalSelected = !isCreatingNewGoal && selectedGoalName.equals(goal.name, ignoreCase = true)
                                    Surface(
                                        onClick = {
                                            isCreatingNewGoal = false
                                            selectedGoalName = goal.name
                                        },
                                        shape = RoundedCornerShape(100.dp),
                                        color = if (goalSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(
                                            1.dp,
                                            if (goalSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                        )
                                    ) {
                                        Text(
                                            text = goal.name,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (goalSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                Surface(
                                    onClick = {
                                        isCreatingNewGoal = true
                                        selectedGoalName = ""
                                    },
                                    shape = RoundedCornerShape(100.dp),
                                    color = if (isCreatingNewGoal) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isCreatingNewGoal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                    )
                                ) {
                                    Text(
                                        text = "+ New goal",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isCreatingNewGoal) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            if (isCreatingNewGoal || savingsGoals.isEmpty()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                        Text(
                                            text = "New goal name",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        BasicTextField(
                                            value = selectedGoalName,
                                            onValueChange = { selectedGoalName = it },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            decorationBox = { inner ->
                                                Box {
                                                    if (selectedGoalName.isEmpty()) {
                                                        Text(
                                                            text = "e.g. Travel fund",
                                                            style = MaterialTheme.typography.bodyLarge,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                                        )
                                                    }
                                                    inner()
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                isIncome -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        CategoryHelper.incomeSources.forEach { src ->
                            val chosen = selectedIncomeSource == src
                            Surface(
                                onClick = { selectedIncomeSource = src },
                                shape = RoundedCornerShape(100.dp),
                                color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                border = BorderStroke(
                                    1.dp,
                                    if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            ) {
                                Text(
                                    text = src,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                )
                            }
                        }
                    }
                }
                isInvestSave -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                        ) {
                            listOf("Emergency Fund", "Mutual Funds", "Savings").forEach { option ->
                                val chosen = investType == option
                                Surface(
                                    onClick = {
                                        investType = option
                                        if (option == "Savings") {
                                            activeBucket = "Savings"
                                            if (itemTitle == "Emergency Fund" || itemTitle == "Mutual Funds") {
                                                itemTitle = ""
                                            }
                                        } else {
                                            activeBucket = "Investment"
                                            itemTitle = option
                                        }
                                    },
                                    shape = RoundedCornerShape(100.dp),
                                    color = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                    border = BorderStroke(
                                        1.dp,
                                        if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Text(
                                        text = option,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }

                        if (investType == "Savings") {
                            if (savingsGoals.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    savingsGoals.forEach { goal ->
                                        val selected = itemTitle.equals(goal.name, ignoreCase = true)
                                        Surface(
                                            onClick = { itemTitle = goal.name },
                                            shape = RoundedCornerShape(100.dp),
                                            color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
                                            border = BorderStroke(
                                                1.dp,
                                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                                            )
                                        ) {
                                            Text(
                                                text = goal.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Text(
                                        text = "Savings goal / item",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    BasicTextField(
                                        value = itemTitle,
                                        onValueChange = { itemTitle = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                                            color = MaterialTheme.colorScheme.onSurface
                                        ),
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        decorationBox = { innerTextField ->
                                            Box(modifier = Modifier.fillMaxWidth()) {
                                                if (itemTitle.isEmpty()) {
                                                    Text(
                                                        text = "e.g. Crochet bag, Perfume, Library fund",
                                                        style = MaterialTheme.typography.bodyLarge,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                                    )
                                                }
                                                innerTextField()
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
                else -> {
                    // Item Title Card for Needs/Wants
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Text(
                                text = if (activeBucket == "Needs") "Need item" else "Want item",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            BasicTextField(
                                value = itemTitle,
                                onValueChange = { itemTitle = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                decorationBox = { innerTextField ->
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        if (itemTitle.isEmpty()) {
                                            Text(
                                                text = if (activeBucket == "Needs") "e.g. Rent top-up, Groceries" else "e.g. New sneakers, Hair appointment",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            )
                                        }
                                        innerTextField()
                                    }
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // ── Note (optional) Box ─────────────────────────────────────────
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = "Note (optional)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    BasicTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        decorationBox = { innerTextField ->
                            Box(modifier = Modifier.fillMaxWidth()) {
                                if (noteText.isEmpty()) {
                                    Text(
                                        text = when {
                                            isIncome -> "e.g. October salary, From uncle, Freelance project"
                                            isPlannedItem -> "e.g. Market on Saturday"
                                            else -> "Lunch at the canteen"
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    )
                                }
                                innerTextField()
                            }
                        }
                    )
                }
            }

            if (activeBucket == "Needs") {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    onClick = { isRecurring = !isRecurring },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (isRecurring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Repeat every month",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Auto-add to your Needs checklist each month",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isRecurring,
                            onCheckedChange = { isRecurring = it }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // ── Custom 3x4 Keypad ───────────────────────────────────────────
            NumericKeypad(
                onDigit = { key ->
                    if (key == ".") {
                        if (!rawAmount.contains(".")) {
                            rawAmount = if (rawAmount.isEmpty()) "0." else "$rawAmount."
                        }
                    } else {
                        if (rawAmount == "0") {
                            rawAmount = key
                        } else if (rawAmount.length < 10) {
                            rawAmount += key
                        }
                    }
                },
                onBackspace = {
                    if (rawAmount.isNotEmpty()) {
                        rawAmount = rawAmount.dropLast(1)
                    }
                }
            )

            Spacer(modifier = Modifier.weight(1f))

            // ── Save Button ─────────────────────────────────────────────────
            Button(
                onClick = {
                    val amt = rawAmount.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        val isDailyGoal = activeBucket == "Expense" && selectedCategory == "Goal"
                        val finalBucket = if (isDailyGoal) "Savings" else activeBucket
                        val finalCategory = when {
                            isDailyGoal -> selectedGoalName.ifBlank { noteText.trim().ifBlank { "Goal" } }
                            isInvestSave -> {
                                if (investType == "Savings") itemTitle.ifBlank { "Savings" } else investType
                            }
                            isPlannedItem -> itemTitle.ifBlank { activeBucket }
                            isIncome -> selectedIncomeSource
                            else -> selectedCategory
                        }
                        val timestamp = if (chosenDay.isToday) {
                            System.currentTimeMillis()
                        } else {
                            chosenDay.toCalendar().timeInMillis
                        }
                        onSave(amt, finalCategory, noteText, finalBucket, timestamp, isRecurring)
                    }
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
                val buttonText = when {
                    editingExpense != null -> "Save changes"
                    activeBucket == "Needs" -> "Save need"
                    activeBucket == "Wants" -> "Save want"
                    isInvestSave -> "Save"
                    activeBucket == "Income" -> "Save income"
                    else -> "Save expense"
                }
                Text(
                    text = buttonText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun NumericKeypad(
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit
) {
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf(".", "0", "BACK")
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                row.forEach { key ->
                    Box(
                        modifier = Modifier
                            .size(width = 88.dp, height = 52.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (key == "BACK") onBackspace() else onDigit(key)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (key == "BACK") {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Backspace,
                                contentDescription = "Backspace",
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(24.dp)
                            )
                        } else {
                            Text(
                                text = key,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontSize = 26.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatInputAmount(raw: String): String {
    if (raw.isEmpty()) return "0"
    val parts = raw.split(".")
    val intPart = parts[0].toLongOrNull() ?: 0L
    val formattedInt = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(intPart)
    return if (parts.size > 1) {
        "$formattedInt.${parts[1]}"
    } else {
        formattedInt
    }
}
