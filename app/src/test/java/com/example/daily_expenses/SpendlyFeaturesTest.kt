package com.example.daily_expenses

import com.example.daily_expenses.data.backup.SpendlyBackupData
import com.example.daily_expenses.data.backup.decodeBackupJson
import com.example.daily_expenses.data.backup.encodeBackupJson
import com.example.daily_expenses.data.local.Expense
import com.example.daily_expenses.data.local.ExpenseDao
import com.example.daily_expenses.data.model.CategoryHelper
import com.example.daily_expenses.data.repository.ExpenseRepository
import com.example.daily_expenses.notifications.computeNextReminderTriggerMillis
import com.example.daily_expenses.notifications.formatReminderTime
import com.example.daily_expenses.ui.home.IslamicQuotesProvider
import com.example.daily_expenses.ui.home.MonthYear
import com.example.daily_expenses.ui.home.MonthlyBudgetPlan
import com.example.daily_expenses.ui.home.RecurringNeedTemplate
import com.example.daily_expenses.ui.home.SavingsGoal
import com.example.daily_expenses.ui.home.SelectedDay
import com.example.daily_expenses.ui.home.calculateWantsAndNeedsAllocation
import com.example.daily_expenses.ui.home.computeLoggingStreak
import com.example.daily_expenses.ui.home.computeQuickLogSuggestions
import com.example.daily_expenses.ui.home.decodeRecurringNeeds
import com.example.daily_expenses.ui.home.decodeSavingsGoals
import com.example.daily_expenses.ui.home.encodeRecurringNeeds
import com.example.daily_expenses.ui.home.encodeSavingsGoals
import com.example.daily_expenses.ui.home.greetingForHour
import com.example.daily_expenses.ui.home.isCurrentOrFutureMonth
import com.example.daily_expenses.ui.summary.SummaryViewModel
import com.example.daily_expenses.ui.summary.buildMonthlyTransactionsCsv
import com.example.daily_expenses.ui.summary.buildMonthlyWrapUp
import com.example.daily_expenses.ui.summary.computeSpendingPace
import com.example.daily_expenses.ui.summary.isLastDayOfSelectedMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

/**
 * In-memory fake implementation of [ExpenseDao] for fast, deterministic unit tests.
 */
class FakeExpenseDao : ExpenseDao {
    private val itemsFlow = MutableStateFlow<List<Expense>>(emptyList())
    private var nextId = 1L

    override fun getAllExpenses(): Flow<List<Expense>> =
        itemsFlow.map { list -> list.sortedByDescending { it.date } }

    override fun getExpensesInRange(startTimestamp: Long, endTimestamp: Long): Flow<List<Expense>> =
        itemsFlow.map { list ->
            list.filter { it.date in startTimestamp..endTimestamp }
                .sortedByDescending { it.date }
        }

    override suspend fun insertExpense(expense: Expense) {
        val current = itemsFlow.value.toMutableList()
        if (expense.id == 0L) {
            current.add(expense.copy(id = nextId++))
        } else {
            val idx = current.indexOfFirst { it.id == expense.id }
            if (idx >= 0) {
                current[idx] = expense
            } else {
                current.add(expense)
            }
        }
        itemsFlow.value = current
    }

    override suspend fun deleteExpense(expense: Expense) {
        itemsFlow.value = itemsFlow.value.filterNot { it.id == expense.id }
    }

    override fun getTotalSpentInRange(startTimestamp: Long, endTimestamp: Long): Flow<Double> =
        getExpensesInRange(startTimestamp, endTimestamp).map { list -> list.sumOf { it.amount } }

    override fun getExpensesForDay(startOfDay: Long, endOfDay: Long): Flow<List<Expense>> =
        itemsFlow.map { list ->
            list.filter { it.date in startOfDay..endOfDay }
                .sortedByDescending { it.date }
        }

    override fun getTotalSpentForDay(startOfDay: Long, endOfDay: Long): Flow<Double> =
        getExpensesForDay(startOfDay, endOfDay).map { list -> list.sumOf { it.amount } }
}

class SpendlyFeaturesTest {

    private lateinit var fakeDao: FakeExpenseDao
    private lateinit var repository: ExpenseRepository

    @Before
    fun setUp() {
        fakeDao = FakeExpenseDao()
        repository = ExpenseRepository(fakeDao)
    }

    // ─── 1. Time-of-Day Welcome Greeting Tests ──────────────────────────────

    @Test
    fun `greetingForHour returns taslim greeting with endearing words for Habeebah`() {
        assertEquals("Assalamu alaykum, dear Habeebah", greetingForHour(6))
        assertEquals("Assalamu alaykum, Habeebah", greetingForHour(9))
        assertEquals("Assalamu alaykum, lovely", greetingForHour(13))
        assertEquals("Assalamu alaykum, sweet Habeebah", greetingForHour(15))
        assertEquals("Assalamu alaykum, Habibti", greetingForHour(19))
        assertEquals("Assalamu alaykum, dearest", greetingForHour(23))
        assertEquals("Assalamu alaykum, dearest", greetingForHour(2))
    }

    // ─── 2. Rotating Islamic Soul-Lifting Quotes Tests ──────────────────────

    @Test
    fun `IslamicQuotesProvider contains valid quotes and rotates every 3 hours in a loop`() {
        val quotes = IslamicQuotesProvider.quotes
        assertTrue("Expected at least 10 quotes", quotes.size >= 10)
        quotes.forEach { quote ->
            assertTrue("Quote text should not be blank", quote.text.isNotBlank())
            assertTrue("Quote reference should not be blank", quote.reference.isNotBlank())
        }

        val threeHoursMs = 3 * 60 * 60 * 1000L
        val baseTime = 1_730_000_000_000L - (1_730_000_000_000L % threeHoursMs) // aligned to start of 3h slot

        // Within the same 3-hour window, the quote remains the same
        val quoteAtStart = IslamicQuotesProvider.getQuoteForTime(baseTime)
        val quoteAfterOneHour = IslamicQuotesProvider.getQuoteForTime(baseTime + 60 * 60 * 1000L)
        val quoteAfterTwoHours = IslamicQuotesProvider.getQuoteForTime(baseTime + 2 * 60 * 60 * 1000L)
        assertEquals(quoteAtStart, quoteAfterOneHour)
        assertEquals(quoteAtStart, quoteAfterTwoHours)

        // After 3 hours, the quote advances to the next one
        val quoteAfterThreeHours = IslamicQuotesProvider.getQuoteForTime(baseTime + threeHoursMs)
        assertNotEquals(quoteAtStart, quoteAfterThreeHours)

        // Manual tap offset also advances to the next quote immediately
        val quoteWithManualTap = IslamicQuotesProvider.getQuoteForTime(baseTime, manualOffset = 1)
        assertEquals(quoteAfterThreeHours, quoteWithManualTap)

        // After cycling through all quotes.size * 3 hours, it loops back to the first quote
        val quoteAfterFullLoop = IslamicQuotesProvider.getQuoteForTime(baseTime + quotes.size * threeHoursMs)
        assertEquals(quoteAtStart, quoteAfterFullLoop)
    }

