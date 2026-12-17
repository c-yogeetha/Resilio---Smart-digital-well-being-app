# Resilio — IDA and AI Concepts: Code Map

This document maps the Intelligent Data Analysis (IDA) and Artificial Intelligence concepts demonstrated by the submitted code. It distinguishes implemented Android behaviour from the separate experimental ML workspace.

## 1. IDA concepts and implementation locations

| IDA concept | How Resilio uses it | Main implementation |
|---|---|---|
| Data acquisition | Reads app foreground events and usage summaries from Android's Usage Access APIs; collects stress/sleep check-ins and habit/task actions from the user | `app/src/main/java/com/team/wellbeing/data/UsageStatsRepository.kt`, `LateNightUsage.kt`, `DailyCheckIn.kt`, `DashboardScreen.kt` |
| Data integration | Combines daily usage aggregates with optional daily check-in values by date for insights | `data/ResilioDatabase.kt` → `getRecentWellbeingRecords()` / `getAllWellbeingRecords()` |
| Data modelling / schema design | Stores different record types in purpose-specific relational tables with primary keys | `data/ResilioDatabase.kt` |
| Data validation | Checks source columns, numeric conversion, required values, domain ranges and duplicates before model preparation | `research-data/resilio-ml-handoff/prepare_resilio_data.py`; `ai-engine/ml-plan-a/src/resilio_ml/data/validation.py` |
| Data cleaning | Normalizes numeric types and categorical whitespace; rejects invalid rows and duplicate source records | `research-data/resilio-ml-handoff/prepare_resilio_data.py` |
| Data transformation / feature engineering | Maps source fields to the model schema (`daily_screen_time_hours` → `screen_time_hrs`, etc.); derives advisor facts from user metrics | `prepare_resilio_data.py`; `app/src/main/java/com/team/wellbeing/ai/Knowledge.kt` |
| Descriptive statistics | Calculates recent averages and summaries for screen time, sleep, stress and sleep quality | `app/src/main/java/com/team/wellbeing/data/WellbeingAnalyzer.kt` |
| Exploratory / comparative analysis | Compares matched higher- and lower-screen-time days when sufficient observations exist; reports patterns as associations | `data/WellbeingAnalyzer.kt` |
| Robust statistics / personal baselines | Uses median and median absolute deviation (MAD) to estimate an individual reference range; uses a zero-MAD fallback | `app/src/main/java/com/team/wellbeing/baseline/PersonalBaselineEngine.kt` |
| Time-series / event aggregation | Converts timestamped foreground/background events into per-day and late-night foreground durations | `data/UsageStatsRepository.kt`, `data/LateNightUsage.kt` |
| Data visualisation | Presents trend summaries, comparisons, personal baselines and usage summaries in the Compose UI | `app/src/main/java/com/team/wellbeing/ui/screens/InsightScreens.kt`, `DashboardScreen.kt` |
| Database querying | Uses parameterized SQLite queries, aggregates and joins to retrieve the user's history | `data/ResilioDatabase.kt`; see [Database Guide](DATABASE_GUIDE.md) |
| Data export | Exports local wellbeing and late-night review records to CSV | `app/src/main/java/com/team/wellbeing/data/WellbeingCsvExporter.kt` |
| Reproducibility / data lineage | Records dataset provenance, source hash, validation counts and deterministic sample seed | `research-data/resilio-ml-handoff/prepare_resilio_data.py`, `data_quality_report.txt`; `ai-engine/ml-plan-a/configs/plan_a.yaml` |

### IDA workflow at a glance

`Acquire → validate → clean → transform → store → query → analyse → visualise / export`

For the public ML dataset, the preparation script found 15,000 rows and 13 source columns, zero missing source cells, zero exact duplicate records (ignoring `user_id`), zero duplicate IDs and zero rows removed by its configured validation. The 500-row development subset is a deterministic occupation-proportional sample (seed 42); the full 15,000-row model table is retained separately.

## 2. AI concepts and implementation locations

### 2.1 Implemented in the Android app: rule-based expert system

| AI concept | How it is used | Main implementation |
|---|---|---|
| Knowledge representation | Represents observations and derived propositions as named facts; stores thresholds and IF–THEN rules | `app/src/main/java/com/team/wellbeing/ai/Knowledge.kt` |
| Rule-based reasoning | Applies project-defined rules to screen time, sleep, stress, late-night activity and phone-use purpose | `ai/Knowledge.kt`, `ai/ForwardChainer.kt` |
| Forward chaining | Repeatedly fires rules whose premises are known, adding derived facts until no more rules apply | `app/src/main/java/com/team/wellbeing/ai/ForwardChainer.kt` |
| Horn-clause style rules | Rules express a set of conditions that imply a conclusion fact | `ai/Knowledge.kt` (`Rule`) |
| Constraint-based reasoning | Rejects recommendation candidates that lack required inputs or violate user/data constraints | `app/src/main/java/com/team/wellbeing/ai/Recommender.kt` |
| Heuristic / priority selection | Ranks feasible recommendation candidates and selects the highest-priority option | `ai/Recommender.kt` |
| Explainability / reasoning trace | Records input validation, facts derived, rules fired, rejected candidates and final selection | `ai/Contracts.kt`, `ai/Knowledge.kt`, `ai/ForwardChainer.kt`, `ai/AdvisorEngine.kt` |
| Missing-data handling | Preserves unavailable values as missing; returns an insufficient-data result instead of fabricating inputs | `ai/Knowledge.kt`, `ai/AdvisorEngine.kt` |
| Personalisation | Uses the user's own historical median/MAD baseline rather than only a population-wide threshold | `app/src/main/java/com/team/wellbeing/baseline/PersonalBaselineEngine.kt` |

