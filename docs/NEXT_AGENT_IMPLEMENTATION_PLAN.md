# Resilio — Next-Agent Implementation Plan

**Status date:** 17 December 2026  
**Repository:** `c-yogeetha/Resilio---Smart-digital-well-being-app`  
**Base:** `main` includes PR #6 (`7aa85013b058b343602804a74308b1998c7f18cf`).  
**Current work branch:** `phase/p2-insights-late-night-chatbot`.

This document is an implementation handoff, not a claim that every item below is complete. Inspect the current branch before changing code. Preserve the native Kotlin/Jetpack Compose/SQLite implementation and the offline-first model.

## 1. Product objective

Make Resilio useful when the person does not complete a daily check-in. Screen-time history may be available independently from sleep and stress. The app must analyse the observations it actually has, skip missing dates/fields, and explain when there is insufficient evidence. It must never manufacture a sleep duration, stress rating, screen-time total, correlation, or prediction to fill a gap.

The local, explainable wellbeing advisor remains the deterministic rule-based engine. An optional API-powered natural-language assistant is a separate interface over actual Resilio records; it must not replace the rule engine or become the source of truth for statistics.

## 2. Verified baseline before this phase

- PR #6, **P1: Preserve historical usage records**, is merged into `main` as `7aa8501`.
- P1 introduced guarded history-preserving refresh/merge behaviour, usage-coverage status, persisted app/hourly usage tables, background collection, database migration and CSV export changes.
- The application is Kotlin + Jetpack Compose + Material 3 with local SQLite. Core collection and analysis do not require a server.
- The existing advisor is an on-device rule-based expert system. It is not an LLM chatbot.
- Plan A is a separate synthetic-data stress-regression experiment. It is not part of Android runtime and must not be presented as a validated real-user wellbeing model. Do not retrain it for the sparse-history problem. Missing records are not labels and cannot be recovered by supervised learning without an independent source of truth.

## 3. Changes already made on this branch

### 3.1 Sparse-history pattern analysis

`app/src/main/java/com/team/wellbeing/data/WellbeingAnalyzer.kt`

- Analysis uses an explicit comparison date and a rolling 30-calendar-day window, rather than relying on the newest 14 database rows. This lets older observations remain eligible when daily check-ins are missed.
- Missing dates are not synthesised; null fields are not converted to zero.
- Screen-time averages include only verified complete usage observations. Self-reported sleep, sleep quality and stress are independently summarised from their own valid recorded values.
- Stress comparisons require four real matched days with complete screen time and a valid self-reported stress value. Sleep comparisons use a separate set of complete screen-time/sleep pairs, so missing stress does not discard an otherwise valid sleep observation (and vice versa). Each outcome is compared only when it has enough actual pairs.
- Output describes observed associations, not causation or a clinical/ML prediction. Recommendations use the available observation count for the relevant metric.
- Dashboard supplies the current local date as the analysis reference date.

### 3.2 Personal baseline visible

`app/src/main/java/com/team/wellbeing/ui/screens/DashboardScreen.kt` now requests a 30-day personal-baseline window, retaining the minimum of five valid observations per metric.

`app/src/main/java/com/team/wellbeing/ui/screens/InsightScreens.kt` now renders the existing `PersonalBaselineCard`. The card previously existed in source but was not called by the Insights screen. Copy now says valid observations are required and missing dates are skipped.

### 3.3 Late Night navigation and attribution

`DashboardScreen.kt` no longer changes the selected tab to Late Night automatically when new review rows arrive. Home remains the default. A pending-review card is displayed when a collected window has unreviewed app rows; the user explicitly taps it to open Late Night.

`app/src/main/java/com/team/wellbeing/data/LateNightUsage.kt` filters the Resilio package, resolved default Home/launcher, Android System UI and packages without a launch intent. Launchable user-facing apps remain eligible, including legitimate preinstalled apps. Validate this against multiple OEMs: package visibility and app launch-intent behaviour vary by device/Android release.

### 3.4 Tests updated

