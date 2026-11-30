"""Workflow-issued partitions, config-bound CV, and model selection."""

import hashlib
import json
import re
from dataclasses import dataclass, field
from types import MappingProxyType
from typing import Any
from weakref import WeakKeyDictionary

import pandas as pd

from resilio_ml.data.validation import ValidatedDataset, validate_frame
from resilio_ml.models.baseline import build_candidate_models
from resilio_ml.schema import (
    DatasetSpec,
    EvaluationSpec,
    ExperimentSpec,
    SUPPORTED_MODELS,
)

_TRAINING_SEAL = object()
_HOLDOUT_SEAL = object()
_CV_RESULTS_SEAL = object()
_SELECTION_SEAL = object()
_FITTED_SELECTION_SEAL = object()
_ISSUED_TRAINING: WeakKeyDictionary = WeakKeyDictionary()
_ISSUED_HOLDOUTS: WeakKeyDictionary = WeakKeyDictionary()
_ISSUED_CV_RESULTS: WeakKeyDictionary = WeakKeyDictionary()
_ISSUED_SELECTIONS: WeakKeyDictionary = WeakKeyDictionary()
_ISSUED_FITTED_SELECTIONS: WeakKeyDictionary = WeakKeyDictionary()
CVRecord = dict[str, str | float | tuple[float, ...]]


@dataclass(frozen=True, init=False, eq=False)
class TrainingPartition:
    _X: pd.DataFrame = field(repr=False, compare=False)
    _y: pd.Series = field(repr=False, compare=False)
    experiment: ExperimentSpec
    dataset_spec: DatasetSpec
    dataset_fingerprint: str
    configuration_fingerprint: str
    split_id: str
    provenance_id: str
    row_indices: tuple[int, ...]
    evaluation: EvaluationSpec
    data_digest: str

    def __init__(
        self,
        X: pd.DataFrame,
        y: pd.Series,
        experiment: ExperimentSpec,
        dataset_spec: DatasetSpec,
        dataset_fingerprint: str,
        configuration_fingerprint: str,
        split_id: str,
        provenance_id: str,
        row_indices: tuple[int, ...],
        evaluation: EvaluationSpec,
        *,
        _seal: object | None = None,
    ) -> None:
        if _seal is not _TRAINING_SEAL:
            raise TypeError("TrainingPartition instances are issued by prepare_experiment.")
        x_copy, y_copy = X.copy(deep=True), y.copy(deep=True)
        if tuple(x_copy.columns) != experiment.feature_columns:
            raise ValueError("Training feature order does not match the experiment schema.")
        if len(x_copy) != len(y_copy) or len(x_copy) != len(row_indices):
            raise ValueError("Training features, target, and row identities must align.")
        _validate_identity(dataset_fingerprint, "dataset")
        _validate_identity(configuration_fingerprint, "configuration")
        _validate_identity(split_id, "split")
        _validate_identity(provenance_id, "provenance")
        _validate_partition_data(x_copy, y_copy, experiment, dataset_spec)
        values = {
            "_X": x_copy,
            "_y": y_copy,
            "experiment": experiment,
            "dataset_spec": dataset_spec,
            "dataset_fingerprint": dataset_fingerprint,
            "configuration_fingerprint": configuration_fingerprint,
            "split_id": split_id,
            "provenance_id": provenance_id,
            "row_indices": tuple(row_indices),
            "evaluation": evaluation,
            "data_digest": _partition_digest(x_copy, y_copy),
        }
        for name, value in values.items():
            object.__setattr__(self, name, value)
        _ISSUED_TRAINING[self] = True

    @property
    def X(self) -> pd.DataFrame:
        return self._X.copy(deep=True)

    @property
    def y(self) -> pd.Series:
        return self._y.copy(deep=True)


