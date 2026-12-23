package com.photoguide.app

import android.graphics.PointF
import com.google.mlkit.vision.pose.PoseLandmark
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Body joints named by the side of the SCREEN they appear on (SL = screen left, SR = screen right),
 * so outlines and hints match what you see in the preview.
 */
enum class Joint { NOSE, SL_SHOULDER, SR_SHOULDER, SL_ELBOW, SR_ELBOW, SL_WRIST, SR_WRIST, SL_HIP, SR_HIP, SL_KNEE, SR_KNEE, SL_ANKLE, SR_ANKLE }

private typealias P = Pair<Float, Float>

private fun body(
    nose: P, sl: P, sr: P,
    slEl: P, srEl: P, slWr: P, srWr: P,
    slHip: P, srHip: P,
    slKn: P? = null, srKn: P? = null, slAn: P? = null, srAn: P? = null,
): Map<Joint, PointF> {
    val m = linkedMapOf(
        Joint.NOSE to nose, Joint.SL_SHOULDER to sl, Joint.SR_SHOULDER to sr,
        Joint.SL_ELBOW to slEl, Joint.SR_ELBOW to srEl, Joint.SL_WRIST to slWr, Joint.SR_WRIST to srWr,
        Joint.SL_HIP to slHip, Joint.SR_HIP to srHip,
    )
    slKn?.let { m[Joint.SL_KNEE] = it }
    srKn?.let { m[Joint.SR_KNEE] = it }
    slAn?.let { m[Joint.SL_ANKLE] = it }
    srAn?.let { m[Joint.SR_ANKLE] = it }
    return m.mapValues { PointF(it.value.first, it.value.second) }
}

/** Pose outlines, drawn in the 3:4 preview box (0..1). Points outside 0..1 are off screen on purpose. */
enum class PoseTemplate(val label: String, val points: Map<Joint, PointF>?) {
    OFF("Off", null),
    AUTO("Auto", null),
    CLOSE_UP(
        "Close-up",
        body(
            nose = 0.5f to 0.40f, sl = 0.22f to 0.76f, sr = 0.78f to 0.76f,
            slEl = 0.12f to 1.15f, srEl = 0.88f to 1.15f, slWr = 0.14f to 1.45f, srWr = 0.86f to 1.45f,
            slHip = 0.3f to 1.5f, srHip = 0.7f to 1.5f,
        ),
    ),
    HALF_BODY(
        "Half body",
        body(
            nose = 0.5f to 0.25f, sl = 0.34f to 0.42f, sr = 0.66f to 0.42f,
            slEl = 0.28f to 0.63f, srEl = 0.72f to 0.63f, slWr = 0.31f to 0.83f, srWr = 0.69f to 0.83f,
            slHip = 0.4f to 0.86f, srHip = 0.6f to 0.86f,
        ),
    ),
    FULL_BODY(
        "Full body",
        body(
            nose = 0.5f to 0.13f, sl = 0.42f to 0.23f, sr = 0.58f to 0.23f,
            slEl = 0.38f to 0.37f, srEl = 0.62f to 0.37f, slWr = 0.385f to 0.5f, srWr = 0.615f to 0.5f,
            slHip = 0.445f to 0.52f, srHip = 0.555f to 0.52f,
            slKn = 0.445f to 0.71f, srKn = 0.555f to 0.71f, slAn = 0.445f to 0.9f, srAn = 0.555f to 0.9f,
        ),
    ),
    HAND_ON_HIP(
        "Hand on hip",
        body(
            nose = 0.5f to 0.13f, sl = 0.42f to 0.23f, sr = 0.58f to 0.23f,
            slEl = 0.38f to 0.37f, srEl = 0.68f to 0.37f, slWr = 0.385f to 0.5f, srWr = 0.57f to 0.5f,
            slHip = 0.445f to 0.52f, srHip = 0.555f to 0.52f,
            slKn = 0.445f to 0.71f, srKn = 0.555f to 0.71f, slAn = 0.43f to 0.9f, srAn = 0.57f to 0.9f,
        ),
    ),
    WAVE(
        "Wave",
        body(
            nose = 0.5f to 0.15f, sl = 0.42f to 0.25f, sr = 0.58f to 0.25f,
            slEl = 0.33f to 0.16f, srEl = 0.62f to 0.39f, slWr = 0.32f to 0.04f, srWr = 0.615f to 0.52f,
            slHip = 0.445f to 0.53f, srHip = 0.555f to 0.53f,
            slKn = 0.445f to 0.72f, srKn = 0.555f to 0.72f, slAn = 0.445f to 0.91f, srAn = 0.555f to 0.91f,
        ),
    ),
    WALKING(
        "Walking",
        body(
            nose = 0.5f to 0.13f, sl = 0.42f to 0.23f, sr = 0.58f to 0.23f,
            slEl = 0.39f to 0.37f, srEl = 0.62f to 0.35f, slWr = 0.37f to 0.5f, srWr = 0.6f to 0.46f,
            slHip = 0.445f to 0.52f, srHip = 0.555f to 0.52f,
            slKn = 0.42f to 0.71f, srKn = 0.575f to 0.7f, slAn = 0.38f to 0.9f, srAn = 0.62f to 0.88f,
        ),
    ),
    SITTING(
        "Sitting",
        body(
            nose = 0.5f to 0.2f, sl = 0.39f to 0.32f, sr = 0.61f to 0.32f,
            slEl = 0.36f to 0.48f, srEl = 0.64f to 0.48f, slWr = 0.42f to 0.61f, srWr = 0.58f to 0.61f,
            slHip = 0.42f to 0.62f, srHip = 0.58f to 0.62f,
            slKn = 0.39f to 0.71f, srKn = 0.61f to 0.71f, slAn = 0.41f to 0.9f, srAn = 0.59f to 0.9f,
        ),
    ),
    ARMS_CROSSED(
        "Arms crossed",
        body(
            nose = 0.5f to 0.25f, sl = 0.34f to 0.42f, sr = 0.66f to 0.42f,
            slEl = 0.3f to 0.62f, srEl = 0.7f to 0.62f, slWr = 0.6f to 0.6f, srWr = 0.4f to 0.6f,
            slHip = 0.4f to 0.88f, srHip = 0.6f to 0.88f,
        ),
    ),
}

