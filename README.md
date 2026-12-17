# Resilio — Smart Digital Well-being

Resilio is an offline-first Android application that helps a user understand daily phone use, reflect on late-night app activity, track wellbeing check-ins and habits, and build focused work sessions.

> **Project scope:** This is an educational wellbeing-support prototype. It is not a medical, diagnostic or clinical tool. Usage/stress/sleep patterns are descriptive associations, not evidence of causation.

## Documentation

- [IDA and AI concepts mapped to source code](docs/IDA_AI_CONCEPT_MAP.md)
- [SQLite database guide: schema, inspection and SQL queries](docs/DATABASE_GUIDE.md)
- [Data provenance, external sources and dataset dates](docs/DATA_PROVENANCE.md)
- [Repository structure](docs/PROJECT_STRUCTURE.md)
- [Expressive UI design and component mapping](docs/UI_DESIGN_GUIDE.md)
- [Web scraper status](docs/WEB_SCRAPER_STATUS.md)
- [Next-agent implementation and validation plan](docs/NEXT_AGENT_IMPLEMENTATION_PLAN.md)

## Features and user flow

### Home
- Displays the current day's Android screen-time total when Usage Access is enabled.
- Supports a daily self-report check-in: stress (1–10), sleep duration, sleep quality (1–5), optional estimated late-night phone minutes, and main phone-use purpose.
- Shows a compact Focus Session card only while a session is running.
- Shows a pending Late Night review card without taking the user away from Home.
- Offers the optional Ask Resilio mascot/chat entry point on Home and Insights.
- Reads the locally saved daily check-in, usage snapshot and habit completion state.

### Late Night
- Reviews app foreground activity in the local-time window **10:30 PM–5:00 AM**.
- Uses Android `UsageStatsManager` / `UsageEvents` to attribute foreground intervals to app packages.
- Excludes Resilio itself and filters out app rows below one minute.
- Known entertainment apps (for example Netflix, Prime Video, Disney+ Hotstar, Twitch, MX Player and YouTube Music) default to unproductive and have a disabled productivity control. Other apps can be marked productive or unproductive by the user.
- Productivity choices are saved locally when changed; there is no separate Save button.
- Uses `AlarmManager` and `BroadcastReceiver` for scheduled morning collection/review notification. Collection can also be refreshed when the dashboard opens after the review hour.

### Insights
- Shows rolling recent averages for screen time, self-reported sleep, stress and sleep quality.
- Offers Daily, Weekly and Monthly chart ranges; monthly charts aggregate recorded days into up-to-five seven-day groups.
- Analyses a rolling 30-calendar-day window, so irregular check-ins can still contribute without treating missing dates as zero.
- Shows a month calendar across all saved local dates; selecting a day opens its screen-time provenance, sleep, sleep quality, stress, daily comparison and per-metric 30-day personal baseline.
- Provides an early descriptive pattern summary from available sleep/stress entries even before enough matched days exist for a screen-time association.
- Compares screen time against sleep and stress independently when at least four actual matched observations exist for the relevant measure.
- Preserves pre-coverage-metadata screen-time history in charts and daily logs with an explicit unverified-coverage label; older values are excluded from verified averages and personal baselines.
- Shows collection coverage, trends, personal-baseline comparisons and recommendations.
- Uses a theme-aware on-device advisor card while clearly distinguishing the Kotlin rule engine from the separate experimental ML model.
- Clearly treats patterns as associations rather than causal claims.
- Shows the Personal Baseline card with a 30-day historical reference window and per-metric minimum observation count.

### Ask Resilio (optional BYOK)
- Adds a small mascot and chat entry point on Home and Insights.
- Defaults to OpenRouter’s free-model router (`https://openrouter.ai/api/v1`, `openrouter/free`) and includes a Groq free-plan preset (`https://api.groq.com/openai/v1`, `openai/gpt-oss-20b`). Both use the existing OpenAI-compatible Chat Completions client.
- Encrypts the API key at rest using AES-GCM with an Android Keystore-backed key; the raw key is not stored in preferences or source code.
- Requests explicit consent before sending the user's question and a 30-day aggregate snapshot of screen-time totals and self-reported sleep/stress to the chosen provider.
- Does not send app names, package labels or raw per-app usage. The provider receives the question and permitted summary directly from the phone; Resilio does not operate a chatbot backend.
- The chatbot explains supplied observations; the existing local Kotlin rule-based advisor remains the source of its own recommendations. It is not a medical or causal inference system.
- A provider API key and internet connectivity are required for replies. Core tracking and local Insights continue to work without the chatbot.

