"""Environment configuration and SSL context helper for SeekerFlow proxy."""
from __future__ import annotations

import os
import ssl
from dataclasses import dataclass


@dataclass(frozen=True)
class Config:
    host: str
    port: int
    coingecko_api_key: str
    coingecko_api_tier: str
    solana_rpc_url: str
    cache_ttl_sec: int = 120


def load_config() -> Config:
    api_key = os.getenv("COINGECKO_API_KEY", "").strip()
    raw_tier = os.getenv("COINGECKO_API_TIER", "pro").strip().lower()
    if not api_key:
        tier = "public"
    elif raw_tier in ("pro", "demo"):
        tier = raw_tier
    else:
        tier = "pro"
    return Config(
        host=os.getenv("HOST", "0.0.0.0").strip() or "0.0.0.0",
        port=int(os.getenv("PORT", "8795")),
        coingecko_api_key=api_key,
        coingecko_api_tier=tier,
        solana_rpc_url=os.getenv(
            "SOLANA_RPC_URL", "https://api.mainnet-beta.solana.com"
        ).strip()
        or "https://api.mainnet-beta.solana.com",
    )


def build_ssl_context() -> ssl.SSLContext:
    """Use macOS system CA bundle if present (avoids Python 3.14 SSL cert errors)."""
    if os.path.exists("/etc/ssl/cert.pem"):
        return ssl.create_default_context(cafile="/etc/ssl/cert.pem")
    return ssl.create_default_context()
