# Experimental Model Card — Plan A

## Status

The Plan A synthetic-data experiment has completed training-only
cross-validation, CV-based selection, fitting on the selected training
partition, and one separate final holdout evaluation. Experiment B + Ridge
was selected. The resulting artifact is experimental and is not approved for
Android or other real-world inference. Small in-memory synthetic fixtures are
also used in tests; they are not dataset training results.

The selected model achieved CV MAE 1.046909, RMSE 1.312847, and R² 0.771927.
Its one-time holdout metrics were MAE 1.041045, RMSE 1.304840, and R² 0.773761.
These scores describe only this synthetic dataset and split.

## Intended experiment

Estimate numeric `stress_level` as a regression target on the synthetic
dataset. Experiment A uses `age`, `gender`, `screen_time_hrs`, `sleep_hrs`,
and `activity_min_day`. Experiment B uses only `screen_time_hrs` and
`sleep_hrs`. Neither feature set includes `source`, `user_id`, or
`stress_level` as an input.

The comparisons were a mean predictor, Linear Regression, and Ridge
Regression. Metrics were MAE, RMSE, and R².

## Data and limitations

The supplied handoff identifies the dataset as synthetic. It does not document
the stress label-generation process. The observed target contains fractional
values and has a substantial pile-up at its maximum. Results describe only
this dataset and evaluation protocol; they cannot establish accuracy for real
students or wellbeing validity.

Plan A validation uses dataset-specific bounds: age 18–59, screen time 1–10
hours, sleep 4–9 hours, activity 0–119 minutes/day, gender `Female`, `Male`,
or `Other`, and target stress 1–10. These are not universal limits and are not
defaults for Plan B. Missing feature values are rejected in both training data
and inference; target missingness is validated independently. There is no
imputation.

Experiment A includes age, gender, and physical-activity fields that the
current Android application does not collect. Experiment B is closer to the
current available features but predicts same-day stress that the app already
asks the user to report. Neither configuration is approved for Android
inference.

This work is not a diagnosis, clinical assessment, causal analysis, or future
stress prediction. No claim about causal effects of screen use, sleep, or
activity is supported.

## Evaluation protocol and results

- The authoritative workflow validated all 15,000 configured rows and made a
  shuffled 80/20 split with seed 42 (12,000 training; 3,000 holdout).
- The supplied 500-row subset was not used because it overlaps the full model
  CSV.
- Candidate comparison used configured five-fold CV, seed 42, on training
  rows only. Preprocessing remained inside the fold-fitted pipelines.
- Experiment B + Ridge had the lowest mean CV MAE across the six
  experiment/model candidates. Its CV MAE improvement over the mean baseline
  was 56.35% on this dataset. Its very small lead over B + Linear was far
  below fold-to-fold variability and should not be viewed as a meaningful
  Ridge advantage.
- The selection was frozen before fitting and before any holdout access. The
  selected pipeline was fit on the 12,000 training rows, then evaluated once
  on the 3,000 holdout rows. Holdout metrics were not used for tuning or
  reselection.
- A separate baseline holdout score was not produced because the approved
  evaluator only accepts the frozen selected candidate; no baseline-only
  holdout evaluation path was added.
- Software cannot stop a person from manually reusing holdout metrics, so
  preserve the holdout boundary in any future analysis.

## Artifact contract and trust

The saved model metadata contains experiment name, ordered feature schema
with types/bounds/categories, target and bounds, configuration and dataset
fingerprints, preprocessing/model identities, split/CV details, selection
rule, metrics when available, dependency versions, and synthetic-data
limitations. Load checks compare the experiment and pipeline identity,
ordered schema, target, and configuration before deserializing, then inspect
the loaded pipeline. The loader's inference facade routes inputs through
configured validation. Joblib artifacts must only be loaded from trusted
sources; validating metadata does not make an untrusted artifact safe.

## Future use

Any Plan B requires a new review of data provenance, target meaning, input
availability, and consent/privacy requirements. Reuse generic pipeline
infrastructure only where the new feature and target contract matches. Do not
reuse Plan A bounds, categories, schema, or synthetic assumptions by default.