@dataclass(frozen=True, init=False, eq=False)
class HoldoutPartition:
    _X: pd.DataFrame = field(repr=False, compare=False)
    _y: pd.Series = field(repr=False, compare=False)
    experiment_name: str
    feature_columns: tuple[str, ...]
    target_column: str
    experiment: ExperimentSpec
    dataset_spec: DatasetSpec
    dataset_fingerprint: str
    configuration_fingerprint: str
    split_id: str
    provenance_id: str
    row_indices: tuple[int, ...]
    data_digest: str

    def __init__(
        self,
        X: pd.DataFrame,
        y: pd.Series,
        experiment_name: str,
        experiment: ExperimentSpec,
        dataset_spec: DatasetSpec,
        feature_columns: tuple[str, ...],
        target_column: str,
        dataset_fingerprint: str,
        configuration_fingerprint: str,
        split_id: str,
        provenance_id: str,
        row_indices: tuple[int, ...],
        *,
        _seal: object | None = None,
    ) -> None:
        if _seal is not _HOLDOUT_SEAL:
            raise TypeError("HoldoutPartition instances are issued by prepare_experiment.")
        x_copy, y_copy = X.copy(deep=True), y.copy(deep=True)
        if (
            experiment.name != experiment_name
            or experiment.feature_columns != feature_columns
            or experiment.target_column != target_column
            or tuple(x_copy.columns) != feature_columns
        ):
            raise ValueError("Holdout feature order does not match the split schema.")
        if len(x_copy) != len(y_copy) or len(x_copy) != len(row_indices):
            raise ValueError("Holdout features, target, and row identities must align.")
        for value, label in (
            (dataset_fingerprint, "dataset"),
            (configuration_fingerprint, "configuration"),
            (split_id, "split"),
            (provenance_id, "provenance"),
        ):
            _validate_identity(value, label)
        _validate_partition_data(x_copy, y_copy, experiment, dataset_spec)
        values = {
            "_X": x_copy,
            "_y": y_copy,
            "experiment_name": experiment_name,
            "experiment": experiment,
            "dataset_spec": dataset_spec,
            "feature_columns": tuple(feature_columns),
            "target_column": target_column,
            "dataset_fingerprint": dataset_fingerprint,
            "configuration_fingerprint": configuration_fingerprint,
            "split_id": split_id,
            "provenance_id": provenance_id,
            "row_indices": tuple(row_indices),
            "data_digest": _partition_digest(x_copy, y_copy),
        }
        for name, value in values.items():
            object.__setattr__(self, name, value)
        _ISSUED_HOLDOUTS[self] = True

    @property
    def X(self) -> pd.DataFrame:
        return self._X.copy(deep=True)

    @property
    def y(self) -> pd.Series:
        return self._y.copy(deep=True)


@dataclass(frozen=True)
class DataSplit:
    training: TrainingPartition
    holdout: HoldoutPartition
    test_size: float
    random_seed: int
    configuration_fingerprint: str
    split_id: str
    provenance_id: str


@dataclass(frozen=True, init=False, eq=False)
class CVResults:
    experiment_name: str
    feature_columns: tuple[str, ...]
    dataset_fingerprint: str
    configuration_fingerprint: str
    split_id: str
    provenance_id: str
    candidate_models: tuple[str, ...]
    folds: int
    random_seed: int
    _records: tuple[CVRecord, ...] = field(repr=False)

    def __init__(
        self,
        experiment_name: str,
        feature_columns: tuple[str, ...],
        dataset_fingerprint: str,
        configuration_fingerprint: str,
        split_id: str,
        provenance_id: str,
        candidate_models: tuple[str, ...],
        folds: int,
        random_seed: int,
        records: tuple[CVRecord, ...],
        *,
        _seal: object | None = None,
    ) -> None:
        if _seal is not _CV_RESULTS_SEAL:
            raise TypeError("CVResults are created by cross_validate_training_data.")
        for value, label in (
            (dataset_fingerprint, "dataset"),
            (configuration_fingerprint, "configuration"),
            (split_id, "split"),
            (provenance_id, "provenance"),
        ):
            _validate_identity(value, label)
        for name, value in {
            "experiment_name": experiment_name,
            "feature_columns": tuple(feature_columns),
            "dataset_fingerprint": dataset_fingerprint,
            "configuration_fingerprint": configuration_fingerprint,
            "split_id": split_id,
            "provenance_id": provenance_id,
            "candidate_models": tuple(candidate_models),
            "folds": folds,
            "random_seed": random_seed,
            "_records": tuple(dict(row) for row in records),
        }.items():
            object.__setattr__(self, name, value)
        _ISSUED_CV_RESULTS[self] = True

    @property
    def records(self) -> tuple[CVRecord, ...]:
        return tuple(dict(record) for record in self._records)

    def to_frame(self) -> pd.DataFrame:
        return pd.DataFrame(self.records)


