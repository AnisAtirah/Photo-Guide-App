package com.photoguide.app

import android.graphics.PointF
import android.graphics.RectF
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.google.android.gms.tasks.Task

/** One face, with positions from 0 to 1 inside the camera frame (already rotated upright). */
data class FaceInfo(
    val box: RectF,
    val leftEye: PointF?,
    val rightEye: PointF?,
    val eyesOpen: Boolean?,
)

data class FrameInfo(
    val faces: List<FaceInfo> = emptyList(),
    val brightness: Float = 128f,
    /** width / height of the upright frame */
    val frameAspect: Float = 0.75f,
    val mirrored: Boolean = false,
    val facesChecked: Boolean = false,
    /** ML Kit pose landmark type -> point in frame space (0..1), only confident ones */
    val pose: Map<Int, PointF> = emptyMap(),
    /** Main object found by object detection, in frame space (0..1) */
    val objectBox: RectF? = null,
    val objectLabel: String? = null,
    /** Height of the horizon in frame space (0 = top, 1 = bottom), if one was found */
    val horizon: Float? = null,
)

class FrameAnalyzer(private val onResult: (FrameInfo) -> Unit) : ImageAnalysis.Analyzer {

    @Volatile var detectFaces: Boolean = true
    @Volatile var detectPose: Boolean = false
    @Volatile var detectObjects: Boolean = false
    @Volatile var detectHorizon: Boolean = false
    @Volatile var mirrored: Boolean = false

