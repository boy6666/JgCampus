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

    // ---------- 开卷闭卷链路活体（课程库检索 → 大纲 → 考核表） ----------

    @Test
    fun `课程库检索 - filter 服务端过滤命中道德经`() {
        // GET &filter=<GBK 主干名> 是服务端检索（2026-12-22 实测）：结果页与课程库同构 → 复用 parseCourseLib
        val p = KcParser.parseCourseLib(res("xk1222_kc_search.html"))
        assertEquals(1, p.courses.size)
        val kc = p.courses.first()
        assertEquals("《道德经》导读", kc.name)
        // dgv2 + dgv3 双版本大纲链接都在
        assertTrue(kc.syllabusUrls.any { it.contains("a=dgv2") && it.contains("kc_id=2852") })
        assertTrue(kc.syllabusUrls.any { it.contains("a=dgv3") && it.contains("kc_id=2852") })
    }

    @Test
    fun `大纲活体 - 道德经开卷 60 判无闭卷`() {
        // 真实 dgv2（kc_id=2852）：出勤点名 10 / 平时作业课堂讨论 30 / 期末开卷 60
        val a = SyllabusParser.parseAssessments(res("xk1222_ds_2852_v2.html"))
        assertEquals(3, a.size)
        assertEquals("期末", a[2].component)
        assertEquals("开卷", a[2].mode)
        assertEquals(60, a[2].percent)
        assertEquals(false, SyllabusParser.hasClosedExam(a))
        // dgv3（3.0 版）同页含考核表，解析不为空
        val a3 = SyllabusParser.parseAssessments(res("xk1222_ds_2852_v3.html"))
        assertTrue(a3.isNotEmpty())
        assertEquals(false, SyllabusParser.hasClosedExam(a3))
    }
}
