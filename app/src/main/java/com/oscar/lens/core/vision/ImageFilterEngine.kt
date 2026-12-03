package com.oscar.lens.core.vision

import android.graphics.Bitmap
import com.oscar.lens.domain.model.EditRecipe
import com.oscar.lens.domain.model.FilterType
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Point
import org.opencv.core.Scalar
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.roundToInt

class ImageFilterEngine {

    companion object {
        const val PREVIEW_MAX_EDGE = 1600
        const val FINAL_MAX_EDGE = 3200
        const val THUMB_MAX_EDGE = 640
        const val MAX_DECODE_EDGE_PREVIEW = 2400
        const val MAX_DECODE_EDGE_FINAL = 4096
    }

    fun renderPage(
        originalPath: String,
        recipe: EditRecipe,
        maxLongEdge: Int = FINAL_MAX_EDGE,
    ): Bitmap {
        val hardCap = if (maxLongEdge <= PREVIEW_MAX_EDGE) {
            MAX_DECODE_EDGE_PREVIEW
        } else {
            MAX_DECODE_EDGE_FINAL
        }
        val decodeMaxEdge = FilterMath.computeDecodeMaxEdge(
            quad = recipe.quad,
            targetLongEdge = maxLongEdge,
            hardCap = hardCap,
        )
        val srcBitmap = BitmapDecoder.decodeSampledWithExif(originalPath, decodeMaxEdge)
        try {
            return renderBitmap(srcBitmap, recipe, maxLongEdge)
        } finally {
            if (!srcBitmap.isRecycled) {
                srcBitmap.recycle()
            }
        }
    }

    fun renderBitmap(
        source: Bitmap,
        recipe: EditRecipe,
        maxLongEdge: Int = FINAL_MAX_EDGE,
    ): Bitmap {
        if (!OpenCvInitializer.ensureInitialized()) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        MatPool().use { pool ->
            val rgba = pool.newMat()
            Utils.bitmapToMat(source, rgba)

            val bgr = pool.newMat()
            Imgproc.cvtColor(rgba, bgr, Imgproc.COLOR_RGBA2BGR)

            // 1. Perspective correction
            val warped = pool.newMat()
            val quad = QuadGeometry.clampQuad(recipe.quad)
            val (targetW, targetH) = QuadGeometry.computeTargetSize(
                quad = quad,
                srcWidth = bgr.cols(),
                srcHeight = bgr.rows(),
                maxLongEdge = maxLongEdge,
            )

            val srcPts = MatOfPoint2f(
                Point(quad.topLeft.x.toDouble() * bgr.cols(), quad.topLeft.y.toDouble() * bgr.rows()),
                Point(quad.topRight.x.toDouble() * bgr.cols(), quad.topRight.y.toDouble() * bgr.rows()),
                Point(quad.bottomRight.x.toDouble() * bgr.cols(), quad.bottomRight.y.toDouble() * bgr.rows()),
                Point(quad.bottomLeft.x.toDouble() * bgr.cols(), quad.bottomLeft.y.toDouble() * bgr.rows()),
            )
            val dstPts = MatOfPoint2f(
                Point(0.0, 0.0),
                Point(targetW.toDouble() - 1.0, 0.0),
                Point(targetW.toDouble() - 1.0, targetH.toDouble() - 1.0),
                Point(0.0, targetH.toDouble() - 1.0),
            )
            val transform = pool.track(Imgproc.getPerspectiveTransform(srcPts, dstPts))
            srcPts.release()
            dstPts.release()

            Imgproc.warpPerspective(
                bgr,
                warped,
                transform,
                Size(targetW.toDouble(), targetH.toDouble()),
                Imgproc.INTER_CUBIC,
                Core.BORDER_REPLICATE,
                Scalar(255.0, 255.0, 255.0),
            )

            // 2. Rotation
            val rotated = pool.newMat()
            when (recipe.normalizedRotation()) {
                90 -> Core.rotate(warped, rotated, Core.ROTATE_90_CLOCKWISE)
                180 -> Core.rotate(warped, rotated, Core.ROTATE_180)
                270 -> Core.rotate(warped, rotated, Core.ROTATE_90_COUNTERCLOCKWISE)
                else -> warped.copyTo(rotated)
            }

            // 3. Filter pipeline
            val filtered = applyFilter(rotated, recipe.filterType, pool)

            // 4. Brightness and contrast adjustments
            val adjusted = applyBrightnessContrast(
                input = filtered,
                brightness = recipe.brightness,
                contrast = recipe.contrast,
                pool = pool,
            )

            // 5. Convert back to RGBA Bitmap
            val outRgba = pool.newMat()
            if (adjusted.channels() == 1) {
                Imgproc.cvtColor(adjusted, outRgba, Imgproc.COLOR_GRAY2RGBA)
            } else {
                Imgproc.cvtColor(adjusted, outRgba, Imgproc.COLOR_BGR2RGBA)
            }

            val output = Bitmap.createBitmap(
                outRgba.cols(),
                outRgba.rows(),
                Bitmap.Config.ARGB_8888,
            )
            Utils.matToBitmap(outRgba, output)
            return output
        }
    }