- Sparse history spanning a 30-day calendar window.
- Explicit window excludes older observations.
- Migrated legacy screen-time rows remain visible, do not enter verified averages, and can support a separate exploratory pattern check when enough matched check-ins exist.
- Sleep pattern comparisons remain available even when stress check-ins are absent, and vice versa.
- Launcher/System UI/own app/non-launchable filtering.
- Updated Insights screenshot references for light and dark themes.

## 4. Current verification on this branch

Run from the repository root with JDK 17 and the Android SDK configured:

```bash
./gradlew testDebugUnitTest lintDebug --no-daemon --max-workers=1
./gradlew assembleDebug assembleDebugAndroidTest --no-daemon --max-workers=1
./gradlew testDebugScreenshotTestDefaultTestSuite --no-daemon --max-workers=1
```

On the current InstaBox checkout, the following completed successfully:

- 107 unit tests: 0 failures, 0 errors.
- `lintDebug`: success.
- `assembleDebug`: success.
- `assembleDebugAndroidTest`: success (instrumentation APK compiled; this is not the same as executing tests on a physical phone/emulator).
- Screenshot suite: 8 tests, success after updating the two affected Insights reference images (dark and light).
- `git diff --check`: clean.

**Not verified yet:** running the app on the user's physical Android phone, real UsageStats attribution, background/boot behaviour under the phone OEM's battery restrictions, permissions, notification delivery, and interaction flows. Do not claim physical-device acceptance based on the build results above.

## 5. Work remaining — implementation order

### P2-A. Validate and harden data correctness on a real device

1. Install the debug build without clearing app data or uninstalling the existing app. Before any destructive test, export CSV from Profile and retain a copy.
2. Confirm Usage Access is enabled. Compare today's aggregate with Android Digital Wellbeing, noting that OS counters and the app may have different boundary/rounding rules.
3. Confirm previously stored complete days survive app relaunch, manual refresh, no-permission state, empty event query, and a partial event-history response.
4. Verify dates around midnight, timezone changes, DST where applicable, first-use/last-use windows, and the 30-day coverage labels.
5. Inspect app-level rows and compare the top apps with Android Settings. Check that the default launcher, System UI, Resilio and non-launchable components are absent, while valid launchable apps remain.
6. Test background collection after force-stop/reboot and under OEM battery optimisation. Record exact phone model, Android version, permission state and observed results. Do not promise periodic execution at an exact time: WorkManager/AlarmManager are best-effort under system policy.
7. Verify Home remains selected after a pending Late Night review is collected; verify the review card and notification each open the correct review without replacing the Home landing state.

Acceptance: no database history regression; each statistic identifies its source/coverage; partial or absent data is never represented as a complete zero; manual and background refresh are safe to repeat.

### P2-B. Complete Late Night review behaviour

1. Add/extend UI tests around pending, reviewed, empty and not-yet-collected states.
2. Verify app attribution on physical devices. Do not broaden package filtering to all system apps: some OEM/system applications are real user-facing apps. Base inclusion on the resolved default Home package, System UI, own package and launchability, then review edge cases from device logs.
3. Preserve the user's review classification during recollection. A fresh collection must not silently reset the `productive` / intent review fields. Check the merge/replace path against `ResilioDatabase.replaceLateNightUsage` before altering it.
4. Confirm notification permission is handled contextually and that the in-app pending card remains available when notifications are denied.

Acceptance: no unsolicited navigation; Home shows a clear pending count; a tap opens the review; reviewed states persist across refresh and restart; no obvious system UI/launcher noise.

### P2-C. Make Insights explain what is and is not known

