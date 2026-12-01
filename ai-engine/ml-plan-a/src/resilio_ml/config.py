"""Load and strictly validate the declarative Plan A configuration."""

import hashlib
import math
from collections.abc import Mapping
from pathlib import Path
from typing import Any

import yaml

from resilio_ml.schema import (
    DatasetSpec,
    EvaluationSpec,
    ExperimentSpec,
    EXPERIMENT_CATEGORICAL_FEATURES,
    EXPERIMENT_FEATURES,
    EXPERIMENT_NUMERIC_FEATURES,
    ProjectConfig,
    SUPPORTED_MODELS,
    TARGET_COLUMN,
    _PROJECT_CONFIG_SEAL,
)


class ConfigurationError(ValueError):
    """Raised when the experiment configuration is malformed or inconsistent."""


def _mapping(value: Any, label: str) -> Mapping[str, Any]:
    if not isinstance(value, Mapping) or not all(isinstance(k, str) for k in value):
        raise ConfigurationError(f"{label} must be a mapping with string keys.")
    return value


def _exact_keys(
    value: Mapping[str, Any], required: set[str], label: str
) -> None:
    missing = sorted(required - value.keys())
    unknown = sorted(value.keys() - required)
    if missing or unknown:
        details = []
        if missing:
            details.append(f"missing keys {missing}")
        if unknown:
            details.append(f"unknown keys {unknown}")
        raise ConfigurationError(f"Invalid {label}: {'; '.join(details)}.")


def _string(value: Any, label: str) -> str:
    if not isinstance(value, str) or not value.strip():
        raise ConfigurationError(f"{label} must be a non-empty string.")
    return value.strip()


def _string_list(value: Any, label: str) -> tuple[str, ...]:
    if not isinstance(value, list) or not all(
        isinstance(item, str) and item.strip() for item in value
    ):
        raise ConfigurationError(f"{label} must be a list of non-empty strings.")
    result = tuple(item.strip() for item in value)
    if len(set(result)) != len(result):
        raise ConfigurationError(f"{label} must not contain duplicates.")
    return result


def _positive_int(value: Any, label: str) -> int:
    if isinstance(value, bool) or not isinstance(value, int) or value <= 0:
        raise ConfigurationError(f"{label} must be a positive integer.")
    return value


def _seed(value: Any, label: str) -> int:
    if isinstance(value, bool) or not isinstance(value, int) or value < 0:
        raise ConfigurationError(f"{label} must be a non-negative integer.")
    return value


def _bounds(value: Any, label: str) -> tuple[float, float]:
    if not isinstance(value, list) or len(value) != 2:
        raise ConfigurationError(f"{label} must contain exactly two bounds.")
    if any(
        isinstance(bound, bool) or not isinstance(bound, (int, float))
        for bound in value
    ):
        raise ConfigurationError(f"{label} must contain numeric bounds.")
    lower, upper = float(value[0]), float(value[1])
    if not math.isfinite(lower) or not math.isfinite(upper) or lower > upper:
        raise ConfigurationError(f"{label} must contain finite ordered bounds.")
    return lower, upper


def load_project_config(path: str | Path) -> ProjectConfig:
    """Read YAML and validate the full Plan A contract before returning it."""
    config_path = Path(path).expanduser().resolve()
    if not config_path.is_file():
        raise FileNotFoundError(f"Configuration file does not exist: {config_path}")
    try:
        content = config_path.read_bytes()
        text = content.decode("utf-8")
    except (OSError, UnicodeDecodeError) as exc:
        raise ConfigurationError(f"Could not read configuration {config_path}: {exc}") from exc
    return parse_project_config_text(text, config_path)


