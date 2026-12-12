package com.example.freemusic.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * 中文字形高度大于拉丁字母，默认 lineHeight 会显得拥挤，这里统一放宽并对齐首末行。
 */
private val chineseLineHeightStyle =
    LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    )

private val defaults = Typography()

val FreeMusicTypography =
    Typography(
        headlineLarge =
        defaults.headlineLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            lineHeight = 36.sp,
            lineHeightStyle = chineseLineHeightStyle,
        ),
        headlineSmall =
        defaults.headlineSmall.copy(
            fontWeight = FontWeight.Bold,
            lineHeight = 34.sp,
            lineHeightStyle = chineseLineHeightStyle,
        ),
        titleLarge =
        defaults.titleLarge.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp,
            lineHeight = 27.sp,
            lineHeightStyle = chineseLineHeightStyle,
        ),
        bodyMedium =
        defaults.bodyMedium.copy(
            lineHeight = 20.sp,
            lineHeightStyle = chineseLineHeightStyle,
        ),
        bodySmall =
        defaults.bodySmall.copy(
            lineHeight = 18.sp,
            lineHeightStyle = chineseLineHeightStyle,
        ),
        labelSmall =
        TextStyle(
            fontSize = 11.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
        ),
    )
