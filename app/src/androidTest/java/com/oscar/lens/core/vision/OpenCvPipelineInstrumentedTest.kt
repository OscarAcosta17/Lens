package com.oscar.lens.core.vision

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.FilterType
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class OpenCvPipelineInstrumentedTest {

    @Test
    fun detectorAndAllSixFiltersProcessSyntheticDocumentWithoutError() {
        assertThat(OpenCvInitializer.ensureInitialized()).isTrue()

        val synthetic = Bitmap.createBitmap(800, 1000, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(synthetic)
        canvas.drawColor(Color.rgb(25, 25, 30))

        val paperPaint = Paint().apply {
            shader = LinearGradient(
                120f,
                140f,
                680f,
                860f,
                Color.rgb(245, 245, 240),
                Color.rgb(135, 135, 130),
                Shader.TileMode.CLAMP,
            )
            style = Paint.Style.FILL
        }
        canvas.drawRect(120f, 140f, 680f, 860f, paperPaint)

        val textPaint = Paint().apply {
            color = Color.rgb(20, 20, 20)
            strokeWidth = 8f
        }
        canvas.drawLine(180f, 260f, 620f, 260f, textPaint)
        canvas.drawLine(180f, 340f, 580f, 340f, textPaint)

        val detector = OpenCvDocumentDetector()
        val detectedQuad = detector.detect(synthetic)
        assertThat(detectedQuad).isNotNull()
        assertThat(QuadGeometry.isValidDocumentQuad(detectedQuad!!)).isTrue()

        val engine = ImageFilterEngine()
        val sampleQuad = QuadPoints(
            topLeft = NormalizedPoint(0.15f, 0.14f),
            topRight = NormalizedPoint(0.85f, 0.14f),
            bottomRight = NormalizedPoint(0.85f, 0.86f),
            bottomLeft = NormalizedPoint(0.15f, 0.86f),
        )

        FilterType.entries.forEach { filter ->
            val result = engine.renderBitmap(
                source = synthetic,
                recipe = EditRecipe(
                    quad = sampleQuad,
                    rotationDegrees = 90,
                    filterType = filter,
                    brightness = 0.05f,
                    contrast = 1.1f,
                ),
                maxLongEdge = 600,
            )
            assertThat(result.width).isGreaterThan(0)
            assertThat(result.height).isGreaterThan(0)

            if (filter == FilterType.MAGIC_COLOR || filter == FilterType.BW_CRISP) {
                val cleanPaperLuma = luma(result.getPixel(result.width / 2, result.height / 2))
                val cornerPaperLuma = luma(result.getPixel(result.width - 20, result.height - 20))
                assertThat(cleanPaperLuma).isGreaterThan(200)
                assertThat(cornerPaperLuma).isGreaterThan(190)
            }

            result.recycle()
        }

        synthetic.recycle()
    }

    private fun luma(argb: Int): Int {
        val r = Color.red(argb)
        val g = Color.green(argb)
        val b = Color.blue(argb)
        return (r * 299 + g * 587 + b * 114) / 1000
    }
}
