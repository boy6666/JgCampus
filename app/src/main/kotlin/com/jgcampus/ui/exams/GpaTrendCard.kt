/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.exams

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.core.logic.GpaPoint
import com.jgcampus.data.model.GpaTrend
import com.jgcampus.ui.glass.PageGlassCard

/**
 * 成绩页绩点走势卡（规格 Task 7.2，PRD §2.5 走势规划）：
 * 逐学期 GPA 折线 + 总 GPA/已计学分摘要。绩点缺失的学期为断点不画
 * （不代表 GPA 为 0）；整条无数据时占位。
 */
@Composable
internal fun GpaTrendCard(trend: GpaTrend?) {
    val scheme = MaterialTheme.colorScheme
    val valid = trend?.points?.filter { it.gpa != null }.orEmpty()
    PageGlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Text(
                "绩点走势",
                style = androidx.compose.ui.text.TextStyle(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                ),
                color = scheme.onSurface,
            )
            Spacer(Modifier.height(10.dp))
            if (valid.isEmpty()) {
                Text(
                    "暂无绩点数据",
                    fontSize = 13.sp,
                    color = scheme.onSurfaceVariant,
                )
            } else {
                val totalGpa = trend!!.totalGpa
                if (totalGpa != null) {
                    Text(
                        "总 GPA %.2f · 已计学分 %.1f".format(totalGpa, trend.totalCredits),
                        fontSize = 13.sp,
                        color = scheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                GpaTrendChart(valid, lineColor = scheme.primary, labelColor = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GpaTrendChart(points: List<GpaPoint>, lineColor: Color, labelColor: Color) {
    val labelPaint = remember {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    Canvas(Modifier.fillMaxWidth().height(150.dp)) {
        val n = points.size
        val inset = 30.dp.toPx()
        val labelArea = 16.dp.toPx()
        val topPad = 16.dp.toPx()
        val axisY = size.height - labelArea
        val gpas = points.map { it.gpa!! }
        var lo = (gpas.min() - 0.5).coerceAtLeast(0.0)
        var hi = (gpas.max() + 0.5).coerceAtMost(5.0)
        if (hi - lo < 0.5) {
            val mid = (hi + lo) / 2.0
            lo = (mid - 0.25).coerceAtLeast(0.0)
            hi = mid + 0.25
        }
        fun yOf(g: Double): Float =
            (axisY - ((g - lo) / (hi - lo)) * (axisY - topPad)).toFloat()

        val xs = if (n == 1) {
            listOf(size.width / 2f)
        } else {
            List(n) { i -> (inset + i * (size.width - 2 * inset) / (n - 1)).toFloat() }
        }

        if (n > 1) {
            val path = Path()
            xs.forEachIndexed { i, x ->
                val y = yOf(gpas[i])
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, color = lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }

        points.forEachIndexed { i, p ->
            val x = xs[i]
            val y = yOf(gpas[i])
            drawCircle(color = lineColor, radius = 3.dp.toPx(), center = Offset(x, y))
        }

        labelPaint.color = labelColor.toArgb()
        points.forEachIndexed { i, p ->
            // 点上方标 GPA 数值，底部标学期（tmId 压缩为「25-1」样式）
            labelPaint.textSize = 10.sp.toPx()
            drawContext.canvas.nativeCanvas.drawText(
                "%.2f".format(p.gpa!!),
                xs[i],
                (yOf(gpas[i]) - 8.dp.toPx()).coerceAtLeast(8.dp.toPx()),
                labelPaint,
            )
            labelPaint.textSize = 9.sp.toPx()
            val tmId = p.label
            val termLabel = if (tmId.length >= 5) {
                "${tmId.take(4).drop(2)}-${tmId.drop(4)}"
            } else {
                tmId
            }
            drawContext.canvas.nativeCanvas.drawText(termLabel, xs[i], size.height - 2.dp.toPx(), labelPaint)
        }
    }
}
