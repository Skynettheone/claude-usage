"""Turns a cswap list payload into the Worker's PushBody: only the agreed fields."""

from __future__ import annotations

from datetime import datetime, timezone

PACE_KEYS = ("expectedPct", "projectedExhaustionAt", "willLastToReset")


def iso(value) -> str | None:
    """Any ISO 8601 time as UTC to the second with Z, or None when unreadable."""
    if isinstance(value, datetime):
        dt = value
    elif isinstance(value, str) and value:
        try:
            dt = datetime.fromisoformat(value.replace("Z", "+00:00"))
        except ValueError:
            return None
    else:
        return None
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def _number(value) -> float | None:
    if isinstance(value, bool) or not isinstance(value, (int, float)):
        return None
    if value != value or value in (float("inf"), float("-inf")):
        return None
    return float(value)


def _limit(window, weekly: bool) -> dict | None:
    if not isinstance(window, dict):
        return None
    pct = _number(window.get("pct"))
    if pct is None:
        return None
    out: dict = {"pct": min(100.0, max(0.0, pct)), "resetsAt": iso(window.get("resetsAt"))}
    if weekly:
        expected = _number(window.get("expectedPct"))
        if expected is not None:
            out["expectedPct"] = expected
        if "projectedExhaustionAt" in window:
            out["projectedExhaustionAt"] = iso(window["projectedExhaustionAt"])
        if isinstance(window.get("willLastToReset"), bool):
            out["willLastToReset"] = window["willLastToReset"]
    return out


def _fable(usage: dict) -> dict | None:
    for window in usage.get("scoped") or []:
        if isinstance(window, dict) and window.get("name") == "Fable":
            return _limit(window, weekly=True)
    return None


def _record(row: dict) -> dict | None:
    email = row.get("email") if isinstance(row.get("email"), str) else ""
    alias = row.get("alias") if isinstance(row.get("alias"), str) and row.get("alias").strip() else email
    if not alias:
        return None

    usage, fetched = row.get("usage"), row.get("usageFetchedAt")
    if not isinstance(usage, dict):
        usage, fetched = row.get("lastGoodUsage"), row.get("lastGoodFetchedAt")
    if isinstance(usage, dict):
        limits = {
            "fiveHour": _limit(usage.get("fiveHour"), weekly=False),
            "sevenDay": _limit(usage.get("sevenDay"), weekly=True),
            "fable": _fable(usage),
        }
    else:
        limits, fetched = {"fiveHour": None, "sevenDay": None, "fable": None}, None

    plan = row.get("plan")
    label = plan.get("label") if isinstance(plan, dict) else None
    return {
        "alias": alias[:64],
        "email": email[:254],
        "plan": label if isinstance(label, str) and label else None,
        "fetchedAt": iso(fetched),
        "loginExpiresAt": iso(row.get("loginExpiresAt")),
        "usableAt": iso(row.get("usableAt")),
        "limits": limits,
    }


def sanitize(payload: dict, now: datetime) -> dict:
    """PushBody for the Worker. Rows with neither alias nor email are skipped;
    a repeated alias gets ` #<number>` so the Worker never sees duplicates."""
    accounts: list[dict] = []
    seen: set[str] = set()
    for i, row in enumerate(payload.get("accounts") or []):
        if not isinstance(row, dict):
            continue
        rec = _record(row)
        if rec is None:
            continue
        if rec["alias"] in seen:
            number = row.get("number") if isinstance(row.get("number"), int) else i + 1
            rec["alias"] = f"{rec['alias'][:56]} #{number}"
        seen.add(rec["alias"])
        accounts.append(rec)
    return {"schemaVersion": 1, "fetchedAt": iso(now), "accounts": accounts}