    // ─── 3. Deleting a Want, Need, Daily Expense, or Income ─────────────────

    @Test
    fun `deleting a Want or Need removes it from monthly items`() = runBlocking {
        val oct2026 = Calendar.getInstance().apply {
            set(2026, Calendar.OCTOBER, 15, 12, 0, 0)
        }.timeInMillis

        repository.addExpense(
            Expense(
                amount = 45000.0,
                category = "Rent",
                description = "Monthly rent",
                date = oct2026,
                bucket = "Needs",
                isSorted = false
            )
        )
        repository.addExpense(
            Expense(
                amount = 15000.0,
                category = "Sneakers",
                description = "Running shoes",
                date = oct2026,
                bucket = "Wants",
                isSorted = false
            )
        )

        val initialItems = repository.getExpensesForMonth(2026, Calendar.OCTOBER).first()
        assertEquals(2, initialItems.size)

        val wantItem = initialItems.first { it.bucket == "Wants" }
        repository.deleteExpense(wantItem)

        val afterDeletingWant = repository.getExpensesForMonth(2026, Calendar.OCTOBER).first()
        assertEquals(1, afterDeletingWant.size)
        assertEquals("Rent", afterDeletingWant.first().category)

        val needItem = afterDeletingWant.first { it.bucket == "Needs" }
        repository.deleteExpense(needItem)

        val afterDeletingNeed = repository.getExpensesForMonth(2026, Calendar.OCTOBER).first()
        assertTrue(afterDeletingNeed.isEmpty())
    }

    // ─── 4. Multiple Income Streams & 50:30:20 / Custom Ratio Calculation ───

    @Test
    fun `multiple income entries sum up and recalculate 50-30-20 and custom ratios accurately`() = runBlocking {
        assertEquals(
            listOf("Salary", "Gift / Dash", "Side Gig", "Other"),
            CategoryHelper.incomeSources
        )

        val oct2026 = Calendar.getInstance().apply {
            set(2026, Calendar.OCTOBER, 10, 10, 0, 0)
        }.timeInMillis

        // Log Salary (120,000), Gift / Dash (10,000), and Side Gig (20,000) -> Total 150,000
        repository.addExpense(
            Expense(amount = 120_000.0, category = "Salary", description = "Main job", date = oct2026, bucket = "Income")
        )
        repository.addExpense(
            Expense(amount = 10_000.0, category = "Gift / Dash", description = "From sister", date = oct2026 + 1000, bucket = "Income")
        )
        repository.addExpense(
            Expense(amount = 20_000.0, category = "Side Gig", description = "Design project", date = oct2026 + 2000, bucket = "Income")
        )

        val monthItems = repository.getExpensesForMonth(2026, Calendar.OCTOBER).first()
        val incomeItems = monthItems.filter { it.bucket == "Income" }
        val totalLoggedIncome = incomeItems.sumOf { it.amount }

        assertEquals(3, incomeItems.size)
        assertEquals(150_000.0, totalLoggedIncome, 0.001)

        // Default 50 / 30 / 20 (Needs 50%, Investment 30%, Wants 20%)
        val basePlan = MonthlyBudgetPlan(needsRatio = 50, investmentRatio = 30, wantsRatio = 20)
        val updatedPlan = basePlan.withLoggedIncome(totalLoggedIncome)

        assertEquals(150_000.0, updatedPlan.income, 0.001)
        assertEquals(75_000.0, updatedPlan.needsBudget, 0.001)      // 50% of 150,000
        assertEquals(45_000.0, updatedPlan.investmentBudget, 0.001) // 30% of 150,000
        assertEquals(30_000.0, updatedPlan.wantsBudget, 0.001)      // 20% of 150,000

        // Deleting one income entry (Side Gig 20,000) reduces total income to 130,000
        // where 30% Investment = 39,000
        val sideGig = incomeItems.first { it.category == "Side Gig" }
        repository.deleteExpense(sideGig)

        val remainingIncome = repository.getExpensesForMonth(2026, Calendar.OCTOBER).first()
            .filter { it.bucket == "Income" }
            .sumOf { it.amount }
        assertEquals(130_000.0, remainingIncome, 0.001)

        val planAt130k = basePlan.withLoggedIncome(remainingIncome)
        assertEquals(65_000.0, planAt130k.needsBudget, 0.001)       // 50% of 130,000
        assertEquals(39_000.0, planAt130k.investmentBudget, 0.001)  // 30% of 130,000
        assertEquals(26_000.0, planAt130k.wantsBudget, 0.001)       // 20% of 130,000

        // Custom ratio test: 60% Needs, 25% Investment, 15% Wants on 100,000
        val customPlan = MonthlyBudgetPlan(needsRatio = 60, investmentRatio = 25, wantsRatio = 15)
            .withLoggedIncome(100_000.0)
        assertEquals(60_000.0, customPlan.needsBudget, 0.001)
        assertEquals(25_000.0, customPlan.investmentBudget, 0.001)
        assertEquals(15_000.0, customPlan.wantsBudget, 0.001)
    }

    // ─── 5. Past-Day Date Selection & Forgotten Daily Expense Logging ───────

