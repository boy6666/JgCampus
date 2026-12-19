package com.jgcampus.core.net.ktp

import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * 课堂派客户端 HTTP 契约（参考 ktpwarp-server 实证协议，2026-12-19）：
 * 登录 POST openapiv5/UserApi/login（JSON：email/password/remember/source_type/reqtimestamp）
 * → data.token；后续请求 header 携带 token。
 */
class KetangpaiClientTest {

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

    private fun client(clock: () -> Long = { 1734567890000L }) = KetangpaiClient(
        apiBase = server.url("/").toString().trimEnd('/'),
        clock = clock,
    )

    @Test
    fun `登录成功 - 返回 token 并按协议提交 JSON`() {
        server.enqueue(
            MockResponse.Builder()
                .body("""{"status":true,"info":"登录成功","data":{"token":"tok123"}}""")
                .build(),
        )
        val token = client().login("student@example.com", "mypwd")
        assertEquals("tok123", token)
        val req = server.takeRequest()
        assertEquals("/UserApi/login", req.target)
        val body = req.body?.utf8() ?: ""
        // JSON 契约：ktpwarp 同款字段 + 注入时钟的 reqtimestamp
        assertTrue(body.contains("\"email\":\"student@example.com\""), body)
        assertTrue(body.contains("\"password\":\"mypwd\""), body)
        assertTrue(body.contains("\"remember\":\"1\""), body)
        assertTrue(body.contains("\"source_type\":1"), body)
        assertTrue(body.contains("\"reqtimestamp\":1734567890000"), body)
        // Origin/Referer 头
        assertEquals("https://w.ketangpai.com", req.headers["Origin"])
    }

    @Test
    fun `登录失败 - 认证异常`() {
        server.enqueue(
            MockResponse.Builder()
                .body("""{"status":false,"info":"密码错误"}""")
                .build(),
        )
        try {
            client().login("student@example.com", "wrong")
            fail("应抛出异常")
        } catch (e: KetangpaiException) {
            assertEquals("密码错误", e.message)
            assertTrue(e.authFailed)
        }
    }

    @Test
    fun `token 请求头 - 后续只读请求携带`() {
        val headers = client().authedHeaders("tok123")
        assertEquals("tok123", headers["token"])
    }
}
