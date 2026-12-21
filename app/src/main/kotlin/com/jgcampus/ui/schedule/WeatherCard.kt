/* Copyright (c) 2026 JgCampus（嘉庚校园） */

package com.jgcampus.ui.schedule

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jgcampus.JgApplication
import com.jgcampus.data.weather.OpenMeteoClient
import com.jgcampus.data.weather.WeatherCacheCodec
import com.jgcampus.ui.glass.PageGlassCard
import java.time.LocalDate

/**
 * 课表页顶部天气卡（PRD §2.15）：当前温度/天气 + 今日高低温 + 降水概率与带伞提示。
 * 数据走 Open-Meteo（厦门坐标，无 key）；缓存 6h 内直接展示，过期后台静默刷新；
 * 无缓存且请求失败 → 不显示整卡（PRD「失败静默」边界）。
 */
@Composable
fun WeatherCard() {
    val scheme = MaterialTheme.colorScheme
    val ctx = LocalContext.current
    val app = JgApplication.deps(ctx)

    var now by remember { mutableStateOf<com.jgcampus.data.weather.WeatherNow?>(null) }

    LaunchedEffect(Unit) {
        val cached = runCatching { app.store.loadWeatherCache() }.getOrNull()
        if (cached != null) now = cached.first
        val fresh = cached != null && WeatherCacheCodec.isFresh(cached.second, System.currentTimeMillis())
        if (fresh) return@LaunchedEffect
        // 过期/无缓存：后台静默刷新（失败保持现状或整卡不显示）
        val fetched = runCatching { OpenMeteoClient().fetch() }.getOrNull() ?: return@LaunchedEffect
        now = fetched
        runCatching { app.store.saveWeatherCache(fetched, System.currentTimeMillis()) }
    }

    val w = now ?: return
    PageGlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${w.temp?.toInt()?.toString() ?: "--"}°",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurface,
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        w.desc,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                    )
                    Text(
                        buildString {
                            if (w.tempMax != null && w.tempMin != null) {
                                append("${w.tempMax!!.toInt()}° / ${w.tempMin!!.toInt()}°")
                            }
                            if (w.precipProbMax != null) {
                                if (isNotEmpty()) append(" · ")
                                append("降水 ${w.precipProbMax}%")
                            }
                            append("  ·  ${LocalDate.now().monthValue} 月 ${LocalDate.now().dayOfMonth} 日")
                        },
                        fontSize = 12.sp,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (w.hint.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(w.hint, fontSize = 12.sp, color = scheme.tertiary)
            }
        }
    }
}
