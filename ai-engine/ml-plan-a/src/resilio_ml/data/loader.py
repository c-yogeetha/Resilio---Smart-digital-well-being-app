"""Read a CSV dataset without modifying or copying its source file."""

import hashlib
import io
from pathlib import Path

import pandas as pd


def load_dataset(path: str | Path) -> pd.DataFrame:
    """Load a CSV into a DataFrame, raising an explicit error for bad paths."""
    csv_path = Path(path).expanduser()
    if not csv_path.is_file():
        raise FileNotFoundError(f"Dataset file does not exist: {csv_path}")
    try:
        return pd.read_csv(csv_path)
    except (OSError, UnicodeError, pd.errors.ParserError) as exc:
        raise ValueError(f"Could not read dataset CSV {csv_path}: {exc}") from exc


def load_dataset_snapshot(path: str | Path) -> tuple[pd.DataFrame, str]:
    """Read one byte snapshot and return its frame and SHA-256 fingerprint."""
    csv_path = Path(path).expanduser()
    if not csv_path.is_file():
        raise FileNotFoundError(f"Dataset file does not exist: {csv_path}")
    try:
        content = csv_path.read_bytes()
        frame = pd.read_csv(io.BytesIO(content))
    except (OSError, UnicodeError, pd.errors.ParserError) as exc:
        raise ValueError(f"Could not read dataset CSV {csv_path}: {exc}") from exc
    return frame, hashlib.sha256(content).hexdigest()
