package com.jgcampus.core.net

import okhttp3.CookieJar
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** xyfw 登录/请求失败。 */
class XyfwException(message: String, cause: Throwable? = null) : Exception(message, cause)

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

    private companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
