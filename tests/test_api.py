"""Unit & loopback HTTP integration tests for SeekerFlow CoinGecko Quant Proxy."""
from __future__ import annotations

import base64
import json
import threading
import unittest
import urllib.request

from seekerflow_proxy.app import create_server
from seekerflow_proxy.coingecko import parse_intercept_query
from seekerflow_proxy.config import Config
from seekerflow_proxy.quant import (
    SOL_ACCOUNT_RENT_SOL,
    compute_pool_quant,
    compute_sweep_plan,
)
from seekerflow_proxy.solana_tx import (
    base58_decode,
    base58_encode,
    build_memo_transaction,
    verify_signed_transaction,
)

SAMPLE_WALLET = base58_encode(bytes(range(1, 33)))


class TestSeekerFlowQuantAndTx(unittest.TestCase):
    def test_pool_quant_safety_and_half_kelly(self) -> None:
        healthy = compute_pool_quant(
            {
                "reserve_usd": 850_000,
                "volume_24h_usd": 1_200_000,
                "volume_1h_usd": 80_000,
                "price_change_1h_pct": 2.8,
                "price_change_24h_pct": 9.5,
                "buys_1h": 140,
                "sells_1h": 100,
                "pool_age_hours": 120,
            }
        )
        self.assertGreaterEqual(healthy["safety_score"], 75)
        self.assertFalse(healthy["wash_flag"])
        self.assertFalse(healthy["honeypot_risk"])
        self.assertIn(healthy["recommended_preset_usd"], (10, 25, 50))
        self.assertGreater(healthy["est_impact_bps"], 25.0)

        honeypot = compute_pool_quant(
            {
                "reserve_usd": 15_000,
                "volume_24h_usd": 400_000,
                "volume_1h_usd": 50_000,
                "price_change_1h_pct": 45.0,
                "price_change_24h_pct": 120.0,
                "buys_1h": 42,
                "sells_1h": 0,
                "pool_age_hours": 1.0,
            }
        )
        self.assertTrue(honeypot["honeypot_risk"])
        self.assertTrue(honeypot["wash_flag"])
        self.assertLessEqual(honeypot["safety_score"], 25)

    def test_sweep_plan_filters_traps_and_reclaims_rent(self) -> None:
        plan = compute_sweep_plan(
            [
                {
                    "mint": "MintGood11111111111111111111111111111111111",
                    "symbol": "BONK",
                    "ui_amount": 100_000,
                    "price_usd": 0.00003,
                    "reserve_usd": 1_000_000,
                    "entry_usd": 2.5,
                },
                {
                    "mint": "MintTrap11111111111111111111111111111111111",
                    "symbol": "SCAM",
                    "ui_amount": 999_999,
                    "price_usd": 0.001,
                    "reserve_usd": 100,
                    "honeypot_risk": True,
                },
            ],
            sol_price_usd=150.0,
        )
        self.assertEqual(plan["summary"]["sweepable_count"], 1)
        self.assertEqual(plan["summary"]["traps_blocked_count"], 1)
        self.assertAlmostEqual(
            plan["summary"]["rent_reclaim_sol"], SOL_ACCOUNT_RENT_SOL, places=5
        )
        statuses = {t["symbol"]: t["status"] for t in plan["tokens"]}
        self.assertEqual(statuses["BONK"], "SWEEP_READY")
        self.assertEqual(statuses["SCAM"], "TRAP_FILTERED")

    def test_solana_wire_transaction_build_and_verify(self) -> None:
        bh = base58_encode(bytes([7] * 32))
        built = build_memo_transaction(
            SAMPLE_WALLET,
            "SeekerFlow|SWIPE_IN|BONK|$25.00",
            rpc_url="http://127.0.0.1:1",
            blockhash_override=bh,
        )
        raw = bytearray(base64.b64decode(built["unsigned_tx_base64"]))
        self.assertEqual(raw[0], 1)
        self.assertEqual(bytes(raw[1:65]), b"\x00" * 64)
        self.assertEqual(bytes(raw[69:101]), base58_decode(SAMPLE_WALLET))

        # Unsigned tx must fail verification
        with self.assertRaises(ValueError):
            verify_signed_transaction(built["unsigned_tx_base64"], SAMPLE_WALLET)

        # Simulate 64-byte Ed25519 signature written by MWA wallet
        raw[1:65] = bytes([(i * 7 + 3) % 256 for i in range(64)])
        signed_b64 = base64.b64encode(bytes(raw)).decode("ascii")
        verified = verify_signed_transaction(signed_b64, SAMPLE_WALLET)
        self.assertTrue(verified["verified"])
        self.assertGreater(len(verified["signature"]), 60)
        self.assertEqual(len(verified["receipt_sha256"]), 64)

    def test_parse_intercept_query(self) -> None:
        self.assertEqual(
            parse_intercept_query("https://www.geckoterminal.com/solana/pools/58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2"),
            ("pool", "58oQChx4yWmvKdwLLZzBi4ChoCc2fqCUWBkwMihLYQo2"),
        )
        self.assertEqual(
            parse_intercept_query("Check this CA DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263 🚀"),
            ("mint", "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263"),
        )
        self.assertEqual(
            parse_intercept_query("Aping $BONK on Solana!"),
            ("ticker", "BONK"),
        )


