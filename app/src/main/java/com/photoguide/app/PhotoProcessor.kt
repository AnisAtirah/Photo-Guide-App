package com.photoguide.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

data class SaveResult(val shown: Uri, val original: Uri?, val styled: Uri?)

/** Saves the original photo, and a styled copy with looks and touch-ups when any are on. */
object PhotoProcessor {

    private const val TAG = "PhotoProcessor"
    private const val MAX_PIXELS = 16_000_000

    private data class PhotoFace(
        val box: RectF,
        val leftEye: PointF?,
        val rightEye: PointF?,
        val mouth: PointF?,
    )

    suspend fun process(context: Context, file: File, edits: EditSettings, saveOriginal: Boolean): SaveResult =
        withContext(Dispatchers.Default) {
            val name = MediaSaver.baseName()
            val needsStyled = edits.needsStyled
            var original: Uri? = if (saveOriginal || !needsStyled) MediaSaver.saveFile(context, file, name) else null
            var styled: Uri? = null
            if (needsStyled) {
                try {
                    styled = renderStyled(context, file, edits, name)
                } catch (t: Throwable) {
                    Log.e(TAG, "Styled copy failed", t)
                    if (original == null) original = MediaSaver.saveFile(context, file, name)
                }
            }
            SaveResult(shown = styled ?: original!!, original = original, styled = styled)
        }

    private suspend fun renderStyled(context: Context, file: File, edits: EditSettings, name: String): Uri {
        var bmp = decodeUpright(file, MAX_PIXELS)
        val t = edits.touchUps
        fun amount(k: TouchUp) = t[k] ?: 0f

        if (amount(TouchUp.BACKGROUND) > 0.01f) {
            bmp = softBackground(bmp, amount(TouchUp.BACKGROUND))
        }

        val anyFace = TouchUp.entries.any { it.needsFace && amount(it) > 0.01f }
        if (anyFace) {
            val faces = detectFaces(bmp)
            for (face in faces) {
                if (amount(TouchUp.SMOOTH) > 0.01f) {
                    applyMasked(bmp, face, amount(TouchUp.SMOOTH) * 0.8f) { part ->
                        blur(part, max(4, (face.box.width() / 60f).toInt()))
                    }
                }
                if (amount(TouchUp.BRIGHTEN) > 0.01f) {
                    applyMasked(bmp, face, amount(TouchUp.BRIGHTEN)) { part -> brighten(part) }
                }
                if (amount(TouchUp.SLIM) > 0.01f || amount(TouchUp.EYES) > 0.01f) {
                    warpFace(bmp, face, amount(TouchUp.SLIM), amount(TouchUp.EYES))
                }
            }
        }

        if (edits.look != Look.NATURAL && edits.lookStrength > 0.01f) {
            val out = Looks.apply(bmp, edits.look, edits.lookStrength)
            bmp.recycle()
            bmp = out
        }

        val uri = MediaSaver.saveBitmap(context, bmp, name + "_look")
        bmp.recycle()
        return uri
    }

    /** Decodes the JPEG, turned the right way up, and small enough to edit safely. */
    fun decodeUpright(file: File, maxPixels: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        var sample = 1
        while ((bounds.outWidth / sample).toLong() * (bounds.outHeight / sample) > maxPixels) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inMutable = true
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val raw = BitmapFactory.decodeFile(file.path, opts) ?: throw IOException("Could not read photo")
        val orientation = ExifInterface(file.path)
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> { m.setRotate(180f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
            else -> return raw
        }
        val turned = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true)
        if (turned !== raw) raw.recycle()
        if (turned.isMutable) return turned
        val copy = turned.copy(Bitmap.Config.ARGB_8888, true)
        turned.recycle()
        return copy
    }

