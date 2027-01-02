"""`usage-widget` command line."""

from __future__ import annotations

import argparse
import base64
import getpass as _getpass
import os
import secrets
import shutil
import subprocess
import sys
import time
import urllib.parse
from datetime import datetime, timezone
from pathlib import Path

from . import __version__, config
from .client import WorkerClient, WorkerError, open_url
from .cswap import CswapError, run_cswap_list
from .due import accounts_mark, is_due
from .logs import setup_logging
from .pairing import pair_payload, qr_text
from .sanitize import iso, sanitize
from .scheduler import TASK_NAME, SchedulerError, register_task, task_xml

SECRET_NAMES = {"laptop": "LAPTOP_KEY", "phone": "PHONE_KEY", "enc": "TOKEN_ENC_KEY"}


def secret_command(name: str) -> str:
    return f"usage-widget secret {name} | npx wrangler secret put {SECRET_NAMES[name]}"


def _err(message: str) -> None:
    print(message, file=sys.stderr)


def _not_set_up() -> int:
    _err("Not set up yet: run `usage-widget setup <worker-url>` first.")
    return 2


def _new_key(name: str) -> str:
    if name == "enc":
        return base64.b64encode(secrets.token_bytes(32)).decode("ascii")
    return secrets.token_urlsafe(32)


def _background_command() -> str:
    found = shutil.which("usage-widget-bg")
    if found:
        return found
    here = Path(sys.argv[0]).resolve().parent
    return str(here / ("usage-widget-bg.exe" if os.name == "nt" else "usage-widget-bg"))


def _current_user() -> str:
    domain, name = os.environ.get("USERDOMAIN"), os.environ.get("USERNAME") or _getpass.getuser()
    return f"{domain}\\{name}" if domain else name


def cmd_setup(url: str | None, *, new_keys: bool = False, runner=subprocess.run, bg_command: str | None = None, ask=input) -> int:
    if not url:
        url = ask("Worker URL (https://...): ")
    parsed = urllib.parse.urlparse(url.strip())
    if parsed.scheme != "https" or not parsed.netloc:
        _err("The Worker URL must start with https:// (for example https://claude-usage.<you>.workers.dev).")
        return 2
    url = url.strip().rstrip("/")
    config.save_config(config.Config(worker_url=url))
    for name in SECRET_NAMES:
        if new_keys or not config.get_key(name):
            config.set_key(name, _new_key(name))
    try:
        register_task(task_xml(bg_command or _background_command(), _current_user()), runner=runner)
        task_line = f"Scheduled task \"{TASK_NAME}\" pushes every 10 minutes, and within a minute of an account change or a refresh on the phone."
    except (SchedulerError, OSError) as e:
        task_line = f"Couldn't create the scheduled task ({e}). Run `usage-widget setup {url}` again."
    print(f"Saved the Worker URL: {url}")
    print("Keys are in Windows Credential Manager (service \"usage-widget\").")
    print(task_line)
    print()
    print("Now give the Worker its keys. In the worker folder, run each line:")
    for name in SECRET_NAMES:
        print(f"  {secret_command(name)}")
    print()
    print("Then run `usage-widget push`, and check it with `usage-widget status`.")
    return 0


def cmd_secret(name: str) -> int:
    key = config.get_key(name)
    if not key:
        return _not_set_up()
    sys.stdout.write(key)
    sys.stdout.flush()
    return 0


def _client(opener) -> WorkerClient | None:
    cfg, key = config.load_config(), config.get_key("laptop")
    if not cfg or not key:
        return None
    return WorkerClient(cfg.worker_url, key, opener=opener)


TOKEN_WARNING = """Cloud backup is optional, and at your own risk. It uses this account's Claude token from
your Worker, outside Claude Code. Anthropic says these tokens are only for Claude Code and
its own apps, and that it can enforce this without notice, so the account could be restricted:
https://code.claude.com/docs/en/legal-and-compliance
"""


def cmd_token_add(alias: str, *, getpass=_getpass.getpass, opener=open_url, ask=input) -> int:
    client = _client(opener)
    if client is None:
        return _not_set_up()
    print(TOKEN_WARNING)
    if ask(f"Turn on cloud backup for {alias} anyway? [y/N] ").strip().lower() not in ("y", "yes"):
        print("Nothing sent. Cloud backup stays off for this account.")
        return 0
    token = getpass(f"Paste the setup-token for {alias} (hidden): ").strip()
    if not token:
        _err("No token entered; nothing sent.")
        return 2
    try:
        client.put_token(alias, token)
    except WorkerError as e:
        if e.status == 404:
            _err(f"\"{alias}\" isn't in cswap's last push. Check the alias with `cswap list`, then run `usage-widget push` and try again.")
        elif e.status == 400:
            _err("The Worker refused that token as malformed.")
        else:
            _err(f"Couldn't save the token: {e}")
        return 1
    print(f"Cloud backup is ready for {alias}.")
    return 0


def cmd_token_remove(alias: str, *, opener=open_url) -> int:
    client = _client(opener)
    if client is None:
        return _not_set_up()
    try:
        client.delete_token(alias)
    except WorkerError as e:
        _err(f"Couldn't remove the token: {e}")
        return 1
    print(f"Removed the cloud backup token for {alias} from your Worker.")
    print("The token itself still works until you revoke it in that account's settings on claude.ai.")
    return 0


def cmd_pair(*, rotate: bool = False) -> int:
    cfg = config.load_config()
    if not cfg or not config.get_key("phone"):
        return _not_set_up()
    if rotate:
        config.set_key("phone", _new_key("phone"))
        print("Made a new phone key. The old phone works until the Worker has it. In the worker folder, run:")
        print(f"  {secret_command('phone')}")
        print()
        print("Then:")
    print("Scan this with the Claude Usage app (Pair):")
    print(qr_text(pair_payload(cfg.worker_url, config.get_key("phone"))))
    return 0


