package com.jgcampus.core.net

import com.jgcampus.core.model.ElectricRecord
import com.jgcampus.core.parser.XyfwParser
import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** xyfw 登录/请求失败；[sessionExpired]=会话失效（302 到 CAS 登录页 / JS 跳转壳），上层据此触发重登。 */
class XyfwException(message: String, cause: Throwable? = null, val sessionExpired: Boolean = false) :
    Exception(message, cause)

/** xyfw（校园服务在线）登录会话；cookieHeader 供调试展示与手动构造请求。 */
data class XyfwSession(val cookieHeader: String)

/**
 * xyfw（校园服务在线）电费客户端——直登通道（规格 §6 方式B，兜底；推荐路径 §5b CAS 扫码待接）。
 * 服务仅校园网可达（xyfw.xujc.com = 10.100.2.32，HTTPS；Windows curl schannel 有协商问题，OkHttp 无碍）。
 *
 * Cookie 分域（BACKEND_STRUCTURE §6b）：客户端持有**独立** CookieJar，与教务/教室借用会话
 * 互不污染；app 层可传入独立持久化 jar 让 xyfw 会话跨启动。
 *
 * 成功/失败判定为启发式（见 XyfwClientTest 文档头），待校园网抓包（规格 §7 待探#1）校准；
 * 余额 AJAX 同样待探——本类目前只到「建立会话」这一步。
 */
class XyfwClient(
    private val baseUrl: String = "https://xyfw.xujc.com",
    cookieJar: CookieJar = InMemoryCookieJar(),
) {
    private val jar: CookieJar = cookieJar
    private val client = OkHttpClient.Builder()
        .cookieJar(jar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** 直登：POST /index/electric/login.html，表单 xh={学号}&password={教务密码}（规格 §6）。 */
    fun login(xh: String, password: String): XyfwSession {
        val loginUrl = "$baseUrl/index/electric/login.html"
        val req = Request.Builder()
            .url(loginUrl)
            .header("User-Agent", UA)
            .header("Referer", loginUrl)
            .post(
                FormBody.Builder(Charsets.UTF_8)
                    .add("xh", xh)
                    .add("password", password)
                    .build(),
            )
            .build()
        val body = try {
            client.newCall(req).execute().use { resp -> resp.body?.string() ?: "" }
        } catch (e: Exception) {
            throw XyfwException("网络错误（xyfw 需校园网）", e)
        }
        // 会话判定（启发式，待抓包校准）：成功 = 服务端下发会话 Cookie 且响应不再是登录表单页；
        // 无 Cookie 宁可判失败，不带假会话去查余额。
        val loginHttpUrl = loginUrl.toHttpUrlOrNull() ?: throw XyfwException("xyfw 地址非法")
        val hasSession = jar.loadForRequest(loginHttpUrl).isNotEmpty()
        val isLoginForm = body.contains("type=\"password\"") || body.contains("name=\"password\"")
        if (!hasSession || isLoginForm) {
            throw XyfwException("xyfw 登录失败（密码错误或接口变更）")
        }
        return XyfwSession(cookieHeader = jar.loadForRequest(loginHttpUrl).joinToString("; ") { "${it.name}=${it.value}" })
    }

    /**
     * 电费查询（规格 §7 待探#1 结论：/home/electric.html 为**服务端直渲染**表格，无 XHR）。
     * [type]：""=全部，"1"=最近7天，"2"=30天，"3"=90天，"4"=120天；limit=20 cookie 控页大小。
     * 记录按日期倒序（最新在前），首行余额即当前余额。会话失效抛 [XyfwException]（sessionExpired=true）。
     */
    fun fetchElectric(type: String = ""): List<ElectricRecord> =
        XyfwParser.parseElectric(fetchElectricHtml(type))

    fun fetchElectricHtml(type: String = ""): String {
        val url = buildString {
            append(baseUrl).append("/home/electric.html")
            if (type.isNotBlank()) append("?type=").append(type)
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", UA)
            .header("Referer", "$baseUrl/home.html")
            .get()
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: ""
                val finalUrl = resp.request.url
                val redirectedToLogin = finalUrl.encodedPath.contains("login") ||
                    finalUrl.host != loginUrlHost()
                val jsRedirectShell = body.contains("location.replace") &&
                    body.contains("login.html")
                if (redirectedToLogin || jsRedirectShell) {
                    throw XyfwException("xyfw 会话已失效", sessionExpired = true)
                }
                body
            }
        } catch (e: XyfwException) {
            throw e
        } catch (e: Exception) {
            throw XyfwException("网络错误（xyfw 需校园网）", e)
        }
    }

    private fun loginUrlHost(): String =
        baseUrl.toHttpUrlOrNull()?.host ?: baseUrl.removePrefix("https://").removePrefix("http://")

    private companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
