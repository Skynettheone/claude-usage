"""Rotating log file that never holds a key, token or file path."""

from __future__ import annotations

import logging
import logging.handlers
import re

from . import config

_PATTERNS = [
    (re.compile(r"Bearer\s+\S+"), "Bearer [redacted]"),
    (re.compile(r"sk-ant-[A-Za-z0-9_\-]+"), "[redacted]"),
    (re.compile(r"\b[A-Za-z]:\\[^\s'\"]*"), "[path]"),
    (re.compile(r"\\\\[^\s'\"]+"), "[path]"),
    (re.compile(r"(?<![\w.])/(?:Users|home|root)/[^\s'\"]*"), "[path]"),
]


def redact(text: str) -> str:
    for pattern, replacement in _PATTERNS:
        text = pattern.sub(replacement, text)
    return text


class RedactFilter(logging.Filter):
    """Redacts the message once its arguments are filled in."""

    def filter(self, record: logging.LogRecord) -> bool:
        record.msg = redact(record.getMessage())
        record.args = None
        return True


class RedactingFormatter(logging.Formatter):
    """Also covers tracebacks, which are formatted after filters run."""

    def format(self, record: logging.LogRecord) -> str:
        return redact(super().format(record))


def setup_logging() -> logging.Logger:
    logger = logging.getLogger("usage_widget")
    for h in list(logger.handlers):
        logger.removeHandler(h)
        h.close()
    log_dir = config.data_dir() / "logs"
    log_dir.mkdir(parents=True, exist_ok=True)
    handler = logging.handlers.RotatingFileHandler(
        log_dir / "agent.log", maxBytes=1_000_000, backupCount=3, encoding="utf-8"
    )
    handler.addFilter(RedactFilter())
    handler.setFormatter(RedactingFormatter("%(asctime)s %(levelname)s %(message)s"))
    logger.addHandler(handler)
    logger.setLevel(logging.INFO)
    logger.propagate = False
    return logger
