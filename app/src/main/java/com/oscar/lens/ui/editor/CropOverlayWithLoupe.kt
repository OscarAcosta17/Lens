package com.oscar.lens.ui.editor

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.oscar.lens.core.vision.QuadEdge
import com.oscar.lens.core.vision.QuadGeometry
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import com.oscar.lens.ui.theme.LensColors
import com.oscar.lens.ui.theme.LocalLensUiConfig
import com.oscar.lens.ui.theme.parseConfigColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.atan2
import kotlin.math.hypot

private enum class CropDragTarget {
    CORNER_TOP_LEFT,
    CORNER_TOP_RIGHT,
    CORNER_BOTTOM_RIGHT,
    CORNER_BOTTOM_LEFT,
    EDGE_TOP,
    EDGE_RIGHT,
    EDGE_BOTTOM,
    EDGE_LEFT,
}

@Composable
fun CropOverlayWithLoupe(
    bitmap: Bitmap,
    quad: QuadPoints,
    rotationDegrees: Int,
    onQuadChange: (QuadPoints) -> Unit,
    modifier: Modifier = Modifier,
) {
    val normalizedRotation = QuadGeometry.normalizeRotation(rotationDegrees)
    var rotatedState by remember(bitmap) { mutableStateOf(bitmap to 0) }
    LaunchedEffect(bitmap, normalizedRotation) {
        if (normalizedRotation == 0) {
            rotatedState = bitmap to 0
        } else {
            val rotated = withContext(Dispatchers.Default) {
                rotateBitmapForDisplay(bitmap, normalizedRotation)
            }
            rotatedState = rotated to normalizedRotation
        }
    }
    val (displayBitmap, appliedRotation) = rotatedState
    val displayImageBitmap = remember(displayBitmap) {
        displayBitmap.asImageBitmap()
    }
    val displayQuad = remember(quad, appliedRotation) {
        QuadGeometry.rotateQuadForDisplay(quad, appliedRotation)
    }

    val currentQuad by rememberUpdatedState(quad)
    val currentDisplayQuad by rememberUpdatedState(displayQuad)
    val currentRotation by rememberUpdatedState(appliedRotation)
    val cameraUi = LocalLensUiConfig.current.camera
    val handleColor = remember(cameraUi.cropHandleHex) {
        parseConfigColor(cameraUi.cropHandleHex, LensColors.CropHandle)
    }
    var activeTarget by remember { mutableStateOf<CropDragTarget?>(null) }

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        val density = LocalDensity.current
        val boxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val boxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val imgAspect = displayBitmap.width.toFloat() / displayBitmap.height.toFloat().coerceAtLeast(1f)
        val boxAspect = boxW / boxH

        val fittedRect = remember(boxW, boxH, imgAspect) {
            if (imgAspect > boxAspect) {
                val w = boxW
                val h = w / imgAspect
                val top = (boxH - h) / 2f
                Rect(0f, top, w, top + h)
            } else {
                val h = boxH
                val w = h * imgAspect
                val left = (boxW - w) / 2f
                Rect(left, 0f, left + w, h)
            }
        }

        val cornerPriorityPx = with(density) { 32.dp.toPx() }
        val edgePriorityPx = with(density) { 36.dp.toPx() }
        val fallbackHitPx = with(density) { 44.dp.toPx() }

        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                bitmap = displayImageBitmap,
                contentDescription = "Documento original para recorte",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(fittedRect, appliedRotation) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val dq = currentDisplayQuad
                                val corners = mapOf(
                                    CropDragTarget.CORNER_TOP_LEFT to dq.topLeft.toScreen(fittedRect),
                                    CropDragTarget.CORNER_TOP_RIGHT to dq.topRight.toScreen(fittedRect),
                                    CropDragTarget.CORNER_BOTTOM_RIGHT to dq.bottomRight.toScreen(fittedRect),
                                    CropDragTarget.CORNER_BOTTOM_LEFT to dq.bottomLeft.toScreen(fittedRect),
                                )
                                val edges = mapOf(
                                    CropDragTarget.EDGE_TOP to edgeMidpoint(dq.topLeft, dq.topRight).toScreen(fittedRect),
                                    CropDragTarget.EDGE_RIGHT to edgeMidpoint(dq.topRight, dq.bottomRight).toScreen(fittedRect),
                                    CropDragTarget.EDGE_BOTTOM to edgeMidpoint(dq.bottomRight, dq.bottomLeft).toScreen(fittedRect),
                                    CropDragTarget.EDGE_LEFT to edgeMidpoint(dq.bottomLeft, dq.topLeft).toScreen(fittedRect),
                                )

                                val nearestCorner = corners.minByOrNull { (_, pt) ->
                                    hypot(pt.x - startOffset.x, pt.y - startOffset.y)
                                }
                                val nearestCornerDist = nearestCorner?.let { (_, pt) ->
                                    hypot(pt.x - startOffset.x, pt.y - startOffset.y)
                                } ?: Float.MAX_VALUE

                                val nearestEdge = edges.minByOrNull { (_, pt) ->
                                    hypot(pt.x - startOffset.x, pt.y - startOffset.y)
                                }
                                val nearestEdgeDist = nearestEdge?.let { (_, pt) ->
                                    hypot(pt.x - startOffset.x, pt.y - startOffset.y)
                                } ?: Float.MAX_VALUE

                                activeTarget = when {
                                    nearestCorner != null && nearestCornerDist <= cornerPriorityPx -> nearestCorner.key
                                    nearestEdge != null && nearestEdgeDist <= edgePriorityPx -> nearestEdge.key
                                    nearestCorner != null && nearestCornerDist <= nearestEdgeDist && nearestCornerDist <= fallbackHitPx ->
                                        nearestCorner.key
                                    nearestEdge != null && nearestEdgeDist <= fallbackHitPx -> nearestEdge.key
                                    else -> null
                                }
                            },
                            onDragEnd = { activeTarget = null },
                            onDragCancel = { activeTarget = null },
                            onDrag = { change, dragAmount ->
                                val target = activeTarget ?: return@detectDragGestures
                                change.consume()
                                val q = currentQuad
                                val dq = currentDisplayQuad
                                val dx = dragAmount.x / fittedRect.width.coerceAtLeast(1f)
                                val dy = dragAmount.y / fittedRect.height.coerceAtLeast(1f)

                                val edge = target.toQuadEdge()
                                if (edge != null) {
                                    val updatedDisplay = QuadGeometry.translateDisplayEdge(
                                        displayQuad = dq,
                                        edge = edge,
                                        dx = dx,
                                        dy = dy,
                                    )
                                    val updatedOrig = QuadGeometry.unrotateQuadFromDisplay(
                                        displayQuad = updatedDisplay,
                                        rotationDegrees = currentRotation,
                                    )
                                    onQuadChange(updatedOrig)
                                    return@detectDragGestures
                                }

                                val oldDisplayPoint = when (target) {
                                    CropDragTarget.CORNER_TOP_LEFT -> dq.topLeft
                                    CropDragTarget.CORNER_TOP_RIGHT -> dq.topRight
                                    CropDragTarget.CORNER_BOTTOM_RIGHT -> dq.bottomRight
                                    CropDragTarget.CORNER_BOTTOM_LEFT -> dq.bottomLeft
                                    else -> return@detectDragGestures
                                }
                                val newDisplayPoint = NormalizedPoint(
                                    x = (oldDisplayPoint.x + dx).coerceIn(0f, 1f),
                                    y = (oldDisplayPoint.y + dy).coerceIn(0f, 1f),
                                )
                                val newOrigPoint = QuadGeometry.unrotatePoint(newDisplayPoint, currentRotation)

                                val updated = when (target) {
                                    CropDragTarget.CORNER_TOP_LEFT -> q.copy(topLeft = newOrigPoint)
                                    CropDragTarget.CORNER_TOP_RIGHT -> q.copy(topRight = newOrigPoint)
                                    CropDragTarget.CORNER_BOTTOM_RIGHT -> q.copy(bottomRight = newOrigPoint)
                                    CropDragTarget.CORNER_BOTTOM_LEFT -> q.copy(bottomLeft = newOrigPoint)
                                    CropDragTarget.EDGE_TOP,
                                    CropDragTarget.EDGE_RIGHT,
                                    CropDragTarget.EDGE_BOTTOM,
                                    CropDragTarget.EDGE_LEFT, -> q
                                }
                                onQuadChange(updated)
                            },
                        )
                    },
            ) {
                val tl = displayQuad.topLeft.toScreen(fittedRect)
                val tr = displayQuad.topRight.toScreen(fittedRect)
                val br = displayQuad.bottomRight.toScreen(fittedRect)
                val bl = displayQuad.bottomLeft.toScreen(fittedRect)

                val path = Path().apply {
                    moveTo(tl.x, tl.y)
                    lineTo(tr.x, tr.y)
                    lineTo(br.x, br.y)
                    lineTo(bl.x, bl.y)
                    close()
                }
                drawPath(path, color = handleColor.copy(alpha = 0.16f))
                drawPath(path, color = handleColor, style = Stroke(width = 2.5.dp.toPx()))

                val minEdgeLengthPx = 32.dp.toPx()
                val edgeSpecs = listOf(
                    Triple(CropDragTarget.EDGE_TOP, tl, tr),
                    Triple(CropDragTarget.EDGE_RIGHT, tr, br),
                    Triple(CropDragTarget.EDGE_BOTTOM, br, bl),
                    Triple(CropDragTarget.EDGE_LEFT, bl, tl),
                )
                edgeSpecs.forEach { (edgeTarget, start, end) ->
                    val lengthPx = hypot(end.x - start.x, end.y - start.y)
                    if (lengthPx >= minEdgeLengthPx) {
                        val isActive = activeTarget == edgeTarget
                        val barLen = if (isActive) 30.dp.toPx() else 26.dp.toPx()
                        val barThick = if (isActive) 9.dp.toPx() else 8.dp.toPx()
                        val mid = Offset((start.x + end.x) * 0.5f, (start.y + end.y) * 0.5f)
                        val angleDeg = Math.toDegrees(
                            atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble()),
                        ).toFloat()
                        val topLeft = Offset(mid.x - barLen * 0.5f, mid.y - barThick * 0.5f)
                        val barSize = Size(barLen, barThick)
                        val radius = CornerRadius(barThick * 0.5f, barThick * 0.5f)

                        rotate(degrees = angleDeg, pivot = mid) {
                            drawRoundRect(
                                color = Color.White,
                                topLeft = topLeft,
                                size = barSize,
                                cornerRadius = radius,
                            )
                            drawRoundRect(
                                color = handleColor,
                                topLeft = topLeft,
                                size = barSize,
                                cornerRadius = radius,
                                style = Stroke(width = 2.2.dp.toPx()),
                            )
                        }
                    }
                }

                val cornerSpecs = listOf(
                    CropDragTarget.CORNER_TOP_LEFT to tl,
                    CropDragTarget.CORNER_TOP_RIGHT to tr,
                    CropDragTarget.CORNER_BOTTOM_RIGHT to br,
                    CropDragTarget.CORNER_BOTTOM_LEFT to bl,
                )
                cornerSpecs.forEach { (cornerTarget, center) ->
                    val isActive = activeTarget == cornerTarget
                    drawCircle(
                        color = handleColor,
                        radius = if (isActive) 14.dp.toPx() else 12.dp.toPx(),
                        center = center,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = if (isActive) 6.dp.toPx() else 5.dp.toPx(),
                        center = center,
                    )
                }
            }

            // 2.5x Magnifier Loupe in an unobstructed corner while dragging
            val dragging = activeTarget
            if (dragging != null) {
                val normalizedFocus = when (dragging) {
                    CropDragTarget.CORNER_TOP_LEFT -> displayQuad.topLeft
                    CropDragTarget.CORNER_TOP_RIGHT -> displayQuad.topRight
                    CropDragTarget.CORNER_BOTTOM_RIGHT -> displayQuad.bottomRight
                    CropDragTarget.CORNER_BOTTOM_LEFT -> displayQuad.bottomLeft
                    CropDragTarget.EDGE_TOP -> edgeMidpoint(displayQuad.topLeft, displayQuad.topRight)
                    CropDragTarget.EDGE_RIGHT -> edgeMidpoint(displayQuad.topRight, displayQuad.bottomRight)
                    CropDragTarget.EDGE_BOTTOM -> edgeMidpoint(displayQuad.bottomRight, displayQuad.bottomLeft)
                    CropDragTarget.EDGE_LEFT -> edgeMidpoint(displayQuad.bottomLeft, displayQuad.topLeft)
                }
                val loupeAlignment = when {
                    normalizedFocus.y < 0.30f && normalizedFocus.x in 0.25f..0.75f -> Alignment.BottomEnd
                    normalizedFocus.x < 0.5f -> Alignment.TopEnd
                    else -> Alignment.TopStart
                }
                val loupeSize = 128.dp
                val loupePadding = 16.dp

                Box(
                    modifier = Modifier
                        .align(loupeAlignment)
                        .padding(loupePadding)
                        .size(loupeSize)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(2.5.dp, handleColor, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val region = QuadGeometry.computeLoupeRegion(
                            focus = normalizedFocus,
                            bitmapWidth = displayBitmap.width,
                            bitmapHeight = displayBitmap.height,
                            fittedWidthPx = fittedRect.width,
                            loupeDiameterPx = size.width,
                            zoom = 2.5f,
                        )
                        if (region != null) {
                            drawImage(
                                image = displayImageBitmap,
                                srcOffset = IntOffset(region.srcX, region.srcY),
                                srcSize = IntSize(region.srcW, region.srcH),
                                dstOffset = IntOffset(region.dstX, region.dstY),
                                dstSize = IntSize(region.dstW, region.dstH),
                            )
                        }

                        val c = Offset(size.width / 2f, size.height / 2f)
                        val arm = size.width * 0.2f
                        val haloColor = Color.Black.copy(alpha = 0.55f)
                        drawLine(haloColor, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), strokeWidth = 3.dp.toPx())
                        drawLine(haloColor, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), strokeWidth = 3.dp.toPx())
                        drawCircle(haloColor, radius = 4.5.dp.toPx(), center = c)

                        drawLine(handleColor, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), strokeWidth = 1.5.dp.toPx())
                        drawLine(handleColor, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), strokeWidth = 1.5.dp.toPx())
                        drawCircle(handleColor, radius = 3.dp.toPx(), center = c)
                    }
                }
            }
        }
    }
}

private fun CropDragTarget.toQuadEdge(): QuadEdge? {
    return when (this) {
        CropDragTarget.EDGE_TOP -> QuadEdge.TOP
        CropDragTarget.EDGE_RIGHT -> QuadEdge.RIGHT
        CropDragTarget.EDGE_BOTTOM -> QuadEdge.BOTTOM
        CropDragTarget.EDGE_LEFT -> QuadEdge.LEFT
        else -> null
    }
}

private fun edgeMidpoint(a: NormalizedPoint, b: NormalizedPoint): NormalizedPoint {
    return NormalizedPoint(
        x = (a.x + b.x) * 0.5f,
        y = (a.y + b.y) * 0.5f,
    )
}

private fun NormalizedPoint.toScreen(rect: Rect): Offset {
    return Offset(
        x = rect.left + x * rect.width,
        y = rect.top + y * rect.height,
    )
}

private fun rotateBitmapForDisplay(bitmap: Bitmap, rotationDegrees: Int): Bitmap {
    val mod = QuadGeometry.normalizeRotation(rotationDegrees)
    if (mod == 0) return bitmap
    val matrix = Matrix().apply { postRotate(mod.toFloat()) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}
