package com.seekerflow.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seekerflow.app.model.VerifiedReceipt
import com.seekerflow.app.wallet.Base58

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptSheet(
    receipt: VerifiedReceipt,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = SeekerColors.SurfaceCard,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    Icons.Rounded.Verified,
                    contentDescription = "Verified",
                    tint = SeekerColors.SolanaGreen,
                    modifier = Modifier.size(30.dp),
                )
                Column {
                    Text(
                        text = receipt.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SeekerColors.TextPrimary,
                    )
                    Text(
                        text = receipt.subtitle,
                        fontSize = 13.sp,
                        color = SeekerColors.SolanaGreen,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SeekerColors.Obsidian,
                border = BorderStroke(1.dp, SeekerColors.BorderSubtle),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ReceiptField("MWA Signer Wallet", Base58.shortAddress(receipt.wallet))
                    ReceiptField("Ed25519 Signature (Base58)", "${receipt.signature.take(24)}...${receipt.signature.takeLast(12)}")
                    ReceiptField("SHA-256 Receipt Attestation", "${receipt.receiptSha256.take(24)}...")
                    ReceiptField("On-Chain Memo Payload", receipt.memo)
                }
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SeekerColors.SolanaGreen,
                    contentColor = Color(0xFF041019),
                ),
            ) {
                Text("Continue", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReceiptField(label: String, value: String) {
    Column {
        Text(text = label, fontSize = 11.sp, color = SeekerColors.TextMuted)
        Text(
            text = value,
            fontSize = 12.sp,
            color = SeekerColors.TextPrimary,
            fontFamily = FontFamily.Monospace,
        )
    }
}
