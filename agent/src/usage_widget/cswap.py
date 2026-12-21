"""Runs `cswap list --json`, the only cswap command this agent ever runs."""

from __future__ import annotations

import json
import subprocess
import sys

COMMAND = ["cswap", "list", "--json"]
# cswap fetches live usage for every stale account, which can take a while in the
# background. The scheduled task stops a run after 5 minutes, so this leaves room.
TIMEOUT_S = 120.0


class CswapError(Exception):
    """cswap failed, timed out or gave output that must not be pushed."""


def _kill_tree(proc: subprocess.Popen) -> None:
    # cswap is a launcher that starts Python, so killing only the launcher would
    # leave a grandchild holding the output pipe open.
    if sys.platform == "win32":
        subprocess.run(["taskkill", "/F", "/T", "/PID", str(proc.pid)], capture_output=True,
                       creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    proc.kill()


def run_tree(cmd: list[str], *, timeout: float, capture_output: bool = False, **kw) -> subprocess.CompletedProcess:
    """Like subprocess.run, but a timeout kills the whole process tree and never hangs."""
    if capture_output:
        kw["stdout"] = kw["stderr"] = subprocess.PIPE
    with subprocess.Popen(cmd, **kw) as proc:
        try:
            out, err = proc.communicate(timeout=timeout)
        except subprocess.TimeoutExpired:
            _kill_tree(proc)
            try:
                proc.communicate(timeout=5)
            except subprocess.TimeoutExpired:
                pass
            raise subprocess.TimeoutExpired(cmd, timeout) from None
    return subprocess.CompletedProcess(cmd, proc.returncode, out, err)


def run_cswap_list(timeout: float = TIMEOUT_S, runner=run_tree) -> dict:
    """The parsed payload, or `CswapError`. Never returns an empty account list."""
    try:
        done = runner(
            COMMAND,
            stdin=subprocess.DEVNULL,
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
