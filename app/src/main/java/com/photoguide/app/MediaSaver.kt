package com.photoguide.app

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Saves photos into the phone's gallery, in Pictures/PhotoGuide. */
object MediaSaver {

    private const val FOLDER = "Pictures/PhotoGuide"

    fun baseName(): String =
        "PG_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

    private fun insert(context: Context, displayName: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, FOLDER)
            put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        return context.contentResolver.insert(collection, values)
            ?: throw IOException("Could not create a gallery entry")
    }

    private fun finish(context: Context, uri: Uri) {
        val values = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        context.contentResolver.update(uri, values, null, null)
    }

    /** Copies the camera's JPEG as is, so quality and photo details stay untouched. */
    fun saveFile(context: Context, file: File, displayName: String): Uri {
        val uri = insert(context, displayName)
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            } ?: throw IOException("Could not open gallery file")
            finish(context, uri)
            return uri
        } catch (e: Exception) {
            context.contentResolver.delete(uri, null, null)
            throw e
        }
    }

    fun saveBitmap(context: Context, bitmap: Bitmap, displayName: String, quality: Int = 95): Uri {
        val uri = insert(context, displayName)
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            } ?: throw IOException("Could not open gallery file")
            finish(context, uri)
            return uri
        } catch (e: Exception) {
            context.contentResolver.delete(uri, null, null)
            throw e
        }
    }

    fun delete(context: Context, uri: Uri): Boolean = try {
        context.contentResolver.delete(uri, null, null) > 0
    } catch (e: Exception) {
        false
    }
}
