/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.parser

import com.jgcampus.core.model.KcCourse
import org.jsoup.Jsoup

/**
 * 课程库解析器（Task 15A.0 ①，2026-12-21 probe 实测契约）：
 * - `?c=Kc&a=index`：行 = 课程代码(toggle)|中文名称|学分|总学时×3|管理单位|授课语种|
 *   指导版2.0(dgv2)|指导版3.0(dgv3)；大纲链接 `?c=Kc&a=dgvN&kc_id=M`；
 *   正文页（kc_dgv2_3557 实测）含「六、考核方式与要求」表 → SyllabusParser 解析；
 * - ⚠️ 全库 240 页/约 7200 门（spec 旧记"4 页"已过时），全量抓取与 baseName
 *   匹配策略由 store 层决策（按需搜索/增量抓取待用户拍板）。
 */
object KcParser {

    private val SYLLABUS_LINK_RE = Regex("""c=Kc&(?:amp;)?a=(dgv\d)&(?:amp;)?kc_id=(\d+)""")

    /** 课程库一页（20 条/页，p_total/p_curpage 同 xk view 惯例）。 */
    data class CourseLibPage(
        val total: Int,      // 全库课程总数（如 4798）
        val page: Int,
        val courses: List<KcCourse>,
    )

    /** 课程库一页；403/空页 → total=0 空列表。 */
    fun parseCourseLib(html: String): CourseLibPage {
        if (html.isBlank()) return CourseLibPage(0, 1, emptyList())
        val doc = Jsoup.parse(html)
        val total = doc.selectFirst("a.p_total")?.text()?.trim()?.toIntOrNull() ?: 0
        val page = doc.selectFirst("a.p_curpage")?.text()?.trim()?.toIntOrNull() ?: 1
        val table = doc.selectFirst("table#data_table")
            ?: return CourseLibPage(total, page, emptyList())
        if (table.selectFirst("th:containsOwn(中文名称)") == null) {
            return CourseLibPage(total, page, emptyList())
        }
        val courses = table.select("tbody tr").mapNotNull { tr ->
            // 折叠行（tr[id]，内嵌 desc 表）跳过——外层 tr.select 会连嵌套 td 一起抓
            if (tr.hasAttr("id")) return@mapNotNull null
            val tds = tr.select("td")
            if (tds.size < 3) return@mapNotNull null
            val urls = SYLLABUS_LINK_RE.findAll(tr.outerHtml()).map { m ->
                val path = m.value.replace("&amp;", "&")
                if (path.startsWith("/")) path else "/student/$path"
            }.distinct().toList()
            KcCourse(
                code = tds[0].text().trim(),
                name = tds[1].text().trim(),
                credit = tds[2].text().trim().toDoubleOrNull() ?: 0.0,
                unit = tds.getOrNull(6)?.text()?.trim().orEmpty(),
                syllabusUrls = urls,
            )
        }
        return CourseLibPage(total, page, courses)
    }
}