def cmd_status(*, opener=open_url) -> int:
    cfg = config.load_config()
    if not cfg:
        return _not_set_up()
    s = config.read_status()
    print(f"Worker:       {cfg.worker_url}")
    print(f"Last attempt: {s.get('lastAttempt') or 'never'}")
    print(f"Last push:    {s.get('lastSuccess') or 'never'}" + (f" ({s['lastAccounts']} accounts)" if s.get("lastAccounts") else ""))
    if s.get("lastError"):
        print(f"Last error:   {s['lastError']}")
    client = WorkerClient(cfg.worker_url, config.get_key("laptop") or "", opener=opener)
    reachable = client.ping()
    print(f"Reachable:    {'yes, reachable' if reachable else 'no, not reachable'}")
    phone = config.get_key("phone")
    if not reachable or not phone:
        return 0 if reachable else 1
    try:
        usage = client.usage(phone)
    except (WorkerError, ValueError) as e:
        print(f"GET /usage:   failed ({e})")
        return 1
    accounts = usage.get("accounts") or []
    print(f"GET /usage:   {len(accounts)} accounts")
    for a in accounts:
        print(f"  {a.get('alias', '?'):<24} cloud backup: {a.get('cloudBackup', '?'):<14} source: {a.get('source', '?')}")
    return 0


def cmd_push(*, list_accounts=run_cswap_list, opener=open_url, sleep=time.sleep, now: datetime | None = None) -> int:
    """One push. Exit 0 pushed, 1 failed (status records why), 2 not set up."""
    log = setup_logging()
    now = now or datetime.now(timezone.utc)
    cfg, key = config.load_config(), config.get_key("laptop")
    if not cfg or not key:
        print("Not set up yet: run `usage-widget setup` first.", file=sys.stderr)
        return 2
    stamp = iso(now)
    # Taken before cswap runs, so an account that changes meanwhile gets a push of its own.
    accounts = accounts_mark(config.read_status().get("cswapAccounts"))

    took = ""

    def fail(message: str) -> int:
        config.write_status(lastAttempt=stamp, lastError=message, cswapAccounts=accounts)
        log.warning("push failed: %s%s", message, took)
        return 1

    started = time.monotonic()
    try:
        payload = list_accounts()
    except CswapError as e:
        took = f" (cswap took {time.monotonic() - started:.1f}s)"
        return fail(str(e))
    took = f" (cswap took {time.monotonic() - started:.1f}s)"
    body = sanitize(payload, now)
    if not body["accounts"]:
        return fail("cswap listed no usable accounts")
    try:
        WorkerClient(cfg.worker_url, key, opener=opener, sleep=sleep).push(body)
    except WorkerError as e:
        return fail(str(e))
    config.write_status(lastAttempt=stamp, lastSuccess=stamp, lastError=None, lastAccounts=len(body["accounts"]), cswapAccounts=accounts)
    log.info("pushed %d accounts%s", len(body["accounts"]), took)
    return 0


def phone_is_waiting(*, opener=open_url) -> bool:
    client = _client(opener)
    return client is not None and client.phone_is_waiting()


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(prog="usage-widget", description="Pushes cswap usage to your Claude Usage Worker.")
    p.add_argument("--version", action="version", version=f"%(prog)s {__version__}")
    sub = p.add_subparsers(dest="command", required=True)
    sub.add_parser("push", help="push cswap usage to the Worker once")
    setup = sub.add_parser("setup", help="save the Worker URL, make keys and schedule the push")
    setup.add_argument("url", nargs="?", help="your Worker URL, https://... (asked for if left out)")
    setup.add_argument("--new-keys", action="store_true", help="replace all three keys")
    secret = sub.add_parser("secret", help="print one key to stdout, for piping into wrangler")
    secret.add_argument("name", choices=sorted(SECRET_NAMES))
    token = sub.add_parser("token", help="manage cloud backup setup-tokens")
    tsub = token.add_subparsers(dest="action", required=True)
    tsub.add_parser("add", help="upload a setup-token for an alias").add_argument("alias")
    tsub.add_parser("remove", help="delete an alias's token from the Worker").add_argument("alias")
    pair = sub.add_parser("pair", help="show the pairing QR code for the phone")
    pair.add_argument("--rotate", action="store_true", help="make a new phone key first")
    sub.add_parser("status", help="show the last push and what the Worker serves")
    return p


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    match args.command:
        case "push":
            return cmd_push()
        case "setup":
            return cmd_setup(args.url, new_keys=args.new_keys)
        case "secret":
            return cmd_secret(args.name)
        case "token":
            return cmd_token_add(args.alias) if args.action == "add" else cmd_token_remove(args.alias)
        case "pair":
            return cmd_pair(rotate=args.rotate)
        case "status":
            return cmd_status()
    return 2


def main_background() -> None:
    """Entry for the scheduled task (pythonw, no console window)."""
    if sys.stdout is None:
        import io
        sys.stdout = sys.stderr = io.StringIO()
    try:
        code = main(["push"]) if is_due(datetime.now(timezone.utc)) or phone_is_waiting() else 0
    except Exception as e:
        # Nobody sees this window, so `usage-widget status` has to say it. The text of an error can hold paths.
        config.write_status(lastAttempt=iso(datetime.now(timezone.utc)), lastError=f"unexpected error ({type(e).__name__})")
        setup_logging().error("push failed: unexpected %s", type(e).__name__)
        code = 1
    sys.exit(code)
