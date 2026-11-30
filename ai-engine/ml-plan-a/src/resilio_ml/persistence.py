"""Persistence contract for future, explicitly approved Plan A artifacts."""

import json
import math
import re
from collections.abc import Mapping, Sequence
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

from resilio_ml.preprocessing import PREPROCESSING_IDENTITY
from resilio_ml.schema import (
    EXPERIMENT_CATEGORICAL_FEATURES,
    EXPERIMENT_FEATURES,
    EXPERIMENT_NUMERIC_FEATURES,
    NON_FEATURE_COLUMNS,
    ProjectConfig,
    SUPPORTED_MODELS,
)


SELECTION_RULE = "lowest mean cross-validation MAE"
REQUIRED_METADATA_FIELDS = frozenset(
    {
        "experiment_name",
        "configuration_fingerprint",
        "feature_schema",
        "target",
        "target_bounds",
        "preprocessing_model",
        "dataset_fingerprint",
        "split_details",
        "selection_rule",
        "evaluation_metrics",
        "dependency_versions",
        "is_synthetic",
        "synthetic_data_limitations",
    }
)
_LOADED_PIPELINE_SEAL = object()


@dataclass(frozen=True, init=False)
class LoadedPipeline:
    """Inference facade that always routes inputs through config validation."""

    _pipeline: Any = field(repr=False, compare=False)
    _config: ProjectConfig = field(repr=False, compare=False)
    _experiment_name: str

    def __init__(
        self,
        pipeline: Any,
        config: ProjectConfig,
        experiment_name: str,
        *,
        _seal: object | None = None,
    ) -> None:
        if _seal is not _LOADED_PIPELINE_SEAL:
            raise TypeError("LoadedPipeline instances are created by load_pipeline.")
        object.__setattr__(self, "_pipeline", pipeline)
        object.__setattr__(self, "_config", config)
        object.__setattr__(self, "_experiment_name", experiment_name)

    def predict(self, inputs):
        from resilio_ml.inference import predict

        return predict(
            self._pipeline,
            inputs,
            self._config,
            self._experiment_name,
        )


def feature_schema_from_config(
    config: ProjectConfig,
    experiment_name: str,
) -> list[dict[str, Any]]:
    """Build the ordered artifact/inference schema from validated config."""
    if experiment_name not in config.experiments:
        raise ValueError(f"Unknown experiment {experiment_name!r}.")
    experiment = config.experiments[experiment_name]
    schema = []
    for column in experiment.feature_columns:
        if column in experiment.numeric_features:
            schema.append(
                {
                    "name": column,
                    "type": "numeric",
                    "bounds": list(config.dataset.feature_bounds[column]),
                    "categories": None,
                }
            )
        else:
            schema.append(
                {
                    "name": column,
                    "type": "categorical",
                    "bounds": None,
                    "categories": list(config.dataset.categorical_values[column]),
                }
            )
    return schema


