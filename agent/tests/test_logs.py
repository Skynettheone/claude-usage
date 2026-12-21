import logging

from usage_widget import config
from usage_widget.logs import redact, setup_logging


def test_redacts_bearer_tokens_and_paths():
    assert redact("Authorization: Bearer abc123") == "Authorization: Bearer [redacted]"
    assert redact("token sk-ant-oat01-AbC_d-9 here") == "token [redacted] here"
    assert redact(r"opened C:\Users\x\.claude\creds.json ok") == "opened [path] ok"
    assert redact("from /Users/someone/.claude") == "from [path]"
    assert redact("plain message") == "plain message"


def test_log_file_never_holds_secrets_or_paths():
    logger = setup_logging()
    logger.warning("push failed: Bearer abc123 at %s", r"C:\Users\x\AppData")
    try:
        raise RuntimeError(r"sk-ant-oat01-secret in D:\keys\file")
    except RuntimeError:
        logger.exception("boom")
    for h in logger.handlers:
        h.flush()
    text = (config.data_dir() / "logs" / "agent.log").read_text(encoding="utf-8")
    assert "abc123" not in text
    assert "sk-ant" not in text
    assert "Users" not in text and "D:\\keys" not in text
    assert "Bearer [redacted]" in text
    assert "[path]" in text


def test_rotating_handler_is_1mb_by_3():
    logger = setup_logging()
    handler = next(h for h in logger.handlers if isinstance(h, logging.handlers.RotatingFileHandler))
    assert handler.maxBytes == 1_000_000
    assert handler.backupCount == 3
