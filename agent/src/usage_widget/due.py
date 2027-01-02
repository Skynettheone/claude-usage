"""Decides whether the scheduled task, which ticks every minute, has anything to push."""

from __future__ import annotations

import hashlib
import json
from datetime import datetime, timedelta
from pathlib import Path

from . import config

# Just under 10 minutes, because a tick can come a moment early.
PUSH_EVERY = timedelta(minutes=9, seconds=30)


def accounts_path() -> Path:
    """Where cswap on Windows lists its accounts: names, emails and organizations, no logins. Only ever read."""
    return Path.home() / ".claude-swap-backup" / "sequence.json"


def accounts_mark(known: dict | None) -> dict | None:
    """Stands for the accounts cswap has now, without naming them. [known] when that can't be told."""
    path = accounts_path()
    try:
        mtime = path.stat().st_mtime_ns
        if known and known.get("mtime") == mtime:
            return known
        # cswap also saves this file when it only switches accounts, so the accounts themselves are compared.
        accounts = json.loads(path.read_bytes())["accounts"]
        rows = [[n, a.get("alias"), a.get("email"), a.get("organizationUuid")] for n, a in sorted(accounts.items())]
    except (OSError, ValueError, KeyError, TypeError, AttributeError):
        return known
    return {"mtime": mtime, "hash": hashlib.sha256(json.dumps(rows).encode()).hexdigest()}


def is_due(now: datetime) -> bool:
    """True 10 minutes after the last attempt, or as soon as an account was added, removed or changed."""
    status = config.read_status()
    try:
        since = now - datetime.fromisoformat(status["lastAttempt"])
    except (KeyError, TypeError, ValueError):
        return True
    if not timedelta(0) <= since < PUSH_EVERY:
        return True
    known = status.get("cswapAccounts")
    mark = accounts_mark(known)
    if mark == known:
        return False
    if known and mark["hash"] == known.get("hash"):
        config.write_status(cswapAccounts=mark)
        return False
    return True