def validate_artifact_metadata(metadata: Mapping[str, Any]) -> dict[str, Any]:
    """Validate the complete metadata contract before any artifact operation."""
    if not isinstance(metadata, Mapping):
        raise ValueError("Artifact metadata must be a mapping.")
    if not all(isinstance(key, str) for key in metadata):
        raise ValueError("Artifact metadata keys must be strings.")
    missing = REQUIRED_METADATA_FIELDS - metadata.keys()
    extra = metadata.keys() - REQUIRED_METADATA_FIELDS
    if missing or extra:
        raise ValueError(
            f"Artifact metadata fields mismatch; missing={sorted(missing)}, "
            f"unexpected={sorted(extra)}."
        )
    result = dict(metadata)
    experiment_name = result["experiment_name"]
    if (
        not _non_empty_string(experiment_name)
        or experiment_name not in EXPERIMENT_FEATURES
    ):
        raise ValueError("experiment_name must identify an approved Plan A experiment.")
    _validate_digest(result["configuration_fingerprint"], "configuration_fingerprint")
    _validate_digest(result["dataset_fingerprint"], "dataset_fingerprint")
    if not _non_empty_string(result["target"]) or result["target"] != "stress_level":
        raise ValueError("Plan A artifact target must be stress_level.")
    _validate_bounds(result["target_bounds"], "target")

    schema = result["feature_schema"]
    if not isinstance(schema, list) or not schema:
        raise ValueError("feature_schema must be a non-empty ordered list.")
    expected_names = EXPERIMENT_FEATURES[experiment_name]
    expected_numeric = EXPERIMENT_NUMERIC_FEATURES[experiment_name]
    expected_categorical = EXPERIMENT_CATEGORICAL_FEATURES[experiment_name]
    names: list[str] = []
    for column in schema:
        if not isinstance(column, Mapping) or set(column) != {
            "name",
            "type",
            "bounds",
            "categories",
        }:
            raise ValueError(
                "Each feature schema entry must define name, type, bounds, and categories."
            )
        name, kind = column["name"], column["type"]
        if not _non_empty_string(name) or not isinstance(kind, str):
            raise ValueError("Feature schema names and types are invalid.")
        if name in NON_FEATURE_COLUMNS or name == result["target"]:
            raise ValueError(f"Forbidden feature {name!r} in artifact metadata.")
        names.append(name)
        if name in expected_numeric:
            if kind != "numeric" or column["categories"] is not None:
                raise ValueError(f"Numeric feature {name!r} has inconsistent metadata.")
            _validate_bounds(column["bounds"], f"feature {name!r}")
        elif name in expected_categorical:
            categories = column["categories"]
            if (
                kind != "categorical"
                or column["bounds"] is not None
                or not isinstance(categories, list)
                or not categories
                or not all(_non_empty_string(value) for value in categories)
                or len(set(categories)) != len(categories)
            ):
                raise ValueError(f"Categorical feature {name!r} has invalid metadata.")
        else:
            raise ValueError(
                f"Feature {name!r} is not part of approved experiment {experiment_name}."
            )
    if tuple(names) != expected_names:
        raise ValueError(
            f"Artifact feature order must be {list(expected_names)} for experiment "
            f"{experiment_name}."
        )
    if len(set(names)) != len(names):
        raise ValueError("Feature names must be unique.")

    details = result["preprocessing_model"]
    if not isinstance(details, Mapping) or set(details) != {"preprocessing", "model"}:
        raise ValueError(
            "preprocessing_model must define preprocessing and model identity."
        )
    if details["preprocessing"] != PREPROCESSING_IDENTITY:
        raise ValueError("Unsupported preprocessing identity.")
    if details["model"] not in SUPPORTED_MODELS:
        raise ValueError("Unsupported model identity.")
    if result["selection_rule"] != SELECTION_RULE:
        raise ValueError("Unsupported model-selection rule.")

    split = result["split_details"]
    split_fields = {
        "test_size",
        "random_seed",
        "train_rows",
        "test_rows",
        "cv_folds",
        "cv_seed",
        "candidate_models",
    }
    if not isinstance(split, Mapping) or set(split) != split_fields:
        raise ValueError(f"split_details must define exactly {sorted(split_fields)}.")
    test_size = split["test_size"]
    if (
        isinstance(test_size, bool)
        or not isinstance(test_size, (int, float))
        or not math.isfinite(test_size)
        or not 0.0 < test_size < 1.0
    ):
        raise ValueError("split_details.test_size must be finite and between 0 and 1.")
    for field in ("random_seed", "cv_seed"):
        if isinstance(split[field], bool) or not isinstance(split[field], int) or split[field] < 0:
            raise ValueError(f"split_details.{field} must be a non-negative integer.")
    for field in ("train_rows", "test_rows"):
        if isinstance(split[field], bool) or not isinstance(split[field], int) or split[field] < 1:
            raise ValueError(f"split_details.{field} must be a positive integer.")
    if (
        isinstance(split["cv_folds"], bool)
        or not isinstance(split["cv_folds"], int)
        or split["cv_folds"] < 2
        or split["cv_folds"] > split["train_rows"] // 2
    ):
        raise ValueError(
            "split_details.cv_folds must provide at least two training rows per fold."
        )
    candidates = split["candidate_models"]
    if (
        not isinstance(candidates, list)
        or not candidates
        or not all(isinstance(name, str) for name in candidates)
        or len(set(candidates)) != len(candidates)
        or not all(name in SUPPORTED_MODELS for name in candidates)
        or details["model"] not in candidates
    ):
        raise ValueError("split_details.candidate_models are invalid.")
    if split["train_rows"] + split["test_rows"] < 3:
        raise ValueError("split_details must describe at least three dataset rows.")

    metrics = result["evaluation_metrics"]
    if not isinstance(metrics, Mapping):
        raise ValueError("evaluation_metrics must be a mapping (empty if unavailable).")
    for name, value in metrics.items():
        if (
            not isinstance(name, str)
            or name not in {"mae", "rmse", "r2"}
            or isinstance(value, bool)
            or not isinstance(value, (int, float))
            or not math.isfinite(value)
        ):
            raise ValueError("Evaluation metrics must be finite MAE, RMSE, or R² values.")
    versions = result["dependency_versions"]
    if (
        not isinstance(versions, Mapping)
        or not versions
        or not all(_non_empty_string(k) and _non_empty_string(v) for k, v in versions.items())
    ):
        raise ValueError("dependency_versions must map names to non-empty version strings.")
    if not isinstance(result["is_synthetic"], bool):
        raise ValueError("is_synthetic must be a boolean.")
    limitations = result["synthetic_data_limitations"]
    if (
        not isinstance(limitations, list)
        or not limitations
        or not all(_non_empty_string(item) for item in limitations)
    ):
        raise ValueError("synthetic_data_limitations must be a non-empty string list.")
    try:
        json.dumps(result, allow_nan=False)
    except (TypeError, ValueError) as exc:
        raise ValueError(f"Metadata must be JSON serializable: {exc}") from exc
    return result


