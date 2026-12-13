"""Quantitative engines for SeekerFlow:
1. 4-Factor Pool Liquidity Safety Score (0-100)
2. Fractional Half-Kelly Micro-Sizing & Constant-Product Slippage (bps)
3. Optimal Batch Sweep & SPL Token Account Rent-Reclaim Optimizer
"""
from __future__ import annotations

import math
from typing import Any

SOL_ACCOUNT_RENT_LAMPORTS = 2_039_280
SOL_ACCOUNT_RENT_SOL = SOL_ACCOUNT_RENT_LAMPORTS / 1_000_000_000  # 0.00203928 SOL
MICRO_BANKROLL_USD = 150.0


def _clamp(val: float, lo: float, hi: float) -> float:
    return max(lo, min(hi, val))


def build_sparkline_24h(
    price_usd: float,
    chg_24h_pct: float,
    chg_6h_pct: float,
    chg_1h_pct: float,
    chg_5m_pct: float,
    ohlcv_closes: list[float] | None = None,
) -> list[float]:
    """Return 24 hourly close points using real OHLCV when available, else
    smoothly interpolated from real CoinGecko/GeckoTerminal price change anchors."""
    if ohlcv_closes and len(ohlcv_closes) >= 6:
        pts = [float(x) for x in ohlcv_closes if float(x) > 0]
        if len(pts) >= 6:
            return pts[-24:]

    p_now = max(float(price_usd), 1e-12)

    def _past(pct: float) -> float:
        denom = 1.0 + _clamp(pct, -95.0, 5000.0) / 100.0
        return p_now / max(denom, 0.05)

    # Anchor points: (hour_index 0..24, price)
    anchors = [
        (0.0, _past(chg_24h_pct)),
        (18.0, _past(chg_6h_pct)),
        (23.0, _past(chg_1h_pct)),
        (23.9, _past(chg_5m_pct)),
        (24.0, p_now),
    ]
    # Piecewise linear interpolation + gentle sinusoidal micro-structure
    out: list[float] = []
    for h in range(25):
        hf = float(h)
        val = p_now
        for i in range(len(anchors) - 1):
            t0, y0 = anchors[i]
            t1, y1 = anchors[i + 1]
            if t0 <= hf <= t1:
                frac = 0.0 if t1 == t0 else (hf - t0) / (t1 - t0)
                # Smoothstep easing
                s = frac * frac * (3.0 - 2.0 * frac)
                val = y0 + (y1 - y0) * s
                break
        out.append(round(val, 10))
    return out


