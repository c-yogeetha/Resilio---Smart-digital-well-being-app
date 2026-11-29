#!/usr/bin/env python3
"""Prepare auditable Resilio ML handoff data from the selected Kaggle CSV."""

from __future__ import annotations

import argparse
import hashlib
from pathlib import Path

import pandas as pd

EXPECTED_COLUMNS = [
    "user_id", "age", "gender", "occupation",
    "daily_screen_time_hours", "phone_usage_before_sleep_minutes",
    "sleep_duration_hours", "sleep_quality_score", "stress_level",
    "caffeine_intake_cups", "physical_activity_minutes",
    "notifications_received_per_day", "mental_fatigue_score",
]

NUMERIC_RANGES = {
    "age": (18, 100),
    "daily_screen_time_hours": (0, 24),
    "phone_usage_before_sleep_minutes": (0, 1440),
    "sleep_duration_hours": (1, 24),
    "sleep_quality_score": (1, 10),
    "stress_level": (1, 10),
    "caffeine_intake_cups": (0, 50),
    "physical_activity_minutes": (0, 1440),
    "notifications_received_per_day": (0, 10000),
    "mental_fatigue_score": (1, 10),
}

MODEL_COLUMNS = [
    "age", "gender", "screen_time_hrs", "sleep_hrs",
    "activity_min_day", "stress_level", "source",
]


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def allocate_quotas(counts: pd.Series, total: int) -> dict[str, int]:
    exact = counts / counts.sum() * total
    quotas = exact.astype(int).to_dict()
    remainder = total - sum(quotas.values())
    fractions = (exact - exact.astype(int)).sort_values(ascending=False)
    for group in fractions.index[:remainder]:
        quotas[group] += 1

    # Respect group capacities, then redistribute any remainder.
    for group, count in counts.items():
        quotas[group] = min(quotas[group], int(count))
    deficit = total - sum(quotas.values())
    while deficit:
        capacity = {g: int(counts[g]) - quotas[g] for g in counts.index}
        available = sorted(
            (g for g, cap in capacity.items() if cap > 0),
            key=lambda g: capacity[g],
            reverse=True,
        )
        if not available:
            raise ValueError("Not enough clean records for the requested sample.")
        for group in available:
            if deficit == 0:
                break
            quotas[group] += 1
            deficit -= 1
    return quotas


def clean_source(raw_path: Path) -> tuple[pd.DataFrame, dict]:
    raw = pd.read_csv(raw_path)
    missing_columns = [c for c in EXPECTED_COLUMNS if c not in raw.columns]
    if missing_columns:
        raise ValueError(
            f"Source schema mismatch. Missing: {missing_columns}; "
            f"found: {raw.columns.tolist()}"
        )

    raw_rows = len(raw)
    raw_columns = len(raw.columns)
    raw_missing = int(raw[EXPECTED_COLUMNS].isna().sum().sum())
    numeric_cols = list(NUMERIC_RANGES)
    for col in numeric_cols:
        raw[col] = pd.to_numeric(raw[col], errors="coerce")

    raw["gender"] = raw["gender"].astype("string").str.strip()
    raw["occupation"] = raw["occupation"].astype("string").str.strip()

    exact_duplicates_without_id = int(
        raw.duplicated(subset=[c for c in EXPECTED_COLUMNS if c != "user_id"]).sum()
    )
    duplicate_ids = int(raw["user_id"].duplicated().sum())

    required = [
        "user_id", "age", "gender", "occupation",
        "daily_screen_time_hours", "sleep_duration_hours",
        "physical_activity_minutes", "stress_level",
    ]
    missing_required_mask = raw[required].isna().any(axis=1)

    range_valid = pd.Series(True, index=raw.index)
    for col, (low, high) in NUMERIC_RANGES.items():
        range_valid &= raw[col].between(low, high)

    valid = (~missing_required_mask) & range_valid
    invalid_removed = int((~valid).sum())
    cleaned = raw.loc[valid].copy()
    cleaned = cleaned.drop_duplicates(
        subset=[c for c in EXPECTED_COLUMNS if c != "user_id"]
    ).copy()

    # Enforce unique source IDs; IDs are retained only in the audit copy.
    cleaned = cleaned.drop_duplicates(subset=["user_id"], keep="first")

    stats = {
        "raw_rows": raw_rows,
        "raw_columns": raw_columns,
        "missing_cells": raw_missing,
        "exact_duplicate_records_ignoring_user_id": exact_duplicates_without_id,
        "duplicate_user_ids": duplicate_ids,
        "rows_removed_for_missing_or_invalid_values": invalid_removed,
        "clean_rows": len(cleaned),
        "clean_columns": len(cleaned.columns),
        "numeric_ranges": {
            col: (float(cleaned[col].min()), float(cleaned[col].max()))
            for col in NUMERIC_RANGES
        },
        "gender_counts": cleaned["gender"].value_counts().to_dict(),
        "occupation_counts": cleaned["occupation"].value_counts().to_dict(),
    }
    return cleaned, stats


