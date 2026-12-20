package com.jgcampus.core.net.cx

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 会话 Cookie 导入（用户拍板：抓包官方 App 登录 → 粘贴 → 提取会话，不存密码）。
 * 从任意杂乱粘贴文本（整段请求头 / Cookie 行 / 分号串 / HAR 片段）提取
 * 超星会话 Cookie（_uid/_d/vc3/uf），缺 _uid（API 定位账号的必需键）返回 null。
 */
class ChaoxingSessionImporterTest {

    @Test
    fun `标准 Cookie 行 - 直接提取`() {
        val s = ChaoxingSessionImporter.parse("Cookie: _uid=123456; _d=abc; vc3=xyz; uf=a1b2")!!
        assertEquals("123456", s.uid)
        assertTrue(s.cookieHeader.contains("_uid=123456"))
        assertTrue(s.cookieHeader.contains("_d=abc"))
        assertTrue(s.cookieHeader.contains("vc3=xyz"))
        assertTrue(s.cookieHeader.contains("uf=a1b2"))
    }

    @Test
    fun `整段请求头粘贴 - 从多行杂讯中提取`() {
        val pasted = """
            GET /visit/courses/list?v=1 HTTP/1.1
            Host: mooc2-ans.chaoxing.com
            Cookie: uid=123456; _uid=123456; _d=abc; vc3=xyz; uf=a1b2; source=""
            Referer: https://mooc2-ans.chaoxing.com/visit/interaction
        """.trimIndent()
        val s = ChaoxingSessionImporter.parse(pasted)!!
        assertEquals("123456", s.uid)
        assertTrue(s.cookieHeader.contains("vc3=xyz"))
    }

    @Test
    fun `HAR 片段 - set-cookie 数组形态`() {
        val pasted = """
            "set-cookie": [
              "_uid=999; Path=/",
              "vc3=hello; Path=/"
            ],
        """.trimIndent()
        val s = ChaoxingSessionImporter.parse(pasted)!!
        assertEquals("999", s.uid)
        assertTrue(s.cookieHeader.contains("_d") || s.cookieHeader.contains("vc3=hello"))
    }

    @Test
    fun `缺 _uid - 返回 null（无法定位账号）`() {
        assertNull(ChaoxingSessionImporter.parse("Cookie: _d=abc; vc3=xyz"))
        assertNull(ChaoxingSessionImporter.parse("随便一段没有 cookie 的文字"))
        assertNull(ChaoxingSessionImporter.parse(""))
    }

    @Test
    fun `cookieHeader 格式 - 可直接作 Cookie 请求头`() {
        val s = ChaoxingSessionImporter.parse("_uid=1; _d=2; vc3=3")!!
        assertEquals("_uid=1; _d=2; vc3=3", s.cookieHeader)
    }
}
