from pathlib import Path

import numpy as np
import pandas as pd
import pytest
import yaml

from resilio_ml.config import load_project_config
from resilio_ml.evaluation import evaluate_holdout
from resilio_ml.models.train import (
    CVResults,
    TrainingPartition,
    cross_validate_training_data,
    fit_selected_model,
    select_model,
)
from resilio_ml.workflow import prepare_experiment


CONFIG_PATH = Path(__file__).resolve().parents[1] / "configs" / "plan_a.yaml"


def small_prepared_experiment(
    tmp_path,
    *,
    suffix="first",
    cv_seed=42,
    cv_folds=5,
    candidate_models=None,
):
    count = 30
    frame = pd.DataFrame(
        {
            "age": [18 + i % 42 for i in range(count)],
            "gender": ["Female", "Male", "Other"] * 10,
            "screen_time_hrs": [1.0 + i % 10 for i in range(count)],
            "sleep_hrs": [4.0 + i % 6 for i in range(count)],
            "activity_min_day": [i % 120 for i in range(count)],
            "stress_level": [1.0 + (i % 10) for i in range(count)],
            "source": ["fixture"] * count,
        }
    )
    csv_path = tmp_path / f"{suffix}.csv"
    frame.to_csv(csv_path, index=False)
    config = yaml.safe_load(CONFIG_PATH.read_text(encoding="utf-8"))
    config["dataset"]["path"] = str(csv_path)
    config["dataset"]["expected_rows"] = count
    config["evaluation"]["cross_validation_seed"] = cv_seed
    config["evaluation"]["cross_validation_folds"] = cv_folds
    if candidate_models is not None:
        config["evaluation"]["candidate_models"] = candidate_models
    config_path = tmp_path / f"{suffix}.yaml"
    config_path.write_text(yaml.safe_dump(config), encoding="utf-8")
    return prepare_experiment(config_path, "A")


def test_workflow_split_is_reproducible_and_target_stays_separate(tmp_path) -> None:
    first = small_prepared_experiment(tmp_path, suffix="repeat")
    second = prepare_experiment(first.config.dataset.path.parent / "repeat.yaml", "A")

    assert len(first.split.training.X) == 24
    assert len(first.split.holdout.X) == 6
    assert set(first.split.training.row_indices).isdisjoint(
        first.split.holdout.row_indices
    )
    assert first.split.training.X.equals(second.split.training.X)
    assert first.split.holdout.X.equals(second.split.holdout.X)
    assert "stress_level" not in first.split.training.X.columns


def test_real_sklearn_cv_and_pipeline_fit_use_only_small_fixture(tmp_path) -> None:
    prepared = small_prepared_experiment(tmp_path)
    training = prepared.split.training
    results = cross_validate_training_data(training)

    assert tuple(results.candidate_models) == prepared.config.evaluation.candidate_models
    assert results.folds == prepared.config.evaluation.cross_validation_folds
    assert results.random_seed == prepared.config.evaluation.cross_validation_seed
    assert results.configuration_fingerprint == prepared.config.fingerprint
    assert {row["model"] for row in results.records} == set(
        prepared.config.evaluation.candidate_models
    )
    assert all(np.isfinite(row["mae_mean"]) for row in results.records)
    for row in results.records:
        assert len(row["mae_fold_scores"]) == results.folds
        assert len(row["rmse_fold_scores"]) == results.folds
        assert len(row["r2_fold_scores"]) == results.folds
        assert row["mae_mean"] == pytest.approx(np.mean(row["mae_fold_scores"]))
        assert row["rmse_mean"] == pytest.approx(np.mean(row["rmse_fold_scores"]))
        assert row["r2_mean"] == pytest.approx(np.mean(row["r2_fold_scores"]))
    selection = select_model(results, training)
    fitted = fit_selected_model(training, selection)

    preprocessor = fitted.model.named_steps["preprocessing"]
    assert preprocessor.named_transformers_["numeric"].named_steps["scaler"].mean_.size == 4
    assert list(
        preprocessor.named_transformers_["categorical"]
        .named_steps["onehot"]
        .categories_[0]
    ) == ["Female", "Male", "Other"]


def test_holdout_cannot_be_passed_or_rewrapped_as_cv_training(tmp_path) -> None:
    prepared = small_prepared_experiment(tmp_path)
    training = prepared.split.training
    holdout = prepared.split.holdout

    with pytest.raises(TypeError, match="workflow-issued TrainingPartition"):
        cross_validate_training_data(holdout)
    with pytest.raises(TypeError, match="workflow-issued TrainingPartition"):
        cross_validate_training_data(prepared.split)
    with pytest.raises(TypeError, match="issued by prepare_experiment"):
        TrainingPartition(
            holdout.X,
            holdout.y,
            training.experiment,
            training.dataset_spec,
            holdout.dataset_fingerprint,
            holdout.configuration_fingerprint,
            holdout.split_id,
            holdout.provenance_id,
            holdout.row_indices,
            training.evaluation,
        )
    assert not hasattr(holdout, "_seal")


def test_training_partition_rejects_internal_data_mutation(tmp_path) -> None:
    prepared = small_prepared_experiment(tmp_path)
    training = prepared.split.training
    training._X.iloc[0, 0] = 999.0

    with pytest.raises(ValueError, match="data changed"):
        cross_validate_training_data(training)


def test_cv_settings_cannot_be_overridden_and_results_are_partition_bound(
    tmp_path,
) -> None:
    prepared = small_prepared_experiment(tmp_path, suffix="settings-a")
    other = small_prepared_experiment(
        tmp_path,
        suffix="settings-b",
        cv_seed=7,
        cv_folds=3,
        candidate_models=["mean"],
    )
    results = cross_validate_training_data(prepared.split.training)

    with pytest.raises(TypeError):
        cross_validate_training_data(
            prepared.split.training,
            model_names=("mean",),
            folds=2,
            random_seed=1,
        )
    with pytest.raises(ValueError, match="do not match"):
        select_model(results, other.split.training)
    with pytest.raises(TypeError, match="created by cross_validate_training_data"):
        CVResults("A", (), "a" * 64, "b" * 64, "c" * 64, "d" * 64, (), 2, 1, ())


def test_training_selection_cannot_be_fitted_on_another_preparation(tmp_path) -> None:
    prepared = small_prepared_experiment(tmp_path, suffix="fit-a")
    other = small_prepared_experiment(tmp_path, suffix="fit-b", cv_seed=3)
    results = cross_validate_training_data(prepared.split.training)
    selection = select_model(results, prepared.split.training)

    with pytest.raises(ValueError, match="does not match"):
        fit_selected_model(other.split.training, selection)


def test_holdout_evaluator_rejects_mismatched_selection_before_prediction(
    tmp_path,
) -> None:
    prepared = small_prepared_experiment(tmp_path, suffix="eval-a")
    other = small_prepared_experiment(tmp_path, suffix="eval-b", cv_seed=11)
    results = cross_validate_training_data(prepared.split.training)
    selection = select_model(results, prepared.split.training)
    fitted = fit_selected_model(prepared.split.training, selection)

    with pytest.raises(ValueError, match="does not match this holdout"):
        evaluate_holdout(fitted, other.split.holdout)
