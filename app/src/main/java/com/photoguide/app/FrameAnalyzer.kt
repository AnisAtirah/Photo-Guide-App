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
)

class FrameAnalyzer(private val onResult: (FrameInfo) -> Unit) : ImageAnalysis.Analyzer {

    @Volatile var detectFaces: Boolean = true
    @Volatile var mirrored: Boolean = false

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setMinFaceSize(0.08f)
            .build()
    )

    @OptIn(ExperimentalGetImage::class)
    override fun analyze(image: ImageProxy) {
        val rotation = image.imageInfo.rotationDegrees
        val w = if (rotation % 180 == 0) image.width else image.height
        val h = if (rotation % 180 == 0) image.height else image.width
        val brightness = lumaMean(image)
        val aspect = w.toFloat() / h.toFloat()
        val mirror = mirrored
        val media = image.image
        if (!detectFaces || media == null) {
            onResult(FrameInfo(brightness = brightness, frameAspect = aspect, mirrored = mirror))
            image.close()
            return
        }
        val input = InputImage.fromMediaImage(media, rotation)
        detector.process(input)
            .addOnSuccessListener { faces ->
                val list = faces.map { f ->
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
                onResult(FrameInfo(list, brightness, aspect, mirror, facesChecked = true))
            }
            .addOnFailureListener {
                onResult(FrameInfo(brightness = brightness, frameAspect = aspect, mirrored = mirror))
            }
            .addOnCompleteListener { image.close() }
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

    fun close() = detector.close()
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
