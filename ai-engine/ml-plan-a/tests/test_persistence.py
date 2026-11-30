import json
from copy import deepcopy
from pathlib import Path
from unittest.mock import Mock

import joblib
import pandas as pd
import pytest

from resilio_ml.config import load_project_config
from resilio_ml.persistence import (
    LoadedPipeline,
    SELECTION_RULE,
    assert_artifact_compatible,
    feature_schema_from_config,
    load_pipeline,
    validate_artifact_metadata,
)
from resilio_ml.preprocessing import PREPROCESSING_IDENTITY
from resilio_ml.models.baseline import build_candidate_models


CONFIG_PATH = Path(__file__).resolve().parents[1] / "configs" / "plan_a.yaml"


def valid_metadata():
    config = load_project_config(CONFIG_PATH)
    return {
        "experiment_name": "A",
        "configuration_fingerprint": config.fingerprint,
        "feature_schema": feature_schema_from_config(config, "A"),
        "target": "stress_level",
        "target_bounds": list(config.dataset.target_bounds),
        "preprocessing_model": {
            "preprocessing": PREPROCESSING_IDENTITY,
            "model": "linear",
        },
        "dataset_fingerprint": "c" * 64,
        "split_details": {
            "test_size": config.evaluation.test_size,
            "random_seed": config.evaluation.random_seed,
            "train_rows": 12000,
            "test_rows": 3000,
            "cv_folds": config.evaluation.cross_validation_folds,
            "cv_seed": config.evaluation.cross_validation_seed,
            "candidate_models": list(config.evaluation.candidate_models),
        },
        "selection_rule": SELECTION_RULE,
        "evaluation_metrics": {},
        "dependency_versions": {"python": "3.x", "scikit-learn": "1.x"},
        "is_synthetic": True,
        "synthetic_data_limitations": ["Synthetic labels are not clinically validated."],
    }


def test_required_metadata_matches_configured_experiment_contract() -> None:
    config = load_project_config(CONFIG_PATH)
    metadata = valid_metadata()

    checked = validate_artifact_metadata(metadata)
    assert checked == metadata
    assert checked["evaluation_metrics"] == {}
    assert_artifact_compatible(metadata, config, "A", "linear")


@pytest.mark.parametrize(
    "mutator",
    [
        lambda value: value.pop("dataset_fingerprint"),
        lambda value: value.update(dataset_fingerprint="bad"),
        lambda value: value.update(configuration_fingerprint="bad"),
        lambda value: value.update(feature_schema=[]),
        lambda value: value["feature_schema"].reverse(),
        lambda value: value["feature_schema"][0].update(bounds=[float("nan"), 3]),
        lambda value: value.update(target="age"),
        lambda value: value.update(experiment_name="B"),
        lambda value: value.update(preprocessing_model={"preprocessing": "other", "model": "linear"}),
        lambda value: value.update(preprocessing_model={"preprocessing": PREPROCESSING_IDENTITY, "model": "other"}),
        lambda value: value.update(split_details={"test_size": 0.2}),
        lambda value: value.update(evaluation_metrics={"mae": float("inf")}),
        lambda value: value.update(synthetic_data_limitations=[]),
    ],
)
def test_metadata_validation_rejects_missing_or_inconsistent_contract(mutator) -> None:
    metadata = deepcopy(valid_metadata())
    mutator(metadata)
    with pytest.raises(ValueError):
        validate_artifact_metadata(metadata)


def test_expected_experiment_model_preprocessor_and_config_must_match() -> None:
    config = load_project_config(CONFIG_PATH)
    metadata = valid_metadata()

    with pytest.raises(ValueError, match="experiment identity"):
        assert_artifact_compatible(metadata, config, "B", "linear")
    with pytest.raises(ValueError, match="model identity"):
        assert_artifact_compatible(metadata, config, "A", "ridge")
    with pytest.raises(ValueError, match="configuration fingerprint"):
        mismatch = deepcopy(metadata)
        mismatch["configuration_fingerprint"] = "d" * 64
        assert_artifact_compatible(mismatch, config, "A", "linear")


def test_load_rejects_mismatched_metadata_before_joblib_deserialization(
    tmp_path, monkeypatch
) -> None:
    config = load_project_config(CONFIG_PATH)
    artifact = tmp_path / "not-a-model.joblib"
    artifact.write_bytes(b"mock artifact placeholder")
    artifact.with_suffix(".joblib.metadata.json").write_text(
        json.dumps(valid_metadata()), encoding="utf-8"
    )
    loader = Mock(side_effect=AssertionError("joblib.load must not be called"))
    monkeypatch.setattr(joblib, "load", loader)

    with pytest.raises(ValueError, match="experiment identity"):
        load_pipeline(
            artifact,
            config=config,
            experiment_name="B",
            expected_model="linear",
        )
    loader.assert_not_called()


def test_load_checks_actual_pipeline_identity_after_mocked_deserialization(
    tmp_path, monkeypatch
) -> None:
    config = load_project_config(CONFIG_PATH)
    artifact = tmp_path / "mocked-model.joblib"
    artifact.write_bytes(b"mock artifact placeholder")
    artifact.with_suffix(".joblib.metadata.json").write_text(
        json.dumps(valid_metadata()), encoding="utf-8"
    )
    expected_pipeline = build_candidate_models(config.experiments["A"])["linear"]
    loader = Mock(return_value=expected_pipeline)
    monkeypatch.setattr(joblib, "load", loader)

    loaded = load_pipeline(
        artifact,
        config=config,
        experiment_name="A",
        expected_model="linear",
    )

    assert isinstance(loaded, LoadedPipeline)
    assert loaded._pipeline is expected_pipeline
    loader.assert_called_once_with(artifact)
    with pytest.raises(ValueError, match="outside"):
        loaded.predict(
            pd.DataFrame(
                {
                    "age": [20],
                    "gender": ["Female"],
                    "screen_time_hrs": [11.0],
                    "sleep_hrs": [7.0],
                    "activity_min_day": [30],
                }
            )
        )


def test_loaded_pipeline_estimator_must_match_metadata(tmp_path, monkeypatch) -> None:
    config = load_project_config(CONFIG_PATH)
    artifact = tmp_path / "wrong-model.joblib"
    artifact.write_bytes(b"mock artifact placeholder")
    artifact.with_suffix(".joblib.metadata.json").write_text(
        json.dumps(valid_metadata()), encoding="utf-8"
    )
    wrong_pipeline = build_candidate_models(config.experiments["A"])["ridge"]
    monkeypatch.setattr(joblib, "load", Mock(return_value=wrong_pipeline))

    with pytest.raises(ValueError, match="estimator identity"):
        load_pipeline(
            artifact,
            config=config,
            experiment_name="A",
            expected_model="linear",
        )
