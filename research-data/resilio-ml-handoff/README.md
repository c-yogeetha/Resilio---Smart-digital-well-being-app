# Resilio — AI/ML dataset handoff

## Source

- Dataset: **Sleep, Screen Time and Stress Analysis — Jay Joshi**
- Original Kaggle listing: https://www.kaggle.com/datasets/jayjoshi37/sleep-screen-time-and-stress-analysis
- Public CSV mirror used for retrieval: https://github.com/deepeshkansotia/Sleep-Screen-Time-and-Stress-Analysis/blob/main/sleep_mobile_stress_dataset_15000.csv
- Source CSV: \`sleep_mobile_stress_dataset_15000.csv\`
- Kaggle dataset metadata: owner Jaykumar Joshi; version 1; updated 11 March 2026; licence identified as **CC0: Public Domain**.
- The downloaded mirror file is 910,129 bytes, matching the source-file size reported by Kaggle metadata.

An independent project describing this exact dataset identifies the 15,000 observations as **synthetic**:
https://github.com/grizeldaudria/EDA-Preprocessing-and-Data-Visualization-on-Sleep-Screen-Time-and-Stress-Analysis

Treat these rows as synthetic development data. Do not describe them as 15,000 real participants or use model scores from this dataset as proof of real-world validity.

## Files

| File | Purpose |
|---|---|
| \`kaggle_cleaned_full.csv\` | Validated source table with the original 13 columns; \`user_id\` is retained for audit only. |
| \`kaggle_model_train_full.csv\` | Full model-ready table using all 15,000 retained rows. **Use this as the primary training file.** |
| \`kaggle_model_dev_500.csv\` | Deterministic, occupation-proportional 500-row subset for quick development/debugging. |
| \`data_quality_report.txt\` | Row counts, missingness, duplicate checks, range checks, categories, decisions and source SHA-256. |
| \`prepare_resilio_data.py\` | Reproducible cleaning and export script. |

## Data audit result

The source file contained 15,000 rows and 13 columns. The audit found:
- 0 missing cells in the source columns.
- 0 exact duplicate records (ignoring \`user_id\`).
- 0 duplicate \`user_id\` values.
- 0 rows removed for missing or out-of-range values.
- 15,000 rows retained after validation.

Because every row passed validation, the cleaned source CSV retains all original records. Cleaning did not involve inventing, imputing, clipping or fabricating values.

## Model table schema

| Column | Role | Source field |
|---|---|---|
| \`age\` | Candidate predictor | \`age\` |
| \`gender\` | Candidate predictor (categorical) | \`gender\` |
| \`screen_time_hrs\` | Candidate predictor | \`daily_screen_time_hours\` |
| \`sleep_hrs\` | Candidate predictor | \`sleep_duration_hours\` |
| \`activity_min_day\` | Candidate predictor | \`physical_activity_minutes\` |
| \`stress_level\` | Regression target (y) | \`stress_level\` |
| \`source\` | Metadata only — **exclude from X** | Constant provenance tag |

Do not use \`user_id\` as a feature. The first model also excludes \`mental_fatigue_score\` because it is target-adjacent and may not be available in the app. Other source fields are not part of this initial candidate feature set.

**Android integration check:** these are candidate predictors based on the dataset and survey mapping, not a confirmed Android runtime contract. Before finalizing the model, verify that the app actually collects age, gender and physical activity. If an input is unavailable in the app, do not invent a value; either agree on adding that input to the app or retrain/evaluate a model using only fields the app can genuinely supply.

## Important mapping limits

- Kaggle \`phone_usage_before_sleep_minutes\` is not the same as the survey's estimated phone use **after 11 PM**. Do not map one to the other.
- Kaggle \`sleep_quality_score\` is on a 1–10 scale, whereas the primary survey's \`sleep_quality\` is on a 1–5 scale. Keep them separate.
- Kaggle occupation is not the same as a student's year of study.
- The app does not currently collect every Kaggle attribute. Do not silently add unavailable features to the Android inference contract.

## Training expectations

1. Start with \`kaggle_model_train_full.csv\`; use the 500-row file only for quick experiments.
2. Use a reproducible 80/20 train/test split (random seed 42).
3. Fit categorical encoding, scaling, imputation and feature selection inside a training-only pipeline.
4. Compare a simple regression baseline (for example, \`DummyRegressor(strategy="mean")\`) with Linear Regression or Ridge.
5. Report MAE, RMSE and R². Do not use classification accuracy for this continuous target.
6. Keep the held-out test set untouched until final evaluation.
7. Document the model, exact feature list, preprocessing, metrics, limitations and inference example.
8. Do not merge the primary Google Form records into the Kaggle training split. The primary survey is a separate, small, student-skewed exploratory check and is not included in this public handoff.

## Reproduce

Requires Python 3 and pandas:

\`\`\`bash
python -m pip install pandas
python prepare_resilio_data.py --input ../raw/sleep_mobile_stress_dataset_15000.csv --out ./processed
\`\`\`