data class PoseResult(val hint: Hint, val score: Float, val matched: Boolean)

object PoseCoach {

    /** Converts ML Kit landmarks (frame space) into screen-side joints in the preview box. */
    fun toJoints(info: FrameInfo, boxAspect: Float): Map<Joint, PointF> {
        if (info.pose.isEmpty()) return emptyMap()
        // Back camera: the person's left shows on the screen's right. Front (mirrored): on the left.
        fun pick(personLeft: Int, personRight: Int, screenLeft: Boolean): Int =
            if (info.mirrored == screenLeft) personLeft else personRight

        val ids = mapOf(
            Joint.NOSE to PoseLandmark.NOSE,
            Joint.SL_SHOULDER to pick(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER, true),
            Joint.SR_SHOULDER to pick(PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER, false),
            Joint.SL_ELBOW to pick(PoseLandmark.LEFT_ELBOW, PoseLandmark.RIGHT_ELBOW, true),
            Joint.SR_ELBOW to pick(PoseLandmark.LEFT_ELBOW, PoseLandmark.RIGHT_ELBOW, false),
            Joint.SL_WRIST to pick(PoseLandmark.LEFT_WRIST, PoseLandmark.RIGHT_WRIST, true),
            Joint.SR_WRIST to pick(PoseLandmark.LEFT_WRIST, PoseLandmark.RIGHT_WRIST, false),
            Joint.SL_HIP to pick(PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP, true),
            Joint.SR_HIP to pick(PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP, false),
            Joint.SL_KNEE to pick(PoseLandmark.LEFT_KNEE, PoseLandmark.RIGHT_KNEE, true),
            Joint.SR_KNEE to pick(PoseLandmark.LEFT_KNEE, PoseLandmark.RIGHT_KNEE, false),
            Joint.SL_ANKLE to pick(PoseLandmark.LEFT_ANKLE, PoseLandmark.RIGHT_ANKLE, true),
            Joint.SR_ANKLE to pick(PoseLandmark.LEFT_ANKLE, PoseLandmark.RIGHT_ANKLE, false),
        )
        val out = LinkedHashMap<Joint, PointF>()
        for ((joint, id) in ids) {
            val p = info.pose[id] ?: continue
            out[joint] = PointF(FrameMapper.mapX(p.x, info, boxAspect), FrameMapper.mapY(p.y, info, boxAspect))
        }
        return out
    }

    private fun visible(p: PointF?) = p != null && p.x in -0.02f..1.02f && p.y in -0.02f..1.02f

