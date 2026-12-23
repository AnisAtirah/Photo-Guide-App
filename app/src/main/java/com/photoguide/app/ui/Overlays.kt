package com.photoguide.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.photoguide.app.FrameInfo
import com.photoguide.app.FrameMapper
import com.photoguide.app.GridType
import com.photoguide.app.MotionInfo
import kotlin.math.abs
import kotlin.math.min

private val GridColor = Color.White.copy(alpha = 0.55f)
private val GoodColor = Color(0xFFFFE082)

@Composable
fun GridOverlay(grid: GridType, modifier: Modifier = Modifier) {
    if (grid == GridType.NONE) return
    Canvas(modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val sw = 1.dp.toPx()
        fun v(x: Float) = drawLine(GridColor, Offset(x, 0f), Offset(x, h), sw)
        fun hz(y: Float) = drawLine(GridColor, Offset(0f, y), Offset(w, y), sw)
        when (grid) {
            GridType.THIRDS -> {
                v(w / 3f); v(2f * w / 3f); hz(h / 3f); hz(2f * h / 3f)
            }
            GridType.PHI -> {
                v(w * 0.382f); v(w * 0.618f); hz(h * 0.382f); hz(h * 0.618f)
            }
            GridType.CENTER -> {
                val c = Offset(w / 2f, h / 2f)
                val r = min(w, h) * 0.06f
                drawLine(GridColor, c - Offset(r, 0f), c + Offset(r, 0f), sw)
                drawLine(GridColor, c - Offset(0f, r), c + Offset(0f, r), sw)
                drawCircle(GridColor, min(w, h) * 0.28f, c, style = Stroke(sw))
            }
            GridType.DIAGONAL -> {
                drawLine(GridColor, Offset(0f, 0f), Offset(w, h), sw)
                drawLine(GridColor, Offset(w, 0f), Offset(0f, h), sw)
            }
            GridType.SQUARE -> {
                for (i in 1..3) { v(w * i / 4f); hz(h * i / 4f) }
            }
            GridType.SPIRAL -> {
                var l = 0f
                var t = 0f
                var rw = w
                var rh = h
                val stroke = Stroke(sw)
                for (step in 0 until 9) {
                    val s = min(rw, rh)
                    if (s < 2f) break
                    when (step % 4) {
                        0 -> { // square at top, arc centre bottom-left
                            drawArc(GridColor, 270f, 90f, false, Offset(l - s, t), Size(2 * s, 2 * s), style = stroke)
                            t += s; rh -= s
                        }
                        1 -> { // square at right, arc centre top-left
                            val cx = l + rw - s
                            drawArc(GridColor, 0f, 90f, false, Offset(cx - s, t - s), Size(2 * s, 2 * s), style = stroke)
                            rw -= s
                        }
                        2 -> { // square at bottom, arc centre top-right
                            val cy = t + rh - s
                            drawArc(GridColor, 90f, 90f, false, Offset(l + s - s, cy - s), Size(2 * s, 2 * s), style = stroke)
                            rh -= s
                        }
                        else -> { // square at left, arc centre bottom-right
                            drawArc(GridColor, 180f, 90f, false, Offset(l, t), Size(2 * s, 2 * s), style = stroke)
                            l += s; rw -= s
                        }
                    }
                }
            }
            GridType.NONE -> Unit
        }
    }
}

@Composable
fun FaceBoxes(info: FrameInfo, boxAspect: Float, modifier: Modifier = Modifier) {
    if (info.faces.isEmpty() || boxAspect <= 0f) return
    Canvas(modifier.fillMaxSize()) {
        val stroke = Stroke(1.dp.toPx())
        info.faces.forEach { f ->
            val r = FrameMapper.mapBox(f.box, info, boxAspect)
            drawRoundRect(
                Color.White.copy(alpha = 0.8f),
                topLeft = Offset(r.left * size.width, r.top * size.height),
                size = Size(r.width() * size.width, r.height() * size.height),
                cornerRadius = CornerRadius(8.dp.toPx()),
                style = stroke,
            )
        }
    }
}

/** Two fixed side marks and a middle line that turns with the phone. They join up when straight. */
@Composable
fun LevelLine(tilt: Float, modifier: Modifier = Modifier) {
    val level = abs(tilt) < 1f
    Canvas(modifier.fillMaxSize()) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val color = if (level) GoodColor else Color.White.copy(alpha = 0.85f)
        val sw = if (level) 2.dp.toPx() else 1.2.dp.toPx()
        val w = size.width
        drawLine(color, Offset(w * 0.3f, c.y), Offset(w * 0.4f, c.y), sw, StrokeCap.Round)
        drawLine(color, Offset(w * 0.6f, c.y), Offset(w * 0.7f, c.y), sw, StrokeCap.Round)
        rotate(-tilt, c) {
            drawLine(color, Offset(w * 0.42f, c.y), Offset(w * 0.58f, c.y), sw, StrokeCap.Round)
        }
    }
}

/** A bubble level for top-down food shots. The dot sits in the middle when the phone is flat. */
@Composable
fun FoodBubble(motion: MotionInfo, modifier: Modifier = Modifier) {
    val flat = motion.flatness < 8f
    Canvas(modifier.fillMaxSize()) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = 30.dp.toPx()
        val color = if (flat) GoodColor else Color.White.copy(alpha = 0.85f)
        drawCircle(color, r, c, style = Stroke(1.2.dp.toPx()))
        val dot = Offset(
            (c.x + motion.gx * r * 2.5f).coerceIn(c.x - r, c.x + r),
            (c.y - motion.gy * r * 2.5f).coerceIn(c.y - r, c.y + r),
        )
        if (motion.flatness < 40f) drawCircle(color, 5.dp.toPx(), dot)
    }
}

/** A thin line slider with a small dot, like the reference design. */
@Composable
fun ThinSlider(value: Float, onChange: (Float) -> Unit, color: Color, modifier: Modifier = Modifier) {
    val change by rememberUpdatedState(onChange)
    Canvas(
        modifier
            .fillMaxWidth()
            .height(28.dp)
            .pointerInput(Unit) {
                detectTapGestures { change((it.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { ch, _ ->
                    ch.consume()
                    change((ch.position.x / size.width).coerceIn(0f, 1f))
                }
            }
    ) {
        val y = size.height / 2f
        drawLine(color.copy(alpha = 0.6f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        drawCircle(color, 5.dp.toPx(), Offset(size.width * value.coerceIn(0f, 1f), y))
    }
}
