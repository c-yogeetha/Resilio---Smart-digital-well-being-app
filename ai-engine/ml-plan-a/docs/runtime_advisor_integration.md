# Resilio runtime AI advisor integration

**Implementation date:** 2026-11-30

## Runtime data flow

`DashboardScreen.refreshDashboard()` loads the latest saved `DailyWellbeingRecord` and calls `WellbeingAdvisor.evaluate(record)`. The adapter maps persisted values to the existing `AdviceInput` contract and calls `advise(input)` from `com.team.wellbeing.ai`. The resulting `AdviceOutput` is passed to `InsightsScreen` and rendered in the **Resilio AI Advisor** card.

The production path is local and offline. It uses the existing forward-chaining rule engine and constraint-based recommender; it does not call a hosted model or require an Internet permission.

## Inputs and missing-data policy

- Screen time is converted from milliseconds to hours only when its observation status is `COMPLETE` or `PARTIAL`. Legacy/unverified totals are excluded.
- Sleep duration, sleep quality, and stress are taken from the saved daily check-in.
- Main phone-use purpose is an optional check-in selection: study, mixed, or leisure.
- Late-night phone use is an optional user estimate for phone use after 10 pm before bed. It is not measured automatically by Android.
- Unavailable fields remain `null`; the adapter does not infer or fill them with defaults. The advisor reports missing inputs and avoids claiming a pattern that cannot be evaluated.

The check-in schema is database version 6. The migration from version 5 adds nullable `late_night_phone_minutes` and `main_phone_purpose` with an `UNKNOWN` default. Existing check-ins remain intact; old entries do not receive invented late-night values or purposes.

The two new optional check-in fields are included in CSV export.

## User-visible behavior

The Insights screen shows the advisor's selected action, the evidence-based explanation returned by the engine, any derived observations, the source record date, and the existing non-medical disclaimer. It also indicates whether screen time is a running partial-day total, a completed-day total, unavailable, or legacy/unverified.

The advisor uses project-defined rule thresholds. A recommendation is a prompt for reflection, not a diagnosis, proof of causation, or prediction of future stress.

## Regression model status

The Plan A regression inference module remains test-only and is not part of the Android app runtime. Its training dataset is synthetic and its label-generation process is undocumented. It predicts same-day self-reported stress from same-day screen time and sleep, while Resilio already collects a self-reported stress rating. Showing that output as a real-user stress prediction would overstate what the current data supports. Its existing Kotlin parity and unit tests remain available separately.

## Verification performed

- Android JVM unit tests: **74 passed, 0 failures, 0 errors**.
- New advisor integration unit tests: **5 passed**.
- `:app:assembleDebug`: **BUILD SUCCESSFUL**.
- `:app:compileDebugAndroidTestKotlin`: **BUILD SUCCESSFUL**, including the database migration and Insights UI test sources.
- `:app:lintDebug`: **BUILD SUCCESSFUL**.
- The instrumentation tests were compiled but not executed because this workspace had no attached Android device or emulator. Physical-device behavior remains to be verified.