    /** Picks the outline that fits what the camera sees. */
    fun autoTemplate(joints: Map<Joint, PointF>): PoseTemplate? = when {
        visible(joints[Joint.SL_ANKLE]) || visible(joints[Joint.SR_ANKLE]) -> PoseTemplate.FULL_BODY
        visible(joints[Joint.SL_HIP]) || visible(joints[Joint.SR_HIP]) -> PoseTemplate.HALF_BODY
        visible(joints[Joint.SL_SHOULDER]) || visible(joints[Joint.SR_SHOULDER]) -> PoseTemplate.CLOSE_UP
        else -> null
    }

    private fun mid(a: PointF?, b: PointF?): PointF? =
        if (a == null || b == null) null else PointF((a.x + b.x) / 2f, (a.y + b.y) / 2f)

    private fun dist(a: PointF, b: PointF) = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()

    fun evaluate(template: Map<Joint, PointF>, joints: Map<Joint, PointF>, poseName: String): PoseResult {
        if (joints.isEmpty()) return PoseResult(Hint("Point the camera at the person"), 0f, false)

        val tSl = template[Joint.SL_SHOULDER]!!
        val tSr = template[Joint.SR_SHOULDER]!!
        val dSl = joints[Joint.SL_SHOULDER]
        val dSr = joints[Joint.SR_SHOULDER]
        val tShoulderW = dist(tSl, tSr)

        // Joints that the outline shows inside the frame.
        val shown = template.filterValues { visible(it) }
        val common = shown.keys.filter { joints.containsKey(it) }
        if (common.size < 2 || dSl == null || dSr == null) {
            return PoseResult(Hint("Show the whole $poseName in the frame"), 0f, false)
        }

        val meanErr = common.map { dist(template[it]!!, joints[it]!!) }.average().toFloat()
        val score = (1f - meanErr / (tShoulderW * 1.6f)).coerceIn(0f, 1f)

        // 1. Size: how far the person is.
        val ratio = dist(dSl, dSr) / tShoulderW
        val needsFeet = shown.containsKey(Joint.SL_ANKLE)
        val feetMissing = needsFeet && !visible(joints[Joint.SL_ANKLE]) && !visible(joints[Joint.SR_ANKLE])
        when {
            feetMissing && ratio > 0.9f -> return PoseResult(Hint("Step back so the feet fit in the frame"), score, false)
            ratio > 1.22f -> return PoseResult(Hint("Step back a little to fit the outline"), score, false)
            ratio < 0.8f -> return PoseResult(Hint("Step closer to fill the outline"), score, false)
        }

        // 2. Position: where the shoulders sit compared to the outline.
        val tMid = mid(tSl, tSr)!!
        val dMid = mid(dSl, dSr)!!
        val dx = dMid.x - tMid.x
        val dy = dMid.y - tMid.y
        if (abs(dx) > 0.07f) {
            return PoseResult(Hint(if (dx > 0) "Turn the camera a little right" else "Turn the camera a little left"), score, false)
        }
        if (abs(dy) > 0.07f) {
            return PoseResult(Hint(if (dy > 0) "Tilt the camera a little down" else "Tilt the camera a little up"), score, false)
        }

        // 3. Arms and legs: find the joint furthest from the outline.
        val limbs = listOf(
            Joint.SL_WRIST, Joint.SR_WRIST, Joint.SL_ELBOW, Joint.SR_ELBOW,
            Joint.SL_ANKLE, Joint.SR_ANKLE, Joint.SL_KNEE, Joint.SR_KNEE,
        ).filter { it in common }
        val worst = limbs.maxByOrNull { dist(template[it]!!, joints[it]!!) }
        if (worst != null) {
            val t = template[worst]!!
            val d = joints[worst]!!
            if (dist(t, d) > tShoulderW * 0.6f) {
                val side = if (worst.name.startsWith("SL")) "left" else "right"
                val part = when {
                    worst.name.endsWith("WRIST") || worst.name.endsWith("ELBOW") -> "arm"
                    else -> "leg"
                }
                val move = if (abs(t.y - d.y) >= abs(t.x - d.x)) {
                    if (t.y < d.y) "raise" else "lower"
                } else {
                    val outward = (side == "left" && t.x < d.x) || (side == "right" && t.x > d.x)
                    if (outward) "move out" else "move in"
                }
                return PoseResult(Hint("Ask them to $move the $part on the $side of the screen"), score, false)
            }
        }

        val matched = score >= 0.72f
        return if (matched) PoseResult(Hint("Pose matched. Shoot now", good = true), score, true)
        else PoseResult(Hint("Almost there. Match the outline", good = true), score, false)
    }
}
