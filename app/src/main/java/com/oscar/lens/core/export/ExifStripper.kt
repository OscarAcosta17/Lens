package com.oscar.lens.core.export

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import com.oscar.lens.core.vision.BitmapDecoder
import java.io.File
import java.io.FileOutputStream

object ExifStripper {

    private val tagsToClear = listOf(
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_TIMESTAMP,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_PROCESSING_METHOD,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_SOFTWARE,
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_SUBSEC_TIME,
        ExifInterface.TAG_USER_COMMENT,
        ExifInterface.TAG_IMAGE_UNIQUE_ID,
        ExifInterface.TAG_CAMERA_OWNER_NAME,
        ExifInterface.TAG_BODY_SERIAL_NUMBER,
        ExifInterface.TAG_LENS_MAKE,
        ExifInterface.TAG_LENS_MODEL,
    )

    /**
     * Re-encodes [sourcePath] into [outputFile] as a fresh JPEG with zero EXIF/GPS metadata.
     */
    fun writeCleanJpeg(
        sourcePath: String,
        outputFile: File,
        maxLongEdge: Int = 2400,
        quality: Int = 92,
    ) {
        val bitmap = BitmapDecoder.decodeSampledWithExif(sourcePath, maxLongEdge)
        try {
            outputFile.parentFile?.mkdirs()
            val temp = File(outputFile.parentFile, "${outputFile.name}.tmp")
            FileOutputStream(temp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
                out.flush()
            }
            stripExifTags(temp)
            if (outputFile.exists()) outputFile.delete()
            if (!temp.renameTo(outputFile)) {
                temp.copyTo(outputFile, overwrite = true)
                temp.delete()
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    fun stripExifTags(jpegFile: File) {
        runCatching {
            val exif = ExifInterface(jpegFile)
            tagsToClear.forEach { tag ->
                exif.setAttribute(tag, null)
            }
            exif.saveAttributes()
        }
    }
}
