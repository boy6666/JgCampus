package com.jgcampus.data.net

import com.jgcampus.core.net.JwClient
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * JgClient 选课入口（Task 15A.3）：
 * - fetchXkIndex（轮次+服务器时间）/ fetchXkClasses / fetchSyllabusHtml 透传解析；
 * - 会话失效：教务 403 拒绝页（选课页守卫）与登录页同判 sessionExpired；
 * - 大纲 URL 相对路径解析后交 JwClient 抓取。
 */
class JgClientXkTest {

    /** 覆写抓取返回本地样本（JwClient open 仅用于单测打桩）。 */
    private class StubJw(
        private val indexHtml: String,
        private val viewHtml: String = "",
    ) : JwClient() {
        val rawUrls = mutableListOf<String>()
        val postedForms = mutableListOf<Pair<String, Map<String, String>>>()
        override fun fetchXkIndexHtml(): String = indexHtml
        override fun fetchXkViewHtml(roundId: Int, page: Int): String = viewHtml
        override fun fetchRawHtml(url: String): String {
            rawUrls.add(url)
            return viewHtml.ifEmpty { "<html><body>正文</body></html>" }
        }
        override fun postFormRelative(path: String, form: Map<String, String>): String {
            postedForms.add(path to form)
            return viewHtml
        }
    }

    private fun indexHtml() = """
        <html><body><b>服务器时间</b>: <span class="red">
        2026-12-21 10:55:49</span>
        <table id="data_table"><thead><tr><th>选课名称</th><th>专业</th><th>年级</th><th>方向</th>
        <th>学分<br />(max)</th><th>选课<br />结果</th><th>轮次原则</th><th>时间</th><th>进入</th></tr></thead>
        <tbody><tr><td class="left"><a href="/student/index.php?c=Xk&amp;a=view&amp;id=461">2026—2027学年第二学期通识选修课</a></td>
        <td>软件工程</td><td>2024</td><td>不限</td><td>6</td><td>未发布</td>
        <td>1<br />(随机筛选)</td><td>2026-12-21 12:00<br>2026-12-23 12:00</td><td>未开始</td></tr></tbody></table>
        </body></html>
    """.trimIndent()

    private fun viewHtml() = """
        <html><body><a class="p_total">188</a><a class="p_curpage">1</a>
        <table id="data_table"><thead><tr><th>序号</th><th>课程班名称</th><th>学<br />分</th><th>计划<br />学时</th>
        <th>起止<br />周</th><th>任课教师</th><th>上课时间地点</th><th>限制</th><th>限选<br />人数</th></tr></thead>
        <tbody><tr><td>1</td><td class="left"><a href="javascript:toggle('0')">《道德经》导读</a></td>
        <td>2</td><td>32</td><td>1-15</td><td>何定攀</td><td class="left">周四7-8节(每周)(待定)(1-15周)</td>
        <td><a href="javascript:toggle('0')">查看</a></td><td>80</td></tr></tbody></table></body></html>
    """.trimIndent()

    private fun rejectedHtml() = "<html><head><meta charset=\"gbk\">" +
        "<title>拒绝访问此页面 (403)</title></head><body><div class=\"dialog\">" +
        "<h1>拒绝访问此页面</h1></div></body></html>"

    @Test
    fun `fetchXkIndex - 轮次与服务器时间`() = runBlocking {
        val client = JgClient(StubJw(indexHtml()))
        val snap = client.fetchXkIndex()
        assertEquals(1, snap.rounds.size)
        assertEquals(461, snap.rounds.first().id)
        assertEquals("2026-12-21 10:55:49", snap.serverTime)
    }

    @Test
    fun `fetchXkClasses - view 形态 GET 分页`() = runBlocking {
        val client = JgClient(StubJw(indexHtml(), viewHtml()))
        val result = client.fetchXkClasses("/student/index.php?c=Xk&a=view&id=461", 1)
        assertEquals(188, result.page.total)
        assertEquals(1, result.page.classes.size)
        assertEquals("《道德经》导读", result.page.classes.first().baseName)
    }

    @Test
    fun `fetchXkClasses - Random 翻页走 POST 且 EVENTTARGET 恒为 Page`() = runBlocking {
        val stub = StubJw(indexHtml(), viewHtml())
        val client = JgClient(stub)
        val vs = "YTozMzp7dGVzdA=="
        val result = client.fetchXkClasses("/student/index.php?c=Xk&a=Random&id=1422", 2, vs)
        // 红线黄金值：翻页表单只含 Page 动作，绝不含 Add
        val (path, form) = stub.postedForms.single()
        assertEquals("/student/index.php?c=Xk&a=Random", path)
        assertEquals("Page", form["__EVENTTARGET"])
        assertEquals("2", form["__EVENTARGUMENT"])
        assertEquals(vs, form["__VIEWSTATE"])
        assertTrue(form.values.none { it == "Add" })
        assertEquals(1, result.page.classes.size)
    }

    @Test
    fun `fetchXkClasses - Random 翻页缺 VIEWSTATE 报错`() = runBlocking {
        val client = JgClient(StubJw(indexHtml(), viewHtml()))
        try {
            client.fetchXkClasses("/student/index.php?c=Xk&a=Random&id=1422", 2, null)
            fail("应抛 IllegalStateException")
        } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("VIEWSTATE"))
        }
    }

    @Test
    fun `会话失效 - 403 拒绝页判 sessionExpired`() = runBlocking {
        val client = JgClient(StubJw(rejectedHtml()))
        try {
            client.fetchXkIndex()
            fail("应抛 JgException")
        } catch (e: JgException) {
            assertTrue(e.sessionExpired)
        }
    }

    @Test
    fun `fetchSyllabusHtml - URL 原样透传给 JwClient`() = runBlocking {
        // 相对路径解析在 JwClient.fetchRawHtml（core，JwClientXkTest 已覆盖）；
        // 本桩整体覆写该方法，故这里只断言透传契约
        val stub = StubJw(indexHtml())
        val client = JgClient(stub)
        client.fetchSyllabusHtml("student/index.php?c=Kc&a=ds&id=9")
        assertEquals("student/index.php?c=Kc&a=ds&id=9", stub.rawUrls.first())
    }
}
