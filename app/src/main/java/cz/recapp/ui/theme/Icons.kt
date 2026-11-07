package cz.recapp.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// The icons of the design: 24px grid, 2px round strokes (or solid for play / stop).
object RecappIcons {
    private fun stroked(name: String, vararg paths: String) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 2f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    private fun solid(name: String, path: String) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
            .addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black))
            .build()

    val Mic = stroked(
        "Mic",
        "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z",
        "M5 11a7 7 0 0 0 14 0M12 18v3",
    )
    val Notes = stroked("Notes", "M5 6h14M5 12h14M5 18h9")
    val Moon = stroked("Moon", "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z")
    val Search = stroked("Search", "M5 11a6 6 0 1 0 12 0a6 6 0 1 0-12 0", "M20 20l-4.5-4.5")
    val ChevronDown = stroked("ChevronDown", "M6 9l6 6 6-6")
    val Bolt = stroked("Bolt", "M13 3L5 14h6l-1 7 8-11h-6z")
    val Transcript = stroked("Transcript", "M5 6.5h14M5 11.5h14M5 16.5h9")
    val Copy = stroked(
        "Copy",
        "M11 9h7a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2h-7a2 2 0 0 1-2-2v-7a2 2 0 0 1 2-2z",
        "M5 15V6a2 2 0 0 1 2-2h9",
    )
    val Share = stroked("Share", "M12 15V4M8 8l4-4 4 4M5 13v6h14v-6")
    val Close = stroked("Close", "M6 6l12 12M18 6L6 18")
    val Play = solid("Play", "M8 5v14l11-7z")
    val Pause = solid("Pause", "M7 5h3v14H7zM14 5h3v14h-3z")
    val Stop = solid("Stop", "M8 5h8a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3H8a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3z")
}
