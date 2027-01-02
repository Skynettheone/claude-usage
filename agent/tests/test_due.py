import json
import os
from datetime import datetime, timedelta, timezone
from pathlib import Path

import pytest

from usage_widget import cli, config, due
from usage_widget.cswap import CswapError

NOW = datetime(2026, 12, 21, 5, 0, 1, tzinfo=timezone.utc)
SOON = NOW + timedelta(minutes=1)


@pytest.fixture
def cswap_file(tmp_path, monkeypatch):
    path = tmp_path / "sequence.json"
    monkeypatch.setattr(due, "accounts_path", lambda: path)
    return path


_tick = iter(range(1, 1000))


def save(path, *accounts, active=1):
    rows = {str(i): {"alias": a, "email": e, "organizationUuid": "org"} for i, (a, e) in enumerate(accounts, 1)}
    path.write_text(json.dumps({"activeAccountNumber": active, "accounts": rows}), encoding="utf-8")
    at = 1_800_000_000 + next(_tick)  # two writes in one test must never share a time
    os.utime(path, (at, at))


ALPHA, BETA = ("alpha", "alpha@example.com"), ("beta", "beta@example.com")


def push(now=NOW):
    """A push that fails in cswap, which is still an attempt."""
    def failing():
        raise CswapError("made up")

    config.save_config(config.Config(worker_url="https://gauge.example.workers.dev"))
    config.set_key("laptop", "made-up")
    cli.cmd_push(list_accounts=failing, now=now)


def test_the_first_run_is_due(cswap_file):
    assert due.is_due(NOW)


def test_waits_ten_minutes_while_nothing_changes(cswap_file):
    save(cswap_file, ALPHA, BETA)
    push()
    assert not due.is_due(SOON)
    assert not due.is_due(NOW + timedelta(minutes=9))
    # The task's tick can come a moment early.
    assert due.is_due(NOW + timedelta(minutes=10, seconds=-1))


@pytest.mark.parametrize("after", [
    pytest.param([ALPHA], id="removed"),
    pytest.param([ALPHA, BETA, ("gamma", "gamma@example.com")], id="added"),
    pytest.param([ALPHA, ("renamed", "beta@example.com")], id="renamed"),
    pytest.param([ALPHA, ("beta", "other@example.com")], id="another login"),
])
def test_an_account_change_is_due_at_once_and_only_once(cswap_file, after):
    save(cswap_file, ALPHA, BETA)
    push()
    save(cswap_file, *after)
    assert due.is_due(SOON)
    push(SOON)
    assert not due.is_due(SOON + timedelta(minutes=1))


def test_switching_accounts_is_not_a_change(cswap_file):
    save(cswap_file, ALPHA, BETA, active=1)
    push()
    save(cswap_file, ALPHA, BETA, active=2)
    assert not due.is_due(SOON)


def test_an_unchanged_file_is_not_opened_again(cswap_file, monkeypatch):
    save(cswap_file, ALPHA)
    push()
    monkeypatch.setattr(Path, "read_bytes", lambda self: pytest.fail("opened"))
    assert not due.is_due(SOON)


def test_a_missing_or_broken_file_leaves_the_timer(cswap_file):
    push()
    assert not due.is_due(SOON)
    save(cswap_file, ALPHA)
    push()
    cswap_file.write_text("{half", encoding="utf-8")
    assert not due.is_due(SOON)
    assert due.is_due(NOW + timedelta(minutes=10))


def test_a_clock_set_back_is_due(cswap_file):
    push()
    assert due.is_due(NOW - timedelta(hours=1))


def test_nothing_about_the_accounts_is_written_down(cswap_file):
    save(cswap_file, ALPHA)
    push()
    text = config.status_path().read_text(encoding="utf-8")
    assert "alpha" not in text and "sequence.json" not in text


def test_the_scheduled_run_pushes_only_when_due(monkeypatch):
    ran = []
    monkeypatch.setattr(cli, "main", lambda argv: ran.append(argv) or 0)
    for answer in (False, True):
        monkeypatch.setattr(cli, "is_due", lambda now: answer)
        monkeypatch.setattr(cli, "phone_is_waiting", lambda: False)
        with pytest.raises(SystemExit) as stopped:
            cli.main_background()
        assert stopped.value.code == 0
    assert ran == [["push"]]


@pytest.mark.parametrize("status, body, pushes", [
    (200, {"wanted": True}, True),
    (200, {"wanted": False}, False),
    (200, ["odd"], False),
    (404, b"", False),  # a Worker from before this
    (500, b"", False),
])
def test_a_reload_on_the_phone_is_due(opener_factory, status, body, pushes):
    push()
    opener = opener_factory(status, bodies={status: body})
    assert cli.phone_is_waiting(opener=opener) is pushes
    (req,) = opener.requests
    assert (req.get_method(), req.full_url) == ("GET", "https://gauge.example.workers.dev/wanted")
    assert req.get_header("Authorization") == "Bearer made-up"


def test_an_unreachable_worker_is_not_waiting(opener_factory):
    import urllib.error

    push()
    assert cli.phone_is_waiting(opener=opener_factory(urllib.error.URLError("x"))) is False


def test_the_scheduled_run_pushes_for_a_waiting_phone(monkeypatch):
    ran = []
    monkeypatch.setattr(cli, "main", lambda argv: ran.append(argv) or 0)
    monkeypatch.setattr(cli, "is_due", lambda now: False)
    monkeypatch.setattr(cli, "phone_is_waiting", lambda: True)
    with pytest.raises(SystemExit):
        cli.main_background()
    assert ran == [["push"]]
