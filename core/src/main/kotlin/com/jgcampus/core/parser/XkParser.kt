package com.jgcampus.core.parser

import com.jgcampus.core.model.XkClassPage
import com.jgcampus.core.model.XkCourseClass
import com.jgcampus.core.model.XkRound
import org.jsoup.Jsoup
import org.jsoup.select.Elements

/**
 * 选课模块解析器（规格 v0.1 §2b，Task 15A.1；2026-12-21 probe 实测契约）：
 * - 轮次列表 `?c=Xk&a=index`：data_table 9 列 + 顶部服务器时间（倒计时锚点，UI 不得用本机时间）；
 * - 轮次详情 `?c=Xk&a=view&id=N&page=M`：30 条/页，p_total=全轮次总班数、p_curpage=当前页；
 *   主行 9 列，其后可跟 display:none 折叠行（desc 表：备注信息/预前知识/限制描述）；
 * - 上课时间地点与课表解析同源格式（复用 JwParser.parseWdkcTimeLine），教室可"待定"；
 * - baseName = 剥括号尾巴取主干（用户例：Java企业级Web应用技术(计算机)(25计算机)(1班)→主干），
 *   供课程库匹配；课程名自身含括号（如 (一)）会被剥掉，匹配不上属预期降级。
 */
object XkParser {

    private val SERVER_TIME_RE = Regex("""服务器时间</b>\s*:?\s*<span[^>]*>\s*([\d-]+\s[\d:]+)""")
    private val ROUND_ID_RE = Regex("""[?&]id=(\d+)""")
    private val PAREN_TAIL_RE = Regex("""\([^()]*\)\s*$""")

    /**
     * 教务「拒绝访问此页面 (403)」守卫页（会话失效/无权限时 Xk 页返回它，
     * 结构与正常页完全不同）→ 上层按会话失效处理。
     */
    fun isRejected(html: String): Boolean = html.contains("拒绝访问此页面")

    /** 顶部服务器时间（如 "2026-12-21 10:55:49"）；无则 null。 */
    fun parseServerTime(html: String): String? =
        SERVER_TIME_RE.find(html)?.groupValues?.get(1)

    /** 轮次列表；403 拒绝页/空页 → 空列表。 */
    fun parseRounds(html: String): List<XkRound> {
        if (html.isBlank()) return emptyList()
        val table = Jsoup.parse(html).selectFirst("table#data_table") ?: return emptyList()
        if (table.selectFirst("th:containsOwn(选课名称)") == null) return emptyList()
        return table.select("tbody tr").mapNotNull { tr ->
            val tds = tr.select("td")
            if (tds.size < 9) return@mapNotNull null
            val a = tds[0].selectFirst("a[href*=view]") ?: return@mapNotNull null
            val id = ROUND_ID_RE.find(a.attr("href"))?.groupValues?.get(1)?.toIntOrNull()
                ?: return@mapNotNull null
            val times = tds[7].wholeText().trim().lines()
                .map { it.trim() }.filter { it.isNotEmpty() }
            XkRound(
                id = id,
                name = a.text().trim(),
                major = tds[1].text().trim(),
                grade = tds[2].text().trim(),
                direction = tds[3].text().trim(),
                creditMax = tds[4].text().trim().toIntOrNull() ?: 0,
                result = tds[5].text().trim(),
                roundRule = tds[6].text().trim(),
                start = times.getOrElse(0) { "" },
                end = times.getOrElse(1) { "" },
                entryState = tds[8].text().trim(),
            )
        }
    }

    /** 轮次详情一页：主行 + 折叠行合并；403/空页 → total=0 空列表。 */
    fun parseClassPage(html: String, roundId: Int): XkClassPage {
        if (html.isBlank()) return XkClassPage(roundId, 1, 0, emptyList())
        val doc = Jsoup.parse(html)
        val total = doc.selectFirst("a.p_total")?.text()?.trim()?.toIntOrNull() ?: 0
        val page = doc.selectFirst("a.p_curpage")?.text()?.trim()?.toIntOrNull() ?: 1
        val table = doc.selectFirst("table#data_table")
            ?: return XkClassPage(roundId, page, total, emptyList())
        // 主行与折叠行按 DOM 顺序对齐：折叠行（tr[id]）归入最近一条主行
        val items = mutableListOf<Pair<Elements, Map<String, String>>>()
        for (tr in table.select("tbody tr")) {
            if (tr.hasAttr("id")) {
                if (items.isNotEmpty()) {
                    val desc = tr.select("table.desc tr").mapNotNull { r ->
                        val th = r.selectFirst("th")?.text()?.trim().orEmpty()
                        val td = r.selectFirst("td")?.text()?.trim().orEmpty()
                        if (th.isEmpty()) null else th to td
                    }.toMap()
                    items[items.size - 1] = items.last().first to desc
                }
                continue
            }
            val tds = tr.select("td")
            if (tds.size >= 9) items.add(tds to emptyMap())
        }
        val classes = items.mapIndexed { idx, (tds, desc) ->
            val name = tds[1].text().trim()
            val timeText = tds[6].text().trim()
            val slot = JwParser.parseWdkcTimeLine(timeText)
            XkCourseClass(
                id = tds[0].text().trim().toIntOrNull() ?: (idx + 1),
                roundId = roundId,
                name = name,
                baseName = extractBaseName(name),
                credit = tds[2].text().trim().toDoubleOrNull() ?: 0.0,
                hours = tds[3].text().trim().toIntOrNull() ?: 0,
                weeksText = tds[4].text().trim(),
                teacher = tds[5].text().trim(),
                timeText = timeText,
                day = slot?.day ?: 0,
                startSection = slot?.startSection ?: 0,
                endSection = slot?.endSection ?: 0,
                room = slot?.room ?: "",
                weeks = slot?.weeks ?: emptyList(),
                limit = tds[8].text().trim().toIntOrNull() ?: 0,
                note = desc["备注信息"] ?: "",
                preKnowledge = desc["预前知识"] ?: "",
                limitDesc = desc["限制描述"] ?: "",
            )
        }
        return XkClassPage(roundId, page, total, classes)
    }

    /** 剥括号尾巴取主干：先切分类段（" / " 之后整段），再循环剥尾部括号组。 */
    fun extractBaseName(name: String): String {
        var s = name.trim()
        val cut = s.indexOf(" / ")
        if (cut > 0) s = s.substring(0, cut)
        while (true) {
            val m = PAREN_TAIL_RE.find(s) ?: break
            s = s.substring(0, m.range.first).trimEnd()
        }
        return s.trim()
    }
}
