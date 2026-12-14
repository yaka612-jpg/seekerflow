"""SeekerFlow HTTP JSON API & Showcase Landing Page."""
from __future__ import annotations

import json
import os
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any
from urllib.parse import urlparse

from . import __version__
from .coingecko import DEMO_DUST_MINTS, CoinGeckoClient
from .config import Config, load_config
from .quant import compute_sweep_plan
from .solana_tx import (
    build_memo_transaction,
    scan_wallet_spl_tokens,
    verify_signed_transaction,
)


def _render_landing_html(config: Config, deck: dict[str, Any]) -> str:
    tier_label = (
        "CoinGecko Pro API Active"
        if config.coingecko_api_key and config.coingecko_api_tier == "pro"
        else f"CoinGecko / GeckoTerminal ({config.coingecko_api_tier.upper()})"
    )
    cards_html = ""
    for c in (deck.get("cards") or [])[:5]:
        chg = c.get("price_change_24h_pct", 0.0)
        chg_color = "#14F195" if chg >= 0 else "#FF5A79"
        cards_html += (
            f"<tr>"
            f"<td><strong>{c['symbol']}</strong> <span style='color:#94A3B8;font-size:12px'>{c['dex']}</span></td>"
            f"<td>${c['price_usd']:.6g}</td>"
            f"<td style='color:{chg_color}'>{chg:+.1f}%</td>"
            f"<td><strong>{c['safety_score']}/100</strong></td>"
            f"<td>${c['half_kelly_usd']:.0f}</td>"
            f"<td>{c['est_impact_bps']} bps</td>"
            f"</tr>"
        )

    return f"""<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>SeekerFlow — Swipe In. Sweep Out. | Solana Seeker Native App</title>
  <style>
    :root {{ --bg:#070B14; --card:#101829; --border:#1E293B; --green:#14F195; --violet:#9945FF; --cg:#8DC647; --text:#F8FAFC; --muted:#94A3B8; }}
    * {{ box-sizing:border-box; }}
    body {{ margin:0; font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Inter,sans-serif; background:radial-gradient(circle at 15% 10%, rgba(153,69,255,.18), transparent 40%), radial-gradient(circle at 85% 15%, rgba(20,241,149,.14), transparent 38%), var(--bg); color:var(--text); line-height:1.5; }}
    .wrap {{ max-width:980px; margin:0 auto; padding:36px 20px 64px; }}
    .badge {{ display:inline-flex; align-items:center; gap:8px; padding:6px 12px; border-radius:999px; background:rgba(20,241,149,.12); border:1px solid rgba(20,241,149,.35); color:var(--green); font-size:13px; font-weight:600; }}
    h1 {{ font-size:44px; margin:16px 0 8px; letter-spacing:-0.03em; }}
    .sub {{ color:var(--muted); font-size:18px; max-width:680px; margin:0 0 24px; }}
    .cta-row {{ display:flex; flex-wrap:wrap; gap:12px; margin-bottom:32px; }}
    .btn {{ display:inline-flex; align-items:center; gap:8px; padding:12px 20px; border-radius:12px; font-weight:700; text-decoration:none; font-size:15px; }}
    .btn-primary {{ background:linear-gradient(135deg, var(--green), #00C2FF); color:#041019; }}
    .btn-secondary {{ background:var(--card); color:var(--text); border:1px solid var(--border); }}
    .grid {{ display:grid; grid-template-columns:repeat(auto-fit, minmax(260px, 1fr)); gap:16px; margin-bottom:28px; }}
    .card {{ background:var(--card); border:1px solid var(--border); border-radius:16px; padding:20px; }}
    .card h3 {{ margin:0 0 8px; font-size:17px; color:var(--green); }}
    .card p {{ margin:0; color:var(--muted); font-size:14px; }}
    table {{ width:100%; border-collapse:collapse; font-size:14px; }}
    th, td {{ text-align:left; padding:12px 10px; border-bottom:1px solid var(--border); }}
    th {{ color:var(--muted); font-weight:600; font-size:12px; text-transform:uppercase; }}
    footer {{ margin-top:32px; padding-top:18px; border-top:1px solid var(--border); color:var(--muted); font-size:13px; display:flex; justify-content:space-between; flex-wrap:wrap; gap:10px; }}
    .cg {{ color:var(--cg); font-weight:600; }}
  </style>
</head>
<body>
  <div class="wrap">
    <span class="badge">● {tier_label} · Zero API Keys in APK</span>
    <h1>SeekerFlow</h1>
    <p class="sub"><strong>Swipe In. Sweep Out.</strong> — Native Kotlin + Jetpack Compose Android app for Solana Seeker with Mobile Wallet Adapter (MWA 2.0), Half-Kelly long-tail micro-entry sizing, and 1-tap SPL dust &amp; rent-reclaim batch sweeping.</p>
    <div class="cta-row">
      <a class="btn btn-primary" href="https://github.com/yaka612-jpg/seekerflow/releases/latest/download/SeekerFlow-v1.1.0.apk">⬇ Download Android APK (v{__version__})</a>
      <a class="btn btn-secondary" href="https://github.com/yaka612-jpg/seekerflow">GitHub Source (Kotlin + Compose)</a>
      <a class="btn btn-secondary" href="/api/deck">Live /api/deck JSON</a>
    </div>
    <div class="grid">
      <div class="card">
        <h3>Tab 1 · Swipe In &amp; Share-Sheet Intercept</h3>
        <p>Tinder-style gesture deck plus native Android Share Sheet (<code>ACTION_SEND</code>) &amp; Clone Shield (<code>POST /api/intercept</code>) — share any CA or $TICKER from X/Telegram for instant CoinGecko safety &amp; Half-Kelly MWA entry.</p>
      </div>
      <div class="card">
        <h3>Tab 2 · Sweep Out (Rent Reclaim)</h3>
        <p>Scans MWA wallet bags &amp; swiped positions, auto-blocks zero-liquidity traps, and calculates net SOL + 0.00203928 SOL rent reclaimed per closed SPL token account.</p>
      </div>
      <div class="card">
        <h3>100% Native Seeker Security</h3>
        <p>Zero WebViews, zero PWAs, zero bundled API keys. All CoinGecko Pro requests terminate here while Solana wire transactions are signed locally via MWA 2.0.</p>
      </div>
    </div>
    <div class="card">
      <h3 style="color:#F8FAFC;margin-bottom:12px;">Live Solana Long-Tail Swipe Deck Preview ({deck.get('count', 0)} Pools · SOL ${deck.get('sol_price_usd', 0):.2f})</h3>
      <table>
        <thead>
          <tr><th>Pool</th><th>Price</th><th>24h</th><th>Safety</th><th>Half-Kelly</th><th>Impact</th></tr>
        </thead>
        <tbody>{cards_html}</tbody>
      </table>
    </div>
    <footer>
      <span><span class="cg">Powered by CoinGecko &amp; GeckoTerminal</span> · Solana Mobile Wallet Adapter 2.0</span>
      <span>SeekerFlow Backend Proxy v{__version__} · Source: {deck.get('source', 'live')}</span>
    </footer>
  </div>
</body>
</html>"""


