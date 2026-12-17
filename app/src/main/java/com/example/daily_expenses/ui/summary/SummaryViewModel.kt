package com.example.daily_expenses.ui.summary

import androidx.lifecycle.*
import com.example.daily_expenses.data.local.Expense
import com.example.daily_expenses.data.model.CategoryHelper
import com.example.daily_expenses.data.model.MonthlyAggregate
import com.example.daily_expenses.data.repository.ExpenseRepository
import com.example.daily_expenses.ui.home.SelectedDay
import com.example.daily_expenses.ui.home.formatAmount
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs
import kotlin.math.roundToInt

data class MonthlySummary(
    val totalAmount: Double,
    val transactionCount: Int,
    val categoryTotals: List<CategorySpend>,
    val transactions: List<Expense> = emptyList()
)

data class CategorySpend(
    val category: String,
    val amount: Double,
    val percentage: Float
)

data class AvailableMonth(
    val label: String,
    val year: Int,
    val month: Int
)

data class AllTimeMilestones(
    val totalInvested: Double = 0.0,
    val monthsInvested: Int = 0,
    val totalSadaqah: Double = 0.0,
    val sadaqahCount: Int = 0
)

internal fun computeSpendingPace(
    transactions: List<Expense>,
    selectedYear: Int,
    selectedMonth: Int,
    today: SelectedDay = SelectedDay.today()
): String? {
    // Exclude Investment set-asides so daily spending pace reflects actual day-to-day spending
    val spendOnly = transactions
        .filter { it.bucket != "Investment" }
        .sumOf { it.amount }
    if (spendOnly <= 0.0) return null

    // Future month -> no pace yet
    if (selectedYear > today.year || (selectedYear == today.year && selectedMonth > today.month)) {
        return null
    }

    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, selectedYear)
        set(Calendar.MONTH, selectedMonth)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)

    return if (selectedYear == today.year && selectedMonth == today.month) {
        val daysElapsed = today.dayOfMonth.coerceAtLeast(1)
        val avgPerDay = (spendOnly / daysElapsed).roundToInt().toDouble()
        val projected = (avgPerDay * daysInMonth).roundToInt().toDouble()
        "Avg ₦${formatAmount(avgPerDay)}/day · Pace: ₦${formatAmount(projected)} by month-end"
    } else {
        val avgPerDay = (spendOnly / daysInMonth).roundToInt().toDouble()
        "Avg ₦${formatAmount(avgPerDay)}/day across $daysInMonth days"
    }
}

internal fun isLastDayOfSelectedMonth(
    selectedYear: Int,
    selectedMonth: Int,
    today: SelectedDay = SelectedDay.today()
): Boolean {
    if (today.year != selectedYear || today.month != selectedMonth) return false
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, selectedYear)
        set(Calendar.MONTH, selectedMonth)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    return today.dayOfMonth == lastDay
}

internal fun buildMonthlyWrapUp(
    monthName: String,
    currentTotal: Double,
    previousMonthName: String?,
    previousMonthTotal: Double?,
    investmentSortedAmount: Double,
    sadaqahCount: Int
): String? {
    if (currentTotal <= 0.0) return null

    val parts = mutableListOf<String>()

    if (previousMonthName != null && previousMonthTotal != null && previousMonthTotal > 0.0) {
        val pctDiff = ((currentTotal - previousMonthTotal) / previousMonthTotal) * 100.0
        val roundedPct = abs(pctDiff).roundToInt()
        when {
            roundedPct == 0 -> parts.add("Your spending in $monthName is right in line with $previousMonthName")
            pctDiff < 0 -> parts.add("You spent $roundedPct% less than $previousMonthName")
            else -> parts.add("You spent $roundedPct% more than $previousMonthName")
        }
    } else {
        parts.add("You've tracked ₦${formatAmount(currentTotal)} in $monthName")
    }

    if (investmentSortedAmount > 0.0) {
        parts.add("set aside ₦${formatAmount(investmentSortedAmount)} for Investment")
    }

    if (sadaqahCount > 0) {
        val timesLabel = if (sadaqahCount == 1) "once" else "$sadaqahCount times"
        parts.add("gave Sadaqah $timesLabel")
    }

    val sentence = when (parts.size) {
        1 -> parts[0]
        2 -> "${parts[0]} and ${parts[1]}"
        else -> "${parts[0]}, ${parts[1]}, and ${parts[2]}"
    }

    return "$sentence — Alhamdulillah."
}

