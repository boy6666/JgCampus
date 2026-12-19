package com.jgcampus.data.net

import com.jgcampus.core.net.JwClient
import com.jgcampus.data.model.Semester
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals

/**
 * 课表数据源切换（2026-12-19：Kb 网格页 → Wdkc 列表页）。
 * Wdkc 节次为语义编号（午1=51），网格按行号定位 → 门面层完成 sectionToGridRow 转换。
 */
class JgClientWdkcTest {

    private class StubClient(private val html: String) : JwClient() {
        override fun fetchMyCoursesHtml(tmId: String): String = html
    }

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `fetchSchedule - Wdkc 数据源 + 网格行号映射`() = runBlocking {
        val client = JgClient(StubClient(res("wdkc_sample.html")))
        val result = client.fetchSchedule(Semester("20261"))
        // 21 条排课（5 门课的时间行总数）
        assertEquals(21, result.courses.size, "实际 ${result.courses.size}")
        // 午1-午2（语义 51/52）→ 网格行 5/6
        val noon = result.courses.first { it.sections == listOf(5, 6) }
        assertEquals(1, noon.dayOfWeek)
        assertEquals("理工#201", noon.location)
        assertEquals(listOf(3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16), noon.weeks)
        // 周三 9-10 节 → 网格行 11/12
        val night = result.courses.first { it.dayOfWeek == 3 && it.sections == listOf(11, 12) }
        assertEquals("主楼#106", night.location)
        assertEquals((1..16).toList(), night.weeks)
        // 学生名（Wdkc 欢迎语 = 学号）
        assertEquals("DEMO24006", result.studentName)
        // 名称/班级拆分透传
        val xin = result.courses.first { it.name.contains("示例课程辛") }
        assertEquals("(24软件/24物联网/24光电)(1班)", xin.className)
        assertEquals("辛老师一，辛老师二，辛老师三，辛老师四", xin.teacher)
    }

    @Test
    fun `fetchSchedule - 会话失效仍正确抛出`() = runBlocking {
        val loginPage = "<html><body><form action='index.php?c=Login&a=login'>登录</form></body></html>"
        val client = JgClient(StubClient(loginPage))
        try {
            client.fetchSchedule(Semester("20261"))
            org.junit.Assert.fail("应抛出会话失效异常")
        } catch (e: JgException) {
            assertEquals(true, e.sessionExpired)
        }
    }
}
