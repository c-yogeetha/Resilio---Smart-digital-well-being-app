"""Reusable table validation and an immutable-by-interface validated dataset."""

import math
import re
from collections.abc import Mapping, Sequence
from dataclasses import dataclass, field

import numpy as np
import pandas as pd
from pandas.api.types import is_numeric_dtype

from resilio_ml.schema import (
    DatasetSpec,
    ExperimentSpec,
    NON_FEATURE_COLUMNS,
)


class DatasetValidationError(ValueError):
    """Raised when a table does not satisfy its declared input contract."""


def validate_frame(
    frame: pd.DataFrame,
    feature_columns: Sequence[str],
    target_column: str,
    *,
    numeric_features: Sequence[str],
    categorical_features: Sequence[str] = (),
    target_bounds: tuple[float, float] | None = None,
    feature_bounds: Mapping[str, tuple[float, float]] | None = None,
    categorical_values: Mapping[str, Sequence[str]] | None = None,
    expected_rows: int | None = None,
    expected_columns: Sequence[str] | None = None,
    reject_duplicate_rows: bool = False,
) -> None:
    """Validate a table without coercing, dropping, imputing, or modifying values."""
    if not isinstance(frame, pd.DataFrame):
        raise TypeError("frame must be a pandas DataFrame.")
    if frame.columns.duplicated().any():
        duplicates = frame.columns[frame.columns.duplicated()].tolist()
        raise DatasetValidationError(f"Duplicate column names: {duplicates}")
    if expected_columns is not None and set(frame.columns) != set(expected_columns):
        missing = sorted(set(expected_columns) - set(frame.columns))
        unexpected = sorted(set(frame.columns) - set(expected_columns))
        raise DatasetValidationError(
            f"Dataset column schema mismatch; missing={missing}, unexpected={unexpected}."
        )
    if frame.empty:
        raise DatasetValidationError("Dataset contains no rows.")
    if expected_rows is not None and len(frame) != expected_rows:
        raise DatasetValidationError(
            f"Expected {expected_rows} rows, found {len(frame)}."
        )
    if target_column in feature_columns:
        raise DatasetValidationError("The target cannot also be a feature.")
    forbidden = set(feature_columns) & (NON_FEATURE_COLUMNS | {target_column})
    if forbidden:
        raise DatasetValidationError(
            f"Forbidden columns cannot be model features: {sorted(forbidden)}"
        )

    declared_types = set(numeric_features) | set(categorical_features)
    if declared_types != set(feature_columns):
        raise DatasetValidationError(
            "Numeric and categorical declarations must partition the features."
        )
    if set(numeric_features) & set(categorical_features):
        raise DatasetValidationError(
            "A feature cannot be both numeric and categorical."
        )

    required = list(dict.fromkeys((*feature_columns, target_column)))
    missing_columns = [column for column in required if column not in frame.columns]
    if missing_columns:
        raise DatasetValidationError(f"Missing required columns: {missing_columns}")

    missing_target = int(frame[target_column].isna().sum())
    if missing_target:
        raise DatasetValidationError(
            f"Target {target_column!r} contains {missing_target} missing values."
        )
    missing_features = {
        column: int(frame[column].isna().sum())
        for column in feature_columns
        if frame[column].isna().any()
    }
    if missing_features:
        raise DatasetValidationError(
            "Missing feature values are rejected by the Plan A policy: "
            f"{missing_features}."
        )
    if reject_duplicate_rows:
        duplicates = int(frame.duplicated().sum())
        if duplicates:
            raise DatasetValidationError(
                f"Dataset contains {duplicates} duplicate rows."
            )

    feature_bounds = feature_bounds or {}
    categorical_values = categorical_values or {}
    unexpected_bounds = set(feature_bounds) - set(numeric_features)
    unexpected_categories = set(categorical_values) - set(categorical_features)
    if unexpected_bounds:
        raise DatasetValidationError(
            f"Bounds configured for non-numeric features: {sorted(unexpected_bounds)}"
        )
    if unexpected_categories:
        raise DatasetValidationError(
            "Categories configured for non-categorical features: "
            f"{sorted(unexpected_categories)}"
        )

    for column in numeric_features:
        if not is_numeric_dtype(frame[column].dtype) or pd.api.types.is_bool_dtype(
            frame[column].dtype
        ):
            raise DatasetValidationError(
                f"Feature {column!r} must be numeric, got {frame[column].dtype}."
            )
        values = frame[column].to_numpy(dtype=float)
        if not np.isfinite(values).all():
            raise DatasetValidationError(
                f"Feature {column!r} contains non-finite numeric values."
            )
        if column in feature_bounds:
            lower, upper = feature_bounds[column]
            _validate_bounds(lower, upper, f"feature {column!r}")
            outside = (frame[column] < lower) | (frame[column] > upper)
            if outside.any():
                raise DatasetValidationError(
                    f"Feature {column!r} has {int(outside.sum())} values outside "
                    f"[{lower}, {upper}]."
                )

    for column in categorical_features:
        if not (
            pd.api.types.is_string_dtype(frame[column].dtype)
            or frame[column].dtype == object
            or isinstance(frame[column].dtype, pd.CategoricalDtype)
        ):
            raise DatasetValidationError(
                f"Feature {column!r} must be categorical text, got {frame[column].dtype}."
            )
        values = frame[column].astype("string")
        stripped = values.str.strip()
        if stripped.eq("").any():
            raise DatasetValidationError(
                f"Categorical feature {column!r} contains blank values."
            )
        if not values.equals(stripped):
            raise DatasetValidationError(
                f"Categorical feature {column!r} contains surrounding whitespace."
            )
        if column in categorical_values:
            unsupported = sorted(set(values) - set(categorical_values[column]))
            if unsupported:
                raise DatasetValidationError(
                    f"Feature {column!r} contains unsupported categories: {unsupported}."
                )

    if not is_numeric_dtype(frame[target_column].dtype) or pd.api.types.is_bool_dtype(
        frame[target_column].dtype
    ):
        raise DatasetValidationError(
            f"Target {target_column!r} must be numeric, got {frame[target_column].dtype}."
        )
    target = frame[target_column].to_numpy(dtype=float)
    if not np.isfinite(target).all():
        raise DatasetValidationError(
            f"Target {target_column!r} contains non-finite numeric values."
        )
    if target_bounds is not None:
        lower, upper = target_bounds
        _validate_bounds(lower, upper, f"target {target_column!r}")
        outside = (frame[target_column] < lower) | (frame[target_column] > upper)
        if outside.any():
            raise DatasetValidationError(
                f"Target {target_column!r} has {int(outside.sum())} values outside "
                f"[{lower}, {upper}]."
            )