@dataclass(frozen=True, init=False, eq=False)
class FrozenModelSelection:
    model_name: str
    experiment_name: str
    feature_columns: tuple[str, ...]
    dataset_fingerprint: str
    configuration_fingerprint: str
    split_id: str
    provenance_id: str
    cv_metrics: Any
    selection_rule: str

    def __init__(
        self,
        model_name: str,
        experiment_name: str,
        feature_columns: tuple[str, ...],
        dataset_fingerprint: str,
        configuration_fingerprint: str,
        split_id: str,
        provenance_id: str,
        cv_metrics: dict[str, float],
        *,
        selection_rule: str = "lowest mean cross-validation MAE",
        _seal: object | None = None,
    ) -> None:
        if _seal is not _SELECTION_SEAL:
            raise TypeError("FrozenModelSelection is created by select_model.")
        values = {
            "model_name": model_name,
            "experiment_name": experiment_name,
            "feature_columns": tuple(feature_columns),
            "dataset_fingerprint": dataset_fingerprint,
            "configuration_fingerprint": configuration_fingerprint,
            "split_id": split_id,
            "provenance_id": provenance_id,
            "cv_metrics": MappingProxyType(dict(cv_metrics)),
            "selection_rule": selection_rule,
        }
        for name, value in values.items():
            object.__setattr__(self, name, value)
        _ISSUED_SELECTIONS[self] = True


@dataclass(frozen=True, init=False, eq=False)
class FittedSelection:
    model: Any = field(repr=False, compare=False)
    selection: FrozenModelSelection

    def __init__(
        self,
        model: Any,
        selection: FrozenModelSelection,
        *,
        _seal: object | None = None,
    ) -> None:
        if _seal is not _FITTED_SELECTION_SEAL:
            raise TypeError("FittedSelection is created by fit_selected_model.")
        object.__setattr__(self, "model", model)
        object.__setattr__(self, "selection", selection)
        _ISSUED_FITTED_SELECTIONS[self] = True


