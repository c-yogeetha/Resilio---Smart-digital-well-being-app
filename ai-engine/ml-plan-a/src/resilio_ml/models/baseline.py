"""Candidate regression estimators wrapped with fold-local preprocessing."""

from resilio_ml.preprocessing import build_preprocessor
from resilio_ml.schema import ExperimentSpec, SUPPORTED_MODELS


def build_candidate_models(spec: ExperimentSpec) -> dict[str, object]:
    """Build fresh, unfitted model pipelines for a feature specification."""
    from sklearn.dummy import DummyRegressor
    from sklearn.linear_model import LinearRegression, Ridge
    from sklearn.pipeline import Pipeline

    estimators = {
        "mean": DummyRegressor(strategy="mean"),
        "linear": LinearRegression(),
        "ridge": Ridge(alpha=1.0),
    }
    return {
        name: Pipeline(
            steps=[
                ("preprocessing", build_preprocessor(spec)),
                ("regressor", estimator),
            ]
        )
        for name, estimator in estimators.items()
    }
