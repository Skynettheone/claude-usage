import threading
from http.server import BaseHTTPRequestHandler, HTTPServer

import pytest

from usage_widget.client import WorkerClient, WorkerError


def test_a_redirect_is_refused_and_the_key_goes_nowhere_else():
    seen = []

    class Handler(BaseHTTPRequestHandler):
        def do_GET(self):
            seen.append((self.path, self.headers.get("Authorization")))
            self.send_response(302 if self.path == "/usage" else 200)
            self.send_header("Location", "/elsewhere")
            self.end_headers()

        def log_message(self, *args):
            pass

    server = HTTPServer(("127.0.0.1", 0), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    try:
        client = WorkerClient(f"http://127.0.0.1:{server.server_port}", "made-up-laptop-key")
        with pytest.raises(WorkerError, match="302"):
            client.usage("made-up-phone-key")
    finally:
        server.shutdown()
        server.server_close()
    assert seen == [("/usage", "Bearer made-up-phone-key")]
