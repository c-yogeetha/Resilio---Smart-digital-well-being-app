# Phase 4.2 — Kotlin Inference Implementation Report

## Scope

Implemented an isolated Kotlin/JVM reproduction of the selected Plan A
Experiment B + Ridge inference pipeline. The module is under
`ai-engine/ml-plan-a/kotlin-inference/`; it is not included in the Android
application build and does not import Android, Python, scikit-learn, or
runtime ML libraries.

The fitted Python artifact was loaded through the existing trusted-artifact
compatibility loader for inspection. Its SHA-256 remains
`15939f57fde37e64201399a5a3f7990ca6b8ac6a0e99dc2c2a813ea86d19f95a`.
The dataset fingerprint remains
`5a928238df1744937910bf35169d3118742223a56fdc4e72a95949264b74d59d`.
Neither file was modified. No dataset rows, training, or holdout evaluation
were used in this implementation task.

## API and validation

`PlanAStressLevelInput` gives the two inputs explicit names:
`screenTimeHours` and `sleepHours`. The `StressLevelInference` interface
exposes `predict(input): Double`, implemented by
`PlanAStressLevelRegressor`.

The regressor rejects non-finite inputs and values outside the inclusive
ranges `screen_time_hrs ∈ [1.0, 10.0]` and `sleep_hrs ∈ [4.0, 9.0]` with
`IllegalArgumentException` messages identifying the feature. Both values are
non-null `Double`s, so missing values cannot be constructed through the
Kotlin API; callers must provide both named fields. There is no map iteration
or implicit feature ordering.

## Reproduced model calculation

The Python pipeline orders features as
`screen_time_hrs`, then `sleep_hrs`; its numeric `ColumnTransformer` applies
`StandardScaler` to both. The fitted scaler values came from 12,000 training
rows:

| Feature | Mean | Scale |
|---|---:|---:|
| `screen_time_hrs` | 5.501120833333334 | 2.5954220887425303 |
| `sleep_hrs` | 6.497199999999999 | 1.454402538272446 |

The fitted Ridge model uses `alpha=1.0`, a fitted intercept, coefficients
`[2.417206765116795, -0.01571967314156104]`, and intercept
`6.9778175000000005`. Kotlin applies the same two standardization operations
and then evaluates:

```text
stress_level = 6.9778175000000005
             + 2.417206765116795
               * ((screen_time_hrs - 5.501120833333334) / 2.5954220887425303)
             - 0.01571967314156104
               * ((sleep_hrs - 6.497199999999999) / 1.454402538272446)
```

The calculation returns the raw continuous `Double`; it does not round or
clamp. This is important because valid boundary inputs can yield a prediction
above 10.

## Parity tests and result

The JUnit tests cover all six supplied Python reference values (tolerance
`1e-8`), fractional inputs, inclusive bounds, named-argument ordering,
out-of-range values for both inputs, `NaN`, positive and negative infinity,
and unclamped/unrounded predictions.

Command run from the repository root:

```bash
./gradlew -p ai-engine/ml-plan-a/kotlin-inference test --no-daemon
```

**Result: BUILD SUCCESSFUL; 7 tests, 0 failures, 0 errors, 0 skipped.**

## Build isolation and limitations

The host has Java 17 and the repository Gradle 9.6 wrapper; `kotlinc` is not
installed on `PATH`. The standalone Gradle project uses Kotlin JVM plugin
2.2.10 and JUnit 4.13.2. This enables repeatable tests without changing
`settings.gradle.kts`, the Android app build, or Android source/test paths.
At runtime, the regressor needs only the Kotlin standard library.

This is a numerical reproduction of an experimental model fit to synthetic
data with undocumented label generation. It is not a validated student
wellbeing predictor, clinical model, future-stress predictor, or approved
Android integration. Phase 4.3 and Android integration have not started.