### To-do and Focus Session
- Supports editable daily practices and user-created focus tasks.
- Tasks can be scheduled, started, completed or deleted; scheduled tasks expose a Start action when their time arrives.
- Completed practices/tasks use Material 3 checkboxes and strikethrough; task rows use Material 3 swipe-to-dismiss for deletion.
- Completion supports a five-second undo affordance.
- Focus duration is configurable from 1 to 60 minutes (25 minutes by default).
- Focus-session completion can mark the linked `focused_session` practice complete.
- Focus-session notifications/alarms support task completion reminders.

## Technology stack

| Area | Technology / Android API | Purpose |
|---|---|---|
| Language | Kotlin | Application and domain logic |
| UI | Jetpack Compose | Declarative, state-driven native Android screens |
| Components/theme | Material 3 + native Compose | Adaptive light/dark palette, Material navigation/chips/checkboxes/swipe actions and accessible analytics |
| Device usage | `UsageStatsManager`, `UsageEvents` | Screen-time and app foreground event collection |
| Local persistence | SQLite via `SQLiteOpenHelper` | Check-ins, usage summaries, late-night review, habits and tasks |
| Background scheduling | `AlarmManager`, `BroadcastReceiver` | Morning review and focus-session notifications |
| Async work | Kotlin coroutines | Run database/collection work away from the UI thread |
| Testing | JUnit, AndroidX instrumentation, AGP Compose screenshot tests | Unit tests, instrumentation APK compilation and light/dark visual regression screenshots |
| Research pipeline | Python, pandas, scikit-learn | Offline dataset validation, experiment and evaluation |

## Architecture and source map

The app follows a simple offline-first flow:

`Compose UI → repositories / domain logic → local SQLite database`

Key files:

| Path | Responsibility |
|---|---|
| `app/src/main/java/com/team/wellbeing/MainActivity.kt` | Activity entry point and Material theme |
| `ui/screens/DashboardScreen.kt` | Main navigation, Home state, data refresh and screen wiring |
| `ui/screens/LateNightUsageScreen.kt` | Late-night app review UI |
| `ui/screens/InsightScreens.kt` | Insights, baseline presentation, practices and task UI |
| `ui/screens/WellbeingCalendar.kt` | Month calendar, selected-day log, daily comparison and prior-30-day personal baseline |
| `ui/components/FocusSessionCard.kt` | Focus-session UI components |
| `ui/components/DashboardBento.kt` | Home screen's responsive bento-style metric layout |
| `ui/components/ExpressiveComponents.kt` | Accessible screen-time bar chart, Material 3 range selector, checkbox/swipe actions, schedule badge, undo fuse and animated counters |
| `data/UsageStatsRepository.kt` | Android Usage Access checks, usage event aggregation and daily usage collection |
| `data/LateNightUsage.kt` | 10:30 PM–5:00 AM aggregation, app classification defaults and review scheduling |
| `data/ResilioDatabase.kt` | SQLite schema and CRUD operations |
| `data/WellbeingAnalyzer.kt` | Descriptive statistics and heuristic pattern summaries |
| `baseline/PersonalBaselineEngine.kt` | User-specific statistical reference ranges |
| `ai/WellbeingAdvisor.kt` | Maps locally stored records to rule-engine inputs |
| `ai/AdvisorEngine.kt` | Facts, forward chaining, constraints and recommendation selection |
| `data/FocusSessionTimer.kt` | Countdown and progress calculations |
| `data/FocusSessionNotifications.kt` | Focus-session alarms and notifications |
| `data/WellbeingCsvExporter.kt` | CSV export of local wellbeing records and late-night review |
| `research-data/resilio-ml-handoff/` | Dataset provenance, quality report and reproducible cleaning/export script |
| `ai-engine/ml-plan-a/` | Separate experimental ML research pipeline and Kotlin inference parity work |

## Android permissions

