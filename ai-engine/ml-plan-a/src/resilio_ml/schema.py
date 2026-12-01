"""Feature and dataset contracts shared by the experiment pipeline."""

import re
from collections.abc import Mapping
from dataclasses import dataclass, field
from pathlib import Path
from types import MappingProxyType

TARGET_COLUMN = "stress_level"
NON_FEATURE_COLUMNS = frozenset({"user_id", "source"})
FORBIDDEN_FEATURE_COLUMNS = NON_FEATURE_COLUMNS | {TARGET_COLUMN}

EXPERIMENT_FEATURES = {
    "A": (
        "age",
        "gender",
        "screen_time_hrs",
        "sleep_hrs",
        "activity_min_day",
    ),
    "B": ("screen_time_hrs", "sleep_hrs"),
}
EXPERIMENT_NUMERIC_FEATURES = {
    "A": ("age", "screen_time_hrs", "sleep_hrs", "activity_min_day"),
    "B": ("screen_time_hrs", "sleep_hrs"),
}
EXPERIMENT_CATEGORICAL_FEATURES = {
    "A": ("gender",),
    "B": (),
}
SUPPORTED_MODELS = ("mean", "linear", "ridge")
_PROJECT_CONFIG_SEAL = object()


@dataclass(frozen=True)
class ExperimentSpec:
    """Typed model input contract for one named feature configuration."""

    name: str
    description: str
    feature_columns: tuple[str, ...]
    numeric_features: tuple[str, ...]
    categorical_features: tuple[str, ...]
    target_column: str = TARGET_COLUMN

    def __post_init__(self) -> None:
        if not self.name:
            raise ValueError("Experiment name must not be empty.")
        if not self.feature_columns:
            raise ValueError("An experiment must define at least one feature.")
        if len(set(self.feature_columns)) != len(self.feature_columns):
            raise ValueError("Feature columns must be unique.")
        forbidden = set(self.feature_columns) & (
            NON_FEATURE_COLUMNS | {self.target_column}
        )
        if forbidden:
            raise ValueError(f"Forbidden model features configured: {sorted(forbidden)}")
        typed_features = set(self.numeric_features) | set(self.categorical_features)
        if typed_features != set(self.feature_columns):
            raise ValueError(
                "Numeric and categorical columns must partition the feature columns."
            )
        if len(set(self.numeric_features)) != len(self.numeric_features):
            raise ValueError("Numeric feature declarations must be unique.")
        if len(set(self.categorical_features)) != len(self.categorical_features):
            raise ValueError("Categorical feature declarations must be unique.")
        if set(self.numeric_features) & set(self.categorical_features):
            raise ValueError("A feature cannot be both numeric and categorical.")


@dataclass(frozen=True)
class DatasetSpec:
    path: Path
    expected_rows: int
    columns: tuple[str, ...]
    target_column: str
    target_bounds: tuple[float, float]
    feature_bounds: Mapping[str, tuple[float, float]] = field(default_factory=dict)
    categorical_values: Mapping[str, tuple[str, ...]] = field(default_factory=dict)
    reject_duplicate_rows: bool = False

    def __post_init__(self) -> None:
        object.__setattr__(self, "path", Path(self.path))
        object.__setattr__(self, "columns", tuple(self.columns))
        object.__setattr__(
            self, "feature_bounds", MappingProxyType(dict(self.feature_bounds))
        )
        object.__setattr__(
            self, "categorical_values", MappingProxyType(dict(self.categorical_values))
        )


@dataclass(frozen=True)
class EvaluationSpec:
    test_size: float
    random_seed: int
    cross_validation_folds: int
    cross_validation_seed: int
    candidate_models: tuple[str, ...]


@dataclass(frozen=True, init=False)
class ProjectConfig:
    dataset: DatasetSpec
    experiments: Mapping[str, ExperimentSpec]
    evaluation: EvaluationSpec
    fingerprint: str

    def __init__(
        self,
        dataset: DatasetSpec,
        experiments: Mapping[str, ExperimentSpec],
        evaluation: EvaluationSpec,
        fingerprint: str,
        *,
        _seal: object | None = None,
    ) -> None:
        if _seal is not _PROJECT_CONFIG_SEAL:
            raise TypeError("ProjectConfig instances must be created by load_project_config.")
        if not re.fullmatch(r"[0-9a-f]{64}", fingerprint):
            raise ValueError("Configuration fingerprint must be a SHA-256 hex digest.")
        object.__setattr__(self, "dataset", dataset)
        object.__setattr__(self, "experiments", MappingProxyType(dict(experiments)))
        object.__setattr__(self, "evaluation", evaluation)
        object.__setattr__(self, "fingerprint", fingerprint)
