"""Prediction with constraints derived from a validated project configuration."""

from collections.abc import Mapping
from typing import Any

import pandas as pd

from resilio_ml.data.validation import validate_feature_frame
from resilio_ml.schema import NON_FEATURE_COLUMNS, ProjectConfig


def predict(
    model: Any,
    inputs: pd.DataFrame,
    config: ProjectConfig,
    experiment_name: str,
):
    """Validate exact inputs against the configured experiment before prediction."""
    experiment, feature_bounds, categorical_values = _feature_contract(
        config, experiment_name
    )
    if not isinstance(inputs, pd.DataFrame):
        raise TypeError("Inference inputs must be a pandas DataFrame.")
    if inputs.columns.duplicated().any():
        raise ValueError("Inference inputs contain duplicate column names.")
    if experiment.target_column in inputs.columns:
        raise ValueError(
            f"Target {experiment.target_column!r} must not be present in inference inputs."
        )
    forbidden = set(inputs.columns) & NON_FEATURE_COLUMNS
    if forbidden:
        raise ValueError(f"Forbidden inference columns are present: {sorted(forbidden)}.")
    missing = [column for column in experiment.feature_columns if column not in inputs]
    unexpected = [column for column in inputs.columns if column not in experiment.feature_columns]
    if missing or unexpected:
        raise ValueError(
            f"Missing inference features: {missing}; unexpected features: {unexpected}."
        )
    selected = inputs.loc[:, list(experiment.feature_columns)].copy()
    validate_feature_frame(
        selected,
        experiment,
        feature_bounds=feature_bounds,
        categorical_values=categorical_values,
    )
    return model.predict(selected)


def predict_one(
    model: Any,
    features: Mapping[str, object],
    config: ProjectConfig,
    experiment_name: str,
):
    """Predict one record; schema, bounds and categories come from config."""
    experiment, _, _ = _feature_contract(config, experiment_name)
    if not isinstance(features, Mapping):
        raise TypeError("Single-record inference input must be a mapping.")
    frame = pd.DataFrame([dict(features)])
    return predict(model, frame, config, experiment_name)[0]


def _feature_contract(config: ProjectConfig, experiment_name: str):
    if not isinstance(config, ProjectConfig):
        raise TypeError("Inference requires a validated ProjectConfig.")
    if experiment_name not in config.experiments:
        raise ValueError(
            f"Unknown experiment {experiment_name!r}; "
            f"choose from {sorted(config.experiments)}."
        )
    experiment = config.experiments[experiment_name]
    feature_bounds = {
        column: config.dataset.feature_bounds[column]
        for column in experiment.numeric_features
    }
    categorical_values = {
        column: config.dataset.categorical_values[column]
        for column in experiment.categorical_features
    }
    return experiment, feature_bounds, categorical_values
