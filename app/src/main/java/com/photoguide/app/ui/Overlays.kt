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
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.photoguide.app.CompositionCoach
import com.photoguide.app.FrameInfo
import com.photoguide.app.Joint
import com.photoguide.app.ShotMode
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

private val Gold = Color(0xFFFFE082)

/** Mixes white and gold by [score] (0..1), so the outline warms up as the pose gets closer. */
fun matchColor(score: Float): Color {
    val s = score.coerceIn(0f, 1f)
    return Color(
        red = 1f + (Gold.red - 1f) * s,
        green = 1f + (Gold.green - 1f) * s,
        blue = 1f + (Gold.blue - 1f) * s,
        alpha = 0.95f,
    )
}

private val limbPairs = listOf(
    Joint.SL_SHOULDER to Joint.SL_ELBOW, Joint.SL_ELBOW to Joint.SL_WRIST,
    Joint.SR_SHOULDER to Joint.SR_ELBOW, Joint.SR_ELBOW to Joint.SR_WRIST,
    Joint.SL_HIP to Joint.SL_KNEE, Joint.SL_KNEE to Joint.SL_ANKLE,
    Joint.SR_HIP to Joint.SR_KNEE, Joint.SR_KNEE to Joint.SR_ANKLE,
)

/**
 * A hollow body outline: every part is drawn solid, then its inside is cut away,
 * which leaves one clean outline around the whole figure.
 */
@Composable
fun PoseOutline(points: Map<Joint, android.graphics.PointF>, color: Color, modifier: Modifier = Modifier, thumbnail: Boolean = false) {
    Canvas(
        modifier
            .fillMaxSize()
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    ) {
        fun o(j: Joint) = points[j]?.let { Offset(it.x * size.width, it.y * size.height) }
        val sl = o(Joint.SL_SHOULDER) ?: return@Canvas
        val sr = o(Joint.SR_SHOULDER) ?: return@Canvas
        val shoulderW = (sr - sl).getDistance().coerceAtLeast(4f)
        val nose = o(Joint.NOSE) ?: Offset((sl.x + sr.x) / 2f, sl.y - shoulderW * 0.6f)
        val headR = shoulderW * 0.33f
        val head = Offset(nose.x, nose.y - headR * 0.15f)
        val neckBottom = Offset((sl.x + sr.x) / 2f, (sl.y + sr.y) / 2f)
        val slHip = o(Joint.SL_HIP) ?: Offset(sl.x + shoulderW * 0.12f, sl.y + shoulderW * 1.5f)
        val srHip = o(Joint.SR_HIP) ?: Offset(sr.x - shoulderW * 0.12f, sr.y + shoulderW * 1.5f)
        val limbW = shoulderW * 0.3f

        if (thumbnail) {
            val sw = 1.3.dp.toPx()
            drawCircle(color, headR, head, style = Stroke(sw))
            drawLine(color, neckBottom, Offset(head.x, head.y + headR), sw)
            val torso = Path().apply { moveTo(sl.x, sl.y); lineTo(sr.x, sr.y); lineTo(srHip.x, srHip.y); lineTo(slHip.x, slHip.y); close() }
            drawPath(torso, color, style = Stroke(sw))
            for ((a, b) in limbPairs) {
                val pa = o(a) ?: continue
                val pb = o(b) ?: continue
                drawLine(color, pa, pb, sw, StrokeCap.Round)
            }
            return@Canvas
        }

        val t = (limbW * 0.14f).coerceIn(1.5.dp.toPx(), 3.dp.toPx())

        fun torsoPath(inset: Float): Path {
            val cx = (sl.x + sr.x + slHip.x + srHip.x) / 4f
            val cy = (sl.y + sr.y + slHip.y + srHip.y) / 4f
            val k = (1f - inset / (shoulderW / 2f)).coerceIn(0.1f, 1f)
            fun s(p: Offset) = Offset(cx + (p.x - cx) * k, cy + (p.y - cy) * k)
            val a = s(sl); val b = s(sr); val c = s(srHip); val d = s(slHip)
            return Path().apply { moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close() }
        }

        fun pass(paint: Color, grow: Float, blend: BlendMode) {
            drawCircle(paint, headR + grow, head, blendMode = blend)
            drawLine(paint, neckBottom, head, limbW * 0.9f + grow * 2f, StrokeCap.Round, blendMode = blend)
            drawPath(torsoPath(-grow), paint, blendMode = blend)
            drawPath(torsoPath(-grow), paint, style = Stroke(limbW * 0.6f + grow * 2f, join = StrokeJoin.Round), blendMode = blend)
            for ((a, b) in limbPairs) {
                val pa = o(a) ?: continue
                val pb = o(b) ?: continue
                drawLine(paint, pa, pb, limbW + grow * 2f, StrokeCap.Round, blendMode = blend)
            }
        }
        pass(color, t, BlendMode.SrcOver)
        pass(Color.Black, 0f, BlendMode.Clear)
    }
}