def _validate_bounds(lower: float, upper: float, label: str) -> None:
    if not math.isfinite(float(lower)) or not math.isfinite(float(upper)):
        raise DatasetValidationError(f"Bounds for {label} must be finite.")
    if lower > upper:
        raise DatasetValidationError(f"Bounds for {label} are not ordered.")


@dataclass(frozen=True)
class ValidatedDataset:
    """Validated snapshot required by the configured train/test split API."""

    _frame: pd.DataFrame = field(repr=False, compare=False)
    experiment: ExperimentSpec
    dataset: DatasetSpec
    fingerprint: str

    def __post_init__(self) -> None:
        if not re.fullmatch(r"[0-9a-f]{64}", self.fingerprint):
            raise DatasetValidationError("Dataset fingerprint must be a SHA-256 hex digest.")
        frame = self._frame.copy(deep=True)
        validate_frame(
            frame,
            self.experiment.feature_columns,
            self.experiment.target_column,
            numeric_features=self.experiment.numeric_features,
            categorical_features=self.experiment.categorical_features,
            target_bounds=self.dataset.target_bounds,
            feature_bounds={
                key: value
                for key, value in self.dataset.feature_bounds.items()
                if key in self.experiment.numeric_features
            },
            categorical_values={
                key: value
                for key, value in self.dataset.categorical_values.items()
                if key in self.experiment.categorical_features
            },
            expected_rows=self.dataset.expected_rows,
            expected_columns=self.dataset.columns,
            reject_duplicate_rows=self.dataset.reject_duplicate_rows,
        )
        object.__setattr__(self, "_frame", frame)

    @property
    def frame(self) -> pd.DataFrame:
        """Return a defensive copy so callers cannot mutate the validated snapshot."""
        return self._frame.copy(deep=True)

    def revalidate(self) -> None:
        """Recheck the private snapshot immediately before splitting."""
        validate_frame(
            self._frame,
            self.experiment.feature_columns,
            self.experiment.target_column,
            numeric_features=self.experiment.numeric_features,
            categorical_features=self.experiment.categorical_features,
            target_bounds=self.dataset.target_bounds,
            feature_bounds={
                key: value
                for key, value in self.dataset.feature_bounds.items()
                if key in self.experiment.numeric_features
            },
            categorical_values={
                key: value
                for key, value in self.dataset.categorical_values.items()
                if key in self.experiment.categorical_features
            },
            expected_rows=self.dataset.expected_rows,
            expected_columns=self.dataset.columns,
            reject_duplicate_rows=self.dataset.reject_duplicate_rows,
        )


def validate_feature_frame(
    frame: pd.DataFrame,
    experiment: ExperimentSpec,
    *,
    feature_bounds: Mapping[str, tuple[float, float]] | None = None,
    categorical_values: Mapping[str, Sequence[str]] | None = None,
) -> None:
    """Validate inference features against an experiment without a target column."""
    if experiment.target_column in frame.columns:
        raise DatasetValidationError(
            f"Target {experiment.target_column!r} must not be an inference feature."
        )
    forbidden = set(frame.columns) & NON_FEATURE_COLUMNS
    if forbidden:
        raise DatasetValidationError(
            f"Forbidden inference columns are present: {sorted(forbidden)}."
        )
    missing = [column for column in experiment.feature_columns if column not in frame]
    if missing:
        raise DatasetValidationError(f"Missing inference features: {missing}.")
    temporary = frame.loc[:, list(experiment.feature_columns)].copy()
    temporary["__validation_target__"] = 1.0
    validate_frame(
        temporary,
        experiment.feature_columns,
        "__validation_target__",
        numeric_features=experiment.numeric_features,
        categorical_features=experiment.categorical_features,
        feature_bounds={
            key: value
            for key, value in (feature_bounds or {}).items()
            if key in experiment.numeric_features
        },
        categorical_values={
            key: value
            for key, value in (categorical_values or {}).items()
            if key in experiment.categorical_features
        },
    )


def validate_feature_mapping(
    features: Mapping[str, object],
    feature_columns: Sequence[str],
    target_column: str,
) -> None:
    """Perform basic one-record validation; schema-specific bounds need a spec."""
    forbidden = set(features) & (NON_FEATURE_COLUMNS | {target_column})
    if forbidden:
        label = "Target" if target_column in forbidden else "Forbidden"
        raise DatasetValidationError(f"{label} values cannot be inference inputs.")
    missing = [column for column in feature_columns if column not in features]
    if missing:
        raise DatasetValidationError(f"Missing inference features: {missing}.")
    unexpected = sorted(set(features) - set(feature_columns))
    if unexpected:
        raise DatasetValidationError(f"Unexpected inference features: {unexpected}.")
