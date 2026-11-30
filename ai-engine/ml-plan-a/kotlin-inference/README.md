# Plan A Kotlin inference parity prototype

This isolated Kotlin/JVM module reproduces the selected Experiment B + Ridge
pipeline from the synthetic Plan A dataset. It uses only the ordered numeric
inputs `screen_time_hrs` and `sleep_hrs`; it is for engineering and inference
parity testing, not production stress prediction or clinical use. The Resilio
Android build references this module only from its unit-test configuration;
the model is not included in the app runtime or connected to user-facing
functionality.

## Input contract

- `screenTimeHours`: finite `Double`, inclusive range `[1.0, 10.0]`
- `sleepHours`: finite `Double`, inclusive range `[4.0, 9.0]`

Inputs are a typed `PlanAStressLevelInput`, so feature meanings do not depend
on map iteration order. Invalid values throw `IllegalArgumentException`.
Predictions are returned as continuous `Double` values without rounding or
clamping. Outputs can exceed the training target range 1–10.

## Public API

The public API is in `com.resilio.ml.plana`:

- `PlanAStressLevelInput(screenTimeHours, sleepHours)` names the two features
  explicitly.
- `StressLevelInference.predict(input)` defines the inference interface.
- `PlanAStressLevelRegressor` is the fitted implementation and exposes its
  immutable model and validation constants.

Example:

```kotlin
import com.resilio.ml.plana.PlanAStressLevelInput
import com.resilio.ml.plana.PlanAStressLevelRegressor

val prediction = PlanAStressLevelRegressor.predict(
    PlanAStressLevelInput(screenTimeHours = 5.0, sleepHours = 7.0),
)
```

## Calculation

The Python pipeline applies `StandardScaler` to the ordered features, then a
Ridge regressor (`alpha=1.0`, fitted intercept):

```text
z_screen = (screen_time_hrs - 5.501120833333334) / 2.5954220887425303
z_sleep  = (sleep_hrs - 6.497199999999999) / 1.454402538272446

stress_level = 6.9778175000000005
             + 2.417206765116795 * z_screen
             - 0.01571967314156104 * z_sleep
```

The implementation uses only Kotlin `Double` arithmetic and the Kotlin
standard library at inference time. The published runtime dependency is only
Kotlin standard library; JUnit is test-only. It has no Android SDK, Python,
scikit-learn, pandas, NumPy, joblib, or model-artifact runtime dependency.

## Build and test

This is a standalone Gradle project, configured by its own
`settings.gradle.kts`; it does not include or configure the Android app. Run
from the repository root with the repository's Gradle 9.6 wrapper:

```bash
./gradlew -p ai-engine/ml-plan-a/kotlin-inference clean build
```

The tests compare six Python reference predictions within absolute tolerance
`1e-8`, check inclusive boundaries and feature semantics, and reject
out-of-range and non-finite inputs. To build just the library JAR and sources:

```bash
./gradlew -p ai-engine/ml-plan-a/kotlin-inference jar sourcesJar
```

To create a Maven repository layout for local inspection or later consumption:

```bash
./gradlew -p ai-engine/ml-plan-a/kotlin-inference \
  publishKotlinInferencePublicationToBuildDirectoryRepository
```

The generated JAR, sources JAR, POM, and Gradle module metadata are written
under `ai-engine/ml-plan-a/kotlin-inference/build/repository/`. JAR entry order
and timestamps are configured for reproducible archives. The repository
folder is a build output and is not committed.

## Android build isolation

The Android root build includes this standalone project as a Gradle composite
build. The app declares it as `testImplementation`, so it is available to
integration tests but absent from the app's runtime dependency graph. No
application source calls the regressor, and no UI, user record, check-in,
usage statistic, recommendation, intervention, or notification is connected
to it.

Run the app's JVM unit and integration tests from the repository root with:

```bash
./gradlew :app:testDebugUnitTest
```

## Direct Python/Kotlin parity verification

From the repository root, after preparing the Plan A Python virtual
environment:

```bash
PYTHONDONTWRITEBYTECODE=1 ai-engine/ml-plan-a/.venv/bin/python \
  ai-engine/ml-plan-a/kotlin-inference/tools/verify_python_kotlin_parity.py
```

The verifier loads only the trusted selected artifact and config, constructs
manual deterministic inputs, runs Python inference, and passes those vectors
to the test-only Kotlin harness. It does not read dataset rows or access the
holdout. Full prediction differences and validation outcomes are written to
`reports/phase4_3_parity_results.json`.
