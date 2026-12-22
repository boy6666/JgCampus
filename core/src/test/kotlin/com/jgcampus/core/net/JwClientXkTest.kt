package com.jgcampus.core.net

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * JwClient 选课/通用抓取（Task 15A.3）：
 * - Xk 索引 `?c=Xk&a=index`、轮次详情 `?c=Xk&a=view&id=N&page=M`、任意 URL 抓取（相对解析）；
 * - 响应 GBK 字节（无 charset 头）→ JwClient 编码嗅探回退 GBK 解码正确。
 * MockWebServer.takeRequest() 无超时：enqueue/takeRequest 严格一对一。
 */
class JwClientXkTest {

    private lateinit var server: MockWebServer

    @BeforeEach
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @AfterEach
    fun tearDown() {
        server.close()
    }

    private fun host() = "${server.hostName}:${server.port}"

    /** 测试资源是 UTF-8 文本；发往 mock 时按教务真实编码转 GBK 字节（无 charset 头）。 */
    private fun gbkBody(name: String): Buffer {
        val text = javaClass.classLoader.getResourceAsStream(name)!!
            .readBytes().toString(Charsets.UTF_8)
        return Buffer().writeString(text, java.nio.charset.Charset.forName("GBK"))
    }

    private fun enqueue(name: String) {
        server.enqueue(MockResponse.Builder().body(gbkBody(name)).build())
    }

    @Test
    fun `Xk 索引 - 请求路径与 GBK 解码`() {
        enqueue("xk_index_sample.html")
        val jw = JwClient(host = host())
        val rounds = com.jgcampus.core.parser.XkParser.parseRounds(jw.fetchXkIndexHtml())
        assertEquals(4, rounds.size)
        assertEquals("/student/index.php?c=Xk&a=index", server.takeRequest().target)
    }

    @Test
    fun `Xk 轮次详情 - id 与 page 进路径`() {
        enqueue("xk_view_sample.html")
        val jw = JwClient(host = host())
        val page = com.jgcampus.core.parser.XkParser.parseClassPage(jw.fetchXkViewHtml(461, 2), 461)
        assertEquals(188, page.total)
        assertEquals("/student/index.php?c=Xk&a=view&id=461&page=2", server.takeRequest().target)
    }

    @Test
    fun `任意 URL 抓取 - 相对路径补 base 斜杠`() {
        enqueue("xk_index_sample.html")
        val jw = JwClient(host = host())
        jw.fetchRawHtml("student/index.php?c=Kc&a=index")
        assertEquals("/student/index.php?c=Kc&a=index", server.takeRequest().target)
    }

    @Test
    fun `任意 URL 抓取 - 绝对路径原样`() {
        enqueue("xk_index_sample.html")
        val jw = JwClient(host = host())
        // 绝对 URL 透传场景必须指向 mock 服务器——指真实外网请求永远到不了 mock，takeRequest 会永久阻塞
        jw.fetchRawHtml("http://${server.hostName}:${server.port}/x/ds?id=9")
        assertEquals("/x/ds?id=9", server.takeRequest().target)
    }

    // ---------- POST 翻页（Task 15A.0 ③ 进行中实态，2026-12-21 实测） ----------

    @Test
    fun `postForm - 翻页黄金值锁红线`() {
        enqueue("xk_index_sample.html")
        val jw = JwClient(host = host())
        val vs = com.jgcampus.core.parser.XkParser.extractViewState(
            javaClass.classLoader.getResourceAsStream("xk_random_sample.html")!!
                .readBytes().toString(Charsets.UTF_8),
        )!!
        jw.postForm("http://${server.hostName}:${server.port}/student/index.php?c=Xk&a=Random", com.jgcampus.core.net.XkPaging.pageForm(vs, 2))
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        val body = req.body!!.utf8()
        // 红线黄金值：翻页动作恒为 Page；绝不出现 Add（选课提交）
        assertTrue(body.contains("__EVENTTARGET=Page"))
        assertTrue(body.contains("__EVENTARGUMENT=2"))
        assertTrue(body.contains("__VIEWSTATE="))
        assertTrue(!body.contains("__EVENTTARGET=Add"))
        assertTrue(!body.contains("__EVENTTARGET%3DAdd"))
    }

    @Test
    fun `extractViewState - 从 Random 页提取`() {
        val vs = com.jgcampus.core.parser.XkParser.extractViewState(
            javaClass.classLoader.getResourceAsStream("xk_random_sample.html")!!
                .readBytes().toString(Charsets.UTF_8),
        )
        assertTrue(vs!!.startsWith("YTozMzp7"))
    }

    @Test
    fun `课程库检索 - filter GBK 黄金值进路径`() {
        enqueue("xk_index_sample.html")
        val jw = JwClient(host = host())
        jw.fetchCourseLibSearchHtml("道德经")
        // 2026-12-22 实测：filter 服务端包含匹配，中文按 GBK 百分号编码
        assertEquals(
            "/student/index.php?c=Kc&a=index&filter=%B5%C0%B5%C2%BE%AD",
            server.takeRequest().target,
        )
    }
}