def _create_train_test_split(
    dataset: ValidatedDataset,
    evaluation: EvaluationSpec,
    configuration_fingerprint: str,
) -> DataSplit:
    """Private split factory; the public workflow supplies validated config/data."""
    from sklearn.model_selection import train_test_split

    _validate_identity(configuration_fingerprint, "configuration")
    dataset.revalidate()
    if not 0.0 < evaluation.test_size < 1.0:
        raise ValueError("Configured test_size must be between 0 and 1.")
    if evaluation.cross_validation_folds < 2:
        raise ValueError("Configured CV folds must be at least 2.")
    frame = dataset.frame
    spec = dataset.experiment
    X = frame.loc[:, list(spec.feature_columns)]
    y = frame.loc[:, spec.target_column]
    indices = frame.index.to_numpy()
    X_train, X_test, y_train, y_test, train_indices, test_indices = train_test_split(
        X,
        y,
        indices,
        test_size=evaluation.test_size,
        random_state=evaluation.random_seed,
        shuffle=True,
    )
    if evaluation.cross_validation_folds > len(X_train) // 2:
        raise ValueError(
            "Configured CV folds require at least two training rows per validation fold."
        )
    split_payload = json.dumps(
        {
            "dataset": dataset.fingerprint,
            "configuration": configuration_fingerprint,
            "experiment": spec.name,
            "features": spec.feature_columns,
            "target": spec.target_column,
            "test_size": evaluation.test_size,
            "split_seed": evaluation.random_seed,
            "cv_folds": evaluation.cross_validation_folds,
            "cv_seed": evaluation.cross_validation_seed,
            "candidates": evaluation.candidate_models,
            "train_indices": sorted(int(i) for i in train_indices),
            "test_indices": sorted(int(i) for i in test_indices),
        },
        sort_keys=True,
        separators=(",", ":"),
    ).encode()
    split_id = hashlib.sha256(split_payload).hexdigest()
    provenance_id = _provenance_id(
        configuration_fingerprint, dataset.fingerprint, spec.name, split_id
    )
    training = TrainingPartition(
        X_train,
        y_train,
        spec,
        dataset.dataset,
        dataset.fingerprint,
        configuration_fingerprint,
        split_id,
        provenance_id,
        tuple(int(i) for i in train_indices),
        evaluation,
        _seal=_TRAINING_SEAL,
    )
    holdout = HoldoutPartition(
        X_test,
        y_test,
        spec.name,
        spec,
        dataset.dataset,
        spec.feature_columns,
        spec.target_column,
        dataset.fingerprint,
        configuration_fingerprint,
        split_id,
        provenance_id,
        tuple(int(i) for i in test_indices),
        _seal=_HOLDOUT_SEAL,
    )
    return DataSplit(
        training,
        holdout,
        evaluation.test_size,
        evaluation.random_seed,
        configuration_fingerprint,
        split_id,
        provenance_id,
    )


def cross_validate_training_data(training: TrainingPartition) -> CVResults:
    """Run configured CV on workflow-issued training rows only."""
    import numpy as np
    from sklearn.model_selection import KFold, cross_validate

    _assert_training_partition(training)
    evaluation = training.evaluation
    models = build_candidate_models(training.experiment)
    unknown = sorted(set(evaluation.candidate_models) - set(SUPPORTED_MODELS))
    if unknown:
        raise ValueError(f"Unsupported configured candidate models: {unknown}")
    if not evaluation.candidate_models:
        raise ValueError("Configured candidate model list must not be empty.")
    if evaluation.cross_validation_folds > len(training.X) // 2:
        raise ValueError("Configured CV folds exceed the training partition capacity.")
    cv = KFold(
        n_splits=evaluation.cross_validation_folds,
        shuffle=True,
        random_state=evaluation.cross_validation_seed,
    )
    rows: list[CVRecord] = []
    for name in evaluation.candidate_models:
        scores = cross_validate(
            models[name],
            training.X,
            training.y,
            cv=cv,
            scoring=(
                "neg_mean_absolute_error",
                "neg_root_mean_squared_error",
                "r2",
            ),
            return_train_score=False,
            error_score="raise",
        )
        mae_folds = tuple(
            float(value) for value in -scores["test_neg_mean_absolute_error"]
        )
        rmse_folds = tuple(
            float(value) for value in -scores["test_neg_root_mean_squared_error"]
        )
        r2_folds = tuple(float(value) for value in scores["test_r2"])
        rows.append(
            {
                "model": name,
                "mae_fold_scores": mae_folds,
                "mae_mean": float(np.mean(mae_folds)),
                "mae_std": float(np.std(mae_folds)),
                "rmse_fold_scores": rmse_folds,
                "rmse_mean": float(np.mean(rmse_folds)),
                "rmse_std": float(np.std(rmse_folds)),
                "r2_fold_scores": r2_folds,
                "r2_mean": float(np.mean(r2_folds)),
                "r2_std": float(np.std(r2_folds)),
            }
        )
    rows.sort(key=lambda result: (float(result["mae_mean"]), str(result["model"])))
    return CVResults(
        training.experiment.name,
        training.experiment.feature_columns,
        training.dataset_fingerprint,
        training.configuration_fingerprint,
        training.split_id,
        training.provenance_id,
        evaluation.candidate_models,
        evaluation.cross_validation_folds,
        evaluation.cross_validation_seed,
        tuple(rows),
        _seal=_CV_RESULTS_SEAL,
    )


