/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.net.ktp

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** 课堂派操作异常。authFailed=true 表示凭据问题（需重新绑定）。 */
class KetangpaiException(
    override val message: String,
    val authFailed: Boolean = false,
) : Exception(message)

/**
 * 课堂派只读客户端（参考 ktpwarp-server 实证协议，2026-12-19）。
 * 登录：POST openapiv5/UserApi/login（JSON：email/password/remember/source_type/reqtimestamp）
 * → data.token；后续只读请求 header `token` 携带。
 * 红线：只读聚合，不代签/不代交。
 */
class KetangpaiClient(
    private val apiBase: String = "https://openapiv5.ketangpai.com",
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient()

    /** 登录：返回 data.token；失败抛 [KetangpaiException]。 */
    fun login(email: String, password: String): String {
        // JSON 字符串转义（密码可能含引号/反斜杠）
        val emailJson = email.replace("\\", "\\\\").replace("\"", "\\\"")
        val pwdJson = password.replace("\\", "\\\\").replace("\"", "\\\"")
        val payload =
            """{"email":"$emailJson","password":"$pwdJson","remember":"1","source_type":1,"reqtimestamp":${clock()}}"""
        val req = Request.Builder()
            .url("$apiBase/UserApi/login")
            .post(payload.toRequestBody(jsonMediaType))
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Origin", "https://w.ketangpai.com")
            .header("Referer", "https://w.ketangpai.com/")
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string() ?: "{}"
            return parseToken(text)
        }
    }

    /** 解析登录响应中的 data.token（独立成函数便于测试与未来字段调整）。 */
    internal fun parseToken(text: String): String {
        val token = Regex("\"token\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
        if (token.isNullOrEmpty()) {
            val info = Regex("\"info\"\\s*:\\s*\"([^\"]*)\"").find(text)?.groupValues?.get(1)
                ?: "登录失败"
            throw KetangpaiException(info, authFailed = true)
        }
        return token
    }

    /** 后续只读请求的认证头（header 携带 token）。 */
    fun authedHeaders(token: String): Map<String, String> = mapOf(
        "token" to token,
        "Origin" to "https://w.ketangpai.com",
        "Referer" to "https://w.ketangpai.com/",
    )
}
