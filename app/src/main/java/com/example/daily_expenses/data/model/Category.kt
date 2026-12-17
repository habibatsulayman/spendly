package com.example.daily_expenses.data.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.daily_expenses.data.local.Expense

enum class BudgetBucket(
    val label: String,
    val defaultRatio: Float,
    val subtitle: String,
    val icon: ImageVector
) {
    NEEDS("Needs", 0.45f, "45% of income", Icons.Default.Home),
    INVESTMENT("Investment", 0.30f, "30% of income", Icons.Default.Savings),
    GOALS("Goals", 0.10f, "10% of income", Icons.Default.Flag),
    WANTS("Wants", 0.15f, "15% of income", Icons.Default.ShoppingBag);

    companion object {
        fun fromString(value: String): BudgetBucket {
            return entries.firstOrNull { it.label.equals(value, ignoreCase = true) } ?: NEEDS
        }
    }
}

object CategoryHelper {
    val predefinedCategories = listOf(
        "Food",
        "Snacks",
        "Transport",
        "Data",
        "Personal Care",
        "Sadaqah",
        "Debt",
        "Transfers",
        "Goal",
        "Other"
    )

    val incomeSources = listOf(
        "Salary",
        "Gift / Dash",
        "Side Gig",
        "Other"
    )

    private val personalCareRegex = Regex(
        "\\b(personal\\s*care|toiletr\\w*|hair\\w*|shampoo\\w*|conditioner|soaps?|toothpaste|toothbrush|deodorant|roll[ -]?on|skincare|skin\\s*care|lotion|body\\s*wash|shower\\s*gel|moisturi[sz]er|sunscreen|cleanser|face\\s*wash|sanitary|pads?|tampons?|perfume|body\\s*spray|braids?|braiding|salon|hygiene|tissue|wipes|pomade|lip\\s*balm|vaseline|petroleum\\s*jelly)\\b",
        RegexOption.IGNORE_CASE
    )

    private val transferRegex = Regex(
        "\\b(transfers?|transfters?|globus|fb)\\b",
        RegexOption.IGNORE_CASE
    )

    fun isTransferExpense(expense: Expense): Boolean {
        if (expense.category.equals("Transfers", ignoreCase = true)) return true
        if (expense.bucket == "Expense" && !expense.category.equals("Other", ignoreCase = true)) {
            return false
        }
        val text = "${expense.category} ${expense.description}"
        return transferRegex.containsMatchIn(text)
    }

    fun isSadaqahExpense(expense: Expense): Boolean {
        if (expense.category.equals("Sadaqah", ignoreCase = true)) return true
        // Respect explicit non-Other daily categories (e.g. Transport "To masjid")
        if (expense.bucket == "Expense" && !expense.category.equals("Other", ignoreCase = true)) {
            return false
        }
        val text = "${expense.category} ${expense.description}".lowercase()
        return text.contains("sadaqah") ||
            text.contains("sadaqa") ||
            text.contains("masjid") ||
            text.contains("ateeq") ||
            text.contains("mosque") ||
            text.contains("zakat")
    }

    fun isPersonalCareExpense(expense: Expense): Boolean {
        if (expense.category.equals("Personal Care", ignoreCase = true) ||
            expense.category.equals("Toiletries", ignoreCase = true)
        ) return true
        // Respect explicit non-Other daily categories (e.g. Transport "To salon")
        if (expense.bucket == "Expense" && !expense.category.equals("Other", ignoreCase = true)) {
            return false
        }
        val text = "${expense.category} ${expense.description}"
        return personalCareRegex.containsMatchIn(text)
    }

    private val debtRegex = Regex("\\bdebt\\b", RegexOption.IGNORE_CASE)

    fun isDebtExpense(expense: Expense): Boolean {
        val text = "${expense.category} ${expense.description}"
        return debtRegex.containsMatchIn(text)
    }

    fun isDailyNeedExpense(expense: Expense): Boolean {
        if (expense.bucket != "Expense") return false
        if (isSadaqahExpense(expense) ||
            isPersonalCareExpense(expense) ||
            isDebtExpense(expense) ||
            isTransferExpense(expense)
        ) return true
        return expense.category == "Food" ||
            expense.category == "Transport" ||
            expense.category == "Data" ||
            expense.category == "Personal Care" ||
            expense.category == "Sadaqah" ||
            expense.category == "Debt" ||
            expense.category == "Transfers"
    }

    fun getIconForCategory(category: String): ImageVector {
        return when (category) {
            "Food", "Food & Dining" -> Icons.Default.Restaurant
            "Snacks" -> Icons.Default.Fastfood
            "Transport" -> Icons.Default.DirectionsCar
            "Data", "Bills & Utilities" -> Icons.Default.Wifi
            "Personal Care" -> Icons.Default.Spa
            "Sadaqah" -> Icons.Default.VolunteerActivism
            "Debt" -> Icons.Default.ReceiptLong
            "Transfers" -> Icons.Default.SwapHoriz
            "Goal" -> Icons.Default.Flag
            "Shopping" -> Icons.Default.ShoppingBag
            else -> Icons.Default.MoreHoriz
        }
    }

    fun getColorForCategory(category: String, palette: List<Color>): Color {
        if (palette.isEmpty()) return Color.Gray
        val idx = when (category) {
            "Food", "Food & Dining" -> 0
            "Transport" -> 1
            "Data", "Bills & Utilities" -> 2
            "Personal Care" -> 3
            "Sadaqah" -> 3
            "Debt" -> 4
            "Goal" -> 5
            "Snacks" -> 6
            "Transfers" -> 2
            else -> 3
        }
        return palette[idx % palette.size]
    }
}
