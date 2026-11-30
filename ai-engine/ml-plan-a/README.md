# Resilio ML Plan A: Experimental Stress Regression

This isolated workspace contains a reusable regression pipeline and the
completed Plan A experiment using the synthetic dataset in
`research-data/resilio-ml-handoff/extracted/Resilio_ML_Dataset_Handoff/processed/kaggle_model_train_full.csv`.
The selected pipeline was trained and evaluated only on this synthetic data;
it is not a validated wellbeing model. The dataset cannot establish
real-world or clinical validity.

## Experiments and target

Both experiments predict the separate numeric target `stress_level`.

| Experiment | Features |
|---|---|
| A | `age`, `gender`, `screen_time_hrs`, `sleep_hrs`, `activity_min_day` |
| B | `screen_time_hrs`, `sleep_hrs` |

Neither experiment uses `user_id`, `source`, nor same-day `stress_level` as an
input. Experiment B is only closer to current app inputs; it is not an
Android-ready or validated model.

## Environment and tests

From the repository root:

```bash
cd ai-engine/ml-plan-a
python3 -m venv .venv
.venv/bin/python -m pip install --upgrade pip
.venv/bin/python -m pip install -e ".[dev]"
.venv/bin/python -m pytest -q
```

Dependencies are scoped to this virtual environment; do not install them
globally. Tests use small in-memory fixtures for actual estimator fitting and
cross-validation. They do not train on the 15,000-row dataset or evaluate the
holdout.

## Authoritative preparation workflow

Use `resilio_ml.workflow.prepare_experiment(config_path, "A" or "B")` as the
normal entry point. It loads the YAML configuration and a byte-snapshotted CSV,
computes its SHA-256 fingerprint, checks the exact row count and declared
columns, validates all Experiment A features and target against the Plan A
quality rules, then creates the configured split. YAML feature declarations
are intentionally restricted to the approved schemas and types in
`schema.py`; the loader rejects incompatible changes. Review those constants
and this YAML together when changing experiment scope. The configuration is
fingerprinted and its mappings are immutable after loading.
The configured duplicate-row policy is checked against the complete source
schema before splitting. Rows that become identical only after excluded
columns such as `source` are removed are retained as distinct observations.

Plan A validation rules are dataset-specific: age 18–59, screen time 1–10
hours, sleep 4–9 hours, activity 0–119 minutes/day, gender in `Female`, `Male`,
`Other`, and target stress 1–10. These are not universal human or product
limits and must not be copied automatically to Plan B.

Missing feature values are rejected consistently in both dataset validation
and inference. Missing targets are reported separately. No feature or target
imputation is performed. Numeric scaling and categorical one-hot encoding are
inside each scikit-learn pipeline, so transformations are fitted only on the
training rows or a particular training fold.

## Training and holdout discipline (Phase 3 completed)

The configured split is shuffled 80/20 with seed 42. The supplied
`kaggle_model_dev_500.csv` is not an independent holdout; it overlaps the full
model CSV and is not used.

`cross_validate_training_data` accepts only a workflow-issued
`TrainingPartition`. Partitions cannot be constructed through their public
initializer or rewrapped from holdout rows through a public conversion API.
CV candidates, fold count and seed are bound to the configuration used to
prepare that partition; callers cannot override them at the CV call. It
compares the configured mean `DummyRegressor`, Linear Regression, and Ridge
Regression candidates using shuffled 5-fold CV on training data only.
Selection requires CV results associated with that exact training partition
and configuration, choosing the lowest mean CV MAE. `fit_selected_model` then
fits the frozen choice on the matching training partition.

The Phase 3 experiment ran training-only CV for both feature configurations,
froze Experiment B + Ridge by lowest mean CV MAE, fit the chosen pipeline on
its 12,000 training rows, and called the separate holdout evaluator once on
the reserved 3,000 rows. The [experiment report](reports/phase3_experiment_report.md)
contains fold scores, comparison, and final holdout metrics; the
[selection record](reports/phase3_selection_record.json) binds the choice to
the dataset, configuration, and split. Holdout metrics were not used for
tuning or reselection.

The software cannot prevent a user from manually reusing holdout results or
otherwise bypassing the intended process; do not use holdout metrics for
tuning or another selection decision.

## Artifact metadata and trust

The selected experimental artifact has validated metadata describing experiment name,
ordered feature schema and types/bounds/categories, target and bounds,
configuration and dataset SHA-256, preprocessing and model identities,
selection rule, split/CV settings and row counts, evaluation metrics (empty if
unavailable), dependency versions, and synthetic-data limitations. Loading
checks the expected experiment, configuration, schema, target, candidates and
model identity before deserializing, then checks the loaded pipeline structure.
The selected pipeline is saved at
`artifacts/plan_a_b_ridge.joblib`, with its metadata sidecar. The loader
returns an inference facade that routes predictions through the configured
feature validation. **Joblib files can execute code when loaded**; load
artifacts only from trusted sources. Metadata checks do not make an untrusted
joblib artifact safe.

Inference requires a `ProjectConfig` produced by `load_project_config` and an
experiment name. The API derives required feature order, types, Plan A bounds
and categories from that validated configuration; these constraints cannot be
omitted as optional arguments. Unexpected fields, provenance identifiers and
the target are rejected.

## Dataset and Android limitations

The handoff identifies these rows as synthetic. It does not document how
`stress_level` was generated, and the values include fractional scores and a
large pile-up at the maximum. Treat the target as an experimental numeric
label, not a clinical measure.

The current app can provide daily aggregate screen time and manually reported
sleep duration. It does not currently collect age, gender, or physical
activity. It also collects same-day self-reported stress, which remains the
target and must never be supplied as an input. Experiment A is a dataset
benchmark only. Experiment B is closer to available inputs, but predicting
same-day stress that the user already reported has limited product value.
Neither configuration should be integrated into Android based on these
synthetic results.

## Plan B reuse

The loader/fingerprint, generic validation mechanisms, feature schema,
preprocessing builder, partitioned training/CV interfaces, metrics,
persistence contract, and inference interfaces are reusable where the new
dataset matches their contracts. Plan A bounds, gender categories, expected
row count, exact source schema, target definition, synthetic limitations, and
feature availability are dataset-specific. Replace and review those settings
for Plan B; do not inherit them by default.

## Workspace map

`src/resilio_ml/` contains the pipeline modules, `tests/` contains small-fixture
tests, `docs/model_card.md` records intended use and limitations, and
`reports/` contains the Phase 3 results and frozen selection. The single
selected model artifact is under the ignored `artifacts/` directory.