    @Test
    fun `SelectedDay navigates across days and logs forgotten expenses to the selected past date`() = runBlocking {
        val oct25 = SelectedDay(2026, Calendar.OCTOBER, 25)
        val oct24 = oct25.previousDay()
        val oct26 = oct25.nextDay()

        assertEquals(SelectedDay(2026, Calendar.OCTOBER, 24), oct24)
        assertEquals(SelectedDay(2026, Calendar.OCTOBER, 26), oct26)
        assertFalse(oct24.isToday)

        // Log a forgotten expense on Oct 24 and another on Oct 25
        repository.addExpense(
            Expense(
                amount = 2500.0,
                category = "Food",
                description = "Forgotten lunch on Oct 24",
                date = oct24.toCalendar().timeInMillis,
                bucket = "Expense",
                isSorted = true
            )
        )
        repository.addExpense(
            Expense(
                amount = 1200.0,
                category = "Transport",
                description = "Bus fare on Oct 25",
                date = oct25.toCalendar().timeInMillis,
                bucket = "Expense",
                isSorted = true
            )
        )

        val oct24Expenses = repository.getExpensesForDate(2026, Calendar.OCTOBER, 24).first()
        assertEquals(1, oct24Expenses.size)
        assertEquals("Forgotten lunch on Oct 24", oct24Expenses.first().description)
        assertEquals(2500.0, oct24Expenses.first().amount, 0.001)

        val oct25Expenses = repository.getExpensesForDate(2026, Calendar.OCTOBER, 25).first()
        assertEquals(1, oct25Expenses.size)
        assertEquals("Bus fare on Oct 25", oct25Expenses.first().description)
        assertEquals(1200.0, oct25Expenses.first().amount, 0.001)
    }

    @Test
    fun `MonthYear navigates across year boundaries properly`() {
        val jan2026 = MonthYear(2026, Calendar.JANUARY)
        val dec2025 = jan2026.previous()
        assertEquals(2025, dec2025.year)
        assertEquals(Calendar.DECEMBER, dec2025.month)

        val backToJan2026 = dec2025.next()
        assertEquals(jan2026, backToJan2026)
    }

    // ─── 6. Summary / Insights Excludes Income Entries ──────────────────────

    @Test
    fun `SummaryViewModel excludes Income entries from total spent and category breakdown`() {
        val summaryViewModel = SummaryViewModel(repository)
        val oct2026 = Calendar.getInstance().apply {
            set(2026, Calendar.OCTOBER, 18, 14, 0, 0)
        }.timeInMillis

        val entries = listOf(
            Expense(id = 1, amount = 120_000.0, category = "Salary", description = "October salary", date = oct2026, bucket = "Income", isSorted = true),
            Expense(id = 2, amount = 15_000.0, category = "Gift / Dash", description = "Cash gift", date = oct2026, bucket = "Income", isSorted = true),
            Expense(id = 3, amount = 3_500.0, category = "Food", description = "Jollof rice", date = oct2026, bucket = "Expense", isSorted = true),
            Expense(id = 4, amount = 1_500.0, category = "Transport", description = "Bolt ride", date = oct2026, bucket = "Expense", isSorted = true),
            Expense(id = 5, amount = 5_000.0, category = "Data", description = "MTN bundle", date = oct2026, bucket = "Needs", isSorted = true)
        )

        val summary = summaryViewModel.buildSummary(entries)

        // Only Food (3,500) + Transport (1,500) + sorted Data Need (5,000) = 10,000 should be counted
        assertEquals(10_000.0, summary.totalAmount, 0.001)
        assertEquals(3, summary.transactionCount)
        assertFalse(summary.categoryTotals.any { it.category == "Salary" || it.category == "Gift / Dash" })
    }

    // ─── 7. Wants Exhaustion Overflow Into Needs ────────────────────────────

    @Test
    fun `when Wants budget is exhausted excess is deducted from Needs and warning state is active`() {
        // Case 1: Wants not yet exhausted (20,000 sorted of 27,000)
        val withinBudget = calculateWantsAndNeedsAllocation(
            needsBudget = 67_500.0,
            wantsBudget = 27_000.0,
            needsSortedRaw = 10_000.0,
            wantsSortedRaw = 20_000.0
        )
        assertFalse(withinBudget.isWantsExhausted)
        assertEquals(0.0, withinBudget.wantsOverflowToNeeds, 0.001)
        assertEquals(7_000.0, withinBudget.wantsLeft, 0.001)
        assertEquals(57_500.0, withinBudget.needsLeft, 0.001)

        // Case 2: Wants exceeded (30,100 sorted of 27,000 -> 3,100 overflow deducted from Needs 67,500)
        val overflowed = calculateWantsAndNeedsAllocation(
            needsBudget = 67_500.0,
            wantsBudget = 27_000.0,
            needsSortedRaw = 0.0,
            wantsSortedRaw = 30_100.0
        )
        assertTrue(overflowed.isWantsExhausted)
        assertEquals(3_100.0, overflowed.wantsOverflowToNeeds, 0.001)
        assertEquals(0.0, overflowed.wantsLeft, 0.001)
        assertEquals(3_100.0, overflowed.effectiveNeedsSorted, 0.001)
        assertEquals(64_400.0, overflowed.needsLeft, 0.001)
    }

    // ─── 8. Sadaqah Category & Masjid / Ateeq Classification ────────────────

