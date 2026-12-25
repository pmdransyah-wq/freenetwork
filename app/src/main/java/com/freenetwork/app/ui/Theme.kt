package com.freenetwork.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Red = Color(0xFFDC2626)
val RedBright = Color(0xFFEF4444)
val Soft = Color(0xFFF8FAFC)

private val colors = lightColorScheme(
    primary = Red, onPrimary = Color.White,
    primaryContainer = Color(0xFFFEE2E2), onPrimaryContainer = Color(0xFF7F1D1D),
    secondaryContainer = Color(0xFFFEE2E2), onSecondaryContainer = Color(0xFF7F1D1D),
    background = Soft, surface = Color.White, surfaceVariant = Color(0xFFF1F5F9),
)

@Composable
fun FreeTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, content = content)
