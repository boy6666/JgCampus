package com.jgcampus.data.model

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 课表缓存往返测试（课表漂移修复，PRD §2.11 排查中发现）：
 * 抓取路径经 sectionToGridRow 把语义节次（5-6节=14:30）转成网格行号（7-8），
 * 缓存必须持久化转换结果；老缓存无 rows 键时按同一映射从 jc 文本重推。
 */
class CourseRoundTripTest {

    private fun course(sections: List<Int>, rawTime: String) = Course(
        name = "课程", teacher = "", location = "", campus = "", className = "",
        dayOfWeek = 1, sections = sections, weeks = listOf(1), weeksText = "1-16周",
        credit = 0.0, type = "", rawTime = rawTime,
    )

    @Test
    fun `round trip preserves converted grid rows`() {
        // 下午 5-6 节（14:30）语义 → 行 7-8；往返后不得退回 [5,6]（午1-午2）
        val c = course(sections = listOf(7, 8), rawTime = "5-6节")
        val back = Course.fromJson(c.toJson())
        assertEquals(listOf(7, 8), back.sections)
    }

    @Test
    fun `legacy cache without rows re-derives rows via mapping`() {
        // 老缓存只有 jc 文本：按抓取路径同一映射重推
        val legacy = JSONObject()
            .put("kcmc", "课程")
            .put("xqj", "1")
            .put("jc", "5-6节")
            .put("zcd", "1-16周")
        assertEquals(listOf(7, 8), Course.fromJson(legacy).sections)
    }

    @Test
    fun `legacy noon text maps to lunch rows`() {
        val legacy = JSONObject()
            .put("kcmc", "课程")
            .put("xqj", "1")
            .put("jc", "午1-午2节")
            .put("zcd", "1-16周")
        assertEquals(listOf(5, 6), Course.fromJson(legacy).sections)
    }

    @Test
    fun `legacy numeric noon code stays consistent with fetch path`() {
        // "51-52节" 沿用当前抓取路径语义（51=午1）——缓存回读与同步后显示必须一致
        val legacy = JSONObject()
            .put("kcmc", "课程")
            .put("xqj", "1")
            .put("jc", "51-52节")
            .put("zcd", "1-16周")
        assertEquals(listOf(5, 6), Course.fromJson(legacy).sections)
    }

    @Test
    fun `morning sections are identity mapped`() {
        val c = course(sections = listOf(1, 2), rawTime = "1-2节")
        assertEquals(listOf(1, 2), Course.fromJson(c.toJson()).sections)
    }

    @Test
    fun `evening semantic maps down two rows`() {
        // 第 9-10 节（19:30 晚一晚二）语义 → 行 11-12
        val legacy = JSONObject()
            .put("kcmc", "课程")
            .put("xqj", "3")
            .put("jc", "9-10节")
            .put("zcd", "1-16周")
        assertEquals(listOf(11, 12), Course.fromJson(legacy).sections)
    }
}
