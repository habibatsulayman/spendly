# Spendly

> A minimalist budget tracker I built for myself: sort your needs, set aside your investments, and plan your wants.

Spendly is a calm, personal space to track daily spending and plan each month without the clutter of traditional budgeting apps.

<p align="center">
  <img src="./screenshots/home.png" alt="Home Screen" width="200" />
  &nbsp;&nbsp;
  <img src="./screenshots/budget_income.png" alt="Budget & Income Screen" width="200" />
  &nbsp;&nbsp;
  <img src="./screenshots/wants_needs.png" alt="Wants & Needs Screen" width="200" />
  &nbsp;&nbsp;
  <img src="./screenshots/insights.png" alt="Insights Screen" width="200" />
</p>

---

## Why I built this

I started learning about personal finance last year after noticing that my salary rarely lasted until the end of the month. I realized I needed to track my daily expenses and have a simple place to list everything I planned to buy, rather than relying on notes and guesswork. Because existing apps were either too cluttered or too thin to plan a month with, I built Spendly around three goals:

1. **Log an expense in a few seconds**, so I actually do it every day.
2. **See the month at a glance**, without digging through menus.
3. **Plan the month with the 45:30:10:15 rule**, and tick things off as I sort them, so the budget updates as I go.

Because I am the only user I had to design for, I could make strong choices: no accounts, no bank syncing, no clutter, and amounts shown in naira (₦).

---

## What it does

### Features

| Feature | What it does |
| --- | --- |
| **Daily spending & balance overview** | Track today's total on Home alongside live **Needs** and **Wants** remaining balances, logging streaks, quick-log chips, and past-day logging. |
| **Daily reminders & reflections** | Rotating reflections on mindful spending and charity, plus a customizable daily log reminder notification. |
| **Quick add keypad & Undo** | Log expenses or income using a custom number pad, category chips, date selector, and optional notes — with **Undo** support after deletions. |
| **Budget & Income** | Log income streams and automatically split your monthly budget using the **45:30:10:15** rule or custom ratios. |
| **Wants, Needs & Goal tracking** | Monthly checklists for Needs (including recurring items), Investments, Goals (also loggable from the Add Expense sheet), and Wants with cumulative goal progress tracking. |
| **Insights & History** | Monthly spending totals, spending pace, category breakdown chart, searchable transactions with **All / Needs / Wants** & category filters, **CSV export**, and past-month comparisons. |
| **Privacy & Local Backup** | **Privacy mode** (`₦•••••`) to hide balances on screen, plus 1-tap **JSON export/restore** from Settings. |
| **Light & Dark themes** | Warm beige with forest & sage accents in light mode, and deep forest with sage accents in dark mode. |

---

## How the budget works

By default, Spendly uses a **45:30:10:15** split (**Needs : Investments : Goals : Wants**), or you can switch to a **custom ratio** if you prefer your own percentages:

- **45% Needs** (or custom %): essential living expenses and fixed monthly commitments
- **30% Investments** (or custom %): long-term savings and investments
- **10% Goals** (or custom %): multi-month sinking funds and savings goals
- **15% Wants** (or custom %): discretionary and flex spending

You can log income streams on the **Budget & Income** screen as money comes in—or set a monthly budget directly—and Spendly automatically calculates each bucket:

| Bucket | Share | Example (₦100,000) |
| --- | --- | --- |
| Needs | 45% | ₦45,000 |
| Investments | 30% | ₦30,000 |
| Goals | 10% | ₦10,000 |
| Wants | 15% | ₦15,000 |

**Left = bucket budget minus the total of sorted checklist items and daily expenses in that bucket.**

- Essential daily categories deduct from **Needs**, while discretionary spending deducts from **Wants** (with automatic overflow protection into **Needs** if **Wants** is exhausted).
- Logging a **Goal** from the Add Expense sheet deducts from **Goals** and updates that goal's progress tracker automatically.
- Once **Investments** items are ticked as sorted, they are included in monthly totals and history.

---

## Screens

| Screen | Purpose |
| --- | --- |
| **Home** | Daily summary, remaining **Needs/Wants** balances, logging streak, quick-log chips, and daily transactions |
| **Budget & Income** | Monthly income streams, 45:30:10:15 / custom ratio split, and budget editing |
| **Wants & Needs** | Monthly checklists for Needs, Investments, Goals, and Wants with multi-month goal progress |
| **Insights** | Monthly totals, spending pace, category breakdown chart, Needs/Wants/category-filterable transactions with CSV export, and past-month history |

