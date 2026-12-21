"""Runs `cswap list --json`, the only cswap command this agent ever runs."""

from __future__ import annotations

import json
import subprocess

COMMAND = ["cswap", "list", "--json"]


class CswapError(Exception):
    """cswap failed, timed out or gave output that must not be pushed."""


def run_cswap_list(timeout: float = 30.0, runner=subprocess.run) -> dict:
    """The parsed payload, or `CswapError`. Never returns an empty account list."""
    try:
        done = runner(
            COMMAND,
            capture_output=True,
            text=True,
            encoding="utf-8",
            timeout=timeout,
            creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0),
        )
    except subprocess.TimeoutExpired:
        raise CswapError(f"cswap timed out after {timeout:g}s") from None
    except OSError:
        raise CswapError("cswap could not be started (is it installed and on PATH?)") from None
    if done.returncode != 0:
        # stderr can hold paths or account details, so only the code is reported.
        raise CswapError(f"cswap exited with code {done.returncode}")
    try:
        payload = json.loads(done.stdout)
    except (TypeError, ValueError):
        raise CswapError("cswap printed something that isn't JSON") from None
    if not isinstance(payload, dict):
        raise CswapError("cswap output isn't a JSON object")
    if "error" in payload:
        raise CswapError("cswap reported an error")
    if payload.get("schemaVersion") != 1:
        raise CswapError(f"unsupported cswap schemaVersion {payload.get('schemaVersion')!r}")
    accounts = payload.get("accounts")
    if not isinstance(accounts, list) or not accounts:
        raise CswapError("cswap listed no accounts")
    return payload