class TestSeekerFlowHttpApi(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cfg = Config(
            host="127.0.0.1",
            port=0,
            coingecko_api_key="",
            coingecko_api_tier="public",
            solana_rpc_url="https://api.mainnet-beta.solana.com",
        )
        cls.server = create_server(cfg)
        cls.port = cls.server.server_address[1]
        cls.thread = threading.Thread(target=cls.server.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls) -> None:
        cls.server.shutdown()
        cls.server.server_close()

    def _get(self, path: str) -> dict:
        with urllib.request.urlopen(f"http://127.0.0.1:{self.port}{path}", timeout=12) as r:
            return json.loads(r.read().decode("utf-8"))

    def _post(self, path: str, payload: dict) -> dict:
        req = urllib.request.Request(
            f"http://127.0.0.1:{self.port}{path}",
            data=json.dumps(payload).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(req, timeout=12) as r:
            return json.loads(r.read().decode("utf-8"))

    def test_health_deck_scan_and_tx_endpoints(self) -> None:
        health = self._get("/api/health")
        self.assertTrue(health["ok"])
        self.assertEqual(health["service"], "seekerflow-proxy")

        deck = self._get("/api/deck")
        self.assertGreaterEqual(deck["count"], 4)
        first = deck["cards"][0]
        self.assertIn("safety_score", first)
        self.assertIn("half_kelly_usd", first)
        self.assertGreaterEqual(len(first["sparkline_24h"]), 6)

        scan = self._post(
            "/api/wallet/scan",
            {
                "wallet": SAMPLE_WALLET,
                "include_demo_bags": True,
                "swiped_positions": [
                    {
                        "token_mint": first["token_mint"],
                        "symbol": first["symbol"],
                        "name": first["name"],
                        "entry_usd": 25.0,
                        "entry_price_usd": first["price_usd"],
                        "reserve_usd": first["reserve_usd"],
                    }
                ],
            },
        )
        self.assertGreaterEqual(scan["summary"]["sweepable_count"], 1)
        self.assertGreaterEqual(scan["summary"]["traps_blocked_count"], 1)

        built = self._post(
            "/api/tx/build-entry",
            {
                "wallet": SAMPLE_WALLET,
                "symbol": first["symbol"],
                "stake_usd": 25.0,
                "safety_score": first["safety_score"],
            },
        )
        self.assertIn("unsigned_tx_base64", built)
        self.assertEqual(built["action"], "SWIPE_IN")

        intercepted = self._post(
            "/api/intercept",
            {"query": "Aping $BONK on Solana!"},
        )
        self.assertEqual(intercepted["match_type"], "ticker")
        self.assertEqual(intercepted["matched_query"], "BONK")
        self.assertIn("clone_warning", intercepted)
        self.assertTrue(intercepted["card"]["is_intercepted"])
        self.assertEqual(intercepted["card"]["symbol"].upper(), "BONK")
        self.assertIn("safety_score", intercepted["card"])


if __name__ == "__main__":
    unittest.main()
