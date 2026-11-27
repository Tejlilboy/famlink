package com.famlink.chat

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Everything about photo *files*: shrinking before sending, storing privately, showing, saving.
 *
 * Why shrink? A camera photo is 3–8 MB. Resized to 1600 px and re-compressed it's ~150–400 KB,
 * looks the same on a phone screen, and fits in a single Firestore document (1 MB limit).
 *
 * Privacy bonus: re-encoding the pixels drops ALL metadata (EXIF), including GPS location,
 * camera model and time. Only the picture itself is sent.
 */
class Photos(private val context: Context) {

    class Prepared(val jpeg: ByteArray, val width: Int, val height: Int, val thumb: ByteArray)

    private val dir: File get() = File(context.filesDir, "media").apply { mkdirs() }

    /** Picked photo -> small JPEG + tiny preview. Call off the main thread. */
    fun prepare(uri: Uri): Prepared {
        val cr = context.contentResolver

        // 1. Read only the size first, so we can decode a smaller version (saves memory).
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Not an image" }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2

        val decoded = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: error("Couldn't read image")

        // 2. Phones store photos sideways and record "rotate 90°" in EXIF; apply it to the pixels.
        val rotation = runCatching {
            cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        }.getOrDefault(0)
        var bmp = rotate(scaleDown(decoded, MAX_SIDE), rotation)

        // 3. Compress until it's comfortably under the size budget.
        var quality = 85
        var side = MAX_SIDE
        var jpeg = encode(bmp, quality)
        while (jpeg.size > MAX_BYTES) {
            if (quality > 60) {
                quality -= 10
            } else {
                side = (side * 0.8f).roundToInt()
                require(side >= 480) { "Image too large" }
                bmp = scaleDown(bmp, side)
                quality = 80
            }
            jpeg = encode(bmp, quality)
        }
        val thumb = encode(scaleDown(bmp, THUMB_SIDE), 50)
        return Prepared(jpeg, bmp.width, bmp.height, thumb)
    }

    /** A screen-sized, correctly rotated preview of a picked photo (for the "send this?" dialog). */
    fun preview(uri: Uri, maxSide: Int): Bitmap? = runCatching {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val bmp = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val rotation = cr.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        rotate(bmp, rotation)
    }.getOrNull()

    // ---------- Private storage (inside the app; other apps can't see it) ----------

    /** Stores a photo (.jpg) or voice note (.m4a) privately; returns its path. */
    fun save(id: String, bytes: ByteArray, ext: String = "jpg"): String {
        val tmp = File(dir, "$id.tmp")
        tmp.writeBytes(bytes)
        val f = File(dir, "$id.$ext")
        tmp.renameTo(f)
        return f.absolutePath
    }

    fun delete(path: String) {
        if (path.isNotEmpty()) File(path).delete()
    }

    /** Decodes a stored photo at roughly [maxSide] px, for showing on screen. */
    fun decode(path: String, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        return BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    fun decodeThumb(bytes: ByteArray): Bitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

    /** Copies a photo into the phone's gallery (Pictures/FamLink). Only when the user taps Save. */
    fun saveToGallery(path: String): Boolean = runCatching {
        val name = "FamLink_${System.currentTimeMillis()}.jpg"
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FamLink")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val cr = context.contentResolver
            val uri = cr.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
            cr.openOutputStream(uri)?.use { out -> File(path).inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            cr.update(uri, values, null, null)
        } else {
            @Suppress("DEPRECATION")
            val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
            val out = File(pictures, "FamLink").apply { mkdirs() }.let { File(it, name) }
            File(path).copyTo(out)
            MediaScannerConnection.scanFile(context, arrayOf(out.absolutePath), arrayOf("image/jpeg"), null)
        }
        true
    }.getOrDefault(false)

    private fun scaleDown(src: Bitmap, maxSide: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxSide) return src
        val f = maxSide.toFloat() / longest
        return Bitmap.createScaledBitmap(src, (src.width * f).roundToInt().coerceAtLeast(1), (src.height * f).roundToInt().coerceAtLeast(1), true)
    }

    private fun rotate(src: Bitmap, degrees: Int): Bitmap {
        if (degrees % 360 == 0) return src
        val m = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
    }

    private fun encode(bmp: Bitmap, quality: Int): ByteArray =
        ByteArrayOutputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, quality, it); it.toByteArray() }

    companion object {
        const val MAX_SIDE = 1600
        const val MAX_BYTES = 700 * 1024   // well under Firestore's 1 MB document limit
        const val THUMB_SIDE = 32
    }
}