def assert_artifact_compatible(
    metadata: Mapping[str, Any],
    config: ProjectConfig,
    experiment_name: str,
    expected_model: str,
) -> None:
    """Compare artifact identity with the actual expected config and candidate."""
    checked = validate_artifact_metadata(metadata)
    if experiment_name not in config.experiments:
        raise ValueError(f"Unknown expected experiment {experiment_name!r}.")
    experiment = config.experiments[experiment_name]
    if checked["experiment_name"] != experiment_name:
        raise ValueError("Artifact experiment identity does not match.")
    if checked["configuration_fingerprint"] != config.fingerprint:
        raise ValueError("Artifact configuration fingerprint does not match.")
    if checked["feature_schema"] != feature_schema_from_config(config, experiment_name):
        raise ValueError("Artifact ordered feature schema or constraints do not match.")
    if checked["target"] != experiment.target_column:
        raise ValueError("Artifact target does not match the configured experiment.")
    if checked["target_bounds"] != list(config.dataset.target_bounds):
        raise ValueError("Artifact target bounds do not match the configured experiment.")
    if expected_model not in config.evaluation.candidate_models:
        raise ValueError("Expected model is not a configured candidate.")
    if checked["preprocessing_model"]["model"] != expected_model:
        raise ValueError("Artifact model identity does not match.")
    if checked["preprocessing_model"]["preprocessing"] != PREPROCESSING_IDENTITY:
        raise ValueError("Artifact preprocessing identity does not match.")
    split = checked["split_details"]
    if (
        split["test_size"] != config.evaluation.test_size
        or split["random_seed"] != config.evaluation.random_seed
        or split["cv_folds"] != config.evaluation.cross_validation_folds
        or split["cv_seed"] != config.evaluation.cross_validation_seed
        or split["candidate_models"] != list(config.evaluation.candidate_models)
        or split["train_rows"] + split["test_rows"] != config.dataset.expected_rows
    ):
        raise ValueError("Artifact split/CV details do not match the configured experiment.")


def save_pipeline(
    model: Any,
    model_path: str | Path,
    metadata: Mapping[str, Any],
) -> Path:
    """Save a fitted pipeline only with matching metadata and pipeline identity."""
    import joblib

    checked = validate_artifact_metadata(metadata)
    _assert_pipeline_identity(
        model,
        checked["feature_schema"],
        checked["preprocessing_model"]["model"],
    )
    destination = Path(model_path).expanduser()
    destination.parent.mkdir(parents=True, exist_ok=True)
    metadata_path = destination.with_suffix(destination.suffix + ".metadata.json")
    joblib.dump(model, destination)
    with metadata_path.open("w", encoding="utf-8") as stream:
        json.dump(checked, stream, indent=2, sort_keys=True, allow_nan=False)
        stream.write("\n")
    return destination


