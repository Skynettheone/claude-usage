"""What the phone scans to pair."""

from __future__ import annotations

import io

import qrcode


def pair_payload(url: str, phone_key: str) -> str:
    return f"cuw1:{url.rstrip('/')}#{phone_key}"


def qr_text(payload: str) -> str:
    qr = qrcode.QRCode(error_correction=qrcode.constants.ERROR_CORRECT_M, border=2)
    qr.add_data(payload)
    out = io.StringIO()
    qr.print_ascii(out=out, invert=True)
    return out.getvalue()
