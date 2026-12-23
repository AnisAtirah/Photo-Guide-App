package com.photoguide.app

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Shader
import kotlin.random.Random

object Looks {

    private val IDENTITY = floatArrayOf(
        1f, 0f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f, 0f,
        0f, 0f, 1f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )

    private fun contrast(c: Float, offset: Float = 0f): ColorMatrix {
        val t = (1f - c) * 128f + offset
        return ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, t,
                0f, c, 0f, 0f, t,
                0f, 0f, c, 0f, t,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }

    private fun saturation(s: Float) = ColorMatrix().apply { setSaturation(s) }

    private fun scale(r: Float, g: Float, b: Float) = ColorMatrix().apply { setScale(r, g, b, 1f) }

    /** Lifts the blacks for a faded, film look. */
    private fun lift(amount: Float): ColorMatrix {
        val s = (255f - amount) / 255f
        return ColorMatrix(
            floatArrayOf(
                s, 0f, 0f, 0f, amount,
                0f, s, 0f, 0f, amount,
                0f, 0f, s, 0f, amount,
                0f, 0f, 0f, 1f, 0f,
            )
        )
    }

    private fun chain(vararg steps: ColorMatrix): ColorMatrix {
        val m = ColorMatrix()
        steps.forEach { m.postConcat(it) }
        return m
    }

    private fun full(look: Look): ColorMatrix = when (look) {
        Look.NATURAL -> ColorMatrix()
        Look.VIVID -> chain(saturation(1.35f), contrast(1.12f))
        Look.WARM_FILM -> chain(saturation(0.85f), scale(1.08f, 1.0f, 0.88f), contrast(0.95f), lift(18f))
        Look.SOFT_PASTEL -> chain(saturation(0.75f), scale(1.02f, 1.0f, 1.04f), lift(35f), contrast(1f, 8f))
        Look.COOL_FADE -> chain(saturation(0.8f), scale(0.92f, 1.0f, 1.1f), lift(25f), contrast(0.95f))
        Look.MONO -> chain(saturation(0f), contrast(1.2f))
        Look.GOLDEN -> chain(scale(1.12f, 1.02f, 0.82f), saturation(1.1f), contrast(1f, 6f))
    }

    /** The look's colour matrix, mixed with "no change" by [strength] (0..1). */
    fun matrix(look: Look, strength: Float): ColorMatrix {
        val target = full(look).array
        val s = strength.coerceIn(0f, 1f)
        val out = FloatArray(20) { i -> IDENTITY[i] + (target[i] - IDENTITY[i]) * s }
        return ColorMatrix(out)
    }

    fun hasGrain(look: Look) = look == Look.WARM_FILM

    /** Returns a new bitmap with the look applied. Does not recycle [src]. */
    fun apply(src: Bitmap, look: Look, strength: Float): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(matrix(look, strength))
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        if (hasGrain(look) && strength > 0.05f) addGrain(out, strength)
        return out
    }

    private fun addGrain(bmp: Bitmap, strength: Float) {
        val size = 256
        val pixels = IntArray(size * size)
        val rnd = Random(42)
        for (i in pixels.indices) {
            val v = 96 + rnd.nextInt(64)
            pixels[i] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val tile = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply {
            shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            blendMode = BlendMode.OVERLAY
            alpha = (60 * strength).toInt().coerceIn(0, 255)
        }
        Canvas(bmp).drawRect(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(), paint)
        tile.recycle()
    }
}
