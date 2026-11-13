package com.eterno.visualizer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Android system Sans: no bundled proprietary font file. */
val EternoTypography = Typography(
    headlineLarge=TextStyle(fontFamily=FontFamily.SansSerif,fontSize=27.sp,
        fontWeight=FontWeight.SemiBold,lineHeight=32.sp),
    titleLarge=TextStyle(fontFamily=FontFamily.SansSerif,fontSize=21.sp,
        fontWeight=FontWeight.SemiBold,lineHeight=28.sp),
    titleMedium=TextStyle(fontFamily=FontFamily.SansSerif,fontSize=16.sp,
        fontWeight=FontWeight.Medium,lineHeight=22.sp),
    bodyLarge=TextStyle(fontFamily=FontFamily.SansSerif,fontSize=15.sp,
        fontWeight=FontWeight.Normal,lineHeight=22.sp),
    bodyMedium=TextStyle(fontFamily=FontFamily.SansSerif,fontSize=13.sp,
        fontWeight=FontWeight.Normal,lineHeight=19.sp),
    labelLarge=TextStyle(fontFamily=FontFamily.SansSerif,fontSize=12.sp,
        fontWeight=FontWeight.SemiBold,lineHeight=16.sp)
)
