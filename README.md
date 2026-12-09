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
3. **Plan the month with the 50:30:20 rule**, and tick things off as I sort them, so the budget updates as I go.

Because I am the only user I had to design for, I could make strong choices: no accounts, no bank syncing, no clutter, and amounts shown in naira (₦).

---

## What it does

### Features

| Feature | What it does |
| --- | --- |
| **Daily spending, Needs/Wants balance & streak** | Track today's total on Home with your live **Needs left** and **Wants left** balances right underneath, a consecutive-day logging streak pill, one-tap **Quick log** chips for repeated spends, and past-day logging from the calendar. |
| **Taslim greeting & Islamic reminders** | Warm taslim greeting (`Assalamu alaykum, Habeebah` / `dear Habeebah` / `Habibti` / `lovely` / `dearest`) paired with 24 soul-lifting Qur'an and Hadith reminders on wealth, charity, and barakah that rotate every 3 hours (or cycle on tap). |
| **Quick add keypad & Delete Undo** | Log an expense (`Food`, `Transport`, `Data`, `Personal Care`, `Sadaqah`, `Other`) or income stream using a custom number pad, category chips, date selector, and optional note — with an app-wide **Undo** snackbar after deletions or quick logs. |
| **Budget & Income screen** | Log multiple income streams (`Salary`, `Gift / Dash`, `Side Gig`, `Other`) even ahead of time for an upcoming month, and view your live **50:30:20** (or custom ratio) split. |
| **Wants & Needs checklist & Quiet celebrations** | A dedicated monthly checklist for Needs, Wants, and Investment. Toggle *"Repeat every month"* on fixed Needs (with `Data` pre-configured), tick items off with gentle milestone celebrations when Investment or all Needs are sorted, or carry over unsorted items from last month. |
| **Live budget tracking & Wants overflow protection** | As you tick items off, each category updates in real time. Daily `Food`, `Transport`, `Data`, `Personal Care`, and `Sadaqah` expenses automatically deduct from **Needs**, while `Other` expenses deduct from **Wants**. When **Wants** reaches ₦0 left, a warning banner appears and any excess automatically overflows into **Needs**. |
| **Merged Insights, Wrap-Up & 7-Day Rhythm** | One screen: this month's total (including sorted Investment), a warm **Monthly wrap-up** reflection shown on the last day of the month, clickable category donut chart & searchable/filterable monthly transactions list, interactive **Last 7 days** bar chart, **All-time milestones** (Total Invested & Total Sadaqah since Nov 2026), and past months history with `% vs prev` badges. |
| **Gentle daily log reminder** | Optional evening notification (default 8:30 PM, customizable via the bell icon on Home) nudging you to log the day's spending before bed. |
| **Light & Dark themes** | Warm beige with forest & sage accents in light mode, and deep forest with sage accents in dark mode. |
| **App icon** | A progress ring with a tick: a month getting sorted. |

---

## How the budget works

By default, Spendly uses the **50:30:20** rule (**Needs : Investment : Wants**), or you can switch to a **custom ratio** if you prefer your own percentage split:

- **50% Needs** (or custom %): rent, food, transport, data, personal care, sadaqah, and anything you cannot skip
- **30% Investment** (or custom %): savings and investing, set aside first
- **20% Wants** (or custom %): things you would like but could live without

You can log individual income streams (`Salary`, `Gift / Dash`, `Side Gig`, `Other`) on the **Budget & Income** screen as money comes in—or set a monthly budget directly—and Spendly automatically calculates each bucket. Example with a monthly income of ₦55,000 (`₦50,000 Salary` + `₦5,000 Gift / Dash`) on the default 50:30:20 split:

| Category | Share | Budget |
| --- | --- | --- |
| Needs | 50% | ₦27,500 |
| Investment | 30% | ₦16,500 |
| Wants | 20% | ₦11,000 |

**Left = budget minus the total of items you have ticked as sorted (plus daily expenses in that bucket).**

- Daily expenses logged under **Food**, **Transport**, **Data**, **Personal Care**, and **Sadaqah** are automatically deducted from **Needs**, while **Other** daily expenses are deducted from **Wants**.
- If **Wants** reaches ₦0 left, Spendly displays a warning banner that your Wants budget is exhausted and automatically deducts any excess Wants spending from **Needs**.
- Once **Investment** is ticked as sorted, it is also counted in **"Spent this month"** and appears in the monthly transaction list and **Past months** history.

---

## Screens

| Screen | Purpose |
| --- | --- |
| **Home** | Taslim greeting, daily log reminder bell, rotating Islamic reminders, date selector, today's total + live **Needs/Wants left** + logging streak, one-tap **Quick log** chips, and transactions |
| **Budget & Income** | Total monthly income, live 50:30:20 / custom ratio split, `Edit budget`, and all logged income streams (`Salary`, `Gift / Dash`, `Side Gig`, `Other`) |
| **Wants & Needs** | Monthly checklist for Needs (with recurring `Monthly` items like `Data`), Wants, and Investment, quiet milestone celebrations, Wants-exhausted overflow warning, and one-tap delete with Undo |
| **Add / Edit sheet** | Amount first, date picker, number pad, category (`Food`, `Transport`, `Data`, `Personal Care`, `Sadaqah`, `Other`) or income source chips, optional note, and *"Repeat every month"* toggle for Needs |
| **Insights** | Month total, **Monthly wrap-up** reflection, clickable category donut chart & searchable/filterable monthly transactions list, interactive **Last 7 days** bar chart, All-time Invested & Sadaqah milestones, and past months history |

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
│       │   │   ├── model/        # BudgetBucket (50:30:20), CategoryHelper, MonthlyAggregate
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

- [x] Daily total and daily budget
- [x] Select any past date to view or log forgotten daily expenses
- [x] Taslim greeting (`Assalamu alaykum`) & 3-hour rotating Islamic reminders on wealth, provision, and charity
- [x] Dedicated Budget & Income screen for multiple income streams (`Salary`, `Gift / Dash`, `Side Gig`, `Other`)
- [x] Monthly 50:30:20 & custom ratio budget screen
- [x] Wants & Needs checklist with notes, one-tap delete, and automatic Wants-to-Needs overflow warning
- [x] Dedicated `Sadaqah` and `Personal Care` categories deducted from Needs
- [x] Recurring monthly Needs (`Data` pre-configured, toggleable on any Need)
- [x] Gentle daily log reminder notification (customizable time)
- [x] Budget "left" figures that update as items are ticked
- [x] Merged Insights and History screen with clickable category donut chart, searchable/filterable monthly transactions list, and All-time Invested & Sadaqah milestones
- [x] Light & Dark themes (forest and sage)
- [x] Carry over unsorted items to the next month
- [x] Copy last month's budget

---

## Author

Built by **Habeebah Sulayman**, an Android and Kotlin Multiplatform Engineer in Nigeria.  
Portfolio: [habeebahsportfolio.netlify.app](https://habeebahsportfolio.netlify.app)
