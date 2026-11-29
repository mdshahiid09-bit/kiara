package com.flexiblesoftware.kiara.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

fun buildKiaraTypography(fontScale: Float = 1.0f, familyName: String = "Default"): Typography {
    val family = when (familyName) {
        "Monospace" -> FontFamily.Monospace
        "Serif" -> FontFamily.Serif
        "SansSerif" -> FontFamily.SansSerif
        else -> FontFamily.Default
    }
    return Typography(
        headlineLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Bold,
            fontSize = (26f * fontScale).sp,
            lineHeight = (32f * fontScale).sp
        ),
        headlineMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = (21f * fontScale).sp,
            lineHeight = (27f * fontScale).sp
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.SemiBold,
            fontSize = (16f * fontScale).sp,
            lineHeight = (22f * fontScale).sp
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = (15f * fontScale).sp,
            lineHeight = (22f * fontScale).sp
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Normal,
            fontSize = (13.5f * fontScale).sp,
            lineHeight = (19f * fontScale).sp
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = (13f * fontScale).sp,
            lineHeight = (18f * fontScale).sp
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontWeight = FontWeight.Medium,
            fontSize = (11f * fontScale).sp,
            lineHeight = (15f * fontScale).sp
        )
    )
}
