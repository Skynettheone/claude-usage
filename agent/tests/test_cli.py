import base64
import json

import pytest

from usage_widget import cli, config

URL = "https://gauge.example.workers.dev"


def ok_runner(cmd, **kw):
    class R:
        returncode = 0
        stdout = stderr = ""
    return R()


def setup(capsys, url=URL, **kw):
    code = cli.cmd_setup(url=url, runner=ok_runner, bg_command=r"C:\x\usage-widget-bg.exe", **kw)
    return code, capsys.readouterr()


def test_setup_refuses_http(capsys):
    code, out = setup(capsys, url="http://gauge.example.workers.dev")
    assert code == 2
    assert "https" in out.err
    assert config.load_config() is None


def test_setup_stores_fresh_keys_and_prints_only_commands(capsys):
    code, out = setup(capsys, url=URL + "/")
    assert code == 0
    assert config.load_config().worker_url == URL  # trailing slash stripped
    laptop, phone, enc = (config.get_key(n) for n in ("laptop", "phone", "enc"))
    assert len(laptop) >= 43 and len(phone) >= 43 and laptop != phone
    assert len(base64.b64decode(enc, validate=True)) == 32  # what the Worker's AES-GCM import needs
    for line in ("usage-widget secret laptop | npx wrangler secret put LAPTOP_KEY",
                 "usage-widget secret phone | npx wrangler secret put PHONE_KEY",
                 "usage-widget secret enc | npx wrangler secret put TOKEN_ENC_KEY"):
        assert line in out.out
    for key in (laptop, phone, enc):
        assert key not in out.out and key not in out.err


def test_setup_again_keeps_keys_unless_asked(capsys):
    setup(capsys)
    first = config.get_key("laptop")
    setup(capsys)
    assert config.get_key("laptop") == first
    setup(capsys, new_keys=True)
    assert config.get_key("laptop") != first


def test_secret_prints_only_the_key(capsys):
    setup(capsys)
    assert cli.cmd_secret("phone") == 0
    out = capsys.readouterr()
    assert out.out == config.get_key("phone")
    assert out.err == ""


def test_secret_without_setup_fails(capsys):
    assert cli.cmd_secret("laptop") == 2


def yes(prompt):
    return "y"


def test_token_add_warns_and_sends_nothing_without_a_yes(capsys, opener_factory):
    setup(capsys)
    opener = opener_factory()

    def never(prompt):
        raise AssertionError("asked for a token")

    for answer in ("", "n", "no thanks"):
        assert cli.cmd_token_add("work", getpass=never, ask=lambda p: answer, opener=opener) == 0
    out = capsys.readouterr().out
    assert "at your own risk" in out and "Nothing sent" in out
    assert opener.requests == []


def test_token_add_reads_hidden_and_never_stores(capsys, opener_factory):
    setup(capsys)
    token = "sk-ant-oat01-made-up-token-value"
    opener = opener_factory(204)
    assert cli.cmd_token_add("work", getpass=lambda prompt: f"  {token}\n", ask=yes, opener=opener) == 0
    sent = json.loads(opener.requests[0].data)
    assert sent == {"token": token}
    out = capsys.readouterr()
    assert token not in out.out + out.err
    for f in config.data_dir().rglob("*"):
        if f.is_file():
            assert token not in f.read_text(encoding="utf-8", errors="ignore")


def test_token_add_unknown_alias_explains(capsys, opener_factory):
    setup(capsys)
    assert cli.cmd_token_add("nobody", getpass=lambda p: "sk-ant-x", ask=yes, opener=opener_factory(404)) == 1
    assert "isn't in cswap's last push" in capsys.readouterr().err


def test_token_add_empty_is_refused(capsys, opener_factory):
    setup(capsys)
    opener = opener_factory()
    assert cli.cmd_token_add("work", getpass=lambda p: "   ", ask=yes, opener=opener) == 2
    assert opener.requests == []


def test_token_remove(capsys, opener_factory):
    setup(capsys)
    opener = opener_factory(204)
    assert cli.cmd_token_remove("work", opener=opener) == 0
    assert opener.requests[0].get_method() == "DELETE"


def test_pair_payload():
    from usage_widget.pairing import pair_payload
    assert pair_payload(URL + "/", "made-up-phone") == f"cuw1:{URL}#made-up-phone"


def test_pair_rotate_replaces_phone_key_and_prints_command_first(capsys):
    setup(capsys)
    old = config.get_key("phone")
    assert cli.cmd_pair(rotate=True) == 0
    out = capsys.readouterr().out
    assert config.get_key("phone") != old
    cmd_at = out.index("usage-widget secret phone | npx wrangler secret put PHONE_KEY")
    qr_at = max(out.find("█"), out.find("▀"), out.find("▄"))
    assert 0 <= cmd_at < qr_at
    assert config.get_key("phone") not in out


def test_status_shows_push_reachability_and_cloud_backup(capsys, opener_factory):
    setup(capsys)
    config.write_status(lastAttempt="2026-12-21T05:02:00Z", lastSuccess="2026-12-21T05:02:00Z", lastError=None, lastAccounts=2)
    usage = {"schemaVersion": 1, "generatedAt": "x", "laptopLastSeen": "y", "accounts": [
        {"alias": "work", "cloudBackup": "ready", "source": "laptop"},
        {"alias": "spare", "cloudBackup": "none", "source": "laptop"},
        {"alias": "old", "cloudBackup": "token invalid", "source": "cloud"},
    ]}
    opener = opener_factory(404, 200, bodies={200: usage})
    assert cli.cmd_status(opener=opener) == 0
    out = capsys.readouterr().out
    assert "2026-12-21T05:02:00Z" in out
    assert "reachable" in out
    assert "work" in out and "ready" in out
    assert "token invalid" in out
    assert opener.requests[1].get_header("Authorization") == f"Bearer {config.get_key('phone')}"
    assert config.get_key("phone") not in out


def test_status_before_setup(capsys):
    assert cli.cmd_status() == 2


def test_setup_asks_for_the_url_when_left_out(capsys):
    code = cli.cmd_setup(None, runner=ok_runner, bg_command="x", ask=lambda prompt: URL + "/\n")
    assert code == 0
    assert config.load_config().worker_url == URL
