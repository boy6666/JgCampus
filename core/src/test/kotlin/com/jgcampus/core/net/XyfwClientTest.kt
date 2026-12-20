package com.jgcampus.core.net

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * xyfw（校园服务在线）电费直登 HTTP 契约（规格 §6 方式B，2026-12-19）：
 * - POST /index/electric/login.html，表单 xh={学号}&password={教务密码}
 * - 成功：下发会话 Cookie 且响应不再是登录表单页
 * - 失败：返回登录表单页（密码错误等）
 * ⚠️ xyfw 仅校园网可达（10.100.2.32），成功/失败判定为启发式，
 *    待校园网抓包（规格 §7 待探#1）校准；余额 AJAX 同样待探。
 */
class XyfwClientTest {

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

    private fun client() = XyfwClient(baseUrl = server.url("/").toString().trimEnd('/'))

    /** 登录成功样例：下发会话 Cookie，返回非表单页 */
    private fun successResponse() = MockResponse.Builder()
        .addHeader("Set-Cookie", "PHPSESSID=xyfw123; Path=/")
        .body("""{"status":1,"msg":"登录成功"}""")
        .build()

    /** 登录失败样例：服务端重新渲染登录表单 */
    private fun loginFormResponse(body: String = """<form action="/index/electric/login.html"><input name="xh"><input name="password" type="password"></form>""") =
        MockResponse.Builder().body(body).build()

    @Test
    fun `登录成功 - 表单契约与会话 Cookie`() {
        server.enqueue(successResponse())
        val session = client().login("swe24006", "test123456")
        assertTrue(session.cookieHeader.contains("PHPSESSID=xyfw123"), session.cookieHeader)

        val req = server.takeRequest()
        assertEquals("/index/electric/login.html", req.target)
        assertEquals(
            "application/x-www-form-urlencoded",
            req.headers["Content-Type"]?.substringBefore(";"),
            "表单提交",
        )
        val body = req.body?.utf8() ?: ""
        assertTrue(body.contains("xh=swe24006"), body)
        assertTrue(body.contains("password=test123456"), body)
    }

    @Test
    fun `登录失败 - 返回登录表单页时抛出异常`() {
        server.enqueue(loginFormResponse())
        try {
            client().login("swe24006", "wrong")
            fail("应抛出 XyfwException")
        } catch (e: XyfwException) {
            assertTrue(e.message!!.contains("登录"), e.message)
        }
    }

    @Test
    fun `登录失败 - 无会话 Cookie 也不算成功`() {
        // 无 Set-Cookie 且无表单：无法建立会话，按失败处理（宁可不进，不带假会话去查余额）
        server.enqueue(MockResponse.Builder().body("ok").build())
        try {
            client().login("swe24006", "test123456")
            fail("应抛出 XyfwException")
        } catch (_: XyfwException) {
        }
    }

    @Test
    fun `会话复用 - 同一客户端第二次请求携带首次会话 Cookie`() {
        // Cookie 分域设计：XyfwClient 独立 jar（规格 §6b），会话在客户端内保持，
        // 与教务/教室借用 jar 互不污染；app 层可传入独立持久化 jar 让 xyfw 会话跨启动
        server.enqueue(successResponse())
        server.enqueue(successResponse())
        val c = client()
        c.login("swe24006", "test123456")
        c.login("swe24006", "test123456")
        server.takeRequest() // 丢弃首次（无会话）
        val second = server.takeRequest()
        assertTrue(second.headers["Cookie"]?.contains("PHPSESSID=xyfw123") == true, "第二次登录应携带会话")
    }
}
