package com.workspace.scanner.ui.components

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Shows [bitmap] (fitted) with four draggable corner handles. Corners are normalised (0..1) in the order
 * TL, TR, BR, BL. [onChange] fires when a drag ends; replacing [corners] from outside (auto-detect) resets the handles.
 */
@Composable
fun CropOverlay(bitmap: Bitmap, corners: List<PointF>, onChange: (List<PointF>) -> Unit, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    var current by remember(corners) { mutableStateOf(corners) }
    val accent = MaterialTheme.colorScheme.primary

    BoxWithConstraints(modifier) {
        val boxW = constraints.maxWidth.toFloat()
        val boxH = constraints.maxHeight.toFloat()
        val scale = min(boxW / bitmap.width, boxH / bitmap.height)
        val dw = bitmap.width * scale
        val dh = bitmap.height * scale
        val ox = (boxW - dw) / 2f
        val oy = (boxH - dh) / 2f

        Canvas(
            Modifier.fillMaxSize().pointerInput(bitmap, boxW, boxH) {
                var active = -1
                val grabRadius = 72.dp.toPx()
                detectDragGestures(
                    onDragStart = { start ->
                        val dist = current.map { hypot(ox + it.x * dw - start.x, oy + it.y * dh - start.y) }
                        val nearest = dist.indices.minByOrNull { dist[it] } ?: -1
                        active = if (nearest >= 0 && dist[nearest] <= grabRadius) nearest else -1
                    },
                    onDrag = { change, drag ->
                        change.consume()
                        if (active >= 0) {
                            val list = current.toMutableList()
                            val p = list[active]
                            list[active] = PointF((p.x + drag.x / dw).coerceIn(0f, 1f), (p.y + drag.y / dh).coerceIn(0f, 1f))
                            current = list
                        }
                    },
                    onDragEnd = { active = -1; onChange(current) },
                    onDragCancel = { active = -1 },
                )
            },
        ) {
            drawImage(
                image,
                dstOffset = IntOffset(ox.roundToInt(), oy.roundToInt()),
                dstSize = IntSize(dw.roundToInt(), dh.roundToInt()),
            )
            val pts = current.map { Offset(ox + it.x * dw, oy + it.y * dh) }
            val path = Path().apply {
                moveTo(pts[0].x, pts[0].y)
                for (i in 1..3) lineTo(pts[i].x, pts[i].y)
                close()
            }
            drawPath(path, accent.copy(alpha = 0.18f))
            drawPath(path, accent, style = Stroke(width = 3.dp.toPx()))
            pts.forEach {
                drawCircle(Color.White, radius = 13.dp.toPx(), center = it)
                drawCircle(accent, radius = 10.dp.toPx(), center = it)
            }
        }
    }
}
