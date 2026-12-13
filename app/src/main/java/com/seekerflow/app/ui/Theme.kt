package com.seekerflow.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SeekerColors {
    val Obsidian = Color(0xFF070B14)
    val SurfaceCard = Color(0xFF101829)
    val SurfaceElevated = Color(0xFF162138)
    val BorderSubtle = Color(0xFF22314F)
    val SolanaGreen = Color(0xFF14F195)
    val SolanaViolet = Color(0xFF9945FF)
    val CyanAccent = Color(0xFF00C2FF)
    val CoinGeckoLime = Color(0xFF8DC647)
    val DangerRed = Color(0xFFFF5A79)
    val WarnAmber = Color(0xFFFBBF24)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextMuted = Color(0xFF94A3B8)
}

private val SeekerDarkScheme = darkColorScheme(
    primary = SeekerColors.SolanaGreen,
    onPrimary = Color(0xFF041019),
    secondary = SeekerColors.SolanaViolet,
    onSecondary = Color.White,
    background = SeekerColors.Obsidian,
    onBackground = SeekerColors.TextPrimary,
    surface = SeekerColors.SurfaceCard,
    onSurface = SeekerColors.TextPrimary,
    surfaceVariant = SeekerColors.SurfaceElevated,
    onSurfaceVariant = SeekerColors.TextMuted,
    error = SeekerColors.DangerRed,
    outline = SeekerColors.BorderSubtle,
)

@Composable
fun SeekerFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SeekerDarkScheme,
        content = content,
    )
}
