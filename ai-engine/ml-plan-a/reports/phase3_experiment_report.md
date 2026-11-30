# Phase 3 — Plan A Training and Model Selection

## Scope and data identity

This was an exploratory regression experiment on the synthetic Kaggle-derived model table, not a real-world validation study. The configured CSV contained **15,000 rows × 7 columns** (`age`, `gender`, `screen_time_hrs`, `sleep_hrs`, `activity_min_day`, `stress_level`, `source`). The source manifest SHA-256 and workflow fingerprint both matched:

- Dataset SHA-256: `5a928238df1744937910bf35169d3118742223a56fdc4e72a95949264b74d59d`
- Configuration SHA-256: `c6b7add98646e6147ef9e591c318212360ea256ef6362aec138e8f4d71d3c862`
- Target: `stress_level` (regression; configured range 1–10)
- `user_id`, `source`, and same-day `stress_level` were not predictors.

## Experiments and split

- **A:** `age`, `gender`, `screen_time_hrs`, `sleep_hrs`, `activity_min_day`
- **B:** `screen_time_hrs`, `sleep_hrs`
- Shuffled train/holdout split: **80/20**, seed **42**; 12,000 training rows and 3,000 reserved holdout rows for each experiment.
- Experiment A split identity: `c294b62250f13525d4b597225c1a56bf82576d3c46caaa6a3133fb093e53a1ea`
- Experiment B split identity: `01d27ef9253c23894d7f4fc32a0f7e92c84c21500f4aab25133458a287d15a76`

Both experiments used the configured **5-fold shuffled KFold**, CV seed **42**, and the same configured candidates: mean `DummyRegressor`, Linear Regression, and Ridge (`alpha=1.0`). Cross-validation used only each workflow-issued training partition. Scaling/encoding remained inside the scikit-learn pipeline, so it was fit within each training fold. Fold standard deviations below are population standard deviations (`ddof=0`).

An initial training-only CV pass was used to inspect the candidate results, followed by a fresh configured training-only CV run that produced the frozen selection record. The report records the latter run. No holdout features or labels were used in either CV pass; the final holdout evaluator was called exactly once.

## Training-only cross-validation results

Each fold-score sequence is reported in fold order from this configured CV run. Means and standard deviations aggregate those five scores.

| Experiment | Model | MAE folds | MAE mean ± SD | RMSE folds | RMSE mean ± SD | R² folds | R² mean ± SD |
|---|---|---|---:|---|---:|---|---:|
| A | ridge | 1.039224, 1.042261, 1.038331, 1.062605, 1.052266 | 1.046937 ± 0.009266 | 1.306579, 1.312776, 1.305210, 1.321981, 1.318771 | 1.313063 ± 0.006571 | 0.776712, 0.772857, 0.763339, 0.775053, 0.771310 | 0.771854 ± 0.004640 |
| A | linear | 1.039234, 1.042276, 1.038352, 1.062606, 1.052280 | 1.046950 ± 0.009261 | 1.306576, 1.312778, 1.305219, 1.321975, 1.318770 | 1.313063 ± 0.006568 | 0.776713, 0.772856, 0.763336, 0.775055, 0.771310 | 0.771854 ± 0.004642 |
| A | mean | 2.417003, 2.400230, 2.346400, 2.428903, 2.400263 | 2.398560 ± 0.028239 | 2.765447, 2.755230, 2.685065, 2.788000, 2.762020 | 2.751152 ± 0.034826 | -0.000286, -0.000539, -0.001556, -0.000495, -0.003142 | -0.001204 ± 0.001065 |
| B | ridge | 1.038724, 1.042192, 1.038532, 1.062452, 1.052645 | 1.046909 ± 0.009316 | 1.306269, 1.312542, 1.305698, 1.321359, 1.318366 | 1.312847 ± 0.006283 | 0.776818, 0.772938, 0.763162, 0.775265, 0.771450 | 0.771927 ± 0.004757 |
| B | linear | 1.038733, 1.042207, 1.038552, 1.062453, 1.052659 | 1.046921 ± 0.009311 | 1.306265, 1.312544, 1.305707, 1.321352, 1.318364 | 1.312847 ± 0.006280 | 0.776819, 0.772937, 0.763159, 0.775267, 0.771451 | 0.771927 ± 0.004759 |
| B | mean | 2.417003, 2.400230, 2.346400, 2.428903, 2.400263 | 2.398560 ± 0.028239 | 2.765447, 2.755230, 2.685065, 2.788000, 2.762020 | 2.751152 ± 0.034826 | -0.000286, -0.000539, -0.001556, -0.000495, -0.003142 | -0.001204 ± 0.001065 |

## Frozen selection

**Selected: Experiment B + Ridge Regression.** It had the lowest mean training-CV MAE across the six experiment/model combinations (**1.046909**). Within B, Ridge's lead over Linear Regression was only **0.00001189 MAE**, far smaller than either model's fold SD (about 0.0093); this should not be interpreted as a meaningful Ridge advantage. The approved rule selects the exact lowest mean MAE. Compared with the B mean baseline, the selected candidate reduced cross-validated MAE by **1.351651 (56.35%)**. That is a descriptive improvement on this synthetic dataset only.

Experiment B was selected over A because its mean CV MAE was slightly lower and it uses the narrower approved feature set. The A/B difference is also tiny and does not demonstrate that excluded features are unimportant generally. The machine-verifiable frozen record, including all fold scores and provenance, is [`phase3_selection_record.json`](phase3_selection_record.json); its canonical SHA-256 identity is `a052c6e84802413d3c90272b8c967ed5b89d29a79d08fd60d90e249567e77f8f`. The record was written before fitting and before any holdout features or labels were accessed.

## Fitting and final holdout evaluation

After freezing the selection, the selected preprocessing/model pipeline was fit once on the selected experiment's **12,000 training rows only**. The distinct holdout evaluator was then called once for the frozen selection:

- Holdout rows: 3,000 (same configured split, seed 42)
- MAE: **1.041045**
- RMSE: **1.304840**
- R²: **0.773761**

A separate holdout baseline metric was not produced: the approved holdout API accepts only a fitted, CV-frozen selection and does not expose a baseline-only evaluation path. We did not bypass that boundary. Holdout metrics were not used to tune, reselect, or modify the model, and holdout evaluation was not repeated.

## Saved artifact

The single selected pipeline was saved to [`../artifacts/plan_a_b_ridge.joblib`](../artifacts/plan_a_b_ridge.joblib), with metadata at [`../artifacts/plan_a_b_ridge.joblib.metadata.json`](../artifacts/plan_a_b_ridge.joblib.metadata.json). The trusted local artifact passed the configured compatibility loader. Load joblib artifacts only from trusted sources; metadata validation does not make an untrusted artifact safe.

## Limitations and Phase 4 recommendation

The rows are synthetic, label generation is undocumented, and the target cannot support real-student accuracy, causal, clinical, or future-stress claims. Experiment A includes fields unavailable in the app. Experiment B is closer to available screen/sleep inputs, but predicts same-day self-reported stress that the app already collects. Even the strong CV/baseline and holdout metrics describe only this synthetic split. **These results do not justify Android integration or deployment.** A next phase is justified only as a separate validation/data-provenance effort with appropriate real-world data governance and an independently defined target; no app or Kotlin work was performed here.
