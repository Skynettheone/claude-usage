import json
from datetime import datetime, timezone
from pathlib import Path

from usage_widget.sanitize import sanitize

FIX = Path(__file__).parent / "fixtures"
NOW = datetime(2026, 12, 21, 5, 2, 0, tzinfo=timezone.utc)
RECORD_KEYS = {"alias", "email", "plan", "fetchedAt", "loginExpiresAt", "usableAt", "limits"}


def load(name="list-4.json"):
    return json.loads((FIX / name).read_text(encoding="utf-8"))


def by_email(body):
    return {a["email"]: a for a in body["accounts"]}


def test_four_accounts_with_only_contract_fields():
    body = sanitize(load(), NOW)
    assert body["schemaVersion"] == 1
    assert body["fetchedAt"] == "2026-12-21T05:02:00Z"
    assert len(body["accounts"]) == 4
    for acc in body["accounts"]:
        assert set(acc) == RECORD_KEYS
        assert set(acc["limits"]) == {"fiveHour", "sevenDay", "fable"}


def test_drops_cswap_internals():
    text = json.dumps(sanitize(load(), NOW))
    for bad in ["organizationUuid", "00000000-0000", "countdown", "clock", "active", "aheadOfPace",
                "probeAfter", "spend", "Opus", "Alpha Org", "lastError", "number"]:
        assert bad not in text, bad


def test_alpha_plan_limits_and_pace():
    a = by_email(sanitize(load(), NOW))["alpha@example.com"]
    assert a["alias"] == "work"
    assert a["plan"] == "Max 20x"
    assert a["fetchedAt"] == "2026-12-21T05:00:00Z"
    assert a["loginExpiresAt"] == "2027-06-01T00:00:00Z"
    assert a["usableAt"] is None
    assert a["limits"]["fiveHour"] == {"pct": 12.0, "resetsAt": "2026-12-21T08:00:00Z"}
    assert a["limits"]["sevenDay"] == {
        "pct": 72.0, "resetsAt": "2026-12-25T00:00:00Z",
        "expectedPct": 57.1, "projectedExhaustionAt": "2026-12-23T10:00:00Z", "willLastToReset": False,
    }
    fable = a["limits"]["fable"]
    assert fable["pct"] == 100.0  # spent bucket capped at 100
    assert fable["expectedPct"] == 57.1
    assert fable["willLastToReset"] is False


def test_no_alias_falls_back_to_email_and_null_pct_window_is_null():
    b = by_email(sanitize(load(), NOW))["beta@example.com"]
    assert b["alias"] == "beta@example.com"
    assert b["plan"] is None
    assert b["limits"]["fiveHour"] is None
    assert b["limits"]["sevenDay"]["pct"] == 100.0
    assert b["limits"]["fable"] is None
    assert b["usableAt"] == "2026-12-24T00:00:00Z"


def test_null_usage_uses_last_good():
    g = by_email(sanitize(load(), NOW))["gamma@example.com"]
    assert g["fetchedAt"] == "2026-12-21T03:00:00Z"
    assert g["limits"]["fiveHour"]["pct"] == 40.0
    assert g["limits"]["sevenDay"]["resetsAt"] == "2026-12-26T00:00:00Z"


def test_no_usage_at_all_gives_null_limits():
    d = by_email(sanitize(load(), NOW))["delta@example.com"]
    assert d["fetchedAt"] is None
    assert d["limits"] == {"fiveHour": None, "sevenDay": None, "fable": None}


def test_duplicate_aliases_are_made_unique():
    p = load()
    p["accounts"][1]["email"] = "alpha@example.com"
    p["accounts"][1]["alias"] = "work"
    aliases = [a["alias"] for a in sanitize(p, NOW)["accounts"]]
    assert len(set(aliases)) == 4
    assert "work #2" in aliases


def test_skips_rows_without_an_email_or_alias():
    p = load()
    p["accounts"].append({"number": 9, "usage": None})
    assert len(sanitize(p, NOW)["accounts"]) == 4


def test_unreadable_times_become_null():
    p = load()
    p["accounts"][0]["loginExpiresAt"] = "soon"
    p["accounts"][0]["usage"]["fiveHour"]["resetsAt"] = 12
    a = sanitize(p, NOW)["accounts"][0]
    assert a["loginExpiresAt"] is None
    assert a["limits"]["fiveHour"]["resetsAt"] is None