internal fun csvEscape(value: String): String {
    val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
    return if (needsQuotes) {
        "\"${value.replace("\"", "\"\"")}\""
    } else {
        value
    }
}

fun buildMonthlyTransactionsCsv(
    transactions: List<Expense>,
    categoryMapper: (Expense) -> String
): String {
    val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val timeFmt = SimpleDateFormat("h:mm a", Locale.US)
    val sb = StringBuilder()
    sb.appendLine("Date,Time,Category,Type,Note,Amount (NGN)")
    transactions.forEach { item ->
        val dateStr = if (item.date > 0L) dateFmt.format(Date(item.date)) else ""
        val timeStr = if (item.date > 0L) timeFmt.format(Date(item.date)) else ""
        val category = categoryMapper(item)
        val type = when (item.bucket) {
            "Expense" -> "Daily"
            "Needs" -> "Need"
            "Wants" -> "Want"
            "Savings" -> "Savings"
            "Investment" -> "Monthly plan"
            else -> item.bucket
        }
        val note = item.description.trim()
        val amount = if (item.amount % 1.0 == 0.0) {
            item.amount.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", item.amount)
        }
        sb.appendLine(
            listOf(
                csvEscape(dateStr),
                csvEscape(timeStr),
                csvEscape(category),
                csvEscape(type),
                csvEscape(note),
                amount
            ).joinToString(",")
        )
    }
    return sb.toString()
}

