"""Talks to the Worker with the standard library only."""

from __future__ import annotations

import json
import time
import urllib.error
import urllib.parse
import urllib.request

from . import __version__

USER_AGENT = f"usage-widget/{__version__}"
TIMEOUT_S = 20
ATTEMPTS = 3


class WorkerError(Exception):
    def __init__(self, message: str, status: int | None = None):
        super().__init__(message)
        self.status = status


class _NoRedirects(urllib.request.HTTPRedirectHandler):
    """urllib sends the Authorization header on to wherever it's redirected, so it never follows."""

    def redirect_request(self, *args, **kwargs):
        return None


open_url = urllib.request.build_opener(_NoRedirects).open


def _explain(status: int) -> str:
    if status == 401:
        return "the Worker refused the key (401): run `usage-widget setup` again or re-set the secrets"
    if status == 429:
        return "Cloudflare says there were too many requests (429): try again later"
    if status == 404:
        return "not found (404)"
    return f"the Worker answered {status}"


class WorkerClient:
    def __init__(self, url: str, laptop_key: str, opener=open_url, sleep=time.sleep):
        self.url = url.rstrip("/")
        self.laptop_key = laptop_key
        self.opener = opener
        self.sleep = sleep

    def _request(self, method: str, path: str, body: dict | None = None, key: str | None = None) -> tuple[int, bytes]:
        headers = {"User-Agent": USER_AGENT, "Accept": "application/json"}
        data = None
        if body is not None:
            data = json.dumps(body).encode("utf-8")
            headers["Content-Type"] = "application/json"
        if key:
            headers["Authorization"] = f"Bearer {key}"
        req = urllib.request.Request(self.url + path, data=data, method=method, headers=headers)
        try:
            with self.opener(req, timeout=TIMEOUT_S) as resp:
                return resp.status, resp.read()
        except urllib.error.HTTPError as e:
            return e.code, b""

    def _send(self, method: str, path: str, body: dict | None = None, retry: bool = True) -> bytes:
        """Retries 5xx and network errors with 2 s, 4 s backoff; never 4xx."""
        attempts = ATTEMPTS if retry else 1
        last = "no attempt made"
        for attempt in range(attempts):
            if attempt:
                self.sleep(2 ** attempt)
            try:
                status, data = self._request(method, path, body, self.laptop_key)
            except (urllib.error.URLError, TimeoutError, OSError):
                last = "couldn't reach the Worker (network)"
                continue
            if 200 <= status < 300:
                return data
            if status < 500:
                raise WorkerError(_explain(status), status)
            last = _explain(status)
        raise WorkerError(last)

    def push(self, body: dict) -> None:
        self._send("POST", "/push", body)

    def phone_is_waiting(self) -> bool:
        """True when someone tapped refresh on the phone. Tried once, because the next minute asks again."""
        try:
            answer = json.loads(self._send("GET", "/wanted", retry=False))
        except (WorkerError, ValueError):
            return False  # includes a Worker too old to know
        return isinstance(answer, dict) and answer.get("wanted") is True

    def put_token(self, alias: str, token: str) -> None:
        self._send("PUT", f"/tokens/{urllib.parse.quote(alias, safe='')}", {"token": token})

    def delete_token(self, alias: str) -> None:
        self._send("DELETE", f"/tokens/{urllib.parse.quote(alias, safe='')}")

    def ping(self) -> bool:
        """True when the Worker answers at all. Sends no key."""
        try:
            self._request("GET", "/", key=None)
            return True
        except (urllib.error.URLError, TimeoutError, OSError):
            return False

    def usage(self, phone_key: str) -> dict:
        try:
            status, data = self._request("GET", "/usage", key=phone_key)
        except (urllib.error.URLError, TimeoutError, OSError):
            raise WorkerError("couldn't reach the Worker (network)") from None
        if status != 200:
            raise WorkerError(_explain(status), status)
        return json.loads(data)
