# Resilio — Data Provenance, Sources and Dates

This document distinguishes data collected on the phone from external research data. It records source dates only where a source supports them.

## 1. Data used by the Android application

| Data | Source | How it enters Resilio | Is it web-scraped? |
|---|---|---|---|
| Daily screen time and app foreground events | Android OS `UsageStatsManager` / `UsageEvents` on the user's device | Read after the user grants Usage Access; app aggregates durations | No |
| Late-night per-app usage | Android OS `UsageEvents` | Resilio aggregates the 10:30 PM–5:00 AM window and stores the app rows for user review | No |
| Stress level | User | Daily self-report (1–10) | No |
| Sleep duration and sleep quality | User | Daily self-report; duration is stored in minutes and quality on the app's 1–5 scale | No |
| Optional late-night phone estimate and main phone-use purpose | User | Optional check-in fields | No |
| Productivity / intentionality review | User | Review of each late-night app row; nullable until reviewed | No |
| Practices, habit completions and focus tasks | User actions | Stored in local SQLite tables | No |

Resilio does not require a backend server for these features. The app does not scrape a website to obtain the user's usage, sleep or stress information.

### Optional Ask Resilio provider sharing

Ask Resilio is disabled until the user configures an OpenAI-compatible provider and explicitly consents to sharing a request. For each question, the Android app constructs a 30-calendar-day summary from the saved daily records and sends that summary plus the user's prompt directly to the configured provider over HTTPS. The summary can contain daily aggregate screen-time totals (labelled verified, partial lower bound or historical/unverified), and self-reported sleep duration, sleep quality and stress. It includes date range, record counts and pattern-analysis text. It deliberately excludes app labels, package names, contacts and detailed per-app foreground records. No Resilio-operated chatbot backend is used.

The provider API key is encrypted at rest with AES-GCM using an AES key stored in Android Keystore. The key is decrypted in the application process when making a provider request; BYOK does not make the credential inaccessible to a device owner or compromised device. The user can remove the saved key and revoke consent in Ask Resilio settings. The user-selected provider's own terms, privacy policy and data retention practices govern the transmitted prompt and summary.

## 2. External dataset used for the separate ML experiment

**Dataset title:** *Sleep, Screen Time and Stress Analysis*  
**Creator / Kaggle owner:** Jaykumar Joshi (`jayjoshi37`)  
**Kaggle listing:** https://www.kaggle.com/datasets/jayjoshi37/sleep-screen-time-and-stress-analysis  
**Public CSV mirror used in the project handoff:** https://github.com/deepeshkansotia/Sleep-Screen-Time-and-Stress-Analysis/blob/main/sleep_mobile_stress_dataset_15000.csv  
**Version / listing date:** the available Kaggle metadata snapshot identifies version 1 and an update timestamp of **11 March 2026**. This is the listing's update date, not a verified date when observations were collected.  
**Licence in listing metadata:** CC0: Public Domain (verify the current Kaggle listing before redistribution).  
**Rows / columns:** 15,000 rows and 13 source columns.  
**Data type:** synthetic, according to an independent project analysing this exact Kaggle dataset. It must not be described as 15,000 real participants.

### Publication / collection-year clarification

The source does not establish a verified real-world collection year. The only date recorded here is the Kaggle listing's metadata update date, 11 March 2026. Because the records are synthetic, do not say that the dataset represents people surveyed or monitored in 2026 (or any other year).

### Source columns

The source CSV contains the following 13 fields:

1. `user_id`
2. `age`
3. `gender`
4. `occupation`
5. `daily_screen_time_hours`
6. `phone_usage_before_sleep_minutes`
7. `sleep_duration_hours`
8. `sleep_quality_score`
9. `stress_level`
10. `caffeine_intake_cups`
11. `physical_activity_minutes`
12. `notifications_received_per_day`
13. `mental_fatigue_score`

### Project model-table mapping

The preparation script creates a seven-column model table:

