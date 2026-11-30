from pathlib import Path

import numpy as np
import pandas as pd
import pytest

from resilio_ml.evaluation import regression_metrics
from resilio_ml.inference import predict, predict_one
from resilio_ml.schema import ExperimentSpec
from resilio_ml.config import load_project_config


CONFIG_PATH = Path(__file__).resolve().parents[1] / "configs" / "plan_a.yaml"


class RecordingPredictor:
    def __init__(self):
        self.received = None

    def predict(self, frame):
        self.received = frame.copy()
        return np.array([6.5] * len(frame))


def test_regression_metrics_are_computed_without_fitting() -> None:
    metrics = regression_metrics([1.0, 3.0, 5.0], [2.0, 3.0, 4.0])

    assert metrics["mae"] == pytest.approx(2.0 / 3.0)
    assert metrics["rmse"] == pytest.approx((2.0 / 3.0) ** 0.5)
    assert metrics["r2"] == pytest.approx(0.75)
    assert regression_metrics([2.0, 2.0], [2.0, 2.0])["r2"] == 1.0
    assert regression_metrics([2.0, 2.0], [1.0, 3.0])["r2"] == 0.0


@pytest.mark.parametrize(
    ("actual", "predicted"),
    [
        ([], []),
        ([1.0], [1.0, 2.0]),
        ([[1.0]], [[1.0]]),
        ([float("nan")], [1.0]),
        ([1.0], [float("inf")]),
    ],
)
def test_metrics_reject_invalid_shapes_lengths_and_non_finite_values(
    actual, predicted
) -> None:
    with pytest.raises(ValueError):
        regression_metrics(actual, predicted)


def test_inference_reorders_exact_configured_features_before_prediction() -> None:
    model = RecordingPredictor()
    inputs = pd.DataFrame(
        {
            "sleep_hrs": [7.0],
            "screen_time_hrs": [5.0],
        }
    )
    config = load_project_config(CONFIG_PATH)

    predictions = predict(model, inputs, config, "B")

    assert predictions.tolist() == [6.5]
    assert list(model.received.columns) == ["screen_time_hrs", "sleep_hrs"]


@pytest.mark.parametrize(
    ("values", "message"),
    [
        ({"screen_time_hrs": 11.0, "sleep_hrs": 7.0}, "outside"),
        ({"screen_time_hrs": float("inf"), "sleep_hrs": 7.0}, "non-finite"),
        ({"screen_time_hrs": "five", "sleep_hrs": 7.0}, "numeric"),
        ({"screen_time_hrs": 5.0}, "Missing inference features"),
    ],
)
def test_inference_rejects_invalid_feature_values(values, message) -> None:
    model = RecordingPredictor()
    config = load_project_config(CONFIG_PATH)
    with pytest.raises((ValueError, TypeError), match=message):
        predict_one(model, values, config, "B")


def test_inference_rejects_target_and_forbidden_feature_schemas() -> None:
    model = RecordingPredictor()
    with pytest.raises(ValueError, match="must not be present"):
        predict(
            model,
            pd.DataFrame(
                {
                    "screen_time_hrs": [5.0],
                    "sleep_hrs": [7.0],
                    "stress_level": [7.0],
                }
            ),
            load_project_config(CONFIG_PATH),
            "B",
        )
    with pytest.raises(ValueError, match="Forbidden"):
        ExperimentSpec(
            name="bad",
            description="leaky",
            feature_columns=("source",),
            numeric_features=("source",),
            categorical_features=(),
        )


def test_categorical_inference_checks_supported_categories_and_whitespace() -> None:
    config = load_project_config(CONFIG_PATH)
    model = RecordingPredictor()
    base = {
        "age": 20,
        "gender": "Female",
        "screen_time_hrs": 5.0,
        "sleep_hrs": 7.0,
        "activity_min_day": 30,
    }
    assert predict_one(model, base, config, "A") == 6.5
    for column, value in (("age", 60), ("activity_min_day", 120)):
        invalid = dict(base, **{column: value})
        with pytest.raises(ValueError, match="outside"):
            predict_one(model, invalid, config, "A")
    for gender, message in (("Unknown", "unsupported"), (" Female", "whitespace")):
        invalid = dict(base, gender=gender)
        with pytest.raises(ValueError, match=message):
            predict_one(model, invalid, config, "A")


def test_single_record_inference_rejects_target_and_forbidden_values() -> None:
    model = RecordingPredictor()
    with pytest.raises(ValueError, match="Target"):
        predict_one(
            model,
            {"screen_time_hrs": 5.0, "sleep_hrs": 7.0, "stress_level": 7.0},
            load_project_config(CONFIG_PATH),
            "B",
        )
    with pytest.raises(ValueError, match="Forbidden"):
        predict_one(
            model,
            {"screen_time_hrs": 5.0, "sleep_hrs": 7.0, "user_id": 1},
            load_project_config(CONFIG_PATH),
            "B",
        )


def test_dataframe_inference_rejects_unexpected_and_provenance_columns() -> None:
    config = load_project_config(CONFIG_PATH)
    model = RecordingPredictor()
    with pytest.raises(ValueError, match="Forbidden"):
        predict(
            model,
            pd.DataFrame(
                {
                    "screen_time_hrs": [5.0],
                    "sleep_hrs": [7.0],
                    "source": ["synthetic"],
                }
            ),
            config,
            "B",
        )
    with pytest.raises(ValueError, match="unexpected"):
        predict(
            model,
            pd.DataFrame(
                {
                    "screen_time_hrs": [5.0],
                    "sleep_hrs": [7.0],
                    "mystery": [1.0],
                }
            ),
            config,
            "B",
        )
