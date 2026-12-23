package com.photoguide.app

import android.graphics.PointF
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.hypot

/** Live rule-of-thirds guidance for modes other than Portrait poses. */
object CompositionCoach {

    const val THIRD = 1f / 3f
    const val TWO_THIRDS = 2f / 3f

    /** Where the selfie face should sit in the preview box. */
    val selfieOval = RectF(0.29f, 0.19f, 0.71f, 0.53f)

    fun horizonInBox(info: FrameInfo, boxAspect: Float): Float? =
        info.horizon?.let { FrameMapper.mapY(it, info, boxAspect) }?.takeIf { it in 0.05f..0.95f }

    /** The thirds line the horizon should go to: whichever is closer. */
    fun horizonTarget(hy: Float): Float = if (abs(hy - THIRD) <= abs(hy - TWO_THIRDS)) THIRD else TWO_THIRDS

    fun horizonOnLine(hy: Float) = abs(hy - horizonTarget(hy)) < 0.05f

    fun landscapeHint(hy: Float?): Hint {
        if (hy == null) return Hint("Put the horizon on the top or bottom line")
        return when {
            abs(hy - THIRD) < 0.05f -> Hint("Horizon on the top line. Nice, lots of ground", good = true)
            abs(hy - TWO_THIRDS) < 0.05f -> Hint("Horizon on the bottom line. Nice, big sky", good = true)
            hy in 0.42f..0.58f -> Hint("Horizon is in the middle. Tilt up for more sky, or down for more ground")
            hy < THIRD -> Hint("Tilt the camera a little up to bring the horizon to the top line")
            hy < 0.42f -> Hint("Tilt a little down to put the horizon on the top line")
            hy < TWO_THIRDS -> Hint("Tilt a little up to put the horizon on the bottom line")
            else -> Hint("Tilt the camera a little down to bring the horizon to the bottom line")
        }
    }

    fun objectInBox(info: FrameInfo, boxAspect: Float): RectF? =
        info.objectBox?.let { FrameMapper.mapBox(it, info, boxAspect) }

    /** Food goes in the centre. Products go on the closest thirds point (or the centre). */
    fun objectTarget(mode: ShotMode, box: RectF): PointF {
        if (mode == ShotMode.FOOD) return PointF(0.5f, 0.5f)
        val c = PointF(box.centerX(), box.centerY())
        val options = listOf(
            PointF(0.5f, 0.5f),
            PointF(THIRD, THIRD), PointF(TWO_THIRDS, THIRD),
            PointF(THIRD, TWO_THIRDS), PointF(TWO_THIRDS, TWO_THIRDS),
        )
        return options.minBy { hypot((it.x - c.x).toDouble(), (it.y - c.y).toDouble()) }
    }

    fun objectOnSpot(mode: ShotMode, box: RectF): Boolean {
        val t = objectTarget(mode, box)
        return hypot((box.centerX() - t.x).toDouble(), (box.centerY() - t.y).toDouble()) < 0.07
    }

    /** Hint for food and product shots, or null when no object is found. */
    fun objectHint(mode: ShotMode, info: FrameInfo, boxAspect: Float): Hint? {
        val box = objectInBox(info, boxAspect) ?: return null
        val name = info.objectLabel?.lowercase()?.takeIf { it.isNotBlank() && it != "home good" }
            ?: if (mode == ShotMode.FOOD) "plate" else "object"
        val area = box.width().coerceIn(0f, 1f) * box.height().coerceIn(0f, 1f)
        if (area < 0.1f) return Hint("Get closer so the $name fills more of the frame")
        val t = objectTarget(mode, box)
        val dx = box.centerX() - t.x
        val dy = box.centerY() - t.y
        return when {
            abs(dx) < 0.07f && abs(dy) < 0.07f ->
                if (mode == ShotMode.FOOD) Hint("The $name is centred. Nice", good = true)
                else Hint("The $name is on the thirds point. Nice", good = true)
            abs(dx) >= abs(dy) -> Hint(if (dx > 0) "Turn the camera a little right to move the $name onto the dot" else "Turn the camera a little left to move the $name onto the dot")
            else -> Hint(if (dy > 0) "Tilt the camera a little down to move the $name onto the dot" else "Tilt the camera a little up to move the $name onto the dot")
        }
    }

    fun faceInSelfieOval(face: RectF): Boolean {
        val o = selfieOval
        return abs(face.centerX() - o.centerX()) < 0.07f && abs(face.centerY() - o.centerY()) < 0.07f
    }

    /** Group: the middle of all faces should sit a little above the centre. */
    fun groupHint(faces: List<RectF>): Hint? {
        if (faces.isEmpty()) return null
        val cx = faces.map { it.centerX() }.average().toFloat()
        val cy = faces.map { it.centerY() }.average().toFloat()
        val dx = cx - 0.5f
        val dy = cy - 0.42f
        return when {
            abs(dx) > 0.1f -> Hint(if (dx > 0) "Turn the camera a little right to centre the group" else "Turn the camera a little left to centre the group")
            abs(dy) > 0.12f -> Hint(if (dy > 0) "Tilt the camera a little down so faces sit near the top third" else "Tilt the camera a little up to leave space above heads")
            else -> null
        }
    }
}
