package com.fishbot.ui.release

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fishbot.data.ChartPoint
import kotlin.math.max
import kotlin.math.roundToInt

/** Geometri kurva grafik garis: kubik dengan tangen datar di tiap titik. */
object ChartMath {
    data class Cubic(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val x: Float,
        val y: Float,
    )

    fun normalize(values: List<Int>, left: Float, width: Float, top: Float, bottom: Float): List<Offset> {
        if (values.isEmpty()) return emptyList()
        val maxValue = max(1, values.maxOrNull() ?: 1)
        val step = width / values.size
        return values.mapIndexed { index, value ->
            val x = left + index * step + step / 2f
            val y = bottom - (value.toFloat() / maxValue) * (bottom - top)
            Offset(x, y)
        }
    }

    /**
     * Segmen kubik antar titik berurutan. Titik kontrol berada di x tengah
     * (cx) dengan y dari titik asal/tujuan, sehingga tangen di tiap titik datar
     * dan kurva tidak pernah melewati (overshoot) nilai titik.
     */
    fun segments(points: List<Offset>): List<Cubic> {
        if (points.size < 2) return emptyList()
        return (1 until points.size).map { i ->
            val a = points[i - 1]
            val b = points[i]
            val cx = (a.x + b.x) / 2f
            Cubic(cx, a.y, cx, b.y, b.x, b.y)
        }
    }
}

private val Silver = Color(0xFFECECF1)
private val GridColor = Color(0xFF2B2B31)
private val Dim = Color(0xFF9A9AA6)
private val Ink = Color(0xFFF2F2F5)

@Composable
fun StatsLineChart(
    points: List<ChartPoint>,
    average: Float,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val values = points.map { it.value }
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(170.dp),
    ) {
        val h = size.height
        val w = size.width
        val baseY = h * 140f / 170f
        val topY = baseY - h * 108f / 170f
        val labelY = h * 166f / 170f
        val left = 6.dp.toPx()

        // Grid horizontal putus-putus, penuh dari tepi kiri ke kanan.
        val grid = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))
        listOf(30f, 70f, 110f, 140f).forEach { gy ->
            val y = h * gy / 170f
            drawLine(
                color = GridColor,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = grid,
            )
        }

        if (values.isEmpty()) return@Canvas
        val pts = ChartMath.normalize(values, left, w - left * 2f, topY, baseY)
        val segments = ChartMath.segments(pts)

        fun linePath(): Path {
            val path = Path()
            pts.firstOrNull()?.let { path.moveTo(it.x, it.y) }
            for (seg in segments) {
                path.cubicTo(seg.x1, seg.y1, seg.x2, seg.y2, seg.x, seg.y)
            }
            return path
        }

        // Area di bawah kurva: gradasi perak 28% -> 0%, tanpa garis tepi.
        val line = linePath()
        val area = Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (seg in segments) {
                cubicTo(seg.x1, seg.y1, seg.x2, seg.y2, seg.x, seg.y)
            }
            lineTo(pts.last().x, baseY)
            lineTo(pts.first().x, baseY)
            close()
        }
        drawPath(
            path = area,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0x47ECECF1), Color(0x00ECECF1)),
                startY = topY,
                endY = baseY,
            ),
        )

        // Garis rata-rata putus-putus + label.
        val maxValue = max(1, values.maxOrNull() ?: 1)
        val avgY = baseY - (average / maxValue).coerceIn(0f, 1f) * (baseY - topY)
        drawLine(
            color = Dim,
            start = Offset(0f, avgY),
            end = Offset(w, avgY),
            strokeWidth = 1.2.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())),
        )
        val avgLabel = "rata-rata ${average.roundToInt()}"
        val avgLayout = measurer.measure(
            text = avgLabel,
            style = TextStyle(
                fontFamily = Nunito,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 10.sp,
                color = Ink,
            ),
        )
        drawText(
            textLayoutResult = avgLayout,
            topLeft = Offset(2.dp.toPx(), (avgY - 4.dp.toPx() - avgLayout.size.height).coerceAtLeast(0f)),
        )

        // Kurva utama perak, ujung membulat.
        drawPath(
            path = line,
            color = Silver,
            style = Stroke(
                width = 3.5.dp.toPx(),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )

        // Titik data bulat, tanpa tepi.
        val radius = if (points.size > 8) 4.dp.toPx() else 6.dp.toPx()
        pts.forEach { p ->
            drawCircle(color = Silver, radius = radius, center = p)
        }

        // Label sumbu X tepat di bawah tiap titik.
        val labelStyle = TextStyle(
            fontFamily = Nunito,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            color = Dim,
        )
        points.forEachIndexed { index, point ->
            val layout = measurer.measure(text = point.label, style = labelStyle)
            val x = (pts[index].x - layout.size.width / 2f).coerceIn(0f, w - layout.size.width)
            drawText(
                textLayoutResult = layout,
                topLeft = Offset(x, labelY - layout.size.height / 2f),
            )
        }
    }
}
