package app.geluidsbibliotheek.ui.sound

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.geluidsbibliotheek.domain.TrimMath
import kotlin.math.abs

private enum class Handle { START, END }

/**
 * Waveform with two handles for trimming. Positions are milliseconds in the original file.
 * [onChange] is called while a handle is dragged; [onCommit] when the drag ends.
 */
@Composable
fun WaveformEditor(
    peaks: FloatArray,
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    playheadMs: Long?,
    onChange: (Long, Long) -> Unit,
    onCommit: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var grabbed by remember { mutableStateOf<Handle?>(null) }
    // The drag callbacks read the latest values, not the ones from when the gesture started.
    val currentStart by rememberUpdatedState(startMs)
    val currentEnd by rememberUpdatedState(endMs)
    val duration by rememberUpdatedState(durationMs)
    val density = LocalDensity.current
    val handleWidth = with(density) { 4.dp.toPx() }

    fun toX(ms: Long): Float =
        if (duration <= 0L) 0f else (ms.toFloat() / duration) * widthPx

    fun toMs(x: Float): Long =
        if (widthPx <= 0f) 0L else ((x.coerceIn(0f, widthPx) / widthPx) * duration).toLong()

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .semantics { contentDescription = description }
            .pointerInput(durationMs) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val toStart = abs(offset.x - toX(currentStart))
                        val toEnd = abs(offset.x - toX(currentEnd))
                        grabbed = if (toStart <= toEnd) Handle.START else Handle.END
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        val ms = toMs(change.position.x)
                        when (grabbed) {
                            Handle.START -> onChange(TrimMath.clampStart(ms, currentEnd), currentEnd)
                            Handle.END -> onChange(currentStart, TrimMath.clampEnd(ms, currentStart, duration))
                            null -> Unit
                        }
                    },
                    onDragEnd = {
                        grabbed = null
                        onCommit()
                    },
                    onDragCancel = {
                        grabbed = null
                        onCommit()
                    },
                )
            },
    ) {
        drawWaveform(peaks, startMs, endMs, ::toX, handleWidth)
        playheadMs?.let { ms ->
            val x = toX(ms)
            drawLine(
                color = Color.White,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = handleWidth / 2,
            )
        }
    }
}

private fun DrawScope.drawWaveform(
    peaks: FloatArray,
    startMs: Long,
    endMs: Long,
    toX: (Long) -> Float,
    handleWidth: Float,
) {
    // Selected part in strong grey, the cut-off parts faint; works on light and dark.
    val inside = Color(0xFF8A8A92)
    val outside = Color(0xFF8A8A92).copy(alpha = 0.35f)
    val barCount = peaks.size
    if (barCount > 0) {
        val slot = size.width / barCount
        val barWidth = (slot * 0.6f).coerceAtLeast(1f)
        val midY = size.height / 2f
        peaks.forEachIndexed { index, peak ->
            val x = index * slot + (slot - barWidth) / 2f
            val center = (index + 0.5f) * slot
            val isInside = center >= toX(startMs) && center <= toX(endMs)
            val height = (peak.coerceIn(0.02f, 1f)) * size.height * 0.9f
            drawRect(
                color = if (isInside) inside else outside,
                topLeft = Offset(x, midY - height / 2f),
                size = Size(barWidth, height),
            )
        }
    }
    // Handles: a thick line and a small cap, drawn in the accent colour.
    listOf(toX(startMs), toX(endMs)).forEach { x ->
        drawRect(
            color = inside,
            topLeft = Offset(x - handleWidth / 2f, 0f),
            size = Size(handleWidth, size.height),
        )
    }
}
