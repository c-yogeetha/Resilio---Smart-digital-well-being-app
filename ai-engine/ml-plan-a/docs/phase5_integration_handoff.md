# Plan A Phase 5 — Integration, Testing and Handoff

## Status

**Phase 5 complete.** The selected regression implementation is included in
the Android build only on the unit-test classpath. It is absent from the app
runtime and is not called by application functionality.

## Pre-integration audit

### Repository and existing Android AI

- The active branch is `feature/ai-engine-implementation`.
- Plan A, the original handoff, the app AI source/test directories, and the
  extracted research-data handoff were already untracked when this phase began.
  These existing files are preserved; no files are being replaced.
- The original Member 2 handoff supplies `Contracts.kt`, `Knowledge.kt`,
  `ForwardChainer.kt`, `Recommender.kt`, `AdvisorEngine.kt`, and
  `AdvisorEngineTest.kt`. Its integration contract is
  `advise(AdviceInput): AdviceOutput`, with package
  `com.team.wellbeing.ai` and JUnit 4 tests.
- All five engine files already under `app/src/main/java/com/team/wellbeing/ai/`
  are byte-for-byte identical to their original handoff files. The app test
  file is also identical to the supplied test. JUnit 4.13.2 is already
  declared for app unit tests; the advisor test file has 15 test cases.
- The rule-based engine derives facts from validated inputs, repeatedly applies
  IF-all-THEN rules until no new facts are produced, then selects the highest
  priority feasible recommendation subject to user constraints. The engine is
  pure Kotlin. It remains distinct from the regression model.
- The app currently obtains displayed insights through
  `WellbeingAnalyzer` and `DashboardScreen`; no application callsite invokes
  the copied `advise` contract. The analyzer computes descriptive summaries
  from local app records. This phase will not change that flow or connect the
  regression model to it.

### Experimental regression component

- `ai-engine/ml-plan-a/kotlin-inference/` is a standalone Kotlin/JVM Gradle
  project (Kotlin 2.2.10, JVM toolchain 17, JUnit 4.13.2). Its API is
  `PlanAStressLevelInput`, `StressLevelInference`, and
  `PlanAStressLevelRegressor` in `com.resilio.ml.plana`.
- The inference API accepts only named `screenTimeHours` and `sleepHours`
  values, validates finite values in inclusive ranges `[1, 10]` and `[4, 9]`,
  and returns a continuous, unclamped prediction. The selected model is
  Experiment B + Ridge, with target `stress_level`.
- Runtime inference uses Kotlin standard-library arithmetic only. Its package
  metadata declares Kotlin standard library; it has no Android, Python,
  scikit-learn, pandas, NumPy, joblib, network, or original-artifact runtime
  dependency.
- The package now publishes a reproducible JAR, sources JAR, POM, and Gradle
  module metadata under its ignored `build/repository/` directory. Its
  standalone settings do not include the Android app.

### Dataset and model audit evidence

- The handoff identifies the Kaggle-derived dataset as 15,000 synthetic
  observations. The supplied quality report records 15,000 source rows,
  13 source columns, no missing cells, no exact duplicate records when
  ignoring `user_id`, and no duplicate IDs. It reports no rows removed.
- The model-ready table has seven columns:
  `age`, `gender`, `screen_time_hrs`, `sleep_hrs`, `activity_min_day`,
  `stress_level`, and `source`. The target-label generation process is
  undocumented; the target and metrics are not evidence of real-student,
  causal, clinical, or future-stress prediction validity.
- Experiment A used `age`, `gender`, `screen_time_hrs`, `sleep_hrs`, and
  `activity_min_day`. Experiment B used only `screen_time_hrs` and `sleep_hrs`.
  The compared candidates were a mean baseline, Linear Regression, and Ridge
  (`alpha=1.0`).
- The configured 80/20 split used seed 42 (12,000 training rows and 3,000
  reserved holdout rows); model selection used five-fold shuffled CV, seed 42,
  on training partitions only. The frozen selection is Experiment B + Ridge,
  selected by the lowest mean CV MAE across the six experiment/candidate
  combinations.
- Selected CV metrics: MAE `1.0469089641`, RMSE `1.3128467034`,
  R² `0.7719266407`. The mean baseline CV MAE was `2.3985600134`; the
  selected model's CV MAE improvement was 56.35% on this synthetic table.
  Ridge's lead over Experiment B + Linear Regression was only `0.00001189`
  MAE, much smaller than fold variability, and is not a meaningful demonstrated
  advantage.
- The frozen selected pipeline was fitted on training data before the
  distinct final holdout evaluation. The recorded one-time holdout metrics
  are MAE `1.0410452856`, RMSE `1.3048398949`, and R² `0.7737609900`.
  They are reported for transparency, not used to change the selection. This
  phase does not rerun or otherwise evaluate the holdout.
- The Phase 4.1/4.2 record identifies the fitted preprocessing and parameters:
  StandardScaler means `[5.501120833333334, 6.497199999999999]`, scales
  `[2.5954220887425303, 1.454402538272446]`; Ridge coefficients
  `[2.417206765116795, -0.01571967314156104]`; intercept
  `6.9778175000000005`. Outputs are neither rounded nor clamped.
- Phase 4.3 directly compared the Python fitted pipeline and Kotlin
  implementation on 287 manually constructed inputs. All passed tolerance
  `1e-8`; maximum absolute difference was `1.7763568394002505e-15` and mean
  absolute difference was `2.8471224603627706e-16`. Ten invalid numeric inputs
  were rejected by both implementations.

### Existing app build and isolation decision

