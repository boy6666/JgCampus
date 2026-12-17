package com.jgcampus.data.model

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 嘉庚作息表（教务部《上课时间表》 jwb.xujc.com/2020/1006/c5996a124191/page.htm）。
 * 节次编号沿用教务课表行序：1-4、午1(51)、午2(52)、5-8、9-11；第 11 节官方页面无，按 10 分钟
 * 间隔推算 21:20-22:05（待核实）。列表顺序 = 课表网格行序（解析器按行号定位）。
 */
class SectionTimeTest {

    @Test
    fun `节次编号覆盖嘉庚行序`() {
        val expected = listOf(1, 2, 3, 4, 51, 52, 5, 6, 7, 8, 9, 10, 11)
        assertEquals(expected, kDefaultSectionTimes.map { it.section })
    }

    @Test
    fun `全天时间单调递增且不重叠`() {
        fun minute(t: String) = t.split(":").let { it[0].toInt() * 60 + it[1].toInt() }
        val times = kDefaultSectionTimes.map { minute(it.start) to minute(it.end) }
        assertTrue(times.all { (s, e) -> s < e }, "每节开始小于结束")
        for (i in 0 until times.size - 1) {
            assertTrue(
                times[i + 1].first > times[i].second,
                "第 ${i + 1} 行与下一行时间重叠：${kDefaultSectionTimes[i]} / ${kDefaultSectionTimes[i + 1]}",
            )
        }
    }

    @Test
    fun `午段衔接正确`() {
        val bySection = kDefaultSectionTimes.associateBy { it.section }
        assertEquals("12:30", bySection[51]?.start)
        assertEquals("13:15", bySection[51]?.end)
        assertEquals("13:25", bySection[52]?.start)
        assertEquals("14:10", bySection[52]?.end)
        assertEquals("11:40", bySection[4]?.end)
        assertEquals("14:30", bySection[5]?.start)
    }

    @Test
    fun `首尾节次为官方时间`() {
        val bySection = kDefaultSectionTimes.associateBy { it.section }
        assertEquals("08:00", bySection[1]?.start)
        assertEquals("08:45", bySection[1]?.end)
        assertEquals("20:25", bySection[10]?.start)
        assertEquals("21:10", bySection[10]?.end)
        assertEquals("21:20", bySection[11]?.start) // 推算值，待核实
    }

    @Test
    fun `节次标签 - 午间显示午1午2`() {
        assertEquals("午1", sectionLabel(51))
        assertEquals("午2", sectionLabel(52))
        assertEquals("5", sectionLabel(5))
        assertEquals("11", sectionLabel(11))
    }
}
