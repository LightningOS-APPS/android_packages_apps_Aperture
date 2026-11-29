package org.lineageos.aperture.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import androidx.preference.PreferenceManager
import org.lineageos.aperture.R
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Optional date / date-and-time stamp drawn into the bottom-right corner of JPEG photos. */
object PhotoStamp {
    private const val KEY = "photo_stamp"
    private val KEEP_TAGS = listOf(
        ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_ISO_SPEED_RATINGS, ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_FLASH, ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_GPS_LATITUDE, ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE, ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE, ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP, ExifInterface.TAG_GPS_DATESTAMP,
    )

    /** Call off the main thread. Returns quietly if the stamp is off or anything fails. */
    fun apply(context: Context, uri: Uri?) {
        uri ?: return
        val mode = PreferenceManager.getDefaultSharedPreferences(context).getString(KEY, "off") ?: "off"
        val filterId = PhotoFilters.current(context)
        val filter = PhotoFilters.matrix(filterId)
        val art = PhotoFilters.isArt(filterId)
        if (mode == "off" && filter == null && !art) return
        val resolver = context.contentResolver
        if (resolver.getType(uri)?.contains("jpeg") != true) return
        val tmp = File(context.cacheDir, "stamp_src.jpg")
        try {
            resolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } } ?: return
            val srcExif = ExifInterface(tmp.absolutePath)
            val kept = KEEP_TAGS.associateWith { srcExif.getAttribute(it) }.filterValues { it != null }
            val rotation = when (srcExif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
            val flip = srcExif.getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) == ExifInterface.ORIENTATION_FLIP_HORIZONTAL

            var bmp = BitmapFactory.decodeFile(tmp.absolutePath) ?: return
            if (rotation != 0f || flip) {
                val m = Matrix().apply { if (flip) postScale(-1f, 1f); postRotate(rotation) }
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            }
            if (!bmp.isMutable) bmp = bmp.copy(Bitmap.Config.ARGB_8888, true)

            if (filter != null) {
                val filtered = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
                Canvas(filtered).drawBitmap(bmp, 0f, 0f, Paint().apply {
                    colorFilter = android.graphics.ColorMatrixColorFilter(filter)
                })
                bmp.recycle()
                bmp = filtered
            }

            if (art) {
                bmp = PhotoFilters.applyArt(filterId, bmp)
            }

            if (mode != "off") {
            val now = Date()
            val text = when (mode) {
                "date" -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(now)
                else -> DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(now)
            }
            val size = minOf(bmp.width, bmp.height) * 0.035f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = size
                textAlign = Paint.Align.RIGHT
                typeface = ResourcesCompat.getFont(context, R.font.google_sans)
                setShadowLayer(size * 0.18f, 0f, size * 0.06f, 0x99000000.toInt())
            }
            val margin = size * 1.1f
            Canvas(bmp).drawText(text, bmp.width - margin, bmp.height - margin, paint)
            }

            resolver.openOutputStream(uri, "wt")?.use { bmp.compress(Bitmap.CompressFormat.JPEG, 95, it) }
            resolver.openFileDescriptor(uri, "rw")?.use { pfd ->
                val out = ExifInterface(pfd.fileDescriptor)
                kept.forEach { (k, v) -> out.setAttribute(k, v) }
                out.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
                out.saveAttributes()
            }
        } catch (e: Exception) {
            Log.w("PhotoStamp", "Could not stamp $uri", e)
        } finally {
            tmp.delete()
        }
    }
}
