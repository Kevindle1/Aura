package com.aura.tv.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Pictogrammes minimalistes dessinés à la main (24×24) : évite la dépendance material-icons-extended. */
object AuraIcons {
    private fun icon(name: String, block: ImageVector.Builder.() -> Unit) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private fun ImageVector.Builder.stroke(d: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit) =
        path(stroke = SolidColor(Color.White), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = d)

    val Play = icon("play") { path(fill = SolidColor(Color.White)) { moveTo(7f, 4.5f); lineTo(19.5f, 12f); lineTo(7f, 19.5f); close() } }
    val Pause = icon("pause") {
        path(fill = SolidColor(Color.White)) { moveTo(6.5f, 4.5f); lineTo(10f, 4.5f); lineTo(10f, 19.5f); lineTo(6.5f, 19.5f); close() }
        path(fill = SolidColor(Color.White)) { moveTo(14f, 4.5f); lineTo(17.5f, 4.5f); lineTo(17.5f, 19.5f); lineTo(14f, 19.5f); close() }
    }
    val Star = icon("star") {
        path(fill = SolidColor(Color.White)) {
            moveTo(12f, 3.5f); lineTo(14.6f, 9f); lineTo(20.5f, 9.6f); lineTo(16f, 13.6f); lineTo(17.3f, 19.5f)
            lineTo(12f, 16.5f); lineTo(6.7f, 19.5f); lineTo(8f, 13.6f); lineTo(3.5f, 9.6f); lineTo(9.4f, 9f); close()
        }
    }
    val Plus = icon("plus") { stroke { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) } }
    val Check = icon("check") { stroke { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) } }
    val Download = icon("download") { stroke { moveTo(12f, 4f); lineTo(12f, 15f); moveTo(7f, 10f); lineTo(12f, 15f); lineTo(17f, 10f); moveTo(5f, 19f); lineTo(19f, 19f) } }
    val Restart = icon("restart") {
        stroke { moveTo(5f, 12f); arcToRelative(7f, 7f, 0f, true, false, 2.05f, -4.95f); moveTo(4.5f, 4f); lineTo(4.5f, 8.5f); lineTo(9f, 8.5f) }
    }
    val Audio = icon("audio") {
        stroke { moveTo(4f, 9.5f); lineTo(4f, 14.5f); lineTo(8f, 14.5f); lineTo(13f, 19f); lineTo(13f, 5f); lineTo(8f, 9.5f); close() }
        stroke { moveTo(16.5f, 9f); quadToRelative(2f, 3f, 0f, 6f) }
    }
    val Search = icon("search") { stroke { moveTo(17f, 10.5f); arcToRelative(6.5f, 6.5f, 0f, true, true, -13f, 0f); arcToRelative(6.5f, 6.5f, 0f, true, true, 13f, 0f); moveTo(15.5f, 15.5f); lineTo(20f, 20f) } }
    val Episodes = icon("episodes") { stroke { moveTo(4f, 6f); lineTo(20f, 6f); moveTo(4f, 12f); lineTo(20f, 12f); moveTo(4f, 18f); lineTo(14f, 18f) } }
    val Layers = icon("layers") {
        stroke { moveTo(12f, 4f); lineTo(20f, 8.5f); lineTo(12f, 13f); lineTo(4f, 8.5f); close() }
        stroke { moveTo(4f, 12.5f); lineTo(12f, 17f); lineTo(20f, 12.5f); moveTo(4f, 16.5f); lineTo(12f, 21f); lineTo(20f, 16.5f) }
    }
    val Grid = icon("grid") {
        stroke {
            moveTo(4.5f, 4.5f); lineTo(10.5f, 4.5f); lineTo(10.5f, 10.5f); lineTo(4.5f, 10.5f); close()
            moveTo(13.5f, 4.5f); lineTo(19.5f, 4.5f); lineTo(19.5f, 10.5f); lineTo(13.5f, 10.5f); close()
            moveTo(4.5f, 13.5f); lineTo(10.5f, 13.5f); lineTo(10.5f, 19.5f); lineTo(4.5f, 19.5f); close()
            moveTo(13.5f, 13.5f); lineTo(19.5f, 13.5f); lineTo(19.5f, 19.5f); lineTo(13.5f, 19.5f); close()
        }
    }
    val Lock = icon("lock") {
        stroke { moveTo(6f, 11f); lineTo(18f, 11f); lineTo(18f, 20f); lineTo(6f, 20f); close() }
        stroke { moveTo(8.5f, 11f); lineTo(8.5f, 8f); arcToRelative(3.5f, 3.5f, 0f, false, true, 7f, 0f); lineTo(15.5f, 11f) }
    }
    val Info = icon("info") {
        stroke { moveTo(20f, 12f); arcToRelative(8f, 8f, 0f, true, true, -16f, 0f); arcToRelative(8f, 8f, 0f, true, true, 16f, 0f) }
        stroke { moveTo(12f, 11f); lineTo(12f, 16.5f); moveTo(12f, 7.6f); lineTo(12f, 7.7f) }
    }
    val Person = icon("person") {
        stroke { moveTo(15.5f, 8f); arcToRelative(3.5f, 3.5f, 0f, true, true, -7f, 0f); arcToRelative(3.5f, 3.5f, 0f, true, true, 7f, 0f) }
        stroke { moveTo(5f, 20f); quadToRelative(7f, -9f, 14f, 0f) }
    }
    val Chevron = icon("chevron") { stroke { moveTo(9.5f, 6f); lineTo(15.5f, 12f); lineTo(9.5f, 18f) } }
}
