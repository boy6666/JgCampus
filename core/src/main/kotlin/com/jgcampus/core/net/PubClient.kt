/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.net

import com.jgcampus.core.model.PubRoom
import com.jgcampus.core.parser.PubParser
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * 免登录全校课表客户端（教务 /pub/，规格 v0.1 §3，Task 4.2）。
 * 无 cookie 无会话（公开查询页）；表单 GBK 百分号编码，响应固定 GBK 解码。
 * core 层保持同步调用（对齐 JwClient 风格），app 层自行包 Dispatchers.IO。
 */
class PubClient(
    private val http: OkHttpClient = OkHttpClient(),
    private val baseUrl: String = "http://jw.xujc.com/pub",
) {

    companion object {
        private val UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36"

        /** 教务 /pub/ 页面固定 GBK（meta charset=gbk 实测）；Kotlin Charsets 无 GBK，按名取。 */
        private val GBK: java.nio.charset.Charset = java.nio.charset.Charset.forName("GBK")

        /** 查询页实测教学楼清单（2026-12-20 /pub/ 下拉）。 */
        val BUILDINGS = listOf(
            "公共教学楼1#", "人文大楼A#", "人文大楼B#", "人文大楼C#",
            "主楼群1#", "主楼群2#", "主楼群3#", "主楼群4#", "主楼群5#",
            "经管大楼", "理工大楼", "生化大楼", "学生活动中心",
        )

        /** 星期选项（xq 值用中文，GBK 编码）。 */
        val DAYS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

        /** 起止周选项值 1..20。 */
        val WEEKS = (1..20).toList()

        /**
         * 表单体：lb=cr + jxl/xq/qzz（GBK 百分号）。
         * search 为提交按钮值，服务端忽略——按 2026-12-20 实测成功请求原样复刻
         * （UTF-8 百分号、空格以 + 表示，GBK 版本因教务服务器临时不可用未实测）。
         */
        fun formBody(jxl: String, xq: String, qzz: String): String =
            "lb=cr&jxl=${gbkQuote(jxl)}&xq=${gbkQuote(xq)}&qzz=${gbkQuote(qzz)}" +
                "&search=%E6%9F%A5++%E8%AF%A2"

        /** RFC 3986 unreserved 直通，其余按 GBK 字节 %XX（大写）。 */
        private fun gbkQuote(s: String): String = s.toByteArray(GBK)
            .joinToString("") { b ->
                val v = b.toInt() and 0xFF
                val ok = v in 0x41..0x5A || v in 0x61..0x7A || v in 0x30..0x39 ||
                    v == 0x2D || v == 0x2E || v == 0x5F || v == 0x7E
                if (ok) v.toChar().toString() else "%" + "%02X".format(v)
            }
    }

    /**
     * 查询教室占用矩阵；网络失败/非 200 返回 null（UI 静默提示，不崩）。
     * [jxl] 教学楼（BUILDINGS 之一）；[xq] 星期（DAYS 之一或空=全周）；[qzz] 周次 1..20 或空。
     */
    fun fetchRoomMatrix(jxl: String, xq: String, qzz: String): List<PubRoom>? {
        return runCatching {
            val body = formBody(jxl, xq, qzz).toByteArray(Charsets.ISO_8859_1)
            val req = Request.Builder()
                .url("$baseUrl/index.php?c=Default&a=cr")
                .header("User-Agent", UA)
                .header("Referer", "$baseUrl/")
                .post(body.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val html = resp.body?.bytes()?.toString(GBK) ?: return null
                PubParser.parseRoomMatrix(html)
            }
        }.getOrNull()
    }
}
