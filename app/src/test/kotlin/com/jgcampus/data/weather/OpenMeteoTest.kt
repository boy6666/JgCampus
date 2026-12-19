package com.jgcampus.data.weather

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Open-Meteo 天气解析（规格 v1.1 Task 7.3，PRD §2.15）：
 * 厦门坐标、无 key 免费 API；只取当前温度/天气码 + 今日最高最低/最大降水概率；
 * 失败与缺字段一律静默（返回 null / 安全降级）；缓存低频 6 小时。
 */
class OpenMeteoTest {

    private val sampleJson = """
    {
      "current": {"temperature_2m": 12.3, "apparent_temperature": 11.0, "weather_code": 61},
      "daily": {
        "temperature_2m_max": [15.2],
        "temperature_2m_min": [9.1],
        "precipitation_probability_max": [60]
      }
    }
    """.trimIndent()

    @Test
    fun `完整响应 - 解析温度天气码与降水概率`() {
        val w = OpenMeteoParser.parse(sampleJson)!!
        assertEquals(12.3, w.temp!!)
        assertEquals(61, w.code)
        assertEquals(60, w.precipProbMax)
        assertEquals(15.2, w.tempMax!!)
        assertEquals(9.1, w.tempMin!!)
        assertTrue(w.desc.contains("雨"), "code 61 应映射为雨系描述：${w.desc}")
    }

    @Test
    fun `缺字段安全 - daily 缺失不炸`() {
        val w = OpenMeteoParser.parse("""{"current": {"temperature_2m": 20.0, "weather_code": 0}}""")
        assertEquals(20.0, w!!.temp)
        assertEquals("晴", w.desc)
        assertNull(w.precipProbMax)
    }

    @Test
    fun `损坏输入 - 返回 null 不抛异常`() {
        assertNull(OpenMeteoParser.parse("not json"))
        assertNull(OpenMeteoParser.parse("{}"))
        assertNull(OpenMeteoParser.parse(""))
    }

    @Test
    fun `WMO 码表 - 常见档位中文`() {
        assertEquals("晴", WeatherCodes.desc(0))
        assertEquals("多云", WeatherCodes.desc(2))
        assertEquals("雾", WeatherCodes.desc(45))
        assertTrue(WeatherCodes.desc(80).contains("阵雨"), WeatherCodes.desc(80))
        assertTrue(WeatherCodes.desc(95).contains("雷"), WeatherCodes.desc(95))
        assertTrue(WeatherCodes.desc(71).contains("雪"), WeatherCodes.desc(71))
        assertEquals("未知天气", WeatherCodes.desc(999))
    }

    @Test
    fun `带伞提示 - 降水概率过半提醒`() {
        assertTrue(WeatherNow(umbrellaHint = false).hint.isEmpty())
        assertTrue(WeatherNow(precipProbMax = 60, umbrellaHint = true).hint.contains("伞"))
    }

    @Test
    fun `缓存往返 - 带时间戳无损`() {
        val w = OpenMeteoParser.parse(sampleJson)!!
        val at = 1_766_000_000_000L
        val restored = WeatherCacheCodec.fromJson(WeatherCacheCodec.toJson(w, at))
        assertEquals(w, restored?.first)
        assertEquals(at, restored?.second)
    }

    @Test
    fun `缓存新鲜度 - 6小时内新鲜 过期即失效`() {
        val now = 1_766_000_000_000L
        assertTrue(WeatherCacheCodec.isFresh(now, now))
        assertTrue(!WeatherCacheCodec.isFresh(now - 7 * 3600 * 1000L, now))
    }
}
