import json
from pathlib import Path
from typing import Any

import pytest
from jsonschema import Draft202012Validator

REPO_ROOT = Path(__file__).resolve().parents[2]
SCHEMA_DIR = REPO_ROOT / "shared" / "schemas"
FIXTURE_DIR = Path(__file__).resolve().parent / "fixtures"

CONTRACTS = [
    "opportunity",
    "filters",
    "valuation-explanation",
    "item-history",
    "ws-envelope",
]


def _load(path: Path) -> dict[str, Any]:
    with path.open(encoding="utf-8") as handle:
        data: dict[str, Any] = json.load(handle)
    return data


@pytest.mark.parametrize("name", CONTRACTS)
def test_schema_is_valid_draft_2020_12(name: str) -> None:
    Draft202012Validator.check_schema(_load(SCHEMA_DIR / f"{name}.json"))


@pytest.mark.parametrize("name", CONTRACTS)
def test_fixture_matches_schema(name: str) -> None:
    schema = _load(SCHEMA_DIR / f"{name}.json")
    fixture = _load(FIXTURE_DIR / f"{name}.json")

    errors = sorted(Draft202012Validator(schema).iter_errors(fixture), key=str)
    assert not errors, "\n".join(f"{error.json_path}: {error.message}" for error in errors)
