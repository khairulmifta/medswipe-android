package com.medswipe.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF00658E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC7E7FF),
    onPrimaryContainer = Color(0xFF001E2E),
    secondary = Color(0xFF4F616E),
    surface = Color(0xFFFBFCFE),
    background = Color(0xFFFBFCFE),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF85CFFF),
    onPrimary = Color(0xFF00344C),
    primaryContainer = Color(0xFF004C6C),
    onPrimaryContainer = Color(0xFFC7E7FF),
    secondary = Color(0xFFB7C9D8),
)

/** Feedback colours. Colour is never the only signal: labels/icons accompany it. */
@Immutable
data class FeedbackColors(
    val correct: Color,
    val correctContainer: Color,
    val onCorrectContainer: Color,
    val wrong: Color,
    val wrongContainer: Color,
    val onWrongContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
)

private val LightFeedback = FeedbackColors(
    correct = Color(0xFF1B7F3B),
    correctContainer = Color(0xFFD8F5DF),
    onCorrectContainer = Color(0xFF00210B),
    wrong = Color(0xFFB3261E),
    wrongContainer = Color(0xFFFCDAD6),
    onWrongContainer = Color(0xFF410002),
    neutral = Color(0xFF6F7979),
    neutralContainer = Color(0xFFE3E6E8),
)

private val DarkFeedback = FeedbackColors(
    correct = Color(0xFF7EDB98),
    correctContainer = Color(0xFF00531F),
    onCorrectContainer = Color(0xFFD8F5DF),
    wrong = Color(0xFFFFB4AB),
    wrongContainer = Color(0xFF93000A),
    onWrongContainer = Color(0xFFFFDAD6),
    neutral = Color(0xFF8E9192),
    neutralContainer = Color(0xFF3A3F42),
)

val LocalFeedbackColors = staticCompositionLocalOf { LightFeedback }

@Composable
fun MedSwipeTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalFeedbackColors provides if (darkTheme) DarkFeedback else LightFeedback,
    ) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, content = content)
    }
}
