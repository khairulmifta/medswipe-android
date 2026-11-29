package com.medswipe.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Lightweight monochrome outline category glyphs. Drawn locally on Canvas:
 * no emoji, image download, icon font, or runtime network dependency.
 */
@Composable
fun CategoryGlyph(code: String, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    Canvas(modifier.size(32.dp)) {
        val sx = size.width / 24f
        val sy = size.height / 24f
        val sw = 1.8f * ((sx + sy) / 2f)
        val outline = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * sx, y * sy)
        fun strokePath(block: Path.() -> Unit) {
            drawPath(Path().apply(block), tint, style = outline)
        }
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) {
            drawLine(tint, p(x1, y1), p(x2, y2), strokeWidth = sw, cap = StrokeCap.Round)
        }
        when (code) {
            "CARDIO" -> strokePath {
                moveTo(12f * sx, 21f * sy)
                cubicTo(10f * sx, 19f * sy, 3f * sx, 14f * sy, 3f * sx, 8f * sy)
                cubicTo(3f * sx, 3f * sy, 9f * sx, 1f * sy, 12f * sx, 7f * sy)
                cubicTo(15f * sx, 1f * sy, 21f * sx, 3f * sy, 21f * sx, 8f * sy)
                cubicTo(21f * sx, 14f * sy, 14f * sx, 19f * sy, 12f * sx, 21f * sy)
                close()
            }
            "PULMO" -> {
                line(12f, 3f, 12f, 10f)
                line(12f, 7f, 9f, 10f)
                line(12f, 7f, 15f, 10f)
                strokePath {
                    moveTo(9f * sx, 10f * sy)
                    cubicTo(7f * sx, 8f * sy, 4f * sx, 9f * sy, 3f * sx, 13f * sy)
                    cubicTo(2f * sx, 17f * sy, 4f * sx, 21f * sy, 8f * sx, 20f * sy)
                    cubicTo(10f * sx, 19f * sy, 10f * sx, 15f * sy, 10f * sx, 12f * sy)
                }
                strokePath {
                    moveTo(15f * sx, 10f * sy)
                    cubicTo(17f * sx, 8f * sy, 20f * sx, 9f * sy, 21f * sx, 13f * sy)
                    cubicTo(22f * sx, 17f * sy, 20f * sx, 21f * sy, 16f * sx, 20f * sy)
                    cubicTo(14f * sx, 19f * sy, 14f * sx, 15f * sy, 14f * sx, 12f * sy)
                }
            }
            "GASTRO" -> strokePath {
                moveTo(8f * sx, 3f * sy)
                cubicTo(7f * sx, 7f * sy, 8f * sx, 9f * sy, 11f * sx, 10f * sy)
                cubicTo(14f * sx, 11f * sy, 14f * sx, 8f * sy, 17f * sx, 9f * sy)
                cubicTo(21f * sx, 10f * sy, 21f * sx, 16f * sy, 18f * sx, 19f * sy)
                cubicTo(15f * sx, 22f * sy, 7f * sx, 22f * sy, 5f * sx, 17f * sy)
                cubicTo(3f * sx, 13f * sy, 7f * sx, 11f * sy, 8f * sx, 3f * sy)
            }
            "NEPHRO" -> strokePath {
                moveTo(12f * sx, 2f * sy)
                cubicTo(10f * sx, 6f * sy, 4f * sx, 12f * sy, 4f * sx, 16f * sy)
                cubicTo(4f * sx, 21f * sy, 8f * sx, 23f * sy, 12f * sx, 23f * sy)
                cubicTo(16f * sx, 23f * sy, 20f * sx, 21f * sy, 20f * sx, 16f * sy)
                cubicTo(20f * sx, 12f * sy, 14f * sx, 6f * sy, 12f * sx, 2f * sy)
                close()
            }
            "ENDO" -> {
                strokePath {
                    moveTo(2f * sx, 13f * sy)
                    lineTo(7f * sx, 13f * sy)
                    lineTo(9f * sx, 7f * sy)
                    lineTo(12f * sx, 18f * sy)
                    lineTo(15f * sx, 10f * sy)
                    lineTo(17f * sx, 13f * sy)
                    lineTo(22f * sx, 13f * sy)
                }
            }
            "HEME" -> {
                strokePath {
                    moveTo(12f * sx, 2f * sy)
                    cubicTo(10f * sx, 6f * sy, 5f * sx, 11f * sy, 5f * sx, 16f * sy)
                    cubicTo(5f * sx, 20f * sy, 8f * sx, 22f * sy, 12f * sx, 22f * sy)
                    cubicTo(16f * sx, 22f * sy, 19f * sx, 20f * sy, 19f * sx, 16f * sy)
                    cubicTo(19f * sx, 11f * sy, 14f * sx, 6f * sy, 12f * sx, 2f * sy)
                    close()
                }
                line(9f, 16f, 15f, 16f)
            }
            "INFECT" -> {
                drawCircle(tint, radius = 5f * sx, center = p(12f, 12f), style = outline)
                drawCircle(tint, radius = 1f * sx, center = p(10f, 11f))
                drawCircle(tint, radius = 1f * sx, center = p(14f, 11f))
                line(10f, 5f, 8f, 2f); line(14f, 5f, 16f, 2f)
                line(7f, 9f, 3f, 7f); line(7f, 14f, 3f, 16f)
                line(17f, 9f, 21f, 7f); line(17f, 14f, 21f, 16f)
                line(9f, 17f, 7f, 21f); line(15f, 17f, 17f, 21f)
            }
            "RHEUM" -> {
                line(7f, 7f, 17f, 17f)
                drawCircle(tint, radius = 3f * sx, center = p(6f, 6f), style = outline)
                drawCircle(tint, radius = 3f * sx, center = p(18f, 18f), style = outline)
                line(4f, 9f, 9f, 4f); line(15f, 20f, 20f, 15f)
            }
            "ALLERGY" -> strokePath {
                moveTo(12f * sx, 2f * sy)
                lineTo(21f * sx, 6f * sy)
                lineTo(20f * sx, 13f * sy)
                cubicTo(19f * sx, 18f * sy, 15f * sx, 21f * sy, 12f * sx, 22f * sy)
                cubicTo(9f * sx, 21f * sy, 5f * sx, 18f * sy, 4f * sx, 13f * sy)
                lineTo(3f * sx, 6f * sy)
                close()
            }
            "GERI" -> {
                drawCircle(tint, radius = 3.2f * sx, center = p(12f, 7f), style = outline)
                strokePath {
                    moveTo(4f * sx, 21f * sy)
                    cubicTo(4f * sx, 16f * sy, 7f * sx, 13f * sy, 12f * sx, 13f * sy)
                    cubicTo(17f * sx, 13f * sy, 20f * sx, 16f * sy, 20f * sx, 21f * sy)
                }
            }
            else -> {
                strokePath {
                    moveTo(3f * sx, 5f * sy)
                    cubicTo(7f * sx, 3f * sy, 10f * sx, 4f * sy, 12f * sx, 6f * sy)
                    lineTo(12f * sx, 21f * sy)
                    cubicTo(9f * sx, 18f * sy, 6f * sx, 18f * sy, 3f * sx, 20f * sy)
                    close()
                }
                strokePath {
                    moveTo(21f * sx, 5f * sy)
                    cubicTo(17f * sx, 3f * sy, 14f * sx, 4f * sy, 12f * sx, 6f * sy)
                    lineTo(12f * sx, 21f * sy)
                    cubicTo(15f * sx, 18f * sy, 18f * sx, 18f * sy, 21f * sx, 20f * sy)
                    close()
                }
            }
        }
    }
}
