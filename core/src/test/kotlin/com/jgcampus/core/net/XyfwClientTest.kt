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
 * xyfw（校园服务在线）电费直登 HTTP 契约（规格 §6 方式B）：
 * - POST /index/electric/login.html，表单 xh={学号}&password={教务密码}
 * - 成功：下发会话 Cookie 且响应不再是登录表单页（启发式，真机校准）
 * - 失败分层：HTTP 401/403=认证拒绝（会话过期/密码错）> 重定向/跳转壳（会话失效）> 登录表单页
 * 注：xyfw 为公网 HTTPS（用户手机流量实测可访问，2026-12-20）——勿臆断「仅校园网」。
 */
class XyfwClientTest {

    private val SERVICE = "https://xyfw.xujc.com/home/login/login.html"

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

    private fun client() = XyfwClient(
        baseUrl = server.url("/").toString().trimEnd('/'),
        idsBaseUrl = server.url("/").toString().trimEnd('/'),
    )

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

    // ---------- Phase 9 Task 9.2：电费抓取 ----------

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `fetchElectric - GET home-electric 并解析为记录列表`() {
        server.enqueue(successResponse())
        server.enqueue(MockResponse.Builder().body(res("xyfw_electric_sample.html")).build())
        val c = client()
        c.login("swe24006", "test123456")
        val records = c.fetchElectric(type = "2")
        assertEquals(7, records.size)
        assertEquals("DEMO-0101", records.first().room)
        assertEquals(28.88, records.first().balance, 0.001)
        // 恰好两个请求：登录 + 电费（takeRequest 无超时，多取一次会永久阻塞——曾为此冻住整条测试链）
        val loginReq = server.takeRequest()
        assertEquals("/index/electric/login.html", loginReq.target)
        val electric = server.takeRequest()
        assertTrue(electric.target.startsWith("/home/electric.html"), electric.target)
        assertTrue(electric.target.contains("type=2"), electric.target)
    }

    @Test
    fun `fetchElectric - 会话过期重定向登录页时抛 sessionExpired`() {
        server.enqueue(successResponse())
        // 过期特征：302 到 CAS/登录路由（实测无 cookie 时最终落在 ids.xujc.com/login）
        server.enqueue(
            MockResponse.Builder()
                .code(302)
                .addHeader("Location", "/login.html?service=https%3A%2F%2Fxyfw.xujc.com%2Fhome%2Flogin%2Flogin.html")
                .build(),
        )
        // OkHttp 会自动跟随重定向：补一个落地页响应（真实环境落在 CAS 登录页）
        server.enqueue(MockResponse.Builder().body("<html><body>统一身份认证登录</body></html>").build())
        val c = client()
        c.login("swe24006", "test123456")
        try {
            c.fetchElectric()
            fail("应抛出会话失效异常")
        } catch (e: XyfwException) {
            assertTrue(e.sessionExpired, "必须标记 sessionExpired 供上层触发重登")
        }
    }

    @Test
    fun `fetchElectric - JS 跳转壳（登录态失效的另一形态）同样判过期`() {
        server.enqueue(successResponse())
        server.enqueue(
            MockResponse.Builder().body(
                """<title>跳转中...</title><script>location.replace('/home/login.html');</script>""",
            ).build(),
        )
        val c = client()
        c.login("swe24006", "test123456")
        try {
            c.fetchElectric()
            fail("应抛出会话失效异常")
        } catch (e: XyfwException) {
            assertTrue(e.sessionExpired)
        }
    }

    // ---------- 状态码分层（2026-12-20：先看 HTTP 状态码，再谈启发式） ----------

    @Test
    fun `fetchElectric - HTTP 403 判会话过期并带状态码`() {
        server.enqueue(successResponse())
        server.enqueue(MockResponse.Builder().code(403).build())
        val c = client()
        c.login("swe24006", "test123456")
        try {
            c.fetchElectric()
            fail("应抛出会话失效异常")
        } catch (e: XyfwException) {
            assertTrue(e.sessionExpired, "403=会话/权限问题，须触发重登")
            assertTrue(e.message!!.contains("403"), e.message)
        }
    }

    @Test
    fun `login - HTTP 403 明确报学号密码问题`() {
        server.enqueue(MockResponse.Builder().code(403).build())
        try {
            client().login("swe24006", "wrong")
            fail("应抛出异常")
        } catch (e: XyfwException) {
            assertTrue(e.message!!.contains("403") && !e.sessionExpired, e.message)
        }
    }

    @Test
    fun `fetchElectric - HTTP 500 报服务异常而非会话过期`() {
        server.enqueue(successResponse())
        server.enqueue(MockResponse.Builder().code(500).build())
        val c = client()
        c.login("swe24006", "test123456")
        try {
            c.fetchElectric()
            fail("应抛出异常")
        } catch (e: XyfwException) {
            assertTrue(e.message!!.contains("500") && !e.sessionExpired, "5xx 是服务端问题，不触发重登: ${e.message}")
        }
    }
    // ---------- CAS 账密登录（规格 §5a；方式B 会话与 /home/* 不互通，2026-12-20 实测） ----------

    @Test
    fun `fetchCasCaptcha - 解析 clicaptcha_text 提示字（UTF-8 URL 解码）`() {
        server.enqueue(
            MockResponse.Builder()
                .body("JPEG")
                .addHeader("Set-Cookie", "clicaptcha_text=%E6%97%B6%2C%E5%9C%BA; Path=/")
                .addHeader("Set-Cookie", "clicaptcha_info=tok123; Path=/")
                .build(),
        )
        val cap = client().fetchCasCaptcha(SERVICE)
        assertEquals("时,场", cap.hint)
        assertTrue(cap.image.isNotEmpty())
    }

    @Test
    fun `loginCas - 成功：跟随 ticket 重定向拿到 xyfw 会话`() {
        server.enqueue(
            MockResponse.Builder()
                .code(302)
                .addHeader("Location", "/home/login/login.html?ticket=ST-123")
                .addHeader("Set-Cookie", "PHPSESSID=cas123; Path=/")
                .build(),
        )
        server.enqueue(MockResponse.Builder().body("<html>home</html>").build())
        client().loginCas("swe24006", "pw", "100,100-200,150|350|200", SERVICE)
        val req = server.takeRequest()
        assertEquals("/login-account", req.target)
        val body = req.body?.utf8() ?: ""
        assertTrue(body.contains("username=swe24006"), body)
        assertTrue(body.contains("service="), body)
        assertTrue(body.contains("imginfo=100%2C100-200%2C150%7C350%7C200"), body)
    }

    @Test
    fun `loginCas - 失败：停留在登录页无会话则抛异常`() {
        server.enqueue(MockResponse.Builder().body("验证码错误").build())
        try {
            client().loginCas("swe24006", "pw", "100,100|350|200", SERVICE)
            fail("应抛出异常")
        } catch (e: XyfwException) {
            assertTrue(e.message!!.contains("验证码或密码错误"), e.message)
        }
    }
}