    private suspend fun detectFaces(bmp: Bitmap): List<PhotoFace> {
        val scale = min(1f, 1600f / max(bmp.width, bmp.height))
        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
        } else bmp
        val detector = FaceDetection.getClient(
            FaceDetectorOptions.Builder()
                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                .setMinFaceSize(0.08f)
                .build()
        )
        try {
            val faces = detector.process(InputImage.fromBitmap(small, 0)).await()
            return faces.map { f ->
                val b = f.boundingBox
                fun p(type: Int) = f.getLandmark(type)?.position?.let { PointF(it.x / scale, it.y / scale) }
                PhotoFace(
                    box = RectF(b.left / scale, b.top / scale, b.right / scale, b.bottom / scale),
                    leftEye = p(FaceLandmark.LEFT_EYE),
                    rightEye = p(FaceLandmark.RIGHT_EYE),
                    mouth = p(FaceLandmark.MOUTH_BOTTOM),
                )
            }
        } finally {
            detector.close()
            if (small !== bmp) small.recycle()
        }
    }

    private fun regionFor(bmp: Bitmap, box: RectF, grow: Float): Rect? {
        val gx = box.width() * grow
        val gy = box.height() * grow
        val r = Rect(
            max(0, (box.left - gx).toInt()),
            max(0, (box.top - gy).toInt()),
            min(bmp.width, (box.right + gx).toInt()),
            min(bmp.height, (box.bottom + gy).toInt()),
        )
        return if (r.width() < 8 || r.height() < 8) null else r
    }

    /** Applies [effect] to the face's skin area only, with soft edges, leaving eyes and mouth sharp. */
    private fun applyMasked(bmp: Bitmap, face: PhotoFace, strength: Float, effect: (Bitmap) -> Bitmap) {
        val region = regionFor(bmp, face.box, 0.15f) ?: return
        val part = Bitmap.createBitmap(bmp, region.left, region.top, region.width(), region.height())
        val effected = effect(part)
        part.recycle()
        effected.setHasAlpha(true)

        val ox = region.left.toFloat()
        val oy = region.top.toFloat()
        val fw = face.box.width()
        val fh = face.box.height()
        val feather = max(4f, fw * 0.08f)

        val mask = Bitmap.createBitmap(region.width(), region.height(), Bitmap.Config.ARGB_8888)
        val mc = Canvas(mask)
        val oval = RectF(face.box).apply {
            offset(-ox, -oy)
            inset(fw * 0.06f, fh * 0.02f)
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = (255 * strength.coerceIn(0f, 1f)).toInt()
            maskFilter = BlurMaskFilter(feather, BlurMaskFilter.Blur.NORMAL)
        }
        mc.drawOval(oval, fill)
        val cut = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            maskFilter = BlurMaskFilter(feather * 0.6f, BlurMaskFilter.Blur.NORMAL)
        }
        val eyeR = fw * 0.11f
        face.leftEye?.let { mc.drawCircle(it.x - ox, it.y - oy, eyeR, cut) }
        face.rightEye?.let { mc.drawCircle(it.x - ox, it.y - oy, eyeR, cut) }
        face.mouth?.let {
            mc.drawOval(RectF(it.x - ox - fw * 0.18f, it.y - oy - fh * 0.1f, it.x - ox + fw * 0.18f, it.y - oy + fh * 0.03f), cut)
        }

        Canvas(effected).drawBitmap(mask, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) })
        Canvas(bmp).drawBitmap(effected, ox, oy, null)
        mask.recycle()
        effected.recycle()
    }

    private fun brighten(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val s = 1.18f
        val m = ColorMatrix(
            floatArrayOf(
                s, 0f, 0f, 0f, 10f,
                0f, s, 0f, 0f, 10f,
                0f, 0f, s, 0f, 10f,
                0f, 0f, 0f, 1f, 0f,
            )
        )
        Canvas(out).drawBitmap(src, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(m) })
        return out
    }

    /** A soft blur made by shrinking the image step by step, then growing it back. */
    fun blur(src: Bitmap, factor: Int): Bitmap {
        val w = src.width
        val h = src.height
        val tw = max(1, w / factor)
        val th = max(1, h / factor)
        var cur = src
        while (cur.width / 2 >= tw && cur.height / 2 >= th) {
            val next = Bitmap.createScaledBitmap(cur, max(1, cur.width / 2), max(1, cur.height / 2), true)
            if (cur !== src) cur.recycle()
            cur = next
        }
        val mid = Bitmap.createScaledBitmap(cur, max(1, cur.width * 2), max(1, cur.height * 2), true)
        if (cur !== src) cur.recycle()
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(mid, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        mid.recycle()
        return out
    }

    /** Slim face and big eyes, by gently moving a grid over the face. */
    private fun warpFace(bmp: Bitmap, face: PhotoFace, slim: Float, eyes: Float) {
        val region = regionFor(bmp, face.box, 0.45f) ?: return
        val part = Bitmap.createBitmap(bmp, region.left, region.top, region.width(), region.height())
        val rw = region.width().toFloat()
        val rh = region.height().toFloat()
        val ox = region.left.toFloat()
        val oy = region.top.toFloat()

        val fb = RectF(face.box).apply { offset(-ox, -oy) }
        val cx = fb.centerX()
        val fw = fb.width()
        val fh = fb.height()
        val eyePts = listOfNotNull(face.leftEye, face.rightEye).map { PointF(it.x - ox, it.y - oy) }
        val eyeY = if (eyePts.isNotEmpty()) eyePts.map { it.y }.average().toFloat() else fb.top + fh * 0.4f
        val slimEnd = fb.bottom + fh * 0.12f
        val eyeR = fw * 0.18f

        val cols = 40
        val rows = 40
        val verts = FloatArray((cols + 1) * (rows + 1) * 2)
        var i = 0
        for (r in 0..rows) {
            for (c in 0..cols) {
                val ox0 = c * rw / cols
                val oy0 = r * rh / rows
                var x = ox0
                var y = oy0
                val edge = r == 0 || c == 0 || r == rows || c == cols
                if (!edge) {
                    if (eyes > 0.01f) {
                        for (e in eyePts) {
                            val dx = ox0 - e.x
                            val dy = oy0 - e.y
                            val d = sqrt(dx * dx + dy * dy)
                            if (d < eyeR) {
                                val f = 1f - d / eyeR
                                val k = 0.22f * eyes * f * f
                                x += dx * k
                                y += dy * k
                            }
                        }
                    }
                    if (slim > 0.01f && slimEnd > eyeY) {
                        val ty = (oy0 - eyeY) / (slimEnd - eyeY)
                        if (ty in 0f..1f) {
                            val fy = sin(PI * ty).toFloat()
                            val ax = abs(ox0 - cx) / fw
                            val fx = if (ax < 0.15f || ax > 0.75f) 0f else sin(PI * (ax - 0.15f) / 0.6f).toFloat()
                            x += sign(cx - ox0) * slim * 0.045f * fw * fy * fx
                        }
                    }
                }
                verts[i++] = x
                verts[i++] = y
            }
        }
        val out = Bitmap.createBitmap(part.width, part.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmapMesh(part, cols, rows, verts, 0, null, 0, Paint(Paint.FILTER_BITMAP_FLAG))
        Canvas(bmp).drawBitmap(out, ox, oy, null)
        part.recycle()
        out.recycle()
    }

    /** Blurs everything except the person, using on-phone person detection. */
    private suspend fun softBackground(bmp: Bitmap, strength: Float): Bitmap {
        val scale = min(1f, 768f / max(bmp.width, bmp.height))
        val small = Bitmap.createScaledBitmap(
            bmp, max(1, (bmp.width * scale).toInt()), max(1, (bmp.height * scale).toInt()), true
        )
        val segmenter = Segmentation.getClient(
            SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .build()
        )
        val mask = try {
            segmenter.process(InputImage.fromBitmap(small, 0)).await()
        } finally {
            segmenter.close()
            small.recycle()
        }
        val mw = mask.width
        val mh = mask.height
        val buffer = mask.buffer
        buffer.rewind()
        val colors = IntArray(mw * mh)
        var personPixels = 0
        for (i in colors.indices) {
            val c = buffer.float.coerceIn(0f, 1f)
            if (c > 0.5f) personPixels++
            val a = (c * 255).toInt()
            colors[i] = (a shl 24) or 0x00FFFFFF
        }
        // No person found: leave the photo as it is instead of blurring everything.
        if (personPixels < colors.size * 0.02f) return bmp

        val maskBmp = Bitmap.createBitmap(colors, mw, mh, Bitmap.Config.ARGB_8888)
        val blurred = blur(bmp, (10 + 22 * strength).toInt())
        bmp.setHasAlpha(true)
        Canvas(bmp).drawBitmap(
            maskBmp, null, Rect(0, 0, bmp.width, bmp.height),
            Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        )
        Canvas(blurred).drawBitmap(bmp, 0f, 0f, null)
        maskBmp.recycle()
        bmp.recycle()
        return blurred
    }
}