    @Test
    fun `Sadaqah category and masjid or ateeq expenses are deducted from Needs and grouped under Sadaqah`() {
        assertTrue(CategoryHelper.predefinedCategories.contains("Sadaqah"))

        val masjidExpense = Expense(amount = 2_000.0, category = "Other", description = "Masjid donation", bucket = "Expense")
        val ateeqExpense = Expense(amount = 5_000.0, category = "Other", description = "Ateeq", bucket = "Expense")
        val directSadaqah = Expense(amount = 1_000.0, category = "Sadaqah", description = "Friday charity", bucket = "Expense")
        val nonNeedOther = Expense(amount = 3_000.0, category = "Other", description = "Ice cream", bucket = "Expense")

        assertTrue(CategoryHelper.isSadaqahExpense(masjidExpense))
        assertTrue(CategoryHelper.isSadaqahExpense(ateeqExpense))
        assertTrue(CategoryHelper.isSadaqahExpense(directSadaqah))
        assertFalse(CategoryHelper.isSadaqahExpense(nonNeedOther))

        // Deducted from Needs (not Wants)
        assertTrue(CategoryHelper.isDailyNeedExpense(masjidExpense))
        assertTrue(CategoryHelper.isDailyNeedExpense(ateeqExpense))
        assertTrue(CategoryHelper.isDailyNeedExpense(directSadaqah))
        assertFalse(CategoryHelper.isDailyNeedExpense(nonNeedOther))

        val summaryViewModel = SummaryViewModel(repository)
        assertEquals("Sadaqah", summaryViewModel.mapToStandardCategory(masjidExpense))
        assertEquals("Sadaqah", summaryViewModel.mapToStandardCategory(ateeqExpense))
        assertEquals("Sadaqah", summaryViewModel.mapToStandardCategory(directSadaqah))
    }

    // ─── 9. Sorted Investment Reflects in Spent This Month & Transactions List ─

    @Test
    fun `when Investment is ticked as sorted it is included in Spent this month total and transactions list`() {
        val summaryViewModel = SummaryViewModel(repository)
        val nov2026 = Calendar.getInstance().apply {
            set(2026, Calendar.NOVEMBER, 10, 12, 0, 0)
        }.timeInMillis

        val entries = listOf(
            Expense(id = 1, amount = 10_000.0, category = "Crochet bag", description = "Part payment", date = nov2026, bucket = "Wants", isSorted = true),
            Expense(id = 2, amount = 5_000.0, category = "Skincare", description = "Part payment", date = nov2026, bucket = "Wants", isSorted = true),
            Expense(id = 3, amount = 12_000.0, category = "Type C Mac cord", description = "", date = nov2026, bucket = "Needs", isSorted = false)
        )

        // When Investment is NOT ticked yet (investmentSortedAmount = 0.0)
        val summaryWithoutInvest = summaryViewModel.buildSummary(entries, investmentSortedAmount = 0.0)
        assertEquals(15_000.0, summaryWithoutInvest.totalAmount, 0.001)
        assertEquals(2, summaryWithoutInvest.transactionCount)
        assertEquals(2, summaryWithoutInvest.transactions.size)

        // When Investment (e.g., 40,500) IS ticked as sorted with a specific timestamp (e.g., Dec 2026+)
        val tickedTimestamp = nov2026 + 3_600_000L // 1 hour later
        val summaryWithInvest = summaryViewModel.buildSummary(
            entries,
            investmentSortedAmount = 40_500.0,
            investmentSortedAt = tickedTimestamp
        )
        assertEquals(55_500.0, summaryWithInvest.totalAmount, 0.001)
        assertEquals(3, summaryWithInvest.transactionCount)
        assertEquals(3, summaryWithInvest.transactions.size)
        val investItem = summaryWithInvest.transactions.first { it.bucket == "Investment" }
        assertEquals(40_500.0, investItem.amount, 0.001)
        assertEquals(tickedTimestamp, investItem.date)
        assertTrue(summaryWithInvest.categoryTotals.any { it.category == "Investment" && it.amount == 40_500.0 })

        // When Investment is sorted for October / November 2026 (investmentSortedAt = 0L),
        // it has date = 0L (no date line shown) and stays at the top of the transaction list
        val summaryLegacyTimeless = summaryViewModel.buildSummary(
            entries,
            investmentSortedAmount = 40_500.0,
            investmentSortedAt = 0L
        )
        assertEquals(55_500.0, summaryLegacyTimeless.totalAmount, 0.001)
        assertEquals("Investment", summaryLegacyTimeless.transactions.first().bucket)
        assertEquals(0L, summaryLegacyTimeless.transactions.first().date)
    }

    @Test
    fun `pastMonths includes sorted Investment amount for each past month`() = runBlocking {
        val oct2026 = Calendar.getInstance().apply {
            set(2026, Calendar.OCTOBER, 15, 12, 0, 0)
        }.timeInMillis

        // October has 78,300 in expenses + 40,500 sorted investment = 118,800
        repository.addExpense(
            Expense(amount = 78_300.0, category = "Food", description = "October expenses", date = oct2026, bucket = "Expense", isSorted = true)
        )

        val summaryViewModel = SummaryViewModel(repository)
        val allExpenses = repository.getAllExpenses().first()
        val pastList = summaryViewModel.computePastMonths(
            allExpenses = allExpenses,
            selected = com.example.daily_expenses.ui.summary.AvailableMonth("November 2026", 2026, Calendar.NOVEMBER),
            investmentProvider = { year, month, _ ->
                if (year == 2026 && month == Calendar.OCTOBER) 40_500.0 else 0.0
            }
        )
        val octAggregate = pastList.first { it.year == 2026 && it.monthInt == Calendar.OCTOBER }
        assertEquals(118_800.0, octAggregate.totalAmount, 0.001)
    }

