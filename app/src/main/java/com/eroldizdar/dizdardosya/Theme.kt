package com.eroldizdar.dizdardosya

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgStart = Color(0xFF0A0E17)
val BgEnd = Color(0xFF05070A)
val AccentCyan = Color(0xFF00E5FF)
val TextPrimary = Color(0xFFF8FAFC)
val TextSecondary = Color(0xFF94A3B8)
val SearchBarBg = Color(0xFF10182B)
val CardBgFocused = Color(0xFF1A2A48)

@Composable
fun DizdarDosyaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = AccentCyan,
            background = BgEnd,
            surface = SearchBarBg,
            onPrimary = BgStart,
            onBackground = TextPrimary,
            onSurface = TextPrimary
        ),
        content = content
    )
}