    fun createThumbnail(rendered: Bitmap, maxEdge: Int = THUMB_MAX_EDGE): Bitmap {
        val longEdge = max(rendered.width, rendered.height)
        if (longEdge <= maxEdge) {
            return rendered.copy(Bitmap.Config.ARGB_8888, false)
        }
        val scale = maxEdge.toFloat() / longEdge.toFloat()
        val w = (rendered.width * scale).roundToInt().coerceAtLeast(1)
        val h = (rendered.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(rendered, w, h, true)
    }

    private fun applyFilter(bgr: Mat, filterType: FilterType, pool: MatPool): Mat {
        return when (filterType) {
            FilterType.ORIGINAL -> bgr
            FilterType.MAGIC_COLOR -> applyMagicColor(bgr, pool)
            FilterType.BW_CRISP -> applyBwCrisp(bgr, pool)
            FilterType.GRAYSCALE -> applyGrayscale(bgr, pool)
            FilterType.SHADOW_REMOVAL -> applyShadowRemoval(bgr, pool)
            FilterType.WHITEBOARD_CLEAN -> applyWhiteboardClean(bgr, pool)
        }
    }

    private fun applyLut(src: Mat, lutBytes: ByteArray, pool: MatPool): Mat {
        val lutMat = pool.track(Mat(1, 256, CvType.CV_8UC1))
        lutMat.put(0, 0, lutBytes)
        val dst = pool.newMat()
        Core.LUT(src, lutMat, dst)
        return dst
    }

    /**
     * Multi-scale background illumination estimator: downscales to [workMaxEdge],
     * removes foreground ink via morphological closing, smooths paper gradient with Gaussian blur,
     * upscales back to [src] dimensions and clamps to [minBackground] to avoid amplifying dark noise.
     */
    private fun estimateBackground(
        src: Mat,
        pool: MatPool,
        workMaxEdge: Int = 256,
        closeKernelSize: Int = 21,
        blurKernelSize: Int = 31,
        minBackground: Double = 40.0,
    ): Mat {
        val longEdge = max(src.cols(), src.rows())
        val work = if (longEdge > workMaxEdge) {
            val scale = workMaxEdge.toDouble() / longEdge.toDouble()
            val smallW = (src.cols() * scale).roundToInt().coerceAtLeast(8)
            val smallH = (src.rows() * scale).roundToInt().coerceAtLeast(8)
            val resized = pool.newMat()
            Imgproc.resize(src, resized, Size(smallW.toDouble(), smallH.toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
            resized
        } else {
            src
        }

        val effectiveClose = (closeKernelSize or 1).coerceAtLeast(3)
        val kernel = pool.track(
            Imgproc.getStructuringElement(
                Imgproc.MORPH_ELLIPSE,
                Size(effectiveClose.toDouble(), effectiveClose.toDouble()),
            ),
        )
        val closed = pool.newMat()
        Imgproc.morphologyEx(work, closed, Imgproc.MORPH_CLOSE, kernel)

        val effectiveBlur = (blurKernelSize or 1).coerceAtLeast(3)
        val blurred = pool.newMat()
        Imgproc.GaussianBlur(closed, blurred, Size(effectiveBlur.toDouble(), effectiveBlur.toDouble()), 0.0)

        val bgFull = if (blurred.cols() != src.cols() || blurred.rows() != src.rows()) {
            val upscaled = pool.newMat()
            Imgproc.resize(blurred, upscaled, src.size(), 0.0, 0.0, Imgproc.INTER_LINEAR)
            upscaled
        } else {
            blurred
        }

        val bgSafe = pool.newMat()
        Core.max(bgFull, Scalar.all(minBackground), bgSafe)
        return bgSafe
    }

    private fun divideByBackground(
        src: Mat,
        bg: Mat,
        pool: MatPool,
        scale: Double = 255.0,
    ): Mat {
        val srcF = pool.newMat()
        val bgF = pool.newMat()
        src.convertTo(srcF, CvType.CV_32F)
        bg.convertTo(bgF, CvType.CV_32F)

        val divF = pool.newMat()
        Core.divide(srcF, bgF, divF, scale)

        val out8u = pool.newMat()
        divF.convertTo(out8u, CvType.CV_8U)
        return out8u
    }

    private fun applyUnsharpMask(
        src: Mat,
        pool: MatPool,
        baseSigma: Double = 1.1,
        amount: Double = 0.50,
    ): Mat {
        val resScale = (max(src.cols(), src.rows()).toDouble() / 1600.0).coerceIn(0.75, 2.0)
        val blurred = pool.newMat()
        Imgproc.GaussianBlur(src, blurred, Size(0.0, 0.0), baseSigma * resScale)
        val sharpened = pool.newMat()
        Core.addWeighted(src, 1.0 + amount, blurred, -amount, 0.0, sharpened)
        return sharpened
    }

    private fun applyMagicColor(bgr: Mat, pool: MatPool): Mat {
        val bg = estimateBackground(
            src = bgr,
            pool = pool,
            workMaxEdge = 256,
            closeKernelSize = 21,
            blurKernelSize = 31,
            minBackground = 40.0,
        )
        val normalized = divideByBackground(bgr, bg, pool, scale = 252.0)

        val lab = pool.newMat()
        Imgproc.cvtColor(normalized, lab, Imgproc.COLOR_BGR2Lab)
        val labChannels = ArrayList<Mat>(3)
        Core.split(lab, labChannels)
        labChannels.forEach { pool.track(it) }

        val levelsLut = FilterMath.buildLevelsLut(
            blackPoint = 26,
            whitePoint = 230,
            gamma = 1.28,
            sCurveStrength = 0.35,
        )
        val enhancedL = applyLut(labChannels[0], levelsLut, pool)

        val mergedLab = pool.newMat()
        Core.merge(listOf(enhancedL, labChannels[1], labChannels[2]), mergedLab)
        val leveledBgr = pool.newMat()
        Imgproc.cvtColor(mergedLab, leveledBgr, Imgproc.COLOR_Lab2BGR)

        val hsv = pool.newMat()
        Imgproc.cvtColor(leveledBgr, hsv, Imgproc.COLOR_BGR2HSV)
        val hsvChannels = ArrayList<Mat>(3)
        Core.split(hsv, hsvChannels)
        hsvChannels.forEach { pool.track(it) }

        val satBoosted = pool.newMat()
        hsvChannels[1].convertTo(satBoosted, CvType.CV_8UC1, 1.22, 0.0)
        val mergedHsv = pool.newMat()
        Core.merge(listOf(hsvChannels[0], satBoosted, hsvChannels[2]), mergedHsv)
        val satBgr = pool.newMat()
        Imgproc.cvtColor(mergedHsv, satBgr, Imgproc.COLOR_HSV2BGR)

        return applyUnsharpMask(satBgr, pool, baseSigma = 1.1, amount = 0.55)
    }

    private fun applyBwCrisp(bgr: Mat, pool: MatPool): Mat {
        val gray = pool.newMat()
        Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)

        val bg = estimateBackground(
            src = gray,
            pool = pool,
            workMaxEdge = 256,
            closeKernelSize = 21,
            blurKernelSize = 29,
            minBackground = 35.0,
        )
        val divided = divideByBackground(gray, bg, pool, scale = 255.0)

        val denoised = pool.newMat()
        Imgproc.GaussianBlur(divided, denoised, Size(3.0, 3.0), 0.6)

        val crispLut = FilterMath.buildLevelsLut(
            blackPoint = 92,
            whitePoint = 214,
            gamma = 1.45,
            sCurveStrength = 0.55,
        )
        val leveled = applyLut(denoised, crispLut, pool)
        return applyUnsharpMask(leveled, pool, baseSigma = 1.0, amount = 0.45)
    }

    private fun applyGrayscale(bgr: Mat, pool: MatPool): Mat {
        val gray = pool.newMat()
        Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)

        val bg = estimateBackground(
            src = gray,
            pool = pool,
            workMaxEdge = 256,
            closeKernelSize = 21,
            blurKernelSize = 31,
            minBackground = 35.0,
        )
        val divided = divideByBackground(gray, bg, pool, scale = 252.0)

        val grayLut = FilterMath.buildLevelsLut(
            blackPoint = 35,
            whitePoint = 232,
            gamma = 1.18,
            sCurveStrength = 0.25,
        )
        val leveled = applyLut(divided, grayLut, pool)
        return applyUnsharpMask(leveled, pool, baseSigma = 1.1, amount = 0.40)
    }

    private fun applyShadowRemoval(bgr: Mat, pool: MatPool): Mat {
        val lab = pool.newMat()
        Imgproc.cvtColor(bgr, lab, Imgproc.COLOR_BGR2Lab)
        val channels = ArrayList<Mat>(3)
        Core.split(lab, channels)
        channels.forEach { pool.track(it) }

        val bgL = estimateBackground(
            src = channels[0],
            pool = pool,
            workMaxEdge = 256,
            closeKernelSize = 23,
            blurKernelSize = 35,
            minBackground = 35.0,
        )
        val dividedL = divideByBackground(channels[0], bgL, pool, scale = 248.0)

        val softLut = FilterMath.buildLevelsLut(
            blackPoint = 12,
            whitePoint = 242,
            gamma = 1.08,
            sCurveStrength = 0.15,
        )
        val leveledL = applyLut(dividedL, softLut, pool)

        val mergedLab = pool.newMat()
        Core.merge(listOf(leveledL, channels[1], channels[2]), mergedLab)
        val outBgr = pool.newMat()
        Imgproc.cvtColor(mergedLab, outBgr, Imgproc.COLOR_Lab2BGR)
        return applyUnsharpMask(outBgr, pool, baseSigma = 1.0, amount = 0.30)
    }

    private fun applyWhiteboardClean(bgr: Mat, pool: MatPool): Mat {
        val bg = estimateBackground(
            src = bgr,
            pool = pool,
            workMaxEdge = 256,
            closeKernelSize = 23,
            blurKernelSize = 35,
            minBackground = 40.0,
        )
        val normalized = divideByBackground(bgr, bg, pool, scale = 255.0)

        val lab = pool.newMat()
        Imgproc.cvtColor(normalized, lab, Imgproc.COLOR_BGR2Lab)
        val labChannels = ArrayList<Mat>(3)
        Core.split(lab, labChannels)
        labChannels.forEach { pool.track(it) }

        val wbLut = FilterMath.buildLevelsLut(
            blackPoint = 40,
            whitePoint = 218,
            gamma = 1.35,
            sCurveStrength = 0.45,
        )
        val cleanL = applyLut(labChannels[0], wbLut, pool)

        val mergedLab = pool.newMat()
        Core.merge(listOf(cleanL, labChannels[1], labChannels[2]), mergedLab)
        val cleanBgr = pool.newMat()
        Imgproc.cvtColor(mergedLab, cleanBgr, Imgproc.COLOR_Lab2BGR)

        val hsv = pool.newMat()
        Imgproc.cvtColor(cleanBgr, hsv, Imgproc.COLOR_BGR2HSV)
        val hsvChannels = ArrayList<Mat>(3)
        Core.split(hsv, hsvChannels)
        hsvChannels.forEach { pool.track(it) }

        val satBoosted = pool.newMat()
        hsvChannels[1].convertTo(satBoosted, CvType.CV_8UC1, 1.48, 0.0)
        val mergedHsv = pool.newMat()
        Core.merge(listOf(hsvChannels[0], satBoosted, hsvChannels[2]), mergedHsv)

        val outBgr = pool.newMat()
        Imgproc.cvtColor(mergedHsv, outBgr, Imgproc.COLOR_HSV2BGR)
        return applyUnsharpMask(outBgr, pool, baseSigma = 1.1, amount = 0.50)
    }

    private fun applyBrightnessContrast(
        input: Mat,
        brightness: Float,
        contrast: Float,
        pool: MatPool,
    ): Mat {
        val clampedContrast = contrast.coerceIn(0.5f, 2.0f).toDouble()
        val beta = FilterMath.computeMidpointContrastBeta(brightness, contrast)
        if (clampedContrast == 1.0 && beta == 0.0) return input

        val out = pool.newMat()
        input.convertTo(out, -1, clampedContrast, beta)
        return out
    }
}
