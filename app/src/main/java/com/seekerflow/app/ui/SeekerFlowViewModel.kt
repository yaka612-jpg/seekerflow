package com.seekerflow.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seekerflow.app.BuildConfig
import com.seekerflow.app.data.ApiClient
import com.seekerflow.app.model.PoolCard
import com.seekerflow.app.model.SweepTokenItem
import com.seekerflow.app.model.SwipedPosition
import com.seekerflow.app.model.VerifiedReceipt
import com.seekerflow.app.model.WalletScanResponse
import com.seekerflow.app.wallet.MwaConnectOutcome
import com.seekerflow.app.wallet.MwaSignOutcome
import com.seekerflow.app.wallet.MwaWalletManager
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import kotlinx.coroutines.launch

enum class AppTab { SWIPE_IN, SWEEP_OUT }
enum class StakeMode(val label: String, val fixedUsd: Double?) {
    AUTO_KELLY("Half-Kelly", null),
    USD_10("\$10", 10.0),
    USD_25("\$25", 25.0),
    USD_50("\$50", 50.0),
}

data class SeekerFlowUiState(
    val activeTab: AppTab = AppTab.SWIPE_IN,
    val apiBaseUrl: String = BuildConfig.DEFAULT_API_BASE_URL,
    val connectedWallet: String? = null,
    val walletLabel: String? = null,
    val solPriceUsd: Double = 155.0,
    val dataSource: String = "coingecko",
    val deckCards: List<PoolCard> = emptyList(),
    val currentCardIndex: Int = 0,
    val stakeMode: StakeMode = StakeMode.AUTO_KELLY,
    val swipedPositions: List<SwipedPosition> = emptyList(),
    val includeDemoBags: Boolean = true,
    val scanResult: WalletScanResponse? = null,
    val selectedSweepMints: Set<String> = emptySet(),
    val sweptMints: Set<String> = emptySet(),
    val isLoadingDeck: Boolean = false,
    val isIntercepting: Boolean = false,
    val isScanning: Boolean = false,
    val isSigning: Boolean = false,
    val statusBanner: String? = null,
    val latestReceipt: VerifiedReceipt? = null,
) {
    val currentCard: PoolCard?
        get() = deckCards.getOrNull(currentCardIndex)

    fun activeStakeFor(card: PoolCard): Double =
        stakeMode.fixedUsd ?: card.halfKellyUsd

    val activeSweepTokens: List<SweepTokenItem>
        get() = (scanResult?.tokens ?: emptyList()).filterNot { it.mint in sweptMints }
}

class SeekerFlowViewModel : ViewModel() {
    private val api = ApiClient(BuildConfig.DEFAULT_API_BASE_URL)
    private val mwa = MwaWalletManager()

    var uiState by mutableStateOf(SeekerFlowUiState())
        private set