def make_model_frame(frame: pd.DataFrame) -> pd.DataFrame:
    model = pd.DataFrame({
        "age": frame["age"].astype(float),
        "gender": frame["gender"].astype(str),
        "screen_time_hrs": frame["daily_screen_time_hours"].astype(float),
        "sleep_hrs": frame["sleep_duration_hours"].astype(float),
        "activity_min_day": frame["physical_activity_minutes"].astype(float),
        "stress_level": frame["stress_level"].astype(float),
        "source": "kaggle_synthetic_jayjoshi",
    })
    return model[MODEL_COLUMNS]


def occupation_sample(frame: pd.DataFrame, n: int, seed: int) -> pd.DataFrame:
    if n > len(frame):
        raise ValueError(f"Requested {n} rows but only {len(frame)} clean rows exist.")
    counts = frame["occupation"].value_counts()
    quotas = allocate_quotas(counts, n)
    selected = []
    for occupation, count in quotas.items():
        group = frame.loc[frame["occupation"] == occupation]
        selected.append(group.sample(n=count, random_state=seed))
    return (
        pd.concat(selected, ignore_index=True)
        .sample(frac=1, random_state=seed)
        .reset_index(drop=True)
    )


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", required=True, help="Original Kaggle CSV")
    parser.add_argument("--out", required=True, help="Output directory")
    parser.add_argument("--sample-size", type=int, default=500)
    parser.add_argument("--seed", type=int, default=42)
    args = parser.parse_args()

    source_path = Path(args.input)
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    if not source_path.is_file():
        raise FileNotFoundError(source_path)

    cleaned, stats = clean_source(source_path)
    full_model = make_model_frame(cleaned)
    sample = occupation_sample(cleaned, args.sample_size, args.seed)
    sample_model = make_model_frame(sample)

    full_clean_path = out_dir / "kaggle_cleaned_full.csv"
    full_model_path = out_dir / "kaggle_model_train_full.csv"
    sample_model_path = out_dir / f"kaggle_model_dev_{args.sample_size}.csv"
    cleaned.to_csv(full_clean_path, index=False)
    full_model.to_csv(full_model_path, index=False)
    sample_model.to_csv(sample_model_path, index=False)

    lines = [
        "RESILIO — KAGGLE DATA QUALITY AND PREPARATION REPORT",
        "=" * 58,
        f"Input file: {source_path.name}",
        f"Input SHA-256: {sha256(source_path)}",
        f"Raw rows: {stats['raw_rows']}",
        f"Raw columns: {stats['raw_columns']}",
        f"Missing cells in source columns: {stats['missing_cells']}",
        f"Exact duplicate records (ignoring user_id): {stats['exact_duplicate_records_ignoring_user_id']}",
        f"Duplicate user_id values: {stats['duplicate_user_ids']}",
        f"Rows removed for missing/invalid values: {stats['rows_removed_for_missing_or_invalid_values']}",
        f"Clean rows retained: {stats['clean_rows']}",
        "",
        "NUMERIC RANGE CHECKS (MIN TO MAX AFTER CLEANING)",
    ]
    for col, bounds in stats["numeric_ranges"].items():
        lines.append(f"{col}: {bounds[0]} to {bounds[1]}")
    lines += [
        "",
        "CATEGORY COUNTS",
        "Gender:",
    ]
    lines.extend(f"  {key}: {value}" for key, value in stats["gender_counts"].items())
    lines.append("Occupation:")
    lines.extend(f"  {key}: {value}" for key, value in stats["occupation_counts"].items())
    lines += [
        "",
        "MODEL TABLE",
        "- Target (y): stress_level (continuous score, 1–10).",
        "- Predictors (X): age, gender, screen_time_hrs, sleep_hrs, activity_min_day.",
        "- source is provenance metadata only; do not use it as a predictor.",
        "- user_id is not included in the model table.",
        "- Exclude mental_fatigue_score, derived flags/categories, and identifiers.",
        "- The 500-row file is a deterministic occupation-proportional subset for quick development.",
        "- The full model table contains every retained Kaggle record and should be preferred for training. Verify each candidate predictor is available from the Android app before integration.",
        "",
        "CAVEATS",
        "- The source dataset is described as 15,000 synthetic observations in an independent project.",
        "- Treat it as synthetic development data, not real participants or clinical evidence.",
        "- Do not claim that screen time causes stress or that the model diagnoses mental-health conditions.",
        "- Kaggle phone_usage_before_sleep_minutes is not equivalent to phone use after 11 PM.",
        "- Kaggle sleep_quality_score uses a 1–10 scale; the primary survey's sleep_quality uses 1–5.",
        "- Fit imputers, encoders, scalers and feature selection on training folds only.",
        "- Use a held-out test set; compare with DummyRegressor(strategy='mean').",
        "- Report MAE, RMSE and R² for regression, and disclose the synthetic-data limitation.",
        "",
        "OUTPUTS",
        f"- {full_clean_path.name}: cleaned source columns, retaining user_id only for audit/traceability.",
        f"- {full_model_path.name}: all clean records, candidate predictor columns + target + source metadata.",
        f"- {sample_model_path.name}: smaller deterministic subset for quick tests.",
    ]
    report_path = out_dir / "data_quality_report.txt"
    report_path.write_text("\n".join(lines) + "\n", encoding="utf-8")

    print("\n".join(lines))
    print("\nCreated:")
    print(full_clean_path)
    print(full_model_path)
    print(sample_model_path)
    print(report_path)


if __name__ == "__main__":
    main()
