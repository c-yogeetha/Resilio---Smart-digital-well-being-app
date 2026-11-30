import pandas as pd
import pytest

from resilio_ml.data.validation import DatasetValidationError, validate_frame


FEATURES = ("screen_time_hrs", "sleep_hrs")


def valid_frame() -> pd.DataFrame:
    return pd.DataFrame(
        {
            "screen_time_hrs": [4.0, 6.0],
            "sleep_hrs": [7.0, 5.5],
            "stress_level": [4.0, 8.0],
            "source": ["synthetic", "synthetic"],
        }
    )


def validate(frame, **kwargs):
    return validate_frame(
        frame,
        FEATURES,
        "stress_level",
        numeric_features=FEATURES,
        target_bounds=(1.0, 10.0),
        **kwargs,
    )


def test_validates_separate_numeric_features_and_target() -> None:
    validate(valid_frame())


@pytest.mark.parametrize(
    ("features", "target", "message"),
    [
        (("screen_time_hrs", "stress_level"), "stress_level", "target"),
        (("screen_time_hrs", "source"), "stress_level", "Forbidden"),
        (("screen_time_hrs", "user_id"), "stress_level", "Forbidden"),
        (("missing_feature", "sleep_hrs"), "stress_level", "Missing required"),
    ],
)
def test_rejects_leakage_and_schema_errors(
    features: tuple[str, ...], target: str, message: str
) -> None:
    with pytest.raises(DatasetValidationError, match=message):
        validate_frame(
            valid_frame(),
            features,
            target,
            numeric_features=tuple(c for c in features if c != "source"),
            categorical_features=("source",) if "source" in features else (),
        )


def test_rejects_missing_feature_and_target_values_separately() -> None:
    missing_feature = valid_frame()
    missing_feature.loc[0, "sleep_hrs"] = float("nan")
    with pytest.raises(DatasetValidationError, match="Missing feature values"):
        validate(missing_feature)

    missing_target = valid_frame()
    missing_target.loc[0, "stress_level"] = float("nan")
    with pytest.raises(DatasetValidationError, match="Target.*missing values"):
        validate(missing_target)

    non_finite_target = valid_frame()
    non_finite_target.loc[0, "stress_level"] = float("inf")
    with pytest.raises(DatasetValidationError, match="Target.*non-finite"):
        validate(non_finite_target)


@pytest.mark.parametrize("invalid", [float("inf"), float("-inf")])
def test_rejects_non_finite_feature_values(invalid: float) -> None:
    frame = valid_frame()
    frame.loc[0, "screen_time_hrs"] = invalid
    with pytest.raises(DatasetValidationError, match="non-finite"):
        validate(frame)


def test_rejects_feature_and_target_out_of_range() -> None:
    frame = valid_frame()
    frame.loc[0, "stress_level"] = 10.5
    with pytest.raises(DatasetValidationError, match="Target.*outside"):
        validate(frame)

    frame = valid_frame()
    frame.loc[0, "screen_time_hrs"] = 11.0
    with pytest.raises(DatasetValidationError, match="Feature.*outside"):
        validate(frame, feature_bounds={"screen_time_hrs": (1.0, 10.0)})


def test_rejects_wrong_types_and_inconsistent_schema() -> None:
    frame = valid_frame()
    frame["screen_time_hrs"] = ["four", "six"]
    with pytest.raises(DatasetValidationError, match="must be numeric"):
        validate(frame)

    frame = valid_frame()
    with pytest.raises(DatasetValidationError, match="schema mismatch"):
        validate(frame, expected_columns=("screen_time_hrs", "sleep_hrs", "stress_level"))


def test_rejects_unsupported_categories_and_duplicate_rows() -> None:
    frame = pd.DataFrame(
        {
            "age": [20, 21],
            "gender": ["Female", "Unknown"],
            "screen_time_hrs": [4.0, 6.0],
            "sleep_hrs": [7.0, 5.5],
            "activity_min_day": [60, 30],
            "stress_level": [4.0, 8.0],
        }
    )
    with pytest.raises(DatasetValidationError, match="unsupported categories"):
        validate_frame(
            frame,
            ("age", "gender", "screen_time_hrs", "sleep_hrs", "activity_min_day"),
            "stress_level",
            numeric_features=("age", "screen_time_hrs", "sleep_hrs", "activity_min_day"),
            categorical_features=("gender",),
            categorical_values={"gender": ("Female", "Male", "Other")},
        )
    duplicated = valid_frame().iloc[[0, 0]].reset_index(drop=True)
    with pytest.raises(DatasetValidationError, match="duplicate rows"):
        validate(duplicated, reject_duplicate_rows=True)
