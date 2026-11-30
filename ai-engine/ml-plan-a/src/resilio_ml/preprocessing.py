"""Train-fold-fitted transformations for numeric and categorical features."""

from resilio_ml.schema import ExperimentSpec

PREPROCESSING_IDENTITY = (
    "column-transformer-v1:standard-scaler+onehot-ignore:reject-missing"
)


def build_preprocessor(spec: ExperimentSpec):
    """Create, but do not fit, a preprocessing transformer."""
    from sklearn.compose import ColumnTransformer
    from sklearn.pipeline import Pipeline
    from sklearn.preprocessing import OneHotEncoder, StandardScaler

    transformers = []
    if spec.numeric_features:
        numeric_pipeline = Pipeline(
            steps=[
                ("scaler", StandardScaler()),
            ]
        )
        transformers.append(
            ("numeric", numeric_pipeline, list(spec.numeric_features))
        )
    if spec.categorical_features:
        categorical_pipeline = Pipeline(
            steps=[
                ("onehot", OneHotEncoder(handle_unknown="ignore")),
            ]
        )
        transformers.append(
            ("categorical", categorical_pipeline, list(spec.categorical_features))
        )
    if not transformers:
        raise ValueError("At least one feature is required for preprocessing.")
    return ColumnTransformer(transformers=transformers, remainder="drop")
