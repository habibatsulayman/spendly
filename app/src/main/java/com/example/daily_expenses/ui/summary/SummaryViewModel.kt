package com.example.daily_expenses.ui.summary

import androidx.lifecycle.*
import com.example.daily_expenses.data.local.Expense
import com.example.daily_expenses.data.model.CategoryHelper
import com.example.daily_expenses.data.model.MonthlyAggregate
import com.example.daily_expenses.data.repository.ExpenseRepository
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*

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

class SummaryViewModel(private val repository: ExpenseRepository) : ViewModel() {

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

    private val _investmentSortedAmount = MutableStateFlow(0.0)
    private val _investmentSortedAt = MutableStateFlow(0L)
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
        _pastMonthsRevision.value = revision
    }

    fun selectMonth(year: Int, month: Int) {
        val cal = Calendar.getInstance().apply { set(year, month, 1) }
        _selectedMonth.value = AvailableMonth(
            label = monthLabelFormat.format(cal.time),
            year = year,
            month = month
        )
    }

    fun setInvestmentSortedAmount(amount: Double, sortedAt: Long = 0L) {
        _investmentSortedAmount.value = amount
        _investmentSortedAt.value = sortedAt
    }

    // ── Summary for selected month (Daily expenses + sorted Needs, Wants & Investment) ──
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val monthlySummary: StateFlow<MonthlySummary> = combine(
        _selectedMonth.flatMapLatest { selected ->
            repository.getExpensesForMonth(selected.year, selected.month)
        },
        _investmentSortedAmount,
        _investmentSortedAt
    ) { expenses, investAmount, investSortedAt ->
        buildSummary(expenses, investAmount, investSortedAt)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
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
        if (expense.bucket == "Investment" || expense.category.equals("Investment", ignoreCase = true)) {
            return "Investment"
        }

        // For daily expenses ("Expense"), always respect the user's explicit category choice
        // (only reclassifying legacy "Other" items that match Sadaqah or Personal Care).
        if (expense.bucket == "Expense") {
            return when {
                expense.category.equals("Food", ignoreCase = true) -> "Food"
                expense.category.equals("Transport", ignoreCase = true) -> "Transport"
                expense.category.equals("Data", ignoreCase = true) -> "Data"
                expense.category.equals("Personal Care", ignoreCase = true) -> "Personal Care"
                expense.category.equals("Sadaqah", ignoreCase = true) -> "Sadaqah"
                CategoryHelper.isSadaqahExpense(expense) -> "Sadaqah"
                CategoryHelper.isPersonalCareExpense(expense) -> "Personal Care"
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
        val nonIncomeExpenses = expenses.filter { it.bucket != "Income" }
        val baseCounted = nonIncomeExpenses.filter { isActualSpend(it) }

        val countedExpenses = if (investmentSortedAmount > 0.0) {
            val investExpense = Expense(
                id = -1L,
                amount = investmentSortedAmount,
                category = "Investment",
                description = "Set aside when pay lands",
                date = investmentSortedAt,
                bucket = "Investment",
                isSorted = true
            )
            if (investmentSortedAt > 0L) {
                (listOf(investExpense) + baseCounted).sortedByDescending { it.date }
            } else {
                listOf(investExpense) + baseCounted.sortedByDescending { it.date }
            }
        } else {
            baseCounted.sortedByDescending { it.date }
        }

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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
            val loggedIncome = byMonth[year to month]
                ?.filter { it.bucket == "Income" }
                ?.sumOf { it.amount } ?: 0.0
            val invested = investmentProvider?.invoke(year, month, loggedIncome) ?: 0.0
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
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AllTimeMilestones())
}

class SummaryViewModelFactory(private val repository: ExpenseRepository) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SummaryViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return SummaryViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
