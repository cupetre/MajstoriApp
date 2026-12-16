package mk.rapportino.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Stroke icons from the design canvas (24-unit grid). Tinted by Icon(), so the stroke colour here is a placeholder. */
object AppIcons {
    val Home = stroke("home", "M3 10.5 12 3l9 7.5V21h-6v-6H9v6H3z")
    val People = stroke(
        "people",
        "M5 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M2 21c0-4 3-6 7-6s7 2 7 6", "M16 4a4 4 0 0 1 0 8", "M22 21c0-3-1.5-5-4-5.6",
    )
    val Person = stroke("person", "M8 8a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M4 21c0-4 3.5-6.5 8-6.5s8 2.5 8 6.5")
    val Calendar = stroke(
        "calendar", "M5 5h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V7a2 2 0 0 1 2 -2z", "M3 10h18M8 3v4M16 3v4",
    )
    val Document = stroke("document", "M6 3h9l4 4v14H6z", "M14 3v5h5M9 13h7M9 17h5")
    val Mic = stroke("mic", "M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1 -6 0V6a3 3 0 0 1 3 -3z", "M5 11a7 7 0 0 0 14 0", "M12 18v3")
    val Plus = stroke("plus", "M12 5v14M5 12h14", width = 2.8f)
    val Check = stroke("check", "M5 12l5 5 9-10", width = 2.8f)
    val ReportDone = stroke("report-done", "M6 3h9l4 4v14H6z", "M9 13l2 2 4-4")
    val ChevronRight = stroke("chevron-right", "M9 6l6 6-6 6", width = 2.4f)
    val Back = stroke("back", "M15 6l-6 6 6 6", width = 2.4f)
    val Phone = stroke("phone", "M5 4h4l2 5-2.5 1.5a11 11 0 0 0 5 5L15 13l5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2")
    val Pin = stroke("pin", "M12 21s-7-6.2-7-12a7 7 0 0 1 14 0c0 5.8-7 12-7 12z", "M9.5 9a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0")

    private fun stroke(name: String, vararg paths: String, width: Float = 2.2f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach { d ->
                addPath(
                    pathData = addPathNodes(d),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = width,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()
}
