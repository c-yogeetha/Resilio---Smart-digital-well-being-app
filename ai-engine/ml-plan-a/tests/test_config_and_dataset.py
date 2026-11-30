import hashlib
from pathlib import Path

import pytest
import yaml

from resilio_ml.config import (
    ConfigurationError,
    load_project_config,
    parse_project_config_text,
)
from resilio_ml.data.loader import load_dataset, load_dataset_snapshot
from resilio_ml.data.validation import validate_frame
from resilio_ml.schema import (
    EXPERIMENT_FEATURES,
    FORBIDDEN_FEATURE_COLUMNS,
    ProjectConfig,
)
from resilio_ml.workflow import prepare_experiment


WORKSPACE = Path(__file__).resolve().parents[1]
CONFIG_PATH = WORKSPACE / "configs" / "plan_a.yaml"


def _config_data():
    return yaml.safe_load(CONFIG_PATH.read_text(encoding="utf-8"))


def _parse_modified(mutator):
    value = _config_data()
    mutator(value)
    return parse_project_config_text(yaml.safe_dump(value), CONFIG_PATH)


def test_config_has_approved_features_and_target() -> None:
    config = load_project_config(CONFIG_PATH)

    assert set(config.experiments) == {"A", "B"}
    assert config.dataset.target_column == "stress_level"
    for name, spec in config.experiments.items():
        assert spec.feature_columns == EXPERIMENT_FEATURES[name]
        assert spec.target_column == "stress_level"
        assert not set(spec.feature_columns) & FORBIDDEN_FEATURE_COLUMNS
    assert config.evaluation.test_size == 0.2
    assert config.evaluation.random_seed == 42
    assert config.evaluation.cross_validation_folds == 5
    assert config.dataset.feature_bounds["age"] == (18.0, 59.0)
    assert config.dataset.categorical_values["gender"] == ("Female", "Male", "Other")


def test_authoritative_workflow_validates_and_splits_dataset() -> None:
    prepared = prepare_experiment(CONFIG_PATH, "B")

    assert len(prepared.dataset.frame) == 15000
    assert len(prepared.split.training.X) == 12000
    assert len(prepared.split.holdout.X) == 3000
    assert prepared.split.random_seed == 42
    assert set(prepared.split.training.row_indices).isdisjoint(
        prepared.split.holdout.row_indices
    )
    assert prepared.split.training.dataset_fingerprint == prepared.dataset.fingerprint
    assert "stress_level" not in prepared.split.training.X.columns


def test_source_csv_still_matches_declared_contract() -> None:
    config = load_project_config(CONFIG_PATH)
    frame = load_dataset(config.dataset.path)

    assert len(frame) == config.dataset.expected_rows
    assert len(frame.columns) == len(config.dataset.columns) == 7
    for spec in config.experiments.values():
        validate_frame(
            frame,
            spec.feature_columns,
            spec.target_column,
            numeric_features=spec.numeric_features,
            categorical_features=spec.categorical_features,
            target_bounds=config.dataset.target_bounds,
            feature_bounds={
                key: value
                for key, value in config.dataset.feature_bounds.items()
                if key in spec.numeric_features
            },
            categorical_values={
                key: value
                for key, value in config.dataset.categorical_values.items()
                if key in spec.categorical_features
            },
            expected_rows=config.dataset.expected_rows,
            expected_columns=config.dataset.columns,
            reject_duplicate_rows=True,
        )


def test_loader_reports_missing_file() -> None:
    missing = WORKSPACE / "does-not-exist.csv"
    with pytest.raises(FileNotFoundError, match="does-not-exist.csv"):
        load_dataset(missing)


def test_missing_config_and_manual_project_config_construction_are_rejected() -> None:
    config = load_project_config(CONFIG_PATH)
    with pytest.raises(FileNotFoundError, match="missing.yaml"):
        load_project_config(WORKSPACE / "missing.yaml")
    with pytest.raises(TypeError, match="load_project_config"):
        ProjectConfig(
            config.dataset,
            config.experiments,
            config.evaluation,
            config.fingerprint,
        )
    with pytest.raises(TypeError):
        config.experiments["A"] = config.experiments["B"]


def test_dataset_fingerprint_hashes_exact_loaded_bytes(tmp_path) -> None:
    csv_path = tmp_path / "small.csv"
    content = b"x,y\n1,2\n"
    csv_path.write_bytes(content)

    frame, fingerprint = load_dataset_snapshot(csv_path)

    assert frame.to_dict(orient="records") == [{"x": 1, "y": 2}]
    assert fingerprint == hashlib.sha256(content).hexdigest()


@pytest.mark.parametrize(
    "mutator",
    [
        lambda value: value["dataset"].update(expected_rows=0),
        lambda value: value["dataset"].update(target_bounds=[float("nan"), 10]),
        lambda value: value["evaluation"].update(candidate_models=[]),
        lambda value: value["evaluation"].update(candidate_models=["magic"]),
        lambda value: value["evaluation"].update(cross_validation_folds=1),
        lambda value: value["evaluation"].update(test_size=1.0),
        lambda value: value["experiments"]["A"].update(features=["stress_level"]),
        lambda value: value["experiments"]["A"].update(numeric_features=["gender"]),
        lambda value: value["dataset"].pop("path"),
    ],
)
def test_invalid_configurations_have_clear_errors(mutator) -> None:
    with pytest.raises(ConfigurationError):
        _parse_modified(mutator)


def test_rejects_malformed_yaml_and_unknown_experiment() -> None:
    with pytest.raises(ConfigurationError, match="Malformed YAML"):
        parse_project_config_text("dataset: [", CONFIG_PATH)
    with pytest.raises(ValueError, match="Unknown experiment"):
        prepare_experiment(CONFIG_PATH, "C")
