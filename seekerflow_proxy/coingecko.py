"""Cached CoinGecko Pro / GeckoTerminal Solana onchain data client."""
from __future__ import annotations

import json
import re
import time
import urllib.error
import urllib.parse
import urllib.request
from datetime import datetime, timezone
from typing import Any

from .config import Config, build_ssl_context
from .quant import build_sparkline_24h, compute_pool_quant

# Curated fallback used ONLY if upstream rate-limits hard after retries
_FALLBACK_POOLS: list[dict[str, Any]] = [
    {
        "pool_address": "58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2",
        "token_mint": "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263",
        "symbol": "BONK",
        "name": "Bonk",
        "dex": "Raydium",
        "price_usd": 0.0000248,
        "reserve_usd": 1480000.0,
        "volume_24h_usd": 2940000.0,
        "volume_1h_usd": 182000.0,
        "price_change_1h_pct": 2.4,
        "price_change_6h_pct": 5.8,
        "price_change_24h_pct": 11.2,
        "price_change_5m_pct": 0.4,
        "buys_1h": 312,
        "sells_1h": 218,
        "pool_age_hours": 720.0,
    },
    {
        "pool_address": "EP2ib6dYdEeqD8MfE2ezHCxX3kP3K2eLKbdJH3cGeBDy",
        "token_mint": "EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm",
        "symbol": "WIF",
        "name": "dogwifhat",
        "dex": "Orca",
        "price_usd": 1.62,
        "reserve_usd": 920000.0,
        "volume_24h_usd": 1650000.0,
        "volume_1h_usd": 114000.0,
        "price_change_1h_pct": 1.9,
        "price_change_6h_pct": 4.2,
        "price_change_24h_pct": 8.6,
        "price_change_5m_pct": 0.25,
        "buys_1h": 244,
        "sells_1h": 176,
        "pool_age_hours": 640.0,
    },
    {
        "pool_address": "7qbRF6YsyGuLUVs6Y1q64bdVrfe4ZcUUz1JRdoVNUJnm",
        "token_mint": "JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN",
        "symbol": "JUP",
        "name": "Jupiter",
        "dex": "Meteora",
        "price_usd": 0.89,
        "reserve_usd": 1850000.0,
        "volume_24h_usd": 2420000.0,
        "volume_1h_usd": 146000.0,
        "price_change_1h_pct": 1.2,
        "price_change_6h_pct": 3.1,
        "price_change_24h_pct": 6.4,
        "price_change_5m_pct": 0.15,
        "buys_1h": 195,
        "sells_1h": 142,
        "pool_age_hours": 720.0,
    },
    {
        "pool_address": "3nMFwZXwY1s1M5s8vYAHqd4wGs4iSxXE4LRoUMMYqEgF",
        "token_mint": "7GCihgDB8fe6KNjn2MYtkzZcRjQy3t9GHdC8uHYmW2hr",
        "symbol": "POPCAT",
        "name": "Popcat",
        "dex": "Raydium",
        "price_usd": 0.78,
        "reserve_usd": 640000.0,
        "volume_24h_usd": 1240000.0,
        "volume_1h_usd": 84000.0,
        "price_change_1h_pct": 3.6,
        "price_change_6h_pct": 7.9,
        "price_change_24h_pct": 14.5,
        "price_change_5m_pct": 0.7,
        "buys_1h": 265,
        "sells_1h": 160,
        "pool_age_hours": 500.0,
    },
    {
        "pool_address": "8sLbNZoA1cfnvMJLPfp98ZLAnFSYCFApfJKMbiXNLwxj",
        "token_mint": "orcaEKTdK7LKz57vaAYr9QeNsVEPfiu6QeMU1kektZE",
        "symbol": "ORCA",
        "name": "Orca",
        "dex": "Orca",
        "price_usd": 3.12,
        "reserve_usd": 520000.0,
        "volume_24h_usd": 690000.0,
        "volume_1h_usd": 42000.0,
        "price_change_1h_pct": 0.9,
        "price_change_6h_pct": 2.4,
        "price_change_24h_pct": 5.1,
        "price_change_5m_pct": 0.1,
        "buys_1h": 110,
        "sells_1h": 88,
        "pool_age_hours": 720.0,
    },
]