class SummaryViewModel(
    private val repository: ExpenseRepository,
    sharingStarted: SharingStarted = SharingStarted.Lazily
) : ViewModel() {

    private val monthLabelFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())

    private val now = Calendar.getInstance()
    private val _selectedMonth = MutableStateFlow(
        AvailableMonth(
            label = monthLabelFormat.format(now.time),
            year  = now.get(Calendar.YEAR),
            month = now.get(Calendar.MONTH)
        )
    )
    val selectedMonth: StateFlow<AvailableMonth> = _selectedMonth

    private val _sortedInvestmentEntries = MutableStateFlow<List<Triple<String, Double, Long>>>(emptyList())
    private val _pastMonthsRevision = MutableStateFlow(0L)
    private var pastMonthInvestmentProvider: ((year: Int, month: Int, loggedIncome: Double) -> Double)? = null
    private var sortedInvestmentMonthsProvider: (() -> List<Pair<Int, Int>>)? = null

    fun setPastMonthInvestmentProvider(
        revision: Long = 0L,
        sortedMonthsProvider: (() -> List<Pair<Int, Int>>)? = null,
        provider: (year: Int, month: Int, loggedIncome: Double) -> Double
    ) {
        pastMonthInvestmentProvider = provider
        sortedInvestmentMonthsProvider = sortedMonthsProvider
        if (_pastMonthsRevision.value != revision || revision == 0L) {
            _pastMonthsRevision.value = revision + 1L
        }
    }

    fun selectMonth(year: Int, month: Int) {
        val current = _selectedMonth.value
        if (current.year == year && current.month == month) return
        val cal = Calendar.getInstance().apply { set(year, month, 1) }
        _selectedMonth.value = AvailableMonth(
            label = monthLabelFormat.format(cal.time),
            year = year,
            month = month
        )
    }

    fun setSortedInvestmentEntries(entries: List<Triple<String, Double, Long>>) {
        if (_sortedInvestmentEntries.value != entries) {
            _sortedInvestmentEntries.value = entries
        }
    }

    fun setInvestmentSortedAmount(amount: Double, sortedAt: Long = 0L) {
        val next = if (amount > 0.0) listOf(Triple("Investment", amount, sortedAt)) else emptyList()
        setSortedInvestmentEntries(next)
    }

    // ── Summary for selected month (Daily expenses + sorted Needs, Wants & Invest/Save) ──
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val monthlySummary: StateFlow<MonthlySummary> = combine(
        _selectedMonth.flatMapLatest { selected ->
            repository.getExpensesForMonth(selected.year, selected.month)
        },
        _sortedInvestmentEntries
    ) { expenses, investEntries ->
        buildSummaryWithEntries(expenses, investEntries)
    }.stateIn(
        viewModelScope,
        sharingStarted,
        MonthlySummary(0.0, 0, emptyList(), emptyList())
    )

    internal fun isActualSpend(expense: Expense): Boolean {
        if (expense.bucket == "Income") return false
        return expense.bucket == "Expense" || expense.isSorted
    }

    private val foodKeywordRegex = Regex(
        "\\b(food|lunch|dinner|breakfast|grocer\\w*|meal|snack|restaurant)\\b",
        RegexOption.IGNORE_CASE
    )
    private val transportKeywordRegex = Regex(
        "\\b(transport|bus|cab|uber|bolt|fuel|fare|ride|taxi)\\b",
        RegexOption.IGNORE_CASE
    )
    private val dataKeywordRegex = Regex(
        "\\b(data|airtime|wifi|internet|mtn|airtel|glo)\\b",
        RegexOption.IGNORE_CASE
    )

    fun categoryForTransaction(expense: Expense): String = mapToStandardCategory(expense)

    internal fun mapToStandardCategory(expense: Expense): String {
        if (expense.bucket == "Investment") {
            return expense.category.ifBlank { "Investment" }
        }
        if (expense.bucket == "Savings") {
            return "Goals"
        }

        // For daily expenses ("Expense"), always respect the user's explicit category choice
        // (only reclassifying legacy "Other" items that match Sadaqah, Personal Care, or Transfers).
        if (expense.bucket == "Expense") {
            return when {
                expense.category.equals("Food", ignoreCase = true) -> "Food"
                expense.category.equals("Snacks", ignoreCase = true) -> "Snacks"
                expense.category.equals("Transport", ignoreCase = true) -> "Transport"
                expense.category.equals("Data", ignoreCase = true) -> "Data"
                expense.category.equals("Personal Care", ignoreCase = true) -> "Personal Care"
                expense.category.equals("Sadaqah", ignoreCase = true) -> "Sadaqah"
                expense.category.equals("Debt", ignoreCase = true) -> "Debt"
                expense.category.equals("Transfers", ignoreCase = true) -> "Transfers"
                CategoryHelper.isSadaqahExpense(expense) -> "Sadaqah"
                CategoryHelper.isPersonalCareExpense(expense) -> "Personal Care"
                CategoryHelper.isDebtExpense(expense) -> "Debt"
                CategoryHelper.isTransferExpense(expense) -> "Transfers"
                expense.category.equals("Other", ignoreCase = true) -> "Other"
                else -> expense.category.ifBlank { "Other" }
            }
        }

        // For planned Needs/Wants items, match whole-word keywords only so words like "Globus"
        // never false-match "bus" or "glo".
        val text = "${expense.category} ${expense.description}"
        return when {
            CategoryHelper.isSadaqahExpense(expense) -> "Sadaqah"
            CategoryHelper.isPersonalCareExpense(expense) -> "Personal Care"
            CategoryHelper.isTransferExpense(expense) -> "Transfers"
            expense.category.equals("Food", ignoreCase = true) || foodKeywordRegex.containsMatchIn(text) -> "Food"
            expense.category.equals("Transport", ignoreCase = true) || transportKeywordRegex.containsMatchIn(text) -> "Transport"
            expense.category.equals("Data", ignoreCase = true) || dataKeywordRegex.containsMatchIn(text) -> "Data"
            expense.category.equals("Other", ignoreCase = true) -> "Other"
            else -> expense.category.ifBlank { "Other" }
        }
    }

    internal fun buildSummary(
        expenses: List<Expense>,
        investmentSortedAmount: Double = 0.0,
        investmentSortedAt: Long = 0L
    ): MonthlySummary {
        val entries = if (investmentSortedAmount > 0.0) {
            listOf(Triple("Investment", investmentSortedAmount, investmentSortedAt))
        } else {
            emptyList()
        }
        return buildSummaryWithEntries(expenses, entries)
    }

    internal fun buildSummaryWithEntries(
        expenses: List<Expense>,
        investEntries: List<Triple<String, Double, Long>> = emptyList()
    ): MonthlySummary {
        val nonIncomeExpenses = expenses.filter { it.bucket != "Income" }
        val baseCounted = nonIncomeExpenses.filter { isActualSpend(it) }

        val syntheticInvest = investEntries
            .filter { it.second > 0.0 }
            .mapIndexed { idx, (label, amt, sortedAt) ->
                Expense(
                    id = -1L - idx,
                    amount = amt,
                    category = label,
                    description = "Set aside when pay lands",
                    date = sortedAt,
                    bucket = "Investment",
                    isSorted = true
                )
            }

        val datedSynthetic = syntheticInvest.filter { it.date > 0L }
        val timelessSynthetic = syntheticInvest.filter { it.date <= 0L }
        val countedExpenses = timelessSynthetic + (datedSynthetic + baseCounted).sortedByDescending { it.date }

        val total = countedExpenses.sumOf { it.amount }

        val grouped = countedExpenses.groupBy { mapToStandardCategory(it) }
            .map { (cat, list) ->
                val amt = list.sumOf { it.amount }
                CategorySpend(
                    category = cat,
                    amount = amt,
                    percentage = if (total > 0) (amt / total).toFloat() else 0f
                )
            }
            .sortedByDescending { it.amount }

        return MonthlySummary(
            totalAmount = total,
            transactionCount = countedExpenses.size,
            categoryTotals = grouped,
            transactions = countedExpenses
        )
    }

    // ── Past months aggregates ──────────────────────────────────────────────
    internal fun computePastMonths(
        allExpenses: List<Expense>,
        selected: AvailableMonth,
        investmentProvider: ((year: Int, month: Int, loggedIncome: Double) -> Double)? = pastMonthInvestmentProvider
    ): List<MonthlyAggregate> {
        return allExpenses
            .groupBy {
                val cal = Calendar.getInstance().apply { timeInMillis = it.date }
                "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.MONTH)}"
            }
            .mapNotNull { (key, list) ->
                val parts = key.split("-")
                val year = parts[0].toInt()
                val month = parts[1].toInt()
                // Only include months strictly before the currently selected month in "Past months"
                if (year > selected.year || (year == selected.year && month >= selected.month)) {
                    return@mapNotNull null
                }

                val loggedIncome = list.filter { it.bucket == "Income" }.sumOf { it.amount }
                val investSorted = investmentProvider?.invoke(year, month, loggedIncome) ?: 0.0

                val nonIncome = list.filter { it.bucket != "Income" }
                val counted = nonIncome.filter { isActualSpend(it) }
                val sum = counted.sumOf { it.amount } + investSorted
                if (sum <= 0.0) return@mapNotNull null

                val cal = Calendar.getInstance().apply { set(year, month, 1) }
                MonthlyAggregate(
                    month = monthLabelFormat.format(cal.time),
                    monthInt = month,
                    year = year,
                    totalAmount = sum
                )
            }
            .sortedWith(compareByDescending<MonthlyAggregate> { it.year }.thenByDescending { it.monthInt })
    }

    val pastMonths: StateFlow<List<MonthlyAggregate>> = combine(
        repository.getAllExpensesFlow(),
        _selectedMonth,
        _pastMonthsRevision
    ) { allExpenses, selected, _ ->
        computePastMonths(allExpenses, selected)
    }.stateIn(viewModelScope, sharingStarted, emptyList())

    // ── All-Time Milestones (Total Invested & Total Sadaqah, starting Nov 2026) ──
    private fun isMilestoneMonthIncluded(year: Int, month: Int): Boolean {
        return year > 2026 || (year == 2026 && month >= Calendar.NOVEMBER)
    }

    internal fun computeAllTimeMilestones(
        allExpenses: List<Expense>,
        investmentProvider: ((year: Int, month: Int, loggedIncome: Double) -> Double)? = pastMonthInvestmentProvider,
        extraInvestmentMonths: List<Pair<Int, Int>> = sortedInvestmentMonthsProvider?.invoke() ?: emptyList()
    ): AllTimeMilestones {
        val eligibleExpenses = allExpenses.filter { expense ->
            val cal = Calendar.getInstance().apply { timeInMillis = expense.date }
            isMilestoneMonthIncluded(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
        }

        val sadaqahExpenses = eligibleExpenses.filter {
            isActualSpend(it) && CategoryHelper.isSadaqahExpense(it)
        }
        val totalSadaqah = sadaqahExpenses.sumOf { it.amount }

        val byMonth = eligibleExpenses.groupBy {
            val cal = Calendar.getInstance().apply { timeInMillis = it.date }
            cal.get(Calendar.YEAR) to cal.get(Calendar.MONTH)
        }
        val allMonths = (byMonth.keys + extraInvestmentMonths.filter { (y, m) -> isMilestoneMonthIncluded(y, m) }).toSet()
        var totalInvested = 0.0
        var monthsInvested = 0
        allMonths.forEach { (year, month) ->
            val monthItems = byMonth[year to month].orEmpty()
            val loggedIncome = monthItems
                .filter { it.bucket == "Income" }
                .sumOf { it.amount }
            val investSaveFromItems = monthItems
                .filter { it.bucket == "Investment" && it.isSorted }
                .sumOf { it.amount }
            val invested = (investmentProvider?.invoke(year, month, loggedIncome) ?: 0.0) + investSaveFromItems
            if (invested > 0.0) {
                totalInvested += invested
                monthsInvested += 1
            }
        }

        return AllTimeMilestones(
            totalInvested = totalInvested,
            monthsInvested = monthsInvested,
            totalSadaqah = totalSadaqah,
            sadaqahCount = sadaqahExpenses.size
        )
    }

    val allTimeMilestones: StateFlow<AllTimeMilestones> = combine(
        repository.getAllExpensesFlow(),
        _pastMonthsRevision
    ) { allExpenses, _ ->
        computeAllTimeMilestones(allExpenses)
    }.stateIn(viewModelScope, sharingStarted, AllTimeMilestones())

    // ── Spending Pace (Avg/day & Projected Month-End) ───────────────────────
    val spendingPace: StateFlow<String?> = combine(
        monthlySummary,
        _selectedMonth
    ) { summary, selected ->
        computeSpendingPace(
            transactions = summary.transactions,
            selectedYear = selected.year,
            selectedMonth = selected.month
        )
    }.stateIn(viewModelScope, sharingStarted, null)

    // ── Monthly Wrap-Up Reflection (shown only on the last day of the month) ─
    val monthlyWrapUp: StateFlow<String?> = combine(
        monthlySummary,
        pastMonths,
        _selectedMonth,
        _sortedInvestmentEntries
    ) { summary, past, selected, investEntries ->
        if (!isLastDayOfSelectedMonth(selected.year, selected.month)) return@combine null
        val monthShortFmt = SimpleDateFormat("MMMM", Locale.getDefault())
        val selCal = Calendar.getInstance().apply { set(selected.year, selected.month, 1) }
        val prevCal = Calendar.getInstance().apply {
            set(selected.year, selected.month, 1)
            add(Calendar.MONTH, -1)
        }
        val prevYear = prevCal.get(Calendar.YEAR)
        val prevMonth = prevCal.get(Calendar.MONTH)
        val prevAggregate = past.firstOrNull { it.year == prevYear && it.monthInt == prevMonth }
        val sadaqahCount = summary.transactions.count {
            it.bucket != "Investment" && CategoryHelper.isSadaqahExpense(it)
        }
        val totalInvested = investEntries.sumOf { it.second } +
            summary.transactions.filter { it.bucket == "Investment" }.sumOf { it.amount }
        buildMonthlyWrapUp(
            monthName = monthShortFmt.format(selCal.time),
            currentTotal = summary.totalAmount,
            previousMonthName = prevAggregate?.let { monthShortFmt.format(prevCal.time) },
            previousMonthTotal = prevAggregate?.totalAmount,
            investmentSortedAmount = totalInvested,
            sadaqahCount = sadaqahCount
        )
    }.stateIn(viewModelScope, sharingStarted, null)
}

class SummaryViewModelFactory(private val repository: ExpenseRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SummaryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return SummaryViewModel(repository, SharingStarted.Eagerly) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
