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

data class DailySpendBar(
    val dayLabel: String,
    val fullDateLabel: String,
    val amount: Double,
    val isToday: Boolean
)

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

    private data class InvestmentSyncState(
        val amount: Double = 0.0,
        val sortedAt: Long = 0L
    )

    private val _investmentSync = MutableStateFlow(InvestmentSyncState())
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

    fun setInvestmentSortedAmount(amount: Double, sortedAt: Long = 0L) {
        val next = InvestmentSyncState(amount = amount, sortedAt = sortedAt)
        if (_investmentSync.value != next) {
            _investmentSync.value = next
        }
    }

    // ── Summary for selected month (Daily expenses + sorted Needs, Wants & Investment) ──
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val monthlySummary: StateFlow<MonthlySummary> = combine(
        _selectedMonth.flatMapLatest { selected ->
            repository.getExpensesForMonth(selected.year, selected.month)
        },
        _investmentSync
    ) { expenses, investSync ->
        buildSummary(expenses, investSync.amount, investSync.sortedAt)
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
    }.stateIn(viewModelScope, sharingStarted, AllTimeMilestones())

    // ── 7-Day Spending Rhythm ───────────────────────────────────────────────
    internal fun computeLast7DaysSpending(
        allExpenses: List<Expense>,
        today: SelectedDay = SelectedDay.today()
    ): List<DailySpendBar> {
        val dayFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val fullFmt = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
        val totalsByDay = allExpenses
            .filter { isActualSpend(it) }
            .groupBy { expense ->
                val cal = Calendar.getInstance().apply { timeInMillis = expense.date }
                Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
            }
            .mapValues { (_, list) -> list.sumOf { it.amount } }

        val days = mutableListOf<SelectedDay>()
        var cursor = today
        repeat(7) {
            days.add(cursor)
            cursor = cursor.previousDay()
        }
        days.reverse()

        return days.map { day ->
            val cal = day.toCalendar()
            val key = Triple(day.year, day.month, day.dayOfMonth)
            DailySpendBar(
                dayLabel = dayFmt.format(cal.time),
                fullDateLabel = fullFmt.format(cal.time),
                amount = totalsByDay[key] ?: 0.0,
                isToday = day == today
            )
        }
    }

    val last7DaysSpending: StateFlow<List<DailySpendBar>> = repository.getAllExpensesFlow()
        .map { allExpenses -> computeLast7DaysSpending(allExpenses) }
        .stateIn(viewModelScope, sharingStarted, emptyList())

    // ── Monthly Wrap-Up Reflection (shown only on the last day of the month) ─
    val monthlyWrapUp: StateFlow<String?> = combine(
        monthlySummary,
        pastMonths,
        _selectedMonth,
        _investmentSync
    ) { summary, past, selected, investSync ->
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
        buildMonthlyWrapUp(
            monthName = monthShortFmt.format(selCal.time),
            currentTotal = summary.totalAmount,
            previousMonthName = prevAggregate?.let { monthShortFmt.format(prevCal.time) },
            previousMonthTotal = prevAggregate?.totalAmount,
            investmentSortedAmount = investSync.amount,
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
