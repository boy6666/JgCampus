/* Copyright (c) 2026 JgCampus（嘉庚校园）· Author: DDG */

package com.jgcampus.core.logic

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 倒数日来源：考试（教务自动聚合）/ 自定义（四六级、放假、报名截止等）。 */
enum class CountdownSource { EXAM, CUSTOM }

/** 考试输入：日期已由调用方解析成功（解析失败的不进来）。 */
data class CountdownExam(val name: String, val date: LocalDate)

/** 自定义倒数日输入。[yearly] 为 true 时每年重复（推到下一次未来出现）。 */
data class CountdownCustom(
    val id: Long,
    val name: String,
    val date: LocalDate,
    val yearly: Boolean = false,
)

/** 聚合输出：剩余天数（今天=0，负值不出现）。 */
data class CountdownItem(
    val name: String,
    val date: LocalDate,
    val daysUntil: Long,
    val source: CountdownSource,
    /** 自定义项 id（EXAM 为 null）；UI/小组件用它做 key。 */
    val customId: Long? = null,
)

/**
 * 倒数日聚合（PRD §2.14）：考试 + 自定义合并，按剩余天数升序；
 * 过期剔除；同名同日去重（保留自定义——用户主动建的优先于自动聚合）；
 * 不做生日/社交类日历（PRD 边界）。
 */
object CountdownAggregator {

    fun aggregate(
        exams: List<CountdownExam>,
        custom: List<CountdownCustom>,
        today: LocalDate,
    ): List<CountdownItem> {
        val out = mutableListOf<CountdownItem>()
        for (c in custom) {
            var date = c.date
            if (c.yearly && date.isBefore(today)) {
                date = date.withYear(today.year)
                if (date.isBefore(today)) date = date.withYear(today.year + 1)
            }
            if (date.isBefore(today)) continue
            out += CountdownItem(c.name, date, ChronoUnit.DAYS.between(today, date), CountdownSource.CUSTOM, c.id)
        }
        for (e in exams) {
            if (e.date.isBefore(today)) continue
            // 同名同日的考试被自定义占了位：不再重复出卡
            if (out.any { it.name == e.name && it.date == e.date }) continue
            out += CountdownItem(e.name, e.date, ChronoUnit.DAYS.between(today, e.date), CountdownSource.EXAM)
        }
        return out.sortedWith(compareBy({ it.daysUntil }, { it.name }))
    }
}
