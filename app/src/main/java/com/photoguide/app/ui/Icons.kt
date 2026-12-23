package com.photoguide.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.photoguide.app.TouchUp
import kotlin.math.cos
import kotlin.math.sin

enum class IconKind { FLASH, FLASH_OFF, DOTS, GALLERY, FLIP, WAND, LOOKS, SMOOTH, BRIGHTEN, SLIM, EYES, BACKGROUND, BACK, SHARE, TRASH, CLOSE }

fun TouchUp.icon(): IconKind = when (this) {
    TouchUp.SMOOTH -> IconKind.SMOOTH
    TouchUp.BRIGHTEN -> IconKind.BRIGHTEN
    TouchUp.SLIM -> IconKind.SLIM
    TouchUp.EYES -> IconKind.EYES
    TouchUp.BACKGROUND -> IconKind.BACKGROUND
}

/** Thin line icons drawn in code, to match the minimal camera style. */
@Composable
fun LineIcon(kind: IconKind, color: Color, modifier: Modifier = Modifier, size: Dp = 24.dp) {
    Canvas(modifier.size(size)) {
        val s = this.size.minDimension
        val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * s, y * s)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, p(x1, y1), p(x2, y2), strokeWidth = stroke.width, cap = StrokeCap.Round)

        when (kind) {
            IconKind.FLASH, IconKind.FLASH_OFF -> {
                val bolt = Path().apply {
                    moveTo(0.56f * s, 0.12f * s); lineTo(0.28f * s, 0.54f * s); lineTo(0.48f * s, 0.54f * s)
                    lineTo(0.42f * s, 0.88f * s); lineTo(0.72f * s, 0.44f * s); lineTo(0.52f * s, 0.44f * s); close()
                }
                drawPath(bolt, color, style = stroke)
                if (kind == IconKind.FLASH_OFF) line(0.18f, 0.18f, 0.82f, 0.82f)
            }
            IconKind.DOTS -> listOf(0.25f, 0.5f, 0.75f).forEach { drawCircle(color, 0.06f * s, p(it, 0.5f)) }
            IconKind.GALLERY -> {
                drawRoundRect(color, p(0.15f, 0.2f), Size(0.7f * s, 0.6f * s),
                    androidx.compose.ui.geometry.CornerRadius(0.08f * s), style = stroke)
                val path = Path().apply {
                    moveTo(0.22f * s, 0.72f * s); lineTo(0.42f * s, 0.5f * s); lineTo(0.56f * s, 0.64f * s)
                    lineTo(0.66f * s, 0.55f * s); lineTo(0.8f * s, 0.72f * s)
                }
                drawPath(path, color, style = stroke)
                drawCircle(color, 0.06f * s, p(0.66f, 0.36f), style = stroke)
            }
            IconKind.FLIP -> {
                drawArc(color, 20f, 300f, false, p(0.18f, 0.18f), Size(0.64f * s, 0.64f * s), style = stroke)
                val a = Math.toRadians(320.0)
                val end = Offset((0.5f + 0.32f * cos(a).toFloat()) * s, (0.5f + 0.32f * sin(a).toFloat()) * s)
                drawLine(color, end, end + Offset(0.12f * s, 0.0f), stroke.width, StrokeCap.Round)
                drawLine(color, end, end + Offset(0.02f * s, -0.12f * s), stroke.width, StrokeCap.Round)
                drawCircle(color, 0.07f * s, p(0.5f, 0.5f), style = stroke)
            }
            IconKind.WAND -> {
                line(0.22f, 0.8f, 0.62f, 0.4f)
                sparkle(color, p(0.74f, 0.27f), 0.11f * s, stroke.width)
                drawCircle(color, 0.025f * s, p(0.5f, 0.2f))
                drawCircle(color, 0.025f * s, p(0.84f, 0.52f))
            }
            IconKind.LOOKS -> {
                val r = 0.2f * s
                drawCircle(color, r, p(0.5f, 0.36f), style = stroke)
                drawCircle(color, r, p(0.37f, 0.6f), style = stroke)
                drawCircle(color, r, p(0.63f, 0.6f), style = stroke)
            }
            IconKind.SMOOTH -> {
                drawOval(color, p(0.28f, 0.16f), Size(0.44f * s, 0.68f * s), style = stroke)
                sparkle(color, p(0.82f, 0.22f), 0.08f * s, stroke.width)
                sparkle(color, p(0.16f, 0.7f), 0.06f * s, stroke.width)
            }
            IconKind.BRIGHTEN -> {
                drawCircle(color, 0.15f * s, p(0.5f, 0.5f), style = stroke)
                for (i in 0 until 8) {
                    val a = Math.toRadians(i * 45.0)
                    val c = cos(a).toFloat()
                    val sn = sin(a).toFloat()
                    line(0.5f + 0.26f * c, 0.5f + 0.26f * sn, 0.5f + 0.36f * c, 0.5f + 0.36f * sn)
                }
            }
            IconKind.SLIM -> {
                drawOval(color, p(0.32f, 0.16f), Size(0.36f * s, 0.68f * s), style = stroke)
                line(0.08f, 0.42f, 0.17f, 0.5f); line(0.17f, 0.5f, 0.08f, 0.58f)
                line(0.92f, 0.42f, 0.83f, 0.5f); line(0.83f, 0.5f, 0.92f, 0.58f)
            }
            IconKind.EYES -> {
                val path = Path().apply {
                    moveTo(0.12f * s, 0.5f * s)
                    quadraticTo(0.5f * s, 0.18f * s, 0.88f * s, 0.5f * s)
                    quadraticTo(0.5f * s, 0.82f * s, 0.12f * s, 0.5f * s)
                    close()
                }
                drawPath(path, color, style = stroke)
                drawCircle(color, 0.1f * s, p(0.5f, 0.5f), style = stroke)
            }
            IconKind.BACKGROUND -> {
                drawCircle(color, 0.11f * s, p(0.5f, 0.36f), style = stroke)
                val path = Path().apply {
                    moveTo(0.27f * s, 0.82f * s)
                    quadraticTo(0.5f * s, 0.44f * s, 0.73f * s, 0.82f * s)
                }
                drawPath(path, color, style = stroke)
                listOf(0.14f to 0.24f, 0.86f to 0.24f, 0.12f to 0.62f, 0.88f to 0.62f).forEach { (x, y) ->
                    drawCircle(color, 0.03f * s, p(x, y))
                }
            }
            IconKind.BACK -> {
                line(0.78f, 0.5f, 0.24f, 0.5f)
                line(0.44f, 0.3f, 0.24f, 0.5f); line(0.24f, 0.5f, 0.44f, 0.7f)
            }
            IconKind.SHARE -> {
                val a = p(0.7f, 0.24f); val b = p(0.3f, 0.5f); val c = p(0.7f, 0.76f)
                drawLine(color, a, b, stroke.width); drawLine(color, b, c, stroke.width)
                listOf(a, b, c).forEach { drawCircle(color, 0.08f * s, it, style = stroke) }
            }
            IconKind.TRASH -> {
                line(0.2f, 0.3f, 0.8f, 0.3f)
                val handle = Path().apply {
                    moveTo(0.41f * s, 0.3f * s); lineTo(0.41f * s, 0.2f * s); lineTo(0.59f * s, 0.2f * s); lineTo(0.59f * s, 0.3f * s)
                }
                drawPath(handle, color, style = stroke)
                val body = Path().apply {
                    moveTo(0.29f * s, 0.3f * s); lineTo(0.33f * s, 0.84f * s); lineTo(0.67f * s, 0.84f * s); lineTo(0.71f * s, 0.3f * s)
                }
                drawPath(body, color, style = stroke)
            }
            IconKind.CLOSE -> {
                line(0.25f, 0.25f, 0.75f, 0.75f); line(0.75f, 0.25f, 0.25f, 0.75f)
            }
        }
    }
}

private fun DrawScope.sparkle(color: Color, c: Offset, r: Float, w: Float) {
    drawLine(color, c + Offset(0f, -r), c + Offset(0f, r), w, StrokeCap.Round)
    drawLine(color, c + Offset(-r, 0f), c + Offset(r, 0f), w, StrokeCap.Round)
}
