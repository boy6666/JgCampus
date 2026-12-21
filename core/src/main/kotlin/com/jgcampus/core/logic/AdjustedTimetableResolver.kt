package com.jgcampus.core.logic

import com.jgcampus.core.model.AdjustRecord
import java.time.LocalDate

/**
 * 调整后课表视图（PRD §2.11 补课实时课表的架构收口，2026-12-21）：
 * 输入原始课表（行号已就位）+ 调停补课记录 + 当前周日期，纯函数算出「调整后视图」——
 * 补课/调课 → [ExtraCard] 加卡；停课 → [AdjustedTimetableView.cancelMarks] 标记（渲染层置灰或隐藏）。
 *
 * 数据来源：缓存① 原始课表 = ScheduleCache；缓存② 调停补课记录 = AdjustCache（diff 基线升级）。
 * 人称过滤复用 [AdjustMatcher]（tbk 为院级公告板，必须防串班）。
 */
object AdjustedTimetableResolver {

    /** 原始课表画像：课名 + 班级字段 + 网格行号（app 层 Course 直映，行号来自抓取门面转换）。 */
    data class BaseCourse(val name: String, val className: String, val sections: List<Int>)

    /** 附加卡片：某日期 × 行号段 的一节补课/调课。 */
    data class ExtraCard(
        val date: LocalDate,
        val startRow: Int,
        val endRow: Int,
        val type: String,        // 补课 / 调课
        val courseName: String,  // 课名主干（剥掉班级后缀）
        val room: String,
    )

    /** 调整后视图。 */
    data class AdjustedTimetableView(
        val extraCards: List<ExtraCard>,
        /** 停课标记：key = "日期|课名主干" → 被停的网格行号集合。 */
        val cancelMarks: Map<String, Set<Int>>,
    )

    fun resolve(
        base: List<BaseCourse>,
        records: List<AdjustRecord>,
        weekDates: List<LocalDate>? = null,
    ): AdjustedTimetableView {
        val inWeek = weekDates?.toSet()
        val cards = mutableListOf<ExtraCard>()
        val marks = mutableMapOf<String, MutableSet<Int>>()
        for (r in records) {
            val date = runCatching { LocalDate.parse(r.date) }.getOrNull() ?: continue
            if (inWeek != null && date !in inWeek) continue
            if (!AdjustMatcher.isPersonal(r, base.map { AdjustMatcher.StudentCourse(it.name, it.className) })) {
                continue
            }
            val rows = semanticTextToRows(r.section)
            if (rows.isEmpty()) continue
            when {
                r.type.contains("停") -> {
                    val key = "$date|${baseName(r.courseName)}"
                    marks.getOrPut(key) { mutableSetOf() }.addAll(rows)
                }
                r.type.contains("补") || r.type.contains("调") -> cards.add(
                    ExtraCard(
                        date = date,
                        startRow = rows.first(),
                        endRow = rows.last(),
                        type = r.type,
                        courseName = baseName(r.courseName),
                        room = r.room,
                    ),
                )
            }
        }
        return AdjustedTimetableView(cards, marks)
    }

    /** 课名主干：第一个括号前的文本（"编译原理(24软件)(2班)" → "编译原理"）。 */
    private fun baseName(courseName: String): String = courseName.substringBefore("(").trim()
}
