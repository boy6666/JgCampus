/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.net.cx

/**
 * 会话 Cookie 导入器（用户拍板：抓包官方 App 登录 → 粘贴 → 提取会话，不存密码）。
 *
 * 从任意杂乱的粘贴文本中提取超星会话 Cookie：整段请求头、Cookie 行、分号串、
 * HAR 片段都能识别。只收白名单键（_uid/_d/vc3/uf/uid），忽略其他键。
 * 缺 _uid 返回 null——超星接口靠 _uid 定位账号，没有它导入无意义。
 */
object ChaoxingSessionImporter {

    private val PAIR = Regex("""(uid|_uid|_d|vc3|uf)\s*=\s*([^;\s"',\r\n]+)""")

    /** 解析粘贴文本 → 会话；无法定位账号（缺 _uid）返回 null。 */
    fun parse(text: String): ChaoxingSession? {
        if (text.isBlank()) return null
        val collected = linkedMapOf<String, String>()
        for (m in PAIR.findAll(text)) {
            val key = m.groupValues[1]
            val value = m.groupValues[2].trim()
            if (value.isNotEmpty() && !collected.containsKey(key)) collected[key] = value
        }
        // _uid 优先（带下划线的是标准键；不带的是部分抓包工具的变体）
        val uid = collected["_uid"] ?: collected["uid"] ?: return null
        val cookieHeader = collected.entries.joinToString("; ") { "${it.key}=${it.value}" }
        return ChaoxingSession(uid = uid, cookieHeader = cookieHeader)
    }
}
