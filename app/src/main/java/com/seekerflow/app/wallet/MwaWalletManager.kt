package com.seekerflow.app.wallet

import android.net.Uri
import android.util.Base64
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender
import com.solana.mobilewalletadapter.clientlib.ConnectionIdentity
import com.solana.mobilewalletadapter.clientlib.MobileWalletAdapter
import com.solana.mobilewalletadapter.clientlib.TransactionResult

sealed class MwaConnectOutcome {
    data class Connected(val publicKeyBase58: String, val accountLabel: String?) : MwaConnectOutcome()
    data class Error(val message: String) : MwaConnectOutcome()
}

sealed class MwaSignOutcome {
    data class Signed(
        val walletBase58: String,
        val signedTxBase64: String,
        val signatureBase58: String,
    ) : MwaSignOutcome()
    data class Error(val message: String) : MwaSignOutcome()
}

class MwaWalletManager {
    private val walletAdapter = MobileWalletAdapter(
        connectionIdentity = ConnectionIdentity(
            identityUri = Uri.parse("https://seekerflow.onrender.com"),
            iconUri = Uri.parse("favicon.ico"),
            identityName = "SeekerFlow",
        )
    )

    suspend fun connect(sender: ActivityResultSender): MwaConnectOutcome {
        return when (val result = walletAdapter.connect(sender)) {
            is TransactionResult.Success -> {
                val account = result.authResult.accounts.firstOrNull()
                if (account != null) {
                    val pubkey = Base58.encode(account.publicKey)
                    MwaConnectOutcome.Connected(pubkey, account.accountLabel)
                } else {
                    MwaConnectOutcome.Error("Wallet authorized without returning an account.")
                }
            }
            is TransactionResult.NoWalletFound -> {
                MwaConnectOutcome.Error("No Solana MWA wallet found. Install Phantom, Solflare, or MWA FakeWallet.")
            }
            is TransactionResult.Failure -> {
                MwaConnectOutcome.Error(result.e.localizedMessage ?: "Wallet connection cancelled or failed.")
            }
        }
    }

    suspend fun signTransaction(
        sender: ActivityResultSender,
        unsignedTxBase64: String,
    ): MwaSignOutcome {
        val rawTx = try {
            Base64.decode(unsignedTxBase64, Base64.DEFAULT)
        } catch (e: Exception) {
            return MwaSignOutcome.Error("Invalid unsigned transaction payload.")
        }

        return when (
            val result = walletAdapter.transact(sender) { authResult ->
                @Suppress("DEPRECATION")
                val signedResult = signTransactions(arrayOf(rawTx))
                val signedBytes = signedResult.signedPayloads.firstOrNull()
                    ?: throw IllegalStateException("Wallet returned empty signed payload")
                val pubkeyBytes = authResult.accounts.firstOrNull()?.publicKey
                    ?: throw IllegalStateException("No authorized wallet account")
                Pair(Base58.encode(pubkeyBytes), signedBytes)
            }
        ) {
            is TransactionResult.Success -> {
                val (walletB58, signedBytes) = result.payload
                val sigBytes = if (signedBytes.size >= 65) {
                    signedBytes.copyOfRange(1, 65)
                } else {
                    ByteArray(64)
                }
                MwaSignOutcome.Signed(
                    walletBase58 = walletB58,
                    signedTxBase64 = Base64.encodeToString(signedBytes, Base64.NO_WRAP),
                    signatureBase58 = Base58.encode(sigBytes),
                )
            }
            is TransactionResult.NoWalletFound -> {
                MwaSignOutcome.Error("No Solana MWA wallet found on device.")
            }
            is TransactionResult.Failure -> {
                MwaSignOutcome.Error(result.e.localizedMessage ?: "Transaction signing rejected.")
            }
        }
    }
}
