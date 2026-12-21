/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.data.weather

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * 天气数据层（PRD §2.15）：Open-Meteo 免费 API（厦门坐标，无 key 无账号）。
 * 只取「当前温度/天气 + 今日最高最低 + 今日最大降水概率」，辅助「要不要带伞去上课」。
 * 边界：不做多日预报堆砌/雷达图；请求低频缓存（6h，[WeatherCacheCodec.isFresh]）。
 */

/** 天气快照；缺字段安全降级为 null。 */
data class WeatherNow(
    val temp: Double? = null,
    val code: Int = 0,
    val desc: String = "",
    val precipProbMax: Int? = null,
    val tempMax: Double? = null,
    val tempMin: Double? = null,
    val umbrellaHint: Boolean = false,
) {
    /** 「要不要带伞」提示：开启判定且今日降水概率过半时提醒。 */
    val hint: String
        get() = if (umbrellaHint && (precipProbMax ?: 0) >= 50) "降水概率 $precipProbMax%，出门记得带伞" else ""
}

/** WMO 4677 天气码 → 中文简述（常用档位）。 */
object WeatherCodes {
    fun desc(code: Int): String = when (code) {
        0 -> "晴"
        1 -> "基本晴"
        2 -> "多云"
        3 -> "阴"
        45, 48 -> "雾"
        51, 53, 55, 56, 57 -> "毛毛雨"
        61 -> "小雨"
        63 -> "中雨"
        65 -> "大雨"
        66, 67 -> "冻雨"
        71, 73, 75, 77 -> "雪"
        80 -> "阵雨"
        81 -> "阵雨"
        82 -> "强阵雨"
        85, 86 -> "阵雪"
        95 -> "雷阵雨"
        96, 99 -> "雷阵雨伴冰雹"
        else -> "未知天气"
    }
}

/** Open-Meteo 响应解析（缺字段/损坏输入一律 null 或安全降级，绝不抛出）。 */
object OpenMeteoParser {

    fun parse(json: String): WeatherNow? {
        if (json.isBlank()) return null
        return runCatching {
            val root = JSONObject(json)
            val cur = root.optJSONObject("current") ?: return null
            val daily = root.optJSONObject("daily")
            val temp = cur.optDouble("temperature_2m", Double.NaN).takeUnless { it.isNaN() }
            val code = cur.optInt("weather_code", 0)
            val probMax = daily?.optJSONArray("precipitation_probability_max")
                ?.optDouble(0, Double.NaN)?.takeUnless { it.isNaN() }?.toInt()
            WeatherNow(
                temp = temp,
                code = code,
                desc = WeatherCodes.desc(code),
                precipProbMax = probMax,
                tempMax = daily?.optJSONArray("temperature_2m_max")
                    ?.optDouble(0, Double.NaN)?.takeUnless { it.isNaN() },
                tempMin = daily?.optJSONArray("temperature_2m_min")
                    ?.optDouble(0, Double.NaN)?.takeUnless { it.isNaN() },
                umbrellaHint = (probMax ?: 0) >= 50,
            )
        }.getOrNull()
    }
}

/** 天气缓存编解码（SettingsStore 持久化用；损坏输入返回 null）。 */
object WeatherCacheCodec {

    fun toJson(w: WeatherNow, fetchedAtEpochMs: Long): String = JSONObject().apply {
        put("temp", w.temp ?: JSONObject.NULL)
        put("code", w.code)
        put("precipProbMax", w.precipProbMax ?: JSONObject.NULL)
        put("tempMax", w.tempMax ?: JSONObject.NULL)
        put("tempMin", w.tempMin ?: JSONObject.NULL)
        put("fetchedAt", fetchedAtEpochMs)
    }.toString()

    fun fromJson(raw: String): Pair<WeatherNow, Long>? = runCatching {
        val o = JSONObject(raw)
        val code = o.optInt("code", 0)
        fun optD(key: String): Double? = o.optDouble(key, Double.NaN).takeUnless { it.isNaN() }
        WeatherNow(
            temp = optD("temp"),
            code = code,
            desc = WeatherCodes.desc(code),
            precipProbMax = o.optInt("precipProbMax", -1).takeIf { it >= 0 },
            tempMax = optD("tempMax"),
            tempMin = optD("tempMin"),
            umbrellaHint = (o.optInt("precipProbMax", -1).takeIf { it >= 0 } ?: 0) >= 50,
        ) to o.optLong("fetchedAt", 0L)
    }.getOrNull()

    /** 缓存新鲜度：6 小时内新鲜（PRD 低频缓存边界）。 */
    fun isFresh(fetchedAtEpochMs: Long, nowEpochMs: Long): Boolean =
        nowEpochMs - fetchedAtEpochMs < 6L * 3600 * 1000
}

/** Open-Meteo 客户端（独立无 cookie 的 OkHttpClient；失败静默返回 null）。 */
class OpenMeteoClient(private val http: OkHttpClient = OkHttpClient()) {

    companion object {
        /** 厦门坐标（嘉庚校区），forecast_days=1 只取今天。 */
        private const val URL = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=24.57&longitude=118.11" +
            "&current=temperature_2m,apparent_temperature,weather_code" +
            "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
            "&forecast_days=1&timezone=Asia%2FShanghai"
    }

    suspend fun fetch(): WeatherNow? = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url(URL)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) JgCampus/1.0")
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.bytes()?.toString(Charsets.UTF_8) ?: return@withContext null
                OpenMeteoParser.parse(body)
            }
        }.getOrNull()
    }
}
