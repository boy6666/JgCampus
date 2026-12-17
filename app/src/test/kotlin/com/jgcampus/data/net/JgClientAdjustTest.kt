package com.jgcampus.data.net

import com.jgcampus.core.net.JwClient
import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * JgClient 调停补课门面（规格 v1.1 Phase 3 / Task 3.1）。
 * JwClient 打桩：子类覆写 fetchAdjustHtml 返回本地样本（core 解析器已有测试，
 * 这里重点验证「门面取数 + 会话失效判定 + 字段透传」）。
 */
class JgClientAdjustTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    /** 有记录样本（2 调停 + 1 补课） */
    private class StubClient(private val html: String) : JwClient() {
        override fun fetchAdjustHtml(): String = html
    }

    @Test
    fun `fetchAdjust - 带记录样本字段透传`() = runBlocking {
        val client = JgClient(StubClient(res("tbk_ui_sample.html")))
        val records = client.fetchAdjust()
        assertEquals(3, records.size, "应解析出 2 条调停 + 1 条补课，实际 ${records.size}")
        val first = records[0]
        assertEquals("调/停课", first.type)
        assertEquals("示例课程甲(24软件)(1班)", first.courseName)
        assertEquals("甲老师", first.teacher)
        assertEquals("第5周", first.weekDesc)
        assertEquals("周三", first.day)
        assertEquals("1-2节", first.section)
        assertEquals("2026-10-14", first.date)
        assertEquals("主楼#101", first.room)
        assertTrue(records.any { it.type == "补课" && it.room == "公教#301" }, "补课行应标记为补课")
    }

    @Test
    fun `fetchAdjust - 没有记录返回空列表`() = runBlocking {
        val emptyHtml = """
            <html><body>
            <select name=tm_id><option value="20261" selected>2026-2027学年第一学期</option></select>
            <table>
            <tr><th>序号</th><th>类型</th><th>课程班名称</th><th>教师</th><th>调/停课周</th>
            <th>星期</th><th>节次</th><th>调/停课日期</th><th>教室</th></tr>
            <tr><td colspan=9>当前没有记录</td></tr>
            </table></body></html>
        """.trimIndent()
        val client = JgClient(StubClient(emptyHtml))
        assertEquals(0, client.fetchAdjust().size)
    }

    @Test
    fun `fetchAdjust - 会话失效抛 JgException`() = runBlocking {
        val loginPage = "<html><body><form action='index.php?c=Login&a=login'>登录</form></body></html>"
        val client = JgClient(StubClient(loginPage))
        try {
            client.fetchAdjust()
            fail("应抛出会话失效异常")
        } catch (e: JgException) {
            assertTrue(e.sessionExpired, "sessionExpired 应为 true，实际 $e")
        }
    }
}
