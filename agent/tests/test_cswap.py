import json
import subprocess
from pathlib import Path

import pytest

import sys
import time

from usage_widget.cswap import CswapError, run_cswap_list, run_tree

FIX = Path(__file__).parent / "fixtures"


class Done:
    def __init__(self, returncode=0, stdout="", stderr=""):
        self.returncode, self.stdout, self.stderr = returncode, stdout, stderr


def runner_returning(result, seen=None):
    def run(cmd, **kw):
        if seen is not None:
            seen.append((cmd, kw))
        if isinstance(result, BaseException):
            raise result
        return result
    return run


def test_runs_exactly_cswap_list_json_with_timeout():
    seen = []
    out = run_cswap_list(runner=runner_returning(Done(stdout=(FIX / "list-4.json").read_text()), seen))
    assert len(out["accounts"]) == 4
    cmd, kw = seen[0]
    assert cmd == ["cswap", "list", "--json"]
    assert kw["timeout"] == 120.0
    assert kw["stdin"] is subprocess.DEVNULL
    assert kw.get("shell") in (None, False)


@pytest.mark.parametrize("result", [
    subprocess.TimeoutExpired(["cswap"], 30),
    FileNotFoundError("cswap"),
    Done(returncode=1, stdout="", stderr="boom"),
    Done(stdout="not json"),
    Done(stdout='{"schemaVersion":1,"accounts":[]}'),
    Done(stdout='{"schemaVersion":2,"accounts":[{"email":"a@example.com"}]}'),
    Done(stdout='{"schemaVersion":1}'),
    Done(stdout='[1,2]'),
    Done(stdout=json.dumps({"schemaVersion": 1, "error": {"type": "X", "message": "y"}})),
])
def test_bad_results_raise(result):
    with pytest.raises(CswapError):
        run_cswap_list(runner=runner_returning(result))


def test_error_message_has_no_stderr_text():
    with pytest.raises(CswapError) as e:
        run_cswap_list(runner=runner_returning(Done(returncode=1, stderr="C:\\Users\\someone\\secret")))
    assert "someone" not in str(e.value)


# A child that starts a grandchild holding the output pipe open: the shape of a
# hung cswap (launcher -> python). subprocess.run would wait on the pipe forever.
HANGS = (
    "import subprocess, sys, time;"
    "subprocess.Popen([sys.executable, '-c', 'import time; time.sleep(60)']);"
    "time.sleep(60)"
)


def test_run_tree_times_out_promptly_even_when_a_grandchild_holds_the_pipe():
    start = time.monotonic()
    with pytest.raises(subprocess.TimeoutExpired):
        run_tree([sys.executable, "-c", HANGS], timeout=2, stdin=subprocess.DEVNULL,
                 capture_output=True, text=True, encoding="utf-8")
    assert time.monotonic() - start < 15


def test_run_tree_returns_output_like_subprocess_run():
    done = run_tree([sys.executable, "-c", "print('ok')"], timeout=30, stdin=subprocess.DEVNULL,
                    capture_output=True, text=True, encoding="utf-8")
    assert done.returncode == 0 and done.stdout.strip() == "ok"