1. Confirm the 30-day calendar query returns the intended date range from SQLite and that the current date is supplied explicitly.
2. Inspect the chart aggregation separately from averages and matched-day analysis. A chart may display a partial lower bound, but averages/patterns must use only verified complete totals.
3. Keep independent counts for verified screen-time days, check-in days, sleep entries, stress entries and matched screen-time/stress days. These separate sleep/stress counts are now implemented in `WellbeingInsights` and the Insights coverage card.
4. Distinguish source/provenance in UI: Android-observed screen time; user-reported sleep/stress; Health Connect measured/imported values; model-estimated values (not currently implemented); unavailable.
5. Show an actionable empty state that identifies the missing permission/history/number of valid observations. Never substitute a synthetic/demo value in the user's actual dashboard.
6. Add edge-case tests for duplicate date rows, partial totals, no Usage Access, old unverified rows, irregular check-ins, independent null fields and out-of-range values.

Acceptance: a person with irregular entries can still get a comparison once the threshold of actual observations is met; the UI states the sample size and analysis window; no gap is silently filled in.

### P2-D. Health Connect sleep (optional, separate workstream)

1. Inspect Health Connect availability and its current Android API requirements before coding.
2. Request only the sleep permissions needed, explain why, and let the user decline without affecting screen-time collection or manual check-ins.
3. Query only the required time range; handle permission revocation, missing records, duplicated/overlapping sessions, timezone boundaries, and source provenance.
4. Persist the source and measurement interval. Keep Health Connect observations distinct from manually entered sleep and any future model estimates.
5. Do not infer subjective stress from Health Connect sleep or phone usage. Do not automatically label a sleep gap as zero hours.

Acceptance: permission denial or missing Health Connect records yields “not available”, not a fabricated estimate; manual entry continues to work.

### P2-E. Ask Resilio chatbot + small mascot — implemented, verify on phone

The current branch now implements the first end-to-end BYOK chat flow:

- `app/src/main/java/com/team/wellbeing/ui/screens/AskResilioScreen.kt` adds a small mascot, Home/Insights entry point, conversation dialog, prompt chips, provider settings, loading/error states and a consent dialog.
- `app/src/main/java/com/team/wellbeing/ai/ResilioChat.kt` implements OpenAI-compatible Chat Completions configuration/client, a 30-day local aggregate context builder, and Android Keystore-backed API-key storage.
- `AndroidManifest.xml` declares INTERNET permission. No Resilio backend is created.
- The user configures an HTTPS-compatible provider base URL, model and API key. Defaults are OpenAI's compatible endpoint and `gpt-6-luna`; a user key and network/provider availability are required for replies. GPT-6 Luna is listed by OpenAI as supporting the Chat Completions endpoint. Other providers must implement the compatible `/chat/completions` request/response shape.
- API keys are encrypted as AES-GCM ciphertext in private preferences using an AES key generated/stored by Android Keystore. The user can remove the key; removal also revokes data-sharing consent. The complete Ask Resilio preference file is excluded from cloud backup and device transfer because the Keystore key is non-exportable; restoring a device requires the user to reconfigure the provider and consent again. The key is decrypted in the app process when making requests, so do not claim it is inaccessible to the device owner or a compromised device.
- Before first transmission, the user must consent to sending the question plus a 30-day date-bounded summary of daily aggregate screen time, self-reported sleep/quality/stress, counts, source/coverage descriptions and the existing pattern summary. App labels, package names, contacts and detailed per-app data are excluded. Requests go directly from the phone to the user's configured provider over HTTPS. Provider privacy/retention terms apply. Consent can be turned off.
- The assistant is instructed to distinguish verified totals, partial lower bounds, unverified historical values and user-reported fields; it must not invent missing data, claim causation or diagnose. The existing deterministic Kotlin rule-based advisor remains separate and authoritative for its recommendations.
- The conversation is in memory only; core app functionality stays available offline. Chat replies require a configured API key and network.

Tests added: `ResilioChatContextBuilderTest` verifies date bounds, source labels, missing values and aggregate-only disclosure; `ExampleInstrumentedTest.askResilioApiKeyIsEncryptedAtRestAndCanBeRemoved` verifies ciphertext storage and explicit key removal on an Android device/emulator. The instrumentation test has been compiled into the test APK; GitHub's emulator job / physical-device runtime result must still be checked before claiming it executed.

