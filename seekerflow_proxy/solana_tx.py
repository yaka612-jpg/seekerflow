"""Solana Base58 codec, live RPC helpers, and Legacy Wire Transaction builder/verifier."""
from __future__ import annotations

import base64
import hashlib
import json
import time
import urllib.request
from typing import Any

from .config import build_ssl_context

B58_ALPHABET = "123456789ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"
B58_MAP = {ch: idx for idx, ch in enumerate(B58_ALPHABET)}

MEMO_PROGRAM_ID = "MemoSq4gqABAXKb96qnH8TysNcWxMyWCqXgDLGmfcHr"
TOKEN_PROGRAM_ID = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA"
FALLBACK_BLOCKHASH = "11111111111111111111111111111111"

_BLOCKHASH_CACHE: tuple[float, str] = (0.0, "")


def base58_encode(data: bytes) -> str:
    n = int.from_bytes(data, "big")
    chars: list[str] = []
    while n > 0:
        n, rem = divmod(n, 58)
        chars.append(B58_ALPHABET[rem])
    leading_zeros = 0
    for b in data:
        if b == 0:
            leading_zeros += 1
        else:
            break
    return ("1" * leading_zeros) + "".join(reversed(chars))


def base58_decode(text: str) -> bytes:
    if not text:
        return b""
    n = 0
    for ch in text:
        if ch not in B58_MAP:
            raise ValueError(f"Invalid Base58 character: {ch!r}")
        n = n * 58 + B58_MAP[ch]
    raw = n.to_bytes((n.bit_length() + 7) // 8, "big") if n > 0 else b""
    leading_zeros = 0
    for ch in text:
        if ch == "1":
            leading_zeros += 1
        else:
            break
    return (b"\x00" * leading_zeros) + raw


def compact_u16(n: int) -> bytes:
    if not (0 <= n <= 0xFFFF):
        raise ValueError("compact_u16 out of range")
    out = bytearray()
    rem = n
    while True:
        elem = rem & 0x7F
        rem >>= 7
        if rem == 0:
            out.append(elem)
            break
        out.append(elem | 0x80)
    return bytes(out)


def _rpc_post(rpc_url: str, method: str, params: list[Any], timeout: float = 3.5) -> dict[str, Any]:
    body = json.dumps(
        {"jsonrpc": "2.0", "id": 1, "method": method, "params": params}
    ).encode("utf-8")
    req = urllib.request.Request(
        rpc_url,
        data=body,
        headers={"Content-Type": "application/json", "User-Agent": "SeekerFlow/1.0"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=timeout, context=build_ssl_context()) as resp:
        return json.loads(resp.read().decode("utf-8"))


def get_latest_blockhash(rpc_url: str) -> tuple[str, bool]:
    """Fetch live Solana blockhash (cached 20s); returns (blockhash_b58, is_live)."""
    global _BLOCKHASH_CACHE
    now = time.time()
    ts, cached = _BLOCKHASH_CACHE
    if cached and (now - ts) < 20.0:
        return cached, True
    try:
        data = _rpc_post(rpc_url, "getLatestBlockhash", [{"commitment": "confirmed"}], timeout=3.0)
        bh = data.get("result", {}).get("value", {}).get("blockhash")
        if isinstance(bh, str) and len(base58_decode(bh)) == 32:
            _BLOCKHASH_CACHE = (now, bh)
            return bh, True
    except Exception:
        pass
    # Deterministic valid 32-byte fallback blockhash for offline tests
    det = hashlib.sha256(f"seekerflow:{int(now // 30)}".encode()).digest()
    return base58_encode(det), False


def scan_wallet_spl_tokens(rpc_url: str, wallet_b58: str) -> list[dict[str, Any]]:
    """Query Solana RPC getTokenAccountsByOwner for non-zero SPL token balances."""
    try:
        if len(base58_decode(wallet_b58)) != 32:
            return []
        data = _rpc_post(
            rpc_url,
            "getTokenAccountsByOwner",
            [
                wallet_b58,
                {"programId": TOKEN_PROGRAM_ID},
                {"encoding": "jsonParsed"},
            ],
            timeout=3.5,
        )
        accounts = data.get("result", {}).get("value", []) or []
        results: list[dict[str, Any]] = []
        for acc in accounts:
            info = (
                acc.get("account", {})
                .get("data", {})
                .get("parsed", {})
                .get("info", {})
            )
            mint = info.get("mint")
            tok_amt = info.get("tokenAmount", {})
            ui_amount = float(tok_amt.get("uiAmount") or 0.0)
            if mint and ui_amount > 0:
                results.append(
                    {
                        "mint": mint,
                        "ui_amount": ui_amount,
                        "decimals": int(tok_amt.get("decimals") or 6),
                        "source": "onchain_rpc",
                    }
                )
        return results
    except Exception:
        return []


def build_memo_transaction(
    wallet_pubkey_b58: str,
    memo_text: str,
    rpc_url: str,
    blockhash_override: str | None = None,
) -> dict[str, Any]:
    """Construct a valid unsigned Solana Legacy Wire Transaction (base64)."""
    payer_bytes = base58_decode(wallet_pubkey_b58)
    if len(payer_bytes) != 32:
        raise ValueError("Invalid Solana wallet public key (expected 32 bytes)")

    memo_prog_bytes = base58_decode(MEMO_PROGRAM_ID)
    if blockhash_override:
        blockhash_b58, bh_live = blockhash_override, False
    else:
        blockhash_b58, bh_live = get_latest_blockhash(rpc_url)
    blockhash_bytes = base58_decode(blockhash_b58)
    if len(blockhash_bytes) != 32:
        raise ValueError("Invalid blockhash length")

    memo_bytes = memo_text.encode("utf-8")[:280]

    # Legacy Message wire format:
    # Header: 1 req sig, 0 ro signed, 1 ro unsigned (Memo program)
    header = b"\x01\x00\x01"
    # Account keys: [payer (writable signer), memo_program (readonly unsigned)]
    account_keys = compact_u16(2) + payer_bytes + memo_prog_bytes
    # Single instruction calling program index 1 with account index 0 (payer)
    instruction = (
        b"\x01"  # program_id_index = 1
        + compact_u16(1)
        + b"\x00"  # account_indices = [0]
        + compact_u16(len(memo_bytes))
        + memo_bytes
    )
    message = header + account_keys + blockhash_bytes + compact_u16(1) + instruction
    unsigned_tx = compact_u16(1) + (b"\x00" * 64) + message

    return {
        "unsigned_tx_base64": base64.b64encode(unsigned_tx).decode("ascii"),
        "message_sha256": hashlib.sha256(message).hexdigest(),
        "recent_blockhash": blockhash_b58,
        "blockhash_live": bh_live,
        "memo": memo_bytes.decode("utf-8"),
        "tx_byte_length": len(unsigned_tx),
    }


def verify_signed_transaction(
    signed_tx_b64: str, expected_wallet_b58: str
) -> dict[str, Any]:
    """Validate MWA-signed Solana wire transaction structure & extract Base58 signature."""
    raw = base64.b64decode(signed_tx_b64)
    if len(raw) < 105:
        raise ValueError("Signed transaction payload too short")
    if raw[0] != 1:
        raise ValueError("Expected single-signature legacy transaction")

    sig_bytes = raw[1:65]
    if not any(b != 0 for b in sig_bytes):
        raise ValueError("Transaction signature slot is all zeros (unsigned)")

    # Message starts at offset 65:
    # 65..68 header (3 bytes), 68 compact_u16(2), 69..101 payer pubkey (32 bytes)
    payer_in_tx = raw[69:101]
    expected_payer = base58_decode(expected_wallet_b58)
    if payer_in_tx != expected_payer:
        raise ValueError("Transaction fee payer does not match connected MWA wallet")

    signature_b58 = base58_encode(sig_bytes)
    receipt_sha256 = hashlib.sha256(raw).hexdigest()
    return {
        "verified": True,
        "wallet": expected_wallet_b58,
        "signature": signature_b58,
        "receipt_sha256": receipt_sha256,
        "signed_byte_length": len(raw),
    }