    fun configureApiBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.isNotEmpty() && clean != uiState.apiBaseUrl) {
            api.baseUrl = clean
            uiState = uiState.copy(apiBaseUrl = clean)
        }
        loadDeck()
    }

    fun initIfNeeded(overrideBaseUrl: String?) {
        val target = overrideBaseUrl?.trim()?.takeIf { it.isNotEmpty() }
        if (target != null && target != uiState.apiBaseUrl) {
            api.baseUrl = target.trimEnd('/')
            uiState = uiState.copy(apiBaseUrl = target.trimEnd('/'))
        }
        if (uiState.deckCards.isEmpty() && !uiState.isLoadingDeck) {
            loadDeck()
        }
    }

    fun selectTab(tab: AppTab) {
        uiState = uiState.copy(activeTab = tab, statusBanner = null)
        if (tab == AppTab.SWEEP_OUT) {
            scanWallet()
        }
    }

    fun selectStakeMode(mode: StakeMode) {
        uiState = uiState.copy(stakeMode = mode)
    }

    fun toggleDemoBags() {
        uiState = uiState.copy(includeDemoBags = !uiState.includeDemoBags)
        scanWallet()
    }

    fun toggleSweepSelection(mint: String) {
        val current = uiState.selectedSweepMints.toMutableSet()
        if (mint in current) current.remove(mint) else current.add(mint)
        uiState = uiState.copy(selectedSweepMints = current)
    }

    fun dismissReceipt() {
        uiState = uiState.copy(latestReceipt = null)
    }

    fun clearBanner() {
        uiState = uiState.copy(statusBanner = null)
    }

    fun loadDeck() {
        viewModelScope.launch {
            uiState = uiState.copy(isLoadingDeck = true, statusBanner = null)
            try {
                val deck = api.fetchDeck()
                uiState = uiState.copy(
                    isLoadingDeck = false,
                    deckCards = deck.cards,
                    currentCardIndex = 0,
                    solPriceUsd = deck.solPriceUsd,
                    dataSource = deck.source,
                )
            } catch (e: Exception) {
                uiState = uiState.copy(
                    isLoadingDeck = false,
                    statusBanner = "Deck fetch error: ${e.localizedMessage ?: "check network"}",
                )
            }
        }
    }

    fun interceptSharedText(rawText: String) {
        val clean = rawText.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            uiState = uiState.copy(
                activeTab = AppTab.SWIPE_IN,
                isIntercepting = true,
                statusBanner = "🎯 Auditing shared Solana token via CoinGecko & Clone Shield...",
            )
            try {
                val card = api.interceptQuery(clean)
                val updatedDeck = listOf(card) + uiState.deckCards.filterNot {
                    it.poolAddress == card.poolAddress || it.tokenMint == card.tokenMint
                }
                val banner = if (card.cloneWarning) {
                    "⚠️ ${card.cloneDetail}"
                } else {
                    "🎯 Intercepted ${card.symbol} (${card.dex}) · Safety ${card.safetyScore}/100 — Swipe right to enter"
                }
                uiState = uiState.copy(
                    isIntercepting = false,
                    deckCards = updatedDeck,
                    currentCardIndex = 0,
                    statusBanner = banner,
                )
            } catch (e: Exception) {
                uiState = uiState.copy(
                    isIntercepting = false,
                    statusBanner = "Intercept lookup failed: ${e.localizedMessage ?: "try a Solana CA or \$TICKER"}",
                )
            }
        }
    }

    fun connectWallet(sender: ActivityResultSender) {
        viewModelScope.launch {
            uiState = uiState.copy(isSigning = true, statusBanner = null)
            when (val res = mwa.connect(sender)) {
                is MwaConnectOutcome.Connected -> {
                    uiState = uiState.copy(
                        isSigning = false,
                        connectedWallet = res.publicKeyBase58,
                        walletLabel = res.accountLabel ?: "Solana MWA",
                        statusBanner = "Connected MWA wallet ${res.publicKeyBase58.take(4)}...${res.publicKeyBase58.takeLast(4)}",
                    )
                    if (uiState.activeTab == AppTab.SWEEP_OUT) {
                        scanWallet()
                    }
                }
                is MwaConnectOutcome.Error -> {
                    uiState = uiState.copy(
                        isSigning = false,
                        statusBanner = res.message,
                    )
                }
            }
        }
    }

    fun passCurrentCard() {
        val next = uiState.currentCardIndex + 1
        uiState = uiState.copy(
            currentCardIndex = if (next < uiState.deckCards.size) next else 0,
            statusBanner = null,
        )
    }

    fun swipeInCurrentCard(sender: ActivityResultSender) {
        val card = uiState.currentCard ?: return
        viewModelScope.launch {
            uiState = uiState.copy(isSigning = true, statusBanner = null)
            try {
                var wallet = uiState.connectedWallet
                if (wallet == null) {
                    when (val conn = mwa.connect(sender)) {
                        is MwaConnectOutcome.Connected -> {
                            wallet = conn.publicKeyBase58
                            uiState = uiState.copy(
                                connectedWallet = wallet,
                                walletLabel = conn.accountLabel ?: "Solana MWA",
                            )
                        }
                        is MwaConnectOutcome.Error -> {
                            uiState = uiState.copy(isSigning = false, statusBanner = conn.message)
                            return@launch
                        }
                    }
                }

                val stakeUsd = uiState.activeStakeFor(card)
                val built = api.buildEntryTx(
                    wallet = wallet,
                    symbol = card.symbol,
                    stakeUsd = stakeUsd,
                    safetyScore = card.safetyScore,
                )

                when (val signed = mwa.signTransaction(sender, built.unsignedTxBase64)) {
                    is MwaSignOutcome.Signed -> {
                        val (verifiedSig, receiptSha) = api.verifySignedTx(
                            wallet = signed.walletBase58,
                            signedTxBase64 = signed.signedTxBase64,
                        )
                        val newPos = SwipedPosition(
                            tokenMint = card.tokenMint,
                            symbol = card.symbol,
                            name = card.name,
                            entryUsd = stakeUsd,
                            entryPriceUsd = card.priceUsd,
                            reserveUsd = card.reserveUsd,
                            signature = verifiedSig,
                        )
                        val nextIdx = (uiState.currentCardIndex + 1).let {
                            if (it < uiState.deckCards.size) it else 0
                        }
                        uiState = uiState.copy(
                            isSigning = false,
                            connectedWallet = signed.walletBase58,
                            swipedPositions = listOf(newPos) + uiState.swipedPositions.filterNot { it.tokenMint == card.tokenMint },
                            sweptMints = uiState.sweptMints - card.tokenMint,
                            currentCardIndex = nextIdx,
                            latestReceipt = VerifiedReceipt(
                                action = "SWIPE_IN",
                                title = "Swiped In · ${card.symbol}",
                                subtitle = "$${String.format("%.2f", stakeUsd)} micro-entry · Safety ${card.safetyScore}/100 · Added to Sweep Out",
                                wallet = signed.walletBase58,
                                signature = verifiedSig,
                                receiptSha256 = receiptSha,
                                memo = built.memo,
                            ),
                        )
                    }
                    is MwaSignOutcome.Error -> {
                        uiState = uiState.copy(isSigning = false, statusBanner = signed.message)
                    }
                }
            } catch (e: Exception) {
                uiState = uiState.copy(
                    isSigning = false,
                    statusBanner = "Swipe-In failed: ${e.localizedMessage ?: "unknown error"}",
                )
            }
        }
    }

    fun scanWallet() {
        viewModelScope.launch {
            uiState = uiState.copy(isScanning = true, statusBanner = null)
            try {
                val res = api.scanWallet(
                    wallet = uiState.connectedWallet ?: "",
                    swipedPositions = uiState.swipedPositions,
                    includeDemoBags = uiState.includeDemoBags,
                )
                val autoSelected = res.tokens
                    .filter { it.sweepable && it.mint !in uiState.sweptMints }
                    .map { it.mint }
                    .toSet()
                uiState = uiState.copy(
                    isScanning = false,
                    scanResult = res,
                    selectedSweepMints = autoSelected,
                    solPriceUsd = res.summary.solPriceUsd,
                )
            } catch (e: Exception) {
                uiState = uiState.copy(
                    isScanning = false,
                    statusBanner = "Wallet scan failed: ${e.localizedMessage ?: "check network"}",
                )
            }
        }
    }

    fun executeBatchSweep(sender: ActivityResultSender) {
        val selectedTokens = uiState.activeSweepTokens.filter {
            it.sweepable && it.mint in uiState.selectedSweepMints
        }
        if (selectedTokens.isEmpty()) {
            uiState = uiState.copy(statusBanner = "Select at least 1 sweepable token first.")
            return
        }

        viewModelScope.launch {
            uiState = uiState.copy(isSigning = true, statusBanner = null)
            try {
                var wallet = uiState.connectedWallet
                if (wallet == null) {
                    when (val conn = mwa.connect(sender)) {
                        is MwaConnectOutcome.Connected -> {
                            wallet = conn.publicKeyBase58
                            uiState = uiState.copy(
                                connectedWallet = wallet,
                                walletLabel = conn.accountLabel ?: "Solana MWA",
                            )
                        }
                        is MwaConnectOutcome.Error -> {
                            uiState = uiState.copy(isSigning = false, statusBanner = conn.message)
                            return@launch
                        }
                    }
                }

                val netSol = selectedTokens.sumOf { it.netSol }
                val rentSol = selectedTokens.sumOf { it.rentReclaimSol }
                val symbols = selectedTokens.map { it.symbol }
                val built = api.buildSweepTx(
                    wallet = wallet,
                    symbols = symbols,
                    netSol = netSol,
                    rentReclaimSol = rentSol,
                )

                when (val signed = mwa.signTransaction(sender, built.unsignedTxBase64)) {
                    is MwaSignOutcome.Signed -> {
                        val (verifiedSig, receiptSha) = api.verifySignedTx(
                            wallet = signed.walletBase58,
                            signedTxBase64 = signed.signedTxBase64,
                        )
                        val newlySwept = selectedTokens.map { it.mint }.toSet()
                        uiState = uiState.copy(
                            isSigning = false,
                            connectedWallet = signed.walletBase58,
                            sweptMints = uiState.sweptMints + newlySwept,
                            selectedSweepMints = uiState.selectedSweepMints - newlySwept,
                            swipedPositions = uiState.swipedPositions.filterNot { it.tokenMint in newlySwept },
                            latestReceipt = VerifiedReceipt(
                                action = "BATCH_SWEEP",
                                title = "Swept ${selectedTokens.size} Tokens → SOL",
                                subtitle = "+${String.format("%.4f", netSol)} SOL net (incl. +${String.format("%.4f", rentSol)} SOL rent reclaimed)",
                                wallet = signed.walletBase58,
                                signature = verifiedSig,
                                receiptSha256 = receiptSha,
                                memo = built.memo,
                            ),
                        )
                    }
                    is MwaSignOutcome.Error -> {
                        uiState = uiState.copy(isSigning = false, statusBanner = signed.message)
                    }
                }
            } catch (e: Exception) {
                uiState = uiState.copy(
                    isSigning = false,
                    statusBanner = "Batch sweep failed: ${e.localizedMessage ?: "unknown error"}",
                )
            }
        }
    }
}
