# Resilio — Repository Structure

This is the maintained layout of the `main` branch. Build outputs, Gradle caches, local SDK configuration and IDE state are generated/local files and are not source deliverables.

```text
Resilio/
├── app/
│   └── src/
│       ├── main/
│       │   ├── java/com/team/wellbeing/
│       │   │   ├── MainActivity.kt
│       │   │   ├── ai/                 # Live explainable rule-based advisor
│       │   │   ├── baseline/           # Personal median/MAD baselines
│       │   │   ├── data/               # Usage APIs, SQLite, timers, export, models
│       │   │   └── ui/                 # Compose screens, components and theme
│       │   ├── res/                    # Icons, themes and XML resources
│       │   └── AndroidManifest.xml
│       ├── test/                       # JVM unit tests
│       └── androidTest/                # Device/emulator UI tests
├── ai-engine/
│   └── ml-plan-a/
│       ├── src/resilio_ml/             # Separate Python/scikit-learn experiment
│       ├── tests/                      # ML pipeline tests
│       ├── configs/                    # Experiment and data contract
│       ├── reports/                    # CV, selection and holdout results
│       ├── docs/                       # Model card and integration boundary
│       └── kotlin-inference/           # Separate Kotlin inference/parity module
├── research-data/
│   └── resilio-ml-handoff/
│       ├── prepare_resilio_data.py     # Local CSV validation/cleaning/export
│       ├── data_quality_report.txt
│       ├── README.md                   # Dataset handoff and schema
│       ├── Resilio_ML_Dataset_Handoff.zip
│       └── extracted/.../processed/    # Cleaned and model-ready CSVs
├── docs/
│   ├── IDA_AI_CONCEPT_MAP.md           # IDA + AI concept-to-code mapping
│   ├── DATABASE_GUIDE.md               # Current SQLite schema and SQL guide
│   ├── DATA_PROVENANCE.md              # Sources, synthetic data and dates
│   ├── PROJECT_STRUCTURE.md            # This file
│   └── WEB_SCRAPER_STATUS.md           # Explicit scraper inventory/status
├── .github/workflows/                 # Android CI
├── gradle/                            # Wrapper and version catalog
├── README.md
├── build.gradle.kts
└── settings.gradle.kts
```

## Where to start

| Need | Open |
|---|---|
| Understand the product and build it | [`README.md`](../README.md) |
| Explain IDA/AI concepts in a review or viva | [`IDA_AI_CONCEPT_MAP.md`](IDA_AI_CONCEPT_MAP.md) |
| Inspect/query the SQLite database | [`DATABASE_GUIDE.md`](DATABASE_GUIDE.md) |
| Explain data sources, dataset year and synthetic-data caveats | [`DATA_PROVENANCE.md`](DATA_PROVENANCE.md) |
| Find the relevant source packages | `app/src/main/java/com/team/wellbeing/` |
| Review the ML experiment | `ai-engine/ml-plan-a/README.md` and `docs/model_card.md` |
| Understand scraper availability | [`WEB_SCRAPER_STATUS.md`](WEB_SCRAPER_STATUS.md) |

## Runtime boundaries

- Android app: Kotlin + Jetpack Compose, local SQLite, Android Usage Access APIs.
- Live AI: Kotlin rule-based expert system in `app/.../ai/`.
- Experimental ML: separate Python/scikit-learn pipeline in `ai-engine/ml-plan-a/`; not connected to the Android runtime.
- Research data preparation: local CSV processing in `research-data/`; not web scraping.
