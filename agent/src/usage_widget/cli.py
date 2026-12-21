"""`usage-widget` command line."""

from __future__ import annotations

import argparse
import sys
import time
import urllib.request
from datetime import datetime, timezone

from . import config
from .client import WorkerClient, WorkerError
from .cswap import CswapError, run_cswap_list
from .logs import setup_logging
from .sanitize import iso, sanitize


def cmd_push(*, list_accounts=run_cswap_list, opener=urllib.request.urlopen, sleep=time.sleep, now: datetime | None = None) -> int:
    """One push. Exit 0 pushed, 1 failed (status records why), 2 not set up."""
    log = setup_logging()
    now = now or datetime.now(timezone.utc)
    cfg, key = config.load_config(), config.get_key("laptop")
    if not cfg or not key:
        print("Not set up yet: run `usage-widget setup` first.", file=sys.stderr)
        return 2
    stamp = iso(now)

    def fail(message: str) -> int:
        config.write_status(lastAttempt=stamp, lastError=message)
        log.warning("push failed: %s", message)
        return 1

    try:
        body = sanitize(list_accounts(), now)
    except CswapError as e:
        return fail(str(e))
    if not body["accounts"]:
        return fail("cswap listed no usable accounts")
    try:
        WorkerClient(cfg.worker_url, key, opener=opener, sleep=sleep).push(body)
    except WorkerError as e:
        return fail(str(e))
    config.write_status(lastAttempt=stamp, lastSuccess=stamp, lastError=None, lastAccounts=len(body["accounts"]))
    log.info("pushed %d accounts", len(body["accounts"]))
    return 0


def build_parser() -> argparse.ArgumentParser:
    p = argparse.ArgumentParser(prog="usage-widget", description="Pushes cswap usage to your Claude Gauge Worker.")
    sub = p.add_subparsers(dest="command", required=True)
    sub.add_parser("push", help="push cswap usage to the Worker once")
    return p


def main(argv: list[str] | None = None) -> int:
    args = build_parser().parse_args(argv)
    if args.command == "push":
        return cmd_push()
    return 2


def main_background() -> None:
    """Entry for the scheduled task (pythonw, no console window)."""
    if sys.stdout is None:
        import io
        sys.stdout = sys.stderr = io.StringIO()
    sys.exit(main(["push"]))
