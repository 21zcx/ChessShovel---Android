package com.chessshovel.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// ── Brand color tokens ─────────────────────────────────────────────
val BrandBG0        = Color(0xFF0D0818)   // deepest background
val BrandBG1        = Color(0xFF1A0F2E)   // glass panel base
val BrandBG2        = Color(0xFF2D1B4E)   // elevated card
val BrandGlowA      = Color(0xFF7B5CFA)   // primary violet
val BrandGlowB      = Color(0xFF65D9E0)   // secondary teal (ChessShovel arrow color)
val BrandDanger     = Color(0xFFEF5B6B)   // unsafe-square red
val BrandSafe       = Color(0xFF22C55E)   // safe-square green
val BrandWarning    = Color(0xFFF59E0B)   // fork alert amber
val BrandBrilliant  = Color(0xFFAB8DFF)   // brilliant move purple
val BrandSelected   = Color(0xFFF5C451)   // selected square yellow
val GlassStroke     = Color(0x26FFFFFF)   // 15% white
val GlassStroke2    = Color(0x40FFFFFF)   // 25% white for active
val TextPrimary     = Color(0xFFE8E0F0)
val TextSecondary   = Color(0xFFAA9EC0)
val TextDim         = Color(0xFF6B5F7E)

val DarkColorScheme = darkColorScheme(
    primary         = BrandGlowA,
    secondary       = BrandGlowB,
    tertiary        = BrandGlowB,
    background      = BrandBG0,
    surface         = BrandBG1,
    surfaceVariant  = BrandBG2,
    onPrimary       = Color.White,
    onSecondary     = BrandBG0,
    onBackground    = TextPrimary,
    onSurface       = TextPrimary,
    error           = BrandDanger,
)

@Composable
fun ChessShovelTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
