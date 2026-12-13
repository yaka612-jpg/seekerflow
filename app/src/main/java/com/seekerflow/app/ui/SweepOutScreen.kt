package com.seekerflow.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seekerflow.app.model.SweepTokenItem

@Composable
fun SweepOutScreen(
    state: SeekerFlowUiState,
    onToggleSelect: (String) -> Unit,
    onToggleDemoBags: () -> Unit,
    onRescan: () -> Unit,
    onExecuteSweep: () -> Unit,
) {
    val activeTokens = state.activeSweepTokens
    val selectedList = activeTokens.filter { it.sweepable && it.mint in state.selectedSweepMints }
    val selectedNetSol = selectedList.sumOf { it.netSol }
    val selectedRentSol = selectedList.sumOf { it.rentReclaimSol }
    val selectedUsd = selectedNetSol * state.solPriceUsd
    val trapsBlocked = activeTokens.count { it.status == "TRAP_FILTERED" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Hero Recovery Summary Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = SeekerColors.SurfaceCard),
            border = BorderStroke(1.dp, SeekerColors.SolanaGreen.copy(alpha = 0.35f)),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "NET CLEAN SOL RECOVERY",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = SeekerColors.TextMuted,
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SeekerColors.DangerRed.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = "$trapsBlocked Trap Blocked",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = SeekerColors.DangerRed,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = "+${String.format("%.4f", selectedNetSol)} SOL",
                        fontSize = 28.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = SeekerColors.SolanaGreen,
                    )
                    Text(
                        text = "≈ \$${String.format("%.2f", selectedUsd)}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SeekerColors.TextPrimary,
                    )
                }

                Text(
                    text = "Includes +${String.format("%.5f", selectedRentSol)} SOL SPL rent reclaim (${selectedList.size} × 0.00204 SOL)",
                    fontSize = 12.sp,
                    color = SeekerColors.CyanAccent,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        // Controls row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChip(
                selected = state.includeDemoBags,
                onClick = onToggleDemoBags,
                label = {
                    Text(
                        text = if (state.includeDemoBags) "Demo Dust Bags: ON" else "On-Chain Only",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SeekerColors.SolanaViolet.copy(alpha = 0.22f),
                    selectedLabelColor = Color(0xFFD8B4FE),
                    containerColor = SeekerColors.SurfaceCard,
                    labelColor = SeekerColors.TextMuted,
                ),
            )

            IconButton(onClick = onRescan, enabled = !state.isScanning) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Rescan wallet", tint = SeekerColors.SolanaGreen)
            }
        }

        // Token List
        if (state.isScanning) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = SeekerColors.SolanaGreen)
            }
        } else if (activeTokens.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Wallet squeaky clean! Swipe In new pools or rescan.",
                    color = SeekerColors.TextMuted,
                    fontSize = 14.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(activeTokens, key = { it.mint }) { item ->
                    SweepTokenRow(
                        item = item,
                        checked = item.mint in state.selectedSweepMints,
                        onToggle = { onToggleSelect(item.mint) },
                    )
                }
            }
        }

        // Sticky Batch Sweep MWA Button
        Button(
            onClick = onExecuteSweep,
            enabled = selectedList.isNotEmpty() && !state.isSigning,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = SeekerColors.SolanaGreen,
                contentColor = Color(0xFF041019),
            ),
        ) {
            if (state.isSigning) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.5.dp,
                    color = Color(0xFF041019),
                )
                Spacer(Modifier.width(8.dp))
                Text("Signing Batch Sweep...", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
            } else {
                Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    "Batch Sweep ${selectedList.size} Tokens → SOL (MWA)",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                )
            }
        }
    }
}

@Composable
private fun SweepTokenRow(
    item: SweepTokenItem,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val isTrap = item.status == "TRAP_FILTERED"
    val borderColor = when {
        isTrap -> SeekerColors.DangerRed.copy(alpha = 0.55f)
        item.origin == "SWIPED_IN" -> SeekerColors.SolanaGreen.copy(alpha = 0.55f)
        else -> SeekerColors.BorderSubtle
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isTrap) SeekerColors.DangerRed.copy(alpha = 0.08f) else SeekerColors.SurfaceCard
        ),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isTrap) {
                Icon(
                    Icons.Rounded.Block,
                    contentDescription = "Blocked trap",
                    tint = SeekerColors.DangerRed,
                    modifier = Modifier
                        .padding(horizontal = 10.dp)
                        .size(22.dp),
                )
            } else {
                Checkbox(
                    checked = checked,
                    onCheckedChange = { onToggle() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = SeekerColors.SolanaGreen,
                        checkmarkColor = Color(0xFF041019),
                        uncheckedColor = SeekerColors.TextMuted,
                    ),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = item.symbol,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isTrap) SeekerColors.DangerRed else SeekerColors.TextPrimary,
                    )
                    if (item.origin == "SWIPED_IN") {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SeekerColors.SolanaGreen.copy(alpha = 0.18f),
                        ) {
                            Text(
                                "SWIPED IN",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SeekerColors.SolanaGreen,
                            )
                        }
                    } else if (isTrap) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = SeekerColors.DangerRed.copy(alpha = 0.22f),
                        ) {
                            Text(
                                "AUTO-BLOCKED TRAP",
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SeekerColors.DangerRed,
                            )
                        }
                    }
                }
                Text(
                    text = item.reason,
                    fontSize = 11.sp,
                    color = if (isTrap) SeekerColors.DangerRed.copy(alpha = 0.85f) else SeekerColors.TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (isTrap) "SKIPPED" else "+${String.format("%.4f", item.netSol)} SOL",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isTrap) SeekerColors.DangerRed else SeekerColors.SolanaGreen,
                )
                Text(
                    text = "\$${String.format("%.2f", item.grossUsd)} · ${String.format("%.0f", item.frictionBps)} bps",
                    fontSize = 11.sp,
                    color = SeekerColors.TextMuted,
                )
            }
        }
    }
}
