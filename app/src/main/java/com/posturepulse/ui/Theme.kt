package com.posturepulse.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.posturepulse.checks.Status

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/** Status colours are fixed (not dynamic) so red always means bad on every phone. */
fun Status.color(dark: Boolean): Color = when (this) {
    Status.PASS -> if (dark) Color(0xFF81C784) else Color(0xFF2E7D32)
    Status.WARN -> if (dark) Color(0xFFFFB74D) else Color(0xFFB26A00)
    Status.FAIL -> if (dark) Color(0xFFE57373) else Color(0xFFC62828)
    Status.INFO -> if (dark) Color(0xFF90CAF9) else Color(0xFF1565C0)
    Status.MANUAL, Status.UNKNOWN -> if (dark) Color(0xFFB0BEC5) else Color(0xFF546E7A)
}

fun scoreColor(score: Int, dark: Boolean): Color = when {
    score >= 75 -> Status.PASS.color(dark)
    score >= 60 -> Status.WARN.color(dark)
    else -> Status.FAIL.color(dark)
}

fun Status.label(): String = when (this) {
    Status.PASS -> "Good"
    Status.WARN -> "Improve"
    Status.FAIL -> "Fix"
    Status.INFO -> "Info"
    Status.MANUAL -> "Check yourself"
    Status.UNKNOWN -> "Not readable"
}
