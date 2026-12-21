import io
import json
import urllib.error

import keyring
import pytest
from keyring.backend import KeyringBackend


class MemoryKeyring(KeyringBackend):
    priority = 1

    def __init__(self):
        super().__init__()
        self.store = {}

    def get_password(self, service, username):
        return self.store.get((service, username))

    def set_password(self, service, username, password):
        self.store[(service, username)] = password

    def delete_password(self, service, username):
        self.store.pop((service, username), None)


@pytest.fixture(autouse=True)
def isolated(tmp_path, monkeypatch):
    """Every test gets its own app-data folder and an in-memory keyring."""
    monkeypatch.setenv("LOCALAPPDATA", str(tmp_path))
    ring = MemoryKeyring()
    old = keyring.get_keyring()
    keyring.set_keyring(ring)
    yield ring
    keyring.set_keyring(old)


class Resp:
    def __init__(self, status, body=b""):
        self.status = status
        self._body = body

    def read(self):
        return self._body

    def __enter__(self):
        return self

    def __exit__(self, *a):
        return False


class FakeOpener:
    """Plays back statuses in order; records each request."""

    def __init__(self, *statuses, bodies=None):
        self.statuses = list(statuses)
        self.bodies = bodies or {}
        self.requests = []

    def __call__(self, req, timeout=None):
        self.requests.append(req)
        if not self.statuses:
            raise AssertionError("unexpected request")
        status = self.statuses.pop(0)
        if isinstance(status, BaseException):
            raise status
        body = self.bodies.get(status, b"")
        if isinstance(body, (dict, list)):
            body = json.dumps(body).encode()
        if status >= 400:
            raise urllib.error.HTTPError(req.full_url, status, "err", {}, io.BytesIO(body))
        return Resp(status, body)


@pytest.fixture
def opener_factory():
    return FakeOpener
