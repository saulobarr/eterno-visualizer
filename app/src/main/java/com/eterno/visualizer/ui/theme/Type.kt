package com.eterno.visualizer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.eterno.visualizer.R

/**
 * Design 1 type: Space Grotesk (SIL OFL) for titles and the wordmark — geometric with
 * a technical edge, like the labels on a mixing desk — and Inter (SIL OFL) for all of
 * the interface, with tabular figures so times, ms and percentages never jitter.
 * Licences in docs/licenses/. Scale: 1.2 (balanced), base 15 sp.
 */
object EternoFonts {
    val Display = FontFamily(
        Font(R.font.space_grotesk_medium, FontWeight.Medium),
        Font(R.font.space_grotesk_bold, FontWeight.Bold),
        Font(R.font.space_grotesk_bold, FontWeight.SemiBold),
    )
    val Ui = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
    )
    /** Tabular figures: digits all the same width (timers, sliders, ms). */
    const val TABULAR = "tnum"
}

val EternoTypography = Typography(
    headlineLarge = TextStyle(fontFamily = EternoFonts.Display, fontSize = 30.sp,
        fontWeight = FontWeight.Bold, lineHeight = 34.sp, letterSpacing = (-0.02).em),
    titleLarge = TextStyle(fontFamily = EternoFonts.Display, fontSize = 22.sp,
        fontWeight = FontWeight.Bold, lineHeight = 28.sp, letterSpacing = (-0.01).em),
    titleMedium = TextStyle(fontFamily = EternoFonts.Ui, fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = EternoFonts.Ui, fontSize = 15.sp,
        fontWeight = FontWeight.Normal, lineHeight = 22.sp, fontFeatureSettings = EternoFonts.TABULAR),
    bodyMedium = TextStyle(fontFamily = EternoFonts.Ui, fontSize = 13.sp,
        fontWeight = FontWeight.Normal, lineHeight = 19.sp, fontFeatureSettings = EternoFonts.TABULAR),
    labelLarge = TextStyle(fontFamily = EternoFonts.Ui, fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold, lineHeight = 16.sp, fontFeatureSettings = EternoFonts.TABULAR),
)