    @Test
    fun `pastMonths excludes future months and unsorted planned items`() = runBlocking {
        val oct2026 = Calendar.getInstance().apply {
            set(2026, Calendar.OCTOBER, 15, 12, 0, 0)
        }.timeInMillis
        val dec2026 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 1, 12, 0, 0)
        }.timeInMillis

        repository.addExpense(
            Expense(amount = 78_300.0, category = "Food", description = "October expenses", date = oct2026, bucket = "Expense", isSorted = true)
        )
        // Planned unsorted Needs/Wants and logged Income in December 2026
        repository.addExpense(
            Expense(amount = 130_000.0, category = "Salary", description = "December salary", date = dec2026, bucket = "Income", isSorted = true)
        )
        repository.addExpense(
            Expense(amount = 42_000.0, category = "Rent", description = "Planned December need", date = dec2026, bucket = "Needs", isSorted = false)
        )

        val summaryViewModel = SummaryViewModel(repository)
        val allExpenses = repository.getAllExpenses().first()

        // While viewing November 2026, December 2026 must NOT appear in pastMonths
        val pastFromNov = summaryViewModel.computePastMonths(
            allExpenses = allExpenses,
            selected = com.example.daily_expenses.ui.summary.AvailableMonth("November 2026", 2026, Calendar.NOVEMBER),
            investmentProvider = { year, month, _ ->
                if (year == 2026 && month == Calendar.OCTOBER) 40_500.0 else 0.0
            }
        )
        assertEquals(1, pastFromNov.size)
        assertEquals(Calendar.OCTOBER, pastFromNov.first().monthInt)
        assertFalse(pastFromNov.any { it.monthInt == Calendar.DECEMBER })

        // And when viewing December 2026 directly, unsorted planned items must not count as spent
        val decItems = repository.getExpensesForMonth(2026, Calendar.DECEMBER).first()
        val decSummary = summaryViewModel.buildSummary(decItems, investmentSortedAmount = 0.0)
        assertEquals(0.0, decSummary.totalAmount, 0.001)
    }

    // ─── 10. Personal Care Category & Migration Matching ────────────────────

    @Test
    fun `Personal Care category and hygiene items deduct from Needs without false positives`() {
        assertTrue(CategoryHelper.predefinedCategories.contains("Personal Care"))

        val hairExpense = Expense(amount = 1_000.0, category = "Other", description = "Hair", bucket = "Expense")
        val shampooExpense = Expense(amount = 3_500.0, category = "Other", description = "Shampoo & conditioner", bucket = "Expense")
        val skincareExpense = Expense(amount = 5_000.0, category = "Skincare", description = "Part payment", bucket = "Wants")
        val directPersonalCare = Expense(amount = 2_000.0, category = "Personal Care", description = "Soap & toothpaste", bucket = "Expense")
        val chairExpense = Expense(amount = 15_000.0, category = "Other", description = "Desk chair", bucket = "Expense")
        val notepadExpense = Expense(amount = 800.0, category = "Other", description = "Spiral notepad", bucket = "Expense")

        assertTrue(CategoryHelper.isPersonalCareExpense(hairExpense))
        assertTrue(CategoryHelper.isPersonalCareExpense(shampooExpense))
        assertTrue(CategoryHelper.isPersonalCareExpense(skincareExpense))
        assertTrue(CategoryHelper.isPersonalCareExpense(directPersonalCare))
        assertFalse("Desk chair must not match 'hair'", CategoryHelper.isPersonalCareExpense(chairExpense))
        assertFalse("Notepad must not match 'pad'", CategoryHelper.isPersonalCareExpense(notepadExpense))

        assertTrue(CategoryHelper.isDailyNeedExpense(hairExpense))
        assertTrue(CategoryHelper.isDailyNeedExpense(shampooExpense))
        assertTrue(CategoryHelper.isDailyNeedExpense(directPersonalCare))
        assertFalse(CategoryHelper.isDailyNeedExpense(chairExpense))

        val summaryViewModel = SummaryViewModel(repository)
        assertEquals("Personal Care", summaryViewModel.categoryForTransaction(hairExpense))
        assertEquals("Personal Care", summaryViewModel.categoryForTransaction(shampooExpense))
        assertEquals("Personal Care", summaryViewModel.categoryForTransaction(skincareExpense))
    }

    // ─── 11. All-Time Investment & Sadaqah Milestones ───────────────────────

    @Test
    fun `computeAllTimeMilestones aggregates total invested and total Sadaqah starting from November 2026`() {
        val oct2026 = Calendar.getInstance().apply { set(2026, Calendar.OCTOBER, 10, 12, 0, 0) }.timeInMillis
        val nov2026 = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 10, 12, 0, 0) }.timeInMillis
        val dec2026 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 2, 12, 0, 0) }.timeInMillis

        val allExpenses = listOf(
            // October 2026 should be excluded from milestones
            Expense(id = 1, amount = 500.0, category = "Sadaqah", description = "Ateeq", date = oct2026, bucket = "Expense", isSorted = true),
            // November & December 2026 should be included
            Expense(id = 2, amount = 2_000.0, category = "Sadaqah", description = "Masjid", date = nov2026, bucket = "Expense", isSorted = true),
            Expense(id = 3, amount = 1_000.0, category = "Sadaqah", description = "Ateeq", date = dec2026, bucket = "Expense", isSorted = true),
            Expense(id = 4, amount = 3_000.0, category = "Food", description = "Lunch", date = nov2026, bucket = "Expense", isSorted = true)
        )

        val summaryViewModel = SummaryViewModel(repository)
        val milestones = summaryViewModel.computeAllTimeMilestones(
            allExpenses = allExpenses,
            investmentProvider = { year, month, _ ->
                when (year to month) {
                    2026 to Calendar.OCTOBER -> 40_500.0
                    2026 to Calendar.NOVEMBER -> 42_000.0
                    2026 to Calendar.DECEMBER -> 39_000.0
                    else -> 0.0
                }
            },
            extraInvestmentMonths = listOf(2026 to Calendar.OCTOBER, 2026 to Calendar.DECEMBER)
        )

        // Only November (42,000) + December (39,000) = 81,000 (October's 40,500 excluded)
        assertEquals(81_000.0, milestones.totalInvested, 0.001)
        assertEquals(2, milestones.monthsInvested)
        // Only November (2,000) + December (1,000) = 3,000 (October's 500 excluded)
        assertEquals(3_000.0, milestones.totalSadaqah, 0.001)
        assertEquals(2, milestones.sadaqahCount)
    }

    // ─── 12. Recurring Monthly Needs Helpers ────────────────────────────────

    @Test
    fun `recurring needs encode and decode round-trip cleanly and only target current or future months`() {
        val templates = listOf(
            RecurringNeedTemplate(title = "Data", note = "Monthly data bundle", amount = 20_000.0),
            RecurringNeedTemplate(title = "Rent", note = "", amount = 50_000.0)
        )
        val encoded = encodeRecurringNeeds(templates)
        val decoded = decodeRecurringNeeds(encoded)
        assertEquals(templates, decoded)

        val dec2026Now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 2, 12, 0, 0) }
        assertFalse(isCurrentOrFutureMonth(MonthYear(2026, Calendar.NOVEMBER), dec2026Now))
        assertTrue(isCurrentOrFutureMonth(MonthYear(2026, Calendar.DECEMBER), dec2026Now))
        assertTrue(isCurrentOrFutureMonth(MonthYear(2027, Calendar.JANUARY), dec2026Now))
    }

    // ─── 13. Daily Log Reminder Scheduling Math & Time Formatting ───────────

    @Test
    fun `computeNextReminderTriggerMillis schedules today if upcoming or tomorrow if past`() {
        val afternoon = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 2, 15, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        // 8:30 PM is later today -> schedules for Dec 2 at 20:30
        val triggerToday = computeNextReminderTriggerMillis(afternoon, hour = 20, minute = 30)
        val todayCal = Calendar.getInstance().apply { timeInMillis = triggerToday }
        assertEquals(2, todayCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, todayCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, todayCal.get(Calendar.MINUTE))

        // 9:00 AM already passed today -> schedules for Dec 3 at 09:00
        val triggerTomorrow = computeNextReminderTriggerMillis(afternoon, hour = 9, minute = 0)
        val tomorrowCal = Calendar.getInstance().apply { timeInMillis = triggerTomorrow }
        assertEquals(3, tomorrowCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, tomorrowCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, tomorrowCal.get(Calendar.MINUTE))

        assertEquals("8:30 PM", formatReminderTime(20, 30))
        assertEquals("12:05 AM", formatReminderTime(0, 5))
        assertEquals("12:00 PM", formatReminderTime(12, 0))
    }

    // ─── 14. Strict Category Mapping (No False Substring / Other Rollup) ────

    @Test
    fun `explicit daily categories are respected and named categories never roll into Other`() {
        val nov2026 = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 25, 17, 28, 0) }.timeInMillis
        val summaryViewModel = SummaryViewModel(repository)

        val globusTransfer = Expense(id = 1, amount = 100.0, category = "Other", description = "Transfer to my Globus account", date = nov2026, bucket = "Expense", isSorted = true)
        val stecsTransfer = Expense(id = 2, amount = 500.0, category = "Other", description = "Transfer to Stecs", date = nov2026, bucket = "Expense", isSorted = true)
        val nikkahGift = Expense(id = 3, amount = 5_000.0, category = "Other", description = "Nikkah gift", date = nov2026, bucket = "Expense", isSorted = true)
        val transportToMasjid = Expense(id = 4, amount = 1_000.0, category = "Transport", description = "To masjid", date = nov2026, bucket = "Expense", isSorted = true)
        val transportToSalon = Expense(id = 5, amount = 1_500.0, category = "Transport", description = "To salon", date = nov2026, bucket = "Expense", isSorted = true)
        val sadaqahAteeq = Expense(id = 6, amount = 100.0, category = "Sadaqah", description = "Ateeq", date = nov2026, bucket = "Expense", isSorted = true)
        val food = Expense(id = 7, amount = 15_000.0, category = "Food", description = "Groceries", date = nov2026, bucket = "Expense", isSorted = true)
        val data = Expense(id = 8, amount = 20_000.0, category = "Data", description = "", date = nov2026, bucket = "Needs", isSorted = true)
        val personalCare = Expense(id = 9, amount = 4_000.0, category = "Personal Care", description = "Shampoo", date = nov2026, bucket = "Expense", isSorted = true)
        val crochetBag = Expense(id = 10, amount = 10_000.0, category = "Crochet bag", description = "Part payment", date = nov2026, bucket = "Wants", isSorted = true)

        // "Transfer to my Globus account" and "Transfer to Stecs" map to Transfers;
        // "Nikkah gift" remains in Other
        assertEquals("Transfers", summaryViewModel.categoryForTransaction(globusTransfer))
        assertEquals("Transfers", summaryViewModel.categoryForTransaction(stecsTransfer))
        assertEquals("Other", summaryViewModel.categoryForTransaction(nikkahGift))
        // Explicit Transport must stay Transport even if destination mentions masjid or salon
        assertEquals("Transport", summaryViewModel.categoryForTransaction(transportToMasjid))
        assertEquals("Transport", summaryViewModel.categoryForTransaction(transportToSalon))
        assertEquals("Sadaqah", summaryViewModel.categoryForTransaction(sadaqahAteeq))

        // Sadaqah must remain its own category, Transfers totals 600, and Other totals 5,000
        val summary = summaryViewModel.buildSummary(
            expenses = listOf(globusTransfer, stecsTransfer, nikkahGift, transportToMasjid, transportToSalon, sadaqahAteeq, food, data, personalCare, crochetBag),
            investmentSortedAmount = 40_500.0
        )
        val otherCategory = summary.categoryTotals.first { it.category == "Other" }
        val transfersCategory = summary.categoryTotals.first { it.category == "Transfers" }
        val sadaqahCategory = summary.categoryTotals.first { it.category == "Sadaqah" }
        val transportCategory = summary.categoryTotals.first { it.category == "Transport" }

        assertEquals(5_000.0, otherCategory.amount, 0.001)
        assertEquals(600.0, transfersCategory.amount, 0.001)
        assertEquals(100.0, sadaqahCategory.amount, 0.001)
        assertEquals(2_500.0, transportCategory.amount, 0.001)
    }

    // ─── 15. Logging Streak, Quick Log Suggestions, 7-Day Rhythm & Wrap-Up ──

    @Test
    fun `computeLoggingStreak counts consecutive days ending today or yesterday`() {
        val today = SelectedDay(2026, Calendar.DECEMBER, 9)
        val day8 = today.previousDay()
        val day7 = day8.previousDay()
        val day5 = day7.previousDay().previousDay() // gap on Dec 6

        val expensesWithToday = listOf(
            Expense(amount = 100.0, category = "Sadaqah", description = "Ateeq", date = today.toCalendar().timeInMillis, bucket = "Expense"),
            Expense(amount = 500.0, category = "Food", description = "Snack", date = day8.toCalendar().timeInMillis, bucket = "Expense"),
            Expense(amount = 1_000.0, category = "Transport", description = "Bus", date = day7.toCalendar().timeInMillis, bucket = "Expense"),
            Expense(amount = 2_000.0, category = "Food", description = "Lunch", date = day5.toCalendar().timeInMillis, bucket = "Expense")
        )
        assertEquals(3, computeLoggingStreak(expensesWithToday, today))

        // If today has no expense yet, streak ending yesterday is still preserved
        val expensesUntilYesterday = expensesWithToday.drop(1)
        assertEquals(2, computeLoggingStreak(expensesUntilYesterday, today))

        // Only Income entries do not count toward spending log streak
        val incomeOnly = listOf(
            Expense(amount = 130_000.0, category = "Salary", description = "", date = today.toCalendar().timeInMillis, bucket = "Income")
        )
        assertEquals(0, computeLoggingStreak(incomeOnly, today))
    }

    @Test
    fun `computeQuickLogSuggestions returns frequent repeated daily spends`() {
        val t = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 9, 10, 0, 0) }.timeInMillis
        val all = listOf(
            Expense(amount = 100.0, category = "Sadaqah", description = "Ateeq", date = t, bucket = "Expense"),
            Expense(amount = 100.0, category = "Sadaqah", description = "Ateeq", date = t - 86_400_000L, bucket = "Expense"),
            Expense(amount = 100.0, category = "Sadaqah", description = "Ateeq", date = t - 172_800_000L, bucket = "Expense"),
            Expense(amount = 1_000.0, category = "Transport", description = "", date = t, bucket = "Expense"),
            Expense(amount = 1_000.0, category = "Transport", description = "", date = t - 86_400_000L, bucket = "Expense"),
            Expense(amount = 4_500.0, category = "Food", description = "One-off dinner", date = t, bucket = "Expense"),
            Expense(amount = 130_000.0, category = "Salary", description = "", date = t, bucket = "Income"),
            Expense(amount = 130_000.0, category = "Salary", description = "", date = t - 86_400_000L, bucket = "Income")
        )

        val suggestions = computeQuickLogSuggestions(all, limit = 3)
        assertEquals(2, suggestions.size)
        assertEquals("Sadaqah", suggestions[0].category)
        assertEquals("Ateeq", suggestions[0].description)
        assertEquals(100.0, suggestions[0].amount, 0.001)
        assertEquals("Transport", suggestions[1].category)
        assertEquals(1_000.0, suggestions[1].amount, 0.001)
    }

    @Test
    fun `computeSpendingPace and buildMonthlyWrapUp produce accurate summaries`() {
        val today = SelectedDay(2026, Calendar.DECEMBER, 10)
        val expenses = listOf(
            // 30,000 spent over 10 days -> Avg 3,000/day, Pace 93,000 for 31-day December
            // (Investment 42,000 should be excluded from daily spending pace)
            Expense(amount = 20_000.0, category = "Food", description = "Groceries", date = today.toCalendar().timeInMillis, bucket = "Expense", isSorted = true),
            Expense(amount = 10_000.0, category = "Transport", description = "", date = today.previousDay().toCalendar().timeInMillis, bucket = "Expense", isSorted = true),
            Expense(amount = 42_000.0, category = "Investment", description = "", date = today.toCalendar().timeInMillis, bucket = "Investment", isSorted = true)
        )

        val currentPace = computeSpendingPace(
            transactions = expenses,
            selectedYear = 2026,
            selectedMonth = Calendar.DECEMBER,
            today = today
        )
        assertEquals("Avg ₦3,000/day · Pace: ₦93,000 by month-end", currentPace)

        // Past month shows average across full month days
        val pastPace = computeSpendingPace(
            transactions = listOf(Expense(amount = 60_000.0, category = "Food", description = "", date = 1L, bucket = "Expense", isSorted = true)),
            selectedYear = 2026,
            selectedMonth = Calendar.NOVEMBER,
            today = today
        )
        assertEquals("Avg ₦2,000/day across 30 days", pastPace)

        // Future month returns null
        assertEquals(
            null,
            computeSpendingPace(
                transactions = expenses,
                selectedYear = 2027,
                selectedMonth = Calendar.JANUARY,
                today = today
            )
        )

        val wrapUpLess = buildMonthlyWrapUp(
            monthName = "December",
            currentTotal = 86_000.0,
            previousMonthName = "November",
            previousMonthTotal = 100_000.0,
            investmentSortedAmount = 39_000.0,
            sadaqahCount = 12
        )
        assertEquals(
            "You spent 14% less than November, set aside ₦39,000 for Investment, and gave Sadaqah 12 times — Alhamdulillah.",
            wrapUpLess
        )

        val wrapUpFirstMonth = buildMonthlyWrapUp(
            monthName = "December",
            currentTotal = 50_000.0,
            previousMonthName = null,
            previousMonthTotal = null,
            investmentSortedAmount = 0.0,
            sadaqahCount = 1
        )
        assertEquals(
            "You've tracked ₦50,000 in December and gave Sadaqah once — Alhamdulillah.",
            wrapUpFirstMonth
        )

        // Wrap-up only shows on the last day of the month
        assertFalse(isLastDayOfSelectedMonth(2026, Calendar.DECEMBER, SelectedDay(2026, Calendar.DECEMBER, 9)))
        assertTrue(isLastDayOfSelectedMonth(2026, Calendar.DECEMBER, SelectedDay(2026, Calendar.DECEMBER, 31)))
        assertFalse(isLastDayOfSelectedMonth(2026, Calendar.NOVEMBER, SelectedDay(2026, Calendar.DECEMBER, 31)))
        assertTrue(isLastDayOfSelectedMonth(2026, Calendar.FEBRUARY, SelectedDay(2026, Calendar.FEBRUARY, 28)))
        assertFalse(isLastDayOfSelectedMonth(2028, Calendar.FEBRUARY, SelectedDay(2028, Calendar.FEBRUARY, 28)))
        assertTrue(isLastDayOfSelectedMonth(2028, Calendar.FEBRUARY, SelectedDay(2028, Calendar.FEBRUARY, 29)))
    }

    @Test
    fun `buildMonthlyTransactionsCsv formats transactions and escapes commas and quotes`() {
        val summaryViewModel = SummaryViewModel(repository)
        val dec2026 = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 9, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val items = listOf(
            Expense(id = 1, amount = 1500.0, category = "Food", description = "Bread, butter & \"tea\"", date = dec2026, bucket = "Expense", isSorted = true),
            Expense(id = 2, amount = 42000.0, category = "Investment", description = "Set aside when pay lands", date = 0L, bucket = "Investment", isSorted = true)
        )

        val csv = buildMonthlyTransactionsCsv(items) { summaryViewModel.categoryForTransaction(it) }
        val lines = csv.trim().lines()
        assertEquals(3, lines.size)
        assertEquals("Date,Time,Category,Type,Note,Amount (NGN)", lines[0])
        assertTrue(lines[1].startsWith("2026-12-10,9:30 AM,Food,Daily,\"Bread, butter & \"\"tea\"\"\",1500"))
        assertEquals(",,Investment,Monthly plan,Set aside when pay lands,42000", lines[2])
    }

    // ─── 16. Transfers Category & Wants Deduction ───────────────────────────

    @Test
    fun `Transfers category matches Globus and FB transfers and deducts from Wants`() {
        assertTrue(CategoryHelper.predefinedCategories.contains("Transfers"))

        val globus = Expense(amount = 5_000.0, category = "Other", description = "Transfer to my globus", bucket = "Expense")
        val fb = Expense(amount = 2_000.0, category = "Other", description = "Transfer to FB", bucket = "Expense")
        val directTransfer = Expense(amount = 1_000.0, category = "Transfers", description = "Stecs", bucket = "Expense")
        val nikkahGift = Expense(amount = 5_000.0, category = "Other", description = "Nikkah gift", bucket = "Expense")

        assertTrue(CategoryHelper.isTransferExpense(globus))
        assertTrue(CategoryHelper.isTransferExpense(fb))
        assertTrue(CategoryHelper.isTransferExpense(directTransfer))
        assertFalse(CategoryHelper.isTransferExpense(nikkahGift))

        // Deducted from Wants (not Needs)
        assertFalse(CategoryHelper.isDailyNeedExpense(globus))
        assertFalse(CategoryHelper.isDailyNeedExpense(fb))
        assertFalse(CategoryHelper.isDailyNeedExpense(directTransfer))

        val summaryViewModel = SummaryViewModel(repository)
        assertEquals("Transfers", summaryViewModel.categoryForTransaction(globus))
        assertEquals("Transfers", summaryViewModel.categoryForTransaction(fb))
        assertEquals("Transfers", summaryViewModel.categoryForTransaction(directTransfer))
    }

    // ─── 17. EF + Mutual Funds + Savings Goals & Backup JSON Round-Trip ─────

    @Test
    fun `MonthlyBudgetPlan splits 30pct into EF, Mutual Funds and Savings Goals`() {
        val plan = MonthlyBudgetPlan(
            needsRatio = 50,
            investmentRatio = 30,
            wantsRatio = 20,
            efSharePct = 40,
            mutualFundsSharePct = 35,
            savingsSharePct = 25
        ).withLoggedIncome(200_000.0)

        // 30% of 200,000 = 60,000 -> 40% EF (24,000), 35% Mutual Funds (21,000), 25% Savings (15,000)
        assertEquals(60_000.0, plan.investmentBudget, 0.001)
        assertEquals(24_000.0, plan.efBudget, 0.001)
        assertEquals(21_000.0, plan.mutualFundsBudget, 0.001)
        assertEquals(15_000.0, plan.savingsBudget, 0.001)

        val goals = listOf(
            SavingsGoal(id = "g1", name = "Crochet bag", targetAmount = 30_000.0),
            SavingsGoal(id = "g2", name = "Perfume", targetAmount = 25_000.0)
        )
        assertEquals(goals, decodeSavingsGoals(encodeSavingsGoals(goals)))

        val summaryViewModel = SummaryViewModel(repository)
        val dec2026 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 10, 12, 0, 0) }.timeInMillis
        val savingsContrib = Expense(id = 1, amount = 15_000.0, category = "Crochet bag", description = "Savings goal", date = dec2026, bucket = "Savings", isSorted = true)
        val summary = summaryViewModel.buildSummaryWithEntries(
            expenses = listOf(savingsContrib),
            investEntries = listOf(
                Triple("Emergency Fund", 24_000.0, dec2026),
                Triple("Mutual Funds", 21_000.0, dec2026)
            )
        )
        assertEquals(60_000.0, summary.totalAmount, 0.001)
        assertEquals(3, summary.transactionCount)
        assertTrue(summary.categoryTotals.any { it.category == "Emergency Fund" && it.amount == 24_000.0 })
        assertTrue(summary.categoryTotals.any { it.category == "Mutual Funds" && it.amount == 21_000.0 })
        assertTrue(summary.categoryTotals.any { it.category == "Savings" && it.amount == 15_000.0 })
    }

    @Test
    fun `encodeBackupJson and decodeBackupJson round-trip expenses and preferences`() {
        val original = SpendlyBackupData(
            version = 1,
            exportedAt = 1_796_900_000_000L,
            expenses = listOf(
                Expense(id = 5, amount = 3_500.0, category = "Food", description = "Jollof", date = 1_796_800_000_000L, bucket = "Expense", isSorted = true)
            ),
            intPrefs = mapOf("default_ratio_needs" to 50),
            longPrefs = mapOf("budget_2026_11_ef_sorted_at" to 1_796_850_000_000L),
            floatPrefs = mapOf("daily_budget" to 5000f),
            booleanPrefs = mapOf("privacy_mode" to true),
            stringPrefs = mapOf("savings_goals_v1" to "g1\u001FCrochet bag\u001F30000.0")
        )

        val json = encodeBackupJson(original)
        val restored = decodeBackupJson(json)

        assertEquals(1, restored.expenses.size)
        assertEquals("Jollof", restored.expenses.first().description)
        assertEquals(3_500.0, restored.expenses.first().amount, 0.001)
        assertEquals(50, restored.intPrefs["default_ratio_needs"])
        assertEquals(1_796_850_000_000L, restored.longPrefs["budget_2026_11_ef_sorted_at"])
        assertEquals(5000f, restored.floatPrefs["daily_budget"])
        assertEquals(true, restored.booleanPrefs["privacy_mode"])
        assertEquals("g1\u001FCrochet bag\u001F30000.0", restored.stringPrefs["savings_goals_v1"])
    }
}
