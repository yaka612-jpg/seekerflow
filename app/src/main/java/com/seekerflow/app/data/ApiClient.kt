package com.seekerflow.app.data

import com.seekerflow.app.model.BuiltTxResponse
import com.seekerflow.app.model.DeckResponse
import com.seekerflow.app.model.PoolCard
import com.seekerflow.app.model.SweepSummary
import com.seekerflow.app.model.SweepTokenItem
import com.seekerflow.app.model.SwipedPosition
import com.seekerflow.app.model.WalletScanResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

class ApiClient(initialBaseUrl: String) {
    @Volatile
    var baseUrl: String = initialBaseUrl.trimEnd('/')

    private fun requestJson(method: String, path: String, body: JSONObject? = null): JSONObject {
        val url = URL("${baseUrl.trimEnd('/')}$path")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "SeekerFlow-Android/1.0")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (body != null) {
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body.toString())
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code: $text")
            }
            return JSONObject(text)
        } finally {
            conn.disconnect()
        }
    }

    private fun parsePoolCard(c: JSONObject, forceIntercepted: Boolean = false): PoolCard {
        val sparkArr = c.optJSONArray("sparkline_24h") ?: JSONArray()
        val spark = List(sparkArr.length()) { idx -> sparkArr.optDouble(idx, 0.0) }
        return PoolCard(
            poolAddress = c.optString("pool_address"),
            tokenMint = c.optString("token_mint"),
            symbol = c.optString("symbol"),
            name = c.optString("name"),
            dex = c.optString("dex"),
            priceUsd = c.optDouble("price_usd", 0.0),
            reserveUsd = c.optDouble("reserve_usd", 0.0),
            volume24hUsd = c.optDouble("volume_24h_usd", 0.0),
            priceChange1hPct = c.optDouble("price_change_1h_pct", 0.0),
            priceChange24hPct = c.optDouble("price_change_24h_pct", 0.0),
            buys1h = c.optInt("buys_1h", 0),
            sells1h = c.optInt("sells_1h", 0),
            safetyScore = c.optInt("safety_score", 50),
            riskTier = c.optString("risk_tier", "MODERATE"),
            washFlag = c.optBoolean("wash_flag", false),
            honeypotRisk = c.optBoolean("honeypot_risk", false),
            halfKellyUsd = c.optDouble("half_kelly_usd", 25.0),
            recommendedPresetUsd = c.optInt("recommended_preset_usd", 25),
            estImpactBps = c.optDouble("est_impact_bps", 30.0),
            estImpactBps10 = c.optDouble("est_impact_bps_10", 28.0),
            estImpactBps25 = c.optDouble("est_impact_bps_25", 32.0),
            estImpactBps50 = c.optDouble("est_impact_bps_50", 38.0),
            sparkline24h = spark,
            isIntercepted = forceIntercepted || c.optBoolean("is_intercepted", false),
            cloneWarning = c.optBoolean("clone_warning", false),
            cloneDetail = c.optString("clone_detail", ""),
        )
    }

    suspend fun fetchDeck(): DeckResponse = withContext(Dispatchers.IO) {
        val json = requestJson("GET", "/api/deck")
        val cardsArr = json.optJSONArray("cards") ?: JSONArray()
        val cards = mutableListOf<PoolCard>()
        for (i in 0 until cardsArr.length()) {
            cards.add(parsePoolCard(cardsArr.getJSONObject(i)))
        }
        DeckResponse(
            source = json.optString("source", "coingecko"),
            solPriceUsd = json.optDouble("sol_price_usd", 155.0),
            cards = cards,
            attribution = json.optString("attribution", "Market data powered by CoinGecko & GeckoTerminal"),
        )
    }

    suspend fun interceptQuery(rawText: String): PoolCard = withContext(Dispatchers.IO) {
        val req = JSONObject().put("query", rawText)
        val json = requestJson("POST", "/api/intercept", req)
        parsePoolCard(json.getJSONObject("card"), forceIntercepted = true)
    }

    suspend fun scanWallet(
        wallet: String,
        swipedPositions: List<SwipedPosition>,
        includeDemoBags: Boolean,
    ): WalletScanResponse = withContext(Dispatchers.IO) {
        val posArr = JSONArray()
        swipedPositions.forEach { p ->
            posArr.put(
                JSONObject()
                    .put("token_mint", p.tokenMint)
                    .put("symbol", p.symbol)
                    .put("name", p.name)
                    .put("entry_usd", p.entryUsd)
                    .put("entry_price_usd", p.entryPriceUsd)
                    .put("reserve_usd", p.reserveUsd)
            )
        }
        val req = JSONObject()
            .put("wallet", wallet)
            .put("swiped_positions", posArr)
            .put("include_demo_bags", includeDemoBags)

        val json = requestJson("POST", "/api/wallet/scan", req)
        val tokArr = json.optJSONArray("tokens") ?: JSONArray()
        val tokens = mutableListOf<SweepTokenItem>()
        for (i in 0 until tokArr.length()) {
            val t = tokArr.getJSONObject(i)
            tokens.add(
                SweepTokenItem(
                    mint = t.optString("mint"),
                    symbol = t.optString("symbol"),
                    name = t.optString("name"),
                    uiAmount = t.optDouble("ui_amount", 0.0),
                    priceUsd = t.optDouble("price_usd", 0.0),
                    reserveUsd = t.optDouble("reserve_usd", 0.0),
                    grossUsd = t.optDouble("gross_usd", 0.0),
                    pnlPct = if (t.isNull("pnl_pct")) null else t.optDouble("pnl_pct"),
                    origin = t.optString("origin", "ONCHAIN_SPL"),
                    status = t.optString("status", "SWEEP_READY"),
                    sweepable = t.optBoolean("sweepable", false),
                    frictionBps = t.optDouble("friction_bps", 30.0),
                    rentReclaimSol = t.optDouble("rent_reclaim_sol", 0.002039),
                    netSol = t.optDouble("net_sol", 0.0),
                    reason = t.optString("reason", ""),
                )
            )
        }
        val s = json.getJSONObject("summary")
        WalletScanResponse(
            wallet = json.optString("wallet"),
            onchainSplCount = json.optInt("onchain_spl_count", 0),
            demoBagsIncluded = json.optBoolean("demo_bags_included", false),
            tokens = tokens,
            summary = SweepSummary(
                solPriceUsd = s.optDouble("sol_price_usd", 155.0),
                sweepableCount = s.optInt("sweepable_count", 0),
                trapsBlockedCount = s.optInt("traps_blocked_count", 0),
                grossUsd = s.optDouble("gross_usd", 0.0),
                weightedFrictionBps = s.optDouble("weighted_friction_bps", 0.0),
                rentReclaimSol = s.optDouble("rent_reclaim_sol", 0.0),
                netSolRecovered = s.optDouble("net_sol_recovered", 0.0),
                netUsdRecovered = s.optDouble("net_usd_recovered", 0.0),
            ),
            attribution = json.optString("attribution", "Powered by CoinGecko & GeckoTerminal"),
        )
    }

    suspend fun buildEntryTx(
        wallet: String,
        symbol: String,
        stakeUsd: Double,
        safetyScore: Int,
    ): BuiltTxResponse = withContext(Dispatchers.IO) {
        val req = JSONObject()
            .put("wallet", wallet)
            .put("symbol", symbol)
            .put("stake_usd", stakeUsd)
            .put("safety_score", safetyScore)
        val json = requestJson("POST", "/api/tx/build-entry", req)
        BuiltTxResponse(
            action = json.optString("action", "SWIPE_IN"),
            unsignedTxBase64 = json.getString("unsigned_tx_base64"),
            messageSha256 = json.optString("message_sha256"),
            recentBlockhash = json.optString("recent_blockhash"),
            memo = json.optString("memo"),
        )
    }

    suspend fun buildSweepTx(
        wallet: String,
        symbols: List<String>,
        netSol: Double,
        rentReclaimSol: Double,
    ): BuiltTxResponse = withContext(Dispatchers.IO) {
        val symArr = JSONArray()
        symbols.forEach { symArr.put(it) }
        val req = JSONObject()
            .put("wallet", wallet)
            .put("symbols", symArr)
            .put("net_sol", netSol)
            .put("rent_reclaim_sol", rentReclaimSol)
        val json = requestJson("POST", "/api/tx/build-sweep", req)
        BuiltTxResponse(
            action = json.optString("action", "BATCH_SWEEP"),
            unsignedTxBase64 = json.getString("unsigned_tx_base64"),
            messageSha256 = json.optString("message_sha256"),
            recentBlockhash = json.optString("recent_blockhash"),
            memo = json.optString("memo"),
        )
    }

    suspend fun verifySignedTx(wallet: String, signedTxBase64: String): Pair<String, String> =
        withContext(Dispatchers.IO) {
            val req = JSONObject()
                .put("wallet", wallet)
                .put("signed_tx_base64", signedTxBase64)
            val json = requestJson("POST", "/api/tx/verify", req)
            Pair(json.getString("signature"), json.getString("receipt_sha256"))
        }
}