def make_handler(config: Config, cg_client: CoinGeckoClient):
    class SeekerFlowHandler(BaseHTTPRequestHandler):
        def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
            pass

        def _send_json(self, payload: dict[str, Any], status: int = HTTPStatus.OK) -> None:
            raw = json.dumps(payload).encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "application/json; charset=utf-8")
            self.send_header("Access-Control-Allow-Origin", "*")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def _send_html(self, html: str, status: int = HTTPStatus.OK) -> None:
            raw = html.encode("utf-8")
            self.send_response(status)
            self.send_header("Content-Type", "text/html; charset=utf-8")
            self.send_header("Content-Length", str(len(raw)))
            self.end_headers()
            self.wfile.write(raw)

        def _read_json_body(self) -> dict[str, Any]:
            length = int(self.headers.get("Content-Length", "0") or "0")
            if length <= 0:
                return {}
            raw = self.rfile.read(min(length, 512_000))
            return json.loads(raw.decode("utf-8"))

        def do_OPTIONS(self) -> None:
            self.send_response(HTTPStatus.NO_CONTENT)
            self.send_header("Access-Control-Allow-Origin", "*")
            self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
            self.send_header("Access-Control-Allow-Headers", "Content-Type")
            self.end_headers()

        def do_GET(self) -> None:
            path = urlparse(self.path).path
            if path == "/" or path == "/index.html":
                deck = cg_client.get_swipe_deck(limit=8)
                self._send_html(_render_landing_html(config, deck))
                return
            if path == "/api/health":
                self._send_json(
                    {
                        "ok": True,
                        "service": "seekerflow-proxy",
                        "version": __version__,
                        "coingecko_tier": config.coingecko_api_tier,
                        "coingecko_key_configured": bool(config.coingecko_api_key),
                    }
                )
                return
            if path == "/api/deck":
                deck = cg_client.get_swipe_deck(limit=12)
                self._send_json(deck)
                return
            self._send_json({"error": "Not found"}, status=HTTPStatus.NOT_FOUND)

        def do_POST(self) -> None:
            path = urlparse(self.path).path
            try:
                body = self._read_json_body()
            except Exception as e:
                self._send_json({"error": f"Invalid JSON: {e}"}, status=HTTPStatus.BAD_REQUEST)
                return

            try:
                if path == "/api/intercept":
                    self._handle_intercept(body)
                    return
                if path == "/api/wallet/scan":
                    self._handle_wallet_scan(body)
                    return
                if path == "/api/tx/build-entry":
                    self._handle_build_entry(body)
                    return
                if path == "/api/tx/build-sweep":
                    self._handle_build_sweep(body)
                    return
                if path == "/api/tx/verify":
                    self._handle_verify(body)
                    return
                self._send_json({"error": "Not found"}, status=HTTPStatus.NOT_FOUND)
            except ValueError as e:
                self._send_json({"error": str(e)}, status=HTTPStatus.BAD_REQUEST)
            except Exception as e:
                self._send_json({"error": str(e)}, status=HTTPStatus.INTERNAL_SERVER_ERROR)

        def _handle_intercept(self, body: dict[str, Any]) -> None:
            query = str(body.get("query") or body.get("text") or "").strip()
            if not query:
                raise ValueError("Missing query text")
            self._send_json(cg_client.intercept_token(query))

        def _handle_wallet_scan(self, body: dict[str, Any]) -> None:
            wallet = str(body.get("wallet") or "").strip()
            swiped = body.get("swiped_positions") or []
            include_demo_bags = bool(body.get("include_demo_bags", True))

            sol_price = cg_client.get_sol_price_usd()
            onchain_raw = scan_wallet_spl_tokens(config.solana_rpc_url, wallet) if wallet else []

            # Collect all mints to enrich via live CoinGecko multi-token endpoint
            mints_to_fetch: list[str] = [t["mint"] for t in onchain_raw]
            for pos in swiped:
                if pos.get("token_mint"):
                    mints_to_fetch.append(str(pos["token_mint"]))
            if include_demo_bags and len(onchain_raw) == 0:
                mints_to_fetch.extend([m[0] for m in DEMO_DUST_MINTS])

            live_meta = cg_client.get_tokens_multi(mints_to_fetch)
            candidates: list[dict[str, Any]] = []
            seen_keys: set[str] = set()

            # 1. Swiped-In session positions (highest priority at top of Sweep Out!)
            for pos in swiped:
                mint = str(pos.get("token_mint") or "")
                sym = str(pos.get("symbol") or "TOKEN")
                entry_usd = float(pos.get("entry_usd") or 25.0)
                entry_price = float(pos.get("entry_price_usd") or 0.0)
                meta = live_meta.get(mint, {})
                live_px = float(meta.get("price_usd") or entry_price or 0.01)
                reserve_usd = float(meta.get("reserve_usd") or pos.get("reserve_usd") or 250000.0)
                ui_amount = entry_usd / max(entry_price or live_px, 1e-12)
                key = f"swiped:{mint}"
                if key in seen_keys:
                    continue
                seen_keys.add(key)
                candidates.append(
                    {
                        "mint": mint,
                        "symbol": sym,
                        "name": str(pos.get("name") or meta.get("name") or sym),
                        "ui_amount": round(ui_amount, 6),
                        "price_usd": live_px,
                        "reserve_usd": reserve_usd,
                        "entry_usd": entry_usd,
                        "origin": "SWIPED_IN",
                    }
                )

            # 2. Real on-chain SPL accounts from Solana RPC
            for acc in onchain_raw:
                mint = acc["mint"]
                meta = live_meta.get(mint, {})
                candidates.append(
                    {
                        "mint": mint,
                        "symbol": str(meta.get("symbol") or mint[:5]),
                        "name": str(meta.get("name") or "SPL Token"),
                        "ui_amount": acc["ui_amount"],
                        "price_usd": float(meta.get("price_usd") or 0.0),
                        "reserve_usd": float(meta.get("reserve_usd") or 0.0),
                        "origin": "ONCHAIN_SPL",
                    }
                )

            # 3. Demo long-tail dust/airdrop bags when testing with 0-balance FakeWallet
            if include_demo_bags and len(onchain_raw) == 0:
                fallback_px = {
                    "BONK": (0.0000248, 1_480_000.0),
                    "JUP": (0.89, 1_850_000.0),
                    "WIF": (1.62, 920_000.0),
                }
                for mint, sym, name, amt in DEMO_DUST_MINTS:
                    if f"swiped:{mint}" in seen_keys:
                        continue
                    meta = live_meta.get(mint, {})
                    fb_px, fb_res = fallback_px[sym]
                    candidates.append(
                        {
                            "mint": mint,
                            "symbol": sym,
                            "name": name,
                            "ui_amount": amt,
                            "price_usd": float(meta.get("price_usd") or fb_px),
                            "reserve_usd": float(meta.get("reserve_usd") or fb_res),
                            "origin": "DEMO_DUST",
                        }
                    )
                # Always include 1 realistic zero-liquidity spam airdrop to demonstrate Trap Filter
                candidates.append(
                    {
                        "mint": "Trap111111111111111111111111111111111111111",
                        "symbol": "FREEAIR",
                        "name": "Claim-Bonus-SOL (Spam Airdrop)",
                        "ui_amount": 50000.0,
                        "price_usd": 0.0002,
                        "reserve_usd": 120.0,
                        "honeypot_risk": True,
                        "origin": "DEMO_TRAP",
                    }
                )

            plan = compute_sweep_plan(candidates, sol_price_usd=sol_price)
            self._send_json(
                {
                    "wallet": wallet,
                    "onchain_spl_count": len(onchain_raw),
                    "demo_bags_included": include_demo_bags and len(onchain_raw) == 0,
                    **plan,
                    "attribution": "Valuations & pool depth powered by CoinGecko & GeckoTerminal",
                }
            )

        def _handle_build_entry(self, body: dict[str, Any]) -> None:
            wallet = str(body.get("wallet") or "").strip()
            symbol = str(body.get("symbol") or "TOKEN").strip()[:16]
            stake_usd = float(body.get("stake_usd") or 25.0)
            safety_score = int(body.get("safety_score") or 75)
            memo = f"SeekerFlow|SWIPE_IN|{symbol}|${stake_usd:.2f}|safety={safety_score}"
            tx_info = build_memo_transaction(wallet, memo, config.solana_rpc_url)
            self._send_json(
                {
                    "action": "SWIPE_IN",
                    "symbol": symbol,
                    "stake_usd": round(stake_usd, 2),
                    **tx_info,
                }
            )

        def _handle_build_sweep(self, body: dict[str, Any]) -> None:
            wallet = str(body.get("wallet") or "").strip()
            symbols = [str(s)[:12] for s in (body.get("symbols") or [])][:10]
            net_sol = float(body.get("net_sol") or 0.0)
            rent_sol = float(body.get("rent_reclaim_sol") or 0.0)
            sym_csv = ",".join(symbols) if symbols else "DUST"
            memo = (
                f"SeekerFlow|BATCH_SWEEP|n={len(symbols)}|{sym_csv}"
                f"|net={net_sol:.5f}SOL|rent={rent_sol:.5f}SOL"
            )
            tx_info = build_memo_transaction(wallet, memo, config.solana_rpc_url)
            self._send_json(
                {
                    "action": "BATCH_SWEEP",
                    "token_count": len(symbols),
                    "net_sol": round(net_sol, 6),
                    "rent_reclaim_sol": round(rent_sol, 6),
                    **tx_info,
                }
            )

        def _handle_verify(self, body: dict[str, Any]) -> None:
            signed_tx_b64 = str(body.get("signed_tx_base64") or "").strip()
            wallet = str(body.get("wallet") or "").strip()
            result = verify_signed_transaction(signed_tx_b64, wallet)
            self._send_json(result)

    return SeekerFlowHandler


def create_server(config: Config | None = None) -> ThreadingHTTPServer:
    cfg = config or load_config()
    cg = CoinGeckoClient(cfg)
    handler_cls = make_handler(cfg, cg)
    return ThreadingHTTPServer((cfg.host, cfg.port), handler_cls)


def run_server() -> None:
    cfg = load_config()
    srv = create_server(cfg)
    print(f"SeekerFlow Proxy v{__version__} listening on http://{cfg.host}:{cfg.port}")
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        srv.server_close()