Navigation has four tabs: **Home**, **Budget & Income**, **Wants & Needs**, and **Insights**.

---

## Design

Spendly is deliberately quiet. A few rules shaped every screen:

- **One job and one main action per screen.**
- **Amount first.** Adding an expense starts with the number, not a form.
- **Notes are optional and stay out of the way** until you tap them.
- **Consistent category colours**, with a legend, so charts never need guessing.
- **Warm neutrals & forest tones** instead of cold fintech blues.
- **The accent is used sparingly**: the add button, progress bars, checkboxes, and the active tab.

### Palettes

| Token | Light | Dark |
| --- | --- | --- |
| Background | `#F4EFE8` | `#0F1512` |
| Card | `#FBF8F3` | `#17201B` |
| Text | `#1A2B21` | `#E9EFE8` |
| Muted text | `#5C6B61` | `#8FA596` |
| Border | `#E4DCCF` | `#26322B` |
| Primary Accent | `#1A2B21` (forest) | `#9CC5A1` (sage) |
| Text on accent | `#FBF8F3` | `#0F1512` |

### Typography & Icon

- **Headings:** Quicksand (Medium, SemiBold, Bold)
- **Body & Titles:** Poppins (Regular, Medium, SemiBold)
- **Labels & Numbers:** Manrope (Regular, Medium, SemiBold, Bold)
- **App Icon:** Background `#1A2B21`, track `#2F4538`, ring `#9CC5A1`, tick `#E9EFE8`

---

## Tech stack

- **Language:** Kotlin (`2.0.21`)
- **UI toolkit:** Jetpack Compose (Material 3, custom Canvas donut charts & adaptive themes)
- **Local storage:** Room Database (`2.6.1`) & `SharedPreferences` (monthly budget plans)
- **Architecture:** MVVM (`ViewModel`, `StateFlow`, Repository pattern)
- **Navigation:** Jetpack Navigation Compose (`2.8.5`)
- **Min SDK / Target SDK:** Min SDK 24 (Android 7.0) · Target / Compile SDK 36

---

## Project structure

```text
Spendly/
├── app/
│   └── src/main/
│       ├── java/com/example/daily_expenses/
│       │   ├── data/
│       │   │   ├── local/        # Room Entity (Expense), ExpenseDao, SpendlyDatabase
│       │   │   ├── model/        # BudgetBucket (45:30:10:15), CategoryHelper, MonthlyAggregate
│       │   │   └── repository/   # ExpenseRepository
│       │   ├── ui/
│       │   │   ├── home/         # HomeScreen, IncomeScreen, WantsAndNeedsScreen, AddExpenseSheet, HomeViewModel
│       │   │   ├── summary/      # SummaryScreen (Insights), SummaryViewModel
│       │   │   ├── history/      # HistoryScreen, HistoryViewModel
│       │   │   └── theme/        # Color.kt, Theme.kt, Type.kt (Quicksand, Poppins, Manrope)
│       │   ├── MainActivity.kt   # 4-tab Scaffold & NavHost (Home, Budget & Income, Wants & Needs, Insights)
│       │   └── SpendlyApp.kt     # Application class
│       └── res/
│           ├── font/             # Quicksand, Poppins, and Manrope font resources
│           ├── mipmap-*/         # Adaptive, rounded, and monochrome launcher icons
│           └── values/           # Colors, strings, and themes
├── screenshots/                  # App screenshots for README
└── README.md
```

---

## Getting started

```bash
git clone https://github.com/habibatsulayman/spendly.git
cd spendly
```

1. Open the project in **Android Studio**.
2. Let Gradle sync dependencies.
3. Run the app on an Android device or emulator (API 24+).

---

## Privacy

All data stays locally on your device via Room and `SharedPreferences`. There are no accounts, cloud servers, analytics, or bank connections.

---

## Roadmap

- [x] Daily expense logging, quick-log chips, and past-day selection
- [x] 45:30:10:15 & custom ratio monthly budgeting
- [x] Wants & Needs checklists, recurring items, and multi-month goal tracking
- [x] Insights with category breakdown, transaction filtering, and CSV export
- [x] Privacy mode, daily reminders, and local JSON backup/restore
- [x] Light & Dark themes (forest and sage)

---

## Author

Built by **Habeebah Sulayman**, an Android and Kotlin Multiplatform Engineer in Nigeria.  
Portfolio: [habeebahsportfolio.netlify.app](https://habeebahsportfolio.netlify.app)
