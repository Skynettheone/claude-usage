import json
import urllib.error
from datetime import datetime, timezone
from pathlib import Path

import pytest

from usage_widget import cli, config
from usage_widget.cli import cmd_push
from usage_widget.client import WorkerClient, WorkerError
from usage_widget.cswap import CswapError

FIX = Path(__file__).parent / "fixtures"
NOW = datetime(2026, 12, 21, 5, 2, tzinfo=timezone.utc)
URL = "https://gauge.example.workers.dev"


def configure():
    config.save_config(config.Config(worker_url=URL))
    config.set_key("laptop", "made-up-laptop-key")


def good_cswap():
    return json.loads((FIX / "list-4.json").read_text(encoding="utf-8"))


def failing_cswap():
    raise CswapError("cswap timed out after 30s")


def test_cswap_error_means_no_http_and_exit_1(opener_factory):
    configure()
    opener = opener_factory()
    assert cmd_push(list_accounts=failing_cswap, opener=opener, sleep=lambda s: None, now=NOW) == 1
    assert opener.requests == []
    status = config.read_status()
    assert status["lastError"] == "cswap timed out after 30s"
    assert status["lastAttempt"] == "2026-12-21T05:02:00Z"
    assert status.get("lastSuccess") is None


def test_retries_5xx_then_succeeds(opener_factory):
    configure()
    opener = opener_factory(502, 503, 204)
    sleeps = []
    assert cmd_push(list_accounts=good_cswap, opener=opener, sleep=sleeps.append, now=NOW) == 0
    assert len(opener.requests) == 3
    assert sleeps == [2, 4]
    req = opener.requests[-1]
    assert req.full_url == f"{URL}/push"
    assert req.get_method() == "POST"
    assert req.get_header("Authorization") == "Bearer made-up-laptop-key"
    body = json.loads(req.data)
    assert body["schemaVersion"] == 1
    assert len(body["accounts"]) == 4
    status = config.read_status()
    assert status["lastSuccess"] == "2026-12-21T05:02:00Z"
    assert status["lastError"] is None
    assert status["lastAccounts"] == 4


def test_network_errors_are_retried_then_reported(opener_factory):
    configure()
    down = urllib.error.URLError("no route")
    opener = opener_factory(down, down, down)
    assert cmd_push(list_accounts=good_cswap, opener=opener, sleep=lambda s: None, now=NOW) == 1
    assert len(opener.requests) == 3
    assert "reach" in config.read_status()["lastError"]


def test_the_scheduled_push_records_a_crash_without_its_text(monkeypatch):
    def crash(argv):
        raise RuntimeError("something with a private path in it")

    monkeypatch.setattr(cli, "main", crash)
    with pytest.raises(SystemExit) as stopped:
        cli.main_background()
    assert stopped.value.code == 1
    assert config.read_status()["lastError"] == "unexpected error (RuntimeError)"


def test_401_is_not_retried(opener_factory):
    configure()
    opener = opener_factory(401)
    assert cmd_push(list_accounts=good_cswap, opener=opener, sleep=lambda s: None, now=NOW) == 1
    assert len(opener.requests) == 1
    assert "key" in config.read_status()["lastError"].lower()


def test_not_set_up_exits_2(opener_factory):
    opener = opener_factory()
    assert cmd_push(list_accounts=good_cswap, opener=opener, sleep=lambda s: None, now=NOW) == 2
    assert opener.requests == []


def test_token_put_quotes_alias_and_maps_404(opener_factory):
    opener = opener_factory(204, 404)
    c = WorkerClient(URL, "k", opener=opener, sleep=lambda s: None)
    c.put_token("my work", "sk-ant-made-up")
    assert opener.requests[0].full_url == f"{URL}/tokens/my%20work"
    assert opener.requests[0].get_method() == "PUT"
    try:
        c.put_token("nobody", "sk-ant-made-up")
        raise AssertionError("expected WorkerError")
    except WorkerError as e:
        assert e.status == 404
        assert "sk-ant" not in str(e)


def test_ping_treats_any_http_answer_as_reachable(opener_factory):
    assert WorkerClient(URL, "k", opener=opener_factory(404)).ping() is True
    assert WorkerClient(URL, "k", opener=opener_factory(urllib.error.URLError("x"))).ping() is False
    # ping must not send a key, so it never counts as a failed login
    o = opener_factory(404)
    WorkerClient(URL, "k", opener=o).ping()
    assert o.requests[0].get_header("Authorization") is None


def test_config_round_trip_and_location(tmp_path):
    configure()
    assert config.load_config() == config.Config(worker_url=URL)
    assert config.config_path() == tmp_path / "usage-widget" / "config.json"
    assert "made-up-laptop-key" not in config.config_path().read_text()


def test_log_says_how_long_cswap_took(opener_factory):
    configure()
    assert cmd_push(list_accounts=good_cswap, opener=opener_factory(204), sleep=lambda s: None, now=NOW) == 0
    assert cmd_push(list_accounts=failing_cswap, opener=opener_factory(), sleep=lambda s: None, now=NOW) == 1
    log = (config.data_dir() / "logs" / "agent.log").read_text(encoding="utf-8")
    assert "pushed 4 accounts (cswap took" in log
    assert "push failed: cswap timed out after 30s (cswap took" in log
