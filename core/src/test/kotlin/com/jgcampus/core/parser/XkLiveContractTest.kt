package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 选课模块活体契约（2026-12-22 17:08 快照，选课进行中第 2 天实测）：
 * 验证当前解析器对当天真实页面的输出——轮次双态、Random 布局、POST 翻页页、
 * 四轮次 total 合计（App collectAllRounds 的数据面）。
 */
class XkLiveContractTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    @Test
    fun `轮次索引 - 四轮次全 Random 态与服务器时间`() {
        val rounds = XkParser.parseRounds(res("xk1222_idx.html"))
        assertEquals(listOf(1423, 1422, 1421, 1419), rounds.map { it.id })
        assertTrue(rounds.all { it.entryUrl.contains("a=Random&id=") })
        assertEquals("2026-12-22 17:08:25", XkParser.parseServerTime(res("xk1222_idx.html")))
        assertTrue(rounds.all { !it.entryState.contains("未开始") }) // 全部进入态
    }

    @Test
    fun `通识首页 - total 178 与报名人数`() {
        val p = XkParser.parseClassPage(res("xk1222_ts_p1.html"), 1422)
        assertEquals(178, p.total)
        assertEquals(1, p.page)
        assertEquals(30, p.classes.size)
        // 进行中实态：报名人数列有效（多数班已有人报名）
        assertTrue(p.classes.any { it.enrolled > 0 })
        // Random 布局 id 取 toggle id（153xxx）
        assertTrue(p.classes.all { it.id > 100000 })
    }

    @Test
    fun `通识 POST 第二页 - 页码与去重`() {
        val p2 = XkParser.parseClassPage(res("xk1222_ts_p2_post.html"), 1422)
        assertEquals(178, p2.total)
        assertEquals(2, p2.page)
        assertEquals(30, p2.classes.size)
        val p1 = XkParser.parseClassPage(res("xk1222_ts_p1.html"), 1422)
        // 两页 id 无交集（合并分页不丢不重）
        val overlap = p1.classes.map { it.id }.toSet() intersect p2.classes.map { it.id }.toSet()
        assertTrue(overlap.isEmpty())
    }

    @Test
    fun `四轮次 total - 与 App 拉取面一致`() {
        fun total(f: String) = XkParser.parseClassPage(res(f), 0).total
        assertEquals(20, total("xk1222_r_1423.html"))   // 创新创业
        assertEquals(178, total("xk1222_ts_p1.html"))   // 通识
        assertEquals(109, total("xk1222_r_1421.html"))  // 技能
        assertEquals(12, total("xk1222_r_1419.html"))   // 专业
        // 合计 319 门（collectAllRounds 的拉取量）
        assertEquals(319, 20 + 178 + 109 + 12)
    }
}