def select_model(
    cv_results: CVResults,
    training: TrainingPartition,
) -> FrozenModelSelection:
    """Freeze the lowest-mean-MAE candidate from matching configured training CV."""
    _assert_training_partition(training)
    _assert_cv_results_compatible(cv_results, training)
    if not cv_results.records:
        raise ValueError("Model selection requires non-empty training-CV results.")
    best = min(
        cv_results.records,
        key=lambda result: (float(result["mae_mean"]), str(result["model"])),
    )
    name = str(best["model"])
    if name not in training.evaluation.candidate_models:
        raise ValueError(f"CV results contain an unconfigured model: {name!r}.")
    return FrozenModelSelection(
        model_name=name,
        experiment_name=cv_results.experiment_name,
        feature_columns=cv_results.feature_columns,
        dataset_fingerprint=cv_results.dataset_fingerprint,
        configuration_fingerprint=cv_results.configuration_fingerprint,
        split_id=cv_results.split_id,
        provenance_id=cv_results.provenance_id,
        cv_metrics={
            metric: float(best[f"{metric}_mean"])
            for metric in ("mae", "rmse", "r2")
        },
        _seal=_SELECTION_SEAL,
    )


def fit_selected_model(
    training: TrainingPartition,
    selection: FrozenModelSelection,
) -> FittedSelection:
    """Fit the frozen CV choice on its matching training partition only."""
    _assert_training_partition(training)
    _assert_selection_compatible(selection, training)
    models = build_candidate_models(training.experiment)
    if selection.model_name not in training.evaluation.candidate_models:
        raise ValueError(f"Unsupported selected model {selection.model_name!r}.")
    model = models[selection.model_name]
    model.fit(training.X, training.y)
    return FittedSelection(model, selection, _seal=_FITTED_SELECTION_SEAL)


def assert_holdout_compatibility(
    fitted_selection: FittedSelection,
    holdout: HoldoutPartition,
) -> None:
    """Validate frozen selection, provenance, and holdout identities."""
    if (
        not isinstance(fitted_selection, FittedSelection)
        or fitted_selection not in _ISSUED_FITTED_SELECTIONS
    ):
        raise TypeError("Holdout evaluation requires a workflow-fitted selection.")
    if not isinstance(holdout, HoldoutPartition) or holdout not in _ISSUED_HOLDOUTS:
        raise TypeError("Holdout evaluation requires a workflow-issued HoldoutPartition.")
    selection = fitted_selection.selection
    if selection not in _ISSUED_SELECTIONS:
        raise TypeError("Holdout evaluation requires a frozen model selection.")
    if (
        selection.experiment_name != holdout.experiment_name
        or selection.feature_columns != holdout.feature_columns
        or selection.dataset_fingerprint != holdout.dataset_fingerprint
        or selection.configuration_fingerprint != holdout.configuration_fingerprint
        or selection.split_id != holdout.split_id
        or selection.provenance_id != holdout.provenance_id
    ):
        raise ValueError("Frozen model selection does not match this holdout.")
    if _partition_digest(holdout._X, holdout._y) != holdout.data_digest:
        raise ValueError("Holdout partition data changed after preparation.")
    _validate_partition_data(
        holdout._X,
        holdout._y,
        holdout.experiment,
        holdout.dataset_spec,
    )


def _assert_training_partition(training: TrainingPartition) -> None:
    if not isinstance(training, TrainingPartition) or training not in _ISSUED_TRAINING:
        raise TypeError("This operation accepts workflow-issued TrainingPartition data only.")
    expected_provenance = _provenance_id(
        training.configuration_fingerprint,
        training.dataset_fingerprint,
        training.experiment.name,
        training.split_id,
    )
    if training.provenance_id != expected_provenance:
        raise ValueError("Training partition provenance does not match its origin.")
    if _partition_digest(training._X, training._y) != training.data_digest:
        raise ValueError("Training partition data changed after preparation.")
    _validate_partition_data(
        training._X,
        training._y,
        training.experiment,
        training.dataset_spec,
    )


