package com.jgcampus.core.net.cx

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * 超星客户端 HTTP 契约（参考 FxxkStar/chaoxing-sign-cli 实证协议，2026-12-19）：
 * - 登录 POST fanyalogin：fid=-1 + DES 加密密码；成功解析 Set-Cookie 会话；失败取 msg2
 * - 课程列表 GET mooc2/visit/courses/list（Cookie 携带会话）：ul.course-list 解析名称与 id；
 *   返回「用户登录」页 = 会话过期
 */
class ChaoxingClientTest {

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

    private fun client() = ChaoxingClient(
        passportBase = server.url("/").toString().trimEnd('/'),
        mooc2Base = server.url("/").toString().trimEnd('/'),
    )

    @Test
    fun `登录成功 - 解析会话 Cookie 并按协议提交表单`() {
        server.enqueue(
            MockResponse.Builder().body("""{"status":true,"msg":"登录成功"}""")
                .addHeader("Set-Cookie", "_uid=123456; Path=/")
                .addHeader("Set-Cookie", "_d=abc123; Path=/")
                .addHeader("Set-Cookie", "vc3=xyz789; Path=/")
                .build(),
        )
        val session = client().login("13800001234", "test123456")
        assertEquals("123456", session.uid)
        assertTrue(session.cookieHeader.contains("_uid=123456"))
        assertTrue(session.cookieHeader.contains("_d=abc123"))
        assertTrue(session.cookieHeader.contains("vc3=xyz789"))
        // 表单契约：fid=-1 + DES 加密密码（非明文）
        val req = server.takeRequest()
        assertEquals("/fanyalogin", req.target)
        val body = req.body?.utf8() ?: ""
        assertTrue(body.contains("fid=-1"), body)
        assertTrue(body.contains("uname=13800001234"), body)
        assertTrue(body.contains("password=${ChaoxingCrypto.desEncryptHex("test123456")}"), body)
        assertTrue(!body.contains("password=test123456"), "密码不得明文提交")
    }

    @Test
    fun `登录失败 - 取 msg2 并标记认证失败`() {
        server.enqueue(MockResponse.Builder().body("""{"status":false,"msg2":"用户名或密码错误"}""").build())
        try {
            client().login("13800001234", "wrong")
            fail("应抛出异常")
        } catch (e: ChaoxingException) {
            assertEquals("用户名或密码错误", e.message)
            assertTrue(e.authFailed)
        }
    }

    @Test
    fun `课程列表 - 解析名称与课程班 ID`() {
        val c = client()
        // 先登录拿会话（入队登录响应 + 课程页响应）
        server.enqueue(MockResponse.Builder().body("""{"status":true}""")
            .addHeader("Set-Cookie", "_uid=1; Path=/")
            .addHeader("Set-Cookie", "_d=d; Path=/")
            .addHeader("Set-Cookie", "vc3=v; Path=/")
            .build())
        val session = c.login("u", "p")
        server.enqueue(
            MockResponse.Builder().body(
                """
                <html><body><ul class="course-list">
                  <li>
                    <div><a href="/mycourse/study?courseId=1001&clazzid=2001&enc=xx"><img></a></div>
                    <div><h3><a href="#"><span title="Android程序设计">Android程序设计</span></a></h3></div>
                  </li>
                  <li>
                    <div><a href="/mycourse/study?courseId=1002&clazzid=2002"><img></a></div>
                    <div><h3><a href="#"><span title="Java企业级Web应用技术">Java</span></a></h3></div>
                  </li>
                </ul></body></html>
                """.trimIndent(),
            ).build(),
        )
        val courses = c.getCourses(session)
        assertEquals(2, courses.size)
        assertEquals("Android程序设计", courses[0].name)
        assertEquals("1001", courses[0].courseId)
        assertEquals("2001", courses[0].clazzId)
        assertEquals("Java企业级Web应用技术", courses[1].name)
    }

    @Test
    fun `课程列表返回登录页 - 会话过期异常`() {
        val c = client()
        server.enqueue(MockResponse.Builder().body("""{"status":true}""")
            .addHeader("Set-Cookie", "_uid=1; Path=/")
            .build())
        val session = c.login("u", "p")
        server.enqueue(
            MockResponse.Builder().body("<html><head><title>用户登录</title></head><body></body></html>").build(),
        )
        try {
            c.getCourses(session)
            fail("应抛出会话过期")
        } catch (e: ChaoxingException) {
            assertTrue(e.authFailed)
        }
    }
}
