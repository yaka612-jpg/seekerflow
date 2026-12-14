# SeekerFlow — Swipe In. Sweep Out.

> **100% Native Android (`Kotlin + Jetpack Compose + Material 3`) Solana Seeker App** uniting Tinder-style **Half-Kelly long-tail pool discovery (`Swipe In`)** with a **1-tap SPL dust, trap-filtering & rent-reclaim batch sweeper (`Sweep Out`)**, powered by **Solana Mobile Wallet Adapter (MWA 2.0)** and **CoinGecko / GeckoTerminal** real-time Solana onchain data.

- **Download Installable Android APK (Signed Release v1.1.0):** [`SeekerFlow-v1.1.0.apk`](https://github.com/yaka612-jpg/seekerflow/releases/latest/download/SeekerFlow-v1.1.0.apk) *(alias [`SeekerFlow-v1.0.0.apk`](https://github.com/yaka612-jpg/seekerflow/releases/latest/download/SeekerFlow-v1.0.0.apk) also serves v1.1.0)*
- **Live CoinGecko Quant Backend Proxy & Showcase:** [`https://seekerflow.onrender.com`](https://seekerflow.onrender.com)
- **Demo Video (121s, 1080p Split-Screen Live Android Emulator + Official MWA FakeWallet):** [`https://youtu.be/tdOHNvvsyxs`](https://youtu.be/tdOHNvvsyxs)
- **Security Guarantee:** **Zero WebViews, zero PWAs, and zero API keys bundled inside the APK** (verified via `strings` audit on `classes*.dex`).

### New in v1.1.0 — Native Android System Share-Sheet (`ACTION_SEND`) Intercept & Clone Shield
- **Share from X / Telegram / Discord / Chrome → SeekerFlow:** `MainActivity` registers `android.intent.action.SEND` (`text/plain`, `launchMode="singleTop"`). Highlight any Solana mint CA, GeckoTerminal/DexScreener pool URL, or `$TICKER` in any mobile app and tap **Share → Audit & Swipe In** to launch straight into a live CoinGecko Safety & Half-Kelly card (or tap the in-app **`🔍 CA`** clipboard pill).
- **Clone Shield (`POST /api/intercept`):** Compares the intercepted mint's pool reserve depth against the canonical Solana pool for the same ticker via CoinGecko Onchain Search. Copycat/vampire mints (`canonical TVL >= 5×` and `>= $25k`) are automatically capped at `28/100` (`HIGH_RISK`) with a red in-card alert before MWA signing.

---

## Real Android Emulator + Official MWA FakeWallet Screenshots

| Tab 1 · Swipe In (Quant Deck) | MWA 2.0 Transaction Sign | Verified Ed25519 Receipt | Tab 2 · Sweep Out & Rent Reclaim |
| :---: | :---: | :---: | :---: |
| ![Swipe In](docs/screen_swipe_in.png) | ![MWA Sign](docs/screen_mwa_sign.png) | ![Verified Receipt](docs/screen_receipt.png) | ![Sweep Out](docs/screen_sweep_out.png) |

---

## How Coingecko API is used

All CoinGecko & GeckoTerminal market data requests terminate on our lightweight Python backend proxy (`seekerflow_proxy/coingecko.py`, deployed to Render with `COINGECKO_API_KEY` stored strictly as a server-side environment variable — **never embedded in the Android binary**):

1. **Trending Solana Long-Tail Discovery (`/onchain/networks/solana/trending_pools?include=base_token`)**: Streams live long-tail Solana DEX pools (Raydium, Orca, Meteora, PumpSwap) with reserve depth, 1h/24h volume, 1h buy/sell transaction counts, pool creation age, and multi-horizon price changes (`m5`, `h1`, `h6`, `h24`), filtering out wrapped SOL, pure stablecoins, and zero-volume spam pools.
2. **Hourly OHLCV Sparklines (`/onchain/networks/solana/pools/{pool}/ohlcv/hour?aggregate=1&limit=24`)**: Feeds real 24-hour price trajectories directly into our native Jetpack Compose `Canvas` gradient sparkline chart on each swipeable card.
3. **Multi-Token Wallet Valuation & Trap Detection (`/onchain/networks/solana/tokens/multi/{addresses}`)**: Batch-enriches connected wallet SPL token mints and Swiped-In session positions with real-time USD spot prices and total on-chain pool reserve depth so our Sweep Out engine can automatically block zero-liquidity honeypot/airdrop traps before signing.
4. **Live SOL Reference Price (`/simple/price?ids=solana&vs_currencies=usd`)**: Converts swept token proceeds and reclaimed SPL account rent (`+0.00203928 SOL` per closed account) into accurate net SOL and USD totals.

*Attribution: Market data, pool liquidity, OHLCV trajectories, and token valuations are powered by **CoinGecko** and **GeckoTerminal** (displayed persistently inside the native Android UI footer and on the live backend landing page).*

---

## How Solana Mobile is used

`SeekerFlow` is built from the ground up as a **100% Native Android** experience tailored for **Solana Seeker** single-thumb ergonomics:

- **Native Kotlin + Jetpack Compose + Material 3**: Zero WebView wrappers, zero Bubblewrap/TWA shells, and zero cross-platform web containers. Swipe gesture physics (`pointerInput` horizontal drag + spring animations) and 24h sparkline rendering (`Canvas`) run natively at 60fps.
- **Official Solana Mobile Wallet Adapter 2.0 (`com.solanamobile:mobile-wallet-adapter-clientlib-ktx:2.0.7`)**:
  - Unconditionally registers `ActivityResultSender(this)` inside `MainActivity.onCreate()` prior to `setContent`.
  - Connects via `MobileWalletAdapter.connect(sender)` over `solana-wallet://` intents (`ConnectionIdentity` bound to `https://seekerflow.onrender.com`).
  - Signs **real serialized Solana Legacy Wire Transactions** (built with live Solana RPC `getLatestBlockhash`, connected MWA wallet fee-payer pubkey, and SPL Memo v2 attestation instructions) via `walletAdapter.transact(sender) { signTransactions(arrayOf(rawTx)) }`.
  - Verifies the returned 64-byte Ed25519 signature slot, encodes the authentic Base58 Solana signature, and computes a SHA-256 receipt attestation displayed in a native `ModalBottomSheet`.
- **End-to-End Verified with Official Solana Mobile FakeWallet**: Compiled and tested on Android Emulator (`Medium_Phone_API_36`) alongside the official `com.solana.mobilewalletadapter.fakewallet` responder APK with **0 crashes** across `authorize`, `Swipe In` signing, and `Sweep Out` batch signing.

---

## Quantitative Engine (`seekerflow_proxy/quant.py`)

1. **4-Factor Pool Liquidity Safety Score (`0–100`)**:
   - **Reserve Depth (`0–35`)**: Log-scaled TVL depth (`$1k → 0`, `$1M+ → 35`).
   - **Volume-to-TVL Velocity Health (`0–25`)**: Penalizes stagnant pools (`<0.05×`) and flags wash-trading spikes (`>12×`).
   - **1h Order-Flow Balance (`0–20`)**: Rewards two-sided bullish flow (`48%–72%` buys) and flags zero-sell honeypot risk (`sells_1h == 0` with `buys_1h > 15`).
   - **Pool Age Resilience (`0–20`)**: Square-root survival curve over 72 hours.
2. **Fractional Half-Kelly Micro-Sizing & Constant-Product Slippage (`bps`)**:
   - Computes bounded hourly edge $\mu$ from momentum and order-flow imbalance and variance $\sigma^2$ from 24h realized range, clamping $f_{0.5} = 0.5 \cdot \mu / \sigma^2$ to a mobile micro-bankroll and capping size so constant-product slippage stays within low-impact bounds.
3. **Optimal Batch Sweep & SPL Rent-Reclaim Optimizer**:
   - Auto-blocks `TRAP_FILTERED` tokens (`reserve < $1,500`, high price impact `>15%`, or honeypot flag) so spam airdrops never break or rug a batch sweep.
   - Computes exact **SPL Token Account Rent Reclaim (`+0.00203928 SOL` per closed account)** alongside swap proceeds minus constant-product friction (`bps`).

---

## Build & Run Locally

### 1. Backend Proxy (Pure Python Stdlib)
```bash
cp .env.example .env
# Optional: set COINGECKO_API_KEY and COINGECKO_API_TIER=pro in .env
python3 server.py
# Run unit & live integration tests:
python3 -m unittest discover -s tests -v
```

### 2. Native Android APK
```bash
# Requires JDK 17/21 and Android SDK 35
./gradlew assembleDebug
# Or signed release build:
./gradlew assembleRelease
```

---

*Market data powered by [CoinGecko](https://www.coingecko.com/) & [GeckoTerminal](https://www.geckoterminal.com/). Built for Solana Seeker with Solana Mobile Wallet Adapter 2.0.*
