package com.seekerflow.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seekerflow.app.model.PoolCard
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun SwipeDeckScreen(
    state: SeekerFlowUiState,
    onSelectStakeMode: (StakeMode) -> Unit,
    onPass: () -> Unit,
    onSwipeIn: () -> Unit,
    onRefresh: () -> Unit,
    onIntercept: (String) -> Unit,
) {
    var showInterceptDialog by remember { mutableStateOf(false) }
    val clipboardManager = LocalClipboardManager.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Stake Mode Selector + Quick Share/Paste Intercept Pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StakeMode.entries.forEach { mode ->
                val selected = state.stakeMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onSelectStakeMode(mode) },
                    label = {
                        Text(
                            text = mode.label,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = SeekerColors.SolanaGreen.copy(alpha = 0.2f),
                        selectedLabelColor = SeekerColors.SolanaGreen,
                        containerColor = SeekerColors.SurfaceCard,
                        labelColor = SeekerColors.TextMuted,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = SeekerColors.BorderSubtle,
                        selectedBorderColor = SeekerColors.SolanaGreen,
                    ),
                )
            }
            Spacer(Modifier.weight(1f))
            Surface(
                onClick = { showInterceptDialog = true },
                shape = RoundedCornerShape(10.dp),
                color = SeekerColors.CyanAccent.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, SeekerColors.CyanAccent.copy(alpha = 0.5f)),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = "Intercept Token",
                        tint = SeekerColors.CyanAccent,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (state.isIntercepting) "..." else "CA",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = SeekerColors.CyanAccent,
                    )
                }
            }
        }

        if (state.isLoadingDeck) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = SeekerColors.SolanaGreen)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Loading live Solana long-tail pools...",
                        color = SeekerColors.TextMuted,
                        fontSize = 13.sp,
                    )
                }
            }
        } else if (state.currentCard == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No pools loaded yet", color = SeekerColors.TextPrimary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Reload Deck")
                    }
                }
            }
        } else {
            val card = state.currentCard!!
            val activeStake = state.activeStakeFor(card)
            val offsetX = remember { Animatable(0f) }
            val scope = rememberCoroutineScope()

            LaunchedEffect(card.poolAddress) {
                offsetX.snapTo(0f)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                // Background depth peek card
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .offset(y = 10.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = SeekerColors.SurfaceElevated.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, SeekerColors.BorderSubtle.copy(alpha = 0.5f)),
                ) {
                    Spacer(Modifier.height(320.dp))
                }

                // Active Swipeable Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                        .rotate((offsetX.value / 35f).coerceIn(-12f, 12f))
                        .pointerInput(card.poolAddress, state.isSigning) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    scope.launch {
                                        when {
                                            offsetX.value > 220f && !state.isSigning -> {
                                                offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow))
                                                onSwipeIn()
                                            }
                                            offsetX.value < -220f -> {
                                                offsetX.animateTo(-900f)
                                                onPass()
                                            }
                                            else -> {
                                                offsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                            }
                                        }
                                    }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    scope.launch {
                                        offsetX.snapTo(offsetX.value + dragAmount)
                                    }
                                },
                            )
                        }
                ) {
                    PoolQuantCard(
                        card = card,
                        activeStakeUsd = activeStake,
                        cardPosition = "${state.currentCardIndex + 1} / ${state.deckCards.size}",
                        dragOffsetX = offsetX.value,
                    )
                }
            }

            // 1-Thumb Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onPass,
                    enabled = !state.isSigning,
                    modifier = Modifier
                        .weight(0.40f)
                        .height(54.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, SeekerColors.DangerRed.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = SeekerColors.DangerRed),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Pass", modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pass", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                }

                Button(
                    onClick = onSwipeIn,
                    enabled = !state.isSigning,
                    modifier = Modifier
                        .weight(0.60f)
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
                        Text("Signing MWA...", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                    } else {
                        Icon(Icons.Rounded.Bolt, contentDescription = "Swipe In", modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Swipe In \$${String.format("%.0f", activeStake)}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp,
                        )
                    }
                }
            }
        }
    }

    if (showInterceptDialog) {
        var queryDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showInterceptDialog = false },
            containerColor = SeekerColors.SurfaceCard,
            title = { Text("Share-Sheet & CA Intercept", color = SeekerColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Highlight any CA, GeckoTerminal link, or \$TICKER in X / Telegram and tap Share → SeekerFlow, or paste below for instant CoinGecko & Clone Shield audit.",
                        fontSize = 12.sp,
                        color = SeekerColors.TextMuted,
                    )
                    OutlinedTextField(
                        value = queryDraft,
                        onValueChange = { queryDraft = it },
                        singleLine = true,
                        label = { Text("Mint CA, URL, or \$TICKER") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(
                            onClick = {
                                clipboardManager.getText()?.text?.let { queryDraft = it.trim() }
                            },
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Paste", fontSize = 11.sp)
                        }
                        listOf("\$BONK", "\$WIF", "\$POPCAT").forEach { preset ->
                            Surface(
                                onClick = { queryDraft = preset },
                                shape = RoundedCornerShape(8.dp),
                                color = SeekerColors.SurfaceElevated,
                                border = BorderStroke(1.dp, SeekerColors.BorderSubtle),
                            ) {
                                Text(
                                    text = preset,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                    fontSize = 11.sp,
                                    color = SeekerColors.SolanaGreen,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = queryDraft.trim().isNotEmpty(),
                    onClick = {
                        val q = queryDraft.trim()
                        showInterceptDialog = false
                        onIntercept(q)
                    },
                ) {
                    Text("Audit & Load", color = SeekerColors.SolanaGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showInterceptDialog = false }) {
                    Text("Cancel", color = SeekerColors.TextMuted)
                }
            },
        )
    }
}

@Composable
private fun PoolQuantCard(
    card: PoolCard,
    activeStakeUsd: Double,
    cardPosition: String,
    dragOffsetX: Float,
) {
    val safetyColor = when {
        card.safetyScore >= 75 -> SeekerColors.SolanaGreen
        card.safetyScore >= 52 -> SeekerColors.WarnAmber
        else -> SeekerColors.DangerRed
    }
    val chg24Color = if (card.priceChange24hPct >= 0) SeekerColors.SolanaGreen else SeekerColors.DangerRed

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = SeekerColors.SurfaceCard),
        border = BorderStroke(
            width = 1.5.dp,
            color = when {
                dragOffsetX > 80f -> SeekerColors.SolanaGreen
                dragOffsetX < -80f -> SeekerColors.DangerRed
                else -> SeekerColors.BorderSubtle
            },
        ),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header: Symbol + DEX + Safety Badge
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = card.symbol,
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = SeekerColors.TextPrimary,
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = SeekerColors.SolanaViolet.copy(alpha = 0.22f),
                            ) {
                                Text(
                                    text = card.dex,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFD8B4FE),
                                )
                            }
                            if (card.isIntercepted) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = SeekerColors.CyanAccent.copy(alpha = 0.18f),
                                ) {
                                    Text(
                                        text = "SHARED",
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = SeekerColors.CyanAccent,
                                    )
                                }
                            }
                        }
                        Text(
                            text = "${card.name}  ·  Pool $cardPosition",
                            fontSize = 12.sp,
                            color = SeekerColors.TextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    // Safety Score Pill
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = safetyColor.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, safetyColor.copy(alpha = 0.5f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = safetyColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "${card.safetyScore}/100",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = safetyColor,
                            )
                        }
                    }
                }

                // Price + 1h / 24h change
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = formatPrice(card.priceUsd),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = SeekerColors.TextPrimary,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ChangePill("1h", card.priceChange1hPct)
                        ChangePill("24h", card.priceChange24hPct)
                    }
                }

                // Native Compose Canvas 24h Sparkline
                SparklineChart(
                    points = card.sparkline24h,
                    lineColor = chg24Color,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SeekerColors.Obsidian.copy(alpha = 0.7f))
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                )

                // Quant Metrics 2x2 Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MetricBox(
                        label = "Half-Kelly Optimal",
                        value = "\$${String.format("%.2f", card.halfKellyUsd)}",
                        accent = SeekerColors.SolanaGreen,
                        modifier = Modifier.weight(1f),
                    )
                    MetricBox(
                        label = "Est. Slippage",
                        value = "${String.format("%.1f", card.impactForStake(activeStakeUsd))} bps",
                        accent = SeekerColors.CyanAccent,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MetricBox(
                        label = "Pool Depth (TVL)",
                        value = formatCompactUsd(card.reserveUsd),
                        accent = SeekerColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    MetricBox(
                        label = "24h Volume · 1h B/S",
                        value = "${formatCompactUsd(card.volume24hUsd)} · ${card.buys1h}/${card.sells1h}",
                        accent = SeekerColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }

                if (card.cloneWarning || card.washFlag || card.honeypotRisk) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SeekerColors.DangerRed.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, SeekerColors.DangerRed.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Warning, contentDescription = null, tint = SeekerColors.DangerRed, modifier = Modifier.size(16.dp))
                            Text(
                                text = when {
                                    card.cloneWarning && card.cloneDetail.isNotEmpty() -> card.cloneDetail
                                    card.honeypotRisk -> "High risk: zero 1h sells detected"
                                    else -> "Elevated volume/TVL velocity — wash-trade caution"
                                },
                                fontSize = 11.sp,
                                color = SeekerColors.DangerRed,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Swipe Gesture Overlay Stamp
            if (abs(dragOffsetX) > 65f) {
                val isBuy = dragOffsetX > 0
                Surface(
                    modifier = Modifier
                        .align(if (isBuy) Alignment.TopStart else Alignment.TopEnd)
                        .padding(18.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = (if (isBuy) SeekerColors.SolanaGreen else SeekerColors.DangerRed).copy(alpha = 0.92f),
                ) {
                    Text(
                        text = if (isBuy) "SWIPE IN ⚡" else "PASS ✕",
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = Color(0xFF041019),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun ChangePill(period: String, pct: Double) {
    val color = if (pct >= 0) SeekerColors.SolanaGreen else SeekerColors.DangerRed
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            text = "$period ${if (pct >= 0) "+" else ""}${String.format("%.1f", pct)}%",
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = color,
        )
    }
}

@Composable
private fun MetricBox(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = SeekerColors.SurfaceElevated,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Text(text = label, fontSize = 11.sp, color = SeekerColors.TextMuted, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
        }
    }
}

@Composable
private fun SparklineChart(
    points: List<Double>,
    lineColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        if (points.size < 2) return@Canvas
        val minVal = points.minOrNull() ?: 0.0
        val maxVal = points.maxOrNull() ?: 1.0
        val range = (maxVal - minVal).takeIf { it > 1e-12 } ?: 1.0
        val stepX = size.width / (points.size - 1)

        val linePath = Path()
        val fillPath = Path()
        points.forEachIndexed { idx, v ->
            val x = idx * stepX
            val normY = ((v - minVal) / range).toFloat()
            val y = size.height - (normY * size.height)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
            ),
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round),
        )
        val lastY = size.height - (((points.last() - minVal) / range).toFloat() * size.height)
        drawCircle(color = lineColor, radius = 6.5f, center = Offset(size.width, lastY))
    }
}

fun formatPrice(price: Double): String = when {
    price >= 1.0 -> "\$${String.format("%.4f", price)}"
    price >= 0.01 -> "\$${String.format("%.5f", price)}"
    price >= 0.0001 -> "\$${String.format("%.6f", price)}"
    else -> "\$${String.format("%.8f", price)}"
}

fun formatCompactUsd(amount: Double): String = when {
    amount >= 1_000_000 -> "\$${String.format("%.2fM", amount / 1_000_000)}"
    amount >= 1_000 -> "\$${String.format("%.1fK", amount / 1_000)}"
    else -> "\$${String.format("%.0f", amount)}"
}
