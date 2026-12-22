/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.net

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.FormBody
import okhttp3.Response
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * 嘉庚教务系统客户端（jw.xujc.com，纯 HTTP，GBK 编码）。
 *
 * 两种登录方式（规格见《嘉庚教务接口规格 v0.1》§1）：
 *  1. 扫码登录（推荐）：getQrTicket() -> 用户扫码 -> pollQrTicket() 返回 CONFIRMED -> confirmQrLogin()
 *  2. 账密登录：loginWithPassword()，点击式验证码需 App 端展示图片让用户点
 *
 * Cookie 持久化交给上层（Android 端存于私有目录；Session 与 /room/ 教室预约共用）。
 *
 * open 仅用于 app 单测打桩（覆写 fetch*Html 返回本地样本），业务代码不得继承。
 */
open class JwClient(
    val cookieJar: CookieJar = InMemoryCookieJar(),
    private val host: String = "jw.xujc.com",
) {
    enum class QrState { PENDING, CONFIRMED, EXPIRED }

    private val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val base get() = "http://$host"
    private val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"

    /** 匿名通道（无 cookie）：登录页的「本学期第N周」只在未登录首页出现。 */
    private val anonClient by lazy {
        client.newBuilder().cookieJar(CookieJar.NO_COOKIES).build()
    }

    // ---------- 登录：扫码 ----------

    /** 第一步：请求二维码。返回 (url, ticket)；url 用二维码库渲染给用户扫。 */
    fun getQrTicket(): Pair<String, String> {
        val json = get("$base/imgqrcode.php")
        // 响应形如 {"code":1,"data":{"url":"...","ticket":"JW-xxxx"}}
        // 注意：服务器 JSON 会把 "/" 转义成 "\/"，正则抠出来后必须反转义，
        // 否则二维码内容是非法 URL（https:\/\/...），微信扫出来打不开认证页
        val url = Regex("\"url\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.slice(1..1)?.firstOrNull()
            ?.replace("\\/", "/")
            ?: error("二维码响应缺少 url: $json")
        val ticket = Regex("\"ticket\"\\s*:\\s*\"([^\"]+)\"").find(json)?.groupValues?.slice(1..1)?.firstOrNull()
            ?: error("二维码响应缺少 ticket: $json")
        return url to ticket
    }

    /** 第二步：轮询状态（建议 1.5~2s 间隔；有效期实测约 1 分钟）。 */
    fun pollQrTicket(ticket: String): QrState = when (
        get("$base/imgqrcode.php?ticket=$ticket").trim()
    ) {
        "1" -> QrState.CONFIRMED
        "2" -> QrState.EXPIRED
        else -> QrState.PENDING
    }

    /** 第三步：确认后换取登录会话。userlb 固定提交 GBK "学生"。 */
    fun confirmQrLogin(ticket: String): Boolean {
        val body = FormBody.Builder()
            // ★ 必须用 addEncoded：add() 会把 % 再编码成 %25，
            //   服务端收到的是字面量 "%D1%A7%C9%FA" 而非 GBK"学生"，导致换会话失败
            .addEncoded("ticket", ticket)
            .addEncoded("userlb", "%D1%A7%C9%FA")
            .build()
        val req = Request.Builder()
            .url("$base/index.php?c=Login&a=qrlogin")
            .post(body)
            .header("User-Agent", UA)
            .build()
        client.newCall(req).execute().use { resp ->
            // OkHttp 默认跟随重定向：成功时最终落在 /student/index.php；
            // 失败时返回 200 的登录错误页（含 c=Login）。isRedirect 恒为 false，勿用。
            return resp.request.url.encodedPath.startsWith("/student") ||
                !bodyText(resp).contains("c=Login")
        }
    }

    // ---------- 登录：账密（兜底，含点击式验证码） ----------

    /** 获取验证码图（350x200 JPG）与要点的字（顺序即点击顺序）。open 仅供测试打桩。 */
    open fun getCaptcha(): Captcha {
        val req = Request.Builder().url("$base/imginfo.php").header("User-Agent", UA).build()
        client.newCall(req).execute().use { resp ->
            val bytes = resp.body?.bytes() ?: ByteArray(0)
            val setCookie = resp.headers("Set-Cookie").joinToString("; ")
            // clicaptcha_text=UTF-8 的 URL 编码（%E8%AF%84 -> "评"；规格文档误标 GBK，解码见 urlDecodeCaptchaTextImpl)
            val text = Regex("clicaptcha_text=([^;]+)").find(setCookie)?.groupValues?.slice(1..1)?.firstOrNull()
                ?.let { urlDecodeCaptchaText(it) } ?: ""
            return Captcha(bytes, text)
        }
    }

    /**
     * 账密登录。imgInfo 格式 "x1,y1-x2,y2|350|200"（用户点选坐标，按提示字顺序）。
     * 可先调 checkCaptcha() 预校验；失败返回 false。open 仅供测试打桩。
     */
    open fun loginWithPassword(username: String, password: String, imgInfo: String): Boolean {
        // 预校验（可省，直接提交也行）
        checkCaptcha(imgInfo)
        val body = FormBody.Builder()
            .add("username", username)
            .add("password", password)
            // 同 qrlogin：user_lb 是预编码值，imginfo 需原样提交 "x,y|350|200"，都必须 addEncoded
            .addEncoded("user_lb", "%D1%A7%C9%FA")
            .addEncoded("imginfo", imgInfo)
            .build()
        val req = Request.Builder()
            .url("$base/index.php?c=Login&a=login")
            .post(body)
            .header("User-Agent", UA)
            .build()
        client.newCall(req).execute().use { resp ->
            val html = bodyText(resp)
            return !html.contains("c=Login") || resp.isRedirect
        }
    }

    /** open 仅供测试打桩。 */
    open fun checkCaptcha(imgInfo: String): Boolean {
        val body = FormBody.Builder().add("do", "check").add("info", imgInfo).build()
        val req = Request.Builder().url("$base/imginfo.php").post(body).header("User-Agent", UA).build()
        client.newCall(req).execute().use { return bodyText(it).trim() == "1" }
    }

    // ---------- 数据接口 ----------

    fun isLoggedIn(): Boolean {
        val html = get("$base/student/index.php")
        return html.contains("/student/index.php?c=Default&a=Kb") || html.contains("student")
    }

    /** 个人课表 HTML（tm_id 如 "20261"）。解析交给 TimetableParser。 */
    fun fetchTimetableHtml(tmId: String): String =
        get("$base/student/index.php?c=Default&a=Kb&tm_id=$tmId")

    /** 调停补课 HTML（open 仅供测试打桩） */
    open fun fetchAdjustHtml(): String =
        get("$base/student/index.php?c=Default&a=tbk")

    /**
     * 我的课程 HTML（Wdkc）：**课表数据主源**（2026-12-19 起）。
     * 每行「上课时间地点」= 一条独立排课，语义节次编号（午1=51），无网格 rowspan/多段格。
     * 解析见 [com.jgcampus.core.parser.JwParser.parseMyCourses]；open 仅供测试打桩。
     */
    open fun fetchMyCoursesHtml(tmId: String): String =
        get("$base/student/index.php?c=Default&a=Wdkc&tm_id=$tmId")

    /** 考试安排 HTML（注意 c=Search） */
    fun fetchExamHtml(): String =
        get("$base/student/index.php?c=Search&a=ksap")

    /** 成绩 HTML */
    fun fetchGradeHtml(tmId: String): String =
        get("$base/student/index.php?c=Search&a=cj&tm_id=$tmId")

    /**
     * 选课轮次列表页（`?c=Xk&a=index`，规格 v0.1 §2b，Task 15A.3）。
     * 会话内访问；未登录/无权限时返回「拒绝访问此页面 (403)」守卫页，
     * 上层用 XkParser.isRejected 判定。open 仅供测试打桩。
     */
    open fun fetchXkIndexHtml(): String =
        get("$base/student/index.php?c=Xk&a=index")

    /** 选课轮次详情页（课程班列表，30 条/页，`&page=` 分页）。open 仅供测试打桩。 */
    open fun fetchXkViewHtml(roundId: Int, page: Int): String =
        get("$base/student/index.php?c=Xk&a=view&id=$roundId&page=$page")

    /**
     * 课程库关键词检索（`?c=Kc&a=index&filter=<GBK 主干名>`，2026-12-22 实测：
     * filter 是服务端包含匹配，结果页与课程库同构）。open 仅供测试打桩。
     */
    open fun fetchCourseLibSearchHtml(keyword: String): String =
        get("$base/student/index.php?c=Kc&a=index&filter=" +
            com.jgcampus.core.parser.KcMatcher.gbkPercentEncoded(keyword))

    /**
     * 课程库索引页（`?c=Kc&a=index`，20 条/页，Task 15A.0 ①）。
     * ⚠️ 分页参数按同源惯例取 `&page=`，真实结构未实测校准——调用方必须用
     * KcParser 的 p_curpage 自校验，不一致即报错，绝不静默错页入库。open 仅供测试打桩。
     */
    open fun fetchKcIndexHtml(page: Int): String =
        get("$base/student/index.php?c=Kc&a=index&page=$page")

    /**
     * 任意 URL 抓取（执行大纲正文等）：相对路径补 base（带斜杠），绝对路径原样。
     * open 仅供测试打桩。
     */
    open fun fetchRawHtml(url: String): String =
        get(if (url.startsWith("http")) url else "$base/${url.trimStart('/')}")

    /**
     * POST 表单（相对路径补 base）。open 仅供测试打桩。
     * ⚠️ 调用方必须只构造翻页类动作（XkPaging.pageForm，__EVENTTARGET=Page），
     * 绝不构造 Add（选课提交，教务明文警告脚本选课封系统）。
     */
    open fun postFormRelative(path: String, form: Map<String, String>): String =
        postForm(if (path.startsWith("http")) path else "$base/${path.trimStart('/')}", form)

    /**
     * 登录首页（免登录可达）：含「本学期第N周」权威教学周标记。
     * **必须走匿名通道**：带会话请求 base 返回已登录首页，无周次标记（2026-12-19 修复，
     * 此前登录态下 authWeek 从未写入、课表默认停「全部」页的根因）。
     * 解析交给 [com.jgcampus.core.parser.HomeParser]。
     */
    fun fetchHomeHtml(): String {
        val req = Request.Builder().url(base).header("User-Agent", UA).build()
        anonClient.newCall(req).execute().use { resp -> return bodyText(resp) }
    }

    // ---------- 基础 ----------

    /** 退出登录：请求教务登出地址，尽力而为。本地会话清理由调用方操作 CookieJar。 */
    fun logout(): Boolean = try {
        val req = Request.Builder()
            .url("$base/index.php?c=Login&a=logout")
            .header("User-Agent", UA)
            .build()
        client.newCall(req).execute().use { it.isSuccessful }
    } catch (_: Exception) {
        false
    }

    /** GET 并返回文本（编码嗅探）。 */
    private fun get(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { resp -> return bodyText(resp) }
    }

    /** POST 表单并返回文本（编码嗅探）。值均经 OkHttp 标准表单编码（UTF-8）。 */
    fun postForm(url: String, form: Map<String, String>): String {
        val body = FormBody.Builder().apply {
            for ((k, v) in form) add(k, v)
        }.build()
        val req = Request.Builder().url(url).header("User-Agent", UA).post(body).build()
        client.newCall(req).execute().use { resp -> return bodyText(resp) }
    }

    /**
     * 读响应体为文本。教务页面是 GBK：优先用 HTTP 头声明的 charset；
     * 无声明时先试 UTF-8（出现替换符即回退 GBK）。
     */
    private fun bodyText(resp: Response): String {
        val bytes = resp.body?.bytes() ?: return ""
        val declared = resp.header("Content-Type")
            ?.let { Regex("charset=([\\w-]+)", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
            ?.let { runCatching { Charset.forName(it) }.getOrNull() }
        val charset = declared ?: run {
            val utf8 = String(bytes, Charsets.UTF_8)
            if (!utf8.contains('\uFFFD')) Charsets.UTF_8 else Charset.forName("GBK")
        }
        return String(bytes, charset)
    }

    data class Captcha(val image: ByteArray, val targetText: String)

    /** 验证码提示字解码：UTF-8 优先（实测编码），GBK 回退（规格标注的编码）。 */
    internal fun urlDecodeCaptchaText(s: String): String = urlDecodeCaptchaTextImpl(s)
}

/** 简单内存 CookieJar；Android 端替换为文件持久化实现。 */
class InMemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, List<Cookie>>()
    override fun loadForRequest(url: HttpUrl): List<Cookie> = store[url.host] ?: emptyList()
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        // 空列表不清空：跟随重定向链的中间响应（无 Set-Cookie）不能抹掉已建立的会话
        if (cookies.isNotEmpty()) store[url.host] = cookies
    }
}

/** 顶层实现：UTF-8 优先（实测编码），GBK 回退——同包测试可达。 */
internal fun urlDecodeCaptchaTextImpl(s: String): String {
    val cleaned = s.replace("+", "%20")
    // Java 对无效 UTF-8 字节序列不抛异常而是替换为 �——据此判断是否需要 GBK 回退
    val utf8 = runCatching { java.net.URLDecoder.decode(cleaned, "UTF-8") }.getOrNull() ?: ""
    if (!utf8.contains('�')) return utf8
    val gbk = runCatching { java.net.URLDecoder.decode(cleaned, "GBK") }.getOrNull() ?: ""
    return if (gbk.contains('�') || gbk.isEmpty()) utf8 else gbk
}