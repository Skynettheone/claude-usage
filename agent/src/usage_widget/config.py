"""Where the agent keeps its settings, keys and last-push status."""

from __future__ import annotations

import json
import os
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Literal

import keyring

SERVICE = "usage-widget"
KeyName = Literal["laptop", "phone", "enc"]


@dataclass(frozen=True)
class Config:
    worker_url: str


def data_dir() -> Path:
    base = os.environ.get("LOCALAPPDATA") or str(Path.home() / ".local" / "share")
    return Path(base) / "usage-widget"


def config_path() -> Path:
    return data_dir() / "config.json"


def status_path() -> Path:
    return data_dir() / "status.json"


def _write_json(path: Path, data: dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(".tmp")
    tmp.write_text(json.dumps(data, indent=2), encoding="utf-8")
    os.replace(tmp, path)


def _read_json(path: Path) -> dict | None:
    try:
        data = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return None
    return data if isinstance(data, dict) else None


def load_config() -> Config | None:
    data = _read_json(config_path())
    url = data.get("worker_url") if data else None
    return Config(worker_url=url) if isinstance(url, str) and url else None


def save_config(cfg: Config) -> None:
    _write_json(config_path(), asdict(cfg))


# Keys live in Windows Credential Manager (via keyring), never in a file.
def get_key(name: KeyName) -> str | None:
    return keyring.get_password(SERVICE, name)


def set_key(name: KeyName, value: str) -> None:
    keyring.set_password(SERVICE, name, value)


def read_status() -> dict:
    return _read_json(status_path()) or {"lastAttempt": None, "lastSuccess": None, "lastError": None}


def write_status(**changes) -> dict:
    status = read_status() | changes
    _write_json(status_path(), status)
    return status
