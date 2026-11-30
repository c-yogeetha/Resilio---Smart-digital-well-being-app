from pathlib import Path

from resilio_ml.config import load_project_config
from resilio_ml.preprocessing import build_preprocessor


CONFIG_PATH = Path(__file__).resolve().parents[1] / "configs" / "plan_a.yaml"


def test_preprocessor_declares_fold_fitted_numeric_and_categorical_steps() -> None:
    from sklearn.compose import ColumnTransformer
    from sklearn.pipeline import Pipeline
    from sklearn.preprocessing import OneHotEncoder, StandardScaler

    config = load_project_config(CONFIG_PATH)
    preprocessor = build_preprocessor(config.experiments["A"])

    assert isinstance(preprocessor, ColumnTransformer)
    steps = {
        name: (transformer, columns)
        for name, transformer, columns in preprocessor.transformers
    }
    numeric = steps["numeric"][0]
    categorical = steps["categorical"][0]
    assert isinstance(numeric, Pipeline)
    assert isinstance(numeric.named_steps["scaler"], StandardScaler)
    assert isinstance(categorical.named_steps["onehot"], OneHotEncoder)
    assert categorical.named_steps["onehot"].handle_unknown == "ignore"


def test_reduced_experiment_preprocessor_has_no_categorical_branch() -> None:
    config = load_project_config(CONFIG_PATH)
    preprocessor = build_preprocessor(config.experiments["B"])

    assert [name for name, _, _ in preprocessor.transformers] == ["numeric"]
