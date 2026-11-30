"""Verify the fitted Python artifact against the isolated Kotlin inference code."""

from __future__ import annotations

import csv
import json
import math
import os
import random
import subprocess
from pathlib import Path
import sys

import pandas as pd


TOLERANCE = 1e-8
SEED = 42043
RANDOM_CASE_COUNT = 256

PROJECT_DIR = Path(__file__).resolve().parents[1]
ML_WORKSPACE = PROJECT_DIR.parent
REPOSITORY_ROOT = PROJECT_DIR.parents[2]
CONFIG_PATH = ML_WORKSPACE / "configs" / "plan_a.yaml"
ARTIFACT_PATH = ML_WORKSPACE / "artifacts" / "plan_a_b_ridge.joblib"
BUILD_DIR = PROJECT_DIR / "build" / "phase43"
REPORT_DIR = PROJECT_DIR / "reports"
RESULTS_JSON = REPORT_DIR / "phase4_3_parity_results.json"
REPORT_MD = PROJECT_DIR / "docs" / "phase4_3_parity_verification.md"

sys.path.insert(0, str(ML_WORKSPACE / "src"))

from resilio_ml.config import load_project_config  # noqa: E402
from resilio_ml.persistence import load_pipeline  # noqa: E402


def _valid_cases() -> list[tuple[str, float, float]]:
    cases = [
        ("reference_typical", 5.0, 7.0),
        ("reference_fractional", 7.25, 6.5),
        ("reference_minimum_corner", 1.0, 4.0),
        ("reference_maximum_corner", 10.0, 9.0),
        ("reference_screen_min_sleep_max", 1.0, 9.0),
        ("reference_screen_max_sleep_min", 10.0, 4.0),
    ]
    screen_values = (1.0, 3.25, 5.5, 7.75, 10.0)
    sleep_values = (4.0, 5.25, 6.5, 7.75, 9.0)
    cases.extend(
        (f"grid_{screen_index}_{sleep_index}", screen, sleep)
        for screen_index, screen in enumerate(screen_values)
        for sleep_index, sleep in enumerate(sleep_values)
    )
    generator = random.Random(SEED)
    cases.extend(
        (
            f"seeded_{index:03d}",
            generator.uniform(1.0, 10.0),
            generator.uniform(4.0, 9.0),
        )
        for index in range(RANDOM_CASE_COUNT)
    )
    return cases


def _invalid_cases() -> list[tuple[str, str, float | str]]:
    cases: list[tuple[str, str, float | str]] = [
        ("screen_below_min", "screen_time_hrs", 0.999),
        ("screen_above_max", "screen_time_hrs", 10.001),
        ("sleep_below_min", "sleep_hrs", 3.999),
        ("sleep_above_max", "sleep_hrs", 9.001),
    ]
    for feature in ("screen_time_hrs", "sleep_hrs"):
        cases.extend(
            (
                (f"{feature}_nan", feature, "nan"),
                (f"{feature}_positive_infinity", feature, "positive_infinity"),
                (f"{feature}_negative_infinity", feature, "negative_infinity"),
            )
        )
    return cases


def _token(value: float | str) -> str:
    if isinstance(value, str):
        return value
    return repr(value)


def _write_tsv(path: Path, header: list[str], rows: list[list[str]]) -> None:
    with path.open("w", newline="", encoding="utf-8") as stream:
        writer = csv.writer(stream, delimiter="\t", lineterminator="\n")
        writer.writerow(header)
        writer.writerows(rows)


def _python_invalid_result(model, case_id: str, feature: str, value: float | str):
    if feature == "screen_time_hrs":
        values = {
            "sleep_hrs": [7.0],
            "screen_time_hrs": [_token(value)],
        }
    else:
        values = {
            "sleep_hrs": [_token(value)],
            "screen_time_hrs": [5.0],
        }
    if value == "nan":
        values[feature] = [float("nan")]
    elif value == "positive_infinity":
        values[feature] = [float("inf")]
    elif value == "negative_infinity":
        values[feature] = [float("-inf")]
    else:
        values[feature] = [value]
    try:
        model.predict(pd.DataFrame(values))
    except Exception as error:  # noqa: BLE001 - record validation error types/messages
        return {
            "case_id": case_id,
            "feature": feature,
            "value": _token(value),
            "rejected": True,
            "exception_type": type(error).__name__,
            "message": str(error),
        }
    return {
        "case_id": case_id,
        "feature": feature,
        "value": _token(value),
        "rejected": False,
        "exception_type": None,
        "message": None,
    }


