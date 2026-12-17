package com.example.daily_expenses.ui.home

import android.content.Context
import androidx.lifecycle.*
import com.example.daily_expenses.data.backup.SpendlyBackupData
import com.example.daily_expenses.data.backup.decodeBackupJson
import com.example.daily_expenses.data.backup.encodeBackupJson
import com.example.daily_expenses.data.local.Expense
import com.example.daily_expenses.data.model.CategoryHelper
import com.example.daily_expenses.data.repository.ExpenseRepository
import com.example.daily_expenses.notifications.DailyReminderScheduler
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class MonthlyBudgetPlan(
    val income: Double = 0.0,
    val needsBudget: Double = 0.0,
    val wantsBudget: Double = 0.0,
    val investmentBudget: Double = 0.0,
    val goalsBudget: Double = 0.0,
    val needsRatio: Int = 45,
    val investmentRatio: Int = 30,
    val goalsRatio: Int = 10,
    val wantsRatio: Int = 15,
    val investmentSorted: Boolean = false,
    val investmentSortedAt: Long = 0L,
    val efSharePct: Int = 50,
    val mutualFundsSharePct: Int = 50,
    val savingsSharePct: Int = 0,
    val efSorted: Boolean = false,
    val efSortedAt: Long = 0L,
    val mutualFundsSorted: Boolean = false,
    val mutualFundsSortedAt: Long = 0L
) {
    val totalAllocated: Double
        get() = needsBudget + investmentBudget + goalsBudget + wantsBudget

    val hasBudget: Boolean
        get() = totalAllocated > 0.0 || income > 0.0

    val efBudget: Double
        get() = investmentBudget * (efSharePct / 100.0)

    val mutualFundsBudget: Double
        get() = investmentBudget * (mutualFundsSharePct / 100.0)

    val savingsBudget: Double
        get() = goalsBudget

    fun withLoggedIncome(loggedIncome: Double): MonthlyBudgetPlan {
        return if (loggedIncome > 0.0) {
            MonthlyBudgetPlan(
                income = loggedIncome,
                needsBudget = loggedIncome * (needsRatio / 100.0),
                investmentBudget = loggedIncome * (investmentRatio / 100.0),
                goalsBudget = loggedIncome * (goalsRatio / 100.0),
                wantsBudget = loggedIncome * (wantsRatio / 100.0),
                needsRatio = needsRatio,
                investmentRatio = investmentRatio,
                goalsRatio = goalsRatio,
                wantsRatio = wantsRatio,
                investmentSorted = investmentSorted,
                investmentSortedAt = investmentSortedAt,
                efSharePct = efSharePct,
                mutualFundsSharePct = mutualFundsSharePct,
                savingsSharePct = savingsSharePct,
                efSorted = efSorted,
                efSortedAt = efSortedAt,
                mutualFundsSorted = mutualFundsSorted,
                mutualFundsSortedAt = mutualFundsSortedAt
            )
        } else {
            this
        }
    }
}

data class SavingsGoal(
    val id: String,
    val name: String,
    val targetAmount: Double
)

internal fun encodeSavingsGoals(goals: List<SavingsGoal>): String {
    return goals.joinToString(separator = "\u001E") { g ->
        val safeId = g.id.replace("\u001E", "").replace("\u001F", "")
        val safeName = g.name.replace("\u001E", " ").replace("\u001F", " ").trim()
        "$safeId\u001F$safeName\u001F${g.targetAmount}"
    }
}

internal fun decodeSavingsGoals(raw: String?): List<SavingsGoal> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split("\u001E").mapNotNull { record ->
        val parts = record.split("\u001F")
        if (parts.size < 3) return@mapNotNull null
        val id = parts[0].trim()
        val name = parts[1].trim()
        val target = parts[2].toDoubleOrNull() ?: return@mapNotNull null
        if (id.isBlank() || name.isBlank() || target <= 0.0) return@mapNotNull null
        SavingsGoal(id = id, name = name, targetAmount = target)
    }
}

fun greetingForHour(hourOfDay: Int, userName: String = "Habeebah"): String {
    return when (hourOfDay) {
        in 5..8 -> "Assalamu alaykum, dear $userName"
        in 9..11 -> "Assalamu alaykum, $userName"
        in 12..14 -> "Assalamu alaykum, lovely"
        in 15..17 -> "Assalamu alaykum, sweet $userName"
        in 18..20 -> "Assalamu alaykum, Habibti"
        else -> "Assalamu alaykum, dearest"
    }
}

data class WantsAndNeedsAllocation(
    val needsSortedRaw: Double,
    val wantsSortedRaw: Double,
    val wantsOverflowToNeeds: Double,
    val effectiveNeedsSorted: Double,
    val effectiveWantsCapped: Double,
    val needsLeft: Double,
    val wantsLeft: Double,
    val isWantsExhausted: Boolean
)

fun calculateWantsAndNeedsAllocation(
    needsBudget: Double,
    wantsBudget: Double,
    needsSortedRaw: Double,
    wantsSortedRaw: Double
): WantsAndNeedsAllocation {
    val wantsOverflow = if (wantsBudget > 0.0) {
        (wantsSortedRaw - wantsBudget).coerceAtLeast(0.0)
    } else {
        0.0
    }
    val isWantsExhausted = wantsBudget > 0.0 && wantsSortedRaw >= wantsBudget
    val effectiveNeedsSorted = needsSortedRaw + wantsOverflow
    val effectiveWantsCapped = if (wantsBudget > 0.0) {
        wantsSortedRaw.coerceAtMost(wantsBudget)
    } else {
        wantsSortedRaw
    }
    val needsLeft = needsBudget - effectiveNeedsSorted
    val wantsLeft = (wantsBudget - wantsSortedRaw).coerceAtLeast(0.0)

    return WantsAndNeedsAllocation(
        needsSortedRaw = needsSortedRaw,
        wantsSortedRaw = wantsSortedRaw,
        wantsOverflowToNeeds = wantsOverflow,
        effectiveNeedsSorted = effectiveNeedsSorted,
        effectiveWantsCapped = effectiveWantsCapped,
        needsLeft = needsLeft,
        wantsLeft = wantsLeft,
        isWantsExhausted = isWantsExhausted
    )
}