def _assert_cv_results_compatible(
    cv_results: CVResults,
    training: TrainingPartition,
) -> None:
    if not isinstance(cv_results, CVResults) or cv_results not in _ISSUED_CV_RESULTS:
        raise TypeError("Selection requires CVResults issued by training-only CV.")
    evaluation = training.evaluation
    if (
        cv_results.experiment_name != training.experiment.name
        or cv_results.feature_columns != training.experiment.feature_columns
        or cv_results.dataset_fingerprint != training.dataset_fingerprint
        or cv_results.configuration_fingerprint != training.configuration_fingerprint
        or cv_results.split_id != training.split_id
        or cv_results.provenance_id != training.provenance_id
        or cv_results.candidate_models != evaluation.candidate_models
        or cv_results.folds != evaluation.cross_validation_folds
        or cv_results.random_seed != evaluation.cross_validation_seed
    ):
        raise ValueError("CV results do not match this training partition/configuration.")


def _assert_selection_compatible(
    selection: FrozenModelSelection,
    training: TrainingPartition,
) -> None:
    if not isinstance(selection, FrozenModelSelection) or selection not in _ISSUED_SELECTIONS:
        raise TypeError("Model fitting requires a selection frozen from training CV.")
    if (
        selection.experiment_name != training.experiment.name
        or selection.feature_columns != training.experiment.feature_columns
        or selection.dataset_fingerprint != training.dataset_fingerprint
        or selection.configuration_fingerprint != training.configuration_fingerprint
        or selection.split_id != training.split_id
        or selection.provenance_id != training.provenance_id
    ):
        raise ValueError("Frozen selection does not match this training partition.")


def _provenance_id(
    config_fingerprint: str,
    dataset_fingerprint: str,
    experiment_name: str,
    split_id: str,
) -> str:
    payload = "\0".join(
        (config_fingerprint, dataset_fingerprint, experiment_name, split_id)
    ).encode("utf-8")
    return hashlib.sha256(payload).hexdigest()


def _validate_identity(value: str, label: str) -> None:
    if not isinstance(value, str) or not re.fullmatch(r"[0-9a-f]{64}", value):
        raise ValueError(f"{label} identity must be a SHA-256 hex digest.")


def _validate_partition_data(
    X: pd.DataFrame,
    y: pd.Series,
    experiment: ExperimentSpec,
    dataset: DatasetSpec,
) -> None:
    target_frame = X.assign(**{experiment.target_column: y.to_numpy()})
    validate_frame(
        target_frame,
        experiment.feature_columns,
        experiment.target_column,
        numeric_features=experiment.numeric_features,
        categorical_features=experiment.categorical_features,
        target_bounds=dataset.target_bounds,
        feature_bounds={
            name: bounds
            for name, bounds in dataset.feature_bounds.items()
            if name in experiment.numeric_features
        },
        categorical_values={
            name: categories
            for name, categories in dataset.categorical_values.items()
            if name in experiment.categorical_features
        },
        # Duplicate policy is enforced on the complete source schema before splitting.
        # Projected model rows can legitimately match after IDs/source are removed.
        reject_duplicate_rows=False,
    )


def _partition_digest(X: pd.DataFrame, y: pd.Series) -> str:
    payload = b"\0".join(
        (
            repr(tuple(X.columns)).encode("utf-8"),
            repr(tuple(str(dtype) for dtype in X.dtypes)).encode("utf-8"),
            pd.util.hash_pandas_object(X, index=True).to_numpy().tobytes(),
            pd.util.hash_pandas_object(y, index=True).to_numpy().tobytes(),
        )
    )
    return hashlib.sha256(payload).hexdigest()
