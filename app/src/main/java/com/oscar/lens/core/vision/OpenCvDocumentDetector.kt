package com.oscar.lens.core.vision

import android.graphics.Bitmap
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max

interface DocumentDetector {
    fun detect(bitmap: Bitmap): QuadPoints?
}

class OpenCvDocumentDetector : DocumentDetector {

    override fun detect(bitmap: Bitmap): QuadPoints? {
        if (!OpenCvInitializer.ensureInitialized()) return null

        MatPool().use { pool ->
            val srcRgba = pool.newMat()
            Utils.bitmapToMat(bitmap, srcRgba)
            if (srcRgba.empty()) return null

            val maxAnalysisEdge = 640.0
            val srcW = srcRgba.cols().toDouble()
            val srcH = srcRgba.rows().toDouble()
            val scale = minOf(1.0, maxAnalysisEdge / max(srcW, srcH))

            val resized = if (scale < 1.0) {
                val out = pool.newMat()
                Imgproc.resize(
                    srcRgba,
                    out,
                    Size((srcW * scale).coerceAtLeast(1.0), (srcH * scale).coerceAtLeast(1.0)),
                    0.0,
                    0.0,
                    Imgproc.INTER_AREA,
                )
                out
            } else {
                srcRgba
            }

            val gray = pool.newMat()
            Imgproc.cvtColor(resized, gray, Imgproc.COLOR_RGBA2GRAY)

            val blurred = pool.newMat()
            Imgproc.GaussianBlur(gray, blurred, Size(5.0, 5.0), 0.0)

            val medianVal = computeMedianIntensity(blurred)
            val lowThreshold = (0.66 * medianVal).coerceIn(20.0, 120.0)
            val highThreshold = (1.33 * medianVal).coerceIn(lowThreshold + 20.0, 240.0)

            val edges = pool.newMat()
            Imgproc.Canny(blurred, edges, lowThreshold, highThreshold)

            val closed = pool.newMat()
            val kernel = pool.track(Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0)))
            Imgproc.morphologyEx(edges, closed, Imgproc.MORPH_CLOSE, kernel)

            val contours = mutableListOf<MatOfPoint>()
            val hierarchy = pool.newMat()
            Imgproc.findContours(
                closed,
                contours,
                hierarchy,
                Imgproc.RETR_EXTERNAL,
                Imgproc.CHAIN_APPROX_SIMPLE,
            )

            try {
                val sortedContours = contours
                    .sortedByDescending { Imgproc.contourArea(it) }
                    .take(6)

                val analysisW = resized.cols().toFloat().coerceAtLeast(1f)
                val analysisH = resized.rows().toFloat().coerceAtLeast(1f)

                for (contour in sortedContours) {
                    val c2f = MatOfPoint2f(*contour.toArray())
                    val approx = MatOfPoint2f()
                    try {
                        val peri = Imgproc.arcLength(c2f, true)
                        Imgproc.approxPolyDP(c2f, approx, 0.02 * peri, true)
                        val pts = approx.toArray()
                        if (pts.size == 4) {
                            val normalized = pts.map { p ->
                                NormalizedPoint(
                                    x = (p.x.toFloat() / analysisW).coerceIn(0f, 1f),
                                    y = (p.y.toFloat() / analysisH).coerceIn(0f, 1f),
                                )
                            }
                            val ordered = QuadGeometry.orderCorners(normalized)
                            if (QuadGeometry.isValidDocumentQuad(ordered, minAreaRatio = 0.08f)) {
                                return ordered
                            }
                        }
                    } finally {
                        c2f.release()
                        approx.release()
                    }
                }
            } finally {
                contours.forEach { it.release() }
            }
            return null
        }
    }

    private fun computeMedianIntensity(gray: Mat): Double {
        val mean = Core.mean(gray).`val`[0]
        return if (mean.isFinite() && mean > 0.0) mean else 128.0
    }
}