def compute_pool_quant(pool: dict[str, Any]) -> dict[str, Any]:
    """Compute 4-Factor Safety Score, Half-Kelly Micro-Sizing, and Impact bps."""
    reserve_usd = max(float(pool.get("reserve_usd", 0.0) or 0.0), 0.0)
    vol_24h = max(float(pool.get("volume_24h_usd", 0.0) or 0.0), 0.0)
    vol_1h = max(float(pool.get("volume_1h_usd", 0.0) or 0.0), 0.0)
    chg_1h = float(pool.get("price_change_1h_pct", 0.0) or 0.0)
    chg_24h = float(pool.get("price_change_24h_pct", 0.0) or 0.0)
    buys_1h = max(int(pool.get("buys_1h", 0) or 0), 0)
    sells_1h = max(int(pool.get("sells_1h", 0) or 0), 0)
    age_hours = max(float(pool.get("pool_age_hours", 12.0) or 12.0), 0.5)

    # 1. Depth score (0-35): $1k -> 0, $1M+ -> 35
    if reserve_usd <= 1000.0:
        depth_score = 0.0
    else:
        depth_score = 35.0 * min(1.0, math.log10(reserve_usd / 1000.0) / 3.0)

    # 2. Velocity health (0-25): penalize dead pools (<0.05x) & wash-trade spikes (>12x)
    vel_ratio = vol_24h / max(reserve_usd, 1.0)
    wash_flag = vel_ratio > 12.0
    if vel_ratio < 0.05:
        vel_score = 25.0 * (vel_ratio / 0.05) * 0.5
    elif vel_ratio <= 4.0:
        vel_score = 25.0
    elif vel_ratio <= 12.0:
        vel_score = 25.0 - ((vel_ratio - 4.0) / 8.0) * 10.0
    else:
        vel_score = max(4.0, 15.0 - min(11.0, (vel_ratio - 12.0) * 0.8))

    # 3. Order-flow balance (0-20)
    total_tx = buys_1h + sells_1h
    honeypot_risk = sells_1h == 0 and buys_1h > 15
    if total_tx == 0:
        buy_ratio = 0.5
        flow_score = 8.0
    else:
        buy_ratio = buys_1h / total_tx
        if honeypot_risk:
            flow_score = 2.0
        elif 0.48 <= buy_ratio <= 0.72:
            flow_score = 20.0
        elif buy_ratio > 0.72:
            flow_score = max(6.0, 20.0 - (buy_ratio - 0.72) * 40.0)
        elif buy_ratio >= 0.30:
            flow_score = 10.0 + ((buy_ratio - 0.30) / 0.18) * 10.0
        else:
            flow_score = max(3.0, (buy_ratio / 0.30) * 10.0)

    # 4. Age resilience (0-20)
    age_score = 20.0 * min(1.0, math.sqrt(age_hours / 72.0))

    safety_score = int(round(_clamp(depth_score + vel_score + flow_score + age_score, 0.0, 100.0)))
    if honeypot_risk:
        safety_score = min(safety_score, 25)
    elif wash_flag:
        safety_score = min(safety_score, 58)

    if safety_score >= 75:
        risk_tier = "LOW_RISK"
    elif safety_score >= 52:
        risk_tier = "MODERATE"
    else:
        risk_tier = "HIGH_RISK"

    # Fractional Half-Kelly Optimal Micro-Stake
    # Bounded hourly drift signal from momentum + order-flow imbalance
    ofi = buy_ratio - 0.5  # [-0.5, +0.5]
    drift_mu = _clamp((chg_1h / 100.0) * 0.35 + ofi * 0.08 + (safety_score - 50) * 0.0005, -0.05, 0.12)
    sigma_h = max(0.03, abs(chg_24h) / 100.0 / math.sqrt(24.0))
    if drift_mu <= 0.002 or honeypot_risk:
        kelly_frac = 0.067  # Minimum $10 probe on low/negative drift
    else:
        raw_half_kelly = 0.5 * (drift_mu / (sigma_h * sigma_h))
        kelly_frac = _clamp(raw_half_kelly, 0.067, 0.35)

    # Cap by constant-product <= 25 bps pool depth constraint
    depth_cap_usd = max(10.0, 0.0025 * reserve_usd / 2.0)
    half_kelly_usd = round(min(MICRO_BANKROLL_USD * kelly_frac, depth_cap_usd, 55.0), 2)
    half_kelly_usd = max(10.0, half_kelly_usd)

    if half_kelly_usd >= 38.0 and safety_score >= 68:
        recommended_preset = 50
    elif half_kelly_usd >= 18.0 and safety_score >= 48:
        recommended_preset = 25
    else:
        recommended_preset = 10

    def _impact_bps(stake_usd: float) -> float:
        if reserve_usd <= 1.0:
            return 1500.0
        # Constant-product slippage + 25 bps AMM fee tier
        return round(min(1500.0, 10000.0 * (stake_usd / reserve_usd) + 25.0), 1)

    return {
        "safety_score": safety_score,
        "risk_tier": risk_tier,
        "wash_flag": wash_flag,
        "honeypot_risk": honeypot_risk,
        "velocity_ratio": round(vel_ratio, 2),
        "buy_ratio_1h": round(buy_ratio, 3),
        "half_kelly_usd": half_kelly_usd,
        "recommended_preset_usd": recommended_preset,
        "est_impact_bps_10": _impact_bps(10.0),
        "est_impact_bps_25": _impact_bps(25.0),
        "est_impact_bps_50": _impact_bps(50.0),
        "est_impact_bps": _impact_bps(float(recommended_preset)),
        "score_breakdown": {
            "depth": round(depth_score, 1),
            "velocity": round(vel_score, 1),
            "order_flow": round(flow_score, 1),
            "age": round(age_score, 1),
        },
        "volume_1h_usd": round(vol_1h, 2),
    }


