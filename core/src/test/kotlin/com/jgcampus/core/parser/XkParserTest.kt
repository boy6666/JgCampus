package com.jgcampus.core.parser

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 选课模块解析（规格 v0.1 §2b，Task 15A.1，2026-12-21 probe 实测）：
 * - 轮次列表 `?c=Xk&a=index`：data_table 9 列（名称/专业/年级/方向/学分(max)/选课结果/轮次原则/时间/进入）+ 顶部服务器时间；
 * - 轮次详情 `?c=Xk&a=view&id=N&page=M`：30 条/页，p_total=总条数、p_curpage=当前页，
 *   课程班行 + display:none 折叠行（备注信息/预前知识/限制描述）；
 * - 上课时间地点与课表解析同源格式（周四7-8节(每周)(待定)(1-15周)），教室可"待定"；
 * - baseName = 剥括号尾巴取主干（用户例：Java企业级Web应用技术(计算机)(25计算机)(1班)）。
 */
class XkParserTest {

    private fun res(name: String) =
        javaClass.classLoader.getResourceAsStream(name)!!.readBytes().toString(Charsets.UTF_8)

    private fun rounds() = XkParser.parseRounds(res("xk_index_sample.html"))

    private fun page1() = XkParser.parseClassPage(res("xk_view_sample.html"), 461)

    private fun page2() = XkParser.parseClassPage(res("xk_view_p2_sample.html"), 461)

    // ---------- 轮次列表 ----------

    @Test
    fun `轮次解析 - 四个轮次均含字段`() {
        val rs = rounds()
        assertEquals(4, rs.size)
        assertEquals(listOf(462, 461, 460, 458), rs.map { it.id })
    }

    @Test
    fun `轮次字段抽查 - 通识选修课 461`() {
        val r = rounds().first { it.id == 461 }
        assertEquals("2026—2027学年第二学期通识选修课", r.name)
        assertEquals("软件工程", r.major)
        assertEquals("2024", r.grade)
        assertEquals("不限", r.direction)
        assertEquals(6, r.creditMax)
        assertEquals("未发布", r.result)
        assertEquals("1 (随机筛选)", r.roundRule)
        assertEquals("2026-12-21 12:00", r.start)
        assertEquals("2026-12-23 12:00", r.end)
        assertEquals("未开始", r.entryState)
    }

    @Test
    fun `轮次字段抽查 - 创新创业 462 专业不限`() {
        val r = rounds().first { it.id == 462 }
        assertEquals("不限", r.major)
        assertEquals(4, r.creditMax)
    }

    @Test
    fun `服务器时间 - 取顶部红色时间串`() {
        assertEquals("2026-12-21 10:55:49", XkParser.parseServerTime(res("xk_index_sample.html")))
    }

    @Test
    fun `拒绝访问页 - 轮次为空且无服务器时间`() {
        val html = "<html><head><meta charset=\"gbk\"><title>拒绝访问此页面 (403)</title></head>" +
            "<body><div class=\"dialog\"><h1>拒绝访问此页面</h1></div></body></html>"
        assertTrue(XkParser.parseRounds(html).isEmpty())
        assertNull(XkParser.parseServerTime(html))
        assertTrue(XkParser.isRejected(html))
        assertTrue(!XkParser.isRejected(res("xk_index_sample.html")))
    }

    // ---------- 课程班列表 + 分页 ----------

    @Test
    fun `课程班分页 - 首页 30 条 total 188 curpage 1`() {
        val p = page1()
        assertEquals(30, p.classes.size)
        assertEquals(188, p.total)
        assertEquals(1, p.page)
        assertEquals(461, p.roundId)
    }

    @Test
    fun `课程班分页 - 第二页序号从 31 起 curpage 2`() {
        val p = page2()
        assertEquals(30, p.classes.size)
        assertEquals(188, p.total)
        assertEquals(2, p.page)
        assertEquals(31, p.classes.first().id)
    }

    @Test
    fun `课程班首条 - 道德经导读无班级括号`() {
        val c = page1().classes.first()
        assertEquals(1, c.id)
        assertEquals("《道德经》导读 (人文艺术类-人文类) / (人类文明与人文关怀)", c.name)
        assertEquals("《道德经》导读", c.baseName)
        assertEquals(2.0, c.credit)
        assertEquals(32, c.hours)
        assertEquals("1-15", c.weeksText)
        assertEquals("何定攀", c.teacher)
        assertEquals("周四7-8节(每周)(待定)(1-15周)", c.timeText)
        assertEquals(80, c.limit)
    }

    @Test
    fun `时间地点解析 - 待定教室与周次范围`() {
        val c = page1().classes.first()
        assertEquals(4, c.day) // 周四
        assertEquals(7, c.startSection)
        assertEquals(8, c.endSection)
        assertEquals("待定", c.room)
        assertEquals((1..15).toList(), c.weeks)
    }

    @Test
    fun `时间地点解析 - 实体教室与子周段`() {
        // P2 样本含 周四5-8节(每周)(文C#312)(9-15周)
        val c = page2().classes.first { it.timeText.startsWith("周四5-8节") && it.timeText.contains("9-15周") }
        assertEquals(4, c.day)
        assertEquals(5, c.startSection)
        assertEquals(8, c.endSection)
        assertEquals("文C#312", c.room)
        assertEquals((9..15).toList(), c.weeks)
    }