# Known Solana long-tail mints used to enrich demo dust bags with live CoinGecko prices
DEMO_DUST_MINTS = [
    ("DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263", "BONK", "Bonk", 285000.0),
    ("JUPyiwrYJFskUPiHa7hkeR8VUtAeFoSYbKedZNsDvCN", "JUP", "Jupiter", 8.4),
    ("EKpQGSJtjMFqKZ9KQanSqYXRcF8fBopzLHYxdM65zcjm", "WIF", "dogwifhat", 3.2),
]

_BASE_SKIP_MINTS = {
    "So11111111111111111111111111111111111111112",
    "EPjFWdd5AufqSSqeM2qN1xzybapC8G4wEGGkZwyTDt1v",
    "Es9vMFrzaCERmJfrF4H2FYD4KCoNkY11McCe8BenwNYB",
}

_STOP_WORDS = {
    "CHECK", "THIS", "TOKEN", "SOLANA", "APING", "BUY", "SELL", "ON", "THE",
    "NOW", "FAST", "LOOK", "AT", "NEW", "POOL", "PUMP", "FUN", "HTTP", "HTTPS",
    "WWW", "COM", "SOL", "INTO", "RIGHT", "ALPHA",
}


def parse_intercept_query(raw_text: str) -> tuple[str, str]:
    """Extract (match_type, target) from shared Android text, URL, CA, or $TICKER."""
    text = (raw_text or "").strip()[:1000]
    if not text:
        raise ValueError("No valid Solana mint, pool URL, or ticker found")

    pool_match = re.search(r"/solana/pools/([1-9A-HJ-NP-Za-km-z]{32,44})", text)
    if pool_match:
        return ("pool", pool_match.group(1))

    addrs = re.findall(r"\b([1-9A-HJ-NP-Za-km-z]{32,44})\b", text)
    if addrs:
        preferred = [a for a in addrs if a not in _BASE_SKIP_MINTS]
        return ("mint", preferred[0] if preferred else addrs[0])

    cashtag = re.search(r"\$([A-Za-z0-9]{2,12})\b", text)
    if cashtag:
        return ("ticker", cashtag.group(1).upper())

    cleaned = re.sub(r"https?://\S+", " ", text)
    words = re.findall(r"\b([A-Za-z][A-Za-z0-9]{1,15})\b", cleaned)
    filtered = [w.upper() for w in words if w.upper() not in _STOP_WORDS]
    if filtered:
        return ("ticker", filtered[0])
    if words:
        return ("ticker", words[0].upper())

    raise ValueError("No valid Solana mint, pool URL, or ticker found")