data class SelectedDay(
    val year: Int,
    val month: Int, // 0..11
    val dayOfMonth: Int
) {
    fun toCalendar(): Calendar = Calendar.getInstance().apply {
        set(year, month, dayOfMonth, 12, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }

    val isToday: Boolean
        get() {
            val now = Calendar.getInstance()
            return now.get(Calendar.YEAR) == year &&
                now.get(Calendar.MONTH) == month &&
                now.get(Calendar.DAY_OF_MONTH) == dayOfMonth
        }

    val isYesterday: Boolean
        get() {
            val yest = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
            return yest.get(Calendar.YEAR) == year &&
                yest.get(Calendar.MONTH) == month &&
                yest.get(Calendar.DAY_OF_MONTH) == dayOfMonth
        }

    val topBarLabel: String
        get() = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(toCalendar().time)

    val sectionLabel: String
        get() = when {
            isToday -> "Today"
            isYesterday -> "Yesterday"
            else -> SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(toCalendar().time)
        }

    val cardHeaderLabel: String
        get() = when {
            isToday -> "Spent today"
            isYesterday -> "Spent yesterday"
            else -> "Spent on ${SimpleDateFormat("d MMM", Locale.getDefault()).format(toCalendar().time)}"
        }

    fun previousDay(): SelectedDay {
        val cal = toCalendar().apply { add(Calendar.DAY_OF_YEAR, -1) }
        return SelectedDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun nextDay(): SelectedDay {
        val cal = toCalendar().apply { add(Calendar.DAY_OF_YEAR, 1) }
        return SelectedDay(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    companion object {
        fun today(): SelectedDay {
            val now = Calendar.getInstance()
            return SelectedDay(
                now.get(Calendar.YEAR),
                now.get(Calendar.MONTH),
                now.get(Calendar.DAY_OF_MONTH)
            )
        }
    }
}

data class MonthYear(
    val year: Int,
    val month: Int // 0..11
) {
    val label: String
        get() {
            val cal = Calendar.getInstance().apply { set(year, month, 1) }
            return SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(cal.time)
        }

    val shortMonthName: String
        get() {
            val cal = Calendar.getInstance().apply { set(year, month, 1) }
            return SimpleDateFormat("MMMM", Locale.getDefault()).format(cal.time)
        }

    fun previous(): MonthYear {
        val cal = Calendar.getInstance().apply {
            set(year, month, 1)
            add(Calendar.MONTH, -1)
        }
        return MonthYear(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
    }

    fun next(): MonthYear {
        val cal = Calendar.getInstance().apply {
            set(year, month, 1)
            add(Calendar.MONTH, 1)
        }
        return MonthYear(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH))
    }
}

data class IslamicQuote(
    val text: String,
    val reference: String
)

object IslamicQuotesProvider {
    val quotes = listOf(
        IslamicQuote(
            "“Charity does not decrease wealth.”",
            "Prophet Muhammad ﷺ · Sahih Muslim"
        ),
        IslamicQuote(
            "“Richness is not having many possessions, but richness is the contentment of the soul.”",
            "Prophet Muhammad ﷺ · Sahih al-Bukhari"
        ),
        IslamicQuote(
            "“The upper (giving) hand is better than the lower (receiving) hand, and start with those for whom you are responsible.”",
            "Prophet Muhammad ﷺ · Sahih al-Bukhari"
        ),
        IslamicQuote(
            "“Every day two angels descend, and one of them says: ‘O Allah, compensate every person who spends in Your cause.’”",
            "Prophet Muhammad ﷺ · Sahih al-Bukhari"
        ),
        IslamicQuote(
            "“Allah said: ‘Spend, O son of Adam, and I shall spend on you.’”",
            "Hadith Qudsi · Sahih al-Bukhari & Muslim"
        ),
        IslamicQuote(
            "“How excellent is righteous wealth in the hands of a righteous person!”",
            "Prophet Muhammad ﷺ · Musnad Ahmad"
        ),
        IslamicQuote(
            "“The believer’s shade on the Day of Resurrection will be their charity.”",
            "Prophet Muhammad ﷺ · Jami` at-Tirmidhi"
        ),
        IslamicQuote(
            "“Protect yourself from the Hellfire even with half a date in charity.”",
            "Prophet Muhammad ﷺ · Sahih al-Bukhari"
        ),
        IslamicQuote(
            "“Nobody has ever eaten a better meal than that which one has earned by working with one’s own hands.”",
            "Prophet Muhammad ﷺ · Sahih al-Bukhari"
        ),
        IslamicQuote(
            "“When a Muslim spends something on their family intending to receive Allah’s reward, it is regarded as charity for them.”",
            "Prophet Muhammad ﷺ · Sahih al-Bukhari"
        ),
        IslamicQuote(
            "“Give charity without delay, for it stands in the way of calamity.”",
            "Prophet Muhammad ﷺ · Al-Tirmidhi"
        ),
        IslamicQuote(
            "“Whoever pays off their debt intending to repay it, Allah will pay it off for them.”",
            "Prophet Muhammad ﷺ · Sahih al-Bukhari"
        ),
        IslamicQuote(
            "“Eat, drink, give charity, and wear good clothes, as long as it does not involve extravagance or arrogance.”",
            "Prophet Muhammad ﷺ · Sunan an-Nasa'i"
        ),
        IslamicQuote(
            "“The most beloved of deeds to Allah are those that are most consistent, even if they are small.”",
            "Prophet Muhammad ﷺ · Sahih al-Bukhari"
        ),
        IslamicQuote(
            "“Whoever is pleased that their provision be expanded and their life span extended, let them keep ties of kinship.”",
            "Prophet Muhammad ﷺ · Sahih al-Bukhari"
        ),
        IslamicQuote(
            "“And whoever puts their trust in Allah, then He will suffice him.”",
            "Qur'an 65:3"
        ),
        IslamicQuote(
            "“If you are grateful, I will surely increase you [in favor].”",
            "Qur'an 14:7"
        ),
        IslamicQuote(
            "“And those who, when they spend, are neither extravagant nor niggardly, but hold a medium way between those.”",
            "Qur'an 25:67"
        ),
        IslamicQuote(
            "“And spend in the way of Allah and do not throw yourselves into destruction, and do good; indeed, Allah loves the doers of good.”",
            "Qur'an 2:195"
        ),
        IslamicQuote(
            "“Indeed, my Lord expands provision for whom He wills and restricts it. And whatever thing you spend, He will compensate it.”",
            "Qur'an 34:39"
        ),
        IslamicQuote(
            "“The example of those who spend their wealth in the way of Allah is like a seed of grain which grows seven spikes; in each spike is a hundred grains.”",
            "Qur'an 2:261"
        ),
        IslamicQuote(
            "“And there is no creature on earth but that upon Allah is its provision.”",
            "Qur'an 11:6"
        ),
        IslamicQuote(
            "“Verily, with hardship comes ease.”",
            "Qur'an 94:6"
        ),
        IslamicQuote(
            "“Unquestionably, by the remembrance of Allah hearts are assured.”",
            "Qur'an 13:28"
        )
    )

    private const val THREE_HOURS_MS = 3 * 60 * 60 * 1000L

    fun getQuoteForTime(timeMillis: Long, manualOffset: Int = 0): IslamicQuote {
        val slot = ((timeMillis / THREE_HOURS_MS).toInt() + manualOffset).coerceAtLeast(0)
        return quotes[slot % quotes.size]
    }
}

data class QuickLogSuggestion(
    val category: String,
    val description: String,
    val amount: Double,
    val count: Int
) {
    val displayTitle: String
        get() = if (description.isNotBlank()) "$category · $description" else category
}

data class UndoSnackbarEvent(
    val id: Long = System.nanoTime(),
    val message: String,
    val onUndo: () -> Unit
)

internal fun computeQuickLogSuggestions(
    allExpenses: List<Expense>,
    limit: Int = 3
): List<QuickLogSuggestion> {
    return allExpenses
        .filter { it.bucket == "Expense" && it.amount > 0.0 }
        .groupBy { Triple(it.category.trim().lowercase(), it.description.trim().lowercase(), it.amount) }
        .values
        .filter { it.size >= 2 }
        .sortedWith(
            compareByDescending<List<Expense>> { it.size }
                .thenByDescending { group -> group.maxOf { it.date } }
        )
        .take(limit)
        .map { group ->
            val latest = group.maxBy { it.date }
            QuickLogSuggestion(
                category = latest.category.trim(),
                description = latest.description.trim(),
                amount = latest.amount,
                count = group.size
            )
        }
}

internal fun computeLoggingStreak(
    allExpenses: List<Expense>,
    today: SelectedDay = SelectedDay.today()
): Int {
    val activeDays = allExpenses
        .filter { it.bucket == "Expense" || (it.isSorted && it.bucket != "Income") }
        .map { expense ->
            val cal = Calendar.getInstance().apply { timeInMillis = expense.date }
            Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
        }
        .toSet()

    if (activeDays.isEmpty()) return 0

    fun keyFor(day: SelectedDay) = Triple(day.year, day.month, day.dayOfMonth)

    var cursor = when {
        activeDays.contains(keyFor(today)) -> today
        activeDays.contains(keyFor(today.previousDay())) -> today.previousDay()
        else -> return 0
    }

    var streak = 0
    while (activeDays.contains(keyFor(cursor))) {
        streak += 1
        cursor = cursor.previousDay()
    }
    return streak
}

data class RecurringNeedTemplate(
    val title: String,
    val note: String = "",
    val amount: Double
)

internal fun encodeRecurringNeeds(list: List<RecurringNeedTemplate>): String {
    return list.joinToString(separator = "\u001E") { item ->
        val safeTitle = item.title.replace("\u001E", " ").replace("\u001F", " ").trim()
        val safeNote = item.note.replace("\u001E", " ").replace("\u001F", " ").trim()
        "$safeTitle\u001F$safeNote\u001F${item.amount}"
    }
}

internal fun decodeRecurringNeeds(raw: String?): List<RecurringNeedTemplate> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split("\u001E").mapNotNull { record ->
        val parts = record.split("\u001F")
        if (parts.size < 3) return@mapNotNull null
        val title = parts[0].trim()
        val note = parts[1].trim()
        val amount = parts[2].toDoubleOrNull() ?: return@mapNotNull null
        if (title.isBlank() || amount <= 0.0) return@mapNotNull null
        RecurringNeedTemplate(title = title, note = note, amount = amount)
    }
}

internal fun isCurrentOrFutureMonth(target: MonthYear, nowCal: Calendar = Calendar.getInstance()): Boolean {
    val curYear = nowCal.get(Calendar.YEAR)
    val curMonth = nowCal.get(Calendar.MONTH)
    return target.year > curYear || (target.year == curYear && target.month >= curMonth)
}

class HomeViewModel(
    private val repository: ExpenseRepository,
    private val context: Context
) : ViewModel() {

    private val prefs = context.getSharedPreferences("spendly_prefs", Context.MODE_PRIVATE)

    private val _budgetVersion = MutableStateFlow(0L)
    val budgetVersion: StateFlow<Long> = _budgetVersion

    // ─── App-wide Undo Snackbar Events ──────────────────────────────────────
    private val _snackbarEvents = MutableSharedFlow<UndoSnackbarEvent>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<UndoSnackbarEvent> = _snackbarEvents.asSharedFlow()

    // ─── Recurring Monthly Needs (e.g. Data) ────────────────────────────────
    private val _recurringNeeds = MutableStateFlow(loadRecurringNeeds())
    val recurringNeeds: StateFlow<List<RecurringNeedTemplate>> = _recurringNeeds

    val recurringNeedTitles: StateFlow<Set<String>> = _recurringNeeds
        .map { list -> list.map { it.title.trim().lowercase() }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, _recurringNeeds.value.map { it.title.trim().lowercase() }.toSet())

    // ─── Privacy Mode (Hide ₦ balances) ────────────────────────────────────
    private val _privacyMode = MutableStateFlow(prefs.getBoolean("privacy_mode", false))
    val privacyMode: StateFlow<Boolean> = _privacyMode

    fun togglePrivacyMode() {
        setPrivacyMode(!_privacyMode.value)
    }

    fun setPrivacyMode(enabled: Boolean) {
        _privacyMode.value = enabled
        prefs.edit().putBoolean("privacy_mode", enabled).apply()
    }

    // ─── Emergency Fund & Savings Goals ─────────────────────────────────────
    private val _efGoalTarget = MutableStateFlow(prefs.getFloat("ef_goal_target", 0f).toDouble())
    val efGoalTarget: StateFlow<Double> = _efGoalTarget

    private val _efStartingBalance = MutableStateFlow(prefs.getFloat("ef_starting_balance", 0f).toDouble())
    val efStartingBalance: StateFlow<Double> = _efStartingBalance

    private val _savingsGoals = MutableStateFlow(decodeSavingsGoals(prefs.getString("savings_goals_v1", null)))
    val savingsGoals: StateFlow<List<SavingsGoal>> = _savingsGoals

    val savingsProgressByGoal: StateFlow<Map<String, Double>> = repository.getAllExpenses()
        .map { all ->
            all.filter { it.bucket == "Savings" && it.isSorted }
                .groupBy { it.category.trim().lowercase() }
                .mapValues { (_, list) -> list.sumOf { it.amount } }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val totalEfSaved: StateFlow<Double> = combine(
        repository.getAllExpenses(),
        _efStartingBalance,
        _budgetVersion
    ) { allExpenses, starting, _ ->
        val efFromItems = allExpenses
            .filter {
                (it.bucket == "Investment" || it.bucket == "Savings") &&
                    it.isSorted &&
                    it.category.trim().equals("Emergency Fund", ignoreCase = true)
            }
            .sumOf { it.amount }
        starting + efFromItems
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _efStartingBalance.value)

    // ─── Gentle Daily Log Reminder State ────────────────────────────────────
    private val _reminderEnabled = MutableStateFlow(
        prefs.getBoolean(DailyReminderScheduler.PREF_ENABLED, false)
    )
    val reminderEnabled: StateFlow<Boolean> = _reminderEnabled

    private val _reminderHour = MutableStateFlow(
        prefs.getInt(DailyReminderScheduler.PREF_HOUR, DailyReminderScheduler.DEFAULT_HOUR)
    )
    val reminderHour: StateFlow<Int> = _reminderHour

    private val _reminderMinute = MutableStateFlow(
        prefs.getInt(DailyReminderScheduler.PREF_MINUTE, DailyReminderScheduler.DEFAULT_MINUTE)
    )
    val reminderMinute: StateFlow<Int> = _reminderMinute

    fun setDailyReminder(enabled: Boolean, hour: Int = _reminderHour.value, minute: Int = _reminderMinute.value) {
        _reminderEnabled.value = enabled
        _reminderHour.value = hour
        _reminderMinute.value = minute
        prefs.edit()
            .putBoolean(DailyReminderScheduler.PREF_ENABLED, enabled)
            .putInt(DailyReminderScheduler.PREF_HOUR, hour)
            .putInt(DailyReminderScheduler.PREF_MINUTE, minute)
            .apply()
        if (enabled) {
            DailyReminderScheduler.schedule(context, hour, minute)
        } else {
            DailyReminderScheduler.cancel(context)
        }
    }

    init {
        // Clear any auto-backfilled investment timestamps for October & November 2026
        if (!prefs.getBoolean("cleared_oct_nov_2026_invest_dates_v1", false)) {
            prefs.edit()
                .remove("budget_2026_9_invest_sorted_at")
                .remove("budget_2026_10_invest_sorted_at")
                .putBoolean("cleared_oct_nov_2026_invest_dates_v1", true)
                .apply()
        }

        // Automatically recategorize existing Sadaqah & Personal Care expenses, and seed "Data" recurring Need
        viewModelScope.launch {
            val all = repository.getAllExpenses().first()
            all.forEach { expense ->
                if (expense.bucket != "Income" && CategoryHelper.isSadaqahExpense(expense)) {
                    if (expense.bucket == "Expense" && expense.category != "Sadaqah") {
                        val updatedDesc = if (expense.description.isBlank() &&
                            expense.category != "Other" &&
                            !expense.category.equals("Sadaqah", ignoreCase = true)
                        ) {
                            expense.category
                        } else {
                            expense.description
                        }
                        repository.addExpense(
                            expense.copy(
                                category = "Sadaqah",
                                description = updatedDesc
                            )
                        )
                    } else if (expense.bucket == "Wants") {
                        repository.addExpense(expense.copy(bucket = "Needs"))
                    }
                } else if (expense.bucket != "Income" && CategoryHelper.isPersonalCareExpense(expense)) {
                    if (expense.bucket == "Expense" && expense.category != "Personal Care") {
                        val updatedDesc = if (expense.description.isBlank() &&
                            expense.category != "Other" &&
                            !expense.category.equals("Personal Care", ignoreCase = true)
                        ) {
                            expense.category
                        } else {
                            expense.description
                        }
                        repository.addExpense(
                            expense.copy(
                                category = "Personal Care",
                                description = updatedDesc
                            )
                        )
                    } else if (expense.bucket == "Wants") {
                        repository.addExpense(expense.copy(bucket = "Needs"))
                    }
                } else if (expense.bucket != "Income" && CategoryHelper.isDebtExpense(expense)) {
                    if (expense.bucket == "Expense" && expense.category != "Debt") {
                        val updatedDesc = if (expense.description.isBlank() &&
                            expense.category != "Other" &&
                            !expense.category.equals("Debt", ignoreCase = true)
                        ) {
                            expense.category
                        } else {
                            expense.description
                        }
                        repository.addExpense(
                            expense.copy(
                                category = "Debt",
                                description = updatedDesc
                            )
                        )
                    } else if (expense.bucket == "Wants") {
                        repository.addExpense(expense.copy(bucket = "Needs"))
                    }
                } else if (expense.bucket != "Income" && CategoryHelper.isTransferExpense(expense)) {
                    if (expense.bucket == "Expense" && expense.category != "Transfers") {
                        val updatedDesc = if (expense.description.isBlank() &&
                            expense.category != "Other" &&
                            !expense.category.equals("Transfers", ignoreCase = true)
                        ) {
                            expense.category
                        } else {
                            expense.description
                        }
                        repository.addExpense(
                            expense.copy(
                                category = "Transfers",
                                description = updatedDesc
                            )
                        )
                    }
                }
            }

            // Seed "Data" as a recurring monthly Need on first launch of this feature
            if (!prefs.getBoolean("recurring_needs_seeded_v1", false)) {
                val latestDataNeed = all
                    .filter { it.bucket == "Needs" && it.category.trim().equals("Data", ignoreCase = true) }
                    .maxByOrNull { it.date }
                val dataTemplate = RecurringNeedTemplate(
                    title = "Data",
                    note = latestDataNeed?.description ?: "",
                    amount = latestDataNeed?.amount ?: 10_000.0
                )
                saveRecurringNeeds(listOf(dataTemplate))
                prefs.edit().putBoolean("recurring_needs_seeded_v1", true).apply()
            }

            if (!prefs.getBoolean("migrated_4_bucket_goals_v1", false)) {
                // 1. Update default 4-bucket ratios (45/30/15/10) and current month if still on 50/30/20
                val curM = _selectedMonth.value
                val p = keyPrefix(curM)
                val editor = prefs.edit()
                    .putInt("default_ratio_needs", 45)
                    .putInt("default_ratio_invest", 30)
                    .putInt("default_ratio_goals", 15)
                    .putInt("default_ratio_wants", 10)
                    .putInt("default_share_ef", 50)
                    .putInt("default_share_mf", 50)
                    .putInt("default_share_savings", 0)

                if (!prefs.contains("${p}ratio_goals")) {
                    val inc = prefs.getFloat("${p}income", 0f).toDouble()
                    editor
                        .putInt("${p}ratio_needs", 45)
                        .putInt("${p}ratio_invest", 30)
                        .putInt("${p}ratio_goals", 15)
                        .putInt("${p}ratio_wants", 10)
                    if (inc > 0.0) {
                        editor
                            .putFloat("${p}needs", (inc * 0.45).toFloat())
                            .putFloat("${p}invest", (inc * 0.30).toFloat())
                            .putFloat("${p}goals", (inc * 0.15).toFloat())
                            .putFloat("${p}wants", (inc * 0.10).toFloat())
                    }
                }

                // 2. Seed Library fund, Skincare, Crochet bag, and Kitchen fund if missing
                val seedGoalNames = listOf("Library fund", "Skincare", "Crochet bag", "Kitchen fund")
                val currentGoals = _savingsGoals.value.toMutableList()
                var goalsChanged = false
                seedGoalNames.forEach { goalName ->
                    if (currentGoals.none { it.name.equals(goalName, ignoreCase = true) }) {
                        currentGoals.add(
                            SavingsGoal(
                                id = UUID.randomUUID().toString(),
                                name = goalName,
                                targetAmount = 0.0
                            )
                        )
                        goalsChanged = true
                    }
                }
                if (goalsChanged) {
                    _savingsGoals.value = currentGoals
                    editor.putString("savings_goals_v1", encodeSavingsGoals(currentGoals))
                }

                editor.putBoolean("migrated_4_bucket_goals_v1", true).apply()
                refreshBudgetPlan()

                // 3. Migrate pre-existing Library fund, Skincare, Crochet bag, and Kitchen fund entries into Goals (Savings)
                all.forEach { expense ->
                    if (expense.bucket != "Income") {
                        val combined = "${expense.category} ${expense.description}".lowercase()
                        val matchedGoal = when {
                            combined.contains("library") -> "Library fund"
                            combined.contains("skincare") || combined.contains("skin care") -> "Skincare"
                            combined.contains("crochet") -> "Crochet bag"
                            combined.contains("kitchen") -> "Kitchen fund"
                            else -> null
                        }
                        if (matchedGoal != null &&
                            (expense.bucket != "Savings" || !expense.category.equals(matchedGoal, ignoreCase = true))
                        ) {
                            repository.addExpense(
                                expense.copy(
                                    bucket = "Savings",
                                    category = matchedGoal,
                                    isSorted = if (expense.bucket == "Expense") true else expense.isSorted
                                )
                            )
                        }
                    }
                }
            }

            // Ensure any existing "Library" savings entries are normalized to "Library fund"
            if (!prefs.getBoolean("normalized_library_goal_v1", false)) {
                all.forEach { expense ->
                    if (expense.bucket == "Savings" && expense.category.trim().equals("Library", ignoreCase = true)) {
                        repository.addExpense(expense.copy(category = "Library fund"))
                    }
                }
                prefs.edit().putBoolean("normalized_library_goal_v1", true).apply()
            }

            if (!prefs.getBoolean("migrated_debt_needs_and_45_30_10_15_v1", false)) {
                val curM = _selectedMonth.value
                val p = keyPrefix(curM)
                val inc = prefs.getFloat("${p}income", 0f).toDouble()
                val editor = prefs.edit()
                    .putInt("default_ratio_needs", 45)
                    .putInt("default_ratio_invest", 30)
                    .putInt("default_ratio_goals", 10)
                    .putInt("default_ratio_wants", 15)
                    .putInt("${p}ratio_needs", 45)
                    .putInt("${p}ratio_invest", 30)
                    .putInt("${p}ratio_goals", 10)
                    .putInt("${p}ratio_wants", 15)
                if (inc > 0.0) {
                    editor
                        .putFloat("${p}needs", (inc * 0.45).toFloat())
                        .putFloat("${p}invest", (inc * 0.30).toFloat())
                        .putFloat("${p}goals", (inc * 0.10).toFloat())
                        .putFloat("${p}wants", (inc * 0.15).toFloat())
                }
                editor.putBoolean("migrated_debt_needs_and_45_30_10_15_v1", true).apply()
                refreshBudgetPlan()

                // Move any Debt items out of Wants into Needs
                all.forEach { expense ->
                    if (expense.bucket == "Wants" && CategoryHelper.isDebtExpense(expense)) {
                        repository.addExpense(expense.copy(bucket = "Needs"))
                    }
                }
            }

            ensureRecurringNeedsForMonth(_selectedMonth.value)
        }
    }

    private fun loadRecurringNeeds(): List<RecurringNeedTemplate> {
        return decodeRecurringNeeds(prefs.getString("recurring_needs_v1", null))
    }

    private fun saveRecurringNeeds(list: List<RecurringNeedTemplate>) {
        val deduped = list.distinctBy { it.title.trim().lowercase() }
        _recurringNeeds.value = deduped
        prefs.edit().putString("recurring_needs_v1", encodeRecurringNeeds(deduped)).apply()
    }

    fun isRecurringNeed(title: String): Boolean {
        val key = title.trim().lowercase()
        return _recurringNeeds.value.any { it.title.trim().lowercase() == key }
    }

    fun setNeedRecurring(title: String, note: String, amount: Double, recurring: Boolean) {
        val key = title.trim().lowercase()
        if (key.isEmpty()) return
        val current = _recurringNeeds.value.toMutableList()
        current.removeAll { it.title.trim().lowercase() == key }
        if (recurring && amount > 0.0) {
            current.add(RecurringNeedTemplate(title = title.trim(), note = note.trim(), amount = amount))
            // Clear any prior dismissal for the currently selected month if the user re-enables it
            val m = _selectedMonth.value
            prefs.edit().remove("recurring_dismissed_${m.year}_${m.month}_$key").apply()
        }
        saveRecurringNeeds(current)
    }

    private fun ensureRecurringNeedsForMonth(targetMonth: MonthYear) {
        if (!isCurrentOrFutureMonth(targetMonth)) return
        viewModelScope.launch {
            val templates = _recurringNeeds.value
            if (templates.isEmpty()) return@launch
            val existingNeeds = repository.getExpensesForMonth(targetMonth.year, targetMonth.month)
                .first()
                .filter { it.bucket == "Needs" }

            val nowCal = Calendar.getInstance()
            val timestamp = if (nowCal.get(Calendar.YEAR) == targetMonth.year &&
                nowCal.get(Calendar.MONTH) == targetMonth.month
            ) {
                System.currentTimeMillis()
            } else {
                Calendar.getInstance().apply { set(targetMonth.year, targetMonth.month, 1, 12, 0, 0) }.timeInMillis
            }

            templates.forEach { template ->
                val key = template.title.trim().lowercase()
                val alreadyExists = existingNeeds.any { it.category.trim().lowercase() == key }
                val wasDismissed = prefs.getBoolean("recurring_dismissed_${targetMonth.year}_${targetMonth.month}_$key", false)
                if (!alreadyExists && !wasDismissed) {
                    repository.addExpense(
                        Expense(
                            amount = template.amount,
                            category = template.title,
                            description = template.note,
                            date = timestamp,
                            bucket = "Needs",
                            isSorted = false
                        )
                    )
                }
            }
        }
    }

    // ─── Selected Day for Home Screen (defaults to Today) ───────────────────
    private val _selectedDay = MutableStateFlow(SelectedDay.today())
    val selectedDay: StateFlow<SelectedDay> = _selectedDay

    // ─── All-expenses derived insights for Home (Streak + Quick Log) ────────
    val loggingStreak: StateFlow<Int> = combine(
        repository.getAllExpenses(),
        _selectedDay
    ) { all, _ ->
        computeLoggingStreak(all, SelectedDay.today())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val quickLogSuggestions: StateFlow<List<QuickLogSuggestion>> = repository.getAllExpenses()
        .map { all -> computeQuickLogSuggestions(all, limit = 3) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun selectDay(day: SelectedDay) {
        _selectedDay.value = day
    }

    fun selectPreviousDay() {
        _selectedDay.value = _selectedDay.value.previousDay()
    }

    fun selectNextDay() {
        if (!_selectedDay.value.isToday) {
            _selectedDay.value = _selectedDay.value.nextDay()
        }
    }

    fun resetToTodayIfNewDay() {
        val currentToday = SelectedDay.today()
        if (_lastKnownToday != currentToday) {
            _lastKnownToday = currentToday
            _selectedDay.value = currentToday
            val nextMonth = MonthYear(currentToday.year, currentToday.month)
            _selectedMonth.value = nextMonth
            refreshBudgetPlan()
            ensureRecurringNeedsForMonth(nextMonth)
        }
    }

    private var _lastKnownToday = SelectedDay.today()

    // ─── Expenses for Selected Day (daily expenses + Wants/Needs sorted that day) ──
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val todayExpenses: StateFlow<List<Expense>> = _selectedDay
        .flatMapLatest { day ->
            repository.getExpensesForDate(day.year, day.month, day.dayOfMonth)
                .map { list -> list.filter { it.bucket == "Expense" || (it.isSorted && it.bucket != "Income") } }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val totalSpentToday: StateFlow<Double> = todayExpenses
        .map { list -> list.sumOf { it.amount } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0.0)

    // ─── Live Needs & Wants Remaining Balances for Home Screen's Active Month ─
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val homeMonthAllocation: StateFlow<WantsAndNeedsAllocation> = combine(
        _selectedDay
            .map { MonthYear(it.year, it.month) }
            .distinctUntilChanged()
            .flatMapLatest { month ->
                repository.getExpensesForMonth(month.year, month.month).map { month to it }
            },
        _budgetVersion
    ) { (month, items), _ ->
        val loggedIncome = items.filter { it.bucket == "Income" }.sumOf { it.amount }
        val plan = loadBudgetPlanFor(month).withLoggedIncome(loggedIncome)
        val sortedNeeds = items.filter { it.bucket == "Needs" && it.isSorted }.sumOf { it.amount }
        val sortedWants = items.filter { it.bucket == "Wants" && it.isSorted }.sumOf { it.amount }
        val dailyNeeds = items.filter { it.bucket == "Expense" && CategoryHelper.isDailyNeedExpense(it) }.sumOf { it.amount }
        val dailyWants = items.filter { it.bucket == "Expense" && !CategoryHelper.isDailyNeedExpense(it) }.sumOf { it.amount }
        calculateWantsAndNeedsAllocation(
            needsBudget = plan.needsBudget,
            wantsBudget = plan.wantsBudget,
            needsSortedRaw = sortedNeeds + dailyNeeds,
            wantsSortedRaw = sortedWants + dailyWants
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        calculateWantsAndNeedsAllocation(0.0, 0.0, 0.0, 0.0)
    )

    // ─── Daily budget (defaults to 5,000) ───────────────────────────────────
    private val _dailyBudget = MutableStateFlow(prefs.getFloat("daily_budget", 5000f).toDouble())
    val dailyBudget: StateFlow<Double> = _dailyBudget

    fun setDailyBudget(amount: Double) {
        _dailyBudget.value = amount
        prefs.edit().putFloat("daily_budget", amount.toFloat()).apply()
    }

    // ─── Selected Month for Wants & Needs / Insights ────────────────────────
    private val now = Calendar.getInstance()
    private val _selectedMonth = MutableStateFlow(
        MonthYear(now.get(Calendar.YEAR), now.get(Calendar.MONTH))
    )
    val selectedMonth: StateFlow<MonthYear> = _selectedMonth

    fun selectPreviousMonth() {
        val target = _selectedMonth.value.previous()
        _selectedMonth.value = target
        refreshBudgetPlan()
        ensureRecurringNeedsForMonth(target)
    }

    fun selectNextMonth() {
        val target = _selectedMonth.value.next()
        _selectedMonth.value = target
        refreshBudgetPlan()
        ensureRecurringNeedsForMonth(target)
    }

    // ─── Monthly Items & Incomes for Selected Month ─────────────────────────
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedMonthItems: StateFlow<List<Expense>> = _selectedMonth
        .flatMapLatest { m ->
            repository.getExpensesForMonth(m.year, m.month)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val incomeItems: StateFlow<List<Expense>> = selectedMonthItems
        .map { list -> list.filter { it.bucket == "Income" }.sortedByDescending { it.date } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val totalLoggedIncome: StateFlow<Double> = incomeItems
        .map { list -> list.sumOf { it.amount } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0.0)

    val needsItems: StateFlow<List<Expense>> = selectedMonthItems
        .map { list -> list.filter { it.bucket == "Needs" }.sortedBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val wantsItems: StateFlow<List<Expense>> = selectedMonthItems
        .map { list -> list.filter { it.bucket == "Wants" }.sortedBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val savingsItems: StateFlow<List<Expense>> = selectedMonthItems
        .map { list -> list.filter { it.bucket == "Savings" }.sortedBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val investmentItems: StateFlow<List<Expense>> = selectedMonthItems
        .map { list -> list.filter { it.bucket == "Investment" }.sortedBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val investSaveItems: StateFlow<List<Expense>> = selectedMonthItems
        .map { list -> list.filter { it.bucket == "Investment" || it.bucket == "Savings" }.sortedBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Daily expenses ("Expense") mapped to Needs (Food, Transport, Data, Sadaqah) or Wants (Other)
    val dailyNeedsSpent: StateFlow<Double> = selectedMonthItems
        .map { list ->
            list.filter {
                it.bucket == "Expense" && CategoryHelper.isDailyNeedExpense(it)
            }.sumOf { it.amount }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0.0)

    val dailyWantsSpent: StateFlow<Double> = selectedMonthItems
        .map { list ->
            list.filter {
                it.bucket == "Expense" && !CategoryHelper.isDailyNeedExpense(it)
            }.sumOf { it.amount }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0.0)

    // ─── Monthly 50:30:20 Budget Plan for Selected Month ────────────────────
    private val _storedBudgetPlan = MutableStateFlow(loadBudgetPlanFor(_selectedMonth.value))

    // Combine stored plan with dynamically logged income entries so adding an income stream
    // automatically updates total income and recalculates Needs / Investment / Wants budgets!
    val budgetPlan: StateFlow<MonthlyBudgetPlan> = combine(
        _storedBudgetPlan,
        totalLoggedIncome
    ) { stored, loggedIncome ->
        stored.withLoggedIncome(loggedIncome)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, _storedBudgetPlan.value)

    private fun keyPrefix(m: MonthYear) = "budget_${m.year}_${m.month}_"

    fun loadBudgetPlanFor(m: MonthYear): MonthlyBudgetPlan {
        val p = keyPrefix(m)
        val income = prefs.getFloat("${p}income", 0f).toDouble()
        val defaultN = prefs.getInt("default_ratio_needs", 45)
        val defaultI = prefs.getInt("default_ratio_invest", 30)
        val defaultG = prefs.getInt("default_ratio_goals", 10)
        val defaultW = prefs.getInt("default_ratio_wants", 15)
        val needsRatio = prefs.getInt("${p}ratio_needs", defaultN)
        val investRatio = prefs.getInt("${p}ratio_invest", defaultI)
        val goalsRatio = prefs.getInt("${p}ratio_goals", defaultG)
        val wantsRatio = prefs.getInt("${p}ratio_wants", defaultW)

        var needs = prefs.getFloat("${p}needs", 0f).toDouble()
        var wants = prefs.getFloat("${p}wants", 0f).toDouble()
        var invest = prefs.getFloat("${p}invest", 0f).toDouble()
        var goals = prefs.getFloat("${p}goals", 0f).toDouble()

        if (income > 0 && !prefs.contains("${p}ratio_goals")) {
            needs = income * (needsRatio / 100.0)
            invest = income * (investRatio / 100.0)
            goals = income * (goalsRatio / 100.0)
            wants = income * (wantsRatio / 100.0)
            prefs.edit()
                .putFloat("${p}needs", needs.toFloat())
                .putFloat("${p}invest", invest.toFloat())
                .putFloat("${p}goals", goals.toFloat())
                .putFloat("${p}wants", wants.toFloat())
                .putInt("${p}ratio_needs", needsRatio)
                .putInt("${p}ratio_invest", investRatio)
                .putInt("${p}ratio_goals", goalsRatio)
                .putInt("${p}ratio_wants", wantsRatio)
                .apply()
        }

        val investSorted = prefs.getBoolean("${p}invest_sorted", false)
        // Do NOT auto-backfill a timestamp for October (month 9) or November (month 10) 2026;
        // only show a timestamp when explicitly ticked going forward.
        val isLegacyTimelessMonth = m.year == 2026 && (m.month == Calendar.OCTOBER || m.month == Calendar.NOVEMBER)
        val investSortedAt = if (isLegacyTimelessMonth) {
            0L
        } else {
            prefs.getLong("${p}invest_sorted_at", 0L)
        }

        val defaultEf = prefs.getInt("default_share_ef", 50)
        val defaultMf = prefs.getInt("default_share_mf", 50)
        val defaultSav = prefs.getInt("default_share_savings", 0)
        val efSharePct = prefs.getInt("${p}share_ef", defaultEf)
        val mfSharePct = prefs.getInt("${p}share_mf", defaultMf)
        val savingsSharePct = prefs.getInt("${p}share_savings", defaultSav)
        val efSorted = prefs.getBoolean("${p}ef_sorted", false)
        val efSortedAt = prefs.getLong("${p}ef_sorted_at", 0L)
        val mfSorted = prefs.getBoolean("${p}mf_sorted", false)
        val mfSortedAt = prefs.getLong("${p}mf_sorted_at", 0L)

        return MonthlyBudgetPlan(
            income = income,
            needsBudget = needs,
            wantsBudget = wants,
            investmentBudget = invest,
            goalsBudget = goals,
            needsRatio = needsRatio,
            investmentRatio = investRatio,
            goalsRatio = goalsRatio,
            wantsRatio = wantsRatio,
            investmentSorted = investSorted,
            investmentSortedAt = investSortedAt,
            efSharePct = efSharePct,
            mutualFundsSharePct = mfSharePct,
            savingsSharePct = savingsSharePct,
            efSorted = efSorted,
            efSortedAt = efSortedAt,
            mutualFundsSorted = mfSorted,
            mutualFundsSortedAt = mfSortedAt
        )
    }

    fun getSortedInvestmentEntriesForMonth(year: Int, month: Int, loggedIncome: Double): List<Pair<String, Pair<Double, Long>>> {
        val plan = loadBudgetPlanFor(MonthYear(year, month)).withLoggedIncome(loggedIncome)
        if (plan.investmentBudget <= 0.0) return emptyList()

        // Backwards compatibility for months using the legacy single Investment checkbox (e.g. Oct & Nov 2026)
        return if (plan.investmentSorted) {
            listOf("Investment" to (plan.investmentBudget to plan.investmentSortedAt))
        } else {
            emptyList()
        }
    }

    fun getSortedInvestmentForMonth(year: Int, month: Int, loggedIncome: Double): Double {
        return getSortedInvestmentEntriesForMonth(year, month, loggedIncome).sumOf { it.second.first }
    }

    fun getSortedInvestmentMonths(): List<Pair<Int, Int>> {
        val regex = Regex("^budget_(\\d{4})_(\\d{1,2})_(invest_sorted|ef_sorted|mf_sorted)$")
        return prefs.all.entries.mapNotNull { (key, value) ->
            if (value != true) return@mapNotNull null
            val match = regex.matchEntire(key) ?: return@mapNotNull null
            val year = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val month = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            year to month
        }.distinct()
    }

    private fun refreshBudgetPlan() {
        _storedBudgetPlan.value = loadBudgetPlanFor(_selectedMonth.value)
    }

    fun saveBudgetPlanForSelectedMonth(
        income: Double,
        needs: Double,
        wants: Double,
        investment: Double,
        goals: Double = 0.0,
        needsRatio: Int = 45,
        investmentRatio: Int = 30,
        goalsRatio: Int = 10,
        wantsRatio: Int = 15
    ) {
        val m = _selectedMonth.value
        val p = keyPrefix(m)
        val cur = _storedBudgetPlan.value
        prefs.edit()
            .putFloat("${p}income", income.toFloat())
            .putFloat("${p}needs", needs.toFloat())
            .putFloat("${p}wants", wants.toFloat())
            .putFloat("${p}invest", investment.toFloat())
            .putFloat("${p}goals", goals.toFloat())
            .putInt("${p}ratio_needs", needsRatio)
            .putInt("${p}ratio_invest", investmentRatio)
            .putInt("${p}ratio_goals", goalsRatio)
            .putInt("${p}ratio_wants", wantsRatio)
            .putInt("default_ratio_needs", needsRatio)
            .putInt("default_ratio_invest", investmentRatio)
            .putInt("default_ratio_goals", goalsRatio)
            .putInt("default_ratio_wants", wantsRatio)
            .apply()
        _storedBudgetPlan.value = cur.copy(
            income = income,
            needsBudget = needs,
            wantsBudget = wants,
            investmentBudget = investment,
            goalsBudget = goals,
            needsRatio = needsRatio,
            investmentRatio = investmentRatio,
            goalsRatio = goalsRatio,
            wantsRatio = wantsRatio
        )
        _budgetVersion.value += 1
    }

    fun saveInvestAndSaveSplit(efPct: Int, mfPct: Int, savingsPct: Int) {
        val m = _selectedMonth.value
        val p = keyPrefix(m)
        prefs.edit()
            .putInt("${p}share_ef", efPct)
            .putInt("${p}share_mf", mfPct)
            .putInt("${p}share_savings", savingsPct)
            .putInt("default_share_ef", efPct)
            .putInt("default_share_mf", mfPct)
            .putInt("default_share_savings", savingsPct)
            .apply()
        _storedBudgetPlan.value = _storedBudgetPlan.value.copy(
            efSharePct = efPct,
            mutualFundsSharePct = mfPct,
            savingsSharePct = savingsPct
        )
        _budgetVersion.value += 1
    }

    fun setEfGoalSettings(targetAmount: Double, startingBalance: Double) {
        _efGoalTarget.value = targetAmount.coerceAtLeast(0.0)
        _efStartingBalance.value = startingBalance.coerceAtLeast(0.0)
        prefs.edit()
            .putFloat("ef_goal_target", targetAmount.coerceAtLeast(0.0).toFloat())
            .putFloat("ef_starting_balance", startingBalance.coerceAtLeast(0.0).toFloat())
            .apply()
        _budgetVersion.value += 1
    }

    fun ensureSavingsGoalExists(name: String) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        if (_savingsGoals.value.none { it.name.equals(cleanName, ignoreCase = true) }) {
            val updated = _savingsGoals.value + SavingsGoal(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                targetAmount = 0.0
            )
            _savingsGoals.value = updated
            prefs.edit().putString("savings_goals_v1", encodeSavingsGoals(updated)).apply()
        }
    }

    fun addSavingsGoal(name: String, targetAmount: Double) {
        val cleanName = name.trim()
        if (cleanName.isBlank() || targetAmount <= 0.0) return
        val updated = _savingsGoals.value.filterNot { it.name.equals(cleanName, ignoreCase = true) } +
            SavingsGoal(
                id = UUID.randomUUID().toString(),
                name = cleanName,
                targetAmount = targetAmount
            )
        _savingsGoals.value = updated
        prefs.edit().putString("savings_goals_v1", encodeSavingsGoals(updated)).apply()
    }

    fun deleteSavingsGoal(goalId: String) {
        val updated = _savingsGoals.value.filterNot { it.id == goalId }
        _savingsGoals.value = updated
        prefs.edit().putString("savings_goals_v1", encodeSavingsGoals(updated)).apply()
    }

    fun addSavingsContribution(goalName: String, amount: Double, note: String = "") {
        if (goalName.isBlank() || amount <= 0.0) return
        viewModelScope.launch {
            val m = _selectedMonth.value
            val nowCal = Calendar.getInstance()
            val timestamp = if (nowCal.get(Calendar.YEAR) == m.year && nowCal.get(Calendar.MONTH) == m.month) {
                System.currentTimeMillis()
            } else {
                Calendar.getInstance().apply { set(m.year, m.month, 1, 12, 0, 0) }.timeInMillis
            }
            repository.addExpense(
                Expense(
                    amount = amount,
                    category = goalName.trim(),
                    description = note.ifBlank { "Savings goal" },
                    date = timestamp,
                    bucket = "Savings",
                    isSorted = false
                )
            )
        }
    }

    fun toggleEfSorted() {
        val m = _selectedMonth.value
        val p = keyPrefix(m)
        val next = !_storedBudgetPlan.value.efSorted
        val sortedAt = if (next) System.currentTimeMillis() else 0L
        prefs.edit()
            .putBoolean("${p}ef_sorted", next)
            .putLong("${p}ef_sorted_at", sortedAt)
            .apply()
        _storedBudgetPlan.value = _storedBudgetPlan.value.copy(
            efSorted = next,
            efSortedAt = sortedAt
        )
        _budgetVersion.value += 1
    }

    fun toggleMutualFundsSorted() {
        val m = _selectedMonth.value
        val p = keyPrefix(m)
        val next = !_storedBudgetPlan.value.mutualFundsSorted
        val sortedAt = if (next) System.currentTimeMillis() else 0L
        prefs.edit()
            .putBoolean("${p}mf_sorted", next)
            .putLong("${p}mf_sorted_at", sortedAt)
            .apply()
        _storedBudgetPlan.value = _storedBudgetPlan.value.copy(
            mutualFundsSorted = next,
            mutualFundsSortedAt = sortedAt
        )
        _budgetVersion.value += 1
    }

    fun toggleInvestmentSorted() {
        val m = _selectedMonth.value
        val p = keyPrefix(m)
        val next = !_storedBudgetPlan.value.investmentSorted
        val isLegacyTimelessMonth = m.year == 2026 && (m.month == Calendar.OCTOBER || m.month == Calendar.NOVEMBER)
        val sortedAt = if (next && !isLegacyTimelessMonth) System.currentTimeMillis() else 0L
        prefs.edit()
            .putBoolean("${p}invest_sorted", next)
            .putLong("${p}invest_sorted_at", sortedAt)
            .apply()
        _storedBudgetPlan.value = _storedBudgetPlan.value.copy(
            investmentSorted = next,
            investmentSortedAt = sortedAt
        )
        _budgetVersion.value += 1
    }

    suspend fun exportBackupJson(): String {
        val allExpenses = repository.getAllExpenses().first()
        val intPrefs = mutableMapOf<String, Int>()
        val longPrefs = mutableMapOf<String, Long>()
        val floatPrefs = mutableMapOf<String, Float>()
        val booleanPrefs = mutableMapOf<String, Boolean>()
        val stringPrefs = mutableMapOf<String, String>()

        prefs.all.forEach { (k, v) ->
            when (v) {
                is Int -> intPrefs[k] = v
                is Long -> longPrefs[k] = v
                is Float -> floatPrefs[k] = v
                is Boolean -> booleanPrefs[k] = v
                is String -> stringPrefs[k] = v
            }
        }
        return encodeBackupJson(
            SpendlyBackupData(
                expenses = allExpenses,
                intPrefs = intPrefs,
                longPrefs = longPrefs,
                floatPrefs = floatPrefs,
                booleanPrefs = booleanPrefs,
                stringPrefs = stringPrefs
            )
        )
    }

    suspend fun restoreBackupJson(rawJson: String): Result<Int> = runCatching {
        val backup = decodeBackupJson(rawJson)
        val existing = repository.getAllExpenses().first()
        existing.forEach { repository.deleteExpense(it) }
        backup.expenses.forEach { repository.addExpense(it.copy(id = 0)) }

        val editor = prefs.edit().clear()
        backup.intPrefs.forEach { (k, v) -> editor.putInt(k, v) }
        backup.longPrefs.forEach { (k, v) -> editor.putLong(k, v) }
        backup.floatPrefs.forEach { (k, v) -> editor.putFloat(k, v) }
        backup.booleanPrefs.forEach { (k, v) -> editor.putBoolean(k, v) }
        backup.stringPrefs.forEach { (k, v) -> editor.putString(k, v) }
        editor.apply()

        // Reload in-memory state from restored prefs
        _dailyBudget.value = prefs.getFloat("daily_budget", 5000f).toDouble()
        _privacyMode.value = prefs.getBoolean("privacy_mode", false)
        _efGoalTarget.value = prefs.getFloat("ef_goal_target", 0f).toDouble()
        _efStartingBalance.value = prefs.getFloat("ef_starting_balance", 0f).toDouble()
        _savingsGoals.value = decodeSavingsGoals(prefs.getString("savings_goals_v1", null))
        _recurringNeeds.value = loadRecurringNeeds()
        _reminderEnabled.value = prefs.getBoolean(DailyReminderScheduler.PREF_ENABLED, false)
        _reminderHour.value = prefs.getInt(DailyReminderScheduler.PREF_HOUR, DailyReminderScheduler.DEFAULT_HOUR)
        _reminderMinute.value = prefs.getInt(DailyReminderScheduler.PREF_MINUTE, DailyReminderScheduler.DEFAULT_MINUTE)
        if (_reminderEnabled.value) {
            DailyReminderScheduler.schedule(context, _reminderHour.value, _reminderMinute.value)
        } else {
            DailyReminderScheduler.cancel(context)
        }
        refreshBudgetPlan()
        _budgetVersion.value += 1
        backup.expenses.size
    }

    fun getPreviousMonthPlan(): MonthlyBudgetPlan {
        return loadBudgetPlanFor(_selectedMonth.value.previous())
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val previousMonthUnsortedItems: StateFlow<List<Expense>> = _selectedMonth
        .flatMapLatest { m ->
            val prev = m.previous()
            repository.getExpensesForMonth(prev.year, prev.month)
                .map { list -> list.filter { (it.bucket == "Needs" || it.bucket == "Wants") && !it.isSorted } }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun carryOverUnsortedFromPreviousMonth() {
        viewModelScope.launch {
            val unsorted = previousMonthUnsortedItems.value
            val targetMonth = _selectedMonth.value
            val cal = Calendar.getInstance().apply {
                set(targetMonth.year, targetMonth.month, 1, 12, 0, 0)
            }
            unsorted.forEach { item ->
                repository.addExpense(
                    item.copy(
                        id = 0,
                        date = cal.timeInMillis,
                        isSorted = false
                    )
                )
            }
        }
    }

    // ─── Edit state ─────────────────────────────────────────────────────────
    private val _editingExpense = MutableStateFlow<Expense?>(null)
    val editingExpense: StateFlow<Expense?> = _editingExpense

    fun setEditingExpense(expense: Expense?) { _editingExpense.value = expense }

    // ─── CRUD ────────────────────────────────────────────────────────────────
    fun addDailyExpense(
        amount: Double,
        category: String,
        description: String,
        timestamp: Long? = null
    ) {
        viewModelScope.launch {
            val dateToUse = timestamp ?: run {
                val day = _selectedDay.value
                if (day.isToday) System.currentTimeMillis() else day.toCalendar().timeInMillis
            }
            repository.addExpense(
                Expense(
                    amount = amount,
                    category = category,
                    description = description,
                    date = dateToUse,
                    bucket = "Expense",
                    isSorted = true
                )
            )
        }
    }

    fun addIncome(
        amount: Double,
        source: String,
        note: String,
        timestamp: Long? = null
    ) {
        viewModelScope.launch {
            val m = _selectedMonth.value
            val nowCal = Calendar.getInstance()
            val dateToUse = timestamp ?: if (nowCal.get(Calendar.YEAR) == m.year && nowCal.get(Calendar.MONTH) == m.month) {
                System.currentTimeMillis()
            } else {
                Calendar.getInstance().apply { set(m.year, m.month, 1, 12, 0, 0) }.timeInMillis
            }
            repository.addExpense(
                Expense(
                    amount = amount,
                    category = source,      // e.g. "Salary", "Gift / Dash", "Side Gig", "Other"
                    description = note,
                    date = dateToUse,
                    bucket = "Income",
                    isSorted = true
                )
            )
        }
    }

    fun addPlannedItem(
        title: String,
        note: String,
        amount: Double,
        bucket: String,
        isRecurring: Boolean = false,
        timestamp: Long? = null,
        isSorted: Boolean = false
    ) {
        viewModelScope.launch {
            val m = _selectedMonth.value
            val nowCal = Calendar.getInstance()
            val resolvedTimestamp = timestamp ?: if (nowCal.get(Calendar.YEAR) == m.year && nowCal.get(Calendar.MONTH) == m.month) {
                System.currentTimeMillis()
            } else {
                Calendar.getInstance().apply { set(m.year, m.month, 1, 12, 0, 0) }.timeInMillis
            }
            if (bucket == "Needs" && isRecurring) {
                setNeedRecurring(title, note, amount, true)
            }
            repository.addExpense(
                Expense(
                    amount = amount,
                    category = title,       // Item title stored in category
                    description = note,     // Optional subtitle stored in description
                    date = resolvedTimestamp,
                    bucket = bucket,        // "Needs" or "Wants"
                    isSorted = isSorted
                )
            )
        }
    }

    fun toggleExpenseSorted(expense: Expense) {
        viewModelScope.launch {
            val becomingSorted = !expense.isSorted
            val m = _selectedMonth.value
            val nowCal = Calendar.getInstance()
            val isCurrentMonth = nowCal.get(Calendar.YEAR) == m.year &&
                nowCal.get(Calendar.MONTH) == m.month
            val updatedDate = if (becomingSorted && isCurrentMonth) {
                System.currentTimeMillis()
            } else {
                expense.date
            }
            repository.addExpense(expense.copy(isSorted = becomingSorted, date = updatedDate))
        }
    }

    fun updateExpense(expense: Expense, isRecurring: Boolean? = null) {
        viewModelScope.launch {
            if (expense.bucket == "Needs" && isRecurring != null) {
                setNeedRecurring(expense.category, expense.description, expense.amount, isRecurring)
            }
            repository.addExpense(expense)
            _editingExpense.value = null
        }
    }

    fun quickLogExpense(suggestion: QuickLogSuggestion) {
        viewModelScope.launch {
            val day = _selectedDay.value
            val dateToUse = if (day.isToday) System.currentTimeMillis() else day.toCalendar().timeInMillis
            val created = Expense(
                amount = suggestion.amount,
                category = suggestion.category,
                description = suggestion.description,
                date = dateToUse,
                bucket = "Expense",
                isSorted = true
            )
            repository.addExpense(created)
            _snackbarEvents.tryEmit(
                UndoSnackbarEvent(
                    message = "Logged ${suggestion.displayTitle} · ₦${formatAmount(suggestion.amount)}",
                    onUndo = {
                        viewModelScope.launch {
                            val match = repository.getAllExpenses().first().firstOrNull {
                                it.date == dateToUse &&
                                    it.amount == suggestion.amount &&
                                    it.category == suggestion.category &&
                                    it.description == suggestion.description
                            }
                            if (match != null) {
                                repository.deleteExpense(match)
                            }
                        }
                    }
                )
            )
        }
    }

    fun deleteExpense(expense: Expense) {
        viewModelScope.launch {
            var dismissalKey: String? = null
            if (expense.bucket == "Needs") {
                val key = expense.category.trim().lowercase()
                if (isRecurringNeed(expense.category)) {
                    val cal = Calendar.getInstance().apply { timeInMillis = expense.date }
                    dismissalKey = "recurring_dismissed_${cal.get(Calendar.YEAR)}_${cal.get(Calendar.MONTH)}_$key"
                    prefs.edit().putBoolean(dismissalKey, true).apply()
                }
            }
            repository.deleteExpense(expense)
            val savedDismissalKey = dismissalKey
            _snackbarEvents.tryEmit(
                UndoSnackbarEvent(
                    message = "Deleted ${expense.category} · ₦${formatAmount(expense.amount)}",
                    onUndo = {
                        viewModelScope.launch {
                            if (savedDismissalKey != null) {
                                prefs.edit().remove(savedDismissalKey).apply()
                            }
                            repository.addExpense(expense)
                        }
                    }
                )
            )
        }
    }
}

class HomeViewModelFactory(
    private val repository: ExpenseRepository,
    private val context: Context
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return HomeViewModel(repository, context) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