- The app already has JUnit 4 and its five rule-engine sources/tests. A
  pre-integration `:app:testDebugUnitTest` run succeeded. Its test task was
  `UP-TO-DATE`; the complete app test task will be rerun after integration.
- The app's current manifest declares `PACKAGE_USAGE_STATS`; it does not
  declare `INTERNET`. The regression implementation has no network code or
  Android APIs.
- To keep the model out of shipped functionality, the minimal safe approach is
  to include the standalone Gradle project in the Android build as a composite
  build and add it as `testImplementation` only. Android JVM integration tests
  use fixed, synthetic inputs. No application source, UI, database, analyzer,
  permissions, user records, check-ins, or usage statistics are connected to
  the model.
- An initial included-subproject attempt hit a Kotlin Gradle-plugin classpath
  conflict between the app and standalone module. Switching to a composite
  build resolved the conflict while preserving the module's own plugin
  configuration, settings, API, and standalone build.

## Integration architecture

The root `settings.gradle.kts` includes
`ai-engine/ml-plan-a/kotlin-inference/` using Gradle composite-build
substitution. `app/build.gradle.kts` declares the published coordinates as
`testImplementation`; Gradle resolves them to the included project for local
builds. This keeps the inference classes available to `app` unit tests without
adding the dependency to either debug or release app runtime classpaths.

`PlanAExperimentalInferenceIntegrationTest` tests the library directly with
hand-constructed inputs. The model's prediction is not adapted into the
`com.team.wellbeing.ai` advisor contract and is not passed to
`WellbeingAnalyzer`, the database, a screen, or another application service.
The copied rule engine and current local app analyzer remain unchanged and
separate.

## Files changed

- Modified `settings.gradle.kts` to include the standalone Kotlin module as a
  composite build.
- Modified `app/build.gradle.kts` to declare the model as a test-only
  dependency.
- Added
  `app/src/test/java/com/team/wellbeing/experimental/PlanAExperimentalInferenceIntegrationTest.kt`
  with prediction, boundary, and invalid-input integration tests.
- Added this evaluator handoff at
  `ai-engine/ml-plan-a/docs/phase5_integration_handoff.md`.
- Updated
  `ai-engine/ml-plan-a/kotlin-inference/README.md` to describe the
  test-only Android integration.
- No production Android/Kotlin source, Android manifest, original advisor
  source/test, dataset, trained artifact, Phase 3 report, or selection record
  was modified.

## Build and test results

Successful Android build and test command:

```bash
./gradlew :app:assembleDebug :app:testDebugUnitTest --no-daemon
```

Result: **BUILD SUCCESSFUL**. JUnit XML reports 29 Android app tests passed,
including all 15 `AdvisorEngineTest` cases and the 3 new integration tests;
there were no failures or errors.

The standalone module was also tested independently with a forced fresh run:

```bash
./gradlew -p ai-engine/ml-plan-a/kotlin-inference test --rerun-tasks --no-daemon
```

Result: **BUILD SUCCESSFUL**. Seven inference tests passed. Two optional
Python/Kotlin harness tests were skipped because their environment-provided
parity vectors were not set. The prior Phase 4.3 independent verification
remains preserved: 287/287 manually constructed inputs passed, with maximum
absolute difference `1.7763568394002505e-15` and mean difference
`2.8471224603627706e-16`.

The new Android integration tests cover a typical prediction, inclusive
minimum/maximum boundaries, below/above-range values, NaN, and positive and
negative infinity for each feature. All use fixed synthetic inputs; no dataset
or user data is used.

## Isolation and scope verification

- Dependency reports confirm the library is absent from
  `debugRuntimeClasspath` and present in `debugUnitTestRuntimeClasspath` as
  the included `:kotlin-inference` project.
- Search found no model references in application main or instrumentation
  sources; its only app references are the Gradle test dependency and the new
  JVM integration test.
- `app/src/main/AndroidManifest.xml` was unchanged and still declares only
  `PACKAGE_USAGE_STATS`; there is no `INTERNET` permission. The library adds no
  Android APIs, network calls, or runtime dependencies beyond Kotlin standard
  library.
- The original five advisor sources and advisor test remain byte-for-byte
  equal to the Member 2 handoff copies. All 15 advisor tests passed.
- No training, retraining, dataset inspection beyond handoff documentation,
  holdout evaluation, or parity-verifier rerun occurred in Phase 5.
- The selected model artifact SHA-256 is still
  `15939f57fde37e64201399a5a3f7990ca6b8ac6a0e99dc2c2a813ea86d19f95a`, as
  recorded before Phase 5. The Phase 3 report and frozen selection record were
  read-only throughout this work.

## Limitations and handoff

This synthetic-data model is an engineering reproduction and parity artifact,
not a validated student wellbeing feature. The app integration is test-only
and does not authorize or implement deployment. The original rule-based
advisor and current local `WellbeingAnalyzer` remain separate systems.

What the regression experiment demonstrates is that a selected fitted
scikit-learn equation can be represented in pure Kotlin and numerically
reproduced for synthetic inputs under the specified validation contract. It
does not demonstrate predictive performance on real students, causal effects,
clinical utility, future-stress prediction, or suitability for app decisions.
It predicts same-day self-reported stress from same-day screen time and sleep,
and stress is already an app check-in field.

The model therefore remains isolated from real users. Further responsible
research would first require documented data provenance and label meaning,
appropriate consent/privacy governance, a justified target and input contract,
and independent validation on suitable data. No new dataset, Plan B, or
additional experiment was started.

**Final status: Plan A Phase 5 integration, tests, and handoff are complete.
No Plan B work was started.**
