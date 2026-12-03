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
        const val PREVIEW_MAX_EDGE = 1280
        const val FINAL_MAX_EDGE = 2400
        const val THUMB_MAX_EDGE = 480
    }

    fun renderPage(
        originalPath: String,
        recipe: EditRecipe,
        maxLongEdge: Int = FINAL_MAX_EDGE,
    ): Bitmap {
        val srcBitmap = BitmapDecoder.decodeSampledWithExif(originalPath, maxLongEdge)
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

    private fun applyMagicColor(bgr: Mat, pool: MatPool): Mat {
        val lab = pool.newMat()
        Imgproc.cvtColor(bgr, lab, Imgproc.COLOR_BGR2Lab)
        val channels = ArrayList<Mat>(3)
        Core.split(lab, channels)
        channels.forEach { pool.track(it) }

        val clahe = Imgproc.createCLAHE(2.4, Size(8.0, 8.0))
        val enhancedL = pool.newMat()
        clahe.apply(channels[0], enhancedL)

        // Brighten paper whites slightly while keeping ink contrast
        val normalizedL = pool.newMat()
        enhancedL.convertTo(normalizedL, CvType.CV_8UC1, 1.12, 8.0)

        val mergedLab = pool.newMat()
        Core.merge(listOf(normalizedL, channels[1], channels[2]), mergedLab)

        val outBgr = pool.newMat()
        Imgproc.cvtColor(mergedLab, outBgr, Imgproc.COLOR_Lab2BGR)

        // Mild unsharp mask for crisp text
        val blurred = pool.newMat()
        Imgproc.GaussianBlur(outBgr, blurred, Size(0.0, 0.0), 1.5)
        val sharpened = pool.newMat()
        Core.addWeighted(outBgr, 1.35, blurred, -0.35, 0.0, sharpened)
        return sharpened
    }

    private fun applyBwCrisp(bgr: Mat, pool: MatPool): Mat {
        val gray = pool.newMat()
        Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)

        val bg = pool.newMat()
        val blurSize = (max(gray.cols(), gray.rows()) / 24).coerceIn(21, 75) or 1
        Imgproc.GaussianBlur(gray, bg, Size(blurSize.toDouble(), blurSize.toDouble()), 0.0)

        val divided = pool.newMat()
        Core.divide(gray, bg, divided, 255.0)

        val binary = pool.newMat()
        Imgproc.adaptiveThreshold(
            divided,
            binary,
            255.0,
            Imgproc.ADAPTIVE_THRESH_GAUSSIAN_C,
            Imgproc.THRESH_BINARY,
            25,
            10.0,
        )
        return binary
    }

    private fun applyGrayscale(bgr: Mat, pool: MatPool): Mat {
        val gray = pool.newMat()
        Imgproc.cvtColor(bgr, gray, Imgproc.COLOR_BGR2GRAY)
        val clahe = Imgproc.createCLAHE(2.0, Size(8.0, 8.0))
        val out = pool.newMat()
        clahe.apply(gray, out)
        return out
    }

    private fun applyShadowRemoval(bgr: Mat, pool: MatPool): Mat {
        val channels = ArrayList<Mat>(3)
        Core.split(bgr, channels)
        channels.forEach { pool.track(it) }

        val kernel = pool.track(Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(7.0, 7.0)))
        val resultChannels = channels.map { ch ->
            val dilated = pool.newMat()
            Imgproc.dilate(ch, dilated, kernel)
            val bg = pool.newMat()
            Imgproc.medianBlur(dilated, bg, 21)

            val diff = pool.newMat()
            Core.absdiff(ch, bg, diff)
            val inverted = pool.newMat()
            Core.bitwise_not(diff, inverted)

            val norm = pool.newMat()
            Core.normalize(inverted, norm, 0.0, 255.0, Core.NORM_MINMAX, CvType.CV_8UC1)
            norm
        }

        val out = pool.newMat()
        Core.merge(resultChannels, out)
        return out
    }

    private fun applyWhiteboardClean(bgr: Mat, pool: MatPool): Mat {
        val noShadow = applyShadowRemoval(bgr, pool)

        val hsv = pool.newMat()
        Imgproc.cvtColor(noShadow, hsv, Imgproc.COLOR_BGR2HSV)
        val channels = ArrayList<Mat>(3)
        Core.split(hsv, channels)
        channels.forEach { pool.track(it) }

        // Boost marker saturation & slightly brighten background
        val satBoosted = pool.newMat()
        channels[1].convertTo(satBoosted, CvType.CV_8UC1, 1.35, 0.0)
        val valBoosted = pool.newMat()
        channels[2].convertTo(valBoosted, CvType.CV_8UC1, 1.15, 10.0)

        val mergedHsv = pool.newMat()
        Core.merge(listOf(channels[0], satBoosted, valBoosted), mergedHsv)

        val out = pool.newMat()
        Imgproc.cvtColor(mergedHsv, out, Imgproc.COLOR_HSV2BGR)
        return out
    }

    private fun applyBrightnessContrast(
        input: Mat,
        brightness: Float,
        contrast: Float,
        pool: MatPool,
    ): Mat {
        val clampedContrast = contrast.coerceIn(0.5f, 2.0f).toDouble()
        val beta = (brightness.coerceIn(-1f, 1f) * 60f).toDouble()
        if (clampedContrast == 1.0 && beta == 0.0) return input

        val out = pool.newMat()
        input.convertTo(out, -1, clampedContrast, beta)
        return out
    }
}