The manifest declares:
- `PACKAGE_USAGE_STATS`: special Usage Access permission that the user must enable in Android Settings.
- `POST_NOTIFICATIONS`: runtime permission on Android versions that require it.
- `RECEIVE_BOOT_COMPLETED`: allows the app to reschedule its late-night review alarm after reboot.
- `QUERY_ALL_PACKAGES`: supports resolving app labels for the app-usage review list.

Without Usage Access, Android usage totals and per-app late-night review data are unavailable. Notification permission affects notifications, not local database storage.

## Local data storage and privacy

For the exact current version-11 table/column schema, Android Studio Database Inspector instructions and ready-to-run SQL examples, see the [SQLite Database Guide](docs/DATABASE_GUIDE.md).

The application uses the SQLite database named:

`resilio_local.db`

It is created in the app's private internal storage, normally at:

`/data/user/0/com.team.wellbeing/databases/resilio_local.db`

(on many devices, `/data/data/com.team.wellbeing/databases/resilio_local.db` is the equivalent path).

The database is private to the app sandbox and is not a shared folder. It contains tables for:
- `daily_check_ins`: date, self-reported stress, sleep duration, sleep quality, optional late-night estimate and phone-use purpose.
- `daily_usage`: daily aggregate screen-time milliseconds, number of apps with usage, sample time and collection status. The daily aggregate does not store app names.
- `late_night_usage`: app package/label, foreground milliseconds and user productivity review.
- `late_night_windows`: which late-night date window has been collected.
- `habit_completions`: completed habit IDs and timestamps.
- `daily_practices`: built-in and user-defined practices.
- `focus_tasks`: task title, completion state, schedule and focus-session timestamps/duration.

Data is stored locally; the app does not require a Resilio backend server for core tracking and Insights. Optional Ask Resilio sends a 30-day aggregate snapshot and the user's question directly to the AI provider configured by the user, only after consent. The snapshot excludes app names/package labels and raw per-app usage. The provider's own retention/privacy terms apply. The app includes a CSV export function for portability. The CSV is an export copy, not the live database. Android's app-data clearing/uninstall behaviour can remove private app data; use the in-app export before resetting or uninstalling if records need to be retained.

## Data collection and processing

### On-device data
- Screen-time and per-app foreground durations come from Android's Usage Access APIs on the user's own device.
- Stress, sleep duration and sleep quality are entered by the user in a daily check-in.
- Late-night productivity labels are the user's own review decisions (with defaults for known entertainment apps).
- Habit completions and tasks are user actions.

These on-device records are not obtained through web scraping. No web-scraper implementation is present in the current repository; see [Web Scraper Status](docs/WEB_SCRAPER_STATUS.md). The local CSV preparation script is a data-cleaning pipeline, not a scraper.

### Research dataset used in the separate ML experiment

The repository's ML handoff documents the source as **“Sleep, Screen Time and Stress Analysis — Jay Joshi”** ([Kaggle listing](https://www.kaggle.com/datasets/jayjoshi37/sleep-screen-time-and-stress-analysis)); a [public GitHub CSV mirror](https://github.com/deepeshkansotia/Sleep-Screen-Time-and-Stress-Analysis/blob/main/sleep_mobile_stress_dataset_15000.csv) was used for retrieval. An independent project describes the 15,000 rows as synthetic. The available Kaggle metadata snapshot records version 1 and an update date of **11 March 2026**; this is not a verified data-collection year. Treat it as synthetic development data, not 15,000 real participants. See [Data Provenance](docs/DATA_PROVENANCE.md) for the source register and caveats.

The checked-in handoff reports:
- 15,000 source rows and 13 columns.
- No missing source cells.
- No exact duplicate records (ignoring `user_id`).
- No duplicate `user_id` values.
- No rows removed for missing or invalid values.
- 15,000 rows retained after validation.

### Reproducible cleaning method

The Python preparation script uses **rule-based data validation and deduplication with pandas**:

1. Check that all expected source columns exist.
2. Convert numeric columns with `pandas.to_numeric(errors="coerce")`, so malformed numeric values become missing values for validation.
3. Trim leading/trailing whitespace from categorical text fields such as gender and occupation.
4. Check required fields for missing values.
5. Validate numeric values against configured domain ranges (for example age, screen time, sleep, activity and stress).
6. Remove rows that fail required-field or range checks.
7. Remove exact duplicate records and duplicate source IDs.
8. Rename/map source columns into the model table's agreed schema and retain only candidate features, target and provenance metadata.
9. Produce a deterministic occupation-proportional 500-row development sample using a fixed seed, alongside the full model table.