Still verify on a real phone: enter a user-owned provider key, test a successful request and invalid key/model/network errors, revoke consent, remove the key, inspect no logs contain the key, verify Android Keystore behavior across app relaunch, and confirm a provider request is not sent before consent. Check provider-specific endpoint/model compatibility. Never put the user's actual key into source control, logs, PR comments or this document.

Security boundary: BYOK stores a client-side credential. Keystore protects it at rest but not from a rooted/compromised device or code running with the app's privileges. If product requirements later need central key custody, multiple providers with incompatible APIs, server-side moderation/rate limits, or stronger credential separation, design a separately reviewed backend proxy and secret-management system; it is not included in this branch.

### P2-F. Screen-by-screen UI pass

After data and navigation are stable, review the whole native Compose application rather than adding cards indiscriminately:

- **Home:** today's reliable summary, source/coverage, check-in status, active focus session, pending Late Night review, Ask Resilio entry.
- **Insights:** daily/weekly/monthly visualisations, 30-day baseline, separate observation counts, matched-day analysis, descriptive recommendations, recent logs and explanations for missing data.
- **To-do:** practices, scheduled/upcoming/later focus tasks, one timer, clear completion and undo states.
- **Late Night:** date and time window, per-app durations, editable productivity/intent classification, review-pending/reviewed states.
- **Profile:** permissions, background-collection status, data export/delete, Health Connect connection state and chatbot provider settings.

Maintain Material 3, responsive Compose layouts, accessibility labels/touch targets, readable contrast, light/dark theme parity, and reasonable scrolling. Use screenshot tests for representative light/dark states and Compose UI/instrumentation tests for interaction. Keep the current feature set working.

## 6. ML guidance — do not train a model to fill missing user history

The requested “pattern from the past even if data hasn't been entered every day” is a missing-observation analytics problem, not a model-training problem. The branch now uses a 30-calendar-day window and requires four real matched usage/stress days. More complete observations improve statistical power; a model cannot recover a person's unreported stress rating or actual sleep duration from missing rows.

Plan A's synthetic stress model is unrelated to this requirement and must not be connected to production. A future sleep-estimation model would require a clearly defined target, independently measured ground truth (for example, consented Health Connect sleep records), enough valid labelled samples, leakage checks, user-level/time-based holdout, and calibration/uncertainty reporting. Do not use synthetic Kaggle labels as validation for an individual's health. Do not train another model merely to satisfy a feature checklist.

## 7. Suggested agent execution protocol

1. Read this document, `docs/DATA_PROVENANCE.md`, `docs/DATABASE_GUIDE.md`, `docs/IDA_AI_CONCEPT_MAP.md`, and the exact code paths mentioned above.
2. Confirm the worktree/branch and fetch `origin/main`. Do not overwrite unrelated user changes.
3. Reproduce the current test/build baseline before edits.
4. Work in small commits grouped by P2-A / P2-B / P2-C / P2-D / P2-E / P2-F. Keep optional Health Connect and chatbot/backend changes separate from the core offline improvements.
5. For each changed data path, add deterministic tests first; then build, lint, screenshot tests and relevant instrumentation/UI tests.
6. For backend or paid provider deployment, inspect the existing cloud account/resources and present any cost/resource changes before creating or modifying infrastructure. Never print credentials or commit secrets.
7. At completion, report exact commit IDs, changed files, commands and exit statuses, real-device test coverage, known limitations, and links to any PR. Do not mark the task complete from compilation alone.

## 8. Definition of done for this handoff

The current branch covers sparse-history analysis, visible baseline, preservation/display of migrated legacy screen-time rows with a separate exploratory pattern check, Home pending-review affordance, Late Night attribution filter, and an optional BYOK Ask Resilio mascot/chat flow, with tests/build/lint/screenshot verification as stated in section 4. The next agent must still complete real-device validation, full Insights provenance/empty-state coverage, optional Health Connect, provider runtime testing and the broader screen-by-screen UI pass. No Resilio chatbot backend, model retraining, Health Connect integration or physical-device certification is claimed as done here.
