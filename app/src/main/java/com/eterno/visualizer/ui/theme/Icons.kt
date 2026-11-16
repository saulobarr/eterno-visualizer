package com.eterno.visualizer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Redesign: one vector icon family for the whole app (24 dp grid, 1.8 stroke,
 * round caps), replacing emoji and text symbols used as icons. Drawn for
 * Eterno Studio; tint with Icon(..., tint = ...).
 */
object EternoIcons {
    private fun icon(name: String, vararg strokes: String, fills: List<String> = emptyList()): ImageVector {
        val b = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        for (d in strokes) b.addPath(PathParser().parsePathString(d).toNodes(), fill = null,
            stroke = SolidColor(Color.Black), strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        for (d in fills) b.addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
        return b.build()
    }

    val Home = icon("home", "M3.5 10.5 12 3.5l8.5 7V20a1 1 0 0 1-1 1H15v-6H9v6H4.5a1 1 0 0 1-1-1z")
    val Music = icon("music", "M9 18V5.5l11-2.5v13", "M3 18a3 3 0 1 0 6 0a3 3 0 1 0-6 0", "M14 16a3 3 0 1 0 6 0a3 3 0 1 0-6 0")
    val Create = icon("create", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0", "M12 8v8M8 12h8")
    val Projects = icon("projects", "M3 7.5a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2V18a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Export = icon("export", "M12 3.5v11M7.5 10l4.5 4.5 4.5-4.5", "M5 20.5h14")
    val Play = icon("play", fills = listOf("M8 5.2v13.6a.8.8 0 0 0 1.2.7l10.6-6.8a.8.8 0 0 0 0-1.4L9.2 4.5A.8.8 0 0 0 8 5.2z"))
    val Pause = icon("pause", fills = listOf("M6.5 5h3.5v14H6.5z", "M14 5h3.5v14H14z"))
    val Search = icon("search", "M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0", "m20 20-3.6-3.6")
    val More = icon("more", fills = listOf("M10.5 5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0",
        "M10.5 12a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0", "M10.5 19a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0"))
    val Back = icon("back", "m15 18-6-6 6-6")
    val Chevron = icon("chevron", "m9 18 6-6-6-6")
    val Save = icon("save", "M5 3.5h11l3.5 3.5V19a1.5 1.5 0 0 1-1.5 1.5H5A1.5 1.5 0 0 1 3.5 19V5A1.5 1.5 0 0 1 5 3.5z",
        "M7.5 3.5v4.5h7.5", "M7.5 20.5v-6.5h9v6.5")
    val Share = icon("share", "M12 15V3.5M7.5 8 12 3.5 16.5 8", "M5 20.5h14")
    val Infinity = icon("infinity", "M6.6 8.5C3.9 8.5 2.5 10.2 2.5 12s1.4 3.5 4.1 3.5C10 15.5 14 8.5 17.4 8.5c2.7 0 4.1 1.7 4.1 3.5s-1.4 3.5-4.1 3.5C14 15.5 10 8.5 6.6 8.5z")
    val Waveform = icon("waveform", "M3 11v2M6.5 8.5v7M10 5v14M13.5 8v8M17 6v12M20.5 10.5v3")
    val Visual = icon("visual", "M12 3.5 3 8.2l9 4.7 9-4.7z", "M3 12.5l9 4.7 9-4.7", "M3 16.8l9 4.7 9-4.7")
    val Rhythm = icon("rhythm", "M2.5 12h4l2.5-6 4 12 2.5-6h6")
    val Effects = icon("effects", "M12 3v4M12 17v4M3 12h4M17 12h4", "M6.2 6.2 8.6 8.6M15.4 15.4l2.4 2.4M6.2 17.8l2.4-2.4M15.4 8.6l2.4-2.4")
    val Content = icon("content", "M5 6.5V4.5h14v2", "M12 4.5v15", "M9 19.5h6")
    val Image = icon("image", "M3.5 6a2 2 0 0 1 2-2h13a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-13a2 2 0 0 1-2-2z",
        "m4 17 5-5 4 4 2.5-2.5L20 18", "M14.5 8.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0-3 0")
    val Check = icon("check", "m5 12.5 4.5 4.5L19 7")
    val Undo = icon("undo", "M9 14 4 9l5-5", "M4 9h10.5a5.5 5.5 0 0 1 0 11H11")
    val Redo = icon("redo", "m15 14 5-5-5-5", "M20 9H9.5a5.5 5.5 0 0 0 0 11H13")
    val Styles = icon("styles", "M12 3.5a8.5 8.5 0 1 0 0 17c1.2 0 1.7-.9 1.4-1.8-.4-1.1.3-2.2 1.5-2.2H17a3.5 3.5 0 0 0 3.5-3.5C20.5 7.4 16.7 3.5 12 3.5z",
        "M7.5 11a1 1 0 1 0 2 0a1 1 0 1 0-2 0", "M11 7.5a1 1 0 1 0 2 0a1 1 0 1 0-2 0", "M14.5 10a1 1 0 1 0 2 0a1 1 0 1 0-2 0")
    val Folder = Projects
    val Close = icon("close", "M6 6l12 12M18 6 6 18")
}
