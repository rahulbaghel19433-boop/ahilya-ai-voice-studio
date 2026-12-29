package com.ahilya.studio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AhilyaColors {
    val NavyDeep = Color(0xFF0A0F1F)
    val NavySurface = Color(0xFF121A33)
    val NavyCard = Color(0xFF192344)
    val NavyCardBorder = Color(0xFF283766)
    val PurplePrimary = Color(0xFF7C3AED)
    val BlueAccent = Color(0xFF2563EB)
    val CyanHighlight = Color(0xFF38BDF8)
    val EmeraldReady = Color(0xFF10B981)
    val AmberWarn = Color(0xFFF59E0B)
    val RoseDanger = Color(0xFFF43F5E)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)

    val StudioGradient = Brush.linearGradient(
        colors = listOf(PurplePrimary, BlueAccent)
    )

    val SubtleSurfaceGradient = Brush.verticalGradient(
        colors = listOf(Color(0xFF1B254B), NavyCard)
    )
}

private val AhilyaDarkScheme = darkColorScheme(
    primary = AhilyaColors.PurplePrimary,
    onPrimary = Color.White,
    secondary = AhilyaColors.BlueAccent,
    onSecondary = Color.White,
    tertiary = AhilyaColors.CyanHighlight,
    background = AhilyaColors.NavyDeep,
    onBackground = AhilyaColors.TextPrimary,
    surface = AhilyaColors.NavySurface,
    onSurface = AhilyaColors.TextPrimary,
    surfaceVariant = AhilyaColors.NavyCard,
    onSurfaceVariant = AhilyaColors.TextSecondary,
    outline = AhilyaColors.NavyCardBorder,
    error = AhilyaColors.RoseDanger,
)

private val AhilyaTypography = Typography(
    headlineMedium = TextStyle(
        fontSize = 24.sp,
        fontWeight = FontWeight.Bold,
        color = AhilyaColors.TextPrimary,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontSize = 19.sp,
        fontWeight = FontWeight.SemiBold,
        color = AhilyaColors.TextPrimary,
    ),
    titleMedium = TextStyle(
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        color = AhilyaColors.TextPrimary,
    ),
    bodyMedium = TextStyle(
        fontSize = 14.sp,
        color = AhilyaColors.TextPrimary,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontSize = 12.sp,
        color = AhilyaColors.TextSecondary,
        lineHeight = 16.sp,
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        color = AhilyaColors.TextSecondary,
    ),
)

@Composable
fun AhilyaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AhilyaDarkScheme,
        typography = AhilyaTypography,
        content = content,
    )
}