    private val faceDetector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build()
    )

    private val poseDetector = PoseDetection.getClient(
        PoseDetectorOptions.Builder()
            .setDetectorMode(PoseDetectorOptions.STREAM_MODE)
            .build()
    )

    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableClassification()
            .build()
    )

    private fun <T> step(task: Task<T>?, next: (T?) -> Unit) {
        if (task == null) next(null)
        else task.addOnCompleteListener { next(if (it.isSuccessful) it.result else null) }
    }

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val rotation = image.imageInfo.rotationDegrees
        val w = if (rotation % 180 == 0) image.width else image.height
        val h = if (rotation % 180 == 0) image.height else image.width
        val brightness = lumaMean(image)
        val horizon = if (detectHorizon) findHorizon(image, rotation) else null
        val aspect = w.toFloat() / h.toFloat()
        val mirror = mirrored
        val media = image.image
        val wantFaces = detectFaces
        val wantPose = detectPose
        val wantObjects = detectObjects

        fun basic() = FrameInfo(brightness = brightness, frameAspect = aspect, mirrored = mirror, horizon = horizon)

        if (media == null || (!wantFaces && !wantPose && !wantObjects)) {
            onResult(basic())
            image.close()
            return
        }
        try {
            val input = InputImage.fromMediaImage(media, rotation)
            step(if (wantFaces) faceDetector.process(input) else null) { faces ->
                step(if (wantPose) poseDetector.process(input) else null) { pose ->
                    step(if (wantObjects) objectDetector.process(input) else null) { objects ->
                        try {
                            val faceList = faces.orEmpty().map { f ->
                                val b = f.boundingBox
                                FaceInfo(
                                    box = RectF(b.left / w.toFloat(), b.top / h.toFloat(), b.right / w.toFloat(), b.bottom / h.toFloat()),
                                    leftEye = f.getLandmark(FaceLandmark.LEFT_EYE)?.position?.let { PointF(it.x / w, it.y / h) },
                                    rightEye = f.getLandmark(FaceLandmark.RIGHT_EYE)?.position?.let { PointF(it.x / w, it.y / h) },
                                    eyesOpen = run {
                                        val l = f.leftEyeOpenProbability
                                        val r = f.rightEyeOpenProbability
                                        if (l == null || r == null) null else (l > 0.3f || r > 0.3f)
                                    },
                                )
                            }
                            val poseMap = HashMap<Int, PointF>()
                            pose?.allPoseLandmarks?.forEach { lm ->
                                if (lm.inFrameLikelihood > 0.5f) {
                                    poseMap[lm.landmarkType] = PointF(lm.position.x / w, lm.position.y / h)
                                }
                            }
                            val obj = objects?.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                            onResult(
                                FrameInfo(
                                    faces = faceList,
                                    brightness = brightness,
                                    frameAspect = aspect,
                                    mirrored = mirror,
                                    facesChecked = wantFaces,
                                    pose = poseMap,
                                    objectBox = obj?.boundingBox?.let {
                                        RectF(it.left / w.toFloat(), it.top / h.toFloat(), it.right / w.toFloat(), it.bottom / h.toFloat())
                                    },
                                    objectLabel = obj?.labels?.maxByOrNull { it.confidence }?.text,
                                    horizon = horizon,
                                )
                            )
                        } finally {
                            image.close()
                        }
                    }
                }
            }
        } catch (e: Exception) {
            onResult(basic())
            image.close()
        }
    }

    private fun lumaMean(image: ImageProxy): Float {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        var sum = 0L
        var count = 0
        var y = 0
        while (y < image.height) {
            var x = 0
            while (x < image.width) {
                val index = y * rowStride + x * pixelStride
                if (index < buffer.limit()) {
                    sum += (buffer.get(index).toInt() and 0xFF)
                    count++
                }
                x += 16
            }
            y += 16
        }
        return if (count == 0) 128f else sum.toFloat() / count
    }

    /**
     * Looks for the strongest change in brightness from top to bottom (sky to ground)
     * in the upright picture, and returns its height (0..1), or null if there is no clear one.
     */
    private fun findHorizon(image: ImageProxy, rotation: Int): Float? {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride
        val iw = image.width
        val ih = image.height
        val rows = 48
        val cols = 24
        val rowMean = FloatArray(rows)
        for (r in 0 until rows) {
            val v = (r + 0.5f) / rows
            var sum = 0
            for (c in 0 until cols) {
                val u = (c + 0.5f) / cols
                // Upright (u, v) -> raw buffer (x, y)
                val (fx, fy) = when (rotation) {
                    90 -> v to (1f - u)
                    180 -> (1f - u) to (1f - v)
                    270 -> (1f - v) to u
                    else -> u to v
                }
                val x = (fx * (iw - 1)).toInt()
                val y = (fy * (ih - 1)).toInt()
                val index = y * rowStride + x * pixelStride
                if (index < buffer.limit()) sum += buffer.get(index).toInt() and 0xFF
            }
            rowMean[r] = sum.toFloat() / cols
        }
        var best = -1
        var bestContrast = 0f
        for (k in 4 until rows - 4) {
            var above = 0f
            var below = 0f
            for (i in 1..3) {
                above += rowMean[k - i]
                below += rowMean[k + i - 1]
            }
            val contrast = kotlin.math.abs(above - below) / 3f
            if (contrast > bestContrast) {
                bestContrast = contrast
                best = k
            }
        }
        return if (best >= 0 && bestContrast > 18f) best.toFloat() / rows else null
    }

    fun close() {
        faceDetector.close()
        poseDetector.close()
        objectDetector.close()
    }
}

/**
 * Maps a point from camera-frame space (0..1) to the preview box (0..1),
 * the way PreviewView's FILL_CENTER crops the frame.
 */
object FrameMapper {
    fun mapX(x: Float, info: FrameInfo, boxAspect: Float): Float {
        val mx = if (info.mirrored) 1f - x else x
        val fa = info.frameAspect
        return if (boxAspect > fa) mx else {
            val vw = boxAspect / fa
            (mx - (1f - vw) / 2f) / vw
        }
    }

    fun mapY(y: Float, info: FrameInfo, boxAspect: Float): Float {
        val fa = info.frameAspect
        return if (boxAspect > fa) {
            val vh = fa / boxAspect
            (y - (1f - vh) / 2f) / vh
        } else y
    }

    fun mapBox(r: RectF, info: FrameInfo, boxAspect: Float): RectF {
        val x1 = mapX(r.left, info, boxAspect)
        val x2 = mapX(r.right, info, boxAspect)
        return RectF(
            minOf(x1, x2),
            mapY(r.top, info, boxAspect),
            maxOf(x1, x2),
            mapY(r.bottom, info, boxAspect),
        )
    }
}