def load_pipeline(
    model_path: str | Path,
    *,
    config: ProjectConfig,
    experiment_name: str,
    expected_model: str,
):
    """Check trusted artifact metadata before deserializing and inspect pipeline."""
    import joblib

    path = Path(model_path).expanduser()
    metadata_path = path.with_suffix(path.suffix + ".metadata.json")
    if not path.is_file():
        raise FileNotFoundError(f"Model artifact does not exist: {path}")
    if not metadata_path.is_file():
        raise FileNotFoundError(f"Model metadata does not exist: {metadata_path}")
    try:
        metadata = json.loads(metadata_path.read_text(encoding="utf-8"))
    except (OSError, UnicodeError, json.JSONDecodeError) as exc:
        raise ValueError(f"Could not read model metadata {metadata_path}: {exc}") from exc
    assert_artifact_compatible(metadata, config, experiment_name, expected_model)
    pipeline = joblib.load(path)
    _assert_pipeline_identity(
        pipeline,
        feature_schema_from_config(config, experiment_name),
        expected_model,
    )
    return LoadedPipeline(
        pipeline,
        config,
        experiment_name,
        _seal=_LOADED_PIPELINE_SEAL,
    )


def _assert_pipeline_identity(
    model: Any,
    feature_schema: Sequence[Mapping[str, Any]],
    expected_model: str,
) -> None:
    """Check that the actual fitted sklearn pipeline matches metadata identity."""
    from sklearn.compose import ColumnTransformer
    from sklearn.dummy import DummyRegressor
    from sklearn.linear_model import LinearRegression, Ridge
    from sklearn.pipeline import Pipeline
    from sklearn.preprocessing import OneHotEncoder, StandardScaler

    if not isinstance(model, Pipeline) or [name for name, _ in model.steps] != [
        "preprocessing",
        "regressor",
    ]:
        raise ValueError("Artifact is not a supported preprocessing/regressor pipeline.")
    preprocessor = model.named_steps["preprocessing"]
    if not isinstance(preprocessor, ColumnTransformer) or preprocessor.remainder != "drop":
        raise ValueError("Artifact preprocessing does not match the configured pipeline.")
    numeric = [item["name"] for item in feature_schema if item["type"] == "numeric"]
    categorical = [
        item["name"] for item in feature_schema if item["type"] == "categorical"
    ]
    configured = {
        name: (transformer, list(columns))
        for name, transformer, columns in preprocessor.transformers
    }
    expected_branches = set()
    if numeric:
        expected_branches.add("numeric")
        transformer, columns = configured.get("numeric", (None, []))
        if (
            columns != numeric
            or not isinstance(transformer, Pipeline)
            or [name for name, _ in transformer.steps] != ["scaler"]
            or not isinstance(transformer.named_steps["scaler"], StandardScaler)
        ):
            raise ValueError("Artifact numeric preprocessing identity does not match.")
    if categorical:
        expected_branches.add("categorical")
        transformer, columns = configured.get("categorical", (None, []))
        if (
            columns != categorical
            or not isinstance(transformer, Pipeline)
            or [name for name, _ in transformer.steps] != ["onehot"]
            or not isinstance(transformer.named_steps["onehot"], OneHotEncoder)
            or transformer.named_steps["onehot"].handle_unknown != "ignore"
        ):
            raise ValueError("Artifact categorical preprocessing identity does not match.")
    if set(configured) != expected_branches:
        raise ValueError("Artifact preprocessing branches do not match the feature schema.")

    regressor = model.named_steps["regressor"]
    expected_estimators = {
        "mean": DummyRegressor,
        "linear": LinearRegression,
        "ridge": Ridge,
    }
    if expected_model not in expected_estimators or type(regressor) is not expected_estimators[
        expected_model
    ]:
        raise ValueError("Artifact estimator identity does not match metadata.")
    if expected_model == "mean" and regressor.strategy != "mean":
        raise ValueError("Artifact baseline estimator is not the configured mean model.")
    if expected_model == "ridge" and regressor.alpha != 1.0:
        raise ValueError("Artifact Ridge alpha does not match the configured model.")


def _validate_bounds(value: Any, label: str) -> None:
    if not isinstance(value, list) or len(value) != 2:
        raise ValueError(f"{label} bounds must be a two-value list.")
    lower, upper = value
    if (
        isinstance(lower, bool)
        or isinstance(upper, bool)
        or not isinstance(lower, (int, float))
        or not isinstance(upper, (int, float))
        or not math.isfinite(lower)
        or not math.isfinite(upper)
        or lower > upper
    ):
        raise ValueError(f"{label} bounds must be finite and ordered.")


def _validate_digest(value: Any, label: str) -> None:
    if not isinstance(value, str) or not re.fullmatch(r"[0-9a-f]{64}", value):
        raise ValueError(f"{label} must be a SHA-256 hex digest.")


def _non_empty_string(value: Any) -> bool:
    return isinstance(value, str) and bool(value.strip())