**Runtime path:** `WellbeingAdvisor.evaluate()` adapts local database records → `advise()` sanitizes input and derives facts → `forwardChain()` derives additional facts → `recommend()` checks constraints and selects an explanation-backed recommendation.

This is symbolic, explainable AI. It does not diagnose a medical or mental-health condition.

### 2.2 Optional generative assistant: Ask Resilio

The Android app also contains an optional BYOK natural-language explanation interface. Its implementation is separate from the rule-based expert system:

| Component | Implementation |
|---|---|
| Mascot and conversation UI | `app/src/main/java/com/team/wellbeing/ui/screens/AskResilioScreen.kt` |
| Provider configuration and HTTPS request | `app/src/main/java/com/team/wellbeing/ai/ResilioChat.kt` |
| Local, date-bounded context snapshot | `ResilioChatContextBuilder` in `ResilioChat.kt` |
| API key at-rest protection | AES-GCM ciphertext in private preferences; AES key generated/stored using Android Keystore |
| Data-sharing consent | Explicit per-device consent before a provider request; consent can be revoked |

The user configures an OpenAI-compatible Chat Completions HTTPS endpoint, model and API key. The app sends the user's prompt and a limited 30-day daily aggregate of screen time, self-reported sleep and stress directly to that provider after consent. It excludes app labels, package names and raw per-app usage. There is no Resilio-owned chat backend and no model is trained by this project for the chatbot. The raw key is not persisted in plaintext, but it must be available in the app process to make a request; client-held BYOK credentials should not be described as inaccessible to a device owner or a compromised device. Provider terms and data handling apply.

Ask Resilio is a natural-language interface, not the source of truth for the statistics or the recommendation rules. The local Kotlin rule-based advisor remains authoritative for its explanation trace and recommendations.

### 2.3 Separate research workspace: supervised machine learning

| ML concept | How it appears in the research code | Main implementation |
|---|---|---|
| Supervised learning | Learns from labelled feature/target rows; target is numeric `stress_level` | `ai-engine/ml-plan-a/src/resilio_ml/models/train.py` |
| Regression | Predicts a continuous stress score rather than a class label | `models/baseline.py`, `models/train.py` |
| Ridge Regression | Selected experiment B model using `screen_time_hrs` and `sleep_hrs` | `configs/plan_a.yaml`, `reports/phase3_selection_record.json` |
| Baseline comparison | Compares against a mean `DummyRegressor` and Linear Regression | `models/train.py` |
| Feature preprocessing | Uses numeric scaling and categorical one-hot encoding within scikit-learn pipelines | `src/resilio_ml/preprocessing.py` |
| Train/test split | Uses a shuffled 80/20 split with seed 42 | `configs/plan_a.yaml`, `src/resilio_ml/workflow.py` |
| Cross-validation | Compares candidates using shuffled 5-fold CV on training data only | `src/resilio_ml/models/train.py` |
| Model evaluation | Reports regression metrics including MAE, RMSE and R² | `src/resilio_ml/evaluation.py`, `reports/phase3_experiment_report.md` |
| Model persistence / validation | Saves model metadata and checks expected schema/configuration before inference | `src/resilio_ml/persistence.py`, `src/resilio_ml/inference.py` |
| Inference parity | Tests that the separate Kotlin inference implementation matches Python outputs for constructed cases | `ai-engine/ml-plan-a/kotlin-inference/src/`, `tools/verify_python_kotlin_parity.py` |

**Important integration boundary:** the Plan A ML model is an offline research experiment. It is not called by the Android app's live Insights screen. The live Android advisor is the Kotlin rule-based system described in §2.1. The training data is synthetic and cannot establish real-world predictive or clinical validity.

## 3. Concepts not implemented (do not claim in a presentation)

- No neural network or deep learning model.
- No model is trained by Resilio for the chatbot; Ask Resilio calls a user-configured external provider.
- No clustering or reinforcement learning in the delivered runtime.
- No causal inference: observed relationships are descriptive associations only.
- No live cloud ML endpoint or server-side prediction service.
- No web-scraping pipeline is present in the current Git repository. See [Web Scraper Status](WEB_SCRAPER_STATUS.md).

## 4. Suggested concise presentation explanation

> Resilio applies IDA through on-device data acquisition, validation, SQLite storage, missing-data-aware analysis, personal baselines, visualisation and CSV export. Its local advisor is an explainable rule-based expert system using forward chaining, constraints and an evidence trace. It also offers an optional BYOK generative assistant that explains a consented aggregate snapshot through a user-configured external provider; this assistant does not replace the local rule engine. A separate synthetic-data Ridge Regression experiment is not integrated into Android runtime.