| Model-table column | Source column | Use |
|---|---|---|
| `age` | `age` | Candidate predictor in experiment A |
| `gender` | `gender` | Categorical candidate predictor in experiment A |
| `screen_time_hrs` | `daily_screen_time_hours` | Predictor in experiments A and B |
| `sleep_hrs` | `sleep_duration_hours` | Predictor in experiments A and B |
| `activity_min_day` | `physical_activity_minutes` | Candidate predictor in experiment A |
| `stress_level` | `stress_level` | Continuous regression target |
| `source` | Project-generated constant `kaggle_synthetic_jayjoshi` | Provenance metadata only; never a predictor |

`user_id` is retained in the cleaned audit CSV but excluded from the model table. The first experiment uses age, gender, screen time, sleep and activity; experiment B uses only screen time and sleep. Neither experiment uses same-day stress as an input.

### Files included in the repository

- `research-data/resilio-ml-handoff/extracted/Resilio_ML_Dataset_Handoff/processed/kaggle_cleaned_full.csv` — 15,000-row cleaned source table with audit ID.
- `.../kaggle_model_train_full.csv` — 15,000-row model-ready table.
- `.../kaggle_model_dev_500.csv` — deterministic 500-row development subset.
- `research-data/resilio-ml-handoff/data_quality_report.txt` — data quality counts and source fingerprint.
- `research-data/resilio-ml-handoff/prepare_resilio_data.py` — reproducible preparation code.

The original raw CSV is not stored as a separate raw-input file in this repository. The ZIP contains the preparation script and processed outputs. To rerun preparation from raw data, obtain the source CSV from the Kaggle listing or the cited mirror and pass its path to the script.

## 3. Synthetic-data evidence and limitations

An independent project that references the same Kaggle listing describes the 15,000 records as synthetic. This is secondary documentation, not a primary data-generation specification from the dataset creator. The dataset handoff does not document a complete generative process for `stress_level`; therefore:

- Treat it as synthetic development/benchmark data.
- Do not describe the records as real survey participants or clinical observations.
- Do not claim its model metrics represent real-world accuracy.
- Do not infer causation from correlations or regression fit.
- Do not use it for diagnosis or treatment decisions.

## 4. Primary Google Form responses

The project team collected a small exploratory Google Form response set during early project work. It is not merged into the 15,000-row Kaggle training dataset and is not part of the checked-in ML handoff. Do not combine its responses with the synthetic rows or describe it as the ML model's training set. No public collection/publishing year is asserted here.

## 5. Web scraping status

No web-scraper source code, crawler configuration, scraping dependency or scraper execution instructions are present in the current `main` branch or the fetched project branches. The Kaggle CSV mirror is a public file source; the repository's preparation script reads a local CSV and performs validation/cleaning—it is **not** a web scraper. Resilio's Android usage records are obtained from Android APIs, not websites.

If a separate scraper was created outside this repository, its source repository/path and target website need to be identified before it can be preserved or documented. Do not claim that a scraper is included in this release.

## 6. Source register

1. **Kaggle dataset listing:** Jaykumar Joshi, *Sleep, Screen Time and Stress Analysis*. https://www.kaggle.com/datasets/jayjoshi37/sleep-screen-time-and-stress-analysis — listing metadata snapshot: version 1, updated 2026-03-11; no verified observation-collection year.
2. **CSV mirror:** deepeshkansotia, `Sleep-Screen-Time-and-Stress-Analysis`, CSV file. https://github.com/deepeshkansotia/Sleep-Screen-Time-and-Stress-Analysis/blob/main/sleep_mobile_stress_dataset_15000.csv — mirror used for project retrieval.
3. **Synthetic-data description:** grizeldaudria, `EDA-Preprocessing-and-Data-Visualization-on-Sleep-Screen-Time-and-Stress-Analysis`. https://github.com/grizeldaudria/EDA-Preprocessing-and-Data-Visualization-on-Sleep-Screen-Time-and-Stress-Analysis — independent project referencing the same Kaggle dataset and describing the records as synthetic.
4. **Android API documentation:** `UsageStatsManager`. https://developer.android.com/reference/android/app/usage/UsageStatsManager and `UsageEvents`. https://developer.android.com/reference/android/app/usage/UsageEvents — source of on-device usage-event access; not an external behavioural dataset.
5. **Project preparation code:** `research-data/resilio-ml-handoff/prepare_resilio_data.py` and its generated `data_quality_report.txt` — provenance hash, checks and transformations applied by this project.
