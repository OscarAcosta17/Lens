package com.oscar.lens.core.vision

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRect(120f, 140f, 680f, 860f, paperPaint)

        val textPaint = Paint().apply {
            color = Color.BLACK
            strokeWidth = 6f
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
            result.recycle()
        }

        synthetic.recycle()
    }
}