/** Small dots on the joints the camera is tracking, so you can see it working. */
@Composable
fun JointDots(joints: Map<Joint, android.graphics.PointF>, modifier: Modifier = Modifier) {
    if (joints.isEmpty()) return
    Canvas(modifier.fillMaxSize()) {
        joints.values.forEach {
            drawCircle(Color.White.copy(alpha = 0.75f), 3.dp.toPx(), Offset(it.x * size.width, it.y * size.height))
        }
    }
}

/** Landscape: the horizon the camera found, and the thirds line it should sit on. */
@Composable
fun HorizonOverlay(horizon: Float?, modifier: Modifier = Modifier) {
    if (horizon == null) return
    Canvas(modifier.fillMaxSize()) {
        val target = CompositionCoach.horizonTarget(horizon)
        val onLine = CompositionCoach.horizonOnLine(horizon)
        val ty = target * size.height
        drawLine(if (onLine) Gold else Color.White, Offset(0f, ty), Offset(size.width, ty), if (onLine) 2.dp.toPx() else 1.5.dp.toPx())
        if (!onLine) {
            val hy = horizon * size.height
            drawLine(
                Color.White.copy(alpha = 0.9f), Offset(0f, hy), Offset(size.width, hy), 1.2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
            )
            val x = size.width * 0.92f
            val dir = if (ty < hy) -1f else 1f
            drawLine(Color.White, Offset(x, hy), Offset(x, ty - dir * 6.dp.toPx()), 1.2.dp.toPx())
            drawLine(Color.White, Offset(x, ty), Offset(x - 5.dp.toPx(), ty - dir * 7.dp.toPx()), 1.2.dp.toPx())
            drawLine(Color.White, Offset(x, ty), Offset(x + 5.dp.toPx(), ty - dir * 7.dp.toPx()), 1.2.dp.toPx())
        }
    }
}

/** Food and product: corner brackets on the object and a dot where it should sit. */
@Composable
fun ObjectTargetOverlay(mode: ShotMode, box: android.graphics.RectF?, modifier: Modifier = Modifier) {
    if (box == null) return
    Canvas(modifier.fillMaxSize()) {
        val on = CompositionCoach.objectOnSpot(mode, box)
        val color = if (on) Gold else Color.White
        val l = box.left * size.width
        val tp = box.top * size.height
        val r = box.right * size.width
        val b = box.bottom * size.height
        val len = minOf(r - l, b - tp) * 0.18f
        val sw = 1.5.dp.toPx()
        listOf(
            Triple(Offset(l, tp), 1f, 1f), Triple(Offset(r, tp), -1f, 1f),
            Triple(Offset(l, b), 1f, -1f), Triple(Offset(r, b), -1f, -1f),
        ).forEach { (c, sx, sy) ->
            drawLine(color, c, c + Offset(len * sx, 0f), sw, StrokeCap.Round)
            drawLine(color, c, c + Offset(0f, len * sy), sw, StrokeCap.Round)
        }
        val target = CompositionCoach.objectTarget(mode, box)
        val tc = Offset(target.x * size.width, target.y * size.height)
        val oc = Offset(box.centerX() * size.width, box.centerY() * size.height)
        if (!on) {
            drawLine(
                Color.White.copy(alpha = 0.8f), oc, tc, 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
            )
            drawCircle(Color.White, 3.dp.toPx(), oc)
        }
        drawCircle(color, 9.dp.toPx(), tc, style = Stroke(sw))
        drawCircle(color, 3.dp.toPx(), tc)
    }
}

/** Selfie: a dashed oval showing where your face should go. */
@Composable
fun SelfieOvalOverlay(faceInside: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxSize()) {
        val o = CompositionCoach.selfieOval
        drawOval(
            if (faceInside) Gold else Color.White.copy(alpha = 0.85f),
            topLeft = Offset(o.left * size.width, o.top * size.height),
            size = Size(o.width() * size.width, o.height() * size.height),
            style = Stroke(
                if (faceInside) 2.dp.toPx() else 1.3.dp.toPx(),
                pathEffect = if (faceInside) null else PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx())),
            ),
        )
    }
}
