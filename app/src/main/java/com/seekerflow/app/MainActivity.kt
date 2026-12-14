package com.seekerflow.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.seekerflow.app.ui.AppTab
import com.seekerflow.app.ui.ReceiptSheet
import com.seekerflow.app.ui.SeekerColors
import com.seekerflow.app.ui.SeekerFlowTheme
import com.seekerflow.app.ui.SeekerFlowViewModel
import com.seekerflow.app.ui.SweepOutScreen
import com.seekerflow.app.ui.SwipeDeckScreen
import com.seekerflow.app.wallet.Base58
import com.solana.mobilewalletadapter.clientlib.ActivityResultSender

class MainActivity : ComponentActivity() {
    // MWA ActivityResultSender MUST be created unconditionally in onCreate before STARTED state
    private lateinit var activityResultSender: ActivityResultSender
    private val viewModel: SeekerFlowViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        activityResultSender = ActivityResultSender(this)

        val overrideUrl = intent?.getStringExtra("api_base_url")
        viewModel.initIfNeeded(overrideUrl)
        consumeShareIntent(intent)

        setContent {
            SeekerFlowTheme {
                SeekerFlowApp(
                    viewModel = viewModel,
                    activityResultSender = activityResultSender,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeShareIntent(intent)
    }

    private fun consumeShareIntent(incoming: Intent?) {
        if (incoming?.action == Intent.ACTION_SEND && incoming.type?.startsWith("text/") == true) {
            val sharedText = incoming.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            incoming.removeExtra(Intent.EXTRA_TEXT)
            if (!sharedText.isNullOrEmpty()) {
                viewModel.interceptSharedText(sharedText)
            }
        }
    }
}

@Composable
private fun SeekerFlowApp(
    viewModel: SeekerFlowViewModel,
    activityResultSender: ActivityResultSender,
) {
    val state = viewModel.uiState
    var showEndpointDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = SeekerColors.Obsidian,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "SeekerFlow",
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Black,
                        color = SeekerColors.TextPrimary,
                    )
                    Text(
                        text = "Swipe In · Sweep Out",
                        fontSize = 11.sp,
                        color = SeekerColors.SolanaGreen,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        onClick = { viewModel.connectWallet(activityResultSender) },
                        shape = RoundedCornerShape(999.dp),
                        color = if (state.connectedWallet != null) {
                            SeekerColors.SolanaGreen.copy(alpha = 0.16f)
                        } else {
                            SeekerColors.SolanaViolet.copy(alpha = 0.25f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (state.connectedWallet != null) SeekerColors.SolanaGreen else SeekerColors.SolanaViolet,
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (state.connectedWallet != null) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(SeekerColors.SolanaGreen)
                                )
                                Text(
                                    text = Base58.shortAddress(state.connectedWallet),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = SeekerColors.SolanaGreen,
                                )
                            } else {
                                Icon(
                                    Icons.Rounded.AccountBalanceWallet,
                                    contentDescription = "Connect MWA",
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Connect MWA",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    IconButton(onClick = { showEndpointDialog = true }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            Icons.Rounded.Settings,
                            contentDescription = "Proxy Settings",
                            tint = SeekerColors.TextMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        },
        bottomBar = {
            Column {
                // Visible CoinGecko & GeckoTerminal attribution strip
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SeekerColors.SurfaceCard)
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Data powered by CoinGecko & GeckoTerminal · Solana MWA 2.0",
                        fontSize = 10.sp,
                        color = SeekerColors.CoinGeckoLime,
                        fontWeight = FontWeight.Medium,
                    )
                }

                NavigationBar(
                    containerColor = SeekerColors.Obsidian,
                    tonalElevation = 0.dp,
                ) {
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.SWIPE_IN,
                        onClick = { viewModel.selectTab(AppTab.SWIPE_IN) },
                        icon = { Icon(Icons.Rounded.SwipeRight, contentDescription = "Swipe In") },
                        label = { Text("Swipe In", fontWeight = FontWeight.Bold) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SeekerColors.SolanaGreen,
                            selectedTextColor = SeekerColors.SolanaGreen,
                            indicatorColor = SeekerColors.SolanaGreen.copy(alpha = 0.14f),
                            unselectedIconColor = SeekerColors.TextMuted,
                            unselectedTextColor = SeekerColors.TextMuted,
                        ),
                    )
                    NavigationBarItem(
                        selected = state.activeTab == AppTab.SWEEP_OUT,
                        onClick = { viewModel.selectTab(AppTab.SWEEP_OUT) },
                        icon = { Icon(Icons.Rounded.CleaningServices, contentDescription = "Sweep Out") },
                        label = {
                            val badge = if (state.swipedPositions.isNotEmpty()) " (${state.swipedPositions.size})" else ""
                            Text("Sweep Out$badge", fontWeight = FontWeight.Bold)
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SeekerColors.SolanaGreen,
                            selectedTextColor = SeekerColors.SolanaGreen,
                            indicatorColor = SeekerColors.SolanaGreen.copy(alpha = 0.14f),
                            unselectedIconColor = SeekerColors.TextMuted,
                            unselectedTextColor = SeekerColors.TextMuted,
                        ),
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (state.statusBanner != null) {
                Surface(
                    onClick = { viewModel.clearBanner() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = SeekerColors.SurfaceElevated,
                    border = BorderStroke(1.dp, SeekerColors.SolanaViolet.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = state.statusBanner,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        fontSize = 12.sp,
                        color = SeekerColors.TextPrimary,
                    )
                }
            }

            when (state.activeTab) {
                AppTab.SWIPE_IN -> SwipeDeckScreen(
                    state = state,
                    onSelectStakeMode = viewModel::selectStakeMode,
                    onPass = viewModel::passCurrentCard,
                    onSwipeIn = { viewModel.swipeInCurrentCard(activityResultSender) },
                    onRefresh = viewModel::loadDeck,
                    onIntercept = viewModel::interceptSharedText,
                )
                AppTab.SWEEP_OUT -> SweepOutScreen(
                    state = state,
                    onToggleSelect = viewModel::toggleSweepSelection,
                    onToggleDemoBags = viewModel::toggleDemoBags,
                    onRescan = viewModel::scanWallet,
                    onExecuteSweep = { viewModel.executeBatchSweep(activityResultSender) },
                )
            }
        }
    }

    if (state.latestReceipt != null) {
        ReceiptSheet(
            receipt = state.latestReceipt,
            onDismiss = viewModel::dismissReceipt,
        )
    }

    if (showEndpointDialog) {
        var draftUrl by remember(state.apiBaseUrl) { mutableStateOf(state.apiBaseUrl) }
        AlertDialog(
            onDismissRequest = { showEndpointDialog = false },
            containerColor = SeekerColors.SurfaceCard,
            title = { Text("Backend Proxy Endpoint", color = SeekerColors.TextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "CoinGecko API keys stay on the backend proxy (zero keys in APK).",
                        fontSize = 12.sp,
                        color = SeekerColors.TextMuted,
                    )
                    OutlinedTextField(
                        value = draftUrl,
                        onValueChange = { draftUrl = it },
                        singleLine = true,
                        label = { Text("Proxy Base URL") },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.configureApiBaseUrl(draftUrl)
                    showEndpointDialog = false
                }) {
                    Text("Save", color = SeekerColors.SolanaGreen)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndpointDialog = false }) {
                    Text("Cancel", color = SeekerColors.TextMuted)
                }
            },
        )
    }
}