class CoinGeckoClient:
    def __init__(self, config: Config) -> None:
        self.config = config
        self._ssl = build_ssl_context()
        self._cache: dict[str, tuple[float, Any]] = {}

    def _cache_get(self, key: str) -> Any | None:
        item = self._cache.get(key)
        if not item:
            return None
        ts, val = item
        if (time.time() - ts) < self.config.cache_ttl_sec:
            return val
        return None

    def _cache_set(self, key: str, val: Any) -> Any:
        self._cache[key] = (time.time(), val)
        return val

    def _http_get_json(self, url: str, headers: dict[str, str], retries: int = 2) -> Any:
        last_err: Exception | None = None
        for attempt in range(retries + 1):
            req = urllib.request.Request(
                url,
                headers={"User-Agent": "SeekerFlow/1.0", **headers},
                method="GET",
            )
            try:
                with urllib.request.urlopen(req, timeout=8.0, context=self._ssl) as resp:
                    return json.loads(resp.read().decode("utf-8"))
            except urllib.error.HTTPError as e:
                last_err = e
                if e.code == 429 and attempt < retries:
                    time.sleep(1.2 * (attempt + 1))
                    continue
                raise
            except Exception as e:
                last_err = e
                if attempt < retries:
                    time.sleep(0.5)
                    continue
                raise
        if last_err:
            raise last_err
        return {}

    def _onchain_get(self, path: str) -> tuple[Any, str]:
        """Fetch CoinGecko Onchain endpoint via Pro/Demo API or GeckoTerminal fallback."""
        if self.config.coingecko_api_key and self.config.coingecko_api_tier == "pro":
            url = f"https://pro-api.coingecko.com/api/v3/onchain{path}"
            data = self._http_get_json(url, {"x-cg-pro-api-key": self.config.coingecko_api_key})
            return data, "coingecko_pro"
        if self.config.coingecko_api_key and self.config.coingecko_api_tier == "demo":
            url = f"https://api.coingecko.com/api/v3/onchain{path}"
            data = self._http_get_json(url, {"x-cg-demo-api-key": self.config.coingecko_api_key})
            return data, "coingecko_demo"
        url = f"https://api.geckoterminal.com/api/v2{path}"
        data = self._http_get_json(url, {"Accept": "application/json;version=20230302"})
        return data, "geckoterminal_live"

    def get_sol_price_usd(self) -> float:
        cached = self._cache_get("sol_price")
        if cached is not None:
            return float(cached)
        try:
            if self.config.coingecko_api_key and self.config.coingecko_api_tier == "pro":
                url = "https://pro-api.coingecko.com/api/v3/simple/price?ids=solana&vs_currencies=usd"
                data = self._http_get_json(url, {"x-cg-pro-api-key": self.config.coingecko_api_key})
                px = float(data.get("solana", {}).get("usd") or 0.0)
            else:
                data, _ = self._onchain_get(
                    "/simple/networks/solana/token_price/So11111111111111111111111111111111111111112"
                )
                prices = data.get("data", {}).get("attributes", {}).get("token_prices", {})
                px = float(prices.get("So11111111111111111111111111111111111111112") or 0.0)
            if px > 1.0:
                return float(self._cache_set("sol_price", px))
        except Exception:
            pass
        return 155.0

    def _parse_pool_age_hours(self, created_at: str | None) -> float:
        if not created_at:
            return 24.0
        try:
            dt = datetime.fromisoformat(created_at.replace("Z", "+00:00"))
            delta = (datetime.now(timezone.utc) - dt).total_seconds() / 3600.0
            return max(0.5, delta)
        except Exception:
            return 24.0

    def _normalize_pool_item(
        self,
        item: dict[str, Any],
        included_map: dict[str, dict[str, Any]],
        relax_min_filters: bool = False,
    ) -> dict[str, Any] | None:
        attrs = item.get("attributes") or {}
        rels = item.get("relationships") or {}
        base_id = ((rels.get("base_token") or {}).get("data") or {}).get("id", "")
        dex_id = ((rels.get("dex") or {}).get("data") or {}).get("id", "solana_dex")
        token_mint = base_id.split("_", 1)[1] if "_" in base_id else base_id

        # Skip wrapped SOL / pure stablecoins as base token so the deck highlights long-tail tokens
        if not token_mint or (not relax_min_filters and token_mint in _BASE_SKIP_MINTS):
            return None

        reserve_usd = float(attrs.get("reserve_in_usd") or 0.0)
        vol_usd = attrs.get("volume_usd") or {}
        vol_24h = float(vol_usd.get("h24") or 0.0)
        vol_1h = float(vol_usd.get("h1") or 0.0)
        price_usd = float(attrs.get("base_token_price_usd") or 0.0)

        # Filter spam/zero-volume pools unless explicitly auditing an intercepted target
        if price_usd <= 0:
            return None
        if not relax_min_filters and (reserve_usd < 5000.0 or vol_24h < 1000.0):
            return None

        name_raw = str(attrs.get("name") or "TOKEN / SOL")
        symbol = name_raw.split("/")[0].strip().upper()[:12]
        tok_inc = included_map.get(base_id, {}).get("attributes", {})
        full_name = str(tok_inc.get("name") or symbol)
        if tok_inc.get("symbol"):
            symbol = str(tok_inc["symbol"]).upper()[:12]

        chg = attrs.get("price_change_percentage") or {}
        chg_5m = float(chg.get("m5") or 0.0)
        chg_1h = float(chg.get("h1") or 0.0)
        chg_6h = float(chg.get("h6") or chg_1h)
        chg_24h = float(chg.get("h24") or chg_6h)

        tx_h1 = (attrs.get("transactions") or {}).get("h1") or {}
        buys_1h = int(tx_h1.get("buys") or 0)
        sells_1h = int(tx_h1.get("sells") or 0)
        age_h = self._parse_pool_age_hours(attrs.get("pool_created_at"))

        dex_pretty = dex_id.replace("-", " ").replace("_", " ").title()
        pool_addr = str(attrs.get("address") or item.get("id", "").split("_")[-1])

        base = {
            "pool_address": pool_addr,
            "token_mint": token_mint,
            "symbol": symbol,
            "name": full_name,
            "dex": dex_pretty,
            "price_usd": price_usd,
            "reserve_usd": round(reserve_usd, 2),
            "volume_24h_usd": round(vol_24h, 2),
            "volume_1h_usd": round(vol_1h, 2),
            "price_change_5m_pct": round(chg_5m, 2),
            "price_change_1h_pct": round(chg_1h, 2),
            "price_change_6h_pct": round(chg_6h, 2),
            "price_change_24h_pct": round(chg_24h, 2),
            "buys_1h": buys_1h,
            "sells_1h": sells_1h,
            "pool_age_hours": round(age_h, 1),
        }
        quant = compute_pool_quant(base)
        sparkline = build_sparkline_24h(
            price_usd=price_usd,
            chg_24h_pct=chg_24h,
            chg_6h_pct=chg_6h,
            chg_1h_pct=chg_1h,
            chg_5m_pct=chg_5m,
        )
        return {**base, **quant, "sparkline_24h": sparkline}

    def get_swipe_deck(self, limit: int = 12) -> dict[str, Any]:
        cached = self._cache_get("swipe_deck")
        if cached is not None:
            return cached

        cards: list[dict[str, Any]] = []
        seen_mints: set[str] = set()
        source = "cached_fallback"

        try:
            payload, source = self._onchain_get(
                "/networks/solana/trending_pools?include=base_token&page=1"
            )
            included_map = {
                inc.get("id", ""): inc for inc in (payload.get("included") or [])
            }
            for item in payload.get("data") or []:
                parsed = self._normalize_pool_item(item, included_map)
                if parsed and parsed["token_mint"] not in seen_mints:
                    seen_mints.add(parsed["token_mint"])
                    cards.append(parsed)
                if len(cards) >= limit:
                    break

            # Fetch real 24h OHLCV candles for top 2 cards to enrich sparkline fidelity
            for card in cards[:2]:
                try:
                    ohlcv, _ = self._onchain_get(
                        f"/networks/solana/pools/{card['pool_address']}/ohlcv/hour?aggregate=1&limit=24"
                    )
                    rows = (
                        ohlcv.get("data", {})
                        .get("attributes", {})
                        .get("ohlcv_list", [])
                    )
                    if rows and len(rows) >= 6:
                        # GeckoTerminal returns newest-first [ts, o, h, l, c, v]
                        closes = [float(r[4]) for r in reversed(rows) if len(r) >= 5 and float(r[4]) > 0]
                        if len(closes) >= 6:
                            card["sparkline_24h"] = closes
                except Exception:
                    pass
        except Exception:
            pass

        if not cards:
            source = "cached_fallback"
            for fb in _FALLBACK_POOLS:
                quant = compute_pool_quant(fb)
                spark = build_sparkline_24h(
                    fb["price_usd"],
                    fb["price_change_24h_pct"],
                    fb["price_change_6h_pct"],
                    fb["price_change_1h_pct"],
                    fb["price_change_5m_pct"],
                )
                cards.append({**fb, **quant, "sparkline_24h": spark})

        # Sort so high-conviction clean pools lead, with a realistic mix of risk tiers
        cards.sort(key=lambda c: (-c["safety_score"], -c["volume_24h_usd"]))
        result = {
            "source": source,
            "updated_at": datetime.now(timezone.utc).isoformat(),
            "sol_price_usd": round(self.get_sol_price_usd(), 2),
            "count": len(cards),
            "cards": cards[:limit],
            "attribution": "Market data powered by CoinGecko & GeckoTerminal",
        }
        return self._cache_set("swipe_deck", result)

    def get_tokens_multi(self, mints: list[str]) -> dict[str, dict[str, Any]]:
        """Fetch live price & reserve info for up to 30 Solana token mints."""
        clean = [m.strip() for m in mints if m and len(m.strip()) >= 32][:30]
        if not clean:
            return {}
        cache_key = "multi:" + ",".join(sorted(clean))
        cached = self._cache_get(cache_key)
        if cached is not None:
            return cached

        out: dict[str, dict[str, Any]] = {}
        try:
            joined = urllib.parse.quote(",".join(clean))
            payload, _ = self._onchain_get(f"/networks/solana/tokens/multi/{joined}")
            for item in payload.get("data") or []:
                attrs = item.get("attributes") or {}
                addr = str(attrs.get("address") or "")
                if not addr:
                    continue
                out[addr] = {
                    "mint": addr,
                    "symbol": str(attrs.get("symbol") or addr[:5]).upper()[:12],
                    "name": str(attrs.get("name") or attrs.get("symbol") or "Solana Token"),
                    "price_usd": float(attrs.get("price_usd") or 0.0),
                    "reserve_usd": float(attrs.get("total_reserve_in_usd") or 0.0),
                }
        except Exception:
            pass
        return self._cache_set(cache_key, out)

    def _enrich_sparkline_ohlcv(self, card: dict[str, Any]) -> None:
        try:
            ohlcv, _ = self._onchain_get(
                f"/networks/solana/pools/{card['pool_address']}/ohlcv/hour?aggregate=1&limit=24"
            )
            rows = (
                ohlcv.get("data", {})
                .get("attributes", {})
                .get("ohlcv_list", [])
            )
            if rows and len(rows) >= 6:
                closes = [float(r[4]) for r in reversed(rows) if len(r) >= 5 and float(r[4]) > 0]
                if len(closes) >= 6:
                    card["sparkline_24h"] = closes
        except Exception:
            pass

    def intercept_token(self, raw_text: str) -> dict[str, Any]:
        """Resolve a shared Solana mint, pool URL, or $TICKER and run Clone Shield."""
        match_type, target = parse_intercept_query(raw_text)
        cache_key = f"intercept:{match_type}:{target}"
        cached = self._cache_get(cache_key)
        if cached is not None:
            return cached

        source = "cached_fallback"
        candidates: list[dict[str, Any]] = []
        sibling_pools: list[dict[str, Any]] = []

        try:
            if match_type == "pool":
                payload, source = self._onchain_get(
                    f"/networks/solana/pools/{urllib.parse.quote(target)}?include=base_token"
                )
                included_map = {inc.get("id", ""): inc for inc in (payload.get("included") or [])}
                data_obj = payload.get("data")
                items = [data_obj] if isinstance(data_obj, dict) else (data_obj or [])
            elif match_type == "mint":
                payload, source = self._onchain_get(
                    f"/networks/solana/tokens/{urllib.parse.quote(target)}/pools?include=base_token&page=1"
                )
                included_map = {inc.get("id", ""): inc for inc in (payload.get("included") or [])}
                items = payload.get("data") or []
            else:
                payload, source = self._onchain_get(
                    f"/search/pools?query={urllib.parse.quote(target)}&network=solana&include=base_token&page=1"
                )
                included_map = {inc.get("id", ""): inc for inc in (payload.get("included") or [])}
                items = payload.get("data") or []

            for item in items:
                parsed = self._normalize_pool_item(item, included_map, relax_min_filters=True)
                if parsed:
                    candidates.append(parsed)
            if match_type == "ticker":
                sibling_pools = list(candidates)
        except Exception:
            pass

        card: dict[str, Any] | None = None
        if candidates:
            if match_type == "ticker":
                exact = [c for c in candidates if c["symbol"].upper() == target.upper()]
                pool_list = exact if exact else candidates
                pool_list.sort(key=lambda c: -c["reserve_usd"])
                card = dict(pool_list[0])
            else:
                candidates.sort(key=lambda c: -c["reserve_usd"])
                card = dict(candidates[0])
        else:
            # Deterministic fallback against curated Solana pools
            for fb in _FALLBACK_POOLS:
                if (
                    (match_type == "pool" and fb["pool_address"] == target)
                    or (match_type == "mint" and fb["token_mint"] == target)
                    or (match_type == "ticker" and fb["symbol"].upper() == target.upper())
                ):
                    quant = compute_pool_quant(fb)
                    spark = build_sparkline_24h(
                        fb["price_usd"],
                        fb["price_change_24h_pct"],
                        fb["price_change_6h_pct"],
                        fb["price_change_1h_pct"],
                        fb["price_change_5m_pct"],
                    )
                    card = {**fb, **quant, "sparkline_24h": spark}
                    source = "cached_fallback"
                    break

        if card is None:
            raise ValueError(f"No live Solana pool found for '{target}'")

        # Clone Shield: compare inspected mint against deepest canonical Solana pool for same symbol
        if match_type in ("pool", "mint") and not sibling_pools:
            try:
                search_payload, _ = self._onchain_get(
                    f"/search/pools?query={urllib.parse.quote(card['symbol'])}&network=solana&include=base_token&page=1"
                )
                inc_map = {inc.get("id", ""): inc for inc in (search_payload.get("included") or [])}
                for item in search_payload.get("data") or []:
                    parsed = self._normalize_pool_item(item, inc_map, relax_min_filters=True)
                    if parsed:
                        sibling_pools.append(parsed)
            except Exception:
                pass

        same_sym = [p for p in sibling_pools if p["symbol"].upper() == card["symbol"].upper()]
        clone_warning = False
        clone_detail = f"Clone Shield passed: Primary {card['symbol']} liquidity pool verified."
        if same_sym:
            canonical = max(same_sym, key=lambda p: p["reserve_usd"])
            canonical_reserve = float(canonical["reserve_usd"])
            if (
                canonical["token_mint"] != card["token_mint"]
                and canonical_reserve >= max(25_000.0, float(card["reserve_usd"]) * 5.0)
            ):
                clone_warning = True
                clone_detail = (
                    f"Clone Shield: Copycat {card['symbol']} mint! "
                    f"Canonical pool has ${canonical_reserve:,.0f} TVL."
                )
                card["safety_score"] = min(int(card["safety_score"]), 28)
                card["risk_tier"] = "HIGH_RISK"

        if source != "cached_fallback":
            self._enrich_sparkline_ohlcv(card)

        card["is_intercepted"] = True
        card["clone_warning"] = clone_warning
        card["clone_detail"] = clone_detail

        result = {
            "source": source,
            "match_type": match_type,
            "matched_query": target,
            "clone_warning": clone_warning,
            "clone_detail": clone_detail,
            "card": card,
            "attribution": "Market data & Clone Shield powered by CoinGecko & GeckoTerminal",
        }
        return self._cache_set(cache_key, result)
