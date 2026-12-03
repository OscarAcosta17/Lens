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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.oscar.lens.core.vision.QuadGeometry
import com.oscar.lens.domain.model.NormalizedPoint
import com.oscar.lens.domain.model.QuadPoints
import com.oscar.lens.ui.theme.LensColors
import kotlin.math.hypot

private enum class CornerHandle {
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_RIGHT,
    BOTTOM_LEFT,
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
    val displayBitmap = remember(bitmap, normalizedRotation) {
        rotateBitmapForDisplay(bitmap, normalizedRotation)
    }
    val displayQuad = remember(quad, normalizedRotation) {
        QuadGeometry.rotateQuadForDisplay(quad, normalizedRotation)
    }

    val currentQuad by rememberUpdatedState(quad)
    val currentDisplayQuad by rememberUpdatedState(displayQuad)
    val currentRotation by rememberUpdatedState(normalizedRotation)
    var activeHandle by remember { mutableStateOf<CornerHandle?>(null) }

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

        val hitRadiusPx = with(density) { 44.dp.toPx() }

        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                bitmap = displayBitmap.asImageBitmap(),
                contentDescription = "Documento original para recorte",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(fittedRect, normalizedRotation) {
                        detectDragGestures(
                            onDragStart = { startOffset ->
                                val dq = currentDisplayQuad
                                val corners = mapOf(
                                    CornerHandle.TOP_LEFT to dq.topLeft.toScreen(fittedRect),
                                    CornerHandle.TOP_RIGHT to dq.topRight.toScreen(fittedRect),
                                    CornerHandle.BOTTOM_RIGHT to dq.bottomRight.toScreen(fittedRect),
                                    CornerHandle.BOTTOM_LEFT to dq.bottomLeft.toScreen(fittedRect),
                                )
                                val nearest = corners.minByOrNull { (_, pt) ->
                                    hypot(pt.x - startOffset.x, pt.y - startOffset.y)
                                }
                                activeHandle = if (nearest != null &&
                                    hypot(nearest.value.x - startOffset.x, nearest.value.y - startOffset.y) <= hitRadiusPx
                                ) {
                                    nearest.key
                                } else {
                                    null
                                }
                            },
                            onDragEnd = { activeHandle = null },
                            onDragCancel = { activeHandle = null },
                            onDrag = { change, dragAmount ->
                                val handle = activeHandle ?: return@detectDragGestures
                                change.consume()
                                val q = currentQuad
                                val dq = currentDisplayQuad
                                val dx = dragAmount.x / fittedRect.width.coerceAtLeast(1f)
                                val dy = dragAmount.y / fittedRect.height.coerceAtLeast(1f)

                                val oldDisplayPoint = when (handle) {
                                    CornerHandle.TOP_LEFT -> dq.topLeft
                                    CornerHandle.TOP_RIGHT -> dq.topRight
                                    CornerHandle.BOTTOM_RIGHT -> dq.bottomRight
                                    CornerHandle.BOTTOM_LEFT -> dq.bottomLeft
                                }
                                val newDisplayPoint = NormalizedPoint(
                                    x = (oldDisplayPoint.x + dx).coerceIn(0f, 1f),
                                    y = (oldDisplayPoint.y + dy).coerceIn(0f, 1f),
                                )
                                val newOrigPoint = QuadGeometry.unrotatePoint(newDisplayPoint, currentRotation)

                                val updated = when (handle) {
                                    CornerHandle.TOP_LEFT -> q.copy(topLeft = newOrigPoint)
                                    CornerHandle.TOP_RIGHT -> q.copy(topRight = newOrigPoint)
                                    CornerHandle.BOTTOM_RIGHT -> q.copy(bottomRight = newOrigPoint)
                                    CornerHandle.BOTTOM_LEFT -> q.copy(bottomLeft = newOrigPoint)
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
                drawPath(path, color = LensColors.CropHandle.copy(alpha = 0.16f))
                drawPath(path, color = LensColors.CropHandle, style = Stroke(width = 2.5.dp.toPx()))

                listOf(tl, tr, br, bl).forEach { center ->
                    drawCircle(
                        color = LensColors.CropHandle,
                        radius = 12.dp.toPx(),
                        center = center,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 5.dp.toPx(),
                        center = center,
                    )
                }
            }

            // 2.5x Magnifier Loupe in opposite top corner while dragging
            val dragging = activeHandle
            if (dragging != null) {
                val normalizedFocus = when (dragging) {
                    CornerHandle.TOP_LEFT -> displayQuad.topLeft
                    CornerHandle.TOP_RIGHT -> displayQuad.topRight
                    CornerHandle.BOTTOM_RIGHT -> displayQuad.bottomRight
                    CornerHandle.BOTTOM_LEFT -> displayQuad.bottomLeft
                }
                val loupeOnRight = normalizedFocus.x < 0.5f
                val loupeSize = 128.dp
                val loupePadding = 16.dp

                Box(
                    modifier = Modifier
                        .align(if (loupeOnRight) Alignment.TopEnd else Alignment.TopStart)
                        .padding(loupePadding)
                        .size(loupeSize)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(2.5.dp, LensColors.CropHandle, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    val zoom = 2.5f
                    val loupePx = with(density) { loupeSize.toPx() }
                    val offsetX = (0.5f - normalizedFocus.x) * fittedRect.width * zoom
                    val offsetY = (0.5f - normalizedFocus.y) * fittedRect.height * zoom

                    Image(
                        bitmap = displayBitmap.asImageBitmap(),
                        contentDescription = "Lupa de precisión",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(with(density) { fittedRect.width.toDp() }, with(density) { fittedRect.height.toDp() })
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = offsetX
                                translationY = offsetY
                            },
                    )

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val arm = loupePx * 0.2f
                        drawLine(LensColors.CropHandle, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), strokeWidth = 1.5.dp.toPx())
                        drawLine(LensColors.CropHandle, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), strokeWidth = 1.5.dp.toPx())
                        drawCircle(LensColors.CropHandle, radius = 3.dp.toPx(), center = c)
                    }
                }
            }
        }
    }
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