def parse_project_config_text(
    text: str,
    config_path: str | Path,
) -> ProjectConfig:
    """Parse YAML text; exposed so configuration errors can be tested in memory."""
    try:
        raw: Any = yaml.safe_load(text)
    except yaml.YAMLError as exc:
        raise ConfigurationError(f"Malformed YAML: {exc}") from exc
    if not isinstance(raw, Mapping):
        raise ConfigurationError("Configuration root must be a mapping.")
    config_fingerprint = hashlib.sha256(text.encode("utf-8")).hexdigest()
    return _build_project_config(
        raw,
        Path(config_path).expanduser().resolve(),
        config_fingerprint,
    )


def _build_project_config(
    raw: Mapping[str, Any], config_path: Path, fingerprint: str
) -> ProjectConfig:
    _exact_keys(raw, {"dataset", "experiments", "forbidden_features", "evaluation"}, "root")

    dataset_raw = _mapping(raw["dataset"], "dataset")
    _exact_keys(
        dataset_raw,
        {
            "path",
            "expected_rows",
            "columns",
            "target",
            "target_bounds",
            "reject_duplicate_rows",
            "feature_bounds",
            "categorical_values",
        },
        "dataset",
    )
    target = _string(dataset_raw["target"], "dataset.target")
    if target != TARGET_COLUMN:
        raise ConfigurationError(f"Plan A target must be {TARGET_COLUMN!r}.")
    dataset_path_text = _string(dataset_raw["path"], "dataset.path")
    dataset_path = Path(dataset_path_text).expanduser()
    workspace_root = config_path.parent.parent
    if not dataset_path.is_absolute():
        dataset_path = (workspace_root / dataset_path).resolve()
    expected_rows = _positive_int(dataset_raw["expected_rows"], "dataset.expected_rows")
    columns = _string_list(dataset_raw["columns"], "dataset.columns")
    if target not in columns:
        raise ConfigurationError("dataset.columns must include the target.")
    target_bounds = _bounds(dataset_raw["target_bounds"], "dataset.target_bounds")
    reject_duplicate_rows = dataset_raw["reject_duplicate_rows"]
    if not isinstance(reject_duplicate_rows, bool):
        raise ConfigurationError("dataset.reject_duplicate_rows must be a boolean.")

    experiments_raw = _mapping(raw["experiments"], "experiments")
    if set(experiments_raw) != set(EXPERIMENT_FEATURES):
        raise ConfigurationError(
            f"Experiments must be exactly {sorted(EXPERIMENT_FEATURES)}."
        )
    experiments: dict[str, ExperimentSpec] = {}
    numeric_universe: set[str] = set()
    categorical_universe: set[str] = set()
    for name, value in experiments_raw.items():
        spec_raw = _mapping(value, f"experiments.{name}")
        _exact_keys(
            spec_raw,
            {"description", "features", "numeric_features", "categorical_features"},
            f"experiments.{name}",
        )
        features = _string_list(spec_raw["features"], f"experiments.{name}.features")
        if features != EXPERIMENT_FEATURES[name]:
            raise ConfigurationError(
                f"Experiment {name} features must remain {EXPERIMENT_FEATURES[name]}."
            )
        numeric = _string_list(
            spec_raw["numeric_features"], f"experiments.{name}.numeric_features"
        )
        categorical = _string_list(
            spec_raw["categorical_features"],
            f"experiments.{name}.categorical_features",
        )
        if numeric != EXPERIMENT_NUMERIC_FEATURES[name]:
            raise ConfigurationError(
                f"Experiment {name} numeric features must be "
                f"{EXPERIMENT_NUMERIC_FEATURES[name]}."
            )
        if categorical != EXPERIMENT_CATEGORICAL_FEATURES[name]:
            raise ConfigurationError(
                f"Experiment {name} categorical features must be "
                f"{EXPERIMENT_CATEGORICAL_FEATURES[name]}."
            )
        try:
            spec = ExperimentSpec(
                name=name,
                description=_string(
                    spec_raw["description"], f"experiments.{name}.description"
                ),
                feature_columns=features,
                numeric_features=numeric,
                categorical_features=categorical,
                target_column=target,
            )
        except ValueError as exc:
            raise ConfigurationError(f"Invalid experiment {name}: {exc}") from exc
        experiments[name] = spec
        numeric_universe.update(numeric)
        categorical_universe.update(categorical)

    feature_bounds_raw = _mapping(dataset_raw["feature_bounds"], "dataset.feature_bounds")
    if set(feature_bounds_raw) != numeric_universe:
        raise ConfigurationError(
            "dataset.feature_bounds must define exactly the numeric features "
            f"{sorted(numeric_universe)}."
        )
    feature_bounds = {
        column: _bounds(value, f"dataset.feature_bounds.{column}")
        for column, value in feature_bounds_raw.items()
    }

    categories_raw = _mapping(
        dataset_raw["categorical_values"], "dataset.categorical_values"
    )
    if set(categories_raw) != categorical_universe:
        raise ConfigurationError(
            "dataset.categorical_values must define exactly the categorical features "
            f"{sorted(categorical_universe)}."
        )
    categorical_values = {
        column: _string_list(value, f"dataset.categorical_values.{column}")
        for column, value in categories_raw.items()
    }

    forbidden = _string_list(raw["forbidden_features"], "forbidden_features")
    required_forbidden = {"user_id", "source", target}
    if not required_forbidden.issubset(forbidden):
        raise ConfigurationError(
            "forbidden_features must include user_id, source, and the target."
        )
    for spec in experiments.values():
        if not set(spec.feature_columns).issubset(columns):
            raise ConfigurationError(
                f"dataset.columns does not include every feature for experiment {spec.name}."
            )
        present = set(spec.feature_columns) & set(forbidden)
        if present:
            raise ConfigurationError(
                f"Experiment {spec.name} includes forbidden features: {sorted(present)}"
            )

    evaluation_raw = _mapping(raw["evaluation"], "evaluation")
    _exact_keys(
        evaluation_raw,
        {
            "test_size",
            "random_seed",
            "cross_validation_folds",
            "cross_validation_seed",
            "candidate_models",
        },
        "evaluation",
    )
    raw_test_size = evaluation_raw["test_size"]
    if isinstance(raw_test_size, bool) or not isinstance(raw_test_size, (int, float)):
        raise ConfigurationError("evaluation.test_size must be numeric.")
    test_size = float(raw_test_size)
    if not math.isfinite(test_size) or not 0.0 < test_size < 1.0:
        raise ConfigurationError("evaluation.test_size must be finite and between 0 and 1.")
    folds = _positive_int(
        evaluation_raw["cross_validation_folds"],
        "evaluation.cross_validation_folds",
    )
    if folds < 2:
        raise ConfigurationError("evaluation.cross_validation_folds must be at least 2.")
    candidate_models = _string_list(
        evaluation_raw["candidate_models"], "evaluation.candidate_models"
    )
    if not candidate_models:
        raise ConfigurationError("evaluation.candidate_models must not be empty.")
    unsupported = sorted(set(candidate_models) - set(SUPPORTED_MODELS))
    if unsupported:
        raise ConfigurationError(f"Unsupported candidate models: {unsupported}.")
    evaluation = EvaluationSpec(
        test_size=test_size,
        random_seed=_seed(evaluation_raw["random_seed"], "evaluation.random_seed"),
        cross_validation_folds=folds,
        cross_validation_seed=_seed(
            evaluation_raw["cross_validation_seed"],
            "evaluation.cross_validation_seed",
        ),
        candidate_models=candidate_models,
    )

    dataset = DatasetSpec(
        path=dataset_path,
        expected_rows=expected_rows,
        columns=columns,
        target_column=target,
        target_bounds=target_bounds,
        feature_bounds=feature_bounds,
        categorical_values=categorical_values,
        reject_duplicate_rows=reject_duplicate_rows,
    )
    return ProjectConfig(
        dataset,
        experiments,
        evaluation,
        fingerprint,
        _seal=_PROJECT_CONFIG_SEAL,
    )