**Important result:** these checks found no missing, duplicate or out-of-range rows in the supplied source, so the cleaning pipeline retained all 15,000 records. It did not impute, clip or fabricate data. The 500-row file is a development subset; the full model CSV is the main training input.

The primary Google Form responses are separate exploratory survey data and are not merged into this synthetic Kaggle training dataset.

## AI and ML: what is actually running in the app?

It is important to distinguish the implemented Android advisor from the separate ML experiment.

### Implemented in the Android app: explainable rule-based advisor

The current Insights advisor is a pure-Kotlin rule-based expert system:
1. Convert stored data into an advisor input.
2. Sanitize and validate available values; missing data stays missing.
3. Derive facts from thresholds and combinations of inputs.
4. Apply IF–THEN rules using forward chaining.
5. Check candidate recommendations against constraints.
6. Select the highest-priority feasible recommendation and explain its evidence.

The advisor can use screen time, self-reported sleep/stress, phone-use purpose, late-night duration and the minutes the user reviewed as unproductive. It does not diagnose or establish causality.

### Optional generative assistant: Ask Resilio

Ask Resilio is a separate user-configured OpenAI-compatible Chat Completions client. It is not a model trained by the project and it does not replace the local expert system. The app creates a date-bounded 30-day summary from its actual saved records and sends that summary plus the user's question directly to the configured provider after explicit consent. App labels, package names and raw per-app usage are excluded. The provider URL must use HTTPS; the API key is encrypted at rest using Android Keystore-backed AES-GCM and can be removed from Ask Resilio settings. The endpoint and model are configurable. The default is OpenRouter’s free-model router (`openrouter/free`); Groq is available as a free-plan preset (`openai/gpt-oss-20b`). Free usage is rate-limited and may be unavailable at times. A provider API key, network connectivity and provider availability are required. No Resilio-owned chatbot backend is included.

The assistant is instructed to distinguish verified totals, partial lower bounds, unverified historical totals and self-reported entries; it must not invent missing values or claim causation. Responses are generated by the selected external provider and remain subject to that provider's terms and data handling.

### Separate research work: Plan A stress regression

`ai-engine/ml-plan-a/` contains a Python/scikit-learn experiment and a pure Kotlin inference-parity implementation. The selected research experiment is Ridge Regression using screen-time hours and sleep hours to estimate a numeric stress score. It was evaluated on a synthetic dataset with a train/holdout split and cross-validation.

**This Plan A model is not wired into the Android runtime.** The app's current user-facing advisor is the rule-based Kotlin engine. The Plan A model card explicitly marks the experiment as synthetic-data research and not approved for Android/real-world inference. Its metrics must not be presented as real-world accuracy.

## Build and test

Requirements: Android Studio with a compatible Android SDK and JDK/Gradle setup.

Build the debug APK:

```bash
./gradlew assembleDebug
```

Run JVM unit tests:

```bash
./gradlew testDebugUnitTest
```

Compile Android instrumentation tests:

```bash
./gradlew assembleDebugAndroidTest
```

Run host-side Compose screenshot comparisons (8 light/dark reference images for Home, Insights and To-do):

```bash
./gradlew testDebugScreenshotTestDefaultTestSuite
```

Run the complete local verification set:

```bash
./gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug testDebugScreenshotTestDefaultTestSuite
```

Install on a connected Android device with USB debugging enabled:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell monkey -p com.team.wellbeing 1
```

The user must enable Usage Access for screen-time and app-level usage collection.

## Current limitations and responsible interpretation

- Android usage history availability depends on Android/device behaviour and Usage Access; collection coverage is tracked rather than assuming every historical day is complete.
- Daily sleep and stress values are self-reported.
- App productivity classification is a user reflection aid, not an objective judgement about the user.
- Synthetic ML dataset results do not demonstrate real-world predictive performance.
- The app is not a medical device and must not be used for diagnosis or treatment decisions.
- The Android app currently uses the rule-based advisor, not the separate Plan A regression model.
