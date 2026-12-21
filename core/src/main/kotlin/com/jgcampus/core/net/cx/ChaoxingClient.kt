/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.net.cx

import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup

/** 超星操作异常。authFailed=true 表示凭据/会话问题（需重新登录），区别于网络错误。 */
class ChaoxingException(
    override val message: String,
    val authFailed: Boolean = false,
) : Exception(message)

/** 超星会话：fanyalogin 返回的关键 Cookie（_uid/_d/vc3/uf 等），后续请求按 header 携带。 */
data class ChaoxingSession(val uid: String, val cookieHeader: String)

/** 超星课程（courseId+clazzId 定位课程班）。 */
data class CxCourse(val courseId: String, val clazzId: String, val name: String)

/** 我的作业条目（聚合页一行；截止时间该页不提供，不造假）。 */
data class CxWork(
    val workId: String,
    val title: String,
    val status: String,
    val courseId: String,
    val classId: String,
    val courseName: String,
    val taskUrl: String,
) {
    val done: Boolean get() = status in DONE_STATUSES
}

/** 已算完成态的状态集合（未提交/进行中等 = 待办）。 */
val DONE_STATUSES = setOf("已完成", "已通过", "已批阅", "待批阅")

/**
 * 超星（学习通）只读客户端（参考 FxxkStar/chaoxing-sign-cli 实证协议）。
 * 红线：只读聚合，不代签/不代交/不代刷。
 */
class ChaoxingClient(
    private val passportBase: String = "https://passport2.chaoxing.com",
    private val mooc2Base: String = "https://mooc2-ans.chaoxing.com",
    private val allTaskBase: String = "https://mooc1-api.chaoxing.com",
) {

    private val client = OkHttpClient()

    private val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    /**
     * 手机号+密码登录：fid=-1（手机号登录无需学校 fid），密码 DES 加密后提交。
     * 成功返回会话（Cookie 从 Set-Cookie 收集）；失败抛 [ChaoxingException]（含教务侧 msg2）。
     */
    fun login(uname: String, password: String): ChaoxingSession {
        val body = FormBody.Builder()
            .add("fid", "-1")
            .add("uname", uname)
            .add("password", ChaoxingCrypto.desEncryptHex(password))
            .add("refer", "https://i.chaoxing.com")
            .add("t", "true")
            .add("forbidotherlogin", "0")
            .add("validate", "")
            .build()
        val req = Request.Builder()
            .url("$passportBase/fanyalogin")
            .post(body)
            .header("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            .header("Cookie", "source=\"\"")
            .header("Origin", passportBase)
            .header("Referer", "$passportBase/login?fid=&newversion=true&refer=https%3A%2F%2Fi.chaoxing.com")
            .build()
        client.newCall(req).execute().use { resp ->
            val json = resp.body?.string() ?: "{}"
            val status = Regex("\"status\"\\s*:\\s*(true|false)").find(json)?.groupValues?.get(1) == "true"
            if (!status) {
                val msg2 = Regex("\"msg2\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1)
                    ?: "登录失败"
                throw ChaoxingException(msg2, authFailed = true)
            }
            // 收集 Set-Cookie（_uid/_d/vc3/uf 等），拼成后续请求的 Cookie header
            val cookies = linkedMapOf<String, String>()
            for (header in resp.headers("Set-Cookie")) {
                val pair = header.substringBefore(';').trim()
                val eq = pair.indexOf('=')
                if (eq > 0) cookies[pair.take(eq)] = pair.substring(eq + 1)
            }
            val uid = cookies["_uid"] ?: ""
            val cookieHeader = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
            return ChaoxingSession(uid = uid, cookieHeader = cookieHeader)
        }
    }

    /**
     * 课程列表：GET mooc2/visit/courses/list（Cookie 携带会话）。
     * 页面 ul.course-list 下每 li 含课程名（span[title]）与链接（courseId/clazzid 参数）。
     * 返回「用户登录」页 → 会话过期。
     */
    fun getCourses(session: ChaoxingSession): List<CxCourse> {
        val req = Request.Builder()
            .url("$mooc2Base/visit/courses/list?v=${System.currentTimeMillis()}")
            .get()
            .header("Cookie", session.cookieHeader)
            .header("Referer", "$mooc2Base/visit/interaction")
            .header("Accept", "text/html, */*; q=0.01")
            .build()
        client.newCall(req).execute().use { resp ->
            val html = resp.body?.string() ?: ""
            if (html.contains("<title>用户登录</title>") || html.contains("c=Login")) {
                throw ChaoxingException("学习通会话已过期，请重新绑定", authFailed = true)
            }
            val doc = Jsoup.parse(html)
            val out = mutableListOf<CxCourse>()
            for (li in doc.select("ul.course-list li")) {
                val name = li.select("span[title]").firstOrNull()?.attr("title")
                    ?: li.select("h3 a").firstOrNull()?.text() ?: continue
                val href = li.select("a").firstOrNull()?.attr("href") ?: continue
                val ids = Regex("""courseId=(\d+)&clazzid=(\d+)""").find(href) ?: continue
                out += CxCourse(courseId = ids.groupValues[1], clazzId = ids.groupValues[2], name = name)
            }
            return out
        }
    }

    /**
     * 「我的作业」聚合页：一次请求拉全部课程的作业（实证接口，参考 Student Workbench）。
     * GET mooc1-api/mooc-ans/mooc2/work/all-task（Cookie 会话，不跟随重定向——
     * 会话失效时 302 到 passport2 登录域）。
     * 截止时间不在该页上，条目只含标题/状态/课程，UI 不造假数据。
     */
    fun getAllTask(session: ChaoxingSession): List<CxWork> {
        val noRedirect = client.newBuilder().followRedirects(false).build()
        val req = Request.Builder()
            .url("$allTaskBase/mooc-ans/mooc2/work/all-task")
            .get()
            .header("Cookie", session.cookieHeader)
            .header("Referer", "https://i.chaoxing.com")
            .header("User-Agent", UA)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .build()
        noRedirect.newCall(req).execute().use { resp ->
            val location = resp.header("Location") ?: ""
            if (resp.isRedirect || location.contains("passport2.chaoxing.com")) {
                throw ChaoxingException("学习通会话已过期，请重新登录", authFailed = true)
            }
            val html = resp.body?.string() ?: ""
            if ("我的作业" !in html) {
                throw ChaoxingException("作业聚合页结构不符合预期，可能已改版", authFailed = false)
            }
            val doc = Jsoup.parse(html)
            val out = mutableListOf<CxWork>()
            for (li in doc.select("li[data]")) {
                val data = li.attr("data")
                if (!data.contains("work/task")) continue
                val query = data.substringAfter('?').split('&')
                    .mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
                    .toMap()
                val workId = query["workId"] ?: continue
                val title = li.select("p.overHidden2").firstOrNull()?.text()?.trim() ?: "未命名作业"
                val status = li.select("span.stuStatus").firstOrNull()?.text()?.trim() ?: ""
                val courseName = Regex("《([^》]+)》").find(li.text())?.groupValues?.get(1) ?: ""
                out += CxWork(
                    workId = workId,
                    title = title,
                    status = status,
                    courseId = query["courseId"] ?: "",
                    classId = query["classId"] ?: "",
                    courseName = courseName,
                    taskUrl = data,
                )
            }
            return out
        }
    }
}
