package com.oscar.lens.core.vision

import android.graphics.Bitmap
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.core.MatOfInt
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max

interface DocumentDetector {
    fun detect(bitmap: Bitmap): QuadPoints?
}

class OpenCvDocumentDetector : DocumentDetector {

    private data class CandidateQuad(
        val quad: QuadPoints,
        val score: Double,
        val rectangularity: Double,
        val areaRatio: Float,
    )

    private fun isStrongMatch(candidate: CandidateQuad?): Boolean {
        return candidate != null &&
            candidate.rectangularity >= 0.92 &&
            candidate.areaRatio >= 0.35f &&
            candidate.score >= 0.35
    }

    override fun detect(bitmap: Bitmap): QuadPoints? {
        if (!OpenCvInitializer.ensureInitialized()) return null

        MatPool().use { pool ->
            val srcRgba = pool.newMat()
            Utils.bitmapToMat(bitmap, srcRgba)
            if (srcRgba.empty()) return null

            val maxAnalysisEdge = 512.0
            val srcW = srcRgba.cols().toDouble()
            val srcH = srcRgba.rows().toDouble()
            val scale = minOf(1.0, maxAnalysisEdge / max(srcW, srcH))

            val resizedRgba = if (scale < 1.0) {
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

            val bgr = pool.newMat()
            Imgproc.cvtColor(resizedRgba, bgr, Imgproc.COLOR_RGBA2BGR)

            val gray = pool.newMat()
            Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)

            // Erase internal text lines with morphological closing before contour extraction
            val morphKernel9 = pool.track(Imgproc.getStructuringElement(Imgproc.MORPH_ELLIPSE, Size(9.0, 9.0)))
            val morphKernel7 = pool.track(Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(7.0, 7.0)))
            val morphKernel5 = pool.track(Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0)))
            val dilateKernel3 = pool.track(Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(3.0, 3.0)))

            val closedText = pool.newMat()
            Imgproc.morphologyEx(gray, closedText, Imgproc.MORPH_CLOSE, morphKernel9)
            val textCleaned = pool.newMat()
            Imgproc.GaussianBlur(closedText, textCleaned, Size(5.0, 5.0), 0.0)

            var best: CandidateQuad? = null
            fun consider(candidate: CandidateQuad?) {
                if (candidate != null && (best == null || candidate.score > best!!.score)) {
                    best = candidate
                }
            }

            // Strategy 1: Canny on text-cleaned luminance
            val edgesGray = pool.newMat()
            Imgproc.Canny(textCleaned, edgesGray, 35.0, 110.0)
            val edgesGrayDilated = pool.newMat()
            Imgproc.dilate(edgesGray, edgesGrayDilated, dilateKernel3)
            val edgesGrayClosed = pool.newMat()
            Imgproc.morphologyEx(edgesGrayDilated, edgesGrayClosed, Imgproc.MORPH_CLOSE, morphKernel7)
            consider(findBestQuadInBinaryMap(edgesGrayClosed, pool))
            if (isStrongMatch(best)) return best!!.quad

            // Strategy 2: Combined multi-channel BGR Canny (white paper over wood/colored desks)
            val bgrChannels = ArrayList<Mat>(3)
            Core.split(bgr, bgrChannels)
            bgrChannels.forEach { pool.track(it) }
            val combinedEdges = pool.newMat()
            bgrChannels.forEachIndexed { idx, ch ->
                val chBlur = pool.newMat()
                Imgproc.GaussianBlur(ch, chBlur, Size(5.0, 5.0), 0.0)
                val chEdges = pool.newMat()
                Imgproc.Canny(chBlur, chEdges, 40.0, 120.0)
                if (idx == 0) {
                    chEdges.copyTo(combinedEdges)
                } else {
                    Core.bitwise_or(combinedEdges, chEdges, combinedEdges)
                }
            }
            val combinedClosed = pool.newMat()
            Imgproc.morphologyEx(combinedEdges, combinedClosed, Imgproc.MORPH_CLOSE, morphKernel7)
            consider(findBestQuadInBinaryMap(combinedClosed, pool))
            if (isStrongMatch(best)) return best!!.quad

            // Strategy 3: Otsu bright-paper segmentation
            val otsuMask = pool.newMat()
            Imgproc.threshold(textCleaned, otsuMask, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
            val otsuClosed = pool.newMat()
            Imgproc.morphologyEx(otsuMask, otsuClosed, Imgproc.MORPH_CLOSE, morphKernel9)
            val otsuClean = pool.newMat()
            Imgproc.morphologyEx(otsuClosed, otsuClean, Imgproc.MORPH_OPEN, morphKernel5)
            consider(findBestQuadInBinaryMap(otsuClean, pool))
            if (isStrongMatch(best)) return best!!.quad

            // Strategy 4: Adaptive threshold for uneven lighting / shadowed edges
            val adaptiveMask = pool.newMat()
            Imgproc.adaptiveThreshold(
                textCleaned,
                adaptiveMask,
                255.0,
                Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
                Imgproc.THRESH_BINARY_INV,
                21,
                7.0,
            )
            val adaptiveClosed = pool.newMat()
            Imgproc.morphologyEx(adaptiveMask, adaptiveClosed, Imgproc.MORPH_CLOSE, morphKernel7)
            consider(findBestQuadInBinaryMap(adaptiveClosed, pool))

            return best?.quad
        }
    }

    private fun findBestQuadInBinaryMap(binaryMap: Mat, pool: MatPool): CandidateQuad? {
        val contours = mutableListOf<MatOfPoint>()
        val hierarchy = pool.newMat()
        Imgproc.findContours(
            binaryMap,
            contours,
            hierarchy,
            Imgproc.RETR_LIST,
            Imgproc.CHAIN_APPROX_SIMPLE,
        )

        val w = binaryMap.cols().toFloat().coerceAtLeast(1f)
        val h = binaryMap.rows().toFloat().coerceAtLeast(1f)
        val frameArea = (w * h).toDouble()
        val epsilons = doubleArrayOf(0.02, 0.03, 0.04, 0.05, 0.06)

        var best: CandidateQuad? = null
        try {
            val topContours = contours
                .map { it to Imgproc.contourArea(it) }
                .filter { (_, area) -> area >= frameArea * 0.08 && area <= frameArea * 0.96 }
                .sortedByDescending { (_, area) -> area }
                .take(8)

            for ((contour, contourArea) in topContours) {
                val hullIndices = MatOfInt()
                try {
                    Imgproc.convexHull(contour, hullIndices)
                    val contourPts = contour.toArray()
                    val hullPts = hullIndices.toArray().map { idx -> contourPts[idx] }.toTypedArray()
                    if (hullPts.size < 4) continue

                    val hull2f = MatOfPoint2f(*hullPts)
                    val hullPoly = MatOfPoint(*hullPts)
                    try {
                        val hullArea = Imgproc.contourArea(hullPoly).coerceAtLeast(1.0)
                        val peri = Imgproc.arcLength(hull2f, true)

                        var matchedForContour: CandidateQuad? = null
                        for (eps in epsilons) {
                            val approx = MatOfPoint2f()
                            try {
                                Imgproc.approxPolyDP(hull2f, approx, eps * peri, true)
                                val pts = approx.toArray()
                                if (pts.size == 4) {
                                    matchedForContour = evaluateFourPoints(
                                        pts = pts,
                                        contourArea = contourArea,
                                        hullArea = hullArea,
                                        frameW = w,
                                        frameH = h,
                                        frameArea = frameArea,
                                    )
                                    if (matchedForContour != null) break
                                }
                            } finally {
                                approx.release()
                            }
                        }

                        if (matchedForContour == null) {
                            val rotatedRect = Imgproc.minAreaRect(hull2f)
                            val rectPts = Array(4) { Point() }
                            rotatedRect.points(rectPts)
                            val rectArea = (rotatedRect.size.width * rotatedRect.size.height).coerceAtLeast(1.0)
                            val boxAreaRatio = rectArea / frameArea
                            val fillRatio = contourArea / rectArea
                            if (fillRatio >= 0.82 && boxAreaRatio in 0.12..0.92) {
                                matchedForContour = evaluateFourPoints(
                                    pts = rectPts,
                                    contourArea = contourArea,
                                    hullArea = hullArea,
                                    frameW = w,
                                    frameH = h,
                                    frameArea = frameArea,
                                )
                            }
                        }

                        if (matchedForContour != null && (best == null || matchedForContour.score > best.score)) {
                            best = matchedForContour
                        }
                    } finally {
                        hull2f.release()
                        hullPoly.release()
                    }
                } finally {
                    hullIndices.release()
                }
            }
        } finally {
            contours.forEach { it.release() }
        }
        return best
    }

    private fun evaluateFourPoints(
        pts: Array<Point>,
        contourArea: Double,
        hullArea: Double,
        frameW: Float,
        frameH: Float,
        frameArea: Double,
    ): CandidateQuad? {
        val normalized = pts.map { p ->
            NormalizedPoint(
                x = (p.x.toFloat() / frameW).coerceIn(0f, 1f),
                y = (p.y.toFloat() / frameH).coerceIn(0f, 1f),
            )
        }
        val ordered = QuadGeometry.orderCorners(normalized)
        val areaRatio = QuadGeometry.normalizedArea(ordered)
        if (areaRatio > 0.96f || !QuadGeometry.isValidDocumentQuad(ordered, minAreaRatio = 0.09f)) {
            return null
        }

        val quadMat = MatOfPoint(
            Point((ordered.topLeft.x * frameW).toDouble(), (ordered.topLeft.y * frameH).toDouble()),
            Point((ordered.topRight.x * frameW).toDouble(), (ordered.topRight.y * frameH).toDouble()),
            Point((ordered.bottomRight.x * frameW).toDouble(), (ordered.bottomRight.y * frameH).toDouble()),
            Point((ordered.bottomLeft.x * frameW).toDouble(), (ordered.bottomLeft.y * frameH).toDouble()),
        )
        val quadPixelArea = try {
            Imgproc.contourArea(quadMat).coerceAtLeast(1.0)
        } finally {
            quadMat.release()
        }

        val rectangularity = (max(contourArea, hullArea * 0.9) / quadPixelArea).coerceIn(0.0, 1.0)
        if (rectangularity < 0.70) return null

        val score = (quadPixelArea / frameArea) * rectangularity
        return CandidateQuad(
            quad = ordered,
            score = score,
            rectangularity = rectangularity,
            areaRatio = areaRatio,
        )
    }
}