def main() -> None:
    if not ARTIFACT_PATH.is_file():
        raise FileNotFoundError(f"Selected model artifact not found: {ARTIFACT_PATH}")

    config = load_project_config(CONFIG_PATH)
    model = load_pipeline(
        ARTIFACT_PATH,
        config=config,
        experiment_name="B",
        expected_model="ridge",
    )

    BUILD_DIR.mkdir(parents=True, exist_ok=True)
    REPORT_DIR.mkdir(parents=True, exist_ok=True)
    valid_input_path = BUILD_DIR / "python_reference_predictions.tsv"
    invalid_input_path = BUILD_DIR / "invalid_cases.tsv"

    valid_cases = _valid_cases()
    # Reverse DataFrame column construction order; the Python facade must reorder it.
    python_inputs = pd.DataFrame(
        {
            "sleep_hrs": [sleep for _, _, sleep in valid_cases],
            "screen_time_hrs": [screen for _, screen, _ in valid_cases],
        }
    )
    python_predictions = model.predict(python_inputs)
    _write_tsv(
        valid_input_path,
        ["case_id", "screen_time_hrs", "sleep_hrs", "python_prediction"],
        [
            [case_id, repr(screen), repr(sleep), repr(float(prediction))]
            for (case_id, screen, sleep), prediction in zip(valid_cases, python_predictions)
        ],
    )

    invalid_cases = _invalid_cases()
    python_invalid = [
        _python_invalid_result(model, case_id, feature, value)
        for case_id, feature, value in invalid_cases
    ]
    _write_tsv(
        invalid_input_path,
        ["case_id", "feature", "value"],
        [[case_id, feature, _token(value)] for case_id, feature, value in invalid_cases],
    )

    environment = os.environ.copy()
    environment["RESILIO_PARITY_CASES"] = str(valid_input_path.resolve())
    environment["RESILIO_PARITY_INVALID_CASES"] = str(invalid_input_path.resolve())
    command = [
        str(REPOSITORY_ROOT / "gradlew"),
        "-p",
        str(PROJECT_DIR),
        "test",
        "--tests",
        "com.resilio.ml.plana.PythonPipelineParityTest",
        "--no-daemon",
    ]
    subprocess.run(command, cwd=REPOSITORY_ROOT, env=environment, check=True)

    valid_output_path = valid_input_path.with_name("kotlin_predictions.tsv")
    invalid_output_path = invalid_input_path.with_name("kotlin_invalid_results.tsv")
    with valid_output_path.open(newline="", encoding="utf-8") as stream:
        kotlin_valid = list(csv.DictReader(stream, delimiter="\t"))
    with invalid_output_path.open(newline="", encoding="utf-8") as stream:
        kotlin_invalid = {
            row["case_id"]: row for row in csv.DictReader(stream, delimiter="\t")
        }
    if len(kotlin_valid) != len(valid_cases):
        raise AssertionError("Kotlin returned a different number of valid predictions.")
    if len(kotlin_invalid) != len(invalid_cases):
        raise AssertionError("Kotlin returned a different number of invalid results.")

    comparisons = []
    for expected, actual in zip(valid_cases, kotlin_valid):
        case_id, screen, sleep = expected
        if (
            actual["case_id"] != case_id
            or float(actual["screen_time_hrs"]) != screen
            or float(actual["sleep_hrs"]) != sleep
        ):
            raise AssertionError(f"Kotlin input does not match Python case {case_id}.")
        python_prediction = float(actual["python_prediction"])
        kotlin_prediction = float(actual["kotlin_prediction"])
        difference = abs(python_prediction - kotlin_prediction)
        comparisons.append(
            {
                "case_id": case_id,
                "screen_time_hrs": screen,
                "sleep_hrs": sleep,
                "python_prediction": python_prediction,
                "kotlin_prediction": kotlin_prediction,
                "absolute_difference": difference,
                "within_tolerance": difference <= TOLERANCE,
            }
        )
    differences = [row["absolute_difference"] for row in comparisons]

    invalid_comparisons = []
    for python_result in python_invalid:
        kotlin_result = kotlin_invalid[python_result["case_id"]]
        kotlin_rejected = kotlin_result["kotlin_rejected"].lower() == "true"
        invalid_comparisons.append(
            {
                **python_result,
                "kotlin_rejected": kotlin_rejected,
                "kotlin_exception_type": kotlin_result["exception_type"] or None,
                "kotlin_message": kotlin_result["message"] or None,
                "both_rejected": python_result["rejected"] and kotlin_rejected,
            }
        )

    missing_cases = []
    for feature in ("screen_time_hrs", "sleep_hrs"):
        values = (
            {"sleep_hrs": [7.0]}
            if feature == "screen_time_hrs"
            else {"screen_time_hrs": [5.0]}
        )
        try:
            model.predict(pd.DataFrame(values))
        except Exception as error:  # noqa: BLE001 - record validation behavior
            missing_cases.append(
                {
                    "missing_feature": feature,
                    "python_rejected": True,
                    "python_exception_type": type(error).__name__,
                    "kotlin_behavior": (
                        "No runtime incomplete-input value: both fields are required "
                        "non-null Double constructor parameters."
                    ),
                }
            )
        else:
            missing_cases.append(
                {
                    "missing_feature": feature,
                    "python_rejected": False,
                    "python_exception_type": None,
                    "kotlin_behavior": (
                        "No runtime incomplete-input value: both fields are required "
                        "non-null Double constructor parameters."
                    ),
                }
            )

    result = {
        "method": {
            "python_interface": "LoadedPipeline.predict (trusted artifact + validated config)",
            "kotlin_interface": "PlanAStressLevelRegressor.predict via JUnit harness",
            "input_construction": (
                "Manual cases, 5x5 deterministic grid, and seeded uniform random pairs; "
                "Python DataFrame columns were reversed and Kotlin named-argument order alternated."
            ),
            "random_seed": SEED,
            "seeded_random_case_count": RANDOM_CASE_COUNT,
            "tolerance_absolute": TOLERANCE,
            "dataset_training_holdout_used": False,
        },
        "valid_input_count": len(comparisons),
        "maximum_absolute_difference": max(differences, default=0.0),
        "mean_absolute_difference": math.fsum(differences) / len(differences),
        "all_valid_inputs_within_tolerance": all(
            row["within_tolerance"] for row in comparisons
        ),
        "valid_comparisons": comparisons,
        "invalid_input_count": len(invalid_comparisons),
        "all_invalid_numeric_inputs_rejected_by_both": all(
            row["both_rejected"] for row in invalid_comparisons
        ),
        "invalid_comparisons": invalid_comparisons,
        "missing_input_behavior": missing_cases,
        "notes": [
            "Kotlin cannot represent a missing feature in its typed non-null input API; missing fields are rejected by construction/compile-time contract rather than a runtime model exception.",
            "Python and Kotlin use different exception types/messages; invalid numeric values are rejected by both.",
        ],
    }
    if not result["all_valid_inputs_within_tolerance"]:
        raise AssertionError("At least one valid prediction exceeded the parity tolerance.")
    if not result["all_invalid_numeric_inputs_rejected_by_both"]:
        raise AssertionError("Python and Kotlin validation outcomes differ for invalid numeric inputs.")
    if not all(row["python_rejected"] for row in missing_cases):
        raise AssertionError("Python accepted an input with a missing required feature.")

    RESULTS_JSON.write_text(
        json.dumps(result, indent=2, sort_keys=True, allow_nan=False) + "\n",
        encoding="utf-8",
    )
    report = f"""# Phase 4.3 — Independent Python/Kotlin Parity Verification

## Result

**PASS:** {len(comparisons)} manually constructed valid input pairs matched
within absolute tolerance `{TOLERANCE:.0e}`. Maximum absolute difference:
`{result['maximum_absolute_difference']:.17g}`. Mean absolute difference:
`{result['mean_absolute_difference']:.17g}`.

## Method

The Python side loaded the trusted `plan_a_b_ridge.joblib` through
`load_pipeline` with the selected Experiment B configuration, then called the
actual `LoadedPipeline.predict` interface. It did not load, inspect, or
evaluate dataset rows. The Kotlin side ran the actual
`PlanAStressLevelRegressor.predict` implementation in the isolated JUnit
project. The verifier exchanged machine-readable TSV files under the ignored
module `build/` directory, then wrote the aggregate report and full per-input
predictions to `reports/phase4_3_parity_results.json`.

Inputs comprised the six published reference cases, a 5 × 5 deterministic
range grid, and {RANDOM_CASE_COUNT} uniform pairs generated by Python
`random.Random({SEED})`, for **{len(comparisons)} valid cases** total. The
Python DataFrame was constructed with reversed feature-column order; the
Kotlin harness alternated named-argument construction order. No dataset,
training, holdout, participant, or real-user rows were used.

## Prediction results

Every case passed (`{sum(row['within_tolerance'] for row in comparisons)}/{len(comparisons)}`).
The JSON result contains both predictions and the absolute difference for
each input. Difference statistics use the full-precision values emitted by
each runtime.

## Validation parity

All **{len(invalid_comparisons)} invalid numeric cases** (below/above-range
values, NaN, and positive/negative infinity for both features) were rejected
by both implementations. Python reports validation/type exceptions from its
configured inference facade; Kotlin reports `IllegalArgumentException`.
Exception names and wording differ, but both reject the values.

Python also rejects omitted DataFrame features. Kotlin uses required,
non-null `Double` constructor fields, so an incomplete input has no runtime
representation through this API and is rejected by the type/constructor
contract. It does not expose a nullable or map-based inference method.

## Conclusion and limits

The implementations are numerically equivalent within the specified
tolerance for all tested valid inputs, including the boundaries and the
seeded range sample. No discrepancy was observed. This verifies equation
parity only; it does not validate the synthetic model for real-world stress
prediction or authorize Android integration.
"""
    REPORT_MD.write_text(report, encoding="utf-8")
    print(
        json.dumps(
            {
                "valid_input_count": result["valid_input_count"],
                "maximum_absolute_difference": result["maximum_absolute_difference"],
                "mean_absolute_difference": result["mean_absolute_difference"],
                "all_valid_inputs_within_tolerance": result[
                    "all_valid_inputs_within_tolerance"
                ],
                "invalid_input_count": result["invalid_input_count"],
                "all_invalid_numeric_inputs_rejected_by_both": result[
                    "all_invalid_numeric_inputs_rejected_by_both"
                ],
                "report": str(REPORT_MD),
                "machine_results": str(RESULTS_JSON),
            },
            indent=2,
            allow_nan=False,
        )
    )


if __name__ == "__main__":
    main()
