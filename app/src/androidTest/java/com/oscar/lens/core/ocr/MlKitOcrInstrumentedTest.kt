package com.oscar.lens.core.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

@RunWith(AndroidJUnit4::class)
class MlKitOcrInstrumentedTest {

    @Test
    fun recognizeFile_extractsClearTextOffline() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bmp = Bitmap.createBitmap(900, 400, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 68f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText("LENS FACTURA 9842", 70f, 210f, paint)

        val tempFile = File.createTempFile("ocr_test_", ".jpg", context.cacheDir)
        try {
            FileOutputStream(tempFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            val result = MlKitOcrEngine().recognizeFile(tempFile.absolutePath)
            assertThat(result.fullText.uppercase()).contains("9842")
            assertThat(result.lines).isNotEmpty()
        } finally {
            if (!bmp.isRecycled) bmp.recycle()
            tempFile.delete()
        }
    }
}
