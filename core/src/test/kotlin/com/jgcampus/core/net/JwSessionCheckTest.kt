package com.jgcampus.core.net

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 教务会话判定（规格 v1.1 Task 3.5 后的修正）：
 * 反向检查——登录首页独有 c=Login 标记；各数据页（课表/考试/成绩/考勤）结构各异，
 * 正向找 tm_id/daycss 会误伤考试页与考勤页（2026-12-19 考试页误报「会话已失效」根因）。
 */
class JwSessionCheckTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `登录首页 - 未登录`() {
        assertTrue(JwSessionCheck.isLoggedOut(res("home_sample.html")))
    }

    @Test
    fun `课表页 - 已登录`() {
        assertFalse(JwSessionCheck.isLoggedOut(res("kb_sample.html")))
    }

    @Test
    fun `考试页无tm_id无daycss - 已登录（正向判定误伤的场景）`() {
        assertFalse(JwSessionCheck.isLoggedOut(res("ksap_sample.html")))
    }

    @Test
    fun `成绩页 - 已登录`() {
        assertFalse(JwSessionCheck.isLoggedOut(res("cj_sample.html")))
    }

    @Test
    fun `空响应 - 视为未登录（保守，触发重试）`() {
        assertTrue(JwSessionCheck.isLoggedOut(""))
    }

    @Test
    fun `登录页特征串`() {
        assertEquals("c=Login", JwSessionCheck.LOGIN_MARKER)
    }
}
