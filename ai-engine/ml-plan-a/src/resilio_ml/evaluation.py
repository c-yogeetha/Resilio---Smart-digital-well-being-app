"""Regression metrics and the explicit, post-selection holdout evaluation API."""

import math
from collections.abc import Sequence

import numpy as np

from resilio_ml.models.train import (
    FittedSelection,
    HoldoutPartition,
    assert_holdout_compatibility,
)


def regression_metrics(
    y_true: Sequence[float],
    y_pred: Sequence[float],
) -> dict[str, float]:
    """Calculate MAE, RMSE, and R² without fitting a model."""
    actual = np.asarray(y_true, dtype=float)
    predicted = np.asarray(y_pred, dtype=float)
    if actual.ndim != 1 or predicted.ndim != 1:
        raise ValueError("y_true and y_pred must be one-dimensional.")
    if actual.size == 0 or actual.size != predicted.size:
        raise ValueError("y_true and y_pred must have the same non-zero length.")
    if not np.isfinite(actual).all() or not np.isfinite(predicted).all():
        raise ValueError("Metric inputs must contain only finite values.")

    errors = actual - predicted
    total_sum_squares = float(np.sum((actual - np.mean(actual)) ** 2))
    residual_sum_squares = float(np.sum(errors**2))
    if total_sum_squares == 0.0:
        r2 = 1.0 if residual_sum_squares == 0.0 else 0.0
    else:
        r2 = 1.0 - residual_sum_squares / total_sum_squares
    return {
        "mae": float(np.mean(np.abs(errors))),
        "rmse": math.sqrt(float(np.mean(errors**2))),
        "r2": r2,
    }


def evaluate_holdout(
    fitted_selection: FittedSelection,
    holdout: HoldoutPartition,
) -> dict[str, float]:
    """Evaluate a frozen training-CV selection on its matching holdout partition."""
    assert_holdout_compatibility(fitted_selection, holdout)
    predictions = fitted_selection.model.predict(holdout.X)
    return regression_metrics(holdout.y, predictions)
