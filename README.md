# Pennywise

An offline Android expense tracker for Indian bank and UPI SMS. It reads debit/credit SMS,
turns them into transactions, categorises them, and shows spending dashboards. Everything is
stored on the device (Room database and SharedPreferences); there is no backend.

- Kotlin 2.0, Jetpack Compose (Material 3), Room 2.6, KSP
- minSdk 26, compileSdk 35, JDK 17+
- Application id: `com.smartexpensetracker` (kept so existing installs update in place and keep their data)

## Open and run

1. Android Studio → **File → Open** → select this folder.
2. Let Gradle sync (Android Studio writes `local.properties` with your SDK path).
3. Run the `app` configuration on a device or emulator.

Command line: `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`).

## Project layout

```
app/src/main/java/com/smartexpensetracker/
├── MainActivity.kt              Entry point: applies the theme, hosts TrackerApp
├── data/                        Storage
│   ├── Entities.kt              ExpenseEntity, BudgetEntity, RecurringEntity
│   ├── Daos.kt                  ExpenseDao, BudgetDao, RecurringDao
│   ├── ExpenseDatabase.kt       Room database singleton
│   ├── MerchantRules.kt         User-taught category and merchant-learning rules
│   └── Categories.kt            The fixed category list
├── sms/                         Reading bank SMS
│   ├── SmsParser.kt             Debit/credit detection, amount, party, category, de-dup hash
│   ├── SmsMetadata.kt           Bank name, account and transaction reference extraction
│   ├── BankSmsReceiver.kt       Live import of incoming SMS (registered in the manifest)
│   └── SmsInboxScanner.kt       "Scan SMS": reads the inbox for the last N days (background thread)
├── notifications/
│   └── TransactionNotifier.kt   The custom debit/credit alert notification
├── export/
│   └── CsvExporter.kt           Writes transactions.csv to the app cache
├── util/
│   └── Format.kt                money() formatting
└── ui/
    ├── PennywiseApp.kt          TrackerApp: app state, bottom navigation, dialogs
    ├── theme/Theme.kt           Colours, fonts, PennywiseTheme
    ├── components/              Shared composables (TransactionRow, category badges, SectionTitle)
    ├── home/                    Dashboard
    ├── transactions/            Transaction list, search, date filters
    ├── analytics/               Analytics page, charts, goals
    ├── merchants/               Merchant grouping
    ├── budgets/  categories/  recurring/  settings/  sms/
```

Cross-file helpers are `internal` (visible inside the app module only).

## Known gaps

These were in the app before the restructure and are not fixed yet:

- **Unreachable screens.** Budgets, Recurring, Categories and Settings exist but no navigation
  leads to them; CSV export lives on Settings.
- **CSV export** writes to the app's private cache; there is no share sheet / FileProvider yet.
- **targetSdk is 28.** Google Play requires a current target SDK, and SMS permissions need a Play
  Permissions Declaration.
- **Database migrations**: `fallbackToDestructiveMigration()` wipes data on any schema change.
  Add real migrations (and `exportSchema = true`) before changing an entity.
- **SMS parsing** takes the first currency amount in the message, so a balance printed before the
  amount can be recorded instead. Add unit tests with real bank samples for `SmsParser`.
- `PennywiseApp.kt` still holds all screen state in one composable; moving it into a ViewModel
  is the next step.
