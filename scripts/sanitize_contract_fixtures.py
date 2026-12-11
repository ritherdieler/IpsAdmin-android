#!/usr/bin/env python3
"""Turns raw staging responses into fixtures that are safe to commit.

Keeps the shape (keys, types, nulls, enums, dates, ids, amounts) and replaces everything that
could identify a person or grant access: free text, digit strings (DNI, phones), coordinates,
URLs and tokens. Lists are cut to a few items that together show every field filled in.
"""
import json
import re
import sys
from pathlib import Path

MAX_ITEMS = 4
ENUM = re.compile(r"^[A-Z][A-Z0-9_]*$")
DATE = re.compile(r"^\d{4}-\d{2}-\d{2}([T ]\d{2}:\d{2}(:\d{2}(\.\d+)?)?(Z|[+-]\d{2}:?\d{2})?)?$")
TIME = re.compile(r"^\d{2}:\d{2}(:\d{2})?$")
# Free-text values that are product vocabulary, not personal data: kept so the fixtures stay realistic.
KEEP_KEYS = {"category", "priority", "versionname", "origin", "preferredslot"}
COORD = re.compile(r"(^|_)(lat|lng|lon|latitude|longitude)$", re.I)


def clean_string(key: str, value: str) -> str:
    low = key.lower()
    if "token" in low or low == "password":
        return f"test-{key}"
    if value == "" or low in KEEP_KEYS or ENUM.match(value) or DATE.match(value) or TIME.match(value):
        return value
    if low == "email":
        return "user@example.com"
    if low == "ip" or low.endswith("ipaddress"):
        return "10.0.0.1"
    if "url" in low or value.startswith(("http://", "https://")):
        return "https://example.com/" + low
    if value.isdigit():
        return "9" + "0" * (len(value) - 1)
    if COORD.search(key):
        return "-11.1"
    return f"texto {key}"


def filled(item) -> frozenset:
    return frozenset(k for k, v in item.items() if v is not None) if isinstance(item, dict) else frozenset()


def pick(items: list) -> list:
    """A few items that together show every field non-null at least once, plus the first item."""
    picked, covered = [], set()
    for item in items:
        if len(picked) >= MAX_ITEMS:
            break
        if not picked or filled(item) - covered:
            picked.append(item)
            covered |= filled(item)
    return picked


def clean(value, key=""):
    if isinstance(value, dict):
        return {k: clean(v, k) for k, v in value.items()}
    if isinstance(value, list):
        return [clean(item, key) for item in pick(value)]
    if isinstance(value, str):
        return clean_string(key, value)
    if isinstance(value, float) and COORD.search(key):
        return -11.1 if "lat" in key.lower() else -77.6
    return value


def main(raw_dir: str, out_dir: str) -> None:
    out = Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    for raw in sorted(Path(raw_dir).glob("*.json")):
        if raw.name.startswith("_"):  # lookups the recorder needs, not fixtures
            continue
        if raw.name == "http_status.json":  # written by the recorder, nothing to clean
            (out / raw.name).write_text(raw.read_text(encoding="utf-8"), encoding="utf-8")
            continue
        text = raw.read_text(encoding="utf-8")
        try:
            data = clean(json.loads(text)) if text.strip() else None
        except json.JSONDecodeError:
            data = {"nonJsonBody": True}
        target = out / raw.name
        target.write_text("" if data is None else json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print(f"{raw.name}: {len(text)} bytes raw -> {target.stat().st_size} bytes")


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