def compute_sweep_plan(
    tokens: list[dict[str, Any]],
    sol_price_usd: float,
) -> dict[str, Any]:
    """Evaluate wallet bags & swiped positions for optimal batch sweep to SOL."""
    sol_px = max(float(sol_price_usd or 150.0), 1.0)
    evaluated: list[dict[str, Any]] = []

    sweepable_count = 0
    traps_blocked_count = 0
    total_gross_usd = 0.0
    total_weighted_friction_num = 0.0
    total_rent_sol = 0.0
    total_net_sol = 0.0

    for tok in tokens:
        ui_amount = max(float(tok.get("ui_amount", 0.0) or 0.0), 0.0)
        price_usd = max(float(tok.get("price_usd", 0.0) or 0.0), 0.0)
        reserve_usd = max(float(tok.get("reserve_usd", 0.0) or 0.0), 0.0)
        honeypot_risk = bool(tok.get("honeypot_risk", False))
        gross_usd = ui_amount * price_usd

        entry_usd = tok.get("entry_usd")
        pnl_pct: float | None = None
        if entry_usd is not None and float(entry_usd) > 0:
            pnl_pct = round(((gross_usd - float(entry_usd)) / float(entry_usd)) * 100.0, 2)

        is_trap = (
            honeypot_risk
            or reserve_usd < 1500.0
            or (gross_usd > 0.0 and (gross_usd / max(reserve_usd, 1.0)) > 0.15)
        )

        if is_trap:
            traps_blocked_count += 1
            reason = (
                "Honeypot sell-lock detected"
                if honeypot_risk
                else "Zero/low pool liquidity trap (<$1.5k depth)"
            )
            evaluated.append(
                {
                    **tok,
                    "gross_usd": round(gross_usd, 4),
                    "pnl_pct": pnl_pct,
                    "status": "TRAP_FILTERED",
                    "sweepable": False,
                    "selected": False,
                    "friction_bps": 1500.0,
                    "rent_reclaim_sol": 0.0,
                    "net_sol": 0.0,
                    "reason": reason,
                }
            )
            continue

        friction_bps = round(
            min(1500.0, 30.0 + 10000.0 * (gross_usd / max(reserve_usd, 1.0))), 1
        )
        net_swap_usd = gross_usd * (1.0 - friction_bps / 10000.0)
        net_swap_sol = net_swap_usd / sol_px
        rent_reclaim_sol = SOL_ACCOUNT_RENT_SOL
        total_tok_sol = net_swap_sol + rent_reclaim_sol

        if total_tok_sol > 0.0005:
            status = "SWEEP_READY"
            sweepable = True
            sweepable_count += 1
            total_gross_usd += gross_usd
            total_weighted_friction_num += gross_usd * friction_bps
            total_rent_sol += rent_reclaim_sol
            total_net_sol += total_tok_sol
            reason = f"Liquid pool · +{rent_reclaim_sol:.5f} SOL rent reclaim"
        else:
            status = "DUST_SKIP"
            sweepable = False
            reason = "Below minimum economic sweep threshold"

        evaluated.append(
            {
                **tok,
                "gross_usd": round(gross_usd, 4),
                "pnl_pct": pnl_pct,
                "status": status,
                "sweepable": sweepable,
                "selected": sweepable,
                "friction_bps": friction_bps,
                "rent_reclaim_sol": round(rent_reclaim_sol, 6),
                "net_sol": round(total_tok_sol, 6),
                "reason": reason,
            }
        )

    weighted_friction_bps = (
        round(total_weighted_friction_num / total_gross_usd, 1)
        if total_gross_usd > 0
        else 0.0
    )
    return {
        "tokens": evaluated,
        "summary": {
            "sol_price_usd": round(sol_px, 2),
            "sweepable_count": sweepable_count,
            "traps_blocked_count": traps_blocked_count,
            "gross_usd": round(total_gross_usd, 2),
            "weighted_friction_bps": weighted_friction_bps,
            "rent_reclaim_sol": round(total_rent_sol, 6),
            "net_sol_recovered": round(total_net_sol, 6),
            "net_usd_recovered": round(total_net_sol * sol_px, 2),
        },
    }
