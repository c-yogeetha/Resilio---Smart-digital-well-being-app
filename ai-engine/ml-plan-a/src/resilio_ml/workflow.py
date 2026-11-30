"""Authoritative configured dataset-validation and split workflow."""

from dataclasses import dataclass
from pathlib import Path

from resilio_ml.config import load_project_config
from resilio_ml.data.loader import load_dataset_snapshot
from resilio_ml.data.validation import ValidatedDataset, validate_frame
from resilio_ml.models.train import DataSplit, _create_train_test_split
from resilio_ml.schema import ProjectConfig


@dataclass(frozen=True)
class PreparedExperiment:
    config: ProjectConfig
    experiment_name: str
    dataset: ValidatedDataset
    split: DataSplit


def prepare_experiment(
    config_path: str | Path,
    experiment_name: str,
) -> PreparedExperiment:
    """Load config and dataset, validate all configured constraints, then split."""
    config = load_project_config(config_path)
    if experiment_name not in config.experiments:
        raise ValueError(
            f"Unknown experiment {experiment_name!r}; "
            f"choose from {sorted(config.experiments)}."
        )
    experiment = config.experiments[experiment_name]
    frame, fingerprint = load_dataset_snapshot(config.dataset.path)
    full_schema = config.experiments["A"]
    validate_frame(
        frame,
        full_schema.feature_columns,
        full_schema.target_column,
        numeric_features=full_schema.numeric_features,
        categorical_features=full_schema.categorical_features,
        target_bounds=config.dataset.target_bounds,
        feature_bounds=config.dataset.feature_bounds,
        categorical_values=config.dataset.categorical_values,
        expected_rows=config.dataset.expected_rows,
        expected_columns=config.dataset.columns,
        reject_duplicate_rows=config.dataset.reject_duplicate_rows,
    )
    dataset = ValidatedDataset(
        frame,
        experiment,
        config.dataset,
        fingerprint,
    )
    split = _create_train_test_split(
        dataset,
        config.evaluation,
        config.fingerprint,
    )
    return PreparedExperiment(config, experiment_name, dataset, split)
