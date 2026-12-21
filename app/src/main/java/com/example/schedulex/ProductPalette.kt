package com.example.schedulex

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

@Composable
fun productColorScheme(settings: Settings, prefs: ProductPreferences): ColorScheme {
    val dark = settings.theme == 2 || (settings.theme == 0 && isSystemInDarkTheme())
    val accent = Color(prefs.accent)
    return if (dark) darkColorScheme(
        primary = accent,
        secondaryContainer = lerp(Color(0xFF1B2528), accent, .24f), onSecondaryContainer = Color.White,
        background = if (prefs.amoled) Color.Black else Color(0xFF101719),
        surface = Color(0xFF1B2528), onSurface = Color(0xFFF0F5F1)
    ) else lightColorScheme(
        primary = lerp(Color.Black, accent, .48f),
        secondaryContainer = lerp(Color.White, accent, .42f), onSecondaryContainer = Color(0xFF172522),
        background = Color(0xFFF2F4F1), surface = Color.White
    )
}
