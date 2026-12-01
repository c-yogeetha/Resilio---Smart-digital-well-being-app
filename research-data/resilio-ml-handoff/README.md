# Resilio — AI/ML Dataset Handoff

## Source and provenance

- **Dataset:** *Sleep, Screen Time and Stress Analysis* — Jaykumar Joshi (`jayjoshi37`).
- **Original Kaggle listing:** https://www.kaggle.com/datasets/jayjoshi37/sleep-screen-time-and-stress-analysis
- **Public CSV mirror used for retrieval:** https://github.com/deepeshkansotia/Sleep-Screen-Time-and-Stress-Analysis/blob/main/sleep_mobile_stress_dataset_15000.csv
- **Kaggle metadata snapshot:** version 1; updated **11 March 2026**; listing metadata identifies CC0: Public Domain.
- **Rows and columns:** 15,000 rows × 13 source columns.
- **Data type:** an independent project describing this exact Kaggle dataset identifies the rows as synthetic: https://github.com/grizeldaudria/EDA-Preprocessing-and-Data-Visualization-on-Sleep-Screen-Time-and-Stress-Analysis

The update date is the Kaggle listing's metadata date. The source does not provide a verified real-world collection year. Do not describe these rows as real participants or say that they were collected in 2026. See [`docs/DATA_PROVENANCE.md`](../../docs/DATA_PROVENANCE.md) for the complete source register and caveats.

## Files

| File | Purpose |
|---|---|
| `extracted/Resilio_ML_Dataset_Handoff/processed/kaggle_cleaned_full.csv` | Validated source table with original 13 columns; `user_id` retained for audit only |
| `extracted/Resilio_ML_Dataset_Handoff/processed/kaggle_model_train_full.csv` | Full model-ready table using all 15,000 retained rows |
| `extracted/Resilio_ML_Dataset_Handoff/processed/kaggle_model_dev_500.csv` | Deterministic occupation-proportional 500-row subset for quick development/debugging |
| `data_quality_report.txt` | Row counts, missingness, duplicate checks, range checks, categories and source SHA-256 |
| `prepare_resilio_data.py` | Reproducible local CSV cleaning and export script |
| `Resilio_ML_Dataset_Handoff.zip` | Portable archive of the handoff script and processed outputs |

The original raw CSV is not included as a separate raw-input file. Obtain it from the Kaggle listing or cited mirror before rerunning the preparation script.

## Audit result

- Source rows: 15,000; source columns: 13.
- Missing source cells: 0.
- Exact duplicate records (ignoring `user_id`): 0.
- Duplicate `user_id` values: 0.
- Rows removed for missing or out-of-range values: 0.
- Rows retained: 15,000.

The cleaner did not impute, clip or fabricate values. It validates the source schema, converts numeric columns, trims categorical whitespace, checks required fields and numeric ranges, removes invalid/duplicate rows if found, maps columns to the model schema, and creates a reproducible 500-row occupation-proportional sample (seed 42).

## Model table schema

| Column | Role | Source field |
|---|---|---|
| `age` | Candidate predictor (experiment A) | `age` |
| `gender` | Candidate categorical predictor (experiment A) | `gender` |
| `screen_time_hrs` | Predictor (experiments A and B) | `daily_screen_time_hours` |
| `sleep_hrs` | Predictor (experiments A and B) | `sleep_duration_hours` |
| `activity_min_day` | Candidate predictor (experiment A) | `physical_activity_minutes` |
| `stress_level` | Continuous regression target | `stress_level` |
| `source` | Provenance metadata only; exclude from X | Project-generated constant tag |

`user_id` is retained in the cleaned audit copy but excluded from the model table. Experiment A uses age, gender, screen time, sleep and physical activity. Experiment B uses only screen time and sleep. Neither uses same-day `stress_level` as an input.

## Mapping and availability limitations

- `phone_usage_before_sleep_minutes` is not equivalent to the app's optional estimate of phone use after 11 PM.
- Source `sleep_quality_score` is on a 1–10 scale; Resilio's check-in quality is 1–5.
- Kaggle occupation is not the same as a student's year of study.
- The app does not currently collect age, gender or physical activity. Experiment A is therefore a dataset benchmark, not an Android-ready model. Experiment B is closer to available inputs but has limited product value and is still not integrated.
- Primary Google Form responses were exploratory and are not merged into this synthetic Kaggle dataset.

## Reproduce

Requires Python 3 and pandas. Download the original source CSV and pass its path explicitly:

```bash
python3 -m venv .venv
. .venv/bin/activate
python -m pip install pandas
python prepare_resilio_data.py --input /path/to/sleep_mobile_stress_dataset_15000.csv --out ./processed
```

The Python preparation script is a local CSV cleaning utility. It does not scrape Kaggle or any website.