    @Test
    fun `折叠行 - 末条含预前知识与限制描述`() {
        val last = page1().classes.last()
        assertEquals(30, last.id)
        assertEquals("不可与《中国传统文化》重复修读", last.preKnowledge)
        assertEquals("中文,新闻,广告,广电,文管不可选", last.limitDesc)
    }

    @Test
    fun `折叠行 - 首条无备注字段为空`() {
        val c = page1().classes.first()
        assertEquals("", c.note)
        assertEquals("", c.preKnowledge)
        assertEquals("", c.limitDesc)
    }

    // ---------- baseName 提取 ----------

    @Test
    fun `baseName - 用户实例剥三类括号尾巴`() {
        assertEquals(
            "Java企业级Web应用技术",
            XkParser.extractBaseName("Java企业级Web应用技术(计算机)(25计算机)(1班)"),
        )
    }

    @Test
    fun `baseName - 班级括号与分类标签尾巴`() {
        assertEquals(
            "《周易》入门",
            XkParser.extractBaseName("《周易》入门(1班) (人文艺术类-人文类) /  (人类文明与人文关怀)"),
        )
        assertEquals(
            "中国文化思想史",
            XkParser.extractBaseName("中国文化思想史(2班) (人文艺术类-人文类) /  (人类文明与人文关怀)"),
        )
    }

    @Test
    fun `baseName - 无括号名称原样返回`() {
        assertEquals("线性代数", XkParser.extractBaseName("线性代数"))
    }

    // ---------- 容错 ----------

    @Test
    fun `空页与无表格 - 解析为空不抛错`() {
        assertTrue(XkParser.parseRounds("").isEmpty())
        assertEquals(0, XkParser.parseClassPage("", 1).total)
        assertTrue(XkParser.parseClassPage("", 1).classes.isEmpty())
    }

    @Test
    fun `无法解析的时间文本 - 保留原文 day 置 0`() {
        val p = XkParser.parseClassPage(
            "<table id=\"data_table\"><tbody><tr><td>1</td><td class=\"left\">某课</td>" +
                "<td>2</td><td>32</td><td>1-15</td><td>师</td>" +
                "<td class=\"left\">时间待通知</td><td><a>查看</a></td><td>80</td></tr></tbody></table>",
            1,
        )
        val first = p.classes.first()
        assertEquals("时间待通知", first.timeText)
        assertEquals(0, first.day)
        assertTrue(first.weeks.isEmpty())
    }

    // ---------- 进行中实态（2026-12-21 19:59 实测，选课开始后页面结构变化） ----------

    private fun liveRounds() = XkParser.parseRounds(res("xk_index_live.html"))

    @Test
    fun `进行中轮次 - 名称无链接也能取 id 与入口 URL`() {
        val rs = liveRounds()
        assertEquals(4, rs.size)
        val tongshi = rs.first { it.name.contains("通识选修课") }
        assertEquals(1422, tongshi.id)
        assertEquals("/student/index.php?c=Xk&a=Random&id=1422", tongshi.entryUrl)
        assertEquals(1423, rs[0].id)
        assertEquals("/student/index.php?c=Xk&a=Random&id=1423", rs[0].entryUrl)
    }

    @Test
    fun `进行中轮次 - 服务器时间与入口状态`() {
        assertEquals("2026-12-21 19:59:44", XkParser.parseServerTime(res("xk_index_live.html")))
        // 进入列是按钮「进 入」而非文本「未开始」
        val tongshi = liveRounds().first { it.id == 1422 }
        assertTrue(!tongshi.entryState.contains("未开始"))
    }

    @Test
    fun `未开始轮次 - 入口 URL 为 view 形态`() {
        val r = rounds().first { it.id == 461 }
        assertEquals("/student/index.php?c=Xk&a=view&id=461", r.entryUrl)
    }

    private fun randomPage() = XkParser.parseClassPage(res("xk_random_sample.html"), 1422)

    @Test
    fun `Random 页 - total 184 从 tfoot 提取`() {
        assertEquals(184, randomPage().total)
        assertEquals(1, randomPage().page)
        assertEquals(1422, randomPage().roundId)
    }

    @Test
    fun `Random 页 - 30 条且 id 取 toggle id`() {
        val p = randomPage()
        assertEquals(30, p.classes.size)
        assertEquals(153817, p.classes.first().id)
    }

    @Test
    fun `Random 页 - 首条字段与报名人数`() {
        val c = randomPage().classes.first()
        assertEquals("《道德经》导读", c.baseName)
        assertEquals(2.0, c.credit, 0.001)
        assertEquals("1-15", c.weeksText)
        assertEquals("何定攀", c.teacher)
        assertEquals(74, c.enrolled)
        assertEquals(80, c.limit)
        assertEquals(4, c.day)
        assertEquals("待定", c.room)
        assertEquals((1..15).toList(), c.weeks)
        // Random 布局无计划学时列
        assertEquals(0, c.hours)
    }

    @Test
    fun `Random 页 - 折叠行备注仍能合并`() {
        val last = randomPage().classes.last()
        assertEquals("不可与《中国传统文化》重复修读", last.preKnowledge)
    }
}
