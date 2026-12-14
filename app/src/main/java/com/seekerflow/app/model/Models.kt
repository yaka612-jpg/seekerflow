package com.seekerflow.app.model

data class PoolCard(
    val poolAddress: String,
    val tokenMint: String,
    val symbol: String,
    val name: String,
    val dex: String,
    val priceUsd: Double,
    val reserveUsd: Double,
    val volume24hUsd: Double,
    val priceChange1hPct: Double,
    val priceChange24hPct: Double,
    val buys1h: Int,
    val sells1h: Int,
    val safetyScore: Int,
    val riskTier: String,
    val washFlag: Boolean,
    val honeypotRisk: Boolean,
    val halfKellyUsd: Double,
    val recommendedPresetUsd: Int,
    val estImpactBps: Double,
    val estImpactBps10: Double,
    val estImpactBps25: Double,
    val estImpactBps50: Double,
    val sparkline24h: List<Double>,
    val isIntercepted: Boolean = false,
    val cloneWarning: Boolean = false,
    val cloneDetail: String = "",
) {
    fun impactForStake(stakeUsd: Double): Double = when {
        stakeUsd <= 12.0 -> estImpactBps10
        stakeUsd <= 30.0 -> estImpactBps25
        else -> estImpactBps50
    }
}

data class DeckResponse(
    val source: String,
    val solPriceUsd: Double,
    val cards: List<PoolCard>,
    val attribution: String,
)

data class SwipedPosition(
    val tokenMint: String,
    val symbol: String,
    val name: String,
    val entryUsd: Double,
    val entryPriceUsd: Double,
    val reserveUsd: Double,
    val signature: String,
)

data class SweepTokenItem(
    val mint: String,
    val symbol: String,
    val name: String,
    val uiAmount: Double,
    val priceUsd: Double,
    val reserveUsd: Double,
    val grossUsd: Double,
    val pnlPct: Double?,
    val origin: String,
    val status: String,
    val sweepable: Boolean,
    val frictionBps: Double,
    val rentReclaimSol: Double,
    val netSol: Double,
    val reason: String,
)

data class SweepSummary(
    val solPriceUsd: Double,
    val sweepableCount: Int,
    val trapsBlockedCount: Int,
    val grossUsd: Double,
    val weightedFrictionBps: Double,
    val rentReclaimSol: Double,
    val netSolRecovered: Double,
    val netUsdRecovered: Double,
)

data class WalletScanResponse(
    val wallet: String,
    val onchainSplCount: Int,
    val demoBagsIncluded: Boolean,
    val tokens: List<SweepTokenItem>,
    val summary: SweepSummary,
    val attribution: String,
)

data class BuiltTxResponse(
    val action: String,
    val unsignedTxBase64: String,
    val messageSha256: String,
    val recentBlockhash: String,
    val memo: String,
)

data class VerifiedReceipt(
    val action: String,
    val title: String,
    val subtitle: String,
    val wallet: String,
    val signature: String,
    val receiptSha256: String,
    val memo: String,
)
