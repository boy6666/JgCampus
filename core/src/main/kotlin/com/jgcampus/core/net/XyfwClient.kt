/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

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
 * 服务为公网 HTTPS（xyfw.xujc.com；手机流量实测可访问 2026-12-20——勿臆断「仅校园网」，
 * 个别网络环境 TLS 协商失败属于本地网络问题，报错如实呈现状态码/异常即可）。
 *
 * Cookie 分域（BACKEND_STRUCTURE §6b）：客户端持有**独立** CookieJar，与教务/教室借用会话
 * 互不污染；app 层可传入独立持久化 jar 让 xyfw 会话跨启动。
 *
 * 错误判定分层：HTTP 状态码（401/403=认证拒绝，5xx=服务异常）> 重定向/跳转壳（会话失效）
 * > 登录表单启发式（待真机校准）。
 */
class XyfwClient(
    private val baseUrl: String = "https://xyfw.xujc.com",
    cookieJar: CookieJar = InMemoryCookieJar(),
    /** CAS（ids.xujc.com）基址，测试可注入 mock。 */
    private val idsBaseUrl: String = "https://ids.xujc.com",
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
        val (code, body) = try {
            client.newCall(req).execute().use { resp -> resp.code to (resp.body?.string() ?: "") }
        } catch (e: Exception) {
            throw XyfwException("网络错误：连不上 xyfw（${e.javaClass.simpleName}）", e)
        }
        // 状态码优先：401/403 = 认证拒绝（学号/密码错），5xx = 服务端问题
        if (code == 401 || code == 403) throw XyfwException("xyfw 登录被拒绝（HTTP $code：检查学号和教务密码）")
        if (code >= 400) throw XyfwException("xyfw 登录失败（HTTP $code）")
        // 会话Cookie = 登录成功（本地保留、每次登录刷新）；是否有效由下一次查询验证——
        // 失效即 sessionExpired → 上层自动重登（cookie 不一致就重新登录，用户拍板 2026-12-20）
        val loginHttpUrl = loginUrl.toHttpUrlOrNull() ?: throw XyfwException("xyfw 地址非法")
        val hasSession = jar.loadForRequest(loginHttpUrl).isNotEmpty()
        if (!hasSession) {
            throw XyfwException("xyfw 登录失败（HTTP $code：未下发会话 Cookie）")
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
                val code = resp.code
                val body = resp.body?.string() ?: ""
                // 状态码优先：401/403 = 会话/权限问题（触发重登），5xx = 服务端问题
                if (code == 401 || code == 403) {
                    throw XyfwException("xyfw 登录已失效（HTTP $code）", sessionExpired = true)
                }
                if (code >= 400) throw XyfwException("xyfw 服务异常（HTTP $code）")
                val finalUrl = resp.request.url
                val redirectedToLogin = finalUrl.encodedPath.contains("login") ||
                    finalUrl.host != loginUrlHost()
                val jsRedirectShell = body.contains("location.replace") &&
                    body.contains("login.html")
                if (redirectedToLogin || jsRedirectShell) {
                    throw XyfwException("xyfw 会话已失效（重定向到登录页）", sessionExpired = true)
                }
                body
            }
        } catch (e: XyfwException) {
            throw e
        } catch (e: Exception) {
            throw XyfwException("网络错误：连不上 xyfw（${e.javaClass.simpleName}）", e)
        }
    }

    private fun loginUrlHost(): String =
        baseUrl.toHttpUrlOrNull()?.host ?: baseUrl.removePrefix("https://").removePrefix("http://")

    // ---------- CAS 统一认证账密登录（规格 §5a；方式B 直登会话与 /home/* 不互通，2026-12-20 实测） ----------

    /**
     * CAS（ids.xujc.com）点选验证码：出图 350×200（与教务同款 clicaptcha，imginfo 格式一致，
     * CaptchaPoints 可直接复用）；提示字来自 Set-Cookie clicaptcha_text（URL 编码 UTF-8）。
     * 验证码与 ids 会话（JSESSIONID）绑定，故取图与提交必须共用本客户端的 CookieJar。
     */
    fun fetchCasCaptcha(service: String): XyfwCaptcha {
        val req = Request.Builder()
            .url("$idsBaseUrl/login-captcha")
            .header("User-Agent", UA)
            .header("Referer", "$idsBaseUrl/login-account?service=$service")
            .get()
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                if (resp.code >= 400) throw XyfwException("获取验证码失败（HTTP ${resp.code}）")
                val bytes = resp.body?.bytes() ?: ByteArray(0)
                val text = Regex("clicaptcha_text=([^;]+)")
                    .find(resp.headers("Set-Cookie").joinToString("; "))
                    ?.groupValues?.get(1)
                    ?.let { urlDecodeCaptchaText(it) } ?: ""
                XyfwCaptcha(bytes, text)
            }
        } catch (e: XyfwException) {
            throw e
        } catch (e: Exception) {
            throw XyfwException("获取验证码失败（${e.javaClass.simpleName}）", e)
        }
    }

    /**
     * CAS 账密登录（规格 §5a）：POST /login-account，表单 username/password/service/imginfo。
     * imginfo 格式同教务 "x1,y1-x2,y2|350|200"（CaptchaPoints.buildImgInfo 产出）。
     * 成功 = 跟随 ticket 重定向后在 xyfw 侧建立会话（PHPSESSID）或落回 xyfw 非登录页；
     * 失败（验证码/密码错，仍停在 ids）抛 [XyfwException]。
     */
    fun loginCas(username: String, password: String, imginfo: String, service: String) {
        val body = FormBody.Builder(Charsets.UTF_8)
            .add("username", username)
            .add("password", password)
            .add("service", service)
            .addEncoded("imginfo", imginfo)
            .build()
        val req = Request.Builder()
            .url("$idsBaseUrl/login-account")
            .post(body)
            .header("User-Agent", UA)
            .header("Referer", "$idsBaseUrl/login-account?service=$service")
            .build()
        try {
            client.newCall(req).execute().use { resp ->
                val code = resp.code
                if (code >= 400) throw XyfwException("CAS 登录失败（HTTP $code）")
                val finalUrl = resp.request.url
                val xyfwUrl = "$baseUrl/home/electric.html".toHttpUrlOrNull()
                val hasSession = xyfwUrl != null && jar.loadForRequest(xyfwUrl).any { it.name == "PHPSESSID" }
                val landedOnXyfw = finalUrl.host == loginUrlHost() &&
                    !finalUrl.encodedPath.contains("login")
                if (!hasSession && !landedOnXyfw) {
                    throw XyfwException("CAS 登录失败（验证码或密码错误，会话未建立）")
                }
            }
        } catch (e: XyfwException) {
            throw e
        } catch (e: Exception) {
            throw XyfwException("网络错误：CAS 登录失败（${e.javaClass.simpleName}）", e)
        }
    }

    private fun urlDecodeCaptchaText(raw: String): String = runCatching {
        java.net.URLDecoder.decode(raw.replace("+", "%20"), Charsets.UTF_8)
    }.getOrDefault(raw)

    private companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}

/** CAS 点选验证码：图 + 提示字（如「时,场」，依次点击）。 */
data class XyfwCaptcha(val image: ByteArray, val hint: String)
