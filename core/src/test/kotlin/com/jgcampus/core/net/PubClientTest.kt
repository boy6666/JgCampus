package com.jgcampus.core.net

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okio.Buffer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 免登录全校课表客户端（规格 v1.1 Task 4.2，PRD 空教室）：
 * POST /pub/index.php?c=Default&a=cr，表单 GBK 百分号编码（addEncoded 教训）。
 * search 为提交按钮值（服务端忽略），按 2026-12-20 实测成功请求原样复刻
 * （UTF-8 百分号、空格以 + 表示）；响应固定 GBK 解码。
 */
class PubClientTest {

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

    private fun client() = PubClient(baseUrl = server.url("/pub").toString().trimEnd('/'))

    /** 资源文件是 UTF-8 文本；发往 mock 时按教务真实编码转 GBK 字节。 */
    private fun sampleHtml() =
        javaClass.classLoader.getResourceAsStream("pub_cr_sample.html")!!
            .readBytes().toString(Charsets.UTF_8)

    @Test
    fun `表单构造 - GBK 百分号编码黄金值`() {
        assertEquals(
            "lb=cr&jxl=%D6%F7%C2%A5%C8%BA1%23&xq=%D6%DC%D2%BB&qzz=16&search=%E6%9F%A5++%E8%AF%A2",
            PubClient.formBody("主楼群1#", "周一", "16"),
        )
        assertEquals(
            "lb=cr&jxl=%BE%AD%B9%DC%B4%F3%C2%A5&xq=&qzz=1&search=%E6%9F%A5++%E8%AF%A2",
            PubClient.formBody("经管大楼", "", "1"),
        )
    }

    @Test
    fun `楼栋与星期清单 - 与教务查询页一致`() {
        assertEquals(13, PubClient.BUILDINGS.size)
        assertTrue("公共教学楼1#" in PubClient.BUILDINGS && "学生活动中心" in PubClient.BUILDINGS)
        assertEquals(7, PubClient.DAYS.size)
    }

    @Test
    fun `fetch 契约 - POST 编码正确且样本可解析`() {
        server.enqueue(
            MockResponse.Builder()
                .body(Buffer().write(sampleHtml().toByteArray(java.nio.charset.Charset.forName("GBK"))))
                .build(),
        )
        val rooms = client().fetchRoomMatrix("主楼群1#", "周一", "16")!!
        assertEquals(19, rooms.size)
        val r106 = rooms.first { it.name == "主1#106" }
        assertEquals(setOf(3, 4, 9, 10, 51, 52), r106.busy)

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/pub/index.php?c=Default&a=cr", req.target)
        val sent = req.body!!.utf8()
        assertTrue(sent.startsWith("lb=cr&jxl=%D6%F7%C2%A5%C8%BA1%23&xq=%D6%DC%D2%BB&qzz=16"), sent)
        assertTrue(req.headers["Referer"]!!.endsWith("/pub/"))
    }

    @Test
    fun `失败静默 - 5xx 返回 null 不抛异常`() {
        server.enqueue(MockResponse.Builder().code(500).build())
        assertNull(client().fetchRoomMatrix("主楼群1#", "周一", "16"))
    }
}
